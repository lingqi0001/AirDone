package com.todo.app

import androidx.compose.foundation.relocation.bringIntoViewRequester

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.progressiveBackdropBlur
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTimeTextStyle
import java.util.Locale

private fun scheduledMonthName(month: Month, locale: Locale): String {
    if (locale.language != "zh") return month.getDisplayName(JavaTimeTextStyle.FULL, locale)
    val title = when (month) {
        Month.JANUARY -> R.string.reminder_scheduled_month_january
        Month.FEBRUARY -> R.string.reminder_scheduled_month_february
        Month.MARCH -> R.string.reminder_scheduled_month_march
        Month.APRIL -> R.string.reminder_scheduled_month_april
        Month.MAY -> R.string.reminder_scheduled_month_may
        Month.JUNE -> R.string.reminder_scheduled_month_june
        Month.JULY -> R.string.reminder_scheduled_month_july
        Month.AUGUST -> R.string.reminder_scheduled_month_august
        Month.SEPTEMBER -> R.string.reminder_scheduled_month_september
        Month.OCTOBER -> R.string.reminder_scheduled_month_october
        Month.NOVEMBER -> R.string.reminder_scheduled_month_november
        Month.DECEMBER -> R.string.reminder_scheduled_month_december
    }
    return SharedText.stringForLanguage(title, true)
}

private fun scheduledMonthHeading(month: YearMonth, locale: Locale): String =
    SharedText.stringForLanguage(
        R.string.reminder_scheduled_month_heading, locale.language == "zh",
        month.year.toString(), scheduledMonthName(month.month, locale),
    )

private data class SmartListEntry(
    val list: UserList,
    val reminder: ListReminder,
) {
    val compositeKey: String get() = "${list.id}:${reminder.id}"
}

private data class SmartInlineComposerState(
    val key: String,
    val date: LocalDate,
    val timeEnabled: Boolean,
    val time: LocalTime,
)

internal data class TagBrowserMenuActions(
    val canRenameOrDelete: Boolean,
    val onRenameTag: () -> Unit,
    val onDeleteTag: () -> Unit,
    val onCreateSmartList: () -> Unit,
)

internal fun interface DetailLazyListRenderer {
    @Composable
    fun Render(
        overlay: (@Composable (PaddingValues, LayerBackdrop, (Float) -> Unit) -> Unit)?,
        lazyItems: LazyListScope.() -> Unit,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SmartListDetailContent(
    smartList: SmartListData,
    userLists: List<UserList>,
    onChange: (UserList) -> Unit,
    onEditReminder: (String, ListReminder, Boolean) -> Unit,
    searchRequest: Int = 0,
    addRequest: Int = 0,
    inlineDoneRequest: Int = 0,
    onInlineEditingChange: (Boolean) -> Unit = {},
    selection: ReminderSelection = remember { ReminderSelection() },
    menuOpen: Boolean = false,
    menuAnchor: GlasmioMenuAnchorState? = null,
    onCloseMenu: () -> Unit = {},
    onMoveToRecentlyDeleted: (List<Pair<String?, ListReminder>>) -> Unit = {},
    onOpenSubtaskList: (UserList) -> Unit = {},
    renderLazyColumn: DetailLazyListRenderer? = null,
    customFilters: SmartListFiltersState? = null,
    headerContent: (@Composable () -> Unit)? = null,
    tagActions: TagBrowserMenuActions? = null,
    onInfo: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
        val pageBackgroundColor = if (colors.isDark) Color.Black else Color(0xFFF2F1F6)
    val context = LocalContext.current
    val onReminderScheduled = LocalReminderScheduled.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val imeInsets = WindowInsets.ime
    @OptIn(ExperimentalLayoutApi::class)
    val imeTargetInsets = WindowInsets.imeAnimationTarget
    val isImeVisible by remember(imeInsets, imeTargetInsets, density) {
        derivedStateOf {
            imeInsets.getBottom(density) > 0 && imeTargetInsets.getBottom(density) > 0
        }
    }
    val locale = LocalConfiguration.current.locales[0]
    val isZh = locale.language == "zh"
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    var pendingUncomplete by remember(smartList.id) { mutableStateOf<Set<String>>(emptySet()) }
    var pendingCompletionKeys by remember(smartList.id) { mutableStateOf<Set<String>>(emptySet()) }
    val pendingCompletionJobs = remember(smartList.id) { mutableMapOf<String, kotlinx.coroutines.Job>() }
    var exitingKeys by remember(smartList.id) { mutableStateOf<Set<String>>(emptySet()) }
    val animScope = rememberCoroutineScope()
    var selecting by selection::active
    var selected by selection::selected
    val selectionEntry by animateFloatAsState(
        targetValue = if (selecting) 1f else 0f,
        animationSpec = tween(280),
        label = "smartSelectionEntry",
    )
    val showSelectionChrome = selecting || selectionEntry > 0.01f
    LaunchedEffect(selecting) {
        if (!selecting) {
            selected = emptySet()
        }
    }
    var showCompleted by remember(smartList.id) { mutableStateOf(false) }
    var groupByTime by remember(smartList.id) { mutableStateOf(true) }
    var sortBy by remember(smartList.id) { mutableStateOf("manual") }
    var ascending by remember(smartList.id) { mutableStateOf(true) }
    var showEditSections by remember(smartList.id) { mutableStateOf(false) }
    var showOverdueSection by remember(smartList.id) { mutableStateOf(true) }
    var showAllDaySection by remember(smartList.id) { mutableStateOf(true) }
    var showTimedSection by remember(smartList.id) { mutableStateOf(true) }

    val completedPrefix = stringResource(R.string.label_completed_prefix)
    val separatorColor = NewReminderPalette.separatorColor()
    val systemZone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(systemZone) }

    val latestUserLists by rememberUpdatedState(userLists)
    val latestOnChange by rememberUpdatedState(onChange)
    val defaultTargetList = remember(userLists.toList()) {
        userLists.firstOrNull { !it.isGroup }
    }
    val allAvailableTags = remember(userLists.toList()) {
        userLists.filterNot { it.isGroup }.flatMap { it.reminders }.flatMap { it.tags }.distinct()
    }

    var searchOpen by remember(smartList.id) { mutableStateOf(false) }
    var searchQueryValue by remember(smartList.id) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue()) }
    val searchQuery = searchQueryValue.text
    var activeInlineKey by remember(smartList.id) { mutableStateOf<String?>(null) }
    var imeHideCollapseRequest by remember(smartList.id) { mutableStateOf(0) }
    var activeComposer by remember(smartList.id) { mutableStateOf<SmartInlineComposerState?>(null) }
    LaunchedEffect(addRequest, smartList.id) {
        if (addRequest > 0 && smartList.id == "today") {
            activeInlineKey = null
            activeComposer = SmartInlineComposerState(key = "today:Tonight", date = LocalDate.now(), timeEnabled = true, time = LocalTime.of(18, 0))
        }
    }
    var imageTarget by remember(smartList.id) { mutableStateOf<Pair<String, String>?>(null) }
    var showClearConfirm by remember(smartList.id) { mutableStateOf(false) }
    var pendingDeleteEntry by remember(smartList.id) { mutableStateOf<SmartListEntry?>(null) }
    var dateTimeEntry by remember(smartList.id) { mutableStateOf<SmartListEntry?>(null) }

    fun deleteEntryWithAnimation(target: SmartListEntry) {
        exitingKeys = exitingKeys + target.compositeKey
        animScope.launch {
            delay(240L)
            val current = latestUserLists.firstOrNull { it.id == target.list.id }
            if (current != null) {
                val remaining = current.reminders.filterNot { it.id == target.reminder.id }
                ReminderAlarmScheduler.cancelReminder(context, target.reminder.id)
                target.reminder.subtasks.forEach { ReminderAlarmScheduler.cancelReminder(context, it.id) }
                onMoveToRecentlyDeleted(listOf(current.id to target.reminder))
                latestOnChange(current.copy(reminders = remaining, count = remaining.count { !it.completed }))
            }
            exitingKeys = exitingKeys - target.compositeKey
        }
    }

    val dataRevision = LocalTodoDataRevision.current
    val todaySectionPrefs = remember(context, dataRevision) { context.getSharedPreferences("todo_smart_prefs", android.content.Context.MODE_PRIVATE) }
    var todaySectionOrder by remember(smartList.id, dataRevision) {
        val raw = todaySectionPrefs.getString("today_section_order", null)
        val parsed = raw?.split(",")?.mapNotNull { name ->
            runCatching { TodayTimeBucket.valueOf(name) }.getOrNull()
        }?.takeIf { it.size == 3 } ?: listOf(TodayTimeBucket.Morning, TodayTimeBucket.Afternoon, TodayTimeBucket.Tonight)
        mutableStateOf(parsed)
    }

    val inlineCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        val target = imageTarget
        if (bitmap != null && target != null) {
            val savedPath = saveCapturedBitmapToAppStorage(context, bitmap)
            if (savedPath != null) {
                val targetList = latestUserLists.firstOrNull { it.id == target.first }
                if (targetList != null) {
                    val nextReminders = targetList.reminders.map { rem ->
                        if (rem.id == target.second) rem.copy(imageUris = (rem.imageUris + savedPath).distinct()) else rem
                    }
                    latestOnChange(targetList.copy(reminders = nextReminders, count = nextReminders.count { !it.completed }))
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
                if (targetList != null) {
                    val updated = targetList.reminders.map { rem ->
                        if (rem.id == target.second) rem.copy(imageUris = (rem.imageUris + saved).distinct()) else rem
                    }
                    latestOnChange(targetList.copy(reminders = updated, count = updated.count { !it.completed }))
                }
            }
        }
        imageTarget = null
    }

    val editCoordinator = LocalInlineEditCoordinator.current
    LaunchedEffect(activeInlineKey, activeComposer) {
        onInlineEditingChange(activeInlineKey != null || activeComposer != null)
        when {
            activeInlineKey != null -> editCoordinator?.requestOpen("smart-main:${activeInlineKey}")
            activeComposer != null -> editCoordinator?.requestOpen("smart-new:${activeComposer?.key}")
        }
    }
    LaunchedEffect(editCoordinator?.activeCardKey) {
        val activeKey = editCoordinator?.activeCardKey ?: return@LaunchedEffect
        if (activeInlineKey != null && activeKey != "smart-main:${activeInlineKey}") {
            imeHideCollapseRequest = imeHideCollapseRequest + 1
        }
        if (activeComposer != null && activeKey != "smart-new:${activeComposer?.key}") {
            imeHideCollapseRequest = imeHideCollapseRequest + 1
        }
    }

    var quickMenuOpenCount by remember(smartList.id) { mutableStateOf(0) }
    var wasImeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && quickMenuOpenCount == 0 && (activeInlineKey != null || activeComposer != null)) {
            imeHideCollapseRequest++
            focusManager.clearFocus(force = true)
        }
        wasImeVisible = isImeVisible
    }
    DisposableEffect(smartList.id) {
        onDispose { onInlineEditingChange(false) }
    }
    LaunchedEffect(searchRequest) {
        if (searchRequest > 0) searchOpen = !searchOpen
    }
    BackHandler(enabled = selecting || activeInlineKey != null || activeComposer != null || searchOpen) {
        when {
            selecting -> selection.finish()
            activeInlineKey != null -> {
                // The row owns the draft; ask it to commit before collapsing.
                imeHideCollapseRequest++
            }
            activeComposer != null -> {
                imeHideCollapseRequest++
            }
            else -> {
                searchOpen = false
                searchQueryValue = androidx.compose.ui.text.input.TextFieldValue()
            }
        }
    }

    var pendingSmartEntry by remember(smartList.id) { mutableStateOf<SmartListEntry?>(null) }
    var pendingSmartAfterId by remember(smartList.id) { mutableStateOf<String?>(null) }
    val rawEntries = remember(userLists.toList(), smartList.id, customFilters, activeInlineKey, searchQuery, pendingCompletionKeys, showCompleted, sortBy, ascending, pendingSmartEntry, pendingSmartAfterId) {
        val base = userLists.filter { !it.isGroup && it.listType != UserListType.SmartList }.flatMap { list ->
            list.reminders.mapNotNull { rem ->
                val key = "${list.id}:${rem.id}"
                val matchesActive = if (customFilters != null) {
                    smartListMatchesFilters(customFilters, rem, sourceListId = list.id)
                } else {
                    smartListMatches(smartList.id, rem)
                }
                val matchesWhenCompleted = smartList.id != "completed" &&
                    rem.completed &&
                    (showCompleted || key in pendingCompletionKeys) &&
                    if (customFilters != null) {
                        smartListMatchesFilters(customFilters, rem.copy(completed = false), sourceListId = list.id)
                    } else {
                        smartListMatches(smartList.id, rem.copy(completed = false))
                    }
                val matchesList = matchesActive || matchesWhenCompleted || key == activeInlineKey
                val matchesSearch = searchQuery.isBlank() ||
                    rem.title.contains(searchQuery, ignoreCase = true) ||
                    rem.notes.contains(searchQuery, ignoreCase = true) ||
                    webLinksMatchQuery(rem, searchQuery)
                if (matchesList && matchesSearch) SmartListEntry(list, rem) else null
            }
        }
        val comparator: Comparator<SmartListEntry>? = when (sortBy) {
            "due" -> compareBy<SmartListEntry> { it.reminder.dueAt ?: Long.MAX_VALUE }
            "created" -> compareBy<SmartListEntry> { it.reminder.createdAt }
            "priority" -> compareByDescending<SmartListEntry> { it.reminder.priority }
            "title" -> compareBy<SmartListEntry> { it.reminder.title.lowercase() }
            else -> null
        }
        val ordered = if (comparator == null) base else {
            val sorted = base.sortedWith(comparator)
            if (ascending) sorted else sorted.reversed()
        }
        ordered.toMutableList().apply {
            pendingSmartEntry?.let { draft ->
                val at = indexOfFirst { it.list.id == draft.list.id && it.reminder.id == pendingSmartAfterId }
                add(if (at < 0) size else at + 1, draft)
            }
        }
    }

    val reminderDrag = LocalReminderListDrag.current
    val latestGroupByTime by rememberUpdatedState(groupByTime)
    // Built once per data change; rebuilding (sort + bucket all entries) on every recomposition stalled scrolling and drags.
    val dragEntries = remember(rawEntries, smartList.id, groupByTime, today, systemZone) {
        when (smartList.id) {
                    "scheduled" -> buildList<ReminderDragEntry> {
                        val allScheduledReminders = rawEntries.map { it.reminder }
                        val buckets = buildScheduledTimelineBuckets(today, allScheduledReminders, systemZone)
                        val entriesByDate = rawEntries.sortedBy { it.reminder.dueAt ?: Long.MAX_VALUE }
                        buckets.forEach { bucket ->
                            add(
                                ReminderDragEntry.SectionHeader(
                                    dragId = "smart-sec:${bucket.key}",
                                    sectionId = bucket.key,
                                    title = bucket.key,
                                    draggable = false,
                                )
                            )
                            entriesByDate.filter { entry ->
                                val dueDate = entry.reminder.dueLocalDate(systemZone) ?: return@filter false
                                when (bucket) {
                                    is ScheduledBucket.DayBucket -> dueDate == bucket.date
                                    is ScheduledBucket.RestOfMonthBucket -> !dueDate.isBefore(bucket.startDate) && !dueDate.isAfter(bucket.endDateInclusive)
                                    is ScheduledBucket.MonthBucket -> java.time.YearMonth.from(dueDate) == bucket.yearMonth
                                }
                            }.forEach { entry ->
                                add(
                                    ReminderDragEntry.MainTask(
                                        dragId = entry.compositeKey,
                                        reminder = entry.reminder,
                                        sectionId = bucket.key,
                                        sourceListId = entry.list.id,
                                    )
                                )
                            }
                        }
                    }
                    "today" -> if (groupByTime) {
                        buildList<ReminderDragEntry> {
                            val sortedEntries = rawEntries.sortedBy { it.reminder.dueAt ?: Long.MAX_VALUE }
                            todaySectionOrder.forEach { bucket ->
                                val secKey = "today:${bucket.name}"
                                add(
                                    ReminderDragEntry.SectionHeader(
                                        dragId = "smart-sec:$secKey",
                                        sectionId = secKey,
                                        title = bucket.name,
                                        draggable = false,
                                    )
                                )
                                sortedEntries
                                    .filter { classifyTodayBucket(it.reminder, systemZone) == bucket }
                                    .forEach { entry ->
                                        add(
                                            ReminderDragEntry.MainTask(
                                                dragId = entry.compositeKey,
                                                reminder = entry.reminder,
                                                sectionId = secKey,
                                                sourceListId = entry.list.id,
                                            )
                                        )
                                    }
                            }
                        }
                    } else {
                        rawEntries.map { entry ->
                            ReminderDragEntry.MainTask(
                                dragId = entry.compositeKey,
                                reminder = entry.reminder,
                                sectionId = null,
                                sourceListId = entry.list.id,
                            )
                        }
                    }
                    else -> rawEntries.map { entry ->
                        ReminderDragEntry.MainTask(
                            dragId = entry.compositeKey,
                            reminder = entry.reminder,
                            sectionId = null,
                            sourceListId = entry.list.id,
                        )
                    }
                }
    }
    SideEffect {
        if (reminderDrag != null) {
            if (!selecting && searchQuery.isBlank() && activeInlineKey == null && activeComposer == null) {
                val built = dragEntries
                reminderDrag.list = null
                reminderDrag.aggregateId = "smart:${smartList.id}"
                reminderDrag.sourceOnlyMode = (smartList.id == "completed" || smartList.id == "scheduled")
                reminderDrag.canNestInCurrentView = false
                reminderDrag.entries = built
                reminderDrag.onCommitAggregateMove = { drop ->
                    commitSmartListAggregateDrop(
                        smartListId = smartList.id,
                        groupByTime = latestGroupByTime,
                        drop = drop,
                        userLists = latestUserLists,
                        today = today,
                        systemZone = systemZone,
                        onChange = latestOnChange,
                        onRemoveFromExternalSource = { srcId, moving ->
                            reminderDrag.onRemoveFromSource(srcId, moving)
                        },
                        scheduleReminder = { rem, listId ->
                            if (rem.completed) ReminderAlarmScheduler.cancelReminder(context, rem.id)
                            else ReminderAlarmScheduler.scheduleReminder(context, rem, listId)
                        },
                    )
                    if (drop.isSameView && sortBy != "manual") {
                        sortBy = "manual"
                    }
                }
            } else {
                reminderDrag.entries = emptyList()
                reminderDrag.sourceOnlyMode = false
            }
        }
    }

    fun updateEntry(listId: String, updatedReminder: ListReminder) {
        val targetList = latestUserLists.firstOrNull { it.id == listId } ?: return
        val nextReminders = targetList.reminders.map {
            if (it.id == updatedReminder.id) updatedReminder else it
        }
        latestOnChange(targetList.copy(reminders = nextReminders, count = nextReminders.count { !it.completed }))
        if (updatedReminder.completed) {
            ReminderAlarmScheduler.cancelReminder(context, updatedReminder.id)
        } else {
            ReminderAlarmScheduler.scheduleReminder(context, updatedReminder, targetList.id)
        }
    }

    fun toggleCompleted(entryKey: String, listId: String, reminder: ListReminder, isCompletedScreen: Boolean) {
        if (isCompletedScreen && reminder.completed) {
            if (entryKey in pendingUncomplete) {
                pendingCompletionJobs.remove(entryKey)?.cancel()
                pendingUncomplete = pendingUncomplete - entryKey
                exitingKeys = exitingKeys - entryKey
                return
            }
            pendingUncomplete = pendingUncomplete + entryKey
            pendingCompletionJobs[entryKey] = animScope.launch {
                delay(220)
                exitingKeys = exitingKeys + entryKey
                delay(250)
                updateEntry(listId, reminder.copy(completed = false, completedAt = null))
                pendingUncomplete = pendingUncomplete - entryKey
                exitingKeys = exitingKeys - entryKey
                pendingCompletionJobs.remove(entryKey)
            }
        } else {
            val nextDone = !reminder.completed
            if (nextDone && !showCompleted && !isCompletedScreen) {
                updateEntry(
                    listId,
                    completeReminder(reminder),
                )
                pendingCompletionJobs[entryKey]?.cancel()
                pendingCompletionKeys = pendingCompletionKeys + entryKey
                pendingCompletionJobs[entryKey] = animScope.launch {
                    delay(1500L)
                    exitingKeys = exitingKeys + entryKey
                    delay(220L)
                    pendingCompletionKeys = pendingCompletionKeys - entryKey
                    exitingKeys = exitingKeys - entryKey
                    pendingCompletionJobs.remove(entryKey)
                }
            } else {
                pendingCompletionJobs.remove(entryKey)?.cancel()
                pendingCompletionKeys = pendingCompletionKeys - entryKey
                exitingKeys = exitingKeys - entryKey
                updateEntry(
                    listId,
                    if (nextDone) completeReminder(reminder)
                    else reminder.copy(completed = false, completedAt = null),
                )
            }
        }
    }

    fun insertNewReminder(listId: String, reminder: ListReminder) {
        val targetList = latestUserLists.firstOrNull { it.id == listId } ?: return
        val nextReminders = targetList.reminders + reminder
        latestOnChange(targetList.copy(reminders = nextReminders, count = nextReminders.count { !it.completed }))
        if (ReminderAlarmScheduler.scheduleReminder(context, reminder, targetList.id)) {
            onReminderScheduled(reminder, null)
        }
    }

    if (false) {
        GlasmioBottomSearchBar(
            visible = searchOpen,
            query = searchQueryValue,
            onQueryChange = { searchQueryValue = it },
            onDismiss = {
                searchOpen = false
                searchQueryValue = androidx.compose.ui.text.input.TextFieldValue()
            },
        )
    }

    @Composable
    fun SmartInlineComposerCard(composer: SmartInlineComposerState) {
        val targetList = defaultTargetList ?: return
        var titleText by remember(composer.key) { mutableStateOf("") }
        var notesText by remember(composer.key) { mutableStateOf("") }
        var dateEnabled by remember(composer.key) { mutableStateOf(true) }
        var dateValue by remember(composer.key) { mutableStateOf(composer.date) }
        var timeEnabled by remember(composer.key) { mutableStateOf(composer.timeEnabled) }
        var timeValue by remember(composer.key) { mutableStateOf(composer.time) }
        var urgent by remember(composer.key) { mutableStateOf(false) }
        var repeatPreset by remember(composer.key) { mutableStateOf<RepeatPreset?>(null) }
        var tags by remember(composer.key) { mutableStateOf<List<String>>(emptyList()) }
        var locationEnabled by remember(composer.key) { mutableStateOf(false) }
        var locationName by remember(composer.key) { mutableStateOf("") }
        var flagged by remember(composer.key) { mutableStateOf(false) }
        var activeComposerMenu by remember(composer.key) { mutableStateOf<InlineQuickMenuType?>(null) }
        var composerTagEditorOpen by remember(composer.key) { mutableStateOf(false) }
                        val activeComposerMenuAnchors = remember { InlineQuickMenuType.entries.associateWith { io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState() } }
        DisposableEffect(activeComposerMenu != null || composerTagEditorOpen) {
            val isOpen = activeComposerMenu != null || composerTagEditorOpen
            if (isOpen) quickMenuOpenCount++
            onDispose { if (isOpen) quickMenuOpenCount = (quickMenuOpenCount - 1).coerceAtLeast(0) }
        }
        val focusRequester = remember(composer.key) { FocusRequester() }

        LaunchedEffect(composer.key) {
            focusRequester.requestFocus()
        }

        fun buildDraftReminder(): ListReminder {
            val effectiveTime = if (timeEnabled) timeValue else LocalTime.of(23, 59)
            val dueAt = if (dateEnabled) ZonedDateTime.of(dateValue, effectiveTime, systemZone).toInstant().toEpochMilli() else null
            return ListReminder(
                title = titleText.trim(),
                notes = notesText,
                dueAt = dueAt,
                dateEnabled = dateEnabled,
                timeEnabled = timeEnabled,
                timeZoneId = if (timeEnabled) systemZone.id else null,
                urgent = timeEnabled && urgent,
                repeatRule = repeatPreset?.let { ReminderRepeatRule(preset = it) },
                flagged = flagged,
                tags = tags,
                locationEnabled = locationEnabled,
                locationPreset = if (locationEnabled) quickLocationPreset(locationName) else ReminderLocationPreset.None,
                locationName = if (locationEnabled) locationName.ifBlank { locationDefaultTitle(ReminderLocationPreset.Current, isZh) } else "",
            )
        }

        fun commitOrDismiss(): ListReminder? {
            val created = if (titleText.isNotBlank()) {
                val reminder = buildDraftReminder()
                insertNewReminder(targetList.id, reminder)
                reminder
            } else {
                null
            }
            activeComposer = null
            focusManager.clearFocus()
            return created
        }

        var composerExiting by remember(composer.key) { mutableStateOf(false) }
        val entryDoneCount = remember(composer.key) { inlineDoneRequest }
        val entryImeHideCount = remember(composer.key) { imeHideCollapseRequest }
        LaunchedEffect(inlineDoneRequest, imeHideCollapseRequest) {
            if ((inlineDoneRequest > entryDoneCount || imeHideCollapseRequest > entryImeHideCount) &&
                activeComposer?.key == composer.key
            ) {
                if (!composerExiting) {
                    composerExiting = true
                    animScope.launch {
                        delay(220L)
                        if (activeComposer?.key == composer.key) commitOrDismiss()
                    }
                }
            }
        }

        val dateLabel = formatInlineDateChip(composer.date, today = today, locale = locale)
        val timeLabel = if (timeEnabled) formatTimeSubtitle(timeValue, is24Hour = is24Hour, locale = locale) else null

        AnimatedInlineExpandCard(animKey = composer.key, exiting = composerExiting) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReminderCircle(
                    checked = false,
                    accent = targetList.color,
                    secondary = colors.secondaryContent,
                    dotted = true,
                    modifier = Modifier.padding(horizontal = 9.dp),
                )
                BasicTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    textStyle = TextStyle(color = colors.content, fontSize = 17.sp),
                    cursorBrush = SolidColor(Color(0xFFD07252)),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = {
                        if (titleText.isNotBlank()) {
                            val reminder = buildDraftReminder()
                            insertNewReminder(targetList.id, reminder)
                            titleText = ""
                            notesText = ""
                            flagged = false
                            tags = emptyList()
                            urgent = false
                            repeatPreset = null
                            locationEnabled = false
                            locationName = ""
                        }
                    }),
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable(interactionSource = null, indication = null) {
                            val draft = buildDraftReminder()
                            activeComposer = null
                            focusManager.clearFocus()
                            onEditReminder(targetList.id, draft, true)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ReminderInfoCircleIcon(tint = colors.content, size = 20.dp)
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 44.dp)) {
                Box(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    if (notesText.isEmpty()) {
                        Text(
                            text = stringResource(R.string.hint_add_note),
                            color = colors.secondaryContent,
                            fontSize = 14.sp,
                        )
                    }
                    BasicTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = colors.secondaryContent, fontSize = 14.sp),
                        cursorBrush = SolidColor(Color(0xFFD07252)),
                    )
                }

                Text(
                    text = targetList.name,
                    color = colors.secondaryContent,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )

                }
                ReminderInlineActionBar(
 menuAnchors = activeComposerMenuAnchors,
                    dateEnabled = dateEnabled,
                    dateLabel = if (dateEnabled) formatInlineDateChip(dateValue, today = today, locale = locale) else null,
                    timeEnabled = timeEnabled,
                    timeLabel = timeLabel,
                    urgent = urgent,
                    repeatLabel = repeatPreset?.let { repeatPresetLabel(it, isZh) },
                    locationEnabled = locationEnabled,
                    hasTags = tags.isNotEmpty(),
                    flagged = flagged,
                    onDateClick = { activeComposerMenu = InlineQuickMenuType.Date },
                    onTimeClick = { activeComposerMenu = InlineQuickMenuType.Time },
                    onUrgentClick = { activeComposerMenu = InlineQuickMenuType.Urgent },
                    onRepeatClick = { activeComposerMenu = InlineQuickMenuType.Repeat },
                    onLocationClick = { activeComposerMenu = InlineQuickMenuType.Location },
                    onTagsClick = { activeComposerMenu = InlineQuickMenuType.Tags },
                    onFlagClick = { flagged = !flagged },
                    onImageClick = { activeComposerMenu = InlineQuickMenuType.Photo },
                )
                ReminderInlineQuickMenu(
 menuAnchors = activeComposerMenuAnchors,
                    menuType = activeComposerMenu,
                    onDismiss = { activeComposerMenu = null },
                    dateEnabled = dateEnabled,
                    timeEnabled = timeEnabled,
                    urgent = urgent,
                    repeatPreset = repeatPreset,
                    locationEnabled = locationEnabled,
                    locationName = locationName,
                    existingTags = allAvailableTags,
                    selectedTags = tags,
                    onSelectDate = { d ->
                        if (d == null) { dateEnabled = false; timeEnabled = false; urgent = false }
                        else { dateValue = d; dateEnabled = true }
                    },
                    onOpenCustomDate = {
                        val draft = buildDraftReminder()
                        activeComposer = null
                        focusManager.clearFocus()
                        onEditReminder(targetList.id, draft, true)
                    },
                    onSelectTime = { t ->
                        if (t == null) { timeEnabled = false; urgent = false }
                        else { timeValue = t; timeEnabled = true; dateEnabled = true }
                    },
                    onOpenCustomTime = {
                        val draft = buildDraftReminder()
                        activeComposer = null
                        focusManager.clearFocus()
                        onEditReminder(targetList.id, draft, true)
                    },
                    onToggleUrgent = { u ->
                        if (u && (!dateEnabled || !timeEnabled)) {
                            val targetDay = if (dateEnabled) dateValue else LocalDate.now()
                            val next = nextWholeHourOnDay(targetDay)
                            dateValue = next.toLocalDate()
                            timeValue = next.toLocalTime()
                            dateEnabled = true
                            timeEnabled = true
                        }
                        urgent = u
                    },
                    onSelectRepeat = { p -> repeatPreset = p },
                    onOpenCustomRepeat = {
                        val draft = buildDraftReminder()
                        activeComposer = null
                        focusManager.clearFocus()
                        onEditReminder(targetList.id, draft, true)
                    },
                    onSelectLocation = { loc ->
                        if (loc == null) { locationEnabled = false; locationName = "" }
                        else { locationEnabled = true; locationName = loc }
                    },
                    onOpenCustomLocation = {
                        val draft = buildDraftReminder()
                        activeComposer = null
                        focusManager.clearFocus()
                        onEditReminder(targetList.id, draft, true)
                    },
                    onToggleTag = { tag ->
                        tags = if (tag in tags) tags - tag else tags + tag
                    },
                    onSetTags = { tags = it },
                    onOpenAddTag = {
                        val draft = buildDraftReminder()
                        activeComposer = null
                        focusManager.clearFocus()
                        onEditReminder(targetList.id, draft, true)
                    },
                    onChoosePhoto = {
                        val saved = if (titleText.isNotBlank()) commitOrDismiss() else null
                        if (saved != null) {
                            imageTarget = targetList.id to saved.id
                            inlinePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    },
                    onTakePhoto = {
                        val saved = if (titleText.isNotBlank()) commitOrDismiss() else null
                        if (saved != null) {
                            imageTarget = targetList.id to saved.id
                            inlineCameraLauncher.launch(null)
                        }
                    },
                    onTagEditorVisibleChange = { composerTagEditorOpen = it },
                )
            }
        }
    }

    fun smartGroupStart(index: Int, rows: List<SmartListEntry>) =
        index == 0 || rows[index - 1].compositeKey !in selected
    fun smartGroupEnd(index: Int, rows: List<SmartListEntry>) =
        index == rows.lastIndex || rows[index + 1].compositeKey !in selected

    @Composable
    fun SmartReminderRow(
        entry: SmartListEntry,
        isCompletedScreen: Boolean,
        hideDateWhenScheduledToday: Boolean = false,
        indentParentId: String? = null,
        startsGroup: Boolean = true,
        endsGroup: Boolean = true,
    ) {
        val list = entry.list
        val r = entry.reminder
        val rowKey = entry.compositeKey
        val isInlineEditing = activeInlineKey == rowKey
        val showInlineSubtasks = smartList.id == "all"
                        var subtasksExpanded by remember(r.id) { mutableStateOf(true) }
        var knownSubtaskIds by remember(r.id) { mutableStateOf(r.subtasks.map { it.id }.toSet()) }
        LaunchedEffect(r.subtasks) {
            val ids = r.subtasks.map { it.id }.toSet()
            if ((ids - knownSubtaskIds).isNotEmpty()) subtasksExpanded = true
            knownSubtaskIds = ids
        }
        var rowEditTitle by remember(rowKey, isInlineEditing) { mutableStateOf(r.title) }
        var rowEditNotes by remember(rowKey, isInlineEditing) { mutableStateOf(r.notes) }

        fun commitRowInline(): ListReminder {
            val cleanTitle = rowEditTitle.trim().ifEmpty { r.title }
            val updated = r.copy(title = cleanTitle, notes = rowEditNotes)
            if (pendingSmartEntry?.reminder?.id == r.id) {
                val targetList = latestUserLists.firstOrNull { it.id == list.id }
                if (targetList != null && cleanTitle.isNotBlank()) {
                    val reminders = targetList.reminders.toMutableList()
                    val index = reminders.indexOfFirst { it.id == pendingSmartAfterId }.let { if (it < 0) reminders.size else it + 1 }
                    reminders.add(index, updated)
                    latestOnChange(targetList.copy(reminders = reminders, count = reminders.count { !it.completed }))
                    if (updated.dateEnabled && updated.dueAt != null) ReminderAlarmScheduler.scheduleReminder(context, updated, list.id)
                }
                pendingSmartEntry = null
                pendingSmartAfterId = null
            } else if (updated != r) updateEntry(list.id, updated)
            return updated
        }

        val completedTimestamp = remember(r.completed, r.completedAt, r.createdAt, isZh, is24Hour) {
            if (r.completed) {
                val ts = r.completedAt ?: r.createdAt
                formatCompletedTimestamp(ts, completedPrefix, is24Hour = is24Hour, locale = locale)
            } else null
        }

        var insertionVisible by remember(rowKey) { mutableStateOf(pendingSmartEntry?.reminder?.id != r.id) }
        LaunchedEffect(rowKey) { insertionVisible = true }
        AnimatedVisibility(
            visible = insertionVisible && rowKey !in exitingKeys,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(tween(240), shrinkTowards = Alignment.Top) + fadeOut(tween(180)),
        ) {
        val isRowSelected = selecting && rowKey in selected
        val selectedRowColor = if (colors.isDark) Color(0xFF353535) else Color(0xFFC7C7CC)
        val topCorner by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (isRowSelected && !startsGroup) 0.dp else 12.dp,
            animationSpec = tween(180),
            label = "smartRowTopCorner",
        )
        val bottomCorner by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (isRowSelected && !endsGroup) 0.dp else 12.dp,
            animationSpec = tween(180),
            label = "smartRowBottomCorner",
        )
        val rowShape = androidx.compose.foundation.shape.RoundedCornerShape(
            topStart = topCorner,
            topEnd = topCorner,
            bottomStart = bottomCorner,
            bottomEnd = bottomCorner,
        )
        fun toggleRowSelection() {
            val nextSelected = rowKey !in selected
            selected = if (nextSelected) selected + rowKey else selected - rowKey
            if (showInlineSubtasks) {
                val subIds = r.subtasks.map { it.id }.toSet()
                if (subIds.isNotEmpty()) {
                    selection.selectedSubtasks = if (nextSelected) selection.selectedSubtasks + subIds else selection.selectedSubtasks - subIds
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = if (selecting) reminderRowInset else 0.dp)
                .then(
                    if (isRowSelected) {
                        Modifier
                            .cardClip(rowShape)
                            .background(selectedRowColor)
                    } else {
                        Modifier
                    }
                ),
        ) {
        val indentAction = indentParentId?.let { parentId ->
            {
                val current = latestUserLists.firstOrNull { it.id == list.id }
                if (current != null) {
                    val next = indentReminderIntoParent(current.reminders, r.id, parentId)
                    latestOnChange(current.copy(reminders = next, count = next.count { !it.completed }))
                }
            }
        }
        val isFlaggedScreen = smartList.id == "flagged"
        val rightActionsForRow: List<ReminderRightSwipeAction> = when {
            smartList.id == "today" || smartList.id == "scheduled" -> {
                fun rescheduleTo(date: LocalDate) {
                    val zone = r.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
                    val existingZoned = r.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone) }
                    val existingTime = existingZoned?.toLocalTime()
                    val oldDate = existingZoned?.toLocalDate()
                    val zdt = if (r.timeEnabled && existingTime != null) date.atTime(existingTime).atZone(zone) else date.atStartOfDay(zone)
                    val updated = r.copy(dateEnabled = true, dueAt = zdt.toInstant().toEpochMilli())
                    val willAnimateExit = (smartList.id == "today" && date != today) ||
                        ((smartList.id == "scheduled") && date != oldDate)
                    if (willAnimateExit) {
                        exitingKeys = exitingKeys + rowKey
                        animScope.launch {
                            delay(240L)
                            updateEntry(list.id, updated)
                            if (!updated.completed) ReminderAlarmScheduler.scheduleReminder(context, updated, list.id)
                            exitingKeys = exitingKeys - rowKey
                        }
                    } else {
                        updateEntry(list.id, updated)
                        if (!updated.completed) ReminderAlarmScheduler.scheduleReminder(context, updated, list.id)
                    }
                }
                val tomorrowDate = today.plusDays(1)
                val weekendDate = if (today.dayOfWeek == java.time.DayOfWeek.SATURDAY || today.dayOfWeek == java.time.DayOfWeek.SUNDAY) {
                    today.with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.SATURDAY))
                } else {
                    today.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SATURDAY))
                }
                listOf(
                    ReminderRightSwipeAction(stringResource(R.string.copy_smart_list_detail_content_tomorrow), Color(0xFF2855A5)) { rescheduleTo(tomorrowDate) },
                    ReminderRightSwipeAction(androidx.compose.ui.res.stringResource(R.string.copy_smart_list_detail_content_this_weekend), Color(0xFF5CA4FA)) { rescheduleTo(weekendDate) },
                    ReminderRightSwipeAction(androidx.compose.ui.res.stringResource(R.string.copy_smart_list_detail_content_date_time), if (colors.isDark) Color(0xFF636366) else Color(0xFFAEAEB2)) {
                        dateTimeEntry = entry
                    },
                )
            }
            smartList.id == "completed" -> listOf(
                ReminderRightSwipeAction(androidx.compose.ui.res.stringResource(R.string.copy_smart_list_detail_content_date_time), if (colors.isDark) Color(0xFF636366) else Color(0xFFAEAEB2)) {
                    dateTimeEntry = entry
                },
            )
            else -> emptyList()
        }
        ReminderRowInteractions(
            id = rowKey, enabled = !selecting && !isInlineEditing,
            modifier = Modifier.padding(horizontal = if (selecting || isInlineEditing) 0.dp else reminderRowInset),
            flagged = r.flagged, completed = r.completed,
            reminder = r, availableTags = allAvailableTags, sections = list.sections,
            onUpdate = { updateEntry(list.id, it) },
            onDetails = { onEditReminder(list.id, r, true) },
            onFlag = { updateEntry(list.id, r.copy(flagged = !r.flagged)) },
            onDelete = { if (isCompletedScreen) deleteEntryWithAnimation(entry) else pendingDeleteEntry = entry },
            onComplete = { toggleCompleted(rowKey, list.id, r, isCompletedScreen) },
            onIndent = if (isFlaggedScreen || rightActionsForRow.isNotEmpty()) null else indentAction,
            rightActions = rightActionsForRow,
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.Top,
        ) {
            androidx.compose.animation.AnimatedContent(
                targetState = isInlineEditing,
                modifier = Modifier.fillMaxWidth(),
                transitionSpec = { (fadeIn() togetherWith fadeOut()).using(SizeTransform(clip = false)) },
                label = "reminderEditTransition",
            ) { editing ->
                        if (editing) {
                val editFocus = remember(rowKey) { FocusRequester() }
                val entryDoneCount = remember(rowKey, isInlineEditing) { inlineDoneRequest }
                val entryImeHideCount = remember(rowKey, isInlineEditing) { imeHideCollapseRequest }
                LaunchedEffect(rowKey) { editFocus.requestFocus() }
                LaunchedEffect(inlineDoneRequest, imeHideCollapseRequest) {
                    if (inlineDoneRequest > entryDoneCount || imeHideCollapseRequest > entryImeHideCount) {
                        commitRowInline()
                        focusManager.clearFocus(force = true)
                        activeInlineKey = null
                    }
                }
                val zone = r.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
                val zoned = r.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone) }
                val dateChip = if (r.dateEnabled && zoned != null) {
                    formatInlineDateChip(zoned.toLocalDate(), today = today, locale = locale)
                } else null
                val timeChip = if (r.timeEnabled && zoned != null) {
                    formatTimeSubtitle(zoned.toLocalTime(), is24Hour = is24Hour, locale = locale)
                } else null
                val repeatChip = r.repeatRule?.takeIf { it.isActive }?.let { rule ->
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

                AnimatedInlineExpandCard(
                    animKey = rowKey,
                    exiting = false,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ReminderCircle(
                            checked = if (selecting) (rowKey in selected) else (r.completed && rowKey !in pendingUncomplete),
                            accent = if (selecting) Color(0xFFD07252) else if (isCompletedScreen) colors.secondaryContent else list.color,
                            secondary = colors.secondaryContent,
                            modifier = Modifier
                                .graphicsLayer {
                                    translationX = if (selecting) (1f - selectionEntry) * -28.dp.toPx() else 0f
                                    alpha = if (selecting) selectionEntry else 1f
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (showSelectionChrome) {
                                        selected = if (rowKey in selected) selected - rowKey else selected + rowKey
                                    } else {
                                        val saved = commitRowInline()
                                        toggleCompleted(rowKey, list.id, saved, isCompletedScreen)
                                    }
                                }
                                .padding(horizontal = 9.dp),
                        )
                        if (r.priority > 0) {
                            Text(
                                text = "!".repeat(r.priority) + " ",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (r.completed) colors.secondaryContent else list.color,
                            )
                        }
                        BasicTextField(
                            value = rowEditTitle,
                            onValueChange = { rowEditTitle = it },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(editFocus),
                            textStyle = TextStyle(
                                color = if (isCompletedScreen && r.completed) colors.secondaryContent else colors.content,
                                fontSize = 17.sp,
                            ),
                            cursorBrush = SolidColor(Color(0xFFD07252)),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(
                                onNext = {
                                    val saved = commitRowInline()
                                    if (saved.title.isNotBlank()) {
                                        val next = ListReminder(title = "", sectionId = saved.sectionId,
                                            dueAt = saved.dueAt, dateEnabled = saved.dateEnabled,
                                            timeEnabled = saved.timeEnabled, timeZoneId = saved.timeZoneId)
                                        pendingSmartAfterId = saved.id
                                        pendingSmartEntry = SmartListEntry(list, next)
                                        activeInlineKey = list.id + ":" + next.id
                                    }
                                },
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(interactionSource = null, indication = null) {
                                    val saved = commitRowInline()
                                    activeInlineKey = null
                                    focusManager.clearFocus()
                                    onEditReminder(list.id, saved, true)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            ReminderInfoCircleIcon(tint = colors.content, size = 20.dp)
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 44.dp)) {
                        Box(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                            if (rowEditNotes.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.hint_add_note),
                                    color = colors.secondaryContent,
                                    fontSize = 14.sp,
                                )
                            }
                            BasicTextField(
                                value = rowEditNotes,
                                onValueChange = { rowEditNotes = it },
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = TextStyle(color = colors.secondaryContent, fontSize = 14.sp),
                                cursorBrush = SolidColor(Color(0xFFD07252)),
                            )
                        }

                        Text(
                            text = list.name,
                            color = colors.secondaryContent,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 3.dp),
                        )

                        if (completedTimestamp != null) {
                            Text(
                                text = completedTimestamp,
                                color = colors.secondaryContent,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }

                        ReminderContextChips(r, showLocation = false)
                        val resolvedLinks = remember(r.url, r.webLinks) { resolveWebLinks(r.url, r.webLinks) }
                        if (resolvedLinks.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            ReminderWebLinksPillRow(links = resolvedLinks)
                        }
                        ReminderImageStrip(r.imageUris)

                }
                        var smartRowQuickMenu by remember(rowKey) { mutableStateOf<InlineQuickMenuType?>(null) }
                        var smartRowTagEditorOpen by remember(rowKey) { mutableStateOf(false) }
                        val smartRowQuickMenuAnchors = remember { InlineQuickMenuType.entries.associateWith { io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState() } }
                    DisposableEffect(smartRowQuickMenu != null || smartRowTagEditorOpen) {
                        val isOpen = smartRowQuickMenu != null || smartRowTagEditorOpen
                        if (isOpen) quickMenuOpenCount++
                        onDispose { if (isOpen) quickMenuOpenCount = (quickMenuOpenCount - 1).coerceAtLeast(0) }
                    }
                        ReminderInlineActionBar(
 menuAnchors = smartRowQuickMenuAnchors,
                            dateEnabled = r.dateEnabled,
                            dateLabel = dateChip,
                            timeEnabled = r.timeEnabled,
                            timeLabel = timeChip,
                            urgent = r.urgent,
                            repeatLabel = repeatChip,
                            locationEnabled = r.locationEnabled,
                            hasTags = r.tags.isNotEmpty(),
                            flagged = r.flagged,
                            onDateClick = { smartRowQuickMenu = InlineQuickMenuType.Date },
                            onTimeClick = { smartRowQuickMenu = InlineQuickMenuType.Time },
                            onUrgentClick = { smartRowQuickMenu = InlineQuickMenuType.Urgent },
                            onRepeatClick = { smartRowQuickMenu = InlineQuickMenuType.Repeat },
                            onLocationClick = { smartRowQuickMenu = InlineQuickMenuType.Location },
                            onTagsClick = { smartRowQuickMenu = InlineQuickMenuType.Tags },
                            onFlagClick = {
                                val saved = commitRowInline()
                                updateEntry(list.id, saved.copy(flagged = !saved.flagged))
                            },
                            onImageClick = { smartRowQuickMenu = InlineQuickMenuType.Photo },
                        )
                        ReminderInlineQuickMenu(
 menuAnchors = smartRowQuickMenuAnchors,
                            menuType = smartRowQuickMenu,
                            onDismiss = { smartRowQuickMenu = null },
                            dateEnabled = r.dateEnabled,
                            timeEnabled = r.timeEnabled,
                            urgent = r.urgent,
                            repeatPreset = r.repeatRule?.preset,
                            locationEnabled = r.locationEnabled,
                            locationName = r.locationName,
                            existingTags = allAvailableTags,
                            selectedTags = r.tags,
                            onSelectDate = { date ->
                                val saved = commitRowInline()
                                updateEntry(list.id, if (date == null) reminderWithDateCleared(saved) else reminderWithDueDay(saved, date, zone))
                            },
                            onOpenCustomDate = {
                                val saved = commitRowInline()
                                activeInlineKey = null
                                focusManager.clearFocus()
                                onEditReminder(list.id, saved, true)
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
                                updateEntry(list.id, updated)
                            },
                            onOpenCustomTime = {
                                val saved = commitRowInline()
                                activeInlineKey = null
                                focusManager.clearFocus()
                                onEditReminder(list.id, saved, true)
                            },
                            onToggleUrgent = { nextUrgent ->
                                val saved = commitRowInline()
                                updateEntry(list.id, reminderWithUrgent(saved, nextUrgent, zone))
                            },
                            onSelectRepeat = { preset ->
                                val saved = commitRowInline()
                                updateEntry(
                                    list.id,
                                    saved.copy(
                                        dateEnabled = if (preset != null) true else saved.dateEnabled,
                                        dueAt = if (preset != null && saved.dueAt == null) System.currentTimeMillis() else saved.dueAt,
                                        repeatRule = preset?.let { p -> (saved.repeatRule ?: ReminderRepeatRule()).copy(preset = p) },
                                    ),
                                )
                            },
                            onOpenCustomRepeat = {
                                val saved = commitRowInline()
                                activeInlineKey = null
                                focusManager.clearFocus()
                                onEditReminder(list.id, saved, true)
                            },
                            onSelectLocation = { locName ->
                                val saved = commitRowInline()
                                val updated = if (locName == null) {
                                    saved.copy(locationEnabled = false, locationPreset = ReminderLocationPreset.None, locationName = "")
                                } else {
                                    saved.copy(locationEnabled = true, locationPreset = quickLocationPreset(locName), locationName = locName)
                                }
                                updateEntry(list.id, updated)
                            },
                            onOpenCustomLocation = {
                                val saved = commitRowInline()
                                activeInlineKey = null
                                focusManager.clearFocus()
                                onEditReminder(list.id, saved, true)
                            },
                            onToggleTag = { tag ->
                                val saved = commitRowInline()
                                val nextTags = if (tag in saved.tags) saved.tags - tag else saved.tags + tag
                                updateEntry(list.id, saved.copy(tags = nextTags))
                            },
                            onSetTags = { nextTags ->
                                val saved = commitRowInline()
                                updateEntry(list.id, saved.copy(tags = nextTags))
                            },
                            onOpenAddTag = {
                                val saved = commitRowInline()
                                activeInlineKey = null
                                focusManager.clearFocus()
                                onEditReminder(list.id, saved, true)
                            },
                            onChoosePhoto = {
                                commitRowInline()
                                imageTarget = list.id to r.id
                                inlinePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onTakePhoto = {
                                commitRowInline()
                                imageTarget = list.id to r.id
                                inlineCameraLauncher.launch(null)
                            },
                            onTagEditorVisibleChange = { smartRowTagEditorOpen = it },
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = selecting, interactionSource = null, indication = null) {
                            toggleRowSelection()
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    // A subtask outdented from the context menu starts at its old indent and springs left.
                    val levelIndent = remember(r.id) {
                        androidx.compose.animation.core.Animatable(ReminderIndentTransitions.take(r.id) ?: 0f)
                    }
                    LaunchedEffect(r.id) {
                        if (levelIndent.value != 0f) {
                            levelIndent.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 380f))
                        }
                    }
                    AnimatedIndentSpacer { levelIndent.value }
                    Box(
                        Modifier
                            .width(34.dp)
                            .height(26.dp)
                            .graphicsLayer {
                                translationX = if (showSelectionChrome) (1f - selectionEntry) * -28.dp.toPx() else 0f
                                alpha = if (showSelectionChrome) selectionEntry else 1f
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        SelectableReminderCircle(
                            selecting = selecting,
                            selected = isRowSelected,
                            checked = r.completed && rowKey !in pendingUncomplete,
                            accent = if (isCompletedScreen) colors.secondaryContent else list.color,
                            secondary = colors.secondaryContent,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (showSelectionChrome) {
                                        toggleRowSelection()
                                    } else {
                                        toggleCompleted(rowKey, list.id, r, isCompletedScreen)
                                    }
                                }
                                .padding(horizontal = 9.dp),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (selecting) {
                                    toggleRowSelection()
                                } else {
                                    activeComposer = null
                                    activeInlineKey = rowKey
                                }
                            }
                            .padding(top = 2.dp, end = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {

                        Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (r.priority > 0) {
                                    CalendarText(
                                        text = "!".repeat(r.priority) + " ",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (r.completed) colors.secondaryContent else list.color,
                                    )
                                }
                                CalendarText(
                                    text = r.title,
                                    fontSize = 17.sp,
                                    color = if (r.completed) colors.secondaryContent else colors.content,
                                )
                            }
                            if (r.flagged && !isCompletedScreen) {
                                Spacer(Modifier.width(8.dp))
                                ReminderFlagFillIcon(
                                    tint = if (r.completed) colors.secondaryContent else Color(0xFFFF9500),
                                    size = 18.dp,
                                )
                            }
                            AnimatedSubtaskExpandButton(r.id, showInlineSubtasks && r.subtasks.isNotEmpty(), subtasksExpanded) { subtasksExpanded = !subtasksExpanded }
                        }
                        if (r.notes.isNotBlank()) {
                            CalendarText(
                                text = r.notes,
                                color = colors.secondaryContent,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                        ReminderMetadataDisplay(
                            reminder = r,
                            done = r.completed,
                            showUrlChip = true,
                            listName = list.name,
                            completedLine = completedTimestamp,
                            hideDateWhenScheduledToday = hideDateWhenScheduledToday,
                            subtaskCount = if (!showInlineSubtasks) r.subtasks.size else 0,
                            onSubtasksClick = if (!showInlineSubtasks && !selecting) {
                                { onOpenSubtaskList(list) }
                            } else {
                                null
                            },
                        )
                    }
                    if (showSelectionChrome) {
                        Box(
                            Modifier
                                .width(40.dp)
                                .height(26.dp)
                                .graphicsLayer {
                                    translationX = (1f - selectionEntry) * 28.dp.toPx()
                                    alpha = selectionEntry
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon("line.3.horizontal", null, tint = colors.secondaryContent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
                        }
        }
        }
        if (showInlineSubtasks) {
        InlineSubtaskRows(
            parent = r,
            list = list,
            allLists = userLists,
            expanded = subtasksExpanded,
            startIndent = 34.dp,
            availableTags = allAvailableTags,
            selecting = selecting,
            selectedSubtaskIds = selection.selectedSubtasks,
            onToggleSubtaskSelect = { subId ->
                selection.selectedSubtasks = if (subId in selection.selectedSubtasks) {
                    selection.selectedSubtasks - subId
                } else {
                    selection.selectedSubtasks + subId
                }
            },
            onOutdent = { sub ->
                val current = latestUserLists.firstOrNull { it.id == list.id } ?: return@InlineSubtaskRows
                val next = outdentSubtaskToReminder(current.reminders, r.id, sub)
                latestOnChange(current.copy(reminders = next, count = next.count { !it.completed }))
            },
            onMoveToRecentlyDeleted = onMoveToRecentlyDeleted,
            onUpdate = { next ->
                val current = latestUserLists.firstOrNull { it.id == list.id }?.reminders?.firstOrNull { it.id == r.id }
                if (current != null) updateEntry(list.id, current.copy(subtasks = next))
            },
        )
        }
        }
        }
    }

    @Composable
    fun QuickAddCircleRow(sectionKey: String? = null, onClick: () -> Unit) {
        Row(
            modifier = Modifier
                .padding(horizontal = reminderRowInset)
                .smartSectionFooterShift(sectionKey)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                )
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReminderCircle(
                checked = false,
                accent = colors.secondaryContent,
                secondary = colors.secondaryContent,
                dotted = true,
                modifier = Modifier.padding(end = 9.dp),
            )
        }
    }

    @Composable
    fun SectionDivider(sectionKey: String? = null) {
        if (LocalReminderPixel.current != null) {
            PixelDottedRule(separatorColor, Modifier.padding(horizontal = reminderRowInset).smartSectionFooterShift(sectionKey))
            return
        }
        Box(
            modifier = Modifier
                .padding(horizontal = reminderRowInset)
                .smartSectionFooterShift(sectionKey)
                .fillMaxWidth()
                .height(0.5.dp)
                .background(separatorColor.copy(alpha = 0.65f)),
        )
    }

    @Composable
    fun CompletedBar() {
        if (smartList.id != "completed" && smartList.id != "today") {
        fun matchesCompletedCandidate(listId: String, rem: ListReminder): Boolean {
            val activeRem = rem.copy(completed = false)
            return if (customFilters != null) {
                smartListMatchesFilters(customFilters, activeRem, sourceListId = listId)
            } else {
                smartListMatches(smartList.id, activeRem)
            }
        }
        val matchingCompletedCount = remember(userLists.toList(), smartList.id, customFilters) {
            userLists.filter { !it.isGroup && it.listType != UserListType.SmartList }.sumOf { list ->
                list.reminders.count { it.completed && matchesCompletedCandidate(list.id, it) }
            }
        }
        var clearStep by remember(smartList.id) { mutableIntStateOf(0) }
        val clearAnchor = rememberGlasmioMenuAnchorState()
        AnimatedVisibility(
            visible = showCompleted || pendingCompletionKeys.isNotEmpty(),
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
                            text = stringResource(
                                if (matchingCompletedCount > 0) R.string.copy_completed_count_summary_with_separator else R.string.copy_completed_count_summary,
                                matchingCompletedCount,
                            ),
                            color = colors.secondaryContent,
                            fontSize = 15.sp,
                        )
                        if (matchingCompletedCount > 0) Box {
                            Text(
                                text = stringResource(R.string.action_clear),
                                color = if (selecting) colors.secondaryContent.copy(alpha = .5f) else Color(0xFFD07252),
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
                                    if (clearStep == 1) stringResource(R.string.copy_smart_list_detail_content_clear_completed_reminders)
                                    else if (matchingCompletedCount == 1) stringResource(R.string.copy_smart_list_detail_content_one_completed_reminder_will_be_deleted)
                                    else androidx.compose.ui.res.stringResource(R.string.copy_smart_list_detail_content_completed_reminders_will_be_deleted, "${matchingCompletedCount}"),
                                    color = colors.content,
                                    fontSize = 14.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                                Box(
                                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).height(42.dp)
                                        .swipeActionSurface(colors.secondaryContent.copy(alpha = .2f), CircleShape)
                                        .clickable(interactionSource = null, indication = null) {
                                            if (clearStep == 1) clearStep = 2 else {
                                                latestUserLists.filter { !it.isGroup && it.listType != UserListType.SmartList }.forEach { list ->
                                                    val removed = list.reminders.filter {
                                                        it.completed && matchesCompletedCandidate(list.id, it)
                                                    }
                                                    val kept = list.reminders.filterNot {
                                                        it.completed && matchesCompletedCandidate(list.id, it)
                                                    }
                                                    if (removed.isNotEmpty()) {
                                                        onMoveToRecentlyDeleted(removed.map { list.id to it })
                                                        latestOnChange(list.copy(reminders = kept, count = kept.count { !it.completed }))
                                                    }
                                                }
                                                close()
                                                clearStep = 0
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (clearStep == 1) stringResource(R.string.copy_smart_list_detail_content_all_completed) else stringResource(R.string.copy_smart_list_detail_content_delete_reminder_5713bdb51a),
                                        color = if (clearStep == 1) colors.content else colors.destructive,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = androidx.compose.ui.res.stringResource(if (showCompleted) R.string.copy_smart_list_detail_content_hide else R.string.copy_smart_list_detail_content_show),
                        color = Color(0xFFD07252),
                        fontSize = 15.sp,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            showCompleted = !showCompleted
                        },
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.separator))
                Spacer(Modifier.height(6.dp))
            }
        }
        }
    }

    if (smartList.id == "scheduled" && renderLazyColumn != null) {
        val allScheduledReminders = remember(rawEntries) { rawEntries.map { it.reminder } }
        val buckets = remember(today, allScheduledReminders) {
            buildScheduledTimelineBuckets(today, allScheduledReminders, systemZone)
        }
        val entriesByDate = remember(rawEntries) {
            rawEntries.sortedBy { it.reminder.dueAt ?: Long.MAX_VALUE }
        }
        val listState = LocalDetailLazyListState.current
        val layoutDirection = LocalLayoutDirection.current
        val bucketEntriesList = remember(buckets, entriesByDate, today, systemZone) {
            buckets.map { bucket ->
                entriesByDate.filter { entry ->
                    val dueDate = entry.reminder.dueLocalDate(systemZone) ?: return@filter false
                    when (bucket) {
                        is ScheduledBucket.DayBucket -> dueDate == bucket.date
                        is ScheduledBucket.RestOfMonthBucket -> {
                            !dueDate.isBefore(bucket.startDate) && !dueDate.isAfter(bucket.endDateInclusive)
                        }
                        is ScheduledBucket.MonthBucket -> {
                            java.time.YearMonth.from(dueDate) == bucket.yearMonth
                        }
                    }
                }
            }
        }
        val itemBucketIndexMap = remember(buckets, bucketEntriesList) {
            buildMap<Any, Int> {
                buckets.forEachIndexed { index, bucket ->
                    put("header:${bucket.key}", index)
                    val rowKeys = uniqueRowKeys(bucketEntriesList[index].map { it.compositeKey })
                    rowKeys.forEach { rowKey ->
                        put("row:${bucket.key}:$rowKey", index)
                    }
                    put("composer:${bucket.key}", index)
                    put("quickadd:${bucket.key}", index)
                    put("divider:${bucket.key}", index)
                }
            }
        }
        var pinnedHeaderHeightPx by remember { mutableIntStateOf(0) }
        val pinnedState by remember(listState, buckets, itemBucketIndexMap) {
            derivedStateOf {
                val visible = listState?.layoutInfo?.visibleItemsInfo ?: return@derivedStateOf (-1 to 0f)
                val topItem = visible.firstOrNull { it.offset + it.size > 0 } ?: return@derivedStateOf (-1 to 0f)
                if (topItem.offset > 0) return@derivedStateOf (-1 to 0f)
                val bIdx = itemBucketIndexMap[topItem.key] ?: return@derivedStateOf (-1 to 0f)
                val nextBucket = buckets.getOrNull(bIdx + 1)
                val nextHeader = nextBucket?.let { nb -> visible.firstOrNull { it.key == "header:${nb.key}" } }
                val pushUp = if (nextHeader != null && pinnedHeaderHeightPx > 0 && nextHeader.offset in 0 until pinnedHeaderHeightPx) {
                    (nextHeader.offset - pinnedHeaderHeightPx).toFloat()
                } else {
                    0f
                }
                bIdx to pushUp
            }
        }

        val firstOverdueKey = remember(buckets) {
            buckets.firstOrNull { it is ScheduledBucket.DayBucket && it.isOverdue }?.key
        }

        fun openBucketComposer(bucket: ScheduledBucket) {
            activeInlineKey = null
            activeComposer = SmartInlineComposerState(
                key = bucket.key,
                date = bucket.defaultDraftDate,
                timeEnabled = false,
                time = LocalTime.of(9, 0),
            )
        }

        @Composable
        fun ScheduledBucketHeader(
            bucket: ScheduledBucket,
            headerColor: Color,
            onClick: () -> Unit,
        ) {
            when (bucket) {
                is ScheduledBucket.DayBucket -> {
                    if (bucket.isToday) {
                        ReminderHeaderText(
                            text = stringResource(R.string.scheduled_today),
                            color = colors.content,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onClick,
                                )
                                .padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
                        )
                    } else {
                        val isFirstOverdue = bucket.isOverdue && bucket.key == firstOverdueKey
                        val headerText = if (bucket.isTomorrow) {
                            buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                    append(stringResource(R.string.scheduled_tomorrow))
                                }
                            }
                        } else {
                            val dow = bucket.date.dayOfWeek.getDisplayName(JavaTimeTextStyle.SHORT, locale)
                            val patternId = if (bucket.date.year == today.year) R.string.reminder_date_month_day else R.string.reminder_date_full
                            val pattern = SharedText.stringForLanguage(patternId, isZh)
                            val dayPart = bucket.date.format(DateTimeFormatter.ofPattern(pattern, locale))
                            buildAnnotatedString {
                                if (isZh) {
                                    withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
                                        append(dayPart)
                                    }
                                    append(" ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append(dow)
                                    }
                                } else {
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append(dow)
                                    }
                                    append(" ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
                                        append(dayPart)
                                    }
                                }
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onClick,
                                )
                                .padding(
                                    start = 4.dp,
                                    top = if (isFirstOverdue) 8.dp else 11.dp,
                                    bottom = if (isFirstOverdue) 6.dp else 11.dp,
                                ),
                        ) {
                            if (isFirstOverdue) {
                                ReminderHeaderText(
                                    text = stringResource(R.string.scheduled_overdue),
                                    color = Color(0xFFFF453A),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                            Text(
                                text = headerText,
                                color = headerColor,
                                fontSize = 15.sp,
                            )
                        }
                    }
                }

                is ScheduledBucket.RestOfMonthBucket -> {
                    val monthName = scheduledMonthName(bucket.month, locale)
                    ReminderHeaderText(
                        text = stringResource(R.string.scheduled_rest_of_month, monthName),
                        color = headerColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onClick,
                            )
                            .padding(start = 4.dp, top = 11.dp, bottom = 11.dp),
                    )
                }

                is ScheduledBucket.MonthBucket -> {
                    val monthLabel = scheduledMonthHeading(bucket.yearMonth, locale)
                    ReminderHeaderText(
                        text = monthLabel,
                        color = headerColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onClick,
                            )
                            .padding(start = 4.dp, top = 11.dp, bottom = 11.dp),
                    )
                }
            }
        }

        var lastPinnedBucket by remember { mutableStateOf<ScheduledBucket?>(null) }
        renderLazyColumn.Render(
            overlay = { contentPadding, pageBackdrop, onPinnedAlphaChange ->
                val (pinnedIdx, pushUpY) = pinnedState
                val isPinned = pinnedIdx >= 0 && pinnedIdx < buckets.size
                if (isPinned) {
                    lastPinnedBucket = buckets[pinnedIdx]
                }
                val pinnedAlpha by animateFloatAsState(
                    targetValue = if (isPinned) 1f else 0f,
                    animationSpec = tween(durationMillis = 180),
                    label = "scheduledPinnedAlpha",
                )
                onPinnedAlphaChange(pinnedAlpha)
                val pinnedBucket = lastPinnedBucket
                if (pinnedBucket != null && pinnedAlpha > 0.005f) {
                    val isComposingPinned = activeComposer?.key == pinnedBucket.key
                    val pinnedHeaderColor = if ((pinnedBucket is ScheduledBucket.DayBucket && pinnedBucket.isToday) || isComposingPinned) {
                        colors.content
                    } else {
                        Color(0xFF8E8E93)
                    }
                    val appearance = LocalGlassAppearance.current
                    val blurBackdropModifier = if (appearance.usesBackdrop) {
                        Modifier.drawPlainBackdrop(
                            backdrop = pageBackdrop,
                            shape = { androidx.compose.ui.graphics.RectangleShape },
                            effects = {
                                progressiveBackdropBlur(
                                    maxRadius = 12.dp.toPx(),
                                    startYFraction = 0f,
                                    endYFraction = 1f,
                                    startIntensity = 1f,
                                    endIntensity = 1f,
                                )
                            },
                            onDrawSurface = {
                                drawRect(pageBackgroundColor.copy(alpha = if (colors.isDark) 0.48f else 0.68f))
                            },
                        )
                    } else {
                        Modifier.background(pageBackgroundColor.copy(alpha = 0.94f))
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = pinnedAlpha
                                translationY = pushUpY
                            }
                            .then(blurBackdropModifier),
                    ) {
                        Spacer(Modifier.height(contentPadding.calculateTopPadding()))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { pinnedHeaderHeightPx = it.height },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = contentPadding.calculateStartPadding(layoutDirection),
                                        end = contentPadding.calculateEndPadding(layoutDirection),
                                    ),
                            ) {
                                ScheduledBucketHeader(
                                    bucket = pinnedBucket,
                                    headerColor = pinnedHeaderColor,
                                    onClick = { openBucketComposer(pinnedBucket) },
                                )
                            }
                            if (LocalReminderPixel.current != null) PixelDottedRule(
                                separatorColor,
                                Modifier.padding(
                                    start = contentPadding.calculateStartPadding(layoutDirection),
                                    end = contentPadding.calculateEndPadding(layoutDirection),
                                ),
                            ) else Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = contentPadding.calculateStartPadding(layoutDirection),
                                        end = contentPadding.calculateEndPadding(layoutDirection),
                                    )
                                    .height(0.5.dp)
                                    .background(separatorColor.copy(alpha = 0.65f)),
                            )
                        }
                    }
                }
            },
        ) {
            item(key = "scheduled-completed-bar") {
                CompletedBar()
            }
            buckets.forEachIndexed { index, bucket ->
                val bucketEntries = bucketEntriesList[index]
                val isComposingHere = activeComposer?.key == bucket.key
                val headerColor = if ((bucket is ScheduledBucket.DayBucket && bucket.isToday) || isComposingHere) {
                    colors.content
                } else {
                    Color(0xFF8E8E93)
                }

                item(key = "header:${bucket.key}") {
                    Box(modifier = Modifier.padding(horizontal = reminderRowInset).smartSectionDragHeader("smart-sec:${bucket.key}")) {
                        ScheduledBucketHeader(
                            bucket = bucket,
                            headerColor = headerColor,
                            onClick = { openBucketComposer(bucket) },
                        )
                    }
                }

                val isTodayBucket = bucket is ScheduledBucket.DayBucket && bucket.isToday
                val isOverdueBucket = bucket is ScheduledBucket.DayBucket && bucket.isOverdue
                val rowKeys = uniqueRowKeys(bucketEntries.map { it.compositeKey })
                itemsIndexed(
                    items = bucketEntries,
                    key = { entryIdx, _ -> "row:${bucket.key}:${rowKeys[entryIdx]}" },
                ) { entryIdx, entry ->
                    SmartReminderRow(
                        entry = entry,
                        isCompletedScreen = false,
                        hideDateWhenScheduledToday = isTodayBucket || isOverdueBucket,
                        startsGroup = smartGroupStart(entryIdx, bucketEntries),
                        endsGroup = smartGroupEnd(entryIdx, bucketEntries),
                    )
                }

                if (isComposingHere) {
                    item(key = "composer:${bucket.key}") {
                        SmartInlineComposerCard(activeComposer!!)
                    }
                } else if (isTodayBucket || bucketEntries.isNotEmpty()) {
                    item(key = "quickadd:${bucket.key}") {
                        QuickAddCircleRow(sectionKey = bucket.key) { openBucketComposer(bucket) }
                    }
                }

                if (index < buckets.lastIndex) {
                    item(key = "divider:${bucket.key}") {
                        SectionDivider(sectionKey = bucket.key)
                    }
                }
            }
            if (rawEntries.isEmpty() && activeComposer == null) {
                item(key = "scheduled-empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.copy_smart_list_detail_content_no_reminders),
                            color = colors.secondaryContent,
                            fontSize = 17.sp,
                        )
                    }
                }
            }
        }
    } else {
    val nonScheduledBody: @Composable () -> Unit = {
        headerContent?.invoke()
        CompletedBar()
    when (smartList.id) {
        "scheduled" -> {
            val allScheduledReminders = remember(rawEntries) { rawEntries.map { it.reminder } }
            val buckets = remember(today, allScheduledReminders) {
                buildScheduledTimelineBuckets(today, allScheduledReminders, systemZone)
            }
            val entriesByDate = remember(rawEntries) {
                rawEntries.sortedBy { it.reminder.dueAt ?: Long.MAX_VALUE }
            }

            buckets.forEachIndexed { index, bucket ->
                val bucketEntries = entriesByDate.filter { entry ->
                    val dueDate = entry.reminder.dueLocalDate(systemZone) ?: return@filter false
                    when (bucket) {
                        is ScheduledBucket.DayBucket -> dueDate == bucket.date
                        is ScheduledBucket.RestOfMonthBucket -> {
                            !dueDate.isBefore(bucket.startDate) && !dueDate.isAfter(bucket.endDateInclusive)
                        }
                        is ScheduledBucket.MonthBucket -> {
                            java.time.YearMonth.from(dueDate) == bucket.yearMonth
                        }
                    }
                }
                val isComposingHere = activeComposer?.key == bucket.key
                val isPopulatedOrComposing = bucketEntries.isNotEmpty() || isComposingHere
                val headerColor = if ((bucket is ScheduledBucket.DayBucket && bucket.isToday) || isComposingHere) {
                    colors.content
                } else {
                    Color(0xFF8E8E93)
                }

                fun openBucketComposer() {
                    activeInlineKey = null
                    activeComposer = SmartInlineComposerState(
                        key = bucket.key,
                        date = bucket.defaultDraftDate,
                        timeEnabled = false,
                        time = LocalTime.of(9, 0),
                    )
                }

                when (bucket) {
                    is ScheduledBucket.DayBucket -> {
                        if (bucket.isToday) {
                            ReminderHeaderText(
                                text = stringResource(R.string.scheduled_today),
                                color = colors.content,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { openBucketComposer() }
                                    .padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
                            )
                            val dayLimit = rememberProgressiveRenderLimit(bucketEntries.size)
                            val visibleDay = bucketEntries.take(dayLimit)
                            val dayKeys = remember(visibleDay) { uniqueRowKeys(visibleDay.map { it.compositeKey }) }
                            visibleDay.forEachIndexed { entryIdx, entry ->
                                androidx.compose.runtime.key(dayKeys[entryIdx]) {
                                    SmartReminderRow(
                                        entry = entry,
                                        isCompletedScreen = false,
                                        hideDateWhenScheduledToday = true,
                                        startsGroup = smartGroupStart(entryIdx, visibleDay),
                                        endsGroup = smartGroupEnd(entryIdx, visibleDay),
                                    )
                                }
                            }
                            if (isComposingHere) {
                                SmartInlineComposerCard(activeComposer!!)
                            } else {
                                QuickAddCircleRow { openBucketComposer() }
                            }
                        } else {
                            val headerText = if (bucket.isTomorrow) {
                                buildAnnotatedString {
                                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                        append(stringResource(R.string.scheduled_tomorrow))
                                    }
                                }
                            } else {
                                val dow = bucket.date.dayOfWeek.getDisplayName(JavaTimeTextStyle.SHORT, locale)
                                val pattern = SharedText.stringForLanguage(R.string.reminder_date_month_day, isZh)
                                val dayPart = bucket.date.format(DateTimeFormatter.ofPattern(pattern, locale))
                                buildAnnotatedString {
                                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                        append(dow)
                                    }
                                    append(" ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
                                        append(dayPart)
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { openBucketComposer() }
                                    .padding(start = 4.dp, top = 11.dp, bottom = 11.dp),
                            ) {
                                Text(
                                    text = headerText,
                                    color = headerColor,
                                    fontSize = 15.sp,
                                )
                            }
                            bucketEntries.take(rememberProgressiveRenderLimit(bucketEntries.size)).forEachIndexed { entryIdx, entry ->
                                androidx.compose.runtime.key(entry.compositeKey) {
                                    SmartReminderRow(
                                        entry = entry,
                                        isCompletedScreen = false,
                                        hideDateWhenScheduledToday = false,
                                        startsGroup = smartGroupStart(entryIdx, bucketEntries),
                                        endsGroup = smartGroupEnd(entryIdx, bucketEntries),
                                    )
                                }
                            }
                            if (isComposingHere) {
                                SmartInlineComposerCard(activeComposer!!)
                            } else if (bucketEntries.isNotEmpty()) {
                                QuickAddCircleRow { openBucketComposer() }
                            }
                        }
                    }

                    is ScheduledBucket.RestOfMonthBucket -> {
                        val monthName = scheduledMonthName(bucket.month, locale)
                        ReminderHeaderText(
                            text = stringResource(R.string.scheduled_rest_of_month, monthName),
                            color = headerColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { openBucketComposer() }
                                .padding(start = 4.dp, top = 11.dp, bottom = 11.dp),
                        )
                        bucketEntries.take(rememberProgressiveRenderLimit(bucketEntries.size)).forEachIndexed { entryIdx, entry ->
                            androidx.compose.runtime.key(entry.compositeKey) {
                                SmartReminderRow(
                                    entry = entry,
                                    isCompletedScreen = false,
                                    startsGroup = smartGroupStart(entryIdx, bucketEntries),
                                    endsGroup = smartGroupEnd(entryIdx, bucketEntries),
                                )
                            }
                        }
                        if (isComposingHere) {
                            SmartInlineComposerCard(activeComposer!!)
                        } else if (bucketEntries.isNotEmpty()) {
                            QuickAddCircleRow { openBucketComposer() }
                        }
                    }

                    is ScheduledBucket.MonthBucket -> {
                        val monthLabel = scheduledMonthHeading(bucket.yearMonth, locale)
                        ReminderHeaderText(
                            text = monthLabel,
                            color = headerColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { openBucketComposer() }
                                .padding(start = 4.dp, top = 11.dp, bottom = 11.dp),
                        )
                        bucketEntries.take(rememberProgressiveRenderLimit(bucketEntries.size)).forEachIndexed { entryIdx, entry ->
                            androidx.compose.runtime.key(entry.compositeKey) {
                                SmartReminderRow(
                                    entry = entry,
                                    isCompletedScreen = false,
                                    startsGroup = smartGroupStart(entryIdx, bucketEntries),
                                    endsGroup = smartGroupEnd(entryIdx, bucketEntries),
                                )
                            }
                        }
                        if (isComposingHere) {
                            SmartInlineComposerCard(activeComposer!!)
                        } else if (bucketEntries.isNotEmpty()) {
                            QuickAddCircleRow { openBucketComposer() }
                        }
                    }
                }

                if (index < buckets.lastIndex) {
                    SectionDivider()
                }
            }
            if (rawEntries.isEmpty() && activeComposer == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 80.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.copy_smart_list_detail_content_no_reminders),
                        color = colors.secondaryContent,
                        fontSize = 17.sp,
                    )
                }
            }
        }

        "today" -> {
            if (!groupByTime) {
                if (rawEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.copy_smart_list_detail_content_no_reminders),
                            color = colors.secondaryContent,
                            fontSize = 17.sp,
                        )
                    }
                } else {
                    val todayLimit = rememberProgressiveRenderLimit(rawEntries.size)
                    val visibleToday = rawEntries.take(todayLimit)
                    val todayKeys = remember(visibleToday) { uniqueRowKeys(visibleToday.map { it.compositeKey }) }
                    visibleToday.forEachIndexed { index, entry ->
                        androidx.compose.runtime.key(todayKeys[index]) {
                            SmartReminderRow(
                                entry = entry,
                                isCompletedScreen = false,
                                hideDateWhenScheduledToday = true,
                                startsGroup = smartGroupStart(index, visibleToday),
                                endsGroup = smartGroupEnd(index, visibleToday),
                            )
                        }
                    }
                }
            } else {
            val morningLabel = stringResource(R.string.section_morning)
            val afternoonLabel = stringResource(R.string.section_afternoon)
            val tonightLabel = stringResource(R.string.section_tonight)
            val todaySections = todaySectionOrder.map { bucket ->
                when (bucket) {
                    TodayTimeBucket.Morning -> Triple(TodayTimeBucket.Morning, morningLabel, LocalTime.of(9, 0))
                    TodayTimeBucket.Afternoon -> Triple(TodayTimeBucket.Afternoon, afternoonLabel, LocalTime.of(15, 0))
                    TodayTimeBucket.Tonight -> Triple(TodayTimeBucket.Tonight, tonightLabel, LocalTime.of(18, 0))
                }
            }
            val sortedEntries = remember(rawEntries) {
                rawEntries.sortedBy { it.reminder.dueAt ?: Long.MAX_VALUE }
            }

            todaySections.forEachIndexed { idx, (bucket, title, defaultTime) ->
                // Bucketing thousands of entries is costly; redo it only when the entries change, not on every scroll-driven recomposition.
                val sectionEntries = remember(sortedEntries, bucket, systemZone) { sortedEntries.filter { classifyTodayBucket(it.reminder, systemZone) == bucket } }
                val composerKey = "today:${bucket.name}"
                val isComposingHere = activeComposer?.key == composerKey
                val isPopulatedOrComposing = sectionEntries.isNotEmpty() || isComposingHere

                fun openTodayComposer() {
                    activeInlineKey = null
                    activeComposer = SmartInlineComposerState(
                        key = composerKey,
                        date = today,
                        timeEnabled = true,
                        time = defaultTime,
                    )
                }

                Text(
                    text = title,
                    color = if (isPopulatedOrComposing || bucket == TodayTimeBucket.Morning) {
                        colors.secondaryContent
                    } else {
                        colors.secondaryContent.copy(alpha = colors.secondaryContent.alpha * 0.72f)
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(horizontal = reminderRowInset)
                        .smartSectionDragHeader("smart-sec:today:${bucket.name}")
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { openTodayComposer() }
                        .padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
                )

                val sectionLimit = rememberProgressiveRenderLimit(sectionEntries.size, initialBatch = 6)
                val visibleSection = sectionEntries.take(sectionLimit)
                val sectionKeys = remember(visibleSection) { uniqueRowKeys(visibleSection.map { it.compositeKey }) }
                visibleSection.forEachIndexed { entryIdx, entry ->
                    androidx.compose.runtime.key(sectionKeys[entryIdx]) {
                        SmartReminderRow(
                            entry = entry,
                            isCompletedScreen = false,
                            hideDateWhenScheduledToday = true,
                            startsGroup = smartGroupStart(entryIdx, visibleSection),
                            endsGroup = smartGroupEnd(entryIdx, visibleSection),
                        )
                    }
                }

                if (isComposingHere) {
                    SmartInlineComposerCard(activeComposer!!)
                } else if (sectionEntries.isNotEmpty() || bucket == TodayTimeBucket.Morning) {
                    QuickAddCircleRow(sectionKey = "today:${bucket.name}") { openTodayComposer() }
                }

                if (idx < todaySections.lastIndex) {
                    Spacer(Modifier.height(4.dp))
                    SectionDivider(sectionKey = "today:${bucket.name}")
                }
            }
            if (rawEntries.isEmpty() && activeComposer == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 80.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.copy_smart_list_detail_content_no_reminders),
                        color = colors.secondaryContent,
                        fontSize = 17.sp,
                    )
                }
            }
            }
        }

        "completed" -> {
            val totalCompleted = userLists.filter { !it.isGroup }.sumOf { list -> list.reminders.count { it.completed } }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = reminderRowInset + 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_completed_count, totalCompleted) +
                        if (totalCompleted > 0) " ·" else "",
                    color = colors.secondaryContent,
                    fontSize = 15.sp,
                )
                if (totalCompleted > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_clear),
                        color = Color(0xFFD07252),
                        fontSize = 15.sp,
                        modifier = Modifier.clickable(interactionSource = null, indication = null) { showClearConfirm = true },
                    )
                }
            }
            if (rawEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.copy_smart_list_detail_content_no_reminders),
                        color = colors.secondaryContent,
                        fontSize = 17.sp,
                    )
                }
            }

            val sortedCompleted = remember(rawEntries) {
                rawEntries.sortedByDescending { it.reminder.completedAt ?: it.reminder.createdAt }
            }
            val completedLimit = rememberProgressiveRenderLimit(sortedCompleted.size)
            val grouped = remember(sortedCompleted, completedLimit) {
                sortedCompleted
                    .take(completedLimit)
                    .groupBy { entry ->
                        val ts = entry.reminder.completedAt ?: entry.reminder.createdAt
                        Instant.ofEpochMilli(ts).atZone(systemZone).toLocalDate()
                    }
            }
            val dayKeyCounts = HashMap<String, Int>()
            grouped.forEach { (date: LocalDate, dayEntries: List<SmartListEntry>) ->
                ReminderHeaderText(
                    text = formatDateSubtitle(date, locale = locale),
                    color = colors.content,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = reminderRowInset + 4.dp, top = 12.dp, bottom = 6.dp),
                )
                dayEntries.forEachIndexed { entryIdx, entry ->
                    val count = dayKeyCounts.getOrDefault(entry.compositeKey, 0)
                    dayKeyCounts[entry.compositeKey] = count + 1
                    val uniqueKey = if (count == 0) entry.compositeKey else "${entry.compositeKey}#$count"
                    androidx.compose.runtime.key(uniqueKey) {
                        AnimatedVisibility(
                            visible = entry.compositeKey !in exitingKeys,
                            exit = shrinkVertically(tween(240), shrinkTowards = Alignment.Top) + fadeOut(tween(180)),
                        ) {
                            SmartReminderRow(
                                entry = entry,
                                isCompletedScreen = true,
                                startsGroup = smartGroupStart(entryIdx, dayEntries),
                                endsGroup = smartGroupEnd(entryIdx, dayEntries),
                            )
                        }
                    }
                }
            }

            GlasmioAlertDialog(
                visible = showClearConfirm,
                onDismissRequest = { showClearConfirm = false },
                title = stringResource(R.string.copy_smart_list_detail_content_clear_completed_reminders),
                message = stringResource(R.string.copy_smart_list_detail_content_all_completed_reminders_will_be_deleted),
                buttons = listOf(
                    GlasmioAlertButtonSpec(
                        stringResource(R.string.action_cancel),
                        { showClearConfirm = false },
                        GlasmioAlertButtonRole.Cancel,
                    ),
                    GlasmioAlertButtonSpec(
                        stringResource(R.string.action_clear),
                        {
                            latestUserLists.filter { !it.isGroup }.forEach { list ->
                                val removed = list.reminders.filter { it.completed }
                                val kept = list.reminders.filterNot { it.completed }
                                if (removed.isNotEmpty()) {
                                    onMoveToRecentlyDeleted(removed.map { list.id to it })
                                    latestOnChange(list.copy(reminders = kept, count = kept.count { !it.completed }))
                                }
                            }
                            showClearConfirm = false
                        },
                        GlasmioAlertButtonRole.Destructive,
                    ),
                ),
            )
        }

        else -> {
            if (rawEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.copy_smart_list_detail_content_no_reminders),
                        color = colors.secondaryContent,
                        fontSize = 17.sp,
                    )
                }
            } else {
                val elseLimit = rememberProgressiveRenderLimit(rawEntries.size)
                val visibleEntries = rawEntries.take(elseLimit)
                val entryKeys = remember(visibleEntries) { uniqueRowKeys(visibleEntries.map { it.compositeKey }) }
                visibleEntries.forEachIndexed { index, entry ->
                    val indentParentId = if (smartList.id == "all" && !entry.reminder.completed && entry.reminder.subtasks.isEmpty()) {
                        val prev = visibleEntries.getOrNull(index - 1)
                        prev?.takeIf { !it.reminder.completed && it.list.id == entry.list.id && it.reminder.sectionId == entry.reminder.sectionId }?.reminder?.id
                    } else null
                    androidx.compose.runtime.key(entryKeys[index]) {
                        SmartReminderRow(
                            entry = entry,
                            isCompletedScreen = false,
                            indentParentId = indentParentId,
                            startsGroup = smartGroupStart(index, visibleEntries),
                            endsGroup = smartGroupEnd(index, visibleEntries),
                        )
                    }
                }
            }
        }
    }
    }
    if (renderLazyColumn != null) {
        renderLazyColumn.Render(null) {
            item(key = "list-content-${smartList.id}") { nonScheduledBody() }
        }
    } else {
        nonScheduledBody()
    }
    }

    SideEffect { selection.allIds = rawEntries.map { it.compositeKey }.toSet() }
    if (menuAnchor != null) {
        val sortOptions = listOf(
            "manual" to stringResource(R.string.copy_smart_list_detail_content_manual),
            "due" to stringResource(R.string.copy_smart_list_detail_content_due_date),
            "created" to stringResource(R.string.copy_smart_list_detail_content_creation_date),
            "priority" to stringResource(R.string.copy_smart_list_detail_content_priority),
            "title" to stringResource(R.string.copy_smart_list_detail_content_title),
        )
        val sortSubItems = sortOptions.map { (key, label) ->
            GlasmioCascadingMenuItem(
                label,
                if (sortBy == key) "checkmark" else null,
                onClick = { sortBy = key },
            )
        } + listOf(
            GlasmioCascadingMenuItem(
                stringResource(R.string.copy_smart_list_detail_content_earliest_first),
                if (ascending) "checkmark" else null,
                separatorBefore = true,
                onClick = { ascending = true },
            ),
            GlasmioCascadingMenuItem(
                stringResource(R.string.copy_smart_list_detail_content_latest_first),
                if (!ascending) "checkmark" else null,
                onClick = { ascending = false },
            ),
        )
        val menuItems = buildList {
            add(
                GlasmioCascadingMenuItem(
                    title = androidx.compose.ui.res.stringResource(if (selecting) R.string.copy_smart_list_detail_content_done_selecting else R.string.copy_smart_list_detail_content_select_reminders),
                    icon = {
                        if (smartList.id == "today") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(20.dp))
                                MenuCheckCircleIcon(colors.content)
                            }
                        } else {
                            MenuCheckCircleIcon(colors.content)
                        }
                    },
                    onClick = { if (selecting) selection.finish() else selection.active = true; onCloseMenu() },
                ),
            )
            when (smartList.id) {
                "today" -> {
                    @Composable
                    fun todayIcon(checked: Boolean = false, content: @Composable () -> Unit) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(20.dp), contentAlignment = Alignment.CenterStart) {
                                if (checked) {
                                    SfIcon("checkmark", null, tint = colors.content, modifier = Modifier.size(16.dp))
                                }
                            }
                            content()
                        }
                    }
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_edit_sections),
                            icon = { todayIcon { MenuListIcon(colors.content) } },
                            onClick = { showEditSections = true; onCloseMenu() },
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_group_by_time),
                            icon = { todayIcon(checked = groupByTime) { SfIcon("clock", null, tint = colors.content, modifier = Modifier.size(18.dp)) } },
                            onClick = { groupByTime = !groupByTime; onCloseMenu() },
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = androidx.compose.ui.res.stringResource(if (showCompleted) R.string.copy_smart_list_detail_content_hide_completed else R.string.copy_smart_list_detail_content_show_completed),
                            icon = { todayIcon(checked = false) { MenuEyeIcon(colors.content) } },
                            onClick = { showCompleted = !showCompleted; onCloseMenu() },
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_sort_by),
                            icon = { todayIcon { MenuSortIcon(colors.content) } },
                            children = sortSubItems,
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_print),
                            icon = { todayIcon { MenuPrintIcon(colors.content) } },
                            onClick = { printSmartList(context, smartList, rawEntries, groupByTime, todaySectionOrder); onCloseMenu() },
                        ),
                    )
                }
                "scheduled", "all" -> {
                    add(
                        GlasmioCascadingMenuItem(
                            title = androidx.compose.ui.res.stringResource(if (showCompleted) R.string.copy_smart_list_detail_content_hide_completed else R.string.copy_smart_list_detail_content_show_completed),
                            icon = { MenuEyeIcon(colors.content) },
                            onClick = { showCompleted = !showCompleted; onCloseMenu() },
                        ),
                    )
                    if (smartList.id == "all") {
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_sort_by),
                            icon = { MenuSortIcon(colors.content) },
                            children = sortSubItems,
                        ),
                    )
                    }
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_print),
                            icon = { MenuPrintIcon(colors.content) },
                            onClick = { printSmartList(context, smartList, rawEntries, groupByTime, todaySectionOrder); onCloseMenu() },
                        ),
                    )
                }
                "flagged" -> {
                    add(
                        GlasmioCascadingMenuItem(
                            title = androidx.compose.ui.res.stringResource(if (showCompleted) R.string.copy_smart_list_detail_content_hide_completed else R.string.copy_smart_list_detail_content_show_completed),
                            icon = { MenuEyeIcon(colors.content) },
                            onClick = { showCompleted = !showCompleted; onCloseMenu() },
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_sort_by),
                            icon = { MenuSortIcon(colors.content) },
                            children = sortSubItems,
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_print),
                            icon = { MenuPrintIcon(colors.content) },
                            onClick = { printSmartList(context, smartList, rawEntries, groupByTime, todaySectionOrder); onCloseMenu() },
                        ),
                    )
                }
                "urgent" -> {
                    add(
                        GlasmioCascadingMenuItem(
                            title = androidx.compose.ui.res.stringResource(if (showCompleted) R.string.copy_smart_list_detail_content_hide_completed else R.string.copy_smart_list_detail_content_show_completed),
                            icon = { MenuEyeIcon(colors.content) },
                            onClick = { showCompleted = !showCompleted; onCloseMenu() },
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_sort_by),
                            icon = { MenuSortIcon(colors.content) },
                            children = sortSubItems,
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_print),
                            icon = { MenuPrintIcon(colors.content) },
                            onClick = { printSmartList(context, smartList, rawEntries, groupByTime, todaySectionOrder); onCloseMenu() },
                        ),
                    )
                }
                "completed" -> {
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_sort_by),
                            icon = { MenuSortIcon(colors.content) },
                            children = sortSubItems,
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_print),
                            icon = { MenuPrintIcon(colors.content) },
                            onClick = { printSmartList(context, smartList, rawEntries, groupByTime, todaySectionOrder); onCloseMenu() },
                        ),
                    )
                }
                "assigned" -> {
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_sort_by),
                            icon = { MenuSortIcon(colors.content) },
                            children = sortSubItems,
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = androidx.compose.ui.res.stringResource(if (showCompleted) R.string.copy_smart_list_detail_content_hide_completed else R.string.copy_smart_list_detail_content_show_completed),
                            icon = { MenuEyeIcon(colors.content) },
                            onClick = { showCompleted = !showCompleted; onCloseMenu() },
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_print),
                            icon = { MenuPrintIcon(colors.content) },
                            onClick = { printSmartList(context, smartList, rawEntries, groupByTime, todaySectionOrder); onCloseMenu() },
                        ),
                    )
                }
                else -> {
                    val sortLabel = sortOptions.firstOrNull { it.first == sortBy }?.second
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_sort_by),
                            subtitle = sortLabel,
                            icon = { MenuSortIcon(colors.content) },
                            children = sortSubItems,
                        ),
                    )
                    add(
                        GlasmioCascadingMenuItem(
                            title = androidx.compose.ui.res.stringResource(if (showCompleted) R.string.copy_smart_list_detail_content_hide_completed else R.string.copy_smart_list_detail_content_show_completed),
                            icon = { MenuEyeIcon(colors.content) },
                            onClick = { showCompleted = !showCompleted; onCloseMenu() },
                        ),
                    )
                    if (tagActions != null && tagActions.canRenameOrDelete) {
                        add(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.tag_action_rename),
                                icon = { MenuPencilIcon(colors.content) },
                                onClick = { onCloseMenu(); tagActions.onRenameTag() },
                            ),
                        )
                        add(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.tag_action_delete),
                                icon = { MenuTrashIcon(colors.content) },
                                onClick = { onCloseMenu(); tagActions.onDeleteTag() },
                            ),
                        )
                    }
                    add(
                        GlasmioCascadingMenuItem(
                            title = stringResource(R.string.copy_smart_list_detail_content_print),
                            icon = { MenuPrintIcon(colors.content) },
                            onClick = { printSmartList(context, smartList, rawEntries, groupByTime, todaySectionOrder); onCloseMenu() },
                        ),
                    )
                    if (onInfo != null) {
                        add(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.copy_smart_list_detail_content_show_list_info),
                                icon = { MenuInfoIcon(colors.content) },
                                separatorBefore = true,
                                onClick = { onCloseMenu(); onInfo() },
                            ),
                        )
                    }
                    if (onDelete != null) {
                        add(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.copy_smart_list_detail_content_delete_list),
                                icon = { MenuTrashIcon(colors.destructive) },
                                destructive = true,
                                separatorBefore = true,
                                onClick = { onCloseMenu(); onDelete() },
                            ),
                        )
                    }
                    if (tagActions != null) {
                        add(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.tag_action_create_smart_list),
                                icon = { MenuSettingsIcon(colors.content) },
                                onClick = { onCloseMenu(); tagActions.onCreateSmartList() },
                            ),
                        )
                    }
                }
            }
        }
        if (menuOpen) GlasmioCascadingMenu(
            anchorBounds = menuAnchor.bounds,
            items = menuItems,
            title = stringResource(R.string.copy_smart_list_detail_content_list_options),
            expandedDescription = "",
            collapsedDescription = "",
            onDismiss = onCloseMenu,
            menuAnchorState = menuAnchor,
            useAccentIcons = false,
        )
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = showEditSections,
        enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
    ) {
        val morningTitle = stringResource(R.string.section_morning)
        val afternoonTitle = stringResource(R.string.section_afternoon)
        val tonightTitle = stringResource(R.string.section_tonight)
        var draftSections by remember(showEditSections, todaySectionOrder) {
            mutableStateOf(
                todaySectionOrder.map { bucket ->
                    when (bucket) {
                        TodayTimeBucket.Morning -> ListSection(id = TodayTimeBucket.Morning.name, title = morningTitle)
                        TodayTimeBucket.Afternoon -> ListSection(id = TodayTimeBucket.Afternoon.name, title = afternoonTitle)
                        TodayTimeBucket.Tonight -> ListSection(id = TodayTimeBucket.Tonight.name, title = tonightTitle)
                    }
                },
            )
        }
        var droppedSections by remember(showEditSections) { mutableStateOf<List<ListSection>?>(null) }
        ListEditorSheet(
            title = stringResource(R.string.copy_smart_list_detail_content_edit_sections),
            onCancel = { showEditSections = false },
            hasChanges = (droppedSections ?: draftSections).map { it.id } != todaySectionOrder.map { it.name },
            onSave = {
                val nextOrder = (droppedSections ?: draftSections).mapNotNull { runCatching { TodayTimeBucket.valueOf(it.id) }.getOrNull() }
                if (nextOrder.size == 3) {
                    todaySectionOrder = nextOrder
                    todaySectionPrefs.edit()
                        .putString("today_section_order", nextOrder.joinToString(",") { it.name })
                        .commit()
                }
                showEditSections = false
            },
        ) {
            GlasmioReorderableGroup(
                items = draftSections,
                onReorder = { draftSections = it; droppedSections = null },
                onDropPreview = { droppedSections = it },
                dragHandleContentDescription = androidx.compose.ui.res.stringResource(R.string.edit_lists_drag_handle),
                moveUpLabel = stringResource(R.string.copy_smart_list_detail_content_move_up),
                moveDownLabel = stringResource(R.string.copy_smart_list_detail_content_move_down),
                framed = false,
                animateRowCorners = true,
            ) { s ->
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.title, color = colors.content, fontSize = 17.sp)
                }
            }
        }
    }

    var retainedDeleteEntry by remember(smartList.id) { mutableStateOf<SmartListEntry?>(null) }
    pendingDeleteEntry?.let { retainedDeleteEntry = it }
    val deleteEntryTarget = retainedDeleteEntry
    val deleteEntrySubtasks = deleteEntryTarget?.reminder?.subtasks?.size ?: 0
    GlasmioAlertDialog(
        visible = pendingDeleteEntry != null,
        onDismissRequest = { pendingDeleteEntry = null },
        title = stringResource(R.string.copy_smart_list_detail_content_delete_reminder),
        message = if (deleteEntrySubtasks > 0) {
            androidx.compose.ui.res.pluralStringResource(
                R.plurals.copy_reminder_delete_with_subtasks, deleteEntrySubtasks,
                deleteEntryTarget?.reminder?.title.orEmpty(), deleteEntrySubtasks,
            )
        } else {
            androidx.compose.ui.res.stringResource(R.string.copy_smart_list_detail_content_are_you_sure_you_want_to_delete, "${deleteEntryTarget?.reminder?.title.orEmpty()}")
        },
        buttons = listOf(
            GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { pendingDeleteEntry = null }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(stringResource(R.string.action_delete), {
                deleteEntryTarget?.let { deleteEntryWithAnimation(it) }
                pendingDeleteEntry = null
            }, GlasmioAlertButtonRole.Destructive),
        ),
    )

    dateTimeEntry?.let { target ->
        ReminderDateTimeSheet(
            initial = target.reminder,
            onCancel = { dateTimeEntry = null },
            onSave = { dateEnabled, timeEnabled, dueMillis, urgent, repeatPreset, earlyMinutes ->
                val updated = target.reminder.copy(
                    dateEnabled = dateEnabled,
                    timeEnabled = dateEnabled && timeEnabled,
                    dueAt = dueMillis,
                    urgent = urgent,
                    repeatRule = if (repeatPreset == RepeatPreset.Never) null else ReminderRepeatRule(preset = repeatPreset),
                    earlyReminderMinutes = earlyMinutes,
                )
                updateEntry(target.list.id, updated)
                if (updated.completed || !updated.dateEnabled) {
                    ReminderAlarmScheduler.cancelReminder(context, updated.id)
                } else {
                    ReminderAlarmScheduler.scheduleReminder(context, updated, target.list.id)
                }
                dateTimeEntry = null
            },
        )
    }
}

private fun printSmartList(
    context: android.content.Context,
    smartList: SmartListData,
    entries: List<SmartListEntry>,
    groupByTime: Boolean = false,
    todaySectionOrder: List<TodayTimeBucket> = listOf(
        TodayTimeBucket.Morning,
        TodayTimeBucket.Afternoon,
        TodayTimeBucket.Tonight,
    ),
) {
    val locale = context.resources.configuration.locales[0]
    val systemZone = ZoneId.systemDefault()
    val today = LocalDate.now(systemZone)
    val isCompletedScreen = smartList.id == "completed"
    val printableEntries = entries.filter { it.reminder.isPrintable() }

    fun toPrintableItem(
        entry: SmartListEntry,
        hideDateWhenScheduledToday: Boolean = false,
        completedLine: String? = null,
    ): PrintableItem = PrintableItem(
        reminder = entry.reminder,
        accentColor = if (isCompletedScreen) Color(0xFF8E8E93) else entry.list.color,
        listName = entry.list.name,
        hideDateWhenScheduledToday = hideDateWhenScheduledToday,
        completedLine = completedLine,
    )

    val groups: List<PrintableGroup> = when (smartList.id) {
        "today" -> {
            val sortedEntries = printableEntries.sortedBy { it.reminder.dueAt ?: Long.MAX_VALUE }
            if (groupByTime) {
                val bucketLabels = todaySectionOrder.map { bucket ->
                    bucket to when (bucket) {
                        TodayTimeBucket.Morning -> context.getString(R.string.section_morning)
                        TodayTimeBucket.Afternoon -> context.getString(R.string.section_afternoon)
                        TodayTimeBucket.Tonight -> context.getString(R.string.section_tonight)
                    }
                }
                val sections = bucketLabels.mapNotNull { (bucket, label) ->
                    val items = sortedEntries
                        .filter { classifyTodayBucket(it.reminder, systemZone) == bucket }
                        .map { toPrintableItem(it, hideDateWhenScheduledToday = true) }
                    if (items.isEmpty()) null else PrintableSection(title = label, items = items)
                }
                if (sections.isEmpty()) emptyList() else listOf(PrintableGroup(sections = sections))
            } else {
                val items = sortedEntries.map { toPrintableItem(it, hideDateWhenScheduledToday = true) }
                if (items.isEmpty()) emptyList() else listOf(PrintableGroup(sections = listOf(PrintableSection(items = items))))
            }
        }

        "scheduled" -> {
            val entriesByDate = printableEntries.sortedBy { it.reminder.dueAt ?: Long.MAX_VALUE }
            val buckets = buildScheduledTimelineBuckets(today, entriesByDate.map { it.reminder }, systemZone)
            val sections = buckets.mapNotNull { bucket ->
                val bucketEntries = entriesByDate.filter { entry ->
                    val dueDate = entry.reminder.dueLocalDate(systemZone) ?: return@filter false
                    when (bucket) {
                        is ScheduledBucket.DayBucket ->
                            if (bucket.isToday) !dueDate.isAfter(today) else dueDate == bucket.date
                        is ScheduledBucket.RestOfMonthBucket ->
                            !dueDate.isBefore(bucket.startDate) && !dueDate.isAfter(bucket.endDateInclusive)
                        is ScheduledBucket.MonthBucket ->
                            java.time.YearMonth.from(dueDate) == bucket.yearMonth
                    }
                }
                if (bucketEntries.isEmpty()) {
                    null
                } else {
                    val sectionTitle = when (bucket) {
                        is ScheduledBucket.DayBucket -> when {
                            bucket.isToday -> context.getString(R.string.scheduled_today)
                            bucket.date == today.plusDays(1) -> context.getString(R.string.scheduled_tomorrow)
                            else -> formatDateSubtitle(bucket.date, locale = locale)
                        }
                        is ScheduledBucket.RestOfMonthBucket ->
                            context.getString(R.string.scheduled_rest_of_month, scheduledMonthName(bucket.month, locale))
                        is ScheduledBucket.MonthBucket -> scheduledMonthHeading(bucket.yearMonth, locale)
                    }
                    PrintableSection(
                        title = sectionTitle,
                        items = bucketEntries.map { toPrintableItem(it) },
                    )
                }
            }
            if (sections.isEmpty()) emptyList() else listOf(PrintableGroup(sections = sections))
        }

        "completed" -> {
            val sortedCompleted = printableEntries.sortedByDescending { it.reminder.completedAt ?: it.reminder.createdAt }
            val grouped = sortedCompleted.groupBy { entry ->
                val ts = entry.reminder.completedAt ?: entry.reminder.createdAt
                Instant.ofEpochMilli(ts).atZone(systemZone).toLocalDate()
            }
            val sections = grouped.mapNotNull { (date, dayEntries) ->
                if (dayEntries.isEmpty()) null else PrintableSection(
                    title = formatDateSubtitle(date, locale = locale),
                    items = dayEntries.map { entry ->
                        val ts = entry.reminder.completedAt
                        val completedLine = ts?.let {
                            val formatted = java.text.DateFormat.getDateTimeInstance(
                                java.text.DateFormat.SHORT,
                                java.text.DateFormat.SHORT,
                                locale,
                            ).format(java.util.Date(it))
                            SharedText.string(R.string.copy_smart_list_detail_content_completed, "${formatted}")
                        }
                        toPrintableItem(entry, completedLine = completedLine)
                    },
                )
            }
            if (sections.isEmpty()) emptyList() else listOf(PrintableGroup(sections = sections))
        }

        else -> {
            val items = printableEntries.map { toPrintableItem(it) }
            if (items.isEmpty()) emptyList() else listOf(PrintableGroup(sections = listOf(PrintableSection(items = items))))
        }
    }

    printDocument(
        context = context,
        document = PrintableDocument(
            title = smartList.name,
            accentColor = smartList.accentColor,
            groups = groups,
            showFlagIcon = !isCompletedScreen,
        ),
    )
}

@Composable
private fun Modifier.smartSectionDragHeader(dragId: String): Modifier {
    val rowBounds = LocalReminderRowBounds.current ?: return this
    val reminderDrag = LocalReminderListDrag.current
    val shiftTarget = reminderDrag?.shiftFor(dragId) ?: 0f
    val shift = androidx.compose.runtime.key(reminderDrag?.id != null, reminderDrag?.entries?.map { it.dragId }) {
        val value by animateFloatAsState(
            targetValue = shiftTarget,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "smartSectionDragGap",
        )
        value
    }
    DisposableEffect(dragId) {
        onDispose { rowBounds.remove(dragId) }
    }
    return this
        .onGloballyPositioned { coords ->
            if (reminderDrag?.id == null) {
                rowBounds[dragId] = coords.boundsInRoot()
            }
        }
        .graphicsLayer { translationY = shift }
}

@Composable
private fun Modifier.smartSectionFooterShift(sectionKey: String?): Modifier {
    if (sectionKey == null) return this
    val reminderDrag = LocalReminderListDrag.current
    val shiftTarget = reminderDrag?.footerShiftForSection(sectionKey) ?: 0f
    val shift = androidx.compose.runtime.key(reminderDrag?.id != null, reminderDrag?.entries?.map { it.dragId }) {
        val value by animateFloatAsState(
            targetValue = shiftTarget,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "smartSectionFooterDragGap",
        )
        value
    }
    return this.graphicsLayer { translationY = shift }
}

internal fun commitSmartListAggregateDrop(
    smartListId: String,
    groupByTime: Boolean,
    drop: AggregateDragDrop,
    userLists: List<UserList>,
    today: LocalDate,
    systemZone: ZoneId,
    onChange: (UserList) -> Unit,
    onRemoveFromExternalSource: (String, ReminderDragEntry) -> Unit,
    scheduleReminder: (ListReminder, String) -> Unit,
) {
    val baseReminder: ListReminder = when (val m = drop.moving) {
        is ReminderDragEntry.MainTask -> m.reminder
        is ReminderDragEntry.SubTask -> (m.subtask.details ?: ListReminder(
            id = m.subtask.id,
            title = m.subtask.title,
            completed = m.subtask.completed,
        )).copy(
            id = m.subtask.id,
            title = m.subtask.title,
            completed = m.subtask.completed,
            subtasks = emptyList(),
        )
        is ReminderDragEntry.SectionHeader -> return
    }

    val anchorAfter = drop.rest.drop(drop.targetIndexInRest)
        .firstOrNull { it is ReminderDragEntry.MainTask && it.sourceListId != null } as? ReminderDragEntry.MainTask
    val anchorBefore = drop.rest.take(drop.targetIndexInRest)
        .lastOrNull { it is ReminderDragEntry.MainTask && it.sourceListId != null } as? ReminderDragEntry.MainTask
    val targetListId = drop.sourceListId?.takeIf {
        smartListId == "scheduled" || (smartListId == "today" && groupByTime)
    } ?: anchorAfter?.sourceListId
        ?: anchorBefore?.sourceListId
        ?: drop.sourceListId
        ?: userLists.firstOrNull { !it.isGroup }?.id
        ?: return
    val targetList = userLists.firstOrNull { !it.isGroup && it.id == targetListId } ?: return

    var updatedReminder = when (smartListId) {
        "today" -> if (groupByTime && drop.isSameView && drop.targetSectionId == drop.moving.sectionId) {
            baseReminder
        } else if (groupByTime) {
            val bucketName = drop.targetSectionId?.removePrefix("today:")
            val bucket = runCatching { TodayTimeBucket.valueOf(bucketName ?: "") }.getOrNull()
            val targetTime = when (bucket) {
                TodayTimeBucket.Morning -> LocalTime.of(9, 0)
                TodayTimeBucket.Afternoon -> LocalTime.of(15, 0)
                TodayTimeBucket.Tonight -> LocalTime.of(18, 0)
                null -> if (baseReminder.timeEnabled && baseReminder.dueAt != null) {
                    java.time.Instant.ofEpochMilli(baseReminder.dueAt).atZone(systemZone).toLocalTime()
                } else LocalTime.of(9, 0)
            }
            val dueMillis = java.time.ZonedDateTime.of(today, targetTime, systemZone).toInstant().toEpochMilli()
            baseReminder.copy(dateEnabled = true, timeEnabled = true, dueAt = dueMillis)
        } else {
            val dueMillis = baseReminder.dueAt ?: java.time.ZonedDateTime.of(today, LocalTime.of(9, 0), systemZone).toInstant().toEpochMilli()
            baseReminder.copy(dateEnabled = true, dueAt = dueMillis)
        }
        "scheduled" -> {
            val allScheduled = userLists.filter { !it.isGroup }.flatMap { it.reminders }.filter { smartListMatches("scheduled", it) }
            val buckets = buildScheduledTimelineBuckets(today, allScheduled, systemZone)
            val targetBucket = buckets.firstOrNull { it.key == drop.targetSectionId }
            if (targetBucket != null) {
                val time = if (baseReminder.timeEnabled && baseReminder.dueAt != null) {
                    java.time.Instant.ofEpochMilli(baseReminder.dueAt).atZone(systemZone).toLocalTime()
                } else LocalTime.of(9, 0)
                val dueMillis = java.time.ZonedDateTime.of(targetBucket.defaultDraftDate, time, systemZone).toInstant().toEpochMilli()
                baseReminder.copy(dateEnabled = true, dueAt = dueMillis)
            } else baseReminder
        }
        "flagged" -> baseReminder.copy(flagged = true)
        "urgent" -> reminderWithUrgent(baseReminder, true, systemZone)
        else -> baseReminder
    }

    val srcId = drop.sourceListId
    if (srcId != null && srcId != targetList.id) {
        val srcList = userLists.firstOrNull { !it.isGroup && it.id == srcId }
        if (srcList != null) {
            val updatedSrc = srcList.reminders.mapNotNull { rem ->
                when (val m = drop.moving) {
                    is ReminderDragEntry.MainTask -> if (rem.id == m.reminder.id) null else rem
                    is ReminderDragEntry.SubTask -> if (rem.id == m.parentId) {
                        rem.copy(subtasks = rem.subtasks.filterNot { it.id == m.subtask.id })
                    } else rem
                    else -> rem
                }
            }
            onChange(srcList.copy(reminders = updatedSrc, count = updatedSrc.count { !it.completed }))
        } else {
            onRemoveFromExternalSource(srcId, drop.moving)
        }
    }

    val cleanedTarget = if (srcId != targetList.id) {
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

    val sameListAnchor = drop.rest.drop(drop.targetIndexInRest)
        .firstOrNull { it is ReminderDragEntry.MainTask && it.sourceListId == targetList.id } as? ReminderDragEntry.MainTask
    if (srcId != targetList.id) {
        updatedReminder = updatedReminder.copy(sectionId = sameListAnchor?.reminder?.sectionId)
    } else if (sameListAnchor != null) {
        updatedReminder = updatedReminder.copy(sectionId = sameListAnchor.reminder.sectionId)
    }

    val result = cleanedTarget.toMutableList()
    val insertPos = if (sameListAnchor != null) {
        result.indexOfFirst { it.id == sameListAnchor.reminder.id }.let { if (it < 0) result.size else it }
    } else {
        result.size
    }
    result.add(insertPos.coerceIn(0, result.size), updatedReminder)
    onChange(targetList.copy(reminders = result, count = result.count { !it.completed }))
    scheduleReminder(updatedReminder, targetList.id)
}
