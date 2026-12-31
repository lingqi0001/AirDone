package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class ListContentTest {
    private fun list(vararg tasks: ListReminder) = UserList("list", "List", Color.Blue, "list.bullet", reminders = tasks.toList())

    @Test fun templatesProduceIndependentListsAndRemapSections() {
        val section = ListSection(title = "Packing", collapsed = true)
        val task = ListReminder(title = "Passport", completed = true, sectionId = section.id, notes = "Check expiry", priority = 3, dueAt = 1000L)
        val template = ListTemplate(name = "Travel", color = Color.Blue, icon = "list.bullet", reminders = listOf(task), sections = listOf(section))
        val first = ListTemplateStore.instantiate(template)
        val second = ListTemplateStore.instantiate(template)
        assertNotEquals(first.id, second.id)
        assertNotEquals(task.id, first.reminders.single().id)
        assertNotEquals(first.reminders.single().id, second.reminders.single().id)
        assertNotEquals(section.id, first.sections.single().id)
        assertEquals(first.sections.single().id, first.reminders.single().sectionId)
        assertNotEquals(first.sections.single().id, second.sections.single().id)
        assertFalse(first.reminders.single().completed)
        assertFalse(first.sections.single().collapsed)
        assertTrue(template.reminders.single().completed)
        assertEquals("Check expiry", first.reminders.single().notes)
        assertEquals(1000L, first.reminders.single().dueAt)
        assertEquals(3, first.reminders.single().priority)
        assertEquals(1, first.count)
    }

    @Test fun sortingDoesNotOverwriteManualOrder() {
        val b = ListReminder(title = "Banana", createdAt = 30, dueAt = 20, priority = 1)
        val a = ListReminder(title = "apple", createdAt = 10, dueAt = 10, priority = 3)
        val c = ListReminder(title = "Cherry", createdAt = 20)
        val original = list(b, a, c)
        assertEquals(listOf(a,b,c), sortedReminders(original.copy(sort = "title")))
        assertEquals(listOf(a,b,c), sortedReminders(original.copy(sort = "due")))
        assertEquals(listOf(a,c,b), sortedReminders(original.copy(sort = "created")))
        assertEquals(listOf(a,b,c), sortedReminders(original.copy(sort = "priority")))
        assertEquals(listOf(c,b,a), sortedReminders(original.copy(sort = "title", ascending = false)))
        assertEquals(listOf(b,a,c), sortedReminders(original))
        assertEquals(listOf(b,a,c), original.reminders)
    }

    @Test fun unsectionedTemplateRemindersStayUnsectioned() {
        val template = ListTemplate(name = "Simple", color = Color.Blue, icon = "list.bullet",
            reminders = listOf(ListReminder(title = "Task")), sections = emptyList())
        assertNull(ListTemplateStore.instantiate(template).reminders.single().sectionId)
    }

    @Test fun indentAndOutdentSplitSubtasksAccordingToPosition() {
        val s0 = ReminderSubtask(id = "s0", title = "Sub 0")
        val s1 = ReminderSubtask(id = "s1", title = "Sub 1", details = ListReminder(id = "s1", title = "Sub 1", notes = "Important"))
        val s2 = ReminderSubtask(id = "s2", title = "Sub 2")
        val s3 = ReminderSubtask(id = "s3", title = "Sub 3")
        val parent = ListReminder(id = "p1", title = "Parent", sectionId = "sec-a", subtasks = listOf(s0, s1, s2, s3))
        val other = ListReminder(id = "p2", title = "After", sectionId = "sec-a")

        val outdented = outdentSubtaskToReminder(listOf(parent, other), parent.id, s1)
        assertEquals(listOf("p1", "s1", "p2"), outdented.map { it.id })
        assertEquals(listOf("s0"), outdented[0].subtasks.map { it.id })
        assertEquals(listOf("s2", "s3"), outdented[1].subtasks.map { it.id })
        assertEquals("sec-a", outdented[1].sectionId)
        assertEquals("Important", outdented[1].notes)

        val childToIndent = ListReminder(id = "c1", title = "Child")
        val indented = indentReminderIntoParent(listOf(other, childToIndent), childToIndent.id, other.id)
        assertEquals(listOf("p2"), indented.map { it.id })
        assertEquals(listOf("c1"), indented.single().subtasks.map { it.id })
    }

    @Test fun completedReminderCanBeIndentedAndRestoredWithoutLosingDetails() {
        val parent = ListReminder(id = "parent", title = "Parent", sectionId = "section")
        val child = ListReminder(id = "child", title = "Done", sectionId = "section", completed = true, completedAt = 1234L, notes = "Notes")
        val indented = indentReminderIntoParent(listOf(parent, child), child.id, parent.id)
        val subtask = indented.single().subtasks.single()
        assertTrue(subtask.completed)
        val restored = outdentSubtaskToReminder(indented, parent.id, subtask).last()
        assertEquals(child, restored)
        assertEquals(listOf(parent, child), indentReminderIntoParent(listOf(parent, child), child.id, "missing"))
    }

    @Test fun outdentingCompletedSubtaskKeepsSiblingsOnParent() {
        val done = ReminderSubtask(
            id = "s0",
            title = "Done",
            completed = true,
            details = ListReminder(id = "s0", title = "Done", completed = true, completedAt = 1234L),
        )
        val todo1 = ReminderSubtask(id = "s1", title = "Todo 1", completed = false)
        val todo2 = ReminderSubtask(id = "s2", title = "Todo 2", completed = false)
        val parent = ListReminder(id = "p1", title = "Parent", sectionId = "sec-a", subtasks = listOf(done, todo1, todo2))

        val outdented = outdentSubtaskToReminder(listOf(parent), parent.id, done)
        assertEquals(listOf("p1", "s0"), outdented.map { it.id })
        assertEquals(listOf("s1", "s2"), outdented[0].subtasks.map { it.id })
        assertTrue(outdented[1].completed)
        assertEquals(1234L, outdented[1].completedAt)
        assertEquals("sec-a", outdented[1].sectionId)
        assertTrue(outdented[1].subtasks.isEmpty())

        // Also safe when the completed subtask is in the middle.
        val midParent = parent.copy(subtasks = listOf(todo1, done, todo2))
        val midOutdented = outdentSubtaskToReminder(listOf(midParent), midParent.id, done)
        assertEquals(listOf("s1", "s2"), midOutdented[0].subtasks.map { it.id })
        assertTrue(midOutdented[1].subtasks.isEmpty())
    }

    @Test fun tagHelpersCollectFilterRenameAndDeleteAcrossLists() {
        val r1 = ListReminder(id = "r1", title = "One", tags = listOf("ap", "#Work"))
        val r2 = ListReminder(id = "r2", title = "Two", tags = listOf("AP"))
        val r3 = ListReminder(id = "r3", title = "Three", tags = emptyList())
        val standard = UserList("l1", "Main", Color.Blue, "list.bullet", reminders = listOf(r1, r2, r3))
        val smart = UserList(
            id = "s1",
            name = "Smart",
            color = Color.Blue,
            icon = "list.bullet",
            listType = UserListType.SmartList,
            smartFilters = SmartListFiltersState(tags = TagsFilterOption.AllSelectedTags, includedTags = listOf("ap", "Work")),
        )
        val group = UserList("g1", "Group", Color.Gray, "folder", isGroup = true, reminders = listOf(ListReminder(title = "Ignored", tags = listOf("ghost"))))
        val all = listOf(standard, smart, group)

        assertEquals(listOf("ap", "Work"), collectReminderTags(all))

        val anyFilter = tagBrowserFilters(emptyList())
        assertTrue(smartListMatchesFilters(anyFilter, r1))
        assertTrue(smartListMatchesFilters(anyFilter, r2))
        assertFalse(smartListMatchesFilters(anyFilter, r3))

        val multiFilter = tagBrowserFilters(listOf("ap", "work"))
        assertTrue(smartListMatchesFilters(multiFilter, r1))
        assertFalse(smartListMatchesFilters(multiFilter, r2))

        val renamed = renameTagInLists(all, "ap", "study")
        assertEquals(listOf("study", "Work"), renamed[0].reminders[0].tags)
        assertEquals(listOf("study"), renamed[0].reminders[1].tags)
        assertEquals(listOf("study", "Work"), renamed[1].smartFilters?.includedTags)

        val deleted = deleteTagFromLists(renamed, "study")
        assertEquals(listOf("Work"), deleted[0].reminders[0].tags)
        assertTrue(deleted[0].reminders[1].tags.isEmpty())
        assertEquals(listOf("Work"), deleted[1].smartFilters?.includedTags)

        assertEquals(listOf("ap", "next"), mergePendingTag(listOf("ap"), " #next "))
        assertEquals(listOf("ap"), mergePendingTag(listOf("ap"), "AP"))

        val withSubtask = UserList(
            id = "l2",
            name = "Sub",
            color = Color.Blue,
            icon = "list.bullet",
            reminders = listOf(
                ListReminder(
                    id = "p1",
                    title = "Parent",
                    tags = listOf("ap"),
                    subtasks = listOf(
                        ReminderSubtask(
                            id = "sub1",
                            title = "Child",
                            details = ListReminder(id = "sub1", title = "Child", tags = listOf("ap", "keep")),
                        ),
                    ),
                ),
            ),
        )
        val renamedSub = renameTagInLists(listOf(withSubtask), "ap", "renamed")
        assertEquals(listOf("renamed", "keep"), renamedSub.single().reminders.single().subtasks.single().details?.tags)
        val deletedSub = deleteTagFromLists(renamedSub, "renamed")
        assertEquals(listOf("keep"), deletedSub.single().reminders.single().subtasks.single().details?.tags)
    }
}
