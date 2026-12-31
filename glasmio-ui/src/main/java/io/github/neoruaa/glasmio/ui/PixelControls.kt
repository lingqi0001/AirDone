package io.github.neoruaa.glasmio.ui

import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.swipeBackExcluded

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

// ───────────────────────── pixel controls inside sheets ─────────────────────────
//
// Driven by [LocalGlasmioPixelControls], shared by pages, sheet content and top bars. Every control keeps its
// size and behaviour; only the drawing moves onto the cell grid, and motion advances in whole frames.

/** Recolours glass text, fields and rows inside a sheet to the pixel ink, leaving the accent alone. */
@Composable
internal fun PixelSheetScope(content: @Composable () -> Unit) {
    val pixel = LocalGlasmioPixelMenu.current
    if (pixel == null) {
        content()
        return
    }
    val base = LocalGlassColors.current
    val colors = remember(base, pixel) {
        base.copy(
            content = pixel.ink,
            secondaryContent = pixel.inkDim,
            tertiaryContent = pixel.inkDim.copy(alpha = 0.8f),
            separator = pixel.inkDim.copy(alpha = 0.7f),
        )
    }
    CompositionLocalProvider(
        LocalGlasmioPixelControls provides pixel,
        LocalGlassColors provides colors,
        content = content,
    )
}

/** Raised panel behind a grouped list card, with the hard one-cell drop shadow. */
internal fun Modifier.pixelGroupedBackground(style: GlasmioPixelMenuStyle, cellPx: Int): Modifier = drawBehind {
    val u = cellPx.toFloat()
    val w = (size.width / u).toInt()
    val h = (size.height / u).toInt()
    drawPixelMenuPanel(u, 0, 0, w, h, style)
}

/** Dotted rule along the top edge of a row. */
internal fun DrawScope.drawPixelRule(u: Float, inset: Float, y: Float, color: Color) {
    val x0 = (floor(inset / u) + 1) * u
    val cells = ((size.width - inset - x0) / u).toInt() - 1
    val top = floor(y / u) * u
    var i = 0
    while (i < cells) {
        drawRect(color, Offset(x0 + i * u, top), Size(u, u))
        i += 2
    }
}

/** A pixel switch: sunken track, raised knob that hops across in three frames. */
@Composable
internal fun PixelSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    onColor: Color,
    style: GlasmioPixelMenuStyle,
) {
    val u = pixelMenuCellPx(style)
    val raw by animateFloatAsState(if (checked) 1f else 0f, tween(120, easing = LinearEasing), label = "pixelSwitch")
    val pos = pixelSteps(raw, 3)
    Box(
        modifier
            .size(63.dp, 28.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .semantics { toggleableState = if (checked) ToggleableState.On else ToggleableState.Off }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Switch,
            ) { onCheckedChange(!checked) }
            .drawBehind {
                val uf = u.toFloat()
                val w = (size.width / uf).toInt()
                val h = (size.height / uf).toInt()
                val on = pos >= 0.5f
                val fill = if (on) onColor else style.panelShade
                // Sunken track: shading swapped so it reads as pressed into the panel.
                drawPixelBevel(uf, 0f, 0f, w, h, fill, androidx.compose.ui.graphics.lerp(fill, Color.Black, 0.2f), androidx.compose.ui.graphics.lerp(fill, Color.White, 0.25f), style.outline)
                val knobW = (w * 0.55f).toInt()
                val travel = w - 4 - knobW
                val x = 2 + (travel * pos).toInt()
                drawRect(style.shadow.copy(alpha = 0.3f), Offset((x + 1) * uf, 3 * uf), Size(knobW * uf, (h - 4) * uf))
                drawPixelBevel(uf, x * uf, 2 * uf, knobW, h - 4, style.panel, style.panelHi, style.panelShade, style.outline)
            },
    )
}

/** Raised pixel button that sinks one cell while pressed. Prominent buttons fill with the accent. */
@Composable
internal fun PixelButtonSurface(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    prominent: Boolean,
    destructive: Boolean,
    style: GlasmioPixelMenuStyle,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val u = pixelMenuCellPx(style)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val base = LocalGlassColors.current
    val fill = when {
        !enabled -> style.panelShade
        prominent && destructive -> base.destructive
        prominent -> style.accent
        else -> style.panel
    }
    val ink = when {
        !enabled -> style.inkDim
        prominent -> style.onAccent
        destructive -> base.destructive
        else -> style.ink
    }
    val hi = if (prominent) androidx.compose.ui.graphics.lerp(fill, Color.White, 0.3f) else style.panelHi
    val shade = if (prominent) androidx.compose.ui.graphics.lerp(fill, Color.Black, 0.25f) else style.panelShade
    val colors = remember(base, ink) { base.copy(content = ink, accent = if (prominent) ink else base.accent) }
    Box(
        modifier
            .then(
                if (onLongClick != null) Modifier.androidxCombinedClickable(source, enabled, onClick, onLongClick)
                else Modifier.clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
            )
            .drawBehind {
                val uf = u.toFloat()
                val w = (size.width / uf).toInt()
                val h = (size.height / uf).toInt() - 1
                val dy = if (pressed) uf else 0f
                if (!pressed) drawRect(style.shadow.copy(alpha = 0.35f), Offset(uf, 2 * uf), Size((w - 1) * uf, (h - 1) * uf))
                // Pressed: highlight and shade swap, and the face drops onto its shadow.
                drawPixelBevel(uf, 0f, dy, w, h, fill, if (pressed) shade else hi, if (pressed) hi else shade, style.outline)
            }
            .offset { IntOffset(0, if (pressed) u else 0) },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalGlassColors provides colors) { content() }
    }
}

private fun Modifier.androidxCombinedClickable(
    source: MutableInteractionSource,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
): Modifier = combinedClickable(
    interactionSource = source, indication = null, enabled = enabled, role = Role.Button,
    onLongClick = onLongClick, onClick = onClick,
)

/** Pixel segmented switch: sunken track and an accent block that hops cell by cell. */
@Composable
internal fun <T> PixelSegmentedControl(
    items: List<Pair<T, String>>,
    selected: T?,
    onSelected: (T) -> Unit,
    modifier: Modifier,
    height: Dp,
    enabled: Boolean,
    style: GlasmioPixelMenuStyle,
    itemContent: (@Composable BoxScope.(value: T, selected: Boolean) -> Unit)?,
) {
    val u = pixelMenuCellPx(style)
    val index = items.indexOfFirst { it.first == selected }
    val pos by animateFloatAsState(
        max(index, 0).toFloat(),
        androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 520f),
        label = "pixelSegment",
    )
    val base = LocalGlassColors.current
    Row(
        modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .drawBehind {
                val uf = u.toFloat()
                val w = (size.width / uf).toInt()
                val h = (size.height / uf).toInt()
                drawPixelBevel(uf, 0f, 0f, w, h, style.panelShade, androidx.compose.ui.graphics.lerp(style.panelShade, Color.Black, 0.15f), style.panelHi, style.outline)
                if (index >= 0) {
                    val inner = w - 4
                    val segW = inner / items.size.toFloat()
                    val left = 2 + floor(pos * segW).toInt()
                    val right = 2 + floor((pos + 1f) * segW).toInt()
                    drawPixelBevel(uf, left * uf, 2 * uf, max(3, right - left), h - 4, style.accent, style.accentHi, style.accentShade, style.outline)
                }
            }
            .padding(horizontal = 4.dp),
    ) {
        items.forEachIndexed { i, (value, label) ->
            val isSelected = i == index
            val ink = if (isSelected) style.onAccent else style.ink
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .semantics { contentDescription = label; this.selected = isSelected }
                    .clickable(remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.Tab) { onSelected(value) },
                contentAlignment = Alignment.Center,
            ) {
                if (itemContent != null) {
                    CompositionLocalProvider(LocalGlassColors provides base.copy(content = ink)) { itemContent(value, isSelected) }
                } else {
                    Text(
                        label, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Disclosure arrow for pixel rows. */
@Composable
internal fun PixelDisclosure(style: GlasmioPixelMenuStyle) {
    Box(Modifier.width(10.dp).height(22.dp), contentAlignment = Alignment.Center) {
        PixelMenuChevron(open = false, style = style, color = style.inkDim)
    }
}

/** Pixel slider: sunken track, accent fill, and a square bevelled thumb that sinks 1 cell while dragged. */
@Composable
internal fun PixelSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChangeFinished: (() -> Unit)?,
    style: GlasmioPixelMenuStyle,
) {
    val u = pixelMenuCellPx(style)
    val accent = LocalGlassColors.current.accent
    val currentEnabled by rememberUpdatedState(enabled)
    val currentValue by rememberUpdatedState(value.coerceIn(valueRange))
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    var dragValue by remember(valueRange, enabled) { mutableFloatStateOf(value.coerceIn(valueRange)) }
    var dragging by remember(valueRange, enabled) { mutableStateOf(false) }
    val displayedValue = if (dragging) dragValue else currentValue
    val updateValue by rememberUpdatedState<(Float) -> Unit> { next ->
        val target = next.coerceIn(valueRange)
        val previous = if (dragging) dragValue else currentValue
        if (dragging) dragValue = target
        if (target != previous) currentOnValueChange(target)
    }
    val progress = ((displayedValue - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier
            .swipeBackExcluded(enabled)
            .fillMaxWidth()
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .progressSemantics(displayedValue, valueRange)
            .semantics {
                if (!enabled) disabled()
                setProgress { requested ->
                    if (!enabled || !requested.isFinite()) {
                        false
                    } else {
                        val target = requested.coerceIn(valueRange)
                        if (target == displayedValue) {
                            false
                        } else {
                            updateValue(target)
                            currentOnValueChangeFinished?.invoke()
                            true
                        }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val trackWidth = constraints.maxWidth
        val thumbWidthPx = with(LocalDensity.current) { 18.dp.toPx() }
        val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val currentTrackWidth by rememberUpdatedState(trackWidth)
        val currentThumbWidth by rememberUpdatedState(thumbWidthPx)
        val currentLtr by rememberUpdatedState(ltr)
        val updateFromPosition by rememberUpdatedState<(Float) -> Unit> { x ->
            val fraction = ((x - currentThumbWidth / 2f) / (currentTrackWidth - currentThumbWidth).coerceAtLeast(1f)).coerceIn(0f, 1f)
            updateValue(
                if (currentLtr) lerp(valueRange.start, valueRange.endInclusive, fraction)
                else lerp(valueRange.endInclusive, valueRange.start, fraction),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .pointerInput(valueRange, enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        dragValue = currentValue
                        dragging = true
                        updateFromPosition(down.position.x)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            updateFromPosition(change.position.x)
                        }
                        if (currentEnabled) currentOnValueChangeFinished?.invoke()
                        dragging = false
                    }
                }
                .drawBehind {
                    val uf = u.toFloat()
                    val w = (size.width / uf).toInt()
                    val h = (size.height / uf).toInt()
                    if (w < 6 || h < 6) return@drawBehind
                    val trackH = 4
                    val trackY = (h - trackH) / 2
                    val trackDark = androidx.compose.ui.graphics.lerp(style.panelShade, Color.Black, 0.2f)
                    val trackHi = androidx.compose.ui.graphics.lerp(style.panelShade, Color.White, 0.2f)
                    drawPixelBevel(uf, 0f, trackY * uf, w, trackH, style.panelShade, trackDark, trackHi, style.outline)

                    val thumbW = max(5, floor(thumbWidthPx / uf).toInt())
                    val thumbH = max(7, floor(22.dp.toPx() / uf).toInt()).coerceAtMost(h - 2)
                    val thumbTop = (h - thumbH - 1) / 2
                    val travel = max(1, w - thumbW)
                    val frac = if (ltr) progress else 1f - progress
                    val thumbX = (frac * travel).roundToInt().coerceIn(0, travel)

                    if (ltr) {
                        val fillCells = (thumbX + thumbW / 2 - 1).coerceIn(0, w - 2)
                        if (fillCells > 0) {
                            drawRect(accent, Offset(uf, (trackY + 1) * uf), Size(fillCells * uf, (trackH - 2) * uf))
                        }
                    } else {
                        val fillStart = (thumbX + thumbW / 2).coerceIn(1, w - 1)
                        val fillCells = (w - 1 - fillStart).coerceAtLeast(0)
                        if (fillCells > 0) {
                            drawRect(accent, Offset(fillStart * uf, (trackY + 1) * uf), Size(fillCells * uf, (trackH - 2) * uf))
                        }
                    }

                    val dy = if (dragging) uf else 0f
                    if (!dragging) {
                        drawRect(style.shadow.copy(alpha = 0.35f), Offset((thumbX + 1) * uf, (thumbTop + 2) * uf), Size((thumbW - 1) * uf, (thumbH - 1) * uf))
                    }
                    val hi = if (dragging) style.panelShade else style.panelHi
                    val shade = if (dragging) style.panelHi else style.panelShade
                    drawPixelBevel(uf, thumbX * uf, thumbTop * uf + dy, thumbW, thumbH, style.panel, hi, shade, style.outline)
                },
        )
    }
}

/** Unused-parameter guard for RowScope content passed into a Box-based pixel button. */
@Composable
internal fun PixelButtonRow(horizontalPadding: Dp, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
