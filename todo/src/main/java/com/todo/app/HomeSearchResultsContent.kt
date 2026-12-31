package com.todo.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class SearchExtras(
    val onMoveToRecentlyDeleted: (List<Pair<String?, ListReminder>>) -> Unit = {},
)

internal val LocalSearchExtras = androidx.compose.runtime.compositionLocalOf<SearchExtras?> { null }

@Composable
internal fun HomeSearchResultsContent(
    searchQuery: String,
    userLists: List<UserList>,
    onUpdateLists: (List<UserList>) -> Unit,
    modifier: Modifier = Modifier,
    filterListId: String? = null,
    filterSmartListId: String? = null,
    filterGroupId: String? = null,
    filterSmartFilters: SmartListFiltersState? = null,
    onEditReminder: (String, ListReminder, Boolean) -> Unit = { _, _, _ -> },
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val animScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    @OptIn(ExperimentalLayoutApi::class)
    val imeTargetInsets = WindowInsets.imeAnimationTarget
    val isImeVisible by remember(imeInsets, imeTargetInsets, density) {
        derivedStateOf {
            imeInsets.getBottom(density) > 0 && imeTargetInsets.getBottom(density) > 0
        }
    }
    val latestUserLists by rememberUpdatedState(userLists)
    val latestOnUpdateLists by rememberUpdatedState(onUpdateLists)
    val allAvailableTags = remember(userLists.toList()) {
        userLists.filterNot { it.isGroup }.flatMap { it.reminders }.flatMap { it.tags }.distinct()
    }

    var showCompleted by remember { mutableStateOf(false) }
    var pendingCompletionKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var exitingKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    val pendingJobs = remember { mutableMapOf<String, Job>() }
    var activeInlineKey by remember { mutableStateOf<String?>(null) }
    val extras = LocalSearchExtras.current
    var searchRootOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val latestExtras by rememberUpdatedState(extras)
    var imeHideCollapseRequest by remember { mutableStateOf(0) }
    var quickMenuOpenCount by remember { mutableStateOf(0) }
    var wasImeVisible by remember { mutableStateOf(false) }
    var imageTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun applyReminderUpdate(listId: String, updated: ListReminder, currentLists: List<UserList> = latestUserLists) {
        val nextLists = currentLists.map { target ->
            if (target.id != listId) target
            else {
                val nextReminders = target.reminders.map { if (it.id == updated.id) updated else it }
                target.copy(
                    reminders = nextReminders,
                    count = nextReminders.count { !it.completed },
                )
            }
        }
        latestOnUpdateLists(nextLists)
        if (updated.completed || !updated.dateEnabled) {
            ReminderAlarmScheduler.cancelReminder(context, updated.id)
        } else {
            ReminderAlarmScheduler.scheduleReminder(context, updated, listId)
        }
    }

    val inlineCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        val target = imageTarget
        if (bitmap != null && target != null) {
            val savedPath = saveCapturedBitmapToAppStorage(context, bitmap)
            if (savedPath != null) {
                val targetList = latestUserLists.firstOrNull { it.id == target.first }
                val targetReminder = targetList?.reminders?.firstOrNull { it.id == target.second }
                if (targetReminder != null) {
                    applyReminderUpdate(
                        target.first,
                        targetReminder.copy(imageUris = (targetReminder.imageUris + savedPath).distinct()),
                    )
                }
            }
        }
        imageTarget = null
    }
    val inlinePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        val target = imageTarget
        if (uris.isNotEmpty() && target != null) {
            val saved = uris.mapNotNull { copyImageToAppStorage(context, it) }
            if (saved.isNotEmpty()) {
                val targetList = latestUserLists.firstOrNull { it.id == target.first }
                val targetReminder = targetList?.reminders?.firstOrNull { it.id == target.second }
                if (targetReminder != null) {
                    applyReminderUpdate(
                        target.first,
                        targetReminder.copy(imageUris = (targetReminder.imageUris + saved).distinct()),
                    )
                }
            }
        }
        imageTarget = null
    }

    val editCoordinator = LocalInlineEditCoordinator.current
    LaunchedEffect(activeInlineKey) {
        if (activeInlineKey != null) {
            editCoordinator?.requestOpen("search:${activeInlineKey}")
        }
    }
    LaunchedEffect(editCoordinator?.activeCardKey) {
        val activeKey = editCoordinator?.activeCardKey ?: return@LaunchedEffect
        if (activeInlineKey != null && activeKey != "search:${activeInlineKey}") {
            imeHideCollapseRequest++
        }
    }
    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && quickMenuOpenCount == 0 && activeInlineKey != null) {
            imeHideCollapseRequest++
            focusManager.clearFocus(force = true)
        }
        wasImeVisible = isImeVisible
    }
    BackHandler(enabled = activeInlineKey != null) {
        imeHideCollapseRequest++
        focusManager.clearFocus(force = true)
    }

    fun matchesQuery(rem: ListReminder, listId: String): Boolean {
        val q = searchQuery.trim()
        if (q.isEmpty()) return false
        val matchesText = rem.title.contains(q, ignoreCase = true) ||
            rem.notes.contains(q, ignoreCase = true) ||
            rem.tags.any { it.contains(q, ignoreCase = true) } ||
            webLinksMatchQuery(rem, q)
        if (!matchesText) return false
        if (filterSmartListId != null && !smartListMatches(filterSmartListId, rem)) return false
        if (filterSmartFilters != null && !smartListMatchesFilters(filterSmartFilters, rem.copy(completed = false), sourceListId = listId)) return false
        return true
    }

    fun updateReminder(listId: String, updated: ListReminder) {
        applyReminderUpdate(listId, updated)
    }

    fun removeReminder(listId: String, rem: ListReminder, toRecentlyDeleted: Boolean) {
        ReminderAlarmScheduler.cancelReminder(context, rem.id)
        rem.subtasks.forEach { ReminderAlarmScheduler.cancelReminder(context, it.id) }
        if (toRecentlyDeleted) latestExtras?.onMoveToRecentlyDeleted?.invoke(listOf(listId to rem))
        latestOnUpdateLists(
            latestUserLists.map { target ->
                if (target.id != listId) target
                else {
                    val next = target.reminders.filterNot { it.id == rem.id }
                    target.copy(reminders = next, count = next.count { !it.completed })
                }
            },
        )
    }

    fun moveReminderToList(fromListId: String, rem: ListReminder, toListId: String) {
        val before = latestUserLists
        val after = moveReminders(before, setOf(fromListId), setOf(rem.id), toListId)
        if (after === before) return
        latestOnUpdateLists(after)
        val moved = after.first { it.id == toListId }.reminders.first { it.id == rem.id }
        ReminderAlarmScheduler.scheduleReminder(context, moved, toListId)
    }

    fun clearCompletedMatches() {
        var changed = false
        val nextLists = userLists.map { list ->
            if (list.isGroup) list
            else {
                val nextReminders = list.reminders.filterNot { it.completed && matchesQuery(it, list.id) }
                if (nextReminders.size != list.reminders.size) {
                    changed = true
                    list.copy(
                        reminders = nextReminders,
                        count = nextReminders.count { !it.completed },
                    )
                } else list
            }
        }
        if (changed) {
            onUpdateLists(nextLists)
        }
    }

    fun toggleCompleted(listId: String, rem: ListReminder) {
        val key = "${listId}_${rem.id}"
        val nextDone = !rem.completed
        if (nextDone) {
            updateReminder(listId, completeReminder(rem))
            if (!showCompleted) {
                pendingJobs[key]?.cancel()
                pendingCompletionKeys = pendingCompletionKeys + key
                pendingJobs[key] = animScope.launch {
                    delay(1500L)
                    exitingKeys = exitingKeys + key
                    delay(220L)
                    pendingCompletionKeys = pendingCompletionKeys - key
                    exitingKeys = exitingKeys - key
                    pendingJobs.remove(key)
                }
            }
        } else {
            pendingJobs.remove(key)?.cancel()
            pendingCompletionKeys = pendingCompletionKeys - key
            exitingKeys = exitingKeys - key
            updateReminder(listId, rem.copy(completed = false, completedAt = null))
        }
    }

    val nonGroupLists = userLists.filter {
        !it.isGroup &&
            it.listType != UserListType.SmartList &&
            (filterListId == null || it.id == filterListId) &&
            (filterGroupId == null || it.parentGroupId == filterGroupId)
    }
    val completedMatchCount = nonGroupLists.sumOf { list ->
        list.reminders.count { it.completed && matchesQuery(it, list.id) }
    }

    val groupedResults = remember(userLists.toList(), searchQuery, showCompleted, pendingCompletionKeys, filterListId, filterSmartListId, filterGroupId, filterSmartFilters) {
        nonGroupLists.mapNotNull { list ->
            val items = list.reminders.filter { rem ->
                matchesQuery(rem, list.id) && (!rem.completed || showCompleted || "${list.id}_${rem.id}" in pendingCompletionKeys)
            }
            if (items.isEmpty()) null else list to items
        }
    }

    val containerBg = if (searchQuery.isNotEmpty()) {
        if (colors.isDark) Color.Black else Color.White
    } else {
        Color.Transparent
    }
    val reminderDrag = LocalReminderListDrag.current
    val reminderDragLock = LocalListSwipeDragging.current
    val searchRowBounds = remember { mutableMapOf<String, Rect>() }

    SideEffect {
        if (reminderDrag != null) {
            if (activeInlineKey == null) {
                reminderDrag.list = null
                reminderDrag.aggregateId = null
                reminderDrag.sourceOnlyMode = true
                reminderDrag.canNestInCurrentView = false
                reminderDrag.onCommitAggregateMove = null
                reminderDrag.entries = groupedResults.flatMap { (list, reminders) ->
                    reminders.map { rem ->
                        ReminderDragEntry.MainTask(
                            dragId = "${list.id}_${rem.id}",
                            reminder = rem,
                            sectionId = null,
                            sourceListId = list.id,
                        )
                    }
                }
            } else {
                reminderDrag.entries = emptyList()
                reminderDrag.sourceOnlyMode = false
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (reminderDrag != null && reminderDrag.list == null && reminderDrag.aggregateId == null) {
                reminderDrag.entries = emptyList()
                reminderDrag.bounds = emptyMap()
                reminderDrag.sourceOnlyMode = false
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize().onGloballyPositioned { searchRootOrigin = it.positionInRoot() },
    ) {
    Column(modifier = Modifier.fillMaxSize().background(containerBg)) {
        // Top bar: "<N> Completed • Clear" on left, "Show" / "Hide" on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.label_completed_count, completedMatchCount) +
                        if (completedMatchCount > 0) " • " else "",
                    style = TextStyle(fontSize = 15.sp),
                    color = colors.secondaryContent,
                )
                if (completedMatchCount > 0) {
                    Text(
                        text = stringResource(R.string.action_clear),
                        style = TextStyle(fontSize = 15.sp),
                        color = Color(0xFFD07252),
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { clearCompletedMatches() },
                        ),
                    )
                }
            }
            Text(
                text = stringResource(if (showCompleted) R.string.action_hide else R.string.copy_search_show),
                style = TextStyle(fontSize = 15.sp),
                color = Color(0xFFD07252),
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        showCompleted = !showCompleted
                        if (showCompleted) {
                            pendingJobs.values.forEach { it.cancel() }
                            pendingJobs.clear()
                            pendingCompletionKeys = emptySet()
                            exitingKeys = emptySet()
                        }
                    },
                ),
            )
        }

        CompositionLocalProvider(LocalReminderRowBounds provides searchRowBounds) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                flingBehavior = rememberIosFlingBehavior(),
                userScrollEnabled = reminderDragLock?.value != true,
                contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 100.dp),
            ) {
            groupedResults.forEachIndexed { groupIndex, (list, reminders) ->
                item(key = "header_${list.id}") {
                    if (reminderPixelOn()) ReminderHeaderText(
                        text = list.name,
                        fontSize = 20.sp,
                        color = list.color,
                        modifier = Modifier
                            .animateItem()
                            .padding(top = if (groupIndex == 0) 4.dp else 14.dp, bottom = 6.dp),
                    ) else Text(
                        text = list.name,
                        style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        color = list.color,
                        modifier = Modifier
                            .animateItem()
                            .padding(top = if (groupIndex == 0) 4.dp else 14.dp, bottom = 6.dp),
                    )
                }

                items(
                    items = reminders,
                    key = { rem -> "${list.id}_${rem.id}" },
                ) { rem ->
                    val rowKey = "${list.id}_${rem.id}"
                    AnimatedVisibility(
                        visible = rowKey !in exitingKeys,
                        exit = shrinkVertically(tween(220)) + fadeOut(tween(180)),
                        modifier = Modifier.animateItem(),
                    ) {
                        SearchReminderRow(
                            rowKey = rowKey,
                            list = list,
                            reminder = rem,
                            isInlineEditing = activeInlineKey == rowKey,
                            imeHideCollapseRequest = imeHideCollapseRequest,
                            allAvailableTags = allAvailableTags,
                            allLists = userLists.filter { !it.isGroup && it.listType != UserListType.SmartList },
                            onDeleteReminder = { removeReminder(list.id, rem, toRecentlyDeleted = true) },
                            onCutReminder = { removeReminder(list.id, rem, toRecentlyDeleted = false) },
                            onMoveToList = { target -> moveReminderToList(list.id, rem, target) },
                            onToggleCompleted = { toggleCompleted(list.id, rem) },
                            onStartInlineEdit = { activeInlineKey = rowKey },
                            onUpdateReminder = { updated -> updateReminder(list.id, updated) },
                            onCollapseInlineEdit = {
                                focusManager.clearFocus(force = true)
                                activeInlineKey = null
                            },
                            onOpenDetails = { saved ->
                                activeInlineKey = null
                                focusManager.clearFocus(force = true)
                                onEditReminder(list.id, saved, true)
                            },
                            onQuickMenuOpenChange = { open ->
                                if (open) quickMenuOpenCount++
                                else quickMenuOpenCount = (quickMenuOpenCount - 1).coerceAtLeast(0)
                            },
                            onChoosePhoto = {
                                imageTarget = list.id to rem.id
                                inlinePhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onTakePhoto = {
                                imageTarget = list.id to rem.id
                                inlineCameraLauncher.launch(null)
                            },
                        )
                    }
                }

                if (groupIndex < groupedResults.lastIndex) {
                    item(key = "divider_${list.id}") {
                        HorizontalDivider(
                            color = colors.secondaryContent.copy(alpha = 0.25f),
                            modifier = Modifier
                                .animateItem()
                                .padding(top = 6.dp),
                        )
                    }
                }
            }
        }
        }
    }
    }
}
@Composable
private fun SearchReminderRow(
    rowKey: String,
    list: UserList,
    reminder: ListReminder,
    isInlineEditing: Boolean,
    imeHideCollapseRequest: Int,
    allAvailableTags: List<String>,
    allLists: List<UserList>,
    onDeleteReminder: () -> Unit,
    onCutReminder: () -> Unit,
    onMoveToList: (String) -> Unit,
    onToggleCompleted: () -> Unit,
    onStartInlineEdit: () -> Unit,
    onUpdateReminder: (ListReminder) -> Unit,
    onCollapseInlineEdit: () -> Unit,
    onOpenDetails: (ListReminder) -> Unit,
    onQuickMenuOpenChange: (Boolean) -> Unit,
    onChoosePhoto: () -> Unit,
    onTakePhoto: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val isZh = locale.language == "zh"
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    val systemZone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(systemZone) }

    var editTitle by remember(rowKey, isInlineEditing) { mutableStateOf(reminder.title) }
    var editNotes by remember(rowKey, isInlineEditing) { mutableStateOf(reminder.notes) }

    fun commitRowInline(): ListReminder {
        val cleanTitle = editTitle.trim().ifEmpty { reminder.title }
        val updated = reminder.copy(title = cleanTitle, notes = editNotes)
        if (updated != reminder) {
            onUpdateReminder(updated)
        }
        return updated
    }

    AnimatedContent(
        targetState = isInlineEditing,
        modifier = Modifier.fillMaxWidth(),
        transitionSpec = { (fadeIn() togetherWith fadeOut()).using(SizeTransform(clip = false)) },
        label = "searchReminderEditTransition",
    ) { editing ->
        if (editing) {
            val editFocus = remember(rowKey) { FocusRequester() }
            val entryImeHideCount = remember(rowKey, isInlineEditing) { imeHideCollapseRequest }
            LaunchedEffect(rowKey) { editFocus.requestFocus() }
            LaunchedEffect(imeHideCollapseRequest) {
                if (imeHideCollapseRequest > entryImeHideCount) {
                    commitRowInline()
                    onCollapseInlineEdit()
                }
            }

            val zone = reminder.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
            val zoned = reminder.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone) }
            val dateChip = if (reminder.dateEnabled && zoned != null) {
                formatInlineDateChip(zoned.toLocalDate(), today = today, locale = locale)
            } else null
            val timeChip = if (reminder.timeEnabled && zoned != null) {
                formatTimeSubtitle(zoned.toLocalTime(), is24Hour = is24Hour, locale = locale)
            } else null
            val repeatChip = reminder.repeatRule?.takeIf { it.isActive }?.let { rule ->
                if (rule.preset == RepeatPreset.Custom) {
                    buildCustomRepeatCompactSummary(
                        frequency = rule.frequency,
                        interval = rule.interval,
                        weekdays = rule.weekdays,
                        monthDays = rule.monthDays,
                        yearMonths = rule.yearMonths,
                        yearDays = rule.yearDays,
                        patternMode = rule.patternMode,
                        ordinal = rule.ordinal,
                        weekdayOption = rule.weekdayOption,
                        locale = locale,
                    )
                } else repeatPresetLabel(rule.preset, isZh)
            }

            AnimatedInlineExpandCard(animKey = rowKey, exiting = false) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderCircle(
                        checked = reminder.completed,
                        accent = if (reminder.completed) Color(0xFFD07252) else list.color,
                        secondary = colors.secondaryContent,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                val saved = commitRowInline()
                                val nextDone = !saved.completed
                                onUpdateReminder(
                                    if (nextDone) completeReminder(saved) else saved.copy(completed = false, completedAt = null),
                                )
                                onCollapseInlineEdit()
                            },
                    )
                    if (reminder.priority > 0) {
                        Text(
                            text = "!".repeat(reminder.priority) + " ",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (reminder.completed) colors.secondaryContent else list.color,
                        )
                    }
                    BasicTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(editFocus),
                        textStyle = TextStyle(color = colors.content, fontSize = 17.sp),
                        cursorBrush = SolidColor(Color(0xFFD07252)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                commitRowInline()
                                onCollapseInlineEdit()
                            },
                        ),
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(interactionSource = null, indication = null) {
                                val saved = commitRowInline()
                                onOpenDetails(saved)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        ReminderInfoCircleIcon(tint = colors.content, size = 20.dp)
                    }
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth().padding(start = 34.dp)) {
                        Box(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                            if (editNotes.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.hint_add_note),
                                    color = colors.secondaryContent,
                                    fontSize = 14.sp,
                                )
                            }
                            BasicTextField(
                                value = editNotes,
                                onValueChange = { editNotes = it },
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = TextStyle(color = colors.secondaryContent, fontSize = 14.sp),
                                cursorBrush = SolidColor(Color(0xFFD07252)),
                            )
                        }

                        ReminderContextChips(reminder, showLocation = false)
                        val resolvedLinks = remember(reminder.url, reminder.webLinks) {
                            resolveWebLinks(reminder.url, reminder.webLinks)
                        }
                        if (resolvedLinks.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            ReminderWebLinksPillRow(links = resolvedLinks)
                        }
                        ReminderImageStrip(reminder.imageUris)
                    }

                    var activeQuickMenu by remember(rowKey) { mutableStateOf<InlineQuickMenuType?>(null) }
                    val activeQuickMenuAnchors = remember {
                        InlineQuickMenuType.entries.associateWith { GlasmioMenuAnchorState() }
                    }
                    DisposableEffect(activeQuickMenu != null) {
                        val isOpen = activeQuickMenu != null
                        if (isOpen) onQuickMenuOpenChange(true)
                        onDispose { if (isOpen) onQuickMenuOpenChange(false) }
                    }

                    ReminderInlineActionBar(
                        menuAnchors = activeQuickMenuAnchors,
                        dateEnabled = reminder.dateEnabled,
                        dateLabel = dateChip,
                        timeEnabled = reminder.timeEnabled,
                        timeLabel = timeChip,
                        urgent = reminder.urgent,
                        repeatLabel = repeatChip,
                        locationEnabled = reminder.locationEnabled,
                        hasTags = reminder.tags.isNotEmpty(),
                        flagged = reminder.flagged,
                        onDateClick = { activeQuickMenu = InlineQuickMenuType.Date },
                        onTimeClick = { activeQuickMenu = InlineQuickMenuType.Time },
                        onUrgentClick = { activeQuickMenu = InlineQuickMenuType.Urgent },
                        onRepeatClick = { activeQuickMenu = InlineQuickMenuType.Repeat },
                        onLocationClick = { activeQuickMenu = InlineQuickMenuType.Location },
                        onTagsClick = { activeQuickMenu = InlineQuickMenuType.Tags },
                        onFlagClick = {
                            val saved = commitRowInline()
                            onUpdateReminder(saved.copy(flagged = !saved.flagged))
                        },
                        onImageClick = { activeQuickMenu = InlineQuickMenuType.Photo },
                    )
                    ReminderInlineQuickMenu(
                        menuAnchors = activeQuickMenuAnchors,
                        menuType = activeQuickMenu,
                        onDismiss = { activeQuickMenu = null },
                        dateEnabled = reminder.dateEnabled,
                        timeEnabled = reminder.timeEnabled,
                        urgent = reminder.urgent,
                        repeatPreset = reminder.repeatRule?.preset,
                        locationEnabled = reminder.locationEnabled,
                        locationName = reminder.locationName,
                        existingTags = allAvailableTags,
                        selectedTags = reminder.tags,
                        onSelectDate = { date ->
                            val saved = commitRowInline()
                            onUpdateReminder(if (date == null) reminderWithDateCleared(saved) else reminderWithDueDay(saved, date, zone))
                        },
                        onOpenCustomDate = {
                            val saved = commitRowInline()
                            onOpenDetails(saved)
                        },
                        onSelectTime = { time ->
                            val saved = commitRowInline()
                            val updated = if (time == null) {
                                saved.copy(timeEnabled = false, urgent = false)
                            } else {
                                val baseDate = zoned?.toLocalDate() ?: LocalDate.now()
                                val due = baseDate.atTime(time).atZone(zone).toInstant().toEpochMilli()
                                saved.copy(dateEnabled = true, timeEnabled = true, dueAt = due)
                            }
                            onUpdateReminder(updated)
                        },
                        onOpenCustomTime = {
                            val saved = commitRowInline()
                            onOpenDetails(saved)
                        },
                        onToggleUrgent = { nextUrgent ->
                            val saved = commitRowInline()
                            onUpdateReminder(reminderWithUrgent(saved, nextUrgent, zone))
                        },
                        onSelectRepeat = { preset ->
                            val saved = commitRowInline()
                            onUpdateReminder(
                                saved.copy(
                                    dateEnabled = if (preset != null) true else saved.dateEnabled,
                                    dueAt = if (preset != null && saved.dueAt == null) System.currentTimeMillis() else saved.dueAt,
                                    repeatRule = preset?.let { p -> (saved.repeatRule ?: ReminderRepeatRule()).copy(preset = p) },
                                ),
                            )
                        },
                        onOpenCustomRepeat = {
                            val saved = commitRowInline()
                            onOpenDetails(saved)
                        },
                        onSelectLocation = { locName ->
                            val saved = commitRowInline()
                            val updated = if (locName == null) {
                                saved.copy(locationEnabled = false, locationPreset = ReminderLocationPreset.None, locationName = "")
                            } else {
                                saved.copy(locationEnabled = true, locationPreset = quickLocationPreset(locName), locationName = locName)
                            }
                            onUpdateReminder(updated)
                        },
                        onOpenCustomLocation = {
                            val saved = commitRowInline()
                            onOpenDetails(saved)
                        },
                        onToggleTag = { tag ->
                            val saved = commitRowInline()
                            val nextTags = if (tag in saved.tags) saved.tags - tag else saved.tags + tag
                            onUpdateReminder(saved.copy(tags = nextTags))
                        },
                        onSetTags = { nextTags ->
                            val saved = commitRowInline()
                            onUpdateReminder(saved.copy(tags = nextTags))
                        },
                        onOpenAddTag = {
                            val saved = commitRowInline()
                            onOpenDetails(saved)
                        },
                        onChoosePhoto = {
                            commitRowInline()
                            onChoosePhoto()
                        },
                        onTakePhoto = {
                            commitRowInline()
                            onTakePhoto()
                        },
                    )
                }
            }
        } else {
            SwipeableReminderRow(
                id = "${list.id}_${reminder.id}",
                activeId = null,
                enabled = true,
                swipeEnabled = false,
                flagged = reminder.flagged,
                onActivate = {},
                onDetails = { onOpenDetails(reminder) },
                onToggleFlag = {},
                onDelete = {},
                onBuildMenuData = { bounds, clone ->
                    ReminderMenuData(
                        id = "${list.id}_${reminder.id}",
                        reminder = reminder,
                        bounds = bounds,
                        allLists = allLists,
                        sections = list.sections,
                        availableTags = allAvailableTags,
                        onDetails = { onOpenDetails(reminder) },
                        onToggleFlag = { onUpdateReminder(reminder.copy(flagged = !reminder.flagged)) },
                        onDelete = onDeleteReminder,
                        onToggleComplete = onToggleCompleted,
                        onToggleUrgent = {
                            val reminderZone = reminder.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
                            onUpdateReminder(reminderWithUrgent(reminder, !reminder.urgent, reminderZone))
                        },
                        onUpdateReminder = onUpdateReminder,
                        onMoveToList = onMoveToList,
                        onMoveToSection = { sectionId -> onUpdateReminder(reminder.copy(sectionId = sectionId)) },
                        onCut = onCutReminder,
                        cardContent = clone,
                    )
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onStartInlineEdit,
                        )
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(modifier = Modifier.padding(top = 1.dp)) {
                        ReminderCircle(
                            checked = reminder.completed,
                            accent = if (reminder.completed) Color(0xFFD07252) else list.color,
                            secondary = colors.secondaryContent,
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onToggleCompleted,
                            ),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (reminder.priority > 0) {
                                    Text(
                                        text = "!".repeat(reminder.priority) + " ",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (reminder.completed) colors.secondaryContent else list.color,
                                    )
                                }
                                Text(
                                    text = reminder.title,
                                    style = TextStyle(fontSize = 17.sp),
                                    color = if (reminder.completed) colors.secondaryContent else colors.content,
                                )
                            }
                            if (reminder.flagged) {
                                Spacer(Modifier.width(8.dp))
                                ReminderFlagFillIcon(
                                    tint = if (reminder.completed) colors.secondaryContent else Color(0xFFFF9500),
                                    size = 18.dp,
                                )
                            }
                        }
                        if (reminder.notes.isNotBlank()) {
                            Text(
                                text = reminder.notes,
                                style = TextStyle(fontSize = 14.sp),
                                color = colors.secondaryContent,
                                modifier = Modifier.padding(top = 3.dp),
                                maxLines = 1,
                            )
                        }
                        ReminderMetadataDisplay(reminder = reminder, done = reminder.completed, showUrlChip = true)
                    }
                }
            }
        }
    }
}
