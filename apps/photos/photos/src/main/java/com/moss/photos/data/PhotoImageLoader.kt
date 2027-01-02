package com.moss.photos.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.CancellationSignal
import android.util.Log
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.request.bitmapConfig
import coil3.size.Precision
import coil3.size.Scale
import coil3.video.VideoFrameDecoder
import com.moss.photos.sync.PhotosEngine
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import uniffi.quince_mobile.PSize
import kotlin.coroutines.resume
import kotlin.math.max

data class CloudPicture(
    val rawId: String,
    val size: PSize,
)

/**
 * Local MediaStore thumbnail request backed by Android's native `ContentResolver.loadThumbnail()`
 * (uses hardware/EXIF pre-generated MediaStore thumbnails — 20x–50x faster than decoding 50MP HEIC/JPEG streams).
 */
data class LocalThumbPicture(
    val assetId: String,
    val uri: Uri,
    val sizePx: Int,
)

object PhotoImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    private const val TAG = "PhotoImageLoader"
    private const val LINK_PREFETCH_TTL_MS = 40L * 60L * 1000L
    private const val MISSING_COOLDOWN_MS = 20_000L
    private const val AUTH_REFRESH_COOLDOWN_MS = 15_000L
    private const val MAX_PENDING_PREFETCH_IDS = 300

    private val FETCHING: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(10)
    private val PREFETCH_FETCHING: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2)
    private val LINKS_DISPATCHER: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val DECODING: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(6)
    private val PREFETCH_SCOPE = CoroutineScope(SupervisorJob() + LINKS_DISPATCHER)

    // Separate concurrency budgets so lookahead prefetch can NEVER starve visible tiles.
    private val VISIBLE_CLOUD_SEM = Semaphore(8)
    private val PREFETCH_CLOUD_SEM = Semaphore(2)
    private val FILE_LOCKS = ConcurrentHashMap<String, Mutex>()
    private val HASH_CACHE = ConcurrentHashMap<String, String>()
    private val KNOWN_CACHED_KEYS = ConcurrentHashMap<String, Boolean>()
    private val MISSING_UNTIL_MS = ConcurrentHashMap<String, Long>()

    private val LINK_PREFETCH_AT = ConcurrentHashMap<String, Long>()
    private val ACTIVE_PREFETCH_WAITERS = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val PENDING_LOCK = Any()
    private val PENDING_PREFETCH_IDS = LinkedHashSet<String>()
    private val DRAIN_SCHEDULED = AtomicBoolean(false)
    private val PREFETCH_BACKOFF_UNTIL_MS = AtomicLong(0L)
    private val PREFETCH_CONSECUTIVE_ERRORS = AtomicInteger(0)

    private val SESSION_REFRESH_MUTEX = Mutex()
    private val LAST_AUTH_REFRESH_MS = AtomicLong(0L)

    private val activeCounter = AtomicInteger(0)
    private val failedCounter = AtomicInteger(0)
    private val _activeCloudDownloads = MutableStateFlow(0)
    val activeCloudDownloads: StateFlow<Int> = _activeCloudDownloads.asStateFlow()
    private val _failedCloudDownloads = MutableStateFlow(0)
    val failedCloudDownloads: StateFlow<Int> = _failedCloudDownloads.asStateFlow()
    private val _prefetchInFlight = MutableStateFlow(false)
    val prefetchInFlight: StateFlow<Boolean> = _prefetchInFlight.asStateFlow()
    private val _lastCloudError = MutableStateFlow<String?>(null)
    val lastCloudError: StateFlow<String?> = _lastCloudError.asStateFlow()

    fun clearMissingKey(rawId: String, size: PSize) {
        val k = key(rawId, size)
        MISSING_UNTIL_MS.remove(k)
        if (size == PSize.FULL) {
            KNOWN_CACHED_KEYS.remove(k)
        }
    }

    fun resetErrorCount() {
        failedCounter.set(0)
        _failedCloudDownloads.value = 0
        _lastCloudError.value = null
        MISSING_UNTIL_MS.clear()
        PREFETCH_BACKOFF_UNTIL_MS.set(0L)
        PREFETCH_CONSECUTIVE_ERRORS.set(0)
    }

    private val MEMORY_CAP = (Runtime.getRuntime().maxMemory() / 4).coerceIn(48L shl 20, 160L shl 20)

    fun get(context: Context): ImageLoader = instance ?: synchronized(this) {
        instance ?: build(context.applicationContext).also { instance = it }
    }

    private fun build(app: Context): ImageLoader = ImageLoader.Builder(app)
        .decoderCoroutineContext(DECODING)
        .fetcherCoroutineContext(FETCHING)
        .components {
            add(Keyer<CloudPicture> { p, _ -> key(p.rawId, p.size) })
            add(Fetcher.Factory<CloudPicture> { p, _, _ -> CloudFetcher(p, app) })
            add(Keyer<LocalThumbPicture> { p, _ -> "local_grid:${p.assetId}:${p.sizePx}" })
            add(Fetcher.Factory<LocalThumbPicture> { p, _, _ -> LocalThumbFetcher(p, app) })
            add(VideoFrameDecoder.Factory())
        }
        .memoryCache { MemoryCache.Builder().maxSizeBytes(MEMORY_CAP).build() }
        .diskCache {
            DiskCache.Builder()
                .directory(File(app.cacheDir, "coil_thumb_cache").toOkioPath())
                .maxSizeBytes(120L shl 20)
                .build()
        }
        .build()

    fun key(rawId: String, size: PSize): String = "cloud:${size.name}:$rawId"

    private fun hashFor(rawId: String): String {
        HASH_CACHE[rawId]?.let { return it }
        val h = sha256Hex(rawId).take(32)
        if (HASH_CACHE.size < 20_000) HASH_CACHE[rawId] = h
        return h
    }

    fun cachedFile(context: Context, rawId: String, size: PSize): File =
        File(context.cacheDir, "photos/${size.name.lowercase()}/${hashFor(rawId)}")

    /** Zero-IO RAM-only hint used on the UI thread to skip unnecessary prefetch submissions. */
    fun isKnownCachedInMemory(rawId: String, size: PSize): Boolean =
        KNOWN_CACHED_KEYS[key(rawId, size)] == true

    fun hasCachedFile(context: Context, rawId: String, size: PSize): Boolean {
        val k = key(rawId, size)
        if (KNOWN_CACHED_KEYS[k] == true) return true
        val file = cachedFile(context, rawId, size)
        val ok = file.exists() && file.length() > 0L
        if (ok) {
            if (KNOWN_CACHED_KEYS.size < 25_000) KNOWN_CACHED_KEYS[k] = true
        }
        return ok
    }

    private fun isAuthError(message: String?): Boolean {
        val m = message?.lowercase() ?: return false
        return m.contains("401") || m.contains("421") || m.contains("reauth") ||
            m.contains("sign in") || m.contains("lapsed") || m.contains("session") ||
            m.contains("authentication")
    }

    private suspend fun refreshSessionIfNeeded(context: Context): Boolean {
        val now = System.currentTimeMillis()
        val last = LAST_AUTH_REFRESH_MS.get()
        if (now - last < AUTH_REFRESH_COOLDOWN_MS) return false
        return SESSION_REFRESH_MUTEX.withLock {
            val check = System.currentTimeMillis()
            if (check - LAST_AUTH_REFRESH_MS.get() < AUTH_REFRESH_COOLDOWN_MS) return@withLock false
            LAST_AUTH_REFRESH_MS.set(check)
            runCatching {
                val state = PhotosEngine.ensureSession(context.applicationContext)
                Log.i(TAG, "refreshSessionIfNeeded -> $state")
                LINK_PREFETCH_AT.clear()
                MISSING_UNTIL_MS.clear()
                true
            }.onFailure { err ->
                Log.w(TAG, "refreshSessionIfNeeded failed: ${err.message}")
            }.getOrDefault(false)
        }
    }

    /**
     * Enqueues CloudKit batch link resolution on an app-scoped background drainer.
     * Decoupled from UI `collectLatest` cancellation so fast scrolling NEVER wedges
     * the link mutex or discards completed batch links.
     */
    fun schedulePrefetchCloudLinks(context: Context, rawIds: List<String>) {
        if (rawIds.isEmpty()) return
        val appCtx = context.applicationContext
        val now = System.currentTimeMillis()
        synchronized(PENDING_LOCK) {
            // Prioritize latest visible IDs at the front, evicting oldest beyond cap.
            val freshBatch = ArrayList<String>(rawIds.size)
            for (id in rawIds) {
                if (KNOWN_CACHED_KEYS[key(id, PSize.THUMB)] == true) continue
                val ts = LINK_PREFETCH_AT[id]
                if (ts != null && (now - ts) < LINK_PREFETCH_TTL_MS) continue
                freshBatch.add(id)
            }
            if (freshBatch.isEmpty()) return
            for (id in freshBatch) PENDING_PREFETCH_IDS.remove(id)
            val combined = ArrayList<String>(freshBatch.size + PENDING_PREFETCH_IDS.size)
            combined.addAll(freshBatch)
            combined.addAll(PENDING_PREFETCH_IDS)
            PENDING_PREFETCH_IDS.clear()
            val keep = minOf(combined.size, MAX_PENDING_PREFETCH_IDS)
            for (i in 0 until keep) PENDING_PREFETCH_IDS.add(combined[i])
        }
        if (DRAIN_SCHEDULED.compareAndSet(false, true)) {
            PREFETCH_SCOPE.launch { drainPendingLinks(appCtx) }
        }
    }

    suspend fun prefetchCloudLinks(context: Context, rawIds: List<String>) {
        schedulePrefetchCloudLinks(context, rawIds)
    }

    private suspend fun drainPendingLinks(appCtx: Context) {
        try {
            while (true) {
                val backoffUntil = PREFETCH_BACKOFF_UNTIL_MS.get()
                val waitMs = backoffUntil - System.currentTimeMillis()
                if (waitMs > 0L) {
                    delay(waitMs.coerceAtMost(4_000L))
                }
                val chunk = synchronized(PENDING_LOCK) {
                    if (PENDING_PREFETCH_IDS.isEmpty()) return@synchronized emptyList()
                    val now = System.currentTimeMillis()
                    val picked = ArrayList<String>(100)
                    val it = PENDING_PREFETCH_IDS.iterator()
                    while (it.hasNext() && picked.size < 100) {
                        val id = it.next()
                        it.remove()
                        val ts = LINK_PREFETCH_AT[id]
                        val freshLink = ts != null && (now - ts) < LINK_PREFETCH_TTL_MS
                        if (!freshLink && !hasCachedFile(appCtx, id, PSize.THUMB)) {
                            picked.add(id)
                        }
                    }
                    picked
                }
                if (chunk.isEmpty()) {
                    val more = synchronized(PENDING_LOCK) { PENDING_PREFETCH_IDS.isNotEmpty() }
                    if (!more) break
                    continue
                }

                _prefetchInFlight.value = true
                val flight = CompletableDeferred<Unit>()
                chunk.forEach { ACTIVE_PREFETCH_WAITERS[it] = flight }
                val t0 = System.currentTimeMillis()
                try {
                    val resolvedIds = PhotosEngine.photoLinksPrefetch(appCtx, chunk)
                    val markAt = System.currentTimeMillis()
                    // ONLY stamp IDs actually resolved by Apple so unresolved IDs never get poisoned for 40m!
                    resolvedIds.forEach { LINK_PREFETCH_AT[it] = markAt }
                    val resolvedSet = resolvedIds.toHashSet()
                    chunk.forEach { id ->
                        if (id !in resolvedSet) {
                            MISSING_UNTIL_MS[key(id, PSize.THUMB)] = markAt + MISSING_COOLDOWN_MS
                        }
                    }
                    if (resolvedIds.isNotEmpty()) {
                        PREFETCH_CONSECUTIVE_ERRORS.set(0)
                        PREFETCH_BACKOFF_UNTIL_MS.set(0L)
                        _lastCloudError.value = null
                    }
                    Log.i(
                        TAG,
                        "prefetchCloudLinks req=${chunk.size} resolved=${resolvedIds.size} elapsedMs=${markAt - t0}",
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    val msg = e.message ?: "无法获取 iCloud 下载链接"
                    Log.w(TAG, "prefetchCloudLinks req=${chunk.size} failed: $msg")
                    _lastCloudError.value = msg
                    if (isAuthError(msg)) {
                        refreshSessionIfNeeded(appCtx)
                    } else {
                        val errs = PREFETCH_CONSECUTIVE_ERRORS.incrementAndGet()
                        val backoff = (2_000L shl (errs - 1).coerceAtMost(3)).coerceAtMost(15_000L)
                        PREFETCH_BACKOFF_UNTIL_MS.set(System.currentTimeMillis() + backoff)
                    }
                } finally {
                    chunk.forEach { ACTIVE_PREFETCH_WAITERS.remove(it, flight) }
                    flight.complete(Unit)
                }
            }
        } finally {
            _prefetchInFlight.value = false
            DRAIN_SCHEDULED.set(false)
            val recheck = synchronized(PENDING_LOCK) { PENDING_PREFETCH_IDS.isNotEmpty() }
            if (recheck && DRAIN_SCHEDULED.compareAndSet(false, true)) {
                PREFETCH_SCOPE.launch { drainPendingLinks(appCtx) }
            }
        }
    }

    suspend fun fetchCloudFile(
        context: Context,
        rawId: String,
        size: PSize,
        isVideo: Boolean = false,
        lowPriority: Boolean = false,
    ): File? {
        val appCtx = context.applicationContext
        val cacheKey = key(rawId, size)
        val file = cachedFile(appCtx, rawId, size)
        if (KNOWN_CACHED_KEYS[cacheKey] == true && file.exists() && file.length() > 0L) return file
        if (file.exists() && file.length() > 0L) {
            KNOWN_CACHED_KEYS[cacheKey] = true
            return file
        }
        val missingUntil = MISSING_UNTIL_MS[cacheKey]
        if (!isVideo && lowPriority && missingUntil != null && System.currentTimeMillis() < missingUntil) {
            return null
        }

        // Briefly coalesce behind an active batch links lookup so cold starts don't stampede CloudKit.
        if (!isVideo) {
            ACTIVE_PREFETCH_WAITERS[rawId]?.let { waiter ->
                withTimeoutOrNull(3_000L) { waiter.await() }
            }
        }
        currentCoroutineContext().ensureActive()

        val sem = if (lowPriority && !isVideo) PREFETCH_CLOUD_SEM else VISIBLE_CLOUD_SEM
        val dispatcher = when {
            isVideo -> Dispatchers.IO
            lowPriority -> PREFETCH_FETCHING
            else -> FETCHING
        }
        val fileMutex = FILE_LOCKS.computeIfAbsent(cacheKey) { Mutex() }

        return sem.withPermit {
            currentCoroutineContext().ensureActive()
            fileMutex.withLock {
                currentCoroutineContext().ensureActive()
                if (file.exists() && file.length() > 0L) {
                    KNOWN_CACHED_KEYS[cacheKey] = true
                    return@withLock file
                }
                val maxAttempts = if (lowPriority) 1 else 3
                var refreshedOnce = false
                for (attempt in 0 until maxAttempts) {
                    currentCoroutineContext().ensureActive()
                    val result = withContext(dispatcher) {
                        val curActive = activeCounter.incrementAndGet()
                        _activeCloudDownloads.value = curActive
                        val t0 = System.currentTimeMillis()
                        try {
                            val ok = PhotosEngine.photoFile(appCtx, rawId, size, file.path)
                            val elapsed = System.currentTimeMillis() - t0
                            if (!ok || elapsed >= 1_200L) {
                                Log.i(TAG, "photoFile size=${size.name} ok=$ok lowPrio=$lowPriority try=$attempt elapsedMs=$elapsed")
                            }
                            Result.success(ok)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            Log.w(TAG, "photoFile size=${size.name} try=$attempt failed after ${System.currentTimeMillis() - t0}ms: ${e.message}")
                            Result.failure(e)
                        } finally {
                            _activeCloudDownloads.value = activeCounter.decrementAndGet().coerceAtLeast(0)
                        }
                    }

                    if (result.isSuccess) {
                        val ok = result.getOrDefault(false)
                        if (ok && file.exists() && file.length() > 0L) {
                            KNOWN_CACHED_KEYS[cacheKey] = true
                            MISSING_UNTIL_MS.remove(cacheKey)
                            _lastCloudError.value = null
                            return@withLock file
                        }
                        // Apple genuinely has no rendition of this size (or returned empty).
                        MISSING_UNTIL_MS[cacheKey] = System.currentTimeMillis() + MISSING_COOLDOWN_MS
                        if (!lowPriority) {
                            _failedCloudDownloads.value = failedCounter.incrementAndGet()
                        }
                        return@withLock null
                    }

                    val err = result.exceptionOrNull()
                    val msg = err?.message ?: "从 iCloud 下载失败"
                    if (isAuthError(msg) && !refreshedOnce) {
                        refreshedOnce = true
                        refreshSessionIfNeeded(appCtx)
                        continue
                    }
                    if (attempt + 1 < maxAttempts) {
                        delay(if (attempt == 0) 400L else 1_200L)
                        continue
                    }
                    if (!lowPriority) {
                        _failedCloudDownloads.value = failedCounter.incrementAndGet()
                        _lastCloudError.value = msg
                    }
                    MISSING_UNTIL_MS[cacheKey] = System.currentTimeMillis() + MISSING_COOLDOWN_MS
                    return@withLock null
                }
                null
            }
        }
    }

    fun clearMemory() {
        instance?.memoryCache?.clear()
        MicroThumbCache.clear()
    }

    private class LocalThumbFetcher(
        private val picture: LocalThumbPicture,
        private val context: Context,
    ) : Fetcher {
        override suspend fun fetch(): FetchResult {
            val bitmap = loadLocalThumbnailFast(context, picture.uri, picture.sizePx, preferRgb565 = picture.sizePx <= 360)
                ?: throw IOException("Unable to load local thumbnail for ${picture.uri}")
            GridThumbPool.put(picture.assetId, bitmap)
            return ImageFetchResult(
                image = bitmap.asImage(),
                isSampled = true,
                dataSource = DataSource.DISK,
            )
        }
    }

    private class CloudFetcher(
        private val picture: CloudPicture,
        private val context: Context,
    ) : Fetcher {
        override suspend fun fetch(): FetchResult {
            val existed = hasCachedFile(context, picture.rawId, picture.size)
            val file = fetchCloudFile(context, picture.rawId, picture.size)
                ?: throw IOException("Cloud photo ${picture.rawId} (${picture.size}) unavailable")
            return SourceFetchResult(
                source = ImageSource(file.toOkioPath(), FileSystem.SYSTEM),
                mimeType = null,
                dataSource = if (existed) DataSource.DISK else DataSource.NETWORK,
            )
        }
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Zero-copy in-memory ImageBitmap reference pool for sharp 256px/720px grid tiles.
 * Shares the exact same underlying Android Bitmap instances already held by Coil's MemoryCache,
 * guaranteeing instant O(1) Frame-0 hits during continuous pinch-to-zoom morphs without key mismatches.
 */
object GridThumbPool {
    private val cache = object : LruCache<String, ImageBitmap>(256) {}

    fun put(assetId: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(assetId, bitmap.asImageBitmap())
        }
    }

    fun get(assetId: String): ImageBitmap? = cache.get(assetId)

    fun clear() {
        cache.evictAll()
    }
}

/**
 * Ultra-fast native local thumbnail loader using Android API 29+ `ContentResolver.loadThumbnail()`
 * with cooperative coroutine cancellation and safe BitmapFactory fallback.
 */
internal suspend fun loadLocalThumbnailFast(
    context: Context,
    uri: Uri,
    sizePx: Int,
    preferRgb565: Boolean,
): Bitmap? = withContext(Dispatchers.IO) {
    val signal = CancellationSignal()
    suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { signal.cancel() }
        val bmp = try {
            val raw = context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), signal)
            val isHardware = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                raw.config == Bitmap.Config.HARDWARE
            val targetConfig = when {
                preferRgb565 && !raw.hasAlpha() -> Bitmap.Config.RGB_565
                isHardware -> Bitmap.Config.ARGB_8888
                else -> null
            }
            if (targetConfig != null && raw.config != targetConfig) {
                val converted = raw.copy(targetConfig, false)
                if (converted != null) {
                    raw.recycle()
                    converted
                } else if (isHardware) {
                    // Never leak a HARDWARE bitmap that would turn black in software Canvas draws.
                    raw.recycle()
                    decodeLocalFallback(context, uri, sizePx, preferRgb565)
                } else {
                    raw
                }
            } else {
                raw
            }
        } catch (_: android.os.OperationCanceledException) {
            null
        } catch (_: Throwable) {
            decodeLocalFallback(context, uri, sizePx, preferRgb565)
        }
        if (cont.isActive) cont.resume(bmp)
    }
}

private fun decodeLocalFallback(
    context: Context,
    uri: Uri,
    sizePx: Int,
    preferRgb565: Boolean,
): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val minDim = minOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (minDim / (sample * 2) >= sizePx) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = if (preferRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
    }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()

/**
 * High-speed two-tier (RAM LRU + raw RGB_565 Disk) micro-thumbnail cache powering 15-column and 30-column
 * Canvas-batched `DensePhotoRow` scrolling and pinch-to-zoom morphs at locked 120fps with zero white flashes.
 *
 * - Each tile is center-cropped to 48x48 RGB_565 = exactly 4,608 bytes (~4.5 KB).
 * - 48 MB RAM LRU holds ~10,400 micro-thumbnails simultaneously in memory.
 * - Cached shard dirs & ThreadLocal I/O buffer eliminate syscall & GC churn during fast flings.
 */
object MicroThumbCache {
    private const val MICRO_PX = 48
    private const val RAW_BYTES = MICRO_PX * MICRO_PX * 2
    private val DISPATCHER: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(8)
    private val PREFETCH_DISPATCHER: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2)
    private val SHARED_SCOPE = CoroutineScope(SupervisorJob() + DISPATCHER)
    private val RAW_BUF = ThreadLocal.withInitial { ByteArray(RAW_BYTES) }

    // Capacity measured in KB; 48 MB holds ~10,400 48x48 RGB_565 micro thumbnails in RAM.
    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return max(1, (value.width * value.height * 2) / 1024)
        }
    }

    // Batched contiguous RGB_565 row strips for 30-column Canvas drawing (1 GPU draw per row instead of 30).
    // Xiaomi 15 shows ~67 rows per screen at 30 cols; 36px height (1080x36 RGB_565 ≈ 76 KB/row)
    // lets 256 strips hold ~3.8 full screens in RAM (~19 MB) with zero LRU thrash!
    private const val STRIP_TILE_PX = 36
    private val rowStripCache = object : LruCache<String, ImageBitmap>(256) {}

    private val inFlight = ConcurrentHashMap<String, Deferred<ImageBitmap?>>()
    private val shardDirs = arrayOfNulls<File>(256)

    @Volatile
    private var diskDir: File? = null

    private fun getDiskDir(context: Context): File {
        diskDir?.let { return it }
        val dir = File(context.applicationContext.cacheDir, "micro_thumbs_rgb565_48")
        if (!dir.exists()) dir.mkdirs()
        diskDir = dir
        return dir
    }

    private fun diskFileFor(context: Context, assetId: String): File {
        val h1 = assetId.hashCode()
        val h2 = assetId.reversed().hashCode()
        val shardIdx = h1 and 0xFF
        val shardDir = shardDirs[shardIdx] ?: synchronized(shardDirs) {
            shardDirs[shardIdx] ?: File(getDiskDir(context), "%02x".format(shardIdx)).also {
                if (!it.exists()) it.mkdirs()
                shardDirs[shardIdx] = it
            }
        }
        val name = "${Integer.toHexString(h1)}_${assetId.length}_${Integer.toHexString(h2)}.raw"
        return File(shardDir, name)
    }

    fun getCached(assetId: String): ImageBitmap? = cache.get(assetId)

    fun getCachedRowStrip(rowKey: String): ImageBitmap? = rowStripCache.get(rowKey)

    fun buildAndCacheRowStrip(rowKey: String, columns: Int, tiles: Array<ImageBitmap?>): ImageBitmap? {
        rowStripCache.get(rowKey)?.let { return it }
        if (tiles.isEmpty() || columns <= 0) return null
        // Only bake full-row strips once every tile in the row is available in RAM.
        if (tiles.any { it == null }) return null
        return runCatching {
            val stripW = columns * STRIP_TILE_PX
            val out = Bitmap.createBitmap(stripW, STRIP_TILE_PX, Bitmap.Config.RGB_565)
            val canvas = android.graphics.Canvas(out)
            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            val srcRect = android.graphics.Rect()
            val dstRect = android.graphics.Rect(0, 0, STRIP_TILE_PX, STRIP_TILE_PX)
            for (i in tiles.indices) {
                val img = tiles[i] ?: continue
                val bmp = img.asAndroidBitmap()
                if (bmp.isRecycled) return null
                val bw = bmp.width
                val bh = bmp.height
                val side = minOf(bw, bh).coerceAtLeast(1)
                val sx = (bw - side) / 2
                val sy = (bh - side) / 2
                srcRect.set(sx, sy, sx + side, sy + side)
                dstRect.set(i * STRIP_TILE_PX, 0, (i + 1) * STRIP_TILE_PX, STRIP_TILE_PX)
                canvas.drawBitmap(bmp, srcRect, dstRect, paint)
            }
            out.asImageBitmap().also { rowStripCache.put(rowKey, it) }
        }.getOrNull()
    }

    fun clear() {
        cache.evictAll()
        rowStripCache.evictAll()
        GridThumbPool.clear()
    }

    private fun readRawFromDisk(file: File): ImageBitmap? {
        if (!file.exists() || file.length() != RAW_BYTES.toLong()) return null
        return runCatching {
            val bytes = RAW_BUF.get() ?: ByteArray(RAW_BYTES)
            file.inputStream().use { input ->
                var off = 0
                while (off < RAW_BYTES) {
                    val n = input.read(bytes, off, RAW_BYTES - off)
                    if (n <= 0) return null
                    off += n
                }
            }
            val bmp = Bitmap.createBitmap(MICRO_PX, MICRO_PX, Bitmap.Config.RGB_565)
            bmp.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
            bmp.asImageBitmap()
        }.getOrNull()
    }

    private fun writeRawToDisk(file: File, bmp: Bitmap) {
        runCatching {
            val bytes = RAW_BUF.get() ?: ByteArray(RAW_BYTES)
            val buf = ByteBuffer.wrap(bytes)
            buf.clear()
            bmp.copyPixelsToBuffer(buf)
            file.outputStream().use { it.write(bytes) }
        }
    }

    private fun cropScaleToMicroRgb565(src: Bitmap): Bitmap {
        val isHardware = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            src.config == Bitmap.Config.HARDWARE
        val softwareSrc = if (isHardware) {
            src.copy(Bitmap.Config.ARGB_8888, false) ?: src
        } else {
            src
        }
        return try {
            val sw = softwareSrc.width
            val sh = softwareSrc.height
            val side = minOf(sw, sh).coerceAtLeast(1)
            val sx = (sw - side) / 2
            val sy = (sh - side) / 2
            val out = Bitmap.createBitmap(MICRO_PX, MICRO_PX, Bitmap.Config.RGB_565)
            val canvas = android.graphics.Canvas(out)
            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                softwareSrc,
                android.graphics.Rect(sx, sy, sx + side, sy + side),
                android.graphics.Rect(0, 0, MICRO_PX, MICRO_PX),
                paint,
            )
            out
        } finally {
            if (softwareSrc !== src) softwareSrc.recycle()
        }
    }

    suspend fun getOrLoad(context: Context, asset: PhotoAsset, lowPriority: Boolean = false): ImageBitmap? {
        cache.get(asset.id)?.let { return it }
        val appCtx = context.applicationContext

        // 1. Check fast raw RGB_565 disk cache on IO before allocating shared in-flight jobs.
        val diskHit = withContext(if (lowPriority) PREFETCH_DISPATCHER else DISPATCHER) {
            val diskFile = diskFileFor(appCtx, asset.id)
            readRawFromDisk(diskFile)?.also { cache.put(asset.id, it) }
        }
        if (diskHit != null) return diskHit

        // 2. Deduplicate expensive thumbnail decode / iCloud download across callers without
        //    letting one scrolled-off row's cancellation kill another visible row's await().
        val existing = inFlight[asset.id]
        if (existing != null && existing.isActive) {
            return existing.await()
        }
        val dispatcher = if (lowPriority) PREFETCH_DISPATCHER else DISPATCHER
        var createdRef: Deferred<ImageBitmap?>? = null
        val job = SHARED_SCOPE.async(dispatcher, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                val diskFile = diskFileFor(appCtx, asset.id)
                readRawFromDisk(diskFile)?.let { cachedImg ->
                    cache.put(asset.id, cachedImg)
                    return@async cachedImg
                }
                val decoded = when (asset.source) {
                    PhotoSource.LOCAL -> {
                        val uri = asset.localUri ?: return@async null
                        loadLocalThumbnailFast(appCtx, uri, 96, preferRgb565 = true)
                    }
                    PhotoSource.ICLOUD -> {
                        val file = PhotoImageLoader.fetchCloudFile(
                            context = appCtx,
                            rawId = asset.rawId,
                            size = PSize.THUMB,
                            lowPriority = lowPriority,
                        ) ?: return@async null
                        decodeFileMicro(file, 96)
                    }
                } ?: return@async null

                val micro = cropScaleToMicroRgb565(decoded)
                if (micro !== decoded) decoded.recycle()
                writeRawToDisk(diskFile, micro)
                val img = micro.asImageBitmap()
                cache.put(asset.id, img)
                img
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            } finally {
                createdRef?.let { inFlight.remove(asset.id, it) }
            }
        }
        createdRef = job
        val prev = inFlight.putIfAbsent(asset.id, job)
        return if (prev != null && prev.isActive) {
            job.cancel()
            prev.await()
        } else {
            job.start()
            job.await()
        }
    }

    /**
     * Loads all micro-thumbnails for a dense row in minimal coroutines & invalidations:
     * 1. Reads all already-cached raw RGB_565 disk hits sequentially in ONE IO block (zero fanout!).
     * 2. If `rowKey != null` and the full row is ready, bakes the single GPU row strip on IO before notifying.
     * 3. Only fans out concurrent `getOrLoad` for tiles genuinely missing from disk.
     */
    suspend fun loadRowBatch(
        context: Context,
        rowAssets: List<PhotoAsset>,
        target: Array<ImageBitmap?>,
        rowKey: String? = null,
        columns: Int = 0,
        bakeStrip: Boolean = false,
        onStripReady: ((ImageBitmap) -> Unit)? = null,
        onBatchReady: () -> Unit,
    ) {
        if (rowAssets.isEmpty()) return
        if (bakeStrip && rowKey != null) {
            rowStripCache.get(rowKey)?.let {
                onStripReady?.invoke(it)
                return
            }
        }
        val appCtx = context.applicationContext
        val missingFromDisk = withContext(DISPATCHER) {
            val stillMissing = ArrayList<Int>(rowAssets.size)
            var loadedAny = false
            for (i in rowAssets.indices) {
                if (target[i] != null) continue
                val asset = rowAssets[i]
                val ram = cache.get(asset.id)
                if (ram != null) {
                    target[i] = ram
                    loadedAny = true
                    continue
                }
                val diskHit = readRawFromDisk(diskFileFor(appCtx, asset.id))
                if (diskHit != null) {
                    cache.put(asset.id, diskHit)
                    target[i] = diskHit
                    loadedAny = true
                } else {
                    stillMissing.add(i)
                }
            }
            if (stillMissing.isEmpty() && bakeStrip && rowKey != null) {
                buildAndCacheRowStrip(rowKey, columns, target)?.let { return@withContext emptyList<Int>() to it }
            }
            if (loadedAny && stillMissing.isNotEmpty()) {
                // Return signal via negative sentinel isn't needed; notify once after disk pass below.
            }
            stillMissing to null
        }
        val (remaining, bakedFromDisk) = missingFromDisk
        if (bakedFromDisk != null) {
            onStripReady?.invoke(bakedFromDisk)
            onBatchReady()
            return
        }
        if (remaining.isEmpty()) {
            onBatchReady()
            return
        }
        // Paint any disk/RAM hits immediately if we still need network/MediaStore decodes for a few tiles.
        if (remaining.size < rowAssets.size) {
            onBatchReady()
        }
        coroutineScope {
            var dirty = 0
            val notifyThreshold = if (remaining.size >= 15) 16 else 8
            val jobs = remaining.map { idx ->
                launch(DISPATCHER) {
                    val bmp = getOrLoad(appCtx, rowAssets[idx], lowPriority = false)
                    if (bmp != null) {
                        target[idx] = bmp
                        val shouldNotify = synchronized(target) {
                            dirty++
                            if (dirty >= notifyThreshold) {
                                dirty = 0
                                true
                            } else false
                        }
                        if (shouldNotify) onBatchReady()
                    }
                }
            }
            jobs.forEach { it.join() }
            if (bakeStrip && rowKey != null) {
                val strip = withContext(DISPATCHER) {
                    buildAndCacheRowStrip(rowKey, columns, target)
                }
                if (strip != null) {
                    onStripReady?.invoke(strip)
                    onBatchReady()
                    return@coroutineScope
                }
            }
            if (dirty > 0) {
                onBatchReady()
            }
        }
    }

    /**
     * Prefetches a range of assets into RAM/disk ahead of the visible viewport.
     */
    suspend fun prefetchRange(
        context: Context,
        assets: List<PhotoAsset>,
        startIndex: Int,
        endIndex: Int,
        lowPriority: Boolean = true,
    ) {
        if (assets.isEmpty()) return
        val lo = startIndex.coerceIn(0, assets.lastIndex)
        val hi = endIndex.coerceIn(lo, assets.lastIndex)
        val missing = ArrayList<PhotoAsset>(hi - lo + 1)
        for (i in lo..hi) {
            val a = assets[i]
            if (cache.get(a.id) == null) missing.add(a)
        }
        if (missing.isEmpty()) return
        coroutineScope {
            missing.forEach { asset ->
                launch(if (lowPriority) PREFETCH_DISPATCHER else DISPATCHER) {
                    getOrLoad(context, asset, lowPriority = lowPriority)
                }
            }
        }
    }

    private fun decodeFileMicro(file: File, targetPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val minDim = minOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (minDim / (sample * 2) >= targetPx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.path, opts)
    }.getOrNull()
}

/**
 * Canonical grid thumbnail size buckets so pinching between 3 and 5 columns
 * shares 100% of the same memory cache entry (ZERO reload, ZERO flash).
 */
fun canonicalGridThumbPx(px: Int): Int = when {
    px <= 360 -> 256
    else -> 720
}

fun localThumbCacheKey(assetId: String, px: Int): String =
    "local_grid:$assetId:${canonicalGridThumbPx(px)}"

/**
 * Synchronous zero-alloc RAM bitmap lookup for the Apple Photos pinch-to-zoom morph overlay.
 */
fun getCachedGridImageBitmap(context: Context, asset: PhotoAsset): ImageBitmap? {
    GridThumbPool.get(asset.id)?.let { return it }
    val memCache = PhotoImageLoader.get(context).memoryCache
    if (memCache != null) {
        if (asset.source == PhotoSource.ICLOUD) {
            val key = MemoryCache.Key(PhotoImageLoader.key(asset.rawId, PSize.THUMB))
            (memCache[key]?.image as? coil3.BitmapImage)?.bitmap?.let { return it.asImageBitmap() }
        } else {
            val k256 = MemoryCache.Key("local_grid:${asset.id}:256")
            (memCache[k256]?.image as? coil3.BitmapImage)?.bitmap?.let { return it.asImageBitmap() }
            val k720 = MemoryCache.Key("local_grid:${asset.id}:720")
            (memCache[k720]?.image as? coil3.BitmapImage)?.bitmap?.let { return it.asImageBitmap() }
        }
    }
    return MicroThumbCache.getCached(asset.id)
}

fun buildAssetThumbRequest(context: Context, asset: PhotoAsset, px: Int): ImageRequest {
    val bucketPx = canonicalGridThumbPx(px)
    return if (asset.source == PhotoSource.ICLOUD) {
        val key = PhotoImageLoader.key(asset.rawId, PSize.THUMB)
        ImageRequest.Builder(context)
            .data(CloudPicture(asset.rawId, PSize.THUMB))
            .size(bucketPx)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .memoryCacheKey(key)
            .placeholderMemoryCacheKey(key)
            .build()
    } else {
        val key = "local_grid:${asset.id}:$bucketPx"
        val fallbackGridKey = "local_grid:${asset.id}:256"
        ImageRequest.Builder(context)
            .data(
                if (asset.localUri != null) {
                    LocalThumbPicture(asset.id, asset.localUri, bucketPx)
                } else {
                    Uri.EMPTY
                },
            )
            .size(bucketPx)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .bitmapConfig(if (bucketPx <= 360) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
            .memoryCacheKey(key)
            .placeholderMemoryCacheKey(fallbackGridKey)
            .build()
    }
}

@Composable
fun rememberAssetThumbRequest(asset: PhotoAsset, px: Int): ImageRequest {
    val context = LocalContext.current
    val bucketPx = canonicalGridThumbPx(px)
    return remember(asset.id, bucketPx) {
        buildAssetThumbRequest(context, asset, bucketPx)
    }
}

@Composable
fun rememberAssetFullRequest(asset: PhotoAsset, px: Int, sourceThumbPx: Int = 256): ImageRequest {
    val context = LocalContext.current
    return remember(asset.id, px, sourceThumbPx) {
        val sizePx = px.coerceAtMost(2048)
        if (asset.source == PhotoSource.ICLOUD) {
            ImageRequest.Builder(context)
                .data(CloudPicture(asset.rawId, PSize.FULL))
                .size(sizePx)
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .memoryCacheKey(PhotoImageLoader.key(asset.rawId, PSize.FULL))
                .placeholderMemoryCacheKey(PhotoImageLoader.key(asset.rawId, PSize.THUMB))
                .build()
        } else {
            val thumbKey = localThumbCacheKey(asset.id, sourceThumbPx)
            ImageRequest.Builder(context)
                .data(asset.localUri ?: Uri.EMPTY)
                .size(sizePx)
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .memoryCacheKey("local_full:${asset.id}:$sizePx")
                .placeholderMemoryCacheKey(thumbKey)
                .build()
        }
    }
}
