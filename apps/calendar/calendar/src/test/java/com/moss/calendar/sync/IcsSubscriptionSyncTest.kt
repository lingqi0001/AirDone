package com.moss.calendar.sync

import com.moss.calendar.data.RepeatOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class IcsSubscriptionSyncTest {
    @Test
    fun normalizeUrlHandlesWebcalAndRejectsBareScheme() {
        assertEquals(
            "https://calendars.icloud.com/holidays/cn_zh.ics",
            IcsSubscriptionSync.normalizeUrl("webcal://calendars.icloud.com/holidays/cn_zh.ics"),
        )
        assertEquals(
            "https://example.com/feed.ics",
            IcsSubscriptionSync.normalizeUrl("  webcals://example.com/feed.ics  "),
        )
        assertNull(IcsSubscriptionSync.normalizeUrl("https://"))
        assertNull(IcsSubscriptionSync.normalizeUrl(""))
    }

    @Test
    fun parseUnfoldsLinesAndExpandsMultiDayHoliday() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:holiday-2027-01-01
            SUMMARY:元旦
            DESCRIPTION:法定节假
             日\, 休一天
            DTSTART;VALUE=DATE:20270101
            DTEND;VALUE=DATE:20270102
            END:VEVENT
            BEGIN:VEVENT
            UID:national-day-2027
            SUMMARY:国庆节
            DTSTART;VALUE=DATE:20271001
            DTEND;VALUE=DATE:20271004
            END:VEVENT
            BEGIN:VEVENT
            UID:weekly-standup
            SUMMARY:周会
            DTSTART:20270104T010000Z
            DTEND:20270104T020000Z
            RRULE:FREQ=WEEKLY;INTERVAL=2
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val events = IcsSubscriptionSync.parse("sub_cn", ics, ZoneId.of("Asia/Shanghai"))
        assertEquals(5, events.size)

        val newYear = events[0]
        assertEquals("元旦", newYear.title)
        assertEquals("法定节假日, 休一天", newYear.notes)
        assertEquals(LocalDate.of(2027, 1, 1), newYear.date)
        assertTrue(newYear.allDay)

        val nationalDay = events.filter { it.title == "国庆节" }
        assertEquals(3, nationalDay.size)
        assertEquals(
            listOf(
                LocalDate.of(2027, 10, 1),
                LocalDate.of(2027, 10, 2),
                LocalDate.of(2027, 10, 3),
            ),
            nationalDay.map { it.date },
        )

        val standup = events.last()
        assertEquals("周会", standup.title)
        assertFalse(standup.allDay)
        assertEquals(LocalDate.of(2027, 1, 4), standup.date)
        assertEquals(LocalTime.of(9, 0), standup.startTime)
        assertEquals(LocalTime.of(10, 0), standup.endTime)
        assertEquals(RepeatOption.BIWEEKLY, standup.repeat)
    }
}
