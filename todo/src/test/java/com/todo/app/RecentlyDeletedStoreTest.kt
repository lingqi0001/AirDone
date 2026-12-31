package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentlyDeletedStoreTest {
    @Test
    fun pruneExpired_dropsItemsOlderThan30Days() {
        val now = 100L * 24L * 60L * 60L * 1000L
        val keep = DeletedReminder(
            reminder = ListReminder(id = "keep", title = "Keep"),
            deletedAt = now - RecentlyDeletedStore.RETENTION_MILLIS + 1000L,
        )
        val expired = DeletedReminder(
            reminder = ListReminder(id = "expired", title = "Expired"),
            deletedAt = now - RecentlyDeletedStore.RETENTION_MILLIS,
        )

        val result = RecentlyDeletedStore.pruneExpired(listOf(keep, expired), nowMillis = now)
        assertEquals(listOf("keep"), result.map { it.reminder.id })
    }

    @Test
    fun defaultRecoveryListId_prefersDefaultRemindersList() {
        val lists = listOf(
            UserList(id = "group-1", name = "Group", color = Color.Gray, icon = "folder", isGroup = true),
            UserList(id = "work", name = "Work", color = Color.Blue, icon = "list.bullet"),
            UserList(id = "reminders", name = "Reminders", color = Color(0xFFFF9500), icon = "list.bullet"),
        )
        assertEquals("reminders", RecentlyDeletedStore.defaultRecoveryListId(lists))
    }
}
