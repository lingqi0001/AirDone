package com.todo.app

import androidx.compose.ui.res.stringResource
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem

/** The same sort choices and reverse-order action in lists and aggregate views. */
@androidx.compose.runtime.Composable
internal fun reminderSortMenuItems(
    sort: String,
    onSort: (String) -> Unit,
    onReverse: () -> Unit,
): List<GlasmioCascadingMenuItem> = listOf(
    "manual" to stringResource(R.string.copy_reminder_sort_menu_manual),
    "due" to stringResource(R.string.copy_reminder_sort_menu_due_date),
    "created" to stringResource(R.string.copy_reminder_sort_menu_creation_date),
    "priority" to stringResource(R.string.copy_reminder_sort_menu_priority),
    "title" to stringResource(R.string.copy_reminder_sort_menu_title),
).map { (id, label) ->
    GlasmioCascadingMenuItem(label, if (sort == id) "checkmark" else null, onClick = { onSort(id) })
} + if (sort != "manual") listOf(
    GlasmioCascadingMenuItem(stringResource(R.string.copy_reminder_sort_menu_reverse_order), separatorBefore = true, onClick = onReverse),
) else emptyList()
