package com.todo.app

import android.content.Context
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/*
 * Local network ("LAN") sync, in the spirit of LANDrop: devices on the same Wi-Fi find each other,
 * pair once by comparing a 6-digit code, and then exchange snapshots directly, encrypted, with no
 * server. The iOS app (ITD/TodoReminders/Features/Data/LanSyncService.swift) speaks the same
 * protocol; keep both sides in step.
 *
 * Protocol "chrono-lan" v1
 * - Discovery: DNS-SD service "_chronosync._tcp", TXT id=<device id> v=1 dt=phone|tablet|computer,
 *   instance name = device name. A missing dt reads as phone.
 *   TCP port 47321 when free, otherwise any port (advertised). Manual "IP[:port]" also works.
 * - Framing: 4-byte big-endian length + payload, at most 16 MiB.
 * - Handshake (plaintext JSON frames): client sends, then server answers,
 *   {"t":"hello","v":1,"id","name","pk":<base64 X.509 SubjectPublicKeyInfo, P-256>,"nonce":<base64 16 bytes>}.
 *   A busy server answers {"t":"error","message":"busy"} instead.
 *   transcript = SHA-256(clientHelloBytes || serverHelloBytes); shared = ECDH x-coordinate (32 bytes).
 *   HKDF-SHA256(ikm = shared, salt = transcript, info = label):
 *   "chrono-lan/c2s" 32 B, "chrono-lan/s2c" 32 B, "chrono-lan/sas" 4 B, "chrono-lan/pair" 32 B.
 * - Every later frame: AES-256-GCM, nonce = 4 zero bytes + 8-byte big-endian counter per direction
 *   from 0, payload = ciphertext || 16-byte tag. Messages are JSON objects with a "t" field.
 * - Trust: each side sends {"t":"auth","mac"?} (client first). mac = HMAC-SHA256(pairKey,
 *   transcript || "client"|"server") of the sender's role, present only if it holds a pair key for
 *   the peer. A side trusts the session only if it holds a key and the peer's mac verifies; this is
 *   symmetric, so both sides agree. Untrusted sessions show the code (SAS: u32 BE % 1e6, "123 456")
 *   on both screens; both send {"t":"confirm","ok":bool}. After a confirmed SAS both store pairKey.
 * - Sync: client {"t":"snapshot","data":<todo-backup JSON, no media>} -> server {"t":"snapshot"} ->
 *   client merges (base = last LAN baseline for that peer, client wins conflicts), applies, sends
 *   {"t":"merged","data"} -> server merges that onto any edits made meanwhile, applies, {"t":"done"}.
 *   Both keep the merged snapshot as the baseline for the next sync with that peer.
 *   {"t":"error","message"} may be sent at any point and ends the session.
 */

internal data class LanPeer(
    val key: String,
    val name: String,
    val deviceId: String,
    val host: String,
    val port: Int,
    /** "phone", "tablet" or "computer", from the TXT record. */
    val kind: String = "phone",
)

internal class LanConfirmRequest(
    val peerName: String,
    val code: String,
    val answer: CompletableDeferred<Boolean>,
)

internal object LanSyncManager {
    private const val SERVICE_TYPE = "_chronosync._tcp."
    private const val DEFAULT_PORT = 47321
    private const val WEB_PREFS = "lan_sync_web"
    private const val WEB_MODE_KEY = "mode"
    val BLE_PERMISSIONS: Array<String> =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            arrayOf(android.Manifest.permission.BLUETOOTH_ADVERTISE, android.Manifest.permission.BLUETOOTH_CONNECT)
        } else emptyArray()
    private const val PAIR_PREFS = "lan_sync_pairs"
    private const val BASELINE_DIR = "lan_sync"
    private const val IO_TIMEOUT_MS = 60_000
    private const val CONFIRM_TIMEOUT_MS = 120_000L

    var running by mutableStateOf(false)
        private set
    var peers by mutableStateOf<List<LanPeer>>(emptyList())
        private set
    var localAddress by mutableStateOf<String?>(null)
        private set
    var listeningPort by mutableIntStateOf(DEFAULT_PORT)
        private set
    var busy by mutableStateOf(false)
        private set
    var statusText by mutableStateOf<String?>(null)
        private set
    var statusIsError by mutableStateOf(false)
        private set
    var confirmRequest by mutableStateOf<LanConfirmRequest?>(null)
        private set
    /** Bumped when pair keys change so rows re-read their paired state. */
    var pairRevision by mutableIntStateOf(0)
        private set
    var permissionDenied by mutableStateOf(false)
        private set
    /** Which channel the browser uses to reach this phone. Only that server runs. */
    var webMode by mutableStateOf(WebSyncMode.Wifi)
        private set
    var bleActive by mutableStateOf(false)
        private set

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var appContext: Context? = null
    private var snapshotProvider: (suspend () -> AppSnapshot)? = null
    private var onApplied: ((AppSnapshot) -> Unit)? = null
    private var serverSocket: ServerSocket? = null
    private var nsd: NsdManager? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private var registeredName: String? = null
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private var resolveToken = 0

    @Volatile
    private var sessionActive = false
    private const val HELLO_TIMEOUT_MS = 15_000
    private var activeSocket: Socket? = null
    private var cancelledByUser = false

    fun cancelSession() {
        if (!busy) return
        cancelledByUser = true
        confirmRequest?.answer?.complete(false)
        val socket = activeSocket
        scope.launch(Dispatchers.IO) { runCatching { socket?.close() } }
    }

    private fun finishSession() {
        if (cancelledByUser) {
            statusText = null
            statusIsError = false
        }
        cancelledByUser = false
        activeSocket = null
        busy = false
        sessionActive = false
    }

    // ---- Auto sync and paired-device records -------------------------------------------------
    private const val AUTO_PREFS = "lan_sync_auto"
    /** Bumped when auto-sync settings change so the UI re-reads them. */
    var autoRevision by mutableIntStateOf(0)
        private set
    private val pendingPeers = mutableSetOf<String>()
    private var ignoreNextChange = false
    private var autoJob: kotlinx.coroutines.Job? = null

    private fun autoPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(AUTO_PREFS, Context.MODE_PRIVATE)

    fun discoverable(context: Context): Boolean = autoPrefs(context).getBoolean("discoverable", true)
    fun setDiscoverable(context: Context, value: Boolean) {
        autoPrefs(context).edit().putBoolean("discoverable", value).apply(); autoRevision++
    }
    fun syncImages(context: Context): Boolean = autoPrefs(context).getBoolean("images", true)
    fun setSyncImages(context: Context, value: Boolean) {
        autoPrefs(context).edit().putBoolean("images", value).apply(); autoRevision++
    }
    fun disabledCategories(context: Context): Set<SyncContentCategory> {
        val raw = autoPrefs(context).getStringSet("disabled_categories", emptySet()).orEmpty()
        return buildSet {
            raw.mapNotNullTo(this) { SyncContentCategory.fromId(it) }
            remove(SyncContentCategory.Media)
            if (!syncImages(context)) add(SyncContentCategory.Media)
        }
    }
    fun isCategoryOn(context: Context, category: SyncContentCategory): Boolean =
        category !in disabledCategories(context)
    fun enabledCategoryCount(context: Context): Int =
        SyncContentCategory.entries.size - disabledCategories(context).size
    fun setCategoryOn(context: Context, category: SyncContentCategory, on: Boolean) {
        if (category == SyncContentCategory.Media) {
            setSyncImages(context, on)
            return
        }
        val current = autoPrefs(context).getStringSet("disabled_categories", emptySet()).orEmpty()
            .filter { it != SyncContentCategory.Media.id }
            .toMutableSet()
        if (on) current.remove(category.id) else current.add(category.id)
        autoPrefs(context).edit().putStringSet("disabled_categories", current).apply()
        autoRevision++
    }
    fun autoSyncEnabled(context: Context): Boolean = autoPrefs(context).getBoolean("auto", false)
    fun setAutoSyncEnabled(context: Context, value: Boolean) {
        autoPrefs(context).edit().putBoolean("auto", value).apply(); autoRevision++
    }
    fun autoPeers(context: Context): Set<String> = autoPrefs(context).getStringSet("peers", emptySet()).orEmpty()
    fun setAutoPeers(context: Context, ids: Set<String>) {
        autoPrefs(context).edit().putStringSet("peers", ids.toSet()).apply(); autoRevision++
    }
    fun lastSyncAt(context: Context, deviceId: String): Long? =
        autoPrefs(context).getLong("time_$deviceId", 0L).takeIf { it > 0 }
    fun peerName(context: Context, deviceId: String): String? = autoPrefs(context).getString("name_$deviceId", null)
    fun peerKind(context: Context, deviceId: String): String = autoPrefs(context).getString("kind_$deviceId", null) ?: "phone"

    /** Every device paired before, nearby or not, as (id, name). */
    fun pairedDevices(context: Context): List<Pair<String, String>> =
        pairPrefs(context).all.keys.filter { it.startsWith("key_") }.map { it.removePrefix("key_") }
            .map { id -> id to (peerName(context, id) ?: peers.firstOrNull { it.deviceId == id }?.name ?: id.take(8)) }
            .sortedBy { it.second.lowercase() }

    fun forget(context: Context, deviceId: String) {
        pairPrefs(context).edit().remove(pairKeyName(deviceId)).apply()
        runCatching { baselineFile(context, deviceId).delete() }
        LanMedia.forgetBaseline(context, deviceId)
        setAutoPeers(context, autoPeers(context) - deviceId)
        pairRevision++
    }

    /** Called after local data changes. Chosen devices that are away get it when they show up. */
    fun noteLocalChange(context: Context) {
        if (ignoreNextChange) { ignoreNextChange = false; return }
        val app = context.applicationContext
        if (!autoSyncEnabled(app)) return
        pendingPeers += autoPeers(app)
        scheduleAuto(3_000)
    }

    private fun scheduleAuto(delayMs: Long) {
        val app = appContext ?: return
        autoJob?.cancel()
        autoJob = scope.launch {
            kotlinx.coroutines.delay(delayMs)
            while (sessionActive) kotlinx.coroutines.delay(1_000)
            if (!autoSyncEnabled(app)) return@launch
            val due = peers.filter { it.deviceId in pendingPeers && isPaired(app, it.deviceId) }
            due.firstOrNull()?.let { connect(it.host, it.port, it.name) }
            // One session at a time: come back for the rest.
            if (due.size > 1) scheduleAuto(1_500)
        }
    }

    /** Syncs every nearby paired device in turn. */
    fun syncAll(context: Context) {
        val app = context.applicationContext
        pendingPeers += peers.filter { isPaired(app, it.deviceId) }.map { it.deviceId }
        if (pendingPeers.isNotEmpty()) scheduleAuto(0)
    }

    fun start(
        context: Context,
        provider: suspend () -> AppSnapshot,
        applied: (AppSnapshot) -> Unit,
        permissionGranted: Boolean,
    ) {
        val app = context.applicationContext
        appContext = app
        SyncConflictStore.init(app)
        snapshotProvider = provider
        onApplied = applied
        val denied = !permissionGranted
        if (running && permissionDenied != denied) stop()
        permissionDenied = denied
        if (running) return
        running = true
        if (!busy) {
            statusText = null
            statusIsError = false
        }
        localAddress = localIpv4(app)
        webMode = readWebMode(app)
        applyWebMode(app)
        // Without local-network access Android 17 can launch a system picker for each
        // discovery attempt. Resuming from that picker would start discovery again.
        if (denied) return
        scope.launch {
            val server = withContext(Dispatchers.IO) { openServer() }
            if (server == null) {
                showError(app.getString(R.string.lan_error_listen))
                return@launch
            }
            if (!running || permissionDenied) {
                runCatching { server.close() }
                return@launch
            }
            serverSocket = server
            listeningPort = server.localPort
            acceptLoop(server)
            registerAndDiscover(app, server.localPort)
        }
    }

    fun setWebMode(context: Context, mode: WebSyncMode) {
        val app = context.applicationContext
        app.getSharedPreferences(WEB_PREFS, Context.MODE_PRIVATE).edit().putString(WEB_MODE_KEY, mode.name).apply()
        webMode = mode
        if (running) applyWebMode(app)
    }

    internal fun hasLocalNetworkPermission(context: Context): Boolean {
        val perm = "android.permission.ACCESS_LOCAL_NETWORK"
        val declared = runCatching { context.packageManager.getPermissionInfo(perm, 0) }.isSuccess
        if (!declared) return true
        return androidx.core.content.ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    /** Re-reads Wi-Fi address and local-network permission, then restarts the selected channel. */
    fun refreshWebChannel(context: Context) {
        val app = context.applicationContext
        val granted = hasLocalNetworkPermission(app)
        permissionDenied = !granted
        localAddress = localIpv4(app)
        if (running) applyWebMode(app)
    }

    fun bluetoothIssue(context: Context): BleIssue? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        val adapter = manager?.adapter ?: return BleIssue.Unsupported
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) return BleIssue.Unsupported
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
            BLE_PERMISSIONS.any {
                androidx.core.content.ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
        ) return BleIssue.Permission
        return if (adapter.isEnabled) null else BleIssue.Off
    }

    internal fun readWebMode(context: Context): WebSyncMode =
        context.getSharedPreferences(WEB_PREFS, Context.MODE_PRIVATE).getString(WEB_MODE_KEY, null)
            ?.let { name -> WebSyncMode.entries.firstOrNull { it.name == name } } ?: WebSyncMode.Wifi

    private fun applyWebMode(app: Context) {
        if (snapshotProvider == null || onApplied == null) return
        when (webMode) {
            WebSyncMode.Wifi -> {
                BleSyncServer.stop()
                bleActive = false
                if (permissionDenied) return
                LanHttpServer.start(
                    context = app,
                    syncWeb = { key, remote -> syncWebClient(app, key, remote) },
                    onConfirm = { peerName, code -> requestWebConfirm(app, peerName, code) },
                )
            }
            WebSyncMode.Bluetooth -> {
                LanHttpServer.stop()
                startBleIfPermitted(app)
            }
        }
    }

    private fun startBleIfPermitted(context: Context) {
        val app = context.applicationContext
        if (snapshotProvider == null || onApplied == null) return
        if (webMode != WebSyncMode.Bluetooth) return
        val canBle = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                app,
                android.Manifest.permission.BLUETOOTH_ADVERTISE,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED &&
                androidx.core.content.ContextCompat.checkSelfPermission(
                    app,
                    android.Manifest.permission.BLUETOOTH_CONNECT,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (canBle) {
            bleActive = BleSyncServer.start(
                context = app,
                deviceName = android.os.Build.MODEL ?: "Reminders on Android",
                syncWeb = { key, remote -> syncWebClient(app, key, remote) },
                onConfirm = { peerName, code -> requestWebConfirm(app, peerName, code) },
            )
        }
    }

    private val webSyncMutex = kotlinx.coroutines.sync.Mutex()

    /**
     * Merges a snapshot sent by a paired browser (Wi-Fi or Bluetooth) the way device sync does:
     * three-way against this browser's own baseline so deletions carry over, committed to disk
     * before the in-memory state changes. Throws [LanPeerException] when the phone was edited
     * during the merge; the browser then tries again.
     */
    private suspend fun syncWebClient(app: Context, clientKey: String, remote: TodoBackup): AppSnapshot =
        webSyncMutex.withLock {
            val provider = snapshotProvider ?: throw IllegalStateException("No snapshot provider")
            val local = withContext(Dispatchers.Main.immediate) { provider() }
            val target = CloudSyncManager.mergeWithPeer(
                context = app,
                base = readBaseline(app, clientKey),
                local = local,
                remote = remote,
                remoteIsNewer = false,
            )
            applyIfNeeded(app, provider, local, target)
            writeBaseline(app, clientKey, BackupCodec.encode("chrono-web", Instant.now(), target, includeMedia = false))
            target
        }

    private suspend fun requestWebConfirm(app: Context, peerName: String, code: String): Boolean {
        val answer = CompletableDeferred<Boolean>()
        withContext(Dispatchers.Main) {
            confirmRequest?.answer?.complete(false)
            confirmRequest = LanConfirmRequest(peerName, code, answer)
            statusText = app.getString(R.string.lan_status_confirm)
        }
        return try {
            answer.await()
        } finally {
            withContext(Dispatchers.Main) {
                confirmRequest = null
                if (!busy) statusText = null
            }
        }
    }

    fun stop() {
        if (!running) return
        running = false
        LanHttpServer.stop()
        BleSyncServer.stop()
        bleActive = false
        val manager = nsd
        registration?.let { runCatching { manager?.unregisterService(it) } }
        discovery?.let { runCatching { manager?.stopServiceDiscovery(it) } }
        registration = null
        discovery = null
        nsd = null
        registeredName = null
        resolveQueue.clear()
        resolving = false
        resolveToken++
        runCatching { serverSocket?.close() }
        serverSocket = null
        peers = emptyList()
        confirmRequest?.answer?.complete(false)
        if (!busy) {
            statusText = null
            statusIsError = false
        }
    }

    fun answerConfirm(ok: Boolean) {
        confirmRequest?.answer?.complete(ok)
    }

    fun isPaired(context: Context, deviceId: String): Boolean =
        pairPrefs(context).contains(pairKeyName(deviceId))

    fun forgetPairs(context: Context) {
        pairPrefs(context).edit().clear().apply()
        runCatching { File(context.applicationContext.filesDir, BASELINE_DIR).deleteRecursively() }
        pairRevision++
    }

    fun syncWith(peer: LanPeer) = connect(peer.host, peer.port, peer.name)

    /** Accepts "192.168.1.5" or "192.168.1.5:47321". */
    fun syncWithAddress(context: Context, input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val colon = text.lastIndexOf(':')
        val (host, port) = if (colon > 0 && text.indexOf(':') == colon) {
            text.substring(0, colon) to (text.substring(colon + 1).toIntOrNull() ?: DEFAULT_PORT)
        } else {
            text to DEFAULT_PORT
        }
        if (host.isBlank() || port !in 1..65535) {
            showError(context.getString(R.string.lan_error_connect, text))
            return
        }
        connect(host, port, host)
    }

    private fun connect(host: String, port: Int, label: String, attempt: Int = 0) {
        val app = appContext ?: return
        if (sessionActive) return
        sessionActive = true
        scope.launch {
            busy = true
            statusIsError = false
            statusText = app.getString(R.string.lan_status_connecting, label)
            val socket = Socket()
            activeSocket = socket
            try {
                withContext(Dispatchers.IO) {
                    socket.connect(InetSocketAddress(host, port), 12_000)
                }
            } catch (error: Exception) {
                runCatching { socket.close() }
                showError(app.getString(if (error is java.net.SocketTimeoutException) R.string.lan_timeout_peer else R.string.lan_error_connect, label))
                finishSession()
                return@launch
            }
            val retryBusy = runSessionUi(app, socket, isClient = true, label = label) == "busy" && attempt == 0
            if (retryBusy && running) {
                kotlinx.coroutines.delay(kotlin.random.Random.nextLong(650L, 1_350L))
                if (running && !sessionActive) connect(host, port, label, attempt = 1)
            }
        }
    }

    private fun acceptLoop(server: ServerSocket) {
        scope.launch(Dispatchers.IO) {
            while (isActive && !server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: IOException) {
                    break
                }
                if (sessionActive) {
                    runCatching {
                        socket.soTimeout = 5_000
                        LanChannel(socket).use {
                            it.writeFrame(
                                JSONObject().put("t", "error").put("message", "busy").toString()
                                    .toByteArray(Charsets.UTF_8),
                            )
                        }
                    }
                    continue
                }
                sessionActive = true
                val app = appContext ?: run {
                    runCatching { socket.close() }
                    sessionActive = false
                    continue
                }
                withContext(Dispatchers.Main.immediate) {
                    scope.launch {
                        busy = true
                        statusIsError = false
                        statusText = app.getString(R.string.lan_status_incoming)
                        runSessionUi(app, socket, isClient = false)
                    }
                }
            }
        }
    }

    private suspend fun runSessionUi(app: Context, socket: Socket, isClient: Boolean, label: String? = null): String? {
        activeSocket = socket
        val channel = LanChannel(socket)
        var peerErrorCode: String? = null
        try {
            val peerName = withContext(Dispatchers.IO) {
                try {
                    runSession(app, channel, isClient, socket.inetAddress?.hostAddress)
                } catch (error: Exception) {
                    // Let the other device stop waiting instead of timing out.
                    if (error !is LanPeerException && error !is LanCancelledException) {
                        channel.sendError(error.message ?: error::class.java.simpleName)
                    }
                    throw error
                }
            }
            statusIsError = false
            statusText = app.getString(
                R.string.lan_status_done,
                peerName,
                LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
            )
        } catch (_: LanCancelledException) {
            showError(app.getString(R.string.lan_status_cancelled))
        } catch (_: LanIncompatibleException) {
            showError(app.getString(R.string.lan_error_version))
        } catch (error: LanPeerException) {
            peerErrorCode = error.message
            val message = when (error.message) {
                "busy" -> app.getString(R.string.lan_error_busy)
                "declined" -> app.getString(R.string.lan_error_declined)
                else -> app.getString(R.string.lan_error_failed, error.message.orEmpty())
            }
            showError(message)
        } catch (_: java.io.EOFException) {
            showError(app.getString(R.string.lan_error_disconnected))
        } catch (_: java.net.SocketException) {
            showError(app.getString(R.string.lan_error_disconnected))
        } catch (_: java.net.SocketTimeoutException) {
            showError(if (label != null && runCatching { channel.timeoutMillis }.getOrNull() == HELLO_TIMEOUT_MS) app.getString(R.string.lan_timeout_peer, label)
                else app.getString(R.string.lan_error_disconnected))
        } catch (error: Exception) {
            val detail = error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName
            showError(app.getString(R.string.lan_error_failed, detail))
        } finally {
            confirmRequest?.answer?.complete(false)
            confirmRequest = null
            withContext(NonCancellable + Dispatchers.IO) { channel.close() }
            if (cancelledByUser) peerErrorCode = null
            finishSession()
            pairRevision++
        }
        return peerErrorCode
    }

    /** Runs on Dispatchers.IO. Returns the peer's display name. */
    private suspend fun runSession(app: Context, channel: LanChannel, isClient: Boolean, remoteHost: String?): String {
        channel.timeoutMillis = HELLO_TIMEOUT_MS
        val myId = BackupStore.sourceId(app)
        val myOff = disabledCategories(app).filter { it != SyncContentCategory.Media }.toSet()
        val handshake = LanHandshake.perform(
            channel = channel,
            isClient = isClient,
            myId = myId,
            myName = deviceName(app),
            storedKeyFor = { peerId ->
                pairPrefs(app).getString(pairKeyName(peerId), null)?.let { runCatching { LanCrypto.unb64(it) }.getOrNull() }
            },
            offerMedia = syncImages(app),
            myPort = if (running && !permissionDenied) listeningPort else 0,
            myKind = deviceKind(app),
            // Full-edition peers must keep their other categories when receiving this snapshot.
            myOff = myOff.map { it.id }.toSet() + setOf("calendar", "countdowns", "courses", "timer", "zines"),
        )
        val effectiveOff = myOff + handshake.peerOff
            .mapNotNull { SyncContentCategory.fromId(it) }
            .filter { it != SyncContentCategory.Media }
        channel.timeoutMillis = IO_TIMEOUT_MS
        val peerId = handshake.peerId
        if (!isClient && remoteHost != null && handshake.peerPort > 0) {
            withContext(Dispatchers.Main.immediate) {
                addDirectPeer(handshake.peerName, peerId, remoteHost, handshake.peerPort, handshake.peerKind)
            }
        }
        val peerName = handshake.peerName
        // The peer's user may still be reading the code; allow for their whole confirmation window.
        channel.timeoutMillis = (CONFIRM_TIMEOUT_MS + 10_000).toInt()
        val peerDecision = LanHandshake.readPeerDecision(channel)
        val accepted = if (handshake.trusted) {
            true
        } else {
            withContext(Dispatchers.Main.immediate) {
                val answer = CompletableDeferred<Boolean>()
                // If the other device declines first, close this side's prompt right away.
                peerDecision.whenComplete { ok, _ -> if (ok == false) answer.complete(false) }
                confirmRequest = LanConfirmRequest(peerName, handshake.code, answer)
                statusText = app.getString(R.string.lan_status_confirm)
                try {
                    withTimeoutOrNull(CONFIRM_TIMEOUT_MS) { answer.await() } ?: false
                } finally {
                    confirmRequest = null
                }
            }
        }
        LanHandshake.finishConfirm(channel, accepted, peerDecision)
        channel.timeoutMillis = IO_TIMEOUT_MS
        if (!handshake.trusted) {
            pairPrefs(app).edit().putString(pairKeyName(peerId), LanCrypto.b64(handshake.newPairKey)).apply()
        }
        autoPrefs(app).edit().putString("name_$peerId", peerName)
            .putString("kind_$peerId", peers.firstOrNull { it.deviceId == peerId }?.kind ?: peerKind(app, peerId)).apply()

        withContext(Dispatchers.Main.immediate) {
            statusText = app.getString(R.string.lan_status_syncing, peerName)
        }
        val provider = snapshotProvider ?: throw IllegalStateException("No snapshot provider")
        val local = withContext(Dispatchers.Main.immediate) { provider() }
        val localWire = BackupCodec.encode(myId, Instant.now(), local, includeMedia = false)
        // Android 1.0.3 and older send no device kind in their hello, and reject fields they do not know.
        fun forPeer(wire: String) = if (handshake.peerKind == null) BackupCodec.forStrictReader(wire) else wire

        // Read before this sync replaces it: the common ancestor for finding conflicts afterwards.
        val baseline = readBaseline(app, peerId)
        if (isClient) {
            channel.send(JSONObject().put("t", "snapshot").put("data", forPeer(localWire)))
            val peerWire = channel.receive("snapshot").getString("data")
            val remote = BackupCodec.decode(peerWire, expectMediaIncluded = false)
            val incomingRemote = if (effectiveOff.isEmpty()) remote else remote.copy(
                data = copySyncCategories(effectiveOff, source = local, target = remote.data),
            )
            val target = CloudSyncManager.mergeWithPeer(
                context = app,
                base = baseline,
                local = local,
                remote = incomingRemote,
                remoteIsNewer = false,
            )
            applyIfNeeded(app, provider, local, target)
            val outgoingMerged = if (effectiveOff.isEmpty()) target else copySyncCategories(effectiveOff, source = remote.data, target = target)
            val mergedWire = BackupCodec.encode(myId, Instant.now(), outgoingMerged, includeMedia = false)
            channel.send(JSONObject().put("t", "merged").put("data", BackupCodec.retainingPeerSections(forPeer(mergedWire), peerWire)))
            channel.receive("done")
            val nextBaseline = if (baseline != null && effectiveOff.isNotEmpty()) {
                copySyncCategories(effectiveOff, source = baseline, target = outgoingMerged)
            } else outgoingMerged
            writeBaseline(app, peerId, BackupCodec.encode(myId, Instant.now(), nextBaseline, includeMedia = false))
            CloudSyncManager.conflictInputs(baseline, incomingRemote, local)?.let { (b, r) ->
                recordSyncConflicts(app, b, local, r, target, peerName)
            }
        } else {
            val clientWire = channel.receive("snapshot").optString("data")
            channel.send(JSONObject().put("t", "snapshot").put("data", forPeer(localWire)))
            val mergedWire = channel.receive("merged").getString("data")
            val merged = BackupCodec.decode(mergedWire, expectMediaIncluded = false)
            val current = withContext(Dispatchers.Main.immediate) { provider() }
            val incomingMerged = if (effectiveOff.isEmpty()) merged else merged.copy(
                data = copySyncCategories(effectiveOff, source = current, target = merged.data),
            )
            val target = CloudSyncManager.mergeWithPeer(
                context = app,
                base = BackupCodec.decode(localWire, expectMediaIncluded = false).data,
                local = current,
                remote = incomingMerged,
                remoteIsNewer = true,
            )
            applyIfNeeded(app, provider, current, target)
            val nextBaseline = if (baseline != null && effectiveOff.isNotEmpty()) {
                copySyncCategories(effectiveOff, source = baseline, target = merged.data)
            } else merged.data
            writeBaseline(app, peerId, BackupCodec.encode(myId, Instant.now(), nextBaseline, includeMedia = false))
            channel.send(JSONObject().put("t", "done"))
            runCatching { BackupCodec.decode(clientWire, expectMediaIncluded = false) }.getOrNull()?.let { client ->
                val incomingClient = if (effectiveOff.isEmpty()) client else client.copy(
                    data = copySyncCategories(effectiveOff, source = local, target = client.data),
                )
                CloudSyncManager.conflictInputs(baseline, incomingClient, local)?.let { (b, r) ->
                    recordSyncConflicts(app, b, local, r, target, peerName)
                }
            }
        }
        if (handshake.media) {
            withContext(Dispatchers.Main.immediate) { statusText = app.getString(R.string.lan_status_images, peerName) }
            val current = withContext(Dispatchers.Main.immediate) { provider() }
            val changes = LanMedia.run(
                app, channel, isClient, peerId, current, allowChunks = handshake.mediaChunks,
            )
            if (!changes.isNullOrEmpty()) {
                val latest = withContext(Dispatchers.Main.immediate) { provider() }
                val target = LanMedia.apply(latest, changes)
                BackupStore.commitCloudSnapshot(app, latest, target)
                LocalMediaIndex.recordFromSnapshot(app, target)
                withContext(Dispatchers.Main.immediate) {
                    ignoreNextChange = true
                    onApplied?.invoke(target)
                }
        }
        }
        autoPrefs(app).edit().putLong("time_$peerId", System.currentTimeMillis()).apply()
        withContext(Dispatchers.Main.immediate) { pendingPeers -= peerId; autoRevision++ }
        return peerName
    }

    /**
     * Applies a change the user made on the Sync Conflicts page as an ordinary local edit (it reaches the other devices
     * on the next sync). [transform] runs off the main thread. Returns false when there was nothing to apply.
     */
    suspend fun commitLocalEdit(context: Context, transform: (AppSnapshot) -> AppSnapshot): Boolean {
        val app = context.applicationContext
        val provider = snapshotProvider ?: throw IllegalStateException("No snapshot provider")
        val current = withContext(Dispatchers.Main.immediate) { provider() }
        val target = withContext(Dispatchers.Default) { transform(current) }
        if (CloudSyncManager.sameContent(target, current)) return false
        withContext(Dispatchers.IO) {
            BackupStore.commitCloudSnapshot(app, current, target)
            LocalMediaIndex.recordFromSnapshot(app, target)
        }
        withContext(Dispatchers.Main.immediate) {
            onApplied?.invoke(target)
            ignoreNextChange = false
            noteLocalChange(app)
        }
        return true
    }

    private suspend fun applyIfNeeded(
        app: Context,
        provider: suspend () -> AppSnapshot,
        local: AppSnapshot,
        target: AppSnapshot,
    ) {
        if (CloudSyncManager.sameContent(target, local)) return
        val latest = withContext(Dispatchers.Main.immediate) { provider() }
        if (!CloudSyncManager.sameContent(latest, local)) {
            throw LanPeerException(app.getString(R.string.lan_error_changed))
        }
        BackupStore.commitCloudSnapshot(app, local, target)
        LocalMediaIndex.recordFromSnapshot(app, target)
        withContext(Dispatchers.Main.immediate) {
            // The data change this causes is the peer's, not a local edit to push back out.
            ignoreNextChange = true
            onApplied?.invoke(target)
        }
    }

    private fun showError(message: String) {
        statusIsError = true
        statusText = message
    }

    private fun openServer(): ServerSocket? {
        for (port in listOf(DEFAULT_PORT, 0)) {
            try {
                return ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
            } catch (_: IOException) {
                // Port taken: fall back to an ephemeral port, which is advertised over DNS-SD.
            }
        }
        return null
    }

    private fun registerAndDiscover(app: Context, port: Int) {
        val manager = app.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsd = manager
        val info = NsdServiceInfo().apply {
            serviceName = deviceName(app)
            serviceType = SERVICE_TYPE
            setPort(port)
            setAttribute("id", BackupStore.sourceId(app))
            setAttribute("v", LanHandshake.PROTOCOL_VERSION.toString())
            setAttribute("dt", deviceKind(app))
        }
        val reg = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                main.post { registeredName = serviceInfo.serviceName }
            }
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registration = reg
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, reg) }
        val disc = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                main.post { enqueueResolve(serviceInfo) }
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                main.post { peers = peers.filterNot { it.key == serviceInfo.serviceName } }
            }
        }
        discovery = disc
        runCatching { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, disc) }
    }

    private fun enqueueResolve(serviceInfo: NsdServiceInfo) {
        if (!running || serviceInfo.serviceName == registeredName) return
        resolveQueue.addLast(serviceInfo)
        resolveNext()
    }

    /** Older NsdManager versions allow only one resolve at a time, so resolve sequentially. */
    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (resolving || !running) return
        val next = resolveQueue.removeFirstOrNull() ?: return
        val manager = nsd ?: return
        resolving = true
        val token = ++resolveToken
        main.postDelayed({
            if (resolving && resolveToken == token && running) {
                resolving = false
                resolveNext()
            }
        }, 6_000L)
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                main.post {
                    if (resolveToken != token) return@post
                    resolving = false
                    resolveNext()
                }
            }
            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                main.post {
                    if (resolveToken != token) return@post
                    resolving = false
                    addPeer(serviceInfo)
                    resolveNext()
                }
            }
        }
        runCatching { manager.resolveService(next, listener) }.onFailure {
            if (resolveToken == token) {
                resolving = false
                resolveNext()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun addPeer(serviceInfo: NsdServiceInfo) {
        val app = appContext ?: return
        if (!running) return
        val id = serviceInfo.attributes["id"]?.toString(Charsets.UTF_8).orEmpty()
        if (id.isBlank() || id == BackupStore.sourceId(app)) return
        val address = if (Build.VERSION.SDK_INT >= 34) {
            val addrs = serviceInfo.hostAddresses
            addrs.firstOrNull { it is Inet4Address && !it.isLinkLocalAddress }
                ?: addrs.firstOrNull { it is Inet4Address }
                ?: addrs.firstOrNull { !it.isLinkLocalAddress }
                ?: addrs.firstOrNull()
        } else {
            serviceInfo.host
        }
        val host = address?.hostAddress ?: return
        val peer = LanPeer(
            key = serviceInfo.serviceName,
            name = serviceInfo.serviceName,
            deviceId = id,
            host = host,
            port = serviceInfo.port,
            kind = serviceInfo.attributes["dt"]?.toString(Charsets.UTF_8)
                ?.takeIf { it == "tablet" || it == "computer" } ?: "phone",
        )
        peers = peers.filterNot { it.key == peer.key || it.deviceId == id } + peer
        if (id in pendingPeers && autoSyncEnabled(app)) scheduleAuto(1_000)
    }

    /**
     * Lists a peer that reached us directly. Some routers / iPhones drop the multicast that would let
     * NsdManager see the peer's record, even though the peer can see ours and connect.
     */
    private fun addDirectPeer(name: String, id: String, host: String, port: Int, kind: String?) {
        if (!running) return
        val existing = peers.firstOrNull { it.deviceId == id }
        if (existing != null && !existing.key.startsWith("direct:")) return
        val peer = LanPeer(
            key = "direct:$id",
            name = name,
            deviceId = id,
            host = host,
            port = port,
            kind = kind?.takeIf { it == "tablet" || it == "computer" } ?: "phone",
        )
        peers = peers.filterNot { it.deviceId == id } + peer
    }

    private fun pairPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(PAIR_PREFS, Context.MODE_PRIVATE)

    private fun pairKeyName(deviceId: String) = "key_$deviceId"

    private fun baselineFile(context: Context, peerId: String): File {
        val name = LanCrypto.sha256(peerId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }.take(32)
        return File(File(context.applicationContext.filesDir, BASELINE_DIR), "$name.json")
    }

    private fun readBaseline(context: Context, peerId: String): AppSnapshot? = runCatching {
        val file = baselineFile(context, peerId)
        if (!file.exists()) return null
        BackupCodec.decode(file.readText(Charsets.UTF_8), expectMediaIncluded = false).data
    }.getOrNull()

    private fun writeBaseline(context: Context, peerId: String, wire: String) {
        runCatching {
            val file = baselineFile(context, peerId)
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(wire, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(wire, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun deviceKind(context: Context): String =
        if (context.resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "phone"

    private fun deviceName(context: Context): String =
        runCatching { Settings.Global.getString(context.contentResolver, "device_name") }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: Build.MODEL.orEmpty().ifBlank { "Android" }

    // Mobile-data and VPN interfaces: their addresses are not reachable from the Wi-Fi LAN.
    private val CELLULAR_PREFIXES = listOf("rmnet", "ccmni", "pdp", "v4-", "clat", "tun", "ppp", "dummy", "ipsec")

    private fun localIpv4(context: Context? = appContext): String? = runCatching {
        // 1. Prefer ConnectivityManager active Wi-Fi/Ethernet link properties (works across Android 14–17).
        if (context != null) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            if (cm != null) {
                val networks = buildList {
                    cm.activeNetwork?.let(::add)
                    cm.allNetworks.forEach { if (it !in this) add(it) }
                }
                for (net in networks) {
                    val caps = cm.getNetworkCapabilities(net) ?: continue
                    val isLan = caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
                    if (!isLan) continue
                    val link = cm.getLinkProperties(net) ?: continue
                    val addr = link.linkAddresses
                        .map { it.address }
                        .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
                    if (addr != null) return@runCatching addr.hostAddress
                }
            }
        }
        // 2. Fallback to enumerating non-cellular/non-VPN interfaces.
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && CELLULAR_PREFIXES.none { p -> it.name.startsWith(p) } }
            .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("swlan")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull()
}

internal enum class WebSyncMode { Wifi, Bluetooth }

internal enum class BleIssue { Unsupported, Permission, Off }
