package com.moss.photos.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Reads local photos and videos from Android MediaStore and supports importing picked media
 * directly into the device's local gallery (`Pictures/Photos` or `Movies/Photos`).
 */
object MediaStoreRepository {

    fun hasReadPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.ACCESS_MEDIA_LOCATION,
        )
    } else {
        arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.ACCESS_MEDIA_LOCATION,
        )
    }

    fun scanLocalMedia(context: Context): List<PhotoAsset> {
        if (!hasReadPermission(context)) return emptyList()
        val out = ArrayList<PhotoAsset>(512)
        queryCollection(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false, out = out)
        queryCollection(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true, out = out)
        out.sortByDescending { it.takenAtSec }
        return out
    }

    private fun queryCollection(
        context: Context,
        collection: Uri,
        isVideo: Boolean,
        out: MutableList<PhotoAsset>,
    ) {
        val cols = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.BUCKET_ID)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            if (isVideo) add(MediaStore.Video.VideoColumns.DURATION)
            if (Build.VERSION.SDK_INT >= 30) add(MediaStore.MediaColumns.IS_FAVORITE)
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                collection,
                cols,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { c ->
                val iId = c.getColumnIndex(MediaStore.MediaColumns._ID)
                val iName = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val iAdded = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val iMod = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val iTaken = c.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val iW = c.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val iH = c.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val iSize = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val iBucketId = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val iBucketName = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val iRelPath = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                val iDur = if (isVideo) c.getColumnIndex(MediaStore.Video.VideoColumns.DURATION) else -1
                val iFav = if (Build.VERSION.SDK_INT >= 30) c.getColumnIndex(MediaStore.MediaColumns.IS_FAVORITE) else -1

                while (c.moveToNext()) {
                    val numId = if (iId >= 0) c.getLong(iId) else continue
                    val name = if (iName >= 0) c.getString(iName) else null
                    val addedSec = if (iAdded >= 0) c.getLong(iAdded) else 0L
                    val modSec = if (iMod >= 0) c.getLong(iMod) else addedSec
                    val takenMs = if (iTaken >= 0) c.getLong(iTaken) else 0L
                    val takenSec = if (takenMs > 0L) takenMs / 1000L else addedSec
                    val width = if (iW >= 0) c.getInt(iW) else 0
                    val height = if (iH >= 0) c.getInt(iH) else 0
                    val size = if (iSize >= 0) c.getLong(iSize) else null
                    val bucketId = if (iBucketId >= 0) c.getString(iBucketId) else null
                    val bucketName = if (iBucketName >= 0) c.getString(iBucketName) else null
                    val relPath = if (iRelPath >= 0) c.getString(iRelPath).orEmpty() else ""
                    val durationSec = if (iDur >= 0) c.getLong(iDur).takeIf { it > 0 }?.div(1000.0) else null
                    val isFav = if (iFav >= 0) c.getInt(iFav) != 0 else false
                    val isScreenshot = relPath.contains("screenshot", ignoreCase = true) ||
                        (bucketName?.contains("screenshot", ignoreCase = true) == true) ||
                        (bucketName?.contains("截屏") == true) ||
                        (name?.startsWith("Screenshot", ignoreCase = true) == true)

                    val uri = ContentUris.withAppendedId(collection, numId)
                    val prefix = if (isVideo) "local:v:" else "local:i:"
                    val motionKey = "$numId:$modSec:${size ?: 0L}"
                    val isLive = if (!isVideo && !isScreenshot) {
                        LocalMotionPhotoExtractor.getCachedIsLive(context, motionKey)
                            ?: LocalMotionPhotoExtractor.matchesMotionPhotoFilename(name)
                    } else {
                        false
                    }
                    out += PhotoAsset(
                        id = "$prefix$numId",
                        source = PhotoSource.LOCAL,
                        rawId = numId.toString(),
                        localUri = uri,
                        takenAtSec = takenSec,
                        addedAtSec = addedSec,
                        isVideo = isVideo,
                        isLive = isLive,
                        isFavorite = isFav,
                        isScreenshot = isScreenshot,
                        durationSec = durationSec,
                        width = width,
                        height = height,
                        filename = name,
                        sizeBytes = size,
                        bucketId = bucketId,
                        bucketName = bucketName ?: "本机相册",
                    )
                }
            }
        }
    }

    /**
     * Probes uncached local photos (Xiaomi HyperOS/MIUI, Samsung, Pixel, OPPO, vivo, Honor)
     * to identify Motion Photos with embedded MP4 tracks and caches the result permanently.
     */
    fun probeLocalMotionPhotos(context: Context, localAssets: List<PhotoAsset>): Set<String> {
        val newlyLive = LinkedHashSet<String>()
        for (asset in localAssets) {
            if (asset.source != PhotoSource.LOCAL || asset.isVideo || asset.isScreenshot) continue
            val uri = asset.localUri ?: continue
            val size = asset.sizeBytes
            if (size != null && size < 420_000L) continue
            val motionKey = "${asset.rawId}:${asset.addedAtSec}:${size ?: 0L}"
            val cached = LocalMotionPhotoExtractor.getCachedIsLive(context, motionKey)
            if (cached != null) {
                if (cached && !asset.isLive) newlyLive += asset.id
                continue
            }
            val detected = LocalMotionPhotoExtractor.isLocalMotionPhoto(context, uri, asset.filename, size)
            LocalMotionPhotoExtractor.putCachedIsLive(context, motionKey, detected)
            if (detected) newlyLive += asset.id
        }
        return newlyLive
    }

    /**
     * Imports a user-picked [uri] into the device's local MediaStore (`Pictures/Photos` or `Movies/Photos`).
     */
    fun importToLocalGallery(context: Context, sourceUri: Uri, albumFolder: String = "Photos"): Uri? {
        val resolver = context.contentResolver
        val mime = resolver.getType(sourceUri) ?: "image/jpeg"
        val isVideo = mime.startsWith("video/")
        val displayName = resolveDisplayName(context, sourceUri)
            ?: "IMG_${System.currentTimeMillis()}.${if (isVideo) "mp4" else "jpg"}"

        val collection = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val baseDir = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$baseDir/$albumFolder")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val destUri = resolver.insert(collection, values) ?: return null
        return runCatching {
            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(destUri)?.use { output ->
                    input.copyTo(output)
                }
            } ?: error("Cannot open stream")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(destUri, values, null, null)
            destUri
        }.onFailure {
            runCatching { resolver.delete(destUri, null, null) }
        }.getOrNull()
    }

    /** Copies a picked [uri] to a temp file so Rust `photo_backup` can upload it to iCloud. */
    fun copyUriToTempFile(context: Context, uri: Uri): Pair<File, String>? {
        val name = resolveDisplayName(context, uri) ?: "IMG_${System.currentTimeMillis()}.jpg"
        val safeName = name.replace(Regex("[^A-Za-z0-9._\\-\\u4E00-\\u9FFF]"), "_")
        val dir = File(context.cacheDir, "upload_staging").apply { mkdirs() }
        val target = File(dir, "${System.currentTimeMillis()}_$safeName")
        val readableUri = if (
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED &&
            uri.authority == MediaStore.AUTHORITY
        ) {
            runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri)
        } else {
            uri
        }
        return runCatching {
            context.contentResolver.openInputStream(readableUri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            target to name
        }.getOrNull()
    }

    fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
