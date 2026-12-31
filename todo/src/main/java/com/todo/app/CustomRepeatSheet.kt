package com.todo.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioEditableText
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioSheetState
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

@Composable
internal fun CustomRepeatSheet(
    visible: Boolean,
    startDate: LocalDate,
    initialFrequency: CustomRepeatFrequency,
    initialInterval: Int,
    initialWeekdays: Set<Int>,
    initialMonthDays: Set<Int>,
    initialYearMonths: Set<Int>,
    initialYearDays: Set<Int>,
    initialPatternMode: RepeatPatternMode,
    initialOrdinal: RepeatOrdinal,
    initialWeekdayOption: RepeatWeekdayOption,
    sheetState: GlasmioSheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true),
    onDismiss: () -> Unit,
    onConfirm: (
        frequency: CustomRepeatFrequency,
        interval: Int,
        weekdays: Set<Int>,
        monthDays: Set<Int>,
        yearMonths: Set<Int>,
        yearDays: Set<Int>,
        patternMode: RepeatPatternMode,
        ordinal: RepeatOrdinal,
        weekdayOption: RepeatWeekdayOption,
    ) -> Unit,
) {
    val colors = LocalGlassColors.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    val blurDistPx = with(density) { 24.dp.toPx() }
    val topBarBlurProgress by remember(scrollState, blurDistPx) {
        derivedStateOf { (scrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val imeInsets = WindowInsets.ime
    val isImeVisible by remember(imeInsets, density) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    var wasImeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible) {
            focusManager.clearFocus(force = true)
        }
        wasImeVisible = isImeVisible
    }
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val placeholderText = NewReminderPalette.placeholderText()
    val separatorColor = NewReminderPalette.separatorColor()
    val locale = Locale.getDefault()
    val isZh = locale.language == "zh"

    var frequency by remember { mutableStateOf(initialFrequency) }
    var intervalField by remember { mutableStateOf(TextFieldValue(initialInterval.coerceAtLeast(1).toString())) }
    val parsedInterval = (intervalField.text.toIntOrNull() ?: 1).coerceIn(1, 999)
    var weekdays by remember { mutableStateOf(initialWeekdays) }
    var monthDays by remember { mutableStateOf(initialMonthDays) }
    var yearMonths by remember { mutableStateOf(initialYearMonths) }
    var yearDays by remember { mutableStateOf(initialYearDays) }
    var patternMode by remember { mutableStateOf(initialPatternMode) }
    var ordinal by remember { mutableStateOf(initialOrdinal) }
    var weekdayOption by remember { mutableStateOf(initialWeekdayOption) }
    var frequencyMenuExpanded by remember { mutableStateOf(false) }
    val frequencyMenuAnchor = rememberGlasmioMenuAnchorState()
    val everyFocusRequester = remember { FocusRequester() }
    var everyFocused by remember { mutableStateOf(false) }

    LaunchedEffect(everyFocused) {
        if (everyFocused) {
            intervalField = intervalField.copy(selection = TextRange(intervalField.text.length))
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            frequency = initialFrequency
            val initN = initialInterval.coerceAtLeast(1).toString()
            intervalField = TextFieldValue(initN, selection = TextRange(initN.length))
            weekdays = if (initialWeekdays.isEmpty()) setOf(startDate.dayOfWeek.value) else initialWeekdays
            monthDays = if (initialMonthDays.isEmpty()) setOf(startDate.dayOfMonth) else initialMonthDays
            yearMonths = if (initialYearMonths.isEmpty()) setOf(startDate.monthValue - 1) else initialYearMonths
            yearDays = if (initialYearDays.isEmpty()) setOf(startDate.dayOfMonth) else initialYearDays
            patternMode = initialPatternMode
            ordinal = initialOrdinal
            weekdayOption = initialWeekdayOption
            frequencyMenuExpanded = false
        } else {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
        }
    }

    BackHandler(enabled = visible) {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
        onDismiss()
    }

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            onDismiss()
        },
        sheetState = sheetState,
        title = stringResource(R.string.repeat_custom_title),
        topBarBlurProgress = topBarBlurProgress,
        showGrabber = false,
        topBar = {
            GlasmioSheetTopToolbar(
                title = stringResource(R.string.repeat_custom_title),
                navigation = null,
                actions = {
                    ConfirmationIconButton(
                        onClick = {
                            focusManager.clearFocus(force = true)
                            keyboard?.hide()
                            onConfirm(
                                frequency,
                                parsedInterval,
                                if (frequency == CustomRepeatFrequency.Weekly) weekdays else emptySet(),
                                if (frequency == CustomRepeatFrequency.Monthly && patternMode == RepeatPatternMode.Each) monthDays else emptySet(),
                                if (frequency == CustomRepeatFrequency.Yearly) yearMonths else emptySet(),
                                if (frequency == CustomRepeatFrequency.Yearly && patternMode == RepeatPatternMode.Each) yearDays else emptySet(),
                                if (frequency == CustomRepeatFrequency.Monthly || frequency == CustomRepeatFrequency.Yearly) patternMode else RepeatPatternMode.Each,
                                ordinal,
                                weekdayOption,
                            )
                        }) {
                        ReminderCheckmarkIcon(tint = Color.White, size = 18.dp)
                    }
                },
            )
        },
    ) {
        val safePadding = LocalGlasmioSheetContentPadding.current
        val cardShape = remember { ContinuousRoundedRectangle(26.dp) }
        val summaryText = remember(
            frequency,
            parsedInterval,
            weekdays,
            monthDays,
            yearMonths,
            yearDays,
            patternMode,
            ordinal,
            weekdayOption,
            locale,
        ) {
            buildCustomRepeatDescription(
                frequency = frequency,
                interval = parsedInterval,
                weekdays = if (frequency == CustomRepeatFrequency.Weekly) weekdays else emptySet(),
                monthDays = if (frequency == CustomRepeatFrequency.Monthly && patternMode == RepeatPatternMode.Each) monthDays else emptySet(),
                yearMonths = if (frequency == CustomRepeatFrequency.Yearly) yearMonths else emptySet(),
                yearDays = if (frequency == CustomRepeatFrequency.Yearly && patternMode == RepeatPatternMode.Each) yearDays else emptySet(),
                patternMode = if (frequency == CustomRepeatFrequency.Monthly || frequency == CustomRepeatFrequency.Yearly) patternMode else RepeatPatternMode.Each,
                ordinal = ordinal,
                weekdayOption = weekdayOption,
                locale = locale,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
                .imePadding()
                .padding(
                    top = safePadding.calculateTopPadding() + 12.dp,
                    bottom = safePadding.calculateBottomPadding() + 24.dp,
                )
                .padding(horizontal = 20.dp),
        ) {
            // Main Frequency + Every card
            GlasmioGroupedList(
                modifier = Modifier
                    .fillMaxWidth()
                    .cardClip(cardShape)
                    .glasmioGroupedListBackground(cardShape)
                    .animateContentSize(
                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
                    ),
                framed = false,
            ) {
                // Frequency row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            frequencyMenuExpanded = true
                        }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.repeat_frequency),
                        fontSize = 17.sp,
                        color = colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        Row(
                            modifier = Modifier
                                .glasmioMenuAnchor(
                                    frequencyMenuAnchor,
                                    onOpenMenu = {
                                        focusManager.clearFocus()
                                        keyboard?.hide()
                                        frequencyMenuExpanded = true
                                    },
                                )
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = customFrequencyLabel(frequency, isZh),
                                fontSize = 17.sp,
                                color = secondaryText,
                            )
                            ReminderUpDownChevronIcon(
                                tint = secondaryText,
                                size = 14.dp,
                            )
                        }
                        GlasmioMenu(
                            expanded = frequencyMenuExpanded,
                            onExpandedChange = { frequencyMenuExpanded = it },
                            itemCount = CustomRepeatFrequency.entries.size,
                            backdrop = LocalBlurBackdrop.current,
                            menuAnchorState = frequencyMenuAnchor,
                            externalAnchorBounds = frequencyMenuAnchor.bounds,
                            morphFromAnchor = true,
                            expandFromAnchor = Alignment.End,
                            menuWidth = 220.dp,
                            anchor = {},
                        ) { childBackdrop, close ->
                            CustomRepeatFrequency.entries.forEach { option ->
                                GlasmioMenuItem(
                                    title = customFrequencyLabel(option, isZh),
                                    systemName = if (option == frequency) "checkmark" else null,
                                    backdrop = childBackdrop,
                                    onClick = {
                                        frequency = option
                                        if (option == CustomRepeatFrequency.Weekly && weekdays.isEmpty()) {
                                            weekdays = setOf(startDate.dayOfWeek.value)
                                        }
                                        if (option == CustomRepeatFrequency.Monthly && monthDays.isEmpty()) {
                                            monthDays = setOf(startDate.dayOfMonth)
                                        }
                                        if (option == CustomRepeatFrequency.Yearly) {
                                            if (yearMonths.isEmpty()) yearMonths = setOf(startDate.monthValue - 1)
                                            if (yearDays.isEmpty()) yearDays = setOf(startDate.dayOfMonth)
                                        }
                                        close()
                                    },
                                )
                            }
                        }
                    }
                }

                // Every row — direct trailing numeric input (white in dark mode, black in light mode)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 20.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            intervalField = intervalField.copy(selection = TextRange(intervalField.text.length))
                            everyFocusRequester.requestFocus()
                            keyboard?.show()
                        }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.repeat_every),
                        fontSize = 17.sp,
                        color = colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .widthIn(min = 24.dp, max = 96.dp)
                            .width(IntrinsicSize.Min),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        if (intervalField.text.isEmpty()) {
                            Text(
                                text = "1",
                                fontSize = 17.sp,
                                color = placeholderText,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        GlasmioEditableText(
                            value = intervalField,
                            onValueChange = { next ->
                                val filtered = next.text.filter { it.isDigit() }.take(3)
                                val trimmedLeading = if (filtered.length > 1) filtered.trimStart('0').ifEmpty { "1" } else filtered
                                val safeSelection = TextRange(
                                    next.selection.start.coerceIn(0, trimmedLeading.length),
                                    next.selection.end.coerceIn(0, trimmedLeading.length),
                                )
                                intervalField = TextFieldValue(
                                    text = trimmedLeading,
                                    selection = safeSelection,
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(everyFocusRequester)
                                .onFocusChanged { state ->
                                    everyFocused = state.isFocused
                                    if (state.isFocused) {
                                        intervalField = intervalField.copy(
                                            selection = TextRange(intervalField.text.length),
                                        )
                                    } else {
                                        val normalized = (intervalField.text.toIntOrNull() ?: 1).coerceIn(1, 999).toString()
                                        intervalField = TextFieldValue(normalized, TextRange(normalized.length))
                                    }
                                },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 17.sp,
                                color = colors.content,
                                textAlign = TextAlign.End,
                            ),
                            cursorBrush = SolidColor(accentBlue),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                },
                            ),
                        )
                    }
                }
            }

            // Dynamic natural-language summary footer (fixed two-line minimum/constant height for OnThe
            // wheel scrolling so the selector below never shifts vertically)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { base ->
                        if (patternMode == RepeatPatternMode.OnThe &&
                            (frequency == CustomRepeatFrequency.Monthly || frequency == CustomRepeatFrequency.Yearly)
                        ) {
                            base.height(54.dp)
                        } else {
                            base.heightIn(min = 54.dp)
                        }
                    },
                contentAlignment = Alignment.TopStart,
            ) {
                GlasmioGroupedTableFooter(
                    text = summaryText,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            // Dynamic frequency-specific configuration
            AnimatedVisibility(
                visible = frequency == CustomRepeatFrequency.Weekly ||
                    frequency == CustomRepeatFrequency.Monthly ||
                    frequency == CustomRepeatFrequency.Yearly,
                enter = expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                ) + fadeIn(tween(220)),
                exit = shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                ) + fadeOut(tween(160)),
            ) {
                Column(modifier = Modifier.padding(top = 14.dp)) {
                    when (frequency) {
                        CustomRepeatFrequency.Weekly -> {
                            WeeklyDaysCard(
                                selectedWeekdays = weekdays,
                                onToggleDay = { dayIso ->
                                    val next = if (dayIso in weekdays) weekdays - dayIso else weekdays + dayIso
                                    if (next.isNotEmpty()) weekdays = next
                                },
                                locale = locale,
                                cardShape = cardShape,
                            )
                        }
                        CustomRepeatFrequency.Monthly -> {
                            MonthDayModeAndSelectorSection(
                                patternMode = patternMode,
                                onPatternModeChange = { patternMode = it },
                                selectedDays = monthDays,
                                onToggleDay = { day ->
                                    val next = if (day in monthDays) monthDays - day else monthDays + day
                                    if (next.isNotEmpty()) monthDays = next
                                },
                                maxEnabledDay = 31,
                                ordinal = ordinal,
                                weekdayOption = weekdayOption,
                                onOrdinalChange = { ordinal = it },
                                onWeekdayOptionChange = { weekdayOption = it },
                                isZh = isZh,
                                cardShape = cardShape,
                            )
                        }
                        CustomRepeatFrequency.Yearly -> {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                YearlyMonthsMultiCard(
                                    selectedMonths = yearMonths,
                                    onToggleMonth = { monthIdx ->
                                        val nextMonths = if (monthIdx in yearMonths) {
                                            yearMonths - monthIdx
                                        } else {
                                            yearMonths + monthIdx
                                        }
                                        if (nextMonths.isNotEmpty()) {
                                            yearMonths = nextMonths
                                            val maxPossibleDay = nextMonths.maxOf { m ->
                                                Month.of(m + 1).maxLength()
                                            }
                                            val pruned = yearDays.filter { it <= maxPossibleDay }.toSet()
                                            if (pruned.isNotEmpty()) {
                                                yearDays = pruned
                                            } else {
                                                yearDays = setOf(startDate.dayOfMonth.coerceAtMost(maxPossibleDay))
                                            }
                                        }
                                    },
                                    locale = locale,
                                    cardShape = cardShape,
                                )

                                val maxPossibleDay = yearMonths.ifEmpty { setOf(startDate.monthValue - 1) }
                                    .maxOf { m -> Month.of(m + 1).maxLength() }

                                MonthDayModeAndSelectorSection(
                                    patternMode = patternMode,
                                    onPatternModeChange = { patternMode = it },
                                    selectedDays = yearDays,
                                    onToggleDay = { day ->
                                        if (day <= maxPossibleDay) {
                                            val next = if (day in yearDays) yearDays - day else yearDays + day
                                            if (next.isNotEmpty()) yearDays = next
                                        }
                                    },
                                    maxEnabledDay = maxPossibleDay,
                                    ordinal = ordinal,
                                    weekdayOption = weekdayOption,
                                    onOrdinalChange = { ordinal = it },
                                    onWeekdayOptionChange = { weekdayOption = it },
                                    isZh = isZh,
                                    cardShape = cardShape,
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyDaysCard(
    selectedWeekdays: Set<Int>,
    onToggleDay: (Int) -> Unit,
    locale: Locale,
    cardShape: ContinuousRoundedRectangle,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val separatorColor = NewReminderPalette.separatorColor()
    val days = remember {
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

    GlasmioGroupedList(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .glasmioGroupedListBackground(cardShape),
        framed = false,
    ) {
        days.forEachIndexed { index, dow ->
            val selected = dow.value in selectedWeekdays
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .glasmioGroupedListSeparator(separatorColor, visible = index > 0, horizontalInset = 20.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onToggleDay(dow.value) }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dow.getDisplayName(JavaTextStyle.FULL, locale),
                    fontSize = 17.sp,
                    color = colors.content,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    ReminderCheckmarkIcon(tint = accentBlue, size = 18.dp)
                }
            }
        }
    }
}

/**
 * Shared Monthly & Yearly day rule selector:
 * - Card 1: Mode switcher (`Each` multi-day vs `On the...` ordinal weekday)
 * - Card 2: Either multi-select 1..31 day grid (`Each`) or dual-column iOS wheel (`On the...`)
 */
@Composable
private fun MonthDayModeAndSelectorSection(
    patternMode: RepeatPatternMode,
    onPatternModeChange: (RepeatPatternMode) -> Unit,
    selectedDays: Set<Int>,
    onToggleDay: (Int) -> Unit,
    maxEnabledDay: Int,
    ordinal: RepeatOrdinal,
    weekdayOption: RepeatWeekdayOption,
    onOrdinalChange: (RepeatOrdinal) -> Unit,
    onWeekdayOptionChange: (RepeatWeekdayOption) -> Unit,
    isZh: Boolean,
    cardShape: ContinuousRoundedRectangle,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()

    GlasmioGroupedList(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .glasmioGroupedListBackground(cardShape)
            .animateContentSize(animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f)),
        framed = false,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onPatternModeChange(RepeatPatternMode.Each) }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.repeat_mode_each),
                fontSize = 17.sp,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            if (patternMode == RepeatPatternMode.Each) {
                ReminderCheckmarkIcon(tint = accentBlue, size = 18.dp)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 20.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onPatternModeChange(RepeatPatternMode.OnThe) }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.repeat_mode_on_the),
                fontSize = 17.sp,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            if (patternMode == RepeatPatternMode.OnThe) {
                ReminderCheckmarkIcon(tint = accentBlue, size = 18.dp)
            }
        }

        AnimatedContent(
            targetState = patternMode,
            transitionSpec = {
                fadeIn(tween(200, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(150, easing = FastOutSlowInEasing))
            },
            label = "patternModeContent",
        ) { activeMode ->
            if (activeMode == RepeatPatternMode.Each) {
                // Multi-select 1..31 day grid
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 20.dp)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..31).chunked(7).forEach { rowDays ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            rowDays.forEach { day ->
                                val enabled = day <= maxEnabledDay
                                val isSelected = enabled && day in selectedDays
                                val bg by animateColorAsState(
                                    targetValue = if (isSelected) accentBlue else Color.Transparent,
                                    animationSpec = tween(200),
                                    label = "multiDayBg",
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clickable(
                                            enabled = enabled,
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { onToggleDay(day) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (bg.alpha > 0.01f) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .calendarChip(bg, CircleShape),
                                        )
                                    }
                                    Text(
                                        text = day.toString(),
                                        fontSize = 16.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = when {
                                            !enabled -> secondaryText.copy(alpha = 0.3f)
                                            isSelected -> Color.White
                                            else -> colors.content
                                        },
                                    )
                                }
                            }
                            repeat(7 - rowDays.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                // On the... dual-column wheel picker:
                // Left: first, second, third, fourth, fifth, last
                // Right: Sunday, Monday, Tuesday, Wednesday, Thursday, Friday, Saturday, day, weekday, weekend day
                val ordinals = remember { RepeatOrdinal.entries }
                val weekdayOptions = remember { RepeatWeekdayOption.entries }
                val ordinalLabels = remember(isZh) { ordinals.map { repeatOrdinalLabel(it, isZh) } }
                val weekdayLabels = remember(isZh) { weekdayOptions.map { repeatWeekdayOptionLabel(it, isZh) } }
                val selectionBg = if (colors.isDark) {
                    NewReminderPalette.DarkWheelSelection
                } else {
                    NewReminderPalette.LightWheelSelection
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 20.dp)
                        .height(216.dp)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .calendarChip(selectionBg, Capsule()),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WheelPickerColumn(
                            items = ordinalLabels,
                            selectedIndex = ordinals.indexOf(ordinal).coerceAtLeast(0),
                            onSelectedIndex = { idx -> onOrdinalChange(ordinals[idx]) },
                            wheelHeight = 200.dp,
                            horizontalAlignment = Alignment.End,
                            itemPaddingEnd = 12.dp,
                            modifier = Modifier.weight(0.95f),
                        )
                        WheelPickerColumn(
                            items = weekdayLabels,
                            selectedIndex = weekdayOptions.indexOf(weekdayOption).coerceAtLeast(0),
                            onSelectedIndex = { idx -> onWeekdayOptionChange(weekdayOptions[idx]) },
                            wheelHeight = 200.dp,
                            horizontalAlignment = Alignment.Start,
                            itemPaddingStart = 12.dp,
                            modifier = Modifier.weight(1.25f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YearlyMonthsMultiCard(
    selectedMonths: Set<Int>,
    onToggleMonth: (Int) -> Unit,
    locale: Locale,
    cardShape: ContinuousRoundedRectangle,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()

    GlasmioGroupedList(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .glasmioGroupedListBackground(cardShape),
        framed = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            (0..11).chunked(4).forEach { rowMonths ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowMonths.forEach { monthIdx ->
                        val isSelected = monthIdx in selectedMonths
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) accentBlue else Color.Transparent,
                            animationSpec = tween(200),
                            label = "yearlyMultiMonthBg",
                        )
                        val pattern = stringResource(R.string.copy_repeat_selector_month_pattern)
                        val label = Month.of(monthIdx + 1).let { month ->
                            java.time.format.DateTimeFormatter.ofPattern(pattern, locale).format(month)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .calendarChip(bg, ContinuousRoundedRectangle(12.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onToggleMonth(monthIdx) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) Color.White else colors.content,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}
