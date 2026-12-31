package com.todo.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

internal sealed interface CloudSyncStatus {
    data object Idle : CloudSyncStatus
    data object Pending : CloudSyncStatus
    data object Syncing : CloudSyncStatus
    data class Error(val message: String) : CloudSyncStatus
}

internal enum class CloudSyncMode(val storageKey: String) {
    Bidirectional("bidirectional"),
    DownloadOnly("download_only"),
    UploadOnly("upload_only"),
    ;

    companion object {
        fun fromKey(key: String?): CloudSyncMode =
            entries.firstOrNull { it.storageKey == key } ?: Bidirectional
    }
}

/**
 * Coordinates debounced cloud sync with PocketBase.
 *
 * Uses incremental entity-level sync (`/api/todo/sync/changes` and `/api/todo/sync/batch`) with
 * 2s debounce by default, falling back to legacy `todo_snapshots` (10s debounce) only when the
 * server returns HTTP 404 for the incremental endpoints.
 */
internal object CloudSyncManager {

    private const val PREFS = "todo_cloud_sync"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SYNC_MODE = "sync_mode"
    private const val KEY_LAST_SYNCED_AT = "last_synced_at"
    private const val KEY_REMOTE_RECORD_ID = "remote_record_id"
    private const val KEY_SYNCED_ACCOUNT_KEY = "synced_account_key"
    private const val KEY_SESSION_EXPIRED = "session_expired"
    // Persisted so edits made right before the process was killed are still uploaded on next launch.
    private const val KEY_PENDING_UPLOAD = "pending_upload"
    private const val KEY_LAST_EDIT_AT = "last_edit_at"
    private const val KEY_HLC_SEEN = "hlc_seen"
    private const val BASELINE_FILE = "cloud_sync_baseline.json"
    private const val COLLECTION = "todo_snapshots"
    internal const val DEBOUNCE_MILLIS = 150L
    private const val LEGACY_DEBOUNCE_MILLIS = 500L
    internal const val POLL_INTERVAL_MILLIS = 15_000L

    @Volatile
    private var legacyFallbackActive = false

    private fun activeDebounceMillis(): Long =
        if (legacyFallbackActive) LEGACY_DEBOUNCE_MILLIS else DEBOUNCE_MILLIS

    var enabled by mutableStateOf(false)
        private set
    var syncMode by mutableStateOf(CloudSyncMode.Bidirectional)
        private set
    var lastSyncedAt by mutableStateOf<Long?>(null)
        private set
    var status by mutableStateOf<CloudSyncStatus>(CloudSyncStatus.Idle)
        private set
    /** Sync is on but the server rejected the stored session; cleared by a successful sync or sign-out. */
    var sessionExpired by mutableStateOf(false)
        private set

    /** Bumped on every local edit, so a sync only clears the pending flag for edits it actually saw. */
    @Volatile
    private var changeGeneration = 0L

    private var initialized = false
    private var debounceJob: Job? = null
    private val syncMutex = Mutex()

    fun initialize(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        IncrementalSyncEngine.remoteTimeObserver = { ms -> noteRemoteTime(appContext, ms) }
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = prefs.getBoolean(KEY_ENABLED, false)
        syncMode = CloudSyncMode.fromKey(prefs.getString(KEY_SYNC_MODE, null))
        val savedTime = prefs.getLong(KEY_LAST_SYNCED_AT, -1L)
        lastSyncedAt = if (savedTime > 0L) savedTime else null
        sessionExpired = prefs.getBoolean(KEY_SESSION_EXPIRED, false)
        if (lastSyncedAt != null && prefs.getString(KEY_SYNCED_ACCOUNT_KEY, null).isNullOrBlank()) {
            AccountSessionStore.initialize(context)
            AccountSessionStore.current?.let { session ->
                prefs.edit().putString(KEY_SYNCED_ACCOUNT_KEY, accountKey(session)).apply()
            }
        }
        initialized = true
    }

    internal fun accountKey(session: AccountSession): String {
        val normalizedServer = session.server.trim().trimEnd('/').lowercase()
        val identity = session.userId.ifBlank { session.email }.trim().lowercase()
        return "$normalizedServer|$identity"
    }

    fun recordSyncedAccount(context: Context, session: AccountSession) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val newKey = accountKey(session)
        val previousKey = prefs.getString(KEY_SYNCED_ACCOUNT_KEY, null)?.takeIf { it.isNotBlank() }
        if (previousKey != null && previousKey != newKey) {
            IncrementalSyncEngine.clearState(context)
            legacyFallbackActive = false
        }
        prefs.edit()
            .putString(KEY_SYNCED_ACCOUNT_KEY, newKey)
            .apply()
    }

    fun clearSyncedAccount(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SYNCED_ACCOUNT_KEY)
            .apply()
        IncrementalSyncEngine.clearState(context)
        legacyFallbackActive = false
    }

    fun hasSyncedWithDifferentAccount(context: Context, session: AccountSession): Boolean {
        val appContext = context.applicationContext
        val previousKey = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SYNCED_ACCOUNT_KEY, null)
            ?.takeIf { it.isNotBlank() }
            ?: return false
        if (previousKey == accountKey(session)) return false
        val hasReminders = UserListStore.load(appContext).any { it.reminders.isNotEmpty() } ||
            RecentlyDeletedStore.load(appContext).isNotEmpty()
        return hasReminders
    }

    suspend fun removeLocalSyncedReminders(context: Context): AppSnapshot {
        val appContext = context.applicationContext
        debounceJob?.cancel()
        debounceJob = null
        status = CloudSyncStatus.Idle
        return syncMutex.withLock {
            withContext(Dispatchers.IO) {
                val previous = BackupStore.snapshot(
                    context = appContext,
                    lists = UserListStore.load(appContext),
                    pinnedListIds = UserListStore.loadPinnedListIds(appContext),
                    smartListPreferences = UserListStore.loadSmartListPreferences(appContext),
                    templates = ListTemplateStore.load(appContext),
                    recentlyDeleted = RecentlyDeletedStore.load(appContext),
                )
                LocalMediaIndex.recordFromSnapshot(appContext, previous)
                val cleared = AppSnapshot(
                    lists = UserListStore.defaultLists(appContext),
                    pinnedListIds = emptyList(),
                    smartListPreferences = UserListStore.defaultSmartListPreferences(),
                    templates = emptyList(),
                    recentlyDeleted = emptyList(),
                    tagCatalog = emptyList(),
                    todaySectionOrder = TodayTimeBucket.entries.map { it.name },
                    groceryPreferences = emptyList(),
                )
                BackupStore.commitCloudSnapshot(appContext, previous, cleared)
                clearSyncedAccount(appContext)
                clearBaseline(appContext)
                IncrementalSyncEngine.clearState(appContext)
                legacyFallbackActive = false
                cleared
            }
        }
    }

    fun setEnabled(context: Context, value: Boolean) {
        initialize(context)
        enabled = value
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, value)
            .apply()
        if (!value) {
            debounceJob?.cancel()
            debounceJob = null
            status = CloudSyncStatus.Idle
            setSessionExpired(context, false)
        }
    }

    private fun setSessionExpired(context: Context, value: Boolean) {
        sessionExpired = value
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SESSION_EXPIRED, value).apply()
    }

    private fun hasPendingUpload(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PENDING_UPLOAD, false)

    /** Records a local edit that still has to reach the cloud, even if this process dies first. */
    fun markPendingUpload(context: Context) {
        initialize(context)
        if (!enabled || syncMode == CloudSyncMode.DownloadOnly) return
        changeGeneration++
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PENDING_UPLOAD, true)
            .putLong(KEY_LAST_EDIT_AT, hlcNow(context)).apply()
    }

    /**
     * Hybrid logical clock for conflict times: wall time, but never behind a remote change already
     * seen, so an edit made after pulling wins over it even when this device's clock runs late.
     */
    private fun hlcNow(context: Context): Long {
        val seen = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_HLC_SEEN, 0L)
        return maxOf(System.currentTimeMillis(), seen + 1)
    }

    private fun noteRemoteTime(context: Context, ms: Long) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (ms > prefs.getLong(KEY_HLC_SEEN, 0L)) prefs.edit().putLong(KEY_HLC_SEEN, ms).apply()
    }

    /**
     * Time to stamp on changes found now: when the edit was made (recorded as it happened), not
     * when this sync happens to run, which may be much later after the process was killed.
     */
    private fun editTimeForOutbox(context: Context): Long {
        val now = hlcNow(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_PENDING_UPLOAD, false)) return now
        val edited = prefs.getLong(KEY_LAST_EDIT_AT, 0L)
        return if (edited > 0L) minOf(edited, now) else now
    }

    /**
     * App moved to the background: run a debounced upload now rather than leaving it on a timer
     * the system may never let fire.
     */
    fun flushPending(
        context: Context,
        snapshotProvider: suspend () -> AppSnapshot,
        onApplied: (AppSnapshot) -> Unit = {},
    ) {
        initialize(context)
        AccountSessionStore.initialize(context)
        if (!enabled || AccountSessionStore.current == null) return
        if (syncMode == CloudSyncMode.DownloadOnly) return
        if (debounceJob?.isActive != true && !hasPendingUpload(context)) return
        syncNow(context, snapshotProvider, onApplied)
    }

    fun setSyncMode(context: Context, mode: CloudSyncMode) {
        initialize(context)
        syncMode = mode
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SYNC_MODE, mode.storageKey)
            .apply()
        if (mode == CloudSyncMode.DownloadOnly) {
            debounceJob?.cancel()
            debounceJob = null
            if (status is CloudSyncStatus.Pending) {
                status = CloudSyncStatus.Idle
            }
        }
    }

    fun onSignedOut(context: Context) {
        debounceJob?.cancel()
        debounceJob = null
        lastSyncedAt = null
        status = CloudSyncStatus.Idle
        sessionExpired = false
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_REMOTE_RECORD_ID)
            .remove(KEY_LAST_SYNCED_AT)
            .remove(KEY_SESSION_EXPIRED)
            .remove(KEY_PENDING_UPLOAD)
            .apply()
        clearBaseline(context)
        IncrementalSyncEngine.clearState(context)
        legacyFallbackActive = false
    }

    fun scheduleSync(
        context: Context,
        snapshotProvider: suspend () -> AppSnapshot,
        onApplied: (AppSnapshot) -> Unit = {},
    ) {
        initialize(context)
        AccountSessionStore.initialize(context)
        if (!enabled || AccountSessionStore.current == null) return
        if (syncMode == CloudSyncMode.DownloadOnly) return
        markPendingUpload(context)
        debounceJob?.cancel()
        status = CloudSyncStatus.Pending
        debounceJob = BackupOperationScope.scope.launch {
            delay(activeDebounceMillis())
            performSync(context.applicationContext, snapshotProvider, onApplied)
        }
    }

    fun syncNow(
        context: Context,
        snapshotProvider: suspend () -> AppSnapshot,
        onApplied: (AppSnapshot) -> Unit = {},
    ) {
        initialize(context)
        AccountSessionStore.initialize(context)
        if (!enabled || AccountSessionStore.current == null) return
        debounceJob?.cancel()
        debounceJob = null
        status = CloudSyncStatus.Syncing
        BackupOperationScope.scope.launch {
            performSync(context.applicationContext, snapshotProvider, onApplied)
        }
    }

    fun syncIfIdle(
        context: Context,
        snapshotProvider: suspend () -> AppSnapshot,
        onApplied: (AppSnapshot) -> Unit = {},
    ) {
        initialize(context)
        AccountSessionStore.initialize(context)
        if (!enabled || AccountSessionStore.current == null) return
        // Upload-only never downloads, so polling only matters when an edit is still waiting to go up.
        if (syncMode == CloudSyncMode.UploadOnly && !hasPendingUpload(context)) return
        if (status is CloudSyncStatus.Pending || status is CloudSyncStatus.Syncing) return
        BackupOperationScope.scope.launch {
            performSync(context.applicationContext, snapshotProvider, onApplied)
        }
    }

    private suspend fun performSync(
        context: Context,
        snapshotProvider: suspend () -> AppSnapshot,
        onApplied: (AppSnapshot) -> Unit,
    ) {
        if (AccountSessionStore.current == null) {
            status = CloudSyncStatus.Idle
            return
        }
        syncMutex.withLock {
            // Re-read inside the lock: a sync that waited on the mutex must not use a token
            // another sync (or a share request) has already replaced.
            val rawSession = AccountSessionStore.current ?: run {
                status = CloudSyncStatus.Idle
                return@withLock
            }
            status = CloudSyncStatus.Syncing
            val generationAtStart = changeGeneration
            try {
                val localSnapshot = snapshotProvider()
                var committedSnapshot: AppSnapshot? = null
                try {
                    withContext(Dispatchers.IO) {
                        var session = validSession(context, rawSession)
                        committedSnapshot = if (!legacyFallbackActive) {
                            try {
                                performIncrementalSync(
                                    context = context,
                                    initialSession = session,
                                    snapshotProvider = snapshotProvider,
                                    initialLocalSnapshot = localSnapshot,
                                    onSessionRefreshed = { session = it },
                                )
                            } catch (_: IncrementalSyncNotSupportedException) {
                                legacyFallbackActive = true
                                performLegacySync(
                                    context = context,
                                    session = session,
                                    snapshotProvider = snapshotProvider,
                                    localSnapshot = localSnapshot,
                                )
                            }
                        } else {
                            performLegacySync(
                                context = context,
                                session = session,
                                snapshotProvider = snapshotProvider,
                                localSnapshot = localSnapshot,
                            )
                        }
                        LocalMediaIndex.recordFromSnapshot(context, committedSnapshot ?: localSnapshot)
                        recordSyncedAccount(context, session)
                    }
                } finally {
                    committedSnapshot?.let { applied ->
                        withContext(Dispatchers.Main.immediate) {
                            onApplied(applied)
                        }
                    }
                }
                val now = System.currentTimeMillis()
                lastSyncedAt = now
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(KEY_LAST_SYNCED_AT, now)
                    .apply()
                if (changeGeneration == generationAtStart) {
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putBoolean(KEY_PENDING_UPLOAD, false).apply()
                }
                if (sessionExpired) setSessionExpired(context, false)
                status = CloudSyncStatus.Idle
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LocalChangedDuringSync) {
                // The user edited while the network round-trip was in flight. Committing the
                // merge would overwrite those edits, so drop this attempt and sync again.
                status = CloudSyncStatus.Pending
                BackupOperationScope.scope.launch {
                    delay(activeDebounceMillis())
                    performSync(context, snapshotProvider, onApplied)
                }
            } catch (_: SessionExpiredException) {
                // Keep the switch, mode, baseline and record id; only the session is dropped, and the
                // sync screen asks the user to sign in again.
                debounceJob?.cancel()
                debounceJob = null
                withContext(Dispatchers.Main.immediate) { AccountSessionStore.expire(context) }
                setSessionExpired(context, true)
                status = CloudSyncStatus.Error(context.getString(R.string.sync_session_expired))
            } catch (error: Throwable) {
                status = CloudSyncStatus.Error(
                    error.userFacingMessage() ?: context.getString(R.string.cloud_sync_failed),
                )
            }
        }
    }

    private suspend fun <T> withAuthRetry(
        context: Context,
        session: AccountSession,
        onSessionRefreshed: (AccountSession) -> Unit,
        block: (AccountSession) -> T,
    ): T {
        return try {
            block(session)
        } catch (_: UnauthorizedSyncException) {
            forceRefresh = true
            val refreshed = validSession(context, session)
            onSessionRefreshed(refreshed)
            block(refreshed)
        }
    }

    private suspend fun performIncrementalSync(
        context: Context,
        initialSession: AccountSession,
        snapshotProvider: suspend () -> AppSnapshot,
        initialLocalSnapshot: AppSnapshot,
        onSessionRefreshed: (AccountSession) -> Unit,
    ): AppSnapshot? {
        var session = initialSession
        val updateSession: (AccountSession) -> Unit = {
            session = it
            onSessionRefreshed(it)
        }
        val acctKey = accountKey(session)
        var state = IncrementalSyncEngine.loadState(context)

        val previousSyncedKey = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SYNCED_ACCOUNT_KEY, null)
            ?.takeIf { it.isNotBlank() }
        if ((state.accountKey != null && state.accountKey != acctKey) ||
            (previousSyncedKey != null && previousSyncedKey != acctKey)
        ) {
            IncrementalSyncEngine.clearState(context)
            state = IncrementalSyncState(accountKey = acctKey)
        } else {
            state.accountKey = acctKey
        }

        val mode = syncMode
        when (mode) {
            CloudSyncMode.UploadOnly -> {
                IncrementalSyncEngine.diffIntoOutbox(initialLocalSnapshot, state, editTimeForOutbox(context))
                if (state.outbox.isEmpty()) {
                    IncrementalSyncEngine.saveState(context, state)
                    return null
                }
                return pushOutboxWithRetry(
                    context = context,
                    initialSession = session,
                    mode = mode,
                    snapshotProvider = snapshotProvider,
                    initialLocalSnapshot = initialLocalSnapshot,
                    pendingPullSnapshot = null,
                    prePullSeq = state.seq,
                    postPullSeq = state.seq,
                    state = state,
                    onSessionRefreshed = updateSession,
                )
            }

            CloudSyncMode.DownloadOnly -> {
                val isInitial = state.seq == 0L
                val (resetTriggered, pullPair) = withAuthRetry(context, session, updateSession) { s ->
                    IncrementalSyncEngine.pullAllChanges(s, state.seq)
                }
                val (pulledItems, latestSeq) = pullPair
                if (resetTriggered) {
                    state.seq = 0L
                    state.versions.clear()
                    state.digests.clear()
                    state.outbox.clear()
                }

                if (isInitial && !resetTriggered && pulledItems.isEmpty()) {
                    val legacy = fetchRemoteBackup(context, session)
                    if (legacy != null) {
                        val compatibleRemote = preserveMissingSections(legacy.backup, initialLocalSnapshot)
                        val withLocalMedia = preserveLocalMedia(compatibleRemote, initialLocalSnapshot)
                        val mediaRestore = LocalMediaIndex.restoreIntoSnapshot(
                            context = context,
                            target = withLocalMedia,
                            localSnapshot = initialLocalSnapshot,
                        )
                        val target = mediaRestore.snapshot
                        val shouldCommit = !snapshotsEquivalent(target, initialLocalSnapshot) || mediaRestore.mediaRestored
                        if (shouldCommit) {
                            ensureLocalUnchanged(snapshotProvider, initialLocalSnapshot)
                            BackupStore.commitCloudSnapshot(context, initialLocalSnapshot, target)
                        }
                        state.digests.clear()
                        IncrementalSyncEngine.extractEntities(target).forEach { (k, e) -> state.digests[k] = e.digest }
                        state.outbox.clear()
                        state.seq = latestSeq
                        IncrementalSyncEngine.saveState(context, state)
                        return if (shouldCommit) target else null
                    }
                    state.seq = latestSeq
                    IncrementalSyncEngine.saveState(context, state)
                    return null
                }

                for (item in pulledItems) {
                    if (item.deleted) {
                        if (item.version > 0) state.versions[item.key] = item.version else state.versions.remove(item.key)
                    } else if (item.version > 0) {
                        state.versions[item.key] = item.version
                    }
                }
                val startEmpty = resetTriggered || (isInitial && state.digests.isEmpty())
                val pullResult = IncrementalSyncEngine.applyPulledItems(
                    context = context,
                    localSnapshot = initialLocalSnapshot,
                    items = pulledItems,
                    startEmpty = startEmpty,
                    protectOutbox = emptySet(),
                )
                if (pullResult.shouldCommit) {
                    ensureLocalUnchanged(snapshotProvider, initialLocalSnapshot)
                    BackupStore.commitCloudSnapshot(context, initialLocalSnapshot, pullResult.snapshot)
                }
                state.seq = latestSeq
                state.digests.clear()
                IncrementalSyncEngine.extractEntities(pullResult.snapshot).forEach { (k, e) -> state.digests[k] = e.digest }
                state.outbox.clear()
                IncrementalSyncEngine.saveState(context, state)
                return if (pullResult.shouldCommit) pullResult.snapshot else null
            }

            CloudSyncMode.Bidirectional -> {
                val isInitial = state.seq == 0L && state.digests.isEmpty()
                if (!isInitial) {
                    IncrementalSyncEngine.diffIntoOutbox(initialLocalSnapshot, state, editTimeForOutbox(context))
                }
                val prePullSeq = state.seq
                val (resetTriggered, pullPair) = withAuthRetry(context, session, updateSession) { s ->
                    IncrementalSyncEngine.pullAllChanges(s, state.seq)
                }
                val (pulledItems, latestSeq) = pullPair
                if (resetTriggered) {
                    state.seq = 0L
                    state.versions.clear()
                    state.digests.clear()
                }

                // Initial migration: seq == 0 and sync_items empty
                if (isInitial && !resetTriggered && pulledItems.isEmpty()) {
                    if (IncrementalSyncEngine.hasMeaningfulLocalData(context, initialLocalSnapshot)) {
                        IncrementalSyncEngine.diffIntoOutbox(initialLocalSnapshot, state, editTimeForOutbox(context))
                        return pushOutboxWithRetry(
                            context = context,
                            initialSession = session,
                            mode = mode,
                            snapshotProvider = snapshotProvider,
                            initialLocalSnapshot = initialLocalSnapshot,
                            pendingPullSnapshot = null,
                            prePullSeq = 0L,
                            postPullSeq = latestSeq,
                            state = state,
                            onSessionRefreshed = updateSession,
                        )
                    }
                    val legacy = fetchRemoteBackup(context, session)
                    if (legacy != null) {
                        val compatibleRemote = preserveMissingSections(legacy.backup, initialLocalSnapshot)
                        val withLocalMedia = preserveLocalMedia(compatibleRemote, initialLocalSnapshot)
                        val mediaRestore = LocalMediaIndex.restoreIntoSnapshot(
                            context = context,
                            target = withLocalMedia,
                            localSnapshot = initialLocalSnapshot,
                        )
                        val target = mediaRestore.snapshot
                        val shouldCommit = !snapshotsEquivalent(target, initialLocalSnapshot) || mediaRestore.mediaRestored
                        IncrementalSyncEngine.diffIntoOutbox(target, state, editTimeForOutbox(context))
                        return pushOutboxWithRetry(
                            context = context,
                            initialSession = session,
                            mode = mode,
                            snapshotProvider = snapshotProvider,
                            initialLocalSnapshot = initialLocalSnapshot,
                            pendingPullSnapshot = if (shouldCommit) target else null,
                            prePullSeq = 0L,
                            postPullSeq = latestSeq,
                            state = state,
                            onSessionRefreshed = updateSession,
                        )
                    }
                    state.seq = latestSeq
                    IncrementalSyncEngine.saveState(context, state)
                    return null
                }

                // Initial sync when server already has incremental items
                if (isInitial && !resetTriggered && pulledItems.isNotEmpty()) {
                    val remoteResult = IncrementalSyncEngine.applyPulledItems(
                        context = context,
                        localSnapshot = initialLocalSnapshot,
                        items = pulledItems,
                        startEmpty = true,
                        protectOutbox = emptySet(),
                    )
                    for (item in pulledItems) {
                        if (item.deleted) {
                            if (item.version > 0) state.versions[item.key] = item.version else state.versions.remove(item.key)
                        } else if (item.version > 0) {
                            state.versions[item.key] = item.version
                        }
                    }

                    if (!IncrementalSyncEngine.hasMeaningfulLocalData(context, initialLocalSnapshot)) {
                        if (remoteResult.shouldCommit) {
                            ensureLocalUnchanged(snapshotProvider, initialLocalSnapshot)
                            BackupStore.commitCloudSnapshot(context, initialLocalSnapshot, remoteResult.snapshot)
                        }
                        state.seq = latestSeq
                        state.digests.clear()
                        IncrementalSyncEngine.extractEntities(remoteResult.snapshot).forEach { (k, e) ->
                            state.digests[k] = e.digest
                        }
                        state.outbox.clear()
                        IncrementalSyncEngine.saveState(context, state)
                        return if (remoteResult.shouldCommit) remoteResult.snapshot else null
                    }

                    val baseSnapshot = readBaseline(context)
                    val merged = CloudSyncMerge.merge(
                        base = baseSnapshot,
                        local = initialLocalSnapshot,
                        remote = remoteResult.snapshot,
                        remoteIsNewer = true,
                    )
                    val withLocalMedia = preserveLocalMedia(merged, initialLocalSnapshot)
                    val mediaRestore = LocalMediaIndex.restoreIntoSnapshot(
                        context = context,
                        target = withLocalMedia,
                        localSnapshot = initialLocalSnapshot,
                    )
                    val target = mediaRestore.snapshot
                    val shouldCommitPull = !snapshotsEquivalent(target, initialLocalSnapshot) || mediaRestore.mediaRestored
                    val remoteEntities = IncrementalSyncEngine.extractEntities(remoteResult.snapshot)
                    IncrementalSyncEngine.queueDiffAgainstReference(target, remoteEntities, state, hlcNow(context))

                    return pushOutboxWithRetry(
                        context = context,
                        initialSession = session,
                        mode = mode,
                        snapshotProvider = snapshotProvider,
                        initialLocalSnapshot = initialLocalSnapshot,
                        pendingPullSnapshot = if (shouldCommitPull) target else null,
                        prePullSeq = 0L,
                        postPullSeq = latestSeq,
                        state = state,
                        onSessionRefreshed = updateSession,
                    )
                }

                // Normal incremental pull + push
                val protectOutbox = state.outbox.keys.toSet()
                for (item in pulledItems) {
                    if (item.key in protectOutbox) continue
                    if (item.deleted) {
                        if (item.version > 0) state.versions[item.key] = item.version else state.versions.remove(item.key)
                    } else if (item.version > 0) {
                        state.versions[item.key] = item.version
                    }
                }

                val pullResult = IncrementalSyncEngine.applyPulledItems(
                    context = context,
                    localSnapshot = initialLocalSnapshot,
                    items = pulledItems,
                    startEmpty = resetTriggered,
                    protectOutbox = protectOutbox,
                )

                val pulledEntities = IncrementalSyncEngine.extractEntities(pullResult.snapshot)
                val updatedDigests = LinkedHashMap<String, String>()
                for ((k, v) in state.digests) {
                    if (k in protectOutbox) updatedDigests[k] = v
                }
                for ((k, entity) in pulledEntities) {
                    if (k !in protectOutbox) updatedDigests[k] = entity.digest
                }
                state.digests.clear()
                state.digests.putAll(updatedDigests)

                val pendingPull = if (pullResult.shouldCommit) pullResult.snapshot else null
                if (state.outbox.isEmpty()) {
                    if (pendingPull != null) {
                        ensureLocalUnchanged(snapshotProvider, initialLocalSnapshot)
                        BackupStore.commitCloudSnapshot(context, initialLocalSnapshot, pendingPull)
                    }
                    state.seq = maxOf(if (resetTriggered) 0L else prePullSeq, latestSeq)
                    IncrementalSyncEngine.saveState(context, state)
                    return pendingPull
                }

                return pushOutboxWithRetry(
                    context = context,
                    initialSession = session,
                    mode = mode,
                    snapshotProvider = snapshotProvider,
                    initialLocalSnapshot = initialLocalSnapshot,
                    pendingPullSnapshot = pendingPull,
                    prePullSeq = if (resetTriggered) 0L else prePullSeq,
                    postPullSeq = latestSeq,
                    state = state,
                    onSessionRefreshed = updateSession,
                )
            }
        }
    }

    private suspend fun pushOutboxWithRetry(
        context: Context,
        initialSession: AccountSession,
        mode: CloudSyncMode,
        snapshotProvider: suspend () -> AppSnapshot,
        initialLocalSnapshot: AppSnapshot,
        pendingPullSnapshot: AppSnapshot?,
        prePullSeq: Long,
        postPullSeq: Long,
        state: IncrementalSyncState,
        onSessionRefreshed: (AccountSession) -> Unit,
    ): AppSnapshot? {
        var session = initialSession
        val updateSession: (AccountSession) -> Unit = {
            session = it
            onSessionRefreshed(it)
        }
        var workingSnapshot = pendingPullSnapshot ?: initialLocalSnapshot
        var needsLocalCommit = pendingPullSnapshot != null
        val sourceId = BackupStore.sourceId(context)
        val allAppliedSeqs = ArrayList<Long>()

        if (state.outbox.isNotEmpty()) {
            val chunks = IncrementalSyncEngine.chunkChanges(state.outbox.values.toList())
            for (chunk in chunks) {
                val sentByKey = chunk.associateBy { IncrementalSyncEngine.entityKey(it.kind, it.entityId) }
                val resp = withAuthRetry(context, session, updateSession) { s ->
                    IncrementalSyncEngine.pushBatchChunk(s, sourceId, chunk)
                }
                IncrementalSyncEngine.recordAppliedAndAdvanceSeq(resp.applied, sentByKey, state)
                resp.applied.forEach { if (it.serverSeq > 0L) allAppliedSeqs.add(it.serverSeq) }

                if (resp.conflicts.isNotEmpty()) {
                    val resolution = IncrementalSyncEngine.resolveConflicts(
                        context = context,
                        mode = mode,
                        currentSnapshot = workingSnapshot,
                        sentByKey = sentByKey,
                        conflicts = resp.conflicts,
                        state = state,
                    )
                    if (resolution.records.isNotEmpty()) {
                        withContext(Dispatchers.Main.immediate) {
                            SyncConflictStore.record(resolution.records)
                        }
                    }
                    if (resolution.localChanged) {
                        workingSnapshot = resolution.snapshot
                        needsLocalCommit = true
                    }
                    if (resolution.retryItems.isNotEmpty()) {
                        for (retryChunk in IncrementalSyncEngine.chunkChanges(resolution.retryItems)) {
                            val retrySentByKey = retryChunk.associateBy {
                                IncrementalSyncEngine.entityKey(it.kind, it.entityId)
                            }
                            val retryResp = withAuthRetry(context, session, updateSession) { s ->
                                IncrementalSyncEngine.pushBatchChunk(s, sourceId, retryChunk)
                            }
                            IncrementalSyncEngine.recordAppliedAndAdvanceSeq(retryResp.applied, retrySentByKey, state)
                            retryResp.applied.forEach { if (it.serverSeq > 0L) allAppliedSeqs.add(it.serverSeq) }
                        }
                    }
                }

                // Checkpoint chunk progress without advancing seq past any un-committed pull.
                state.seq = prePullSeq
                IncrementalSyncEngine.saveState(context, state)
            }
        }

        if (needsLocalCommit) {
            ensureLocalUnchanged(snapshotProvider, initialLocalSnapshot)
            BackupStore.commitCloudSnapshot(context, initialLocalSnapshot, workingSnapshot)
        }

        state.seq = maxOf(prePullSeq, postPullSeq)
        allAppliedSeqs.sort()
        for (s in allAppliedSeqs) {
            if (s == state.seq + 1L) {
                state.seq = s
            }
        }

        val finalEntities = IncrementalSyncEngine.extractEntities(workingSnapshot)
        val remainingOutbox = state.outbox.keys.toSet()
        state.digests.keys.removeAll { it !in remainingOutbox && it !in finalEntities }
        for ((k, entity) in finalEntities) {
            if (k !in remainingOutbox) {
                state.digests[k] = entity.digest
            }
        }
        IncrementalSyncEngine.saveState(context, state)

        return if (needsLocalCommit) workingSnapshot else null
    }

    private suspend fun performLegacySync(
        context: Context,
        session: AccountSession,
        snapshotProvider: suspend () -> AppSnapshot,
        localSnapshot: AppSnapshot,
    ): AppSnapshot? {
        val mode = syncMode
        val targetSnapshot: AppSnapshot
        val shouldApplyLocal: Boolean
        val shouldPushRemote: Boolean
        var committed: AppSnapshot? = null
        var foundConflicts: SyncConflictDetector.Found? = null
        val remote = fetchRemoteBackup(context, session)

        when (mode) {
            CloudSyncMode.UploadOnly -> {
                targetSnapshot = localSnapshot
                shouldApplyLocal = false
                shouldPushRemote = true
            }
            CloudSyncMode.DownloadOnly -> {
                if (remote != null) {
                    val compatibleRemote = preserveMissingSections(remote.backup, localSnapshot)
                    val withLocalMedia = preserveLocalMedia(compatibleRemote, localSnapshot)
                    val mediaRestore = LocalMediaIndex.restoreIntoSnapshot(
                        context = context,
                        target = withLocalMedia,
                        localSnapshot = localSnapshot,
                    )
                    targetSnapshot = mediaRestore.snapshot
                    shouldApplyLocal = !snapshotsEquivalent(targetSnapshot, localSnapshot) || mediaRestore.mediaRestored
                    if (shouldApplyLocal) {
                        ensureLocalUnchanged(snapshotProvider, localSnapshot)
                        BackupStore.commitCloudSnapshot(context, localSnapshot, targetSnapshot)
                        committed = targetSnapshot
                    }
                    shouldPushRemote = false
                } else {
                    targetSnapshot = localSnapshot
                    shouldApplyLocal = false
                    shouldPushRemote = false
                }
            }
            CloudSyncMode.Bidirectional -> {
                val baseSnapshot = readBaseline(context)
                if (remote != null) {
                    val remoteExportedMs = runCatching {
                        Instant.parse(remote.backup.exportedAt).toEpochMilli()
                    }.getOrDefault(0L)
                    val remoteIsNewer = remoteExportedMs >= (lastSyncedAt ?: 0L)
                    val compatibleRemote = preserveMissingSections(remote.backup, localSnapshot)
                    val compatibleBase = preserveMissingSectionsForBase(
                        base = baseSnapshot,
                        remote = remote.backup,
                        local = localSnapshot,
                    )
                    val merged = CloudSyncMerge.merge(
                        base = compatibleBase,
                        local = localSnapshot,
                        remote = compatibleRemote,
                        remoteIsNewer = remoteIsNewer,
                    )
                    foundConflicts = runCatching {
                        SyncConflictDetector.detect(
                            context, compatibleBase, localSnapshot, compatibleRemote, merged,
                            context.getString(R.string.dp_cloud_sync),
                        )
                    }.getOrNull()
                    val mediaRestore = LocalMediaIndex.restoreIntoSnapshot(
                        context = context,
                        target = merged,
                        localSnapshot = localSnapshot,
                    )
                    targetSnapshot = mediaRestore.snapshot
                    shouldApplyLocal = !snapshotsEquivalent(targetSnapshot, localSnapshot) || mediaRestore.mediaRestored
                    if (shouldApplyLocal) {
                        ensureLocalUnchanged(snapshotProvider, localSnapshot)
                        BackupStore.commitCloudSnapshot(context, localSnapshot, targetSnapshot)
                        committed = targetSnapshot
                    }
                    shouldPushRemote = !snapshotsEquivalent(targetSnapshot, remote.backup.data)
                } else {
                    targetSnapshot = localSnapshot
                    shouldApplyLocal = false
                    shouldPushRemote = true
                }
            }
        }

        if (shouldPushRemote) {
            pushSnapshot(context, session, targetSnapshot, remote)
        }
        if (mode != CloudSyncMode.DownloadOnly || committed != null) {
            writeBaseline(context, targetSnapshot)
        }
        foundConflicts?.let { found ->
            withContext(Dispatchers.Main.immediate) {
                SyncConflictStore.record(found.resolved)
            }
        }
        return committed
    }

    @Volatile
    private var forceRefresh = false

    private class LocalChangedDuringSync : RuntimeException()

    private suspend fun ensureLocalUnchanged(
        snapshotProvider: suspend () -> AppSnapshot,
        taken: AppSnapshot,
    ) {
        val latest = withContext(Dispatchers.Main.immediate) { snapshotProvider() }
        if (!snapshotsEquivalent(latest, taken)) throw LocalChangedDuringSync()
    }

    /** Refreshes the PocketBase token when it is missing a user id, near expiry, or was rejected. */
    private suspend fun validSession(context: Context, session: AccountSession): AccountSession {
        if (!forceRefresh && session.userId.isNotBlank() && !tokenExpiresSoon(session.token)) return session
        val refreshed = PocketBaseAccountApi.refreshSession(session)
        AccountSessionStore.save(context, refreshed)
        withContext(Dispatchers.Main.immediate) { AccountSessionStore.current = refreshed }
        forceRefresh = false
        return refreshed
    }

    private fun tokenExpiresSoon(token: String): Boolean = runCatching {
        val payload = token.split('.')[1]
        val json = String(
            android.util.Base64.decode(
                payload,
                android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP,
            ),
            Charsets.UTF_8,
        )
        JSONObject(json).getLong("exp") * 1000L - System.currentTimeMillis() < 24L * 3600_000L
    }.getOrDefault(true)

    private data class RemoteSnapshotRecord(
        val recordId: String,
        val backup: TodoBackup,
        val wire: String,
    )

    private fun preserveMissingSections(remote: TodoBackup, local: AppSnapshot): AppSnapshot {
        val withSections = remote.data.copy(
            preferences = if (remote.includesPreferences) remote.data.preferences else local.preferences,
        )
        return if (remote.includesWebLinks) withSections else preserveMissingWebLinks(withSections, local)
    }

    private fun preserveMissingSectionsForBase(
        base: AppSnapshot?,
        remote: TodoBackup,
        local: AppSnapshot,
    ): AppSnapshot? {
        val withSections = base?.copy(
            preferences = if (remote.includesPreferences) base.preferences else local.preferences,
        ) ?: return null
        return if (remote.includesWebLinks) withSections else preserveMissingWebLinks(withSections, local)
    }

    internal fun preserveLocalMedia(remote: AppSnapshot, local: AppSnapshot): AppSnapshot {
        val localReminders = buildMap {
            local.lists.forEach { list -> list.reminders.forEach { put(it.id, it) } }
            local.recentlyDeleted.forEach { d -> d.reminder?.let { put(it.id, it) } }
        }
        if (localReminders.isEmpty()) return remote

        fun attachMedia(r: ListReminder): ListReminder {
            val lr = localReminders[r.id] ?: return r
            val localSubtasks = lr.subtasks.associateBy { it.id }
            val updatedSubtasks = r.subtasks.map { sub ->
                val lSub = localSubtasks[sub.id]
                val lMedia = lSub?.details?.imageUris.orEmpty()
                val rDetails = sub.details
                if (lMedia.isNotEmpty() && rDetails != null && rDetails.imageUris.isEmpty()) {
                    sub.copy(details = rDetails.copy(imageUris = lMedia))
                } else {
                    sub
                }
            }
            return r.copy(
                imageUris = r.imageUris.ifEmpty { lr.imageUris },
                subtasks = updatedSubtasks,
            )
        }

        return remote.copy(
            lists = remote.lists.map { it.copy(reminders = it.reminders.map(::attachMedia)) },
            recentlyDeleted = remote.recentlyDeleted.map { d ->
                val rem = d.reminder
                if (rem != null) d.copy(reminder = attachMedia(rem)) else d
            },
        )
    }

    /**
     * Same three-way merge the cloud uses, for a snapshot that came from another device over the
     * local network ([LanSyncManager]). Sections the peer's app version does not send stay local.
     */
    internal fun mergeWithPeer(
        context: Context,
        base: AppSnapshot?,
        local: AppSnapshot,
        remote: TodoBackup,
        remoteIsNewer: Boolean,
    ): AppSnapshot {
        val merged = CloudSyncMerge.merge(
            base = preserveMissingSectionsForBase(base = base, remote = remote, local = local),
            local = local,
            remote = preserveMissingSections(remote, local),
            remoteIsNewer = remoteIsNewer,
        )
        return LocalMediaIndex.restoreIntoSnapshot(
            context = context,
            target = preserveLocalMedia(merged, local),
            localSnapshot = local,
        ).snapshot
    }

    /** Base and remote with the sections the peer does not send filled from [local], as the merge saw them. */
    internal fun conflictInputs(base: AppSnapshot?, remote: TodoBackup, local: AppSnapshot): Pair<AppSnapshot, AppSnapshot>? {
        val b = preserveMissingSectionsForBase(base = base, remote = remote, local = local) ?: return null
        return b to preserveMissingSections(remote, local)
    }

    internal fun sameContent(a: AppSnapshot, b: AppSnapshot): Boolean = snapshotsEquivalent(a, b)

    private fun snapshotsEquivalent(a: AppSnapshot, b: AppSnapshot): Boolean =
        BackupCodec.encode("cmp", Instant.EPOCH, a, includeMedia = false, sizeLimits = false) ==
            BackupCodec.encode("cmp", Instant.EPOCH, b, includeMedia = false, sizeLimits = false)

    private fun fetchRemoteBackup(context: Context, session: AccountSession): RemoteSnapshotRecord? {
        val endpoint = "${session.server}/api/collections/$COLLECTION/records?perPage=100"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer ${session.token}")
        }
        try {
            val code = conn.responseCode
            if (code == 404) return null
            if (code == 401 || code == 403) forceRefresh = true
            if (code !in 200..299) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                error("HTTP $code: $err")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val items = JSONObject(body).optJSONArray("items") ?: return null
            var latest: RemoteSnapshotRecord? = null
            var latestTime = Instant.MIN
            for (i in 0 until items.length()) {
                val record = items.optJSONObject(i) ?: continue
                val snapshotRaw = record.optString("snapshot")
                if (snapshotRaw.isBlank()) continue
                val backup = runCatching {
                    BackupCodec.decode(snapshotRaw, expectMediaIncluded = false, sizeLimits = false)
                }.getOrNull() ?: continue
                val exported = runCatching { Instant.parse(backup.exportedAt) }.getOrDefault(Instant.EPOCH)
                if (latest == null || exported.isAfter(latestTime)) {
                    latestTime = exported
                    latest = RemoteSnapshotRecord(record.optString("id"), backup, snapshotRaw)
                }
            }
            if (latest != null && latest.recordId.isNotBlank()) {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                if (prefs.getString(KEY_REMOTE_RECORD_ID, null) != latest.recordId) {
                    prefs.edit().putString(KEY_REMOTE_RECORD_ID, latest.recordId).apply()
                }
            }
            return latest
        } finally {
            conn.disconnect()
        }
    }

    private fun baselineFile(context: Context): File =
        File(context.applicationContext.filesDir, BASELINE_FILE)

    private fun readBaseline(context: Context): AppSnapshot? =
        runCatching {
            val file = baselineFile(context)
            if (!file.exists()) return null
            BackupCodec.decode(file.readText(Charsets.UTF_8), expectMediaIncluded = false, sizeLimits = false).data
        }.getOrNull()

    private fun writeBaseline(context: Context, snapshot: AppSnapshot) {
        runCatching {
            val json = BackupCodec.encode(
                sourceId = "baseline",
                exportedAt = Instant.EPOCH,
                data = snapshot,
                includeMedia = false,
                sizeLimits = false,
            )
            val file = baselineFile(context)
            val tmp = File(file.parentFile, "$BASELINE_FILE.tmp")
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(json, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun clearBaseline(context: Context) {
        runCatching { baselineFile(context).delete() }
    }

    private fun pushSnapshot(
        context: Context,
        session: AccountSession,
        snapshot: AppSnapshot,
        remote: RemoteSnapshotRecord?,
    ) {
        val wire = BackupCodec.encode(
            sourceId = BackupStore.sourceId(context),
            exportedAt = Instant.now(),
            data = snapshot,
            includeMedia = false,
            sizeLimits = false,
        )
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = if (remote == null) wire else BackupCodec.retainingPeerSections(wire, remote.wire)
        val existingId = remote?.recordId?.takeIf { it.isNotBlank() }
        val payload = JSONObject()
            .put("user", session.userId)
            .put("sourceId", BackupStore.sourceId(context))
            .put("snapshot", json)
            .toString()

        val endpoint = if (existingId != null) {
            "${session.server}/api/collections/$COLLECTION/records/$existingId"
        } else {
            "${session.server}/api/collections/$COLLECTION/records"
        }
        val method = if (existingId != null) "PATCH" else "POST"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${session.token}")
        }
        try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code == 404 && existingId != null) {
                prefs.edit().remove(KEY_REMOTE_RECORD_ID).apply()
                pushSnapshot(context, session, snapshot, null)
                return
            }
            if (code == 401 || code == 403) forceRefresh = true
            if (code !in 200..299) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                error("HTTP $code: $err")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val recordId = JSONObject(body).optString("id")
            if (recordId.isNotBlank()) {
                prefs.edit().putString(KEY_REMOTE_RECORD_ID, recordId).apply()
            }
        } finally {
            conn.disconnect()
        }
    }
}
