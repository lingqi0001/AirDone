package com.todo.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal data class UrgentCapabilityStatus(
    val deviceName: String,
    val notificationsGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val dndPolicyAccessGranted: Boolean,
    /** "Display over other apps": lets the alarm screen open on top of whatever is in use. */
    val overlayGranted: Boolean = true,
    /** MIUI/HyperOS "Display pop-up windows while running in the background". Always true off MIUI. */
    val miuiBackgroundPopupGranted: Boolean = true,
    /** MIUI/HyperOS "Show on lock screen". Always true off MIUI. */
    val miuiLockScreenGranted: Boolean = true,
) {
    val miuiPermissionsGranted: Boolean
        get() = miuiBackgroundPopupGranted && miuiLockScreenGranted

    val canSetExactUrgentAlarm: Boolean
        get() = notificationsGranted && exactAlarmGranted && fullScreenIntentGranted && overlayGranted && miuiPermissionsGranted

    val canBypassDnd: Boolean
        get() = dndPolicyAccessGranted
}

internal val ListReminder.ringsAsAlarm: Boolean
    get() = urgent && dateEnabled && timeEnabled && dueAt != null

internal object ReminderAlarmScheduler {
    internal const val CHANNEL_STANDARD = "todo_reminders_standard"
    internal const val CHANNEL_URGENT = "todo_reminders_urgent_alarm"
    const val EXTRA_TRIGGER_AT = "scheduled_trigger_at"
    const val ACTION_TEST = "com.todo.app.action.TEST_STANDARD"

    const val ACTION_FIRE_REMINDER = "com.todo.app.action.FIRE_REMINDER"
    const val ACTION_DISMISS_ALARM = "com.todo.app.action.DISMISS_ALARM"
    const val ACTION_SNOOZE_ALARM = "com.todo.app.action.SNOOZE_ALARM"
    const val ACTION_COMPLETE_ALARM = "com.todo.app.action.COMPLETE_ALARM"

    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_TARGET_ID = "extra_target_id"
    const val EXTRA_LIST_ID = "extra_list_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_NOTES = "extra_notes"
    const val EXTRA_URGENT = "extra_urgent"

    private const val SNOOZE_MILLIS = 9 * 60 * 1000L

    fun resolveDeviceName(context: Context): String {
        val globalName = runCatching {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
        }.getOrNull()?.takeIf { it.isNotBlank() }
        if (globalName != null) return globalName
        val model = Build.MODEL?.takeIf { it.isNotBlank() }
        val manufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() }
        return when {
            model != null && manufacturer != null && !model.startsWith(manufacturer, ignoreCase = true) ->
                "$manufacturer $model"
            model != null -> model
            else -> "Android"
        }
    }

    fun inspectUrgentCapabilities(context: Context): UrgentCapabilityStatus {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val runtimeNotifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val notificationsGranted = runtimeNotifGranted && (nm?.areNotificationsEnabled() != false)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val exactAlarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }
        val fullScreenIntentGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm?.canUseFullScreenIntent() == true
        } else {
            true
        }
        val dndAccess = nm?.getNotificationChannel(CHANNEL_URGENT)?.canBypassDnd() == true
        return UrgentCapabilityStatus(
            deviceName = resolveDeviceName(context),
            notificationsGranted = notificationsGranted,
            exactAlarmGranted = exactAlarmGranted,
            fullScreenIntentGranted = fullScreenIntentGranted,
            dndPolicyAccessGranted = dndAccess,
            overlayGranted = Settings.canDrawOverlays(context),
            miuiBackgroundPopupGranted = isMiuiOpAllowed(context, MIUI_OP_BACKGROUND_START_ACTIVITY),
            miuiLockScreenGranted = isMiuiOpAllowed(context, MIUI_OP_SHOW_WHEN_LOCKED),
        )
    }

    // MIUI/HyperOS private AppOps. They are not covered by any public permission API, so the
    // state is read through the hidden AppOpsManager.checkOpNoThrow(int, int, String).
    private const val MIUI_OP_SHOW_WHEN_LOCKED = 10020
    private const val MIUI_OP_BACKGROUND_START_ACTIVITY = 10021
    private const val MIUI_ACTION_APP_PERM_EDITOR = "miui.intent.action.APP_PERM_EDITOR"
    private const val MIUI_SECURITY_CENTER = "com.miui.securitycenter"

    private fun miuiPermEditorIntents(context: Context): List<Intent> {
        val pkg = context.packageName
        return listOf(
            Intent(MIUI_ACTION_APP_PERM_EDITOR).apply {
                setClassName(MIUI_SECURITY_CENTER, "com.miui.permcenter.permissions.PermissionsEditorActivity")
                putExtra("extra_pkgname", pkg)
            },
            Intent(MIUI_ACTION_APP_PERM_EDITOR).apply {
                setClassName(MIUI_SECURITY_CENTER, "com.miui.permcenter.permissions.AppPermissionsEditorActivity")
                putExtra("extra_pkgname", pkg)
            },
            Intent(MIUI_ACTION_APP_PERM_EDITOR).apply {
                setPackage(MIUI_SECURITY_CENTER)
                putExtra("extra_pkgname", pkg)
            },
        )
    }

    /** True on Xiaomi / Redmi / POCO devices that ship the MIUI/HyperOS permission editor. */
    fun isMiuiDevice(context: Context): Boolean {
        val maker = Build.MANUFACTURER.orEmpty().lowercase()
        if (maker != "xiaomi" && maker != "redmi" && maker != "poco") return false
        val pm = context.packageManager
        return miuiPermEditorIntents(context).any { pm.resolveActivity(it, 0) != null }
    }

    /**
     * Whether the MIUI AppOp [op] is explicitly allowed. Fails open (returns true) off MIUI or when
     * the state cannot be read, so an unreadable state never traps the user in a permission loop.
     */
    private fun isMiuiOpAllowed(context: Context, op: Int): Boolean {
        if (!isMiuiDevice(context)) return true
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java,
            )
            (method.invoke(appOps, op, android.os.Process.myUid(), context.packageName) as Int) ==
                AppOpsManager.MODE_ALLOWED
        }.getOrDefault(true)
    }

    /** Opens the MIUI/HyperOS per-app permission page (pop-ups in background, lock screen). */
    fun openMiuiPermissionSettings(context: Context) {
        val pm = context.packageManager
        val target = miuiPermEditorIntents(context)
            .firstOrNull { pm.resolveActivity(it, 0) != null }
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val opened = target != null && runCatching { context.startActivity(target) }.isSuccess
        if (!opened) {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun ensureNotificationChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_STANDARD) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_STANDARD,
                    context.getString(R.string.notification_channel_reminders),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notification_channel_reminders_desc)
                },
            )
        }
        if (nm.getNotificationChannel(CHANNEL_URGENT) == null) {
            val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_URGENT,
                    context.getString(R.string.notification_channel_urgent),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notification_channel_urgent_desc)
                    enableVibration(true)
                    if (nm.isNotificationPolicyAccessGranted) setBypassDnd(true)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(
                        alarmSound,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                },
            )
        }
    }

    fun scheduleReminder(
        context: Context,
        reminder: ListReminder,
        listId: String,
        dismissNotification: Boolean = true,
    ): Boolean {
        cancelReminder(context, reminder.id, dismissNotification, keepPending = true)
        if (reminder.completed || !reminder.dateEnabled) {
            ReminderDelivery.forget(context, reminder.id)
            if (reminder.completed) {
                reminder.subtasks.forEach { child -> cancelReminder(context, child.id, dismissNotification) }
            }
            return false
        }
        val dueAt = reminder.dueAt ?: return false
        val triggerAt = computeNextOccurrenceMillis(reminder, dueAt) ?: return false
        ensureNotificationChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val pendingIntent = buildBroadcastPendingIntent(
            context = context,
            action = ACTION_FIRE_REMINDER,
            requestCode = reminder.id.hashCode(),
            reminderId = reminder.id,
            listId = listId,
            title = reminder.title,
            notes = reminder.notes,
            urgent = reminder.ringsAsAlarm,
            triggerAt = triggerAt,
        )
        val alarmClock = useAlarmClock(reminder, ReminderDelivery.enhanced(context))
        val dueScheduled = scheduleExactOrFallback(
            context, alarmManager, triggerAt, pendingIntent,
            alarmDetails = if (alarmClock) reminderNotificationIntent(context, reminder.id, listId, reminder.id) else null,
        )
        if (reminder.ringsAsAlarm) ReminderDelivery.forget(context, reminder.id)
        else ReminderDelivery.armed(context, reminder.id, triggerAt, dueScheduled)
        val earlyMinutes = reminder.earlyReminderMinutes
        if (earlyMinutes != null && earlyMinutes > 0) {
            val earlyTriggerAt = triggerAt - earlyMinutes * 60_000L
            if (earlyTriggerAt > System.currentTimeMillis()) {
                val earlyPending = buildBroadcastPendingIntent(
                    context = context,
                    action = ACTION_FIRE_REMINDER,
                    requestCode = reminder.id.hashCode() xor 0xEA12,
                    reminderId = "${reminder.id}_early",
                    targetId = reminder.id,
                    listId = listId,
                    title = reminder.title,
                    notes = earlyReminderLabel(earlyMinutes, isZh = java.util.Locale.getDefault().language == "zh"),
                    urgent = false,
                )
                return scheduleExactOrFallback(
                    context = context,
                    alarmManager = alarmManager,
                    triggerAt = earlyTriggerAt,
                    pendingIntent = earlyPending,
                ) && dueScheduled
            }
        }
        return dueScheduled
    }

    fun scheduleSnooze(
        context: Context,
        reminderId: String,
        listId: String?,
        title: String,
        notes: String,
        urgent: Boolean = true,
    ) {
        if (reminderId.isBlank()) return
        ensureNotificationChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = System.currentTimeMillis() + SNOOZE_MILLIS
        val pendingIntent = buildBroadcastPendingIntent(
            context = context,
            action = ACTION_FIRE_REMINDER,
            requestCode = (reminderId.hashCode() xor 0x5A02E),
            reminderId = reminderId,
            listId = listId,
            title = title,
            notes = notes,
            urgent = urgent,
        )
        scheduleExactOrFallback(
            context, alarmManager, triggerAt, pendingIntent,
            alarmDetails = if (urgent) reminderNotificationIntent(context, reminderId, listId) else null,
        )
    }

    /**
     * Cancels every pending alarm for [reminderId]. Pass `dismissNotification = false` when
     * re-arming a repeating alarm from inside its own firing so the notification that was just
     * delivered is not withdrawn again.
     */
    fun cancelReminder(context: Context, reminderId: String, dismissNotification: Boolean = true, keepPending: Boolean = false) {
        if (!keepPending) ReminderDelivery.forget(context, reminderId)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        listOf(reminderId.hashCode(), reminderId.hashCode() xor 0x5A02E, reminderId.hashCode() xor 0xEA12).forEach { code ->
            val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                action = ACTION_FIRE_REMINDER
            }
            val pending = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pending != null) {
                alarmManager.cancel(pending)
                pending.cancel()
            }
        }
        if (dismissNotification) {
            dismissAlarmNotification(context, reminderId)
            dismissAlarmNotification(context, "${reminderId}_early")
        }
    }

    fun dismissAlarmNotification(context: Context, reminderId: String) {
        if (reminderId.isBlank()) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(reminderId.hashCode())
    }

    fun completeReminderFromAlarm(context: Context, reminderId: String, listId: String?) {
        if (reminderId.isBlank()) return
        BackupStore.recoverIfNeeded(context)
        val lists = DesktopReminderToggle.activeLists ?: UserListStore.load(context).toMutableList()
        var updated = false
        for (i in lists.indices) {
            val list = lists[i]
            if (listId != null && list.id != listId) continue
            val rIdx = list.reminders.indexOfFirst { it.id == reminderId }
            if (rIdx >= 0) {
                val updatedReminders = list.reminders.toMutableList()
                val completedParent = completeReminder(updatedReminders[rIdx])
                updatedReminders[rIdx] = completedParent
                if (completedParent.completed) {
                    completedParent.subtasks.forEach { child -> cancelReminder(context, child.id) }
                }
                lists[i] = list.copy(reminders = updatedReminders, count = updatedReminders.count { !it.completed })
                updated = true
                break
            }
            val parentIndex = list.reminders.indexOfFirst { parent -> parent.subtasks.any { it.id == reminderId } }
            if (parentIndex >= 0) {
                val reminders = list.reminders.toMutableList()
                val parent = reminders[parentIndex]
                val children = parent.subtasks.map { child ->
                    if (child.id == reminderId) child.copy(completed = true,
                        details = child.details?.copy(completed = true, completedAt = System.currentTimeMillis())) else child
                }
                reminders[parentIndex] = parent.copy(subtasks = children)
                lists[i] = list.copy(reminders = reminders)
                updated = true
                break
            }
        }
        if (updated) {
            UserListStore.save(context, lists)
        }
        cancelReminder(context, reminderId)
        // A repeating reminder rolls forward instead of completing: arm its next alarm.
        for (list in lists) {
            val rolled = list.reminders.firstOrNull { it.id == reminderId } ?: continue
            if (!rolled.completed) scheduleReminder(context, rolled, list.id)
            break
        }
    }

    fun rescheduleAll(context: Context) {
        scheduleAll(context, UserListStore.load(context))
    }

    fun reconcile(context: Context, before: List<UserList>, after: List<UserList>) {
        staleAlarmIds(before, after).forEach { cancelReminder(context, it) }
        // Unrelated sync edits must not withdraw posted notifications, snoozes or delayed alarms.
        val previous = alarmEntries(before)
        for ((id, entry) in alarmEntries(after)) {
            if (entry != previous[id]) scheduleReminder(context, entry.second, entry.first, dismissNotification = false)
        }
    }

    /** Schedules every dated reminder (and nested subtask detail) from an in-memory snapshot. */
    fun scheduleAll(context: Context, lists: List<UserList>) {
        lists.forEach { list ->
            list.reminders.forEach { reminder ->
                if (!reminder.completed && reminder.dateEnabled && reminder.dueAt != null) {
                    scheduleReminder(context, reminder, list.id, dismissNotification = false)
                }
                reminder.subtasks.forEach { child ->
                    val detail = child.details
                    if (detail != null && !reminder.completed && !child.completed && detail.dateEnabled && detail.dueAt != null) {
                        scheduleReminder(context, detail.copy(id = child.id, title = child.title, completed = false), list.id, dismissNotification = false)
                    }
                }
            }
        }
    }

    /**
     * Cancels every alarm owned by [lists], including nested subtask details and the early/snooze
     * request codes handled by [cancelReminder]. Called before an import replaces the data set.
     */
    fun cancelAll(context: Context, lists: List<UserList>) {
        lists.forEach { list ->
            list.reminders.forEach { reminder ->
                cancelReminder(context, reminder.id)
                reminder.subtasks.forEach { child ->
                    cancelReminder(context, child.id)
                    child.details?.let { cancelReminder(context, it.id) }
                }
            }
        }
    }

    fun openExactAlarmSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    /** Opens the "display over other apps" page for this app. */
    fun openOverlaySettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    /** Opens the "full-screen notifications" page (Android 14+); other versions fall back to app details. */
    fun openFullScreenIntentSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        }.apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun openAlarmOrNotificationSettings(context: Context, status: UrgentCapabilityStatus) {
        val intent = when {
            !status.notificationsGranted -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !status.exactAlarmGranted ->
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !status.fullScreenIntentGranted ->
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            !status.overlayGranted -> {
                openOverlaySettings(context)
                return
            }
            !status.miuiPermissionsGranted -> {
                openMiuiPermissionSettings(context)
                return
            }
            !status.dndPolicyAccessGranted -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            else -> Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_URGENT)
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    internal fun scheduleExactOrFallback(
        context: Context,
        alarmManager: AlarmManager,
        triggerAt: Long,
        pendingIntent: PendingIntent,
        alarmDetails: Intent? = null,
    ): Boolean {
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else true

        // Past the system's per-app alarm limit (500) AlarmManager throws; skip this alarm rather than
        // crash the app, a boot reschedule or an import half-way.
        return try {
            if (alarmDetails != null && canExact) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    pendingIntent.hashCode(),
                    alarmDetails,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAt, showIntent),
                    pendingIntent,
                )
            } else if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
            true
        } catch (error: SecurityException) {
            // Exact access may be revoked after canScheduleExactAlarms() returns.
            android.util.Log.w("ReminderAlarmScheduler", "Exact scheduling unavailable, trying inexact", error)
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }.isSuccess
        } catch (error: IllegalStateException) {
            android.util.Log.w("ReminderAlarmScheduler", "Alarm not set (per-app alarm limit?)", error)
            false
        }
    }

    internal fun buildBroadcastPendingIntent(
        context: Context,
        action: String,
        requestCode: Int,
        reminderId: String,
        listId: String?,
        title: String,
        notes: String,
        urgent: Boolean,
        targetId: String? = null,
        triggerAt: Long = 0L,
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_REMINDER_ID, reminderId)
            if (targetId != null) putExtra(EXTRA_TARGET_ID, targetId)
            putExtra(EXTRA_LIST_ID, listId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_NOTES, notes)
            putExtra(EXTRA_URGENT, urgent)
            putExtra(EXTRA_TRIGGER_AT, triggerAt)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    @SuppressLint("MissingPermission")
    internal fun deliverNotification(
        context: Context,
        reminderId: String,
        listId: String?,
        title: String,
        notes: String,
        urgent: Boolean,
        targetId: String?,
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ensureNotificationChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (!urgent && (!nm.areNotificationsEnabled() ||
                nm.getNotificationChannel(CHANNEL_STANDARD)?.importance == NotificationManager.IMPORTANCE_NONE)) return false
        val contentIntent = PendingIntent.getActivity(
            context,
            reminderId.hashCode(),
            reminderNotificationIntent(context, reminderId, listId, targetId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val channelId = if (urgent) CHANNEL_URGENT else CHANNEL_STANDARD
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title.ifBlank { context.getString(R.string.action_new_reminder) })
            .setContentText(
                notes.ifBlank {
                    Instant.now().atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
                },
            )
            .setPriority(if (urgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (urgent) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(!urgent)
            .setOngoing(urgent)
            .setContentIntent(contentIntent)

        if (urgent) {
            val alarmIntent = Intent(context, UrgentAlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_REMINDER_ID, reminderId)
                putExtra(EXTRA_LIST_ID, listId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_NOTES, notes)
            }
            val fullScreenPending = PendingIntent.getActivity(
                context,
                reminderId.hashCode() xor 0x1A2B,
                alarmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val snoozePending = buildBroadcastPendingIntent(
                context = context,
                action = ACTION_SNOOZE_ALARM,
                requestCode = reminderId.hashCode() xor 0x3C4D,
                reminderId = reminderId,
                listId = listId,
                title = title,
                notes = notes,
                urgent = true,
            )
            val completePending = buildBroadcastPendingIntent(
                context = context,
                action = ACTION_COMPLETE_ALARM,
                requestCode = reminderId.hashCode() xor 0x4E5F,
                reminderId = reminderId,
                listId = listId,
                title = title,
                notes = notes,
                urgent = true,
            )
            val stopPending = buildBroadcastPendingIntent(
                context = context,
                action = ACTION_DISMISS_ALARM,
                requestCode = reminderId.hashCode() xor 0x6A7B,
                reminderId = reminderId,
                listId = listId,
                title = title,
                notes = notes,
                urgent = true,
            )
            builder
                .setFullScreenIntent(fullScreenPending, true)
                .addAction(0, context.getString(R.string.urgent_alarm_snooze), snoozePending)
                .addAction(0, context.getString(R.string.urgent_alarm_complete), completePending)
            builder
                .addAction(0, context.getString(R.string.urgent_alarm_stop), stopPending)
        } else if (targetId == null) {
            // Mirrored Wear OS notifications use the phone alarm. Keep a normal snooze non-urgent.
            val snooze = buildBroadcastPendingIntent(
                context, ACTION_SNOOZE_ALARM, reminderId.hashCode() xor 0x3C4D,
                reminderId, listId, title, notes, urgent = false,
            )
            builder.addAction(0, context.getString(R.string.urgent_alarm_snooze), snooze)
        }
        try {
            nm.notify(reminderId.hashCode(), builder.build())
        } catch (error: SecurityException) {
            android.util.Log.w("ReminderAlarmScheduler", "Notification permission changed", error)
            return false
        }
        if (urgent) {
            // A full-screen-intent notification only opens the alarm screen while the device is
            // locked or the screen is off; while the phone is in use it degrades to a heads-up
            // banner. The setAlarmClock broadcast carries a short background-start allowlist, so
            // open the alarm screen directly as well. The notification stays as the fallback.
            val directIntent = Intent(context, UrgentAlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_REMINDER_ID, reminderId)
                putExtra(EXTRA_LIST_ID, listId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_NOTES, notes)
            }
            runCatching { context.startActivity(directIntent) }
        }
        return true
    }
}

internal class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ReminderAlarmScheduler.ACTION_TEST) {
            ReminderDelivery.receiveTest(context, intent.getLongExtra(ReminderAlarmScheduler.EXTRA_TRIGGER_AT, 0L))
            return
        }
        val reminderId = intent.getStringExtra(ReminderAlarmScheduler.EXTRA_REMINDER_ID) ?: return
        val listId = intent.getStringExtra(ReminderAlarmScheduler.EXTRA_LIST_ID)
        val title = intent.getStringExtra(ReminderAlarmScheduler.EXTRA_TITLE).orEmpty()
        val notes = intent.getStringExtra(ReminderAlarmScheduler.EXTRA_NOTES).orEmpty()

        when (intent.action) {
            ReminderAlarmScheduler.ACTION_DISMISS_ALARM -> {
                ReminderAlarmScheduler.dismissAlarmNotification(context, reminderId)
                return
            }
            ReminderAlarmScheduler.ACTION_SNOOZE_ALARM -> {
                ReminderAlarmScheduler.dismissAlarmNotification(context, reminderId)
                ReminderAlarmScheduler.scheduleSnooze(
                    context, reminderId, listId, title, notes,
                    urgent = intent.getBooleanExtra(ReminderAlarmScheduler.EXTRA_URGENT, true),
                )
                return
            }
            ReminderAlarmScheduler.ACTION_COMPLETE_ALARM -> {
                ReminderAlarmScheduler.completeReminderFromAlarm(context, reminderId, listId)
                return
            }
        }

        val urgent = intent.getBooleanExtra(ReminderAlarmScheduler.EXTRA_URGENT, false)
        val targetId = intent.getStringExtra(ReminderAlarmScheduler.EXTRA_TARGET_ID)
        // An alarm already dispatched by Android may race with a sync cancellation.
        val reminder = if (listId != null) {
            activeAlarmReminder(UserListStore.load(context), listId, targetId ?: reminderId) ?: return
        } else null
        if (targetId != null && reminder?.earlyReminderMinutes == null) return
        val planned = intent.getLongExtra(ReminderAlarmScheduler.EXTRA_TRIGGER_AT, 0L)
        if (!urgent && planned > 0 && listId != null && reminder != null) {
            ReminderDelivery.post(context, listId, reminder, planned, recovered = false)
        } else {
            ReminderAlarmScheduler.deliverNotification(context, reminderId, listId, title, notes, urgent, targetId)
        }

        // An early alert must not replace the main alarm.
        if (listId != null && targetId == null && reminder?.repeatRule?.isActive == true) {
            val base = reminder.dueAt ?: return
            val next = computeNextOccurrenceMillis(reminder, base, System.currentTimeMillis() + 1_000L)
            if (next != null) {
                ReminderAlarmScheduler.scheduleReminder(context, reminder.copy(dueAt = next), listId, dismissNotification = false)
            }
        }
    }
}

internal class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                // A crash during import may leave a half-written payload on disk. Restore it
                // before reading lists or scheduling anything.
                // Thousands of binder calls with many reminders: off the main thread, which
                // a receiver must give back quickly.
                val pending = goAsync()
                val app = context.applicationContext
                Thread {
                    try {
                        BackupStore.recoverIfNeeded(app)
                        ReminderAlarmScheduler.rescheduleAll(app)
                    } catch (_: Throwable) {
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
        }
    }
}
