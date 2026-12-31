package com.todo.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.swipeBackExcluded
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioMenuDragHost
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** Next whole hour of [now] placed on [day] (clamped to 23:00), matching iOS `EditorDates.nextHour(onDayOf:)`. */
internal fun nextWholeHourOnDay(day: LocalDate, now: ZonedDateTime = ZonedDateTime.now()): LocalDateTime {
    val hour = (now.hour + 1).coerceAtMost(23)
    return day.atTime(hour, 0)
}

internal fun nextWholeHourOnDay(dayMillis: Long?, zone: ZoneId = ZoneId.systemDefault()): Long {
    val day = dayMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: LocalDate.now(zone)
    return nextWholeHourOnDay(day, ZonedDateTime.now(zone)).atZone(zone).toInstant().toEpochMilli()
}

internal fun reminderWithDateCleared(reminder: ListReminder): ListReminder =
    reminder.copy(dateEnabled = false, timeEnabled = false, dueAt = null, urgent = false)

internal fun reminderWithUrgent(
    reminder: ListReminder,
    urgent: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
): ListReminder {
    if (!urgent || (reminder.dateEnabled && reminder.timeEnabled && reminder.dueAt != null)) {
        return reminder.copy(urgent = urgent)
    }
    val remZone = reminder.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
    val day = if (reminder.dateEnabled && reminder.dueAt != null) {
        Instant.ofEpochMilli(reminder.dueAt).atZone(remZone).toLocalDate()
    } else {
        LocalDate.now(remZone)
    }
    val nextHourMillis = nextWholeHourOnDay(day, ZonedDateTime.now(remZone))
        .atZone(remZone).toInstant().toEpochMilli()
    return reminder.copy(dateEnabled = true, timeEnabled = true, dueAt = nextHourMillis, timeZoneId = remZone.id, urgent = true)
}

/** Moves the due date to [day], preserving existing clock time when [ListReminder.timeEnabled]; else 23:59. */
internal fun reminderWithDueDay(
    reminder: ListReminder,
    day: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
): ListReminder {
    val remZone = reminder.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
    val time = if (reminder.timeEnabled && reminder.dueAt != null) {
        Instant.ofEpochMilli(reminder.dueAt).atZone(remZone).toLocalTime()
    } else {
        LocalTime.of(23, 59)
    }
    val millis = ZonedDateTime.of(day, time, if (reminder.timeEnabled && reminder.dueAt != null) remZone else zone)
        .toInstant().toEpochMilli()
    return reminder.copy(dateEnabled = true, dueAt = millis)
}

internal data class ReminderMenuData(
    val id: String,
    val reminder: ListReminder,
    val bounds: Rect,
    val allLists: List<UserList> = emptyList(),
    val sections: List<ListSection> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val onDetails: () -> Unit,
    val onToggleFlag: () -> Unit,
    val onDelete: () -> Unit,
    val onToggleComplete: () -> Unit,
    val onToggleUrgent: () -> Unit,
    val onUpdateReminder: ((ListReminder) -> Unit)? = null,
    val onMoveToList: ((String) -> Unit)? = null,
    val onMoveToSection: ((String?) -> Unit)? = null,
    val onIndent: (() -> Unit)? = null,
    val onOutdent: (() -> Unit)? = null,
    val onCut: () -> Unit,
    val customHeaderActions: List<GlasmioCascadingMenuItem>? = null,
    val customMenuItems: List<GlasmioCascadingMenuItem>? = null,
    val additionalMenuItems: List<GlasmioCascadingMenuItem> = emptyList(),
    val cardContent: @Composable BoxScope.() -> Unit,
) {
    var menuBounds: Rect? = null
    var pressRootX: Float? = null
}

internal fun indentReminderIntoParent(
    reminders: List<ListReminder>,
    childId: String,
    parentId: String,
): List<ListReminder> {
    val child = reminders.firstOrNull { it.id == childId } ?: return reminders
    if (child.subtasks.isNotEmpty() || childId == parentId || reminders.none { it.id == parentId }) return reminders
    val sub = ReminderSubtask(
        id = child.id,
        title = child.title,
        completed = child.completed,
        details = child.copy(subtasks = emptyList()),
    )
    return reminders.mapNotNull { item ->
        when (item.id) {
            childId -> null
            parentId -> item.copy(subtasks = item.subtasks + sub)
            else -> item
        }
    }
}

internal fun outdentSubtaskToReminder(
    reminders: List<ListReminder>,
    parentId: String,
    sub: ReminderSubtask,
): List<ListReminder> {
    val parent = reminders.firstOrNull { it.id == parentId } ?: return reminders
    val subIndex = parent.subtasks.indexOfFirst { it.id == sub.id }
    if (subIndex < 0) return reminders
    // Never transfer sibling subtasks onto an outdented completed reminder; otherwise hiding
    // completed items would bury uncompleted siblings under it and make them vanish too.
    val keepAllSiblingsOnParent = sub.completed
    val remainingSubtasks = if (keepAllSiblingsOnParent) {
        parent.subtasks.filterIndexed { index, _ -> index != subIndex }
    } else {
        parent.subtasks.take(subIndex)
    }
    val adoptedSubtasks = if (keepAllSiblingsOnParent) {
        emptyList()
    } else {
        parent.subtasks.drop(subIndex + 1)
    }
    val restored = (sub.details ?: ListReminder(id = sub.id, title = sub.title)).copy(
        id = sub.id,
        title = sub.title,
        completed = sub.completed,
        sectionId = parent.sectionId,
        subtasks = adoptedSubtasks,
    )
    val result = ArrayList<ListReminder>(reminders.size + 1)
    for (item in reminders) {
        if (item.id == parentId) {
            result.add(item.copy(subtasks = remainingSubtasks))
            if (reminders.none { it.id == restored.id }) result.add(restored)
        } else {
            result.add(item)
        }
    }
    return result
}

internal val LocalReminderContextMenu = compositionLocalOf<MutableState<ReminderMenuData?>?> { null }

/**
 * iOS Reminders row interaction wrapper:
 * 1. Left swipe matches `SwipeableListRow` (My Lists): staggered sequential scale-in
 *    (Delete -> Flag -> Details), morphing row corners & gray rounded background, centered
 *    trash icon that snaps left on full-swipe haptic threshold, and dimmed Details/Flag
 *    buttons at full stretch.
 * 2. Press highlights the row within its measured bounds. Long press lifts and scales the card
 *    and Liquid Glass `GlasmioContextMenu` in the root overlay (matching `UserListContextOverlay`)
 *    with continuous drag-to-select support via `GlasmioMenuAnchorState`.
 */
internal data class ReminderRightSwipeAction(
    val label: String,
    val color: Color,
    val onClick: () -> Unit,
)

@Composable
internal fun SwipeableReminderRow(
    id: String,
    activeId: String?,
    enabled: Boolean,
    flagged: Boolean,
    onActivate: (String?) -> Unit,
    onDetails: () -> Unit,
    onToggleFlag: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    swipeEnabled: Boolean = true,
    showFlagAction: Boolean = true,
    onIndent: (() -> Unit)? = null,
    onOutdent: (() -> Unit)? = null,
    rightActions: List<ReminderRightSwipeAction> = emptyList(),
    onBuildMenuData: ((Rect, @Composable BoxScope.() -> Unit) -> ReminderMenuData)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val colors = LocalGlassColors.current
    // Pixel calendar: tiles pop in whole (scaling would smear the cells) and everything slides in cell steps.
    val calPx = LocalReminderPixel.current
    val calU = cellPx(2.dp)
    fun sc(v: Float) = if (calPx != null) (if (v >= 0.5f) 1f else 0f) else v
    fun snapX(v: Float) = if (calPx != null) (v / calU).roundToInt() * calU.toFloat() else v
    val reminderMenu = LocalReminderContextMenu.current
    val menuAnchor = LocalHomeMenuAnchor.current
    val reminderDrag = LocalReminderListDrag.current
    val rowBounds = LocalReminderRowBounds.current
    val draggingState = LocalListSwipeDragging.current
    val shiftTarget = reminderDrag?.shiftFor(id) ?: 0f
    // Key the drag-gap animation on a memoized hash of entry ids: mapping 1000+ entries per row was O(n) per row.
    val dragEntryKey = if (reminderDrag?.id != null) reminderDrag.entriesSignature else 0
    val shift = androidx.compose.runtime.key(reminderDrag?.id != null, dragEntryKey) {
        val value by animateFloatAsState(
            targetValue = shiftTarget,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "reminderListDragGap",
        )
        value
    }
    val currentActivate by rememberUpdatedState(onActivate)
    val currentDelete by rememberUpdatedState(onDelete)
    val currentRightAction by rememberUpdatedState(
        if (rightActions.isNotEmpty()) rightActions.first().onClick else (onOutdent ?: onIndent),
    )
    val hasRightAction = rightActions.isNotEmpty() || onOutdent != null || onIndent != null
    val isOutdent = onOutdent != null && rightActions.isEmpty()
    val currentBuildMenu by rememberUpdatedState(onBuildMenuData)

    var offset by remember(id) { mutableFloatStateOf(0f) }
    var committingRightAction by remember(id) { mutableStateOf(false) }
    // 1 -> 0 while a full right swipe settles before its action runs: the action pill and the
    // swipe card background fade out with the slide instead of vanishing when the row is replaced.
    var commitFade by remember(id) { mutableFloatStateOf(1f) }
    var holding by remember(id) { mutableStateOf(false) }
    val pressProgress by animateFloatAsState(
        targetValue = if (holding) 1f else 0f,
        animationSpec = if (holding) tween(360, easing = FastOutSlowInEasing) else tween(100),
        label = "reminderPress",
    )
    var hapticFired by remember(id) { mutableStateOf(false) }
    val settleJob = remember(id) { mutableStateOf<Job?>(null) }
    var ownBounds by remember(id) { mutableStateOf<Rect?>(null) }
    var rowHeightPx by remember(id) { mutableFloatStateOf(0f) }
    var gestureCoords by remember(id) { mutableStateOf<LayoutCoordinates?>(null) }

    val isMenuOpen = reminderMenu?.value?.id == id

    var rawOffset by remember(id) { mutableFloatStateOf(0f) }
    val button = with(density) { 38.dp.toPx() }
    val gap = with(density) { 8.dp.toPx() }
    val compactThresholdPx = with(density) { 68.dp.toPx() }
    val isCompactRow = rowHeightPx > 0f && rowHeightPx < compactThresholdPx
    val compactPillGap = with(density) { 6.dp.toPx() }
    val compactDetailsW = with(density) { 78.dp.toPx() }
    val compactFlagW = with(density) { (if (flagged) 88.dp else 70.dp).toPx() }
    val compactDeleteW = with(density) { 80.dp.toPx() }
    val compactIndentW = with(density) { (if (isOutdent) 92.dp else 82.dp).toPx() }
    val leftReveal = if (isCompactRow) {
        if (showFlagAction) {
            compactDetailsW + compactFlagW + compactDeleteW + compactPillGap * 4f
        } else {
            compactDetailsW + compactDeleteW + compactPillGap * 3f
        }
    } else {
        if (showFlagAction) button * 3f + gap * 4f else button * 2f + gap * 3f
    }
    val rightReveal = when {
        rightActions.size >= 3 -> with(density) { (74.dp * rightActions.size + 8.dp * (rightActions.size + 1)).toPx() }
        rightActions.size == 1 -> with(density) { 128.dp.toPx() }
        isCompactRow -> compactIndentW + compactPillGap * 2f
        else -> button + gap * 2f
    }
    val actionStart = with(density) { 12.dp.toPx() }
    val indentStepPx = with(density) { 34.dp.toPx() }
    val settleRightTarget = when {
        rightActions.isNotEmpty() -> 0f
        isOutdent -> -indentStepPx
        else -> indentStepPx
    }
    fun commitRightActionWithSettle(startOffset: Float) {
        committingRightAction = true
        currentActivate(null)
        settleJob.value?.cancel()
        settleJob.value = scope.launch {
            try {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        animate(
                            initialValue = 1f,
                            targetValue = 0f,
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                        ) { value, _ -> commitFade = value }
                    }
                    // Stop within half a pixel: the default threshold kept the row visibly still
                    // for ~0.4 s before the indent/outdent applied, which read as a freeze.
                    animate(
                        initialValue = startOffset,
                        targetValue = settleRightTarget,
                        animationSpec = spring(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = 0.5f),
                    ) { value, _ -> offset = value }
                }
                currentRightAction?.invoke()
                offset = 0f
            } finally {
                committingRightAction = false
                commitFade = 1f
            }
        }
    }

    DisposableEffect(id) {
        onDispose {
            settleJob.value?.cancel()
            rowBounds?.remove(id)
            if (reminderDrag?.activePointerId == null) draggingState?.value = false
        }
    }

    LaunchedEffect(activeId, enabled) {
        if (!committingRightAction && (activeId != id || !enabled) && offset != 0f) {
            settleJob.value?.cancel()
            settleJob.value = scope.launch {
                animate(
                    initialValue = offset,
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                ) { value, _ -> offset = value }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .swipeBackExcluded(enabled = abs(offset) > 1f)
            .zIndex(if (abs(offset) > 1f) 5f else 0f)
            .onGloballyPositioned { coords: LayoutCoordinates ->
                if (coords.isAttached) {
                    gestureCoords = coords
                    val topLeft = coords.localToScreen(Offset.Zero)
                    ownBounds = Rect(topLeft, Size(coords.size.width.toFloat(), coords.size.height.toFloat()))
                    rowHeightPx = coords.size.height.toFloat()
                    val rootRect = coords.boundsInRoot()
                    rowBounds?.set(id, rootRect)
                    if (reminderDrag?.id != null && !reminderDrag.settling) {
                        reminderDrag.bounds = reminderDrag.bounds + (id to rootRect)
                    }
                }
            }
            .graphicsLayer {
                alpha = if (reminderDrag?.id == id) 0f else 1f
                translationY = shift
            },
    ) {
        val rowWidth = with(density) { maxWidth.toPx() }
        val leftFullThreshold = maxOf(rowWidth * 0.58f, leftReveal + gap)
        val rightFullThreshold = (rowWidth * 0.5f).coerceAtLeast(rightReveal + gap)
        val leftStretch = (-offset - leftReveal).coerceAtLeast(0f)
        val infoFade = (leftStretch / (leftFullThreshold - leftReveal).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val isFullDelete = (-offset) >= leftFullThreshold
        val trashToLeft by animateFloatAsState(
            targetValue = if (isFullDelete) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 650f),
            label = "trashAlign",
        )

        fun staggeredScale(distance: Float, startPx: Float, endPx: Float): Float {
            val p = ((distance - startPx) / (endPx - startPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val eased = 1f - (1f - p) * (1f - p)
            return if (p <= 0f) 0f else 0.16f + 0.84f * eased
        }
        val dragDist = (-offset).coerceAtLeast(0f)
        val popSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 460f)
        val deleteBase = if (isCompactRow) {
            staggeredScale(dragDist, actionStart, compactDeleteW + compactPillGap * 2f)
        } else {
            staggeredScale(dragDist, actionStart, button + gap * 2f)
        }
        val flagBase = if (isCompactRow) {
            staggeredScale(dragDist, compactDeleteW + compactPillGap, compactDeleteW + compactFlagW + compactPillGap * 3f)
        } else {
            staggeredScale(dragDist, button + gap, button * 2f + gap * 3f)
        }
        val detailsBase = if (isCompactRow) {
            val start = if (showFlagAction) compactDeleteW + compactFlagW + compactPillGap * 2f else compactDeleteW + compactPillGap
            staggeredScale(dragDist, start, leftReveal)
        } else {
            val start = if (showFlagAction) button * 2f + gap * 2f else button + gap
            staggeredScale(dragDist, start, leftReveal)
        }
        val deletePop by animateFloatAsState(if (deleteBase >= 0.95f) 1f else 0f, popSpring, label = "deletePop")
        val flagPop by animateFloatAsState(if (flagBase >= 0.95f) 1f else 0f, popSpring, label = "flagPop")
        val detailsPop by animateFloatAsState(if (detailsBase >= 0.95f) 1f else 0f, popSpring, label = "detailsPop")
        val rightBase = staggeredScale(offset.coerceAtLeast(0f), actionStart, rightReveal)
        val rightPop by animateFloatAsState(if (rightBase >= 0.95f) 1f else 0f, popSpring, label = "rightPop")
        val deleteScale = deleteBase * (0.95f + 0.05f * deletePop)
        val flagScale = flagBase * (0.95f + 0.05f * flagPop)
        val detailsScale = detailsBase * (0.95f + 0.05f * detailsPop)
        val rightScale = rightBase * (0.95f + 0.05f * rightPop)

        // Keep drawing the pill while a commit settles, even once an outdent slides past zero,
        // so it fades out instead of disappearing.
        if (hasRightAction && (offset > 0f || committingRightAction) && !isMenuOpen) {
            if (rightActions.isNotEmpty()) {
                val cardH = with(density) { (rowHeightPx - 12.dp.toPx()).coerceIn(54.dp.toPx(), 78.dp.toPx()).toDp() }
                val rightStretch = (offset - rightReveal).coerceAtLeast(0f)
                val fullProgress = if (rightActions.size > 1) {
                    (rightStretch / (rightFullThreshold - rightReveal).coerceAtLeast(1f)).coerceIn(0f, 1f)
                } else 0f
                val cardW = if (rightActions.size == 1) {
                    (offset - gap * 2f).coerceAtLeast(with(density) { 80.dp.toPx() })
                } else {
                    ((rightReveal - gap * (rightActions.size + 1)) / rightActions.size).coerceAtLeast(with(density) { 64.dp.toPx() })
                }
                rightActions.forEachIndexed { idx, action ->
                    val baseOffset = gap + idx * (cardW + gap)
                    val isFirst = idx == 0
                    val wPx = if (isFirst && rightActions.size > 1 && fullProgress > 0f) {
                        cardW + (offset - gap * 2f - cardW) * fullProgress
                    } else cardW
                    val startPx = if (isFirst) actionStart else idx * (cardW + gap)
                    val endPx = ((idx + 1) * cardW + (idx + 2) * gap).coerceAtMost(rightReveal)
                    val itemBase = staggeredScale(offset.coerceAtLeast(0f), startPx, endPx)
                    val itemPop by animateFloatAsState(if (itemBase >= 0.95f) 1f else 0f, popSpring, label = "rightPop$idx")
                    val itemScale = itemBase * (0.95f + 0.05f * itemPop)
                    val itemAlpha = if (!isFirst && fullProgress > 0f) {
                        (itemBase * (1f - fullProgress)).coerceIn(0f, 1f)
                    } else itemBase.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(snapX(baseOffset).roundToInt(), 0) }
                            .size(width = with(density) { wPx.coerceAtLeast(1f).toDp() }, height = cardH)
                            .graphicsLayer {
                                // Keep the first action's left edge fixed as it stretches.
                                transformOrigin = if (isFirst) TransformOrigin(0f, 0.5f) else TransformOrigin.Center
                                scaleX = sc(itemScale)
                                scaleY = sc(itemScale)
                                alpha = itemAlpha
                            }
                            .swipeActionSurface(shape = RoundedCornerShape(14.dp), color = action.color)
                            .clickable(role = Role.Button) {
                                currentActivate(null)
                                action.onClick()
                            }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = action.label,
                            modifier = if (isFirst && rightActions.size > 1) {
                                Modifier.width(with(density) { (cardW - 12.dp.toPx()).coerceAtLeast(0f).toDp() })
                            } else Modifier.fillMaxWidth(),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 14.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            } else {
            val rightLabel = if (isOutdent) stringResource(R.string.copy_reminder_row_interactions_outdent) else stringResource(R.string.copy_reminder_row_interactions_indent)
            val brownColor = if (colors.isDark) Color(0xFFAC8E68) else Color(0xFFA2845E)
            // While committing, the pill keeps its full size and shrinks/fades with commitFade
            // rather than following the offset (which froze it at about half size).
            val pillScale = if (committingRightAction) 0.6f + 0.4f * commitFade else rightScale
            val rightAlpha = if (committingRightAction) commitFade else rightBase.coerceIn(0f, 1f)
            val rightStretch = (offset - rightReveal).coerceAtLeast(0f)
            if (isCompactRow) {
                val pillW = compactIndentW + rightStretch
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset(snapX(compactPillGap).roundToInt(), 0) }
                        .size(width = with(density) { pillW.toDp() }, height = 34.dp)
                        .graphicsLayer {
                            scaleX = sc(pillScale)
                            if (committingRightAction) transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleY = sc(pillScale)
                            alpha = rightAlpha
                        }
                        .swipeActionSurface(shape = RoundedCornerShape(17.dp), color = brownColor)
                        .clickable(role = Role.Button) {
                            commitRightActionWithSettle(offset)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ReminderIndentIcon(Color.White, outdent = isOutdent, size = 14.dp)
                        CalendarText(rightLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            } else {
                val pillW = button + rightStretch
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset(snapX(gap).roundToInt(), 0) }
                        .graphicsLayer {
                            scaleX = sc(pillScale)
                            if (committingRightAction) transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleY = sc(pillScale)
                            alpha = rightAlpha
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = with(density) { pillW.toDp() }, height = 38.dp)
                            .swipeActionSurface(shape = RoundedCornerShape(19.dp), color = brownColor)
                            .clickable(role = Role.Button) {
                                commitRightActionWithSettle(offset)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        ReminderIndentIcon(Color.White, outdent = isOutdent, size = 21.dp)
                    }
                    Spacer(Modifier.height(4.dp))
                    CalendarText(rightLabel, fontSize = 11.sp, color = colors.secondaryContent, maxLines = 1)
                }
            }
            }
        }

        if (!committingRightAction && offset < 0f && !isMenuOpen) {
            val detailsAlpha = (detailsBase * (1f - infoFade * 0.68f)).coerceIn(0f, 1f)
            val flagAlpha = (flagBase * (1f - infoFade * 0.68f)).coerceIn(0f, 1f)
            val deleteAlpha = deleteBase.coerceIn(0f, 1f)
            val detailsLabel = androidx.compose.ui.res.stringResource(R.string.label_details)
            val flagLabel = androidx.compose.ui.res.stringResource(if (flagged) R.string.copy_reminder_row_interactions_unstar else R.string.copy_reminder_row_interactions_star)
            val deleteLabel = stringResource(R.string.action_delete)

            if (isCompactRow) {
                val compactDetailsX = if (showFlagAction) {
                    -compactDeleteW - compactFlagW - compactPillGap * 3f - leftStretch
                } else {
                    -compactDeleteW - compactPillGap * 2f - leftStretch
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset { IntOffset(snapX(compactDetailsX).roundToInt(), 0) }
                        .size(width = with(density) { compactDetailsW.toDp() }, height = 34.dp)
                        .graphicsLayer {
                            scaleX = sc(detailsScale)
                            scaleY = sc(detailsScale)
                            alpha = detailsAlpha
                        }
                        .swipeActionSurface(shape = RoundedCornerShape(17.dp), color = 
                            lerp(
                                if (colors.isDark) Color(0xFF46454A) else Color(0xFFAEAEB2),
                                if (colors.isDark) Color(0xFF151517) else Color(0xFF8E8E93),
                                infoFade,
                            ),
                        )
                        .clickable(role = Role.Button) {
                            currentActivate(null)
                            onDetails()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (calPx != null) PixelIcon(pixelIconFor("info")!!, Color.White.copy(alpha = 1f - infoFade * 0.5f), cell = if (14 > 16) 2.dp else 1.5.dp) else SwipeInfoGlyph(ink = Color.White.copy(alpha = 1f - infoFade * 0.5f), modifier = Modifier.size(14.dp))
                        CalendarText(detailsLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
                if (showFlagAction) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset { IntOffset(snapX(-compactDeleteW - compactPillGap * 2f - leftStretch).roundToInt(), 0) }
                            .size(width = with(density) { compactFlagW.toDp() }, height = 34.dp)
                            .graphicsLayer {
                                scaleX = sc(flagScale)
                                scaleY = sc(flagScale)
                                alpha = flagAlpha
                            }
                            .swipeActionSurface(shape = RoundedCornerShape(17.dp), color = Color(0xFFFF9500))
                            .clickable(role = Role.Button) {
                                currentActivate(null)
                                onToggleFlag()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (calPx != null) PixelSymbol(if (flagged) "flag.slash.fill" else "flag.fill", Color.White, rows = if (14 > 16) 11 else 8, cell = 2.dp)
                            else if (flagged) ReminderUnflagIcon(tint = Color.White, size = 14.dp)
                            else ReminderFlagFillIcon(tint = Color.White, size = 14.dp)
                            CalendarText(flagLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
                val compactPillW = compactDeleteW + leftStretch
                val compactLabelVisible = infoFade < 0.7f
                val compactContentW = with(density) { (if (compactLabelVisible) 60.dp else 16.dp).toPx() }
                val compactCenteredX = ((compactPillW - compactContentW) * 0.5f).coerceAtLeast(0f)
                val compactLeftX = with(density) { 14.dp.toPx() }
                val compactIconX = compactCenteredX + (compactLeftX - compactCenteredX) * trashToLeft
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset { IntOffset(snapX(-compactPillGap).roundToInt(), 0) }
                        .size(width = with(density) { compactPillW.toDp() }, height = 34.dp)
                        .graphicsLayer {
                            scaleX = sc(deleteScale)
                            scaleY = sc(deleteScale)
                            alpha = deleteAlpha
                        }
                        .swipeActionSurface(shape = RoundedCornerShape(17.dp), color = Color(0xFFFF453A))
                        .clickable(role = Role.Button) {
                            currentActivate(null)
                            currentDelete()
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        modifier = Modifier.offset { IntOffset(snapX(compactIconX).roundToInt(), 0) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (calPx != null) PixelIcon(pixelIconFor("trash.fill")!!, Color.White, cell = 1.5.dp)
                        else MenuTrashIcon(Color.White, modifier = Modifier.size(15.dp))
                        if (compactLabelVisible) {
                            CalendarText(
                                text = deleteLabel,
                                color = Color.White.copy(alpha = (1f - infoFade * 1.4f).coerceIn(0f, 1f)),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            } else {
                val tallDetailsX = if (showFlagAction) {
                    -button * 2 - gap * 3 - leftStretch
                } else {
                    -button - gap * 2 - leftStretch
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset { IntOffset(snapX(tallDetailsX).roundToInt(), 0) }
                        .graphicsLayer {
                            scaleX = sc(detailsScale)
                            scaleY = sc(detailsScale)
                            alpha = detailsAlpha
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .swipeActionSurface(shape = CircleShape, color = 
                                lerp(
                                    if (colors.isDark) Color(0xFF46454A) else Color(0xFFAEAEB2),
                                    if (colors.isDark) Color(0xFF151517) else Color(0xFF8E8E93),
                                    infoFade,
                                ),
                            )
                            .clickable(role = Role.Button) {
                                currentActivate(null)
                                onDetails()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (calPx != null) PixelIcon(pixelIconFor("info")!!, Color.White.copy(alpha = 1f - infoFade * 0.5f), cell = if (22 > 16) 2.dp else 1.5.dp) else SwipeInfoGlyph(ink = Color.White.copy(alpha = 1f - infoFade * 0.5f), modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    CalendarText(detailsLabel, fontSize = 11.sp, color = colors.secondaryContent, maxLines = 1)
                }

                if (showFlagAction) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset { IntOffset(snapX(-button - gap * 2 - leftStretch).roundToInt(), 0) }
                            .graphicsLayer {
                                scaleX = sc(flagScale)
                                scaleY = sc(flagScale)
                                alpha = flagAlpha
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .swipeActionSurface(shape = CircleShape, color = Color(0xFFFF9500))
                                .clickable(role = Role.Button) {
                                    currentActivate(null)
                                    onToggleFlag()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (calPx != null) PixelSymbol(if (flagged) "flag.slash.fill" else "flag.fill", Color.White, rows = if (21 > 16) 11 else 8, cell = 2.dp)
                            else if (flagged) ReminderUnflagIcon(tint = Color.White, size = 21.dp)
                            else ReminderFlagFillIcon(tint = Color.White, size = 21.dp)
                        }
                        Spacer(Modifier.height(4.dp))
                        CalendarText(flagLabel, fontSize = 11.sp, color = colors.secondaryContent, maxLines = 1)
                    }
                }

                val tallPillW = button + leftStretch
                val tallIconW = with(density) { 22.dp.toPx() }
                val tallCenteredX = (tallPillW - tallIconW) * 0.5f
                val tallLeftX = with(density) { 12.dp.toPx() }
                val tallIconX = tallCenteredX + (tallLeftX - tallCenteredX) * trashToLeft
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset { IntOffset(snapX(-gap).roundToInt(), 0) }
                        .graphicsLayer {
                            scaleX = sc(deleteScale)
                            scaleY = sc(deleteScale)
                            alpha = deleteAlpha
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = with(density) { tallPillW.toDp() }, height = 38.dp)
                            .swipeActionSurface(shape = RoundedCornerShape(19.dp), color = Color(0xFFFF453A))
                            .clickable(role = Role.Button) {
                                currentActivate(null)
                                currentDelete()
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (calPx != null) PixelIcon(pixelIconFor("trash.fill")!!, Color.White, cell = 2.dp,
                            modifier = Modifier.offset { IntOffset(snapX(tallIconX).roundToInt(), 0) })
                        else MenuTrashIcon(
                            tint = Color.White,
                            modifier = Modifier.offset { IntOffset(snapX(tallIconX).roundToInt(), 0) }.size(22.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    CalendarText(
                        text = deleteLabel,
                        fontSize = 11.sp,
                        color = colors.secondaryContent.copy(alpha = (1f - infoFade * 1.4f).coerceIn(0f, 1f)),
                        maxLines = 1,
                    )
                }
            }
        }

        val p = when {
            offset != 0f -> 0f
            holding -> pressProgress.coerceAtLeast(0.15f)
            else -> pressProgress
        }
        val hoverAlpha by animateFloatAsState(
            targetValue = if (reminderDrag?.hovered == id) 0.16f else 0f,
            animationSpec = tween(durationMillis = 160),
            label = "reminderHoverBgAlpha",
        )
        val swipeDivisor = if (offset > 0f) rightReveal else leftReveal
        val swipeFraction = (abs(offset) / swipeDivisor).coerceIn(0f, 1f)
        val swipeCornerDp = ((abs(offset) / (button + gap)).coerceIn(0f, 1f) * 20f).dp
        val hoverCornerDp = if (hoverAlpha > 0.005f) 16.dp else 0.dp
        // The highlight becomes visible as soon as a press or swipe starts, so
        // its corners must already be rounded on that first visible frame.
        val highlightCornerDp = if (p > 0f || offset != 0f) 16.dp else 0.dp
        val activeCornerDp = maxOf(swipeCornerDp, highlightCornerDp, hoverCornerDp)

        val swipeCardColor = if (offset == 0f) Color.Transparent else lerp(
            if (colors.isDark) Color(0xFF1C1C1E) else colors.elevatedBackground,
            if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA),
            swipeFraction,
        ).let { card ->
            // Fade the card out while an indent/outdent settles, so the replacement row (which
            // has no card) does not make it flash away.
            if (committingRightAction) card.copy(alpha = card.alpha * commitFade) else card
        }
        val targetLiftBg = if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)
        val liftCardColor = if (p > 0.005f) {
            targetLiftBg.copy(alpha = targetLiftBg.alpha * p)
        } else {
            Color.Transparent
        }
        val hoverCardColor = if (hoverAlpha > 0.005f) {
            colors.tertiaryContent.copy(alpha = hoverAlpha)
        } else {
            Color.Transparent
        }
        val rowBgColor = when {
            hoverAlpha > 0.005f -> hoverCardColor
            p > 0.005f -> liftCardColor
            else -> swipeCardColor
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(snapX(offset).roundToInt(), 0) }
                .graphicsLayer {
                    alpha = if (isMenuOpen) 0f else 1f
                }
                .swipeActionSurface(rowBgColor, RoundedCornerShape(activeCornerDp), raised = false)
                .pointerInput(id, enabled, hasRightAction, rowWidth) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        // A full swipe is still settling before its indent/outdent applies. A new touch
                        // here used to cancel that job, silently dropping the level change.
                        if (committingRightAction) return@awaitEachGesture
                        var travel = Offset.Zero
                        var drag: PointerInputChange? = null
                        val edgeGuardPx = with(density) { 16.dp.toPx() }
                        val maxRight = if (hasRightAction) rowWidth - gap else 0f
                        holding = true
                        val releasedBeforeHold = try {
                            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed || change.isConsumed) break
                                    travel += change.positionChange()
                                    if (abs(travel.y) > viewConfiguration.touchSlop && abs(travel.y) >= abs(travel.x)) {
                                        break
                                    }
                                    val allowRight = swipeEnabled && (offset < -1f || (hasRightAction && down.position.x > edgeGuardPx))
                                    val allowHorizontal = swipeEnabled && (travel.x < 0f || allowRight)
                                    if (abs(travel.x) > viewConfiguration.touchSlop && allowHorizontal && abs(travel.x) > abs(travel.y) * 1.2f) {
                                        change.consume()
                                        settleJob.value?.cancel()
                                        drag = change
                                        currentActivate(id)
                                        val slopAdj = if (travel.x < 0f) viewConfiguration.touchSlop else -viewConfiguration.touchSlop
                                        val maxLeft = rowWidth - gap
                                        val revealRef = if (travel.x > 0f) rightReveal else leftReveal
                                        rawOffset = inverseNonLinearSwipeOffset(offset, revealRef, if (offset >= 0f) maxRight else maxLeft) +
                                            (travel.x + slopAdj)
                                        if (!hasRightAction && rawOffset > 0f) rawOffset = 0f
                                        val activeMax = if (rawOffset >= 0f) maxRight else maxLeft
                                        val activeReveal = if (rawOffset >= 0f) rightReveal else leftReveal
                                        offset = nonLinearSwipeOffset(rawOffset, activeReveal, activeMax)
                                            .coerceIn(-maxLeft, maxRight)
                                        break
                                    }
                                }
                                true
                            }
                        } finally {
                            holding = false
                        }

                        if (releasedBeforeHold == null && reminderMenu != null && reminderMenu.value == null) {
                            // Long-press threshold reached: open floating card + Liquid Glass menu IMMEDIATELY while finger is held down!
                            settleJob.value?.cancel()
                            offset = 0f
                            currentActivate(null)
                            val bounds = ownBounds
                            val builder = currentBuildMenu
                            val canDragRow = reminderDrag != null && reminderDrag.canDrag(id)
                            if (bounds != null && (builder != null || canDragRow)) {
                                val selection = menuAnchor?.dragSelection
                                val token = Any()
                                val origin = gestureCoords?.takeIf { it.isAttached }?.localToScreen(down.position)
                                val downRootStart = gestureCoords?.takeIf { it.isAttached }?.localToRoot(down.position)
                                val acquired = builder != null && origin != null && selection?.acquire(token, origin) == true
                                val menuData = builder?.invoke(bounds, content)?.apply {
                                    pressRootX = downRootStart?.x
                                }
                                if (menuData != null) reminderMenu.value = menuData
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                var movingRow = false
                                var releasedRow = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        val point = gestureCoords?.takeIf { it.isAttached }?.localToScreen(change.position)
                                        val rootPoint = gestureCoords?.takeIf { it.isAttached }?.localToRoot(change.position)
                                        val mBounds = menuData?.menuBounds
                                        val hotPad = with(density) { 16.dp.toPx() }
                                        val cornerPad = with(density) { 56.dp.toPx() }
                                        val downRootPos = downRootStart ?: bounds.center
                                        val dxFromDown = if (rootPoint != null) rootPoint.x - downRootPos.x else 0f
                                        val dyFromDown = if (rootPoint != null) rootPoint.y - downRootPos.y else 0f
                                        val menuOnRight = mBounds != null && downRootPos.x < mBounds.left
                                        val menuOnLeft = mBounds != null && downRootPos.x > mBounds.right
                                        val inMenuBody = rootPoint != null && mBounds != null &&
                                            rootPoint.x in (mBounds.left - hotPad)..(mBounds.right + hotPad) &&
                                            rootPoint.y in (mBounds.top - hotPad)..(mBounds.bottom + hotPad)
                                        val inCornerApproach = rootPoint != null && mBounds != null &&
                                            (dyFromDown * (mBounds.center.y - downRootPos.y) > 0f) &&
                                            when {
                                                menuOnRight -> dxFromDown > with(density) { 6.dp.toPx() } &&
                                                    rootPoint.x >= (mBounds.left - cornerPad) &&
                                                    rootPoint.x <= (mBounds.right + hotPad) &&
                                                    rootPoint.y in minOf(downRootPos.y, mBounds.top - hotPad)..maxOf(downRootPos.y, mBounds.bottom + hotPad)
                                                menuOnLeft -> dxFromDown < -with(density) { 6.dp.toPx() } &&
                                                    rootPoint.x <= (mBounds.right + cornerPad) &&
                                                    rootPoint.x >= (mBounds.left - hotPad) &&
                                                    rootPoint.y in minOf(downRootPos.y, mBounds.top - hotPad)..maxOf(downRootPos.y, mBounds.bottom + hotPad)
                                                else -> false
                                            }
                                        val headingIntoMenu = rootPoint != null && mBounds != null &&
                                            rootPoint.x in (mBounds.left - hotPad)..(mBounds.right + hotPad) &&
                                            (dyFromDown * (mBounds.center.y - downRootPos.y) > 0f) &&
                                            abs(dyFromDown) < abs(mBounds.center.y - downRootPos.y) + mBounds.height * 0.5f &&
                                            rootPoint.y in minOf(downRootPos.y, mBounds.top)..maxOf(downRootPos.y, mBounds.bottom)
                                        val inMenuHotZone = inMenuBody || inCornerApproach
                                        val rootRect = rowBounds?.get(id)
                                        if (!movingRow && canDragRow &&
                                            change.pressed && rootPoint != null && rootRect != null &&
                                            !inMenuHotZone && !headingIntoMenu &&
                                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop * 2
                                        ) {
                                            movingRow = true
                                            if (menuData != null) reminderMenu.value = null
                                            if (acquired) selection?.finish(token)
                                            val downRoot = gestureCoords?.takeIf { it.isAttached }?.localToRoot(down.position) ?: rootPoint
                                            reminderDrag!!.start(id, rootRect, downRoot, content, rowBounds ?: emptyMap(), pointerId = down.id)
                                            draggingState?.value = true
                                            break
                                        }
                                        if (acquired && point != null) {
                                            if (!change.pressed) selection?.finish(token, point)
                                            else if ((point - origin!!).getDistance() > 4.dp.toPx() || selection?.position != null) {
                                                selection?.move(token, point)
                                            }
                                        }
                                        event.changes.forEach { it.consume() }
                                        if (!change.pressed) break
                                    }
                                } finally {
                                    if (acquired) selection?.finish(token)
                                    if (movingRow && !releasedRow && reminderDrag?.activePointerId == null) {
                                        reminderDrag?.clear()
                                        draggingState?.value = false
                                    }
                                }
                            }
                        } else if (drag != null) {
                            var completed = false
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
                                if (!hasRightAction && rawOffset > 0f) rawOffset = 0f
                                val maxLeft = rowWidth - gap
                                val activeMax = if (rawOffset >= 0f) maxRight else maxLeft
                                val activeReveal = if (rawOffset >= 0f) rightReveal else leftReveal
                                offset = nonLinearSwipeOffset(rawOffset, activeReveal, activeMax)
                                    .coerceIn(-maxLeft, maxRight)
                                change.consume()
                                val activeThreshold = if (offset >= 0f) rightFullThreshold else leftFullThreshold
                                if (abs(offset) >= activeThreshold && !hapticFired) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    hapticFired = true
                                } else if (abs(offset) < activeThreshold) {
                                    hapticFired = false
                                }
                            }
                            val release = offset
                            hapticFired = false
                            if (completed && release <= -leftFullThreshold) {
                                currentActivate(null)
                                currentDelete()
                            } else if (completed && hasRightAction && release >= rightFullThreshold) {
                                commitRightActionWithSettle(release)
                            } else {
                                val target = when {
                                    hasRightAction && release > rightReveal * 0.5f -> rightReveal
                                    release < -leftReveal * 0.5f -> -leftReveal
                                    else -> 0f
                                }
                                currentActivate(if (target == 0f) null else id)
                                settleJob.value = scope.launch {
                                    animate(
                                        initialValue = release,
                                        targetValue = target,
                                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                                    ) { value, _ -> offset = value }
                                }
                            }
                        }
                    }
                }
                .padding(horizontal = 8.dp),
            content = content,
        )
    }
}

/**
 * Root-level Liquid Glass Context Menu overlay matching `UserListContextOverlay.kt` 1:1:
 * Rendered in `MainActivity`'s root `Box(Modifier.matchParentSize().zIndex(3f))` so
 * `GlasmioContextMenu` receives the live `appBackdrop` and `GlasmioMenuAnchorState`.
 */
@Composable
internal fun ReminderContextMenuOverlay(
    data: ReminderMenuData,
    anchorState: GlasmioMenuAnchorState,
    onDismiss: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val progress = remember(data.id) { Animatable(0f) }
    var closing by remember(data.id) { mutableStateOf(false) }
    var overlayOrigin by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(data.id) {
        progress.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 385.5f))
    }

    val dismissWithAction: ((() -> Unit)?) -> Unit = { action ->
        if (!closing) {
            closing = true
            scope.launch {
                progress.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 280f))
                onDismiss()
                action?.invoke()
            }
        }
    }

    BackHandler(!closing) { dismissWithAction(null) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) overlayOrigin = coords.localToScreen(Offset.Zero)
            },
    ) {
        // 1. Scrim matching UserListContextOverlay (read progress inside graphicsLayer to avoid recomposition)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    alpha = (if (colors.isDark) 0.55f else 0.25f) * p
                }
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissWithAction(null) },
                ),
        )

        val origin = overlayOrigin ?: return@BoxWithConstraints
        val bounds = data.bounds.translate(-origin.x, -origin.y)
        val safeTopPx = with(density) { 52.dp.toPx() }
        val safeBottomPx = with(density) { (maxHeight - 28.dp).toPx() }.coerceAtLeast(safeTopPx + bounds.height)
        val menuGapPx = with(density) { 10.dp.toPx() }
        val reminderForSizing = data.reminder
        val itemCount = 5 +
            (if (data.allLists.isNotEmpty() && data.onMoveToList != null) 1 else 0) +
            (if (data.sections.isNotEmpty() && data.onUpdateReminder != null) 1 else 0) +
            (if (data.onUpdateReminder != null && data.availableTags.isNotEmpty()) 1 else 0) +
            (if (data.onUpdateReminder != null) 1 else 0) +
            (if (data.onOutdent != null || data.onIndent != null) 1 else 0)
        val sepCount = 2 + if (data.allLists.isNotEmpty() && data.onMoveToList != null) 1 else 0
        val estMenuH = minOf(
            with(density) { (20.dp + 76.dp + 44.dp * itemCount + 12.dp * sepCount).toPx() },
            (safeBottomPx - safeTopPx).coerceAtLeast(with(density) { 180.dp.toPx() }),
        )
        val clampedMaxTop = (safeBottomPx - bounds.height).coerceAtLeast(safeTopPx)
        val maxTopBelow = (safeBottomPx - menuGapPx - estMenuH - bounds.height).coerceIn(safeTopPx, clampedMaxTop)
        val shiftBelow = bounds.top.coerceIn(safeTopPx, maxTopBelow) - bounds.top
        val minTopAbove = (safeTopPx + menuGapPx + estMenuH).coerceIn(safeTopPx, clampedMaxTop)
        val shiftAbove = bounds.top.coerceIn(minTopAbove, clampedMaxTop) - bounds.top
        val menuAbove = kotlin.math.abs(shiftAbove) < kotlin.math.abs(shiftBelow)
        val cardShiftY = if (menuAbove) shiftAbove else shiftBelow
        val shiftedCardBounds = bounds.translate(0f, cardShiftY)
        val menuAnchorBounds = if (menuAbove) {
            Rect(shiftedCardBounds.left, shiftedCardBounds.top - menuGapPx, shiftedCardBounds.right, shiftedCardBounds.top - menuGapPx)
        } else {
            Rect(shiftedCardBounds.left, shiftedCardBounds.bottom + menuGapPx, shiftedCardBounds.right, shiftedCardBounds.bottom + menuGapPx)
        }
        val pressX = data.pressRootX
        val relX = if (pressX != null && bounds.width > 1f) {
            ((pressX - bounds.left) / bounds.width).coerceIn(0f, 1f)
        } else 0.5f
        val menuCenterHorizontally = relX in 0.42f..0.58f
        val menuExpandFromAnchor = when {
            relX < 0.42f -> Alignment.End
            relX > 0.58f -> Alignment.Start
            else -> Alignment.CenterHorizontally
        }
        val estMenuW = with(density) { 280.dp.toPx() }.coerceAtMost(shiftedCardBounds.width)
        val estMenuLeft = when (menuExpandFromAnchor) {
            Alignment.End -> shiftedCardBounds.right - estMenuW
            Alignment.Start -> shiftedCardBounds.left
            else -> shiftedCardBounds.center.x - estMenuW / 2f
        }
        androidx.compose.runtime.SideEffect {
            if (data.menuBounds == null) {
                data.menuBounds = if (menuAbove) {
                    Rect(estMenuLeft, shiftedCardBounds.top - menuGapPx - estMenuH, estMenuLeft + estMenuW, shiftedCardBounds.top - menuGapPx)
                } else {
                    Rect(estMenuLeft, shiftedCardBounds.bottom + menuGapPx, estMenuLeft + estMenuW, shiftedCardBounds.bottom + menuGapPx + estMenuH)
                }
            }
        }

        val left = with(density) { bounds.left.toDp() }
        val top = with(density) { bounds.top.toDp() }
        val width = with(density) { bounds.width.toDp() }
        val height = with(density) { bounds.height.toDp() }
        val sideRoom = minOf(left, maxWidth - left - width).coerceAtLeast(0.dp)
        val maxScale = if (width > 0.dp) minOf(1.045f, 1f + 2f * (sideRoom / width)) else 1f

        // 2. Floating card clone with smooth shift to keep card & menu on opposite sides
        val previewPx = LocalReminderPixel.current
        val previewU = cellPx(2.dp)
        Box(
            modifier = Modifier
                .offset(x = left, y = top)
                .size(width, height)
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    val scale = 1f + (maxScale - 1f) * p
                    scaleX = scale
                    scaleY = scale
                    translationY = cardShiftY * p
                    if (previewPx != null) return@graphicsLayer
                    val cardShape = RoundedCornerShape(16.dp)
                    shape = cardShape
                    clip = true
                    shadowElevation = 20.dp.toPx() * p
                    val shadowTint = Color.Black.copy(alpha = (if (colors.isDark) 0.55f else 0.26f) * p)
                    ambientShadowColor = shadowTint
                    spotShadowColor = shadowTint
                }
                .drawBehind {
                    if (previewPx != null) {
                        drawPixelCard(previewU, previewPx)
                        return@drawBehind
                    }
                    val bgAlpha = if (closing) progress.value.coerceIn(0f, 1f) else 1f
                    if (bgAlpha > 0f) {
                        drawRect((if (colors.isDark) Color(0xFF3A3A3C) else colors.elevatedBackground).copy(alpha = bgAlpha))
                    }
                }
                .padding(horizontal = 8.dp),
        ) {
            data.cardContent(this)
            // Do not let controls in the lifted preview receive a fresh tap.
            // The pointer that opened the menu still belongs to the row's drag handler.
            Box(Modifier.matchParentSize().clickable(indication = null, interactionSource = null) { dismissWithAction(null) })
        }

        // 3. Built-in glasmio-ui GlasmioCascadingMenu with native Liquid Glass morphing submenus
        val reminder = data.reminder
        val detailsStr = androidx.compose.ui.res.stringResource(R.string.label_details)
        val flagStr = androidx.compose.ui.res.stringResource(if (reminder.flagged) R.string.copy_reminder_row_interactions_unstar else R.string.copy_reminder_row_interactions_star)
        val deleteStr = stringResource(R.string.action_delete)
        val completeStr = androidx.compose.ui.res.stringResource(if (reminder.completed) R.string.copy_reminder_row_interactions_mark_as_incomplete else R.string.copy_reminder_row_interactions_mark_as_completed)
        val dueDateStr = stringResource(R.string.copy_reminder_row_interactions_due_date)
        val todayStr = stringResource(R.string.copy_reminder_row_interactions_today)
        val tomorrowStr = stringResource(R.string.copy_reminder_row_interactions_tomorrow)
        val nextWeekStr = stringResource(R.string.copy_reminder_row_interactions_next_week)
        val clearDateStr = stringResource(R.string.copy_reminder_row_interactions_clear_date)
        val urgentStr = androidx.compose.ui.res.stringResource(if (reminder.urgent) R.string.copy_reminder_row_interactions_remove_urgent else R.string.copy_reminder_row_interactions_mark_as_urgent)
        val moveToListStr = stringResource(R.string.copy_reminder_row_interactions_move_to_list)
        val moveToSectionStr = stringResource(R.string.copy_reminder_row_interactions_move_to_section)
        val othersStr = stringResource(R.string.copy_reminder_row_interactions_others)
        val tagsStr = stringResource(R.string.copy_reminder_row_interactions_tags)
        val priorityStr = stringResource(R.string.copy_reminder_row_interactions_priority)
        val priorityLabels = listOf(
            0 to stringResource(R.string.copy_reminder_row_interactions_none),
            1 to stringResource(R.string.copy_reminder_row_interactions_low),
            2 to stringResource(R.string.copy_reminder_row_interactions_medium),
            3 to stringResource(R.string.copy_reminder_row_interactions_high),
        )
        val outdentStr = stringResource(R.string.copy_reminder_row_interactions_outdent_reminder)
        val indentStr = stringResource(R.string.copy_reminder_row_interactions_indent_reminder)
        val cutStr = stringResource(R.string.copy_reminder_row_interactions_cut)
        val copyStr = stringResource(R.string.copy_reminder_row_interactions_copy_title)
        val headerActions = remember(data.id, reminder.flagged, detailsStr, flagStr, deleteStr, colors.content, colors.destructive) {
            listOf(
                GlasmioCascadingMenuItem(
                    title = detailsStr,
                    icon = { MenuInfoIcon(colors.content) },
                    onClick = data.onDetails,
                ),
                GlasmioCascadingMenuItem(
                    title = flagStr,
                    icon = {
                        if (reminder.flagged) ReminderUnflagIcon(tint = colors.content, size = 22.dp)
                        else ReminderFlagFillIcon(tint = colors.content, size = 22.dp)
                    },
                    onClick = data.onToggleFlag,
                ),
                GlasmioCascadingMenuItem(
                    title = deleteStr,
                    icon = { MenuTrashIcon(colors.destructive) },
                    destructive = true,
                    onClick = data.onDelete,
                ),
            )
        }

        val menuItems = remember(
            data.id, reminder, data.allLists, data.sections, data.availableTags,
            completeStr, dueDateStr, todayStr, tomorrowStr, nextWeekStr, clearDateStr,
            urgentStr, moveToListStr, moveToSectionStr, othersStr, tagsStr, priorityStr,
            priorityLabels, outdentStr, indentStr, cutStr, copyStr,
        ) {
            val zone = ZoneId.systemDefault()
            buildList {
                add(
                    GlasmioCascadingMenuItem(
                        title = completeStr,
                        systemName = "checkmark.circle",
                        onClick = data.onToggleComplete,
                    ),
                )
                data.onUpdateReminder?.let { update ->
                    add(
                        GlasmioCascadingMenuItem(
                            title = dueDateStr,
                            systemName = "calendar",
                            children = listOf(
                                GlasmioCascadingMenuItem(todayStr) {
                                    update(reminderWithDueDay(reminder, LocalDate.now(zone), zone))
                                },
                                GlasmioCascadingMenuItem(tomorrowStr) {
                                    update(reminderWithDueDay(reminder, LocalDate.now(zone).plusDays(1), zone))
                                },
                                GlasmioCascadingMenuItem(nextWeekStr) {
                                    update(reminderWithDueDay(reminder, LocalDate.now(zone).plusWeeks(1), zone))
                                },
                                GlasmioCascadingMenuItem(clearDateStr, destructive = true, separatorBefore = true) {
                                    update(reminderWithDateCleared(reminder))
                                },
                            ),
                        ),
                    )
                }
                add(
                    GlasmioCascadingMenuItem(
                        title = urgentStr,
                        systemName = "bell.badge",
                        onClick = data.onToggleUrgent,
                    ),
                )
                if (data.onMoveToList != null && data.allLists.isNotEmpty()) {
                    add(
                        GlasmioCascadingMenuItem(
                            title = moveToListStr,
                            systemName = "list.bullet",
                            separatorBefore = true,
                            children = data.allLists.filter { !it.isGroup }.map { target ->
                                GlasmioCascadingMenuItem(target.name) {
                                    data.onMoveToList.invoke(target.id)
                                }
                            },
                        ),
                    )
                }
                if (data.onMoveToSection != null && data.sections.isNotEmpty()) {
                    add(
                        GlasmioCascadingMenuItem(
                            title = moveToSectionStr,
                            systemName = "folder",
                            children = listOf(
                                GlasmioCascadingMenuItem(othersStr) {
                                    data.onMoveToSection.invoke(null)
                                },
                            ) + data.sections.map { sec ->
                                GlasmioCascadingMenuItem(sec.title) {
                                    data.onMoveToSection.invoke(sec.id)
                                }
                            },
                        ),
                    )
                }
                if (data.onUpdateReminder != null && data.availableTags.isNotEmpty()) {
                    add(
                        GlasmioCascadingMenuItem(
                            title = tagsStr,
                            icon = { ReminderHashTagIcon(tint = colors.content, size = 20.dp) },
                            children = data.availableTags.map { tag ->
                                val selectedTag = tag in reminder.tags
                                GlasmioCascadingMenuItem(
                                    title = "#$tag",
                                    systemName = if (selectedTag) "checkmark" else null,
                                ) {
                                    val nextTags = if (selectedTag) reminder.tags - tag else reminder.tags + tag
                                    data.onUpdateReminder.invoke(reminder.copy(tags = nextTags))
                                }
                            },
                        ),
                    )
                }
                data.onUpdateReminder?.let { update ->
                    add(
                        GlasmioCascadingMenuItem(
                            title = priorityStr,
                            icon = {
                                Text(
                                    text = "!",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.content,
                                )
                            },
                            children = priorityLabels.map { (pVal, label) ->
                                GlasmioCascadingMenuItem(
                                    title = label,
                                    systemName = if (reminder.priority == pVal) "checkmark" else null,
                                ) {
                                    update(reminder.copy(priority = pVal))
                                }
                            },
                        ),
                    )
                }
                // Level changes wait for the lifted card to settle back into its row; otherwise the
                // closing clone and the re-parented row show at once. The row composed at its new
                // level then springs from the old indent instead of jumping.
                val levelChangeId = data.id.substringAfterLast(':')
                data.onOutdent?.let { outdent ->
                    add(
                        GlasmioCascadingMenuItem(
                            title = outdentStr,
                            icon = { ReminderIndentIcon(tint = colors.content, outdent = true, size = 20.dp) },
                            dismissOnClick = false,
                            onClick = {
                                dismissWithAction {
                                    ReminderIndentTransitions.put(levelChangeId, 34f)
                                    outdent()
                                }
                            },
                        ),
                    )
                } ?: data.onIndent?.let { indent ->
                    add(
                        GlasmioCascadingMenuItem(
                            title = indentStr,
                            icon = { ReminderIndentIcon(tint = colors.content, outdent = false, size = 20.dp) },
                            dismissOnClick = false,
                            onClick = {
                                dismissWithAction {
                                    ReminderIndentTransitions.put(levelChangeId, 0f)
                                    indent()
                                }
                            },
                        ),
                    )
                }
                add(
                    GlasmioCascadingMenuItem(
                        title = cutStr,
                        systemName = "scissors",
                        separatorBefore = true,
                        onClick = {
                            copyReminderToClipboard(context, reminder)
                            data.onCut()
                        },
                    ),
                )
                add(
                    GlasmioCascadingMenuItem(
                        title = copyStr,
                        systemName = "doc.on.doc",
                        dismissOnClick = false,
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Reminder title", reminder.title))
                            dismissWithAction(null)
                        },
                    ),
                )
            }
        }

        GlasmioMenuDragHost(anchorState) {
            GlasmioCascadingMenu(
                anchorBounds = menuAnchorBounds,
                items = data.customMenuItems ?: (menuItems + data.additionalMenuItems),
                headerActions = data.customHeaderActions ?: headerActions,
                title = reminder.title,
                expandedDescription = "",
                collapsedDescription = "",
                onDismiss = { dismissWithAction(null) },
                menuAnchorState = anchorState,
                useAccentIcons = false,
                centerHorizontally = menuCenterHorizontally,
                expandFromAnchor = menuExpandFromAnchor,
                morphFromAnchor = false,
                onMenuBoundsChanged = { data.menuBounds = it },
            )
        }
    }
}

@Composable
private fun TopContextAction(
    systemName: String,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        SfIcon(systemName, contentDescription = label, tint = tint, size = 20.dp)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 11.sp, color = tint, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SwipeInfoGlyph(ink: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = (size.minDimension * 0.08f).coerceAtLeast(1.3.dp.toPx())
        val x = size.width * 0.5f
        drawCircle(ink, stroke * 0.6f, Offset(x, size.height * 0.2f))
        drawLine(ink, Offset(x - stroke, size.height * 0.4f), Offset(x, size.height * 0.4f), stroke)
        drawLine(ink, Offset(x, size.height * 0.4f), Offset(x, size.height * 0.8f), stroke)
        drawLine(ink, Offset(x - stroke * 1.6f, size.height * 0.8f), Offset(x + stroke * 1.6f, size.height * 0.8f), stroke)
    }
}

private fun copyReminderToClipboard(context: Context, reminder: ListReminder) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val text = buildString {
        append(reminder.title)
        if (reminder.notes.isNotBlank()) {
            append("\n")
            append(reminder.notes)
        }
    }
    cm.setPrimaryClip(ClipData.newPlainText("Reminder", text))
}

@Composable
internal fun ReminderRowInteractions(
    id: String,
    enabled: Boolean,
    flagged: Boolean,
    completed: Boolean,
    reminder: ListReminder,
    availableTags: List<String>,
    sections: List<ListSection> = emptyList(),
    onUpdate: (ListReminder) -> Unit,
    onDetails: () -> Unit,
    onFlag: () -> Unit,
    onDelete: () -> Unit,
    onComplete: () -> Unit,
    onMoveUp: (() -> Boolean)? = null,
    onMoveDown: (() -> Boolean)? = null,
    onIndent: (() -> Unit)? = null,
    onOutdent: (() -> Unit)? = null,
    rightActions: List<ReminderRightSwipeAction> = emptyList(),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var activeSwipeId by remember { mutableStateOf<String?>(null) }

    SwipeableReminderRow(
        id = id,
        activeId = activeSwipeId,
        modifier = modifier,
        enabled = enabled,
        flagged = flagged,
        onActivate = { activeSwipeId = it },
        onDetails = onDetails,
        onToggleFlag = onFlag,
        onDelete = onDelete,
        onIndent = onIndent,
        onOutdent = onOutdent,
        rightActions = rightActions,
        onBuildMenuData = { bounds, clone ->
            ReminderMenuData(
                id = id,
                reminder = reminder,
                bounds = bounds,
                sections = sections,
                availableTags = availableTags,
                onDetails = onDetails,
                onToggleFlag = onFlag,
                onDelete = onDelete,
                onToggleComplete = onComplete,
                onToggleUrgent = { onUpdate(reminderWithUrgent(reminder, !reminder.urgent)) },
                onUpdateReminder = onUpdate,
                onIndent = onIndent,
                onOutdent = onOutdent,
                onCut = onDelete,
                cardContent = clone,
            )
        },
    ) {
        content()
    }
}
