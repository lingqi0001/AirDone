package com.todo.app

import android.content.Context

internal object HomeLayoutDefaults {
    private const val PREFS = "todo_home_cards"
    private const val KEY_SEEDED = "layout_seeded_reminders_v1"

    fun ensure(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.getBoolean(KEY_SEEDED, false)) {
            // Upgrades and restored backups can already contain a customized layout.
            if (!p.contains("hidden")) HomeCardSizeStore.saveHidden(context, emptyList())
            UserListStore.seedSmartListPreferences(context)
            p.edit()
                .putBoolean(KEY_SEEDED, true)
                .apply()
        }
    }
}
