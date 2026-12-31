package com.todo.app

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal data class DesktopWidgetRequest(
    val kind: String,
    val selection: String?,
    val listId: String? = null,
    val legacyEarlyAlert: Boolean = false,
    val nonce: Long = System.nanoTime(),
)

internal fun desktopWidgetLocalizedContext(context: Context): Context =
    AppLanguageStore.createLocalizedContext(context, AppLanguageStore.resolveLocale(AppLanguageStore.load(context)))

abstract class BaseDesktopWidgetConfiguration : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(desktopWidgetLocalizedContext(newBase))
    }
}

internal object DesktopWidgetNavigation {
    var request by mutableStateOf<DesktopWidgetRequest?>(null)

    fun accept(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "chrono-widget") return
        val kind = uri.host ?: return
        request = DesktopWidgetRequest(
            kind, uri.getQueryParameter("item"), uri.getQueryParameter("list"),
            legacyEarlyAlert = uri.getBooleanQueryParameter("early", false),
        )
        intent.data = null
    }
}

internal fun reminderNotificationIntent(
    context: Context,
    reminderId: String,
    listId: String?,
    targetId: String? = null,
): Intent {
    val kind = "reminder"
    val itemId = targetId ?: reminderId
    val uri = Uri.Builder().scheme("chrono-widget").authority(kind)
        .appendQueryParameter("item", itemId)
        .apply {
            if (listId != null) appendQueryParameter("list", listId)
            if (targetId == null && reminderId.endsWith("_early")) {
                appendQueryParameter("early", "true")
            }
        }
        .build()
    return Intent(context, MainActivity::class.java).setData(uri)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}

internal fun desktopWidgetPendingIntent(context: Context, id: Int, kind: String, selection: String? = null): PendingIntent {
    val uri = Uri.Builder().scheme("chrono-widget").authority(kind)
        .appendQueryParameter("widget", id.toString())
        .apply {
            if (selection != null) appendQueryParameter("item", selection)
        }.build()
    val intent = Intent(context, MainActivity::class.java).setData(uri)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

internal fun desktopWidgetConfigurePendingIntent(
    context: Context,
    id: Int,
    configClass: Class<out Activity>,
): PendingIntent {
    val intent = Intent(context, configClass)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
        context,
        100_000 + id,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/**
 * Shared base for desktop widgets so Xiaomi's `miui.appwidget.action.APPWIDGET_UPDATE`
 * broadcast triggers the same update path as standard `APPWIDGET_UPDATE`.
 */
abstract class BaseDesktopWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE || intent.action == AppWidgetManager.ACTION_APPWIDGET_DELETED || intent.action == "miui.appwidget.action.APPWIDGET_UPDATE") DesktopWidgetRefresh.request(context)
        if (intent.action == "miui.appwidget.action.APPWIDGET_UPDATE") {
            val manager = AppWidgetManager.getInstance(context)
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                ?.takeIf { it.isNotEmpty() }
                ?: manager.getAppWidgetIds(ComponentName(context, this::class.java))
            if (ids.isNotEmpty()) {
                onUpdate(context, manager, ids)
            }
        }
    }
}
