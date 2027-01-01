# Android reminder delivery

The phone app targets API 37 and supports API 29 and above. Open **Settings → Notifications and alarms** to inspect permissions, run a one-minute delivery check, and review the most recent result.

## Permission and scheduling decisions

- All supported versions have [notification channels](https://developer.android.com/develop/ui/compose/notifications/channels). Check the app switch and the standard and urgent channels separately. Android 13+ also requires [POST_NOTIFICATIONS](https://developer.android.com/develop/ui/compose/notifications/notification-permission). The settings page can request it again or open the system notification page.
- Android 12+ requires [special access to exact alarms](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms) for this app. New installs on Android 14+ can start without it. Check `canScheduleExactAlarms()` at scheduling time and fall back to inexact alarms if denied. The phone app uses `SCHEDULE_EXACT_ALARM` and does not require `USE_EXACT_ALARM`.
- The default timing API is `setExactAndAllowWhileIdle` when available. With explicit opt-in and exact access, timed standard reminders can use [system alarm-clock scheduling](https://developer.android.com/reference/android/app/AlarmManager#setAlarmClock(android.app.AlarmManager.AlarmClockInfo,%20android.app.PendingIntent)). This can show the next alarm in system UI. Delivery stays on the standard notification channel. Early notifications and all-day reminders keep their original scheduling mode.
- [Full-screen notifications](https://developer.android.com/about/versions/14/behavior-changes-14#secure-fsi) and Do Not Disturb access apply to urgent alarms only. The notification policy declaration makes the optional system access page available. The app does not change the global interruption filter.
- Check [background restrictions](https://developer.android.com/topic/performance/background-optimization) separately from [battery optimization](https://developer.android.com/training/monitoring-device-state/doze-standby). The app opens system settings and does not request a blanket exemption. Vendor autostart controls vary by device and are not a standard runtime permission.

## Device-specific checks

After a local save successfully schedules a new or changed reminder time, AirDone offers a one-time background settings guide for the device families below. Other devices see the guide only if Android reports restricted background activity. It waits for the editor and notification request to close, and skips the guide if app notifications or the relevant channel are disabled. A later eligible save can still show it. Sync, boot and automatic rescheduling do not trigger the prompt.

Opening settings or dismissing the guide leaves the saved reminder intact. The same shortcut remains under **Notifications and alarms → Background activity**. Vendor screens are best-effort shortcuts and fall back to app details. Showing the guide does not establish that autostart is enabled.

| Device | Review if notifications are delayed |
| --- | --- |
| Xiaomi, Redmi, POCO | [Background autostart](https://www.mi.com/global/support/faq/details/KA-497677/) and [battery settings](https://www.mi.com/global/support/faq/details/KA-538010/) |
| Samsung | [Sleeping and deep sleeping apps](https://www.samsung.com/ca/support/mobile-devices/galaxy-phone-sleeping-apps/) |
| Huawei, HONOR | [App launch management](https://www.honor.com/global/support/content/en-us00685514/) and [background activity](https://consumer.huawei.com/en/support/content/en-us00414587/) |
| OPPO, OnePlus, realme | [App battery management](https://support.oppo.com/en/answer/?aid=2167255) and [auto launch](https://service.oneplus.com/content/dam/support/user-manuals/common/OxygenOS_14.0_User_Manual.pdf) where available |
| vivo, iQOO | [Background power usage](https://bbs.vivo.com/in/thread/11952) and autostart where available |

## Lock-screen verification

On a fresh install, save a date-only item and check that no background guide opens. Save a future timed item, dismiss the guide and relaunch. Saving another timed item should not show it again. Check the manual shortcut, including the fallback on devices without the vendor activity.

1. Allow notifications and the standard channel. Run the one-minute test, immediately lock the phone, and leave the app in the background. Do not force-stop it. Open the page afterward and compare scheduled time with callback time. A posted notification means Android accepted the request. It does not prove the user saw or heard it.
2. Repeat with exact alarm access enabled, then with system alarm timing enabled. Check whether a status-bar alarm indicator appears. A standard reminder should never open the full-screen alarm.
3. Create a local timed item and separately an item on an Apple device. Confirm the latter appears on Android before its due time to isolate delivery from synchronization.
4. Complete or delete a pending item, then reopen the app after its scheduled time. It must not notify. For a valid missed standard reminder, foreground recovery consults local pending times for up to 24 hours. Reopening the app must not post that occurrence again. The diagnostic test itself never uses recovery.
5. Verify that unrelated sync changes do not cancel a notification already in the shade. Recheck after reboot, clock changes and time zone changes.
