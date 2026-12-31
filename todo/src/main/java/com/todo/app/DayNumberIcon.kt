package com.todo.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Stroke outlines for digits 0–9 in a 3.4 × 6.2 box (24-unit icon grid). */
private fun androidx.compose.ui.graphics.vector.PathBuilder.dayDigit(d: Int, x: Float, y: Float) {
    fun m(a: Float, b: Float) = moveTo(x + a, y + b)
    fun l(a: Float, b: Float) = lineTo(x + a, y + b)
    fun arc(r: Float, a: Float, b: Float, large: Boolean = false) =
        arcTo(r, r, 0f, isMoreThanHalf = large, isPositiveArc = true, x1 = x + a, y1 = y + b)
    fun circle(cx: Float, cy: Float, r: Float) { m(cx - r, cy); arc(r, cx + r, cy); arc(r, cx - r, cy) }
    when (d) {
        0 -> { m(0f, 1.7f); arc(1.7f, 3.4f, 1.7f); l(3.4f, 4.5f); arc(1.7f, 0f, 4.5f); close() }
        1 -> { m(0.5f, 1.3f); l(2.1f, 0f); l(2.1f, 6.2f) }
        2 -> { m(0f, 1.7f); arc(1.7f, 3.4f, 1.7f); curveTo(x + 3.4f, y + 3.3f, x, y + 4.4f, x, y + 6.2f); l(3.4f, 6.2f) }
        3 -> { m(0.2f, 0f); l(3.2f, 0f); l(1.6f, 2.5f); arc(1.85f, 0.18f, 5.54f, large = true) }
        4 -> { m(2.6f, 6.2f); l(2.6f, 0f); l(0f, 4.2f); l(3.4f, 4.2f) }
        5 -> { m(3.2f, 0f); l(0.5f, 0f); l(0.68f, 2.75f); arc(1.85f, 0.18f, 5.54f, large = true) }
        6 -> { m(2.9f, 0f); curveTo(x + 1.4f, y + 0.6f, x, y + 2.4f, x - 0.05f, y + 4.45f); circle(1.7f, 4.45f, 1.75f) }
        7 -> { m(0f, 0f); l(3.4f, 0f); l(1.2f, 6.2f) }
        8 -> { circle(1.7f, 1.45f, 1.45f); circle(1.7f, 4.55f, 1.65f) }
        else -> { m(0.5f, 6.2f); curveTo(x + 2f, y + 5.6f, x + 3.4f, y + 3.8f, x + 3.45f, y + 1.75f); circle(1.7f, 1.75f, 1.75f) }
    }
}

/** Calendar page showing [day], like SF Symbols' "N.calendar" (used for the Calendar tab). */
private val dayCalendarIcons = java.util.concurrent.ConcurrentHashMap<Int, androidx.compose.ui.graphics.vector.ImageVector>()
internal fun dayCalendarIcon(day: Int): androidx.compose.ui.graphics.vector.ImageVector = dayCalendarIcons.getOrPut(day) {
    val ink = androidx.compose.ui.graphics.SolidColor(Color.Black)
    androidx.compose.ui.graphics.vector.ImageVector.Builder("Calendar$day", 24.dp, 24.dp, 24f, 24f)
        // Body outline.
        .addPath(
            androidx.compose.ui.graphics.vector.PathData {
                moveTo(6.5f, 4.5f); lineTo(17.5f, 4.5f)
                arcTo(3f, 3f, 0f, false, true, 20.5f, 7.5f); lineTo(20.5f, 17.5f)
                arcTo(3f, 3f, 0f, false, true, 17.5f, 20.5f); lineTo(6.5f, 20.5f)
                arcTo(3f, 3f, 0f, false, true, 3.5f, 17.5f); lineTo(3.5f, 7.5f)
                arcTo(3f, 3f, 0f, false, true, 6.5f, 4.5f); close()
            },
            stroke = ink, strokeLineWidth = 1.7f,
        )
        // Filled header band.
        .addPath(
            androidx.compose.ui.graphics.vector.PathData {
                moveTo(3.5f, 8.7f); lineTo(3.5f, 7.5f)
                arcTo(3f, 3f, 0f, false, true, 6.5f, 4.5f); lineTo(17.5f, 4.5f)
                arcTo(3f, 3f, 0f, false, true, 20.5f, 7.5f); lineTo(20.5f, 8.7f); close()
            },
            fill = ink,
        )
        .addPath(
            androidx.compose.ui.graphics.vector.PathData {
                val digits = day.toString().map { it - '0' }
                val gap = 1.3f
                val total = digits.size * 3.4f + (digits.size - 1) * gap
                var x = 12f - total / 2f
                digits.forEach { dayDigit(it, x, 11.6f); x += 3.4f + gap }
            },
            stroke = ink, strokeLineWidth = 1.55f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
        .build()
}
