package com.moss.notes.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.IndeterminateCheckBox
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Panorama
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Web
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.icons.GlasmioChevrons
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.MaterialGlasmioIconResolver

private fun sfStrokeIcon(
    name: String,
    strokeWidth: Float = 2.2f,
    autoMirror: Boolean = false,
    builder: PathBuilder.() -> Unit,
): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = autoMirror)
        .addPath(
            PathData(builder),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()

/**
 * Custom crisp vector icons matching Apple Notes & Todo-reminders SF Symbols 1:1
 * with consistent iOS rounded stroke weight (~2.1f–2.5f).
 */
private object NotesVectorIcons {
    /** Crisp iOS-weight rounded SF "trash" outline (matching FolderOutline 1.55f stroke). */
    val BoldTrash: ImageVector by lazy {
        sfStrokeIcon("BoldTrash", 1.55f) {
            moveTo(4.2f, 6.4f); lineTo(19.8f, 6.4f)
            moveTo(8.8f, 6.4f); lineTo(9.4f, 4.1f); curveTo(9.55f, 3.6f, 9.95f, 3.3f, 10.5f, 3.3f)
            lineTo(13.5f, 3.3f); curveTo(14.05f, 3.3f, 14.45f, 3.6f, 14.6f, 4.1f); lineTo(15.2f, 6.4f)
            moveTo(6.3f, 6.4f); lineTo(7.2f, 18.7f); curveTo(7.32f, 19.85f, 8.2f, 20.6f, 9.35f, 20.6f)
            lineTo(14.65f, 20.6f); curveTo(15.8f, 20.6f, 16.68f, 19.85f, 16.8f, 18.7f); lineTo(17.7f, 6.4f)
            moveTo(10.1f, 10.2f); lineTo(10.4f, 17.0f)
            moveTo(13.9f, 10.2f); lineTo(13.6f, 17.0f)
        }
    }

    /** Crisp iOS-weight SF "folder" outline (tall Apple Notes proportions, thinner stroke, wide flap gap). */
    val FolderOutline: ImageVector by lazy {
        sfStrokeIcon("FolderOutline", 1.55f) {
            moveTo(2.0f, 6.4f)
            curveTo(2.0f, 5.15f, 3.0f, 4.2f, 4.25f, 4.2f)
            lineTo(8.35f, 4.2f)
            curveTo(9.2f, 4.2f, 9.95f, 4.6f, 10.5f, 5.25f)
            lineTo(11.75f, 6.8f)
            lineTo(19.75f, 6.8f)
            curveTo(21.0f, 6.8f, 22.0f, 7.8f, 22.0f, 9.05f)
            lineTo(22.0f, 17.55f)
            curveTo(22.0f, 18.8f, 21.0f, 19.8f, 19.75f, 19.8f)
            lineTo(4.25f, 19.8f)
            curveTo(3.0f, 19.8f, 2.0f, 18.8f, 2.0f, 17.55f)
            close()
            moveTo(2.15f, 10.0f)
            lineTo(21.85f, 10.0f)
        }
    }

    /** Crisp iOS-weight SF "folder.badge.plus" (taller folder, thinner stroke, clear separation between top edge and inner flap). */
    val FolderBadgePlus: ImageVector by lazy {
        ImageVector.Builder("FolderBadgePlus", 24.dp, 24.dp, 24f, 24f).apply {
            // Taller folder outline with thin 1.55f stroke and wide separation between top bar (y=6.8) and flap (y=10.0)
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14.0f, 6.8f)
                lineTo(10.85f, 6.8f)
                lineTo(9.6f, 5.25f)
                curveTo(9.05f, 4.6f, 8.3f, 4.2f, 7.45f, 4.2f)
                lineTo(4.05f, 4.2f)
                curveTo(2.8f, 4.2f, 1.8f, 5.2f, 1.8f, 6.45f)
                lineTo(1.8f, 17.55f)
                curveTo(1.8f, 18.8f, 2.8f, 19.8f, 4.05f, 19.8f)
                lineTo(18.05f, 19.8f)
                curveTo(19.3f, 19.8f, 20.3f, 18.8f, 20.3f, 17.55f)
                lineTo(20.3f, 12.65f)
                // Inner horizontal flap line cleanly separated from top edge and '+' badge
                moveTo(1.95f, 10.0f)
                lineTo(14.5f, 10.0f)
            }
            // Top-right filled circle (cx=19.3, cy=7.2, r=3.65) with transparent plus cutout
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            ) {
                moveTo(15.65f, 7.2f)
                arcTo(3.65f, 3.65f, 0f, false, true, 22.95f, 7.2f)
                arcTo(3.65f, 3.65f, 0f, false, true, 15.65f, 7.2f)
                close()
                // Plus cutout centered at (19.3, 7.2)
                moveTo(18.78f, 5.3f)
                lineTo(19.82f, 5.3f)
                lineTo(19.82f, 6.68f)
                lineTo(21.2f, 6.68f)
                lineTo(21.2f, 7.72f)
                lineTo(19.82f, 7.72f)
                lineTo(19.82f, 9.1f)
                lineTo(18.78f, 9.1f)
                lineTo(18.78f, 7.72f)
                lineTo(17.4f, 7.72f)
                lineTo(17.4f, 6.68f)
                lineTo(18.78f, 6.68f)
                close()
            }
        }.build()
    }

    /** Apple Notes checklist: top-left filled circle with transparent checkmark cutout, bottom-left hollow circle, two centered right lines. */
    val NotesChecklist: ImageVector by lazy {
        ImageVector.Builder("NotesChecklist", 24.dp, 24.dp, 24f, 24f).apply {
            // Top-left solid circle (cx=6.4, cy=6.8, r=4.3) with transparent rounded checkmark cutout
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            ) {
                moveTo(2.1f, 6.8f)
                arcTo(4.3f, 4.3f, 0f, false, true, 10.7f, 6.8f)
                arcTo(4.3f, 4.3f, 0f, false, true, 2.1f, 6.8f)
                close()
                // Checkmark cutout centered inside top circle
                moveTo(4.89f, 6.41f)
                lineTo(5.83f, 7.36f)
                lineTo(8.00f, 5.03f)
                arcTo(0.62f, 0.62f, 0f, false, true, 8.90f, 5.87f)
                lineTo(6.30f, 8.68f)
                quadTo(5.85f, 9.16f, 5.40f, 8.68f)
                lineTo(4.01f, 7.29f)
                arcTo(0.62f, 0.62f, 0f, false, true, 4.89f, 6.41f)
                close()
            }
            // Bottom-left hollow circle (matching outer radius 4.3: stroke r=3.35, width=1.9)
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.05f, 17.2f)
                arcTo(3.35f, 3.35f, 0f, false, true, 9.75f, 17.2f)
                arcTo(3.35f, 3.35f, 0f, false, true, 3.05f, 17.2f)
                close()
            }
            // Two horizontal lines vertically centered on each circle (y=6.8 and y=17.2)
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(13.6f, 6.8f); lineTo(21.6f, 6.8f)
                moveTo(13.6f, 17.2f); lineTo(21.6f, 17.2f)
            }
        }.build()
    }

    /** Apple Notes markup icon: outer circle + solid pointed (soft-apex) triangle tip + simple trapezoid base. */
    val MarkupCircle: ImageVector by lazy {
        ImageVector.Builder("MarkupCircle", 24.dp, 24.dp, 24f, 24f).apply {
            // Outer circle
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(2.2f, 12f)
                arcTo(9.8f, 9.8f, 0f, false, true, 21.8f, 12f)
                arcTo(9.8f, 9.8f, 0f, false, true, 2.2f, 12f)
                close()
            }
            // Solid pointed pencil tip (triangle with slightly rounded/blunted apex)
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(9.5f, 12.2f)
                lineTo(11.55f, 6.0f)
                quadTo(12.0f, 4.64f, 12.45f, 6.0f)
                lineTo(14.5f, 12.2f)
                close()
            }
            // Simple trapezoid body below the tip
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7.4f, 20.5f)
                lineTo(9.05f, 13.6f)
                lineTo(14.95f, 13.6f)
                lineTo(16.6f, 20.5f)
            }
        }.build()
    }

    /** Crisp iOS-weight SF "square.and.pencil". */
    val SquareAndPencil: ImageVector by lazy {
        sfStrokeIcon("SquareAndPencil", 2.15f) {
            moveTo(11.2f, 4.6f)
            lineTo(7.0f, 4.6f)
            curveTo(5.3f, 4.6f, 4.0f, 5.9f, 4.0f, 7.6f)
            lineTo(4.0f, 17.0f)
            curveTo(4.0f, 18.7f, 5.3f, 20.0f, 7.0f, 20.0f)
            lineTo(16.4f, 20.0f)
            curveTo(18.1f, 20.0f, 19.4f, 18.7f, 19.4f, 17.0f)
            lineTo(19.4f, 12.8f)
            // Pencil
            moveTo(10.3f, 13.7f)
            lineTo(11.1f, 10.6f)
            lineTo(17.9f, 3.8f)
            curveTo(18.8f, 2.9f, 20.2f, 2.9f, 21.1f, 3.8f)
            curveTo(22.0f, 4.7f, 22.0f, 6.1f, 21.1f, 7.0f)
            lineTo(14.3f, 13.8f)
            close()
        }
    }

    /** Crisp iOS-weight SF "paperclip". */
    val Paperclip: ImageVector by lazy {
        sfStrokeIcon("Paperclip", 2.15f) {
            moveTo(15.8f, 6.8f)
            lineTo(8.5f, 14.1f)
            curveTo(7.5f, 15.1f, 7.5f, 16.7f, 8.5f, 17.7f)
            curveTo(9.5f, 18.7f, 11.1f, 18.7f, 12.1f, 17.7f)
            lineTo(19.2f, 10.6f)
            curveTo(21.1f, 8.7f, 21.1f, 5.7f, 19.2f, 3.8f)
            curveTo(17.3f, 1.9f, 14.3f, 1.9f, 12.4f, 3.8f)
            lineTo(5.1f, 11.1f)
            curveTo(2.4f, 13.8f, 2.4f, 18.1f, 5.1f, 20.8f)
            curveTo(7.8f, 23.5f, 12.1f, 23.5f, 14.8f, 20.8f)
            lineTo(20.0f, 15.6f)
        }
    }

    /** Crisp iOS-weight SF "square.and.arrow.up" with near-square tray and elevated arrow. */
    val ShareBox: ImageVector by lazy {
        sfStrokeIcon("ShareBox", 2.1f) {
            // Elevated upward arrow
            moveTo(12f, 14.4f); lineTo(12f, 2.6f)
            moveTo(8.5f, 6.1f); lineTo(12f, 2.6f); lineTo(15.5f, 6.1f)
            // Near-square bottom box (width 13.6, height 12.2)
            moveTo(8.6f, 9.4f); lineTo(7.2f, 9.4f)
            curveTo(6.0f, 9.4f, 5.2f, 10.2f, 5.2f, 11.4f)
            lineTo(5.2f, 19.6f)
            curveTo(5.2f, 20.8f, 6.0f, 21.6f, 7.2f, 21.6f)
            lineTo(16.8f, 21.6f)
            curveTo(18.0f, 21.6f, 18.8f, 20.8f, 18.8f, 19.6f)
            lineTo(18.8f, 11.4f)
            curveTo(18.8f, 10.2f, 18.0f, 9.4f, 16.8f, 9.4f)
            lineTo(15.4f, 9.4f)
        }
    }

    /** Bold iOS-weight SF "ellipsis" (3 crisp dots). */
    val Ellipsis: ImageVector by lazy {
        ImageVector.Builder("Ellipsis", 24.dp, 24.dp, 24f, 24f).apply {
            for (cx in floatArrayOf(5.0f, 12f, 19.0f)) {
                path(fill = SolidColor(Color.Black)) {
                    moveTo(cx - 2.25f, 12f)
                    arcTo(2.25f, 2.25f, 0f, false, true, cx + 2.25f, 12f)
                    arcTo(2.25f, 2.25f, 0f, false, true, cx - 2.25f, 12f)
                    close()
                }
            }
        }.build()
    }

    /** Bold iOS-weight SF "ellipsis.circle". */
    val EllipsisCircle: ImageVector by lazy {
        ImageVector.Builder("EllipsisCircle", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 2.8f)
                curveTo(17.08f, 2.8f, 21.2f, 6.92f, 21.2f, 12f)
                curveTo(21.2f, 17.08f, 17.08f, 21.2f, 12f, 21.2f)
                curveTo(6.92f, 21.2f, 2.8f, 17.08f, 2.8f, 12f)
                curveTo(2.8f, 6.92f, 6.92f, 2.8f, 12f, 2.8f)
                close()
            }
            for (cx in floatArrayOf(7.6f, 12f, 16.4f)) {
                path(fill = SolidColor(Color.Black)) {
                    moveTo(cx - 1.3f, 12f)
                    arcTo(1.3f, 1.3f, 0f, false, true, cx + 1.3f, 12f)
                    arcTo(1.3f, 1.3f, 0f, false, true, cx - 1.3f, 12f)
                    close()
                }
            }
        }.build()
    }

    /** Bold iOS-weight rounded "arrow.uturn.backward" (exact match to Todo-reminders). */
    val UndoUturn: ImageVector by lazy {
        sfStrokeIcon("UndoUturn", 2.45f) {
            moveTo(8.6f, 5.0f); lineTo(4.4f, 9.1f); lineTo(8.6f, 13.2f)
            moveTo(4.8f, 9.1f); lineTo(14.0f, 9.1f)
            curveTo(17.1f, 9.1f, 19.4f, 11.4f, 19.4f, 14.3f)
            curveTo(19.4f, 17.2f, 17.1f, 19.4f, 14.0f, 19.4f)
            lineTo(10.6f, 19.4f)
        }
    }

    /** Bold iOS-weight rounded "arrow.uturn.forward". */
    val RedoUturn: ImageVector by lazy {
        sfStrokeIcon("RedoUturn", 2.45f) {
            moveTo(15.4f, 5.0f); lineTo(19.6f, 9.1f); lineTo(15.4f, 13.2f)
            moveTo(19.2f, 9.1f); lineTo(10.0f, 9.1f)
            curveTo(6.9f, 9.1f, 4.6f, 11.4f, 4.6f, 14.3f)
            curveTo(4.6f, 17.2f, 6.9f, 19.4f, 10.0f, 19.4f)
            lineTo(13.4f, 19.4f)
        }
    }

    /** Bold iOS-weight rounded "plus", "xmark", "checkmark", "magnifyingglass". */
    val BoldPlus: ImageVector by lazy {
        sfStrokeIcon("BoldPlus", 2.6f) {
            moveTo(12f, 4.8f); lineTo(12f, 19.2f)
            moveTo(4.8f, 12f); lineTo(19.2f, 12f)
        }
    }

    val BoldXmark: ImageVector by lazy {
        sfStrokeIcon("BoldXmark", 2.45f) {
            moveTo(6.0f, 6.0f); lineTo(18.0f, 18.0f)
            moveTo(18.0f, 6.0f); lineTo(6.0f, 18.0f)
        }
    }

    val BoldCheckmark: ImageVector by lazy {
        sfStrokeIcon("BoldCheckmark", 2.6f) {
            moveTo(4.8f, 12.6f); lineTo(9.6f, 17.4f); lineTo(19.2f, 7.0f)
        }
    }

    val MagnifyingGlass: ImageVector by lazy {
        sfStrokeIcon("MagnifyingGlass", 2.25f) {
            moveTo(10.6f, 3.6f)
            curveTo(14.47f, 3.6f, 17.6f, 6.73f, 17.6f, 10.6f)
            curveTo(17.6f, 14.47f, 14.47f, 17.6f, 10.6f, 17.6f)
            curveTo(6.73f, 17.6f, 3.6f, 14.47f, 3.6f, 10.6f)
            curveTo(3.6f, 6.73f, 6.73f, 3.6f, 10.6f, 3.6f)
            close()
            moveTo(15.8f, 15.8f); lineTo(20.4f, 20.4f)
        }
    }

    val SquareGrid2x2: ImageVector by lazy {
        ImageVector.Builder("SquareGrid2x2", 24.dp, 24.dp, 24f, 24f).apply {
            val boxes = listOf(
                Pair(3.5f, 3.5f),
                Pair(13.5f, 3.5f),
                Pair(3.5f, 13.5f),
                Pair(13.5f, 13.5f),
            )
            for ((x, y) in boxes) {
                path(
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2.0f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                ) {
                    val s = 7f
                    val r = 1.8f
                    moveTo(x + r, y)
                    lineTo(x + s - r, y)
                    quadTo(x + s, y, x + s, y + r)
                    lineTo(x + s, y + s - r)
                    quadTo(x + s, y + s, x + s - r, y + s)
                    lineTo(x + r, y + s)
                    quadTo(x, y + s, x, y + s - r)
                    lineTo(x, y + r)
                    quadTo(x, y, x + r, y)
                    close()
                }
            }
        }.build()
    }

    val CallRecordingBadge: ImageVector by lazy {
        ImageVector.Builder("CallRecordingBadge", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7.2f, 4.3f)
                curveTo(6.3f, 3.8f, 4.7f, 5.2f, 4.7f, 6.9f)
                curveTo(4.7f, 12.8f, 11.2f, 19.3f, 17.1f, 19.3f)
                curveTo(18.8f, 19.3f, 20.2f, 17.7f, 19.7f, 16.8f)
                lineTo(16.9f, 14.3f)
                curveTo(16.3f, 13.8f, 15.3f, 14.0f, 14.8f, 14.6f)
                lineTo(13.9f, 15.6f)
                curveTo(11.7f, 14.4f, 9.6f, 12.3f, 8.4f, 10.1f)
                lineTo(9.4f, 9.2f)
                curveTo(10.0f, 8.7f, 10.2f, 7.7f, 9.7f, 7.1f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(13.5f, 7.5f); lineTo(13.5f, 9.8f)
                moveTo(16.2f, 5.3f); lineTo(16.2f, 10.8f)
                moveTo(18.9f, 6.8f); lineTo(18.9f, 9.3f)
            }
        }.build()
    }

    /** Crisp iOS-weight SF "arrow.up.arrow.down". */
    val ArrowUpArrowDown: ImageVector by lazy {
        sfStrokeIcon("ArrowUpArrowDown", 2.15f) {
            moveTo(7.5f, 19.2f); lineTo(7.5f, 4.8f)
            moveTo(4.2f, 8.1f); lineTo(7.5f, 4.8f); lineTo(10.8f, 8.1f)
            moveTo(16.5f, 4.8f); lineTo(16.5f, 19.2f)
            moveTo(13.2f, 15.9f); lineTo(16.5f, 19.2f); lineTo(19.8f, 15.9f)
        }
    }

    /** Crisp iOS-weight SF "calendar". */
    val CalendarOutline: ImageVector by lazy {
        sfStrokeIcon("CalendarOutline", 2.1f) {
            moveTo(5.4f, 4.8f)
            lineTo(18.6f, 4.8f)
            curveTo(19.9f, 4.8f, 20.8f, 5.7f, 20.8f, 7.0f)
            lineTo(20.8f, 18.4f)
            curveTo(20.8f, 19.7f, 19.9f, 20.6f, 18.6f, 20.6f)
            lineTo(5.4f, 20.6f)
            curveTo(4.1f, 20.6f, 3.2f, 19.7f, 3.2f, 18.4f)
            lineTo(3.2f, 7.0f)
            curveTo(3.2f, 5.7f, 4.1f, 4.8f, 5.4f, 4.8f)
            close()
            moveTo(3.4f, 9.6f); lineTo(20.6f, 9.6f)
            moveTo(8.0f, 3.0f); lineTo(8.0f, 6.2f)
            moveTo(16.0f, 3.0f); lineTo(16.0f, 6.2f)
        }
    }

    /** Crisp iOS-weight SF "clock". */
    val ClockOutline: ImageVector by lazy {
        sfStrokeIcon("ClockOutline", 2.1f) {
            moveTo(12f, 3.2f)
            curveTo(16.86f, 3.2f, 20.8f, 7.14f, 20.8f, 12f)
            curveTo(20.8f, 16.86f, 16.86f, 20.8f, 12f, 20.8f)
            curveTo(7.14f, 20.8f, 3.2f, 16.86f, 3.2f, 12f)
            curveTo(3.2f, 7.14f, 7.14f, 3.2f, 12f, 3.2f)
            close()
            moveTo(12f, 7.0f); lineTo(12f, 12.2f); lineTo(15.6f, 14.2f)
        }
    }

    /** Crisp iOS-weight SF "line.3.horizontal" (drag handle). */
    val Line3Horizontal: ImageVector by lazy {
        sfStrokeIcon("Line3Horizontal", 2.2f) {
            moveTo(4.5f, 7.2f); lineTo(19.5f, 7.2f)
            moveTo(4.5f, 12.0f); lineTo(19.5f, 12.0f)
            moveTo(4.5f, 16.8f); lineTo(19.5f, 16.8f)
        }
    }

    /** Crisp iOS-weight SF "pencil". */
    val PencilOutline: ImageVector by lazy {
        sfStrokeIcon("PencilOutline", 2.15f) {
            moveTo(4.2f, 19.8f)
            lineTo(5.6f, 15.2f)
            lineTo(16.0f, 4.8f)
            curveTo(16.9f, 3.9f, 18.3f, 3.9f, 19.2f, 4.8f)
            curveTo(20.1f, 5.7f, 20.1f, 7.1f, 19.2f, 8.0f)
            lineTo(8.8f, 18.4f)
            close()
            moveTo(14.1f, 6.7f); lineTo(17.3f, 9.9f)
        }
    }

    /** Crisp iOS-weight SF "link" angled 45° toward upper-right. */
    val DiagonalLink: ImageVector by lazy {
        sfStrokeIcon("DiagonalLink", 2.15f) {
            // Upper-right link loop
            moveTo(10.6f, 13.4f)
            curveTo(9.4f, 12.2f, 9.4f, 10.2f, 10.6f, 9.0f)
            lineTo(14.2f, 5.4f)
            curveTo(15.6f, 4.0f, 17.9f, 4.0f, 19.3f, 5.4f)
            curveTo(20.7f, 6.8f, 20.7f, 9.1f, 19.3f, 10.5f)
            lineTo(17.2f, 12.6f)
            // Lower-left link loop
            moveTo(13.4f, 10.6f)
            curveTo(14.6f, 11.8f, 14.6f, 13.8f, 13.4f, 15.0f)
            lineTo(9.8f, 18.6f)
            curveTo(8.4f, 20.0f, 6.1f, 20.0f, 4.7f, 18.6f)
            curveTo(3.3f, 17.2f, 3.3f, 14.9f, 4.7f, 13.5f)
            lineTo(6.8f, 11.4f)
        }
    }

    /** Crisp iOS-weight 3-rectangle "附件视图 / 显示为" icon matching 39D29D30.png. */
    val AttachmentViewLayout: ImageVector by lazy {
        sfStrokeIcon("AttachmentViewLayout", 1.85f) {
            // Left-top wide rounded rect (x: 2.8..12.2, y: 5.5..11.0, r: 1.5)
            moveTo(4.3f, 5.5f); lineTo(10.7f, 5.5f)
            quadTo(12.2f, 5.5f, 12.2f, 7.0f); lineTo(12.2f, 9.5f)
            quadTo(12.2f, 11.0f, 10.7f, 11.0f); lineTo(4.3f, 11.0f)
            quadTo(2.8f, 11.0f, 2.8f, 9.5f); lineTo(2.8f, 7.0f)
            quadTo(2.8f, 5.5f, 4.3f, 5.5f); close()

            // Left-bottom narrower rounded rect (x: 5.0..12.2, y: 13.6..18.5, r: 1.4)
            moveTo(6.4f, 13.6f); lineTo(10.8f, 13.6f)
            quadTo(12.2f, 13.6f, 12.2f, 15.0f); lineTo(12.2f, 17.1f)
            quadTo(12.2f, 18.5f, 10.8f, 18.5f); lineTo(6.4f, 18.5f)
            quadTo(5.0f, 18.5f, 5.0f, 17.1f); lineTo(5.0f, 15.0f)
            quadTo(5.0f, 13.6f, 6.4f, 13.6f); close()

            // Right tall vertical rounded rect (x: 15.0..21.2, y: 5.5..18.5, r: 1.6)
            moveTo(16.6f, 5.5f); lineTo(19.6f, 5.5f)
            quadTo(21.2f, 5.5f, 21.2f, 7.1f); lineTo(21.2f, 16.9f)
            quadTo(21.2f, 18.5f, 19.6f, 18.5f); lineTo(16.6f, 18.5f)
            quadTo(15.0f, 18.5f, 15.0f, 16.9f); lineTo(15.0f, 7.1f)
            quadTo(15.0f, 5.5f, 16.6f, 5.5f); close()
        }
    }
}

/**
 * Maps Apple Notes SF Symbols to consistent iOS-weight rounded vectors matching Todo-reminders.
 */
object NotesIconResolver : GlasmioIconResolver {
    override fun resolve(systemName: String): ImageVector = when (systemName) {
        "folder.badge.plus", "folder.fill.badge.plus" -> NotesVectorIcons.FolderBadgePlus
        "folder", "folder.fill" -> NotesVectorIcons.FolderOutline
        "folder.badge.gearshape" -> Icons.Rounded.Settings
        "gearshape", "gearshape.fill" -> Icons.Rounded.Settings
        "folder.arrow.right" -> Icons.AutoMirrored.Rounded.DriveFileMove
        "square.and.pencil" -> NotesVectorIcons.SquareAndPencil
        "waveform.badge.mic" -> NotesVectorIcons.CallRecordingBadge
        "waveform" -> Icons.Rounded.GraphicEq
        "person.2.fill", "person.2" -> Icons.Rounded.Group
        "lock.fill", "lock" -> Icons.Rounded.Lock
        "lock.open" -> Icons.Rounded.LockOpen
        "lock.shield" -> Icons.Rounded.Security
        "icloud" -> Icons.Rounded.Cloud
        "info.circle" -> Icons.Rounded.Info
        "checklist" -> NotesVectorIcons.NotesChecklist
        "number" -> Icons.Rounded.Tag
        "pencil.tip.crop.circle", "scribble.variable" -> NotesVectorIcons.MarkupCircle
        "doc.viewfinder", "doc.text.viewfinder" -> Icons.Rounded.DocumentScanner
        "paperclip" -> NotesVectorIcons.Paperclip
        "mic", "mic.fill" -> Icons.Rounded.Mic
        "magnifyingglass" -> NotesVectorIcons.MagnifyingGlass
        "plus" -> NotesVectorIcons.BoldPlus
        "xmark" -> NotesVectorIcons.BoldXmark
        "checkmark" -> NotesVectorIcons.BoldCheckmark
        "checkmark.circle" -> Icons.Outlined.CheckCircle
        "pin" -> Icons.Outlined.PushPin
        "pin.fill" -> Icons.Rounded.PushPin
        "trash", "trash.fill" -> NotesVectorIcons.BoldTrash
        "arrow.uturn.backward" -> NotesVectorIcons.UndoUturn
        "arrow.uturn.forward" -> NotesVectorIcons.RedoUturn
        "scissors" -> Icons.Rounded.ContentCut
        "doc.on.doc" -> Icons.Rounded.ContentCopy
        "doc.on.clipboard" -> Icons.Rounded.ContentPaste
        "rectangle.badge.minus" -> Icons.Outlined.IndeterminateCheckBox
        "rectangle.badge.plus" -> Icons.Outlined.AddBox
        "plus.square.on.square" -> Icons.Rounded.FileCopy
        "file.copy" -> Icons.Rounded.FileCopy
        "square.and.arrow.up" -> NotesVectorIcons.ShareBox
        "ellipsis" -> NotesVectorIcons.Ellipsis
        "ellipsis.circle" -> NotesVectorIcons.EllipsisCircle
        "list.bullet" -> Icons.AutoMirrored.Rounded.FormatListBulleted
        "list.dash" -> Icons.Rounded.HorizontalRule
        "list.number" -> Icons.Rounded.FormatListNumbered
        "view.list" -> Icons.AutoMirrored.Rounded.ViewList
        "tablecells" -> Icons.Rounded.TableChart
        "bold" -> Icons.Rounded.FormatBold
        "italic" -> Icons.Rounded.FormatItalic
        "underline" -> Icons.Rounded.FormatUnderlined
        "strikethrough" -> Icons.Rounded.FormatStrikethrough
        "highlighter" -> Icons.Rounded.BorderColor
        "link" -> NotesVectorIcons.DiagonalLink
        "decrease.indent" -> Icons.AutoMirrored.Rounded.FormatIndentDecrease
        "increase.indent" -> Icons.AutoMirrored.Rounded.FormatIndentIncrease
        "arrow.up.to.line" -> Icons.Rounded.VerticalAlignTop
        "arrow.down.to.line" -> Icons.Rounded.VerticalAlignBottom
        "text.quote" -> Icons.Rounded.FormatQuote
        "equal.circle" -> Icons.Rounded.Functions
        "squiggly" -> Icons.Rounded.GridOn
        "photo.on.rectangle" -> Icons.Rounded.PhotoLibrary
        "camera" -> Icons.Rounded.PhotoCamera
        "video" -> Icons.Rounded.Videocam
        "eye" -> Icons.Rounded.RemoveRedEye
        "printer" -> Icons.Rounded.Print
        "doc" -> Icons.Outlined.Description
        "map" -> Icons.Rounded.Map
        "globe" -> Icons.Rounded.Web
        "note.text" -> Icons.AutoMirrored.Rounded.StickyNote2
        "play.fill" -> Icons.Rounded.PlayArrow
        "pause.fill" -> Icons.Rounded.Pause
        "speaker.wave.2.fill" -> Icons.AutoMirrored.Rounded.VolumeUp
        "speaker.slash.fill" -> Icons.AutoMirrored.Rounded.VolumeOff
        "gobackward.10" -> Icons.Rounded.Replay10
        "goforward.10" -> Icons.Rounded.Forward10
        "gauge.with.dots.needle.67percent" -> Icons.Rounded.Speed
        "arrow.up.right.square" -> Icons.AutoMirrored.Rounded.OpenInNew
        "arrow.up.left.and.arrow.down.right" -> Icons.Rounded.OpenInFull
        "textformat" -> Icons.Rounded.TextFields
        "chevron.left" -> GlasmioChevrons.Left
        "chevron.backward" -> GlasmioChevrons.Backward
        "chevron.right" -> GlasmioChevrons.Right
        "chevron.forward" -> GlasmioChevrons.Forward
        "chevron.down" -> GlasmioChevrons.Down
        "chevron.up" -> GlasmioChevrons.Up
        "chevron.up.chevron.down" -> Icons.Rounded.UnfoldMore
        "folder.copy" -> Icons.Outlined.FolderCopy
        "panorama" -> Icons.Rounded.Panorama
        "arrow.up.arrow.down" -> NotesVectorIcons.ArrowUpArrowDown
        "calendar" -> NotesVectorIcons.CalendarOutline
        "clock" -> NotesVectorIcons.ClockOutline
        "line.3.horizontal" -> NotesVectorIcons.Line3Horizontal
        "pencil" -> NotesVectorIcons.PencilOutline
        "attachment.view.layout", "square.grid.2x2" -> NotesVectorIcons.AttachmentViewLayout
        else -> MaterialGlasmioIconResolver.resolve(systemName)
    }
}
