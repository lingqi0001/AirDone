package com.moss.photos.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Universal Android Motion Photo / Live Photo detector & MP4 extractor.
 *
 * Supports all major Android OEM formats:
 * - Xiaomi / Redmi (HyperOS & MIUI `IMG_*.jpg`, `MVIMG_*.jpg`):
 *   - Motion Photo v2 XMP (`Camera:MotionPhoto="1"` / `GCamera:MotionPhoto="1"` + `Item:Length`)
 *   - MicroVideo v1 XMP (`GCamera:MicroVideo="1"` + `GCamera:MicroVideoOffset`)
 *   - Embedded MP4 appended after JPEG EOI (`FF D9`)
 * - Google Pixel (`PXL_*.MP.jpg` / UltraHDR Motion Photo)
 * - Samsung (`MotionPhoto_Data` trailer marker + embedded MP4)
 * - OPPO / OnePlus / Realme, vivo / iQOO, Huawei / Honor (XMP or trailing ISO BMFF `ftyp` MP4)
 */
object LocalMotionPhotoExtractor {
    private const val PREFS_NAME = "photos_motion_cache"
    private const val MIN_MOTION_PHOTO_BYTES = 420_000L
    private const val HEADER_PROBE_BYTES = 65_536

    private val SAMSUNG_MARKER = "MotionPhoto_Data".toByteArray(StandardCharsets.US_ASCII)
    private val FTYP = byteArrayOf('f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
    private val VALID_MP4_BRANDS = setOf(
        "mp42", "isom", "mp41", "qt  ", "iso2", "iso5", "iso6", "avc1", "M4V ", "3gp4", "3gp5", "mp71", "hevc",
    )

    private val XMP_ITEM_VIDEO_REGEX = Regex(
        """(?:Item:Mime|mime)\s*=\s*["']video/(?:mp4|quicktime)["'][^>]*?(?:Item:Length|length)\s*=\s*["'](\d+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val XMP_ITEM_VIDEO_REV_REGEX = Regex(
        """(?:Item:Length|length)\s*=\s*["'](\d+)["'][^>]*?(?:Item:Mime|mime)\s*=\s*["']video/(?:mp4|quicktime)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val XMP_MICRO_VIDEO_OFFSET_REGEX = Regex(
        """MicroVideoOffset\s*=\s*["'](\d+)["']""",
        RegexOption.IGNORE_CASE,
    )

    /** Fast cached lookup used during MediaStore scanning. Returns null if not yet probed. */
    fun getCachedIsLive(context: Context, cacheKey: String): Boolean? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(cacheKey)) return null
        return prefs.getBoolean(cacheKey, false)
    }

    fun putCachedIsLive(context: Context, cacheKey: String, isLive: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(cacheKey, isLive)
            .apply()
    }

    /** Fast filename heuristic for instant detection before header/binary probing finishes. */
    fun matchesMotionPhotoFilename(filename: String?): Boolean {
        val name = filename ?: return false
        return name.startsWith("MVIMG_", ignoreCase = true) ||
            name.contains(".MP.", ignoreCase = true) ||
            name.contains("_MP.", ignoreCase = true) ||
            name.contains("LIVE_", ignoreCase = true) ||
            name.contains("_LIVE.", ignoreCase = true)
    }

    /**
     * Detects whether a local image URI contains an embedded Motion Photo MP4 video and returns
     * the exact byte offset where the MP4 container begins, or `null` if it is a normal still photo.
     */
    fun detectMotionPhotoOffset(context: Context, uri: Uri, knownSize: Long? = null): Long? {
        val readableUri = requireOriginalIfPermitted(context, uri)
        val resolver = context.contentResolver

        // Determine total file length cleanly via AssetFileDescriptor
        val totalSize = runCatching {
            resolver.openAssetFileDescriptor(readableUri, "r")?.use { it.length }
        }.getOrNull()?.takeIf { it > 0L } ?: knownSize ?: -1L

        if (totalSize in 1 until MIN_MOTION_PHOTO_BYTES) return null

        // 1. Fast XMP header probe (first 64KB) — covers Xiaomi HyperOS/MIUI, Pixel, OPPO, vivo, Samsung newer
        val header = readHeaderBytes(context, readableUri, HEADER_PROBE_BYTES)
        if (header != null && header.isNotEmpty()) {
            val headerStr = String(header, StandardCharsets.ISO_8859_1)
            val hasXmpFlag = headerStr.contains("MotionPhoto", ignoreCase = true) ||
                headerStr.contains("MicroVideo", ignoreCase = true)

            if (hasXmpFlag && totalSize > 0L) {
                // Motion Photo v2: Container:Directory Item with video/mp4 or video/quicktime Length
                val v2Length = XMP_ITEM_VIDEO_REGEX.find(headerStr)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    ?: XMP_ITEM_VIDEO_REV_REGEX.find(headerStr)?.groupValues?.getOrNull(1)?.toLongOrNull()
                if (v2Length != null && v2Length in 16_384L until totalSize) {
                    val candidate = totalSize - v2Length
                    if (verifyMp4AtOffset(context, readableUri, candidate)) {
                        return candidate
                    }
                }

                // MicroVideo v1: GCamera:MicroVideoOffset
                val v1Offset = XMP_MICRO_VIDEO_OFFSET_REGEX.find(headerStr)?.groupValues?.getOrNull(1)?.toLongOrNull()
                if (v1Offset != null && v1Offset in 16_384L until totalSize) {
                    val candidate = totalSize - v1Offset
                    if (verifyMp4AtOffset(context, readableUri, candidate)) {
                        return candidate
                    }
                }
            }
        }

        // 2. Binary trailer scan for Samsung `MotionPhoto_Data` OR embedded MP4 `ftyp` box after JPEG EOI
        //    (covers Xiaomi HyperOS/MIUI variants, Samsung, Huawei/Honor, OPPO/OnePlus, vivo/iQOO)
        return scanBinaryMp4Offset(context, readableUri, totalSize)
    }

    /**
     * Extracts the embedded MP4 video from a local Motion Photo into cache and returns the playable [File].
     */
    fun extractVideoFile(context: Context, uri: Uri, cacheKey: String, knownSize: Long? = null): File? {
        val dir = File(context.cacheDir, "live_local").apply { mkdirs() }
        val safeName = "live_${cacheKey.hashCode().toUInt().toString(16)}.mp4"
        val outFile = File(dir, safeName)
        if (outFile.exists() && outFile.length() > 16_384L) {
            return outFile
        }

        val offset = detectMotionPhotoOffset(context, uri, knownSize) ?: return null
        val readableUri = requireOriginalIfPermitted(context, uri)
        val tmp = File(dir, "$safeName.tmp")

        return runCatching {
            val pfd = context.contentResolver.openFileDescriptor(readableUri, "r")
            if (pfd != null) {
                pfd.use { fd ->
                    FileInputStream(fd.fileDescriptor).use { fis ->
                        fis.channel.position(offset)
                        FileOutputStream(tmp).use { fos ->
                            val buf = ByteArray(65_536)
                            while (true) {
                                val read = fis.read(buf)
                                if (read <= 0) break
                                fos.write(buf, 0, read)
                            }
                        }
                    }
                }
            } else {
                context.contentResolver.openInputStream(readableUri)?.use { input ->
                    var toSkip = offset
                    while (toSkip > 0) {
                        val skipped = input.skip(toSkip)
                        if (skipped <= 0) break
                        toSkip -= skipped
                    }
                    FileOutputStream(tmp).use { fos ->
                        input.copyTo(fos, 65_536)
                    }
                } ?: return null
            }

            if (tmp.length() > 16_384L) {
                tmp.renameTo(outFile)
                outFile
            } else {
                tmp.delete()
                null
            }
        }.onFailure {
            tmp.delete()
        }.getOrNull()
    }

    /**
     * Quick check for background batch probing during scan: checks header XMP first, then binary scan
     * for JPEG/HEIC files large enough to contain a Motion Photo video.
     */
    fun isLocalMotionPhoto(context: Context, uri: Uri, filename: String?, sizeBytes: Long?): Boolean {
        val lower = filename?.lowercase().orEmpty()
        if (lower.endsWith(".png") || lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp")) {
            return false
        }
        if (sizeBytes != null && sizeBytes < MIN_MOTION_PHOTO_BYTES) {
            return false
        }
        return detectMotionPhotoOffset(context, uri, sizeBytes) != null
    }

    private fun readHeaderBytes(context: Context, uri: Uri, maxBytes: Int): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(maxBytes)
            var offset = 0
            while (offset < maxBytes) {
                val read = input.read(buf, offset, maxBytes - offset)
                if (read <= 0) break
                offset += read
            }
            if (offset == maxBytes) buf else buf.copyOf(offset)
        }
    }.getOrNull()

    private fun verifyMp4AtOffset(context: Context, uri: Uri, offset: Long): Boolean {
        if (offset < 4L) return false
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                FileInputStream(fd.fileDescriptor).use { fis ->
                    fis.channel.position(offset)
                    val probe = ByteArray(16)
                    val read = fis.read(probe)
                    read >= 12 && isMp4HeaderAt(probe, 0, read)
                }
            } ?: false
        }.getOrDefault(false)
    }

    /**
     * Streaming rolling-window binary scan for:
     * 1. Samsung `MotionPhoto_Data` immediately followed by MP4 box
     * 2. ISO BMFF `[4-byte size]['f','t','y','p'][4-byte valid MP4 brand]` box located after the start of file
     *    (ignoring offset 0 which is the HEIC container itself if the file is `.heic`).
     */
    private fun scanBinaryMp4Offset(context: Context, uri: Uri, totalSize: Long): Long? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val chunkSize = 65_536
            val overlap = 32
            val buf = ByteArray(chunkSize + overlap)
            var filePos = 0L
            var validLen = 0

            while (true) {
                val read = input.read(buf, validLen, chunkSize)
                if (read <= 0) break
                val totalInBuf = validLen + read

                // Scan buffer for Samsung marker or `ftyp`
                var i = 0
                val limit = totalInBuf - 12
                while (i <= limit) {
                    val absPos = filePos + i
                    // Skip the very beginning of the file (offset 0..32 can be HEIC's own ftyp box)
                    if (absPos >= 1024L) {
                        // Check Samsung `MotionPhoto_Data`
                        if (i + SAMSUNG_MARKER.size + 12 <= totalInBuf && matchesBytes(buf, i, SAMSUNG_MARKER)) {
                            val mp4Start = i + SAMSUNG_MARKER.size
                            if (isMp4HeaderAt(buf, mp4Start, totalInBuf)) {
                                return@use filePos + mp4Start
                            }
                        }
                        // Check `ftyp` at i + 4 (so MP4 box starts at i)
                        if (buf[i + 4] == FTYP[0] &&
                            buf[i + 5] == FTYP[1] &&
                            buf[i + 6] == FTYP[2] &&
                            buf[i + 7] == FTYP[3] &&
                            isMp4HeaderAt(buf, i, totalInBuf)
                        ) {
                            // Ensure remaining data is at least 16KB (real video, not tiny metadata box)
                            if (totalSize <= 0L || (totalSize - absPos) >= 16_384L) {
                                return@use absPos
                            }
                        }
                    }
                    i++
                }

                // Keep tail overlap for next chunk
                val keep = minOf(overlap, totalInBuf)
                System.arraycopy(buf, totalInBuf - keep, buf, 0, keep)
                filePos += (totalInBuf - keep)
                validLen = keep
            }
            null
        }
    }.getOrNull()

    private fun isMp4HeaderAt(buf: ByteArray, offset: Int, len: Int): Boolean {
        if (offset + 12 > len) return false
        val boxSize = ((buf[offset].toInt() and 0xFF) shl 24) or
            ((buf[offset + 1].toInt() and 0xFF) shl 16) or
            ((buf[offset + 2].toInt() and 0xFF) shl 8) or
            (buf[offset + 3].toInt() and 0xFF)
        if (boxSize < 16 || boxSize > 128) return false
        if (buf[offset + 4] != FTYP[0] ||
            buf[offset + 5] != FTYP[1] ||
            buf[offset + 6] != FTYP[2] ||
            buf[offset + 7] != FTYP[3]
        ) return false
        val brand = String(buf, offset + 8, 4, StandardCharsets.US_ASCII)
        return brand in VALID_MP4_BRANDS
    }

    private fun matchesBytes(buf: ByteArray, offset: Int, target: ByteArray): Boolean {
        for (j in target.indices) {
            if (buf[offset + j] != target[j]) return false
        }
        return true
    }

    private fun requireOriginalIfPermitted(context: Context, uri: Uri): Uri {
        return if (
            Build.VERSION.SDK_INT >= 29 &&
            uri.authority == MediaStore.AUTHORITY &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri)
        } else {
            uri
        }
    }
}
