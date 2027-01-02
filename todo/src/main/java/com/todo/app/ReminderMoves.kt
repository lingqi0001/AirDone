package com.todo.app

internal val UserList.acceptsReminders: Boolean
    get() = !isGroup && listType != UserListType.SmartList

/** Built-in and custom smart lists both select reminders in their backing lists. */
internal fun selectionSourceList(route: String?, lists: List<UserList>): UserList? {
    if (route == null || !route.startsWith("user-list:")) return null
    val id = route.removePrefix("user-list:")
    return lists.firstOrNull { it.id == id && it.acceptsReminders }
}

/** Prepare one snapshot. A missing target or an ID collision never removes the source. */
internal fun moveReminders(
    lists: List<UserList>,
    sources: Set<String>,
    ids: Set<String>,
    targetId: String,
): List<UserList> {
    val target = lists.firstOrNull { it.id == targetId && it.acceptsReminders } ?: return lists
    val moving = lists.filter { it.id in sources && it.id != targetId && it.acceptsReminders }
        .flatMap { it.reminders }.filter { it.id in ids }
    if (moving.isEmpty()) return lists
    val movedIds = moving.mapTo(hashSetOf()) { it.id }
    if (moving.size != movedIds.size || target.reminders.any { it.id in movedIds }) return lists
    return lists.map { list ->
        val items = when {
            list.id == targetId -> list.reminders + moving.map { it.copy(sectionId = null, isManualCategory = false) }
            list.id in sources && list.acceptsReminders && list.reminders.any { it.id in movedIds } ->
                list.reminders.filterNot { it.id in movedIds }
            else -> return@map list
        }
        list.copy(reminders = items, count = items.count { !it.completed })
    }
}

/** Content changes must reach pinned lists too. Never reorder, insert or drop lists here. */
internal fun mergeListEdits(current: List<UserList>, edited: List<UserList>): List<UserList> {
    val byId = edited.associateBy { it.id }
    if (byId.size != edited.size || byId.size != current.size || current.any { it.id !in byId }) return current
    return current.map { byId.getValue(it.id) }
}
