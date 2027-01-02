package com.moss.notes.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.notes.R
import com.moss.notes.data.AttachmentCardSize
import com.moss.notes.data.NoteAttachmentModel
import com.moss.notes.editor.NoteAttachmentFileOps
import com.moss.notes.theme.NotesPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.layout.onSizeChanged
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.icons.SfIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.offset

/**
 * Thread-safe bounded bitmap cache for Android's built-in [PdfRenderer].
 */
object PdfPageBitmapCache {
    private val mutex = Mutex()
    private val cache = object : LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    suspend fun getPageCount(path: String): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val file = File(path)
                if (!file.exists() || file.length() == 0L) return@withLock 0
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer -> renderer.pageCount }
                }
            }.getOrDefault(0)
        }
    }

    suspend fun renderPage(
        path: String,
        pageIndex: Int,
        targetWidthPx: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val bucketWidth = ((targetWidthPx + 63) / 64) * 64
        val key = "$path#$pageIndex#$bucketWidth"
        cache.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        mutex.withLock {
            cache.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }
            runCatching {
                val file = File(path)
                if (!file.exists() || file.length() == 0L) return@withLock null
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@withLock null
                        renderer.openPage(pageIndex).use { page ->
                            val safeW = bucketWidth.coerceIn(72, 1600)
                            val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                            val safeH = (safeW * ratio).toInt().coerceIn(72, 2200)
                            val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
                            Canvas(bitmap).drawColor(AndroidColor.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            cache.put(key, bitmap)
                            bitmap
                        }
                    }
                }
            }.getOrNull()
        }
    }
}

/**
 * Custom rounded grid-strip toggle glyph matching iOS 26 Apple Notes PDF viewer header icon.
 */
@Composable
private fun PdfThumbnailStripIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val sw = 1.8.dp.toPx()
        val inset = sw * 0.5f + 1.dp.toPx()
        val w = size.width - inset * 2f
        val h = size.height - inset * 2f
        val top = inset + 2.dp.toPx()
        val boxH = h - 4.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, top),
            size = Size(w, boxH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = sw),
        )
        val splitY = top + boxH * 0.42f
        drawLine(tint, Offset(inset, splitY), Offset(inset + w, splitY), strokeWidth = sw)
        val col1 = inset + w * 0.34f
        val col2 = inset + w * 0.67f
        drawLine(tint, Offset(col1, top), Offset(col1, splitY), strokeWidth = sw * 0.85f)
        drawLine(tint, Offset(col2, top), Offset(col2, splitY), strokeWidth = sw * 0.85f)
    }
}

private fun pdfDisplayTitle(attachment: NoteAttachmentModel): String {
    val raw = attachment.title?.takeIf { it.isNotBlank() } ?: attachment.name
    return raw.removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "PDF" }
}

/**
 * High-resolution photo/image attachment card matching iOS 26 Apple Notes screenshots 1, 5, and 6:
 * - Shows cached preview immediately during initial fetch, then upgrades automatically to full-res `NPart.FILE`
 * - Uses Android 10+ `ImageDecoder` for sharp rendering (HEIC/JPEG/PNG/WebP/GIF + EXIF rotation)
 * - Sharp square corners (0.dp radius, no border) in normal view; `MEDIUM` and `LARGE` both fill width
 * - Tap opens fullscreen zoomable Quick Look; long-press lifts the image with a global blurred scrim menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotePhotoAttachmentCard(
    attachment: NoteAttachmentModel,
    cardSize: AttachmentCardSize,
    menuAnchor: GlasmioMenuAnchorState,
    onResolvedLocalPath: (String) -> Unit,
    onTapOpen: (String) -> Unit,
    onLongPressMenu: () -> Unit,
    isMenuLifted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var bitmap by remember(attachment.id) { mutableStateOf<ImageBitmap?>(null) }
    var resolvedPath by remember(attachment.id) { mutableStateOf(attachment.localPath) }
    var loading by remember(attachment.id) { mutableStateOf(true) }
    var loadError by remember(attachment.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(attachment.id, attachment.localPath) {
        loadError = null
        val pathRes = NoteAttachmentFileOps.ensureDisplayableImagePath(
            context = context,
            attachment = attachment,
            onPreviewReady = { previewPath ->
                val previewBmp = withContext(Dispatchers.IO) {
                    NoteAttachmentFileOps.decodeDisplayBitmap(previewPath, maxDimPx = 1024)?.asImageBitmap()
                }
                if (previewBmp != null && bitmap == null) {
                    bitmap = previewBmp
                    resolvedPath = previewPath
                }
            },
        )
        val path = pathRes.getOrElse { err ->
            loading = false
            if (bitmap == null) {
                loadError = err.message ?: context.getString(R.string.editor_err_load_image)
            }
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            NoteAttachmentFileOps.decodeDisplayBitmap(path, maxDimPx = 2048)?.asImageBitmap()
        }
        if (decoded != null) {
            bitmap = decoded
            resolvedPath = path
            onResolvedLocalPath(path)
        } else if (bitmap == null) {
            loadError = context.getString(R.string.editor_err_decode_image)
        }
        loading = false
    }

    val isSmall = cardSize == AttachmentCardSize.SMALL
    val cardBg = if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    val sizeMod = if (isSmall) {
        Modifier.width(78.dp).heightIn(min = 60.dp, max = 104.dp)
    } else {
        // MEDIUM and LARGE share identical full-width display.
        Modifier.fillMaxWidth()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isMenuLifted) 0f else 1f),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = sizeMod
                .glasmioMenuAnchor(menuAnchor)
                .background(if (bitmap == null) cardBg else Color.Transparent)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        resolvedPath?.let { onTapOpen(it) }
                    },
                    onLongClick = onLongPressMenu,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val img = bitmap
            when {
                img != null -> {
                    Image(
                        bitmap = img,
                        contentDescription = attachment.title ?: attachment.name,
                        contentScale = if (isSmall) ContentScale.Crop else ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (loading && resolvedPath?.contains("_preview_") == true && !isSmall) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
                loading -> {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = colors.secondaryContent,
                            modifier = Modifier.size(16.dp),
                        )
                        if (!isSmall) {
                            Text(
                                text = stringResource(R.string.editor_loading_image),
                                fontSize = 13.sp,
                                color = colors.secondaryContent,
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        text = loadError ?: stringResource(R.string.editor_err_display_attachment),
                        fontSize = 13.sp,
                        color = colors.secondaryContent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Apple Notes iOS 26 PDF document attachment card matching screenshots 1, 2, 3, and 4:
 * - Collapsed (`SMALL` / `MEDIUM`): rounded `#EEEEF2` card with bold title, `PDF文稿 · XX MB` subtitle,
 *   circular chevron-down toggle button, and miniature page-1 thumbnail on the right.
 * - Expanded (`LARGE`): header strip with title + circular chevron-down + yellow thumbnail-strip toggle,
 *   optional horizontal mini-page thumbnail strip, and swipeable multi-page `HorizontalPager` with next-page peek.
 * - Long-press opens Liquid Glass context menu (Quick Look, Share, Save to Files, Print, View As, Copy, Rename, Delete).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotePdfDocumentCard(
    attachment: NoteAttachmentModel,
    cardSize: AttachmentCardSize,
    menuAnchor: GlasmioMenuAnchorState,
    onResolvedLocalPath: (String, Long) -> Unit,
    onToggleExpanded: (Boolean) -> Unit,
    onTapQuickLook: (String) -> Unit,
    onLongPressMenu: () -> Unit,
    isMenuLifted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()

    var localPath by remember(attachment.id) { mutableStateOf(attachment.localPath) }
    var fileSizeBytes by remember(attachment.id) { mutableStateOf(attachment.sizeBytes) }
    var pageCount by remember(attachment.id) { mutableIntStateOf(0) }
    var loading by remember(attachment.id) { mutableStateOf(true) }
    var loadError by remember(attachment.id) { mutableStateOf<String?>(null) }
    var firstThumb by remember(attachment.id) { mutableStateOf<ImageBitmap?>(null) }
    var showThumbnailStrip by remember(attachment.id) { mutableStateOf(true) }

    val pageBitmaps = remember(attachment.id) { mutableStateMapOf<Int, ImageBitmap>() }
    val thumbBitmaps = remember(attachment.id) { mutableStateMapOf<Int, ImageBitmap>() }

    LaunchedEffect(attachment.id, attachment.localPath) {
        loadError = null
        val pathRes = NoteAttachmentFileOps.ensureDocumentFilePath(context, attachment)
        val path = pathRes.getOrElse { err ->
            loading = false
            loadError = err.message ?: context.getString(R.string.editor_err_display_attachment)
            return@LaunchedEffect
        }
        val size = File(path).length()
        localPath = path
        fileSizeBytes = size
        onResolvedLocalPath(path, size)
        val count = PdfPageBitmapCache.getPageCount(path)
        pageCount = count
        if (count > 0) {
            val t = PdfPageBitmapCache.renderPage(path, 0, targetWidthPx = 180)?.asImageBitmap()
            if (t != null) {
                firstThumb = t
                thumbBitmaps[0] = t
            }
        }
        loading = false
    }

    // MEDIUM and LARGE share the identical expanded inline PDF viewer.
    val expanded = cardSize != AttachmentCardSize.SMALL
    val cardBg = if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFEEEEF2)
    val chevronBg = if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFDADADE)
    val titleText = pdfDisplayTitle(attachment)
    val pdfLabel = stringResource(R.string.attach_pdf_document)
    val sizeText = NoteAttachmentFileOps.formatFileSize(fileSizeBytes)
    val subtitle = buildString {
        append(pdfLabel)
        if (sizeText != null) {
            append(" · ")
            append(sizeText)
        } else if (pageCount > 0) {
            append(" · ")
            append(stringResource(R.string.attach_pages_count, pageCount))
        }
    }

    if (!expanded) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .alpha(if (isMenuLifted) 0f else 1f)
                .glasmioMenuAnchor(menuAnchor)
                .clip(ContinuousRoundedRectangle(18.dp))
                .background(cardBg)
                .combinedClickable(
                    onClick = { localPath?.let(onTapQuickLook) },
                    onLongClick = onLongPressMenu,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        loadError != null -> loadError!!
                        loading && fileSizeBytes == null -> stringResource(R.string.attach_loading_pdf)
                        else -> subtitle
                    },
                    fontSize = 13.sp,
                    color = if (loadError != null) NotesPalette.DestructiveRed else colors.secondaryContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(chevronBg)
                    .clickable(onClick = onLongPressMenu),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(
                    systemName = "chevron.down",
                    contentDescription = null,
                    tint = colors.secondaryContent,
                    modifier = Modifier.size(13.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 32.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White)
                    .border(0.5.dp, Color(0x1F000000), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val thumb = firstThumb
                if (thumb != null) {
                    Image(
                        bitmap = thumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (loading) {
                    CircularProgressIndicator(
                        strokeWidth = 1.6.dp,
                        color = colors.secondaryContent,
                        modifier = Modifier.size(14.dp),
                    )
                } else {
                    SfIcon("doc", null, tint = colors.secondaryContent, modifier = Modifier.size(16.dp))
                }
            }
        }
    } else {
        val safePageCount = pageCount.coerceAtLeast(1)
        val pagerState = rememberPagerState(initialPage = 0, pageCount = { safePageCount })
        val stripState = rememberLazyListState()
        var showStripIndicator by remember { mutableStateOf(false) }

        LaunchedEffect(stripState.isScrollInProgress) {
            if (stripState.isScrollInProgress) {
                showStripIndicator = true
            } else {
                delay(600L)
                showStripIndicator = false
            }
        }

        LaunchedEffect(pagerState.currentPage, localPath, pageCount) {
            val path = localPath ?: return@LaunchedEffect
            if (pageCount <= 0) return@LaunchedEffect
            stripState.animateScrollToItem(pagerState.currentPage)
            for (idx in (pagerState.currentPage - 1)..(pagerState.currentPage + 1)) {
                if (idx in 0 until pageCount && !pageBitmaps.containsKey(idx)) {
                    val bmp = PdfPageBitmapCache.renderPage(path, idx, targetWidthPx = 1080)?.asImageBitmap()
                    if (bmp != null) pageBitmaps[idx] = bmp
                }
            }
        }

        Column(
            modifier = modifier
                .fillMaxWidth()
                .alpha(if (isMenuLifted) 0f else 1f)
                .glasmioMenuAnchor(menuAnchor),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header strip matching screenshot 4: tapping header or chevron opens the attachment menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ContinuousRoundedRectangle(14.dp))
                    .background(if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFF5F5F7))
                    .combinedClickable(
                        onClick = onLongPressMenu,
                        onLongClick = onLongPressMenu,
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = titleText,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(chevronBg)
                        .clickable(onClick = onLongPressMenu),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon(
                        systemName = "chevron.down",
                        contentDescription = null,
                        tint = colors.secondaryContent,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { showThumbnailStrip = !showThumbnailStrip },
                    contentAlignment = Alignment.Center,
                ) {
                    PdfThumbnailStripIcon(
                        tint = if (showThumbnailStrip) NotesPalette.Yellow else colors.secondaryContent,
                    )
                }
            }

            // Thumbnail strip matching screenshot 4 (single-driver height + early fade-out to prevent collapse flash)
            val stripProgress by animateFloatAsState(
                targetValue = if (showThumbnailStrip && pageCount > 0) 1f else 0f,
                animationSpec = tween(220),
                label = "pdfThumbStripProgress",
            )
            if (stripProgress > 0.005f && pageCount > 0) {
                val stripContentAlpha = ((stripProgress - 0.18f) / 0.82f).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp * stripProgress)
                        .graphicsLayer {
                            clip = true
                            alpha = stripContentAlpha
                        },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LazyRow(
                        state = stripState,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items((0 until pageCount).toList()) { idx ->
                            val isCurrent = pagerState.currentPage == idx
                            LaunchedEffect(idx, localPath) {
                                val path = localPath ?: return@LaunchedEffect
                                if (!thumbBitmaps.containsKey(idx)) {
                                    val t = PdfPageBitmapCache.renderPage(path, idx, targetWidthPx = 220)?.asImageBitmap()
                                    if (t != null) thumbBitmaps[idx] = t
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(width = 64.dp, height = 46.dp)
                                    .then(
                                        if (isCurrent) Modifier.shadow(4.dp, RoundedCornerShape(8.dp))
                                        else Modifier,
                                    )
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White)
                                    .border(
                                        width = if (isCurrent) 1.5.dp else 0.5.dp,
                                        color = if (isCurrent) NotesPalette.Yellow.copy(alpha = 0.85f) else Color(0x1F000000),
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val tb = thumbBitmaps[idx]
                                if (tb != null) {
                                    Image(
                                        bitmap = tb,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                    // Scroll indicator tracks the thumbnail LazyRow's real scroll position (not selected page)
                    val stripScrollMetrics by remember(stripState) {
                        derivedStateOf {
                            val layoutInfo = stripState.layoutInfo
                            val totalItems = layoutInfo.totalItemsCount
                            val visibleItems = layoutInfo.visibleItemsInfo
                            val viewportWidth = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat()
                            if (totalItems <= 1 || visibleItems.isEmpty() || viewportWidth <= 0f) {
                                Triple(false, 0f, 1f)
                            } else {
                                val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
                                val avgItemSize = visibleItems.sumOf { it.size }.toFloat() / visibleItems.size.toFloat()
                                val itemStep = avgItemSize + spacing
                                val contentPadding = (layoutInfo.beforeContentPadding + layoutInfo.afterContentPadding).toFloat()
                                val totalContentWidth = totalItems * avgItemSize + (totalItems - 1).coerceAtLeast(0) * spacing + contentPadding
                                val maxScrollPx = (totalContentWidth - viewportWidth).coerceAtLeast(0f)
                                if (maxScrollPx <= 1f) {
                                    Triple(false, 0f, 1f)
                                } else {
                                    val currentScrollPx = (stripState.firstVisibleItemIndex * itemStep + stripState.firstVisibleItemScrollOffset)
                                        .coerceIn(0f, maxScrollPx)
                                    val scrollFrac = (currentScrollPx / maxScrollPx).coerceIn(0f, 1f)
                                    val widthFrac = (viewportWidth / totalContentWidth).coerceIn(0.15f, 0.85f)
                                    Triple(true, scrollFrac, widthFrac)
                                }
                            }
                        }
                    }
                    val (canScrollStrip, frac, thumbWidthFrac) = stripScrollMetrics
                    val indicatorAlpha by animateFloatAsState(
                        targetValue = if (showStripIndicator && canScrollStrip) 1f else 0f,
                        animationSpec = tween(if (showStripIndicator) 120 else 260),
                        label = "pdfStripIndicatorAlpha",
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .graphicsLayer { alpha = indicatorAlpha }
                            .clip(Capsule())
                            .background(if (colors.isDark) Color(0xFF2C2C2E) else Color(0x14000000)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(thumbWidthFrac)
                                .height(3.dp)
                                .align(Alignment.CenterStart)
                                .graphicsLayer {
                                    translationX = size.width * ((1f - thumbWidthFrac) / thumbWidthFrac) * frac
                                }
                                .clip(Capsule())
                                .background(if (colors.isDark) Color(0xFF636366) else Color(0xFFC7C7CC)),
                        )
                    }
                }
            }

            // Large swipeable page viewer with right-edge peek matching screenshot 4
            if (pageCount > 0) {
                HorizontalPager(
                    state = pagerState,
                    pageSpacing = 12.dp,
                    contentPadding = PaddingValues(end = if (pageCount > 1) 34.dp else 0.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { pageIdx ->
                    val bmp = pageBitmaps[pageIdx]
                    LaunchedEffect(pageIdx, localPath) {
                        val path = localPath ?: return@LaunchedEffect
                        if (!pageBitmaps.containsKey(pageIdx)) {
                            val rendered = PdfPageBitmapCache.renderPage(path, pageIdx, targetWidthPx = 1080)?.asImageBitmap()
                            if (rendered != null) pageBitmaps[pageIdx] = rendered
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(
                                if (bmp != null && bmp.height > 0) (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.55f, 1.8f)
                                else 0.78f,
                            )
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White)
                            .border(0.6.dp, if (colors.isDark) Color(0xFF3A3A3C) else Color(0x1A000000), RoundedCornerShape(8.dp))
                            .combinedClickable(
                                onClick = { localPath?.let(onTapQuickLook) },
                                onLongClick = onLongPressMenu,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = colors.secondaryContent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            } else if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(ContinuousRoundedRectangle(16.dp))
                        .background(cardBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = colors.secondaryContent, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.attach_loading_pdf), fontSize = 14.sp, color = colors.secondaryContent)
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ContinuousRoundedRectangle(16.dp))
                        .background(cardBg)
                        .padding(18.dp),
                ) {
                    Text(
                        text = loadError ?: stringResource(R.string.editor_err_display_attachment),
                        fontSize = 13.sp,
                        color = NotesPalette.DestructiveRed,
                    )
                }
            }
        }
    }
}

/**
 * Compact Apple Notes card for generic files, videos, and saved website links.
 */
object VideoThumbnailCache {
    private val cache = object : LruCache<String, Pair<Bitmap?, Long>>(16) {}

    suspend fun load(path: String): Pair<Bitmap?, Long> {
        cache.get(path)?.let { return it }
        return withContext(Dispatchers.IO) {
            var bmp: Bitmap? = null
            var durationMs = 0L
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(path)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val raw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                if (raw != null) {
                    val maxW = 720
                    bmp = if (raw.width > maxW && raw.width > 0) {
                        val h = (raw.height.toFloat() * maxW / raw.width).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(raw, maxW, h, true).also {
                            if (it !== raw) raw.recycle()
                        }
                    } else {
                        raw
                    }
                }
            }
            runCatching { retriever.release() }
            val result = bmp to durationMs
            cache.put(path, result)
            result
        }
    }
}

private fun formatVideoDuration(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSec = (durationMs / 1000L).coerceAtLeast(1L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

@Composable
private fun TextureVideoSurface(
    localPath: String,
    isPlaying: Boolean,
    playbackSpeed: Float,
    volumeFraction: Float,
    seekRequest: Pair<Int, Long>?,
    onPrepared: (MediaPlayer, Int) -> Unit,
    onPositionUpdate: (Int) -> Unit,
    onCompletion: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var mediaPlayer by remember(localPath) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(localPath) { mutableStateOf(false) }

    DisposableEffect(localPath) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            mediaPlayer = null
            prepared = false
        }
    }

    LaunchedEffect(mediaPlayer, prepared, isPlaying) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        runCatching {
            if (isPlaying && !mp.isPlaying) mp.start()
            else if (!isPlaying && mp.isPlaying) mp.pause()
        }
    }

    LaunchedEffect(mediaPlayer, prepared, playbackSpeed) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!prepared || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return@LaunchedEffect
        runCatching {
            val wasPlaying = mp.isPlaying
            val params = mp.playbackParams
            params.speed = playbackSpeed
            mp.playbackParams = params
            if (!wasPlaying) mp.pause()
        }
    }

    LaunchedEffect(mediaPlayer, prepared, volumeFraction) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        val v = if (volumeFraction <= 0.005f) 0f else 1f
        runCatching { mp.setVolume(v, v) }
    }

    LaunchedEffect(seekRequest) {
        val req = seekRequest ?: return@LaunchedEffect
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        runCatching { mp.seekTo(req.first) }
    }

    LaunchedEffect(mediaPlayer, prepared, isPlaying) {
        while (true) {
            val mp = mediaPlayer
            if (mp != null && prepared) {
                val pos = runCatching { mp.currentPosition }.getOrDefault(0).coerceAtLeast(0)
                onPositionUpdate(pos)
            }
            delay(100L)
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                fun updateTransform(viewW: Int, viewH: Int, videoW: Int, videoH: Int) {
                    if (viewW <= 0 || viewH <= 0 || videoW <= 0 || videoH <= 0) return
                    val viewRatio = viewW.toFloat() / viewH.toFloat()
                    val videoRatio = videoW.toFloat() / videoH.toFloat()
                    val scaleX: Float
                    val scaleY: Float
                    if (videoRatio > viewRatio) {
                        scaleX = 1f
                        scaleY = viewRatio / videoRatio
                    } else {
                        scaleX = videoRatio / viewRatio
                        scaleY = 1f
                    }
                    val matrix = Matrix().apply {
                        setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
                    }
                    setTransform(matrix)
                }

                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    private var activeSurface: Surface? = null
                    private var vidW = 0
                    private var vidH = 0

                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                        val surface = Surface(st)
                        activeSurface = surface
                        val mp = MediaPlayer()
                        mediaPlayer = mp
                        runCatching {
                            mp.setDataSource(ctx, Uri.fromFile(File(localPath)))
                            mp.setSurface(surface)
                            mp.isLooping = false
                            mp.setOnVideoSizeChangedListener { _, w, h ->
                                vidW = w
                                vidH = h
                                updateTransform(this@apply.width, this@apply.height, w, h)
                            }
                            mp.setOnPreparedListener { ready ->
                                prepared = true
                                vidW = ready.videoWidth
                                vidH = ready.videoHeight
                                updateTransform(this@apply.width, this@apply.height, vidW, vidH)
                                if (playbackSpeed != 1.0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    runCatching {
                                        val p = ready.playbackParams
                                        p.speed = playbackSpeed
                                        ready.playbackParams = p
                                    }
                                }
                                onPrepared(ready, ready.duration.coerceAtLeast(0))
                                if (isPlaying) ready.start()
                            }
                            mp.setOnCompletionListener { onCompletion() }
                            mp.prepareAsync()
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                        updateTransform(width, height, vidW, vidH)
                    }

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        runCatching {
                            mediaPlayer?.stop()
                            mediaPlayer?.release()
                        }
                        mediaPlayer = null
                        prepared = false
                        activeSurface?.release()
                        activeSurface = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        },
        modifier = modifier.fillMaxSize(),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteVideoAttachmentCard(
    attachment: NoteAttachmentModel,
    cardSize: AttachmentCardSize,
    menuAnchor: GlasmioMenuAnchorState,
    onResolvedLocalPath: (String, Long) -> Unit,
    onTapPlay: (String) -> Unit,
    onLongPressMenu: () -> Unit,
    isMenuLifted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxStreamVol = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }
    var resolvedPath by remember(attachment.id, attachment.localPath) {
        mutableStateOf(attachment.localPath?.takeIf { File(it).exists() && File(it).length() > 0L })
    }
    var loading by remember(attachment.id) { mutableStateOf(resolvedPath == null) }
    var thumbBitmap by remember(attachment.id) { mutableStateOf<ImageBitmap?>(null) }
    var durationMs by remember(attachment.id) { mutableStateOf((attachment.durationSeconds ?: 0) * 1000L) }

    // Inline (小窗) playback state matching iOS 26 Notes screenshots
    var inlineActive by remember(attachment.id) { mutableStateOf(false) }
    var inlinePlaying by remember(attachment.id) { mutableStateOf(false) }
    var inlinePosMs by remember(attachment.id) { mutableIntStateOf(0) }
    var inlineDurMs by remember(attachment.id) { mutableIntStateOf(((attachment.durationSeconds ?: 0) * 1000).coerceAtLeast(0)) }
    var inlineControlsVisible by remember(attachment.id) { mutableStateOf(true) }
    var inlineVolExpanded by remember(attachment.id) { mutableStateOf(false) }
    var inlineVolFrac by remember(attachment.id) {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxStreamVol
        mutableFloatStateOf((cur.toFloat() / maxStreamVol.toFloat()).coerceIn(0f, 1f))
    }
    var inlineSpeed by remember(attachment.id) { mutableFloatStateOf(1.0f) }
    var showInlineSpeedMenu by remember(attachment.id) { mutableStateOf(false) }
    val inlineSpeedAnchor = rememberGlasmioMenuAnchorState()
    var seekReq by remember(attachment.id) { mutableStateOf<Pair<Int, Long>?>(null) }
    var lastTouchMs by remember(attachment.id) { mutableStateOf(System.currentTimeMillis()) }

    fun touchInline() { lastTouchMs = System.currentTimeMillis() }

    LaunchedEffect(attachment.id, attachment.localPath) {
        val existing = attachment.localPath?.takeIf { File(it).exists() && File(it).length() > 0L }
        val path = existing ?: run {
            loading = true
            NoteAttachmentFileOps.ensureDocumentFilePath(context, attachment).getOrNull()
        }
        loading = false
        if (path != null) {
            resolvedPath = path
            val size = runCatching { File(path).length() }.getOrDefault(attachment.sizeBytes ?: 0L)
            if (attachment.localPath != path || (attachment.sizeBytes ?: 0L) != size) {
                onResolvedLocalPath(path, size)
            }
            val (bmp, dur) = VideoThumbnailCache.load(path)
            if (bmp != null) thumbBitmap = bmp.asImageBitmap()
            if (dur > 0L) {
                durationMs = dur
                if (inlineDurMs <= 0) inlineDurMs = dur.toInt()
            }
        }
    }

    LaunchedEffect(inlineActive, inlineControlsVisible, inlinePlaying, inlineVolExpanded, showInlineSpeedMenu, lastTouchMs) {
        if (inlineActive && inlineControlsVisible && inlinePlaying && !inlineVolExpanded && !showInlineSpeedMenu) {
            delay(3500L)
            if (inlinePlaying && !inlineVolExpanded && !showInlineSpeedMenu) {
                inlineControlsVisible = false
            }
        }
    }

    val shape = ContinuousRoundedRectangle(14.dp)
    val cardModifier = if (cardSize == AttachmentCardSize.SMALL) {
        Modifier.width(180.dp).height(116.dp)
    } else {
        Modifier.fillMaxWidth().aspectRatio(16f / 9f)
    }
    val durationText = formatVideoDuration(durationMs)
    val inlineVolWidth by animateDpAsState(
        targetValue = if (inlineVolExpanded) 148.dp else 36.dp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "inlineVideoVolWidth",
    )

    Box(
        modifier = modifier
            .then(cardModifier)
            .graphicsLayer { alpha = if (isMenuLifted) 0.0f else 1f }
            .glasmioMenuAnchor(menuAnchor)
            .clip(shape)
            .background(Color.Black)
            .border(0.6.dp, if (colors.isDark) Color(0xFF3A3A3C) else Color(0x1F000000), shape),
        contentAlignment = Alignment.Center,
    ) {
        val readyPath = resolvedPath
        if (inlineActive && readyPath != null && cardSize != AttachmentCardSize.SMALL) {
            // Live inline (小窗) playback with TextureView + real Liquid Glass controls!
            GlasmioTheme(isDark = true) {
                GlasmioBackdropHost(
                    modifier = Modifier.fillMaxSize(),
                    sampledContent = { _ ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onTap = {
                                            if (inlineVolExpanded) inlineVolExpanded = false
                                            else inlineControlsVisible = !inlineControlsVisible
                                            touchInline()
                                        },
                                        onLongPress = { onLongPressMenu() },
                                    )
                                },
                        ) {
                            TextureVideoSurface(
                                localPath = readyPath,
                                isPlaying = inlinePlaying,
                                playbackSpeed = inlineSpeed,
                                volumeFraction = inlineVolFrac,
                                seekRequest = seekReq,
                                onPrepared = { _, dur ->
                                    if (dur > 0) {
                                        inlineDurMs = dur
                                        durationMs = dur.toLong()
                                    }
                                },
                                onPositionUpdate = { pos -> inlinePosMs = pos },
                                onCompletion = {
                                    inlinePlaying = false
                                    inlineControlsVisible = true
                                },
                            )
                        }
                    },
                    overlayContent = { _ ->
                        Box(Modifier.fillMaxSize()) {
                            AnimatedVisibility(
                                visible = inlineControlsVisible,
                                enter = fadeIn(tween(160)),
                                exit = fadeOut(tween(200)),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp),
                                ) {
                                    // Top row: Expand to Fullscreen + Share pill (left), expandable Volume capsule (right)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            GlassSurface(
                                                style = GlassSurfaceStyle.Navigation,
                                                shape = CircleShape,
                                                onClick = {
                                                    inlinePlaying = false
                                                    inlineActive = false
                                                    onTapPlay(readyPath)
                                                },
                                                modifier = Modifier.size(36.dp),
                                            ) {
                                                SfIcon("arrow.up.left.and.arrow.down.right", null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            }
                                            GlassSurface(
                                                style = GlassSurfaceStyle.Navigation,
                                                shape = CircleShape,
                                                onClick = {
                                                    touchInline()
                                                    NoteAttachmentFileOps.createShareAttachmentIntent(context, attachment.copy(localPath = readyPath))?.let { intent ->
                                                        runCatching { context.startActivity(intent) }
                                                    }
                                                },
                                                modifier = Modifier.size(36.dp),
                                            ) {
                                                SfIcon("square.and.arrow.up", null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = CircleShape,
                                            onClick = if (!inlineVolExpanded) {
                                                {
                                                    inlineVolExpanded = true
                                                    touchInline()
                                                }
                                            } else null,
                                            modifier = Modifier
                                                .width(inlineVolWidth)
                                                .height(36.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = if (inlineVolExpanded) 10.dp else 0.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = if (inlineVolExpanded) Arrangement.spacedBy(8.dp) else Arrangement.Center,
                                            ) {
                                                if (inlineVolExpanded) {
                                                    var sw by remember { mutableIntStateOf(1) }
                                                    fun setVol(f: Float) {
                                                        val c = f.coerceIn(0f, 1f)
                                                        inlineVolFrac = c
                                                        runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, (c * maxStreamVol).toInt(), 0) }
                                                        touchInline()
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(24.dp)
                                                            .onSizeChanged { sw = it.width.coerceAtLeast(1) }
                                                            .pointerInput(Unit) { detectTapGestures { setVol(it.x / sw.toFloat()) } }
                                                            .pointerInput(Unit) {
                                                                detectHorizontalDragGestures { ch, _ ->
                                                                    ch.consume()
                                                                    setVol(ch.position.x / sw.toFloat())
                                                                }
                                                            },
                                                        contentAlignment = Alignment.CenterStart,
                                                    ) {
                                                        Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0x55FFFFFF))) {
                                                            Box(Modifier.fillMaxWidth(inlineVolFrac).height(5.dp).clip(CircleShape).background(Color.White))
                                                        }
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(if (inlineVolExpanded) 26.dp else 36.dp)
                                                        .clip(CircleShape)
                                                        .then(
                                                            if (inlineVolExpanded) Modifier.clickable {
                                                                inlineVolExpanded = false
                                                                touchInline()
                                                            } else Modifier,
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    SfIcon(
                                                        systemName = if (inlineVolFrac <= 0.01f) "speaker.slash.fill" else "speaker.wave.2.fill",
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Center transport buttons: Rewind 10s / Play-Pause / Forward 10s with real Liquid Glass press deformation
                                    Row(
                                        modifier = Modifier.align(Alignment.Center),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                                    ) {
                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = CircleShape,
                                            onClick = {
                                                val t = (inlinePosMs - 10_000).coerceAtLeast(0)
                                                inlinePosMs = t
                                                seekReq = t to System.nanoTime()
                                                touchInline()
                                            },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            SfIcon("gobackward.10", null, tint = Color.White, modifier = Modifier.size(22.dp))
                                        }
                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = CircleShape,
                                            onClick = {
                                                if (!inlinePlaying && inlineDurMs > 0 && inlinePosMs >= inlineDurMs - 200) {
                                                    inlinePosMs = 0
                                                    seekReq = 0 to System.nanoTime()
                                                }
                                                inlinePlaying = !inlinePlaying
                                                touchInline()
                                            },
                                            modifier = Modifier.size(58.dp),
                                        ) {
                                            SfIcon(
                                                systemName = if (inlinePlaying) "pause.fill" else "play.fill",
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .offset(x = if (inlinePlaying) 0.dp else 1.5.dp),
                                            )
                                        }
                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = CircleShape,
                                            onClick = {
                                                val t = (inlinePosMs + 10_000).coerceAtMost(inlineDurMs.coerceAtLeast(0))
                                                inlinePosMs = t
                                                seekReq = t to System.nanoTime()
                                                touchInline()
                                            },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            SfIcon("goforward.10", null, tint = Color.White, modifier = Modifier.size(22.dp))
                                        }
                                    }

                                    // Bottom Liquid Glass scrubber capsule + separated Speed button on the right
                                    val prog = if (inlineDurMs > 0) (inlinePosMs.toFloat() / inlineDurMs.toFloat()).coerceIn(0f, 1f) else 0f
                                    val remMs = (inlineDurMs - inlinePosMs).coerceAtLeast(0)
                                    var tw by remember { mutableIntStateOf(1) }
                                    val inlineSpeedLabel = when (inlineSpeed) {
                                        0.5f -> "0.5x"
                                        0.75f -> "0.75x"
                                        1.25f -> "1.25x"
                                        1.5f -> "1.5x"
                                        2.0f -> "2x"
                                        else -> null
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.BottomCenter),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = formatVideoDuration(inlinePosMs.toLong()).ifEmpty { "0:00" },
                                                    color = Color(0xCCFFFFFF),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(24.dp)
                                                        .onSizeChanged { tw = it.width.coerceAtLeast(1) }
                                                        .pointerInput(inlineDurMs) {
                                                            detectTapGestures { o ->
                                                                val t = ((o.x / tw.toFloat()).coerceIn(0f, 1f) * inlineDurMs).toInt()
                                                                inlinePosMs = t
                                                                seekReq = t to System.nanoTime()
                                                                touchInline()
                                                            }
                                                        }
                                                        .pointerInput(inlineDurMs) {
                                                            detectHorizontalDragGestures { ch, _ ->
                                                                ch.consume()
                                                                val t = ((ch.position.x / tw.toFloat()).coerceIn(0f, 1f) * inlineDurMs).toInt()
                                                                inlinePosMs = t
                                                                seekReq = t to System.nanoTime()
                                                                touchInline()
                                                            }
                                                        },
                                                    contentAlignment = Alignment.CenterStart,
                                                ) {
                                                    Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0x4DFFFFFF))) {
                                                        Box(Modifier.fillMaxWidth(prog).height(5.dp).clip(CircleShape).background(Color.White))
                                                    }
                                                }
                                                Text(
                                                    text = "-" + formatVideoDuration(remMs.toLong()).ifEmpty { "0:00" },
                                                    color = Color(0xCCFFFFFF),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            }
                                        }
                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = CircleShape,
                                            onClick = {
                                                showInlineSpeedMenu = true
                                                touchInline()
                                            },
                                            modifier = Modifier
                                                .height(36.dp)
                                                .widthIn(min = 36.dp)
                                                .glasmioMenuAnchor(inlineSpeedAnchor),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = if (inlineSpeedLabel != null) 10.dp else 0.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                SfIcon("gauge.with.dots.needle.67percent", null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                if (inlineSpeedLabel != null) {
                                                    Text(inlineSpeedLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (showInlineSpeedMenu) {
                                val speeds = listOf(0.5f to "0.5x", 0.75f to "0.75x", 1.0f to "1.0x", 1.25f to "1.25x", 1.5f to "1.5x", 2.0f to "2.0x")
                                GlasmioCascadingMenu(
                                    anchorBounds = inlineSpeedAnchor.bounds ?: androidx.compose.ui.geometry.Rect(600f, 1000f, 800f, 1100f),
                                    items = speeds.map { (rate, label) ->
                                        GlasmioCascadingMenuItem(
                                            title = label,
                                            systemName = if (inlineSpeed == rate) "checkmark" else null,
                                            onClick = {
                                                inlineSpeed = rate
                                                showInlineSpeedMenu = false
                                                touchInline()
                                            },
                                        )
                                    },
                                    title = "播放速度",
                                    expandedDescription = "",
                                    collapsedDescription = "",
                                    onDismiss = { showInlineSpeedMenu = false },
                                    menuAnchorState = inlineSpeedAnchor,
                                    useAccentIcons = false,
                                )
                            }
                        }
                    },
                )
            }
        } else {
            // Idle thumbnail state — tapping starts inline (小窗) playback (or fullscreen when SMALL)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            val path = resolvedPath
                            if (path != null) {
                                if (cardSize == AttachmentCardSize.SMALL) {
                                    onTapPlay(path)
                                } else {
                                    inlineActive = true
                                    inlinePlaying = true
                                    inlineControlsVisible = true
                                    touchInline()
                                }
                            } else if (!loading) {
                                loading = true
                                scope.launch {
                                    val fetched = NoteAttachmentFileOps.ensureDocumentFilePath(context, attachment).getOrNull()
                                    loading = false
                                    if (fetched != null) {
                                        resolvedPath = fetched
                                        if (cardSize == AttachmentCardSize.SMALL) onTapPlay(fetched)
                                        else {
                                            inlineActive = true
                                            inlinePlaying = true
                                            inlineControlsVisible = true
                                            touchInline()
                                        }
                                    }
                                }
                            }
                        },
                        onLongClick = onLongPressMenu,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumbBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = attachment.title ?: attachment.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.fillMaxSize().background(Color(0x26000000)))
                }
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = Color.White,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(if (cardSize == AttachmentCardSize.SMALL) 42.dp else 58.dp)
                            .clip(CircleShape)
                            .background(Color(0xD8F2F2F7)),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            systemName = "play.fill",
                            contentDescription = null,
                            tint = Color(0xFF48484A),
                            modifier = Modifier
                                .size(if (cardSize == AttachmentCardSize.SMALL) 18.dp else 24.dp)
                                .offset(x = 1.5.dp),
                        )
                    }
                }
                if (durationText.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xAA000000))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = durationText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VideoQuickLookDialog(
    attachment: NoteAttachmentModel,
    localPath: String,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val maxStreamVol = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }
    var isPlaying by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(((attachment.durationSeconds ?: 0) * 1000).coerceAtLeast(0)) }
    var controlsVisible by remember { mutableStateOf(true) }
    var volumeExpanded by remember { mutableStateOf(false) }
    var volumeFraction by remember {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxStreamVol
        mutableFloatStateOf((cur.toFloat() / maxStreamVol.toFloat()).coerceIn(0f, 1f))
    }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    val speedMenuAnchor = rememberGlasmioMenuAnchorState()
    var seekReq by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var lastInteractionMs by remember { mutableStateOf(System.currentTimeMillis()) }

    fun markInteraction() {
        lastInteractionMs = System.currentTimeMillis()
    }

    fun applyVolume(frac: Float) {
        val clamped = frac.coerceIn(0f, 1f)
        volumeFraction = clamped
        val targetStep = (clamped * maxStreamVol).toInt().coerceIn(0, maxStreamVol)
        runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0) }
        markInteraction()
    }

    fun seekBy(deltaMs: Int) {
        val maxDur = durationMs.coerceAtLeast(0)
        val target = (currentPosMs + deltaMs).coerceIn(0, maxDur)
        currentPosMs = target
        seekReq = target to System.nanoTime()
        markInteraction()
    }

    fun seekToFraction(frac: Float) {
        if (durationMs <= 0) return
        val target = (frac.coerceIn(0f, 1f) * durationMs).toInt().coerceIn(0, durationMs)
        currentPosMs = target
        seekReq = target to System.nanoTime()
        markInteraction()
    }

    LaunchedEffect(controlsVisible, isPlaying, volumeExpanded, showSpeedMenu, lastInteractionMs) {
        if (controlsVisible && isPlaying && !volumeExpanded && !showSpeedMenu) {
            delay(3500L)
            if (isPlaying && !volumeExpanded && !showSpeedMenu) {
                controlsVisible = false
            }
        }
    }

    val volumeWidth by animateDpAsState(
        targetValue = if (volumeExpanded) 186.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "videoVolumePillWidth",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        GlasmioTheme(isDark = true) {
            GlasmioBackdropHost(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                sampledContent = { _ ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        if (volumeExpanded) volumeExpanded = false
                                        else controlsVisible = !controlsVisible
                                        markInteraction()
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        TextureVideoSurface(
                            localPath = localPath,
                            isPlaying = isPlaying,
                            playbackSpeed = playbackSpeed,
                            volumeFraction = volumeFraction,
                            seekRequest = seekReq,
                            onPrepared = { _, dur ->
                                if (dur > 0) durationMs = dur
                            },
                            onPositionUpdate = { pos -> currentPosMs = pos },
                            onCompletion = {
                                isPlaying = false
                                controlsVisible = true
                            },
                        )
                    }
                },
                overlayContent = { _ ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(
                            visible = controlsVisible,
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(220)),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                // Top row: left (Close + Share/Open pill), right (expandable Volume pill)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = CircleShape,
                                            onClick = onDismiss,
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            SfIcon("xmark", null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = CircleShape,
                                            onClick = {
                                                markInteraction()
                                                onShare()
                                            },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            SfIcon("square.and.arrow.up", null, tint = Color.White, modifier = Modifier.size(19.dp))
                                        }
                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = CircleShape,
                                            onClick = {
                                                markInteraction()
                                                onOpenExternal()
                                            },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            SfIcon("arrow.up.right.square", null, tint = Color.White, modifier = Modifier.size(19.dp))
                                        }
                                    }

                                    GlassSurface(
                                        style = GlassSurfaceStyle.Navigation,
                                        shape = CircleShape,
                                        onClick = if (!volumeExpanded) {
                                            {
                                                volumeExpanded = true
                                                markInteraction()
                                            }
                                        } else null,
                                        modifier = Modifier
                                            .width(volumeWidth)
                                            .height(44.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = if (volumeExpanded) 12.dp else 0.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = if (volumeExpanded) Arrangement.spacedBy(10.dp) else Arrangement.Center,
                                        ) {
                                            if (volumeExpanded) {
                                                var sliderWidthPx by remember { mutableIntStateOf(1) }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(28.dp)
                                                        .onSizeChanged { sliderWidthPx = it.width.coerceAtLeast(1) }
                                                        .pointerInput(Unit) {
                                                            detectTapGestures { offset -> applyVolume(offset.x / sliderWidthPx.toFloat()) }
                                                        }
                                                        .pointerInput(Unit) {
                                                            detectHorizontalDragGestures { change, _ ->
                                                                change.consume()
                                                                applyVolume(change.position.x / sliderWidthPx.toFloat())
                                                            }
                                                        },
                                                    contentAlignment = Alignment.CenterStart,
                                                ) {
                                                    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0x55FFFFFF))) {
                                                        Box(Modifier.fillMaxWidth(volumeFraction.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(Color.White))
                                                    }
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(if (volumeExpanded) 30.dp else 44.dp)
                                                    .clip(CircleShape)
                                                    .then(
                                                        if (volumeExpanded) Modifier.clickable {
                                                            volumeExpanded = false
                                                            markInteraction()
                                                        } else Modifier,
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                SfIcon(
                                                    systemName = if (volumeFraction <= 0.01f) "speaker.slash.fill" else "speaker.wave.2.fill",
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                // Center transport controls: Rewind 10s, Play/Pause, Forward 10s with real Liquid Glass press deformation
                                Row(
                                    modifier = Modifier.align(Alignment.Center),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                                ) {
                                    GlassSurface(
                                        style = GlassSurfaceStyle.Navigation,
                                        shape = CircleShape,
                                        onClick = { seekBy(-10_000) },
                                        modifier = Modifier.size(54.dp),
                                    ) {
                                        SfIcon("gobackward.10", null, tint = Color.White, modifier = Modifier.size(26.dp))
                                    }
                                    GlassSurface(
                                        style = GlassSurfaceStyle.Navigation,
                                        shape = CircleShape,
                                        onClick = {
                                            if (!isPlaying && durationMs > 0 && currentPosMs >= durationMs - 200) {
                                                currentPosMs = 0
                                                seekReq = 0 to System.nanoTime()
                                            }
                                            isPlaying = !isPlaying
                                            markInteraction()
                                        },
                                        modifier = Modifier.size(72.dp),
                                    ) {
                                        SfIcon(
                                            systemName = if (isPlaying) "pause.fill" else "play.fill",
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier
                                                .size(32.dp)
                                                .offset(x = if (isPlaying) 0.dp else 2.dp),
                                        )
                                    }
                                    GlassSurface(
                                        style = GlassSurfaceStyle.Navigation,
                                        shape = CircleShape,
                                        onClick = { seekBy(10_000) },
                                        modifier = Modifier.size(54.dp),
                                    ) {
                                        SfIcon("goforward.10", null, tint = Color.White, modifier = Modifier.size(26.dp))
                                    }
                                }

                                // Bottom controls: Liquid Glass scrubber bar on left + Speed button on the right with gap
                                val progress = if (durationMs > 0) (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                                val remainingMs = (durationMs - currentPosMs).coerceAtLeast(0)
                                var trackWidthPx by remember { mutableIntStateOf(1) }
                                val speedLabel = when (playbackSpeed) {
                                    0.5f -> "0.5x"
                                    0.75f -> "0.75x"
                                    1.25f -> "1.25x"
                                    1.5f -> "1.5x"
                                    2.0f -> "2x"
                                    else -> null
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    GlassSurface(
                                        style = GlassSurfaceStyle.Navigation,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Text(
                                                text = formatVideoDuration(currentPosMs.toLong()).ifEmpty { "0:00" },
                                                color = Color(0xCCFFFFFF),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(28.dp)
                                                    .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                                                    .pointerInput(durationMs) {
                                                        detectTapGestures { offset -> seekToFraction(offset.x / trackWidthPx.toFloat()) }
                                                    }
                                                    .pointerInput(durationMs) {
                                                        detectHorizontalDragGestures { change, _ ->
                                                            change.consume()
                                                            seekToFraction(change.position.x / trackWidthPx.toFloat())
                                                        }
                                                    },
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0x4DFFFFFF))) {
                                                    Box(Modifier.fillMaxWidth(progress).height(6.dp).clip(CircleShape).background(Color.White))
                                                }
                                            }
                                            Text(
                                                text = "-" + formatVideoDuration(remainingMs.toLong()).ifEmpty { "0:00" },
                                                color = Color(0xCCFFFFFF),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                    GlassSurface(
                                        style = GlassSurfaceStyle.Navigation,
                                        shape = CircleShape,
                                        onClick = {
                                            showSpeedMenu = true
                                            markInteraction()
                                        },
                                        modifier = Modifier
                                            .height(46.dp)
                                            .widthIn(min = 46.dp)
                                            .glasmioMenuAnchor(speedMenuAnchor),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = if (speedLabel != null) 14.dp else 0.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            SfIcon("gauge.with.dots.needle.67percent", null, tint = Color.White, modifier = Modifier.size(20.dp))
                                            if (speedLabel != null) {
                                                Text(speedLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showSpeedMenu) {
                            val speeds = listOf(0.5f to "0.5x", 0.75f to "0.75x", 1.0f to "1.0x", 1.25f to "1.25x", 1.5f to "1.5x", 2.0f to "2.0x")
                            GlasmioCascadingMenu(
                                anchorBounds = speedMenuAnchor.bounds ?: androidx.compose.ui.geometry.Rect(700f, 1600f, 920f, 1700f),
                                items = speeds.map { (rate, label) ->
                                    GlasmioCascadingMenuItem(
                                        title = label,
                                        systemName = if (playbackSpeed == rate) "checkmark" else null,
                                        onClick = {
                                            playbackSpeed = rate
                                            showSpeedMenu = false
                                            markInteraction()
                                        },
                                    )
                                },
                                title = "播放速度",
                                expandedDescription = "",
                                collapsedDescription = "",
                                onDismiss = { showSpeedMenu = false },
                                menuAnchorState = speedMenuAnchor,
                                useAccentIcons = false,
                            )
                        }
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteGenericFileCard(
    attachment: NoteAttachmentModel,
    menuAnchor: GlasmioMenuAnchorState,
    onResolvedLocalPath: (String, Long) -> Unit,
    onOpen: (NoteAttachmentModel) -> Unit,
    onLongPressMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    var downloading by remember(attachment.id) { mutableStateOf(false) }
    var loadError by remember(attachment.id) { mutableStateOf<String?>(null) }

    val cardBg = if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFEEEEF2)
    val isVideo = attachment.kind == "video"
    val isLink = attachment.kind == "website" || attachment.kind == "link"
    val iconName = when {
        isVideo -> "video"
        isLink -> "globe"
        else -> "doc"
    }
    val typeLabel = when {
        isVideo -> stringResource(R.string.attach_video_label)
        isLink -> stringResource(R.string.attach_website_label)
        else -> stringResource(R.string.attach_file_label)
    }
    val subtitle = when {
        loadError != null -> loadError!!
        isLink -> attachment.url?.let { runCatching { URI(it).host }.getOrNull() } ?: typeLabel
        else -> {
            val sz = NoteAttachmentFileOps.formatFileSize(attachment.sizeBytes)
            if (sz != null) "$typeLabel · $sz" else typeLabel
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .glasmioMenuAnchor(menuAnchor)
            .clip(ContinuousRoundedRectangle(18.dp))
            .background(cardBg)
            .combinedClickable(
                onClick = {
                    if (isLink) {
                        onOpen(attachment)
                        return@combinedClickable
                    }
                    if (downloading) return@combinedClickable
                    downloading = true
                    loadError = null
                    scope.launch {
                        val res = NoteAttachmentFileOps.ensureDocumentFilePath(context, attachment)
                        downloading = false
                        val path = res.getOrElse { err ->
                            loadError = err.message ?: context.getString(R.string.editor_err_display_attachment)
                            return@launch
                        }
                        val sz = File(path).length()
                        onResolvedLocalPath(path, sz)
                        onOpen(attachment.copy(localPath = path, sizeBytes = sz))
                    }
                },
                onLongClick = onLongPressMenu,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(ContinuousRoundedRectangle(10.dp))
                .background(if (colors.isDark) Color(0xFF2C2C2E) else Color.White),
            contentAlignment = Alignment.Center,
        ) {
            if (downloading) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = colors.secondaryContent, modifier = Modifier.size(18.dp))
            } else {
                SfIcon(iconName, null, tint = NotesPalette.Yellow, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = attachment.title ?: attachment.name,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = if (loadError != null) NotesPalette.DestructiveRed else colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SfIcon("chevron.right", null, tint = colors.tertiaryContent, modifier = Modifier.size(14.dp))
    }
}

/**
 * Fullscreen zoomable Quick Look dialog for high-resolution image attachments.
 */
@Composable
fun ImageQuickLookDialog(
    attachment: NoteAttachmentModel,
    localPath: String,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onDismiss: () -> Unit,
) {
    var bitmap by remember(localPath) { mutableStateOf<ImageBitmap?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(localPath) {
        bitmap = withContext(Dispatchers.IO) {
            NoteAttachmentFileOps.decodeDisplayBitmap(localPath, maxDimPx = 3072)?.asImageBitmap()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            val img = bitmap
            if (img != null) {
                Image(
                    bitmap = img,
                    contentDescription = attachment.title ?: attachment.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                },
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = nextScale
                                offset = if (nextScale > 1.05f) offset + pan else Offset.Zero
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            } else {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x883A3A3C))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("xmark", stringResource(R.string.action_close), tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x883A3A3C))
                            .clickable(onClick = onPrint),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("printer", stringResource(R.string.attach_print), tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x883A3A3C))
                            .clickable(onClick = onShare),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("square.and.arrow.up", stringResource(R.string.action_share), tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/**
 * Fullscreen multi-page PDF Quick Look dialog backed by Android's [PdfRenderer].
 */
@Composable
fun PdfQuickLookDialog(
    attachment: NoteAttachmentModel,
    localPath: String,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pageCount by remember(localPath) { mutableIntStateOf(0) }
    val pageBitmaps = remember(localPath) { mutableStateMapOf<Int, ImageBitmap>() }

    LaunchedEffect(localPath) {
        pageCount = PdfPageBitmapCache.getPageCount(localPath)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val pagerState = rememberPagerState(initialPage = 0, pageCount = { pageCount.coerceAtLeast(1) })
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF111113)),
        ) {
            if (pageCount > 0) {
                HorizontalPager(
                    state = pagerState,
                    pageSpacing = 12.dp,
                    modifier = Modifier.fillMaxSize().padding(top = 64.dp, bottom = 52.dp),
                ) { pageIdx ->
                    val bmp = pageBitmaps[pageIdx]
                    LaunchedEffect(pageIdx, localPath) {
                        if (!pageBitmaps.containsKey(pageIdx)) {
                            val rendered = PdfPageBitmapCache.renderPage(localPath, pageIdx, targetWidthPx = 1440)?.asImageBitmap()
                            if (rendered != null) pageBitmaps[pageIdx] = rendered
                        }
                    }
                    var scale by remember(pageIdx) { mutableFloatStateOf(1f) }
                    var offset by remember(pageIdx) { mutableStateOf(Offset.Zero) }
                    Box(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .pointerInput(pageIdx) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                if (scale > 1.2f) {
                                                    scale = 1f
                                                    offset = Offset.Zero
                                                } else {
                                                    scale = 2.4f
                                                }
                                            },
                                        )
                                    }
                                    .pointerInput(pageIdx) {
                                        if (scale > 1.05f) {
                                            detectTransformGestures { _, pan, zoom, _ ->
                                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                                scale = nextScale
                                                offset = if (nextScale > 1.05f) offset + pan else Offset.Zero
                                            }
                                        }
                                    }
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offset.x
                                        translationY = offset.y
                                    },
                            )
                        } else {
                            CircularProgressIndicator(color = Color.White)
                        }
                    }
                }
            } else {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x883A3A3C))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("xmark", stringResource(R.string.action_close), tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = pdfDisplayTitle(attachment),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x883A3A3C))
                        .clickable(onClick = onPrint),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("printer", stringResource(R.string.attach_print), tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x883A3A3C))
                        .clickable(onClick = onShare),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("square.and.arrow.up", stringResource(R.string.action_share), tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            // Bottom page indicator + Open externally
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (pageCount > 0) {
                    Text(
                        text = "${pagerState.currentPage + 1} / $pageCount",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xCCFFFFFF),
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                Text(
                    text = stringResource(R.string.attach_open_external),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NotesPalette.Yellow,
                    modifier = Modifier
                        .clip(Capsule())
                        .background(Color(0x443A3A3C))
                        .clickable(onClick = onOpenExternal)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/**
 * Row action descriptor for the lifted iOS 26 Liquid Glass attachment context menu.
 */
data class AttachmentMenuAction(
    val title: String,
    val systemName: String? = null,
    val subtitle: String? = null,
    val destructive: Boolean = false,
    val separatorBefore: Boolean = false,
    val submenu: List<AttachmentMenuAction> = emptyList(),
    val onClick: () -> Unit = {},
)

/**
 * Full-screen iOS 26 `UIContextMenuInteraction` overlay matching screenshots 3 & 6:
 * - Soft full-screen dimmed backdrop scrim (paired with blurred `sampledContent` behind it)
 * - Lifted attachment preview with rounded 22.dp corners and deep shadow, springing into focus
 *   - Image mode (screenshot 6): lifted photo directly above the frosted Liquid Glass menu
 *   - Document/PDF mode (screenshot 3): lifted PDF preview card with frosted Liquid Glass menu
 *     overlaying the left side (or neatly stacked when space is tight)
 * - Inline cascading submenu transition for `显示为` (小 / 中 / 大)
 */
@Composable
fun AttachmentContextMenuOverlay(
    attachment: NoteAttachmentModel,
    headerCaption: String?,
    actions: List<AttachmentMenuAction>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val isImage = attachment.kind == "image"
    val isDoc = attachment.kind == "document" || attachment.kind == "scan"
    val isVideo = attachment.kind == "video"
    val isAudio = attachment.kind == "audio"
    val isLink = attachment.kind == "website" || attachment.kind == "link"

    var entered by remember(attachment.id) { mutableStateOf(false) }
    val liftedMenuAnchor = rememberGlasmioMenuAnchorState()
    LaunchedEffect(attachment.id) { entered = true }
    fun AttachmentMenuAction.toCascadingItem(): GlasmioCascadingMenuItem = GlasmioCascadingMenuItem(
        title = title,
        systemName = systemName,
        subtitle = subtitle,
        destructive = destructive,
        separatorBefore = separatorBefore,
        children = submenu.map { it.toCascadingItem() },
        onClick = {
            if (submenu.isEmpty()) {
                onClick()
                onDismiss()
            }
        },
    )
    val cascadingItems = remember(actions) { actions.map { it.toCascadingItem() } }

    val scale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "previewLiftScale",
    )
    val previewLiftOffset by animateDpAsState(
        targetValue = if (entered) 0.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 380f),
        label = "previewLiftOffset",
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(180),
        label = "previewScrimAlpha",
    )

    var previewBitmap by remember(attachment.id) { mutableStateOf<ImageBitmap?>(null) }
    var pdfThumbs by remember(attachment.id) { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    LaunchedEffect(attachment.id, attachment.localPath) {
        if (isImage) {
            val path = NoteAttachmentFileOps.ensureDisplayableImagePath(context, attachment).getOrNull()
                ?: attachment.localPath
                ?: return@LaunchedEffect
            previewBitmap = withContext(Dispatchers.IO) {
                NoteAttachmentFileOps.decodeDisplayBitmap(path, maxDimPx = 1440)?.asImageBitmap()
            }
        } else if (isDoc) {
            val path = NoteAttachmentFileOps.ensureDocumentFilePath(context, attachment).getOrNull()
                ?: attachment.localPath
                ?: return@LaunchedEffect
            val count = PdfPageBitmapCache.getPageCount(path)
            if (count > 0) {
                val p0 = PdfPageBitmapCache.renderPage(path, 0, targetWidthPx = 960)?.asImageBitmap()
                previewBitmap = p0
                val thumbs = mutableListOf<ImageBitmap>()
                for (i in 0 until minOf(count, 4)) {
                    PdfPageBitmapCache.renderPage(path, i, targetWidthPx = 220)?.asImageBitmap()?.let { thumbs += it }
                }
                pdfThumbs = thumbs
            }
        } else if (isVideo) {
            val path = NoteAttachmentFileOps.ensureDocumentFilePath(context, attachment).getOrNull()
                ?: attachment.localPath
                ?: return@LaunchedEffect
            val (bmp, _) = VideoThumbnailCache.load(path)
            if (bmp != null) previewBitmap = bmp.asImageBitmap()
        }
    }

    val scrimColor = if (colors.isDark) Color(0x99000000) else Color(0x6CE5E5EA)
    val previewShape = ContinuousRoundedRectangle(28.dp)
    val reservedMenuHeight = remember(actions) {
        val rows = actions.size * 48 + actions.count { it.subtitle != null } * 14 + actions.count { it.separatorBefore } * 12 + 34
        rows.dp.coerceIn(190.dp, 310.dp)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = scrimAlpha }
            .background(scrimColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        val maxPreviewHeight = (maxHeight - reservedMenuHeight - 20.dp).coerceIn(160.dp, 380.dp)
        if (isImage) {
            // Lifted rounded image + reserved menu slot below so GlasmioCascadingMenu never overlaps the preview
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxPreviewHeight)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationY = previewLiftOffset.toPx()
                        }
                        .shadow(22.dp, previewShape, ambientColor = Color(0x40000000), spotColor = Color(0x40000000))
                        .clip(previewShape)
                        .background(if (colors.isDark) Color(0xFF1C1C1E) else Color.White)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = attachment.title ?: attachment.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        CircularProgressIndicator(
                            color = colors.secondaryContent,
                            modifier = Modifier.padding(48.dp).size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .size(width = 248.dp, height = 1.dp)
                        .glasmioMenuAnchor(liftedMenuAnchor),
                )
                Spacer(Modifier.height(reservedMenuHeight))
            }
        } else {
            // Lifted PDF/file/video/audio preview with reserved menu slot below so the menu never overlaps
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationY = previewLiftOffset.toPx()
                        }
                        .shadow(20.dp, previewShape, ambientColor = Color(0x36000000), spotColor = Color(0x36000000))
                        .clip(previewShape)
                        .background(if (colors.isDark) Color(0xFF1C1C1E) else Color.White)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    if (isDoc) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (pdfThumbs.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    pdfThumbs.forEach { tb ->
                                        Image(
                                            bitmap = tb,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 64.dp, height = 46.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .border(0.5.dp, Color(0x1F000000), RoundedCornerShape(8.dp)),
                                        )
                                    }
                                }
                            }
                            val bmp = previewBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = pdfDisplayTitle(attachment),
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    SfIcon("doc", null, tint = NotesPalette.Yellow, modifier = Modifier.size(32.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = pdfDisplayTitle(attachment),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.content,
                                    )
                                }
                            }
                        }
                    } else if (isVideo && previewBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = previewBitmap!!,
                                contentDescription = attachment.title ?: attachment.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xD8F2F2F7)),
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(
                                    systemName = "play.fill",
                                    contentDescription = null,
                                    tint = Color(0xFF48484A),
                                    modifier = Modifier.size(24.dp).offset(x = 1.5.dp),
                                )
                            }
                        }
                    } else if (isAudio) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(NotesPalette.Yellow.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon("waveform", null, tint = NotesPalette.Yellow, modifier = Modifier.size(24.dp))
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = attachment.title?.takeIf { it.isNotBlank() } ?: attachment.name,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.content,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val durSec = attachment.durationSeconds ?: 0
                                val durStr = if (durSec > 0) String.format("%d:%02d", durSec / 60, durSec % 60) else ""
                                val sub = listOfNotNull(
                                    durStr.takeIf { it.isNotEmpty() },
                                    NoteAttachmentFileOps.formatFileSize(attachment.sizeBytes),
                                ).joinToString(" · ")
                                if (sub.isNotEmpty()) {
                                    Text(
                                        text = sub,
                                        fontSize = 13.sp,
                                        color = colors.secondaryContent,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(NotesPalette.Yellow),
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon("play.fill", null, tint = Color.White, modifier = Modifier.size(16.dp).offset(x = 1.dp))
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SfIcon(
                                systemName = when {
                                    attachment.kind == "video" -> "video"
                                    isLink -> "globe"
                                    else -> "doc"
                                },
                                contentDescription = null,
                                tint = NotesPalette.Yellow,
                                modifier = Modifier.size(26.dp),
                            )
                            Text(
                                text = attachment.title ?: attachment.name,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.content,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .size(width = 248.dp, height = 1.dp)
                        .glasmioMenuAnchor(liftedMenuAnchor),
                )
                Spacer(Modifier.height(reservedMenuHeight))
            }
        }

        // Real iOS 26 Liquid Glass 1st/2nd-level cascading menu anchored cleanly below the lifted preview
        if (liftedMenuAnchor.bounds != null) {
            GlasmioCascadingMenu(
                anchorBounds = liftedMenuAnchor.bounds,
                items = cascadingItems,
                title = headerCaption ?: (attachment.title ?: attachment.name),
                expandedDescription = "",
                collapsedDescription = "",
                onDismiss = onDismiss,
                menuAnchorState = liftedMenuAnchor,
                useAccentIcons = false,
                morphFromAnchor = false,
                expandFromAnchor = Alignment.Start,
                forceBelowAnchor = true,
            )
        }
    }
}

@Composable
private fun LiftedGlassMenuCard(
    headerCaption: String?,
    actions: List<AttachmentMenuAction>,
    activeSubmenu: AttachmentMenuAction?,
    menuBg: Color,
    menuBorder: Color,
    menuShape: ContinuousRoundedRectangle,
    scale: Float,
    onOpenSubmenu: (AttachmentMenuAction) -> Unit,
    onBackSubmenu: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val sepColor = if (colors.isDark) Color(0x33FFFFFF) else Color(0x18000000)

    GlassSurface(
        style = GlassSurfaceStyle.Navigation,
        shape = menuShape,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(24.dp, menuShape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        AnimatedContent(
            targetState = activeSubmenu,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
            label = "attachmentMenuPage",
        ) { submenu ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            ) {
                if (submenu == null) {
                    if (!headerCaption.isNullOrBlank()) {
                        Text(
                            text = headerCaption,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                        )
                    }
                    actions.forEach { item ->
                        if (item.separatorBefore) {
                            HorizontalDivider(
                                color = sepColor,
                                thickness = 0.6.dp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            )
                        }
                        val fg = if (item.destructive) NotesPalette.DestructiveRed else colors.content
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (item.submenu.isNotEmpty()) {
                                        onOpenSubmenu(item)
                                    } else {
                                        onDismiss()
                                        item.onClick()
                                    }
                                }
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (item.systemName != null) {
                                SfIcon(
                                    systemName = item.systemName,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(19.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    fontSize = 16.sp,
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!item.subtitle.isNullOrBlank()) {
                                    Text(
                                        text = item.subtitle,
                                        fontSize = 12.5.sp,
                                        color = colors.secondaryContent,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (item.submenu.isNotEmpty()) {
                                SfIcon(
                                    systemName = "chevron.right",
                                    contentDescription = null,
                                    tint = colors.secondaryContent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onBackSubmenu)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SfIcon("chevron.left", null, tint = colors.secondaryContent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = submenu.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.secondaryContent,
                        )
                    }
                    HorizontalDivider(
                        color = sepColor,
                        thickness = 0.6.dp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                    )
                    submenu.submenu.forEach { child ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    child.onClick()
                                }
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                                if (child.systemName != null) {
                                    SfIcon(child.systemName, null, tint = colors.content, modifier = Modifier.size(15.dp))
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = child.title,
                                fontSize = 16.sp,
                                color = colors.content,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Rename modal dialog for PDF, file, and audio attachments.
 */
@Composable
fun NoteAttachmentRenameDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    var value by remember(initialName) { mutableStateOf(initialName) }

    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(
            style = GlassSurfaceStyle.Navigation,
            shape = ContinuousRoundedRectangle(24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.attach_rename_title),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.content,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ContinuousRoundedRectangle(12.dp))
                        .background(if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 15.sp, color = colors.content),
                        cursorBrush = SolidColor(NotesPalette.Yellow),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        fontSize = 15.sp,
                        color = colors.secondaryContent,
                        modifier = Modifier
                            .clip(Capsule())
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_done),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NotesPalette.Yellow,
                        modifier = Modifier
                            .clip(Capsule())
                            .clickable {
                                val trimmed = value.trim()
                                if (trimmed.isNotEmpty()) onConfirm(trimmed) else onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}
