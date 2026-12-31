package com.todo.app

import android.app.Application
import android.content.Context
import android.content.SharedPreferences

/**
 * Recovers an interrupted import before any activity, receiver, or store reader can observe the
 * half-written payload.
 */
class TodoApplication : Application() {
    private val widgetPreferences = mutableListOf<SharedPreferences>()
    private val widgetListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        DesktopWidgetRefresh.request(this)
        com.todo.app.wear.WearPublisher.requestPublish(this)
    }

    override fun onCreate() {
        super.onCreate()
        SharedText.initialize(this)
        runCatching { BackupStore.recoverIfNeeded(this) }
        listOf("todo_app_settings", "todo_user_lists")
            .forEach { name ->
                getSharedPreferences(name, Context.MODE_PRIVATE).also {
                    widgetPreferences.add(it)
                    it.registerOnSharedPreferenceChangeListener(widgetListener)
                }
            }
        ICloudRemindersController.initialize(this)
        AppUpdater.cleanupOldApksAsync(this)
        com.todo.app.wear.WearPublisher.requestPublish(this)
        if (ICloudRemindersController.account != null && ICloudRemindersController.enabled) {
            ICloudSyncJobService.schedule(this)
        }
    }
}
