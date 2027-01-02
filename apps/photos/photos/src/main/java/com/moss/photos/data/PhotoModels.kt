package com.moss.photos.data

import android.net.Uri
import androidx.compose.runtime.Immutable

enum class PhotosThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

enum class PhotoSource {
    ICLOUD,
    LOCAL,
}

enum class UploadDestination {
    ICLOUD,
    LOCAL,
}

enum class SortOrder {
    DATE_TAKEN,
    DATE_ADDED,
}

enum class LibraryFilter {
    ALL,
    FAVORITES,
    LIVE_PHOTOS,
    VIDEOS,
    SCREENSHOTS,
    ICLOUD_ONLY,
    LOCAL_ONLY,
}

@Immutable
data class PhotoAsset(
    val id: String,
    val source: PhotoSource,
    /** Raw Rust photo id when source == ICLOUD; MediaStore numeric id string when LOCAL. */
    val rawId: String,
    val localUri: Uri? = null,
    val takenAtSec: Long,
    val addedAtSec: Long = takenAtSec,
    val isVideo: Boolean = false,
    val isLive: Boolean = false,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val isDeleted: Boolean = false,
    val isScreenshot: Boolean = false,
    val isShared: Boolean = false,
    val durationSec: Double? = null,
    val width: Int = 0,
    val height: Int = 0,
    val filename: String? = null,
    val sizeBytes: Long? = null,
    val bucketId: String? = null,
    val bucketName: String? = null,
    val locationLabel: String? = null,
    val title: String? = null,
    val caption: String? = null,
    val rating: Int = 0,
    val keywords: List<String> = emptyList(),
)

@Immutable
data class PhotoAlbumModel(
    val id: String,
    val title: String,
    val source: PhotoSource,
    val isShared: Boolean = false,
    val isCustom: Boolean = false,
    val coverAsset: PhotoAsset? = null,
    val count: Int = 0,
    val iCloudAlbumId: String? = null,
    val sharedZone: String? = null,
    val localBucketId: String? = null,
)

@Immutable
data class MemoryCardModel(
    val id: String,
    val title: String,
    val subtitle: String,
    val coverAsset: PhotoAsset,
    val assets: List<PhotoAsset>,
)

@Immutable
data class UploadProgressState(
    val active: Boolean = false,
    val destination: UploadDestination = UploadDestination.ICLOUD,
    val current: Int = 0,
    val total: Int = 0,
    val message: String? = null,
    val error: String? = null,
)
