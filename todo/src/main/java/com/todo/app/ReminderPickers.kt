package com.todo.app

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.swipeBackExcluded
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

internal object NewReminderPalette {
    val AccentBlue = Color(0xFFD07252)
    val AccentBlueLight = Color(0xFFD07252)
    val DarkPageBackground = Color(0xFF1C1C1E)
    val DarkCardBackground = Color(0xFF2C2C2E)
    val DarkPrimaryText = Color(0xFFFFFFFF)
    val DarkSecondaryText = Color(0xFF98989F)
    val DarkPlaceholderText = Color(0xFF636366)
    val DarkSeparator = Color(0xFF3A3A3C)
    val DarkWheelSelection = Color(0xFF38383D)
    val LightWheelSelection = Color(0xFFE5E5EA)

    @Composable
    fun accentBlue(): Color = if (LocalGlassColors.current.isDark) AccentBlue else AccentBlueLight

    @Composable
    fun secondaryText(): Color {
        val colors = LocalGlassColors.current
        return if (colors.isDark) DarkSecondaryText else colors.secondaryContent
    }

    @Composable
    fun placeholderText(): Color {
        val colors = LocalGlassColors.current
        return if (colors.isDark) DarkPlaceholderText else Color(0xFF8E8E93)
    }

    @Composable
    fun separatorColor(): Color {
        val colors = LocalGlassColors.current
        return if (colors.isDark) DarkSeparator else colors.separator
    }
}

/**
 * Inline Apple-style month calendar with horizontal slide month switching,
 * swipe paging, and an inline Month/Year wheel selector.
 */
@Composable
internal fun ReminderCalendarGrid(
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    minDate: LocalDate? = null,
    horizontalPadding: Dp = 16.dp,
    cellHeight: Dp = 42.dp,
    onDatePicked: (() -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val locale = Locale.getDefault()
    val isZh = locale.language == "zh"

    var displayedMonth by remember { mutableStateOf(YearMonth.from(selectedDate)) }
    var slideDirection by remember { mutableIntStateOf(1) }
    var showMonthYearPicker by remember { mutableStateOf(false) }

    LaunchedEffect(selectedDate) {
        val targetYm = YearMonth.from(selectedDate)
        if (targetYm != displayedMonth) {
            slideDirection = if (targetYm.isAfter(displayedMonth)) 1 else -1
            displayedMonth = targetYm
        }
    }

    fun stepMonth(delta: Int) {
        val next = displayedMonth.plusMonths(delta.toLong())
        if (minDate != null && next.isBefore(YearMonth.from(minDate))) return
        slideDirection = if (delta >= 0) 1 else -1
        displayedMonth = next
    }

    val minYm = minDate?.let { YearMonth.from(it) }
    val canGoPrev = minYm == null || displayedMonth.isAfter(minYm)
    val headerTitle = remember(displayedMonth, locale) {
        val pattern = SharedText.stringForLanguage(R.string.reminder_date_picker_month_year, isZh)
        displayedMonth.format(DateTimeFormatter.ofPattern(pattern, locale))
    }
    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val chevronRotation by animateFloatAsState(
        targetValue = if (showMonthYearPicker) (if (isRtl) -90f else 90f) else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "monthYearChevron",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
    ) {
        // Month/Year Header + < > arrows
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(Capsule())
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { showMonthYearPicker = !showMonthYearPicker }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = headerTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.content,
                )
                ReminderChevronIcon(
                    tint = accentBlue,
                    size = 13.dp,
                    pointingLeft = isRtl,
                    modifier = Modifier.rotate(chevronRotation),
                )
            }
            Spacer(Modifier.weight(1f))
            if (!showMonthYearPicker) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = canGoPrev,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { stepMonth(-1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        ReminderChevronIcon(
                            tint = if (canGoPrev) accentBlue else secondaryText.copy(alpha = 0.35f),
                            size = 16.dp,
                            pointingLeft = !isRtl,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { stepMonth(1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        ReminderChevronIcon(
                            tint = accentBlue,
                            size = 16.dp,
                            pointingLeft = isRtl,
                        )
                    }
                }
            }
        }

        AnimatedContent(
            targetState = showMonthYearPicker,
            transitionSpec = {
                fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(160, easing = FastOutSlowInEasing))
            },
            label = "calendarVsMonthYearPicker",
        ) { pickingMonthYear ->
            if (pickingMonthYear) {
                MonthYearWheelSelector(
                    displayedMonth = displayedMonth,
                    minYearMonth = minYm,
                    onMonthYearChanged = { newYm ->
                        slideDirection = if (newYm.isAfter(displayedMonth)) 1 else -1
                        displayedMonth = newYm
                        val clampedDay = selectedDate.dayOfMonth.coerceAtMost(newYm.lengthOfMonth())
                        var candidate = newYm.atDay(clampedDay)
                        if (minDate != null && candidate.isBefore(minDate)) {
                            candidate = minDate
                        }
                        onSelectDate(candidate)
                    },
                )
            } else {
                var dragAccumulated by remember { mutableFloatStateOf(0f) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .swipeBackExcluded()
                        .pointerInput(displayedMonth, minDate) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragAccumulated = 0f },
                                onDragEnd = {
                                    if (dragAccumulated < -60f) stepMonth(1)
                                    else if (dragAccumulated > 60f) stepMonth(-1)
                                    dragAccumulated = 0f
                                },
                                onDragCancel = { dragAccumulated = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    dragAccumulated += dragAmount
                                },
                            )
                        },
                ) {
                    // Weekday Header: SUN MON TUE WED THU FRI SAT
                    val sundayFirstDays = remember {
                        listOf(
                            DayOfWeek.SUNDAY,
                            DayOfWeek.MONDAY,
                            DayOfWeek.TUESDAY,
                            DayOfWeek.WEDNESDAY,
                            DayOfWeek.THURSDAY,
                            DayOfWeek.FRIDAY,
                            DayOfWeek.SATURDAY,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 6.dp),
                    ) {
                        sundayFirstDays.forEach { dow ->
                            val label = if (isZh) {
                                dow.getDisplayName(TextStyle.NARROW, locale)
                            } else {
                                dow.getDisplayName(TextStyle.SHORT, locale).uppercase(locale)
                            }
                            Text(
                                text = label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = secondaryText,
                            )
                        }
                    }

                    // Month grid with directional horizontal transition
                    AnimatedContent(
                        targetState = displayedMonth,
                        transitionSpec = {
                            val dir = if (targetState.isAfter(initialState)) 1 else -1
                            (slideInHorizontally(
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                initialOffsetX = { fullWidth -> dir * fullWidth / 2 },
                            ) + fadeIn(tween(220))) togetherWith (slideOutHorizontally(
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -dir * fullWidth / 2 },
                            ) + fadeOut(tween(180)))
                        },
                        label = "calendarMonthSlide",
                    ) { month ->
                        val firstOfMonth = month.atDay(1)
                        val leadingEmpty = firstOfMonth.dayOfWeek.value % 7 // Sun = 0, Mon = 1 .. Sat = 6
                        val totalDays = month.lengthOfMonth()
                        val totalCells = leadingEmpty + totalDays
                        val rows = (totalCells + 6) / 7
                        val today = LocalDate.now()

                        Column(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        ) {
                            for (row in 0 until rows) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(cellHeight),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for (col in 0 until 7) {
                                        val cellIdx = row * 7 + col
                                        val dayNum = cellIdx - leadingEmpty + 1
                                        if (dayNum in 1..totalDays) {
                                            val date = month.atDay(dayNum)
                                            val enabled = minDate == null || !date.isBefore(minDate)
                                            val isSelected = date == selectedDate
                                            val isToday = date == today
                                            val bgColor by animateColorAsState(
                                                targetValue = if (isSelected) accentBlue else Color.Transparent,
                                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                                label = "dayBg",
                                            )
                                            val circleScale by animateFloatAsState(
                                                targetValue = if (isSelected) 1f else 0.72f,
                                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                                label = "dayScale",
                                            )
                                            val textColor = when {
                                                !enabled -> secondaryText.copy(alpha = 0.32f)
                                                isSelected -> Color.White
                                                isToday -> accentBlue
                                                else -> colors.content
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(cellHeight)
                                                    .clickable(
                                                        enabled = enabled,
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                    ) {
                                                        onSelectDate(date)
                                                        onDatePicked?.invoke()
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (bgColor.alpha > 0.01f) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .graphicsLayer {
                                                                scaleX = circleScale
                                                                scaleY = circleScale
                                                            }
                                                            .calendarChip(bgColor, CircleShape),
                                                    )
                                                }
                                                Text(
                                                    text = dayNum.toString(),
                                                    fontSize = 18.sp,
                                                    fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = textColor,
                                                )
                                            }
                                        } else {
                                            Spacer(Modifier.weight(1f))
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
}

@Composable
private fun MonthYearWheelSelector(
    displayedMonth: YearMonth,
    minYearMonth: YearMonth?,
    onMonthYearChanged: (YearMonth) -> Unit,
) {
    val locale = Locale.getDefault()
    val months = remember(locale) {
        val pattern = SharedText.stringForLanguage(R.string.reminder_date_picker_month, locale.language == "zh")
        val formatter = DateTimeFormatter.ofPattern(pattern, locale)
        Month.values().map(formatter::format)
    }
    val currentYear = YearMonth.now().year
    val minYear = minOf(minYearMonth?.year ?: (currentYear - 10), displayedMonth.year)
    val maxYear = maxOf(currentYear + 20, displayedMonth.year + 5)
    val years = remember(minYear, maxYear) { (minYear..maxYear).toList() }

    val selectedMonthIdx = (displayedMonth.monthValue - 1).coerceIn(0, 11)
    val selectedYearIdx = years.indexOf(displayedMonth.year).coerceAtLeast(0)

    val selectionColor = if (LocalGlassColors.current.isDark) {
        NewReminderPalette.DarkWheelSelection
    } else {
        NewReminderPalette.LightWheelSelection
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .calendarChip(selectionColor, Capsule()),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelPickerColumn(
                items = months,
                selectedIndex = selectedMonthIdx,
                onSelectedIndex = { idx ->
                    val candidate = YearMonth.of(displayedMonth.year, idx + 1)
                    val resolved = if (minYearMonth != null && candidate.isBefore(minYearMonth)) minYearMonth else candidate
                    onMonthYearChanged(resolved)
                },
                wheelHeight = 200.dp,
                modifier = Modifier.weight(1.4f),
            )
            WheelPickerColumn(
                items = years.map { it.toString() },
                selectedIndex = selectedYearIdx,
                onSelectedIndex = { idx ->
                    val targetYear = years[idx]
                    val candidate = YearMonth.of(targetYear, displayedMonth.monthValue)
                    val resolved = if (minYearMonth != null && candidate.isBefore(minYearMonth)) minYearMonth else candidate
                    onMonthYearChanged(resolved)
                },
                wheelHeight = 200.dp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Floating Liquid Glass Calendar Popover for End Date selection.
 * Uses [GlasmioMenu] so its backdrop is sampled from the New Reminder Sheet's [chromeBackdrop].
 */
@Composable
internal fun EndDateGlassCalendarPopover(
    expanded: Boolean,
    onDismiss: () -> Unit,
    anchorBounds: Rect?,
    anchorState: GlasmioMenuAnchorState,
    selectedDate: LocalDate,
    minDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
) {
    val rows = remember(selectedDate) {
        val ym = YearMonth.from(selectedDate)
        val lead = ym.atDay(1).dayOfWeek.value % 7
        ((lead + ym.lengthOfMonth() + 6) / 7).coerceIn(5, 6)
    }
    // Header(44dp) + weekdays(26dp) + rows * 38dp + bottom padding(12dp) + menu vertical padding(20dp)
    val popoverHeight = (44 + 26 + rows * 38 + 16 + 20).dp

    GlasmioMenu(
        expanded = expanded,
        onExpandedChange = { if (!it) onDismiss() },
        itemCount = 6,
        backdrop = LocalBlurBackdrop.current,
        keepAnchorVisible = true,
        fullScreen = true,
        expandFromAnchor = Alignment.End,
        externalAnchorBounds = anchorBounds,
        menuAnchorState = anchorState,
        morphFromAnchor = false,
        menuWidth = 326.dp,
        heightOverride = popoverHeight,
        exportChildBackdrop = false,
        anchor = {},
    ) { _, close ->
        ReminderCalendarGrid(
            selectedDate = selectedDate,
            minDate = minDate,
            onSelectDate = onSelectDate,
            horizontalPadding = 8.dp,
            cellHeight = 38.dp,
            onDatePicked = { close() },
        )
    }
}

/**
 * iOS cylindrical 3D wheel time picker:
 * - Respects system 12-hour vs 24-hour clock format unless explicitly overridden
 * - 5-minute intervals (00, 05, ..., 55)
 * - Unified central capsule highlight (#38383D dark / #E5E5EA light)
 * - Inertial fling + snap + haptic feedback + 3D perspective & alpha falloff
 */
@Composable
internal fun IosTimeWheelPicker(
    time: LocalTime,
    onTimeChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    use24Hour: Boolean? = null,
) {
    val context = LocalContext.current
    val system24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val is24Hour = use24Hour ?: system24Hour
    val locale = Locale.getDefault()
    val amLabel = SharedText.stringForLanguage(R.string.reminder_time_am, locale.language == "zh")
    val pmLabel = SharedText.stringForLanguage(R.string.reminder_time_pm, locale.language == "zh")

    val minutes = remember { (0..55 step 5).map { String.format(Locale.US, "%02d", it) } }
    val minuteIdx = (roundTo5Minutes(time).minute / 5).coerceIn(0, 11)

    val selectionColor = if (LocalGlassColors.current.isDark) {
        NewReminderPalette.DarkWheelSelection
    } else {
        NewReminderPalette.LightWheelSelection
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(216.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Unified selection capsule behind all columns
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .calendarChip(selectionColor, Capsule()),
        )

        if (is24Hour) {
            val hours24 = remember { (0..23).map { String.format(Locale.US, "%02d", it) } }
            val hourIdx = time.hour.coerceIn(0, 23)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WheelPickerColumn(
                    items = hours24,
                    selectedIndex = hourIdx,
                    onSelectedIndex = { newHour ->
                        onTimeChange(LocalTime.of(newHour, minuteIdx * 5))
                    },
                    circular = true,
                    horizontalAlignment = Alignment.End,
                    itemPaddingEnd = 24.dp,
                    modifier = Modifier.weight(1f),
                )
                WheelPickerColumn(
                    items = minutes,
                    selectedIndex = minuteIdx,
                    onSelectedIndex = { newMinIdx ->
                        onTimeChange(LocalTime.of(hourIdx, newMinIdx * 5))
                    },
                    circular = true,
                    horizontalAlignment = Alignment.Start,
                    itemPaddingStart = 24.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            val hours12 = remember { (1..12).map { it.toString() } }
            val isPm = time.hour >= 12
            val hour12Value = when (val h = time.hour % 12) {
                0 -> 12
                else -> h
            }
            val hourIdx = (hour12Value - 1).coerceIn(0, 11)
            val amPmItems = remember(amLabel, pmLabel) { listOf(amLabel, pmLabel) }
            val amPmIdx = if (isPm) 1 else 0

            fun to24Hour(h12Idx: Int, pm: Boolean): Int {
                val h12 = h12Idx + 1
                return when {
                    !pm && h12 == 12 -> 0
                    !pm -> h12
                    pm && h12 == 12 -> 12
                    else -> h12 + 12
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WheelPickerColumn(
                    items = hours12,
                    selectedIndex = hourIdx,
                    onSelectedIndex = { newH12Idx ->
                        onTimeChange(LocalTime.of(to24Hour(newH12Idx, isPm), minuteIdx * 5))
                    },
                    circular = true,
                    horizontalAlignment = Alignment.End,
                    itemPaddingEnd = 16.dp,
                    modifier = Modifier.weight(1f),
                )
                WheelPickerColumn(
                    items = minutes,
                    selectedIndex = minuteIdx,
                    onSelectedIndex = { newMinIdx ->
                        onTimeChange(LocalTime.of(to24Hour(hourIdx, isPm), newMinIdx * 5))
                    },
                    circular = true,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(0.9f),
                )
                WheelPickerColumn(
                    items = amPmItems,
                    selectedIndex = amPmIdx,
                    onSelectedIndex = { newPmIdx ->
                        onTimeChange(LocalTime.of(to24Hour(hourIdx, newPmIdx == 1), minuteIdx * 5))
                    },
                    circular = false,
                    horizontalAlignment = Alignment.Start,
                    itemPaddingStart = 14.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun WheelPickerColumn(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    circular: Boolean = false,
    wheelHeight: Dp = 200.dp,
    itemHeight: Dp = 34.dp,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    itemPaddingStart: Dp = 0.dp,
    itemPaddingEnd: Dp = 0.dp,
) {
    if (items.isEmpty()) return
    val colors = LocalGlassColors.current
    val secondaryText = NewReminderPalette.secondaryText()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val itemHeightPx = with(density) { itemHeight.toPx() }

    val loopCount = if (circular && items.size > 1) 400 else 1
    val totalCount = items.size * loopCount
    val centerBlockOffset = if (circular && items.size > 1) (loopCount / 2) * items.size else 0
    val safeSelected = selectedIndex.coerceIn(0, items.lastIndex)

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = centerBlockOffset + safeSelected,
    )
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    val viewportPadding = ((wheelHeight - itemHeight) / 2f).coerceAtLeast(0.dp)

    // Keep list centered cleanly on initial composition and when selectedIndex changes externally
    LaunchedEffect(safeSelected, totalCount, wheelHeight) {
        val currentMod = listState.firstVisibleItemIndex % items.size
        val needsAlign = currentMod != safeSelected || listState.firstVisibleItemScrollOffset != 0
        if (!listState.isScrollInProgress && needsAlign) {
            val targetIdx = if (circular && items.size > 1) {
                val base = listState.firstVisibleItemIndex - currentMod
                base + safeSelected
            } else {
                safeSelected
            }
            listState.scrollToItem(targetIdx.coerceIn(0, totalCount - 1), scrollOffset = 0)
        }
    }

    val centeredRealIndex by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val visible = layout.visibleItemsInfo
            if (visible.isEmpty()) {
                safeSelected
            } else {
                val viewportCenter = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
                val closest = visible.minByOrNull { info ->
                    abs((info.offset + info.size / 2) - viewportCenter)
                }
                (closest?.index ?: listState.firstVisibleItemIndex) % items.size
            }
        }
    }

    // This effect lives as long as the list state, so it must read the latest callback and
    // selection. Capturing the first composition's values made the minute wheel write back the
    // hour the picker was opened with (e.g. snapping to 18:xx) and vice versa.
    val latestOnSelectedIndex by rememberUpdatedState(onSelectedIndex)
    val latestSelected by rememberUpdatedState(safeSelected)

    // Subtle haptic tick when passing items while scrolling
    LaunchedEffect(listState) {
        snapshotFlow { centeredRealIndex }
            .distinctUntilChanged()
            .drop(1)
            .collect { idx ->
                if (listState.isScrollInProgress) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                if (idx != latestSelected) {
                    latestOnSelectedIndex(idx)
                }
            }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = viewportPadding),
        modifier = modifier.height(wheelHeight),
        horizontalAlignment = horizontalAlignment,
    ) {
        items(totalCount) { virtualIdx ->
            val realIdx = virtualIdx % items.size
            val isCentered = realIdx == centeredRealIndex
            val boxAlignment = when (horizontalAlignment) {
                Alignment.Start -> Alignment.CenterStart
                Alignment.End -> Alignment.CenterEnd
                else -> Alignment.Center
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (realIdx != centeredRealIndex) {
                            coroutineScope.launch {
                                listState.animateScrollToItem(virtualIdx)
                            }
                        }
                    }
                    .padding(start = itemPaddingStart, end = itemPaddingEnd)
                    .graphicsLayer {
                        val layoutInfo = listState.layoutInfo
                        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == virtualIdx }
                        if (itemInfo != null) {
                            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                            val distanceRows = (itemCenter - viewportCenter) / itemHeightPx
                            val clamped = distanceRows.coerceIn(-3.2f, 3.2f)
                            val absDist = abs(clamped)
                            alpha = if (absDist < 0.35f) 1f else (1f - absDist * 0.32f).coerceIn(0.18f, 1f)
                            val scale = if (absDist < 0.25f) 1.02f else (1f - absDist * 0.065f).coerceIn(0.76f, 1f)
                            scaleX = scale
                            scaleY = scale
                            rotationX = if (absDist < 0.12f) 0f else (-clamped * 18f).coerceIn(-58f, 58f)
                            cameraDistance = 14f * density.density
                        } else {
                            alpha = if (isCentered) 1f else 0.45f
                        }
                    },
                contentAlignment = boxAlignment,
            ) {
                Text(
                    text = items[realIdx],
                    fontSize = 21.sp,
                    fontWeight = if (isCentered) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isCentered) colors.content else secondaryText,
                    maxLines = 1,
                )
            }
        }
    }
}
