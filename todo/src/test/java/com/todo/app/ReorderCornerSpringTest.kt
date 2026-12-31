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
 * Regression for the Edit Sections drag crash observed on device:
 *   java.lang.IllegalArgumentException: Corner size in Px can't be negative
 *   (topStart = -0.020380853, topEnd = -0.020380853, ...)
 *     at CornerBasedShape.createOutline -> BackgroundNode.drawOutline
 *
 * GlasmioReorderableGroup animates each row's top/bottom corner between 26.dp and 0.dp
 * while the row changes position in the list. The old underdamped spring (.86f) dips
 * below zero while settling toward 0.dp, and RoundedCornerShape turns any negative Dp
 * into a negative Px corner size, which Compose rejects during draw.
 */
class ReorderCornerSpringTest {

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
    fun oldUnderdampedSpring_dipsBelowZero_confirmingCrashCause() {
        val values = sample(spring(dampingRatio = .86f, stiffness = 380f), 26f, 0f)
        val min = values.minOrNull() ?: 0f
        assertTrue(
            "Underdamped .86f spring must dip below 0 (found min $min) — that is the crash",
            min < 0f,
        )
    }

    @Test
    fun criticallyDampedSpring_neverGoesNegative_isSafeForCornerRadius() {
        val values = sample(spring(dampingRatio = 1f, stiffness = 380f), 26f, 0f)
        val min = values.minOrNull() ?: 0f
        assertTrue(
            "Critically damped spring must stay >= 0 (found min $min)",
            min >= 0f,
        )
    }
}
