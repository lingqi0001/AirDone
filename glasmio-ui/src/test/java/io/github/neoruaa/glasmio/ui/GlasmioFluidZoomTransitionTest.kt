package io.github.neoruaa.glasmio.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlasmioFluidZoomTransitionTest {

    private fun createState(
        config: GlasmioFluidZoomConfig = GlasmioFluidZoomConfig(),
    ): Pair<GlasmioFluidZoomState<String>, CoroutineScope> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val state = GlasmioFluidZoomState<String>(scope, config).apply {
            hostOriginInRoot = Offset.Zero
            hostSize = Size(1080f, 2400f)
            densityPx = 3f
            windowTopLeftRadiusPx = 120f
            windowTopRightRadiusPx = 120f
            windowBottomRightRadiusPx = 120f
            windowBottomLeftRadiusPx = 120f
        }
        return state to scope
    }

    @Test
    fun `frame interpolates from source bounds to full screen and translucent to opaque`() = runBlocking {
        val (state, scope) = createState()
        try {
            val row = Rect(60f, 900f, 1020f, 1104f)
            state.recordSourceBounds("item-1", row)
            state.open("item-1")
            // Check start state at p=0 before spring advances.
            state.openProgress.snapTo(0f)
            val startFrame = state.currentFrame()
            assertEquals(row.left, startFrame.outerRect.left, 0.5f)
            assertEquals(row.top, startFrame.outerRect.top, 0.5f)
            assertEquals(row.right, startFrame.outerRect.right, 0.5f)
            assertEquals(row.bottom, startFrame.outerRect.bottom, 0.5f)
            assertEquals(18f * 3f, startFrame.topStartRadiusPx, 0.5f)
            assertEquals(0.65f, startFrame.outerContainerAlpha, 0.01f)
            assertEquals("item-1", state.hiddenSourceKey)

            // Mid-point checks: horizontal edges fill screen earlier than vertical top/bottom.
            state.openProgress.snapTo(0.6f)
            val midFrame = state.currentFrame()
            assertEquals(0f, midFrame.outerRect.left, 0.5f)
            assertEquals(1080f, midFrame.outerRect.right, 0.5f)
            assertTrue(midFrame.outerRect.top > 0f && midFrame.outerRect.top < row.top)
            assertTrue(midFrame.outerRect.bottom > row.bottom && midFrame.outerRect.bottom < 2400f)
            assertTrue(midFrame.outerContainerAlpha in 0.66f..0.99f)
            assertFalse(midFrame.isSettledOpen)

            // Settled open state: full screen, opaque, device corner radius.
            state.openProgress.snapTo(1f)
            val endFrame = state.currentFrame()
            assertEquals(0f, endFrame.outerRect.left, 0.5f)
            assertEquals(0f, endFrame.outerRect.top, 0.5f)
            assertEquals(1080f, endFrame.outerRect.right, 0.5f)
            assertEquals(2400f, endFrame.outerRect.bottom, 0.5f)
            assertEquals(1f, endFrame.outerContainerAlpha, 0.001f)
            assertTrue(endFrame.isSettledOpen)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `recordSourceBounds inverts active list scale back to resting bounds`() = runBlocking {
        val (state, scope) = createState()
        try {
            val pivot = Offset(540f, 1000f)
            state.listPivotInHost = pivot
            val resting = Rect(60f, 600f, 1020f, 804f)
            state.recordSourceBounds("item-1", resting)
            state.open("item-1")

            // While opening before full occlusion (<0.85), list scale stays strictly 1.0f.
            state.openProgress.snapTo(0.5f)
            assertEquals(1f, state.listContentScale, 0.0001f)

            // Once occluded behind opaque detail page (p=1.0), list settles silently at 0.82f.
            state.openProgress.snapTo(1f)
            val scale = state.listContentScale
            assertEquals(0.82f, scale, 0.0001f)

            val scaledReported = Rect(
                left = pivot.x + (resting.left - pivot.x) * scale,
                top = pivot.y + (resting.top - pivot.y) * scale,
                right = pivot.x + (resting.right - pivot.x) * scale,
                bottom = pivot.y + (resting.bottom - pivot.y) * scale,
            )
            state.recordSourceBounds("item-1", scaledReported, ancestorScale = scale)
            val recovered = state.sourceBounds["item-1"]!!
            assertEquals(resting.left, recovered.left, 0.2f)
            assertEquals(resting.top, recovered.top, 0.2f)
            assertEquals(resting.right, recovered.right, 0.2f)
            assertEquals(resting.bottom, recovered.bottom, 0.2f)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `gesture pull couples container scale offset and effective progress`() = runBlocking {
        val (state, scope) = createState()
        try {
            state.recordSourceBounds("item-1", Rect(60f, 900f, 1020f, 1104f))
            state.open("item-1")
            state.openProgress.snapTo(1f)

            state.updateGestureSync(pull = 0.65f, offset = Offset(40f, 200f))
            val dragged = state.currentFrame()
            assertFalse(dragged.isSettledOpen)
            assertTrue(dragged.outerRect.width < 1080f)
            assertTrue(dragged.outerRect.center.y > 1200f)
            assertTrue(dragged.progress < 1f)
            assertTrue(dragged.outerContainerAlpha < 1f)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `closing deleted or offscreen item triggers fallback dismiss without hiding missing source`() = runBlocking {
        val (state, scope) = createState()
        try {
            state.recordSourceBounds("item-1", Rect(60f, 900f, 1020f, 1104f))
            state.open("item-1")
            state.openProgress.snapTo(1f)

            // Simulate item removed or scrolled completely offscreen.
            state.removeSourceBounds("item-1")
            state.close()

            assertTrue(state.isClosing)
            assertTrue(state.isFallbackDismiss)
            assertFalse(state.hiddenSourceKey == "item-1")
            assertNull(state.hiddenSourceKey)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `closing list scale recovers nonlinearly fast-start slow-finish to 1f`() = runBlocking {
        val (state, scope) = createState()
        try {
            state.recordSourceBounds("item-1", Rect(60f, 900f, 1020f, 1104f))
            state.open("item-1")
            state.openProgress.snapTo(1f)
            assertEquals(0.82f, state.listContentScale, 0.0001f)

            state.close()
            state.openProgress.snapTo(0.5f)
            val midScale = state.listContentScale
            // Non-linear ease-out: >50% of (0.82 -> 1.0) recovery (>0.91) has occurred by p=0.5.
            assertTrue(midScale > 0.91f && midScale < 1f)

            state.openProgress.snapTo(0f)
            assertEquals(1f, state.listContentScale, 0.0001f)
        } finally {
            scope.cancel()
        }
    }
}
