package com.moss.calendar.sync

import com.moss.calendar.data.CalendarEventItem
import com.moss.calendar.data.RepeatOption
import java.net.HttpURLConnection
import java.net.URI
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Fetches and parses RFC 5545 iCalendar (`.ics` / `webcal://`) subscription feeds,
 * including Apple's official holiday feeds (e.g. `https://calendars.icloud.com/holidays/cn_zh.ics`).
 */
object IcsSubscriptionSync {
    private val basicDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val basicDateTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val normalized = when {
            trimmed.startsWith("webcal://", ignoreCase = true) -> "https://" + trimmed.substring(9)
            trimmed.startsWith("webcals://", ignoreCase = true) -> "https://" + trimmed.substring(10)
            else -> trimmed
        }
        if (normalized.equals("https://", ignoreCase = true) || normalized.equals("http://", ignoreCase = true)) {
            return null
        }
        return runCatching {
            val uri = URI(normalized)
            val scheme = uri.scheme?.lowercase()
            if ((scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()) normalized else null
        }.getOrNull()
    }

    fun fetchAndParse(
        calendarId: String,
        rawUrl: String,
        targetZone: ZoneId = ZoneId.systemDefault(),
    ): List<CalendarEventItem> {
        val url = normalizeUrl(rawUrl) ?: error("无效的订阅地址")
        val text = downloadText(url)
        return parse(calendarId, text, targetZone)
    }

    private fun downloadText(initialUrl: String): String {
        var current = initialUrl
        repeat(5) {
            val conn = (URI(current).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("Accept", "text/calendar, text/plain, */*")
                setRequestProperty("User-Agent", "Calendar-Android/0.1 (Skykeep ICS Sync)")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: error("重定向缺少地址")
                    current = normalizeUrl(URI(current).resolve(location).toString())
                        ?: error("无效的重定向地址")
                } else if (code in 200..299) {
                    return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    error("订阅服务器返回 HTTP $code")
                }
            } finally {
                conn.disconnect()
            }
        }
        error("订阅地址重定向次数过多")
    }

    internal fun parse(
        calendarId: String,
        rawIcs: String,
        targetZone: ZoneId = ZoneId.systemDefault(),
    ): List<CalendarEventItem> {
        val lines = unfoldLines(rawIcs)
        val result = mutableListOf<CalendarEventItem>()
        var inEvent = false
        var uid: String? = null
        var summary: String? = null
        var description: String? = null
        var location: String? = null
        var url: String? = null
        var dtStart: ParsedDateTime? = null
        var dtEnd: ParsedDateTime? = null
        var rrule: String? = null

        fun flushEvent() {
            val start = dtStart ?: return
            val title = unescapeIcs(summary.orEmpty()).trim()
            if (title.isEmpty()) return
            val notes = unescapeIcs(description.orEmpty()).trim()
            val loc = unescapeIcs(location.orEmpty()).trim()
            val link = url.orEmpty().trim()
            val repeat = parseRepeat(rrule)
            val baseId = "ics_${calendarId}_${uid?.trim().orEmpty().ifEmpty { "${start.date}_$title" }}"

            if (start.allDay) {
                val exclusiveEnd = dtEnd?.date?.takeIf { it.isAfter(start.date) } ?: start.date.plusDays(1)
                val totalDays = ChronoUnit.DAYS.between(start.date, exclusiveEnd).coerceIn(1L, 31L)
                for (offset in 0 until totalDays) {
                    val day = start.date.plusDays(offset)
                    val id = if (totalDays == 1L) baseId else "${baseId}_d$offset"
                    result.add(
                        CalendarEventItem(
                            id = id,
                            calendarId = calendarId,
                            title = title,
                            date = day,
                            startTime = LocalTime.MIDNIGHT,
                            endTime = LocalTime.of(23, 59),
                            allDay = true,
                            repeat = if (totalDays == 1L) repeat else RepeatOption.NEVER,
                            location = loc,
                            notes = notes,
                            url = link,
                        ),
                    )
                }
            } else {
                val endTime = dtEnd?.time ?: start.time.plusHours(1)
                result.add(
                    CalendarEventItem(
                        id = baseId,
                        calendarId = calendarId,
                        title = title,
                        date = start.date,
                        startTime = start.time,
                        endTime = if (endTime.isAfter(start.time)) endTime else start.time.plusHours(1),
                        allDay = false,
                        repeat = repeat,
                        location = loc,
                        notes = notes,
                        url = link,
                    ),
                )
            }
        }

        for (line in lines) {
            when {
                line.equals("BEGIN:VEVENT", ignoreCase = true) -> {
                    inEvent = true
                    uid = null
                    summary = null
                    description = null
                    location = null
                    url = null
                    dtStart = null
                    dtEnd = null
                    rrule = null
                }
                line.equals("END:VEVENT", ignoreCase = true) -> {
                    if (inEvent) flushEvent()
                    inEvent = false
                }
                inEvent -> {
                    val colon = line.indexOf(':')
                    if (colon <= 0) continue
                    val left = line.substring(0, colon)
                    val value = line.substring(colon + 1)
                    val parts = left.split(';')
                    val propName = parts[0].uppercase()
                    val params = parts.drop(1).associate { token ->
                        val eq = token.indexOf('=')
                        if (eq > 0) {
                            token.substring(0, eq).uppercase() to token.substring(eq + 1)
                        } else {
                            token.uppercase() to ""
                        }
                    }
                    when (propName) {
                        "UID" -> uid = value
                        "SUMMARY" -> summary = value
                        "DESCRIPTION" -> description = value
                        "LOCATION" -> location = value
                        "URL" -> url = value
                        "RRULE" -> rrule = value
                        "DTSTART" -> dtStart = parseDateTime(value, params, targetZone)
                        "DTEND" -> dtEnd = parseDateTime(value, params, targetZone)
                    }
                }
            }
        }
        return result
    }

    private data class ParsedDateTime(
        val date: LocalDate,
        val time: LocalTime,
        val allDay: Boolean,
    )

    private fun parseDateTime(
        rawValue: String,
        params: Map<String, String>,
        targetZone: ZoneId,
    ): ParsedDateTime? {
        val value = rawValue.trim()
        if (value.isEmpty()) return null
        val isDateOnly = params["VALUE"]?.equals("DATE", ignoreCase = true) == true ||
            (value.length == 8 && value.all { it.isDigit() })
        return runCatching {
            if (isDateOnly) {
                val date = LocalDate.parse(value.take(8), basicDateFmt)
                ParsedDateTime(date = date, time = LocalTime.MIDNIGHT, allDay = true)
            } else if (value.endsWith("Z", ignoreCase = true)) {
                val ldt = LocalDateTime.parse(value.dropLast(1), basicDateTimeFmt)
                val zdt = ZonedDateTime.of(ldt, ZoneOffset.UTC).withZoneSameInstant(targetZone)
                ParsedDateTime(date = zdt.toLocalDate(), time = zdt.toLocalTime(), allDay = false)
            } else {
                val ldt = LocalDateTime.parse(value.take(15), basicDateTimeFmt)
                val tzid = params["TZID"]?.let { rawTz ->
                    runCatching { ZoneId.of(rawTz) }.getOrNull()
                }
                val zdt = if (tzid != null) {
                    ZonedDateTime.of(ldt, tzid).withZoneSameInstant(targetZone)
                } else {
                    ZonedDateTime.of(ldt, targetZone)
                }
                ParsedDateTime(date = zdt.toLocalDate(), time = zdt.toLocalTime(), allDay = false)
            }
        }.getOrNull()
    }

    private fun parseRepeat(rrule: String?): RepeatOption {
        if (rrule.isNullOrBlank()) return RepeatOption.NEVER
        val kv = rrule.split(';').associate { part ->
            val eq = part.indexOf('=')
            if (eq > 0) part.substring(0, eq).uppercase() to part.substring(eq + 1).uppercase()
            else part.uppercase() to ""
        }
        val freq = kv["FREQ"] ?: return RepeatOption.NEVER
        val interval = kv["INTERVAL"]?.toIntOrNull() ?: 1
        return when (freq) {
            "DAILY" -> RepeatOption.DAILY
            "WEEKLY" -> if (interval == 2) RepeatOption.BIWEEKLY else RepeatOption.WEEKLY
            "MONTHLY" -> RepeatOption.MONTHLY
            "YEARLY" -> RepeatOption.YEARLY
            else -> RepeatOption.NEVER
        }
    }

    private fun unfoldLines(raw: String): List<String> {
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        val out = mutableListOf<String>()
        for (line in normalized.split('\n')) {
            if ((line.startsWith(' ') || line.startsWith('\t')) && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + line.substring(1)
            } else if (line.isNotEmpty()) {
                out.add(line)
            }
        }
        return out
    }

    private fun unescapeIcs(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    ',' -> sb.append(',')
                    ';' -> sb.append(';')
                    '\\' -> sb.append('\\')
                    else -> sb.append(value[i + 1])
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
