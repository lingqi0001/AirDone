package com.todo.app

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

internal const val INCREMENTAL_SYNC_FILE = "cloud_sync_incremental.json"
private const val SYNC_CHANGES_LIMIT = 500
private const val SYNC_BATCH_CHUNK_SIZE = 200

internal class IncrementalSyncNotSupportedException : RuntimeException("Incremental sync endpoint returned 404")

internal class UnauthorizedSyncException(val code: Int) : RuntimeException("HTTP $code")

internal data class PendingSyncChange(
    val kind: String,
    val entityId: String,
    val op: String, // "upsert" | "delete"
    val baseVersion: Int,
    val clientUpdatedAt: Long,
    val payload: JSONObject?,
    val digest: String,
)

internal data class IncrementalSyncState(
    var accountKey: String? = null,
    var seq: Long = 0L,
    val versions: MutableMap<String, Int> = linkedMapOf(),
    val digests: MutableMap<String, String> = linkedMapOf(),
    val outbox: MutableMap<String, PendingSyncChange> = linkedMapOf(),
) {
    fun deepCopy(): IncrementalSyncState = IncrementalSyncState(
        accountKey = accountKey,
        seq = seq,
        versions = LinkedHashMap(versions),
        digests = LinkedHashMap(digests),
        outbox = LinkedHashMap(outbox),
    )
}

internal data class ExtractedEntity(
    val kind: String,
    val entityId: String,
    val payload: JSONObject,
    val digest: String,
) {
    val key: String get() = IncrementalSyncEngine.entityKey(kind, entityId)
}

internal data class RemoteSyncItem(
    val kind: String,
    val entityId: String,
    val payload: JSONObject?,
    val deleted: Boolean,
    val version: Int,
    val serverSeq: Long,
    val updatedBy: String,
    val clientUpdatedAt: Long,
    val deletedAt: Long?,
) {
    val key: String get() = IncrementalSyncEngine.entityKey(kind, entityId)
}

internal data class SyncChangesResponse(
    val resetRequired: Boolean,
    val items: List<RemoteSyncItem>,
    val nextSeq: Long,
    val latestSeq: Long,
    val hasMore: Boolean,
)

internal data class SyncAppliedItem(
    val kind: String,
    val entityId: String,
    val version: Int,
    val serverSeq: Long,
    val deleted: Boolean,
) {
    val key: String get() = IncrementalSyncEngine.entityKey(kind, entityId)
}

internal data class SyncConflictItem(
    val kind: String,
    val entityId: String,
    val reason: String,
    val serverItem: RemoteSyncItem?,
) {
    val key: String get() = IncrementalSyncEngine.entityKey(kind, entityId)
}

internal data class SyncBatchResponse(
    val applied: List<SyncAppliedItem>,
    val conflicts: List<SyncConflictItem>,
    val latestSeq: Long,
)

internal data class PullApplicationResult(
    val snapshot: AppSnapshot,
    val shouldCommit: Boolean,
    val mediaRestored: Boolean,
)

internal data class ConflictResolutionResult(
    val snapshot: AppSnapshot,
    val localChanged: Boolean,
    val retryItems: List<PendingSyncChange>,
    val records: List<AutoResolvedConflict> = emptyList(),
)

internal object IncrementalSyncEngine {
    /** Told the conflict time of every pulled item, to keep the local clock ahead of it. */
    @Volatile var remoteTimeObserver: ((Long) -> Unit)? = null

    const val KIND_LIST = "list"
    const val KIND_REMINDER = "reminder"
    const val KIND_TEMPLATE = "template"
    const val KIND_DELETED_REMINDER = "deleted_reminder"
    const val KIND_SINGLETON_PREFS = "singleton_prefs"

    const val PREFS_ID_REMINDERS_META = "reminders_meta"
    const val PREFS_ID_GROUP_PREFIX = "pref_group:"

    // An upgrade can leave unrelated entities in both the digest index and the pending queue.
    // They must never become tombstones just because this edition has no store for them.
    private fun supports(kind: String, id: String): Boolean = when (kind) {
        KIND_LIST, KIND_REMINDER, KIND_TEMPLATE, KIND_DELETED_REMINDER -> true
        KIND_SINGLETON_PREFS -> id == PREFS_ID_REMINDERS_META ||
            (id.startsWith(PREFS_ID_GROUP_PREFIX) && PreferencesBackup.knows(id.removePrefix(PREFS_ID_GROUP_PREFIX)))
        else -> false
    }

    fun entityKey(kind: String, entityId: String): String = "$kind:$entityId"

    private fun splitEntityKey(key: String): Pair<String, String>? {
        val idx = key.indexOf(':')
        if (idx <= 0 || idx >= key.length - 1) return null
        return (key.substring(0, idx) to key.substring(idx + 1)).takeIf { (kind, id) -> supports(kind, id) }
    }

    // -----------------------------------------------------------------------------------------
    // State persistence (cloud_sync_incremental.json)
    // -----------------------------------------------------------------------------------------

    private fun stateFile(context: Context): File =
        File(context.applicationContext.filesDir, INCREMENTAL_SYNC_FILE)

    fun loadState(context: Context): IncrementalSyncState = runCatching {
        val file = stateFile(context)
        if (!file.exists()) return IncrementalSyncState()
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val accountKey = root.optString("accountKey").takeIf { it.isNotBlank() }
        val seq = root.optLong("seq", 0L).coerceAtLeast(0L)
        val versions = linkedMapOf<String, Int>()
        root.optJSONObject("versions")?.let { vObj ->
            val keys = vObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (splitEntityKey(k) == null) continue
                versions[k] = vObj.optInt(k, 0)
            }
        }
        val digests = linkedMapOf<String, String>()
        root.optJSONObject("digests")?.let { dObj ->
            val keys = dObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (splitEntityKey(k) == null) continue
                val d = dObj.optString(k)
                if (d.isNotEmpty()) digests[k] = d
            }
        }
        val outbox = linkedMapOf<String, PendingSyncChange>()
        root.optJSONObject("outbox")?.let { oObj ->
            val keys = oObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (splitEntityKey(k) == null) continue
                val itemObj = oObj.optJSONObject(k) ?: continue
                val kind = itemObj.optString("kind").takeIf { it.isNotBlank() } ?: continue
                val entityId = itemObj.optString("entity_id").takeIf { it.isNotBlank() } ?: continue
                if (!supports(kind, entityId)) continue
                val op = itemObj.optString("op").takeIf { it == "upsert" || it == "delete" } ?: continue
                val baseVersion = itemObj.optInt("base_version", 0)
                val clientUpdatedAt = itemObj.optLong("client_updated_at", 0L)
                val payload = if (op == "upsert") itemObj.optJSONObject("payload") else null
                if (op == "upsert" && payload == null) continue
                val digest = itemObj.optString("digest")
                outbox[entityKey(kind, entityId)] = PendingSyncChange(
                    kind = kind,
                    entityId = entityId,
                    op = op,
                    baseVersion = baseVersion,
                    clientUpdatedAt = clientUpdatedAt,
                    payload = payload,
                    digest = digest,
                )
            }
        }
        IncrementalSyncState(
            accountKey = accountKey,
            seq = seq,
            versions = versions,
            digests = digests,
            outbox = outbox,
        )
    }.getOrDefault(IncrementalSyncState())

    fun saveState(context: Context, state: IncrementalSyncState) {
        runCatching {
            val root = JSONObject().apply {
                state.accountKey?.let { put("accountKey", it) }
                put("seq", state.seq)
                put("versions", JSONObject().apply {
                    state.versions.forEach { (k, v) -> put(k, v) }
                })
                put("digests", JSONObject().apply {
                    state.digests.forEach { (k, d) -> put(k, d) }
                })
                put("outbox", JSONObject().apply {
                    state.outbox.forEach { (k, change) ->
                        put(k, JSONObject().apply {
                            put("kind", change.kind)
                            put("entity_id", change.entityId)
                            put("op", change.op)
                            put("base_version", change.baseVersion)
                            put("client_updated_at", change.clientUpdatedAt)
                            if (change.op == "upsert" && change.payload != null) {
                                put("payload", change.payload)
                            }
                            put("digest", change.digest)
                        })
                    }
                })
            }
            val file = stateFile(context)
            val tmp = File(file.parentFile, "$INCREMENTAL_SYNC_FILE.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    fun clearState(context: Context) {
        runCatching { stateFile(context).delete() }
        runCatching { File(context.applicationContext.filesDir, "$INCREMENTAL_SYNC_FILE.tmp").delete() }
    }

    // -----------------------------------------------------------------------------------------
    // Canonical entity extraction & diffing
    // -----------------------------------------------------------------------------------------

    fun extractEntities(snapshot: AppSnapshot): LinkedHashMap<String, ExtractedEntity> {
        val out = LinkedHashMap<String, ExtractedEntity>()
        fun add(kind: String, entityId: String, payload: JSONObject) {
            val digest = BackupCodec.digestOf(payload)
            out[entityKey(kind, entityId)] = ExtractedEntity(kind, entityId, payload, digest)
        }

        snapshot.lists.forEachIndexed { idx, list ->
            val listJson = writeUserLists(listOf(list.copy(reminders = emptyList(), count = 0))).getJSONObject(0)
            listJson.remove("reminders")
            listJson.remove("count")
            listJson.put("order", idx)
            add(KIND_LIST, list.id, listJson)

            list.reminders.forEachIndexed { remIdx, reminder ->
                val stripped = BackupCodec.stripReminderMedia(reminder)
                val remJson = writeReminders(listOf(stripped)).getJSONObject(0)
                remJson.put("listId", list.id)
                remJson.put("order", remIdx)
                add(KIND_REMINDER, reminder.id, remJson)
            }
        }

        snapshot.templates.forEach { template ->
            val stripped = BackupCodec.stripTemplateMedia(template)
            val json = writeTemplates(listOf(stripped)).getJSONObject(0)
            add(KIND_TEMPLATE, template.id, json)
        }

        snapshot.recentlyDeleted.forEach { del ->
            val stripped = BackupCodec.stripDeletedMedia(del)
            val remJson = writeReminders(listOf(stripped.reminder)).getJSONObject(0)
            val json = JSONObject().apply {
                put("deletedAt", stripped.deletedAt)
                if (!stripped.originalListId.isNullOrBlank()) {
                    put("originalListId", stripped.originalListId)
                }
                put("reminder", remJson)
            }
            add(KIND_DELETED_REMINDER, del.reminder.id, json)
        }

        add(KIND_SINGLETON_PREFS, PREFS_ID_REMINDERS_META, encodeRemindersMeta(snapshot))

        snapshot.preferences
            .filter { PreferencesBackup.knows(it.name) }
            .forEach { group ->
                add(KIND_SINGLETON_PREFS, "$PREFS_ID_GROUP_PREFIX${group.name}", BackupCodec.writePreferenceGroup(group))
            }

        return out
    }

    private fun encodeRemindersMeta(snapshot: AppSnapshot): JSONObject = JSONObject().apply {
        put("pinnedListIds", JSONArray(snapshot.pinnedListIds))
        put(
            "smartListPreferences",
            JSONArray().apply {
                snapshot.smartListPreferences.forEach { pref ->
                    put(JSONObject().put("id", pref.id).put("isVisible", pref.isVisible))
                }
            },
        )
        put("tagCatalog", JSONArray(snapshot.tagCatalog))
        put("todaySectionOrder", JSONArray(snapshot.todaySectionOrder))
        put(
            "groceryPreferences",
            JSONArray().apply {
                snapshot.groceryPreferences
                    .sortedWith(compareBy({ it.listId }, { it.normalizedItem }))
                    .forEach { pref ->
                        put(
                            JSONObject()
                                .put("listId", pref.listId)
                                .put("normalizedItem", pref.normalizedItem)
                                .put("categoryId", pref.category.id),
                        )
                    }
            },
        )
    }

    fun diffIntoOutbox(
        localSnapshot: AppSnapshot,
        state: IncrementalSyncState,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        state.outbox.entries.removeAll { !supports(it.value.kind, it.value.entityId) }
        val localEntities = extractEntities(localSnapshot)
        for ((key, entity) in localEntities) {
            val baseDigest = state.digests[key]
            if (baseDigest != entity.digest) {
                val existing = state.outbox[key]
                if (existing != null && existing.op == "upsert" && existing.digest == entity.digest) {
                    continue
                }
                state.outbox[key] = PendingSyncChange(
                    kind = entity.kind,
                    entityId = entity.entityId,
                    op = "upsert",
                    baseVersion = existing?.baseVersion ?: (state.versions[key] ?: 0),
                    clientUpdatedAt = nowMs,
                    payload = entity.payload,
                    digest = entity.digest,
                )
            } else {
                // Reverted locally back to the synced baseline.
                state.outbox.remove(key)
            }
        }
        for (key in state.digests.keys) {
            if (key !in localEntities) {
                val existing = state.outbox[key]
                if (existing != null && existing.op == "delete") continue
                val (kind, entityId) = splitEntityKey(key) ?: continue
                state.outbox[key] = PendingSyncChange(
                    kind = kind,
                    entityId = entityId,
                    op = "delete",
                    baseVersion = existing?.baseVersion ?: (state.versions[key] ?: 0),
                    clientUpdatedAt = nowMs,
                    payload = null,
                    digest = "",
                )
            }
        }
    }

    /**
     * Queues only entities in [targetSnapshot] whose digest differs from [referenceEntities],
     * used after an initial migration merge when remote already had data.
     */
    fun queueDiffAgainstReference(
        targetSnapshot: AppSnapshot,
        referenceEntities: Map<String, ExtractedEntity>,
        state: IncrementalSyncState,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        state.outbox.clear()
        val targetEntities = extractEntities(targetSnapshot)
        for ((key, entity) in targetEntities) {
            val ref = referenceEntities[key]
            if (ref == null || ref.digest != entity.digest) {
                state.outbox[key] = PendingSyncChange(
                    kind = entity.kind,
                    entityId = entity.entityId,
                    op = "upsert",
                    baseVersion = state.versions[key] ?: 0,
                    clientUpdatedAt = nowMs,
                    payload = entity.payload,
                    digest = entity.digest,
                )
            } else {
                state.digests[key] = entity.digest
            }
        }
        for (key in referenceEntities.keys) {
            if (key !in targetEntities) {
                val (kind, entityId) = splitEntityKey(key) ?: continue
                state.outbox[key] = PendingSyncChange(
                    kind = kind,
                    entityId = entityId,
                    op = "delete",
                    baseVersion = state.versions[key] ?: 0,
                    clientUpdatedAt = nowMs,
                    payload = null,
                    digest = "",
                )
            }
        }
    }

    fun hasMeaningfulLocalData(context: Context, snapshot: AppSnapshot): Boolean {
        val defaultList = UserListStore.defaultLists(context).firstOrNull()
        val hasCustomLists = snapshot.lists.size > 1 ||
            snapshot.lists.any { list ->
                list.reminders.isNotEmpty() ||
                    list.sections.isNotEmpty() ||
                    list.id != "reminders" ||
                    (defaultList != null && list.name != defaultList.name) ||
                    list.isGroup ||
                    list.columns ||
                    list.showCompleted ||
                    list.sort != "manual" ||
                    !list.ascending
            }
        return hasCustomLists ||
            snapshot.pinnedListIds.isNotEmpty() ||
            snapshot.templates.isNotEmpty() ||
            snapshot.recentlyDeleted.isNotEmpty() ||
            snapshot.tagCatalog.isNotEmpty() ||
            snapshot.groceryPreferences.isNotEmpty()
    }

    // -----------------------------------------------------------------------------------------
    // HTTP Transport
    // -----------------------------------------------------------------------------------------

    fun pullAllChanges(
        session: AccountSession,
        sinceSeq: Long,
    ): Pair<Boolean, Pair<List<RemoteSyncItem>, Long>> {
        var cursorSeq = sinceSeq.coerceAtLeast(0L)
        var resetTriggered = false
        val allItems = ArrayList<RemoteSyncItem>()
        var latestSeq = cursorSeq

        while (true) {
            val response = fetchChangesPage(session, cursorSeq)
            if (response.resetRequired) {
                resetTriggered = true
                if (cursorSeq > 0L) {
                    cursorSeq = 0L
                    allItems.clear()
                    continue
                }
            }
            allItems.addAll(response.items)
            latestSeq = maxOf(latestSeq, response.latestSeq)
            if (!response.hasMore || response.nextSeq <= cursorSeq) {
                latestSeq = maxOf(latestSeq, response.nextSeq)
                break
            }
            cursorSeq = response.nextSeq
        }

        return resetTriggered to (allItems to latestSeq)
    }

    private fun fetchChangesPage(session: AccountSession, sinceSeq: Long): SyncChangesResponse {
        val endpoint = "${session.server}/api/todo/sync/changes?since_seq=$sinceSeq&limit=$SYNC_CHANGES_LIMIT"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer ${session.token}")
        }
        try {
            val code = conn.responseCode
            if (code == 404) throw IncrementalSyncNotSupportedException()
            if (code == 401 || code == 403) throw UnauthorizedSyncException(code)
            if (code !in 200..299) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                error("HTTP $code: $err")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val resetRequired = json.optBoolean("reset_required", false)
            val itemsArr = json.optJSONArray("items") ?: JSONArray()
            val items = ArrayList<RemoteSyncItem>(itemsArr.length())
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.optJSONObject(i) ?: continue
                parseRemoteSyncItem(obj)?.let(items::add)
            }
            val nextSeq = json.optLong("next_seq", sinceSeq)
            val latestSeq = json.optLong("latest_seq", nextSeq)
            val hasMore = json.optBoolean("has_more", false)
            return SyncChangesResponse(
                resetRequired = resetRequired,
                items = items,
                nextSeq = nextSeq,
                latestSeq = latestSeq,
                hasMore = hasMore,
            )
        } finally {
            conn.disconnect()
        }
    }

    fun pushBatchChunk(
        session: AccountSession,
        sourceId: String,
        changes: List<PendingSyncChange>,
    ): SyncBatchResponse {
        val endpoint = "${session.server}/api/todo/sync/batch"
        val bodyJson = JSONObject().apply {
            put("source_id", sourceId)
            put(
                "changes",
                JSONArray().apply {
                    changes.forEach { ch ->
                        put(
                            JSONObject().apply {
                                put("kind", ch.kind)
                                put("entity_id", ch.entityId)
                                put("op", ch.op)
                                put("base_version", ch.baseVersion)
                                put("client_updated_at", ch.clientUpdatedAt)
                                if (ch.op == "upsert" && ch.payload != null) {
                                    put("payload", ch.payload)
                                }
                            },
                        )
                    }
                },
            )
        }.toString()

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${session.token}")
        }
        try {
            conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code == 404) throw IncrementalSyncNotSupportedException()
            if (code == 401 || code == 403) throw UnauthorizedSyncException(code)
            if (code !in 200..299) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                error("HTTP $code: $err")
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(text)

            val appliedArr = json.optJSONArray("applied") ?: JSONArray()
            val applied = ArrayList<SyncAppliedItem>(appliedArr.length())
            for (i in 0 until appliedArr.length()) {
                val o = appliedArr.optJSONObject(i) ?: continue
                val kind = o.optString("kind").takeIf { it.isNotBlank() } ?: continue
                val entityId = o.optString("entity_id").takeIf { it.isNotBlank() } ?: continue
                applied.add(
                    SyncAppliedItem(
                        kind = kind,
                        entityId = entityId,
                        version = o.optInt("version", 0),
                        serverSeq = o.optLong("server_seq", 0L),
                        deleted = o.optBoolean("deleted", false),
                    ),
                )
            }

            val conflictsArr = json.optJSONArray("conflicts") ?: JSONArray()
            val conflicts = ArrayList<SyncConflictItem>(conflictsArr.length())
            for (i in 0 until conflictsArr.length()) {
                val o = conflictsArr.optJSONObject(i) ?: continue
                val kind = o.optString("kind").takeIf { it.isNotBlank() } ?: continue
                val entityId = o.optString("entity_id").takeIf { it.isNotBlank() } ?: continue
                conflicts.add(
                    SyncConflictItem(
                        kind = kind,
                        entityId = entityId,
                        reason = o.optString("reason", "version_mismatch"),
                        serverItem = o.optJSONObject("server_item")?.let(::parseRemoteSyncItem),
                    ),
                )
            }

            val latestSeq = json.optLong("latest_seq", 0L)
            return SyncBatchResponse(applied = applied, conflicts = conflicts, latestSeq = latestSeq)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseRemoteSyncItem(obj: JSONObject): RemoteSyncItem? {
        val kind = obj.optString("kind").takeIf { it.isNotBlank() } ?: return null
        val entityId = obj.optString("entity_id").takeIf { it.isNotBlank() } ?: return null
        val deleted = obj.optBoolean("deleted", false)
        val payload = if (!obj.has("payload") || obj.isNull("payload")) null else obj.optJSONObject("payload")
        remoteTimeObserver?.invoke(
            maxOf(obj.optLong("client_updated_at", 0L), obj.optLong("deleted_at", 0L)),
        )
        return RemoteSyncItem(
            kind = kind,
            entityId = entityId,
            payload = payload,
            deleted = deleted,
            version = obj.optInt("version", 0),
            serverSeq = obj.optLong("server_seq", 0L),
            updatedBy = obj.optString("updated_by"),
            clientUpdatedAt = obj.optLong("client_updated_at", 0L),
            deletedAt = if (obj.has("deleted_at") && !obj.isNull("deleted_at")) obj.optLong("deleted_at") else null,
        )
    }

    // -----------------------------------------------------------------------------------------
    // Applying pulled items & building AppSnapshot
    // -----------------------------------------------------------------------------------------

    private data class OrderedSlot<T>(
        val value: T,
        val order: Int,
        val tieBreaker: Int,
    )

    private data class ReminderSlot(
        val reminder: ListReminder,
        val listId: String,
        val order: Int,
        val tieBreaker: Int,
    )

    private data class RemindersMeta(
        val pinnedListIds: List<String>,
        val smartListPreferences: List<SmartListPreference>,
        val tagCatalog: List<String>,
        val todaySectionOrder: List<String>,
        val groceryPreferences: List<GroceryPreference>,
    )

    fun applyPulledItems(
        context: Context,
        localSnapshot: AppSnapshot,
        items: List<RemoteSyncItem>,
        startEmpty: Boolean,
        protectOutbox: Set<String>,
    ): PullApplicationResult {

        val seed = if (startEmpty) {
            AppSnapshot(
                smartListPreferences = UserListStore.defaultSmartListPreferences(),
                todaySectionOrder = TodayTimeBucket.entries.map { it.name },
                preferences = PreferencesBackup.groupNames.map { PrefsGroup(it, emptyList()) },
            )
        } else {
            localSnapshot
        }

        var nextTie = 0
        val lists = LinkedHashMap<String, OrderedSlot<UserList>>()
        val reminders = LinkedHashMap<String, ReminderSlot>()
        seed.lists.forEachIndexed { listIdx, list ->
            lists[list.id] = OrderedSlot(list.copy(reminders = emptyList()), listIdx, nextTie++)
            list.reminders.forEachIndexed { remIdx, rem ->
                reminders[rem.id] = ReminderSlot(rem, list.id, remIdx, nextTie++)
            }
        }

        val templates = seed.templates.associateByTo(LinkedHashMap()) { it.id }
        val deletedReminders = seed.recentlyDeleted.associateByTo(LinkedHashMap()) { it.reminder.id }

        var remindersMeta = RemindersMeta(
            pinnedListIds = seed.pinnedListIds,
            smartListPreferences = seed.smartListPreferences,
            tagCatalog = seed.tagCatalog,
            todaySectionOrder = seed.todaySectionOrder,
            groceryPreferences = seed.groceryPreferences,
        )
        val preferences = seed.preferences
            .filter { PreferencesBackup.knows(it.name) }
            .associateByTo(LinkedHashMap()) { it.name }

        // If starting empty in Bidirectional mode, preserve dirty outbox entities from localSnapshot.
        if (startEmpty && protectOutbox.isNotEmpty()) {

            localSnapshot.lists.forEachIndexed { listIdx, list ->
                if (entityKey(KIND_LIST, list.id) in protectOutbox) {
                    lists[list.id] = OrderedSlot(list.copy(reminders = emptyList()), listIdx, nextTie++)
                }
                list.reminders.forEachIndexed { remIdx, rem ->
                    if (entityKey(KIND_REMINDER, rem.id) in protectOutbox) {
                        reminders[rem.id] = ReminderSlot(rem, list.id, remIdx, nextTie++)
                    }
                }
            }
            localSnapshot.templates.forEach { tpl ->
                if (entityKey(KIND_TEMPLATE, tpl.id) in protectOutbox) templates[tpl.id] = tpl
            }
            localSnapshot.recentlyDeleted.forEach { del ->
                if (entityKey(KIND_DELETED_REMINDER, del.reminder.id) in protectOutbox) {
                    deletedReminders[del.reminder.id] = del
                }
            }
            if (entityKey(KIND_SINGLETON_PREFS, PREFS_ID_REMINDERS_META) in protectOutbox) {
                remindersMeta = RemindersMeta(
                    pinnedListIds = localSnapshot.pinnedListIds,
                    smartListPreferences = localSnapshot.smartListPreferences,
                    tagCatalog = localSnapshot.tagCatalog,
                    todaySectionOrder = localSnapshot.todaySectionOrder,
                    groceryPreferences = localSnapshot.groceryPreferences,
                )
            }
            localSnapshot.preferences
                .filter { PreferencesBackup.knows(it.name) }
                .forEach { group ->
                    if (entityKey(KIND_SINGLETON_PREFS, "$PREFS_ID_GROUP_PREFIX${group.name}") in protectOutbox) {
                        preferences[group.name] = group
                    }
                }
        }

        for (item in items) {
            if (item.key in protectOutbox) continue
            val payload = item.payload
            when (item.kind) {
                KIND_LIST -> {
                    if (item.deleted) {
                        lists.remove(item.entityId)
                    } else if (payload != null) {
                        decodeList(context, payload)?.let { (list, order) ->
                            lists[item.entityId] = OrderedSlot(list, order, nextTie++)
                        }
                    }
                }
                KIND_REMINDER -> {
                    if (item.deleted) {
                        reminders.remove(item.entityId)
                    } else if (payload != null) {
                        decodeReminder(payload)?.let { (rem, listId, order) ->
                            reminders[item.entityId] = ReminderSlot(rem, listId, order, nextTie++)
                        }
                    }
                }
                KIND_TEMPLATE -> {
                    if (item.deleted) {
                        templates.remove(item.entityId)
                    } else if (payload != null) {
                        decodeTemplate(payload)?.let { templates[item.entityId] = it }
                    }
                }
                KIND_DELETED_REMINDER -> {
                    if (item.deleted) {
                        deletedReminders.remove(item.entityId)
                    } else if (payload != null) {
                        decodeDeletedReminder(payload)?.let { deletedReminders[item.entityId] = it }
                    }
                }
                KIND_SINGLETON_PREFS -> {
                    when {
                        item.entityId == PREFS_ID_REMINDERS_META && !item.deleted && payload != null -> {
                            remindersMeta = decodeRemindersMeta(payload, remindersMeta)
                        }
                        item.entityId.startsWith(PREFS_ID_GROUP_PREFIX) -> {
                            val groupName = item.entityId.removePrefix(PREFS_ID_GROUP_PREFIX)
                            if (PreferencesBackup.knows(groupName) && groupName != WEB_LINKS_PREF_GROUP) {
                                if (item.deleted) {
                                    preferences[groupName] = PrefsGroup(groupName, emptyList())
                                } else if (payload != null) {
                                    decodePrefGroup(groupName, payload)?.let { preferences[groupName] = it }
                                }
                            }
                        }
                    }
                }
            }
        }

        val orderedTemplates = templates.values.toList()
        val templateIds = orderedTemplates.mapTo(HashSet()) { it.id }

        val remindersByList = reminders.values
            .sortedWith(compareBy({ it.order }, { it.tieBreaker }))
            .groupBy { it.listId }

        val rawSortedLists = lists.values
            .sortedWith(compareBy({ it.order }, { it.tieBreaker }))
            .map { it.value }
        val groupIds = rawSortedLists.filter { it.isGroup }.mapTo(HashSet()) { it.id }
        val validListIds = rawSortedLists.mapTo(HashSet()) { it.id }

        val cleanLists = rawSortedLists.map { list ->
            val sectionIds = list.sections.mapTo(HashSet()) { it.id }
            val listReminders = remindersByList[list.id].orEmpty().map { slot ->
                val r = slot.reminder
                if (r.sectionId != null && r.sectionId !in sectionIds) r.copy(sectionId = null) else r
            }
            val smartFilters = list.smartFilters?.copy(
                selectedListIds = list.smartFilters.selectedListIds.filter { it in validListIds },
            )
            list.copy(
                parentGroupId = if (!list.isGroup) list.parentGroupId?.takeIf { it in groupIds } else null,
                templateId = list.templateId?.takeIf { it in templateIds },
                smartFilters = smartFilters,
                reminders = listReminders,
                count = if (list.isGroup) 0 else listReminders.count { !it.completed },
            )
        }
        val activeReminderIds = cleanLists.flatMapTo(HashSet()) { list -> list.reminders.map { it.id } }
        val nonGroupListIds = cleanLists.filter { !it.isGroup }.mapTo(HashSet()) { it.id }

        val cleanDeletedReminders = deletedReminders.values
            .filter { it.reminder.id !in activeReminderIds }
            .map { del ->
                val validOrig = del.originalListId?.takeIf { it in validListIds }
                if (validOrig != del.originalListId) del.copy(originalListId = validOrig) else del
            }

        val orderedPrefs = PreferencesBackup.groupNames.map { name ->
            preferences[name] ?: PrefsGroup(name, emptyList())
        }

        val rawSnapshot = AppSnapshot(
            lists = cleanLists,
            pinnedListIds = remindersMeta.pinnedListIds.filter { it in nonGroupListIds }.distinct(),
            smartListPreferences = remindersMeta.smartListPreferences,
            templates = orderedTemplates,
            recentlyDeleted = cleanDeletedReminders,
            tagCatalog = remindersMeta.tagCatalog.filter { it.isNotBlank() }.distinct(),
            todaySectionOrder = remindersMeta.todaySectionOrder,
            groceryPreferences = remindersMeta.groceryPreferences.filter { it.listId in validListIds },
            preferences = orderedPrefs,
        )

        val withMedia = CloudSyncManager.preserveLocalMedia(rawSnapshot, localSnapshot)
        val mediaRestore = LocalMediaIndex.restoreIntoSnapshot(
            context = context,
            target = withMedia,
            localSnapshot = localSnapshot,
        )
        val finalSnapshot = mediaRestore.snapshot
        val shouldCommit = !CloudSyncManager.sameContent(finalSnapshot, localSnapshot) || mediaRestore.mediaRestored
        return PullApplicationResult(
            snapshot = finalSnapshot,
            shouldCommit = shouldCommit,
            mediaRestored = mediaRestore.mediaRestored,
        )
    }

    // -----------------------------------------------------------------------------------------
    // Conflict Resolution
    // -----------------------------------------------------------------------------------------

    fun resolveConflicts(
        context: Context,
        mode: CloudSyncMode,
        currentSnapshot: AppSnapshot,
        sentByKey: Map<String, PendingSyncChange>,
        conflicts: List<SyncConflictItem>,
        state: IncrementalSyncState,
    ): ConflictResolutionResult {
        if (conflicts.isEmpty()) {
            return ConflictResolutionResult(currentSnapshot, localChanged = false, retryItems = emptyList())
        }

        if (mode == CloudSyncMode.UploadOnly) {
            val retries = ArrayList<PendingSyncChange>(conflicts.size)
            for (conflict in conflicts) {
                val pending = state.outbox[conflict.key] ?: sentByKey[conflict.key] ?: continue
                val serverVer = conflict.serverItem?.version ?: 0
                if (serverVer > 0) {
                    state.versions[conflict.key] = serverVer
                } else {
                    state.versions.remove(conflict.key)
                }
                val updated = pending.copy(baseVersion = serverVer)
                state.outbox[conflict.key] = updated
                retries.add(updated)
            }
            return ConflictResolutionResult(currentSnapshot, localChanged = false, retryItems = retries)
        }

        // Bidirectional conflict resolution: per-entity merge / LWW
        // Items both sides changed go to the sync records, with this device's version as it was before.
        val localData by lazy(LazyThreadSafetyMode.NONE) {
            runCatching { SyncConflictJSON.data(currentSnapshot, media = true) }.getOrNull()
        }
        val records = ArrayList<AutoResolvedConflict>()
        val peerName = context.getString(R.string.dp_cloud_sync)
        fun logConflict(
            key: String,
            kind: String,
            entityId: String,
            pending: PendingSyncChange,
            kept: SyncSide,
            remotePayload: JSONObject?,
        ) {
            // Without a version both had, or with the other side still at it, only this device changed the item.
            val agreedDigest = state.digests[key] ?: return
            if (remotePayload != null && BackupCodec.digestOf(remotePayload) == agreedDigest) return
            if (entityId == PREFS_ID_REMINDERS_META) {
                records += SyncConflictDetector.cloudSmartListRecords(context, pending.payload, remotePayload, kept, peerName)
                return
            }
            SyncConflictDetector.cloudRecord(
                context, kind, entityId, pending.payload, remotePayload, localData, kept, peerName,
            )?.let { records += it }
        }

        val acceptedFromServer = ArrayList<RemoteSyncItem>()
        val retries = ArrayList<PendingSyncChange>()
        val nowMs = System.currentTimeMillis()

        for (conflict in conflicts) {
            val key = conflict.key
            val pending = state.outbox[key] ?: sentByKey[key] ?: continue
            val serverItem = conflict.serverItem
            if (serverItem == null) {
                if (pending.op == "delete") {
                    state.outbox.remove(key)
                    state.digests.remove(key)
                    state.versions.remove(key)
                } else {
                    val updated = pending.copy(baseVersion = 0)
                    state.outbox[key] = updated
                    retries.add(updated)
                }
                continue
            }

            if (serverItem.version > 0) {
                state.versions[key] = serverItem.version
            }

            val remoteIsNewer = serverItem.clientUpdatedAt > pending.clientUpdatedAt

            if (pending.op == "delete") {
                if (serverItem.deleted) {
                    state.outbox.remove(key)
                    state.digests.remove(key)
                } else {
                    logConflict(
                        key, conflict.kind, conflict.entityId, pending,
                        if (pending.clientUpdatedAt > serverItem.clientUpdatedAt) SyncSide.Local else SyncSide.Remote,
                        serverItem.payload,
                    )
                    if (remoteIsNewer) {
                        state.outbox.remove(key)
                        acceptedFromServer.add(serverItem)
                    } else {
                        val updated = pending.copy(baseVersion = serverItem.version)
                        state.outbox[key] = updated
                        retries.add(updated)
                    }
                }
                continue
            }

            // pending.op == "upsert"
            if (serverItem.deleted) {
                val remoteTs = serverItem.deletedAt ?: serverItem.clientUpdatedAt
                logConflict(
                    key, conflict.kind, conflict.entityId, pending,
                    if (pending.clientUpdatedAt >= remoteTs) SyncSide.Local else SyncSide.Remote,
                    null,
                )
                if (remoteIsNewer) {
                    state.outbox.remove(key)
                    state.digests.remove(key)
                    acceptedFromServer.add(serverItem)
                } else {
                    val updated = pending.copy(baseVersion = serverItem.version)
                    state.outbox[key] = updated
                    retries.add(updated)
                }
                continue
            }

            val localPayload = pending.payload
            val remotePayload = serverItem.payload
            if (localPayload == null || remotePayload == null) {
                if (remoteIsNewer && remotePayload != null) {
                    state.outbox.remove(key)
                    acceptedFromServer.add(serverItem)
                } else {
                    val updated = pending.copy(baseVersion = serverItem.version)
                    state.outbox[key] = updated
                    retries.add(updated)
                }
                continue
            }

            logConflict(
                key, conflict.kind, conflict.entityId, pending,
                if (remoteIsNewer) SyncSide.Remote else SyncSide.Local,
                remotePayload,
            )

            val mergedPayload = mergeEntityPayload(
                context = context,
                kind = conflict.kind,
                entityId = conflict.entityId,
                currentSnapshot = currentSnapshot,
                localPayload = localPayload,
                remotePayload = remotePayload,
                remoteIsNewer = remoteIsNewer,
            )
            val mergedDigest = BackupCodec.digestOf(mergedPayload)
            val serverDigest = BackupCodec.digestOf(remotePayload)

            if (mergedDigest == serverDigest) {
                // Local merged cleanly into server's exact item; adopt server item locally without re-pushing.
                state.outbox.remove(key)
                state.digests[key] = serverDigest
                acceptedFromServer.add(serverItem)
            } else {
                val updated = PendingSyncChange(
                    kind = pending.kind,
                    entityId = pending.entityId,
                    op = "upsert",
                    baseVersion = serverItem.version,
                    clientUpdatedAt = maxOf(pending.clientUpdatedAt, nowMs),
                    payload = mergedPayload,
                    digest = mergedDigest,
                )
                state.outbox[key] = updated
                retries.add(updated)
                if (mergedDigest != pending.digest) {
                    acceptedFromServer.add(
                        serverItem.copy(
                            payload = mergedPayload,
                            deleted = false,
                        ),
                    )
                }
            }
        }

        if (acceptedFromServer.isEmpty()) {
            return ConflictResolutionResult(currentSnapshot, localChanged = false, retryItems = retries, records = records)
        }

        val applied = applyPulledItems(
            context = context,
            localSnapshot = currentSnapshot,
            items = acceptedFromServer,
            startEmpty = false,
            protectOutbox = emptySet(),
        )
        return ConflictResolutionResult(
            snapshot = applied.snapshot,
            localChanged = applied.shouldCommit,
            retryItems = retries,
            records = records,
        )
    }

    private fun mergeEntityPayload(
        context: Context,
        kind: String,
        entityId: String,
        currentSnapshot: AppSnapshot,
        localPayload: JSONObject,
        remotePayload: JSONObject,
        remoteIsNewer: Boolean,
    ): JSONObject {
        when (kind) {
            KIND_LIST -> {
                val localList = decodeList(context, localPayload) ?: return if (remoteIsNewer) remotePayload else localPayload
                val remoteList = decodeList(context, remotePayload) ?: return localPayload
                val validGroups = currentSnapshot.lists.filter { it.isGroup && it.id != entityId }
                val localSnap = AppSnapshot(
                    lists = validGroups + listOf(localList.first),
                    templates = currentSnapshot.templates,
                )
                val remoteSnap = AppSnapshot(
                    lists = validGroups + listOf(remoteList.first),
                    templates = currentSnapshot.templates,
                )
                val merged = CloudSyncMerge.merge(base = null, local = localSnap, remote = remoteSnap, remoteIsNewer = remoteIsNewer)
                    .lists.firstOrNull { it.id == entityId }
                    ?: return if (remoteIsNewer) remotePayload else localPayload
                val mergedOrder = if (remoteIsNewer) remoteList.second else localList.second
                val out = writeUserLists(listOf(merged.copy(reminders = emptyList(), count = 0))).getJSONObject(0)
                out.remove("reminders")
                out.remove("count")
                out.put("order", mergedOrder)
                return out
            }
            KIND_REMINDER -> {
                val localRem = decodeReminder(localPayload) ?: return if (remoteIsNewer) remotePayload else localPayload
                val remoteRem = decodeReminder(remotePayload) ?: return localPayload
                val stubList = UserList(id = "merge", name = "Merge", color = STANDARD_LIST_COLOR, icon = STANDARD_LIST_ICON)
                val merged = CloudSyncMerge.merge(
                    base = null,
                    local = AppSnapshot(lists = listOf(stubList.copy(reminders = listOf(localRem.first)))),
                    remote = AppSnapshot(lists = listOf(stubList.copy(reminders = listOf(remoteRem.first)))),
                    remoteIsNewer = remoteIsNewer,
                ).lists.firstOrNull()?.reminders?.firstOrNull { it.id == entityId }
                    ?: return if (remoteIsNewer) remotePayload else localPayload
                val targetListId = if (remoteIsNewer) remoteRem.second else localRem.second
                val targetOrder = if (remoteIsNewer) remoteRem.third else localRem.third
                val out = writeReminders(listOf(BackupCodec.stripReminderMedia(merged))).getJSONObject(0)
                out.put("listId", targetListId)
                out.put("order", targetOrder)
                return out
            }
            KIND_TEMPLATE -> {
                val localTpl = decodeTemplate(localPayload) ?: return if (remoteIsNewer) remotePayload else localPayload
                val remoteTpl = decodeTemplate(remotePayload) ?: return localPayload
                val merged = CloudSyncMerge.merge(
                    base = null,
                    local = AppSnapshot(templates = listOf(localTpl)),
                    remote = AppSnapshot(templates = listOf(remoteTpl)),
                    remoteIsNewer = remoteIsNewer,
                ).templates.firstOrNull { it.id == entityId }
                    ?: return if (remoteIsNewer) remotePayload else localPayload
                return writeTemplates(listOf(BackupCodec.stripTemplateMedia(merged))).getJSONObject(0)
            }
            KIND_DELETED_REMINDER -> {
                val localDel = decodeDeletedReminder(localPayload) ?: return if (remoteIsNewer) remotePayload else localPayload
                val remoteDel = decodeDeletedReminder(remotePayload) ?: return localPayload
                val merged = CloudSyncMerge.merge(
                    base = null,
                    local = AppSnapshot(lists = currentSnapshot.lists.map { it.copy(reminders = emptyList()) }, recentlyDeleted = listOf(localDel)),
                    remote = AppSnapshot(lists = currentSnapshot.lists.map { it.copy(reminders = emptyList()) }, recentlyDeleted = listOf(remoteDel)),
                    remoteIsNewer = remoteIsNewer,
                ).recentlyDeleted.firstOrNull { it.reminder.id == entityId }
                    ?: return if (remoteIsNewer) remotePayload else localPayload
                val remJson = writeReminders(listOf(BackupCodec.stripReminderMedia(merged.reminder))).getJSONObject(0)
                return JSONObject().apply {
                    put("deletedAt", merged.deletedAt)
                    if (!merged.originalListId.isNullOrBlank()) put("originalListId", merged.originalListId)
                    put("reminder", remJson)
                }
            }
            KIND_SINGLETON_PREFS -> {
                return when {
                    entityId == PREFS_ID_REMINDERS_META -> {
                        val fallback = RemindersMeta(
                            pinnedListIds = currentSnapshot.pinnedListIds,
                            smartListPreferences = currentSnapshot.smartListPreferences,
                            tagCatalog = currentSnapshot.tagCatalog,
                            todaySectionOrder = currentSnapshot.todaySectionOrder,
                            groceryPreferences = currentSnapshot.groceryPreferences,
                        )
                        val lMeta = decodeRemindersMeta(localPayload, fallback)
                        val rMeta = decodeRemindersMeta(remotePayload, fallback)
                        val stubLists = currentSnapshot.lists.map { it.copy(reminders = emptyList()) }
                        val merged = CloudSyncMerge.merge(
                            base = null,
                            local = AppSnapshot(
                                lists = stubLists,
                                pinnedListIds = lMeta.pinnedListIds,
                                smartListPreferences = lMeta.smartListPreferences,
                                tagCatalog = lMeta.tagCatalog,
                                todaySectionOrder = lMeta.todaySectionOrder,
                                groceryPreferences = lMeta.groceryPreferences,
                            ),
                            remote = AppSnapshot(
                                lists = stubLists,
                                pinnedListIds = rMeta.pinnedListIds,
                                smartListPreferences = rMeta.smartListPreferences,
                                tagCatalog = rMeta.tagCatalog,
                                todaySectionOrder = rMeta.todaySectionOrder,
                                groceryPreferences = rMeta.groceryPreferences,
                            ),
                            remoteIsNewer = remoteIsNewer,
                        )
                        encodeRemindersMeta(merged)
                    }
                    entityId.startsWith(PREFS_ID_GROUP_PREFIX) -> {
                        val groupName = entityId.removePrefix(PREFS_ID_GROUP_PREFIX)
                        val lGroup = decodePrefGroup(groupName, localPayload) ?: return if (remoteIsNewer) remotePayload else localPayload
                        val rGroup = decodePrefGroup(groupName, remotePayload) ?: return localPayload
                        val merged = CloudSyncMerge.mergePreferences(
                            base = null,
                            local = listOf(lGroup),
                            remote = listOf(rGroup),
                            remoteIsNewer = remoteIsNewer,
                        ).firstOrNull { it.name == groupName } ?: PrefsGroup(groupName, emptyList())
                        BackupCodec.writePreferenceGroup(merged)
                    }
                    else -> if (remoteIsNewer) remotePayload else localPayload
                }
            }
            else -> return if (remoteIsNewer) remotePayload else localPayload
        }
    }

    // -----------------------------------------------------------------------------------------
    // Entity decoders
    // -----------------------------------------------------------------------------------------

    private fun decodeList(context: Context, obj: JSONObject): Pair<UserList, Int>? {
        val parsed = UserListStore.parseUserList(context, obj) ?: return null
        val sanitized = when {
            parsed.id.startsWith("${ICLOUD_ID_PREFIX}SmartList/") ->
                parsed.copy(
                    listType = UserListType.SmartList,
                    smartFilters = parsed.smartFilters ?: SmartListFiltersState(),
                )
            parsed.listType == UserListType.SmartList && parsed.smartFilters == null ->
                parsed.copy(listType = UserListType.Standard)
            else -> parsed
        }
        return sanitized to obj.optInt("order", Int.MAX_VALUE)
    }

    private fun decodeReminder(obj: JSONObject): Triple<ListReminder, String, Int>? {
        if (obj.optString("id").isBlank()) return null
        val listId = obj.optString("listId").takeIf { it.isNotBlank() } ?: return null
        val rem = readReminders(JSONArray().put(obj)).firstOrNull()?.let(BackupCodec::stripReminderMedia) ?: return null
        return Triple(rem, listId, obj.optInt("order", Int.MAX_VALUE))
    }

    private fun decodeTemplate(obj: JSONObject): ListTemplate? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
        val color = Color(obj.optInt("color", STANDARD_LIST_COLOR.toArgb()))
        val icon = obj.optString("icon", STANDARD_LIST_ICON).ifBlank { STANDARD_LIST_ICON }
        val sections = readSections(obj.optJSONArray("sections"))
        val sectionIds = sections.mapTo(HashSet()) { it.id }
        val reminders = readReminders(obj.optJSONArray("reminders")).distinctBy { it.id }.map { r ->
            if (r.sectionId != null && r.sectionId !in sectionIds) r.copy(sectionId = null) else r
        }
        return BackupCodec.stripTemplateMedia(
            ListTemplate(
                id = id,
                name = name,
                color = color,
                icon = icon,
                reminders = reminders,
                sections = sections,
            ),
        )
    }

    private fun decodeDeletedReminder(obj: JSONObject): DeletedReminder? {
        val remObj = obj.optJSONObject("reminder") ?: return null
        if (remObj.optString("id").isBlank()) return null
        val rem = readReminders(JSONArray().put(remObj)).firstOrNull() ?: return null
        val deletedAt = obj.optLong("deletedAt", System.currentTimeMillis())
        val originalListId = if (obj.isNull("originalListId")) null else obj.optString("originalListId").takeIf { it.isNotBlank() }
        return BackupCodec.stripDeletedMedia(
            DeletedReminder(
                reminder = rem,
                deletedAt = deletedAt,
                originalListId = originalListId,
            ),
        )
    }

    private fun decodeRemindersMeta(obj: JSONObject, fallback: RemindersMeta): RemindersMeta {
        val pinned = obj.optJSONArray("pinnedListIds")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }.distinct()
        } ?: fallback.pinnedListIds

        val smartPrefs = obj.optJSONArray("smartListPreferences")?.let { arr ->
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    add(SmartListPreference(id = id, isVisible = o.optBoolean("isVisible", true)))
                }
            }.distinctBy { it.id }
            val defaults = UserListStore.defaultSmartListPreferences()
            val existingIds = parsed.mapTo(HashSet()) { it.id }
            parsed + defaults.filter { it.id !in existingIds }
        } ?: fallback.smartListPreferences

        val tags = obj.optJSONArray("tagCatalog")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }.distinct()
        } ?: fallback.tagCatalog

        val todayOrder = obj.optJSONArray("todaySectionOrder")?.let { arr ->
            val parsed = (0 until arr.length()).mapNotNull { i ->
                val name = arr.optString(i)
                TodayTimeBucket.entries.firstOrNull { it.name == name }?.name
            }
            if (parsed.size == 3 && parsed.distinct().size == 3) parsed else null
        } ?: fallback.todaySectionOrder

        val grocery = obj.optJSONArray("groceryPreferences")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val listId = o.optString("listId").takeIf { it.isNotBlank() } ?: continue
                    val item = o.optString("normalizedItem").takeIf { it.isNotBlank() } ?: continue
                    val categoryId = o.optString("categoryId")
                    val category = GroceryCategory.entries.firstOrNull { it.id == categoryId } ?: continue
                    add(GroceryPreference(listId = listId, normalizedItem = item, category = category))
                }
            }
        } ?: fallback.groceryPreferences

        return RemindersMeta(
            pinnedListIds = pinned,
            smartListPreferences = smartPrefs,
            tagCatalog = tags,
            todaySectionOrder = todayOrder,
            groceryPreferences = grocery,
        )
    }

    private fun decodePrefGroup(groupName: String, obj: JSONObject): PrefsGroup? {
        if (!PreferencesBackup.knows(groupName) || groupName == WEB_LINKS_PREF_GROUP) return null
        val entriesArr = obj.optJSONArray("entries") ?: return PrefsGroup(groupName, emptyList())
        val entries = LinkedHashMap<String, PrefEntry>()
        for (i in 0 until entriesArr.length()) {
            val e = entriesArr.optJSONObject(i) ?: continue
            val key = e.optString("key").takeIf { it.isNotBlank() } ?: continue
            val type = e.optString("type")
            if (!PreferencesBackup.isAllowed(groupName, key)) continue
            val value = if (type == "set") {
                when (val raw = e.opt("value")) {
                    is JSONArray -> raw.toString()
                    is String -> raw
                    else -> continue
                }
            } else {
                val raw = e.opt("value")
                if (raw == null || raw === JSONObject.NULL) continue
                raw.toString()
            }
            if (!PreferencesBackup.isValid(type, value)) continue
            entries[key] = PrefEntry(key = key, type = type, value = value)
        }
        return PrefsGroup(groupName, entries.values.sortedBy { it.key })
    }

    // -----------------------------------------------------------------------------------------
    // Batch chunking & contiguous seq helpers
    // -----------------------------------------------------------------------------------------

    fun chunkChanges(changes: List<PendingSyncChange>): List<List<PendingSyncChange>> =
        changes.chunked(SYNC_BATCH_CHUNK_SIZE)

    fun recordAppliedAndAdvanceSeq(
        applied: List<SyncAppliedItem>,
        sentByKey: Map<String, PendingSyncChange>,
        state: IncrementalSyncState,
    ) {
        val appliedSeqs = ArrayList<Long>(applied.size)
        for (item in applied) {
            val key = item.key
            val sent = sentByKey[key]
            val currentOutbox = state.outbox[key]
            if (currentOutbox == null || sent == null || (currentOutbox.op == sent.op && currentOutbox.digest == sent.digest)) {
                state.outbox.remove(key)
            }
            if (item.deleted) {
                state.digests.remove(key)
                if (item.version > 0) {
                    state.versions[key] = item.version
                } else {
                    state.versions.remove(key)
                }
            } else {
                if (item.version > 0) {
                    state.versions[key] = item.version
                }
                if (sent != null) {
                    state.digests[key] = sent.digest
                }
            }
            if (item.serverSeq > 0L) {
                appliedSeqs.add(item.serverSeq)
            }
        }
        appliedSeqs.sort()
        for (s in appliedSeqs) {
            if (s == state.seq + 1L) {
                state.seq = s
            }
        }
    }
}
