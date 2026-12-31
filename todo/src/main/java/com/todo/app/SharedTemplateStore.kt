package com.todo.app

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

internal data class TemplateShareConfig(
    val includeDateAndTime: Boolean = true,
    val includeTags: Boolean = true,
    val includeLocations: Boolean = false,
)

internal data class TemplateShareState(
    val templateId: String,
    val remoteRecordId: String? = null,
    val token: String = "",
    val url: String = "",
    val isShared: Boolean = false,
    val ownerEmail: String = "",
    val ownerUserId: String = "",
    val config: TemplateShareConfig = TemplateShareConfig(),
    val lastSyncedDigest: String = "",
    val updatedAtMillis: Long = 0L,
)

internal object SharedTemplateStore {
    private const val PREFS_NAME = "todo_shared_templates"
    private const val KEY_PAYLOAD = "shared_templates_payload"
    private var initialized = false

    val states = mutableStateMapOf<String, TemplateShareState>()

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
                    states[parsed.templateId] = parsed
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

    fun stateFor(context: Context, templateId: String): TemplateShareState? {
        initialize(context)
        return states[templateId]
    }

    fun saveState(context: Context, state: TemplateShareState) {
        initialize(context)
        states[state.templateId] = state
        persist(context)
    }

    fun removeState(context: Context, templateId: String) {
        initialize(context)
        states.remove(templateId)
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

    private fun parseState(obj: JSONObject): TemplateShareState? {
        val templateId = obj.optString("templateId").takeIf { it.isNotBlank() } ?: return null
        val cfgObj = obj.optJSONObject("config")
        val config = TemplateShareConfig(
            includeDateAndTime = cfgObj?.optBoolean("includeDateAndTime", true) ?: true,
            includeTags = cfgObj?.optBoolean("includeTags", true) ?: true,
            includeLocations = cfgObj?.optBoolean("includeLocations", false) ?: false,
        )
        return TemplateShareState(
            templateId = templateId,
            remoteRecordId = obj.optString("remoteRecordId").takeIf { it.isNotBlank() },
            token = obj.optString("token"),
            url = obj.optString("url"),
            isShared = obj.optBoolean("isShared", false),
            ownerEmail = obj.optString("ownerEmail"),
            ownerUserId = obj.optString("ownerUserId"),
            config = config,
            lastSyncedDigest = obj.optString("lastSyncedDigest"),
            updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
        )
    }

    private fun serializeState(state: TemplateShareState): JSONObject = JSONObject().apply {
        put("templateId", state.templateId)
        if (state.remoteRecordId != null) put("remoteRecordId", state.remoteRecordId)
        put("token", state.token)
        put("url", state.url)
        put("isShared", state.isShared)
        put("ownerEmail", state.ownerEmail)
        put("ownerUserId", state.ownerUserId)
        put(
            "config",
            JSONObject().apply {
                put("includeDateAndTime", state.config.includeDateAndTime)
                put("includeTags", state.config.includeTags)
                put("includeLocations", state.config.includeLocations)
            },
        )
        put("lastSyncedDigest", state.lastSyncedDigest)
        put("updatedAtMillis", state.updatedAtMillis)
    }
}

internal fun sanitizeTemplateForSharing(
    template: ListTemplate,
    config: TemplateShareConfig,
): ListTemplate {
    fun cleanReminder(r: ListReminder): ListReminder = r.copy(
        imageUris = emptyList(),
        dueAt = if (config.includeDateAndTime) r.dueAt else null,
        dateEnabled = if (config.includeDateAndTime) r.dateEnabled else false,
        timeEnabled = if (config.includeDateAndTime) r.timeEnabled else false,
        urgent = if (config.includeDateAndTime) r.urgent else false,
        repeatRule = if (config.includeDateAndTime) r.repeatRule else null,
        earlyReminderMinutes = if (config.includeDateAndTime) r.earlyReminderMinutes else null,
        tags = if (config.includeTags) r.tags else emptyList(),
        locationEnabled = if (config.includeLocations) r.locationEnabled else false,
        locationPreset = if (config.includeLocations) r.locationPreset else ReminderLocationPreset.None,
        locationName = if (config.includeLocations) r.locationName else "",
        whenMessagingEnabled = if (config.includeLocations) r.whenMessagingEnabled else false,
        messagingContactName = if (config.includeLocations) r.messagingContactName else "",
        subtasks = r.subtasks.map { sub -> sub.copy(details = sub.details?.let(::cleanReminder)) },
    )
    return template.copy(
        reminders = template.reminders.map { cleanReminder(it) },
    )
}

internal object PocketBaseTemplateShareApi {
    private const val SHARED_TEMPLATES = "shared_templates"

    fun buildTemplateUrl(server: String, token: String): String =
        "${server.trim().trimEnd('/')}/template/$token"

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
    ): Pair<Int, String> {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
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

    suspend fun shareOrUpdateTemplate(
        context: Context,
        rawSession: AccountSession,
        template: ListTemplate,
        config: TemplateShareConfig,
        existingState: TemplateShareState? = SharedTemplateStore.stateFor(context, template.id),
    ): TemplateShareState = withContext(Dispatchers.IO) {
        val sanitized = sanitizeTemplateForSharing(template, config)
        val payloadObj = writeTemplates(listOf(sanitized)).getJSONObject(0)
        val token = existingState?.token?.takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString().replace("-", "").take(24)

        val body = JSONObject().apply {
            put("template_id", template.id)
            put("owner", rawSession.userId)
            put("owner_email", rawSession.email.trim().lowercase())
            put("title", template.name)
            put("color_argb", template.color.toArgb())
            put("icon", template.icon)
            put("token", token)
            put("include_date_time", config.includeDateAndTime)
            put("include_tags", config.includeTags)
            put("include_locations", config.includeLocations)
            put("payload", payloadObj)
        }

        val recordId = existingState?.remoteRecordId ?: run {
            val filter = URLEncoder.encode(
                "(owner='${rawSession.userId}' && template_id='${template.id}')",
                "UTF-8",
            )
            val (_, lookup) = withValidSession(context, rawSession) { s ->
                request("GET", "${s.server}/api/collections/$SHARED_TEMPLATES/records?perPage=1&filter=$filter", s.token)
            }
            if (lookup.first in 200..299) {
                JSONObject(lookup.second).optJSONArray("items")?.optJSONObject(0)?.optString("id")
                    ?.takeIf { it.isNotBlank() }
            } else null
        }

        val (activeSession, resp) = if (recordId != null) {
            withValidSession(context, rawSession) { s ->
                request("PATCH", "${s.server}/api/collections/$SHARED_TEMPLATES/records/$recordId", s.token, body)
            }
        } else {
            withValidSession(context, rawSession) { s ->
                request("POST", "${s.server}/api/collections/$SHARED_TEMPLATES/records", s.token, body)
            }
        }

        if (resp.first !in 200..299) {
            throw ShareApiException("template_share_failed", "HTTP ${resp.first}: ${resp.second}")
        }
        val respJson = JSONObject(resp.second)
        val finalRecordId = respJson.optString("id").ifBlank { recordId.orEmpty() }
        val finalToken = respJson.optString("token").ifBlank { token }
        val newState = TemplateShareState(
            templateId = template.id,
            remoteRecordId = finalRecordId.takeIf { it.isNotBlank() },
            token = finalToken,
            url = buildTemplateUrl(activeSession.server, finalToken),
            isShared = true,
            ownerEmail = activeSession.email,
            ownerUserId = activeSession.userId,
            config = config,
            lastSyncedDigest = BackupCodec.templateDigest(template),
            updatedAtMillis = System.currentTimeMillis(),
        )
        SharedTemplateStore.saveState(context, newState)
        newState
    }

    suspend fun stopSharing(
        context: Context,
        rawSession: AccountSession?,
        state: TemplateShareState,
    ) = withContext(Dispatchers.IO) {
        if (rawSession != null && !state.remoteRecordId.isNullOrBlank()) {
            withValidSession(context, rawSession) { s ->
                request("DELETE", "${s.server}/api/collections/$SHARED_TEMPLATES/records/${state.remoteRecordId}", s.token)
            }
        }
        SharedTemplateStore.removeState(context, state.templateId)
    }

    fun isTemplateLink(rawInput: String): Boolean =
        rawInput.trim().contains("/template/")

    suspend fun importTemplateByLinkOrToken(
        context: Context,
        rawSession: AccountSession?,
        input: String,
    ): ListTemplate = withContext(Dispatchers.IO) {
        val trimmed = input.trim()
        val marker = "/template/"
        val idx = trimmed.indexOf(marker)
        val parsedServer = if (idx > 0 && (trimmed.startsWith("http://") || trimmed.startsWith("https://"))) {
            trimmed.substring(0, idx).trimEnd('/')
        } else {
            rawSession?.server?.trimEnd('/')
        } ?: throw ShareApiException("invalid_link", "Please enter a full template link or sign in first.")

        val token = if (idx >= 0) {
            trimmed.substring(idx + marker.length)
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
        } else {
            trimmed
        }.takeIf { it.isNotBlank() && !it.contains(' ') }
            ?: throw ShareApiException("invalid_link", "Invalid template link or token.")

        val filter = URLEncoder.encode("(token='$token')", "UTF-8")
        val endpoint = "$parsedServer/api/collections/$SHARED_TEMPLATES/records?perPage=1&filter=$filter"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            rawSession?.token?.takeIf { it.isNotBlank() }?.let {
                setRequestProperty("Authorization", "Bearer $it")
            }
            setRequestProperty("X-Chrono-Share-Token", token)
        }
        val (code, text) = try {
            val c = conn.responseCode
            val stream = if (c in 200..299) conn.inputStream else conn.errorStream
            val body = runCatching { stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } }.getOrNull().orEmpty()
            c to body
        } finally {
            conn.disconnect()
        }
        if (code !in 200..299) {
            throw ShareApiException("lookup_failed", "HTTP $code: $text")
        }
        val item = JSONObject(text).optJSONArray("items")?.optJSONObject(0)
            ?: throw ShareApiException("not_found", "Shared template not found.")
        val payloadObj = item.optJSONObject("payload")
            ?: throw ShareApiException("invalid_payload", "Template payload is missing.")
        val existingIds = ListTemplateStore.load(context).map { it.id }.toSet()
        val rawId = payloadObj.optString("id").ifBlank { item.optString("template_id") }
        val finalId = if (rawId.isBlank() || rawId in existingIds) newContentId() else rawId
        val colorArgb = if (payloadObj.has("colorArgb")) {
            payloadObj.optInt("colorArgb")
        } else {
            item.optInt("color_argb", 0xFF0A84FF.toInt())
        }
        ListTemplate(
            id = finalId,
            name = payloadObj.optString("name").ifBlank { item.optString("title", "Shared Template") },
            color = Color(colorArgb),
            icon = payloadObj.optString("icon").ifBlank { item.optString("icon", STANDARD_LIST_ICON) },
            reminders = readReminders(payloadObj.optJSONArray("reminders")).distinctBy { it.id },
            sections = readSections(payloadObj.optJSONArray("sections")),
        )
    }
}
