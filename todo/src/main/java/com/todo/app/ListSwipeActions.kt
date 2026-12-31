package com.todo.app

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem

internal val LocalListSwipeDragging = compositionLocalOf<MutableState<Boolean>?> { null }
internal val LocalListSwipeBounds = compositionLocalOf<MutableMap<String, Rect>?> { null }

/** A self-contained row: the parent group retains its position while only this row translates. */
internal fun nonLinearSwipeOffset(raw: Float, revealDistance: Float, maxOffset: Float): Float {
    if (raw == 0f || maxOffset <= 0f) return 0f
    val sign = kotlin.math.sign(raw)
    val absRaw = abs(raw)
    if (absRaw <= revealDistance) return sign * absRaw.coerceAtMost(maxOffset)
    val extra = absRaw - revealDistance
    val limit = (maxOffset - revealDistance).coerceAtLeast(1f)
    val dampedExtra = limit * (1f - kotlin.math.exp((-extra / limit).toDouble()).toFloat())
    return sign * (revealDistance + dampedExtra).coerceAtMost(maxOffset)
}

internal fun inverseNonLinearSwipeOffset(offset: Float, revealDistance: Float, maxOffset: Float): Float {
    if (offset == 0f || maxOffset <= 0f) return 0f
    val sign = kotlin.math.sign(offset)
    val absOff = abs(offset)
    if (absOff <= revealDistance) return sign * absOff
    val limit = (maxOffset - revealDistance).coerceAtLeast(1f)
    val ratio = ((absOff - revealDistance) / limit).coerceIn(0f, 0.995f)
    return sign * (revealDistance - limit * kotlin.math.ln((1f - ratio).toDouble()).toFloat())
}

@Composable
internal fun SwipeableListRow(
    id: String,
    activeId: String?,
    onActivate: (String?) -> Unit,
    onPin: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
    enabled: Boolean,
    /** Optional right-swipe action, beside pin. */
    onHide: (() -> Unit)? = null,
    hideLabel: String? = null,
    hidden: Boolean = false,
    pinEnabled: Boolean = true,
    templateDeleteLabel: String? = null,
    height: androidx.compose.ui.unit.Dp = 52.dp,
    infoLabel: String? = null,
    deleteLabel: String? = null,
    pinLabel: String? = null,
    /** Shows the struck-through Unpin glyph (swipe button and context menu). */
    pinned: Boolean = false,
    transparentSurface: Boolean = false,
    rightActionIcon: String? = null,
    onLongPressDragStart: ((androidx.compose.ui.geometry.Offset) -> Unit)? = null,
    onLongPressDragMove: ((androidx.compose.ui.geometry.Offset) -> Unit)? = null,
    onLongPressDragEnd: ((Boolean) -> Unit)? = null,
    /** Left swipe hides instead of info + delete: one orange eye.slash action, full swipe hides. */
    leftHide: Boolean = false,
    /** Optional extra long-press menu row (e.g. "Add to Reminders Home"). */
    menuExtraItem: ListMenuExtraItem? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val draggingState = LocalListSwipeDragging.current
    val rowBounds = LocalListSwipeBounds.current
    val currentActivate by rememberUpdatedState(onActivate)
    val currentPin by rememberUpdatedState(onPin)
    val currentDelete by rememberUpdatedState(onDelete)
    val currentHide by rememberUpdatedState(onHide)
    val currentExtraItem by rememberUpdatedState(menuExtraItem)
    val currentDragStart by rememberUpdatedState(onLongPressDragStart)
    val currentDragMove by rememberUpdatedState(onLongPressDragMove)
    val currentDragEnd by rememberUpdatedState(onLongPressDragEnd)
    val colors = io.github.neoruaa.glasmio.core.LocalGlassColors.current
    // Pixel timer skins: the row slides in whole cells and its actions are bevelled pixel tiles.
    val px = LocalPixelControlsPalette.current ?: LocalReminderPixel.current
    val pxU = if (px != null) cellPx(2.dp) else 1
    var offset by remember(id) { mutableFloatStateOf(0f) }
    var hapticFired by remember(id) { androidx.compose.runtime.mutableStateOf(false) }
    val settleJob = remember(id) { mutableStateOf<Job?>(null) }
    val button = with(density) { 38.dp.toPx() }
    val gap = with(density) { 8.dp.toPx() }
    val hideExtra = if (onHide != null) button + gap else 0f
    val pinReveal = button + gap * 2f + hideExtra
    val leftReveal = if (templateDeleteLabel != null) with(density) { 106.dp.toPx() }
        else if (leftHide) button + gap * 2f
        else button * 2f + gap * 3f
    var rawOffset by remember(id) { mutableFloatStateOf(0f) }
    val listMenu = LocalUserListMenu.current
    val multiTouch = LocalHomeMultiTouch.current
    val menuAnchor = LocalHomeMenuAnchor.current
    val homeDrag = LocalHomeListDrag.current
    val reminderDrag = LocalReminderListDrag.current
    val movingGroup = homeDrag?.items?.firstOrNull { it.id == homeDrag.id && it.isGroup }
    val movingChild = movingGroup != null && homeDrag?.items?.any { it.id == id && it.parentGroupId == movingGroup.id } == true
    val shiftTarget = homeDrag?.shiftFor(id) ?: 0f
    val animatedShift = androidx.compose.runtime.key(homeDrag?.items?.map { it.id }) {
        val value by androidx.compose.animation.core.animateFloatAsState(shiftTarget, spring(dampingRatio = .85f, stiffness = 380f), label = "homeListDragGap")
        value
    }
    // Hosts that resize cards mid-drag already moved this row by layout; don't move it twice.
    val shift = animatedShift - (if (homeDrag?.id != null) homeDrag.rowShiftCorrection(id) else 0f)
    var ownBounds by remember(id) { mutableStateOf<Rect?>(null) }
    var gestureCoordinates by remember(id) { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    DisposableEffect(id) {
        onDispose { settleJob.value?.cancel(); rowBounds?.remove(id); draggingState?.value = false }
    }

    LaunchedEffect(activeId, enabled) {
        if ((activeId != id || !enabled) && offset != 0f) {
            settleJob.value?.cancel()
            settleJob.value = scope.launch {
                animate(
                    initialValue = offset,
                    targetValue = 0f,
                    animationSpec = spring<Float>(dampingRatio = .88f, stiffness = 380f),
                ) { value, _ -> offset = value }
            }
        }
    }

    val homeHoverAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (homeDrag?.hovered == id || reminderDrag?.hoveredHomeListId == id) 0.16f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 160),
        label = "homeListHoverAlpha",
    )
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().height(height)
            .onGloballyPositioned {
                gestureCoordinates = it
                ownBounds = it.boundsInRoot()
                rowBounds?.set(id, it.boundsInRoot())
                if (homeDrag?.id != null && !homeDrag.settling && !homeDrag.freezeBounds) {
                    homeDrag.bounds = homeDrag.bounds + (id to it.boundsInRoot())
                }
                if (reminderDrag?.id != null && !reminderDrag.settling && id in reminderDrag.homeDropTargets) {
                    reminderDrag.homeDropTargets = reminderDrag.homeDropTargets + (id to it.boundsInRoot())
                }
            }
            .graphicsLayer { alpha = if (homeDrag?.id == id || movingChild) 0f else 1f; translationY = shift }.clipToBounds()
            .then(if (homeHoverAlpha > 0.005f) Modifier.clip(RoundedCornerShape(14.dp)) else Modifier)
            .background(if (homeHoverAlpha > 0.005f) colors.tertiaryContent.copy(alpha = homeHoverAlpha) else if (abs(offset) < 1f || transparentSurface) Color.Transparent else
                if (px != null) px.track
                else if (templateDeleteLabel != null && colors.isDark) Color(0xFF1C1C1E)
                else if (colors.isDark) Color.Black else colors.groupedBackground),
    ) {
        val rowWidth = with(density) { maxWidth.toPx() }
        val fullThreshold = maxOf(rowWidth * .62f, leftReveal + button * .6f)
        val leftStretch = (-offset - leftReveal).coerceAtLeast(0f)
        val rightStretch = (offset - pinReveal).coerceAtLeast(0f)
        val infoFade = (leftStretch / (fullThreshold - leftReveal).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val actionY = (height - 38.dp) / 2
        // Scale is a direct function of the drag position. The offset's existing spring
        // supplies the subtle settling motion after the finger is released.
        val actionStart = with(density) { 12.dp.toPx() }
        fun staggeredScale(distance: Float, startPx: Float, endPx: Float): Float {
            val p = ((distance - startPx) / (endPx - startPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val eased = 1f - (1f - p) * (1f - p)
            return if (p <= 0f) 0f else 0.16f + 0.84f * eased
        }
        val dragDist = (-offset).coerceAtLeast(0f)
        val listPopSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 460f)
        val deleteBase = staggeredScale(dragDist, actionStart, button + gap * 2f)
        val infoBase = staggeredScale(dragDist, button + gap, leftReveal)
        val rightBase = staggeredScale(offset.coerceAtLeast(0f), actionStart, pinReveal)
        val deletePop by androidx.compose.animation.core.animateFloatAsState(if (deleteBase >= 0.95f) 1f else 0f, listPopSpring, label = "listDeletePop")
        val infoPop by androidx.compose.animation.core.animateFloatAsState(if (infoBase >= 0.95f) 1f else 0f, listPopSpring, label = "listInfoPop")
        val rightPop by androidx.compose.animation.core.animateFloatAsState(if (rightBase >= 0.95f) 1f else 0f, listPopSpring, label = "listRightPop")
        val leftActionScale = deleteBase * (0.95f + 0.05f * deletePop)
        val infoActionScale = infoBase * (0.95f + 0.05f * infoPop)
        val rightActionScale = rightBase * (0.95f + 0.05f * rightPop)
        val isFullDelete = offset < -fullThreshold
        val isFullPin = pinEnabled && offset > fullThreshold
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        var prevFullDelete by remember { mutableStateOf(false) }
        var prevFullPin by remember { mutableStateOf(false) }
        LaunchedEffect(isFullDelete) {
            if (isFullDelete != prevFullDelete) {
                prevFullDelete = isFullDelete
                if (offset < -actionStart) {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                }
            }
        }
        LaunchedEffect(isFullPin) {
            if (isFullPin != prevFullPin) {
                prevFullPin = isFullPin
                if (offset > actionStart) {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                }
            }
        }
        val trashToLeft by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (isFullDelete) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 650f),
            label = "listTrashFly",
        )
        val pinToRight by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (isFullPin) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 650f),
            label = "listPinFly",
        )

        Box(Modifier.fillMaxWidth().height(height)
            .pointerInput(id, enabled, pinEnabled, templateDeleteLabel, rowWidth) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var travel = androidx.compose.ui.geometry.Offset.Zero
                    var drag: androidx.compose.ui.input.pointer.PointerInputChange? = null
                    val releasedBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed || change.isConsumed || multiTouch?.value == true) break
                        travel += change.positionChange()
                        if (abs(travel.y) > viewConfiguration.touchSlop && abs(travel.y) >= abs(travel.x)) break
                        if (abs(travel.x) > viewConfiguration.touchSlop && abs(travel.x) > abs(travel.y) * 1.2f) {
                            change.consume()
                            settleJob.value?.cancel()
                            drag = change
                            currentActivate(id)
                            draggingState?.value = true
                            val revealRef = if (travel.x > 0f) pinReveal else leftReveal
                            val maxRight = if (pinEnabled) rowWidth - gap else 0f
                            val maxLeft = rowWidth - gap
                            rawOffset = inverseNonLinearSwipeOffset(offset, revealRef, if (offset >= 0f) maxRight else maxLeft) +
                                (travel.x - kotlin.math.sign(travel.x) * viewConfiguration.touchSlop)
                            if (!pinEnabled && rawOffset > 0f) rawOffset = 0f
                            val activeMax = if (rawOffset >= 0f) maxRight else maxLeft
                            val activeReveal = if (rawOffset >= 0f) pinReveal else leftReveal
                            offset = nonLinearSwipeOffset(rawOffset, activeReveal, activeMax)
                                .coerceIn(-maxLeft, maxRight)
                            break
                        }
                    }
                    true
                    }
                    if (releasedBeforeHold == null && currentDragStart != null && multiTouch?.value != true) {
                        val start = gestureCoordinates?.takeIf { it.isAttached }?.localToRoot(down.position)
                        if (start != null) {
                            settleJob.value?.cancel()
                            offset = 0f
                            currentActivate(null)
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            currentDragStart?.invoke(start)
                            draggingState?.value = true
                            var completed = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    gestureCoordinates?.takeIf { it.isAttached }?.localToRoot(change.position)?.let { currentDragMove?.invoke(it) }
                                    if (!change.pressed) { completed = true; change.consume(); break }
                                    change.consume()
                                }
                            } finally {
                                currentDragEnd?.invoke(completed)
                                draggingState?.value = false
                            }
                        }
                    }
                    if (releasedBeforeHold == null && currentDragStart == null && templateDeleteLabel == null && multiTouch?.value != true && listMenu?.value == null && (listMenu != null || homeDrag != null)) {
                        settleJob.value?.cancel()
                        offset = 0f
                        currentActivate(null)
                        val selection = menuAnchor?.dragSelection
                        val token = Any()
                        val origin = gestureCoordinates?.takeIf { it.isAttached }?.localToScreen(down.position)
                        val acquired = origin != null && selection?.acquire(token, origin) == true
                        ownBounds?.let { bounds ->
                            listMenu?.value = UserListMenuData(
                                id = id,
                                bounds = bounds,
                                pinEnabled = pinEnabled,
                                content = content,
                                onPin = currentPin,
                                onInfo = onInfo,
                                onDelete = currentDelete,
                                infoLabel = infoLabel,
                                deleteLabel = deleteLabel,
                                pinLabel = pinLabel,
                                pinned = pinned,
                                hideMode = leftHide,
                                extraItem = currentExtraItem,
                            )
                        }
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        var movingList = false
                        var releasedList = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val point = gestureCoordinates?.takeIf { it.isAttached }?.localToScreen(change.position)
                                val rootPoint = gestureCoordinates?.takeIf { it.isAttached }?.localToRoot(change.position)
                                val menuBounds = listMenu?.value?.menuBounds
                                val movingTowardMenu = rootPoint != null && menuBounds != null && ownBounds != null &&
                                    rootPoint.x in menuBounds.left..menuBounds.right &&
                                    (rootPoint.y - ownBounds!!.center.y) * (menuBounds.center.y - ownBounds!!.center.y) > 0f
                                if (!movingList && homeDrag != null && homeDrag.items.any { it.id == id } && change.pressed && rootPoint != null && ownBounds != null &&
                                    !movingTowardMenu &&
                                    abs(change.position.y - down.position.y) > viewConfiguration.touchSlop * 2 &&
                                    rootPoint.x in ownBounds!!.left..ownBounds!!.right) {
                                    movingList = true
                                    listMenu?.value = null
                                    if (acquired) selection?.finish(token)
                                    val downRoot = gestureCoordinates?.takeIf { it.isAttached }?.localToRoot(down.position) ?: rootPoint
                                    homeDrag.start(id, ownBounds!!, downRoot, content, rowBounds ?: emptyMap())
                                    draggingState?.value = true
                                }
                                if (movingList && rootPoint != null) {
                                    homeDrag?.move(rootPoint)
                                    if (!change.pressed) {
                                        releasedList = true
                                        val drag = homeDrag
                                        if (drag != null) {
                                            if (drag.hovered == null) {
                                                drag.hoverCandidate?.let { targetId ->
                                                    val rect = drag.bounds[targetId]?.translate(androidx.compose.ui.geometry.Offset(0f, drag.shiftFor(targetId)))
                                                    if (rect != null) {
                                                        val centerY = drag.point.y - drag.grab.y + drag.origin.height / 2f
                                                        drag.candidate = targetId
                                                        drag.dropAfter = centerY >= rect.center.y
                                                    }
                                                    drag.hoverCandidate = null
                                                }
                                            }
                                            drag.settling = true
                                            val start = drag.point
                                            val destination = drag.settleDestination()
                                            scope.launch {
                                                animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(160)) { p, _ -> drag.point = start + (destination - start) * p }
                                                drag.finish(); drag.clear(); draggingState?.value = false
                                            }
                                        }
                                    }
                                } else if (acquired && point != null) {
                                    if (!change.pressed) selection?.finish(token, point)
                                    else if ((point - origin!!).getDistance() > 4.dp.toPx() || selection?.position != null) selection?.move(token, point)
                                }
                                event.changes.forEach { it.consume() }
                                if (!change.pressed) break
                            }
                        } finally {
                            if (acquired) selection?.finish(token)
                            if (movingList && !releasedList) { homeDrag?.clear(); draggingState?.value = false }
                        }
                    }
                    if (drag != null) {
                        var completed = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed) break
                                if (!change.pressed) {
                                    completed = true
                                    change.consume()
                                    break
                                }
                                rawOffset += change.positionChange().x
                                if (!pinEnabled && rawOffset > 0f) rawOffset = 0f
                                val maxRight = if (pinEnabled) rowWidth - gap else 0f
                                val maxLeft = rowWidth - gap
                                val activeMax = if (rawOffset >= 0f) maxRight else maxLeft
                                val activeReveal = if (rawOffset >= 0f) pinReveal else leftReveal
                                offset = nonLinearSwipeOffset(rawOffset, activeReveal, activeMax)
                                    .coerceIn(-maxLeft, maxRight)
                                change.consume()
                                if (abs(offset) >= fullThreshold && !hapticFired) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    hapticFired = true
                                }
                            }
                        } finally { draggingState?.value = false }
                        val release = offset
                        hapticFired = false
                        if (completed && abs(release) >= fullThreshold) {
                            currentActivate(null)
                            if (release > 0f) currentPin() else currentDelete()
                        } else {
                            val target = when {
                                release > pinReveal * .5f -> pinReveal
                                release < -leftReveal * .5f -> -leftReveal
                                else -> 0f
                            }
                            currentActivate(if (target == 0f) null else id)
                            settleJob.value = scope.launch {
                                animate(
                                    initialValue = release,
                                    targetValue = target,
                                    animationSpec = spring<Float>(dampingRatio = .86f, stiffness = 380f),
                                ) { value, _ -> offset = value }
                            }
                        }
                    }
                }
            }) {
        // Action buttons live behind the translated row; the group's parent clips the reveal.
        if (px != null) {
            val actionTop = with(density) { actionY.roundToPx() }
            if (pinEnabled && offset > 0f && rightBase >= 0.5f) {
                PixelSwipeTile(gap, button + rightStretch, actionTop, pxU, Color(0xFFFFD60A), "pin.fill", pinLabel, px) { onActivate(null); onPin() }
                if (onHide != null) PixelSwipeTile(gap * 2 + button + rightStretch, button, actionTop, pxU, Color(0xFFFF9F0A), if (hidden) "eye" else "eye.slash", hideLabel, px) { onActivate(null); currentHide?.invoke() }
            }
            if (offset < 0f && templateDeleteLabel == null && !leftHide && infoBase >= 0.5f) {
                val grey = if (colors.isDark) Color(0xFF46454A) else Color(0xFF8E8E93)
                PixelSwipeTile(rowWidth - button * 2 - gap * 2 - leftStretch, button, actionTop, pxU, grey,
                    if (infoLabel != null) "pencil" else "info", infoLabel, px) { onActivate(null); onInfo() }
            }
            if (offset < 0f && deleteBase >= 0.5f) {
                PixelSwipeTile(rowWidth - button - gap - leftStretch, button + leftStretch, actionTop, pxU, if (leftHide) Color(0xFFFF9F0A) else Color(0xFFFF453A),
                    if (leftHide) "eye.slash" else "trash.fill", deleteLabel ?: templateDeleteLabel, px) { onActivate(null); onDelete() }
            }
        }
        if (px == null && pinEnabled && offset > 0f) {
            Box(Modifier.offset { IntOffset(gap.roundToInt(), 0) }
                .offset(y = actionY)
                .size(width = with(density) { (button + rightStretch).toDp() }, height = 38.dp)
                .graphicsLayer { scaleX = rightActionScale; scaleY = rightActionScale; alpha = rightBase.coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(19.dp)).background(Color(0xFFFFD60A))
                .clickable(role = Role.Button) { onActivate(null); onPin() },
                contentAlignment = Alignment.CenterStart) {
                if (rightActionIcon != null) {
                    io.github.neoruaa.glasmio.icons.SfIcon(rightActionIcon, pinLabel, tint = Color.White, modifier = Modifier.align(Alignment.Center))
                } else {
                Icon(Icons.Default.PushPin, stringResource(R.string.action_pin), tint = Color.White,
                    modifier = Modifier.offset {
                        val pillW = button + rightStretch
                        val iconW = with(density) { 18.dp.toPx() }
                        val centeredX = (pillW - iconW) / 2f
                        val rightX = (pillW - iconW - with(density) { 10.dp.toPx() }).coerceAtLeast(centeredX)
                        IntOffset((centeredX + (rightX - centeredX) * pinToRight).roundToInt(), 0)
                    }.size(18.dp).drawWithContent {
                        drawContent()
                        if (pinned) {
                            drawLine(Color(0xFFFFD60A), androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, size.height), strokeWidth = 4.dp.toPx())
                            drawLine(Color.White, androidx.compose.ui.geometry.Offset(1.dp.toPx(), 1.dp.toPx()), androidx.compose.ui.geometry.Offset(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()), strokeWidth = 1.6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                    })
                }
            }
            if (onHide != null) {
                Box(Modifier.offset { IntOffset((gap * 2 + button + rightStretch).roundToInt(), 0) }
                    .offset(y = actionY).size(38.dp)
                    .graphicsLayer { scaleX = rightActionScale; scaleY = rightActionScale; alpha = rightBase.coerceIn(0f, 1f) }
                    .clip(CircleShape).background(Color(0xFFFF9F0A))
                    .semantics { if (hideLabel != null) contentDescription = hideLabel }
                    .clickable(role = Role.Button) { onActivate(null); currentHide?.invoke() },
                    contentAlignment = Alignment.Center) {
                    io.github.neoruaa.glasmio.icons.SfIcon(if (hidden) "eye" else "eye.slash", hideLabel, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (px == null && offset < 0f && templateDeleteLabel != null) {
            Column(
                Modifier.align(Alignment.CenterEnd).offset(x = (-8).dp)
                    .width(with(density) { (88.dp.toPx() + leftStretch).toDp() })
                    .graphicsLayer { scaleX = leftActionScale; scaleY = leftActionScale; alpha = deleteBase.coerceIn(0f, 1f) }
                    .clickable(role = Role.Button) { onActivate(null); onDelete() },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFFFF3B42)), contentAlignment = Alignment.Center) {
                    MenuTrashIcon(Color.White, modifier = Modifier.size(20.dp))
                }
                Text(templateDeleteLabel, color = colors.secondaryContent, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        if (px == null && offset < 0f && templateDeleteLabel == null) {
            if (!leftHide) Box(Modifier.offset { IntOffset((rowWidth - button * 2 - gap * 2 - leftStretch).roundToInt(), 0) }
                .offset(y = actionY).size(38.dp)
                .graphicsLayer { scaleX = infoActionScale; scaleY = infoActionScale; alpha = infoBase.coerceIn(0f, 1f) }
                .clip(CircleShape)
                .background(lerp(
                    if (colors.isDark) Color(0xFF46454A) else Color(0xFFAEAEB2),
                    if (colors.isDark) Color(0xFF151517) else Color(0xFF8E8E93),
                    infoFade,
                ))
                .clickable(role = Role.Button) { onActivate(null); onInfo() },
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(18.dp)) {
                    val ink = Color.White.copy(alpha = 1f - infoFade * .65f)
                    val stroke = 1.6.dp.toPx()
                    val x = size.width * .5f
                    drawCircle(ink, stroke * .6f, androidx.compose.ui.geometry.Offset(x, size.height * .2f))
                    drawLine(ink, androidx.compose.ui.geometry.Offset(x - stroke, size.height * .4f),
                        androidx.compose.ui.geometry.Offset(x, size.height * .4f), stroke)
                    drawLine(ink, androidx.compose.ui.geometry.Offset(x, size.height * .4f),
                        androidx.compose.ui.geometry.Offset(x, size.height * .8f), stroke)
                    drawLine(ink, androidx.compose.ui.geometry.Offset(x - stroke * 1.6f, size.height * .8f),
                        androidx.compose.ui.geometry.Offset(x + stroke * 1.6f, size.height * .8f), stroke)
                }
            }
            Box(Modifier.offset { IntOffset((rowWidth - button - gap - leftStretch).roundToInt(), 0) }
                .offset(y = actionY)
                .size(width = with(density) { (button + leftStretch).toDp() }, height = 38.dp)
                .graphicsLayer { scaleX = leftActionScale; scaleY = leftActionScale; alpha = deleteBase.coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(19.dp)).background(if (leftHide) Color(0xFFFF9F0A) else Color(0xFFFF453A))
                .clickable(role = Role.Button) { onActivate(null); onDelete() },
                contentAlignment = Alignment.CenterStart) {
                val iconOffset = Modifier.offset {
                        val pillW = button + leftStretch
                        val iconW = with(density) { 18.dp.toPx() }
                        val centeredX = (pillW - iconW) / 2f
                        val leftX = with(density) { 10.dp.toPx() }
                        IntOffset((centeredX + (leftX - centeredX) * trashToLeft).roundToInt(), 0)
                    }.size(18.dp)
                if (leftHide) io.github.neoruaa.glasmio.icons.SfIcon("eye.slash", deleteLabel, tint = Color.White, size = 18.dp, modifier = iconOffset)
                else MenuTrashIcon(
                    tint = Color.White,
                    modifier = Modifier.offset {
                        val pillW = button + leftStretch
                        val iconW = with(density) { 18.dp.toPx() }
                        val centeredX = (pillW - iconW) / 2f
                        val leftX = with(density) { 10.dp.toPx() }
                        IntOffset((centeredX + (leftX - centeredX) * trashToLeft).roundToInt(), 0)
                    }.size(18.dp),
                )
            }
        }

        Box(Modifier.fillMaxWidth().height(height)
            .graphicsLayer { alpha = if (listMenu?.value?.id == id) 0f else 1f }
            .offset { IntOffset(if (px != null) (offset / pxU).roundToInt() * pxU else offset.roundToInt(), 0) }
            .then(when {
                abs(offset) < 1f -> Modifier
                transparentSurface -> Modifier.clip(RoundedCornerShape(((abs(offset) / pinReveal).coerceIn(0f, 1f) * 26f).dp))
                // A pixel row lifts off as its own bevelled panel.
                px != null -> Modifier.drawBehind {
                    val uf = pxU.toFloat()
                    val w = kotlin.math.floor(size.width / uf).toInt()
                    val h = kotlin.math.floor(size.height / uf).toInt()
                    drawPixelPanel(uf, 0f, 0f, w, h, px.panel, px.panelHi, px.panelShade, px.outline)
                }
                else -> Modifier.clip(RoundedCornerShape(((abs(offset) / pinReveal).coerceIn(0f, 1f) * 26f).dp))
                    .background(lerp(if (colors.isDark) Color(0xFF1C1C1E) else colors.elevatedBackground,
                        if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA),
                        (abs(offset) / leftReveal).coerceIn(0f, 1f)))
            })
            , content = content)
        }
    }
}

/**
 * A swipe action as a bevelled pixel tile: position and width snap to the [u]-px grid, and it appears whole
 * rather than scaling up (a scaled pixel tile would smear).
 */
@Composable
private fun BoxScope.PixelSwipeTile(
    x: Float,
    width: Float,
    top: Int,
    u: Int,
    color: Color,
    icon: String,
    description: String?,
    px: ReminderPixelColors,
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    val cellsW = (width / u).roundToInt().coerceAtLeast(3)
    val cellsH = with(density) { (38.dp.toPx() / u).roundToInt() }
    val left = (x / u).roundToInt() * u
    Box(
        Modifier.offset { IntOffset(left, top) }
            .size(with(density) { (cellsW * u).toDp() }, with(density) { (cellsH * u).toDp() })
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                val uf = u.toFloat()
                drawPixelPanel(uf, 0f, 0f, cellsW, cellsH, color, lerp(color, Color.White, 0.3f), lerp(color, Color.Black, 0.25f), px.outline)
            },
        contentAlignment = Alignment.Center,
    ) {
        val grid = pixelIconFor(icon)
        if (grid != null) PixelIcon(grid, Color.White, cell = 2.dp)
    }
}
