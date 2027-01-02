package com.moss.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.moss.calendar.CalendarLocaleFormatter
import com.moss.calendar.R
import androidx.compose.ui.unit.sp
import com.moss.calendar.data.CalendarInviteItem
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.data.CalendarSectionGroup
import com.moss.calendar.data.CalendarSource
import com.moss.calendar.data.InviteStatus
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import java.time.format.DateTimeFormatter
import java.util.UUID

private val InviteTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun CalendarsDrawerSheet(
    visible: Boolean,
    repository: CalendarRepository,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editingCalendar by remember { mutableStateOf<CalendarSource?>(null) }
    var isCreatingNewCalendar by remember { mutableStateOf(false) }

    val addMenuAnchor = rememberGlasmioMenuAnchorState()
    var addMenuExpanded by remember { mutableStateOf(false) }

    val scroll = rememberScrollState()
    val blurProgress = sheetScrollBlurProgress(scroll)

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true),
        title = stringResource(R.string.calendars_title),
        showGrabber = false,
        topBarBlurProgress = blurProgress,
        topBar = {
            GlasmioSheetTopToolbar(
                title = stringResource(R.string.calendars_title),
                navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismiss) {
                        SfIcon(
                            systemName = "xmark",
                            contentDescription = stringResource(R.string.action_close),
                            size = 22.dp,
                            tint = GlasmioTheme.colors.content,
                        )
                    }
                },
                actions = {
                    GlasmioSheetToolbarButton(
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        },
                    ) {
                        SfIcon(
                            systemName = "gearshape",
                            contentDescription = stringResource(R.string.action_settings),
                            size = 23.dp,
                            tint = GlasmioTheme.colors.content,
                        )
                    }
                },
            )
        },
    ) {
        val colors = GlasmioTheme.colors
        val contentPadding = LocalGlasmioSheetContentPadding.current
        val topPad = contentPadding.calculateTopPadding()
        val bottomPad = contentPadding.calculateBottomPadding()

        val iCloudCalendars = repository.calendars.filter { it.group == CalendarSectionGroup.ICLOUD }
        val otherCalendars = repository.calendars.filter { it.group == CalendarSectionGroup.OTHER }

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
                    .padding(top = topPad + 8.dp, bottom = bottomPad + 88.dp)
                    .padding(horizontal = 16.dp),
            ) {
                if (iCloudCalendars.isNotEmpty()) {
                    GlasmioSectionTitle(CalendarSectionGroup.ICLOUD.localizedTitle())
                    GlasmioGroupedList {
                        iCloudCalendars.forEachIndexed { index, cal ->
                            CalendarSourceRow(
                                calendar = cal,
                                showTopSeparator = index > 0,
                                onToggleVisibility = { repository.toggleCalendarVisibility(cal.id) },
                                onEditClick = {
                                    isCreatingNewCalendar = false
                                    editingCalendar = cal
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }

                if (otherCalendars.isNotEmpty()) {
                    GlasmioSectionTitle(CalendarSectionGroup.OTHER.localizedTitle())
                    GlasmioGroupedList {
                        otherCalendars.forEachIndexed { index, cal ->
                            CalendarSourceRow(
                                calendar = cal,
                                showTopSeparator = index > 0,
                                onToggleVisibility = { repository.toggleCalendarVisibility(cal.id) },
                                onEditClick = {
                                    isCreatingNewCalendar = false
                                    editingCalendar = cal
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }

                GlasmioSectionTitle(stringResource(R.string.display_options))
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = stringResource(R.string.show_declined_events),
                        showTopSeparator = false,
                        showDisclosure = false,
                        trailing = {
                            GlasmioSwitch(
                                checked = repository.showDeclinedEvents,
                                onCheckedChange = { repository.showDeclinedEvents = it },
                            )
                        },
                        onClick = { repository.showDeclinedEvents = !repository.showDeclinedEvents },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.show_completed_reminders),
                        showTopSeparator = true,
                        showDisclosure = false,
                        trailing = {
                            GlasmioSwitch(
                                checked = repository.showCompletedReminders,
                                onCheckedChange = { repository.showCompletedReminders = it },
                            )
                        },
                        onClick = { repository.showCompletedReminders = !repository.showCompletedReminders },
                    )
                }
            }

            // 底部“添加日历”液态玻璃按钮 + 液态变形展开菜单
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = bottomPad + 16.dp),
            ) {
                GlasmioButton(
                    onClick = { addMenuExpanded = true },
                    style = GlassSurfaceStyle.Navigation,
                    modifier = Modifier.glasmioMenuAnchor(
                        addMenuAnchor,
                        onOpenMenu = { addMenuExpanded = true },
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.add_calendar),
                        color = GlasmioTheme.colors.content,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                GlasmioMenu(
                    expanded = addMenuExpanded,
                    onExpandedChange = { addMenuExpanded = it },
                    itemCount = 3,
                    menuAnchorState = addMenuAnchor,
                    externalAnchorBounds = addMenuAnchor.bounds,
                    morphFromAnchor = true,
                    anchor = {},
                ) { childBackdrop, close ->
                    GlasmioMenuItem(
                        title = stringResource(R.string.add_holiday_calendar),
                        systemName = "calendar",
                        backdrop = childBackdrop,
                        onClick = {
                            close()
                            isCreatingNewCalendar = true
                            editingCalendar = CalendarSource(
                                id = "holiday-${UUID.randomUUID()}",
                                name = "中国大陆节假日",
                                color = CalendarPalette.Red,
                                group = CalendarSectionGroup.OTHER,
                                isVisible = true,
                                isSubscribed = true,
                                isReadOnly = true,
                                subtitle = "已订阅",
                                subscriptionUrl = "https://calendars.icloud.com/holidays/cn_zh.ics",
                                eventAlertsEnabled = false,
                            )
                        },
                    )
                    GlasmioMenuItem(
                        title = stringResource(R.string.add_subscription_calendar),
                        systemName = "link",
                        backdrop = childBackdrop,
                        onClick = {
                            close()
                            isCreatingNewCalendar = true
                            editingCalendar = CalendarSource(
                                id = "sub-${UUID.randomUUID()}",
                                name = "新订阅日历",
                                color = CalendarPalette.Blue,
                                group = CalendarSectionGroup.OTHER,
                                isVisible = true,
                                isSubscribed = true,
                                isReadOnly = true,
                                subtitle = "已订阅",
                                subscriptionUrl = "https://",
                                eventAlertsEnabled = true,
                            )
                        },
                    )
                    GlasmioMenuItem(
                        title = stringResource(R.string.add_calendar),
                        systemName = "calendar.badge.plus",
                        backdrop = childBackdrop,
                        onClick = {
                            close()
                            isCreatingNewCalendar = true
                            editingCalendar = CalendarSource(
                                id = "cal-${UUID.randomUUID()}",
                                name = "新日历",
                                color = CalendarPalette.Blue,
                                group = CalendarSectionGroup.ICLOUD,
                                isVisible = true,
                                isSubscribed = false,
                                isReadOnly = false,
                                eventAlertsEnabled = true,
                            )
                        },
                    )
                }
            }
        }
    }

    EditCalendarSheet(
        calendar = editingCalendar,
        onDismiss = {
            editingCalendar = null
            isCreatingNewCalendar = false
        },
        onSave = { updated ->
            if (isCreatingNewCalendar) {
                repository.addCalendar(updated)
            } else {
                repository.updateCalendar(updated)
            }
            editingCalendar = null
            isCreatingNewCalendar = false
        },
        onDelete = if (!isCreatingNewCalendar && editingCalendar != null) {
            { id ->
                repository.deleteCalendar(id)
                editingCalendar = null
                isCreatingNewCalendar = false
            }
        } else {
            null
        },
    )
}

@Composable
private fun CalendarSourceRow(
    calendar: CalendarSource,
    showTopSeparator: Boolean,
    onToggleVisibility: () -> Unit,
    onEditClick: () -> Unit,
) {
    val resolvedSubtitle = calendar.subtitle.orEmpty().ifBlank {
        when {
            calendar.isSubscribed -> stringResource(R.string.subscribed)
            calendar.isRemindersCalendar -> stringResource(R.string.reminders_title)
            else -> ""
        }
    }

    GlasmioListRow(
        title = calendar.name,
        subtitle = resolvedSubtitle.ifEmpty { null },
        showTopSeparator = showTopSeparator,
        showDisclosure = false,
        onClick = onToggleVisibility,
        leading = {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (calendar.isVisible) calendar.color else Color.Transparent)
                    .border(2.dp, calendar.color, CircleShape)
                    .clickable(onClick = onToggleVisibility),
                contentAlignment = Alignment.Center,
            ) {
                if (calendar.isVisible) {
                    SfIcon("checkmark", "已显示", size = 14.dp, tint = Color.White)
                }
            }
        },
        trailing = {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEditClick),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(
                    systemName = "info.circle",
                    contentDescription = "编辑日历",
                    size = 24.dp,
                    tint = CalendarPalette.Red,
                )
            }
        },
    )
}

@Composable
fun EditCalendarSheet(
    calendar: CalendarSource?,
    onDismiss: () -> Unit,
    onSave: (CalendarSource) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    val sheetTitle = stringResource(if (calendar?.isSubscribed == true) R.string.calendar_edit_subscribed else R.string.calendar_edit)
    var nameText by remember(calendar?.id) { mutableStateOf(calendar?.name ?: "") }
    var subscriptionUrlText by remember(calendar?.id) { mutableStateOf(calendar?.subscriptionUrl ?: "") }
    var selectedColorPair by remember(calendar?.id) {
        val match = CalendarPalette.CalendarColorChoices.firstOrNull { it.second == calendar?.color }
            ?: CalendarPalette.CalendarColorChoices.first()
        mutableStateOf(match)
    }
    var eventAlertsEnabled by remember(calendar?.id) {
        mutableStateOf(calendar?.eventAlertsEnabled ?: true)
    }
    var discardMenuExpanded by remember(calendar?.id) { mutableStateOf(false) }

    val hasChanges = calendar != null && (
        nameText.trim() != calendar.name ||
            selectedColorPair.second != calendar.color ||
            subscriptionUrlText.trim() != (calendar.subscriptionUrl ?: "") ||
            eventAlertsEnabled != calendar.eventAlertsEnabled
        )

    val scroll = rememberScrollState()
    val blurProgress = sheetScrollBlurProgress(scroll)

    GlasmioBottomSheet(
        visible = calendar != null,
        onDismissRequest = onDismiss,
        onDismissAttempt = if (hasChanges) ({ discardMenuExpanded = true }) else null,
        sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true),
        title = sheetTitle,
        showGrabber = false,
        topBarBlurProgress = blurProgress,
        topBar = {
            GlasmioSheetTopToolbar(
                title = sheetTitle,
                navigation = {
                    CalendarDiscardCloseButton(
                        hasChanges = hasChanges,
                        expanded = discardMenuExpanded,
                        onExpandedChange = { discardMenuExpanded = it },
                        onConfirmDiscard = onDismiss,
                    )
                },
                actions = {
                    CalendarConfirmCheckButton(
                        onClick = {
                            val current = calendar ?: return@CalendarConfirmCheckButton
                            onSave(
                                current.copy(
                                    name = nameText.trim().ifEmpty { current.name },
                                    color = selectedColorPair.second,
                                    subscriptionUrl = subscriptionUrlText.trim().ifEmpty { null },
                                    eventAlertsEnabled = eventAlertsEnabled,
                                ),
                            )
                        },
                        enabled = nameText.isNotBlank(),
                        size = 42.dp,
                        contentDescription = stringResource(R.string.action_save),
                    )
                },
            )
        },
    ) {
        val colors = GlasmioTheme.colors
        val contentPadding = LocalGlasmioSheetContentPadding.current
        val topPad = contentPadding.calculateTopPadding()
        val bottomPad = contentPadding.calculateBottomPadding()

        if (calendar != null) {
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
                    .imePadding()
                    .padding(top = topPad + 12.dp, bottom = bottomPad + 24.dp)
                    .padding(horizontal = 16.dp),
            ) {
                GlasmioSectionTitle(stringResource(R.string.calendar_name))
                GlasmioGroupedList {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (nameText.isEmpty()) {
                                Text(stringResource(R.string.calendar_name), color = colors.secondaryContent, fontSize = 16.sp)
                            }
                            BasicTextField(
                                value = nameText,
                                onValueChange = { nameText = it },
                                singleLine = true,
                                textStyle = TextStyle(color = colors.content, fontSize = 16.sp),
                                cursorBrush = SolidColor(CalendarPalette.Red),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (calendar.isSubscribed) {
                        GlasmioListRow(
                            title = stringResource(R.string.subscription_url),
                            showTopSeparator = true,
                            showDisclosure = false,
                            trailing = {
                                Box(modifier = Modifier.width(190.dp)) {
                                    if (subscriptionUrlText.isEmpty()) {
                                        Text("https://", color = colors.secondaryContent, fontSize = 14.sp)
                                    }
                                    BasicTextField(
                                        value = subscriptionUrlText,
                                        onValueChange = { subscriptionUrlText = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = colors.secondaryContent, fontSize = 14.sp),
                                        cursorBrush = SolidColor(CalendarPalette.Red),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            },
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                GlasmioSectionTitle(stringResource(R.string.calendar_color))
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = stringResource(R.string.calendar_color),
                        showTopSeparator = false,
                        showDisclosure = false,
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(selectedColorPair.second),
                            )
                        },
                        trailing = {
                            GlasmioPopUpButton(
                                selected = selectedColorPair,
                                items = CalendarPalette.CalendarColorChoices,
                                onSelected = { selectedColorPair = it },
                                label = { localizedColorName(it.second, it.first) },
                                tint = colors.secondaryContent,
                            )
                        },
                    )
                }

                Spacer(Modifier.height(20.dp))

                GlasmioSectionTitle(stringResource(R.string.notifications_label))
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = stringResource(R.string.event_alerts),
                        showTopSeparator = false,
                        showDisclosure = false,
                        trailing = {
                            GlasmioSwitch(
                                checked = eventAlertsEnabled,
                                onCheckedChange = { eventAlertsEnabled = it },
                            )
                        },
                        onClick = { eventAlertsEnabled = !eventAlertsEnabled },
                    )
                }
                GlasmioGroupedTableFooter(stringResource(R.string.event_alerts_desc))

                if (onDelete != null && !calendar.isRemindersCalendar) {
                    Spacer(Modifier.height(24.dp))
                    GlasmioGroupedList {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onDelete(calendar.id) }
                                .padding(vertical = 15.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(if (calendar.isSubscribed) R.string.unsubscribe else R.string.delete_calendar),
                                color = CalendarPalette.Red,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InboxSheet(
    visible: Boolean,
    repository: CalendarRepository,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val blurProgress = sheetScrollBlurProgress(scroll)

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true),
        title = stringResource(R.string.inbox_title),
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
                GlasmioSheetToolbarButton(onClick = onDismiss) {
                    SfIcon("xmark", stringResource(R.string.action_close), size = 22.dp, tint = GlasmioTheme.colors.content)
                }
                GlasmioSegmentedControl(
                    items = listOf(0 to stringResource(R.string.inbox_new), 1 to stringResource(R.string.inbox_replied)),
                    selected = selectedTab,
                    onSelected = { selectedTab = it },
                    modifier = Modifier.width(184.dp),
                )
                Spacer(Modifier.size(44.dp))
            }
        },
    ) {
        val colors = GlasmioTheme.colors
        val contentPadding = LocalGlasmioSheetContentPadding.current
        val topPad = contentPadding.calculateTopPadding()
        val bottomPad = contentPadding.calculateBottomPadding()

        val filteredInvites = remember(repository.invites.toList(), selectedTab) {
            if (selectedTab == 0) {
                repository.invites.filter { it.status == InviteStatus.NEW }
            } else {
                repository.invites.filter { it.status != InviteStatus.NEW }
            }
        }

        if (filteredInvites.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topPad, bottom = bottomPad),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(if (selectedTab == 0) R.string.inbox_no_invitations else R.string.no_events),
                    color = colors.secondaryContent,
                    fontSize = 17.sp,
                )
            }
        } else {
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
                    .padding(top = topPad + 12.dp, bottom = bottomPad + 24.dp)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                filteredInvites.forEach { invite ->
                    InviteCard(
                        invite = invite,
                        onRespond = { newStatus ->
                            repository.respondToInvite(invite, newStatus)
                        },
                        onDismiss = {
                            repository.dismissInvite(invite)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun InviteCard(
    invite: CalendarInviteItem,
    onRespond: (InviteStatus) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    GlasmioGroupedList {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = invite.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.invite_organizer, invite.organizer),
                fontSize = 13.sp,
                color = colors.secondaryContent,
            )
            Text(
                text = "${CalendarLocaleFormatter.formatDateMedium(invite.date)} " +
                    "${invite.startTime.format(InviteTimeFormatter)} - ${invite.endTime.format(InviteTimeFormatter)}",
                fontSize = 13.sp,
                color = colors.secondaryContent,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlasmioButton(
                    onClick = { onRespond(InviteStatus.ACCEPTED) },
                    style = GlassSurfaceStyle.Navigation,
                ) {
                    Text(stringResource(R.string.invite_accept), color = CalendarPalette.Green, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                GlasmioButton(
                    onClick = { onRespond(InviteStatus.MAYBE) },
                    style = GlassSurfaceStyle.Navigation,
                ) {
                    Text(stringResource(R.string.invite_maybe), color = colors.content, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                GlasmioButton(
                    onClick = { onRespond(InviteStatus.DECLINED) },
                    style = GlassSurfaceStyle.Navigation,
                ) {
                    Text(stringResource(R.string.invite_decline), color = CalendarPalette.Red, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                GlasmioButton(
                    onClick = onDismiss,
                    style = GlassSurfaceStyle.Navigation,
                ) {
                    Text("忽略", color = colors.secondaryContent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
