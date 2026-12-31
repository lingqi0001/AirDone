package com.todo.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import kotlin.math.roundToInt
import kotlin.math.floor
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

internal val LocalListEditDragPosition = compositionLocalOf<MutableState<Offset?>?> { null }
internal class EditCrossDragState {
    var source by mutableStateOf<String?>(null)
    var point by mutableStateOf<Offset?>(null)
    var userBounds by mutableStateOf<Rect?>(null)
    var smartBounds by mutableStateOf<Rect?>(null)
    var grabOffset by mutableStateOf(Offset.Zero)
    var rowWidth by mutableFloatStateOf(0f)
    var overlay by mutableStateOf<(@Composable RowScope.() -> Unit)?>(null)
    var userIndex by mutableIntStateOf(-1)
    var smartIndex by mutableIntStateOf(-1)
    var draggedId by mutableStateOf<String?>(null)
    var hoveredUserListId by mutableStateOf<String?>(null)
    var previewItem by mutableStateOf<UserList?>(null)
    // The settle flight uses its own point so hit-testing/highlighting keeps working
    // off the last real drag point instead of chasing the animation.
    var settlePoint by mutableStateOf<Offset?>(null)
}
internal val LocalEditCrossDrag = compositionLocalOf<EditCrossDragState?> { null }
internal const val EditDragHandleTag = "edit-drag-handle"

/** Drag input stays in one stationary group; the lifted row is a separate overlay. */
@Composable
internal fun UserListDragGroup(
    items: List<UserList>,
    onReorder: (List<UserList>) -> Unit,
    onPin: (UserList, Int) -> Unit,
    onCreateGroup: (UserList, UserList) -> Unit,
    pinTarget: Rect?,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.(UserList) -> Unit,
) {
    val crossDrag = LocalEditCrossDrag.current
    val scope = rememberCoroutineScope()
    val pinnableContainer = LocalPinnableContainer.current
    var pinHandle by remember { mutableStateOf<PinnableContainer.PinnedHandle?>(null) }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val colors = LocalGlassColors.current
    val height = with(density) { 52.dp.toPx() }
    var groupBounds by remember { mutableStateOf(Rect.Zero) }
    val rowBounds = remember { mutableStateMapOf<String, Rect>() }
    var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dragged by remember { mutableStateOf<UserList?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var grabY by remember { mutableFloatStateOf(0f) }
    var reorderGeneration by remember { mutableIntStateOf(0) }
    var stableToIndex by remember { mutableIntStateOf(-1) }
    val currentItems by rememberUpdatedState(items)
    val currentReorder by rememberUpdatedState(onReorder)
    val currentPin by rememberUpdatedState(onPin)
    val currentCreateGroup by rememberUpdatedState(onCreateGroup)
    val currentPinTarget by rememberUpdatedState(pinTarget)
    val scrollLock = LocalListSwipeDragging.current
    val dragPosition = LocalListEditDragPosition.current
    DisposableEffect(Unit) { onDispose { pinHandle?.release(); scrollLock?.value = false; dragPosition?.value = null; if (crossDrag?.source?.startsWith("user") == true) { crossDrag.settlePoint = null; crossDrag.source = null; crossDrag.point = null } } }

    fun dropPoint(): Offset = Offset(groupBounds.center.x, pointer.y - grabY + height / 2f)
    fun pinHit(target: Rect): Boolean =
        dropPoint().y in target.top..target.bottom
    fun insertionIndex(): Int {
        val remaining = currentItems.filter { it.id != dragged?.id }
        return floor((dropPoint().y - groupBounds.top) / height).toInt().coerceIn(0, remaining.size)
    }
    fun destinationParent(): String? {
        val remaining = currentItems.filter { it.id != dragged?.id }
        val previous = remaining.getOrNull((stableToIndex.takeIf { it >= 0 } ?: insertionIndex()) - 1)
        val parent = if (previous?.isGroup == true) previous.id else previous?.parentGroupId
        return parent.takeIf { it == dragged?.parentGroupId }
    }
    val isPinTarget = dragged?.isGroup == false && pinTarget?.let(::pinHit) == true
    val slotPosition = (dropPoint().y - groupBounds.top) / height
    val slotIndex = floor(slotPosition).toInt()
    val remainingCount = (items.size - if (dragged != null) 1 else 0).coerceAtLeast(0)
    val currentToIndex = if (dragged == null || isPinTarget) {
        -1
    } else {
        val base = if (stableToIndex in 0..remainingCount) stableToIndex else insertionIndex()
        var next = base
        while (next < remainingCount && slotPosition >= next + 1.08f) next++
        while (next > 0 && slotPosition <= next - 0.08f) next--
        next.coerceIn(0, remainingCount)
    }
    SideEffect { stableToIndex = currentToIndex }
    var lastHapticIndex by remember(dragged?.id) { mutableIntStateOf(-1) }
    LaunchedEffect(dragged?.id, currentToIndex) {
        if (dragged != null && currentToIndex >= 0) {
            if (lastHapticIndex >= 0 && lastHapticIndex != currentToIndex) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            lastHapticIndex = currentToIndex
        }
    }
    // Hit-test the item visually occupying slotIndex (the gap at currentToIndex has no item).
    val visualItemAtSlot = if (dragged != null && !isPinTarget && slotIndex != currentToIndex) {
        val remaining = items.filter { it.id != dragged?.id }
        val remIndex = if (slotIndex < currentToIndex) slotIndex else slotIndex - 1
        remaining.getOrNull(remIndex)
    } else null
    val candidate = if (dragged != null && dragged?.isGroup == false && !isPinTarget) {
        val y = dropPoint().y
        items.firstOrNull { row ->
            val index = items.indexOfFirst { it.id == row.id }
            val top = groupBounds.top + index * height
            row.id != dragged?.id && y in (top + height * .20f)..(top + height * .80f)
        }
    } else null
    val incomingY = crossDrag?.point?.let { it.y - (crossDrag?.grabOffset?.y ?: 0f) + height / 2f }
    val acceptsPinnedDrag = crossDrag?.source == "smartPinned" && incomingY != null && incomingY in groupBounds.top..groupBounds.bottom
    var stableIncomingIndex by remember { mutableIntStateOf(-1) }
    val pinnedSlotPosition = if (acceptsPinnedDrag) (incomingY!! - groupBounds.top) / height else -1f
    val pinnedSlotIndex = if (acceptsPinnedDrag) floor(pinnedSlotPosition).toInt() else -1
    val incomingIndex = if (!acceptsPinnedDrag) {
        -1
    } else {
        val base = if (stableIncomingIndex in 0..items.size) stableIncomingIndex else pinnedSlotIndex.coerceIn(0, items.size)
        var next = base
        while (next < items.size && pinnedSlotPosition >= next + 1.55f) next++
        while (next > 0 && pinnedSlotPosition <= next - 0.55f) next--
        next.coerceIn(0, items.size)
    }
    SideEffect {
        stableIncomingIndex = incomingIndex
        if (crossDrag?.source == "smartPinned") crossDrag.userIndex = incomingIndex
    }
    val visualItemAtPinnedSlot = if (acceptsPinnedDrag && pinnedSlotIndex != incomingIndex) {
        val remIndex = if (pinnedSlotIndex < incomingIndex) pinnedSlotIndex else pinnedSlotIndex - 1
        items.getOrNull(remIndex)
    } else null
    val pinnedCandidate = if (acceptsPinnedDrag && pinnedSlotPosition - pinnedSlotIndex in 0.25f..0.75f) {
        visualItemAtPinnedSlot
    } else null
    val activeCandidate = candidate ?: pinnedCandidate
    var hoverId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(activeCandidate?.id) {
        hoverId = null
        if (activeCandidate != null) {
            delay(350)
            hoverId = activeCandidate.id
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    SideEffect {
        if (crossDrag?.source == "smartPinned") {
            crossDrag.hoveredUserListId = if (acceptsPinnedDrag) hoverId else null
        } else if (crossDrag != null && crossDrag.hoveredUserListId != null) {
            crossDrag.hoveredUserListId = null
        }
    }
    val hoverGroup = items.firstOrNull { it.id == hoverId && it.isGroup }
    val preview = dragged?.let { if (it.isGroup) it else it.copy(parentGroupId = if (isPinTarget) null else hoverGroup?.id ?: destinationParent()) }
    val groupPreviewOrder = dragged?.takeIf { it.isGroup && currentToIndex >= 0 }?.let { group ->
        val remaining = items.filter { it.id != group.id }.toMutableList()
        val original = items.indexOfFirst { it.id == group.id }
        var index = currentToIndex.coerceIn(0, remaining.size)
        val parent = remaining.getOrNull(index)?.parentGroupId
        if (parent != null) {
            val start = remaining.indexOfFirst { it.id == parent }.coerceAtLeast(0)
            index = if (index <= original) start else {
                var end = start + 1
                while (end < remaining.size && remaining[end].parentGroupId == parent) end++
                end
            }
        }
        remaining.add(index, group)
        remaining.filter { it.parentGroupId == null }.flatMap { root ->
            listOf(root) + if (root.isGroup) remaining.filter { it.parentGroupId == root.id } else emptyList()
        }.map { it.id }
    }
    SideEffect { if (crossDrag?.source?.startsWith("user") == true) crossDrag.previewItem = preview }
    Box(modifier.fillMaxWidth().heightIn(min = 52.dp)
        .zIndex(if (dragged != null) 5f else 0f)
        .onGloballyPositioned { groupBounds = it.boundsInRoot(); crossDrag?.userBounds = groupBounds }
) {
        GlasmioGroupedList {
            items.forEachIndexed { index, item -> key(item.id) {
                val hoverColor by animateColorAsState(
                    targetValue = if (hoverId == item.id) colors.tertiaryContent.copy(alpha = .16f) else Color.Transparent,
                    animationSpec = tween(durationMillis = 150),
                    label = "listDropTargetHighlight",
                )
                val fromIndex = items.indexOfFirst { it.id == dragged?.id }
                val toIndex = if (dragged == null || isPinTarget) fromIndex else currentToIndex
                val shift = key(reorderGeneration, items.map { it.id }) { val value by animateDpAsState(
                    targetValue = when {
                        incomingIndex >= 0 && index >= incomingIndex -> 52.dp
                        groupPreviewOrder != null -> ((groupPreviewOrder.indexOf(item.id).takeIf { it >= 0 } ?: index) - index).times(52).dp
                        isPinTarget && fromIndex >= 0 && index > fromIndex -> (-52).dp
                        fromIndex < toIndex && index in (fromIndex + 1)..toIndex -> (-52).dp
                        toIndex < fromIndex && index in toIndex until fromIndex -> 52.dp
                        else -> 0.dp
                    },
                    // Keep the slot preview monotonic on release; match the 160ms settle flight
                    // so fast drags don't snap mid-animation when reorderGeneration increments.
                    animationSpec = tween(durationMillis = 160), label = "editDropGap",
                ); value }
                Row(Modifier.fillMaxWidth().height(52.dp)
                    .offset(y = shift)
                    .onGloballyPositioned { rowBounds[item.id] = it.boundsInRoot() }
                    .background(hoverColor)
                    .graphicsLayer { alpha = if (dragged?.id == item.id) 0f else 1f }
                    .drawBehind {
                        if (index > 0) drawLine(colors.separator, Offset(62.dp.toPx(), 0f),
                            Offset(size.width - 16.dp.toPx(), 0f), 1.dp.toPx())
                    }
                    .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    content(item)
                    Box(Modifier.width(38.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        SfIcon("line.3.horizontal", androidx.compose.ui.res.stringResource(R.string.edit_lists_drag_handle), tint = colors.tertiaryContent, modifier = Modifier.size(22.dp))
                    }
                }
            } }
            val incomingGap = key(items.map { it.id }) { val value by animateDpAsState(if (incomingIndex >= 0) 52.dp else 0.dp,
                tween(durationMillis = 160), label = "userExternalGapHeight"); value }
            Spacer(Modifier.height(incomingGap.coerceAtLeast(0.dp)))
        }
        Box(Modifier.matchParentSize()) {
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(54.dp)
                .testTag(EditDragHandleTag)
                .onGloballyPositioned { handleCoordinates = it }
        .pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { local ->
                    val index = (local.y / height).toInt()
                    val item = currentItems.getOrNull(index)
                    // The rightmost 38dp is the only drag target.
                    if (item != null && dragged == null) {
                        hoverId = null
                        pinHandle = pinnableContainer?.pin()
                        crossDrag?.source = if (item.isGroup) "userGroup" else "user"
                        dragged = item
                        stableToIndex = index
                        pointer = handleCoordinates?.takeIf { it.isAttached }?.localToRoot(local)
                            ?: Offset(groupBounds.center.x, local.y + groupBounds.top)
                        grabY = local.y - index * height
                        crossDrag?.grabOffset = Offset(pointer.x - groupBounds.left, grabY)
                        crossDrag?.rowWidth = groupBounds.width
                        crossDrag?.previewItem = item
                        crossDrag?.overlay = { content(crossDrag?.previewItem ?: item) }
                        scrollLock?.value = true
                        dragPosition?.value = pointer
                        crossDrag?.point = pointer
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    }
                },
                onDrag = { change, _ ->
                    if (dragged != null) {
                        change.consume()
                        pointer = handleCoordinates?.takeIf { it.isAttached }?.localToRoot(change.position) ?: pointer
                        val maxIndex = (currentItems.size - 1).coerceAtLeast(0)
                        val slot = (dropPoint().y - groupBounds.top) / height
                        var next = stableToIndex.coerceIn(0, maxIndex)
                        while (next < maxIndex && slot >= next + 1.08f) next++
                        while (next > 0 && slot <= next - 0.08f) next--
                        stableToIndex = next
                        dragPosition?.value = pointer
                        crossDrag?.point = pointer
                    }
                },
                onDragCancel = { dragged = null; hoverId = null; crossDrag?.settlePoint = null; pinHandle?.release(); pinHandle = null; crossDrag?.source = null; crossDrag?.point = null; crossDrag?.overlay = null; scrollLock?.value = false; dragPosition?.value = null },
                onDragEnd = {
                    val item = dragged
                    if (item != null) {
                        val hovered = currentItems.firstOrNull { it.id == hoverId && it.id != item.id }
                        val target = currentPinTarget
                        val pin = !item.isGroup && target != null && pinHit(target)
                        val originalIndex = currentItems.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                        val withinUser = !pin
                        val proposedIndex = if (pin) floor((dropPoint().y - target!!.top) / height).toInt().coerceAtLeast(0)
                            else if (hovered?.isGroup == true) currentItems.filter { it.id != item.id }.indexOfFirst { it.id == hovered.id } + 1
                            else if (withinUser) stableToIndex.coerceIn(0, (currentItems.size - 1).coerceAtLeast(0)) else originalIndex
                        val remainingForIndex = currentItems.filter { it.id != item.id }
                        val parentAtIndex = remainingForIndex.getOrNull(proposedIndex)?.parentGroupId
                        val index = if (!pin && item.isGroup && parentAtIndex != null) {
                            val groupStart = remainingForIndex.indexOfFirst { it.id == parentAtIndex }
                            if (proposedIndex <= originalIndex) groupStart.coerceAtLeast(0) else {
                                var end = (groupStart + 1).coerceAtLeast(0)
                                while (end < remainingForIndex.size && remainingForIndex[end].parentGroupId == parentAtIndex) end++
                                end
                            }
                        } else proposedIndex
                        val order = if (!pin && withinUser) {
                            val remaining = currentItems.filter { it.id != item.id }.toMutableList()
                            val moved = if (item.isGroup) item else item.copy(parentGroupId = if (hovered?.isGroup == true) hovered.id else destinationParent())
                            remaining.add(index, moved)
                            // Groups travel as a block; nested groups are never created.
                            val groupIds = remaining.filter { it.isGroup }.map { it.id }.toSet()
                            val normalized = remaining.map { row ->
                                if (row.isGroup || row.parentGroupId !in groupIds) row.copy(parentGroupId = null) else row
                            }
                            val roots = normalized.filter { it.parentGroupId == null }
                            roots.flatMap { root ->
                                listOf(root) + if (root.isGroup) normalized.filter { it.parentGroupId == root.id } else emptyList()
                            }
                        } else currentItems
                        val start = crossDrag?.point ?: pointer
                        val endX = (if (pin) target!!.left else groupBounds.left) + (crossDrag?.grabOffset?.x ?: 0f)
                        val endY = (if (pin) target!!.top else groupBounds.top) + index * height + grabY
                        scrollLock?.value = false
                        dragPosition?.value = null
                        hoverId = null
                        // Animate only the overlay. Keep crossDrag.point at the last real
                        // drag position so hit-testing/index/gaps stay frozen during flight.
                        scope.launch {
                            animate(0f, 1f, animationSpec = tween(durationMillis = 160)) { progress, _ ->
                                crossDrag?.settlePoint = Offset(
                                    start.x + (endX - start.x) * progress,
                                    start.y + (endY - start.y) * progress,
                                )
                            }
                            if (hovered != null && !hovered.isGroup && !pin) currentCreateGroup(item, hovered)
                            else if (pin) { reorderGeneration++; currentPin(item, index) }
                            else if (order != currentItems) { reorderGeneration++; currentReorder(order) }
                            dragged = null
                            pinHandle?.release(); pinHandle = null
                            crossDrag?.settlePoint = null
                            crossDrag?.source = null; crossDrag?.point = null; crossDrag?.overlay = null
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    } else { scrollLock?.value = false; dragPosition?.value = null }
                },
            )
        })
        }
    }
}
