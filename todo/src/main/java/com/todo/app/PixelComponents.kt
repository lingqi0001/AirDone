package com.todo.app

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

internal val LocalReminderPixel = staticCompositionLocalOf<ReminderPixelColors?> { null }

internal fun DrawScope.drawPixelNotchedRect(x0: Float, y0: Float, wCells: Int, hCells: Int, u: Int, color: Color) {
    if (wCells < 3 || hCells < 3) return
    val uf = u.toFloat()
    drawRect(color, Offset(x0 + uf, y0), Size((wCells - 2) * uf, hCells * uf))
    drawRect(color, Offset(x0, y0 + uf), Size(uf, (hCells - 2) * uf))
    drawRect(color, Offset(x0 + (wCells - 1) * uf, y0 + uf), Size(uf, (hCells - 2) * uf))
}

/** A label in the bitmap font sized to roughly match [fontSizeDp]; ends with "…" when [fit] and it is too long. */
@Composable
internal fun PixelLabel(text: String, color: Color, fontSizeDp: Float, modifier: Modifier = Modifier, fit: Boolean = false, maxLines: Int = 0) {
    val cell: Dp = when {
        fontSizeDp >= 24f -> 2.dp
        fontSizeDp >= 15f -> 1.5.dp
        else -> 1.25.dp
    }
    val cjk = text.any { it.code > 0x2E80 }
    val rows = max(if (cjk) 10 else 8, (fontSizeDp / cell.value).roundToInt())
    // maxLines > 0 wraps like normal text instead of running one bitmap line off the edge.
    if (maxLines > 0) PixelTextWrap(text, color, modifier, rows = rows, cell = cell, maxLines = maxLines)
    else if (fit) PixelTextFit(text, color, modifier, rows = rows, cell = cell)
    else PixelText(text, color, modifier, rows = rows, cell = cell)
}

/** Flat notched pixel chip behind a row ([fill]), with an optional one-cell [bar] down the left edge. */
@Composable
internal fun Modifier.pixelChip(fill: Color, bar: Color? = null): Modifier {
    val u = cellPx(2.dp)
    return this.then(Modifier.drawBehind {
        val uf = u.toFloat()
        val w = floor(size.width / uf).toInt()
        val h = floor(size.height / uf).toInt()
        // Dots and thin bars are too small to notch; keep them as plain blocks instead of drawing nothing.
        if (w < 3 || h < 3) { drawRect(fill); return@drawBehind }
        drawPixelNotchedRect(0f, 0f, w, h, u, fill)
        if (bar != null && h > 2) drawRect(bar, Offset(uf, uf), Size(uf, (h - 2) * uf))
    })
}

/**
 * Multi-line bitmap text: wraps to the width it is given exactly like normal text (no content is cut), with
 * "…" only past [maxLines]. Used for real reminder titles and notes, so nothing a user wrote is ever hidden.
 */
@Composable
internal fun PixelTextWrap(text: String, color: Color, modifier: Modifier = Modifier, rows: Int = 14, cell: Dp = 1.25.dp, maxLines: Int = Int.MAX_VALUE) {
    val u = cellPx(cell)
    BoxWithConstraints(modifier.semantics { this.text = androidx.compose.ui.text.AnnotatedString(text) }) {
        val maxCells = if (constraints.hasBoundedWidth) (constraints.maxWidth / u).coerceAtLeast(1) else 4096
        val bmp = androidx.compose.runtime.remember(text, rows, maxCells, maxLines, u) { rasterizeMixedPixel(text, rows, u, maxCells, maxLines) }
        val density = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.foundation.Canvas(
            Modifier.size(with(density) { bmp.width.toDp() }, with(density) { bmp.height.toDp() }),
        ) {
            drawImage(
                bmp.image,
                srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                srcSize = androidx.compose.ui.unit.IntSize(bmp.width, bmp.height),
                dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                dstSize = androidx.compose.ui.unit.IntSize(bmp.width, bmp.height),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(color),
                filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
            )
        }
    }
}

/** [Text], or [PixelTextWrap] at a matching size inside the pixel calendar. */
@Composable
internal fun CalendarText(
    text: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null,
    textDecoration: androidx.compose.ui.text.style.TextDecoration? = null,
) {
    if (LocalReminderPixel.current != null) {
        val cell = if (fontSize.value >= 15f) 1.25.dp else 1.dp
        PixelTextWrap(text, color, modifier, rows = (fontSize.value / cell.value).roundToInt().coerceAtLeast(10), cell = cell, maxLines = maxLines)
    } else {
        androidx.compose.material3.Text(
            text = text, color = color, fontSize = fontSize, modifier = modifier, maxLines = maxLines, fontWeight = fontWeight,
            textDecoration = textDecoration,
            overflow = if (maxLines == Int.MAX_VALUE) androidx.compose.ui.text.style.TextOverflow.Clip else androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** Rounded glass chip normally; a flat pixel chip inside the pixel calendar. */
@Composable
internal fun Modifier.calendarChip(fill: Color, shape: androidx.compose.ui.graphics.Shape): Modifier =
    if (LocalReminderPixel.current != null) pixelChip(fill)
    else this.then(Modifier.clip(shape).background(fill))

/** Rounded outline normally; a one-cell notched outline under the pixel skin. Hairlines are glass-only decoration. */
@Composable
internal fun Modifier.calendarBorder(width: Dp, color: Color, shape: androidx.compose.ui.graphics.Shape): Modifier {
    if (LocalReminderPixel.current == null) return border(width, color, shape)
    if (width < 1.dp || color.alpha <= 0.001f) return this
    val u = cellPx(2.dp)
    return drawWithContent {
        drawContent()
        val uf = u.toFloat()
        val w = floor(size.width / uf).toInt()
        val h = floor(size.height / uf).toInt()
        if (w < 3 || h < 3) return@drawWithContent
        drawRect(color, Offset(uf, 0f), Size((w - 2) * uf, uf))
        drawRect(color, Offset(uf, (h - 1) * uf), Size((w - 2) * uf, uf))
        drawRect(color, Offset(0f, uf), Size(uf, (h - 2) * uf))
        drawRect(color, Offset((w - 1) * uf, uf), Size(uf, (h - 2) * uf))
    }
}

/** Pixel stand-in for round selection marks: the same box reminders use for completion. */
@Composable
internal fun PixelSelectionMark(checked: Boolean, accent: Color, ring: Color, size: Dp = 22.dp, description: String? = null) {
    val u = cellPx(size / 11)
    androidx.compose.foundation.Canvas(Modifier.size(size).then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)) {
        drawPixelCheckBox(if (checked) accent else ring, accent, if (checked) 1f else 0f, u)
    }
}

/** A notched square ring ([n] cells), dotted when [dotted]; the pixel stand-in for the completion circle. */
internal fun DrawScope.drawPixelCheckRing(x0: Float, y0: Float, n: Int, u: Int, color: Color, dotted: Boolean = false) {
    val uf = u.toFloat()
    var i = 0
    fun cell(cx: Int, cy: Int) {
        if (!dotted || i++ % 2 == 0) drawRect(color, Offset(x0 + cx * uf, y0 + cy * uf), Size(uf, uf))
    }
    for (c in 1 until n - 1) cell(c, 0)
    for (r in 1 until n - 1) cell(n - 1, r)
    for (c in n - 2 downTo 1) cell(c, n - 1)
    for (r in n - 2 downTo 1) cell(0, r)
}

/** Pixel completion box: ring in [ring], inner square filled with [fill] scaled by [fillAmount] (0…1, stepped). */
internal fun DrawScope.drawPixelCheckBox(ring: Color, fill: Color, fillAmount: Float, u: Int, dotted: Boolean = false) {
    val n = 9
    val uf = u.toFloat()
    val x0 = ((size.width - n * uf) / 2f).roundToInt().toFloat()
    val y0 = ((size.height - n * uf) / 2f).roundToInt().toFloat()
    drawPixelCheckRing(x0, y0, n, u, ring, dotted)
    val inner = (fillAmount.coerceIn(0f, 1f) * 5f).roundToInt() // 0..5 cells, steps instead of a smooth grow
    if (inner > 0) {
        val off = (n - inner) / 2f
        drawRect(fill, Offset(x0 + (off * uf).roundToInt(), y0 + (off * uf).roundToInt()), Size(inner * uf, inner * uf))
    }
}

/**
 * Swipe-action surface: the rounded glass pill normally; inside the pixel calendar a bevelled pixel tile
 * ([raised]) or a flat notched block (the sliding row itself).
 */
@Composable
internal fun Modifier.swipeActionSurface(color: Color, shape: androidx.compose.ui.graphics.Shape, raised: Boolean = true): Modifier {
    val px = LocalReminderPixel.current ?: return this.then(Modifier.clip(shape).background(color))
    val u = cellPx(2.dp)
    return this.then(Modifier.drawBehind {
        if (color.alpha <= 0.001f) return@drawBehind
        val uf = u.toFloat()
        val w = floor(size.width / uf).toInt()
        val h = floor(size.height / uf).toInt()
        if (w < 3 || h < 3) return@drawBehind
        if (raised) drawPixelPanel(uf, 0f, 0f, w, h, color, lerp(color, Color.White, 0.3f), lerp(color, Color.Black, 0.25f), px.outline)
        else drawPixelNotchedRect(0f, 0f, w, h, u, color)
    })
}

/** Clips content to just inside a pixel card's bevel, so scrolling children pass under the border, not over it. */
internal fun pixelCardInnerShape(u: Int): androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val inset = 2f * u
    addRect(androidx.compose.ui.geometry.Rect(inset, inset, size.width - inset, size.height - inset - u))
}
