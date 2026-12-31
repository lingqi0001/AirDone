package com.todo.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray
import org.json.JSONObject

@RunWith(AndroidJUnit4::class)
class SubtaskPersistenceTest {
    @Test fun oldSubtasksRemainReadable() {
        val legacy = JSONArray().put(JSONObject().put("id", "p").put("title", "Parent")
            .put("subtasks", JSONArray().put(JSONObject().put("id", "s").put("title", "Child").put("completed", true))))
        val child = readReminders(legacy).single().subtasks.single()
        assertEquals("Child", child.title)
        assertTrue(child.completed)
        assertNull(child.details)
    }

    @Test fun childDetailsSurviveParentRoundTripWithoutNestedChildren() {
        val detail = ListReminder(id = "s", title = "Child", notes = "Notes", dueAt = 123456789L,
            dateEnabled = true, timeEnabled = true, tags = listOf("work"),
            subtasks = listOf(ReminderSubtask(id = "nested", title = "Nested")))
        val parent = ListReminder(id = "p", title = "Parent", subtasks = listOf(
            ReminderSubtask(id = "s", title = "Child", details = detail)))
        val restored = readReminders(writeReminders(listOf(parent))).single().subtasks.single().details!!
        assertEquals("Notes", restored.notes)
        assertEquals(123456789L, restored.dueAt ?: -1L)
        assertEquals(listOf("work"), restored.tags)
        assertTrue(restored.subtasks.isEmpty())
    }
}
