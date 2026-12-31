package com.todo.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local-only index mapping reminder and subtask IDs to their local image URIs/paths.
 *
 * Cloud snapshots never include media (`includeMedia = false`). When a user signs out and
 * removes synced reminders from the device, photo files remain on disk; this index preserves
 * the ID -> photo association so re-signing into the account later re-attaches local photos.
 */
internal object LocalMediaIndex {

    private const val FILE_NAME = "local_reminder_media_index.json"

    internal data class IndexData(
        val reminders: Map<String, List<String>> = emptyMap(),
        val subtasks: Map<String, List<String>> = emptyMap(),
    )

    private fun indexFile(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    internal fun read(context: Context): IndexData =
        readFromFile(indexFile(context))

    internal fun readFromFile(file: File): IndexData = runCatching {
        if (!file.exists()) return IndexData()
        val root = JSONObject(file.readText(Charsets.UTF_8))
        IndexData(
            reminders = readMap(root.optJSONObject("reminders")),
            subtasks = readMap(root.optJSONObject("subtasks")),
        )
    }.getOrDefault(IndexData())

    private fun writeToFile(file: File, data: IndexData) {
        runCatching {
            val root = JSONObject()
                .put("reminders", writeMap(data.reminders))
                .put("subtasks", writeMap(data.subtasks))
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    fun recordFromSnapshot(
        context: Context,
        snapshot: AppSnapshot,
        fileExists: (String) -> Boolean = ::defaultFileExists,
    ) {
        recordToFile(indexFile(context), snapshot, fileExists)
    }

    internal fun recordToFile(
        file: File,
        snapshot: AppSnapshot,
        fileExists: (String) -> Boolean = ::defaultFileExists,
    ) {
        val current = readFromFile(file)
        val reminders = current.reminders.toMutableMap()
        val subtasks = current.subtasks.toMutableMap()

        fun processReminder(r: ListReminder) {
            val valid = r.imageUris.filter(fileExists).distinct()
            if (valid.isNotEmpty()) {
                reminders[r.id] = valid
            } else {
                reminders.remove(r.id)
            }
            for (sub in r.subtasks) {
                val subValid = sub.details?.imageUris.orEmpty().filter(fileExists).distinct()
                if (subValid.isNotEmpty()) {
                    subtasks[sub.id] = subValid
                } else {
                    subtasks.remove(sub.id)
                }
            }
        }

        snapshot.lists.forEach { list -> list.reminders.forEach(::processReminder) }
        snapshot.recentlyDeleted.forEach { deleted -> deleted.reminder?.let(::processReminder) }
        val prunedReminders = reminders.mapValues { (_, uris) -> uris.filter(fileExists).distinct() }
            .filterValues { it.isNotEmpty() }
        val prunedSubtasks = subtasks.mapValues { (_, uris) -> uris.filter(fileExists).distinct() }
            .filterValues { it.isNotEmpty() }

        writeToFile(
            file,
            IndexData(
                reminders = prunedReminders,
                subtasks = prunedSubtasks,
            ),
        )
    }

    data class RestoreResult(
        val snapshot: AppSnapshot,
        val mediaRestored: Boolean,
    )

    fun restoreIntoSnapshot(
        context: Context,
        target: AppSnapshot,
        localSnapshot: AppSnapshot,
        fileExists: (String) -> Boolean = ::defaultFileExists,
    ): RestoreResult = restoreFromData(read(context), target, localSnapshot, fileExists)

    internal fun restoreFromData(
        index: IndexData,
        target: AppSnapshot,
        localSnapshot: AppSnapshot,
        fileExists: (String) -> Boolean = ::defaultFileExists,
    ): RestoreResult {
        if (
            index.reminders.isEmpty() &&
            index.subtasks.isEmpty()
        ) {
            return RestoreResult(target, mediaRestored = false)
        }
        val localReminderIds = buildSet {
            localSnapshot.lists.forEach { list -> list.reminders.forEach { add(it.id) } }
            localSnapshot.recentlyDeleted.forEach { it.reminder?.let { r -> add(r.id) } }
        }
        val localSubtaskIds = buildSet {
            localSnapshot.lists.forEach { list ->
                list.reminders.forEach { r -> r.subtasks.forEach { add(it.id) } }
            }
            localSnapshot.recentlyDeleted.forEach { d ->
                d.reminder?.subtasks?.forEach { add(it.id) }
            }
        }

        var changed = false

        fun restoreReminder(r: ListReminder): ListReminder {
            var updated = r
            if (updated.imageUris.isEmpty() && updated.id !in localReminderIds) {
                val restored = index.reminders[updated.id].orEmpty().filter(fileExists).distinct()
                if (restored.isNotEmpty()) {
                    updated = updated.copy(imageUris = restored)
                    changed = true
                }
            }
            if (updated.subtasks.isNotEmpty()) {
                val newSubtasks = updated.subtasks.map { sub ->
                    val details = sub.details
                    if (details != null && details.imageUris.isEmpty() && sub.id !in localSubtaskIds) {
                        val restoredSub = index.subtasks[sub.id].orEmpty().filter(fileExists).distinct()
                        if (restoredSub.isNotEmpty()) {
                            changed = true
                            sub.copy(details = details.copy(imageUris = restoredSub))
                        } else {
                            sub
                        }
                    } else if (details == null && sub.id !in localSubtaskIds) {
                        val restoredSub = index.subtasks[sub.id].orEmpty().filter(fileExists).distinct()
                        if (restoredSub.isNotEmpty()) {
                            changed = true
                            sub.copy(details = ListReminder(id = sub.id, title = sub.title, imageUris = restoredSub))
                        } else {
                            sub
                        }
                    } else {
                        sub
                    }
                }
                if (newSubtasks != updated.subtasks) {
                    updated = updated.copy(subtasks = newSubtasks)
                }
            }
            return updated
        }

        val restoredLists = target.lists.map { list ->
            val newReminders = list.reminders.map(::restoreReminder)
            if (newReminders != list.reminders) list.copy(reminders = newReminders) else list
        }
        val restoredDeleted = target.recentlyDeleted.map { deleted ->
            val rem = deleted.reminder
            if (rem != null) {
                val newReminder = restoreReminder(rem)
                if (newReminder != rem) deleted.copy(reminder = newReminder) else deleted
            } else {
                deleted
            }
        }
        if (!changed) return RestoreResult(target, mediaRestored = false)
        return RestoreResult(
            snapshot = target.copy(
                lists = restoredLists,
                recentlyDeleted = restoredDeleted,
            ),
            mediaRestored = true,
        )
    }

    private fun defaultFileExists(uriOrPath: String): Boolean {
        if (uriOrPath.isBlank()) return false
        if (uriOrPath.startsWith("content://") || uriOrPath.startsWith("file://")) return true
        return runCatching { File(uriOrPath).exists() }.getOrDefault(false)
    }

    private fun readMap(obj: JSONObject?): Map<String, List<String>> {
        if (obj == null) return emptyMap()
        val result = linkedMapOf<String, List<String>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val arr = obj.optJSONArray(key) ?: continue
            val list = buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            if (list.isNotEmpty()) result[key] = list
        }
        return result
    }

    private fun writeMap(map: Map<String, List<String>>): JSONObject = JSONObject().apply {
        for ((k, v) in map) {
            if (v.isNotEmpty()) {
                put(k, JSONArray().apply { v.forEach(::put) })
            }
        }
    }

}
