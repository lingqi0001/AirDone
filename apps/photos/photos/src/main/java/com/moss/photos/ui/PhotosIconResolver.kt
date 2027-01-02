package com.moss.photos.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Panorama
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Portrait
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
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

private fun sfStrokeIcon(
    name: String,
    strokeWidth: Float = 1.9f,
    builder: PathBuilder.() -> Unit,
): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(
            PathData(builder),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()

private object PhotosVectorIcons {
    /** Authentic iOS 26 SF "trash" outline with 3 vertical ribs inside the bin (uniform 1.65f stroke). */
    val TrashThreeLines: ImageVector by lazy {
        sfStrokeIcon("TrashThreeLines", 1.65f) {
            moveTo(4.0f, 6.4f); lineTo(20.0f, 6.4f)
            moveTo(8.9f, 6.4f); lineTo(9.4f, 4.2f)
            curveTo(9.55f, 3.65f, 9.95f, 3.35f, 10.5f, 3.35f)
            lineTo(13.5f, 3.35f)
            curveTo(14.05f, 3.35f, 14.45f, 3.65f, 14.6f, 4.2f)
            lineTo(15.1f, 6.4f)
            moveTo(6.1f, 6.4f); lineTo(7.0f, 18.7f)
            curveTo(7.12f, 19.85f, 8.0f, 20.6f, 9.15f, 20.6f)
            lineTo(14.85f, 20.6f)
            curveTo(16.0f, 20.6f, 16.88f, 19.85f, 17.0f, 18.7f)
            lineTo(17.9f, 6.4f)
            moveTo(9.6f, 10.1f); lineTo(9.85f, 17.1f)
            moveTo(12.0f, 10.1f); lineTo(12.0f, 17.1f)
            moveTo(14.4f, 10.1f); lineTo(14.15f, 17.1f)
        }
    }

    /** Authentic iOS 26 SF "info.circle" (hollow circle outline + i). */
    val InfoCircleOutline: ImageVector by lazy {
        ImageVector.Builder("InfoCircleOutline", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 2.75f)
                arcTo(9.25f, 9.25f, 0f, false, true, 12f, 21.25f)
                arcTo(9.25f, 9.25f, 0f, false, true, 12f, 2.75f)
                close()
                // Stem of "i"
                moveTo(11.1f, 11.1f); lineTo(12.1f, 11.1f); lineTo(12.1f, 16.2f)
                moveTo(10.8f, 16.4f); lineTo(13.4f, 16.4f)
            }
            // Dot of "i"
            path(fill = SolidColor(Color.Black)) {
                moveTo(10.85f, 7.8f)
                arcTo(1.15f, 1.15f, 0f, false, true, 13.15f, 7.8f)
                arcTo(1.15f, 1.15f, 0f, false, true, 10.85f, 7.8f)
                close()
            }
        }.build()
    }

    /** Authentic iOS 26 SF "info.circle.fill" (solid circle with transparent i cutout). */
    val InfoCircleFilled: ImageVector by lazy {
        ImageVector.Builder("InfoCircleFilled", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            ) {
                // Outer solid circle
                moveTo(12f, 2.5f)
                arcTo(9.5f, 9.5f, 0f, false, true, 12f, 21.5f)
                arcTo(9.5f, 9.5f, 0f, false, true, 12f, 2.5f)
                close()
                // Dot cutout
                moveTo(10.85f, 7.7f)
                arcTo(1.15f, 1.15f, 0f, false, true, 13.15f, 7.7f)
                arcTo(1.15f, 1.15f, 0f, false, true, 10.85f, 7.7f)
                close()
                // Stem cutout
                moveTo(10.95f, 10.6f)
                lineTo(13.05f, 10.6f)
                lineTo(13.05f, 16.9f)
                lineTo(10.95f, 16.9f)
                close()
            }
        }.build()
    }

    /** Authentic iOS 26 SF "square.and.arrow.up" share tray + elevated arrow (uniform 1.65f stroke). */
    val ShareBox: ImageVector by lazy {
        sfStrokeIcon("ShareBox", 1.65f) {
            moveTo(12f, 14.2f); lineTo(12f, 3.2f)
            moveTo(8.6f, 6.6f); lineTo(12f, 3.2f); lineTo(15.4f, 6.6f)
            moveTo(8.6f, 9.4f); lineTo(7.3f, 9.4f)
            curveTo(6.1f, 9.4f, 5.3f, 10.2f, 5.3f, 11.4f)
            lineTo(5.3f, 18.9f)
            curveTo(5.3f, 20.1f, 6.1f, 20.9f, 7.3f, 20.9f)
            lineTo(16.7f, 20.9f)
            curveTo(17.9f, 20.9f, 18.7f, 20.1f, 18.7f, 18.9f)
            lineTo(18.7f, 11.4f)
            curveTo(18.7f, 10.2f, 17.9f, 9.4f, 16.7f, 9.4f)
            lineTo(15.4f, 9.4f)
        }
    }

    /** Authentic iOS concentric Live Photo symbol (inner circle + ring + dashed outer ring, uniform stroke). */
    val LivePhoto: ImageVector by lazy {
        ImageVector.Builder("LivePhoto", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10.0f, 12f)
                arcTo(2.0f, 2.0f, 0f, false, true, 14.0f, 12f)
                arcTo(2.0f, 2.0f, 0f, false, true, 10.0f, 12f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 6.5f)
                arcTo(5.5f, 5.5f, 0f, false, true, 12f, 17.5f)
                arcTo(5.5f, 5.5f, 0f, false, true, 12f, 6.5f)
                close()
            }
            val r = 9.0f
            val dotR = 0.8f
            for (i in 0 until 12) {
                val angle = Math.toRadians(i * 30.0)
                val cx = 12f + (r * kotlin.math.cos(angle)).toFloat()
                val cy = 12f + (r * kotlin.math.sin(angle)).toFloat()
                path(fill = SolidColor(Color.Black)) {
                    moveTo(cx - dotR, cy)
                    arcTo(dotR, dotR, 0f, false, true, cx + dotR, cy)
                    arcTo(dotR, dotR, 0f, false, true, cx - dotR, cy)
                    close()
                }
            }
        }.build()
    }

    /** Crisp dotted ring helper matching Apple Photos Live Photo effect menu icons (IMG_5224). */
    private fun androidx.compose.ui.graphics.vector.ImageVector.Builder.addLiveDottedRing(
        radius: Float = 9.2f,
        dotRadius: Float = 0.72f,
        count: Int = 14,
    ) {
        for (i in 0 until count) {
            val angle = Math.toRadians(i * (360.0 / count))
            val cx = 12f + (radius * kotlin.math.cos(angle)).toFloat()
            val cy = 12f + (radius * kotlin.math.sin(angle)).toFloat()
            path(fill = SolidColor(Color.Black)) {
                moveTo(cx - dotRadius, cy)
                arcTo(dotRadius, dotRadius, 0f, false, true, cx + dotRadius, cy)
                arcTo(dotRadius, dotRadius, 0f, false, true, cx - dotRadius, cy)
                close()
            }
        }
    }

    /** SF-style Live Photo Loop icon (dotted outer ring + circular loop ribbon). */
    val LivePhotoLoop: ImageVector by lazy {
        ImageVector.Builder("LivePhotoLoop", 24.dp, 24.dp, 24f, 24f).apply {
            addLiveDottedRing()
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.3f, 15.6f)
                curveTo(6.9f, 14.3f, 6.6f, 12.1f, 7.5f, 10.3f)
                curveTo(8.4f, 8.5f, 10.1f, 7.6f, 12.0f, 7.6f)
                curveTo(13.9f, 7.6f, 15.6f, 8.5f, 16.5f, 10.3f)
                curveTo(17.4f, 12.1f, 17.1f, 14.3f, 15.7f, 15.6f)
                curveTo(14.5f, 16.7f, 12.6f, 16.5f, 11.4f, 15.4f)
                moveTo(9.8f, 16.1f); lineTo(11.6f, 15.2f); lineTo(10.6f, 13.7f)
            }
        }.build()
    }

    /** SF-style Live Photo Bounce icon (dotted outer ring + horizontal double-headed arrow). */
    val LivePhotoBounce: ImageVector by lazy {
        ImageVector.Builder("LivePhotoBounce", 24.dp, 24.dp, 24f, 24f).apply {
            addLiveDottedRing()
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7.3f, 12.0f); lineTo(16.7f, 12.0f)
                moveTo(9.5f, 9.8f); lineTo(7.1f, 12.0f); lineTo(9.5f, 14.2f)
                moveTo(14.5f, 9.8f); lineTo(16.9f, 12.0f); lineTo(14.5f, 14.2f)
            }
        }.build()
    }

    /** SF-style Live Photo Long Exposure icon (dotted outer ring + curved shutter arc + center dot). */
    val LivePhotoLongExposure: ImageVector by lazy {
        ImageVector.Builder("LivePhotoLongExposure", 24.dp, 24.dp, 24f, 24f).apply {
            addLiveDottedRing()
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12.0f, 7.6f)
                arcTo(4.4f, 4.4f, 0f, true, true, 7.6f, 12.0f)
                moveTo(12.0f, 12.0f); lineTo(14.6f, 9.5f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.0f, 12.0f)
                arcTo(1.0f, 1.0f, 0f, false, true, 13.0f, 12.0f)
                arcTo(1.0f, 1.0f, 0f, false, true, 11.0f, 12.0f)
                close()
            }
        }.build()
    }

    /** SF-style Live Photo Off icon (`livephoto.slash`). */
    val LivePhotoSlash: ImageVector by lazy {
        ImageVector.Builder("LivePhotoSlash", 24.dp, 24.dp, 24f, 24f).apply {
            addLiveDottedRing(radius = 9.0f, dotRadius = 0.78f, count = 12)
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.55f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 6.5f)
                arcTo(5.5f, 5.5f, 0f, false, true, 12f, 17.5f)
                arcTo(5.5f, 5.5f, 0f, false, true, 12f, 6.5f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(10.0f, 12f)
                arcTo(2.0f, 2.0f, 0f, false, true, 14.0f, 12f)
                arcTo(2.0f, 2.0f, 0f, false, true, 10.0f, 12f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(3.4f, 3.4f); lineTo(20.6f, 20.6f)
            }
        }.build()
    }

    /** Crisp 3-dot iOS SF "ellipsis". */
    val Ellipsis: ImageVector by lazy {
        ImageVector.Builder("Ellipsis", 24.dp, 24.dp, 24f, 24f).apply {
            for (cx in floatArrayOf(5.2f, 12f, 18.8f)) {
                path(fill = SolidColor(Color.Black)) {
                    moveTo(cx - 2.1f, 12f)
                    arcTo(2.1f, 2.1f, 0f, false, true, cx + 2.1f, 12f)
                    arcTo(2.1f, 2.1f, 0f, false, true, cx - 2.1f, 12f)
                    close()
                }
            }
        }.build()
    }

    /** Crisp iOS SF "square.grid.2x2" (uniform 1.6f stroke). */
    val SquareGrid2x2: ImageVector by lazy {
        ImageVector.Builder("SquareGrid2x2", 24.dp, 24.dp, 24f, 24f).apply {
            val boxes = listOf(3.5f to 3.5f, 13.3f to 3.5f, 3.5f to 13.3f, 13.3f to 13.3f)
            for ((x, y) in boxes) {
                path(
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.6f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                ) {
                    val s = 7.2f
                    val r = 1.6f
                    moveTo(x + r, y); lineTo(x + s - r, y)
                    quadTo(x + s, y, x + s, y + r); lineTo(x + s, y + s - r)
                    quadTo(x + s, y + s, x + s - r, y + s); lineTo(x + r, y + s)
                    quadTo(x, y + s, x, y + s - r); lineTo(x, y + r)
                    quadTo(x, y, x + r, y); close()
                }
            }
        }.build()
    }

    /**
     * Exact iOS 27.2 Photos Library tab icon (`photo.on.rectangle.fill`):
     * scaled generously across 24x24 so it matches Apple's bold tab bar silhouette 1:1.
     */
    val AppleLibraryTab: ImageVector by lazy {
        ImageVector.Builder("AppleLibraryTab", 24.dp, 24.dp, 24f, 24f).apply {
            // Back card peeking above/left: x=[1.2..17.6], y=[2.8..16.2]
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            ) {
                moveTo(3.9f, 2.8f); lineTo(14.9f, 2.8f)
                quadTo(17.6f, 2.8f, 17.6f, 5.5f); lineTo(17.6f, 6.2f)
                lineTo(7.4f, 6.2f)
                quadTo(4.0f, 6.2f, 4.0f, 9.6f); lineTo(4.0f, 16.2f)
                lineTo(3.9f, 16.2f)
                quadTo(1.2f, 16.2f, 1.2f, 13.5f); lineTo(1.2f, 5.5f)
                quadTo(1.2f, 2.8f, 3.9f, 2.8f); close()
            }
            // Front solid photo card with crisp EvenOdd mountain + sun cutouts: x=[5.4..22.8], y=[7.6..21.2]
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            ) {
                moveTo(8.1f, 7.6f); lineTo(20.1f, 7.6f)
                quadTo(22.8f, 7.6f, 22.8f, 10.3f); lineTo(22.8f, 18.5f)
                quadTo(22.8f, 21.2f, 20.1f, 21.2f); lineTo(8.1f, 21.2f)
                quadTo(5.4f, 21.2f, 5.4f, 18.5f); lineTo(5.4f, 10.3f)
                quadTo(5.4f, 7.6f, 8.1f, 7.6f); close()

                // Sun cutout
                moveTo(10.7f, 11.2f)
                arcTo(1.5f, 1.5f, 0f, false, true, 13.7f, 11.2f)
                arcTo(1.5f, 1.5f, 0f, false, true, 10.7f, 11.2f)
                close()

                // Mountain peaks cutout
                moveTo(7.2f, 19.4f)
                lineTo(10.7f, 15.3f)
                quadTo(11.2f, 14.75f, 11.7f, 15.3f)
                lineTo(13.4f, 17.2f)
                lineTo(16.95f, 12.75f)
                quadTo(17.5f, 12.05f, 18.1f, 12.75f)
                lineTo(21.0f, 16.8f)
                lineTo(21.0f, 18.5f)
                quadTo(21.0f, 19.4f, 20.1f, 19.4f)
                close()
            }
        }.build()
    }

    /**
     * Exact iOS 27.2 Photos Collections tab icon (`rectangle.stack.fill`):
     * scaled generously across 24x24 with bold clean stepped lips matching Apple's tab bar 1:1.
     */
    val AppleCollectionsTab: ImageVector by lazy {
        ImageVector.Builder("AppleCollectionsTab", 24.dp, 24.dp, 24f, 24f).apply {
            // Top thin lip: x=[6.4..17.6], y=[2.2..3.8]
            path(fill = SolidColor(Color.Black)) {
                moveTo(7.2f, 2.2f); lineTo(16.8f, 2.2f)
                quadTo(17.6f, 2.2f, 17.6f, 3.0f)
                quadTo(17.6f, 3.8f, 16.8f, 3.8f); lineTo(7.2f, 3.8f)
                quadTo(6.4f, 3.8f, 6.4f, 3.0f)
                quadTo(6.4f, 2.2f, 7.2f, 2.2f); close()
            }
            // Middle lip: x=[4.4..19.6], y=[5.1..6.8]
            path(fill = SolidColor(Color.Black)) {
                moveTo(5.25f, 5.1f); lineTo(18.75f, 5.1f)
                quadTo(19.6f, 5.1f, 19.6f, 5.95f)
                quadTo(19.6f, 6.8f, 18.75f, 6.8f); lineTo(5.25f, 6.8f)
                quadTo(4.4f, 6.8f, 4.4f, 5.95f)
                quadTo(4.4f, 5.1f, 5.25f, 5.1f); close()
            }
            // Main wide solid card: x=[2.2..21.8], y=[8.2..21.6], r=3.2
            path(fill = SolidColor(Color.Black)) {
                moveTo(5.4f, 8.2f); lineTo(18.6f, 8.2f)
                quadTo(21.8f, 8.2f, 21.8f, 11.4f); lineTo(21.8f, 18.4f)
                quadTo(21.8f, 21.6f, 18.6f, 21.6f); lineTo(5.4f, 21.6f)
                quadTo(2.2f, 21.6f, 2.2f, 18.4f); lineTo(2.2f, 11.4f)
                quadTo(2.2f, 8.2f, 5.4f, 8.2f); close()
            }
        }.build()
    }

    /** Crisp SF outline `rectangle.stack` for menus & list rows (uniform 1.65f stroke). */
    val CollectionsOutline: ImageVector by lazy {
        sfStrokeIcon("CollectionsOutline", 1.65f) {
            moveTo(7.4f, 3.8f); lineTo(16.6f, 3.8f)
            moveTo(5.4f, 6.8f); lineTo(18.6f, 6.8f)
            moveTo(5.8f, 9.8f); lineTo(18.2f, 9.8f)
            quadTo(20.2f, 9.8f, 20.2f, 11.8f); lineTo(20.2f, 18.2f)
            quadTo(20.2f, 20.2f, 18.2f, 20.2f); lineTo(5.8f, 20.2f)
            quadTo(3.8f, 20.2f, 3.8f, 18.2f); lineTo(3.8f, 11.8f)
            quadTo(3.8f, 9.8f, 5.8f, 9.8f); close()
        }
    }

    /** Crisp iOS SF "line.3.horizontal" reorder grabber bars. */
    val ThreeBarsEqual: ImageVector by lazy {
        sfStrokeIcon("ThreeBarsEqual", 1.75f) {
            moveTo(4.0f, 7.2f); lineTo(20.0f, 7.2f)
            moveTo(4.0f, 12.0f); lineTo(20.0f, 12.0f)
            moveTo(4.0f, 16.8f); lineTo(20.0f, 16.8f)
        }
    }

    /** Crisp iOS SF "line.3.horizontal.decrease" centered tapering filter bars (matched to iOS 27.2). */
    val FilterLines: ImageVector by lazy {
        sfStrokeIcon("FilterLines", 1.95f) {
            moveTo(3.2f, 7.0f); lineTo(20.8f, 7.0f)
            moveTo(6.3f, 12.0f); lineTo(17.7f, 12.0f)
            moveTo(9.4f, 17.0f); lineTo(14.6f, 17.0f)
        }
    }

    /** Clean Apple SF `magnifyingglass` with crisp ring and slightly thicker handle (iOS 27.2 parity). */
    val SearchLens: ImageVector by lazy {
        ImageVector.Builder("SearchLens", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10.5f, 3.3f)
                arcTo(7.2f, 7.2f, 0f, false, true, 10.5f, 17.7f)
                arcTo(7.2f, 7.2f, 0f, false, true, 10.5f, 3.3f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.65f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(15.7f, 15.7f)
                lineTo(20.8f, 20.8f)
            }
        }.build()
    }

    /** Authentic SF `rectangle.compress.vertical` for 全部折叠. */
    val CollapseAll: ImageVector by lazy {
        sfStrokeIcon("CollapseAll", 1.65f) {
            // Middle horizontal divider line
            moveTo(4.0f, 12.0f); lineTo(20.0f, 12.0f)
            // Top downward arrow
            moveTo(12.0f, 3.4f); lineTo(12.0f, 8.8f)
            moveTo(9.3f, 6.2f); lineTo(12.0f, 8.9f); lineTo(14.7f, 6.2f)
            // Bottom upward arrow
            moveTo(12.0f, 20.6f); lineTo(12.0f, 15.2f)
            moveTo(9.3f, 17.8f); lineTo(12.0f, 15.1f); lineTo(14.7f, 17.8f)
        }
    }

    /** Authentic SF `rectangle.expand.vertical` for 全部展开. */
    val ExpandAll: ImageVector by lazy {
        sfStrokeIcon("ExpandAll", 1.65f) {
            // Middle horizontal divider line
            moveTo(4.0f, 12.0f); lineTo(20.0f, 12.0f)
            // Top upward arrow
            moveTo(12.0f, 8.9f); lineTo(12.0f, 3.5f)
            moveTo(9.3f, 6.2f); lineTo(12.0f, 3.5f); lineTo(14.7f, 6.2f)
            // Bottom downward arrow
            moveTo(12.0f, 15.1f); lineTo(12.0f, 20.5f)
            moveTo(9.3f, 17.8f); lineTo(12.0f, 20.5f); lineTo(14.7f, 17.8f)
        }
    }

    /** Clean Apple SF outline chevrons (uniform 1.85f stroke — fixes overly thick GlasmioChevrons 2.9f). */
    val ChevronLeft: ImageVector by lazy {
        sfStrokeIcon("SfChevronLeft", 1.85f) {
            moveTo(15.0f, 4.5f); lineTo(7.5f, 12.0f); lineTo(15.0f, 19.5f)
        }
    }
    val ChevronRight: ImageVector by lazy {
        sfStrokeIcon("SfChevronRight", 1.85f) {
            moveTo(9.0f, 4.5f); lineTo(16.5f, 12.0f); lineTo(9.0f, 19.5f)
        }
    }
    val ChevronDown: ImageVector by lazy {
        sfStrokeIcon("SfChevronDown", 1.85f) {
            moveTo(6.0f, 9.0f); lineTo(12.0f, 15.0f); lineTo(18.0f, 9.0f)
        }
    }
    val ChevronUp: ImageVector by lazy {
        sfStrokeIcon("SfChevronUp", 1.85f) {
            moveTo(6.0f, 14.8f); lineTo(12.0f, 8.8f); lineTo(18.0f, 14.8f)
        }
    }

    /** Clean Apple SF outline `video` (fixes heavy solid Material blob). */
    val VideoOutline: ImageVector by lazy {
        sfStrokeIcon("VideoOutline", 1.65f) {
            moveTo(5.2f, 6.8f); lineTo(13.6f, 6.8f)
            quadTo(15.6f, 6.8f, 15.6f, 8.8f); lineTo(15.6f, 15.2f)
            quadTo(15.6f, 17.2f, 13.6f, 17.2f); lineTo(5.2f, 17.2f)
            quadTo(3.2f, 17.2f, 3.2f, 15.2f); lineTo(3.2f, 8.8f)
            quadTo(3.2f, 6.8f, 5.2f, 6.8f); close()
            moveTo(15.6f, 10.4f); lineTo(20.1f, 7.8f)
            quadTo(21.0f, 7.3f, 21.0f, 8.3f); lineTo(21.0f, 15.7f)
            quadTo(21.0f, 16.7f, 20.1f, 16.2f); lineTo(15.6f, 13.6f)
        }
    }

    /** Clean Apple SF outline `camera.viewfinder` for 截屏. */
    val ViewfinderOutline: ImageVector by lazy {
        sfStrokeIcon("ViewfinderOutline", 1.65f) {
            // 4 corner brackets
            moveTo(4.0f, 8.6f); lineTo(4.0f, 6.0f)
            quadTo(4.0f, 4.0f, 6.0f, 4.0f); lineTo(8.6f, 4.0f)
            moveTo(15.4f, 4.0f); lineTo(18.0f, 4.0f)
            quadTo(20.0f, 4.0f, 20.0f, 6.0f); lineTo(20.0f, 8.6f)
            moveTo(20.0f, 15.4f); lineTo(20.0f, 18.0f)
            quadTo(20.0f, 20.0f, 18.0f, 20.0f); lineTo(15.4f, 20.0f)
            moveTo(8.6f, 20.0f); lineTo(6.0f, 20.0f)
            quadTo(4.0f, 20.0f, 4.0f, 18.0f); lineTo(4.0f, 15.4f)
            // Inner camera reticle
            moveTo(12.0f, 9.2f)
            arcTo(2.8f, 2.8f, 0f, false, true, 12.0f, 14.8f)
            arcTo(2.8f, 2.8f, 0f, false, true, 12.0f, 9.2f)
            close()
        }
    }

    /** Clean Apple SF outline `heart`. */
    val HeartOutline: ImageVector by lazy {
        sfStrokeIcon("HeartOutline", 1.65f) {
            moveTo(12.0f, 19.6f)
            curveTo(11.6f, 19.6f, 3.6f, 14.5f, 3.6f, 9.2f)
            curveTo(3.6f, 6.4f, 5.7f, 4.4f, 8.3f, 4.4f)
            curveTo(9.9f, 4.4f, 11.3f, 5.2f, 12.0f, 6.5f)
            curveTo(12.7f, 5.2f, 14.1f, 4.4f, 15.7f, 4.4f)
            curveTo(18.3f, 4.4f, 20.4f, 6.4f, 20.4f, 9.2f)
            curveTo(20.4f, 14.5f, 12.4f, 19.6f, 12.0f, 19.6f)
            close()
        }
    }

    /** Clean Apple SF outline `person.crop.square`. */
    val PortraitOutline: ImageVector by lazy {
        sfStrokeIcon("PortraitOutline", 1.65f) {
            moveTo(6.2f, 3.8f); lineTo(17.8f, 3.8f)
            quadTo(20.2f, 3.8f, 20.2f, 6.2f); lineTo(20.2f, 17.8f)
            quadTo(20.2f, 20.2f, 17.8f, 20.2f); lineTo(6.2f, 20.2f)
            quadTo(3.8f, 20.2f, 3.8f, 17.8f); lineTo(3.8f, 6.2f)
            quadTo(3.8f, 3.8f, 6.2f, 3.8f); close()
            // Head
            moveTo(12.0f, 7.6f)
            arcTo(2.7f, 2.7f, 0f, false, true, 12.0f, 13.0f)
            arcTo(2.7f, 2.7f, 0f, false, true, 12.0f, 7.6f)
            close()
            // Shoulders arc
            moveTo(6.5f, 19.6f)
            curveTo(7.3f, 16.5f, 9.4f, 15.1f, 12.0f, 15.1f)
            curveTo(14.6f, 15.1f, 16.7f, 16.5f, 17.5f, 19.6f)
        }
    }

    /** Clean Apple SF outline `pano` (curved panoramic frame — fixes heavy solid blob). */
    val PanoOutline: ImageVector by lazy {
        sfStrokeIcon("PanoOutline", 1.65f) {
            moveTo(3.2f, 6.8f)
            quadTo(12.0f, 9.6f, 20.8f, 6.8f)
            lineTo(20.8f, 17.2f)
            quadTo(12.0f, 14.4f, 3.2f, 17.2f)
            close()
        }
    }

    /** Clean Apple SF outline `photo.badge.plus` (fixes heavy solid blob). */
    val PhotoBadgePlusOutline: ImageVector by lazy {
        sfStrokeIcon("PhotoBadgePlusOutline", 1.65f) {
            // Frame (open bottom-right for plus badge)
            moveTo(12.6f, 19.2f); lineTo(5.6f, 19.2f)
            quadTo(3.6f, 19.2f, 3.6f, 17.2f); lineTo(3.6f, 7.2f)
            quadTo(3.6f, 5.2f, 5.6f, 5.2f); lineTo(16.8f, 5.2f)
            quadTo(18.8f, 5.2f, 18.8f, 7.2f); lineTo(18.8f, 12.4f)
            // Mountain line inside
            moveTo(3.9f, 16.2f); lineTo(8.3f, 11.9f); lineTo(11.6f, 15.1f); lineTo(14.1f, 12.9f)
            // Sun
            moveTo(7.9f, 8.2f)
            arcTo(1.2f, 1.2f, 0f, false, true, 7.9f, 10.6f)
            arcTo(1.2f, 1.2f, 0f, false, true, 7.9f, 8.2f)
            close()
            // Plus badge bottom-right
            moveTo(18.3f, 14.4f); lineTo(18.3f, 20.6f)
            moveTo(15.2f, 17.5f); lineTo(21.4f, 17.5f)
        }
    }

    /** Clean Apple SF outline `eye.slash` (fixes heavy solid blob). */
    val EyeSlashOutline: ImageVector by lazy {
        sfStrokeIcon("EyeSlashOutline", 1.65f) {
            // Eye contour
            moveTo(3.0f, 12.0f)
            curveTo(5.3f, 7.9f, 8.4f, 6.2f, 12.0f, 6.2f)
            curveTo(15.6f, 6.2f, 18.7f, 7.9f, 21.0f, 12.0f)
            curveTo(18.7f, 16.1f, 15.6f, 17.8f, 12.0f, 17.8f)
            curveTo(8.4f, 17.8f, 5.3f, 16.1f, 3.0f, 12.0f)
            close()
            // Inner pupil
            moveTo(12.0f, 9.6f)
            arcTo(2.4f, 2.4f, 0f, false, true, 12.0f, 14.4f)
            arcTo(2.4f, 2.4f, 0f, false, true, 12.0f, 9.6f)
            close()
            // Diagonal slash
            moveTo(4.0f, 4.0f); lineTo(20.0f, 20.0f)
        }
    }

    /** Clean Apple SF outline `eye`. */
    val EyeOutline: ImageVector by lazy {
        sfStrokeIcon("EyeOutline", 1.65f) {
            moveTo(3.0f, 12.0f)
            curveTo(5.3f, 7.9f, 8.4f, 6.2f, 12.0f, 6.2f)
            curveTo(15.6f, 6.2f, 18.7f, 7.9f, 21.0f, 12.0f)
            curveTo(18.7f, 16.1f, 15.6f, 17.8f, 12.0f, 17.8f)
            curveTo(8.4f, 17.8f, 5.3f, 16.1f, 3.0f, 12.0f)
            close()
            moveTo(12.0f, 9.4f)
            arcTo(2.6f, 2.6f, 0f, false, true, 12.0f, 14.6f)
            arcTo(2.6f, 2.6f, 0f, false, true, 12.0f, 9.4f)
            close()
        }
    }

    /** Clean Apple SF outline `sparkles` (fixes heavy solid Material stars). */
    val SparklesOutline: ImageVector by lazy {
        sfStrokeIcon("SparklesOutline", 1.55f) {
            // Main 4-point star
            moveTo(10.0f, 4.2f)
            curveTo(10.3f, 8.5f, 11.7f, 9.9f, 16.0f, 10.2f)
            curveTo(11.7f, 10.5f, 10.3f, 11.9f, 10.0f, 16.2f)
            curveTo(9.7f, 11.9f, 8.3f, 10.5f, 4.0f, 10.2f)
            curveTo(8.3f, 9.9f, 9.7f, 8.5f, 10.0f, 4.2f)
            close()
            // Upper-right small sparkle
            moveTo(17.8f, 13.6f)
            curveTo(18.0f, 15.6f, 18.7f, 16.3f, 20.6f, 16.5f)
            curveTo(18.7f, 16.7f, 18.0f, 17.4f, 17.8f, 19.4f)
            curveTo(17.6f, 17.4f, 16.9f, 16.7f, 15.0f, 16.5f)
            curveTo(16.9f, 16.3f, 17.6f, 15.6f, 17.8f, 13.6f)
            close()
        }
    }

    /** Clean Apple SF outline `folder` (fixes heavy solid blob). */
    val FolderOutline: ImageVector by lazy {
        sfStrokeIcon("FolderOutline", 1.65f) {
            moveTo(3.4f, 7.6f)
            quadTo(3.4f, 5.4f, 5.6f, 5.4f); lineTo(9.0f, 5.4f)
            quadTo(10.0f, 5.4f, 10.7f, 6.2f); lineTo(11.6f, 7.2f)
            quadTo(12.2f, 7.8f, 13.2f, 7.8f); lineTo(18.4f, 7.8f)
            quadTo(20.6f, 7.8f, 20.6f, 10.0f); lineTo(20.6f, 17.2f)
            quadTo(20.6f, 19.4f, 18.4f, 19.4f); lineTo(5.6f, 19.4f)
            quadTo(3.4f, 19.4f, 3.4f, 17.2f); close()
        }
    }

    /** Clean Apple SF outline `folder.badge.plus` (fixes heavy solid blob). */
    val FolderBadgePlusOutline: ImageVector by lazy {
        sfStrokeIcon("FolderBadgePlusOutline", 1.65f) {
            moveTo(13.0f, 19.4f); lineTo(5.6f, 19.4f)
            quadTo(3.4f, 19.4f, 3.4f, 17.2f); lineTo(3.4f, 7.6f)
            quadTo(3.4f, 5.4f, 5.6f, 5.4f); lineTo(9.0f, 5.4f)
            quadTo(10.0f, 5.4f, 10.7f, 6.2f); lineTo(11.6f, 7.2f)
            quadTo(12.2f, 7.8f, 13.2f, 7.8f); lineTo(18.4f, 7.8f)
            quadTo(20.6f, 7.8f, 20.6f, 10.0f); lineTo(20.6f, 12.6f)
            moveTo(18.2f, 14.4f); lineTo(18.2f, 20.4f)
            moveTo(15.2f, 17.4f); lineTo(21.2f, 17.4f)
        }
    }

    /** Clean Apple SF outline `iphone`. */
    val IphoneOutline: ImageVector by lazy {
        sfStrokeIcon("IphoneOutline", 1.65f) {
            moveTo(8.0f, 3.2f); lineTo(16.0f, 3.2f)
            quadTo(17.6f, 3.2f, 17.6f, 4.8f); lineTo(17.6f, 19.2f)
            quadTo(17.6f, 20.8f, 16.0f, 20.8f); lineTo(8.0f, 20.8f)
            quadTo(6.4f, 20.8f, 6.4f, 19.2f); lineTo(6.4f, 4.8f)
            quadTo(6.4f, 3.2f, 8.0f, 3.2f); close()
            moveTo(10.3f, 18.0f); lineTo(13.7f, 18.0f)
        }
    }

    /** Clean Apple SF cloud outline (`icloud`) for small monochrome slots (uniform 1.65f stroke). */
    val AppleCloudOutline: ImageVector by lazy {
        sfStrokeIcon("AppleCloudOutline", 1.65f) {
            moveTo(6.8f, 18.2f)
            lineTo(17.4f, 18.2f)
            curveTo(19.9f, 18.2f, 21.5f, 16.4f, 21.5f, 14.2f)
            curveTo(21.5f, 12.2f, 20.1f, 10.6f, 18.2f, 10.3f)
            curveTo(18.0f, 7.2f, 15.5f, 5.2f, 12.4f, 5.2f)
            curveTo(9.8f, 5.2f, 7.6f, 6.9f, 6.9f, 9.3f)
            curveTo(6.3f, 9.1f, 5.6f, 9.1f, 5.0f, 9.3f)
            curveTo(3.4f, 9.9f, 2.4f, 11.4f, 2.4f, 13.3f)
            curveTo(2.4f, 16.1f, 4.2f, 18.2f, 6.8f, 18.2f)
            close()
        }
    }

    /** Clean Apple SF `icloud.and.arrow.up` for monochrome slots (uniform 1.65f stroke). */
    val AppleCloudUpload: ImageVector by lazy {
        sfStrokeIcon("AppleCloudUpload", 1.65f) {
            moveTo(6.6f, 16.6f)
            lineTo(8.3f, 16.6f)
            moveTo(15.7f, 16.6f)
            lineTo(17.6f, 16.6f)
            curveTo(20.0f, 16.6f, 21.5f, 14.9f, 21.5f, 12.9f)
            curveTo(21.5f, 11.0f, 20.2f, 9.5f, 18.4f, 9.2f)
            curveTo(18.2f, 6.3f, 15.7f, 4.5f, 12.6f, 4.5f)
            curveTo(10.0f, 4.5f, 7.8f, 6.1f, 7.1f, 8.4f)
            curveTo(6.5f, 8.2f, 5.8f, 8.2f, 5.2f, 8.4f)
            curveTo(3.5f, 8.9f, 2.5f, 10.4f, 2.5f, 12.2f)
            curveTo(2.5f, 14.7f, 4.2f, 16.6f, 6.6f, 16.6f)
            moveTo(12.0f, 20.0f); lineTo(12.0f, 11.8f)
            moveTo(9.2f, 14.5f); lineTo(12.0f, 11.8f); lineTo(14.8f, 14.5f)
        }
    }

    /** Clean Apple SF `rectangle.grid.1x2` for single-column list/grid options (uniform 1.6f stroke). */
    val RectangleGrid1x2: ImageVector by lazy {
        sfStrokeIcon("RectangleGrid1x2", 1.6f) {
            moveTo(5.0f, 4.2f); lineTo(19.0f, 4.2f)
            quadTo(20.5f, 4.2f, 20.5f, 5.7f); lineTo(20.5f, 9.0f)
            quadTo(20.5f, 10.5f, 19.0f, 10.5f); lineTo(5.0f, 10.5f)
            quadTo(3.5f, 10.5f, 3.5f, 9.0f); lineTo(3.5f, 5.7f)
            quadTo(3.5f, 4.2f, 5.0f, 4.2f); close()
            moveTo(5.0f, 13.5f); lineTo(19.0f, 13.5f)
            quadTo(20.5f, 13.5f, 20.5f, 15.0f); lineTo(20.5f, 18.3f)
            quadTo(20.5f, 19.8f, 19.0f, 19.8f); lineTo(5.0f, 19.8f)
            quadTo(3.5f, 19.8f, 3.5f, 18.3f); lineTo(3.5f, 15.0f)
            quadTo(3.5f, 13.5f, 5.0f, 13.5f); close()
        }
    }

    /** Clean Apple SF `square.grid.3x3` (better breathing room, uniform 1.45f stroke). */
    val SquareGrid3x3: ImageVector by lazy {
        ImageVector.Builder("SquareGrid3x3", 24.dp, 24.dp, 24f, 24f).apply {
            val coords = listOf(3.4f, 9.9f, 16.4f)
            for (y in coords) {
                for (x in coords) {
                    path(
                        stroke = SolidColor(Color.Black),
                        strokeLineWidth = 1.45f,
                        strokeLineJoin = StrokeJoin.Round,
                    ) {
                        val s = 4.2f
                        val r = 0.85f
                        moveTo(x + r, y); lineTo(x + s - r, y)
                        quadTo(x + s, y, x + s, y + r); lineTo(x + s, y + s - r)
                        quadTo(x + s, y + s, x + s - r, y + s); lineTo(x + r, y + s)
                        quadTo(x, y + s, x, y + s - r); lineTo(x, y + r)
                        quadTo(x, y, x + r, y); close()
                    }
                }
            }
        }.build()
    }

    /** Clean Apple SF outline `arrow.up.arrow.down` for 重新排序. */
    val ArrowsUpDown: ImageVector by lazy {
        sfStrokeIcon("ArrowsUpDown", 1.65f) {
            moveTo(8.0f, 19.5f); lineTo(8.0f, 4.8f)
            moveTo(4.8f, 8.0f); lineTo(8.0f, 4.8f); lineTo(11.2f, 8.0f)
            moveTo(16.0f, 4.5f); lineTo(16.0f, 19.2f)
            moveTo(12.8f, 16.0f); lineTo(16.0f, 19.2f); lineTo(19.2f, 16.0f)
        }
    }

    /** Clean Apple SF `plus` matching toolbar & menu weight. */
    val SfPlus: ImageVector by lazy {
        sfStrokeIcon("SfPlus", 1.85f) {
            moveTo(12.0f, 4.5f); lineTo(12.0f, 19.5f)
            moveTo(4.5f, 12.0f); lineTo(19.5f, 12.0f)
        }
    }

    /** Clean SF `gobackward.10` / `goforward.10` / `speaker` / `gauge` icons for the Notes-parity video player. */
    val GoBackward10: ImageVector by lazy {
        sfStrokeIcon("GoBackward10", 1.75f) {
            // Counter-clockwise arc arrow
            moveTo(12.0f, 5.2f)
            arcTo(7.4f, 7.4f, 0f, true, true, 5.1f, 10.1f)
            moveTo(12.0f, 5.2f); lineTo(9.0f, 2.8f)
            moveTo(12.0f, 5.2f); lineTo(9.2f, 7.9f)
            // Compact "10" strokes inside
            moveTo(9.6f, 10.8f); lineTo(9.6f, 15.2f)
            moveTo(13.6f, 10.8f)
            curveTo(12.4f, 10.8f, 11.9f, 11.8f, 11.9f, 13.0f)
            curveTo(11.9f, 14.2f, 12.4f, 15.2f, 13.6f, 15.2f)
            curveTo(14.8f, 15.2f, 15.3f, 14.2f, 15.3f, 13.0f)
            curveTo(15.3f, 11.8f, 14.8f, 10.8f, 13.6f, 10.8f)
            close()
        }
    }
    val GoForward10: ImageVector by lazy {
        sfStrokeIcon("GoForward10", 1.75f) {
            moveTo(12.0f, 5.2f)
            arcTo(7.4f, 7.4f, 0f, true, false, 18.9f, 10.1f)
            moveTo(12.0f, 5.2f); lineTo(15.0f, 2.8f)
            moveTo(12.0f, 5.2f); lineTo(14.8f, 7.9f)
            moveTo(9.6f, 10.8f); lineTo(9.6f, 15.2f)
            moveTo(13.6f, 10.8f)
            curveTo(12.4f, 10.8f, 11.9f, 11.8f, 11.9f, 13.0f)
            curveTo(11.9f, 14.2f, 12.4f, 15.2f, 13.6f, 15.2f)
            curveTo(14.8f, 15.2f, 15.3f, 14.2f, 15.3f, 13.0f)
            curveTo(15.3f, 11.8f, 14.8f, 10.8f, 13.6f, 10.8f)
            close()
        }
    }
    val SpeakerWaves: ImageVector by lazy {
        sfStrokeIcon("SpeakerWaves", 1.7f) {
            moveTo(4.0f, 9.6f); lineTo(7.6f, 9.6f); lineTo(11.8f, 6.0f)
            lineTo(11.8f, 18.0f); lineTo(7.6f, 14.4f); lineTo(4.0f, 14.4f); close()
            moveTo(15.0f, 9.4f)
            curveTo(16.2f, 10.8f, 16.2f, 13.2f, 15.0f, 14.6f)
            moveTo(17.9f, 7.0f)
            curveTo(20.1f, 9.6f, 20.1f, 14.4f, 17.9f, 17.0f)
        }
    }
    val SpeakerMuted: ImageVector by lazy {
        sfStrokeIcon("SpeakerMuted", 1.7f) {
            moveTo(4.0f, 9.6f); lineTo(7.6f, 9.6f); lineTo(11.8f, 6.0f)
            lineTo(11.8f, 18.0f); lineTo(7.6f, 14.4f); lineTo(4.0f, 14.4f); close()
            moveTo(15.2f, 9.5f); lineTo(20.0f, 14.5f)
            moveTo(20.0f, 9.5f); lineTo(15.2f, 14.5f)
        }
    }
    val SpeedGauge: ImageVector by lazy {
        sfStrokeIcon("SpeedGauge", 1.7f) {
            moveTo(5.6f, 17.8f)
            arcTo(8.2f, 8.2f, 0f, true, true, 18.4f, 17.8f)
            moveTo(12.0f, 13.8f); lineTo(15.9f, 9.3f)
            moveTo(10.8f, 13.8f)
            arcTo(1.2f, 1.2f, 0f, false, true, 13.2f, 13.8f)
            arcTo(1.2f, 1.2f, 0f, false, true, 10.8f, 13.8f)
            close()
        }
    }

    /** Crisp SF `checkmark` matching iOS context menus (lighter 1.9f weight). */
    val SfCheckmark: ImageVector by lazy {
        sfStrokeIcon("SfCheckmark", 1.9f) {
            moveTo(5.0f, 12.6f)
            lineTo(9.8f, 17.5f)
            lineTo(19.0f, 6.8f)
        }
    }
}

/**
 * Complete SF Symbol -> iOS-style vector resolver for Photos so no icon ever falls back
 * to a generic box or mismatched glyph.
 */
object PhotosIconResolver : GlasmioIconResolver {
    override fun resolve(systemName: String): ImageVector? = when (systemName) {
        // Navigation & Tabs (exact iOS 27.2 Photos simulator parity)
        "photo.on.rectangle", "photo.on.rectangle.angled" -> PhotosVectorIcons.AppleLibraryTab
        "rectangle.stack.fill", "photo.stack" -> PhotosVectorIcons.AppleCollectionsTab
        "rectangle.stack" -> PhotosVectorIcons.CollectionsOutline
        "magnifyingglass" -> PhotosVectorIcons.SearchLens
        "chevron.left", "chevron.backward" -> PhotosVectorIcons.ChevronLeft
        "chevron.right", "chevron.forward" -> PhotosVectorIcons.ChevronRight
        "chevron.down" -> PhotosVectorIcons.ChevronDown
        "chevron.up" -> PhotosVectorIcons.ChevronUp
        "chevron.up.chevron.down" -> Icons.Rounded.UnfoldMore
        "xmark", "xmark.circle.fill" -> Icons.Rounded.Close

        // Toolbar & Actions
        "line.3.horizontal" -> PhotosVectorIcons.ThreeBarsEqual
        "line.3.horizontal.decrease" -> PhotosVectorIcons.FilterLines
        "ellipsis" -> PhotosVectorIcons.Ellipsis
        "square.and.arrow.up" -> PhotosVectorIcons.ShareBox
        "plus" -> PhotosVectorIcons.SfPlus
        "arrow.up.arrow.down" -> PhotosVectorIcons.ArrowsUpDown
        "rectangle.compress.vertical" -> PhotosVectorIcons.CollapseAll
        "rectangle.expand.vertical" -> PhotosVectorIcons.ExpandAll
        "trash", "trash.fill" -> PhotosVectorIcons.TrashThreeLines
        "arrow.triangle.2.circlepath", "arrow.clockwise" -> Icons.Rounded.Refresh
        "square.grid.3x3" -> PhotosVectorIcons.SquareGrid3x3
        "square.grid.2x2" -> PhotosVectorIcons.SquareGrid2x2
        "rectangle.grid.1x2" -> PhotosVectorIcons.RectangleGrid1x2
        "aspectratio" -> Icons.Rounded.AspectRatio
        "play.fill" -> Icons.Rounded.PlayArrow
        "pause.fill" -> Icons.Rounded.Pause
        "play.rectangle" -> Icons.Rounded.Slideshow
        "gobackward.10" -> PhotosVectorIcons.GoBackward10
        "goforward.10" -> PhotosVectorIcons.GoForward10
        "speaker.wave.2.fill" -> PhotosVectorIcons.SpeakerWaves
        "speaker.slash.fill" -> PhotosVectorIcons.SpeakerMuted
        "gauge.with.dots.needle.67percent" -> PhotosVectorIcons.SpeedGauge
        "doc.on.doc" -> Icons.Rounded.ContentCopy
        "plus.square.on.square" -> Icons.Rounded.FileCopy
        "calendar.badge.clock", "calendar" -> Icons.Rounded.EditCalendar
        "mappin.and.ellipse", "location" -> Icons.Rounded.LocationOn

        // Selection & Status
        "checkmark" -> PhotosVectorIcons.SfCheckmark
        "checkmark.circle.fill" -> Icons.Rounded.CheckCircle
        "circle" -> Icons.Rounded.RadioButtonUnchecked
        "heart" -> PhotosVectorIcons.HeartOutline
        "heart.fill" -> Icons.Rounded.Favorite
        "eye" -> PhotosVectorIcons.EyeOutline
        "eye.slash" -> PhotosVectorIcons.EyeSlashOutline
        "lock.fill", "lock" -> Icons.Rounded.Lock
        "lock.shield" -> Icons.Rounded.Security
        "info.circle" -> PhotosVectorIcons.InfoCircleOutline
        "info.circle.fill" -> PhotosVectorIcons.InfoCircleFilled
        "exclamationmark.triangle" -> Icons.Rounded.Warning
        "sparkles" -> PhotosVectorIcons.SparklesOutline

        // Cloud, Local, Media Types, Theme (unified SF Regular Outline weight)
        "icloud" -> PhotosVectorIcons.AppleCloudOutline
        "icloud.fill" -> Icons.Rounded.CloudDone
        "icloud.and.arrow.up" -> PhotosVectorIcons.AppleCloudUpload
        "iphone" -> PhotosVectorIcons.IphoneOutline
        "photo.badge.plus" -> PhotosVectorIcons.PhotoBadgePlusOutline
        "photo" -> Icons.Rounded.Image
        "video" -> PhotosVectorIcons.VideoOutline
        "camera" -> Icons.Rounded.CameraAlt
        "camera.viewfinder" -> PhotosVectorIcons.ViewfinderOutline
        "livephoto", "livephoto.play" -> PhotosVectorIcons.LivePhoto
        "livephoto.loop" -> PhotosVectorIcons.LivePhotoLoop
        "livephoto.bounce" -> PhotosVectorIcons.LivePhotoBounce
        "livephoto.longexposure" -> PhotosVectorIcons.LivePhotoLongExposure
        "livephoto.slash" -> PhotosVectorIcons.LivePhotoSlash
        "person.crop.square" -> PhotosVectorIcons.PortraitOutline
        "person.crop.circle" -> Icons.Rounded.AccountCircle
        "pano" -> PhotosVectorIcons.PanoOutline
        "clock" -> Icons.Rounded.Schedule
        "folder.badge.plus" -> PhotosVectorIcons.FolderBadgePlusOutline
        "folder" -> PhotosVectorIcons.FolderOutline
        "gearshape", "gear" -> Icons.Rounded.Settings
        "sun.max" -> Icons.Rounded.LightMode
        "moon" -> Icons.Rounded.DarkMode
        "circle.lefthalf.filled" -> Icons.Rounded.Contrast

        else -> null
    }
}
