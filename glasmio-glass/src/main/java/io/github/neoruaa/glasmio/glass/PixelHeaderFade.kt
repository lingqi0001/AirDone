package io.github.neoruaa.glasmio.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.ceil

private val Bayer4 = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

/**
 * The pixel counterpart of a header's progressive blur: [page] colour behind the title and controls, then an
 * ordered-dither fade in 2-cell blocks over [fade] px, shown in four steps as [progress] rises.
 */
fun DrawScope.drawPixelHeaderFade(page: Color, progress: Float, u: Int, fade: Float) {
    val p = ceil(progress.coerceIn(0f, 1f) * 4f) / 4f
    if (p <= 0f) return
    val color = page.copy(alpha = p)
    val block = (u * 2).toFloat()
    val solid = (size.height - fade).coerceAtLeast(0f)
    drawRect(color, size = Size(size.width, solid))
    val rows = ceil(fade / block).toInt()
    val cols = ceil(size.width / block).toInt()
    for (r in 0 until rows) {
        val density = 1f - (r + 1f) / (rows + 1f)
        val y = solid + r * block
        for (c in 0 until cols) {
            if (Bayer4[(r % 4) * 4 + (c % 4)] < density * 16f) {
                drawRect(color, Offset(c * block, y), Size(block, block))
            }
        }
    }
}
