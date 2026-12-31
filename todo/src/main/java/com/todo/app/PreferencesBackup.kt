package com.todo.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

/** One SharedPreferences value. [type] is one of [PreferencesBackup.TYPES]; sets are a JSON array string. */
internal data class PrefEntry(val key: String, val type: String, val value: String)

internal data class PrefsGroup(val name: String, val entries: List<PrefEntry>)

/**
 * Only whitelisted files and keys are ever read or written: a crafted backup file must not be able to touch
 * account tokens, the cloud-sync bookkeeping or the backup source id. Theme and language are left out on
 * purpose because they are per-device choices.
 */
internal object PreferencesBackup {

    val TYPES = setOf("string", "bool", "int", "long", "float", "set")

    /** File name -> allowed keys, or null for every key in the file. */
    private val SPEC: Map<String, Set<String>?> = linkedMapOf(
        "todo_skin" to null,
        "todo_home_cards" to null,
        "todo_shared_lists" to null,
        "todo_shared_templates" to null,
        "todo_user_lists" to setOf("sidebar_expanded", "sidebar_home_mode", "sidebar_home_route"),
    )

    fun knows(group: String): Boolean = SPEC.containsKey(group)

    val groupNames: List<String> get() = SPEC.keys.toList()

    fun isAllowed(group: String, key: String): Boolean {
        if (!SPEC.containsKey(group)) return false
        val keys = SPEC[group]
        return keys == null || key in keys
    }

    fun read(context: Context): List<PrefsGroup> = synchronized(TodoPersistenceLock) {
        SPEC.mapNotNull { (name, keys) ->
            val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
            val entries = prefs.all.entries
                .filter { (key, _) -> keys == null || key in keys }
                .mapNotNull { (key, value) -> encodeValue(key, value) }
                .sortedBy { it.key }
            PrefsGroup(name, entries)
        }
    }

    /**
     * Applies [groups]. A group present in the list replaces the whitelisted keys of its file; files that are
     * not listed (an older backup) are left alone.
     */
    fun write(context: Context, groups: List<PrefsGroup>): Boolean = synchronized(TodoPersistenceLock) {
        var ok = true
        for (group in groups) {
            if (!SPEC.containsKey(group.name)) continue
            val keys = SPEC[group.name]
            val prefs = context.applicationContext.getSharedPreferences(group.name, Context.MODE_PRIVATE)
            val entries = group.entries
            val edit = prefs.edit()
            if (keys == null) edit.clear() else keys.forEach { edit.remove(it) }
            entries.forEach { entry ->
                if (isAllowed(group.name, entry.key)) applyValue(edit, entry)
            }
            if (!edit.commit()) ok = false
        }
        ok
    }

    /** Manual-import merge: the user's current values win, the file only fills keys that are not set locally. */
    fun mergeKeepCurrent(current: List<PrefsGroup>, imported: List<PrefsGroup>): List<PrefsGroup> {
        val byName = current.associateByTo(LinkedHashMap()) { it.name }
        for (group in imported) {
            val existing = byName[group.name]
            if (existing == null) {
                byName[group.name] = group
                continue
            }
            val have = existing.entries.mapTo(HashSet()) { it.key }
            byName[group.name] = existing.copy(
                entries = (existing.entries + group.entries.filter { it.key !in have }).sortedBy { it.key },
            )
        }
        return byName.values.toList()
    }

    fun flatten(groups: List<PrefsGroup>): List<Triple<String, String, PrefEntry>> =
        groups.flatMap { g -> g.entries.map { Triple(g.name, it.key, it) } }

    fun regroup(flat: List<Triple<String, String, PrefEntry>>, groupNames: Collection<String>): List<PrefsGroup> {
        val grouped = flat.groupBy({ it.first }, { it.third })
        return (groupNames + grouped.keys).distinct().map { name ->
            PrefsGroup(name, grouped[name].orEmpty().sortedBy { it.key })
        }
    }

    /** True when [value] is a well-formed value for [type]. */
    fun isValid(type: String, value: String): Boolean = when (type) {
        "string" -> true
        "bool" -> value == "true" || value == "false"
        "int" -> value.toIntOrNull() != null
        "long" -> value.toLongOrNull() != null
        "float" -> value.toFloatOrNull() != null
        "set" -> runCatching {
            val array = JSONArray(value)
            (0 until array.length()).all { array.get(it) is String }
        }.getOrDefault(false)
        else -> false
    }

    private fun encodeValue(key: String, value: Any?): PrefEntry? = when (value) {
        is String -> PrefEntry(key, "string", value)
        is Boolean -> PrefEntry(key, "bool", value.toString())
        is Int -> PrefEntry(key, "int", value.toString())
        is Long -> PrefEntry(key, "long", value.toString())
        is Float -> PrefEntry(key, "float", value.toString())
        is Set<*> -> PrefEntry(
            key,
            "set",
            JSONArray(value.filterIsInstance<String>().sorted()).toString(),
        )
        else -> null
    }

    private fun applyValue(edit: SharedPreferences.Editor, entry: PrefEntry) {
        if (!isValid(entry.type, entry.value)) return
        when (entry.type) {
            "string" -> edit.putString(entry.key, entry.value)
            "bool" -> edit.putBoolean(entry.key, entry.value.toBoolean())
            "int" -> edit.putInt(entry.key, entry.value.toInt())
            "long" -> edit.putLong(entry.key, entry.value.toLong())
            "float" -> edit.putFloat(entry.key, entry.value.toFloat())
            "set" -> {
                val array = JSONArray(entry.value)
                edit.putStringSet(entry.key, (0 until array.length()).mapTo(HashSet()) { array.getString(it) })
            }
        }
    }
}
