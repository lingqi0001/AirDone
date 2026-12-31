package com.todo.app

import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Reminders widget: one list (a smart list or a user list) on a plain white sheet.
 * Header = list name in the list's color + open count; rows = gray ring or colored check,
 * title, and on wider sizes a quiet due label that turns red only when overdue.
 */
class DesktopRemindersWidget : BaseDesktopWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateRemindersWidget(context, manager, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        updateRemindersWidget(context, manager, id)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val editor = context.getSharedPreferences(DESKTOP_REMINDERS_PREFS, Context.MODE_PRIVATE).edit()
        ids.forEach { editor.remove(it.toString()) }
        editor.apply()
    }
}

internal const val DESKTOP_REMINDERS_PREFS = "desktop_reminders_widgets"
private const val SMART_PREFIX = "smart."
private const val DEFAULT_SELECTION = "smart.today"

/** Built-in smart lists shown by the widget, with the same tints as the in-app pages. */
private val remindersWidgetSmartLists = listOf(
    Triple("today", R.string.smart_list_today, 0xFF0A84FF.toInt()),
    Triple("scheduled", R.string.smart_list_scheduled, 0xFFFF3B30.toInt()),
    Triple("all", R.string.smart_list_all, 0xFF5B626A.toInt()),
    Triple("flagged", R.string.smart_list_flagged, 0xFFFF9500.toInt()),
    Triple("urgent", R.string.smart_list_urgent, 0xFFFF2D55.toInt()),
)

private fun remindersWidgetLists(context: Context): List<UserList> =
    UserListStore.load(context).filter { !it.isGroup && it.listType != UserListType.SmartList }

/** (selection id, display name) for every list the widget can show: smart lists first, then the user's lists. */
private fun remindersWidgetOptions(context: Context): List<Pair<String, String>> =
    remindersWidgetSmartLists.map { (id, name, _) -> SMART_PREFIX + id to context.getString(name) } +
        remindersWidgetLists(context).map { it.id to it.name }

class DesktopRemindersConfiguration : BaseDesktopWidgetConfiguration() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val prefs = getSharedPreferences(DESKTOP_REMINDERS_PREFS, Context.MODE_PRIVATE)
        val options = remindersWidgetOptions(this)
        val current = prefs.getString(id.toString(), DEFAULT_SELECTION)
        var selected = options.indexOfFirst { it.first == current }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(R.string.desktop_reminders_choose)
            .setSingleChoiceItems(options.map { it.second }.toTypedArray(), selected) { _, which -> selected = which }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                prefs.edit().putString(id.toString(), options[selected].first).apply()
                updateRemindersWidget(this, AppWidgetManager.getInstance(this), id)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                finish()
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }
}

private fun ListReminder.versionKey() = "$id/$createdAt/$dueAt/$completed/$completedAt"

private fun Context.checks() = getSharedPreferences("desktop_reminder_checks", Context.MODE_PRIVATE)

// Keep just the old due date, not a copy of the reminder that could overwrite later edits.
private fun ListReminder.checkedDue(context: Context, today: LocalDate): Long? {
    val record = context.checks().getString(id, null) ?: return null
    if (!completed && dueAt != null && dueAt <= System.currentTimeMillis()) return null
    if (!record.startsWith("$today/${versionKey()}/")) return null
    return record.substringAfterLast('/').toLongOrNull()
}

class DesktopReminderToggle : android.content.BroadcastReceiver() {
    companion object {
        internal var activeLists: MutableList<UserList>? = null
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val live = activeLists
        val lists = live ?: UserListStore.load(context).toMutableList()
        val index = lists.indexOfFirst { it.id == intent.getStringExtra("list") }
        if (index < 0) return
        val list = lists[index]
        val items = list.reminders.toMutableList()
        val pos = items.indexOfFirst { it.id == id }
        if (pos < 0) return
        val current = items[pos]
        val today = LocalDate.now()
        val oldDue = current.checkedDue(context, today)
        if (current.versionKey() != intent.getStringExtra("version") ||
            (oldDue != null) != intent.getBooleanExtra("checked", false)) {
            DesktopWidgetRefresh.request(context)
            return
        }
        if (current.completed && oldDue == null) return
        val next = current.toggleFromWidget(oldDue)
        items[pos] = next
        lists[index] = list.copy(reminders = items, count = items.count { !it.completed })
        val checks = context.checks()
        checks.edit().apply {
            checks.all.forEach { (key, value) -> if (!value.toString().startsWith("$today/")) remove(key) }
            if (oldDue != null) remove(id)
            else putString(id, "$today/${next.versionKey()}/${current.dueAt ?: 0L}")
        }.apply()
        UserListStore.save(context, lists)
        ReminderAlarmScheduler.scheduleReminder(context, next, list.id)
        val pending = goAsync()
        kotlin.concurrent.thread {
            try {
                TodoBackgroundSaver.awaitIdle()
                DesktopWidgetRefresh.refresh(context.applicationContext)
            } finally { pending.finish() }
        }
    }
}

internal fun ListReminder.toggleFromWidget(checkedDue: Long?): ListReminder = when {
    checkedDue == null -> completeReminder(this)
    completed -> copy(completed = false, completedAt = null)
    else -> copy(dueAt = checkedDue)
}

internal fun reminderGrid(width: Int, height: Int, fontScale: Float): Pair<Int, Int> {
    val columns = if (width >= 195) 2 else 1
    val lines = ((height - 48) / (33 * fontScale.coerceAtLeast(1f))).toInt().coerceIn(3, 12)
    return columns to lines
}

private data class RemindersWidgetRow(val reminder: ListReminder, val color: Int, val listId: String, val checked: Boolean)

internal fun updateRemindersWidget(baseContext: Context, manager: AppWidgetManager, id: Int) {
    val context = desktopWidgetLocalizedContext(baseContext)
    val selection = context.getSharedPreferences(DESKTOP_REMINDERS_PREFS, Context.MODE_PRIVATE)
        .getString(id.toString(), DEFAULT_SELECTION) ?: DEFAULT_SELECTION
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val today = LocalDate.now(zone)
    val source = remindersWidgetLists(context)
    val checked = source.flatMap { it.reminders }.mapNotNull { r ->
        r.checkedDue(context, today)?.let { r.id to it }
    }.toMap()
    val lists = source.map { list ->
        list.copy(reminders = list.reminders.map { r ->
            val due = checked[r.id]
            if (due == null) r else r.copy(completed = false, dueAt = if (r.completed) r.dueAt else due)
        })
    }
    val originals = source.flatMap { it.reminders }.associateBy { it.id }
    val smart = remindersWidgetSmartLists.firstOrNull { SMART_PREFIX + it.first == selection }
    val list = if (smart == null) lists.firstOrNull { it.id == selection } else null
    // A deleted list shows Today rather than an empty card.
    val (smartId, nameRes, tint) = smart ?: remindersWidgetSmartLists.first()
    val title: String
    val accent: Int
    val rows: List<RemindersWidgetRow>
    val route: String
    if (list != null) {
        title = list.name
        accent = list.color.toArgb()
        rows = sortedReminders(list).filter { !it.completed }.map { RemindersWidgetRow(it, accent, list.id, it.id in checked) }
        route = list.id
    } else {
        title = context.getString(nameRes)
        accent = tint
        rows = lists.flatMap { l ->
            val color = l.color.toArgb()
            l.reminders.filter { smartListMatches(smartId, it, today, zone) }.map { RemindersWidgetRow(it, color, l.id, it.id in checked) }
        }.sortedWith(
            compareBy<RemindersWidgetRow, Long?>(nullsLast()) { if (it.reminder.dateEnabled) it.reminder.dueAt else null }
                .thenBy { it.reminder.createdAt },
        )
        route = SMART_PREFIX + smartId
    }
    val locale = context.resources.configuration.locales[0]
    val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    val dateFormat = DateTimeFormatter.ofPattern(context.getString(R.string.widget_month_day_pattern), locale)
    val tomorrow = context.getString(R.string.scheduled_tomorrow)

    /** Returns the label and whether it is overdue; null when the row needs none (undated, or all-day today). */
    fun dueLabel(reminder: ListReminder): Pair<String, Boolean>? {
        val due = reminder.dueAt?.takeIf { reminder.dateEnabled } ?: return null
        val instant = Instant.ofEpochMilli(due).atZone(zone)
        val day = instant.toLocalDate()
        val overdue = if (reminder.timeEnabled) due < now else day.isBefore(today)
        return when {
            day == today -> if (reminder.timeEnabled) instant.format(timeFormat) to overdue else null
            day == today.plusDays(1) -> tomorrow to false
            else -> instant.format(dateFormat) to overdue
        }
    }

    fun build(width: Int, height: Int): RemoteViews {
        val (columns, lines) = reminderGrid(width, height, context.resources.configuration.fontScale)
        val open = rows.count { !it.checked }
        val views = RemoteViews(context.packageName, R.layout.desktop_reminders_widget)
        views.setTextViewText(R.id.reminders_title, title)
        views.setTextColor(R.id.reminders_title, accent)
        views.setTextViewText(R.id.reminders_count, open.toString())
        views.removeAllViews(R.id.reminders_left)
        views.removeAllViews(R.id.reminders_right)
        views.setViewVisibility(R.id.reminders_right, if (columns == 2 && rows.isNotEmpty()) View.VISIBLE else View.GONE)
        if (rows.isEmpty()) {
            val row = RemoteViews(context.packageName, R.layout.desktop_reminders_row)
            row.setViewVisibility(R.id.reminders_row_ring, View.GONE)
            row.setTextViewText(R.id.reminders_row_title, context.getString(R.string.desktop_reminders_empty))
            row.setTextColor(R.id.reminders_row_title, 0x991F2933.toInt())
            row.setViewPadding(R.id.reminders_row_title, 0, 0, 0, 0)
            views.addView(R.id.reminders_left, row)
        }
        if (rows.isNotEmpty()) repeat(lines * columns) { slot ->
            val target = if (slot % columns == 0) R.id.reminders_left else R.id.reminders_right
            val row = RemoteViews(context.packageName, R.layout.desktop_reminders_row)
            val item = rows.getOrNull(slot)
            if (item == null) {
                row.setViewVisibility(R.id.reminders_row_root, View.INVISIBLE)
                views.addView(target, row)
                return@repeat
            }
            val r = originals.getValue(item.reminder.id)
            val action = Intent(context, DesktopReminderToggle::class.java).apply {
                data = android.net.Uri.Builder().scheme("chrono").authority("check").appendPath(id.toString())
                    .appendPath(item.listId).appendPath(r.versionKey()).appendPath(item.checked.toString()).build()
                putExtra("list", item.listId)
                putExtra("id", r.id)
                putExtra("version", r.versionKey())
                putExtra("checked", item.checked)
            }
            row.setOnClickPendingIntent(R.id.reminders_row_ring, android.app.PendingIntent.getBroadcast(
                context, 0, action, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT))
            row.setContentDescription(R.id.reminders_row_ring, (if (item.checked) "☑ " else "○ ") + r.title)
            row.setImageViewResource(R.id.reminders_row_ring, if (item.checked) R.drawable.desktop_reminder_checked else R.drawable.desktop_reminder_ring)
            row.setInt(R.id.reminders_row_ring, "setColorFilter", if (item.checked) item.color else 0xFFA9ADB4.toInt())
            row.setTextViewText(R.id.reminders_row_title, r.title)
            row.setTextColor(R.id.reminders_row_title, if (item.checked) 0xFF82868C.toInt() else 0xFF1F2933.toInt())
            row.setTextViewTextSize(R.id.reminders_row_title, TypedValue.COMPLEX_UNIT_SP, if (width >= 330) 17f else 16f)
            val label = if (columns == 1 || width < 330 || item.checked) null else dueLabel(item.reminder)
            if (label != null) {
                row.setViewVisibility(R.id.reminders_row_due, View.VISIBLE)
                row.setTextViewText(R.id.reminders_row_due, label.first)
                row.setTextColor(R.id.reminders_row_due, if (label.second) 0xFFDB3D36.toInt() else 0x991F2933.toInt())
            } else {
                row.setViewVisibility(R.id.reminders_row_due, View.GONE)
            }
            views.addView(target, row)
        }
        views.setOnClickPendingIntent(R.id.reminders_root, desktopWidgetPendingIntent(context, id, "reminders", route))
        return views
    }
    val options = manager.getAppWidgetOptions(id)
    if (android.os.Build.VERSION.SDK_INT >= 31) {
        val sizes = options.getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            ?.filter { it.width > 0 && it.height > 0 }?.distinct()?.take(16)
        if (!sizes.isNullOrEmpty()) {
            manager.updateAppWidget(id, RemoteViews(sizes.associateWith { build(it.width.toInt(), it.height.toInt()) }))
            return
        }
        updateResponsiveAppWidget(manager, id) { build(it.widthDp, it.heightDp) }
    } else {
        val (width, height) = desktopWidgetDimensions(manager, id)
        manager.updateAppWidget(id, build(width, height))
    }
}

/** Next moment the widget's labels change: the earliest still-upcoming timed due time today (turns overdue). */
internal fun remindersWidgetNextChange(context: Context, now: Long, zone: ZoneId): Long? {
    val today = LocalDate.now(zone)
    return remindersWidgetLists(context).asSequence()
        .flatMap { it.reminders.asSequence() }
        .filter { !it.completed && it.dateEnabled && it.timeEnabled }
        .mapNotNull { it.dueAt }
        .filter { it > now && Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == today }
        .minOrNull()
}
