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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.neoruaa.glasmio.core.LocalGlassColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

internal val LocalReminderListDrag = compositionLocalOf<ReminderListDrag?> { null }
internal val LocalReminderRowBounds = compositionLocalOf<MutableMap<String, Rect>?> { null }
internal val LocalReminderDragIndent = compositionLocalOf<Dp?> { null }
internal val LocalReminderDragPreview = compositionLocalOf { false }

internal sealed class ReminderDragEntry {
    abstract val dragId: String
    abstract val sectionId: String?

    data class SectionHeader(
        override val dragId: String,
        override val sectionId: String?,
        val title: String,
        val draggable: Boolean = true,
        val collapsed: Boolean = false,
    ) : ReminderDragEntry()

    data class MainTask(
        override val dragId: String,
        val reminder: ListReminder,
        override val sectionId: String?,
        val sourceListId: String? = null,
    ) : ReminderDragEntry()

    data class SubTask(
        override val dragId: String,
        val subtask: ReminderSubtask,
        val parentId: String,
        override val sectionId: String?,
        val sourceListId: String? = null,
    ) : ReminderDragEntry()
}

internal data class AggregateDragDrop(
    val moving: ReminderDragEntry,
    val sourceListId: String?,
    val isSameView: Boolean,
    val targetEntry: ReminderDragEntry?,
    val dropAfter: Boolean,
    val targetSectionId: String?,
    val targetParentId: String?,
    val targetIndexInRest: Int,
    val rest: List<ReminderDragEntry>,
)

internal class ReminderListDrag {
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
    var activePointerId by mutableStateOf<PointerId?>(null)
    var sourceListId: String? = null
    var sourceAggregateId: String? = null
    var movingEntry: ReminderDragEntry? = null
    var sourceSectionData: Pair<ListSection, List<ListReminder>>? = null
    var list: UserList? = null
    var aggregateId by mutableStateOf<String?>(null)
    var sourceOnlyMode by mutableStateOf(false)
    var canNestInCurrentView: Boolean = true
    var entries: List<ReminderDragEntry> = emptyList()
    var bounds: Map<String, Rect> = emptyMap()
    var emptyListTargetRect: Rect? = null
    var homeDropTargets: Map<String, Rect> = emptyMap()
    var hoveredHomeListId by mutableStateOf<String?>(null)
    var onCommitList: (UserList) -> Unit = {}
    var onCommitAggregateMove: ((AggregateDragDrop) -> Unit)? = null
    var onDropToHomeList: ((String) -> Unit)? = null
    var onCreatedTopSection: ((String) -> Unit)? = null
    var onRemoveFromSource: (String, ReminderDragEntry) -> Unit = { _, _ -> }
    var lastOverlayIndent by mutableStateOf<Pair<String, Float>?>(null)

    private data class DragPlan(
        val moving: ReminderDragEntry,
        val blockIds: Set<String>,
        val rest: List<ReminderDragEntry>,
        val insertIndex: Int,
        val targetSectionId: String?,
        val targetParentId: String?,
        val hoverTargetId: String?,
        val targetId: String?,
        val sourceRect: Rect,
        val sourceHeight: Float,
        val dropCollapsedSectionId: String? = null,
    )

    val hoveredCollapsedSectionId: String?
        get() {
            if (id == null) return null
            return computePlan()?.dropCollapsedSectionId
        }

    val isDroppingIntoCollapsedSection: Boolean
        get() = hoveredHomeListId == null && hoveredCollapsedSectionId != null

    private fun isSameView(): Boolean =
        if (aggregateId != null) aggregateId == sourceAggregateId
        else list?.id != null && list?.id == sourceListId

    fun canDrag(rowId: String): Boolean {
        val entry = entries.firstOrNull { it.dragId == rowId } ?: return false
        if (rowId == "section:__others__") return false
        if (entry is ReminderDragEntry.SectionHeader && !entry.draggable) return false
        return true
    }

    val isPreviewIndented: Boolean
        get() {
            val plan = computePlan() ?: return false
            return when (plan.moving) {
                is ReminderDragEntry.SectionHeader -> false
                is ReminderDragEntry.MainTask ->
                    if (plan.insertIndex >= 0 || plan.hoverTargetId != null) plan.targetParentId != null
                    else false
                is ReminderDragEntry.SubTask ->
                    if (plan.insertIndex >= 0 || plan.hoverTargetId != null) plan.targetParentId != null
                    else true
            }
        }

    fun start(
        rowId: String,
        rect: Rect,
        pointer: Offset,
        row: @Composable BoxScope.() -> Unit,
        positions: Map<String, Rect>,
        pointerId: PointerId? = null,
    ) {
        val entry = entries.firstOrNull { it.dragId == rowId }
        id = rowId
        sourceListId = (entry as? ReminderDragEntry.MainTask)?.sourceListId
            ?: (entry as? ReminderDragEntry.SubTask)?.sourceListId
            ?: list?.id
        sourceAggregateId = aggregateId
        movingEntry = entry
        sourceSectionData = if (entry is ReminderDragEntry.SectionHeader && entry.sectionId != null) {
            val sec = list?.sections?.firstOrNull { it.id == entry.sectionId }
            if (sec != null) {
                sec to (list?.reminders?.filter { it.sectionId == sec.id } ?: emptyList())
            } else null
        } else null
        activePointerId = pointerId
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

    private fun canNestIntoParent(moving: ReminderDragEntry): Boolean {
        if (sourceOnlyMode || !canNestInCurrentView) return false
        return when (moving) {
            is ReminderDragEntry.SectionHeader -> false
            is ReminderDragEntry.SubTask -> true
            is ReminderDragEntry.MainTask -> moving.reminder.subtasks.isEmpty() && !moving.reminder.completed
        }
    }

    // Every visible row asks for its shift on each drag frame. Rebuilding the plan and scanning
    // all entries per row made dragging O(rows x entries); cache them per input set instead.
    private var planInputs: Array<Any?>? = null
    private var planCache: DragPlan? = null
    private var restIndexFor: DragPlan? = null
    private var restIndex: Map<String, Int> = emptyMap()
    private var entryIndexFor: List<ReminderDragEntry>? = null
    private var entryIndex: Map<String, Int> = emptyMap()
    private var signatureFor: List<ReminderDragEntry>? = null
    private var signature = 0

    /** Content hash of the entry ids, computed once per entries instance (cheap key for row animations). */
    val entriesSignature: Int
        get() {
            val e = entries
            if (e !== signatureFor) {
                var h = 1
                for (entry in e) h = 31 * h + entry.dragId.hashCode()
                signature = h
                signatureFor = e
            }
            return signature
        }

    private fun entryIndexOf(dragId: String): Int {
        val e = entries
        if (e !== entryIndexFor) {
            val map = HashMap<String, Int>(e.size * 2)
            e.forEachIndexed { i, entry -> map.putIfAbsent(entry.dragId, i) }
            entryIndex = map
            entryIndexFor = e
        }
        return entryIndex[dragId] ?: -1
    }

    private fun restIndexOf(plan: DragPlan, dragId: String): Int {
        if (plan !== restIndexFor) {
            val map = HashMap<String, Int>(plan.rest.size * 2)
            plan.rest.forEachIndexed { i, entry -> map.putIfAbsent(entry.dragId, i) }
            restIndex = map
            restIndexFor = plan
        }
        return restIndex[dragId] ?: -1
    }

    private fun computePlan(): DragPlan? {
        val inputs = arrayOf<Any?>(
            id, point, origin, grab, hovered, candidate, dropAfter, sourceOnlyMode, aggregateId,
            canNestInCurrentView, sourceListId, sourceAggregateId,
        )
        val previous = planInputs
        if (previous != null && previous.contentEquals(inputs) && sameRefs()) return planCache
        val plan = computePlanUncached()
        planInputs = inputs
        planEntriesRef = entries; planBoundsRef = bounds; planMovingRef = movingEntry; planListRef = list
        planCache = plan
        return plan
    }
    private var planEntriesRef: Any? = null
    private var planBoundsRef: Any? = null
    private var planMovingRef: Any? = null
    private var planListRef: Any? = null
    private fun sameRefs() = planEntriesRef === entries && planBoundsRef === bounds && planMovingRef === movingEntry && planListRef === list

    private fun computePlanUncached(): DragPlan? {
        val movingId = id ?: return null
        val moving = movingEntry ?: entries.firstOrNull { it.dragId == movingId } ?: return null
        val sourceRect = bounds[movingId] ?: origin
        val sourceHeight = sourceRect.height.takeIf { it > 0f } ?: origin.height
        if (sourceOnlyMode) {
            return DragPlan(
                moving = moving,
                blockIds = setOf(movingId),
                rest = entries,
                insertIndex = -1,
                targetSectionId = moving.sectionId,
                targetParentId = (moving as? ReminderDragEntry.SubTask)?.parentId,
                hoverTargetId = null,
                targetId = null,
                sourceRect = sourceRect,
                sourceHeight = sourceHeight,
            )
        }
        val isSameList = isSameView()
        val blockIds: Set<String> = if (!isSameList) {
            emptySet()
        } else when (moving) {
            is ReminderDragEntry.SectionHeader -> entries
                .filter { it.sectionId == moving.sectionId }
                .map { it.dragId }
                .toSet()
            is ReminderDragEntry.MainTask -> setOf(moving.dragId) + entries
                .filterIsInstance<ReminderDragEntry.SubTask>()
                .filter { it.parentId == moving.reminder.id }
                .map { it.dragId }
            is ReminderDragEntry.SubTask -> setOf(moving.dragId)
        }
        val rest = if (isSameList) entries.filter { it.dragId !in blockIds } else entries

        val hoveredEntry = hovered?.let { hid -> rest.firstOrNull { it.dragId == hid } }
        if (hoveredEntry is ReminderDragEntry.MainTask && canNestIntoParent(moving)) {
            val targetIdx = rest.indexOfFirst { it.dragId == hoveredEntry.dragId }
            return DragPlan(
                moving = moving,
                blockIds = blockIds,
                rest = rest,
                insertIndex = if (targetIdx >= 0) targetIdx + 1 else -1,
                targetSectionId = hoveredEntry.sectionId,
                targetParentId = hoveredEntry.reminder.id,
                hoverTargetId = hoveredEntry.dragId,
                targetId = hoveredEntry.dragId,
                sourceRect = sourceRect,
                sourceHeight = sourceHeight,
            )
        }

        val rawTarget = candidate?.let { cid -> rest.firstOrNull { it.dragId == cid } }
        if (rawTarget == null) {
            if (entries.isEmpty() && list != null && !sourceOnlyMode && !isSameList) {
                return DragPlan(moving, blockIds, rest, 0, null, null, null, "__empty__", sourceRect, sourceHeight)
            }
            return DragPlan(moving, blockIds, rest, -1, moving.sectionId, (moving as? ReminderDragEntry.SubTask)?.parentId, null, null, sourceRect, sourceHeight)
        }

        if (moving is ReminderDragEntry.SectionHeader) {
            val targetSecId = rawTarget.sectionId
            if (targetSecId == null) {
                if (!isSameList) {
                    val insertIdx = if (dropAfter) rest.size else 0
                    return DragPlan(moving, blockIds, rest, insertIdx, null, null, null, rawTarget.dragId, sourceRect, sourceHeight)
                }
                return DragPlan(moving, blockIds, rest, -1, moving.sectionId, null, null, null, sourceRect, sourceHeight)
            }
            val secStart = rest.indexOfFirst { it is ReminderDragEntry.SectionHeader && it.sectionId == targetSecId }
            if (secStart < 0) return DragPlan(moving, blockIds, rest, -1, moving.sectionId, null, null, null, sourceRect, sourceHeight)
            var secEnd = secStart + 1
            while (secEnd < rest.size && rest[secEnd].sectionId == targetSecId) secEnd++
            val insertIdx = if (dropAfter) secEnd else secStart
            return DragPlan(moving, blockIds, rest, insertIdx, targetSecId, null, null, rest[secStart].dragId, sourceRect, sourceHeight)
        }

        val targetIndex = rest.indexOfFirst { it.dragId == rawTarget.dragId }
        if (targetIndex < 0) return DragPlan(moving, blockIds, rest, -1, moving.sectionId, null, null, null, sourceRect, sourceHeight)

        val canNest = canNestIntoParent(moving)
        var dropCollapsedSectionId: String? = null
        val (insertIdx, targetSecId, targetParent) = when (rawTarget) {
            is ReminderDragEntry.SectionHeader -> {
                if (rawTarget.collapsed) {
                    val secRect = bounds[rawTarget.dragId]
                    val centerY = point.y - grab.y + origin.height / 2f
                    val aboveFirstDraggable = rawTarget.draggable && targetIndex == 0 && !dropAfter &&
                        secRect != null && centerY < secRect.top
                    if (aboveFirstDraggable) {
                        Triple(0, "__new_top_section__", null)
                    } else {
                        dropCollapsedSectionId = rawTarget.dragId
                        Triple(targetIndex + 1, rawTarget.sectionId, null)
                    }
                } else {
                    val effectiveDropAfter = if (!rawTarget.draggable && targetIndex == 0) true else dropAfter
                    if (effectiveDropAfter) {
                        Triple(targetIndex + 1, rawTarget.sectionId, null)
                    } else if (rawTarget.draggable && targetIndex == 0) {
                        Triple(0, "__new_top_section__", null)
                    } else {
                        val prevEntry = rest.getOrNull(targetIndex - 1)
                        val prevSec = prevEntry?.sectionId
                        Triple(targetIndex, prevSec, null)
                    }
                }
            }
            is ReminderDragEntry.MainTask -> {
                if (!dropAfter) {
                    Triple(targetIndex, rawTarget.sectionId, null)
                } else {
                    val hasVisibleSubs = rest.getOrNull(targetIndex + 1) is ReminderDragEntry.SubTask &&
                        (rest.getOrNull(targetIndex + 1) as? ReminderDragEntry.SubTask)?.parentId == rawTarget.reminder.id
                    if (hasVisibleSubs && canNest) {
                        Triple(targetIndex + 1, rawTarget.sectionId, rawTarget.reminder.id)
                    } else {
                        var i = targetIndex + 1
                        while (i < rest.size && (rest[i] as? ReminderDragEntry.SubTask)?.parentId == rawTarget.reminder.id) i++
                        Triple(i, rawTarget.sectionId, null)
                    }
                }
            }
            is ReminderDragEntry.SubTask -> {
                val baseParent = if (canNest) rawTarget.parentId else null
                if (!dropAfter) {
                    if (canNest) Triple(targetIndex, rawTarget.sectionId, baseParent)
                    else {
                        val pIdx = rest.indexOfFirst { it is ReminderDragEntry.MainTask && it.reminder.id == rawTarget.parentId }.coerceAtLeast(0)
                        Triple(pIdx, rawTarget.sectionId, null)
                    }
                } else {
                    val nextSub = rest.getOrNull(targetIndex + 1) as? ReminderDragEntry.SubTask
                    val isLastSub = nextSub == null || nextSub.parentId != rawTarget.parentId
                    val rawRect = bounds[rawTarget.dragId]
                    val origIdx = entries.indexOfFirst { it.dragId == moving.dragId }
                    val rawOrigIdx = entries.indexOfFirst { it.dragId == rawTarget.dragId }
                    val visualBottom = if (rawRect != null) {
                        if (rawOrigIdx > origIdx) rawRect.bottom - sourceHeight else rawRect.bottom
                    } else null
                    val centerY = point.y - grab.y + origin.height / 2f
                    val pulledOut = isLastSub && visualBottom != null && centerY > visualBottom
                    Triple(targetIndex + 1, rawTarget.sectionId, if (pulledOut) null else baseParent)
                }
            }
        }

        return DragPlan(moving, blockIds, rest, insertIdx, targetSecId, targetParent, null, rawTarget.dragId, sourceRect, sourceHeight, dropCollapsedSectionId)
    }

    fun shiftFor(rowId: String): Float {
        val plan = computePlan() ?: return 0f
        if (rowId in plan.blockIds || plan.insertIndex < 0) return 0f
        if (rowId !in bounds) return 0f
        val isSameList = isSameView()
        val origIdx = if (isSameList) entryIndexOf(plan.moving.dragId) else -1
        val rowOrigIdx = entryIndexOf(rowId)
        val rowRestIdx = restIndexOf(plan, rowId)
        if ((isSameList && origIdx < 0) || rowOrigIdx < 0 || rowRestIdx < 0) return 0f

        if (plan.dropCollapsedSectionId != null) {
            if (!isSameList) return 0f
            return if (rowOrigIdx > origIdx) -plan.sourceHeight else 0f
        }

        if (hovered != null && plan.hoverTargetId == hovered) {
            if (rowId == hovered) return 0f
            if (!isSameList) return if (rowRestIdx >= plan.insertIndex) plan.sourceHeight else 0f
            return when {
                rowRestIdx < plan.insertIndex && rowOrigIdx > origIdx -> -plan.sourceHeight
                rowRestIdx >= plan.insertIndex -> plan.sourceHeight
                else -> 0f
            }
        }

        if (!isSameList) {
            return if (rowRestIdx >= plan.insertIndex) plan.sourceHeight else 0f
        }

        return when {
            rowRestIdx < plan.insertIndex && rowOrigIdx > origIdx -> -plan.sourceHeight
            rowRestIdx >= plan.insertIndex && rowOrigIdx < origIdx -> plan.sourceHeight
            else -> 0f
        }
    }

    fun footerShiftForSection(sectionId: String?): Float {
        val plan = computePlan() ?: return 0f
        if (plan.insertIndex < 0) return 0f
        if (plan.moving is ReminderDragEntry.SectionHeader) {
            return sectionId?.let { shiftFor("section:$it") } ?: 0f
        }
        val secIndices = plan.rest.indices.filter { plan.rest[it].sectionId == sectionId }
        val lastInSec = secIndices.lastOrNull()
        val nextEntry = if (lastInSec != null) {
            plan.rest.drop(lastInSec + 1).firstOrNull { it.dragId in bounds }
        } else {
            val origIdx = entries.indexOfFirst { it.sectionId == sectionId }
            if (origIdx >= 0) {
                plan.rest.firstOrNull { entry ->
                    val eOrig = entries.indexOfFirst { it.dragId == entry.dragId }
                    eOrig > origIdx && entry.dragId in bounds
                }
            } else null
        }
        return nextEntry?.let { shiftFor(it.dragId) } ?: 0f
    }

    private fun visualBounds(key: String, original: Rect): Rect =
        original.translate(Offset(0f, shiftFor(key)))

    fun move(pointer: Offset) {
        point = pointer
        if (sourceOnlyMode) {
            hoveredHomeListId = null
            candidate = null
            hoverCandidate = null
            hovered = null
            dropAfter = false
            return
        }
        val hitHomeListId = homeDropTargets.entries.firstOrNull { (_, rect) -> rect.contains(pointer) }?.key
        if (hitHomeListId != null) {
            hoveredHomeListId = hitHomeListId
            candidate = null
            hoverCandidate = null
            hovered = null
            dropAfter = false
            return
        }
        if (list == null && aggregateId == null) {
            hoveredHomeListId = null
            candidate = null
            hoverCandidate = null
            hovered = null
            dropAfter = false
            return
        }
        hoveredHomeListId = null
        val center = pointer - grab + Offset(origin.width / 2f, origin.height / 2f)
        val moving = movingEntry ?: entries.firstOrNull { it.dragId == id } ?: return
        val isSameList = isSameView()
        val blockIds: Set<String> = if (!isSameList) {
            emptySet()
        } else when (moving) {
            is ReminderDragEntry.SectionHeader -> entries
                .filter { it.sectionId == moving.sectionId }
                .map { it.dragId }
                .toSet()
            is ReminderDragEntry.MainTask -> setOf(moving.dragId) + entries
                .filterIsInstance<ReminderDragEntry.SubTask>()
                .filter { it.parentId == moving.reminder.id }
                .map { it.dragId }
            is ReminderDragEntry.SubTask -> setOf(moving.dragId)
        }

        val visibleEntries = entries.mapNotNull { entry ->
            if (entry.dragId in blockIds) return@mapNotNull null
            val orig = bounds[entry.dragId] ?: return@mapNotNull null
            entry to visualBounds(entry.dragId, orig)
        }

        val canHover = canNestIntoParent(moving)
        val held = if (canHover) {
            hoverCandidate?.takeIf { hid ->
                val pair = visibleEntries.firstOrNull { it.first.dragId == hid }
                val rect = pair?.second
                pair?.first is ReminderDragEntry.MainTask && rect != null &&
                    center.y in (rect.top + rect.height * 0.20f)..(rect.bottom - rect.height * 0.20f)
            }
        } else null

        val nextHover = if (canHover) {
            held ?: visibleEntries
                .filter { (entry, area) ->
                    entry is ReminderDragEntry.MainTask &&
                        center.y in (area.top + area.height * 0.25f)..(area.bottom - area.height * 0.25f)
                }
                .minByOrNull { (_, area) -> abs(center.y - area.center.y) }
                ?.first?.dragId
        } else null

        hoverCandidate = nextHover

        if (hovered != null && hovered == nextHover) {
            candidate = hovered
            dropAfter = false
            return
        }

        if (moving is ReminderDragEntry.SectionHeader) {
            val sectionGroups = visibleEntries
                .filter { it.first.sectionId != null }
                .groupBy { it.first.sectionId!! }
                .values
                .map { group ->
                    val header = group.firstOrNull { it.first is ReminderDragEntry.SectionHeader }?.first ?: group.first().first
                    val top = group.minOf { it.second.top }
                    val bottom = group.maxOf { it.second.bottom }
                    Triple(header, top..bottom, group.size)
                }
            if (sectionGroups.isEmpty()) {
                val minRow = visibleEntries.minByOrNull { it.second.top }
                val maxRow = visibleEntries.maxByOrNull { it.second.bottom }
                when {
                    minRow != null && center.y <= minRow.second.center.y -> {
                        candidate = minRow.first.dragId
                        dropAfter = false
                    }
                    maxRow != null -> {
                        candidate = maxRow.first.dragId
                        dropAfter = true
                    }
                }
                return
            }
            val firstGroup = sectionGroups.first()
            val lastGroup = sectionGroups.last()
            when {
                center.y < firstGroup.second.start -> {
                    candidate = firstGroup.first.dragId
                    dropAfter = false
                    return
                }
                center.y > lastGroup.second.endInclusive -> {
                    candidate = lastGroup.first.dragId
                    dropAfter = true
                    return
                }
            }
            val direct = sectionGroups.firstOrNull { center.y in it.second }
                ?: sectionGroups.lastOrNull { center.y >= it.second.start }
                ?: firstGroup
            val origSecIdx = entries.indexOfFirst { it.dragId == moving.dragId }
            val targetSecIdx = entries.indexOfFirst { it.dragId == direct.first.dragId }
            val currentShift = shiftFor(direct.first.dragId)
            val top = direct.second.start
            val bottom = direct.second.endInclusive
            val height = (bottom - top).coerceAtLeast(1f)
            val threshold = when {
                direct.third == 1 && currentShift == 0f && origSecIdx > targetSecIdx -> top + height * 0.75f
                direct.third == 1 && currentShift == 0f && origSecIdx < targetSecIdx -> top + height * 0.25f
                else -> (top + bottom) / 2f
            }
            candidate = direct.first.dragId
            dropAfter = center.y >= threshold
            return
        }

        val hit = visibleEntries
            .filter { (_, rect) -> center.y in rect.top..rect.bottom }
            .minByOrNull { (_, rect) -> abs(center.y - rect.center.y) }

        if (hit != null) {
            candidate = hit.first.dragId
            dropAfter = center.y >= hit.second.center.y
            return
        }

        val minRow = visibleEntries.minByOrNull { it.second.top }
        val maxRow = visibleEntries.maxByOrNull { it.second.bottom }
        when {
            minRow != null && center.y < minRow.second.top -> {
                candidate = minRow.first.dragId
                dropAfter = false
            }
            maxRow != null && center.y > maxRow.second.bottom -> {
                candidate = maxRow.first.dragId
                dropAfter = true
            }
        }
    }

    fun settleDestination(): Offset {
        hoveredHomeListId?.let { homeId ->
            val targetRect = homeDropTargets[homeId]
            if (targetRect != null) {
                return Offset(
                    targetRect.center.x - origin.width / 2f + grab.x,
                    targetRect.center.y - origin.height / 2f + grab.y,
                )
            }
        }
        val plan = computePlan() ?: return Offset(origin.left + grab.x, origin.top + grab.y)
        plan.dropCollapsedSectionId?.let { collapsedId ->
            val secRect = bounds[collapsedId]?.translate(Offset(0f, shiftFor(collapsedId)))
            if (secRect != null) {
                return Offset(
                    secRect.center.x - origin.width / 2f + grab.x,
                    secRect.center.y - origin.height / 2f + grab.y,
                )
            }
        }
        if (plan.targetId == "__empty__") {
            val emptyRect = emptyListTargetRect
            if (emptyRect != null) {
                return Offset(emptyRect.left + grab.x, emptyRect.top + grab.y)
            }
        }
        if (hovered != null && plan.hoverTargetId == hovered) {
            val tRect = bounds[hovered] ?: plan.sourceRect
            val vTop = tRect.top + shiftFor(hovered!!)
            return Offset(origin.left + grab.x, vTop + tRect.height + grab.y)
        }
        if (plan.insertIndex < 0 || plan.targetId == null) {
            return Offset(plan.sourceRect.left + grab.x, plan.sourceRect.top + grab.y)
        }
        val visibleRest = plan.rest.mapIndexedNotNull { idx, entry ->
            val rect = bounds[entry.dragId] ?: return@mapIndexedNotNull null
            idx to (entry to rect)
        }
        val prev = visibleRest.lastOrNull { it.first < plan.insertIndex }?.second
        val next = visibleRest.firstOrNull { it.first >= plan.insertIndex }?.second
        val top = when {
            plan.moving is ReminderDragEntry.SectionHeader && next != null ->
                next.second.top + shiftFor(next.first.dragId) - plan.sourceHeight
            prev != null -> prev.second.bottom + shiftFor(prev.first.dragId)
            next != null -> next.second.top + shiftFor(next.first.dragId) - plan.sourceHeight
            else -> plan.sourceRect.top
        }
        val targetLeft = next?.second?.left ?: prev?.second?.left ?: origin.left
        return Offset(targetLeft + grab.x, top + grab.y)
    }

    fun finish() {
        if (sourceOnlyMode) return
        val homeTargetId = hoveredHomeListId
        if (homeTargetId != null) {
            onDropToHomeList?.invoke(homeTargetId)
            return
        }
        val plan = computePlan() ?: return
        if (plan.insertIndex < 0) return
        val aggregateCallback = onCommitAggregateMove
        if (aggregateId != null && aggregateCallback != null) {
            val rawTarget = plan.targetId?.let { tid -> plan.rest.firstOrNull { it.dragId == tid } }
            aggregateCallback(
                AggregateDragDrop(
                    moving = plan.moving,
                    sourceListId = sourceListId,
                    isSameView = isSameView(),
                    targetEntry = rawTarget,
                    dropAfter = dropAfter,
                    targetSectionId = plan.targetSectionId,
                    targetParentId = plan.targetParentId,
                    targetIndexInRest = plan.insertIndex,
                    rest = plan.rest,
                )
            )
            return
        }
        val currentList = list ?: return

        when (val moving = plan.moving) {
            is ReminderDragEntry.SectionHeader -> {
                val isSameList = currentList.id == sourceListId
                val sections = currentList.sections.toMutableList()
                val targetEntry = plan.rest.getOrNull(plan.insertIndex)
                val targetIdx = if (targetEntry?.sectionId == null) {
                    if (plan.insertIndex == 0 && !isSameList) 0 else sections.size
                } else {
                    sections.indexOfFirst { it.id == targetEntry.sectionId }.let { if (it < 0) sections.size else it }
                }
                if (isSameList) {
                    val movingSection = sections.firstOrNull { it.id == moving.sectionId } ?: return
                    sections.removeAll { it.id == moving.sectionId }
                    val adjustedIdx = if (targetEntry?.sectionId == null) {
                        sections.size
                    } else {
                        sections.indexOfFirst { it.id == targetEntry.sectionId }.let { if (it < 0) sections.size else it }
                    }
                    sections.add(adjustedIdx.coerceIn(0, sections.size), movingSection)
                    onCommitList(currentList.copy(sections = sections))
                } else {
                    val (movingSection, movedReminders) = sourceSectionData ?: return
                    sourceListId?.let { srcId -> onRemoveFromSource(srcId, moving) }
                    if (sections.none { it.id == movingSection.id }) {
                        sections.add(targetIdx.coerceIn(0, sections.size), movingSection)
                    }
                    val existingIds = currentList.reminders.map { it.id }.toSet()
                    val updatedReminders = currentList.reminders + movedReminders.filter { it.id !in existingIds }
                    onCommitList(
                        currentList.copy(
                            sections = sections,
                            reminders = updatedReminders,
                            count = updatedReminders.count { !it.completed },
                        )
                    )
                }
            }
            is ReminderDragEntry.MainTask, is ReminderDragEntry.SubTask -> {
                val isSameList = currentList.id == sourceListId
                if (!isSameList) {
                    sourceListId?.let { srcId -> onRemoveFromSource(srcId, moving) }
                }
                val committed = applyTaskMove(currentList, plan, isSameList = isSameList)
                onCommitList(committed)
            }
        }
    }

    private fun applyTaskMove(currentList: UserList, plan: DragPlan, isSameList: Boolean = true): UserList {
        val movingReminder: ListReminder
        val movingAsSubtask: ReminderSubtask?
        when (val m = plan.moving) {
            is ReminderDragEntry.MainTask -> {
                movingReminder = m.reminder
                movingAsSubtask = ReminderSubtask(
                    id = m.reminder.id,
                    title = m.reminder.title,
                    completed = m.reminder.completed,
                    details = m.reminder.copy(subtasks = emptyList()),
                )
            }
            is ReminderDragEntry.SubTask -> {
                val d = m.subtask.details
                movingReminder = (d ?: ListReminder(id = m.subtask.id, title = m.subtask.title, completed = m.subtask.completed)).copy(
                    id = m.subtask.id,
                    title = m.subtask.title,
                    completed = m.subtask.completed,
                    sectionId = plan.targetSectionId,
                    subtasks = emptyList(),
                )
                movingAsSubtask = m.subtask
            }
            is ReminderDragEntry.SectionHeader -> return currentList
        }

        // 1. Remove moving item from its original location if staying in the same list.
        // If the list was sorted automatically (e.g. title/due), materialize the current visual order
        // from plan.rest before switching to manual so other rows don't snap back to an old manual order.
        val baseReminders = if (isSameList && currentList.sort != "manual") {
            val visualOrderIds = plan.rest.filterIsInstance<ReminderDragEntry.MainTask>().map { it.reminder.id }
            val byId = currentList.reminders.associateBy { it.id }
            val visualIdSet = visualOrderIds.toSet()
            val orderedVisible = visualOrderIds.mapNotNull { byId[it] }
            val remainingHidden = currentList.reminders.filter { it.id !in visualIdSet }
            orderedVisible + remainingHidden
        } else {
            currentList.reminders
        }
        val cleanedReminders = if (!isSameList) {
            baseReminders
        } else baseReminders.mapNotNull { rem ->
            when (val m = plan.moving) {
                is ReminderDragEntry.MainTask -> if (rem.id == m.reminder.id) null else rem
                is ReminderDragEntry.SubTask -> if (rem.id == m.parentId) {
                    rem.copy(subtasks = rem.subtasks.filterNot { it.id == m.subtask.id })
                } else rem
                else -> rem
            }
        }
        val nextSort = if (isSameList && currentList.sort != "manual") "manual" else currentList.sort

        val targetParentId = plan.targetParentId
        if (targetParentId != null && movingAsSubtask != null) {
            // Insert as subtask of targetParentId at the exact subtask index
            val parentEntryIdx = plan.rest.indexOfFirst { it is ReminderDragEntry.MainTask && it.reminder.id == targetParentId }
            val subOffset = if (parentEntryIdx >= 0) (plan.insertIndex - parentEntryIdx - 1).coerceAtLeast(0) else 0
            val updated = cleanedReminders.map { rem ->
                if (rem.id != targetParentId) rem
                else {
                    val subs = rem.subtasks.toMutableList()
                    subs.add(subOffset.coerceIn(0, subs.size), movingAsSubtask)
                    rem.copy(subtasks = subs)
                }
            }
            return currentList.copy(reminders = updated, count = updated.count { !it.completed }, sort = nextSort)
        }

        // Insert as main task in cleanedReminders at the position corresponding to plan.insertIndex
        if (plan.targetSectionId == "__new_top_section__") {
            val newSection = ListSection(id = java.util.UUID.randomUUID().toString(), title = "")
            val result = cleanedReminders.toMutableList()
            result.add(0, movingReminder.copy(sectionId = newSection.id))
            onCreatedTopSection?.invoke(newSection.id)
            return currentList.copy(
                sections = listOf(newSection) + currentList.sections,
                reminders = result,
                count = result.count { !it.completed },
                sort = nextSort,
            )
        }
        val insertedReminder = movingReminder.copy(sectionId = plan.targetSectionId)
        val anchorEntry = plan.rest.drop(plan.insertIndex).firstOrNull { it is ReminderDragEntry.MainTask || it is ReminderDragEntry.SectionHeader }
        val result = cleanedReminders.toMutableList()
        val insertPos = when (anchorEntry) {
            is ReminderDragEntry.MainTask -> result.indexOfFirst { it.id == anchorEntry.reminder.id }.let { if (it < 0) result.size else it }
            is ReminderDragEntry.SectionHeader -> {
                val secOrder = currentList.sections.map { it.id } + listOf(null)
                val targetSecOrder = secOrder.indexOf(anchorEntry.sectionId)
                result.indexOfFirst { r ->
                    val rOrder = secOrder.indexOf(r.sectionId)
                    rOrder >= targetSecOrder
                }.let { if (it < 0) result.size else it }
            }
            else -> result.size
        }
        result.add(insertPos.coerceIn(0, result.size), insertedReminder)
        return currentList.copy(reminders = result, count = result.count { !it.completed }, sort = nextSort)
    }

    fun clear() {
        id = null
        activePointerId = null
        sourceListId = null
        sourceAggregateId = null
        movingEntry = null
        sourceSectionData = null
        candidate = null
        hoverCandidate = null
        hovered = null
        dropAfter = false
        content = null
        settling = false
        hoveredHomeListId = null
    }
}

@Composable
internal fun ReminderListDragOverlay(state: ReminderListDrag, rootOrigin: Offset) {
    val id = state.id ?: return
    val target = state.hoverCandidate
    val haptics = LocalHapticFeedback.current
    val initialIndent = remember(id) {
        if (state.entries.firstOrNull { it.dragId == id } is ReminderDragEntry.SubTask) 34.dp else 0.dp
    }
    var targetIndent by remember(id) { mutableStateOf(initialIndent) }
    targetIndent = if (state.isPreviewIndented) 34.dp else 0.dp
    val animatedIndent by animateDpAsState(
        targetValue = targetIndent,
        animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        label = "reminderDragIndent",
    )
    SideEffect {
        state.lastOverlayIndent = id to animatedIndent.value.coerceAtLeast(0f)
    }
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
    val droppingIntoCollapsed = state.settling && state.isDroppingIntoCollapsedSection
    val droppingIntoHome = state.settling && state.hoveredHomeListId != null
    val appleEaseOut = remember { androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val layerAlpha by animateFloatAsState(
        targetValue = when {
            droppingIntoHome || droppingIntoCollapsed -> 0f
            state.settling -> 1f
            else -> 0.96f
        },
        animationSpec = if (droppingIntoCollapsed) {
            tween(durationMillis = 250, easing = appleEaseOut)
        } else {
            tween(durationMillis = 160)
        },
        label = "reminderDragLayerAlpha",
    )
    val overlayScale by animateFloatAsState(
        targetValue = when {
            droppingIntoCollapsed -> 0.38f
            droppingIntoHome -> 0.65f
            else -> 1f
        },
        animationSpec = if (droppingIntoCollapsed) {
            spring(dampingRatio = 0.86f, stiffness = 360f)
        } else {
            tween(durationMillis = 160)
        },
        label = "reminderDragHomeDropScale",
    )
    val bgAlpha by animateFloatAsState(
        targetValue = if (state.settling) 1f else 0.88f,
        animationSpec = tween(durationMillis = 160),
        label = "reminderDragBgAlpha",
    )
    val shadowScale by animateFloatAsState(
        targetValue = if (state.settling) 0f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "reminderDragShadowAlpha",
    )
    val content = state.content ?: return
    val density = LocalDensity.current
    val colors = LocalGlassColors.current
    val width = with(density) { state.origin.width.toDp() }
    val height = with(density) { state.origin.height.toDp() }
    val pixel = LocalReminderPixel.current
    if (pixel != null) {
        val cell = cellPx(2.dp)
        Box(
            Modifier
                .offset {
                    IntOffset(
                        (state.point.x - state.grab.x - rootOrigin.x).roundToInt(),
                        (state.point.y - state.grab.y - rootOrigin.y).roundToInt(),
                    )
                }
                .size(width, height)
                .zIndex(30f)
                .graphicsLayer { clip = false; alpha = layerAlpha; scaleX = overlayScale; scaleY = overlayScale }
                .drawBehind { drawPixelCard(cell, pixel) }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(
                LocalReminderDragPreview provides true,
                LocalReminderListDrag provides null,
                LocalReminderDragIndent provides animatedIndent.coerceAtLeast(0.dp),
            ) { content() }
        }
        return
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .offset {
                IntOffset(
                    (state.point.x - state.grab.x - rootOrigin.x).roundToInt(),
                    (state.point.y - state.grab.y - rootOrigin.y).roundToInt(),
                )
            }
            .size(width, height)
            .zIndex(30f)
            .graphicsLayer { clip = false; alpha = layerAlpha; scaleX = overlayScale; scaleY = overlayScale; outsets = LayerOutsets(48.dp, 48.dp, 48.dp, 48.dp) }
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
            .background((if (colors.isDark) Color(0xFF3A3A3C) else colors.elevatedBackground).copy(alpha = bgAlpha))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalReminderDragPreview provides true,
            LocalReminderListDrag provides null,
            LocalReminderDragIndent provides animatedIndent.coerceAtLeast(0.dp),
        ) { content() }
    }
}
