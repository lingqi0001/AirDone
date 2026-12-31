package com.todo.app

import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.offset
import kotlin.math.roundToInt

/**
 * One-shot start indents (dp) for a row that just changed level (indent / outdent) from the
 * context menu, keyed by reminder id. The row composed at the new level starts from the old
 * visual indent and springs to its resting one, instead of jumping. Main thread only.
 */
internal object ReminderIndentTransitions {
    private const val MAX_AGE_MS = 1_000L
    private val pending = HashMap<String, Pair<Float, Long>>()

    fun put(id: String, startDp: Float) {
        pending[id] = startDp to SystemClock.uptimeMillis()
    }

    /** Returns and clears the start indent; stale hints (row never composed) are dropped. */
    fun take(id: String): Float? {
        val (dp, at) = pending.remove(id) ?: return null
        return if (SystemClock.uptimeMillis() - at <= MAX_AGE_MS) dp else null
    }

    private val levelChangedAt = HashMap<String, Long>()

    /** Marks a reminder that just moved between levels (by swipe or menu). */
    fun markLevelChanged(id: String) {
        levelChangedAt[id] = SystemClock.uptimeMillis()
    }

    /** Whether [id] moved between levels within the last second. Not consumed: several parts of a row may ask. */
    fun recentlyChangedLevel(id: String): Boolean {
        val at = levelChangedAt[id] ?: return false
        if (SystemClock.uptimeMillis() - at <= MAX_AGE_MS) return true
        levelChangedAt.remove(id)
        return false
    }
}

/**
 * Leading gap whose width is read during layout, so animating it only re-lays out the row
 * instead of recomposing it every frame.
 */
@Composable
internal fun AnimatedIndentSpacer(widthDp: () -> Float) {
    Spacer(
        Modifier.layout { measurable, _ ->
            val px = (widthDp().coerceAtLeast(0f) * density).roundToInt()
            val placeable = measurable.measure(Constraints.fixed(px, 0))
            layout(px, 0) { placeable.place(0, 0) }
        },
    )
}

/** Start padding whose size is read during layout (see [AnimatedIndentSpacer]). */
internal fun Modifier.animatedStartIndent(indentDp: () -> Float): Modifier = layout { measurable, constraints ->
    val px = (indentDp().coerceAtLeast(0f) * density).roundToInt()
        .coerceAtMost(if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE)
    val placeable = measurable.measure(constraints.offset(horizontal = -px))
    val width = (placeable.width + px).coerceIn(constraints.minWidth, constraints.maxWidth)
    layout(width, placeable.height) { placeable.placeRelative(px, 0) }
}
