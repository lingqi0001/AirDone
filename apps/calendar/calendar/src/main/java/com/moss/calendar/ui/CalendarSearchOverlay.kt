package com.moss.calendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import com.moss.calendar.CalendarLocaleFormatter
import com.moss.calendar.R
import java.util.Locale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moss.calendar.data.CalendarEventItem
import com.moss.calendar.data.CalendarReminderItem
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.data.LunarCalendarHelper
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioSearchToolbar
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val SearchTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun CalendarSearchOverlay(
    visible: Boolean,
    repository: CalendarRepository,
    onDismiss: () -> Unit,
    onJumpToday: () -> Unit,
    onOpenEvent: (CalendarEventItem) -> Unit,
    onOpenReminder: (CalendarReminderItem) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val blurDistPx = with(density) { 24.dp.toPx() }

    var query by remember { mutableStateOf(TextFieldValue("")) }
    var refreshVersion by remember { mutableIntStateOf(0) }

    val pageBg = if (colors.isDark) CalendarPalette.BackgroundDark else CalendarPalette.BackgroundLight

    val trimmedQuery = query.text.trim()
    val results = remember(trimmedQuery, refreshVersion, repository.events.size, repository.reminders.size) {
        if (trimmedQuery.isBlank()) emptyList() else repository.searchAll(trimmedQuery)
    }

    val today = remember { LocalDate.now() }
    val nearestTodayIndex = remember(results, today) {
        if (results.isEmpty()) -1 else results.indices.minByOrNull { idx ->
            abs(ChronoUnit.DAYS.between(results[idx].first, today))
        } ?: -1
    }

    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val showTodayButton = trimmedQuery.isNotEmpty() &&
        results.isNotEmpty() &&
        (!isImeVisible || listState.isScrollInProgress)

    val scrollEdgeProgress by remember(listState, blurDistPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / blurDistPx).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(visible) {
        if (!visible) {
            query = TextFieldValue("")
            keyboard?.hide()
        }
    }

    BackHandler(enabled = visible) {
        keyboard?.hide()
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
    ) {
        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledContent = {
                // 搜索界面始终保持全局白底（深色模式下为纯黑底），彻底消除灰底断层
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(pageBg),
                ) {
                    if (trimmedQuery.isBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { keyboard?.hide() },
                                ),
                        )
                    } else if (results.isEmpty()) {
                        SearchEmptyState(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 32.dp)
                                .padding(top = statusTop + 64.dp),
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdgeContentFade(
                                    progress = { scrollEdgeProgress },
                                    headerHeight = statusTop + 66.dp,
                                    headerTop = statusTop,
                                    solidBackgroundColor = pageBg,
                                ),
                            contentPadding = PaddingValues(top = statusTop + 72.dp, bottom = 104.dp),
                        ) {
                            items(
                                items = results,
                                key = { (date, _) -> date.toEpochDay() },
                            ) { (date, itemsForDate) ->
                                SearchDateGroupSection(
                                    date = date,
                                    isToday = date == today,
                                    items = itemsForDate,
                                    repository = repository,
                                    onOpenEvent = { ev ->
                                        keyboard?.hide()
                                        onOpenEvent(ev)
                                    },
                                    onOpenReminder = { rem ->
                                        keyboard?.hide()
                                        onOpenReminder(rem)
                                    },
                                    onToggleReminder = { reminderId ->
                                        repository.toggleReminderCompleted(reminderId)
                                        refreshVersion++
                                    },
                                )
                            }
                        }
                    }
                }
            },
            overlayContent = {
                val backdrop = LocalGlassBackdrop.current
                Box(modifier = Modifier.fillMaxSize()) {
                    // 顶部渐进模糊软遮罩
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(statusTop + 76.dp)
                            .align(Alignment.TopCenter)
                            .progressiveBlurBackdrop(
                                backdrop = backdrop,
                                active = scrollEdgeProgress > 0f,
                                alpha = { scrollEdgeProgress },
                            ),
                    )

                    // 顶部悬浮液态玻璃搜索栏
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        GlasmioSearchToolbar(
                            query = query,
                            onQueryChange = { query = it },
                            onSearch = { keyboard?.hide() },
                            onCancel = {
                                keyboard?.hide()
                                onDismiss()
                            },
                            cancelLabel = stringResource(R.string.action_cancel),
                            placeholder = stringResource(R.string.action_search),
                            autoFocus = true,
                        )
                    }

                    // 底部悬浮液态玻璃“今天”胶囊按钮（合并 ime 与 navigationBars 避免双重留白）
                    AnimatedVisibility(
                        visible = showTodayButton,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                            .padding(bottom = 16.dp),
                        enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                        exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
                    ) {
                        GlasmioButton(
                            onClick = {
                                if (nearestTodayIndex >= 0) {
                                    val alreadyAtNearest =
                                        listState.firstVisibleItemIndex == nearestTodayIndex &&
                                            listState.firstVisibleItemScrollOffset == 0
                                    if (alreadyAtNearest) {
                                        onJumpToday()
                                    } else {
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(nearestTodayIndex)
                                        }
                                    }
                                } else {
                                    onJumpToday()
                                }
                            },
                            style = GlassSurfaceStyle.Navigation,
                        ) {
                            Text(
                                text = stringResource(R.string.today),
                                color = colors.content,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun SearchEmptyState(modifier: Modifier = Modifier) {
    val colors = GlasmioTheme.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SfIcon(
            systemName = "magnifyingglass",
            contentDescription = null,
            size = 52.dp,
            tint = colors.secondaryContent.copy(alpha = 0.72f),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.no_events),
            color = colors.content,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.search_no_results_hint),
            color = colors.secondaryContent,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SearchDateGroupSection(
    date: LocalDate,
    isToday: Boolean,
    items: List<Any>,
    repository: CalendarRepository,
    onOpenEvent: (CalendarEventItem) -> Unit,
    onOpenReminder: (CalendarReminderItem) -> Unit,
    onToggleReminder: (String) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val locale = Locale.getDefault()
    val dateTitle = remember(date, locale) { CalendarLocaleFormatter.formatDateWithWeekdayDot(date) }
    val lunarSubtitle = remember(date, locale) {
        if (CalendarLocaleFormatter.isChinese(locale)) LunarCalendarHelper.fullLunarMonthDay(date) else ""
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.groupedBackground)
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = dateTitle,
                color = if (isToday) CalendarPalette.Red else colors.content,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (lunarSubtitle.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = lunarSubtitle,
                    color = colors.secondaryContent,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
        }

        items.forEachIndexed { index, entry ->
            when (entry) {
                is CalendarEventItem -> {
                    val accentColor = repository.calendarById(entry.calendarId)?.color ?: CalendarPalette.Blue
                    SearchEventRow(
                        event = entry,
                        accentColor = accentColor,
                        onClick = { onOpenEvent(entry) },
                    )
                }

                is CalendarReminderItem -> {
                    SearchReminderRow(
                        reminder = entry,
                        onClick = { onOpenReminder(entry) },
                        onToggleCompleted = { onToggleReminder(entry.id) },
                    )
                }
            }
            if (index < items.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 36.dp),
                    thickness = 0.5.dp,
                    color = colors.separator,
                )
            }
        }
    }
}

@Composable
private fun SearchEventRow(
    event: CalendarEventItem,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val allDayText = stringResource(R.string.all_day)
    val timeLabel = remember(event.allDay, event.startTime, event.endTime, allDayText) {
        if (event.allDay) {
            allDayText
        } else {
            "${event.startTime.format(SearchTimeFormatter)}\n${event.endTime.format(SearchTimeFormatter)}"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = event.title,
            color = colors.content,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = timeLabel,
            color = colors.secondaryContent,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun SearchReminderRow(
    reminder: CalendarReminderItem,
    onClick: () -> Unit,
    onToggleCompleted: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val timeText = remember(reminder.hasTime, reminder.time) {
        if (reminder.hasTime) reminder.time?.format(SearchTimeFormatter).orEmpty() else ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val searchRemView = androidx.compose.ui.platform.LocalView.current
        val searchRemFill by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (reminder.isCompleted) 1f else 0f,
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.68f, stiffness = 460f),
            label = "searchRemFill",
        )
        val searchRemRing by androidx.compose.animation.animateColorAsState(
            targetValue = if (reminder.isCompleted) CalendarPalette.Blue else colors.secondaryContent.copy(alpha = 0.65f),
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 440f),
            label = "searchRemRing",
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        searchRemView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        onToggleCompleted()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .border(1.8.dp, searchRemRing, CircleShape),
            )
            if (searchRemFill > 0.01f) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            val s = searchRemFill.coerceAtLeast(0f)
                            scaleX = s
                            scaleY = s
                            alpha = searchRemFill.coerceIn(0f, 1f)
                        }
                        .clip(CircleShape)
                        .background(CalendarPalette.Blue),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("checkmark", stringResource(R.string.completed), size = 13.dp, tint = Color.White)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = reminder.title,
            color = if (reminder.isCompleted) colors.secondaryContent else colors.content,
            fontSize = 16.sp,
            textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (timeText.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            Text(
                text = timeText,
                color = colors.secondaryContent,
                fontSize = 13.sp,
                textAlign = TextAlign.End,
            )
        }
    }
}


