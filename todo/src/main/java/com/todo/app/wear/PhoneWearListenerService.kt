package com.todo.app.wear

import android.os.Handler
import android.os.Looper
import com.chronotask.wear.model.*
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.todo.app.*
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask

class PhoneWearListenerService : WearableListenerService() {
    private companion object {
        val serial = Executors.newSingleThreadExecutor()
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == WearPaths.RECEIVED) WearPublisher.confirmed(applicationContext)
    }

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (path != WearPaths.REQUEST) return null
        val result = TaskCompletionSource<ByteArray>()
        serial.execute {
            try {
                result.setResult(handleRequest(request))
            } catch (error: Exception) {
                result.setException(error)
            }
        }
        return result.task
    }

    private fun handleRequest(request: ByteArray): ByteArray {
        val req = WearJson.decodeFromString(WatchListRequest.serializer(), request.decodeToString())
        val app = applicationContext
        WearPublisher.watchContact(app)
        val operation = req.operationID?.takeIf { it.length in 1..100 && it.none(Char::isWhitespace) }
        val accepted = if (req.action == WatchListAction.refresh ||
            (operation != null && UserListStore.hasWatchReceipt(app, operation))
        ) true else {
            val revision = UserListStore.changes.current()
            val stored = UserListStore.load(app)
            val apply = FutureTask {
                val live = DesktopReminderToggle.activeLists
                if (live == null) check(UserListStore.changes.isCurrent(revision)) { "Lists changed during watch edit" }
                val list = (live ?: stored).firstOrNull { it.id == req.listID } ?: return@FutureTask false
                val updated = applyWatchEdit(list, req) ?: return@FutureTask false
                if (updated !== list || operation != null) {
                    val lists = live ?: stored.toMutableList()
                    lists[lists.indexOfFirst { it.id == list.id }] = updated
                    UserListStore.save(app, lists, operation)
                    if (updated === list) return@FutureTask true
                    val row = requireNotNull(req.row)
                    val item = updated.reminders.first { it.id == (row.parentID ?: row.id) }
                    if (row.parentID == null) {
                        ReminderAlarmScheduler.scheduleReminder(app, item, list.id)
                    } else {
                        val sub = item.subtasks.first { it.id == row.id }
                        if (sub.completed) ReminderAlarmScheduler.cancelReminder(app, sub.id)
                        else sub.details?.let {
                            ReminderAlarmScheduler.scheduleReminder(app, it.copy(id = sub.id, title = sub.title), list.id)
                        }
                    }
                }
                true
            }
            Handler(Looper.getMainLooper()).post(apply)
            apply.get()
        }
        // UserListStore.load drains queued saves before publishing or accepting another edit.
        val version = WearPublisher.publishNow(app)
        if (accepted && operation != null && req.action != WatchListAction.refresh) {
            check(UserListStore.hasWatchReceipt(app, operation)) { "Watch edit not committed" }
        }
        return WearJson.encodeToString(WatchListReply.serializer(), WatchListReply(accepted, version)).encodeToByteArray()
    }
}
