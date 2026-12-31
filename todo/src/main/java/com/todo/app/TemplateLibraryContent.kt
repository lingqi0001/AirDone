package com.todo.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.icons.SfIcon
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionGroup
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge
import io.github.neoruaa.glasmio.ui.*

@Composable internal fun TemplateLibraryContent(templates: List<ListTemplate>, onUse: (ListTemplate) -> Unit,
    onChange: (List<ListTemplate>) -> Unit, modifier: Modifier = Modifier, isEditing: Boolean = false) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    remember(context) { SharedTemplateStore.initialize(context) }
    var editing by remember { mutableStateOf<ListTemplate?>(null) }
    var deleting by remember { mutableStateOf<ListTemplate?>(null) }
    var sharingTemplate by remember { mutableStateOf<ListTemplate?>(null) }
    var showShareAccountSheet by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ListTemplate?>(null) }
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var swipedTemplateId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(isEditing) { if (isEditing) swipedTemplateId = null }
    val editProgress by animateFloatAsState(if (isEditing) 1f else 0f, animationSpec = spring(dampingRatio = .88f, stiffness = 380f), label = "templateEditTransition")
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 40.dp)) {
        if (templates.isEmpty()) {
            CalendarText(androidx.compose.ui.res.stringResource(R.string.no_templates), color = colors.secondaryContent, fontSize = 17.sp, modifier = Modifier.padding(vertical = 48.dp))
        } else {
            Box(Modifier.fillMaxWidth()) {
            androidx.compose.animation.AnimatedVisibility(visible = isEditing, enter = fadeIn(), exit = fadeOut()) {
            GlasmioReorderableGroup(templates, onChange, androidx.compose.ui.res.stringResource(R.string.edit_lists_drag_handle), stringResource(R.string.copy_template_library_content_move_up), stringResource(R.string.copy_template_library_content_move_down), modifier = Modifier.cardClip(RoundedCornerShape(26.dp)), rowHeight = 56.dp, dividerStartInset = 96.dp, handleReveal = editProgress) { template ->
                val deleteDescription = stringResource(R.string.copy_template_library_content_delete_template) + ": " + template.name
                Box(Modifier.padding(end = 16.dp).size(22.dp).graphicsLayer { alpha = editProgress.coerceIn(0f, 1f); translationX = (editProgress - 1f) * 38.dp.toPx() }.calendarChip(Color(0xFFFF3B30), CircleShape)
                    .semantics { contentDescription = deleteDescription }
                    .clickable { deleting = template }, contentAlignment = Alignment.Center) {
                    SfIcon("minus", null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
                Box(Modifier.graphicsLayer { translationX = (editProgress - 1f) * 38.dp.toPx() }) { TemplateIcon(template) }
                CalendarText(template.name, color = colors.content, fontSize = 17.sp, maxLines = 1, modifier = Modifier.weight(1f).graphicsLayer { translationX = (editProgress - 1f) * 38.dp.toPx() }.padding(start = 16.dp))
            }
            }
            androidx.compose.animation.AnimatedVisibility(visible = !isEditing, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxWidth().reminderGroupedCard(Modifier.clip(RoundedCornerShape(26.dp)).background(colors.elevatedBackground))) {
                templates.forEachIndexed { index, template ->
                    key(template.id) {
                        var infoMenuOpen by remember { mutableStateOf(false) }
                        var manageLinkExpanded by remember { mutableStateOf(false) }
                        var pendingAction by remember { mutableStateOf<String?>(null) }
                        val infoAnchor = rememberGlasmioMenuAnchorState()
                        val shareState = SharedTemplateStore.states[template.id]
                        val isShared = shareState?.isShared == true
                        val canUpdateLink = isShared && shareState != null &&
                            BackupCodec.templateDigest(template) != shareState.lastSyncedDigest
                        SwipeableListRow(
                            id = template.id,
                            activeId = swipedTemplateId,
                            onActivate = { swipedTemplateId = it },
                            onPin = {}, onInfo = {},
                            onDelete = { swipedTemplateId = null; deleting = template },
                            enabled = true, pinEnabled = false, height = 56.dp,
                            templateDeleteLabel = stringResource(R.string.copy_template_library_content_delete_template),
                        ) {
                            Row(Modifier.fillMaxWidth().height(56.dp).clickable(interactionSource = null, indication = null) {
                                if (swipedTemplateId != null) swipedTemplateId = null else {
                                    selected = template
                                    name = TextFieldValue(template.name, selection = TextRange(0, template.name.length))
                                }
                            }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                                TemplateIcon(template, isShared = isShared)
                                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                                    CalendarText(template.name, color = colors.content, fontSize = 17.sp, maxLines = 1)
                                    if (isShared) {
                                        Text(
                                            text = stringResource(R.string.share_template_shared_subtitle),
                                            color = colors.secondaryContent,
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                                Box {
                                    val infoDescription = stringResource(R.string.copy_template_library_content_template_info)
                                    Box(
                                        Modifier.size(24.dp)
                                            .semantics { contentDescription = infoDescription }
                                            .glasmioMenuAnchor(infoAnchor, onOpenMenu = { swipedTemplateId = null; manageLinkExpanded = false; infoMenuOpen = true })
                                            .clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = infoDescription) {
                                                swipedTemplateId = null; manageLinkExpanded = false; infoMenuOpen = true
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) { TemplateInfoIcon(colors.accent) }
                                    GlasmioMenu(
                                        expanded = infoMenuOpen,
                                        onExpandedChange = {
                                            infoMenuOpen = it
                                            if (!it) manageLinkExpanded = false
                                        },
                                        itemCount = if (isShared && manageLinkExpanded) 5 else 3,
                                        menuAnchorState = infoAnchor,
                                        externalAnchorBounds = infoAnchor.bounds,
                                        expandFromAnchor = Alignment.End,
                                        onClosed = {
                                            when (pendingAction) {
                                                "edit" -> editing = template
                                                "share" -> sharingTemplate = template
                                                "send_link" -> {
                                                    val url = shareState?.url.orEmpty()
                                                    if (url.isNotBlank()) {
                                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                        clipboard.setPrimaryClip(ClipData.newPlainText("Template Link", url))
                                                        Toast.makeText(context, context.getString(R.string.share_template_link_copied), Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                "update_link" -> {
                                                    val account = AccountSessionStore.current
                                                    if (account == null) {
                                                        showShareAccountSheet = true
                                                    } else if (shareState != null) {
                                                        scope.launch {
                                                            runCatching {
                                                                PocketBaseTemplateShareApi.shareOrUpdateTemplate(
                                                                    context = context,
                                                                    rawSession = account,
                                                                    template = template,
                                                                    config = shareState.config,
                                                                    existingState = shareState,
                                                                )
                                                                Toast.makeText(context, context.getString(R.string.share_template_link_updated), Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    }
                                                }
                                                "stop_sharing" -> {
                                                    if (shareState != null) {
                                                        scope.launch {
                                                            runCatching {
                                                                PocketBaseTemplateShareApi.stopSharing(context, AccountSessionStore.current, shareState)
                                                            }
                                                        }
                                                    }
                                                }
                                                "delete" -> deleting = template
                                            }
                                            pendingAction = null
                                            manageLinkExpanded = false
                                        },
                                        anchor = {},
                                    ) { menuBackdrop, close ->
                                        GlasmioMenuItem(title = stringResource(R.string.copy_template_library_content_edit_template), icon = { TemplatePencilIcon(colors.content) }, backdrop = menuBackdrop, onClick = { pendingAction = "edit"; close() })
                                        if (!isShared) {
                                            GlasmioMenuItem(
                                                title = stringResource(R.string.share_template_title),
                                                icon = { SfIcon("square.and.arrow.up", null, tint = colors.content) },
                                                backdrop = menuBackdrop,
                                                onClick = { pendingAction = "share"; close() },
                                            )
                                            GlasmioMenuItem(title = stringResource(R.string.copy_template_library_content_delete_template), icon = { ListMenuOutlineIcon(ListMenuIcon.Delete) }, destructive = true, backdrop = menuBackdrop, onClick = { pendingAction = "delete"; close() })
                                        } else {
                                            GlasmioMenuItem(
                                                title = stringResource(R.string.share_template_manage_link),
                                                icon = { SfIcon("link", null, tint = colors.content) },
                                                trailing = {
                                                    SfIcon(
                                                        if (manageLinkExpanded) "chevron.down" else "chevron.forward",
                                                        null,
                                                        tint = colors.secondaryContent,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                },
                                                backdrop = menuBackdrop,
                                                onClick = { manageLinkExpanded = !manageLinkExpanded },
                                            )
                                            if (manageLinkExpanded) {
                                                GlasmioMenuItem(
                                                    title = stringResource(R.string.share_template_update_link),
                                                    icon = { SfIcon("arrow.triangle.2.circlepath", null, tint = if (canUpdateLink) colors.content else colors.secondaryContent.copy(alpha = 0.45f)) },
                                                    enabled = canUpdateLink,
                                                    backdrop = menuBackdrop,
                                                    onClick = { pendingAction = "update_link"; close() },
                                                )
                                                GlasmioMenuItem(
                                                    title = stringResource(R.string.share_template_send_link),
                                                    icon = { SfIcon("square.and.arrow.up", null, tint = colors.content) },
                                                    backdrop = menuBackdrop,
                                                    onClick = { pendingAction = "send_link"; close() },
                                                )
                                                GlasmioMenuItem(
                                                    title = stringResource(R.string.share_stop_sharing),
                                                    icon = { SfIcon("xmark.circle", null, tint = Color(0xFFFF453A)) },
                                                    destructive = true,
                                                    backdrop = menuBackdrop,
                                                    onClick = { pendingAction = "stop_sharing"; close() },
                                                )
                                            } else {
                                                GlasmioMenuItem(title = stringResource(R.string.copy_template_library_content_delete_template), icon = { ListMenuOutlineIcon(ListMenuIcon.Delete) }, destructive = true, backdrop = menuBackdrop, onClick = { pendingAction = "delete"; close() })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (index < templates.lastIndex) {
                        if (reminderPixelOn()) Box(Modifier.fillMaxWidth().height(2.dp)
                            .glasmioGroupedListSeparator(colors.secondaryContent.copy(alpha = .25f), horizontalInset = 20.dp))
                        else Box(Modifier.padding(start = 68.dp, end = 20.dp).fillMaxWidth().height(0.5.dp).background(colors.secondaryContent.copy(alpha = .25f)))
                    }
                }
            }
            }
            }
            if (!isEditing) Text(stringResource(R.string.copy_template_library_content_select_a_template_to_create_a_list), color = colors.secondaryContent, fontSize = 13.sp, modifier = Modifier.padding(start = 20.dp, top = 8.dp))
        }
    }
    GlasmioAlertDialog(visible = selected != null, onDismissRequest = { selected = null }, title = stringResource(R.string.copy_template_library_content_name_list),
        buttons = listOf(
            GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { selected = null }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(stringResource(R.string.copy_template_library_content_create), { selected?.let { if (name.text.isNotBlank()) { onUse(it.copy(name = name.text.trim())); selected = null } } }, enabled = name.text.isNotBlank())
        )) {
        val nameFocusRequester = remember { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            withFrameNanos { }
            nameFocusRequester.requestFocus()
            keyboardController?.show()
        }
        GlasmioAlertFieldGroup { GlasmioAlertTextField(name, { name = it }, modifier = Modifier.focusRequester(nameFocusRequester), placeholder = stringResource(R.string.copy_template_library_content_list_name)) }
    }
    editing?.let { template ->
        TemplateEditorSheet(template,
            onSave = { updated ->
                onChange(templates.map { if (it.id == updated.id) updated else it })
                editing = null
            },
            onCancel = { editing = null },
            onDelete = { deleting = template },
            onCreateList = { created ->
                onChange(templates.map { if (it.id == created.id) created else it })
                editing = null
                onUse(created)
            })
    }
    GlasmioAlertDialog(visible = deleting != null, onDismissRequest = { deleting = null },
        title = androidx.compose.ui.res.stringResource(R.string.copy_template_library_content_delete_the_template, "${deleting?.name.orEmpty()}"),
        buttons = listOf(
            GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { deleting = null }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(stringResource(R.string.action_delete), {
                val id = deleting?.id; onChange(templates.filter { it.id != id }); deleting = null
                if (editing?.id == id) editing = null
            }, GlasmioAlertButtonRole.Destructive)))
    ShareTemplateSheet(
        visible = sharingTemplate != null,
        template = sharingTemplate,
        account = AccountSessionStore.current,
        onDismiss = { sharingTemplate = null },
        onOpenAccountSheet = { showShareAccountSheet = true },
    )
    AccountSheet(
        visible = showShareAccountSheet,
        account = AccountSessionStore.current,
        onDismiss = { showShareAccountSheet = false },
        onAccountChanged = { AccountSessionStore.current = it },
    )
}

/** Shared template editor, used by the template library and the list-detail template menu. */
@Composable internal fun TemplateEditorSheet(
    template: ListTemplate,
    onSave: (ListTemplate) -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onCreateList: ((ListTemplate) -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val topBarBlurProgress = rememberGlasmioHeaderScrollEdge(listState)
    var current by remember(template.id) { mutableStateOf(ListTemplateStore.instantiate(template)) }
    var add by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val menuAnchor = rememberGlasmioMenuAnchorState()
    val selection = remember(template.id) { ReminderSelection() }
    var inlineEditingActive by remember { mutableStateOf(false) }
    var inlineDoneRequest by remember { mutableIntStateOf(0) }
    var showTemplateInfo by remember { mutableStateOf(false) }
    var showCreateListDialog by remember { mutableStateOf(false) }
    var createListName by remember { mutableStateOf(TextFieldValue("")) }
    var pendingSave by remember { mutableStateOf<ListTemplate?>(null) }
    var pendingCreateList by remember { mutableStateOf<ListTemplate?>(null) }

    fun snapshotTemplate(): ListTemplate = template.copy(
        name = current.name.trim(),
        color = current.color,
        icon = current.icon,
        reminders = current.reminders.map { it.copy(completed = false) },
        sections = current.sections,
    )

    val sortLabel = when (current.sort) {
        "due" -> stringResource(R.string.copy_template_library_content_due_date)
        "created" -> stringResource(R.string.copy_template_library_content_creation_date)
        "priority" -> stringResource(R.string.copy_template_library_content_priority)
        "title" -> stringResource(R.string.copy_template_library_content_title)
        else -> stringResource(R.string.copy_template_library_content_manual)
    }
    val templateMenuItems = listOf(
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_template_library_content_show_template_info),
            icon = { SfIcon("pencil", null, tint = colors.content, modifier = Modifier.size(20.dp)) },
            onClick = { showTemplateInfo = true },
        ),
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_template_library_content_create_list_from_template),
            icon = { SfIcon("plus", null, tint = colors.content, modifier = Modifier.size(20.dp)) },
            onClick = {
                val n = current.name.trim()
                createListName = TextFieldValue(n, selection = TextRange(0, n.length))
                showCreateListDialog = true
            },
        ),
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_template_library_content_select_reminders),
            icon = { MenuCheckCircleIcon(colors.content) },
            onClick = { selection.active = true },
        ),
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_template_library_content_new_section),
            icon = { SfIcon("text.badge.plus", null, tint = colors.content, modifier = Modifier.size(20.dp)) },
            onClick = {
                val newSec = ListSection(title = "")
                current = current.copy(sections = current.sections + newSec)
                selection.editingSectionId = newSec.id
            },
        ),
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_template_library_content_sort_by),
            icon = { MenuSortIcon(colors.content) },
            subtitle = sortLabel,
            children = listOf(
                "manual" to stringResource(R.string.copy_template_library_content_manual),
                "due" to stringResource(R.string.copy_template_library_content_due_date),
                "created" to stringResource(R.string.copy_template_library_content_creation_date),
                "priority" to stringResource(R.string.copy_template_library_content_priority),
                "title" to stringResource(R.string.copy_template_library_content_title),
            ).map { (id, label) ->
                GlasmioCascadingMenuItem(
                    title = label,
                    systemName = if (current.sort == id) "checkmark" else null,
                    onClick = { current = current.copy(sort = id) },
                )
            } + if (current.sort != "manual") listOf(
                GlasmioCascadingMenuItem(
                    title = stringResource(R.string.copy_template_library_content_reverse_order),
                    separatorBefore = true,
                    onClick = { current = current.copy(ascending = !current.ascending) },
                ),
            ) else emptyList(),
        ),
        GlasmioCascadingMenuItem(
            title = stringResource(R.string.copy_template_library_content_delete_template),
            icon = { MenuTrashIcon(colors.destructive) },
            destructive = true,
            separatorBefore = true,
            onClick = onDelete,
        ),
    )

    val headerTitle = if (selection.active) {
        if (selection.selected.isNotEmpty()) {
            androidx.compose.ui.res.stringResource(R.string.copy_template_library_content_selected, "${selection.selected.size}")
        } else {
            stringResource(R.string.copy_template_library_content_select_reminders)
        }
    } else current.name

    GlasmioBottomSheet(
        onDismissRequest = {
            val created = pendingCreateList
            val saved = pendingSave
            when {
                created != null -> onCreateList?.invoke(created)
                saved != null -> onSave(saved)
                else -> onCancel()
            }
        },
        sheetState = sheetState,
        title = headerTitle,
        showGrabber = false,
        topBarBlurProgress = topBarBlurProgress,
        topBar = {
            GlasmioSheetTopToolbar(
                title = if (topBarBlurProgress > 0.5f) headerTitle else "",
                navigation = null,
                actions = {
                    if (!selection.active) {
                        GlasmioIconButton(
                            onClick = { menu = true },
                            style = GlassSurfaceStyle.Navigation,
                            size = 44.dp,
                            modifier = Modifier.glasmioMenuAnchor(menuAnchor, onOpenMenu = { menu = true }),
                        ) {
                            SfIcon("ellipsis", stringResource(R.string.copy_template_library_content_options), tint = colors.content, modifier = Modifier.size(20.dp))
                        }
                    }
                    ConfirmationIconButton(
                        onClick = {
                            if (selection.active) {
                                selection.finish()
                            } else if (inlineEditingActive) {
                                inlineDoneRequest++
                            } else if (current.name.isNotBlank()) {
                                pendingSave = snapshotTemplate()
                                scope.launch { sheetState.hide() }
                            }
                        },
                        enabled = selection.active || inlineEditingActive || current.name.isNotBlank(),
                        size = 44.dp) {
                        SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                },
            )
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                flingBehavior = rememberIosFlingBehavior(),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = LocalGlasmioSheetContentPadding.current.calculateTopPadding() + 8.dp,
                    bottom = 96.dp,
                ),
            ) {
                item(key = "template-header") {
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        ReminderHeaderText(
                            text = headerTitle,
                            color = current.color,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (!selection.active) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.copy_template_library_content_template),
                                color = colors.secondaryContent,
                                fontSize = 15.sp,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        if (reminderPixelOn()) Box(Modifier.fillMaxWidth().height(2.dp).glasmioGroupedListSeparator(colors.separator))
                        else Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.separator))
                    }
                }
                item(key = "template-content") {
                    UserListContent(
                        list = current,
                        allLists = emptyList(),
                        onChange = { current = it },
                        onMove = { _, _ -> },
                        onInfo = { showTemplateInfo = true },
                        onDelete = onDelete,
                        menuOpen = false,
                        menuAnchor = menuAnchor,
                        onCloseMenu = { menu = false },
                        addRequest = add,
                        searchRequest = 0,
                        onTemplate = {},
                        selection = selection,
                        inlineDoneRequest = inlineDoneRequest,
                        onInlineEditingChange = { inlineEditingActive = it },
                    )
                }
            }

            if (!selection.active && !inlineEditingActive && !showCreateListDialog) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 20.dp)
                        .navigationBarsPadding(),
                ) {
                    GlasmioIconButton(
                        onClick = { add++ },
                        emphasis = GlassEmphasis.Prominent,
                        navigationSurfaceColor = current.color,
                        size = 54.dp,
                    ) {
                        SfIcon("plus", stringResource(R.string.copy_template_library_content_add_reminder), tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }

            SelectionToolbarOverlay(
                selection = selection,
                currentRoute = null,
                userLists = emptyList(),
                onChangeList = { current = it },
                onMoveToList = { _, _ -> },
                modifier = Modifier.align(Alignment.BottomCenter),
                activeListOverride = current,
            )
        }

        if (menu) {
            GlasmioCascadingMenu(
                anchorBounds = menuAnchor.bounds,
                items = templateMenuItems,
                title = stringResource(R.string.copy_template_library_content_template_options),
                expandedDescription = "",
                collapsedDescription = "",
                onDismiss = { menu = false },
                menuAnchorState = menuAnchor,
                useAccentIcons = false,
            )
        }
    }

    NewListSheet(
        visible = showTemplateInfo,
        editingList = current,
        titleOverride = stringResource(R.string.copy_template_library_content_template_info),
        onDismissRequest = { showTemplateInfo = false },
        onConfirm = { updatedName, updatedColor, updatedIcon, updatedType ->
            current = current.copy(name = updatedName, color = updatedColor, icon = updatedIcon, listType = updatedType)
            showTemplateInfo = false
        },
    )

    GlasmioAlertDialog(
        visible = showCreateListDialog,
        onDismissRequest = { showCreateListDialog = false },
        title = stringResource(R.string.copy_template_library_content_name_list),
        buttons = listOf(
            GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { showCreateListDialog = false }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.copy_template_library_content_create),
                onClick = {
                    val trimmed = createListName.text.trim()
                    if (trimmed.isNotEmpty()) {
                        val saved = snapshotTemplate()
                        showCreateListDialog = false
                        pendingCreateList = saved.copy(name = trimmed)
                        scope.launch { sheetState.hide() }
                    }
                },
                enabled = createListName.text.isNotBlank(),
            ),
        ),
    ) {
        val nameFocusRequester = remember { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            withFrameNanos { }
            nameFocusRequester.requestFocus()
            keyboardController?.show()
        }
        GlasmioAlertFieldGroup {
            GlasmioAlertTextField(createListName, { createListName = it }, modifier = Modifier.focusRequester(nameFocusRequester), placeholder = stringResource(R.string.copy_template_library_content_list_name))
        }
    }
}

@Composable private fun TemplateIcon(template: ListTemplate, isShared: Boolean = false) {
    Box(Modifier.size(32.dp)) {
        Box(Modifier.matchParentSize().calendarChip(template.color, CircleShape), contentAlignment = Alignment.Center) {
            if (reminderPixelOn()) PixelSymbol(template.icon, Color.White, rows = 10, cell = 1.5.dp)
            else SfIcon(template.icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        if (isShared) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(14.dp)
                    .calendarChip(Color(0xFF0A84FF), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon("cloud.fill", null, tint = Color.White, modifier = Modifier.size(8.dp))
            }
        }
    }
}

@Composable private fun TemplateInfoIcon(color: Color) {
    if (reminderPixelOn()) {
        PixelSymbol("info.circle", color, rows = 11, cell = 1.75.dp)
        return
    }
    Canvas(Modifier.size(22.dp)) {
        val u = size.width / 24f
        drawCircle(color, radius = 10f * u, style = Stroke(1.7f * u))
        drawCircle(color, radius = 1.15f * u, center = Offset(12f * u, 7f * u))
        drawLine(color, Offset(12f * u, 10f * u), Offset(12f * u, 16.8f * u), 1.8f * u, cap = StrokeCap.Round)
    }
}

@Composable private fun TemplatePencilIcon(color: Color) {
    if (reminderPixelOn()) {
        PixelSymbol("pencil", color, rows = 11, cell = 1.75.dp)
        return
    }
    Canvas(Modifier.size(20.dp)) {
        val u = size.width / 24f
        rotate(45f) {
            drawRoundRect(color, topLeft = Offset(9f * u, 2f * u), size = Size(6f * u, 4f * u), cornerRadius = CornerRadius(1.5f * u))
            val body = Path().apply {
                moveTo(9f * u, 7f * u); lineTo(15f * u, 7f * u)
                lineTo(15f * u, 17f * u); lineTo(12f * u, 22f * u)
                lineTo(9f * u, 17f * u); close()
            }
            drawPath(body, color)
        }
    }
}
