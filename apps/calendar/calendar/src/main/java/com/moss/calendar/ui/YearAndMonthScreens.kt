package com.moss.calendar.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.calendar.CalendarLocaleFormatter
import com.moss.calendar.R
import com.moss.calendar.data.CalendarDayDisplay
import com.moss.calendar.data.CalendarEventItem
import com.moss.calendar.data.CalendarMonthMode
import com.moss.calendar.data.CalendarReminderItem
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.data.CalendarViewLevel
import com.moss.calendar.data.LunarCalendarHelper
import com.moss.calendar.data.RepeatOption
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionGroup
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderAction
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderGroup
import io.github.neoruaa.glasmio.scaffold.GlasmioInlineHeaderGroup
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import kotlin.math.ceil

private val YEAR_RANGE: List<Int> = (2024..2030).toList()
private val MONTH_RANGE_START: YearMonth = YearMonth.of(2024, 1)
private val MONTH_RANGE_END: YearMonth = YearMonth.of(2030, 12)
private val TOTAL_MONTH_COUNT: Int =
    ChronoUnit.MONTHS.between(MONTH_RANGE_START, MONTH_RANGE_END).toInt() + 1

// 进入月视图与退出返回年视图：均为先快后慢（无回弹，纯 GPU 缩放）
private val CalendarZoomEnterEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val CalendarZoomExitEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

private fun computeDeterministicYearViewOrigin(
    month: Int,
    rootBounds: Rect?,
    statusTopPx: Float,
    density: Density,
    showLunarCalendar: Boolean,
): TransformOrigin {
    if (rootBounds == null || rootBounds.width <= 0f || rootBounds.height <= 0f) {
        return monthTransformOrigin(month)
    }
    val zeroBased = (month - 1).coerceIn(0, 11)
    val col = zeroBased % 3
    val row = zeroBased / 3
    val hPadPx = with(density) { 18.dp.toPx() }
    val spacingPx = with(density) { 16.dp.toPx() }
    val topPadPx = statusTopPx + with(density) { 76.dp.toPx() }
    val headerHeightPx = with(density) { (if (showLunarCalendar) 60.dp else 40.dp).toPx() }
    val rowHeightPx = with(density) { 130.dp.toPx() }

    val colWidthPx = ((rootBounds.width - hPadPx * 2f - spacingPx * 2f) / 3f).coerceAtLeast(1f)
    val cardLeft = hPadPx + col * (colWidthPx + spacingPx)
    val cardTop = topPadPx + headerHeightPx + spacingPx + row * (rowHeightPx + spacingPx)

    val relLeft = (cardLeft / rootBounds.width).coerceIn(0f, 1f)
    val relTop = (cardTop / rootBounds.height).coerceIn(0f, 1f)
    val scaleInv = 1f / 3f
    val denom = 1f - scaleInv
    val pivotX = (relLeft / denom).coerceIn(0f, 1f)
    val pivotY = ((relTop - 0.22f * scaleInv) / denom).coerceIn(0f, 1f)
    return TransformOrigin(pivotFractionX = pivotX, pivotFractionY = pivotY)
}

private fun computeTappedMonthZoomOrigin(
    cardBounds: Rect?,
    rootBounds: Rect?,
    month: Int,
    statusTopPx: Float,
    density: Density,
    showLunarCalendar: Boolean,
): TransformOrigin {
    val validStationaryCard = cardBounds != null &&
        rootBounds != null &&
        rootBounds.width > 0f &&
        rootBounds.height > 0f &&
        cardBounds.width in (rootBounds.width * 0.20f)..(rootBounds.width * 0.45f) &&
        cardBounds.left >= rootBounds.left - 8f &&
        cardBounds.right <= rootBounds.right + 8f &&
        cardBounds.top >= rootBounds.top - 48f &&
        cardBounds.bottom <= rootBounds.bottom + 48f
    if (!validStationaryCard) {
        return computeDeterministicYearViewOrigin(month, rootBounds, statusTopPx, density, showLunarCalendar)
    }
    val relLeft = ((cardBounds.left - rootBounds.left) / rootBounds.width).coerceIn(0f, 1f)
    val relTop = ((cardBounds.top - rootBounds.top) / rootBounds.height).coerceIn(0f, 1f)
    val scaleInv = 1f / 3f
    val denom = 1f - scaleInv
    val pivotX = (relLeft / denom).coerceIn(0f, 1f)
    val pivotY = ((relTop - 0.22f * scaleInv) / denom).coerceIn(0f, 1f)
    return TransformOrigin(pivotFractionX = pivotX, pivotFractionY = pivotY)
}

private val CalendarDayZoomSpring = spring<Float>(
    dampingRatio = 0.88f,
    stiffness = 400f,
)

private val NoFontPaddingStyle = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/**
 * Apple Calendar softens the default Blue calendar color to SkyBlue (#6BB8F8) in month cells.
 */
private fun softCalendarColor(raw: Color, isDark: Boolean): Color {
    return if (raw == CalendarPalette.Blue) {
        if (isDark) CalendarPalette.SkyBlueDark else CalendarPalette.SkyBlue
    } else {
        raw
    }
}

private sealed interface YearListEntry {
    val key: String

    data class YearHeader(val year: Int) : YearListEntry {
        override val key: String = "yh_$year"
    }

    data class QuarterRow(val year: Int, val startMonth: Int) : YearListEntry {
        override val key: String = "yq_${year}_$startMonth"
    }
}

private val YEAR_LIST_ENTRIES: List<YearListEntry> = buildList {
    for (year in YEAR_RANGE) {
        add(YearListEntry.YearHeader(year))
        add(YearListEntry.QuarterRow(year, 1))
        add(YearListEntry.QuarterRow(year, 4))
        add(YearListEntry.QuarterRow(year, 7))
        add(YearListEntry.QuarterRow(year, 10))
    }
}

/**
 * Per-row flat entries for ContinuousMonthScrollView so LazyColumn composes and recycles
 * 1 week row (7 cells) at a time instead of an entire 42-cell month in a single frame.
 */
@Immutable
private sealed interface MonthScrollEntry {
    val key: String
    val yearMonth: YearMonth

    @Immutable
    data class Header(override val yearMonth: YearMonth) : MonthScrollEntry {
        override val key: String = "mh_${yearMonth.year}_${yearMonth.monthValue}"
    }

    @Immutable
    data class Week(
        override val yearMonth: YearMonth,
        val weekIndex: Int,
        val dates: List<LocalDate?>,
        val weekNumber: Int?,
    ) : MonthScrollEntry {
        override val key: String = "mw_${yearMonth.year}_${yearMonth.monthValue}_$weekIndex"
    }
}

private data class MonthScrollDataset(
    val entries: List<MonthScrollEntry>,
    val monthHeaderIndexMap: Map<YearMonth, Int>,
)

private fun buildMonthScrollDataset(firstDayOfWeek: DayOfWeek): MonthScrollDataset {
    val entries = ArrayList<MonthScrollEntry>(TOTAL_MONTH_COUNT * 7)
    val indexMap = HashMap<YearMonth, Int>(TOTAL_MONTH_COUNT)
    val weekFields = WeekFields.of(firstDayOfWeek, 1)
    for (i in 0 until TOTAL_MONTH_COUNT) {
        val ym = yearMonthAtIndex(i)
        indexMap[ym] = entries.size
        entries.add(MonthScrollEntry.Header(ym))
        val weeks = monthGridWeeks(ym, firstDayOfWeek)
        weeks.forEachIndexed { wIdx, week ->
            val firstDate = week.firstOrNull { it != null }
            val wn = firstDate?.get(weekFields.weekOfWeekBasedYear())
            entries.add(MonthScrollEntry.Week(ym, wIdx, week, wn))
        }
    }
    return MonthScrollDataset(entries, indexMap)
}

/**
 * Pre-indexed snapshot of visible events & reminders for O(1) day-cell lookup during scroll.
 */
@Immutable
private class MonthScheduleIndex(
    val calendarColors: Map<String, Color>,
    val readOnlyCalendarIds: Set<String>,
    private val singleDayEvents: Map<LocalDate, List<CalendarEventItem>>,
    private val repeatingEvents: List<CalendarEventItem>,
    private val singleDayReminders: Map<LocalDate, List<CalendarReminderItem>>,
    private val repeatingReminders: List<CalendarReminderItem>,
) {
    fun colorOf(calendarId: String): Color = calendarColors[calendarId] ?: CalendarPalette.Blue

    fun isReadOnly(calendarId: String): Boolean = calendarId in readOnlyCalendarIds

    fun eventsOn(date: LocalDate): List<CalendarEventItem> {
        val direct = singleDayEvents[date]
        if (repeatingEvents.isEmpty()) return direct ?: emptyList()
        val matchingRepeats = repeatingEvents.filter { occursOnFast(it.date, it.repeat, date) }
        if (matchingRepeats.isEmpty()) return direct ?: emptyList()
        if (direct == null) return matchingRepeats
        return (direct + matchingRepeats).sortedWith(
            compareByDescending<CalendarEventItem> { it.allDay }.thenBy { it.startTime },
        )
    }

    fun remindersOn(date: LocalDate): List<CalendarReminderItem> {
        val direct = singleDayReminders[date]
        if (repeatingReminders.isEmpty()) return direct ?: emptyList()
        val matchingRepeats = repeatingReminders.filter { occursOnFast(it.date, it.repeat, date) }
        if (matchingRepeats.isEmpty()) return direct ?: emptyList()
        if (direct == null) return matchingRepeats
        return (direct + matchingRepeats).sortedWith(
            compareBy<CalendarReminderItem> { !it.hasTime }.thenBy { it.time ?: LocalTime.MAX },
        )
    }

    private fun occursOnFast(startDate: LocalDate, repeat: RepeatOption, target: LocalDate): Boolean {
        if (target == startDate) return true
        if (target.isBefore(startDate)) return false
        return when (repeat) {
            RepeatOption.NEVER -> false
            RepeatOption.DAILY -> true
            RepeatOption.WEEKLY -> startDate.dayOfWeek == target.dayOfWeek
            RepeatOption.BIWEEKLY -> ChronoUnit.DAYS.between(startDate, target) % 14L == 0L
            RepeatOption.MONTHLY -> startDate.dayOfMonth == target.dayOfMonth
            RepeatOption.YEARLY -> startDate.month == target.month && startDate.dayOfMonth == target.dayOfMonth
        }
    }
}

@Composable
private fun rememberMonthScheduleIndex(repository: CalendarRepository): MonthScheduleIndex {
    val calendarsSnap = repository.calendars.toList()
    val eventsSnap = repository.events.toList()
    val remindersSnap = repository.reminders.toList()
    val showDeclined = repository.showDeclinedEvents
    val showCompleted = repository.showCompletedReminders

    return remember(calendarsSnap, eventsSnap, remindersSnap, showDeclined, showCompleted) {
        val colorMap = calendarsSnap.associate { it.id to it.color }
        val readOnlyIds = calendarsSnap.filter { it.isReadOnly }.map { it.id }.toSet()
        val visibleIds = calendarsSnap.filter { it.isVisible }.map { it.id }.toSet()
        val remindersVisible = calendarsSnap.firstOrNull { it.isRemindersCalendar }?.isVisible ?: true

        val visibleEvents = eventsSnap.filter { it.calendarId in visibleIds && (showDeclined || !it.isDeclined) }
        val (repeatingEv, singleEv) = visibleEvents.partition { it.repeat != RepeatOption.NEVER }
        val singleEvMap = singleEv.groupBy { it.date }.mapValues { (_, list) ->
            list.sortedWith(compareByDescending<CalendarEventItem> { it.allDay }.thenBy { it.startTime })
        }

        val visibleRem = if (!remindersVisible) emptyList() else remindersSnap.filter { showCompleted || !it.isCompleted }
        val (repeatingRem, singleRem) = visibleRem.partition { it.repeat != RepeatOption.NEVER }
        val singleRemMap = singleRem.groupBy { it.date }.mapValues { (_, list) ->
            list.sortedWith(compareBy<CalendarReminderItem> { !it.hasTime }.thenBy { it.time ?: LocalTime.MAX })
        }

        MonthScheduleIndex(
            calendarColors = colorMap,
            readOnlyCalendarIds = readOnlyIds,
            singleDayEvents = singleEvMap,
            repeatingEvents = repeatingEv,
            singleDayReminders = singleRemMap,
            repeatingReminders = repeatingRem,
        )
    }
}

private fun yearHeaderEntryIndex(year: Int): Int =
    YEAR_LIST_ENTRIES.indexOfFirst { it is YearListEntry.YearHeader && it.year == year }.coerceAtLeast(0)

private fun monthIndexOf(ym: YearMonth): Int =
    ChronoUnit.MONTHS.between(MONTH_RANGE_START, ym).toInt().coerceIn(0, TOTAL_MONTH_COUNT - 1)

private fun yearMonthAtIndex(index: Int): YearMonth =
    MONTH_RANGE_START.plusMonths(index.coerceIn(0, TOTAL_MONTH_COUNT - 1).toLong())

private fun monthTransformOrigin(month: Int): TransformOrigin {
    val zeroBased = (month - 1).coerceIn(0, 11)
    val col = zeroBased % 3
    val row = zeroBased / 3
    val pivotX = (col / 2f).coerceIn(0f, 1f)
    val approxRelTop = 0.20f + row * 0.17f
    val pivotY = ((approxRelTop - 0.22f / 3f) / (2f / 3f)).coerceIn(0f, 1f)
    return TransformOrigin(
        pivotFractionX = pivotX,
        pivotFractionY = pivotY,
    )
}

private fun weekdayHeaders(firstDayOfWeek: DayOfWeek): List<String> {
    val base = listOf(
        DayOfWeek.SUNDAY to "日",
        DayOfWeek.MONDAY to "一",
        DayOfWeek.TUESDAY to "二",
        DayOfWeek.WEDNESDAY to "三",
        DayOfWeek.THURSDAY to "四",
        DayOfWeek.FRIDAY to "五",
        DayOfWeek.SATURDAY to "六",
    )
    val startIdx = base.indexOfFirst { it.first == firstDayOfWeek }.coerceAtLeast(0)
    return (0 until 7).map { offset -> base[(startIdx + offset) % 7].second }
}

private fun monthGridWeeks(
    yearMonth: YearMonth,
    firstDayOfWeek: DayOfWeek,
): List<List<LocalDate?>> {
    val firstDay = yearMonth.atDay(1)
    val firstDowIndex = firstDayOfWeek.value % 7
    val targetDowIndex = firstDay.dayOfWeek.value % 7
    val leadingBlanks = (targetDowIndex - firstDowIndex + 7) % 7
    val daysInMonth = yearMonth.lengthOfMonth()
    val totalCells = ceil((leadingBlanks + daysInMonth) / 7.0).toInt() * 7
    val cells = List(totalCells) { index ->
        val dayNumber = index - leadingBlanks + 1
        if (dayNumber in 1..daysInMonth) yearMonth.atDay(dayNumber) else null
    }
    return cells.chunked(7)
}

@Composable
fun CalendarHomeCanvas(
    repository: CalendarRepository,
    viewLevel: CalendarViewLevel,
    focusedYearMonth: YearMonth,
    selectedDate: LocalDate,
    monthMode: CalendarMonthMode,
    dayDisplay: CalendarDayDisplay,
    showLunarCalendar: Boolean,
    showWeekNumbers: Boolean,
    firstDayOfWeek: DayOfWeek,
    onEnterMonth: (YearMonth) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onBackToYear: () -> Unit,
    onBackToMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onFocusedYearMonthChange: (YearMonth) -> Unit,
    onMonthModeChange: (CalendarMonthMode) -> Unit,
    onDayDisplayChange: (CalendarDayDisplay) -> Unit,
    onJumpToday: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNewItem: () -> Unit,
    onCreateEventAt: (LocalDate, LocalTime) -> Unit,
    onOpenCalendarsDrawer: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEventDetail: (CalendarEventItem) -> Unit,
    onOpenReminderDetail: (CalendarReminderItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    val density = LocalDensity.current
    val pageBg = if (colors.isDark) CalendarPalette.BackgroundDark else CalendarPalette.BackgroundLight
    val today = remember { LocalDate.now() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val statusTopPx = with(density) { statusTop.toPx() }

    var showViewModeMenu by remember { mutableStateOf(false) }
    val viewModeAnchor = rememberGlasmioMenuAnchorState()

    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    var tappedMonthOrigin by remember { mutableStateOf<Pair<YearMonth, TransformOrigin>?>(null) }
    val monthCardBoundsCache = remember { mutableStateMapOf<YearMonth, Rect>() }
    var topBlurActive by remember { mutableStateOf(false) }

    // AnimatedContent caches content lambdas per state in contentMap, so keep mutable State
    // references read inside transitionSpec to guarantee enter/exit origins never go stale
    // (e.g. stuck on the initial launch month 2027-01).
    val latestFocusedYearMonth by rememberUpdatedState(focusedYearMonth)
    val latestRootBounds by rememberUpdatedState(rootBounds)
    val latestTappedMonthOrigin by rememberUpdatedState(tappedMonthOrigin)
    val latestStatusTopPx by rememberUpdatedState(statusTopPx)
    val latestShowLunarCalendar by rememberUpdatedState(showLunarCalendar)

    fun resolveYearMonthZoomOrigin(targetYm: YearMonth): TransformOrigin {
        val exactTapped = latestTappedMonthOrigin?.takeIf { it.first == targetYm }?.second
        if (exactTapped != null) return exactTapped
        val cachedBounds = monthCardBoundsCache[targetYm]
        return computeTappedMonthZoomOrigin(
            cardBounds = cachedBounds,
            rootBounds = latestRootBounds,
            month = targetYm.monthValue,
            statusTopPx = latestStatusTopPx,
            density = density,
            showLunarCalendar = latestShowLunarCalendar,
        )
    }

    LaunchedEffect(viewLevel) {
        showViewModeMenu = false
    }

    val topBlurAlpha by animateFloatAsState(
        targetValue = if (topBlurActive) 1f else 0.72f,
        animationSpec = tween(durationMillis = 200),
        label = "TopProgressiveBlurAlpha",
    )

    GlasmioBackdropHost(
        modifier = modifier.fillMaxSize(),
        sampledContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .onGloballyPositioned { rootBounds = it.boundsInRoot() },
            ) {
                AnimatedContent(
                    targetState = viewLevel,
                    transitionSpec = {
                        when {
                            initialState == CalendarViewLevel.YEAR && targetState == CalendarViewLevel.MONTH -> {
                                val enterOrigin = resolveYearMonthZoomOrigin(latestFocusedYearMonth)
                                val enter = fadeIn(tween(240, easing = CalendarZoomEnterEasing)) + scaleIn(
                                    initialScale = 1f / 3f,
                                    transformOrigin = enterOrigin,
                                    animationSpec = tween(380, easing = CalendarZoomEnterEasing),
                                )
                                val exit = fadeOut(tween(220, easing = CalendarZoomEnterEasing)) + scaleOut(
                                    targetScale = 3f,
                                    transformOrigin = enterOrigin,
                                    animationSpec = tween(380, easing = CalendarZoomEnterEasing),
                                )
                                (enter togetherWith exit).apply { targetContentZIndex = 1f }
                            }
                            initialState == CalendarViewLevel.MONTH && targetState == CalendarViewLevel.YEAR -> {
                                val exitOrigin = resolveYearMonthZoomOrigin(latestFocusedYearMonth)
                                val enter = fadeIn(tween(240, easing = CalendarZoomExitEasing)) + scaleIn(
                                    initialScale = 3f,
                                    transformOrigin = exitOrigin,
                                    animationSpec = tween(360, easing = CalendarZoomExitEasing),
                                )
                                val exit = fadeOut(tween(220, easing = CalendarZoomExitEasing)) + scaleOut(
                                    targetScale = 1f / 3f,
                                    transformOrigin = exitOrigin,
                                    animationSpec = tween(360, easing = CalendarZoomExitEasing),
                                )
                                enter togetherWith exit
                            }
                            targetState == CalendarViewLevel.DAY -> {
                                (fadeIn(tween(210)) + scaleIn(
                                    initialScale = 0.88f,
                                    animationSpec = CalendarDayZoomSpring,
                                )) togetherWith (fadeOut(tween(170)) + scaleOut(
                                    targetScale = 1.08f,
                                    animationSpec = CalendarDayZoomSpring,
                                ))
                            }
                            else -> {
                                (fadeIn(tween(210)) + scaleIn(
                                    initialScale = 1.08f,
                                    animationSpec = CalendarDayZoomSpring,
                                )) togetherWith (fadeOut(tween(170)) + scaleOut(
                                    targetScale = 0.88f,
                                    animationSpec = CalendarDayZoomSpring,
                                ))
                            }
                        }
                    },
                    label = "YearMonthDayZoomTransition",
                ) { level ->
                    when (level) {
                        CalendarViewLevel.YEAR -> {
                            YearCalendarScreen(
                                focusedYear = focusedYearMonth.year,
                                today = today,
                                firstDayOfWeek = firstDayOfWeek,
                                showLunarCalendar = showLunarCalendar,
                                pageBg = pageBg,
                                onMonthBoundsMeasured = { ym, rect ->
                                    val root = latestRootBounds
                                    val isStationaryCard = root != null &&
                                        root.width > 0f &&
                                        root.height > 0f &&
                                        rect.width in (root.width * 0.20f)..(root.width * 0.45f) &&
                                        rect.left >= root.left - 8f &&
                                        rect.right <= root.right + 8f &&
                                        rect.top >= root.top - 48f &&
                                        rect.bottom <= root.bottom + 48f
                                    if (isStationaryCard) {
                                        monthCardBoundsCache[ym] = rect
                                    }
                                },
                                onMonthClick = { targetYm, cardRect ->
                                    if (cardRect != null) {
                                        val root = latestRootBounds
                                        val isStationaryCard = root != null &&
                                            root.width > 0f &&
                                            root.height > 0f &&
                                            cardRect.width in (root.width * 0.20f)..(root.width * 0.45f) &&
                                            cardRect.left >= root.left - 8f &&
                                            cardRect.right <= root.right + 8f &&
                                            cardRect.top >= root.top - 48f &&
                                            cardRect.bottom <= root.bottom + 48f
                                        if (isStationaryCard) {
                                            monthCardBoundsCache[targetYm] = cardRect
                                        }
                                    }
                                    tappedMonthOrigin = targetYm to computeTappedMonthZoomOrigin(
                                        cardBounds = cardRect ?: monthCardBoundsCache[targetYm],
                                        rootBounds = latestRootBounds,
                                        month = targetYm.monthValue,
                                        statusTopPx = latestStatusTopPx,
                                        density = density,
                                        showLunarCalendar = latestShowLunarCalendar,
                                    )
                                    onEnterMonth(targetYm)
                                },
                                onTopBlurActiveChange = { topBlurActive = it },
                            )
                        }

                        CalendarViewLevel.MONTH -> {
                            MonthCalendarScreen(
                                repository = repository,
                                focusedYearMonth = focusedYearMonth,
                                selectedDate = selectedDate,
                                monthMode = monthMode,
                                today = today,
                                showLunarCalendar = showLunarCalendar,
                                showWeekNumbers = showWeekNumbers,
                                firstDayOfWeek = firstDayOfWeek,
                                pageBg = pageBg,
                                onSelectDate = onSelectDate,
                                onOpenDay = onOpenDay,
                                onFocusedYearMonthChange = onFocusedYearMonthChange,
                                onOpenEventDetail = onOpenEventDetail,
                                onOpenReminderDetail = onOpenReminderDetail,
                                onTopBlurActiveChange = { topBlurActive = it },
                            )
                        }

                        CalendarViewLevel.DAY -> {
                            DayCalendarScreen(
                                repository = repository,
                                selectedDate = selectedDate,
                                dayDisplay = dayDisplay,
                                today = today,
                                showLunarCalendar = showLunarCalendar,
                                firstDayOfWeek = firstDayOfWeek,
                                pageBg = pageBg,
                                onSelectDate = onSelectDate,
                                onCreateEventAt = onCreateEventAt,
                                onOpenEventDetail = onOpenEventDetail,
                                onOpenReminderDetail = onOpenReminderDetail,
                                onTopBlurActiveChange = { topBlurActive = it },
                            )
                        }
                    }
                }
            }
        },
        overlayContent = {
            val backdrop = LocalGlassBackdrop.current
            val activeMonthLabel = CalendarLocaleFormatter.formatMonthFull(selectedDate.monthValue, locale)
            val settingsDesc = stringResource(R.string.action_settings)
            val searchDesc = stringResource(R.string.action_search)
            val newEventDesc = stringResource(R.string.new_event)
            val viewModeTitle = stringResource(R.string.view_mode)
            val backDesc = stringResource(R.string.action_back)
            val todayLabel = stringResource(R.string.today)
            val calendarsLabel = stringResource(R.string.calendars_title)
            val inboxLabel = stringResource(R.string.inbox_title)

            // 使用 Glasmio 原生 GlasmioInlineHeaderGroup 实现液态玻璃原地变形动画：
            val leadingHeaderGroup = GlasmioHeaderGroup(
                key = "calendar_top_leading",
                actions = listOf(
                    when (viewLevel) {
                        CalendarViewLevel.YEAR -> GlasmioHeaderAction(
                            key = "leading_primary",
                            visualKey = "settings",
                            contentDescription = settingsDesc,
                            onClick = onOpenSettings,
                        ) {
                            SfIcon(
                                systemName = "gearshape",
                                contentDescription = settingsDesc,
                                size = 23.dp,
                                tint = colors.content,
                            )
                        }

                        CalendarViewLevel.MONTH -> GlasmioHeaderAction(
                            key = "leading_primary",
                            visualKey = "back_year_${focusedYearMonth.year}_${locale.language}",
                            contentDescription = backDesc,
                            onClick = onBackToYear,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(end = 4.dp),
                            ) {
                                SfIcon(
                                    systemName = "chevron.left",
                                    contentDescription = backDesc,
                                    size = 20.dp,
                                    tint = colors.content,
                                )
                                Text(
                                    text = CalendarLocaleFormatter.formatYear(focusedYearMonth.year, locale),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.content,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        CalendarViewLevel.DAY -> GlasmioHeaderAction(
                            key = "leading_primary",
                            visualKey = if (dayDisplay == CalendarDayDisplay.LIST) {
                                "back_ym_${selectedDate.year}_${selectedDate.monthValue}_${locale.language}"
                            } else {
                                "back_month_${selectedDate.monthValue}_${locale.language}"
                            },
                            contentDescription = backDesc,
                            onClick = onBackToMonth,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(end = 4.dp),
                            ) {
                                SfIcon(
                                    systemName = "chevron.left",
                                    contentDescription = backDesc,
                                    size = 20.dp,
                                    tint = colors.content,
                                )
                                Text(
                                    text = if (dayDisplay == CalendarDayDisplay.LIST) {
                                        CalendarLocaleFormatter.formatYearMonth(YearMonth.from(selectedDate), locale)
                                    } else {
                                        activeMonthLabel
                                    },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.content,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    },
                ),
            )

            // 右上角：[搜索, +] ↔ [视图模式, 搜索, +]（视图模式按钮从同一液态玻璃胶囊内平滑生长/收回）
            val trailingHeaderGroup = GlasmioHeaderGroup(
                key = "calendar_top_trailing",
                style = GlasmioToolbarActionStyle.Merged,
                actions = buildList {
                    if (viewLevel != CalendarViewLevel.YEAR) {
                        val isDay = viewLevel == CalendarViewLevel.DAY
                        val iconName = if (isDay) dayDisplay.systemName else monthMode.systemName
                        add(
                            GlasmioHeaderAction(
                                key = "view_mode",
                                visualKey = if (isDay) "day_${dayDisplay.name}" else "month_${monthMode.name}",
                                contentDescription = viewModeTitle,
                                onClick = { showViewModeMenu = true },
                                menuAnchor = viewModeAnchor,
                            ) {
                                SfIcon(
                                    systemName = iconName,
                                    contentDescription = viewModeTitle,
                                    size = 22.dp,
                                    tint = colors.content,
                                )
                            },
                        )
                    }
                    add(
                        GlasmioHeaderAction(
                            key = "search",
                            visualKey = "search",
                            contentDescription = searchDesc,
                            onClick = onOpenSearch,
                        ) {
                            SfIcon(
                                systemName = "magnifyingglass",
                                contentDescription = searchDesc,
                                size = 22.dp,
                                tint = colors.content,
                            )
                        },
                    )
                    add(
                        GlasmioHeaderAction(
                            key = "add",
                            visualKey = "add",
                            contentDescription = newEventDesc,
                            onClick = onOpenNewItem,
                        ) {
                            SfIcon(
                                systemName = "plus",
                                contentDescription = newEventDesc,
                                size = 23.dp,
                                tint = colors.content,
                            )
                        },
                    )
                },
            )

            Box(modifier = Modifier.fillMaxSize()) {
                // 顶部渐进模糊软遮罩
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusTop + 72.dp)
                        .align(Alignment.TopCenter)
                        .progressiveBlurBackdrop(
                            backdrop = backdrop,
                            active = true,
                            alpha = { topBlurAlpha },
                        ),
                )

                // 顶部悬浮液态玻璃导航栏（原生原地变形动画）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    GlasmioInlineHeaderGroup(group = leadingHeaderGroup)
                    GlasmioInlineHeaderGroup(group = trailingHeaderGroup)
                }

                // 底部悬浮液态玻璃操作栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    GlasmioButton(
                        onClick = onJumpToday,
                        style = GlassSurfaceStyle.Navigation,
                        modifier = Modifier.height(46.dp),
                    ) {
                        Text(
                            text = todayLabel,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.content,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }

                    GlasmioToolbarActionGroup(
                        style = GlasmioToolbarActionStyle.Merged,
                    ) {
                        GlasmioIconButton(
                            onClick = onOpenCalendarsDrawer,
                            style = GlassSurfaceStyle.Navigation,
                            size = 46.dp,
                        ) {
                            SfIcon(
                                systemName = "calendar",
                                contentDescription = calendarsLabel,
                                size = 23.dp,
                                tint = colors.content,
                            )
                        }
                        GlasmioIconButton(
                            onClick = onOpenInbox,
                            style = GlassSurfaceStyle.Navigation,
                            size = 46.dp,
                        ) {
                            SfIcon(
                                systemName = "tray",
                                contentDescription = inboxLabel,
                                size = 23.dp,
                                tint = colors.content,
                            )
                        }
                    }
                }

                // 使用原生 GlasmioCascadingMenu，保留按钮到菜单液态玻璃形变、长按拖拽形变与左侧固定打勾槽位
                if (showViewModeMenu && viewLevel != CalendarViewLevel.YEAR) {
                    val menuItems = if (viewLevel == CalendarViewLevel.DAY) {
                        listOf(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.view_mode_single_day),
                                systemName = "day.single",
                                checked = dayDisplay == CalendarDayDisplay.SINGLE_DAY,
                                onClick = { onDayDisplayChange(CalendarDayDisplay.SINGLE_DAY) },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.view_mode_multi_day),
                                systemName = "day.multi",
                                checked = dayDisplay == CalendarDayDisplay.MULTI_DAY,
                                onClick = { onDayDisplayChange(CalendarDayDisplay.MULTI_DAY) },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.view_mode_list),
                                systemName = "day.list",
                                checked = dayDisplay == CalendarDayDisplay.LIST,
                                separatorBefore = true,
                                onClick = { onDayDisplayChange(CalendarDayDisplay.LIST) },
                            ),
                        )
                    } else {
                        listOf(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.view_mode_compact),
                                systemName = "square.grid.2x2",
                                checked = monthMode == CalendarMonthMode.COMPACT,
                                onClick = { onMonthModeChange(CalendarMonthMode.COMPACT) },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.view_mode_stacked),
                                systemName = "rectangle.stack",
                                checked = monthMode == CalendarMonthMode.STACKED,
                                onClick = { onMonthModeChange(CalendarMonthMode.STACKED) },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.view_mode_details),
                                systemName = "rectangle.grid.1x2",
                                checked = monthMode == CalendarMonthMode.DETAILS,
                                onClick = { onMonthModeChange(CalendarMonthMode.DETAILS) },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.view_mode_list),
                                systemName = "list.bullet.below.rectangle",
                                checked = monthMode == CalendarMonthMode.LIST,
                                separatorBefore = true,
                                onClick = { onMonthModeChange(CalendarMonthMode.LIST) },
                            ),
                        )
                    }
                    GlasmioCascadingMenu(
                        anchorBounds = viewModeAnchor.bounds,
                        items = menuItems,
                        title = viewModeTitle,
                        expandedDescription = stringResource(R.string.view_mode_expanded),
                        collapsedDescription = stringResource(R.string.view_mode_collapsed),
                        onDismiss = { showViewModeMenu = false },
                        backdrop = backdrop,
                        menuAnchorState = viewModeAnchor,
                        useAccentIcons = false,
                    )
                }
            }
        },
    )
}

@Composable
private fun YearCalendarScreen(
    focusedYear: Int,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    showLunarCalendar: Boolean,
    pageBg: Color,
    onMonthBoundsMeasured: (YearMonth, Rect) -> Unit,
    onMonthClick: (YearMonth, Rect?) -> Unit,
    onTopBlurActiveChange: (Boolean) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val blurDistPx = with(LocalDensity.current) { 28.dp.toPx() }
    val initialIndex = remember(focusedYear) { yearHeaderEntryIndex(focusedYear) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)

    LaunchedEffect(focusedYear) {
        val target = yearHeaderEntryIndex(focusedYear)
        if (!listState.isScrollInProgress && listState.firstVisibleItemIndex != target) {
            listState.scrollToItem(target)
        }
    }

    val isScrolled by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
        }
    }
    LaunchedEffect(isScrolled) { onTopBlurActiveChange(isScrolled) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeContentFade(
                progress = {
                    if (listState.firstVisibleItemIndex > 0) 1f
                    else (listState.firstVisibleItemScrollOffset / blurDistPx).coerceIn(0f, 1f)
                },
                headerHeight = statusTop + 62.dp,
                headerTop = statusTop,
                solidBackgroundColor = pageBg,
            ),
        contentPadding = PaddingValues(top = statusTop + 76.dp, bottom = 128.dp, start = 18.dp, end = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(
            items = YEAR_LIST_ENTRIES,
            key = { it.key },
            contentType = { if (it is YearListEntry.YearHeader) "yh" else "yq" },
        ) { entry ->
            when (entry) {
                is YearListEntry.YearHeader -> {
                    val isCurrentYear = entry.year == today.year
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = CalendarLocaleFormatter.formatYear(entry.year, locale),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isCurrentYear) CalendarPalette.Red else colors.content,
                            style = NoFontPaddingStyle,
                        )
                        if (showLunarCalendar) {
                            Spacer(Modifier.height(5.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(14.dp)
                                        .height(2.4.dp)
                                        .clip(Capsule())
                                        .background(CalendarPalette.Red),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = LunarCalendarHelper.ganZhiYearName(entry.year),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.secondaryContent,
                                    style = NoFontPaddingStyle,
                                )
                                Spacer(Modifier.width(14.dp))
                                Box(
                                    modifier = Modifier
                                        .width(14.dp)
                                        .height(1.1.dp)
                                        .background(CalendarPalette.Red),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.lunar_first_day),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.secondaryContent,
                                    style = NoFontPaddingStyle,
                                )
                            }
                        }
                    }
                }

                is YearListEntry.QuarterRow -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (entry.startMonth == 10) 120.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        for (offset in 0 until 3) {
                            val ym = YearMonth.of(entry.year, entry.startMonth + offset)
                            MiniMonthGridCard(
                                yearMonth = ym,
                                today = today,
                                firstDayOfWeek = firstDayOfWeek,
                                showLunarCalendar = showLunarCalendar,
                                onBoundsMeasured = { rect -> onMonthBoundsMeasured(ym, rect) },
                                onClick = { rect -> onMonthClick(ym, rect) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Single-Canvas mini month renderer matching iOS 26 Year View:
 * crisp bold digits, red circle on today, thin red underline on 农历初一, thick red bar on 正月初一.
 */
@Composable
private fun MiniMonthGridCard(
    yearMonth: YearMonth,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    showLunarCalendar: Boolean,
    onBoundsMeasured: (Rect) -> Unit,
    onClick: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    val isCurrentMonth = yearMonth == YearMonth.from(today)
    val firstDay = remember(yearMonth) { yearMonth.atDay(1) }
    val leadingBlanks = remember(yearMonth, firstDayOfWeek) {
        val firstDowIndex = firstDayOfWeek.value % 7
        val targetDowIndex = firstDay.dayOfWeek.value % 7
        (targetDowIndex - firstDowIndex + 7) % 7
    }
    val daysInMonth = remember(yearMonth) { yearMonth.lengthOfMonth() }
    val lunarMarkers = remember(yearMonth, showLunarCalendar) {
        if (!showLunarCalendar) IntArray(daysInMonth + 1)
        else IntArray(daysInMonth + 1) { day ->
            if (day == 0) 0 else LunarCalendarHelper.lunarFirstDayType(yearMonth.atDay(day))
        }
    }
    val todayDayInMonth = if (isCurrentMonth) today.dayOfMonth else -1
    val normalArgb = colors.content.toArgb()
    val todayBgColor = CalendarPalette.Red
    val whiteArgb = Color.White.toArgb()
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Column(
        modifier = modifier
            .onGloballyPositioned { coords ->
                cardCoords = coords
                if (coords.isAttached) {
                    onBoundsMeasured(coords.boundsInRoot())
                }
            }
            .clip(ContinuousRoundedRectangle(10.dp))
            .clickable {
                val rect = cardCoords?.takeIf { it.isAttached }?.boundsInRoot()
                onClick(rect)
            }
            .padding(vertical = 2.dp),
    ) {
        Text(
            text = CalendarLocaleFormatter.formatMonthShort(yearMonth.monthValue, locale),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = if (isCurrentMonth) CalendarPalette.Red else colors.content,
            style = NoFontPaddingStyle,
            modifier = Modifier.padding(bottom = 6.dp),
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(102.dp),
        ) {
            val cellW = size.width / 7f
            val cellH = size.height / 6f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
                textSize = (cellW * 0.56f).coerceIn(16f, 25f)
            }
            val fm = paint.fontMetrics
            val baselineOffset = -(fm.ascent + fm.descent) / 2f

            for (day in 1..daysInMonth) {
                val idx = leadingBlanks + day - 1
                val row = idx / 7
                val col = idx % 7
                val cx = col * cellW + cellW / 2f
                val cy = row * cellH + cellH / 2f
                val isTodayCell = day == todayDayInMonth

                if (isTodayCell) {
                    val radius = (minOf(cellW, cellH) * 0.54f)
                    drawCircle(
                        color = todayBgColor,
                        radius = radius,
                        center = androidx.compose.ui.geometry.Offset(cx, cy),
                    )
                    paint.color = whiteArgb
                } else {
                    paint.color = normalArgb
                }

                drawContext.canvas.nativeCanvas.drawText(
                    day.toString(),
                    cx,
                    cy + baselineOffset,
                    paint,
                )

                val marker = lunarMarkers[day]
                if (marker > 0 && !isTodayCell) {
                    val lineW = cellW * 0.72f
                    val lineH = if (marker == 2) 2.3.dp.toPx() else 1.05.dp.toPx()
                    val lineY = cy + cellH * 0.42f
                    drawRoundRect(
                        color = todayBgColor,
                        topLeft = androidx.compose.ui.geometry.Offset(cx - lineW / 2f, lineY),
                        size = androidx.compose.ui.geometry.Size(lineW, lineH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(lineH / 2f, lineH / 2f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthCalendarScreen(
    repository: CalendarRepository,
    focusedYearMonth: YearMonth,
    selectedDate: LocalDate,
    monthMode: CalendarMonthMode,
    today: LocalDate,
    showLunarCalendar: Boolean,
    showWeekNumbers: Boolean,
    firstDayOfWeek: DayOfWeek,
    pageBg: Color,
    onSelectDate: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onFocusedYearMonthChange: (YearMonth) -> Unit,
    onOpenEventDetail: (CalendarEventItem) -> Unit,
    onOpenReminderDetail: (CalendarReminderItem) -> Unit,
    onTopBlurActiveChange: (Boolean) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    val headers = remember(firstDayOfWeek, locale) {
        CalendarLocaleFormatter.weekdayNarrowHeaders(firstDayOfWeek, locale)
    }
    val scheduleIndex = rememberMonthScheduleIndex(repository)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 60.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = CalendarLocaleFormatter.formatMonthFull(focusedYearMonth.monthValue, locale),
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = colors.content,
                style = NoFontPaddingStyle,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 3.dp),
        ) {
            if (showWeekNumbers) {
                Spacer(Modifier.width(24.dp))
            }
            headers.forEach { (dow, label) ->
                val isWeekend = dow == DayOfWeek.SUNDAY || dow == DayOfWeek.SATURDAY
                Text(
                    text = label,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isWeekend) colors.secondaryContent else colors.content,
                    textAlign = TextAlign.Center,
                    style = NoFontPaddingStyle,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)

        // 模式切换平滑动画（不包裹 animateContentSize，避免滚动时触发额外布局重测）
        AnimatedContent(
            targetState = monthMode,
            transitionSpec = {
                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            },
            modifier = Modifier.fillMaxSize(),
            label = "MonthModeTransition",
        ) { currentMode ->
            if (currentMode == CalendarMonthMode.LIST) {
                MonthListSplitView(
                    repository = repository,
                    scheduleIndex = scheduleIndex,
                    focusedYearMonth = focusedYearMonth,
                    selectedDate = selectedDate,
                    today = today,
                    showLunarCalendar = showLunarCalendar,
                    showWeekNumbers = showWeekNumbers,
                    firstDayOfWeek = firstDayOfWeek,
                    pageBg = pageBg,
                    onSelectDate = onSelectDate,
                    onOpenDay = onOpenDay,
                    onFocusedYearMonthChange = onFocusedYearMonthChange,
                    onOpenEventDetail = onOpenEventDetail,
                    onOpenReminderDetail = onOpenReminderDetail,
                    onTopBlurActiveChange = onTopBlurActiveChange,
                )
            } else {
                ContinuousMonthScrollView(
                    scheduleIndex = scheduleIndex,
                    focusedYearMonth = focusedYearMonth,
                    selectedDate = selectedDate,
                    monthMode = currentMode,
                    today = today,
                    showLunarCalendar = showLunarCalendar,
                    showWeekNumbers = showWeekNumbers,
                    firstDayOfWeek = firstDayOfWeek,
                    pageBg = pageBg,
                    onSelectDate = { date -> onOpenDay(date) },
                    onFocusedYearMonthChange = onFocusedYearMonthChange,
                    onOpenEventDetail = onOpenEventDetail,
                    onOpenReminderDetail = onOpenReminderDetail,
                    onTopBlurActiveChange = onTopBlurActiveChange,
                )
            }
        }
    }
}

@Composable
private fun ContinuousMonthScrollView(
    scheduleIndex: MonthScheduleIndex,
    focusedYearMonth: YearMonth,
    selectedDate: LocalDate,
    monthMode: CalendarMonthMode,
    today: LocalDate,
    showLunarCalendar: Boolean,
    showWeekNumbers: Boolean,
    firstDayOfWeek: DayOfWeek,
    pageBg: Color,
    onSelectDate: (LocalDate) -> Unit,
    onFocusedYearMonthChange: (YearMonth) -> Unit,
    onOpenEventDetail: (CalendarEventItem) -> Unit,
    onOpenReminderDetail: (CalendarReminderItem) -> Unit,
    onTopBlurActiveChange: (Boolean) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    val dataset = remember(firstDayOfWeek) { buildMonthScrollDataset(firstDayOfWeek) }
    val initialIndex = remember(dataset) { dataset.monthHeaderIndexMap[focusedYearMonth] ?: 0 }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    var lastEmittedMonth by remember { mutableStateOf(focusedYearMonth) }

    // 仅在外部跳转（例如点击“今天”或从年视图进入）时定位，避免与用户手势抢滚动
    LaunchedEffect(focusedYearMonth, dataset) {
        if (focusedYearMonth != lastEmittedMonth && !listState.isScrollInProgress) {
            lastEmittedMonth = focusedYearMonth
            dataset.monthHeaderIndexMap[focusedYearMonth]?.let { listState.scrollToItem(it) }
        }
    }

    LaunchedEffect(listState, dataset) {
        snapshotFlow {
            val idx = listState.firstVisibleItemIndex.coerceIn(0, dataset.entries.lastIndex)
            dataset.entries[idx].yearMonth
        }
            .distinctUntilChanged()
            .collect { ym ->
                lastEmittedMonth = ym
                onFocusedYearMonthChange(ym)
            }
    }

    LaunchedEffect(Unit) { onTopBlurActiveChange(true) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeContentFade(
                progress = {
                    if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) 1f else 0f
                },
                headerHeight = 16.dp,
                headerTop = 0.dp,
                solidBackgroundColor = pageBg,
            ),
        contentPadding = PaddingValues(bottom = 104.dp),
    ) {
        items(
            items = dataset.entries,
            key = { it.key },
            contentType = { if (it is MonthScrollEntry.Header) "mh" else "mw" },
        ) { entry ->
            when (entry) {
                is MonthScrollEntry.Header -> {
                    val firstDayCol = remember(entry.yearMonth, firstDayOfWeek) {
                        val firstDowIndex = firstDayOfWeek.value % 7
                        val targetDowIndex = entry.yearMonth.atDay(1).dayOfWeek.value % 7
                        (targetDowIndex - firstDowIndex + 7) % 7
                    }
                    val trailingCols = (6 - firstDayCol).coerceAtLeast(0)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showWeekNumbers) Spacer(Modifier.width(24.dp))
                        if (firstDayCol > 0) Spacer(Modifier.weight(firstDayCol.toFloat()))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = CalendarLocaleFormatter.formatMonthShort(entry.yearMonth.monthValue, locale),
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.content,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                style = NoFontPaddingStyle,
                            )
                        }
                        if (trailingCols > 0) Spacer(Modifier.weight(trailingCols.toFloat()))
                    }
                }

                is MonthScrollEntry.Week -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        MonthWeekRow(
                            week = entry.dates,
                            weekNum = entry.weekNumber,
                            scheduleIndex = scheduleIndex,
                            selectedDate = selectedDate,
                            today = today,
                            monthMode = monthMode,
                            showLunarCalendar = showLunarCalendar,
                            showWeekNumbers = showWeekNumbers,
                            onSelectDate = onSelectDate,
                            onOpenEventDetail = onOpenEventDetail,
                            onOpenReminderDetail = onOpenReminderDetail,
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthListSplitView(
    repository: CalendarRepository,
    scheduleIndex: MonthScheduleIndex,
    focusedYearMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    showLunarCalendar: Boolean,
    showWeekNumbers: Boolean,
    firstDayOfWeek: DayOfWeek,
    pageBg: Color,
    onSelectDate: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onFocusedYearMonthChange: (YearMonth) -> Unit,
    onOpenEventDetail: (CalendarEventItem) -> Unit,
    onOpenReminderDetail: (CalendarReminderItem) -> Unit,
    onTopBlurActiveChange: (Boolean) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val weekFields = remember(firstDayOfWeek) { WeekFields.of(firstDayOfWeek, 1) }
    val pagerState = rememberPagerState(
        initialPage = monthIndexOf(focusedYearMonth),
        pageCount = { TOTAL_MONTH_COUNT },
    )
    var lastEmittedMonth by remember { mutableStateOf(focusedYearMonth) }

    LaunchedEffect(focusedYearMonth) {
        if (focusedYearMonth != lastEmittedMonth && !pagerState.isScrollInProgress) {
            lastEmittedMonth = focusedYearMonth
            pagerState.scrollToPage(monthIndexOf(focusedYearMonth))
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val ym = yearMonthAtIndex(page)
                lastEmittedMonth = ym
                onFocusedYearMonthChange(ym)
                if (YearMonth.from(selectedDate) != ym) {
                    val clampedDay = selectedDate.dayOfMonth.coerceAtMost(ym.lengthOfMonth())
                    onSelectDate(ym.atDay(clampedDay))
                }
            }
    }

    LaunchedEffect(Unit) { onTopBlurActiveChange(false) }

    val currentWeekCount by remember(pagerState, firstDayOfWeek) {
        derivedStateOf {
            monthGridWeeks(yearMonthAtIndex(pagerState.currentPage), firstDayOfWeek).size
        }
    }
    val targetPagerHeight = 56.dp * currentWeekCount + 0.5.dp * (currentWeekCount - 1).coerceAtLeast(0)
    val animatedPagerHeight by animateDpAsState(
        targetValue = targetPagerHeight,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 420f),
        label = "MonthListPagerHeight",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // 上半屏：预加载前后各 1 页，高度按当前月份实际周数（4–6 周）平滑自适应
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            key = { it },
            modifier = Modifier
                .fillMaxWidth()
                .height(animatedPagerHeight),
        ) { page ->
            val ym = remember(page) { yearMonthAtIndex(page) }
            val weeks = remember(ym, firstDayOfWeek) { monthGridWeeks(ym, firstDayOfWeek) }
            Column(modifier = Modifier.fillMaxSize()) {
                weeks.forEachIndexed { index, week ->
                    val firstDate = week.firstOrNull { it != null }
                    val weekNum = remember(firstDate, weekFields) {
                        firstDate?.get(weekFields.weekOfWeekBasedYear())
                    }
                    MonthWeekRow(
                        week = week,
                        weekNum = weekNum,
                        scheduleIndex = scheduleIndex,
                        selectedDate = selectedDate,
                        today = today,
                        monthMode = CalendarMonthMode.LIST,
                        showLunarCalendar = showLunarCalendar,
                        showWeekNumbers = showWeekNumbers,
                        onSelectDate = { date ->
                            if (date == selectedDate) onOpenDay(date) else onSelectDate(date)
                        },
                        onOpenEventDetail = onOpenEventDetail,
                        onOpenReminderDetail = onOpenReminderDetail,
                    )
                    if (index < weeks.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.75.dp, color = colors.separator)

        // 下半屏：选中日期的日程与提醒混排列表（严格对照 07 / 10 / 11 参考图）
        val dayEvents = scheduleIndex.eventsOn(selectedDate)
        val dayReminders = scheduleIndex.remindersOn(selectedDate)
        val agendaListState = rememberLazyListState()

        if (dayEvents.isEmpty() && dayReminders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 84.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.no_events),
                    fontSize = 16.sp,
                    color = colors.secondaryContent,
                )
            }
        } else {
            LazyColumn(
                state = agendaListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .scrollEdgeContentFade(
                        progress = {
                            if (agendaListState.firstVisibleItemIndex > 0) 1f
                            else (agendaListState.firstVisibleItemScrollOffset / blurDistPx).coerceIn(0f, 1f)
                        },
                        headerHeight = 16.dp,
                        headerTop = 0.dp,
                        solidBackgroundColor = pageBg,
                    ),
                contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
            ) {
                items(dayEvents, key = { "ev_${it.id}" }) { event ->
                    val rawColor = scheduleIndex.colorOf(event.calendarId)
                    val accent = softCalendarColor(rawColor, colors.isDark)
                    val isReadOnly = scheduleIndex.isReadOnly(event.calendarId)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenEventDetail(event) }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isReadOnly && event.allDay) {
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
                                    .height(38.dp)
                                    .clip(ContinuousRoundedRectangle(2.dp))
                                    .background(accent),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = event.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (event.location.isNotBlank()) {
                                Text(
                                    text = event.location,
                                    fontSize = 13.sp,
                                    color = colors.secondaryContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        if (event.allDay) {
                            Text(
                                text = stringResource(R.string.all_day),
                                fontSize = 14.sp,
                                color = colors.content,
                                textAlign = TextAlign.End,
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = CalendarLocaleFormatter.formatTimeShort(event.startTime, locale),
                                    fontSize = 14.sp,
                                    color = colors.content,
                                )
                                Text(
                                    text = CalendarLocaleFormatter.formatTimeShort(event.endTime, locale),
                                    fontSize = 14.sp,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        thickness = 0.5.dp,
                        color = colors.separator,
                    )
                }

                items(dayReminders, key = { "rem_${it.id}" }) { reminder ->
                    val checkView = androidx.compose.ui.platform.LocalView.current
                    val targetRing = if (reminder.isCompleted) {
                        CalendarPalette.Blue.copy(alpha = 0.85f)
                    } else if (reminder.isUrgent) {
                        CalendarPalette.Red
                    } else {
                        CalendarPalette.Blue
                    }
                    val ringColor by androidx.compose.animation.animateColorAsState(
                        targetValue = targetRing,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
                        label = "calRemRing",
                    )
                    val dotFill by animateFloatAsState(
                        targetValue = if (reminder.isCompleted) 1f else 0f,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
                        label = "calRemDot",
                    )
                    val titleColor = if (reminder.isCompleted) colors.tertiaryContent else colors.content
                    val timeColor = if (reminder.isCompleted) colors.tertiaryContent else colors.secondaryContent

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenReminderDetail(reminder) }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .border(width = 2.dp, color = ringColor, shape = CircleShape)
                                .clickable {
                                    checkView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                    repository.toggleReminderCompleted(reminder.id)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (dotFill > 0.01f) {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .graphicsLayer {
                                            val s = dotFill.coerceAtLeast(0f)
                                            scaleX = s
                                            scaleY = s
                                            alpha = dotFill.coerceIn(0f, 1f)
                                        }
                                        .clip(CircleShape)
                                        .background(ringColor),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = reminder.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (reminder.hasTime && reminder.time != null) {
                                CalendarLocaleFormatter.formatTimeShort(reminder.time, locale)
                            } else {
                                stringResource(R.string.all_day)
                            },
                            fontSize = 14.sp,
                            color = timeColor,
                            textAlign = TextAlign.End,
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        thickness = 0.5.dp,
                        color = colors.separator,
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthWeekRow(
    week: List<LocalDate?>,
    weekNum: Int?,
    scheduleIndex: MonthScheduleIndex,
    selectedDate: LocalDate,
    today: LocalDate,
    monthMode: CalendarMonthMode,
    showLunarCalendar: Boolean,
    showWeekNumbers: Boolean,
    onSelectDate: (LocalDate) -> Unit,
    onOpenEventDetail: (CalendarEventItem) -> Unit,
    onOpenReminderDetail: (CalendarReminderItem) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val rowHeight = when (monthMode) {
        CalendarMonthMode.LIST -> 56.dp
        CalendarMonthMode.COMPACT -> 66.dp
        CalendarMonthMode.STACKED -> 82.dp
        CalendarMonthMode.DETAILS -> 122.dp
    }
    val reminderBarColor = if (colors.isDark) CalendarPalette.ReminderBarDark else CalendarPalette.ReminderBarLight
    val reminderDotColor = if (colors.isDark) CalendarPalette.ReminderDotDark else CalendarPalette.ReminderDotLight
    val detailChipBg = if (colors.isDark) CalendarPalette.DetailChipDark else CalendarPalette.DetailChipLight

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .padding(horizontal = 4.dp),
    ) {
        if (showWeekNumbers) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .padding(top = 8.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (weekNum != null) {
                    Text(
                        text = weekNum.toString(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.tertiaryContent,
                    )
                }
            }
        }

        week.forEach { date ->
            if (date == null) {
                Spacer(Modifier.weight(1f))
            } else {
                val isToday = date == today
                val isSelected = date == selectedDate
                val isWeekend = date.dayOfWeek == DayOfWeek.SUNDAY || date.dayOfWeek == DayOfWeek.SATURDAY
                val events = scheduleIndex.eventsOn(date)
                val reminders = scheduleIndex.remindersOn(date)
                val totalItems = events.size + reminders.size
                val lunarText = if (showLunarCalendar) LunarCalendarHelper.shortLunarDay(date) else ""
                val isLunarFirstOfMonth = lunarText.endsWith("月")

                // 当日使用红色实心圆圈包裹公历数字 + 农历文字（全白字）；非当日选中态使用黑色实心圆圈；所有日期数字加粗
                val circleSize = if (showLunarCalendar) 42.dp else 32.dp
                val circleBg = when {
                    isToday -> CalendarPalette.Red
                    isSelected -> colors.content
                    else -> Color.Transparent
                }
                val dayTextColor = when {
                    isToday -> Color.White
                    isSelected -> if (colors.isDark) Color.Black else Color.White
                    isWeekend -> colors.secondaryContent
                    else -> colors.content
                }
                val lunarTextColor = when {
                    isToday -> Color.White
                    isSelected -> if (colors.isDark) Color.Black.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.9f)
                    isLunarFirstOfMonth -> colors.content
                    else -> colors.secondaryContent
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onSelectDate(date) }
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(circleSize)
                            .clip(CircleShape)
                            .background(circleBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = date.dayOfMonth.toString(),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = dayTextColor,
                                style = NoFontPaddingStyle,
                            )
                            if (showLunarCalendar) {
                                Text(
                                    text = lunarText,
                                    fontSize = 9.5.sp,
                                    fontWeight = if (isLunarFirstOfMonth) FontWeight.SemiBold else FontWeight.Medium,
                                    color = lunarTextColor,
                                    maxLines = 1,
                                    style = NoFontPaddingStyle,
                                )
                                if (isLunarFirstOfMonth && !isSelected && !isToday) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 1.dp)
                                            .width(18.dp)
                                            .height(1.5.dp)
                                            .background(CalendarPalette.Red),
                                    )
                                }
                            }
                        }
                    }

                    when (monthMode) {
                        CalendarMonthMode.COMPACT, CalendarMonthMode.LIST -> {
                            // 对齐 iOS 日历逻辑（05 / 07 / 10 / 11 参考图）：
                            // 1 条显示圆点；≥2 条按实际事项数量缩放胶囊宽度，并按所属日历色（日程）与中性灰（提醒事项）的实际条目占比分段
                            if (totalItems > 0) {
                                Spacer(Modifier.height(if (monthMode == CalendarMonthMode.LIST) 2.dp else 6.dp))
                                if (totalItems == 1) {
                                    val dotColor = if (events.isNotEmpty()) {
                                        softCalendarColor(scheduleIndex.colorOf(events.first().calendarId), colors.isDark)
                                    } else {
                                        reminderDotColor
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(5.5.dp)
                                            .clip(CircleShape)
                                            .background(dotColor),
                                    )
                                } else {
                                    val barWidthFraction = when (totalItems) {
                                        2 -> 0.30f
                                        3 -> 0.46f
                                        4 -> 0.62f
                                        5 -> 0.74f
                                        else -> 0.84f
                                    }
                                    // 按顺序合并相邻同色分段（日程取日历色，提醒事项统一为中性灰）
                                    val segments = ArrayList<Pair<Color, Int>>(4)
                                    events.forEach { ev ->
                                        val segColor = softCalendarColor(scheduleIndex.colorOf(ev.calendarId), colors.isDark)
                                        if (segments.isNotEmpty() && segments.last().first == segColor) {
                                            val last = segments.last()
                                            segments[segments.lastIndex] = last.first to (last.second + 1)
                                        } else {
                                            segments.add(segColor to 1)
                                        }
                                    }
                                    if (reminders.isNotEmpty()) {
                                        if (segments.isNotEmpty() && segments.last().first == reminderBarColor) {
                                            val last = segments.last()
                                            segments[segments.lastIndex] = last.first to (last.second + reminders.size)
                                        } else {
                                            segments.add(reminderBarColor to reminders.size)
                                        }
                                    }

                                    if (segments.size == 1) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(barWidthFraction)
                                                .height(5.dp)
                                                .clip(Capsule())
                                                .background(segments[0].first),
                                        )
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth(barWidthFraction)
                                                .height(5.dp)
                                                .clip(Capsule()),
                                        ) {
                                            segments.forEach { (segColor, count) ->
                                                Box(
                                                    modifier = Modifier
                                                        .weight(count.toFloat())
                                                        .fillMaxHeight()
                                                        .background(segColor),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        CalendarMonthMode.STACKED -> {
                            // 对照 06-月视图-叠放模式.png：
                            // 单条柔和色条（日程天蓝色 / 提醒事项浅灰色）+ 多于1条时下方居中浅灰小圆点，绝不全部标亮蓝或裁切文字
                            if (totalItems > 0) {
                                Spacer(Modifier.height(6.dp))
                                val hasEvents = events.isNotEmpty()
                                val barColor = if (hasEvents) {
                                    softCalendarColor(scheduleIndex.colorOf(events.first().calendarId), colors.isDark)
                                } else {
                                    reminderBarColor
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp)
                                        .height(5.5.dp)
                                        .clip(Capsule())
                                        .background(barColor),
                                )
                                if (totalItems > 1) {
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(4.5.dp)
                                            .height(6.dp)
                                            .clip(Capsule())
                                            .background(reminderDotColor),
                                    )
                                }
                            }
                        }

                        CalendarMonthMode.DETAILS -> {
                            // 对照 03-月视图-详细信息模式.png：
                            // 最多显示 2 条胶囊标签（日程天蓝底带圆标、提醒事项浅灰底带空心/双环圆圈）+ 底部完整可见的 +N
                            if (totalItems > 0) {
                                Spacer(Modifier.height(3.dp))
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    val shownEvents = events.take(2)
                                    shownEvents.forEach { ev ->
                                        val accent = softCalendarColor(scheduleIndex.colorOf(ev.calendarId), colors.isDark)
                                        val isReadOnly = scheduleIndex.isReadOnly(ev.calendarId)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(19.dp)
                                                .clip(Capsule())
                                                .background(accent.copy(alpha = if (colors.isDark) 0.28f else 0.24f))
                                                .clickable { onOpenEventDetail(ev) }
                                                .padding(horizontal = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(CalendarPalette.Blue),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (isReadOnly) {
                                                    SfIcon("star.fill", null, size = 6.5.dp, tint = Color.White)
                                                }
                                            }
                                            Text(
                                                text = ev.title,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (colors.isDark) accent else CalendarPalette.Blue,
                                                maxLines = 1,
                                                overflow = TextOverflow.Clip,
                                                style = NoFontPaddingStyle,
                                            )
                                        }
                                    }

                                    val remainingSlots = (2 - shownEvents.size).coerceAtLeast(0)
                                    reminders.take(remainingSlots).forEach { rem ->
                                        val ringColor = if (rem.isUrgent) CalendarPalette.Red else CalendarPalette.Blue
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(19.dp)
                                                .clip(Capsule())
                                                .background(detailChipBg)
                                                .clickable { onOpenReminderDetail(rem) }
                                                .padding(horizontal = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                                        ) {
                                            val chipDot by animateFloatAsState(
                                                targetValue = if (rem.isCompleted) 1f else 0f,
                                                animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
                                                label = "calMonthChipDot",
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .border(1.3.dp, ringColor, CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (chipDot > 0.01f) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(5.5.dp)
                                                            .graphicsLayer {
                                                                val s = chipDot.coerceAtLeast(0f)
                                                                scaleX = s
                                                                scaleY = s
                                                                alpha = chipDot.coerceIn(0f, 1f)
                                                            }
                                                            .clip(CircleShape)
                                                            .background(ringColor),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = rem.title,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (rem.isCompleted) colors.tertiaryContent else colors.content,
                                                maxLines = 1,
                                                overflow = TextOverflow.Clip,
                                                style = NoFontPaddingStyle,
                                            )
                                        }
                                    }

                                    if (totalItems > 2) {
                                        Text(
                                            text = "+${totalItems - 2}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.secondaryContent,
                                            textAlign = TextAlign.Center,
                                            style = NoFontPaddingStyle,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 1.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
