package com.todo.app

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject

internal enum class UserListType(val storageKey: String) {
    Standard("standard"),
    Groceries("groceries"),
    SmartList("smart_list"),
    ;

    companion object {
        fun fromKey(key: String?): UserListType =
            entries.firstOrNull { it.storageKey == key } ?: Standard
    }
}

internal const val STANDARD_LIST_ICON = "list.bullet"
internal const val GROCERIES_LIST_ICON = "cart.fill"
internal const val SMART_LIST_ICON = "line.3.horizontal.decrease.circle.fill"

internal val STANDARD_LIST_COLOR = Color(0xFFF7A23A)
internal val GROCERIES_LIST_COLOR = Color(0xFF76BF4E)
internal val SMART_LIST_COLOR = Color(0xFF3A8CD6)

internal fun defaultListIconForType(listType: UserListType): String = when (listType) {
    UserListType.Groceries -> GROCERIES_LIST_ICON
    UserListType.SmartList -> SMART_LIST_ICON
    UserListType.Standard -> STANDARD_LIST_ICON
}

internal fun defaultListColorForType(listType: UserListType): Color = when (listType) {
    UserListType.Groceries -> GROCERIES_LIST_COLOR
    UserListType.SmartList -> SMART_LIST_COLOR
    UserListType.Standard -> STANDARD_LIST_COLOR
}

internal fun UserList.resolvedIcon(): String = when {
    icon.startsWith("sticker:") -> defaultListIconForType(listType)
    listType == UserListType.Groceries && icon == STANDARD_LIST_ICON -> GROCERIES_LIST_ICON
    listType == UserListType.SmartList && icon == STANDARD_LIST_ICON -> SMART_LIST_ICON
    else -> icon
}

internal data class UserList(
    val id: String,
    val name: String,
    val color: Color,
    val icon: String,
    val count: Int = 0,
    val reminders: List<ListReminder> = emptyList(),
    val sections: List<ListSection> = emptyList(),
    val columns: Boolean = false,
    val showCompleted: Boolean = false,
    val othersCollapsed: Boolean = false,
    val sort: String = "manual",
    val ascending: Boolean = true,
    val isGroup: Boolean = false,
    val parentGroupId: String? = null,
    /** Set when this list was created from a template; drives the template toolbar action. */
    val templateId: String? = null,
    val listType: UserListType = UserListType.Standard,
    val smartFilters: SmartListFiltersState? = null,
    val isShared: Boolean = false,
    val sharedCount: Int? = null,
    val sharedPublic: Boolean = false,
)

internal data class SmartListPreference(
    val id: String,
    val isVisible: Boolean,
)

/**
 * Persists user-created lists in app-private SharedPreferences using a versioned JSON payload
 * so saved lists survive process death and app upgrades.
 */
internal object UserListStore {
    // Invalidate older download results as soon as an edit is submitted, before JSON encoding.
    val changes = ListEditRevision()
    private const val PREFS_NAME = "todo_user_lists"
    private const val KEY_PAYLOAD = "user_lists_payload"
    private const val KEY_SIDEBAR_EXPANDED = "sidebar_expanded"
    private const val KEY_SIDEBAR_HOME_MODE = "sidebar_home_mode"
    private const val KEY_SIDEBAR_HOME_ROUTE = "sidebar_home_route"
    internal const val CURRENT_SCHEMA_VERSION = 2
    private const val KEY_CORRUPT_BACKUP = "user_lists_payload_corrupt_backup"

    private val defaultColorArgb = Color(0xFFFF9500).toArgb()

    fun defaultLists(context: Context? = null): List<UserList> {
        val defaultName = context?.getString(R.string.default_list_reminders)
            ?: runCatching { SharedText.string(R.string.default_list_reminders) }.getOrDefault("Reminders")
        val groceriesName = context?.getString(R.string.list_type_groceries)
            ?: runCatching { SharedText.string(R.string.list_type_groceries) }.getOrDefault("Groceries")
        return listOf(
            UserList(
                id = "reminders",
                name = defaultName,
                color = Color(0xFFFF9500),
                icon = "list.bullet",
                count = 0,
            ),
            UserList(
                id = "groceries",
                name = groceriesName,
                color = GROCERIES_LIST_COLOR,
                icon = GROCERIES_LIST_ICON,
                listType = UserListType.Groceries,
                count = 0,
            ),
        )
    }

    fun load(context: Context): List<UserList> {
        TodoBackgroundSaver.awaitIdle()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PAYLOAD, null)
        if (raw == null) {
            val defaults = defaultLists(context)
            save(context, defaults)
            return defaults
        }

        return runCatching {
            val root = JSONObject(raw)
            // Keep forward/backward compatibility across schema versions by reading known fields safely.
            val array = root.optJSONArray("lists") ?: run {
                preserveCorruptPayload(prefs, raw)
                return@runCatching defaultLists(context)
            }
            var skipped = false
            val parsedLists = buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    // One malformed list must not hide every other list.
                    val item = runCatching { parseUserList(context, obj) }.getOrNull()
                    if (item == null) {
                        skipped = true
                        continue
                    }
                    add(item)
                }
            }
            if (skipped) preserveCorruptPayload(prefs, raw)
            if (parsedLists.isEmpty() && array.length() > 0) defaultLists(context) else parsedLists
        }.getOrElse {
            preserveCorruptPayload(prefs, raw)
            defaultLists(context)
        }
    }

    /**
     * Keeps the unreadable payload under a separate key so the next [save] (which overwrites
     * the live payload) cannot destroy the only copy of the user's data.
     */
    private fun preserveCorruptPayload(prefs: android.content.SharedPreferences, raw: String) {
        if (prefs.getString(KEY_CORRUPT_BACKUP, null) == null) {
            prefs.edit().putString(KEY_CORRUPT_BACKUP, raw).commit()
        }
    }

    internal fun parseUserList(context: Context, obj: JSONObject): UserList? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        var name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
        if (id == "reminders" && name in MatchTerms.legacyDefaultNames("list.reminders")) {
            name = context.getString(R.string.default_list_reminders)
        }
        val colorArgb = if (obj.has("colorArgb")) obj.optInt("colorArgb", defaultColorArgb) else defaultColorArgb
        val icon = obj.optString("icon", "list.bullet").ifBlank { "list.bullet" }
        val isGroup = obj.optBoolean("isGroup", false)
        val parentGroupId = obj.optString("parentGroupId").takeIf { it.isNotBlank() }
        val templateId = obj.optString("templateId").takeIf { it.isNotBlank() }
        val sections = readSections(obj.optJSONArray("sections"))
        val sectionIds = sections.mapTo(HashSet()) { it.id }
        // A reminder pointing at a section the list no longer has would match no section and
        // vanish from the list and its print-out; show it under Others instead.
        val reminders = readReminders(obj.optJSONArray("reminders")).distinctBy { it.id }.map {
            if (it.sectionId != null && it.sectionId !in sectionIds) it.copy(sectionId = null) else it
        }
        return UserList(
            id = id,
            name = name,
            color = Color(colorArgb),
            icon = icon,
            count = reminders.count { !it.completed },
            reminders = reminders,
            sections = sections,
            columns = obj.optBoolean("columns"),
            showCompleted = obj.optBoolean("showCompleted"),
            othersCollapsed = obj.optBoolean("othersCollapsed"),
            sort = obj.optString("sort", "manual"),
            ascending = obj.optBoolean("ascending", true),
            isGroup = isGroup,
            parentGroupId = parentGroupId,
            templateId = templateId,
            listType = UserListType.fromKey(obj.optString("listType")),
            smartFilters = readSmartFilters(obj.optJSONObject("smartFilters")),
            isShared = obj.optBoolean("isShared", false),
            sharedCount = obj.takeIf { it.has("sharedCount") && !it.isNull("sharedCount") }?.optInt("sharedCount"),
            sharedPublic = obj.optBoolean("sharedPublic", false),
        )
    }

    private const val WATCH_RECEIPTS = "watch_applied_edits"

    fun hasWatchReceipt(context: Context, id: String): Boolean = synchronized(TodoPersistenceLock) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(WATCH_RECEIPTS, null)?.lineSequence()?.any { it == id } == true
    }

    fun save(context: Context, lists: List<UserList>, watchOperation: String? = null) {
        val appContext = context.applicationContext
        changes.edited()
        val snapshot = lists.toList()
        val owner = ICloudRemindersController.uploadOwner(appContext)
        // Serialize off the main thread: a full payload rebuild is O(all reminders).
        TodoBackgroundSaver.enqueue(PREFS_NAME) { generation ->
            val payload = encodeLists(snapshot)
            var shouldNotify = false
            synchronized(TodoPersistenceLock) {
                if (TodoBackgroundSaver.isCurrent(PREFS_NAME, generation)) {
                    val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val changed = prefs.getString(KEY_PAYLOAD, null) != payload
                    val edit = prefs.edit().putString(KEY_PAYLOAD, payload)
                    if (changed) ICloudJournal.stage(prefs, edit, owner)
                    if (watchOperation != null) {
                        val ids = prefs.getString(WATCH_RECEIPTS, null).orEmpty().lines()
                        edit.putString(WATCH_RECEIPTS, appendWatchReceipt(ids, watchOperation))
                    }
                    if (edit.commit()) {
                        shouldNotify = changed && owner != null
                    } else {
                        // SharedPreferences updates memory even on a failed disk write.
                        // Do not acknowledge a receipt which only exists in memory.
                        if (watchOperation != null) {
                            val kept = prefs.getString(WATCH_RECEIPTS, null).orEmpty().lines() - watchOperation
                            prefs.edit().putString(WATCH_RECEIPTS, kept.joinToString("\n")).apply()
                        }
                        ICloudRemindersController.storageFailure(appContext)
                    }
                }
            }
            if (shouldNotify) ICloudRemindersController.onLocalListsSaved(appContext, snapshot)
        }
    }

    fun encodeLists(lists: List<UserList>): String = JSONObject()
        .put("schemaVersion", CURRENT_SCHEMA_VERSION)
        .put("lists", writeUserLists(lists)).toString()

    /** A headless pull replaces the three related fields in one transaction. */
    fun commitDownload(
        context: Context,
        revision: Long,
        encoded: String,
        pins: List<String>,
        smartPrefs: List<SmartListPreference>,
    ): Boolean = synchronized(TodoPersistenceLock) {
        if (!changes.isCurrent(revision)) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.contains("icloud_change_id")) return false
        prefs.edit().putString(KEY_PAYLOAD, encoded)
            .putString(KEY_PINNED_LISTS, JSONArray(pins.distinct()).toString())
            .putString(KEY_SMART_LISTS, encodeSmartListPreferences(smartPrefs))
            .commit().also { if (it) changes.edited() }
    }

    /** Blocking variant used by the import transaction so the payload is on disk before commit. */
    fun saveNow(context: Context, lists: List<UserList>): Boolean {
        synchronized(TodoPersistenceLock) {
            changes.edited()
            TodoBackgroundSaver.nextGeneration(PREFS_NAME)
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.edit().putString(KEY_PAYLOAD, encodeLists(lists)).commit()
        }
    }

    private const val KEY_SMART_LISTS = "smart_lists_prefs"
    private const val KEY_PINNED_LISTS = "pinned_list_ids"
    private const val KEY_MY_LISTS_ORDER = "my_lists_order"

    fun loadMyListsOrder(context: Context): List<String> {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MY_LISTS_ORDER, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }.distinct()
        }.getOrDefault(emptyList())
    }

    fun saveMyListsOrder(context: Context, ids: List<String>) {
        synchronized(TodoPersistenceLock) {
            val array = JSONArray()
            ids.distinct().forEach(array::put)
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_MY_LISTS_ORDER, array.toString()).apply()
        }
    }

    fun loadPinnedListIds(context: Context): List<String> {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PINNED_LISTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }.distinct()
        }.getOrDefault(emptyList())
    }

    fun savePinnedListIds(context: Context, ids: List<String>) {
        val appContext = context.applicationContext
        val owner = ICloudRemindersController.uploadOwner(appContext)
        val committed = synchronized(TodoPersistenceLock) {
            val array = JSONArray()
            ids.distinct().forEach(array::put)
            val encoded = array.toString()
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (encoded == prefs.getString(KEY_PINNED_LISTS, "[]")) return
            changes.edited()
            val edit = prefs.edit().putString(KEY_PINNED_LISTS, encoded)
            ICloudJournal.stage(prefs, edit, owner)
            edit.commit()
        }
        if (!committed) {
            ICloudRemindersController.storageFailure(appContext)
            return
        }
        if (owner != null) ICloudRemindersController.pinsChanged(appContext)
    }

    fun savePinnedListIdsNow(context: Context, ids: List<String>): Boolean {
        synchronized(TodoPersistenceLock) {
            val array = JSONArray()
            ids.distinct().forEach(array::put)
            return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_PINNED_LISTS, array.toString()).commit()
        }
    }

    fun defaultSmartListPreferences(): List<SmartListPreference> = listOf(
        // Order and visibility match the Reminders-only home layout (HomeLayoutDefaults).
        SmartListPreference("today", true),
        SmartListPreference("scheduled", true),
        SmartListPreference("all", true),
        SmartListPreference("flagged", true),
        SmartListPreference("urgent", true),
        SmartListPreference("completed", true),
        SmartListPreference("assigned", false),
    )

    fun seedSmartListPreferences(context: Context) = synchronized(TodoPersistenceLock) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_SMART_LISTS)) {
            prefs.edit().putString(KEY_SMART_LISTS, encodeSmartListPreferences(defaultSmartListPreferences())).apply()
        }
    }

    fun loadSmartListPreferences(context: Context): List<SmartListPreference> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SMART_LISTS, null) ?: return defaultSmartListPreferences()
        return runCatching {
            val parsed = decodeSmartListPreferences(raw)
            val defaults = defaultSmartListPreferences()
            val existingIds = parsed.map { it.id }.toSet()
            parsed + defaults.filter { it.id !in existingIds }
        }.getOrElse {
            defaultSmartListPreferences()
        }
    }

    internal fun decodeSmartListPreferences(raw: String?): List<SmartListPreference> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = JSONArray(raw)
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val isVisible = obj.optBoolean("isVisible", true)
                add(SmartListPreference(id = id, isVisible = isVisible))
            }
        }
    }

    internal fun encodeSmartListPreferences(items: List<SmartListPreference>): String {
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("isVisible", item.isVisible)
                },
            )
        }
        return array.toString()
    }

    fun saveSmartListPreferences(context: Context, items: List<SmartListPreference>) {
        val appContext = context.applicationContext
        val owner = ICloudRemindersController.uploadOwner(appContext)
        val encoded = encodeSmartListPreferences(items)
        val committed = synchronized(TodoPersistenceLock) {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (encoded == prefs.getString(KEY_SMART_LISTS, null)) return
            changes.edited()
            val edit = prefs.edit().putString(KEY_SMART_LISTS, encoded)
            ICloudJournal.stage(prefs, edit, owner)
            edit.commit()
        }
        if (!committed) {
            ICloudRemindersController.storageFailure(appContext)
            return
        }
        if (owner != null) ICloudRemindersController.pinsChanged(appContext)
    }

    fun saveSmartListPreferencesNow(context: Context, items: List<SmartListPreference>): Boolean {
        synchronized(TodoPersistenceLock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.edit().putString(KEY_SMART_LISTS, encodeSmartListPreferences(items)).commit()
        }
    }

    /** Returns the persisted landscape/tablet sidebar visibility preference, defaulting to expanded. */
    fun loadSidebarExpanded(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SIDEBAR_EXPANDED, true)

    /** Persists the user's landscape/tablet sidebar visibility preference. */
    fun saveSidebarExpanded(context: Context, expanded: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SIDEBAR_EXPANDED, expanded).apply()
    }

    /** Tablet sidebar width the user dragged to, in dp; 0 means automatic. */
    fun loadSidebarWidthDp(context: Context): Float =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat("tablet_sidebar_width_dp", 0f)

    fun saveSidebarWidthDp(context: Context, widthDp: Float) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putFloat("tablet_sidebar_width_dp", widthDp).apply()
    }

    /** Returns whether Sidebar Home Mode is enabled (home screen lives in GlasmioSidebar). */
    fun loadSidebarHomeModeEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SIDEBAR_HOME_MODE, false)

    /** Persists whether Sidebar Home Mode is enabled. */
    fun saveSidebarHomeModeEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SIDEBAR_HOME_MODE, enabled).apply()
    }

    /** Returns the persisted home route for Sidebar Home Mode, defaulting to Today. */
    fun loadSidebarHomeRoute(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SIDEBAR_HOME_ROUTE, null)
            ?.takeIf { it.isNotBlank() }
            ?: "detail:today"

    /** Persists the selected home route for Sidebar Home Mode. */
    fun saveSidebarHomeRoute(context: Context, route: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SIDEBAR_HOME_ROUTE, route).apply()
    }
}

internal fun writeUserLists(lists: List<UserList>): JSONArray = JSONArray().apply {
    for (item in lists) {
        put(
            JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("colorArgb", item.color.toArgb())
                put("icon", item.icon)
                put("count", item.count)
                put("reminders", writeReminders(item.reminders))
                put("sections", writeSections(item.sections))
                put("columns", item.columns)
                put("showCompleted", item.showCompleted)
                put("othersCollapsed", item.othersCollapsed)
                put("sort", item.sort)
                put("ascending", item.ascending)
                put("isGroup", item.isGroup)
                if (item.parentGroupId != null) {
                    put("parentGroupId", item.parentGroupId)
                }
                if (item.templateId != null) {
                    put("templateId", item.templateId)
                }
                if (item.listType != UserListType.Standard) {
                    put("listType", item.listType.storageKey)
                }
                if (item.smartFilters != null) {
                    put("smartFilters", writeSmartFilters(item.smartFilters))
                }
                if (item.isShared) {
                    put("isShared", true)
                }
                if (item.sharedCount != null) {
                    put("sharedCount", item.sharedCount)
                }
                if (item.sharedPublic) {
                    put("sharedPublic", true)
                }
            }
        )
    }
}

private fun readStringList(arr: JSONArray?): List<String> = buildList {
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) add(s)
        }
    }
}

private fun writeStringList(items: List<String>): JSONArray = JSONArray().apply {
    items.forEach { put(it) }
}

private inline fun <reified E : Enum<E>> enumFromName(name: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default

internal fun readSmartFilters(obj: JSONObject?): SmartListFiltersState? {
    if (obj == null) return null
    return SmartListFiltersState(
        matchMode = enumFromName(obj.optString("matchMode"), SmartFilterMatchMode.All),
        tags = enumFromName(obj.optString("tags"), TagsFilterOption.Off),
        includedTags = readStringList(obj.optJSONArray("includedTags")),
        excludedTags = readStringList(obj.optJSONArray("excludedTags")),
        date = enumFromName(obj.optString("date"), DateFilterOption.Off),
        includePastDue = obj.optBoolean("includePastDue", false),
        dateFromEpochDay = obj.optLong("dateFromEpochDay", java.time.LocalDate.now().toEpochDay()),
        dateToEpochDay = obj.optLong("dateToEpochDay", java.time.LocalDate.now().toEpochDay()),
        relativeDirection = enumFromName(obj.optString("relativeDirection"), RelativeDateDirection.InTheNext),
        relativeAmount = obj.optInt("relativeAmount", 1).coerceIn(1, 99),
        relativeUnit = enumFromName(obj.optString("relativeUnit"), RelativeDateUnit.Day),
        time = enumFromName(obj.optString("time"), TimeFilterOption.Off),
        location = enumFromName(obj.optString("location"), LocationFilterOption.Off),
        locationPreset = ReminderLocationPreset.fromKey(obj.optString("locationPreset")),
        locationName = obj.optString("locationName", ""),
        flag = enumFromName(obj.optString("flag"), FlagFilterOption.Off),
        priority = enumFromName(obj.optString("priority"), PriorityFilterOption.Off),
        lists = enumFromName(obj.optString("lists"), ListsFilterOption.Off),
        selectedListIds = readStringList(obj.optJSONArray("selectedListIds")),
    )
}

internal fun writeSmartFilters(filters: SmartListFiltersState): JSONObject = JSONObject().apply {
    put("matchMode", filters.matchMode.name)
    put("tags", filters.tags.name)
    put("includedTags", writeStringList(filters.includedTags))
    put("excludedTags", writeStringList(filters.excludedTags))
    put("date", filters.date.name)
    put("includePastDue", filters.includePastDue)
    put("dateFromEpochDay", filters.dateFromEpochDay)
    put("dateToEpochDay", filters.dateToEpochDay)
    put("relativeDirection", filters.relativeDirection.name)
    put("relativeAmount", filters.relativeAmount)
    put("relativeUnit", filters.relativeUnit.name)
    put("time", filters.time.name)
    put("location", filters.location.name)
    put("locationPreset", filters.locationPreset.storageKey)
    put("locationName", filters.locationName)
    put("flag", filters.flag.name)
    put("priority", filters.priority.name)
    put("lists", filters.lists.name)
    put("selectedListIds", writeStringList(filters.selectedListIds))
}


/** An edit can be visible on screen before it reaches the journal on the save thread. */
internal class ListEditRevision {
    private val revision = java.util.concurrent.atomic.AtomicLong()
    fun current(): Long = revision.get()
    fun edited() { revision.incrementAndGet() }
    fun isCurrent(start: Long) = current() == start
}

internal fun appendWatchReceipt(ids: List<String>, operation: String): String =
    (ids.filter { it.isNotBlank() && it != operation }.takeLast(255) + operation).joinToString("\n")
