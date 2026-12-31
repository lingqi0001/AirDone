package io.github.neoruaa.glasmio.ui

import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.icons.*

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A bottom-row slot: a real tab, or the "More" stand-in for the overflow tabs (`tab == null`). */
@Immutable
private data class OverflowSlot<T>(val tab: T?)

@Immutable
private data class PendingPick<T>(val key: T)

/** Resting spring of the iOS bar (response 0.40 s, damping 0.85). */
private val OverflowPanelSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 247f)

/** A pick from the open panel switches the page only once the fold is visually over. */
private const val FoldVisuallyDoneMillis = 300L

private val OverflowHeaderHeight = 30.dp
private val OverflowRowSpacing = 8.dp
private val OverflowInset = 4.dp

/**
 * [GlasmioNavigationBar] with the iOS "More" behaviour: past [maxUnfoldedItems] tabs the bar shows
 * the first four plus "More", and "More" grows the bar upward into a second row holding the rest.
 *
 * The selection capsule only ever travels along the bottom row: it rests on "More" while the panel
 * is open or the selection is one of the overflow tabs. A pick from the open panel is highlighted at
 * once, folds the panel, and is handed to [onSelected] only after the fold (see iOS
 * GlassTabNavigation).
 */
@Composable
fun <T> GlasmioOverflowNavigationBar(
    items: List<GlasmioTabItem<T>>,
    selectedKey: T,
    onSelected: (T) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    moreLabel: String,
    editLabel: String,
    onEdit: () -> Unit,
    onExpand: () -> Unit,
    compactProgress: State<Float>,
    compactSize: Dp,
    modifier: Modifier = Modifier,
    compactItem: GlasmioTabItem<T>? = null,
    surfaceHeight: Dp = NavigationBarSurfaceHeight,
    itemMinWidth: Dp = ExpandedNavigationItemMinWidth,
    maxUnfoldedItems: Int = 5,
    hideLabel: String? = null,
    onHide: (() -> Unit)? = null,
) {
    val keepCount = (maxUnfoldedItems - 1).coerceAtLeast(1)
    val overflow = if (items.size > maxUnfoldedItems) items.drop(keepCount) else emptyList()
    val overflowKeys = remember(overflow) { overflow.map { it.key }.toSet() }
    val isExpanded = expanded && overflow.isNotEmpty()
    val onSelectedState = rememberUpdatedState(onSelected)
    val onExpandedChangeState = rememberUpdatedState(onExpandedChange)
    val scope = rememberCoroutineScope()

    var pending by remember { mutableStateOf<PendingPick<T>?>(null) }
    val shown = pending?.key ?: selectedKey
    val more = OverflowSlot<T>(null)
    val selectedSlot = if (shown in overflowKeys) more else OverflowSlot(shown)
    val lensSlot = if (isExpanded) more else selectedSlot
    val active = setOf(selectedSlot, OverflowSlot(shown))

    val barItems = remember(items, overflow, moreLabel, keepCount) {
        val primary = if (overflow.isEmpty()) items else items.take(keepCount)
        primary.map { GlasmioTabItem(OverflowSlot(it.key), it.label, it.symbol, it.contentDescription, it.systemName) } +
            if (overflow.isEmpty()) emptyList() else listOf(GlasmioTabItem(more, moreLabel, SfSymbol.Ellipsis))
    }

    fun commit(key: T) {
        if (pending?.key != key) return
        onSelectedState.value(key)
        pending = null
    }

    fun activate(slot: OverflowSlot<T>) {
        val tab = slot.tab
        if (tab == null) {
            onExpandedChangeState.value(!isExpanded)
            return
        }
        if (tab == shown || !isExpanded) {
            // Plain bottom-row switch (or a re-tap): nothing folds, switch at once. A pick still
            // waiting on a fold is overtaken, so its late commit cannot undo this one.
            pending = null
            onSelectedState.value(tab)
            if (isExpanded) onExpandedChangeState.value(false)
            return
        }
        pending = PendingPick(tab)
        onExpandedChangeState.value(false)
        scope.launch {
            delay(FoldVisuallyDoneMillis)
            commit(tab)
        }
    }

    // Never drop a pick if the bar goes away before its fold finished.
    DisposableEffect(Unit) {
        onDispose { pending?.let { onSelectedState.value(it.key) } }
    }
    LaunchedEffect(overflow.isEmpty()) {
        if (overflow.isEmpty() && expanded) onExpandedChangeState.value(false)
    }
    // The calendar's compact morph and the panel exclude each other.
    LaunchedEffect(compactProgress) {
        snapshotFlow { compactProgress.value > 0f }.collect { compacting ->
            if (compacting && expanded) onExpandedChangeState.value(false)
        }
    }

    val progress = remember { Animatable(if (isExpanded) 1f else 0f) }
    val upperAlpha = remember { Animatable(if (isExpanded) 1f else 0f) }
    LaunchedEffect(isExpanded) {
        launch { progress.animateTo(if (isExpanded) 1f else 0f, OverflowPanelSpring) }
        // The header and second row fade in with the panel, but fade out quickly on fold, so
        // they are gone before the top edge reaches them.
        launch {
            upperAlpha.animateTo(
                if (isExpanded) 1f else 0f,
                if (isExpanded) OverflowPanelSpring else tween(120, easing = FastOutLinearInEasing),
            )
        }
    }
    val panelShown by remember { derivedStateOf { progress.value > 0.001f } }
    val upperShown by remember { derivedStateOf { upperAlpha.value > 0.001f } }
    val showPanel = isExpanded || panelShown

    val density = LocalDensity.current
    val radius = surfaceHeight / 2
    val itemHeight = (surfaceHeight - 8.dp).coerceAtLeast(16.dp)
    val headerTop = (radius - OverflowInset - OverflowHeaderHeight / 2).coerceAtLeast(0.dp)
    val expandedHeight = surfaceHeight + itemHeight + OverflowRowSpacing * 2 + OverflowHeaderHeight + headerTop
    val shape = remember(radius) { ContinuousRoundedRectangle(radius) }

    BoxWithConstraints(
        modifier.layout { measurable, constraints ->
            val collapsed = surfaceHeight.toPx()
            val height = lerp(collapsed, expandedHeight.toPx(), progress.value.coerceAtLeast(0f))
                .roundToInt().coerceAtLeast(collapsed.roundToInt())
            val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
            layout(placeable.width, height) { placeable.placeRelative(0, 0) }
        },
    ) {
        val fullWidthPx = constraints.maxWidth.toFloat()
        if (showPanel) {
            val materialContext = rememberGlassMaterialContext()
            val appearance = LocalGlassAppearance.current
            val innerShadows = rememberNavigationInnerShadows(appearance.usesBackdrop, renderScale = 0.5f)
            val backdrop = LocalGlassBackdrop.current
            Box(
                Modifier.matchParentSize().navigationGlassBackground(
                    backdrop = backdrop,
                    shape = { shape },
                    containerColor = materialContext.colors.container,
                    navigationMaterial = appearance.usesBackdrop,
                    innerShadows = innerShadows,
                    isDark = materialContext.isDark,
                    materialContext = materialContext,
                    appearance = appearance,
                ),
            )
        }
        val nativeShortItems = hasNativeShortTabs(barItems)
        if (isExpanded || upperShown) {
            // The same column layout as the bar, so each overflow tab sits above a bottom-row tab.
            val geometry = remember(fullWidthPx, barItems.size, itemMinWidth, density, nativeShortItems) {
                with(density) {
                    navigationTabGeometry(
                        contentWidthPx = fullWidthPx - OverflowInset.toPx() * 2f,
                        itemCount = barItems.size,
                        minimumWidthPx = itemMinWidth.toPx(),
                        protectedIconRadiusPx = ExpandedNavigationIconSize.toPx() / 2f + NavigationItemIconClearance.toPx(),
                        nativeShortItemWidthPx = if (nativeShortItems) {
                            nativeShortTabWidth(fullWidthPx / density.density, barItems.size) * density.density
                        } else null,
                    )
                }
            }
            val labelMaxWidth = geometry.labelMaxWidth(barItems.size, density)
            val colors = LocalGlassColors.current
            Box(Modifier.matchParentSize().clip(shape)) {
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .wrapContentHeight(Alignment.Bottom, unbounded = true)
                        .padding(start = OverflowInset, end = OverflowInset, bottom = surfaceHeight - OverflowInset + OverflowRowSpacing)
                        .graphicsLayer { alpha = upperAlpha.value.coerceIn(0f, 1f) },
                ) {
                    Row(
                        Modifier
                            .padding(top = headerTop)
                            .height(OverflowHeaderHeight)
                            .fillMaxWidth()
                            .padding(horizontal = radius - OverflowInset),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(moreLabel, color = colors.content, style = IosTypography.headline)
                        Spacer(Modifier.weight(1f))
                        if (hideLabel != null && onHide != null) {
                            Text(
                                hideLabel,
                                color = colors.secondaryContent,
                                style = IosTypography.body,
                                modifier = Modifier.padding(end = 16.dp).clickable(
                                    interactionSource = null,
                                    indication = null,
                                    role = Role.Button,
                                ) {
                                    onExpandedChangeState.value(false)
                                    onHide()
                                },
                            )
                        }
                        Text(
                            editLabel,
                            color = colors.accent,
                            style = IosTypography.body,
                            modifier = Modifier.clickable(
                                interactionSource = null,
                                indication = null,
                                role = Role.Button,
                            ) {
                                onExpandedChangeState.value(false)
                                onEdit()
                            },
                        )
                    }
                    Spacer(Modifier.height(OverflowRowSpacing))
                    Box(Modifier.fillMaxWidth().height(itemHeight)) {
                        overflow.forEachIndexed { index, item ->
                            val highlighted = item.key == shown
                            Column(
                                Modifier
                                    .offset { IntOffset((index * geometry.stepPx).roundToInt(), 0) }
                                    .width(with(density) { geometry.widthPx.toDp() })
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = null,
                                        indication = null,
                                        role = Role.Tab,
                                    ) { activate(OverflowSlot(item.key)) }
                                    .semantics { selected = highlighted },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                NavigationTabContent(
                                    item = item,
                                    selected = false,
                                    highlighted = highlighted,
                                    labelMaxWidth = labelMaxWidth,
                                    iconSize = if (surfaceHeight < NavigationBarSurfaceHeight) 20.dp else ExpandedNavigationIconSize,
                                )
                            }
                        }
                    }
                }
            }
        }
        GlasmioNavigationBar(
            items = barItems,
            selectedKey = lensSlot,
            onSelected = { activate(it) },
            onReselected = { activate(it) },
            onExpand = onExpand,
            compactProgress = compactProgress,
            compactSize = compactSize,
            compactItem = compactItem?.let {
                GlasmioTabItem(OverflowSlot(it.key), it.label, it.symbol, it.contentDescription, it.systemName)
            },
            surfaceHeight = surfaceHeight,
            itemMinWidth = itemMinWidth,
            surfaceVisible = !showPanel,
            selectionHighlighted = lensSlot in active,
            highlightedKeys = active - lensSlot,
            quietPressKeys = setOf(more),
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
        )
    }
}
