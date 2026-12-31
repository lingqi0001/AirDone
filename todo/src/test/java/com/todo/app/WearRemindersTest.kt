package com.todo.app

import androidx.compose.ui.graphics.Color
import com.chronotask.wear.model.*
import com.todo.app.wear.applyWatchEdit
import com.todo.app.wear.watchSnapshot
import org.junit.Assert.*
import org.junit.Test

class WearRemindersTest {
    private val list = UserList("work", "Work", Color.Blue, "list")
    private val row = WatchReminderRow("id", "买牛奶", false, sourceListID = "work")
    private val add = WatchListRequest(WatchListAction.add, list.id, row)

    @Test fun addingTwiceCreatesOneReminderAndRejectsInvalidTargets() {
        val saved = requireNotNull(applyWatchEdit(list, add))
        assertEquals(row.title, saved.reminders.single().title)
        assertSame(saved, applyWatchEdit(saved, add))
        assertNull(applyWatchEdit(list.copy(isGroup = true), add))
        assertNull(applyWatchEdit(list.copy(listType = UserListType.SmartList), add))
        assertNull(applyWatchEdit(list, add.copy(row = row.copy(title = "  "))))
        assertNull(applyWatchEdit(list, add.copy(row = row.copy(sourceListID = "other"))))
    }

    @Test fun replayDoesNotUndoCompletionOrAdvanceAnotherOccurrence() {
        val saved = requireNotNull(applyWatchEdit(list, add))
        val toggle = add.copy(action = WatchListAction.toggle)
        val done = requireNotNull(applyWatchEdit(saved, toggle))
        assertTrue(done.reminders.single().completed)
        assertSame(done, applyWatchEdit(done, toggle))
        val moved = saved.copy(reminders = listOf(saved.reminders.single().copy(dueAt = 7000)))
        assertSame(moved, applyWatchEdit(moved, toggle))
    }

    @Test fun snapshotPreservesParentAndSourceWithoutPrivateNotes() {
        val child = ReminderSubtask(id = "sub", title = "child")
        val parent = ListReminder(id = "p", title = "parent", notes = "private", subtasks = listOf(child))
        val source = list.copy(reminders = listOf(parent))
        val snapshot = watchSnapshot(1, listOf(source), "Today")
        val decoded = decodeSnapshot(snapshot.compress().inputStream())
        assertEquals(snapshot, decoded)
        val wire = WearJson.encodeToString(WatchListsSnapshot.serializer(), decoded)
        for (key in listOf("private", "timerState", "calendarEntries", "courses", "countdowns", "quadrant")) {
            assertFalse(wire.contains(key))
        }
        val sub = decoded.lists.last().rows.last()
        val result = requireNotNull(applyWatchEdit(source, WatchListRequest(WatchListAction.toggle, sub.sourceListID, sub)))
        assertTrue(result.reminders.single().subtasks.single().completed)
        assertFalse(result.reminders.single().completed)
        assertEquals("private", result.reminders.single().notes)
    }

    @Test fun syncCenterResolvesWatchPage() {
        assertEquals(R.string.wear_sync_title, syncPageTitle("sync/watch"))
    }
}
