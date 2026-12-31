package com.todo.app.wear

import com.chronotask.wear.model.*
import com.todo.app.*

/** A toggle carries the state seen by the watch so a retry cannot undo a completion. */
internal fun applyWatchEdit(list: UserList, request: WatchListRequest): UserList? {
    val row = request.row ?: return null
    if (list.id != request.listID || list.isGroup || list.listType == UserListType.SmartList ||
        row.sourceListID != list.id || row.id.isBlank()) return null
    val items = list.reminders.toMutableList()
    when (request.action) {
        WatchListAction.refresh -> return list
        WatchListAction.add -> {
            val title = row.title.trim()
            if (title.isEmpty() || row.parentID != null) return null
            val existing = items.firstOrNull { it.id == row.id }
            if (existing != null) return list.takeIf { existing.title == title }
            items.add(ListReminder(id = row.id, title = title))
        }
        WatchListAction.toggle -> {
            val i = items.indexOfFirst { it.id == (row.parentID ?: row.id) }
            if (i < 0) return null
            val current = items[i]
            if (row.parentID == null) {
                if (current.completed != row.completed || current.dueAt != row.dueAt) return list
                items[i] = if (current.completed) current.copy(completed = false, completedAt = null)
                    else completeReminder(current)
            } else {
                val children = current.subtasks.toMutableList()
                val j = children.indexOfFirst { it.id == row.id }
                if (j < 0) return null
                val child = children[j]
                if (child.completed != row.completed || child.details?.dueAt != row.dueAt) return list
                val done = !child.completed
                children[j] = child.copy(completed = done, details = child.details?.copy(
                    completed = done, completedAt = if (done) System.currentTimeMillis() else null))
                items[i] = current.copy(subtasks = children)
            }
        }
    }
    return list.copy(reminders = items, count = items.count { !it.completed })
}
