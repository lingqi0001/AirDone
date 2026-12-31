package com.todo.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderListDragTest {

    private fun rem(
        id: String,
        sectionId: String? = null,
        subtasks: List<ReminderSubtask> = emptyList(),
    ) = ListReminder(id = id, title = id, sectionId = sectionId, subtasks = subtasks)

    private fun sub(id: String) = ReminderSubtask(id = id, title = id)

    private fun buildListEntries(list: UserList): List<ReminderDragEntry> = buildList {
        (list.sections + listOf<ListSection?>(null)).forEach { sec ->
            if (sec != null) add(ReminderDragEntry.SectionHeader("section:${sec.id}", sec.id, sec.title))
            else if (list.sections.isNotEmpty()) add(ReminderDragEntry.SectionHeader("section:__others__", null, "Others"))
            if (sec?.collapsed != true) {
                list.reminders.filter { it.sectionId == sec?.id }.forEach { r ->
                    add(ReminderDragEntry.MainTask(r.id, r, sec?.id))
                    r.subtasks.forEach { s -> add(ReminderDragEntry.SubTask("${r.id}:${s.id}", s, r.id, sec?.id)) }
                }
            }
        }
    }

    @Test
    fun mainTaskWithVariableHeights_reordersAndCarriesSubtasks() {
        val r1 = rem("r1", subtasks = listOf(sub("s1")))
        val r2 = rem("r2")
        val r3 = rem("r3")
        val list = UserList(id = "l1", name = "List", color = Color.Blue, icon = "list.bullet", reminders = listOf(r1, r2, r3))
        val bounds = mapOf(
            "r1" to Rect(0f, 0f, 300f, 80f),
            "r1:s1" to Rect(0f, 80f, 300f, 120f),
            "r2" to Rect(0f, 120f, 300f, 170f),
            "r3" to Rect(0f, 170f, 300f, 240f),
        )
        var committed: UserList? = null
        val drag = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(list)
            onCommitList = { committed = it }
        }
        // Start dragging r1 (its subtasks collapse visually; sourceHeight = 80f)
        drag.start("r1", bounds["r1"]!!, Offset(150f, 40f), {}, bounds)
        // Drag past r2 (120..170) into bottom of r2 (y = 165)
        drag.move(Offset(150f, 165f))

        assertEquals(-80f, drag.shiftFor("r2"), 0.01f)
        assertEquals(0f, drag.shiftFor("r3"), 0.01f)
        assertEquals(Offset(150f, 90f + 40f), drag.settleDestination())

        drag.finish()
        assertEquals(listOf("r2", "r1", "r3"), committed?.reminders?.map { it.id })
        assertEquals(listOf("s1"), committed?.reminders?.first { it.id == "r1" }?.subtasks?.map { it.id })
    }

    @Test
    fun mainTaskHoverOnAnotherMainTask_indentsIntoSubtask() {
        val r1 = rem("r1")
        val r2 = rem("r2")
        val list = UserList(id = "l1", name = "List", color = Color.Blue, icon = "list.bullet", reminders = listOf(r1, r2))
        val bounds = mapOf(
            "r1" to Rect(0f, 0f, 300f, 50f),
            "r2" to Rect(0f, 50f, 300f, 100f),
        )
        var committed: UserList? = null
        val drag = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(list)
            onCommitList = { committed = it }
        }
        drag.start("r1", bounds["r1"]!!, Offset(150f, 25f), {}, bounds)
        drag.move(Offset(150f, 75f))
        assertEquals("r2", drag.hoverCandidate)

        drag.hovered = "r2"
        drag.move(Offset(150f, 75f))
        assertTrue(drag.isPreviewIndented)
        assertEquals(Offset(150f, 100f + 25f), drag.settleDestination())

        drag.finish()
        assertEquals(listOf("r2"), committed?.reminders?.map { it.id })
        assertEquals(listOf("r1"), committed?.reminders?.first()?.subtasks?.map { it.id })
    }

    @Test
    fun subtaskDraggedOutAndIntoOtherParent_updatesIndentationAndHierarchy() {
        val r1 = rem("r1", subtasks = listOf(sub("s1"), sub("s2")))
        val r2 = rem("r2")
        val list = UserList(id = "l1", name = "List", color = Color.Blue, icon = "list.bullet", reminders = listOf(r1, r2))
        val bounds = mapOf(
            "r1" to Rect(0f, 0f, 300f, 50f),
            "r1:s1" to Rect(0f, 50f, 300f, 95f),
            "r1:s2" to Rect(0f, 95f, 300f, 140f),
            "r2" to Rect(0f, 140f, 300f, 190f),
        )
        var committed: UserList? = null

        // Case 1: drag s1 above r1 -> becomes top-level main task (unindented)
        val dragOut = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(list)
            onCommitList = { committed = it }
        }
        dragOut.start("r1:s1", bounds["r1:s1"]!!, Offset(150f, 72f), {}, bounds)
        dragOut.move(Offset(150f, 5f))
        assertFalse(dragOut.isPreviewIndented)
        dragOut.finish()
        assertEquals(listOf("s1", "r1", "r2"), committed?.reminders?.map { it.id })
        assertEquals(listOf("s2"), committed?.reminders?.first { it.id == "r1" }?.subtasks?.map { it.id })

        // Case 2: drag s1 onto r2 and hover -> moves into r2's subtasks (indented)
        committed = null
        val dragInto = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(list)
            onCommitList = { committed = it }
        }
        dragInto.start("r1:s1", bounds["r1:s1"]!!, Offset(150f, 72f), {}, bounds)
        dragInto.move(Offset(150f, 165f))
        dragInto.hovered = "r2"
        dragInto.move(Offset(150f, 165f))
        assertTrue(dragInto.isPreviewIndented)
        dragInto.finish()
        assertEquals(listOf("s2"), committed?.reminders?.first { it.id == "r1" }?.subtasks?.map { it.id })
        assertEquals(listOf("s1"), committed?.reminders?.first { it.id == "r2" }?.subtasks?.map { it.id })
    }

    @Test
    fun sectionHeaderDrag_reordersSections() {
        val sec1 = ListSection(id = "sec1", title = "Work")
        val sec2 = ListSection(id = "sec2", title = "Home")
        val list = UserList(
            id = "l1",
            name = "List",
            color = Color.Blue,
            icon = "list.bullet",
            sections = listOf(sec1, sec2),
            reminders = listOf(rem("r1", "sec1"), rem("r2", "sec2")),
        )
        val bounds = mapOf(
            "section:sec1" to Rect(0f, 0f, 300f, 44f),
            "r1" to Rect(0f, 44f, 300f, 94f),
            "section:sec2" to Rect(0f, 94f, 300f, 138f),
            "r2" to Rect(0f, 138f, 300f, 188f),
        )
        var committed: UserList? = null
        val drag = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(list)
            onCommitList = { committed = it }
        }
        drag.start("section:sec1", bounds["section:sec1"]!!, Offset(150f, 22f), {}, bounds)
        drag.move(Offset(150f, 160f))

        assertEquals(-44f, drag.shiftFor("section:sec2"), 0.01f)
        assertEquals(-44f, drag.shiftFor("r2"), 0.01f)

        drag.finish()
        assertEquals(listOf("sec2", "sec1"), committed?.sections?.map { it.id })
        assertNull(committed?.reminders?.firstOrNull { it.sectionId == null })
    }

    @Test
    fun sectionHeaderDrag_canMoveOntoEmptyFirstSectionToBecomeFirst() {
        val sec1 = ListSection(id = "sec1", title = "First")
        val sec2 = ListSection(id = "sec2", title = "Second")
        val list = UserList(
            id = "l1",
            name = "List",
            color = Color.Blue,
            icon = "list.bullet",
            sections = listOf(sec1, sec2),
            reminders = emptyList(),
        )
        val bounds = mapOf(
            "section:sec1" to Rect(0f, 100f, 300f, 144f),
            "section:sec2" to Rect(0f, 200f, 300f, 244f),
            "section:__others__" to Rect(0f, 300f, 300f, 344f),
        )
        var committed: UserList? = null
        val drag = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(list)
            onCommitList = { committed = it }
        }
        drag.start("section:sec2", bounds["section:sec2"]!!, Offset(150f, 222f), {}, bounds)
        // Drag onto the lower half of the empty first section header (y = 130 in 100..144)
        drag.move(Offset(150f, 130f))
        assertEquals(44f, drag.shiftFor("section:sec1"), 0.01f)

        // Small downward jitter onto the shifted visual header stays in first position (hysteresis)
        drag.move(Offset(150f, 155f))
        assertEquals(44f, drag.shiftFor("section:sec1"), 0.01f)
        assertEquals(Offset(150f, 100f + 22f), drag.settleDestination())

        drag.finish()
        assertEquals(listOf("sec2", "sec1"), committed?.sections?.map { it.id })
    }

    @Test
    fun sectionHeaderDrag_settlesBeforeNextSectionHeaderAfterFooter() {
        val sec1 = ListSection(id = "sec1", title = "Work")
        val sec2 = ListSection(id = "sec2", title = "Home")
        val list = UserList(
            id = "l1",
            name = "List",
            color = Color.Blue,
            icon = "list.bullet",
            sections = listOf(sec1, sec2),
            reminders = listOf(rem("r1", "sec1"), rem("r2", "sec2")),
        )
        // Simulate footer + divider spacing between r2 (bottom=188) and Others (top=240)
        val bounds = mapOf(
            "section:sec1" to Rect(0f, 0f, 300f, 44f),
            "r1" to Rect(0f, 44f, 300f, 94f),
            "section:sec2" to Rect(0f, 94f, 300f, 138f),
            "r2" to Rect(0f, 138f, 300f, 188f),
            "section:__others__" to Rect(0f, 240f, 300f, 284f),
        )
        val drag = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(list)
        }
        drag.start("section:sec1", bounds["section:sec1"]!!, Offset(150f, 22f), {}, bounds)
        drag.move(Offset(150f, 160f))

        // Should settle right above Others (240 - 44 = 196), not overlapping r2 (188 - 44 = 144)
        assertEquals(Offset(150f, 196f + 22f), drag.settleDestination())
    }

    @Test
    fun crossListDrag_movesTaskFromSourceListToTargetListSection() {
        val srcTask = rem("r1", subtasks = listOf(sub("s1")))
        val srcList = UserList(id = "listA", name = "A", color = Color.Blue, icon = "list.bullet", reminders = listOf(srcTask))

        val secB = ListSection(id = "secB", title = "Work")
        val targetTask = rem("r2", sectionId = "secB")
        val targetList = UserList(
            id = "listB",
            name = "B",
            color = Color.Green,
            icon = "list.bullet",
            sections = listOf(secB),
            reminders = listOf(targetTask),
        )

        var removedFromSrc: String? = null
        var committedTarget: UserList? = null
        val drag = ReminderListDrag().apply {
            list = srcList
            entries = buildListEntries(srcList)
            onRemoveFromSource = { srcId, moving ->
                if (moving is ReminderDragEntry.MainTask && moving.reminder.id == "r1") removedFromSrc = srcId
            }
            onCommitList = { committedTarget = it }
        }

        drag.start("r1", Rect(0f, 0f, 300f, 60f), Offset(150f, 30f), {}, mapOf("r1" to Rect(0f, 0f, 300f, 60f)))

        // Simulate navigating to listB while still holding r1
        drag.list = targetList
        drag.entries = buildListEntries(targetList)
        drag.bounds = mapOf(
            "section:secB" to Rect(0f, 0f, 300f, 44f),
            "r2" to Rect(0f, 44f, 300f, 104f),
        )

        drag.move(Offset(150f, 95f))
        assertEquals(0f, drag.shiftFor("r2"), 0.01f)
        drag.finish()

        assertEquals("listA", removedFromSrc)
        assertEquals(listOf("r2", "r1"), committedTarget?.reminders?.map { it.id })
        assertEquals("secB", committedTarget?.reminders?.first { it.id == "r1" }?.sectionId)
        assertEquals(listOf("s1"), committedTarget?.reminders?.first { it.id == "r1" }?.subtasks?.map { it.id })
    }

    @Test
    fun draggingTaskIntoEmptySection_shiftsSectionFooterWithNextSection() {
        val sec1 = ListSection(id = "sec1", title = "Empty1")
        val sec2 = ListSection(id = "sec2", title = "Empty2")
        val rOther = rem("r1", sectionId = null)
        val list = UserList(
            id = "l1",
            name = "List",
            color = Color.Blue,
            icon = "list.bullet",
            sections = listOf(sec1, sec2),
            reminders = listOf(rOther),
        )
        val bounds = mapOf(
            "section:sec1" to Rect(0f, 0f, 300f, 44f),
            "section:sec2" to Rect(0f, 94f, 300f, 138f),
            "r1" to Rect(0f, 188f, 300f, 248f),
        )
        val drag = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(list)
        }
        drag.start("r1", bounds["r1"]!!, Offset(150f, 218f), {}, bounds)
        // Drag r1 just below sec1 header (y = 35 -> dropAfter = true on sec1)
        drag.move(Offset(150f, 35f))

        assertEquals(60f, drag.shiftFor("section:sec2"), 0.01f)
        assertEquals(60f, drag.footerShiftForSection("sec1"), 0.01f)
    }

    @Test
    fun sourceOnlyMode_doesNotReorderSearchResults_butDropsIntoTargetList() {
        val r1 = rem("r1")
        val r2 = rem("r2")
        val searchBounds = mapOf(
            "listA_r1" to Rect(0f, 0f, 300f, 60f),
            "listA_r2" to Rect(0f, 60f, 300f, 120f),
        )
        var removedFromSrc: String? = null
        var committedTarget: UserList? = null
        val drag = ReminderListDrag().apply {
            this.list = null
            this.sourceOnlyMode = true
            this.entries = listOf(
                ReminderDragEntry.MainTask("listA_r1", r1, null, sourceListId = "listA"),
                ReminderDragEntry.MainTask("listA_r2", r2, null, sourceListId = "listA"),
            )
            this.onRemoveFromSource = { srcId, _ -> removedFromSrc = srcId }
            this.onCommitList = { committedTarget = it }
        }
        assertTrue(drag.canDrag("listA_r1"))
        drag.start("listA_r1", searchBounds["listA_r1"]!!, Offset(150f, 30f), {}, searchBounds)
        drag.move(Offset(150f, 100f))
        assertEquals(0f, drag.shiftFor("listA_r2"), 0.01f)
        drag.finish()
        assertNull(committedTarget)
        assertNull(removedFromSrc)

        // Second finger navigates to targetList B
        val r3 = rem("r3")
        val listB = UserList(id = "listB", name = "B", color = Color.Green, icon = "list.bullet", reminders = listOf(r3))
        val targetBounds = mapOf("r3" to Rect(0f, 0f, 300f, 60f))
        drag.list = listB
        drag.sourceOnlyMode = false
        drag.entries = buildListEntries(listB)
        drag.bounds = targetBounds
        drag.move(Offset(150f, 10f))
        assertEquals(60f, drag.shiftFor("r3"), 0.01f)
        drag.finish()

        assertEquals("listA", removedFromSrc)
        assertEquals(listOf("r1", "r3"), committedTarget?.reminders?.map { it.id })
    }

    @Test
    fun aggregateMode_nonDraggableHeader_andAggregateDropCallback() {
        val r1 = rem("r1")
        val r2 = rem("r2")
        val bounds = mapOf(
            "group-list:listA" to Rect(0f, 0f, 300f, 40f),
            "r1" to Rect(0f, 40f, 300f, 100f),
            "group-list:listB" to Rect(0f, 100f, 300f, 140f),
            "r2" to Rect(0f, 140f, 300f, 200f),
        )
        var capturedDrop: AggregateDragDrop? = null
        val drag = ReminderListDrag().apply {
            this.aggregateId = "group:g1"
            this.entries = listOf(
                ReminderDragEntry.SectionHeader("group-list:listA", "list:listA", "A", draggable = false),
                ReminderDragEntry.MainTask("r1", r1, "list:listA:", sourceListId = "listA"),
                ReminderDragEntry.SectionHeader("group-list:listB", "list:listB", "B", draggable = false),
                ReminderDragEntry.MainTask("r2", r2, "list:listB:", sourceListId = "listB"),
            )
            this.onCommitAggregateMove = { capturedDrop = it }
        }
        assertFalse(drag.canDrag("group-list:listA"))
        assertTrue(drag.canDrag("r1"))

        drag.start("r1", bounds["r1"]!!, Offset(150f, 70f), {}, bounds)
        drag.move(Offset(150f, 192f))
        drag.finish()

        assertTrue(capturedDrop != null)
        assertEquals(true, capturedDrop?.isSameView)
        assertEquals("listA", capturedDrop?.sourceListId)
        assertEquals("list:listB:", capturedDrop?.targetSectionId)
    }

    @Test
    fun crossListDrag_dropsIntoEmptyTargetList() {
        val r1 = rem("r1")
        val listA = UserList(id = "listA", name = "A", color = Color.Blue, icon = "list.bullet", reminders = listOf(r1))
        val emptyB = UserList(id = "listB", name = "B", color = Color.Green, icon = "list.bullet", reminders = emptyList())
        val boundsA = mapOf("r1" to Rect(0f, 0f, 300f, 60f))
        var removedFromSrc: String? = null
        var committedTarget: UserList? = null
        val drag = ReminderListDrag().apply {
            this.list = listA
            this.entries = buildListEntries(listA)
            this.onRemoveFromSource = { srcId, _ -> removedFromSrc = srcId }
            this.onCommitList = { committedTarget = it }
        }
        drag.start("r1", boundsA["r1"]!!, Offset(150f, 30f), {}, boundsA)

        // Navigate to empty listB
        drag.list = emptyB
        drag.entries = emptyList()
        drag.bounds = emptyMap()
        drag.emptyListTargetRect = Rect(0f, 100f, 300f, 300f)
        drag.move(Offset(150f, 180f))
        drag.finish()

        assertEquals("listA", removedFromSrc)
        assertEquals(listOf("r1"), committedTarget?.reminders?.map { it.id })
    }

    @Test
    fun homeDropTarget_dropsReminderOntoHomeList() {
        val r1 = rem("r1")
        val listA = UserList(id = "listA", name = "A", color = Color.Blue, icon = "list.bullet", reminders = listOf(r1))
        val boundsA = mapOf("r1" to Rect(0f, 0f, 300f, 60f))
        var droppedHomeListId: String? = null
        val drag = ReminderListDrag().apply {
            this.list = listA
            this.entries = buildListEntries(listA)
            this.homeDropTargets = mapOf("listB" to Rect(0f, 200f, 300f, 260f))
            this.onDropToHomeList = { droppedHomeListId = it }
        }
        drag.start("r1", boundsA["r1"]!!, Offset(150f, 30f), {}, boundsA)
        // Navigate back to Home
        drag.list = null
        drag.aggregateId = null
        drag.entries = emptyList()
        drag.move(Offset(150f, 230f))
        assertEquals("listB", drag.hoveredHomeListId)
        drag.finish()
        assertEquals("listB", droppedHomeListId)
    }

    @Test
    fun titleSortDrag_autoSwitchesToManualAndPreservesVisualOrder() {
        val rZ = ListReminder(id = "rZ", title = "Zebra")
        val rA = ListReminder(id = "rA", title = "Apple")
        val rM = ListReminder(id = "rM", title = "Mango")
        // Stored manual order is Z, A, M; title-sorted visual order is A, M, Z
        val list = UserList(
            id = "l1",
            name = "List",
            color = Color.Blue,
            icon = "list.bullet",
            sort = "title",
            reminders = listOf(rZ, rA, rM),
        )
        val sortedList = list.copy(reminders = sortedReminders(list))
        val bounds = mapOf(
            "rA" to Rect(0f, 0f, 300f, 60f),
            "rM" to Rect(0f, 60f, 300f, 120f),
            "rZ" to Rect(0f, 120f, 300f, 180f),
        )
        var committed: UserList? = null
        val drag = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(sortedList)
            onCommitList = { committed = it }
        }
        // Drag rZ before rM (between rA and rM)
        drag.start("rZ", bounds["rZ"]!!, Offset(150f, 150f), {}, bounds)
        drag.move(Offset(150f, 70f))
        drag.finish()

        assertEquals("manual", committed?.sort)
        assertEquals(listOf("rA", "rZ", "rM"), committed?.reminders?.map { it.id })
    }

    @Test
    fun titleSortNesting_createsSubtaskAndSwitchesToManual() {
        val rZ = ListReminder(id = "rZ", title = "Zebra")
        val rA = ListReminder(id = "rA", title = "Apple")
        val list = UserList(
            id = "l1",
            name = "List",
            color = Color.Blue,
            icon = "list.bullet",
            sort = "title",
            reminders = listOf(rZ, rA),
        )
        val sortedList = list.copy(reminders = sortedReminders(list))
        val bounds = mapOf(
            "rA" to Rect(0f, 0f, 300f, 60f),
            "rZ" to Rect(0f, 60f, 300f, 120f),
        )
        var committed: UserList? = null
        val drag = ReminderListDrag().apply {
            this.list = list
            this.entries = buildListEntries(sortedList)
            onCommitList = { committed = it }
        }
        drag.start("rZ", bounds["rZ"]!!, Offset(150f, 90f), {}, bounds)
        drag.move(Offset(150f, 30f))
        drag.hovered = "rA"
        drag.finish()

        assertEquals("manual", committed?.sort)
        assertEquals(listOf("rA"), committed?.reminders?.map { it.id })
        assertEquals(listOf("rZ"), committed?.reminders?.first()?.subtasks?.map { it.id })
    }

    @Test
    fun homeDropTarget_worksWithSectionHeaderEvenInSidebarMode() {
        val sec1 = ListSection(id = "sec1", title = "Work")
        val listA = UserList(
            id = "listA",
            name = "A",
            color = Color.Blue,
            icon = "list.bullet",
            sections = listOf(sec1),
            reminders = listOf(rem("r1", sectionId = "sec1")),
        )
        val boundsA = mapOf(
            "section:sec1" to Rect(350f, 0f, 650f, 44f),
            "r1" to Rect(350f, 44f, 650f, 104f),
            "section:__others__" to Rect(350f, 104f, 650f, 148f),
        )
        var droppedHomeListId: String? = null
        val drag = ReminderListDrag().apply {
            this.list = listA
            this.entries = buildListEntries(listA)
            this.homeDropTargets = mapOf("listB" to Rect(0f, 200f, 300f, 260f))
            this.onDropToHomeList = { droppedHomeListId = it }
        }
        drag.start("section:sec1", boundsA["section:sec1"]!!, Offset(450f, 22f), {}, boundsA)
        drag.move(Offset(150f, 230f))
        assertEquals("listB", drag.hoveredHomeListId)
        drag.finish()
        assertEquals("listB", droppedHomeListId)
    }

    @Test
    fun crossListSectionDrag_movesSectionAndRemindersIntoOpenedTargetList() {
        val sec1 = ListSection(id = "sec1", title = "Work")
        val r1 = rem("r1", sectionId = "sec1")
        val listA = UserList(
            id = "listA",
            name = "A",
            color = Color.Blue,
            icon = "list.bullet",
            sections = listOf(sec1),
            reminders = listOf(r1),
        )
        val secB = ListSection(id = "secB", title = "TargetSec")
        val r2 = rem("r2", sectionId = "secB")
        val listB = UserList(
            id = "listB",
            name = "B",
            color = Color.Green,
            icon = "list.bullet",
            sections = listOf(secB),
            reminders = listOf(r2),
        )
        val boundsA = mapOf(
            "section:sec1" to Rect(0f, 0f, 300f, 44f),
            "r1" to Rect(0f, 44f, 300f, 104f),
            "section:__others__" to Rect(0f, 104f, 300f, 148f),
        )
        val boundsB = mapOf(
            "section:secB" to Rect(0f, 0f, 300f, 44f),
            "r2" to Rect(0f, 44f, 300f, 104f),
            "section:__others__" to Rect(0f, 104f, 300f, 148f),
        )
        var removedSrcId: String? = null
        var committedTarget: UserList? = null
        val drag = ReminderListDrag().apply {
            this.list = listA
            this.entries = buildListEntries(listA)
            onRemoveFromSource = { srcId, _ -> removedSrcId = srcId }
            onCommitList = { committedTarget = it }
        }
        drag.start("section:sec1", boundsA["section:sec1"]!!, Offset(150f, 22f), {}, boundsA)

        // Navigate back to Home (list = null) then open listB
        drag.list = null
        drag.entries = emptyList()
        drag.bounds = emptyMap()

        drag.list = listB
        drag.entries = buildListEntries(listB)
        drag.bounds = boundsB
        drag.move(Offset(150f, 10f))
        drag.finish()

        assertEquals("listA", removedSrcId)
        assertEquals(listOf("sec1", "secB"), committedTarget?.sections?.map { it.id })
        assertEquals(setOf("r2", "r1"), committedTarget?.reminders?.map { it.id }?.toSet())
    }
}
