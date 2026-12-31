package com.todo.app.wear

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import com.chronotask.wear.model.*
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.*
import com.todo.app.*
import com.todo.app.R
import java.util.concurrent.TimeUnit

internal object WearPublisher {
    private const val PREFS = "chrono.wear.bridge"
    private val worker by lazy { Handler(HandlerThread("wear-snapshot").apply { start() }.looper) }
    private val main = Handler(Looper.getMainLooper())
    private val token = Any()
    var syncRevision by mutableIntStateOf(0)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun lastWatchSyncAtMs(context: Context) = prefs(context).getLong("lastWatchSyncAtMs", 0).takeIf { it > 0 }
    fun lastPublishStatus(context: Context) = prefs(context).getString("status", null) ?: "idle"

    fun requestPublish(context: Context) {
        val app = context.applicationContext
        if (!prefs(app).getBoolean("paired", false)) return
        worker.removeCallbacksAndMessages(token)
        worker.postDelayed({ runCatching { publishNow(app) } }, token, 600)
    }

    @Synchronized
    fun publishNow(context: Context): Long {
        val store = prefs(context)
        val version = maxOf(store.getLong("version", 0) + 1, System.currentTimeMillis())
        val lists = UserListStore.load(context).filter { !it.isGroup && it.listType != UserListType.SmartList }
        val snapshot = watchSnapshot(version, lists, context.getString(R.string.smart_list_today))
        val req = PutDataMapRequest.create(WearPaths.SNAPSHOT).apply {
            dataMap.putLong(WearPaths.VERSION, version)
            dataMap.putAsset(WearPaths.PAYLOAD, Asset.createFromBytes(snapshot.compress()))
        }.asPutDataRequest().setUrgent()
        val result = runCatching {
            Tasks.await(Wearable.getDataClient(context).putDataItem(req), 10, TimeUnit.SECONDS)
        }
        val edit = store.edit().putString("status", if (result.isSuccess) "v$version" else "failed")
        if (result.isSuccess) edit.putLong("version", version)
        edit.apply()
        main.post { syncRevision++ }
        result.getOrThrow()
        return version
    }

    fun watchContact(context: Context) {
        prefs(context).edit().putBoolean("paired", true).apply()
    }

    fun confirmed(context: Context) {
        prefs(context).edit().putBoolean("paired", true)
            .putLong("lastWatchSyncAtMs", System.currentTimeMillis()).apply()
        main.post { syncRevision++ }
    }
}

internal fun watchSnapshot(version: Long, lists: List<UserList>, todayName: String): WatchListsSnapshot {
    val today = mutableListOf<WatchReminderRow>()
    val pages = lists.map { list ->
        val rows = buildList {
            for (r in list.reminders) {
                val row = WatchReminderRow(r.id, r.title, r.completed, r.dueAt, r.timeEnabled, r.flagged, sourceListID = list.id)
                add(row)
                if (smartListMatches("today", r)) today.add(row)
                for (sub in r.subtasks) add(WatchReminderRow(sub.id, sub.title, sub.completed,
                    sub.details?.dueAt, sub.details?.timeEnabled == true, parentID = r.id, sourceListID = list.id))
            }
        }
        WatchReminderList(list.id, list.name, list.color.toArgb(), rows)
    }
    return WatchListsSnapshot(version, listOf(WatchReminderList("smart:today", todayName,
        0xff0a84ff.toInt(), today.sortedBy { it.dueAt }, smart = true)) + pages)
}
