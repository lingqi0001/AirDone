package com.todo.app

import androidx.compose.foundation.relocation.bringIntoViewRequester

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.rotate
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InlineSubtaskRows(
    parent: ListReminder,
    list: UserList,
    allLists: List<UserList>,
    expanded: Boolean,
    startIndent: androidx.compose.ui.unit.Dp = 0.dp,
    availableTags: List<String>? = null,
    selecting: Boolean = false,
    selectedSubtaskIds: Set<String> = emptySet(),
    onToggleSubtaskSelect: ((String) -> Unit)? = null,
    onOutdent: ((ReminderSubtask) -> Unit)? = null,
    onMoveToRecentlyDeleted: (List<Pair<String?, ListReminder>>) -> Unit = {},
    onUpdate: (List<ReminderSubtask>) -> Unit,
) {
    val resolvedTags = availableTags ?: remember(allLists) {
        allLists.filterNot { it.isGroup }.flatMap { it.reminders }.flatMap { it.tags }.distinct()
    }
    val colors = LocalGlassColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // Use the new children in the same composition as their parent. Deferring
    // this update to an effect briefly renders both the old and the new row
    // when a reminder moves between levels.
    var currentSubtasks by remember(parent.id, parent.subtasks) { mutableStateOf(parent.subtasks) }
    fun saveSubtasks(next: List<ReminderSubtask>) {
        val previous = currentSubtasks.associateBy { it.id }
        val nextIds = next.map { it.id }.toSet()
        currentSubtasks.filter { it.id !in nextIds }.forEach { ReminderAlarmScheduler.cancelReminder(context, it.id) }
        currentSubtasks = next
        onUpdate(next)
        next.forEach { child ->
            if (previous[child.id] != child) {
                val detail = child.details
                if (detail != null && !child.completed) ReminderAlarmScheduler.scheduleReminder(context, detail.copy(id = child.id, title = child.title, completed = false), list.id)
                else ReminderAlarmScheduler.cancelReminder(context, child.id)
            }
        }
    }
    var editingId by remember(parent.id) { mutableStateOf<String?>(null) }
    var editingExiting by remember(parent.id) { mutableStateOf(false) }
    var draft by remember(parent.id) { mutableStateOf("") }
    val draftDetailsState = remember(parent.id) { mutableStateOf<ListReminder?>(null) }
    var draftDetails by draftDetailsState
    val menuState = remember(parent.id) { mutableStateOf<InlineQuickMenuType?>(null) }
    var activeMenu by menuState
    val menuAnchors = remember(parent.id) { InlineQuickMenuType.entries.associateWith { io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState() } }
    var newAfter by remember(parent.id) { mutableStateOf<String?>(null) }
    var editingDetails by remember(parent.id) { mutableStateOf<ReminderSubtask?>(null) }
    var pendingDeleteSubtask by remember(parent.id) { mutableStateOf<ReminderSubtask?>(null) }
    var imageTargetId by remember(parent.id) { mutableStateOf<String?>(null) }
    fun attachImage(path: String) {
        val targetId = imageTargetId ?: return
        saveSubtasks(currentSubtasks.map { child ->
            if (child.id != targetId) child else {
                val detail = child.details ?: ListReminder(id = child.id, title = child.title, completed = child.completed)
                child.copy(details = detail.copy(imageUris = (detail.imageUris + path).distinct()))
            }
        })
        imageTargetId = null
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) copyImageToAppStorage(context, uri)?.let { attachImage(it) }
        else imageTargetId = null
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) saveCapturedBitmapToAppStorage(context, bitmap)?.let { attachImage(it) }
        else imageTargetId = null
    }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val imeTargetInsets = WindowInsets.imeAnimationTarget
    val imeVisible by remember(imeInsets, imeTargetInsets, density) {
        derivedStateOf {
            imeInsets.getBottom(density) > 0 && imeTargetInsets.getBottom(density) > 0
        }
    }
    var wasImeVisible by remember(parent.id) { mutableStateOf(false) }
    val editCoordinator = LocalInlineEditCoordinator.current
    fun commit(): ReminderSubtask? {
        val title = draft.trim()
        val currentId = editingId ?: return null
        if (title.isEmpty()) { editingId = null; newAfter = null; return null }
        val existing = currentSubtasks.firstOrNull { it.id == currentId }
        val previous = existing ?: ReminderSubtask(id = currentId, title = title)
        val details = (draftDetails ?: previous.details ?: ListReminder(id = currentId, title = title)).copy(id = currentId, title = title, completed = previous.completed, subtasks = emptyList())
        val saved = previous.copy(title = title, details = details)
        val next = currentSubtasks.toMutableList()
        val index = next.indexOfFirst { it.id == currentId }
        if (index >= 0) next[index] = saved else {
            val insertion = next.indexOfFirst { it.id == newAfter }.let { if (it < 0) next.size else it + 1 }
            next.add(insertion, saved)
        }
        saveSubtasks(next)
        return saved
    }
    fun beginNext() {
        val saved = commit() ?: return
        newAfter = saved.id
        editingId = newContentId()
        draft = ""
        draftDetails = null
    }
    LaunchedEffect(editingId) {
        val id = editingId
        if (id != null) {
            editCoordinator?.requestOpen("sub:${parent.id}:$id")
        }
    }
    LaunchedEffect(editCoordinator?.activeCardKey) {
        val currentId = editingId ?: return@LaunchedEffect
        val myKey = "sub:${parent.id}:$currentId"
        if (editCoordinator?.activeCardKey != null && editCoordinator.activeCardKey != myKey && !editingExiting) {
            editingExiting = true
            kotlinx.coroutines.delay(200)
            if (editingId == currentId) {
                commit()
                editingId = null
                newAfter = null
            }
            editingExiting = false
        }
    }
    LaunchedEffect(imeVisible) {
        if (wasImeVisible && !imeVisible && editingId != null && editingDetails == null && activeMenu == null) {
            val closingId = editingId
            editingExiting = true
            kotlinx.coroutines.delay(200)
            if (editingId == closingId) {
                commit()
                editingId = null
                newAfter = null
                if (closingId != null) editCoordinator?.clearIfActive("sub:${parent.id}:$closingId")
            }
            editingExiting = false
        }
        wasImeVisible = imeVisible
    }
    if (currentSubtasks.isNotEmpty() || editingId != null) {
        Column(Modifier.fillMaxWidth()) {
            AnimatedVisibility(visible = expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    val rows = if (editingId != null && currentSubtasks.none { it.id == editingId }) {
                        val next = currentSubtasks.toMutableList()
                        val index = next.indexOfFirst { it.id == newAfter }.let { if (it < 0) next.size else it + 1 }
                        next.add(index, ReminderSubtask(id = editingId!!, title = ""))
                        next
                    } else currentSubtasks
                    rows.forEach { sub -> key(sub.id) {
                        if (editingId == sub.id) {
                            LaunchedEffect(sub.id) { focus.requestFocus() }
                            AnimatedInlineExpandCard(animKey = sub.id, exiting = editingExiting) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    ReminderCircle(sub.completed, list.color, colors.secondaryContent,
                                        Modifier.clickable(interactionSource = null, indication = null) {
                                            saveSubtasks(currentSubtasks.map { if (it.id == sub.id) it.copy(completed = !it.completed) else it })
                                        })
                                    BasicTextField(value = draft, onValueChange = { draft = it }, singleLine = true,
                                        modifier = Modifier.weight(1f).focusRequester(focus), textStyle = TextStyle(color = colors.content, fontSize = 17.sp),
                                        cursorBrush = SolidColor(list.color), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(onNext = { beginNext() }))
                                    Box(Modifier.size(36.dp).clickable(interactionSource = null, indication = null) {
                                        val saved = commit()
                                        if (saved != null) { editingDetails = saved; editingId = null; focusManager.clearFocus() }
                                    }, contentAlignment = Alignment.Center) { ReminderInfoCircleIcon(tint = colors.content, size = 20.dp) }
                                }
                                SubtaskInlineOptions(
                                    detail = draftDetails ?: ListReminder(id = sub.id, title = draft),
                                    list = list, allLists = allLists,
                                    draftDetailsState = draftDetailsState, menuState = menuState,
                                    menuAnchors = menuAnchors,
                                    onOpenDetails = {
                                        val saved = commit()
                                        if (saved != null) { editingDetails = saved; editingId = null; focusManager.clearFocus() }
                                    },
                                    onChoosePhoto = {
                                        val saved = commit()
                                        if (saved != null) {
                                            imageTargetId = saved.id; editingId = null; focusManager.clearFocus()
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    },
                                    onTakePhoto = {
                                        val saved = commit()
                                        if (saved != null) {
                                            imageTargetId = saved.id; editingId = null; focusManager.clearFocus()
                                            camera.launch(null)
                                        }
                                    },
                                )
                            }
                        } else {
                            ReminderRowInteractions(
                                id = parent.id + ":" + sub.id, enabled = editingId == null,
                                modifier = Modifier.padding(horizontal = if (selecting) 0.dp else reminderRowInset),
                                flagged = sub.details?.flagged == true, completed = sub.completed,
                                reminder = sub.details ?: ListReminder(id = sub.id, title = sub.title, completed = sub.completed),
                                availableTags = resolvedTags, sections = emptyList(),
                                onUpdate = { changed -> saveSubtasks(currentSubtasks.map { if (it.id == sub.id) it.copy(title = changed.title, details = changed.copy(subtasks = emptyList())) else it }) },
                                onDetails = { editingDetails = sub },
                                onFlag = { saveSubtasks(currentSubtasks.map { child -> if (child.id != sub.id) child else { val detail = child.details ?: ListReminder(id = child.id, title = child.title, completed = child.completed); child.copy(details = detail.copy(flagged = !detail.flagged)) } }) },
                                onDelete = { pendingDeleteSubtask = sub },
                                onComplete = { saveSubtasks(currentSubtasks.map { if (it.id == sub.id) it.copy(completed = !it.completed) else it }) },
                                onOutdent = onOutdent?.let { fn ->
                                    {
                                        // Lets the restored row fade in a chevron if it takes the subtasks below.
                                        ReminderIndentTransitions.markLevelChanged(sub.id)
                                        fn(sub)
                                    }
                                },
                                onMoveUp = {
                                    val idx = currentSubtasks.indexOfFirst { it.id == sub.id }
                                    if (idx > 0) {
                                        val next = currentSubtasks.toMutableList()
                                        next.add(idx - 1, next.removeAt(idx))
                                        saveSubtasks(next)
                                        true
                                    } else false
                                },
                                onMoveDown = {
                                    val idx = currentSubtasks.indexOfFirst { it.id == sub.id }
                                    if (idx >= 0 && idx < currentSubtasks.lastIndex) {
                                        val next = currentSubtasks.toMutableList()
                                        next.add(idx + 1, next.removeAt(idx))
                                        saveSubtasks(next)
                                        true
                                    } else false
                                },
                            ) {
                            val dragIndent = LocalReminderDragIndent.current
                            val reminderDrag = LocalReminderListDrag.current
                            val subDragId = parent.id + ":" + sub.id
                            val initialIndent = remember(sub.id) {
                                val overlay = reminderDrag?.lastOverlayIndent
                                ReminderIndentTransitions.take(sub.id)?.dp
                                    ?: if (overlay != null && overlay.first == sub.id) overlay.second.dp else startIndent
                            }
                            val animIndent = remember(sub.id) { androidx.compose.animation.core.Animatable(initialIndent.value) }
                            LaunchedEffect(startIndent) {
                                animIndent.animateTo(startIndent.value, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 380f))
                            }
                            Row(Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null) {
                                if (selecting) {
                                    onToggleSubtaskSelect?.invoke(sub.id)
                                } else {
                                    if (editingId != null && editingId != sub.id) commit()
                                    editingId = sub.id; draft = sub.title; newAfter = null
                                    draftDetails = (sub.details ?: ListReminder(id = sub.id, title = sub.title, completed = sub.completed)).copy(subtasks = emptyList())
                                }
                            }
                                // Read during layout: the spring only re-lays out this row, it does not recompose it.
                                .animatedStartIndent { dragIndent?.value ?: animIndent.value }
                                .padding(top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                SelectableReminderCircle(
                                    selecting = selecting,
                                    selected = sub.id in selectedSubtaskIds,
                                    checked = sub.completed,
                                    accent = list.color,
                                    secondary = colors.secondaryContent,
                                    modifier = Modifier.clickable(interactionSource = null, indication = null) {
                                        if (selecting) {
                                            onToggleSubtaskSelect?.invoke(sub.id)
                                        } else {
                                            saveSubtasks(currentSubtasks.map { if (it.id == sub.id) it.copy(completed = !it.completed) else it })
                                        }
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                // Same text block as a top-level reminder row (padding, priority, flag), so a
                                // row keeps its height and markers when it is indented or outdented.
                                Column(Modifier.weight(1f).padding(top = 4.dp, end = 10.dp)) {
                                    val detail = sub.details
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                            val priority = detail?.priority ?: 0
                                            if (priority > 0) {
                                                Text(
                                                    text = "!".repeat(priority) + " ",
                                                    fontSize = 17.sp,
                                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                                    color = if (sub.completed) colors.secondaryContent else list.color,
                                                )
                                            }
                                            Text(sub.title, fontSize = 17.sp, color = if (sub.completed) colors.secondaryContent else colors.content)
                                        }
                                        if (detail?.flagged == true) {
                                            Spacer(Modifier.width(8.dp))
                                            ReminderFlagFillIcon(
                                                tint = if (sub.completed) colors.secondaryContent else androidx.compose.ui.graphics.Color(0xFFFF9500),
                                                size = 18.dp,
                                            )
                                        }
                                    }
                                    if (detail != null) {
                                        if (detail.notes.isNotBlank()) {
                                            Text(detail.notes, fontSize = 14.sp, color = colors.secondaryContent, modifier = Modifier.padding(top = 3.dp))
                                        }
                                        ReminderMetadataDisplay(reminder = detail.copy(completed = sub.completed, subtasks = emptyList()))
                                    }
                                }
                            }
                            }
                        }
                    } }
                }
            }
        }
    }
    editingDetails?.let { sub ->
        val child = (sub.details ?: ListReminder(id = sub.id, title = sub.title, completed = sub.completed)).copy(
            id = sub.id, title = sub.title, completed = sub.completed, subtasks = emptyList(), sectionId = null)
        CompositionLocalProvider(LocalSubtaskDetails provides true) {
            NewReminderSheet(visible = true, userLists = allLists, initialTargetListId = list.id,
                editingReminder = child, editingListId = list.id, startOnDetails = true,
                onDismissRequest = { editingDetails = null },
                onSaveReminder = { _, result ->
                    saveSubtasks(currentSubtasks.map { if (it.id == sub.id) it.copy(title = result.title, completed = result.completed, details = result.copy(subtasks = emptyList())) else it })
                    editingDetails = null
                })
        }
    }
    var retainedDeleteSubtask by remember(parent.id) { mutableStateOf<ReminderSubtask?>(null) }
    pendingDeleteSubtask?.let { retainedDeleteSubtask = it }
    GlasmioAlertDialog(
        visible = pendingDeleteSubtask != null,
        onDismissRequest = { pendingDeleteSubtask = null },
        title = stringResource(R.string.copy_inline_subtask_rows_delete_subtask),
        message = androidx.compose.ui.res.stringResource(R.string.copy_inline_subtask_rows_are_you_sure_you_want_to_delete, "${retainedDeleteSubtask?.title.orEmpty()}"),
        buttons = listOf(
            GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { pendingDeleteSubtask = null }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(stringResource(R.string.action_delete), {
                retainedDeleteSubtask?.let { sub ->
                    val asReminder = (sub.details ?: ListReminder(
                        id = sub.id,
                        title = sub.title,
                        completed = sub.completed,
                    )).copy(
                        id = sub.id,
                        title = sub.title,
                        completed = sub.completed,
                        subtasks = emptyList(),
                    )
                    onMoveToRecentlyDeleted(listOf(list.id to asReminder))
                    saveSubtasks(currentSubtasks.filterNot { it.id == sub.id })
                }
                pendingDeleteSubtask = null
            }, GlasmioAlertButtonRole.Destructive),
        ),
    )
}

/**
 * Expand chevron that fades and resizes instead of popping when a row gains or loses its
 * subtasks through an indent / outdent. Its width animates too, so the flag to its left
 * slides into place rather than jumping. The old chevron fades out first; a new one fades in
 * just after, so the chevron reads as moving between rows.
 */
@Composable
internal fun AnimatedSubtaskExpandButton(
    rowId: String,
    visible: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    // A row composed right after an outdent (which can hand it the subtasks below) starts
    // without its chevron, so it fades in like the one on an existing row.
    val state = remember(rowId) {
        androidx.compose.animation.core.MutableTransitionState(
            visible && !ReminderIndentTransitions.recentlyChangedLevel(rowId),
        )
    }
    state.targetState = visible
    AnimatedVisibility(
        visibleState = state,
        enter = androidx.compose.animation.expandHorizontally(
            animationSpec = androidx.compose.animation.core.tween(260),
            expandFrom = Alignment.Start,
            clip = false,
        ) + fadeIn(androidx.compose.animation.core.tween(200, delayMillis = 140)),
        exit = androidx.compose.animation.shrinkHorizontally(
            animationSpec = androidx.compose.animation.core.tween(260),
            shrinkTowards = Alignment.Start,
            clip = false,
        ) + fadeOut(androidx.compose.animation.core.tween(150)),
    ) {
        SubtaskExpandButton(expanded, onToggle)
    }
}

@Composable
internal fun SubtaskExpandButton(expanded: Boolean, onToggle: () -> Unit) {
    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val progress by animateFloatAsState(if (expanded) 1f else 0f, label = "subtaskArrow")
    Box(
        Modifier.width(32.dp).height(22.dp).clickable(interactionSource = null, indication = null, onClick = onToggle),
        contentAlignment = Alignment.CenterEnd,
    ) {
        // The 18 dp flag ends 3.4 dp inside its slot. Compensate for the chevron's
        // different ink widths when facing forward and down, keeping the full tap area.
        ReminderChevronIcon(
            tint = LocalGlassColors.current.secondaryContent,
            size = 18.dp,
            modifier = Modifier
                .offset(x = (1.5f - 2.5f * progress).dp)
                .rotate(progress * if (isRtl) -90f else 90f),
        )
    }
}

// Keep the shortcut lambdas in their own function so FIR does not merge their
// data-flow facts with the parent row and sibling insertion logic.
@Composable
private fun SubtaskInlineOptions(
    detail: ListReminder,
    list: UserList,
    allLists: List<UserList>,
    draftDetailsState: MutableState<ListReminder?>,
    menuState: MutableState<InlineQuickMenuType?>,
    menuAnchors: Map<InlineQuickMenuType, io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState>,
    onOpenDetails: () -> Unit,
    onChoosePhoto: () -> Unit,
    onTakePhoto: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val zone = java.time.ZoneId.systemDefault()
    val zoned = detail.dueAt?.let { java.time.Instant.ofEpochMilli(it).atZone(zone) }
    val locale = java.util.Locale.getDefault()
    Column(Modifier.fillMaxWidth().padding(start = 34.dp)) {
        BasicTextField(value = detail.notes, onValueChange = { draftDetailsState.value = detail.copy(notes = it) },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            textStyle = TextStyle(color = colors.secondaryContent, fontSize = 14.sp),
            cursorBrush = SolidColor(list.color),
            decorationBox = { field ->
                Box { if (detail.notes.isEmpty()) Text(stringResource(R.string.copy_inline_subtask_rows_add_note), color = colors.secondaryContent, fontSize = 14.sp); field() }
            })
        ReminderContextChips(detail, showLocation = false)
        val resolvedLinks = remember(detail.url, detail.webLinks) { resolveWebLinks(detail.url, detail.webLinks) }
        if (resolvedLinks.isNotEmpty()) ReminderWebLinksPillRow(links = resolvedLinks)
        ReminderImageStrip(detail.imageUris)
    }
    ReminderInlineActionBar(
        dateEnabled = detail.dateEnabled,
        dateLabel = if (detail.dateEnabled && zoned != null) formatDateSubtitle(zoned.toLocalDate(), locale = locale) else null,
        timeEnabled = detail.timeEnabled,
        timeLabel = if (detail.timeEnabled && zoned != null) formatTimeSubtitle(zoned.toLocalTime(), is24Hour = true, locale = locale) else null,
        urgent = detail.urgent,
        repeatLabel = detail.repeatRule?.takeIf { it.isActive }?.let { repeatPresetLabel(it.preset, locale.language == "zh") },
        locationEnabled = detail.locationEnabled, hasTags = detail.tags.isNotEmpty(), flagged = detail.flagged,
        menuAnchors = menuAnchors,
        onDateClick = { menuState.value = InlineQuickMenuType.Date },
        onTimeClick = { menuState.value = InlineQuickMenuType.Time },
        onUrgentClick = { menuState.value = InlineQuickMenuType.Urgent },
        onRepeatClick = { menuState.value = InlineQuickMenuType.Repeat },
        onLocationClick = { menuState.value = InlineQuickMenuType.Location },
        onTagsClick = { menuState.value = InlineQuickMenuType.Tags },
        onFlagClick = { draftDetailsState.value = detail.copy(flagged = !detail.flagged) },
        onImageClick = { menuState.value = InlineQuickMenuType.Photo },
    )
    ReminderInlineQuickMenu(
        menuType = menuState.value, menuAnchors = menuAnchors, onDismiss = { menuState.value = null },
        dateEnabled = detail.dateEnabled, timeEnabled = detail.timeEnabled, urgent = detail.urgent,
        repeatPreset = detail.repeatRule?.preset, locationEnabled = detail.locationEnabled, locationName = detail.locationName,
        existingTags = remember(allLists) { allLists.filterNot { it.isGroup }.flatMap { it.reminders }.flatMap { it.tags }.distinct() },
        selectedTags = detail.tags,
        onSelectDate = { day -> draftDetailsState.value = if (day == null) reminderWithDateCleared(detail) else reminderWithDueDay(detail, day, zone) },
        onOpenCustomDate = { onOpenDetails() },
        onSelectTime = { time -> draftDetailsState.value = if (time == null) detail.copy(timeEnabled = false, urgent = false) else detail.copy(dateEnabled = true, timeEnabled = true, dueAt = (zoned?.toLocalDate() ?: java.time.LocalDate.now(zone)).atTime(time).atZone(zone).toInstant().toEpochMilli()) },
        onOpenCustomTime = { onOpenDetails() },
        onToggleUrgent = { enabled -> draftDetailsState.value = reminderWithUrgent(detail, enabled, zone) },
        onSelectRepeat = { preset -> draftDetailsState.value = detail.copy(repeatRule = preset?.let { ReminderRepeatRule(preset = it) }) },
        onOpenCustomRepeat = { onOpenDetails() },
        onSelectLocation = { name -> draftDetailsState.value = if (name == null) detail.copy(locationEnabled = false, locationPreset = ReminderLocationPreset.None, locationName = "") else detail.copy(locationEnabled = true, locationPreset = quickLocationPreset(name), locationName = name) },
        onOpenCustomLocation = { onOpenDetails() },
        onToggleTag = { tag -> draftDetailsState.value = detail.copy(tags = if (tag in detail.tags) detail.tags - tag else detail.tags + tag) },
        onOpenAddTag = { onOpenDetails() }, onSetTags = { draftDetailsState.value = detail.copy(tags = it) },
        onChoosePhoto = onChoosePhoto,
        onTakePhoto = onTakePhoto,
    )
}
