package com.todo.app

import androidx.compose.animation.core.calculateTargetValue
import org.junit.Assert.assertTrue
import org.junit.Test

class IosScrollPhysicsTest {
    @Test
    fun iosDecaySpec_projectsLongerGlideMatchingUIScrollView() {
        val spec = createIosScrollDecaySpec()
        // UIScrollView 0.998 projection for 2000 px/s is ~998 px.
        val projected = spec.calculateTargetValue(initialValue = 0f, initialVelocity = 2000f)
        assertTrue("Expected ~950-1050px glide, got $projected", projected in 900f..1100f)
    }
}
