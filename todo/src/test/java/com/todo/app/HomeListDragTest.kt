package com.todo.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeListDragTest {

    private fun list(id: String, isGroup: Boolean = false, parentGroupId: String? = null) =
        UserList(id = id, name = id, color = Color.Blue, icon = "list.bullet", isGroup = isGroup, parentGroupId = parentGroupId)

    private fun rowRect(index: Int, col: Int = 0): Rect {
        val left = col * 200f
        val top = index * 52f
        return Rect(left, top, left + 180f, top + 52f)
    }

    @Test
    fun dragDownPastSibling_shiftsAndSettlesAndReorders() {
        val items = listOf(list("a"), list("b"), list("c"))
        val bounds = mapOf("a" to rowRect(0), "b" to rowRect(1), "c" to rowRect(2))
        var reordered: List<UserList>? = null
        val drag = HomeListDrag().apply {
            this.items = items
            onReorder = { reordered = it }
        }
        // Grab "a" at its center (90, 26)
        drag.start("a", bounds["a"]!!, Offset(90f, 26f), {}, bounds)
        // Drag past 90% of "b" (y = 52 + 48 = 100)
        drag.move(Offset(90f, 100f))

        assertEquals(-52f, drag.shiftFor("b"), 0.01f)
        assertEquals(0f, drag.shiftFor("c"), 0.01f)
        assertEquals(Offset(90f, 52f + 26f), drag.settleDestination())

        drag.finish()
        assertEquals(listOf("b", "a", "c"), reordered?.map { it.id })
    }

    @Test
    fun dragUpBeforeSibling_shiftsAndSettlesAndReorders() {
        val items = listOf(list("a"), list("b"), list("c"))
        val bounds = mapOf("a" to rowRect(0), "b" to rowRect(1), "c" to rowRect(2))
        var reordered: List<UserList>? = null
        val drag = HomeListDrag().apply {
            this.items = items
            onReorder = { reordered = it }
        }
        drag.start("c", bounds["c"]!!, Offset(90f, 130f), {}, bounds)
        // Drag above 10% of "a" (y = 4)
        drag.move(Offset(90f, 4f))

        assertEquals(52f, drag.shiftFor("a"), 0.01f)
        assertEquals(52f, drag.shiftFor("b"), 0.01f)
        assertEquals(Offset(90f, 26f), drag.settleDestination())

        drag.finish()
        assertEquals(listOf("c", "a", "b"), reordered?.map { it.id })
    }

    @Test
    fun hoverOnList_triggersCreateGroupAndSettlesOnTarget() {
        val items = listOf(list("a"), list("b"), list("c"))
        val bounds = mapOf("a" to rowRect(0), "b" to rowRect(1), "c" to rowRect(2))
        var createdPair: Pair<String, String>? = null
        val drag = HomeListDrag().apply {
            this.items = items
            onCreate = { first, second -> createdPair = first.id to second.id }
        }
        drag.start("a", bounds["a"]!!, Offset(90f, 26f), {}, bounds)
        // Move to middle of "b" (y = 78)
        drag.move(Offset(90f, 78f))
        assertEquals("b", drag.hoverCandidate)

        // Simulate 350ms hover activation
        drag.hovered = "b"
        drag.move(Offset(90f, 78f))

        assertEquals(0f, drag.shiftFor("b"), 0.01f)
        assertEquals(Offset(90f, 52f + 26f), drag.settleDestination())

        drag.finish()
        assertEquals("a" to "b", createdPair)
    }

    @Test
    fun hoverOnGroup_movesListIntoGroupAsFirstChildAndSettlesBelowHeader() {
        val items = listOf(list("a"), list("b"), list("g", isGroup = true))
        val bounds = mapOf("a" to rowRect(0), "b" to rowRect(1), "g" to rowRect(2))
        var reordered: List<UserList>? = null
        val drag = HomeListDrag().apply {
            this.items = items
            onReorder = { reordered = it }
        }
        drag.start("a", bounds["a"]!!, Offset(90f, 26f), {}, bounds)
        // Move past "b" (y = 100) then onto middle of "g" (y = 130)
        drag.move(Offset(90f, 100f))
        drag.move(Offset(90f, 130f))
        assertEquals("g", drag.hoverCandidate)

        drag.hovered = "g"
        drag.move(Offset(90f, 130f))

        // "b" shifts to slot 0 (-52), "g" stays stationary (0f) under pointer, "a" settles right below "g" (156)
        assertEquals(-52f, drag.shiftFor("b"), 0.01f)
        assertEquals(0f, drag.shiftFor("g"), 0.01f)
        assertEquals(Offset(90f, 156f + 26f), drag.settleDestination())

        drag.finish()
        assertEquals(listOf("b", "g", "a"), reordered?.map { it.id })
        assertEquals("g", reordered?.first { it.id == "a" }?.parentGroupId)
    }

    @Test
    fun dragChildOutOfGroup_aboveHeaderAndBelowLastChild() {
        val items = listOf(list("g", isGroup = true), list("c1", parentGroupId = "g"), list("c2", parentGroupId = "g"))
        val bounds = mapOf("g" to rowRect(0), "c1" to rowRect(1), "c2" to rowRect(2))
        var reordered: List<UserList>? = null

        // Case 1: drag c1 above g
        val dragUp = HomeListDrag().apply {
            this.items = items
            onReorder = { reordered = it }
        }
        dragUp.start("c1", bounds["c1"]!!, Offset(90f, 78f), {}, bounds)
        dragUp.move(Offset(90f, 4f))
        dragUp.finish()
        assertEquals(listOf("c1", "g", "c2"), reordered?.map { it.id })
        assertNull(reordered?.first { it.id == "c1" }?.parentGroupId)

        // Case 2: drag c1 below c2's bottom edge (y = 165 > 156)
        reordered = null
        val dragDown = HomeListDrag().apply {
            this.items = items
            onReorder = { reordered = it }
        }
        dragDown.start("c1", bounds["c1"]!!, Offset(90f, 78f), {}, bounds)
        dragDown.move(Offset(90f, 165f))
        dragDown.finish()
        assertEquals(listOf("g", "c2", "c1"), reordered?.map { it.id })
        assertNull(reordered?.first { it.id == "c1" }?.parentGroupId)
    }

    @Test
    fun dragExpandedGroup_movesBlockWithoutNesting() {
        val items = listOf(
            list("a"),
            list("g", isGroup = true),
            list("c1", parentGroupId = "g"),
            list("b"),
        )
        val bounds = mapOf("a" to rowRect(0), "g" to rowRect(1), "c1" to rowRect(2), "b" to rowRect(3))
        var reordered: List<UserList>? = null
        val drag = HomeListDrag().apply {
            this.items = items
            onReorder = { reordered = it }
        }
        drag.start("g", bounds["g"]!!, Offset(90f, 78f), {}, bounds)
        drag.move(Offset(90f, 10f))

        // Group height is 2 rows = 104f
        assertEquals(104f, drag.shiftFor("a"), 0.01f)
        assertEquals(0f, drag.shiftFor("b"), 0.01f)
        assertEquals(Offset(90f, 26f), drag.settleDestination())

        drag.finish()
        assertEquals(listOf("g", "c1", "a", "b"), reordered?.map { it.id })
    }

    @Test
    fun dragListBelowCollapsedGroup_placesAfterGroupOutside() {
        val items = listOf(
            list("a"),
            list("g", isGroup = true),
            list("c1", parentGroupId = "g"),
        )
        val bounds = mapOf("a" to rowRect(0), "g" to rowRect(1))
        var reordered: List<UserList>? = null
        val drag = HomeListDrag().apply {
            this.items = items
            onReorder = { reordered = it }
        }
        drag.start("a", bounds["a"]!!, Offset(90f, 26f), {}, bounds)
        // Drag past 80% of collapsed group "g" (52 + 45 = 97)
        drag.move(Offset(90f, 97f))

        assertEquals(-52f, drag.shiftFor("g"), 0.01f)
        assertEquals(Offset(90f, 52f + 26f), drag.settleDestination())

        drag.finish()
        assertEquals(listOf("g", "c1", "a"), reordered?.map { it.id })
        assertNull(reordered?.first { it.id == "a" }?.parentGroupId)
    }
}
