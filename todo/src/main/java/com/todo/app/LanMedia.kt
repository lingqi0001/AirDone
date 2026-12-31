package com.todo.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * Exchanges only the images attached to reminders and subtasks after a LAN sync.
 */
internal object LanMedia {
    /** Raw size limit per single `media-blob` frame (frames are capped at 16 MiB and base64 adds a third). */
    private const val MAX_SINGLE_BLOB_BYTES = 10 * 1024 * 1024
    /** Legacy max raw image size when peer does not advertise `"mediaChunks"`. */
    private const val MAX_LEGACY_BYTES = 11 * 1024 * 1024
    /** Raw bytes per `media-blob-part` frame and maximum image size when chunking is enabled. */
    private const val CHUNK_BYTES = 7 * 1024 * 1024
    private const val MAX_MEDIA_BYTES = 48 * 1024 * 1024
    private const val MAX_CHUNKS = 16
    private const val DIR = "reminder_images"

    fun run(
        app: Context,
        channel: LanChannel,
        isClient: Boolean,
        peerId: String,
        current: AppSnapshot,
        allowChunks: Boolean = false,
    ): Map<String, List<String>>? {
        val allRefs = collectSlots(current)
        val pathByHash = HashMap<String, String>()
        val hashOfRef = HashMap<String, String>()

        val hashCache = loadHashCache(app)
        var hashCacheDirty = false
        fun indexRef(ref: String): String? {
            hashOfRef[ref]?.let { h ->
                pathByHash.putIfAbsent(h, ref)
                return h
            }
            val file = resolveLocalFile(ref)
            val cached = file?.let { f ->
                val entry = hashCache[f.absolutePath]
                if (entry != null && entry.first == f.length() && entry.second == f.lastModified()) entry.third else null
            }
            val h = cached ?: run {
                val bytes = readBytes(app, ref) ?: return null
                sha256(bytes).also { computed ->
                    if (file != null) {
                        hashCache[file.absolutePath] = Triple(file.length(), file.lastModified(), computed)
                        hashCacheDirty = true
                    }
                }
            }
            hashOfRef[ref] = h
            pathByHash.putIfAbsent(h, ref)
            return h
        }
        allRefs.values.forEach { refs -> refs.distinct().forEach { indexRef(it) } }

        if (hashCacheDirty) saveHashCache(app, hashCache)
        val localIdx = allRefs.mapValues { (_, refs) -> refs.mapNotNull { hashOfRef[it] }.distinct() }
            .filterValues { it.isNotEmpty() }

        val mine = JSONObject().put("t", "media-index").put("items", JSONObject().apply {
            localIdx.forEach { (id, hs) -> put(id, JSONArray(hs)) }
        })
        val theirs: JSONObject
        if (isClient) { channel.send(mine); theirs = channel.receive("media-index") }
        else { theirs = channel.receive("media-index"); channel.send(mine) }
        val remoteItems = theirs.optJSONObject("items") ?: JSONObject()
        val remoteIdx = remoteItems.keys().asSequence().associateWith { id ->
            remoteItems.optJSONArray(id)?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotEmpty) } }.orEmpty()
        }

        val base = readBaseline(app, peerId)
        val mergeKeys = allRefs.keys
        val merged = mergeKeys.associateWith { id ->
            merge(localIdx[id].orEmpty(), remoteIdx[id].orEmpty(), base?.get(id))
        }
        val want = merged.values.flatten().filterNotTo(linkedSetOf()) { it in pathByHash }

        val myWant = JSONObject().put("t", "media-want").put("hashes", JSONArray(want))
        val theirWant: JSONObject
        if (isClient) { channel.send(myWant); theirWant = channel.receive("media-want") }
        else { theirWant = channel.receive("media-want"); channel.send(myWant) }
        val asked = theirWant.optJSONArray("hashes")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotEmpty) } }.orEmpty()

        val sent = HashSet<String>()
        val sendCap = if (allowChunks) MAX_MEDIA_BYTES else MAX_LEGACY_BYTES

        fun sendBlobs() {
            asked.forEach { h ->
                val ref = pathByHash[h] ?: return@forEach
                val bytes = readBytes(app, ref) ?: return@forEach
                if (bytes.size > sendCap) return@forEach
                if (bytes.size <= MAX_SINGLE_BLOB_BYTES || !allowChunks) {
                    if (bytes.size > MAX_LEGACY_BYTES) return@forEach
                    channel.send(JSONObject().put("t", "media-blob").put("h", h)
                        .put("data", java.util.Base64.getEncoder().encodeToString(bytes)))
                } else {
                    val total = (bytes.size + CHUNK_BYTES - 1) / CHUNK_BYTES
                    if (total > MAX_CHUNKS) return@forEach
                    var offset = 0
                    for (idx in 0 until total) {
                        val end = minOf(bytes.size, offset + CHUNK_BYTES)
                        val chunkB64 = java.util.Base64.getEncoder().encodeToString(bytes.copyOfRange(offset, end))
                        channel.send(
                            JSONObject()
                                .put("t", "media-blob-part")
                                .put("h", h)
                                .put("i", idx)
                                .put("n", total)
                                .put("data", chunkB64),
                        )
                        offset = end
                    }
                }
                sent += h
            }
            channel.send(JSONObject().put("t", "media-end"))
        }

        fun storeReceivedBlob(h: String, bytes: ByteArray, dir: File) {
            if (h !in want || sha256(bytes) != h) return
            if (h !in pathByHash) {
                val file = File(dir, "lan_$h.${if (isPng(bytes)) "png" else "jpg"}")
                file.writeBytes(bytes)
                pathByHash[h] = file.absolutePath
            }
        }

        fun receiveBlobs() {
            val dir = File(app.filesDir, DIR).apply { mkdirs() }
            val chunkParts = HashMap<String, Pair<Int, Array<ByteArray?>>>()
            while (true) {
                val m = channel.receive()
                when (m.optString("t")) {
                    "media-end" -> return
                    "media-blob" -> {
                        val h = m.optString("h")
                        val raw = m.optString("data")
                        val bytes = if (h.isNotEmpty() && raw.isNotEmpty()) runCatching { java.util.Base64.getDecoder().decode(raw) }.getOrNull() else null
                        if (bytes != null) storeReceivedBlob(h, bytes, dir)
                    }
                    "media-blob-part" -> {
                        val h = m.optString("h")
                        val idx = m.optInt("i", -1)
                        val total = m.optInt("n", -1)
                        val raw = m.optString("data")
                        if (h !in want || total !in 1..MAX_CHUNKS || idx !in 0 until total || raw.isEmpty()) continue
                        val partBytes = runCatching { java.util.Base64.getDecoder().decode(raw) }.getOrNull() ?: continue
                        val entry = chunkParts.getOrPut(h) { total to arrayOfNulls(total) }
                        if (entry.first != total) continue
                        entry.second[idx] = partBytes
                        if (entry.second.all { it != null }) {
                            chunkParts.remove(h)
                            val combined = ByteArrayOutputStream()
                            entry.second.forEach { combined.write(it!!) }
                            storeReceivedBlob(h, combined.toByteArray(), dir)
                        }
                    }
                    "error" -> throw LanPeerException(m.optString("message"))
                    else -> throw java.io.IOException("Unexpected media message")
                }
            }
        }
        if (isClient) { sendBlobs(); receiveBlobs() } else { receiveBlobs(); sendBlobs() }

        val result = merged.mapValues { (_, hashes) -> hashes.filter { it in pathByHash } }
        val stillChanges = LinkedHashMap<String, List<String>>()
        for ((id, refs) in allRefs) {
            val wanted = result[id].orEmpty()
            val kept = refs.filter { it !in hashOfRef }
            val next = wanted.mapNotNull { h -> refs.firstOrNull { hashOfRef[it] == h } ?: pathByHash[h] } + kept
            if (next != refs) stillChanges[id] = next
        }
        val peerHas = remoteIdx.values.flatten().toHashSet().apply { addAll(sent) }
        writeBaseline(
            app,
            peerId,
            result
                .mapValues { (_, hs) -> hs.filter { it in peerHas } }
                .filterValues { it.isNotEmpty() },
        )

        return stillChanges.takeIf { it.isNotEmpty() }
    }

    private const val SUBTASK = "sub:"
    private fun isPng(bytes: ByteArray): Boolean =
        bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()

    private fun collectSlots(s: AppSnapshot): Map<String, List<String>> = buildMap {
        s.lists.forEach { list ->
            list.reminders.forEach { r ->
                put(r.id, r.imageUris)
                r.subtasks.forEach { sub -> put(SUBTASK + sub.id, sub.details?.imageUris.orEmpty()) }
            }
        }
    }

    /** Replaces the changed media references on a snapshot without touching other fields or timestamps. */
    fun apply(snapshot: AppSnapshot, changes: Map<String, List<String>>): AppSnapshot {
        return snapshot.copy(
            lists = snapshot.lists.map { list ->
                list.copy(reminders = list.reminders.map { r ->
                    val withImages = changes[r.id]?.let { r.copy(imageUris = it) } ?: r
                    if (withImages.subtasks.none { SUBTASK + it.id in changes }) withImages
                    else withImages.copy(subtasks = withImages.subtasks.map { sub ->
                        changes[SUBTASK + sub.id]?.let { uris ->
                            sub.copy(details = (sub.details ?: ListReminder(id = sub.id, title = sub.title)).copy(imageUris = uris))
                        } ?: sub
                    })
                })
            },
        )
    }

    /** Same three-way list merge as iOS and Windows: both sides agree on additions and deletions against [base]. */
    private fun merge(local: List<String>, remote: List<String>, base: List<String>?): List<String> {
        val all = (local + remote).distinct()
        if (base == null) return all
        val l = local.toHashSet()
        val r = remote.toHashSet()
        val b = base.toHashSet()
        return all.filter { h -> (h in l && h in r) || (h in l && h !in b) || (h in r && h !in b) }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun readBytes(context: Context, ref: String): ByteArray? = runCatching {
        if (ref.startsWith("content://")) {
            context.contentResolver.openInputStream(Uri.parse(ref))?.use { it.readBytes() }
        } else {
            resolveLocalFile(ref)?.readBytes()
        }
    }.getOrNull()

    private fun resolveLocalFile(ref: String): File? {
        if (ref.startsWith("content://")) return null
        val path = if (ref.startsWith("file:")) Uri.parse(ref).path ?: return null else ref
        return File(path).takeIf { it.isFile }
    }

    private fun hashCacheFile(context: Context): File = File(context.cacheDir, "lan_media_hashes.json")

    private fun loadHashCache(context: Context): HashMap<String, Triple<Long, Long, String>> {
        val out = HashMap<String, Triple<Long, Long, String>>()
        runCatching {
            val text = hashCacheFile(context).takeIf { it.isFile }?.readText() ?: return@runCatching
            val obj = JSONObject(text)
            obj.keys().forEach { path ->
                val e = obj.optJSONObject(path) ?: return@forEach
                val h = e.optString("h")
                if (h.isNotEmpty()) out[path] = Triple(e.optLong("s"), e.optLong("m"), h)
            }
        }
        return out
    }

    private fun saveHashCache(context: Context, cache: Map<String, Triple<Long, Long, String>>) {
        runCatching {
            val obj = JSONObject()
            cache.forEach { (path, entry) ->
                obj.put(path, JSONObject().put("s", entry.first).put("m", entry.second).put("h", entry.third))
            }
            hashCacheFile(context).writeText(obj.toString())
        }
    }

    fun forgetBaseline(context: Context, peerId: String) {
        runCatching { baselineFile(context, peerId).delete() }
    }

    private fun baselineFile(context: Context, peerId: String): File =
        File(File(context.filesDir, "lan_sync"), "media_${sha256(peerId.toByteArray()).take(32)}.json")

    private fun readBaseline(context: Context, peerId: String): Map<String, List<String>>? = runCatching {
        val o = JSONObject(baselineFile(context, peerId).takeIf { it.isFile }?.readText() ?: return null)
        o.keys().asSequence().associateWith { id -> o.getJSONArray(id).let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotEmpty) } } }
    }.getOrNull()

    private fun writeBaseline(context: Context, peerId: String, idx: Map<String, List<String>>) {
        runCatching {
            val file = baselineFile(context, peerId)
            file.parentFile?.mkdirs()
            file.writeText(JSONObject().apply { idx.forEach { (id, hs) -> put(id, JSONArray(hs)) } }.toString())
        }
    }
}
