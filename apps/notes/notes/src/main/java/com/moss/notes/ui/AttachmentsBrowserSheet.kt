package com.moss.notes.ui
import com.moss.notes.R
import androidx.compose.ui.res.stringResource

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.notes.data.NoteAttachmentModel
import com.moss.notes.data.NoteItemModel
import com.moss.notes.editor.NoteAttachmentFileOps
import com.moss.notes.editor.NoteAudioPlayer
import com.moss.notes.theme.NotesPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AttachmentBrowserCategory(val titleRes: Int) {
    PHOTOS_VIDEOS(R.string.attach_photos_videos),
    DRAWINGS(R.string.attach_drawings),
    SCANS(R.string.attach_scans),
    AUDIO(R.string.attach_audio),
    DOCUMENTS(R.string.attach_documents),
}

private data class AttachmentEntry(
    val note: NoteItemModel,
    val attachment: NoteAttachmentModel,
)

private fun categoryFor(att: NoteAttachmentModel): AttachmentBrowserCategory = when (att.kind) {
    "image", "video" -> AttachmentBrowserCategory.PHOTOS_VIDEOS
    "drawing" -> AttachmentBrowserCategory.DRAWINGS
    "scan" -> AttachmentBrowserCategory.SCANS
    "audio" -> AttachmentBrowserCategory.AUDIO
    else -> AttachmentBrowserCategory.DOCUMENTS
}

/**
 * Apple Notes "查看附件" modal sheet with top soft progressive scroll blur mask and
 * an internal horizontal slide-in second-level page when tapping "显示全部".
 */
@Composable
fun AttachmentsBrowserSheet(
    notes: List<NoteItemModel>,
    onOpenNote: (NoteItemModel) -> Unit,
    onDismiss: () -> Unit,
    skipEnterAnimation: Boolean = false,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioPlayer = remember { NoteAudioPlayer() }
    DisposableEffect(Unit) {
        onDispose { audioPlayer.stop() }
    }

    var activeCategory by remember { mutableStateOf<AttachmentBrowserCategory?>(null) }
    var activeAudioId by remember { mutableStateOf<String?>(null) }
    var isPlayingAudio by remember { mutableStateOf(false) }
    var loadingAudioId by remember { mutableStateOf<String?>(null) }

    val grouped = remember(notes) {
        val entries = notes.flatMap { n ->
            n.attachments
                .filterNot { it.kind == "table" }
                .map { att -> AttachmentEntry(n, att) }
        }
        AttachmentBrowserCategory.entries
            .map { cat -> cat to entries.filter { categoryFor(it.attachment) == cat } }
            .filter { (_, list) -> list.isNotEmpty() }
    }

    fun toggleAudio(att: NoteAttachmentModel) {
        if (loadingAudioId == att.id) return
        if (activeAudioId == att.id && isPlayingAudio) {
            audioPlayer.pause()
            isPlayingAudio = false
            return
        }
        if (activeAudioId == att.id && audioPlayer.activePath() != null) {
            val res = audioPlayer.playOrResume(
                path = audioPlayer.activePath()!!,
                onCompletion = {
                    isPlayingAudio = false
                    activeAudioId = null
                },
                onError = {
                    isPlayingAudio = false
                    activeAudioId = null
                },
            )
            if (res.isSuccess) isPlayingAudio = true
            return
        }
        loadingAudioId = att.id
        scope.launch {
            val pathRes = NoteAttachmentFileOps.ensurePlayableAudioPath(context, att)
            loadingAudioId = null
            val path = pathRes.getOrNull() ?: return@launch
            val playRes = audioPlayer.playOrResume(
                path = path,
                onCompletion = {
                    isPlayingAudio = false
                    activeAudioId = null
                },
                onError = {
                    isPlayingAudio = false
                    activeAudioId = null
                },
            )
            if (playRes.isSuccess) {
                activeAudioId = att.id
                isPlayingAudio = true
            }
        }
    }

    val sheetSurfaceBg = if (colors.isDark) Color(0xFF1C1C1E) else colors.groupedBackground

    NotesAnimatedSheet(
        heightFraction = 0.92f,
        onDismiss = onDismiss,
        skipEnterAnimation = skipEnterAnimation,
    ) { dismiss ->
        BackHandler(enabled = activeCategory != null) {
            activeCategory = null
        }

        AnimatedContent(
            targetState = activeCategory,
            transitionSpec = {
                val pushSpec = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.88f, stiffness = 360f)
                if (targetState != null) {
                    (slideInHorizontally(pushSpec) { it } + fadeIn(tween(160))) togetherWith
                        (slideOutHorizontally(pushSpec) { -it / 3 } + fadeOut(tween(140)))
                } else {
                    (slideInHorizontally(pushSpec) { -it / 3 } + fadeIn(tween(160))) togetherWith
                        (slideOutHorizontally(pushSpec) { it } + fadeOut(tween(140)))
                }
            },
            label = "attachmentsSheetNav",
            modifier = Modifier
                .fillMaxSize()
                .background(sheetSurfaceBg),
        ) { currentCat ->
            val scrollState = rememberScrollState()
            val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
            val scrollEdgeProgress by remember(scrollState, blurDistPx) {
                derivedStateOf { (scrollState.value / blurDistPx).coerceIn(0f, 1f) }
            }

            GlasmioBackdropHost(
                modifier = Modifier.fillMaxSize(),
                sampledContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(sheetSurfaceBg),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdgeContentFade(
                                    progress = { scrollEdgeProgress },
                                    headerHeight = 72.dp,
                                    headerTop = 0.dp,
                                    solidBackgroundColor = sheetSurfaceBg,
                                )
                                .verticalScroll(scrollState)
                                .padding(top = 74.dp, bottom = 32.dp, start = 16.dp, end = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(22.dp),
                        ) {
                            if (currentCat == null) {
                                if (grouped.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 80.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(stringResource(R.string.attach_no_attachments), fontSize = 16.sp, color = colors.secondaryContent)
                                    }
                                } else {
                                    grouped.forEach { (category, items) ->
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = stringResource(category.titleRes),
                                                    fontSize = 21.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = colors.content,
                                                )
                                                Text(
                                                    text = stringResource(R.string.attach_show_all),
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (colors.isDark) NotesPalette.YellowBright else NotesPalette.YellowText,
                                                    modifier = Modifier
                                                        .clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null,
                                                        ) { activeCategory = category }
                                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                                )
                                            }
                                            AttachmentCategoryBody(
                                                category = category,
                                                entries = items.take(if (category == AttachmentBrowserCategory.AUDIO) 3 else 6),
                                                activeAudioId = activeAudioId,
                                                isPlayingAudio = isPlayingAudio,
                                                loadingAudioId = loadingAudioId,
                                                onToggleAudio = ::toggleAudio,
                                                onOpenNote = { note ->
                                                    dismiss()
                                                    onOpenNote(note)
                                                },
                                            )
                                        }
                                    }
                                }
                            } else {
                                val entries = grouped.firstOrNull { it.first == currentCat }?.second.orEmpty()
                                AttachmentCategoryBody(
                                    category = currentCat,
                                    entries = entries,
                                    activeAudioId = activeAudioId,
                                    isPlayingAudio = isPlayingAudio,
                                    loadingAudioId = loadingAudioId,
                                    onToggleAudio = ::toggleAudio,
                                    onOpenNote = { note ->
                                        dismiss()
                                        onOpenNote(note)
                                    },
                                )
                            }
                        }
                    }
                },
                overlayContent = {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(72.dp + 30.dp)
                                .progressiveBlurBackdrop(
                                    backdrop = LocalGlassBackdrop.current,
                                    active = scrollEdgeProgress > 0f,
                                    alpha = { scrollEdgeProgress },
                                ),
                        )

                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (currentCat == null) {
                                NotesCircularGlassButton(onClick = dismiss, size = 44.dp) {
                                    SfIcon("xmark", stringResource(R.string.action_close), tint = colors.content, modifier = Modifier.size(20.dp))
                                }
                            } else {
                                NotesCircularGlassButton(onClick = { activeCategory = null }, size = 44.dp) {
                                    SfIcon("chevron.left", stringResource(R.string.action_back), tint = colors.content, modifier = Modifier.size(22.dp))
                                }
                            }
                            Text(
                                text = currentCat?.let { stringResource(it.titleRes) } ?: stringResource(R.string.attach_title),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.content,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.size(44.dp))
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun AttachmentCategoryBody(
    category: AttachmentBrowserCategory,
    entries: List<AttachmentEntry>,
    activeAudioId: String?,
    isPlayingAudio: Boolean,
    loadingAudioId: String?,
    onToggleAudio: (NoteAttachmentModel) -> Unit,
    onOpenNote: (NoteItemModel) -> Unit,
) {
    when (category) {
        AttachmentBrowserCategory.AUDIO -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                entries.forEach { entry ->
                    AttachmentAudioBrowserCard(
                        attachment = entry.attachment,
                        isPlaying = activeAudioId == entry.attachment.id && isPlayingAudio,
                        isLoading = loadingAudioId == entry.attachment.id,
                        onTogglePlay = { onToggleAudio(entry.attachment) },
                        onClickCard = { onOpenNote(entry.note) },
                    )
                }
            }
        }
        AttachmentBrowserCategory.PHOTOS_VIDEOS,
        AttachmentBrowserCategory.DRAWINGS,
        AttachmentBrowserCategory.SCANS,
        -> {
            val rows = entries.chunked(3)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rows.forEach { rowEntries ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowEntries.forEach { entry ->
                            AttachmentImageTile(
                                attachment = entry.attachment,
                                onClick = { onOpenNote(entry.note) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(3 - rowEntries.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        AttachmentBrowserCategory.DOCUMENTS -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                entries.forEach { entry ->
                    AttachmentDocumentCard(
                        entry = entry,
                        onClick = { onOpenNote(entry.note) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachmentAudioBrowserCard(
    attachment: NoteAttachmentModel,
    isPlaying: Boolean,
    isLoading: Boolean,
    onTogglePlay: () -> Unit,
    onClickCard: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val cardBg = if (colors.isDark) Color(0xFF2C2C2E) else Color.White
    val displayTitle = attachment.title?.takeIf { it.isNotBlank() }
        ?: attachment.name.ifBlank { "Call Recording" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedRectangle(20.dp))
            .background(cardBg)
            .clickable(onClick = onClickCard)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (isLoading) stringResource(R.string.action_loading) else stringResource(R.string.list_recording),
                fontSize = 14.sp,
                color = colors.secondaryContent,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0xFF0A84FF))
                .clickable(enabled = !isLoading, onClick = onTogglePlay),
            contentAlignment = Alignment.Center,
        ) {
            SfIcon(
                systemName = if (isPlaying) "pause.fill" else "play.fill",
                contentDescription = if (isPlaying) stringResource(R.string.action_pause) else stringResource(R.string.action_play),
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun AttachmentImageTile(
    attachment: NoteAttachmentModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    var bitmap by remember(attachment.id, attachment.localPath) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(attachment.id, attachment.localPath) {
        val path = NoteAttachmentFileOps.ensureDisplayableImagePath(context, attachment).getOrNull() ?: return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }

    val tileBg = if (colors.isDark) Color(0xFF2C2C2E) else Color.White
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(ContinuousRoundedRectangle(14.dp))
            .background(tileBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val img = bitmap
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = attachment.title ?: attachment.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            SfIcon(
                systemName = if (attachment.kind == "drawing") "pencil.tip.crop.circle" else "photo.on.rectangle",
                contentDescription = null,
                tint = colors.secondaryContent,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun AttachmentDocumentCard(
    entry: AttachmentEntry,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val cardBg = if (colors.isDark) Color(0xFF2C2C2E) else Color.White
    val iconName = when (entry.attachment.kind) {
        "table" -> "tablecells"
        "website" -> "globe"
        "map" -> "map"
        else -> "doc"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedRectangle(20.dp))
            .background(cardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(ContinuousRoundedRectangle(10.dp))
                .background(if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)),
            contentAlignment = Alignment.Center,
        ) {
            SfIcon(iconName, null, tint = colors.content, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.attachment.title?.takeIf { it.isNotBlank() } ?: entry.attachment.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.note.title,
                fontSize = 13.sp,
                color = colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
