package io.github.neoruaa.glasmio.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetLayoutTest {
    private fun tablet(keyboardBottom: Float = 0f, attached: Boolean = true) = IosSheetLayout.page(
        width = 2316f, height = 1512f, safeTop = 20f, safeLeft = 0f,
        safeBottom = 40f, safeRight = 0f, keyboardBottom = keyboardBottom,
        density = 2f, hasMultipleDetents = true, edgeAttachedInCompactHeight = false,
        edgeAttachedInWideWidth = attached,
    )

    @Test fun tabletPageCoversTransparentNavigationAreaAtEveryDetent() {
        val layout = tablet()
        val anchors = layout.anchors(skipPartiallyExpanded = false)
        val medium = requireNotNull(anchors.medium)
        assertEquals(IosSheetPlacement.WideBottom, layout.placement)
        assertEquals(40f, layout.safeBottom, 0f)
        for (offset in listOf(anchors.large, (anchors.large + medium) / 2f, medium)) {
            val frame = layout.frame(offset, medium)
            assertEquals(1512f, frame.visibleTop + frame.visibleHeight, .001f)
            assertEquals(0f, frame.bottomInset, 0f)
            assertEquals(2316f / 2f, frame.visibleLeft + frame.visibleWidth / 2f, .001f)
        }
    }

    @Test fun attachedTabletPageLiftsAboveKeyboardAndPreservesBottomContentInset() {
        val layout = tablet(keyboardBottom = 500f)
        val anchors = layout.anchors(skipPartiallyExpanded = true)
        val frame = layout.frame(anchors.large, anchors.large)
        assertEquals(1012f, frame.visibleTop + frame.visibleHeight, .001f)
        assertEquals(40f, layout.safeBottom, 0f)
        assertTrue(frame.visibleHeight > 0f)
    }

    @Test fun floatingPopoverRetainsItsBottomMargin() {
        val layout = tablet(attached = false)
        val anchors = layout.anchors(skipPartiallyExpanded = true, fitContentHeight = 360f)
        val frame = layout.frame(anchors.large, anchors.large, fullHeightDetentAvailable = false)
        assertEquals(IosSheetPlacement.Floating, layout.placement)
        assertTrue(frame.visibleTop + frame.visibleHeight < 1512f)
        assertEquals(360f, frame.visibleHeight, .001f)
    }
}
