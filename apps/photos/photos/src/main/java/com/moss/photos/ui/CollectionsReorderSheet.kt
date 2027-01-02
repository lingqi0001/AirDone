package com.moss.photos.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import com.moss.photos.theme.PhotosPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioReorderableGroup
import io.github.neoruaa.glasmio.ui.glasmioMenuDragTarget

val DefaultCollectionSectionOrder: List<String> = listOf(
    "memories",
    "pinned",
    "albums",
    "media_types",
    "utilities",
)

fun collectionSectionMeta(key: String): Pair<String, String> = when (key) {
    "memories" -> "回忆" to "sparkles"
    "pinned" -> "固定" to "heart"
    "albums" -> "相簿" to "rectangle.stack"
    "media_types" -> "媒体类型" to "video"
    "utilities" -> "更多项目" to "folder"
    else -> key to "folder"
}

/**
 * Native Glasmio menu icon-only density row for Collections "..." menu.
 * Registered directly as `glasmioMenuDragTarget` tiles so horizontal & vertical drags
 * share one unified gesture, spring highlight pill, haptic tick, and Liquid Glass panel flex.
 */
@Composable
fun CollectionsDensitySegmentedStrip(
    selectedDensity: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    // Order left -> right: 1-col (0), 2-col (2), 3-col (1)
    val modes = remember { listOf(0 to "rectangle.grid.1x2", 2 to "square.grid.2x2", 1 to "square.grid.3x3") }
    val selectedBg = (if (colors.isDark) Color.White else Color(0xFF767680)).copy(alpha = 0.14f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        modes.forEach { (mode, icon) ->
            val selected = mode == selectedDensity
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .glasmioMenuDragTarget(
                        onClick = { onSelect(mode) },
                        shape = Capsule(),
                    )
                    .clip(Capsule())
                    .background(if (selected) selectedBg else Color.Transparent)
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        onClick = { onSelect(mode) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(
                    systemName = icon,
                    contentDescription = null,
                    size = 21.dp,
                    tint = colors.content.copy(alpha = if (selected) 1f else 0.72f),
                )
            }
        }
    }
}

/**
 * Full-screen iOS 26/27 Photos "自定与重新排序" page (replaces bottom-sheet drawer).
 * - Uses `GlasmioReorderableGroup` with ZERO extra inner start padding so the checkmark
 *   circle aligns flush at `16.dp` (matching every `GlasmioListRow`).
 * - Features smooth spring bounce, color fade, and scale-in/out checkmark animations.
 */
@Composable
fun CollectionsReorderPage(
    initialOrder: List<String>,
    hiddenKeys: Set<String>,
    onApply: (order: List<String>, hidden: Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val haptics = LocalHapticFeedback.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val scrollEdgeState = rememberGlasmioHeaderScrollEdgeState(listState)
    val topBlurActive by remember { derivedStateOf { scrollEdgeState.value > 0f } }
    val cardControlBackdrop = rememberCanvasBackdrop(colors.elevatedBackground)

    var draftOrder by remember(initialOrder) { mutableStateOf(initialOrder) }
    var draftHidden by remember(hiddenKeys) { mutableStateOf(hiddenKeys) }

    BackHandler(onBack = onDismiss)

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.groupedBackground)
                    .scrollEdgeContentFade(
                        progress = { scrollEdgeState.value },
                        headerHeight = statusBarTop + 66.dp,
                        headerTop = statusBarTop,
                        solidBackgroundColor = colors.groupedBackground,
                    ),
                contentPadding = PaddingValues(
                    top = statusBarTop + 72.dp,
                    bottom = navBarBottom + 36.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "reorder_group") {
                    GlasmioBackdropProvider(cardControlBackdrop) {
                        GlasmioReorderableGroup(
                            items = draftOrder,
                            onReorder = { next -> draftOrder = next },
                            dragHandleContentDescription = "拖动排序",
                            moveUpLabel = "上移",
                            moveDownLabel = "下移",
                            rowHeight = 54.dp,
                            // 16dp outer row pad + 22dp checkbox + 12dp gap + 22dp icon + 12dp gap = 84dp text start
                            // (or 50dp to align under the icon, matching iOS Photos grouped tables cleanly)
                            dividerStartInset = 50.dp,
                        ) { key ->
                            val (label, icon) = collectionSectionMeta(key)
                            val isVisible = key !in draftHidden
                            val checkBg by animateColorAsState(
                                targetValue = if (isVisible) PhotosPalette.AccentBlue else Color.Transparent,
                                animationSpec = tween(180),
                                label = "reorderCheckBg",
                            )
                            val checkBorder by animateColorAsState(
                                targetValue = if (isVisible) PhotosPalette.AccentBlue else colors.secondaryContent.copy(alpha = 0.55f),
                                animationSpec = tween(180),
                                label = "reorderCheckBorder",
                            )
                            val checkScale by animateFloatAsState(
                                targetValue = if (isVisible) 1f else 0.90f,
                                animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
                                label = "reorderCheckScale",
                            )
                            val rowTint by animateColorAsState(
                                targetValue = if (isVisible) colors.content else colors.secondaryContent,
                                animationSpec = tween(180),
                                label = "reorderRowTint",
                            )

                            // ZERO extra start padding here — GlasmioReorderableGroup already provides 16.dp!
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = null,
                                        indication = null,
                                    ) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        draftHidden = if (isVisible) draftHidden + key else draftHidden - key
                                    }
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer {
                                            scaleX = checkScale
                                            scaleY = checkScale
                                        }
                                        .clip(CircleShape)
                                        .background(checkBg)
                                        .border(
                                            width = if (isVisible) 0.dp else 1.5.dp,
                                            color = checkBorder,
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    this@Row.AnimatedVisibility(
                                        visible = isVisible,
                                        enter = scaleIn(
                                            animationSpec = spring(dampingRatio = 0.58f, stiffness = 560f),
                                            initialScale = 0.45f,
                                        ) + fadeIn(tween(110)),
                                        exit = scaleOut(tween(100), targetScale = 0.45f) + fadeOut(tween(90)),
                                    ) {
                                        SfIcon("checkmark", null, size = 13.dp, tint = Color.White)
                                    }
                                }
                                SfIcon(
                                    systemName = icon,
                                    contentDescription = null,
                                    size = 20.dp,
                                    tint = rowTint,
                                )
                                Text(
                                    text = label,
                                    style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
                                    color = rowTint,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                item(key = "reorder_footer") {
                    GlasmioGroupedTableFooter("点按左侧圆圈显示或隐藏分组，拖动右侧手柄调整顺序。")
                }

                item(key = "reorder_reset") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(Capsule())
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    draftOrder = DefaultCollectionSectionOrder
                                    draftHidden = emptySet()
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "重置",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
        },
        overlayContent = {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusBarTop + 66.dp + 32.dp)
                    .progressiveBlurBackdrop(
                        backdrop = LocalGlassBackdrop.current,
                        active = topBlurActive,
                        alpha = { scrollEdgeState.value },
                        maxRadius = 11.dp,
                    ),
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = statusBarTop + 8.dp, start = 16.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlasmioIconButton(
                    onClick = onDismiss,
                    size = 44.dp,
                    style = GlassSurfaceStyle.Navigation,
                ) {
                    SfIcon("xmark", "取消", size = 18.dp, tint = colors.content)
                }

                Text(
                    text = "自定与重新排序",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )

                val base = LocalGlassColors.current
                CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = PhotosPalette.AccentBlue)) {
                    GlasmioIconButton(
                        onClick = {
                            onApply(draftOrder, draftHidden)
                            onDismiss()
                        },
                        size = 44.dp,
                        style = GlassSurfaceStyle.Navigation,
                        emphasis = GlassEmphasis.Prominent,
                    ) {
                        SfIcon("checkmark", "完成", size = 18.dp, tint = Color.White)
                    }
                }
            }
        },
    )
}
