package io.github.neoruaa.glasmio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.sidebarGlass
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import com.kyant.shapes.Capsule

/** Changes when a sidebar transition invalidates transient toolbar press feedback. */
val LocalGlasmioSidebarPressReset = staticCompositionLocalOf<Any?> { null }

/** UIKit's planar sidebar endpoint; content extension remains a separate backdrop source. */
@Composable
internal fun Modifier.sidebarMaterialBackground(
    backdrop: Backdrop,
    shape: () -> Shape,
): Modifier {
    val colors = LocalGlassColors.current
    val appearance = LocalGlassAppearance.current
    val pixel = io.github.neoruaa.glasmio.glass.LocalGlassPixelSkin.current
    if (pixel != null && pixel.page != Color.Unspecified) {
        // Pixel skin: a flat opaque panel with a hard outline on its inner edge instead of glass.
        val unit = with(androidx.compose.ui.platform.LocalDensity.current) { pixel.cell.toPx().coerceAtLeast(1f) }
        return drawWithContent {
            drawRect(pixel.panel)
            drawRect(pixel.outline, androidx.compose.ui.geometry.Offset(size.width - unit, 0f), androidx.compose.ui.geometry.Size(unit, size.height))
            drawContent()
        }
    }
    return if (!appearance.usesBackdrop) drawWithContent {
        drawOutline(shape().createOutline(size, layoutDirection, this), colors.elevatedBackground)
        drawContent()
    }
    else drawPlainBackdrop(
        backdrop = backdrop,
        shape = shape,
        samplingScale = { _, _ -> .25f },
        effects = {
            if (appearance.liquidGlassEnabled) sidebarGlass(backdrop, colors.isDark)
            else blur(16.dp.toPx())
        },
    )
}

/** Regular-width primary column; its toolbar controls use the shared navigation glass recipe. */
@Composable
fun GlasmioSidebar(
    modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalGlassBackdrop.current,
    solidBackground: Color? = null,
    backgroundOccludesBackdrop: Boolean = false,
    backgroundAlpha: () -> Float = { 1f },
    contentAlpha: () -> Float = { 1f },
    pressResetKey: Any? = null,
    onContentPreview: ((GraphicsLayer, IntSize) -> Unit)? = null,
    drawContentInPlace: Boolean = true,
    content: @Composable () -> Unit,
) {
    val materialBackdrop = rememberLayerBackdrop()
    // An opaque, fully visible sidebar hides the underlying page. Avoid recording
    // and observing that page for controls contained entirely inside the sidebar.
    // Animated/translucent surfaces must keep the original composite source.
    val controlsBackdrop = if (backgroundOccludesBackdrop && solidBackground?.alpha == 1f) {
        materialBackdrop
    } else {
        rememberCombinedBackdrop(backdrop, materialBackdrop)
    }
    val surface = if (solidBackground != null) Modifier.background(solidBackground)
        else Modifier.sidebarMaterialBackground(backdrop) { RectangleShape }
    val preview = rememberGraphicsLayer()
    Box(modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = backgroundAlpha().coerceIn(0f, 1f) }
            .layerBackdrop(materialBackdrop, reuseContent = true).then(surface))
        GlasmioBackdropProvider(controlsBackdrop) {
            CompositionLocalProvider(LocalGlasmioSidebarPressReset provides pressResetKey) {
                val sidebarView = LocalView.current
                val cutout = sidebarView.rootWindowInsets?.displayCutout
                val leftRect = cutout?.boundingRectLeft
                val extendIntoStartCutout = if (cutout == null || leftRect == null || leftRect.isEmpty) {
                    true
                } else {
                    val windowHeight = sidebarView.height.takeIf { it > 0 }
                        ?: sidebarView.resources.displayMetrics.heightPixels
                    val heightFraction = leftRect.height().toFloat() / windowHeight.coerceAtLeast(1)
                    val clearsTopToolbar = leftRect.top >= 64f * sidebarView.resources.displayMetrics.density
                    heightFraction <= 0.18f && clearsTopToolbar
                }
                val startInsets = if (extendIntoStartCutout) {
                    WindowInsets.systemBars.union(WindowInsets.waterfall).only(WindowInsetsSides.Start)
                } else {
                    WindowInsets.glasmioSafeDrawing.only(WindowInsetsSides.Start)
                }
                Box(Modifier.fillMaxSize()
                    .graphicsLayer { alpha = contentAlpha().coerceIn(0f, 1f) }
                    .then(
                        if (onContentPreview != null) {
                            Modifier
                                .drawWithContent {
                                    val endpointSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                    clipRect(0f, 0f, 0f, 0f) { this@drawWithContent.drawContent() }
                                    onContentPreview(preview, endpointSize)
                                    if (drawContentInPlace) drawLayer(preview)
                                }
                                .layout { measurable, constraints ->
                                    val child = measurable.measure(constraints)
                                    layout(child.width, child.height) { child.placeWithLayer(0, 0, preview) }
                                }
                        } else Modifier
                    )
                    .consumeWindowInsets(WindowInsets.glasmioSafeDrawing.only(WindowInsetsSides.End))
                    .windowInsetsPadding(startInsets)) { content() }
            }
        }
    }
}

@Composable
fun GlasmioSidebarToolbar(
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth().height(GlasmioToolbarDefaults.Height).padding(vertical = GlasmioToolbarDefaults.VerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, content = leading)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

@Composable
fun GlasmioSidebarRow(
    title: String,
    symbol: SfSymbol,
    selected: Boolean = false,
    detail: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp).clip(Capsule())
        .background(if (selected) colors.content.copy(alpha = .1f) else Color.Transparent)
        .selectable(selected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
        .padding(start = 10.dp, end = 16.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
            SfIcon(symbol, null, size = 20.dp, tint = colors.accent)
        }
        Spacer(Modifier.width(4.dp))
        Text(title, style = IosTypography.body, color = colors.content, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (detail != null) Text(detail, style = IosTypography.body, color = colors.secondaryContent,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
fun GlasmioSidebarSectionHeader(
    title: String,
    expanded: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    detail: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Row(modifier.fillMaxWidth().heightIn(min = 54.dp)
        .then(if (onExpandedChange != null) Modifier.clickable(interactionSource = null, indication = null) {
            onExpandedChange(!expanded)
        } else Modifier)
        .padding(start = 12.dp, end = 16.dp, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = IosTypography.subheadline, color = colors.secondaryContent, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (detail != null) Text(detail, style = IosTypography.subheadline, color = colors.secondaryContent,
            modifier = Modifier.padding(start = 8.dp))
        if (onExpandedChange != null) SfIcon(if (expanded) "chevron.down" else "chevron.forward", null,
            size = 12.dp, tint = colors.content, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
fun GlasmioSidebarSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (() -> Unit)? = null,
    placeholder: String = androidx.compose.ui.res.stringResource(R.string.glasmio_ui_search),
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Row(modifier.fillMaxWidth().padding(bottom = 20.dp).heightIn(min = 44.dp)
        .clip(Capsule()).background(colors.segmentedControlBackground).padding(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon(SfSymbol.Search, null, size = 17.dp, tint = colors.secondaryContent)
        Spacer(Modifier.width(8.dp))
        BasicTextField(query, onQueryChange, Modifier.weight(1f),
            textStyle = IosTypography.body.copy(color = colors.content),
            singleLine = true, cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(
                        placeholder,
                        style = IosTypography.body,
                        color = colors.secondaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    field()
                }
            },
        )
    }
}
