package com.moss.calendar.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.moss.calendar.CalendarLocaleFormatter
import com.moss.calendar.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.calendar.data.AlertOption
import com.moss.calendar.data.CalendarEventItem
import com.moss.calendar.data.CalendarReminderItem
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.data.RepeatOption
import com.moss.calendar.data.TravelTimeOption
import com.moss.calendar.sync.CalendarAlarmScheduler
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSheetButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val DetailCardShape = ContinuousRoundedRectangle(22.dp)
private val NoticeCardShape = ContinuousRoundedRectangle(18.dp)
private val TimelineEventShape = Capsule()
private val DetailTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun EventDetailSheet(
    event: CalendarEventItem?,
    repository: CalendarRepository,
    onDismiss: () -> Unit,
    onEdit: (CalendarEventItem) -> Unit,
) {
    val context = LocalContext.current
    var localEvent by remember(event?.id, event) { mutableStateOf(event) }
    val activeEvent = localEvent
    val calendar = activeEvent?.let { repository.calendarById(it.calendarId) }
    val isReadOnly = calendar?.isReadOnly == true
    val accentColor = calendar?.color ?: CalendarPalette.Blue

    val scroll = rememberScrollState()
    val blurProgress = sheetScrollBlurProgress(scroll)

    GlasmioBottomSheet(
        visible = activeEvent != null,
        onDismissRequest = onDismiss,
        sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true),
        title = stringResource(R.string.event_detail),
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
                if (activeEvent != null && !isReadOnly) {
                    GlasmioSheetButton(
                        onClick = { onEdit(activeEvent) },
                        modifier = Modifier.height(44.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_edit),
                            color = GlasmioTheme.colors.content,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                } else {
                    Spacer(Modifier.size(44.dp))
                }
            }
        },
    ) {
        if (activeEvent == null) return@GlasmioBottomSheet
        val colors = GlasmioTheme.colors
        val contentPadding = LocalGlasmioSheetContentPadding.current
        val topPad = contentPadding.calculateTopPadding()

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
                .padding(
                    top = topPad + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            EventHeaderSection(event = activeEvent, accentColor = accentColor)

            if (!activeEvent.allDay && !isReadOnly) {
                EventMiniTimelineCard(event = activeEvent, accentColor = accentColor)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlasmioSectionTitle(stringResource(R.string.field_options))
                GlasmioGroupedList {
                    if (isReadOnly) {
                        GlasmioListRow(
                            title = stringResource(R.string.field_calendar),
                            showTopSeparator = false,
                            showDisclosure = false,
                            trailing = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(accentColor),
                                    )
                                    Text(
                                        text = calendar?.name ?: "订阅日历",
                                        color = colors.secondaryContent,
                                        fontSize = 16.sp,
                                    )
                                }
                            },
                        )
                    } else {
                        val editableCalendars = repository.calendars.filter { !it.isReadOnly && !it.isRemindersCalendar }
                        val currentCal = calendar ?: editableCalendars.firstOrNull()
                        if (currentCal != null && editableCalendars.isNotEmpty()) {
                            GlasmioListRow(
                                title = stringResource(R.string.field_calendar),
                                showTopSeparator = false,
                                showDisclosure = false,
                                leading = {
                                    Box(
                                        modifier = Modifier
                                            .size(13.dp)
                                            .clip(CircleShape)
                                            .background(accentColor),
                                    )
                                },
                                trailing = {
                                    GlasmioPopUpButton(
                                        selected = currentCal,
                                        items = editableCalendars,
                                        onSelected = { chosen ->
                                            val updated = activeEvent.copy(calendarId = chosen.id)
                                            localEvent = updated
                                            repository.updateEvent(updated)
                                        },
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
                                    selected = activeEvent.alert,
                                    items = AlertOption.entries,
                                    onSelected = { chosen ->
                                        val updated = activeEvent.copy(alert = chosen)
                                        localEvent = updated
                                        repository.updateEvent(updated)
                                        CalendarAlarmScheduler.scheduleEventAlarm(context, updated)
                                    },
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
                                    selected = activeEvent.travelTime,
                                    items = TravelTimeOption.entries,
                                    onSelected = { chosen ->
                                        val updated = activeEvent.copy(travelTime = chosen)
                                        localEvent = updated
                                        repository.updateEvent(updated)
                                    },
                                    label = { it.localizedLabel() },
                                    tint = colors.secondaryContent,
                                )
                            },
                        )
                    }
                }
            }

            if (activeEvent.location.isNotBlank() || activeEvent.url.isNotBlank() || activeEvent.notes.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlasmioSectionTitle(stringResource(R.string.field_details))
                    GlasmioGroupedList {
                        var first = true
                        if (activeEvent.location.isNotBlank()) {
                            GlasmioListRow(
                                title = stringResource(R.string.field_location),
                                subtitle = activeEvent.location,
                                showTopSeparator = !first,
                                showDisclosure = false,
                                leading = { SfIcon("location", "地点", size = 20.dp, tint = colors.secondaryContent) },
                            )
                            first = false
                        }
                        if (activeEvent.url.isNotBlank()) {
                            GlasmioListRow(
                                title = "URL",
                                subtitle = activeEvent.url,
                                showTopSeparator = !first,
                                showDisclosure = false,
                                leading = { SfIcon("link", "URL", size = 20.dp, tint = CalendarPalette.Blue) },
                            )
                            first = false
                        }
                        if (activeEvent.notes.isNotBlank()) {
                            GlasmioListRow(
                                title = stringResource(R.string.field_notes),
                                subtitle = activeEvent.notes,
                                showTopSeparator = !first,
                                showDisclosure = false,
                            )
                        }
                    }
                }
            }

            if (!isReadOnly) {
                GlasmioGroupedList {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                CalendarAlarmScheduler.cancelAlarm(context, "ev_${activeEvent.id}")
                                repository.deleteEvent(activeEvent.id)
                                onDismiss()
                            }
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
    }
}

@Composable
fun ReminderDetailSheet(
    reminder: CalendarReminderItem?,
    repository: CalendarRepository,
    onDismiss: () -> Unit,
    onEdit: (CalendarReminderItem) -> Unit,
) {
    val context = LocalContext.current
    var localReminder by remember(reminder?.id, reminder) { mutableStateOf(reminder) }
    val activeReminder = localReminder
    val scroll = rememberScrollState()
    val blurProgress = sheetScrollBlurProgress(scroll)

    GlasmioBottomSheet(
        visible = activeReminder != null,
        onDismissRequest = onDismiss,
        sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true),
        title = stringResource(R.string.reminders_title),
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
                if (activeReminder != null && !activeReminder.isFutureRecurringInstance) {
                    GlasmioSheetButton(
                        onClick = { onEdit(activeReminder) },
                        modifier = Modifier.height(44.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_edit),
                            color = GlasmioTheme.colors.content,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                } else {
                    Spacer(Modifier.size(44.dp))
                }
            }
        },
    ) {
        if (activeReminder == null) return@GlasmioBottomSheet
        val colors = GlasmioTheme.colors
        val contentPadding = LocalGlasmioSheetContentPadding.current
        val topPad = contentPadding.calculateTopPadding()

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
                .padding(
                    top = topPad + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val remView = androidx.compose.ui.platform.LocalView.current
                val remFill by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (activeReminder.isCompleted) 1f else 0f,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.68f, stiffness = 460f),
                    label = "detailRemFill",
                )
                val remRing by androidx.compose.animation.animateColorAsState(
                    targetValue = if (activeReminder.isCompleted) CalendarPalette.Blue else colors.secondaryContent,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 440f),
                    label = "detailRemRing",
                )
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .border(
                            width = 2.dp,
                            color = remRing,
                            shape = CircleShape,
                        )
                        .clickable {
                            val updated = activeReminder.copy(isCompleted = !activeReminder.isCompleted)
                            remView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            localReminder = updated
                            repository.toggleReminderCompleted(activeReminder.id)
                            if (updated.isCompleted) {
                                CalendarAlarmScheduler.cancelAlarm(context, "rem_${updated.id}")
                            } else {
                                CalendarAlarmScheduler.scheduleReminderAlarm(context, updated)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (remFill > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val s = remFill.coerceAtLeast(0f)
                                    scaleX = s
                                    scaleY = s
                                    alpha = remFill.coerceIn(0f, 1f)
                                }
                                .clip(CircleShape)
                                .background(CalendarPalette.Blue),
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon("checkmark", stringResource(R.string.completed), size = 15.dp, tint = Color.White)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = activeReminder.title,
                        color = colors.content,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (activeReminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    )
                    Text(
                        text = CalendarLocaleFormatter.formatDateWithWeekday(activeReminder.date) +
                            if (activeReminder.hasTime && activeReminder.time != null) {
                                " · ${activeReminder.time.format(DetailTimeFormatter)}"
                            } else {
                                ""
                            },
                        color = colors.secondaryContent,
                        fontSize = 15.sp,
                    )
                    if (activeReminder.repeat != RepeatOption.NEVER) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SfIcon("repeat", "重复", size = 15.dp, tint = colors.secondaryContent)
                            Text(
                                text = activeReminder.repeat.localizedLabel(),
                                color = colors.secondaryContent,
                                fontSize = 14.sp,
                            )
                        }
                    }
                    Text(
                        text = "列表：${activeReminder.listName}",
                        color = colors.secondaryContent,
                        fontSize = 14.sp,
                    )
                }
            }

            if (activeReminder.hasTime && activeReminder.time != null) {
                ReminderMiniTimelineCard(reminder = activeReminder)
            }

            if (activeReminder.notes.isNotBlank() || activeReminder.url.isNotBlank()) {
                GlasmioGroupedList {
                    var first = true
                    if (activeReminder.notes.isNotBlank()) {
                        GlasmioListRow(
                            title = stringResource(R.string.field_notes),
                            subtitle = activeReminder.notes,
                            showTopSeparator = false,
                            showDisclosure = false,
                        )
                        first = false
                    }
                    if (activeReminder.url.isNotBlank()) {
                        GlasmioListRow(
                            title = "URL",
                            subtitle = activeReminder.url,
                            showTopSeparator = !first,
                            showDisclosure = false,
                            leading = { SfIcon("link", "URL", size = 20.dp, tint = CalendarPalette.Blue) },
                        )
                    }
                }
            }

            if (activeReminder.isFutureRecurringInstance) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(NoticeCardShape)
                        .background(colors.elevatedBackground)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "这是将来的重复提醒事项，只能编辑当前提醒事项。",
                        color = colors.secondaryContent,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                    Text(
                        text = "显示当前提醒事项",
                        color = CalendarPalette.Red,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable(onClick = onDismiss),
                    )
                }
            }

            GlasmioGroupedList {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            CalendarAlarmScheduler.cancelAlarm(context, "rem_${activeReminder.id}")
                            repository.deleteReminder(activeReminder.id)
                            onDismiss()
                        }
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
}

@Composable
private fun EventHeaderSection(
    event: CalendarEventItem,
    accentColor: Color,
) {
    val colors = GlasmioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .width(4.dp)
                .height(68.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = event.title,
                color = colors.content,
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = CalendarLocaleFormatter.formatDateWithWeekday(event.date),
                color = colors.secondaryContent,
                fontSize = 15.sp,
            )
            Text(
                text = if (event.allDay) {
                    stringResource(R.string.all_day)
                } else {
                    "${event.startTime.format(DetailTimeFormatter)} – ${event.endTime.format(DetailTimeFormatter)}"
                },
                color = colors.secondaryContent,
                fontSize = 15.sp,
            )
            if (event.repeat != RepeatOption.NEVER) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    SfIcon("repeat", "重复", size = 15.dp, tint = colors.secondaryContent)
                    Text(
                        text = event.repeat.localizedLabel(),
                        color = colors.secondaryContent,
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun EventMiniTimelineCard(
    event: CalendarEventItem,
    accentColor: Color,
) {
    val colors = GlasmioTheme.colors
    val startMinutes = event.startTime.hour * 60 + event.startTime.minute
    val rawEndMinutes = event.endTime.hour * 60 + event.endTime.minute
    val durationMinutes = (if (rawEndMinutes > startMinutes) rawEndMinutes - startMinutes else 60).coerceAtLeast(25)
    val startHourTick = (event.startTime.hour - 1).coerceIn(0, 20)
    val hours = remember(startHourTick) { (0..3).map { startHourTick + it } }
    val rowHeight = 46.dp
    val labelColumnWidth = 62.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DetailCardShape)
            .background(colors.elevatedBackground)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        val totalHeight = rowHeight * hours.size
        val startOffsetMinutes = (startMinutes - startHourTick * 60).coerceIn(0, hours.size * 60 - 20)
        val clampedDuration = durationMinutes.coerceAtMost(hours.size * 60 - startOffsetMinutes)
        val topOffsetDp: Dp = rowHeight * (startOffsetMinutes / 60f)
        val blockHeightDp: Dp = (rowHeight * (clampedDuration / 60f)).coerceAtLeast(34.dp)
        val density = LocalDensity.current

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val rowHeightPx = with(density) { rowHeight.toPx() }
                val lineStartX = with(density) { (labelColumnWidth + 8.dp).toPx() }
                for (i in hours.indices) {
                    val y = i * rowHeightPx + rowHeightPx * 0.22f
                    drawLine(
                        color = colors.separator,
                        start = Offset(lineStartX, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            }

            hours.forEachIndexed { index, hour ->
                Text(
                    text = CalendarLocaleFormatter.formatHourAxisLabel(hour),
                    color = colors.secondaryContent,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .width(labelColumnWidth)
                        .offset(y = rowHeight * index),
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .padding(start = labelColumnWidth + 10.dp)
                    .fillMaxWidth()
                    .offset(y = topOffsetDp + 4.dp)
                    .height(blockHeightDp)
                    .clip(TimelineEventShape)
                    .background(accentColor.copy(alpha = 0.16f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .clip(Capsule())
                            .background(accentColor),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = event.title,
                            color = accentColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (blockHeightDp >= 38.dp) {
                            Text(
                                text = "${event.startTime.format(DetailTimeFormatter)} – ${event.endTime.format(DetailTimeFormatter)}",
                                color = accentColor.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderMiniTimelineCard(reminder: CalendarReminderItem) {
    val colors = GlasmioTheme.colors
    val time = reminder.time ?: LocalTime.of(9, 0)
    val hours = listOf((time.hour - 1).coerceAtLeast(0), time.hour, (time.hour + 1).coerceAtMost(23))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DetailCardShape)
            .background(colors.elevatedBackground)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        hours.forEach { h ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = CalendarLocaleFormatter.formatHourAxisLabel(h),
                    fontSize = 12.sp,
                    color = colors.secondaryContent,
                    modifier = Modifier.width(56.dp),
                )
                if (h == time.hour) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(TimelineEventShape)
                            .background(CalendarPalette.Blue.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "${reminder.title} · ${time.format(DetailTimeFormatter)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = CalendarPalette.Blue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(colors.separator),
                    )
                }
            }
        }
    }
}


