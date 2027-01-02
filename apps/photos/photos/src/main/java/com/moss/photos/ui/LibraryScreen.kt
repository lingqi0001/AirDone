package com.moss.photos.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moss.photos.data.LibraryFilter
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.PhotoSource
import com.moss.photos.data.PhotosUiState
import com.moss.photos.data.SortOrder
import com.moss.photos.data.UploadDestination
import com.moss.photos.theme.PhotosPalette
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize

@Composable
fun LibraryScreen(
    uiState: PhotosUiState,
    backdrop: LayerBackdrop,
    columns: Int,
    onColumnsChange: (Int) -> Unit,
    onBindColumnSwitcher: ((Int) -> Unit) -> Unit,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onToggleSelectionMode: (Boolean) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSetSelectedIds: (Set<String>) -> Unit,
    onOpenViewer: (List<PhotoAsset>, Int, Rect?, Int) -> Unit,
    onOpenUploadPicker: (UploadDestination?) -> Unit,
    onOpenAccountSheet: () -> Unit,
    onRequestLocalPermission: () -> Unit,
    onShareSelected: () -> Unit,
    onShowSelectedSheet: () -> Unit,
    onDeleteSelected: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val canvasBg = if (colors.isDark) PhotosPalette.DarkCanvas else PhotosPalette.LightCanvas
    val overlayBackdrop = rememberCanvasBackdrop(canvasBg)
    // Use a dedicated inner LayerBackdrop scoped strictly to the grid so the top progressive
    // blur sibling never samples GlasmioNavigationScaffold's outer `backdrop` (self-cycle SIGSEGV).
    val gridBlurBackdrop = rememberLayerBackdrop()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val filteredAssets = remember(
        uiState.allAssets,
        uiState.filter,
        uiState.sortOrder,
        uiState.showScreenshotsInLibrary,
    ) {
        val base = uiState.allAssets.filter { asset ->
            if (!uiState.showScreenshotsInLibrary && asset.isScreenshot && uiState.filter != LibraryFilter.SCREENSHOTS) {
                return@filter false
            }
            when (uiState.filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.FAVORITES -> asset.isFavorite
                LibraryFilter.LIVE_PHOTOS -> asset.isLive
                LibraryFilter.VIDEOS -> asset.isVideo
                LibraryFilter.SCREENSHOTS -> asset.isScreenshot
                LibraryFilter.ICLOUD_ONLY -> asset.source == PhotoSource.ICLOUD
                LibraryFilter.LOCAL_ONLY -> asset.source == PhotoSource.LOCAL
            }
        }
        when (uiState.sortOrder) {
            SortOrder.DATE_TAKEN -> base.sortedByDescending { it.takenAtSec }
            SortOrder.DATE_ADDED -> base.sortedByDescending { it.addedAtSec }
        }
    }

    val isDense = columns >= 15
    val denseRowCount = remember(filteredAssets.size, columns, isDense) {
        if (!isDense || filteredAssets.isEmpty()) 0 else (filteredAssets.size + columns - 1) / columns
    }

    val gridState = rememberLazyGridState()
    val windowWidthPx = LocalWindowInfo.current.containerSize.width.coerceAtLeast(720)
    val thumbPx = remember(windowWidthPx, columns) { gridThumbPxForColumns(windowWidthPx, columns) }
    val spacing = remember(columns) { gridSpacingForColumns(columns) }
    val morphState = rememberPhotoGridPinchMorphState()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val densityObj = LocalDensity.current

    val activeDownloads by PhotoImageLoader.activeCloudDownloads.collectAsState()
    val failedDownloads by PhotoImageLoader.failedCloudDownloads.collectAsState()
    val prefetchInFlight by PhotoImageLoader.prefetchInFlight.collectAsState()
    val lastCloudError by PhotoImageLoader.lastCloudError.collectAsState()

    var showZoomPill by remember { mutableStateOf(false) }
    var lastHapticCols by remember { mutableStateOf(columns) }
    val liveCols = if (morphState.active) {
        PhotoGridZoomLevels[morphState.zoomPos.roundToInt().coerceIn(0, PhotoGridZoomLevels.lastIndex)]
    } else {
        columns
    }
    LaunchedEffect(morphState.active, liveCols) {
        if (morphState.active) {
            showZoomPill = true
            if (liveCols != lastHapticCols) {
                lastHapticCols = liveCols
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } else if (showZoomPill) {
            delay(1100L)
            showZoomPill = false
        }
    }
    LaunchedEffect(columns) {
        if (columns != lastHapticCols) {
            lastHapticCols = columns
            showZoomPill = true
            delay(1100L)
            if (!morphState.active) showZoomPill = false
        }
    }

    val switchColumnsPreservingAnchor: (Int) -> Unit = { nextCols ->
        if (nextCols != columns) {
            val prevCols = columns
            val prevDense = prevCols >= 15
            val nextDense = nextCols >= 15
            val anchorAssetIdx = if (prevDense) {
                (gridState.firstVisibleItemIndex * prevCols).coerceIn(0, (filteredAssets.size - 1).coerceAtLeast(0))
            } else {
                gridState.firstVisibleItemIndex.coerceIn(0, (filteredAssets.size - 1).coerceAtLeast(0))
            }
            onColumnsChange(nextCols)
            val targetItemIdx = if (nextDense) anchorAssetIdx / nextCols else anchorAssetIdx
            gridState.requestScrollToItem(targetItemIdx)
        }
    }

    val gridTopPadding = statusBarTop + 78.dp
    val gridBottomPadding = navBarBottom + 104.dp
    val gridTopPaddingPx = with(densityObj) { gridTopPadding.toPx() }
    val gridBottomPaddingPx = with(densityObj) { gridBottomPadding.toPx() }

    val zoomToAsset: (Int, Int) -> Unit = { nextCols, assetIdx ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        animateZoomGridToAsset(
            scope = scope,
            context = context,
            state = morphState,
            gridState = gridState,
            assets = filteredAssets,
            currentColumns = columns,
            targetColumns = nextCols,
            focalAssetIndex = assetIdx,
            headerItemCount = 0,
            density = densityObj.density,
            topPaddingPx = gridTopPaddingPx,
            bottomPaddingPx = gridBottomPaddingPx,
            onCommitColumns = onColumnsChange,
        )
    }

    SideEffect {
        onBindColumnSwitcher(switchColumnsPreservingAnchor)
    }

    val showTopBlur by remember(gridState) {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
        }
    }
    val topSoftEdgeProgress by remember(gridState) {
        derivedStateOf {
            if (gridState.firstVisibleItemIndex > 0) 1f
            else (gridState.firstVisibleItemScrollOffset / 48f).coerceIn(0f, 1f)
        }
    }

    GridViewportPrefetchEffect(
        gridState = gridState,
        assets = filteredAssets,
        columns = columns,
        thumbPx = thumbPx,
        headerItemCount = 0,
    )
    PhotoGridPinchMorphWarmup(
        state = morphState,
        assets = filteredAssets,
    )

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(canvasBg)
                .pinchGridMorphGesture(
                    state = morphState,
                    gridState = gridState,
                    assets = filteredAssets,
                    currentColumns = columns,
                    headerItemCount = 0,
                    topPaddingDp = gridTopPadding,
                    bottomPaddingDp = gridBottomPadding,
                    onCommitColumns = onColumnsChange,
                )
                .drawPinchGridMorphOverlay(
                    state = morphState,
                    assets = filteredAssets,
                    canvasBg = canvasBg,
                ),
        ) {
            if (filteredAssets.isNotEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (isDense) 1 else columns),
                    state = gridState,
                    contentPadding = PaddingValues(
                        top = gridTopPadding,
                        bottom = gridBottomPadding,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(if (isDense) 0.dp else spacing),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                    modifier = Modifier
                        .fillMaxSize()
                        .conditionalLayerBackdrop(
                            backdrop = gridBlurBackdrop,
                            captureEnabled = showTopBlur && !morphState.active,
                            maxCaptureHeight = statusBarTop + 74.dp + 32.dp,
                        )
                        .trackBackdropPosition(gridBlurBackdrop)
                        .scrollEdgeContentFade(
                            progress = { if (morphState.active) 0f else topSoftEdgeProgress },
                            headerHeight = statusBarTop + 74.dp,
                            headerTop = statusBarTop,
                            solidBackgroundColor = canvasBg,
                        )
                        .dragSelectGrid(
                            enabled = selectionMode && !morphState.active,
                            gridState = gridState,
                            assets = filteredAssets,
                            columns = columns,
                            headerItemCount = 0,
                            selectedIds = selectedIds,
                            onSetSelectedIds = onSetSelectedIds,
                        ),
                ) {
                    val snapshotAssets = filteredAssets
                    val snapshotCols = columns
                    val snapshotDenseRowCount = denseRowCount
                    if (isDense) {
                        val denseSpacingPx = with(densityObj) { spacing.toPx() }
                        val denseCellSizePx = ((windowWidthPx - denseSpacingPx * (snapshotCols - 1)).coerceAtLeast(1f)) / snapshotCols
                        val denseRowHeightDp = with(densityObj) { denseCellSizePx.toDp() }
                        val densePlaceholderColor = if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFE5E5EA)
                        items(
                            count = snapshotDenseRowCount,
                            key = { rowIdx ->
                                val start = rowIdx * snapshotCols
                                val assetId = snapshotAssets.getOrNull(start)?.id ?: "row_$rowIdx"
                                "dense_${snapshotCols}_$assetId"
                            },
                            span = { GridItemSpan(1) },
                        ) { rowIdx ->
                            val start = rowIdx * snapshotCols
                            if (start >= snapshotAssets.size) return@items
                            val end = minOf(start + snapshotCols, snapshotAssets.size)
                            val rowAssets = remember(snapshotAssets, start, end) {
                                snapshotAssets.subList(start, end)
                            }
                            DensePhotoRow(
                                rowAssets = rowAssets,
                                rowStartIndex = start,
                                columns = snapshotCols,
                                spacing = spacing,
                                selectionMode = selectionMode,
                                selectedIds = selectedIds,
                                onTapAsset = { idx, asset, _ ->
                                    if (selectionMode) {
                                        onToggleSelect(asset.id)
                                    } else {
                                        // Match iOS Photos: tapping in zoomed-out 30/15-column views
                                        // zooms straight into 5-column browsing anchored on that photo
                                        // instead of jumping abruptly into the full-screen viewer.
                                        zoomToAsset(5, idx)
                                    }
                                },
                                onLongPressAsset = { asset ->
                                    if (!selectionMode) onToggleSelectionMode(true)
                                    onToggleSelect(asset.id)
                                },
                                precomputedCellSizePx = denseCellSizePx,
                                precomputedSpacingPx = denseSpacingPx,
                                precomputedRowHeightDp = denseRowHeightDp,
                                precomputedPlaceholderColor = densePlaceholderColor,
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = snapshotAssets,
                            key = { _, item -> item.id },
                        ) { index, asset ->
                            val cellAspect = if (snapshotCols == 1 && asset.width > 0 && asset.height > 0) {
                                (asset.width.toFloat() / asset.height.toFloat()).coerceIn(0.6f, 1.8f)
                            } else {
                                1f
                            }
                            PhotoThumbnailCell(
                                asset = asset,
                                thumbPx = thumbPx,
                                selectionMode = selectionMode,
                                selected = asset.id in selectedIds,
                                dense = false,
                                aspectRatio = cellAspect,
                                onClick = {},
                                onClickWithBounds = { rect ->
                                    if (selectionMode) {
                                        onToggleSelect(asset.id)
                                    } else {
                                        onOpenViewer(snapshotAssets, index, rect, thumbPx)
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode) onToggleSelectionMode(true)
                                    onToggleSelect(asset.id)
                                },
                            )
                        }
                    }
                }
            }

        }

        // Authentic Glasmio top progressive soft-edge blur mask (软遮罩).
        // Detach AND hide while pinch/zoom morph is active so no frozen old thumbnail strip lingers.
        if (showTopBlur && !morphState.active) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusBarTop + 74.dp + 32.dp)
                    .progressiveBlurBackdrop(
                        backdrop = gridBlurBackdrop,
                        active = true,
                        alpha = { topSoftEdgeProgress },
                        maxRadius = 11.dp,
                    ),
            )
        }

        // Empty state
        if (filteredAssets.isEmpty()) {
            GlasmioBackdropProvider(overlayBackdrop) {
                LibraryEmptyState(
                    hasLocalPermission = uiState.hasLocalPermission,
                    hasICloudSession = uiState.hasICloudSession,
                    isSyncing = uiState.isSyncing,
                    onRequestLocalPermission = onRequestLocalPermission,
                    onOpenAccountSheet = onOpenAccountSheet,
                    onOpenUploadPicker = { onOpenUploadPicker(null) },
                )
            }
        }

        // Isolated year indicator overlay so scrolling never recomposes LibraryScreen / LazyVerticalGrid
        if (filteredAssets.size > 15) {
            VisibleYearsOverlay(
                gridState = gridState,
                assets = filteredAssets,
                columns = columns,
                isDense = isDense,
                overlayBackdrop = overlayBackdrop,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = statusBarTop + 76.dp, start = 12.dp),
            )
        }

        // Zoom tier feedback pill during pinch or manual column switch
        AnimatedVisibility(
            visible = showZoomPill && filteredAssets.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = statusBarTop + 74.dp),
        ) {
            GlasmioBackdropProvider(overlayBackdrop) {
                GlassSurface(
                    shape = RoundedCornerShape(999.dp),
                    style = GlassSurfaceStyle.Navigation,
                    modifier = Modifier.height(30.dp),
                ) {
                    Text(
                        text = gridColumnShortLabel(liveCols),
                        style = TextStyle(
                            fontSize = 13.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.content,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }

        // Left page title aligned with GlasmioNavigationScaffold's shared top-right toolbar
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = statusBarTop + 9.dp, start = 16.dp),
        ) {
            Text(
                text = "图库",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = colors.content,
            )
            val statusSubtext = when {
                uiState.isSyncing -> uiState.syncStatusText ?: "正在同步 iCloud…"
                activeDownloads > 0 -> "正在从 iCloud 下载 ($activeDownloads)…"
                prefetchInFlight -> "正在连接 iCloud 获取直链…"
                !lastCloudError.isNullOrBlank() -> "iCloud 下载异常"
                failedDownloads > 0 -> "$failedDownloads 张下载失败"
                else -> null
            }
            if (statusSubtext != null) {
                Text(
                    text = statusSubtext,
                    style = IosTypography.caption,
                    color = if (!lastCloudError.isNullOrBlank() || failedDownloads > 0) {
                        PhotosPalette.DestructiveRed
                    } else {
                        colors.secondaryContent
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = selectionMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navBarBottom + 16.dp),
        ) {
            GlasmioBackdropProvider(overlayBackdrop) {
                SelectionBottomBar(
                    selectedCount = selectedIds.size,
                    onShare = onShareSelected,
                    onShowSelected = onShowSelectedSheet,
                    onDelete = onDeleteSelected,
                )
            }
        }
    }
}

@Composable
private fun VisibleYearsOverlay(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    assets: List<PhotoAsset>,
    columns: Int,
    isDense: Boolean,
    overlayBackdrop: io.github.neoruaa.glasmio.glass.render.Backdrop,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val visibleYears by remember(assets, gridState, columns, isDense) {
        derivedStateOf {
            if (assets.isEmpty() || gridState.firstVisibleItemIndex <= 0) emptyList()
            else {
                val firstAssetIdx = if (isDense) {
                    (gridState.firstVisibleItemIndex * columns).coerceIn(0, assets.lastIndex)
                } else {
                    gridState.firstVisibleItemIndex.coerceIn(0, assets.lastIndex)
                }
                val endIdx = (firstAssetIdx + minOf(columns * 3, 24)).coerceAtMost(assets.lastIndex)
                val years = LinkedHashSet<Int>(2)
                for (i in firstAssetIdx..endIdx) {
                    years += PhotoFormatters.yearOf(assets[i].takenAtSec)
                    if (years.size >= 2) break
                }
                years.toList()
            }
        }
    }
    if (visibleYears.isEmpty()) return
    GlasmioBackdropProvider(overlayBackdrop) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            visibleYears.forEach { year ->
                GlassSurface(
                    shape = RoundedCornerShape(10.dp),
                    style = GlassSurfaceStyle.Navigation,
                    modifier = Modifier.height(26.dp),
                ) {
                    Text(
                        text = "${year}年",
                        style = TextStyle(
                            fontSize = 13.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryEmptyState(
    hasLocalPermission: Boolean,
    hasICloudSession: Boolean,
    isSyncing: Boolean,
    onRequestLocalPermission: () -> Unit,
    onOpenAccountSheet: () -> Unit,
    onOpenUploadPicker: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SfIcon(
                systemName = "photo.on.rectangle.angled",
                contentDescription = null,
                size = 56.dp,
                tint = colors.accent,
            )
            Text(
                text = if (isSyncing) "正在同步 iCloud 图库…" else "还没有照片",
                style = IosTypography.title2,
                fontWeight = FontWeight.Bold,
                color = colors.content,
            )
            Text(
                text = "支持导入本机相册，或登录 Apple ID 同步 iCloud 照片图库。",
                style = IosTypography.subheadline,
                color = colors.secondaryContent,
            )
            Spacer(Modifier.height(4.dp))
            if (!hasLocalPermission) {
                PhotosTerracottaButton(
                    text = "读取本机相册",
                    onClick = onRequestLocalPermission,
                )
            } else {
                PhotosTerracottaButton(
                    text = "上传或导入照片",
                    onClick = onOpenUploadPicker,
                )
            }
            if (!hasICloudSession) {
                GlasmioButton(
                    onClick = onOpenAccountSheet,
                    size = GlasmioButtonSize.Large,
                    style = GlassSurfaceStyle.Navigation,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AppleICloudIcon(size = 20.dp, cornerRadius = 5.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("登录 iCloud 照片", color = colors.content, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
