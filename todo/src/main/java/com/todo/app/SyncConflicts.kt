package com.todo.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.UUID

// Keep both versions of changes to the same reminder, list, template or setting.
// The user can restore either version after synchronization.
//
// Performance: detection runs on the sync's IO thread with every compared item turned into a canonical string once;
// versions are kept as JSON text (parsed only when shown); the record file is written off the main thread.

internal enum class SyncSide(val raw: String) {
    Local("local"), Remote("remote"), Both("both");

    companion object {
        fun of(raw: String?): SyncSide? = entries.firstOrNull { it.raw == raw }
    }
}

/** Any JSON value as text, so records stay immutable and cheap to keep in Compose state. */
internal object SyncJsonText {
    fun enc(value: Any?): String? = if (value == null || value == JSONObject.NULL) null else JSONArray().put(value).toString()
    fun dec(text: String?): Any? = text?.let { runCatching { JSONArray(it).opt(0) }.getOrNull() }
    fun obj(text: String?): JSONObject? = dec(text) as? JSONObject
    fun arr(text: String?): JSONArray? = dec(text) as? JSONArray
}

internal enum class AutoSection(val raw: String) {
    Reminders("reminders"),
    Lists("lists"),
    Templates("templates"),
    Settings("settings");

    companion object {
        fun of(raw: String?): AutoSection = entries.firstOrNull { it.raw == raw } ?: Reminders
    }
}

/** A conflict the merge settled on its own. */
internal data class AutoResolvedConflict(
    val id: String,
    val section: AutoSection,
    val collection: String,
    val entityId: String,
    /** The list a reminder belongs to. */
    val containerId: String? = null,
    val title: String,
    val fieldKeys: List<String>,
    val local: String?,
    val remote: String?,
    val kept: SyncSide,
    val chosen: SyncSide,
    val peerName: String,
    val date: Long,
)

// ─────────────────────────────── Store ───────────────────────────────

internal object SyncConflictStore {
    private const val RETENTION_MS = 30L * 24 * 3600 * 1000

    var resolved by mutableStateOf<List<AutoResolvedConflict>>(emptyList())
        private set

    private var file: File? = null
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    /** Reads the records once; cheap to call again. */
    fun init(context: Context) {
        if (file != null) return
        val dir = File(context.applicationContext.filesDir, "sync_conflicts").apply { mkdirs() }
        val f = File(dir, "conflicts.json")
        file = f
        runCatching {
            if (!f.exists()) return@runCatching
            val o = JSONObject(f.readText(Charsets.UTF_8))
            resolved = o.optJSONArray("resolved").objectsOf().filter { row -> AutoSection.entries.any { it.raw == row.optString("section") } }.map(::readResolved)
        }
        pruneExpired()
    }

    private fun save() {
        val f = file ?: return
        val r = resolved
        io.launch {
            runCatching {
                val text = JSONObject()
                    .put("resolved", JSONArray().apply { r.forEach { put(writeResolved(it)) } })
                    .toString()
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(text, Charsets.UTF_8)
                if (!tmp.renameTo(f)) { f.writeText(text, Charsets.UTF_8); tmp.delete() }
            }
        }
    }

    private fun pruneExpired() {
        val cutoff = System.currentTimeMillis() - RETENTION_MS
        val kept = resolved.filter { it.date > cutoff }
        if (kept.size != resolved.size) { resolved = kept; save() }
    }

    /** Main thread. */
    fun record(logged: List<AutoResolvedConflict>) {
        if (logged.isEmpty()) return
        resolved = (logged + resolved).take(300)
        pruneExpired()
        save()
    }

    fun setChosen(side: SyncSide, id: String) {
        resolved = resolved.map { if (it.id == id) it.copy(chosen = side) else it }
        save()
    }
    private fun writeResolved(r: AutoResolvedConflict) = JSONObject().apply {
        put("id", r.id); put("section", r.section.raw); put("collection", r.collection); put("entityId", r.entityId)
        r.containerId?.let { put("containerId", it) }
        put("title", r.title); put("fieldKeys", JSONArray(r.fieldKeys))
        r.local?.let { put("local", it) }; r.remote?.let { put("remote", it) }
        put("kept", r.kept.raw); put("chosen", r.chosen.raw); put("peerName", r.peerName); put("date", r.date)
    }

    private fun readResolved(o: JSONObject) = AutoResolvedConflict(
        id = o.optString("id"), section = AutoSection.of(o.optString("section")), collection = o.optString("collection"),
        entityId = o.optString("entityId"), containerId = o.optStringOrNull("containerId"), title = o.optString("title"),
        fieldKeys = o.optJSONArray("fieldKeys")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
        local = o.optStringOrNull("local"), remote = o.optStringOrNull("remote"),
        kept = SyncSide.of(o.optString("kept")) ?: SyncSide.Local,
        chosen = SyncSide.of(o.optString("chosen")) ?: SyncSide.Local,
        peerName = o.optString("peerName"), date = o.optLong("date"),
    )
}

private fun JSONObject.optStringOrNull(key: String): String? = if (has(key) && !isNull(key)) optString(key) else null

internal fun JSONArray?.objectsOf(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

// ─────────────────────────────── JSON helpers ───────────────────────────────

/** A JSON value with its canonical text, compared by that text. */
internal class CJ(val v: Any?) {
    val c: String by lazy(LazyThreadSafetyMode.NONE) { BackupCodec.canonicalJson(v) }
    override fun equals(other: Any?) = other is CJ && other.c == c
    override fun hashCode() = c.hashCode()
}

internal object SyncConflictJSON {
    fun get(o: JSONObject?, key: String): Any? = o?.opt(key)?.takeIf { it != JSONObject.NULL }
    fun idOf(item: JSONObject): String? =
        item.optString("id").takeIf { it.isNotEmpty() } ?: item.optJSONObject("reminder")?.optString("id")?.takeIf { it.isNotEmpty() }

    /** The data section of a snapshot as the wire writes it. Photos are file references, not pixels. */
    fun data(snapshot: AppSnapshot, media: Boolean): JSONObject {
        return JSONObject(BackupCodec.encode("cmp", Instant.EPOCH, snapshot, includeMedia = media, sizeLimits = false)).getJSONObject("data")
    }
}

// ─────────────────────────────── Detection ───────────────────────────────

internal object SyncConflictDetector {
    /** Keys that change as a side effect of others or carry no user intent. */
    private val ignoredKeys = setOf(
        "completedAt", "createdAt", "count", "lastSyncedAt", "lastSyncError", "reminders",
        "updatedAt", "order", "listId",
    )

    const val ENTRIES_PREFIX = "entries."

    private val smartListIds = setOf("today", "scheduled", "all", "flagged", "urgent", "completed", "assigned")

    /** Values the app writes by itself (the last mode used, colors kept for undoing a palette). */
    private val quietPreferences = setOf(
        "welcome_complete", "last_glass", "mode", "stardust_color_backup", "stardust_color_applied",
    )

    class Found(val resolved: List<AutoResolvedConflict>)

    /**
     * Compares [local] and [remote] against their common [base], and reads from [merged] which version won. Without a
     * base (first sync with a device) nothing counts as a conflict. Call off the main thread.
     */
    fun detect(
        context: Context,
        base: AppSnapshot?,
        local: AppSnapshot,
        remote: AppSnapshot,
        merged: AppSnapshot,
        peerName: String,
        now: Long = System.currentTimeMillis(),
    ): Found {
        if (base == null) return Found(emptyList())
        val b = SyncConflictJSON.data(base, media = false)
        val l = SyncConflictJSON.data(local, media = false)
        val r = SyncConflictJSON.data(remote, media = false)
        val m = SyncConflictJSON.data(merged, media = false)
        val lFull = SyncConflictJSON.data(local, media = true)
        val rFull = SyncConflictJSON.data(remote, media = true)
        val resolved = ArrayList<AutoResolvedConflict>()
        for (c in collections) resolved += entityConflicts(context, c, b, l, r, m, lFull, rFull, peerName, now)
        return Found(resolved)
    }

    // ---- Entities ----

    private class Collection(
        val name: String,
        val section: AutoSection,
        /** Keys left out for this collection only, and keys that count although [ignoredKeys] lists them. */
        val ignored: Set<String> = emptySet(),
        val counted: Set<String> = emptySet(),
        /** id → (item, container id) */
        val items: (JSONObject) -> Map<String, Pair<JSONObject, String?>>,
    )

    private fun flat(key: String): (JSONObject) -> Map<String, Pair<JSONObject, String?>> = { root ->
        val out = HashMap<String, Pair<JSONObject, String?>>()
        root.optJSONArray(key).objectsOf().forEach { item -> SyncConflictJSON.idOf(item)?.let { if (it !in out) out[it] = item to null } }
        out
    }

    /** The settings groups worth a record, with the name the user knows them by. */
    fun preferenceTitle(context: Context, group: String): String? = when (group) {
        "todo_skin" -> context.getString(R.string.dp_appearance)
        "todo_home_cards" -> context.getString(R.string.dp_layout)
        "todo_user_lists" -> context.getString(R.string.dp_navigation)
        else -> null
    }

    private val allowedPreferenceGroups = setOf(
        "todo_skin", "todo_home_cards", "todo_user_lists",
    )

    /** A settings group with its entries by key, so each setting is compared on its own. */
    private fun preferenceItem(group: JSONObject): JSONObject? {
        val name = group.optString("name")
        if (name !in allowedPreferenceGroups) return null
        val entries = JSONObject()
        group.optJSONArray("entries").objectsOf().forEach { entry ->
            val key = entry.optString("key")
            if (key.isNotEmpty() && key !in quietPreferences) entries.put(key, entry)
        }
        return JSONObject().put("name", name).put("entries", entries)
    }

    private val collections = listOf(
        Collection("reminders", AutoSection.Reminders) { root ->
            val out = HashMap<String, Pair<JSONObject, String?>>()
            root.optJSONArray("lists").objectsOf().forEach { list ->
                val listId = list.optString("id")
                list.optJSONArray("reminders").objectsOf().forEach { item ->
                    val id = item.optString("id"); if (id.isNotEmpty() && id !in out) out[id] = item to listId
                }
            }
            out
        },
        Collection("lists", AutoSection.Lists) { root ->
            val out = HashMap<String, Pair<JSONObject, String?>>()
            root.optJSONArray("lists").objectsOf().forEach { list ->
                val id = list.optString("id")
                if (id.isEmpty() || id in out) return@forEach
                val o = JSONObject(list.toString()); o.remove("reminders"); o.remove("count")
                out[id] = o to null
            }
            out
        },
        Collection("smartListPreferences", AutoSection.Lists) { root ->
            // Smart lists only another platform has are not shown here.
            flat("smartListPreferences")(root).filterKeys { it in smartListIds }
        },
        Collection("templates", AutoSection.Templates, counted = setOf("reminders"), items = flat("templates")),
        Collection("preferences", AutoSection.Settings) { root ->
            val out = HashMap<String, Pair<JSONObject, String?>>()
            root.optJSONArray("preferences").objectsOf().forEach { group ->
                val name = group.optString("name")
                if (name.isEmpty() || name in out) return@forEach
                preferenceItem(group)?.let { out[name] = it to null }
            }
            out
        },
    )

    private fun ignored(c: Collection): Set<String> = ignoredKeys + c.ignored - c.counted

    /** Fields both sides changed to different values. One level of nesting is opened ("reminder.title", "entries.<key>"). */
    fun conflictingKeys(
        base: Any?,
        local: Any?,
        remote: Any?,
        prefix: String = "",
        ignoring: Set<String> = ignoredKeys,
    ): List<String> {
        val bo = base as? JSONObject
        val lo = local as? JSONObject
        val ro = remote as? JSONObject
        if (bo == null || lo == null || ro == null) {
            val B = CJ(base); val L = CJ(local); val R = CJ(remote)
            return if (L != B && R != B && L != R) listOf(if (prefix.isEmpty()) "value" else prefix.dropLast(1)) else emptyList()
        }
        val keys = sortedSetOf<String>().apply { bo.keys().forEach { add(it) }; lo.keys().forEach { add(it) }; ro.keys().forEach { add(it) } }
        val out = ArrayList<String>()
        for (key in keys) {
            if (key in ignoring) continue
            val bv = SyncConflictJSON.get(bo, key); val lv = SyncConflictJSON.get(lo, key); val rv = SyncConflictJSON.get(ro, key)
            val B = CJ(bv); val L = CJ(lv); val R = CJ(rv)
            if (L == B || R == B || L == R) continue
            if (prefix.isEmpty() && (key == "reminder" || key == "entries") && bv is JSONObject && lv is JSONObject && rv is JSONObject) {
                out += conflictingKeys(bv, lv, rv, "$key.", if (key == "entries") emptySet() else ignoring)
            } else {
                out += prefix + key
            }
        }
        return out
    }

    fun value(item: JSONObject?, path: String): Any? {
        // A setting's own key may contain dots.
        if (path.startsWith(ENTRIES_PREFIX)) {
            return item?.optJSONObject("entries")?.opt(path.removePrefix(ENTRIES_PREFIX))?.takeIf { it != JSONObject.NULL }
        }
        var cur: Any? = item
        for (part in path.split('.')) cur = (cur as? JSONObject)?.opt(part)?.takeIf { it != JSONObject.NULL }
        return cur
    }

    private fun smartListTitle(context: Context, id: String?): String = when (id) {
        "today" -> context.getString(R.string.smart_list_today)
        "scheduled" -> context.getString(R.string.smart_list_scheduled)
        "all" -> context.getString(R.string.smart_list_all)
        "flagged" -> context.getString(R.string.smart_list_flagged)
        "urgent" -> context.getString(R.string.smart_list_urgent)
        "completed" -> context.getString(R.string.smart_list_completed)
        "assigned" -> context.getString(R.string.smart_list_assigned)
        else -> ""
    }

    private fun title(context: Context, item: JSONObject?, c: Collection): String = when (c.name) {
        "preferences" -> item?.optString("name")?.let { preferenceTitle(context, it) } ?: context.getString(R.string.dp_settings)
        "smartListPreferences" -> smartListTitle(context, item?.optString("id"))
        else -> title(item)
    }

    fun title(item: JSONObject?): String =
        listOf(item?.optString("title"), item?.optString("name"), item?.optJSONObject("reminder")?.optString("title"))
            .firstOrNull { !it.isNullOrBlank() }.orEmpty()

    private fun entityConflicts(
        context: Context,
        c: Collection,
        b: JSONObject,
        l: JSONObject,
        r: JSONObject,
        m: JSONObject,
        lFull: JSONObject,
        rFull: JSONObject,
        peerName: String,
        now: Long,
    ): List<AutoResolvedConflict> {
        val B = c.items(b); val L = c.items(l); val R = c.items(r); val M = c.items(m)
        val out = ArrayList<AutoResolvedConflict>()
        val ids = (L.keys + R.keys.filter { it !in L }).sorted()
        // Full versions are read only for the few conflicting items.
        val LF by lazy(LazyThreadSafetyMode.NONE) { c.items(lFull) }
        val RF by lazy(LazyThreadSafetyMode.NONE) { c.items(rFull) }
        val ignore = ignored(c)
        for (id in ids) {
            val bv = B[id]?.first ?: continue
            val lv = L[id]?.first
            val rv = R[id]?.first
            val lc = lv?.let { CJ(it) }
            val rc = rv?.let { CJ(it) }
            if (lc == rc) continue
            val bc = CJ(bv)
            val keys: List<String>
            val kept: SyncSide
            if (lv == null && rv != null) {
                if (rc == bc) continue
                keys = listOf("deleted"); kept = if (M[id] == null) SyncSide.Local else SyncSide.Remote
            } else if (rv == null && lv != null) {
                if (lc == bc) continue
                keys = listOf("deleted"); kept = if (M[id] == null) SyncSide.Remote else SyncSide.Local
            } else if (lv != null && rv != null) {
                keys = conflictingKeys(bv, lv, rv, ignoring = ignore)
                if (keys.isEmpty()) continue
                val mv = M[id]?.first
                kept = if (keys.all { CJ(value(mv, it)) == CJ(value(lv, it)) }) SyncSide.Local else SyncSide.Remote
            } else continue
            val container = L[id]?.second ?: R[id]?.second ?: B[id]?.second
            out += AutoResolvedConflict(
                id = UUID.randomUUID().toString(), section = c.section, collection = c.name, entityId = id,
                containerId = container, title = title(context, M[id]?.first ?: lv ?: rv ?: bv, c), fieldKeys = keys,
                local = SyncJsonText.enc(LF[id]?.first ?: lv), remote = SyncJsonText.enc(RF[id]?.first ?: rv),
                kept = kept, chosen = kept, peerName = peerName, date = now,
            )
        }
        return out
    }

    // ---- Account sync (one item at a time) ----

    /** Account sync's item kinds → collections here. Kinds left out carry no edit of their own. */
    private val cloudCollections = mapOf(
        "reminder" to "reminders",
        "list" to "lists",
        "template" to "templates",
    )

    /**
     * The record of an item account sync found changed on both sides. It keeps no copy of the version both agreed
     * on, and takes one side's whole item, so every field that differs counts. null = nothing to choose between.
     * [localData] supplies this device's version with its images; [local] and [remote] are the sent payloads.
     */
    fun cloudRecord(
        context: Context,
        kind: String,
        entityId: String,
        local: JSONObject?,
        remote: JSONObject?,
        localData: JSONObject?,
        kept: SyncSide,
        peerName: String,
        now: Long = System.currentTimeMillis(),
    ): AutoResolvedConflict? {
        val name: String
        val id: String
        val clean: (JSONObject) -> JSONObject?
        if (kind == "singleton_prefs") {
            when {
                entityId.startsWith("pref_group:") -> {
                    name = "preferences"
                    id = entityId.removePrefix("pref_group:")
                    clean = ::preferenceItem
                }
                else -> return null
            }
        } else {
            val collection = cloudCollections[kind] ?: return null
            name = collection
            id = entityId
            clean = { item -> JSONObject(item.toString()).apply { remove("order"); remove("listId") } }
        }
        val c = collections.firstOrNull { it.name == name } ?: return null
        val l = local?.let(clean)
        val r = remote?.let(clean)
        val keys = when {
            l != null && r != null -> {
                val diff = differingKeys(l, r, ignoring = ignored(c))
                // A setting only one side has is kept by the merge.
                if (name == "preferences") diff.filter { value(l, it) != null && value(r, it) != null } else diff
            }
            l == null && r == null -> return null
            else -> listOf("deleted")
        }
        if (keys.isEmpty()) return null
        val localWithMedia = if (l == null) null else (localData?.let { c.items(it)[id]?.first } ?: l)
        return AutoResolvedConflict(
            id = UUID.randomUUID().toString(),
            section = c.section,
            collection = name,
            entityId = id,
            containerId = local?.optString("listId")?.takeIf { it.isNotEmpty() }
                ?: remote?.optString("listId")?.takeIf { it.isNotEmpty() },
            title = title(context, (if (kept == SyncSide.Local) l else r) ?: l ?: r, c),
            fieldKeys = keys,
            local = SyncJsonText.enc(localWithMedia),
            remote = SyncJsonText.enc(r),
            kept = kept,
            chosen = kept,
            peerName = peerName,
            date = now,
        )
    }

    /** The smart lists shown on one side and hidden on the other (account sync keeps them all in one item). */
    fun cloudSmartListRecords(
        context: Context,
        local: JSONObject?,
        remote: JSONObject?,
        kept: SyncSide,
        peerName: String,
        now: Long = System.currentTimeMillis(),
    ): List<AutoResolvedConflict> {
        if (local == null || remote == null) return emptyList()
        val c = collections.firstOrNull { it.name == "smartListPreferences" } ?: return emptyList()
        val L = c.items(local)
        val R = c.items(remote)
        return L.keys.sorted().mapNotNull { id ->
            val l = L[id]?.first ?: return@mapNotNull null
            val r = R[id]?.first ?: return@mapNotNull null
            if (CJ(l) == CJ(r)) return@mapNotNull null
            AutoResolvedConflict(
                id = UUID.randomUUID().toString(),
                section = c.section,
                collection = c.name,
                entityId = id,
                title = title(context, l, c),
                fieldKeys = listOf("isVisible"),
                local = SyncJsonText.enc(l),
                remote = SyncJsonText.enc(r),
                kept = kept,
                chosen = kept,
                peerName = peerName,
                date = now,
            )
        }
    }

    private fun differingKeys(
        l: JSONObject,
        r: JSONObject,
        prefix: String = "",
        ignoring: Set<String>,
    ): List<String> {
        val keys = sortedSetOf<String>().apply { l.keys().forEach { add(it) }; r.keys().forEach { add(it) } }
        val out = ArrayList<String>()
        for (key in keys) {
            if (key in ignoring) continue
            val lv = SyncConflictJSON.get(l, key)
            val rv = SyncConflictJSON.get(r, key)
            if (CJ(lv) == CJ(rv)) continue
            if (prefix.isEmpty() && (key == "reminder" || key == "entries") && lv is JSONObject && rv is JSONObject) {
                out += differingKeys(lv, rv, "$key.", if (key == "entries") emptySet() else ignoring)
            } else {
                out += prefix + key
            }
        }
        return out
    }

}

// ─────────────────────────────── Applying a choice ───────────────────────────────

internal object SyncConflictResolver {
    /** Switches an automatically handled item to [side]'s version. Off the main thread. */
    fun revert(item: AutoResolvedConflict, side: SyncSide, current: AppSnapshot): AppSnapshot {
        val chosen = SyncJsonText.obj(if (side == SyncSide.Remote) item.remote else item.local)
        val env = envelope(current)
        val root = env.getJSONObject("data")
        when (item.collection) {
            "reminders" -> {
                val lists = root.optJSONArray("lists") ?: JSONArray()
                var placed = false
                for (list in lists.objectsOf()) {
                    val rs = list.optJSONArray("reminders") ?: continue
                    val i = (0 until rs.length()).firstOrNull { rs.optJSONObject(it)?.optString("id") == item.entityId } ?: continue
                    if (chosen != null) rs.put(i, chosen) else rs.remove(i)
                    placed = true; break
                }
                if (!placed && chosen != null) {
                    lists.objectsOf().firstOrNull { it.optString("id") == item.containerId }?.let { list ->
                        (list.optJSONArray("reminders") ?: JSONArray().also { list.put("reminders", it) }).put(chosen)
                    }
                }
            }
            "lists" -> {
                val lists = root.optJSONArray("lists") ?: JSONArray()
                val i = (0 until lists.length()).firstOrNull { lists.optJSONObject(it)?.optString("id") == item.entityId }
                if (i != null) {
                    if (chosen != null) {
                        val now = lists.getJSONObject(i)
                        val fields = JSONObject(chosen.toString())
                        fields.put("reminders", now.opt("reminders")); fields.put("count", now.opt("count"))
                        lists.put(i, fields)
                    } else lists.remove(i)
                }
            }
            "preferences" -> {
                // Only the settings in conflict: the rest of the group may have changed since.
                if (chosen == null) return current
                val groups = root.optJSONArray("preferences") ?: JSONArray().also { root.put("preferences", it) }
                val index = (0 until groups.length()).firstOrNull { groups.optJSONObject(it)?.optString("name") == item.entityId }
                val existingEntries = index?.let { groups.optJSONObject(it)?.optJSONArray("entries") }.objectsOf().toMutableList()
                for (path in item.fieldKeys) {
                    val key = path.removePrefix(SyncConflictDetector.ENTRIES_PREFIX)
                    existingEntries.removeAll { it.optString("key") == key }
                    val entry = SyncConflictDetector.value(chosen, path)
                    if (entry != null && entry != JSONObject.NULL) existingEntries += entry as? JSONObject ?: continue
                }
                val group = JSONObject().put("name", item.entityId).put("entries", JSONArray(existingEntries))
                if (index != null) groups.put(index, group) else groups.put(group)
            }
            else -> {
                val items = root.optJSONArray(item.collection) ?: JSONArray()
                root.put(item.collection, replacing(item, chosen, items))
            }
        }
        // The other device's version came without images: the ones here stay.
        return decode(env, current = current, keepingImages = side == SyncSide.Remote)
    }

    private fun replacing(item: AutoResolvedConflict, chosen: JSONObject?, items: JSONArray): JSONArray {
        val copy = JSONArray(items.toString())
        val i = (0 until copy.length()).firstOrNull { copy.optJSONObject(it)?.let(SyncConflictJSON::idOf) == item.entityId }
        when {
            i != null && chosen != null -> copy.put(i, chosen)
            i != null -> copy.remove(i)
            chosen != null -> copy.put(chosen)
        }
        return copy
    }

    /** The whole snapshot as the backup format writes it, media references included, so it reads back unchanged. */
    private fun envelope(s: AppSnapshot): JSONObject =
        JSONObject(BackupCodec.encode("local", Instant.EPOCH, s, includeMedia = true, sizeLimits = false))

    private fun decode(env: JSONObject, current: AppSnapshot? = null, keepingImages: Boolean = false): AppSnapshot {
        val data = BackupCodec.decode(env.toString(), expectMediaIncluded = true, sizeLimits = false).data
        return if (keepingImages && current != null) CloudSyncManager.preserveLocalMedia(data, current) else data
    }

}

/** Runs after each LAN sync, from the sync's IO thread. Failures never fail the sync. */
internal suspend fun recordSyncConflicts(
    context: Context,
    base: AppSnapshot?,
    local: AppSnapshot,
    remote: AppSnapshot,
    merged: AppSnapshot,
    peerName: String,
) {
    if (base == null) return
    val found = runCatching { SyncConflictDetector.detect(context, base, local, remote, merged, peerName) }.getOrNull() ?: return
    withContext(Dispatchers.Main.immediate) { SyncConflictStore.record(found.resolved) }
}
