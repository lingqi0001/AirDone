package com.moss.calendar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Keeps the dynamic calendar launcher icon synced across date rollovers, time/timezone adjustments,
 * locale changes, app updates, and device reboots.
 */
class CalendarDateChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> DynamicCalendarIconManager.syncIcon(context)
        }
    }
}
