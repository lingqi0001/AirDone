package com.todo.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.neoruaa.glasmio.core.LocalGlassColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

internal val LocalHomeListDrag = compositionLocalOf<HomeListDrag?> { null }
internal val LocalUserListIndent = compositionLocalOf<androidx.compose.ui.unit.Dp?> { null }

internal class HomeListDrag {
    var id by mutableStateOf<String?>(null)
    var point by mutableStateOf(Offset.Zero)
    var origin by mutableStateOf(Rect.Zero)
    var grab by mutableStateOf(Offset.Zero)
    var content by mutableStateOf<(@Composable BoxScope.() -> Unit)?>(null)
    var candidate by mutableStateOf<String?>(null)
    var hoverCandidate by mutableStateOf<String?>(null)
    var hovered by mutableStateOf<String?>(null)
    var dropAfter by mutableStateOf(false)
    var settling by mutableStateOf(false)
    var items: List<UserList> = emptyList()
    var bounds: Map<String, Rect> = emptyMap()
    var onReorder: (List<UserList>) -> Unit = {}
    var onCreate: (UserList, UserList) -> Unit = { _, _ -> }
    /** False for flat lists: rows only reorder, never merge into a group. */
    var groupingEnabled: Boolean = true
    /**
     * Keeps [bounds] frozen at their drag-start positions. Used when the host reflows the layout
     * during the drag (cards growing/shrinking) so hit-testing keeps using one stable geometry.
     */
    var freezeBounds: Boolean = false
    /** Per-row layout movement the host already applies; subtracted from the row's drag shift. */
    var rowShiftCorrection: (String) -> Float = { 0f }
    var lastOverlayIndent by mutableStateOf<Pair<String, Float>?>(null)

    val isPreviewIndented: Boolean
        get() {
            val plan = computePlan() ?: return false
            if (plan.moving.isGroup) return false
            return if (plan.insertIndex >= 0) plan.targetParent != null
            else plan.moving.parentGroupId != null
        }

    private data class DragPlan(
        val moving: UserList,
        val block: List<UserList>,
        val rest: List<UserList>,
        val insertIndex: Int,
        val targetParent: String?,
        val createGroupWith: UserList?,
        val targetId: String?,
        val sourceRect: Rect,
        val sourceHeight: Float,
    )

    fun start(rowId: String, rect: Rect, pointer: Offset, row: @Composable BoxScope.() -> Unit, positions: Map<String, Rect>) {
        id = rowId
        origin = rect
        point = pointer
        grab = pointer - rect.topLeft
        content = row
        bounds = positions.toMap()
        candidate = null
        hoverCandidate = null
        hovered = null
        dropAfter = false
        settling = false
    }

    private fun computePlan(): DragPlan? {
        val movingId = id ?: return null
        val moving = items.firstOrNull { it.id == movingId } ?: return null
        val block = if (moving.isGroup) items.filter { it.id == moving.id || it.parentGroupId == moving.id } else listOf(moving)
        val blockIds = block.map { it.id }.toSet()
        val rest = items.filter { it.id !in blockIds }
        val sourceRect = bounds[movingId] ?: origin
        val sourceBottom = if (moving.isGroup) {
            bounds.entries
                .filter { (k, _) -> k in blockIds }
                .maxOfOrNull { it.value.bottom }
                ?.coerceAtLeast(sourceRect.bottom)
                ?: sourceRect.bottom
        } else {
            sourceRect.bottom
        }
        val sourceHeight = (sourceBottom - sourceRect.top).coerceAtLeast(origin.height)

        val canGroup = groupingEnabled && !moving.isGroup && !moving.id.startsWith("smart-row:")
        val hoveredTarget = if (canGroup) hovered?.let { hid -> rest.firstOrNull { it.id == hid && !it.id.startsWith("smart-row:") } } else null
        if (hoveredTarget != null) {
            if (!hoveredTarget.isGroup) {
                return DragPlan(
                    moving = moving,
                    block = block,
                    rest = rest,
                    insertIndex = -1,
                    targetParent = null,
                    createGroupWith = hoveredTarget,
                    targetId = hoveredTarget.id,
                    sourceRect = sourceRect,
                    sourceHeight = sourceHeight,
                )
            } else {
                val targetIndex = rest.indexOfFirst { it.id == hoveredTarget.id }
                return DragPlan(
                    moving = moving,
                    block = block,
                    rest = rest,
                    insertIndex = if (targetIndex >= 0) targetIndex + 1 else -1,
                    targetParent = hoveredTarget.id,
                    createGroupWith = null,
                    targetId = hoveredTarget.id,
                    sourceRect = sourceRect,
                    sourceHeight = sourceHeight,
                )
            }
        }

        val rawTarget = candidate?.let { cid -> rest.firstOrNull { it.id == cid } }
            ?: return DragPlan(moving, block, rest, -1, null, null, null, sourceRect, sourceHeight)

        if (moving.isGroup) {
            val target = if (rawTarget.parentGroupId != null) {
                rest.firstOrNull { it.id == rawTarget.parentGroupId } ?: rawTarget
            } else {
                rawTarget
            }
            val targetIndex = rest.indexOfFirst { it.id == target.id }
            if (targetIndex < 0) return DragPlan(moving, block, rest, -1, null, null, null, sourceRect, sourceHeight)
            val after = if (target.id != rawTarget.id) {
                val tTop = bounds[target.id]?.top ?: point.y
                val tBottom = bounds.entries
                    .filter { (k, _) -> rest.any { it.id == k && it.parentGroupId == target.id } }
                    .maxOfOrNull { it.value.bottom }
                    ?: bounds[target.id]?.bottom
                    ?: tTop
                val centerY = point.y - grab.y + origin.height / 2f
                centerY >= (tTop + tBottom) / 2f
            } else {
                dropAfter
            }
            val insertIndex = if (after && target.isGroup) {
                var i = targetIndex + 1
                while (i < rest.size && rest[i].parentGroupId == target.id) i++
                i
            } else {
                targetIndex + if (after) 1 else 0
            }
            return DragPlan(moving, block, rest, insertIndex, null, null, target.id, sourceRect, sourceHeight)
        }

        val targetIndex = rest.indexOfFirst { it.id == rawTarget.id }
        if (targetIndex < 0) return DragPlan(moving, block, rest, -1, null, null, null, sourceRect, sourceHeight)

        val (insertIndex, parent) = if (rawTarget.isGroup) {
            if (!dropAfter) {
                targetIndex to null
            } else {
                val isExpanded = rest.any { it.parentGroupId == rawTarget.id && it.id in bounds }
                if (isExpanded) {
                    (targetIndex + 1) to rawTarget.id
                } else {
                    var i = targetIndex + 1
                    while (i < rest.size && rest[i].parentGroupId == rawTarget.id) i++
                    i to null
                }
            }
        } else {
            val idx = targetIndex + if (dropAfter) 1 else 0
            val baseParent = rawTarget.parentGroupId
            val pulledOutAtBottom = if (dropAfter && baseParent != null) {
                val isLastInGroup = rest.getOrNull(targetIndex + 1)?.parentGroupId != baseParent
                val rawRect = bounds[rawTarget.id]
                val origIdx = items.indexOfFirst { it.id == moving.id }
                val rawOrigIdx = items.indexOfFirst { it.id == rawTarget.id }
                val visualBottom = if (rawRect != null) {
                    if (rawOrigIdx > origIdx) rawRect.bottom - sourceHeight else rawRect.bottom
                } else null
                val centerY = point.y - grab.y + origin.height / 2f
                isLastInGroup && visualBottom != null && centerY > visualBottom
            } else {
                false
            }
            idx to if (pulledOutAtBottom) null else baseParent
        }

        return DragPlan(moving, block, rest, insertIndex, parent, null, rawTarget.id, sourceRect, sourceHeight)
    }

    fun shiftFor(rowId: String): Float {
        val plan = computePlan() ?: return 0f
        if (rowId == plan.moving.id || plan.block.any { it.id == rowId }) return 0f
        if (plan.insertIndex < 0) return 0f
        val rowRect = bounds[rowId] ?: return 0f
        val targetRect = plan.targetId?.let { bounds[it] } ?: plan.sourceRect
        val sameColumn = abs(plan.sourceRect.center.x - targetRect.center.x) <= plan.sourceRect.width / 2f
        val rowInSourceCol = abs(rowRect.center.x - plan.sourceRect.center.x) <= plan.sourceRect.width / 2f
        val rowInTargetCol = abs(rowRect.center.x - targetRect.center.x) <= targetRect.width / 2f
        val origIdx = items.indexOfFirst { it.id == plan.moving.id }
        val rowOrigIdx = items.indexOfFirst { it.id == rowId }
        val rowRestIdx = plan.rest.indexOfFirst { it.id == rowId }
        if (origIdx < 0 || rowOrigIdx < 0 || rowRestIdx < 0) return 0f

        // When hovering over a group to drop into it, keep the group header stationary
        // under the pointer and open the gap right below it.
        if (hovered != null && plan.targetParent == hovered) {
            if (rowId == hovered) return 0f
            return if (sameColumn) {
                if (!rowInSourceCol) 0f
                else if (rowRestIdx < plan.insertIndex && rowOrigIdx > origIdx) -plan.sourceHeight
                else if (rowRestIdx >= plan.insertIndex && rowOrigIdx < origIdx) plan.sourceHeight
                else if (rowRestIdx >= plan.insertIndex && rowOrigIdx > origIdx) plan.sourceHeight
                else 0f
            } else {
                when {
                    rowInSourceCol && rowOrigIdx > origIdx -> -plan.sourceHeight
                    rowInTargetCol && rowRestIdx >= plan.insertIndex -> plan.sourceHeight
                    else -> 0f
                }
            }
        }

        return if (sameColumn) {
            if (!rowInSourceCol) 0f
            else if (rowRestIdx < plan.insertIndex && rowOrigIdx > origIdx) -plan.sourceHeight
            else if (rowRestIdx >= plan.insertIndex && rowOrigIdx < origIdx) plan.sourceHeight
            else 0f
        } else {
            when {
                rowInSourceCol && rowOrigIdx > origIdx -> -plan.sourceHeight
                rowInTargetCol && rowRestIdx >= plan.insertIndex -> plan.sourceHeight
                else -> 0f
            }
        }
    }

    private fun visualBounds(key: String, original: Rect): Rect =
        original.translate(Offset(0f, shiftFor(key)))

    fun move(pointer: Offset) {
        point = pointer
        val center = pointer - grab + Offset(origin.width / 2f, origin.height / 2f)
        val moving = items.firstOrNull { it.id == id } ?: return
        val blockIds = if (moving.isGroup) {
            items.filter { it.id == moving.id || it.parentGroupId == moving.id }.map { it.id }.toSet()
        } else {
            setOf(moving.id)
        }

        val visibleEntries = bounds.entries.mapNotNull { (key, original) ->
            val row = items.firstOrNull { it.id == key }
            if (row == null || key in blockIds) null
            else key to visualBounds(key, original)
        }

        val canGroup = !moving.isGroup && groupingEnabled && !moving.id.startsWith("smart-row:")
        val held = if (canGroup) {
            hoverCandidate?.takeIf { hid ->
                !hid.startsWith("smart-row:") && visibleEntries.firstOrNull { it.first == hid }?.second?.let { rect ->
                    center.x in rect.left..rect.right &&
                        center.y in (rect.top + rect.height * 0.20f)..(rect.bottom - rect.height * 0.20f)
                } == true
            }
        } else null

        val nextHover = if (canGroup) {
            held ?: visibleEntries
                .filter { (key, area) ->
                    !key.startsWith("smart-row:") &&
                        center.x in area.left..area.right &&
                        center.y in (area.top + area.height * 0.25f)..(area.bottom - area.height * 0.25f)
                }
                .minByOrNull { (_, area) -> abs(center.y - area.center.y) }
                ?.first
        } else null

        hoverCandidate = nextHover

        if (hovered != null && hovered == nextHover) {
            candidate = hovered
            dropAfter = false
            return
        }
        if (nextHover != null) {
            return
        }

        val hit = visibleEntries
            .filter { (_, rect) -> center.x in rect.left..rect.right && center.y in rect.top..rect.bottom }
            .minByOrNull { (_, rect) -> abs(center.y - rect.center.y) }

        if (hit != null) {
            candidate = hit.first
            dropAfter = center.y >= hit.second.center.y
            return
        }

        val columnRows = visibleEntries.filter { (_, rect) -> center.x in rect.left..rect.right }
        if (columnRows.isNotEmpty()) {
            val minRow = columnRows.minByOrNull { it.second.top }
            val maxRow = columnRows.maxByOrNull { it.second.bottom }
            when {
                minRow != null && center.y < minRow.second.top -> {
                    candidate = minRow.first
                    dropAfter = false
                }
                maxRow != null && center.y > maxRow.second.bottom -> {
                    candidate = maxRow.first
                    dropAfter = true
                }
            }
        }
    }

    fun finish() {
        val plan = computePlan() ?: return
        if (plan.createGroupWith != null) {
            onCreate(plan.moving, plan.createGroupWith)
            return
        }
        if (plan.insertIndex < 0) return
        val adjusted = if (plan.moving.isGroup) {
            plan.block
        } else {
            listOf(plan.moving.copy(parentGroupId = plan.targetParent))
        }
        val updated = plan.rest.toMutableList()
        updated.addAll(plan.insertIndex.coerceIn(0, updated.size), adjusted)
        items = updated
        onReorder(updated)
    }

    fun settleDestination(): Offset {
        val plan = computePlan() ?: return Offset(origin.left + grab.x, origin.top + grab.y)
        if (plan.createGroupWith != null) {
            val tRect = bounds[plan.createGroupWith.id] ?: plan.sourceRect
            val vTop = tRect.top + shiftFor(plan.createGroupWith.id)
            return Offset(tRect.left + grab.x, vTop + grab.y)
        }
        if (hovered != null && plan.targetParent == hovered) {
            val tRect = bounds[hovered] ?: plan.sourceRect
            val vTop = tRect.top + shiftFor(hovered!!)
            return Offset(tRect.left + grab.x, vTop + tRect.height + grab.y)
        }
        if (plan.insertIndex < 0 || plan.targetId == null) {
            return Offset(plan.sourceRect.left + grab.x, plan.sourceRect.top + grab.y)
        }
        val targetRect = bounds[plan.targetId] ?: plan.sourceRect
        val colRows = plan.rest.mapIndexedNotNull { idx, row ->
            val rect = bounds[row.id] ?: return@mapIndexedNotNull null
            if (abs(rect.center.x - targetRect.center.x) <= targetRect.width / 2f) idx to (row to rect)
            else null
        }
        val prev = colRows.lastOrNull { it.first < plan.insertIndex }?.second
        val next = colRows.firstOrNull { it.first >= plan.insertIndex }?.second
        val top = when {
            prev != null -> prev.second.bottom + shiftFor(prev.first.id)
            next != null -> next.second.top + shiftFor(next.first.id) - plan.sourceHeight
            else -> plan.sourceRect.top
        }
        return Offset(targetRect.left + grab.x, top + grab.y)
    }

    fun clear() {
        id = null
        candidate = null
        hoverCandidate = null
        hovered = null
        dropAfter = false
        content = null
        settling = false
    }
}

@Composable
internal fun HomeListDragOverlay(state: HomeListDrag, rootOrigin: () -> Offset) {
    val id = state.id ?: return
    val target = state.hoverCandidate
    val haptics = LocalHapticFeedback.current
    val initialIndent = remember(id) {
        if (state.items.firstOrNull { it.id == id }?.parentGroupId != null) 16.dp else 0.dp
    }
    var targetIndent by remember(id) { mutableStateOf(initialIndent) }
    targetIndent = if (state.isPreviewIndented) 16.dp else 0.dp
    val animatedIndent by animateDpAsState(
        targetValue = targetIndent,
        animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        label = "homeListDragIndent",
    )
    SideEffect {
        state.lastOverlayIndent = id to animatedIndent.value.coerceAtLeast(0f)
    }
    val layerAlpha by animateFloatAsState(
        targetValue = if (state.settling) 1f else 0.96f,
        animationSpec = tween(durationMillis = 160),
        label = "homeListDragLayerAlpha",
    )
    val bgAlpha by animateFloatAsState(
        targetValue = if (state.settling) 1f else 0.88f,
        animationSpec = tween(durationMillis = 160),
        label = "homeListDragBgAlpha",
    )
    val shadowScale by animateFloatAsState(
        targetValue = if (state.settling) 0f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "homeListDragShadowAlpha",
    )
    LaunchedEffect(id, target, state.settling) {
        if (!state.settling) {
            state.hovered = null
            if (target != null) {
                delay(350)
                state.hovered = target
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }
    val content = state.content ?: return
    val density = LocalDensity.current
    val colors = LocalGlassColors.current
    val width = with(density) { state.origin.width.toDp() }
    val height = with(density) { state.origin.height.toDp() }
    val shape = RoundedCornerShape(14.dp)
    val px = LocalPixelControlsPalette.current ?: LocalReminderPixel.current
    if (px != null) {
        val u = cellPx(2.dp)
        Box(
            Modifier
                .offset {
                    val origin = rootOrigin()
                    // Keep the panel aligned with its actual list slot at handoff.
                    IntOffset(
                        (state.point.x - state.grab.x - origin.x).roundToInt(),
                        (state.point.y - state.grab.y - origin.y).roundToInt(),
                    )
                }
                .size(width, height)
                .zIndex(30f)
                .graphicsLayer { clip = false; alpha = layerAlpha }
                .drawBehind {
                    val uf = u.toFloat()
                    val w = kotlin.math.floor(size.width / uf).toInt()
                    val h = kotlin.math.floor(size.height / uf).toInt()
                    if (shadowScale > 0f) drawRect(px.shadow.copy(alpha = 0.35f * shadowScale), androidx.compose.ui.geometry.Offset(2 * uf, 3 * uf), androidx.compose.ui.geometry.Size(w * uf, h * uf))
                    drawPixelPanel(uf, 0f, 0f, w, h, px.panel, px.panelHi, px.panelShade, px.outline)
                },
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(
                LocalUserListPreview provides true,
                LocalHomeListDrag provides null,
                LocalUserListIndent provides animatedIndent.coerceAtLeast(0.dp),
            ) { content() }
        }
        return
    }
    Box(
        Modifier
            .offset {
                val origin = rootOrigin()
                IntOffset(
                    (state.point.x - state.grab.x - origin.x).roundToInt(),
                    (state.point.y - state.grab.y - origin.y).roundToInt(),
                )
            }
            .size(width, height)
            .zIndex(30f)
            .graphicsLayer { clip = false; alpha = layerAlpha; outsets = LayerOutsets(48.dp, 48.dp, 48.dp, 48.dp) }
            .drawBehind {
                val baseShadow = if (colors.isDark) 100 else 55
                val shadowAlpha = (baseShadow * shadowScale).roundToInt().coerceIn(0, 255)
                if (shadowAlpha > 0) {
                    drawIntoCanvas { canvas ->
                        val paint = androidx.compose.ui.graphics.Paint().asFrameworkPaint().apply {
                            isAntiAlias = true
                            color = android.graphics.Color.argb(shadowAlpha, 0, 0, 0)
                            maskFilter = android.graphics.BlurMaskFilter(18.dp.toPx(), android.graphics.BlurMaskFilter.Blur.NORMAL)
                        }
                        canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, 14.dp.toPx(), 14.dp.toPx(), paint)
                    }
                }
            }
            .clip(shape)
            .background((if (colors.isDark) Color(0xFF3A3A3C) else colors.elevatedBackground).copy(alpha = bgAlpha)),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalUserListPreview provides true,
            LocalHomeListDrag provides null,
            LocalUserListIndent provides animatedIndent.coerceAtLeast(0.dp),
        ) { content() }
    }
}
