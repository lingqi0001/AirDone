package com.moss.notes
import com.moss.notes.ui.localizedTitle

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import org.json.JSONObject
import androidx.navigation3.runtime.NavEntry
import com.moss.notes.data.FolderDisplayPrefs
import com.moss.notes.data.NoteAccountType
import com.moss.notes.data.NoteItemModel
import com.moss.notes.data.NotesRepository
import com.moss.notes.data.NotesRoute
import com.moss.notes.sync.ICloudSyncScheduler
import com.moss.notes.theme.NotesTheme
import com.moss.notes.ui.FoldersHomeScreen
import com.moss.notes.ui.ICloudAccountSheet
import com.moss.notes.ui.ICloudNotesOnboardingPrefs
import com.moss.notes.ui.ICloudNotesOnboardingScreen
import com.moss.notes.ui.MoveNoteSheet
import com.moss.notes.ui.NoteDetailScreen
import com.moss.notes.ui.NoteSelectionBarState
import com.moss.notes.ui.AttachmentDragController
import com.moss.notes.ui.GlobalAttachmentDragOverlay
import com.moss.notes.ui.NotesBottomSearchBar
import com.moss.notes.ui.NotesIconResolver
import com.moss.notes.ui.NotesListScreen
import com.moss.notes.ui.NotesSettingsSheet
import com.moss.notes.ui.NotesThemeMode
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavDisplay
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavHeaderMotion

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.util.Locale

private const val UI_PREFS_NAME = "notes_ui_prefs"
private const val KEY_THEME_MODE = "theme_mode"

class MainActivity : ComponentActivity() {
    private var systemUiMode by mutableStateOf<Int?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageStore.wrapContext(newBase))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemUiMode = newConfig.uiMode
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val rawConfig = LocalConfiguration.current
            val effectiveConfig = remember(rawConfig, systemUiMode) {
                Configuration(rawConfig).apply {
                    systemUiMode?.let { uiMode = it }
                }
            }
            var appLanguage by remember { mutableStateOf(AppLanguageStore.load(this)) }
            val targetLocale = remember(appLanguage) {
                AppLanguageStore.resolveLocale(appLanguage).also { Locale.setDefault(it) }
            }
            val localizedConfiguration = remember(effectiveConfig, targetLocale) {
                Configuration(effectiveConfig).apply {
                    setLocale(targetLocale)
                    setLocales(LocaleList(targetLocale))
                }
            }
            val localizedContext = remember(this, targetLocale, localizedConfiguration) {
                AppLanguageStore.createLocalizedContext(this, targetLocale, localizedConfiguration)
            }
            val languageController = remember(appLanguage) {
                AppLanguageController(
                    current = appLanguage,
                    setLanguage = { selected ->
                        if (selected != appLanguage) {
                            AppLanguageStore.save(this@MainActivity, selected)
                            Locale.setDefault(AppLanguageStore.resolveLocale(selected))
                            appLanguage = selected
                        }
                    },
                )
            }

            val uiPrefs = remember(this) { getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE) }
            var themeMode by remember {
                mutableStateOf(NotesThemeMode.of(uiPrefs.getString(KEY_THEME_MODE, null)))
            }
            val systemDark = (effectiveConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val darkTheme = when (themeMode) {
                NotesThemeMode.SYSTEM -> systemDark
                NotesThemeMode.LIGHT -> false
                NotesThemeMode.DARK -> true
            }
            val rootView = LocalView.current
            LaunchedEffect(darkTheme, rootView) {
                WindowCompat.getInsetsController(window, rootView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            val repository = (application as NotesApplication).repository

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalResources provides localizedContext.resources,
                LocalAppLanguageController provides languageController,
            ) {
                NotesTheme(darkTheme = darkTheme) {
                    GlasmioIconProvider(resolver = NotesIconResolver) {
                        var showingOnboarding by remember {
                            mutableStateOf(ICloudNotesOnboardingPrefs.shouldShow(this@MainActivity, repository.icloudSignedIn))
                        }
                        if (showingOnboarding) {
                            ICloudNotesOnboardingScreen(
                                repository = repository,
                                onFinish = { showingOnboarding = false },
                            )
                        } else {
                            NotesApp(
                                repository = repository,
                                themeMode = themeMode,
                                onChangeThemeMode = { next ->
                                    themeMode = next
                                    uiPrefs.edit().putString(KEY_THEME_MODE, next.key).apply()
                                },
                                onReopenOnboarding = { showingOnboarding = true },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesApp(
    repository: NotesRepository,
    themeMode: NotesThemeMode,
    onChangeThemeMode: (NotesThemeMode) -> Unit,
    onReopenOnboarding: () -> Unit,
) {
    val context = LocalContext.current
    val backStack: SnapshotStateList<NotesRoute> = rememberSaveable(
        saver = listSaver(
            save = { list ->
                list.map { route ->
                    JSONObject().apply {
                        when (route) {
                            NotesRoute.Folders -> put("t", "folders")
                            NotesRoute.Settings -> put("t", "settings")
                            is NotesRoute.NoteList -> {
                                put("t", "list")
                                put("f", route.folderGuid)
                            }
                            is NotesRoute.NoteDetail -> {
                                put("t", "detail")
                                put("n", route.noteGuid)
                                if (route.folderGuid != null) put("f", route.folderGuid)
                                put("e", route.startEditing)
                            }
                        }
                    }.toString()
                }
            },
            restore = { saved ->
                mutableStateListOf<NotesRoute>().apply {
                    saved.forEach { raw ->
                        runCatching {
                            val obj = JSONObject(raw)
                            when (obj.optString("t")) {
                                "folders" -> NotesRoute.Folders
                                "settings" -> NotesRoute.Settings
                                "list" -> NotesRoute.NoteList(obj.getString("f"))
                                "detail" -> NotesRoute.NoteDetail(
                                    noteGuid = obj.getString("n"),
                                    folderGuid = if (obj.has("f")) obj.getString("f") else null,
                                    startEditing = obj.optBoolean("e", false),
                                )
                                else -> null
                            }
                        }.getOrNull()?.let(::add)
                    }
                    if (isEmpty()) add(NotesRoute.Folders)
                }
            },
        ),
    ) { mutableStateListOf<NotesRoute>(NotesRoute.Folders) }
    val navMotion = remember {
        GlasmioNavHeaderMotion(initialKey = (backStack.lastOrNull() ?: NotesRoute.Folders).navKey())
    }
    var showICloudSheet by rememberSaveable { mutableStateOf(false) }
    var moveTargetGuids by remember { mutableStateOf<List<String>?>(null) }
    var moveCurrentFolderGuid by remember { mutableStateOf<String?>(null) }
    var homeSearchActive by rememberSaveable { mutableStateOf(false) }
    var homeSearchQuery by remember { mutableStateOf(TextFieldValue()) }
    var homeModalOverlayVisible by remember { mutableStateOf(false) }
    var listModalOverlayVisible by remember { mutableStateOf(false) }
    var listSearchActive by rememberSaveable { mutableStateOf(false) }
    var listSearchQuery by remember { mutableStateOf(TextFieldValue()) }
    var listSelectionBar by remember { mutableStateOf(NoteSelectionBarState()) }
    val currentRoute = backStack.lastOrNull()

    LaunchedEffect(currentRoute) {
        if (currentRoute !is NotesRoute.Folders) {
            homeModalOverlayVisible = false
        }
        if (currentRoute !is NotesRoute.NoteList) {
            listSearchActive = false
            listSearchQuery = TextFieldValue()
            listSelectionBar = NoteSelectionBarState()
        }
    }

    fun pushRoute(route: NotesRoute) {
        if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }

    fun popRoute() {
        if (backStack.size > 1) {
            val popped = backStack.removeAt(backStack.lastIndex)
            if (popped is NotesRoute.NoteDetail) {
                repository.discardEmptyDraftIfNeeded(popped.noteGuid)
            }
        }
    }

    val activeSearchOpen = (currentRoute is NotesRoute.Folders && homeSearchActive) ||
        (currentRoute is NotesRoute.NoteList && listSearchActive)

    // Only intercept system Back for root-level modal sheets or active search; let GlasmioNavDisplay's
    // internal NavigationBackHandler own route pops and predictive swipe-back gestures.
    BackHandler(enabled = showICloudSheet || moveTargetGuids != null || activeSearchOpen) {
        when {
            moveTargetGuids != null -> moveTargetGuids = null
            showICloudSheet -> showICloudSheet = false
            currentRoute is NotesRoute.Folders && homeSearchActive -> {
                homeSearchActive = false
                homeSearchQuery = TextFieldValue()
            }
            currentRoute is NotesRoute.NoteList && listSearchActive -> {
                listSearchActive = false
                listSearchQuery = TextFieldValue()
            }
        }
    }

    LaunchedEffect(Unit) {
        NotesAppUpdater.cleanupOldApksAsync(context)
        NotesAppUpdateController.checkForUpdates(context, manual = false)
    }

    LaunchedEffect(repository.icloudSignedIn) {
        if (repository.icloudSignedIn) {
            ICloudSyncScheduler.schedulePeriodic(context)
        } else {
            ICloudSyncScheduler.cancelAll(context)
        }
    }

    // Real-time iCloud sync matching Todo-reminders: sync immediately on foreground resume,
    // push immediately after local edits (~250ms debounce in NotesRepository), and poll every 3s
    // while the app is visible (after each completed sync pass).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, repository.icloudSignedIn) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                NotesAppUpdateController.resumeInstallIfPermitted(context)
                if (repository.icloudSignedIn) {
                    repository.syncICloud(silent = true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(repository.icloudSignedIn, lifecycleOwner) {
        if (repository.icloudSignedIn) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    repository.syncICloud(silent = true)
                    while (repository.isSyncBusy()) {
                        delay(150L)
                    }
                    delay(1_200L)
                }
            }
        }
    }

    fun shareNote(note: NoteItemModel) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, note.title)
            putExtra(Intent.EXTRA_TEXT, note.body.ifBlank { note.title })
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.editor_share_note)))
    }

    val (_, icloudFolders, localFolders) = repository.folderDisplayList()

    val appBackdrop = rememberLayerBackdrop()
    val attachmentDragController = remember { AttachmentDragController() }
    var rootInfoAlert by remember { mutableStateOf<Pair<String, String>?>(null) }
    androidx.compose.runtime.SideEffect {
        NotesAlertBridge.show = { title, message -> rootInfoAlert = title to message }
    }
    var pendingListAuthAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val listDeviceAuthLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            pendingListAuthAction?.invoke()
        }
        pendingListAuthAction = null
    }
    fun authenticateListAction(title: String, subtitle: String, onSuccess: () -> Unit) {
        val km = context.getSystemService(android.content.Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        @Suppress("DEPRECATION")
        val intent = if (km?.isDeviceSecure == true) km.createConfirmDeviceCredentialIntent(title, subtitle) else null
        if (intent != null) {
            pendingListAuthAction = onSuccess
            runCatching { listDeviceAuthLauncher.launch(intent) }.onFailure {
                pendingListAuthAction = null
                onSuccess()
            }
        } else {
            onSuccess()
        }
    }
    val anyRootModalOpen = showICloudSheet || moveTargetGuids != null
    val showFloatingSearchBar = !anyRootModalOpen && when (currentRoute) {
        is NotesRoute.Folders -> !homeModalOverlayVisible
        is NotesRoute.NoteList -> !listModalOverlayVisible
        else -> false
    }

    Box(Modifier.fillMaxSize()) {
        // GlasmioNavDisplay delivers native iOS push/pop curves + interactive swipe-back gesture.
        Box(Modifier.fillMaxSize().layerBackdrop(appBackdrop, reuseContent = true)) {
        GlasmioNavDisplay(
            backStack = backStack,
            motion = navMotion,
            onBack = ::popRoute,
            swipeBackEnabled = !showICloudSheet && moveTargetGuids == null,
            entryProvider = { route ->
                when (route) {
                    is NotesRoute.Folders -> NavEntry(key = route, contentKey = route.navKey()) {
                        val (callFolder, icList, localList) = repository.folderDisplayList()
                        FoldersHomeScreen(
                            callRecordingsFolder = callFolder,
                            icloudFolders = icList,
                            localFolders = localList,
                            icloudExpanded = repository.prefs.icloudExpanded,
                            localExpanded = repository.prefs.localExpanded,
                            showCallRecordingsInOtherFolders = repository.prefs.showCallRecordingsInOtherFolders,
                            callRecordingsGroupByDate = repository.prefs.callRecordingsGroupByDate,
                            searchResults = { q, sug -> repository.searchNotes(q, sug) },
                            onToggleICloudExpanded = {
                                repository.updatePrefs { it.copy(icloudExpanded = !it.icloudExpanded) }
                            },
                            onToggleLocalExpanded = {
                                repository.updatePrefs { it.copy(localExpanded = !it.localExpanded) }
                            },
                            onOpenFolder = { folder -> pushRoute(NotesRoute.NoteList(folder.guid)) },
                            onOpenNote = { note ->
                                repository.markNoteVisited(note.guid)
                                pushRoute(NotesRoute.NoteDetail(note.guid, note.folderGuid))
                            },
                            onComposeNote = {
                                val created = repository.createNote(null)
                                repository.markNoteVisited(created.guid)
                                pushRoute(NotesRoute.NoteDetail(created.guid, created.folderGuid, startEditing = true))
                            },
                            onCreateFolder = { title, acc, smartFilter, parentGuid ->
                                repository.createFolder(title, acc, smartFilter, parentGuid)
                            },
                            onRenameFolder = { guid, title -> repository.renameFolder(guid, title) },
                            onDeleteFolder = { guid -> repository.deleteFolder(guid) },
                            onMoveFolder = { guid, parentGuid -> repository.moveFolder(guid, parentGuid) },
                            onReorderFolders = { acc, guids -> repository.reorderFolders(acc, guids) },
                            onConvertToSmartFolder = { folder -> repository.convertFolderToSmartFolder(folder) },
                            onSetShowCallRecordingsInOthers = { show ->
                                repository.updatePrefs { it.copy(showCallRecordingsInOtherFolders = show) }
                            },
                            onSetCallRecordingsGroupByDate = { mode ->
                                repository.updatePrefs { it.copy(callRecordingsGroupByDate = mode) }
                            },
                            onOpenICloudAccountSheet = { showICloudSheet = true },
                            onOpenSettings = { pushRoute(NotesRoute.Settings) },
                            showBottomSearchBar = false,
                            externalSearchActive = homeSearchActive,
                            externalSearchQuery = homeSearchQuery,
                            onExternalSearchActiveChange = { homeSearchActive = it },
                            onExternalSearchQueryChange = { homeSearchQuery = it },
                            onModalOverlayVisibleChange = { homeModalOverlayVisible = it },
                        )
                    }

                    is NotesRoute.NoteList -> NavEntry(key = route, contentKey = route.navKey()) {
                        val folder = repository.folderByGuid(route.folderGuid)
                        if (folder != null) {
                            val listNotes = repository.notesInFolder(folder.guid)
                            val displayPrefs = repository.prefs.folderPrefs[folder.guid] ?: FolderDisplayPrefs()
                            NotesListScreen(
                                folder = folder,
                                notes = listNotes,
                                displayPrefs = displayPrefs,
                                onBack = ::popRoute,
                                onOpenNote = { note ->
                                    repository.markNoteVisited(note.guid)
                                    pushRoute(NotesRoute.NoteDetail(note.guid, folder.guid))
                                },
                                onComposeNote = {
                                    val created = repository.createNote(folder.guid)
                                    repository.markNoteVisited(created.guid)
                                    pushRoute(NotesRoute.NoteDetail(created.guid, folder.guid, startEditing = true))
                                },
                                onUpdatePrefs = { next ->
                                    repository.updatePrefs { p ->
                                        p.copy(folderPrefs = p.folderPrefs + (folder.guid to next))
                                    }
                                },
                                onPinNote = { repository.togglePin(it.guid) },
                                onLockNote = { target ->
                                    val hasUnsupported = target.attachments.any { att ->
                                        att.kind in setOf("video", "audio", "document", "scan", "file")
                                    } || target.tags.isNotEmpty()
                                    if (!target.locked && hasUnsupported) {
                                        rootInfoAlert = "无法锁定备忘录" to "无法锁定包含视频、音频、标签、PDF 或文件附件的备忘录或使用较新版本“备忘录”功能的备忘录。"
                                    } else if (target.account == NoteAccountType.ICLOUD) {
                                        rootInfoAlert = "无法修改锁定状态" to "iCloud 备忘录暂仅支持在 Apple 设备上修改锁定状态，本机支持密码解锁查看。"
                                    } else {
                                        authenticateListAction(
                                            title = if (target.locked) "解锁备忘录" else "锁定备忘录",
                                            subtitle = if (target.locked) "验证身份以移除备忘录锁定" else "验证身份以锁定此备忘录",
                                        ) {
                                            repository.toggleLock(target.guid)
                                        }
                                    }
                                },
                                onDuplicateNote = { repository.duplicateNote(it.guid) },
                                onRestoreNote = { repository.undeleteNote(it.guid) },
                                onMoveNote = { note ->
                                    moveCurrentFolderGuid = note.folderGuid
                                    moveTargetGuids = listOf(note.guid)
                                },
                                onMoveNotesBatch = { notes ->
                                    moveCurrentFolderGuid = folder.guid
                                    moveTargetGuids = notes.map { it.guid }
                                },
                                onDeleteNote = { repository.deleteNote(it.guid, folder.guid) },
                                onShareNote = ::shareNote,
                                showBottomSearchBar = false,
                                externalSearchActive = listSearchActive,
                                externalSearchQuery = listSearchQuery,
                                onExternalSearchActiveChange = { listSearchActive = it },
                                onExternalSearchQueryChange = { listSearchQuery = it },
                                onSelectionBarChange = { listSelectionBar = it },
                                onModalOverlayVisibleChange = { listModalOverlayVisible = it },
                                attachmentDragController = attachmentDragController,
                                onDropAttachmentIntoNote = { drag, targetNote ->
                                    repository.transferAttachmentBetweenNotes(
                                        sourceGuid = drag.sourceNoteGuid,
                                        targetGuid = targetNote.guid,
                                        attachment = drag.attachment,
                                        atOffset = targetNote.body.length,
                                        move = true,
                                    )
                                },
                                folderLabelForNote = { note ->
                                    when {
                                        folder.isCallRecordings || folder.isSmart -> {
                                            val srcName = note.folderGuid?.let { repository.folderByGuid(it)?.localizedTitle(context) } ?: context.getString(R.string.folder_notes)
                                            val accName = when (note.account) {
                                                NoteAccountType.LOCAL -> context.getString(R.string.folder_on_my_iphone)
                                                NoteAccountType.ICLOUD, NoteAccountType.CALL_RECORDINGS -> "iCloud"
                                            }
                                            "$srcName — $accName"
                                        }
                                        folder.isVirtualAll -> {
                                            note.folderGuid?.let { repository.folderByGuid(it)?.localizedTitle(context) } ?: context.getString(R.string.folder_notes)
                                        }
                                        else -> null
                                    }
                                },
                            )
                        }
                    }

                    is NotesRoute.NoteDetail -> NavEntry(key = route, contentKey = route.navKey()) {
                        val note = repository.noteByGuid(route.noteGuid)
                        if (note != null) {
                            NoteDetailScreen(
                                note = note,
                                recentNotes = repository.recentNotes(),
                                mathResultsMode = repository.prefs.mathResultsMode,
                                attachmentViewSize = repository.prefs.attachmentViewSize,
                                paperStyle = repository.prefs.paperStyle,
                                lastHighlightColor = repository.prefs.lastHighlightColor,
                                onBack = ::popRoute,
                                onSaveBody = { body, atts ->
                                    repository.saveNote(route.noteGuid, body, attachments = atts, baseText = note.body)
                                },
                                onSaveRich = { body, spans, atts ->
                                    repository.saveNote(route.noteGuid, body, spans = spans, attachments = atts, baseText = note.body)
                                },
                                onAttachFile = { att, offset, onDone ->
                                    repository.attachFileToNote(route.noteGuid, att, offset, onDone)
                                },
                                onRemoveAttachment = { attId ->
                                    repository.removeAttachmentFromNote(route.noteGuid, attId)
                                },
                                onUpdateTableCell = { tableId, row, col, text ->
                                    repository.updateTableCell(route.noteGuid, tableId, row, col, text)
                                },
                                onUpdateTableCellsBatch = { tableId, changes ->
                                    repository.updateTableCellsBatch(route.noteGuid, tableId, changes)
                                },
                                onUpsertLocalTable = { table, insertAtOffset, baseText ->
                                    repository.upsertLocalTable(
                                        route.noteGuid,
                                        table,
                                        insertAtOffset = insertAtOffset,
                                        baseText = baseText,
                                    )
                                },
                                onRemoveLocalTable = { tableId ->
                                    repository.removeLocalTable(route.noteGuid, tableId)
                                },
                                onAddTableSlice = { tableId, isRow, afterIndex ->
                                    repository.addTableSlice(route.noteGuid, tableId, isRow, afterIndex)
                                },
                                onDeleteTableSlice = { tableId, isRow, index ->
                                    repository.deleteTableSlice(route.noteGuid, tableId, isRow, index)
                                },
                                onSetTableSliceFormat = { tableId, isRow, index, bit, on, onRuns ->
                                    repository.setTableSliceFormat(route.noteGuid, tableId, isRow, index, bit, on, onRuns)
                                },
                                onSetTableCellFormat = { tableId, row, col, bit, on, onRuns ->
                                    repository.setTableCellFormat(route.noteGuid, tableId, row, col, bit, on, onRuns)
                                },
                                onMoveTableSlice = { tableId, isRow, fromIdx, toIdx ->
                                    repository.moveTableSlice(route.noteGuid, tableId, isRow, fromIdx, toIdx)
                                },
                                onDeleteCloudTable = { tableId ->
                                    repository.deleteCloudTable(route.noteGuid, tableId)
                                },
                                onRestoreTableGrid = { tableId, targetGrid ->
                                    repository.restoreTableGrid(route.noteGuid, tableId, targetGrid)
                                },
                                loadTableFormats = { tableId ->
                                    repository.getTableFormats(tableId)
                                },
                                loadTableFormatRuns = { tableId ->
                                    repository.getTableFormatRuns(tableId)
                                },
                                isTableSyncInFlight = { tableId ->
                                    repository.isTableSyncInFlight(tableId)
                                },
                                resolveTableId = { tableId ->
                                    repository.resolveTableId(tableId)
                                },
                                onSetAttachmentCardSize = { attId, size ->
                                    repository.setAttachmentCardSize(attId, size)
                                },
                                onRenameAttachment = { attId, newName ->
                                    repository.renameAttachment(route.noteGuid, attId, newName)
                                },
                                attachmentSizeOverrides = repository.prefs.attachmentSizeOverrides,
                                onPin = { repository.togglePin(note.guid) },
                                onLock = { repository.toggleLock(note.guid) },
                                onUnlockICloudNote = { pwd -> repository.unlockNoteWithState(note.guid, pwd) },
                                onLockAllNow = { repository.lockAllNotesNow() },
                                onMove = {
                                    moveCurrentFolderGuid = note.folderGuid
                                    moveTargetGuids = listOf(note.guid)
                                },
                                onDelete = {
                                    repository.deleteNote(note.guid, route.folderGuid)
                                    popRoute()
                                },
                                onComposeNew = {
                                    val created = repository.createNote(route.folderGuid)
                                    repository.markNoteVisited(created.guid)
                                    pushRoute(NotesRoute.NoteDetail(created.guid, route.folderGuid, startEditing = true))
                                },
                                onOpenNote = { next ->
                                    repository.markNoteVisited(next.guid)
                                    pushRoute(NotesRoute.NoteDetail(next.guid, next.folderGuid))
                                },
                                onClearRecentNotes = { repository.clearRecentNotes() },
                                onSetMathResultsMode = { m -> repository.updatePrefs { it.copy(mathResultsMode = m) } },
                                onSetAttachmentViewSize = { s -> repository.updatePrefs { it.copy(attachmentViewSize = s) } },
                                onSetPaperStyle = { p -> repository.updatePrefs { it.copy(paperStyle = p) } },
                                onSetHighlightColor = { c -> repository.updatePrefs { it.copy(lastHighlightColor = c) } },
                                onShare = { shareNote(note) },
                                initialEditing = route.startEditing,
                                editorKey = route.noteGuid,
                                hasPendingLocalSave = repository.hasPendingLocalSave(route.noteGuid),
                                attachmentDragController = attachmentDragController,
                                onReorderAttachments = { orderedIds ->
                                    repository.reorderAttachments(route.noteGuid, orderedIds)
                                },
                            )
                        }
                    }

                    is NotesRoute.Settings -> NavEntry(key = route, contentKey = route.navKey()) {
                        NotesSettingsSheet(
                            icloudSignedIn = repository.icloudSignedIn,
                            icloudAppleId = repository.icloudAppleId,
                            syncState = repository.syncState,
                            pendingChanges = repository.pendingChanges,
                            adpPaused = repository.adpStatus.isPaused,
                            prefs = repository.prefs,
                            themeMode = themeMode,
                            onChangeThemeMode = onChangeThemeMode,
                            onOpenICloudAccount = { showICloudSheet = true },
                            onSyncNow = { repository.syncICloud() },
                            onToggleShowCallRecordings = { show ->
                                repository.updatePrefs { it.copy(showCallRecordingsInOtherFolders = show) }
                            },
                            onSetMathResultsMode = { mode ->
                                repository.updatePrefs { it.copy(mathResultsMode = mode) }
                            },
                            onSetPaperStyle = { style ->
                                repository.updatePrefs { it.copy(paperStyle = style) }
                            },
                            onSetAttachmentViewSize = { size ->
                                repository.updatePrefs { it.copy(attachmentViewSize = size) }
                            },
                            onLockAllNotes = { repository.lockAllNotesNow() },
                            onClearRecentNotes = { repository.clearRecentNotes() },
                            onReopenOnboarding = onReopenOnboarding,
                            onDismiss = ::popRoute,
                        )
                    }
                }
            },
        )
        }

        // Persistent floating bottom search bar + compose button stays anchored across Folders <-> NoteList transitions.
        GlasmioBackdropProvider(appBackdrop) {
            GlobalAttachmentDragOverlay(
                controller = attachmentDragController,
                currentNoteGuid = (currentRoute as? NotesRoute.NoteDetail)?.noteGuid,
                onDropIntoCurrentNote = { drag ->
                    val dstGuid = (currentRoute as? NotesRoute.NoteDetail)?.noteGuid ?: return@GlobalAttachmentDragOverlay
                    val dstNote = repository.noteByGuid(dstGuid)
                    repository.transferAttachmentBetweenNotes(
                        sourceGuid = drag.sourceNoteGuid,
                        targetGuid = dstGuid,
                        attachment = drag.attachment,
                        atOffset = dstNote?.body?.length ?: 0,
                        move = true,
                    )
                },
                onDropIntoNoteGuid = { drag, dstGuid ->
                    val dstNote = repository.noteByGuid(dstGuid)
                    repository.transferAttachmentBetweenNotes(
                        sourceGuid = drag.sourceNoteGuid,
                        targetGuid = dstGuid,
                        attachment = drag.attachment,
                        atOffset = dstNote?.body?.length ?: 0,
                        move = true,
                    )
                },
                modifier = Modifier.zIndex(30f),
            )
            io.github.neoruaa.glasmio.ui.GlasmioAlertDialog(
                visible = rootInfoAlert != null,
                title = rootInfoAlert?.first.orEmpty(),
                message = rootInfoAlert?.second.orEmpty(),
                buttons = listOf(
                    io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec(
                        label = "好",
                        role = io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole.Cancel,
                        onClick = { rootInfoAlert = null },
                    ),
                ),
                buttonLayout = io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout.Stacked,
                onDismissRequest = { rootInfoAlert = null },
            )
            AnimatedVisibility(
                visible = showFloatingSearchBar,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(10f),
            ) {
                val isList = currentRoute is NotesRoute.NoteList
                val activeFolderGuid = (currentRoute as? NotesRoute.NoteList)?.folderGuid
                NotesBottomSearchBar(
                    query = if (isList) listSearchQuery else homeSearchQuery,
                    onQueryChange = { q ->
                        if (isList) listSearchQuery = q else homeSearchQuery = q
                    },
                    searchActive = if (isList) listSearchActive else homeSearchActive,
                    onActivateSearch = {
                        if (isList) listSearchActive = true else homeSearchActive = true
                    },
                    onCloseSearch = {
                        if (isList) {
                            listSearchActive = false
                            listSearchQuery = TextFieldValue()
                        } else {
                            homeSearchActive = false
                            homeSearchQuery = TextFieldValue()
                        }
                    },
                    onComposeClick = {
                        val created = repository.createNote(activeFolderGuid)
                        repository.markNoteVisited(created.guid)
                        pushRoute(NotesRoute.NoteDetail(created.guid, activeFolderGuid ?: created.folderGuid, startEditing = true))
                    },
                    autoFocus = if (isList) listSearchActive else homeSearchActive,
                    selectionMode = isList && listSelectionBar.active,
                    selectionEnabled = isList && listSelectionBar.selectedCount > 0,
                    onMoveSelected = listSelectionBar.onMove,
                    onDeleteSelected = listSelectionBar.onDelete,
                )
            }
        }

        val rootBackdrop = rememberCanvasBackdrop(GlasmioTheme.colors.groupedBackground)

        val moving = moveTargetGuids
        if (moving != null) {
            GlasmioBackdropProvider(rootBackdrop) {
                MoveNoteSheet(
                    noteCount = moving.size,
                    currentFolderGuid = moveCurrentFolderGuid,
                    icloudFolders = icloudFolders,
                    localFolders = localFolders,
                    onSelectFolder = { target ->
                        moving.forEach { guid -> repository.moveNote(guid, target.guid) }
                        moveTargetGuids = null
                    },
                    onDismiss = { moveTargetGuids = null },
                )
            }
        }

        GlasmioBackdropProvider(rootBackdrop) {
            NotesAppUpdateDialog()
            ICloudAccountSheet(
                repository = repository,
                visible = showICloudSheet,
                onReopenOnboarding = {
                    showICloudSheet = false
                    onReopenOnboarding()
                },
                onDismiss = { showICloudSheet = false },
            )
        }
    }
}

private fun NotesRoute.navKey(): String = when (this) {
    is NotesRoute.Folders -> "folders"
    is NotesRoute.NoteList -> "list:$folderGuid"
    is NotesRoute.NoteDetail -> "detail:${folderGuid.orEmpty()}:$noteGuid:$startEditing"
    is NotesRoute.Settings -> "settings"
}

internal object NotesAlertBridge {
    var show: ((String, String) -> Unit)? = null
}
