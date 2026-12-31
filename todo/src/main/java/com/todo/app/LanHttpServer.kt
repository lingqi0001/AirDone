package com.todo.app

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight HTTP/1.1 server on port 8765 for direct browser-to-phone LAN sync.
 * Advertises `chrono-sync` via mDNS (`_http._tcp.`) and includes CORS + Chrome
 * Private Network Access headers so HTTPS/localhost web apps can pair and merge.
 */
internal object LanHttpServer {
    private const val DEFAULT_PORT = 8765
    private const val SERVICE_TYPE = "_http._tcp."
    private const val SERVICE_NAME = "chrono-sync"
    private const val MAX_BODY_BYTES = 16 * 1024 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()
    private val tokens = ConcurrentHashMap<String, Long>()
    /** Token -> stable key of the browser that paired, so each browser keeps its own merge baseline. */
    private val tokenClients = ConcurrentHashMap<String, String>()

    @Volatile private var running = false
    private var serverSocket: ServerSocket? = null
    private var nsdManager: NsdManager? = null
    private var regListener: NsdManager.RegistrationListener? = null

    var port by mutableIntStateOf(0)
        private set

    fun start(
        context: Context,
        syncWeb: suspend (clientKey: String, remote: TodoBackup) -> AppSnapshot,
        onConfirm: suspend (peerName: String, code: String) -> Boolean,
    ) {
        if (running) return
        running = true
        val app = context.applicationContext
        scope.launch {
            val server = runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(DEFAULT_PORT))
                }
            }.getOrElse {
                runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(0))
                    }
                }.getOrNull()
            } ?: run {
                running = false
                return@launch
            }
            if (!running) {
                runCatching { server.close() }
                return@launch
            }
            serverSocket = server
            port = server.localPort
            registerMdns(app, server.localPort)
            while (running) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                scope.launch {
                    handleClient(client, syncWeb, onConfirm)
                }
            }
        }
    }

    fun stop() {
        running = false
        port = 0
        tokens.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
        regListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        regListener = null
        nsdManager = null
    }

    private fun registerMdns(context: Context, localPort: Int) {
        runCatching {
            val manager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            val info = NsdServiceInfo().apply {
                serviceName = SERVICE_NAME
                serviceType = SERVICE_TYPE
                port = localPort
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            nsdManager = manager
            regListener = listener
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private suspend fun handleClient(
        socket: Socket,
        syncWeb: suspend (clientKey: String, remote: TodoBackup) -> AppSnapshot,
        onConfirm: suspend (String, String) -> Boolean,
    ) {
        socket.use { s ->
            s.soTimeout = 70_000
            val input = BufferedInputStream(s.getInputStream())
            val req = readRequest(input) ?: return
            if (req.method == "OPTIONS") {
                writeResponse(s, 204, "No Content", "")
                return
            }
            when (req.path) {
                "/ping" -> {
                    val deviceName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"
                    val json = JSONObject()
                        .put("ok", true)
                        .put("name", deviceName)
                        .put("version", 1)
                    writeJson(s, 200, "OK", json)
                }
                "/pair" -> {
                    if (req.method != "POST") {
                        writeJson(s, 405, "Method Not Allowed", JSONObject().put("ok", false))
                        return
                    }
                    val body = runCatching { JSONObject(req.body) }.getOrElse { JSONObject() }
                    val peerName = body.optString("deviceName").ifBlank { SharedText.string(R.string.lan_peer_web_browser) }
                    // The browser shows its own 6-digit code; the phone shows the same one to compare.
                    val code = body.optString("code").takeIf { c -> c.length == 6 && c.all { it.isDigit() } }
                        ?: (100000 + random.nextInt(900000)).toString()
                    val allowed = withTimeoutOrNull(60_000) { onConfirm(peerName, code) } == true
                    if (!allowed) {
                        writeJson(s, 403, "Forbidden", JSONObject().put("ok", false).put("error", "denied"))
                        return
                    }
                    val bytes = ByteArray(24).also { random.nextBytes(it) }
                    val token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
                    tokens[token] = System.currentTimeMillis() + 3600_000L
                    tokenClients[token] = webClientKey(body.optString("clientId"), peerName)
                    val deviceName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"
                    writeJson(
                        s, 200, "OK",
                        JSONObject().put("ok", true).put("token", token).put("deviceName", deviceName),
                    )
                }
                "/sync" -> {
                    if (req.method != "POST") {
                        writeJson(s, 405, "Method Not Allowed", JSONObject().put("ok", false))
                        return
                    }
                    val auth = req.headers["authorization"].orEmpty()
                    val token = auth.removePrefix("Bearer ").trim()
                    val exp = tokens[token]
                    if (token.isEmpty() || exp == null || exp < System.currentTimeMillis()) {
                        writeJson(s, 401, "Unauthorized", JSONObject().put("ok", false).put("error", "unauthorized"))
                        return
                    }
                    val remote = runCatching { BackupCodec.decode(req.body, expectMediaIncluded = false) }.getOrNull()
                    if (remote == null) {
                        writeJson(s, 400, "Bad Request", JSONObject().put("ok", false).put("error", "invalid_backup"))
                        return
                    }
                    val clientKey = tokenClients[token] ?: webClientKey("", "")
                    val merged = try {
                        syncWeb(clientKey, remote)
                    } catch (error: LanPeerException) {
                        // The phone was edited while merging: the browser retries.
                        writeJson(s, 409, "Conflict", JSONObject().put("ok", false).put("error", "changed"))
                        return
                    }
                    val encoded = BackupCodec.encode("chrono-lan", java.time.Instant.now(), merged, includeMedia = false)
                        .let { BackupCodec.retainingPeerSections(it, req.body) }
                    writeResponse(s, 200, "OK", encoded, "application/json; charset=utf-8")
                }
                else -> {
                    writeJson(s, 404, "Not Found", JSONObject().put("ok", false))
                }
            }
        }
    }

    private class HttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String,
    )

    private fun readRequest(input: BufferedInputStream): HttpRequest? {
        val headerBuf = ByteArrayOutputStream()
        var prev3 = 0; var prev2 = 0; var prev1 = 0
        while (headerBuf.size() < 32 * 1024) {
            val b = input.read()
            if (b < 0) return null
            headerBuf.write(b)
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) break
            prev3 = prev2; prev2 = prev1; prev1 = b
        }
        val rawHeaders = headerBuf.toString(StandardCharsets.UTF_8.name())
        val lines = rawHeaders.split("\r\n")
        val reqLine = lines.firstOrNull()?.split(" ") ?: return null
        if (reqLine.size < 2) return null
        val method = reqLine[0].uppercase()
        val path = reqLine[1].substringBefore('?')
        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val idx = line.indexOf(':')
            if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }
        val contentLen = (headers["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, MAX_BODY_BYTES)
        val bodyBytes = ByteArray(contentLen)
        var read = 0
        while (read < contentLen) {
            val n = input.read(bodyBytes, read, contentLen - read)
            if (n < 0) break
            read += n
        }
        return HttpRequest(method, path, headers, String(bodyBytes, 0, read, StandardCharsets.UTF_8))
    }

    private fun writeJson(socket: Socket, code: Int, reason: String, json: JSONObject) {
        writeResponse(socket, code, reason, json.toString(), "application/json; charset=utf-8")
    }

    private fun writeResponse(
        socket: Socket,
        code: Int,
        reason: String,
        body: String,
        contentType: String = "text/plain; charset=utf-8",
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Authorization\r\n")
            append("Access-Control-Allow-Private-Network: true\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.UTF_8)
        val out = socket.getOutputStream()
        out.write(header)
        if (bytes.isNotEmpty()) out.write(bytes)
        out.flush()
    }

    /** A browser's own id when it sends one (newer web app), else its name. */
    internal fun webClientKey(clientId: String, peerName: String): String =
        "web:" + clientId.trim().takeIf { it.isNotEmpty() && it.length <= 128 }
            ?.let { "id:$it" }
            ?: "name:${peerName.trim().ifEmpty { "browser" }}"
}
