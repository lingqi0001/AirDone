package com.moss.calendar

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import java.time.LocalDate

/**
 * Dynamically switches the launcher activity-alias to match today's (dayOfWeek, dayOfMonth).
 * Because each alias's adaptive icon foreground uses a <layer-list> referencing localized
 * weekday drawables (drawable-xxhdpi for EN "Sun".."Sat", drawable-zh-xxhdpi for ZH "周日".."周六")
 * plus day-number drawables ("1".."31"), the icon automatically follows the system language
 * AND updates whenever the date changes.
 */
object DynamicCalendarIconManager {
    private const val PREFS_NAME = "calendar_dynamic_icon_prefs"
    private const val KEY_ACTIVE_ALIAS = "active_alias"
    private const val DEFAULT_ALIAS = "com.moss.calendar.CalendarLauncher_w4_d31"

    fun aliasNameFor(date: LocalDate): String {
        val dow = date.dayOfWeek.value // 1=Mon .. 7=Sun
        val day = "%02d".format(date.dayOfMonth)
        return "com.moss.calendar.CalendarLauncher_w${dow}_d$day"
    }

    fun syncIcon(context: Context, date: LocalDate = LocalDate.now()) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val targetAlias = aliasNameFor(date)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentAlias = prefs.getString(KEY_ACTIVE_ALIAS, DEFAULT_ALIAS) ?: DEFAULT_ALIAS

        val targetComponent = ComponentName(appContext, targetAlias)
        val targetState = runCatching { pm.getComponentEnabledSetting(targetComponent) }.getOrNull()
        val isTargetAlreadyEnabled = targetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (targetAlias == DEFAULT_ALIAS && targetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        if (currentAlias == targetAlias && isTargetAlreadyEnabled) {
            return
        }

        // Enable the new alias FIRST so the launcher never drops the shortcut.
        runCatching {
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }

        // Disable the previously active alias (and default alias if different).
        val toDisable = buildSet {
            if (currentAlias != targetAlias) add(currentAlias)
            if (DEFAULT_ALIAS != targetAlias) add(DEFAULT_ALIAS)
        }
        toDisable.forEach { oldAlias ->
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(appContext, oldAlias),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }

        prefs.edit().putString(KEY_ACTIVE_ALIAS, targetAlias).apply()
    }
}
