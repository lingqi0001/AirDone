package com.todo.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class DeletedReminder(
    val reminder: ListReminder,
    val deletedAt: Long = System.currentTimeMillis(),
    val originalListId: String? = null,
)

/**
 * Persists recently deleted reminders in app-private SharedPreferences with 30-day retention.
 */
internal object RecentlyDeletedStore {
    private const val PREFS_NAME = "todo_recently_deleted"
    private const val KEY_PAYLOAD = "recently_deleted_payload"
    internal const val CURRENT_SCHEMA_VERSION = 1
    internal const val RETENTION_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L

    fun pruneExpired(
        items: List<DeletedReminder>,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<DeletedReminder> = items.filter { nowMillis - it.deletedAt < RETENTION_MILLIS }

    private val writes = PendingListSave<DeletedReminder>(PREFS_NAME, KEY_PAYLOAD) { writeRecentlyDeletedPayload(it).toString() }

    fun save(context: Context, items: List<DeletedReminder>) = writes.save(context, items)

    fun load(context: Context): List<DeletedReminder> {
        writes.current()?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PAYLOAD, null) ?: return emptyList()
        val now = System.currentTimeMillis()
        val parsed = runCatching {
            val root = JSONObject(raw)
            val array = root.optJSONArray("items") ?: return@runCatching emptyList()
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val entry = array.optJSONObject(i) ?: continue
                    val reminderObj = entry.optJSONObject("reminder") ?: continue
                    val reminder = readReminders(JSONArray().apply { put(reminderObj) }).firstOrNull() ?: continue
                    val deletedAt = entry.optLong("deletedAt", now)
                    val originalListId = entry.optString("originalListId").takeIf { it.isNotBlank() }
                    add(
                        DeletedReminder(
                            reminder = reminder,
                            deletedAt = deletedAt,
                            originalListId = originalListId,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
        val active = pruneExpired(parsed, now).distinctBy { it.reminder.id }
        if (active.size != parsed.size) {
            save(context, active)
        }
        return active
    }

    /** Blocking variant used by the import transaction. */
    fun saveNow(context: Context, items: List<DeletedReminder>): Boolean {
        synchronized(TodoPersistenceLock) {
            writes.invalidate()
            val payload = writeRecentlyDeletedPayload(items)
            return context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PAYLOAD, payload.toString())
                .commit()
        }
    }

    fun defaultRecoveryListId(userLists: List<UserList>): String? =
        userLists.firstOrNull { it.id == "reminders" && !it.isGroup }?.id
            ?: userLists.firstOrNull { !it.isGroup }?.id

    fun rescheduleIfActive(context: Context, reminder: ListReminder, listId: String) {
        if (!reminder.completed && reminder.dateEnabled && reminder.dueAt != null) {
            ReminderAlarmScheduler.scheduleReminder(context, reminder, listId)
        }
    }
}

internal fun writeRecentlyDeletedPayload(items: List<DeletedReminder>): JSONObject {
    val pruned = RecentlyDeletedStore.pruneExpired(items).distinctBy { it.reminder.id }
    return JSONObject().apply {
        put("version", RecentlyDeletedStore.CURRENT_SCHEMA_VERSION)
        put(
            "items",
            JSONArray().apply {
                pruned.forEach { item ->
                    val reminderJson = writeReminders(listOf(item.reminder)).optJSONObject(0) ?: return@forEach
                    put(
                        JSONObject().apply {
                            put("deletedAt", item.deletedAt)
                            if (!item.originalListId.isNullOrBlank()) {
                                put("originalListId", item.originalListId)
                            }
                            put("reminder", reminderJson)
                        },
                    )
                }
            },
        )
    }
}
