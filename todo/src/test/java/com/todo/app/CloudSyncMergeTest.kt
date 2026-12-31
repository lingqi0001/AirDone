package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CloudSyncMergeTest {

    private fun snapshot(
        vararg lists: UserList,
        deleted: List<DeletedReminder> = emptyList(),
        pinned: List<String> = emptyList(),
    ): AppSnapshot = AppSnapshot(
        lists = lists.toList(),
        pinnedListIds = pinned,
        smartListPreferences = UserListStore.defaultSmartListPreferences(),
        templates = emptyList(),
        recentlyDeleted = deleted,
        tagCatalog = emptyList(),
        todaySectionOrder = TodayTimeBucket.entries.map { it.name },
        groceryPreferences = emptyList(),
    )

    private fun reminder(
        id: String,
        title: String,
        createdAt: Long,
        completed: Boolean = false,
        notes: String = "",
    ): ListReminder = ListReminder(
        id = id,
        title = title,
        createdAt = createdAt,
        completed = completed,
        notes = notes,
    )

    private fun list(id: String = "reminders", name: String = "提醒", vararg reminders: ListReminder): UserList = UserList(
        id = id,
        name = name,
        color = Color.Blue,
        icon = "list.bullet",
        reminders = reminders.toList(),
        count = reminders.count { !it.completed },
    )

    private fun equivalent(a: AppSnapshot, b: AppSnapshot): Boolean =
        BackupCodec.encode("cmp", Instant.EPOCH, a, includeMedia = false) ==
            BackupCodec.encode("cmp", Instant.EPOCH, b, includeMedia = false)

    @Test
    fun concurrentAdditionsOnBothDevicesConvergeWithoutDuplicatingLists() {
        val baseItem = reminder("r0", "已有", createdAt = 100L)
        val base = snapshot(list("reminders", "提醒", baseItem))

        val phoneItem = reminder("r-phone", "好的", createdAt = 200L)
        val tabletItem = reminder("r-tablet", "wow", createdAt = 300L)

        // Phone pushes "好的" first; server now holds [baseItem, phoneItem].
        val serverAfterPhone = CloudSyncMerge.merge(
            base = base,
            local = snapshot(list("reminders", "提醒", baseItem, phoneItem)),
            remote = base,
            remoteIsNewer = false,
        )

        // Tablet concurrently added "wow" and now syncs against server.
        val tabletLocal = snapshot(list("reminders", "提醒", baseItem, tabletItem))
        val tabletMerged = CloudSyncMerge.merge(
            base = base,
            local = tabletLocal,
            remote = serverAfterPhone,
            remoteIsNewer = false,
        )

        // Exact same single list, both reminders present, zero conflict copy lists.
        assertEquals(1, tabletMerged.lists.size)
        assertEquals(listOf("已有", "好的", "wow"), tabletMerged.lists.single().reminders.map { it.title })

        // Tablet pushes tabletMerged to server; Phone then pulls against its own base (= serverAfterPhone).
        val phoneMerged = CloudSyncMerge.merge(
            base = serverAfterPhone,
            local = serverAfterPhone,
            remote = tabletMerged,
            remoteIsNewer = true,
        )

        assertTrue(equivalent(tabletMerged, phoneMerged))
        assertEquals(1, phoneMerged.lists.size)
        assertEquals(listOf("已有", "好的", "wow"), phoneMerged.lists.single().reminders.map { it.title })
    }

    @Test
    fun initialSyncWithoutBaselineMergesSameListInsteadOfCloning() {
        val baseItem = reminder("r0", "kmb", createdAt = 100L)
        val phoneOnly = reminder("r1", "好的", createdAt = 200L)
        val tabletOnly = reminder("r2", "wow", createdAt = 300L)

        val phone = snapshot(list("efe60da4", "模板 2", baseItem, phoneOnly))
        val tablet = snapshot(list("efe60da4", "模板 2", baseItem, tabletOnly))

        val tabletMerged = CloudSyncMerge.merge(base = null, local = tablet, remote = phone, remoteIsNewer = false)
        val phoneMerged = CloudSyncMerge.merge(base = null, local = phone, remote = tabletMerged, remoteIsNewer = true)

        assertEquals(1, tabletMerged.lists.size)
        assertTrue(equivalent(tabletMerged, phoneMerged))
        assertEquals(listOf("kmb", "好的", "wow"), phoneMerged.lists.single().reminders.map { it.title })
    }

    @Test
    fun deletionOnOneDevicePropagatesToUnchangedPeer() {
        val r1 = reminder("r1", "好的", createdAt = 100L)
        val r2 = reminder("r2", "wow", createdAt = 200L)
        val base = snapshot(list("reminders", "提醒", r1, r2))

        // Phone deletes r2 ("wow") and moves it to recentlyDeleted.
        val phoneEdited = snapshot(
            list("reminders", "提醒", r1),
            deleted = listOf(DeletedReminder(r2, originalListId = "reminders", deletedAt = 500L)),
        )

        // Tablet hasn't touched anything yet and syncs with phoneEdited on server.
        val tabletMerged = CloudSyncMerge.merge(
            base = base,
            local = base,
            remote = phoneEdited,
            remoteIsNewer = true,
        )

        assertEquals(listOf("好的"), tabletMerged.lists.single().reminders.map { it.title })
        assertEquals(listOf("r2"), tabletMerged.recentlyDeleted.map { it.reminder.id })
    }

    @Test
    fun concurrentFieldEditsOnSameReminderCombineAndConverge() {
        val baseRem = reminder("r1", "Milk", createdAt = 100L, completed = false, notes = "")
        val base = snapshot(list("reminders", "提醒", baseRem))

        val phoneLocal = snapshot(
            list("reminders", "提醒", baseRem.copy(completed = true, completedAt = 250L)),
        )
        val tabletLocal = snapshot(
            list("reminders", "提醒", baseRem.copy(notes = "2%")),
        )

        val tabletMerged = CloudSyncMerge.merge(
            base = base,
            local = tabletLocal,
            remote = phoneLocal,
            remoteIsNewer = false,
        )
        val phoneMerged = CloudSyncMerge.merge(
            base = phoneLocal,
            local = phoneLocal,
            remote = tabletMerged,
            remoteIsNewer = true,
        )

        val resolved = phoneMerged.lists.single().reminders.single()
        assertTrue(resolved.completed)
        assertEquals("2%", resolved.notes)
        assertTrue(equivalent(tabletMerged, phoneMerged))
        assertFalse(phoneMerged.lists.size > 1)
    }
}
