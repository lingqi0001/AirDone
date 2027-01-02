package com.moss.notes.editor
import com.moss.notes.R

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.moss.notes.data.DrawingPointModel
import com.moss.notes.data.DrawingStrokeModel
import com.moss.notes.data.NoteAttachmentModel
import com.moss.notes.sync.NotesEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.quince_mobile.NPart
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Stroke representation for exporting drawing canvas strokes to a persisted PNG attachment.
 */
data class DrawingStrokeData(
    val points: List<Pair<Float, Float>>,
    val colorArgb: Int,
    val strokeWidthPx: Float = 8f,
    val isEraser: Boolean = false,
)

/**
 * Real Android [MediaRecorder] wrapper for Notes audio & call recordings.
 * Saves AAC/M4A files under `filesDir/attachments/`.
 */
class NoteAudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L

    var isRecording: Boolean = false
        private set

    fun elapsedSeconds(): Int {
        if (!isRecording || startTimeMs == 0L) return 0
        return ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(0)
    }

    fun maxAmplitude(): Int = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)

    fun start(titlePrefix: String = context.getString(R.string.media_new_recording)): Result<File> = runCatching {
        stopInternal(deleteFile = true)
        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        val file = File(dir, "recording_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioChannels(1)
            setAudioEncodingBitRate(128_000)
            setAudioSamplingRate(44_100)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        outputFile = file
        startTimeMs = System.currentTimeMillis()
        isRecording = true
        file
    }

    fun stop(displayName: String = context.getString(R.string.media_new_recording)): NoteAttachmentModel? {
        if (!isRecording) return null
        val fallbackDuration = elapsedSeconds().coerceAtLeast(1)
        val file = outputFile
        val ok = runCatching {
            recorder?.stop()
        }.isSuccess
        stopInternal(deleteFile = !ok)
        if (!ok || file == null || !file.exists() || file.length() == 0L) return null
        patchM4aMajorBrand(file)
        val realDuration = NoteAttachmentFileOps.probeMediaDurationSeconds(file.absolutePath) ?: fallbackDuration
        return NoteAttachmentModel(
            id = "audio-${UUID.randomUUID()}",
            kind = "audio",
            name = displayName,
            title = displayName,
            uti = "com.apple.m4a-audio",
            sizeBytes = file.length(),
            localPath = file.absolutePath,
            durationSeconds = realDuration,
            recordedAtEpochSec = System.currentTimeMillis() / 1000L,
        )
    }

    /**
     * Sets the MP4 `ftyp` major brand to `M4A ` so Apple AVFoundation / iCloud Notes treats
     * Android MediaRecorder MPEG-4 AAC output as a native Apple M4A voice recording.
     */
    private fun patchM4aMajorBrand(file: File) {
        runCatching {
            java.io.RandomAccessFile(file, "rw").use { raf ->
                if (raf.length() < 16L) return
                val header = ByteArray(12)
                raf.readFully(header)
                if (header[4] == 'f'.code.toByte() &&
                    header[5] == 't'.code.toByte() &&
                    header[6] == 'y'.code.toByte() &&
                    header[7] == 'p'.code.toByte()
                ) {
                    raf.seek(8L)
                    raf.write(byteArrayOf('M'.code.toByte(), '4'.code.toByte(), 'A'.code.toByte(), ' '.code.toByte()))
                }
            }
        }
    }

    fun cancel() {
        stopInternal(deleteFile = true)
    }

    private fun stopInternal(deleteFile: Boolean) {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        isRecording = false
        startTimeMs = 0L
        if (deleteFile) {
            outputFile?.delete()
        }
        outputFile = null
    }
}

/**
 * Real Android [MediaPlayer] wrapper for audio/recording card playback with play/pause/seek/progress.
 */
class NoteAudioPlayer {
    private var player: MediaPlayer? = null
    private var currentPath: String? = null

    var isPlaying: Boolean = false
        private set

    fun currentPositionMs(): Int = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
    fun durationMs(): Int = runCatching { player?.duration ?: 0 }.getOrDefault(0)
    fun activePath(): String? = currentPath

    fun playOrResume(
        path: String,
        onCompletion: () -> Unit = {},
        onError: (String) -> Unit = {},
    ): Result<Unit> = runCatching {
        val file = File(path)
        require(file.exists() && file.length() > 0L) { "Audio file is missing or not downloaded yet" }
        if (currentPath == path && player != null) {
            player?.start()
            isPlaying = true
            return@runCatching
        }
        stop()
        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            setDataSource(path)
            setOnCompletionListener {
                this@NoteAudioPlayer.isPlaying = false
                onCompletion()
            }
            setOnErrorListener { _, what, extra ->
                stop()
                onError("Audio playback failed ($what/$extra)")
                true
            }
            prepare()
            start()
        }
        player = mp
        currentPath = path
        isPlaying = true
    }.onFailure {
        stop()
        if (path.contains("icloud_attachments")) {
            runCatching { File(path).delete() }
        }
        onError(it.message ?: "Audio playback failed")
    }

    fun pause() {
        runCatching {
            if (player?.isPlaying == true) {
                player?.pause()
            }
        }
        isPlaying = false
    }

    fun seekTo(positionMs: Int) {
        runCatching {
            val dur = player?.duration ?: 0
            player?.seekTo(positionMs.coerceIn(0, dur))
        }
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        currentPath = null
        isPlaying = false
    }
}

/**
 * Handles photo/video/file/scan imports, FileProvider sharing, SAF "Save to Files",
 * attachment renaming, and iCloud attachment download/caching via `Account.noteAttachment*`.
 */
object NoteAttachmentFileOps {

    /** Probes media duration in whole seconds (at least 1s if non-zero) using [MediaMetadataRetriever]. */
    fun probeMediaDurationSeconds(path: String): Int? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: return@runCatching null
            if (ms <= 0L) null else ((ms + 500L) / 1000L).toInt().coerceAtLeast(1)
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    /** Creates an SAF [Intent.ACTION_CREATE_DOCUMENT] intent to save an attachment to "Files". */
    fun createSaveToFilesIntent(attachment: NoteAttachmentModel): Intent {
        val mime = mimeTypeForAttachment(attachment)
        val fileName = suggestedFileName(attachment)
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            putExtra(Intent.EXTRA_TITLE, fileName)
        }
    }

    /** Writes a local attachment file into a user-selected SAF destination [Uri]. */
    suspend fun copyFileToDestinationUri(
        context: Context,
        sourcePath: String,
        destinationUri: Uri,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(sourcePath)
            if (!src.exists()) return@withContext false
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                src.inputStream().use { input -> input.copyTo(out) }
            } != null
        }.getOrDefault(false)
    }

    /**
     * Copies an attachment file into `cacheDir/shared/` and returns a `FileProvider` content URI
     * suitable for sharing, viewing externally, or placing onto the clipboard.
     */
    fun getShareableContentUri(context: Context, attachment: NoteAttachmentModel): Pair<Uri, String>? {
        val src = attachment.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L } ?: return null
        val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val shareFile = File(sharedDir, suggestedFileName(attachment))
        if (src.absolutePath != shareFile.absolutePath) {
            src.copyTo(shareFile, overwrite = true)
        }
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, shareFile)
        return contentUri to mimeTypeForAttachment(attachment)
    }

    /**
     * Builds a share [Intent] backed by `FileProvider` (`${applicationId}.fileprovider`).
     * Copies files into `cacheDir/shared/` if they are outside configured provider paths.
     */
    fun createShareAttachmentIntent(context: Context, attachment: NoteAttachmentModel): Intent? {
        val (contentUri, mime) = getShareableContentUri(context, attachment) ?: return null
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, attachment.title ?: attachment.name)
            clipData = ClipData.newUri(context.contentResolver, attachment.title ?: attachment.name, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, context.getString(R.string.media_share_attachment, attachment.title ?: attachment.name))
    }

    /** Opens an attachment in an external viewer app via `FileProvider`. */
    fun openAttachmentExternally(context: Context, attachment: NoteAttachmentModel): Boolean {
        val (contentUri, mime) = getShareableContentUri(context, attachment) ?: return false
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, attachment.title ?: attachment.name))
            true
        }.getOrDefault(false)
    }

    /** Places a `FileProvider` URI for the attachment onto the system clipboard. */
    fun copyAttachmentToClipboard(context: Context, attachment: NoteAttachmentModel): Boolean {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        val label = attachment.title ?: attachment.name
        val (contentUri, _) = getShareableContentUri(context, attachment) ?: run {
            cm.setPrimaryClip(ClipData.newPlainText(label, label))
            return false
        }
        cm.setPrimaryClip(ClipData.newUri(context.contentResolver, label, contentUri))
        return true
    }

    /** Sends a PDF document or image attachment to Android's system print dialog. */
    fun printAttachment(context: Context, attachment: NoteAttachmentModel): Boolean {
        val src = attachment.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L } ?: return false
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val jobName = (attachment.title ?: attachment.name).ifBlank { "Attachment" }
        val isPdf = mimeTypeForAttachment(attachment) == "application/pdf" ||
            src.extension.equals("pdf", ignoreCase = true) ||
            attachment.kind == "document"

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(suggestedFileName(attachment))
                    .setContentType(
                        if (isPdf) PrintDocumentInfo.CONTENT_TYPE_DOCUMENT
                        else PrintDocumentInfo.CONTENT_TYPE_PHOTO,
                    )
                    .setPageCount(if (isPdf) PrintDocumentInfo.PAGE_COUNT_UNKNOWN else 1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback,
            ) {
                runCatching {
                    if (isPdf) {
                        src.inputStream().use { input ->
                            java.io.FileOutputStream(destination.fileDescriptor).use { out ->
                                input.copyTo(out)
                            }
                        }
                    } else {
                        val bmp = decodeDisplayBitmap(src.absolutePath, maxDimPx = 2048)
                            ?: error("Unable to decode image")
                        val doc = PdfDocument()
                        val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, 1).create()
                        val page = doc.startPage(pageInfo)
                        page.canvas.drawBitmap(bmp, 0f, 0f, null)
                        doc.finishPage(page)
                        java.io.FileOutputStream(destination.fileDescriptor).use { out ->
                            doc.writeTo(out)
                        }
                        doc.close()
                        bmp.recycle()
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure { err ->
                    callback.onWriteFailed(err.message)
                }
            }
        }
        return runCatching {
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            true
        }.getOrDefault(false)
    }

    /** Formats a byte count compactly, matching Apple Notes ("58 MB", "424 KB"). */
    fun formatFileSize(bytes: Long?): String? {
        if (bytes == null || bytes <= 0L) return null
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(java.util.Locale.getDefault(), "%.1f GB", gb)
            mb >= 10.0 -> "${mb.toInt()} MB"
            mb >= 1.0 -> String.format(java.util.Locale.getDefault(), "%.1f MB", mb)
            kb >= 1.0 -> "${kb.toInt()} KB"
            else -> "$bytes B"
        }
    }

    /**
     * Decodes a local image file at high resolution using Android 10+ [ImageDecoder],
     * automatically applying EXIF orientation and supporting HEIC/JPEG/PNG/WebP/GIF.
     */
    fun decodeDisplayBitmap(path: String, maxDimPx: Int = 2048): Bitmap? = runCatching {
        val file = File(path)
        if (!file.exists() || file.length() == 0L) return null
        val source = ImageDecoder.createSource(file)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val maxSide = maxOf(w, h)
            if (maxSide > maxDimPx && maxSide > 0) {
                val scale = maxDimPx.toFloat() / maxSide.toFloat()
                decoder.setTargetSize(
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1),
                )
            }
        }
    }.getOrNull()

    fun cachedPreviewFile(context: Context, attachmentId: String): File? {
        val cacheDir = File(context.cacheDir, "icloud_attachments")
        return cacheDir.listFiles()
            ?.firstOrNull { it.name.startsWith("${attachmentId}_preview_") && it.length() > 0L }
    }

    fun cachedFullFile(context: Context, attachmentId: String): File? {
        val cacheDir = File(context.cacheDir, "icloud_attachments")
        return cacheDir.listFiles()
            ?.firstOrNull {
                it.name.startsWith("${attachmentId}_") &&
                    !it.name.startsWith("${attachmentId}_preview_") &&
                    it.length() > 0L
            }
    }

    /** Renames an attachment inside [attachments] by ID. */
    fun renameAttachment(
        attachments: List<NoteAttachmentModel>,
        attachmentId: String,
        newName: String,
    ): List<NoteAttachmentModel> {
        val clean = newName.trim().ifEmpty { return attachments }
        return attachments.map {
            if (it.id == attachmentId) it.copy(name = clean, title = clean) else it
        }
    }

    /**
     * Imports a user-picked photo, video, file, or scanned document [Uri] (from
     * `ActivityResultContracts.PickVisualMedia`, `OpenDocument`, `GetContent`, or camera/scan)
     * into `filesDir/attachments/` and returns a persisted [NoteAttachmentModel].
     */
    suspend fun importUriToAttachment(
        context: Context,
        uri: Uri,
        forcedKind: String? = null,
    ): NoteAttachmentModel? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri).orEmpty()
            var displayName = queryDisplayName(context, uri)
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?: displayName?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() }
                ?: "bin"
            if (displayName.isNullOrBlank()) {
                displayName = "attachment_${System.currentTimeMillis()}.$ext"
            }

            val dir = File(context.filesDir, "attachments").apply { mkdirs() }
            val dest = File(dir, "${UUID.randomUUID()}_$displayName")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            } ?: return@withContext null

            val inferredKind = forcedKind ?: when {
                mime.startsWith("image/") -> "image"
                mime.startsWith("video/") -> "video"
                mime.startsWith("audio/") -> "audio"
                mime == "application/pdf" -> "document"
                else -> "file"
            }

            NoteAttachmentModel(
                id = "att-${UUID.randomUUID()}",
                kind = inferredKind,
                name = displayName,
                title = displayName,
                uti = utiForMime(mime),
                sizeBytes = dest.length(),
                localPath = dest.absolutePath,
            )
        }.getOrNull()
    }

    /**
     * Resolves an iCloud attachment via `Account.noteAttachment` and downloads its binary
     * payload via `Account.noteAttachmentFile` into `cacheDir/icloud_attachments/`.
     */
    suspend fun resolveICloudAttachmentFile(
        context: Context,
        attachmentId: String,
        part: NPart = NPart.FILE,
    ): Result<Pair<NoteAttachmentModel, File>> = withContext(Dispatchers.IO) {
        runCatching {
            val account = NotesEngine.account(context)
            val meta = account.noteAttachment(attachmentId)
            val cacheDir = File(context.cacheDir, "icloud_attachments").apply { mkdirs() }
            val suffix = if (part == NPart.PICTURE) "_preview" else ""
            val safeName = meta.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(cacheDir, "${attachmentId}${suffix}_$safeName")
            if (!destFile.exists() || destFile.length() == 0L) {
                account.noteAttachmentFile(attachmentId, part, destFile.absolutePath)
            }
            val model = NoteAttachmentModel(
                id = attachmentId,
                kind = meta.kind,
                name = meta.name,
                uti = meta.uti,
                sizeBytes = meta.size?.toLong() ?: destFile.length(),
                title = meta.title,
                url = meta.url,
                localPath = destFile.absolutePath,
            )
            model to destFile
        }
    }

    /**
     * Resolves a playable local file path for an audio/call-recording attachment:
     * 1. Existing non-empty [NoteAttachmentModel.localPath]
     * 2. Generated local WAV preview for offline sample call-recording fixtures (`att-call-*`)
     * 3. iCloud download via [resolveICloudAttachmentFile] (`NPart.FILE`).
     */
    suspend fun ensurePlayableAudioPath(
        context: Context,
        attachment: NoteAttachmentModel,
    ): Result<String> = withContext(Dispatchers.IO) {
        val existing = attachment.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (existing != null) return@withContext Result.success(existing.absolutePath)

        if (attachment.id.startsWith("att-call-")) {
            return@withContext runCatching {
                val sampleDir = File(context.cacheDir, "sample_audio").apply { mkdirs() }
                val wavFile = File(sampleDir, "${attachment.id}.wav")
                if (!wavFile.exists() || wavFile.length() < 1024L) {
                    writeSampleRecordingWav(wavFile, durationSec = 8)
                }
                wavFile.absolutePath
            }
        }

        resolveICloudAttachmentFile(context, attachment.id, NPart.FILE).map { (_, file) ->
            require(file.exists() && file.length() > 0L) { context.getString(R.string.media_err_audio_empty) }
            file.absolutePath
        }
    }

    /**
     * Resolves a displayable full-resolution file path for a drawing or image attachment:
     * - For `drawing`: prefers `NPart.PICTURE` (`FallbackImage` rendering), falls back to `NPart.FILE`.
     * - For `image`: shows cached `_preview_` immediately via [onPreviewReady] if available,
     *   then downloads full-resolution `NPart.FILE`, falling back to `NPart.PICTURE` only if needed.
     */
    suspend fun ensureDisplayableImagePath(
        context: Context,
        attachment: NoteAttachmentModel,
        onPreviewReady: (suspend (String) -> Unit)? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        val isDrawing = attachment.kind == "drawing"
        val existing = attachment.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (isDrawing) {
            if (existing != null) return@withContext Result.success(existing.absolutePath)
            val previewRes = resolveICloudAttachmentFile(context, attachment.id, NPart.PICTURE)
            val previewFile = previewRes.getOrNull()?.second?.takeIf { it.exists() && it.length() > 0L }
            if (previewFile != null) return@withContext Result.success(previewFile.absolutePath)
            return@withContext resolveICloudAttachmentFile(context, attachment.id, NPart.FILE).map { (_, file) ->
                require(file.exists() && file.length() > 0L) { context.getString(R.string.media_err_image_empty) }
                file.absolutePath
            }
        }

        // Full-resolution image already present (local import or downloaded NPart.FILE).
        if (existing != null && !existing.name.contains("_preview_")) {
            return@withContext Result.success(existing.absolutePath)
        }
        val cachedFull = cachedFullFile(context, attachment.id)
        if (cachedFull != null) {
            return@withContext Result.success(cachedFull.absolutePath)
        }

        val quickPreview = existing?.takeIf { it.name.contains("_preview_") }
            ?: cachedPreviewFile(context, attachment.id)
        if (quickPreview != null) {
            onPreviewReady?.invoke(quickPreview.absolutePath)
        }

        val fullRes = resolveICloudAttachmentFile(context, attachment.id, NPart.FILE)
        val fullFile = fullRes.getOrNull()?.second?.takeIf { it.exists() && it.length() > 0L }
        if (fullFile != null) {
            return@withContext Result.success(fullFile.absolutePath)
        }

        if (quickPreview != null) {
            return@withContext Result.success(quickPreview.absolutePath)
        }

        resolveICloudAttachmentFile(context, attachment.id, NPart.PICTURE).map { (_, file) ->
            require(file.exists() && file.length() > 0L) { context.getString(R.string.media_err_image_empty) }
            file.absolutePath
        }
    }

    /**
     * Resolves a local file path for a document (PDF/scan), video, or generic file attachment
     * by checking existing full files and downloading `NPart.FILE` from iCloud if needed.
     */
    suspend fun ensureDocumentFilePath(
        context: Context,
        attachment: NoteAttachmentModel,
    ): Result<String> = withContext(Dispatchers.IO) {
        val existing = attachment.localPath?.let { File(it) }?.takeIf {
            it.exists() && it.length() > 0L && !it.name.contains("_preview_")
        }
        if (existing != null) return@withContext Result.success(existing.absolutePath)

        val cachedFull = cachedFullFile(context, attachment.id)
        if (cachedFull != null) return@withContext Result.success(cachedFull.absolutePath)

        resolveICloudAttachmentFile(context, attachment.id, NPart.FILE).map { (_, file) ->
            require(file.exists() && file.length() > 0L) { context.getString(R.string.editor_err_display_attachment) }
            file.absolutePath
        }
    }

    private fun writeSampleRecordingWav(dest: File, durationSec: Int) {
        val sampleRate = 16_000
        val numSamples = sampleRate * durationSec
        val dataBytes = numSamples * 2
        val pcm = ByteArray(44 + dataBytes)
        fun putAscii(offset: Int, s: String) = s.forEachIndexed { i, c -> pcm[offset + i] = c.code.toByte() }
        fun putIntLE(offset: Int, v: Int) {
            pcm[offset] = (v and 0xFF).toByte()
            pcm[offset + 1] = ((v ushr 8) and 0xFF).toByte()
            pcm[offset + 2] = ((v ushr 16) and 0xFF).toByte()
            pcm[offset + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        fun putShortLE(offset: Int, v: Int) {
            pcm[offset] = (v and 0xFF).toByte()
            pcm[offset + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        putAscii(0, "RIFF")
        putIntLE(4, 36 + dataBytes)
        putAscii(8, "WAVE")
        putAscii(12, "fmt ")
        putIntLE(16, 16)
        putShortLE(20, 1)
        putShortLE(22, 1)
        putIntLE(24, sampleRate)
        putIntLE(28, sampleRate * 2)
        putShortLE(32, 2)
        putShortLE(34, 16)
        putAscii(36, "data")
        putIntLE(40, dataBytes)

        val notes = doubleArrayOf(261.63, 329.63, 392.0, 329.63, 293.66, 349.23, 392.0, 261.63)
        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val segIdx = (t.toInt()).coerceIn(0, notes.lastIndex)
            val segT = t - segIdx
            val env = kotlin.math.sin(kotlin.math.PI * segT.coerceIn(0.0, 1.0)) * 0.24
            val freq = notes[segIdx]
            val sample = (kotlin.math.sin(2.0 * kotlin.math.PI * freq * t) * 0.7 +
                kotlin.math.sin(2.0 * kotlin.math.PI * freq * 2.0 * t) * 0.3) * env
            val s16 = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            putShortLE(44 + i * 2, s16)
        }
        dest.writeBytes(pcm)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun mimeTypeForAttachment(att: NoteAttachmentModel): String {
        val u = att.uti.lowercase()
        when {
            u.contains("pdf") -> return "application/pdf"
            u == "public.jpeg" || u == "public.jpg" -> return "image/jpeg"
            u == "public.png" -> return "image/png"
            u == "public.heic" || u == "public.heif" -> return "image/heic"
            u == "org.webmproject.webp" -> return "image/webp"
            u == "com.compuserve.gif" -> return "image/gif"
            u == "public.tiff" -> return "image/tiff"
            u == "com.apple.quicktime-movie" -> return "video/quicktime"
            u == "public.mpeg-4" -> return "video/mp4"
            u == "com.apple.m4a-audio" || u == "public.mpeg-4-audio" -> return "audio/mp4"
            u == "public.mp3" -> return "audio/mpeg"
            u == "com.microsoft.waveform-audio" -> return "audio/wav"
            u == "public.plain-text" -> return "text/plain"
            u == "public.zip-archive" -> return "application/zip"
            u == "org.openxmlformats.wordprocessingml.document" ->
                return "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            u == "org.openxmlformats.spreadsheetml.sheet" ->
                return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            u == "org.openxmlformats.presentationml.presentation" ->
                return "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        }
        val ext = (att.title ?: att.name).substringAfterLast('.', "").lowercase()
        if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return when (att.kind) {
            "audio" -> "audio/mp4"
            "image", "drawing" -> "image/png"
            "video" -> "video/mp4"
            "scan", "document" -> "application/pdf"
            else -> "*/*"
        }
    }

    private fun suggestedFileName(att: NoteAttachmentModel): String {
        val base = (att.title ?: att.name).ifBlank { "attachment" }
            .replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (base.contains('.')) return base
        val ext = when (att.kind) {
            "audio" -> "m4a"
            "image", "drawing" -> "png"
            "video" -> "mp4"
            "scan", "document" -> "pdf"
            else -> "bin"
        }
        return "$base.$ext"
    }

    private fun utiForMime(mime: String): String = when {
        mime.startsWith("image/png") -> "public.png"
        mime.startsWith("image/jpeg") -> "public.jpeg"
        mime.startsWith("video/") -> "public.movie"
        mime.startsWith("audio/") -> "public.mpeg-4-audio"
        mime == "application/pdf" -> "com.adobe.pdf"
        else -> "public.data"
    }
}

/**
 * Exports drawing canvas strokes into a crisp PNG file under `filesDir/attachments/`
 * and returns a `kind = "drawing"` [NoteAttachmentModel].
 */
object DrawingPngExporter {

    suspend fun exportStrokesToPng(
        context: Context,
        strokes: List<DrawingStrokeData>,
        widthPx: Int = 1080,
        heightPx: Int = 720,
        backgroundColorArgb: Int = AndroidColor.WHITE,
        displayName: String = context.getString(R.string.editor_drawing),
        existingAttachmentId: String? = null,
        extraSpaceAboveDp: Int = 0,
        extraSpaceBelowDp: Int = 0,
        baseImagePath: String? = null,
    ): NoteAttachmentModel = withContext(Dispatchers.IO) {
        val safeW = widthPx.coerceIn(64, 4096)
        val safeH = heightPx.coerceIn(64, 4096)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(backgroundColorArgb)

        if (!baseImagePath.isNullOrBlank()) {
            val baseBmp = runCatching { android.graphics.BitmapFactory.decodeFile(baseImagePath) }.getOrNull()
            if (baseBmp != null) {
                val srcW = baseBmp.width.coerceAtLeast(1).toFloat()
                val srcH = baseBmp.height.coerceAtLeast(1).toFloat()
                val scale = minOf(safeW / srcW, safeH / srcH)
                val dstW = (srcW * scale).toInt().coerceAtLeast(1)
                val dstH = (srcH * scale).toInt().coerceAtLeast(1)
                val left = (safeW - dstW) / 2
                val top = (safeH - dstH) / 2
                canvas.drawBitmap(
                    baseBmp,
                    null,
                    android.graphics.Rect(left, top, left + dstW, top + dstH),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
                )
                baseBmp.recycle()
            }
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            paint.color = if (stroke.isEraser) backgroundColorArgb else stroke.colorArgb
            paint.strokeWidth = stroke.strokeWidthPx.coerceAtLeast(1f)
            if (stroke.points.size == 1) {
                val (x, y) = stroke.points.first()
                canvas.drawPoint(x, y, paint)
            } else {
                val path = Path().apply {
                    moveTo(stroke.points[0].first, stroke.points[0].second)
                    for (i in 1 until stroke.points.size) {
                        val prev = stroke.points[i - 1]
                        val cur = stroke.points[i]
                        val midX = (prev.first + cur.first) / 2f
                        val midY = (prev.second + cur.second) / 2f
                        quadTo(prev.first, prev.second, midX, midY)
                    }
                    val last = stroke.points.last()
                    lineTo(last.first, last.second)
                }
                canvas.drawPath(path, paint)
            }
        }

        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        val file = File(dir, "drawing_${UUID.randomUUID()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()

        val persistedStrokes = strokes.map { s ->
            DrawingStrokeModel(
                points = s.points.map { (x, y) -> DrawingPointModel(x, y) },
                colorArgb = s.colorArgb,
                strokeWidthPx = s.strokeWidthPx,
                isEraser = s.isEraser,
            )
        }

        NoteAttachmentModel(
            id = existingAttachmentId ?: "drawing-${UUID.randomUUID()}",
            kind = "drawing",
            name = "$displayName.png",
            title = displayName,
            uti = "public.png",
            sizeBytes = file.length(),
            localPath = file.absolutePath,
            drawingStrokes = persistedStrokes,
            drawingWidthPx = safeW,
            drawingHeightPx = safeH,
            extraSpaceAboveDp = extraSpaceAboveDp,
            extraSpaceBelowDp = extraSpaceBelowDp,
        )
    }
}

/**
 * Process-wide in-app clipboard for inline PencilKit-style drawings.
 * Mirrors Apple Notes: stores full vector stroke data for lossless in-app Cut/Copy/Paste,
 * while also writing a FileProvider PNG URI to Android's system ClipboardManager for external apps.
 */
object NoteDrawingClipboard {
    var copiedDrawing: NoteAttachmentModel? by mutableStateOf(null)
        private set

    fun copy(context: Context, attachment: NoteAttachmentModel) {
        copiedDrawing = attachment.copy(
            drawingStrokes = attachment.drawingStrokes?.map { s ->
                s.copy(points = s.points.toList())
            },
        )
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val label = attachment.title ?: attachment.name
        val src = attachment.localPath?.let { File(it) }?.takeIf { it.exists() }
        if (src != null) {
            val sharedUri = runCatching {
                val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
                val shareFile = File(sharedDir, "clipboard_${UUID.randomUUID()}.png")
                src.copyTo(shareFile, overwrite = true)
                val authority = "${context.packageName}.fileprovider"
                FileProvider.getUriForFile(context, authority, shareFile)
            }.getOrNull()
            if (sharedUri != null) {
                cm.setPrimaryClip(ClipData.newUri(context.contentResolver, label, sharedUri))
                return
            }
        }
        cm.setPrimaryClip(ClipData.newPlainText(label, label))
    }

    fun materializePasteCopy(context: Context): NoteAttachmentModel? {
        val srcAtt = copiedDrawing ?: return null
        val newLocalPath = srcAtt.localPath?.let { path ->
            val srcFile = File(path)
            if (srcFile.exists()) {
                runCatching {
                    val dir = File(context.filesDir, "attachments").apply { mkdirs() }
                    val destFile = File(dir, "drawing_${UUID.randomUUID()}.png")
                    srcFile.copyTo(destFile, overwrite = true)
                    destFile.absolutePath
                }.getOrDefault(path)
            } else {
                path
            }
        }
        return srcAtt.copy(
            id = "drawing-${UUID.randomUUID()}",
            localPath = newLocalPath,
            drawingStrokes = srcAtt.drawingStrokes?.map { s ->
                s.copy(points = s.points.toList())
            },
        )
    }
}
