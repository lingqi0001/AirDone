package com.moss.calendar

import android.text.format.DateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/**
 * Locale-aware date, month, weekday, and time formatting across all 11 supported languages.
 */
object CalendarLocaleFormatter {

    fun isChinese(locale: Locale = Locale.getDefault()): Boolean =
        locale.language.equals("zh", ignoreCase = true)

    fun formatYear(year: Int, locale: Locale = Locale.getDefault()): String = when (locale.language.lowercase()) {
        "zh", "ja" -> "${year}年"
        "ko" -> "${year}년"
        else -> year.toString()
    }

    fun formatMonthFull(month: Int, locale: Locale = Locale.getDefault()): String {
        val m = Month.of(month.coerceIn(1, 12))
        if (isChinese(locale)) {
            return CHINESE_FULL_MONTHS[month.coerceIn(1, 12) - 1]
        }
        return m.getDisplayName(TextStyle.FULL_STANDALONE, locale)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    fun formatMonthShort(month: Int, locale: Locale = Locale.getDefault()): String {
        val m = Month.of(month.coerceIn(1, 12))
        return when (locale.language.lowercase()) {
            "zh", "ja" -> "${month}月"
            "ko" -> "${month}월"
            else -> m.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        }
    }

    fun formatYearMonth(ym: YearMonth, locale: Locale = Locale.getDefault()): String = when (locale.language.lowercase()) {
        "zh", "ja" -> "${ym.year}年${ym.monthValue}月"
        "ko" -> "${ym.year}년 ${ym.monthValue}월"
        else -> {
            val pattern = runCatching { DateFormat.getBestDateTimePattern(locale, "yMMM") }.getOrDefault("MMM yyyy")
            ym.atDay(1).format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    }

    fun formatDateMedium(date: LocalDate, locale: Locale = Locale.getDefault()): String = when (locale.language.lowercase()) {
        "zh", "ja" -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
        "ko" -> "${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일"
        else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    }

    fun formatDateWithWeekday(date: LocalDate, locale: Locale = Locale.getDefault()): String = when (locale.language.lowercase()) {
        "zh" -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日 ${formatWeekdayFull(date.dayOfWeek, locale)}"
        "ja" -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日(${formatWeekdayShort(date.dayOfWeek, locale)})"
        "ko" -> "${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일 ${formatWeekdayFull(date.dayOfWeek, locale)}"
        else -> {
            val pattern = runCatching { DateFormat.getBestDateTimePattern(locale, "yMMMdEEEE") }.getOrDefault("EEEE, MMM d, yyyy")
            date.format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    }

    fun formatDateWithWeekdayDash(date: LocalDate, locale: Locale = Locale.getDefault()): String = when (locale.language.lowercase()) {
        "zh" -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日 – ${formatWeekdayFull(date.dayOfWeek, locale)}"
        else -> formatDateWithWeekday(date, locale)
    }

    fun formatDateWithWeekdayDot(date: LocalDate, locale: Locale = Locale.getDefault()): String = when (locale.language.lowercase()) {
        "zh" -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日 · ${formatWeekdayFull(date.dayOfWeek, locale)}"
        else -> formatDateWithWeekday(date, locale)
    }

    fun formatWeekdayNarrow(dow: DayOfWeek, locale: Locale = Locale.getDefault()): String {
        if (isChinese(locale)) {
            return when (dow) {
                DayOfWeek.SUNDAY -> "日"
                DayOfWeek.MONDAY -> "一"
                DayOfWeek.TUESDAY -> "二"
                DayOfWeek.WEDNESDAY -> "三"
                DayOfWeek.THURSDAY -> "四"
                DayOfWeek.FRIDAY -> "五"
                DayOfWeek.SATURDAY -> "六"
            }
        }
        return dow.getDisplayName(TextStyle.NARROW_STANDALONE, locale)
    }

    fun formatWeekdayShort(dow: DayOfWeek, locale: Locale = Locale.getDefault()): String {
        if (isChinese(locale)) {
            return when (dow) {
                DayOfWeek.SUNDAY -> "周日"
                DayOfWeek.MONDAY -> "周一"
                DayOfWeek.TUESDAY -> "周二"
                DayOfWeek.WEDNESDAY -> "周三"
                DayOfWeek.THURSDAY -> "周四"
                DayOfWeek.FRIDAY -> "周五"
                DayOfWeek.SATURDAY -> "周六"
            }
        }
        return dow.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
    }

    fun formatWeekdayFull(dow: DayOfWeek, locale: Locale = Locale.getDefault()): String {
        if (isChinese(locale)) {
            return when (dow) {
                DayOfWeek.SUNDAY -> "星期日"
                DayOfWeek.MONDAY -> "星期一"
                DayOfWeek.TUESDAY -> "星期二"
                DayOfWeek.WEDNESDAY -> "星期三"
                DayOfWeek.THURSDAY -> "星期四"
                DayOfWeek.FRIDAY -> "星期五"
                DayOfWeek.SATURDAY -> "星期六"
            }
        }
        return dow.getDisplayName(TextStyle.FULL_STANDALONE, locale)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    fun weekdayNarrowHeaders(firstDayOfWeek: DayOfWeek, locale: Locale = Locale.getDefault()): List<Pair<DayOfWeek, String>> {
        val ordered = listOf(
            DayOfWeek.SUNDAY,
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY,
        )
        val startIdx = ordered.indexOf(firstDayOfWeek).coerceAtLeast(0)
        return (0 until 7).map { offset ->
            val dow = ordered[(startIdx + offset) % 7]
            dow to formatWeekdayNarrow(dow, locale)
        }
    }

    fun formatTimeShort(time: LocalTime, locale: Locale = Locale.getDefault()): String {
        if (isChinese(locale)) {
            val hour = time.hour
            val minute = time.minute
            val period = when (hour) {
                in 0..5 -> "凌晨"
                in 6..11 -> "上午"
                12 -> "中午"
                in 13..17 -> "下午"
                else -> "晚上"
            }
            val hour12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            return "$period $hour12:${minute.toString().padStart(2, '0')}"
        }
        return time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
    }

    fun formatHourAxisLabel(hour: Int, locale: Locale = Locale.getDefault()): String {
        if (isChinese(locale)) {
            return when (hour) {
                0 -> "凌晨 12时"
                in 1..5 -> "${hour}时"
                6 -> "早上 6时"
                7 -> "7时"
                8 -> "上午 8时"
                in 9..11 -> "${hour}时"
                12 -> "正午"
                13 -> "下午 1时"
                in 14..17 -> "${hour - 12}时"
                18 -> "晚上 6时"
                in 19..23 -> "${hour - 12}时"
                24 -> "凌晨 12时"
                else -> "${hour}时"
            }
        }
        if (locale.language.equals("en", ignoreCase = true)) {
            return when (hour) {
                0, 24 -> "12 AM"
                in 1..11 -> "$hour AM"
                12 -> "Noon"
                else -> "${hour - 12} PM"
            }
        }
        val h = hour % 24
        return "${h.toString().padStart(2, '0')}:00"
    }

    private val CHINESE_FULL_MONTHS = arrayOf(
        "一月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "十一月", "十二月",
    )
}
