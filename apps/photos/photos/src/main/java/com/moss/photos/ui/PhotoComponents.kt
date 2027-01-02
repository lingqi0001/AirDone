package com.moss.photos.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.photos.data.GridThumbPool
import com.moss.photos.data.LibraryFilter
import com.moss.photos.data.MicroThumbCache
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.PhotoSource
import com.moss.photos.data.SortOrder
import com.moss.photos.data.buildAssetThumbRequest
import com.moss.photos.data.rememberAssetThumbRequest
import uniffi.quince_mobile.PSize
import com.moss.photos.theme.PhotosPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioMenuSeparator
import io.github.neoruaa.glasmio.ui.glasmioMenuDragTarget
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Authentic iOS Photos pinch-to-zoom column tiers: 1, 3, 5, 15, 30 columns per row. */
val PhotoGridZoomLevels: List<Int> = listOf(1, 3, 5, 15, 30)

fun gridColumnLabel(cols: Int): String = when (cols) {
    1 -> "1 列 · 大图"
    3 -> "3 列 · 标准"
    5 -> "5 列 · 紧凑"
    15 -> "15 列 · 月"
    30 -> "30 列 · 年"
    else -> "$cols 列"
}

fun gridColumnShortLabel(cols: Int): String = when (cols) {
    1 -> "大图 · 1 列"
    3 -> "标准 · 3 列"
    5 -> "紧凑 · 5 列"
    15 -> "月视图 · 15 列"
    30 -> "年视图 · 30 列"
    else -> "$cols 列"
}

fun gridColumnIcon(cols: Int): String = when (cols) {
    1 -> "rectangle.grid.1x2"
    3 -> "square.grid.2x2"
    5 -> "square.grid.3x3"
    else -> "square.grid.3x3"
}

fun stepGridZoomColumns(current: Int, zoomIn: Boolean): Int {
    val idx = PhotoGridZoomLevels.indexOf(current).let { if (it >= 0) it else 2 }
    val nextIdx = if (zoomIn) (idx - 1).coerceAtLeast(0) else (idx + 1).coerceAtMost(PhotoGridZoomLevels.lastIndex)
    return PhotoGridZoomLevels[nextIdx]
}

fun gridThumbPxForColumns(windowWidthPx: Int, columns: Int): Int = when (columns) {
    1 -> windowWidthPx.coerceIn(720, 1080)
    3 -> 256
    5 -> 256
    15 -> 72
    else -> 72
}

fun gridSpacingForColumns(columns: Int): Dp = when {
    columns >= 30 -> 0.dp
    columns >= 15 -> 0.5.dp
    columns >= 5 -> 1.5.dp
    columns >= 3 -> 2.dp
    else -> 4.dp
}

/**
 * Viewport-aware bidirectional prefetching & background disk/RAM warm-up for photo grids.
 *
 * - In dense mode (15/30 columns): continuously prefetches +25 rows ahead in the active scroll direction
 *   (up to 750 micro-thumbnails ahead) and -8 rows behind into `MicroThumbCache` RAM + raw RGB_565 disk cache.
 * - In standard mode (1/3/5 columns): enqueues Coil thumbnail requests for +6 rows ahead of the viewport.
 * - Background warm-up gently populates the raw RGB_565 micro-thumbnail cache for the library so
 *   scrolling 10,000+ photos at 30 columns never hits blank white/gray screens.
 */
@Composable
fun GridViewportPrefetchEffect(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    assets: List<PhotoAsset>,
    columns: Int,
    thumbPx: Int,
    headerItemCount: Int = 0,
) {
    val context = LocalContext.current
    val isDense = columns >= 15

    // 1. Scroll-direction-aware viewport lookahead prefetcher (strictly zero disk/hash I/O on Main thread).
    LaunchedEffect(gridState, assets, columns, thumbPx, headerItemCount) {
        if (assets.isEmpty()) return@LaunchedEffect
        var lastFirst = -1
        snapshotFlow {
            val info = gridState.layoutInfo
            val visible = info.visibleItemsInfo
            val first = (visible.firstOrNull()?.index ?: gridState.firstVisibleItemIndex) - headerItemCount
            val last = (visible.lastOrNull()?.index ?: first) - headerItemCount
            first.coerceAtLeast(0) to last.coerceAtLeast(0)
        }.collectLatest { (firstItem, lastItem) ->
            val scrollingUp = lastFirst >= 0 && firstItem < lastFirst
            lastFirst = firstItem

            if (isDense) {
                val visibleStart = (firstItem * columns).coerceIn(0, assets.lastIndex)
                val visibleEnd = ((lastItem + 1) * columns - 1).coerceIn(visibleStart, assets.lastIndex)
                val aheadCount = columns * 5
                val behindCount = columns * 2
                val rangeStart = (if (scrollingUp) visibleStart - aheadCount else visibleStart - behindCount).coerceIn(0, assets.lastIndex)
                val rangeEnd = (if (scrollingUp) visibleEnd + behindCount else visibleEnd + aheadCount).coerceIn(rangeStart, assets.lastIndex)
                withContext(Dispatchers.IO) {
                    val cloudIds = ArrayList<String>(rangeEnd - rangeStart + 1)
                    // Visible viewport first so CloudKit resolves on-screen tiles before lookahead.
                    for (i in visibleStart..visibleEnd) {
                        val a = assets[i]
                        if (a.source == PhotoSource.ICLOUD && !PhotoImageLoader.isKnownCachedInMemory(a.rawId, PSize.THUMB)) {
                            cloudIds.add(a.rawId)
                        }
                    }
                    for (i in rangeStart..rangeEnd) {
                        if (i in visibleStart..visibleEnd) continue
                        val a = assets[i]
                        if (a.source == PhotoSource.ICLOUD && !PhotoImageLoader.isKnownCachedInMemory(a.rawId, PSize.THUMB)) {
                            cloudIds.add(a.rawId)
                        }
                    }
                    if (cloudIds.isNotEmpty()) {
                        PhotoImageLoader.schedulePrefetchCloudLinks(context, cloudIds)
                    }
                }
                // Visible rows are already loaded by DensePhotoRow's batched IO strip loader;
                // only prefetch lookahead rows gently here to avoid triple-submitting tiles.
                MicroThumbCache.prefetchRange(context, assets, rangeStart, rangeEnd, lowPriority = true)
            } else {
                val aheadCount = columns * 4
                val startIdx = if (scrollingUp) (firstItem - aheadCount).coerceAtLeast(0) else (lastItem + 1).coerceAtLeast(0)
                val endIdx = if (scrollingUp) (firstItem - 1).coerceAtLeast(0) else (lastItem + aheadCount).coerceAtMost(assets.lastIndex)
                val linkLo = minOf(firstItem.coerceIn(0, assets.lastIndex), startIdx.coerceIn(0, assets.lastIndex))
                val linkHi = maxOf(lastItem.coerceIn(0, assets.lastIndex), endIdx.coerceIn(0, assets.lastIndex))
                withContext(Dispatchers.IO) {
                    val visLo = firstItem.coerceIn(0, assets.lastIndex)
                    val visHi = lastItem.coerceIn(visLo, assets.lastIndex)
                    val cloudIds = ArrayList<String>(linkHi - linkLo + 1)
                    for (i in visLo..visHi) {
                        val a = assets[i]
                        if (a.source == PhotoSource.ICLOUD && !PhotoImageLoader.isKnownCachedInMemory(a.rawId, PSize.THUMB)) {
                            cloudIds.add(a.rawId)
                        }
                    }
                    for (i in linkLo..linkHi) {
                        if (i in visLo..visHi) continue
                        val a = assets[i]
                        if (a.source == PhotoSource.ICLOUD && !PhotoImageLoader.isKnownCachedInMemory(a.rawId, PSize.THUMB)) {
                            cloudIds.add(a.rawId)
                        }
                    }
                    if (cloudIds.isNotEmpty()) {
                        PhotoImageLoader.schedulePrefetchCloudLinks(context, cloudIds)
                    }
                    val loader = PhotoImageLoader.get(context)
                    if (startIdx <= endIdx && startIdx in assets.indices) {
                        for (i in startIdx..endIdx.coerceAtMost(assets.lastIndex)) {
                            loader.enqueue(buildAssetThumbRequest(context, assets[i], thumbPx))
                        }
                    }
                }
            }
        }
    }

    // 2. Gentle background micro-thumbnail warm-up (persisted as 4.5 KB raw RGB_565 on disk).
    //    Runs strictly on Dispatchers.IO and pauses whenever the grid is scrolling so MediaStore
    //    Binder IPC never fights visible row decoding.
    LaunchedEffect(assets, gridState) {
        if (assets.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.delay(700L)
        val warmable = withContext(Dispatchers.IO) {
            assets.asSequence()
                .filter { it.source == PhotoSource.LOCAL || PhotoImageLoader.hasCachedFile(context, it.rawId, PSize.THUMB) }
                .take(3600)
                .toList()
        }
        val chunkSize = 24
        var idx = 0
        while (idx < warmable.size) {
            while (gridState.isScrollInProgress) {
                kotlinx.coroutines.delay(140L)
            }
            val end = (idx + chunkSize - 1).coerceAtMost(warmable.lastIndex)
            MicroThumbCache.prefetchRange(context, warmable, idx, end, lowPriority = true)
            idx += chunkSize
            kotlinx.coroutines.delay(60L)
        }
    }
}

/**
 * Authentic iOS Photos slide-to-multi-select gesture for LazyVerticalGrid when `selectionMode` is active.
 * - Horizontal-biased drag starts contiguous range selection immediately without blocking normal vertical scroll.
 * - Once engaged, dragging in any direction (including vertically across rows) continuously selects or deselects
 *   every item between the start tile and the current tile.
 * - Supports both standard grids (1/3/5 columns) and dense Canvas rows (15/30 columns), plus optional leading header items.
 */
fun Modifier.dragSelectGrid(
    enabled: Boolean,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    assets: List<PhotoAsset>,
    columns: Int,
    headerItemCount: Int,
    selectedIds: Set<String>,
    onSetSelectedIds: (Set<String>) -> Unit,
): Modifier = composed {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestAssets by rememberUpdatedState(assets)
    val latestColumns by rememberUpdatedState(columns)
    val latestSelected by rememberUpdatedState(selectedIds)
    val latestOnSetSelected by rememberUpdatedState(onSetSelectedIds)
    val density = LocalDensity.current.density
    val haptics = LocalHapticFeedback.current

    pointerInput(gridState, headerItemCount, density) {
        val gapTolPx = 6f * density
        val edgeZonePx = 56f * density
        val maxAutoScrollPxPerSec = 920f * density
        val topMinZonePx = 88f * density

        fun resolveIndex(info: LazyGridItemInfo, px: Float, cols: Int, listSize: Int): Int? {
            val rawIdx = info.index - headerItemCount
            if (rawIdx < 0) return null
            return if (cols >= 15) {
                val width = info.size.width.toFloat().coerceAtLeast(1f)
                val col = (((px - info.offset.x) / width) * cols).toInt().coerceIn(0, cols - 1)
                (rawIdx * cols + col).takeIf { it in 0 until listSize }
            } else {
                rawIdx.takeIf { it in 0 until listSize }
            }
        }

        fun assetIndexAt(pos: Offset, allowRowBandClamp: Boolean): Int? {
            val list = latestAssets
            if (list.isEmpty()) return null
            val cols = latestColumns
            val layoutInfo = gridState.layoutInfo
            // LazyGridItemInfo.offset.y is relative to viewportStartOffset (-beforeContentPadding),
            // NOT the top edge of LazyVerticalGrid. Add beforeContentPadding to match pointer coords.
            val padTop = layoutInfo.beforeContentPadding.toFloat()
            val visible = layoutInfo.visibleItemsInfo.filter { it.index >= headerItemCount }
            if (visible.isEmpty()) return null

            // 1. Exact tile bounds hit-test
            val exact = visible.firstOrNull { info ->
                val top = info.offset.y.toFloat() + padTop
                val bottom = top + info.size.height.toFloat()
                pos.x >= info.offset.x.toFloat() &&
                    pos.x <= info.offset.x.toFloat() + info.size.width.toFloat() &&
                    pos.y >= top &&
                    pos.y <= bottom
            }
            if (exact != null) return resolveIndex(exact, pos.x, cols, list.size)

            // 2. Small inter-tile spacing gap tolerance
            var bestGapItem: LazyGridItemInfo? = null
            var bestGapDist = Float.MAX_VALUE
            for (info in visible) {
                val left = info.offset.x.toFloat()
                val right = left + info.size.width.toFloat()
                val top = info.offset.y.toFloat() + padTop
                val bottom = top + info.size.height.toFloat()
                if (pos.x in (left - gapTolPx)..(right + gapTolPx) &&
                    pos.y in (top - gapTolPx)..(bottom + gapTolPx)
                ) {
                    val dx = ((left + right) * 0.5f) - pos.x
                    val dy = ((top + bottom) * 0.5f) - pos.y
                    val d2 = dx * dx + dy * dy
                    if (d2 < bestGapDist) {
                        bestGapDist = d2
                        bestGapItem = info
                    }
                }
            }
            if (bestGapItem != null) return resolveIndex(bestGapItem, pos.x, cols, list.size)

            // 3. When actively sweeping, clamp to the nearest tile on the same row band (or edge row)
            if (allowRowBandClamp) {
                val sameBand = visible.filter { info ->
                    val top = info.offset.y.toFloat() + padTop
                    val bottom = top + info.size.height.toFloat()
                    pos.y in (top - gapTolPx)..(bottom + gapTolPx)
                }
                val candidates = if (sameBand.isNotEmpty()) {
                    sameBand
                } else {
                    val nearestRowY = visible.minOf { info ->
                        val top = info.offset.y.toFloat() + padTop
                        val bottom = top + info.size.height.toFloat()
                        val cy = (top + bottom) * 0.5f
                        kotlin.math.abs(cy - pos.y)
                    }
                    visible.filter { info ->
                        val top = info.offset.y.toFloat() + padTop
                        val bottom = top + info.size.height.toFloat()
                        val cy = (top + bottom) * 0.5f
                        kotlin.math.abs(kotlin.math.abs(cy - pos.y) - nearestRowY) < 4f
                    }
                }
                val nearest = candidates.minByOrNull { info ->
                    val cx = info.offset.x.toFloat() + info.size.width.toFloat() * 0.5f
                    kotlin.math.abs(cx - pos.x)
                }
                if (nearest != null) return resolveIndex(nearest, pos.x, cols, list.size)
            }
            return null
        }

        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!latestEnabled) return@awaitEachGesture

                var dragEngaged = false
                var startAssetIdx = -1
                var lastAssetIdx = -1
                var selectTarget = true
                var baseSelection: Set<String> = emptySet()
                var lastPos = down.position
                var autoScrollJob: Job? = null
                var lastHapticMs = 0L
                val slopPx = viewConfiguration.touchSlop

                fun applyRange(curIdx: Int) {
                    val list = latestAssets
                    if (curIdx !in list.indices || startAssetIdx !in list.indices) return
                    val lo = minOf(startAssetIdx, curIdx)
                    val hi = maxOf(startAssetIdx, curIdx)
                    val rangeIds = HashSet<String>(hi - lo + 1)
                    for (i in lo..hi) {
                        rangeIds.add(list[i].id)
                    }
                    val nextSet = if (selectTarget) baseSelection + rangeIds else baseSelection - rangeIds
                    latestOnSetSelected(nextSet)
                }

                fun updateSelectionAt(pos: Offset) {
                    val curIdx = assetIndexAt(pos, allowRowBandClamp = true) ?: return
                    if (curIdx != lastAssetIdx) {
                        lastAssetIdx = curIdx
                        applyRange(curIdx)
                        val now = SystemClock.uptimeMillis()
                        if (latestColumns < 15 && now - lastHapticMs >= 32L) {
                            lastHapticMs = now
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }

                fun startAutoScrollLoop() {
                    if (autoScrollJob != null) return
                    autoScrollJob = launch {
                        var lastFrameNs = 0L
                        while (true) {
                            val deltaPx = withFrameNanos { frameNs ->
                                val dt = if (lastFrameNs == 0L) 0f else ((frameNs - lastFrameNs) / 1_000_000_000f).coerceAtMost(0.05f)
                                lastFrameNs = frameNs
                                if (!dragEngaged || dt <= 0f) return@withFrameNanos 0f
                                val info = gridState.layoutInfo
                                val topEdge = maxOf(info.beforeContentPadding.toFloat(), topMinZonePx - edgeZonePx) + edgeZonePx
                                val bottomEdge = (size.height.toFloat() - info.afterContentPadding.toFloat() - edgeZonePx)
                                    .coerceAtLeast(topEdge + 1f)
                                when {
                                    lastPos.y < topEdge -> {
                                        val t = ((topEdge - lastPos.y) / edgeZonePx).coerceIn(0f, 1.5f)
                                        -maxAutoScrollPxPerSec * t * dt
                                    }
                                    lastPos.y > bottomEdge -> {
                                        val t = ((lastPos.y - bottomEdge) / edgeZonePx).coerceIn(0f, 1.5f)
                                        maxAutoScrollPxPerSec * t * dt
                                    }
                                    else -> 0f
                                }
                            }
                            if (deltaPx != 0f) {
                                val consumed = gridState.scrollBy(deltaPx)
                                if (consumed != 0f) {
                                    updateSelectionAt(lastPos)
                                }
                            }
                        }
                    }
                }

                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            if (dragEngaged) {
                                event.changes.forEach { it.consume() }
                            }
                            break
                        }
                        if (pressed.size >= 2) break // Yield immediately to 2-finger pinch zoom

                        val change = pressed.first()
                        lastPos = change.position
                        if (!dragEngaged) {
                            val delta = change.position - down.position
                            val dx = kotlin.math.abs(delta.x)
                            val dy = kotlin.math.abs(delta.y)
                            if (dx > slopPx * 0.7f && dx >= dy * 0.9f) {
                                val idx = assetIndexAt(down.position, allowRowBandClamp = false)
                                    ?: assetIndexAt(change.position, allowRowBandClamp = false)
                                if (idx != null) {
                                    dragEngaged = true
                                    startAssetIdx = idx
                                    lastAssetIdx = idx
                                    baseSelection = latestSelected
                                    val startId = latestAssets[idx].id
                                    selectTarget = startId !in baseSelection
                                    applyRange(idx)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    lastHapticMs = SystemClock.uptimeMillis()
                                    updateSelectionAt(change.position)
                                    change.consume()
                                    startAutoScrollLoop()
                                } else {
                                    break
                                }
                            } else if (dy > slopPx * 1.15f && dy > dx * 1.15f) {
                                // User is scrolling vertically; let LazyVerticalGrid handle it natively
                                break
                            }
                        } else {
                            change.consume()
                            updateSelectionAt(change.position)
                        }
                    }
                } finally {
                    autoScrollJob?.cancel()
                }
            }
        }
    }
}

private class RowRootOriginRef(var origin: Offset = Offset.Zero)

/**
 * Ultra-fast Canvas-batched photo row for dense 15-column and 30-column grid views.
 * Renders all 15 or 30 tiles in ONE single Composable + ONE single Canvas pass (15x–30x fewer Compose nodes!),
 * backed by `MicroThumbCache` (72px RGB_565 `ContentResolver.loadThumbnail`), delivering locked 120fps scrolling
 * even across 10,000+ photos.
 */
@Composable
fun DensePhotoRow(
    rowAssets: List<PhotoAsset>,
    rowStartIndex: Int,
    columns: Int,
    spacing: Dp,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onTapAsset: (index: Int, asset: PhotoAsset, bounds: Rect?) -> Unit,
    onLongPressAsset: (asset: PhotoAsset) -> Unit,
    modifier: Modifier = Modifier,
    trackBounds: Boolean = false,
    precomputedCellSizePx: Float = -1f,
    precomputedSpacingPx: Float = -1f,
    precomputedRowHeightDp: Dp = Dp.Unspecified,
    precomputedPlaceholderColor: Color = Color.Unspecified,
) {
    val context = LocalContext.current
    val spacingPx: Float
    val cellSizePx: Float
    val rowHeightDp: Dp
    if (precomputedCellSizePx > 0f && precomputedSpacingPx >= 0f && precomputedRowHeightDp != Dp.Unspecified) {
        cellSizePx = precomputedCellSizePx
        spacingPx = precomputedSpacingPx
        rowHeightDp = precomputedRowHeightDp
    } else {
        val density = LocalDensity.current
        val windowWidthPx = LocalWindowInfo.current.containerSize.width.coerceAtLeast(720)
        spacingPx = with(density) { spacing.toPx() }
        cellSizePx = ((windowWidthPx - spacingPx * (columns - 1)).coerceAtLeast(1f)) / columns
        rowHeightDp = with(density) { cellSizePx.toDp() }
    }
    val placeholderColor = if (precomputedPlaceholderColor != Color.Unspecified) {
        precomputedPlaceholderColor
    } else if (LocalGlassColors.current.isDark) Color(0xFF1C1C1E) else Color(0xFFE5E5EA)

    val rowKey = remember(rowAssets) {
        if (rowAssets.isEmpty()) "" else "${rowAssets.first().id}_${rowAssets.size}_$columns"
    }
    val useRowStrip = columns >= 30 && spacingPx <= 0.5f
    var rowStrip by remember(rowKey) {
        mutableStateOf(if (useRowStrip) MicroThumbCache.getCachedRowStrip(rowKey) else null)
    }
    val bitmaps = remember(rowKey) {
        if (rowStrip != null) arrayOfNulls(0)
        else Array<ImageBitmap?>(rowAssets.size) { idx ->
            MicroThumbCache.getCached(rowAssets[idx].id)
        }
    }
    var drawVersion by remember(rowKey) { mutableIntStateOf(0) }
    val originRef = remember { RowRootOriginRef() }

    LaunchedEffect(rowKey) {
        if (rowStrip != null) return@LaunchedEffect
        MicroThumbCache.loadRowBatch(
            context = context,
            rowAssets = rowAssets,
            target = bitmaps,
            rowKey = rowKey,
            columns = columns,
            bakeStrip = useRowStrip,
            onStripReady = { strip -> rowStrip = strip },
            onBatchReady = { drawVersion++ },
        )
    }

    val latestRowAssets by rememberUpdatedState(rowAssets)
    val latestOnTap by rememberUpdatedState(onTapAsset)
    val latestOnLongPress by rememberUpdatedState(onLongPressAsset)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(rowHeightDp)
            .then(
                if (trackBounds) {
                    Modifier.onGloballyPositioned { coords -> originRef.origin = coords.positionInRoot() }
                } else Modifier,
            )
            .pointerInput(rowKey) {
                detectTapGestures(
                    onTap = { offset ->
                        val step = cellSizePx + spacingPx
                        val col = (offset.x / step).toInt()
                        val list = latestRowAssets
                        if (col in list.indices) {
                            val rect = if (trackBounds) {
                                val left = originRef.origin.x + col * step
                                val top = originRef.origin.y
                                Rect(left, top, left + cellSizePx, top + cellSizePx)
                            } else null
                            latestOnTap(rowStartIndex + col, list[col], rect)
                        }
                    },
                    onLongPress = { offset ->
                        val step = cellSizePx + spacingPx
                        val col = (offset.x / step).toInt()
                        val list = latestRowAssets
                        if (col in list.indices) {
                            latestOnLongPress(list[col])
                        }
                    },
                )
            },
    ) {
        // Read drawVersion so Canvas invalidates cleanly as batched micro-thumbnails arrive
        @Suppress("UNUSED_VARIABLE")
        val v = drawVersion

        val actualCell = ((size.width - spacingPx * (columns - 1)).coerceAtLeast(1f)) / columns
        val step = actualCell + spacingPx
        val dstInt = actualCell.roundToInt().coerceAtLeast(1)

        val strip = rowStrip
        if (strip != null && useRowStrip) {
            val usedFractionW = (rowAssets.size.toFloat() / columns.toFloat()).coerceIn(0f, 1f)
            val srcW = (strip.width * usedFractionW).roundToInt().coerceAtLeast(1)
            val dstW = (size.width * usedFractionW).roundToInt().coerceAtLeast(1)
            drawImage(
                image = strip,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(srcW, strip.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(dstW, size.height.roundToInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.Low,
            )
        } else {
            for (i in rowAssets.indices) {
                val left = i * step
                val leftInt = left.roundToInt()
                val bmp = bitmaps[i]
                if (bmp != null) {
                    val bw = bmp.width
                    val bh = bmp.height
                    val side = min(bw, bh)
                    val sx = (bw - side) / 2
                    val sy = (bh - side) / 2
                    drawImage(
                        image = bmp,
                        srcOffset = IntOffset(sx, sy),
                        srcSize = IntSize(side, side),
                        dstOffset = IntOffset(leftInt, 0),
                        dstSize = IntSize(dstInt, dstInt),
                        filterQuality = FilterQuality.Low,
                    )
                } else {
                    drawRect(
                        color = placeholderColor,
                        topLeft = Offset(left, 0f),
                        size = Size(actualCell, actualCell),
                    )
                }
            }
        }

        if (selectionMode) {
            for (i in rowAssets.indices) {
                if (rowAssets[i].id in selectedIds) {
                    val left = i * step
                    drawRect(
                        color = Color.White.copy(alpha = 0.25f),
                        topLeft = Offset(left, 0f),
                        size = Size(actualCell, actualCell),
                    )
                    val r = (actualCell * 0.24f).coerceIn(3f, 8f)
                    val cx = left + actualCell - r - 2f
                    val cy = actualCell - r - 2f
                    drawCircle(color = PhotosPalette.AccentBlue, radius = r, center = Offset(cx, cy))
                    drawCircle(
                        color = Color.White,
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5f),
                    )
                }
            }
        }
    }
}

object PhotoFormatters {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val fullDateFmt = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)
    private val monthDayFmt = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
    private val timeFmt = DateTimeFormatter.ofPattern("a h:mm", Locale.CHINA)

    fun yearOf(epochSec: Long): Int =
        Instant.ofEpochSecond(epochSec).atZone(zone).year

    fun dateTitle(epochSec: Long): String {
        val dt = Instant.ofEpochSecond(epochSec).atZone(zone)
        val today = LocalDate.now(zone)
        val d = dt.toLocalDate()
        return when {
            d == today -> "今天"
            d == today.minusDays(1) -> "昨天"
            d.year == today.year -> dt.format(monthDayFmt)
            else -> dt.format(fullDateFmt)
        }
    }

    fun timeSubtitle(epochSec: Long): String =
        Instant.ofEpochSecond(epochSec).atZone(zone).format(timeFmt)

    fun durationText(seconds: Double?): String {
        val total = (seconds ?: 0.0).roundToInt().coerceAtLeast(0)
        val mins = total / 60
        val secs = total % 60
        return "%d:%02d".format(mins, secs)
    }
}

private class BoundsRef(var rect: Rect? = null)

/**
 * Lightweight live registry of visible grid tile window coordinates so dismissing
 * PhotoViewerOverlay always zooms straight back into the active photo's tile —
 * even after swiping to a different photo in the pager.
 */
object GridTileBoundsRegistry {
    private val map = java.util.concurrent.ConcurrentHashMap<String, Rect>()

    fun put(assetId: String, rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            val prev = map[assetId]
            if (prev != null &&
                kotlin.math.abs(prev.left - rect.left) < 2f &&
                kotlin.math.abs(prev.top - rect.top) < 2f &&
                kotlin.math.abs(prev.width - rect.width) < 2f
            ) {
                return
            }
            if (map.size > 400) map.clear()
            map[assetId] = rect
        }
    }

    fun get(assetId: String): Rect? = map[assetId]
}

@Composable
fun PhotoThumbnailCell(
    asset: PhotoAsset,
    thumbPx: Int,
    selectionMode: Boolean,
    selected: Boolean,
    dense: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    aspectRatio: Float = 1f,
    cornerRadius: Dp = 0.dp,
    onClickWithBounds: ((Rect?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val request = rememberAssetThumbRequest(asset, thumbPx)
    val boundsRef = remember { BoundsRef() }

    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .then(
                if (onClickWithBounds != null) {
                    Modifier.onGloballyPositioned { coords ->
                        val r = coords.boundsInRoot()
                        boundsRef.rect = r
                        GridTileBoundsRegistry.put(asset.id, r)
                    }
                } else Modifier,
            )
            .then(if (cornerRadius > 0.dp) Modifier.clip(RoundedCornerShape(cornerRadius)) else Modifier)
            .background(if (LocalGlassColors.current.isDark) Color(0xFF1C1C1E) else Color(0xFFE5E5EA))
            .combinedClickable(
                onClick = {
                    if (onClickWithBounds != null) onClickWithBounds(boundsRef.rect) else onClick()
                },
                onLongClick = onLongClick,
            ),
    ) {
        val fallbackBitmap = remember(asset.id) {
            GridThumbPool.get(asset.id) ?: MicroThumbCache.getCached(asset.id)
        }
        var asyncLoaded by remember(asset.id, thumbPx) { mutableStateOf(false) }

        if (fallbackBitmap != null && !asyncLoaded) {
            Image(
                bitmap = fallbackBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier.fillMaxSize(),
            )
        }

        AsyncImage(
            model = request,
            imageLoader = PhotoImageLoader.get(context),
            contentDescription = asset.filename,
            contentScale = ContentScale.Crop,
            onSuccess = { asyncLoaded = true },
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle bottom scrim only when video duration or favorite heart is shown
        if (!dense && (asset.isVideo || asset.isFavorite)) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                        ),
                    ),
            )
        }

        if (!dense && asset.isFavorite) {
            SfIcon(
                systemName = "heart.fill",
                contentDescription = null,
                size = 12.dp,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp),
            )
        }

        if (!dense && asset.isVideo) {
            Text(
                text = PhotoFormatters.durationText(asset.durationSec),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 5.dp, vertical = 3.dp),
            )
        }

        if (selectionMode) {
            val selectAnim by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
                label = "photoSelectAnim",
            )
            if (selectAnim > 0.01f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.22f * selectAnim.coerceIn(0f, 1f))),
                )
            }
            if (!dense || selectAnim > 0.01f) {
                val badgeBg by androidx.compose.animation.animateColorAsState(
                    targetValue = if (selected) PhotosPalette.AccentBlue else Color.Black.copy(alpha = 0.28f),
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
                    label = "photoSelectBadgeBg",
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (dense) 2.dp else 5.dp)
                        .size(if (dense) 14.dp else 22.dp)
                        .graphicsLayer {
                            val s = if (dense) selectAnim.coerceAtLeast(0f) else 0.92f + 0.08f * selectAnim
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(if (dense) 1.dp else 1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selectAnim > 0.01f) {
                        SfIcon(
                            systemName = "checkmark",
                            contentDescription = null,
                            size = if (dense) 8.dp else 12.dp,
                            tint = Color.White,
                            modifier = Modifier.graphicsLayer {
                                val s = 0.45f + 0.55f * selectAnim.coerceAtLeast(0f)
                                scaleX = s
                                scaleY = s
                                alpha = selectAnim.coerceIn(0f, 1f)
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Authentic Apple iCloud rounded-square app icon matching sibling apps (`Notes`).
 */
@Composable
fun AppleICloudIcon(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    cornerRadius: Dp = 9.dp,
) {
    val colors = GlasmioTheme.colors
    val shape = ContinuousRoundedRectangle(cornerRadius)
    val tileBg = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF4F6FA)))
    val tileBorder = if (colors.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.10f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tileBg)
            .border(0.6.dp, tileBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            fun px(x: Float) = x / 100f * w
            fun py(y: Float) = y / 100f * h

            val cloud = Path().apply {
                moveTo(px(27.5f), py(74.5f))
                lineTo(px(74.5f), py(74.5f))
                cubicTo(px(85.2f), py(74.5f), px(92.0f), py(66.8f), px(92.0f), py(57.5f))
                cubicTo(px(92.0f), py(49.2f), px(86.2f), py(42.2f), px(78.2f), py(40.8f))
                cubicTo(px(77.4f), py(27.4f), px(66.6f), py(18.5f), px(53.2f), py(18.5f))
                cubicTo(px(41.8f), py(18.5f), px(32.2f), py(25.8f), px(29.2f), py(36.2f))
                cubicTo(px(26.6f), py(35.3f), px(23.8f), py(35.2f), px(21.0f), py(36.2f))
                cubicTo(px(14.0f), py(38.6f), px(9.5f), py(45.2f), px(9.5f), py(53.2f))
                cubicTo(px(9.5f), py(65.2f), px(17.2f), py(74.5f), px(27.5f), py(74.5f))
                close()
            }

            drawPath(
                path = cloud,
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF7AD9FF),
                        0.45f to Color(0xFF33A9FB),
                        1.0f to Color(0xFF007AFF),
                    ),
                    startY = py(18.5f),
                    endY = py(75.0f),
                ),
            )
            drawPath(
                path = cloud,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                    start = Offset(px(30f), py(18f)),
                    end = Offset(px(60f), py(52f)),
                ),
            )
        }
    }
}

/**
 * Shared Apple Photos horizontal thumbnail filmstrip scrubber used in both
 * `PhotoViewerOverlay` and `SelectedReviewSheet` single-photo preview.
 *
 * Matches official iOS Photos physics:
 * - While scrolling/dragging: EVERY thumbnail stays the same uniform narrow width (20dp x 32dp).
 * - Once scrolling stops and fingers lift: neighbors smoothly part left/right while the centered
 *   active photo expands into a true 1:1 square (36dp x 36dp) with crisp symmetrical spacing.
 */
@Composable
fun PhotoFilmstripScrubber(
    assets: List<PhotoAsset>,
    currentPage: Int,
    onScrubToPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val scopeStrip = rememberCoroutineScope()
    var lastCenteredPage by remember { mutableIntStateOf(currentPage) }
    var userScrubActive by remember { mutableStateOf(false) }
    var programmaticScrollCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userScrubActive = true
            }
        }
    }

    // Track finger drags / momentum scrolling -> emit centered photo index live without snapping back.
    LaunchedEffect(listState, assets.size) {
        snapshotFlow {
            if (!userScrubActive || programmaticScrollCount > 0 || !listState.isScrollInProgress) {
                return@snapshotFlow null
            }
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2) - center)
            }?.index
        }.collect { centeredIdx ->
            if (centeredIdx != null && centeredIdx in assets.indices && centeredIdx != lastCenteredPage) {
                lastCenteredPage = centeredIdx
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onScrubToPage(centeredIdx)
            }
        }
    }

    // When user finishes scrolling/flinging, settle dead-center on the active photo and clear scrub mode
    // so neighboring thumbnails smoothly part outward as the centered photo blooms into a square.
    LaunchedEffect(listState.isScrollInProgress, assets.size) {
        if (!listState.isScrollInProgress && userScrubActive) {
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            val target = info.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2) - center)
            }?.index ?: lastCenteredPage
            userScrubActive = false
            val clamped = target.coerceIn(0, (assets.size - 1).coerceAtLeast(0))
            if (clamped != lastCenteredPage) {
                lastCenteredPage = clamped
                onScrubToPage(clamped)
            }
            programmaticScrollCount++
            try {
                runCatching { listState.animateScrollToItem(clamped, scrollOffset = 0) }
            } finally {
                programmaticScrollCount = (programmaticScrollCount - 1).coerceAtLeast(0)
            }
        }
    }

    val isActivelyScrolling = userScrubActive || (listState.isScrollInProgress && programmaticScrollCount == 0)

    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(40.dp)) {
        // Active slot width when settled = 36dp square + 6dp*2 side margins = 48dp -> half = 24dp.
        val sidePad = (maxWidth / 2 - 24.dp).coerceAtLeast(16.dp)

        // When main pager switches pages (not from scrubbing the strip), keep strip centered on active photo.
        LaunchedEffect(currentPage, sidePad) {
            if (!userScrubActive && currentPage != lastCenteredPage) {
                val target = currentPage.coerceIn(0, (assets.size - 1).coerceAtLeast(0))
                lastCenteredPage = target
                programmaticScrollCount++
                try {
                    runCatching { listState.animateScrollToItem(target, scrollOffset = 0) }
                } finally {
                    programmaticScrollCount = (programmaticScrollCount - 1).coerceAtLeast(0)
                }
            }
        }
        LaunchedEffect(Unit) {
            val target = currentPage.coerceIn(0, (assets.size - 1).coerceAtLeast(0))
            lastCenteredPage = target
            programmaticScrollCount++
            try {
                runCatching { listState.scrollToItem(target, scrollOffset = 0) }
            } finally {
                programmaticScrollCount = (programmaticScrollCount - 1).coerceAtLeast(0)
            }
        }

        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = sidePad),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            lazyRowItemsIndexed(
                items = assets,
                key = { _, item -> "strip:${item.id}" },
            ) { index, asset ->
                val expanded = index == currentPage && !isActivelyScrolling
                val settleSpring = spring<Dp>(dampingRatio = 0.80f, stiffness = 400f)
                val widthDp by animateDpAsState(
                    targetValue = if (expanded) 36.dp else 20.dp,
                    animationSpec = settleSpring,
                    label = "stripItemWidth",
                )
                val heightDp by animateDpAsState(
                    targetValue = if (expanded) 36.dp else 32.dp,
                    animationSpec = settleSpring,
                    label = "stripItemHeight",
                )
                val sideMarginDp by animateDpAsState(
                    targetValue = if (expanded) 6.dp else 0.dp,
                    animationSpec = settleSpring,
                    label = "stripItemMargin",
                )
                val cornerDp by animateDpAsState(
                    targetValue = if (expanded) 5.dp else 2.dp,
                    animationSpec = settleSpring,
                    label = "stripItemCorner",
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = sideMarginDp)
                        .width(widthDp)
                        .height(heightDp)
                        .clip(RoundedCornerShape(cornerDp))
                        .background(Color.Black.copy(alpha = 0.16f))
                        .clickable {
                            userScrubActive = false
                            lastCenteredPage = index
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onScrubToPage(index)
                            scopeStrip.launch {
                                programmaticScrollCount++
                                try {
                                    runCatching { listState.animateScrollToItem(index, scrollOffset = 0) }
                                } finally {
                                    programmaticScrollCount = (programmaticScrollCount - 1).coerceAtLeast(0)
                                }
                            }
                        },
                ) {
                    AsyncImage(
                        model = rememberAssetThumbRequest(asset, 96),
                        imageLoader = PhotoImageLoader.get(context),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/**
 * Floating iOS 26 Liquid Glass selection bottom bar — all 3 controls strictly 48.dp tall.
 */
@Composable
fun SelectionBottomBar(
    selectedCount: Int,
    onShare: () -> Unit,
    onShowSelected: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val hasSelection = selectedCount > 0
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlasmioIconButton(
            onClick = onShare,
            enabled = hasSelection,
            size = 48.dp,
            style = GlassSurfaceStyle.Navigation,
        ) {
            SfIcon(
                systemName = "square.and.arrow.up",
                contentDescription = "分享",
                size = 20.dp,
                tint = if (hasSelection) colors.content else colors.secondaryContent,
            )
        }

        GlasmioButton(
            onClick = onShowSelected,
            enabled = hasSelection,
            style = GlassSurfaceStyle.Navigation,
            emphasis = GlassEmphasis.Regular,
            modifier = Modifier.height(48.dp),
        ) {
            Text(
                text = if (hasSelection) "显示所选内容 ($selectedCount)" else "选择项目",
                style = IosTypography.body,
                fontWeight = FontWeight.Medium,
                color = if (hasSelection) colors.content else colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        GlasmioIconButton(
            onClick = onDelete,
            enabled = hasSelection,
            size = 48.dp,
            style = GlassSurfaceStyle.Navigation,
        ) {
            SfIcon(
                systemName = "trash",
                contentDescription = "删除",
                size = 20.dp,
                tint = if (hasSelection) colors.content else colors.secondaryContent,
            )
        }
    }
}

/** Exact resting height for GlasmioMenu hosting FilterSortMenuBody (content + 20.dp inset). */
val FilterSortMenuHeight: Dp = 488.dp

/**
 * Reusable Liquid Glass Filter & Sort menu matching iOS 26 Photos.
 */
@Composable
fun FilterSortMenuBody(
    sortOrder: SortOrder,
    filter: LibraryFilter,
    showScreenshots: Boolean,
    childBackdrop: Backdrop,
    onSortChange: (SortOrder) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onToggleScreenshots: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SortSegmentTile(
            label = "添加日期",
            systemName = "clock",
            selected = sortOrder == SortOrder.DATE_ADDED,
            onClick = { onSortChange(SortOrder.DATE_ADDED); onClose() },
            modifier = Modifier.weight(1f),
        )
        SortSegmentTile(
            label = "拍摄日期",
            systemName = "camera",
            selected = sortOrder == SortOrder.DATE_TAKEN,
            onClick = { onSortChange(SortOrder.DATE_TAKEN); onClose() },
            modifier = Modifier.weight(1f),
        )
    }

    GlasmioMenuSeparator(horizontalInset = 12.dp)

    Text(
        text = "筛选:",
        style = IosTypography.caption,
        color = colors.secondaryContent,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )

    val filterItems = listOf(
        Triple(LibraryFilter.ALL, "所有项目", "square.grid.3x3"),
        Triple(LibraryFilter.FAVORITES, "个人收藏", "heart"),
        Triple(LibraryFilter.LIVE_PHOTOS, "实况照片", "livephoto"),
        Triple(LibraryFilter.VIDEOS, "视频", "video"),
        Triple(LibraryFilter.SCREENSHOTS, "截屏", "camera.viewfinder"),
        Triple(LibraryFilter.ICLOUD_ONLY, "仅 iCloud 照片", "icloud"),
        Triple(LibraryFilter.LOCAL_ONLY, "仅本机相册", "iphone"),
    )

    filterItems.forEach { (key, title, icon) ->
        val active = filter == key
        GlasmioMenuItem(
            title = title,
            // Apple Photos style: neutral (black/white) checkmark on the LEFT, category icon preserved on the RIGHT.
            systemName = if (active) "checkmark" else null,
            showIconGutter = true,
            iconTint = colors.content,
            backdrop = childBackdrop,
            onClick = { onFilterChange(key); onClose() },
            trailing = {
                SfIcon(
                    systemName = icon,
                    contentDescription = null,
                    size = 20.dp,
                    tint = colors.content,
                )
            },
        )
    }

    GlasmioMenuSeparator(horizontalInset = 12.dp)

    GlasmioMenuItem(
        title = if (showScreenshots) "隐藏截屏" else "显示截屏",
        systemName = null,
        showIconGutter = true,
        backdrop = childBackdrop,
        onClick = { onToggleScreenshots(); onClose() },
        trailing = {
            SfIcon(
                systemName = if (showScreenshots) "eye.slash" else "eye",
                contentDescription = null,
                size = 20.dp,
                tint = colors.content,
            )
        },
    )
}

@Composable
private fun SortSegmentTile(
    label: String,
    systemName: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Column(
        modifier = modifier
            .glasmioMenuDragTarget(
                onClick = onClick,
                shape = RoundedCornerShape(16.dp),
            )
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) colors.content.copy(alpha = if (colors.isDark) 0.16f else 0.10f)
                else Color.Transparent,
            )
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SfIcon(
            systemName = systemName,
            contentDescription = null,
            size = 18.dp,
            tint = colors.content,
        )
        Text(
            text = label,
            style = IosTypography.caption,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = colors.content,
            maxLines = 1,
        )
    }
}
