package com.moss.photos.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.moss.photos.data.LibraryFilter
import com.moss.photos.data.PhotoAlbumModel
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.PhotoSource
import com.moss.photos.data.SortOrder
import com.moss.photos.data.rememberAssetFullRequest
import com.moss.photos.data.rememberAssetThumbRequest
import com.moss.photos.theme.PhotosPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionGroup
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioMenuSeparator
import kotlinx.coroutines.launch

@Composable
fun AlbumDetailScreen(
    title: String,
    album: PhotoAlbumModel?,
    assets: List<PhotoAsset>,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onBack: () -> Unit,
    onToggleSelectionMode: (Boolean) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSetSelectedIds: (Set<String>) -> Unit,
    onSelectAll: (List<String>) -> Unit,
    onOpenViewer: (List<PhotoAsset>, Int, Rect?, Int) -> Unit,
    onStartSlideshow: (List<PhotoAsset>) -> Unit,
    onAddPhotos: () -> Unit,
    onDeleteAlbum: (() -> Unit)?,
    onShareSelected: () -> Unit,
    onShowSelectedSheet: () -> Unit,
    onDeleteSelected: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val canvasBg = if (colors.isDark) PhotosPalette.DarkCanvas else PhotosPalette.LightCanvas
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var columns by remember { mutableIntStateOf(3) }
    val morphState = rememberPhotoGridPinchMorphState()
    var sortOrder by remember { mutableStateOf(SortOrder.DATE_TAKEN) }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var showScreenshots by remember { mutableStateOf(true) }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var gridMenuExpanded by remember { mutableStateOf(false) }
    val gridMenuAnchor = rememberGlasmioMenuAnchorState()
    val haptics = LocalHapticFeedback.current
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

    val displayed = remember(assets, filter, sortOrder, showScreenshots) {
        val base = assets.filter { asset ->
            if (!showScreenshots && asset.isScreenshot && filter != LibraryFilter.SCREENSHOTS) return@filter false
            when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.FAVORITES -> asset.isFavorite
                LibraryFilter.LIVE_PHOTOS -> asset.isLive
                LibraryFilter.VIDEOS -> asset.isVideo
                LibraryFilter.SCREENSHOTS -> asset.isScreenshot
                LibraryFilter.ICLOUD_ONLY -> asset.source == PhotoSource.ICLOUD
                LibraryFilter.LOCAL_ONLY -> asset.source == PhotoSource.LOCAL
            }
        }
        when (sortOrder) {
            SortOrder.DATE_TAKEN -> base.sortedByDescending { it.takenAtSec }
            SortOrder.DATE_ADDED -> base.sortedByDescending { it.addedAtSec }
        }
    }

    val isDense = columns >= 15
    val denseRowCount = remember(displayed.size, columns, isDense) {
        if (!isDense || displayed.isEmpty()) 0 else (displayed.size + columns - 1) / columns
    }
    val gridSpanCols = if (isDense) 1 else columns

    val windowWidthPx = LocalWindowInfo.current.containerSize.width.coerceAtLeast(720)
    val thumbPx = remember(windowWidthPx, columns) { gridThumbPxForColumns(windowWidthPx, columns) }
    val spacing = remember(columns) { gridSpacingForColumns(columns) }
    val heroAsset = displayed.firstOrNull() ?: album?.coverAsset
    val gridState = rememberLazyGridState()
    val topSoftEdgeProgress by remember(gridState) {
        derivedStateOf {
            if (gridState.firstVisibleItemIndex > 0) 1f
            else (gridState.firstVisibleItemScrollOffset / 120f).coerceIn(0f, 1f)
        }
    }

    val switchColumnsPreservingAnchor: (Int) -> Unit = { nextCols ->
        if (nextCols != columns) {
            val prevCols = columns
            val prevDense = prevCols >= 15
            val nextDense = nextCols >= 15
            val firstIdx = gridState.firstVisibleItemIndex
            columns = nextCols
            if (firstIdx > 0) {
                val anchorAssetIdx = if (prevDense) {
                    ((firstIdx - 1) * prevCols).coerceIn(0, (displayed.size - 1).coerceAtLeast(0))
                } else {
                    (firstIdx - 1).coerceIn(0, (displayed.size - 1).coerceAtLeast(0))
                }
                val targetItemIdx = 1 + (if (nextDense) anchorAssetIdx / nextCols else anchorAssetIdx)
                gridState.requestScrollToItem(targetItemIdx)
            }
        }
    }

    GridViewportPrefetchEffect(
        gridState = gridState,
        assets = displayed,
        columns = columns,
        thumbPx = thumbPx,
        headerItemCount = 1,
    )
    PhotoGridPinchMorphWarmup(
        state = morphState,
        assets = displayed,
    )

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .pinchGridMorphGesture(
                        state = morphState,
                        gridState = gridState,
                        assets = displayed,
                        currentColumns = columns,
                        headerItemCount = 1,
                        topPaddingDp = 0.dp,
                        bottomPaddingDp = navBarBottom + 104.dp,
                        headerHeightDp = 340.dp,
                        onCommitColumns = { columns = it },
                    )
                    .drawPinchGridMorphOverlay(
                        state = morphState,
                        assets = displayed,
                        canvasBg = canvasBg,
                    ),
            ) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(gridSpanCols),
                contentPadding = PaddingValues(bottom = navBarBottom + 104.dp),
                horizontalArrangement = Arrangement.spacedBy(if (isDense) 0.dp else spacing),
                verticalArrangement = Arrangement.spacedBy(spacing),
                modifier = Modifier
                    .fillMaxSize()
                    .dragSelectGrid(
                        enabled = selectionMode && !morphState.active,
                        gridState = gridState,
                        assets = displayed,
                        columns = columns,
                        headerItemCount = 1,
                        selectedIds = selectedIds,
                        onSetSelectedIds = onSetSelectedIds,
                    ),
            ) {
                item(key = "hero_header", span = { GridItemSpan(gridSpanCols) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .background(colors.elevatedBackground),
                    ) {
                        if (heroAsset != null) {
                            val heroReq = rememberAssetFullRequest(heroAsset, 1080)
                            AsyncImage(
                                model = heroReq,
                                imageLoader = PhotoImageLoader.get(context),
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                        ),
                                    ),
                            )
                            Box(
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(statusBarTop + 72.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent),
                                        ),
                                    ),
                            )
                        }

                        val titleColor = if (heroAsset != null) Color.White else colors.content
                        val subColor = if (heroAsset != null) Color.White.copy(alpha = 0.9f) else colors.secondaryContent

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = titleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    SfIcon(
                                        systemName = "photo.stack",
                                        contentDescription = null,
                                        size = 13.dp,
                                        tint = subColor,
                                    )
                                    Text(
                                        text = "${displayed.size}个项目",
                                        style = IosTypography.subheadline,
                                        color = subColor,
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlasmioMenu(
                                    expanded = gridMenuExpanded,
                                    onExpandedChange = { gridMenuExpanded = it },
                                    itemCount = PhotoGridZoomLevels.size,
                                    menuWidth = 228.dp,
                                    heightOverride = 240.dp,
                                    anchor = { open ->
                                        GlasmioIconButton(
                                            onClick = open,
                                            size = 44.dp,
                                            style = GlassSurfaceStyle.Navigation,
                                            sampleBackdrop = false,
                                        ) {
                                            SfIcon(
                                                systemName = gridColumnIcon(columns),
                                                contentDescription = "网格视图选项",
                                                size = 18.dp,
                                                tint = colors.content,
                                            )
                                        }
                                    },
                                ) { childBackdrop, close ->
                                    PhotoGridZoomLevels.forEach { cols ->
                                        val active = columns == cols
                                        GlasmioMenuItem(
                                            title = gridColumnLabel(cols),
                                            systemName = if (active) "checkmark" else null,
                                            showIconGutter = true,
                                            iconTint = colors.content,
                                            backdrop = childBackdrop,
                                            onClick = { switchColumnsPreservingAnchor(cols); close() },
                                            trailing = {
                                                SfIcon(gridColumnIcon(cols), null, size = 18.dp, tint = colors.content)
                                            },
                                        )
                                    }
                                }
                                GlasmioIconButton(
                                    onClick = { if (displayed.isNotEmpty()) onStartSlideshow(displayed) },
                                    enabled = displayed.isNotEmpty(),
                                    size = 44.dp,
                                    style = GlassSurfaceStyle.Navigation,
                                    sampleBackdrop = false,
                                ) {
                                    SfIcon(
                                        systemName = "play.fill",
                                        contentDescription = "幻灯片放映",
                                        size = 16.dp,
                                        tint = colors.content,
                                    )
                                }
                            }
                        }
                    }
                }

                val snapshotAssets = displayed
                val snapshotCols = columns
                val snapshotDenseRowCount = denseRowCount
                if (isDense) {
                    items(
                        count = snapshotDenseRowCount,
                        key = { rowIdx ->
                            val start = rowIdx * snapshotCols
                            val assetId = snapshotAssets.getOrNull(start)?.id ?: "row_$rowIdx"
                            "album_dense_${snapshotCols}_$assetId"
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
                            onTapAsset = { idx, asset, rect ->
                                if (selectionMode) {
                                    onToggleSelect(asset.id)
                                } else {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val densityVal = context.resources.displayMetrics.density
                                    animateZoomGridToAsset(
                                        scope = scope,
                                        context = context,
                                        state = morphState,
                                        gridState = gridState,
                                        assets = snapshotAssets,
                                        currentColumns = snapshotCols,
                                        targetColumns = 5,
                                        focalAssetIndex = idx,
                                        headerItemCount = 1,
                                        density = densityVal,
                                        topPaddingPx = 0f,
                                        bottomPaddingPx = (navBarBottom.value + 104f) * densityVal,
                                        headerHeightPx = 340f * densityVal,
                                        onCommitColumns = { columns = it },
                                    )
                                }
                            },
                            onLongPressAsset = { asset ->
                                if (!selectionMode) onToggleSelectionMode(true)
                                onToggleSelect(asset.id)
                            },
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

                item(key = "add_more_footer", span = { GridItemSpan(gridSpanCols) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        GlasmioButton(
                            onClick = onAddPhotos,
                            size = GlasmioButtonSize.Medium,
                            style = GlassSurfaceStyle.Navigation,
                            sampleBackdrop = false,
                        ) {
                            SfIcon("plus", "添加照片", size = 16.dp, tint = colors.content)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "添加照片",
                                style = IosTypography.subheadline,
                                fontWeight = FontWeight.Medium,
                                color = colors.content,
                            )
                        }
                    }
                }
            }
            }
        },
        overlayContent = {
            // Authentic Glasmio top progressive soft-edge blur mask (软遮罩)
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusBarTop + 66.dp + 32.dp)
                    .progressiveBlurBackdrop(
                        backdrop = LocalGlassBackdrop.current,
                        active = topSoftEdgeProgress > 0f,
                        alpha = { topSoftEdgeProgress },
                        maxRadius = 11.dp,
                    ),
            )

            // Floating Liquid Glass Top Bar — ALL controls strictly 44.dp tall!
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = statusBarTop + 8.dp, start = 16.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (selectionMode) {
                    GlasmioButton(
                        onClick = { onSelectAll(displayed.map { it.id }) },
                        style = GlassSurfaceStyle.Navigation,
                        modifier = Modifier.height(44.dp),
                    ) {
                        Text("全选", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.content)
                    }
                } else {
                    GlasmioIconButton(
                        onClick = onBack,
                        size = 44.dp,
                        style = GlassSurfaceStyle.Navigation,
                    ) {
                        SfIcon("chevron.left", "返回", size = 18.dp, tint = colors.content)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                        if (!selectionMode) {
                            GlasmioMenu(
                                expanded = filterMenuExpanded,
                                onExpandedChange = { filterMenuExpanded = it },
                                itemCount = 10,
                                heightOverride = FilterSortMenuHeight,
                                menuWidth = 250.dp,
                                anchor = { open ->
                                    GlasmioIconButton(onClick = open, size = 44.dp) {
                                        SfIcon(
                                            systemName = "line.3.horizontal.decrease",
                                            contentDescription = "筛选",
                                            size = 18.dp,
                                            tint = colors.content,
                                        )
                                    }
                                },
                            ) { childBackdrop, close ->
                                FilterSortMenuBody(
                                    sortOrder = sortOrder,
                                    filter = filter,
                                    showScreenshots = showScreenshots,
                                    childBackdrop = childBackdrop,
                                    onSortChange = { sortOrder = it },
                                    onFilterChange = { filter = it },
                                    onToggleScreenshots = { showScreenshots = !showScreenshots },
                                    onClose = close,
                                )
                            }
                        }

                        GlasmioMenu(
                            expanded = moreMenuExpanded,
                            onExpandedChange = { moreMenuExpanded = it },
                            itemCount = if (onDeleteAlbum != null) 5 else 4,
                            heightOverride = if (onDeleteAlbum != null) 232.dp else 176.dp,
                            menuWidth = 248.dp,
                            anchor = { open ->
                                GlasmioIconButton(onClick = open, size = 44.dp) {
                                    SfIcon("ellipsis", "相簿选项", size = 18.dp, tint = colors.content)
                                }
                            },
                        ) { childBackdrop, close ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.elevatedBackground),
                                ) {
                                    if (heroAsset != null) {
                                        AsyncImage(
                                            model = rememberAssetThumbRequest(heroAsset, 256),
                                            imageLoader = PhotoImageLoader.get(context),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = IosTypography.subheadline,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.content,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${displayed.size}个项目",
                                        style = IosTypography.caption,
                                        color = colors.secondaryContent,
                                    )
                                }
                            }
                            GlasmioMenuSeparator(horizontalInset = 12.dp)
                            GlasmioMenuItem(
                                title = "添加照片",
                                systemName = "plus",
                                backdrop = childBackdrop,
                                onClick = { close(); onAddPhotos() },
                            )
                            GlasmioMenuItem(
                                title = "开始播放幻灯片放映",
                                systemName = "play.rectangle",
                                backdrop = childBackdrop,
                                enabled = displayed.isNotEmpty(),
                                onClick = { close(); onStartSlideshow(displayed) },
                            )
                            if (onDeleteAlbum != null) {
                                GlasmioMenuSeparator(horizontalInset = 12.dp)
                                GlasmioMenuItem(
                                    title = "删除相簿",
                                    systemName = "trash",
                                    destructive = true,
                                    backdrop = childBackdrop,
                                    onClick = { close(); onDeleteAlbum() },
                                )
                            }
                        }
                    }

                    if (selectionMode) {
                        GlasmioIconButton(
                            onClick = { onToggleSelectionMode(false) },
                            size = 44.dp,
                            style = GlassSurfaceStyle.Navigation,
                        ) {
                            SfIcon("xmark", "退出选择", size = 18.dp, tint = colors.content)
                        }
                    } else {
                        GlasmioButton(
                            onClick = { onToggleSelectionMode(true) },
                            style = GlassSurfaceStyle.Navigation,
                            modifier = Modifier.height(44.dp),
                        ) {
                            Text("选择", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.content)
                        }
                    }
                }
            }

            // Zoom tier feedback pill during pinch or grid switch
            AnimatedVisibility(
                visible = showZoomPill && displayed.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusBarTop + 68.dp),
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(999.dp),
                    style = GlassSurfaceStyle.Navigation,
                    modifier = Modifier.height(30.dp),
                ) {
                    Text(
                        text = gridColumnShortLabel(liveCols),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.content,
                        modifier = Modifier.padding(horizontal = 12.dp),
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
                SelectionBottomBar(
                    selectedCount = selectedIds.size,
                    onShare = onShareSelected,
                    onShowSelected = onShowSelectedSheet,
                    onDelete = onDeleteSelected,
                )
            }
        },
    )
}
