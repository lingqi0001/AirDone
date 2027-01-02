package com.moss.photos.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.moss.photos.sync.PhotosEngine
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import uniffi.quince_mobile.PBackup
import uniffi.quince_mobile.PFlag
import uniffi.quince_mobile.PIndex
import uniffi.quince_mobile.PLibrary
import uniffi.quince_mobile.PSize
import uniffi.quince_mobile.PView

@Serializable
private data class CustomAlbumRecord(
    val id: String,
    val title: String,
    val assetIds: List<String> = emptyList(),
)

data class PhotosUiState(
    val allAssets: List<PhotoAsset> = emptyList(),
    val hiddenAssets: List<PhotoAsset> = emptyList(),
    val deletedAssets: List<PhotoAsset> = emptyList(),
    val albums: List<PhotoAlbumModel> = emptyList(),
    val memories: List<MemoryCardModel> = emptyList(),
    val hasICloudSession: Boolean = false,
    val appleId: String? = null,
    val hasLocalPermission: Boolean = false,
    val isSyncing: Boolean = false,
    val syncStatusText: String? = null,
    val preferredUploadDestination: UploadDestination = UploadDestination.ICLOUD,
    val uploadProgress: UploadProgressState = UploadProgressState(),
    val sortOrder: SortOrder = SortOrder.DATE_TAKEN,
    val filter: LibraryFilter = LibraryFilter.ALL,
    val showScreenshotsInLibrary: Boolean = true,
    val defaultGridColumns: Int = 5,
    val pinnedSectionKeys: List<String> = listOf("favorites", "recents", "local", "icloud"),
    val libraryScope: PLibrary = PLibrary.BOTH,
    val hasSharedLibrary: Boolean = false,
)

class PhotosRepository(private val appContext: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = appContext.getSharedPreferences("photos_app_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(
        PhotosUiState(
            hasICloudSession = PhotosEngine.hasSession(appContext),
            appleId = PhotosEngine.appleId(appContext),
            hasLocalPermission = MediaStoreRepository.hasReadPermission(appContext),
            preferredUploadDestination = if (prefs.getString("upload_dest", "ICLOUD") == "LOCAL") {
                UploadDestination.LOCAL
            } else {
                UploadDestination.ICLOUD
            },
            showScreenshotsInLibrary = prefs.getBoolean("show_screenshots", true),
            defaultGridColumns = prefs.getInt("grid_columns", 5).let { if (it in setOf(1, 3, 5, 15, 30)) it else 5 },
        ),
    )
    val state: StateFlow<PhotosUiState> = _state.asStateFlow()

    // Local overlay flags & metadata adjustments persisted in SharedPreferences
    private var localFavorites: MutableSet<String> = prefs.getStringSet("local_favs", emptySet())!!.toMutableSet()
    private var localHidden: MutableSet<String> = prefs.getStringSet("local_hidden", emptySet())!!.toMutableSet()
    private var localDeleted: MutableSet<String> = prefs.getStringSet("local_deleted", emptySet())!!.toMutableSet()
    private var dateOverrides: MutableMap<String, Long> = loadLongMap("date_overrides_json")
    private var locationOverrides: MutableMap<String, String> = loadStringMap("location_overrides_json")
    private var customAlbums: MutableList<CustomAlbumRecord> = loadCustomAlbums()

    init {
        refreshAll()
    }

    fun setPreferredUploadDestination(dest: UploadDestination) {
        prefs.edit().putString("upload_dest", dest.name).apply()
        _state.update { it.copy(preferredUploadDestination = dest) }
    }

    fun setDefaultGridColumns(cols: Int) {
        val valid = if (cols in setOf(1, 3, 5, 15, 30)) cols else 5
        prefs.edit().putInt("grid_columns", valid).apply()
        _state.update { it.copy(defaultGridColumns = valid) }
    }

    fun markAssetAsLive(assetId: String) {
        _state.update { st ->
            st.copy(
                allAssets = st.allAssets.map { if (it.id == assetId && !it.isLive) it.copy(isLive = true) else it },
                hiddenAssets = st.hiddenAssets.map { if (it.id == assetId && !it.isLive) it.copy(isLive = true) else it },
            )
        }
    }

    fun setSortOrder(order: SortOrder) {
        _state.update { it.copy(sortOrder = order) }
    }

    fun setFilter(filter: LibraryFilter) {
        _state.update { it.copy(filter = filter) }
    }

    fun setShowScreenshots(show: Boolean) {
        prefs.edit().putBoolean("show_screenshots", show).apply()
        _state.update { it.copy(showScreenshotsInLibrary = show) }
    }

    fun showTransientNotice(message: String, isError: Boolean = false) {
        _state.update {
            it.copy(
                uploadProgress = UploadProgressState(
                    active = false,
                    message = message,
                    error = if (isError) message else null,
                ),
            )
        }
    }

    fun setPhotoLibraryScope(which: PLibrary) {
        scope.launch {
            runCatching { PhotosEngine.photoSetLibrary(appContext, which) }
                .onSuccess {
                    _state.update { it.copy(libraryScope = which) }
                    refreshAll()
                    showTransientNotice(
                        when (which) {
                            PLibrary.BOTH -> "已切换为全部图库"
                            PLibrary.PERSONAL -> "已切换为个人图库"
                            PLibrary.SHARED -> "已切换为共享图库"
                        },
                    )
                }
                .onFailure { err ->
                    showTransientNotice(err.message ?: "切换图库范围失败", isError = true)
                }
        }
    }

    fun adjustDateTime(asset: PhotoAsset, newTakenAtSec: Long) {
        scope.launch {
            if (asset.source == PhotoSource.ICLOUD && !asset.isShared && PhotosEngine.hasSession(appContext)) {
                runCatching { PhotosEngine.photoSetDate(appContext, asset.rawId, newTakenAtSec) }
                    .onSuccess {
                        dateOverrides.remove(asset.id)
                        saveLongMap("date_overrides_json", dateOverrides)
                        refreshAll()
                        showTransientNotice("已同步日期与时间至 iCloud")
                    }
                    .onFailure { err ->
                        dateOverrides[asset.id] = newTakenAtSec
                        saveLongMap("date_overrides_json", dateOverrides)
                        refreshAll()
                        showTransientNotice("已本地修改（云端同步失败：${err.message ?: "请稍后重试"}）", isError = true)
                    }
            } else {
                dateOverrides[asset.id] = newTakenAtSec
                saveLongMap("date_overrides_json", dateOverrides)
                refreshAll()
                showTransientNotice("已调整日期与时间")
            }
        }
    }

    fun updateCloudMetadata(
        asset: PhotoAsset,
        title: String? = null,
        caption: String? = null,
        rating: Int? = null,
        keywords: List<String>? = null,
    ) {
        if (asset.source != PhotoSource.ICLOUD || asset.isShared || !PhotosEngine.hasSession(appContext)) return
        scope.launch {
            runCatching {
                if (title != null || caption != null) {
                    PhotosEngine.photoSetCaption(appContext, asset.rawId, title, caption)
                }
                if (rating != null) {
                    PhotosEngine.photoSetRating(appContext, asset.rawId, rating.toLong())
                }
                if (keywords != null) {
                    PhotosEngine.photoSetKeywords(appContext, asset.rawId, keywords)
                }
            }.onSuccess {
                refreshAll()
                showTransientNotice("已同步信息至 iCloud")
            }.onFailure { err ->
                showTransientNotice(err.message ?: "同步信息失败", isError = true)
            }
        }
    }

    fun saveOriginalToGallery(context: Context, asset: PhotoAsset) {
        scope.launch {
            showTransientNotice(if (asset.isVideo) "正在下载原始视频…" else "正在下载原图…")
            val savedUri = if (asset.source == PhotoSource.LOCAL && asset.localUri != null) {
                MediaStoreRepository.importToLocalGallery(context, asset.localUri)
            } else {
                val primarySize = if (asset.isVideo) PSize.VIDEO else PSize.ORIGINAL
                val file = PhotoImageLoader.fetchCloudFile(context, asset.rawId, primarySize, asset.isVideo)
                    ?: if (!asset.isVideo) {
                        PhotoImageLoader.fetchCloudFile(context, asset.rawId, PSize.FULL, false)
                            ?: PhotoImageLoader.fetchCloudFile(context, asset.rawId, PSize.MEDIUM, false)
                    } else null
                if (file != null) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
                    MediaStoreRepository.importToLocalGallery(context, uri)
                } else null
            }
            if (savedUri != null) {
                refreshAll()
                showTransientNotice(if (asset.isVideo) "已保存视频至本机相册" else "已保存原图至本机相册")
            } else {
                showTransientNotice("原图下载失败，请检查网络", isError = true)
            }
        }
    }

    fun adjustLocation(asset: PhotoAsset, locationLabel: String?) {
        val clean = locationLabel?.trim().orEmpty()
        if (clean.isEmpty()) locationOverrides.remove(asset.id)
        else locationOverrides[asset.id] = clean
        saveStringMap("location_overrides_json", locationOverrides)
        refreshAll()
        showTransientNotice(if (clean.isEmpty()) "已移除位置信息" else "已更新位置：$clean")
    }

    suspend fun loadPhotoDetail(asset: PhotoAsset): PhotoAsset = withContext(Dispatchers.IO) {
        if (asset.source == PhotoSource.ICLOUD) {
            val detail = runCatching { PhotosEngine.photoItem(appContext, asset.rawId) }.getOrNull()
            if (detail != null) {
                return@withContext asset.copy(
                    takenAtSec = dateOverrides[asset.id] ?: detail.takenAt,
                    width = detail.width.toInt(),
                    height = detail.height.toInt(),
                    isVideo = detail.video,
                    isLive = detail.live,
                    durationSec = detail.duration,
                    filename = detail.filename ?: asset.filename,
                    sizeBytes = detail.size ?: asset.sizeBytes,
                    isFavorite = detail.favorite,
                    isShared = detail.shared,
                    locationLabel = locationOverrides[asset.id] ?: asset.locationLabel,
                    title = detail.title,
                    caption = detail.caption,
                    rating = detail.rating.toInt(),
                    keywords = detail.keywords,
                )
            }
        }
        asset.copy(
            takenAtSec = dateOverrides[asset.id] ?: asset.takenAtSec,
            locationLabel = locationOverrides[asset.id] ?: asset.locationLabel,
        )
    }

    suspend fun copyAssetToClipboard(context: Context, asset: PhotoAsset) {
        val uri = withContext(Dispatchers.IO) {
            if (asset.source == PhotoSource.LOCAL) {
                asset.localUri
            } else {
                val size = if (asset.isVideo) PSize.VIDEO else PSize.MEDIUM
                val file = PhotoImageLoader.fetchCloudFile(context, asset.rawId, size, asset.isVideo)
                    ?: return@withContext null
                val ext = if (asset.isVideo) "mp4" else "jpg"
                val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
                val copy = File(shareDir, "clip_${asset.rawId.hashCode() and Int.MAX_VALUE}.$ext")
                file.copyTo(copy, overwrite = true)
                FileProvider.getUriForFile(context, "${context.packageName}.share", copy)
            }
        }
        if (uri == null) {
            showTransientNotice("拷贝失败，无法读取文件", isError = true)
            return
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, asset.filename ?: "照片", uri))
        showTransientNotice("已拷贝到剪贴板")
    }

    fun duplicateAsset(context: Context, asset: PhotoAsset) {
        scope.launch {
            val savedUri = if (asset.source == PhotoSource.LOCAL && asset.localUri != null) {
                MediaStoreRepository.importToLocalGallery(context, asset.localUri)
            } else {
                val size = if (asset.isVideo) PSize.VIDEO else PSize.MEDIUM
                val file = PhotoImageLoader.fetchCloudFile(context, asset.rawId, size, asset.isVideo)
                if (file != null) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
                    MediaStoreRepository.importToLocalGallery(context, uri)
                } else null
            }
            if (savedUri != null) {
                refreshAll()
                showTransientNotice("已创建照片副本")
            } else {
                showTransientNotice("复制失败", isError = true)
            }
        }
    }

    private fun applyMetadataOverrides(asset: PhotoAsset): PhotoAsset {
        val overrideDate = dateOverrides[asset.id]
        val overrideLoc = locationOverrides[asset.id]
        if (overrideDate == null && overrideLoc == null) return asset
        return asset.copy(
            takenAtSec = overrideDate ?: asset.takenAtSec,
            locationLabel = overrideLoc ?: asset.locationLabel,
        )
    }

    fun refreshPermissions() {
        val hasPerm = MediaStoreRepository.hasReadPermission(appContext)
        if (hasPerm != _state.value.hasLocalPermission) {
            refreshAll()
        }
    }

    fun refreshAll() {
        scope.launch {
            val hasSession = PhotosEngine.hasSession(appContext)
            val appleId = PhotosEngine.appleId(appContext)
            val hasLocalPerm = MediaStoreRepository.hasReadPermission(appContext)

            // 1. Load local MediaStore photos & videos
            val rawLocal = if (hasLocalPerm) MediaStoreRepository.scanLocalMedia(appContext) else emptyList()
            val localWithOverlay = rawLocal.map { item ->
                applyMetadataOverrides(
                    item.copy(
                        isFavorite = item.isFavorite || item.id in localFavorites,
                        isHidden = item.id in localHidden,
                        isDeleted = item.id in localDeleted,
                    ),
                )
            }
            val visibleLocal = localWithOverlay.filter { !it.isHidden && !it.isDeleted }
            val hiddenLocal = localWithOverlay.filter { it.isHidden && !it.isDeleted }
            val deletedLocal = localWithOverlay.filter { it.isDeleted }

            // 2. Load iCloud Photos from Rust SQLite engine
            val cloudVisible = if (hasSession) loadCloudIndex(PView.Library) else emptyList()
            val cloudHidden = if (hasSession) loadCloudIndex(PView.Hidden, hidden = true) else emptyList()
            val cloudDeleted = if (hasSession) loadCloudIndex(PView.RecentlyDeleted, deleted = true) else emptyList()

            val mergedVisible = (cloudVisible + visibleLocal).sortedByDescending { it.takenAtSec }
            val mergedHidden = (cloudHidden + hiddenLocal).sortedByDescending { it.takenAtSec }
            val mergedDeleted = (cloudDeleted + deletedLocal).sortedByDescending { it.takenAtSec }

            // 3. Build unified Albums list (Custom + iCloud albums + Shared albums + Local buckets)
            val albumList = mutableListOf<PhotoAlbumModel>()

            val assetById = mergedVisible.associateBy { it.id }
            for (rec in customAlbums) {
                val members = rec.assetIds.mapNotNull { assetById[it] }
                albumList += PhotoAlbumModel(
                    id = "custom:${rec.id}",
                    title = rec.title,
                    source = PhotoSource.LOCAL,
                    isCustom = true,
                    coverAsset = members.firstOrNull(),
                    count = members.size,
                )
            }

            if (hasSession) {
                val pAlbums = runCatching { PhotosEngine.photoAlbums(appContext) }.getOrDefault(emptyList())
                for (a in pAlbums.filter { !it.folder }) {
                    val idx = runCatching { PhotosEngine.photoIndex(appContext, PView.Album(a.id)) }.getOrNull()
                    val firstId = idx?.ids?.firstOrNull()
                    val cover = firstId?.let { assetById["cloud:$it"] } ?: idx?.let { indexToAssets(it).firstOrNull() }
                    albumList += PhotoAlbumModel(
                        id = "icloud_album:${a.id}",
                        title = a.name,
                        source = PhotoSource.ICLOUD,
                        coverAsset = cover,
                        count = idx?.ids?.size ?: 0,
                        iCloudAlbumId = a.id,
                    )
                }
                val sharedAlbums = runCatching { PhotosEngine.photoSharedAlbums(appContext) }.getOrDefault(emptyList())
                for (sa in sharedAlbums) {
                    val cover = sa.cover?.let { cid ->
                        assetById["cloud:$cid"] ?: PhotoAsset(
                            id = "cloud:$cid",
                            source = PhotoSource.ICLOUD,
                            rawId = cid,
                            takenAtSec = 0L,
                            isShared = true,
                        )
                    }
                    albumList += PhotoAlbumModel(
                        id = "icloud_shared:${sa.zone}",
                        title = sa.title ?: "共享相簿",
                        source = PhotoSource.ICLOUD,
                        isShared = true,
                        coverAsset = cover,
                        count = sa.count.toInt(),
                        sharedZone = sa.zone,
                    )
                }
            }

            val byBucket = visibleLocal.groupBy { it.bucketId ?: "local_default" }
            for ((bucketId, items) in byBucket) {
                val title = items.firstOrNull()?.bucketName ?: "本机相册"
                albumList += PhotoAlbumModel(
                    id = "local_bucket:$bucketId",
                    title = title,
                    source = PhotoSource.LOCAL,
                    coverAsset = items.firstOrNull(),
                    count = items.size,
                    localBucketId = bucketId,
                )
            }

            val memories = buildMemories(mergedVisible)

            val libraryChoice = if (hasSession) {
                runCatching { PhotosEngine.photoLibrary(appContext) }.getOrNull()
            } else null

            _state.update {
                it.copy(
                    allAssets = mergedVisible,
                    hiddenAssets = mergedHidden,
                    deletedAssets = mergedDeleted,
                    albums = albumList,
                    memories = memories,
                    hasICloudSession = hasSession,
                    appleId = appleId,
                    hasLocalPermission = hasLocalPerm,
                    libraryScope = libraryChoice?.showing ?: PLibrary.BOTH,
                    hasSharedLibrary = libraryChoice?.hasShared ?: false,
                )
            }

            if (visibleLocal.isNotEmpty()) {
                scope.launch {
                    // Delay slightly so cold-start thumbnail decoding gets full disk & CPU bandwidth.
                    delay(1500L)
                    val newlyLiveIds = MediaStoreRepository.probeLocalMotionPhotos(appContext, visibleLocal)
                    if (newlyLiveIds.isNotEmpty()) {
                        _state.update { st ->
                            st.copy(
                                allAssets = st.allAssets.map {
                                    if (it.id in newlyLiveIds && !it.isLive) it.copy(isLive = true) else it
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    fun syncICloudNow() {
        scope.launch {
            if (!PhotosEngine.hasSession(appContext)) {
                Log.i(SYNC_TAG, "sync skipped: no session")
                return@launch
            }
            val startedMs = System.currentTimeMillis()
            Log.i(SYNC_TAG, "sync started")
            PhotoImageLoader.resetErrorCount()
            _state.update { it.copy(isSyncing = true, syncStatusText = "正在与 iCloud 同步…") }
            var totalPhotos = 0
            try {
                var rounds = 0
                while (rounds < 6) {
                    val roundStartMs = System.currentTimeMillis()
                    val res = PhotosEngine.photosSync(appContext)
                    val roundMs = System.currentTimeMillis() - roundStartMs
                    totalPhotos = res.photos.toInt()
                    Log.i(
                        SYNC_TAG,
                        "round=$rounds photos=$totalPhotos more=${res.more} preparing=${res.preparing} paused=${res.paused} elapsedMs=$roundMs",
                    )
                    _state.update {
                        it.copy(
                            syncStatusText = when {
                                res.preparing -> "iCloud 正在准备图库…"
                                res.paused -> "需要在其他 Apple 设备上批准访问"
                                res.more -> "已同步 $totalPhotos 个项目…"
                                else -> "已同步 $totalPhotos 个项目"
                            },
                        )
                    }
                    refreshAll()
                    if (!res.more || res.paused) break
                    rounds++
                }
                Log.i(SYNC_TAG, "sync finished photos=$totalPhotos totalMs=${System.currentTimeMillis() - startedMs}")
            } catch (e: Exception) {
                Log.e(SYNC_TAG, "sync failed after ${System.currentTimeMillis() - startedMs}ms: ${e.message}", e)
                _state.update { it.copy(syncStatusText = e.message ?: "iCloud 同步失败") }
            } finally {
                _state.update { it.copy(isSyncing = false) }
            }
        }
    }

    suspend fun loadAlbumAssets(album: PhotoAlbumModel): List<PhotoAsset> = withContext(Dispatchers.IO) {
        when {
            album.isCustom -> {
                val recId = album.id.removePrefix("custom:")
                val ids = customAlbums.firstOrNull { it.id == recId }?.assetIds.orEmpty().toSet()
                _state.value.allAssets.filter { it.id in ids }
            }
            album.iCloudAlbumId != null -> loadCloudIndex(PView.Album(album.iCloudAlbumId))
            album.sharedZone != null -> loadCloudIndex(PView.Shared(album.sharedZone), shared = true)
            album.localBucketId != null -> _state.value.allAssets.filter {
                it.source == PhotoSource.LOCAL && it.bucketId == album.localBucketId
            }
            else -> emptyList()
        }
    }

    suspend fun loadSmartViewAssets(viewKey: String): List<PhotoAsset> = withContext(Dispatchers.IO) {
        val current = _state.value
        val hasCloud = current.hasICloudSession
        when (viewKey) {
            "favorites" -> current.allAssets.filter { it.isFavorite }
            "recents" -> current.allAssets.sortedByDescending { it.addedAtSec }
            "videos" -> current.allAssets.filter { it.isVideo }
            "screenshots" -> current.allAssets.filter { it.isScreenshot }
            "live" -> current.allAssets.filter { it.isLive }
            "portrait" -> if (hasCloud) loadCloudIndex(PView.Portrait) else emptyList()
            "panoramas" -> if (hasCloud) loadCloudIndex(PView.Panoramas) else emptyList()
            "hidden" -> current.hiddenAssets
            "deleted" -> current.deletedAssets
            "local" -> current.allAssets.filter { it.source == PhotoSource.LOCAL }
            "icloud" -> current.allAssets.filter { it.source == PhotoSource.ICLOUD }
            else -> current.allAssets
        }
    }

    fun uploadOrImport(
        uris: List<Uri>,
        destination: UploadDestination,
        targetCustomAlbumId: String? = null,
    ) {
        if (uris.isEmpty()) return
        scope.launch {
            _state.update {
                it.copy(
                    uploadProgress = UploadProgressState(
                        active = true,
                        destination = destination,
                        current = 0,
                        total = uris.size,
                        message = if (destination == UploadDestination.ICLOUD) "正在上传到 iCloud…" else "正在导入到本机相册…",
                    ),
                )
            }
            var succeeded = 0
            var duplicates = 0
            var lastError: String? = null
            val importedLocalIds = mutableListOf<String>()

            uris.forEachIndexed { idx, uri ->
                _state.update {
                    it.copy(
                        uploadProgress = it.uploadProgress.copy(
                            current = idx + 1,
                            message = if (destination == UploadDestination.ICLOUD) {
                                "正在上传到 iCloud (${idx + 1}/${uris.size})…"
                            } else {
                                "正在导入本机相册 (${idx + 1}/${uris.size})…"
                            },
                        ),
                    )
                }
                if (destination == UploadDestination.ICLOUD) {
                    if (!PhotosEngine.hasSession(appContext)) {
                        lastError = "请先登录 iCloud 账号"
                    } else {
                        val staged = MediaStoreRepository.copyUriToTempFile(appContext, uri)
                        if (staged == null) {
                            lastError = "无法读取所选照片"
                        } else {
                            val (file, name) = staged
                            try {
                                if (!PhotosEngine.photoAccepts(appContext, name, file.length().toULong())) {
                                    lastError = "iCloud 照片不支持该文件格式或体积：$name"
                                } else {
                                    val key = "manual|${file.length()}|$name|${System.currentTimeMillis()}"
                                    when (val res = PhotosEngine.photoBackup(appContext, key, file.path, name)) {
                                        is PBackup.Sent -> succeeded++
                                        is PBackup.Duplicate -> duplicates++
                                        is PBackup.Full -> lastError = res.reason
                                        is PBackup.Refused -> lastError = res.reason
                                    }
                                }
                            } catch (e: Exception) {
                                lastError = e.message ?: "上传失败"
                            } finally {
                                file.delete()
                            }
                        }
                    }
                } else {
                    val savedUri = MediaStoreRepository.importToLocalGallery(appContext, uri)
                    if (savedUri != null) {
                        succeeded++
                        val numId = savedUri.lastPathSegment
                        val isVideo = appContext.contentResolver.getType(savedUri)?.startsWith("video/") == true
                        if (numId != null) {
                            importedLocalIds += "${if (isVideo) "local:v:" else "local:i:"}$numId"
                        }
                    } else {
                        lastError = "导入本机相册失败"
                    }
                }
            }

            if (targetCustomAlbumId != null && importedLocalIds.isNotEmpty()) {
                addAssetsToCustomAlbum(targetCustomAlbumId, importedLocalIds)
            }

            if (destination == UploadDestination.ICLOUD && succeeded > 0) {
                runCatching { PhotosEngine.photosSync(appContext) }
            }
            refreshAll()

            val summary = buildString {
                if (succeeded > 0) {
                    append(if (destination == UploadDestination.ICLOUD) "已上传 $succeeded 个项目到 iCloud" else "已导入 $succeeded 个项目到本机相册")
                }
                if (duplicates > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("$duplicates 个已存在")
                }
                if (isEmpty() && lastError != null) append(lastError)
            }
            _state.update {
                it.copy(
                    uploadProgress = UploadProgressState(
                        active = false,
                        destination = destination,
                        current = uris.size,
                        total = uris.size,
                        message = summary.ifEmpty { null },
                        error = if (succeeded == 0 && duplicates == 0) lastError else null,
                    ),
                )
            }
        }
    }

    fun clearUploadNotice() {
        _state.update { it.copy(uploadProgress = UploadProgressState()) }
    }

    fun setFavorite(assets: List<PhotoAsset>, favorite: Boolean) {
        scope.launch {
            val cloudIds = assets.filter { it.source == PhotoSource.ICLOUD && !it.isShared }.map { it.rawId }
            val localIds = assets.filter { it.source == PhotoSource.LOCAL }.map { it.id }
            if (cloudIds.isNotEmpty()) {
                runCatching { PhotosEngine.photosSetFlag(appContext, cloudIds, PFlag.FAVORITE, favorite) }
            }
            if (localIds.isNotEmpty()) {
                if (favorite) localFavorites.addAll(localIds) else localFavorites.removeAll(localIds.toSet())
                prefs.edit().putStringSet("local_favs", localFavorites.toSet()).apply()
            }
            refreshAll()
            if (cloudIds.isNotEmpty()) syncICloudNow()
        }
    }

    fun setHidden(assets: List<PhotoAsset>, hidden: Boolean) {
        scope.launch {
            val cloudIds = assets.filter { it.source == PhotoSource.ICLOUD && !it.isShared }.map { it.rawId }
            val localIds = assets.filter { it.source == PhotoSource.LOCAL }.map { it.id }
            if (cloudIds.isNotEmpty()) {
                runCatching { PhotosEngine.photosSetFlag(appContext, cloudIds, PFlag.HIDDEN, hidden) }
            }
            if (localIds.isNotEmpty()) {
                if (hidden) localHidden.addAll(localIds) else localHidden.removeAll(localIds.toSet())
                prefs.edit().putStringSet("local_hidden", localHidden.toSet()).apply()
            }
            refreshAll()
            if (cloudIds.isNotEmpty()) syncICloudNow()
        }
    }

    fun setDeleted(assets: List<PhotoAsset>, deleted: Boolean, expunge: Boolean = false) {
        scope.launch {
            val cloudIds = assets.filter { it.source == PhotoSource.ICLOUD && !it.isShared }.map { it.rawId }
            val localIds = assets.filter { it.source == PhotoSource.LOCAL }.map { it.id }
            if (cloudIds.isNotEmpty()) {
                val flag = if (expunge) PFlag.EXPUNGED else PFlag.DELETED
                runCatching { PhotosEngine.photosSetFlag(appContext, cloudIds, flag, deleted) }
            }
            if (localIds.isNotEmpty()) {
                if (deleted) localDeleted.addAll(localIds) else localDeleted.removeAll(localIds.toSet())
                prefs.edit().putStringSet("local_deleted", localDeleted.toSet()).apply()
            }
            refreshAll()
            if (cloudIds.isNotEmpty()) syncICloudNow()
        }
    }

    fun createCustomAlbum(title: String, initialAssetIds: List<String> = emptyList()) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val cloudInitial = initialAssetIds.filter { it.startsWith("cloud:") }.map { it.removePrefix("cloud:") }
        val allCloud = initialAssetIds.isEmpty() || cloudInitial.size == initialAssetIds.size
        if (allCloud && PhotosEngine.hasSession(appContext)) {
            scope.launch {
                runCatching {
                    val created = PhotosEngine.photoAlbumCreate(appContext, clean)
                    if (cloudInitial.isNotEmpty()) {
                        PhotosEngine.photoAlbumAdd(appContext, created.id, cloudInitial)
                    }
                }.onSuccess {
                    refreshAll()
                    showTransientNotice("已在 iCloud 创建相簿「$clean」")
                }.onFailure { err ->
                    customAlbums.add(0, CustomAlbumRecord("alb_${System.currentTimeMillis()}", clean, initialAssetIds))
                    saveCustomAlbums()
                    refreshAll()
                    showTransientNotice("已创建本地相簿（云端失败：${err.message ?: "请稍后重试"}）", isError = true)
                }
            }
            return
        }
        customAlbums.add(0, CustomAlbumRecord("alb_${System.currentTimeMillis()}", clean, initialAssetIds))
        saveCustomAlbums()
        refreshAll()
        if (initialAssetIds.isNotEmpty()) {
            showTransientNotice("已添加到新相簿「$clean」")
        }
    }

    fun renameCustomAlbum(albumId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        if (albumId.startsWith("icloud_album:")) {
            val cloudId = albumId.removePrefix("icloud_album:")
            scope.launch {
                runCatching { PhotosEngine.photoAlbumRename(appContext, cloudId, clean) }
                    .onSuccess {
                        refreshAll()
                        showTransientNotice("已重命名 iCloud 相簿")
                    }
                    .onFailure { err ->
                        showTransientNotice(err.message ?: "重命名相簿失败", isError = true)
                    }
            }
            return
        }
        val recId = albumId.removePrefix("custom:")
        val idx = customAlbums.indexOfFirst { it.id == recId }
        if (idx >= 0) {
            customAlbums[idx] = customAlbums[idx].copy(title = clean)
            saveCustomAlbums()
            refreshAll()
        }
    }

    fun deleteCustomAlbum(albumId: String) {
        if (albumId.startsWith("icloud_album:")) {
            val cloudId = albumId.removePrefix("icloud_album:")
            scope.launch {
                runCatching { PhotosEngine.photoAlbumDelete(appContext, cloudId) }
                    .onSuccess {
                        refreshAll()
                        showTransientNotice("已删除 iCloud 相簿")
                    }
                    .onFailure { err ->
                        showTransientNotice(err.message ?: "删除相簿失败", isError = true)
                    }
            }
            return
        }
        val recId = albumId.removePrefix("custom:")
        if (customAlbums.removeAll { it.id == recId }) {
            saveCustomAlbums()
            refreshAll()
        }
    }

    fun addAssetsToCustomAlbum(albumId: String, assetIds: List<String>) {
        if (albumId.startsWith("icloud_album:")) {
            val cloudAlbumId = albumId.removePrefix("icloud_album:")
            val cloudAssetIds = assetIds.filter { it.startsWith("cloud:") }.map { it.removePrefix("cloud:") }
            if (cloudAssetIds.isEmpty()) {
                showTransientNotice("请先将照片上传到 iCloud 再加入此相簿", isError = true)
                return
            }
            scope.launch {
                runCatching { PhotosEngine.photoAlbumAdd(appContext, cloudAlbumId, cloudAssetIds) }
                    .onSuccess {
                        refreshAll()
                        showTransientNotice("已添加到 iCloud 相簿")
                    }
                    .onFailure { err ->
                        showTransientNotice(err.message ?: "添加到相簿失败", isError = true)
                    }
            }
            return
        }
        val recId = albumId.removePrefix("custom:")
        val idx = customAlbums.indexOfFirst { it.id == recId }
        if (idx >= 0) {
            val merged = (assetIds + customAlbums[idx].assetIds).distinct()
            customAlbums[idx] = customAlbums[idx].copy(assetIds = merged)
            saveCustomAlbums()
            refreshAll()
            showTransientNotice("已添加到「${customAlbums[idx].title}」")
        }
    }

    fun removeAssetsFromAlbum(albumId: String, assetIds: List<String>) {
        if (albumId.startsWith("icloud_album:")) {
            val cloudAlbumId = albumId.removePrefix("icloud_album:")
            val cloudAssetIds = assetIds.filter { it.startsWith("cloud:") }.map { it.removePrefix("cloud:") }
            if (cloudAssetIds.isEmpty()) return
            scope.launch {
                runCatching { PhotosEngine.photoAlbumRemove(appContext, cloudAlbumId, cloudAssetIds) }
                    .onSuccess {
                        refreshAll()
                        showTransientNotice("已从 iCloud 相簿移除")
                    }
                    .onFailure { err ->
                        showTransientNotice(err.message ?: "移除失败", isError = true)
                    }
            }
            return
        }
        val recId = albumId.removePrefix("custom:")
        val idx = customAlbums.indexOfFirst { it.id == recId }
        if (idx >= 0) {
            val drop = assetIds.toSet()
            customAlbums[idx] = customAlbums[idx].copy(assetIds = customAlbums[idx].assetIds.filterNot { it in drop })
            saveCustomAlbums()
            refreshAll()
        }
    }

    suspend fun shareAssets(context: Context, assets: List<PhotoAsset>) {
        if (assets.isEmpty()) {
            showTransientNotice("请先选择要分享的照片", isError = true)
            return
        }
        val needsCloudDownload = assets.any { asset ->
            asset.source == PhotoSource.ICLOUD &&
                !PhotoImageLoader.hasCachedFile(context, asset.rawId, if (asset.isVideo) PSize.VIDEO else PSize.MEDIUM) &&
                !PhotoImageLoader.hasCachedFile(context, asset.rawId, PSize.FULL)
        }
        if (needsCloudDownload) {
            showTransientNotice("正在准备分享…")
        }
        val uris = withContext(Dispatchers.IO) {
            assets.mapNotNull { asset ->
                runCatching {
                    if (asset.source == PhotoSource.LOCAL) {
                        asset.localUri
                    } else {
                        val file = if (asset.isVideo) {
                            PhotoImageLoader.fetchCloudFile(context, asset.rawId, PSize.VIDEO, isVideo = true)
                        } else {
                            PhotoImageLoader.fetchCloudFile(context, asset.rawId, PSize.MEDIUM, false)
                                ?: PhotoImageLoader.fetchCloudFile(context, asset.rawId, PSize.FULL, false)
                                ?: PhotoImageLoader.fetchCloudFile(context, asset.rawId, PSize.ORIGINAL, false)
                                ?: PhotoImageLoader.fetchCloudFile(context, asset.rawId, PSize.THUMB, false)
                        } ?: return@mapNotNull null
                        val ext = if (asset.isVideo) "mp4" else "jpg"
                        val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
                        val copy = File(shareDir, "${asset.rawId.hashCode() and Int.MAX_VALUE}.$ext")
                        file.copyTo(copy, overwrite = true)
                        FileProvider.getUriForFile(context, "${context.packageName}.share", copy)
                    }
                }.onFailure { err ->
                    Log.w(SYNC_TAG, "shareAssets failed for ${asset.id}: ${err.message}")
                }.getOrNull()
            }
        }
        if (uris.isEmpty()) {
            showTransientNotice("分享失败：无法获取照片文件，请检查网络", isError = true)
            return
        }
        val allImages = assets.all { !it.isVideo }
        val allVideos = assets.all { it.isVideo }
        val mimeType = when {
            allImages -> "image/*"
            allVideos -> "video/*"
            else -> "*/*"
        }
        val clip = android.content.ClipData.newUri(context.contentResolver, "Photos", uris[0]).apply {
            for (i in 1 until uris.size) {
                addItem(android.content.ClipData.Item(uris[i]))
            }
        }
        val sendIntent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(mimeType)
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE)
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                .setType(mimeType)
        }.apply {
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, null).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching {
            context.startActivity(chooser)
        }.onFailure { err ->
            Log.w(SYNC_TAG, "shareAssets chooser launch failed: ${err.message}")
            showTransientNotice("无法打开系统分享面板", isError = true)
        }
    }

    private fun loadCloudIndex(
        view: PView,
        hidden: Boolean = false,
        deleted: Boolean = false,
        shared: Boolean = false,
    ): List<PhotoAsset> {
        val idx = runCatching { PhotosEngine.photoIndex(appContext, view) }
            .onFailure { Log.w(SYNC_TAG, "photoIndex($view) failed: ${it.message}") }
            .getOrNull() ?: return emptyList()
        return indexToAssets(idx, hidden = hidden, deleted = deleted, shared = shared)
    }

    private fun indexToAssets(
        idx: PIndex,
        hidden: Boolean = false,
        deleted: Boolean = false,
        shared: Boolean = false,
    ): List<PhotoAsset> {
        val out = ArrayList<PhotoAsset>(idx.ids.size)
        for (i in idx.ids.indices) {
            val rawId = idx.ids[i]
            val m = idx.marks[i].toInt()
            val kind = m and 3
            val fav = (m and 4) != 0
            out += applyMetadataOverrides(
                PhotoAsset(
                    id = "cloud:$rawId",
                    source = PhotoSource.ICLOUD,
                    rawId = rawId,
                    takenAtSec = idx.taken[i],
                    addedAtSec = idx.taken[i],
                    isVideo = kind == 1,
                    isLive = kind == 2,
                    isFavorite = fav,
                    isHidden = hidden,
                    isDeleted = deleted,
                    isShared = shared,
                ),
            )
        }
        return out
    }

    private fun buildMemories(assets: List<PhotoAsset>): List<MemoryCardModel> {
        if (assets.isEmpty()) return emptyList()
        val zone = ZoneId.systemDefault()
        val fmt = DateTimeFormatter.ofPattern("yyyy年M月", Locale.CHINA)
        val grouped = assets.groupBy { YearMonth.from(Instant.ofEpochSecond(it.takenAtSec).atZone(zone)) }
        return grouped.entries
            .sortedByDescending { it.key }
            .take(8)
            .mapNotNull { (ym, list) ->
                val cover = list.firstOrNull { !it.isScreenshot } ?: list.firstOrNull() ?: return@mapNotNull null
                MemoryCardModel(
                    id = "mem:$ym",
                    title = "${ym.monthValue}月回忆",
                    subtitle = ym.format(fmt),
                    coverAsset = cover,
                    assets = list,
                )
            }
    }

    private fun loadCustomAlbums(): MutableList<CustomAlbumRecord> {
        val raw = prefs.getString("custom_albums_json", null) ?: return mutableListOf()
        return runCatching { json.decodeFromString<List<CustomAlbumRecord>>(raw).toMutableList() }
            .getOrDefault(mutableListOf())
    }

    private fun saveCustomAlbums() {
        prefs.edit().putString("custom_albums_json", json.encodeToString(customAlbums)).apply()
    }

    private fun loadLongMap(key: String): MutableMap<String, Long> {
        val raw = prefs.getString(key, null) ?: return mutableMapOf()
        return runCatching { json.decodeFromString<Map<String, Long>>(raw).toMutableMap() }
            .getOrDefault(mutableMapOf())
    }

    private fun saveLongMap(key: String, map: Map<String, Long>) {
        prefs.edit().putString(key, json.encodeToString(map)).apply()
    }

    private fun loadStringMap(key: String): MutableMap<String, String> {
        val raw = prefs.getString(key, null) ?: return mutableMapOf()
        return runCatching { json.decodeFromString<Map<String, String>>(raw).toMutableMap() }
            .getOrDefault(mutableMapOf())
    }

    private fun saveStringMap(key: String, map: Map<String, String>) {
        prefs.edit().putString(key, json.encodeToString(map)).apply()
    }

    private companion object {
        const val SYNC_TAG = "PhotosSync"
    }
}
