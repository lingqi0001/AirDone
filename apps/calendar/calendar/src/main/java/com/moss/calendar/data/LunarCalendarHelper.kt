package com.moss.calendar.data

import android.icu.util.Calendar
import android.icu.util.ChineseCalendar
import android.icu.util.TimeZone
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * Chinese Lunar Calendar helper using Android ICU ChineseCalendar (minSdk 29+).
 * Uses a ThreadLocal ChineseCalendar instance plus ConcurrentHashMap memoization
 * so scrolling through months 1–12 and Year View hits O(1) memory cache with zero ICU allocations.
 */
object LunarCalendarHelper {
    private val stems = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    private val branches = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    private val zodiacs = arrayOf("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪")
    private val lunarMonths = arrayOf("正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月")
    private val lunarDays = arrayOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
    )

    private val chinaZoneId: ZoneId = ZoneId.of("Asia/Shanghai")
    private val chinaIcuTimeZone: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    private val threadLocalCal = ThreadLocal.withInitial {
        ChineseCalendar(chinaIcuTimeZone)
    }
    private val shortDayCache = ConcurrentHashMap<Long, String>(1024)
    private val fullMonthDayCache = ConcurrentHashMap<Long, String>(256)
    private val lunarFirstTypeCache = ConcurrentHashMap<Long, Int>(1024)
    private val ganZhiDateCache = ConcurrentHashMap<Long, String>(256)

    private fun fillChineseCal(date: LocalDate): ChineseCalendar {
        val cc = threadLocalCal.get() ?: ChineseCalendar(chinaIcuTimeZone).also { threadLocalCal.set(it) }
        cc.timeZone = chinaIcuTimeZone
        cc.timeInMillis = date.atTime(12, 0).atZone(chinaZoneId).toInstant().toEpochMilli()
        return cc
    }

    /** Short cell label: shows month name on 初一 (e.g. "冬月", "腊月", "正月"), otherwise day name ("初二".."三十"). */
    fun shortLunarDay(date: LocalDate): String {
        val key = date.toEpochDay()
        shortDayCache[key]?.let { return it }
        val computed = runCatching {
            val cc = fillChineseCal(date)
            val day = cc.get(Calendar.DAY_OF_MONTH)
            val month = cc.get(Calendar.MONTH)
            val isLeap = cc.get(ChineseCalendar.IS_LEAP_MONTH) == 1
            if (day == 1) {
                (if (isLeap) "闰" else "") + lunarMonths[month.coerceIn(0, 11)]
            } else {
                lunarDays[(day - 1).coerceIn(0, 29)]
            }
        }.getOrDefault("")
        shortDayCache[key] = computed
        return computed
    }

    /**
     * Returns lunar first-day marker type for Year View underlines:
     * 2 = 正月初一 (Lunar New Year, thick red bar),
     * 1 = other 农历初一 (thin red bar),
     * 0 = normal day.
     */
    fun lunarFirstDayType(date: LocalDate): Int {
        val key = date.toEpochDay()
        lunarFirstTypeCache[key]?.let { return it }
        val computed = runCatching {
            val cc = fillChineseCal(date)
            val day = cc.get(Calendar.DAY_OF_MONTH)
            if (day != 1) 0
            else {
                val month = cc.get(Calendar.MONTH)
                val isLeap = cc.get(ChineseCalendar.IS_LEAP_MONTH) == 1
                if (month == 0 && !isLeap) 2 else 1
            }
        }.getOrDefault(0)
        lunarFirstTypeCache[key] = computed
        return computed
    }

    /** Full lunar date for Search group headers, e.g. "冬月廿三", "正月初一". */
    fun fullLunarMonthDay(date: LocalDate): String {
        val key = date.toEpochDay()
        fullMonthDayCache[key]?.let { return it }
        val computed = runCatching {
            val cc = fillChineseCal(date)
            val day = cc.get(Calendar.DAY_OF_MONTH)
            val month = cc.get(Calendar.MONTH)
            val isLeap = cc.get(ChineseCalendar.IS_LEAP_MONTH) == 1
            (if (isLeap) "闰" else "") + lunarMonths[month.coerceIn(0, 11)] + lunarDays[(day - 1).coerceIn(0, 29)]
        }.getOrDefault("")
        fullMonthDayCache[key] = computed
        return computed
    }

    /** Gan-zhi + zodiac year name for a specific date (switches at Lunar New Year, 正月初一). */
    fun ganZhiYearName(date: LocalDate): String {
        val key = date.toEpochDay()
        ganZhiDateCache[key]?.let { return it }
        val computed = runCatching {
            val cc = fillChineseCal(date)
            val cycleIndex = (cc.get(Calendar.YEAR) - 1).coerceIn(0, 59)
            "${stems[cycleIndex % 10]}${branches[cycleIndex % 12]}${zodiacs[cycleIndex % 12]}年"
        }.getOrElse { ganZhiYearName(date.year) }
        ganZhiDateCache[key] = computed
        return computed
    }

    /** Gan-zhi + zodiac year name only, e.g. "丙午马年" for 2026. */
    fun ganZhiYearName(gregorianYear: Int): String {
        val offset = ((gregorianYear - 4) % 60 + 60) % 60
        val stem = stems[offset % 10]
        val branch = branches[offset % 12]
        val zodiac = zodiacs[offset % 12]
        return "$stem$branch${zodiac}年"
    }

    /** Gan-zhi + zodiac year subtitle for Year View, e.g. "丙午马年 — 农历初一" for 2026. */
    fun yearSubtitle(gregorianYear: Int): String = "${ganZhiYearName(gregorianYear)} — 农历初一"
}
