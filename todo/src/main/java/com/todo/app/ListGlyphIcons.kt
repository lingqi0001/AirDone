package com.todo.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.unit.dp

// List badge glyphs in one style: round 2.6-unit strokes plus solid dots on a 24-unit grid.
// Kept in sync with ITD's ListGlyphs.swift.

private val GlyphInk = SolidColor(Color.Black)

private fun PathBuilder.dot(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = cx + r, y1 = cy)
    arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = cx - r, y1 = cy)
    close()
}

private fun ImageVector.Builder.strokes(width: Float = 2.6f, alpha: Float = 1f, block: PathBuilder.() -> Unit) =
    addPath(
        PathData(block),
        stroke = GlyphInk,
        strokeAlpha = alpha,
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )

private fun ImageVector.Builder.fills(block: PathBuilder.() -> Unit) = addPath(PathData(block), fill = GlyphInk)

/** Groceries: shopping bag with a check. */
internal val GroceryBagIcon: ImageVector by lazy {
    ImageVector.Builder("GroceryBag", 24.dp, 24.dp, 24f, 24f)
        .strokes {
            moveTo(4.5f, 8f); lineTo(19.5f, 8f); lineTo(18.5f, 20.2f); lineTo(5.5f, 20.2f); close()
            moveTo(8.8f, 8f); lineTo(8.8f, 6.8f)
            arcTo(3.2f, 3.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 15.2f, y1 = 6.8f)
            lineTo(15.2f, 8f)
        }
        .strokes(width = 2.2f) {
            moveTo(9f, 14f); lineTo(11.2f, 16.2f); lineTo(15.2f, 11.8f)
        }
        .build()
}

/** Smart list: three slider tracks with offset knobs. */
internal val SmartSlidersIcon: ImageVector by lazy {
    ImageVector.Builder("SmartSliders", 24.dp, 24.dp, 24f, 24f)
        .strokes(alpha = 0.55f) {
            moveTo(3f, 6f); lineTo(21f, 6f)
            moveTo(3f, 12f); lineTo(21f, 12f)
            moveTo(3f, 18f); lineTo(21f, 18f)
        }
        .fills {
            dot(15.5f, 6f, 2.6f)
            dot(8f, 12f, 2.6f)
            dot(13f, 18f, 2.6f)
        }
        .build()
}
