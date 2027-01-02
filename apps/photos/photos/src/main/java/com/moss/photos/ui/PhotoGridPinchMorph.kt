package com.moss.photos.ui

import android.os.SystemClock
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.moss.photos.data.GridThumbPool
import com.moss.photos.data.MicroThumbCache
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.buildAssetThumbRequest
import com.moss.photos.data.getCachedGridImageBitmap
import io.github.neoruaa.glasmio.core.LocalGlassColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Quintic smootherstep S(x) = 6x^5 - 15x^4 + 10x^3.
 * Zero 1st and 2nd derivatives at endpoints so reflow & crossfade start/end with zero acceleration kink.
 */
private fun smootherstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}

private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/**
 * Authentic Apple Photos continuous pinch-to-zoom morph state.
 *
 * Implements the real iOS Photos pinch model:
 * - Continuous logarithmic cell width interpolation w(t) = wA^(1-t) * wB^t across stops [1, 3, 5, 15, 30].
 * - Single shared lattice drawn via `Modifier.drawWithContent` (zero composition latency, zero LazyVerticalGrid thrashing mid-pinch).
 * - Focal photo anchoring with bezel pinning (edge tiles stay pinned to screen edge; interior tiles track centroid).
 * - Decoupled reflow & crossfade timelines (crossfade completes before geometry settles so tiles look crisp).
 * - Velocity-aware flick commit (18% threshold when release velocity > 1.8 stops/s).
 * - Ordered LazyVerticalGrid scroll handoff (commit columns -> wait 1 frame -> scrollToItem -> wait 2 frames -> hide overlay).
 */
@Stable
class PhotoGridPinchMorphState {
    /** Whether the drawWithContent morph overlay is currently replacing the live grid. */
    var active by mutableStateOf(false)
        internal set

    /** True while fingers are actively pinching (false during release settle spring). */
    var isPinching by mutableStateOf(false)
        internal set

    /** True during the final handoff frames so drawContent() renders underneath before overlay drops. */
    var isSettlingHandoff by mutableStateOf(false)
        internal set

    /** Continuous zoom coordinate across PhotoGridZoomLevels [0f..4f] (with rubber-band outside bounds). */
    var zoomPos by mutableFloatStateOf(2f)
        internal set

    /** Focal photo index captured under the two-finger centroid at gesture start. */
    var focalAssetIndex by mutableIntStateOf(0)
        internal set

    /** Live vertical focal anchor position in viewport coordinates (including beforeContentPadding). */
    var focalAnchorY by mutableFloatStateOf(0f)
        internal set

    /** Monotonic counter bumped when off-screen neighbor micro-thumbnails finish warming into RAM. */
    var bitmapVersion by mutableIntStateOf(0)
        internal set

    internal var settleJob: Job? = null

    /** Local per-gesture bitmap cache to avoid repeated MemoryCache lookups during 120fps draw. */
    internal val localBitmapPool = HashMap<String, ImageBitmap>(512)

    /** Negative-lookup set cleared on bitmapVersion updates so missing tiles never hash/alloc per frame. */
    internal val missingBitmapIds = HashSet<String>(512)

    internal var lastClearedMissingVersion: Int = -1
}

@Composable
fun rememberPhotoGridPinchMorphState(): PhotoGridPinchMorphState =
    remember { PhotoGridPinchMorphState() }

internal fun stopCellWidthPx(viewportWidthPx: Float, cols: Int, density: Float): Float {
    val spacingPx = gridSpacingForColumns(cols).value * density
    return ((viewportWidthPx - spacingPx * (cols - 1)).coerceAtLeast(1f)) / cols.toFloat()
}

internal fun stopSpacingPx(cols: Int, density: Float): Float =
    gridSpacingForColumns(cols).value * density

internal fun restingTileX(assetIndex: Int, cols: Int, viewportWidthPx: Float, density: Float): Float {
    val w = stopCellWidthPx(viewportWidthPx, cols, density)
    val s = stopSpacingPx(cols, density)
    val col = assetIndex % cols
    return col * (w + s)
}

/**
 * Continuous C2-smooth coverage clamp so the lattice never exposes empty whitespace above row 0
 * or below the last row during pinch.
 */
internal fun clampFocalYForCoverage(
    rawFocalY: Float,
    focalRow: Float,
    totalRows: Float,
    cellSize: Float,
    stride: Float,
    topBoundPx: Float,
    bottomPaddingPx: Float,
    viewportHeightPx: Float,
): Float {
    val maxFocalY = topBoundPx + focalRow * stride
    val totalHeight = if (totalRows <= 0f) 0f else (totalRows - 1f).coerceAtLeast(0f) * stride + cellSize
    val availableHeight = (viewportHeightPx - topBoundPx - bottomPaddingPx).coerceAtLeast(1f)
    if (totalHeight <= availableHeight) {
        return maxFocalY
    }
    val minFocalY = (viewportHeightPx - bottomPaddingPx) - ((totalRows - 1f - focalRow).coerceAtLeast(0f) * stride + cellSize)
    return rawFocalY.coerceIn(minFocalY, maxFocalY)
}

private fun continuousRowMetrics(z: Float, focalIdx: Int, totalCount: Int): Pair<Float, Float> {
    val maxStop = (PhotoGridZoomLevels.size - 1).toFloat()
    val clamped = z.coerceIn(0f, maxStop)
    val k0 = floor(clamped).toInt().coerceIn(0, PhotoGridZoomLevels.lastIndex)
    val k1 = ceil(clamped).toInt().coerceIn(0, PhotoGridZoomLevels.lastIndex)
    val r = smootherstep(clamped - k0)
    val colsA = PhotoGridZoomLevels[k0]
    val colsB = PhotoGridZoomLevels[k1]
    val focalRowA = (focalIdx / colsA).toFloat()
    val focalRowB = (focalIdx / colsB).toFloat()
    val totalRowsA = ((totalCount + colsA - 1) / colsA).toFloat()
    val totalRowsB = ((totalCount + colsB - 1) / colsB).toFloat()
    return lerpFloat(focalRowA, focalRowB, r) to lerpFloat(totalRowsA, totalRowsB, r)
}

private fun interpolatedCellWidth(z: Float, viewportW: Float, density: Float): Float {
    val maxStop = (PhotoGridZoomLevels.size - 1).toFloat()
    val clamped = z.coerceIn(0f, maxStop)
    val k0 = floor(clamped).toInt().coerceIn(0, PhotoGridZoomLevels.lastIndex)
    val k1 = ceil(clamped).toInt().coerceIn(0, PhotoGridZoomLevels.lastIndex)
    val t = clamped - k0
    val w0 = stopCellWidthPx(viewportW, PhotoGridZoomLevels[k0], density)
    val w1 = stopCellWidthPx(viewportW, PhotoGridZoomLevels[k1], density)
    val baseW = w0.pow(1f - t) * w1.pow(t)
    return when {
        z < 0f -> baseW * (1f + (-z) * 0.28f)
        z > maxStop -> baseW * (1f - (z - maxStop) * 0.22f).coerceAtLeast(0.75f)
        else -> baseW
    }
}

private fun interpolatedSpacing(z: Float, density: Float): Float {
    val maxStop = (PhotoGridZoomLevels.size - 1).toFloat()
    val clamped = z.coerceIn(0f, maxStop)
    val k0 = floor(clamped).toInt().coerceIn(0, PhotoGridZoomLevels.lastIndex)
    val k1 = ceil(clamped).toInt().coerceIn(0, PhotoGridZoomLevels.lastIndex)
    val t = clamped - k0
    return lerpFloat(
        stopSpacingPx(PhotoGridZoomLevels[k0], density),
        stopSpacingPx(PhotoGridZoomLevels[k1], density),
        t,
    )
}

/**
 * Installs the Apple Photos continuous two-finger pinch gesture on the grid container.
 * Uses PointerEventPass.Initial for >= 2 fingers so LazyVerticalGrid never fights pinch,
 * while never consuming 1-finger scroll/tap events.
 */
fun Modifier.pinchGridMorphGesture(
    state: PhotoGridPinchMorphState,
    gridState: LazyGridState,
    assets: List<PhotoAsset>,
    currentColumns: Int,
    headerItemCount: Int,
    topPaddingDp: Dp,
    bottomPaddingDp: Dp,
    headerHeightDp: Dp = 0.dp,
    onCommitColumns: (Int) -> Unit,
): Modifier = composed {
    val latestAssets by rememberUpdatedState(assets)
    val latestColumns by rememberUpdatedState(currentColumns)
    val latestOnCommitColumns by rememberUpdatedState(onCommitColumns)
    val densityObj = LocalDensity.current
    val context = LocalContext.current
    val density = densityObj.density
    val topPaddingPx = with(densityObj) { topPaddingDp.toPx() }
    val bottomPaddingPx = with(densityObj) { bottomPaddingDp.toPx() }
    val headerHeightPx = with(densityObj) { headerHeightDp.toPx() }
    val scope = rememberCoroutineScope()

    pointerInput(state, gridState, headerItemCount, density, topPaddingPx, bottomPaddingPx, headerHeightPx) {
        fun hitTestFocalTile(centroid: Offset, cols: Int, list: List<PhotoAsset>): Pair<Int, Float> {
            val isDense = cols >= 15
            val viewportW = size.width.toFloat().coerceAtLeast(1f)
            val cellW = stopCellWidthPx(viewportW, cols, density)
            val stride = cellW + stopSpacingPx(cols, density)
            val layoutInfo = gridState.layoutInfo
            val padTop = layoutInfo.beforeContentPadding.toFloat()
            val visible = layoutInfo.visibleItemsInfo
            val hit = visible.firstOrNull { info ->
                val rawIdx = info.index - headerItemCount
                val itemTop = info.offset.y.toFloat() + padTop
                rawIdx >= 0 &&
                    centroid.x >= info.offset.x &&
                    centroid.x <= info.offset.x + info.size.width &&
                    centroid.y >= itemTop &&
                    centroid.y <= itemTop + info.size.height
            } ?: visible.firstOrNull { it.index >= headerItemCount }

            if (hit == null) {
                return 0 to (topPaddingPx + headerHeightPx)
            }
            val rawIdx = (hit.index - headerItemCount).coerceAtLeast(0)
            val itemViewportY = hit.offset.y.toFloat() + padTop
            return if (isDense) {
                val col = ((centroid.x - hit.offset.x) / stride).toInt().coerceIn(0, cols - 1)
                val idx = (rawIdx * cols + col).coerceIn(0, (list.size - 1).coerceAtLeast(0))
                idx to itemViewportY
            } else {
                val idx = rawIdx.coerceIn(0, (list.size - 1).coerceAtLeast(0))
                idx to itemViewportY
            }
        }

        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var pinchStarted = false
            var lastEventTimeMs = 0L
            var zVelocity = 0f

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressedCount = event.changes.count { it.pressed }
                if (pressedCount == 0) break

                if (pressedCount >= 2) {
                    val list = latestAssets
                    if (list.isEmpty()) break
                    val viewportW = size.width.toFloat().coerceAtLeast(1f)
                    val viewportH = size.height.toFloat().coerceAtLeast(1f)
                    val centroid = event.calculateCentroid(useCurrent = true)
                    val now = SystemClock.uptimeMillis()

                    if (!pinchStarted) {
                        pinchStarted = true
                        state.settleJob?.cancel()
                        state.settleJob = null
                        val cols = latestColumns
                        val stopIdx = PhotoGridZoomLevels.indexOf(cols).let { if (it >= 0) it else 2 }
                        if (!state.active) {
                            val c = if (centroid != Offset.Unspecified) centroid else Offset(viewportW / 2f, viewportH / 2f)
                            val (focalIdx, tileY) = hitTestFocalTile(c, cols, list)
                            state.zoomPos = stopIdx.toFloat()
                            state.focalAssetIndex = focalIdx
                            state.focalAnchorY = tileY
                            state.active = true
                        }
                        state.isPinching = true
                        lastEventTimeMs = now
                        zVelocity = 0f
                    }

                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    val topBound = topPaddingPx + headerHeightPx

                    if (zoom.isFinite() && zoom > 0f && zoom != 1f) {
                        val maxStop = (PhotoGridZoomLevels.size - 1).toFloat()
                        val clampedZ = state.zoomPos.coerceIn(0f, maxStop)
                        val k0 = if (zoom > 1f) {
                            (ceil(clampedZ).toInt() - 1).coerceIn(0, PhotoGridZoomLevels.lastIndex - 1)
                        } else {
                            floor(clampedZ).toInt().coerceIn(0, PhotoGridZoomLevels.lastIndex - 1)
                        }
                        val k1 = (k0 + 1).coerceAtMost(PhotoGridZoomLevels.lastIndex)
                        val w0 = stopCellWidthPx(viewportW, PhotoGridZoomLevels[k0], density)
                        val w1 = stopCellWidthPx(viewportW, PhotoGridZoomLevels[k1], density)
                        val logStep = ln((w0 / w1).coerceAtLeast(1.05f))

                        var dz = -ln(zoom) / logStep
                        if ((state.zoomPos <= 0f && dz < 0f) || (state.zoomPos >= maxStop && dz > 0f)) {
                            dz *= 0.24f
                        }

                        val prevZ = state.zoomPos
                        val nextZ = (prevZ + dz).coerceIn(-0.35f, maxStop + 0.35f)
                        state.zoomPos = nextZ

                        val dtSec = ((now - lastEventTimeMs) / 1000f).coerceIn(0.004f, 0.1f)
                        val instVel = (nextZ - prevZ) / dtSec
                        zVelocity = zVelocity * 0.65f + instVel * 0.35f
                        lastEventTimeMs = now

                        val cY = if (centroid != Offset.Unspecified) centroid.y else viewportH / 2f
                        val prevW = interpolatedCellWidth(prevZ, viewportW, density)
                        val nextW = interpolatedCellWidth(nextZ, viewportW, density)
                        val ratio = if (prevW > 0.5f) nextW / prevW else 1f
                        val rawNextY = cY + (state.focalAnchorY - cY) * ratio + pan.y

                        val (focalRowF, totalRowsF) = continuousRowMetrics(nextZ, state.focalAssetIndex, list.size)
                        val stride = nextW + interpolatedSpacing(nextZ, density)
                        state.focalAnchorY = clampFocalYForCoverage(
                            rawFocalY = rawNextY,
                            focalRow = focalRowF,
                            totalRows = totalRowsF,
                            cellSize = nextW,
                            stride = stride,
                            topBoundPx = topBound,
                            bottomPaddingPx = bottomPaddingPx,
                            viewportHeightPx = viewportH,
                        )
                    } else if (pan != Offset.Zero) {
                        val nextZ = state.zoomPos
                        val nextW = interpolatedCellWidth(nextZ, viewportW, density)
                        val (focalRowF, totalRowsF) = continuousRowMetrics(nextZ, state.focalAssetIndex, list.size)
                        val stride = nextW + interpolatedSpacing(nextZ, density)
                        state.focalAnchorY = clampFocalYForCoverage(
                            rawFocalY = state.focalAnchorY + pan.y,
                            focalRow = focalRowF,
                            totalRows = totalRowsF,
                            cellSize = nextW,
                            stride = stride,
                            topBoundPx = topBound,
                            bottomPaddingPx = bottomPaddingPx,
                            viewportHeightPx = viewportH,
                        )
                    }

                    event.changes.forEach { it.consume() }
                } else if (pinchStarted) {
                    pinchStarted = false
                    state.isPinching = false
                    launchSettleAndHandoff(
                        scope = scope,
                        context = context,
                        state = state,
                        gridState = gridState,
                        assets = latestAssets,
                        currentColumns = latestColumns,
                        headerItemCount = headerItemCount,
                        zVelocity = zVelocity,
                        viewportW = size.width.toFloat().coerceAtLeast(1f),
                        viewportH = size.height.toFloat().coerceAtLeast(1f),
                        density = density,
                        topPaddingPx = topPaddingPx,
                        bottomPaddingPx = bottomPaddingPx,
                        headerHeightPx = headerHeightPx,
                        onCommitColumns = latestOnCommitColumns,
                    )
                }
            }

            if (pinchStarted) {
                state.isPinching = false
                launchSettleAndHandoff(
                    scope = scope,
                    context = context,
                    state = state,
                    gridState = gridState,
                    assets = latestAssets,
                    currentColumns = latestColumns,
                    headerItemCount = headerItemCount,
                    zVelocity = zVelocity,
                    viewportW = size.width.toFloat().coerceAtLeast(1f),
                    viewportH = size.height.toFloat().coerceAtLeast(1f),
                    density = density,
                    topPaddingPx = topPaddingPx,
                    bottomPaddingPx = bottomPaddingPx,
                    headerHeightPx = headerHeightPx,
                    onCommitColumns = latestOnCommitColumns,
                )
            }
        }
    }
}

/**
 * Smoothly animates the grid across column tiers (e.g. 30/15 -> 5 columns) anchored directly
 * on the tapped photo, reusing the same continuous 120fps `drawWithContent` lattice morph and
 * pixel-exact LazyVerticalGrid scroll handoff as two-finger pinch.
 */
fun animateZoomGridToAsset(
    scope: CoroutineScope,
    context: android.content.Context,
    state: PhotoGridPinchMorphState,
    gridState: LazyGridState,
    assets: List<PhotoAsset>,
    currentColumns: Int,
    targetColumns: Int,
    focalAssetIndex: Int,
    headerItemCount: Int,
    density: Float,
    topPaddingPx: Float,
    bottomPaddingPx: Float,
    headerHeightPx: Float = 0f,
    onCommitColumns: (Int) -> Unit,
) {
    if (assets.isEmpty() || currentColumns == targetColumns) return
    val layoutInfo = gridState.layoutInfo
    val viewportW = layoutInfo.viewportSize.width.toFloat()
    val viewportH = layoutInfo.viewportSize.height.toFloat()
    if (viewportW <= 1f || viewportH <= 1f) {
        onCommitColumns(targetColumns)
        return
    }

    val startStopIdx = PhotoGridZoomLevels.indexOf(currentColumns).takeIf { it >= 0 } ?: 4
    val targetStopIdx = PhotoGridZoomLevels.indexOf(targetColumns).takeIf { it >= 0 } ?: 2
    val clampedFocal = focalAssetIndex.coerceIn(0, assets.lastIndex)
    val startRow = clampedFocal / currentColumns
    val itemIndex = headerItemCount + (if (currentColumns >= 15) startRow else clampedFocal)
    val padTop = layoutInfo.beforeContentPadding.toFloat()
    val hit = layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
    val startAnchorY = hit?.let { it.offset.y.toFloat() + padTop } ?: (viewportH * 0.42f)

    state.settleJob?.cancel()
    state.isPinching = false
    state.isSettlingHandoff = false
    state.focalAssetIndex = clampedFocal
    state.zoomPos = startStopIdx.toFloat()
    state.focalAnchorY = startAnchorY
    state.active = true

    // Pre-enqueue Coil sharp thumbnails off the Main thread during the spring so Frame 0 stays 120fps.
    if (targetColumns <= 5) {
        val appCtx = context.applicationContext
        val thumbPx = if (targetColumns == 1) viewportW.toInt().coerceIn(720, 1080) else 256
        val lo = (clampedFocal - 30).coerceAtLeast(0)
        val hi = (clampedFocal + 30).coerceAtMost(assets.lastIndex)
        scope.launch(Dispatchers.IO) {
            val loader = PhotoImageLoader.get(appCtx)
            for (i in lo..hi) {
                loader.enqueue(buildAssetThumbRequest(appCtx, assets[i], thumbPx))
            }
        }
    }

    val targetCellW = stopCellWidthPx(viewportW, targetColumns, density)
    val targetSpacing = stopSpacingPx(targetColumns, density)
    val targetStride = targetCellW + targetSpacing
    val targetFocalRow = clampedFocal / targetColumns
    val targetTotalRows = (assets.size + targetColumns - 1) / targetColumns
    val topBound = topPaddingPx + headerHeightPx
    val preferredY = startAnchorY.coerceIn(topBound, (viewportH - bottomPaddingPx - targetCellW).coerceAtLeast(topBound))
    val targetFocalY = clampFocalYForCoverage(
        rawFocalY = preferredY,
        focalRow = targetFocalRow.toFloat(),
        totalRows = targetTotalRows.toFloat(),
        cellSize = targetCellW,
        stride = targetStride,
        topBoundPx = topBound,
        bottomPaddingPx = bottomPaddingPx,
        viewportHeightPx = viewportH,
    )

    val startZ = startStopIdx.toFloat()
    val targetZ = targetStopIdx.toFloat()

    state.settleJob = scope.launch {
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 310f),
        ) { p, _ ->
            state.zoomPos = startZ + (targetZ - startZ) * p
            state.focalAnchorY = startAnchorY + (targetFocalY - startAnchorY) * p
        }
        state.zoomPos = targetZ
        state.focalAnchorY = targetFocalY

        state.isSettlingHandoff = true
        onCommitColumns(targetColumns)
        withFrameNanos { }

        val row0Top = targetFocalY - targetFocalRow * targetStride
        if (headerItemCount > 0 && headerHeightPx > 0f && row0Top > topPaddingPx) {
            val heroOffset = (topPaddingPx + headerHeightPx - row0Top).roundToInt().coerceAtLeast(0)
            gridState.scrollToItem(0, heroOffset)
        } else {
            val totalScrollPx = (topPaddingPx - row0Top).coerceAtLeast(0f)
            val firstRow = (totalScrollPx / targetStride).toInt().coerceAtLeast(0)
            val offsetInRow = (totalScrollPx - firstRow * targetStride).roundToInt().coerceAtLeast(0)
            val targetItemIdx = if (targetColumns >= 15) {
                headerItemCount + firstRow
            } else {
                headerItemCount + firstRow * targetColumns
            }
            gridState.scrollToItem(targetItemIdx, offsetInRow)
        }

        // Hold 3 frames while drawContent() underneath uploads & renders visible tiles -> zero flash/black!
        repeat(3) { withFrameNanos { } }
        state.active = false
        state.isSettlingHandoff = false
        state.localBitmapPool.clear()
        state.missingBitmapIds.clear()
    }
}

private fun launchSettleAndHandoff(
    scope: CoroutineScope,
    context: android.content.Context,
    state: PhotoGridPinchMorphState,
    gridState: LazyGridState,
    assets: List<PhotoAsset>,
    currentColumns: Int,
    headerItemCount: Int,
    zVelocity: Float,
    viewportW: Float,
    viewportH: Float,
    density: Float,
    topPaddingPx: Float,
    bottomPaddingPx: Float,
    headerHeightPx: Float,
    onCommitColumns: (Int) -> Unit,
) {
    val maxIdx = PhotoGridZoomLevels.lastIndex
    val rawZ = state.zoomPos.coerceIn(0f, maxIdx.toFloat())
    val lo = floor(rawZ).toInt().coerceIn(0, maxIdx)
    val hi = ceil(rawZ).toInt().coerceIn(0, maxIdx)
    val frac = rawZ - lo

    // Authentic Apple Photos flick rule: fast release velocity (> 1.8 stops/s) commits at 18% progress.
    val targetStopIdx = when {
        zVelocity > 1.8f && frac >= 0.18f -> hi
        zVelocity < -1.8f && frac <= 0.82f -> lo
        else -> rawZ.roundToInt().coerceIn(0, maxIdx)
    }

    val targetCols = PhotoGridZoomLevels[targetStopIdx]
    val targetCellW = stopCellWidthPx(viewportW, targetCols, density)
    val targetSpacing = stopSpacingPx(targetCols, density)
    val targetStride = targetCellW + targetSpacing
    val focalIdx = state.focalAssetIndex.coerceIn(0, (assets.size - 1).coerceAtLeast(0))
    val targetFocalRow = focalIdx / targetCols
    val targetTotalRows = (assets.size + targetCols - 1) / targetCols
    val topBound = topPaddingPx + headerHeightPx
    val targetFocalY = clampFocalYForCoverage(
        rawFocalY = state.focalAnchorY,
        focalRow = targetFocalRow.toFloat(),
        totalRows = targetTotalRows.toFloat(),
        cellSize = targetCellW,
        stride = targetStride,
        topBoundPx = topBound,
        bottomPaddingPx = bottomPaddingPx,
        viewportHeightPx = viewportH,
    )

    val startZ = state.zoomPos
    val startY = state.focalAnchorY
    val targetZ = targetStopIdx.toFloat()

    state.settleJob?.cancel()
    state.isSettlingHandoff = false
    if (targetCols <= 5 && assets.isNotEmpty()) {
        val appCtx = context.applicationContext
        val thumbPx = if (targetCols == 1) viewportW.toInt().coerceIn(720, 1080) else 256
        val lo = (focalIdx - 30).coerceAtLeast(0)
        val hi = (focalIdx + 30).coerceAtMost(assets.lastIndex)
        scope.launch(Dispatchers.IO) {
            val loader = PhotoImageLoader.get(appCtx)
            for (i in lo..hi) {
                loader.enqueue(buildAssetThumbRequest(appCtx, assets[i], thumbPx))
            }
        }
    }
    state.settleJob = scope.launch {
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
        ) { p, _ ->
            state.zoomPos = startZ + (targetZ - startZ) * p
            state.focalAnchorY = startY + (targetFocalY - startY) * p
        }
        state.zoomPos = targetZ
        state.focalAnchorY = targetFocalY

        // 1. Commit new column count FIRST with drawContent() enabled underneath during handoff.
        state.isSettlingHandoff = true
        if (targetCols != currentColumns) {
            onCommitColumns(targetCols)
            withFrameNanos { }
        }

        // 2. Pixel-exact LazyVerticalGrid scroll handoff so live grid lands on the exact same pixel as the morph
        val row0Top = targetFocalY - targetFocalRow * targetStride
        if (headerItemCount > 0 && headerHeightPx > 0f && row0Top > topPaddingPx) {
            val heroOffset = (topPaddingPx + headerHeightPx - row0Top).roundToInt().coerceAtLeast(0)
            gridState.scrollToItem(0, heroOffset)
        } else {
            val totalScrollPx = (topPaddingPx - row0Top).coerceAtLeast(0f)
            val firstRow = (totalScrollPx / targetStride).toInt().coerceAtLeast(0)
            val offsetInRow = (totalScrollPx - firstRow * targetStride).roundToInt().coerceAtLeast(0)
            val targetItemIdx = if (targetCols >= 15) {
                headerItemCount + firstRow
            } else {
                headerItemCount + firstRow * targetCols
            }
            gridState.scrollToItem(targetItemIdx, offsetInRow)
        }

        // 3. Hold overlay for 3 frames while LazyVerticalGrid finishes measuring, drawing & uploading -> ZERO blink/black!
        repeat(3) { withFrameNanos { } }
        state.active = false
        state.isSettlingHandoff = false
        state.localBitmapPool.clear()
        state.missingBitmapIds.clear()
    }
}

/**
 * Background warmer for off-screen neighbor thumbnails during an active pinch gesture.
 * Emits zero UI nodes — only warms `state.localBitmapPool`.
 */
@Composable
fun PhotoGridPinchMorphWarmup(
    state: PhotoGridPinchMorphState,
    assets: List<PhotoAsset>,
) {
    val context = LocalContext.current
    LaunchedEffect(state.active, state.focalAssetIndex, assets.size) {
        if (!state.active || assets.isEmpty()) return@LaunchedEffect
        val center = state.focalAssetIndex.coerceIn(0, assets.lastIndex)
        val lo = (center - 160).coerceAtLeast(0)
        val hi = (center + 160).coerceAtMost(assets.lastIndex)
        for (i in lo..hi) {
            val asset = assets[i]
            if (asset.id !in state.localBitmapPool) {
                getCachedGridImageBitmap(context, asset)?.let { state.localBitmapPool[asset.id] = it }
            }
        }
        state.bitmapVersion++
        val missing = (lo..hi).filter { assets[it].id !in state.localBitmapPool }
        if (missing.isNotEmpty()) {
            coroutineScope {
                var batch = 0
                missing.forEach { idx ->
                    val asset = assets[idx]
                    launch {
                        val bmp = MicroThumbCache.getOrLoad(context, asset, lowPriority = false)
                        if (bmp != null) {
                            state.localBitmapPool[asset.id] = bmp
                            batch++
                            if (batch >= 32) {
                                batch = 0
                                state.bitmapVersion++
                            }
                        }
                    }
                }
            }
            state.bitmapVersion++
        }
    }
}

/**
 * Zero-composition-latency draw modifier rendering the continuous Apple Photos logarithmic pinch morph
 * directly in the draw phase (`drawWithContent`).
 *
 * - When `!state.active`: calls `drawContent()` with zero overhead.
 * - The exact frame `state.active` flips to `true`: immediately draws the 120fps continuous morph
 *   without waiting for recomposition to mount an overlay Canvas.
 */
fun Modifier.drawPinchGridMorphOverlay(
    state: PhotoGridPinchMorphState,
    assets: List<PhotoAsset>,
    canvasBg: Color,
): Modifier = composed {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val placeholderColor = if (LocalGlassColors.current.isDark) Color(0xFF1C1C1E) else Color(0xFFE5E5EA)
    val latestAssets by rememberUpdatedState(assets)

    drawWithContent {
        if (!state.active || latestAssets.isEmpty()) {
            drawContent()
            return@drawWithContent
        }
        if (state.isSettlingHandoff) {
            drawContent()
        }

        val list = latestAssets
        val v = state.bitmapVersion
        if (state.lastClearedMissingVersion != v) {
            state.lastClearedMissingVersion = v
            state.missingBitmapIds.clear()
        }

        val viewportW = size.width
        val viewportH = size.height
        drawRect(color = canvasBg, topLeft = Offset.Zero, size = Size(viewportW, viewportH))

        val z = state.zoomPos
        val maxStop = (PhotoGridZoomLevels.size - 1).toFloat()
        val clampedZ = z.coerceIn(0f, maxStop)
        val k0 = floor(clampedZ).toInt().coerceIn(0, PhotoGridZoomLevels.lastIndex)
        val k1 = ceil(clampedZ).toInt().coerceIn(0, PhotoGridZoomLevels.lastIndex)
        val t = clampedZ - k0

        val colsA = PhotoGridZoomLevels[k0]
        val colsB = PhotoGridZoomLevels[k1]

        val cellSize = interpolatedCellWidth(z, viewportW, density)
        val spacing = interpolatedSpacing(z, density)
        val stride = cellSize + spacing

        val focalIdx = state.focalAssetIndex.coerceIn(0, list.lastIndex)
        val focalColA = focalIdx % colsA
        val focalRowA = focalIdx / colsA
        val focalColB = focalIdx % colsB
        val focalRowB = focalIdx / colsB

        // Horizontal focal anchoring (Apple Photos bezel pinning + smooth reflow)
        val reflow = smootherstep(t)
        val xA = when {
            colsA == 1 -> 0f
            focalColA == 0 -> 0f
            focalColA == colsA - 1 -> viewportW - cellSize
            else -> {
                val restingA = restingTileX(focalIdx, colsA, viewportW, density)
                val wA = stopCellWidthPx(viewportW, colsA, density)
                val scaleFromA = cellSize / wA.coerceAtLeast(1f)
                viewportW / 2f + (restingA - viewportW / 2f) * scaleFromA
            }
        }
        val xB = when {
            colsB == 1 -> 0f
            focalColB == 0 -> 0f
            focalColB == colsB - 1 -> viewportW - cellSize
            else -> {
                val restingB = restingTileX(focalIdx, colsB, viewportW, density)
                val wB = stopCellWidthPx(viewportW, colsB, density)
                val scaleFromB = cellSize / wB.coerceAtLeast(1f)
                viewportW / 2f + (restingB - viewportW / 2f) * scaleFromB
            }
        }
        val focalX = lerpFloat(xA, xB, reflow)
        val focalY = state.focalAnchorY

        // Decoupled crossfade window: finishes by t = 0.68 so photos are crisp before geometry settles
        val crossfadeB = if (k0 == k1) 0f else smootherstep(((t - 0.18f) / 0.50f).coerceIn(0f, 1f))
        val crossfadeA = 1f - crossfadeB

        val minDCol = floor((-focalX - cellSize) / stride).toInt() - 1
        val maxDCol = ceil((viewportW - focalX) / stride).toInt() + 1
        val minDRow = floor((-focalY - cellSize) / stride).toInt() - 1
        val maxDRow = ceil((viewportH - focalY) / stride).toInt() + 1

        val dstSizeInt = cellSize.roundToInt().coerceAtLeast(1)

        fun drawTileBitmap(asset: PhotoAsset, leftPx: Int, topPx: Int, alpha: Float) {
            if (alpha <= 0.01f) return
            val id = asset.id
            var bmp = state.localBitmapPool[id]
            if (bmp == null && id !in state.missingBitmapIds) {
                // Zero-allocation O(1) lookup (never build Coil MemoryCache string keys inside 120fps draw!).
                bmp = GridThumbPool.get(id) ?: MicroThumbCache.getCached(id)
                if (bmp != null) state.localBitmapPool[id] = bmp
                else state.missingBitmapIds.add(id)
            }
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
                    dstOffset = IntOffset(leftPx, topPx),
                    dstSize = IntSize(dstSizeInt, dstSizeInt),
                    alpha = alpha,
                    filterQuality = FilterQuality.Low,
                )
            } else {
                drawRect(
                    color = placeholderColor.copy(alpha = alpha),
                    topLeft = Offset(leftPx.toFloat(), topPx.toFloat()),
                    size = Size(cellSize, cellSize),
                )
            }
        }

        fun tryDrawDenseRowStrip(
            row: Int,
            cols: Int,
            focalCol: Int,
            topInt: Int,
            alpha: Float,
        ): Boolean {
            if (cols < 30 || spacing > 0.5f || row < 0 || alpha <= 0.01f) return false
            val start = row * cols
            if (start >= list.size) return false
            val count = min(cols, list.size - start)
            val stripKey = "${list[start].id}_${count}_$cols"
            val strip = MicroThumbCache.getCachedRowStrip(stripKey) ?: return false
            val usedFractionW = count.toFloat() / cols.toFloat()
            val srcW = (strip.width * usedFractionW).roundToInt().coerceAtLeast(1)
            val rowLeft = focalX + (0 - focalCol) * stride
            val rowWidth = (count * cellSize + (count - 1).coerceAtLeast(0) * spacing).roundToInt().coerceAtLeast(1)
            drawImage(
                image = strip,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(srcW, strip.height),
                dstOffset = IntOffset(rowLeft.roundToInt(), topInt),
                dstSize = IntSize(rowWidth, dstSizeInt),
                alpha = alpha,
                filterQuality = FilterQuality.Low,
            )
            return true
        }

        clipRect(0f, 0f, viewportW, viewportH) {
            for (dRow in minDRow..maxDRow) {
                val top = focalY + dRow * stride
                if (top + cellSize < 0f || top > viewportH) continue
                val topInt = top.roundToInt()

                val drewStripA = crossfadeA > 0.01f &&
                    tryDrawDenseRowStrip(focalRowA + dRow, colsA, focalColA, topInt, crossfadeA)
                val drewStripB = colsB != colsA && crossfadeB > 0.01f &&
                    tryDrawDenseRowStrip(focalRowB + dRow, colsB, focalColB, topInt, crossfadeB)
                val needA = !drewStripA && crossfadeA > 0.01f
                val needB = colsB != colsA && !drewStripB && crossfadeB > 0.01f
                if (!needA && !needB && (drewStripA || drewStripB)) continue

                for (dCol in minDCol..maxDCol) {
                    val left = focalX + dCol * stride
                    if (left + cellSize < 0f || left > viewportW) continue
                    val leftInt = left.roundToInt()

                    val idxA = if (needA || (colsA == colsB && !drewStripA)) {
                        val colA = focalColA + dCol
                        val rowA = focalRowA + dRow
                        if (colA in 0 until colsA && rowA >= 0) {
                            val i = rowA * colsA + colA
                            if (i in list.indices) i else -1
                        } else -1
                    } else -1

                    val idxB = if (needB) {
                        val colB = focalColB + dCol
                        val rowB = focalRowB + dRow
                        if (colB in 0 until colsB && rowB >= 0) {
                            val i = rowB * colsB + colB
                            if (i in list.indices) i else -1
                        } else -1
                    } else -1

                    if (idxA < 0 && idxB < 0) continue

                    if (colsA == colsB && idxA >= 0) {
                        drawTileBitmap(list[idxA], leftInt, topInt, 1f)
                    } else if (idxA == idxB) {
                        drawTileBitmap(list[idxA], leftInt, topInt, 1f)
                    } else {
                        if (idxA >= 0 && needA) {
                            drawTileBitmap(list[idxA], leftInt, topInt, crossfadeA)
                        }
                        if (idxB >= 0 && needB) {
                            drawTileBitmap(list[idxB], leftInt, topInt, crossfadeB)
                        }
                    }
                }
            }
        }
    }
}
