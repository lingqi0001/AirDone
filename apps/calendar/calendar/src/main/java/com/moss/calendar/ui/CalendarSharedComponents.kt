package com.moss.calendar.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.moss.calendar.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import io.github.neoruaa.glasmio.core.LocalGlassDimensions
import io.github.neoruaa.glasmio.core.swipeBackExcluded
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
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

@Composable
internal fun sheetScrollBlurProgress(state: ScrollState): Float {
    val distance = with(LocalDensity.current) { 32.dp.toPx().coerceAtLeast(1f) }
    return (state.value / distance).coerceIn(0f, 1f)
}

/**
 * Solid red circular checkmark confirm button with white/hollow checkmark inside,
 * matching iOS 26 Calendar & Todo-reminders' ConfirmationIconButton.
 */
@Composable
fun CalendarConfirmCheckButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp? = null,
    contentDescription: String = stringResource(R.string.action_done),
) {
    GlassSurface(
        modifier = modifier
            .size(size ?: LocalGlassDimensions.current.iconButtonSize)
            .alpha(if (enabled) 1f else 0.42f),
        shape = CircleShape,
        style = GlassSurfaceStyle.Navigation,
        emphasis = GlassEmphasis.Prominent,
        navigationSurfaceColor = CalendarPalette.Red,
        enabled = enabled,
        onClick = onClick,
    ) {
        CompositionLocalProvider(
            LocalGlassColors provides LocalGlassColors.current.copy(content = Color.White),
            LocalContentColor provides Color.White,
            LocalGlassContentColor provides Color.White,
        ) {
            SfIcon(
                systemName = "checkmark",
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/**
 * Top-left close (`xmark`) button with iOS 26 morphing Discard Changes confirmation menu,
 * ported directly from Todo-reminders' DiscardChangesNavigation.
 */
@Composable
fun CalendarDiscardCloseButton(
    hasChanges: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onConfirmDiscard: () -> Unit,
    promptText: String = stringResource(R.string.discard_changes_prompt),
    discardActionText: String = stringResource(R.string.action_discard_changes),
) {
    val colors = LocalGlassColors.current
    val anchor = rememberGlasmioMenuAnchorState()
    val requestClose = { if (hasChanges) onExpandedChange(true) else onConfirmDiscard() }

    Box {
        GlasmioSheetToolbarButton(
            onClick = requestClose,
            modifier = Modifier.glasmioMenuAnchor(anchor, onOpenMenu = requestClose),
        ) {
            SfIcon("xmark", stringResource(R.string.action_cancel))
        }
        GlasmioMenu(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            itemCount = 2,
            menuWidth = 248.dp,
            heightOverride = 114.dp,
            menuAnchorState = anchor,
            externalAnchorBounds = anchor.bounds,
            morphFromAnchor = true,
            expandFromAnchor = Alignment.Start,
            anchor = {},
        ) { _, close ->
            Text(
                text = promptText,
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
                    .clip(CircleShape)
                    .background(
                        if (colors.isDark) Color(0xFF636366).copy(alpha = 0.65f)
                        else Color(0xFFE5E5EA).copy(alpha = 0.85f),
                    )
                    .clickable {
                        close()
                        onConfirmDiscard()
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = discardActionText,
                    color = CalendarPalette.Red,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Custom-drawn authentic Apple iCloud app icon: crisp white rounded-square tile with hairline border
 * and Apple's iconic 3-lobe cloud filled with a sky-blue to vibrant-blue vertical gradient.
 */
@Composable
fun AppleICloudIcon(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    cornerRadius: Dp = 9.dp,
) {
    val colors = GlasmioTheme.colors
    val shape = ContinuousRoundedRectangle(cornerRadius)
    val tileBg = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF4F6FA)))
    val tileBorder = if (colors.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.10f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tileBg)
            .border(0.6.dp, tileBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            fun px(x: Float) = x / 100f * w
            fun py(y: Float) = y / 100f * h

            val cloud = Path().apply {
                moveTo(px(27.5f), py(74.5f))
                lineTo(px(74.5f), py(74.5f))
                cubicTo(px(85.2f), py(74.5f), px(92.0f), py(66.8f), px(92.0f), py(57.5f))
                cubicTo(px(92.0f), py(49.2f), px(86.2f), py(42.2f), px(78.2f), py(40.8f))
                cubicTo(px(77.4f), py(27.4f), px(66.6f), py(18.5f), px(53.2f), py(18.5f))
                cubicTo(px(41.8f), py(18.5f), px(32.2f), py(25.8f), px(29.2f), py(36.2f))
                cubicTo(px(26.6f), py(35.3f), px(23.8f), py(35.2f), px(21.0f), py(36.2f))
                cubicTo(px(14.0f), py(38.6f), px(9.5f), py(45.2f), px(9.5f), py(53.2f))
                cubicTo(px(9.5f), py(65.2f), px(17.2f), py(74.5f), px(27.5f), py(74.5f))
                close()
            }

            drawPath(
                path = cloud,
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF7AD9FF),
                        0.45f to Color(0xFF33A9FB),
                        1.0f to Color(0xFF007AFF),
                    ),
                    startY = py(18.5f),
                    endY = py(75.0f),
                ),
            )
            drawPath(
                path = cloud,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                    start = Offset(px(30f), py(18f)),
                    end = Offset(px(60f), py(52f)),
                ),
            )
        }
    }
}

/**
 * Inline Apple-style month calendar with horizontal swipe month switching
 * and inline Month/Year wheel selector, ported from Todo-reminders' ReminderCalendarGrid.
 */
@Composable
fun CalendarInlineDatePicker(
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    minDate: LocalDate? = null,
    horizontalPadding: Dp = 14.dp,
    cellHeight: Dp = 40.dp,
) {
    val colors = LocalGlassColors.current
    val accent = CalendarPalette.Red
    val secondaryText = colors.secondaryContent
    val locale = Locale.getDefault()
    val isZh = locale.language == "zh"

    var displayedMonth by remember { mutableStateOf(YearMonth.from(selectedDate)) }
    var showMonthYearPicker by remember { mutableStateOf(false) }

    LaunchedEffect(selectedDate) {
        val targetYm = YearMonth.from(selectedDate)
        if (targetYm != displayedMonth) {
            displayedMonth = targetYm
        }
    }

    fun stepMonth(delta: Int) {
        val next = displayedMonth.plusMonths(delta.toLong())
        if (minDate != null && next.isBefore(YearMonth.from(minDate))) return
        displayedMonth = next
    }

    val minYm = minDate?.let { YearMonth.from(it) }
    val canGoPrev = minYm == null || displayedMonth.isAfter(minYm)
    val headerTitle = remember(displayedMonth, isZh) {
        if (isZh) "${displayedMonth.year}年${displayedMonth.monthValue}月"
        else displayedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (showMonthYearPicker) 90f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "calMonthYearChevron",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
    ) {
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
                SfIcon(
                    systemName = "chevron.right",
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .size(13.dp)
                        .rotate(chevronRotation),
                )
            }
            Spacer(Modifier.weight(1f))
            if (!showMonthYearPicker) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                        SfIcon(
                            systemName = "chevron.left",
                            contentDescription = stringResource(R.string.prev_month),
                            tint = if (canGoPrev) accent else secondaryText.copy(alpha = 0.35f),
                            modifier = Modifier.size(16.dp),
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
                        SfIcon(
                            systemName = "chevron.right",
                            contentDescription = stringResource(R.string.next_month),
                            tint = accent,
                            modifier = Modifier.size(16.dp),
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
            label = "calGridVsWheel",
        ) { pickingMonthYear ->
            if (pickingMonthYear) {
                CalendarMonthYearWheelSelector(
                    displayedMonth = displayedMonth,
                    minYearMonth = minYm,
                    onMonthYearChanged = { newYm ->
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
                                onHorizontalDrag = { _, dragAmount -> dragAccumulated += dragAmount },
                            )
                        },
                ) {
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
                        label = "calMonthSlide",
                    ) { month ->
                        val firstOfMonth = month.atDay(1)
                        val leadingEmpty = firstOfMonth.dayOfWeek.value % 7
                        val totalDays = month.lengthOfMonth()
                        val rows = (leadingEmpty + totalDays + 6) / 7
                        val today = LocalDate.now()

                        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            for (row in 0 until rows) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(cellHeight),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for (col in 0 until 7) {
                                        val dayNum = row * 7 + col - leadingEmpty + 1
                                        if (dayNum in 1..totalDays) {
                                            val date = month.atDay(dayNum)
                                            val enabled = minDate == null || !date.isBefore(minDate)
                                            val isSelected = date == selectedDate
                                            val isToday = date == today
                                            val bgColor by animateColorAsState(
                                                targetValue = if (isSelected) accent else Color.Transparent,
                                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                                label = "calDayBg",
                                            )
                                            val circleScale by animateFloatAsState(
                                                targetValue = if (isSelected) 1f else 0.72f,
                                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
                                                label = "calDayScale",
                                            )
                                            val textColor = when {
                                                !enabled -> secondaryText.copy(alpha = 0.32f)
                                                isSelected -> Color.White
                                                isToday -> accent
                                                else -> colors.content
                                            }
                                            val calPickView = androidx.compose.ui.platform.LocalView.current
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(cellHeight)
                                                    .clickable(
                                                        enabled = enabled,
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                    ) {
                                                        if (!isSelected) {
                                                            calPickView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                                        }
                                                        onSelectDate(date)
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (bgColor.alpha > 0.01f) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .graphicsLayer {
                                                                scaleX = circleScale
                                                                scaleY = circleScale
                                                            }
                                                            .clip(CircleShape)
                                                            .background(bgColor),
                                                    )
                                                }
                                                Text(
                                                    text = dayNum.toString(),
                                                    fontSize = 17.sp,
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
private fun CalendarMonthYearWheelSelector(
    displayedMonth: YearMonth,
    minYearMonth: YearMonth?,
    onMonthYearChanged: (YearMonth) -> Unit,
) {
    val locale = Locale.getDefault()
    val isZh = locale.language == "zh"
    val months = remember(isZh) {
        if (isZh) (1..12).map { "${it}月" }
        else Month.entries.map { it.getDisplayName(TextStyle.FULL_STANDALONE, locale) }
    }
    val currentYear = YearMonth.now().year
    val minYear = minOf(minYearMonth?.year ?: (currentYear - 10), displayedMonth.year)
    val maxYear = maxOf(currentYear + 20, displayedMonth.year + 5)
    val years = remember(minYear, maxYear) { (minYear..maxYear).toList() }

    val selectedMonthIdx = (displayedMonth.monthValue - 1).coerceIn(0, 11)
    val selectedYearIdx = years.indexOf(displayedMonth.year).coerceAtLeast(0)
    val selectionColor = if (LocalGlassColors.current.isDark) Color(0xFF38383D) else Color(0xFFE5E5EA)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(206.dp)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(Capsule())
                .background(selectionColor),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CalendarWheelPickerColumn(
                items = months,
                selectedIndex = selectedMonthIdx,
                onSelectedIndex = { idx ->
                    val candidate = YearMonth.of(displayedMonth.year, idx + 1)
                    val resolved = if (minYearMonth != null && candidate.isBefore(minYearMonth)) minYearMonth else candidate
                    onMonthYearChanged(resolved)
                },
                wheelHeight = 192.dp,
                modifier = Modifier.weight(1.3f),
            )
            CalendarWheelPickerColumn(
                items = years.map { if (isZh) "${it}年" else it.toString() },
                selectedIndex = selectedYearIdx,
                onSelectedIndex = { idx ->
                    val candidate = YearMonth.of(years[idx], displayedMonth.monthValue)
                    val resolved = if (minYearMonth != null && candidate.isBefore(minYearMonth)) minYearMonth else candidate
                    onMonthYearChanged(resolved)
                },
                wheelHeight = 192.dp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * iOS cylindrical 3D wheel time picker (5-minute intervals, haptic tick, inertial snap),
 * ported from Todo-reminders' IosTimeWheelPicker.
 */
@Composable
fun CalendarIosTimeWheelPicker(
    time: LocalTime,
    onTimeChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val amLabel = stringResource(R.string.am_label)
    val pmLabel = stringResource(R.string.pm_label)

    val minutes = remember { (0..55 step 5).map { String.format(Locale.US, "%02d", it) } }
    val minuteIdx = ((time.minute + 2) / 5 % 12).coerceIn(0, 11)
    val selectionColor = if (LocalGlassColors.current.isDark) Color(0xFF38383D) else Color(0xFFE5E5EA)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(206.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(Capsule())
                .background(selectionColor),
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
                CalendarWheelPickerColumn(
                    items = hours24,
                    selectedIndex = hourIdx,
                    onSelectedIndex = { newHour -> onTimeChange(LocalTime.of(newHour, minuteIdx * 5)) },
                    circular = true,
                    horizontalAlignment = Alignment.End,
                    itemPaddingEnd = 24.dp,
                    wheelHeight = 192.dp,
                    modifier = Modifier.weight(1f),
                )
                CalendarWheelPickerColumn(
                    items = minutes,
                    selectedIndex = minuteIdx,
                    onSelectedIndex = { newMinIdx -> onTimeChange(LocalTime.of(hourIdx, newMinIdx * 5)) },
                    circular = true,
                    horizontalAlignment = Alignment.Start,
                    itemPaddingStart = 24.dp,
                    wheelHeight = 192.dp,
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
                CalendarWheelPickerColumn(
                    items = hours12,
                    selectedIndex = hourIdx,
                    onSelectedIndex = { newH12Idx ->
                        onTimeChange(LocalTime.of(to24Hour(newH12Idx, isPm), minuteIdx * 5))
                    },
                    circular = true,
                    horizontalAlignment = Alignment.End,
                    itemPaddingEnd = 16.dp,
                    wheelHeight = 192.dp,
                    modifier = Modifier.weight(1f),
                )
                CalendarWheelPickerColumn(
                    items = minutes,
                    selectedIndex = minuteIdx,
                    onSelectedIndex = { newMinIdx ->
                        onTimeChange(LocalTime.of(to24Hour(hourIdx, isPm), newMinIdx * 5))
                    },
                    circular = true,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    wheelHeight = 192.dp,
                    modifier = Modifier.weight(0.9f),
                )
                CalendarWheelPickerColumn(
                    items = amPmItems,
                    selectedIndex = amPmIdx,
                    onSelectedIndex = { newPmIdx ->
                        onTimeChange(LocalTime.of(to24Hour(hourIdx, newPmIdx == 1), minuteIdx * 5))
                    },
                    circular = false,
                    horizontalAlignment = Alignment.Start,
                    itemPaddingStart = 14.dp,
                    wheelHeight = 192.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CalendarWheelPickerColumn(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    circular: Boolean = false,
    wheelHeight: Dp = 192.dp,
    itemHeight: Dp = 34.dp,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    itemPaddingStart: Dp = 0.dp,
    itemPaddingEnd: Dp = 0.dp,
) {
    if (items.isEmpty()) return
    val colors = LocalGlassColors.current
    val secondaryText = colors.secondaryContent
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val itemHeightPx = with(density) { itemHeight.toPx() }

    val loopCount = if (circular && items.size > 1) 400 else 1
    val totalCount = items.size * loopCount
    val centerBlockOffset = if (circular && items.size > 1) (loopCount / 2) * items.size else 0
    val safeSelected = selectedIndex.coerceIn(0, items.lastIndex)

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = centerBlockOffset + safeSelected)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val viewportPadding = ((wheelHeight - itemHeight) / 2f).coerceAtLeast(0.dp)

    LaunchedEffect(safeSelected, totalCount, wheelHeight) {
        val currentMod = listState.firstVisibleItemIndex % items.size
        val needsAlign = currentMod != safeSelected || listState.firstVisibleItemScrollOffset != 0
        if (!listState.isScrollInProgress && needsAlign) {
            val targetIdx = if (circular && items.size > 1) {
                (listState.firstVisibleItemIndex - currentMod) + safeSelected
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
                val closest = visible.minByOrNull { info -> abs((info.offset + info.size / 2) - viewportCenter) }
                (closest?.index ?: listState.firstVisibleItemIndex) % items.size
            }
        }
    }

    val latestOnSelectedIndex by rememberUpdatedState(onSelectedIndex)
    val latestSelected by rememberUpdatedState(safeSelected)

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
                            coroutineScope.launch { listState.animateScrollToItem(virtualIdx) }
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
                    fontSize = 20.sp,
                    fontWeight = if (isCentered) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isCentered) colors.content else secondaryText,
                    maxLines = 1,
                )
            }
        }
    }
}
