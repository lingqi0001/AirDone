package com.todo.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class ICloudPendingRow(
    val title: String,
    val field: String,
    val error: String? = null,
    val retry: Long? = null,
)

internal data class CloudChangeSet(
    val token: String,
    val revision: Long,
    val before: List<UserList>,
    val after: List<UserList>,
    val oldPins: List<String>,
    val pins: List<String>,
    val oldSmartPrefs: List<SmartListPreference> = emptyList(),
    val smartPrefs: List<SmartListPreference> = emptyList(),
)

/**
 * The first unconfirmed save keeps the previously committed local snapshot.
 * Later saves replace the desired state, never the baseline. The marker and the
 * data are written by the same SharedPreferences.Editor under TodoPersistenceLock.
 */
internal object ICloudJournal {
    private const val OWNER = "icloud_change_owner"
    private const val BASE = "icloud_change_base"
    private const val PINS = "icloud_change_pins"
    private const val SMART_PREFS = "icloud_change_smart_prefs"
    private const val TOKEN = "icloud_change_id"
    private const val REV = "icloud_change_revision"
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("todo_user_lists", Context.MODE_PRIVATE)

    fun stage(p: SharedPreferences, editor: SharedPreferences.Editor, owner: String?) {
        if (owner == null || p.getString(OWNER, owner) != owner) {
            // Bump revision so an in-flight finish() cannot clobber a concurrent unstaged write.
            if (p.contains(TOKEN)) editor.putLong(REV, p.getLong(REV, 0) + 1)
            return
        }
        if (!p.contains(TOKEN)) {
            val previous = p.getString("user_lists_payload", null)
                ?: JSONObject().put("schemaVersion", UserListStore.CURRENT_SCHEMA_VERSION).put("lists", JSONArray()).toString()
            editor.putString(OWNER, owner).putString(BASE, previous)
                .putString(PINS, p.getString("pinned_list_ids", "[]"))
                .putString(SMART_PREFS, p.getString("smart_lists_prefs", "[]"))
                .putString(TOKEN, UUID.randomUUID().toString())
        }
        editor.putLong(REV, p.getLong(REV, 0) + 1)
    }

    fun has(context: Context, owner: String?) = owner != null && prefs(context).getString(OWNER, null) == owner

    fun read(context: Context, owner: String): CloudChangeSet? {
        TodoBackgroundSaver.awaitIdle()
        val app = context.applicationContext
        val p = prefs(app)
        val snapshot = synchronized(TodoPersistenceLock) {
            if (p.getString(OWNER, null) != owner) return null
            p.all
        }
        // Once an owner is present, unreadable data must fail the pass. Treating an
        // invalid list as absent could turn a local decode error into a cloud delete.
        val token = checkNotNull(snapshot[TOKEN] as? String)
        val rev = checkNotNull(snapshot[REV] as? Number).toLong()
        fun lists(key: String): List<UserList> {
            val a = JSONObject(checkNotNull(snapshot[key] as? String)).getJSONArray("lists")
            return List(a.length()) { i ->
                checkNotNull(UserListStore.parseUserList(app, a.getJSONObject(i)))
            }
        }
        fun pins(key: String) = JSONArray(snapshot[key] as? String ?: "[]").strings()
        val currentSmartRaw = snapshot["smart_lists_prefs"] as? String
        val baseSmartRaw = (snapshot[SMART_PREFS] as? String) ?: currentSmartRaw
        val oldSmart = runCatching { UserListStore.decodeSmartListPreferences(baseSmartRaw) }.getOrDefault(emptyList())
        val newSmart = runCatching { UserListStore.decodeSmartListPreferences(currentSmartRaw) }.getOrDefault(emptyList())
        return CloudChangeSet(token, rev, lists(BASE), lists("user_lists_payload"), pins(PINS), pins("pinned_list_ids"), oldSmart, newSmart)
    }

    fun finish(
        context: Context,
        change: CloudChangeSet,
        payload: String,
        revision: Long,
        pins: List<String>,
        smartPrefs: List<SmartListPreference>? = null,
    ): Boolean {
        return synchronized(TodoPersistenceLock) {
            if (!UserListStore.changes.isCurrent(revision)) return false
            val p = prefs(context)
            if (p.getString(TOKEN, null) != change.token || p.getLong(REV, 0) != change.revision) return false
            val editor = p.edit().putString("user_lists_payload", payload).putString("pinned_list_ids", JSONArray(pins).toString())
                .remove(BASE).remove(PINS).remove(SMART_PREFS).remove(OWNER).remove(TOKEN).remove(REV)
            if (smartPrefs != null) editor.putString("smart_lists_prefs", UserListStore.encodeSmartListPreferences(smartPrefs))
            check(editor.commit()) { context.getString(R.string.icloud_storage_failed) }
            UserListStore.changes.edited()
            true
        }
    }

    /**
     * Advance both the committed baseline and desired local snapshot for non-conflicting remote
     * pulls while keeping the journal token, revision, and unconfirmed local changes intact.
     */
    fun advance(
        context: Context,
        change: CloudChangeSet,
        basePayload: String,
        afterPayload: String,
        revision: Long,
        newOldPins: List<String>,
        newPins: List<String>,
        newOldSmartPrefs: List<SmartListPreference>? = null,
        newSmartPrefs: List<SmartListPreference>? = null,
    ): Boolean {
        return synchronized(TodoPersistenceLock) {
            if (!UserListStore.changes.isCurrent(revision)) return false
            val p = prefs(context)
            if (p.getString(TOKEN, null) != change.token || p.getLong(REV, 0) != change.revision) return false
            val editor = p.edit()
                .putString(BASE, basePayload)
                .putString(PINS, JSONArray(newOldPins).toString())
                .putString("user_lists_payload", afterPayload)
                .putString("pinned_list_ids", JSONArray(newPins).toString())
            if (newOldSmartPrefs != null && newSmartPrefs != null) {
                editor.putString(SMART_PREFS, UserListStore.encodeSmartListPreferences(newOldSmartPrefs))
                editor.putString("smart_lists_prefs", UserListStore.encodeSmartListPreferences(newSmartPrefs))
            }
            check(editor.commit()) { context.getString(R.string.icloud_storage_failed) }
            UserListStore.changes.edited()
            true
        }
    }

    /**
     * Queue pre-existing local lists for upload through the standard journal/receipt pipeline
     * by removing them from the committed baseline snapshot. Never overwrites another account's
     * pending journal.
     */
    fun enqueueLocalMigration(context: Context, owner: String, localIds: Set<String>): Int {
        if (localIds.isEmpty()) return 0
        fun stripLists(raw: String): Pair<String, Int> {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("lists") ?: JSONArray()
            val kept = JSONArray()
            var removed = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("id") in localIds) {
                    removed += 1
                } else {
                    kept.put(obj)
                }
            }
            root.put("lists", kept)
            return root.toString() to removed
        }
        fun stripPins(raw: String?): String {
            val arr = runCatching { JSONArray(raw ?: "[]") }.getOrElse { JSONArray() }
            val kept = JSONArray()
            for (i in 0 until arr.length()) {
                val id = arr.optString(i)
                if (id.isNotBlank() && id !in localIds) kept.put(id)
            }
            return kept.toString()
        }
        return synchronized(TodoPersistenceLock) {
            val p = prefs(context)
            val hasToken = p.contains(TOKEN)
            if (hasToken && p.getString(OWNER, null) != owner) return@synchronized 0
            val sourceRaw = if (hasToken) p.getString(BASE, null) else p.getString("user_lists_payload", null)
            if (sourceRaw.isNullOrBlank()) return@synchronized 0
            val (nextBase, removed) = stripLists(sourceRaw)
            if (removed == 0) return@synchronized 0
            val sourcePins = if (hasToken) p.getString(PINS, "[]") else p.getString("pinned_list_ids", "[]")
            val editor = p.edit()
                .putString(OWNER, owner)
                .putString(BASE, nextBase)
                .putString(PINS, stripPins(sourcePins))
                .putLong(REV, p.getLong(REV, 0) + 1)
            if (!hasToken) {
                editor.putString(TOKEN, UUID.randomUUID().toString())
            }
            if (editor.commit()) removed else 0
        }
    }

    fun discard(context: Context) = synchronized(TodoPersistenceLock) {
        prefs(context).edit().remove(BASE).remove(PINS).remove(SMART_PREFS).remove(OWNER).remove(TOKEN).remove(REV).commit()
        Unit
    }
}

/** Read-only lookup for an editor or route opened before iCloud assigned a permanent ID.
 * Do not open a new receipt batch just to resolve an ID. */
internal fun Context.uploadedId(id: String): String {
    if (id.startsWith(ICLOUD_ID_PREFIX)) return id
    return applicationContext.getSharedPreferences("icloud_upload_receipts", Context.MODE_PRIVATE)
        .getString("id/$id", null)?.let { ICLOUD_ID_PREFIX + it } ?: id
}

internal fun resolveListRoute(route: String, ids: Set<String>, uploaded: (String) -> String): String {
    val kind = route.substringBefore(':')
    if (kind != "group" && kind != "user-list") return route
    val id = route.substringAfter(':')
    if (id in ids) return route
    val replacement = uploaded(id)
    return if (replacement in ids) "$kind:$replacement" else route
}

/** Receipts survive a process restart and are only valid for this account and batch. */
internal class ICloudReceipts(context: Context, token: String) {
    private val store = context.getSharedPreferences("icloud_upload_receipts", Context.MODE_PRIVATE)
    init {
        if (store.getString("batch", null) != token) check(store.edit().clear().putString("batch", token).commit())
    }
    fun get(key: String) = store.getString(key, null)
    fun put(key: String, value: String) { check(store.edit().putString(key, value).commit()) }
    fun clearFieldReceipts(predicate: (String) -> Boolean) {
        val toRemove = store.all.keys.filter { it.startsWith("ok/") && predicate(it) }
        if (toRemove.isEmpty()) return
        val editor = store.edit()
        for (key in toRemove) editor.remove(key)
        check(editor.commit())
    }
    fun resolve(id: String): String = if (id.startsWith(ICLOUD_ID_PREFIX)) id.removePrefix(ICLOUD_ID_PREFIX)
        else checkNotNull(get("id/$id")) { "Waiting for creation" }
    fun mapped(id: String) = get("id/$id")?.let { ICLOUD_ID_PREFIX + it } ?: id
    fun mappedIds(): Map<String, String> = store.all.entries.mapNotNull { (k, v) ->
        if (k.startsWith("id/") && v is String && v.isNotBlank()) k.removePrefix("id/") to v else null
    }.toMap()

    fun remap(lists: List<UserList>): List<UserList> = lists.map { list ->
        list.copy(
            id = mapped(list.id), parentGroupId = list.parentGroupId?.let(::mapped),
            sections = list.sections.map { it.copy(id = mapped(it.id)) },
            smartFilters = list.smartFilters?.let { it.copy(selectedListIds = it.selectedListIds.map(::mapped)) },
            reminders = list.reminders.map { r ->
                r.copy(id = mapped(r.id), sectionId = r.sectionId?.let(::mapped),
                    subtasks = r.subtasks.map { s -> s.copy(id = mapped(s.id), details = s.details?.copy(id = mapped(s.id))) })
            },
        )
    }
}

internal enum class TrashActionKind {
    Recover,
    Purge,
}

internal data class PendingTrashAction(
    val id: String,
    val kind: TrashActionKind,
    val targetListId: String? = null,
    val title: String = "",
    val error: String? = null,
)

internal fun encodeTrashActions(actions: List<PendingTrashAction>): String =
    JSONArray().apply {
        for (a in actions) {
            put(
                JSONObject().apply {
                    put("id", a.id)
                    put("kind", a.kind.name)
                    if (!a.targetListId.isNullOrBlank()) put("targetListId", a.targetListId)
                    if (a.title.isNotBlank()) put("title", a.title)
                    if (!a.error.isNullOrBlank()) put("error", a.error)
                },
            )
        }
    }.toString()

internal fun decodeTrashActions(raw: String?): List<PendingTrashAction> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                val kind = TrashActionKind.entries.firstOrNull { it.name == o.optString("kind") } ?: continue
                add(
                    PendingTrashAction(
                        id = id,
                        kind = kind,
                        targetListId = o.optString("targetListId").takeIf { it.isNotBlank() },
                        title = o.optString("title", ""),
                        error = o.optString("error").takeIf { it.isNotBlank() },
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}

/**
 * Durable offline queue for Recently Deleted recover and permanent purge operations.
 * Survives network failures and process death; scoped to the signed-in Apple ID.
 */
internal object ICloudTrashJournal {
    private const val PREFS = "icloud_trash_journal"
    private const val KEY_OWNER = "owner"
    private const val KEY_ITEMS = "items"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun loadLocked(p: SharedPreferences, owner: String): MutableList<PendingTrashAction> {
        if (p.getString(KEY_OWNER, null) != owner) return mutableListOf()
        return decodeTrashActions(p.getString(KEY_ITEMS, null)).toMutableList()
    }

    private fun saveLocked(p: SharedPreferences, owner: String, items: List<PendingTrashAction>): Boolean {
        val edit = p.edit()
        if (items.isEmpty()) {
            edit.remove(KEY_OWNER).remove(KEY_ITEMS)
        } else {
            edit.putString(KEY_OWNER, owner).putString(KEY_ITEMS, encodeTrashActions(items))
        }
        val ok = edit.commit()
        if (!ok) android.util.Log.e("ICloudSync", "Failed to commit ICloudTrashJournal")
        return ok
    }

    fun enqueueRecover(
        context: Context,
        owner: String,
        ids: Collection<String>,
        targetListId: String?,
        titlesById: Map<String, String> = emptyMap(),
    ) = synchronized(TodoPersistenceLock) {
        val p = prefs(context)
        val map = LinkedHashMap<String, PendingTrashAction>()
        for (existing in loadLocked(p, owner)) map[existing.id] = existing
        for (id in ids) {
            if (!id.startsWith(ICLOUD_ID_PREFIX)) continue
            map[id] = PendingTrashAction(
                id = id,
                kind = TrashActionKind.Recover,
                targetListId = targetListId,
                title = titlesById[id].orEmpty().ifBlank { map[id]?.title.orEmpty() },
                error = null,
            )
        }
        saveLocked(p, owner, map.values.toList())
    }

    fun enqueuePurge(
        context: Context,
        owner: String,
        ids: Collection<String>,
        titlesById: Map<String, String> = emptyMap(),
    ) = synchronized(TodoPersistenceLock) {
        val p = prefs(context)
        val map = LinkedHashMap<String, PendingTrashAction>()
        for (existing in loadLocked(p, owner)) map[existing.id] = existing
        for (id in ids) {
            if (!id.startsWith(ICLOUD_ID_PREFIX)) continue
            map[id] = PendingTrashAction(
                id = id,
                kind = TrashActionKind.Purge,
                targetListId = null,
                title = titlesById[id].orEmpty().ifBlank { map[id]?.title.orEmpty() },
                error = null,
            )
        }
        saveLocked(p, owner, map.values.toList())
    }

    fun list(context: Context, owner: String?): List<PendingTrashAction> {
        if (owner == null) return emptyList()
        return synchronized(TodoPersistenceLock) {
            loadLocked(prefs(context), owner)
        }
    }

    fun has(context: Context, owner: String?): Boolean = list(context, owner).isNotEmpty()

    fun pendingIds(context: Context, owner: String?): Set<String> =
        list(context, owner).mapTo(mutableSetOf()) { it.id }

    fun remove(context: Context, owner: String, ids: Set<String>) {
        if (ids.isEmpty()) return
        synchronized(TodoPersistenceLock) {
            val p = prefs(context)
            val kept = loadLocked(p, owner).filterNot { it.id in ids }
            saveLocked(p, owner, kept)
        }
    }

    fun markError(context: Context, owner: String, ids: Set<String>, error: String?) {
        if (ids.isEmpty()) return
        synchronized(TodoPersistenceLock) {
            val p = prefs(context)
            val updated = loadLocked(p, owner).map { item ->
                if (item.id in ids) item.copy(error = error) else item
            }
            saveLocked(p, owner, updated)
        }
    }

    fun discard(context: Context) = synchronized(TodoPersistenceLock) {
        prefs(context).edit().clear().commit()
        Unit
    }
}
