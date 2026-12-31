package com.chronotask.wear.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

// Only the fields shown on the watch cross the Data Layer. No account credentials or attachments.
@Serializable
data class WatchListsSnapshot(val version: Long, val lists: List<WatchReminderList>)

@Serializable
data class WatchReminderList(
    val id: String, val name: String, val colorArgb: Int, val rows: List<WatchReminderRow>,
    val smart: Boolean = false,
)

@Serializable
data class WatchReminderRow(
    val id: String, val title: String, val completed: Boolean,
    val dueAt: Long? = null, val timed: Boolean = false, val flagged: Boolean = false,
    val parentID: String? = null, val sourceListID: String? = null,
)

@Serializable
enum class WatchListAction { refresh, add, toggle }

@Serializable
data class WatchListRequest(
    val action: WatchListAction,
    val listID: String? = null,
    val row: WatchReminderRow? = null,
    val operationID: String? = null,
    val phoneNode: String? = null,
)

@Serializable
data class WatchListReply(val accepted: Boolean, val version: Long? = null)

object WearPaths {
    const val SNAPSHOT = "/chrono/snapshot"
    const val RECEIVED = "/chrono/received"
    const val REQUEST = "/chrono/request"
    const val CAPABILITY_PHONE = "chrono_phone"
    const val CAPABILITY_WEAR = "chrono_wear"
    const val VERSION = "version"
    const val PAYLOAD = "reminders"
}

val WearJson = Json { ignoreUnknownKeys = true; explicitNulls = false }

fun WatchListsSnapshot.compress(): ByteArray = ByteArrayOutputStream().use { out ->
    GZIPOutputStream(out).bufferedWriter().use { it.write(WearJson.encodeToString(WatchListsSnapshot.serializer(), this)) }
    out.toByteArray()
}

fun decodeSnapshot(stream: java.io.InputStream): WatchListsSnapshot =
    GZIPInputStream(stream).bufferedReader().use {
        WearJson.decodeFromString(WatchListsSnapshot.serializer(), it.readText())
    }

/** Only an explicit matching acknowledgement may retire an edit. */
@Serializable
data class WatchOutbox(val pending: List<WatchListRequest> = emptyList()) {
    fun enqueue(request: WatchListRequest): WatchOutbox {
        require(request.action != WatchListAction.refresh && !request.operationID.isNullOrBlank())
        return if (pending.any { it.operationID == request.operationID }) this
        else copy(pending = pending + request)
    }

    fun remove(request: WatchListRequest): WatchOutbox =
        copy(pending = pending.filterNot { it.operationID == request.operationID })

    fun encode() = WearJson.encodeToString(serializer(), this)
    companion object {
        fun decode(raw: String?) = if (raw == null) WatchOutbox() else WearJson.decodeFromString(serializer(), raw)
    }
}
