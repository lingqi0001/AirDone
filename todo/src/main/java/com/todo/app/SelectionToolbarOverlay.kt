package com.todo.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionGroup
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
internal fun SelectionToolbarOverlay(
    selection: ReminderSelection,
    currentRoute: String?,
    userLists: List<UserList>,
    onChangeList: (UserList) -> Unit,
    onMoveToList: (Set<String>, String) -> Unit,
    modifier: Modifier = Modifier,
    activeListOverride: UserList? = null,
    allowPrioritySelection: Boolean = false,
    onMoveToRecentlyDeleted: (List<Pair<String?, ListReminder>>) -> Unit = {},
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val hasSelection = selection.selected.isNotEmpty()
    val isTemplateMode = activeListOverride != null

    val activeUserList = activeListOverride ?: remember(currentRoute, userLists) {
        if (currentRoute != null && currentRoute.startsWith("user-list:")) {
            userLists.firstOrNull { it.id == currentRoute.removePrefix("user-list:") }
        } else null
    }

    fun isSelected(listId: String, reminderId: String): Boolean =
        reminderId in selection.selected || "$listId:$reminderId" in selection.selected

    fun updateSelectedReminders(transform: (ListReminder) -> ListReminder?) {
        val targetLists = if (activeUserList != null) listOf(activeUserList) else userLists.filter { !it.isGroup }
        targetLists.forEach { list ->
            var changed = false
            val next = list.reminders.mapNotNull { rem ->
                if (isSelected(list.id, rem.id)) {
                    changed = true
                    val updated = transform(rem)
                    if (!isTemplateMode) {
                        if (updated == null || updated.completed) {
                            ReminderAlarmScheduler.cancelReminder(context, rem.id)
                            rem.subtasks.forEach { ReminderAlarmScheduler.cancelReminder(context, it.id) }
                        } else {
                            ReminderAlarmScheduler.scheduleReminder(context, updated, list.id)
                        }
                    }
                    updated
                } else rem
            }
            if (changed) {
                onChangeList(list.copy(reminders = next, count = next.count { !it.completed }))
            }
        }
    }

    val selectedReminders = remember(selection.selected, userLists, activeUserList) {
        val targetLists = if (activeUserList != null) listOf(activeUserList) else userLists.filter { !it.isGroup }
        targetLists.flatMap { list ->
            list.reminders.filter { isSelected(list.id, it.id) }
        }
    }

    var showDateSheet by remember { mutableStateOf(false) }
    var showMoveListSheet by remember { mutableStateOf(false) }
    var showTagsSheet by remember { mutableStateOf(false) }
    var showNewSectionSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var sectionMenuOpen by remember { mutableStateOf(false) }
    var urgentMenuOpen by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }

    val sectionMenuAnchor = rememberGlasmioMenuAnchorState()
    val deleteMenuAnchor = rememberGlasmioMenuAnchorState()
    val urgentMenuAnchor = rememberGlasmioMenuAnchorState()
    val moreMenuAnchor = rememberGlasmioMenuAnchorState()

    AnimatedVisibility(
        visible = selection.active && hasSelection,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                GlasmioIconButton(
                    onClick = { showDateSheet = true },
                    enabled = hasSelection,
                    style = GlassSurfaceStyle.Navigation,
                    size = 48.dp,
                ) {
                    SelectionCalendarClockIcon(tint = colors.content, modifier = Modifier.size(22.dp))
                }
                if (!isTemplateMode && userLists.isNotEmpty()) {
                    GlasmioIconButton(
                        onClick = { showMoveListSheet = true },
                        enabled = hasSelection,
                        style = GlassSurfaceStyle.Navigation,
                        size = 48.dp,
                    ) {
                        MenuListIcon(tint = colors.content)
                    }
                }
                if (activeUserList != null) {
                    GlasmioIconButton(
                        onClick = { sectionMenuOpen = true },
                        enabled = hasSelection,
                        style = GlassSurfaceStyle.Navigation,
                        size = 48.dp,
                        modifier = Modifier.glasmioMenuAnchor(sectionMenuAnchor, onOpenMenu = {
                            if (hasSelection) sectionMenuOpen = true
                        }),
                    ) {
                        SelectionMoveSectionIcon(tint = colors.content, modifier = Modifier.size(22.dp))
                    }
                }
                GlasmioIconButton(
                    onClick = { showDeleteConfirm = true },
                    enabled = hasSelection,
                    style = GlassSurfaceStyle.Navigation,
                    size = 48.dp,
                    modifier = Modifier.glasmioMenuAnchor(deleteMenuAnchor, onOpenMenu = {
                        if (hasSelection) showDeleteConfirm = true
                    }),
                ) {
                    MenuTrashIcon(tint = colors.content)
                }
                GlasmioIconButton(
                    onClick = { urgentMenuOpen = true },
                    enabled = hasSelection,
                    style = GlassSurfaceStyle.Navigation,
                    size = 48.dp,
                    modifier = Modifier.glasmioMenuAnchor(urgentMenuAnchor, onOpenMenu = {
                        if (hasSelection) urgentMenuOpen = true
                    }),
                ) {
                    ReminderUrgentAlarmIcon(tint = colors.content, size = 22.dp)
                }
                if (activeUserList == null) {
                    val allFlagged = (selectedReminders.isNotEmpty() && selectedReminders.all { it.flagged })
                    GlasmioIconButton(
                        onClick = {
                                updateSelectedReminders { it.copy(flagged = !allFlagged) }
                                selection.finish()
                        },
                        enabled = hasSelection,
                        style = GlassSurfaceStyle.Navigation,
                        size = 48.dp,
                    ) {
                        if (allFlagged) {
                            ReminderUnflagIcon(tint = colors.content, size = 22.dp)
                        } else {
                            ReminderFlagFillIcon(tint = colors.content, size = 22.dp)
                        }
                    }
                }
            }

            GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                GlasmioIconButton(
                    onClick = { moreMenuOpen = true },
                    enabled = hasSelection,
                    style = GlassSurfaceStyle.Navigation,
                    size = 48.dp,
                    modifier = Modifier.glasmioMenuAnchor(moreMenuAnchor, onOpenMenu = {
                        if (hasSelection) moreMenuOpen = true
                    }),
                ) {
                    SfIcon("ellipsis", null, tint = colors.content, modifier = Modifier.size(21.dp))
                }
            }
        }
    }

    if (sectionMenuOpen && activeUserList != null) {
        val items = buildList {
            add(
                GlasmioCascadingMenuItem(
                    title = stringResource(R.string.copy_selection_toolbar_overlay_none),
                    onClick = {
                        updateSelectedReminders { it.copy(sectionId = null) }
                        sectionMenuOpen = false
                        selection.finish()
                    },
                ),
            )
            activeUserList.sections.forEachIndexed { idx, sec ->
                add(
                    GlasmioCascadingMenuItem(
                        title = sec.title,
                        separatorBefore = idx == 0,
                        onClick = {
                            updateSelectedReminders { it.copy(sectionId = sec.id) }
                            sectionMenuOpen = false
                            selection.finish()
                        },
                    ),
                )
            }
            add(
                GlasmioCascadingMenuItem(
                    title = stringResource(R.string.copy_selection_toolbar_overlay_new_section_with_selection),
                    separatorBefore = true,
                    onClick = {
                        val newSec = ListSection(title = "")
                        val updatedReminders = activeUserList.reminders.map { rem ->
                            if (isSelected(activeUserList.id, rem.id)) rem.copy(sectionId = newSec.id) else rem
                        }
                        onChangeList(
                            activeUserList.copy(
                                sections = activeUserList.sections + newSec,
                                reminders = updatedReminders,
                            ),
                        )
                        selection.editingSectionId = newSec.id
                        sectionMenuOpen = false
                        selection.finish()
                    },
                ),
            )
        }
        GlasmioCascadingMenu(
            anchorBounds = sectionMenuAnchor.bounds,
            items = items,
            title = stringResource(R.string.copy_selection_toolbar_overlay_move_to_section),
            expandedDescription = "",
            collapsedDescription = "",
            onDismiss = { sectionMenuOpen = false },
            menuAnchorState = sectionMenuAnchor,
            useAccentIcons = false,
        )
    }

    val allUrgent = selectedReminders.isNotEmpty() && selectedReminders.all { it.urgent }
    GlasmioMenu(
        expanded = urgentMenuOpen,
        onExpandedChange = { urgentMenuOpen = it },
        itemCount = 2,
        menuWidth = 238.dp,
        heightOverride = 109.dp,
        menuAnchorState = urgentMenuAnchor,
        externalAnchorBounds = urgentMenuAnchor.bounds,
        morphFromAnchor = true,
        expandFromAnchor = Alignment.CenterHorizontally,
        anchor = {},
    ) { childBackdrop, close ->
        GlasmioMenuItem(
            title = stringResource(R.string.copy_selection_toolbar_overlay_mark_as_urgent),
            icon = { ReminderUrgentAlarmIcon(tint = colors.content, size = 18.dp) },
            trailing = if (allUrgent) ({ Text("✓", color = colors.content) }) else null,
            backdrop = childBackdrop,
            onClick = {
                close()
                updateSelectedReminders { reminderWithUrgent(it, true) }
                selection.finish()
            },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.separator))
        GlasmioMenuItem(
            title = stringResource(R.string.copy_selection_toolbar_overlay_none),
            systemName = if (!allUrgent) "checkmark" else null,
            backdrop = childBackdrop,
            onClick = {
                close()
                updateSelectedReminders { it.copy(urgent = false) }
                selection.finish()
            },
        )
    }

    if (moreMenuOpen) {
        val allCompleted = selectedReminders.isNotEmpty() && selectedReminders.all { it.completed }
        val allFlagged = selectedReminders.isNotEmpty() && selectedReminders.all { it.flagged }
        GlasmioCascadingMenu(
            anchorBounds = moreMenuAnchor.bounds,
            items = buildList {
                add(
                    GlasmioCascadingMenuItem(
                        title = androidx.compose.ui.res.stringResource(if (allCompleted) R.string.copy_selection_toolbar_overlay_mark_as_incomplete else R.string.copy_selection_toolbar_overlay_mark_as_completed),
                        icon = { SelectionMarkCompletedIcon(tint = colors.content, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            val nextDone = !allCompleted
                            val now = System.currentTimeMillis()
                            updateSelectedReminders {
                                if (nextDone) completeReminder(it, now) else it.copy(completed = false, completedAt = null)
                            }
                            moreMenuOpen = false
                            selection.finish()
                        },
                    ),
                )
                add(
                    GlasmioCascadingMenuItem(
                        title = stringResource(R.string.copy_selection_toolbar_overlay_add_tag),
                        icon = { ReminderHashTagIcon(tint = colors.content, size = 18.dp) },
                        onClick = {
                            moreMenuOpen = false
                            showTagsSheet = true
                        },
                    ),
                )
                if (allowPrioritySelection) add(
                    GlasmioCascadingMenuItem(
                        title = stringResource(R.string.copy_selection_toolbar_overlay_priority),
                        icon = { MenuSortIcon(colors.content) },
                        children = listOf(
                            3 to stringResource(R.string.copy_selection_toolbar_overlay_high), 2 to stringResource(R.string.copy_selection_toolbar_overlay_medium),
                            1 to stringResource(R.string.copy_selection_toolbar_overlay_low), 0 to stringResource(R.string.copy_selection_toolbar_overlay_none),
                        ).map { (value, label) ->
                            GlasmioCascadingMenuItem(label,
                                systemName = if (selectedReminders.isNotEmpty() && selectedReminders.all { it.priority == value }) "checkmark" else null,
                                onClick = { updateSelectedReminders { it.copy(priority = value) }; moreMenuOpen = false; selection.finish() })
                        },
                    ),
                )
                if (activeUserList != null) {
                    add(
                        GlasmioCascadingMenuItem(
                            title = androidx.compose.ui.res.stringResource(if (allFlagged) R.string.copy_selection_toolbar_overlay_unstar else R.string.copy_selection_toolbar_overlay_star),
                            icon = { SfIcon("flag", null, tint = colors.content, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                val nextFlag = !allFlagged
                                updateSelectedReminders { it.copy(flagged = nextFlag) }
                                moreMenuOpen = false
                                selection.finish()
                            },
                        ),
                    )
                }
            },
            title = stringResource(R.string.action_more),
            expandedDescription = "",
            collapsedDescription = "",
            onDismiss = { moreMenuOpen = false },
            menuAnchorState = moreMenuAnchor,
            useAccentIcons = false,
        )
    }

    if (showDateSheet) {
        var dateEnabled by remember { mutableStateOf(true) }
        var isCalendarExpanded by remember { mutableStateOf(true) }
        var selectedDate by remember { mutableStateOf(LocalDate.now()) }
        var timeEnabled by remember { mutableStateOf(false) }
        var isTimePickerExpanded by remember { mutableStateOf(false) }
        var selectedTime by remember { mutableStateOf(LocalTime.of(9, 0)) }
        var urgent by remember { mutableStateOf(false) }
        var repeatPreset by remember { mutableStateOf(RepeatPreset.Never) }
        var earlyMinutes by remember { mutableStateOf<Int?>(null) }
        val accentBlue = NewReminderPalette.accentBlue()
        val hasDateChanges = !dateEnabled ||
            selectedDate != LocalDate.now() ||
            timeEnabled ||
            selectedTime != LocalTime.of(9, 0) ||
            urgent ||
            repeatPreset != RepeatPreset.Never ||
            earlyMinutes != null
        ListEditorSheet(
            title = stringResource(R.string.copy_selection_toolbar_overlay_date_time),
            onCancel = { showDateSheet = false },
            hasChanges = hasDateChanges,
            onSave = {
                val dueMillis = if (dateEnabled) {
                    val zdt = if (timeEnabled) {
                        selectedDate.atTime(selectedTime).atZone(ZoneId.systemDefault())
                    } else {
                        selectedDate.atStartOfDay(ZoneId.systemDefault())
                    }
                    zdt.toInstant().toEpochMilli()
                } else null
                updateSelectedReminders {
                    it.copy(
                        dateEnabled = dateEnabled,
                        timeEnabled = dateEnabled && timeEnabled,
                        dueAt = dueMillis,
                        urgent = urgent,
                        repeatRule = if (repeatPreset == RepeatPreset.Never) null else ReminderRepeatRule(preset = repeatPreset),
                        earlyReminderMinutes = earlyMinutes,
                    )
                }
                showDateSheet = false
                selection.finish()
            },
        ) {
            Text(
                text = stringResource(R.string.copy_selection_toolbar_overlay_date_time),
                color = colors.secondaryContent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 16.dp),
            )
            GlasmioGroupedList {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = dateEnabled, interactionSource = null, indication = null) {
                            isCalendarExpanded = !isCalendarExpanded
                            isTimePickerExpanded = false
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderCalendarIcon(tint = colors.secondaryContent, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.copy_selection_toolbar_overlay_date), color = colors.content, fontSize = 17.sp)
                        if (dateEnabled) {
                            Text(selectedDate.toString(), color = accentBlue, fontSize = 13.sp)
                        }
                    }
                    GlasmioSwitch(
                        checked = dateEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                dateEnabled = true
                                isCalendarExpanded = true
                                isTimePickerExpanded = false
                            } else {
                                dateEnabled = false
                                isCalendarExpanded = false
                                timeEnabled = false
                                isTimePickerExpanded = false
                                urgent = false
                                repeatPreset = RepeatPreset.Never
                                earlyMinutes = null
                            }
                        },
                    )
                }
                androidx.compose.animation.AnimatedVisibility(visible = dateEnabled && isCalendarExpanded) {
                    ReminderCalendarGrid(
                        selectedDate = selectedDate,
                        onSelectDate = { selectedDate = it },
                    )
                }
                Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(0.5.dp).background(colors.separator))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = timeEnabled, interactionSource = null, indication = null) {
                            isTimePickerExpanded = !isTimePickerExpanded
                            isCalendarExpanded = false
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderClockIcon(tint = colors.secondaryContent, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.copy_selection_toolbar_overlay_time), color = colors.content, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    GlasmioSwitch(
                        checked = timeEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                dateEnabled = true
                                timeEnabled = true
                                isTimePickerExpanded = true
                                isCalendarExpanded = false
                            } else {
                                timeEnabled = false
                                isTimePickerExpanded = false
                                urgent = false
                            }
                        },
                    )
                }
                androidx.compose.animation.AnimatedVisibility(visible = timeEnabled && isTimePickerExpanded) {
                    IosTimeWheelPicker(
                        time = selectedTime,
                        onTimeChange = { selectedTime = it },
                    )
                }
                Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(0.5.dp).background(colors.separator))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderUrgentAlarmIcon(tint = colors.secondaryContent, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.copy_selection_toolbar_overlay_urgent), color = colors.content, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    GlasmioSwitch(
                        checked = urgent,
                        onCheckedChange = { enabled ->
                            urgent = enabled
                            if (enabled) {
                                val wasDateEnabled = dateEnabled
                                val wasUntimed = !dateEnabled || !timeEnabled
                                dateEnabled = true
                                timeEnabled = true
                                if (wasUntimed) {
                                    val nextMs = nextWholeHourOnDay(if (wasDateEnabled) selectedDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() else null, java.time.ZoneId.systemDefault())
                                    val nextZ = java.time.Instant.ofEpochMilli(nextMs).atZone(java.time.ZoneId.systemDefault())
                                    selectedDate = nextZ.toLocalDate()
                                    selectedTime = nextZ.toLocalTime()
                                }
                            }
                        },
                    )
                }
            }
            Text(
                text = stringResource(R.string.copy_selection_toolbar_overlay_mark_this_reminder_as_urgent_to_set_an_alarm),
                color = colors.secondaryContent,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            val repeatOptions = listOf(
                RepeatPreset.Never,
                RepeatPreset.Daily,
                RepeatPreset.Weekdays,
                RepeatPreset.Weekly,
                RepeatPreset.Monthly,
                RepeatPreset.Yearly,
            )
            val earlyOptions: List<Int?> = listOf(null, 5, 15, 30, 60)
            androidx.compose.animation.AnimatedVisibility(visible = dateEnabled) {
                GlasmioGroupedList {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderRepeatIcon(tint = colors.secondaryContent, size = 18.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.copy_selection_toolbar_overlay_repeat), color = colors.content, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    GlasmioPopUpButton(
                        selected = repeatPreset,
                        items = repeatOptions,
                        onSelected = { repeatPreset = it },
                        tint = colors.secondaryContent,
                        label = { preset ->
                            when (preset) {
                                RepeatPreset.Never -> androidx.compose.ui.res.stringResource(R.string.repeat_never)
                                RepeatPreset.Hourly -> stringResource(R.string.copy_selection_toolbar_overlay_hourly)
                                RepeatPreset.Daily -> stringResource(R.string.copy_selection_toolbar_overlay_daily)
                                RepeatPreset.Weekdays -> stringResource(R.string.copy_selection_toolbar_overlay_weekdays)
                                RepeatPreset.Weekends -> stringResource(R.string.copy_selection_toolbar_overlay_weekends)
                                RepeatPreset.Weekly -> stringResource(R.string.copy_selection_toolbar_overlay_weekly)
                                RepeatPreset.Biweekly -> stringResource(R.string.copy_selection_toolbar_overlay_biweekly)
                                RepeatPreset.Monthly -> stringResource(R.string.copy_selection_toolbar_overlay_monthly)
                                RepeatPreset.Every3Months -> stringResource(R.string.copy_selection_toolbar_overlay_every_3_months)
                                RepeatPreset.Every6Months -> stringResource(R.string.copy_selection_toolbar_overlay_every_6_months)
                                RepeatPreset.Yearly -> stringResource(R.string.copy_selection_toolbar_overlay_yearly)
                                RepeatPreset.Custom -> stringResource(R.string.copy_selection_toolbar_overlay_custom)
                            }
                        },
                    )
                }
                Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(0.5.dp).background(colors.separator))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SfIcon("bell", null, tint = colors.secondaryContent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.copy_selection_toolbar_overlay_early_reminder), color = colors.content, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    GlasmioPopUpButton(
                        selected = earlyMinutes,
                        items = earlyOptions,
                        onSelected = { earlyMinutes = it },
                        tint = colors.secondaryContent,
                        label = { mins ->
                            when (mins) {
                                null -> stringResource(R.string.copy_selection_toolbar_overlay_none)
                                5 -> stringResource(R.string.copy_selection_toolbar_overlay_5_minutes_before)
                                15 -> stringResource(R.string.copy_selection_toolbar_overlay_15_minutes_before)
                                30 -> stringResource(R.string.copy_selection_toolbar_overlay_30_minutes_before)
                                60 -> stringResource(R.string.copy_selection_toolbar_overlay_1_hour_before)
                                else -> androidx.compose.ui.res.stringResource(R.string.copy_selection_toolbar_overlay_min_before, "${mins}")
                            }
                        },
                    )
                }
            }
            }
        }
    }

    if (showMoveListSheet) {
        val listState = rememberLazyListState()
        val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
        val sheetTitle = stringResource(R.string.copy_selection_toolbar_overlay_move_to_list)
        var targetListId by remember {
            mutableStateOf(activeUserList?.id ?: userLists.firstOrNull { !it.isGroup }?.id.orEmpty())
        }
        GlasmioBottomSheet(
            visible = true,
            onDismissRequest = { showMoveListSheet = false },
            sheetState = sheetState,
            title = sheetTitle,
            showGrabber = false,
            topBarBlurProgress = io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge(listState),
            topBar = {
                GlasmioSheetTopToolbar(
                    title = sheetTitle,
                    navigation = {
                        GlasmioSheetToolbarButton(onClick = { showMoveListSheet = false }) {
                            SfIcon("xmark", stringResource(R.string.action_cancel))
                        }
                    },
                    actions = {
                        ConfirmationIconButton(
                            onClick = {
                                if (targetListId.isNotBlank()) {
                                    val rawIds = userLists.filter { !it.isGroup }.flatMap { l ->
                                        l.reminders.filter { isSelected(l.id, it.id) }.map { it.id }
                                    }.toSet()
                                    if (activeUserList != null) {
                                        onMoveToList(rawIds, targetListId)
                                    } else {
                                        val moved = mutableListOf<ListReminder>()
                                        userLists.filter { !it.isGroup && it.id != targetListId }.forEach { l ->
                                            val keep = l.reminders.filterNot { isSelected(l.id, it.id) }
                                            val take = l.reminders.filter { isSelected(l.id, it.id) }
                                            if (take.isNotEmpty()) {
                                                moved += take.map { it.copy(sectionId = null) }
                                                onChangeList(l.copy(reminders = keep, count = keep.count { !it.completed }))
                                            }
                                        }
                                        val target = userLists.firstOrNull { it.id == targetListId }
                                        if (target != null && moved.isNotEmpty()) {
                                            val existingIds = target.reminders.map { it.id }.toHashSet()
                                            val combined = target.reminders + moved.distinctBy { it.id }.filter { it.id !in existingIds }
                                            onChangeList(target.copy(reminders = combined, count = combined.count { !it.completed }))
                                        }
                                    }
                                    showMoveListSheet = false
                                    selection.finish()
                                }
                            },
                            enabled = targetListId.isNotBlank()) {
                            SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White)
                        }
                    },
                )
            },
        ) {
            ListSelectionPage(
                userLists = userLists,
                selectedListId = targetListId,
                listState = listState,
                onSelectList = { id -> targetListId = id },
            )
        }
    }

    if (showTagsSheet) {
        val allExistingTags = remember(userLists) {
            userLists.filter { !it.isGroup }
                .flatMap { it.reminders }
                .flatMap { it.tags }
                .distinct()
        }
        var batchTags by remember { mutableStateOf<List<String>>(emptyList()) }
        val tagsScroll = rememberScrollState()
        val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
        val sheetTitle = stringResource(R.string.copy_selection_toolbar_overlay_add_tag)
        GlasmioBottomSheet(
            visible = true,
            onDismissRequest = { showTagsSheet = false },
            sheetState = sheetState,
            title = sheetTitle,
            showGrabber = false,
            topBarBlurProgress = sheetScrollBlurProgress(tagsScroll),
            topBar = {
                GlasmioSheetTopToolbar(
                    title = sheetTitle,
                    navigation = {
                        GlasmioSheetToolbarButton(onClick = { showTagsSheet = false }) {
                            SfIcon("xmark", stringResource(R.string.action_cancel))
                        }
                    },
                    actions = {
                        ConfirmationIconButton(
                            onClick = {
                                if (batchTags.isNotEmpty()) {
                                    updateSelectedReminders { rem ->
                                        rem.copy(tags = (rem.tags + batchTags).distinct())
                                    }
                                }
                                showTagsSheet = false
                                selection.finish()
                            },
                            enabled = batchTags.isNotEmpty()) {
                            SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White)
                        }
                    },
                )
            },
        ) {
            TagsEditorPage(
                tags = batchTags,
                allExistingTags = allExistingTags,
                onUpdateTags = { batchTags = it },
                scrollState = tagsScroll,
            )
        }
    }

    if (showNewSectionSheet && activeUserList != null) {
        var sectionTitle by remember { mutableStateOf("") }
        ListEditorSheet(
            title = stringResource(R.string.copy_selection_toolbar_overlay_new_section),
            onCancel = { showNewSectionSheet = false },
            onSave = {
                val clean = sectionTitle.trim()
                if (clean.isNotEmpty()) {
                    val newSec = ListSection(title = clean)
                    val nextSections = activeUserList.sections + newSec
                    val nextReminders = activeUserList.reminders.map {
                        if (isSelected(activeUserList.id, it.id)) it.copy(sectionId = newSec.id) else it
                    }
                    onChangeList(activeUserList.copy(sections = nextSections, reminders = nextReminders))
                }
                showNewSectionSheet = false
                selection.finish()
            },
            canSave = sectionTitle.isNotBlank(),
            hasChanges = sectionTitle.isNotEmpty(),
        ) {
            GlasmioTextField(sectionTitle, { sectionTitle = it }, placeholder = stringResource(R.string.copy_selection_toolbar_overlay_section_title))
        }
    }

    val deleteCount = selectedReminders.size
    val deletePrompt = if (deleteCount == 1) {
        stringResource(R.string.copy_selection_toolbar_overlay_are_you_sure_you_want_to_delete_this_reminder)
    } else {
        androidx.compose.ui.res.stringResource(R.string.copy_selection_toolbar_overlay_are_you_sure_you_want_to_delete_these_reminde, "${deleteCount}")
    }
    val deleteActionLabel = if (deleteCount == 1) {
        stringResource(R.string.copy_selection_toolbar_overlay_delete_reminder)
    } else {
        androidx.compose.ui.res.stringResource(R.string.copy_selection_toolbar_overlay_delete_reminders, "${deleteCount}")
    }
    GlasmioMenu(
        expanded = showDeleteConfirm,
        onExpandedChange = { showDeleteConfirm = it },
        itemCount = 2,
        menuWidth = 264.dp,
        heightOverride = 114.dp,
        menuAnchorState = deleteMenuAnchor,
        externalAnchorBounds = deleteMenuAnchor.bounds,
        morphFromAnchor = true,
        expandFromAnchor = Alignment.CenterHorizontally,
        anchor = {},
    ) { _, close ->
        Text(
            text = deletePrompt,
            color = colors.content,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
                    if (!isTemplateMode) {
                        val targetLists = if (activeUserList != null) listOf(activeUserList) else userLists.filter { !it.isGroup }
                        val deletedPairs = targetLists.flatMap { list ->
                            list.reminders.filter { isSelected(list.id, it.id) }.map { list.id to it }
                        }
                        if (deletedPairs.isNotEmpty()) {
                            onMoveToRecentlyDeleted(deletedPairs)
                        }
                    }
                    updateSelectedReminders { null }
                    selection.finish()
                }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = deleteActionLabel,
                color = Color(0xFFFF3B30),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun ReminderDateTimeSheet(
    initial: ListReminder?,
    onCancel: () -> Unit,
    onSave: (
        dateEnabled: Boolean,
        timeEnabled: Boolean,
        dueMillis: Long?,
        urgent: Boolean,
        repeatPreset: RepeatPreset,
        earlyMinutes: Int?,
    ) -> Unit,
) {
    val colors = LocalGlassColors.current
    val initialZoned = remember(initial?.id, initial?.dueAt) {
        initial?.dueAt?.let { java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()) }
    }
    var dateEnabled by remember(initial?.id) { mutableStateOf(initial?.dateEnabled ?: true) }
    var isCalendarExpanded by remember(initial?.id) { mutableStateOf(true) }
    var selectedDate by remember(initial?.id) { mutableStateOf(initialZoned?.toLocalDate() ?: LocalDate.now()) }
    var timeEnabled by remember(initial?.id) { mutableStateOf(initial?.timeEnabled ?: false) }
    var isTimePickerExpanded by remember(initial?.id) { mutableStateOf(false) }
    var selectedTime by remember(initial?.id) { mutableStateOf(initialZoned?.toLocalTime() ?: LocalTime.of(9, 0)) }
    var urgent by remember(initial?.id) { mutableStateOf(initial?.urgent ?: false) }
    var repeatPreset by remember(initial?.id) { mutableStateOf(initial?.repeatRule?.preset ?: RepeatPreset.Never) }
    var earlyMinutes by remember(initial?.id) { mutableStateOf(initial?.earlyReminderMinutes) }
    val accentBlue = NewReminderPalette.accentBlue()
    val hasDateChanges = dateEnabled != (initial?.dateEnabled ?: true) ||
        selectedDate != (initialZoned?.toLocalDate() ?: LocalDate.now()) ||
        timeEnabled != (initial?.timeEnabled ?: false) ||
        selectedTime != (initialZoned?.toLocalTime() ?: LocalTime.of(9, 0)) ||
        urgent != (initial?.urgent ?: false) ||
        repeatPreset != (initial?.repeatRule?.preset ?: RepeatPreset.Never) ||
        earlyMinutes != initial?.earlyReminderMinutes
    ListEditorSheet(
        title = stringResource(R.string.copy_selection_toolbar_overlay_date_time),
        onCancel = onCancel,
        hasChanges = hasDateChanges,
        onSave = {
            val dueMillis = if (dateEnabled) {
                val zdt = if (timeEnabled) {
                    selectedDate.atTime(selectedTime).atZone(ZoneId.systemDefault())
                } else {
                    selectedDate.atStartOfDay(ZoneId.systemDefault())
                }
                zdt.toInstant().toEpochMilli()
            } else null
            onSave(dateEnabled, timeEnabled, dueMillis, urgent, repeatPreset, earlyMinutes)
        },
    ) {
        Text(
            text = stringResource(R.string.copy_selection_toolbar_overlay_date_time),
            color = colors.secondaryContent,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 16.dp),
        )
        GlasmioGroupedList {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = dateEnabled, interactionSource = null, indication = null) {
                        isCalendarExpanded = !isCalendarExpanded
                        isTimePickerExpanded = false
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReminderCalendarIcon(tint = colors.secondaryContent, size = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.copy_selection_toolbar_overlay_date), color = colors.content, fontSize = 17.sp)
                    if (dateEnabled) {
                        Text(selectedDate.toString(), color = accentBlue, fontSize = 13.sp)
                    }
                }
                GlasmioSwitch(
                    checked = dateEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            dateEnabled = true
                            isCalendarExpanded = true
                            isTimePickerExpanded = false
                        } else {
                            dateEnabled = false
                            isCalendarExpanded = false
                            timeEnabled = false
                            isTimePickerExpanded = false
                            urgent = false
                            repeatPreset = RepeatPreset.Never
                            earlyMinutes = null
                        }
                    },
                )
            }
            androidx.compose.animation.AnimatedVisibility(visible = dateEnabled && isCalendarExpanded) {
                ReminderCalendarGrid(
                    selectedDate = selectedDate,
                    onSelectDate = { selectedDate = it },
                )
            }
            Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(0.5.dp).background(colors.separator))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = timeEnabled, interactionSource = null, indication = null) {
                        isTimePickerExpanded = !isTimePickerExpanded
                        isCalendarExpanded = false
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReminderClockIcon(tint = colors.secondaryContent, size = 20.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.copy_selection_toolbar_overlay_time), color = colors.content, fontSize = 17.sp, modifier = Modifier.weight(1f))
                GlasmioSwitch(
                    checked = timeEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            dateEnabled = true
                            timeEnabled = true
                            isTimePickerExpanded = true
                            isCalendarExpanded = false
                        } else {
                            timeEnabled = false
                            isTimePickerExpanded = false
                            urgent = false
                        }
                    },
                )
            }
            androidx.compose.animation.AnimatedVisibility(visible = timeEnabled && isTimePickerExpanded) {
                IosTimeWheelPicker(
                    time = selectedTime,
                    onTimeChange = { selectedTime = it },
                )
            }
            Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(0.5.dp).background(colors.separator))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReminderUrgentAlarmIcon(tint = colors.secondaryContent, size = 20.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.copy_selection_toolbar_overlay_urgent), color = colors.content, fontSize = 17.sp, modifier = Modifier.weight(1f))
                GlasmioSwitch(
                    checked = urgent,
                    onCheckedChange = { enabled ->
                        urgent = enabled
                        if (enabled) {
                            val wasDateEnabled = dateEnabled
                            val wasUntimed = !dateEnabled || !timeEnabled
                            dateEnabled = true
                            timeEnabled = true
                            if (wasUntimed) {
                                val nextMs = nextWholeHourOnDay(if (wasDateEnabled) selectedDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() else null, java.time.ZoneId.systemDefault())
                                val nextZ = java.time.Instant.ofEpochMilli(nextMs).atZone(java.time.ZoneId.systemDefault())
                                selectedDate = nextZ.toLocalDate()
                                selectedTime = nextZ.toLocalTime()
                            }
                        }
                    },
                )
            }
        }
        Text(
            text = stringResource(R.string.copy_selection_toolbar_overlay_mark_this_reminder_as_urgent_to_set_an_alarm),
            color = colors.secondaryContent,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        val repeatOptions = listOf(
            RepeatPreset.Never,
            RepeatPreset.Daily,
            RepeatPreset.Weekdays,
            RepeatPreset.Weekly,
            RepeatPreset.Monthly,
            RepeatPreset.Yearly,
        )
        val earlyOptions: List<Int?> = listOf(null, 5, 15, 30, 60)
        androidx.compose.animation.AnimatedVisibility(visible = dateEnabled) {
            GlasmioGroupedList {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderRepeatIcon(tint = colors.secondaryContent, size = 18.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.copy_selection_toolbar_overlay_repeat), color = colors.content, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    GlasmioPopUpButton(
                        selected = repeatPreset,
                        items = repeatOptions,
                        onSelected = { repeatPreset = it },
                        tint = colors.secondaryContent,
                        label = { preset ->
                            when (preset) {
                                RepeatPreset.Never -> androidx.compose.ui.res.stringResource(R.string.repeat_never)
                                RepeatPreset.Hourly -> stringResource(R.string.copy_selection_toolbar_overlay_hourly)
                                RepeatPreset.Daily -> stringResource(R.string.copy_selection_toolbar_overlay_daily)
                                RepeatPreset.Weekdays -> stringResource(R.string.copy_selection_toolbar_overlay_weekdays)
                                RepeatPreset.Weekends -> stringResource(R.string.copy_selection_toolbar_overlay_weekends)
                                RepeatPreset.Weekly -> stringResource(R.string.copy_selection_toolbar_overlay_weekly)
                                RepeatPreset.Biweekly -> stringResource(R.string.copy_selection_toolbar_overlay_biweekly)
                                RepeatPreset.Monthly -> stringResource(R.string.copy_selection_toolbar_overlay_monthly)
                                RepeatPreset.Every3Months -> stringResource(R.string.copy_selection_toolbar_overlay_every_3_months)
                                RepeatPreset.Every6Months -> stringResource(R.string.copy_selection_toolbar_overlay_every_6_months)
                                RepeatPreset.Yearly -> stringResource(R.string.copy_selection_toolbar_overlay_yearly)
                                RepeatPreset.Custom -> stringResource(R.string.copy_selection_toolbar_overlay_custom)
                            }
                        },
                    )
                }
                Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(0.5.dp).background(colors.separator))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SfIcon("bell", null, tint = colors.secondaryContent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.copy_selection_toolbar_overlay_early_reminder), color = colors.content, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    GlasmioPopUpButton(
                        selected = earlyMinutes,
                        items = earlyOptions,
                        onSelected = { earlyMinutes = it },
                        tint = colors.secondaryContent,
                        label = { mins ->
                            when (mins) {
                                null -> stringResource(R.string.copy_selection_toolbar_overlay_none)
                                5 -> stringResource(R.string.copy_selection_toolbar_overlay_5_minutes_before)
                                15 -> stringResource(R.string.copy_selection_toolbar_overlay_15_minutes_before)
                                30 -> stringResource(R.string.copy_selection_toolbar_overlay_30_minutes_before)
                                60 -> stringResource(R.string.copy_selection_toolbar_overlay_1_hour_before)
                                else -> androidx.compose.ui.res.stringResource(R.string.copy_selection_toolbar_overlay_min_before, "${mins}")
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionCalendarClockIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val bgTint = if (LocalGlassColors.current.isDark) Color(0xFF1C1C1E) else Color.White
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.08f
        // Calendar body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.14f),
            size = Size(w * 0.72f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = stroke),
        )
        // Filled header bar
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.14f),
            size = Size(w * 0.72f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
        )
        // Grid dots
        val dotR = w * 0.036f
        val cols = listOf(0.24f, 0.39f, 0.54f, 0.68f)
        val rows = listOf(0.49f, 0.62f, 0.74f)
        for (ry in rows) {
            for (cx in cols) {
                if (ry > 0.65f && cx > 0.50f) continue
                drawCircle(tint, radius = dotR, center = Offset(w * cx, h * ry))
            }
        }
        // Bottom-right clock badge
        val badgeCenter = Offset(w * 0.74f, h * 0.74f)
        val badgeR = w * 0.23f
        drawCircle(tint, radius = badgeR, center = badgeCenter)
        drawLine(bgTint, badgeCenter, Offset(badgeCenter.x, badgeCenter.y - badgeR * 0.55f), strokeWidth = stroke * 0.9f, cap = StrokeCap.Round)
        drawLine(bgTint, badgeCenter, Offset(badgeCenter.x + badgeR * 0.45f, badgeCenter.y + badgeR * 0.2f), strokeWidth = stroke * 0.9f, cap = StrokeCap.Round)
    }
}

@Composable
private fun SelectionMoveSectionIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        // Top thick bar (section header)
        drawLine(tint, Offset(w * 0.10f, h * 0.22f), Offset(w * 0.90f, h * 0.22f), strokeWidth = stroke * 1.4f, cap = StrokeCap.Round)
        // Left small right-pointing triangle
        val tri = Path().apply {
            moveTo(w * 0.10f, h * 0.40f)
            lineTo(w * 0.26f, h * 0.50f)
            lineTo(w * 0.10f, h * 0.60f)
            close()
        }
        drawPath(tri, color = tint)
        // Row 1: filled dot + line
        drawCircle(tint, radius = w * 0.065f, center = Offset(w * 0.38f, h * 0.48f))
        drawLine(tint, Offset(w * 0.52f, h * 0.48f), Offset(w * 0.88f, h * 0.48f), strokeWidth = stroke, cap = StrokeCap.Round)
        // Row 2: hollow circle + line
        drawCircle(tint, radius = w * 0.065f, center = Offset(w * 0.38f, h * 0.74f), style = Stroke(width = stroke * 0.85f))
        drawLine(tint, Offset(w * 0.52f, h * 0.74f), Offset(w * 0.88f, h * 0.74f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
private fun SelectionMarkCompletedIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.42f
        drawCircle(tint, radius = r, style = Stroke(width = size.minDimension * 0.09f))
        drawCircle(tint, radius = r * 0.64f)
    }
}
