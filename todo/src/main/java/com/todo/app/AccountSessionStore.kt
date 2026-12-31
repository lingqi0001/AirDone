package com.todo.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class AccountSession(
    val userId: String,
    val email: String,
    val server: String,
    val token: String,
    /** Set when the account is scheduled for deletion (PocketBase date string); never persisted. */
    val deleteAfter: String? = null,
)

internal data class SignInDiagnostic(
    val stage: String,
    val summary: String,
    val details: String,
)

internal class SignInDiagnosticException(
    val code: String,
    val diagnostic: SignInDiagnostic,
    cause: Throwable? = null,
) : RuntimeException(code, cause)

/** Keep the authentication token encrypted with a key held by Android Keystore. */
internal object AccountSessionStore {
    private const val PREFS = "todo_account_session"
    private const val KEY_SESSION = "session"
    private const val KEY_HAS_SIGNED_IN = "has_signed_in"
    private const val KEY_ALIAS = "todo_pocketbase_session_v1"
    var current by mutableStateOf<AccountSession?>(null)
    private var initialized = false

    fun initialize(context: Context) {
        if (!initialized) { current = load(context); initialized = true }
    }

    fun hasSignedInBefore(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_HAS_SIGNED_IN, false) || load(context) != null
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }

    fun save(context: Context, session: AccountSession) {
        val plain = JSONObject()
            .put("userId", session.userId)
            .put("email", session.email)
            .put("server", session.server)
            .put("token", session.token)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(plain)
        val stored = Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
        check(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_SESSION, stored)
                .putBoolean(KEY_HAS_SIGNED_IN, true)
                .commit(),
        )
    }

    fun load(context: Context): AccountSession? = runCatching {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SESSION, null) ?: return null
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        require(bytes.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        }
        val json = JSONObject(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8))
        AccountSession(
            userId = json.optString("userId"),
            email = json.getString("email"),
            server = json.getString("server"),
            token = json.getString("token"),
        )
    }.getOrNull()

    /**
     * Forgets a session the server no longer accepts, without the sign-out side effects in [clear]:
     * the sync baseline and record id stay, so signing back in continues the same merge.
     */
    fun expire(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_SESSION).apply()
        current = null
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_SESSION).apply()
        CloudSyncManager.onSignedOut(context)
    }
}

/** The server rejected the stored session; only a fresh sign-in can recover. */
internal class SessionExpiredException(code: Int) : RuntimeException("Session expired (HTTP $code)")

internal object PocketBaseAccountApi {
    private fun validateServer(serverInput: String, allowHttp: Boolean): String {
        val server = serverInput.trim().trimEnd('/')
        val uri = try {
            URI(server)
        } catch (e: Exception) {
            throw SignInDiagnosticException(
                code = "invalid_server",
                diagnostic = SignInDiagnostic(
                    stage = SharedText.string(R.string.account_diag_stage_url_validation),
                    summary = "${e::class.java.simpleName}: ${e.message ?: SharedText.string(R.string.account_diag_malformed_url)}",
                    details = "input=$server\nallowHttp=$allowHttp\n${e.stackTraceToString()}",
                ),
                cause = e,
            )
        }
        val schemeOk = uri.scheme == "https" || (allowHttp && uri.scheme == "http")
        val validUrl = uri.host != null && uri.userInfo == null && uri.query == null &&
            uri.fragment == null && (uri.path.isNullOrEmpty() || uri.path == "/") && schemeOk
        if (!validUrl) {
            throw SignInDiagnosticException(
                code = "invalid_server",
                diagnostic = SignInDiagnostic(
                    stage = SharedText.string(R.string.account_diag_stage_url_validation),
                    summary = "scheme=${uri.scheme}, host=${uri.host}, allowHttp=$allowHttp",
                    details = "input=$server\nscheme=${uri.scheme}\nhost=${uri.host}\npath=${uri.path}\nallowHttp=$allowHttp",
                ),
            )
        }
        return server
    }

    private fun postJson(
        endpoint: String,
        body: JSONObject,
        allowHttp: Boolean,
    ): Pair<Int, String> = sendJson("POST", endpoint, body, null, allowHttp)

    private fun sendJson(
        method: String,
        endpoint: String,
        body: JSONObject,
        token: String?,
        allowHttp: Boolean,
    ): Pair<Int, String> {
        val conn = try {
            URL(endpoint).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw SignInDiagnosticException(
                code = "connection_error",
                diagnostic = SignInDiagnostic(
                    stage = SharedText.string(R.string.account_diag_stage_open_connection),
                    summary = "${e::class.java.simpleName}: ${e.message ?: SharedText.string(R.string.account_diag_open_connection_failed)}",
                    details = "endpoint=$endpoint\nallowHttp=$allowHttp\n${e.stackTraceToString()}",
                ),
                cause = e,
            )
        }
        try {
            conn.requestMethod = method
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            conn.instanceFollowRedirects = false
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = runCatching {
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull().orEmpty()
            return code to text
        } catch (e: SignInDiagnosticException) {
            throw e
        } catch (e: Exception) {
            throw SignInDiagnosticException(
                code = "connection_error",
                diagnostic = SignInDiagnostic(
                    stage = SharedText.string(R.string.account_diag_stage_network_request),
                    summary = "${e::class.java.simpleName}: ${e.message ?: SharedText.string(R.string.account_diag_request_failed)}",
                    details = "endpoint=$endpoint\nallowHttp=$allowHttp\n${e.stackTraceToString()}",
                ),
                cause = e,
            )
        } finally {
            conn.disconnect()
        }
    }

    fun signIn(serverInput: String, email: String, password: String, allowHttp: Boolean): AccountSession {
        val server = validateServer(serverInput, allowHttp)
        val endpoint = "$server/api/collections/users/auth-with-password"
        val (responseCode, text) = postJson(
            endpoint = endpoint,
            body = JSONObject().put("identity", email.trim()).put("password", password),
            allowHttp = allowHttp,
        )
        if (responseCode == 400 || responseCode == 401) {
            throw SignInDiagnosticException(
                code = "invalid_credentials",
                diagnostic = SignInDiagnostic(
                    stage = "HTTP $responseCode",
                    summary = "HTTP $responseCode from $endpoint",
                    details = "endpoint=$endpoint\nstatus=$responseCode\nbody=$text",
                ),
            )
        }
        if (responseCode !in 200..299) {
            throw SignInDiagnosticException(
                code = "server_error",
                diagnostic = SignInDiagnostic(
                    stage = "HTTP $responseCode",
                    summary = "HTTP $responseCode from $endpoint",
                    details = "endpoint=$endpoint\nstatus=$responseCode\nallowHttp=$allowHttp\nbody=$text",
                ),
            )
        }
        return try {
            val json = JSONObject(text)
            val token = json.getString("token")
            require(token.isNotBlank()) { "Blank auth token returned" }
            val record = json.getJSONObject("record")
            AccountSession(
                userId = record.optString("id"),
                email = record.optString("email").ifBlank { email.trim() },
                server = server,
                token = token,
                deleteAfter = record.optString("delete_after").takeIf { it.isNotBlank() },
            )
        } catch (e: Exception) {
            throw SignInDiagnosticException(
                code = "server_error",
                diagnostic = SignInDiagnostic(
                    stage = SharedText.string(R.string.account_diag_stage_parse_response),
                    summary = "${e::class.java.simpleName}: ${e.message ?: SharedText.string(R.string.account_diag_invalid_response)}",
                    details = "endpoint=$endpoint\nbody=$text\n${e.stackTraceToString()}",
                ),
                cause = e,
            )
        }
    }

    fun signUp(
        serverInput: String,
        email: String,
        password: String,
        passwordConfirm: String,
        allowHttp: Boolean,
    ): AccountSession {
        val server = validateServer(serverInput, allowHttp)
        val endpoint = "$server/api/collections/users/records"
        val (responseCode, text) = postJson(
            endpoint = endpoint,
            body = JSONObject()
                .put("email", email.trim())
                .put("password", password)
                .put("passwordConfirm", passwordConfirm),
            allowHttp = allowHttp,
        )
        if (responseCode !in 200..299) {
            throw SignInDiagnosticException(
                code = if (responseCode == 400) "register_rejected" else "server_error",
                diagnostic = SignInDiagnostic(
                    stage = "HTTP $responseCode",
                    summary = "HTTP $responseCode from $endpoint",
                    details = "endpoint=$endpoint\nstatus=$responseCode\nallowHttp=$allowHttp\nbody=$text",
                ),
            )
        }
        return signIn(server, email, password, allowHttp)
    }

    /**
     * Changes the password of the signed-in user. PocketBase invalidates every existing token of the
     * account when the password changes, so this signs in again and returns the new session.
     */
    fun changePassword(session: AccountSession, oldPassword: String, newPassword: String): AccountSession {
        val allowHttp = session.server.startsWith("http://")
        val fresh = try {
            refreshSession(session)
        } catch (e: SessionExpiredException) {
            throw SignInDiagnosticException(
                code = "session_expired",
                diagnostic = SignInDiagnostic(SharedText.string(R.string.account_diag_stage_token_refresh), SharedText.string(R.string.account_diag_session_expired), e.stackTraceToString()),
                cause = e,
            )
        } catch (e: Exception) {
            throw SignInDiagnosticException(
                code = "connection_error",
                diagnostic = SignInDiagnostic(
                    stage = SharedText.string(R.string.account_diag_stage_token_refresh),
                    summary = "${e::class.java.simpleName}: ${e.message ?: SharedText.string(R.string.account_diag_refresh_failed)}",
                    details = e.stackTraceToString(),
                ),
                cause = e,
            )
        }
        val endpoint = "${fresh.server}/api/collections/users/records/${fresh.userId}"
        val (responseCode, text) = sendJson(
            method = "PATCH",
            endpoint = endpoint,
            body = JSONObject()
                .put("oldPassword", oldPassword)
                .put("password", newPassword)
                .put("passwordConfirm", newPassword),
            token = fresh.token,
            allowHttp = allowHttp,
        )
        if (responseCode !in 200..299) {
            val code = when {
                responseCode == 400 && text.contains("oldPassword") -> "wrong_old_password"
                responseCode == 401 || responseCode == 403 -> "session_expired"
                else -> "server_error"
            }
            throw SignInDiagnosticException(
                code = code,
                diagnostic = SignInDiagnostic(
                    stage = "HTTP $responseCode",
                    summary = "HTTP $responseCode from $endpoint",
                    details = "endpoint=$endpoint\nstatus=$responseCode\nbody=$text",
                ),
            )
        }
        return signIn(fresh.server, fresh.email, newPassword, allowHttp)
    }

    /**
     * Schedules the signed-in account for deletion in 7 days (server checks [password]) and signs
     * out every device. Returns the PocketBase date string of the final deletion.
     */
    fun requestAccountDeletion(session: AccountSession, password: String): String {
        val fresh = refreshForAccountAction(session)
        val endpoint = "${fresh.server}/api/todo/account/delete"
        val (responseCode, text) = sendJson(
            method = "POST",
            endpoint = endpoint,
            body = JSONObject().put("password", password),
            token = fresh.token,
            allowHttp = fresh.server.startsWith("http://"),
        )
        if (responseCode !in 200..299) throw accountActionError(endpoint, responseCode, text)
        return runCatching { JSONObject(text).optString("delete_after") }.getOrNull().orEmpty()
    }

    /** Cancels a scheduled deletion for an account that has just signed in again. */
    fun restoreAccount(session: AccountSession) {
        val endpoint = "${session.server}/api/todo/account/restore"
        val (responseCode, text) = sendJson(
            method = "POST",
            endpoint = endpoint,
            body = JSONObject(),
            token = session.token,
            allowHttp = session.server.startsWith("http://"),
        )
        if (responseCode !in 200..299) throw accountActionError(endpoint, responseCode, text)
    }

    private fun refreshForAccountAction(session: AccountSession): AccountSession = try {
        refreshSession(session)
    } catch (e: SessionExpiredException) {
        throw SignInDiagnosticException(
            code = "session_expired",
            diagnostic = SignInDiagnostic(SharedText.string(R.string.account_diag_stage_token_refresh), SharedText.string(R.string.account_diag_session_expired), e.stackTraceToString()),
            cause = e,
        )
    } catch (e: Exception) {
        throw SignInDiagnosticException(
            code = "connection_error",
            diagnostic = SignInDiagnostic(
                stage = SharedText.string(R.string.account_diag_stage_token_refresh),
                summary = "${e::class.java.simpleName}: ${e.message ?: SharedText.string(R.string.account_diag_refresh_failed)}",
                details = e.stackTraceToString(),
            ),
            cause = e,
        )
    }

    private fun accountActionError(endpoint: String, responseCode: Int, text: String): SignInDiagnosticException {
        val code = when {
            responseCode == 400 && text.contains("wrong_password") -> "wrong_password"
            responseCode == 401 || responseCode == 403 -> "session_expired"
            else -> "server_error"
        }
        return SignInDiagnosticException(
            code = code,
            diagnostic = SignInDiagnostic(
                stage = "HTTP $responseCode",
                summary = "HTTP $responseCode from $endpoint",
                details = "endpoint=$endpoint\nstatus=$responseCode\nbody=$text",
            ),
        )
    }

    fun refreshSession(session: AccountSession): AccountSession {
        val endpoint = "${session.server}/api/collections/users/auth-refresh"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer ${session.token}")
        }
        try {
            val code = conn.responseCode
            if (code == 400 || code == 401 || code == 403 || code == 404) {
                // Token past its lifetime (PocketBase default: 7 days), revoked, or user removed.
                throw SessionExpiredException(code)
            }
            if (code !in 200..299) {
                error("Token refresh failed (HTTP $code)")
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(text)
            val token = json.getString("token")
            val record = json.getJSONObject("record")
            return AccountSession(
                userId = record.optString("id"),
                email = record.optString("email").ifBlank { session.email },
                server = session.server,
                token = token,
            )
        } finally {
            conn.disconnect()
        }
    }
}
