package com.todo.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.floor

// ───────────────────────── pixel Reminders pages ─────────────────────────
//
// The Reminders tab (home, lists, groups, tags, smart lists) follows the pixel skin through LocalReminderPixel.
// Only large type (page and section titles, card counts) becomes bitmap text; small text and small icons stay as
// they are so rows remain easy to read. Sheets and menus are styled elsewhere and are not touched here.

/**
 * Grouped card background: the bevelled pixel panel when the pixel skin is on, the usual rounded glass card
 * otherwise. Pixel content is inset inside the bevel so row highlights never paint over the outline.
 */
@Composable
internal fun Modifier.reminderGroupedCard(glass: Modifier): Modifier {
    val px = LocalReminderPixel.current ?: return this.then(glass)
    val u = cellPx(2.dp)
    return this
        .drawBehind { drawPixelCard(u, px) }
        .padding(pixelCardInset())
        .clip(androidx.compose.ui.graphics.RectangleShape)
}

/**
 * Draws one row's slice of a continuous bevelled pixel panel, matching ITD `PixelGroupedRow.swift`:
 * top border and highlight only when [first], bottom border and shade only when [last], side
 * borders and bevels on every row, and (when [drawRule] is true and not [first]) a one-cell dotted
 * horizontal rule in `panelShade` along the top seam inset by `8u` on each side.
 */
internal fun DrawScope.drawPixelRowSegment(
    u: Int,
    px: ReminderPixelColors,
    first: Boolean,
    last: Boolean,
    drawRule: Boolean = true,
) {
    val uf = u.toFloat()
    val w = size.width
    val h = size.height
    if (w < uf * 4f || h < uf * 3f) return
    fun fill(x: Float, y: Float, width: Float, height: Float, color: Color) {
        if (width > 0f && height > 0f) drawRect(color, Offset(x, y), Size(width, height))
    }
    val top = if (first) uf else 0f
    val bottom = if (last) h - uf else h
    fill(uf, top, w - uf * 2f, bottom - top, px.panel)
    fill(uf, top, uf, bottom - top - if (last) uf else 0f, px.panelHi)
    fill(w - uf * 2f, if (first) uf * 2f else 0f, uf, bottom - if (first) uf * 2f else 0f, px.panelShade)
    fill(0f, top, uf, bottom - top, px.outline)
    fill(w - uf, top, uf, bottom - top, px.outline)
    if (first) {
        fill(uf, uf, w - uf * 3f, uf, px.panelHi)
        fill(uf, 0f, w - uf * 2f, uf, px.outline)
    } else if (drawRule) {
        drawPixelRowSegmentRule(uf, w, px.panelShade)
    }
    if (last) {
        fill(uf * 2f, h - uf * 2f, w - uf * 3f, uf, px.panelShade)
        fill(uf, h - uf, w - uf * 2f, uf, px.outline)
    }
}

private fun DrawScope.drawPixelRowSegmentRule(uf: Float, width: Float, color: Color) {
    var x = uf * 8f
    val end = width - uf * 8f
    while (x < end) {
        drawRect(color, Offset(x, 0f), Size(uf, uf))
        x += uf * 2f
    }
}

/**
 * Background view counterpart of ITD `PixelGroupedRowBackground` / `PixelRowSegment`: renders a
 * single row's continuous panel segment when the pixel skin is active.
 */
@Composable
internal fun PixelRowSegment(
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    cell: Dp = 2.dp,
) {
    val px = LocalReminderPixel.current ?: return
    val u = cellPx(cell)
    Canvas(modifier) { drawPixelRowSegment(u, px, first = first, last = last) }
}

/**
 * Continuous grouped pixel row modifier matching ITD `PixelGroupedRow.swift`, falling back to
 * [glass] outside the pixel skin. Keeps content inset inside the bevel (`2u` horizontally, and
 * `2u` on top/bottom only for the [first]/[last] rows) and draws the dotted seam rule over row
 * content fills so highlights never paint over the outline or hide the separator.
 */
@Composable
internal fun Modifier.pixelGroupedRow(
    first: Boolean,
    last: Boolean,
    glass: Modifier = Modifier,
    cell: Dp = 2.dp,
): Modifier {
    val px = LocalReminderPixel.current ?: return this.then(glass)
    val u = cellPx(cell)
    val inset = with(LocalDensity.current) { (u * 2).toDp() }
    return this
        .drawBehind { drawPixelRowSegment(u, px, first = first, last = last, drawRule = false) }
        .drawWithContent {
            drawContent()
            if (!first && size.width >= u * 4f && size.height >= u * 3f) {
                drawPixelRowSegmentRule(u.toFloat(), size.width, px.panelShade)
            }
        }
        .padding(
            start = inset,
            end = inset,
            top = if (first) inset else 0.dp,
            bottom = if (last) inset else 0.dp,
        )
        .clip(androidx.compose.ui.graphics.RectangleShape)
}

/** A one-cell dotted rule along the top edge of a row, starting [start] in; the pixel stand-in for the hairline. */
@Composable
internal fun Modifier.pixelTopRule(visible: Boolean, color: Color, start: Dp): Modifier {
    if (!visible) return this
    val u = cellPx(2.dp)
    return this.drawWithContent {
        drawContent()
        val uf = u.toFloat()
        val x0 = (start.toPx() / uf).toInt()
        val n = floor(size.width / uf).toInt()
        for (i in x0 until n step 2) drawRect(color, Offset(i * uf, 0f), Size(uf, uf))
    }
}

/** True when the Reminders pages should draw their pixel variants. */
@Composable
internal fun reminderPixelOn(): Boolean = LocalReminderPixel.current != null

/**
 * A large page or section title: bitmap text in the pixel skin, [fallback] otherwise.
 */
@Composable
internal fun ReminderPixelTitle(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    if (LocalReminderPixel.current == null) { fallback(); return }
    val cell: Dp = if (fontSize.value >= 24f) 2.dp else 1.5.dp
    val rows = (fontSize.value / cell.value).toInt().coerceAtLeast(9)
    PixelText(text, color, modifier, rows = rows, cell = cell)
}

/**
 * Drop-in for a bold section header [androidx.compose.material3.Text] (20sp and up): bitmap text in the pixel
 * skin, the same Text otherwise. The modifier (padding, clicks, fillMaxWidth) is kept in both cases.
 */
@Composable
internal fun ReminderHeaderText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    if (LocalReminderPixel.current != null) {
        val cell = 1.5.dp
        val rows = (fontSize.value / cell.value).toInt().coerceAtLeast(10)
        PixelTextFit(text, color, modifier, rows = rows, cell = cell)
    } else {
        androidx.compose.material3.Text(
            text = text, color = color, fontSize = fontSize, fontWeight = fontWeight, modifier = modifier,
            maxLines = maxLines,
            overflow = if (maxLines == Int.MAX_VALUE) androidx.compose.ui.text.style.TextOverflow.Clip else androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}


/**
 * Clip for grouped cards: the rounded [shape] for the glass skins, a plain rectangle under the pixel skin (pages or
 * sheets), so pixel panels keep their notched corners instead of being rounded off.
 */
@Composable
internal fun Modifier.cardClip(shape: androidx.compose.ui.graphics.Shape): Modifier =
    if (LocalReminderPixel.current != null || io.github.neoruaa.glasmio.ui.LocalGlasmioPixelControls.current != null) {
        this.clip(androidx.compose.ui.graphics.RectangleShape)
    } else this.clip(shape)
