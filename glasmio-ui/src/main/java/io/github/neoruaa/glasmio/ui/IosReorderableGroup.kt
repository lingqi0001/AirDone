package io.github.neoruaa.glasmio.ui

import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.icons.*

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.calvin.reorderable.ReorderableColumn
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Figma 5707:47196 grouped rows with a trailing iOS grabber.
 *
 * The grabber is the only drag target, so vertical scrolling remains available from the rest of
 * each row. The caller receives the complete reordered list and owns persistence.
 */
@Composable
fun <T> GlasmioReorderableGroup(
    items: List<T>,
    onReorder: (List<T>) -> Unit,
    dragHandleContentDescription: String,
    moveUpLabel: String,
    moveDownLabel: String,
    modifier: Modifier = Modifier,
    rowHeight: Dp = 52.dp,
    dividerStartInset: Dp = 16.dp,
    handleReveal: Float = 1f,
    onExternalDragStart: (T, Rect) -> Unit = { _, _ -> },
    onExternalDragPosition: (Offset) -> Unit = {},
    onExternalDragEnd: (T) -> Boolean = { false },
    externalGapIndex: Int? = null,
    hideDraggedItem: Boolean = false,
    framed: Boolean = true,
    animateRowCorners: Boolean = false,
    onDropPreview: (List<T>) -> Unit = {},
    hideItem: (T) -> Boolean = { false },
    itemContent: @Composable RowScope.(T) -> Unit,
) {
    if (items.isEmpty()) return

    val colors = LocalGlassColors.current
    val hapticFeedback = LocalHapticFeedback.current
    val rowHeightPx = with(LocalDensity.current) { rowHeight.roundToPx() }
    var liftedIndex by remember { mutableStateOf<Int?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var externalDrop by remember { mutableStateOf(false) }
    var droppedVisualOrder by remember { mutableStateOf<List<T>?>(null) }
    var groupCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val rowCoordinates = remember { mutableMapOf<Int, LayoutCoordinates>() }
    val rowPositions = remember { mutableStateMapOf<Int, Float>() }
    LaunchedEffect(liftedIndex, dragging, rowHeightPx) {
        val index = liftedIndex ?: return@LaunchedEffect
        if (dragging) return@LaunchedEffect
        // A no-op drag has no onSettle callback in ReorderableColumn. Keep its opaque
        // surface until the actual rendered position stops at its original slot.
        var previousOffset: Float? = null
        while (true) {
            withFrameNanos { }
            val parent = groupCoordinates
            val row = rowCoordinates[index]
            if (parent?.isAttached != true || row?.isAttached != true) {
                liftedIndex = null
                droppedVisualOrder = null
                break
            }
            val offset = parent.localPositionOf(row, Offset.Zero).y - rowHeightPx * index
            if (abs(offset) < 0.001f && offset == previousOffset && (droppedVisualOrder == null || droppedVisualOrder == items)) {
                liftedIndex = null
                droppedVisualOrder = null
                break
            }
            previousOffset = offset
        }
    }
    val commitMove: (Int, Int) -> Boolean = { fromIndex, toIndex ->
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) {
            false
        } else {
            val reordered = items.toMutableList()
            val moved = reordered.removeAt(fromIndex)
            reordered.add(toIndex, moved)
            onReorder(reordered)
            true
        }
    }

    GlasmioGroupedList(modifier = modifier, framed = framed) {
        ReorderableColumn(
            list = items,
            onSettle = { fromIndex, toIndex ->
                if (!externalDrop) commitMove(fromIndex, toIndex)
                liftedIndex = null
                droppedVisualOrder = null
            },
            onMove = {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            },
            modifier = Modifier.fillMaxWidth().onGloballyPositioned { groupCoordinates = it }.drawBehind {
                // Dividers describe the fixed list slots, not a moving item's surface.
                // isDragging resets before the settle animation, so hiding an item-owned
                // divider with that flag would make it reappear in mid-flight on release.
                val inset = dividerStartInset.toPx()
                for (index in 1 until items.size) {
                    val y = (rowHeightPx * index).toFloat()
                    drawLine(
                        color = colors.separator,
                        start = Offset(inset, y),
                        end = Offset(size.width - 16.dp.toPx(), y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            },
        ) { index, item, isDragging ->
            key(item) {
            // Once the drop has settled, the committed item order is authoritative.
            // Cached positions belong to the previous indices until the next layout pass.
            val visualIndex = if (!animateRowCorners) index else if (!dragging && droppedVisualOrder != null) {
                droppedVisualOrder!!.indexOf(item).takeIf { it >= 0 } ?: index
            } else if (liftedIndex != null) {
                ((rowPositions[index] ?: (index * rowHeightPx).toFloat()) / rowHeightPx)
                    .roundToInt().coerceIn(0, items.lastIndex)
            } else index
            // Critically damped springs approach their target monotonically. An underdamped
            // spring overshoots below 0.dp while a rounded corner settles to square, and
            // RoundedCornerShape.createOutline throws on any negative corner size in px.
            val topCorner by animateDpAsState(
                if (animateRowCorners && visualIndex == 0) 26.dp else 0.dp,
                spring(dampingRatio = 1f, stiffness = 380f), label = "reorderTopCorner")
            val bottomCorner by animateDpAsState(
                if (animateRowCorners && visualIndex == items.lastIndex) 26.dp else 0.dp,
                spring(dampingRatio = 1f, stiffness = 380f), label = "reorderBottomCorner")
            val gapShift = key(items) {
                val value by animateDpAsState(
                    if (externalGapIndex != null && index >= externalGapIndex) rowHeight else 0.dp,
                    // Monotonic gap so the accepted row does not pop past its slot on release.
                    spring(dampingRatio = 1f, stiffness = 380f), label = "externalEditGap")
                value
            }
            ReorderableItem(modifier = Modifier.fillMaxWidth().offset(y = gapShift)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .graphicsLayer { alpha = if ((hideDraggedItem && liftedIndex == index) || hideItem(item)) 0f else 1f }
                        .onGloballyPositioned {
                            rowCoordinates[index] = it
                            val parent = groupCoordinates
                            if (animateRowCorners && parent?.isAttached == true && it.isAttached) {
                                rowPositions[index] = parent.localPositionOf(it, Offset.Zero).y
                            }
                        }
                        .background(
                            if (animateRowCorners || isDragging || liftedIndex == index) colors.elevatedBackground else Color.Transparent,
                            // Springs can overshoot below zero while a rounded corner
                            // becomes square; RoundedCornerShape rejects negative radii.
                            RoundedCornerShape(
                                topStart = topCorner.coerceAtLeast(0.dp),
                                topEnd = topCorner.coerceAtLeast(0.dp),
                                bottomStart = bottomCorner.coerceAtLeast(0.dp),
                                bottomEnd = bottomCorner.coerceAtLeast(0.dp),
                            ),
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemContent(item)
                    val accessibilityActions = buildList {
                        if (index > 0) {
                            add(
                                CustomAccessibilityAction(moveUpLabel) {
                                    commitMove(index, index - 1)
                                },
                            )
                        }
                        if (index < items.lastIndex) {
                            add(
                                CustomAccessibilityAction(moveDownLabel) {
                                    commitMove(index, index + 1)
                                },
                            )
                        }
                    }
                    var handleCoordinates by remember(item) { mutableStateOf<LayoutCoordinates?>(null) }
                    Box(
                        modifier = Modifier
                            .swipeBackExcluded()
                            .width(38.dp)
                            .fillMaxHeight()
                            .onGloballyPositioned { handleCoordinates = it }
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val position = event.changes.firstOrNull()?.position
                                        val coordinates = handleCoordinates
                                        if (position != null && coordinates?.isAttached == true) {
                                            // The handle is inside ReorderableItem, whose graphicsLayer
                                            // translation follows the finger vertically. localToRoot()
                                            // must therefore be taken on the handle so Y keeps tracking.
                                            onExternalDragPosition(coordinates.localToRoot(position))
                                        }
                                    }
                                }
                            }
                            .graphicsLayer { alpha = handleReveal.coerceIn(0f, 1f); translationX = (1f - handleReveal.coerceIn(0f, 1f)) * 38.dp.toPx() }
                            .draggableHandle(
                                onDragStarted = {
                                    externalDrop = false
                                    droppedVisualOrder = null
                                    liftedIndex = index
                                    dragging = true
                                    val rowBounds = rowCoordinates[index]?.takeIf { it.isAttached }
                                        ?.boundsInRoot() ?: Rect.Zero
                                    onExternalDragStart(item, rowBounds)
                                    hapticFeedback.performHapticFeedback(
                                        HapticFeedbackType.GestureThresholdActivate,
                                    )
                                },
                                onDragStopped = {
                                    dragging = false
                                    externalDrop = onExternalDragEnd(item)
                                    if (!externalDrop) {
                                        val parent = groupCoordinates
                                        val row = rowCoordinates[index]
                                        val y = if (parent?.isAttached == true && row?.isAttached == true) {
                                            parent.localPositionOf(row, Offset.Zero).y
                                        } else rowPositions[index] ?: (index * rowHeightPx).toFloat()
                                        val target = (y / rowHeightPx).roundToInt().coerceIn(0, items.lastIndex)
                                        val reordered = items.toMutableList()
                                        if (target != index) reordered.add(target, reordered.removeAt(index))
                                        droppedVisualOrder = reordered
                                        onDropPreview(reordered)
                                    }
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                },
                            )
                            .semantics {
                                contentDescription = dragHandleContentDescription
                                role = Role.Button
                                customActions = accessibilityActions
                            }
                            .padding(start = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            systemName = "line.3.horizontal",
                            contentDescription = null,
                            tint = colors.tertiaryContent,
                            size = 22.dp,
                            fontSize = 17.sp,
                        )
                    }
                }
            }
            }
        }
        val gapHeight = key(items) {
            val value by animateDpAsState(if (externalGapIndex != null) rowHeight else 0.dp,
                spring(dampingRatio = 1f, stiffness = 380f), label = "externalEditGapHeight")
            value
        }
        Spacer(Modifier.height(gapHeight.coerceAtLeast(0.dp)))
    }
}
