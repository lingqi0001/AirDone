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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.rememberAssetFullRequest
import com.moss.photos.data.rememberAssetThumbRequest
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = sheetPadding.calculateTopPadding(),
                    bottom = sheetPadding.calculateBottomPadding() + 12.dp,
                ),
        ) {
            AnimatedContent(
                targetState = singleMode,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "selectedReviewMode",
            ) { isSingle ->
                if (!isSingle) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(vertical = 2.dp),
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
                                    singleMode = true
                                },
                                onLongClick = { onToggleSelect(asset.id) },
                            )
                        }
                    }
                } else {
                    val pagerState = rememberPagerState(initialPage = safeIndex) { selectedAssets.size }
                    focusedIndex = pagerState.currentPage.coerceIn(0, selectedAssets.lastIndex)

                    Column(Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) { page ->
                            val asset = selectedAssets[page]
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = rememberAssetFullRequest(asset, 1440),
                                    imageLoader = PhotoImageLoader.get(context),
                                    contentDescription = asset.filename,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(16.dp)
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

                        val stripShape = ContinuousRoundedRectangle(5.dp)
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                        ) {
                            itemsIndexed(selectedAssets, key = { _, it -> "strip:${it.id}" }) { idx, asset ->
                                val active = idx == pagerState.currentPage
                                AsyncImage(
                                    model = rememberAssetThumbRequest(asset, 256),
                                    imageLoader = PhotoImageLoader.get(context),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = if (active) 44.dp else 32.dp, height = 44.dp)
                                        .clip(stripShape)
                                        .border(
                                            width = if (active) 2.dp else 0.dp,
                                            color = if (active) colors.accent else Color.Transparent,
                                            shape = stripShape,
                                        )
                                        .clickable {
                                            scope.launch { pagerState.animateScrollToPage(idx) }
                                        },
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlasmioButton(
                    onClick = {
                        onClearAll()
                        onDismiss()
                    },
                    size = GlasmioButtonSize.Large,
                    style = GlassSurfaceStyle.Navigation,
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
}
