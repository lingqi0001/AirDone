package com.todo.app

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

internal enum class InlineQuickMenuType {
    Date,
    Time,
    Urgent,
    Repeat,
    Location,
    Tags,
    Photo,
}

@Composable
internal fun ReminderInlineQuickMenu(
    menuType: InlineQuickMenuType?,
    menuAnchors: Map<InlineQuickMenuType, GlasmioMenuAnchorState>,
    onDismiss: () -> Unit,
    dateEnabled: Boolean,
    timeEnabled: Boolean,
    urgent: Boolean,
    repeatPreset: RepeatPreset?,
    locationEnabled: Boolean,
    locationName: String = "",
    existingTags: List<String>,
    selectedTags: List<String>,
    onSelectDate: (LocalDate?) -> Unit,
    onOpenCustomDate: () -> Unit,
    onSelectTime: (LocalTime?) -> Unit,
    onOpenCustomTime: () -> Unit,
    onToggleUrgent: (Boolean) -> Unit,
    onSelectRepeat: (RepeatPreset?) -> Unit,
    onOpenCustomRepeat: () -> Unit,
    onSelectLocation: (String?) -> Unit,
    onOpenCustomLocation: () -> Unit,
    onToggleTag: (String) -> Unit,
    onOpenAddTag: () -> Unit,
    onSetTags: (List<String>) -> Unit,
    onChoosePhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onTagEditorVisibleChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    androidx.activity.compose.BackHandler(enabled = menuType != null) { onDismiss() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val dataRevision = LocalTodoDataRevision.current
    val tagPrefs = remember(context, dataRevision) { context.getSharedPreferences("reminder_tag_catalog", android.content.Context.MODE_PRIVATE) }
    var storedTags by remember(dataRevision, tagPrefs) { mutableStateOf(tagPrefs.getStringSet("tags", emptySet())?.toSet().orEmpty()) }
    fun rememberTags(tags: Collection<String>) {
        val next = storedTags + tags.filter { it.isNotBlank() }
        if (next != storedTags) {
            storedTags = next
            tagPrefs.edit().putStringSet("tags", next).apply()
        }
    }
    androidx.compose.runtime.LaunchedEffect(existingTags, selectedTags, menuType, dataRevision) {
        storedTags = tagPrefs.getStringSet("tags", emptySet())?.toSet().orEmpty()
        rememberTags(existingTags + selectedTags)
    }
    var showTagEditor by remember { mutableStateOf(false) }
    var draftTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingTagField by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue()) }
    androidx.compose.runtime.DisposableEffect(showTagEditor) {
        onTagEditorVisibleChange(showTagEditor)
        onDispose { onTagEditorVisibleChange(false) }
    }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var lastMenuType by remember { mutableStateOf(menuType ?: InlineQuickMenuType.Date) }
    if (menuType != null) lastMenuType = menuType
    val activeType = menuType ?: lastMenuType
    val isZh = java.util.Locale.getDefault().language == "zh"
    val availableTags = (existingTags + selectedTags + storedTags).distinct()
    val itemCount = when (activeType) {
        InlineQuickMenuType.Date -> 6
        InlineQuickMenuType.Time -> 7
        InlineQuickMenuType.Urgent -> 2
        InlineQuickMenuType.Repeat -> 8
        InlineQuickMenuType.Location -> 6
        InlineQuickMenuType.Tags -> availableTags.size + 2
        InlineQuickMenuType.Photo -> 2
    }
    val separatorCount = when (activeType) {
        InlineQuickMenuType.Tags -> if (availableTags.isNotEmpty()) 2 else 1
        InlineQuickMenuType.Location -> 1
        else -> 0
    }
    val visibleCount = itemCount.coerceAtMost(8)
    val menuHeightOverride = if (separatorCount > 0 && itemCount <= 8) {
        20.dp + 44.dp * visibleCount + 1.dp * separatorCount
    } else null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {
        GlasmioMenu(
            expanded = menuType != null,
            onExpandedChange = { if (!it) onDismiss() },
            itemCount = visibleCount,
            heightOverride = menuHeightOverride,
            backdrop = LocalBlurBackdrop.current,
            menuAnchorState = menuAnchors.getValue(activeType),
            externalAnchorBounds = menuAnchors.getValue(activeType).bounds,
            morphFromAnchor = true,
            popupFocusable = false,
            onClosed = { pendingAction?.also { pendingAction = null; it() } },
            expandFromAnchor = Alignment.Start,
            menuWidth = if (activeType == InlineQuickMenuType.Location) 276.dp else 236.dp,
            anchor = {},
        ) { childBackdrop, close ->
            when (activeType) {
                InlineQuickMenuType.Date -> {
                    val today = LocalDate.now()
                    val weekend = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
                    val nextWeek = today.plusWeeks(1)
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_none),
                        systemName = if (!dateEnabled) "checkmark" else null,
                        backdrop = childBackdrop,
                        onClick = { pendingAction = { onSelectDate(null) }; close() },
                    )
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_today),
                        systemName = "calendar",
                        backdrop = childBackdrop,
                        onClick = { pendingAction = { onSelectDate(today) }; close() },
                    )
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_tomorrow),
                        systemName = "calendar",
                        backdrop = childBackdrop,
                        onClick = { pendingAction = { onSelectDate(today.plusDays(1)) }; close() },
                    )
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_this_weekend),
                        systemName = "calendar",
                        backdrop = childBackdrop,
                        onClick = { pendingAction = { onSelectDate(weekend) }; close() },
                    )
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_next_week),
                        systemName = "calendar",
                        backdrop = childBackdrop,
                        onClick = { pendingAction = { onSelectDate(nextWeek) }; close() },
                    )
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_custom),
                        systemName = "ellipsis",
                        backdrop = childBackdrop,
                        onClick = { close(); onOpenCustomDate() },
                    )
                }

                InlineQuickMenuType.Time -> {
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_none),
                        systemName = if (!timeEnabled) "checkmark" else null,
                        backdrop = childBackdrop,
                        onClick = { pendingAction = { onSelectTime(null) }; close() },
                    )
                    listOf(
                        LocalTime.of(9, 0) to (SharedText.string(R.string.copy_reminder_inline_menus_9_00_am_morning)),
                        LocalTime.of(12, 0) to (SharedText.string(R.string.copy_reminder_inline_menus_12_00_pm_noon)),
                        LocalTime.of(15, 0) to (SharedText.string(R.string.copy_reminder_inline_menus_3_00_pm_afternoon)),
                        LocalTime.of(18, 0) to (SharedText.string(R.string.copy_reminder_inline_menus_6_00_pm_evening)),
                        LocalTime.of(21, 0) to (SharedText.string(R.string.copy_reminder_inline_menus_9_00_pm_night)),
                    ).forEach { (time, label) ->
                        GlasmioMenuItem(
                            title = label,
                            systemName = "clock",
                            backdrop = childBackdrop,
                            onClick = { pendingAction = { onSelectTime(time) }; close() },
                        )
                    }
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_custom),
                        systemName = "ellipsis",
                        backdrop = childBackdrop,
                        onClick = { close(); onOpenCustomTime() },
                    )
                }

                InlineQuickMenuType.Urgent -> {
                        GlasmioMenuItem(
                            title = SharedText.string(R.string.copy_reminder_inline_menus_none),
                            systemName = if (!urgent) "checkmark" else null,
                            backdrop = childBackdrop,
                            onClick = { pendingAction = { onToggleUrgent(false) }; close() },
                        )
                        GlasmioMenuItem(
                            title = SharedText.string(R.string.copy_reminder_inline_menus_mark_as_urgent),
                            icon = { ReminderUrgentAlarmIcon(tint = LocalGlassColors.current.content, size = 20.dp) },
                            trailing = if (urgent) ({ androidx.compose.material3.Text("✓") }) else null,
                            backdrop = childBackdrop,
                            onClick = { pendingAction = { onToggleUrgent(true) }; close() },
                        )
                }

                InlineQuickMenuType.Repeat -> {
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.repeat_never),
                        systemName = if (repeatPreset == null) "checkmark" else null,
                        backdrop = childBackdrop,
                        onClick = { pendingAction = { onSelectRepeat(null) }; close() },
                    )
                    listOf(
                        RepeatPreset.Daily to (SharedText.string(R.string.copy_reminder_inline_menus_daily)),
                        RepeatPreset.Weekdays to (SharedText.string(R.string.copy_reminder_inline_menus_weekdays)),
                        RepeatPreset.Weekends to (SharedText.string(R.string.copy_reminder_inline_menus_weekends)),
                        RepeatPreset.Weekly to (SharedText.string(R.string.copy_reminder_inline_menus_weekly)),
                        RepeatPreset.Monthly to (SharedText.string(R.string.copy_reminder_inline_menus_monthly)),
                        RepeatPreset.Yearly to (SharedText.string(R.string.copy_reminder_inline_menus_yearly)),
                    ).forEach { (preset, label) ->
                        GlasmioMenuItem(
                            title = label,
                            systemName = if (repeatPreset == preset) "checkmark" else null,
                            backdrop = childBackdrop,
                            onClick = { pendingAction = { onSelectRepeat(preset) }; close() },
                        )
                    }
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_custom),
                        systemName = "ellipsis",
                        backdrop = childBackdrop,
                        onClick = { close(); onOpenCustomRepeat() },
                    )
                }

                InlineQuickMenuType.Location -> {
                    val presetOptions = listOf(
                        "car.fill" to (SharedText.string(R.string.copy_reminder_inline_menus_getting_out_of_car)),
                        "car.fill" to (SharedText.string(R.string.copy_reminder_inline_menus_getting_in_car)),
                        "house.fill" to (SharedText.string(R.string.copy_reminder_inline_menus_arriving_home)),
                        "location.fill" to (SharedText.string(R.string.copy_reminder_inline_menus_current_location)),
                    )
                    val matchedPreset = if (locationEnabled) {
                        presetOptions.firstOrNull { (_, label) ->
                            label.equals(locationName, ignoreCase = true) ||
                                (quickLocationPreset(locationName) != ReminderLocationPreset.None &&
                                    quickLocationPreset(locationName) == quickLocationPreset(label))
                        }?.second
                    } else null
                    val isCustomSelected = locationEnabled && matchedPreset == null
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_custom),
                        systemName = "ellipsis",
                        trailing = if (isCustomSelected) ({ androidx.compose.material3.Text("✓") }) else null,
                        backdrop = childBackdrop,
                        onClick = { pendingAction = { onOpenCustomLocation() }; close() },
                    )
                    presetOptions.forEach { (icon, label) ->
                        GlasmioMenuItem(
                            title = label,
                            icon = {
                                val tint = LocalGlassColors.current.content
                                when (icon) {
                                    "house.fill" -> ReminderHomeIcon(tint = tint, size = 20.dp)
                                    "car.fill" -> ReminderCarIcon(tint = tint, size = 20.dp)
                                    else -> ReminderLocationArrowIcon(tint = tint, size = 18.dp, filled = true)
                                }
                            },
                            trailing = if (matchedPreset == label) ({ androidx.compose.material3.Text("✓") }) else null,
                            backdrop = childBackdrop,
                            onClick = { pendingAction = { onSelectLocation(label) }; close() },
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(LocalGlassColors.current.separator))
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_none),
                        showIconGutter = false,
                        trailing = if (!locationEnabled) ({ androidx.compose.material3.Text("✓") }) else null,
                        backdrop = childBackdrop,
                        onClick = { pendingAction = { onSelectLocation(null) }; close() },
                    )
                }

                InlineQuickMenuType.Tags -> {
                    val availableTags = (existingTags + selectedTags + storedTags).distinct()
                    val separator = LocalGlassColors.current.separator
                    val scroll = rememberScrollState()
                    Column(Modifier.verticalScroll(scroll, enabled = scroll.maxValue > 0)) {
                        GlasmioMenuItem(
                            title = SharedText.string(R.string.copy_reminder_inline_menus_edit_tags),
                            showIconGutter = false,
                            backdrop = childBackdrop,
                            onClick = { pendingAction = { draftTags = selectedTags; showTagEditor = true }; close() },
                        )
                        Box(Modifier.fillMaxWidth().height(1.dp).background(separator))
                        availableTags.forEach { tag ->
                            GlasmioMenuItem(
                                title = "#" + tag,
                                showIconGutter = false,
                                backdrop = childBackdrop,
                                trailing = if (tag in selectedTags) ({ androidx.compose.material3.Text("✓") }) else null,
                                onClick = { pendingAction = { onToggleTag(tag) }; close() },
                            )
                        }
                        if (availableTags.isNotEmpty()) Box(Modifier.fillMaxWidth().height(1.dp).background(separator))
                        GlasmioMenuItem(
                            title = SharedText.string(R.string.copy_reminder_inline_menus_clear_tags),
                            showIconGutter = false,
                            enabled = selectedTags.isNotEmpty(),
                            backdrop = childBackdrop,
                            onClick = { pendingAction = { rememberTags(existingTags + selectedTags); onSetTags(emptyList()) }; close() },
                        )
                    }
                }

                InlineQuickMenuType.Photo -> {
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_choose_photo),
                        systemName = "photo.on.rectangle",
                        backdrop = childBackdrop,
                        onClick = { close(); onChoosePhoto() },
                    )
                    GlasmioMenuItem(
                        title = SharedText.string(R.string.copy_reminder_inline_menus_take_photo),
                        systemName = "camera",
                        backdrop = childBackdrop,
                        onClick = { close(); onTakePhoto() },
                    )
                }
            }
        }
    }
    if (showTagEditor) {
        val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
        val tagsScroll = rememberScrollState()
        val title = SharedText.string(R.string.copy_reminder_inline_menus_edit_tags_2e18ad1d9e)
        GlasmioBottomSheet(
            visible = true,
            onDismissRequest = {
                pendingTagField = androidx.compose.ui.text.input.TextFieldValue()
                showTagEditor = false
            },
            sheetState = sheetState,
            title = title,
            showGrabber = false,
            topBarBlurProgress = sheetScrollBlurProgress(tagsScroll),
            topBar = {
                GlasmioSheetTopToolbar(
                    title = title,
                    navigation = {
                        GlasmioSheetToolbarButton(onClick = {
                            pendingTagField = androidx.compose.ui.text.input.TextFieldValue()
                            showTagEditor = false
                        }) { SfIcon("xmark", null) }
                    },
                    actions = {
                        ConfirmationIconButton(onClick = {
                            val finalTags = mergePendingTag(draftTags, pendingTagField.text)
                            rememberTags(finalTags)
                            onSetTags(finalTags)
                            pendingTagField = androidx.compose.ui.text.input.TextFieldValue()
                            showTagEditor = false
                        }) { SfIcon("checkmark", null) }
                    },
                )
            },
        ) {
            TagsEditorPage(
                scrollState = tagsScroll,
                tags = draftTags,
                allExistingTags = (existingTags + storedTags).distinctBy { it.lowercase() },
                onUpdateTags = { draftTags = it },
                pendingInput = pendingTagField,
                onPendingInputChange = { pendingTagField = it },
            )
        }
    }

}
