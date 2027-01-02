package com.moss.notes.data

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.moss.notes.editor.ChecklistToggleResult
import com.moss.notes.editor.RichSpanEngine
import com.moss.notes.sync.ICloudSyncScheduler
import com.moss.notes.sync.ICloudSyncStateBus
import com.moss.notes.sync.NotesEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import uniffi.quince_mobile.CodeOptions
import uniffi.quince_mobile.DataAccessNow
import uniffi.quince_mobile.DataState
import uniffi.quince_mobile.NDoc
import uniffi.quince_mobile.NFolder
import uniffi.quince_mobile.NFormat
import uniffi.quince_mobile.NItem
import uniffi.quince_mobile.NSpan
import uniffi.quince_mobile.NUnlock
import uniffi.quince_mobile.Reopened
import uniffi.quince_mobile.SignIn
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import com.moss.notes.R

enum class SyncBannerState {
    OFFLINE_LOCAL,
    IDLE,
    SYNCING,
    ADP_PAUSED,
    ERROR,
}

sealed interface NotesRoute {
    data object Folders : NotesRoute
    data class NoteList(val folderGuid: String) : NotesRoute
    data class NoteDetail(val noteGuid: String, val folderGuid: String?, val startEditing: Boolean = false) : NotesRoute
    data object Settings : NotesRoute
}

/**
 * Unified Notes repository backed by:
 * - Skykeep's `quince-mobile` Rust engine (iCloud Notes sync, SRP sign-in, 2FA, offline outbox, locked notes)
 * - Local JSON persistence for "我的 iPhone", Smart Folders, nested local folders, and display preferences.
 */
class NotesRepository(private val appContext: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val localNotesFile = File(appContext.filesDir, "local_notes.json")
    private val localFoldersFile = File(appContext.filesDir, "local_folders.json")
    private val smartFoldersFile = File(appContext.filesDir, "smart_folders.json")
    private val prefsFile = File(appContext.filesDir, "notes_prefs.json")

    /**
     * Maps temporary draft note GUIDs (returned synchronously by [createNote] in iCloud mode)
     * to their real Skykeep/CloudKit GUIDs once `Account.noteCreate` completes.
     */
    private data class EngineSaveJob(
        val originalGuid: String,
        val seq: Long,
        val body: String,
        val spans: List<NoteSpanModel>?,
        val fallbackBaseText: String?,
        val targetFolderIfDraft: String,
    )

    private val draftGuidAliases = ConcurrentHashMap<String, String>()
    private val engineSaveQueue = Channel<EngineSaveJob>(Channel.UNLIMITED)
    private val pendingWriteCountByGuid = ConcurrentHashMap<String, AtomicInteger>()
    private val lastEngineBodyByGuid = ConcurrentHashMap<String, String>()
    private val latestSaveSeqByGuid = ConcurrentHashMap<String, Long>()
    private val saveSeqCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val recentLocalSaveAtMs = ConcurrentHashMap<String, Long>()
    private val syncRunning = AtomicBoolean(false)
    private val syncRequestedAgain = AtomicBoolean(false)
    private val tableEditJobs = ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    private val tableMutexById = ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()
    private val inFlightTableOps = ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
    private val tableFormatSeqById = ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicLong>()

    data class TableCellFormatRun(
        val row: Int,
        val col: Int,
        val start: Int,
        val length: Int,
        val bits: Int,
    )

    fun isTableSyncInFlight(tableId: String): Boolean {
        val eid = resolveTableId(tableId)
        return (inFlightTableOps[eid]?.get() ?: 0) > 0 || (inFlightTableOps[tableId]?.get() ?: 0) > 0
    }

    private fun enterTableOp(tableId: String) {
        inFlightTableOps.getOrPut(tableId) { java.util.concurrent.atomic.AtomicInteger(0) }.incrementAndGet()
    }

    private fun exitTableOp(tableId: String) {
        inFlightTableOps[tableId]?.decrementAndGet()
    }
    private val localTablesByNoteGuid = ConcurrentHashMap<String, List<NoteAttachmentModel>>()
    private val creatingTableIds = ConcurrentHashMap.newKeySet<String>()
    private val resolvedTableIds = ConcurrentHashMap<String, String>()
    private val localTablesFile by lazy { File(appContext.filesDir, "local_tables_v1.json") }
    @Volatile
    private var immediatePushJob: kotlinx.coroutines.Job? = null

    fun isSyncBusy(): Boolean = syncRunning.get()

    fun hasPendingLocalSave(guid: String): Boolean = hasPendingWrite(guid)

    private fun triggerImmediatePushSync() {
        immediatePushJob?.cancel()
        immediatePushJob = scope.launch {
            kotlinx.coroutines.delay(80L)
            if (icloudSignedIn && pendingWriteCountByGuid.isEmpty()) {
                syncICloud(silent = true)
            }
        }
    }

    var icloudSignedIn by mutableStateOf(false)
        private set
    var icloudAppleId by mutableStateOf<String?>(null)
        private set
    var syncState by mutableStateOf(SyncBannerState.OFFLINE_LOCAL)
        private set
    var syncMessage by mutableStateOf<String?>(null)
        private set
    var pendingChanges by mutableStateOf(0)
        private set
    var refusedChanges by mutableStateOf<List<OutboxChangeItem>>(emptyList())
        private set
    var adpStatus by mutableStateOf(DataAccessStatusSnapshot(isPaused = false, needsApproval = false, message = null))
        private set
    var lastSyncCompletedAt by mutableStateOf(0L)
        private set

    var icloudFolders by mutableStateOf<List<NoteFolderModel>>(emptyList())
        private set
    var icloudNotes by mutableStateOf<List<NoteItemModel>>(emptyList())
        private set
    var localFolders by mutableStateOf<List<NoteFolderModel>>(emptyList())
        private set
    var localNotes by mutableStateOf<List<NoteItemModel>>(emptyList())
        private set
    var smartFolders by mutableStateOf<List<NoteFolderModel>>(emptyList())
        private set
    var prefs by mutableStateOf(NotesPreferences())
        private set

    private var initialized = false

    fun initialize() {
        if (initialized) return
        initialized = true
        loadLocalState()
        loadLocalTables()
        observeBackgroundSyncBus()
        scope.launch {
            runCatching {
                val account = NotesEngine.account(appContext)
                if (account.hasSession()) {
                    val appleId = account.appleId()
                    withContext(Dispatchers.Main) {
                        icloudSignedIn = true
                        icloudAppleId = appleId
                        syncState = SyncBannerState.IDLE
                    }
                    ICloudSyncScheduler.schedulePeriodic(appContext)
                    reloadFromEngine()
                    val reopened = account.reopen()
                    if (reopened == Reopened.LIBRARY) {
                        syncICloud()
                    } else if (reopened == Reopened.SIGN_IN) {
                        ICloudSyncScheduler.cancelAll(appContext)
                        withContext(Dispatchers.Main) {
                            icloudSignedIn = false
                            syncState = SyncBannerState.OFFLINE_LOCAL
                        }
                    }
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    syncMessage = err.message
                }
            }
        }
    }

    private fun observeBackgroundSyncBus() {
        scope.launch {
            ICloudSyncStateBus.snapshot.collect { snap ->
                if (snap.lastSyncedEpochSec <= 0L) return@collect
                withContext(Dispatchers.Main) {
                    pendingChanges = snap.waitingChanges
                    if (snap.adpPaused) {
                        syncState = SyncBannerState.ADP_PAUSED
                        adpStatus = DataAccessStatusSnapshot(
                            isPaused = true,
                            needsApproval = true,
                            message = snap.lastError ?: appContext.getString(R.string.sync_err_adp_approve),
                        )
                    } else if (snap.lastError != null) {
                        syncState = SyncBannerState.ERROR
                    } else if (icloudSignedIn) {
                        syncState = SyncBannerState.IDLE
                    }
                    if (snap.refusedMessages.isNotEmpty()) {
                        refusedChanges = snap.refusedMessages.mapIndexed { idx, msg ->
                            OutboxChangeItem(
                                id = "refused-$idx-${msg.hashCode()}",
                                kind = "sync",
                                targetGuid = "",
                                description = msg,
                                status = OutboxItemStatus.REFUSED,
                                errorMessage = msg,
                            )
                        }
                    }
                    if (snap.lastError != null) {
                        syncMessage = snap.lastError
                    }
                }
                if (icloudSignedIn && !snap.adpPaused) {
                    runCatching { reloadFromEngine() }
                }
            }
        }
    }

    private fun loadLocalState() {
        prefs = runCatching {
            if (prefsFile.exists()) json.decodeFromString<NotesPreferences>(prefsFile.readText())
            else NotesPreferences()
        }.getOrDefault(NotesPreferences())

        localFolders = runCatching {
            if (localFoldersFile.exists()) json.decodeFromString<List<NoteFolderModel>>(localFoldersFile.readText())
            else defaultLocalFolders()
        }.getOrDefault(defaultLocalFolders())

        val sampleGuids = SampleNotesFixtures.notes.map { it.guid }.toSet()
        val loadedLocalNotes = runCatching {
            if (localNotesFile.exists()) json.decodeFromString<List<NoteItemModel>>(localNotesFile.readText())
            else emptyList()
        }.getOrDefault(emptyList())
        val cleanedLocalNotes = loadedLocalNotes.filterNot { it.guid in sampleGuids }
        val cleanedRecent = prefs.recentNoteGuids.filterNot { it in sampleGuids }
        val removedSamples = cleanedLocalNotes.size != loadedLocalNotes.size ||
            cleanedRecent.size != prefs.recentNoteGuids.size

        localNotes = cleanedLocalNotes
        if (cleanedRecent.size != prefs.recentNoteGuids.size) {
            prefs = prefs.copy(recentNoteGuids = cleanedRecent)
        }

        smartFolders = runCatching {
            if (smartFoldersFile.exists()) json.decodeFromString<List<NoteFolderModel>>(smartFoldersFile.readText())
            else emptyList()
        }.getOrDefault(emptyList())

        if (removedSamples) {
            persistLocal()
        }
    }

    private fun defaultLocalFolders(): List<NoteFolderModel> = listOf(
        NoteFolderModel(
            guid = LOCAL_DEFAULT_FOLDER_GUID,
            title = "备忘录",
            account = NoteAccountType.LOCAL,
            isDefault = true,
        ),
    )

    // A burst of edits only needs the latest state after the current write completes.
    private val pendingSaves = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (request in pendingSaves) {
                saveJson(localFoldersFile, localFolders)
                saveJson(localNotesFile, localNotes)
                saveJson(smartFoldersFile, smartFolders)
                saveJson(prefsFile, prefs)
            }
        }
        scope.launch {
            for (job in engineSaveQueue) {
                processEngineSave(job)
            }
        }
    }

    private fun hasPendingWrite(guid: String): Boolean {
        val resolved = resolveGuid(guid)
        return pendingWriteCountByGuid.entries.any { (key, count) ->
            count.get() > 0 && (key == guid || key == resolved || resolveGuid(key) == resolved)
        }
    }

    private fun isProtectedFromRemoteOverwrite(guid: String): Boolean {
        if (hasPendingWrite(guid)) return true
        val resolved = resolveGuid(guid)
        val now = System.currentTimeMillis()
        val lastAt = maxOf(
            recentLocalSaveAtMs[guid] ?: 0L,
            recentLocalSaveAtMs[resolved] ?: 0L,
        )
        return lastAt > 0L && (now - lastAt) < 4_000L
    }

    private suspend fun processEngineSave(job: EngineSaveJob) {
        val keyGuid = job.originalGuid
        try {
            val account = NotesEngine.account(appContext)
            val resolved = resolveGuid(keyGuid)
            if (resolved.startsWith("icloud-draft-")) {
                if (job.body.trim().isNotEmpty()) {
                    val createdGuid = account.noteCreate(job.targetFolderIfDraft, job.body)
                    draftGuidAliases[resolved] = createdGuid
                    lastEngineBodyByGuid[createdGuid] = job.body
                    recentLocalSaveAtMs[createdGuid] = System.currentTimeMillis()
                    if (job.spans != null) {
                        val saved = account.noteSaveRich(
                            createdGuid,
                            job.body,
                            job.body,
                            job.spans.map { it.toNSpan() },
                        )
                        val isLatest = latestSaveSeqByGuid[keyGuid] == job.seq
                        val mapped = saved.map { it.toModel() }
                        withContext(Dispatchers.Main) {
                            icloudNotes = icloudNotes.map { n ->
                                if (n.guid == resolved || n.guid == keyGuid) {
                                    val keepLocal = !isLatest || n.body != job.body
                                    n.copy(guid = createdGuid, spans = if (keepLocal) n.spans else mapped)
                                } else {
                                    n
                                }
                            }
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            icloudNotes = icloudNotes.map { n ->
                                if (n.guid == resolved || n.guid == keyGuid) n.copy(guid = createdGuid) else n
                            }
                        }
                    }
                }
            } else {
                val base = lastEngineBodyByGuid[resolved] ?: job.fallbackBaseText
                // Protect inline U+FFFC attachment/table placeholders from being silently stripped
                // by body edits or backspaces (unless deleted through attachment removal APIs).
                val baseObjCount = base?.count { it == '\uFFFC' } ?: 0
                val jobObjCount = job.body.count { it == '\uFFFC' }
                val safeBody = if (baseObjCount > jobObjCount) {
                    val missing = baseObjCount - jobObjCount
                    buildString(job.body.length + missing * 2) {
                        append(job.body)
                        repeat(missing) {
                            if (isNotEmpty() && last() != '\n') append('\n')
                            append('\uFFFC')
                        }
                    }
                } else {
                    job.body
                }
                if (job.spans != null) {
                    val saved = account.noteSaveRich(
                        resolved,
                        base,
                        safeBody,
                        job.spans.map { it.toNSpan() },
                    )
                    Log.i(
                        "NotesSync",
                        "saveRich guid=${resolved.take(8)} seq=${job.seq} len=${safeBody.length} " +
                            "runs=${saved.size} b=${saved.count { it.bold }} i=${saved.count { it.italic }} " +
                            "u=${saved.count { it.underline }} s=${saved.count { it.strike }} em=${saved.count { it.emphasis != null }}",
                    )
                    lastEngineBodyByGuid[resolved] = safeBody
                    val isLatest = latestSaveSeqByGuid[keyGuid] == job.seq &&
                        !pendingWriteCountByGuid.entries.any { (k, c) ->
                            resolveGuid(k) == resolved && c.get() > if (k == keyGuid) 1 else 0
                        }
                    if (isLatest) {
                        val mapped = saved.map { it.toModel() }
                        withContext(Dispatchers.Main) {
                            // Never let an older save echo overwrite a newer user tap on Main.
                            if (latestSaveSeqByGuid[keyGuid] == job.seq) {
                                icloudNotes = icloudNotes.map { n ->
                                    if (n.guid == resolved && n.body == job.body) n.copy(spans = mapped) else n
                                }
                            }
                        }
                    }
                } else {
                    account.noteSave(resolved, base, safeBody)
                    lastEngineBodyByGuid[resolved] = safeBody
                }
            }
        } catch (err: Throwable) {
            Log.e("NotesSync", "saveFailed guid=${keyGuid.take(8)} seq=${job.seq}: ${err.message}", err)
            withContext(Dispatchers.Main) { syncMessage = err.message }
            ICloudSyncScheduler.scheduleImmediateRetry(appContext)
        } finally {
            val counter = pendingWriteCountByGuid[keyGuid]
            if (counter != null && counter.decrementAndGet() <= 0) {
                pendingWriteCountByGuid.remove(keyGuid, counter)
            }
            if (pendingWriteCountByGuid.isEmpty()) {
                refreshOutboxStatusInternal()
                triggerImmediatePushSync()
            }
        }
    }

    private inline fun <reified T> saveJson(file: File, value: T) {
        try {
            file.replaceTextAtomically(json.encodeToString(value))
        } catch (error: Exception) {
            Log.e("NotesRepository", "Failed to save ${file.name}", error)
        }
    }

    private fun persistLocal() {
        pendingSaves.trySend(Unit)
    }

    fun updatePrefs(transform: (NotesPreferences) -> NotesPreferences) {
        prefs = transform(prefs)
        persistLocal()
    }

    /** Resolves a temporary draft note GUID to its real iCloud GUID if migration completed. */
    fun resolveGuid(guid: String): String {
        var cur = guid
        val seen = mutableSetOf<String>()
        while (seen.add(cur)) {
            val next = draftGuidAliases[cur] ?: break
            cur = next
        }
        return cur
    }

    // --- Combined read views ---

    fun allNonTrashNotes(): List<NoteItemModel> {
        val ic = icloudNotes.filter { it.folderGuid != TRASH_FOLDER_GUID }
        val lo = localNotes.filter { it.folderGuid != TRASH_FOLDER_GUID }
        return ic + lo
    }

    fun allNotes(): List<NoteItemModel> = icloudNotes + localNotes

    fun callRecordingNotes(): List<NoteItemModel> =
        allNonTrashNotes().filter { n -> n.attachments.any { it.kind == "audio" } }
            .sortedByDescending { it.modifiedAt }

    fun folderDisplayList(): Triple<NoteFolderModel, List<NoteFolderModel>, List<NoteFolderModel>> {
        val callRecordings = NoteFolderModel(
            guid = CALL_RECORDINGS_FOLDER_GUID,
            title = "通话录音",
            account = NoteAccountType.CALL_RECORDINGS,
            count = callRecordingNotes().size,
            isCallRecordings = true,
        )

        val smartForICloud = smartFolders.filter { it.account == NoteAccountType.ICLOUD }
            .map { sf -> sf.copy(count = notesInFolder(sf.guid).size) }
        val smartForLocal = smartFolders.filter { it.account == NoteAccountType.LOCAL }
            .map { sf -> sf.copy(count = notesInFolder(sf.guid).size) }

        val icBaseList = if (icloudSignedIn && icloudFolders.isNotEmpty()) {
            icloudFolders.map { f ->
                f.copy(count = icloudNotes.count { it.folderGuid == f.guid })
            } + smartForICloud
        } else {
            val icloudSampleCount = allNonTrashNotes().count { it.account == NoteAccountType.ICLOUD }
            listOf(
                NoteFolderModel(
                    guid = DEFAULT_ICLOUD_FOLDER_GUID,
                    title = "备忘录",
                    account = NoteAccountType.ICLOUD,
                    count = icloudSampleCount,
                    isDefault = true,
                ),
            ) + smartForICloud
        }

        val hasCustomICloudFolder = icBaseList.any {
            !it.isDefault && !it.isTrash && !it.isVirtualAll && !it.isRecovered
        }
        val icList = if (hasCustomICloudFolder) {
            val icAllCount = allNonTrashNotes().count { it.account == NoteAccountType.ICLOUD }
            listOf(
                NoteFolderModel(
                    guid = ICLOUD_ALL_FOLDER_GUID,
                    title = "iCloud全部备忘录",
                    account = NoteAccountType.ICLOUD,
                    count = icAllCount,
                    isVirtualAll = true,
                ),
            ) + icBaseList
        } else {
            icBaseList
        }

        val visibleLocalFolders = localFolders.filter { f ->
            !(f.isRecovered || f.guid == LOCAL_RECOVERED_FOLDER_GUID) ||
                localNotes.any { it.folderGuid == f.guid }
        }
        val hasCustomLocalFolder = visibleLocalFolders.any {
            !it.isDefault && !it.isTrash && !it.isVirtualAll && !it.isRecovered
        } || smartForLocal.isNotEmpty()
        val localAllCount = allNonTrashNotes().count { it.account == NoteAccountType.LOCAL }
        val localItems = buildList {
            if (hasCustomLocalFolder) {
                add(
                    NoteFolderModel(
                        guid = LOCAL_ALL_FOLDER_GUID,
                        title = "我的 iPhone 全部备忘录",
                        account = NoteAccountType.LOCAL,
                        count = localAllCount,
                        isVirtualAll = true,
                    ),
                )
            }
            addAll(
                visibleLocalFolders.map { f ->
                    f.copy(count = localNotes.count { it.folderGuid == f.guid })
                },
            )
            addAll(smartForLocal)
        }

        val orderedIc = applyCustomOrder(icList)
        val orderedLocal = applyCustomOrder(localItems)
        return Triple(callRecordings, orderedIc, orderedLocal)
    }

    /** Returns a nested folder tree built from [NoteFolderModel.parentGuid] for the given account. */
    fun folderTree(account: NoteAccountType): List<FolderTreeNode> {
        val (_, ic, lo) = folderDisplayList()
        val list = when (account) {
            NoteAccountType.ICLOUD -> ic
            NoteAccountType.LOCAL -> lo
            NoteAccountType.CALL_RECORDINGS -> emptyList()
        }
        return SmartFilterEngine.buildFolderTree(list)
    }

    private fun applyCustomOrder(folders: List<NoteFolderModel>): List<NoteFolderModel> {
        val order = prefs.customFolderOrder
        if (order.isEmpty()) return folders
        val indexMap = order.withIndex().associate { (i, g) -> g to i }
        return folders.sortedWith(
            compareBy<NoteFolderModel> {
                if (it.isVirtualAll) -2
                else if (it.isDefault) -1
                else if (it.isTrash) Int.MAX_VALUE
                else indexMap[it.guid] ?: 1000
            },
        )
    }

    fun reorderFolders(account: NoteAccountType, reorderedGuids: List<String>) {
        val existing = prefs.customFolderOrder.toMutableList()
        val set = reorderedGuids.toSet()
        existing.removeAll(set)
        existing.addAll(reorderedGuids)
        updatePrefs { it.copy(customFolderOrder = existing) }
    }

    fun folderByGuid(guid: String): NoteFolderModel? {
        val (call, ic, lo) = folderDisplayList()
        if (guid == CALL_RECORDINGS_FOLDER_GUID) return call
        return (ic + lo).firstOrNull { it.guid == guid }
    }

    fun notesInFolder(folderGuid: String): List<NoteItemModel> {
        val base = when (folderGuid) {
            CALL_RECORDINGS_FOLDER_GUID -> callRecordingNotes()
            ICLOUD_ALL_FOLDER_GUID -> {
                val ic = icloudNotes.filter { it.folderGuid != TRASH_FOLDER_GUID }
                val sampleIc = localNotes.filter { it.account == NoteAccountType.ICLOUD && it.folderGuid != TRASH_FOLDER_GUID }
                ic + sampleIc
            }
            LOCAL_ALL_FOLDER_GUID -> localNotes.filter { it.folderGuid != TRASH_FOLDER_GUID }
            DEFAULT_ICLOUD_FOLDER_GUID -> {
                val ic = icloudNotes.filter { it.folderGuid == DEFAULT_ICLOUD_FOLDER_GUID }
                val sampleIc = localNotes.filter { it.account == NoteAccountType.ICLOUD && it.folderGuid == DEFAULT_ICLOUD_FOLDER_GUID }
                ic + sampleIc
            }
            else -> {
                val smart = smartFolders.firstOrNull { it.guid == folderGuid }
                if (smart?.smartFilter != null) {
                    evaluateSmartFilter(allNonTrashNotes(), smart.smartFilter)
                } else {
                    allNotes().filter { it.folderGuid == folderGuid }
                }
            }
        }
        val filtered = if (!prefs.showCallRecordingsInOtherFolders && folderGuid != CALL_RECORDINGS_FOLDER_GUID) {
            base.filterNot { n -> n.attachments.any { it.kind == "audio" } }
        } else {
            base
        }
        val fp = prefs.folderPrefs[folderGuid] ?: FolderDisplayPrefs()
        return SmartFilterEngine.sortNotes(filtered, fp.sortBy, fp.newestFirst)
    }

    fun searchNotes(query: String, suggestionId: String? = null): List<NoteItemModel> {
        val pool = applySuggestionPool(allNonTrashNotes(), suggestionId)
        return SmartFilterEngine.searchWithHighlights(pool, query).map { it.note }
    }

    /**
     * Full search combining Rust `Account.searchNotes(query)` (when iCloud is signed in)
     * with local UTF-16 highlight offset matching mirroring `quince_core::search`.
     */
    suspend fun searchNotesWithHighlights(
        query: String,
        suggestionId: String? = null,
    ): List<NoteSearchHit> {
        val pool = applySuggestionPool(allNonTrashNotes(), suggestionId)
        val trimmed = query.trim()
        val rustMatchedGuids = if (icloudSignedIn && trimmed.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    NotesEngine.account(appContext).searchNotes(trimmed).map { it.guid }.toSet()
                }.getOrDefault(emptySet())
            }
        } else {
            emptySet()
        }
        return SmartFilterEngine.searchWithHighlights(pool, trimmed, extraBoostedGuids = rustMatchedGuids)
    }

    private fun applySuggestionPool(
        notes: List<NoteItemModel>,
        suggestionId: String?,
    ): List<NoteItemModel> = when (suggestionId) {
        "shared" -> notes.filter { it.isShared }
        "locked" -> notes.filter { it.locked }
        "checklist" -> notes.filter { it.hasChecklist }
        "tags" -> notes.filter { it.tags.isNotEmpty() }
        "drawings" -> notes.filter { n -> n.attachments.any { it.kind == "drawing" } }
        "scans" -> notes.filter { n -> n.attachments.any { it.kind == "scan" } }
        "attachments" -> notes.filter { it.attachments.isNotEmpty() }
        else -> notes
    }

    fun noteByGuid(guid: String): NoteItemModel? {
        val resolved = resolveGuid(guid)
        return allNotes().firstOrNull { it.guid == resolved || it.guid == guid }
    }

    fun recentNotes(): List<NoteItemModel> {
        val byId = allNonTrashNotes().associateBy { it.guid }
        val fromHistory = prefs.recentNoteGuids.mapNotNull { byId[resolveGuid(it)] ?: byId[it] }.distinctBy { it.guid }
        return if (fromHistory.isNotEmpty()) fromHistory else allNonTrashNotes().sortedByDescending { it.modifiedAt }.take(4)
    }

    fun markNoteVisited(guid: String) {
        val resolved = resolveGuid(guid)
        updatePrefs { p ->
            val next = (listOf(resolved) + p.recentNoteGuids.filterNot { it == resolved || it == guid }).take(8)
            p.copy(recentNoteGuids = next)
        }
    }

    fun clearRecentNotes() {
        updatePrefs { it.copy(recentNoteGuids = emptyList()) }
    }

    // --- Smart Filter Evaluation ---

    fun evaluateSmartFilter(notes: List<NoteItemModel>, filter: SmartFilterConfig): List<NoteItemModel> =
        SmartFilterEngine.evaluate(notes, filter)

    // --- Folder mutations (with nested parentGuid support) ---

    fun createFolder(
        title: String,
        account: NoteAccountType,
        smartFilter: SmartFilterConfig? = null,
        parentGuid: String? = null,
    ) {
        val cleanTitle = title.trim().ifEmpty { appContext.getString(R.string.folder_new_folder) }
        if (smartFilter != null) {
            val sf = NoteFolderModel(
                guid = "smart-${UUID.randomUUID()}",
                title = cleanTitle,
                account = if (account == NoteAccountType.ICLOUD) NoteAccountType.ICLOUD else NoteAccountType.LOCAL,
                parentGuid = parentGuid,
                isSmart = true,
                smartFilter = smartFilter,
            )
            smartFolders = smartFolders + sf
            persistLocal()
            return
        }
        if (account == NoteAccountType.ICLOUD && icloudSignedIn) {
            val safeParent = parentGuid?.takeIf { p ->
                icloudFolders.any { it.guid == p && !it.isTrash && !it.isVirtualAll && !it.isSmart }
            }
            scope.launch {
                runCatching {
                    NotesEngine.account(appContext).noteFolderCreate(cleanTitle, safeParent)
                    reloadFromEngine()
                }.onFailure { err ->
                    withContext(Dispatchers.Main) { syncMessage = err.message }
                }
            }
        } else {
            val safeParent = parentGuid?.takeIf { p -> localFolders.any { it.guid == p } }
            val f = NoteFolderModel(
                guid = "local-folder-${UUID.randomUUID()}",
                title = cleanTitle,
                account = NoteAccountType.LOCAL,
                parentGuid = safeParent,
            )
            localFolders = localFolders + f
            persistLocal()
        }
    }

    /**
     * Moves a folder under [newParentGuid] (or top-level if null), rejecting self/descendant cycles.
     */
    fun moveFolder(guid: String, newParentGuid: String?): Boolean {
        val isSmart = smartFolders.any { it.guid == guid }
        if (isSmart) {
            if (SmartFilterEngine.wouldCreateFolderCycle(smartFolders + localFolders + icloudFolders, guid, newParentGuid)) {
                return false
            }
            smartFolders = smartFolders.map { if (it.guid == guid) it.copy(parentGuid = newParentGuid) else it }
            persistLocal()
            return true
        }
        if (localFolders.any { it.guid == guid }) {
            val target = localFolders.first { it.guid == guid }
            if (target.isLockedPositionInEdit) return false
            if (SmartFilterEngine.wouldCreateFolderCycle(localFolders, guid, newParentGuid)) return false
            localFolders = localFolders.map { if (it.guid == guid) it.copy(parentGuid = newParentGuid) else it }
            persistLocal()
            return true
        }
        if (icloudFolders.any { it.guid == guid }) {
            val target = icloudFolders.first { it.guid == guid }
            if (target.isLockedPositionInEdit) return false
            if (SmartFilterEngine.wouldCreateFolderCycle(icloudFolders, guid, newParentGuid)) return false
            icloudFolders = icloudFolders.map { if (it.guid == guid) it.copy(parentGuid = newParentGuid) else it }
            return true
        }
        return false
    }

    fun renameFolder(guid: String, newTitle: String) {
        val clean = newTitle.trim().ifEmpty { return }
        val smart = smartFolders.firstOrNull { it.guid == guid }
        if (smart != null) {
            smartFolders = smartFolders.map { if (it.guid == guid) it.copy(title = clean) else it }
            persistLocal()
            return
        }
        if (icloudFolders.any { it.guid == guid } && icloudSignedIn) {
            scope.launch {
                runCatching {
                    NotesEngine.account(appContext).noteFolderRename(guid, clean)
                    reloadFromEngine()
                }.onFailure { err -> withContext(Dispatchers.Main) { syncMessage = err.message } }
            }
        } else {
            localFolders = localFolders.map { if (it.guid == guid) it.copy(title = clean) else it }
            persistLocal()
        }
    }

    fun deleteFolder(guid: String) {
        if (smartFolders.any { it.guid == guid }) {
            smartFolders = smartFolders.filterNot { it.guid == guid }
            persistLocal()
            return
        }
        if (icloudFolders.any { it.guid == guid } && icloudSignedIn) {
            scope.launch {
                runCatching {
                    NotesEngine.account(appContext).noteFolderDelete(guid)
                    reloadFromEngine()
                }.onFailure { err -> withContext(Dispatchers.Main) { syncMessage = err.message } }
            }
        } else {
            // Re-parent any child folders to the deleted folder's parent so they aren't orphaned.
            val parentOfDeleted = localFolders.firstOrNull { it.guid == guid }?.parentGuid
            localFolders = localFolders
                .filterNot { it.guid == guid }
                .map { if (it.parentGuid == guid) it.copy(parentGuid = parentOfDeleted) else it }
            localNotes = localNotes.map { if (it.folderGuid == guid) it.copy(folderGuid = TRASH_FOLDER_GUID) else it }
            persistLocal()
        }
    }

    fun convertFolderToSmartFolder(folder: NoteFolderModel) {
        val tag = conversionTagForFolder(folder)
        val now = System.currentTimeMillis() / 1000L
        localNotes = localNotes.map { n ->
            if (n.folderGuid == folder.guid && !n.body.contains(tag)) {
                val updatedBody = if (n.body.endsWith("\n")) "${n.body}$tag" else "${n.body}\n$tag"
                n.copy(
                    body = updatedBody,
                    folderGuid = if (folder.account == NoteAccountType.ICLOUD) DEFAULT_ICLOUD_FOLDER_GUID else LOCAL_DEFAULT_FOLDER_GUID,
                    modifiedAt = now,
                )
            } else if (n.folderGuid == folder.guid) {
                n.copy(folderGuid = if (folder.account == NoteAccountType.ICLOUD) DEFAULT_ICLOUD_FOLDER_GUID else LOCAL_DEFAULT_FOLDER_GUID)
            } else {
                n
            }
        }
        localFolders = localFolders.filterNot { it.guid == folder.guid }
        smartFolders = smartFolders + NoteFolderModel(
            guid = "smart-${UUID.randomUUID()}",
            title = folder.title,
            account = folder.account,
            isSmart = true,
            smartFilter = SmartFilterConfig(tagFilterOn = true, selectedTags = listOf(tag)),
        )
        persistLocal()
    }

    // --- Note mutations (race-free iCloud creation, rich formatting, checklist, undelete) ---

    private fun resolveTargetFolderForNewNote(folderGuid: String?): Pair<String, Boolean> {
        val targetFolder = when (folderGuid) {
            ICLOUD_ALL_FOLDER_GUID -> DEFAULT_ICLOUD_FOLDER_GUID
            null, CALL_RECORDINGS_FOLDER_GUID, LOCAL_ALL_FOLDER_GUID -> {
                if (icloudSignedIn) DEFAULT_ICLOUD_FOLDER_GUID else LOCAL_DEFAULT_FOLDER_GUID
            }
            else -> if (smartFolders.any { it.guid == folderGuid }) {
                if (icloudSignedIn) DEFAULT_ICLOUD_FOLDER_GUID else LOCAL_DEFAULT_FOLDER_GUID
            } else {
                folderGuid
            }
        }
        val isICloud = icloudSignedIn && (targetFolder == DEFAULT_ICLOUD_FOLDER_GUID || icloudFolders.any { it.guid == targetFolder })
        return targetFolder to isICloud
    }

    /**
     * Synchronously creates a note and returns a model immediately usable by [NoteDetailScreen].
     *
     * In iCloud mode, keeps a temporary `icloud-draft-...` placeholder purely in memory until
     * [saveNote] receives non-blank content, because CloudKit/Skykeep rejects creating an empty
     * note (`"a note needs something in it"`). Once created, registers a [draftGuidAliases] entry
     * and flushes any additional text typed while `Account.noteCreate` was in flight.
     */
    fun createNote(folderGuid: String?): NoteItemModel {
        val now = System.currentTimeMillis() / 1000L
        val (targetFolder, isICloud) = resolveTargetFolderForNewNote(folderGuid)
        val draftGuid = if (isICloud) "icloud-draft-${UUID.randomUUID()}" else "local-note-${UUID.randomUUID()}"
        val newNote = NoteItemModel(
            guid = draftGuid,
            folderGuid = targetFolder,
            account = if (isICloud) NoteAccountType.ICLOUD else NoteAccountType.LOCAL,
            title = appContext.getString(R.string.list_new_note),
            body = "",
            createdAt = now,
            modifiedAt = now,
        )
        if (isICloud) {
            // Keep empty draft in memory only; real CloudKit create happens lazily on first non-blank save.
            icloudNotes = listOf(newNote) + icloudNotes
        } else {
            localNotes = listOf(newNote) + localNotes
            persistLocal()
        }
        return newNote
    }

    /** Removes an unsynced empty iCloud draft when navigating back without entering any content. */
    fun discardEmptyDraftIfNeeded(guid: String) {
        val resolved = resolveGuid(guid)
        if (!resolved.startsWith("icloud-draft-")) return
        val draft = icloudNotes.firstOrNull { it.guid == resolved || it.guid == guid } ?: return
        if (draft.body.isBlank() && draft.attachments.isEmpty()) {
            icloudNotes = icloudNotes.filterNot { it.guid == resolved || it.guid == guid }
            if (draft.guid in prefs.recentNoteGuids || guid in prefs.recentNoteGuids) {
                updatePrefs { p -> p.copy(recentNoteGuids = p.recentNoteGuids.filterNot { it == resolved || it == guid }) }
            }
        }
    }

    /**
     * Suspend variant of [createNote] that awaits the real iCloud GUID before returning.
     */
    suspend fun createNoteAsync(folderGuid: String?): NoteItemModel {
        val now = System.currentTimeMillis() / 1000L
        val (targetFolder, isICloud) = resolveTargetFolderForNewNote(folderGuid)
        if (!isICloud) {
            return createNote(folderGuid)
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val realGuid = NotesEngine.account(appContext).noteCreate(targetFolder, "")
                val created = NoteItemModel(
                    guid = realGuid,
                    folderGuid = targetFolder,
                    account = NoteAccountType.ICLOUD,
                    title = appContext.getString(R.string.list_new_note),
                    body = "",
                    createdAt = now,
                    modifiedAt = now,
                )
                withContext(Dispatchers.Main) {
                    icloudNotes = listOf(created) + icloudNotes.filterNot { it.guid == realGuid }
                }
                refreshOutboxStatusInternal()
                created
            }.getOrElse {
                withContext(Dispatchers.Main) { createNote(LOCAL_DEFAULT_FOLDER_GUID) }
            }
        }
    }

    fun saveNote(
        guid: String,
        body: String,
        spans: List<NoteSpanModel>? = null,
        attachments: List<NoteAttachmentModel>? = null,
        baseText: String? = null,
    ) {
        val resolved = resolveGuid(guid)
        val now = System.currentTimeMillis() / 1000L
        val lines = body.lines()
        val title = lines.firstOrNull { it.isNotBlank() }?.trim()?.ifEmpty { appContext.getString(R.string.list_new_note) } ?: appContext.getString(R.string.list_new_note)
        val snippet = lines.dropWhile { it.isBlank() }.drop(1).firstOrNull { it.isNotBlank() }?.trim()

        if (icloudSignedIn && icloudNotes.any { it.guid == resolved || it.guid == guid }) {
            val existing = icloudNotes.first { it.guid == resolved || it.guid == guid }
            val updatedSpans = spans ?: existing.spans
            val targetFolder = existing.folderGuid ?: DEFAULT_ICLOUD_FOLDER_GUID
            icloudNotes = icloudNotes.map {
                if (it.guid == resolved || it.guid == guid) it.copy(
                    title = title,
                    snippet = snippet,
                    body = body,
                    spans = updatedSpans,
                    attachments = attachments ?: it.attachments,
                    modifiedAt = now,
                ) else it
            }
            val queueKey = if (guid.startsWith("icloud-draft-")) guid else resolved
            if (!resolved.startsWith("icloud-draft-") || body.trim().isNotEmpty()) {
                val seq = saveSeqCounter.incrementAndGet()
                val editTimeMs = System.currentTimeMillis()
                latestSaveSeqByGuid[queueKey] = seq
                recentLocalSaveAtMs[queueKey] = editTimeMs
                recentLocalSaveAtMs[resolved] = editTimeMs
                pendingWriteCountByGuid.computeIfAbsent(queueKey) { AtomicInteger(0) }.incrementAndGet()
                engineSaveQueue.trySend(
                    EngineSaveJob(
                        originalGuid = queueKey,
                        seq = seq,
                        body = body,
                        spans = if (spans != null) updatedSpans else null,
                        fallbackBaseText = baseText,
                        targetFolderIfDraft = targetFolder,
                    ),
                )
            }
        } else {
            localNotes = localNotes.map {
                if (it.guid == resolved || it.guid == guid) it.copy(
                    title = title,
                    snippet = snippet,
                    body = body,
                    spans = spans ?: it.spans,
                    attachments = attachments ?: it.attachments,
                    modifiedAt = now,
                ) else it
            }
            persistLocal()
        }
    }

    fun formatICloudNote(
        guid: String,
        baseText: String?,
        body: String,
        start: Int,
        end: Int,
        formats: List<NFormat>,
    ) {
        val resolved = resolveGuid(guid)
        if (!icloudSignedIn || resolved.startsWith("icloud-draft-") || icloudNotes.none { it.guid == resolved }) return
        scope.launch {
            runCatching {
                val updated = NotesEngine.account(appContext).noteFormat(
                    resolved,
                    baseText,
                    body,
                    start.coerceAtLeast(0).toUInt(),
                    end.coerceAtLeast(start.coerceAtLeast(0)).toUInt(),
                    formats,
                )
                val mapped = updated.map { it.toModel() }
                withContext(Dispatchers.Main) {
                    icloudNotes = icloudNotes.map { if (it.guid == resolved) it.copy(spans = mapped) else it }
                }
                refreshOutboxStatusInternal()
            }.onFailure { err ->
                withContext(Dispatchers.Main) { syncMessage = err.message }
            }
        }
    }

    /**
     * Unified rich-formatting entry point: updates local/in-memory spans immediately and
     * dispatches [Account.noteFormat] for iCloud notes, writing returned spans back.
     */
    fun applyRichFormat(
        guid: String,
        body: String,
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
        formats: List<NFormat>,
        baseText: String? = null,
    ) {
        val resolved = resolveGuid(guid)
        saveNote(guid = resolved, body = body, spans = spans, baseText = baseText)
        if (formats.isNotEmpty() && icloudSignedIn && icloudNotes.any { it.guid == resolved }) {
            formatICloudNote(resolved, baseText, body, start, end, formats)
        }
    }

    /**
     * Toggles a checklist item at UTF-16 [offset], updating local state immediately and
     * calling `Account.noteCheck(guid, paragraphStart, checked)` for iCloud notes.
     */
    fun toggleChecklistItem(guid: String, offset: Int): ChecklistToggleResult? {
        val resolved = resolveGuid(guid)
        val note = noteByGuid(resolved) ?: return null
        val result = RichSpanEngine.toggleChecklistAt(note.body, note.spans, offset) ?: return null
        saveNote(guid = resolved, body = note.body, spans = result.spans)
        return result
    }

    /** Persists per-attachment display size (`SMALL` / `MEDIUM` / `LARGE`) across syncs and restarts. */
    fun setAttachmentCardSize(attachmentId: String, size: AttachmentCardSize) {
        updatePrefs { p ->
            p.copy(attachmentSizeOverrides = p.attachmentSizeOverrides + (attachmentId to size))
        }
    }

    /** Persists a renamed attachment label across syncs (and updates local notes immediately). */
    fun renameAttachment(noteGuid: String, attachmentId: String, newName: String) {
        val clean = newName.trim().ifEmpty { return }
        updatePrefs { p ->
            p.copy(attachmentNameOverrides = p.attachmentNameOverrides + (attachmentId to clean))
        }
        val resolved = resolveGuid(noteGuid)
        if (icloudSignedIn && icloudNotes.any { it.guid == resolved }) {
            icloudNotes = icloudNotes.map { n ->
                if (n.guid == resolved) n.copy(
                    attachments = n.attachments.map { att ->
                        if (att.id == attachmentId) att.copy(name = clean, title = clean) else att
                    },
                ) else n
            }
        } else {
            localNotes = localNotes.map { n ->
                if (n.guid == resolved) n.copy(
                    attachments = n.attachments.map { att ->
                        if (att.id == attachmentId) att.copy(name = clean, title = clean) else att
                    },
                ) else n
            }
            persistLocal()
        }
    }

    /**
     * Syncs a single edited Apple Notes table cell to CloudKit (`note_table_set_cell`) with a short
     * debounce so rapid typing doesn't race CloudKit op-locks.
     */
    private fun loadLocalTables() {
        runCatching {
            if (!localTablesFile.exists()) return
            val map = json.decodeFromString<Map<String, List<NoteAttachmentModel>>>(localTablesFile.readText())
            localTablesByNoteGuid.clear()
            localTablesByNoteGuid.putAll(map)
        }
    }

    private fun persistLocalTables() {
        runCatching {
            localTablesFile.writeText(json.encodeToString(localTablesByNoteGuid.toMap()))
        }
    }

    fun resolveTableId(tableId: String): String = resolvedTableIds[tableId] ?: tableId

    fun upsertLocalTable(
        noteGuid: String,
        table: NoteAttachmentModel,
        insertAtOffset: Int? = null,
        baseText: String? = null,
    ) {
        val resolved = resolveGuid(noteGuid)
        val effectiveTableId = resolveTableId(table.id)
        val normalizedTable = if (effectiveTableId != table.id) table.copy(id = effectiveTableId) else table
        val existing = localTablesByNoteGuid[resolved].orEmpty()
        val isNewTable = existing.none { it.id == table.id || it.id == normalizedTable.id } &&
            effectiveTableId.startsWith("table-")
        if (effectiveTableId.startsWith("table-")) {
            val updatedList = if (existing.any { it.id == table.id }) {
                existing.map { if (it.id == table.id) normalizedTable else it }
            } else {
                existing + normalizedTable
            }
            localTablesByNoteGuid[resolved] = updatedList
            persistLocalTables()
        }
        val targetICloudNote = icloudNotes.firstOrNull { it.guid == resolved || it.guid == noteGuid }
        if (targetICloudNote != null) {
            icloudNotes = icloudNotes.map { note ->
                if (note.guid == resolved || note.guid == noteGuid) {
                    val nextAtts = if (note.attachments.any { it.id == normalizedTable.id }) {
                        note.attachments.map { if (it.id == normalizedTable.id) normalizedTable else it }
                    } else {
                        note.attachments + normalizedTable
                    }
                    note.copy(attachments = nextAtts)
                } else note
            }
            if (isNewTable && icloudSignedIn && !resolved.startsWith("icloud-draft-") &&
                creatingTableIds.add(table.id)
            ) {
                val base = baseText ?: targetICloudNote.body
                val atUtf16 = (insertAtOffset ?: base.length).coerceIn(0, base.length).toUInt()
                val tempId = table.id
                android.util.Log.i("NotesTableSync", "noteTableCreate start note=$resolved temp=$tempId at=$atUtf16")
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        NotesEngine.account(appContext).noteTableCreate(resolved, atUtf16, base)
                    }.onSuccess { cloudId ->
                        resolvedTableIds[tempId] = cloudId
                        creatingTableIds.remove(tempId)
                        android.util.Log.i("NotesTableSync", "noteTableCreate OK note=$resolved temp=$tempId cloud=$cloudId")
                        val pendingRows: List<List<String>> = withContext(Dispatchers.Main) {
                            val latestTemp = localTablesByNoteGuid[resolved].orEmpty()
                                .firstOrNull { it.id == tempId }
                                ?: icloudNotes.firstOrNull { it.guid == resolved || it.guid == noteGuid }
                                    ?.attachments?.firstOrNull { it.id == tempId }
                            val rows = latestTemp?.tableRows.orEmpty()
                            val remaining = localTablesByNoteGuid[resolved].orEmpty().filterNot { it.id == tempId }
                            if (remaining.isEmpty()) localTablesByNoteGuid.remove(resolved)
                            else localTablesByNoteGuid[resolved] = remaining
                            persistLocalTables()
                            recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
                            icloudNotes = icloudNotes.map { note ->
                                if (note.guid == resolved || note.guid == noteGuid) {
                                    note.copy(
                                        attachments = note.attachments.map { att ->
                                            if (att.id == tempId) att.copy(id = cloudId) else att
                                        },
                                    )
                                } else note
                            }
                            rows
                        }
                        // Flush any cell text typed while `noteTableCreate` was still in flight.
                        var flushedAny = false
                        pendingRows.forEachIndexed { r, row ->
                            row.forEachIndexed { c, cellText ->
                                if (cellText.isNotEmpty()) {
                                    android.util.Log.i("NotesTableSync", "flush cell cloud=$cloudId ($r,$c) len=${cellText.length}")
                                    runCatching {
                                        NotesEngine.account(appContext).noteTableSetCell(
                                            cloudId,
                                            r.toUInt(),
                                            c.toUInt(),
                                            cellText,
                                        )
                                    }.onSuccess { flushedAny = true }
                                        .onFailure { err ->
                                            android.util.Log.e("NotesTableSync", "flush cell FAIL cloud=$cloudId ($r,$c): ${err.message}", err)
                                            withContext(Dispatchers.Main) { syncMessage = err.message }
                                        }
                                }
                            }
                        }
                        withContext(Dispatchers.Main) {
                            if (flushedAny) recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
                            syncMessage = null
                        }
                        // Pull immediately so the Rust SQLite note cache learns about the new U+FFFC
                        // attachment run before any subsequent body edit (`saveRich`) runs.
                        runCatching {
                            val synced = NotesEngine.account(appContext).notesSync()
                            android.util.Log.i("NotesTableSync", "post-create notesSync waiting=${synced.waiting} refused=${synced.refused.size}")
                        }.onFailure { err ->
                            if (err is kotlinx.coroutines.CancellationException) throw err
                            android.util.Log.w("NotesTableSync", "post-create notesSync warn: ${err.message}")
                        }
                        withContext(Dispatchers.Main) {
                            triggerImmediatePushSync()
                        }
                    }.onFailure { err ->
                        creatingTableIds.remove(tempId)
                        android.util.Log.e("NotesTableSync", "noteTableCreate FAIL note=$resolved temp=$tempId: ${err.message}", err)
                        withContext(Dispatchers.Main) {
                            syncMessage = err.message
                        }
                    }
                }
            }
        } else {
            localNotes = localNotes.map { note ->
                if (note.guid == resolved || note.guid == noteGuid) {
                    val nextAtts = if (note.attachments.any { it.id == normalizedTable.id }) {
                        note.attachments.map { if (it.id == normalizedTable.id) normalizedTable else it }
                    } else {
                        note.attachments + normalizedTable
                    }
                    note.copy(attachments = nextAtts)
                } else note
            }
            persistLocal()
        }
    }

    fun removeLocalTable(noteGuid: String, tableId: String) {
        val resolved = resolveGuid(noteGuid)
        val existing = localTablesByNoteGuid[resolved].orEmpty().filterNot { it.id == tableId }
        if (existing.isEmpty()) localTablesByNoteGuid.remove(resolved) else localTablesByNoteGuid[resolved] = existing
        persistLocalTables()
        if (icloudNotes.any { it.guid == resolved || it.guid == noteGuid }) {
            icloudNotes = icloudNotes.map { note ->
                if (note.guid == resolved || note.guid == noteGuid) {
                    note.copy(attachments = note.attachments.filterNot { it.id == tableId })
                } else note
            }
        } else {
            localNotes = localNotes.map { note ->
                if (note.guid == resolved || note.guid == noteGuid) {
                    note.copy(attachments = note.attachments.filterNot { it.id == tableId })
                } else note
            }
            persistLocal()
        }
    }

    private fun tableMutex(tableId: String): kotlinx.coroutines.sync.Mutex =
        tableMutexById.getOrPut(tableId) { kotlinx.coroutines.sync.Mutex() }

    /**
     * Applies multiple cell edits (such as row/column swaps) sequentially under the table's
     * Mutex so parallel CloudKit writes never race or overwrite each other with stale grids.
     */
    fun updateTableCellsBatch(
        noteGuid: String,
        tableId: String,
        changes: List<Triple<Int, Int, String>>,
    ) {
        if (changes.isEmpty()) return
        val resolved = resolveGuid(noteGuid)
        val effectiveId = resolveTableId(tableId)
        if (effectiveId.startsWith("table-")) {
            var currentTable = (localTablesByNoteGuid[resolved].orEmpty() +
                noteByGuid(resolved)?.attachments.orEmpty()).firstOrNull { it.id == tableId }
            if (currentTable != null) {
                changes.forEach { (r, c, v) ->
                    currentTable = com.moss.notes.editor.NoteTableController.updateCell(currentTable!!, r, c, v)
                }
                upsertLocalTable(resolved, currentTable!!)
            }
            return
        }
        if (!icloudSignedIn || resolved.startsWith("icloud-draft-") || icloudNotes.none { it.guid == resolved }) {
            return
        }
        recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
        icloudNotes = icloudNotes.map { note ->
            if (note.guid == resolved) {
                note.copy(attachments = note.attachments.map { att ->
                    if (att.id == effectiveId || att.id == tableId) {
                        var nextAtt = att.copy(id = effectiveId)
                        changes.forEach { (r, c, v) ->
                            nextAtt = com.moss.notes.editor.NoteTableController.updateCell(nextAtt, r, c, v)
                        }
                        nextAtt
                    } else att
                })
            } else note
        }
        scope.launch(Dispatchers.IO) {
            val mutex = tableMutex(effectiveId)
            mutex.lock()
            try {
                var lastRows: List<List<String>>? = null
                for ((r, c, v) in changes) {
                    android.util.Log.i("NotesTableSync", "batchSetCell cloud=$effectiveId ($r,$c) len=${v.length}")
                    lastRows = NotesEngine.account(appContext).noteTableSetCell(
                        effectiveId,
                        r.coerceAtLeast(0).toUInt(),
                        c.coerceAtLeast(0).toUInt(),
                        v,
                    )
                }
                if (lastRows != null) {
                    val finalRows = lastRows
                    withContext(Dispatchers.Main) {
                        syncMessage = null
                        icloudNotes = icloudNotes.map { n ->
                            if (n.guid == resolved) n.copy(
                                attachments = n.attachments.map { att ->
                                    if (att.id == effectiveId) att.copy(tableRows = finalRows) else att
                                },
                            ) else n
                        }
                    }
                }
                triggerImmediatePushSync()
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Throwable) {
                android.util.Log.e("NotesTableSync", "batchSetCell FAIL cloud=$effectiveId: ${err.message}", err)
                withContext(Dispatchers.Main) { syncMessage = err.message }
            } finally {
                mutex.unlock()
            }
        }
    }

    fun updateTableCell(
        noteGuid: String,
        tableId: String,
        row: Int,
        col: Int,
        text: String,
    ) {
        val resolved = resolveGuid(noteGuid)
        val effectiveId = resolveTableId(tableId)
        if (effectiveId.startsWith("table-")) {
            val currentTable = (localTablesByNoteGuid[resolved].orEmpty() +
                noteByGuid(resolved)?.attachments.orEmpty()).firstOrNull { it.id == tableId }
            if (currentTable != null) {
                val updated = com.moss.notes.editor.NoteTableController.updateCell(currentTable, row, col, text)
                upsertLocalTable(resolved, updated)
            }
            return
        }
        if (!icloudSignedIn || resolved.startsWith("icloud-draft-") || icloudNotes.none { it.guid == resolved }) {
            return
        }
        // Optimistically update in-memory table immediately and protect from stale overwrite.
        recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
        icloudNotes = icloudNotes.map { note ->
            if (note.guid == resolved) {
                note.copy(attachments = note.attachments.map { att ->
                    if (att.id == effectiveId || att.id == tableId) {
                        com.moss.notes.editor.NoteTableController.updateCell(att.copy(id = effectiveId), row, col, text)
                    } else att
                })
            } else note
        }
        val key = "$effectiveId:$row:$col"
        tableEditJobs.remove(key)?.cancel()
        tableEditJobs[key] = scope.launch {
            kotlinx.coroutines.delay(450L)
            val mutex = tableMutex(effectiveId)
            mutex.lock()
            android.util.Log.i("NotesTableSync", "noteTableSetCell start cloud=$effectiveId ($row,$col) len=${text.length}")
            try {
                val updatedRows = NotesEngine.account(appContext).noteTableSetCell(
                    effectiveId,
                    row.coerceAtLeast(0).toUInt(),
                    col.coerceAtLeast(0).toUInt(),
                    text,
                )
                android.util.Log.i("NotesTableSync", "noteTableSetCell OK cloud=$effectiveId ($row,$col)")
                withContext(Dispatchers.Main) {
                    syncMessage = null
                    icloudNotes = icloudNotes.map { n ->
                        if (n.guid == resolved) n.copy(
                            attachments = n.attachments.map { att ->
                                if (att.id == effectiveId) att.copy(tableRows = updatedRows) else att
                            },
                        ) else n
                    }
                }
                triggerImmediatePushSync()
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Throwable) {
                android.util.Log.e("NotesTableSync", "noteTableSetCell FAIL cloud=$effectiveId ($row,$col): ${err.message}", err)
                withContext(Dispatchers.Main) { syncMessage = err.message }
            } finally {
                mutex.unlock()
            }
        }
    }

    /** Reads cached BIU/S bitmasks (`1=bold, 2=italic, 4=underline, 8=strike`) for a table. */
    fun getTableFormats(tableId: String): List<List<Int>> {
        val effectiveId = resolveTableId(tableId)
        if (effectiveId.startsWith("table-")) return emptyList()
        return runCatching {
            NotesEngine.account(appContext).noteTableFormats(effectiveId).map { row ->
                row.map { it.toInt() }
            }
        }.getOrDefault(emptyList())
    }

    /** Reads cached per-run BIU/S styling for a table (preserving partial bold/italic runs). */
    fun getTableFormatRuns(tableId: String): List<TableCellFormatRun> {
        val effectiveId = resolveTableId(tableId)
        if (effectiveId.startsWith("table-")) return emptyList()
        return runCatching {
            NotesEngine.account(appContext).noteTableFormatRuns(effectiveId).map { r ->
                TableCellFormatRun(
                    row = r.row.toInt(),
                    col = r.col.toInt(),
                    start = r.start.toInt(),
                    length = r.length.toInt(),
                    bits = r.bits.toInt(),
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Atomically moves a row or column on CloudKit in a single CRDT edit. */
    fun moveTableSlice(
        noteGuid: String,
        tableId: String,
        isRow: Boolean,
        fromIndex: Int,
        toIndex: Int,
    ) {
        if (fromIndex == toIndex) return
        val resolved = resolveGuid(noteGuid)
        val effectiveId = resolveTableId(tableId)
        if (effectiveId.startsWith("table-")) {
            val currentTable = (localTablesByNoteGuid[resolved].orEmpty() +
                noteByGuid(resolved)?.attachments.orEmpty()).firstOrNull { it.id == tableId || it.id == effectiveId }
            if (currentTable != null) {
                val grid = com.moss.notes.editor.NoteTableController.normalizedGrid(currentTable)
                val nextGrid = if (isRow) {
                    grid.toMutableList().apply {
                        val moved = removeAt(fromIndex.coerceIn(0, lastIndex))
                        add(toIndex.coerceIn(0, size), moved)
                    }.toList()
                } else {
                    grid.map { row ->
                        row.toMutableList().apply {
                            val moved = removeAt(fromIndex.coerceIn(0, lastIndex))
                            add(toIndex.coerceIn(0, size), moved)
                        }.toList()
                    }
                }
                upsertLocalTable(resolved, currentTable.copy(tableRows = nextGrid))
            }
            return
        }
        if (!icloudSignedIn || resolved.startsWith("icloud-draft-") || icloudNotes.none { it.guid == resolved }) {
            return
        }
        recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            enterTableOp(effectiveId)
            val mutex = tableMutex(effectiveId)
            mutex.lock()
            android.util.Log.i("NotesTableSync", "noteTableMoveSlice start cloud=$effectiveId isRow=$isRow $fromIndex->$toIndex")
            try {
                val updatedRows = NotesEngine.account(appContext).noteTableMoveSlice(
                    effectiveId,
                    isRow,
                    fromIndex.coerceAtLeast(0).toUInt(),
                    toIndex.coerceAtLeast(0).toUInt(),
                )
                android.util.Log.i("NotesTableSync", "noteTableMoveSlice OK cloud=$effectiveId isRow=$isRow $fromIndex->$toIndex")
                withContext(Dispatchers.Main) {
                    syncMessage = null
                    recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
                    icloudNotes = icloudNotes.map { n ->
                        if (n.guid == resolved) n.copy(
                            attachments = n.attachments.map { att ->
                                if (att.id == effectiveId) att.copy(tableRows = updatedRows) else att
                            },
                        ) else n
                    }
                }
                triggerImmediatePushSync()
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Throwable) {
                android.util.Log.e("NotesTableSync", "noteTableMoveSlice FAIL cloud=$effectiveId: ${err.message}", err)
                withContext(Dispatchers.Main) { syncMessage = err.message }
            } finally {
                mutex.unlock()
                exitTableOp(effectiveId)
            }
        }
    }

    /** Adds an empty row or column after `afterIndex` locally and on CloudKit. */
    fun addTableSlice(
        noteGuid: String,
        tableId: String,
        isRow: Boolean,
        afterIndex: Int,
    ) {
        val resolved = resolveGuid(noteGuid)
        val effectiveId = resolveTableId(tableId)
        val currentTable = (localTablesByNoteGuid[resolved].orEmpty() +
            noteByGuid(resolved)?.attachments.orEmpty()).firstOrNull { it.id == tableId || it.id == effectiveId }
        if (currentTable != null) {
            val grid = com.moss.notes.editor.NoteTableController.normalizedGrid(currentTable)
            val nextGrid = if (isRow) {
                val cols = grid.firstOrNull()?.size ?: 2
                val insertAt = (afterIndex + 1).coerceIn(0, grid.size)
                grid.toMutableList().apply { add(insertAt, List(cols) { "" }) }.toList()
            } else {
                val cols = grid.firstOrNull()?.size ?: 2
                val insertAt = (afterIndex + 1).coerceIn(0, cols)
                grid.map { row -> row.toMutableList().apply { add(insertAt, "") }.toList() }
            }
            val updated = currentTable.copy(id = effectiveId, tableRows = nextGrid)
            if (effectiveId.startsWith("table-")) {
                upsertLocalTable(resolved, updated)
                return
            }
            recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
            icloudNotes = icloudNotes.map { n ->
                if (n.guid == resolved) n.copy(
                    attachments = n.attachments.map { att ->
                        if (att.id == effectiveId || att.id == tableId) updated else att
                    },
                ) else n
            }
        }
        if (effectiveId.startsWith("table-") || !icloudSignedIn || resolved.startsWith("icloud-draft-") ||
            icloudNotes.none { it.guid == resolved }
        ) {
            return
        }
        scope.launch(Dispatchers.IO) {
            val mutex = tableMutex(effectiveId)
            mutex.lock()
            android.util.Log.i("NotesTableSync", "noteTableAddSlice start cloud=$effectiveId isRow=$isRow after=$afterIndex")
            try {
                val updatedRows = NotesEngine.account(appContext).noteTableAddSlice(
                    effectiveId,
                    isRow,
                    afterIndex.coerceAtLeast(0).toUInt(),
                )
                android.util.Log.i("NotesTableSync", "noteTableAddSlice OK cloud=$effectiveId rows=${updatedRows.size} cols=${updatedRows.firstOrNull()?.size ?: 0}")
                withContext(Dispatchers.Main) {
                    syncMessage = null
                    recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
                    icloudNotes = icloudNotes.map { n ->
                        if (n.guid == resolved) n.copy(
                            attachments = n.attachments.map { att ->
                                if (att.id == effectiveId) att.copy(tableRows = updatedRows) else att
                            },
                        ) else n
                    }
                }
                triggerImmediatePushSync()
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Throwable) {
                android.util.Log.e("NotesTableSync", "noteTableAddSlice FAIL cloud=$effectiveId: ${err.message}", err)
                withContext(Dispatchers.Main) { syncMessage = err.message }
            } finally {
                mutex.unlock()
            }
        }
    }

    /** Deletes row or column `index` locally and on CloudKit (deletes table if last slice). */
    fun deleteTableSlice(
        noteGuid: String,
        tableId: String,
        isRow: Boolean,
        index: Int,
    ) {
        val resolved = resolveGuid(noteGuid)
        val effectiveId = resolveTableId(tableId)
        val currentTable = (localTablesByNoteGuid[resolved].orEmpty() +
            noteByGuid(resolved)?.attachments.orEmpty()).firstOrNull { it.id == tableId || it.id == effectiveId }
        if (currentTable != null) {
            val grid = com.moss.notes.editor.NoteTableController.normalizedGrid(currentTable)
            val cols = grid.firstOrNull()?.size ?: 0
            if ((isRow && grid.size <= 1) || (!isRow && cols <= 1)) {
                deleteCloudTable(resolved, effectiveId)
                return
            }
            val nextGrid = if (isRow) {
                grid.filterIndexed { i, _ -> i != index }
            } else {
                grid.map { row -> row.filterIndexed { i, _ -> i != index } }
            }
            val updated = currentTable.copy(id = effectiveId, tableRows = nextGrid)
            if (effectiveId.startsWith("table-")) {
                upsertLocalTable(resolved, updated)
                return
            }
            recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
            icloudNotes = icloudNotes.map { n ->
                if (n.guid == resolved) n.copy(
                    attachments = n.attachments.map { att ->
                        if (att.id == effectiveId || att.id == tableId) updated else att
                    },
                ) else n
            }
        }
        if (effectiveId.startsWith("table-") || !icloudSignedIn || resolved.startsWith("icloud-draft-") ||
            icloudNotes.none { it.guid == resolved }
        ) {
            return
        }
        scope.launch(Dispatchers.IO) {
            val mutex = tableMutex(effectiveId)
            mutex.lock()
            android.util.Log.i("NotesTableSync", "noteTableDeleteSlice start cloud=$effectiveId isRow=$isRow idx=$index")
            try {
                val updatedRows = NotesEngine.account(appContext).noteTableDeleteSlice(
                    effectiveId,
                    isRow,
                    index.coerceAtLeast(0).toUInt(),
                )
                android.util.Log.i("NotesTableSync", "noteTableDeleteSlice OK cloud=$effectiveId rows=${updatedRows.size} cols=${updatedRows.firstOrNull()?.size ?: 0}")
                withContext(Dispatchers.Main) {
                    syncMessage = null
                    recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
                    icloudNotes = icloudNotes.map { n ->
                        if (n.guid == resolved) n.copy(
                            attachments = n.attachments.map { att ->
                                if (att.id == effectiveId) att.copy(tableRows = updatedRows) else att
                            },
                        ) else n
                    }
                }
                triggerImmediatePushSync()
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Throwable) {
                android.util.Log.e("NotesTableSync", "noteTableDeleteSlice FAIL cloud=$effectiveId: ${err.message}", err)
                withContext(Dispatchers.Main) { syncMessage = err.message }
            } finally {
                mutex.unlock()
            }
        }
    }

    /** Sets or clears one BIU/S bit across every formatted cell in a row or column on CloudKit. */
    fun setTableSliceFormat(
        noteGuid: String,
        tableId: String,
        isRow: Boolean,
        index: Int,
        bit: Int,
        on: Boolean,
        onRuns: (List<TableCellFormatRun>) -> Unit = {},
    ) {
        val resolved = resolveGuid(noteGuid)
        val effectiveId = resolveTableId(tableId)
        if (effectiveId.startsWith("table-") || !icloudSignedIn || resolved.startsWith("icloud-draft-") ||
            icloudNotes.none { it.guid == resolved }
        ) {
            return
        }
        recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
        val seqCounter = tableFormatSeqById.getOrPut(effectiveId) { java.util.concurrent.atomic.AtomicLong(0L) }
        val mySeq = seqCounter.incrementAndGet()
        scope.launch(Dispatchers.IO) {
            enterTableOp(effectiveId)
            val mutex = tableMutex(effectiveId)
            mutex.lock()
            android.util.Log.i("NotesTableSync", "noteTableSetSliceFormat start cloud=$effectiveId isRow=$isRow idx=$index bit=$bit on=$on seq=$mySeq")
            try {
                val updatedRuns = NotesEngine.account(appContext).noteTableSetSliceFormat(
                    effectiveId,
                    isRow,
                    index.coerceAtLeast(0).toUInt(),
                    bit.toUInt(),
                    on,
                ).map { r ->
                    TableCellFormatRun(r.row.toInt(), r.col.toInt(), r.start.toInt(), r.length.toInt(), r.bits.toInt())
                }
                android.util.Log.i("NotesTableSync", "noteTableSetSliceFormat OK cloud=$effectiveId runs=${updatedRuns.size} seq=$mySeq latest=${seqCounter.get()}")
                withContext(Dispatchers.Main) {
                    syncMessage = null
                    recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
                    if (seqCounter.get() == mySeq) {
                        onRuns(updatedRuns)
                    }
                }
                triggerImmediatePushSync()
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Throwable) {
                android.util.Log.e("NotesTableSync", "noteTableSetSliceFormat FAIL cloud=$effectiveId: ${err.message}", err)
                withContext(Dispatchers.Main) { syncMessage = err.message }
            } finally {
                mutex.unlock()
                exitTableOp(effectiveId)
            }
        }
    }

    /** Sets or clears one BIU/S bit on a single cell `(row, col)` on CloudKit. */
    fun setTableCellFormat(
        noteGuid: String,
        tableId: String,
        row: Int,
        col: Int,
        bit: Int,
        on: Boolean,
        onRuns: (List<TableCellFormatRun>) -> Unit = {},
    ) {
        val resolved = resolveGuid(noteGuid)
        val effectiveId = resolveTableId(tableId)
        if (effectiveId.startsWith("table-") || !icloudSignedIn || resolved.startsWith("icloud-draft-") ||
            icloudNotes.none { it.guid == resolved }
        ) {
            return
        }
        recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
        val seqCounter = tableFormatSeqById.getOrPut(effectiveId) { java.util.concurrent.atomic.AtomicLong(0L) }
        val mySeq = seqCounter.incrementAndGet()
        scope.launch(Dispatchers.IO) {
            enterTableOp(effectiveId)
            val mutex = tableMutex(effectiveId)
            mutex.lock()
            android.util.Log.i("NotesTableSync", "noteTableSetCellFormat start cloud=$effectiveId ($row,$col) bit=$bit on=$on seq=$mySeq")
            try {
                val updatedRuns = NotesEngine.account(appContext).noteTableSetCellFormat(
                    effectiveId,
                    row.coerceAtLeast(0).toUInt(),
                    col.coerceAtLeast(0).toUInt(),
                    bit.toUInt(),
                    on,
                ).map { r ->
                    TableCellFormatRun(r.row.toInt(), r.col.toInt(), r.start.toInt(), r.length.toInt(), r.bits.toInt())
                }
                android.util.Log.i("NotesTableSync", "noteTableSetCellFormat OK cloud=$effectiveId runs=${updatedRuns.size} seq=$mySeq latest=${seqCounter.get()}")
                withContext(Dispatchers.Main) {
                    syncMessage = null
                    recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
                    if (seqCounter.get() == mySeq) {
                        onRuns(updatedRuns)
                    }
                }
                triggerImmediatePushSync()
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Throwable) {
                android.util.Log.e("NotesTableSync", "noteTableSetCellFormat FAIL cloud=$effectiveId: ${err.message}", err)
                withContext(Dispatchers.Main) { syncMessage = err.message }
            } finally {
                mutex.unlock()
                exitTableOp(effectiveId)
            }
        }
    }

    /** Deletes an entire table locally and on CloudKit (removing its `U+FFFC` run safely). */
    fun deleteCloudTable(noteGuid: String, tableId: String) {
        val resolved = resolveGuid(noteGuid)
        val effectiveId = resolveTableId(tableId)
        removeLocalTable(noteGuid, tableId)
        if (effectiveId != tableId) removeLocalTable(noteGuid, effectiveId)
        if (effectiveId.startsWith("table-") || !icloudSignedIn || resolved.startsWith("icloud-draft-")) {
            return
        }
        recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            val mutex = tableMutex(effectiveId)
            mutex.lock()
            android.util.Log.i("NotesTableSync", "noteTableDelete start note=$resolved cloud=$effectiveId")
            try {
                NotesEngine.account(appContext).noteTableDelete(resolved, effectiveId)
                android.util.Log.i("NotesTableSync", "noteTableDelete OK note=$resolved cloud=$effectiveId")
                runCatching { NotesEngine.account(appContext).notesSync() }
                withContext(Dispatchers.Main) {
                    syncMessage = null
                    triggerImmediatePushSync()
                }
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Throwable) {
                android.util.Log.e("NotesTableSync", "noteTableDelete FAIL note=$resolved cloud=$effectiveId: ${err.message}", err)
                withContext(Dispatchers.Main) { syncMessage = err.message }
            } finally {
                mutex.unlock()
            }
        }
    }

    /** Reconciles a cloud table's shape and cell values after Undo/Redo restores a snapshot. */
    fun restoreTableGrid(
        noteGuid: String,
        tableId: String,
        targetGrid: List<List<String>>,
    ) {
        if (targetGrid.isEmpty()) return
        val resolved = resolveGuid(noteGuid)
        val effectiveId = resolveTableId(tableId)
        if (effectiveId.startsWith("table-")) {
            val currentTable = (localTablesByNoteGuid[resolved].orEmpty() +
                noteByGuid(resolved)?.attachments.orEmpty()).firstOrNull { it.id == tableId }
            if (currentTable != null) {
                upsertLocalTable(resolved, currentTable.copy(tableRows = targetGrid))
            }
            return
        }
        if (!icloudSignedIn || resolved.startsWith("icloud-draft-") || icloudNotes.none { it.guid == resolved }) {
            return
        }
        recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
        icloudNotes = icloudNotes.map { n ->
            if (n.guid == resolved) n.copy(
                attachments = n.attachments.map { att ->
                    if (att.id == effectiveId || att.id == tableId) att.copy(id = effectiveId, tableRows = targetGrid) else att
                },
            ) else n
        }
        scope.launch(Dispatchers.IO) {
            val mutex = tableMutex(effectiveId)
            mutex.lock()
            try {
                val account = NotesEngine.account(appContext)
                var current = account.noteTable(effectiveId)
                val targetRows = targetGrid.size
                val targetCols = targetGrid.firstOrNull()?.size ?: 1
                while (current.size < targetRows) {
                    current = account.noteTableAddSlice(effectiveId, true, (current.size - 1).coerceAtLeast(0).toUInt())
                }
                while (current.size > targetRows && current.size > 1) {
                    current = account.noteTableDeleteSlice(effectiveId, true, (current.size - 1).toUInt())
                }
                while ((current.firstOrNull()?.size ?: 0) < targetCols) {
                    val c = ((current.firstOrNull()?.size ?: 1) - 1).coerceAtLeast(0)
                    current = account.noteTableAddSlice(effectiveId, false, c.toUInt())
                }
                while ((current.firstOrNull()?.size ?: 0) > targetCols && (current.firstOrNull()?.size ?: 0) > 1) {
                    val c = ((current.firstOrNull()?.size ?: 1) - 1).coerceAtLeast(0)
                    current = account.noteTableDeleteSlice(effectiveId, false, c.toUInt())
                }
                for (r in 0 until minOf(current.size, targetGrid.size)) {
                    for (c in 0 until minOf(current[r].size, targetGrid[r].size)) {
                        if (current[r][c] != targetGrid[r][c]) {
                            current = account.noteTableSetCell(effectiveId, r.toUInt(), c.toUInt(), targetGrid[r][c])
                        }
                    }
                }
                val finalRows = current
                withContext(Dispatchers.Main) {
                    syncMessage = null
                    recentLocalSaveAtMs[resolved] = System.currentTimeMillis()
                    icloudNotes = icloudNotes.map { n ->
                        if (n.guid == resolved) n.copy(
                            attachments = n.attachments.map { att ->
                                if (att.id == effectiveId) att.copy(tableRows = finalRows) else att
                            },
                        ) else n
                    }
                }
                triggerImmediatePushSync()
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Throwable) {
                android.util.Log.e("NotesTableSync", "restoreTableGrid FAIL cloud=$effectiveId: ${err.message}", err)
                withContext(Dispatchers.Main) { syncMessage = err.message }
            } finally {
                mutex.unlock()
            }
        }
    }

    /**
     * Attaches an imported local file (image, PDF, video, audio, or generic file) to a note.
     * For iCloud notes, flushes pending edits, uploads the asset atomically to CloudKit via
     * `Account.noteAttachFile`, caches the uploaded file at full resolution locally, and refreshes.
     */
    fun attachFileToNote(
        guid: String,
        attachment: NoteAttachmentModel,
        atOffset: Int,
        onComplete: (Result<Unit>) -> Unit = {},
    ) {
        val filePath = attachment.localPath
        if (filePath.isNullOrBlank()) {
            onComplete(Result.failure(IllegalArgumentException("Missing attachment file")))
            return
        }
        val resolvedInitial = resolveGuid(guid)
        if (!icloudSignedIn || icloudNotes.none { it.guid == resolvedInitial || it.guid == guid }) {
            // Local note: append immediately and persist JSON.
            localNotes = localNotes.map { n ->
                if (n.guid == resolvedInitial || n.guid == guid) {
                    n.copy(
                        attachments = n.attachments + attachment,
                        modifiedAt = System.currentTimeMillis() / 1000L,
                    )
                } else n
            }
            persistLocal()
            onComplete(Result.success(Unit))
            return
        }

        val startMs = System.currentTimeMillis()
        recentLocalSaveAtMs[guid] = startMs
        recentLocalSaveAtMs[resolvedInitial] = startMs

        scope.launch {
            val result = runCatching {
                val account = NotesEngine.account(appContext)
                var targetGuid = resolveGuid(guid)
                val currentNote = icloudNotes.firstOrNull { it.guid == targetGuid || it.guid == guid }
                val currentBody = currentNote?.body.orEmpty()

                if (targetGuid.startsWith("icloud-draft-")) {
                    val seedText = currentBody.ifBlank { "\n" }
                    val targetFolder = currentNote?.folderGuid ?: DEFAULT_ICLOUD_FOLDER_GUID
                    val createdGuid = account.noteCreate(targetFolder, seedText)
                    draftGuidAliases[targetGuid] = createdGuid
                    lastEngineBodyByGuid[createdGuid] = seedText
                    recentLocalSaveAtMs[createdGuid] = System.currentTimeMillis()
                    targetGuid = createdGuid
                    withContext(Dispatchers.Main) {
                        icloudNotes = icloudNotes.map { n ->
                            if (n.guid == guid || n.guid.startsWith("icloud-draft-")) n.copy(guid = createdGuid, body = seedText) else n
                        }
                    }
                }

                // Wait for any queued text/format writes to land before uploading.
                var waitCount = 0
                while (pendingWriteCountByGuid.isNotEmpty() && waitCount < 40) {
                    kotlinx.coroutines.delay(50L)
                    waitCount++
                }
                if (NotesEngine.unsentChanges(appContext) > 0) {
                    runCatching { account.notesSync() }
                }

                val safeOffset = atOffset.coerceIn(0, currentBody.length).toULong()
                val attached = account.noteAttachFile(
                    targetGuid,
                    currentBody.ifEmpty { null },
                    safeOffset,
                    filePath,
                )

                // Seed full-res cache immediately so the attached photo/PDF/file renders instantaneously.
                runCatching {
                    val meta = account.noteAttachment(attached.attachment)
                    val cacheDir = File(appContext.cacheDir, "icloud_attachments").apply { mkdirs() }
                    val safeName = meta.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val cachedFile = File(cacheDir, "${attached.attachment}_$safeName")
                    val srcFile = File(filePath)
                    if (srcFile.exists() && (!cachedFile.exists() || cachedFile.length() == 0L)) {
                        srcFile.copyTo(cachedFile, overwrite = true)
                    }
                }

                lastEngineBodyByGuid[targetGuid] = attached.body
                recentLocalSaveAtMs.remove(targetGuid)
                recentLocalSaveAtMs.remove(guid)
                reloadFromEngine()
                triggerImmediatePushSync()
            }
            withContext(Dispatchers.Main) {
                result.onFailure { err -> syncMessage = err.message }
                onComplete(result)
            }
        }
    }

    /** Reorders attachments within a note immediately (both local and iCloud display order). */
    fun reorderAttachments(guid: String, orderedIds: List<String>) {
        val resolved = resolveGuid(guid)
        val orderMap = orderedIds.withIndex().associate { it.value to it.index }
        fun List<NoteAttachmentModel>.applyOrder(): List<NoteAttachmentModel> =
            sortedBy { orderMap[it.id] ?: Int.MAX_VALUE }
        localNotes = localNotes.map { n ->
            if (n.guid == resolved || n.guid == guid) n.copy(attachments = n.attachments.applyOrder()) else n
        }
        icloudNotes = icloudNotes.map { n ->
            if (n.guid == resolved || n.guid == guid) n.copy(attachments = n.attachments.applyOrder()) else n
        }
        persistLocal()
    }

    /** Moves or copies an attachment from [sourceGuid] into [targetGuid] at [atOffset]. */
    fun transferAttachmentBetweenNotes(
        sourceGuid: String,
        targetGuid: String,
        attachment: NoteAttachmentModel,
        atOffset: Int = 0,
        move: Boolean = true,
        onComplete: (Result<Unit>) -> Unit = {},
    ) {
        val resolvedSrc = resolveGuid(sourceGuid)
        val resolvedDst = resolveGuid(targetGuid)
        if (resolvedSrc == resolvedDst) {
            onComplete(Result.success(Unit))
            return
        }
        scope.launch {
            val resolvedPath = attachment.localPath?.takeIf { File(it).exists() && File(it).length() > 0L }
                ?: run {
                    if (attachment.kind == "image") {
                        com.moss.notes.editor.NoteAttachmentFileOps.ensureDisplayableImagePath(appContext, attachment).getOrNull()
                    } else {
                        com.moss.notes.editor.NoteAttachmentFileOps.ensureDocumentFilePath(appContext, attachment).getOrNull()
                    }
                }
            if (resolvedPath.isNullOrBlank()) {
                withContext(Dispatchers.Main) {
                    onComplete(Result.failure(IllegalStateException("Attachment file unavailable")))
                }
                return@launch
            }
            val readyAtt = attachment.copy(
                id = "att-${java.util.UUID.randomUUID()}",
                localPath = resolvedPath,
            )
            withContext(Dispatchers.Main) {
                attachFileToNote(resolvedDst, readyAtt, atOffset) { res ->
                    if (res.isSuccess && move) {
                        removeAttachmentFromNote(resolvedSrc, attachment.id)
                    }
                    onComplete(res)
                }
            }
        }
    }

    /** Removes an attachment from a note (for iCloud notes, strips its `\uFFFC` placeholder + span). */
    fun removeAttachmentFromNote(guid: String, attachmentId: String) {
        val resolved = resolveGuid(guid)
        val note = noteByGuid(resolved) ?: noteByGuid(guid) ?: return
        val nextAtts = note.attachments.filterNot { it.id == attachmentId }
        val attSpan = note.spans.firstOrNull { it.attachment == attachmentId }
        if (attSpan != null && attSpan.start in note.body.indices) {
            val end = (attSpan.start + attSpan.length).coerceIn(attSpan.start, note.body.length)
            val nextBody = note.body.removeRange(attSpan.start, end)
            val nextSpans = RichSpanEngine.adjustSpansForTextEdit(note.body, nextBody, note.spans.filterNot { it.attachment == attachmentId })
            saveNote(guid, nextBody, spans = nextSpans, attachments = nextAtts, baseText = note.body)
        } else {
            saveNote(guid, note.body, spans = note.spans, attachments = nextAtts, baseText = note.body)
        }
    }

    fun togglePin(guid: String) {
        val resolved = resolveGuid(guid)
        val current = noteByGuid(resolved) ?: return
        val nextPinned = !current.pinned
        if (icloudSignedIn && icloudNotes.any { it.guid == resolved }) {
            icloudNotes = icloudNotes.map { if (it.guid == resolved) it.copy(pinned = nextPinned) else it }
            if (!resolved.startsWith("icloud-draft-")) {
                scope.launch {
                    runCatching {
                        NotesEngine.account(appContext).notePin(resolved, nextPinned)
                        refreshOutboxStatusInternal()
                    }
                }
            }
        } else {
            localNotes = localNotes.map { if (it.guid == resolved) it.copy(pinned = nextPinned) else it }
            persistLocal()
        }
    }

    fun toggleLock(guid: String) {
        val resolved = resolveGuid(guid)
        localNotes = localNotes.map { if (it.guid == resolved) it.copy(locked = !it.locked) else it }
        persistLocal()
    }

    fun duplicateNote(guid: String) {
        val orig = noteByGuid(guid) ?: return
        val now = System.currentTimeMillis() / 1000L
        val copy = orig.copy(
            guid = "local-note-${UUID.randomUUID()}",
            pinned = false,
            createdAt = now,
            modifiedAt = now,
        )
        localNotes = listOf(copy) + localNotes
        persistLocal()
    }

    fun moveNote(guid: String, targetFolderGuid: String) {
        val resolved = resolveGuid(guid)
        if (icloudSignedIn && icloudNotes.any { it.guid == resolved }) {
            icloudNotes = icloudNotes.map { if (it.guid == resolved) it.copy(folderGuid = targetFolderGuid) else it }
            if (!resolved.startsWith("icloud-draft-")) {
                scope.launch {
                    runCatching {
                        NotesEngine.account(appContext).noteMove(resolved, targetFolderGuid)
                        refreshOutboxStatusInternal()
                    }
                }
            }
        } else {
            localNotes = localNotes.map { if (it.guid == resolved) it.copy(folderGuid = targetFolderGuid) else it }
            persistLocal()
        }
    }

    fun deleteNote(guid: String, shownInFolderGuid: String?) {
        val resolved = resolveGuid(guid)
        if (icloudSignedIn && icloudNotes.any { it.guid == resolved }) {
            icloudNotes = if (shownInFolderGuid == TRASH_FOLDER_GUID || resolved.startsWith("icloud-draft-")) {
                icloudNotes.filterNot { it.guid == resolved }
            } else {
                icloudNotes.map { if (it.guid == resolved) it.copy(folderGuid = TRASH_FOLDER_GUID) else it }
            }
            if (!resolved.startsWith("icloud-draft-")) {
                scope.launch {
                    runCatching {
                        NotesEngine.account(appContext).noteDelete(resolved, shownInFolderGuid)
                        refreshOutboxStatusInternal()
                    }
                }
            }
        } else {
            localNotes = if (shownInFolderGuid == TRASH_FOLDER_GUID) {
                localNotes.filterNot { it.guid == resolved }
            } else {
                localNotes.map { if (it.guid == resolved) it.copy(folderGuid = TRASH_FOLDER_GUID) else it }
            }
            persistLocal()
        }
    }

    /**
     * Restores a note from Recently Deleted (`TRASH_FOLDER_GUID`) via `Account.noteUndelete`
     * on iCloud or restores `folderGuid` locally.
     */
    fun undeleteNote(guid: String, targetFolderGuid: String? = null) {
        val resolved = resolveGuid(guid)
        if (icloudSignedIn && icloudNotes.any { it.guid == resolved }) {
            val dest = targetFolderGuid ?: DEFAULT_ICLOUD_FOLDER_GUID
            icloudNotes = icloudNotes.map { if (it.guid == resolved) it.copy(folderGuid = dest) else it }
            if (!resolved.startsWith("icloud-draft-")) {
                scope.launch {
                    runCatching {
                        NotesEngine.account(appContext).noteUndelete(resolved, targetFolderGuid)
                        refreshOutboxStatusInternal()
                    }.onFailure { err ->
                        Log.e("NotesSync", "noteUndelete failed guid=${resolved.take(8)}: ${err.message}", err)
                        withContext(Dispatchers.Main) { syncMessage = err.message }
                    }
                }
            }
        } else {
            val dest = targetFolderGuid ?: LOCAL_DEFAULT_FOLDER_GUID
            localNotes = localNotes.map { if (it.guid == resolved) it.copy(folderGuid = dest) else it }
            persistLocal()
        }
    }

    // --- Skykeep iCloud Auth, Lock Protection, ADP & Outbox ---

    suspend fun signInICloud(appleId: String, password: String): SignIn = withContext(Dispatchers.IO) {
        val account = NotesEngine.account(appContext)
        val outcome = account.signIn(appleId.trim(), password)
        if (outcome == SignIn.COMPLETE) {
            withContext(Dispatchers.Main) {
                icloudSignedIn = true
                icloudAppleId = account.appleId() ?: appleId.trim()
                syncState = SyncBannerState.IDLE
            }
            ICloudSyncScheduler.schedulePeriodic(appContext)
            syncICloud()
        }
        outcome
    }

    suspend fun codeOptions(): CodeOptions = withContext(Dispatchers.IO) {
        NotesEngine.account(appContext).codeOptions()
    }

    suspend fun submitTwoFactorCode(code: String) = withContext(Dispatchers.IO) {
        val account = NotesEngine.account(appContext)
        account.submitCode(code.trim())
        withContext(Dispatchers.Main) {
            icloudSignedIn = true
            icloudAppleId = account.appleId()
            syncState = SyncBannerState.IDLE
        }
        ICloudSyncScheduler.schedulePeriodic(appContext)
        syncICloud()
    }

    suspend fun sendSmsCode(phoneId: ULong) = withContext(Dispatchers.IO) {
        NotesEngine.account(appContext).sendSms(phoneId)
    }

    suspend fun resendTwoFactorToDevices() = withContext(Dispatchers.IO) {
        NotesEngine.account(appContext).resendToDevices()
    }

    suspend fun submitSmsCode(phoneId: ULong, code: String) = withContext(Dispatchers.IO) {
        val account = NotesEngine.account(appContext)
        account.submitSmsCode(phoneId, code.trim())
        withContext(Dispatchers.Main) {
            icloudSignedIn = true
            icloudAppleId = account.appleId()
            syncState = SyncBannerState.IDLE
        }
        ICloudSyncScheduler.schedulePeriodic(appContext)
        syncICloud()
    }

    suspend fun unlockLockedNote(guid: String, password: String?): NUnlock = withContext(Dispatchers.IO) {
        val resolved = resolveGuid(guid)
        NotesEngine.account(appContext).noteUnlock(resolved, password)
    }

    /**
     * Unlocks a password-protected iCloud note, returning structured [NoteUnlockState] with
     * password hint support, and refreshes the decrypted body/spans into [icloudNotes] on success.
     */
    suspend fun unlockNoteWithState(guid: String, password: String?): NoteUnlockState = withContext(Dispatchers.IO) {
        val resolved = resolveGuid(guid)
        runCatching {
            val account = NotesEngine.account(appContext)
            when (val res = account.noteUnlock(resolved, password)) {
                is NUnlock.Opened -> {
                    val doc = res.doc
                    withContext(Dispatchers.Main) {
                        icloudNotes = icloudNotes.map { n ->
                            if (n.guid == resolved) n.copy(
                                body = doc.text,
                                spans = doc.spans.map { it.toModel() },
                                isShared = doc.shared,
                                sharedBy = doc.sharedBy,
                                sharedCount = doc.sharedCount?.toInt(),
                                isPublicShare = doc.sharedPublic,
                                editable = doc.editable,
                            ) else n
                        }
                    }
                    NoteUnlockState.Unlocked
                }
                is NUnlock.Password -> {
                    if (password != null) {
                        NoteUnlockState.WrongPassword(res.hint)
                    } else {
                        val hint = res.hint ?: runCatching { account.noteLockHint(resolved) }.getOrNull()
                        NoteUnlockState.Locked(hint)
                    }
                }
            }
        }.getOrElse { err ->
            NoteUnlockState.Failed(err.message ?: appContext.getString(R.string.repo_err_unlock_failed))
        }
    }

    /**
     * Immediately locks all unlocked iCloud notes via `Account.notesLockNow()` and scrubs
     * decrypted locked note bodies from in-memory Compose state.
     */
    fun lockAllNotesNow() {
        NotesEngine.lockNotes()
        icloudNotes = icloudNotes.map { n ->
            if (n.locked) n.copy(body = "", spans = emptyList()) else n
        }
    }

    suspend fun checkDataAccessStanding(): DataAccessStatusSnapshot = withContext(Dispatchers.IO) {
        val snap = runCatching { NotesEngine.dataAccessStanding(appContext).toSnapshot(appContext) }
            .getOrElse { DataAccessStatusSnapshot(isPaused = false, needsApproval = false, message = it.message) }
        withContext(Dispatchers.Main) {
            adpStatus = snap
            if (snap.isPaused) {
                syncState = SyncBannerState.ADP_PAUSED
                syncMessage = snap.message
            }
        }
        snap
    }

    suspend fun requestDataAccessApproval(): DataAccessStatusSnapshot = withContext(Dispatchers.IO) {
        val snap = runCatching { NotesEngine.dataAccessAsk(appContext).toSnapshot(appContext) }
            .getOrElse { DataAccessStatusSnapshot(isPaused = true, needsApproval = true, message = it.message) }
        withContext(Dispatchers.Main) {
            adpStatus = snap
            syncMessage = snap.message
        }
        snap
    }

    suspend fun followDataAccessApproval(): DataAccessStatusSnapshot = withContext(Dispatchers.IO) {
        val snap = runCatching { NotesEngine.dataAccessFollow(appContext).toSnapshot(appContext) }
            .getOrElse { DataAccessStatusSnapshot(isPaused = true, needsApproval = true, message = it.message) }
        withContext(Dispatchers.Main) {
            adpStatus = snap
            if (!snap.isPaused && icloudSignedIn) {
                syncState = SyncBannerState.IDLE
            }
        }
        if (!snap.isPaused && icloudSignedIn) {
            syncICloud()
        }
        snap
    }

    fun refreshOutboxStatus() {
        scope.launch { refreshOutboxStatusInternal() }
    }

    fun retryPendingChanges() {
        if (!icloudSignedIn) return
        ICloudSyncScheduler.scheduleImmediateRetry(appContext)
        syncICloud()
    }

    private suspend fun refreshOutboxStatusInternal() {
        val waiting = NotesEngine.unsentChanges(appContext)
        withContext(Dispatchers.Main) {
            pendingChanges = waiting
        }
    }

    fun signOutICloud(forgetDevice: Boolean = true) {
        ICloudSyncScheduler.cancelAll(appContext)
        scope.launch {
            runCatching {
                if (forgetDevice) NotesEngine.forgetAccount(appContext)
                NotesEngine.account(appContext).signOut()
            }
            draftGuidAliases.clear()
            pendingWriteCountByGuid.clear()
            lastEngineBodyByGuid.clear()
            latestSaveSeqByGuid.clear()
            recentLocalSaveAtMs.clear()
            withContext(Dispatchers.Main) {
                icloudSignedIn = false
                icloudAppleId = null
                icloudFolders = emptyList()
                icloudNotes = emptyList()
                pendingChanges = 0
                refusedChanges = emptyList()
                adpStatus = DataAccessStatusSnapshot(isPaused = false, needsApproval = false, message = null)
                syncState = SyncBannerState.OFFLINE_LOCAL
            }
        }
    }

    fun syncICloud(silent: Boolean = false) {
        if (!icloudSignedIn) return
        if (!syncRunning.compareAndSet(false, true)) {
            syncRequestedAgain.set(true)
            return
        }
        scope.launch {
            try {
                do {
                    syncRequestedAgain.set(false)
                    if (!silent) {
                        withContext(Dispatchers.Main) { syncState = SyncBannerState.SYNCING }
                    }
                    // Let queued local rich-text writes land in SQLite/outbox before draining.
                    var waitCount = 0
                    while (pendingWriteCountByGuid.isNotEmpty() && waitCount < 20) {
                        kotlinx.coroutines.delay(50L)
                        waitCount++
                    }
                    runCatching {
                        val report = NotesEngine.account(appContext).notesSync()
                        if (!silent || report.waiting > 0u || report.paused || report.refused.isNotEmpty()) {
                            Log.i(
                                "NotesSync",
                                "notesSync silent=$silent waiting=${report.waiting} paused=${report.paused} refused=${report.refused.size}",
                            )
                        }
                        if (report.refused.isNotEmpty()) {
                            Log.w("NotesSync", "refused=${report.refused.joinToString(" | ")}")
                        }
                        reloadFromEngine()
                        withContext(Dispatchers.Main) {
                            pendingChanges = report.waiting.toInt()
                            syncState = if (report.paused) SyncBannerState.ADP_PAUSED else SyncBannerState.IDLE
                            adpStatus = if (report.paused) {
                                DataAccessStatusSnapshot(
                                    isPaused = true,
                                    needsApproval = true,
                                    message = appContext.getString(R.string.sync_err_adp_approve),
                                )
                            } else {
                                DataAccessStatusSnapshot(isPaused = false, needsApproval = false, message = null)
                            }
                            refusedChanges = report.refused.mapIndexed { idx, msg ->
                                OutboxChangeItem(
                                    id = "refused-$idx-${msg.hashCode()}",
                                    kind = "sync",
                                    targetGuid = "",
                                    description = msg,
                                    status = OutboxItemStatus.REFUSED,
                                    errorMessage = msg,
                                )
                            }
                            syncMessage = report.refused.firstOrNull()
                                ?: if (report.paused) adpStatus.message else null
                            if (!report.paused) {
                                lastSyncCompletedAt = System.currentTimeMillis()
                            }
                        }
                        if (!report.paused && report.waiting > 0u) {
                            ICloudSyncScheduler.scheduleImmediateRetry(appContext)
                        }
                    }.onFailure { err ->
                        Log.e("NotesSync", "notesSync failed silent=$silent: ${err.message}", err)
                        withContext(Dispatchers.Main) {
                            if (!silent || syncState == SyncBannerState.SYNCING) {
                                syncState = SyncBannerState.ERROR
                            }
                            syncMessage = err.message
                        }
                        ICloudSyncScheduler.scheduleImmediateRetry(appContext)
                    }
                } while (icloudSignedIn && syncRequestedAgain.get())
            } finally {
                syncRunning.set(false)
            }
        }
    }

    private suspend fun reloadFromEngine() = withContext(Dispatchers.IO) {
        val account = NotesEngine.account(appContext)
        val folders = account.noteFolders().map { it.toModel() }
        val cacheDir = File(appContext.cacheDir, "icloud_attachments")
        // `account.notes(null)` intentionally excludes Recently Deleted (`TrashFolder-CloudKit`),
        // so fetch trash folder(s) explicitly to keep Recently Deleted synced with its real notes & count.
        val activeItems = account.notes(null)
        val trashFolderGuids = folders.filter { it.isTrash }.map { it.guid }.ifEmpty { listOf(TRASH_FOLDER_GUID) }
        val trashItems = trashFolderGuids.flatMap { trashGuid ->
            runCatching { account.notes(trashGuid) }.getOrDefault(emptyList())
        }
        val items = (activeItems + trashItems).distinctBy { it.guid }.map { summary ->
            val doc = runCatching { account.note(summary.guid) }.getOrNull()
            val attachments = doc?.spans
                ?.mapNotNull { it.attachment }
                ?.distinct()
                ?.mapNotNull { attId ->
                    runCatching {
                        val att = account.noteAttachment(attId)
                        val utiLower = att.uti.orEmpty().lowercase()
                        val nameLower = att.name.lowercase()
                        val normalizedKind = when {
                            att.kind == "drawing" ||
                                utiLower == "com.apple.paper" ||
                                utiLower == "com.apple.drawing" ||
                                utiLower == "com.apple.drawing.2" ||
                                nameLower.startsWith("drawing_") -> "drawing"
                            att.kind == "document" ||
                                utiLower.contains("pdf") ||
                                utiLower.contains("scan") ||
                                nameLower.endsWith(".pdf") -> "document"
                            att.kind == "audio" ||
                                utiLower.contains("audio") ||
                                utiLower.contains("call-recording") ||
                                nameLower.endsWith(".m4a") ||
                                nameLower.endsWith(".mp3") ||
                                nameLower.endsWith(".wav") ||
                                nameLower.endsWith(".caf") -> "audio"
                            att.kind == "video" ||
                                utiLower.contains("movie") ||
                                utiLower.contains("video") ||
                                nameLower.endsWith(".mp4") ||
                                nameLower.endsWith(".mov") -> "video"
                            att.kind == "link" ||
                                att.kind == "website" ||
                                utiLower == "public.url" -> "website"
                            att.kind == "image" ||
                                utiLower.contains("image") ||
                                utiLower.contains("png") ||
                                utiLower.contains("jpeg") ||
                                utiLower.contains("heic") ||
                                utiLower.contains("heif") ||
                                utiLower.contains("webp") ||
                                utiLower.contains("gif") -> "image"
                            else -> att.kind
                        }
                        val safeName = att.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                        val previewCached = File(cacheDir, "${att.id}_preview_$safeName").takeIf { it.exists() && it.length() > 0L }
                        val fileCached = File(cacheDir, "${att.id}_$safeName").takeIf { it.exists() && it.length() > 0L }
                        val cachedPath = if (normalizedKind == "drawing") {
                            (previewCached ?: fileCached)?.absolutePath
                        } else {
                            // Never pin images/documents/videos to a low-res _preview_ thumbnail.
                            fileCached?.absolutePath
                        }
                        val overrideName = prefs.attachmentNameOverrides[att.id]
                        val defaultName = att.name.ifBlank {
                            when (normalizedKind) {
                                "audio" -> appContext.getString(R.string.folder_call_recordings)
                                "drawing" -> appContext.getString(R.string.editor_drawing)
                                "document" -> "PDF"
                                else -> appContext.getString(R.string.editor_attachments)
                            }
                        }
                        val resolvedSize = fileCached?.length() ?: att.size
                        val tableRows = if (normalizedKind == "table") {
                            runCatching { account.noteTable(att.id) }.getOrNull()
                        } else {
                            null
                        }
                        NoteAttachmentModel(
                            id = att.id,
                            kind = normalizedKind,
                            name = overrideName ?: defaultName,
                            uti = att.uti,
                            sizeBytes = resolvedSize,
                            title = overrideName ?: att.title,
                            url = att.url,
                            localPath = cachedPath,
                            tableRows = tableRows,
                            recordedAtEpochSec = summary.modifiedAt,
                        )
                    }.getOrNull()
                }
                .orEmpty()
            summary.toModel(doc, attachments)
        }
        val waiting = NotesEngine.unsentChanges(appContext)
        withContext(Dispatchers.Main) {
            val activeDrafts = icloudNotes.filter {
                it.guid.startsWith("icloud-draft-") && !draftGuidAliases.containsKey(it.guid)
            }
            val existingByGuid = icloudNotes.associateBy { it.guid }
            val mergedItems = items.map { item ->
                val persistedLocalTables = localTablesByNoteGuid[item.guid].orEmpty()
                val withLocalTables = if (persistedLocalTables.isNotEmpty()) {
                    val remoteIds = item.attachments.mapTo(HashSet()) { it.id }
                    item.copy(attachments = item.attachments + persistedLocalTables.filterNot { it.id in remoteIds })
                } else {
                    item
                }
                val existing = existingByGuid[item.guid]
                if (existing != null && isProtectedFromRemoteOverwrite(item.guid)) {
                    existing
                } else {
                    lastEngineBodyByGuid[item.guid] = withLocalTables.body
                    withLocalTables
                }
            }
            val itemGuids = mergedItems.mapTo(HashSet()) { it.guid }
            icloudFolders = folders
            icloudNotes = activeDrafts.filterNot { it.guid in itemGuids } + mergedItems
            pendingChanges = waiting
        }
    }
}

private fun DataAccessNow.toSnapshot(appContext: Context): DataAccessStatusSnapshot = when (state) {
    DataState.OPEN -> DataAccessStatusSnapshot(
        isPaused = false,
        needsApproval = false,
        message = null,
    )
    DataState.WAITING -> DataAccessStatusSnapshot(
        isPaused = true,
        needsApproval = true,
        message = problem ?: appContext.getString(R.string.sync_err_adp_approve),
    )
    DataState.NEEDED, DataState.NOT_SENT -> DataAccessStatusSnapshot(
        isPaused = true,
        needsApproval = true,
        message = problem ?: appContext.getString(R.string.sync_err_adp_approve),
    )
    DataState.WEB_ACCESS_OFF -> DataAccessStatusSnapshot(
        isPaused = true,
        needsApproval = false,
        message = problem ?: appContext.getString(R.string.repo_err_adp_web),
    )
    DataState.TERMS -> DataAccessStatusSnapshot(
        isPaused = true,
        needsApproval = false,
        message = problem ?: appContext.getString(R.string.repo_err_terms),
    )
    DataState.REPAIR -> DataAccessStatusSnapshot(
        isPaused = true,
        needsApproval = true,
        message = problem ?: appContext.getString(R.string.repo_err_account_repair),
    )
}

private fun NFolder.toModel(): NoteFolderModel = NoteFolderModel(
    guid = guid,
    title = title,
    account = NoteAccountType.ICLOUD,
    parentGuid = parentGuid,
    count = count.toInt(),
    isTrash = trash,
    isDefault = guid == DEFAULT_ICLOUD_FOLDER_GUID,
    isShared = shared,
    sharedBy = sharedBy,
    sharedCount = sharedCount?.toInt(),
    isPublicShare = sharedPublic,
)

private fun NItem.toModel(
    doc: NDoc?,
    attachments: List<NoteAttachmentModel> = emptyList(),
): NoteItemModel = NoteItemModel(
    guid = guid,
    folderGuid = folderGuid ?: DEFAULT_ICLOUD_FOLDER_GUID,
    account = NoteAccountType.ICLOUD,
    title = title,
    snippet = snippet,
    body = doc?.text.orEmpty(),
    spans = doc?.spans?.map { it.toModel() }.orEmpty(),
    attachments = attachments,
    pinned = pinned,
    locked = locked,
    isShared = doc?.shared ?: shared,
    sharedBy = doc?.sharedBy ?: sharedBy,
    sharedCount = (doc?.sharedCount ?: sharedCount)?.toInt(),
    isPublicShare = doc?.sharedPublic ?: sharedPublic,
    editable = doc?.editable ?: true,
    modifiedAt = modifiedAt ?: 0L,
    createdAt = modifiedAt ?: 0L,
)

private fun NoteSpanModel.toNSpan(): NSpan = NSpan(
    start = start.coerceAtLeast(0).toUInt(),
    length = length.coerceAtLeast(0).toUInt(),
    style = style?.toUInt(),
    indent = indent.coerceIn(0, 8).toUInt(),
    checked = checked,
    bold = bold,
    italic = italic,
    underline = underline,
    strike = strike,
    link = link,
    attachment = attachment,
    quote = quote,
    emphasis = emphasis?.takeIf { it in 1..5 }?.toUInt(),
)

private fun NSpan.toModel(): NoteSpanModel = NoteSpanModel(
    start = start.toInt(),
    length = length.toInt(),
    style = style?.toInt(),
    indent = indent.toInt(),
    checked = checked,
    bold = bold,
    italic = italic,
    underline = underline,
    strike = strike,
    link = link,
    attachment = attachment,
    quote = quote,
    emphasis = emphasis?.toInt(),
)
