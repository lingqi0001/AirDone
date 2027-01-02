package com.moss.notes.ui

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.notes.data.AttachmentFilterOption
import com.moss.notes.data.ChecklistFilterOption
import com.moss.notes.data.DateFilterOption
import com.moss.notes.data.FilterMatchMode
import com.moss.notes.data.FolderFilterOption
import com.moss.notes.data.NoteAccountType
import com.moss.notes.data.NoteFolderModel
import com.moss.notes.data.SampleNotesFixtures
import com.moss.notes.data.SmartFilterConfig
import com.moss.notes.data.TagsFilterOption
import com.moss.notes.data.ToggleFilterOption
import com.moss.notes.theme.NotesPalette
import com.moss.notes.theme.NotesTheme
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import androidx.compose.ui.res.stringResource
import com.moss.notes.R

private enum class FilterMenuKind {
    MATCH_MODE,
    TAG,
    CREATED_DATE,
    EDITED_DATE,
    CHECKLIST,
    ATTACHMENT,
    FOLDER,
    QUICK_NOTE,
    PINNED,
    LOCKED,
}

private enum class NoteTagChipState {
    UNSELECTED,
    INCLUDED,
    EXCLUDED,
}

private val AllNoteFilterKinds = listOf(
    FilterMenuKind.TAG,
    FilterMenuKind.CREATED_DATE,
    FilterMenuKind.EDITED_DATE,
    FilterMenuKind.CHECKLIST,
    FilterMenuKind.ATTACHMENT,
    FilterMenuKind.FOLDER,
    FilterMenuKind.QUICK_NOTE,
    FilterMenuKind.PINNED,
    FilterMenuKind.LOCKED,
)

/**
 * Module 2: 智能文件夹过滤条件 — aligned with Todo-reminders' `SmartListFiltersSheet`:
 * - Splits conditions dynamically into "已启用的过滤条件" (grouped cards with inline details)
 *   and "其他过滤条件" / "选择过滤条件" with smooth `animateItem()` transitions.
 * - Tag filter matches 1 / 3 / 1 layout (`关` | `任意标签` / `任意所选标签` / `所有所选标签` | `无标签`)
 *   with expandable tri-state `#标签` chip picker (Unselected -> Included -> Excluded -> Unselected)
 *   and persistent catalog tag creation.
 */
@Composable
fun SmartFolderFiltersSheet(
    initialConfig: SmartFilterConfig = SmartFilterConfig(),
    availableTags: List<String> = emptyList(),
    availableFolders: List<NoteFolderModel> = emptyList(),
    heightFraction: Float = 0.91f,
    onDismiss: () -> Unit,
    onConfirm: (SmartFilterConfig) -> Unit,
    previewOpenMenu: String? = null,
    skipEnterAnimation: Boolean = false,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scrollEdgeState = rememberGlasmioHeaderScrollEdgeState(listState)
    var config by remember(initialConfig) { mutableStateOf(initialConfig) }
    var activeMenu by remember {
        mutableStateOf(
            when (previewOpenMenu) {
                "tag" -> FilterMenuKind.TAG
                "created" -> FilterMenuKind.CREATED_DATE
                "edited" -> FilterMenuKind.EDITED_DATE
                "checklist" -> FilterMenuKind.CHECKLIST
                "attachment" -> FilterMenuKind.ATTACHMENT
                "folder" -> FilterMenuKind.FOLDER
                "quick" -> FilterMenuKind.QUICK_NOTE
                "pin" -> FilterMenuKind.PINNED
                "lock" -> FilterMenuKind.LOCKED
                else -> null
            },
        )
    }
    var anchorBounds by remember { mutableStateOf<Rect?>(null) }
    var discardMenuExpanded by remember { mutableStateOf(false) }
    val xmarkMenuAnchor = rememberGlasmioMenuAnchorState()

    val isPreview = androidx.compose.ui.platform.LocalInspectionMode.current
    val tagPrefs = remember(context, isPreview) {
        if (isPreview) null else runCatching { context.getSharedPreferences("notes_tag_catalog", Context.MODE_PRIVATE) }.getOrNull()
    }
    var catalogTags by remember(tagPrefs) {
        mutableStateOf(runCatching { tagPrefs?.getStringSet("tags", emptySet())?.toSet() }.getOrNull().orEmpty())
    }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var newTagInput by remember { mutableStateOf(TextFieldValue("")) }

    LaunchedEffect(availableTags, tagPrefs) {
        val prefs = tagPrefs ?: return@LaunchedEffect
        val stored = runCatching { prefs.getStringSet("tags", emptySet())?.toSet() }.getOrNull().orEmpty()
        val merged = (stored + availableTags)
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotEmpty() }
            .toSet()
        catalogTags = merged
        if (merged != stored) {
            runCatching { prefs.edit().putStringSet("tags", merged)?.apply() }
        }
    }

    val allTags = remember(catalogTags, availableTags, config.selectedTags, config.excludedTags) {
        (catalogTags + availableTags + config.selectedTags + config.excludedTags)
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    val hasChanges = config != initialConfig

    fun isEnabled(kind: FilterMenuKind): Boolean = when (kind) {
        FilterMenuKind.TAG -> config.effectiveTagFilterMode != TagsFilterOption.OFF
        FilterMenuKind.CREATED_DATE -> config.createdDate != DateFilterOption.OFF
        FilterMenuKind.EDITED_DATE -> config.editedDate != DateFilterOption.OFF
        FilterMenuKind.CHECKLIST -> config.checklist != ChecklistFilterOption.OFF
        FilterMenuKind.ATTACHMENT -> config.attachment != AttachmentFilterOption.OFF
        FilterMenuKind.FOLDER -> config.folder != FolderFilterOption.OFF
        FilterMenuKind.QUICK_NOTE -> config.quickNote != ToggleFilterOption.OFF
        FilterMenuKind.PINNED -> config.pinned != ToggleFilterOption.OFF
        FilterMenuKind.LOCKED -> config.locked != ToggleFilterOption.OFF
        FilterMenuKind.MATCH_MODE -> false
    }

    val enabledKinds = AllNoteFilterKinds.filter { isEnabled(it) }
    val otherKinds = AllNoteFilterKinds.filterNot { isEnabled(it) }
    val hasEnabledFilters = enabledKinds.isNotEmpty()

    NotesAnimatedSheet(
        heightFraction = heightFraction,
        onDismiss = onDismiss,
        skipEnterAnimation = skipEnterAnimation,
        onDismissAttempt = if (hasChanges) {
            { if (!discardMenuExpanded) discardMenuExpanded = true }
        } else null,
    ) { dismiss ->
        val pageControlBackdrop = rememberCanvasBackdrop(colors.groupedBackground)
        val topBarBlurActive by remember {
            derivedStateOf { scrollEdgeState.value > 0f }
        }
        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledContent = {
                GlasmioBackdropProvider(pageControlBackdrop) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.groupedBackground),
                    ) {
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = activeMenu == null,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdgeContentFade(
                                    progress = { scrollEdgeState.value },
                                    headerHeight = 72.dp,
                                    headerTop = 0.dp,
                                    solidBackgroundColor = colors.groupedBackground,
                                ),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 74.dp, bottom = 36.dp),
                        ) {
                    // Match summary pill: 包含匹配 [全部 ⌄] 过滤条件的备忘录。
                    item(key = "match_mode") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(Capsule())
                                .background(colors.elevatedBackground)
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.filter_include_matching_prefix),
                                fontSize = 16.sp,
                                color = colors.content,
                            )
                            Spacer(Modifier.width(8.dp))
                            var pillBounds by remember { mutableStateOf(Rect.Zero) }
                            Row(
                                modifier = Modifier
                                    .onGloballyPositioned { pillBounds = it.boundsInRoot() }
                                    .clip(Capsule())
                                    .background(if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA))
                                    .clickable {
                                        anchorBounds = pillBounds
                                        activeMenu = FilterMenuKind.MATCH_MODE
                                    }
                                    .padding(horizontal = 11.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = config.matchMode.localizedLabel(),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.content,
                                )
                                Spacer(Modifier.width(3.dp))
                                SfIcon(
                                    systemName = "chevron.up.chevron.down",
                                    contentDescription = null,
                                    tint = colors.content,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.filter_include_matching_suffix),
                                fontSize = 16.sp,
                                color = colors.content,
                            )
                        }
                    }

                    // Enabled section ("已启用的过滤条件") matching Todo-reminders grouped cards
                    if (hasEnabledFilters) {
                        item(key = "enabled_header") {
                            FilterSectionTitle(
                                text = stringResource(R.string.filter_enabled_filters),
                                modifier = Modifier.animateItem(),
                            )
                        }
                        val enabledGroups: List<List<FilterMenuKind>> = buildList {
                            if (FilterMenuKind.TAG in enabledKinds) add(listOf(FilterMenuKind.TAG))
                            val dateGroup = listOf(FilterMenuKind.CREATED_DATE, FilterMenuKind.EDITED_DATE).filter { it in enabledKinds }
                            if (dateGroup.isNotEmpty()) add(dateGroup)
                            if (FilterMenuKind.CHECKLIST in enabledKinds) add(listOf(FilterMenuKind.CHECKLIST))
                            if (FilterMenuKind.ATTACHMENT in enabledKinds) add(listOf(FilterMenuKind.ATTACHMENT))
                            if (FilterMenuKind.FOLDER in enabledKinds) add(listOf(FilterMenuKind.FOLDER))
                            val toggleGroup = listOf(
                                FilterMenuKind.QUICK_NOTE,
                                FilterMenuKind.PINNED,
                                FilterMenuKind.LOCKED,
                            ).filter { it in enabledKinds }
                            if (toggleGroup.isNotEmpty()) add(toggleGroup)
                        }

                        enabledGroups.forEachIndexed { gIdx, group ->
                            item(key = "enabled_group_${group.joinToString("_") { it.name }}") {
                                Column(modifier = Modifier.animateItem()) {
                                    if (gIdx > 0) Spacer(Modifier.height(14.dp))
                                    FilterGroupCard {
                                        group.forEachIndexed { idx, kind ->
                                            FilterConditionEntry(
                                                kind = kind,
                                                config = config,
                                                showTopSeparator = idx > 0,
                                                availableTags = allTags,
                                                availableFolders = availableFolders,
                                                onOpenMenu = { rect ->
                                                    anchorBounds = rect
                                                    activeMenu = kind
                                                },
                                                onUpdateConfig = { config = it },
                                                onRequestAddTag = {
                                                    newTagInput = TextFieldValue("")
                                                    showAddTagDialog = true
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Remaining disabled filters ("其他过滤条件" / "选择过滤条件")
                    if (otherKinds.isNotEmpty()) {
                        item(key = "other_header") {
                            FilterSectionTitle(
                                text = if (hasEnabledFilters) stringResource(R.string.filter_other_filters) else stringResource(R.string.filter_choose_filters),
                                modifier = Modifier.animateItem(),
                            )
                        }
                        item(key = "other_filters") {
                            FilterGroupCard(modifier = Modifier.animateItem()) {
                                otherKinds.forEachIndexed { idx, kind ->
                                    FilterConditionEntry(
                                        kind = kind,
                                        config = config,
                                        showTopSeparator = idx > 0,
                                        availableTags = allTags,
                                        availableFolders = availableFolders,
                                        onOpenMenu = { rect ->
                                            anchorBounds = rect
                                            activeMenu = kind
                                        },
                                        onUpdateConfig = { config = it },
                                        onRequestAddTag = {
                                            newTagInput = TextFieldValue("")
                                            showAddTagDialog = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                    }
                }
            },
            overlayContent = {
                Box(Modifier.fillMaxSize()) {
                    // Progressive soft blur mask behind the pinned floating header
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(72.dp + 30.dp)
                            .progressiveBlurBackdrop(
                                backdrop = LocalGlassBackdrop.current,
                                active = topBarBlurActive,
                                alpha = { scrollEdgeState.value },
                            ),
                    )

                    // Pinned floating Header: X (with Todo-reminders anchored discard menu) | 过滤条件 | Yellow checkmark
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            NotesCircularGlassButton(
                                onClick = {
                                    if (hasChanges) discardMenuExpanded = true else onDismiss()
                                },
                                size = 44.dp,
                                modifier = Modifier.glasmioMenuAnchor(
                                    xmarkMenuAnchor,
                                    onOpenMenu = {
                                        if (hasChanges) discardMenuExpanded = true else onDismiss()
                                    },
                                ),
                            ) {
                                SfIcon(
                                    systemName = "xmark",
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = colors.content,
                                    modifier = Modifier.size(20.dp),
                                )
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
                                    text = stringResource(R.string.filter_discard_confirm_title),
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
                                            discardMenuExpanded = false
                                            onDismiss()
                                        }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.filter_discard_changes),
                                        color = NotesPalette.DestructiveRed,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.filter_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                        )
                        NotesYellowCheckButton(
                            onClick = { onConfirm(config) },
                            enabled = config.hasActiveFilter,
                            size = 44.dp,
                        )
                    }

                    // Active filter dropdown popover menu
            val openKind = activeMenu
            if (openKind != null) {
                val menuItems = buildFilterMenuItems(
                    kind = openKind,
                    config = config,
                    onUpdate = { config = it },
                )
                val defaultAnchor = when (openKind) {
                    FilterMenuKind.MATCH_MODE -> Rect(280f, 380f, 480f, 450f)
                    FilterMenuKind.TAG -> Rect(900f, 680f, 1200f, 760f)
                    FilterMenuKind.CREATED_DATE -> Rect(900f, 840f, 1200f, 920f)
                    FilterMenuKind.EDITED_DATE -> Rect(900f, 1000f, 1200f, 1080f)
                    FilterMenuKind.CHECKLIST -> Rect(900f, 1160f, 1200f, 1240f)
                    FilterMenuKind.ATTACHMENT -> Rect(900f, 1320f, 1200f, 1400f)
                    FilterMenuKind.FOLDER -> Rect(900f, 1480f, 1200f, 1560f)
                    FilterMenuKind.QUICK_NOTE -> Rect(900f, 1640f, 1200f, 1720f)
                    FilterMenuKind.PINNED -> Rect(900f, 1800f, 1200f, 1880f)
                    FilterMenuKind.LOCKED -> Rect(900f, 1960f, 1200f, 2040f)
                }
                GlasmioCascadingMenu(
                    anchorBounds = anchorBounds ?: defaultAnchor,
                    items = menuItems,
                    title = stringResource(R.string.action_select),
                    expandedDescription = stringResource(R.string.action_expanded),
                    collapsedDescription = stringResource(R.string.action_collapsed),
                    onDismiss = { activeMenu = null },
                    useAccentIcons = false,
                    morphFromAnchor = false,
                    expandFromAnchor = Alignment.End,
                )
            }

            // Add new tag dialog (matching Todo-reminders' GlasmioAlertDialog)
            if (showAddTagDialog) {
                GlasmioAlertDialog(
                    visible = true,
                    onDismissRequest = { showAddTagDialog = false },
                    title = stringResource(R.string.filter_new_tag),
                    buttons = listOf(
                        GlasmioAlertButtonSpec(
                            label = stringResource(R.string.action_cancel),
                            role = GlasmioAlertButtonRole.Cancel,
                            onClick = { showAddTagDialog = false },
                        ),
                        GlasmioAlertButtonSpec(
                            label = stringResource(R.string.action_add),
                            role = GlasmioAlertButtonRole.Default,
                            enabled = newTagInput.text.trim().removePrefix("#").isNotBlank(),
                            onClick = {
                                val cleaned = newTagInput.text.trim().removePrefix("#").trim()
                                if (cleaned.isNotEmpty()) {
                                    val nextCatalog = catalogTags + cleaned
                                    catalogTags = nextCatalog
                                    runCatching { tagPrefs?.edit()?.putStringSet("tags", nextCatalog)?.apply() }
                                    val nextIncluded = if (config.selectedTags.any { it.equals(cleaned, ignoreCase = true) }) {
                                        config.selectedTags
                                    } else {
                                        config.selectedTags + cleaned
                                    }
                                    config = config.copy(
                                        selectedTags = nextIncluded,
                                        excludedTags = config.excludedTags.filterNot { it.equals(cleaned, ignoreCase = true) },
                                    )
                                }
                                showAddTagDialog = false
                            },
                        ),
                    ),
                    buttonLayout = GlasmioAlertButtonLayout.SideBySide,
                ) {
                    val focusRequester = remember { FocusRequester() }
                    val keyboard = LocalSoftwareKeyboardController.current
                    LaunchedEffect(Unit) {
                        runCatching {
                            focusRequester.requestFocus()
                            keyboard?.show()
                        }
                    }
                    GlasmioAlertFieldGroup {
                        GlasmioAlertTextField(
                            value = newTagInput,
                            onValueChange = { newTagInput = it },
                            placeholder = stringResource(R.string.filter_tag_name),
                            modifier = Modifier.focusRequester(focusRequester),
                        )
                    }
                }
            }
        }
            },
        )
    }
}

@Composable
private fun FilterSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    Text(
        text = text,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = colors.content,
        modifier = modifier.padding(start = 10.dp, top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun FilterGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = GlasmioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedRectangle(26.dp))
            .background(colors.elevatedBackground),
        content = content,
    )
}

@Composable
private fun FilterConditionEntry(
    kind: FilterMenuKind,
    config: SmartFilterConfig,
    showTopSeparator: Boolean,
    availableTags: List<String>,
    availableFolders: List<NoteFolderModel>,
    onOpenMenu: (Rect) -> Unit,
    onUpdateConfig: (SmartFilterConfig) -> Unit,
    onRequestAddTag: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val rowSpec = when (kind) {
        FilterMenuKind.TAG -> {
            val mode = config.effectiveTagFilterMode
            FilterRowSpec("number", NotesPalette.FilterTag, stringResource(R.string.filter_tags), mode.localizedLabel(), mode != TagsFilterOption.OFF)
        }
        FilterMenuKind.CREATED_DATE -> FilterRowSpec(
            "calendar", NotesPalette.FilterCreated, stringResource(R.string.filter_date_created), config.createdDate.localizedLabel(), config.createdDate != DateFilterOption.OFF,
        )
        FilterMenuKind.EDITED_DATE -> FilterRowSpec(
            "pencil", NotesPalette.FilterEdited, stringResource(R.string.filter_date_edited), config.editedDate.localizedLabel(), config.editedDate != DateFilterOption.OFF,
        )
        FilterMenuKind.CHECKLIST -> FilterRowSpec(
            "checklist", NotesPalette.FilterChecklist, stringResource(R.string.filter_checklists), config.checklist.localizedLabel(), config.checklist != ChecklistFilterOption.OFF,
        )
        FilterMenuKind.ATTACHMENT -> FilterRowSpec(
            "paperclip", NotesPalette.FilterAttachment, stringResource(R.string.editor_attachments), config.attachment.localizedLabel(), config.attachment != AttachmentFilterOption.OFF,
        )
        FilterMenuKind.FOLDER -> FilterRowSpec(
            "folder.fill", NotesPalette.FilterFolder, stringResource(R.string.filter_folders), config.folder.localizedLabel(), config.folder != FolderFilterOption.OFF,
        )
        FilterMenuKind.QUICK_NOTE -> FilterRowSpec(
            "note.text", NotesPalette.FilterQuickNote, stringResource(R.string.filter_quick_notes), config.quickNote.localizedLabel(), config.quickNote != ToggleFilterOption.OFF,
        )
        FilterMenuKind.PINNED -> FilterRowSpec(
            "pin.fill", NotesPalette.FilterPinned, stringResource(R.string.filter_pinned_notes), config.pinned.localizedLabel(), config.pinned != ToggleFilterOption.OFF,
        )
        FilterMenuKind.LOCKED -> FilterRowSpec(
            "lock.fill", NotesPalette.FilterLocked, stringResource(R.string.filter_locked), config.locked.localizedLabel(), config.locked != ToggleFilterOption.OFF,
        )
        FilterMenuKind.MATCH_MODE -> FilterRowSpec("number", NotesPalette.FilterTag, "", "", false)
    }

    if (showTopSeparator) {
        HorizontalDivider(
            modifier = Modifier.padding(start = 60.dp),
            thickness = 0.5.dp,
            color = colors.separator,
        )
    }

    var rowBounds by remember { mutableStateOf(Rect.Zero) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .onGloballyPositioned { rowBounds = it.boundsInRoot() }
            .clickable { onOpenMenu(rowBounds) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NotesBadgeIcon(
            systemName = rowSpec.icon,
            backgroundColor = rowSpec.badge,
            size = 30.dp,
            cornerRadius = 8.dp,
            iconSize = 17.dp,
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = rowSpec.title,
            fontSize = 17.sp,
            color = colors.content,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = rowSpec.valueLabel,
            fontSize = 16.sp,
            color = if (rowSpec.active) NotesPalette.YellowText else colors.secondaryContent,
        )
        Spacer(Modifier.width(4.dp))
        SfIcon(
            systemName = "chevron.up.chevron.down",
            contentDescription = null,
            tint = if (rowSpec.active) NotesPalette.YellowText else colors.secondaryContent,
            modifier = Modifier.size(14.dp),
        )
    }

    // Expandable inline tag chip picker (matching Todo-reminders: Unselected -> Included -> Excluded -> Unselected)
    if (kind == FilterMenuKind.TAG) {
        val tagMode = config.effectiveTagFilterMode
        val showTagChips = tagMode == TagsFilterOption.ANY_SELECTED_TAGS ||
            tagMode == TagsFilterOption.ALL_SELECTED_TAGS
        AnimatedVisibility(
            visible = showTagChips,
            enter = expandVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(),
            exit = shrinkVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            ) + fadeOut(),
        ) {
            NoteTagsSelectionRow(
                availableTags = availableTags,
                includedTags = config.selectedTags,
                excludedTags = config.excludedTags,
                onToggleTag = { tag ->
                    val isInc = config.selectedTags.any { it.equals(tag, ignoreCase = true) }
                    val isExc = config.excludedTags.any { it.equals(tag, ignoreCase = true) }
                    val nextInc = config.selectedTags.filterNot { it.equals(tag, ignoreCase = true) }
                    val nextExc = config.excludedTags.filterNot { it.equals(tag, ignoreCase = true) }
                    onUpdateConfig(
                        when {
                            !isInc && !isExc -> config.copy(selectedTags = nextInc + tag, excludedTags = nextExc)
                            isInc -> config.copy(selectedTags = nextInc, excludedTags = nextExc + tag)
                            else -> config.copy(selectedTags = nextInc, excludedTags = nextExc)
                        },
                    )
                },
                onAddTagClick = onRequestAddTag,
            )
        }
    }

    // Expandable relative days stepper for Created/Edited dates
    if (kind == FilterMenuKind.CREATED_DATE && config.createdDate == DateFilterOption.RELATIVE_RANGE) {
        RelativeDaysStepperRow(
            days = config.createdRelativeDays,
            onChangeDays = { onUpdateConfig(config.copy(createdRelativeDays = it)) },
        )
    }
    if (kind == FilterMenuKind.EDITED_DATE && config.editedDate == DateFilterOption.RELATIVE_RANGE) {
        RelativeDaysStepperRow(
            days = config.editedRelativeDays,
            onChangeDays = { onUpdateConfig(config.copy(editedRelativeDays = it)) },
        )
    }

    // Expandable folder chip picker when Include / Exclude selected folders is chosen
    if (kind == FilterMenuKind.FOLDER && config.folder != FolderFilterOption.OFF && availableFolders.isNotEmpty()) {
        FolderChipsSelectionRow(
            folders = availableFolders,
            selectedGuids = config.selectedFolderGuids,
            excludeMode = config.folder == FolderFilterOption.EXCLUDE_SELECTED,
            onToggleFolder = { guid ->
                val next = if (guid in config.selectedFolderGuids) {
                    config.selectedFolderGuids - guid
                } else {
                    config.selectedFolderGuids + guid
                }
                onUpdateConfig(config.copy(selectedFolderGuids = next))
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteTagsSelectionRow(
    availableTags: List<String>,
    includedTags: List<String>,
    excludedTags: List<String>,
    onToggleTag: (String) -> Unit,
    onAddTagClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val accent = NotesPalette.Yellow
    val unselectedBg = if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            thickness = 0.5.dp,
            color = colors.separator,
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Circular + button to create a new tag
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f))
                    .clickable(role = Role.Button, onClick = onAddTagClick),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(
                    systemName = "plus",
                    contentDescription = stringResource(R.string.filter_new_tag),
                    tint = NotesPalette.YellowText,
                    modifier = Modifier.size(16.dp),
                )
            }

            availableTags.forEach { tag ->
                val state = when {
                    includedTags.any { it.equals(tag, ignoreCase = true) } -> NoteTagChipState.INCLUDED
                    excludedTags.any { it.equals(tag, ignoreCase = true) } -> NoteTagChipState.EXCLUDED
                    else -> NoteTagChipState.UNSELECTED
                }
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .then(
                            when (state) {
                                NoteTagChipState.INCLUDED -> Modifier.background(accent)
                                NoteTagChipState.EXCLUDED -> Modifier.border(1.5.dp, accent, CircleShape)
                                NoteTagChipState.UNSELECTED -> Modifier.background(unselectedBg)
                            },
                        )
                        .clickable(role = Role.Button) { onToggleTag(tag) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "#$tag",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = when (state) {
                            NoteTagChipState.INCLUDED -> Color.White
                            NoteTagChipState.EXCLUDED -> NotesPalette.YellowText
                            NoteTagChipState.UNSELECTED -> colors.content
                        },
                        textDecoration = if (state == NoteTagChipState.EXCLUDED) {
                            TextDecoration.LineThrough
                        } else {
                            TextDecoration.None
                        },
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.filter_tap_cycle_hint),
            fontSize = 12.sp,
            color = colors.tertiaryContent,
            modifier = Modifier.padding(start = 16.dp, bottom = 12.dp),
        )
    }
}

@Composable
private fun RelativeDaysStepperRow(
    days: Int,
    onChangeDays: (Int) -> Unit,
) {
    val colors = GlasmioTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            modifier = Modifier.padding(start = 60.dp),
            thickness = 0.5.dp,
            color = colors.separator,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.filter_last_n_days, days),
                fontSize = 16.sp,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA))
                        .clickable(enabled = days > 1) { onChangeDays((days - 1).coerceAtLeast(1)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("-", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.content)
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA))
                        .clickable(enabled = days < 365) { onChangeDays((days + 1).coerceAtMost(365)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.content)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderChipsSelectionRow(
    folders: List<NoteFolderModel>,
    selectedGuids: List<String>,
    excludeMode: Boolean,
    onToggleFolder: (String) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val accent = NotesPalette.Yellow
    val unselectedBg = if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            thickness = 0.5.dp,
            color = colors.separator,
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            folders.forEach { folder ->
                val selected = folder.guid in selectedGuids
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .then(
                            when {
                                selected && excludeMode -> Modifier.border(1.5.dp, accent, CircleShape)
                                selected -> Modifier.background(accent)
                                else -> Modifier.background(unselectedBg)
                            },
                        )
                        .clickable { onToggleFolder(folder.guid) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = folder.localizedTitle(),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            selected && excludeMode -> NotesPalette.YellowText
                            selected -> Color.White
                            else -> colors.content
                        },
                        textDecoration = if (selected && excludeMode) TextDecoration.LineThrough else TextDecoration.None,
                    )
                }
            }
        }
    }
}

private data class FilterRowSpec(
    val icon: String,
    val badge: Color,
    val title: String,
    val valueLabel: String,
    val active: Boolean,
)

@Composable
private fun buildFilterMenuItems(
    kind: FilterMenuKind,
    config: SmartFilterConfig,
    onUpdate: (SmartFilterConfig) -> Unit,
): List<GlasmioCascadingMenuItem> = when (kind) {
    FilterMenuKind.MATCH_MODE -> FilterMatchMode.entries.map { mode ->
        GlasmioCascadingMenuItem(
            title = mode.localizedLabel(),
            systemName = if (config.matchMode == mode) "checkmark" else null,
            onClick = { onUpdate(config.copy(matchMode = mode)) },
        )
    }
    // Exact 1 / 3 / 1 layout matching Todo-reminders:
    //   关
    //   ---
    //   任意标签 / 任意所选标签 / 所有所选标签
    //   ---
    //   无标签
    FilterMenuKind.TAG -> {
        val current = config.effectiveTagFilterMode
        TagsFilterOption.entries.map { opt ->
            GlasmioCascadingMenuItem(
                title = opt.localizedLabel(),
                systemName = if (current == opt) "checkmark" else null,
                separatorBefore = opt == TagsFilterOption.ANY_TAG || opt == TagsFilterOption.NO_TAGS,
                onClick = {
                    onUpdate(
                        when (opt) {
                            TagsFilterOption.OFF -> config.copy(
                                tagFilterOn = false,
                                tagFilterMode = TagsFilterOption.OFF,
                                selectedTags = emptyList(),
                                excludedTags = emptyList(),
                            )
                            TagsFilterOption.ANY_TAG -> config.copy(
                                tagFilterOn = true,
                                tagFilterMode = TagsFilterOption.ANY_TAG,
                                selectedTags = emptyList(),
                                excludedTags = emptyList(),
                            )
                            TagsFilterOption.ANY_SELECTED_TAGS -> config.copy(
                                tagFilterOn = true,
                                tagFilterMode = TagsFilterOption.ANY_SELECTED_TAGS,
                            )
                            TagsFilterOption.ALL_SELECTED_TAGS -> config.copy(
                                tagFilterOn = true,
                                tagFilterMode = TagsFilterOption.ALL_SELECTED_TAGS,
                            )
                            TagsFilterOption.NO_TAGS -> config.copy(
                                tagFilterOn = true,
                                tagFilterMode = TagsFilterOption.NO_TAGS,
                                selectedTags = emptyList(),
                                excludedTags = emptyList(),
                            )
                        },
                    )
                },
            )
        }
    }
    FilterMenuKind.CREATED_DATE -> dateMenuItems(config.createdDate) {
        onUpdate(config.copy(createdDate = it))
    }
    FilterMenuKind.EDITED_DATE -> dateMenuItems(config.editedDate) {
        onUpdate(config.copy(editedDate = it))
    }
    // 1 / 3 / 1 layout matching Apple Notes & Todo-reminders
    FilterMenuKind.CHECKLIST -> listOf(
        ChecklistFilterOption.OFF,
        ChecklistFilterOption.ANY,
        ChecklistFilterOption.UNCHECKED,
        ChecklistFilterOption.CHECKED,
        ChecklistFilterOption.NONE,
    ).map { opt ->
        GlasmioCascadingMenuItem(
            title = opt.localizedLabel(),
            systemName = if (config.checklist == opt) "checkmark" else null,
            separatorBefore = opt == ChecklistFilterOption.ANY || opt == ChecklistFilterOption.NONE,
            onClick = { onUpdate(config.copy(checklist = opt)) },
        )
    }
    // 1 / 7 / 1 layout: 关 | 任意..文稿 | 无附件
    FilterMenuKind.ATTACHMENT -> AttachmentFilterOption.entries.map { opt ->
        GlasmioCascadingMenuItem(
            title = opt.localizedLabel(),
            systemName = if (config.attachment == opt) "checkmark" else null,
            separatorBefore = opt == AttachmentFilterOption.ANY || opt == AttachmentFilterOption.NONE,
            onClick = { onUpdate(config.copy(attachment = opt)) },
        )
    }
    // 1 / 2 layout
    FilterMenuKind.FOLDER -> FolderFilterOption.entries.mapIndexed { i, opt ->
        GlasmioCascadingMenuItem(
            title = opt.localizedLabel(),
            systemName = if (config.folder == opt) "checkmark" else null,
            separatorBefore = i == 1,
            onClick = { onUpdate(config.copy(folder = opt)) },
        )
    }
    // 1 / 2 layout
    FilterMenuKind.QUICK_NOTE -> toggleMenuItems(config.quickNote) { onUpdate(config.copy(quickNote = it)) }
    FilterMenuKind.PINNED -> toggleMenuItems(config.pinned) { onUpdate(config.copy(pinned = it)) }
    FilterMenuKind.LOCKED -> toggleMenuItems(config.locked) { onUpdate(config.copy(locked = it)) }
}

@Composable
private fun dateMenuItems(
    selected: DateFilterOption,
    onSelect: (DateFilterOption) -> Unit,
): List<GlasmioCascadingMenuItem> = listOf(
    GlasmioCascadingMenuItem(
        title = DateFilterOption.OFF.localizedLabel(),
        systemName = if (selected == DateFilterOption.OFF) "checkmark" else null,
        onClick = { onSelect(DateFilterOption.OFF) },
    ),
    GlasmioCascadingMenuItem(
        title = DateFilterOption.TODAY.localizedLabel(),
        systemName = if (selected == DateFilterOption.TODAY) "checkmark" else null,
        separatorBefore = true,
        onClick = { onSelect(DateFilterOption.TODAY) },
    ),
    GlasmioCascadingMenuItem(
        title = DateFilterOption.YESTERDAY.localizedLabel(),
        systemName = if (selected == DateFilterOption.YESTERDAY) "checkmark" else null,
        onClick = { onSelect(DateFilterOption.YESTERDAY) },
    ),
    GlasmioCascadingMenuItem(
        title = DateFilterOption.LAST_7_DAYS.localizedLabel(),
        systemName = if (selected == DateFilterOption.LAST_7_DAYS) "checkmark" else null,
        onClick = { onSelect(DateFilterOption.LAST_7_DAYS) },
    ),
    GlasmioCascadingMenuItem(
        title = DateFilterOption.LAST_30_DAYS.localizedLabel(),
        systemName = if (selected == DateFilterOption.LAST_30_DAYS) "checkmark" else null,
        onClick = { onSelect(DateFilterOption.LAST_30_DAYS) },
    ),
    GlasmioCascadingMenuItem(
        title = stringResource(R.string.action_custom),
        separatorBefore = true,
        children = listOf(
            DateFilterOption.RELATIVE_RANGE,
            DateFilterOption.SPECIFIC_RANGE,
            DateFilterOption.ON_DATE,
            DateFilterOption.BEFORE_DATE,
            DateFilterOption.AFTER_DATE,
        ).map { opt ->
            GlasmioCascadingMenuItem(
                title = opt.localizedLabel(),
                systemName = if (selected == opt) "checkmark" else null,
                onClick = { onSelect(opt) },
            )
        },
    ),
)

@Composable
private fun toggleMenuItems(
    selected: ToggleFilterOption,
    onSelect: (ToggleFilterOption) -> Unit,
): List<GlasmioCascadingMenuItem> = ToggleFilterOption.entries.mapIndexed { i, opt ->
    GlasmioCascadingMenuItem(
        title = opt.localizedLabel(),
        systemName = if (selected == opt) "checkmark" else null,
        separatorBefore = i == 1,
        onClick = { onSelect(opt) },
    )
}

@Composable
private fun PreviewFiltersShell(
    menu: String? = null,
    initialConfig: SmartFilterConfig = SmartFilterConfig(),
) {
    NotesTheme(darkTheme = false) {
        GlasmioIconProvider(resolver = NotesIconResolver) {
            GlasmioBackdropHost(
                modifier = Modifier.fillMaxSize(),
                sampledContent = { Box(Modifier.fillMaxSize().background(NotesPalette.GroupedBackground)) },
                overlayContent = {
                    SmartFolderFiltersSheet(
                        initialConfig = initialConfig,
                        availableTags = listOf("工作", "买菜", "灵感", "紧急"),
                        availableFolders = SampleNotesFixtures.folders.filter { !it.isSmart && !it.isTrash && !it.isVirtualAll },
                        onDismiss = {},
                        onConfirm = {},
                        previewOpenMenu = menu,
                        skipEnterAnimation = true,
                    )
                },
            )
        }
    }
}

@Preview(name = "01-过滤条件总览", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersOverview() = PreviewFiltersShell()

@Preview(name = "已启用过滤条件与标签芯片", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersEnabledAndTagChips() = PreviewFiltersShell(
    initialConfig = SmartFilterConfig(
        tagFilterOn = true,
        tagFilterMode = TagsFilterOption.ANY_SELECTED_TAGS,
        selectedTags = listOf("工作"),
        excludedTags = listOf("买菜"),
        pinned = ToggleFilterOption.INCLUDE,
    ),
)

@Preview(name = "标签131菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersTagMenu() = PreviewFiltersShell(menu = "tag")

@Preview(name = "02-创建日期菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersCreatedMenu() = PreviewFiltersShell("created")

@Preview(name = "03-核对清单菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersChecklistMenu() = PreviewFiltersShell("checklist")

@Preview(name = "04-附件菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersAttachmentMenu() = PreviewFiltersShell("attachment")

@Preview(name = "05-文件夹菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersFolderMenu() = PreviewFiltersShell("folder")

@Preview(name = "06-快速备忘录菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersQuickMenu() = PreviewFiltersShell("quick")

@Preview(name = "07-置顶备忘录菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersPinMenu() = PreviewFiltersShell("pin")

@Preview(name = "08-已锁定菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersLockMenu() = PreviewFiltersShell("lock")

@Preview(name = "暗色-已启用过滤条件", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFiltersDark() {
    NotesTheme(darkTheme = true) {
        GlasmioIconProvider(resolver = NotesIconResolver) {
            GlasmioBackdropHost(
                modifier = Modifier.fillMaxSize(),
                sampledContent = { Box(Modifier.fillMaxSize().background(GlasmioTheme.colors.groupedBackground)) },
                overlayContent = {
                    SmartFolderFiltersSheet(
                        initialConfig = SmartFilterConfig(
                            tagFilterOn = true,
                            tagFilterMode = TagsFilterOption.ANY_SELECTED_TAGS,
                            selectedTags = listOf("工作"),
                            excludedTags = listOf("买菜"),
                        ),
                        availableTags = listOf("工作", "买菜", "灵感"),
                        onDismiss = {},
                        onConfirm = {},
                        skipEnterAnimation = true,
                    )
                },
            )
        }
    }
}
