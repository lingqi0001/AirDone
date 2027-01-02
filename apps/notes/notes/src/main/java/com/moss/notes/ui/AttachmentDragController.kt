package com.moss.notes.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.notes.data.NoteAttachmentModel
import com.moss.notes.theme.NotesPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.icons.SfIcon
import java.io.File
import kotlin.math.roundToInt

/**
 * Target geometry (in root window coordinates) for the animated vertical yellow insertion cursor
 * shown while dragging an attachment across text lines and attachment cards.
 */
data class AttachmentInsertionCursor(
    val xPx: Float,
    val topYPx: Float,
    val heightPx: Float,
    val targetAttachmentIndex: Int,
    val targetTextOffset: Int? = null,
)

data class ActiveAttachmentDrag(
    val attachment: NoteAttachmentModel,
    val sourceNoteGuid: String,
    val pointerWindowOffset: Offset,
    /** True when the attachment is carried in a floating dock pill for easy cross-note navigation. */
    val isFloatingCarry: Boolean = false,
)

@Stable
class AttachmentDragController {
    var activeDrag by mutableStateOf<ActiveAttachmentDrag?>(null)
        private set

    var insertionCursor by mutableStateOf<AttachmentInsertionCursor?>(null)
    var hoveredBackButton by mutableStateOf(false)
    var hoveredNoteGuid by mutableStateOf<String?>(null)

    /** Window bounds of note rows currently visible in NotesListScreen for cross-note drops. */
    val noteRowBounds = mutableStateMapOf<String, Rect>()

    /** Window bounds of the NoteDetailScreen back button for spring-loaded back navigation. */
    var backButtonBounds by mutableStateOf<Rect?>(null)

    fun startDrag(
        attachment: NoteAttachmentModel,
        sourceNoteGuid: String,
        pointerWindowOffset: Offset,
        floatingCarry: Boolean = false,
    ) {
        activeDrag = ActiveAttachmentDrag(
            attachment = attachment,
            sourceNoteGuid = sourceNoteGuid,
            pointerWindowOffset = pointerWindowOffset,
            isFloatingCarry = floatingCarry,
        )
        hoveredBackButton = false
        hoveredNoteGuid = null
    }

    fun updatePointer(pointerWindowOffset: Offset) {
        val current = activeDrag ?: return
        activeDrag = current.copy(pointerWindowOffset = pointerWindowOffset)
        val backRect = backButtonBounds
        hoveredBackButton = backRect != null && backRect.inflate(24f).contains(pointerWindowOffset)
        hoveredNoteGuid = noteRowBounds.entries.firstOrNull { (_, rect) ->
            rect.contains(pointerWindowOffset)
        }?.key
    }

    fun promoteToFloatingCarry() {
        val current = activeDrag ?: return
        activeDrag = current.copy(isFloatingCarry = true)
        insertionCursor = null
        hoveredBackButton = false
    }

    fun clear() {
        activeDrag = null
        insertionCursor = null
        hoveredBackButton = false
        hoveredNoteGuid = null
    }
}

/**
 * Animated vertical yellow insertion cursor rendered in window coordinates.
 * Smoothly springs its X, Y, and vertical height as the user drags between text lines
 * (short ~24dp bar) and attachment cards (tall ~68-112dp bar), matching iOS Notes.
 */
@Composable
fun AnimatedAttachmentInsertionCursor(
    cursor: AttachmentInsertionCursor?,
    modifier: Modifier = Modifier,
) {
    val visible = cursor != null
    val density = LocalDensity.current
    var lastCursor by remember { mutableStateOf<AttachmentInsertionCursor?>(null) }
    if (cursor != null) lastCursor = cursor
    val target = lastCursor ?: return

    val animX by animateFloatAsState(
        targetValue = target.xPx,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "dragCursorX",
    )
    val animY by animateFloatAsState(
        targetValue = target.topYPx,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "dragCursorY",
    )
    val animHeight by animateFloatAsState(
        targetValue = target.heightPx.coerceAtLeast(with(density) { 22.dp.toPx() }),
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 440f),
        label = "dragCursorHeight",
    )
    val animAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(130),
        label = "dragCursorAlpha",
    )
    val animScaleY by animateFloatAsState(
        targetValue = if (visible) 1f else 0.55f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 460f),
        label = "dragCursorScaleY",
    )

    if (animAlpha > 0.01f) {
        val heightDp = with(density) { animHeight.toDp() }
        Box(
            modifier = modifier
                .offset { IntOffset(animX.roundToInt(), animY.roundToInt()) }
                .graphicsLayer {
                    alpha = animAlpha
                    scaleY = animScaleY
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            // Subtle glow behind the yellow insertion bar
            Box(
                modifier = Modifier
                    .width(7.dp)
                    .height(heightDp)
                    .clip(CircleShape)
                    .background(NotesPalette.Yellow.copy(alpha = 0.24f)),
            )
            // Crisp vertical yellow iOS insertion cursor
            Box(
                modifier = Modifier
                    .width(2.75.dp)
                    .height(heightDp)
                    .clip(CircleShape)
                    .background(NotesPalette.Yellow),
            )
        }
    }
}

/**
 * App-wide floating drag preview overlay.
 * - During active finger drag: shows the shrunk floating attachment thumbnail following the pointer.
 * - In floating carry mode (cross-note): shows a sleek Liquid Glass draggable pill at the bottom-end
 *   that the user can drag onto any note in the list or drop directly into an opened note.
 */
@Composable
fun GlobalAttachmentDragOverlay(
    controller: AttachmentDragController,
    currentNoteGuid: String?,
    onDropIntoCurrentNote: (ActiveAttachmentDrag) -> Unit,
    onDropIntoNoteGuid: (ActiveAttachmentDrag, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val drag = controller.activeDrag
    val colors = GlasmioTheme.colors
    val density = LocalDensity.current

    Box(modifier = modifier.fillMaxSize()) {
        // Animated vertical yellow insertion cursor when dragging inside a note
        AnimatedAttachmentInsertionCursor(cursor = controller.insertionCursor)

        if (drag != null && !drag.isFloatingCarry) {
            val previewScale by animateFloatAsState(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
                label = "dragPreviewScale",
            )
            val widthPx = with(density) { (if (drag.attachment.kind == "audio" || drag.attachment.kind == "file") 164.dp else 94.dp).toPx() }
            val heightPx = with(density) { (if (drag.attachment.kind == "audio" || drag.attachment.kind == "file") 58.dp else 116.dp).toPx() }

            FloatingDraggedAttachmentCard(
                attachment = drag.attachment,
                crossNoteBadge = controller.hoveredNoteGuid != null && controller.hoveredNoteGuid != drag.sourceNoteGuid,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (drag.pointerWindowOffset.x - widthPx * 0.5f).roundToInt(),
                            (drag.pointerWindowOffset.y - heightPx * 0.62f).roundToInt(),
                        )
                    }
                    .graphicsLayer {
                        scaleX = previewScale
                        scaleY = previewScale
                        rotationZ = -1.5f
                    },
            )
        }

        // Cross-note floating carry bar (lets user navigate freely across folders/notes and drop!)
        AnimatedVisibility(
            visible = drag != null && drag.isFloatingCarry,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 104.dp, start = 16.dp, end = 16.dp),
        ) {
            val active = drag ?: return@AnimatedVisibility
            var pillDragOffset by remember(active.attachment.id) { mutableStateOf(Offset.Zero) }
            GlassSurface(
                style = GlassSurfaceStyle.Navigation,
                shape = ContinuousRoundedRectangle(24.dp),
                modifier = Modifier
                    .offset { IntOffset(pillDragOffset.x.roundToInt(), pillDragOffset.y.roundToInt()) }
                    .shadow(18.dp, ContinuousRoundedRectangle(24.dp), ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
                    .pointerInput(active.attachment.id) {
                        detectDragGestures(
                            onDragEnd = {
                                val hovered = controller.hoveredNoteGuid
                                if (hovered != null && hovered != active.sourceNoteGuid) {
                                    onDropIntoNoteGuid(active, hovered)
                                    controller.clear()
                                }
                                pillDragOffset = Offset.Zero
                            },
                            onDragCancel = { pillDragOffset = Offset.Zero },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                pillDragOffset += dragAmount
                            },
                        )
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(ContinuousRoundedRectangle(10.dp))
                            .background(NotesPalette.Yellow.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val icon = when (active.attachment.kind) {
                            "image" -> "photo"
                            "video" -> "video"
                            "audio" -> "waveform"
                            "document", "scan" -> "doc.text"
                            else -> "paperclip"
                        }
                        SfIcon(icon, null, tint = NotesPalette.Yellow, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = active.attachment.title?.takeIf { it.isNotBlank() } ?: active.attachment.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (currentNoteGuid != null && currentNoteGuid != active.sourceNoteGuid) {
                                "点击“放入此备忘录”完成跨备忘录移动"
                            } else {
                                "打开目标备忘录或点击目标行放入"
                            },
                            fontSize = 12.sp,
                            color = colors.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (currentNoteGuid != null && currentNoteGuid != active.sourceNoteGuid) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(NotesPalette.Yellow)
                                .clickable {
                                    onDropIntoCurrentNote(active)
                                    controller.clear()
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "放入",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) Color(0x33FFFFFF) else Color(0x14000000))
                            .clickable { controller.clear() },
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("xmark", null, tint = colors.content, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingDraggedAttachmentCard(
    attachment: NoteAttachmentModel,
    crossNoteBadge: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val isCompactBar = attachment.kind == "audio" || attachment.kind == "file" || attachment.kind == "website" || attachment.kind == "link"
    val cardShape = ContinuousRoundedRectangle(16.dp)
    val thumbBitmap: ImageBitmap? = remember(attachment.id, attachment.localPath) {
        val path = attachment.localPath
        if (path != null && File(path).exists() && (attachment.kind == "image" || attachment.kind == "drawing")) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
            }.getOrNull()
        } else null
    }

    Box(modifier = modifier) {
        if (isCompactBar) {
            Row(
                modifier = Modifier
                    .width(164.dp)
                    .height(56.dp)
                    .shadow(18.dp, cardShape, ambientColor = Color(0x44000000), spotColor = Color(0x44000000))
                    .clip(cardShape)
                    .background(if (colors.isDark) Color(0xEE2C2C2E) else Color(0xF5FFFFFF))
                    .border(1.dp, NotesPalette.Yellow.copy(alpha = 0.55f), cardShape)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(NotesPalette.Yellow.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon(
                        systemName = if (attachment.kind == "audio") "waveform" else "doc.text",
                        contentDescription = null,
                        tint = NotesPalette.Yellow,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = attachment.title?.takeIf { it.isNotBlank() } ?: attachment.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .width(94.dp)
                    .height(116.dp)
                    .shadow(20.dp, cardShape, ambientColor = Color(0x4A000000), spotColor = Color(0x4A000000))
                    .clip(cardShape)
                    .background(if (colors.isDark) Color(0xEE1C1C1E) else Color(0xF8FFFFFF))
                    .border(1.dp, Color(0x33FFFFFF), cardShape),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(8.dp),
                    ) {
                        SfIcon(
                            systemName = when (attachment.kind) {
                                "video" -> "play.fill"
                                "document", "scan" -> "doc.text"
                                else -> "photo"
                            },
                            contentDescription = null,
                            tint = NotesPalette.Yellow,
                            modifier = Modifier.size(26.dp),
                        )
                        Text(
                            text = attachment.title?.takeIf { it.isNotBlank() } ?: attachment.name,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.content,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (crossNoteBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = (-6).dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF34C759)),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon("plus", null, tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
    }
}
