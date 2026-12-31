package com.todo.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * Owns the manual JSON backup transaction: snapshotting, file IO, preview planning, and the
 * multi-store write with a recovery journal.
 */
/**
 * Application-scoped runner for file reads/writes. A screen-scoped `rememberCoroutineScope`
 * is cancelled as soon as the user leaves the Sync page, which produces Compose's
 * "The coroutine scope left the composition" error when the continuation updates UI state.
 * Backup operations must outlive the page so the journal can finish or roll back.
 */
internal object BackupOperationScope {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
}

internal object BackupStore {

    private const val SETTINGS_PREFS = "todo_app_settings"
    private const val SOURCE_ID_KEY = "backup_source_id"
    private const val MERGE_PREFS = "todo_backup_merge"
    private const val MERGE_KEY = "entries"
    private const val TAG_PREFS = "reminder_tag_catalog"
    private const val TAG_KEY = "tags"
    private const val SMART_PREFS = "todo_smart_prefs"
    private const val TODAY_ORDER_KEY = "today_section_order"

    /** Set when an automatic recovery failed; the Sync screen surfaces this without overwriting. */
    @Volatile
    var recoveryWarning: String? = null
        private set

    fun sourceId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(SOURCE_ID_KEY, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString(SOURCE_ID_KEY, created).commit()
        return created
    }

    fun readTagCatalog(context: Context): List<String> =
        context.applicationContext
            .getSharedPreferences(TAG_PREFS, Context.MODE_PRIVATE)
            .getStringSet(TAG_KEY, emptySet())
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?.sorted()
            .orEmpty()

    fun readTodaySectionOrder(context: Context): List<String> {
        val raw = context.applicationContext
            .getSharedPreferences(SMART_PREFS, Context.MODE_PRIVATE)
            .getString(TODAY_ORDER_KEY, null)
        val parsed = raw?.split(",")
            ?.mapNotNull { name -> TodayTimeBucket.entries.firstOrNull { it.name == name }?.name }
            ?.takeIf { it.size == 3 && it.distinct().size == 3 }
        return parsed ?: TodayTimeBucket.entries.map { it.name }
    }

    fun readGroceryPreferences(context: Context): List<GroceryPreference> =
        SqliteGroceryLexiconRepository.getInstance(context).allUserPreferences()

    fun readMergeMap(context: Context): List<MergeMapEntry> {
        val raw = context.applicationContext
            .getSharedPreferences(MERGE_PREFS, Context.MODE_PRIVATE)
            .getString(MERGE_KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONObject(raw).optJSONArray("entries") ?: return@runCatching emptyList()
            buildList {
                for (index in 0 until array.length()) {
                    val obj = array.optJSONObject(index) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val sourceId = obj.optString("sourceId").takeIf { it.isNotBlank() } ?: continue
                    val kind = obj.optString("kind").takeIf { it.isNotBlank() } ?: continue
                    val sourceEntityId = obj.optString("sourceEntityId").takeIf { it.isNotBlank() } ?: continue
                    val digest = obj.optString("digest").takeIf { it.isNotBlank() } ?: continue
                    val localId = obj.optString("localId").takeIf { it.isNotBlank() } ?: continue
                    add(
                        MergeMapEntry(
                            id = id,
                            sourceId = sourceId,
                            kind = kind,
                            sourceEntityId = sourceEntityId,
                            digest = digest,
                            localId = localId,
                            localDigest = obj.optString("localDigest"),
                            createdAt = obj.optLong("createdAt", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun export(
        context: Context,
        snapshot: AppSnapshot,
        uri: Uri,
        includeMedia: Boolean = true,
    ): ExportSummary {
        val json = BackupCodec.encode(
            sourceId = sourceId(context),
            exportedAt = Instant.now(),
            data = snapshot,
            includeMedia = includeMedia,
        )
        val bytes = json.toByteArray(Charsets.UTF_8)
        if (bytes.size > BACKUP_MAX_BYTES) {
            throw BackupException(BackupError.TooLarge)
        }
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw BackupException(BackupError.CannotOpenForWriting)
        output.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
        return ExportSummary(
            bytes = bytes.size,
            lists = snapshot.lists.size,
            reminders = snapshot.reminderCount,
        )
    }

    fun read(context: Context, uri: Uri): TodoBackup {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw BackupException(BackupError.CannotOpen)
        val bytes = input.use(::readLimited)
        if (bytes.isEmpty()) throw BackupException(BackupError.EmptyFile)
        val text = String(bytes, Charsets.UTF_8)
        return runCatching { BackupCodec.decode(text, expectMediaIncluded = null) }
            .getOrElse { error ->
                if (error is BackupException) throw error
                throw BackupException(BackupError.InvalidFormat, error.message)
            }
    }

    fun preview(
        context: Context,
        current: AppSnapshot,
        backup: TodoBackup,
        mode: ImportMode,
    ): ImportPreview {
        val plan = when (mode) {
            ImportMode.Replace -> ImportMergePlanner.replace(backup)
            ImportMode.Merge -> ImportMergePlanner.merge(current, backup, readMergeMap(context))
        }
        val warnings = plan.warnings + if (backup.repairedIds > 0) {
            listOf(ImportWarning.DuplicateIdsRepaired)
        } else {
            emptyList()
        }
        return ImportPreview(
            backup = backup,
            mode = mode,
            result = plan.snapshot.copy(
                preferences = if (backup.includesPreferences) plan.snapshot.preferences else current.preferences,
            ),
            counts = plan.counts,
            newMappingEntries = plan.entries,
            warnings = warnings.distinct(),
        )
    }

    /**
     * Atomically persists a merged cloud-sync [target] snapshot using the recovery journal while
     * preserving existing manual-import merge history.
     */
    fun commitCloudSnapshot(
        context: Context,
        previous: AppSnapshot,
        target: AppSnapshot,
    ) {
        TodoBackgroundSaver.awaitIdle()
        synchronized(TodoPersistenceLock) {
            val journal = RecoveryJournal(File(context.filesDir, RecoveryJournal.DIRECTORY_NAME))
            val existingMap = readMergeMap(context)
            val snapshotJson = BackupCodec.encode(
                sourceId = "internal",
                exportedAt = Instant.now(),
                data = previous,
                includeMedia = true,
                sizeLimits = false,
            )
            journal.prepare(
                RecoveryJournal.Snapshot(
                    backupJson = snapshotJson,
                    mergeJson = writeMergeJson(existingMap),
                ),
            )
            try {
                ReminderAlarmScheduler.cancelAll(context, previous.lists)
                journal.markApplying()
                writeAll(
                    context = context,
                    snapshot = target,
                    mergeEntries = existingMap,
                )
                journal.markCommitted()
                ReminderAlarmScheduler.scheduleAll(context, target.lists)
                journal.cleanup()
                recoveryWarning = null
            } catch (error: Throwable) {
                val restored = runCatching { restore(context, journal) }.isSuccess
                if (restored) {
                    journal.markRolledBack()
                    journal.cleanup()
                    throw BackupException(BackupError.CloudSaveRestored, error.message)
                }
                journal.markFailed()
                throw BackupException(BackupError.CloudSavePending, error.message)
            }
        }
    }

    fun apply(context: Context, current: AppSnapshot, preview: ImportPreview): ImportOutcome {
        TodoBackgroundSaver.awaitIdle()
        synchronized(TodoPersistenceLock) {
            val journal = RecoveryJournal(File(context.filesDir, RecoveryJournal.DIRECTORY_NAME))
            val oldMap = readMergeMap(context)
            val snapshotJson = BackupCodec.encode(
                sourceId = "internal",
                exportedAt = Instant.now(),
                data = current,
                includeMedia = true,
                sizeLimits = false,
            )
            journal.prepare(
                RecoveryJournal.Snapshot(
                    backupJson = snapshotJson,
                    mergeJson = writeMergeJson(oldMap),
                ),
            )
            try {
                ReminderAlarmScheduler.cancelAll(context, current.lists)
                journal.markApplying()
                writeAll(
                    context = context,
                    snapshot = preview.result,
                    mergeEntries = if (preview.mode == ImportMode.Replace) {
                        preview.newMappingEntries
                    } else {
                        val updatedByKey = LinkedHashMap<Triple<String, String, String>, MergeMapEntry>(
                            oldMap.size + preview.newMappingEntries.size,
                        )
                        oldMap.forEach { entry ->
                            updatedByKey[Triple(entry.sourceId, entry.kind, entry.sourceEntityId)] = entry
                        }
                        preview.newMappingEntries.forEach { entry ->
                            updatedByKey[Triple(entry.sourceId, entry.kind, entry.sourceEntityId)] = entry
                        }
                        updatedByKey.values.toList()
                    },
                )
                journal.markCommitted()
                ReminderAlarmScheduler.scheduleAll(context, preview.result.lists)
                journal.cleanup()
                recoveryWarning = null
                return ImportOutcome(
                    snapshot = preview.result,
                    counts = preview.counts,
                    warnings = preview.warnings,
                )
            } catch (error: Throwable) {
                val restored = runCatching { restore(context, journal) }.isSuccess
                if (restored) {
                    journal.markRolledBack()
                    journal.cleanup()
                    throw BackupException(BackupError.ImportRestored, error.message)
                }
                journal.markFailed()
                throw BackupException(BackupError.ImportPending, error.message)
            }
        }
    }

    /**
     * Restores a snapshot left behind by a process death. Must run before any store read or alarm
     * scheduling. Returns true when data was rolled back.
     */
    fun recoverIfNeeded(context: Context): Boolean {
        synchronized(TodoPersistenceLock) {
            val journal = RecoveryJournal(File(context.filesDir, RecoveryJournal.DIRECTORY_NAME))
            return when (journal.phase()) {
                RecoveryJournal.Phase.READY,
                RecoveryJournal.Phase.APPLYING,
                RecoveryJournal.Phase.FAILED,
                -> {
                    val restored = runCatching { restore(context, journal) }.isSuccess
                    if (restored) {
                        journal.markRolledBack()
                        journal.cleanup()
                        recoveryWarning = null
                        true
                    } else {
                        journal.markFailed()
                        recoveryWarning = "A previous import could not be restored. The recovery snapshot was kept."
                        false
                    }
                }
                RecoveryJournal.Phase.COMMITTED -> {
                    journal.cleanup()
                    false
                }
                RecoveryJournal.Phase.ROLLED_BACK,
                null,
                -> false
            }
        }
    }

    private fun restore(context: Context, journal: RecoveryJournal) {
        val snapshot = journal.readSnapshot()
            ?: throw BackupException(BackupError.SaveFailed, "Recovery snapshot is missing.")
        val data = BackupCodec.decodeSnapshot(snapshot.backupJson, sizeLimits = false)
        val entries = parseMergeJson(snapshot.mergeJson)
        writeAll(context, data, entries)
        ReminderAlarmScheduler.scheduleAll(context, data.lists)
    }

    private fun writeAll(
        context: Context,
        snapshot: AppSnapshot,
        mergeEntries: List<MergeMapEntry>,
    ) {
        if (!UserListStore.saveNow(context, snapshot.lists)) {
            throw BackupException(BackupError.SaveFailed, "Could not save lists.")
        }
        if (!UserListStore.savePinnedListIdsNow(context, snapshot.pinnedListIds)) {
            throw BackupException(BackupError.SaveFailed, "Could not save pinned lists.")
        }
        if (!UserListStore.saveSmartListPreferencesNow(context, snapshot.smartListPreferences)) {
            throw BackupException(BackupError.SaveFailed, "Could not save Smart List settings.")
        }
        if (!ListTemplateStore.saveNow(context, snapshot.templates)) {
            throw BackupException(BackupError.SaveFailed, "Could not save templates.")
        }
        if (!RecentlyDeletedStore.saveNow(context, snapshot.recentlyDeleted)) {
            throw BackupException(BackupError.SaveFailed, "Could not save Recently Deleted.")
        }
        if (!writeTagCatalogNow(context, snapshot.tagCatalog)) {
            throw BackupException(BackupError.SaveFailed, "Could not save tags.")
        }
        if (!writeTodaySectionOrderNow(context, snapshot.todaySectionOrder)) {
            throw BackupException(BackupError.SaveFailed, "Could not save Today sections.")
        }
        SqliteGroceryLexiconRepository.getInstance(context)
            .replaceAllUserPreferences(snapshot.groceryPreferences)
        if (!PreferencesBackup.write(context, snapshot.preferences)) {
            throw BackupException(BackupError.SaveFailed, "Could not save settings.")
        }
        if (!saveMergeMapNow(context, mergeEntries)) {
            throw BackupException(BackupError.SaveFailed, "Could not save import history.")
        }
    }

    private fun writeTagCatalogNow(context: Context, tags: List<String>): Boolean =
        context.applicationContext
            .getSharedPreferences(TAG_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(TAG_KEY, tags.toSet())
            .commit()

    private fun writeTodaySectionOrderNow(context: Context, order: List<String>): Boolean =
        context.applicationContext
            .getSharedPreferences(SMART_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(TODAY_ORDER_KEY, order.joinToString(","))
            .commit()

    private fun saveMergeMapNow(context: Context, entries: List<MergeMapEntry>): Boolean =
        context.applicationContext
            .getSharedPreferences(MERGE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(MERGE_KEY, writeMergeJson(entries))
            .commit()

    private fun writeMergeJson(entries: List<MergeMapEntry>): String = JSONObject().apply {
        put("version", 1)
        put(
            "entries",
            JSONArray().apply {
                entries.forEach { entry ->
                    put(
                        JSONObject()
                            .put("id", entry.id)
                            .put("sourceId", entry.sourceId)
                            .put("kind", entry.kind)
                            .put("sourceEntityId", entry.sourceEntityId)
                            .put("digest", entry.digest)
                            .put("localId", entry.localId)
                            .put("localDigest", entry.localDigest)
                            .put("createdAt", entry.createdAt),
                    )
                }
            },
        )
    }.toString()

    private fun parseMergeJson(raw: String): List<MergeMapEntry> = runCatching {
        val array = JSONObject(raw).optJSONArray("entries") ?: return@runCatching emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                add(
                    MergeMapEntry(
                        id = obj.optString("id"),
                        sourceId = obj.optString("sourceId"),
                        kind = obj.optString("kind"),
                        sourceEntityId = obj.optString("sourceEntityId"),
                        digest = obj.optString("digest"),
                        localId = obj.optString("localId"),
                        localDigest = obj.optString("localDigest"),
                        createdAt = obj.optLong("createdAt"),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun readLimited(input: InputStream): ByteArray {
        val buffer = ByteArray(64 * 1024)
        var total = 0
        val output = java.io.ByteArrayOutputStream()
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > BACKUP_MAX_BYTES) {
                throw BackupException(BackupError.TooLarge)
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    /** Convenience for the export snapshot; callers provide in-memory lists. */
    fun snapshot(
        context: Context,
        lists: List<UserList>,
        pinnedListIds: List<String>,
        smartListPreferences: List<SmartListPreference>,
        templates: List<ListTemplate>,
        recentlyDeleted: List<DeletedReminder>,
    ): AppSnapshot {
        TodoBackgroundSaver.awaitIdle()
        return AppSnapshot(
            lists = lists,
            pinnedListIds = pinnedListIds,
            smartListPreferences = smartListPreferences,
            templates = templates,
            recentlyDeleted = recentlyDeleted,
            tagCatalog = readTagCatalog(context),
            todaySectionOrder = readTodaySectionOrder(context),
            groceryPreferences = readGroceryPreferences(context),
            preferences = PreferencesBackup.read(context),
        )
    }
}
