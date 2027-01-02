package com.moss.calendar.sync

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.Notification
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
import com.moss.calendar.MainActivity
import com.moss.calendar.data.AlertOption
import com.moss.calendar.data.CalendarEventItem
import com.moss.calendar.data.CalendarReminderItem
import java.time.ZoneId
import java.time.ZonedDateTime

data class CalendarAlarmCapabilityStatus(
    val deviceName: String,
    val notificationsGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val overlayGranted: Boolean,
    val miuiBackgroundPopupGranted: Boolean,
    val miuiLockScreenGranted: Boolean,
    val dndPolicyAccessGranted: Boolean,
    val isMiuiDevice: Boolean,
) {
    val miuiPermissionsGranted: Boolean
        get() = miuiBackgroundPopupGranted && miuiLockScreenGranted

    val canSetExactUrgentAlarm: Boolean
        get() = notificationsGranted && exactAlarmGranted && fullScreenIntentGranted && overlayGranted && miuiPermissionsGranted

    val missingCount: Int
        get() = listOf(
            notificationsGranted,
            exactAlarmGranted,
            fullScreenIntentGranted,
            overlayGranted,
            miuiPermissionsGranted,
        ).count { !it }
}

object CalendarAlarmScheduler {
    private const val CHANNEL_STANDARD = "calendar_events_standard"
    private const val CHANNEL_URGENT = "calendar_reminders_urgent"

    const val ACTION_FIRE_ALARM = "com.moss.calendar.action.FIRE_ALARM"
    const val EXTRA_ITEM_ID = "extra_item_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_URGENT = "extra_urgent"

    private const val MIUI_OP_SHOW_WHEN_LOCKED = 10020
    private const val MIUI_OP_BACKGROUND_START_ACTIVITY = 10021
    private const val MIUI_ACTION_APP_PERM_EDITOR = "miui.intent.action.APP_PERM_EDITOR"
    private const val MIUI_SECURITY_CENTER = "com.miui.securitycenter"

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

    fun isMiuiDevice(context: Context): Boolean {
        val maker = Build.MANUFACTURER.orEmpty().lowercase()
        if (maker != "xiaomi" && maker != "redmi" && maker != "poco") return false
        val pm = context.packageManager
        return miuiPermEditorIntents(context).any { pm.resolveActivity(it, 0) != null }
    }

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

    fun inspectCapabilities(context: Context): CalendarAlarmCapabilityStatus {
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
        val isMiui = isMiuiDevice(context)
        return CalendarAlarmCapabilityStatus(
            deviceName = resolveDeviceName(context),
            notificationsGranted = notificationsGranted,
            exactAlarmGranted = exactAlarmGranted,
            fullScreenIntentGranted = fullScreenIntentGranted,
            overlayGranted = Settings.canDrawOverlays(context),
            miuiBackgroundPopupGranted = isMiuiOpAllowed(context, MIUI_OP_BACKGROUND_START_ACTIVITY),
            miuiLockScreenGranted = isMiuiOpAllowed(context, MIUI_OP_SHOW_WHEN_LOCKED),
            dndPolicyAccessGranted = nm?.isNotificationPolicyAccessGranted == true,
            isMiuiDevice = isMiui,
        )
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startOrFallbackAppDetails(context, intent)
    }

    fun openExactAlarmSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            appDetailsIntent(context)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startOrFallbackAppDetails(context, intent)
    }

    fun openFullScreenIntentSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            appDetailsIntent(context)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startOrFallbackAppDetails(context, intent)
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startOrFallbackAppDetails(context, intent)
    }

    fun openMiuiPermissionSettings(context: Context) {
        val pm = context.packageManager
        val target = miuiPermEditorIntents(context)
            .firstOrNull { pm.resolveActivity(it, 0) != null }
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        if (target == null || runCatching { context.startActivity(target) }.isFailure) {
            runCatching { context.startActivity(appDetailsIntent(context)) }
        }
    }

    fun openNextMissingPermissionSettings(context: Context, status: CalendarAlarmCapabilityStatus) {
        when {
            !status.notificationsGranted -> openNotificationSettings(context)
            !status.exactAlarmGranted -> openExactAlarmSettings(context)
            !status.fullScreenIntentGranted -> openFullScreenIntentSettings(context)
            !status.overlayGranted -> openOverlaySettings(context)
            !status.miuiPermissionsGranted -> openMiuiPermissionSettings(context)
            else -> openNotificationSettings(context)
        }
    }

    private fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    private fun startOrFallbackAppDetails(context: Context, intent: Intent) {
        if (runCatching { context.startActivity(intent) }.isFailure) {
            runCatching { context.startActivity(appDetailsIntent(context)) }
        }
    }

    fun ensureNotificationChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_STANDARD) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_STANDARD,
                    "日历日程与提醒",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "用于日程开始前与提醒事项的常规通知"
                },
            )
        }
        if (nm.getNotificationChannel(CHANNEL_URGENT) == null) {
            val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_URGENT,
                    "紧急闹钟提醒",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "用于紧急提醒事项的高优先级闹钟通知"
                    enableVibration(true)
                    setBypassDnd(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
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

    fun scheduleEventAlarm(context: Context, event: CalendarEventItem) {
        cancelAlarm(context, "ev_${event.id}")
        val minutesBefore = event.alert.minutesBefore ?: return
        if (event.alert == AlertOption.NONE || event.isDeclined) return
        val zone = ZoneId.systemDefault()
        val startZdt = if (event.allDay) {
            event.date.atTime(9, 0).atZone(zone)
        } else {
            ZonedDateTime.of(event.date, event.startTime, zone)
        }
        val triggerAt = startZdt.minusMinutes(minutesBefore.toLong()).toInstant().toEpochMilli()
        if (triggerAt <= System.currentTimeMillis()) return
        scheduleInternal(
            context = context,
            itemId = "ev_${event.id}",
            title = event.title,
            body = event.location.ifBlank { event.alert.label },
            triggerAtMillis = triggerAt,
            urgent = false,
        )
    }

    fun scheduleReminderAlarm(context: Context, reminder: CalendarReminderItem) {
        cancelAlarm(context, "rem_${reminder.id}")
        if (reminder.isCompleted) return
        val time = reminder.time ?: return
        if (!reminder.hasTime) return
        val triggerAt = ZonedDateTime.of(reminder.date, time, ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (triggerAt <= System.currentTimeMillis()) return
        scheduleInternal(
            context = context,
            itemId = "rem_${reminder.id}",
            title = reminder.title,
            body = reminder.notes.ifBlank { if (reminder.isUrgent) "紧急提醒事项" else "提醒事项" },
            triggerAtMillis = triggerAt,
            urgent = reminder.isUrgent,
        )
    }

    fun cancelAlarm(context: Context, itemId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, CalendarAlarmReceiver::class.java).apply {
            action = ACTION_FIRE_ALARM
        }
        val pending = PendingIntent.getBroadcast(
            context,
            itemId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    private fun scheduleInternal(
        context: Context,
        itemId: String,
        title: String,
        body: String,
        triggerAtMillis: Long,
        urgent: Boolean,
    ) {
        ensureNotificationChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val broadcastIntent = Intent(context, CalendarAlarmReceiver::class.java).apply {
            action = ACTION_FIRE_ALARM
            putExtra(EXTRA_ITEM_ID, itemId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_URGENT, urgent)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            itemId.hashCode(),
            broadcastIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        runCatching {
            if (urgent && canExact) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    itemId.hashCode() xor 0x1357,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                    pending,
                )
            } else if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        }
    }

    @SuppressLint("MissingPermission")
    internal fun deliverNotification(
        context: Context,
        itemId: String,
        title: String,
        body: String,
        urgent: Boolean,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureNotificationChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val contentIntent = PendingIntent.getActivity(
            context,
            itemId.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val channelId = if (urgent) CHANNEL_URGENT else CHANNEL_STANDARD
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title.ifBlank { "日历提醒" })
            .setContentText(body)
            .setPriority(if (urgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (urgent) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        if (urgent) {
            builder.setFullScreenIntent(contentIntent, true)
        }
        nm.notify(itemId.hashCode(), builder.build())
    }
}

class CalendarAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CalendarAlarmScheduler.ACTION_FIRE_ALARM) return
        val itemId = intent.getStringExtra(CalendarAlarmScheduler.EXTRA_ITEM_ID) ?: return
        val title = intent.getStringExtra(CalendarAlarmScheduler.EXTRA_TITLE).orEmpty()
        val body = intent.getStringExtra(CalendarAlarmScheduler.EXTRA_BODY).orEmpty()
        val urgent = intent.getBooleanExtra(CalendarAlarmScheduler.EXTRA_URGENT, false)
        CalendarAlarmScheduler.deliverNotification(context, itemId, title, body, urgent)
    }
}
