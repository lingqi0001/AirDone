package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class ReminderMovesTest {
    private val task = ListReminder(id = "a", title = "Keep me", sectionId = "section")
    private val source = UserList("source", "Work", Color.Red, "list", 1, listOf(task))
    private val pinned = UserList("pinned", "Home", Color.Blue, "list")
    private val lists = listOf(pinned, source)

    @Test fun editsFromSearchPreservePinnedContentAndListOrder() {
        val changed = pinned.copy(reminders = listOf(task))
        val result = mergeListEdits(lists, listOf(source, changed))
        assertEquals(listOf(changed, source), result)
        assertSame(lists, mergeListEdits(lists, listOf(source)))
    }

    @Test fun moveAcrossPinnedAndOrdinaryListsPreservesEveryReminderExactlyOnce() {
        val moved = moveReminders(lists, setOf(source.id), setOf(task.id), pinned.id)
        val result = mergeListEdits(lists, moved)
        assertEquals(0, result[1].count)
        assertEquals(1, result[0].count)
        assertEquals(task.copy(sectionId = null), result[0].reminders.single())
        assertEquals(1, result.sumOf { it.reminders.size })
        val back = moveReminders(result, setOf(pinned.id), setOf(task.id), source.id)
        assertEquals(task.id, back[1].reminders.single().id)
        assertTrue(back[0].reminders.isEmpty())
    }

    @Test fun missingOrInvalidTargetAndDuplicateIdDoNotDeleteTheSource() {
        for (invalid in listOf(pinned.copy(isGroup = true), pinned.copy(listType = UserListType.SmartList),
            pinned.copy(reminders = listOf(task.copy(title = "existing"))), pinned.copy(id = "other"))) {
            val current = listOf(source, invalid)
            assertSame(current, moveReminders(current, setOf(source.id), setOf(task.id), pinned.id))
        }
    }
}
