package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class NewReminderDraftTest {

    @Test
    fun blankTitleCannotSaveAndEmptyDraftHasNoChanges() {
        val draft = NewReminderDraft(targetListId = "reminders")
        assertFalse(draft.canSave)
        assertFalse(draft.hasChanges)

        val whitespaceDraft = draft.copy(title = "   \n ")
        assertFalse(whitespaceDraft.canSave)
        assertTrue(whitespaceDraft.hasChanges)

        val validDraft = draft.copy(title = "Buy milk")
        assertTrue(validDraft.canSave)
        assertTrue(validDraft.hasChanges)
    }

    @Test
    fun endDateNeverEarlierThanStartDate() {
        val start = LocalDate.of(2026, 11, 25)
        val earlier = LocalDate.of(2026, 11, 20)
        val later = LocalDate.of(2026, 12, 5)

        val clamped = NewReminderDraft(
            selectedDate = start,
            repeatEndDate = earlier,
        )
        assertEquals(start, clamped.effectiveEndDate())

        val preserved = NewReminderDraft(
            selectedDate = start,
            repeatEndDate = later,
        )
        assertEquals(later, preserved.effectiveEndDate())
    }

    @Test
    fun toReminderPreservesAllFieldsAndRoundTripsFromReminder() {
        val date = LocalDate.of(2026, 11, 25)
        val time = LocalTime.of(15, 0)
        val zoneId = "America/New_York"
        val draft = NewReminderDraft(
            title = "Team Sync",
            notes = "Bring design specs",
            url = "https://example.com",
            dateEnabled = true,
            selectedDate = date,
            timeEnabled = true,
            selectedTime = time,
            timeZoneId = zoneId,
            urgent = true,
            repeatPreset = RepeatPreset.Custom,
            customFrequency = CustomRepeatFrequency.Weekly,
            customInterval = 2,
            customWeekdays = setOf(DayOfWeek.MONDAY.value, DayOfWeek.WEDNESDAY.value),
            repeatEndType = RepeatEndType.OnDate,
            repeatEndDate = LocalDate.of(2026, 12, 31),
            targetListId = "work",
            priority = 2,
            flagged = true,
            sectionId = "sec-1",
        )

        val reminder = draft.toReminder(existingCreatedAt = 12345L)
        assertEquals("Team Sync", reminder.title)
        assertEquals("Bring design specs", reminder.notes)
        assertEquals("https://example.com", reminder.url)
        assertTrue(reminder.dateEnabled)
        assertTrue(reminder.timeEnabled)
        assertEquals(zoneId, reminder.timeZoneId)
        assertTrue(reminder.urgent)
        assertTrue(reminder.flagged)
        assertEquals(2, reminder.priority)
        assertEquals("sec-1", reminder.sectionId)
        assertEquals(
            ZonedDateTime.of(date, time, ZoneId.of(zoneId)).toInstant().toEpochMilli(),
            reminder.dueAt,
        )
        assertNotNull(reminder.repeatRule)
        assertEquals(RepeatPreset.Custom, reminder.repeatRule!!.preset)
        assertEquals(CustomRepeatFrequency.Weekly, reminder.repeatRule!!.frequency)
        assertEquals(2, reminder.repeatRule!!.interval)

        val restored = NewReminderDraft.fromReminder(reminder, "work")
        assertEquals(reminder.id, restored.editingReminderId)
        assertEquals("Team Sync", restored.title)
        assertEquals("Bring design specs", restored.notes)
        assertEquals("https://example.com", restored.url)
        assertEquals(date, restored.selectedDate)
        assertEquals(time, restored.selectedTime)
        assertEquals(zoneId, restored.timeZoneId)
        assertTrue(restored.urgent)
        assertTrue(restored.flagged)
        assertTrue(restored.isNotesExpanded)
        assertEquals(RepeatPreset.Custom, restored.repeatPreset)
        assertEquals(CustomRepeatFrequency.Weekly, restored.customFrequency)
        assertEquals(2, restored.customInterval)
        assertEquals(LocalDate.of(2026, 12, 31), restored.repeatEndDate)
    }

    private val englishResourceText: RepeatResourceText by lazy {
        val values = listOf(File("src/main/res/values"), File("todo/src/main/res/values"))
            .first { it.isDirectory }
        val resources = listOf("interface_strings.xml", "reminder_remaining_strings.xml").flatMap { file ->
            val elements = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(File(values, file)).documentElement.childNodes
            (0 until elements.length).mapNotNull { elements.item(it) as? org.w3c.dom.Element }
        }.associateBy { it.getAttribute("name") }
        RepeatResourceText { id, quantity, arguments ->
            val identifiers = if (quantity == null) R.string::class.java else R.plurals::class.java
            val name = identifiers.fields.single { it.getInt(null) == id }.name
            val resource = resources.getValue(name)
            val value = if (quantity == null) resource.textContent else {
                val forms = resource.getElementsByTagName("item")
                val form = if (quantity == 1) "one" else "other"
                (0 until forms.length).map { forms.item(it) as org.w3c.dom.Element }
                    .first { it.getAttribute("quantity") == form }.textContent
            }
            String.format(Locale.US, value.trim().removeSurrounding("\""), *arguments)
        }
    }

    @Test
    fun customRepeatDescriptionsGenerateNaturalLanguage() {
        val text = englishResourceText
        assertEquals(
            "Event will occur every day.",
            buildCustomRepeatDescription(
                frequency = CustomRepeatFrequency.Daily,
                interval = 1,
                weekdays = emptySet(),
                monthDays = emptySet(),
                yearMonths = emptySet(),
                yearDays = emptySet(),
                locale = Locale.US,
                text = text,
            ),
        )
        assertEquals(
            "Event will occur every 3 weeks on Monday.",
            buildCustomRepeatDescription(
                frequency = CustomRepeatFrequency.Weekly,
                interval = 3,
                weekdays = setOf(DayOfWeek.MONDAY.value),
                monthDays = emptySet(),
                yearMonths = emptySet(),
                yearDays = emptySet(),
                locale = Locale.US,
                text = text,
            ),
        )
        assertEquals(
            "Event will occur every 2 months on the 20th, 21st, 22nd, and 23rd.",
            buildCustomRepeatDescription(
                frequency = CustomRepeatFrequency.Monthly,
                interval = 2,
                weekdays = emptySet(),
                monthDays = setOf(20, 21, 22, 23),
                yearMonths = emptySet(),
                yearDays = emptySet(),
                patternMode = RepeatPatternMode.Each,
                locale = Locale.US,
                text = text,
            ),
        )
        assertEquals(
            "Event will occur every month on the first Monday.",
            buildCustomRepeatDescription(
                frequency = CustomRepeatFrequency.Monthly,
                interval = 1,
                weekdays = emptySet(),
                monthDays = emptySet(),
                yearMonths = emptySet(),
                yearDays = emptySet(),
                patternMode = RepeatPatternMode.OnThe,
                ordinal = RepeatOrdinal.First,
                weekdayOption = RepeatWeekdayOption.Monday,
                locale = Locale.US,
                text = text,
            ),
        )
        assertEquals(
            "Event will occur every 2 years in March and November on the last weekend day.",
            buildCustomRepeatDescription(
                frequency = CustomRepeatFrequency.Yearly,
                interval = 2,
                weekdays = emptySet(),
                monthDays = emptySet(),
                yearMonths = setOf(2, 10),
                yearDays = emptySet(),
                patternMode = RepeatPatternMode.OnThe,
                ordinal = RepeatOrdinal.Last,
                weekdayOption = RepeatWeekdayOption.Weekend,
                locale = Locale.US,
                text = text,
            ),
        )
    }

    @Test
    fun customMonthlyAndYearlyNextOccurrencesResolveMultiDayAndOnThe() {
        val zone = ZoneId.of("UTC")
        val base = ZonedDateTime.of(LocalDate.of(2026, 11, 20), LocalTime.of(9, 0), zone)
            .toInstant().toEpochMilli()

        val multiMonthReminder = ListReminder(
            title = "Multi-day Monthly",
            dateEnabled = true,
            timeEnabled = true,
            dueAt = base,
            timeZoneId = "UTC",
            repeatRule = ReminderRepeatRule(
                preset = RepeatPreset.Custom,
                frequency = CustomRepeatFrequency.Monthly,
                interval = 2,
                monthDays = setOf(20, 21, 22, 23),
                patternMode = RepeatPatternMode.Each,
            ),
        )
        val nextDayMillis = computeNextOccurrenceMillis(
            reminder = multiMonthReminder,
            fromMillis = base,
            nowMillis = base + 60_000L,
        )
        val nextDay = java.time.Instant.ofEpochMilli(nextDayMillis!!).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2026, 11, 21), nextDay)

        val onTheDate = resolveOnTheDate(
            ym = java.time.YearMonth.of(2026, 11),
            ordinal = RepeatOrdinal.Last,
            option = RepeatWeekdayOption.Weekday,
        )
        assertEquals(LocalDate.of(2026, 11, 30), onTheDate)

        val multiYearReminder = ListReminder(
            title = "Multi-month Yearly",
            dateEnabled = true,
            timeEnabled = true,
            dueAt = base,
            timeZoneId = "UTC",
            repeatRule = ReminderRepeatRule(
                preset = RepeatPreset.Custom,
                frequency = CustomRepeatFrequency.Yearly,
                interval = 1,
                yearMonths = setOf(2, 10),
                yearDays = setOf(24, 25, 26),
                patternMode = RepeatPatternMode.Each,
            ),
        )
        val nextYearMillis = computeNextOccurrenceMillis(
            reminder = multiYearReminder,
            fromMillis = base,
            nowMillis = base + 60_000L,
        )
        val nextYearDate = java.time.Instant.ofEpochMilli(nextYearMillis!!).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2026, 11, 24), nextYearDate)
    }

    @Test
    fun reminderDetailsFieldsRoundTripAndExtractHostLabel() {
        val draft = NewReminderDraft(
            title = "Pay rent",
            url = "https://www.google.com/search?q=rent",
            dateEnabled = true,
            selectedDate = LocalDate.of(2026, 11, 25),
            earlyReminderMinutes = 2880,
            tags = listOf("finance", "urgent"),
            subtasks = listOf(ReminderSubtask(id = "st1", title = "Check balance", completed = true)),
            locationEnabled = true,
            locationPreset = ReminderLocationPreset.Home,
            locationName = "Lingqi's Home",
            locationTrigger = LocationTriggerType.Leaving,
            whenMessagingEnabled = true,
            messagingContactName = "Joanne Lee",
            imageUris = listOf("/tmp/sample.jpg"),
        )
        val reminder = draft.toReminder()
        val restored = NewReminderDraft.fromReminder(reminder, "work")

        assertEquals(2880, restored.earlyReminderMinutes)
        assertEquals(listOf("finance", "urgent"), restored.tags)
        assertEquals(1, restored.subtasks.size)
        assertTrue(restored.subtasks.first().completed)
        assertTrue(restored.locationEnabled)
        assertEquals(ReminderLocationPreset.Home, restored.locationPreset)
        assertEquals("Lingqi's Home", restored.locationName)
        assertEquals(LocationTriggerType.Leaving, restored.locationTrigger)
        assertTrue(restored.whenMessagingEnabled)
        assertEquals("Joanne Lee", restored.messagingContactName)
        assertEquals(listOf("/tmp/sample.jpg"), restored.imageUris)
        assertEquals("google.com", extractUrlHostLabel(reminder.url))
    }

    @Test
    fun smartListCountsUpdateByDateFlaggedUrgentAndCompleted() {
        val today = LocalDate.of(2026, 11, 25)
        val zone = ZoneId.of("UTC")
        val todayMillis = ZonedDateTime.of(today, LocalTime.of(15, 0), zone).toInstant().toEpochMilli()
        val tomorrowMillis = ZonedDateTime.of(today.plusDays(1), LocalTime.of(9, 0), zone).toInstant().toEpochMilli()

        val list1 = UserList(
            id = "l1",
            name = "Reminders",
            color = Color(0xFFFF9500),
            icon = "list.bullet",
            reminders = listOf(
                ListReminder(
                    title = "Today Urgent",
                    dateEnabled = true,
                    timeEnabled = true,
                    timeZoneId = "UTC",
                    dueAt = todayMillis,
                    urgent = true,
                    flagged = true,
                ),
                ListReminder(
                    title = "Tomorrow",
                    dateEnabled = true,
                    timeEnabled = true,
                    timeZoneId = "UTC",
                    dueAt = tomorrowMillis,
                ),
                ListReminder(
                    title = "Done",
                    completed = true,
                    dateEnabled = true,
                    timeEnabled = false,
                    timeZoneId = "UTC",
                    dueAt = todayMillis,
                    urgent = true,
                    flagged = true,
                ),
            ),
        )

        assertEquals(1, computeSmartListCount("today", listOf(list1), today, zone))
        assertEquals(2, computeSmartListCount("scheduled", listOf(list1), today, zone))
        assertEquals(2, computeSmartListCount("all", listOf(list1), today, zone))
        assertEquals(1, computeSmartListCount("flagged", listOf(list1), today, zone))
        assertEquals(1, computeSmartListCount("urgent", listOf(list1), today, zone))
        assertNull(computeSmartListCount("completed", listOf(list1), today, zone))
    }

    @Test
    fun repeatEndDateStopsNextOccurrenceCalculation() {
        val zone = ZoneId.of("UTC")
        val start = ZonedDateTime.of(LocalDate.of(2026, 11, 25), LocalTime.of(10, 0), zone)
        val reminder = ListReminder(
            title = "Daily check",
            dateEnabled = true,
            timeEnabled = true,
            timeZoneId = "UTC",
            dueAt = start.toInstant().toEpochMilli(),
            repeatRule = ReminderRepeatRule(
                preset = RepeatPreset.Daily,
                endType = RepeatEndType.OnDate,
                endDateEpochDay = LocalDate.of(2026, 11, 26).toEpochDay(),
            ),
        )

        val next = computeNextOccurrenceMillis(
            reminder = reminder,
            fromMillis = start.toInstant().toEpochMilli(),
            nowMillis = start.plusHours(1).toInstant().toEpochMilli(),
        )
        assertEquals(start.plusDays(1).toInstant().toEpochMilli(), next)

        val afterEnd = computeNextOccurrenceMillis(
            reminder = reminder,
            fromMillis = start.toInstant().toEpochMilli(),
            nowMillis = start.plusDays(1).plusHours(1).toInstant().toEpochMilli(),
        )
        assertNull(afterEnd)
    }

    @Test
    fun scheduledTimelineBuildsSevenDaysRestOfMonthAndOneYearMonths() {
        val nov25 = LocalDate.of(2026, 11, 25)
        val bucketsFromNov25 = buildScheduledTimelineBuckets(nov25, emptyList(), ZoneId.of("UTC"))
        val dayBuckets = bucketsFromNov25.filterIsInstance<ScheduledBucket.DayBucket>()
        assertEquals(7, dayBuckets.size)
        assertEquals(nov25, dayBuckets.first().date)
        assertTrue(dayBuckets.first().isToday)
        assertTrue(dayBuckets[1].isTomorrow)
        assertEquals(LocalDate.of(2026, 12, 1), dayBuckets.last().date)

        val restDec = bucketsFromNov25.filterIsInstance<ScheduledBucket.RestOfMonthBucket>().single()
        assertEquals(LocalDate.of(2026, 12, 2), restDec.startDate)
        assertEquals(LocalDate.of(2026, 12, 31), restDec.endDateInclusive)

        val monthBuckets = bucketsFromNov25.filterIsInstance<ScheduledBucket.MonthBucket>()
        assertEquals(java.time.YearMonth.of(2027, 1), monthBuckets.first().yearMonth)
        assertEquals(java.time.YearMonth.of(2027, 11), monthBuckets.last().yearMonth)

        val nov23 = LocalDate.of(2026, 11, 23)
        val bucketsFromNov23 = buildScheduledTimelineBuckets(nov23, emptyList(), ZoneId.of("UTC"))
        val restNov = bucketsFromNov23.filterIsInstance<ScheduledBucket.RestOfMonthBucket>().single()
        assertEquals(java.time.Month.NOVEMBER, restNov.month)
        val monthsFromNov23 = bucketsFromNov23.filterIsInstance<ScheduledBucket.MonthBucket>()
        assertEquals(java.time.YearMonth.of(2026, 12), monthsFromNov23.first().yearMonth)
        assertEquals(java.time.YearMonth.of(2027, 11), monthsFromNov23.last().yearMonth)
    }

    @Test
    fun todayTimeBucketsClassifyMorningAfternoonAndTonight() {
        val zone = ZoneId.of("UTC")
        val day = LocalDate.of(2026, 11, 25)
        val untimed = ListReminder(title = "Any", dateEnabled = true, timeEnabled = false)
        val morning = ListReminder(
            title = "AM",
            dateEnabled = true,
            timeEnabled = true,
            dueAt = ZonedDateTime.of(day, LocalTime.of(9, 0), zone).toInstant().toEpochMilli(),
        )
        val afternoon = ListReminder(
            title = "PM",
            dateEnabled = true,
            timeEnabled = true,
            dueAt = ZonedDateTime.of(day, LocalTime.of(15, 0), zone).toInstant().toEpochMilli(),
        )
        val tonight = ListReminder(
            title = "Eve",
            dateEnabled = true,
            timeEnabled = true,
            dueAt = ZonedDateTime.of(day, LocalTime.of(19, 30), zone).toInstant().toEpochMilli(),
        )
        assertEquals(TodayTimeBucket.Morning, classifyTodayBucket(untimed, zone))
        assertEquals(TodayTimeBucket.Morning, classifyTodayBucket(morning, zone))
        assertEquals(TodayTimeBucket.Afternoon, classifyTodayBucket(afternoon, zone))
        assertEquals(TodayTimeBucket.Tonight, classifyTodayBucket(tonight, zone))
        val readText: (Int) -> String = { englishResourceText.get(it, null) }
        assertEquals("Today", formatInlineDateChip(day, day, Locale.US, readText))
        assertEquals("12/1/26", formatInlineDateChip(LocalDate.of(2026, 12, 1), day, Locale.US, readText))
        assertEquals("https://google.com", normalizeUrlWithHttps("google.com"))
        assertEquals("https://example.org/path", normalizeUrlWithHttps("  https://example.org/path "))
        assertEquals("", normalizeUrlWithHttps("   "))
    }

    @Test
    fun webLinksResolveMatchAndRoundTripDraft() {
        assertEquals("https://example.com/page", normalizeWebUrl("example.com/page"))
        assertNull(normalizeWebUrl("javascript:alert(1)"))
        assertNull(normalizeWebUrl("not a host"))

        val merged = resolveWebLinks(
            url = "https://example.com/one",
            webLinks = listOf(
                ReminderWebLink(url = "https://example.com/one", title = "First"),
                ReminderWebLink(url = "https://example.com/two", title = "Second"),
                ReminderWebLink(url = "https://example.com/one", title = "Duplicate"),
            ),
        )
        assertEquals(2, merged.size)
        assertEquals("First", merged[0].title)
        assertEquals("Second", merged[1].title)

        val draft = NewReminderDraft(
            title = "Read articles",
            targetListId = "reminders",
            url = merged.first().url,
            webLinks = merged,
        )
        val reminder = draft.toReminder()
        assertEquals(2, reminder.webLinks.size)
        assertTrue(webLinksMatchQuery(reminder, "second"))
        assertTrue(webLinksMatchQuery(reminder, "example.com/two"))
        assertFalse(webLinksMatchQuery(reminder, "unrelated"))

        val restored = NewReminderDraft.fromReminder(reminder, "reminders")
        assertEquals(2, restored.webLinks.size)
        assertEquals("https://example.com/one", restored.url)
    }
}
