package com.todo.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun useAlarmClock(r: ListReminder, enhanced: Boolean): Boolean =
    r.dateEnabled && r.timeEnabled && r.dueAt != null && !r.completed && (r.urgent || enhanced)

internal fun alarmEntries(lists: List<UserList>): Map<String, Pair<String, ListReminder>> = buildMap {
    for (list in lists) for (r in list.reminders) {
        if (r.completed) continue
        if (r.dateEnabled && r.dueAt != null) put(r.id, list.id to r.copy(subtasks = emptyList()))
        for (child in r.subtasks) {
            val detail = child.details ?: continue
            if (!child.completed && detail.dateEnabled && detail.dueAt != null) {
                put(child.id, list.id to detail.copy(id = child.id, title = child.title, completed = false))
            }
        }
    }
}

internal const val MAX_RECOVERY_AGE = 24 * 60 * 60 * 1000L

internal fun matchesPendingOccurrence(r: ListReminder, planned: Long): Boolean {
    val due = r.dueAt ?: return false
    if (planned <= 0L || r.completed || !r.dateEnabled || r.ringsAsAlarm) return false
    return computeNextOccurrenceMillis(r, due, planned - 1L) == planned
}

internal fun shouldRecover(r: ListReminder, planned: Long, now: Long): Boolean =
    planned in (now - MAX_RECOVERY_AGE)..now && matchesPendingOccurrence(r, planned)

/** Only locally armed main notifications qualify for recovery. Never notify every overdue
 * item in a newly imported list. A late OS broadcast and a foreground recovery share one claim. */
internal object ReminderDelivery {
    private const val PREFIX = "pending/"
    private const val TEST_ID = "airdone-notification-test"
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshLock = Mutex()

    fun prefs(context: Context) = context.applicationContext.getSharedPreferences("reminder_delivery", Context.MODE_PRIVATE)
    fun enhanced(context: Context) = prefs(context).getBoolean("enhanced", false)
    fun canExact(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    fun setEnhanced(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("enhanced", enabled).apply()
        onResume(context.applicationContext, refresh = true)
    }

    @Synchronized fun armed(context: Context, id: String, planned: Long, success: Boolean) {
        val edit = prefs(context).edit().putLong(PREFIX + id, planned)
        if (!success) edit.putLong("failedAt", System.currentTimeMillis())
        edit.apply()
    }

    @Synchronized fun forget(context: Context, id: String) {
        val settings = prefs(context)
        if (settings.contains(PREFIX + id)) settings.edit().remove(PREFIX + id).apply()
    }

    @Synchronized fun post(context: Context, listId: String, r: ListReminder, planned: Long, recovered: Boolean) {
        val store = prefs(context)
        val key = PREFIX + r.id
        if (store.getLong(key, 0) != planned || !matchesPendingOccurrence(r, planned)) return
        val now = System.currentTimeMillis()
        val posted = ReminderAlarmScheduler.deliverNotification(context, r.id, listId, r.title, r.notes, false, null)
        val edit = store.edit().putLong("planned", planned).putLong("received", now)
            .putBoolean("recovered", recovered).putBoolean("posted", posted)
        if (posted) edit.remove(key)
        edit.apply()
    }

    fun onResume(context: Context, refresh: Boolean = false) {
        val app = context.applicationContext
        worker.launch {
            refreshLock.withLock {
                val store = prefs(app)
                val now = System.currentTimeMillis()
                val exact = canExact(app)
                val changed = store.getBoolean("exact", exact) != exact
                store.edit().putBoolean("exact", exact).apply()
                val pending = store.all.filter { (k, v) -> k.startsWith(PREFIX) && v is Long && v <= now }
                if (!refresh && !changed && pending.isEmpty()) return@withLock
                val lists = UserListStore.load(app)
                val current = alarmEntries(lists)
                for ((key, value) in pending) {
                    val id = key.removePrefix(PREFIX)
                    val entry = current[id]
                    val planned = value as Long
                    if (entry != null && shouldRecover(entry.second, planned, now)) {
                        post(app, entry.first, entry.second, planned, recovered = true)
                    } else synchronized(this@ReminderDelivery) {
                        if (store.getLong(key, 0) == planned) forget(app, id)
                    }
                }
                if (refresh || changed) {
                    for ((_, entry) in current) {
                        val (listId, r) = entry
                        if ((changed || useAlarmClock(r, true) && !r.ringsAsAlarm) &&
                            ((r.dueAt ?: continue) > now || r.repeatRule?.isActive == true)) {
                            ReminderAlarmScheduler.scheduleReminder(app, r, listId, dismissNotification = false)
                        }
                    }
                }
            }
        }
    }

    fun scheduleTest(context: Context): Boolean {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        val at = System.currentTimeMillis() + 60_000L
        val operation = ReminderAlarmScheduler.buildBroadcastPendingIntent(
            context, ReminderAlarmScheduler.ACTION_TEST, TEST_ID.hashCode(), TEST_ID, null,
            "", "", urgent = false, triggerAt = at,
        )
        val details = if (enhanced(context)) Intent(context, MainActivity::class.java) else null
        val ok = ReminderAlarmScheduler.scheduleExactOrFallback(context, manager, at, operation, details)
        prefs(context).edit().putLong("testAt", if (ok) at else 0L).remove("testReceived").remove("testPosted").apply()
        return ok
    }

    fun receiveTest(context: Context, at: Long) {
        val store = prefs(context)
        if (at <= 0L || store.getLong("testAt", 0) != at) return
        val posted = ReminderAlarmScheduler.deliverNotification(
            context, TEST_ID, null, context.getString(R.string.delivery_test_title),
            context.getString(R.string.delivery_test_body), false, TEST_ID,
        )
        store.edit().putLong("testReceived", System.currentTimeMillis()).putBoolean("testPosted", posted).apply()
    }
}
