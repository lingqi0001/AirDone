package com.todo.app

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge
import io.github.neoruaa.glasmio.ui.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class SmartFilterMatchMode(val labelResId: Int) {
    All(R.string.filters_match_all),
    Any(R.string.filters_match_any),
}

internal enum class TagsFilterOption(val labelResId: Int) {
    Off(R.string.filter_option_off),
    AnyTag(R.string.filter_tags_any_tag),
    AnySelectedTags(R.string.filter_tags_any_selected),
    AllSelectedTags(R.string.filter_tags_all_selected),
    NoTags(R.string.filter_tags_no_tags),
}

internal enum class DateFilterOption(val labelResId: Int) {
    Off(R.string.filter_option_off),
    Any(R.string.filter_option_any),
    Today(R.string.filter_date_today),
    OnADate(R.string.filter_date_on),
    BeforeADate(R.string.filter_date_before),
    AfterADate(R.string.filter_date_after),
    SpecifiedRange(R.string.filter_date_specified_range),
    RelativeRange(R.string.filter_date_relative_range),
    NoDate(R.string.filter_date_no_date),
}

internal enum class RelativeDateDirection(val labelResId: Int) {
    InTheNext(R.string.filter_relative_in_the_next),
    InThePast(R.string.filter_relative_in_the_past),
}

internal enum class RelativeDateUnit(val labelResId: Int) {
    Hour(R.string.filter_relative_unit_hour),
    Day(R.string.filter_relative_unit_day),
    Week(R.string.filter_relative_unit_week),
    Month(R.string.filter_relative_unit_month),
    Year(R.string.filter_relative_unit_year),
}

internal enum class TimeFilterOption(val labelResId: Int, val subtitleResId: Int? = null) {
    Off(R.string.filter_option_off),
    Any(R.string.filter_option_any),
    Morning(R.string.filter_time_morning, R.string.filter_time_morning_range),
    Afternoon(R.string.filter_time_afternoon, R.string.filter_time_afternoon_range),
    Evening(R.string.filter_time_evening, R.string.filter_time_evening_range),
    Night(R.string.filter_time_night, R.string.filter_time_night_range),
    NoTime(R.string.filter_time_no_time),
}

internal enum class LocationFilterOption(val labelResId: Int) {
    Off(R.string.filter_option_off),
    Specific(R.string.filter_location_specific),
    NoLocation(R.string.filter_location_no_location),
}

internal enum class FlagFilterOption(val labelResId: Int) {
    Off(R.string.filter_option_off),
    Flagged(R.string.filter_flag_flagged),
    NotFlagged(R.string.filter_flag_not_flagged),
}

internal enum class PriorityFilterOption(val labelResId: Int) {
    Off(R.string.filter_option_off),
    Any(R.string.filter_option_any),
    Low(R.string.priority_low),
    Medium(R.string.priority_medium),
    High(R.string.priority_high),
    NoPriority(R.string.filter_priority_no_priority),
}

internal enum class ListsFilterOption(val labelResId: Int) {
    Off(R.string.filter_option_off),
    Include(R.string.filter_lists_include),
    Exclude(R.string.filter_lists_exclude),
}

internal data class SmartListFiltersState(
    val matchMode: SmartFilterMatchMode = SmartFilterMatchMode.All,
    val tags: TagsFilterOption = TagsFilterOption.Off,
    val includedTags: List<String> = emptyList(),
    val excludedTags: List<String> = emptyList(),
    val date: DateFilterOption = DateFilterOption.Off,
    val includePastDue: Boolean = false,
    val dateFromEpochDay: Long = LocalDate.now().toEpochDay(),
    val dateToEpochDay: Long = LocalDate.now().toEpochDay(),
    val relativeDirection: RelativeDateDirection = RelativeDateDirection.InTheNext,
    val relativeAmount: Int = 1,
    val relativeUnit: RelativeDateUnit = RelativeDateUnit.Day,
    val time: TimeFilterOption = TimeFilterOption.Off,
    val location: LocationFilterOption = LocationFilterOption.Off,
    val locationPreset: ReminderLocationPreset = ReminderLocationPreset.None,
    val locationName: String = "",
    val flag: FlagFilterOption = FlagFilterOption.Off,
    val priority: PriorityFilterOption = PriorityFilterOption.Off,
    val lists: ListsFilterOption = ListsFilterOption.Off,
    val selectedListIds: List<String> = emptyList(),
)

private enum class FilterKind {
    Tags,
    Date,
    Time,
    Location,
    Flag,
    Priority,
    Lists,
}

private val SmartListFilterKinds = listOf(
    FilterKind.Tags, FilterKind.Date, FilterKind.Time,
    FilterKind.Location, FilterKind.Flag, FilterKind.Priority, FilterKind.Lists,
)

private enum class TagChipSelectionState {
    Unselected,
    Included,
    Excluded,
}

private enum class RangeEndpoint {
    From,
    To,
}

@Composable
internal fun SmartListFiltersSheet(
    visible: Boolean,
    initialFilters: SmartListFiltersState,
    existingTags: List<String> = emptyList(),
    availableLists: List<UserList> = emptyList(),
    onDismissRequest: () -> Unit,
    onConfirm: (SmartListFiltersState) -> Unit,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val topBarBlurProgress = rememberGlasmioHeaderScrollEdge(listState)

    var draft by remember { mutableStateOf(initialFilters) }
    var discardMenuExpanded by remember { mutableStateOf(false) }
    val xmarkMenuAnchor = rememberGlasmioMenuAnchorState()
    val hasChanges = draft != initialFilters

    val tagPrefs = remember(context) { context.getSharedPreferences("reminder_tag_catalog", Context.MODE_PRIVATE) }
    var pendingCatalogTags by remember(visible) { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(visible, initialFilters) {
        if (visible) {
            draft = initialFilters
            pendingCatalogTags = emptySet()
            discardMenuExpanded = false
        }
    }

    val title = stringResource(R.string.filters_title)

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        title = title,
        topBarBlurProgress = topBarBlurProgress,
        showGrabber = false,
        onDismissAttempt = if (hasChanges) {
            { if (!discardMenuExpanded) discardMenuExpanded = true }
        } else null,
        topBar = {
            GlasmioSheetTopToolbar(
                title = title,
                navigation = {
                    Box {
                        GlasmioSheetToolbarButton(
                            onClick = {
                                if (hasChanges) discardMenuExpanded = true else onDismissRequest()
                            },
                            modifier = Modifier.glasmioMenuAnchor(
                                xmarkMenuAnchor,
                                onOpenMenu = {
                                    if (hasChanges) discardMenuExpanded = true else onDismissRequest()
                                },
                            ),
                        ) {
                            SfIcon("xmark", stringResource(R.string.action_close))
                        }
                        GlasmioMenu(
                            expanded = discardMenuExpanded,
                            onExpandedChange = { discardMenuExpanded = it },
                            itemCount = 2,
                            menuWidth = 216.dp,
                            heightOverride = 114.dp,
                            menuAnchorState = xmarkMenuAnchor,
                            externalAnchorBounds = xmarkMenuAnchor.bounds,
                            morphFromAnchor = true,
                            expandFromAnchor = Alignment.Start,
                            anchor = {},
                        ) { _, close ->
                            Text(
                                text = stringResource(R.string.discard_filters_title),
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
                                    .swipeActionSurface(if (colors.isDark) Color(0xFF636366).copy(alpha = 0.65f)
                                        else Color(0xFFE5E5EA).copy(alpha = 0.85f), CircleShape)
                                    .clickable {
                                        close()
                                        discardMenuExpanded = false
                                        onDismissRequest()
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.action_discard_changes),
                                    color = Color(0xFFFF3B30),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                },
                actions = {
                    ConfirmationIconButton(
                        onClick = {
                            if (pendingCatalogTags.isNotEmpty()) {
                                val existing = tagPrefs.getStringSet("tags", emptySet()).orEmpty()
                                tagPrefs.edit().putStringSet("tags", existing + pendingCatalogTags).apply()
                            }
                            onConfirm(draft)
                        }) {
                        SfIcon(
                            systemName = "checkmark",
                            contentDescription = stringResource(R.string.action_done),
                            tint = Color.White,
                        )
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        SmartFilterForm(
            draft = draft,
            onUpdateDraft = { draft = it },
            listState = listState,
            contentPadding = PaddingValues(
                top = sheetPadding.calculateTopPadding() + 8.dp,
                bottom = 36.dp,
            ),
            existingTags = existingTags,
            availableLists = availableLists,
            onAddCatalogTag = { pendingCatalogTags = pendingCatalogTags + it },
        )
    }
}

@Composable
internal fun SmartFilterForm(
    draft: SmartListFiltersState,
    onUpdateDraft: (SmartListFiltersState) -> Unit,
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    existingTags: List<String> = emptyList(),
    availableLists: List<UserList> = emptyList(),
    header: (@Composable () -> Unit)? = null,
    onAddCatalogTag: ((String) -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val dataRevision = LocalTodoDataRevision.current
    val tagPrefs = remember(context, dataRevision) {
        context.getSharedPreferences("reminder_tag_catalog", Context.MODE_PRIVATE)
    }
    var catalogTags by remember(dataRevision, tagPrefs) {
        mutableStateOf(tagPrefs.getStringSet("tags", emptySet())?.toSet().orEmpty())
    }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var newTagInput by remember { mutableStateOf(TextFieldValue("")) }
    var showSelectListSheet by remember { mutableStateOf(false) }

    LaunchedEffect(existingTags) {
        val stored = tagPrefs.getStringSet("tags", emptySet())?.toSet().orEmpty()
        val merged = (stored + existingTags)
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotEmpty() }
            .toSet()
        catalogTags = merged
        if (merged != stored) {
            tagPrefs.edit().putStringSet("tags", merged).apply()
        }
    }

    val allAvailableTags = remember(catalogTags, existingTags, draft.includedTags, draft.excludedTags) {
        (catalogTags + existingTags + draft.includedTags + draft.excludedTags)
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    val kinds = SmartListFilterKinds

    fun isEnabled(kind: FilterKind): Boolean = when (kind) {
        FilterKind.Tags -> draft.tags != TagsFilterOption.Off
        FilterKind.Date -> draft.date != DateFilterOption.Off
        FilterKind.Time -> draft.time != TimeFilterOption.Off
        FilterKind.Location -> draft.location != LocationFilterOption.Off
        FilterKind.Flag -> draft.flag != FlagFilterOption.Off
        FilterKind.Priority -> draft.priority != PriorityFilterOption.Off
        FilterKind.Lists -> draft.lists != ListsFilterOption.Off
    }

    val enabledKinds = kinds.filter { isEnabled(it) }
    val otherKinds = kinds.filterNot { isEnabled(it) }
    val hasEnabledFilters = enabledKinds.isNotEmpty()

    LazyColumn(
        state = listState,
        flingBehavior = rememberIosFlingBehavior(),
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (header != null) {
            item(key = "form_header") {
                header()
                Spacer(Modifier.height(16.dp))
            }
        }
        // 顶部 Match Mode 卡片：Include reminders matching [all v] filters.
        item(key = "match_mode") {
            GlasmioGroupedList(
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            R.string.filters_match_prefix,
                        ),
                        fontSize = 16.sp,
                        color = colors.content,
                        maxLines = 1,
                        softWrap = false,
                    )
                    FilterMatchModePill(
                        selected = draft.matchMode,
                        onSelected = { onUpdateDraft(draft.copy(matchMode = it)) },
                    )
                        Text(
                            text = stringResource(R.string.filters_match_suffix),
                            fontSize = 16.sp,
                            color = colors.content,
                            maxLines = 1,
                            softWrap = false,
                        )
                }
            }
        }

        if (hasEnabledFilters) {
            item(key = "enabled_header") {
                FiltersSectionHeader(
                    text = stringResource(R.string.filters_enabled_header),
                    modifier = Modifier.animateItem(),
                )
            }
            val enabledGroups: List<List<FilterKind>> =
                buildList {
                    if (FilterKind.Tags in enabledKinds) add(listOf(FilterKind.Tags))
                    val dateTimeGroup = listOf(FilterKind.Date, FilterKind.Time).filter { it in enabledKinds }
                    if (dateTimeGroup.isNotEmpty()) add(dateTimeGroup)
                    if (FilterKind.Location in enabledKinds) add(listOf(FilterKind.Location))
                    if (FilterKind.Flag in enabledKinds) add(listOf(FilterKind.Flag))
                    if (FilterKind.Priority in enabledKinds) add(listOf(FilterKind.Priority))
                    if (FilterKind.Lists in enabledKinds) add(listOf(FilterKind.Lists))
                }
            enabledGroups.forEachIndexed { index, group ->
                item(key = "enabled_group_${group.joinToString("_") { it.name }}") {
                    Column(modifier = Modifier.animateItem()) {
                        if (index > 0) Spacer(Modifier.height(16.dp))
                        GlasmioGroupedList(
                            modifier = Modifier.padding(horizontal = 20.dp),
                        ) {
                            group.forEachIndexed { innerIdx, kind ->
                                FilterKindContent(
                                    kind = kind,
                                    draft = draft,
                                    onUpdateDraft = onUpdateDraft,
                                    showTopSeparator = innerIdx > 0,
                                    availableTags = allAvailableTags,
                                    availableLists = availableLists,
                                    onRequestAddTag = {
                                        newTagInput = TextFieldValue("")
                                        showAddTagDialog = true
                                    },
                                    onOpenSelectList = { showSelectListSheet = true },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (otherKinds.isNotEmpty()) {
            item(key = "other_header") {
                FiltersSectionHeader(
                    text = stringResource(
                        if (hasEnabledFilters) R.string.filters_other_header
                        else R.string.filters_select_header,
                    ),
                    modifier = Modifier.animateItem(),
                )
            }
            item(key = "other_filters") {
                GlasmioGroupedList(
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = 20.dp),
                ) {
                    otherKinds.forEachIndexed { index, kind ->
                        FilterKindContent(
                            kind = kind,
                            draft = draft,
                            onUpdateDraft = onUpdateDraft,
                            showTopSeparator = index > 0,
                            availableTags = allAvailableTags,
                            availableLists = availableLists,
                            onRequestAddTag = {
                                newTagInput = TextFieldValue("")
                                showAddTagDialog = true
                            },
                            onOpenSelectList = { showSelectListSheet = true },
                        )
                    }
                }
            }
        }
    }

    GlasmioAlertDialog(
        visible = showAddTagDialog,
        onDismissRequest = { showAddTagDialog = false },
        title = stringResource(R.string.filter_add_tag_title),
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_cancel),
                onClick = { showAddTagDialog = false },
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.filter_add_tag_action),
                enabled = newTagInput.text.trim().removePrefix("#").isNotBlank(),
                onClick = {
                    val cleaned = newTagInput.text.trim().removePrefix("#").trim()
                    if (cleaned.isNotEmpty()) {
                        val nextCatalog = catalogTags + cleaned
                        catalogTags = nextCatalog
                        onAddCatalogTag?.invoke(cleaned) ?: tagPrefs.edit().putStringSet("tags", nextCatalog).apply()
                        if (cleaned.lowercase() !in draft.includedTags.map { it.lowercase() }) {
                            onUpdateDraft(
                                draft.copy(
                                    includedTags = draft.includedTags + cleaned,
                                    excludedTags = draft.excludedTags.filterNot { it.equals(cleaned, ignoreCase = true) },
                                ),
                            )
                        }
                    }
                    showAddTagDialog = false
                },
            ),
        ),
    ) {
        val tagFocusRequester = remember { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            withFrameNanos { }
            tagFocusRequester.requestFocus()
            keyboardController?.show()
        }
        GlasmioAlertFieldGroup {
            GlasmioAlertTextField(
                value = newTagInput,
                onValueChange = { newTagInput = it },
                modifier = Modifier.focusRequester(tagFocusRequester),
                placeholder = stringResource(R.string.filter_add_tag_hint),
            )
        }
    }

    SelectListFilterSheet(
        visible = showSelectListSheet,
        userLists = availableLists,
        mode = draft.lists,
        selectedIds = draft.selectedListIds,
        onToggleList = { listId ->
            val next = if (listId in draft.selectedListIds) {
                draft.selectedListIds - listId
            } else {
                draft.selectedListIds + listId
            }
            onUpdateDraft(draft.copy(selectedListIds = next))
        },
        onDismissRequest = { showSelectListSheet = false },
    )
}

@Composable
private fun FiltersSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    ReminderHeaderText(
        text = text,
        color = colors.content,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp, bottom = 10.dp),
    )
}

@Composable
private fun FilterKindContent(
    kind: FilterKind,
    draft: SmartListFiltersState,
    onUpdateDraft: (SmartListFiltersState) -> Unit,
    showTopSeparator: Boolean,
    availableTags: List<String>,
    availableLists: List<UserList>,
    onRequestAddTag: () -> Unit,
    onOpenSelectList: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val iconRed = if (colors.isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)
    val iconBlue = Color(0xFFD07252)
    val iconOrange = if (colors.isDark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
    val iconLightBlue = if (colors.isDark) Color(0xFF64D2FF) else Color(0xFF32ADE6)
    val iconTagsIndigo = Color(0xFF6E7BF2)

    when (kind) {
        FilterKind.Tags -> {
            FilterMenuRow(
                title = stringResource(R.string.filter_tags),
                iconBg = iconTagsIndigo,
                showTopSeparator = showTopSeparator,
                selected = draft.tags,
                items = TagsFilterOption.entries,
                onSelected = { onUpdateDraft(draft.copy(tags = it)) },
                label = { stringResource(it.labelResId) },
                separatorBefore = {
                    it == TagsFilterOption.AnyTag || it == TagsFilterOption.NoTags
                },
                iconContent = {
                    ReminderHashTagIcon(tint = Color.White, size = 16.dp)
                },
            )
            val showTagChips = draft.tags == TagsFilterOption.AnySelectedTags ||
                draft.tags == TagsFilterOption.AllSelectedTags
            AnimatedVisibility(
                visible = showTagChips,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                ) + fadeIn(),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                ) + fadeOut(),
            ) {
                TagsSelectionRow(
                    availableTags = availableTags,
                    includedTags = draft.includedTags,
                    excludedTags = draft.excludedTags,
                    onToggleTag = { tag ->
                        val isInc = draft.includedTags.any { it.equals(tag, ignoreCase = true) }
                        val isExc = draft.excludedTags.any { it.equals(tag, ignoreCase = true) }
                        val nextInc = draft.includedTags.filterNot { it.equals(tag, ignoreCase = true) }
                        val nextExc = draft.excludedTags.filterNot { it.equals(tag, ignoreCase = true) }
                        onUpdateDraft(
                            when {
                                !isInc && !isExc -> draft.copy(includedTags = nextInc + tag, excludedTags = nextExc)
                                isInc -> draft.copy(includedTags = nextInc, excludedTags = nextExc + tag)
                                else -> draft.copy(includedTags = nextInc, excludedTags = nextExc)
                            },
                        )
                    },
                    onAddTagClick = onRequestAddTag,
                )
            }
        }

        FilterKind.Date -> {
            FilterMenuRow(
                title = stringResource(R.string.filter_date),
                iconBg = iconRed,
                showTopSeparator = showTopSeparator,
                selected = draft.date,
                items = DateFilterOption.entries,
                onSelected = { onUpdateDraft(draft.copy(date = it)) },
                label = { stringResource(it.labelResId) },
                separatorBefore = { it == DateFilterOption.Any },
                iconContent = {
                    ReminderCalendarIcon(tint = Color.White, size = 16.dp)
                },
            )
            DateFilterDetailSection(
                draft = draft,
                onUpdateDraft = onUpdateDraft,
            )
        }

        FilterKind.Time -> {
            TimeFilterRow(
                selected = draft.time,
                iconBg = iconBlue,
                showTopSeparator = showTopSeparator,
                onSelected = { onUpdateDraft(draft.copy(time = it)) },
            )
        }

        FilterKind.Location -> {
            val locContext = LocalContext.current
            FilterMenuRow(
                title = stringResource(R.string.filter_location),
                iconBg = iconBlue,
                showTopSeparator = showTopSeparator,
                selected = draft.location,
                items = LocationFilterOption.entries,
                onSelected = { option ->
                    val nextPreset = if (option == LocationFilterOption.Specific && draft.locationPreset == ReminderLocationPreset.None) {
                        ReminderLocationPreset.Home
                    } else {
                        draft.locationPreset
                    }
                    val nextLocName = if (option == LocationFilterOption.Specific && draft.locationPreset == ReminderLocationPreset.None && draft.locationName.isBlank()) {
                        locationDefaultTitle(ReminderLocationPreset.Home, locContext.resources.configuration.locales[0].language == "zh")
                    } else draft.locationName
                    onUpdateDraft(draft.copy(location = option, locationPreset = nextPreset, locationName = nextLocName))
                },
                label = { stringResource(it.labelResId) },
                separatorBefore = { it == LocationFilterOption.Specific },
                iconContent = {
                    ReminderLocationArrowIcon(tint = Color.White, size = 15.dp, filled = true)
                },
            )
            LocationSpecificDetailSection(
                draft = draft,
                onUpdateDraft = onUpdateDraft,
            )
        }

        FilterKind.Flag -> FilterMenuRow(
            title = stringResource(R.string.filter_flag),
            iconBg = iconOrange,
            showTopSeparator = showTopSeparator,
            selected = draft.flag,
            items = FlagFilterOption.entries,
            onSelected = { onUpdateDraft(draft.copy(flag = it)) },
            label = { stringResource(it.labelResId) },
            separatorBefore = { it == FlagFilterOption.Flagged },
            iconContent = {
                ReminderFlagFillIcon(tint = Color.White, size = 15.dp)
            },
        )

        FilterKind.Priority -> FilterMenuRow(
            title = stringResource(R.string.filter_priority),
            iconBg = iconRed,
            showTopSeparator = showTopSeparator,
            selected = draft.priority,
            items = PriorityFilterOption.entries,
            onSelected = { onUpdateDraft(draft.copy(priority = it)) },
            label = { stringResource(it.labelResId) },
            separatorBefore = {
                it == PriorityFilterOption.Any || it == PriorityFilterOption.NoPriority
            },
            iconContent = {
                ReminderPriorityBangIcon(tint = Color.White, size = 16.dp)
            },
        )

        FilterKind.Lists -> {
            FilterMenuRow(
                title = stringResource(R.string.filter_lists),
                iconBg = iconLightBlue,
                showTopSeparator = showTopSeparator,
                selected = draft.lists,
                items = ListsFilterOption.entries,
                onSelected = { option ->
                    val nextIds = if (option != ListsFilterOption.Off && draft.selectedListIds.isEmpty()) {
                        availableLists.firstOrNull()?.id?.let(::listOf) ?: emptyList()
                    } else {
                        draft.selectedListIds
                    }
                    onUpdateDraft(draft.copy(lists = option, selectedListIds = nextIds))
                    if (option == ListsFilterOption.Include || option == ListsFilterOption.Exclude) {
                        onOpenSelectList()
                    }
                },
                label = { stringResource(it.labelResId) },
                separatorBefore = { it == ListsFilterOption.Include },
                iconContent = {
                    SfIcon(
                        systemName = "list.bullet",
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
            AnimatedVisibility(
                visible = draft.lists != ListsFilterOption.Off,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                val selectedLists = availableLists.filter { it.id in draft.selectedListIds }
                val leadList = selectedLists.firstOrNull()
                val names = selectedLists.map { it.name }
                val summaryText = if (names.isEmpty()) {
                    stringResource(R.string.filters_lists_none_selected)
                } else {
                    names.joinToString(", ")
                }
                GlasmioListRow(
                    title = "",
                    showTopSeparator = true,
                    onClick = onOpenSelectList,
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .calendarChip(leadList?.color ?: Color(0xFFFF9500), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon(
                                systemName = leadList?.icon ?: "list.bullet",
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = summaryText,
                                fontSize = 17.sp,
                                color = colors.secondaryContent,
                                maxLines = 1,
                            )
                            ReminderChevronIcon(
                                tint = colors.tertiaryContent,
                                size = 14.dp,
                            )
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsSelectionRow(
    availableTags: List<String>,
    includedTags: List<String>,
    excludedTags: List<String>,
    onToggleTag: (String) -> Unit,
    onAddTagClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val accentBlue = Color(0xFFD07252)
    val unselectedBg = if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp)
                .height(0.5.dp)
                .background(colors.separator),
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 蓝色 + 按钮
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .calendarChip(accentBlue.copy(alpha = 0.22f), CircleShape)
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        role = Role.Button,
                        onClick = onAddTagClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(
                    systemName = "plus",
                    contentDescription = stringResource(R.string.filter_add_tag_title),
                    tint = accentBlue,
                    modifier = Modifier.size(16.dp),
                )
            }

            availableTags.forEach { tag ->
                val state = when {
                    includedTags.any { it.equals(tag, ignoreCase = true) } -> TagChipSelectionState.Included
                    excludedTags.any { it.equals(tag, ignoreCase = true) } -> TagChipSelectionState.Excluded
                    else -> TagChipSelectionState.Unselected
                }
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .then(
                            when (state) {
                                TagChipSelectionState.Included -> Modifier.calendarChip(accentBlue, CircleShape)
                                TagChipSelectionState.Excluded -> Modifier.calendarBorder(1.5.dp, accentBlue, CircleShape)
                                TagChipSelectionState.Unselected -> Modifier.calendarChip(unselectedBg, CircleShape)
                            },
                        )
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Button,
                            onClick = { onToggleTag(tag) },
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "#$tag",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = when (state) {
                            TagChipSelectionState.Included -> Color.White
                            TagChipSelectionState.Excluded -> accentBlue
                            TagChipSelectionState.Unselected -> colors.content
                        },
                        textDecoration = if (state == TagChipSelectionState.Excluded) {
                            TextDecoration.LineThrough
                        } else {
                            TextDecoration.None
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DateFilterDetailSection(
    draft: SmartListFiltersState,
    onUpdateDraft: (SmartListFiltersState) -> Unit,
) {
    val colors = LocalGlassColors.current
    val accentBlue = Color(0xFFD07252)
    val locale = Locale.getDefault()
    val dateFormatter = remember(locale) {
        val pattern = if (locale.language == "zh") "yyyy/M/d" else "MM/dd/yy"
        DateTimeFormatter.ofPattern(pattern, locale)
    }
    var activeEndpoint by remember(draft.date) { mutableStateOf(RangeEndpoint.From) }

    val showCalendar = draft.date == DateFilterOption.OnADate ||
        draft.date == DateFilterOption.BeforeADate ||
        draft.date == DateFilterOption.AfterADate ||
        draft.date == DateFilterOption.SpecifiedRange

    AnimatedVisibility(
        visible = draft.date == DateFilterOption.Today,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        GlasmioListRow(
            title = stringResource(R.string.filter_date_include_past_due),
            showTopSeparator = true,
            trailing = {
                GlasmioSwitch(
                    checked = draft.includePastDue,
                    onCheckedChange = { onUpdateDraft(draft.copy(includePastDue = it)) },
                )
            },
        )
    }

    AnimatedVisibility(
        visible = showCalendar,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val fromDate = LocalDate.ofEpochDay(draft.dateFromEpochDay)
            val toDate = LocalDate.ofEpochDay(draft.dateToEpochDay)
            val isRange = draft.date == DateFilterOption.SpecifiedRange

            GlasmioListRow(
                title = stringResource(R.string.filter_date_from),
                showTopSeparator = true,
                onClick = if (isRange) {
                    { activeEndpoint = RangeEndpoint.From }
                } else null,
                trailing = {
                    Text(
                        text = fromDate.format(dateFormatter),
                        fontSize = 17.sp,
                        color = if (isRange && activeEndpoint == RangeEndpoint.From) accentBlue else colors.secondaryContent,
                    )
                },
            )

            AnimatedVisibility(
                visible = !isRange || activeEndpoint == RangeEndpoint.From,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(0.5.dp)
                            .background(colors.separator),
                    )
                    ReminderCalendarGrid(
                        selectedDate = fromDate,
                        onSelectDate = { picked ->
                            onUpdateDraft(draft.copy(dateFromEpochDay = picked.toEpochDay()))
                        },
                        horizontalPadding = 16.dp,
                        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                    )
                }
            }

            if (isRange) {
                GlasmioListRow(
                    title = stringResource(R.string.filter_date_to),
                    showTopSeparator = true,
                    onClick = { activeEndpoint = RangeEndpoint.To },
                    trailing = {
                        Text(
                            text = toDate.format(dateFormatter),
                            fontSize = 17.sp,
                            color = if (activeEndpoint == RangeEndpoint.To) accentBlue else colors.secondaryContent,
                        )
                    },
                )

                AnimatedVisibility(
                    visible = activeEndpoint == RangeEndpoint.To,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .height(0.5.dp)
                                .background(colors.separator),
                        )
                        ReminderCalendarGrid(
                            selectedDate = toDate,
                            onSelectDate = { picked ->
                                onUpdateDraft(draft.copy(dateToEpochDay = picked.toEpochDay()))
                            },
                            horizontalPadding = 16.dp,
                            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                        )
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = draft.date == DateFilterOption.RelativeRange,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        RelativeRangeSection(
            draft = draft,
            onUpdateDraft = onUpdateDraft,
        )
    }
}

@Composable
private fun LocationSpecificDetailSection(
    draft: SmartListFiltersState,
    onUpdateDraft: (SmartListFiltersState) -> Unit,
) {
    val colors = LocalGlassColors.current
    val accentBlue = Color(0xFFD07252)
    val isZh = Locale.getDefault().language == "zh"

    AnimatedVisibility(
        visible = draft.location == LocationFilterOption.Specific,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(0.5.dp)
                    .background(colors.separator),
            )
            LocationPresetCirclesRow(
                selectedPreset = draft.locationPreset,
                onSelectPreset = { preset ->
                    val defaultTitle = locationDefaultTitle(preset, isZh)
                    onUpdateDraft(
                        draft.copy(
                            locationPreset = preset,
                            locationName = if (preset == ReminderLocationPreset.Custom) "" else defaultTitle,
                        ),
                    )
                },
            )
            if (draft.locationPreset == ReminderLocationPreset.Custom) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(0.5.dp)
                        .background(colors.separator),
                ) {}
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    if (draft.locationName.isEmpty()) {
                        Text(
                            text = stringResource(R.string.hint_custom_location),
                            fontSize = 16.sp,
                            color = colors.secondaryContent,
                        )
                    }
                    BasicTextField(
                        value = draft.locationName,
                        onValueChange = { onUpdateDraft(draft.copy(locationName = it)) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 16.sp, color = colors.content),
                        cursorBrush = SolidColor(accentBlue),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else if (draft.locationPreset != ReminderLocationPreset.None) {
                val summaryTitle = draft.locationName.ifBlank {
                    locationDefaultTitle(draft.locationPreset, isZh)
                }
                val prefix = stringResource(R.string.loc_arriving)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(0.5.dp)
                        .background(colors.separator),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$prefix: $summaryTitle",
                        fontSize = 16.sp,
                        color = colors.secondaryContent,
                        modifier = Modifier.weight(1f),
                    )
                    ReminderInfoCircleIcon(
                        tint = accentBlue,
                        size = 22.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun RelativeRangeSection(
    draft: SmartListFiltersState,
    onUpdateDraft: (SmartListFiltersState) -> Unit,
) {
    val colors = LocalGlassColors.current
    val directionLabels = RelativeDateDirection.entries.map { stringResource(it.labelResId) }
    val amountLabels = remember { (1..99).map { it.toString() } }
    val unitLabels = RelativeDateUnit.entries.map { stringResource(it.labelResId) }

    val summary = "${stringResource(draft.relativeDirection.labelResId)} " +
        (if (draft.relativeAmount > 1) "${draft.relativeAmount} " else "") +
        stringResource(draft.relativeUnit.labelResId)

    Column(modifier = Modifier.fillMaxWidth()) {
        GlasmioListRow(
            title = stringResource(R.string.filter_date_from),
            showTopSeparator = true,
            trailing = {
                Text(
                    text = summary,
                    fontSize = 17.sp,
                    color = colors.secondaryContent,
                )
            },
        )

        // 3 列 Apple 滚轮选择器（方向 / 数量 / 单位）
        val pillColor = if (colors.isDark) Color(0xFF3A3A3C).copy(alpha = 0.65f) else Color(0xFFE5E5EA).copy(alpha = 0.85f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .calendarChip(pillColor, RoundedCornerShape(10.dp)),
            )
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WheelPickerColumn(
                    items = directionLabels,
                    selectedIndex = RelativeDateDirection.entries.indexOf(draft.relativeDirection).coerceAtLeast(0),
                    onSelectedIndex = { idx ->
                        onUpdateDraft(draft.copy(relativeDirection = RelativeDateDirection.entries[idx]))
                    },
                    circular = false,
                    wheelHeight = 174.dp,
                    horizontalAlignment = Alignment.End,
                    itemPaddingEnd = 10.dp,
                    modifier = Modifier.weight(1.4f),
                )
                WheelPickerColumn(
                    items = amountLabels,
                    selectedIndex = (draft.relativeAmount - 1).coerceIn(0, amountLabels.lastIndex),
                    onSelectedIndex = { idx ->
                        onUpdateDraft(draft.copy(relativeAmount = idx + 1))
                    },
                    circular = false,
                    wheelHeight = 174.dp,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(0.6f),
                )
                WheelPickerColumn(
                    items = unitLabels,
                    selectedIndex = RelativeDateUnit.entries.indexOf(draft.relativeUnit).coerceAtLeast(0),
                    onSelectedIndex = { idx ->
                        onUpdateDraft(draft.copy(relativeUnit = RelativeDateUnit.entries[idx]))
                    },
                    circular = false,
                    wheelHeight = 174.dp,
                    horizontalAlignment = Alignment.Start,
                    itemPaddingStart = 10.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        GlasmioListRow(
            title = stringResource(R.string.filter_date_include_past_due),
            showTopSeparator = true,
            trailing = {
                GlasmioSwitch(
                    checked = draft.includePastDue,
                    onCheckedChange = { onUpdateDraft(draft.copy(includePastDue = it)) },
                )
            },
        )
    }
}

@Composable
private fun FilterMatchModePill(
    selected: SmartFilterMatchMode,
    onSelected: (SmartFilterMatchMode) -> Unit,
) {
    val colors = LocalGlassColors.current
    var expanded by remember { mutableStateOf(false) }
    val options = SmartFilterMatchMode.entries
    val pillBg = if (colors.isDark) {
        Color(0xFF3A3A3C).copy(alpha = 0.85f)
    } else {
        Color(0xFFE5E5EA).copy(alpha = 0.9f)
    }

    GlasmioMenu(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        itemCount = options.size,
        menuWidth = 140.dp,
        exportChildBackdrop = false,
        anchor = { openMenu ->
            Row(
                modifier = Modifier
                    .calendarChip(pillBg, CircleShape)
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        role = Role.Button,
                        onClick = openMenu,
                    )
                    .padding(horizontal = 11.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(selected.labelResId),
                    fontSize = 17.sp,
                    color = colors.content,
                    maxLines = 1,
                    softWrap = false,
                )
                ReminderUpDownChevronIcon(
                    tint = colors.secondaryContent,
                    size = 13.dp,
                )
            }
        },
    ) { childBackdrop, close ->
        options.forEach { mode ->
            GlasmioMenuItem(
                title = stringResource(mode.labelResId),
                onClick = {
                    onSelected(mode)
                    close()
                },
                systemName = if (mode == selected) "checkmark" else null,
                backdrop = childBackdrop,
            )
        }
    }
}

@Composable
private fun <T> FilterMenuRow(
    title: String,
    iconBg: Color,
    showTopSeparator: Boolean,
    selected: T,
    items: List<T>,
    onSelected: (T) -> Unit,
    label: @Composable (T) -> String,
    separatorBefore: (T) -> Boolean,
    iconContent: @Composable () -> Unit,
) {
    val colors = LocalGlassColors.current
    GlasmioListRow(
        title = title,
        showTopSeparator = showTopSeparator,
        leading = {
            FilterIconBadge(background = iconBg, content = iconContent)
        },
        trailing = {
            GlasmioPopUpButton(
                selected = selected,
                items = items,
                onSelected = onSelected,
                label = label,
                tint = colors.secondaryContent,
                separatorBefore = separatorBefore,
            )
        },
    )
}

@Composable
private fun TimeFilterRow(
    selected: TimeFilterOption,
    iconBg: Color,
    showTopSeparator: Boolean,
    onSelected: (TimeFilterOption) -> Unit,
) {
    val colors = LocalGlassColors.current
    var expanded by remember { mutableStateOf(false) }
    val items = TimeFilterOption.entries

    val separatorCount = 2 // before Any, before NoTime
    val rowHeightsSum = items.sumOf { if (it.subtitleResId != null) 56 else 44 }.dp
    val menuHeight = 20.dp + rowHeightsSum + (12.dp * separatorCount)

    GlasmioListRow(
        title = stringResource(R.string.filter_time),
        showTopSeparator = showTopSeparator,
        leading = {
            FilterIconBadge(background = iconBg) {
                ReminderClockIcon(tint = Color.White, size = 16.dp)
            }
        },
        trailing = {
            GlasmioMenu(
                expanded = expanded,
                onExpandedChange = { expanded = it },
                itemCount = items.size,
                menuWidth = 236.dp,
                heightOverride = menuHeight,
                exportChildBackdrop = false,
                anchor = { openMenu ->
                    Row(
                        Modifier
                            .widthIn(min = 104.dp)
                            .height(44.dp)
                            .clickable(
                                interactionSource = null,
                                indication = null,
                                role = Role.Button,
                                onClick = openMenu,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.End),
                    ) {
                        Text(
                            text = stringResource(selected.labelResId),
                            fontSize = 17.sp,
                            maxLines = 1,
                            softWrap = false,
                            color = colors.secondaryContent,
                        )
                        SfIcon(
                            "chevron.up.chevron.down",
                            contentDescription = null,
                            size = 18.dp,
                            fontSize = 18.sp,
                            tint = colors.secondaryContent,
                            modifier = Modifier.size(width = 14.dp, height = 18.dp),
                            weight = FontWeight.Normal,
                            fontFeatureSettings = "'ss15' 1",
                        )
                    }
                },
            ) { childBackdrop, close ->
                val scroll = rememberScrollState()
                Column(Modifier.verticalScroll(scroll, enabled = scroll.maxValue > 0)) {
                    items.forEach { item ->
                        if (item == TimeFilterOption.Any || item == TimeFilterOption.NoTime) {
                            GlasmioMenuSeparator(horizontalInset = 12.dp)
                        }
                        GlasmioMenuItem(
                            title = stringResource(item.labelResId),
                            subtitle = item.subtitleResId?.let { stringResource(it) },
                            onClick = {
                                onSelected(item)
                                close()
                            },
                            systemName = if (item == selected) "checkmark" else null,
                            backdrop = childBackdrop,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun SelectListFilterSheet(
    visible: Boolean,
    userLists: List<UserList>,
    mode: ListsFilterOption,
    selectedIds: List<String>,
    onToggleList: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val topBarBlurProgress = rememberGlasmioHeaderScrollEdge(listState)
    val title = stringResource(R.string.select_list_title)
    val selectedNames = userLists.filter { it.id in selectedIds }.map { it.name }
        .joinToString(", ")
    val bannerText = when {
        selectedNames.isEmpty() -> null
        mode == ListsFilterOption.Exclude -> stringResource(R.string.filters_lists_exclude_banner, selectedNames)
        else -> stringResource(R.string.filters_lists_include_banner, selectedNames)
    }

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        title = title,
        topBarBlurProgress = topBarBlurProgress,
        showGrabber = false,
        topBar = {
            GlasmioSheetTopToolbar(
                title = title,
                navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismissRequest) {
                        SfIcon("chevron.backward", stringResource(R.string.action_back), mirrored = true)
                    }
                },
            )
        },
    ) {
            ListSelectionPage(
                userLists = userLists,
                selectedListId = selectedIds.firstOrNull().orEmpty(),
                listState = listState,
                onSelectList = onToggleList,
                showDestinationBanner = bannerText != null,
                selectedListIds = selectedIds.toSet(),
                bannerOverride = bannerText,
            )
        }
    }

@Composable
private fun FilterIconBadge(
    background: Color,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .calendarChip(background, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
