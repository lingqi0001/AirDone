package com.moss.calendar.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.moss.calendar.CalendarLocaleFormatter
import com.moss.calendar.R
import com.moss.calendar.data.AlertOption
import com.moss.calendar.data.CalendarSectionGroup
import com.moss.calendar.data.RepeatOption
import com.moss.calendar.data.TravelTimeOption
import com.moss.calendar.theme.CalendarPalette
import java.time.DayOfWeek

@Composable
fun CalendarThemeMode.localizedLabel(): String = when (this) {
    CalendarThemeMode.SYSTEM -> stringResource(R.string.theme_system)
    CalendarThemeMode.DARK -> stringResource(R.string.theme_dark)
    CalendarThemeMode.LIGHT -> stringResource(R.string.theme_light)
}

@Composable
fun AlternateCalendarOption.localizedLabel(): String = when (this) {
    AlternateCalendarOption.OFF -> stringResource(R.string.alt_cal_off)
    AlternateCalendarOption.CHINESE_LUNAR -> stringResource(R.string.alt_cal_chinese_lunar)
    AlternateCalendarOption.HEBREW -> stringResource(R.string.alt_cal_hebrew)
    AlternateCalendarOption.ISLAMIC -> stringResource(R.string.alt_cal_islamic)
}

@Composable
fun SyncRangeOption.localizedLabel(): String = when (this) {
    SyncRangeOption.TWO_WEEKS -> stringResource(R.string.sync_2_weeks)
    SyncRangeOption.ONE_MONTH -> stringResource(R.string.sync_1_month)
    SyncRangeOption.THREE_MONTHS -> stringResource(R.string.sync_3_months)
    SyncRangeOption.SIX_MONTHS -> stringResource(R.string.sync_6_months)
    SyncRangeOption.ALL -> stringResource(R.string.sync_all)
}

@Composable
fun AllDayAlertOption.localizedLabel(): String = when (this) {
    AllDayAlertOption.NONE -> stringResource(R.string.none)
    AllDayAlertOption.ON_DAY_9AM -> stringResource(R.string.allday_alert_on_day)
    AllDayAlertOption.ONE_DAY_BEFORE_9AM -> stringResource(R.string.allday_alert_1d_before)
    AllDayAlertOption.TWO_DAYS_BEFORE_9AM -> stringResource(R.string.allday_alert_2d_before)
    AllDayAlertOption.ONE_WEEK_BEFORE -> stringResource(R.string.alert_1w)
}

@Composable
fun NewEventDurationOption.localizedLabel(): String = when (this) {
    NewEventDurationOption.MIN_15 -> stringResource(R.string.dur_15m)
    NewEventDurationOption.MIN_25 -> stringResource(R.string.dur_25m)
    NewEventDurationOption.MIN_30 -> stringResource(R.string.dur_30m)
    NewEventDurationOption.MIN_45 -> stringResource(R.string.dur_45m)
    NewEventDurationOption.MIN_50 -> stringResource(R.string.dur_50m)
    NewEventDurationOption.MIN_55 -> stringResource(R.string.dur_55m)
    NewEventDurationOption.HOUR_1 -> stringResource(R.string.dur_1h)
    NewEventDurationOption.HOUR_1_30 -> stringResource(R.string.dur_1h30m)
    NewEventDurationOption.HOUR_2 -> stringResource(R.string.dur_2h)
}

@Composable
fun StartWeekOption.localizedLabel(): String = when (this) {
    StartWeekOption.SYSTEM -> "${stringResource(R.string.settings_system_setting)} (${CalendarLocaleFormatter.formatWeekdayFull(DayOfWeek.SUNDAY)})"
    else -> CalendarLocaleFormatter.formatWeekdayFull(dayOfWeek)
}

@Composable
fun RepeatOption.localizedLabel(): String = when (this) {
    RepeatOption.NEVER -> stringResource(R.string.repeat_never)
    RepeatOption.DAILY -> stringResource(R.string.repeat_daily)
    RepeatOption.WEEKLY -> stringResource(R.string.repeat_weekly)
    RepeatOption.BIWEEKLY -> stringResource(R.string.repeat_biweekly)
    RepeatOption.MONTHLY -> stringResource(R.string.repeat_monthly)
    RepeatOption.YEARLY -> stringResource(R.string.repeat_yearly)
}

@Composable
fun AlertOption.localizedLabel(): String = when (this) {
    AlertOption.NONE -> stringResource(R.string.none)
    AlertOption.AT_TIME -> stringResource(R.string.alert_at_time)
    AlertOption.MIN_5 -> stringResource(R.string.alert_5m)
    AlertOption.MIN_10 -> stringResource(R.string.alert_10m)
    AlertOption.MIN_15 -> stringResource(R.string.alert_15m)
    AlertOption.MIN_30 -> stringResource(R.string.alert_30m)
    AlertOption.HOUR_1 -> stringResource(R.string.alert_1h)
    AlertOption.HOUR_2 -> stringResource(R.string.alert_2h)
    AlertOption.DAY_1 -> stringResource(R.string.alert_1d)
    AlertOption.DAY_2 -> stringResource(R.string.alert_2d)
    AlertOption.WEEK_1 -> stringResource(R.string.alert_1w)
}

@Composable
fun TravelTimeOption.localizedLabel(): String = when (this) {
    TravelTimeOption.NONE -> stringResource(R.string.none)
    TravelTimeOption.MIN_5 -> stringResource(R.string.dur_5m)
    TravelTimeOption.MIN_15 -> stringResource(R.string.dur_15m)
    TravelTimeOption.MIN_30 -> stringResource(R.string.dur_30m)
    TravelTimeOption.HOUR_1 -> stringResource(R.string.dur_1h)
    TravelTimeOption.HOUR_1_30 -> stringResource(R.string.dur_1h30m)
    TravelTimeOption.HOUR_2 -> stringResource(R.string.dur_2h)
}

@Composable
fun CalendarSectionGroup.localizedTitle(): String = when (this) {
    CalendarSectionGroup.ICLOUD -> "iCloud"
    CalendarSectionGroup.OTHER -> stringResource(R.string.other)
}

@Composable
fun localizedColorName(color: Color, fallback: String): String = when (color) {
    CalendarPalette.Red -> stringResource(R.string.color_red)
    CalendarPalette.Orange -> stringResource(R.string.color_orange)
    CalendarPalette.Yellow -> stringResource(R.string.color_yellow)
    CalendarPalette.Green -> stringResource(R.string.color_green)
    CalendarPalette.Blue -> stringResource(R.string.color_blue)
    CalendarPalette.Purple -> stringResource(R.string.color_purple)
    CalendarPalette.Brown -> stringResource(R.string.color_brown)
    else -> fallback
}
