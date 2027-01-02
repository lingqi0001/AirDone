package com.moss.calendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.moss.calendar.CalendarLocaleFormatter
import com.moss.calendar.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kyant.shapes.Capsule
import com.moss.calendar.data.AlertOption
import com.moss.calendar.data.CalendarEventItem
import com.moss.calendar.data.CalendarReminderItem
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.data.CalendarSource
import com.moss.calendar.data.RepeatOption
import com.moss.calendar.data.SyncedReminderList
import com.moss.calendar.data.TravelTimeOption
import com.moss.calendar.sync.CalendarAlarmCapabilityStatus
import com.moss.calendar.sync.CalendarAlarmScheduler
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioListValuePill
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

private val DatePillFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.SIMPLIFIED_CHINESE)
private val TimePillFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.SIMPLIFIED_CHINESE)

private enum class ActiveEventPicker { NONE, START_DATE, START_TIME, END_DATE, END_TIME }
private enum class ActiveReminderPicker { NONE, DATE, TIME }

private val PriorityChoices = listOf(
    0 to "无",
    1 to "低",
    2 to "中",
    3 to "高",
)

@Composable
fun NewOrEditItemSheet(
    visible: Boolean,
    initialDate: LocalDate,
    initialStartTime: LocalTime? = null,
    editingEvent: CalendarEventItem? = null,
    editingReminder: CalendarReminderItem? = null,
    defaultCalendarId: String? = null,
    defaultAlert: AlertOption = AlertOption.NONE,
    defaultDurationMinutes: Long = 60L,
    repository: CalendarRepository,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isEditingEvent = editingEvent != null
    val isEditingReminder = editingReminder != null
    val isEditing = isEditingEvent || isEditingReminder
    val writableCalendars = remember(repository.calendars.toList()) {
        repository.calendars.filter { !it.isReadOnly && !it.isRemindersCalendar }.ifEmpty { repository.calendars }
    }
    val reminderLists = remember(repository.syncedReminderLists.toList()) {
        repository.syncedReminderLists.ifEmpty { listOf(SyncedReminderList("local_default", "提醒事项")) }
    }

    var modeTab by remember { mutableIntStateOf(0) }
    var discardMenuExpanded by remember { mutableStateOf(false) }

    // Event fields
    var eventTitle by remember { mutableStateOf("") }
    var eventDate by remember { mutableStateOf(initialDate) }
    var eventStartTime by remember { mutableStateOf(LocalTime.of(10, 0)) }
    var eventEndTime by remember { mutableStateOf(LocalTime.of(10, 0).plusMinutes(defaultDurationMinutes)) }
    var eventAllDay by remember { mutableStateOf(false) }
    var eventRepeat by remember { mutableStateOf(RepeatOption.NEVER) }
    var eventLocation by remember { mutableStateOf("") }
    var eventInvitees by remember { mutableStateOf("") }
    var selectedCalendarId by remember {
        mutableStateOf(defaultCalendarId ?: writableCalendars.firstOrNull()?.id.orEmpty())
    }
    var eventAlert by remember { mutableStateOf(defaultAlert) }
    var eventTravelTime by remember { mutableStateOf(TravelTimeOption.NONE) }
    var eventNotes by remember { mutableStateOf("") }
    var eventUrl by remember { mutableStateOf("") }
    val eventAttachments = remember { mutableStateListOf<String>() }
    var activeEventPicker by remember { mutableStateOf(ActiveEventPicker.NONE) }

    // Reminder fields
    var reminderTitle by remember { mutableStateOf("") }
    var reminderNotes by remember { mutableStateOf("") }
    var reminderUrl by remember { mutableStateOf("") }
    var reminderHasDate by remember { mutableStateOf(true) }
    var reminderDate by remember { mutableStateOf(initialDate) }
    var reminderHasTime by remember { mutableStateOf(false) }
    var reminderTime by remember { mutableStateOf(LocalTime.of(16, 0)) }
    var reminderUrgent by remember { mutableStateOf(false) }
    var reminderRepeat by remember { mutableStateOf(RepeatOption.NEVER) }
    var reminderPriority by remember { mutableIntStateOf(0) }
    var reminderFlagged by remember { mutableStateOf(false) }
    var selectedReminderListGuid by remember { mutableStateOf(reminderLists.first().guid) }
    var reminderShowLocationField by remember { mutableStateOf(false) }
    var reminderLocation by remember { mutableStateOf("") }
    var reminderShowTagField by remember { mutableStateOf(false) }
    var reminderTag by remember { mutableStateOf("") }
    var reminderNotesUrlExpanded by remember { mutableStateOf(false) }
    var reminderEarlyReminder by remember { mutableStateOf(AlertOption.NONE) }
    var showReminderDateTimeSheet by remember { mutableStateOf(false) }
    var showReminderDetailsSheet by remember { mutableStateOf(false) }
    val reminderAttachments = remember { mutableStateListOf<String>() }
    var activeReminderPicker by remember { mutableStateOf(ActiveReminderPicker.NONE) }

    var dateMenuExpanded by remember { mutableStateOf(false) }
    val dateMenuAnchor = rememberGlasmioMenuAnchorState()
    var locationMenuExpanded by remember { mutableStateOf(false) }
    val locationMenuAnchor = rememberGlasmioMenuAnchorState()
    var cameraMenuExpanded by remember { mutableStateOf(false) }
    val cameraMenuAnchor = rememberGlasmioMenuAnchorState()

    // Urgent alarm permission gate (matching Todo-reminders)
    var alarmPermPromptStatus by remember { mutableStateOf<CalendarAlarmCapabilityStatus?>(null) }
    var pendingUrgentReturn by remember { mutableStateOf(false) }
    var pausedForPermSettings by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, pendingUrgentReturn) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (pendingUrgentReturn) pausedForPermSettings = true
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (pendingUrgentReturn && pausedForPermSettings) {
                        pausedForPermSettings = false
                        val status = CalendarAlarmScheduler.inspectCapabilities(context)
                        if (status.canSetExactUrgentAlarm) {
                            pendingUrgentReturn = false
                            alarmPermPromptStatus = null
                            reminderHasDate = true
                            reminderHasTime = true
                            reminderUrgent = true
                        } else {
                            alarmPermPromptStatus = status
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(visible, editingEvent?.id, editingReminder?.id, initialDate, initialStartTime, defaultCalendarId, defaultAlert, defaultDurationMinutes) {
        if (!visible) return@LaunchedEffect
        dateMenuExpanded = false
        locationMenuExpanded = false
        cameraMenuExpanded = false
        showReminderDateTimeSheet = false
        showReminderDetailsSheet = false
        discardMenuExpanded = false
        activeEventPicker = ActiveEventPicker.NONE
        activeReminderPicker = ActiveReminderPicker.NONE
        alarmPermPromptStatus = null
        pendingUrgentReturn = false
        pausedForPermSettings = false

        if (editingEvent != null) {
            modeTab = 0
            eventTitle = editingEvent.title
            eventDate = editingEvent.date
            eventStartTime = editingEvent.startTime
            eventEndTime = editingEvent.endTime
            eventAllDay = editingEvent.allDay
            eventRepeat = editingEvent.repeat
            eventLocation = editingEvent.location
            eventInvitees = editingEvent.invitees.joinToString(", ")
            selectedCalendarId = editingEvent.calendarId
            eventAlert = editingEvent.alert
            eventTravelTime = editingEvent.travelTime
            eventNotes = editingEvent.notes
            eventUrl = editingEvent.url
            eventAttachments.clear()
        } else if (editingReminder != null) {
            modeTab = 1
            reminderTitle = editingReminder.title
            reminderNotes = editingReminder.notes
            reminderUrl = editingReminder.url
            reminderHasDate = true
            reminderDate = editingReminder.date
            reminderHasTime = editingReminder.hasTime && editingReminder.time != null
            reminderTime = editingReminder.time ?: LocalTime.of(16, 0)
            reminderUrgent = editingReminder.isUrgent
            reminderRepeat = editingReminder.repeat
            reminderPriority = editingReminder.priority
            reminderFlagged = editingReminder.isFlagged
            selectedReminderListGuid = editingReminder.listGuid
                ?.takeIf { guid -> reminderLists.any { it.guid == guid } }
                ?: reminderLists.firstOrNull { it.title == editingReminder.listName }?.guid
                ?: reminderLists.first().guid
            reminderShowLocationField = false
            reminderLocation = ""
            reminderShowTagField = editingReminder.tags.isNotEmpty()
            reminderTag = editingReminder.tags.joinToString(" ")
            reminderAttachments.clear()
        } else {
            val startTime = initialStartTime ?: LocalTime.of(10, 0)
            modeTab = 0
            eventTitle = ""
            eventDate = initialDate
            eventStartTime = startTime
            eventEndTime = startTime.plusMinutes(defaultDurationMinutes)
            eventAllDay = false
            eventRepeat = RepeatOption.NEVER
            eventLocation = ""
            eventInvitees = ""
            selectedCalendarId = defaultCalendarId
                ?.takeIf { id -> writableCalendars.any { it.id == id } }
                ?: writableCalendars.firstOrNull()?.id.orEmpty()
            eventAlert = defaultAlert
            eventTravelTime = TravelTimeOption.NONE
            eventNotes = ""
            eventUrl = ""
            eventAttachments.clear()

            reminderTitle = ""
            reminderNotes = ""
            reminderUrl = ""
            reminderHasDate = true
            reminderDate = initialDate
            reminderHasTime = false
            reminderTime = LocalTime.of(16, 0)
            reminderUrgent = false
            reminderRepeat = RepeatOption.NEVER
            reminderPriority = 0
            reminderFlagged = false
            selectedReminderListGuid = reminderLists.first().guid
            reminderShowLocationField = false
            reminderLocation = ""
            reminderShowTagField = false
            reminderTag = ""
            reminderNotesUrlExpanded = false
            reminderEarlyReminder = AlertOption.NONE
            reminderAttachments.clear()
        }
    }

    val isEventMode = if (isEditing) isEditingEvent else (modeTab == 0)
    val canSave = if (isEventMode) eventTitle.isNotBlank() else reminderTitle.isNotBlank()
    val hasChanges = if (isEditingEvent && editingEvent != null) {
        eventTitle.trim() != editingEvent.title ||
            eventDate != editingEvent.date ||
            eventStartTime != editingEvent.startTime ||
            eventEndTime != editingEvent.endTime ||
            eventAllDay != editingEvent.allDay ||
            eventRepeat != editingEvent.repeat ||
            eventLocation.trim() != editingEvent.location ||
            eventNotes.trim() != editingEvent.notes ||
            eventUrl.trim() != editingEvent.url ||
            eventAlert != editingEvent.alert ||
            selectedCalendarId != editingEvent.calendarId
    } else if (isEditingReminder && editingReminder != null) {
        reminderTitle.trim() != editingReminder.title ||
            reminderNotes.trim() != editingReminder.notes ||
            reminderUrl.trim() != editingReminder.url ||
            reminderDate != editingReminder.date ||
            reminderHasTime != editingReminder.hasTime ||
            (reminderHasTime && reminderTime != editingReminder.time) ||
            reminderUrgent != editingReminder.isUrgent ||
            reminderRepeat != editingReminder.repeat ||
            reminderPriority != editingReminder.priority ||
            reminderFlagged != editingReminder.isFlagged
    } else if (isEventMode) {
        eventTitle.isNotBlank() || eventLocation.isNotBlank() || eventNotes.isNotBlank() ||
            eventUrl.isNotBlank() || eventInvitees.isNotBlank() || eventAttachments.isNotEmpty()
    } else {
        reminderTitle.isNotBlank() || reminderNotes.isNotBlank() || reminderUrl.isNotBlank() ||
            reminderLocation.isNotBlank() || reminderTag.isNotBlank() || reminderAttachments.isNotEmpty()
    }

    fun handleUrgentToggle(enabled: Boolean) {
        if (!enabled) {
            reminderUrgent = false
            return
        }
        val status = CalendarAlarmScheduler.inspectCapabilities(context)
        if (status.canSetExactUrgentAlarm) {
            reminderHasDate = true
            reminderHasTime = true
            reminderUrgent = true
        } else {
            pendingUrgentReturn = true
            alarmPermPromptStatus = status
        }
    }

    fun handleSave() {
        if (!canSave) return
        if (isEventMode) {
            val resolvedEndTime = if (!eventAllDay && !eventEndTime.isAfter(eventStartTime)) {
                eventStartTime.plusMinutes(defaultDurationMinutes)
            } else {
                eventEndTime
            }
            val item = CalendarEventItem(
                id = editingEvent?.id ?: UUID.randomUUID().toString(),
                calendarId = selectedCalendarId.ifBlank { writableCalendars.firstOrNull()?.id ?: "cal_personal" },
                title = eventTitle.trim(),
                date = eventDate,
                startTime = eventStartTime,
                endTime = resolvedEndTime,
                allDay = eventAllDay,
                repeat = eventRepeat,
                location = eventLocation.trim(),
                invitees = eventInvitees.split(",", "，").map { it.trim() }.filter { it.isNotEmpty() },
                alert = eventAlert,
                travelTime = eventTravelTime,
                notes = eventNotes.trim(),
                url = eventUrl.trim(),
            )
            if (isEditingEvent) repository.updateEvent(item) else repository.addEvent(item)
            CalendarAlarmScheduler.scheduleEventAlarm(context, item)
        } else {
            val chosenList = reminderLists.firstOrNull { it.guid == selectedReminderListGuid } ?: reminderLists.first()
            val resolvedDate = if (reminderHasDate) reminderDate else (editingReminder?.date ?: initialDate)
            val resolvedHasTime = reminderHasDate && reminderHasTime
            val resolvedTime = if (resolvedHasTime) reminderTime else null
            val parsedTags = reminderTag.split(" ", "#", ",").map { it.trim() }.filter { it.isNotEmpty() }
            val reminder = if (isEditingReminder && editingReminder != null) {
                editingReminder.copy(
                    title = reminderTitle.trim(),
                    date = resolvedDate,
                    time = resolvedTime,
                    hasTime = resolvedHasTime,
                    isUrgent = reminderUrgent,
                    isFlagged = reminderFlagged,
                    listName = chosenList.title,
                    listGuid = chosenList.guid.takeUnless { it == "local_default" },
                    priority = reminderPriority,
                    repeat = reminderRepeat,
                    notes = reminderNotes.trim(),
                    url = reminderUrl.trim(),
                    tags = parsedTags,
                )
            } else {
                CalendarReminderItem(
                    id = UUID.randomUUID().toString(),
                    title = reminderTitle.trim(),
                    date = resolvedDate,
                    time = resolvedTime,
                    hasTime = resolvedHasTime,
                    isUrgent = reminderUrgent,
                    isFlagged = reminderFlagged,
                    listName = chosenList.title,
                    listGuid = chosenList.guid.takeUnless { it == "local_default" },
                    priority = reminderPriority,
                    repeat = reminderRepeat,
                    notes = reminderNotes.trim(),
                    url = reminderUrl.trim(),
                    tags = parsedTags,
                )
            }
            if (isEditingReminder) repository.updateReminder(reminder) else repository.addReminder(reminder)
            CalendarAlarmScheduler.scheduleReminderAlarm(context, reminder)
        }
        onDismiss()
    }

    val scroll = rememberScrollState()
    val blurProgress = sheetScrollBlurProgress(scroll)
    val editSheetTitle = stringResource(if (isEditingEvent) R.string.edit_event else R.string.edit_reminder)

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        onDismissAttempt = if (hasChanges) ({ discardMenuExpanded = true }) else null,
        sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true),
        title = if (isEditing) editSheetTitle else "",
        showGrabber = false,
        topBarBlurProgress = blurProgress,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CalendarDiscardCloseButton(
                    hasChanges = hasChanges,
                    expanded = discardMenuExpanded,
                    onExpandedChange = { discardMenuExpanded = it },
                    onConfirmDiscard = onDismiss,
                )

                if (isEditing) {
                    Text(
                        text = editSheetTitle,
                        color = GlasmioTheme.colors.content,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    GlasmioSegmentedControl(
                        items = listOf(0 to stringResource(R.string.event_tab), 1 to stringResource(R.string.reminder_tab)),
                        selected = modeTab,
                        onSelected = { modeTab = it },
                        modifier = Modifier.width(184.dp),
                    )
                }

                CalendarConfirmCheckButton(
                    onClick = ::handleSave,
                    enabled = canSave,
                    size = 44.dp,
                    contentDescription = stringResource(R.string.action_save),
                )
            }
        },
    ) {
        val colors = GlasmioTheme.colors
        val contentPadding = LocalGlasmioSheetContentPadding.current
        val topPad = contentPadding.calculateTopPadding()
        val bottomPad = contentPadding.calculateBottomPadding()
        val density = LocalDensity.current
        val isImeVisible = WindowInsets.ime.getBottom(density) > 0

        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdgeContentFade(
                        progress = { blurProgress },
                        headerHeight = topPad,
                        headerTop = 0.dp,
                        solidBackgroundColor = colors.groupedBackground,
                    )
                    .verticalScroll(scroll)
                    .padding(horizontal = 16.dp)
                    .padding(top = topPad + 8.dp, bottom = bottomPad + if (!isEventMode && isImeVisible) 76.dp else 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (isEventMode) {
                    EventFormSections(
                        title = eventTitle,
                        onTitleChange = { eventTitle = it },
                        date = eventDate,
                        onDateChange = { eventDate = it },
                        startTime = eventStartTime,
                        onStartTimeChange = {
                            eventStartTime = it
                            if (!eventEndTime.isAfter(it)) {
                                eventEndTime = it.plusMinutes(defaultDurationMinutes)
                            }
                        },
                        endTime = eventEndTime,
                        onEndTimeChange = { eventEndTime = it },
                        activePicker = activeEventPicker,
                        onTogglePicker = { target ->
                            activeEventPicker = if (activeEventPicker == target) ActiveEventPicker.NONE else target
                        },
                        allDay = eventAllDay,
                        onAllDayChange = {
                            eventAllDay = it
                            if (it && (activeEventPicker == ActiveEventPicker.START_TIME || activeEventPicker == ActiveEventPicker.END_TIME)) {
                                activeEventPicker = ActiveEventPicker.NONE
                            }
                        },
                        repeatOption = eventRepeat,
                        onRepeatChange = { eventRepeat = it },
                        location = eventLocation,
                        onLocationChange = { eventLocation = it },
                        invitees = eventInvitees,
                        onInviteesChange = { eventInvitees = it },
                        calendars = writableCalendars,
                        selectedCalendarId = selectedCalendarId,
                        onCalendarChange = { selectedCalendarId = it },
                        alertOption = eventAlert,
                        onAlertChange = { eventAlert = it },
                        travelTimeOption = eventTravelTime,
                        onTravelTimeChange = { eventTravelTime = it },
                        notes = eventNotes,
                        onNotesChange = { eventNotes = it },
                        url = eventUrl,
                        onUrlChange = { eventUrl = it },
                        attachments = eventAttachments,
                        onAddAttachment = { eventAttachments.add("附件 ${eventAttachments.size + 1}") },
                        isEditing = isEditing,
                        onDelete = {
                            editingEvent?.let {
                                CalendarAlarmScheduler.cancelAlarm(context, "ev_${it.id}")
                                repository.deleteEvent(it.id)
                                onDismiss()
                            }
                        },
                    )
                } else {
                    ReminderFormSections(
                        title = reminderTitle,
                        onTitleChange = { reminderTitle = it },
                        notes = reminderNotes,
                        onNotesChange = { reminderNotes = it },
                        url = reminderUrl,
                        onUrlChange = { reminderUrl = it },
                        notesUrlExpanded = reminderNotesUrlExpanded || reminderNotes.isNotBlank() || reminderUrl.isNotBlank(),
                        onExpandNotesUrl = { reminderNotesUrlExpanded = true },
                        hasDate = reminderHasDate,
                        date = reminderDate,
                        onOpenDateTimeSheet = { showReminderDateTimeSheet = true },
                        hasTime = reminderHasTime,
                        onHasTimeChange = {
                            reminderHasTime = it
                            if (it) {
                                reminderHasDate = true
                                activeReminderPicker = ActiveReminderPicker.TIME
                            } else {
                                reminderUrgent = false
                                if (activeReminderPicker == ActiveReminderPicker.TIME) {
                                    activeReminderPicker = ActiveReminderPicker.NONE
                                }
                            }
                        },
                        time = reminderTime,
                        onTimeChange = { reminderTime = it },
                        activePicker = activeReminderPicker,
                        onTogglePicker = { target ->
                            activeReminderPicker = if (activeReminderPicker == target) ActiveReminderPicker.NONE else target
                        },
                        urgent = reminderUrgent,
                        onUrgentChange = ::handleUrgentToggle,
                        repeatOption = reminderRepeat,
                        onRepeatChange = { reminderRepeat = it },
                        reminderLists = reminderLists,
                        selectedListGuid = selectedReminderListGuid,
                        onListChange = { selectedReminderListGuid = it },
                        showLocationField = reminderShowLocationField || reminderLocation.isNotBlank(),
                        location = reminderLocation,
                        onLocationChange = { reminderLocation = it },
                        showTagField = reminderShowTagField || reminderTag.isNotBlank(),
                        tag = reminderTag,
                        onTagChange = { reminderTag = it },
                        attachments = reminderAttachments,
                        onOpenDetailsSheet = { showReminderDetailsSheet = true },
                        isEditing = isEditingReminder,
                        onDelete = {
                            editingReminder?.let {
                                CalendarAlarmScheduler.cancelAlarm(context, "rem_${it.id}")
                                repository.deleteReminder(it.id)
                                onDismiss()
                            }
                        },
                    )
                }
            }

            val anyQuickMenuExpanded = dateMenuExpanded || locationMenuExpanded || cameraMenuExpanded
            BackHandler(enabled = anyQuickMenuExpanded) {
                dateMenuExpanded = false
                locationMenuExpanded = false
                cameraMenuExpanded = false
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = !isEventMode && (isImeVisible || anyQuickMenuExpanded),
                enter = fadeIn(tween(140)) + slideInVertically(tween(160)) { it / 2 },
                exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    GlassSurface(
                        shape = Capsule(),
                        style = GlassSurfaceStyle.Navigation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (reminderHasDate) CalendarPalette.Blue else Color.Transparent)
                                    .glasmioMenuAnchor(
                                        state = dateMenuAnchor,
                                        onOpenMenu = { dateMenuExpanded = true },
                                    )
                                    .clickable { dateMenuExpanded = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(
                                    systemName = "calendar",
                                    contentDescription = "日期与时间",
                                    size = 21.dp,
                                    tint = if (reminderHasDate) Color.White else GlasmioTheme.colors.content,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (reminderLocation.isNotBlank()) CalendarPalette.Blue else Color.Transparent)
                                    .glasmioMenuAnchor(
                                        state = locationMenuAnchor,
                                        onOpenMenu = { locationMenuExpanded = true },
                                    )
                                    .clickable { locationMenuExpanded = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(
                                    systemName = "location",
                                    contentDescription = "位置",
                                    size = 21.dp,
                                    tint = if (reminderLocation.isNotBlank()) Color.White else GlasmioTheme.colors.content,
                                )
                            }
                            QuickToolbarIcon(
                                systemName = "number",
                                contentDescription = "标签",
                                active = reminderShowTagField || reminderTag.isNotBlank(),
                                activeColor = CalendarPalette.Blue,
                                onClick = { reminderShowTagField = !reminderShowTagField },
                            )
                            QuickToolbarIcon(
                                systemName = if (reminderFlagged) "flag.fill" else "flag",
                                contentDescription = "旗标",
                                active = reminderFlagged,
                                activeColor = CalendarPalette.Blue,
                                onClick = { reminderFlagged = !reminderFlagged },
                            )
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .glasmioMenuAnchor(
                                        state = cameraMenuAnchor,
                                        onOpenMenu = { cameraMenuExpanded = true },
                                    )
                                    .clickable { cameraMenuExpanded = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(
                                    systemName = "camera",
                                    contentDescription = "附件菜单",
                                    size = 21.dp,
                                    tint = GlasmioTheme.colors.content,
                                )
                            }
                        }
                    }
                }
            }

            if (!isEventMode) {
                val today = LocalDate.now()
                val tomorrow = today.plusDays(1)
                val nextWeekend = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                val nextWeek = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))

                GlasmioMenu(
                    expanded = dateMenuExpanded,
                    onExpandedChange = { dateMenuExpanded = it },
                    itemCount = 7,
                    menuAnchorState = dateMenuAnchor,
                    externalAnchorBounds = dateMenuAnchor.bounds,
                    morphFromAnchor = true,
                    popupFocusable = false,
                    anchor = {},
                    ) { childBackdrop, close ->
                        GlasmioMenuItem(
                            title = "自定义",
                            systemName = "ellipsis",
                            showCheckmarkGutter = true,
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                showReminderDateTimeSheet = true
                            },
                        )
                        GlasmioMenuItem(
                            title = "下周",
                            systemName = "calendar",
                            showCheckmarkGutter = true,
                            checked = reminderHasDate && reminderDate == nextWeek,
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderHasDate = true
                                reminderDate = nextWeek
                            },
                        )
                        GlasmioMenuItem(
                            title = "下周末",
                            systemName = "calendar",
                            showCheckmarkGutter = true,
                            checked = reminderHasDate && reminderDate == nextWeekend,
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderHasDate = true
                                reminderDate = nextWeekend
                            },
                        )
                        GlasmioMenuItem(
                            title = "明天",
                            systemName = "calendar",
                            showCheckmarkGutter = true,
                            checked = reminderHasDate && reminderDate == tomorrow,
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderHasDate = true
                                reminderDate = tomorrow
                            },
                        )
                        GlasmioMenuItem(
                            title = "今天",
                            systemName = "calendar",
                            showCheckmarkGutter = true,
                            checked = reminderHasDate && reminderDate == today,
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderHasDate = true
                                reminderDate = today
                            },
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = GlasmioTheme.colors.separator)
                        GlasmioMenuItem(
                            title = "标记为紧急",
                            systemName = "alarm",
                            showCheckmarkGutter = true,
                            checked = reminderUrgent,
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                handleUrgentToggle(!reminderUrgent)
                            },
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = GlasmioTheme.colors.separator)
                        GlasmioMenuItem(
                            title = "无",
                            showIconGutter = false,
                            showCheckmarkGutter = true,
                            checked = !reminderHasDate,
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderHasDate = false
                                reminderHasTime = false
                                reminderUrgent = false
                                activeReminderPicker = ActiveReminderPicker.NONE
                            },
                        )
                    }

                GlasmioMenu(
                    expanded = locationMenuExpanded,
                    onExpandedChange = { locationMenuExpanded = it },
                    itemCount = 6,
                    menuAnchorState = locationMenuAnchor,
                    externalAnchorBounds = locationMenuAnchor.bounds,
                    morphFromAnchor = true,
                    popupFocusable = false,
                    anchor = {},
                    ) { childBackdrop, close ->
                        GlasmioMenuItem(
                            title = "自定义",
                            systemName = "ellipsis",
                            showCheckmarkGutter = true,
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderShowLocationField = true
                            },
                        )
                        GlasmioMenuItem(
                            title = "下车",
                            systemName = "car",
                            showCheckmarkGutter = true,
                            checked = reminderLocation == "下车",
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderLocation = "下车"
                                reminderShowLocationField = true
                            },
                        )
                        GlasmioMenuItem(
                            title = "上车",
                            systemName = "car",
                            showCheckmarkGutter = true,
                            checked = reminderLocation == "上车",
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderLocation = "上车"
                                reminderShowLocationField = true
                            },
                        )
                        GlasmioMenuItem(
                            title = "到家",
                            systemName = "house",
                            showCheckmarkGutter = true,
                            checked = reminderLocation == "到家",
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderLocation = "到家"
                                reminderShowLocationField = true
                            },
                        )
                        GlasmioMenuItem(
                            title = "当前位置",
                            systemName = "location",
                            showCheckmarkGutter = true,
                            checked = reminderLocation == "当前位置",
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderLocation = "当前位置"
                                reminderShowLocationField = true
                            },
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = GlasmioTheme.colors.separator)
                        GlasmioMenuItem(
                            title = "无",
                            showIconGutter = false,
                            showCheckmarkGutter = true,
                            checked = reminderLocation.isBlank(),
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderLocation = ""
                                reminderShowLocationField = false
                            },
                        )
                    }

                GlasmioMenu(
                    expanded = cameraMenuExpanded,
                    onExpandedChange = { cameraMenuExpanded = it },
                    itemCount = 4,
                    menuAnchorState = cameraMenuAnchor,
                    externalAnchorBounds = cameraMenuAnchor.bounds,
                    morphFromAnchor = true,
                    popupFocusable = false,
                    anchor = {},
                    ) { childBackdrop, close ->
                        GlasmioMenuItem(
                            title = "拍照",
                            systemName = "camera",
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderAttachments.add("拍照附件")
                            },
                        )
                        GlasmioMenuItem(
                            title = "选取照片",
                            systemName = "photo",
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderAttachments.add("相册照片")
                            },
                        )
                        GlasmioMenuItem(
                            title = "扫描文稿",
                            systemName = "doc.viewfinder",
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderAttachments.add("扫描文稿")
                            },
                        )
                        GlasmioMenuItem(
                            title = "扫描文本",
                            systemName = "text.viewfinder",
                            backdrop = childBackdrop,
                            onClick = {
                                close()
                                reminderAttachments.add("扫描文本")
                            },
                        )
                    }
            }
        }
    }

    if (showReminderDateTimeSheet) {
        ReminderDateTimeSubSheet(
            date = reminderDate,
            onDateChange = {
                reminderHasDate = true
                reminderDate = it
            },
            hasTime = reminderHasTime,
            onHasTimeChange = {
                reminderHasTime = it
                if (it) reminderHasDate = true else reminderUrgent = false
            },
            time = reminderTime,
            onTimeChange = { reminderTime = it },
            urgent = reminderUrgent,
            onUrgentChange = ::handleUrgentToggle,
            repeatOption = reminderRepeat,
            onRepeatChange = { reminderRepeat = it },
            earlyReminder = reminderEarlyReminder,
            onEarlyReminderChange = { reminderEarlyReminder = it },
            onDismiss = { showReminderDateTimeSheet = false },
        )
    }

    if (showReminderDetailsSheet) {
        ReminderDetailsSubSheet(
            priority = reminderPriority,
            onPriorityChange = { reminderPriority = it },
            flagged = reminderFlagged,
            onFlaggedChange = { reminderFlagged = it },
            location = reminderLocation,
            onLocationChange = {
                reminderLocation = it
                if (it.isNotBlank()) reminderShowLocationField = true
            },
            tag = reminderTag,
            onTagChange = {
                reminderTag = it
                if (it.isNotBlank()) reminderShowTagField = true
            },
            earlyReminder = reminderEarlyReminder,
            onEarlyReminderChange = { reminderEarlyReminder = it },
            attachments = reminderAttachments,
            onDismiss = { showReminderDetailsSheet = false },
        )
    }

    val promptStatus = alarmPermPromptStatus
    if (promptStatus != null) {
        val missingStepName = when {
            !promptStatus.notificationsGranted -> "通知权限"
            !promptStatus.exactAlarmGranted -> "闹钟和提醒（精准闹钟）"
            !promptStatus.fullScreenIntentGranted -> "全屏通知权限"
            !promptStatus.overlayGranted -> "悬浮窗（显示在其他应用上层）"
            !promptStatus.miuiPermissionsGranted -> "后台弹出界面与锁屏显示权限"
            else -> "闹钟与通知权限"
        }
        GlasmioAlertDialog(
            visible = true,
            onDismissRequest = {
                alarmPermPromptStatus = null
                pendingUrgentReturn = false
            },
            title = "需要开启闹钟权限",
            message = "要在 ${promptStatus.deviceName} 上准时响铃并弹出紧急闹钟，还需授予「$missingStepName」。授权后返回将自动开启紧急提醒。",
            buttons = listOf(
                GlasmioAlertButtonSpec(
                    "暂不开启",
                    {
                        alarmPermPromptStatus = null
                        pendingUrgentReturn = false
                    },
                    GlasmioAlertButtonRole.Cancel,
                ),
                GlasmioAlertButtonSpec(
                    "前往授权",
                    {
                        alarmPermPromptStatus = null
                        CalendarAlarmScheduler.openNextMissingPermissionSettings(context, promptStatus)
                    },
                ),
            ),
        )
    }
}

@Composable
private fun QuickToolbarIcon(
    systemName: String,
    contentDescription: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (active) activeColor else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SfIcon(
            systemName = systemName,
            contentDescription = contentDescription,
            size = 22.dp,
            tint = if (active) Color.White else GlasmioTheme.colors.content,
        )
    }
}

@Composable
private fun EventFormSections(
    title: String,
    onTitleChange: (String) -> Unit,
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    startTime: LocalTime,
    onStartTimeChange: (LocalTime) -> Unit,
    endTime: LocalTime,
    onEndTimeChange: (LocalTime) -> Unit,
    activePicker: ActiveEventPicker,
    onTogglePicker: (ActiveEventPicker) -> Unit,
    allDay: Boolean,
    onAllDayChange: (Boolean) -> Unit,
    repeatOption: RepeatOption,
    onRepeatChange: (RepeatOption) -> Unit,
    location: String,
    onLocationChange: (String) -> Unit,
    invitees: String,
    onInviteesChange: (String) -> Unit,
    calendars: List<CalendarSource>,
    selectedCalendarId: String,
    onCalendarChange: (String) -> Unit,
    alertOption: AlertOption,
    onAlertChange: (AlertOption) -> Unit,
    travelTimeOption: TravelTimeOption,
    onTravelTimeChange: (TravelTimeOption) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    url: String,
    onUrlChange: (String) -> Unit,
    attachments: List<String>,
    onAddAttachment: () -> Unit,
    isEditing: Boolean,
    onDelete: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val selectedCalendar = calendars.firstOrNull { it.id == selectedCalendarId } ?: calendars.firstOrNull()

    // 分组 1：标题
    GlasmioGroupedList {
        FormInputRow(
            value = title,
            onValueChange = onTitleChange,
            placeholder = stringResource(R.string.field_title),
            fontWeight = FontWeight.Medium,
        )
    }

    // 分组 2：开始、结束（内嵌日历与滚轮时间选择器）、全天、重复
    GlasmioGroupedList {
        GlasmioListRow(
            title = stringResource(R.string.field_starts),
            showTopSeparator = false,
            showDisclosure = false,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlasmioListValuePill(
                        text = CalendarLocaleFormatter.formatDateMedium(date),
                        onClick = { onTogglePicker(ActiveEventPicker.START_DATE) },
                    )
                    if (!allDay) {
                        GlasmioListValuePill(
                            text = startTime.format(TimePillFormatter),
                            onClick = { onTogglePicker(ActiveEventPicker.START_TIME) },
                        )
                    }
                }
            },
        )
        AnimatedVisibility(
            visible = activePicker == ActiveEventPicker.START_DATE,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.separator)
                CalendarInlineDatePicker(
                    selectedDate = date,
                    onSelectDate = onDateChange,
                )
            }
        }
        AnimatedVisibility(
            visible = activePicker == ActiveEventPicker.START_TIME && !allDay,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.separator)
                CalendarIosTimeWheelPicker(
                    time = startTime,
                    onTimeChange = onStartTimeChange,
                )
            }
        }

        GlasmioListRow(
            title = stringResource(R.string.field_ends),
            showTopSeparator = true,
            showDisclosure = false,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlasmioListValuePill(
                        text = CalendarLocaleFormatter.formatDateMedium(date),
                        onClick = { onTogglePicker(ActiveEventPicker.END_DATE) },
                    )
                    if (!allDay) {
                        GlasmioListValuePill(
                            text = endTime.format(TimePillFormatter),
                            onClick = { onTogglePicker(ActiveEventPicker.END_TIME) },
                        )
                    }
                }
            },
        )
        AnimatedVisibility(
            visible = activePicker == ActiveEventPicker.END_DATE,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.separator)
                CalendarInlineDatePicker(
                    selectedDate = date,
                    onSelectDate = onDateChange,
                )
            }
        }
        AnimatedVisibility(
            visible = activePicker == ActiveEventPicker.END_TIME && !allDay,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.separator)
                CalendarIosTimeWheelPicker(
                    time = endTime,
                    onTimeChange = onEndTimeChange,
                )
            }
        }

        GlasmioListRow(
            title = stringResource(R.string.all_day),
            showTopSeparator = true,
            showDisclosure = false,
            trailing = {
                GlasmioSwitch(checked = allDay, onCheckedChange = onAllDayChange)
            },
            onClick = { onAllDayChange(!allDay) },
        )
        GlasmioListRow(
            title = stringResource(R.string.field_repeat),
            showTopSeparator = true,
            showDisclosure = false,
            trailing = {
                GlasmioPopUpButton(
                    selected = repeatOption,
                    items = RepeatOption.entries,
                    onSelected = onRepeatChange,
                    label = { it.localizedLabel() },
                    tint = colors.secondaryContent,
                )
            },
        )
    }

    // 分组 3：地点
    GlasmioGroupedList {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SfIcon("location", "地点", size = 21.dp, tint = colors.secondaryContent)
            FormInputBox(
                value = location,
                onValueChange = onLocationChange,
                placeholder = stringResource(R.string.field_location_placeholder),
                modifier = Modifier.weight(1f),
            )
        }
    }

    // 分组 4：受邀人
    GlasmioGroupedList {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SfIcon("person.2", "受邀人", size = 21.dp, tint = colors.secondaryContent)
            FormInputBox(
                value = invitees,
                onValueChange = onInviteesChange,
                placeholder = "受邀人",
                modifier = Modifier.weight(1f),
            )
        }
    }

    // 分组 5：选项（日历、提醒、行程时间）
    Column {
        GlasmioSectionTitle(stringResource(R.string.field_options))
        GlasmioGroupedList {
            if (selectedCalendar != null) {
                GlasmioListRow(
                    title = stringResource(R.string.field_calendar),
                    showTopSeparator = false,
                    showDisclosure = false,
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(selectedCalendar.color),
                        )
                    },
                    trailing = {
                        GlasmioPopUpButton(
                            selected = selectedCalendar,
                            items = calendars,
                            onSelected = { onCalendarChange(it.id) },
                            label = { it.name },
                            tint = colors.secondaryContent,
                        )
                    },
                )
            }
            GlasmioListRow(
                title = stringResource(R.string.field_alert),
                showTopSeparator = true,
                showDisclosure = false,
                trailing = {
                    GlasmioPopUpButton(
                        selected = alertOption,
                        items = AlertOption.entries,
                        onSelected = onAlertChange,
                        label = { it.localizedLabel() },
                        tint = colors.secondaryContent,
                    )
                },
            )
            GlasmioListRow(
                title = stringResource(R.string.field_travel_time),
                showTopSeparator = true,
                showDisclosure = false,
                trailing = {
                    GlasmioPopUpButton(
                        selected = travelTimeOption,
                        items = TravelTimeOption.entries,
                        onSelected = onTravelTimeChange,
                        label = { it.localizedLabel() },
                        tint = colors.secondaryContent,
                    )
                },
            )
        }
    }

    // 分组 6：详细信息
    Column {
        GlasmioSectionTitle(stringResource(R.string.field_details))
        GlasmioGroupedList {
            FormInputRow(
                value = notes,
                onValueChange = onNotesChange,
                placeholder = stringResource(R.string.field_notes),
                singleLine = false,
            )
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.separator)
            GlasmioListRow(
                title = if (attachments.isEmpty()) "添加附件…" else "附件（${attachments.size}）",
                showTopSeparator = false,
                showDisclosure = false,
                leading = { SfIcon("paperclip", "附件", size = 20.dp, tint = colors.secondaryContent) },
                onClick = onAddAttachment,
            )
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.separator)
            FormInputRow(
                value = url,
                onValueChange = onUrlChange,
                placeholder = "URL",
            )
        }
    }

    if (isEditing) {
        GlasmioGroupedList {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDelete)
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.delete_event),
                    color = CalendarPalette.Red,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun ReminderFormSections(
    title: String,
    onTitleChange: (String) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    url: String,
    onUrlChange: (String) -> Unit,
    notesUrlExpanded: Boolean,
    onExpandNotesUrl: () -> Unit,
    hasDate: Boolean,
    date: LocalDate,
    onOpenDateTimeSheet: () -> Unit,
    hasTime: Boolean,
    onHasTimeChange: (Boolean) -> Unit,
    time: LocalTime,
    onTimeChange: (LocalTime) -> Unit,
    activePicker: ActiveReminderPicker,
    onTogglePicker: (ActiveReminderPicker) -> Unit,
    urgent: Boolean,
    onUrgentChange: (Boolean) -> Unit,
    repeatOption: RepeatOption,
    onRepeatChange: (RepeatOption) -> Unit,
    reminderLists: List<SyncedReminderList>,
    selectedListGuid: String,
    onListChange: (String) -> Unit,
    showLocationField: Boolean,
    location: String,
    onLocationChange: (String) -> Unit,
    showTagField: Boolean,
    tag: String,
    onTagChange: (String) -> Unit,
    attachments: List<String>,
    onOpenDetailsSheet: () -> Unit,
    isEditing: Boolean = false,
    onDelete: () -> Unit = {},
) {
    val colors = GlasmioTheme.colors
    val selectedList = reminderLists.firstOrNull { it.guid == selectedListGuid } ?: reminderLists.first()
    val dateSubtitle = if (hasDate) formatReminderRelativeDate(date) else null
    val timeSubtitle = if (hasTime) formatReminderTimeLabel(time) else null

    // 卡片 1：标题 / 添加标签（按需）/ 备注与 URL（折叠或展开）
    GlasmioGroupedList {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 16.dp, bottom = if (showTagField || notesUrlExpanded) 8.dp else 6.dp),
            ) {
                if (title.isEmpty()) {
                    Text(
                        text = stringResource(R.string.field_title),
                        color = colors.secondaryContent,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                BasicTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = colors.content,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    cursorBrush = SolidColor(CalendarPalette.Red),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (showTagField) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    if (tag.isEmpty()) {
                        Text(
                            text = "添加标签",
                            color = colors.secondaryContent,
                            fontSize = 15.sp,
                        )
                    }
                    BasicTextField(
                        value = tag,
                        onValueChange = onTagChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = CalendarPalette.Blue,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        cursorBrush = SolidColor(CalendarPalette.Red),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (!notesUrlExpanded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onExpandNotesUrl)
                        .padding(horizontal = 16.dp)
                        .padding(top = 6.dp, bottom = 16.dp),
                ) {
                    Text(
                        text = "备注与 URL",
                        color = colors.secondaryContent,
                        fontSize = 16.sp,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    FormInputBox(
                        value = notes,
                        onValueChange = onNotesChange,
                        placeholder = stringResource(R.string.field_notes),
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = colors.separator,
                )
                FormInputRow(
                    value = url,
                    onValueChange = onUrlChange,
                    placeholder = "URL",
                )
            }
        }
    }

    // 卡片 2：日期与时间（日期无开关、点按进入日期与时间子弹窗；时间/紧急带开关）
    Column {
        GlasmioSectionTitle("日期与时间")
        GlasmioGroupedList {
            GlasmioListRow(
                title = "日期",
                subtitle = dateSubtitle,
                subtitleColor = CalendarPalette.Red,
                showTopSeparator = false,
                showDisclosure = false,
                leading = {
                    SfIcon("calendar", "日期", size = 21.dp, tint = colors.secondaryContent)
                },
                onClick = onOpenDateTimeSheet,
            )

            GlasmioListRow(
                title = "时间",
                subtitle = timeSubtitle,
                subtitleColor = CalendarPalette.Red,
                showTopSeparator = true,
                showDisclosure = false,
                leading = {
                    SfIcon("clock", "时间", size = 21.dp, tint = colors.secondaryContent)
                },
                onClick = {
                    if (hasTime) onTogglePicker(ActiveReminderPicker.TIME) else onHasTimeChange(true)
                },
                trailing = {
                    GlasmioSwitch(checked = hasTime, onCheckedChange = onHasTimeChange)
                },
            )
            AnimatedVisibility(
                visible = hasTime && activePicker == ActiveReminderPicker.TIME,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.separator)
                    CalendarIosTimeWheelPicker(
                        time = time,
                        onTimeChange = onTimeChange,
                    )
                }
            }

            GlasmioListRow(
                title = "紧急",
                showTopSeparator = true,
                showDisclosure = false,
                leading = {
                    SfIcon("alarm", "紧急", size = 21.dp, tint = colors.secondaryContent)
                },
                onClick = { onUrgentChange(!urgent) },
                trailing = {
                    GlasmioSwitch(checked = urgent, onCheckedChange = onUrgentChange)
                },
            )
        }
        GlasmioGroupedTableFooter("将此提醒事项标记为紧急以设定闹钟。")
    }

    // 卡片 3：重复（独立单行卡片）
    GlasmioGroupedList {
        GlasmioListRow(
            title = stringResource(R.string.field_repeat),
            showTopSeparator = false,
            showDisclosure = false,
            leading = {
                SfIcon("repeat", stringResource(R.string.field_repeat), size = 20.dp, tint = colors.secondaryContent)
            },
            trailing = {
                GlasmioPopUpButton(
                    selected = repeatOption,
                    items = RepeatOption.entries,
                    onSelected = onRepeatChange,
                    label = { it.localizedLabel() },
                    tint = colors.secondaryContent,
                )
            },
        )
    }

    if (showLocationField || attachments.isNotEmpty()) {
        GlasmioGroupedList {
            if (showLocationField) {
                FormInputRow(
                    value = location,
                    onValueChange = onLocationChange,
                    placeholder = "位置",
                )
            }
            if (attachments.isNotEmpty()) {
                GlasmioListRow(
                    title = "已添加附件",
                    detail = attachments.joinToString("、"),
                    showTopSeparator = showLocationField,
                    showDisclosure = false,
                    leading = {
                        SfIcon("paperclip", "附件", size = 19.dp, tint = colors.secondaryContent)
                    },
                )
            }
        }
    }

    // 分组：更多选项（列表 + 详细信息）
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlasmioSectionTitle("更多选项")
        GlasmioGroupedList {
            GlasmioListRow(
                title = "列表",
                showTopSeparator = false,
                showDisclosure = false,
                leading = {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(CalendarPalette.Orange),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("list.bullet", "列表", size = 15.dp, tint = Color.White)
                    }
                },
                trailing = {
                    GlasmioPopUpButton(
                        selected = selectedList,
                        items = reminderLists,
                        onSelected = { onListChange(it.guid) },
                        label = { it.title },
                        tint = colors.secondaryContent,
                    )
                },
            )
        }

        GlasmioGroupedList {
            GlasmioListRow(
                title = stringResource(R.string.field_details),
                showTopSeparator = false,
                showDisclosure = true,
                leading = {
                    SfIcon("info.circle", stringResource(R.string.field_details), size = 21.dp, tint = colors.secondaryContent)
                },
                onClick = onOpenDetailsSheet,
            )
        }
    }

    if (isEditing) {
        GlasmioGroupedList {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDelete)
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.delete_reminder),
                    color = CalendarPalette.Red,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun ReminderDateTimeSubSheet(
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    hasTime: Boolean,
    onHasTimeChange: (Boolean) -> Unit,
    time: LocalTime,
    onTimeChange: (LocalTime) -> Unit,
    urgent: Boolean,
    onUrgentChange: (Boolean) -> Unit,
    repeatOption: RepeatOption,
    onRepeatChange: (RepeatOption) -> Unit,
    earlyReminder: AlertOption,
    onEarlyReminderChange: (AlertOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val scroll = rememberScrollState()
    val blurProgress = sheetScrollBlurProgress(scroll)
    var showTimeWheel by remember { mutableStateOf(false) }

    GlasmioBottomSheet(
        visible = true,
        onDismissRequest = onDismiss,
        sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true),
        title = "日期与时间",
        showGrabber = false,
        topBarBlurProgress = blurProgress,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlasmioIconButton(
                    onClick = onDismiss,
                    style = GlassSurfaceStyle.Navigation,
                    size = 44.dp,
                ) {
                    SfIcon(
                        systemName = "xmark",
                        contentDescription = stringResource(R.string.action_close),
                        size = 20.dp,
                        tint = GlasmioTheme.colors.content,
                    )
                }
                Text(
                    text = "日期与时间",
                    color = GlasmioTheme.colors.content,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                CalendarConfirmCheckButton(
                    onClick = onDismiss,
                    enabled = true,
                    size = 44.dp,
                    contentDescription = stringResource(R.string.action_done),
                )
            }
        },
    ) {
        val colors = GlasmioTheme.colors
        val contentPadding = LocalGlasmioSheetContentPadding.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp)
                .padding(
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                GlasmioSectionTitle("日期与时间")
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = "日期",
                        subtitle = formatReminderRelativeDate(date),
                        subtitleColor = CalendarPalette.Red,
                        showTopSeparator = false,
                        showDisclosure = false,
                        leading = {
                            SfIcon("calendar", "日期", size = 21.dp, tint = colors.secondaryContent)
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = colors.separator)
                    CalendarInlineDatePicker(
                        selectedDate = date,
                        onSelectDate = onDateChange,
                    )
                    GlasmioListRow(
                        title = "时间",
                        subtitle = if (hasTime) formatReminderTimeLabel(time) else null,
                        subtitleColor = CalendarPalette.Red,
                        showTopSeparator = true,
                        showDisclosure = false,
                        leading = {
                            SfIcon("clock", "时间", size = 21.dp, tint = colors.secondaryContent)
                        },
                        onClick = {
                            if (hasTime) showTimeWheel = !showTimeWheel else {
                                onHasTimeChange(true)
                                showTimeWheel = true
                            }
                        },
                        trailing = {
                            GlasmioSwitch(
                                checked = hasTime,
                                onCheckedChange = {
                                    onHasTimeChange(it)
                                    showTimeWheel = it
                                },
                            )
                        },
                    )
                    AnimatedVisibility(
                        visible = hasTime && showTimeWheel,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column {
                            HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.separator)
                            CalendarIosTimeWheelPicker(
                                time = time,
                                onTimeChange = onTimeChange,
                            )
                        }
                    }
                    GlasmioListRow(
                        title = "紧急",
                        showTopSeparator = true,
                        showDisclosure = false,
                        leading = {
                            SfIcon("alarm", "紧急", size = 21.dp, tint = colors.secondaryContent)
                        },
                        onClick = { onUrgentChange(!urgent) },
                        trailing = {
                            GlasmioSwitch(checked = urgent, onCheckedChange = onUrgentChange)
                        },
                    )
                }
                GlasmioGroupedTableFooter("将此提醒事项标记为紧急以设定闹钟。")
            }

            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.field_repeat),
                    showTopSeparator = false,
                    showDisclosure = false,
                    leading = {
                        SfIcon("repeat", stringResource(R.string.field_repeat), size = 20.dp, tint = colors.secondaryContent)
                    },
                    trailing = {
                        GlasmioPopUpButton(
                            selected = repeatOption,
                            items = RepeatOption.entries,
                            onSelected = onRepeatChange,
                            label = { it.localizedLabel() },
                            tint = colors.secondaryContent,
                        )
                    },
                )
                GlasmioListRow(
                    title = "提前提醒",
                    showTopSeparator = true,
                    showDisclosure = false,
                    leading = {
                        SfIcon("bell", "提前提醒", size = 20.dp, tint = colors.secondaryContent)
                    },
                    trailing = {
                        GlasmioPopUpButton(
                            selected = earlyReminder,
                            items = AlertOption.entries,
                            onSelected = onEarlyReminderChange,
                            label = { it.localizedLabel() },
                            tint = colors.secondaryContent,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun ReminderDetailsSubSheet(
    priority: Int,
    onPriorityChange: (Int) -> Unit,
    flagged: Boolean,
    onFlaggedChange: (Boolean) -> Unit,
    location: String,
    onLocationChange: (String) -> Unit,
    tag: String,
    onTagChange: (String) -> Unit,
    earlyReminder: AlertOption,
    onEarlyReminderChange: (AlertOption) -> Unit,
    attachments: List<String>,
    onDismiss: () -> Unit,
) {
    val scroll = rememberScrollState()
    val blurProgress = sheetScrollBlurProgress(scroll)
    val selectedPriorityPair = PriorityChoices.firstOrNull { it.first == priority } ?: PriorityChoices.first()

    GlasmioBottomSheet(
        visible = true,
        onDismissRequest = onDismiss,
        sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true),
        title = stringResource(R.string.field_details),
        showGrabber = false,
        topBarBlurProgress = blurProgress,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlasmioIconButton(
                    onClick = onDismiss,
                    style = GlassSurfaceStyle.Navigation,
                    size = 44.dp,
                ) {
                    SfIcon(
                        systemName = "xmark",
                        contentDescription = stringResource(R.string.action_close),
                        size = 20.dp,
                        tint = GlasmioTheme.colors.content,
                    )
                }
                Text(
                    text = stringResource(R.string.field_details),
                    color = GlasmioTheme.colors.content,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                CalendarConfirmCheckButton(
                    onClick = onDismiss,
                    enabled = true,
                    size = 44.dp,
                    contentDescription = stringResource(R.string.action_done),
                )
            }
        },
    ) {
        val colors = GlasmioTheme.colors
        val contentPadding = LocalGlasmioSheetContentPadding.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp)
                .padding(
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "提前提醒",
                    showTopSeparator = false,
                    showDisclosure = false,
                    leading = {
                        SfIcon("bell", "提前提醒", size = 20.dp, tint = colors.secondaryContent)
                    },
                    trailing = {
                        GlasmioPopUpButton(
                            selected = earlyReminder,
                            items = AlertOption.entries,
                            onSelected = onEarlyReminderChange,
                            label = { it.localizedLabel() },
                            tint = colors.secondaryContent,
                        )
                    },
                )
                GlasmioListRow(
                    title = "旗标",
                    showTopSeparator = true,
                    showDisclosure = false,
                    leading = {
                        SfIcon(if (flagged) "flag.fill" else "flag", "旗标", size = 20.dp, tint = CalendarPalette.Orange)
                    },
                    onClick = { onFlaggedChange(!flagged) },
                    trailing = {
                        GlasmioSwitch(checked = flagged, onCheckedChange = onFlaggedChange)
                    },
                )
                GlasmioListRow(
                    title = "优先级",
                    showTopSeparator = true,
                    showDisclosure = false,
                    leading = {
                        SfIcon("exclamationmark.circle", "优先级", size = 20.dp, tint = colors.secondaryContent)
                    },
                    trailing = {
                        GlasmioPopUpButton(
                            selected = selectedPriorityPair,
                            items = PriorityChoices,
                            onSelected = { onPriorityChange(it.first) },
                            label = { it.second },
                            tint = colors.secondaryContent,
                        )
                    },
                )
            }

            GlasmioGroupedList {
                FormInputRow(
                    value = location,
                    onValueChange = onLocationChange,
                    placeholder = "位置",
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.separator)
                FormInputRow(
                    value = tag,
                    onValueChange = onTagChange,
                    placeholder = "#标签",
                )
                if (attachments.isNotEmpty()) {
                    GlasmioListRow(
                        title = "已添加附件",
                        detail = attachments.joinToString("、"),
                        showTopSeparator = true,
                        showDisclosure = false,
                        leading = {
                            SfIcon("paperclip", "附件", size = 19.dp, tint = colors.secondaryContent)
                        },
                    )
                }
            }
        }
    }
}

private fun formatReminderRelativeDate(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> "今天"
        today.plusDays(1) -> "明天"
        today.minusDays(1) -> "昨天"
        else -> CalendarLocaleFormatter.formatDateMedium(date)
    }
}

private fun formatReminderTimeLabel(time: LocalTime): String {
    val hour = time.hour
    val period = when {
        hour < 6 -> "凌晨"
        hour < 12 -> "上午"
        hour == 12 -> "中午"
        hour < 18 -> "下午"
        else -> "晚上"
    }
    val hour12 = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    return String.format(Locale.SIMPLIFIED_CHINESE, "%s %d:%02d", period, hour12, time.minute)
}

@Composable
private fun FormInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean = true,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        FormInputBox(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            singleLine = singleLine,
            fontWeight = fontWeight,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun FormInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    val colors = GlasmioTheme.colors
    Box(modifier = modifier) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = colors.secondaryContent,
                fontSize = 16.sp,
                fontWeight = fontWeight,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 3,
            textStyle = TextStyle(
                color = colors.content,
                fontSize = 16.sp,
                fontWeight = fontWeight,
            ),
            cursorBrush = SolidColor(CalendarPalette.Red),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
