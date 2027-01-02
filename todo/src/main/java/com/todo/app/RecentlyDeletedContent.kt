package com.todo.app

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState

@Composable
internal fun RecentlyDeletedContent(
    renderLazyColumn: DetailLazyListRenderer,
    items: List<DeletedReminder>,
    userLists: List<UserList>,
    selection: ReminderSelection,
    menuOpen: Boolean,
    menuAnchor: GlasmioMenuAnchorState,
    onCloseMenu: () -> Unit,
    onRecoverToDefault: (DeletedReminder) -> Unit,
    onRequestMove: (Set<String>) -> Unit,
    onPermanentDelete: (Set<String>) -> Unit,
    onReorderByIds: (List<String>) -> Unit,
    onDeleteAll: () -> Unit,
    onRecoverAll: () -> Unit = {},
    searchQuery: String = "",
) {
    val colors = LocalGlassColors.current
    val view = LocalView.current
    val reminderDrag = LocalReminderListDrag.current
    var pendingRecover by remember { mutableStateOf<DeletedReminder?>(null) }
    var retainedRecover by remember { mutableStateOf<DeletedReminder?>(null) }
    pendingRecover?.let { retainedRecover = it }

    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    val listState = LocalDetailLazyListState.current
    val orderedIds = remember(items) { items.map { it.reminder.id } }
    val latestIds by rememberUpdatedState(orderedIds)
    val latestReorder by rememberUpdatedState(onReorderByIds)
    val latestDelete by rememberUpdatedState(onPermanentDelete)

    val filteredItems = remember(items, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) items
        else items.filter {
            it.reminder.title.contains(q, ignoreCase = true) ||
                it.reminder.notes.contains(q, ignoreCase = true)
        }
    }

    // Register items in ReminderListDrag so long-press drag can reorder or cross-drop onto Home lists.
    val dragEntries = remember(filteredItems) {
        filteredItems.map { deleted ->
            ReminderDragEntry.MainTask(
                dragId = deleted.reminder.id,
                reminder = deleted.reminder,
                sectionId = null,
            )
        }
    }
    val recentlyDeletedTitle = stringResource(R.string.copy_recently_deleted_content_recently_deleted)
    LaunchedEffect(reminderDrag, dragEntries, items) {
        if (reminderDrag != null) {
            reminderDrag.list = UserList(
                id = "recently-deleted",
                name = recentlyDeletedTitle,
                color = Color(0xFF647582),
                icon = "trash",
                reminders = items.map { it.reminder },
            )
            reminderDrag.entries = dragEntries
            reminderDrag.onCommitList = { updated ->
                latestReorder(updated.reminders.map { it.id })
            }
            reminderDrag.onRemoveFromSource = { _, entry ->
                if (entry is ReminderDragEntry.MainTask) {
                    latestDelete(setOf(entry.reminder.id))
                }
            }
        }
    }

    val validIds = remember(orderedIds) {
        buildSet {
            addAll(orderedIds)
        }
    }
    SideEffect { selection.allIds = validIds }
    LaunchedEffect(validIds) {
        val nextSelected = selection.selected.intersect(validIds)
        if (nextSelected != selection.selected) {
            selection.selected = nextSelected
        }
    }

    BackHandler(enabled = selection.active) {
        selection.finish()
    }

    val selectionEntry by animateFloatAsState(
        targetValue = if (selection.active) 1f else 0f,
        animationSpec = tween(280),
        label = "recentlyDeletedSelectionEntry",
    )
    val cardBg = if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val moveStr = stringResource(R.string.copy_recently_deleted_content_move)
    val deleteStr = stringResource(R.string.action_delete)
    val recoverStr = stringResource(R.string.copy_recently_deleted_content_recover)

    // Keep dialogs and selection above the lazy rows so scrolling a row offscreen
    // cannot dismiss its prompt or change which records are selected.
    renderLazyColumn.Render(null) {
        item(key = "deleted-info") {
            Text(
                text = stringResource(R.string.copy_recently_deleted_content_reminders_are_available_here_for_30_days_afte),
                color = colors.secondaryContent,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 14.dp),
            )
        }
        if (filteredItems.isEmpty()) {
            item(key = "deleted-empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.copy_recently_deleted_content_no_recently_deleted_reminders),
                        color = colors.secondaryContent,
                        fontSize = 16.sp,
                    )
                }
            }
        }
        items(
            count = filteredItems.size,
            key = { "deleted-reminder:" + filteredItems[it].reminder.id },
            contentType = { "deleted-reminder" },
        ) { index ->
            val deleted = filteredItems[index]
            val showSelectionChrome = selection.active || selectionEntry > 0.01f
            val rowId = deleted.reminder.id
            val isSelected = selection.active && rowId in selection.selected
            val prevSelected = selection.active && index > 0 && filteredItems[index - 1].reminder.id in selection.selected
            val nextSelected = selection.active && index < filteredItems.lastIndex && filteredItems[index + 1].reminder.id in selection.selected
            val isDragged = selection.active && draggedId == rowId
            val rowShape = ContinuousRoundedRectangle(
                topStart = if ((isSelected && !prevSelected) || isDragged) 16.dp else 0.dp,
                topEnd = if ((isSelected && !prevSelected) || isDragged) 16.dp else 0.dp,
                bottomStart = if ((isSelected && !nextSelected) || isDragged) 16.dp else 0.dp,
                bottomEnd = if ((isSelected && !nextSelected) || isDragged) 16.dp else 0.dp,
            )
            val rowBg = when {
                isSelected -> cardBg.copy(alpha = selectionEntry)
                isDragged -> (if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)).copy(alpha = selectionEntry)
                else -> Color.Transparent
            }
            val rowContent: @Composable () -> Unit = {
                RecentlyDeletedItemRow(
                    item = deleted,
                    selecting = selection.active,
                    showSelectionChrome = showSelectionChrome,
                    selectionEntry = selectionEntry,
                    selected = isSelected,
                    isHighlighted = !selection.active && pendingRecover?.reminder?.id == rowId,
                    isDragged = isDragged,
                    dragTranslationY = if (isDragged) dragOffsetY else 0f,
                    showTopSeparator = isSelected && prevSelected && !isDragged,
                    rowBackground = rowBg,
                    rowShape = rowShape,
                    onClick = {
                        if (selection.active) {
                            selection.selected = if (rowId in selection.selected) {
                                selection.selected - rowId
                            } else {
                                selection.selected + rowId
                            }
                        } else {
                            pendingRecover = deleted
                        }
                    },
                    dragHandleModifier = if (selection.active) {
                        Modifier.pointerInput(rowId) {
                            detectDragGestures(
                                onDragStart = {
                                    draggedId = rowId
                                    dragOffsetY = 0f
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val visible = listState?.layoutInfo?.visibleItemsInfo ?: return@detectDragGestures
                                    val row = visible.firstOrNull { it.key == "deleted-reminder:$rowId" }
                                        ?: return@detectDragGestures
                                    val direction = if (dragOffsetY < 0f) -1 else 1
                                    val neighbor = visible.firstOrNull { it.index == row.index + direction }
                                        ?: return@detectDragGestures
                                    val center = row.offset + row.size / 2f + dragOffsetY
                                    if (direction * (center - neighbor.offset - neighbor.size / 2f) <= 0f) {
                                        return@detectDragGestures
                                    }
                                    val ids = latestIds
                                    val from = ids.indexOf(rowId)
                                    if (from < 0) return@detectDragGestures
                                    val to = from + direction
                                    val otherId = ids.getOrNull(to) ?: return@detectDragGestures
                                    if (neighbor.key != "deleted-reminder:$otherId") return@detectDragGestures
                                    dragOffsetY -= direction * neighbor.size
                                    latestReorder(ids.toMutableList().apply {
                                        this[from] = otherId
                                        this[to] = rowId
                                    })
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                },
                                onDragEnd = {
                                    draggedId = null
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggedId = null
                                    dragOffsetY = 0f
                                },
                            )
                        }
                    } else Modifier,
                )
            }
            SwipeableReminderRow(
                id = rowId,
                modifier = Modifier.padding(horizontal = 4.dp).zIndex(if (isDragged) 2f else 0f),
                activeId = null,
                enabled = !selection.active,
                swipeEnabled = false,
                flagged = false,
                onActivate = {},
                onDetails = {},
                onToggleFlag = {},
                onDelete = { onPermanentDelete(setOf(rowId)) },
                onBuildMenuData = { bounds, clone ->
                    ReminderMenuData(
                        id = rowId,
                        reminder = deleted.reminder,
                        bounds = bounds,
                        allLists = userLists,
                        onDetails = {},
                        onToggleFlag = {},
                        onDelete = { onPermanentDelete(setOf(rowId)) },
                        onToggleComplete = {},
                        onToggleUrgent = {},
                        onCut = {},
                        customHeaderActions = emptyList(),
                        customMenuItems = listOf(
                            GlasmioCascadingMenuItem(
                                title = moveStr,
                                icon = { MenuListIcon(colors.content) },
                                onClick = { onRequestMove(setOf(rowId)) },
                            ),
                            GlasmioCascadingMenuItem(
                                title = deleteStr,
                                icon = { MenuTrashIcon(colors.destructive) },
                                destructive = true,
                                onClick = { onPermanentDelete(setOf(rowId)) },
                            ),
                        ),
                        cardContent = clone,
                    )
                },
            ) {
                rowContent()
            }
        }
        item(key = "deleted-bottom") {
            Spacer(Modifier.height(if (selection.active) 96.dp else 24.dp))
        }
    }

    // Top-right "..." menu (Image 5)
    if (menuOpen) {
        GlasmioCascadingMenu(
            anchorBounds = menuAnchor.bounds,
            items = listOf(
                GlasmioCascadingMenuItem(
                    title = stringResource(R.string.copy_recently_deleted_content_select_reminders),
                    icon = { MenuCheckCircleIcon(colors.content) },
                    onClick = {
                        selection.selected = emptySet()
                        selection.active = true
                    },
                ),
                GlasmioCascadingMenuItem(
                    title = stringResource(R.string.copy_recently_deleted_content_recover_all),
                    icon = {
                        SfIcon(
                            "arrow.uturn.backward", null,
                            tint = if (items.isNotEmpty()) colors.content else colors.secondaryContent.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = { if (items.isNotEmpty()) onRecoverAll() },
                ),
                GlasmioCascadingMenuItem(
                    title = stringResource(R.string.copy_recently_deleted_content_delete_all),
                    icon = {
                        MenuTrashIcon(
                            tint = if (items.isNotEmpty()) colors.destructive else colors.secondaryContent.copy(alpha = 0.4f),
                        )
                    },
                    destructive = items.isNotEmpty(),
                    onClick = {
                        if (items.isNotEmpty()) {
                            showDeleteAllConfirm = true
                        }
                    },
                ),
            ),
            title = stringResource(R.string.copy_recently_deleted_content_recently_deleted),
            expandedDescription = "",
            collapsedDescription = "",
            onDismiss = onCloseMenu,
            menuAnchorState = menuAnchor,
            useAccentIcons = false,
        )
    }

    // Recover alert when tapping circle or row in normal mode (Image 3)
    GlasmioAlertDialog(
        visible = pendingRecover != null,
        onDismissRequest = { pendingRecover = null },
        title = stringResource(R.string.copy_recently_deleted_content_recently_deleted_reminder),
        message = stringResource(R.string.copy_recently_deleted_content_to_edit_a_recently_deleted_reminder_you_ll_ne),
        messageColor = colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_cancel),
                onClick = { pendingRecover = null },
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.copy_recently_deleted_content_recover),
                onClick = {
                    retainedRecover?.let(onRecoverToDefault)
                    pendingRecover = null
                },
                role = GlasmioAlertButtonRole.Secondary,
            ),
        ),
    )

    // Delete All confirmation alert
    GlasmioAlertDialog(
        visible = showDeleteAllConfirm,
        onDismissRequest = { showDeleteAllConfirm = false },
        title = stringResource(R.string.copy_recently_deleted_content_delete_all_383d1b53b1),
        message = stringResource(R.string.copy_recently_deleted_content_these_items_and_their_time_records_will_be_pe),
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_cancel),
                onClick = { showDeleteAllConfirm = false },
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.copy_recently_deleted_content_delete_all),
                onClick = {
                    onDeleteAll()
                    showDeleteAllConfirm = false
                },
                role = GlasmioAlertButtonRole.Destructive,
            ),
        ),
    )
}

@Composable
internal fun RecentlyDeletedSelectionBar(
    selection: ReminderSelection,
    userLists: List<UserList>,
    moveTargetIds: Set<String>?,
    onMoveTargetIdsChange: (Set<String>?) -> Unit,
    onMoveToTargetList: (Set<String>, String) -> Unit,
    onPermanentDelete: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    var showSelectionDeleteConfirm by remember { mutableStateOf(false) }
    val deleteButtonAnchor = rememberGlasmioMenuAnchorState()

    AnimatedVisibility(
        visible = selection.active,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        val hasSelection = selection.selected.isNotEmpty()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RecentlyDeletedBottomPillButton(
                label = stringResource(R.string.copy_recently_deleted_content_move),
                enabled = hasSelection,
                onClick = { onMoveTargetIdsChange(selection.selected.toSet()) },
            )
            RecentlyDeletedBottomPillButton(
                label = stringResource(R.string.action_delete),
                enabled = hasSelection,
                modifier = Modifier.glasmioMenuAnchor(
                    deleteButtonAnchor,
                    onOpenMenu = { if (hasSelection) showSelectionDeleteConfirm = true },
                ),
                onClick = { showSelectionDeleteConfirm = true },
            )
        }
    }

    // Anchored permanent delete popover above bottom Delete button (Image 1)
    val selectedCount = selection.selected.size
    val deletePrompt = if (selectedCount == 1) {
        stringResource(R.string.copy_recently_deleted_content_this_reminder_will_be_deleted_this_action_can)
    } else {
        androidx.compose.ui.res.stringResource(R.string.copy_recently_deleted_content_these_reminders_will_be_deleted_this_action_c, "${selectedCount}")
    }
    GlasmioMenu(
        expanded = showSelectionDeleteConfirm,
        onExpandedChange = { showSelectionDeleteConfirm = it },
        itemCount = 2,
        menuWidth = 264.dp,
        heightOverride = 120.dp,
        menuAnchorState = deleteButtonAnchor,
        externalAnchorBounds = deleteButtonAnchor.bounds,
        morphFromAnchor = true,
        expandFromAnchor = Alignment.End,
        anchor = {},
    ) { _, close ->
        Text(
            text = deletePrompt,
            color = colors.content,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .height(42.dp)
                .swipeActionSurface(if (colors.isDark) Color(0xFF636366).copy(alpha = 0.65f)
                    else Color(0xFFE5E5EA).copy(alpha = 0.85f), CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    close()
                    onPermanentDelete(selection.selected.toSet())
                    selection.finish()
                }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.action_delete),
                color = Color(0xFFFF3B30),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    // Move to List bottom sheet (Image 2) — shared by selection bar Move & long-press Move.
    val showMoveSheet = moveTargetIds != null && moveTargetIds.isNotEmpty()
    val moveListState = rememberLazyListState()
    val moveSheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val moveSheetTitle = stringResource(R.string.copy_recently_deleted_content_move_to_list)
    val targets = RecentlyDeletedStore.recoveryTargets(userLists, moveTargetIds.orEmpty())
    var targetListId by remember(moveTargetIds, targets.map { it.id }) {
        mutableStateOf(RecentlyDeletedStore.defaultRecoveryListId(targets).orEmpty())
    }
    GlasmioBottomSheet(
        visible = showMoveSheet,
        onDismissRequest = { onMoveTargetIdsChange(null) },
        sheetState = moveSheetState,
        title = moveSheetTitle,
        topBarBlurProgress = io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge(moveListState),
        showGrabber = false,
        topBar = {
            GlasmioSheetTopToolbar(
                title = moveSheetTitle,
                navigation = {
                    GlasmioSheetToolbarButton(onClick = { onMoveTargetIdsChange(null) }) {
                        SfIcon("xmark", stringResource(R.string.action_cancel))
                    }
                },
                actions = {
                    ConfirmationIconButton(
                        onClick = {
                            val ids = moveTargetIds ?: return@ConfirmationIconButton
                            if (targetListId.isNotBlank() && ids.isNotEmpty()) {
                                onMoveToTargetList(ids, targetListId)
                                onMoveTargetIdsChange(null)
                                if (selection.active) selection.finish()
                            }
                        },
                        enabled = targetListId.isNotBlank()) {
                        SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White)
                    }
                },
            )
        },
    ) {
        if (targets.isEmpty()) {
            Text(stringResource(R.string.recovery_no_destination), modifier = Modifier.padding(20.dp))
        } else ListSelectionPage(
            userLists = targets,
            selectedListId = targetListId,
            listState = moveListState,
            onSelectList = { targetListId = it },
            showDestinationBanner = false,
        )
    }
}

@Composable
private fun RecentlyDeletedItemRow(
    item: DeletedReminder,
    selecting: Boolean,
    showSelectionChrome: Boolean,
    selectionEntry: Float,
    selected: Boolean,
    isHighlighted: Boolean,
    isDragged: Boolean,
    dragTranslationY: Float,
    showTopSeparator: Boolean,
    rowBackground: Color,
    rowShape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    dragHandleModifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = dragTranslationY
                val scale = if (isDragged) 1.02f else 1f
                scaleX = scale
                scaleY = scale
                shadowElevation = if (isDragged) 12.dp.toPx() else 0f
            }
            .cardClip(rowShape)
            .background(rowBackground),
    ) {
        if (showTopSeparator) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 36.dp)
                    .height(0.5.dp)
                    .background(colors.separator),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                )
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (reminderPixelOn()) PixelSelectionMark(selecting && selected, Color(0xFF0A84FF), colors.secondaryContent.copy(alpha = 0.55f))
            else Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .then(
                        if (selecting && selected) {
                            Modifier.background(Color(0xFF0A84FF))
                        } else {
                            Modifier.border(
                                width = 1.5.dp,
                                color = colors.secondaryContent.copy(alpha = 0.55f),
                                shape = CircleShape,
                            )
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selecting && selected) {
                    SfIcon(
                        systemName = "checkmark",
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                } else if (isHighlighted) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(colors.secondaryContent.copy(alpha = 0.65f)),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.reminder.title.ifBlank { stringResource(R.string.copy_recently_deleted_content_untitled) },
                    color = colors.content,
                    fontSize = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!selecting && item.reminder.notes.isNotBlank()) {
                    Text(
                        text = item.reminder.notes,
                        color = colors.secondaryContent,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (showSelectionChrome) {
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = dragHandleModifier
                        .graphicsLayer {
                            translationX = (1f - selectionEntry) * 28.dp.toPx()
                            alpha = selectionEntry
                        }
                        .padding(end = 4.dp, start = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ThreeLineHandleIcon(
                        tint = colors.secondaryContent.copy(alpha = 0.65f),
                        modifier = Modifier.size(width = 18.dp, height = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentlyDeletedBottomPillButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    GlasmioButton(
        onClick = onClick,
        modifier = modifier,
        style = GlassSurfaceStyle.Navigation,
        enabled = enabled,
    ) {
        Text(
            text = label,
            color = colors.content,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

@Composable
private fun ThreeLineHandleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = 1.75.dp.toPx()
        val ys = listOf(size.height * 0.2f, size.height * 0.5f, size.height * 0.8f)
        ys.forEach { y ->
            drawLine(
                color = tint,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}
