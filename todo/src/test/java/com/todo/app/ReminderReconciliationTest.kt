package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReminderReconciliationTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2030, 1, 31)
    private fun at(hour: Int, minute: Int) = today.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    private val task = ListReminder(id = "icloud:R", title = "Report", dueAt = at(11, 30), timeEnabled = true, timeZoneId = "UTC")
    private val list = UserList("icloud:A", "Work", Color.Blue, "list.bullet", reminders = listOf(task))
    private val smart = list.copy(id = "smart", listType = UserListType.SmartList, reminders = emptyList())

    @Test fun duplicateCleanupKeepsAnyDistinctContent() {
        val shared = (1..7).map { task.copy(id = "r$it", title = "Task $it") }
        val richer = list.copy(reminders = shared.map { it.copy(tags = listOf("work")) })
        val longer = list.copy(id = "icloud:B", reminders = shared + (8..10).map { task.copy(id = "r$it", title = "Task $it") })
        assertTrue(duplicateCloudLists(listOf(richer, longer)).isEmpty())
        for (items in listOf(
            listOf(task.copy(notes = "new")), listOf(task.copy(dueAt = at(10, 0))),
            listOf(task.copy(subtasks = listOf(ReminderSubtask(title = "child")))),
            listOf(task, task.copy(id = "other")), listOf(task.copy(completed = true))
        )) {
            assertTrue(duplicateCloudLists(listOf(list, longer.copy(reminders = items))).isEmpty())
        }
    }

    @Test fun identicalCopiesIgnoreStorageIdsButSharedListsAreNeverDeleted() {
        val copy = list.copy(id = "icloud:B", reminders = listOf(task.copy(id = "icloud:copy", createdAt = 1)))
        assertEquals(listOf(copy), duplicateCloudLists(listOf(copy, list)))
        assertTrue(duplicateCloudLists(listOf(list, copy.copy(isShared = true))).isEmpty())
        assertTrue(duplicateCloudLists(listOf(list, copy.copy(parentGroupId = "other"))).isEmpty())
    }

    @Test fun syncCancelsRemovedCompletedUndatedAndChildAlarms() {
        val child = ReminderSubtask(id = "child", title = "Part", details = task.copy(id = "detail"))
        val parent = task.copy(subtasks = listOf(child))
        val before = listOf(list.copy(reminders = listOf(parent)))
        assertEquals(child.id, activeAlarmReminder(before, list.id, child.id)?.id)
        for (after in listOf(emptyList(), listOf(list.copy(reminders = listOf(parent.copy(completed = true)))),
            listOf(list.copy(reminders = listOf(task.copy(dateEnabled = false)))))) {
            assertEquals(setOf(task.id, child.id), staleAlarmIds(before, after))
            assertNull(activeAlarmReminder(after, list.id, child.id))
            assertNull(activeAlarmReminder(after, list.id, task.id))
        }
        assertEquals(setOf(child.id), staleAlarmIds(before, listOf(list)))
    }

    @Test fun completedDailyTaskIsStillEligibleForItsNextAlarm() {
        val daily = task.copy(repeatRule = ReminderRepeatRule(preset = RepeatPreset.Daily))
        val next = completeReminder(daily, at(9, 30))
        assertFalse(next.completed)
        assertEquals(at(11, 30) + 86_400_000L, next.dueAt)
        assertEquals(next, activeAlarmReminder(listOf(list.copy(reminders = listOf(next))), list.id, task.id))
    }

    @Test fun smartListsUseBackingListsAndCannotReceiveMovesOrRecoveries() {
        val local = list.copy(id = "reminders")
        val lists = listOf(smart, local, list)
        assertNull(selectionSourceList("user-list:smart", lists))
        assertNull(selectionSourceList("today", lists))
        assertSame(list, selectionSourceList("user-list:icloud:A", lists))
        assertSame(lists, moveReminders(lists, setOf(list.id), setOf(task.id), smart.id))
        assertEquals(listOf(list), RecentlyDeletedStore.recoveryTargets(lists, setOf(task.id)))
        assertEquals(listOf(local, list), RecentlyDeletedStore.recoveryTargets(lists, setOf("local")))
        assertEquals("offline", RecentlyDeletedStore.defaultRecoveryListId(listOf(list, local.copy(id = "offline"))))
    }

    @Test fun todayDropPreservesTimeInsideBucketAndReschedulesAcrossBuckets() {
        val earlier = task.copy(id = "earlier", dueAt = at(10, 15))
        val source = list.copy(reminders = listOf(earlier, task))
        val section = "today:Morning"
        val moving = ReminderDragEntry.MainTask("moving", task, section, list.id)
        val to = ReminderDragEntry.MainTask("to", earlier, section, list.id)
        for ((target, expected) in listOf(section to at(11, 30), "today:Afternoon" to at(15, 0))) {
            val drop = AggregateDragDrop(moving, list.id, true, to, false, target, null, 0, listOf(to))
            var result: UserList? = null
            var scheduled: Long? = null
            commitSmartListAggregateDrop("today", true, drop, listOf(source), today, zone,
                { result = it }, { _, _ -> fail("external move") }, { r, _ -> scheduled = r.dueAt })
            assertEquals(expected, scheduled)
            assertEquals(expected, result!!.reminders.first().dueAt)
        }
    }

    @Test fun acknowledgedEditAndCreationAreTheBaselineForFurtherChanges() {
        val initial = ICloudRemindersController.FlatEntry(list.id, null, null, task)
        val sent = initial.copy(reminder = task.copy(flagged = true, notes = "a, b]"))
        val receipt = CloudEditSnapshot.of(sent).encode()
        val baseline = CloudEditSnapshot.baseline(initial, initial, receipt, null)
        assertTrue(baseline.flagged)
        assertEquals("a, b]", baseline.notes)
        assertFalse(CloudEditSnapshot.of(initial).flagged)
        assertEquals("first", CloudEditSnapshot.baseline(null, initial, null, "first").title)
        assertEquals(CloudEditSnapshot.of(initial), CloudEditSnapshot.baseline(initial, initial, "[legacy]", null))
    }
}
