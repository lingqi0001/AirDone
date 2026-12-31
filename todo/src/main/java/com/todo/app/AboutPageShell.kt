package com.todo.app

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.ceil
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.drawPixelHeaderFade
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderScrollState
import io.github.neoruaa.glasmio.scaffold.GlasmioPageBody
import io.github.neoruaa.glasmio.scaffold.glasmioAdaptiveContent
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderCollapseState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import kotlinx.coroutines.launch

/**
 * Shared secondary-page shell for Settings-style screens. Extracted from AboutScreens so the new
 * Sync page keeps identical large-title, scroll-edge, and background behaviour.
 */
@Composable
internal fun AboutPageShell(
    title: String,
    pageBackgroundColor: Color,
    titleColor: Color = GlasmioTheme.colors.content,
    overlayContent: @Composable () -> Unit = {},
    userScrollEnabled: Boolean = true,
    onTitleHeightChanged: (Int) -> Unit = {},
    scrollEdgeMask: Boolean = false,
    fixedHeaderProgressiveBlur: Boolean = false,
    fixedTitle: Boolean = false,
    fixedHeaderHeight: androidx.compose.ui.unit.Dp = 0.dp,
    topBarHeight: androidx.compose.ui.unit.Dp = 72.dp,
    fixedHeader: @Composable () -> Unit = {},
    /** Replaces the fixed large title text (e.g. a bitmap-font title for pixel skins). */
    titleContent: (@Composable () -> Unit)? = LocalReminderPixel.current?.let {
        { PixelLabel(title, titleColor, 34f, Modifier.fillMaxWidth(), fit = true) }
    },
    /**
     * Pixel skins: the cell size of their grid. The list then scrolls and overscrolls in whole cells and the
     * header edge is a dithered pixel fade instead of a progressive blur.
     */
    pixelCell: androidx.compose.ui.unit.Dp? = LocalReminderPixel.current?.let { 2.dp },
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    val background = if (pixelCell != null) LocalReminderPixel.current?.track ?: pageBackgroundColor else pageBackgroundColor
    val collapseState = rememberGlasmioHeaderCollapseState(
        listState,
        animationSpec = spring(dampingRatio = .92f, stiffness = 380f),
    )
    val scrollEdgeState = rememberGlasmioHeaderScrollEdgeState(listState)
    val overscrollY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val overscrollEnabled = rememberUpdatedState((fixedHeaderProgressiveBlur || pixelCell != null) && userScrollEnabled)
    val blurDistancePx = with(LocalDensity.current) { 24.dp.toPx() }
    val blurProgress: () -> Float = {
        maxOf(scrollEdgeState.value, (-overscrollY.value / blurDistancePx).coerceIn(0f, 1f))
    }
    val overscrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (overscrollEnabled.value && source == NestedScrollSource.UserInput && overscrollY.value < 0f && available.y > 0f) {
                    val next = (overscrollY.value + available.y).coerceAtMost(0f)
                    val consumed = next - overscrollY.value
                    scope.launch { overscrollY.snapTo(next) }
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (overscrollEnabled.value && source == NestedScrollSource.UserInput && available.y < 0f) {
                    val resistance = 0.55f / (1f - overscrollY.value / 260f)
                    val next = (overscrollY.value + available.y * resistance).coerceAtMost(0f)
                    scope.launch { overscrollY.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (overscrollY.value >= 0f) return Velocity.Zero
                scope.launch { overscrollY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) }
                return available
            }
        }
    }
    LaunchedEffect(fixedHeaderProgressiveBlur, pixelCell) {
        if (!fixedHeaderProgressiveBlur && pixelCell == null) overscrollY.snapTo(0f)
    }
    val headerEntry = LocalTodoHeaderEntry.current
    remember(headerEntry, collapseState, scrollEdgeState) {
        headerEntry.scrollState = GlasmioHeaderScrollState(
            collapseProgress = { if (fixedTitle) 0f else collapseState.value },
            scrollEdgeProgress = { scrollEdgeState.value },
        )
        true
    }
    val pixelU = pixelCell?.let { with(LocalDensity.current) { it.toPx().roundToInt().coerceAtLeast(1) } }
    val pageBackdrop = rememberLayerBackdrop()
    val statusTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + topBarHeight
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
        GlasmioPageBody(
            contentPadding = PaddingValues(
                start = 16.dp,
                top = statusTopPadding + if (fixedTitle) fixedHeaderHeight else 0.dp,
                end = 16.dp,
                bottom = navBottomPadding + 28.dp,
            ),
            topBarBlurProgress = { if (pixelU != null) 0f else if (fixedHeaderProgressiveBlur) blurProgress() else scrollEdgeState.value },
            topBarBlurAlpha = { if (fixedHeaderProgressiveBlur || pixelU != null) 0f else scrollEdgeState.value },
            backgroundColor = background,
            backdrop = pageBackdrop,
            extraTopBlurHeight = if (fixedTitle) fixedHeaderHeight else 0.dp,
        ) { contentPadding ->
            val inheritedOverscrollFactory = LocalOverscrollFactory.current
            CompositionLocalProvider(
                LocalGlassBackdrop provides rememberCanvasBackdrop(background),
                // Pixel skins use the cell-stepped overscroll below; the stretch effect would smear the pixels.
                LocalOverscrollFactory provides if (fixedHeaderProgressiveBlur || pixelU != null) null else inheritedOverscrollFactory,
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().then(
                        if (fixedHeaderProgressiveBlur || pixelU != null) Modifier.nestedScroll(overscrollConnection)
                            .offset {
                                val y = overscrollY.value
                                IntOffset(0, if (pixelU != null) (y / pixelU).roundToInt() * pixelU else y.toInt())
                            }
                        else Modifier,
                    ).then(
                        // Hold back the part of the scroll that is less than a cell, so content steps cell by cell.
                        if (pixelU != null) Modifier.graphicsLayer {
                            translationY = (listState.firstVisibleItemScrollOffset % pixelU).toFloat()
                        } else Modifier,
                    ),
                    state = listState,
                    userScrollEnabled = userScrollEnabled,
                    flingBehavior = rememberIosFlingBehavior(),
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.Top,
                ) {
                    if (!fixedTitle && titleContent != null) item(key = "about-large-title") {
                        // Bitmap titles only fade as they collapse: scaling them would blur the pixels.
                        Box(
                            Modifier
                                .graphicsLayer { alpha = (1f - collapseState.value.coerceIn(0f, 1f)).let { ceil(it * 4f) / 4f } }
                                .onSizeChanged { onTitleHeightChanged(it.height) }
                                .padding(top = 4.dp, bottom = 8.dp),
                        ) { titleContent() }
                    } else if (!fixedTitle) item(key = "about-large-title") {
                        Text(
                            text = title,
                            style = IosTypography.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
                            color = titleColor,
                            modifier = Modifier
                                .graphicsLayer {
                                    val collapse = collapseState.value.coerceIn(0f, 1f)
                                    alpha = 1f - collapse
                                    scaleX = 1f - 0.04f * collapse
                                    scaleY = 1f - 0.04f * collapse
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .onSizeChanged { onTitleHeightChanged(it.height) }
                                .padding(top = 4.dp, bottom = 8.dp),
                        )
                    }
                    content()
                }
            }
        }
        if (scrollEdgeMask && pixelU == null) {
            Box(Modifier.fillMaxWidth().height(statusTopPadding + 20.dp)
                .graphicsLayer { alpha = scrollEdgeState.value.coerceIn(0f, 1f) }
                .background(Brush.verticalGradient(0f to pageBackgroundColor, 0.7f to pageBackgroundColor, 1f to Color.Transparent)))
        }
        overlayContent()
        if (!fixedHeaderProgressiveBlur && pixelU != null) {
            Box(
                Modifier.fillMaxWidth()
                    .height(statusTopPadding + 34.dp)
                    .drawBehind { drawPixelHeaderFade(background, scrollEdgeState.value, pixelU, 34.dp.toPx()) },
            )
        }
        if (fixedHeaderProgressiveBlur && pixelU != null) {
            Box(
                Modifier.fillMaxWidth()
                    .height(statusTopPadding + fixedHeaderHeight + 34.dp)
                    .drawBehind { drawPixelHeaderFade(background, blurProgress(), pixelU, 34.dp.toPx()) },
            )
        } else if (fixedHeaderProgressiveBlur) {
            Box(
                Modifier.fillMaxWidth()
                    .height(statusTopPadding + fixedHeaderHeight + 34.dp)
                    .progressiveBlurBackdrop(
                        backdrop = pageBackdrop,
                        active = blurProgress() > 0f,
                        alpha = blurProgress,
                    ),
            )
        }
        if (fixedTitle) {
            // The fixed title sits outside the page body, so it keeps clear of an open sidebar itself.
            Column(Modifier.fillMaxWidth().glasmioAdaptiveContent().padding(top = statusTopPadding, start = 16.dp, end = 16.dp)) {
                // The screen backdrop can contain this column. Glass in the title and controls must
                // sample the separate page body so it never draws its own render layer recursively.
                CompositionLocalProvider(LocalGlassBackdrop provides pageBackdrop) {
                    if (titleContent != null) {
                        Box(Modifier.onSizeChanged { onTitleHeightChanged(it.height) }.padding(top = 4.dp, bottom = 8.dp)) { titleContent() }
                    } else Text(
                        text = title,
                        style = IosTypography.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
                        color = titleColor,
                        modifier = Modifier.onSizeChanged { onTitleHeightChanged(it.height) }.padding(top = 4.dp, bottom = 8.dp),
                    )
                    fixedHeader()
                }
            }
        }
    }
}
