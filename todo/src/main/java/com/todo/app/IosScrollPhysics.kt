package com.todo.app

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.math.abs

/**
 * Matches iOS UIScrollView.DecelerationRate.normal (0.998 per ms):
 * -ln(0.998) * 1000 ~= 2.002 / s; Compose's exponentialDecay uses 4.2 * frictionMultiplier,
 * so 2.002 / 4.2 ~= 0.48f reproduces UIScrollView's long, low-friction glide and hands
 * unconsumed boundary velocity cleanly to the overscroll bounce effect.
 */
internal const val IOS_SCROLL_FRICTION_MULTIPLIER = 0.48f

internal fun createIosScrollDecaySpec(): DecayAnimationSpec<Float> =
    exponentialDecay(
        frictionMultiplier = IOS_SCROLL_FRICTION_MULTIPLIER,
        absVelocityThreshold = 0.5f,
    )

internal class IosFlingBehavior(
    private val decaySpec: DecayAnimationSpec<Float>,
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        if (abs(initialVelocity) <= 1f) return initialVelocity
        var velocityLeft = initialVelocity
        var lastValue = 0f
        AnimationState(
            initialValue = 0f,
            initialVelocity = initialVelocity,
        ).animateDecay(decaySpec) {
            val delta = value - lastValue
            val consumed = scrollBy(delta)
            lastValue = value
            velocityLeft = this.velocity
            if (abs(delta - consumed) > 0.5f) {
                cancelAnimation()
            }
        }
        return velocityLeft
    }
}

@Composable
internal fun rememberIosFlingBehavior(): FlingBehavior {
    val decaySpec = remember { createIosScrollDecaySpec() }
    return remember(decaySpec) { IosFlingBehavior(decaySpec) }
}
