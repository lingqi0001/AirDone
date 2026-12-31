package com.todo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopReminderWidgetTest {
    @Test fun dimensionsChooseColumnsAndCapacity() {
        assertEquals(1 to 3, reminderGrid(140, 140, 1f))
        assertEquals(2 to 3, reminderGrid(340, 160, 1f))
        assertTrue(reminderGrid(340, 320, 1f).second > 3)
        assertTrue(reminderGrid(340, 320, 1.4f).second < reminderGrid(340, 320, 1f).second)
    }

    @Test fun undoUndatedCompletion() {
        val item = ListReminder(id = "plain", title = "Read")
        val done = item.toggleFromWidget(null)
        assertTrue(done.completed)
        assertEquals(item, done.toggleFromWidget(0L))
    }

    @Test fun undoOnlyRestoresTheRepeatedDate() {
        val due = System.currentTimeMillis() + 3600000L
        val item = ListReminder(id = "daily", title = "Walk", dueAt = due,
            repeatRule = ReminderRepeatRule(preset = RepeatPreset.Daily))
        val advanced = item.toggleFromWidget(null)
        assertTrue(advanced.dueAt!! > due)
        assertEquals(item.copy(title = "Walk outside"),
            advanced.copy(title = "Walk outside").toggleFromWidget(due))
    }
}
