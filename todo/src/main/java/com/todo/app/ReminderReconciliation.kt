package com.todo.app

/** Compare complete snapshots in order. Only storage identities and creation time differ
 * between copies. Keep multiplicity, section placement, subtasks and all user data. */
internal fun duplicateCloudLists(lists: List<UserList>): List<UserList> {
    val seen = hashSetOf<UserList>()
    return lists.asSequence()
        .filter { it.id.startsWith(ICLOUD_ID_PREFIX) && it.acceptsReminders && !it.isShared && !it.sharedPublic }
        .sortedBy { it.id }
        .filter { list ->
            val sections = list.sections.mapIndexed { index, section -> section.id to index.toString() }.toMap()
            fun normalized(r: ListReminder): ListReminder = r.copy(
                id = "",
                createdAt = 0L,
                sectionId = r.sectionId?.let { sections[it] ?: "unmapped:$it" },
                subtasks = r.subtasks.map { child ->
                    child.copy(id = "", details = child.details?.let(::normalized))
                },
            )
            !seen.add(list.copy(
                id = "",
                sections = list.sections.mapIndexed { i, section -> section.copy(id = i.toString()) },
                reminders = list.reminders.map(::normalized),
            ))
        }.toList()
}

private val ListReminder.hasActiveAlarm: Boolean
    get() = !completed && dateEnabled && dueAt != null

/** Child alarms use the row ID even when the nested details have a different ID. */
internal fun activeAlarmReminder(lists: List<UserList>, listId: String, id: String): ListReminder? {
    val list = lists.firstOrNull { it.id == listId } ?: return null
    for (parent in list.reminders) {
        if (parent.id == id) return parent.takeIf { it.hasActiveAlarm }
        if (parent.completed) continue
        val child = parent.subtasks.firstOrNull { it.id == id && !it.completed } ?: continue
        val details = child.details ?: return null
        return details.copy(id = child.id, title = child.title, completed = false).takeIf { it.hasActiveAlarm }
    }
    return null
}

internal fun staleAlarmIds(before: List<UserList>, after: List<UserList>): Set<String> {
    fun activeIds(lists: List<UserList>) = buildSet {
        for (list in lists) for (r in list.reminders) {
            if (r.completed) continue
            if (r.hasActiveAlarm) add(r.id)
            for (child in r.subtasks) {
                val details = child.details ?: continue
                if (!child.completed && details.dateEnabled && details.dueAt != null) add(child.id)
            }
        }
    }
    return activeIds(before) - activeIds(after)
}
