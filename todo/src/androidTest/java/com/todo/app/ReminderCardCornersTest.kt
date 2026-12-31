package com.todo.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReminderCardCornersTest {
    @get:Rule val compose = createComposeRule()

    @Test fun expandedEditorKeepsFourCornersInsideClippedSection() {
        compose.setContent {
            Box(Modifier.width(280.dp).testTag("section").clipToBounds().background(Color.Black)) {
                AnimatedInlineExpandCard(animKey = "row") {
                    Spacer(Modifier.fillMaxWidth().height(150.dp))
                }
            }
        }
        compose.waitForIdle()
        assertFourCorners()
    }

    @Test fun heldRowKeepsFourCornersBeforeMenuOpens() {
        compose.setContent {
            Box(Modifier.width(280.dp).testTag("section").clipToBounds().background(Color.Black)) {
                SwipeableReminderRow(
                    id = "row", activeId = null, enabled = true, flagged = false,
                    onActivate = {}, onDetails = {}, onToggleFlag = {}, onDelete = {},
                ) { Spacer(Modifier.fillMaxWidth().height(64.dp)) }
            }
        }
        compose.mainClock.autoAdvance = false
        val section = compose.onNodeWithTag("section")
        section.performTouchInput { down(center) }
        try {
            compose.mainClock.advanceTimeBy(48)
            assertFourCorners()
            compose.mainClock.advanceTimeBy(160)
            assertFourCorners()
        } finally {
            section.performTouchInput { up() }
            compose.mainClock.autoAdvance = true
        }
    }

    private fun assertFourCorners() {
        val image = compose.onNodeWithTag("section").captureToImage().toPixelMap()
        val centerX = image.width / 2
        val filledRows = (0 until image.height).filter { image[centerX, it].red > 0.08f }
        assertTrue("The card should be visible", filledRows.isNotEmpty())
        val inset = with(compose.density) { 2.dp.roundToPx() }
        for (x in listOf(inset, image.width - 1 - inset)) {
            assertTrue("The card should reach the side at mid-height", image[x, image.height / 2].red > 0.08f)
            for (y in listOf(filledRows.first() + inset, filledRows.last() - inset)) {
                assertTrue("Corner ($x, $y) should expose the section background", image[x, y].red < 0.02f)
            }
        }
    }
}
