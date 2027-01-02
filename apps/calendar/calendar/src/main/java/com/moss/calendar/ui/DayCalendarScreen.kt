package com.moss.calendar.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.moss.calendar.CalendarLocaleFormatter
import com.moss.calendar.R
import java.util.Locale
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.calendar.data.CalendarDayDisplay
import com.moss.calendar.data.CalendarEventItem
import com.moss.calendar.data.CalendarReminderItem
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.data.LunarCalendarHelper
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val HourHeight: Dp = 60.dp
private val GutterWidth: Dp = 56.dp
private const val MinutesPerDay = 24 * 60
private const val SnapMinutes = 15
private const val MinBlockMinutes = 15

private val WeekRangeAnchor = LocalDate.of(2024, 1, 1)
private const val TotalWeeks = 420 // ~8 years (2024..2031)

internal val CalendarWeekSpring = spring<Float>(
    dampingRatio = 1.0f,
    stiffness = 340f,
)

private val DayNoFontPadding = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

private fun daySoftColor(raw: Color, isDark: Boolean): Color =
    if (raw == CalendarPalette.Blue) {
        if (isDark) CalendarPalette.SkyBlueDark else CalendarPalette.SkyBlue
    } else {
        raw
    }

private fun startOfWeek(date: LocalDate, firstDayOfWeek: DayOfWeek): LocalDate {
    val firstVal = firstDayOfWeek.value % 7
    val curVal = date.dayOfWeek.value % 7
    val delta = (curVal - firstVal + 7) % 7
    return date.minusDays(delta.toLong())
}

private fun weekPageOf(date: LocalDate, firstDayOfWeek: DayOfWeek): Int {
    val baseWeekStart = startOfWeek(WeekRangeAnchor, firstDayOfWeek)
    val targetWeekStart = startOfWeek(date, firstDayOfWeek)
    return ChronoUnit.WEEKS.between(baseWeekStart, targetWeekStart).toInt().coerceIn(0, TotalWeeks - 1)
}

private fun weekStartOfPage(page: Int, firstDayOfWeek: DayOfWeek): LocalDate =
    startOfWeek(WeekRangeAnchor, firstDayOfWeek).plusWeeks(page.toLong())

private fun formatLocalizedTimePill(minuteOfDay: Int): String {
    val clamped = minuteOfDay.coerceIn(0, MinutesPerDay - 1)
    return CalendarLocaleFormatter.formatTimeShort(LocalTime.of(clamped / 60, clamped % 60))
}

private fun snapMinute(raw: Int): Int =
    ((raw.toFloat() / SnapMinutes).roundToInt() * SnapMinutes).coerceIn(0, MinutesPerDay - MinBlockMinutes)

private fun minutesToLocalTime(minutes: Int): LocalTime {
    val clamped = minutes.coerceIn(0, MinutesPerDay - 1)
    return LocalTime.of(clamped / 60, clamped % 60)
}

@Immutable
private sealed interface TimelineEntry {
    val id: String
    val title: String
    val startMin: Int
    val endMin: Int

    data class Event(
        val item: CalendarEventItem,
        val color: Color,
        override val startMin: Int,
        override val endMin: Int,
    ) : TimelineEntry {
        override val id: String = "ev_${item.id}"
        override val title: String = item.title
    }

    data class Reminder(
        val item: CalendarReminderItem,
        override val startMin: Int,
        override val endMin: Int,
    ) : TimelineEntry {
        override val id: String = "rem_${item.id}"
        override val title: String = item.title
    }
}

@Immutable
private data class PackedBlock(
    val entry: TimelineEntry,
    val lane: Int,
    val laneCount: Int,
    val overflowCount: Int = 0,
)

private fun packTimelineBlocks(
    events: List<CalendarEventItem>,
    reminders: List<CalendarReminderItem>,
    colorOf: (String) -> Color,
    maxVisibleLanes: Int,
): List<PackedBlock> {
    val raw = buildList {
        events.filter { !it.allDay }.forEach { ev ->
            val start = ev.startTime.hour * 60 + ev.startTime.minute
            val endRaw = ev.endTime.hour * 60 + ev.endTime.minute
            val end = max(start + MinBlockMinutes, if (endRaw <= start) start + 60 else endRaw)
                .coerceAtMost(MinutesPerDay)
            add(TimelineEntry.Event(ev, colorOf(ev.calendarId), start, end))
        }
        reminders.filter { it.hasTime && it.time != null }.forEach { rem ->
            val t = rem.time!!
            val start = t.hour * 60 + t.minute
            val end = (start + 30).coerceAtMost(MinutesPerDay)
            add(TimelineEntry.Reminder(rem, start, end))
        }
    }.sortedWith(compareBy<TimelineEntry> { it.startMin }.thenByDescending { it.endMin })

    if (raw.isEmpty()) return emptyList()

    // Group overlapping clusters
    val clusters = mutableListOf<MutableList<TimelineEntry>>()
    var currentCluster = mutableListOf<TimelineEntry>()
    var clusterEnd = -1
    for (entry in raw) {
        if (currentCluster.isEmpty() || entry.startMin < clusterEnd) {
            currentCluster.add(entry)
            clusterEnd = max(clusterEnd, entry.endMin)
        } else {
            clusters.add(currentCluster)
            currentCluster = mutableListOf(entry)
            clusterEnd = entry.endMin
        }
    }
    if (currentCluster.isNotEmpty()) clusters.add(currentCluster)

    val result = mutableListOf<PackedBlock>()
    for (cluster in clusters) {
        val laneEnds = mutableListOf<Int>()
        val assigned = mutableListOf<Pair<TimelineEntry, Int>>()
        for (entry in cluster) {
            var chosen = -1
            for (i in laneEnds.indices) {
                if (laneEnds[i] <= entry.startMin) {
                    chosen = i
                    laneEnds[i] = entry.endMin
                    break
                }
            }
            if (chosen == -1) {
                chosen = laneEnds.size
                laneEnds.add(entry.endMin)
            }
            assigned.add(entry to chosen)
        }
        val totalLanes = laneEnds.size
        if (totalLanes <= maxVisibleLanes) {
            assigned.forEach { (entry, lane) ->
                result.add(PackedBlock(entry, lane, totalLanes, 0))
            }
        } else {
            val visible = assigned.filter { it.second < maxVisibleLanes }
            val hiddenCount = assigned.size - visible.size
            visible.forEachIndexed { idx, (entry, lane) ->
                val badge = if (idx == visible.lastIndex) hiddenCount else 0
                result.add(PackedBlock(entry, lane, maxVisibleLanes, badge))
            }
        }
    }
    return result
}

private enum class DragMode { NONE, MOVE, RESIZE_TOP, RESIZE_BOTTOM }

@Composable
fun DayCalendarScreen(
    repository: CalendarRepository,
    selectedDate: LocalDate,
    dayDisplay: CalendarDayDisplay,
    today: LocalDate,
    showLunarCalendar: Boolean,
    firstDayOfWeek: DayOfWeek,
    pageBg: Color,
    onSelectDate: (LocalDate) -> Unit,
    onCreateEventAt: (LocalDate, LocalTime) -> Unit,
    onOpenEventDetail: (CalendarEventItem) -> Unit,
    onOpenReminderDetail: (CalendarReminderItem) -> Unit,
    onTopBlurActiveChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val locale = Locale.getDefault()
    val headers = remember(firstDayOfWeek, locale) { CalendarLocaleFormatter.weekdayNarrowHeaders(firstDayOfWeek) }
    val calColorMap = remember(repository.calendars.toList()) {
        repository.calendars.associate { it.id to it.color }
    }
    val readOnlyIds = remember(repository.calendars.toList()) {
        repository.calendars.filter { it.isReadOnly }.map { it.id }.toSet()
    }

    LaunchedEffect(Unit) { onTopBlurActiveChange(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 58.dp),
    ) {
        // 仅在单日 / 多日模式下显示星期栏与周历条；列表模式直接从顶部吸顶日期分组开始
        if (dayDisplay != CalendarDayDisplay.LIST) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                headers.forEach { (dow, label) ->
                    val isWeekend = dow == DayOfWeek.SUNDAY || dow == DayOfWeek.SATURDAY
                    Text(
                        text = label,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isWeekend) colors.secondaryContent else colors.content,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // 可左右翻页的 7 天周历条（支持单日圆点 ↔ 多日双日胶囊平滑变形）
            DayWeekStripPager(
                selectedDate = selectedDate,
                today = today,
                isMultiDay = dayDisplay == CalendarDayDisplay.MULTI_DAY,
                showLunarCalendar = showLunarCalendar,
                firstDayOfWeek = firstDayOfWeek,
                onSelectDate = onSelectDate,
            )

            HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
        }

        // 三种日视图模式平滑切换：单日 / 多日 / 列表
        AnimatedContent(
            targetState = dayDisplay,
            transitionSpec = {
                fadeIn(tween(200)) togetherWith fadeOut(tween(150))
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            label = "DayDisplayModeTransition",
        ) { mode ->
            when (mode) {
                CalendarDayDisplay.SINGLE_DAY -> {
                    val days = remember(selectedDate) { listOf(selectedDate) }
                    DayTimelinePane(
                        repository = repository,
                        days = days,
                        today = today,
                        showLunarCalendar = showLunarCalendar,
                        calColorMap = calColorMap,
                        readOnlyIds = readOnlyIds,
                        pageBg = pageBg,
                        onCreateEventAt = onCreateEventAt,
                        onOpenEventDetail = onOpenEventDetail,
                        onOpenReminderDetail = onOpenReminderDetail,
                    )
                }

                CalendarDayDisplay.MULTI_DAY -> {
                    val days = remember(selectedDate) { listOf(selectedDate, selectedDate.plusDays(1)) }
                    DayTimelinePane(
                        repository = repository,
                        days = days,
                        today = today,
                        showLunarCalendar = showLunarCalendar,
                        calColorMap = calColorMap,
                        readOnlyIds = readOnlyIds,
                        pageBg = pageBg,
                        onCreateEventAt = onCreateEventAt,
                        onOpenEventDetail = onOpenEventDetail,
                        onOpenReminderDetail = onOpenReminderDetail,
                    )
                }

                CalendarDayDisplay.LIST -> {
                    DayAgendaListPane(
                        repository = repository,
                        selectedDate = selectedDate,
                        today = today,
                        showLunarCalendar = showLunarCalendar,
                        calColorMap = calColorMap,
                        readOnlyIds = readOnlyIds,
                        pageBg = pageBg,
                        onVisibleDateChange = onSelectDate,
                        onOpenEventDetail = onOpenEventDetail,
                        onOpenReminderDetail = onOpenReminderDetail,
                    )
                }
            }
        }
    }
}

@Composable
private fun DayWeekStripPager(
    selectedDate: LocalDate,
    today: LocalDate,
    isMultiDay: Boolean,
    showLunarCalendar: Boolean,
    firstDayOfWeek: DayOfWeek,
    onSelectDate: (LocalDate) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val targetPage = remember(selectedDate, firstDayOfWeek) { weekPageOf(selectedDate, firstDayOfWeek) }
    val pagerState = rememberPagerState(
        initialPage = targetPage,
        pageCount = { TotalWeeks },
    )
    var lastSelectedPage by remember { mutableIntStateOf(targetPage) }

    LaunchedEffect(targetPage) {
        if (targetPage != lastSelectedPage && !pagerState.isScrollInProgress) {
            lastSelectedPage = targetPage
            if (kotlin.math.abs(pagerState.currentPage - targetPage) <= 3) {
                pagerState.animateScrollToPage(targetPage)
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled != lastSelectedPage) {
                    val deltaWeeks = (settled - lastSelectedPage).toLong()
                    lastSelectedPage = settled
                    onSelectDate(selectedDate.plusWeeks(deltaWeeks))
                }
            }
    }

    val rangeProgress by animateFloatAsState(
        targetValue = if (isMultiDay) 1f else 0f,
        animationSpec = CalendarWeekSpring,
        label = "MultiDaySelectionSpan",
    )

    val stripHeight = if (showLunarCalendar) 52.dp else 44.dp
    val pillSize = if (showLunarCalendar) 44.dp else 36.dp

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        modifier = Modifier
            .fillMaxWidth()
            .height(stripHeight),
    ) { page ->
        val weekStart = remember(page, firstDayOfWeek) { weekStartOfPage(page, firstDayOfWeek) }
        val weekDates = remember(weekStart) { (0L until 7L).map { weekStart.plusDays(it) } }
        val selectedCol = weekDates.indexOf(selectedDate)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val cellWidth = maxWidth / 7f

            // 选中高亮：首日正圆圈起，多日模式向右延伸等高灰色胶囊把次日一并包入
            if (selectedCol >= 0) {
                val animatedCol by animateFloatAsState(
                    targetValue = selectedCol.toFloat(),
                    animationSpec = CalendarWeekSpring,
                    label = "SelectedWeekCol",
                )
                val spanExtra = if (selectedCol < 6) rangeProgress else 0f
                val startX = cellWidth * animatedCol + (cellWidth - pillSize) / 2f
                val isSelectedToday = selectedDate == today
                val primaryCircleColor = if (isSelectedToday) CalendarPalette.Red else colors.content
                val multiDaySpanBg = if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)

                if (spanExtra > 0.01f) {
                    Box(
                        modifier = Modifier
                            .offset(x = startX)
                            .width(pillSize + cellWidth * spanExtra)
                            .height(pillSize)
                            .clip(Capsule())
                            .background(multiDaySpanBg),
                    )
                }
                Box(
                    modifier = Modifier
                        .offset(x = startX)
                        .size(pillSize)
                        .clip(CircleShape)
                        .background(primaryCircleColor),
                )
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                weekDates.forEachIndexed { colIdx, date ->
                    val isToday = date == today
                    val isPrimarySelected = date == selectedDate
                    val isWeekend = date.dayOfWeek == DayOfWeek.SUNDAY || date.dayOfWeek == DayOfWeek.SATURDAY
                    val lunar = if (showLunarCalendar) LunarCalendarHelper.shortLunarDay(date) else ""

                    val numColor = when {
                        isPrimarySelected -> if (colors.isDark && !isToday) Color.Black else Color.White
                        isToday -> CalendarPalette.Red
                        isWeekend -> colors.secondaryContent
                        else -> colors.content
                    }
                    val lunarColor = when {
                        isPrimarySelected -> numColor.copy(alpha = 0.88f)
                        isToday -> CalendarPalette.Red
                        else -> colors.secondaryContent
                    }

                    val dayView = androidx.compose.ui.platform.LocalView.current
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(Capsule())
                            .clickable {
                                if (!isPrimarySelected) {
                                    dayView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                }
                                onSelectDate(date)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = date.dayOfMonth.toString(),
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = numColor,
                            style = DayNoFontPadding,
                        )
                        if (showLunarCalendar) {
                            Text(
                                text = lunar,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = lunarColor,
                                maxLines = 1,
                                style = DayNoFontPadding,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayTimelinePane(
    repository: CalendarRepository,
    days: List<LocalDate>,
    today: LocalDate,
    showLunarCalendar: Boolean,
    calColorMap: Map<String, Color>,
    readOnlyIds: Set<String>,
    pageBg: Color,
    onCreateEventAt: (LocalDate, LocalTime) -> Unit,
    onOpenEventDetail: (CalendarEventItem) -> Unit,
    onOpenReminderDetail: (CalendarReminderItem) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val isMultiDay = days.size > 1
    val detailChipBg = if (colors.isDark) CalendarPalette.DetailChipDark else CalendarPalette.DetailChipLight

    Column(modifier = Modifier.fillMaxSize()) {
    // 1. 日期主标题栏（单日居中大标题 / 多日双列对齐标题）
    if (!isMultiDay) {
        val d = days.first()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = CalendarLocaleFormatter.formatDateWithWeekdayDash(d),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (d == today) CalendarPalette.Red else colors.content,
                style = DayNoFontPadding,
            )
            if (showLunarCalendar) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${LunarCalendarHelper.ganZhiYearName(d).take(2)}年${LunarCalendarHelper.fullLunarMonthDay(d)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.secondaryContent,
                    style = DayNoFontPadding,
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(GutterWidth))
            days.forEach { d ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (CalendarLocaleFormatter.isChinese()) "${d.monthValue}月${d.dayOfMonth}日 – ${CalendarLocaleFormatter.formatWeekdayShort(d.dayOfWeek)}" else "${CalendarLocaleFormatter.formatMonthShort(d.monthValue)} ${d.dayOfMonth} – ${CalendarLocaleFormatter.formatWeekdayShort(d.dayOfWeek)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (d == today) CalendarPalette.Red else colors.content,
                        maxLines = 1,
                        style = DayNoFontPadding,
                    )
                    if (showLunarCalendar) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = LunarCalendarHelper.fullLunarMonthDay(d),
                            fontSize = 11.sp,
                            color = colors.secondaryContent,
                            maxLines = 1,
                            style = DayNoFontPadding,
                        )
                    }
                }
            }
        }
    }

    // 2. 粘性“全天”区域（紧贴日期与农历下方，不加分割线）
    val allDayEventsPerDay = days.map { d -> repository.eventsOn(d).filter { it.allDay } }
    val allDayRemindersPerDay = days.map { d -> repository.remindersOn(d).filter { !it.hasTime || it.time == null } }
    val hasAnyAllDay = allDayEventsPerDay.any { it.isNotEmpty() } || allDayRemindersPerDay.any { it.isNotEmpty() }

    if (hasAnyAllDay) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = if (isMultiDay) 96.dp else 112.dp)
                .padding(top = 2.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(GutterWidth - 4.dp)
                    .padding(top = 5.dp, end = 6.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                Text(
                    text = stringResource(R.string.all_day),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.secondaryContent,
                )
            }

            if (!isMultiDay) {
                val evs = allDayEventsPerDay.first()
                val rems = allDayRemindersPerDay.first()
                val combined = buildList<Any> {
                    addAll(evs)
                    addAll(rems)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    combined.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            pair.forEach { item ->
                                AllDayPillItem(
                                    item = item,
                                    calColorMap = calColorMap,
                                    readOnlyIds = readOnlyIds,
                                    detailChipBg = detailChipBg,
                                    onToggleReminder = { repository.toggleReminderCompleted(it) },
                                    onOpenEvent = onOpenEventDetail,
                                    onOpenReminder = onOpenReminderDetail,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    days.indices.forEach { idx ->
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            allDayEventsPerDay[idx].forEach { ev ->
                                AllDayPillItem(
                                    item = ev,
                                    calColorMap = calColorMap,
                                    readOnlyIds = readOnlyIds,
                                    detailChipBg = detailChipBg,
                                    onToggleReminder = { repository.toggleReminderCompleted(it) },
                                    onOpenEvent = onOpenEventDetail,
                                    onOpenReminder = onOpenReminderDetail,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            allDayRemindersPerDay[idx].forEach { rem ->
                                AllDayPillItem(
                                    item = rem,
                                    calColorMap = calColorMap,
                                    readOnlyIds = readOnlyIds,
                                    detailChipBg = detailChipBg,
                                    onToggleReminder = { repository.toggleReminderCompleted(it) },
                                    onOpenEvent = onOpenEventDetail,
                                    onOpenReminder = onOpenReminderDetail,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    HorizontalDivider(thickness = 0.5.dp, color = colors.separator)

    // 3. 24 小时可交互时间轴（长按空白新建、长按拖拽移动/跨天、顶部底部手柄拉伸时长、实时红线）
    DayTimeline24HourGrid(
        repository = repository,
        days = days,
        today = today,
        calColorMap = calColorMap,
        pageBg = pageBg,
        onCreateEventAt = onCreateEventAt,
        onOpenEventDetail = onOpenEventDetail,
        onOpenReminderDetail = onOpenReminderDetail,
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
    )
    }
}

@Composable
private fun AllDayPillItem(
    item: Any,
    calColorMap: Map<String, Color>,
    readOnlyIds: Set<String>,
    detailChipBg: Color,
    onToggleReminder: (String) -> Unit,
    onOpenEvent: (CalendarEventItem) -> Unit,
    onOpenReminder: (CalendarReminderItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    when (item) {
        is CalendarEventItem -> {
            val raw = calColorMap[item.calendarId] ?: CalendarPalette.Blue
            val accent = daySoftColor(raw, colors.isDark)
            val isReadOnly = item.calendarId in readOnlyIds
            Row(
                modifier = modifier
                    .height(26.dp)
                    .clip(Capsule())
                    .background(accent.copy(alpha = if (colors.isDark) 0.30f else 0.22f))
                    .clickable { onOpenEvent(item) }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (isReadOnly) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(CalendarPalette.Blue),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("star.fill", null, size = 8.5.dp, tint = Color.White)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(13.dp)
                            .clip(Capsule())
                            .background(accent),
                    )
                }
                Text(
                    text = item.title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (colors.isDark) accent else CalendarPalette.Blue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = DayNoFontPadding,
                )
            }
        }

        is CalendarReminderItem -> {
            val ringColor = if (item.isUrgent) CalendarPalette.Red else CalendarPalette.Blue
            Row(
                modifier = modifier
                    .height(26.dp)
                    .clip(Capsule())
                    .background(detailChipBg)
                    .clickable { onOpenReminder(item) }
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val chipView = androidx.compose.ui.platform.LocalView.current
                val chipFill by animateFloatAsState(
                    targetValue = if (item.isCompleted) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
                    label = "dayChipFill",
                )
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, ringColor, CircleShape)
                        .clickable {
                            chipView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            onToggleReminder(item.id)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (chipFill > 0.01f) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .graphicsLayer {
                                    val s = chipFill.coerceAtLeast(0f)
                                    scaleX = s
                                    scaleY = s
                                    alpha = chipFill.coerceIn(0f, 1f)
                                }
                                .clip(CircleShape)
                                .background(ringColor),
                        )
                    }
                }
                Text(
                    text = item.title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (item.isCompleted) colors.tertiaryContent else colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = DayNoFontPadding,
                )
            }
        }
    }
}

@Composable
private fun DayTimeline24HourGrid(
    repository: CalendarRepository,
    days: List<LocalDate>,
    today: LocalDate,
    calColorMap: Map<String, Color>,
    pageBg: Color,
    onCreateEventAt: (LocalDate, LocalTime) -> Unit,
    onOpenEventDetail: (CalendarEventItem) -> Unit,
    onOpenReminderDetail: (CalendarReminderItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val hourPx = with(density) { HourHeight.toPx() }
    val minutePx = hourPx / 60f
    val totalHeight = HourHeight * 24 + 120.dp
    val scrollState = rememberScrollState()

    // 实时当前时间（每 30 秒刷新）
    var nowMinute by remember {
        val now = LocalTime.now()
        mutableIntStateOf(now.hour * 60 + now.minute)
    }
    LaunchedEffect(Unit) {
        while (true) {
            val now = LocalTime.now()
            nowMinute = now.hour * 60 + now.minute
            delay(30_000L)
        }
    }

    // 首次进入自动滚动到早上 7 点（或今天当前时间前 2 小时）
    var didInitialScroll by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!didInitialScroll) {
            didInitialScroll = true
            val targetHour = if (today in days) ((nowMinute / 60) - 2).coerceIn(0, 18) else 7
            scrollState.scrollTo((targetHour * hourPx).roundToInt())
        }
    }

    // 拖拽 / 调整时长状态
    var activeEventId by remember { mutableStateOf<String?>(null) }
    var dragMode by remember { mutableStateOf(DragMode.NONE) }
    var dragStartMin by remember { mutableIntStateOf(0) }
    var dragEndMin by remember { mutableIntStateOf(0) }
    var dragDayIndex by remember { mutableIntStateOf(0) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }
    var dragDeltaX by remember { mutableFloatStateOf(0f) }

    val maxLanesPerCol = if (days.size == 1) 2 else 1
    val packedPerDay = days.map { d ->
        packTimelineBlocks(
            events = repository.eventsOn(d),
            reminders = repository.remindersOn(d),
            colorOf = { id -> daySoftColor(calColorMap[id] ?: CalendarPalette.Blue, colors.isDark) },
            maxVisibleLanes = maxLanesPerCol,
        )
    }

    Box(
        modifier = modifier
            .verticalScroll(scrollState)
            .scrollEdgeContentFade(
                progress = { if (scrollState.value > 0) 1f else 0f },
                headerHeight = 14.dp,
                headerTop = 0.dp,
                solidBackgroundColor = pageBg,
            ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
                .padding(top = 12.dp),
        ) {
            val timelineWidthDp = (maxWidth - GutterWidth - 8.dp).coerceAtLeast(120.dp)
            val colWidthDp = timelineWidthDp / days.size
            val colWidthPx = with(density) { colWidthDp.toPx() }
            val separatorColor = colors.separator

            // 背景 24 小时横线 + 多日竖向分割线
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HourHeight * 24),
            ) {
                val gutterPx = GutterWidth.toPx()
                for (h in 0..24) {
                    val y = h * hourPx
                    drawLine(
                        color = separatorColor,
                        start = Offset(gutterPx, y),
                        end = Offset(size.width - 8.dp.toPx(), y),
                        strokeWidth = 0.5.dp.toPx(),
                    )
                }
                if (days.size > 1) {
                    for (c in 1 until days.size) {
                        val x = gutterPx + colWidthPx * c
                        drawLine(
                            color = separatorColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 0.5.dp.toPx(),
                        )
                    }
                }
            }

            // 左侧中文小时刻度（凌晨 12时..早上 6时..正午..下午 1时..晚上 6时..凌晨 12时）
            for (h in 0..24) {
                val label = CalendarLocaleFormatter.formatHourAxisLabel(h)
                val isBoldAnchor = h == 0 || h == 12 || h == 24
                Text(
                    text = label,
                    fontSize = 10.5.sp,
                    fontWeight = if (isBoldAnchor) FontWeight.SemiBold else FontWeight.Normal,
                    color = colors.secondaryContent,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    style = DayNoFontPadding,
                    modifier = Modifier
                        .width(GutterWidth - 6.dp)
                        .offset { IntOffset(0, (h * hourPx - 6.dp.toPx()).roundToInt()) },
                )
            }

            // 空白区域长按新建日程手势层
            days.forEachIndexed { colIdx, date ->
                Box(
                    modifier = Modifier
                        .offset(x = GutterWidth + colWidthDp * colIdx)
                        .width(colWidthDp)
                        .height(HourHeight * 24)
                        .pointerInput(date) {
                            detectTapGestures(
                                onTap = { activeEventId = null },
                                onLongPress = { offset ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val snapped = snapMinute((offset.y / minutePx).roundToInt())
                                    onCreateEventAt(date, minutesToLocalTime(snapped))
                                },
                            )
                        },
                )
            }

            // 事件与提醒时间块
            packedPerDay.forEachIndexed { colIdx, blocks ->
                val date = days[colIdx]
                blocks.forEach { block ->
                    val entry = block.entry
                    val isDraggingThis = entry is TimelineEntry.Event &&
                        activeEventId == entry.item.id &&
                        dragMode != DragMode.NONE

                    val displayColIdx = if (isDraggingThis) dragDayIndex else colIdx
                    val displayStart = if (isDraggingThis) dragStartMin else entry.startMin
                    val displayEnd = if (isDraggingThis) dragEndMin else entry.endMin
                    val durationMin = (displayEnd - displayStart).coerceAtLeast(MinBlockMinutes)

                    val colEdgePad = 1.dp
                    val laneGap = 1.5.dp
                    val laneCount = block.laneCount.coerceAtLeast(1)
                    val usableColWidth = (colWidthDp - colEdgePad * 2).coerceAtLeast(32.dp)
                    val laneWidthDp = (usableColWidth - laneGap * (laneCount - 1)) / laneCount
                    val xOffsetDp = GutterWidth + colWidthDp * displayColIdx + colEdgePad + (laneWidthDp + laneGap) * block.lane
                    val cardWidthDp = laneWidthDp.coerceAtLeast(32.dp)
                    val yOffsetPx = (displayStart * minutePx).roundToInt()
                    val cardHeightDp = with(density) { max(24.dp.toPx(), durationMin * minutePx).toDp() }
                    val blockShape = if (laneCount <= 1) ContinuousRoundedRectangle(8.dp) else Capsule()

                    when (entry) {
                        is TimelineEntry.Event -> {
                            val ev = entry.item
                            val isSelectedCard = activeEventId == ev.id
                            val accent = entry.color
                            val bgColor = accent.copy(
                                alpha = when {
                                    isDraggingThis -> 0.42f
                                    colors.isDark -> 0.28f
                                    else -> 0.20f
                                },
                            )
                            val titleColor = if (colors.isDark) accent else CalendarPalette.Blue

                            val eventShape = blockShape
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(with(density) { xOffsetDp.roundToPx() }, yOffsetPx) }
                                    .width(cardWidthDp)
                                    .height(cardHeightDp)
                                    .zIndex(if (isDraggingThis || isSelectedCard) 10f else 2f)
                                    .clip(eventShape)
                                    .background(bgColor)
                                    .then(
                                        if (isSelectedCard || isDraggingThis) {
                                            Modifier.border(1.2.dp, accent, eventShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .pointerInput(ev.id, colIdx, days.size) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                activeEventId = ev.id
                                                dragMode = DragMode.MOVE
                                                dragStartMin = entry.startMin
                                                dragEndMin = entry.endMin
                                                dragDayIndex = colIdx
                                                dragDeltaY = 0f
                                                dragDeltaX = 0f
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragDeltaY += amount.y
                                                dragDeltaX += amount.x
                                                val dur = entry.endMin - entry.startMin
                                                val deltaMin = (dragDeltaY / minutePx).roundToInt()
                                                val nextStart = snapMinute(entry.startMin + deltaMin)
                                                    .coerceAtMost(MinutesPerDay - dur)
                                                dragStartMin = nextStart
                                                dragEndMin = nextStart + dur
                                                if (days.size > 1) {
                                                    val colShift = (dragDeltaX / colWidthPx).roundToInt()
                                                    dragDayIndex = (colIdx + colShift).coerceIn(0, days.lastIndex)
                                                }
                                            },
                                            onDragEnd = {
                                                val targetDate = days[dragDayIndex]
                                                repository.updateEvent(
                                                    ev.copy(
                                                        date = targetDate,
                                                        startTime = minutesToLocalTime(dragStartMin),
                                                        endTime = minutesToLocalTime(dragEndMin),
                                                    ),
                                                )
                                                dragMode = DragMode.NONE
                                            },
                                            onDragCancel = {
                                                dragMode = DragMode.NONE
                                            },
                                        )
                                    }
                                    .clickable { onOpenEventDetail(ev) },
                            ) {
                                // 内嵌圆弧左侧色条 + 内容
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(14.dp)
                                            .clip(Capsule())
                                            .background(accent),
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = ev.title,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = titleColor,
                                            maxLines = if (durationMin >= 45) 2 else 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = DayNoFontPadding,
                                        )
                                        if (ev.location.isNotBlank() && durationMin >= 45) {
                                            Spacer(Modifier.height(1.dp))
                                            Text(
                                                text = ev.location,
                                                fontSize = 11.sp,
                                                color = titleColor.copy(alpha = 0.78f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = DayNoFontPadding,
                                            )
                                        }
                                    }
                                }

                                // 顶部/底部拉伸手柄（选中或拖拽时激活）
                                if (isSelectedCard) {
                                    ResizeHandleDot(
                                        accent = accent,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(end = 10.dp)
                                            .pointerInput(ev.id) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        dragMode = DragMode.RESIZE_TOP
                                                        dragStartMin = entry.startMin
                                                        dragEndMin = entry.endMin
                                                        dragDayIndex = colIdx
                                                        dragDeltaY = 0f
                                                    },
                                                    onDrag = { change, amount ->
                                                        change.consume()
                                                        dragDeltaY += amount.y
                                                        val deltaMin = (dragDeltaY / minutePx).roundToInt()
                                                        dragStartMin = snapMinute(entry.startMin + deltaMin)
                                                            .coerceAtMost(dragEndMin - MinBlockMinutes)
                                                    },
                                                    onDragEnd = {
                                                        repository.updateEvent(
                                                            ev.copy(startTime = minutesToLocalTime(dragStartMin)),
                                                        )
                                                        dragMode = DragMode.NONE
                                                    },
                                                    onDragCancel = { dragMode = DragMode.NONE },
                                                )
                                            },
                                    )
                                    ResizeHandleDot(
                                        accent = accent,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(start = 10.dp)
                                            .pointerInput(ev.id) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        dragMode = DragMode.RESIZE_BOTTOM
                                                        dragStartMin = entry.startMin
                                                        dragEndMin = entry.endMin
                                                        dragDayIndex = colIdx
                                                        dragDeltaY = 0f
                                                    },
                                                    onDrag = { change, amount ->
                                                        change.consume()
                                                        dragDeltaY += amount.y
                                                        val deltaMin = (dragDeltaY / minutePx).roundToInt()
                                                        dragEndMin = snapMinute(entry.endMin + deltaMin)
                                                            .coerceAtLeast(dragStartMin + MinBlockMinutes)
                                                    },
                                                    onDragEnd = {
                                                        repository.updateEvent(
                                                            ev.copy(endTime = minutesToLocalTime(dragEndMin)),
                                                        )
                                                        dragMode = DragMode.NONE
                                                    },
                                                    onDragCancel = { dragMode = DragMode.NONE },
                                                )
                                            },
                                    )
                                }

                                // 折叠溢出角标（“其他 N 个”）
                                if (block.overflowCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(3.dp)
                                            .clip(Capsule())
                                            .background(colors.content.copy(alpha = 0.72f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "+${block.overflowCount}",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (colors.isDark) Color.Black else Color.White,
                                            style = DayNoFontPadding,
                                        )
                                    }
                                }
                            }
                        }

                        is TimelineEntry.Reminder -> {
                            val rem = entry.item
                            val ringColor = if (rem.isUrgent) CalendarPalette.Red else CalendarPalette.Blue
                            val remBg = if (colors.isDark) CalendarPalette.DetailChipDark else CalendarPalette.DetailChipLight
                            Row(
                                modifier = Modifier
                                    .offset { IntOffset(with(density) { xOffsetDp.roundToPx() }, yOffsetPx) }
                                    .width(cardWidthDp)
                                    .height(cardHeightDp)
                                    .zIndex(2f)
                                    .clip(blockShape)
                                    .background(remBg)
                                    .border(0.6.dp, colors.separator, blockShape)
                                    .clickable { onOpenReminderDetail(rem) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, ringColor, CircleShape)
                                        .clickable { repository.toggleReminderCompleted(rem.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (rem.isCompleted) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(ringColor),
                                        )
                                    }
                                }
                                Text(
                                    text = rem.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (rem.isCompleted) colors.tertiaryContent else colors.content,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = DayNoFontPadding,
                                    modifier = Modifier.weight(1f),
                                )
                                if (block.overflowCount > 0) {
                                    Text(
                                        text = "+${block.overflowCount}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.secondaryContent,
                                        style = DayNoFontPadding,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 今日实时红色时间指示线 + 左侧红色胶囊时间标（晚上 7:20）
            val todayColIdx = days.indexOf(today)
            if (todayColIdx >= 0) {
                val nowY = (nowMinute * minutePx).roundToInt()
                val lineStartX = GutterWidth + colWidthDp * todayColIdx
                // 红色胶囊时间标（覆盖在左侧小时刻度列上）
                Box(
                    modifier = Modifier
                        .offset { IntOffset(4.dp.roundToPx(), nowY - 9.dp.roundToPx()) }
                        .zIndex(20f)
                        .clip(Capsule())
                        .background(CalendarPalette.Red)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = formatLocalizedTimePill(nowMinute),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        style = DayNoFontPadding,
                    )
                }
                // 加粗红色当前时间横线（无左侧圆点，一直延伸至屏幕最右侧）
                Box(
                    modifier = Modifier
                        .offset { IntOffset(with(density) { lineStartX.roundToPx() }, nowY - with(density) { 1.25.dp.roundToPx() }) }
                        .width((maxWidth - lineStartX).coerceAtLeast(0.dp))
                        .height(2.5.dp)
                        .zIndex(19f)
                        .background(CalendarPalette.Red),
                )
            }
        }
    }
}

@Composable
private fun ResizeHandleDot(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(Color.White)
            .border(2.dp, accent, CircleShape),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayAgendaListPane(
    repository: CalendarRepository,
    selectedDate: LocalDate,
    today: LocalDate,
    showLunarCalendar: Boolean,
    calColorMap: Map<String, Color>,
    readOnlyIds: Set<String>,
    pageBg: Color,
    onVisibleDateChange: (LocalDate) -> Unit,
    onOpenEventDetail: (CalendarEventItem) -> Unit,
    onOpenReminderDetail: (CalendarReminderItem) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val listState = rememberLazyListState()
    val anchorDate = remember { selectedDate }

    val agendaDays = remember(
        anchorDate,
        today,
        repository.events.toList(),
        repository.reminders.toList(),
        repository.calendars.toList(),
        repository.showDeclinedEvents,
        repository.showCompletedReminders,
    ) {
        val rangeStart = anchorDate.minusDays(60)
        val rangeEnd = anchorDate.plusDays(150)
        buildList {
            var cursor = rangeStart
            while (!cursor.isAfter(rangeEnd)) {
                val evs = repository.eventsOn(cursor)
                val rems = repository.remindersOn(cursor)
                if (evs.isNotEmpty() || rems.isNotEmpty() || cursor == anchorDate || cursor == today) {
                    add(Triple(cursor, evs, rems))
                }
                cursor = cursor.plusDays(1)
            }
        }
    }

    val (dateToFlatIndex, flatIndexToDate) = remember(agendaDays) {
        val headerIdxMap = HashMap<LocalDate, Int>(agendaDays.size)
        val itemDates = ArrayList<LocalDate>(agendaDays.size * 2)
        agendaDays.forEach { (date, _, _) ->
            headerIdxMap[date] = itemDates.size
            itemDates.add(date) // stickyHeader
            itemDates.add(date) // day body item
        }
        headerIdxMap to itemDates
    }

    var lastEmittedDate by remember { mutableStateOf<LocalDate?>(null) }

    LaunchedEffect(selectedDate, dateToFlatIndex) {
        if (selectedDate != lastEmittedDate && !listState.isScrollInProgress) {
            lastEmittedDate = selectedDate
            val idx = dateToFlatIndex[selectedDate] ?: agendaDays.indexOfFirst { !it.first.isBefore(selectedDate) }.let { pos ->
                if (pos >= 0) pos * 2 else -1
            }
            if (idx >= 0) {
                listState.scrollToItem(idx)
            }
        }
    }

    LaunchedEffect(listState, flatIndexToDate) {
        snapshotFlow {
            if (flatIndexToDate.isEmpty()) null
            else flatIndexToDate[listState.firstVisibleItemIndex.coerceIn(0, flatIndexToDate.lastIndex)]
        }
            .distinctUntilChanged()
            .collect { visibleDate ->
                if (visibleDate != null && visibleDate != lastEmittedDate) {
                    lastEmittedDate = visibleDate
                    onVisibleDateChange(visibleDate)
                }
            }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeContentFade(
                progress = {
                    if (listState.firstVisibleItemIndex > 0) 1f
                    else (listState.firstVisibleItemScrollOffset / blurDistPx).coerceIn(0f, 1f)
                },
                headerHeight = 16.dp,
                headerTop = 0.dp,
                solidBackgroundColor = pageBg,
            ),
        contentPadding = PaddingValues(top = 0.dp, bottom = 112.dp),
    ) {
        agendaDays.forEach { (date, events, reminders) ->
            val isToday = date == today
            stickyHeader(key = "hdr_$date") {
                // 吸顶日期分组标题行（对齐 iOS 日历列表模式：左“2026年12月28日 – 星期一”，右“冬月二十”）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(pageBg),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = CalendarLocaleFormatter.formatDateWithWeekdayDash(date),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isToday) CalendarPalette.Red else colors.secondaryContent,
                            style = DayNoFontPadding,
                        )
                        if (showLunarCalendar) {
                            Text(
                                text = LunarCalendarHelper.fullLunarMonthDay(date),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isToday) CalendarPalette.Red else colors.secondaryContent,
                                style = DayNoFontPadding,
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colors.separator,
                    )
                }
            }

            item(key = "body_$date") {
                Column(modifier = Modifier.fillMaxWidth()) {
                if (events.isEmpty() && reminders.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_events),
                        fontSize = 14.5.sp,
                        color = colors.tertiaryContent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                } else {
                    events.forEach { ev ->
                        val raw = calColorMap[ev.calendarId] ?: CalendarPalette.Blue
                        val accent = daySoftColor(raw, colors.isDark)
                        val isReadOnly = ev.calendarId in readOnlyIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenEventDetail(ev) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isReadOnly && ev.allDay) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(CalendarPalette.Blue),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SfIcon("star.fill", null, size = 12.dp, tint = Color.White)
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .width(3.5.dp)
                                        .height(34.dp)
                                        .clip(Capsule())
                                        .background(accent),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ev.title,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.content,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (ev.location.isNotBlank()) {
                                    Text(
                                        text = ev.location,
                                        fontSize = 12.5.sp,
                                        color = colors.secondaryContent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            if (ev.allDay) {
                                Text(
                                    text = stringResource(R.string.all_day),
                                    fontSize = 13.5.sp,
                                    color = colors.secondaryContent,
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = CalendarLocaleFormatter.formatTimeShort(ev.startTime),
                                        fontSize = 13.5.sp,
                                        color = colors.content,
                                    )
                                    Text(
                                        text = CalendarLocaleFormatter.formatTimeShort(ev.endTime),
                                        fontSize = 13.sp,
                                        color = colors.secondaryContent,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 32.dp, end = 16.dp),
                            thickness = 0.5.dp,
                            color = colors.separator,
                        )
                    }

                    reminders.forEach { rem ->
                        val ringColor = if (rem.isUrgent) CalendarPalette.Red else CalendarPalette.Blue
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenReminderDetail(rem) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(21.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, ringColor, CircleShape)
                                    .clickable { repository.toggleReminderCompleted(rem.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (rem.isCompleted) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(ringColor),
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = rem.title,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (rem.isCompleted) colors.tertiaryContent else colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (rem.hasTime && rem.time != null) {
                                    CalendarLocaleFormatter.formatTimeShort(rem.time)
                                } else {
                                    stringResource(R.string.all_day)
                                },
                                fontSize = 13.5.sp,
                                color = if (rem.isCompleted) colors.tertiaryContent else colors.secondaryContent,
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 32.dp, end = 16.dp),
                            thickness = 0.5.dp,
                            color = colors.separator,
                        )
                    }
                }
                }
            }
        }
    }
}
