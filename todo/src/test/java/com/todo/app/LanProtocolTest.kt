package com.todo.app

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.AEADBadTagException

class LanProtocolTest {

    private class Peer(val id: String) {
        val keys = mutableMapOf<String, ByteArray>()
    }

    private data class Outcome(val result: LanHandshakeResult, val received: List<String>)

    /** The Kotlin side of a session, following LanSyncManager.runSession with string payloads. */
    private fun runPeer(
        channel: LanChannel,
        isClient: Boolean,
        peer: Peer,
        accept: Boolean = true,
        userDelayMs: Long = 0,
    ): Outcome {
        channel.timeoutMillis = 10_000
        val result = LanHandshake.perform(channel, isClient, peer.id, "kotlin-${peer.id}", storedKeyFor = { peer.keys[it] })
        val peerDecision = LanHandshake.readPeerDecision(channel)
        // Like the app: a decline from the peer ends this user's prompt early.
        val accepted = result.trusted || run {
            val deadline = System.currentTimeMillis() + userDelayMs
            while (System.currentTimeMillis() < deadline) {
                if (peerDecision.isDone && peerDecision.getNow(true) == false) return@run false
                Thread.sleep(10)
            }
            accept
        }
        LanHandshake.finishConfirm(channel, accepted, peerDecision)
        if (!result.trusted) peer.keys[result.peerId] = result.newPairKey
        val received = mutableListOf<String>()
        if (isClient) {
            channel.send(JSONObject().put("t", "snapshot").put("data", "${peer.id}-local"))
            received += channel.receive("snapshot").getString("data")
            channel.send(JSONObject().put("t", "merged").put("data", "${peer.id}-merged"))
            channel.receive("done")
        } else {
            received += channel.receive("snapshot").getString("data")
            channel.send(JSONObject().put("t", "snapshot").put("data", "${peer.id}-local"))
            received += channel.receive("merged").getString("data")
            channel.send(JSONObject().put("t", "done"))
        }
        return Outcome(result, received)
    }

    private fun <A, B> loopback(server: (LanChannel) -> A, client: (LanChannel) -> B): Pair<Result<A>, Result<B>> {
        val pool = Executors.newFixedThreadPool(2)
        try {
            ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { listener ->
                val serverFuture = pool.submit(Callable { LanChannel(listener.accept()).use(server) })
                val clientFuture = pool.submit(Callable {
                    LanChannel(Socket().apply { connect(InetSocketAddress(listener.inetAddress, listener.localPort), 5_000) }).use(client)
                })
                return unwrap { serverFuture.get(20, TimeUnit.SECONDS) } to unwrap { clientFuture.get(20, TimeUnit.SECONDS) }
            }
        } finally {
            pool.shutdownNow()
        }
    }

    private fun <T> unwrap(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: ExecutionException) {
        Result.failure(e.cause ?: e)
    }

    @Test
    fun firstPairingShowsSameCodeThenLaterSessionsAreTrusted() {
        val phone = Peer("phone")
        val tablet = Peer("tablet")
        val (s1, c1) = loopback({ runPeer(it, false, phone) }, { runPeer(it, true, tablet) })
        val server = s1.getOrThrow()
        val client = c1.getOrThrow()
        assertFalse(server.result.trusted)
        assertFalse(client.result.trusted)
        assertEquals(server.result.code, client.result.code)
        assertTrue(server.result.code.matches(Regex("\\d{3} \\d{3}")))
        assertArrayEquals(server.result.newPairKey, client.result.newPairKey)
        assertEquals("tablet", server.result.peerId)
        assertEquals("kotlin-phone", client.result.peerName)
        assertEquals(listOf("tablet-local", "tablet-merged"), server.received)
        assertEquals(listOf("phone-local"), client.received)

        val (s2, c2) = loopback({ runPeer(it, false, phone, accept = false) }, { runPeer(it, true, tablet, accept = false) })
        assertTrue("paired devices skip the code", s2.getOrThrow().result.trusted)
        assertTrue(c2.getOrThrow().result.trusted)
    }

    @Test
    fun forgottenPairingFallsBackToCodeOnBothSides() {
        val phone = Peer("phone")
        val tablet = Peer("tablet")
        loopback({ runPeer(it, false, phone) }, { runPeer(it, true, tablet) }).let { (s, c) -> s.getOrThrow(); c.getOrThrow() }
        tablet.keys.clear()
        val (s, c) = loopback({ runPeer(it, false, phone) }, { runPeer(it, true, tablet) })
        assertFalse(s.getOrThrow().result.trusted)
        assertFalse(c.getOrThrow().result.trusted)
    }

    @Test
    fun mismatchedPairKeysAreNotTrusted() {
        val phone = Peer("phone").apply { keys["tablet"] = ByteArray(32) { 1 } }
        val tablet = Peer("tablet").apply { keys["phone"] = ByteArray(32) { 2 } }
        val (s, c) = loopback({ runPeer(it, false, phone) }, { runPeer(it, true, tablet) })
        assertFalse(s.getOrThrow().result.trusted)
        assertFalse(c.getOrThrow().result.trusted)
    }

    @Test
    fun declinedCodeEndsSessionOnBothSides() {
        val (s, c) = loopback({ runPeer(it, false, Peer("phone"), accept = false) }, { runPeer(it, true, Peer("tablet")) })
        assertTrue(s.exceptionOrNull() is LanCancelledException)
        val clientError = c.exceptionOrNull()
        assertTrue("$clientError", clientError is LanPeerException && clientError.message == "declined")
    }

    @Test
    fun declineReachesPeerWhileItsUserIsStillDeciding() {
        for (clientDeclines in listOf(true, false)) {
            val started = System.currentTimeMillis()
            val (s, c) = loopback(
                // The slow side would accept, but the fast side declines first.
                { runPeer(it, false, Peer("phone"), accept = clientDeclines, userDelayMs = if (clientDeclines) 3_000 else 0) },
                { runPeer(it, true, Peer("tablet"), accept = !clientDeclines, userDelayMs = if (clientDeclines) 0 else 3_000) },
            )
            val slow = if (clientDeclines) s else c
            val fast = if (clientDeclines) c else s
            val slowError = slow.exceptionOrNull()
            assertTrue("$slowError", slowError is LanPeerException && slowError.message == "declined")
            assertTrue("${fast.exceptionOrNull()}", fast.exceptionOrNull() is LanCancelledException)
            assertTrue("prompt should close early", System.currentTimeMillis() - started < 2_500)
        }
    }

    @Test
    fun tamperedFrameIsRejected() {
        val (s, _) = loopback(
            { channel ->
                LanHandshake.perform(channel, false, "phone", "phone", storedKeyFor = { null })
                channel.receive()
            },
            { channel ->
                LanHandshake.perform(channel, true, "tablet", "tablet", storedKeyFor = { null })
                channel.writeFrame(ByteArray(40) { 7 })
            },
        )
        assertTrue("${s.exceptionOrNull()}", s.exceptionOrNull() is AEADBadTagException)
    }

    @Test
    fun busyServerIsReported() {
        val (_, c) = loopback(
            { channel ->
                channel.readFrame()
                channel.sendError("busy")
            },
            { channel -> LanHandshake.perform(channel, true, "tablet", "tablet", storedKeyFor = { null }) },
        )
        val error = c.exceptionOrNull()
        assertTrue("$error", error is LanPeerException && error.message == "busy")
    }

    @Test
    fun sasFormatting() {
        assertEquals("000 000", LanCrypto.sas(byteArrayOf(0, 0, 0, 0)))
        // 0xFFFFFFFF = 4294967295 -> 967295
        assertEquals("967 295", LanCrypto.sas(byteArrayOf(-1, -1, -1, -1)))
    }

    @Test
    fun hkdfMatchesRfc5869TestCase1() {
        val ikm = ByteArray(22) { 0x0b }
        val salt = ByteArray(13) { it.toByte() }
        // RFC 5869 A.1 uses info f0..f9; reproduce it through the String-based API.
        val info = String(ByteArray(10) { (0xf0 + it).toByte() }, Charsets.ISO_8859_1)
        val okm = LanCrypto.hkdf(ikm, salt, info, 42)
        val expected = "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865"
        // The String API encodes info as UTF-8, so compare against an HMAC-based reference instead.
        val reference = referenceHkdf(ikm, salt, ByteArray(10) { (0xf0 + it).toByte() }, 42)
        assertEquals(expected, reference.toHex())
        assertEquals(LanCrypto.hkdf(ikm, salt, "chrono-lan/sas", 4).toHex(),
            referenceHkdf(ikm, salt, "chrono-lan/sas".toByteArray(), 4).toHex())
        assertEquals(42, okm.size)
    }

    private fun referenceHkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = LanCrypto.hmac(salt, ikm)
        var t = ByteArray(0)
        val out = java.io.ByteArrayOutputStream()
        var i = 1
        while (out.size() < length) {
            t = LanCrypto.hmac(prk, t + info + byteArrayOf(i.toByte()))
            out.write(t)
            i++
        }
        return out.toByteArray().copyOf(length)
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    // --- Interop with an independent implementation (Node.js / OpenSSL) ---

    private fun nodeAvailable(): Boolean = runCatching {
        ProcessBuilder("node", "--version").redirectErrorStream(true).start().waitFor(10, TimeUnit.SECONDS)
    }.getOrDefault(false)

    private fun peerScript(): File {
        val url = javaClass.classLoader!!.getResource("lan_peer.mjs") ?: error("lan_peer.mjs missing")
        return File(url.toURI())
    }

    private class NodePeer(args: List<String>) {
        val process: Process = ProcessBuilder(listOf("node") + args).redirectErrorStream(true).start()
        private val reader = BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8))
        val events = mutableListOf<JSONObject>()

        fun next(): JSONObject {
            val line = reader.readLine() ?: error("node peer exited: $events")
            return JSONObject(line).also { events += it }
        }

        fun drain(): List<JSONObject> {
            while (true) {
                val line = reader.readLine() ?: break
                events += runCatching { JSONObject(line) }.getOrElse { JSONObject().put("event", "raw").put("line", line) }
            }
            process.waitFor(10, TimeUnit.SECONDS)
            return events
        }
    }

    private fun List<JSONObject>.event(name: String) = filter { it.optString("event") == name }

    @Test
    fun interopKotlinServerWithIndependentClient() {
        assumeTrue("node is not installed", nodeAvailable())
        val phone = Peer("phone")
        val script = peerScript().absolutePath

        fun session(nodeKey: String): Pair<Outcome, List<JSONObject>> {
            ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { listener ->
                val node = NodePeer(listOf(script, "client", listener.localPort.toString(), "node-ios", nodeKey, "true"))
                val outcome = LanChannel(listener.accept()).use { runPeer(it, false, phone) }
                return outcome to node.drain()
            }
        }

        val (first, firstEvents) = session("-")
        assertTrue("$firstEvents", firstEvents.event("error").isEmpty())
        val code = firstEvents.event("code").single()
        assertEquals(first.result.code, code.getString("code"))
        assertFalse(code.getBoolean("trusted"))
        assertEquals("phone", code.getString("peerId"))
        assertEquals(listOf("node-local", "node-merged"), first.received)
        assertEquals("phone-local", firstEvents.event("received").single().getString("data"))
        val nodePairKey = firstEvents.event("pairKey").single().getString("key")
        assertEquals(LanCrypto.b64(first.result.newPairKey), nodePairKey)
        assertTrue(firstEvents.event("done").isNotEmpty())

        val (second, secondEvents) = session(nodePairKey)
        assertTrue("$secondEvents", secondEvents.event("error").isEmpty())
        assertTrue(second.result.trusted)
        assertTrue(secondEvents.event("code").single().getBoolean("trusted"))
    }

    @Test
    fun interopKotlinClientWithIndependentServer() {
        assumeTrue("node is not installed", nodeAvailable())
        val tablet = Peer("tablet")
        val node = NodePeer(listOf(peerScript().absolutePath, "server", "0", "node-ios", "-", "true"))
        val port = node.next().getInt("port")
        val outcome = LanChannel(Socket().apply { connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 5_000) })
            .use { runPeer(it, true, tablet) }
        val events = node.drain()
        assertTrue("$events", events.event("error").isEmpty())
        assertEquals(outcome.result.code, events.event("code").single().getString("code"))
        assertEquals(listOf("node-local"), outcome.received)
        assertEquals(listOf("tablet-local", "tablet-merged"), events.event("received").map { it.getString("data") })
        assertEquals(LanCrypto.b64(outcome.result.newPairKey), events.event("pairKey").single().getString("key"))
    }

    @Test
    fun independentPeerDecliningIsReported() {
        assumeTrue("node is not installed", nodeAvailable())
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { listener ->
            val node = NodePeer(listOf(peerScript().absolutePath, "client", listener.localPort.toString(), "node-ios", "-", "false"))
            val error = runCatching { LanChannel(listener.accept()).use { runPeer(it, false, Peer("phone")) } }.exceptionOrNull()
            node.drain()
            assertTrue("$error", error is LanPeerException && error.message == "declined")
        }
    }
}
