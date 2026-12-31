package com.todo.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/** Page URLs are cache keys: two pages on the same host may declare different icons. */
internal object FaviconRepository {
    private const val TTL = 7L * 24 * 60 * 60 * 1000
    internal const val FAILURE_TTL = 60L * 1000
    private const val LIMIT = 20L * 1024 * 1024
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val permits = Semaphore(4)
    private val memory = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val titleCache = LruCache<String, String>(256)
    private val inflight = mutableMapOf<String, Deferred<Bitmap?>>()
    private val failures = mutableMapOf<String, Long>()

    fun normalized(raw: String): String? = runCatching {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val url = URI(if (text.contains("://")) text else "https://$text")
        require(url.scheme.lowercase(Locale.ROOT) in listOf("http", "https"))
        require(!url.host.isNullOrBlank() && url.userInfo == null && url.port in -1..65535)
        url.toASCIIString().substringBefore('#')
    }.getOrNull()

    fun cached(key: String): Bitmap? = synchronized(memory) { memory.get(key) }

    suspend fun load(context: Context, key: String, onCached: (Bitmap) -> Unit): Bitmap? {
        val dir = File(context.cacheDir, "favicons")
        val file = File(dir, hash(key) + ".png")
        val disk = withContext(Dispatchers.IO) { runCatching { decode(file.takeIf { it.isFile && it.length() <= 1024 * 1024 }?.readBytes()) }.getOrNull() }
        if (disk != null) {
            synchronized(memory) { memory.put(key, disk) }
            onCached(disk)
            if (System.currentTimeMillis() - file.lastModified() < TTL) return disk
        }
        val deferred = synchronized(inflight) {
            if ((failures[key] ?: 0L) > System.currentTimeMillis()) return disk
            inflight[key] ?: scope.async {
                val result = permits.withPermit { runCatching { fetch(key) }.getOrNull() }
                if (result == null) {
                    synchronized(inflight) { failures[key] = System.currentTimeMillis() + FAILURE_TTL }
                } else {
                    synchronized(memory) { memory.put(key, result) }
                    runCatching {
                        dir.mkdirs()
                        val temp = File.createTempFile(hash(key), ".tmp", dir)
                        try {
                            temp.outputStream().use { result.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            if (!temp.renameTo(file)) temp.copyTo(file, overwrite = true)
                        } finally { temp.delete() }
                        file.setLastModified(System.currentTimeMillis())
                        synchronized(memory) {
                            var size = dir.listFiles()?.filter { it.extension == "png" }?.sumOf { it.length() } ?: 0L
                            dir.listFiles()?.filter { it.extension == "png" }?.sortedBy { it.lastModified() }?.forEach {
                                if (size > LIMIT && it != file) { size -= it.length(); it.delete() }
                            }
                        }
                    }
                }
                result
            }.also { job ->
                inflight[key] = job
                job.invokeOnCompletion { synchronized(inflight) { if (inflight[key] === job) inflight.remove(key) } }
            }
        }
        val result = deferred.await()
        return result ?: disk
    }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private data class Response(val url: URI, val bytes: ByteArray)

    private fun safe(uri: URI): Boolean = runCatching {
        if (uri.scheme?.lowercase(Locale.ROOT) !in listOf("http", "https") || uri.userInfo != null || uri.host.isNullOrBlank()) return false
        val host = uri.host.lowercase(Locale.ROOT)
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return false
        InetAddress.getAllByName(host).all { a ->
            val b = a.address
            !a.isAnyLocalAddress && !a.isLoopbackAddress && !a.isLinkLocalAddress && !a.isSiteLocalAddress && !a.isMulticastAddress &&
                !(b.size == 16 && (b[0].toInt() and 0xfe) == 0xfc) &&
                !(b.size == 4 && ((b[0].toInt() and 255) == 100 && (b[1].toInt() and 255) in 64..127))
        }
    }.getOrDefault(false)

    private fun request(start: URI, max: Int, allowPartial: Boolean = false): Response? {
        var uri = start
        repeat(6) {
            if (!safe(uri)) return null
            val c = (uri.toURL().openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 5000; readTimeout = 5000
                setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; ReminderIcon/1.0)")
                setRequestProperty("Accept", "text/html,image/*;q=0.9,*/*;q=0.1")
                setRequestProperty("Cookie", "")
            }
            try {
                val code = c.responseCode
                if (code in 300..399) {
                    uri = uri.resolve(c.getHeaderField("Location") ?: return null)
                } else {
                    if (code !in 200..299 || (!allowPartial && c.contentLengthLong > max)) return null
                    val out = ByteArrayOutputStream()
                    c.inputStream.use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val n = input.read(buffer); if (n < 0) break
                            if (out.size() + n > max) {
                                if (!allowPartial) return null
                                out.write(buffer, 0, max - out.size())
                                break
                            }
                            out.write(buffer, 0, n)
                            if (allowPartial && out.size() == max) break
                        }
                    }
                    return Response(uri, out.toByteArray())
                }
            } finally { c.disconnect() }
        }
        return null
    }

    private fun fetch(key: String): Bitmap? {
        // A rejected, oversized or timed-out page must not prevent the root icon fallback.
        val page = runCatching { request(URI(key), 512 * 1024, allowPartial = true) }.getOrNull()
        val root = page?.url ?: URI(key)
        val html = page?.bytes?.toString(Charsets.UTF_8).orEmpty()
        val tag = Regex("<\\s*(link|base)\\b[^>]*>", RegexOption.IGNORE_CASE)
        val attr = Regex("([\\w:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))")
        var base = root
        val normal = mutableListOf<Pair<Int, URI>>()
        val apple = mutableListOf<Pair<Int, URI>>()
        for (match in tag.findAll(html)) {
            val attrs = attr.findAll(match.value).associate { m -> m.groupValues[1].lowercase(Locale.ROOT) to android.text.Html.fromHtml(m.groupValues.drop(2).firstOrNull { it.isNotEmpty() }.orEmpty(), 0).toString() }
            val href = attrs["href"] ?: continue
            if (match.groupValues[1].equals("base", true)) { base = runCatching { root.resolve(href) }.getOrDefault(root); continue }
            val rel = attrs["rel"]?.lowercase(Locale.ROOT)?.split(Regex("\\s+")) ?: continue
            val destination = when { "apple-touch-icon" in rel || "apple-touch-icon-precomposed" in rel -> apple; "icon" in rel && "mask-icon" !in rel -> normal; else -> continue }
            val size = Regex("(\\d+)x(\\d+)").find(attrs["sizes"].orEmpty())?.groupValues?.get(1)?.toIntOrNull() ?: 0
            runCatching { destination.add(size to base.resolve(href)) }
        }
        val origin = URI(root.scheme, null, root.host, root.port, "/", null, null)
        val candidates = normal.sortedByDescending { it.first }.map { it.second } + origin.resolve("/favicon.ico") + apple.sortedByDescending { it.first }.map { it.second } + origin.resolve("/apple-touch-icon.png")
        for (candidate in candidates.distinct()) {
            val bitmap = runCatching { decode(request(candidate, 1024 * 1024)?.bytes) }.getOrNull()
            if (bitmap != null) return bitmap
        }
        return null
    }

    suspend fun fetchTitle(rawUrl: String): String? {
        val key = normalized(rawUrl) ?: return null
        titleCache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            permits.withPermit {
                runCatching {
                    val page = request(URI(key), 128 * 1024, allowPartial = true) ?: return@runCatching null
                    val html = page.bytes.toString(Charsets.UTF_8)
                    val match = Regex("<title\\b[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(html)
                        ?: return@runCatching null
                    val decoded = android.text.Html.fromHtml(match.groupValues[1], android.text.Html.FROM_HTML_MODE_LEGACY)
                        .toString().trim().take(500)
                    if (decoded.isNotEmpty()) {
                        titleCache.put(key, decoded)
                        decoded
                    } else null
                }.getOrNull()
            }
        }
    }

    private fun decode(data: ByteArray?): Bitmap? {
        if (data == null || data.isEmpty()) return null
        // ICO files may contain PNG images, which Android can decode independently.
        if (data.size >= 22 && data[0] == 0.toByte() && data[1] == 0.toByte() && data[2] == 1.toByte() && data[3] == 0.toByte()) {
            fun u16(i: Int) = (data[i].toInt() and 255) or ((data[i + 1].toInt() and 255) shl 8)
            fun u32(i: Int) = (u16(i).toLong() or (u16(i + 2).toLong() shl 16))
            val count = minOf(u16(4), (data.size - 6) / 16, 256)
            val entries = (0 until count).sortedByDescending { i ->
                val n = data[6 + i * 16].toInt() and 255
                if (n == 0) 256 else n
            }
            for (i in entries) {
                val entry = 6 + i * 16
                val length = u32(entry + 8); val offset = u32(entry + 12)
                if (length > 0 && offset >= 0 && offset + length <= data.size) {
                    val part = data.copyOfRange(offset.toInt(), (offset + length).toInt())
                    val bitmap = if (part.size >= 8 && part[0] == 0x89.toByte() && part[1] == 0x50.toByte()) decode(part) else decodeIcoDib(part)
                    if (bitmap != null) return bitmap
                }
            }
            return null
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth > 8192 || bounds.outHeight > 8192) return null
        var sample = 1
        while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) sample *= 2
        return BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** ICO commonly embeds a Windows DIB, not a standalone BMP or PNG. */
    private fun decodeIcoDib(data: ByteArray): Bitmap? = runCatching {
        fun u16(i: Int): Int = (data[i].toInt() and 255) or ((data[i + 1].toInt() and 255) shl 8)
        fun i32(i: Int): Int = u16(i) or (u16(i + 2) shl 16)
        if (data.size < 40) return null
        val header = i32(0)
        val width = i32(4)
        val fullHeight = i32(8)
        val bits = u16(14)
        val compression = i32(16)
        if (header < 40 || header > data.size || width !in 1..256 || fullHeight !in 2..512 || fullHeight % 2 != 0 || bits !in listOf(1, 4, 8, 24, 32) || compression != 0) return null
        val height = fullHeight / 2
        val colorsUsed = i32(32)
        val paletteCount = if (bits <= 8) (if (colorsUsed == 0) 1 shl bits else colorsUsed) else 0
        if (paletteCount < 0 || paletteCount > 256) return null
        val pixelOffset = header.toLong() + paletteCount.toLong() * 4
        val rowSize = ((width.toLong() * bits + 31) / 32) * 4
        val maskRowSize = ((width + 31) / 32) * 4
        val maskOffset = pixelOffset + rowSize * height
        if (pixelOffset > data.size || maskOffset > data.size) return null
        val hasMask = maskOffset + maskRowSize.toLong() * height <= data.size
        val pixels = IntArray(width * height)
        var hasAlpha = false
        for (y in 0 until height) for (x in 0 until width) {
            val row = (pixelOffset + (height - 1 - y) * rowSize).toInt()
            val color = when (bits) {
                32 -> { val p = row + x * 4; val a = data[p + 3].toInt() and 255; if (a != 0) hasAlpha = true; (a shl 24) or ((data[p + 2].toInt() and 255) shl 16) or ((data[p + 1].toInt() and 255) shl 8) or (data[p].toInt() and 255) }
                24 -> { val p = row + x * 3; (0xff shl 24) or ((data[p + 2].toInt() and 255) shl 16) or ((data[p + 1].toInt() and 255) shl 8) or (data[p].toInt() and 255) }
                else -> {
                    val value = data[row + x * bits / 8].toInt() and 255
                    val index = (value shr (8 - bits - (x * bits % 8))) and ((1 shl bits) - 1)
                    if (index >= paletteCount) return null
                    val p = header + index * 4
                    (0xff shl 24) or ((data[p + 2].toInt() and 255) shl 16) or ((data[p + 1].toInt() and 255) shl 8) or (data[p].toInt() and 255)
                }
            }
            pixels[y * width + x] = color
        }
        if (bits != 32 || !hasAlpha) {
            for (y in 0 until height) for (x in 0 until width) {
                val masked = hasMask && ((data[(maskOffset + (height - 1 - y) * maskRowSize + x / 8).toInt()].toInt() and 255) and (0x80 shr (x % 8))) != 0
                val index = y * width + x
                pixels[index] = (pixels[index] and 0x00ffffff) or (if (masked) 0 else (0xff shl 24))
            }
        }
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }.getOrNull()
}

@Composable
internal fun ReminderWebsiteIcon(rawUrl: String) {
    val context = LocalContext.current.applicationContext
    val key = remember(rawUrl) { FaviconRepository.normalized(rawUrl) }
    val initial = remember(key) { key?.let { FaviconRepository.cached(it) } }
    var bitmap by remember(key) { mutableStateOf(initial) }
    var animate by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (key != null) {
            do {
                val result = FaviconRepository.load(context, key) { cached -> bitmap = cached }
                if (result != null && result !== bitmap) { animate = bitmap == null; bitmap = result }
                if (result != null) break
                delay(FaviconRepository.FAILURE_TTL + 1000)
            } while (isActive)
        }
    }
    Box(
        Modifier.size(22.dp).clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = bitmap, animationSpec = tween(if (animate) 200 else 0), label = "favicon") { icon ->
            if (icon == null) Icon(Icons.Default.Public, contentDescription = null, tint = Color(0xFF777777), modifier = Modifier.size(16.dp))
            else Image(
                bitmap = icon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
            )
        }
    }
}
