package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class SyncAndRepeatFixesTest {

    private fun snap(r: ListReminder) = AppSnapshot(
        lists = listOf(
            UserList(
                id = "l", name = "L", color = Color.Blue, icon = "list.bullet",
                reminders = listOf(r), count = 1,
            ),
        ),
        pinnedListIds = emptyList(),
        smartListPreferences = UserListStore.defaultSmartListPreferences(),
        templates = emptyList(),
        recentlyDeleted = emptyList(),
        tagCatalog = emptyList(),
        todaySectionOrder = TodayTimeBucket.entries.map { it.name },
        groceryPreferences = emptyList(),
    )

    @Test
    fun localDueDateSurvivesRemoteTitleEditWhenBaselineDueDateWasNull() {
        val base = ListReminder(id = "r", title = "old", createdAt = 1L)
        val local = base.copy(dueAt = 5_000L, dateEnabled = true)
        val remote = base.copy(title = "new")
        val merged = CloudSyncMerge.merge(snap(base), snap(local), snap(remote), remoteIsNewer = true)
            .lists.single().reminders.single()
        assertEquals("new", merged.title)
        assertEquals(5_000L, merged.dueAt)
    }

    @Test
    fun concurrentSubtaskAdditionsAreBothKept() {
        val base = ListReminder(id = "r", title = "t", createdAt = 1L)
        val local = base.copy(subtasks = listOf(ReminderSubtask(id = "a", title = "A")))
        val remote = base.copy(subtasks = listOf(ReminderSubtask(id = "b", title = "B")))
        val merged = CloudSyncMerge.merge(snap(base), snap(local), snap(remote), remoteIsNewer = true)
            .lists.single().reminders.single()
        assertEquals(setOf("a", "b"), merged.subtasks.map { it.id }.toSet())
    }

    @Test
    fun shortMonthDoesNotResetAnchorAcrossCompletionAndReload() {
        fun at(date: String) = LocalDate.parse(date).atTime(11, 30).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        for (day in 28..31) {
            val item = ListReminder(title = "rent", dueAt = at("2030-01-$day"), timeZoneId = "UTC",
                repeatRule = ReminderRepeatRule(preset = RepeatPreset.Monthly))
            val february = completeReminder(item, item.dueAt!!)
            assertEquals(at("2030-02-28"), february.dueAt)
            val saved = readReminders(writeReminders(listOf(february))).single()
            assertEquals(at("2030-03-$day"), completeReminder(saved, saved.dueAt!!).dueAt)
        }
    }

    @Test
    fun monthEndRepeatDoesNotDriftAndOldHourlyRulesStillResolve() {
        val zone = ZoneId.systemDefault()
        fun millis(d: LocalDate) = ZonedDateTime.of(d, LocalTime.NOON, zone).toInstant().toEpochMilli()
        val monthly = ListReminder(
            title = "m", dueAt = millis(LocalDate.of(2030, 1, 31)),
            repeatRule = ReminderRepeatRule(preset = RepeatPreset.Monthly),
        )
        val now = millis(LocalDate.of(2030, 3, 1))
        val next = computeNextOccurrenceMillis(monthly, monthly.dueAt!!, now)
        assertEquals(millis(LocalDate.of(2030, 3, 31)), next)

        val hourly = ListReminder(
            title = "h", dueAt = millis(LocalDate.of(2030, 1, 1)),
            repeatRule = ReminderRepeatRule(preset = RepeatPreset.Hourly),
        )
        val later = millis(LocalDate.of(2030, 3, 1))
        val nextHour = computeNextOccurrenceMillis(hourly, hourly.dueAt!!, later)
        assertNotNull(nextHour)
        assertTrue(nextHour!! > later && nextHour - later <= 3_600_000L)
    }
}
