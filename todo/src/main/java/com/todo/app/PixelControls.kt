package com.todo.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt


/** Colours for the pixel chrome; null in the composition when the current skin is not a pixel one. */
internal class ReminderPixelColors(
    val accent: Color,
    val accentHi: Color,
    val accentShade: Color,
    val onAccent: Color,
    val panel: Color,
    val panelHi: Color,
    val panelShade: Color,
    val track: Color,
    val outline: Color,
    val shadow: Color,
    val ink: Color,
    val inkDim: Color,
)

internal val LocalPixelControlsPalette = staticCompositionLocalOf<ReminderPixelColors?> { null }

private fun lumP(c: Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

@Composable
internal fun rememberReminderPixelColors(): ReminderPixelColors {
    val dark = LocalGlassColors.current.isDark
    return remember(dark) {
        val acc = Color(0xFF007AFF)
        val panel = if (dark) Color(0xFF2C2C30) else Color(0xFFF8F5EE)
        ReminderPixelColors(
            accent = acc,
            accentHi = lerp(acc, Color.White, 0.30f),
            accentShade = lerp(acc, Color.Black, 0.25f),
            onAccent = if (lumP(acc) > 0.62f) Color(0xFF1C1B19) else Color.White,
            panel = panel,
            panelHi = if (dark) Color(0xFF3E3E44) else Color.White,
            panelShade = if (dark) Color(0xFF222225) else Color(0xFFDCD6CB),
            track = if (dark) Color(0xFF1E1E21) else Color(0xFFE9E4DA),
            outline = if (dark) Color(0xFF8C8A92) else Color(0xFF2B2824),
            shadow = if (dark) Color(0xFF000000) else Color(0xFF2B2824),
            ink = if (dark) Color(0xFFF2EFE8) else Color(0xFF2B2824),
            inkDim = if (dark) Color(0xFF8E8C93) else Color(0xFF8A847A),
        )
    }
}

/** One cell of the chrome grid, in whole device pixels so every edge lands on a pixel boundary. */
@Composable
internal fun cellPx(cell: Dp): Int = with(LocalDensity.current) { cell.toPx().roundToInt().coerceAtLeast(1) }

// ───────────────────────── Pixel font ─────────────────────────
//
// Any text (Latin or CJK) is rasterised once without anti-aliasing at a tiny size, then drawn back scaled up with
// nearest-neighbour filtering: a real bitmap font for every language without shipping one.

private class PixelTextBitmap(val image: ImageBitmap, val width: Int, val height: Int)

internal fun isCjkChar(c: Char) = c.code in 0x2E80..0x9FFF || c.code in 0xF900..0xFAFF || c.code in 0xFF00..0xFFEF

/** Finished text image, already in device pixels (Latin / digits stepped onto the pixel grid, CJK smooth). */
internal class MixedPixelBitmap(val image: ImageBitmap, val width: Int, val height: Int)

/** Width in grid cells: Latin / digits in the bold pixel face, CJK in the regular face. */
private fun mixedPixelWidth(text: String, rows: Int): Float {
    val bold = android.graphics.Paint().apply { textSize = rows.toFloat(); typeface = android.graphics.Typeface.DEFAULT_BOLD }
    val regular = android.graphics.Paint().apply { textSize = rows.toFloat(); typeface = android.graphics.Typeface.DEFAULT }
    var width = 0f
    var i = 0
    while (i < text.length) {
        val cjk = isCjkChar(text[i])
        var j = i
        while (j < text.length && isCjkChar(text[j]) == cjk) j++
        width += (if (cjk) regular else bold).measureText(text, i, j)
        i = j
    }
    return width
}

/**
 * Lays [text] out in a [rows]-tall grid wrapped at [maxCells]. English letters and digits are rasterised without
 * anti-aliasing and scaled up by [u] with nearest-neighbour filtering (the bitmap font); Chinese and other CJK
 * characters are drawn smoothly at full resolution in the normal system font.
 */
internal fun rasterizeMixedPixel(text: String, rows: Int, u: Int, maxCells: Int, maxLines: Int): MixedPixelBitmap {
    val content = text.ifEmpty { " " }
    val limit = maxCells.coerceIn(1, 4096)
    fun layoutFor(smooth: Boolean): android.text.StaticLayout {
        val paint = android.text.TextPaint().apply {
            isAntiAlias = smooth
            isSubpixelText = false
            isLinearText = false
            textSize = rows.toFloat()
            color = android.graphics.Color.WHITE
            typeface = android.graphics.Typeface.DEFAULT
        }
        val spannable = android.text.SpannableString(content)
        var i = 0
        while (i < content.length) {
            val cjk = isCjkChar(content[i])
            var j = i
            while (j < content.length && isCjkChar(content[j]) == cjk) j++
            if (!cjk) spannable.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), i, j, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            // Each layer hides the runs that belong to the other one.
            if (cjk != smooth) spannable.setSpan(android.text.style.ForegroundColorSpan(android.graphics.Color.TRANSPARENT), i, j, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            i = j
        }
        return android.text.StaticLayout.Builder.obtain(spannable, 0, spannable.length, paint, limit)
            .setMaxLines(maxLines)
            .setEllipsize(if (maxLines == Int.MAX_VALUE) null else android.text.TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()
    }
    val pixelLayout = layoutFor(smooth = false)
    val smoothLayout = layoutFor(smooth = true)
    var w = 1
    for (i in 0 until pixelLayout.lineCount) w = max(w, ceil(pixelLayout.getLineWidth(i).toDouble()).toInt())
    w = w.coerceAtMost(limit)
    val h = pixelLayout.height.coerceAtLeast(1)

    val low = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    pixelLayout.draw(android.graphics.Canvas(low))
    val px = IntArray(w * h)
    low.getPixels(px, 0, w, 0, 0, w, h)
    for (i in px.indices) px[i] = if ((px[i] ushr 24) >= 110) -1 else 0
    low.setPixels(px, 0, w, 0, 0, w, h)

    val out = android.graphics.Bitmap.createBitmap(w * u, h * u, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    canvas.drawBitmap(
        low, android.graphics.Rect(0, 0, w, h), android.graphics.Rect(0, 0, w * u, h * u),
        android.graphics.Paint().apply { isFilterBitmap = false },
    )
    canvas.save()
    canvas.scale(u.toFloat(), u.toFloat())
    smoothLayout.draw(canvas)
    canvas.restore()
    return MixedPixelBitmap(out.asImageBitmap(), w * u, h * u)
}

/** [text] in a bitmap font [rows] pixels tall, each pixel drawn as a [cell]-sized square. */
@Composable
internal fun PixelText(text: String, color: Color, modifier: Modifier = Modifier, rows: Int = 12, cell: Dp = 2.dp) {
    val u = cellPx(cell)
    val bitmap = remember(text, rows, u) { rasterizeMixedPixel(text, rows, u, 4096, 1) }
    val density = LocalDensity.current
    Canvas(modifier.semantics { this.text = androidx.compose.ui.text.AnnotatedString(text) }.size(with(density) { bitmap.width.toDp() }, with(density) { bitmap.height.toDp() })) {
        drawImage(
            bitmap.image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(bitmap.width, bitmap.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(bitmap.width, bitmap.height),
            colorFilter = ColorFilter.tint(color),
            filterQuality = FilterQuality.None,
        )
    }
}

/**
 * Like [PixelText] but fills the width it is given and ends with "…" when the text does not fit, so long titles
 * in pixel lists truncate the way normal text does instead of running off the row.
 */
@Composable
internal fun PixelTextFit(text: String, color: Color, modifier: Modifier = Modifier, rows: Int = 12, cell: Dp = 2.dp) {
    val u = cellPx(cell)
    BoxWithConstraints(modifier) {
        val maxCells = with(LocalDensity.current) { (maxWidth.toPx() / u).toInt() }
        val shown = remember(text, rows, maxCells) {
            if (maxWidth == Dp.Infinity || mixedPixelWidth(text, rows) <= maxCells) text
            else {
                var lo = 0
                var hi = text.length
                while (lo < hi) {
                    val mid = (lo + hi + 1) / 2
                    if (mixedPixelWidth(text.substring(0, mid).trimEnd() + "…", rows) <= maxCells) lo = mid else hi = mid - 1
                }
                text.substring(0, lo).trimEnd() + "…"
            }
        }
        PixelText(shown, color, rows = rows, cell = cell)
    }
}

/** Navigation and notices use smooth text in Chinese, preserving the bitmap font in English. */
@Composable
internal fun PixelChromeText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    rows: Int = 12,
    cell: Dp = 2.dp,
    fit: Boolean = false,
    fontSize: TextUnit = (rows * cell.value).sp,
    maxLines: Int = 1,
) {
    if (LocalConfiguration.current.locales[0].language == "zh") {
        Text(
            text, modifier = modifier, color = color, fontSize = fontSize,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis, softWrap = maxLines > 1,
        )
    } else if (fit) {
        PixelTextFit(text, color, modifier, rows, cell)
    } else {
        PixelText(text, color, modifier, rows, cell)
    }
}

/** An SF Symbol rasterised onto the pixel grid ([rows] pixels tall), falling back to the smooth icon when unavailable. */
@Composable
internal fun PixelSymbol(systemName: String, color: Color, rows: Int = 9, cell: Dp = 2.dp, modifier: Modifier = Modifier) {
    // The 2×2 grid glyph collapses into a solid square at 9 rows; draw it cell by cell instead.
    if (systemName == "square.grid.2x2") {
        PixelGridGlyph(color, rows, cell, modifier)
        return
    }
    val typeface = io.github.neoruaa.glasmio.icons.LocalGlasmioSymbolTypeface.current
    val codePoint = io.github.neoruaa.glasmio.icons.SfSymbolCatalog.codePointOrNull(systemName)
    if (typeface == null || codePoint == null) {
        SfIcon(systemName, null, modifier, tint = color, size = with(LocalDensity.current) { (rows * cellPx(cell)).toDp() })
        return
    }
    val bitmap = remember(codePoint, rows, typeface) { rasterizeGlyph(String(Character.toChars(codePoint)), rows, typeface) }
    val u = cellPx(cell)
    val density = LocalDensity.current
    val mirror = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl &&
        (systemName == "chevron.backward" || systemName == "chevron.forward" || systemName == "arrow.backward" || systemName == "arrow.forward")
    Canvas(
        modifier
            .size(with(density) { (bitmap.width * u).toDp() }, with(density) { (bitmap.height * u).toDp() })
            .then(if (mirror) Modifier.graphicsLayer { scaleX = -1f } else Modifier),
    ) {
        drawImage(
            bitmap.image, srcOffset = IntOffset.Zero, srcSize = IntSize(bitmap.width, bitmap.height),
            dstOffset = IntOffset.Zero, dstSize = IntSize(bitmap.width * u, bitmap.height * u),
            colorFilter = ColorFilter.tint(color), filterQuality = FilterQuality.None,
        )
    }
}

/** Grid icon: four outlined squares with a one-cell gap, the top-left one filled. */
@Composable
private fun PixelGridGlyph(color: Color, rows: Int, cell: Dp, modifier: Modifier) {
    val u = cellPx(cell)
    val density = LocalDensity.current
    val side = (rows - 1) / 2
    Canvas(modifier.size(with(density) { (rows * u).toDp() })) {
        val uf = u.toFloat()
        for (q in 0 until 4) {
            val ox = if (q % 2 == 0) 0 else side + 1
            val oy = if (q / 2 == 0) 0 else side + 1
            for (y in 0 until side) for (x in 0 until side) {
                val edge = x == 0 || y == 0 || x == side - 1 || y == side - 1
                if (q == 0 || edge) {
                    drawRect(color, androidx.compose.ui.geometry.Offset((ox + x) * uf, (oy + y) * uf), androidx.compose.ui.geometry.Size(uf, uf))
                }
            }
        }
    }
}

/** Draws the glyph into a square [rows] × [rows] grid, scaled so its ink box fills it. */
private fun rasterizeGlyph(glyph: String, rows: Int, typeface: android.graphics.Typeface): PixelTextBitmap {
    // Measure the ink at a large size, then draw it scaled into the small grid.
    val big = android.graphics.Paint().apply { isAntiAlias = true; textSize = 200f; this.typeface = typeface }
    val bounds = android.graphics.Rect()
    big.getTextBounds(glyph, 0, glyph.length, bounds)
    val ink = max(bounds.width(), bounds.height()).coerceAtLeast(1)
    val scale = rows / ink.toFloat()
    val bmp = android.graphics.Bitmap.createBitmap(rows, rows, android.graphics.Bitmap.Config.ARGB_8888)
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        textSize = 200f * scale
        this.typeface = typeface
        color = android.graphics.Color.WHITE
    }
    val dx = (rows - bounds.width() * scale) / 2f - bounds.left * scale
    val dy = (rows - bounds.height() * scale) / 2f - bounds.top * scale
    android.graphics.Canvas(bmp).drawText(glyph, dx, dy, paint)
    val px = IntArray(rows * rows)
    bmp.getPixels(px, 0, rows, 0, 0, rows, rows)
    for (i in px.indices) px[i] = if ((px[i] ushr 24) >= 120) -1 else 0
    bmp.setPixels(px, 0, rows, 0, 0, rows, rows)
    return PixelTextBitmap(bmp.asImageBitmap(), rows, rows)
}

// ───────────────────────── 5 × 7 digits (fixed width, so a running stopwatch never jitters) ─────────────────────────

internal val PixelDigitGlyphs: Map<Char, Array<String>> = mapOf(
    '0' to arrayOf(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
    '1' to arrayOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
    '2' to arrayOf(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
    '3' to arrayOf("#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###."),
    '4' to arrayOf("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
    '5' to arrayOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
    '6' to arrayOf("..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."),
    '7' to arrayOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
    '8' to arrayOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
    '9' to arrayOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),
    ':' to arrayOf(".", ".", "#", ".", "#", ".", "."),
    '.' to arrayOf(".", ".", ".", ".", ".", ".", "#"),
)

/** Width of [text] in cells (glyphs plus one-cell gaps). */
internal fun pixelDigitsUnits(text: String): Int = text.sumOf { (PixelDigitGlyphs[it]?.get(0)?.length ?: 3) + 1 } - 1

@Composable
internal fun PixelDigits(text: String, color: Color, cell: Dp, modifier: Modifier = Modifier) {
    val u = cellPx(cell)
    val density = LocalDensity.current
    val w = with(density) { (pixelDigitsUnits(text) * u).toDp() }
    val h = with(density) { (7 * u).toDp() }
    Canvas(modifier.size(w, h)) {
        var x = 0
        for (ch in text) {
            val g = PixelDigitGlyphs[ch]
            if (g == null) { x += 4 * u; continue }
            g.forEachIndexed { r, row ->
                row.forEachIndexed { c, b ->
                    if (b == '#') drawRect(color, Offset(((x + c) * u).toFloat(), (r * u).toFloat()), Size(u.toFloat(), u.toFloat()))
                }
            }
            x += g[0].length + 1
        }
    }
}

// ───────────────────────── Icons ─────────────────────────

private val IconList = arrayOf("##.######", "##.######", ".........", "##.######", "##.######", ".........", "##.######", "##.######")
private val IconTrash = arrayOf(
    "..###..",
    "#######",
    ".......",
    ".#####.",
    ".#.#.#.",
    ".#.#.#.",
    ".#.#.#.",
    ".#####.",
)
private val IconInfo = arrayOf("##", "..", "##", "##", "##", "##", "##")
private val IconPencil = arrayOf(
    ".....##",
    "....###",
    "...###.",
    "..###..",
    ".###...",
    "###....",
    "##.....",
)
private val IconPin = arrayOf(".###.", ".###.", ".###.", "#####", "..#..", "..#..", "..#..")
private val IconEye = arrayOf("...###...", ".##...##.", "#...#...#", "#..###..#", "#...#...#", ".##...##.", "...###...")
private val IconEyeSlash = arrayOf("#..###...", ".##...##.", "#.#.#...#", "#..###..#", "#...#.#.#", ".##...##.", "...###..#")
internal fun pixelIconFor(name: String): Array<String>? = when (name) {
    "list.bullet" -> IconList
    "trash.fill", "trash" -> IconTrash
    "info" -> IconInfo
    "pencil" -> IconPencil
    "pin.fill" -> IconPin
    "eye" -> IconEye
    "eye.slash" -> IconEyeSlash
    else -> null
}

private fun paintDab(c: Char): Color? = when (c) {
    'r' -> Color(0xFFFF5A4E)
    'y' -> Color(0xFFFFC93C)
    'g' -> Color(0xFF3FCF6A)
    'b' -> Color(0xFF3A8DFF)
    else -> null
}

/** Draws a character grid icon; '#' uses [ink], letters use their paint colour. */
@Composable
internal fun PixelIcon(grid: Array<String>, ink: Color, cell: Dp, modifier: Modifier = Modifier) {
    val u = cellPx(cell)
    val density = LocalDensity.current
    val cols = grid.maxOf { it.length }
    val w = with(density) { (cols * u).toDp() }
    val h = with(density) { (grid.size * u).toDp() }
    Canvas(modifier.size(w, h)) {
        grid.forEachIndexed { r, row ->
            row.forEachIndexed { c, b ->
                val color = if (b == '#') ink else paintDab(b)
                if (color != null) drawRect(color, Offset((c * u).toFloat(), (r * u).toFloat()), Size(u.toFloat(), u.toFloat()))
            }
        }
    }
}


// ───────────────────────── Panels and buttons ─────────────────────────

/**
 * A bevelled 8-bit panel [w] × [h] cells at ([x0], [y0]) px: a one-cell outline with notched corners,
 * a highlight along the top-left inside edge and a shade along the bottom-right one.
 */
internal fun DrawScope.drawPixelPanel(
    u: Float, x0: Float, y0: Float, w: Int, h: Int,
    fill: Color, hi: Color, shade: Color, outline: Color,
) {
    if (w < 3 || h < 3) return
    fun cell(x: Int, y: Int, cw: Int, ch: Int, c: Color) {
        if (cw > 0 && ch > 0) drawRect(c, Offset(x0 + x * u, y0 + y * u), Size(cw * u, ch * u))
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

/** Outline-shaped one-cell drop shadow under a panel. */
private fun DrawScope.drawPixelShadow(u: Float, x0: Float, y0: Float, w: Int, h: Int, color: Color) {
    drawRect(color, Offset(x0 + u, y0 + u), Size((w - 2) * u, (h - 1) * u))
    drawRect(color, Offset(x0, y0 + 2 * u), Size(w * u, (h - 3) * u))
}

/**
 * A pixel push button: the panel sits one cell above its shadow and drops onto it while pressed.
 * The content is centred and moves with the panel.
 */
@Composable
internal fun PixelButton(
    onClick: () -> Unit,
    modifier: Modifier,
    fill: Color,
    hi: Color,
    shade: Color,
    enabled: Boolean = true,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    val px = LocalPixelControlsPalette.current ?: return
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val u = cellPx(2.dp)
    val density = LocalDensity.current
    val down = pressed && enabled
    Box(
        modifier
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .drawBehind {
                val uf = u.toFloat()
                val w = floor(size.width / uf).toInt()
                val h = floor(size.height / uf).toInt() - 1
                val x0 = floor((size.width - w * uf) / 2f)
                val y0 = if (down) uf else 0f
                if (!down) drawPixelShadow(uf, x0, uf, w, h, px.shadow.copy(alpha = if (enabled) 1f else 0.35f))
                val a = if (enabled) 1f else 0.45f
                drawPixelPanel(uf, x0, y0, w, h, fill.copy(alpha = a), hi.copy(alpha = a), shade.copy(alpha = a), px.outline.copy(alpha = if (enabled) 1f else 0.5f))
            },
        contentAlignment = Alignment.Center,
    ) {
        val lift = with(density) { u.toDp() }
        Box(Modifier.offset(y = if (down) lift / 2 else -lift / 2)) { content() }
    }
}

/** Raised pixel card behind a section (one cell of hard drop shadow, then the bevelled panel). */
internal fun DrawScope.drawPixelCard(u: Int, px: ReminderPixelColors) {
    val uf = u.toFloat()
    val w = floor(size.width / uf).toInt()
    val h = floor(size.height / uf).toInt()
    drawRect(px.shadow.copy(alpha = 0.25f), Offset(uf, 2 * uf), Size((w - 1) * uf, (h - 1) * uf))
    drawPixelPanel(uf, 0f, 0f, w, h, px.panel, px.panelHi, px.panelShade, px.outline)
}

/** A one-cell dotted rule: every other cell inked. */
@Composable
internal fun PixelDottedRule(color: Color, modifier: Modifier = Modifier) {
    val u = cellPx(2.dp)
    val cellDp = with(LocalDensity.current) { u.toDp() }
    Canvas(modifier.fillMaxWidth().height(cellDp)) {
        val uf = u.toFloat()
        val n = floor(size.width / uf).toInt()
        for (i in 0 until n step 2) drawRect(color, Offset(i * uf, 0f), Size(uf, uf))
    }
}

/** Inner padding that keeps rows inside the card's bevel. */
@Composable
internal fun pixelCardInset(): Dp = with(LocalDensity.current) { (cellPx(2.dp) * 2).toDp() }
