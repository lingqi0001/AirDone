package com.todo.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executors

/** Refreshes the Reminders desktop widget and schedules the next boundary alarm. */
internal object DesktopWidgetRefresh {
    private val queueLock = Any()
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private var queued: java.util.concurrent.ScheduledFuture<*>? = null
    private val providers: List<Class<out BaseDesktopWidgetProvider>> = listOf(
        DesktopRemindersWidget::class.java,
    )

    fun request(context: Context) {
        val app = context.applicationContext
        synchronized(queueLock) {
            queued?.cancel(false)
            queued = worker.schedule({ refresh(app) }, 250, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
    }

    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = providers.associateWith { manager.getAppWidgetIds(ComponentName(context, it)) }
        ids.forEach { (provider, widgets) ->
            widgets.forEach { id ->
                try {
                    if (provider == DesktopRemindersWidget::class.java) {
                        updateRemindersWidget(context, manager, id)
                    }
                } catch (e: Exception) {
                    Log.e("DesktopWidgetRefresh", "Failed to update widget $id", e)
                }
            }
        }
        schedule(context, ids)
    }

    private fun schedule(context: Context, ids: Map<Class<out BaseDesktopWidgetProvider>, IntArray>) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, DesktopWidgetAlarmReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarms.cancel(pending)
        if (ids.values.all { it.isEmpty() }) return
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        var next = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        remindersWidgetNextChange(context, now, zone)?.let { t ->
            if (t > now && t < next) next = t + 50L
        }
        try {
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExact(AlarmManager.RTC, next, pending)
            else alarms.set(AlarmManager.RTC, next, pending)
        } catch (e: Exception) {
            Log.w("DesktopWidgetRefresh", "Unable to schedule widget refresh", e)
        }
    }

    const val ACTION_REFRESH = "com.chronotask.app.action.REFRESH_DESKTOP_WIDGETS"
}

class DesktopWidgetTimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        Thread {
            try { DesktopWidgetRefresh.refresh(context.applicationContext) }
            finally { result.finish() }
        }.start()
    }
}

class DesktopWidgetAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DesktopWidgetRefresh.ACTION_REFRESH) return
        val result = goAsync()
        Thread {
            try { DesktopWidgetRefresh.refresh(context.applicationContext) }
            finally { result.finish() }
        }.start()
    }
}
