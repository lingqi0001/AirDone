package com.moss.notes.ui
import androidx.compose.ui.platform.LocalContext
import com.moss.notes.R
import androidx.compose.ui.res.stringResource

import android.graphics.BitmapFactory
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.notes.data.FolderDisplayPrefs
import com.moss.notes.data.GroupByDateMode
import com.moss.notes.data.NoteAttachmentModel
import com.moss.notes.data.NoteFolderModel
import com.moss.notes.data.NoteItemModel
import com.moss.notes.data.NoteSortBy
import com.moss.notes.data.NoteViewMode
import com.moss.notes.data.SampleNotesFixtures
import com.moss.notes.theme.NotesPalette
import androidx.compose.ui.util.lerp
import com.moss.notes.theme.NotesTheme
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.swipeBackExcluded
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import androidx.compose.ui.text.style.LineHeightStyle
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderCollapseState
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioOverscrollHost
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioMenuDragHost
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog

private data class NoteContextMenuData(
    val id: String,
    val note: NoteItemModel,
    val bounds: Rect,
    val pressRootX: Float? = null,
    val isStaticPreview: Boolean = false,
    val isGalleryCard: Boolean = false,
    val cardContent: @Composable BoxScope.() -> Unit,
) {
    var menuBounds: Rect? = null
}

/**
 * Module 3: 备忘录列表 (matching references/03-备忘录列表/01..04.png and IMG_5115.PNG selection mode).
 */
@Composable
fun NotesListScreen(
    folder: NoteFolderModel,
    notes: List<NoteItemModel>,
    displayPrefs: FolderDisplayPrefs,
    onBack: () -> Unit,
    onOpenNote: (NoteItemModel) -> Unit,
    onComposeNote: () -> Unit,
    onUpdatePrefs: (FolderDisplayPrefs) -> Unit,
    onPinNote: (NoteItemModel) -> Unit,
    onLockNote: (NoteItemModel) -> Unit,
    onDuplicateNote: (NoteItemModel) -> Unit,
    onMoveNote: (NoteItemModel) -> Unit,
    onMoveNotesBatch: (List<NoteItemModel>) -> Unit = {},
    onDeleteNote: (NoteItemModel) -> Unit,
    onRestoreNote: ((NoteItemModel) -> Unit)? = null,
    onShareNote: (NoteItemModel) -> Unit,
    modifier: Modifier = Modifier,
    initialMoreMenuOpen: Boolean = false,
    initialLongPressNote: NoteItemModel? = null,
    initialSelectionMode: Boolean = false,
    showBottomSearchBar: Boolean = true,
    externalSearchActive: Boolean? = null,
    externalSearchQuery: TextFieldValue? = null,
    onExternalSearchActiveChange: ((Boolean) -> Unit)? = null,
    onExternalSearchQueryChange: ((TextFieldValue) -> Unit)? = null,
    onSelectionModeChange: ((Boolean) -> Unit)? = null,
    onSelectionBarChange: ((NoteSelectionBarState) -> Unit)? = null,
    onModalOverlayVisibleChange: ((Boolean) -> Unit)? = null,
    folderLabelForNote: (NoteItemModel) -> String? = { null },
    attachmentDragController: AttachmentDragController? = null,
    onDropAttachmentIntoNote: ((ActiveAttachmentDrag, NoteItemModel) -> Unit)? = null,
) {
    val colors = GlasmioTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val listState = rememberLazyListState()
    val collapseState = rememberGlasmioHeaderCollapseState(
        listState,
        animationSpec = spring(dampingRatio = .92f, stiffness = 380f),
    )
    val scrollEdgeState = rememberGlasmioHeaderScrollEdgeState(listState)
    var localSearchActive by remember { mutableStateOf(false) }
    var localSearchQuery by remember { mutableStateOf(TextFieldValue()) }
    val searchActive = externalSearchActive ?: localSearchActive
    val searchQuery = externalSearchQuery ?: localSearchQuery
    val moreMenuAnchor = rememberGlasmioMenuAnchorState()
    var showMoreMenu by remember { mutableStateOf(initialMoreMenuOpen) }
    var showAttachmentsSheet by remember { mutableStateOf(false) }
    LaunchedEffect(showAttachmentsSheet) {
        onModalOverlayVisibleChange?.invoke(showAttachmentsSheet)
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onModalOverlayVisibleChange?.invoke(false) }
    }
    val menuAnchorState = rememberGlasmioMenuAnchorState()
    var activeSwipeGuid by remember { mutableStateOf<String?>(null) }
    var swipeDragging by remember { mutableStateOf(false) }
    var activeContextMenu by remember {
        mutableStateOf(
            initialLongPressNote?.let { n ->
                NoteContextMenuData(
                    id = n.guid,
                    note = n,
                    bounds = Rect.Zero,
                    isStaticPreview = true,
                    cardContent = {},
                )
            },
        )
    }
    var selectionMode by remember { mutableStateOf(initialSelectionMode) }
    var selectedGuids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var holdingNoteGuid by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(selectionMode) { onSelectionModeChange?.invoke(selectionMode) }

    val selectionProgress by animateFloatAsState(
        targetValue = if (selectionMode) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
        label = "selectionModeProgress",
    )

    val visibleNotes = remember(notes, searchQuery.text) {
        val q = searchQuery.text.trim().lowercase()
        if (q.isEmpty()) notes
        else notes.filter {
            it.title.lowercase().contains(q) || it.body.lowercase().contains(q)
        }
    }
    val currentChosen by androidx.compose.runtime.rememberUpdatedState(
        visibleNotes.filter { it.guid in selectedGuids },
    )
    val currentOnMoveNotesBatch by androidx.compose.runtime.rememberUpdatedState(onMoveNotesBatch)
    val currentOnDeleteNote by androidx.compose.runtime.rememberUpdatedState(onDeleteNote)
    val triggerMoveSelected = remember {
        {
            val chosen = currentChosen
            if (chosen.isNotEmpty()) {
                currentOnMoveNotesBatch(chosen)
                selectionMode = false
                selectedGuids = emptySet()
            }
        }
    }
    var pendingDeleteNotes by remember { mutableStateOf<List<NoteItemModel>>(emptyList()) }
    var clearSelectionAfterDelete by remember { mutableStateOf(false) }
    val triggerDeleteSelected = remember {
        {
            val chosen = currentChosen
            if (chosen.isNotEmpty()) {
                pendingDeleteNotes = chosen
                clearSelectionAfterDelete = true
            }
        }
    }
    LaunchedEffect(selectionMode, selectedGuids.size) {
        onSelectionBarChange?.invoke(
            NoteSelectionBarState(
                active = selectionMode,
                selectedCount = selectedGuids.size,
                onMove = triggerMoveSelected,
                onDelete = triggerDeleteSelected,
            ),
        )
    }
    val effectiveGroupByDate = displayPrefs.sortBy != NoteSortBy.TITLE &&
        displayPrefs.groupByDate != GroupByDateMode.OFF
    val context = LocalContext.current
    val pinnedSectionLabel = stringResource(R.string.list_pinned)
    val sections = remember(visibleNotes, effectiveGroupByDate, pinnedSectionLabel, displayPrefs.sortBy) {
        groupNotesByDate(visibleNotes, effectiveGroupByDate, context, displayPrefs.sortBy)
    }
    val pinnedNotes = remember(sections) {
        sections.firstOrNull { it.first == pinnedSectionLabel }?.second.orEmpty()
    }
    val regularSections = remember(sections) {
        sections.filterNot { it.first == pinnedSectionLabel }
    }
    var pinnedExpanded by remember(folder.guid) { mutableStateOf(true) }
    var prevPinnedCount by remember(folder.guid) { mutableIntStateOf(pinnedNotes.size) }
    var lastNonEmptyPinned by remember(folder.guid) { mutableStateOf(pinnedNotes) }
    if (pinnedNotes.isNotEmpty()) {
        lastNonEmptyPinned = pinnedNotes
    }
    LaunchedEffect(pinnedNotes.size) {
        if (prevPinnedCount == 0 && pinnedNotes.isNotEmpty()) {
            pinnedExpanded = true
        }
        prevPinnedCount = pinnedNotes.size
    }
    val displayedPinnedNotes = if (pinnedNotes.isNotEmpty()) pinnedNotes else lastNonEmptyPinned

    val allSelected = visibleNotes.isNotEmpty() && selectedGuids.size == visibleNotes.size

    GlasmioBackdropHost(
        modifier = modifier.fillMaxSize(),
        sampledContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.groupedBackground),
            ) {
                GlasmioOverscrollHost(
                    Modifier
                        .fillMaxSize()
                        .scrollEdgeContentFade(
                            progress = { scrollEdgeState.value },
                            headerHeight = statusTop + 62.dp,
                            headerTop = statusTop,
                            solidBackgroundColor = colors.groupedBackground,
                        ),
                ) {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = activeContextMenu == null && !showMoreMenu && !swipeDragging,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = statusTop + 62.dp,
                            bottom = 110.dp,
                            start = 16.dp,
                            end = 16.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "header") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .padding(start = 6.dp, bottom = 6.dp)
                                        .graphicsLayer {
                                            alpha = (1f - collapseState.value * 1.45f).coerceIn(0f, 1f)
                                        },
                                ) {
                                    val headerTitle = when {
                                        !selectionMode -> folder.localizedTitle()
                                        selectedGuids.isEmpty() -> stringResource(R.string.list_select_notes)
                                        else -> stringResource(R.string.list_selected_count, selectedGuids.size)
                                    }
                                    AnimatedContent(
                                        targetState = headerTitle,
                                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                                        label = "listHeaderTitle",
                                    ) { titleText ->
                                        Text(
                                            text = titleText,
                                            fontSize = 28.sp,
                                            lineHeight = 34.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.4).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = colors.content,
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.list_notes_count, visibleNotes.size),
                                        fontSize = 14.sp,
                                        color = colors.secondaryContent,
                                    )
                                }

                                // Collapsible & animated 置顶 section — expands/collapses and appears/disappears smoothly,
                                // pushing 今天 and all subsequent date sections down/up frame-by-frame.
                                AnimatedVisibility(
                                    visible = visibleNotes.isNotEmpty() && pinnedNotes.isNotEmpty(),
                                    enter = expandVertically(
                                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
                                        expandFrom = Alignment.Top,
                                    ) + fadeIn(tween(220)),
                                    exit = shrinkVertically(
                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                                        shrinkTowards = Alignment.Top,
                                    ) + fadeOut(tween(160)),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        PinnedSectionHeader(
                                            expanded = pinnedExpanded,
                                            onToggle = { pinnedExpanded = !pinnedExpanded },
                                        )
                                        AnimatedVisibility(
                                            visible = pinnedExpanded,
                                            enter = expandVertically(
                                                animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
                                                expandFrom = Alignment.Top,
                                            ) + fadeIn(tween(180)),
                                            exit = shrinkVertically(
                                                animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                                                shrinkTowards = Alignment.Top,
                                            ) + fadeOut(tween(140)),
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Spacer(Modifier.height(10.dp))
                                                if (displayPrefs.viewMode == NoteViewMode.LIST) {
                                                    val pinnedSwipeOffsets = remember { mutableStateMapOf<String, Float>() }
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(ContinuousRoundedRectangle(26.dp))
                                                            .background(colors.elevatedBackground)
                                                            .animateContentSize(spring(dampingRatio = 0.84f, stiffness = 360f)),
                                                    ) {
                                                        displayedPinnedNotes.forEachIndexed { idx, note ->
                                                            key(note.guid) {
                                                                val revealed = activeSwipeGuid == note.guid
                                                                NotesGroupedSwipeRow(
                                                                    id = note.guid,
                                                                    activeId = activeSwipeGuid,
                                                                    onActivate = { activeSwipeGuid = it },
                                                                    enabled = !selectionMode && activeContextMenu == null,
                                                                    onDraggingChange = { swipeDragging = it },
                                                                    onOffsetChange = { pinnedSwipeOffsets[note.guid] = it },
                                                                    pinned = note.pinned,
                                                                    onPin = { activeSwipeGuid = null; onPinNote(note) },
                                                                    onShare = { activeSwipeGuid = null; onShareNote(note) },
                                                                    onMove = { activeSwipeGuid = null; onMoveNote(note) },
                                                                    onDelete = { activeSwipeGuid = null; pendingDeleteNotes = listOf(note); clearSelectionAfterDelete = false },
                                                                ) {
                                                                    NoteListRow(
                                                                        note = note,
                                                                        timestamp = note.listTimestamp(displayPrefs.sortBy),
                                                                        folderLabel = folderLabelForNote(note),
                                                                        selectionProgress = selectionProgress,
                                                                        selected = selectionMode && note.guid in selectedGuids,
                                                                        isLifted = activeContextMenu?.id == note.guid && activeContextMenu?.isStaticPreview == false,
                                                                        menuAnchorState = menuAnchorState,
                                                                        longPressEnabled = !selectionMode && !revealed && activeContextMenu == null,
                                                                        onHoldingChange = { holding ->
                                                                            holdingNoteGuid = if (holding) note.guid else if (holdingNoteGuid == note.guid) null else holdingNoteGuid
                                                                        },
                                                                        onClick = {
                                                                            when {
                                                                                selectionMode -> {
                                                                                    selectedGuids = if (note.guid in selectedGuids) {
                                                                                        selectedGuids - note.guid
                                                                                    } else {
                                                                                        selectedGuids + note.guid
                                                                                    }
                                                                                }
                                                                                activeSwipeGuid != null -> activeSwipeGuid = null
                                                                                else -> onOpenNote(note)
                                                                            }
                                                                        },
                                                                        onTriggerContextMenu = { data ->
                                                                            activeSwipeGuid = null
                                                                            holdingNoteGuid = null
                                                                            activeContextMenu = data
                                                                        },
                                                                    )
                                                                }
                                                                if (idx < displayedPinnedNotes.lastIndex) {
                                                                    val aboveOff = pinnedSwipeOffsets[note.guid] ?: 0f
                                                                    val belowOff = pinnedSwipeOffsets[displayedPinnedNotes[idx + 1].guid] ?: 0f
                                                                    val dividerOffset = if (abs(aboveOff) >= abs(belowOff)) aboveOff else belowOff
                                                                    HorizontalDivider(
                                                                        modifier = Modifier
                                                                            .graphicsLayer { translationX = dividerOffset }
                                                                            .padding(start = (20f + 36f * selectionProgress).dp),
                                                                        thickness = 0.5.dp,
                                                                        color = colors.separator,
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .animateContentSize(spring(dampingRatio = 0.84f, stiffness = 360f)),
                                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                                    ) {
                                                        displayedPinnedNotes.chunked(3).forEach { rowItems ->
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                            ) {
                                                                rowItems.forEach { note ->
                                                                    key(note.guid) {
                                                                        NoteGalleryCard(
                                                                            note = note,
                                                                            timestamp = note.listTimestamp(displayPrefs.sortBy),
                                                                            isLifted = activeContextMenu?.id == note.guid && activeContextMenu?.isStaticPreview == false,
                                                                            menuAnchorState = menuAnchorState,
                                                                            longPressEnabled = activeContextMenu == null,
                                                                            onHoldingChange = { holding ->
                                                                                holdingNoteGuid = if (holding) note.guid else if (holdingNoteGuid == note.guid) null else holdingNoteGuid
                                                                            },
                                                                            onClick = { onOpenNote(note) },
                                                                            onTriggerContextMenu = { data ->
                                                                                holdingNoteGuid = null
                                                                                activeContextMenu = data
                                                                            },
                                                                            modifier = Modifier.weight(1f),
                                                                        )
                                                                    }
                                                                }
                                                                repeat(3 - rowItems.size) {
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

                        if (visibleNotes.isEmpty()) {
                            item(key = "empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 80.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.list_no_notes),
                                        fontSize = 17.sp,
                                        color = colors.secondaryContent,
                                    )
                                }
                            }
                        } else if (displayPrefs.viewMode == NoteViewMode.LIST) {
                            regularSections.forEach { (sectionTitle, items) ->
                                if (sectionTitle.isNotEmpty()) {
                                    item(key = "sec_hdr_$sectionTitle") {
                                        Text(
                                            text = sectionTitle,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.content,
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = tween(220),
                                                    fadeOutSpec = tween(160),
                                                    placementSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
                                                )
                                                .padding(start = 8.dp, top = 8.dp, bottom = 2.dp),
                                        )
                                    }
                                }
                                item(key = "sec_card_$sectionTitle") {
                                    val sectionSwipeOffsets = remember(sectionTitle) { mutableStateMapOf<String, Float>() }
                                    Column(
                                        modifier = Modifier
                                            .animateItem(
                                                fadeInSpec = tween(220),
                                                fadeOutSpec = tween(160),
                                                placementSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
                                            )
                                            .fillMaxWidth()
                                            .clip(ContinuousRoundedRectangle(26.dp))
                                            .background(colors.elevatedBackground)
                                            .animateContentSize(spring(dampingRatio = 0.84f, stiffness = 360f)),
                                    ) {
                                        items.forEachIndexed { idx, note ->
                                            key(note.guid) {
                                                val revealed = activeSwipeGuid == note.guid
                                                NotesGroupedSwipeRow(
                                                    id = note.guid,
                                                    activeId = activeSwipeGuid,
                                                    onActivate = { activeSwipeGuid = it },
                                                    enabled = !selectionMode && activeContextMenu == null,
                                                    onDraggingChange = { swipeDragging = it },
                                                    onOffsetChange = { sectionSwipeOffsets[note.guid] = it },
                                                    pinned = note.pinned,
                                                    onPin = { activeSwipeGuid = null; onPinNote(note) },
                                                    onShare = { activeSwipeGuid = null; onShareNote(note) },
                                                    onMove = { activeSwipeGuid = null; onMoveNote(note) },
                                                    onDelete = { activeSwipeGuid = null; pendingDeleteNotes = listOf(note); clearSelectionAfterDelete = false },
                                                ) {
                                                    NoteListRow(
                                                        note = note,
                                                        timestamp = note.listTimestamp(displayPrefs.sortBy),
                                                        folderLabel = folderLabelForNote(note),
                                                        selectionProgress = selectionProgress,
                                                        selected = selectionMode && note.guid in selectedGuids,
                                                        isLifted = activeContextMenu?.id == note.guid && activeContextMenu?.isStaticPreview == false,
                                                        menuAnchorState = menuAnchorState,
                                                        longPressEnabled = !selectionMode && !revealed && activeContextMenu == null,
                                                        onHoldingChange = { holding ->
                                                            holdingNoteGuid = if (holding) note.guid else if (holdingNoteGuid == note.guid) null else holdingNoteGuid
                                                        },
                                                        onClick = {
                                                            when {
                                                                selectionMode -> {
                                                                    selectedGuids = if (note.guid in selectedGuids) {
                                                                        selectedGuids - note.guid
                                                                    } else {
                                                                        selectedGuids + note.guid
                                                                    }
                                                                }
                                                                activeSwipeGuid != null -> activeSwipeGuid = null
                                                                else -> onOpenNote(note)
                                                            }
                                                        },
                                                        onTriggerContextMenu = { data ->
                                                            activeSwipeGuid = null
                                                            holdingNoteGuid = null
                                                            activeContextMenu = data
                                                        },
                                                    )
                                                }
                                                if (idx < items.lastIndex) {
                                                    val aboveOff = sectionSwipeOffsets[note.guid] ?: 0f
                                                    val belowOff = sectionSwipeOffsets[items[idx + 1].guid] ?: 0f
                                                    val dividerOffset = if (abs(aboveOff) >= abs(belowOff)) aboveOff else belowOff
                                                    HorizontalDivider(
                                                        modifier = Modifier
                                                            .graphicsLayer { translationX = dividerOffset }
                                                            .padding(start = (20f + 36f * selectionProgress).dp),
                                                        thickness = 0.5.dp,
                                                        color = colors.separator,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // 04-画廊视图-按日期分组 (iOS 3-column compact thumbnail grid)
                            regularSections.forEach { (sectionTitle, items) ->
                                if (sectionTitle.isNotEmpty()) {
                                    item(key = "gal_hdr_$sectionTitle") {
                                        Text(
                                            text = sectionTitle,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.content,
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = tween(220),
                                                    fadeOutSpec = tween(160),
                                                    placementSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
                                                )
                                                .padding(start = 6.dp, top = 8.dp, bottom = 4.dp),
                                        )
                                    }
                                }
                                val rows = items.chunked(3)
                                rows.forEachIndexed { rIdx, rowItems ->
                                    item(key = "gal_row_${sectionTitle}_$rIdx") {
                                        Column(
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = tween(220),
                                                    fadeOutSpec = tween(160),
                                                    placementSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
                                                )
                                                .fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                rowItems.forEach { note ->
                                                    key(note.guid) {
                                                        NoteGalleryCard(
                                                            note = note,
                                                            timestamp = note.listTimestamp(displayPrefs.sortBy),
                                                            isLifted = activeContextMenu?.id == note.guid && activeContextMenu?.isStaticPreview == false,
                                                            menuAnchorState = menuAnchorState,
                                                            longPressEnabled = activeContextMenu == null,
                                                            onHoldingChange = { holding ->
                                                                holdingNoteGuid = if (holding) note.guid else if (holdingNoteGuid == note.guid) null else holdingNoteGuid
                                                            },
                                                            onClick = { onOpenNote(note) },
                                                            onTriggerContextMenu = { data ->
                                                                holdingNoteGuid = null
                                                                activeContextMenu = data
                                                            },
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                }
                                                repeat(3 - rowItems.size) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                            Spacer(Modifier.height(10.dp))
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
                val topBarBlurActive by remember { derivedStateOf { scrollEdgeState.value > 0f } }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(statusTop + 62.dp + 34.dp)
                        .progressiveBlurBackdrop(
                            backdrop = LocalGlassBackdrop.current,
                            active = topBarBlurActive,
                            alpha = { scrollEdgeState.value },
                        ),
                )

                // Top bar: transitions smoothly between (< / •••) and (全选 / ✓) + scroll-up centered title/subtitle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = statusTop + 8.dp, start = 16.dp, end = 16.dp),
                ) {
                    val topBarTitle = when {
                        !selectionMode -> folder.localizedTitle()
                        selectedGuids.isEmpty() -> stringResource(R.string.list_select_notes)
                        else -> stringResource(R.string.list_selected_count, selectedGuids.size)
                    }
                    val collapsedProgress = collapseState.value.coerceIn(0f, 1f)
                    if (collapsedProgress > 0.01f) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 64.dp)
                                .graphicsLayer {
                                    alpha = collapsedProgress
                                    translationY = (1f - collapsedProgress) * 8.dp.toPx()
                                    val s = 0.94f + 0.06f * collapsedProgress
                                    scaleX = s
                                    scaleY = s
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = topBarTitle,
                                fontSize = 16.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    lineHeightStyle = LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.Both,
                                    ),
                                ),
                            )
                            Text(
                                text = stringResource(R.string.list_notes_count, visibleNotes.size),
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                color = colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    lineHeightStyle = LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.Both,
                                    ),
                                ),
                            )
                        }
                    }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedContent(
                        targetState = selectionMode,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(spring(0.82f, 420f), initialScale = 0.88f)) togetherWith
                                (fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.88f))
                        },
                        label = "topLeftSelectionToggle",
                    ) { isSelecting ->
                        if (isSelecting) {
                            GlasmioButton(
                                onClick = {
                                    selectedGuids = if (allSelected) emptySet() else visibleNotes.map { it.guid }.toSet()
                                },
                                style = GlassSurfaceStyle.Navigation,
                                modifier = Modifier.height(44.dp),
                            ) {
                                Text(
                                    text = if (allSelected) stringResource(R.string.action_deselect_all) else stringResource(R.string.action_select_all),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.content,
                                )
                            }
                        } else {
                            NotesCircularGlassButton(onClick = onBack, size = 44.dp) {
                                SfIcon("chevron.left", stringResource(R.string.action_back), tint = colors.content, modifier = Modifier.size(22.dp))
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = selectionMode,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(spring(0.82f, 420f), initialScale = 0.86f)) togetherWith
                                (fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.86f))
                        },
                        label = "topRightSelectionToggle",
                    ) { isSelecting ->
                        if (isSelecting) {
                            NotesYellowCheckButton(
                                onClick = {
                                    selectionMode = false
                                    selectedGuids = emptySet()
                                },
                                size = 44.dp,
                            )
                        } else {
                            NotesCircularGlassButton(
                                onClick = { showMoreMenu = true },
                                size = 44.dp,
                                modifier = Modifier.glasmioMenuAnchor(
                                    state = moreMenuAnchor,
                                    onOpenMenu = { showMoreMenu = true },
                                ),
                            ) {
                                SfIcon("ellipsis", stringResource(R.string.action_more), tint = colors.content, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                }

                // Bottom bar (inline only for standalone previews; MainActivity hosts the persistent morphing bar)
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
                        },
                        onComposeClick = onComposeNote,
                        selectionMode = selectionMode,
                        selectionEnabled = selectedGuids.isNotEmpty(),
                        onMoveSelected = triggerMoveSelected,
                        onDeleteSelected = triggerDeleteSelected,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }

                // 03-更多菜单-排序方式 (morphs directly from ••• button)
                if (showMoreMenu) {
                    GlasmioCascadingMenu(
                        anchorBounds = moreMenuAnchor.bounds,
                        items = buildList {
                            add(
                                GlasmioCascadingMenuItem(
                                    title = if (displayPrefs.viewMode == NoteViewMode.LIST) stringResource(R.string.list_view_as_gallery) else stringResource(R.string.list_view_as_list),
                                    systemName = if (displayPrefs.viewMode == NoteViewMode.LIST) "square.grid.2x2" else "list.bullet",
                                    onClick = {
                                        onUpdatePrefs(
                                            displayPrefs.copy(
                                                viewMode = if (displayPrefs.viewMode == NoteViewMode.LIST) NoteViewMode.GALLERY else NoteViewMode.LIST,
                                            ),
                                        )
                                    },
                                ),
                            )
                            add(
                                GlasmioCascadingMenuItem(
                                    title = stringResource(R.string.list_select_notes),
                                    systemName = "checkmark.circle",
                                    separatorBefore = true,
                                    onClick = {
                                        activeSwipeGuid = null
                                        if (onExternalSearchActiveChange != null) onExternalSearchActiveChange(false) else localSearchActive = false
                                        if (onExternalSearchQueryChange != null) onExternalSearchQueryChange(TextFieldValue()) else localSearchQuery = TextFieldValue()
                                        selectionMode = true
                                        selectedGuids = emptySet()
                                    },
                                ),
                            )
                            add(
                                GlasmioCascadingMenuItem(
                                    title = stringResource(R.string.list_sort_by),
                                    subtitle = displayPrefs.sortBy.localizedMenuLabel(),
                                    systemName = "arrow.up.arrow.down",
                                    children = buildList {
                                        NoteSortBy.entries.forEach { sort ->
                                            add(
                                                GlasmioCascadingMenuItem(
                                                    title = sort.localizedMenuLabel(),
                                                    systemName = if (displayPrefs.sortBy == sort) "checkmark" else null,
                                                    onClick = {
                                                        val nextNewestFirst = when {
                                                            sort == NoteSortBy.TITLE && displayPrefs.sortBy != NoteSortBy.TITLE -> false
                                                            sort != NoteSortBy.TITLE && displayPrefs.sortBy == NoteSortBy.TITLE -> true
                                                            else -> displayPrefs.newestFirst
                                                        }
                                                        onUpdatePrefs(displayPrefs.copy(sortBy = sort, newestFirst = nextNewestFirst))
                                                    },
                                                ),
                                            )
                                        }
                                        if (displayPrefs.sortBy == NoteSortBy.TITLE) {
                                            add(
                                                GlasmioCascadingMenuItem(
                                                    title = stringResource(R.string.list_sort_a_to_z),
                                                    systemName = if (!displayPrefs.newestFirst) "checkmark" else null,
                                                    separatorBefore = true,
                                                    onClick = { onUpdatePrefs(displayPrefs.copy(newestFirst = false)) },
                                                ),
                                            )
                                            add(
                                                GlasmioCascadingMenuItem(
                                                    title = stringResource(R.string.list_sort_z_to_a),
                                                    systemName = if (displayPrefs.newestFirst) "checkmark" else null,
                                                    onClick = { onUpdatePrefs(displayPrefs.copy(newestFirst = true)) },
                                                ),
                                            )
                                        } else {
                                            add(
                                                GlasmioCascadingMenuItem(
                                                    title = stringResource(R.string.list_sort_newest_first),
                                                    systemName = if (displayPrefs.newestFirst) "checkmark" else null,
                                                    separatorBefore = true,
                                                    onClick = { onUpdatePrefs(displayPrefs.copy(newestFirst = true)) },
                                                ),
                                            )
                                            add(
                                                GlasmioCascadingMenuItem(
                                                    title = stringResource(R.string.list_sort_oldest_first),
                                                    systemName = if (!displayPrefs.newestFirst) "checkmark" else null,
                                                    onClick = { onUpdatePrefs(displayPrefs.copy(newestFirst = false)) },
                                                ),
                                            )
                                        }
                                    },
                                ),
                            )
                            if (displayPrefs.sortBy != NoteSortBy.TITLE) {
                                add(
                                    GlasmioCascadingMenuItem(
                                        title = stringResource(R.string.home_group_by_date),
                                        subtitle = displayPrefs.groupByDate.localizedLabel(),
                                        systemName = "calendar",
                                        separatorBefore = true,
                                        children = GroupByDateMode.entries.map { mode ->
                                            GlasmioCascadingMenuItem(
                                                title = mode.localizedLabel(),
                                                systemName = if (displayPrefs.groupByDate == mode) "checkmark" else null,
                                                onClick = { onUpdatePrefs(displayPrefs.copy(groupByDate = mode)) },
                                            )
                                        },
                                    ),
                                )
                            }
                            if (notes.any { it.attachments.isNotEmpty() }) {
                                add(
                                    GlasmioCascadingMenuItem(
                                        title = stringResource(R.string.list_view_attachments),
                                        systemName = "link",
                                        separatorBefore = true,
                                        onClick = { showAttachmentsSheet = true },
                                    ),
                                )
                            }
                        },
                        title = stringResource(R.string.list_display_options),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { showMoreMenu = false },
                        menuAnchorState = moreMenuAnchor,
                        useAccentIcons = false,
                    )
                }

                // 02-长按 lifted-card 弹簧动画 + 连续拖动菜单
                val menuData = activeContextMenu
                if (menuData != null) {
                    val target = menuData.note
                    NoteContextMenuOverlay(
                        data = menuData,
                        anchorState = menuAnchorState,
                        onDismiss = { activeContextMenu = null },
                        onOpen = { onOpenNote(target) },
                        onShare = { onShareNote(target) },
                        onMove = { onMoveNote(target) },
                        onDelete = {
                            pendingDeleteNotes = listOf(target)
                            clearSelectionAfterDelete = false
                        },
                        onPin = { onPinNote(target) },
                        onLock = { onLockNote(target) },
                        onDuplicate = { onDuplicateNote(target) },
                        isTrash = folder.isTrash,
                        onRestore = onRestoreNote?.let { cb -> { cb(target) } },
                    )
                }

                if (showAttachmentsSheet) {
                    AttachmentsBrowserSheet(
                        notes = notes,
                        onOpenNote = onOpenNote,
                        onDismiss = { showAttachmentsSheet = false },
                    )
                }

                if (pendingDeleteNotes.isNotEmpty()) {
                    val toDelete = pendingDeleteNotes
                    val isSingle = toDelete.size == 1
                    GlasmioAlertDialog(
                        title = if (isSingle) {
                            stringResource(R.string.confirm_delete_note_title)
                        } else {
                            stringResource(R.string.confirm_delete_notes_title, toDelete.size)
                        },
                        message = if (isSingle) {
                            stringResource(R.string.confirm_delete_note_message)
                        } else {
                            stringResource(R.string.confirm_delete_notes_message, toDelete.size)
                        },
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_cancel),
                                role = GlasmioAlertButtonRole.Cancel,
                                onClick = { pendingDeleteNotes = emptyList() },
                            ),
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_delete),
                                role = GlasmioAlertButtonRole.Destructive,
                                onClick = {
                                    toDelete.forEach(currentOnDeleteNote)
                                    pendingDeleteNotes = emptyList()
                                    if (clearSelectionAfterDelete) {
                                        selectionMode = false
                                        selectedGuids = emptySet()
                                    }
                                },
                            ),
                        ),
                        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
                        onDismissRequest = { pendingDeleteNotes = emptyList() },
                    )
                }
            }
        },
    )
}

/**
 * iOS-faithful bidirectional swipe row ported from Todo-reminders (`ReminderRowInteractions` +
 * `ListSwipeActions`): right-swipe reveals orange Pin/Unpin circular icon + separate gray label,
 * left-swipe reveals staggered circular icons (Share / Move / Delete) + separate gray labels,
 * with rubber-band damping, morphing foreground corners, and full-swipe haptic stretch.
 */
@Composable
private fun PinnedSectionHeader(
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "pinnedSectionChevron",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            )
            .padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.list_pinned),
            fontSize = 19.sp,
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
private fun NotesGroupedSwipeRow(
    id: String,
    activeId: String?,
    onActivate: (String?) -> Unit,
    enabled: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onOffsetChange: (Float) -> Unit = {},
    pinned: Boolean,
    onPin: () -> Unit,
    onShare: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val currentOnPin by rememberUpdatedState(onPin)
    val currentOnShare by rememberUpdatedState(onShare)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDelete by rememberUpdatedState(onDelete)
    val currentOnOffsetChange by rememberUpdatedState(onOffsetChange)

    val circleSize = 46.dp
    val actionSlotWidth = circleSize
    val actionGap = 10.dp
    val edgeMargin = 10.dp
    val actionIconSize = 21.dp
    val labelGap = 4.dp
    val actionLabelStyle = TextStyle(
        fontSize = 12.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )

    val leftRevealWidthDp = actionSlotWidth * 3 + actionGap * 2 + edgeMargin * 2
    val rightRevealWidthDp = actionSlotWidth + edgeMargin * 2
    val leftRevealPx = with(density) { leftRevealWidthDp.toPx() }
    val rightRevealPx = with(density) { rightRevealWidthDp.toPx() }

    var rowWidthPx by remember { mutableFloatStateOf(with(density) { 360.dp.toPx() }) }
    var offset by remember(id) { mutableFloatStateOf(0f) }
    var rawDrag by remember(id) { mutableFloatStateOf(0f) }
    var dragging by remember(id) { mutableStateOf(false) }
    var executingAction by remember(id) { mutableStateOf(false) }
    var animJob by remember(id) { mutableStateOf<Job?>(null) }
    var deleteHapticFired by remember(id) { mutableStateOf(false) }
    var pinHapticFired by remember(id) { mutableStateOf(false) }

    val fullDeleteThresholdPx = (rowWidthPx * 0.62f).coerceAtLeast(leftRevealPx + with(density) { 46.dp.toPx() })
    val maxLeftSwipePx = (rowWidthPx * 0.80f).coerceAtLeast(fullDeleteThresholdPx + with(density) { 36.dp.toPx() })
    val fullPinThresholdPx = (rowWidthPx * 0.42f).coerceAtLeast(rightRevealPx + with(density) { 44.dp.toPx() })
    val maxRightSwipePx = (rowWidthPx * 0.62f).coerceAtLeast(fullPinThresholdPx + with(density) { 32.dp.toPx() })

    fun animateOffsetTo(target: Float, markExecuting: Boolean = false, onDone: (() -> Unit)? = null) {
        animJob?.cancel()
        if (markExecuting) executingAction = true
        animJob = scope.launch {
            try {
                animate(
                    initialValue = offset,
                    targetValue = target,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                ) { value, _ ->
                    offset = value
                }
                onDone?.invoke()
            } finally {
                if (markExecuting) executingAction = false
            }
        }
    }

    LaunchedEffect(offset) {
        currentOnOffsetChange(offset)
    }

    LaunchedEffect(activeId) {
        if (activeId != id && abs(offset) > 0.5f && !dragging && !executingAction) {
            animateOffsetTo(0f)
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled && abs(offset) > 0.5f && !executingAction) {
            dragging = false
            onDraggingChange(false)
            animateOffsetTo(0f)
        }
    }

    DisposableEffect(id) {
        onDispose {
            if (dragging) onDraggingChange(false)
            currentOnOffsetChange(0f)
        }
    }

    val isFullDelete = offset <= -fullDeleteThresholdPx
    val isFullPin = offset >= fullPinThresholdPx

    LaunchedEffect(isFullDelete, dragging) {
        if (dragging && isFullDelete && !deleteHapticFired) {
            deleteHapticFired = true
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else if (!isFullDelete) {
            deleteHapticFired = false
        }
    }

    LaunchedEffect(isFullPin, dragging) {
        if (dragging && isFullPin && !pinHapticFired) {
            pinHapticFired = true
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else if (!isFullPin) {
            pinHapticFired = false
        }
    }

    val popSpring = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 460f) }
    val leftReveal = (-offset).coerceAtLeast(0f)
    val rightReveal = offset.coerceAtLeast(0f)

    fun staggeredScale(revealPx: Float, startDp: Float, fullDp: Float): Float {
        val startPx = with(density) { startDp.dp.toPx() }
        val fullPx = with(density) { fullDp.dp.toPx() }
        return ((revealPx - startPx) / (fullPx - startPx)).coerceIn(0f, 1f)
    }

    val deleteScale by animateFloatAsState(
        targetValue = staggeredScale(leftReveal, 14f, 60f),
        animationSpec = popSpring,
        label = "noteSwipeDeleteScale",
    )
    val moveScale by animateFloatAsState(
        targetValue = staggeredScale(leftReveal, 60f, 114f),
        animationSpec = popSpring,
        label = "noteSwipeMoveScale",
    )
    val shareScale by animateFloatAsState(
        targetValue = staggeredScale(leftReveal, 114f, 168f),
        animationSpec = popSpring,
        label = "noteSwipeShareScale",
    )
    val pinScale by animateFloatAsState(
        targetValue = staggeredScale(rightReveal, 12f, 58f),
        animationSpec = popSpring,
        label = "noteSwipePinScale",
    )

    val otherLeftActionsFade by animateFloatAsState(
        targetValue = if (isFullDelete) 0f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 520f),
        label = "noteSwipeLeftOtherFade",
    )
    val trashToLeft by animateFloatAsState(
        targetValue = if (isFullDelete) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
        label = "noteSwipeTrashToLeft",
    )
    val pinToRight by animateFloatAsState(
        targetValue = if (isFullPin) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
        label = "noteSwipePinToRight",
    )

    val swipeProgress = (abs(offset) / with(density) { 44.dp.toPx() }).coerceIn(0f, 1f)
    val swipeCornerDp = lerp(0f, 20f, swipeProgress).dp
    val rowBgTint = colors.content.copy(alpha = (if (colors.isDark) 0.05f else 0.025f) * swipeProgress)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clipToBounds()
            .onGloballyPositioned { coords ->
                if (coords.isAttached && coords.size.width > 0) {
                    rowWidthPx = coords.size.width.toFloat()
                }
            }
            .swipeBackExcluded(enabled = abs(offset) > 1f)
            .background(if (abs(offset) > 0.5f) colors.groupedBackground else Color.Transparent),
    ) {
        // Leading (right-swipe) action: 置顶 / 取消置顶
        // Past reveal width before threshold: pill widens continuously with icon anchored on left;
        // crossing threshold springs the icon across to the right.
        if (rightReveal > 1f) {
            val exposedWidthDp = with(density) { rightReveal.toDp() }
            val stretchedWidthDp = (exposedWidthDp - edgeMargin * 2).coerceAtLeast(circleSize)
            val preThresholdExtraDp = (exposedWidthDp - rightRevealWidthDp).coerceAtLeast(0.dp)
            val preThresholdPillDp = (circleSize + preThresholdExtraDp).coerceAtMost(stretchedWidthDp)
            val pillWidthDp = lerp(preThresholdPillDp.value, stretchedWidthDp.value, pinToRight).dp
            val halfExtraDp = ((pillWidthDp - circleSize) / 2f).coerceAtLeast(0.dp)
            val iconShiftX = lerp(-halfExtraDp.value, halfExtraDp.value, pinToRight).dp
            val pinLabel = if (pinned) stringResource(R.string.list_unpin) else stringResource(R.string.list_pin)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(exposedWidthDp.coerceAtLeast(rightRevealWidthDp))
                    .padding(horizontal = edgeMargin),
                contentAlignment = Alignment.CenterStart,
            ) {
                Column(
                    modifier = Modifier
                        .width(pillWidthDp.coerceAtLeast(actionSlotWidth))
                        .graphicsLayer {
                            scaleX = pinScale
                            scaleY = pinScale
                            alpha = pinScale.coerceIn(0f, 1f)
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                onActivate(null)
                                animateOffsetTo(0f, markExecuting = true) { currentOnPin() }
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(pillWidthDp)
                            .height(circleSize)
                            .clip(CircleShape)
                            .background(NotesPalette.FilterPinned),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            systemName = if (pinned) "pin" else "pin.fill",
                            contentDescription = pinLabel,
                            tint = Color.White,
                            modifier = Modifier
                                .offset(x = iconShiftX)
                                .size(actionIconSize),
                        )
                    }
                    Spacer(Modifier.height(labelGap))
                    Text(
                        text = pinLabel,
                        style = actionLabelStyle,
                        color = colors.secondaryContent,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                    )
                }
            }
        }

        // Trailing (left-swipe) actions: 共享 (blue) / 移动 (indigo) / 删除 (red)
        // Past reveal width before threshold: Delete pill widens continuously with trash anchored on right;
        // crossing threshold fades Share/Move and springs trash icon across to the left.
        if (leftReveal > 1f) {
            val exposedWidthDp = with(density) { leftReveal.toDp() }
            val stretchedDeleteWidthDp = (exposedWidthDp - edgeMargin * 2).coerceAtLeast(circleSize)
            val preThresholdExtraDp = (exposedWidthDp - leftRevealWidthDp).coerceAtLeast(0.dp)
            val preThresholdDeletePillDp = (circleSize + preThresholdExtraDp).coerceAtMost(stretchedDeleteWidthDp)
            val deletePillWidthDp = lerp(preThresholdDeletePillDp.value, stretchedDeleteWidthDp.value, trashToLeft).dp
            val deleteHalfExtraDp = ((deletePillWidthDp - circleSize) / 2f).coerceAtLeast(0.dp)
            val deleteIconShiftX = lerp(deleteHalfExtraDp.value, -deleteHalfExtraDp.value, trashToLeft).dp

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(exposedWidthDp.coerceAtLeast(leftRevealWidthDp))
                    .padding(horizontal = edgeMargin),
                contentAlignment = Alignment.CenterEnd,
            ) {
                // Share + Move sit to the left of Delete and fade out smoothly on full-swipe delete
                if (otherLeftActionsFade > 0.01f) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = deletePillWidthDp + actionGap)
                            .graphicsLayer {
                                alpha = otherLeftActionsFade
                                scaleX = 0.85f + 0.15f * otherLeftActionsFade
                                scaleY = 0.85f + 0.15f * otherLeftActionsFade
                            },
                        horizontalArrangement = Arrangement.spacedBy(actionGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NoteSwipeCircleAction(
                            systemName = "square.and.arrow.up",
                            label = stringResource(R.string.action_share),
                            circleColor = Color(0xFF007AFF),
                            labelColor = colors.secondaryContent,
                            slotWidth = actionSlotWidth,
                            circleSize = circleSize,
                            iconSize = actionIconSize,
                            labelGap = labelGap,
                            labelStyle = actionLabelStyle,
                            scale = shareScale,
                            onClick = {
                                onActivate(null)
                                animateOffsetTo(0f, markExecuting = true) { currentOnShare() }
                            },
                        )
                        NoteSwipeCircleAction(
                            systemName = "folder.fill",
                            label = stringResource(R.string.action_move),
                            circleColor = Color(0xFF5856D6),
                            labelColor = colors.secondaryContent,
                            slotWidth = actionSlotWidth,
                            circleSize = circleSize,
                            iconSize = actionIconSize,
                            labelGap = labelGap,
                            labelStyle = actionLabelStyle,
                            scale = moveScale,
                            onClick = {
                                onActivate(null)
                                animateOffsetTo(0f, markExecuting = true) { currentOnMove() }
                            },
                        )
                    }
                }

                // Delete button on the far right; stretches into a red capsule continuously past reveal
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(deletePillWidthDp.coerceAtLeast(actionSlotWidth))
                        .graphicsLayer {
                            scaleX = deleteScale
                            scaleY = deleteScale
                            alpha = deleteScale.coerceIn(0f, 1f)
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                onActivate(null)
                                animateOffsetTo(0f, markExecuting = true) { currentOnDelete() }
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(deletePillWidthDp)
                            .height(circleSize)
                            .clip(CircleShape)
                            .background(NotesPalette.DestructiveRed),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            systemName = "trash.fill",
                            contentDescription = stringResource(R.string.action_delete),
                            tint = Color.White,
                            modifier = Modifier
                                .offset(x = deleteIconShiftX)
                                .size(actionIconSize),
                        )
                    }
                    Spacer(Modifier.height(labelGap))
                    Text(
                        text = stringResource(R.string.action_delete),
                        style = actionLabelStyle,
                        color = colors.secondaryContent,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                    )
                }
            }
        }

        // Foreground row: morphs corners and shifts smoothly as user drags
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offset.roundToInt(), 0) }
                .clip(RoundedCornerShape(swipeCornerDp))
                .draggable(
                    enabled = enabled,
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        rawDrag += delta
                        offset = if (rawDrag < 0f) {
                            -nonLinearSwipeOffset(
                                raw = -rawDrag,
                                revealDistance = leftRevealPx,
                                maxOffset = maxLeftSwipePx,
                            )
                        } else if (rawDrag > 0f) {
                            nonLinearSwipeOffset(
                                raw = rawDrag,
                                revealDistance = rightRevealPx,
                                maxOffset = maxRightSwipePx,
                            )
                        } else {
                            0f
                        }
                    },
                    onDragStarted = {
                        animJob?.cancel()
                        executingAction = false
                        dragging = true
                        onDraggingChange(true)
                        onActivate(id)
                        rawDrag = when {
                            offset < 0f -> -inverseNonLinearSwipeOffset(-offset, leftRevealPx, maxLeftSwipePx)
                            offset > 0f -> inverseNonLinearSwipeOffset(offset, rightRevealPx, maxRightSwipePx)
                            else -> 0f
                        }
                    },
                    onDragStopped = { velocity ->
                        dragging = false
                        onDraggingChange(false)
                        when {
                            offset <= -fullDeleteThresholdPx -> {
                                onActivate(null)
                                animateOffsetTo(0f, markExecuting = true) { currentOnDelete() }
                            }
                            offset >= fullPinThresholdPx -> {
                                onActivate(null)
                                animateOffsetTo(0f, markExecuting = true) { currentOnPin() }
                            }
                            offset < -leftRevealPx * 0.42f || (velocity < -600f && offset < -8f) -> {
                                onActivate(id)
                                animateOffsetTo(-leftRevealPx)
                            }
                            offset > rightRevealPx * 0.45f || (velocity > 600f && offset > 8f) -> {
                                onActivate(id)
                                animateOffsetTo(rightRevealPx)
                            }
                            else -> {
                                if (activeId == id) onActivate(null)
                                animateOffsetTo(0f)
                            }
                        }
                    },
                ),
        ) {
            content()
            if (swipeProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(rowBgTint),
                )
            }
        }
    }
}

@Composable
private fun NoteSwipeCircleAction(
    systemName: String,
    label: String,
    circleColor: Color,
    labelColor: Color,
    slotWidth: androidx.compose.ui.unit.Dp,
    circleSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    labelGap: androidx.compose.ui.unit.Dp,
    labelStyle: TextStyle,
    scale: Float,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(slotWidth)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = scale.coerceIn(0f, 1f)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .clip(CircleShape)
                .background(circleColor),
            contentAlignment = Alignment.Center,
        ) {
            SfIcon(
                systemName = systemName,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(iconSize),
            )
        }
        Spacer(Modifier.height(labelGap))
        Text(
            text = label,
            style = labelStyle,
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
    }
}

@Composable
private fun NoteListRow(
    note: NoteItemModel,
    timestamp: Long,
    folderLabel: String? = null,
    selectionProgress: Float = 0f,
    selected: Boolean = false,
    isLifted: Boolean = false,
    menuAnchorState: GlasmioMenuAnchorState,
    longPressEnabled: Boolean,
    onHoldingChange: (Boolean) -> Unit = {},
    onClick: () -> Unit,
    onTriggerContextMenu: (NoteContextMenuData) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val view = LocalView.current
    val density = LocalDensity.current
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var isHolding by remember { mutableStateOf(false) }
    var suppressNextClick by remember { mutableStateOf(false) }
    val currentLongPressEnabled by rememberUpdatedState(longPressEnabled)
    val currentOnHoldingChange by rememberUpdatedState(onHoldingChange)
    val currentOnTrigger by rememberUpdatedState(onTriggerContextMenu)

    val holdScale by animateFloatAsState(
        targetValue = if (isHolding && !isLifted) 1.028f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "noteRowHoldScale",
    )

    val rowBg by animateColorAsState(
        targetValue = if (selected) {
            if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFDCDCE0)
        } else {
            colors.elevatedBackground
        },
        animationSpec = tween(180),
        label = "noteRowSelectedBg",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords = it }
            .graphicsLayer {
                alpha = if (isLifted) 0f else 1f
                scaleX = holdScale
                scaleY = holdScale
            }
            .background(rowBg)
            .clickable {
                if (suppressNextClick) {
                    suppressNextClick = false
                    return@clickable
                }
                onClick()
            }
            // Key ONLY on note.guid so setting activeContextMenu does NOT cancel the active long-press coroutine!
            .pointerInput(note.guid, timestamp) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    suppressNextClick = false
                    if (!currentLongPressEnabled) return@awaitEachGesture
                    var travel = Offset.Zero
                    val releasedBeforeHold = try {
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed || change.isConsumed) break
                                travel += change.positionChange()
                                if (abs(travel.y) > viewConfiguration.touchSlop || abs(travel.x) > viewConfiguration.touchSlop) {
                                    break
                                }
                                if (event.changes.firstOrNull { it.id == down.id }?.uptimeMillis?.minus(down.uptimeMillis) ?: 0L >= 110L) {
                                    isHolding = true
                                }
                            }
                            true
                        }
                    } finally {
                        isHolding = false
                    }
                    if (releasedBeforeHold != null) {
                        currentOnHoldingChange(false)
                    } else if (currentLongPressEnabled) {
                        suppressNextClick = true
                        val c = coords?.takeIf { it.isAttached } ?: run {
                            currentOnHoldingChange(false)
                            return@awaitEachGesture
                        }
                        val topLeft = c.localToScreen(Offset.Zero)
                        val rowBounds = Rect(
                            topLeft.x,
                            topLeft.y,
                            topLeft.x + c.size.width.toFloat(),
                            topLeft.y + c.size.height.toFloat(),
                        )
                        val origin = c.localToScreen(down.position)
                        val downRoot = c.localToRoot(down.position)
                        val selection = menuAnchorState.dragSelection
                        val token = Any()
                        val acquired = selection.acquire(token, origin)
                        currentOnTrigger(
                            NoteContextMenuData(
                                id = note.guid,
                                note = note,
                                bounds = rowBounds,
                                pressRootX = downRoot.x,
                                isStaticPreview = false,
                                isGalleryCard = false,
                                cardContent = {
                                    NoteListRowContent(note = note, timestamp = timestamp, folderLabel = folderLabel, selectionProgress = 0f, selected = false)
                                },
                            ),
                        )
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        try {
                            val moveSlop = with(density) { 4.dp.toPx() }
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val current = coords?.takeIf { it.isAttached }?.localToScreen(change.position)
                                if (acquired && current != null) {
                                    if (!change.pressed) {
                                        selection.finish(token, current)
                                    } else if ((current - origin).getDistance() > moveSlop || selection.position != null) {
                                        selection.move(token, current)
                                    }
                                }
                                event.changes.forEach { it.consume() }
                                if (!change.pressed) break
                            }
                        } finally {
                            if (acquired) selection.finish(token)
                            currentOnHoldingChange(false)
                        }
                    } else {
                        currentOnHoldingChange(false)
                    }
                }
            },
    ) {
        NoteListRowContent(note = note, timestamp = timestamp, folderLabel = folderLabel, selectionProgress = selectionProgress, selected = selected)
    }
}

@Composable
private fun NoteListRowContent(
    note: NoteItemModel,
    timestamp: Long,
    folderLabel: String? = null,
    selectionProgress: Float = 0f,
    selected: Boolean = false,
) {
    val colors = GlasmioTheme.colors
    val checkFillScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "selectionCheckScale",
    )
    val previewAttachment = remember(note.guid, note.locked, note.attachments) {
        if (note.locked) null
        else note.attachments.firstOrNull { att ->
            att.kind == "drawing" || att.kind == "image" || att.kind == "scan"
        }
    }

    val tightTextStyle = remember {
        TextStyle(
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both,
            ),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        // Circle slides in smoothly from the left while entering selection mode
        if (selectionProgress > 0.005f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .graphicsLayer {
                        translationX = (-34.dp).toPx() * (1f - selectionProgress)
                        alpha = selectionProgress.coerceIn(0f, 1f)
                    }
                    .size(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                // Outer circle ring (always visible when in selection mode)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .border(
                            width = 1.5.dp,
                            color = if (selected) NotesPalette.Yellow else Color(0xFFC7C7CC),
                            shape = CircleShape,
                        ),
                )
                // Spring-animated yellow fill + white checkmark confirmation
                if (checkFillScale > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = checkFillScale
                                scaleY = checkFillScale
                                alpha = checkFillScale.coerceIn(0f, 1f)
                            }
                            .clip(CircleShape)
                            .background(NotesPalette.Yellow),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("checkmark", null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }

        // Text column + optional right-side drawing/image thumbnail smoothly shift right as circle slides in
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = (36f * selectionProgress).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = note.title,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = tightTextStyle,
                        modifier = Modifier.weight(1f),
                    )
                    if (note.isShared) {
                        Spacer(Modifier.width(6.dp))
                        SfIcon("person.2", stringResource(R.string.folder_shared), tint = colors.secondaryContent, modifier = Modifier.size(14.dp))
                    }
                    if (note.locked) {
                        Spacer(Modifier.width(6.dp))
                        SfIcon("lock.fill", stringResource(R.string.list_locked), tint = colors.secondaryContent, modifier = Modifier.size(13.dp))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatNoteRowTime(timestamp),
                        fontSize = 14.5.sp,
                        lineHeight = 18.sp,
                        color = colors.secondaryContent,
                        style = tightTextStyle,
                    )
                    val cleanTitle = note.title.replace("\uFFFC", "").trim()
                    val rawPreview = (note.snippet ?: note.body.lines().drop(1).firstOrNull().orEmpty())
                        .replace("\uFFFC", "")
                        .trim()
                    val isTruncatedTitleEcho = rawPreview.isNotEmpty() && cleanTitle.isNotEmpty() && (
                        rawPreview.equals(cleanTitle, ignoreCase = true) ||
                            (rawPreview.endsWith("...") && cleanTitle.startsWith(rawPreview.removeSuffix("...").trim(), ignoreCase = true)) ||
                            (rawPreview.endsWith("…") && cleanTitle.startsWith(rawPreview.removeSuffix("…").trim(), ignoreCase = true))
                        )
                    val effectiveTextPreview = if (isTruncatedTitleEcho) "" else rawPreview
                    val audioCount = note.attachments.count { it.kind == "audio" }
                    val hasDrawing = note.attachments.any { it.kind == "drawing" }
                    val preview = when {
                        note.locked -> stringResource(R.string.list_locked)
                        effectiveTextPreview.isNotBlank() -> effectiveTextPreview
                        hasDrawing -> stringResource(R.string.list_handwritten_note)
                        audioCount > 0 -> stringResource(R.string.list_recordings_count, audioCount)
                        else -> stringResource(R.string.list_no_additional_text)
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = preview,
                        fontSize = 14.5.sp,
                        lineHeight = 18.sp,
                        color = colors.secondaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = tightTextStyle,
                        modifier = Modifier.weight(1f),
                    )
                }
                val sharedMetaLabel = if (note.isShared) {
                    when {
                        !note.sharedBy.isNullOrBlank() -> stringResource(R.string.shared_by_label, note.sharedBy)
                        note.isPublicShare -> stringResource(R.string.shared_public_label)
                        note.sharedCount != null -> stringResource(R.string.shared_people_count, note.sharedCount)
                        else -> stringResource(R.string.folder_shared)
                    }
                } else {
                    null
                }
                if (!folderLabel.isNullOrBlank() || sharedMetaLabel != null) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!folderLabel.isNullOrBlank()) {
                            SfIcon(
                                systemName = "folder",
                                contentDescription = null,
                                tint = colors.secondaryContent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = folderLabel,
                                fontSize = 13.5.sp,
                                lineHeight = 17.sp,
                                color = colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = tightTextStyle,
                            )
                        }
                        if (sharedMetaLabel != null) {
                            if (!folderLabel.isNullOrBlank()) {
                                Text(
                                    text = "·",
                                    fontSize = 13.5.sp,
                                    lineHeight = 17.sp,
                                    color = colors.secondaryContent,
                                    style = tightTextStyle,
                                )
                            }
                            Text(
                                text = sharedMetaLabel,
                                fontSize = 13.5.sp,
                                lineHeight = 17.sp,
                                color = colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = tightTextStyle,
                            )
                        }
                    }
                }
            }

            if (previewAttachment != null) {
                Spacer(Modifier.width(12.dp))
                NoteRowThumbnail(attachment = previewAttachment)
            }
        }
    }
}

@Composable
private fun NoteRowThumbnail(
    attachment: NoteAttachmentModel,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val shape = ContinuousRoundedRectangle(12.dp)
    val thumbBg = if (colors.isDark) Color(0xFF2C2C2E) else Color.White
    val thumbBorder = if (colors.isDark) Color(0xFF3A3A3C) else Color(0x1A000000)
    val bitmap = remember(attachment.localPath) {
        val path = attachment.localPath
        if (!path.isNullOrBlank()) {
            runCatching {
                val f = java.io.File(path)
                if (f.exists() && f.length() > 0L) {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
                } else null
            }.getOrNull()
        } else null
    }
    val strokes = attachment.drawingStrokes.orEmpty()

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(shape)
            .background(thumbBg)
            .border(0.6.dp, thumbBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> {
                Image(
                    bitmap = bitmap,
                    contentDescription = attachment.name,
                    contentScale = if (attachment.kind == "drawing") ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (attachment.kind == "drawing") 4.dp else 0.dp),
                )
            }
            strokes.isNotEmpty() -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                ) {
                    val srcW = (attachment.drawingWidthPx ?: 800).coerceAtLeast(1).toFloat()
                    val srcH = (attachment.drawingHeightPx ?: 800).coerceAtLeast(1).toFloat()
                    val scale = minOf(size.width / srcW, size.height / srcH)
                    val offsetX = (size.width - srcW * scale) * 0.5f
                    val offsetY = (size.height - srcH * scale) * 0.5f
                    strokes.forEach { stroke ->
                        if (stroke.isEraser || stroke.points.isEmpty()) return@forEach
                        val strokeColor = if (!colors.isDark && stroke.colorArgb == android.graphics.Color.WHITE) {
                            Color(0xFF1C1C1E)
                        } else if (colors.isDark && stroke.colorArgb == android.graphics.Color.BLACK) {
                            Color.White
                        } else {
                            Color(stroke.colorArgb)
                        }
                        val widthPx = (stroke.strokeWidthPx * scale).coerceAtLeast(1.2f)
                        if (stroke.points.size == 1) {
                            val pt = stroke.points.first()
                            drawCircle(
                                color = strokeColor,
                                radius = widthPx * 0.6f,
                                center = Offset(offsetX + pt.x * scale, offsetY + pt.y * scale),
                            )
                        } else {
                            val path = Path().apply {
                                val first = stroke.points.first()
                                moveTo(offsetX + first.x * scale, offsetY + first.y * scale)
                                for (i in 1 until stroke.points.size) {
                                    val pt = stroke.points[i]
                                    lineTo(offsetX + pt.x * scale, offsetY + pt.y * scale)
                                }
                            }
                            drawPath(
                                path = path,
                                color = strokeColor,
                                style = Stroke(
                                    width = widthPx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                    }
                }
            }
            else -> {
                SfIcon(
                    systemName = if (attachment.kind == "drawing") "pencil.tip.crop.circle" else "photo",
                    contentDescription = null,
                    tint = colors.tertiaryContent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun NoteGalleryCard(
    note: NoteItemModel,
    timestamp: Long,
    isLifted: Boolean = false,
    menuAnchorState: GlasmioMenuAnchorState,
    longPressEnabled: Boolean,
    onHoldingChange: (Boolean) -> Unit = {},
    onClick: () -> Unit,
    onTriggerContextMenu: (NoteContextMenuData) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var isHolding by remember { mutableStateOf(false) }
    var suppressNextClick by remember { mutableStateOf(false) }
    val currentLongPressEnabled by rememberUpdatedState(longPressEnabled)
    val currentOnHoldingChange by rememberUpdatedState(onHoldingChange)
    val currentOnTrigger by rememberUpdatedState(onTriggerContextMenu)

    val holdScale by animateFloatAsState(
        targetValue = if (isHolding && !isLifted) 1.032f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "galleryCardHoldScale",
    )

    val colors = GlasmioTheme.colors
    val displayTitle = note.title.replace("\uFFFC", "").trim()

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords = it }
                .graphicsLayer {
                    alpha = if (isLifted) 0f else 1f
                    scaleX = holdScale
                    scaleY = holdScale
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    if (suppressNextClick) {
                        suppressNextClick = false
                        return@clickable
                    }
                    onClick()
                }
                .pointerInput(note.guid, timestamp) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    suppressNextClick = false
                    if (!currentLongPressEnabled) return@awaitEachGesture
                    var travel = Offset.Zero
                    val releasedBeforeHold = try {
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed || change.isConsumed) break
                                travel += change.positionChange()
                                if (abs(travel.y) > viewConfiguration.touchSlop || abs(travel.x) > viewConfiguration.touchSlop) {
                                    break
                                }
                                if (event.changes.firstOrNull { it.id == down.id }?.uptimeMillis?.minus(down.uptimeMillis) ?: 0L >= 110L) {
                                    isHolding = true
                                }
                            }
                            true
                        }
                    } finally {
                        isHolding = false
                    }
                    if (releasedBeforeHold != null) {
                        currentOnHoldingChange(false)
                    } else if (currentLongPressEnabled) {
                        suppressNextClick = true
                        val c = coords?.takeIf { it.isAttached } ?: run {
                            currentOnHoldingChange(false)
                            return@awaitEachGesture
                        }
                        val topLeft = c.localToScreen(Offset.Zero)
                        val cardBounds = Rect(
                            topLeft.x,
                            topLeft.y,
                            topLeft.x + c.size.width.toFloat(),
                            topLeft.y + c.size.height.toFloat(),
                        )
                        val origin = c.localToScreen(down.position)
                        val downRoot = c.localToRoot(down.position)
                        val selection = menuAnchorState.dragSelection
                        val token = Any()
                        val acquired = selection.acquire(token, origin)
                        currentOnTrigger(
                            NoteContextMenuData(
                                id = note.guid,
                                note = note,
                                bounds = cardBounds,
                                pressRootX = downRoot.x,
                                isStaticPreview = false,
                                isGalleryCard = true,
                                cardContent = { NoteGalleryThumbnailBox(note = note) },
                            ),
                        )
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        try {
                            val moveSlop = with(density) { 4.dp.toPx() }
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val current = coords?.takeIf { it.isAttached }?.localToScreen(change.position)
                                if (acquired && current != null) {
                                    if (!change.pressed) {
                                        selection.finish(token, current)
                                    } else if ((current - origin).getDistance() > moveSlop || selection.position != null) {
                                        selection.move(token, current)
                                    }
                                }
                                event.changes.forEach { it.consume() }
                                if (!change.pressed) break
                            }
                        } finally {
                            if (acquired) selection.finish(token)
                            currentOnHoldingChange(false)
                        }
                    } else {
                        currentOnHoldingChange(false)
                    }
                }
                },
        ) {
            NoteGalleryThumbnailBox(note = note)
        }
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (displayTitle.isNotEmpty()) {
                Text(
                    text = displayTitle,
                    fontSize = 14.sp,
                    lineHeight = 17.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.content,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                text = formatNoteRowTime(timestamp),
                fontSize = 12.sp,
                color = colors.secondaryContent,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun NoteGalleryThumbnailBox(
    note: NoteItemModel,
) {
    val colors = GlasmioTheme.colors
    val hasAudio = note.attachments.any { it.kind == "audio" } ||
        note.title.equals("Call Recording", ignoreCase = true)
    val rawLines = note.body.lines()
    val cleanTitle = rawLines.firstOrNull().orEmpty().replace("\uFFFC", "").trim()
    val cleanBody = rawLines.drop(1).joinToString("\n").replace("\uFFFC", "").trim()
    val isDefaultEmptyTitle = cleanTitle.isEmpty() || ((cleanTitle == "新备忘录" || cleanTitle == "新建备忘录" || cleanTitle == "New Note") && cleanBody.isEmpty())
    val displayTitle = note.title.replace("\uFFFC", "").trim()
    val cardBg = if (colors.isDark) Color(0xFF1C1C1E) else Color.White
    val cardBorder = if (colors.isDark) Color(0xFF3A3A3C) else Color(0x18000000)
    val thumbBodyColor = if (colors.isDark) Color(0xFFD1D1D6) else Color(0xFF3A3A3C)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.04f)
            .clip(ContinuousRoundedRectangle(13.dp))
            .background(cardBg)
            .border(0.8.dp, cardBorder, ContinuousRoundedRectangle(13.dp))
            .padding(8.dp),
    ) {
            if (note.locked) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SfIcon("lock.fill", null, tint = NotesPalette.Yellow, modifier = Modifier.size(22.dp))
                }
            } else if (hasAudio) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = displayTitle.ifEmpty { "Call Recording" },
                        fontSize = 6.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ContinuousRoundedRectangle(7.dp))
                            .background(if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFEBEBF0))
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Call Recording",
                                fontSize = 4.8.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.content,
                                maxLines = 1,
                            )
                            Text(stringResource(R.string.list_recording), fontSize = 4.2.sp, color = colors.secondaryContent)
                        }
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0A84FF)),
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon("play.fill", null, tint = Color.White, modifier = Modifier.size(7.dp))
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!isDefaultEmptyTitle) {
                        Text(
                            text = displayTitle,
                            fontSize = 6.2.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 7.8.sp,
                            color = colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (cleanBody.isNotEmpty()) {
                        Text(
                            text = cleanBody,
                            fontSize = 5.0.sp,
                            lineHeight = 6.6.sp,
                            color = thumbBodyColor,
                            maxLines = 11,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (note.hasChecklist) {
                        Box(
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(6.5.dp)
                                .border(0.6.dp, colors.secondaryContent, CircleShape),
                        )
                    }
                }
            }
        }
}

/**
 * iOS-style Peek preview + Liquid Glass context menu overlay matching
 * `media_1798740787452_946dd96b.png`: morphs smoothly from the pressed row/gallery card
 * into a tall rounded preview card with a dimmed scroll-blocking scrim and a centered
 * 3-header-action + 3-row menu directly below (tapping the card opens the note).
 */
@Composable
private fun NoteContextMenuOverlay(
    data: NoteContextMenuData,
    anchorState: GlasmioMenuAnchorState,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onPin: () -> Unit,
    onLock: () -> Unit,
    onDuplicate: () -> Unit,
    isTrash: Boolean = false,
    onRestore: (() -> Unit)? = null,
) {
    val colors = GlasmioTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val progress = remember(data.id) { Animatable(if (data.isStaticPreview) 1f else 0f) }
    var closing by remember(data.id) { mutableStateOf(false) }
    var overlayOrigin by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(data.id) {
        if (!data.isStaticPreview) {
            progress.animateTo(1f, NotesMotion.MenuOpenSpring)
        }
    }

    val dismissWithAction: ((() -> Unit)?) -> Unit = { action ->
        if (!closing) {
            closing = true
            scope.launch {
                progress.animateTo(0f, NotesMotion.MenuCloseSpring)
                onDismiss()
                action?.invoke()
            }
        }
    }

    BackHandler(enabled = !closing) { dismissWithAction(null) }

    val note = data.note
    val previewCardBg = if (colors.isDark) Color(0xFF1E1E20) else Color.White
    val previewCardBorder = if (colors.isDark) Color(0xFF3A3A3C) else Color(0x14000000)
    val scrimMaxAlpha = if (colors.isDark) 0.72f else 0.25f

    if (data.isStaticPreview) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimMaxAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissWithAction(null) },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val targetH = minOf(maxHeight * 0.50f, 460.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(targetH)
                        .clip(ContinuousRoundedRectangle(30.dp))
                        .background(previewCardBg)
                        .clickable { dismissWithAction(onOpen) },
                ) {
                    NotePreviewCardContent(note = note)
                }
                GlassSurface(
                    modifier = Modifier.width(248.dp),
                    style = GlassSurfaceStyle.Navigation,
                    shape = ContinuousRoundedRectangle(26.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            PreviewMenuHeaderAction("square.and.arrow.up", stringResource(R.string.action_share), colors.content) { dismissWithAction(onShare) }
                            PreviewMenuHeaderAction("folder.fill", stringResource(R.string.action_move), colors.content) { dismissWithAction(onMove) }
                            PreviewMenuHeaderAction("trash.fill", stringResource(R.string.action_delete), NotesPalette.DestructiveRed) { dismissWithAction(onDelete) }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            thickness = 0.5.dp,
                            color = colors.separator,
                        )
                        PreviewMenuRow("pin", if (note.pinned) stringResource(R.string.list_unpin) else stringResource(R.string.list_pin_note)) { dismissWithAction(onPin) }
                        PreviewMenuRow("lock", if (note.locked) stringResource(R.string.list_unlock_note) else stringResource(R.string.list_lock_note)) { dismissWithAction(onLock) }
                        PreviewMenuRow("doc.on.doc", stringResource(R.string.list_duplicate_note)) { dismissWithAction(onDuplicate) }
                    }
                }
            }
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) overlayOrigin = coords.localToScreen(Offset.Zero)
            },
    ) {
        // Scrim consumes all drag gestures so the list cannot scroll behind the preview,
        // and only dismisses on a short tap (< touchSlop).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    alpha = scrimMaxAlpha * p
                }
                .background(Color.Black)
                .pointerInput(data.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var travel = Offset.Zero
                        var tapped = true
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            travel += change.positionChange()
                            if (travel.getDistance() > viewConfiguration.touchSlop) {
                                tapped = false
                            }
                            event.changes.forEach { it.consume() }
                            if (!change.pressed) break
                        }
                        if (tapped) dismissWithAction(null)
                    }
                },
        )

        val origin = overlayOrigin ?: return@BoxWithConstraints
        val startBounds = data.bounds.translate(-origin.x, -origin.y)
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val safeTopPx = with(density) { (statusTop + 16.dp).toPx() }
        val bottomSafePx = with(density) { (navBottom + 20.dp).toPx() }
        val menuGapPx = with(density) { 16.dp.toPx() }
        val estMenuH = with(density) { 244.dp.toPx() }
        val sideMarginPx = with(density) { 16.dp.toPx() }

        val targetWPx = (maxWidthPx - sideMarginPx * 2f).coerceAtLeast(with(density) { 200.dp.toPx() })
        val availableH = (maxHeightPx - safeTopPx - bottomSafePx - menuGapPx - estMenuH)
            .coerceAtLeast(with(density) { 220.dp.toPx() })
        val targetHPx = minOf(with(density) { 460.dp.toPx() }, maxHeightPx * 0.50f, availableH)
        val totalGroupH = targetHPx + menuGapPx + estMenuH
        val targetLeftPx = (maxWidthPx - targetWPx) * 0.5f
        val targetTopPx = ((maxHeightPx - totalGroupH) * 0.52f).coerceIn(
            safeTopPx,
            (maxHeightPx - bottomSafePx - totalGroupH).coerceAtLeast(safeTopPx),
        )
        val targetBounds = Rect(
            left = targetLeftPx,
            top = targetTopPx,
            right = targetLeftPx + targetWPx,
            bottom = targetTopPx + targetHPx,
        )
        val menuAnchorBounds = Rect(
            left = targetBounds.left,
            top = targetBounds.bottom + menuGapPx,
            right = targetBounds.right,
            bottom = targetBounds.bottom + menuGapPx,
        )

        val p = progress.value.coerceIn(0f, 1.06f)
        val clampedP = p.coerceIn(0f, 1f)
        val curLeftPx = lerp(startBounds.left, targetBounds.left, p)
        val curTopPx = lerp(startBounds.top, targetBounds.top, p)
        val curWPx = lerp(startBounds.width, targetBounds.width, p).coerceAtLeast(1f)
        val curHPx = lerp(startBounds.height, targetBounds.height, p).coerceAtLeast(1f)
        val startCorner = if (data.isGalleryCard) 13f else 16f
        val curCornerDp = lerp(startCorner, 30f, clampedP).dp
        val curShape = ContinuousRoundedRectangle(curCornerDp)

        Box(
            modifier = Modifier
                .offset { IntOffset(curLeftPx.roundToInt(), curTopPx.roundToInt()) }
                .size(
                    width = with(density) { curWPx.toDp() },
                    height = with(density) { curHPx.toDp() },
                )
                .graphicsLayer {
                    shadowElevation = 18.dp.toPx() * clampedP
                    shape = curShape
                    clip = false
                    val shadowTint = Color.Black.copy(alpha = (if (colors.isDark) 0.38f else 0.14f) * clampedP)
                    ambientShadowColor = shadowTint
                    spotShadowColor = shadowTint
                }
                .clip(curShape)
                .background(previewCardBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissWithAction(onOpen) },
                ),
        ) {
            // Crossfade from the original row/gallery thumbnail to the full Peek preview body.
            val sourceAlpha = (1f - clampedP * 2.2f).coerceIn(0f, 1f)
            if (sourceAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = sourceAlpha },
                ) {
                    data.cardContent(this)
                }
            }
            val previewAlpha = ((clampedP - 0.15f) / 0.85f).coerceIn(0f, 1f)
            if (previewAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = previewAlpha },
                ) {
                    NotePreviewCardContent(note = note)
                }
            }
        }

        val shareLabel = stringResource(R.string.action_share)
        val moveLabel = stringResource(R.string.action_move)
        val deleteLabel = stringResource(R.string.action_delete)
        val pinLabel = if (note.pinned) stringResource(R.string.list_unpin) else stringResource(R.string.list_pin_note)
        val lockLabel = if (note.locked) stringResource(R.string.list_unlock_note) else stringResource(R.string.list_lock_note)
        val duplicateLabel = stringResource(R.string.list_duplicate_note)
        val headerActions = remember(data.id, colors.content, shareLabel, moveLabel, deleteLabel) {
            listOf(
                GlasmioCascadingMenuItem(
                    title = shareLabel,
                    systemName = "square.and.arrow.up",
                    dismissOnClick = false,
                    onClick = { dismissWithAction(onShare) },
                ),
                GlasmioCascadingMenuItem(
                    title = moveLabel,
                    systemName = "folder.fill",
                    dismissOnClick = false,
                    onClick = { dismissWithAction(onMove) },
                ),
                GlasmioCascadingMenuItem(
                    title = deleteLabel,
                    systemName = "trash.fill",
                    destructive = true,
                    dismissOnClick = false,
                    onClick = { dismissWithAction(onDelete) },
                ),
            )
        }
        val menuItems = remember(data.id, isTrash, onRestore != null, pinLabel, lockLabel, duplicateLabel) {
            if (isTrash && onRestore != null) {
                listOf(
                    GlasmioCascadingMenuItem(
                        title = "恢复备忘录",
                        systemName = "arrow.uturn.backward",
                        dismissOnClick = false,
                        onClick = { dismissWithAction(onRestore) },
                    ),
                )
            } else {
                listOf(
                    GlasmioCascadingMenuItem(
                        title = pinLabel,
                        systemName = "pin",
                        dismissOnClick = false,
                        onClick = { dismissWithAction(onPin) },
                    ),
                    GlasmioCascadingMenuItem(
                        title = lockLabel,
                        systemName = "lock",
                        dismissOnClick = false,
                        onClick = { dismissWithAction(onLock) },
                    ),
                    GlasmioCascadingMenuItem(
                        title = duplicateLabel,
                        systemName = "doc.on.doc",
                        dismissOnClick = false,
                        onClick = { dismissWithAction(onDuplicate) },
                    ),
                )
            }
        }

        GlasmioMenuDragHost(anchorState) {
            GlasmioCascadingMenu(
                anchorBounds = menuAnchorBounds,
                items = menuItems,
                headerActions = headerActions,
                title = note.title,
                expandedDescription = stringResource(R.string.action_expanded),
                collapsedDescription = stringResource(R.string.action_collapsed),
                onDismiss = { dismissWithAction(null) },
                menuAnchorState = anchorState,
                useAccentIcons = false,
                centerHorizontally = true,
                expandFromAnchor = Alignment.CenterHorizontally,
                morphFromAnchor = false,
                onMenuBoundsChanged = { data.menuBounds = it },
            )
        }
    }
}

@Composable
private fun NotePreviewCardContent(note: NoteItemModel) {
    val colors = GlasmioTheme.colors
    val bodyColor = if (colors.isDark) Color(0xFFDCDCE0) else colors.content.copy(alpha = 0.92f)
    val hasAudio = note.attachments.any { it.kind == "audio" } ||
        note.title.equals("Call Recording", ignoreCase = true)
    val rawText = note.body.ifEmpty { note.title }.replace("\uFFFC", "").trimEnd()
    val hasExplicitTitleStyle = note.spans.any { it.style == 0 && it.start == 0 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        if (note.locked) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SfIcon("lock.fill", null, tint = NotesPalette.Yellow, modifier = Modifier.size(36.dp))
                    Text(
                        text = note.title.replace("\uFFFC", "").ifBlank { stringResource(R.string.folder_notes) },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.content,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(stringResource(R.string.list_note_is_locked), fontSize = 14.sp, color = colors.secondaryContent)
                }
            }
        } else if (hasAudio) {
            val title = note.title.replace("\uFFFC", "").ifBlank { "Call Recording" }
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ContinuousRoundedRectangle(14.dp))
                    .background(if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFEBEBF0))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Call Recording",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.content,
                    )
                    Text(stringResource(R.string.list_recording), fontSize = 13.sp, color = colors.secondaryContent)
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0A84FF)),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("play.fill", null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        } else if (hasExplicitTitleStyle) {
            val firstLine = rawText.lines().firstOrNull().orEmpty()
            val restLines = rawText.lines().drop(1).joinToString("\n").trimStart('\n')
            if (firstLine.isNotEmpty()) {
                Text(
                    text = firstLine,
                    fontSize = 24.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (restLines.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = restLines,
                    fontSize = 16.sp,
                    lineHeight = 22.5.sp,
                    color = bodyColor,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (note.hasChecklist) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .border(1.5.dp, colors.secondaryContent, CircleShape),
                )
            }
        } else {
            Text(
                text = rawText,
                fontSize = 16.sp,
                lineHeight = 22.5.sp,
                color = bodyColor,
                overflow = TextOverflow.Ellipsis,
            )
            if (note.hasChecklist) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .border(1.5.dp, colors.secondaryContent, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun PreviewMenuHeaderAction(
    icon: String,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(ContinuousRoundedRectangle(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SfIcon(icon, label, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 12.sp, color = tint, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PreviewMenuRow(
    icon: String,
    label: String,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon(icon, null, tint = colors.content, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 16.sp, color = colors.content)
    }
}

// --- Compose Previews for 1:1 screenshot verification against references/03-备忘录列表/ ---

@Composable
private fun PreviewNoteListShell(
    viewMode: NoteViewMode = NoteViewMode.LIST,
    moreMenu: Boolean = false,
    longPressNote: NoteItemModel? = null,
    darkTheme: Boolean = false,
) {
    val icloudFolder = SampleNotesFixtures.folders[1]
    val icloudNotes = SampleNotesFixtures.notes.filter { it.folderGuid == icloudFolder.guid }
    NotesTheme(darkTheme = darkTheme) {
        GlasmioIconProvider(resolver = NotesIconResolver) {
            NotesListScreen(
                folder = icloudFolder,
                notes = icloudNotes,
                displayPrefs = FolderDisplayPrefs(viewMode = viewMode),
                onBack = {},
                onOpenNote = {},
                onComposeNote = {},
                onUpdatePrefs = {},
                onPinNote = {},
                onLockNote = {},
                onDuplicateNote = {},
                onMoveNote = {},
                onDeleteNote = {},
                onShareNote = {},
                initialMoreMenuOpen = moreMenu,
                initialLongPressNote = longPressNote,
            )
        }
    }
}

@Preview(name = "01-列表视图", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewNotesList() = PreviewNoteListShell()

@Preview(name = "02-长按预览与菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewNotesLongPress() = PreviewNoteListShell(longPressNote = SampleNotesFixtures.notes.first())

@Preview(name = "02b-长按预览-深色", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewNotesLongPressDark() = PreviewNoteListShell(
    viewMode = NoteViewMode.GALLERY,
    longPressNote = NoteItemModel(
        guid = "preview-peek-dark",
        folderGuid = SampleNotesFixtures.folders[1].guid,
        title = "Here are the items from the list:",
        body = "Here are the items from the list:\nCSA visual lab\nModern Canvas\n夏噪\n答题器\nBadminton\nCHShub\n校园信息聚合平台，食堂菜单，社团信息，资讯，平台接入多款工具，包括成绩计算和Honor roll 的自动排版工具，丰富了 community 的资源\nTED\n在 Keen minds 研究性学习中，获二等奖两次。授权申请（我主动提出的）并组织于 2027 年 6 月举办的 TEDx 活动（尚未审批但是也能说哈哈哈）\nMBTI\nBilibili",
        modifiedAt = System.currentTimeMillis() / 1000L,
    ),
    darkTheme = true,
)

@Preview(name = "03-更多菜单-排序方式", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewNotesMoreMenu() = PreviewNoteListShell(moreMenu = true)

@Preview(name = "04-画廊视图", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewNotesGallery() = PreviewNoteListShell(viewMode = NoteViewMode.GALLERY)

@Preview(name = "批量选择模式", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewNotesBatchSelect() {
    val icloudFolder = SampleNotesFixtures.folders[1]
    val icloudNotes = SampleNotesFixtures.notes.filter { it.folderGuid == icloudFolder.guid }
    NotesTheme(darkTheme = false) {
        GlasmioIconProvider(resolver = NotesIconResolver) {
            NotesListScreen(
                folder = icloudFolder,
                notes = icloudNotes,
                displayPrefs = FolderDisplayPrefs(),
                onBack = {},
                onOpenNote = {},
                onComposeNote = {},
                onUpdatePrefs = {},
                onPinNote = {},
                onLockNote = {},
                onDuplicateNote = {},
                onMoveNote = {},
                onDeleteNote = {},
                onShareNote = {},
                initialSelectionMode = true,
            )
        }
    }
}
