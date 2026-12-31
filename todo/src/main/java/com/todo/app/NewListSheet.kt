package com.todo.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import io.github.neoruaa.glasmio.core.LocalGlassDimensions
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.LocalGlasmioIconResolver
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge
import io.github.neoruaa.glasmio.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class NewListTab {
    NewList,
    Templates,
}

private enum class ListTypeOption(val labelResId: Int) {
    Standard(R.string.list_type_standard),
    Groceries(R.string.list_type_groceries),
    SmartList(R.string.list_type_smart_list),
    ;

    fun toUserListType(): UserListType = when (this) {
        Groceries -> UserListType.Groceries
        SmartList -> UserListType.SmartList
        Standard -> UserListType.Standard
    }
}

internal fun allowedEditableListTypes(editingListType: UserListType?): List<UserListType> = when (editingListType) {
    null -> listOf(UserListType.Standard, UserListType.Groceries, UserListType.SmartList)
    UserListType.SmartList -> listOf(UserListType.SmartList)
    UserListType.Standard, UserListType.Groceries -> listOf(UserListType.Standard, UserListType.Groceries)
}

internal fun smartListConversionTag(listName: String): String =
    listName.trim().removePrefix("#").trim().replace(Regex("\\s+"), "-").ifEmpty { "list" }

internal fun defaultConversionTargetList(source: UserList, allLists: List<UserList>): UserList? {
    if (source.isGroup || source.listType == UserListType.SmartList || source.isShared) return null
    val isCloud = source.id.startsWith(ICLOUD_ID_PREFIX)
    val candidates = allLists.filter {
        !it.isGroup &&
            it.listType != UserListType.SmartList &&
            !it.isShared &&
            it.id.startsWith(ICLOUD_ID_PREFIX) == isCloud
    }
    val defaultList = if (isCloud) {
        candidates.firstOrNull { it.listType == UserListType.Standard } ?: candidates.firstOrNull()
    } else {
        candidates.firstOrNull { it.id == "reminders" }
            ?: candidates.firstOrNull { it.listType == UserListType.Standard }
            ?: candidates.firstOrNull()
    }
    if (defaultList == null || defaultList.id == source.id) return null
    return defaultList
}

internal data class SmartListConversionResult(
    val lists: List<UserList>,
    val newSmartListId: String,
    val tagName: String,
    val targetListId: String,
)

private fun appendTagUnique(tags: List<String>, tag: String): List<String> {
    val clean = tag.trim().removePrefix("#").trim()
    if (clean.isEmpty()) return tags
    return if (tags.any { it.trim().removePrefix("#").equals(clean, ignoreCase = true) }) tags else tags + clean
}

internal fun convertListToSmartList(
    allLists: List<UserList>,
    sourceListId: String,
    name: String,
    color: Color,
    icon: String,
    newSmartListId: String = "list-smart-${System.nanoTime()}",
): SmartListConversionResult? {
    val sourceIndex = allLists.indexOfFirst { it.id == sourceListId }
    if (sourceIndex < 0) return null
    val source = allLists[sourceIndex]
    val target = defaultConversionTargetList(source, allLists) ?: return null
    val finalName = name.trim().ifBlank { source.name }
    val tagName = smartListConversionTag(finalName)
    val movedReminders = buildList {
        for (rem in source.reminders) {
            add(
                rem.copy(
                    sectionId = null,
                    subtasks = emptyList(),
                    tags = appendTagUnique(rem.tags, tagName),
                ),
            )
            for (sub in rem.subtasks) {
                val base = sub.details ?: ListReminder(
                    id = sub.id,
                    title = sub.title,
                    completed = sub.completed,
                )
                add(
                    base.copy(
                        id = sub.id,
                        title = sub.title,
                        completed = sub.completed,
                        sectionId = null,
                        subtasks = emptyList(),
                        tags = appendTagUnique(base.tags, tagName),
                    ),
                )
            }
        }
    }
    val resolvedIcon = if (icon == STANDARD_LIST_ICON || icon == GROCERIES_LIST_ICON) SMART_LIST_ICON else icon
    val smartList = UserList(
        id = newSmartListId,
        name = finalName,
        color = color,
        icon = resolvedIcon,
        count = 0,
        reminders = emptyList(),
        sections = emptyList(),
        sort = source.sort,
        ascending = source.ascending,
        isGroup = false,
        parentGroupId = null,
        listType = UserListType.SmartList,
        smartFilters = SmartListFiltersState(
            matchMode = SmartFilterMatchMode.All,
            tags = TagsFilterOption.AllSelectedTags,
            includedTags = listOf(tagName),
        ),
    )
    val updatedLists = allLists.mapIndexed { idx, list ->
        when {
            idx == sourceIndex -> smartList
            list.id == target.id -> {
                val combined = list.reminders + movedReminders
                list.copy(
                    reminders = combined,
                    count = combined.count { !it.completed },
                )
            }
            else -> list
        }
    }
    return SmartListConversionResult(
        lists = updatedLists,
        newSmartListId = newSmartListId,
        tagName = tagName,
        targetListId = target.id,
    )
}

private data class AppleListColorPair(
    val light: Color,
    val dark: Color,
)

private val AppleListColorPairs = listOf(
    AppleListColorPair(Color(0xFFFF3B30), Color(0xFFFF453A)), // Red
    AppleListColorPair(Color(0xFFFF9500), Color(0xFFFF9F0A)), // Orange
    AppleListColorPair(Color(0xFFFFCC00), Color(0xFFFFD60A)), // Yellow
    AppleListColorPair(Color(0xFF34C759), Color(0xFF30D158)), // Green
    AppleListColorPair(Color(0xFF5AC8FA), Color(0xFF64D2FF)), // Light Blue
    AppleListColorPair(Color(0xFF007AFF), Color(0xFF0A84FF)), // Blue
    AppleListColorPair(Color(0xFF5856D6), Color(0xFF5E5CE6)), // Indigo
    AppleListColorPair(Color(0xFFFF5C7C), Color(0xFFFF6482)), // Pink (Rose)
    AppleListColorPair(Color(0xFFAF52DE), Color(0xFFBF5AF2)), // Purple
    AppleListColorPair(Color(0xFFA2845E), Color(0xFFAC8E68)), // Brown
    AppleListColorPair(Color(0xFF5B626A), Color(0xFF686E75)), // Gray
    AppleListColorPair(Color(0xFFD49B92), Color(0xFFE0A39A)), // Rose Taupe
)

internal fun newListPalette(isDark: Boolean): List<Color> =
    AppleListColorPairs.map { if (isDark) it.dark else it.light }

private fun normalizeListColorForTheme(color: Color, isDark: Boolean): Color {
    val legacyPink = Color(0xFFFF2D55)
    val legacyPinkDark = Color(0xFFFF375F)
    val legacyGray = Color(0xFF5E646A)
    val legacyTaupe = Color(0xFFC69C8E)
    if (color == legacyPink || color == legacyPinkDark) {
        return if (isDark) AppleListColorPairs[7].dark else AppleListColorPairs[7].light
    }
    if (color == legacyGray) {
        return if (isDark) AppleListColorPairs[10].dark else AppleListColorPairs[10].light
    }
    if (color == legacyTaupe) {
        return if (isDark) AppleListColorPairs[11].dark else AppleListColorPairs[11].light
    }
    val matched = AppleListColorPairs.firstOrNull { it.light == color || it.dark == color }
    return if (matched != null) {
        if (isDark) matched.dark else matched.light
    } else {
        color
    }
}

internal val NewListIcons = listOf(
    "face.smiling", "list.bullet", "cart.fill", "bag.fill", "bookmark.fill", "key.fill", "gift.fill", "birthday.cake.fill", "graduationcap.fill",
    "backpack.fill", "pencil.and.ruler.fill", "doc.fill", "book.fill", "wallet.pass.fill", "creditcard.fill", "banknote.fill",
    "dumbbell.fill", "figure.run", "fork.knife", "wineglass.fill", "pills.fill", "stethoscope", "chair.lounge.fill",
    "house.fill", "building.2.fill", "building.columns.fill", "tent.fill", "tv.fill", "music.note", "tv.and.mediabox",
    "gamecontroller.fill", "headphones", "leaf.fill", "carrot.fill", "figure.stand", "figure.2", "figure.2.and.child.holdinghands",
)

@Composable
internal fun NewListSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    editingList: UserList? = null,
    templates: List<ListTemplate> = emptyList(),
    onUseTemplate: (ListTemplate) -> Unit = {},
    onChangeTemplates: (List<ListTemplate>) -> Unit = {},
    startWithTemplates: Boolean = false,
    titleOverride: String? = null,
    initialName: String = "",
    initialListType: UserListType = UserListType.Standard,
    initialSmartFilters: SmartListFiltersState? = null,
    existingTags: List<String> = emptyList(),
    availableLists: List<UserList> = emptyList(),
    conversionTargetList: UserList? = null,
    onConvertToSmartList: ((name: String, color: Color, icon: String) -> Unit)? = null,
    onConfirm: (name: String, color: Color, icon: String, listType: UserListType) -> Unit = { _, _, _, _ -> },
    onConfirmWithFilters: ((name: String, color: Color, icon: String, listType: UserListType, smartFilters: SmartListFiltersState?) -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val topBarBlurProgress = rememberGlasmioHeaderScrollEdge(listState)

    var retainedTemplatesMode by remember { mutableStateOf(startWithTemplates) }
    var retainedEditingList by remember { mutableStateOf(editingList) }
    SideEffect {
        if (visible) { retainedTemplatesMode = startWithTemplates; retainedEditingList = editingList }
    }
    val displayedTemplatesMode = if (visible) startWithTemplates else retainedTemplatesMode
    val displayedEditingList = if (visible) editingList else retainedEditingList
    var selectedTab by remember { mutableStateOf(NewListTab.NewList) }
    var templateEditing by remember { mutableStateOf(false) }
    var listName by remember { mutableStateOf("") }
    var selectedListType by remember { mutableStateOf(ListTypeOption.Standard) }
    var selectedColor by remember { mutableStateOf(STANDARD_LIST_COLOR) }
    var selectedIcon by remember { mutableStateOf("list.bullet") }
    var discardMenuExpanded by remember { mutableStateOf(false) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showConvertConfirm by remember { mutableStateOf(false) }
    var smartFilters by remember { mutableStateOf(SmartListFiltersState()) }
    val xmarkMenuAnchor = rememberGlasmioMenuAnchorState()
    val hasChanges = if (editingList != null) {
        listName != editingList.name ||
            selectedColor != normalizeListColorForTheme(editingList.color, colors.isDark) ||
            selectedIcon != editingList.resolvedIcon() ||
            selectedListType.toUserListType() != editingList.listType ||
            (selectedListType == ListTypeOption.SmartList && smartFilters != (editingList.smartFilters ?: SmartListFiltersState()))
    } else {
        listName != initialName ||
            selectedColor != STANDARD_LIST_COLOR ||
            selectedIcon != "list.bullet" ||
            selectedListType.toUserListType() != initialListType ||
            (selectedListType == ListTypeOption.SmartList && smartFilters != (initialSmartFilters ?: SmartListFiltersState()))
    }

    LaunchedEffect(visible, editingList, initialName, initialListType, initialSmartFilters, colors.isDark) {
        if (visible) {
            selectedTab = if (editingList == null && startWithTemplates) NewListTab.Templates else NewListTab.NewList
            templateEditing = false
            listName = editingList?.name ?: initialName
            val resolvedInitialType = editingList?.listType ?: initialListType
            selectedListType = when (resolvedInitialType) {
                UserListType.Groceries -> ListTypeOption.Groceries
                UserListType.SmartList -> ListTypeOption.SmartList
                else -> ListTypeOption.Standard
            }
            selectedColor = editingList?.color?.let { normalizeListColorForTheme(it, colors.isDark) }
                ?: defaultListColorForType(resolvedInitialType)
            selectedIcon = editingList?.resolvedIcon() ?: defaultListIconForType(resolvedInitialType)
            discardMenuExpanded = false
            showFiltersSheet = false
            showConvertConfirm = false
            smartFilters = editingList?.smartFilters ?: initialSmartFilters ?: SmartListFiltersState()
        }
    }

    val newListTitle = titleOverride ?: stringResource(if (displayedEditingList != null) R.string.list_info_title else R.string.action_new_list)
    val templatesTitle = stringResource(R.string.tab_templates)

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        title = newListTitle,
        topBarBlurProgress = topBarBlurProgress,
        showGrabber = false,
        onDismissAttempt = if (hasChanges) {
            { if (!discardMenuExpanded) discardMenuExpanded = true }
        } else null,
        topBar = {
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                GlasmioSheetTopToolbar(
                    title = if (displayedTemplatesMode) templatesTitle else newListTitle,
                    navigation = {
                        AnimatedVisibility(visible = !displayedTemplatesMode || !templateEditing, enter = fadeIn() + scaleIn(initialScale = .85f), exit = fadeOut() + scaleOut(targetScale = .85f)) {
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
                                anchor = {}
                            ) { _, close ->
                                Text(
                                    text = stringResource(R.string.discard_sheet_title),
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
                        }
                    },
                    actions = {
                        if (displayedTemplatesMode) {
                            val dimensions = LocalGlassDimensions.current
                            val buttonWidth by animateDpAsState(
                                if (templateEditing) dimensions.iconButtonSize else 68.dp,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow), label = "template action width",
                            )
                            val buttonHeight by animateDpAsState(
                                if (templateEditing) dimensions.iconButtonSize else dimensions.controlHeight,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow), label = "template action height",
                            )
                            Box(Modifier.width(68.dp).height(maxOf(dimensions.iconButtonSize, dimensions.controlHeight)), contentAlignment = Alignment.CenterEnd) {
                            GlassSurface(
                                onClick = { templateEditing = !templateEditing },
                                modifier = Modifier.width(buttonWidth).height(buttonHeight),
                                shape = CircleShape,
                                style = GlassSurfaceStyle.Navigation,
                                emphasis = if (templateEditing) GlassEmphasis.Prominent else GlassEmphasis.Regular,
                                navigationSurfaceColor = ConfirmationBlue.takeIf { templateEditing },
                                pixelSkinEnabled = !templateEditing,
                            ) {
                                Crossfade(targetState = templateEditing, label = "template action content") { editing ->
                                    if (editing) {
                                        SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White)
                                    } else {
                                        CalendarText(stringResource(R.string.copy_new_list_sheet_edit), color = colors.content, fontSize = 17.sp)
                                    }
                                }
                            }
                            }
                        } else {
                        val canConfirm = selectedTab == NewListTab.NewList && listName.isNotBlank()
                        ConfirmationIconButton(
                            onClick = {
                                if (canConfirm) {
                                    val allowed = allowedEditableListTypes(editingList?.listType)
                                    val requestedType = selectedListType.toUserListType()
                                    val resolvedType = if (requestedType in allowed) requestedType else (editingList?.listType ?: requestedType)
                                    val resolvedFilters = if (resolvedType == UserListType.SmartList) smartFilters else null
                                    if (onConfirmWithFilters != null) {
                                        onConfirmWithFilters(
                                            listName.trim(),
                                            selectedColor,
                                            selectedIcon,
                                            resolvedType,
                                            resolvedFilters,
                                        )
                                    } else {
                                        onConfirm(
                                            listName.trim(),
                                            selectedColor,
                                            selectedIcon,
                                            resolvedType,
                                        )
                                    }
                                }
                            },
                            enabled = canConfirm) {
                            SfIcon(
                                systemName = "checkmark",
                                contentDescription = stringResource(R.string.action_done),
                                tint = Color.White,
                            )
                        }
                        }
                    },
                )
                if (!displayedTemplatesMode && editingList == null) GlasmioSegmentedControl(
                    items = listOf(
                        NewListTab.NewList to newListTitle,
                        NewListTab.Templates to templatesTitle,
                    ),
                    selected = selectedTab,
                    onSelected = { selectedTab = it },
                    height = 48.dp,
                    trackColor = if (colors.isDark) Color(0xFF2C2C2E).copy(alpha = 0.72f) else Color(0xFFE5E5EA).copy(alpha = 0.72f),
                    indicatorColor = if (colors.isDark) Color(0xFF636366).copy(alpha = 0.78f) else Color(0xFFD1D1D6).copy(alpha = 0.78f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp, bottom = 10.dp),
                    itemContent = { tab, isSelected ->
                        val label = when (tab) {
                            NewListTab.NewList -> newListTitle
                            NewListTab.Templates -> templatesTitle
                        }
                        Text(
                            text = label,
                            style = TextStyle(
                                fontSize = 16.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = colors.content,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )
            }
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        if (displayedTemplatesMode) {
            TemplateLibraryContent(
                templates,
                onUseTemplate,
                onChangeTemplates,
                Modifier.fillMaxWidth().weight(1f).padding(top = sheetPadding.calculateTopPadding()),
                isEditing = templateEditing,
            )
        } else {
            val pagerState = androidx.compose.foundation.pager.rememberPagerState(
                initialPage = if (selectedTab == NewListTab.Templates) 1 else 0,
                pageCount = { 2 },
            )
            LaunchedEffect(selectedTab) {
                val targetPage = if (selectedTab == NewListTab.Templates) 1 else 0
                if (pagerState.currentPage != targetPage) {
                    pagerState.animateScrollToPage(targetPage)
                }
            }
            LaunchedEffect(pagerState.currentPage) {
                val tab = if (pagerState.currentPage == 1) NewListTab.Templates else NewListTab.NewList
                if (selectedTab != tab) {
                    selectedTab = tab
                }
            }
            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                if (page == 1) {
                    TemplateLibraryContent(
                        templates,
                        onUseTemplate,
                        onChangeTemplates,
                        Modifier.fillMaxSize().padding(top = sheetPadding.calculateTopPadding()),
                        isEditing = templateEditing,
                    )
                } else {
                    val editableTypes = allowedEditableListTypes(displayedEditingList?.listType)
                    NewListSheetContent(
                        selectedTab = selectedTab,
                        listName = listName,
                        onListNameChange = { listName = it },
                        selectedListType = selectedListType,
                        allowedListTypes = editableTypes.map {
                            when (it) {
                                UserListType.Groceries -> ListTypeOption.Groceries
                                UserListType.SmartList -> ListTypeOption.SmartList
                                UserListType.Standard -> ListTypeOption.Standard
                            }
                        },
                        onListTypeChange = { nextType ->
                            val nextUserType = nextType.toUserListType()
                            if (nextUserType !in editableTypes) return@NewListSheetContent
                            val prevType = selectedListType.toUserListType()
                            val prevDefault = defaultListIconForType(prevType)
                            val prevDefaultColor = defaultListColorForType(prevType)
                            selectedListType = nextType
                            if (selectedIcon == prevDefault ||
                                selectedIcon == STANDARD_LIST_ICON ||
                                selectedIcon == GROCERIES_LIST_ICON ||
                                selectedIcon == SMART_LIST_ICON
                            ) {
                                selectedIcon = defaultListIconForType(nextUserType)
                            }
                            if (editingList == null && (
                                    selectedColor == prevDefaultColor ||
                                        selectedColor == STANDARD_LIST_COLOR ||
                                        selectedColor == GROCERIES_LIST_COLOR ||
                                        selectedColor == SMART_LIST_COLOR
                                    )
                            ) {
                                selectedColor = defaultListColorForType(nextUserType)
                            }
                        },
                        onOpenEditFilters = { showFiltersSheet = true },
                        canConvertToSmartList = displayedEditingList != null && conversionTargetList != null && onConvertToSmartList != null,
                        onRequestConvertToSmartList = { showConvertConfirm = true },
                        selectedColor = selectedColor,
                        onColorChange = { selectedColor = it },
                        selectedIcon = selectedIcon,
                        onIconChange = { selectedIcon = it },
                        listState = listState,
                        topPadding = sheetPadding.calculateTopPadding() + 8.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    SmartListFiltersSheet(
        visible = showFiltersSheet,
        initialFilters = smartFilters,
        existingTags = existingTags,
        availableLists = availableLists,
        onDismissRequest = { showFiltersSheet = false },
        onConfirm = { updated ->
            smartFilters = updated
            showFiltersSheet = false
        },
    )

    if (displayedEditingList != null && conversionTargetList != null && onConvertToSmartList != null) {
        val previewTag = smartListConversionTag(listName.ifBlank { displayedEditingList.name })
        GlasmioAlertDialog(
            visible = showConvertConfirm,
            onDismissRequest = { showConvertConfirm = false },
            title = stringResource(R.string.convert_to_smart_list_title),
            message = stringResource(R.string.convert_to_smart_list_message, conversionTargetList.name, previewTag),
            buttons = listOf(
                GlasmioAlertButtonSpec(
                    label = stringResource(R.string.action_cancel),
                    onClick = { showConvertConfirm = false },
                    role = GlasmioAlertButtonRole.Cancel,
                ),
                GlasmioAlertButtonSpec(
                    label = stringResource(R.string.convert_to_smart_list_confirm),
                    onClick = {
                        showConvertConfirm = false
                        onConvertToSmartList(
                            listName.trim().ifBlank { displayedEditingList.name },
                            selectedColor,
                            selectedIcon,
                        )
                    },
                    role = GlasmioAlertButtonRole.Destructive,
                ),
            ),
        )
    }
}

@Composable
private fun NewListSheetContent(
    selectedTab: NewListTab,
    listName: String,
    onListNameChange: (String) -> Unit,
    selectedListType: ListTypeOption,
    allowedListTypes: List<ListTypeOption> = ListTypeOption.entries,
    onListTypeChange: (ListTypeOption) -> Unit,
    onOpenEditFilters: () -> Unit,
    canConvertToSmartList: Boolean = false,
    onRequestConvertToSmartList: () -> Unit = {},
    selectedColor: Color,
    onColorChange: (Color) -> Unit,
    selectedIcon: String,
    onIconChange: (String) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    topPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    val bottomOverscroll = remember { Animatable(0f) }
    val overscrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && bottomOverscroll.value < 0f && available.y > 0f) {
                    val next = (bottomOverscroll.value + available.y).coerceAtMost(0f)
                    val consumedY = next - bottomOverscroll.value
                    scope.launch { bottomOverscroll.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f) {
                    val distance = -bottomOverscroll.value
                    val resistance = 0.45f / (1f + distance / 200f)
                    val next = (bottomOverscroll.value + available.y * resistance).coerceAtMost(0f)
                    scope.launch { bottomOverscroll.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (bottomOverscroll.value < 0f) {
                    bottomOverscroll.animateTo(
                        0f,
                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    )
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (bottomOverscroll.value < 0f) {
                    bottomOverscroll.animateTo(
                        0f,
                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    )
                }
                return Velocity.Zero
            }
        }
    }
    LazyColumn(
        modifier = modifier
            .nestedScroll(overscrollConnection)
            .graphicsLayer { translationY = bottomOverscroll.value },
        state = listState,
        flingBehavior = rememberIosFlingBehavior(),
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = 32.dp,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
            if (selectedTab == NewListTab.Templates) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.no_templates),
                            color = colors.secondaryContent,
                            fontSize = 16.sp,
                        )
                    }
                }
            } else {
                // 第一张卡片：96dp 圆形渐变图标预览 + 居中的 List Name 输入框
                item {
                    GlasmioGroupedList(
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .then(
                                        if (reminderPixelOn()) Modifier.swipeActionSurface(selectedColor, CircleShape)
                                        else Modifier
                                            .shadow(
                                                elevation = 14.dp,
                                                shape = CircleShape,
                                                ambientColor = selectedColor.copy(alpha = 0.45f),
                                                spotColor = selectedColor.copy(alpha = 0.45f),
                                            )
                                            .clip(CircleShape)
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        selectedColor.copy(alpha = 0.82f),
                                                        selectedColor,
                                                    ),
                                                ),
                                            ),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                ListBadgeIcon(
                                    systemName = selectedIcon,
                                    badgeColor = selectedColor,
                                    modifier = Modifier.size(44.dp),
                                )
                            }

                            Spacer(Modifier.height(20.dp))

                            val fieldBg = if (colors.isDark) {
                                Color(0xFF636366).copy(alpha = 0.78f)
                            } else {
                                Color(0xFFD1D1D6).copy(alpha = 0.78f)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .calendarChip(fieldBg, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (listName.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.hint_list_name),
                                        color = colors.secondaryContent.copy(alpha = 0.6f),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                BasicTextField(
                                    value = listName,
                                    onValueChange = onListNameChange,
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = colors.content,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                    ),
                                    cursorBrush = SolidColor(colors.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }

                // 第二张卡片：List Type（Smart List 时一行变两行展开动画 + 底部提示词）
                item {
                    val parentResolver = LocalGlasmioIconResolver.current
                    val listTypeResolver = remember(parentResolver) {
                        GlasmioIconResolver { name ->
                            when (name) {
                                "gearshape.fill" -> Icons.Rounded.Settings
                                "chevron.up.chevron.down" -> Icons.Rounded.UnfoldMore
                                else -> parentResolver.resolve(name)
                            }
                        }
                    }
                    GlasmioIconProvider(resolver = listTypeResolver) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            GlasmioGroupedList(
                                modifier = Modifier.padding(horizontal = 20.dp),
                            ) {
                                GlasmioListRow(
                                    title = stringResource(R.string.label_list_type),
                                    showTopSeparator = false,
                                    leading = {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .calendarChip(selectedColor, RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            when (selectedListType) {
                                                ListTypeOption.Standard -> SfIcon(
                                                    systemName = "list.bullet",
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                ListTypeOption.Groceries -> SfIcon(
                                                    systemName = GROCERIES_LIST_ICON,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                ListTypeOption.SmartList -> SmartListFilterCircleIcon(
                                                    badgeColor = selectedColor,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    },
                                    trailing = {
                                        if (allowedListTypes.size <= 1) {
                                            Text(
                                                text = stringResource(selectedListType.labelResId),
                                                fontSize = 17.sp,
                                                color = colors.secondaryContent,
                                            )
                                        } else {
                                            GlasmioPopUpButton(
                                                selected = selectedListType,
                                                items = allowedListTypes,
                                                onSelected = onListTypeChange,
                                                label = { stringResource(it.labelResId) },
                                                tint = colors.secondaryContent,
                                                separatorBefore = { it == ListTypeOption.SmartList },
                                            )
                                        }
                                    },
                                )

                                AnimatedVisibility(
                                    visible = selectedListType == ListTypeOption.SmartList,
                                    enter = expandVertically(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ) + fadeIn(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ),
                                    exit = shrinkVertically(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ) + fadeOut(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ),
                                ) {
                                    GlasmioListRow(
                                        title = "",
                                        showTopSeparator = true,
                                        onClick = onOpenEditFilters,
                                        trailing = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.action_edit_filters),
                                                    fontSize = 17.sp,
                                                    color = colors.secondaryContent,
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

                            AnimatedContent(
                                targetState = when (selectedListType) {
                                    ListTypeOption.Groceries -> R.string.list_type_groceries_footer
                                    ListTypeOption.SmartList -> R.string.list_type_smart_list_footer
                                    ListTypeOption.Standard -> null
                                },
                                transitionSpec = {
                                    (fadeIn(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ) + expandVertically(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )) togetherWith (fadeOut(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ) + shrinkVertically(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    ))
                                },
                                label = "listTypeFooter",
                            ) { footerRes ->
                                if (footerRes != null) {
                                    Text(
                                        text = stringResource(footerRes),
                                        color = colors.secondaryContent,
                                        fontSize = 13.sp,
                                        lineHeight = 17.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 36.dp)
                                            .padding(top = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }

                // 第三张卡片：统一多色系圆形选择器 + 自定义
                item {
                    GlasmioGroupedList(
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        UnifiedColorPickerContent(
                            selectedColor = selectedColor,
                            onSelectColor = { picked -> if (picked != null) onColorChange(picked) },
                        )
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }

                // 第四张卡片：自适应列数图标选择网格
                item {
                    GlasmioGroupedList(
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        ListIconPickerGrid(selectedIcon = selectedIcon, onIconChange = onIconChange)
                    }
                }

                if (canConvertToSmartList) {
                    item { Spacer(Modifier.height(16.dp)) }
                    item {
                        GlasmioGroupedList(
                            modifier = Modifier.padding(horizontal = 20.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onRequestConvertToSmartList)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.action_convert_to_smart_list),
                                    color = colors.accent,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

internal val QuickListEmojis = listOf(
    "📝", "🛒", "🏠", "💼", "🎯", "📚", "💪", "✈️", "🎉", "💡", "❤️",
)

internal fun extractEmojiIcon(systemName: String?): String? {
    if (systemName == null || !systemName.startsWith("emoji:")) return null
    return systemName.removePrefix("emoji:").trim().takeIf { it.isNotEmpty() }
}

internal fun firstGraphemeCluster(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val iterator = java.text.BreakIterator.getCharacterInstance()
    iterator.setText(trimmed)
    val start = iterator.first()
    val end = iterator.next()
    return if (end != java.text.BreakIterator.DONE && end > start) {
        trimmed.substring(start, end)
    } else {
        trimmed.take(1)
    }
}

/** Adaptive list icon grid. */
@Composable
internal fun ListIconPickerGrid(
    selectedIcon: String,
    onIconChange: (String) -> Unit,
    symbols: List<String>? = null,
) {
    val colors = LocalGlassColors.current
    val selectedEmoji = extractEmojiIcon(selectedIcon)
    val isCustomEmoji = selectedEmoji != null && selectedEmoji !in QuickListEmojis
    var customEmojiText by remember(selectedEmoji) {
        mutableStateOf(if (isCustomEmoji) selectedEmoji.orEmpty() else "")
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        val cellSize = 48.dp
        val minSpacing = 6.dp
        val columns = ((maxWidth + minSpacing) / (cellSize + minSpacing))
            .toInt()
            .coerceIn(4, 10)
        val iconRows = (symbols ?: NewListIcons).chunked(columns)
        val iconBg = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)
        val iconTint = if (colors.isDark) Color(0xFFE5E5EA) else Color(0xFF3A3A3C)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (symbols == null) {
                val emojiCells: List<String?> = listOf(null) + QuickListEmojis
                emojiCells.chunked(columns).forEach { rowCells ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        rowCells.forEach { emoji ->
                            if (emoji == null) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .then(
                                            if (isCustomEmoji) {
                                                Modifier.calendarBorder(2.dp, colors.accent.copy(alpha = 0.55f), CircleShape)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .calendarChip(if (isCustomEmoji) colors.accent else iconBg, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (customEmojiText.isEmpty()) {
                                            SfIcon(
                                                systemName = "face.smiling",
                                                contentDescription = null,
                                                tint = iconTint.copy(alpha = 0.7f),
                                                size = 20.dp,
                                            )
                                        }
                                        BasicTextField(
                                            value = customEmojiText,
                                            onValueChange = { raw ->
                                                val diff = if (customEmojiText.isNotEmpty() && raw.startsWith(customEmojiText)) {
                                                    raw.removePrefix(customEmojiText)
                                                } else {
                                                    raw
                                                }
                                                val cluster = firstGraphemeCluster(diff) ?: firstGraphemeCluster(raw)
                                                if (cluster != null) {
                                                    customEmojiText = cluster
                                                    onIconChange("emoji:$cluster")
                                                } else {
                                                    customEmojiText = ""
                                                }
                                            },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = if (isCustomEmoji) Color.White else colors.content,
                                                fontSize = 20.sp,
                                                textAlign = TextAlign.Center,
                                            ),
                                            cursorBrush = SolidColor(if (isCustomEmoji) Color.White else colors.accent),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            } else {
                                val emojiKey = "emoji:$emoji"
                                val isSelected = selectedIcon == emojiKey
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .semantics {
                                            contentDescription = emoji
                                            role = Role.RadioButton
                                            selected = isSelected
                                        }
                                        .then(
                                            if (isSelected) {
                                                Modifier.calendarBorder(2.dp, colors.accent.copy(alpha = 0.55f), CircleShape)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            customEmojiText = ""
                                            onIconChange(emojiKey)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .calendarChip(if (isSelected) colors.accent else iconBg, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = emoji,
                                            fontSize = 20.sp,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                        repeat(columns - rowCells.size) {
                            Spacer(Modifier.size(48.dp))
                        }
                    }
                }
            }
            iconRows.forEach { rowIcons ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    rowIcons.forEach { iconName ->
                        val isSelected = iconName == selectedIcon
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics {
                                    contentDescription = iconName
                                    role = androidx.compose.ui.semantics.Role.RadioButton
                                    selected = isSelected
                                }
                                .then(
                                    if (isSelected) {
                                        Modifier.calendarBorder(2.dp, colors.accent.copy(alpha = 0.55f), CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    customEmojiText = ""
                                    onIconChange(iconName)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .calendarChip(if (isSelected) colors.accent else iconBg, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                io.github.neoruaa.glasmio.icons.SfIcon(iconName, null, tint = if (isSelected) Color.White else iconTint, size = 20.dp)
                            }
                        }
                    }
                    repeat(columns - rowIcons.size) {
                        Spacer(Modifier.size(48.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ColorSwatchButton(
    color: Color,
    selected: Boolean,
    ringColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .then(
                if (selected) Modifier.calendarBorder(2.dp, ringColor, CircleShape) else Modifier,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .calendarChip(color, CircleShape)
                .calendarBorder(0.5.dp, LocalGlassColors.current.content.copy(alpha = 0.08f), CircleShape),
        )
    }
}

@Composable
internal fun ListBadgeIcon(
    systemName: String,
    badgeColor: Color,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
) {
    val emoji = extractEmojiIcon(systemName)
    if (emoji != null) {
        BoxWithConstraints(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            val side = minOf(maxWidth, maxHeight)
            val fontSp = (side.value * 0.72f).coerceIn(12f, 44f).sp
            Text(
                text = emoji,
                fontSize = fontSp,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    } else if (systemName == SMART_LIST_ICON) {
        SmartListFilterCircleIcon(
            badgeColor = badgeColor,
            modifier = modifier,
        )
    } else {
        SfIcon(
            systemName = systemName,
            contentDescription = null,
            tint = tint,
            modifier = modifier,
        )
    }
}

@Composable
internal fun SmartListFilterCircleIcon(
    badgeColor: Color,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
) {
    // Slider glyph, same as the icon resolver's SMART_LIST_ICON; badgeColor no longer used.
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.graphics.vector.rememberVectorPainter(SmartSlidersIcon),
        contentDescription = null,
        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint),
        modifier = modifier,
    )
}
