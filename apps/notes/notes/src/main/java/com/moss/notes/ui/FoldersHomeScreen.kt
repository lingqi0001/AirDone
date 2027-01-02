package com.moss.notes.ui
import com.moss.notes.R
import androidx.compose.ui.res.stringResource

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.notes.data.CALL_RECORDINGS_FOLDER_GUID
import com.moss.notes.data.DefaultSearchSuggestions
import com.moss.notes.data.GroupByDateMode
import com.moss.notes.data.NoteAccountType
import com.moss.notes.data.NoteFolderModel
import com.moss.notes.data.NoteItemModel
import com.moss.notes.data.SampleNotesFixtures
import com.moss.notes.data.SearchSuggestion
import com.moss.notes.data.SmartFilterConfig
import com.moss.notes.data.conversionTagForFolder
import com.moss.notes.theme.NotesPalette
import com.moss.notes.theme.NotesTheme
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.swipeBackExcluded
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionGroup
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioOverscrollHost
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioReorderableGroup

/**
 * Module 1: 文件夹与搜索 (matching references/01-文件夹与搜索/01..09.png).
 */
@Composable
fun FoldersHomeScreen(
    callRecordingsFolder: NoteFolderModel,
    icloudFolders: List<NoteFolderModel>,
    localFolders: List<NoteFolderModel>,
    icloudExpanded: Boolean,
    localExpanded: Boolean,
    showCallRecordingsInOtherFolders: Boolean,
    callRecordingsGroupByDate: GroupByDateMode,
    searchResults: (query: String, suggestionId: String?) -> List<NoteItemModel>,
    onToggleICloudExpanded: () -> Unit,
    onToggleLocalExpanded: () -> Unit,
    onOpenFolder: (NoteFolderModel) -> Unit,
    onOpenNote: (NoteItemModel) -> Unit,
    onComposeNote: () -> Unit,
    onCreateFolder: (title: String, account: NoteAccountType, smartFilter: SmartFilterConfig?, parentGuid: String?) -> Unit,
    onRenameFolder: (guid: String, newTitle: String) -> Unit,
    onDeleteFolder: (guid: String) -> Unit,
    onMoveFolder: (guid: String, newParentGuid: String?) -> Unit = { _, _ -> },
    onReorderFolders: (NoteAccountType, List<String>) -> Unit,
    onConvertToSmartFolder: (NoteFolderModel) -> Unit,
    onSetShowCallRecordingsInOthers: (Boolean) -> Unit,
    onSetCallRecordingsGroupByDate: (GroupByDateMode) -> Unit,
    onOpenICloudAccountSheet: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    initialEditMode: Boolean = false,
    initialSearchActive: Boolean = false,
    initialNewFolderAccountMenu: Boolean = false,
    initialNewFolderAccount: NoteAccountType? = null,
    initialFolderMenuGuid: String? = null,
    initialConvertDialogFolder: NoteFolderModel? = null,
    showBottomSearchBar: Boolean = true,
    externalSearchActive: Boolean? = null,
    externalSearchQuery: TextFieldValue? = null,
    onExternalSearchActiveChange: ((Boolean) -> Unit)? = null,
    onExternalSearchQueryChange: ((TextFieldValue) -> Unit)? = null,
    onModalOverlayVisibleChange: ((Boolean) -> Unit)? = null,
) {
    val colors = GlasmioTheme.colors
    var editMode by remember { mutableStateOf(initialEditMode) }
    BackHandler(enabled = editMode) { editMode = false }
    var localSearchActive by remember { mutableStateOf(initialSearchActive) }
    var localSearchQuery by remember { mutableStateOf(TextFieldValue()) }
    val searchActive = externalSearchActive ?: localSearchActive
    val searchQuery = externalSearchQuery ?: localSearchQuery
    var activeSuggestionId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(searchActive) { if (!searchActive) activeSuggestionId = null }

    val newFolderAnchor = rememberGlasmioMenuAnchorState()
    var showAccountMenu by remember { mutableStateOf(initialNewFolderAccountMenu) }
    var newFolderAccount by remember { mutableStateOf(initialNewFolderAccount) }
    var newFolderParent by remember { mutableStateOf<NoteFolderModel?>(null) }
    var showSmartFiltersForAccount by remember { mutableStateOf<NoteAccountType?>(null) }

    var folderMenuTarget by remember { mutableStateOf<Pair<NoteFolderModel, GlasmioMenuAnchorState>?>(null) }
    var convertConfirmFolder by remember { mutableStateOf(initialConvertDialogFolder) }
    var renameTargetFolder by remember { mutableStateOf<NoteFolderModel?>(null) }
    var renameText by remember { mutableStateOf(TextFieldValue()) }
    var activeSwipeFolderGuid by remember { mutableStateOf<String?>(null) }
    var swipeDragging by remember { mutableStateOf(false) }

    var moveTargetFolder by remember { mutableStateOf<NoteFolderModel?>(null) }
    var pendingDeleteFolder by remember { mutableStateOf<NoteFolderModel?>(null) }

    val modalOverlayVisible = newFolderAccount != null ||
        showSmartFiltersForAccount != null ||
        convertConfirmFolder != null ||
        renameTargetFolder != null ||
        moveTargetFolder != null ||
        pendingDeleteFolder != null
    LaunchedEffect(modalOverlayVisible) {
        onModalOverlayVisibleChange?.invoke(modalOverlayVisible)
    }

    val listState = rememberLazyListState()
    val scrollEdgeState = rememberGlasmioHeaderScrollEdgeState(listState)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // Seed initial overlay states for Compose Preview screenshot verification.
    val effectiveMenuAnchor = folderMenuTarget?.second
    val effectiveMenuBounds = effectiveMenuAnchor?.bounds ?: Rect(920f, 380f, 1020f, 460f)
    val effectiveMenuTarget = folderMenuTarget?.first ?: initialFolderMenuGuid?.let { g ->
        if (g == CALL_RECORDINGS_FOLDER_GUID) callRecordingsFolder
        else (icloudFolders + localFolders).firstOrNull { it.guid == g }
    }

    GlasmioBackdropHost(
        modifier = modifier.fillMaxSize(),
        sampledContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.groupedBackground),
            ) {
                AnimatedContent(
                    targetState = searchActive,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInVertically(tween(240)) { if (targetState) it / 18 else -it / 24 }) togetherWith
                            (fadeOut(tween(150)) + slideOutVertically(tween(160)) { if (targetState) -it / 24 else it / 18 })
                    },
                    label = "foldersSearchTransition",
                ) { isSearching ->
                    if (isSearching) {
                        SearchSuggestionsContent(
                            query = searchQuery.text,
                            activeSuggestionId = activeSuggestionId,
                            suggestions = DefaultSearchSuggestions,
                            results = searchResults(searchQuery.text, activeSuggestionId),
                            onSuggestionClick = { sug ->
                                activeSuggestionId = if (activeSuggestionId == sug.id) null else sug.id
                            },
                            onNoteClick = onOpenNote,
                            topPadding = statusTop + 16.dp,
                        )
                    } else {
                        GlasmioOverscrollHost(
                            Modifier
                                .fillMaxSize()
                                .scrollEdgeContentFade(
                                    progress = { if (searchActive) 0f else scrollEdgeState.value },
                                    headerHeight = statusTop + 62.dp,
                                    headerTop = statusTop,
                                    solidBackgroundColor = colors.groupedBackground,
                                ),
                        ) {
                            LazyColumn(
                                state = listState,
                                userScrollEnabled = !swipeDragging,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    top = statusTop + 62.dp,
                                    bottom = 110.dp,
                                    start = 16.dp,
                                    end = 16.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                item(key = "large_title") {
                                    Text(
                                        text = stringResource(R.string.folder_folders),
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.5).sp,
                                        color = colors.content,
                                        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp),
                                    )
                                }

                                // Call Recordings standalone rounded pill card
                                item(key = "call_recordings") {
                                    CallRecordingsRowCard(
                                        folder = callRecordingsFolder,
                                        editMode = editMode,
                                        onClick = { if (!editMode) onOpenFolder(callRecordingsFolder) },
                                        onMoreClick = { anchor ->
                                            folderMenuTarget = callRecordingsFolder to anchor
                                        },
                                    )
                                }

                                // iCloud section — single item matching Todo-reminders' Tags expand/collapse animation
                                item(key = "icloud_section") {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Spacer(Modifier.height(14.dp))
                                        AccountSectionHeader(
                                            title = "iCloud",
                                            expanded = icloudExpanded,
                                            onClick = onToggleICloudExpanded,
                                            onLongClick = onOpenICloudAccountSheet,
                                        )
                                        AnimatedVisibility(
                                            visible = icloudExpanded,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut(),
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Spacer(Modifier.height(10.dp))
                                                FolderAccountCard(
                                                    folders = icloudFolders,
                                                    editMode = editMode,
                                                    activeSwipeGuid = activeSwipeFolderGuid,
                                                    onActiveSwipeChange = { activeSwipeFolderGuid = it },
                                                    onSwipeDraggingChange = { swipeDragging = it },
                                                    onFolderClick = {
                                                        activeSwipeFolderGuid = null
                                                        if (!editMode) onOpenFolder(it)
                                                    },
                                                    onMoreClick = { f, anchor -> folderMenuTarget = f to anchor },
                                                    onMoveFolder = { f ->
                                                        activeSwipeFolderGuid = null
                                                        moveTargetFolder = f
                                                    },
                                                    onDeleteFolder = { f ->
                                                        activeSwipeFolderGuid = null
                                                        pendingDeleteFolder = f
                                                    },
                                                    onReorder = { reordered ->
                                                        onReorderFolders(NoteAccountType.ICLOUD, reordered.map { it.guid })
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }

                                // 我的 iPhone section — single item matching Todo-reminders' Tags expand/collapse animation
                                item(key = "local_section") {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Spacer(Modifier.height(14.dp))
                                        AccountSectionHeader(
                                            title = stringResource(R.string.folder_on_my_iphone),
                                            expanded = localExpanded,
                                            onClick = onToggleLocalExpanded,
                                            onLongClick = {},
                                        )
                                        AnimatedVisibility(
                                            visible = localExpanded,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut(),
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Spacer(Modifier.height(10.dp))
                                                FolderAccountCard(
                                                    folders = localFolders,
                                                    editMode = editMode,
                                                    activeSwipeGuid = activeSwipeFolderGuid,
                                                    onActiveSwipeChange = { activeSwipeFolderGuid = it },
                                                    onSwipeDraggingChange = { swipeDragging = it },
                                                    onFolderClick = {
                                                        activeSwipeFolderGuid = null
                                                        if (!editMode) onOpenFolder(it)
                                                    },
                                                    onMoreClick = { f, anchor -> folderMenuTarget = f to anchor },
                                                    onMoveFolder = { f ->
                                                        activeSwipeFolderGuid = null
                                                        moveTargetFolder = f
                                                    },
                                                    onDeleteFolder = { f ->
                                                        activeSwipeFolderGuid = null
                                                        pendingDeleteFolder = f
                                                    },
                                                    onReorder = { reordered ->
                                                        onReorderFolders(NoteAccountType.LOCAL, reordered.map { it.guid })
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }

                                item(key = "edit_settings_group") {
                                    AnimatedVisibility(
                                        visible = editMode,
                                        enter = expandVertically(spring(dampingRatio = 0.84f, stiffness = 360f)) + fadeIn(tween(180)),
                                        exit = shrinkVertically(spring(dampingRatio = 0.88f, stiffness = 380f)) + fadeOut(tween(130)),
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Spacer(Modifier.height(16.dp))
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(ContinuousRoundedRectangle(22.dp))
                                                    .background(colors.elevatedBackground),
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable(onClick = onOpenICloudAccountSheet)
                                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    SfIcon(
                                                        systemName = "icloud",
                                                        contentDescription = null,
                                                        tint = NotesPalette.Yellow,
                                                        modifier = Modifier.size(22.dp),
                                                    )
                                                    Spacer(Modifier.width(12.dp))
                                                    Text(
                                                        text = stringResource(R.string.home_icloud_settings_cd),
                                                        fontSize = 16.sp,
                                                        color = colors.content,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    SfIcon(
                                                        systemName = "chevron.right",
                                                        contentDescription = null,
                                                        tint = colors.tertiaryContent,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(start = 50.dp),
                                                    thickness = 0.5.dp,
                                                    color = colors.separator,
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable(onClick = onOpenSettings)
                                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    SfIcon(
                                                        systemName = "gearshape",
                                                        contentDescription = null,
                                                        tint = NotesPalette.Yellow,
                                                        modifier = Modifier.size(22.dp),
                                                    )
                                                    Spacer(Modifier.width(12.dp))
                                                    Text(
                                                        text = stringResource(R.string.home_notes_settings_cd),
                                                        fontSize = 16.sp,
                                                        color = colors.content,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    SfIcon(
                                                        systemName = "chevron.right",
                                                        contentDescription = null,
                                                        tint = colors.tertiaryContent,
                                                        modifier = Modifier.size(16.dp),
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
        },
        overlayContent = {
            Box(Modifier.fillMaxSize()) {
                val topBarBlurActive by remember(searchActive) {
                    derivedStateOf { !searchActive && scrollEdgeState.value > 0f }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(statusTop + 62.dp + 34.dp)
                        .progressiveBlurBackdrop(
                            backdrop = LocalGlassBackdrop.current,
                            active = topBarBlurActive,
                            alpha = { if (searchActive) 0f else scrollEdgeState.value },
                        ),
                )

                // Top-right Liquid Glass toolbar buttons: settings + folder.badge.plus + 编辑
                AnimatedVisibility(
                    visible = !searchActive,
                    enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.92f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(150), targetScale = 0.92f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = statusTop + 8.dp, end = 16.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NotesCircularGlassButton(
                            onClick = onOpenSettings,
                            size = 44.dp,
                        ) {
                            SfIcon(
                                systemName = "gearshape",
                                contentDescription = stringResource(R.string.settings_title),
                                tint = colors.content,
                                modifier = Modifier.size(21.dp),
                            )
                        }

                        NotesCircularGlassButton(
                            onClick = { showAccountMenu = true },
                            size = 44.dp,
                            modifier = Modifier.glasmioMenuAnchor(
                                state = newFolderAnchor,
                                onOpenMenu = { showAccountMenu = true },
                            ),
                        ) {
                            SfIcon(
                                systemName = "folder.badge.plus",
                                contentDescription = stringResource(R.string.folder_new_folder),
                                tint = colors.content,
                                modifier = Modifier.size(26.dp),
                            )
                        }

                        MorphingEditDoneButton(
                            editMode = editMode,
                            onToggle = { editMode = !editMode },
                        )
                    }
                }

                // Bottom floating search bar + compose button (rendered inline only when not hoisted by MainActivity)
                if (showBottomSearchBar) {
                    NotesBottomSearchBar(
                        query = searchQuery,
                        onQueryChange = {
                            if (onExternalSearchQueryChange != null) onExternalSearchQueryChange(it) else localSearchQuery = it
                        },
                        searchActive = searchActive,
                        onActivateSearch = {
                            if (onExternalSearchActiveChange != null) onExternalSearchActiveChange(true) else localSearchActive = true
                        },
                        onCloseSearch = {
                            if (onExternalSearchActiveChange != null) onExternalSearchActiveChange(false) else localSearchActive = false
                            if (onExternalSearchQueryChange != null) onExternalSearchQueryChange(TextFieldValue()) else localSearchQuery = TextFieldValue()
                            activeSuggestionId = null
                        },
                        onComposeClick = onComposeNote,
                        autoFocus = searchActive && !initialSearchActive,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }

                // 03-新建文件夹-选择账户菜单 (morphs directly from folder.badge.plus)
                if (showAccountMenu) {
                    GlasmioCascadingMenu(
                        anchorBounds = newFolderAnchor.bounds,
                        items = listOf(
                            GlasmioCascadingMenuItem(
                                title = "iCloud",
                                onClick = {
                                    newFolderParent = null
                                    newFolderAccount = NoteAccountType.ICLOUD
                                },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.folder_on_my_iphone),
                                onClick = {
                                    newFolderParent = null
                                    newFolderAccount = NoteAccountType.LOCAL
                                },
                            ),
                        ),
                        title = stringResource(R.string.home_choose_account),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { showAccountMenu = false },
                        menuAnchorState = newFolderAnchor,
                        useAccentIcons = false,
                    )
                }

                // 06/07/08-文件夹编辑操作菜单 (morphs directly from clicked ellipsis.circle)
                if (effectiveMenuTarget != null) {
                    val items = if (effectiveMenuTarget.isCallRecordings) {
                        listOf(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.home_group_by_date),
                                subtitle = callRecordingsGroupByDate.localizedLabel(),
                                systemName = "calendar",
                                children = GroupByDateMode.entries.map { mode ->
                                    GlasmioCascadingMenuItem(
                                        title = mode.localizedLabel(),
                                        systemName = if (mode == callRecordingsGroupByDate) "checkmark" else null,
                                        onClick = { onSetCallRecordingsGroupByDate(mode) },
                                    )
                                },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.home_show_in_other_folders),
                                systemName = if (showCallRecordingsInOtherFolders) "checkmark" else null,
                                separatorBefore = true,
                                onClick = { onSetShowCallRecordingsInOthers(true) },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.home_hide_in_other_folders),
                                systemName = if (!showCallRecordingsInOtherFolders) "checkmark" else null,
                                onClick = { onSetShowCallRecordingsInOthers(false) },
                            ),
                        )
                    } else {
                        listOf(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.home_add_folder),
                                systemName = "folder.badge.plus",
                                onClick = {
                                    newFolderParent = effectiveMenuTarget.takeIf {
                                        !it.isSmart && !it.isTrash && !it.isVirtualAll
                                    }
                                    newFolderAccount = effectiveMenuTarget.account
                                },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.home_move_this_folder),
                                systemName = "folder",
                                onClick = { moveTargetFolder = effectiveMenuTarget },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.action_rename),
                                systemName = "pencil",
                                onClick = {
                                    renameTargetFolder = effectiveMenuTarget
                                    renameText = TextFieldValue(
                                        effectiveMenuTarget.title,
                                        selection = TextRange(0, effectiveMenuTarget.title.length),
                                    )
                                },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.home_group_by_date),
                                subtitle = stringResource(R.string.filter_default_on),
                                systemName = "calendar",
                                children = GroupByDateMode.entries.map { mode ->
                                    GlasmioCascadingMenuItem(
                                        title = mode.localizedLabel(),
                                        systemName = if (mode == GroupByDateMode.DEFAULT_ON) "checkmark" else null,
                                        onClick = {},
                                    )
                                },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.action_delete),
                                systemName = "trash",
                                destructive = true,
                                onClick = { pendingDeleteFolder = effectiveMenuTarget },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.home_convert_to_smart_folder),
                                systemName = "folder.badge.gearshape",
                                separatorBefore = true,
                                onClick = { convertConfirmFolder = effectiveMenuTarget },
                            ),
                        )
                    }

                    GlasmioCascadingMenu(
                        anchorBounds = effectiveMenuAnchor?.bounds ?: effectiveMenuBounds,
                        items = items,
                        title = effectiveMenuTarget.title,
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { folderMenuTarget = null },
                        menuAnchorState = effectiveMenuAnchor,
                        useAccentIcons = false,
                    )
                }

                // 04-新建文件夹 Modal Sheet (level-1 drawer; subtly scales back when level-2 过滤条件 drawer opens)
                val creatingFor = newFolderAccount
                if (creatingFor != null) {
                    val stackProgress by animateFloatAsState(
                        targetValue = if (showSmartFiltersForAccount != null) 1f else 0f,
                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 340f),
                        label = "newFolderStackDepth",
                    )
                    NewFolderSheetOverlay(
                        parentFolder = newFolderParent,
                        onClearParent = { newFolderParent = null },
                        onDismiss = {
                            if (showSmartFiltersForAccount == null) {
                                newFolderAccount = null
                                newFolderParent = null
                            }
                        },
                        onConfirm = { name ->
                            onCreateFolder(name, creatingFor, null, newFolderParent?.guid)
                            newFolderAccount = null
                            newFolderParent = null
                        },
                        onMakeSmartFolder = {
                            showSmartFiltersForAccount = creatingFor
                        },
                        skipEnterAnimation = initialNewFolderAccount != null,
                        stackDepth = stackProgress,
                    )
                }

                // Level-2 Smart Folder Filters Sheet stacked above 新建文件夹
                val smartAcc = showSmartFiltersForAccount
                if (smartAcc != null) {
                    val existingTags = remember(smartAcc) {
                        searchResults("", null)
                            .flatMap { it.tags }
                            .map { it.trim().removePrefix("#") }
                            .filter { it.isNotEmpty() }
                            .distinctBy { it.lowercase() }
                            .sortedBy { it.lowercase() }
                    }
                    val eligibleFolders = remember(icloudFolders, localFolders) {
                        (icloudFolders + localFolders).filter { !it.isSmart && !it.isTrash && !it.isVirtualAll }
                    }
                    val defaultSmartFolderName = stringResource(R.string.folder_smart_folder)
                    SmartFolderFiltersSheet(
                        availableTags = existingTags,
                        availableFolders = eligibleFolders,
                        heightFraction = 0.91f,
                        onDismiss = { showSmartFiltersForAccount = null },
                        onConfirm = { config ->
                            onCreateFolder(defaultSmartFolderName, smartAcc, config, newFolderParent?.guid)
                            showSmartFiltersForAccount = null
                            newFolderAccount = null
                            newFolderParent = null
                        },
                    )
                }

                // 09-转换为智能文件夹确认弹窗
                val converting = convertConfirmFolder
                if (converting != null) {
                    val tag = conversionTagForFolder(converting)
                    GlasmioAlertDialog(
                        title = stringResource(R.string.home_convert_to_smart_folder),
                        message = stringResource(R.string.home_convert_smart_message, tag),
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_cancel),
                                role = GlasmioAlertButtonRole.Cancel,
                                onClick = { convertConfirmFolder = null },
                            ),
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_convert),
                                role = GlasmioAlertButtonRole.Secondary,
                                onClick = {
                                    onConvertToSmartFolder(converting)
                                    convertConfirmFolder = null
                                },
                            ),
                        ),
                        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
                        onDismissRequest = { convertConfirmFolder = null },
                    )
                }

                // Folder rename dialog using Glasmio's native alert text field group
                val renaming = renameTargetFolder
                if (renaming != null) {
                    GlasmioAlertDialog(
                        title = stringResource(R.string.home_rename_folder_title),
                        message = stringResource(R.string.home_rename_folder_prompt),
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_cancel),
                                role = GlasmioAlertButtonRole.Cancel,
                                onClick = { renameTargetFolder = null },
                            ),
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_save),
                                role = GlasmioAlertButtonRole.Default,
                                enabled = renameText.text.isNotBlank(),
                                onClick = {
                                    onRenameFolder(renaming.guid, renameText.text)
                                    renameTargetFolder = null
                                },
                            ),
                        ),
                        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
                        onDismissRequest = { renameTargetFolder = null },
                    ) {
                        GlasmioAlertFieldGroup {
                            GlasmioAlertTextField(
                                value = renameText,
                                onValueChange = { renameText = it },
                                placeholder = stringResource(R.string.home_folder_name_placeholder),
                            )
                        }
                    }
                }

                val moving = moveTargetFolder
                if (moving != null) {
                    MoveFolderSheet(
                        folder = moving,
                        icloudFolders = icloudFolders,
                        localFolders = localFolders,
                        onSelectParent = { parentGuid ->
                            onMoveFolder(moving.guid, parentGuid)
                            moveTargetFolder = null
                        },
                        onDismiss = { moveTargetFolder = null },
                    )
                }

                val deleting = pendingDeleteFolder
                if (deleting != null) {
                    GlasmioAlertDialog(
                        title = stringResource(R.string.confirm_delete_folder_title),
                        message = stringResource(R.string.confirm_delete_folder_message, deleting.localizedTitle()),
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_cancel),
                                role = GlasmioAlertButtonRole.Cancel,
                                onClick = { pendingDeleteFolder = null },
                            ),
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_delete),
                                role = GlasmioAlertButtonRole.Destructive,
                                onClick = {
                                    onDeleteFolder(deleting.guid)
                                    pendingDeleteFolder = null
                                },
                            ),
                        ),
                        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
                        onDismissRequest = { pendingDeleteFolder = null },
                    )
                }
            }
        },
    )
}

@Composable
private fun MorphingEditDoneButton(
    editMode: Boolean,
    onToggle: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val editProgress by animateFloatAsState(
        targetValue = if (editMode) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "editButtonMorphProgress",
    )
    val buttonWidth by animateDpAsState(
        targetValue = if (editMode) 44.dp else 68.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "editButtonMorphWidth",
    )
    GlassSurface(
        modifier = Modifier
            .width(buttonWidth)
            .height(44.dp),
        shape = Capsule(),
        style = GlassSurfaceStyle.Navigation,
        emphasis = GlassEmphasis.Regular,
        onClick = onToggle,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            // Render the yellow confirm sheen inside a strictly clipped Capsule layer to avoid
            // API 36+ RuntimeXfermode yellow flash / unclipped square exit frames on Prominent glass.
            if (editProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = editProgress.coerceIn(0f, 1f) }
                        .clip(Capsule())
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(NotesPalette.YellowBright, NotesPalette.Yellow, NotesPalette.YellowDeep),
                            ),
                            Capsule(),
                        )
                        .border(
                            0.6.dp,
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.55f), Color.Transparent, Color.White.copy(alpha = 0.22f)),
                            ),
                            Capsule(),
                        ),
                )
            }
            val labelAlpha = (1f - editProgress * 1.85f).coerceIn(0f, 1f)
            if (labelAlpha > 0.01f) {
                Text(
                    text = stringResource(R.string.action_edit),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.content,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        alpha = labelAlpha
                        val s = 1f - 0.18f * editProgress
                        scaleX = s
                        scaleY = s
                    },
                )
            }
            val checkAlpha = ((editProgress - 0.22f) / 0.78f).coerceIn(0f, 1f)
            if (checkAlpha > 0.01f) {
                SfIcon(
                    systemName = "checkmark",
                    contentDescription = stringResource(R.string.action_done),
                    tint = Color.White,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            alpha = checkAlpha
                            val s = 0.65f + 0.35f * editProgress
                            scaleX = s
                            scaleY = s
                        },
                )
            }
        }
    }
}

@Composable
private fun CallRecordingsRowCard(
    folder: NoteFolderModel,
    editMode: Boolean,
    onClick: () -> Unit,
    onMoreClick: (GlasmioMenuAnchorState) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val shape = ContinuousRoundedRectangle(26.dp)
    val moreAnchor = rememberGlasmioMenuAnchorState()
    val editProgress by animateFloatAsState(
        targetValue = if (editMode) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
        label = "callRecEditProgress",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(colors.elevatedBackground)
            .clickable(enabled = !editMode, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NotesBadgeIcon(
            systemName = "waveform.badge.mic",
            backgroundColor = NotesPalette.CallRecordingGreen,
            size = 26.dp,
            cornerRadius = 7.dp,
            iconSize = 21.dp,
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = folder.localizedTitle(),
            fontSize = 16.sp,
            color = colors.content,
            modifier = Modifier.weight(1f),
        )
        Box(contentAlignment = Alignment.CenterEnd) {
            val normalAlpha = (1f - editProgress * 1.85f).coerceIn(0f, 1f)
            if (normalAlpha > 0.01f) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.graphicsLayer {
                        alpha = normalAlpha
                        translationX = editProgress * 12.dp.toPx()
                    },
                ) {
                    Text(
                        text = folder.count.toString(),
                        fontSize = 16.sp,
                        color = colors.secondaryContent,
                    )
                    Spacer(Modifier.width(6.dp))
                    SfIcon(
                        systemName = "chevron.right",
                        contentDescription = null,
                        tint = colors.tertiaryContent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            val editAlpha = ((editProgress - 0.06f) / 0.94f).coerceIn(0f, 1f)
            if (editAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = editAlpha
                            translationX = (1f - editProgress) * 44.dp.toPx()
                        }
                        .size(32.dp)
                        .glasmioMenuAnchor(moreAnchor, onOpenMenu = { if (editMode) onMoreClick(moreAnchor) })
                        .clip(CircleShape)
                        .clickable(enabled = editMode) { onMoreClick(moreAnchor) },
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon(
                        systemName = "ellipsis.circle",
                        contentDescription = stringResource(R.string.action_more),
                        tint = NotesPalette.Yellow,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountSectionHeader(
    title: String,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        label = "accountChevron",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.content,
            modifier = Modifier.weight(1f),
        )
        SfIcon(
            systemName = "chevron.down",
            contentDescription = if (expanded) stringResource(R.string.action_collapse) else stringResource(R.string.action_expand),
            tint = colors.secondaryContent,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = rotation },
        )
    }
}

@Composable
private fun FolderAccountCard(
    folders: List<NoteFolderModel>,
    editMode: Boolean,
    activeSwipeGuid: String? = null,
    onActiveSwipeChange: (String?) -> Unit = {},
    onSwipeDraggingChange: (Boolean) -> Unit = {},
    onFolderClick: (NoteFolderModel) -> Unit,
    onMoreClick: (NoteFolderModel, GlasmioMenuAnchorState) -> Unit,
    onShareFolder: (NoteFolderModel) -> Unit = {},
    onMoveFolder: (NoteFolderModel) -> Unit = {},
    onDeleteFolder: (NoteFolderModel) -> Unit = {},
    onReorder: (List<NoteFolderModel>) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val shape = ContinuousRoundedRectangle(26.dp)
    val editProgress by animateFloatAsState(
        targetValue = if (editMode) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
        label = "folderCardEditProgress",
    )
    val useReorderable = (editMode || editProgress > 0.02f) && folders.size > 1 && folders.none { it.isLockedPositionInEdit }
    if (useReorderable) {
        GlasmioReorderableGroup(
            items = folders,
            onReorder = onReorder,
            dragHandleContentDescription = stringResource(R.string.action_drag_reorder),
            moveUpLabel = stringResource(R.string.action_move_up),
            moveDownLabel = stringResource(R.string.action_move_down),
            rowHeight = 52.dp,
            dividerStartInset = 56.dp,
            handleReveal = editProgress,
            itemContent = { folder ->
                FolderRowInner(
                    folder = folder,
                    editMode = editMode,
                    editProgress = editProgress,
                    onMoreClick = { anchor -> onMoreClick(folder, anchor) },
                )
            },
        )
    } else {
        val rowOffsets = remember { mutableStateMapOf<String, Float>() }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.elevatedBackground)
                .animateContentSize(spring()),
        ) {
            folders.forEachIndexed { index, folder ->
                val locked = editMode && folder.isLockedPositionInEdit
                val canSwipe = !editMode && !folder.isLockedPositionInEdit && !folder.isTrash
                FolderSwipeRow(
                    id = folder.guid,
                    activeId = activeSwipeGuid,
                    enabled = canSwipe,
                    onActivate = onActiveSwipeChange,
                    onDraggingChange = onSwipeDraggingChange,
                    onOffsetChange = { off -> rowOffsets[folder.guid] = off },
                    onShare = {
                        onShareFolder(folder)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, folder.localizedTitle(context))
                            putExtra(Intent.EXTRA_TEXT, context.getString(R.string.folder_count_cd, folder.localizedTitle(context), folder.count))
                        }
                        runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.folder_shared_folder_cd))) }
                    },
                    onMove = { onMoveFolder(folder) },
                    onDelete = { onDeleteFolder(folder) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .background(colors.elevatedBackground)
                            .clickable(enabled = !editMode) { onFolderClick(folder) }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FolderRowInner(
                            folder = folder,
                            editMode = editMode,
                            editProgress = editProgress,
                            dimmed = locked,
                            showTrailingHandle = !folder.isLockedPositionInEdit,
                            onMoreClick = { anchor -> onMoreClick(folder, anchor) },
                        )
                    }
                }
                if (index < folders.lastIndex) {
                    val aboveOff = rowOffsets[folder.guid] ?: 0f
                    val belowOff = rowOffsets[folders[index + 1].guid] ?: 0f
                    val dividerOff = when {
                        abs(aboveOff) > 0.5f -> aboveOff
                        abs(belowOff) > 0.5f -> belowOff
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (abs(dividerOff) > 0.5f) colors.groupedBackground else colors.elevatedBackground),
                    ) {
                        HorizontalDivider(
                            modifier = Modifier
                                .graphicsLayer { translationX = dividerOff }
                                .padding(start = 56.dp),
                            thickness = 0.5.dp,
                            color = colors.separator,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Home folder row left-swipe interaction matching Apple Notes:
 * Reveals three horizontal colored Capsule pills — 共享 (blue), 移动 (purple), 删除 (red) —
 * with staggered spring pop-in, rounded foreground row edge, and full-swipe delete.
 */
@Composable
private fun FolderSwipeRow(
    id: String,
    activeId: String?,
    enabled: Boolean,
    onActivate: (String?) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onOffsetChange: (Float) -> Unit = {},
    onShare: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val currentActivate by rememberUpdatedState(onActivate)
    val currentDraggingChange by rememberUpdatedState(onDraggingChange)
    val currentOnOffsetChange by rememberUpdatedState(onOffsetChange)
    val currentShare by rememberUpdatedState(onShare)
    val currentMove by rememberUpdatedState(onMove)
    val currentDelete by rememberUpdatedState(onDelete)

    var offset by remember(id) { mutableFloatStateOf(0f) }
    var rawOffset by remember(id) { mutableFloatStateOf(0f) }
    var hapticFired by remember(id) { mutableStateOf(false) }
    val settleJob = remember(id) { mutableStateOf<Job?>(null) }

    val pillW = with(density) { 74.dp.toPx() }
    val gap = with(density) { 8.dp.toPx() }
    val actionStart = with(density) { 12.dp.toPx() }
    val leftReveal = pillW * 3f + gap * 4f

    SideEffect { currentOnOffsetChange(offset) }

    DisposableEffect(id) {
        onDispose {
            settleJob.value?.cancel()
            currentDraggingChange(false)
            currentOnOffsetChange(0f)
        }
    }

    LaunchedEffect(activeId, enabled) {
        if ((activeId != id || !enabled) && offset != 0f) {
            settleJob.value?.cancel()
            settleJob.value = scope.launch {
                animate(
                    initialValue = offset,
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                ) { value, _ -> offset = value }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clipToBounds()
            .swipeBackExcluded(enabled = abs(offset) > 1f)
            .background(if (abs(offset) > 0.5f) colors.groupedBackground else Color.Transparent),
    ) {
        val rowWidth = with(density) { maxWidth.toPx() }
        val leftFullThreshold = maxOf(rowWidth * 0.72f, leftReveal + gap * 4f)
        val leftStretch = (-offset - leftReveal).coerceAtLeast(0f)
        val infoFade = (leftStretch / (leftFullThreshold - leftReveal).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val isFullDelete = (-offset) >= leftFullThreshold
        val trashToLeft by animateFloatAsState(
            targetValue = if (isFullDelete) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 650f),
            label = "folderTrashAlign",
        )

        fun staggeredScale(distance: Float, startPx: Float, endPx: Float): Float {
            val p = ((distance - startPx) / (endPx - startPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val eased = 1f - (1f - p) * (1f - p)
            return if (p <= 0f) 0f else 0.16f + 0.84f * eased
        }

        val dragDist = (-offset).coerceAtLeast(0f)
        val popSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 460f)
        val deleteBase = staggeredScale(dragDist, actionStart, pillW + gap * 2f)
        val moveBase = staggeredScale(dragDist, pillW + gap, pillW * 2f + gap * 3f)
        val shareBase = staggeredScale(dragDist, pillW * 2f + gap * 2f, leftReveal)
        val deletePop by animateFloatAsState(if (deleteBase >= 0.95f) 1f else 0f, popSpring, label = "folderDeletePop")
        val movePop by animateFloatAsState(if (moveBase >= 0.95f) 1f else 0f, popSpring, label = "folderMovePop")
        val sharePop by animateFloatAsState(if (shareBase >= 0.95f) 1f else 0f, popSpring, label = "folderSharePop")
        val deleteScale = deleteBase * (0.95f + 0.05f * deletePop)
        val moveScale = moveBase * (0.95f + 0.05f * movePop)
        val shareScale = shareBase * (0.95f + 0.05f * sharePop)

        if (offset < -1f) {
            val shareAlpha = (shareBase * (1f - infoFade * 0.85f)).coerceIn(0f, 1f)
            val moveAlpha = (moveBase * (1f - infoFade * 0.78f)).coerceIn(0f, 1f)
            val deleteAlpha = deleteBase.coerceIn(0f, 1f)

            // 共享 — blue horizontal Capsule pill
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset { IntOffset((-pillW * 2f - gap * 3f - leftStretch).roundToInt(), 0) }
                    .size(width = 74.dp, height = 40.dp)
                    .graphicsLayer {
                        scaleX = shareScale
                        scaleY = shareScale
                        alpha = shareAlpha
                    }
                    .clip(Capsule())
                    .background(Color(0xFF2896FF))
                    .clickable(role = Role.Button) {
                        currentActivate(null)
                        currentShare()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SfIcon("square.and.arrow.up", stringResource(R.string.action_share), tint = Color.White, modifier = Modifier.size(15.dp))
                    Text(stringResource(R.string.action_share), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1)
                }
            }

            // 移动 — purple horizontal Capsule pill
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset { IntOffset((-pillW - gap * 2f - leftStretch).roundToInt(), 0) }
                    .size(width = 74.dp, height = 40.dp)
                    .graphicsLayer {
                        scaleX = moveScale
                        scaleY = moveScale
                        alpha = moveAlpha
                    }
                    .clip(Capsule())
                    .background(Color(0xFF7B77F6))
                    .clickable(role = Role.Button) {
                        currentActivate(null)
                        currentMove()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SfIcon("folder.fill", stringResource(R.string.action_move), tint = Color.White, modifier = Modifier.size(15.dp))
                    Text(stringResource(R.string.action_move), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1)
                }
            }

            // 删除 — red horizontal Capsule pill, stretches on full swipe
            val deleteBoxW = pillW + leftStretch
            val innerW = with(density) { 54.dp.toPx() }
            val centeredX = ((deleteBoxW - innerW) * 0.5f).coerceAtLeast(0f)
            val leftX = with(density) { 14.dp.toPx() }
            val contentX = centeredX + (leftX - centeredX) * trashToLeft
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset { IntOffset((-gap).roundToInt(), 0) }
                    .size(width = with(density) { deleteBoxW.toDp() }, height = 40.dp)
                    .graphicsLayer {
                        scaleX = deleteScale
                        scaleY = deleteScale
                        alpha = deleteAlpha
                    }
                    .clip(Capsule())
                    .background(NotesPalette.DestructiveRed)
                    .clickable(role = Role.Button) {
                        currentActivate(null)
                        currentDelete()
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier
                        .offset { IntOffset(contentX.roundToInt(), 0) }
                        .width(54.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                ) {
                    SfIcon("trash.fill", stringResource(R.string.action_delete), tint = Color.White, modifier = Modifier.size(15.dp))
                    Text(stringResource(R.string.action_delete), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1)
                }
            }
        }

        val swipeFraction = (abs(offset) / leftReveal).coerceIn(0f, 1f)
        val swipeCornerDp = ((abs(offset) / (pillW + gap)).coerceIn(0f, 1f) * 24f).dp
        val swipeOverlayTint = if (abs(offset) < 1f) Color.Transparent else lerp(
            Color.Transparent,
            if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
            swipeFraction,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offset.roundToInt(), 0) }
                .then(if (abs(offset) > 1f) Modifier.clip(RoundedCornerShape(topEnd = swipeCornerDp, bottomEnd = swipeCornerDp)) else Modifier)
                .pointerInput(id, enabled, rowWidth) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var travel = Offset.Zero
                        var dragging = false
                        val maxLeft = rowWidth - gap
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed || change.isConsumed) break
                            travel += change.positionChange()
                            if (abs(travel.y) > viewConfiguration.touchSlop && abs(travel.y) >= abs(travel.x)) {
                                break
                            }
                            val allowHorizontal = travel.x < 0f || offset < -1f
                            if (abs(travel.x) > viewConfiguration.touchSlop && allowHorizontal && abs(travel.x) > abs(travel.y) * 1.2f) {
                                change.consume()
                                settleJob.value?.cancel()
                                dragging = true
                                currentActivate(id)
                                currentDraggingChange(true)
                                rawOffset = inverseNonLinearSwipeOffset(offset, leftReveal, maxLeft) +
                                    (travel.x - kotlin.math.sign(travel.x) * viewConfiguration.touchSlop)
                                if (rawOffset > 0f) rawOffset = 0f
                                offset = nonLinearSwipeOffset(rawOffset, leftReveal, maxLeft).coerceIn(-maxLeft, 0f)
                                break
                            }
                        }
                        if (dragging) {
                            var completed = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (change.isConsumed) break
                                    if (!change.pressed) {
                                        completed = true
                                        change.consume()
                                        break
                                    }
                                    rawOffset += change.positionChange().x
                                    if (rawOffset > 0f) rawOffset = 0f
                                    offset = nonLinearSwipeOffset(rawOffset, leftReveal, maxLeft).coerceIn(-maxLeft, 0f)
                                    change.consume()
                                    if (-offset >= leftFullThreshold && !hapticFired) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        hapticFired = true
                                    } else if (-offset < leftFullThreshold) {
                                        hapticFired = false
                                    }
                                }
                            } finally {
                                currentDraggingChange(false)
                            }
                            val release = offset
                            hapticFired = false
                            if (completed && release <= -leftFullThreshold) {
                                currentActivate(null)
                                currentDelete()
                            } else {
                                val target = if (release < -leftReveal * 0.45f) -leftReveal else 0f
                                currentActivate(if (target == 0f) null else id)
                                settleJob.value = scope.launch {
                                    animate(
                                        initialValue = release,
                                        targetValue = target,
                                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                                    ) { value, _ -> offset = value }
                                }
                            }
                        }
                    }
                },
        ) {
            content()
            if (swipeOverlayTint != Color.Transparent) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(swipeOverlayTint),
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.FolderRowInner(
    folder: NoteFolderModel,
    editMode: Boolean,
    editProgress: Float = if (editMode) 1f else 0f,
    dimmed: Boolean = false,
    showTrailingHandle: Boolean = false,
    onMoreClick: (GlasmioMenuAnchorState) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val moreAnchor = rememberGlasmioMenuAnchorState()
    val iconTint by animateColorAsState(
        targetValue = if (dimmed) NotesPalette.DimmedText else NotesPalette.Yellow,
        animationSpec = tween(180),
        label = "folderIconTint",
    )
    val textColor by animateColorAsState(
        targetValue = if (dimmed) NotesPalette.DimmedText else colors.content,
        animationSpec = tween(180),
        label = "folderTextColor",
    )
    val iconName = when {
        folder.isSmart -> "folder.badge.gearshape"
        folder.isTrash -> "trash"
        else -> "folder"
    }
    SfIcon(
        systemName = iconName,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(26.dp),
    )
    Spacer(Modifier.width(14.dp))
    if (folder.isShared) {
        val sharedSubtitle = when {
            !folder.sharedBy.isNullOrBlank() -> stringResource(R.string.shared_by_label, folder.sharedBy)
            folder.isPublicShare -> stringResource(R.string.shared_public_label)
            folder.sharedCount != null -> stringResource(R.string.shared_people_count, folder.sharedCount)
            else -> stringResource(R.string.folder_shared)
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = folder.localizedTitle(),
                    fontSize = 16.sp,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                SfIcon(
                    systemName = "person.2",
                    contentDescription = stringResource(R.string.folder_shared_folder_cd),
                    tint = colors.secondaryContent,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = sharedSubtitle,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                color = colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        Text(
            text = folder.localizedTitle(),
            fontSize = 16.sp,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
    Box(contentAlignment = Alignment.CenterEnd) {
        val normalAlpha = (1f - editProgress * 1.85f).coerceIn(0f, 1f)
        if (normalAlpha > 0.01f) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer {
                    alpha = normalAlpha
                    translationX = editProgress * 12.dp.toPx()
                },
            ) {
                Text(
                    text = folder.count.toString(),
                    fontSize = 16.sp,
                    color = colors.secondaryContent,
                )
                Spacer(Modifier.width(6.dp))
                SfIcon(
                    systemName = "chevron.right",
                    contentDescription = null,
                    tint = colors.tertiaryContent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        val editAlpha = if (dimmed) 0f else ((editProgress - 0.06f) / 0.94f).coerceIn(0f, 1f)
        if (editAlpha > 0.01f) {
            val slideDp = if (showTrailingHandle) 76.dp else 44.dp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer {
                    alpha = editAlpha
                    translationX = (1f - editProgress) * slideDp.toPx()
                },
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .glasmioMenuAnchor(moreAnchor, onOpenMenu = { if (editMode) onMoreClick(moreAnchor) })
                        .clip(CircleShape)
                        .clickable(enabled = editMode) { onMoreClick(moreAnchor) },
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon(
                        systemName = "ellipsis.circle",
                        contentDescription = stringResource(R.string.action_more),
                        tint = NotesPalette.Yellow,
                        modifier = Modifier.size(24.dp),
                    )
                }
                if (showTrailingHandle) {
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(colors.separator),
                    )
                    Spacer(Modifier.width(12.dp))
                    SfIcon(
                        systemName = "line.3.horizontal",
                        contentDescription = stringResource(R.string.action_drag_reorder),
                        tint = colors.tertiaryContent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSuggestionsContent(
    query: String,
    activeSuggestionId: String?,
    suggestions: List<SearchSuggestion>,
    results: List<NoteItemModel>,
    onSuggestionClick: (SearchSuggestion) -> Unit,
    onNoteClick: (NoteItemModel) -> Unit,
    topPadding: androidx.compose.ui.unit.Dp,
) {
    val colors = GlasmioTheme.colors
    val showResults = query.isNotBlank() || activeSuggestionId != null
    val activeSuggestion = suggestions.firstOrNull { it.id == activeSuggestionId }
    GlasmioOverscrollHost(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = Triple(showResults, activeSuggestionId, results.isEmpty()),
            transitionSpec = {
                val enteringResults = targetState.first && !initialState.first
                (
                    fadeIn(tween(220)) +
                        slideInVertically(spring(dampingRatio = 0.86f, stiffness = 380f)) {
                            if (enteringResults) it / 18 else -it / 24
                        }
                    ) togetherWith (
                    fadeOut(tween(150)) +
                        slideOutVertically(tween(160)) {
                            if (enteringResults) -it / 24 else it / 18
                        }
                    )
            },
            label = "searchResultsContentTransition",
        ) { (showingResults, _, isEmptyResults) ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = topPadding,
                    bottom = 110.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (activeSuggestion != null) {
                    item(key = "active_suggestion_chip") {
                        Row(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(NotesPalette.Yellow.copy(alpha = 0.16f))
                                .clickable { onSuggestionClick(activeSuggestion) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SfIcon(
                                systemName = activeSuggestion.iconName,
                                contentDescription = null,
                                tint = NotesPalette.YellowText,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = activeSuggestion.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = NotesPalette.YellowText,
                            )
                            SfIcon(
                                systemName = "xmark",
                                contentDescription = stringResource(R.string.home_clear_filter),
                                tint = NotesPalette.YellowText,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
                item(key = "section_title") {
                    Text(
                        text = if (showingResults) stringResource(R.string.home_top_hits_count, results.size) else stringResource(R.string.home_suggested),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.content,
                        modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                    )
                }
                if (!showingResults) {
                    item(key = "suggestions_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ContinuousRoundedRectangle(26.dp))
                                .background(colors.elevatedBackground),
                        ) {
                            suggestions.forEachIndexed { index, suggestion ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .clickable { onSuggestionClick(suggestion) }
                                        .padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SfIcon(
                                        systemName = suggestion.iconName,
                                        contentDescription = null,
                                        tint = NotesPalette.Yellow,
                                        modifier = Modifier.size(21.dp),
                                    )
                                    Spacer(Modifier.width(16.dp))
                                    Text(
                                        text = suggestion.localizedTitle(),
                                        fontSize = 17.sp,
                                        color = colors.content,
                                    )
                                }
                                if (index < suggestions.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 55.dp),
                                        thickness = 0.5.dp,
                                        color = colors.separator,
                                    )
                                }
                            }
                        }
                    }
                } else if (isEmptyResults) {
                    item(key = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.home_no_results),
                                fontSize = 16.sp,
                                color = colors.secondaryContent,
                            )
                        }
                    }
                } else {
                    item(key = "results_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ContinuousRoundedRectangle(26.dp))
                                .background(colors.elevatedBackground)
                                .animateContentSize(spring(dampingRatio = 0.86f, stiffness = 380f)),
                        ) {
                            results.forEachIndexed { index, note ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onNoteClick(note) }
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = note.title,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.content,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${formatNoteRowTime(note.modifiedAt)}  ${note.snippet.orEmpty()}",
                                        fontSize = 14.sp,
                                        color = colors.secondaryContent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (index < results.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 20.dp),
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
    }
}

/**
 * 04-新建文件夹 Modal Sheet matching references/01-文件夹与搜索/04-新建文件夹页面.png.
 */
@Composable
fun NewFolderSheetOverlay(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onMakeSmartFolder: () -> Unit,
    parentFolder: NoteFolderModel? = null,
    onClearParent: () -> Unit = {},
    skipEnterAnimation: Boolean = false,
    stackDepth: Float = 0f,
) {
    val colors = GlasmioTheme.colors
    val defaultFolderName = stringResource(R.string.folder_new_folder)
    var name by remember {
        mutableStateOf(TextFieldValue(defaultFolderName, selection = TextRange(0, defaultFolderName.length)))
    }
    NotesAnimatedSheet(
        heightFraction = 0.95f,
        onDismiss = onDismiss,
        skipEnterAnimation = skipEnterAnimation,
        stackDepth = stackDepth,
    ) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            // Sheet top toolbar: X | 新建文件夹 | yellow checkmark
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NotesCircularGlassButton(onClick = dismiss, size = 44.dp) {
                    SfIcon(
                        systemName = "xmark",
                        contentDescription = stringResource(R.string.action_close),
                        tint = colors.content,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.folder_new_folder),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                NotesYellowCheckButton(
                    onClick = { onConfirm(name.text) },
                    enabled = name.text.isNotBlank(),
                    size = 44.dp,
                )
            }

            Spacer(Modifier.height(22.dp))

            // Folder name rounded pill field with clear button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(Capsule())
                    .background(colors.elevatedBackground)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 17.sp,
                            color = colors.content,
                            background = NotesPalette.YellowTint.takeIf { name.selection.length > 0 } ?: Color.Transparent,
                        ),
                        cursorBrush = SolidColor(NotesPalette.Yellow),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (name.text.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(colors.tertiaryContent)
                            .clickable { name = TextFieldValue() },
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            systemName = "xmark",
                            contentDescription = stringResource(R.string.action_clear),
                            tint = Color.White,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }

            if (parentFolder != null) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Capsule())
                        .background(colors.elevatedBackground)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SfIcon(
                        systemName = "folder",
                        contentDescription = null,
                        tint = NotesPalette.Yellow,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.folder_subfolder_under, parentFolder.localizedTitle()),
                        fontSize = 14.sp,
                        color = colors.secondaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(colors.tertiaryContent)
                            .clickable(onClick = onClearParent),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            systemName = "xmark",
                            contentDescription = stringResource(R.string.action_clear),
                            tint = Color.White,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Make into Smart Folder card row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ContinuousRoundedRectangle(24.dp))
                    .background(colors.elevatedBackground)
                    .clickable(onClick = onMakeSmartFolder)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NotesBadgeIcon(
                    systemName = "folder.badge.gearshape",
                    backgroundColor = NotesPalette.YellowBright,
                    size = 36.dp,
                    cornerRadius = 9.dp,
                    iconSize = 21.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.folder_make_smart_folder),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.content,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.folder_make_smart_subtitle),
                        fontSize = 13.sp,
                        color = colors.secondaryContent,
                    )
                }
                SfIcon(
                    systemName = "chevron.right",
                    contentDescription = null,
                    tint = colors.tertiaryContent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

// --- Compose Previews for 1:1 screenshot verification against references/01-文件夹与搜索/ ---

@Composable
private fun PreviewFoldersShell(
    editMode: Boolean = false,
    searchActive: Boolean = false,
    accountMenu: Boolean = false,
    newFolder: NoteAccountType? = null,
    folderMenuGuid: String? = null,
    convertFolder: NoteFolderModel? = null,
) {
    NotesTheme(darkTheme = false) {
        GlasmioIconProvider(resolver = NotesIconResolver) {
            FoldersHomeScreen(
                callRecordingsFolder = SampleNotesFixtures.folders[0],
                icloudFolders = SampleNotesFixtures.folders.filter { it.account == NoteAccountType.ICLOUD },
                localFolders = SampleNotesFixtures.folders.filter { it.account == NoteAccountType.LOCAL },
                icloudExpanded = true,
                localExpanded = true,
                showCallRecordingsInOtherFolders = true,
                callRecordingsGroupByDate = GroupByDateMode.DEFAULT_ON,
                searchResults = { _, _ -> SampleNotesFixtures.notes },
                onToggleICloudExpanded = {},
                onToggleLocalExpanded = {},
                onOpenFolder = {},
                onOpenNote = {},
                onComposeNote = {},
                onCreateFolder = { _, _, _, _ -> },
                onRenameFolder = { _, _ -> },
                onDeleteFolder = {},
                onReorderFolders = { _, _ -> },
                onConvertToSmartFolder = {},
                onSetShowCallRecordingsInOthers = {},
                onSetCallRecordingsGroupByDate = {},
                onOpenICloudAccountSheet = {},
                initialEditMode = editMode,
                initialSearchActive = searchActive,
                initialNewFolderAccountMenu = accountMenu,
                initialNewFolderAccount = newFolder,
                initialFolderMenuGuid = folderMenuGuid,
                initialConvertDialogFolder = convertFolder,
            )
        }
    }
}

@Preview(name = "01-文件夹主页", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFoldersHome() = PreviewFoldersShell()

@Preview(name = "02-搜索建议列表", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFoldersSearchSuggestions() = PreviewFoldersShell(searchActive = true)

@Preview(name = "03-新建文件夹-选择账户", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFoldersAccountMenu() = PreviewFoldersShell(accountMenu = true)

@Preview(name = "04-新建文件夹页面", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewNewFolderSheet() = PreviewFoldersShell(newFolder = NoteAccountType.ICLOUD)

@Preview(name = "05-文件夹编辑模式", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFoldersEditMode() = PreviewFoldersShell(editMode = true)

@Preview(name = "06-通话录音菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewCallRecordingsMenu() = PreviewFoldersShell(editMode = true, folderMenuGuid = CALL_RECORDINGS_FOLDER_GUID)

@Preview(name = "08-普通文件夹菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewRegularFolderMenu() = PreviewFoldersShell(editMode = true, folderMenuGuid = SampleNotesFixtures.folders.last().guid)

@Preview(name = "09-转换为智能文件夹弹窗", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewConvertSmartFolderDialog() = PreviewFoldersShell(convertFolder = SampleNotesFixtures.folders.last())

@Preview(name = "暗色-文件夹主页", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewFoldersHomeDark() {
    NotesTheme(darkTheme = true) {
        GlasmioIconProvider(resolver = NotesIconResolver) {
            FoldersHomeScreen(
                callRecordingsFolder = SampleNotesFixtures.folders[0],
                icloudFolders = SampleNotesFixtures.folders.filter { it.account == NoteAccountType.ICLOUD },
                localFolders = SampleNotesFixtures.folders.filter { it.account == NoteAccountType.LOCAL },
                icloudExpanded = true,
                localExpanded = true,
                showCallRecordingsInOtherFolders = true,
                callRecordingsGroupByDate = GroupByDateMode.DEFAULT_ON,
                searchResults = { _, _ -> SampleNotesFixtures.notes },
                onToggleICloudExpanded = {},
                onToggleLocalExpanded = {},
                onOpenFolder = {},
                onOpenNote = {},
                onComposeNote = {},
                onCreateFolder = { _, _, _, _ -> },
                onRenameFolder = { _, _ -> },
                onDeleteFolder = {},
                onReorderFolders = { _, _ -> },
                onConvertToSmartFolder = {},
                onSetShowCallRecordingsInOthers = {},
                onSetCallRecordingsGroupByDate = {},
                onOpenICloudAccountSheet = {},
            )
        }
    }
}
