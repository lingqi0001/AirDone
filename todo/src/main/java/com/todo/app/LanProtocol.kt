package com.todo.app

import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/*
 * Transport and handshake of the "chrono-lan" local network sync protocol, kept free of Android
 * APIs so it runs in JVM unit tests (including an interop test against an independent Node.js
 * peer). The full protocol description lives at the top of LanSyncManager.kt.
 */

internal class LanPeerException(message: String) : IOException(message)
internal class LanCancelledException : IOException("cancelled")
internal class LanIncompatibleException : IOException("incompatible version")

internal object LanCrypto {
    fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    /** RFC 5869 HKDF-SHA256, the same construction as CryptoKit's HKDF<SHA256>. */
    fun hkdf(ikm: ByteArray, salt: ByteArray, info: String, length: Int): ByteArray {
        val prk = hmac(salt, ikm)
        val out = ByteArrayOutputStream()
        var block = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            block = hmac(prk, block + info.toByteArray(Charsets.UTF_8) + byteArrayOf(counter.toByte()))
            out.write(block)
            counter++
        }
        return out.toByteArray().copyOf(length)
    }

    /** Six-digit short authentication string shown on both screens, e.g. "042 917". */
    fun sas(bytes: ByteArray): String {
        val value = (ByteBuffer.wrap(bytes).int.toLong() and 0xFFFFFFFFL) % 1_000_000L
        return String.format(Locale.ROOT, "%03d %03d", value / 1000, value % 1000)
    }

    fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)
}

/** Length-prefixed frames over a socket; JSON messages are AES-GCM sealed once keys are set. */
internal class LanChannel(private val socket: Socket) : Closeable {
    private val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
    private val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
    private var sendKey: SecretKeySpec? = null
    private var receiveKey: SecretKeySpec? = null
    private var sendCounter = 0L
    private var receiveCounter = 0L

    var timeoutMillis: Int
        get() = socket.soTimeout
        set(value) { socket.soTimeout = value }

    fun setKeys(send: ByteArray, receive: ByteArray) {
        sendKey = SecretKeySpec(send, "AES")
        receiveKey = SecretKeySpec(receive, "AES")
    }

    fun writeFrame(payload: ByteArray) {
        output.writeInt(payload.size)
        output.write(payload)
        output.flush()
    }

    fun readFrame(): ByteArray {
        val length = input.readInt()
        if (length < 0 || length > MAX_FRAME) throw IOException("Frame too large")
        return ByteArray(length).also { input.readFully(it) }
    }

    fun send(message: JSONObject) {
        val key = sendKey ?: throw IllegalStateException("No session key")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce(sendCounter++)))
        writeFrame(cipher.doFinal(message.toString().toByteArray(Charsets.UTF_8)))
    }

    fun receive(): JSONObject {
        val key = receiveKey ?: throw IllegalStateException("No session key")
        val sealed = readFrame()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce(receiveCounter++)))
        val message = JSONObject(String(cipher.doFinal(sealed), Charsets.UTF_8))
        if (message.optString("t") == "error") throw LanPeerException(message.optString("message"))
        return message
    }

    fun receive(type: String): JSONObject {
        val message = receive()
        if (message.optString("t") != type) throw IOException("Expected $type, got ${message.optString("t")}")
        return message
    }

    /** Best effort, before or after keys are set: tells the peer why the session ends. */
    fun sendError(message: String) {
        runCatching {
            val json = JSONObject().put("t", "error").put("message", message)
            if (sendKey == null) writeFrame(json.toString().toByteArray(Charsets.UTF_8)) else send(json)
        }
    }

    private fun nonce(counter: Long): ByteArray =
        ByteBuffer.allocate(12).putInt(0).putLong(counter).array()

    override fun close() {
        runCatching { socket.close() }
    }

    companion object {
        const val MAX_FRAME = 16 * 1024 * 1024
    }
}

internal data class LanHandshakeResult(
    val peerId: String,
    val peerName: String,
    /** Code both users compare when the session is not [trusted]. */
    val code: String,
    val trusted: Boolean,
    /** Stored for the peer once both users confirmed [code]. */
    val newPairKey: ByteArray,
    /** Both sides offered image sync in their hello (see LanMedia). */
    val media: Boolean = false,
    /** Both sides support chunked media frames for large Live Photo video sidecars. */
    val mediaChunks: Boolean = false,
    /** The peer's listening port and device kind from its hello, when it sent them. */
    val peerPort: Int = 0,
    val peerKind: String? = null,
    /** Disabled non-media sync content category IDs reported in the peer's hello. */
    val peerOff: Set<String> = emptySet(),
)

internal object LanHandshake {
    const val PROTOCOL_VERSION = 1

    /** Hello exchange, key derivation and pair-key authentication. Leaves [channel] encrypted. */
    fun perform(
        channel: LanChannel,
        isClient: Boolean,
        myId: String,
        myName: String,
        storedKeyFor: (peerId: String) -> ByteArray?,
        offerMedia: Boolean = false,
        myPort: Int = 0,
        myKind: String? = null,
        myOff: Set<String> = emptySet(),
    ): LanHandshakeResult {
        val keyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val mine = JSONObject()
            .put("t", "hello")
            .put("v", PROTOCOL_VERSION)
            .put("id", myId)
            .put("name", myName)
            .put("pk", LanCrypto.b64(keyPair.public.encoded))
            .put("nonce", LanCrypto.b64(nonce))
            // Older peers ignore unknown hello fields, so image sync only runs when both offer it.
            .apply {
                if (offerMedia) {
                    put("media", true)
                    put("mediaChunks", true)
                }
            }
            // Lets a peer that cannot see our DNS-SD record (multicast dropped) list us after a session.
            .apply { if (myPort > 0) put("port", myPort) }
            .apply { if (myKind != null) put("dt", myKind) }
            // Disabled non-media categories; older peers ignore unknown hello fields.
            .apply {
                if (myOff.isNotEmpty()) {
                    put("off", org.json.JSONArray(myOff.sorted()))
                }
            }
            .toString()
            .toByteArray(Charsets.UTF_8)
        val theirs: ByteArray
        if (isClient) {
            channel.writeFrame(mine)
            theirs = channel.readFrame()
        } else {
            theirs = channel.readFrame()
            channel.writeFrame(mine)
        }
        val hello = JSONObject(String(theirs, Charsets.UTF_8))
        if (hello.optString("t") == "error") throw LanPeerException(hello.optString("message"))
        if (hello.optString("t") != "hello") throw IOException("Unexpected handshake")
        if (hello.optInt("v") != PROTOCOL_VERSION) throw LanIncompatibleException()
        val peerId = hello.getString("id")
        if (peerId.isBlank() || peerId == myId) throw IOException("Connected to this device")
        val peerName = hello.optString("name").ifBlank { peerId.take(8) }

        val peerKey = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(LanCrypto.unb64(hello.getString("pk"))))
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(keyPair.private)
            doPhase(peerKey, true)
            generateSecret()
        }
        val transcript = LanCrypto.sha256(if (isClient) mine + theirs else theirs + mine)
        val c2s = LanCrypto.hkdf(shared, transcript, "chrono-lan/c2s", 32)
        val s2c = LanCrypto.hkdf(shared, transcript, "chrono-lan/s2c", 32)
        val code = LanCrypto.sas(LanCrypto.hkdf(shared, transcript, "chrono-lan/sas", 4))
        val newPairKey = LanCrypto.hkdf(shared, transcript, "chrono-lan/pair", 32)
        if (isClient) channel.setKeys(send = c2s, receive = s2c) else channel.setKeys(send = s2c, receive = c2s)

        val myRole = (if (isClient) "client" else "server").toByteArray(Charsets.UTF_8)
        val peerRole = (if (isClient) "server" else "client").toByteArray(Charsets.UTF_8)
        val storedKey = storedKeyFor(peerId)
        val auth = JSONObject().put("t", "auth")
        if (storedKey != null) auth.put("mac", LanCrypto.b64(LanCrypto.hmac(storedKey, transcript + myRole)))
        val peerAuth: JSONObject
        if (isClient) {
            channel.send(auth)
            peerAuth = channel.receive("auth")
        } else {
            peerAuth = channel.receive("auth")
            channel.send(auth)
        }
        val peerMac = peerAuth.optString("mac").takeIf { it.isNotBlank() }
            ?.let { runCatching { LanCrypto.unb64(it) }.getOrNull() }
        val trusted = storedKey != null && peerMac != null &&
            MessageDigest.isEqual(peerMac, LanCrypto.hmac(storedKey, transcript + peerRole))
        val peerOffArray = hello.optJSONArray("off")
        val peerOff = buildSet {
            if (peerOffArray != null) {
                for (i in 0 until peerOffArray.length()) {
                    val item = peerOffArray.optString(i)
                    if (item.isNotBlank()) add(item)
                }
            }
        }
        return LanHandshakeResult(peerId, peerName, code, trusted, newPairKey,
            media = offerMedia && hello.optBoolean("media", false),
            mediaChunks = offerMedia && hello.optBoolean("media", false) && hello.optBoolean("mediaChunks", false),
            peerPort = hello.optInt("port", 0).takeIf { it in 1..65535 } ?: 0,
            peerKind = hello.optString("dt").takeIf { it.isNotBlank() },
            peerOff = peerOff)
    }

    /**
     * Starts reading the peer's {"t":"confirm"} right after [perform], while this side's user is
     * still looking at the code. A decline from the peer then arrives (and can close the local
     * prompt) immediately, and the peer's message is consumed before this side closes the socket,
     * which avoids a TCP reset that would turn "declined" into "connection lost".
     */
    fun readPeerDecision(channel: LanChannel): CompletableFuture<Boolean> =
        CompletableFuture.supplyAsync(
            { channel.receive("confirm").optBoolean("ok") },
            { task -> Thread(task, "lan-confirm").apply { isDaemon = true }.start() },
        )

    /**
     * Sends this side's decision and settles the session. Throws [LanPeerException] ("declined")
     * when the peer declined (also if it did so first) and [LanCancelledException] when only this
     * side declined.
     */
    fun finishConfirm(channel: LanChannel, accepted: Boolean, peerDecision: CompletableFuture<Boolean>) {
        // Decided before sending, so whoever declined first is reported as the one who declined.
        val peerDeclinedFirst = peerDecisionWithin(peerDecision, 0) == false
        val sendError = runCatching { channel.send(JSONObject().put("t", "confirm").put("ok", accepted)) }.exceptionOrNull()
        if (peerDeclinedFirst) throw LanPeerException("declined")
        if (!accepted) {
            // Drain the peer's confirm/EOF briefly so closing the socket does not trigger a TCP RST
            // before the peer reads our "declined" frame.
            peerDecisionWithin(peerDecision, 500)
            throw LanCancelledException()
        }
        if (sendError != null) {
            // The peer may have declined and closed the socket while this side was sending.
            if (peerDecisionWithin(peerDecision, 2_000) == false) throw LanPeerException("declined")
            throw sendError
        }
        val ok = try {
            peerDecision.get()
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
        if (!ok) throw LanPeerException("declined")
    }

    private fun peerDecisionWithin(decision: CompletableFuture<Boolean>, millis: Long): Boolean? = try {
        if (millis <= 0) {
            if (decision.isDone && !decision.isCompletedExceptionally) decision.getNow(null) else null
        } else {
            decision.get(millis, TimeUnit.MILLISECONDS)
        }
    } catch (_: Exception) {
        null
    }
}
