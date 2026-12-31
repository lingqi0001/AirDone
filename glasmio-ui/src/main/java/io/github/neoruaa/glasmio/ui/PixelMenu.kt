package io.github.neoruaa.glasmio.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

// ───────────────────────── 8-bit menu skin ─────────────────────────
//
// When an app provides [LocalGlasmioPixelMenu], every GlasmioMenu, cascading submenu, row and separator is drawn
// as a raised pixel panel instead of glass. Motion runs on a few discrete frames (unrolling panels, a hopping
// selection block, a snapping chevron) so nothing ever lands between cells.

/** Colours for the pixel menu skin. */
@Immutable
class GlasmioPixelMenuStyle(
    val panel: Color,
    val panelHi: Color,
    val panelShade: Color,
    val outline: Color,
    val shadow: Color,
    val ink: Color,
    val inkDim: Color,
    val accent: Color,
    val accentHi: Color,
    val accentShade: Color,
    val onAccent: Color,
    val cell: Dp = 2.dp,
)

/** Non-null switches every menu in the composition to the pixel skin. */
val LocalGlasmioPixelMenu = staticCompositionLocalOf<GlasmioPixelMenuStyle?> { null }

internal val PixelMenuOpenSpec = tween<Float>(durationMillis = 210, easing = LinearEasing)
internal val PixelMenuCloseSpec = tween<Float>(durationMillis = 150, easing = LinearEasing)
internal val PixelSubmenuOpenSpec = tween<Float>(durationMillis = 180, easing = LinearEasing)
internal val PixelSubmenuCloseSpec = tween<Float>(durationMillis = 140, easing = LinearEasing)

/** Quantises [p] onto [steps] discrete frames; only the very end reaches 1. */
internal fun pixelSteps(p: Float, steps: Int): Float {
    val c = p.coerceIn(0f, 1f)
    return if (c >= 0.999f) 1f else floor(c * steps) / steps
}

/** Unroll frames for the opening panel: (height fraction, width fraction, bounce cells). */
private val UnrollFrames = arrayOf(
    Triple(0.12f, 0.55f, 0),
    Triple(0.30f, 0.70f, 0),
    Triple(0.52f, 0.85f, 0),
    Triple(0.78f, 1.00f, 0),
    Triple(1.00f, 1.00f, 1),
    Triple(1.00f, 1.00f, 0),
)

internal class PixelPanelFrame(val x: Int, val y: Int, val w: Int, val h: Int)

/** The panel rectangle (in cells) for an opening progress, unrolling away from the anchor edge. */
internal fun pixelUnrollFrame(progress: Float, fullW: Int, fullH: Int, pivotX: Float, fromBottom: Boolean): PixelPanelFrame? {
    if (progress <= 0f) return null
    val index = if (progress >= 0.999f) UnrollFrames.lastIndex
        else (progress * UnrollFrames.size).toInt().coerceIn(0, UnrollFrames.lastIndex)
    val (hf, wf, bounce) = UnrollFrames[index]
    val h = max(4, (fullH * hf).roundToInt()).coerceAtMost(fullH)
    val w = max(6, (fullW * wf).roundToInt()).coerceAtMost(fullW)
    val x = ((fullW - w) * pivotX.coerceIn(0f, 1f)).roundToInt()
    val y = if (fromBottom) fullH - h - bounce else bounce
    return PixelPanelFrame(x, y, w, h)
}

internal fun DrawScope.drawPixelMenuPanel(u: Float, x: Int, y: Int, w: Int, h: Int, style: GlasmioPixelMenuStyle) {
    if (w < 3 || h < 3) return
    val x0 = x * u
    val y0 = y * u
    // Hard one-cell drop shadow, offset down-right like the rest of the pixel chrome.
    drawRect(style.shadow.copy(alpha = 0.35f), Offset(x0 + u, y0 + 2 * u), Size((w - 1) * u, (h - 1) * u))
    drawPixelBevel(u, x0, y0, w, h, style.panel, style.panelHi, style.panelShade, style.outline)
}

internal fun DrawScope.drawPixelBevel(
    u: Float, x0: Float, y0: Float, w: Int, h: Int,
    fill: Color, hi: Color, shade: Color, outline: Color,
) {
    if (w < 3 || h < 3) return
    fun cell(cx: Int, cy: Int, cw: Int, ch: Int, c: Color) {
        if (cw > 0 && ch > 0) drawRect(c, Offset(x0 + cx * u, y0 + cy * u), Size(cw * u, ch * u))
    }
    cell(1, 1, w - 2, h - 2, fill)
    cell(1, 1, w - 3, 1, hi)
    cell(1, 2, 1, h - 4, hi)
    cell(2, h - 2, w - 3, 1, shade)
    cell(w - 2, 2, 1, h - 4, shade)
    cell(1, 0, w - 2, 1, outline)
    cell(1, h - 1, w - 2, 1, outline)
    cell(0, 1, 1, h - 2, outline)
    cell(w - 1, 1, 1, h - 2, outline)
}

/** Whole device pixels per cell. */
@Composable
internal fun pixelMenuCellPx(style: GlasmioPixelMenuStyle): Int =
    with(LocalDensity.current) { style.cell.toPx().roundToInt().coerceAtLeast(1) }

private val ChevronGrid = arrayOf(
    "##...",
    ".##..",
    "..##.",
    ".##..",
    "##...",
)

private val CursorGrid = arrayOf(
    "#...",
    "##..",
    "###.",
    "##..",
    "#...",
)

/** Draws a character grid, rotated a quarter turn clockwise [quarterTurns] times. */
private fun DrawScope.drawGrid(grid: Array<String>, u: Float, color: Color, quarterTurns: Int = 0) {
    val rows = grid.size
    val cols = grid[0].length
    for (r in 0 until rows) for (c in 0 until cols) {
        if (grid[r][c] != '#') continue
        val (x, y) = when (quarterTurns % 4) {
            1 -> (rows - 1 - r) to c
            2 -> (cols - 1 - c) to (rows - 1 - r)
            3 -> r to (cols - 1 - c)
            else -> c to r
        }
        drawRect(color, Offset(x * u, y * u), Size(u, u))
    }
}

/** Submenu chevron: points right, snaps down in one frame once the child is half open. */
@Composable
internal fun PixelMenuChevron(open: Boolean, style: GlasmioPixelMenuStyle, color: Color = style.ink, modifier: Modifier = Modifier) {
    val u = pixelMenuCellPx(style)
    val side = with(LocalDensity.current) { (5 * u).toDp() }
    Canvas(modifier.size(side)) { drawGrid(ChevronGrid, u.toFloat(), color, if (open) 1 else 0) }
}

/** The blinking-cursor style triangle shown next to a pressed row. */
internal fun DrawScope.drawPixelCursor(u: Float, x: Float, centerY: Float, color: Color) {
    val top = (floor((centerY - 2.5f * u) / u)) * u
    translateGrid(x, top) { drawGrid(CursorGrid, u, color) }
}

private inline fun DrawScope.translateGrid(x: Float, y: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(x, y)
    try { block() } finally { drawContext.transform.translate(-x, -y) }
}

/** A dotted pixel rule. */
@Composable
internal fun PixelMenuSeparator(modifier: Modifier, height: Dp, horizontalInset: Dp, style: GlasmioPixelMenuStyle) {
    val u = pixelMenuCellPx(style)
    Box(modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val uf = u.toFloat()
            val inset = horizontalInset.toPx()
            val y = floor((size.height / 2f) / uf) * uf
            val cells = floor((size.width - 2 * inset) / uf).toInt()
            val x0 = floor(inset / uf) * uf
            var i = 0
            while (i < cells) {
                drawRect(style.inkDim.copy(alpha = 0.7f), Offset(x0 + i * uf, y), Size(uf, uf))
                i += 2
            }
        }
    }
}

/**
 * Non-null in pixel-themed content, including full-screen pages and sheets: lists, rows, switches, fields
 * and buttons share the same pixel controls.
 */
val LocalGlasmioPixelControls = staticCompositionLocalOf<GlasmioPixelMenuStyle?> { null }

// ───────────────────────── public pixel surfaces (used by the scaffold and the app) ─────────────────────────

/** Whole device pixels per cell of [style]. */
@Composable
fun glasmioPixelCellPx(style: GlasmioPixelMenuStyle): Int = pixelMenuCellPx(style)

/**
 * A raised pixel button face at ([x], [y]) spanning [w] × [h] cells: hard one-cell drop shadow and bevel. While
 * [pressed] the face drops onto its shadow and the bevel swaps. [fill] defaults to the panel colour; a coloured
 * fill (a prominent action) derives its own highlight and shade.
 */
fun DrawScope.drawGlasmioPixelButton(
    u: Float, x: Float, y: Float, w: Int, h: Int,
    style: GlasmioPixelMenuStyle,
    fill: Color? = null,
    pressed: Boolean = false,
) {
    if (w < 3 || h < 4) return
    val face = fill ?: style.panel
    val hi = if (fill != null) androidx.compose.ui.graphics.lerp(fill, Color.White, 0.3f) else style.panelHi
    val shade = if (fill != null) androidx.compose.ui.graphics.lerp(fill, Color.Black, 0.25f) else style.panelShade
    val fh = h - 1
    if (!pressed) drawRect(style.shadow.copy(alpha = 0.35f), Offset(x + u, y + 2 * u), Size((w - 1) * u, (fh - 1) * u))
    drawPixelBevel(u, x, y + if (pressed) u else 0f, w, fh, face, if (pressed) shade else hi, if (pressed) hi else shade, style.outline)
}
