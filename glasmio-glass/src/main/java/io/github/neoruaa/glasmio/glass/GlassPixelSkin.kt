package io.github.neoruaa.glasmio.glass

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import kotlin.math.roundToInt

/**
 * Colours for the pixel skin of glass controls. When provided, every [GlassSurface] (floating buttons, sheet
 * toolbar buttons, search capsules, toolbar groups) draws as a raised pixel button instead of glass; without it
 * nothing changes, so the Liquid and Frosted skins are untouched.
 */
@Immutable
class GlassPixelSkin(
    val panel: Color,
    val panelHi: Color,
    val panelShade: Color,
    val outline: Color,
    val shadow: Color,
    val ink: Color,
    val cell: Dp = 2.dp,
    /** Page colour that header fades dissolve into; Unspecified keeps the blur. */
    val page: Color = Color.Unspecified,
)

val LocalGlassPixelSkin = staticCompositionLocalOf<GlassPixelSkin?> { null }

/** Whole device pixels per cell. */
@Composable
fun glassPixelCellPx(skin: GlassPixelSkin): Int =
    with(LocalDensity.current) { skin.cell.toPx().roundToInt().coerceAtLeast(1) }

/** Notched bevel: outline with cut corners, highlight top-left, shade bottom-right. */
fun DrawScope.drawGlassPixelBevel(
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

/** A raised pixel face with a hard one-cell shadow; while [pressed] it drops onto the shadow. */
fun DrawScope.drawGlassPixelButton(u: Float, skin: GlassPixelSkin, fill: Color?, pressed: Boolean) {
    val w = (size.width / u).toInt()
    val h = (size.height / u).toInt() - 1
    if (w < 3 || h < 3) return
    val face = fill ?: skin.panel
    val hi = if (fill != null) lerp(fill, Color.White, 0.3f) else skin.panelHi
    val shade = if (fill != null) lerp(fill, Color.Black, 0.25f) else skin.panelShade
    if (!pressed) drawRect(skin.shadow.copy(alpha = 0.35f), Offset(u, 2 * u), Size((w - 1) * u, (h - 1) * u))
    drawGlassPixelBevel(u, 0f, if (pressed) u else 0f, w, h, face, if (pressed) shade else hi, if (pressed) hi else shade, skin.outline)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PixelGlassSurface(
    skin: GlassPixelSkin,
    modifier: Modifier,
    fill: Color?,
    enabled: Boolean,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    contentAlignment: Alignment,
    content: @Composable BoxScope.() -> Unit,
) {
    val u = glassPixelCellPx(skin)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val ink = if (fill != null) {
        if (0.2126f * fill.red + 0.7152f * fill.green + 0.0722f * fill.blue > 0.62f) Color(0xFF1C1B19) else Color.White
    } else skin.ink
    val base = LocalGlassColors.current
    val colors = remember(base, ink) { base.copy(content = ink) }
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .then(
                when {
                    onClick != null && onLongClick != null -> Modifier.combinedClickable(
                        interactionSource = source, indication = null, enabled = enabled, role = Role.Button,
                        onLongClick = onLongClick, onClick = onClick,
                    )
                    onClick != null -> Modifier.clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                    else -> Modifier
                },
            )
            .drawBehind { drawGlassPixelButton(u.toFloat(), skin, fill, pressed && enabled) },
        contentAlignment = contentAlignment,
    ) {
        Box(Modifier.offset { IntOffset(0, if (pressed && enabled) u else 0) }, contentAlignment = contentAlignment) {
            CompositionLocalProvider(LocalGlassContentColor provides ink, LocalGlassColors provides colors) { content() }
        }
    }
}
