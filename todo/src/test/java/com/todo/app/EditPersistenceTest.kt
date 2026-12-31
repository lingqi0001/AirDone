package com.todo.app

import com.chronotask.wear.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class EditPersistenceTest {
    @Test fun editBeforeDiskCommitInvalidatesOlderDownload() {
        val revisions = ListEditRevision()
        val downloading = revisions.current()
        revisions.edited()
        assertFalse(revisions.isCurrent(downloading))
        val retry = revisions.current()
        assertTrue(revisions.isCurrent(retry))
        revisions.edited()
        assertFalse(revisions.isCurrent(retry))
    }

    @Test fun renamePreservesOddMinuteLocalTimeAndWatchCompletion() {
        val original = ListReminder("one", "Buy fruit", timeEnabled = true, isManualCategory = true,
            dueAt = Instant.parse("2026-12-30T12:07:00Z").toEpochMilli(), timeZoneId = "UTC")
        val initial = NewReminderDraft.fromReminder(original, "shop")
        assertEquals(7, initial.selectedTime.minute)
        val latest = original.copy(id = "icloud:one", completed = true, completedAt = 123L, flagged = true,
            notes = "from phone", subtasks = listOf(ReminderSubtask("sub", "Pears")))
        val edited = initial.copy(title = "Buy apples")
        val result = edited.applyEdits(initial, latest, edited.toReminder())
        assertEquals(latest.copy(title = "Buy apples"), result)
    }

    @Test fun clearingDateStillClearsItsAlarmAndRepeat() {
        val item = ListReminder("one", "Read", timeEnabled = true, urgent = true, dueAt = 1234567890L,
            earlyReminderMinutes = 15, repeatRule = ReminderRepeatRule(preset = RepeatPreset.Daily))
        val initial = NewReminderDraft.fromReminder(item, "books")
        val edited = initial.copy(dateEnabled = false)
        val saved = edited.applyEdits(initial, item, edited.toReminder())
        assertNull(saved.dueAt)
        assertFalse(saved.timeEnabled)
        assertFalse(saved.urgent)
        assertNull(saved.repeatRule)
        assertNull(saved.earlyReminderMinutes)
    }

    @Test fun allDayTitleChangeKeepsOriginalDayInstantAndFloatingZone() {
        val original = ListReminder("one", "Day", dueAt = Instant.parse("2026-12-30T00:00:00Z").toEpochMilli())
        val initial = NewReminderDraft.fromReminder(original, "list")
        val changed = initial.copy(notes = "Edited")
        assertEquals(original.copy(notes = "Edited"), changed.applyEdits(initial, original, changed.toReminder()))
    }

    @Test fun watchEditsSurviveRestartAndOnlyMatchingReplyClearsOne() {
        val row = WatchReminderRow("item", "牛奶", false, sourceListID = "list")
        val add = WatchListRequest(WatchListAction.add, "list", row, "request-1", "phone")
        val toggle = add.copy(action = WatchListAction.toggle, operationID = "request-2")
        val queue = WatchOutbox().enqueue(add).enqueue(toggle).enqueue(add)
        val restored = WatchOutbox.decode(queue.encode())
        assertEquals(listOf(add, toggle), restored.pending)
        assertEquals(listOf(toggle), restored.remove(add).remove(add).pending)
        assertEquals(emptyList<WatchListRequest>(), restored.remove(toggle).remove(add).pending)
    }

    @Test fun receiptHistorySurvivesItemIdRemapWithoutUnboundedGrowth() {
        val saved = appendWatchReceipt((1..300).map { "operation-$it" }, "watch-add")
        val ids = appendWatchReceipt(saved.lines(), "watch-add").lines()
        assertEquals(256, ids.size)
        assertEquals(1, ids.count { it == "watch-add" })
        assertFalse(ids.contains("operation-1"))
    }

    @Test fun listAndGroupRoutesFollowCloudIdsOnlyIfTheyExist() {
        val ids = setOf("cloud-list", "cloud-group", "still-local")
        val lookup = { id: String -> "cloud-$id" }
        assertEquals("user-list:cloud-list", resolveListRoute("user-list:list", ids, lookup))
        assertEquals("group:cloud-group", resolveListRoute("group:group", ids, lookup))
        assertEquals("user-list:still-local", resolveListRoute("user-list:still-local", ids, lookup))
        assertEquals("group:missing", resolveListRoute("group:missing", ids, lookup))
        assertEquals("detail:today", resolveListRoute("detail:today", ids, lookup))
    }
}
