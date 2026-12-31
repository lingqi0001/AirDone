package com.todo.app

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID

internal enum class ShareAccessMode(val storageKey: String) {
    AnyoneWithLink("anyone_with_link"),
    PeopleYouChoose("people_you_choose"),
    ;

    companion object {
        fun fromKey(key: String?): ShareAccessMode =
            entries.firstOrNull { it.storageKey == key } ?: PeopleYouChoose
    }
}

internal data class ShareParticipant(
    val email: String,
    val role: String = "participant",
    val status: String = "invited",
)

internal data class SharedLinkItem(
    val id: String,
    val remoteId: String? = null,
    val token: String,
    val url: String,
    val used: Boolean = false,
    val usedByEmail: String? = null,
    val createdAtMillis: Long,
)

internal data class ListShareState(
    val listId: String,
    val remoteRecordId: String? = null,
    val isShared: Boolean = false,
    val ownerEmail: String = "",
    val ownerUserId: String = "",
    val isOwner: Boolean = true,
    val accessMode: ShareAccessMode = ShareAccessMode.PeopleYouChoose,
    val notifyAdding: Boolean = true,
    val notifyCompleting: Boolean = false,
    val participants: List<ShareParticipant> = emptyList(),
    val links: List<SharedLinkItem> = emptyList(),
    val lastLinkCreatedAtMillis: Long? = null,
)

internal class ShareApiException(
    val code: String,
    override val message: String,
) : RuntimeException(message)

/**
 * Persists per-list sharing metadata locally and syncs shared lists & links with PocketBase.
 */
internal object ShareListStore {
    private const val PREFS_NAME = "todo_shared_lists"
    private const val KEY_PAYLOAD = "shared_lists_payload"
    private var initialized = false

    val states = mutableStateMapOf<String, ListShareState>()

    fun initialize(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PAYLOAD, null)
        if (!raw.isNullOrBlank()) {
            runCatching {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val parsed = parseState(obj) ?: continue
                    states[parsed.listId] = parsed
                }
            }
        }
        initialized = true
    }

    /** Drops the in-memory copy and re-reads it, after a backup restore rewrote the preference file. */
    fun reload(context: Context) {
        initialized = false
        states.clear()
        initialize(context)
    }

    fun stateFor(context: Context, listId: String, account: AccountSession?): ListShareState {
        initialize(context)
        return states[listId] ?: ListShareState(
            listId = listId,
            ownerEmail = account?.email.orEmpty(),
            ownerUserId = account?.userId.orEmpty(),
            isOwner = true,
        )
    }

    fun saveState(context: Context, state: ListShareState) {
        initialize(context)
        states[state.listId] = state
        persist(context)
    }

    fun removeState(context: Context, listId: String) {
        initialize(context)
        states.remove(listId)
        persist(context)
    }

    private fun persist(context: Context) {
        val array = JSONArray()
        states.values.forEach { array.put(serializeState(it)) }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PAYLOAD, array.toString())
            .apply()
    }

    private fun parseState(obj: JSONObject): ListShareState? {
        val listId = obj.optString("listId").takeIf { it.isNotBlank() } ?: return null
        val participantsArr = obj.optJSONArray("participants")
        val participants = buildList {
            if (participantsArr != null) {
                for (i in 0 until participantsArr.length()) {
                    val p = participantsArr.optJSONObject(i) ?: continue
                    val email = p.optString("email").trim()
                    if (email.isNotEmpty()) {
                        add(
                            ShareParticipant(
                                email = email,
                                role = p.optString("role", "participant"),
                                status = p.optString("status", "invited"),
                            ),
                        )
                    }
                }
            }
        }
        val linksArr = obj.optJSONArray("links")
        val links = buildList {
            if (linksArr != null) {
                for (i in 0 until linksArr.length()) {
                    val l = linksArr.optJSONObject(i) ?: continue
                    val token = l.optString("token").trim()
                    if (token.isNotEmpty()) {
                        add(
                            SharedLinkItem(
                                id = l.optString("id").ifBlank { token },
                                remoteId = l.optString("remoteId").takeIf { it.isNotBlank() },
                                token = token,
                                url = l.optString("url"),
                                used = l.optBoolean("used", false),
                                usedByEmail = l.optString("usedByEmail").takeIf { it.isNotBlank() },
                                createdAtMillis = l.optLong("createdAtMillis", System.currentTimeMillis()),
                            ),
                        )
                    }
                }
            }
        }
        val lastAt = if (obj.has("lastLinkCreatedAtMillis") && !obj.isNull("lastLinkCreatedAtMillis")) {
            obj.optLong("lastLinkCreatedAtMillis", -1L).takeIf { it > 0L }
        } else {
            null
        }
        return ListShareState(
            listId = listId,
            remoteRecordId = obj.optString("remoteRecordId").takeIf { it.isNotBlank() },
            isShared = obj.optBoolean("isShared", false),
            ownerEmail = obj.optString("ownerEmail"),
            ownerUserId = obj.optString("ownerUserId"),
            isOwner = obj.optBoolean("isOwner", true),
            accessMode = ShareAccessMode.fromKey(obj.optString("accessMode")),
            notifyAdding = obj.optBoolean("notifyAdding", true),
            notifyCompleting = obj.optBoolean("notifyCompleting", false),
            participants = participants,
            links = links,
            lastLinkCreatedAtMillis = lastAt,
        )
    }

    private fun serializeState(state: ListShareState): JSONObject = JSONObject().apply {
        put("listId", state.listId)
        if (state.remoteRecordId != null) put("remoteRecordId", state.remoteRecordId)
        put("isShared", state.isShared)
        put("ownerEmail", state.ownerEmail)
        put("ownerUserId", state.ownerUserId)
        put("isOwner", state.isOwner)
        put("accessMode", state.accessMode.storageKey)
        put("notifyAdding", state.notifyAdding)
        put("notifyCompleting", state.notifyCompleting)
        put(
            "participants",
            JSONArray().apply {
                state.participants.forEach { p ->
                    put(
                        JSONObject().apply {
                            put("email", p.email)
                            put("role", p.role)
                            put("status", p.status)
                        },
                    )
                }
            },
        )
        put(
            "links",
            JSONArray().apply {
                state.links.forEach { l ->
                    put(
                        JSONObject().apply {
                            put("id", l.id)
                            if (l.remoteId != null) put("remoteId", l.remoteId)
                            put("token", l.token)
                            put("url", l.url)
                            put("used", l.used)
                            if (l.usedByEmail != null) put("usedByEmail", l.usedByEmail)
                            put("createdAtMillis", l.createdAtMillis)
                        },
                    )
                }
            },
        )
        if (state.lastLinkCreatedAtMillis != null) {
            put("lastLinkCreatedAtMillis", state.lastLinkCreatedAtMillis)
        }
    }
}

internal object PocketBaseShareApi {
    private const val SHARED_LISTS = "shared_lists"
    private const val SHARED_LINKS = "shared_links"

    fun buildShareUrl(server: String, token: String): String =
        "${server.trim().trimEnd('/')}/share/$token"

    fun extractTokenFromInput(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val shareMarker = "/share/"
        val idx = trimmed.indexOf(shareMarker)
        val candidate = if (idx >= 0) {
            trimmed.substring(idx + shareMarker.length)
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
        } else {
            trimmed
        }
        return candidate.takeIf { it.isNotBlank() && !it.contains(' ') }
    }

    private suspend fun withValidSession(
        context: Context,
        session: AccountSession,
        block: (AccountSession) -> Pair<Int, String>,
    ): Pair<AccountSession, Pair<Int, String>> {
        val current = if (session.userId.isBlank()) {
            PocketBaseAccountApi.refreshSession(session).also { refreshed ->
                AccountSessionStore.save(context, refreshed)
                withContext(Dispatchers.Main.immediate) { AccountSessionStore.current = refreshed }
            }
        } else {
            session
        }
        val result = block(current)
        if (result.first == 401) {
            val refreshed = PocketBaseAccountApi.refreshSession(current).also {
                AccountSessionStore.save(context, it)
                withContext(Dispatchers.Main.immediate) { AccountSessionStore.current = it }
            }
            return refreshed to block(refreshed)
        }
        return current to result
    }

    private fun request(
        method: String,
        endpoint: String,
        token: String,
        body: JSONObject? = null,
        shareToken: String? = null,
    ): Pair<Int, String> {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            // The server lets a caller see only the link / list this share token belongs to.
            shareToken?.let { setRequestProperty("X-Chrono-Share-Token", it) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = runCatching {
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull().orEmpty()
            return code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun buildRecordBody(
        session: AccountSession,
        list: UserList,
        state: ListShareState,
    ): JSONObject {
        val listPayload = writeUserLists(listOf(list)).getJSONObject(0)
        val participantsJson = JSONArray().apply {
            state.participants.forEach { p ->
                put(
                    JSONObject().apply {
                        put("email", p.email.trim().lowercase())
                        put("role", p.role)
                        put("status", p.status)
                    },
                )
            }
        }
        val emailsJson = JSONArray().apply {
            state.participants.map { it.email.trim().lowercase() }.distinct().forEach(::put)
        }
        return JSONObject().apply {
            put("list_id", list.id)
            put("owner", state.ownerUserId.ifBlank { session.userId })
            put("owner_email", state.ownerEmail.ifBlank { session.email }.trim().lowercase())
            put("title", list.name)
            put("color_argb", list.color.toArgb())
            put("icon", list.icon)
            put("list_type", list.listType.storageKey)
            put("access_mode", state.accessMode.storageKey)
            put("notify_adding", state.notifyAdding)
            put("notify_completing", state.notifyCompleting)
            put("participants", participantsJson)
            put("participant_emails", emailsJson)
            put("payload", listPayload)
            state.lastLinkCreatedAtMillis?.let {
                put("last_link_created_at", Instant.ofEpochMilli(it).toString())
            }
        }
    }

    suspend fun upsertSharedList(
        context: Context,
        rawSession: AccountSession,
        list: UserList,
        state: ListShareState,
    ): ListShareState = withContext(Dispatchers.IO) {
        var workingState = state.copy(
            isShared = true,
            ownerEmail = state.ownerEmail.ifBlank { rawSession.email },
            ownerUserId = state.ownerUserId.ifBlank { rawSession.userId },
        )
        val body = buildRecordBody(rawSession, list, workingState)
        val recordId = workingState.remoteRecordId ?: run {
            val filter = URLEncoder.encode(
                "(owner='${rawSession.userId}' && list_id='${list.id}')",
                "UTF-8",
            )
            val (_, lookup) = withValidSession(context, rawSession) { s ->
                request("GET", "${s.server}/api/collections/$SHARED_LISTS/records?perPage=1&filter=$filter", s.token)
            }
            if (lookup.first in 200..299) {
                JSONObject(lookup.second).optJSONArray("items")?.optJSONObject(0)?.optString("id")
                    ?.takeIf { it.isNotBlank() }
            } else null
        }

        val (activeSession, resp) = if (recordId != null) {
            withValidSession(context, rawSession) { s ->
                request("PATCH", "${s.server}/api/collections/$SHARED_LISTS/records/$recordId", s.token, body)
            }
        } else {
            withValidSession(context, rawSession) { s ->
                request("POST", "${s.server}/api/collections/$SHARED_LISTS/records", s.token, body)
            }
        }
        if (resp.first !in 200..299) {
            throw ShareApiException("sync_failed", "HTTP ${resp.first}: ${resp.second}")
        }
        val remoteId = JSONObject(resp.second).optString("id").ifBlank { recordId.orEmpty() }
        workingState = workingState.copy(
            remoteRecordId = remoteId.takeIf { it.isNotBlank() },
            ownerEmail = workingState.ownerEmail.ifBlank { activeSession.email },
            ownerUserId = workingState.ownerUserId.ifBlank { activeSession.userId },
        )
        ShareListStore.saveState(context, workingState)
        workingState
    }

    suspend fun createShareLink(
        context: Context,
        rawSession: AccountSession,
        list: UserList,
        state: ListShareState,
    ): Pair<ListShareState, SharedLinkItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val ensured = upsertSharedList(context, rawSession, list, state.copy(lastLinkCreatedAtMillis = now))
        val remoteListId = ensured.remoteRecordId
            ?: throw ShareApiException("missing_record", "Shared list record was not created.")
        val token = UUID.randomUUID().toString().replace("-", "").take(24)
        val linkBody = JSONObject().apply {
            put("shared_list", remoteListId)
            put("owner", ensured.ownerUserId.ifBlank { rawSession.userId })
            put("token", token)
            put("used", false)
            put("used_by_email", "")
        }
        val (activeSession, resp) = withValidSession(context, rawSession) { s ->
            request("POST", "${s.server}/api/collections/$SHARED_LINKS/records", s.token, linkBody)
        }
        if (resp.first !in 200..299) {
            throw ShareApiException("link_create_failed", "HTTP ${resp.first}: ${resp.second}")
        }
        val remoteLinkId = JSONObject(resp.second).optString("id").takeIf { it.isNotBlank() }
        val newLink = SharedLinkItem(
            id = remoteLinkId ?: token,
            remoteId = remoteLinkId,
            token = token,
            url = buildShareUrl(activeSession.server, token),
            used = false,
            createdAtMillis = now,
        )
        val updatedState = ensured.copy(
            links = ensured.links + newLink,
            lastLinkCreatedAtMillis = now,
        )
        ShareListStore.saveState(context, updatedState)
        updatedState to newLink
    }

    suspend fun removeUnusedLinks(
        context: Context,
        rawSession: AccountSession?,
        state: ListShareState,
    ): ListShareState = withContext(Dispatchers.IO) {
        val refreshed = if (rawSession != null && !state.remoteRecordId.isNullOrBlank()) {
            runCatching {
                refreshShareState(
                    context = context,
                    rawSession = rawSession,
                    listId = state.listId,
                    currentState = state,
                )
            }.getOrDefault(state)
        } else {
            state
        }
        val unusedWithRemote = refreshed.links.filter { !it.used && !it.remoteId.isNullOrBlank() }
        if (rawSession != null && unusedWithRemote.isNotEmpty()) {
            for (link in unusedWithRemote) {
                withValidSession(context, rawSession) { s ->
                    request("DELETE", "${s.server}/api/collections/$SHARED_LINKS/records/${link.remoteId}", s.token)
                }
            }
        }
        val remaining = refreshed.links.filter { it.used }
        val updated = refreshed.copy(
            links = remaining,
            lastLinkCreatedAtMillis = null,
        )
        ShareListStore.saveState(context, updated)
        updated
    }

    suspend fun refreshShareState(
        context: Context,
        rawSession: AccountSession,
        listId: String,
        currentState: ListShareState,
    ): ListShareState = withContext(Dispatchers.IO) {
        val recordId = currentState.remoteRecordId ?: run {
            val filter = URLEncoder.encode(
                "(owner='${rawSession.userId}' && list_id='$listId')",
                "UTF-8",
            )
            val (_, lookup) = withValidSession(context, rawSession) { s ->
                request("GET", "${s.server}/api/collections/$SHARED_LISTS/records?perPage=1&filter=$filter", s.token)
            }
            if (lookup.first in 200..299) {
                JSONObject(lookup.second).optJSONArray("items")?.optJSONObject(0)?.optString("id")
                    ?.takeIf { it.isNotBlank() }
            } else null
        } ?: return@withContext currentState

        val (activeSession, listResp) = withValidSession(context, rawSession) { s ->
            request("GET", "${s.server}/api/collections/$SHARED_LISTS/records/$recordId", s.token)
        }
        if (listResp.first !in 200..299) {
            if (listResp.first == 404) {
                ShareListStore.removeState(context, listId)
            }
            return@withContext currentState
        }
        val listRecord = JSONObject(listResp.second)
        val ownerId = listRecord.optString("owner")
        val ownerEmail = listRecord.optString("owner_email")
        val isOwner = ownerId == activeSession.userId

        val linksList = if (isOwner) {
            val linkFilter = URLEncoder.encode("(shared_list='$recordId')", "UTF-8")
            val (_, linksResp) = withValidSession(context, activeSession) { s ->
                request("GET", "${s.server}/api/collections/$SHARED_LINKS/records?perPage=100&filter=$linkFilter", s.token)
            }
            if (linksResp.first in 200..299) {
                val arr = JSONObject(linksResp.second).optJSONArray("items")
                buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val l = arr.optJSONObject(i) ?: continue
                            val tok = l.optString("token").trim()
                            if (tok.isNotEmpty()) {
                                val createdMs = runCatching {
                                    Instant.parse(l.optString("created").replace(" ", "T")).toEpochMilli()
                                }.getOrDefault(System.currentTimeMillis())
                                add(
                                    SharedLinkItem(
                                        id = l.optString("id").ifBlank { tok },
                                        remoteId = l.optString("id").takeIf { it.isNotBlank() },
                                        token = tok,
                                        url = buildShareUrl(activeSession.server, tok),
                                        used = l.optBoolean("used", false),
                                        usedByEmail = l.optString("used_by_email").takeIf { it.isNotBlank() },
                                        createdAtMillis = createdMs,
                                    ),
                                )
                            }
                        }
                    }
                }
            } else {
                currentState.links
            }
        } else {
            currentState.links
        }

        val lastUnusedAt = linksList.filter { !it.used }.maxOfOrNull { it.createdAtMillis }
            ?: runCatching {
                listRecord.optString("last_link_created_at").takeIf { it.isNotBlank() }?.let {
                    Instant.parse(it).toEpochMilli()
                }
            }.getOrNull()

        val refreshed = currentState.copy(
            remoteRecordId = recordId,
            isShared = true,
            ownerEmail = ownerEmail.ifBlank { currentState.ownerEmail },
            ownerUserId = ownerId.ifBlank { currentState.ownerUserId },
            isOwner = isOwner,
            accessMode = ShareAccessMode.fromKey(listRecord.optString("access_mode")),
            notifyAdding = listRecord.optBoolean("notify_adding", currentState.notifyAdding),
            notifyCompleting = listRecord.optBoolean("notify_completing", currentState.notifyCompleting),
            participants = parseParticipants(listRecord.optJSONArray("participants")),
            links = linksList,
            lastLinkCreatedAtMillis = if (linksList.any { !it.used }) lastUnusedAt else null,
        )
        ShareListStore.saveState(context, refreshed)
        refreshed
    }

    suspend fun pullSharedList(
        context: Context,
        rawSession: AccountSession,
        localListId: String,
        currentState: ListShareState,
    ): UserList? = withContext(Dispatchers.IO) {
        val recordId = currentState.remoteRecordId ?: return@withContext null
        val (_, resp) = withValidSession(context, rawSession) { s ->
            request("GET", "${s.server}/api/collections/$SHARED_LISTS/records/$recordId", s.token)
        }
        if (resp.first !in 200..299) return@withContext null
        val record = JSONObject(resp.second)
        val payloadObj = record.optJSONObject("payload") ?: return@withContext null
        parseUserListFromPayload(payloadObj, record).copy(id = localListId)
    }

    suspend fun stopSharing(
        context: Context,
        rawSession: AccountSession?,
        state: ListShareState,
    ) = withContext(Dispatchers.IO) {
        if (rawSession != null && !state.remoteRecordId.isNullOrBlank()) {
            if (state.isOwner) {
                withValidSession(context, rawSession) { s ->
                    request("DELETE", "${s.server}/api/collections/$SHARED_LISTS/records/${state.remoteRecordId}", s.token)
                }
            } else {
                val myEmail = rawSession.email.trim().lowercase()
                val remainingParticipants = state.participants.filterNot {
                    it.email.equals(myEmail, ignoreCase = true)
                }
                val emailsJson = JSONArray().apply {
                    remainingParticipants.map { it.email.trim().lowercase() }.distinct().forEach(::put)
                }
                val participantsJson = JSONArray().apply {
                    remainingParticipants.forEach { p ->
                        put(JSONObject().put("email", p.email).put("role", p.role).put("status", p.status))
                    }
                }
                val patch = JSONObject()
                    .put("participants", participantsJson)
                    .put("participant_emails", emailsJson)
                withValidSession(context, rawSession) { s ->
                    request("PATCH", "${s.server}/api/collections/$SHARED_LISTS/records/${state.remoteRecordId}", s.token, patch)
                }
            }
        }
        ShareListStore.removeState(context, state.listId)
    }

    fun pushListUpdateAsync(context: Context, list: UserList) {
        ShareListStore.initialize(context)
        val state = ShareListStore.states[list.id] ?: return
        if (!state.isShared) return
        AccountSessionStore.initialize(context)
        val session = AccountSessionStore.current ?: return
        BackupOperationScope.scope.launch {
            runCatching { upsertSharedList(context.applicationContext, session, list, state) }
        }
    }

    suspend fun joinByLinkOrToken(
        context: Context,
        rawSession: AccountSession,
        input: String,
    ): Pair<UserList, ListShareState> = withContext(Dispatchers.IO) {
        val token = extractTokenFromInput(input)
            ?: throw ShareApiException("invalid_link", "Invalid share link or token.")
        val filter = URLEncoder.encode("(token='$token')", "UTF-8")
        val (activeSession, resp) = withValidSession(context, rawSession) { s ->
            request(
                "GET",
                "${s.server}/api/collections/$SHARED_LINKS/records?perPage=1&filter=$filter&expand=shared_list",
                s.token,
                shareToken = token,
            )
        }
        if (resp.first !in 200..299) {
            throw ShareApiException("lookup_failed", "HTTP ${resp.first}: ${resp.second}")
        }
        val item = JSONObject(resp.second).optJSONArray("items")?.optJSONObject(0)
            ?: throw ShareApiException("not_found", "Share link not found or expired.")
        val linkId = item.optString("id")
        val listRecord = item.optJSONObject("expand")?.optJSONObject("shared_list")
            ?: throw ShareApiException("not_found", "Shared list not found.")

        val accessMode = ShareAccessMode.fromKey(listRecord.optString("access_mode"))
        val ownerEmail = listRecord.optString("owner_email").trim().lowercase()
        val ownerId = listRecord.optString("owner")
        val myEmail = activeSession.email.trim().lowercase()

        val existingParticipants = parseParticipants(listRecord.optJSONArray("participants"))
        val isInvited = existingParticipants.any { it.email.equals(myEmail, ignoreCase = true) }
        if (accessMode == ShareAccessMode.PeopleYouChoose && myEmail != ownerEmail && !isInvited) {
            throw ShareApiException("not_invited", "You are not on the invited list for this shared list.")
        }

        // Mark link as used
        if (linkId.isNotBlank()) {
            val linkPatch = JSONObject().put("used", true).put("used_by_email", myEmail)
            withValidSession(context, activeSession) { s ->
                request("PATCH", "${s.server}/api/collections/$SHARED_LINKS/records/$linkId", s.token, linkPatch, shareToken = token)
            }
        }

        val updatedParticipants = if (myEmail == ownerEmail) {
            existingParticipants
        } else if (isInvited) {
            existingParticipants.map {
                if (it.email.equals(myEmail, ignoreCase = true)) it.copy(status = "joined") else it
            }
        } else {
            existingParticipants + ShareParticipant(email = myEmail, role = "participant", status = "joined")
        }

        val remoteListId = listRecord.optString("id")
        if (remoteListId.isNotBlank()) {
            val emailsJson = JSONArray().apply {
                updatedParticipants.map { it.email.trim().lowercase() }.distinct().forEach(::put)
            }
            val participantsJson = JSONArray().apply {
                updatedParticipants.forEach { p ->
                    put(JSONObject().put("email", p.email).put("role", p.role).put("status", p.status))
                }
            }
            val listPatch = JSONObject()
                .put("participants", participantsJson)
                .put("participant_emails", emailsJson)
            withValidSession(context, activeSession) { s ->
                request("PATCH", "${s.server}/api/collections/$SHARED_LISTS/records/$remoteListId", s.token, listPatch, shareToken = token)
            }
        }

        val payloadObj = listRecord.optJSONObject("payload")
            ?: throw ShareApiException("invalid_payload", "Shared list payload is missing.")
        val rawParsedList = parseUserListFromPayload(payloadObj, listRecord)
        val localLists = UserListStore.load(context)
        val existingMapping = ShareListStore.states.values.firstOrNull {
            it.remoteRecordId == remoteListId
        }?.listId
        val collidesWithDifferentLocal = localLists.any { it.id == rawParsedList.id } &&
            ShareListStore.states[rawParsedList.id]?.remoteRecordId != remoteListId
        val finalLocalId = existingMapping ?: if (collidesWithDifferentLocal) {
            "shared_$remoteListId"
        } else {
            rawParsedList.id
        }
        val parsedList = rawParsedList.copy(id = finalLocalId)
        val shareState = ListShareState(
            listId = parsedList.id,
            remoteRecordId = remoteListId.takeIf { it.isNotBlank() },
            isShared = true,
            ownerEmail = ownerEmail,
            ownerUserId = ownerId,
            isOwner = ownerId == activeSession.userId,
            accessMode = accessMode,
            notifyAdding = listRecord.optBoolean("notify_adding", true),
            notifyCompleting = listRecord.optBoolean("notify_completing", false),
            participants = updatedParticipants,
            links = emptyList(),
            lastLinkCreatedAtMillis = null,
        )
        ShareListStore.saveState(context, shareState)
        parsedList to shareState
    }

    private fun parseParticipants(arr: JSONArray?): List<ShareParticipant> = buildList {
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val email = o.optString("email").trim()
                if (email.isNotEmpty()) {
                    add(
                        ShareParticipant(
                            email = email,
                            role = o.optString("role", "participant"),
                            status = o.optString("status", "invited"),
                        ),
                    )
                }
            }
        }
    }

    private fun parseUserListFromPayload(obj: JSONObject, record: JSONObject): UserList {
        val listId = obj.optString("id").ifBlank { record.optString("list_id") }
        val name = obj.optString("name").ifBlank { record.optString("title", "Shared List") }
        val colorArgb = if (obj.has("colorArgb")) obj.optInt("colorArgb") else record.optInt("color_argb", 0xFFFF9500.toInt())
        val icon = obj.optString("icon").ifBlank { record.optString("icon", STANDARD_LIST_ICON) }
        val reminders = readReminders(obj.optJSONArray("reminders")).distinctBy { it.id }
        return UserList(
            id = listId,
            name = name,
            color = Color(colorArgb),
            icon = icon,
            count = reminders.count { !it.completed },
            reminders = reminders,
            sections = readSections(obj.optJSONArray("sections")),
            columns = obj.optBoolean("columns"),
            showCompleted = obj.optBoolean("showCompleted"),
            othersCollapsed = obj.optBoolean("othersCollapsed"),
            sort = obj.optString("sort", "manual"),
            ascending = obj.optBoolean("ascending", true),
            isGroup = false,
            parentGroupId = null,
            templateId = obj.optString("templateId").takeIf { it.isNotBlank() },
            listType = UserListType.fromKey(obj.optString("listType").ifBlank { record.optString("list_type") }),
            smartFilters = null,
        )
    }
}
