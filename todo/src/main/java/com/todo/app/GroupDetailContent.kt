package com.todo.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioMenu

internal val LocalStickyBlurExtraHeight = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.MutableState<Dp>?> { null }

/**
 * Group detail view that renders all child lists belonging to [group] in order,
 * with sticky colored list headers and [UserListContent] reused for each child list.
 */
@Composable
internal fun GroupDetailContent(
    group: UserList,
    childLists: List<UserList>,
    allLists: List<UserList>,
    onChange: (UserList) -> Unit,
    onMoveFromList: (sourceListId: String, ids: Set<String>, targetListId: String) -> Unit,
    menuOpen: Boolean,
    menuAnchor: GlasmioMenuAnchorState,
    onCloseMenu: () -> Unit,
    onInfo: () -> Unit = {},
    onDelete: () -> Unit = {},
    selection: ReminderSelection,
    onRequestReminderEditor: (listId: String, reminder: ListReminder?, sectionId: String?, startDetails: Boolean) -> Unit,
    inlineDoneRequest: Int,
    onInlineEditingChange: (Boolean) -> Unit,
    onMoveToRecentlyDeleted: (List<Pair<String?, ListReminder>>) -> Unit,
    onStickyHeaderHeightChange: (Dp) -> Unit = {},
    renderLazyColumn: DetailLazyListRenderer,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    val listState = LocalDetailLazyListState.current
    var editingChildIds by remember(group.id) { mutableStateOf<Set<String>>(emptySet()) }

    SideEffect {
        selection.allIds = childLists.flatMap { it.reminders }
            .filter { group.showCompleted || !it.completed }
            .map { it.id }.toSet()
    }
    BackHandler(selection.active) {
        selection.finish()
    }

    val menuItems = listOf(
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_group_detail_content_show_group_info),
            icon = { MenuInfoIcon(colors.content) },
            onClick = onInfo,
        ),
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_group_detail_content_select_reminders),
            icon = { MenuCheckCircleIcon(colors.content) },
            separatorBefore = true,
            onClick = { selection.active = true },
        ),
        GlasmioCascadingMenuItem(
            title = androidx.compose.ui.res.stringResource(if (group.showCompleted) R.string.copy_group_detail_content_hide_completed else R.string.copy_group_detail_content_show_completed),
            icon = { MenuEyeIcon(colors.content) },
            onClick = { onChange(group.copy(showCompleted = !group.showCompleted)) },
        ),
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_group_detail_content_print),
            icon = { MenuPrintIcon(colors.content) },
            onClick = { onCloseMenu(); printUserLists(context, group.name, childLists, group.showCompleted) },
        ),
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_group_detail_content_delete_group),
            icon = { MenuTrashIcon(colors.destructive) },
            destructive = true,
            separatorBefore = true,
            onClick = onDelete,
        ),
    )

    if (menuOpen) {
        GlasmioCascadingMenu(
            anchorBounds = menuAnchor.bounds,
            items = menuItems,
            title = stringResource(R.string.copy_group_detail_content_group_options),
            expandedDescription = "",
            collapsedDescription = "",
            onDismiss = onCloseMenu,
            menuAnchorState = menuAnchor,
            useAccentIcons = false,
        )
    }

    val itemListIndexMap = remember(childLists) {
        buildMap<Any, Int> {
            childLists.forEachIndexed { index, childList ->
                put("group-list-header:${childList.id}", index)
                put("group-list-content:${childList.id}", index)
            }
        }
    }
    var pinnedHeaderHeightPx by remember(group.id) { mutableIntStateOf(0) }
    val pinnedState by remember(listState, childLists, itemListIndexMap) {
        derivedStateOf {
            val visible = listState?.layoutInfo?.visibleItemsInfo ?: return@derivedStateOf (-1 to 0f)
            val topItem = visible.firstOrNull { it.offset + it.size > 0 } ?: return@derivedStateOf (-1 to 0f)
            if (topItem.offset > 0) return@derivedStateOf (-1 to 0f)
            val idx = itemListIndexMap[topItem.key] ?: return@derivedStateOf (-1 to 0f)
            val nextChild = childLists.getOrNull(idx + 1)
            val nextHeader = nextChild?.let { nc ->
                visible.firstOrNull { it.key == "group-list-header:${nc.id}" }
            }
            val pushUp = if (nextHeader != null && pinnedHeaderHeightPx > 0 && nextHeader.offset in 0 until pinnedHeaderHeightPx) {
                (nextHeader.offset - pinnedHeaderHeightPx).toFloat()
            } else {
                0f
            }
            idx to pushUp
        }
    }

    val stickyBlurExtraHeightState = LocalStickyBlurExtraHeight.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { stickyBlurExtraHeightState?.value = 0.dp }
    }
    val reminderDrag = LocalReminderListDrag.current
    val latestChildLists by rememberUpdatedState(childLists)
    val latestOnChange by rememberUpdatedState(onChange)

    val othersTitle = stringResource(R.string.copy_group_detail_content_others)
    SideEffect {
        if (reminderDrag != null) {
            if (!selection.active && editingChildIds.isEmpty()) {
                val built = buildList {
                    childLists.forEach { childList ->
                        add(
                            ReminderDragEntry.SectionHeader(
                                dragId = "group-list:${childList.id}",
                                sectionId = "list:${childList.id}",
                                title = childList.name,
                                draggable = false,
                            )
                        )
                        (childList.sections + listOf<ListSection?>(null)).forEach { sec ->
                            val secKey = if (sec != null) "list:${childList.id}:${sec.id}" else "list:${childList.id}"
                            val secCollapsed = sec?.collapsed ?: childList.othersCollapsed
                            if (childList.sections.isNotEmpty()) {
                                if (sec != null) {
                                    add(
                                        ReminderDragEntry.SectionHeader(
                                            dragId = "section:${sec.id}",
                                            sectionId = secKey,
                                            title = sec.title,
                                            draggable = true,
                                            collapsed = secCollapsed,
                                        )
                                    )
                                } else {
                                    add(
                                        ReminderDragEntry.SectionHeader(
                                            dragId = "section:__others__:${childList.id}",
                                            sectionId = secKey,
                                            title = othersTitle,
                                            draggable = false,
                                            collapsed = secCollapsed,
                                        )
                                    )
                                }
                            }
                            if (!secCollapsed) {
                                childList.reminders
                                    .filter { it.sectionId == sec?.id && (group.showCompleted || !it.completed) }
                                    .forEach { rem ->
                                        add(
                                            ReminderDragEntry.MainTask(
                                                dragId = rem.id,
                                                reminder = rem,
                                                sectionId = secKey,
                                                sourceListId = childList.id,
                                            )
                                        )
                                        rem.subtasks.forEach { sub ->
                                            add(
                                                ReminderDragEntry.SubTask(
                                                    dragId = "${rem.id}:${sub.id}",
                                                    subtask = sub,
                                                    parentId = rem.id,
                                                    sectionId = secKey,
                                                    sourceListId = childList.id,
                                                )
                                            )
                                        }
                                    }
                            }
                        }
                    }
                }
                reminderDrag.list = null
                reminderDrag.aggregateId = "group:${group.id}"
                reminderDrag.sourceOnlyMode = false
                reminderDrag.canNestInCurrentView = true
                reminderDrag.entries = built
                reminderDrag.onCommitAggregateMove = { drop ->
                    commitGroupAggregateDrop(
                        drop = drop,
                        childLists = latestChildLists,
                        onChange = latestOnChange,
                        onRemoveFromExternalSource = { srcId, moving ->
                            reminderDrag.onRemoveFromSource(srcId, moving)
                        },
                    )
                }
            } else {
                reminderDrag.entries = emptyList()
                reminderDrag.sourceOnlyMode = false
            }
        }
    }

    renderLazyColumn.Render(
        overlay = { contentPadding, _, _ ->
            val (pinnedIdx, pushUpY) = pinnedState
            val pinnedChild = childLists.getOrNull(pinnedIdx)
            val separatorAlpha by animateFloatAsState(
                targetValue = if (pinnedChild != null) 1f else 0f,
                animationSpec = tween(durationMillis = 160),
                label = "groupStickySeparatorAlpha",
            )
            androidx.compose.runtime.LaunchedEffect(pinnedChild != null, pinnedHeaderHeightPx) {
                val nextHeight = if (pinnedChild != null && pinnedHeaderHeightPx > 0) {
                    with(density) { pinnedHeaderHeightPx.toDp() } + 24.dp
                } else 0.dp
                stickyBlurExtraHeightState?.value = nextHeight
                onStickyHeaderHeightChange(nextHeight)
            }
            if (pinnedChild != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = contentPadding.calculateTopPadding())
                        .graphicsLayer { translationY = pushUpY }
                        .onSizeChanged { pinnedHeaderHeightPx = it.height },
                ) {
                    GroupChildListHeader(
                        list = pinnedChild,
                        topPadding = 4.dp,
                        horizontalPadding = contentPadding.calculateStartPadding(layoutDirection),
                        separatorAlpha = separatorAlpha,
                        separatorColor = colors.separator,
                    )
                }
            }
        },
    ) {
        item(key = "group-completed-bar:${group.id}") {
            GroupCompletedBar(
                group = group,
                childLists = childLists,
                selecting = selection.active,
                onToggleShowCompleted = { onChange(group.copy(showCompleted = !group.showCompleted)) },
                onClearAllCompleted = {
                    val removed = childLists.flatMap { list ->
                        list.reminders.filter { it.completed }.map { list.id to it }
                    }
                    if (removed.isNotEmpty()) {
                        onMoveToRecentlyDeleted(removed)
                    }
                    childLists.forEach { list ->
                        if (list.reminders.any { it.completed }) {
                            val remaining = list.reminders.filterNot { it.completed }
                            onChange(list.copy(reminders = remaining, count = remaining.count { !it.completed }))
                        }
                    }
                },
            )
        }
        if (childLists.isEmpty()) {
            item(key = "group-empty-${group.id}") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.copy_group_detail_content_no_reminders),
                        color = colors.secondaryContent,
                        fontSize = 17.sp,
                    )
                }
            }
        } else {
            childLists.forEachIndexed { index, childList ->
                item(key = "group-list-header:${childList.id}") {
                    val isPinned = pinnedState.first == index
                    GroupChildListHeader(
                        list = childList,
                        topPadding = if (index == 0) 8.dp else 20.dp,
                        alpha = if (isPinned) 0f else 1f,
                        dragId = "group-list:${childList.id}",
                    )
                }
                item(key = "group-list-content:${childList.id}") {
                    UserListContent(
                        list = childList,
                            allLists = allLists,
                            onChange = onChange,
                            onMove = { ids, targetId -> onMoveFromList(childList.id, ids, targetId) },
                            onInfo = {},
                            onDelete = {},
                            menuOpen = false,
                            menuAnchor = menuAnchor,
                            onCloseMenu = {},
                            addRequest = 0,
                            searchRequest = 0,
                            onTemplate = {},
                            selection = selection,
                            onRequestReminderEditor = { reminder, sectionId, startDetails ->
                                onRequestReminderEditor(childList.id, reminder, sectionId, startDetails)
                            },
                            inlineDoneRequest = inlineDoneRequest,
                            onInlineEditingChange = { editing ->
                                val next = if (editing) editingChildIds + childList.id else editingChildIds - childList.id
                                editingChildIds = next
                                onInlineEditingChange(next.isNotEmpty())
                            },
                            onMoveToRecentlyDeleted = onMoveToRecentlyDeleted,
                            groupMode = true,
                            groupShowCompleted = group.showCompleted,
                            showEmptyState = false,
                            showBottomSpacer = false,
                        )
                }
            }
        }
    }
}

@Composable
private fun GroupCompletedBar(
    group: UserList,
    childLists: List<UserList>,
    selecting: Boolean,
    onToggleShowCompleted: () -> Unit,
    onClearAllCompleted: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val totalCompleted = remember(childLists) {
        childLists.sumOf { list -> list.reminders.count { it.completed } }
    }
    var clearStep by remember(group.id) { mutableIntStateOf(0) }
    val clearAnchor = rememberGlasmioMenuAnchorState()

    AnimatedVisibility(
        visible = group.showCompleted,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = reminderRowInset).animateContentSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = androidx.compose.ui.res.stringResource(
                            if (totalCompleted > 0) R.string.copy_completed_count_summary_with_separator else R.string.copy_completed_count_summary,
                            totalCompleted,
                        ),
                        color = colors.secondaryContent,
                        fontSize = 15.sp,
                    )
                    if (totalCompleted > 0) Box {
                        Text(
                            text = stringResource(R.string.action_clear),
                            color = if (selecting) colors.secondaryContent.copy(alpha = .5f) else Color(0xFF0A84FF),
                            fontSize = 15.sp,
                            modifier = Modifier
                                .glasmioMenuAnchor(clearAnchor, onOpenMenu = { if (!selecting) clearStep = 1 })
                                .clickable(enabled = !selecting, interactionSource = null, indication = null) { clearStep = 1 }
                                .padding(vertical = 2.dp),
                        )
                        GlasmioMenu(
                            expanded = clearStep > 0,
                            onExpandedChange = { if (!it) clearStep = 0 },
                            itemCount = 2,
                            menuWidth = 240.dp,
                            heightOverride = if (clearStep == 1) 114.dp else 140.dp,
                            menuAnchorState = clearAnchor,
                            externalAnchorBounds = clearAnchor.bounds,
                            morphFromAnchor = true,
                            expandFromAnchor = Alignment.End,
                            anchor = {},
                        ) { _, close ->
                            Text(
                                if (clearStep == 1) stringResource(R.string.copy_group_detail_content_clear_completed_reminders)
                                else if (totalCompleted == 1) stringResource(R.string.copy_group_detail_content_one_completed_reminder_will_be_deleted_from_t)
                                else androidx.compose.ui.res.stringResource(R.string.copy_group_detail_content_completed_reminders_will_be_deleted_from_this, "${totalCompleted}"),
                                color = colors.content,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                    .height(42.dp)
                                    .swipeActionSurface(colors.secondaryContent.copy(alpha = .2f), CircleShape)
                                    .clickable(interactionSource = null, indication = null) {
                                        if (clearStep == 1) clearStep = 2 else {
                                            onClearAllCompleted()
                                            close()
                                            clearStep = 0
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (clearStep == 1) stringResource(R.string.copy_group_detail_content_all_completed) else stringResource(R.string.copy_group_detail_content_delete_reminder),
                                    color = if (clearStep == 1) colors.content else colors.destructive,
                                )
                            }
                        }
                    }
                }
                Text(
                    text = androidx.compose.ui.res.stringResource(if (group.showCompleted) R.string.copy_group_detail_content_hide else R.string.copy_group_detail_content_show),
                    color = Color(0xFF0A84FF),
                    fontSize = 15.sp,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleShowCompleted,
                    ),
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.separator))
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun GroupChildListHeader(
    list: UserList,
    topPadding: Dp,
    horizontalPadding: Dp = reminderRowInset,
    alpha: Float = 1f,
    separatorAlpha: Float = 0f,
    separatorColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Transparent,
    dragId: String? = null,
) {
    val rowBounds = LocalReminderRowBounds.current
    val reminderDrag = LocalReminderListDrag.current
    val shiftTarget = if (dragId != null) (reminderDrag?.shiftFor(dragId) ?: 0f) else 0f
    val shift = androidx.compose.runtime.key(reminderDrag?.id != null, reminderDrag?.entries?.map { it.dragId }) {
        val value by animateFloatAsState(
            targetValue = shiftTarget,
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "groupHeaderDragGap",
        )
        value
    }
    if (dragId != null && rowBounds != null) {
        DisposableEffect(dragId) {
            onDispose { rowBounds.remove(dragId) }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (dragId != null && rowBounds != null) {
                    Modifier.onGloballyPositioned { coords ->
                        if (reminderDrag?.id == null) {
                            rowBounds[dragId] = coords.boundsInRoot()
                        }
                    }
                } else Modifier
            )
            .graphicsLayer {
                this.alpha = alpha
                translationY = shift
            },
    ) {
        ReminderHeaderText(
            text = list.name,
            color = list.color,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = horizontalPadding, end = horizontalPadding, top = topPadding, bottom = 6.dp),
        )
        if (separatorAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .graphicsLayer { this.alpha = separatorAlpha }
                    .background(separatorColor),
            )
        }
    }
}

private fun commitGroupAggregateDrop(
    drop: AggregateDragDrop,
    childLists: List<UserList>,
    onChange: (UserList) -> Unit,
    onRemoveFromExternalSource: (String, ReminderDragEntry) -> Unit,
) {
    val parsedTarget = drop.targetSectionId?.removePrefix("list:")?.split(":", limit = 2)
    val targetListId = parsedTarget?.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: childLists.firstOrNull()?.id ?: return
    val targetSecId = parsedTarget?.getOrNull(1)?.takeIf { it.isNotEmpty() }
    val targetList = childLists.firstOrNull { it.id == targetListId } ?: return

    val movingReminder: ListReminder
    val movingAsSubtask: ReminderSubtask?
    when (val m = drop.moving) {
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
                subtasks = emptyList(),
            )
            movingAsSubtask = m.subtask
        }
        is ReminderDragEntry.SectionHeader -> {
            val parsedSrc = m.sectionId?.removePrefix("list:")?.split(":", limit = 2)
            val srcListId = parsedSrc?.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: return
            val srcSecId = parsedSrc.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: return
            val srcList = childLists.firstOrNull { it.id == srcListId } ?: return
            val movingSection = srcList.sections.firstOrNull { it.id == srcSecId } ?: return
            if (srcList.id == targetList.id) {
                val sections = targetList.sections.toMutableList()
                sections.removeAll { it.id == srcSecId }
                val targetEntry = drop.rest.getOrNull(drop.targetIndexInRest)
                val targetSecInList = targetEntry?.sectionId?.removePrefix("list:${targetList.id}")?.removePrefix(":")?.takeIf { it.isNotEmpty() }
                val targetIdx = if (targetSecInList == null) {
                    sections.size
                } else {
                    sections.indexOfFirst { it.id == targetSecInList }.let { if (it < 0) sections.size else it }
                }
                sections.add(targetIdx.coerceIn(0, sections.size), movingSection)
                onChange(targetList.copy(sections = sections))
            } else {
                val movedReminders = srcList.reminders.filter { it.sectionId == srcSecId }
                val remainingSrc = srcList.reminders.filterNot { it.sectionId == srcSecId }
                onChange(
                    srcList.copy(
                        sections = srcList.sections.filterNot { it.id == srcSecId },
                        reminders = remainingSrc,
                        count = remainingSrc.count { !it.completed },
                    )
                )
                val targetSections = targetList.sections.toMutableList()
                if (targetSections.none { it.id == movingSection.id }) {
                    val targetIdx = if (targetSecId == null) {
                        targetSections.size
                    } else {
                        targetSections.indexOfFirst { it.id == targetSecId }.let { if (it < 0) targetSections.size else it }
                    }
                    targetSections.add(targetIdx.coerceIn(0, targetSections.size), movingSection)
                }
                val updatedTargetReminders = targetList.reminders + movedReminders
                onChange(
                    targetList.copy(
                        sections = targetSections,
                        reminders = updatedTargetReminders,
                        count = updatedTargetReminders.count { !it.completed },
                    )
                )
            }
            return
        }
    }

    val srcId = drop.sourceListId
    if (srcId != null && srcId != targetList.id) {
        val srcInGroup = childLists.firstOrNull { it.id == srcId }
        if (srcInGroup != null) {
            val updatedSrcReminders = srcInGroup.reminders.mapNotNull { rem ->
                when (val m = drop.moving) {
                    is ReminderDragEntry.MainTask -> if (rem.id == m.reminder.id) null else rem
                    is ReminderDragEntry.SubTask -> if (rem.id == m.parentId) {
                        rem.copy(subtasks = rem.subtasks.filterNot { it.id == m.subtask.id })
                    } else rem
                    else -> rem
                }
            }
            onChange(srcInGroup.copy(reminders = updatedSrcReminders, count = updatedSrcReminders.count { !it.completed }))
        } else {
            onRemoveFromExternalSource(srcId, drop.moving)
        }
    }

    val cleanedTargetReminders = if (srcId != targetList.id) {
        targetList.reminders
    } else targetList.reminders.mapNotNull { rem ->
        when (val m = drop.moving) {
            is ReminderDragEntry.MainTask -> if (rem.id == m.reminder.id) null else rem
            is ReminderDragEntry.SubTask -> if (rem.id == m.parentId) {
                rem.copy(subtasks = rem.subtasks.filterNot { it.id == m.subtask.id })
            } else rem
            else -> rem
        }
    }

    val targetParentId = drop.targetParentId
    if (targetParentId != null && movingAsSubtask != null) {
        val parentEntryIdx = drop.rest.indexOfFirst { it is ReminderDragEntry.MainTask && it.reminder.id == targetParentId }
        val subOffset = if (parentEntryIdx >= 0) (drop.targetIndexInRest - parentEntryIdx - 1).coerceAtLeast(0) else 0
        val updated = cleanedTargetReminders.map { rem ->
            if (rem.id != targetParentId) rem
            else {
                val subs = rem.subtasks.toMutableList()
                subs.add(subOffset.coerceIn(0, subs.size), movingAsSubtask)
                rem.copy(subtasks = subs)
            }
        }
        onChange(targetList.copy(reminders = updated, count = updated.count { !it.completed }, sort = "manual"))
        return
    }

    val insertedReminder = movingReminder.copy(sectionId = targetSecId)
    val anchorEntry = drop.rest.drop(drop.targetIndexInRest).firstOrNull {
        (it is ReminderDragEntry.MainTask && it.sourceListId == targetList.id) ||
            (it is ReminderDragEntry.SectionHeader && it.sectionId?.startsWith("list:${targetList.id}") == true)
    }
    val result = cleanedTargetReminders.toMutableList()
    val insertPos = when (anchorEntry) {
        is ReminderDragEntry.MainTask -> result.indexOfFirst { it.id == anchorEntry.reminder.id }.let { if (it < 0) result.size else it }
        else -> result.size
    }
    result.add(insertPos.coerceIn(0, result.size), insertedReminder)
    onChange(targetList.copy(reminders = result, count = result.count { !it.completed }, sort = "manual"))
}
