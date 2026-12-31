package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportMergePlannerTest {

    private val now = 1_760_000_000_000L

    private fun snapshot(vararg lists: UserList): AppSnapshot = AppSnapshot(
        lists = lists.toList(),
        pinnedListIds = emptyList(),
        smartListPreferences = UserListStore.defaultSmartListPreferences(),
        templates = emptyList(),
        recentlyDeleted = emptyList(),
        tagCatalog = emptyList(),
        todaySectionOrder = TodayTimeBucket.entries.map { it.name },
        groceryPreferences = emptyList(),
    )

    private fun list(title: String = "A", reminderTitle: String = "A"): UserList = UserList(
        id = "l1",
        name = title,
        color = Color.Blue,
        icon = "list.bullet",
        reminders = listOf(ListReminder(id = "r1", title = reminderTitle, sectionId = "s1")),
        sections = listOf(ListSection(id = "s1", title = "Section")),
    )

    private fun backup(data: AppSnapshot): TodoBackup =
        TodoBackup(sourceId = "source-1", exportedAt = "2026-11-26T00:00:00Z", data = data)

    @Test
    fun identicalListIsSkipped() {
        val current = snapshot(list())
        val plan = ImportMergePlanner.merge(current, backup(current), emptyList(), now)
        assertEquals(1, plan.snapshot.lists.size)
        assertEquals(1, plan.counts.duplicatesSkipped)
        assertEquals(0, plan.counts.conflictCopies)
    }

    @Test
    fun conflictingListBecomesFullyRemappedCopy() {
        val current = snapshot(list(reminderTitle = "A"))
        val imported = list(title = "Imported", reminderTitle = "B")
        val plan = ImportMergePlanner.merge(current, backup(snapshot(imported)), emptyList(), now)

        assertEquals(2, plan.snapshot.lists.size)
        val copy = plan.snapshot.lists.last()
        assertNotEquals("l1", copy.id)
        assertNotEquals("r1", copy.reminders.single().id)
        assertEquals(copy.sections.single().id, copy.reminders.single().sectionId)
        assertEquals("B", copy.reminders.single().title)
        assertEquals(1, plan.counts.conflictCopies)
        assertEquals(1, plan.entries.size)
        assertEquals(MergeMapEntry.KIND_LIST, plan.entries.single().kind)
    }

    @Test
    fun importingTheSameFileAgainDoesNotCreateEndlessCopies() {
        val current = snapshot(list(reminderTitle = "A"))
        val imported = list(title = "Imported", reminderTitle = "B")
        val first = ImportMergePlanner.merge(current, backup(snapshot(imported)), emptyList(), now)
        val second = ImportMergePlanner.merge(first.snapshot, backup(snapshot(imported)), first.entries, now)

        assertEquals(2, second.snapshot.lists.size)
        assertEquals(1, second.counts.duplicatesSkipped)
        assertEquals(0, second.counts.conflictCopies)
    }

    @Test
    fun editingTheCopyCreatesANewConflictCopy() {
        val current = snapshot(list(reminderTitle = "A"))
        val imported = list(title = "Imported", reminderTitle = "B")
        val first = ImportMergePlanner.merge(current, backup(snapshot(imported)), emptyList(), now)
        val edited = first.snapshot.copy(
            lists = first.snapshot.lists.map { if (it.id == first.snapshot.lists.last().id) it.copy(name = "Edited") else it },
        )
        val second = ImportMergePlanner.merge(edited, backup(snapshot(imported)), first.entries, now)

        assertEquals(3, second.snapshot.lists.size)
        assertEquals(1, second.counts.conflictCopies)
        assertTrue(second.warnings.contains(ImportWarning.EditedCopies))
    }

    @Test
    fun activeTaskWinsOverImportedDeletionRecord() {
        val current = snapshot(list(reminderTitle = "A"))
        val deleted = DeletedReminder(
            reminder = ListReminder(id = "r1", title = "Different"),
            deletedAt = now - 1_000L,
            originalListId = "l1",
        )
        val plan = ImportMergePlanner.merge(
            current,
            backup(current.copy(recentlyDeleted = listOf(deleted))),
            emptyList(),
            now,
        )

        assertEquals(1, plan.snapshot.lists.single().reminders.size)
        assertEquals(1, plan.snapshot.recentlyDeleted.size)
        assertNotEquals("r1", plan.snapshot.recentlyDeleted.single().reminder.id)
        assertEquals("l1", plan.snapshot.recentlyDeleted.single().originalListId)
    }

    @Test
    fun expiredDeletedItemsAreDropped() {
        val current = snapshot(list())
        val expired = DeletedReminder(
            reminder = ListReminder(id = "old", title = "Old"),
            deletedAt = now - RecentlyDeletedStore.RETENTION_MILLIS - 1L,
        )
        val plan = ImportMergePlanner.merge(
            current,
            backup(current.copy(recentlyDeleted = listOf(expired))),
            emptyList(),
            now,
        )
        assertTrue(plan.snapshot.recentlyDeleted.isEmpty())
        assertEquals(1, plan.counts.expiredDeleted)
        assertTrue(plan.warnings.contains(ImportWarning.ExpiredDeleted))
    }

    @Test
    fun conflictingGroceryPreferenceKeepsCurrentValue() {
        val current = snapshot(list()).copy(
            groceryPreferences = listOf(
                GroceryPreference("l1", "milk", GroceryCategory.DairyEggsCheese),
            ),
        )
        val imported = current.copy(
            groceryPreferences = listOf(
                GroceryPreference("l1", "milk", GroceryCategory.Meat),
            ),
        )
        val plan = ImportMergePlanner.merge(current, backup(imported), emptyList(), now)

        assertEquals(GroceryCategory.DairyEggsCheese, plan.snapshot.groceryPreferences.single().category)
        assertEquals(1, plan.counts.settingConflicts)
    }

    @Test
    fun importedPinnedListIsAppendedWithoutReorderingCurrentPins() {
        val current = snapshot(list()).copy(pinnedListIds = emptyList())
        val imported = current.copy(pinnedListIds = listOf("l1"))
        val plan = ImportMergePlanner.merge(current, backup(imported), emptyList(), now)
        assertEquals(listOf("l1"), plan.snapshot.pinnedListIds)
    }

    @Test
    fun groupChildReferencesAreRemappedWithTheCopy() {
        val group = UserList(id = "g1", name = "Group", color = Color.Gray, icon = "folder", isGroup = true)
        val child = list().copy(id = "l2", parentGroupId = "g1")
        val current = snapshot(group, child)
        val importedGroup = group.copy(name = "Imported group")
        val importedChild = child.copy(parentGroupId = "g1")
        val plan = ImportMergePlanner.merge(
            current,
            backup(snapshot(importedGroup, importedChild)),
            emptyList(),
            now,
        )

        val copiedGroup = plan.snapshot.lists.first { it.name == "Imported group" }
        val copiedChild = plan.snapshot.lists.first { it.parentGroupId == copiedGroup.id }
        assertEquals(copiedGroup.id, copiedChild.parentGroupId)
        assertEquals("g1", plan.snapshot.lists.first { it.id == "l2" }.parentGroupId)
    }

    @Test
    fun repeatingMergeWithConflictingDeletedItemDoesNotCreateEndlessCopies() {
        val current = snapshot(list(reminderTitle = "A"))
        val deleted = DeletedReminder(
            reminder = ListReminder(id = "r1", title = "Different"),
            deletedAt = now - 1_000L,
            originalListId = "l1",
        )
        val imported = current.copy(recentlyDeleted = listOf(deleted))
        val first = ImportMergePlanner.merge(current, backup(imported), emptyList(), now)
        val second = ImportMergePlanner.merge(first.snapshot, backup(imported), first.entries, now)

        assertEquals(1, second.snapshot.recentlyDeleted.size)
        assertEquals(0, second.counts.newDeleted)
        assertEquals(0, second.counts.conflictCopies)
    }

    @Test
    fun newListsWithCollidingReminderIdsAreDeduplicatedAcrossLists() {
        val current = snapshot(list(reminderTitle = "Local"))
        val incoming = UserList(
            id = "l2",
            name = "Other",
            color = Color.Green,
            icon = "list.bullet",
            reminders = listOf(ListReminder(id = "r1", title = "Incoming")),
        )
        val plan = ImportMergePlanner.merge(current, backup(snapshot(incoming)), emptyList(), now)

        val allIds = plan.snapshot.lists.flatMap { it.reminders.map { r -> r.id } }
        assertEquals(2, allIds.size)
        assertEquals(2, allIds.distinct().size)
    }

    @Test
    fun childListAppearingBeforeParentGroupIsStillInsertedAfterParent() {
        val group = UserList(id = "g1", name = "Group", color = Color.Gray, icon = "folder", isGroup = true)
        val child = list().copy(id = "l2", parentGroupId = "g1")
        val plan = ImportMergePlanner.merge(
            snapshot(),
            backup(snapshot(child, group)),
            emptyList(),
            now,
        )

        val groupIndex = plan.snapshot.lists.indexOfFirst { it.id == "g1" }
        val childIndex = plan.snapshot.lists.indexOfFirst { it.id == "l2" }
        assertTrue(groupIndex >= 0 && childIndex > groupIndex)
    }
}
