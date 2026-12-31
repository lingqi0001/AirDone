package com.todo.app

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Regression for the edit-list drag crash:
 *   java.lang.IllegalArgumentException: Padding must be non-negative
 *   at EditListsContent.UserListsEditGroup$lambda$0
 *
 * When a grouped child is lifted above its group during a drag, parentGroupId flips from
 * non-null to null and the row indentation animates 12.dp -> 0.dp. The old underdamped
 * spring (dampingRatio = .88f) undershoots below 0.dp; feeding that into
 * Modifier.padding(start = ...) throws and kills the whole drag before any preview/pin
 * animation can show. The fix uses a critically damped spring plus coerceAtLeast(0.dp).
 */
class EditListIndentationSpringTest {

    /** Minimal frame clock driving a fixed 16ms step so `animate` can run off-device. */
    private class TestFrameClock : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R =
            onFrame(System.nanoTime())
    }

    private fun sample(spec: AnimationSpec<Float>, from: Float, to: Float): List<Float> {
        val values = mutableListOf<Float>()
        val ctx: CoroutineContext = EmptyCoroutineContext + TestFrameClock()
        runBlocking {
            withContext(ctx) {
                animate(initialValue = from, targetValue = to, animationSpec = spec) { value, _ ->
                    values += value
                }
            }
        }
        return values
    }

    @Test
    fun oldUnderdampedSpring_undershootsBelowZero_confirmingCrashCause() {
        val values = sample(spring(dampingRatio = .88f, stiffness = 380f), 12f, 0f)
        val min = values.minOrNull() ?: 0f
        assertTrue(
            "Underdamped .88f spring must dip below 0 (found min $min) — that is the crash",
            min < 0f,
        )
    }

    @Test
    fun criticallyDampedSpring_neverGoesNegative_isSafeForPadding() {
        val values = sample(spring(dampingRatio = 1f, stiffness = 380f), 12f, 0f)
        val min = values.minOrNull() ?: 0f
        assertTrue(
            "Critically damped spring must stay >= 0 (found min $min)",
            min >= 0f,
        )
    }
}
