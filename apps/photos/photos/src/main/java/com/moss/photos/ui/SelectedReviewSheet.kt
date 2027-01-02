package com.moss.photos.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.rememberAssetFullRequest
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.launch

/**
 * Authentic iOS 26 GlasmioBottomSheet for "显示所选内容 (N)" review modal.
 * Uses edge-to-edge crisp square grid tiles (zero mismatched inner corner radii) and full-bleed single preview.
 */
@Composable
fun SelectedReviewSheet(
    visible: Boolean,
    selectedAssets: List<PhotoAsset>,
    onToggleSelect: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val gridState = rememberLazyGridState()

    var singleMode by remember(visible) { mutableStateOf(false) }
    var focusedIndex by remember(visible) { mutableIntStateOf(0) }

    val blurProgress by remember(gridState, singleMode) {
        derivedStateOf {
            if (singleMode) 0f
            else if (gridState.firstVisibleItemIndex > 0) 1f
            else (gridState.firstVisibleItemScrollOffset / 40f).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(visible, selectedAssets.size) {
        if (visible && selectedAssets.isEmpty()) {
            onDismiss()
        }
    }

    val safeIndex = if (selectedAssets.isNotEmpty()) focusedIndex.coerceIn(0, selectedAssets.lastIndex) else 0
    val headerTitle = if (singleMode && selectedAssets.isNotEmpty()) {
        val active = selectedAssets[safeIndex]
        "${PhotoFormatters.dateTitle(active.takenAtSec)} ${PhotoFormatters.timeSubtitle(active.takenAtSec)}"
    } else {
        "已选择 ${selectedAssets.size} 张照片"
    }

    GlasmioBottomSheet(
        visible = visible && selectedAssets.isNotEmpty(),
        sheetState = sheetState,
        onDismissRequest = onDismiss,
        showGrabber = true,
        title = headerTitle,
        topBarBlurProgress = blurProgress,
        topBar = {
            GlasmioSheetTopToolbar(
                title = headerTitle,
                navigation = {
                    GlasmioSheetToolbarButton(onClick = { singleMode = !singleMode }) {
                        SfIcon(
                            systemName = if (singleMode) "chevron.left" else "rectangle.grid.1x2",
                            contentDescription = if (singleMode) "返回网格" else "单张预览",
                        )
                    }
                },
                actions = {
                    GlasmioIconButton(
                        onClick = onDismiss,
                        size = 38.dp,
                        style = GlassSurfaceStyle.Navigation,
                        emphasis = GlassEmphasis.Prominent,
                    ) {
                        SfIcon("checkmark", "完成", size = 18.dp, tint = Color.White)
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        if (selectedAssets.isEmpty()) return@GlasmioBottomSheet
        val bottomInset = sheetPadding.calculateBottomPadding()
        var currentSinglePage by remember(visible) { mutableIntStateOf(safeIndex) }

        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = singleMode,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.fillMaxSize(),
                label = "selectedReviewMode",
            ) { isSingle ->
                if (!isSingle) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(
                            top = sheetPadding.calculateTopPadding() + 2.dp,
                            bottom = bottomInset + 84.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(selectedAssets, key = { _, it -> it.id }) { idx, asset ->
                            PhotoThumbnailCell(
                                asset = asset,
                                thumbPx = 256,
                                selectionMode = true,
                                selected = true,
                                dense = false,
                                cornerRadius = 0.dp,
                                onClick = {
                                    focusedIndex = idx
                                    currentSinglePage = idx
                                    singleMode = true
                                },
                                onLongClick = { onToggleSelect(asset.id) },
                            )
                        }
                    }
                } else {
                    val pagerState = rememberPagerState(initialPage = safeIndex) { selectedAssets.size }
                    LaunchedEffect(pagerState.currentPage) {
                        val clamped = pagerState.currentPage.coerceIn(0, selectedAssets.lastIndex)
                        focusedIndex = clamped
                        currentSinglePage = clamped
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    top = sheetPadding.calculateTopPadding(),
                                    bottom = bottomInset + 126.dp,
                                ),
                        ) { page ->
                            val asset = selectedAssets[page]
                            val initialAspect = if (asset.width > 0 && asset.height > 0) {
                                (asset.width.toFloat() / asset.height.toFloat()).coerceIn(0.2f, 5f)
                            } else 1f
                            var resolvedAspect by remember(asset.id) { mutableFloatStateOf(initialAspect) }

                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                val boxW = maxWidth
                                val boxH = maxHeight
                                val boxAspect = if (boxH.value > 0f) boxW.value / boxH.value else 1f
                                val fittedW = if (resolvedAspect >= boxAspect) boxW else boxH * resolvedAspect
                                val fittedH = if (resolvedAspect >= boxAspect) boxW / resolvedAspect else boxH

                                Box(modifier = Modifier.size(width = fittedW, height = fittedH)) {
                                    AsyncImage(
                                        model = rememberAssetFullRequest(asset, 1440),
                                        imageLoader = PhotoImageLoader.get(context),
                                        contentDescription = asset.filename,
                                        contentScale = ContentScale.Fit,
                                        onSuccess = { state ->
                                            val sz = state.painter.intrinsicSize
                                            if (sz.width > 1f && sz.height > 1f) {
                                                resolvedAspect = (sz.width / sz.height).coerceIn(0.2f, 5f)
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(10.dp)
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent)
                                            .border(2.dp, Color.White, CircleShape)
                                            .clickable { onToggleSelect(asset.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        SfIcon("checkmark", "取消选择", size = 14.dp, tint = Color.White)
                                    }
                                }
                            }
                        }

                        if (selectedAssets.size > 1) {
                            PhotoFilmstripScrubber(
                                assets = selectedAssets,
                                currentPage = pagerState.currentPage.coerceIn(0, selectedAssets.lastIndex),
                                onScrubToPage = { idx ->
                                    if (idx != pagerState.currentPage) {
                                        scope.launch { pagerState.scrollToPage(idx) }
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(bottom = bottomInset + 74.dp),
                            )
                        }
                    }
                }
            }

            // Floating transparent Liquid Glass button — zero gray slab underneath.
            GlasmioButton(
                onClick = {
                    onClearAll()
                    onDismiss()
                },
                size = GlasmioButtonSize.Large,
                style = GlassSurfaceStyle.Navigation,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInset + 16.dp),
            ) {
                Text(
                    text = "取消全选",
                    style = IosTypography.body,
                    fontWeight = FontWeight.Medium,
                    color = colors.content,
                )
            }
        }
    }
}
