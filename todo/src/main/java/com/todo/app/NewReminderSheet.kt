package com.todo.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.NavEntry
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassDimensions
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.glassBackdropSource
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavDisplay
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavHeaderMotion
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioEditableText
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.Locale

private const val ROUTE_MAIN = "new-reminder-main"
private const val ROUTE_TIMEZONE = "new-reminder-timezone"
private const val ROUTE_LIST = "new-reminder-list"
private const val ROUTE_DETAILS = "new-reminder-details"
private const val ROUTE_SECTION = "new-reminder-section"
private const val ROUTE_TAGS = "new-reminder-tags"
private const val ROUTE_SUBTASKS = "new-reminder-subtasks"
private const val ROUTE_CONTACTS = "new-reminder-contacts"

@Composable
internal fun NewReminderSheet(
    visible: Boolean,
    userLists: List<UserList>,
    initialTargetListId: String?,
    editingReminder: ListReminder? = null,
    editingListId: String? = null,
    initialSectionId: String? = null,
    initialTags: List<String> = emptyList(),
    initialDate: java.time.LocalDate? = null,
    startOnDetails: Boolean = false,
    onDismissRequest: () -> Unit,
    onSaveReminder: (targetListId: String, reminder: ListReminder) -> Unit,
    viewOnlyUntilEdit: Boolean = false,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val destinations = remember(userLists) { userLists.filter { it.listType != UserListType.SmartList } }
    val selectableLists = remember(destinations) { destinations.filterNot { it.isGroup } }
    val resolvedInitialListId = remember(selectableLists, initialTargetListId, editingListId) {
        editingListId?.takeIf { id -> selectableLists.any { it.id == id } }
            ?: initialTargetListId?.takeIf { id -> selectableLists.any { it.id == id } }
            ?: selectableLists.firstOrNull()?.id
            ?: "reminders"
    }

    var draft by remember {
        mutableStateOf(
            if (editingReminder != null && editingListId != null) {
                NewReminderDraft.fromReminder(editingReminder, editingListId)
            } else {
                NewReminderDraft(targetListId = resolvedInitialListId)
            },
        )
    }

    val rootRoute = if (startOnDetails) ROUTE_DETAILS else ROUTE_MAIN
    val backStack = remember { mutableStateListOf(rootRoute) }
    val motion = remember { GlasmioNavHeaderMotion(backStack.last()) }
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val mainScrollState = rememberScrollState()
    val detailsScrollState = rememberScrollState()
    val sectionScrollState = rememberScrollState()
    val tagsScrollState = rememberScrollState()
    val subtasksScrollState = rememberScrollState()
    val tzListState = rememberLazyListState()
    val listSelectionState = rememberLazyListState()
    val contactsListState = rememberLazyListState()
    var initialDraftSnapshot by remember { mutableStateOf<NewReminderDraft?>(null) }

    val lockUntilEdit = viewOnlyUntilEdit && editingReminder != null
    var editing by remember(visible, editingReminder?.id, lockUntilEdit) { mutableStateOf(!lockUntilEdit) }
    val viewOnly = lockUntilEdit && !editing

    var discardMenuExpanded by remember { mutableStateOf(false) }
    val xmarkMenuAnchor = rememberGlasmioMenuAnchorState()
    var showCustomRepeatSheet by remember { mutableStateOf(false) }
    val customRepeatSheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    var showTagsSheet by remember { mutableStateOf(false) }
    val tagsSheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    var pendingSheetTagField by remember { mutableStateOf(TextFieldValue()) }
    var pendingPageTagField by remember { mutableStateOf(TextFieldValue()) }
    var pendingLinkUrlField by remember { mutableStateOf(TextFieldValue()) }
    var linksSheetTargetUrl by remember { mutableStateOf<String?>(null) }
    var showAlarmPermissionDialog by remember { mutableStateOf(false) }
    var pendingUrgentPermissionFlow by remember { mutableStateOf(false) }
    var requestedNotificationPermission by remember { mutableStateOf(false) }
    var pendingDismissAfterPermission by remember { mutableStateOf(false) }

    // Urgent real Android permission & capability inspection
    var urgentStatus by remember { mutableStateOf(ReminderAlarmScheduler.inspectUrgentCapabilities(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    // True once the sheet really went to the background (a system settings page opened) while a
    // permission flow was pending, so the resume that follows is the user coming back.
    var pausedWhilePending by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && pendingUrgentPermissionFlow) {
                pausedWhilePending = true
            }
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = ReminderAlarmScheduler.inspectUrgentCapabilities(context)
                urgentStatus = updated
                if (!updated.canSetExactUrgentAlarm && draft.urgent) {
                    draft = draft.copy(urgent = false)
                }
                if (pendingUrgentPermissionFlow && pausedWhilePending) {
                    pausedWhilePending = false
                    pendingUrgentPermissionFlow = false
                    if (updated.canSetExactUrgentAlarm) {
                        val nextZ = java.time.Instant.ofEpochMilli(
                            nextWholeHourOnDay(if (draft.dateEnabled) draft.selectedDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() else null, java.time.ZoneId.systemDefault()),
                        ).atZone(java.time.ZoneId.systemDefault())
                        draft = draft.copy(
                            dateEnabled = true,
                            timeEnabled = true,
                            selectedDate = if (draft.dateEnabled && draft.timeEnabled) draft.selectedDate else nextZ.toLocalDate(),
                            selectedTime = if (draft.dateEnabled && draft.timeEnabled) draft.selectedTime else nextZ.toLocalTime(),
                            urgent = true,
                            isCalendarExpanded = false,
                            isTimePickerExpanded = false,
                        )
                    } else {
                        // Still missing something: ask again (the dialog names the next missing
                        // permission) until the user grants it or taps "Not now".
                        if (draft.urgent) draft = draft.copy(urgent = false)
                        showAlarmPermissionDialog = true
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // The system permission dialog paused the sheet; the resume right after this callback is
        // not the user returning from a settings page.
        pausedWhilePending = false
        val updated = ReminderAlarmScheduler.inspectUrgentCapabilities(context)
        urgentStatus = updated
        if (pendingDismissAfterPermission) {
            pendingDismissAfterPermission = false
            onDismissRequest()
            return@rememberLauncherForActivityResult
        }
        if (pendingUrgentPermissionFlow) {
            when {
                updated.canSetExactUrgentAlarm -> {
                    pendingUrgentPermissionFlow = false
                    val nextZ = java.time.Instant.ofEpochMilli(
                        nextWholeHourOnDay(if (draft.dateEnabled) draft.selectedDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() else null, java.time.ZoneId.systemDefault()),
                    ).atZone(java.time.ZoneId.systemDefault())
                    draft = draft.copy(
                        dateEnabled = true,
                        timeEnabled = true,
                        selectedDate = if (draft.dateEnabled && draft.timeEnabled) draft.selectedDate else nextZ.toLocalDate(),
                        selectedTime = if (draft.dateEnabled && draft.timeEnabled) draft.selectedTime else nextZ.toLocalTime(),
                        urgent = true,
                        isCalendarExpanded = false,
                        isTimePickerExpanded = false,
                    )
                }
                updated.notificationsGranted && !updated.exactAlarmGranted -> {
                    ReminderAlarmScheduler.openExactAlarmSettings(context)
                }
                !granted -> {
                    val act = context.findHostActivity()
                    val showRationale = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        act != null &&
                        ActivityCompat.shouldShowRequestPermissionRationale(act, Manifest.permission.POST_NOTIFICATIONS)
                    if (!showRationale) {
                        ReminderAlarmScheduler.openAlarmOrNotificationSettings(context, updated)
                    } else {
                        pendingUrgentPermissionFlow = false
                    }
                }
                else -> {
                    pendingUrgentPermissionFlow = false
                    showAlarmPermissionDialog = true
                }
            }
        }
    }

    fun launchNotificationPermissionIfNeeded(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return true
        }
        return false
    }

    fun requestNotificationPermissionIfNeeded() {
        launchNotificationPermissionIfNeeded()
    }

    fun handleToggleUrgent(enabled: Boolean) {
        if (!enabled) {
            pendingUrgentPermissionFlow = false
            draft = draft.copy(urgent = false)
            return
        }
        val latest = ReminderAlarmScheduler.inspectUrgentCapabilities(context)
        urgentStatus = latest
        if (latest.canSetExactUrgentAlarm) {
            val nextZ = java.time.Instant.ofEpochMilli(
                nextWholeHourOnDay(if (draft.dateEnabled) draft.selectedDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() else null, java.time.ZoneId.systemDefault()),
            ).atZone(java.time.ZoneId.systemDefault())
            draft = draft.copy(
                dateEnabled = true,
                timeEnabled = true,
                selectedDate = if (draft.dateEnabled && draft.timeEnabled) draft.selectedDate else nextZ.toLocalDate(),
                selectedTime = if (draft.dateEnabled && draft.timeEnabled) draft.selectedTime else nextZ.toLocalTime(),
                urgent = true,
                isCalendarExpanded = false,
                isTimePickerExpanded = false,
            )
        } else {
            if (draft.urgent) draft = draft.copy(urgent = false)
            showAlarmPermissionDialog = true
        }
    }

    val allExistingTags = remember(userLists) {
        userLists.filter { !it.isGroup }
            .flatMap { it.reminders }
            .flatMap { it.tags }
            .distinct()
            .sorted()
    }

    // A remote reorder or a refreshed list ID must not reinitialize a sheet being edited.
    LaunchedEffect(visible, editingReminder?.id) {
        if (visible) {
            backStack.clear()
            backStack.add(rootRoute)
            discardMenuExpanded = false
            showCustomRepeatSheet = false
            showTagsSheet = false
            pendingLinkUrlField = TextFieldValue()
            linksSheetTargetUrl = null
            showAlarmPermissionDialog = false
            pendingUrgentPermissionFlow = false
            requestedNotificationPermission = false
            urgentStatus = ReminderAlarmScheduler.inspectUrgentCapabilities(context)
            val created = if (editingReminder != null && editingListId != null) {
                NewReminderDraft.fromReminder(editingReminder, editingListId)
            } else {
                NewReminderDraft(
                    targetListId = resolvedInitialListId,
                    sectionId = initialSectionId,
                    tags = initialTags,
                    dateEnabled = initialDate != null,
                    selectedDate = initialDate ?: java.time.LocalDate.now(),
                    timeZoneId = ZoneId.systemDefault().id,
                )
            }
            draft = created
            initialDraftSnapshot = created

        } else {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            showCustomRepeatSheet = false
            showTagsSheet = false
            pendingLinkUrlField = TextFieldValue()
            linksSheetTargetUrl = null
            showAlarmPermissionDialog = false
            pendingUrgentPermissionFlow = false
            discardMenuExpanded = false
        }
    }

    val hasDiscardableChanges = if (initialDraftSnapshot != null) {
        draft != initialDraftSnapshot
    } else {
        draft.hasChanges
    }
    val canSaveCurrent = draft.canSave

    fun closeSheetCleanly() {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
        discardMenuExpanded = false
        onDismissRequest()
    }

    fun attemptCloseSheet() {
        if (hasDiscardableChanges) {
            if (!discardMenuExpanded) discardMenuExpanded = true
        } else {
            closeSheetCleanly()
        }
    }

    var confirmAutomaticPlace by remember(visible) { mutableStateOf(false) }

    fun saveAndClose(allowAutomaticPlace: Boolean = false) {
        if (!canSaveCurrent) return
        val latestId = editingReminder?.id?.let(context::uploadedId)
        val source = editingReminder?.let { original ->
            selectableLists.firstOrNull { list ->
                list.reminders.any { it.id == original.id || it.id == latestId }
            }
        }
        val target = if (source != null && draft.targetListId == editingListId) source.id
            else draft.targetListId.takeIf { id -> selectableLists.any { it.id == id } } ?: context.uploadedId(draft.targetListId)
        if (selectableLists.none { it.id == target }) {
            val message = if (selectableLists.isEmpty()) R.string.action_new_list else R.string.select_list_title
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
            if (selectableLists.isNotEmpty() && backStack.lastOrNull() != ROUTE_LIST) backStack.add(ROUTE_LIST)
            return
        }
        focusManager.clearFocus(force = true)
        keyboard?.hide()
        val rawPendingUrl = pendingLinkUrlField.text.trim()
        val effectiveDraft = if (rawPendingUrl.isNotEmpty()) {
            val norm = normalizeWebUrl(rawPendingUrl)
            if (norm == null) {
                android.widget.Toast.makeText(context, R.string.error_invalid_url, android.widget.Toast.LENGTH_SHORT).show()
                return
            }
            if (draft.webLinks.any { normalizeWebUrl(it.url) == norm }) {
                android.widget.Toast.makeText(context, R.string.error_duplicate_url, android.widget.Toast.LENGTH_SHORT).show()
                return
            }
            val updatedLinks = listOf(ReminderWebLink(url = norm))
            draft.copy(webLinks = updatedLinks, url = updatedLinks.firstOrNull()?.url.orEmpty()).also {
                draft = it
                pendingLinkUrlField = TextFieldValue()
            }
        } else {
            draft
        }
        val proposed = effectiveDraft.toReminder(
            existingCreatedAt = editingReminder?.createdAt,
            completed = editingReminder?.completed ?: false,
            existingCompletedAt = editingReminder?.completedAt,
        )
        val current = source?.reminders?.firstOrNull { it.id == editingReminder.id || it.id == latestId }
            ?: editingReminder
        val initial = initialDraftSnapshot
        val reminder = if (current != null && initial != null) effectiveDraft.applyEdits(initial, current, proposed)
            else proposed
        if (!allowAutomaticPlace && ICloudRemindersController.enabled &&
            ICloudRemindersController.syncMode != ICloudSyncMode.DownloadOnly &&
            reminder.locationEnabled && reminder.locationPreset == ReminderLocationPreset.Custom &&
            reminder.locationName.isNotBlank() && reminder.locationLatitude == null &&
            (editingReminder?.locationName != reminder.locationName ||
                editingReminder.locationPreset != reminder.locationPreset ||
                editingReminder.locationTrigger != reminder.locationTrigger ||
                !editingReminder.locationEnabled)
        ) {
            confirmAutomaticPlace = true
            return
        }
        val dueAt = reminder.dueAt
        val launchedPermissionPrompt = !requestedNotificationPermission && !reminder.completed && dueAt != null &&
            computeNextOccurrenceMillis(reminder, dueAt) != null &&
            launchNotificationPermissionIfNeeded()
        onSaveReminder(target, reminder)
        if (launchedPermissionPrompt) {
            pendingDismissAfterPermission = true
            return
        }
        onDismissRequest()
    }

    val currentRoute = backStack.lastOrNull() ?: rootRoute
    val blurDistPx = with(density) { 24.dp.toPx() }
    val mainBlurProgress by remember(mainScrollState, blurDistPx) {
        derivedStateOf { (mainScrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val detailsBlurProgress by remember(detailsScrollState, blurDistPx) {
        derivedStateOf { (detailsScrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val sectionBlurProgress by remember(sectionScrollState, blurDistPx) {
        derivedStateOf { (sectionScrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val tagsBlurProgress by remember(tagsScrollState, blurDistPx) {
        derivedStateOf { (tagsScrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val subtasksBlurProgress by remember(subtasksScrollState, blurDistPx) {
        derivedStateOf { (subtasksScrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val tzBlurProgress = rememberGlasmioHeaderScrollEdge(tzListState)
    val listBlurProgress = rememberGlasmioHeaderScrollEdge(listSelectionState)
    val contactsBlurProgress = rememberGlasmioHeaderScrollEdge(contactsListState)
    val activeTopBarBlur = when (currentRoute) {
        ROUTE_TIMEZONE -> tzBlurProgress
        ROUTE_LIST -> listBlurProgress
        ROUTE_CONTACTS -> contactsBlurProgress
        ROUTE_DETAILS -> detailsBlurProgress
        ROUTE_SECTION -> sectionBlurProgress
        ROUTE_TAGS -> tagsBlurProgress
        ROUTE_SUBTASKS -> subtasksBlurProgress
        else -> mainBlurProgress
    }

    // Stacked-sheet backplate shrink tracks Custom Repeat sheet's live vertical progress (0f..1f)
    // so New Reminder scales smoothly back to 1.0 as Custom slides away, with zero lag.
    val stackedProgress = if (visible) {
        maxOf(
            if (showCustomRepeatSheet || customRepeatSheetState.progress > 0f) customRepeatSheetState.progress else 0f,
            if (showTagsSheet || tagsSheetState.progress > 0f) tagsSheetState.progress else 0f,
        )
    } else 0f

    BackHandler(enabled = visible && currentRoute != rootRoute) {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }
    BackHandler(enabled = visible && currentRoute == rootRoute && !showCustomRepeatSheet && !showTagsSheet) {
        attemptCloseSheet()
    }

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = { closeSheetCleanly() },
        sheetState = sheetState,
        title = stringResource(
            when {
                startOnDetails -> R.string.label_details
                editingReminder != null -> R.string.edit_reminder_title
                else -> R.string.new_reminder_title
            },
        ),
        topBarBlurProgress = activeTopBarBlur,
        showGrabber = false,
        onDismissAttempt = if (hasDiscardableChanges) {
            {
                if (!discardMenuExpanded && !showCustomRepeatSheet && !showTagsSheet) {
                    discardMenuExpanded = true
                }
            }
        } else null,
        modifier = if (stackedProgress > 0.001f) {
            Modifier.graphicsLayer {
                val s = 1f - 0.05f * stackedProgress
                scaleX = s
                scaleY = s
                translationY = (-8).dp.toPx() * stackedProgress
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
        } else Modifier,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                val barTitle = when (currentRoute) {
                    ROUTE_TIMEZONE -> stringResource(R.string.label_time_zone)
                    ROUTE_LIST -> stringResource(R.string.label_list)
                    ROUTE_DETAILS -> stringResource(R.string.label_details)
                    ROUTE_SECTION -> stringResource(R.string.label_section)
                    ROUTE_TAGS -> stringResource(R.string.label_tags)
                    ROUTE_SUBTASKS -> stringResource(R.string.label_subtasks)
                    ROUTE_CONTACTS -> stringResource(R.string.title_contacts)
                    else -> stringResource(
                        when {
                            editingReminder != null -> R.string.edit_reminder_title
                            else -> R.string.new_reminder_title
                        },
                    )
                }

                val navigationContent: @Composable () -> Unit = {
                    if (currentRoute == rootRoute) {
                        AnimatedVisibility(
                            visible = !lockUntilEdit || !editing,
                            enter = fadeIn() + scaleIn(initialScale = .85f),
                            exit = fadeOut() + scaleOut(targetScale = .85f),
                        ) {
                        Box {
                            GlasmioSheetToolbarButton(
                                onClick = { attemptCloseSheet() },
                                modifier = Modifier.glasmioMenuAnchor(
                                    xmarkMenuAnchor,
                                    onOpenMenu = { attemptCloseSheet() },
                                ),
                            ) {
                                SfIcon("xmark", stringResource(R.string.action_close))
                            }
                            GlasmioMenu(
                                expanded = discardMenuExpanded,
                                onExpandedChange = { discardMenuExpanded = it },
                                itemCount = 2,
                                menuWidth = 248.dp,
                                heightOverride = 114.dp,
                                menuAnchorState = xmarkMenuAnchor,
                                externalAnchorBounds = xmarkMenuAnchor.bounds,
                                morphFromAnchor = true,
                                expandFromAnchor = Alignment.Start,
                                anchor = {},
                            ) { _, close ->
                            val discardPromptRes = R.string.discard_reminder_title
                                Text(
                                    text = stringResource(discardPromptRes),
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
                                        .clickable {
                                            close()
                                            closeSheetCleanly()
                                        }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_discard_changes),
                                        color = Color(0xFFFF3B30),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        }
                    } else {
                        GlasmioSheetToolbarButton(
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboard?.hide()
                                if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                            },
                        ) {
                            SfIcon(SfSymbol.ChevronBack, stringResource(R.string.action_back), mirrored = true)
                        }
                    }
                }

                val actionsContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    if (currentRoute == rootRoute && lockUntilEdit) {
                        // Same morphing Edit -> checkmark button as the template library.
                        val dimensions = LocalGlassDimensions.current
                        val buttonWidth by animateDpAsState(
                            if (editing) dimensions.iconButtonSize else 68.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow), label = "edit action width",
                        )
                        val buttonHeight by animateDpAsState(
                            if (editing) dimensions.iconButtonSize else dimensions.controlHeight,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow), label = "edit action height",
                        )
                        Box(Modifier.width(68.dp).height(maxOf(dimensions.iconButtonSize, dimensions.controlHeight)), contentAlignment = Alignment.CenterEnd) {
                            GlassSurface(
                                onClick = { if (!editing) editing = true else if (canSaveCurrent) saveAndClose() },
                                modifier = Modifier.width(buttonWidth).height(buttonHeight),
                                shape = CircleShape,
                                style = GlassSurfaceStyle.Navigation,
                                emphasis = if (editing) GlassEmphasis.Prominent else GlassEmphasis.Regular,
                                navigationSurfaceColor = ConfirmationBlue.takeIf { editing },
                                pixelSkinEnabled = !editing,
                            ) {
                                Crossfade(targetState = editing, label = "edit action content") { editing ->
                                    if (editing) {
                                        SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White)
                                    } else {
                                        CalendarText(stringResource(R.string.copy_new_reminder_sheet_edit), color = colors.content, fontSize = 17.sp)
                                    }
                                }
                            }
                        }
                    } else if (currentRoute == rootRoute) {
                        val doneDesc = stringResource(R.string.action_done)
                        ConfirmationIconButton(
                            onClick = { saveAndClose() },
                            enabled = canSaveCurrent,
                            modifier = Modifier.semantics { contentDescription = doneDesc },
                        ) {
                            ReminderCheckmarkIcon(tint = Color.White, size = 18.dp)
                        }
                    } else if (currentRoute == ROUTE_CONTACTS) {
                        GlasmioSheetToolbarButton(
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboard?.hide()
                                if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                            },
                        ) {
                            SfIcon("xmark", stringResource(R.string.action_close))
                        }
                    }
                }

                    GlasmioSheetTopToolbar(
                        title = barTitle,
                        navigation = navigationContent,
                        actions = actionsContent,
                    )
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            GlasmioNavDisplay(
                backStack = backStack,
                motion = motion,
                modifier = Modifier.fillMaxSize(),
                onBack = {
                    if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    else attemptCloseSheet()
                },
                entryProvider = { route ->
                    NavEntry(key = route, contentKey = route) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(LocalGlassColors.current.groupedBackground.copy(alpha = 1f)),
                        ) {
                            when (route) {
                                ROUTE_TIMEZONE -> TimeZoneSelectionPage(
                                    selectedZoneId = draft.timeZoneId,
                                    listState = tzListState,
                                    onSelectZone = { zoneId ->
                                        draft = draft.copy(timeZoneId = zoneId)
                                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                                    },
                                )
                                ROUTE_LIST -> ListSelectionPage(
                                    userLists = destinations,
                                    selectedListId = draft.targetListId,
                                    listState = listSelectionState,
                                    onSelectList = { listId ->
                                        val selectedList = selectableLists.firstOrNull { it.id == listId }
                                        val sectionStillValid = selectedList?.sections?.any { it.id == draft.sectionId } == true
                                        draft = draft.copy(
                                            targetListId = listId,
                                            sectionId = if (sectionStillValid) draft.sectionId else null,
                                        )
                                    },
                                )
                                ROUTE_DETAILS -> DetailsSubpage(
                                    draft = draft,
                                    targetList = selectableLists.firstOrNull { it.id == draft.targetListId },
                                    allExistingTags = allExistingTags,
                                    showScheduleCards = startOnDetails,
                                    urgentStatus = urgentStatus,
                                    pendingLinkUrl = pendingLinkUrlField,
                                    onPendingLinkUrlChange = { pendingLinkUrlField = it },
                                    onOpenLinksSheet = { url ->
                                        focusManager.clearFocus(force = true)
                                        keyboard?.hide()
                                        linksSheetTargetUrl = url
                                    },
                                    onUpdateDraft = { draft = it },
                                    onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                                    onToggleUrgent = ::handleToggleUrgent,
                                    onOpenCustomRepeat = {
                                        focusManager.clearFocus(force = true)
                                        keyboard?.hide()
                                        showCustomRepeatSheet = true
                                    },
                                    onOpenTimeZone = {
                                        focusManager.clearFocus(force = true)
                                        keyboard?.hide()
                                        if (backStack.lastOrNull() != ROUTE_TIMEZONE) backStack.add(ROUTE_TIMEZONE)
                                    },
                                    onOpenList = {
                                        focusManager.clearFocus(force = true)
                                        keyboard?.hide()
                                        if (backStack.lastOrNull() != ROUTE_LIST) backStack.add(ROUTE_LIST)
                                    },
                                    onOpenSection = {
                                        focusManager.clearFocus(force = true)
                                        keyboard?.hide()
                                        if (backStack.lastOrNull() != ROUTE_SECTION) backStack.add(ROUTE_SECTION)
                                    },
                                    onOpenTags = {
                                        focusManager.clearFocus(force = true)
                                        keyboard?.hide()
                                        showTagsSheet = true
                                    },
                                    onOpenSubtasks = {
                                        focusManager.clearFocus(force = true)
                                        keyboard?.hide()
                                        if (backStack.lastOrNull() != ROUTE_SUBTASKS) backStack.add(ROUTE_SUBTASKS)
                                    },
                                    onOpenContacts = {
                                        focusManager.clearFocus(force = true)
                                        keyboard?.hide()
                                        if (backStack.lastOrNull() != ROUTE_CONTACTS) backStack.add(ROUTE_CONTACTS)
                                    },
                                    onOpenLearnMore = {
                                        if (draft.urgent) {
                                            ReminderAlarmScheduler.openAlarmOrNotificationSettings(context, urgentStatus)
                                        }
                                    },
                                    scrollState = detailsScrollState,
                                )
                                ROUTE_SECTION -> SectionSelectionPage(
                                    sections = selectableLists.firstOrNull { it.id == draft.targetListId }?.sections.orEmpty(),
                                    selectedSectionId = draft.sectionId,
                                    onSelectSection = { secId ->
                                        draft = draft.copy(sectionId = secId)
                                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                                    },
                                    scrollState = sectionScrollState,
                                )
                                ROUTE_TAGS -> TagsEditorPage(
                                    tags = draft.tags,
                                    allExistingTags = allExistingTags,
                                    onUpdateTags = { updated -> draft = draft.copy(tags = updated) },
                                    scrollState = tagsScrollState,
                                    pendingInput = pendingPageTagField,
                                    onPendingInputChange = { pendingPageTagField = it },
                                )
                                ROUTE_SUBTASKS -> SubtasksEditorPage(
                                    subtasks = draft.subtasks,
                                    onUpdateSubtasks = { updated -> draft = draft.copy(subtasks = updated) },
                                    scrollState = subtasksScrollState,
                                )
                                ROUTE_CONTACTS -> ContactsSelectionPage(
                                selectedContactName = draft.messagingContactName,
                                    listState = contactsListState,
                                    onSelectContact = { name ->
                                            draft = draft.copy(
                                                whenMessagingEnabled = true,
                                                messagingContactName = name,
                                            )
                                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                                    },
                                )
                            else -> {
                                        NewReminderMainBody(
                                            draft = draft,
                                            onDraftChange = { draft = it },
                                            pendingLinkUrl = pendingLinkUrlField,
                                            onPendingLinkUrlChange = { pendingLinkUrlField = it },
                                            onOpenLinksSheet = { url ->
                                                focusManager.clearFocus(force = true)
                                                keyboard?.hide()
                                                linksSheetTargetUrl = url
                                            },
                                            userLists = selectableLists,
                                            scrollState = mainScrollState,
                                            urgentStatus = urgentStatus,
                                            onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                                            onToggleUrgent = ::handleToggleUrgent,
                                            onOpenCustomRepeat = {
                                                focusManager.clearFocus(force = true)
                                                keyboard?.hide()
                                                showCustomRepeatSheet = true
                                            },
                                            onOpenTimeZone = {
                                                focusManager.clearFocus(force = true)
                                                keyboard?.hide()
                                                if (backStack.lastOrNull() != ROUTE_TIMEZONE) backStack.add(ROUTE_TIMEZONE)
                                            },
                                            onOpenList = {
                                                focusManager.clearFocus(force = true)
                                                keyboard?.hide()
                                                if (backStack.lastOrNull() != ROUTE_LIST) backStack.add(ROUTE_LIST)
                                            },
                                            onOpenDetails = {
                                                focusManager.clearFocus(force = true)
                                                keyboard?.hide()
                                                if (backStack.lastOrNull() != ROUTE_DETAILS) backStack.add(ROUTE_DETAILS)
                                            },
                                        )
                                }
                            }
                        }
                    }
                },
            )

            if (viewOnly) {
                // Swallow taps so nothing is editable until "Edit" is pressed; keep scrolling working.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollable(
                            state = androidx.compose.foundation.gestures.rememberScrollableState { delta ->
                                when {
                                    startOnDetails -> detailsScrollState
                                    else -> mainScrollState
                                }.dispatchRawDelta(-delta)
                                delta
                            },
                            orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
                        )
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                )
            }

            if (confirmAutomaticPlace) {
                GlasmioAlertDialog(
                    visible = true,
                    title = stringResource(R.string.place_confirm_title),
                    message = stringResource(R.string.place_confirm_body),
                    onDismissRequest = { confirmAutomaticPlace = false },
                    buttonLayout = GlasmioAlertButtonLayout.Stacked,
                    buttons = listOf(
                        GlasmioAlertButtonSpec(
                            label = stringResource(R.string.place_choose),
                            onClick = {
                                confirmAutomaticPlace = false
                                if (backStack.lastOrNull() != ROUTE_DETAILS) backStack.add(ROUTE_DETAILS)
                            },
                        ),
                        GlasmioAlertButtonSpec(
                            label = stringResource(R.string.place_automatic),
                            onClick = {
                                confirmAutomaticPlace = false
                                saveAndClose(allowAutomaticPlace = true)
                            },
                        ),
                    ),
                )
            }

            if (stackedProgress > 0.001f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 0.16f * stackedProgress }
                        .background(Color.Black),
                )
            }
        }
    }

    CustomRepeatSheet(
        visible = visible && showCustomRepeatSheet,
        startDate = draft.selectedDate,
        initialFrequency = draft.customFrequency,
        initialInterval = draft.customInterval,
        initialWeekdays = draft.customWeekdays,
        initialMonthDays = draft.customMonthDays,
        initialYearMonths = draft.customYearMonths,
        initialYearDays = draft.customYearDays,
        initialPatternMode = draft.customPatternMode,
        initialOrdinal = draft.customOrdinal,
        initialWeekdayOption = draft.customWeekdayOption,
        sheetState = customRepeatSheetState,
        onDismiss = { showCustomRepeatSheet = false },
        onConfirm = { freq, interval, weekdays, monthDays, yearMonths, yearDays, patternMode, ordinal, weekdayOption ->
                draft = draft.copy(
                    repeatPreset = RepeatPreset.Custom,
                    customFrequency = freq,
                    customInterval = interval,
                    customWeekdays = weekdays,
                    customMonthDays = monthDays,
                    customYearMonths = yearMonths,
                    customYearDays = yearDays,
                    customPatternMode = patternMode,
                    customOrdinal = ordinal,
                    customWeekdayOption = weekdayOption,
                )
            showCustomRepeatSheet = false
        },
    )

    LaunchedEffect(visible, currentRoute) {
        if (currentRoute != ROUTE_TAGS && pendingPageTagField.text.isNotBlank()) {
            val next = mergePendingTag(draft.tags, pendingPageTagField.text)
            if (next != draft.tags) draft = draft.copy(tags = next)
            pendingPageTagField = TextFieldValue()
        }
    }
    GlasmioBottomSheet(
        visible = visible && showTagsSheet,
        onDismissRequest = {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            pendingSheetTagField = TextFieldValue()
            showTagsSheet = false
        },
        sheetState = tagsSheetState,
        title = stringResource(R.string.label_tags),
        topBarBlurProgress = tagsBlurProgress,
        showGrabber = false,
        topBar = {
            GlasmioSheetTopToolbar(
                title = stringResource(R.string.label_tags),
                navigation = null,
                actions = {
                    ConfirmationIconButton(
                        onClick = {
                            val next = mergePendingTag(draft.tags, pendingSheetTagField.text)
                            if (next != draft.tags) draft = draft.copy(tags = next)
                            pendingSheetTagField = TextFieldValue()
                            focusManager.clearFocus(force = true)
                            keyboard?.hide()
                            showTagsSheet = false
                        }) {
                        ReminderCheckmarkIcon(tint = Color.White, size = 18.dp)
                    }
                },
            )
        },
    ) {
        TagsEditorPage(
            tags = draft.tags,
            allExistingTags = allExistingTags,
            onUpdateTags = { updated -> draft = draft.copy(tags = updated) },
            scrollState = tagsScrollState,
            pendingInput = pendingSheetTagField,
            onPendingInputChange = { pendingSheetTagField = it },
        )
    }

    LinksAndStateSheet(
        visible = visible && linksSheetTargetUrl != null,
        links = draft.webLinks,
        initialSelectedUrl = linksSheetTargetUrl,
        editable = !viewOnly,
        onDismiss = { linksSheetTargetUrl = null },
        onLinksChange = { next ->
            draft = draft.copy(webLinks = next, url = next.firstOrNull()?.url.orEmpty())
        },
    )

    val alarmDialogMessage = when {
        !urgentStatus.notificationsGranted && !urgentStatus.exactAlarmGranted ->
            stringResource(R.string.alarm_permission_dialog_message_both)
        !urgentStatus.notificationsGranted ->
            stringResource(R.string.alarm_permission_dialog_message_notifications)
        !urgentStatus.exactAlarmGranted ->
            stringResource(R.string.alarm_permission_dialog_message_exact_alarm)
        !urgentStatus.fullScreenIntentGranted ->
            stringResource(R.string.alarm_permission_dialog_message_full_screen)
        !urgentStatus.overlayGranted ->
            stringResource(R.string.alarm_permission_dialog_message_overlay)
        !urgentStatus.miuiPermissionsGranted ->
            stringResource(R.string.alarm_permission_dialog_message_miui)
        else ->
            stringResource(R.string.alarm_permission_dialog_message_exact_alarm)
    }
    GlasmioAlertDialog(
        visible = visible && showAlarmPermissionDialog,
        onDismissRequest = {
            showAlarmPermissionDialog = false
            pendingUrgentPermissionFlow = false
            if (draft.urgent) draft = draft.copy(urgent = false)
        },
        title = stringResource(R.string.alarm_permission_dialog_title),
        message = alarmDialogMessage,
        buttonLayout = GlasmioAlertButtonLayout.Stacked,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_request_permission),
                onClick = {
                    showAlarmPermissionDialog = false
                    pendingUrgentPermissionFlow = true
                    pausedWhilePending = false
                    if (!urgentStatus.notificationsGranted) {
                        requestNotificationPermissionIfNeeded()
                    } else if (!urgentStatus.exactAlarmGranted) {
                        ReminderAlarmScheduler.openExactAlarmSettings(context)
                    } else if (!urgentStatus.fullScreenIntentGranted) {
                        ReminderAlarmScheduler.openFullScreenIntentSettings(context)
                    } else if (!urgentStatus.overlayGranted) {
                        ReminderAlarmScheduler.openOverlaySettings(context)
                    } else if (!urgentStatus.miuiPermissionsGranted) {
                        ReminderAlarmScheduler.openMiuiPermissionSettings(context)
                    } else {
                        pendingUrgentPermissionFlow = false
                        val nextZ = java.time.Instant.ofEpochMilli(
                            nextWholeHourOnDay(if (draft.dateEnabled) draft.selectedDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() else null, java.time.ZoneId.systemDefault()),
                        ).atZone(java.time.ZoneId.systemDefault())
                        draft = draft.copy(
                            dateEnabled = true,
                            timeEnabled = true,
                            selectedDate = if (draft.dateEnabled && draft.timeEnabled) draft.selectedDate else nextZ.toLocalDate(),
                            selectedTime = if (draft.dateEnabled && draft.timeEnabled) draft.selectedTime else nextZ.toLocalTime(),
                            urgent = true,
                            isCalendarExpanded = false,
                            isTimePickerExpanded = false,
                        )
                    }
                },
                role = GlasmioAlertButtonRole.Default,
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_not_now),
                onClick = {
                    showAlarmPermissionDialog = false
                    pendingUrgentPermissionFlow = false
                    if (draft.urgent) draft = draft.copy(urgent = false)
                },
                role = GlasmioAlertButtonRole.Cancel,
            ),
        ),
    )
}

internal tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
private fun NewReminderMainBody(
    draft: NewReminderDraft,
    onDraftChange: (NewReminderDraft) -> Unit,
    pendingLinkUrl: TextFieldValue,
    onPendingLinkUrlChange: (TextFieldValue) -> Unit,
    onOpenLinksSheet: (String) -> Unit,
    userLists: List<UserList>,
    scrollState: androidx.compose.foundation.ScrollState,
    urgentStatus: UrgentCapabilityStatus,
    onRequestNotificationPermission: () -> Unit,
    onToggleUrgent: (Boolean) -> Unit,
    onOpenCustomRepeat: () -> Unit,
    onOpenTimeZone: () -> Unit,
    onOpenList: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val safePadding = LocalGlasmioSheetContentPadding.current
    val scope = rememberCoroutineScope()

    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val placeholderText = NewReminderPalette.placeholderText()
    val separatorColor = NewReminderPalette.separatorColor()
    val cardShape = remember { ContinuousRoundedRectangle(26.dp) }
    val locale = Locale.getDefault()
    val isZh = locale.language == "zh"
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }

    // TextFieldValues kept synced with draft to preserve cursor & IME composition
    var titleField by remember(draft.editingReminderId) {
        mutableStateOf(TextFieldValue(draft.title, TextRange(draft.title.length)))
    }
    var notesField by remember(draft.editingReminderId) {
        mutableStateOf(TextFieldValue(draft.notes, TextRange(draft.notes.length)))
    }
    LaunchedEffect(draft.title) {
        if (titleField.text != draft.title) {
            titleField = TextFieldValue(draft.title, TextRange(draft.title.length))
        }
    }
    LaunchedEffect(draft.notes) {
        if (notesField.text != draft.notes) {
            notesField = TextFieldValue(draft.notes, TextRange(draft.notes.length))
        }
    }

    val titleFocusRequester = remember { FocusRequester() }
    val notesFocusRequester = remember { FocusRequester() }
    val urlFocusRequester = remember { FocusRequester() }
    var hasRequestedInitialFocus by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!hasRequestedInitialFocus) {
            hasRequestedInitialFocus = true
            delay(150)
            titleFocusRequester.requestFocus()
            keyboard?.show()
        }
    }
    var notesFocused by remember { mutableStateOf(false) }
    var urlFocused by remember { mutableStateOf(false) }
    var pendingCollapseCheck by remember { mutableIntStateOf(0) }

    // Collapse Notes & URL back to single line smoothly if both are empty and unfocused
    LaunchedEffect(pendingCollapseCheck, notesFocused, urlFocused, draft.notes, draft.webLinks, pendingLinkUrl.text) {
        if (draft.isNotesExpanded && !notesFocused && !urlFocused &&
            draft.notes.isEmpty() && draft.webLinks.isEmpty() && pendingLinkUrl.text.isEmpty()
        ) {
            delay(140)
            if (!notesFocused && !urlFocused && draft.notes.isEmpty() && draft.webLinks.isEmpty() && pendingLinkUrl.text.isEmpty()) {
                onDraftChange(draft.copy(isNotesExpanded = false))
            }
        }
    }

    val layoutSpring = remember {
        spring<androidx.compose.ui.unit.IntSize>(
            dampingRatio = 0.88f,
            stiffness = 380f,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .imePadding()
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = safePadding.calculateTopPadding() + 8.dp,
                bottom = safePadding.calculateBottomPadding() + 28.dp,
            ),
    ) {
        // 1. Title or Describe Reminder card
        GlasmioGroupedList(
            modifier = Modifier
                .fillMaxWidth()
                .cardClip(cardShape)
                .glasmioGroupedListBackground(cardShape)
                .animateContentSize(animationSpec = layoutSpring)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    titleFocusRequester.requestFocus()
                    keyboard?.show()
                },
            framed = false,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (titleField.text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.hint_title_or_describe),
                        fontSize = 17.sp,
                        color = placeholderText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                GlasmioEditableText(
                    value = titleField,
                    onValueChange = { next ->
                        titleField = next
                        if (next.text != draft.title) {
                            onDraftChange(draft.copy(title = next.text))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(titleFocusRequester),
                    singleLine = false,
                    textStyle = TextStyle(
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        color = colors.content,
                    ),
                    cursorBrush = SolidColor(accentBlue),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default,
                    ),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // 2. Notes & URL card (single line collapsing <-> expanded Notes + divider + links)
        NotesAndUrlCard(
            expanded = draft.isNotesExpanded,
            notesField = notesField,
            webLinks = draft.webLinks,
            pendingLinkUrl = pendingLinkUrl,
            notesFocusRequester = notesFocusRequester,
            urlFocusRequester = urlFocusRequester,
            onExpandAndFocusNotes = {
                if (!draft.isNotesExpanded) {
                    onDraftChange(draft.copy(isNotesExpanded = true))
                    scope.launch {
                        delay(40)
                        notesFocusRequester.requestFocus()
                        keyboard?.show()
                    }
                }
            },
            onNotesChange = { next ->
                notesField = next
                if (next.text != draft.notes) {
                    onDraftChange(draft.copy(notes = next.text))
                }
            },
            onPendingLinkUrlChange = onPendingLinkUrlChange,
            onWebLinksChange = { next ->
                onDraftChange(draft.copy(webLinks = next, url = next.firstOrNull()?.url.orEmpty()))
            },
            onOpenLinksSheet = onOpenLinksSheet,
            onNotesFocusChange = { focused ->
                notesFocused = focused
                if (!focused) pendingCollapseCheck++
            },
            onUrlFocusChange = { focused ->
                urlFocused = focused
                if (!focused) pendingCollapseCheck++
            },
            cardShape = cardShape,
        )

        Spacer(Modifier.height(10.dp))

        // 3. Date & Time section
        DateAndTimeSectionCard(
            draft = draft,
            onDraftChange = onDraftChange,
            urgentStatus = urgentStatus,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onToggleUrgent = onToggleUrgent,
            onOpenTimeZone = onOpenTimeZone,
            onOpenLearnMore = {
                if (draft.urgent) {
                    ReminderAlarmScheduler.openAlarmOrNotificationSettings(context, urgentStatus)
                }
            },
            showSectionTitle = true,
            cardShape = cardShape,
            showUrgent = true,
        )

        // 4. Repeat + Early Reminder Card (appears when Date is enabled)
        AnimatedVisibility(
            visible = draft.dateEnabled,
            enter = expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(260, easing = FastOutSlowInEasing),
            ) + fadeIn(tween(220)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(220, easing = FastOutSlowInEasing),
            ) + fadeOut(tween(160)),
        ) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                RepeatAndEarlySectionCard(
                    draft = draft,
                    onDraftChange = onDraftChange,
                    onOpenCustomRepeat = onOpenCustomRepeat,
                    cardShape = cardShape,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // 5. More Options Section
        GlasmioSectionTitle(
            title = stringResource(R.string.section_more_options),
            modifier = Modifier.padding(horizontal = 0.dp),
        )

        val targetList = userLists.firstOrNull { it.id == draft.targetListId } ?: userLists.firstOrNull()
        val listColor = targetList?.color ?: Color(0xFFFF9500)
        val listIcon = targetList?.icon ?: "list.bullet"
        val listName = targetList?.name ?: stringResource(R.string.default_list_reminders)

        // List Card
        GlasmioGroupedList(
            modifier = Modifier
                .fillMaxWidth()
                .cardClip(cardShape)
                .glasmioGroupedListBackground(cardShape),
            framed = false,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onOpenList() }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .calendarChip(listColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon(
                        systemName = listIcon,
                        contentDescription = null,
                        tint = Color.White,
                        size = 15.dp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.label_list),
                    fontSize = 17.sp,
                    color = colors.content,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = listName,
                        fontSize = 17.sp,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ReminderChevronIcon(
                        tint = secondaryText.copy(alpha = 0.7f),
                        size = 14.dp,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Details Card
        GlasmioGroupedList(
            modifier = Modifier
                .fillMaxWidth()
                .cardClip(cardShape)
                .glasmioGroupedListBackground(cardShape),
            framed = false,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onOpenDetails() }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(30.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ReminderInfoCircleIcon(tint = secondaryText, size = 21.dp)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.label_details),
                    fontSize = 17.sp,
                    color = colors.content,
                    modifier = Modifier.weight(1f),
                )
                ReminderChevronIcon(
                    tint = secondaryText.copy(alpha = 0.7f),
                    size = 14.dp,
                )
            }
        }
    }
}

@Composable
private fun NotesAndUrlCard(
    expanded: Boolean,
    notesField: TextFieldValue,
    webLinks: List<ReminderWebLink>,
    pendingLinkUrl: TextFieldValue,
    notesFocusRequester: FocusRequester,
    urlFocusRequester: FocusRequester,
    onExpandAndFocusNotes: () -> Unit,
    onNotesChange: (TextFieldValue) -> Unit,
    onPendingLinkUrlChange: (TextFieldValue) -> Unit,
    onWebLinksChange: (List<ReminderWebLink>) -> Unit,
    onOpenLinksSheet: (String) -> Unit,
    onNotesFocusChange: (Boolean) -> Unit,
    onUrlFocusChange: (Boolean) -> Unit,
    cardShape: ContinuousRoundedRectangle,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val placeholderText = NewReminderPalette.placeholderText()
    val separatorColor = NewReminderPalette.separatorColor()

    val expandProgress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "notesUrlExpand",
    )

    GlasmioGroupedList(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .glasmioGroupedListBackground(cardShape)
            .animateContentSize(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
            ),
        framed = false,
    ) {
        if (!expanded && expandProgress < 0.05f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onExpandAndFocusNotes() }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = stringResource(R.string.hint_notes_and_url),
                    fontSize = 17.sp,
                    color = placeholderText,
                    modifier = Modifier.graphicsLayer { alpha = (1f - expandProgress * 2f).coerceIn(0f, 1f) },
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = expandProgress.coerceIn(0f, 1f) },
            ) {
                // Notes multiline field
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { notesFocusRequester.requestFocus() }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (notesField.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.hint_notes),
                            fontSize = 17.sp,
                            color = placeholderText,
                        )
                    }
                    GlasmioEditableText(
                        value = notesField,
                        onValueChange = onNotesChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(notesFocusRequester)
                            .onFocusChanged { onNotesFocusChange(it.isFocused) },
                        singleLine = false,
                        textStyle = TextStyle(
                            fontSize = 17.sp,
                            lineHeight = 22.sp,
                            color = colors.content,
                        ),
                        cursorBrush = SolidColor(accentBlue),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Default,
                        ),
                    )
                }

                // Thin inset divider
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    thickness = 0.75.dp,
                    color = separatorColor,
                )

                ReminderWebLinksEditorBlock(
                    links = webLinks,
                    editable = true,
                    pendingUrl = pendingLinkUrl,
                    onPendingUrlChange = onPendingLinkUrlChange,
                    onLinksChange = onWebLinksChange,
                    onOpenSheet = onOpenLinksSheet,
                    urlFocusRequester = urlFocusRequester,
                    onPendingFocusChange = onUrlFocusChange,
                )
            }
        }
    }
}

@Composable
private fun UrgentFooterText(
    urgentEnabled: Boolean,
    status: UrgentCapabilityStatus,
    secondaryText: Color,
    accentBlue: Color,
    onLearnMore: () -> Unit,
) {
    val defaultText = stringResource(R.string.urgent_footer_default)
    val activeAllGranted = stringResource(R.string.urgent_footer_active_full)
    val activePartial = stringResource(R.string.urgent_footer_active_limited)
    val learnMore = stringResource(R.string.urgent_footer_learn_more)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp)
            .animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing)),
    ) {
        if (!urgentEnabled) {
            Text(
                text = defaultText,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = secondaryText,
            )
        } else {
            val body = if (status.canSetExactUrgentAlarm && status.canBypassDnd) {
                activeAllGranted
            } else {
                activePartial
            }
            val annotated = buildAnnotatedString {
                withStyle(SpanStyle(color = secondaryText)) {
                    append(body)
                    append(" ")
                }
                withStyle(SpanStyle(color = accentBlue)) {
                    append(learnMore)
                }
            }
            Text(
                text = annotated,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onLearnMore,
                ),
            )
        }
    }
}

@Composable
internal fun RepeatGlassMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    selectedPreset: RepeatPreset,
    anchorState: io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState,
    isZh: Boolean,
    onSelectPreset: (RepeatPreset) -> Unit,
) {
    val separatorColor = NewReminderPalette.separatorColor()
    val middlePresets = listOf(
        RepeatPreset.Hourly,
        RepeatPreset.Daily,
        RepeatPreset.Weekdays,
        RepeatPreset.Weekends,
        RepeatPreset.Weekly,
        RepeatPreset.Biweekly,
        RepeatPreset.Monthly,
        RepeatPreset.Every3Months,
        RepeatPreset.Every6Months,
        RepeatPreset.Yearly,
    )
    // 12 items * 44dp + 2 dividers * 12dp + 20dp vertical menu inset = 572dp
    val totalMenuHeight = 20.dp + 44.dp * 12 + 12.dp * 2

    GlasmioMenu(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        itemCount = 12,
        heightOverride = totalMenuHeight,
        menuWidth = 236.dp,
        backdrop = LocalBlurBackdrop.current,
        menuAnchorState = anchorState,
        externalAnchorBounds = anchorState.bounds,
        morphFromAnchor = true,
        expandFromAnchor = Alignment.End,
        anchor = {},
    ) { childBackdrop, close ->
        val scroll = rememberScrollState()
        Column(modifier = Modifier.verticalScroll(scroll, enabled = scroll.maxValue > 0)) {
            GlasmioMenuItem(
                title = repeatPresetLabel(RepeatPreset.Never, isZh),
                systemName = if (selectedPreset == RepeatPreset.Never) "checkmark" else null,
                backdrop = childBackdrop,
                onClick = {
                    onSelectPreset(RepeatPreset.Never)
                    close()
                },
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.75.dp,
                    color = separatorColor.copy(alpha = 0.65f),
                )
            }
            middlePresets.forEach { preset ->
                GlasmioMenuItem(
                    title = repeatPresetLabel(preset, isZh),
                    systemName = if (selectedPreset == preset) "checkmark" else null,
                    backdrop = childBackdrop,
                    onClick = {
                        onSelectPreset(preset)
                        close()
                    },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.75.dp,
                    color = separatorColor.copy(alpha = 0.65f),
                )
            }
            GlasmioMenuItem(
                title = repeatPresetLabel(RepeatPreset.Custom, isZh),
                systemName = if (selectedPreset == RepeatPreset.Custom) "checkmark" else null,
                backdrop = childBackdrop,
                onClick = {
                    close()
                    onSelectPreset(RepeatPreset.Custom)
                },
            )
        }
    }
}

@Composable
internal fun DateAndTimeSectionCard(
    draft: NewReminderDraft,
    onDraftChange: (NewReminderDraft) -> Unit,
    urgentStatus: UrgentCapabilityStatus,
    onRequestNotificationPermission: () -> Unit,
    onToggleUrgent: (Boolean) -> Unit,
    onOpenTimeZone: () -> Unit,
    onOpenLearnMore: () -> Unit,
    showSectionTitle: Boolean,
    cardShape: ContinuousRoundedRectangle,
    showUrgent: Boolean = true,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()
    val locale = Locale.getDefault()
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    val layoutSpring = remember {
        spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.88f, stiffness = 380f)
    }

    if (showSectionTitle) {
        GlasmioSectionTitle(
            title = stringResource(R.string.section_date_and_time),
            modifier = Modifier.padding(horizontal = 0.dp),
        )
    }

    val dateTimeCardBackdrop = rememberLayerBackdrop()
    val switchMaterialBackdrop = rememberCombinedBackdrop(LocalGlassBackdrop.current, dateTimeCardBackdrop)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .animateContentSize(animationSpec = layoutSpring),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .glassBackdropSource(dateTimeCardBackdrop)
                .glasmioGroupedListBackground(cardShape),
        )
        CompositionLocalProvider(LocalGlassBackdrop provides switchMaterialBackdrop) {
            GlasmioGroupedList(
                modifier = Modifier.fillMaxWidth(),
                framed = false,
            ) {
                val dateRowHeight = if (draft.dateEnabled) 66.dp else 52.dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(dateRowHeight)
                        .clickable(
                            enabled = draft.dateEnabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            onDraftChange(
                                draft.copy(
                                    isCalendarExpanded = !draft.isCalendarExpanded,
                                    isTimePickerExpanded = false,
                                ),
                            )
                        }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderCalendarIcon(tint = secondaryText, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_date),
                            fontSize = 17.sp,
                            color = colors.content,
                        )
                        AnimatedVisibility(
                            visible = draft.dateEnabled,
                            enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
                            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(150)),
                        ) {
                            Text(
                                text = formatDateSubtitle(draft.selectedDate, locale = locale),
                                fontSize = 14.sp,
                                color = accentBlue,
                            )
                        }
                    }
                    GlasmioSwitch(
                        checked = draft.dateEnabled,
                        onCheckedChange = { enabled ->
                            focusManager.clearFocus()
                            keyboard?.hide()
                            if (enabled) {
                                onRequestNotificationPermission()
                                val clampedEnd = draft.repeatEndDate?.let {
                                    if (it.isBefore(draft.selectedDate)) draft.selectedDate else it
                                }
                                onDraftChange(
                                    draft.copy(
                                        dateEnabled = true,
                                        isCalendarExpanded = true,
                                        isTimePickerExpanded = false,
                                        repeatEndDate = clampedEnd,
                                    ),
                                )
                            } else {
                                onDraftChange(
                                    draft.copy(
                                        dateEnabled = false,
                                        isCalendarExpanded = false,
                                        timeEnabled = false,
                                        isTimePickerExpanded = false,
                                        urgent = false,
                                        repeatPreset = RepeatPreset.Never,
                                        repeatEndType = RepeatEndType.Never,
                                        earlyReminderMinutes = null,
                                    ),
                                )
                            }
                        },
                        backdrop = switchMaterialBackdrop,
                    )
                }

                AnimatedVisibility(
                    visible = draft.dateEnabled && draft.isCalendarExpanded,
                    enter = expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                    ) + fadeIn(tween(240)),
                    exit = shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                    ) + fadeOut(tween(180)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 52.dp)
                            .padding(top = 4.dp),
                    ) {
                        ReminderCalendarGrid(
                            selectedDate = draft.selectedDate,
                            onSelectDate = { newDate ->
                                val adjustedEnd = draft.repeatEndDate?.let {
                                    if (it.isBefore(newDate)) newDate else it
                                }
                                onDraftChange(
                                    draft.copy(
                                        selectedDate = newDate,
                                        repeatEndDate = adjustedEnd,
                                    ),
                                )
                            },
                        )
                    }
                }

                val timeRowHeight = if (draft.timeEnabled) 66.dp else 52.dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(timeRowHeight)
                        .glasmioGroupedListSeparator(
                            color = separatorColor,
                            visible = true,
                            horizontalInset = if (draft.dateEnabled && draft.isCalendarExpanded) 20.dp else 52.dp,
                        )
                        .clickable(
                            enabled = draft.timeEnabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            onDraftChange(
                                draft.copy(
                                    isTimePickerExpanded = !draft.isTimePickerExpanded,
                                    isCalendarExpanded = false,
                                ),
                            )
                        }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderClockIcon(tint = secondaryText, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_time),
                            fontSize = 17.sp,
                            color = colors.content,
                        )
                        AnimatedVisibility(
                            visible = draft.timeEnabled,
                            enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
                            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(150)),
                        ) {
                            Text(
                                text = formatTimeSubtitle(draft.selectedTime, is24Hour = is24Hour, locale = locale),
                                fontSize = 14.sp,
                                color = accentBlue,
                            )
                        }
                    }
                    GlasmioSwitch(
                        checked = draft.timeEnabled,
                        onCheckedChange = { enabled ->
                            focusManager.clearFocus()
                            keyboard?.hide()
                            if (enabled) {
                                onRequestNotificationPermission()
                                onDraftChange(
                                    draft.copy(
                                        dateEnabled = true,
                                        timeEnabled = true,
                                        isTimePickerExpanded = true,
                                        isCalendarExpanded = false,
                                    ),
                                )
                            } else {
                                onDraftChange(
                                    draft.copy(
                                        timeEnabled = false,
                                        isTimePickerExpanded = false,
                                        urgent = false,
                                    ),
                                )
                            }
                        },
                        backdrop = switchMaterialBackdrop,
                    )
                }

                AnimatedVisibility(
                    visible = draft.timeEnabled && draft.isTimePickerExpanded,
                    enter = expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                    ) + fadeIn(tween(240)),
                    exit = shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                    ) + fadeOut(tween(180)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 52.dp),
                    ) {
                        IosTimeWheelPicker(
                            time = draft.selectedTime,
                            onTimeChange = { newTime ->
                                onDraftChange(draft.copy(selectedTime = newTime))
                            },
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 20.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onOpenTimeZone() }
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReminderGlobeIcon(tint = secondaryText, size = 20.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.label_time_zone),
                                fontSize = 17.sp,
                                color = colors.content,
                                modifier = Modifier.weight(1f),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = timeZoneCityDisplayName(draft.timeZoneId, locale),
                                    fontSize = 17.sp,
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                ReminderChevronIcon(
                                    tint = secondaryText.copy(alpha = 0.7f),
                                    size = 14.dp,
                                )
                            }
                        }
                    }
                }

                val urgentRowHeight = if (draft.urgent) 66.dp else 52.dp
                if (showUrgent) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(urgentRowHeight)
                        .glasmioGroupedListSeparator(
                            color = separatorColor,
                            visible = true,
                            horizontalInset = if (draft.timeEnabled && draft.isTimePickerExpanded) 20.dp else 52.dp,
                        )
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderUrgentAlarmIcon(tint = secondaryText, size = 22.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_urgent),
                            fontSize = 17.sp,
                            color = colors.content,
                        )
                        AnimatedVisibility(
                            visible = draft.urgent,
                            enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
                            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(150)),
                        ) {
                            Text(
                                text = stringResource(R.string.urgent_alarm_on_device, urgentStatus.deviceName),
                                fontSize = 13.sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    GlasmioSwitch(
                        checked = draft.urgent,
                        onCheckedChange = { enabled ->
                            focusManager.clearFocus()
                            keyboard?.hide()
                            onToggleUrgent(enabled)
                        },
                        backdrop = switchMaterialBackdrop,
                    )
                }
            }
        }
    }

    if (!draft.urgent && draft.dateEnabled && draft.timeEnabled) {
        StandardReminderHint(urgentStatus)
    }
    if (showUrgent) UrgentFooterText(
        urgentEnabled = draft.urgent,
        status = urgentStatus,
        secondaryText = secondaryText,
        accentBlue = accentBlue,
        onLearnMore = onOpenLearnMore,
    )
}

@Composable
internal fun RepeatAndEarlySectionCard(
    draft: NewReminderDraft,
    onDraftChange: (NewReminderDraft) -> Unit,
    onOpenCustomRepeat: () -> Unit,
    alwaysShowEarlyReminder: Boolean = false,
    cardShape: ContinuousRoundedRectangle,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()
    val locale = Locale.getDefault()
    val isZh = locale.language == "zh"
    var repeatMenuExpanded by remember { mutableStateOf(false) }
    val repeatMenuAnchor = rememberGlasmioMenuAnchorState()
    var endRepeatMenuExpanded by remember { mutableStateOf(false) }
    val endRepeatMenuAnchor = rememberGlasmioMenuAnchorState()
    var endDatePopoverExpanded by remember { mutableStateOf(false) }
    val endDateAnchor = rememberGlasmioMenuAnchorState()
    val layoutSpring = remember {
        spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.88f, stiffness = 380f)
    }

    GlasmioGroupedList(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .glasmioGroupedListBackground(cardShape)
            .animateContentSize(animationSpec = layoutSpring),
        framed = false,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { repeatMenuExpanded = true }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReminderRepeatIcon(tint = secondaryText, size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.label_repeat),
                fontSize = 17.sp,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            Box {
                Row(
                    modifier = Modifier
                        .glasmioMenuAnchor(repeatMenuAnchor, onOpenMenu = { repeatMenuExpanded = true })
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = repeatPresetLabel(draft.repeatPreset, isZh),
                        fontSize = 17.sp,
                        color = secondaryText,
                    )
                    ReminderUpDownChevronIcon(tint = secondaryText, size = 14.dp)
                }
                RepeatGlassMenu(
                    expanded = repeatMenuExpanded,
                    onExpandedChange = { repeatMenuExpanded = it },
                    selectedPreset = draft.repeatPreset,
                    anchorState = repeatMenuAnchor,
                    isZh = isZh,
                    onSelectPreset = { preset ->
                        if (preset == RepeatPreset.Custom) {
                            onOpenCustomRepeat()
                        } else {
                            val nextEndType = if (preset == RepeatPreset.Never) RepeatEndType.Never else draft.repeatEndType
                            onDraftChange(draft.copy(repeatPreset = preset, repeatEndType = nextEndType))
                        }
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = draft.repeatPreset == RepeatPreset.Custom,
            enter = expandVertically(tween(240, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(150)),
        ) {
            val summary = remember(
                draft.customFrequency,
                draft.customInterval,
                draft.customWeekdays,
                draft.customMonthDays,
                draft.customYearMonths,
                draft.customYearDays,
                draft.customPatternMode,
                draft.customOrdinal,
                draft.customWeekdayOption,
                locale,
            ) {
                buildCustomRepeatCompactSummary(
                    frequency = draft.customFrequency,
                    interval = draft.customInterval,
                    weekdays = draft.customWeekdays,
                    monthDays = draft.customMonthDays,
                    yearMonths = draft.customYearMonths,
                    yearDays = draft.customYearDays,
                    patternMode = draft.customPatternMode,
                    ordinal = draft.customOrdinal,
                    weekdayOption = draft.customWeekdayOption,
                    locale = locale,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 52.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onOpenCustomRepeat() }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = summary,
                    fontSize = 17.sp,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ReminderChevronIcon(tint = secondaryText.copy(alpha = 0.7f), size = 14.dp)
            }
        }

        AnimatedVisibility(
            visible = draft.repeatPreset != RepeatPreset.Never,
            enter = expandVertically(tween(240, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(150)),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .glasmioGroupedListSeparator(
                            color = separatorColor,
                            visible = true,
                            horizontalInset = if (draft.repeatPreset == RepeatPreset.Custom) 20.dp else 52.dp,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { endRepeatMenuExpanded = true }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderEndRepeatIcon(tint = secondaryText, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.label_end_repeat),
                        fontSize = 17.sp,
                        color = colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        Row(
                            modifier = Modifier
                                .glasmioMenuAnchor(endRepeatMenuAnchor, onOpenMenu = { endRepeatMenuExpanded = true })
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (draft.repeatEndType == RepeatEndType.Never) {
                                    stringResource(R.string.repeat_never)
                                } else {
                                    stringResource(R.string.repeat_end_on_date)
                                },
                                fontSize = 17.sp,
                                color = secondaryText,
                            )
                            ReminderUpDownChevronIcon(tint = secondaryText, size = 14.dp)
                        }
                        GlasmioMenu(
                            expanded = endRepeatMenuExpanded,
                            onExpandedChange = { endRepeatMenuExpanded = it },
                            itemCount = 2,
                            backdrop = LocalBlurBackdrop.current,
                            menuAnchorState = endRepeatMenuAnchor,
                            externalAnchorBounds = endRepeatMenuAnchor.bounds,
                            morphFromAnchor = true,
                            expandFromAnchor = Alignment.End,
                            menuWidth = 200.dp,
                            anchor = {},
                        ) { childBackdrop, close ->
                            GlasmioMenuItem(
                                title = stringResource(R.string.repeat_never),
                                systemName = if (draft.repeatEndType == RepeatEndType.Never) "checkmark" else null,
                                backdrop = childBackdrop,
                                onClick = {
                                    onDraftChange(draft.copy(repeatEndType = RepeatEndType.Never))
                                    close()
                                },
                            )
                            GlasmioMenuItem(
                                title = stringResource(R.string.repeat_end_on_date),
                                systemName = if (draft.repeatEndType == RepeatEndType.OnDate) "checkmark" else null,
                                backdrop = childBackdrop,
                                onClick = {
                                    val defaultEnd = draft.effectiveEndDate()
                                    onDraftChange(draft.copy(repeatEndType = RepeatEndType.OnDate, repeatEndDate = defaultEnd))
                                    close()
                                },
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = draft.repeatEndType == RepeatEndType.OnDate,
                    enter = expandVertically(tween(240, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
                    exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(150)),
                ) {
                    val effectiveEndDate = draft.effectiveEndDate()
                    val pillBg = if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 20.dp)
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.label_end_date),
                            fontSize = 17.sp,
                            color = colors.content,
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            Box(
                                modifier = Modifier
                                    .glasmioMenuAnchor(endDateAnchor, onOpenMenu = { endDatePopoverExpanded = true })
                                    .height(34.dp)
                                    .calendarChip(pillBg, Capsule())
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                    ) { endDatePopoverExpanded = true }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = formatEndDatePill(effectiveEndDate, locale),
                                    fontSize = 16.sp,
                                    color = if (endDatePopoverExpanded) accentBlue else colors.content,
                                )
                            }
                            EndDateGlassCalendarPopover(
                                expanded = endDatePopoverExpanded,
                                onDismiss = { endDatePopoverExpanded = false },
                                anchorBounds = endDateAnchor.bounds,
                                anchorState = endDateAnchor,
                                selectedDate = effectiveEndDate,
                                minDate = draft.selectedDate,
                                onSelectDate = { picked ->
                                    val safeDate = if (picked.isBefore(draft.selectedDate)) draft.selectedDate else picked
                                    onDraftChange(draft.copy(repeatEndDate = safeDate))
                                },
                            )
                        }
                    }
                }
            }
        }

        if (alwaysShowEarlyReminder || draft.dateEnabled) {
            EarlyReminderRow(
                earlyMinutes = draft.earlyReminderMinutes,
                onSelectMinutes = { mins -> onDraftChange(draft.copy(earlyReminderMinutes = mins)) },
                showTopSeparator = true,
            )
        }
    }
}
