package com.todo.app

import androidx.compose.foundation.relocation.bringIntoViewRequester

// Replaced native DatePickerDialog with inline ReminderCalendarGrid
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.expandVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassDimensions
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderCollapseState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge
import io.github.neoruaa.glasmio.ui.*
import java.text.DateFormat
import java.util.Calendar
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import sh.calvin.reorderable.ReorderableColumn

@Composable internal fun sheetScrollBlurProgress(state: ScrollState): Float {
    val distance = with(androidx.compose.ui.platform.LocalDensity.current) { 32.dp.toPx().coerceAtLeast(1f) }
    return (state.value / distance).coerceIn(0f, 1f)
}

@Composable internal fun DiscardChangesNavigation(
    hasChanges: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    label: String? = null,
) {
    val colors = LocalGlassColors.current
    val anchor = rememberGlasmioMenuAnchorState()
    val requestClose = { if (hasChanges) onExpandedChange(true) else onClose() }
    Box {
        val buttonModifier = Modifier.glasmioMenuAnchor(anchor, onOpenMenu = requestClose)
        if (label == null) {
            GlasmioSheetToolbarButton(onClick = requestClose, modifier = buttonModifier) {
                SfIcon("xmark", stringResource(R.string.action_cancel))
            }
        } else {
            GlasmioSheetButton(onClick = requestClose, modifier = buttonModifier) {
                Text(label, color = colors.content)
            }
        }
        GlasmioMenu(
            expanded = expanded, onExpandedChange = onExpandedChange,
            itemCount = 2, menuWidth = 248.dp, heightOverride = 114.dp,
            menuAnchorState = anchor, externalAnchorBounds = anchor.bounds,
            morphFromAnchor = true, expandFromAnchor = Alignment.Start, anchor = {},
        ) { _, close ->
            Text(stringResource(R.string.discard_reminder_title), color = colors.content,
                fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp))
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).height(42.dp)
                .swipeActionSurface(if (colors.isDark) Color(0xFF636366).copy(alpha = 0.65f) else Color(0xFFE5E5EA).copy(alpha = 0.85f), CircleShape)
                .clickable { close(); onClose() }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.action_discard_changes), color = Color(0xFFFF3B30), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable internal fun ListEditorSheet(title: String, onCancel: () -> Unit, onSave: () -> Unit,
    canSave: Boolean = true, hasChanges: Boolean = false, confirmDiscardAlways: Boolean = false,
    scrollState: ScrollState? = null, intervalToolbar: Boolean = false,
    content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalGlassColors.current
    val defaultScrollState = rememberScrollState()
    val activeScrollState = scrollState ?: defaultScrollState
    val editorBlurProgress = sheetScrollBlurProgress(activeScrollState)
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var discardMenuExpanded by remember { mutableStateOf(false) }
    var discarding by remember { mutableStateOf(false) }
    LaunchedEffect(hasChanges) { if (!hasChanges) discarding = false }
    val xmarkMenuAnchor = rememberGlasmioMenuAnchorState()
    GlasmioBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        title = title,
        showGrabber = false,
        topBarBlurProgress = editorBlurProgress,
        onDismissAttempt = if ((hasChanges || confirmDiscardAlways) && !discarding) ({ if (!discardMenuExpanded) discardMenuExpanded = true }) else null,
        topBar = {
            GlasmioSheetTopToolbar(title = title, navigation = {
                Box {
                    GlasmioSheetToolbarButton(
                        onClick = { if (hasChanges || confirmDiscardAlways) discardMenuExpanded = true else scope.launch { sheetState.hide() } },
                        modifier = Modifier.glasmioMenuAnchor(
                            xmarkMenuAnchor,
                            onOpenMenu = { if (hasChanges || confirmDiscardAlways) discardMenuExpanded = true else scope.launch { sheetState.hide() } },
                        ),
                    ) { SfIcon("xmark", stringResource(R.string.action_cancel)) }
                    GlasmioMenu(
                        expanded = discardMenuExpanded,
                        onExpandedChange = { discardMenuExpanded = it },
                        itemCount = 2,
                        menuWidth = 248.dp,
                        heightOverride = 114.dp,
                        menuAnchorState = xmarkMenuAnchor,
                        externalAnchorBounds = xmarkMenuAnchor.bounds,
                        morphFromAnchor = true,
                        expandFromAnchor = Alignment.Start,
                        anchor = {},
                    ) { _, close ->
                        Text(
                            text = stringResource(R.string.discard_reminder_title),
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
                                    discarding = true
                                    close()
                                    scope.launch {
                                        androidx.compose.runtime.withFrameNanos { }
                                        sheetState.hide()
                                    }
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
            }, actions = {
                if (intervalToolbar) {
                    ConfirmationIconButton(onClick = onSave, enabled = canSave) {
                        ReminderCheckmarkIcon(tint = Color.White, size = 18.dp)
                    }
                } else ConfirmationIconButton(onClick = onSave, enabled = canSave) {
                    SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White)
                }
            })
        },
    ) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(activeScrollState)
            .padding(top = LocalGlasmioSheetContentPadding.current.calculateTopPadding() + 16.dp)
            .padding(horizontal = 20.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable internal fun ListAction(label: String, onClick: () -> Unit, destructive: Boolean = false) {
    val c = LocalGlassColors.current
    Text(label, color = if (destructive) Color(0xFFFF453A) else c.accent, fontSize = 17.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(14.dp))
}

@Composable internal fun ReminderCircle(checked: Boolean, accent: Color, secondary: Color,
    modifier: Modifier = Modifier, dotted: Boolean = false) {
    val fill by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
        label = "completion",
    )
    val ringColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (checked) accent else secondary.copy(alpha = 0.65f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
        label = "completionRing",
    )
    val calPx = LocalReminderPixel.current
    val calU = cellPx(2.dp)
    Canvas(modifier.size(26.dp)) {
        if (calPx != null) {
            drawPixelCheckBox(ringColor, accent, fill.coerceIn(0f, 1.3f), calU, dotted)
            return@Canvas
        }
        val radius = 9.dp.toPx()
        drawCircle(ringColor, radius,
            style = Stroke(1.5.dp.toPx(), pathEffect = if (dotted) PathEffect.dashPathEffect(floatArrayOf(1.5.dp.toPx(), 2.dp.toPx())) else null))
        if (fill > 0.01f) drawCircle(accent, (radius - 3.dp.toPx()) * fill.coerceAtLeast(0f))
    }
}

@Composable internal fun SelectableReminderCircle(
    selecting: Boolean,
    selected: Boolean,
    checked: Boolean,
    accent: Color,
    secondary: Color,
    modifier: Modifier = Modifier,
) {
    val selectProgress by animateFloatAsState(
        targetValue = if (selecting && selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
        label = "selectCircleMorph",
    )
    val completionFill by animateFloatAsState(
        targetValue = if (!selecting && checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
        label = "completion",
    )
    val selectBlue = Color(0xFFD07252)
    val calPx = LocalReminderPixel.current
    val calU = cellPx(2.dp)
    Box(modifier.size(26.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val radius = 9.dp.toPx()
            val baseColor = if (!selecting && checked) accent else secondary.copy(alpha = 0.65f)
            val ringColor = androidx.compose.ui.graphics.lerp(baseColor, selectBlue, selectProgress)
            if (calPx != null) {
                if (selectProgress > 0.5f) drawPixelCheckBox(selectBlue, selectBlue, 1.4f, calU)
                else drawPixelCheckBox(ringColor, accent, completionFill, calU)
                return@Canvas
            }
            drawCircle(ringColor, radius, style = Stroke(1.5.dp.toPx()))
            if (completionFill > 0f && selectProgress < 1f) {
                drawCircle(accent.copy(alpha = 1f - selectProgress), (radius - 3.dp.toPx()) * completionFill)
            }
            if (selectProgress > 0f) {
                drawCircle(selectBlue.copy(alpha = selectProgress), radius * (0.3f + 0.7f * selectProgress))
            }
        }
        if (selectProgress > 0.01f) {
            SfIcon(
                "checkmark",
                null,
                tint = Color.White,
                modifier = Modifier
                    .size(12.dp)
                    .graphicsLayer {
                        val s = 0.4f + 0.6f * selectProgress
                        scaleX = s
                        scaleY = s
                        alpha = selectProgress
                    },
            )
        }
    }
}

internal class ReminderSelection {
    var active by mutableStateOf(false)
    var selected by mutableStateOf<Set<String>>(emptySet())
    var selectedSubtasks by mutableStateOf<Set<String>>(emptySet())
    var editingSectionId by mutableStateOf<String?>(null)
    /** Ids a "Select All" would pick on the page currently showing; set by that page. */
    var allIds: Set<String> = emptySet()
    fun toggleAll() {
        selected = if (allIds.isNotEmpty() && selected.containsAll(allIds)) emptySet() else allIds
        if (selected.isEmpty()) selectedSubtasks = emptySet()
    }
    fun finish() {
        active = false
        selected = emptySet()
        selectedSubtasks = emptySet()
    }
}

@Composable internal fun UserListContent(
    list: UserList, allLists: List<UserList>, onChange: (UserList) -> Unit,
    onMove: (Set<String>, String) -> Unit, onInfo: () -> Unit, onDelete: () -> Unit,
    menuOpen: Boolean, menuAnchor: GlasmioMenuAnchorState, onCloseMenu: () -> Unit,
    addRequest: Int, searchRequest: Int, onTemplate: (ListTemplate) -> Unit,
    selection: ReminderSelection = remember(list.id) { ReminderSelection() },
    templateMenuOpen: Boolean = false,
    templateMenuAnchor: GlasmioMenuAnchorState? = null,
    onCloseTemplateMenu: () -> Unit = {},
    onEditTemplate: () -> Unit = {},
    onShareTemplate: () -> Unit = {},
    onUpdateTemplateLink: () -> Unit = {},
    onSendTemplateLink: () -> Unit = {},
    onStopSharingTemplate: ((Boolean) -> Unit) -> Unit = {},
    onNewListFromTemplate: () -> Unit = {},
    onDeleteTemplate: () -> Unit = {},
    sourceTemplate: ListTemplate? = null,
    onRequestReminderEditor: ((ListReminder?, String?, Boolean) -> Unit)? = null,
    inlineDoneRequest: Int = 0,
    onInlineEditingChange: (Boolean) -> Unit = {},
    onMoveToRecentlyDeleted: (List<Pair<String?, ListReminder>>) -> Unit = {},
    groupMode: Boolean = false,
    groupShowCompleted: Boolean? = null,
    showEmptyState: Boolean = true,
    showBottomSpacer: Boolean = true,
) {
    val effectiveShowCompleted = groupShowCompleted ?: list.showCompleted
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val onReminderScheduled = LocalReminderScheduled.current
    // iOS Reminders uses a muted system fill for selected rows, not the bright
    // tinted glass that resulted from layering white over the backdrop.
    val selectedRowColor = if (colors.isDark) Color(0xFF353535) else Color(0xFFC7C7CC)
    var sheet by remember(list.id) { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<ListReminder?>(null) }
    var newSectionId by remember { mutableStateOf<String?>(null) }
    var selected by selection::selected
    var selecting by selection::active
    // Drives the enter motion of the leading check icon and trailing drag handle
    // when Select Reminders is opened from the list options menu.
    val selectionEntry by animateFloatAsState(
        targetValue = if (selecting) 1f else 0f,
        animationSpec = tween(280),
        label = "selectionEntry",
    )
    val showSelectionChrome = selecting || selectionEntry > 0.01f
    var search by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var clearStep by remember { mutableIntStateOf(0) }
    val clearAnchor = rememberGlasmioMenuAnchorState()
    val completionScope = rememberCoroutineScope()
    var pendingCompletion by remember(list.id) { mutableStateOf<Set<String>>(emptySet()) }
    val completionJobs = remember(list.id) { mutableMapOf<String, kotlinx.coroutines.Job>() }
    // Rows that were just uncompleted carry a one-shot starting offset so the
    // new active-list instance can animate from its old completed position.
    var uncompleteFrom by remember(list.id) { mutableStateOf<Map<String, Offset>>(emptyMap()) }
    val latestList by rememberUpdatedState(list)
    var inlineEditingActiveLocal by remember(list.id) { mutableStateOf(false) }
    val groceryRepo = remember(context) { SqliteGroceryLexiconRepository.getInstance(context) }
    val groceryCoordinator = remember(groceryRepo) { GroceryListCoordinator(groceryRepo) }
    val isZh = context.resources.configuration.locales[0].language == "zh"
    var pendingMoveSuggestion by remember(list.id) { mutableStateOf<GroceryMoveSuggestion?>(null) }
    val rawOnChange by rememberUpdatedState(onChange)
    val latestOnChange: (UserList) -> Unit = remember(groceryCoordinator) {
        { updated ->
            rawOnChange(groceryCoordinator.reconcileManualMoves(latestList, updated))
        }
    }
    val reminderDrag = LocalReminderListDrag.current
    val reminderRowBounds = LocalReminderRowBounds.current
    val reminderDragLock = LocalListSwipeDragging.current
    val reminderHaptics = LocalHapticFeedback.current
    var draftSections by remember { mutableStateOf(list.sections) }
    var editingSection by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var due by remember { mutableStateOf<Long?>(null) }
    var priority by remember { mutableIntStateOf(0) }
    var sectionId by remember { mutableStateOf<String?>(null) }
    var includeCompleted by remember { mutableStateOf(false) }
    var activeInlineId by remember(list.id) { mutableStateOf<String?>(null) }
    var pendingDeleteReminder by remember(list.id) { mutableStateOf<ListReminder?>(null) }
    var exitingDeleteIds by remember(list.id) { mutableStateOf<Set<String>>(emptySet()) }
    var inlineImageTargetId by remember(list.id) { mutableStateOf<String?>(null) }
    val inlineCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        val targetId = inlineImageTargetId
        if (bitmap != null && targetId != null) {
            val savedPath = saveCapturedBitmapToAppStorage(context, bitmap)
            if (savedPath != null) {
                val current = latestList
                val updated = current.reminders.map { rem ->
                    if (rem.id == targetId) rem.copy(imageUris = (rem.imageUris + savedPath).distinct()) else rem
                }
                latestOnChange(current.copy(reminders = updated, count = updated.count { !it.completed }))
            }
        }
        inlineImageTargetId = null
    }
    val inlinePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        val targetId = inlineImageTargetId
        if (uris.isNotEmpty() && targetId != null) {
            val saved = uris.mapNotNull { copyImageToAppStorage(context, it) }
            if (saved.isNotEmpty()) {
                val current = latestList
                val updated = current.reminders.map { rem ->
                    if (rem.id == targetId) rem.copy(imageUris = (rem.imageUris + saved).distinct()) else rem
                }
                latestOnChange(current.copy(reminders = updated, count = updated.count { !it.completed }))
            }
        }
        inlineImageTargetId = null
    }

    fun updateReminders(items: List<ListReminder>) = latestOnChange(latestList.copy(reminders = items, count = items.count { !it.completed }))
    fun edit(r: ListReminder?, section: String? = null, openDetails: Boolean = false) {
        if (onRequestReminderEditor != null) {
            onRequestReminderEditor(r, section, openDetails)
            return
        }
        editing = r; title = r?.title.orEmpty(); notes = r?.notes.orEmpty(); due = r?.dueAt
        priority = r?.priority ?: 0; sectionId = r?.sectionId ?: section; sheet = "reminder"
    }

    LaunchedEffect(searchRequest) { if (searchRequest > 0) search = !search }
    BackHandler(selecting || search) { selecting = false; selected = emptySet(); search = false; query = "" }
    val completed = list.reminders.count { it.completed }
    // Completed rows stay in the composition so the Show/Hide Completed action can
    // animate them in and out instead of making them pop instantly.
    val visible = remember(list, query) {
        val sectionIds = list.sections.mapTo(HashSet()) { it.id }
        sortedReminders(list).filter { query.isBlank() || it.title.contains(query, true) || it.notes.contains(query, true) || webLinksMatchQuery(it, query) }
            // Data synced from elsewhere can reference a missing section; show those rows under Others.
            .map { if (it.sectionId != null && it.sectionId !in sectionIds) it.copy(sectionId = null) else it }
    }
    if (!groupMode) {
        SideEffect {
            selection.allIds = visible.filter { effectiveShowCompleted || !it.completed }.map { it.id }.toSet()
        }
    }
    val allAvailableTags = remember(allLists.toList()) {
        allLists.filterNot { it.isGroup }.flatMap { it.reminders }.flatMap { it.tags }.distinct()
    }
    if (menuOpen && !groupMode) {
        val menuItems = listOf(
                GlasmioCascadingMenuItem(androidx.compose.ui.res.stringResource(if (list.columns) R.string.copy_user_list_content_view_as_list else R.string.copy_user_list_content_view_as_columns),
                    icon = { MenuColumnsIcon(colors.content) }, onClick = { onChange(list.copy(columns = !list.columns)) }),
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_show_list_info),
                    icon = { MenuInfoIcon(colors.content) }, separatorBefore = true, onClick = onInfo),
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_select_reminders),
                    icon = { MenuCheckCircleIcon(colors.content) }, onClick = { selecting = true }),
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_manage_sections),
                    icon = { MenuListIcon(colors.content) }, children = listOf(
                    GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_new_section), onClick = { editingSection = null; title = ""; sheet = "section"; onCloseMenu() }),
                    GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_edit_sections), onClick = { draftSections = list.sections; sheet = "sections"; onCloseMenu() }),
                )),
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_sort_by),
                    icon = { MenuSortIcon(colors.content) }, subtitle = when(list.sort) {
                    "due" -> stringResource(R.string.copy_user_list_content_due_date); "created" -> stringResource(R.string.copy_user_list_content_creation_date)
                    "priority" -> stringResource(R.string.copy_user_list_content_priority); "title" -> stringResource(R.string.copy_user_list_content_title); else -> stringResource(R.string.copy_user_list_content_manual)
                }, children = reminderSortMenuItems(list.sort,
                    onSort = { onChange(list.copy(sort = it)) },
                    onReverse = { onChange(list.copy(ascending = !list.ascending)) })),
                GlasmioCascadingMenuItem(androidx.compose.ui.res.stringResource(if (list.showCompleted) R.string.copy_user_list_content_hide_completed else R.string.copy_user_list_content_show_completed),
                    icon = { MenuEyeIcon(colors.content) }, onClick = { onChange(list.copy(showCompleted = !list.showCompleted)) }),
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_save_as_template),
                    icon = { MenuTemplateIcon(colors.content) }, onClick = { title = list.name; includeCompleted = false; sheet = "template" }),
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_print),
                    icon = { MenuPrintIcon(colors.content) }, onClick = { onCloseMenu(); printUserList(context, list) }),
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_delete_list),
                    icon = { MenuTrashIcon(colors.destructive) }, destructive = true, onClick = onDelete),
            )
        GlasmioCascadingMenu(anchorBounds = menuAnchor.bounds, items = menuItems,
            title = stringResource(R.string.copy_user_list_content_list_options), expandedDescription = "", collapsedDescription = "",
            onDismiss = onCloseMenu, menuAnchorState = menuAnchor, useAccentIcons = false)
    }
    if (templateMenuOpen && templateMenuAnchor != null) {
        remember(context) { SharedTemplateStore.initialize(context) }
        var stopSharingStatus by remember { mutableStateOf("idle") }
        val templateMenuScope = rememberCoroutineScope()
        val tplShareState = list.templateId?.let { SharedTemplateStore.states[it] }
        val isTemplateShared = tplShareState?.isShared == true
        val canUpdateTemplateLink = isTemplateShared && sourceTemplate != null && tplShareState != null &&
            BackupCodec.templateDigest(sourceTemplate) != tplShareState.lastSyncedDigest
        val shareOrManageItem = if (!isTemplateShared) {
            GlasmioCascadingMenuItem(
                stringResource(R.string.copy_user_list_content_share_template),
                icon = { SfIcon("square.and.arrow.up", null, tint = colors.content) },
                onClick = onShareTemplate,
            )
        } else {
            GlasmioCascadingMenuItem(
                stringResource(R.string.copy_user_list_content_manage_link),
                icon = { SfIcon("link", null, tint = colors.content) },
                children = listOf(
                    GlasmioCascadingMenuItem(
                        stringResource(R.string.copy_user_list_content_update_link),
                        icon = { SfIcon("arrow.triangle.2.circlepath", null, tint = if (canUpdateTemplateLink) colors.content else colors.secondaryContent.copy(alpha = 0.45f)) },
                        onClick = { if (canUpdateTemplateLink) onUpdateTemplateLink() },
                    ),
                    GlasmioCascadingMenuItem(
                        stringResource(R.string.copy_user_list_content_send_link),
                        icon = { SfIcon("square.and.arrow.up", null, tint = colors.content) },
                        onClick = onSendTemplateLink,
                    ),
                    GlasmioCascadingMenuItem(
                        stringResource(R.string.copy_user_list_content_stop_sharing),
                        icon = {
                            val status = stopSharingStatus
                            androidx.compose.animation.AnimatedContent(
                                targetState = status,
                                transitionSpec = {
                                    (androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.6f))
                                        .togetherWith(androidx.compose.animation.fadeOut())
                                },
                                label = "stopSharingIcon",
                            ) { state ->
                                when (state) {
                                    "loading" -> androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.destructive,
                                    )
                                    "success" -> SfIcon("checkmark.circle.fill", null, tint = Color(0xFF34C759))
                                    else -> SfIcon("xmark.circle", null, tint = colors.destructive)
                                }
                            }
                        },
                        destructive = true,
                        dismissOnClick = false,
                        onClick = {
                            if (stopSharingStatus == "idle") {
                                stopSharingStatus = "loading"
                                onStopSharingTemplate { success ->
                                    if (success) {
                                        stopSharingStatus = "success"
                                        templateMenuScope.launch {
                                            kotlinx.coroutines.delay(600L)
                                            onCloseTemplateMenu()
                                        }
                                    } else {
                                        stopSharingStatus = "idle"
                                    }
                                }
                            }
                        },
                    ),
                ),
            )
        }
        GlasmioCascadingMenu(
            anchorBounds = templateMenuAnchor.bounds,
            items = listOf(
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_edit_template),
                    icon = { MenuTemplateIcon(colors.content) }, onClick = onEditTemplate),
                shareOrManageItem,
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_new_list_from_template),
                    icon = { MenuListIcon(colors.content) }, onClick = onNewListFromTemplate),
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_delete_template),
                    icon = { MenuTrashIcon(colors.destructive) }, destructive = true,
                    separatorBefore = true, onClick = onDeleteTemplate),
            ),
            title = stringResource(R.string.copy_user_list_content_template), expandedDescription = "", collapsedDescription = "",
            onDismiss = onCloseTemplateMenu, menuAnchorState = templateMenuAnchor, useAccentIcons = false,
        )
    }
    if (false) {
        var queryValue by remember(list.id) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(query)) }
        GlasmioBottomSearchBar(
            visible = search,
            query = queryValue,
            onQueryChange = {
                queryValue = it
                query = it.text
            },
            onDismiss = {
                queryValue = androidx.compose.ui.text.input.TextFieldValue()
                query = ""
            },
        )
    }
    val dragOthersTitle = stringResource(R.string.copy_user_list_content_others)
    // Memoized so scroll/drag recompositions reuse one entries list instead of rebuilding it from every reminder.
    val listDragEntries = remember(visible, list.sections, list.othersCollapsed, pendingCompletion, dragOthersTitle) {
        buildList {
                    (list.sections + listOf<ListSection?>(null)).forEach { sec ->
                        val secCollapsed = sec?.collapsed ?: list.othersCollapsed
                        if (sec != null) {
                            add(ReminderDragEntry.SectionHeader("section:${sec.id}", sec.id, sec.title, collapsed = secCollapsed))
                        } else if (list.sections.isNotEmpty()) {
                            add(ReminderDragEntry.SectionHeader("section:__others__", null, dragOthersTitle, collapsed = secCollapsed))
                        }
                        if (!secCollapsed) {
                            visible.filter { it.sectionId == sec?.id && (!it.completed || it.id in pendingCompletion) }.forEach { rem ->
                                add(ReminderDragEntry.MainTask(rem.id, rem, sec?.id))
                                rem.subtasks.forEach { sub ->
                                    add(ReminderDragEntry.SubTask("${rem.id}:${sub.id}", sub, rem.id, sec?.id))
                                }
                            }
                        }
                    }
                }
    }
    SideEffect {
        if (reminderDrag != null && !groupMode) {
            if (!list.columns && !selecting && activeInlineId == null) {
                val isSearch = query.isNotEmpty()
                val built = listDragEntries
                reminderDrag.list = list
                reminderDrag.aggregateId = null
                reminderDrag.sourceOnlyMode = isSearch
                reminderDrag.canNestInCurrentView = !isSearch
                reminderDrag.onCommitAggregateMove = null
                reminderDrag.entries = built
                reminderDrag.onCommitList = latestOnChange
                reminderDrag.onCreatedTopSection = { newSecId -> selection.editingSectionId = newSecId }
            } else {
                reminderDrag.entries = emptyList()
                reminderDrag.sourceOnlyMode = false
                reminderDrag.onCreatedTopSection = null
            }
        }
    }
    @Composable fun sectionContent(section: ListSection?) {
        val sectionKey: String? = section?.id
        var pendingInserted by remember(sectionKey) { mutableStateOf<ListReminder?>(null) }
        var insertionAfterId by remember(sectionKey) { mutableStateOf<String?>(null) }
        val items = visible.filter { it.sectionId == sectionKey && (!it.completed || it.id in pendingCompletion) }.toMutableList().apply {
            pendingInserted?.let { draft ->
                val position = indexOfFirst { it.id == insertionAfterId }.let { if (it < 0) size else it + 1 }
                add(position, draft)
            }
        }
        val completedItems = visible.filter { it.sectionId == sectionKey && it.completed && it.id !in pendingCompletion }
        var sectionEnd by remember(sectionKey) { mutableStateOf<Offset?>(null) }
        var activeStart by remember(sectionKey) { mutableStateOf<Offset?>(null) }
        val rowLayouts = remember(sectionKey) { mutableStateMapOf<String, Rect>() }
        var inlineEditing by remember(sectionKey) { mutableStateOf(false) }
        var activeSwipeId by remember(sectionKey) { mutableStateOf<String?>(null) }
        LaunchedEffect(addRequest) { if (addRequest > 0 && sectionKey == null) { activeInlineId = null; inlineEditing = true } }
        var inlineExiting by remember(sectionKey) { mutableStateOf(false) }
        var inlineTitle by remember(sectionKey) { mutableStateOf("") }
        var inlineNotes by remember(sectionKey) { mutableStateOf("") }
        var inlineFlagged by remember(sectionKey) { mutableStateOf(false) }
        var inlineDateEnabled by remember(sectionKey) { mutableStateOf(false) }
        var inlineDate by remember(sectionKey) { mutableStateOf(java.time.LocalDate.now()) }
        var inlineTimeEnabled by remember(sectionKey) { mutableStateOf(false) }
        var inlineTime by remember(sectionKey) { mutableStateOf(java.time.LocalTime.of(9, 0)) }
        var inlineUrgent by remember(sectionKey) { mutableStateOf(false) }
        var inlineRepeatPreset by remember(sectionKey) { mutableStateOf<RepeatPreset?>(null) }
        var inlineTags by remember(sectionKey) { mutableStateOf<List<String>>(emptyList()) }
        var inlineLocationEnabled by remember(sectionKey) { mutableStateOf(false) }
        var inlineLocationName by remember(sectionKey) { mutableStateOf("") }
        var inlineHasFocus by remember(sectionKey) { mutableStateOf(false) }
        val inlineFocus = remember(sectionKey) { FocusRequester() }
        val focusManager = LocalFocusManager.current
        val density = LocalDensity.current
        val imeInsets = WindowInsets.ime
        @OptIn(ExperimentalLayoutApi::class)
        val imeTargetInsets = WindowInsets.imeAnimationTarget
        val isImeVisible by remember(imeInsets, imeTargetInsets, density) {
            derivedStateOf {
                imeInsets.getBottom(density) > 0 && imeTargetInsets.getBottom(density) > 0
            }
        }
        var imeHideCollapseRequest by remember(sectionKey) { mutableStateOf(0) }
        var quickMenuOpenCount by remember(sectionKey) { mutableStateOf(0) }
        var wasImeVisible by remember { mutableStateOf(false) }
        fun buildInlineDraftReminder(): ListReminder? {
            val value = inlineTitle.trim()
            if (value.isEmpty()) return null
            val zone = java.time.ZoneId.systemDefault()
            val effectiveTime = if (inlineTimeEnabled) inlineTime else java.time.LocalTime.of(23, 59)
            val dueMillis = if (inlineDateEnabled) {
                java.time.ZonedDateTime.of(inlineDate, effectiveTime, zone)
                    .toInstant().toEpochMilli()
            } else null
            return ListReminder(
                title = value,
                notes = inlineNotes.trim(),
                sectionId = sectionKey,
                flagged = inlineFlagged,
                dateEnabled = inlineDateEnabled,
                timeEnabled = inlineTimeEnabled,
                dueAt = dueMillis,
                timeZoneId = if (inlineDateEnabled && inlineTimeEnabled) zone.id else null,
                urgent = inlineTimeEnabled && inlineUrgent,
                repeatRule = inlineRepeatPreset?.let { ReminderRepeatRule(preset = it) },
                tags = inlineTags,
                locationEnabled = inlineLocationEnabled,
                locationPreset = if (inlineLocationEnabled) quickLocationPreset(inlineLocationName) else ReminderLocationPreset.None,
                locationName = if (inlineLocationEnabled) inlineLocationName.ifBlank { locationDefaultTitle(ReminderLocationPreset.Current, context.resources.configuration.locales[0].language == "zh") } else "",
            )
        }
        fun saveInline(clearState: Boolean = true): ListReminder? {
            val created = buildInlineDraftReminder()
            if (clearState) {
                inlineTitle = ""
                inlineNotes = ""
                inlineFlagged = false
                inlineDateEnabled = false
                inlineTimeEnabled = false
                inlineUrgent = false
                inlineRepeatPreset = null
                inlineTags = emptyList()
                inlineLocationEnabled = false
                inlineLocationName = ""
                inlineEditing = false
            }
            if (created != null) {
                val current = latestList
                val outcome = groceryCoordinator.addReminder(
                    list = current,
                    reminder = created,
                    explicitSectionId = sectionKey,
                    isZh = isZh,
                )
                latestOnChange(outcome.updatedList)
                if (outcome.moveSuggestion != null) {
                    pendingMoveSuggestion = outcome.moveSuggestion
                }
                if (outcome.savedReminder.dateEnabled && outcome.savedReminder.dueAt != null) {
                    if (ReminderAlarmScheduler.scheduleReminder(context, outcome.savedReminder, current.id)) {
                        onReminderScheduled(outcome.savedReminder, null)
                    }
                }
            }
            return created
        }
        fun addNextInlineReminder() {
            if (inlineTitle.isBlank() || inlineExiting) return
            if (saveInline(clearState = false) != null) {
                inlineTitle = ""
                inlineNotes = ""
                inlineFlagged = false
                inlineDateEnabled = false
                inlineTimeEnabled = false
                inlineUrgent = false
                inlineRepeatPreset = null
                inlineTags = emptyList()
                inlineLocationEnabled = false
                inlineLocationName = ""
            }
        }
        fun finishInlineAnimated() {
            if (!inlineEditing || inlineExiting) return
            inlineExiting = true
            focusManager.clearFocus(force = true)
            completionScope.launch {
                delay(220L)
                if (inlineEditing && inlineExiting) saveInline()
                inlineExiting = false
            }
        }
        LaunchedEffect(isImeVisible) {
            if (wasImeVisible && !isImeVisible && quickMenuOpenCount == 0) {
                if (inlineEditing) {
                    finishInlineAnimated()
                } else if (activeInlineId != null) {
                    imeHideCollapseRequest++
                    focusManager.clearFocus(force = true)
                }
            }
            wasImeVisible = isImeVisible
        }
        LaunchedEffect(inlineEditing) { if (inlineEditing) inlineFocus.requestFocus() }
        val editCoordinator = LocalInlineEditCoordinator.current
        LaunchedEffect(inlineEditing, activeInlineId, selection.editingSectionId) {
            val editingNow = inlineEditing || activeInlineId != null || selection.editingSectionId != null
            inlineEditingActiveLocal = editingNow
            onInlineEditingChange(editingNow)
            when {
                activeInlineId != null -> editCoordinator?.requestOpen("main:${activeInlineId}")
                inlineEditing -> editCoordinator?.requestOpen("new:${sectionKey.orEmpty()}")
            }
        }
        LaunchedEffect(editCoordinator?.activeCardKey) {
            val activeKey = editCoordinator?.activeCardKey ?: return@LaunchedEffect
            if (inlineEditing && activeKey != "new:${sectionKey.orEmpty()}") {
                finishInlineAnimated()
            }
            if (activeInlineId != null && activeKey != "main:${activeInlineId}") {
                imeHideCollapseRequest++
            }
        }
        val entryDoneForQuickAdd = remember(inlineEditing) { inlineDoneRequest }
        LaunchedEffect(inlineDoneRequest) {
            if (inlineDoneRequest > entryDoneForQuickAdd && inlineEditing) {
                finishInlineAnimated()
            }
        }
        // Section state is preserved, but Select Reminders always shows every
        // section expanded so hidden reminders can be picked too.
        val isDraggingThisSection = section != null && reminderDrag?.id == "section:${section.id}"
        val collapsed = !selecting && ((section?.collapsed ?: list.othersCollapsed) || isDraggingThisSection)
        val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        val arrowRotation by animateFloatAsState(if (collapsed) 0f else if (isRtl) -90f else 90f, label = "section arrow")
        fun toggleSection() {
            onChange(if (section == null) list.copy(othersCollapsed = !list.othersCollapsed)
                else list.copy(sections = list.sections.map { if (it.id == section.id) it.copy(collapsed = !it.collapsed) else it }))
        }
        var sectionMenu by remember { mutableStateOf(false) }
        val sectionAnchor = rememberGlasmioMenuAnchorState()
        val secDragId = section?.let { "section:${it.id}" } ?: if (list.sections.isNotEmpty()) {
            if (groupMode) "section:__others__:${list.id}" else "section:__others__"
        } else null
        val secShiftTarget = secDragId?.let { reminderDrag?.shiftFor(it) } ?: 0f
        val secShift = androidx.compose.runtime.key(reminderDrag?.id != null, reminderDrag?.entries?.map { it.dragId }) {
            val value by animateFloatAsState(
                targetValue = secShiftTarget,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
                label = "sectionDragGap",
            )
            value
        }
        val dragSectionKey = if (groupMode) {
            if (section != null) "list:${list.id}:${section.id}" else "list:${list.id}"
        } else sectionKey
        val footerShiftTarget = reminderDrag?.footerShiftForSection(dragSectionKey) ?: 0f
        val footerShift = androidx.compose.runtime.key(reminderDrag?.id != null, reminderDrag?.entries?.map { it.dragId }) {
            val value by animateFloatAsState(
                targetValue = footerShiftTarget,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
                label = "sectionFooterDragGap",
            )
            value
        }
        val bodyShift = if (reminderDrag?.id?.startsWith("section:") == true) secShift else footerShift
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    if (reminderDrag?.id == null) {
                        Modifier.animateContentSize(spring(dampingRatio = 0.9f, stiffness = 380f))
                    } else Modifier
                ),
            verticalArrangement = Arrangement.spacedBy(if (list.columns) 8.dp else 0.dp),
        ) {
            if (section != null || list.sections.isNotEmpty()) {
                val isEditingSectionTitle = section != null && selection.editingSectionId == section.id
                val sectionBringIntoView = remember(section?.id) { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                var secCoords by remember(secDragId) { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
                var secOwnBounds by remember(secDragId) { mutableStateOf<Rect?>(null) }
                val sectionHeaderContent: @Composable RowScope.() -> Unit = {
                    if (isEditingSectionTitle && section != null) {
                        var draftSectionTitle by remember(section.id) { mutableStateOf(section.title) }
                        var hadFocus by remember(section.id) { mutableStateOf(false) }
                        val sectionFocus = remember(section.id) { FocusRequester() }
                        val keyboard = LocalSoftwareKeyboardController.current
                        val defaultSectionTitle = stringResource(R.string.copy_user_list_content_new_section)
                        val commitSectionTitle = {
                            val resolved = draftSectionTitle.trim().ifEmpty { defaultSectionTitle }
                            onChange(list.copy(sections = list.sections.map { if (it.id == section.id) it.copy(title = resolved) else it }))
                            if (selection.editingSectionId == section.id) selection.editingSectionId = null
                        }
                        val entryDoneForSection = remember(section.id) { inlineDoneRequest }
                        LaunchedEffect(inlineDoneRequest) {
                            if (inlineDoneRequest > entryDoneForSection && selection.editingSectionId == section.id) {
                                commitSectionTitle()
                                focusManager.clearFocus(force = true)
                            }
                        }
                        LaunchedEffect(section.id) {
                            withFrameNanos { }
                            sectionBringIntoView.bringIntoView()
                            sectionFocus.requestFocus()
                            keyboard?.show()
                        }
                        Box(Modifier.weight(1f)) {
                            if (draftSectionTitle.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.copy_user_list_content_section_title),
                                    color = colors.secondaryContent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 21.sp,
                                )
                            }
                            BasicTextField(
                                value = draftSectionTitle,
                                onValueChange = { draftSectionTitle = it },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(sectionFocus)
                                    .onFocusChanged { state ->
                                        if (state.isFocused) hadFocus = true
                                        else if (hadFocus) commitSectionTitle()
                                    },
                                textStyle = TextStyle(color = colors.content, fontWeight = FontWeight.Bold, fontSize = 21.sp),
                                cursorBrush = SolidColor(Color(0xFFD07252)),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    commitSectionTitle()
                                    focusManager.clearFocus(force = true)
                                }),
                            )
                        }
                    } else {
                        ReminderHeaderText(section?.title ?: stringResource(R.string.copy_user_list_content_others), color = if (section == null) colors.secondaryContent else colors.content,
                            fontWeight = FontWeight.Bold, fontSize = 21.sp, modifier = Modifier.weight(1f).clickable(enabled = !selecting, interactionSource = null, indication = null) {
                                toggleSection()
                            })
                    }
                    if (selecting) Spacer(Modifier.size(44.dp))
                    else if (list.columns && section != null) Text("…", color = colors.secondaryContent,
                        modifier = Modifier.glasmioMenuAnchor(sectionAnchor, onOpenMenu = { sectionMenu = true }).clickable(interactionSource = null, indication = null) { sectionMenu = true }.padding(8.dp))
                    else Box(Modifier.size(44.dp).clickable(interactionSource = null, indication = null) { toggleSection() }, contentAlignment = Alignment.Center) {
                        SfIcon("chevron.forward", null, tint = colors.content, modifier = Modifier.size(18.dp).rotate(arrowRotation))
                    }
                }
                val isCollapsedDropTarget = collapsed && secDragId != null &&
                    reminderDrag?.id != null && reminderDrag.hoveredCollapsedSectionId == secDragId
                val dropHighlightProgress by animateFloatAsState(
                    targetValue = if (isCollapsedDropTarget) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                    label = "collapsedSectionDropHighlight",
                )
                val dropHighlightBg = Color(0xFF8E8E93).copy(
                    alpha = (if (colors.isDark) 0.24f else 0.16f) * dropHighlightProgress,
                )
                val dropHighlightScale = 1f + 0.02f * dropHighlightProgress
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = reminderRowInset)
                        .bringIntoViewRequester(sectionBringIntoView)
                        .onGloballyPositioned { coords ->
                            if (secDragId != null && coords.isAttached) {
                                secCoords = coords
                                val rect = coords.boundsInRoot()
                                secOwnBounds = rect
                                reminderRowBounds?.set(secDragId, rect)
                                if (reminderDrag?.id != null && !reminderDrag.settling) {
                                    reminderDrag.bounds = reminderDrag.bounds + (secDragId to rect)
                                }
                            }
                        }
                        .graphicsLayer {
                            alpha = if (secDragId != null && reminderDrag?.id == secDragId) 0f else 1f
                            translationY = secShift
                            scaleX = dropHighlightScale
                            scaleY = dropHighlightScale
                        }
                        .calendarChip(dropHighlightBg, RoundedCornerShape(14.dp))
                        .pointerInput(secDragId, section != null && !selecting && !list.columns && !isEditingSectionTitle && activeInlineId == null) {
                            if (section == null || secDragId == null || selecting || list.columns || isEditingSectionTitle || activeInlineId != null) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                var travel = Offset.Zero
                                val releasedBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed || change.isConsumed) break
                                        travel += change.positionChange()
                                        if (kotlin.math.abs(travel.x) > viewConfiguration.touchSlop || kotlin.math.abs(travel.y) > viewConfiguration.touchSlop) break
                                    }
                                    true
                                }
                                if (releasedBeforeHold == null && reminderDrag != null && reminderDrag.canDrag(secDragId)) {
                                    val bounds = secOwnBounds
                                    if (bounds != null) {
                                        val downRoot = secCoords?.takeIf { it.isAttached }?.localToRoot(down.position) ?: bounds.center
                                        reminderHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        reminderDrag.start(secDragId, bounds, downRoot, {
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                content = sectionHeaderContent,
                                            )
                                        }, reminderRowBounds ?: emptyMap(), pointerId = down.id)
                                        reminderDragLock?.value = true
                                    }
                                }
                            }
                        }
                        .padding(top = 8.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = sectionHeaderContent,
                )
            }
            if (sectionMenu && section != null) GlasmioCascadingMenu(sectionAnchor.bounds, listOf(
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_rename_section), onClick = { editingSection = section.id; title = section.title; sheet = "section" }),
                GlasmioCascadingMenuItem(androidx.compose.ui.res.stringResource(if (collapsed) R.string.copy_user_list_content_expand else R.string.copy_user_list_content_collapse), onClick = { toggleSection() }),
                GlasmioCascadingMenuItem(stringResource(R.string.copy_user_list_content_delete_section), icon = { MenuTrashIcon(colors.destructive) }, destructive = true, onClick = {
                    onChange(list.copy(sections = list.sections.filter { it.id != section.id }, reminders = list.reminders.map { if (it.sectionId == section.id) it.copy(sectionId = null) else it }))
                })
            ), stringResource(R.string.copy_user_list_content_section), "", "", { sectionMenu = false }, menuAnchorState = sectionAnchor)
            // Expand downward from the section title; the separator travels with
            // the content instead of popping in after it.
            AnimatedVisibility(
                visible = !collapsed,
                enter = expandVertically(expandFrom = Alignment.Top,
                    animationSpec = spring(dampingRatio = 1f, stiffness = 420f)) + fadeIn(tween(160)),
                exit = shrinkVertically(shrinkTowards = Alignment.Top,
                    animationSpec = spring(dampingRatio = 1f, stiffness = 420f)) + fadeOut(tween(120)),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (list.columns) 8.dp else 0.dp),
                ) {
                var draggingId by remember(sectionKey) { mutableStateOf<String?>(null) }
                fun groupStart(index: Int, rows: List<ListReminder>) =
                    index == 0 || rows[index].id == draggingId || rows[index - 1].id == draggingId || rows[index - 1].id !in selected
                fun groupEnd(index: Int, rows: List<ListReminder>) =
                    index == rows.lastIndex || rows[index].id == draggingId || rows[index + 1].id == draggingId || rows[index + 1].id !in selected
                @Composable fun reminderRow(
                    r: ListReminder, handle: @Composable () -> Unit = {},
                    startsGroup: Boolean = true, endsGroup: Boolean = true,
                    indentParentId: String? = null,
                ) {
                    var rowPosition by remember(r.id) { mutableStateOf(Offset.Zero) }
                    var destination by remember(r.id) { mutableStateOf(Offset.Zero) }
                    val movement = remember(r.id) { Animatable(0f) }
                    fun toggleRowSelection() {
                        val nextSelected = r.id !in selected
                        selected = if (nextSelected) selected + r.id else selected - r.id
                        val subIds = r.subtasks.map { it.id }.toSet()
                        if (subIds.isNotEmpty()) {
                            selection.selectedSubtasks = if (nextSelected) selection.selectedSubtasks + subIds else selection.selectedSubtasks - subIds
                        }
                    }
                    val isSelected = selecting && !list.columns && r.id in selected
                    // Adjacent selected rows form one continuous rounded group, and separate smoothly when dragged.
                    val topCorner by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (isSelected && !startsGroup) 0.dp else 12.dp,
                        animationSpec = tween(180),
                        label = "rowTopCorner",
                    )
                    val bottomCorner by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (isSelected && !endsGroup) 0.dp else 12.dp,
                        animationSpec = tween(180),
                        label = "rowBottomCorner",
                    )
                    val rowShape = RoundedCornerShape(
                        topStart = topCorner,
                        topEnd = topCorner,
                        bottomStart = bottomCorner,
                        bottomEnd = bottomCorner,
                    )
                    val uncompleteOffset = uncompleteFrom[r.id] ?: Offset.Zero
                    LaunchedEffect(uncompleteOffset) {
                        if (uncompleteOffset != Offset.Zero) {
                            movement.snapTo(0f)
                            movement.animateTo(1f, tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                            uncompleteFrom = uncompleteFrom - r.id
                        }
                    }
                        val isInlineEditingRow = !selecting && activeInlineId == r.id
                        var subtasksExpanded by remember(r.id) { mutableStateOf(true) }
                        var knownSubtaskIds by remember(r.id) { mutableStateOf(r.subtasks.map { it.id }.toSet()) }
                        LaunchedEffect(r.subtasks) {
                            val ids = r.subtasks.map { it.id }.toSet()
                            if ((ids - knownSubtaskIds).isNotEmpty()) subtasksExpanded = true
                            knownSubtaskIds = ids
                        }
                        AnimatedVisibility(
                            visible = r.id !in exitingDeleteIds,
                            exit = shrinkVertically(tween(240), shrinkTowards = Alignment.Top) + fadeOut(tween(180)),
                        ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (selecting) reminderRowInset else 0.dp)
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .cardClip(rowShape)
                                            .background(selectedRowColor)
                                            .padding(horizontal = 6.dp)
                                    } else if (selecting && list.columns && r.id in selected) {
                                        Modifier
                                            .cardClip(rowShape)
                                            .calendarBorder(2.dp, Color(0xFFD07252), rowShape)
                                    } else {
                                        Modifier
                                    }
                                ),
                        ) {
                        val rowContent: @Composable () -> Unit = {
                        Row(Modifier.fillMaxWidth()
                            .padding(horizontal = if (list.columns && !selecting && !isInlineEditingRow) reminderRowInset else 0.dp)
                            .zIndex(if (r.id in pendingCompletion || uncompleteOffset != Offset.Zero) 1f else 0f)
                            .onGloballyPositioned {
                                // Always refresh measured rows: a row that just moved from
                                // completed to active must have its new position available
                                // for the next uncomplete target calculation.
                                rowLayouts[r.id] = Rect(it.positionInRoot(),
                                    androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat()))
                                if (r.id !in pendingCompletion) rowPosition = it.positionInRoot()
                            }
                            .graphicsLayer {
                                if (uncompleteOffset != Offset.Zero) {
                                    translationX = uncompleteOffset.x * (1f - movement.value)
                                    translationY = uncompleteOffset.y * (1f - movement.value)
                                } else {
                                    translationX = destination.x * movement.value
                                    translationY = destination.y * movement.value
                                }
                            }
                            .then(
                                if (isSelected) {
                                    Modifier
                                } else {
                                    Modifier
                                        .then(if (activeInlineId == r.id && !selecting) Modifier else Modifier.clip(rowShape))
                                        .background(if (list.columns) colors.elevatedBackground else Color.Transparent)
                                }
                            )
                            .clickable(enabled = selecting, interactionSource = null, indication = null) { toggleRowSelection() }
                            .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!isInlineEditingRow) {
                        val dragIndent = LocalReminderDragIndent.current
                        val initialIndent = remember(r.id) {
                            val overlay = reminderDrag?.lastOverlayIndent
                            ReminderIndentTransitions.take(r.id)?.dp
                                ?: if (overlay != null && overlay.first == "${r.id}:${r.id}" || overlay?.first?.endsWith(":${r.id}") == true) overlay.second.dp else 0.dp
                        }
                        val animIndent = remember(r.id) { Animatable(initialIndent.value) }
                        LaunchedEffect(r.id) {
                            animIndent.animateTo(0f, spring(dampingRatio = 1f, stiffness = 380f))
                        }
                        // Read during layout: the spring only re-lays out this row, it does not recompose it.
                        AnimatedIndentSpacer { dragIndent?.value ?: animIndent.value }
                        Box(Modifier.width(34.dp).height(26.dp).graphicsLayer {
                            translationX = if (showSelectionChrome) (1f - selectionEntry) * -28.dp.toPx() else 0f
                            alpha = if (showSelectionChrome) selectionEntry else 1f
                        }, contentAlignment = Alignment.CenterStart) {
                            SelectableReminderCircle(
                                selecting = selecting,
                                selected = isSelected,
                                checked = r.completed || r.id in pendingCompletion,
                                accent = list.color,
                                secondary = colors.secondaryContent,
                                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                    if (selecting) toggleRowSelection()
                                    else if (r.id in pendingCompletion || r.id in uncompleteFrom) {
                                        completionJobs.remove(r.id)?.cancel()
                                        pendingCompletion = pendingCompletion - r.id
                                        uncompleteFrom = uncompleteFrom - r.id
                                        destination = Offset.Zero
                                        val current = latestList
                                        val existing = current.reminders.firstOrNull { it.id == r.id }
                                        if (existing != null) {
                                            val nextDone = !existing.completed
                                            val changed = if (nextDone) completeReminder(existing) else existing.copy(completed = false, completedAt = null)
                                            val updated = current.reminders.map { if (it.id == r.id) changed else it }
                                            latestOnChange(current.copy(reminders = updated, count = updated.count { !it.completed }))
                                            if (nextDone) ReminderAlarmScheduler.cancelReminder(context, r.id)
                                            else ReminderAlarmScheduler.scheduleReminder(context, changed, current.id)
                                        }
                                    } else if (r.completed) {
                                        val current = latestList
                                        val updated = current.reminders.map {
                                            if (it.id == r.id) it.copy(completed = false, completedAt = null) else it
                                        }
                                        val updatedList = current.copy(reminders = updated, count = updated.count { !it.completed })
                                        // Find where this row will sit among active rows. All
                                        // positions come from the current layout, so a row that
                                        // was just activated must already have been measured.
                                        val futureActive = sortedReminders(updatedList)
                                            .filter { query.isBlank() || it.title.contains(query, true) || it.notes.contains(query, true) || webLinksMatchQuery(it, query) }
                                            .filter { it.sectionId == sectionKey && (!it.completed || it.id in pendingCompletion) }
                                        val index = futureActive.indexOfFirst { it.id == r.id }
                                        val previous = if (index > 0) rowLayouts[futureActive[index - 1].id] else null
                                        val landingTarget = when {
                                            previous != null -> Offset(previous.left, previous.bottom)
                                            index == 0 -> activeStart ?: rowPosition
                                            else -> rowPosition
                                        }
                                        val startOffset = rowPosition - landingTarget
                                        if (startOffset != Offset.Zero) {
                                            uncompleteFrom = uncompleteFrom + (r.id to startOffset)
                                            completionScope.launch {
                                                delay(800L)
                                                if (uncompleteFrom[r.id] == startOffset) uncompleteFrom = uncompleteFrom - r.id
                                            }
                                        }
                                        latestOnChange(updatedList)
                                        ReminderAlarmScheduler.scheduleReminder(context, r.copy(completed = false, completedAt = null), current.id)
                                    } else if (r.id !in pendingCompletion) {
                                        val current = latestList
                                        val nowMillis = System.currentTimeMillis()
                                        val updated = current.reminders.map {
                                            if (it.id == r.id) completeReminder(it, nowMillis) else it
                                        }
                                        val updatedList = current.copy(reminders = updated, count = updated.count { !it.completed })
                                        val futureCompleted = sortedReminders(updatedList)
                                            .filter { query.isBlank() || it.title.contains(query, true) || it.notes.contains(query, true) || webLinksMatchQuery(it, query) }
                                            .filter { it.sectionId == sectionKey && it.completed && (it.id !in pendingCompletion || it.id == r.id) }
                                        val index = futureCompleted.indexOfFirst { it.id == r.id }
                                        val rowHeight = rowLayouts[r.id]?.height ?: 0f
                                        val baseEnd = sectionEnd ?: rowPosition
                                        val landingTarget = if (effectiveShowCompleted) {
                                            val previous = if (index > 0) rowLayouts[futureCompleted[index - 1].id] else null
                                            val next = if (index == 0 && futureCompleted.size > 1) rowLayouts[futureCompleted[1].id] else null
                                            when {
                                                previous != null -> Offset(previous.left, previous.bottom - rowHeight)
                                                next != null -> Offset(next.left, next.top - rowHeight)
                                                else -> {
                                                    val rIndex = items.indexOfFirst { it.id == r.id }
                                                    val lastActiveIdx = items.indexOfLast { it.id != r.id && !it.completed }
                                                    val lastActive = if (lastActiveIdx >= 0) rowLayouts[items[lastActiveIdx].id] else null
                                                    when {
                                                        lastActive == null -> activeStart ?: rowPosition
                                                        lastActiveIdx > rIndex -> Offset(lastActive.left, lastActive.bottom - rowHeight)
                                                        else -> Offset(lastActive.left, lastActive.bottom)
                                                    }
                                                }
                                            }
                                        } else {
                                            val rIndex = items.indexOfFirst { it.id == r.id }
                                            val lastActiveIdx = items.indexOfLast { it.id != r.id && !it.completed }
                                            val lastActive = if (lastActiveIdx >= 0) rowLayouts[items[lastActiveIdx].id] else null
                                            val completedTop = when {
                                                lastActive == null -> activeStart ?: rowPosition
                                                lastActiveIdx > rIndex -> Offset(lastActive.left, lastActive.bottom - rowHeight)
                                                else -> Offset(lastActive.left, lastActive.bottom)
                                            }
                                            Offset(completedTop.x, completedTop.y + index.coerceAtLeast(0) * rowHeight)
                                        }
                                        pendingCompletion = pendingCompletion + r.id
                                        latestOnChange(updatedList)
                                        updated.firstOrNull { it.id == r.id }?.let {
                                            // A repeating item advances instead of becoming completed.
                                            ReminderAlarmScheduler.scheduleReminder(context, it, current.id)
                                        }
                                        completionJobs[r.id]?.cancel()
                                        completionJobs[r.id] = completionScope.launch {
                                            if (effectiveShowCompleted) {
                                                delay(150)
                                                destination = landingTarget - rowPosition
                                                movement.animateTo(1f, tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                                            } else {
                                                delay(420L)
                                            }
                                            pendingCompletion = pendingCompletion - r.id
                                            completionJobs.remove(r.id)
                                        }
                                    }
                                })
                        }
                        }
                        var rowEditTitle by remember(r.id, isInlineEditingRow) { mutableStateOf(r.title) }
                        var rowEditNotes by remember(r.id, isInlineEditingRow) { mutableStateOf(r.notes) }
                        fun commitRowInline(): ListReminder {
                            val cleanTitle = rowEditTitle.trim().ifEmpty { r.title }
                            val updatedRem = r.copy(title = cleanTitle, notes = rowEditNotes)
                            val current = latestList
                            if (pendingInserted?.id == r.id) {
                                if (cleanTitle.isNotBlank() && current.reminders.none { it.id == updatedRem.id }) {
                                    if (current.listType == UserListType.Groceries) {
                                        val outcome = groceryCoordinator.addReminder(
                                            list = current,
                                            reminder = updatedRem,
                                            explicitSectionId = sectionKey,
                                            isZh = isZh,
                                        )
                                        latestOnChange(outcome.updatedList)
                                        if (outcome.moveSuggestion != null) {
                                            pendingMoveSuggestion = outcome.moveSuggestion
                                        }
                                    } else {
                                        val nextList = current.reminders.toMutableList()
                                        val index = nextList.indexOfFirst { it.id == insertionAfterId }.let { if (it < 0) nextList.size else it + 1 }
                                        nextList.add(index, updatedRem)
                                        latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                    }
                                }
                                pendingInserted = null
                                insertionAfterId = null
                            } else if (updatedRem != r) {
                                latestOnChange(groceryCoordinator.updateReminder(current, r, updatedRem, isZh = isZh))
                            }
                            return updatedRem
                        }
                        androidx.compose.animation.AnimatedContent(
                            targetState = isInlineEditingRow,
                            modifier = Modifier.weight(1f),
                            transitionSpec = { (fadeIn() togetherWith fadeOut()).using(SizeTransform(clip = false)) },
                            label = "reminderEditTransition",
                        ) { editing ->
                        if (editing) {
                            val editFocus = remember(r.id) { FocusRequester() }
                            val entryDoneCount = remember(r.id, isInlineEditingRow) { inlineDoneRequest }
                            val entryImeHideCount = remember(r.id, isInlineEditingRow) { imeHideCollapseRequest }
                            LaunchedEffect(r.id) { editFocus.requestFocus() }
                            LaunchedEffect(inlineDoneRequest, imeHideCollapseRequest) {
                                if (inlineDoneRequest > entryDoneCount || imeHideCollapseRequest > entryImeHideCount) {
                                    commitRowInline()
                                    focusManager.clearFocus(force = true)
                                    activeInlineId = null
                                }
                            }
                            val locale = java.util.Locale.getDefault()
                            val isZh = locale.language == "zh"
                            val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
                            val zone = r.timeZoneId?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() }
                                ?: java.time.ZoneId.systemDefault()
                            val zoned = r.dueAt?.let { java.time.Instant.ofEpochMilli(it).atZone(zone) }
                            val dateChip = if (r.dateEnabled && zoned != null) {
                                formatDateSubtitle(zoned.toLocalDate(), locale = locale)
                            } else null
                            val timeChip = if (r.timeEnabled && zoned != null) {
                                formatTimeSubtitle(zoned.toLocalTime(), is24Hour = is24Hour, locale = locale)
                            } else null
                            val repeatChip = r.repeatRule?.takeIf { it.isActive }?.let { rule ->
                                if (rule.preset == RepeatPreset.Custom) {
                                    buildCustomRepeatCompactSummary(
                                        frequency = rule.frequency,
                                        interval = rule.interval,
                                        weekdays = rule.weekdays,
                                        monthDays = rule.monthDays,
                                        yearMonths = rule.yearMonths,
                                        yearDays = rule.yearDays,
                                        patternMode = rule.patternMode,
                                        ordinal = rule.ordinal,
                                        weekdayOption = rule.weekdayOption,
                                        locale = locale,
                                    )
                                } else repeatPresetLabel(rule.preset, isZh)
                            }

                            AnimatedInlineExpandCard(animKey = r.id, exiting = false) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ReminderCircle(
                                        checked = r.completed || r.id in pendingCompletion,
                                        accent = list.color,
                                        secondary = colors.secondaryContent,
                                        modifier = Modifier.padding(end = 10.dp).clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            val saved = commitRowInline()
                                            val nextDone = !saved.completed
                                            val current = latestList
                                            val nextList = current.reminders.map {
                                                if (it.id == r.id) (if (nextDone) completeReminder(saved) else saved.copy(completed = false, completedAt = null)) else it
                                            }
                                            latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                            activeInlineId = null
                                        },
                                    )
                                    if (r.priority > 0) {
                                        Text(
                                            text = "!".repeat(r.priority) + " ",
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = list.color,
                                        )
                                    }
                                    BasicTextField(
                                        value = rowEditTitle,
                                        onValueChange = { rowEditTitle = it },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusRequester(editFocus),
                                        textStyle = TextStyle(color = colors.content, fontSize = 17.sp),
                                        cursorBrush = SolidColor(Color(0xFFD07252)),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(
                                            onNext = {
                                                val saved = commitRowInline()
                                                if (saved.title.isNotBlank()) {
                                                    val next = ListReminder(title = "", sectionId = sectionKey)
                                                    insertionAfterId = saved.id
                                                    pendingInserted = next
                                                    activeInlineId = next.id
                                                }
                                            },
                                        ),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .clickable(interactionSource = null, indication = null) {
                                                val saved = commitRowInline()
                                                activeInlineId = null
                                                focusManager.clearFocus()
                                                edit(saved, sectionKey, openDetails = true)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        ReminderInfoCircleIcon(tint = colors.content, size = 20.dp)
                                    }
                                }
                                Column(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 34.dp)) {

                                Box(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                                    if (rowEditNotes.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.hint_add_note),
                                            color = colors.secondaryContent,
                                            fontSize = 14.sp,
                                        )
                                    }
                                    BasicTextField(
                                        value = rowEditNotes,
                                        onValueChange = { rowEditNotes = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        textStyle = TextStyle(color = colors.secondaryContent, fontSize = 14.sp),
                                        cursorBrush = SolidColor(Color(0xFFD07252)),
                                    )
                                }

                                ReminderContextChips(r, showLocation = false)
                        val resolvedLinks = remember(r.url, r.webLinks) { resolveWebLinks(r.url, r.webLinks) }
                        if (resolvedLinks.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    ReminderWebLinksPillRow(links = resolvedLinks)
                                }
                        ReminderImageStrip(r.imageUris)

                }
                                var activeQuickMenu by remember(r.id) { mutableStateOf<InlineQuickMenuType?>(null) }
                                var activeTagEditorOpen by remember(r.id) { mutableStateOf(false) }
                        val activeQuickMenuAnchors = remember { InlineQuickMenuType.entries.associateWith { io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState() } }
                            DisposableEffect(activeQuickMenu != null || activeTagEditorOpen) {
                                val isOpen = activeQuickMenu != null || activeTagEditorOpen
                                if (isOpen) quickMenuOpenCount++
                                onDispose { if (isOpen) quickMenuOpenCount = (quickMenuOpenCount - 1).coerceAtLeast(0) }
                            }
                                ReminderInlineActionBar(
 menuAnchors = activeQuickMenuAnchors,
                                    dateEnabled = r.dateEnabled,
                                    dateLabel = dateChip,
                                    timeEnabled = r.timeEnabled,
                                    timeLabel = timeChip,
                                    urgent = r.urgent,
                                    repeatLabel = repeatChip,
                                    locationEnabled = r.locationEnabled,
                                    hasTags = r.tags.isNotEmpty(),
                                    flagged = r.flagged,
                                    onDateClick = { activeQuickMenu = InlineQuickMenuType.Date },
                                    onTimeClick = { activeQuickMenu = InlineQuickMenuType.Time },
                                    onUrgentClick = { activeQuickMenu = InlineQuickMenuType.Urgent },
                                    onRepeatClick = { activeQuickMenu = InlineQuickMenuType.Repeat },
                                    onLocationClick = { activeQuickMenu = InlineQuickMenuType.Location },
                                    onTagsClick = { activeQuickMenu = InlineQuickMenuType.Tags },
                                    onFlagClick = {
                                        val saved = commitRowInline()
                                        val updated = saved.copy(flagged = !saved.flagged)
                                        val current = latestList
                                        val nextList = current.reminders.map { if (it.id == r.id) updated else it }
                                        latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                    },
                                    onImageClick = { activeQuickMenu = InlineQuickMenuType.Photo },
                                )
                                ReminderInlineQuickMenu(
 menuAnchors = activeQuickMenuAnchors,
                                    menuType = activeQuickMenu,
                                    onDismiss = { activeQuickMenu = null },
                                    dateEnabled = r.dateEnabled,
                                    timeEnabled = r.timeEnabled,
                                    urgent = r.urgent,
                                    repeatPreset = r.repeatRule?.preset,
                                    locationEnabled = r.locationEnabled,
                                    locationName = r.locationName,
                                    existingTags = allAvailableTags,
                                    selectedTags = r.tags,
                                    onSelectDate = { date ->
                                        val saved = commitRowInline()
                                        val updated = if (date == null) reminderWithDateCleared(saved) else reminderWithDueDay(saved, date, zone)
                                        val current = latestList
                                        val nextList = current.reminders.map { if (it.id == r.id) updated else it }
                                        latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                    },
                                    onOpenCustomDate = {
                                        val saved = commitRowInline()
                                        activeInlineId = null
                                        edit(saved, sectionKey, openDetails = true)
                                    },
                                    onSelectTime = { time ->
                                        val saved = commitRowInline()
                                        val updated = if (time == null) {
                                            saved.copy(timeEnabled = false, timeZoneId = null, urgent = false)
                                        } else {
                                            val baseDate = zoned?.toLocalDate() ?: java.time.LocalDate.now()
                                            val due = baseDate.atTime(time).atZone(zone).toInstant().toEpochMilli()
                                            saved.copy(dateEnabled = true, timeEnabled = true, dueAt = due, timeZoneId = zone.id)
                                        }
                                        val current = latestList
                                        val nextList = current.reminders.map { if (it.id == r.id) updated else it }
                                        latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                    },
                                    onOpenCustomTime = {
                                        val saved = commitRowInline()
                                        activeInlineId = null
                                        edit(saved, sectionKey, openDetails = true)
                                    },
                                    onToggleUrgent = { nextUrgent ->
                                        val saved = commitRowInline()
                                        val updated = reminderWithUrgent(saved, nextUrgent, zone)
                                        val current = latestList
                                        val nextList = current.reminders.map { if (it.id == r.id) updated else it }
                                        latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                    },
                                    onSelectRepeat = { preset ->
                                        val saved = commitRowInline()
                                        val updated = saved.copy(
                                            dateEnabled = if (preset != null) true else saved.dateEnabled,
                                            dueAt = if (preset != null && saved.dueAt == null) System.currentTimeMillis() else saved.dueAt,
                                            repeatRule = preset?.let { p -> (saved.repeatRule ?: ReminderRepeatRule()).copy(preset = p) },
                                        )
                                        val current = latestList
                                        val nextList = current.reminders.map { if (it.id == r.id) updated else it }
                                        latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                    },
                                    onOpenCustomRepeat = {
                                        val saved = commitRowInline()
                                        activeInlineId = null
                                        edit(saved, sectionKey, openDetails = true)
                                    },
                                    onSelectLocation = { locName ->
                                        val saved = commitRowInline()
                                        val updated = if (locName == null) {
                                            saved.copy(locationEnabled = false, locationPreset = ReminderLocationPreset.None, locationName = "")
                                        } else {
                                            saved.copy(locationEnabled = true, locationPreset = quickLocationPreset(locName), locationName = locName)
                                        }
                                        val current = latestList
                                        val nextList = current.reminders.map { if (it.id == r.id) updated else it }
                                        latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                    },
                                    onOpenCustomLocation = {
                                        val saved = commitRowInline()
                                        activeInlineId = null
                                        edit(saved, sectionKey, openDetails = true)
                                    },
                                    onToggleTag = { tag ->
                                        val saved = commitRowInline()
                                        val nextTags = if (tag in saved.tags) saved.tags - tag else saved.tags + tag
                                        val updated = saved.copy(tags = nextTags)
                                        val current = latestList
                                        val nextList = current.reminders.map { if (it.id == r.id) updated else it }
                                        latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                    },
                                    onSetTags = { nextTags ->
                                        val saved = commitRowInline()
                                        val current = latestList
                                        val nextList = current.reminders.map { if (it.id == r.id) saved.copy(tags = nextTags) else it }
                                        latestOnChange(current.copy(reminders = nextList, count = nextList.count { !it.completed }))
                                    },
                                    onOpenAddTag = {
                                        val saved = commitRowInline()
                                        activeInlineId = null
                                        edit(saved, sectionKey, openDetails = true)
                                    },
                                    onChoosePhoto = {
                                        commitRowInline()
                                        inlineImageTargetId = r.id
                                        inlinePhotoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    },
                                    onTakePhoto = {
                                        commitRowInline()
                                        inlineImageTargetId = r.id
                                        inlineCameraLauncher.launch(null)
                                    },
                                    onTagEditorVisibleChange = { activeTagEditorOpen = it },
                                )
                                }
                            }
                        } else {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                        if (selecting) {
                                            toggleRowSelection()
                                        } else {
                                            activeInlineId = r.id
                                        }
                                    }
                                    .padding(top = 4.dp, end = 10.dp),
                            ) {
                                val done = r.completed || r.id in pendingCompletion || r.id in uncompleteFrom
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {

                                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        if (r.priority > 0) {
                                            Text(
                                                text = "!".repeat(r.priority) + " ",
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (done) colors.secondaryContent else list.color,
                                            )
                                        }
                                        Text(
                                            text = r.title,
                                            fontSize = 17.sp,
                                            color = if (done) colors.secondaryContent else colors.content,
                                        )
                                    }
                                    if (r.flagged) {
                                        Spacer(Modifier.width(8.dp))
                                        ReminderFlagFillIcon(
                                            tint = if (done) colors.secondaryContent else Color(0xFFFF9500),
                                            size = 18.dp,
                                        )
                                    }
                            AnimatedSubtaskExpandButton(r.id, r.subtasks.isNotEmpty(), subtasksExpanded) { subtasksExpanded = !subtasksExpanded }
                                }
                                if (r.notes.isNotBlank()) {
                                    Text(r.notes, color = colors.secondaryContent, fontSize = 14.sp, modifier = Modifier.padding(top = 3.dp))
                                }
                                ReminderMetadataDisplay(reminder = r, done = done, showUrlChip = true)
                            }
                        }
                        }
                        handle()
                    }
                    }
                    if (!selecting && activeInlineId != r.id && !list.columns) {
                        val indentAction = indentParentId?.let { parentId ->
                            {
                                val current = latestList
                                val next = indentReminderIntoParent(current.reminders, r.id, parentId)
                                latestOnChange(current.copy(reminders = next, count = next.count { !it.completed }))
                            }
                        }
                        SwipeableReminderRow(
                            id = r.id,
                            activeId = activeSwipeId,
                            modifier = Modifier.padding(horizontal = reminderRowInset),
                            enabled = activeInlineId == null,
                            flagged = r.flagged,
                            onActivate = { activeSwipeId = it },
                            onDetails = { edit(r, sectionKey, openDetails = true) },
                            onToggleFlag = {
                                val current = latestList
                                val updated = current.reminders.map { if (it.id == r.id) it.copy(flagged = !it.flagged) else it }
                                latestOnChange(current.copy(reminders = updated))
                            },
                            onDelete = { pendingDeleteReminder = r },
                            onIndent = indentAction,
                            onBuildMenuData = { bounds, clone ->
                                ReminderMenuData(
                                    id = r.id,
                                    reminder = r,
                                    bounds = bounds,
                                    allLists = allLists,
                                    sections = list.sections,
                                    availableTags = allAvailableTags,
                                    onDetails = { edit(r, sectionKey, openDetails = true) },
                                    onToggleFlag = {
                                        val current = latestList
                                        val updated = current.reminders.map { if (it.id == r.id) it.copy(flagged = !it.flagged) else it }
                                        latestOnChange(current.copy(reminders = updated))
                                    },
                                    onDelete = { pendingDeleteReminder = r },
                                    onToggleComplete = {
                                        val current = latestList
                                        val nextDone = !r.completed
                                        val updated = current.reminders.map {
                                            if (it.id == r.id) (if (nextDone) completeReminder(it) else it.copy(completed = false, completedAt = null)) else it
                                        }
                                        latestOnChange(current.copy(reminders = updated, count = updated.count { !it.completed }, showCompleted = if (nextDone) true else current.showCompleted))
                                    },
                                    onToggleUrgent = {
                                        val current = latestList
                                        val updated = current.reminders.map { if (it.id == r.id) reminderWithUrgent(it, !it.urgent) else it }
                                        latestOnChange(current.copy(reminders = updated))
                                    },
                                    onUpdateReminder = { changed ->
                                        val current = latestList
                                        val updated = current.reminders.map { if (it.id == r.id) changed else it }
                                        latestOnChange(current.copy(reminders = updated))
                                        if (changed.completed || !changed.dateEnabled) ReminderAlarmScheduler.cancelReminder(context, changed.id)
                                        else ReminderAlarmScheduler.scheduleReminder(context, changed, current.id)
                                    },
                                    onMoveToList = { targetListId ->
                                        onMove(setOf(r.id), targetListId)
                                    },
                                    onMoveToSection = { targetSectionId ->
                                        val current = latestList
                                        val updated = current.reminders.map { if (it.id == r.id) it.copy(sectionId = targetSectionId) else it }
                                        latestOnChange(current.copy(reminders = updated))
                                    },
                                    onIndent = indentAction,
                                    onCut = {
                                        val current = latestList
                                        val updated = current.reminders.filterNot { it.id == r.id }
                                        ReminderAlarmScheduler.cancelReminder(context, r.id)
                                        latestOnChange(current.copy(reminders = updated, count = updated.count { !it.completed }))
                                    },
                                    cardContent = clone,
                                )
                            },
                        ) {
                            rowContent()
                        }
                    } else {
                        rowContent()
                    }
                    if (!isInlineEditingRow) {
                        InlineSubtaskRows(
                            parent = r,
                            list = list,
                            allLists = allLists,
                            expanded = subtasksExpanded && reminderDrag?.id != r.id,
                            startIndent = 34.dp,
                            availableTags = allAvailableTags,
                            selecting = selecting,
                            selectedSubtaskIds = selection.selectedSubtasks,
                            onToggleSubtaskSelect = { subId ->
                                selection.selectedSubtasks = if (subId in selection.selectedSubtasks) {
                                    selection.selectedSubtasks - subId
                                } else {
                                    selection.selectedSubtasks + subId
                                }
                            },
                            onOutdent = { sub ->
                            val current = latestList
                            val next = outdentSubtaskToReminder(current.reminders, r.id, sub)
                            latestOnChange(current.copy(reminders = next, count = next.count { !it.completed }))
                        },
                            onMoveToRecentlyDeleted = onMoveToRecentlyDeleted,
                            onUpdate = { next ->
                            val current = latestList
                            val updated = current.reminders.map { if (it.id == r.id) it.copy(subtasks = next) else it }
                            latestOnChange(current.copy(reminders = updated))
                        })
                    }
                    }
                    }
                }
                // Stable landing anchors for the reverse (uncomplete) fly animation.
                Box(Modifier.fillMaxWidth().height(0.dp).onGloballyPositioned { activeStart = it.positionInRoot() })
                val activeLimit = rememberProgressiveRenderLimit(items.size)
                val visibleActive = items.take(activeLimit)
                val reorderingActive = list.sort == "manual" && showSelectionChrome && !list.columns && query.isBlank()
                if (reorderingActive) {
                    ReorderableColumn(list = items, verticalArrangement = Arrangement.Top, onSettle = { from, to ->
                        if (from in items.indices && to in items.indices && from != to) {
                            val reordered = items.toMutableList().apply { add(to, removeAt(from)) }
                            val ids = items.map { it.id }.toSet()
                            var index = 0
                            updateReminders(list.reminders.map { if (it.id in ids) reordered[index++] else it })
                        }
                    }) { _, r, isDragging ->
                        LaunchedEffect(isDragging, r.id) {
                            if (isDragging) draggingId = r.id else if (draggingId == r.id) draggingId = null
                        }
                        val index = items.indexOfFirst { it.id == r.id }.coerceAtLeast(0)
                        ReorderableItem { reminderRow(r,
                            startsGroup = groupStart(index, items), endsGroup = groupEnd(index, items), handle = {
                            Box(Modifier.width(40.dp).height(26.dp).graphicsLayer {
                                translationX = (1f - selectionEntry) * 28.dp.toPx()
                                alpha = selectionEntry
                            }.draggableHandle(), contentAlignment = Alignment.Center) {
                                SfIcon("line.3.horizontal", null, tint = colors.secondaryContent, modifier = Modifier.size(20.dp))
                            }
                        }) }
                    }
                } else {
                    val activeKeys = remember(visibleActive) { uniqueRowKeys(visibleActive.map { it.id }) }
                    val staticHandle: @Composable () -> Unit = {
                        if (showSelectionChrome && !list.columns) {
                            Box(Modifier.width(40.dp).height(26.dp).graphicsLayer {
                                translationX = (1f - selectionEntry) * 28.dp.toPx()
                                alpha = selectionEntry
                            }, contentAlignment = Alignment.Center) {
                                SfIcon("line.3.horizontal", null, tint = colors.secondaryContent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    visibleActive.forEachIndexed { index, r ->
                        val rowKey = activeKeys[index]
                        key(rowKey) {
                            if (pendingInserted?.id == r.id) {
                                var itemVisible by remember(rowKey) { mutableStateOf(false) }
                                LaunchedEffect(rowKey) { itemVisible = true }
                                AnimatedVisibility(visible = itemVisible, enter = expandVertically(expandFrom = Alignment.Top, clip = false) + fadeIn()) {
                                    reminderRow(r, handle = staticHandle, startsGroup = groupStart(index, visibleActive), endsGroup = groupEnd(index, visibleActive))
                                }
                            } else {
                                val prevParentId = if (!r.completed && r.subtasks.isEmpty()) {
                                    visibleActive.getOrNull(index - 1)?.takeIf { !it.completed && it.id != pendingInserted?.id }?.id
                                } else null
                                reminderRow(r, handle = staticHandle, startsGroup = groupStart(index, visibleActive), endsGroup = groupEnd(index, visibleActive), indentParentId = prevParentId)
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = effectiveShowCompleted,
                    // Grow downward from active items, above the dotted add row.
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    // AnimatedVisibility places every direct child at (0, 0). Without this
                    // Column, multiple completed reminders stack on top of each other.
                    Column(Modifier.fillMaxWidth()) {
                        val completedLimit = rememberProgressiveRenderLimit(completedItems.size)
                        val visibleCompleted = completedItems.take(completedLimit)
                        val completedKeys = remember(visibleCompleted) { uniqueRowKeys(visibleCompleted.map { it.id }) }
                        visibleCompleted.forEachIndexed { index, r -> key(completedKeys[index]) {
                            val previous = if (index > 0) visibleCompleted[index - 1] else (if (reorderingActive) items else visibleActive).lastOrNull()
                            val parentId = previous?.takeIf { r.subtasks.isEmpty() && it.id != pendingInserted?.id }?.id
                            reminderRow(r, startsGroup = groupStart(index, visibleCompleted), endsGroup = groupEnd(index, visibleCompleted), indentParentId = parentId)
                        } }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.Transparent)
                    .onGloballyPositioned { sectionEnd = it.positionInRoot() })
                // The add row belongs at the bottom of the section, below completed items.
                if (!list.columns || !selecting) {
                    if (inlineEditing) {
                        AnimatedInlineExpandCard(animKey = "quick-add-${sectionKey.orEmpty()}", exiting = inlineExiting) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ReminderCircle(false, list.color, colors.secondaryContent, modifier = Modifier.padding(end = 10.dp), dotted = false)
                                BasicTextField(
                                    value = inlineTitle,
                                    onValueChange = { inlineTitle = it },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(inlineFocus)
                                        .onFocusChanged { inlineHasFocus = it.isFocused },
                                    textStyle = TextStyle(color = colors.content, fontSize = 17.sp),
                                    cursorBrush = SolidColor(list.color),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { addNextInlineReminder() }),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .clickable(interactionSource = null, indication = null) {
                                            val draft = buildInlineDraftReminder()
                                                ?: ListReminder(title = "", notes = inlineNotes.trim(), sectionId = sectionKey, flagged = inlineFlagged, dateEnabled = inlineDateEnabled)
                                            inlineTitle = ""
                                            inlineNotes = ""
                                            inlineFlagged = false
                                            inlineDateEnabled = false
                                            inlineLocationEnabled = false
                                            inlineEditing = false
                                            focusManager.clearFocus()
                                            edit(draft, sectionKey, openDetails = true)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ReminderInfoCircleIcon(tint = colors.content, size = 20.dp)
                                }
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 34.dp)) {
                                Box(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                                    if (inlineNotes.isEmpty()) {
                                        Text(
                                            text = androidx.compose.ui.res.stringResource(R.string.hint_add_note),
                                            color = colors.secondaryContent,
                                            fontSize = 14.sp,
                                        )
                                    }
                                    BasicTextField(
                                        value = inlineNotes,
                                        onValueChange = { inlineNotes = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        textStyle = TextStyle(color = colors.secondaryContent, fontSize = 14.sp),
                                        cursorBrush = SolidColor(list.color),
                                    )
                                }
                }
                                var composerQuickMenu by remember(sectionKey) { mutableStateOf<InlineQuickMenuType?>(null) }
                                var composerTagEditorOpen by remember(sectionKey) { mutableStateOf(false) }
                        val composerQuickMenuAnchors = remember { InlineQuickMenuType.entries.associateWith { io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState() } }
                                DisposableEffect(composerQuickMenu != null || composerTagEditorOpen) {
                                    val isOpen = composerQuickMenu != null || composerTagEditorOpen
                                    if (isOpen) quickMenuOpenCount++
                                    onDispose { if (isOpen) quickMenuOpenCount = (quickMenuOpenCount - 1).coerceAtLeast(0) }
                                }
                                ReminderInlineActionBar(
 menuAnchors = composerQuickMenuAnchors,
                                    dateEnabled = inlineDateEnabled,
                                    dateLabel = if (inlineDateEnabled) formatDateSubtitle(inlineDate) else null,
                                    timeEnabled = inlineTimeEnabled,
                                    timeLabel = if (inlineTimeEnabled) formatTimeSubtitle(inlineTime, is24Hour = android.text.format.DateFormat.is24HourFormat(context), locale = java.util.Locale.getDefault()) else null,
                                    urgent = inlineUrgent,
                                    repeatLabel = inlineRepeatPreset?.let { repeatPresetLabel(it, java.util.Locale.getDefault().language == "zh") },
                                    locationEnabled = inlineLocationEnabled,
                                    hasTags = inlineTags.isNotEmpty(),
                                    flagged = inlineFlagged,
                                    onDateClick = { composerQuickMenu = InlineQuickMenuType.Date },
                                    onTimeClick = { composerQuickMenu = InlineQuickMenuType.Time },
                                    onUrgentClick = { composerQuickMenu = InlineQuickMenuType.Urgent },
                                    onRepeatClick = { composerQuickMenu = InlineQuickMenuType.Repeat },
                                    onLocationClick = { composerQuickMenu = InlineQuickMenuType.Location },
                                    onTagsClick = { composerQuickMenu = InlineQuickMenuType.Tags },
                                    onFlagClick = { inlineFlagged = !inlineFlagged },
                                    onImageClick = { composerQuickMenu = InlineQuickMenuType.Photo },
                                )
                                ReminderInlineQuickMenu(
 menuAnchors = composerQuickMenuAnchors,
                                    menuType = composerQuickMenu,
                                    onDismiss = { composerQuickMenu = null },
                                    dateEnabled = inlineDateEnabled,
                                    timeEnabled = inlineTimeEnabled,
                                    urgent = inlineUrgent,
                                    repeatPreset = inlineRepeatPreset,
                                    locationEnabled = inlineLocationEnabled,
                                    locationName = inlineLocationName,
                                    existingTags = allAvailableTags,
                                    selectedTags = inlineTags,
                                    onSelectDate = { d ->
                                        if (d == null) { inlineDateEnabled = false; inlineTimeEnabled = false; inlineUrgent = false }
                                        else { inlineDate = d; inlineDateEnabled = true }
                                    },
                                    onOpenCustomDate = {
                                        val draft = buildInlineDraftReminder() ?: ListReminder(title = "", sectionId = sectionKey)
                                        inlineEditing = false
                                        edit(draft, sectionKey, openDetails = true)
                                    },
                                    onSelectTime = { t ->
                                        if (t == null) { inlineTimeEnabled = false; inlineUrgent = false }
                                        else { inlineTime = t; inlineTimeEnabled = true; inlineDateEnabled = true }
                                    },
                                    onOpenCustomTime = {
                                        val draft = buildInlineDraftReminder() ?: ListReminder(title = "", sectionId = sectionKey)
                                        inlineEditing = false
                                        edit(draft, sectionKey, openDetails = true)
                                    },
                                    onToggleUrgent = { u ->
                                        if (u && (!inlineDateEnabled || !inlineTimeEnabled)) {
                                            val targetDay = if (inlineDateEnabled) inlineDate else java.time.LocalDate.now()
                                            val next = nextWholeHourOnDay(targetDay)
                                            inlineDate = next.toLocalDate()
                                            inlineTime = next.toLocalTime()
                                            inlineDateEnabled = true
                                            inlineTimeEnabled = true
                                        }
                                        inlineUrgent = u
                                    },
                                    onSelectRepeat = { p -> inlineRepeatPreset = p },
                                    onOpenCustomRepeat = {
                                        val draft = buildInlineDraftReminder() ?: ListReminder(title = "", sectionId = sectionKey)
                                        inlineEditing = false
                                        edit(draft, sectionKey, openDetails = true)
                                    },
                                    onSelectLocation = { loc ->
                                        if (loc == null) { inlineLocationEnabled = false; inlineLocationName = "" }
                                        else { inlineLocationEnabled = true; inlineLocationName = loc }
                                    },
                                    onOpenCustomLocation = {
                                        val draft = buildInlineDraftReminder() ?: ListReminder(title = "", sectionId = sectionKey)
                                        inlineEditing = false
                                        edit(draft, sectionKey, openDetails = true)
                                    },
                                    onToggleTag = { tag ->
                                        inlineTags = if (tag in inlineTags) inlineTags - tag else inlineTags + tag
                                    },
                                    onSetTags = { inlineTags = it },
                                    onOpenAddTag = {
                                        val draft = buildInlineDraftReminder() ?: ListReminder(title = "", sectionId = sectionKey)
                                        inlineEditing = false
                                        edit(draft, sectionKey, openDetails = true)
                                    },
                                    onChoosePhoto = {
                                        val created = saveInline(clearState = true)
                                        if (created != null) {
                                            inlineImageTargetId = created.id
                                            inlinePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    },
                                    onTakePhoto = {
                                        val created = saveInline(clearState = true)
                                        if (created != null) {
                                            inlineImageTargetId = created.id
                                            inlineCameraLauncher.launch(null)
                                        }
                                    },
                                    onTagEditorVisibleChange = { composerTagEditorOpen = it },
                                )
                            }
                        }
                    } else if (!(!list.columns && list.sections.isEmpty() && showEmptyState && visible.none { !it.completed || effectiveShowCompleted || it.id in pendingCompletion })) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationY = bodyShift
                                }
                                .padding(horizontal = reminderRowInset)
                                .calendarChip(if (list.columns) colors.elevatedBackground else Color.Transparent, RoundedCornerShape(12.dp))
                                .clickable(enabled = !selecting, interactionSource = null, indication = null) {
                                    newSectionId = sectionKey
                                    activeInlineId = null
                                    inlineExiting = false
                                    inlineEditing = true
                                }
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReminderCircle(false, list.color, colors.secondaryContent, dotted = true)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                }
            }
            // Keep the divider outside the animated body: collapsing a section
            // should leave the line directly under its title, and expanding
            // should push it down together with the content.
            if (!list.columns && list.sections.isNotEmpty() && section != null) {
                val sepShift = if (reminderDrag?.id?.startsWith("section:") == true) secShift else footerShift
                Box(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = if (isDraggingThisSection) 0f else 1f
                            translationY = sepShift
                        }
                        .padding(horizontal = reminderRowInset)
                        .height(1.dp)
                        .background(colors.separator),
                )
            }
        }
    }
    @Composable fun completedContent() {
    if (showEmptyState && !inlineEditingActiveLocal && (list.sections.isEmpty() || query.isNotEmpty()) && visible.none { !it.completed || effectiveShowCompleted || it.id in pendingCompletion }) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    if (reminderDrag != null && !groupMode && !list.columns && !selecting && activeInlineId == null) {
                        reminderDrag.emptyListTargetRect = coords.boundsInRoot()
                    }
                }
                .padding(vertical = 120.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.copy_user_list_content_no_reminders),
                color = colors.secondaryContent,
                fontSize = 17.sp,
            )
        }
    }
    AnimatedVisibility(
        visible = effectiveShowCompleted || pendingCompletion.isNotEmpty(),
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = reminderRowInset).animateContentSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val displayCompletedCount = completed + pendingCompletion.count { id -> list.reminders.any { it.id == id && !it.completed } }
                    Text(
                        text = stringResource(
                            if (displayCompletedCount > 0) R.string.copy_completed_count_summary_with_separator else R.string.copy_completed_count_summary,
                            displayCompletedCount,
                        ),
                        color = colors.secondaryContent,
                        fontSize = 15.sp,
                    )
                    if (completed > 0) Box {
                        Text(
                            text = stringResource(R.string.action_clear),
                            color = if (selecting) colors.secondaryContent.copy(alpha = .5f) else Color(0xFFD07252),
                            fontSize = 15.sp,
                            modifier = Modifier
                                .glasmioMenuAnchor(clearAnchor, onOpenMenu = { if (!selecting) clearStep = 1 })
                                .clickable(enabled = !selecting, interactionSource = null, indication = null) { clearStep = 1 }
                                .padding(vertical = 2.dp),
                        )
                        GlasmioMenu(expanded = clearStep > 0, onExpandedChange = { if (!it) clearStep = 0 },
                            itemCount = 2, menuWidth = 240.dp, heightOverride = if (clearStep == 1) 114.dp else 140.dp,
                            menuAnchorState = clearAnchor, externalAnchorBounds = clearAnchor.bounds,
                            morphFromAnchor = true, expandFromAnchor = Alignment.End, anchor = {}) { _, close ->
                            Text(
                                if (clearStep == 1) stringResource(R.string.copy_user_list_content_clear_completed_reminders)
                                else if (completed == 1) stringResource(R.string.copy_user_list_content_one_completed_reminder_will_be_deleted_from_t)
                                else androidx.compose.ui.res.stringResource(R.string.copy_user_list_content_completed_reminders_will_be_deleted_from_this, "${completed}"),
                                color = colors.content, fontSize = 14.sp, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
                            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).height(42.dp)
                                .swipeActionSurface(colors.secondaryContent.copy(alpha = .2f), CircleShape)
                                .clickable(interactionSource = null, indication = null) {
                                    if (clearStep == 1) clearStep = 2 else {
                                        val removed = list.reminders.filter { it.completed }
                                        if (removed.isNotEmpty()) {
                                            onMoveToRecentlyDeleted(removed.map { list.id to it })
                                        }
                                        updateReminders(list.reminders.filterNot { it.completed })
                                        close(); clearStep = 0
                                    }
                                }, contentAlignment = Alignment.Center) {
                                Text(if (clearStep == 1) stringResource(R.string.copy_user_list_content_all_completed) else stringResource(R.string.copy_user_list_content_delete_reminder_c666e4e0c4), color = if (clearStep == 1) colors.content else colors.destructive)
                            }
                        }
                    }
                }
                if (groupShowCompleted == null) {
                    Text(
                        text = androidx.compose.ui.res.stringResource(if (list.showCompleted) R.string.copy_user_list_content_hide else R.string.copy_user_list_content_show),
                        color = Color(0xFFD07252),
                        fontSize = 15.sp,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            onChange(list.copy(showCompleted = !list.showCompleted))
                        },
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.separator))
            Spacer(Modifier.height(6.dp))
        }
    }
    }
    if (!groupMode) completedContent()
    val sections = list.sections + listOf<ListSection?>(null)
    if (list.columns) {
        val horizontalState = rememberScrollState()
        val viewportHeight = (LocalConfiguration.current.screenHeightDp - 220).coerceAtLeast(200).dp
        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = viewportHeight)
                    .horizontalScroll(horizontalState).padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                sections.forEach { section ->
                    androidx.compose.runtime.key(section?.id ?: "__others__") {
                        Column(Modifier.width(310.dp + reminderRowInset * 2)) { sectionContent(section) }
                    }
                }
            }
            if (horizontalState.maxValue > 0) {
                Canvas(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 4.dp).height(4.dp)) {
                    val viewport = horizontalState.viewportSize.toFloat()
                    val total = viewport + horizontalState.maxValue
                    val thumbWidth = (size.width * viewport / total).coerceIn(0f, size.width)
                    val offset = (size.width - thumbWidth) * horizontalState.value / horizontalState.maxValue
                    drawRoundRect(
                        color = Color.Gray.copy(alpha = .65f),
                        topLeft = Offset(offset, 0f),
                        size = androidx.compose.ui.geometry.Size(thumbWidth, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                    )
                }
            }
        }
    } else {
        sections.forEach { section ->
            androidx.compose.runtime.key(section?.id ?: "__others__") {
                sectionContent(section)
            }
        }
    }

    AnimatedVisibility(visible = pendingMoveSuggestion != null) {
        val suggestion = pendingMoveSuggestion
        if (suggestion != null) {
            val categoryLabel = stringResource(suggestion.targetCategory.titleRes)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .calendarChip(if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = SharedText.string(R.string.copy_user_list_content_move_to, "${suggestion.reminderTitle}", "${categoryLabel}"),
                    color = colors.content,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = SharedText.string(R.string.copy_user_list_content_move),
                    color = list.color,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        latestOnChange(groceryCoordinator.acceptMoveSuggestion(latestList, suggestion, isZh))
                        pendingMoveSuggestion = null
                    },
                )
                Text(
                    text = SharedText.string(R.string.copy_user_list_content_ignore),
                    color = colors.secondaryContent,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable { pendingMoveSuggestion = null },
                )
            }
        }
    }

    if (showBottomSpacer) Spacer(Modifier.height(100.dp))
    if (sheet == "reminder") ListEditorSheet(androidx.compose.ui.res.stringResource(R.string.entry_type_reminder), { sheet = null }, {
        val r = editing?.copy(title = title.trim(), notes = notes, dueAt = due, priority = priority, sectionId = sectionId)
            ?: ListReminder(title = title.trim(), notes = notes, dueAt = due, priority = priority, sectionId = sectionId)
        val current = latestList
        val nextList = if (editing == null) {
            val outcome = groceryCoordinator.addReminder(current, r, explicitSectionId = sectionId, isZh = isZh)
            if (outcome.moveSuggestion != null) pendingMoveSuggestion = outcome.moveSuggestion
            outcome.updatedList
        } else {
            groceryCoordinator.updateReminder(current, editing!!, r, isZh = isZh)
        }
        latestOnChange(nextList)
        sheet = null
    }, title.isNotBlank(), hasChanges = if (editing == null) title.isNotEmpty() || notes.isNotEmpty() || due != null || priority != 0 || sectionId != null else title != editing!!.title || notes != editing!!.notes || due != editing!!.dueAt || priority != editing!!.priority || sectionId != editing!!.sectionId) {
        GlasmioTextField(title, { title = it }, placeholder = stringResource(R.string.copy_user_list_content_title))
        GlasmioTextField(notes, { notes = it }, placeholder = stringResource(R.string.copy_user_list_content_notes))
        var duePickerOpen by remember { mutableStateOf(false) }
        ListAction(due?.let { DateFormat.getDateInstance().format(it) } ?: stringResource(R.string.copy_user_list_content_due_date), {
            duePickerOpen = !duePickerOpen
        })
        androidx.compose.animation.AnimatedVisibility(visible = duePickerOpen) {
            val currentLocal = remember(due) {
                due?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
                    ?: java.time.LocalDate.now()
            }
            ReminderCalendarGrid(
                selectedDate = currentLocal,
                onSelectDate = { picked ->
                    val cal = Calendar.getInstance().apply { set(picked.year, picked.monthValue - 1, picked.dayOfMonth, 23, 59, 0) }
                    due = cal.timeInMillis
                },
            )
        }
        if (due != null) ListAction(stringResource(R.string.copy_user_list_content_remove_date), { due = null })
        Text(stringResource(R.string.copy_user_list_content_priority), color = colors.secondaryContent)
        listOf(stringResource(R.string.copy_user_list_content_none), stringResource(R.string.copy_user_list_content_low), stringResource(R.string.copy_user_list_content_medium), stringResource(R.string.copy_user_list_content_high)).forEachIndexed { i, label ->
            ListAction((if (priority == i) "✓ " else "") + label, { priority = i })
        }
        Text(stringResource(R.string.copy_user_list_content_section), color = colors.secondaryContent)
        ListAction((if (sectionId == null) "✓ " else "") + stringResource(R.string.copy_user_list_content_others), { sectionId = null })
        list.sections.forEach { s -> ListAction((if (sectionId == s.id) "✓ " else "") + s.title, { sectionId = s.id }) }
        if (editing != null) ListAction(stringResource(R.string.copy_user_list_content_delete_reminder_c666e4e0c4), { selected = setOf(editing!!.id); sheet = "deleteSelected" }, true)
    }
    if (sheet == "section") ListEditorSheet(stringResource(R.string.copy_user_list_content_new_section), { sheet = null }, {
        onChange(list.copy(sections = if (editingSection == null) list.sections + ListSection(title = title.trim())
            else list.sections.map { if (it.id == editingSection) it.copy(title = title.trim()) else it })); editingSection = null; sheet = null
    }, title.isNotBlank(), hasChanges = title != (list.sections.firstOrNull { it.id == editingSection }?.title ?: "")) { GlasmioTextField(title, { title = it }, placeholder = stringResource(R.string.copy_user_list_content_section_title)) }
    if (sheet == "sections") ListEditorSheet(stringResource(R.string.copy_user_list_content_edit_sections), { sheet = null }, {
        val ids = draftSections.map { it.id }.toSet()
        onChange(list.copy(sections = draftSections, reminders = list.reminders.map { if (it.sectionId !in ids) it.copy(sectionId = null) else it })); sheet = null
    }, draftSections.all { it.title.isNotBlank() }, hasChanges = draftSections != list.sections) {
        GlasmioReorderableGroup(draftSections, { draftSections = it }, androidx.compose.ui.res.stringResource(R.string.edit_lists_drag_handle), stringResource(R.string.copy_user_list_content_move_up), stringResource(R.string.copy_user_list_content_move_down), framed = false, animateRowCorners = true) { s ->
            var focused by remember(s.id) { mutableStateOf(false) }
            GlasmioTextField(s.title, { value -> draftSections = draftSections.map { if (it.id == s.id) it.copy(title = value) else it } }, Modifier.weight(1f).onFocusChanged { focused = it.hasFocus }, showTopSeparator = false, trailing = {
                if (focused && s.title.isNotEmpty()) SfIcon("xmark.circle.fill", stringResource(R.string.action_clear), tint = colors.secondaryContent,
                    modifier = Modifier.size(22.dp).clickable(interactionSource = null, indication = null) { draftSections = draftSections.map { if (it.id == s.id) it.copy(title = "") else it } })
            })
        }
        if (draftSections.isEmpty()) Text(stringResource(R.string.copy_user_list_content_no_sections_reminders_stay_in_others), color = colors.secondaryContent)
    }
    if (sheet == "move") ListEditorSheet(stringResource(R.string.copy_user_list_content_move_reminders), { sheet = null }, { sheet = null }) {
        Text(stringResource(R.string.copy_user_list_content_to_section), color = colors.secondaryContent)
        (listOf<ListSection?>(null) + list.sections).forEach { s -> ListAction(s?.title ?: stringResource(R.string.copy_user_list_content_others), {
            updateReminders(list.reminders.map { if (it.id in selected) it.copy(sectionId = s?.id) else it }); selected = emptySet(); sheet = null
        }) }
        Text(stringResource(R.string.copy_user_list_content_to_list), color = colors.secondaryContent)
        allLists.filter { !it.isGroup && it.id != list.id }.forEach { target -> ListAction(target.name, { onMove(selected, target.id); selected = emptySet(); sheet = null }) }
    }
    if (sheet == "template") {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val imeVisible by remember(imeInsets, density) { derivedStateOf { imeInsets.getBottom(density) > 0 } }
    var wasImeVisible by remember { mutableStateOf(false) }
    var templateNameFocused by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (wasImeVisible && !imeVisible) focusManager.clearFocus()
        wasImeVisible = imeVisible
    }
    ListEditorSheet(stringResource(R.string.copy_user_list_content_save_as_template), { sheet = null }, {
        onTemplate(ListTemplate(name = title.trim(), color = list.color, icon = list.resolvedIcon(),
            reminders = list.reminders.filter { includeCompleted || !it.completed }.map { it.copy(completed = false) }, sections = list.sections)); sheet = null
    }, title.isNotBlank()) {
        GlasmioGroupedList {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(90.dp).calendarChip(list.color, CircleShape), contentAlignment = Alignment.Center) {
                    val iconName = list.resolvedIcon()
                    ListBadgeIcon(iconName, list.color, modifier = Modifier.size(42.dp))
                }
                Spacer(Modifier.height(20.dp))
                val fieldBg = if (colors.isDark) Color(0xFF636366).copy(alpha = 0.78f) else Color(0xFFD1D1D6).copy(alpha = 0.78f)
                Box(Modifier.fillMaxWidth().height(48.dp).calendarChip(fieldBg, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    BasicTextField(title, { title = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 44.dp).onFocusChanged { templateNameFocused = it.isFocused }, singleLine = true,
                        textStyle = TextStyle(color = list.color, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), cursorBrush = SolidColor(colors.accent))
                    if (title.isNotEmpty() && templateNameFocused && imeVisible) {
                        Canvas(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).size(20.dp)
                            .clickable(onClickLabel = stringResource(R.string.action_clear)) { title = "" }
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                            drawCircle(colors.secondaryContent)
                            val inset = size.width * 0.34f
                            val far = size.width - inset
                            val stroke = 2.dp.toPx()
                            drawLine(Color.Transparent, Offset(inset, inset), Offset(far, far), stroke,
                                cap = StrokeCap.Round, blendMode = BlendMode.Clear)
                            drawLine(Color.Transparent, Offset(far, inset), Offset(inset, far), stroke,
                                cap = StrokeCap.Round, blendMode = BlendMode.Clear)
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.copy_user_list_content_templates_use_copies_of_the_list_s_current_re), color = colors.secondaryContent, fontSize = 13.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 20.dp))
        if (completed > 0) {
            Spacer(Modifier.height(10.dp))
            GlasmioGroupedList {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.copy_user_list_content_include_completed_reminders), color = colors.content, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    GlasmioSwitch(includeCompleted, { includeCompleted = it })
                }
            }
            Text(androidx.compose.ui.res.pluralStringResource(R.plurals.copy_template_include_completed, completed, completed), color = colors.secondaryContent, fontSize = 13.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 20.dp))
        }
    }
    }
    val deleteSelected = sheet == "deleteSelected"
    GlasmioAlertDialog(visible = deleteSelected, onDismissRequest = { clearStep = 0; if (deleteSelected) sheet = null },
        title = if (clearStep == 1) stringResource(R.string.copy_user_list_content_clear_completed_reminders) else stringResource(R.string.copy_user_list_content_delete_reminders),
        message = if (clearStep == 1) stringResource(R.string.copy_user_list_content_all_completed_reminders_in_this_list) else stringResource(R.string.copy_user_list_delete_count, if (deleteSelected) selected.size else completed),
        buttons = listOf(GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { clearStep = 0; if (deleteSelected) sheet = null }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(if (clearStep == 1) stringResource(R.string.copy_user_list_content_all_completed) else stringResource(R.string.action_delete), {
                if (clearStep == 1) clearStep = 2 else {
                    val removed = list.reminders.filter { if (deleteSelected) it.id in selected else it.completed }
                    if (removed.isNotEmpty()) {
                        onMoveToRecentlyDeleted(removed.map { list.id to it })
                    }
                    updateReminders(list.reminders.filter { if (deleteSelected) it.id !in selected else !it.completed })
                    selected = emptySet(); clearStep = 0; sheet = null
                }
            }, GlasmioAlertButtonRole.Destructive)))

    var retainedDeleteReminder by remember(list.id) { mutableStateOf<ListReminder?>(null) }
    pendingDeleteReminder?.let { retainedDeleteReminder = it }
    val deleteTarget = retainedDeleteReminder
    val deleteSubtaskCount = deleteTarget?.subtasks?.size ?: 0
    GlasmioAlertDialog(
        visible = pendingDeleteReminder != null,
        onDismissRequest = { pendingDeleteReminder = null },
        title = stringResource(R.string.copy_user_list_content_delete_reminder),
        message = if (deleteSubtaskCount > 0) {
            androidx.compose.ui.res.pluralStringResource(
                R.plurals.copy_reminder_delete_with_subtasks, deleteSubtaskCount,
                deleteTarget?.title.orEmpty(), deleteSubtaskCount,
            )
        } else {
            androidx.compose.ui.res.stringResource(R.string.copy_user_list_content_are_you_sure_you_want_to_delete, "${deleteTarget?.title.orEmpty()}")
        },
        buttons = listOf(
            GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { pendingDeleteReminder = null }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(stringResource(R.string.action_delete), {
                deleteTarget?.let { rem ->
                    exitingDeleteIds = exitingDeleteIds + rem.id
                    completionScope.launch {
                        delay(240L)
                        val current = latestList
                        val updated = current.reminders.filterNot { it.id == rem.id }
                        ReminderAlarmScheduler.cancelReminder(context, rem.id)
                        rem.subtasks.forEach { ReminderAlarmScheduler.cancelReminder(context, it.id) }
                        onMoveToRecentlyDeleted(listOf(current.id to rem))
                        latestOnChange(current.copy(reminders = updated, count = updated.count { !it.completed }))
                        exitingDeleteIds = exitingDeleteIds - rem.id
                    }
                }
                pendingDeleteReminder = null
            }, GlasmioAlertButtonRole.Destructive),
        ),
    )
}

private fun printUserList(context: Context, list: UserList) {
    printUserLists(context, list.name, listOf(list), list.showCompleted)
}

internal fun printUserLists(
    context: Context,
    title: String,
    lists: List<UserList>,
    showCompletedOverride: Boolean? = null,
) {
    val isZh = java.util.Locale.getDefault().language == "zh"
    val othersLabel = SharedText.string(R.string.copy_user_list_content_others_0c019c0e88)
    val isGroupPrint = lists.size > 1
    val docAccent = if (lists.size == 1) lists.first().color else Color(0xFFD07252)

    val groups = lists.mapNotNull { list ->
        val includeCompleted = showCompletedOverride ?: list.showCompleted
        val sorted = sortedReminders(list).filter {
            it.isPrintable() && (includeCompleted || !it.completed)
        }
        val sections = (list.sections + listOf<ListSection?>(null)).mapNotNull { section ->
            val items = sorted.filter { it.sectionId == section?.id }.map { r ->
                PrintableItem(
                    reminder = r,
                    accentColor = list.color,
                )
            }
            if (items.isEmpty()) {
                null
            } else {
                val sectionTitle = when {
                    section != null -> section.title.takeIf { it.isNotBlank() }
                    list.sections.isNotEmpty() -> othersLabel
                    else -> null
                }
                PrintableSection(title = sectionTitle, items = items)
            }
        }
        if (sections.isEmpty()) {
            null
        } else {
            PrintableGroup(
                header = if (isGroupPrint) list.name else null,
                headerColor = if (isGroupPrint) list.color else null,
                sections = sections,
            )
        }
    }

    printDocument(
        context = context,
        document = PrintableDocument(
            title = title,
            accentColor = docAccent,
            groups = groups,
            showFlagIcon = true,
        ),
    )
}

@Composable
internal fun SubtaskUserListSheet(
    list: UserList,
    allLists: List<UserList>,
    onChange: (UserList) -> Unit,
    onMove: (Set<String>, String) -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
    onTemplate: (ListTemplate) -> Unit,
    sourceTemplate: ListTemplate? = null,
    onEditTemplate: () -> Unit = {},
    onShareTemplate: () -> Unit = {},
    onUpdateTemplateLink: () -> Unit = {},
    onSendTemplateLink: () -> Unit = {},
    onStopSharingTemplate: ((Boolean) -> Unit) -> Unit = {},
    onNewListFromTemplate: () -> Unit = {},
    onDeleteTemplate: () -> Unit = {},
    onRequestReminderEditor: (ListReminder?, String?, Boolean) -> Unit,
    onMoveToRecentlyDeleted: (List<Pair<String?, ListReminder>>) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val collapseState = rememberGlasmioHeaderCollapseState(
        listState,
        animationSpec = spring(dampingRatio = .92f, stiffness = 380f),
    )
    val topBarBlurProgress = rememberGlasmioHeaderScrollEdge(listState)
    var addRequest by remember(list.id) { mutableIntStateOf(0) }
    var menuOpen by remember(list.id) { mutableStateOf(false) }
    val menuAnchor = rememberGlasmioMenuAnchorState()
    var templateMenuOpen by remember(list.id) { mutableStateOf(false) }
    val templateMenuAnchor = rememberGlasmioMenuAnchorState()
    val selection = remember(list.id) { ReminderSelection() }
    var inlineEditingActive by remember(list.id) { mutableStateOf(false) }
    var inlineDoneRequest by remember(list.id) { mutableIntStateOf(0) }

    val headerTitle = if (selection.active) {
        if (selection.selected.isNotEmpty()) {
            androidx.compose.ui.res.stringResource(R.string.copy_user_list_content_selected, "${selection.selected.size}")
        } else {
            stringResource(R.string.copy_user_list_content_select_reminders)
        }
    } else list.name

    GlasmioBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        title = headerTitle,
        showGrabber = false,
        topBarBlurProgress = topBarBlurProgress,
        topBar = {
            GlasmioSheetTopToolbar(
                title = headerTitle,
                collapseProgressProvider = { collapseState.value },
                navigation = null,
                actions = {
                    if (!selection.active) {
                        GlasmioIconButton(
                            onClick = { menuOpen = true },
                            style = GlassSurfaceStyle.Navigation,
                            size = 44.dp,
                            modifier = Modifier.glasmioMenuAnchor(menuAnchor, onOpenMenu = { menuOpen = true }),
                        ) {
                            SfIcon("ellipsis", stringResource(R.string.copy_user_list_content_options), tint = colors.content, modifier = Modifier.size(20.dp))
                        }
                    }
                    ConfirmationIconButton(
                        onClick = {
                            if (selection.active) {
                                selection.finish()
                            } else if (inlineEditingActive) {
                                inlineDoneRequest++
                            } else {
                                scope.launch { sheetState.hide() }
                            }
                        },
                        size = 44.dp) {
                        SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                },
            )
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            androidx.compose.foundation.lazy.LazyColumn(
                state = listState,
                flingBehavior = rememberIosFlingBehavior(),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = reminderEditorPageInset,
                    end = reminderEditorPageInset,
                    top = LocalGlasmioSheetContentPadding.current.calculateTopPadding() + 8.dp,
                    bottom = 96.dp,
                ),
            ) {
                item(key = "subtask-sheet-header") {
                    Text(
                        text = headerTitle,
                        color = list.color,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = reminderRowInset)
                            .padding(bottom = 8.dp),
                    )
                }
                item(key = "subtask-sheet-content") {
                    UserListContent(
                        list = list,
                        allLists = allLists,
                        onChange = onChange,
                        onMove = onMove,
                        onInfo = onInfo,
                        onDelete = onDelete,
                        menuOpen = menuOpen,
                        menuAnchor = menuAnchor,
                        onCloseMenu = { menuOpen = false },
                        addRequest = addRequest,
                        searchRequest = 0,
                        onTemplate = onTemplate,
                        selection = selection,
                        templateMenuOpen = templateMenuOpen && sourceTemplate != null,
                        templateMenuAnchor = templateMenuAnchor,
                        onCloseTemplateMenu = { templateMenuOpen = false },
                        onEditTemplate = {
                            templateMenuOpen = false
                            onEditTemplate()
                        },
                        onNewListFromTemplate = {
                            templateMenuOpen = false
                            onNewListFromTemplate()
                        },
                        onDeleteTemplate = {
                            templateMenuOpen = false
                            onDeleteTemplate()
                        },
                        onRequestReminderEditor = onRequestReminderEditor,
                        inlineDoneRequest = inlineDoneRequest,
                        onInlineEditingChange = { inlineEditingActive = it },
                        onMoveToRecentlyDeleted = onMoveToRecentlyDeleted,
                    )
                }
            }

            if (!selection.active && !inlineEditingActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 20.dp)
                        .navigationBarsPadding(),
                ) {
                    GlasmioIconButton(
                        onClick = { addRequest++ },
                        emphasis = GlassEmphasis.Prominent,
                        navigationSurfaceColor = list.color,
                        size = 54.dp,
                    ) {
                        SfIcon("plus", stringResource(R.string.copy_user_list_content_add_reminder), tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }

            SelectionToolbarOverlay(
                selection = selection,
                currentRoute = null,
                userLists = allLists,
                onChangeList = onChange,
                onMoveToList = onMove,
                modifier = Modifier.align(Alignment.BottomCenter),
                activeListOverride = list,
                onMoveToRecentlyDeleted = onMoveToRecentlyDeleted,
            )
        }
    }
}
