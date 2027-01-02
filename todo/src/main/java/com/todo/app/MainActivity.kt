package com.todo.app

import androidx.compose.material.icons.rounded.OpenInFull

import androidx.compose.material.icons.rounded.VisibilityOff

import androidx.compose.material.icons.rounded.PushPin

import android.Manifest
import android.content.Context
import androidx.compose.runtime.toMutableStateList
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.animation.animateBounds
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import androidx.compose.ui.input.nestedscroll.nestedScroll
import io.github.neoruaa.glasmio.icons.*
import io.github.neoruaa.glasmio.scaffold.*
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavDisplay
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavHeaderMotion
import androidx.navigation3.runtime.NavEntry
import io.github.neoruaa.glasmio.ui.*
import io.github.neoruaa.glasmio.glass.drawPixelHeaderFade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Material has no "unpin" glyph: the rounded push pin with a slash across it, like SF's pin.slash. */
private val PinSlashIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    val base = Icons.Rounded.PushPin
    androidx.compose.ui.graphics.vector.ImageVector.Builder("PinSlash", 24.dp, 24.dp, 24f, 24f).apply {
        base.root.forEach { node ->
            if (node is androidx.compose.ui.graphics.vector.VectorPath) {
                addPath(node.pathData, fill = node.fill, fillAlpha = node.fillAlpha, pathFillType = node.pathFillType)
            }
        }
        addPath(
            androidx.compose.ui.graphics.vector.PathData { moveTo(3.2f, 3.2f); lineTo(20.8f, 20.8f) },
            stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
            strokeLineWidth = 2.2f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
    }.build()
}

/** Resize handle: a rounded corner bracket echoing the card's own bottom-right corner. */
private val ResizeCornerIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("ResizeCorner", 24.dp, 24.dp, 24f, 24f).addPath(
        androidx.compose.ui.graphics.vector.PathData {
            moveTo(18f, 5.5f); lineTo(18f, 11f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 11f, y1 = 18f)
            lineTo(5.5f, 18f)
        },
        stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 2.8f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    ).build()
}

/** SF "view.3d": isometric wireframe cube inside four rounded viewfinder corners. */
private val View3dIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    val stroke = androidx.compose.ui.graphics.SolidColor(Color.Black)
    val round = androidx.compose.ui.graphics.StrokeCap.Round
    val join = androidx.compose.ui.graphics.StrokeJoin.Round
    androidx.compose.ui.graphics.vector.ImageVector.Builder("View3d", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            androidx.compose.ui.graphics.vector.PathData {
                moveTo(3.5f, 7f); lineTo(3.5f, 4.7f); arcTo(1.2f, 1.2f, 0f, false, true, 4.7f, 3.5f); lineTo(7f, 3.5f)
                moveTo(17f, 3.5f); lineTo(19.3f, 3.5f); arcTo(1.2f, 1.2f, 0f, false, true, 20.5f, 4.7f); lineTo(20.5f, 7f)
                moveTo(20.5f, 17f); lineTo(20.5f, 19.3f); arcTo(1.2f, 1.2f, 0f, false, true, 19.3f, 20.5f); lineTo(17f, 20.5f)
                moveTo(7f, 20.5f); lineTo(4.7f, 20.5f); arcTo(1.2f, 1.2f, 0f, false, true, 3.5f, 19.3f); lineTo(3.5f, 17f)
            },
            stroke = stroke, strokeLineWidth = 2.35f, strokeLineCap = round, strokeLineJoin = join,
        )
        .addPath(
            androidx.compose.ui.graphics.vector.PathData {
                moveTo(12f, 5.8f); lineTo(17.37f, 8.9f); lineTo(17.37f, 15.1f); lineTo(12f, 18.2f); lineTo(6.63f, 15.1f); lineTo(6.63f, 8.9f); close()
                moveTo(6.63f, 8.9f); lineTo(12f, 12f); lineTo(17.37f, 8.9f)
                moveTo(12f, 12f); lineTo(12f, 18.2f)
            },
            stroke = stroke, strokeLineWidth = 2.35f, strokeLineCap = round, strokeLineJoin = join,
        )
        .build()
}

/** SF "view.2d": flat square card inside four rounded viewfinder corners. */
private val View2dIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    val stroke = androidx.compose.ui.graphics.SolidColor(Color.Black)
    val round = androidx.compose.ui.graphics.StrokeCap.Round
    val join = androidx.compose.ui.graphics.StrokeJoin.Round
    androidx.compose.ui.graphics.vector.ImageVector.Builder("View2d", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            androidx.compose.ui.graphics.vector.PathData {
                moveTo(3.5f, 7f); lineTo(3.5f, 4.7f); arcTo(1.2f, 1.2f, 0f, false, true, 4.7f, 3.5f); lineTo(7f, 3.5f)
                moveTo(17f, 3.5f); lineTo(19.3f, 3.5f); arcTo(1.2f, 1.2f, 0f, false, true, 20.5f, 4.7f); lineTo(20.5f, 7f)
                moveTo(20.5f, 17f); lineTo(20.5f, 19.3f); arcTo(1.2f, 1.2f, 0f, false, true, 19.3f, 20.5f); lineTo(17f, 20.5f)
                moveTo(7f, 20.5f); lineTo(4.7f, 20.5f); arcTo(1.2f, 1.2f, 0f, false, true, 3.5f, 19.3f); lineTo(3.5f, 17f)
            },
            stroke = stroke, strokeLineWidth = 2.35f, strokeLineCap = round, strokeLineJoin = join,
        )
        .addPath(
            androidx.compose.ui.graphics.vector.PathData {
                moveTo(8.8f, 7.2f); lineTo(15.2f, 7.2f)
                arcTo(1.6f, 1.6f, 0f, false, true, 16.8f, 8.8f)
                lineTo(16.8f, 15.2f)
                arcTo(1.6f, 1.6f, 0f, false, true, 15.2f, 16.8f)
                lineTo(8.8f, 16.8f)
                arcTo(1.6f, 1.6f, 0f, false, true, 7.2f, 15.2f)
                lineTo(7.2f, 8.8f)
                arcTo(1.6f, 1.6f, 0f, false, true, 8.8f, 7.2f)
                close()
            },
            stroke = stroke, strokeLineWidth = 2.35f, strokeLineCap = round, strokeLineJoin = join,
        )
        .build()
}

private fun sfStrokeIcon(
    name: String,
    strokeWidth: Float = 2.45f,
    autoMirror: Boolean = false,
    builder: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
): androidx.compose.ui.graphics.vector.ImageVector =
    androidx.compose.ui.graphics.vector.ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = autoMirror)
        .addPath(
            androidx.compose.ui.graphics.vector.PathData(builder),
            stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
        .build()

/** Bold iOS-weight rounded SF "trash" outline. */
private val BoldTrashIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    sfStrokeIcon("BoldTrash", 2.35f) {
        moveTo(4.2f, 6.4f); lineTo(19.8f, 6.4f)
        moveTo(8.8f, 6.4f); lineTo(9.4f, 4.1f); curveTo(9.55f, 3.6f, 9.95f, 3.3f, 10.5f, 3.3f)
        lineTo(13.5f, 3.3f); curveTo(14.05f, 3.3f, 14.45f, 3.6f, 14.6f, 4.1f); lineTo(15.2f, 6.4f)
        moveTo(6.3f, 6.4f); lineTo(7.2f, 18.7f); curveTo(7.32f, 19.85f, 8.2f, 20.6f, 9.35f, 20.6f)
        lineTo(14.65f, 20.6f); curveTo(15.8f, 20.6f, 16.68f, 19.85f, 16.8f, 18.7f); lineTo(17.7f, 6.4f)
        moveTo(10.1f, 10.2f); lineTo(10.4f, 17.0f)
        moveTo(13.9f, 10.2f); lineTo(13.6f, 17.0f)
    }
}

/** Bold iOS-weight rounded SF "book.closed". */
private val BookClosedIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    sfStrokeIcon("BookClosed", 2.3f) {
        moveTo(6.2f, 18.2f); lineTo(6.2f, 5.4f)
        curveTo(6.2f, 4.2f, 7.1f, 3.3f, 8.3f, 3.3f)
        lineTo(16.9f, 3.3f); curveTo(17.8f, 3.3f, 18.5f, 4.0f, 18.5f, 4.9f)
        lineTo(18.5f, 16.6f); lineTo(8.3f, 16.6f)
        curveTo(7.1f, 16.6f, 6.2f, 17.4f, 6.2f, 18.6f)
        curveTo(6.2f, 19.8f, 7.1f, 20.6f, 8.3f, 20.6f)
        lineTo(18.5f, 20.6f); lineTo(18.5f, 16.6f)
        moveTo(9.8f, 3.3f); lineTo(9.8f, 16.6f)
    }
}

/** Bold iOS-weight rounded "arrow.uturn.backward". */
private val UndoUturnIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    sfStrokeIcon("UndoUturn", 2.45f) {
        moveTo(8.6f, 5.0f); lineTo(4.4f, 9.1f); lineTo(8.6f, 13.2f)
        moveTo(4.8f, 9.1f); lineTo(14.0f, 9.1f)
        curveTo(17.1f, 9.1f, 19.4f, 11.4f, 19.4f, 14.3f)
        curveTo(19.4f, 17.2f, 17.1f, 19.4f, 14.0f, 19.4f)
        lineTo(10.6f, 19.4f)
    }
}

/** Bold iOS-weight rounded "arrow.uturn.forward". */
private val RedoUturnIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    sfStrokeIcon("RedoUturn", 2.45f) {
        moveTo(15.4f, 5.0f); lineTo(19.6f, 9.1f); lineTo(15.4f, 13.2f)
        moveTo(19.2f, 9.1f); lineTo(10.0f, 9.1f)
        curveTo(6.9f, 9.1f, 4.6f, 11.4f, 4.6f, 14.3f)
        curveTo(4.6f, 17.2f, 6.9f, 19.4f, 10.0f, 19.4f)
        lineTo(13.4f, 19.4f)
    }
}

/** Bold iOS-weight rounded "plus" & "minus". */
private val BoldPlusIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    sfStrokeIcon("BoldPlus", 2.7f) { moveTo(12f, 4.8f); lineTo(12f, 19.2f); moveTo(4.8f, 12f); lineTo(19.2f, 12f) }
}
private val BoldMinusIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    sfStrokeIcon("BoldMinus", 2.7f) { moveTo(4.8f, 12f); lineTo(19.2f, 12f) }
}

/** Bold iOS-weight rounded "square.3.layers.3d". */
private val Layers3dIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    sfStrokeIcon("Layers3d", 2.25f) {
        moveTo(12f, 3.6f); lineTo(20.2f, 7.9f); lineTo(12f, 12.2f); lineTo(3.8f, 7.9f); close()
        moveTo(4.3f, 12.1f); lineTo(12f, 16.1f); lineTo(19.7f, 12.1f)
        moveTo(4.3f, 16.1f); lineTo(12f, 20.1f); lineTo(19.7f, 16.1f)
    }
}

/** Bold iOS-weight "arrow.counterclockwise" & "arrow.clockwise". */
private val BoldRotateLeftIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    sfStrokeIcon("BoldRotateLeft", 2.35f) {
        moveTo(4.8f, 5.2f); lineTo(4.8f, 9.6f); lineTo(9.2f, 9.6f)
        moveTo(5.3f, 9.2f)
        curveTo(6.7f, 6.1f, 9.8f, 4.2f, 13.2f, 4.7f)
        curveTo(17.1f, 5.3f, 19.8f, 8.8f, 19.3f, 12.7f)
        curveTo(18.8f, 16.6f, 15.3f, 19.4f, 11.4f, 19.0f)
        curveTo(8.3f, 18.7f, 5.9f, 16.6f, 5.1f, 13.7f)
    }
}
private val BoldRotateRightIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    sfStrokeIcon("BoldRotateRight", 2.35f) {
        moveTo(19.2f, 5.2f); lineTo(19.2f, 9.6f); lineTo(14.8f, 9.6f)
        moveTo(18.7f, 9.2f)
        curveTo(17.3f, 6.1f, 14.2f, 4.2f, 10.8f, 4.7f)
        curveTo(6.9f, 5.3f, 4.2f, 8.8f, 4.7f, 12.7f)
        curveTo(5.2f, 16.6f, 8.7f, 19.4f, 12.6f, 19.0f)
        curveTo(15.7f, 18.7f, 18.1f, 16.6f, 18.9f, 13.7f)
    }
}

/** SF "square.split.1x2": a rounded square split into a top and a bottom half (detach from list). */
private val SquareSplitIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("SquareSplit1x2", 24.dp, 24.dp, 24f, 24f).addPath(
        androidx.compose.ui.graphics.vector.PathData {
            moveTo(7.5f, 3.5f); lineTo(16.5f, 3.5f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 20.5f, y1 = 7.5f)
            lineTo(20.5f, 16.5f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 16.5f, y1 = 20.5f)
            lineTo(7.5f, 20.5f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 3.5f, y1 = 16.5f)
            lineTo(3.5f, 7.5f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 7.5f, y1 = 3.5f)
            close()
            moveTo(3.5f, 12f); lineTo(20.5f, 12f)
        },
        stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    ).build()
}

/** SF "rectangle.stack": a rounded rectangle with two shorter layers stacked above it (merge into list). */
private val RectangleStackIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("RectangleStack", 24.dp, 24.dp, 24f, 24f).addPath(
        androidx.compose.ui.graphics.vector.PathData {
            moveTo(6f, 9.5f); lineTo(18f, 9.5f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 20.5f, y1 = 12f)
            lineTo(20.5f, 18f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 18f, y1 = 20.5f)
            lineTo(6f, 20.5f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 3.5f, y1 = 18f)
            lineTo(3.5f, 12f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 6f, y1 = 9.5f)
            close()
            moveTo(5.5f, 6.5f); lineTo(18.5f, 6.5f)
            moveTo(7.5f, 3.5f); lineTo(16.5f, 3.5f)
        },
        stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    ).build()
}

/** Default list icon: a check on the first row, dots on the others, each followed by a bar. */
private val ChecklistBulletIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    val black = androidx.compose.ui.graphics.SolidColor(Color.Black)
    val round = androidx.compose.ui.graphics.StrokeCap.Round
    androidx.compose.ui.graphics.vector.ImageVector.Builder("ChecklistBullet", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            androidx.compose.ui.graphics.vector.PathData {
                moveTo(2.6f, 6.2f); lineTo(4.6f, 8.2f); lineTo(8.6f, 3.8f)
                moveTo(11.8f, 6.2f); lineTo(21.2f, 6.2f)
                moveTo(11.8f, 12.4f); lineTo(21.2f, 12.4f)
                moveTo(11.8f, 18.6f); lineTo(21.2f, 18.6f)
            },
            stroke = black,
            strokeLineWidth = 2.6f,
            strokeLineCap = round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
        .addPath(
            androidx.compose.ui.graphics.vector.PathData {
                for (cy in floatArrayOf(12.4f, 18.6f)) {
                    moveTo(3.6f, cy)
                    arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 7.6f, y1 = cy)
                    arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 3.6f, y1 = cy)
                    close()
                }
            },
            fill = black,
        )
        .build()
}

private val TodoIconResolver = GlasmioIconResolver { systemName ->
    val dayOfMonth = systemName.removeSuffix(".calendar").takeIf { it != systemName }?.toIntOrNull()
    when {
        dayOfMonth != null && dayOfMonth in 1..31 -> dayCalendarIcon(dayOfMonth)
        systemName == "resize.corner" -> ResizeCornerIcon
        systemName.startsWith("pin.slash") -> PinSlashIcon
        systemName == "pin" || systemName.startsWith("pin.") -> Icons.Rounded.PushPin
        systemName == "square.split.1x2" -> SquareSplitIcon
        systemName == "rectangle.stack" -> RectangleStackIcon
        systemName.startsWith("eye.slash") -> Icons.Rounded.VisibilityOff
        systemName == "arrow.up.left.and.arrow.down.right" -> Icons.Rounded.OpenInFull
        systemName.endsWith(".calendar") -> Icons.Rounded.CalendarToday
        systemName == "calendar" -> Icons.Rounded.DateRange
        systemName == "tray.fill" -> Icons.Default.Inbox
        systemName == "flag.fill" -> Icons.Default.Flag
        systemName == "flag" -> Icons.Rounded.OutlinedFlag
        systemName == "flag.slash" || systemName == "flag.slash.fill" -> Icons.Rounded.OutlinedFlag
        systemName == "alarm.fill" -> Icons.Default.Alarm
        systemName == "face.smiling" -> Icons.Rounded.SentimentSatisfied
        systemName == "list.bullet" -> ChecklistBulletIcon
        systemName == "bookmark.fill" -> Icons.Rounded.Bookmark
        systemName == "key.fill" -> Icons.Rounded.Key
        systemName == "gift.fill" -> Icons.Rounded.CardGiftcard
        systemName == "birthday.cake.fill" -> Icons.Rounded.Cake
        systemName == "graduationcap.fill" -> Icons.Rounded.School
        systemName == "backpack.fill" -> Icons.Rounded.Backpack
        systemName == "pencil.and.ruler.fill" -> Icons.Rounded.DesignServices
        systemName == "doc.fill" || systemName == "doc" || systemName == "doc.text" -> Icons.Rounded.Description
        systemName.startsWith("trash") -> BoldTrashIcon
        systemName == "plus" -> BoldPlusIcon
        systemName == "minus" -> BoldMinusIcon
        systemName.startsWith("arrow.uturn.backward") -> UndoUturnIcon
        systemName.startsWith("arrow.uturn.forward") -> RedoUturnIcon
        systemName.startsWith("arrow.counterclockwise") -> BoldRotateLeftIcon
        systemName.startsWith("arrow.clockwise") -> BoldRotateRightIcon
        systemName == "square.3.layers.3d" -> Layers3dIcon
        systemName == "square.3.layers.3d.top.filled" || systemName == "square.2.layers.3d.top.filled" -> Icons.Rounded.FlipToFront
        systemName == "square.3.layers.3d.bottom.filled" || systemName == "square.2.layers.3d.bottom.filled" -> Icons.Rounded.FlipToBack
        systemName == "photo.artframe" -> Icons.Rounded.FilterFrames
        systemName == "photo.on.rectangle" || systemName == "photo.on.rectangle.angled" -> Icons.Rounded.PhotoLibrary
        systemName == "camera.filters" -> Icons.Rounded.AutoFixHigh
        systemName == "plus.magnifyingglass" -> Icons.Rounded.ZoomIn
        systemName == "minus.magnifyingglass" -> Icons.Rounded.ZoomOut
        systemName == "textformat" -> Icons.Rounded.Title
        systemName == "text.alignleft" -> Icons.AutoMirrored.Rounded.FormatAlignLeft
        systemName == "text.aligncenter" -> Icons.Rounded.FormatAlignCenter
        systemName == "text.alignright" -> Icons.AutoMirrored.Rounded.FormatAlignRight
        systemName == "magazine" -> Icons.Rounded.AutoStories
        systemName == "book.closed" -> BookClosedIcon
        systemName == "view.3d" || systemName == "cube" -> View3dIcon
        systemName == "view.2d" -> View2dIcon
        systemName == "doc.richtext" -> Icons.Rounded.Description
        systemName == "film" -> Icons.Rounded.Movie
        systemName == "rectangle.and.pencil.and.ellipsis" -> Icons.Rounded.EditNote
        // Backup & Restore rows (iOS: externaldrive / doc.badge.plus).
        systemName == "doc.badge.plus" -> Icons.AutoMirrored.Rounded.NoteAdd
        systemName.startsWith("externaldrive") -> Icons.Rounded.Storage
        systemName == "book.fill" -> Icons.Rounded.MenuBook
        systemName == "wallet.pass.fill" -> Icons.Rounded.Wallet
        systemName == "creditcard.fill" -> Icons.Rounded.CreditCard
        systemName == "banknote.fill" -> Icons.Rounded.Payments
        systemName == "dumbbell.fill" -> Icons.Rounded.FitnessCenter
        systemName == "figure.run" -> Icons.Rounded.DirectionsRun
        systemName.startsWith("hourglass") -> Icons.Rounded.HourglassBottom
        systemName == "fork.knife" -> Icons.Rounded.Restaurant
        systemName == "wineglass.fill" -> Icons.Rounded.WineBar
        systemName == "pills.fill" -> Icons.Rounded.Medication
        systemName == "stethoscope" -> Icons.Rounded.MedicalServices
        systemName == "chair.lounge.fill" -> Icons.Rounded.Chair
        systemName == "house.fill" -> Icons.Rounded.Home
        systemName == "building.2.fill" -> Icons.Rounded.Apartment
        systemName == "building.columns.fill" -> Icons.Rounded.AccountBalance
        systemName == "tent.fill" -> Icons.Rounded.Festival
        systemName == "tv.fill" -> Icons.Rounded.Tv
        systemName == "music.note" -> Icons.Rounded.MusicNote
        systemName == "tv.and.mediabox" -> Icons.Rounded.Monitor
        systemName == "gamecontroller.fill" -> Icons.Rounded.SportsEsports
        systemName == "headphones" -> Icons.Rounded.Headphones
        systemName == "leaf.fill" -> Icons.Rounded.Eco
        systemName == "cart.fill" || systemName == "cart" -> Icons.Rounded.ShoppingCart
        systemName == "bag.fill" || systemName == "bag" -> GroceryBagIcon
        systemName == "carrot.fill" -> GroceryBagIcon
        systemName == SMART_LIST_ICON -> SmartSlidersIcon
        systemName == "figure.stand" -> Icons.Rounded.AccessibilityNew
        systemName == "figure.2" -> Icons.Rounded.Group
        systemName == "figure.2.and.child.holdinghands" -> Icons.Rounded.FamilyRestroom
        systemName == "chevron.forward" -> io.github.neoruaa.glasmio.icons.GlasmioChevrons.Forward
        systemName == "chevron.backward" -> io.github.neoruaa.glasmio.icons.GlasmioChevrons.Backward
        systemName == "chevron.right" -> io.github.neoruaa.glasmio.icons.GlasmioChevrons.Right
        systemName == "chevron.left" -> io.github.neoruaa.glasmio.icons.GlasmioChevrons.Left
        systemName == "chevron.down" -> io.github.neoruaa.glasmio.icons.GlasmioChevrons.Down
        systemName == "chevron.up" -> io.github.neoruaa.glasmio.icons.GlasmioChevrons.Up
        else -> MaterialGlasmioIconResolver.resolve(systemName)
    }
}

class MainActivity : ComponentActivity() {
    // The locale-wrapped base context can retain its original resource configuration.
    // Use the configuration delivered by Android for live system theme changes.
    private var systemUiMode by mutableStateOf<Int?>(null)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(AppLanguageStore.wrapContext(newBase))
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        systemUiMode = newConfig.uiMode
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) DesktopWidgetNavigation.accept(intent)
        // Theme.Todo.Main supplies transparent bars before Android 15.
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        setContent {
            val rootView = androidx.compose.ui.platform.LocalView.current
            val rawConfig = LocalConfiguration.current
            val effectiveConfig = remember(rawConfig, systemUiMode) {
                android.content.res.Configuration(rawConfig).apply {
                    systemUiMode?.let { uiMode = it }
                }
            }
            val hideStatusBarInLandscape =
                !isInMultiWindowMode &&
                    rawConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE &&
                    rawConfig.screenHeightDp < 480
            LaunchedEffect(hideStatusBarInLandscape) {
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, rootView)
                controller.systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (hideStatusBarInLandscape) {
                    controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                } else {
                    controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                }
            }
            var appLanguage by remember { mutableStateOf(AppLanguageStore.load(this)) }
            val targetLocale = remember(appLanguage) {
                AppLanguageStore.resolveLocale(appLanguage).also { java.util.Locale.setDefault(it) }
            }
            val localizedConfiguration = remember(effectiveConfig, targetLocale) {
                android.content.res.Configuration(effectiveConfig).apply {
                    setLocale(targetLocale)
                    setLocales(android.os.LocaleList(targetLocale))
                }
            }
            // Refresh the localized resources after a system theme change without
            // recreating the activity and discarding the active editing state.
            val localizedContext = remember(this, targetLocale, localizedConfiguration) {
                AppLanguageStore.createLocalizedContext(this, targetLocale, localizedConfiguration)
            }
            val languageController = remember(appLanguage) {
                AppLanguageController(
                    current = appLanguage,
                    setLanguage = { selected ->
                        if (selected != appLanguage) {
                            AppLanguageStore.save(this@MainActivity, selected)
                            java.util.Locale.setDefault(AppLanguageStore.resolveLocale(selected))
                            appLanguage = selected
                        }
                    },
                )
            }
            var appThemeMode by remember { mutableStateOf(AppThemeStore.load(this)) }
            val systemDark = (effectiveConfig.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val darkSystemBars = AppAppearance.isDark(systemDark, appThemeMode)
            val lightStatusBarIcons = !darkSystemBars
            LaunchedEffect(lightStatusBarIcons, darkSystemBars, rootView) {
                androidx.core.view.WindowCompat.getInsetsController(window, rootView).apply {
                    isAppearanceLightStatusBars = lightStatusBarIcons
                    isAppearanceLightNavigationBars = !darkSystemBars
                }
            }
            val themeController = remember(appThemeMode) {
                AppThemeController(
                    current = appThemeMode,
                    setThemeMode = { selected ->
                        if (selected != appThemeMode) {
                            AppThemeStore.save(this@MainActivity, selected)
                            appThemeMode = selected
                        }
                    },
                )
            }
            val skinController = rememberAppSkinController()
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalResources provides localizedContext.resources,
                LocalAppLanguageController provides languageController,
                LocalAppThemeController provides themeController,
                LocalAppSkin provides skinController,
            ) {
                GlasmioIconProvider(resolver = TodoIconResolver) {
                    val hideAccessGate = true
                    var unlocked by remember { mutableStateOf(hideAccessGate || AccessGate.isUnlocked(this@MainActivity)) }
                    var showingICloudOnboarding by remember { mutableStateOf(ICloudOnboardingPrefs.shouldShow(this@MainActivity)) }
                    if (!unlocked) {
                        LoggedOutRoot(onUnlocked = {
                            unlocked = true
                        })
                    } else if (showingICloudOnboarding) {
                        ICloudRemindersOnboardingScreen(onFinish = {
                            showingICloudOnboarding = false
                        })
                    } else {
                        val notificationPermissionLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.RequestPermission(),
                        ) { _ -> }
                        LaunchedEffect(Unit) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                val prefs = this@MainActivity.applicationContext.getSharedPreferences(
                                    "notification_permission_prefs",
                                    Context.MODE_PRIVATE,
                                )
                                if (!prefs.getBoolean("notification_permission_requested_on_launch", false)) {
                                    prefs.edit().putBoolean("notification_permission_requested_on_launch", true).apply()
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        }
                        Box(Modifier.fillMaxSize()) {
                            TodoApp()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        DesktopWidgetNavigation.accept(intent)
    }
}

private class InitialTodoData(context: Context) {
    init {
        TodoBackgroundSaver.awaitIdle()
        HomeLayoutDefaults.ensure(context)
    }

    val lists = UserListStore.load(context).toMutableStateList()
    val recentlyDeleted = RecentlyDeletedStore.load(context).toMutableStateList()
    val templates = ListTemplateStore.load(context).toMutableStateList()
}

@Composable
fun TodoApp() {
    val themeMode = LocalAppThemeController.current.current
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
    val skinController = LocalAppSkin.current
    GlasmioTheme(isDark = isDark, colorScheme = io.github.neoruaa.glasmio.core.glasmioColorScheme(isDark, accent = Color(0xFFD07252)), appearance = io.github.neoruaa.glasmio.core.GlassAppearance(liquidGlassEnabled = skinController.current == AppSkin.Liquid)) {
        val context = LocalContext.current
        val loaded by androidx.compose.runtime.produceState<InitialTodoData?>(null) {
            value = withContext(Dispatchers.IO) { InitialTodoData(context) }
        }
        val initialData = loaded
        if (initialData == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator()
            }
            return@GlasmioTheme
        }
        val baseCards = rememberSmartListCards()
        val smartListPrefs = remember {
            mutableStateListOf<SmartListPreference>().apply {
                addAll(UserListStore.loadSmartListPreferences(context))
            }
        }
        val userLists = initialData.lists
        DisposableEffect(userLists) {
            DesktopReminderToggle.activeLists = userLists
            ICloudRemindersController.initialize(context)
            ICloudRemindersController.bindLists(
                provider = { userLists.toList() },
                updater = { merged ->
                    userLists.clear()
                    userLists.addAll(merged)
                },
            )
            ICloudRemindersController.bindRecentlyDeleted(
                provider = { initialData.recentlyDeleted.toList() },
                updater = { merged ->
                    initialData.recentlyDeleted.clear()
                    initialData.recentlyDeleted.addAll(merged)
                    RecentlyDeletedStore.save(context, initialData.recentlyDeleted)
                },
            )
            ICloudRemindersController.startPendingInitialSync(context)
            onDispose {
                if (DesktopReminderToggle.activeLists === userLists) {
                    DesktopReminderToggle.activeLists = null
                    ICloudRemindersController.unbindLists()
                }
            }
        }
        // Auto-sync iCloud Reminders on launch, on returning to foreground, and at adaptive intervals after each completed poll.
        val iCloudLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        DisposableEffect(iCloudLifecycleOwner, context) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    AppUpdateController.resumeInstallIfPermitted(context)
                    NotesPromoInstaller.resumeInstallIfPermitted(context)
                    ReminderDelivery.onResume(context.applicationContext)
                    if (ICloudRemindersController.account != null && ICloudRemindersController.enabled) {
                        ICloudRemindersController.syncNow(context, silent = true)
                    }
                }
            }
            iCloudLifecycleOwner.lifecycle.addObserver(observer)
            onDispose { iCloudLifecycleOwner.lifecycle.removeObserver(observer) }
        }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(4_000L)
            AppUpdateController.checkForUpdates(context, manual = false)
        }
        LaunchedEffect(ICloudRemindersController.account, ICloudRemindersController.enabled) {
            if (ICloudRemindersController.account != null && ICloudRemindersController.enabled) {
                while (true) {
                    ICloudRemindersController.syncNow(context, silent = true)
                    // Wait until the current poll actually finishes before starting the cooldown delay!
                    while (ICloudRemindersController.isSyncBusy()) {
                        kotlinx.coroutines.delay(500L)
                    }
                    val intervalMs = when {
                        ICloudRemindersController.listCount > 50 -> 30_000L
                        ICloudRemindersController.listCount > 15 -> 10_000L
                        else -> 5_000L
                    }
                    kotlinx.coroutines.delay(intervalMs)
                }
            }
        }
        var reminderOpenedFromNotification by remember { mutableStateOf(false) }
        var notificationSubtask by remember { mutableStateOf<Triple<String, String, String>?>(null) }
        val coroutineScope = rememberCoroutineScope()

        val pinnedListIds = remember {
            mutableStateListOf<String>().apply { addAll(UserListStore.loadPinnedListIds(context)) }
        }
        DisposableEffect(pinnedListIds) {
            ICloudRemindersController.bindPinnedLists(
                provider = { pinnedListIds.toList() },
                updater = { merged ->
                    val mergedSet = merged.toSet()
                    pinnedListIds.clear()
                    pinnedListIds.addAll(merged)
                    smartListPrefs.removeAll { pref ->
                        pref.id.startsWith("pinned:") && pref.id.removePrefix("pinned:") !in mergedSet
                    }
                    UserListStore.savePinnedListIdsNow(context, pinnedListIds)
                    UserListStore.saveSmartListPreferencesNow(context, smartListPrefs)
                },
            )
            ICloudRemindersController.bindSmartListPrefs(
                provider = { smartListPrefs.toList() },
                updater = { merged ->
                    smartListPrefs.clear()
                    smartListPrefs.addAll(merged)
                    val mergedPinned = merged
                        .filter { it.isVisible && it.id.startsWith("pinned:") }
                        .map { it.id.removePrefix("pinned:") }
                        .distinct()
                    if (mergedPinned != pinnedListIds.toList()) {
                        pinnedListIds.clear()
                        pinnedListIds.addAll(mergedPinned)
                        UserListStore.savePinnedListIdsNow(context, pinnedListIds)
                    }
                    UserListStore.saveSmartListPreferencesNow(context, smartListPrefs)
                },
            )
            onDispose {
                ICloudRemindersController.unbindPinnedLists()
                ICloudRemindersController.unbindSmartListPrefs()
            }
        }
        val hiddenSmartIds = remember {
            mutableStateListOf<String>().apply { addAll(HomeCardSizeStore.loadHidden(context)) }
        }
        val homeAdjust = remember { HomeAdjustState() }
        var showDiscardAdjust by remember { mutableStateOf(false) }
        // Counting scans every reminder; derive it so unrelated root recompositions
        // (drags, menus, scroll-driven state) do not redo the work each frame.
        val countsDay = java.time.LocalDate.now()
        val derivedCards = remember(baseCards, countsDay) {
            derivedStateOf {
                val snapshot = userLists.toList()
                val cards = baseCards.map { card ->
                    card.copy(
                        count = computeSmartListCount(card.id, snapshot, countsDay),
                    )
                }
                val pinnedCards = snapshot.filter { it.id in pinnedListIds && !it.isGroup }.map { list ->
                    SmartListData(
                        id = "pinned:${list.id}",
                        iconResId = R.drawable.ic_smart_all,
                        iconSystemName = list.resolvedIcon(),
                        name = list.name,
                        count = if (list.listType == UserListType.SmartList) {
                            computeCustomSmartListCount(list, snapshot, countsDay)
                        } else {
                            list.count
                        },
                        gradientColors = smartCardGradientForColor(list.color),
                        accentColor = list.color,
                    )
                }
                cards + pinnedCards
            }
        }
        val allCards = derivedCards.value
        val cards = allCards.filterNot { it.id.startsWith("pinned:") }
        // Hidden smart lists stay off the grid even if a synced preference still marks them visible.
        val visibleCards = smartListPrefs.filter { it.isVisible && it.id !in hiddenSmartIds }
            .mapNotNull { pref -> allCards.firstOrNull { it.id == pref.id } }
        // While adjusting, the grid and My Lists show the draft.
        val homeGridCards = if (homeAdjust.active) homeAdjust.order.mapNotNull { id -> allCards.firstOrNull { it.id == id } } else visibleCards
        val homeHiddenIds = if (homeAdjust.active) homeAdjust.hidden.toList() else hiddenSmartIds.toList()
        fun beginHomeAdjust() {
            homeAdjust.begin(visibleCards.map { it.id }, hiddenSmartIds.toList())
        }
        fun commitHomeAdjust() {
            val order = homeAdjust.order.toList()
            val nextPinned = order
                .filter { it.startsWith("pinned:") }
                .map { it.removePrefix("pinned:") }
                .filter { it in pinnedListIds }
            if (nextPinned != pinnedListIds.toList()) {
                pinnedListIds.clear()
                pinnedListIds.addAll(nextPinned)
                UserListStore.savePinnedListIds(context, pinnedListIds)
            }
            val rest = smartListPrefs.filter { it.id !in order && !it.id.startsWith("pinned:") }.map { it.copy(isVisible = false) }
            val next = order.map { SmartListPreference(it, true) } + rest
            smartListPrefs.clear(); smartListPrefs.addAll(next)
            UserListStore.saveSmartListPreferences(context, smartListPrefs)
            hiddenSmartIds.clear(); hiddenSmartIds.addAll(homeAdjust.hidden)
            HomeCardSizeStore.saveHidden(context, hiddenSmartIds)
            homeAdjust.end()
        }
        fun cancelHomeAdjust() {
            if (homeAdjust.dirty) showDiscardAdjust = true else homeAdjust.end()
        }
        val latestVisibleCards by rememberUpdatedState(homeGridCards)
        val latestAllCards by rememberUpdatedState(allCards)
        var detailMenuRoute by remember { mutableStateOf<String?>(null) }
        val detailMenuAnchor = rememberGlasmioMenuAnchorState()
        var templateMenuRoute by remember { mutableStateOf<String?>(null) }
        val templateMenuAnchor = rememberGlasmioMenuAnchorState()
        var backupBusy by remember { mutableStateOf(false) }
        var editingTemplate by remember { mutableStateOf<ListTemplate?>(null) }
        var pendingDeleteTemplate by remember { mutableStateOf<ListTemplate?>(null) }
        val addRequests = remember { mutableStateMapOf<String, Int>() }
        val searchRequests = remember { mutableStateMapOf<String, Int>() }
        val reminderSelection = remember { ReminderSelection() }
        val recentlyDeleted = initialData.recentlyDeleted
        var dataRevision by remember { mutableIntStateOf(0) }
        fun moveRemindersToRecentlyDeleted(items: List<Pair<String?, ListReminder>>) {
            if (items.isEmpty()) return
            val now = System.currentTimeMillis()
            val incoming = items.map { (listId, rem) ->
                ReminderAlarmScheduler.cancelReminder(context, rem.id)
                rem.subtasks.forEach { ReminderAlarmScheduler.cancelReminder(context, it.id) }
                DeletedReminder(reminder = rem, deletedAt = now, originalListId = listId)
            }
            val incomingIds = incoming.map { it.reminder.id }.toHashSet()
            val kept = recentlyDeleted.filterNot { it.reminder.id in incomingIds }
            recentlyDeleted.clear()
            recentlyDeleted.addAll(incoming.distinctBy { it.reminder.id } + kept)
            RecentlyDeletedStore.save(context, recentlyDeleted)
        }
        fun recoverDeletedRemindersToList(ids: Set<String>, targetListId: String?) {
            if (ids.isEmpty()) return
            if (ICloudRemindersController.purgeProgress != null) {
                android.widget.Toast.makeText(context, R.string.icloud_purge_busy, android.widget.Toast.LENGTH_SHORT).show()
                return
            }
            if (targetListId == null) {
                // "Recover All" must not send local items to iCloud just because the
                // trash also contains cloud records. Only an explicit move may do that.
                val (cloud, local) = ids.partition { it.startsWith(ICLOUD_ID_PREFIX) }
                if (cloud.isNotEmpty() && local.isNotEmpty()) {
                    recoverDeletedRemindersToList(local.toSet(), null)
                    recoverDeletedRemindersToList(cloud.toSet(), null)
                    return
                }
            }
            val targets = RecentlyDeletedStore.recoveryTargets(userLists, ids)
            val resolvedTargetId = targetListId ?: RecentlyDeletedStore.defaultRecoveryListId(targets)
            if (targets.none { it.id == resolvedTargetId }) {
                android.widget.Toast.makeText(context, R.string.recovery_no_destination, android.widget.Toast.LENGTH_SHORT).show()
                return
            }
            val targetIdx = userLists.indexOfFirst { it.id == resolvedTargetId }
            if (targetIdx < 0) return
            val target = userLists[targetIdx]
            val toRecover = recentlyDeleted.filter { it.reminder.id in ids }.map { it.reminder.copy(sectionId = null) }
            if (toRecover.isEmpty()) return
            val existingIds = target.reminders.map { it.id }.toHashSet()
            val combined = target.reminders + toRecover.distinctBy { it.id }.filter { it.id !in existingIds }
            userLists[targetIdx] = target.copy(reminders = combined, count = combined.count { !it.completed })
            val recoveredIds = toRecover.map { it.id }.toSet()
            val allICloud = recoveredIds.all { it.startsWith(ICLOUD_ID_PREFIX) }
            if (allICloud) {
                ICloudRemindersController.runWithoutSyncTrigger { UserListStore.save(context, userLists) }
            } else {
                UserListStore.save(context, userLists)
            }
            toRecover.forEach { RecentlyDeletedStore.rescheduleIfActive(context, it, target.id) }
            recentlyDeleted.removeAll { it.reminder.id in ids }
            RecentlyDeletedStore.save(context, recentlyDeleted)
            ICloudRemindersController.recoverFromRecentlyDeleted(context, recoveredIds, target.id)
        }
        fun permanentlyDeleteRecentlyDeleted(ids: Set<String>?) {
            val requested = recentlyDeleted.mapNotNullTo(mutableSetOf()) {
                it.reminder.id.takeIf { id -> ids == null || id in ids }
            }
            ICloudRemindersController.purgeFromRecentlyDeleted(context, requested)
        }
        fun reorderRecentlyDeletedByIds(orderedIds: List<String>) {
            val byId = recentlyDeleted.associateBy { it.reminder.id }
            val reordered = orderedIds.mapNotNull { byId[it] }
            val orderedSet = orderedIds.toHashSet()
            val remaining = recentlyDeleted.filter { it.reminder.id !in orderedSet }
            recentlyDeleted.clear()
            recentlyDeleted.addAll(reordered + remaining)
            RecentlyDeletedStore.save(context, recentlyDeleted)
        }
        var recentlyDeletedMoveTargetIds by remember { mutableStateOf<Set<String>?>(null) }
        val templates = initialData.templates
        fun changeList(item: UserList) {
            val index = userLists.indexOfFirst { it.id == item.id }
            if (index >= 0) {
                userLists[index] = item
                UserListStore.save(context, userLists)
                PocketBaseShareApi.pushListUpdateAsync(context, item)
            }
        }
        fun applyListEdits(edited: List<UserList>) {
            val before = userLists.toList()
            val after = mergeListEdits(before, edited)
            val changed = after.indices.filter { before[it] != after[it] }
            if (changed.isEmpty()) return
            for (i in changed) userLists[i] = after[i]
            UserListStore.save(context, after)
            for (i in changed) PocketBaseShareApi.pushListUpdateAsync(context, after[i])
        }

        fun moveToList(sources: Set<String>, ids: Set<String>, targetId: String) {
            val before = userLists.toList()
            val after = moveReminders(before, sources, ids, targetId)
            if (after === before) return
            applyListEdits(after)
            after.first { it.id == targetId }.reminders.filter { it.id in ids }.forEach {
                ReminderAlarmScheduler.scheduleReminder(context, it, targetId)
            }
        }
        var pendingDeleteList by remember { mutableStateOf<UserList?>(null) }
        val legalLibraries by produceState<List<LegalLibrary>>(emptyList(), context) {
            value = LegalRepository.loadLibraries(context).getOrDefault(emptyList())
        }
        val widthClass = glasmioWindowWidthClass()
        val isTabletAdaptive = widthClass != GlasmioWindowWidthClass.Compact
        var sidebarHomeModeEnabled by remember { mutableStateOf(UserListStore.loadSidebarHomeModeEnabled(context)) }
        var sidebarHomeRoute by remember { mutableStateOf(UserListStore.loadSidebarHomeRoute(context)) }
        val isSidebarHomeActive = isTabletAdaptive || sidebarHomeModeEnabled
        val resolvedSidebarHomeRoute = remember(sidebarHomeRoute, userLists.toList()) {
            when {
                sidebarHomeRoute.startsWith("user-list:") -> {
                    val id = sidebarHomeRoute.removePrefix("user-list:")
                    if (userLists.any { !it.isGroup && it.id == id }) sidebarHomeRoute else "detail:today"
                }
                sidebarHomeRoute.startsWith("group:") -> {
                    val id = sidebarHomeRoute.removePrefix("group:")
                    if (userLists.any { it.isGroup && it.id == id }) sidebarHomeRoute else "detail:today"
                }
                else -> sidebarHomeRoute
            }
        }
        val adaptiveNavigation = rememberGlasmioAdaptiveNavigationState(
            initiallyExpanded = if (isTabletAdaptive) UserListStore.loadSidebarExpanded(context) else false,
        )
        LaunchedEffect(adaptiveNavigation.sidebarExpanded, isTabletAdaptive) {
            if (isTabletAdaptive) {
                UserListStore.saveSidebarExpanded(context, adaptiveNavigation.sidebarExpanded)
            }
        }
        LaunchedEffect(isTabletAdaptive) {
            if (isTabletAdaptive) {
                adaptiveNavigation.sidebarExpanded = UserListStore.loadSidebarExpanded(context)
            } else if (sidebarHomeModeEnabled) {
                adaptiveNavigation.sidebarExpanded = false
            }
        }
        // Tablet sidebar width dragged on the split edge; 0 = automatic (UIKit-style 280–400 dp).
        var userSidebarWidthDp by remember { mutableStateOf(UserListStore.loadSidebarWidthDp(context)) }
        LaunchedEffect(userSidebarWidthDp) {
            kotlinx.coroutines.delay(300)
            UserListStore.saveSidebarWidthDp(context, userSidebarWidthDp)
        }
        val density = LocalDensity.current
        val foldSidebarWidth by produceState(initialValue = androidx.compose.ui.unit.Dp.Unspecified, context, density) {
            val activity = context as? android.app.Activity ?: return@produceState
            androidx.window.layout.WindowInfoTracker.getOrCreate(activity)
                .windowLayoutInfo(activity)
                .collect { layoutInfo ->
                    val verticalHinge = layoutInfo.displayFeatures
                        .filterIsInstance<androidx.window.layout.FoldingFeature>()
                        .firstOrNull {
                            it.orientation == androidx.window.layout.FoldingFeature.Orientation.VERTICAL &&
                                it.state == androidx.window.layout.FoldingFeature.State.HALF_OPENED
                        }
                    value = if (verticalHinge != null && verticalHinge.bounds.left > 0) {
                        with(density) { verticalHinge.bounds.left.toDp() }
                            .coerceIn(
                                GlasmioAdaptiveNavigationDefaults.SidebarMinWidth,
                                GlasmioAdaptiveNavigationDefaults.SidebarMaxWidth,
                            )
                    } else {
                        androidx.compose.ui.unit.Dp.Unspecified
                    }
                }
        }
        val backStack = rememberSaveable(
            saver = androidx.compose.runtime.saveable.listSaver(
                save = { it.toList() },
                restore = { restored ->
                    mutableStateListOf<String>().apply {
                        addAll(restored.ifEmpty { listOf("home") })
                    }
                },
            ),
        ) { mutableStateListOf(if (isSidebarHomeActive) resolvedSidebarHomeRoute else "home") }
        // The visible list can receive a permanent CloudKit ID while its screen is open.
        val currentListIds by remember(userLists) { derivedStateOf { userLists.mapTo(hashSetOf()) { it.id } } }
        fun currentListId(id: String): String = if (id in currentListIds) id else context.uploadedId(id)
        LaunchedEffect(currentListIds, backStack.lastOrNull(), sidebarHomeRoute) {
            for (index in backStack.indices) {
                val route = backStack[index]
                val next = resolveListRoute(route, currentListIds, context::uploadedId)
                if (route != next) backStack[index] = next
            }
            val home = resolveListRoute(sidebarHomeRoute, currentListIds, context::uploadedId)
            if (home != sidebarHomeRoute) {
                sidebarHomeRoute = home
                UserListStore.saveSidebarHomeRoute(context, home)
            }
        }
        LaunchedEffect(isSidebarHomeActive, resolvedSidebarHomeRoute) {
            if (isSidebarHomeActive) {
                if (backStack.firstOrNull() == "home") {
                    backStack[0] = resolvedSidebarHomeRoute
                }
            } else {
                if (backStack.firstOrNull() != "home") {
                    // The sidebar root was put there by sidebar mode, not opened by the user, so it turns back into
                    // "home" (pushing "home" under it would leave a rotated phone or tablet sitting on Today).
                    if (backStack.first() == resolvedSidebarHomeRoute) {
                        backStack[0] = "home"
                    } else {
                        backStack.add(0, "home")
                    }
                }
            }
        }
        val undoStack = remember { mutableStateListOf<Pair<List<UserList>, List<DeletedReminder>>>() }
        val redoStack = remember { mutableStateListOf<Pair<List<UserList>, List<DeletedReminder>>>() }
        var isApplyingUndoRedo by remember { mutableStateOf(false) }
        var lastCommittedSnapshot by remember { mutableStateOf(userLists.toList() to recentlyDeleted.toList()) }
        LaunchedEffect(Unit) {
            snapshotFlow { userLists.toList() to recentlyDeleted.toList() }.collect { next ->
                if (next != lastCommittedSnapshot) {
                    if (!isApplyingUndoRedo) {
                        undoStack.add(lastCommittedSnapshot)
                        if (undoStack.size > 40) undoStack.removeAt(0)
                        redoStack.clear()
                    }
                    lastCommittedSnapshot = next
                }
            }
        }
        fun performUndo() {
            if (undoStack.isEmpty()) return
            val target = undoStack.removeAt(undoStack.lastIndex)
            redoStack.add(userLists.toList() to recentlyDeleted.toList())
            isApplyingUndoRedo = true
            userLists.clear()
            userLists.addAll(target.first)
            recentlyDeleted.clear()
            recentlyDeleted.addAll(target.second)
            lastCommittedSnapshot = target
            UserListStore.save(context, userLists)
            RecentlyDeletedStore.save(context, recentlyDeleted)
            isApplyingUndoRedo = false
        }
        fun performRedo() {
            if (redoStack.isEmpty()) return
            val target = redoStack.removeAt(redoStack.lastIndex)
            undoStack.add(userLists.toList() to recentlyDeleted.toList())
            isApplyingUndoRedo = true
            userLists.clear()
            userLists.addAll(target.first)
            recentlyDeleted.clear()
            recentlyDeleted.addAll(target.second)
            lastCommittedSnapshot = target
            UserListStore.save(context, userLists)
            RecentlyDeletedStore.save(context, recentlyDeleted)
            isApplyingUndoRedo = false
        }
        val motion = remember { GlasmioNavHeaderMotion(backStack.last()) }
        fun routeShowsReminderAdd(route: String): Boolean {
            if (route == "home" || route.startsWith("tag:")) return true
            if (route.startsWith("user-list:")) {
                val listId = route.removePrefix("user-list:")
                return userLists.firstOrNull { it.id == listId }?.listType != UserListType.SmartList
            }
            return false
        }
        fun isTopLevelRoute(route: String?): Boolean {
            if (route == null) return false
            return if (isSidebarHomeActive) {
                route == resolvedSidebarHomeRoute ||
                    route.startsWith("detail:") ||
                    route.startsWith("user-list:") ||
                    route.startsWith("group:") ||
                    route.startsWith("tag:")
            } else {
                route == "home"
            }
        }
        val shortcutCoveringFab by remember {
            derivedStateOf {
                val frame = motion.frame.value
                // Pop 时不要遮挡 FAB：返回的目的一定是支持加号的一级界面，
                // 应该让加号跟随页面返回动画一起进入，而不是等导航 Idle 后才开始。
                frame.phase != GlasmioNavigationPhase.Idle &&
                    frame.operation != GlasmioNavigationOperation.Pop &&
                    (!routeShowsReminderAdd(frame.fromEntryKey.toString()) ||
                        !routeShowsReminderAdd(frame.toEntryKey.toString()))
            }
        }
        val sharedReminderAdd = routeShowsReminderAdd(backStack.last()) &&
            !shortcutCoveringFab
        var returningHome by remember { mutableStateOf(false) }
        var queuedRoute by remember { mutableStateOf<String?>(null) }
        fun openRoute(route: String) {
            if (isSidebarHomeActive) {
                val isSubRoute = route.startsWith("settings/") || route.startsWith("sync/") || (route == "sync" && backStack.lastOrNull() == "about") ||
                    route == "downloads" ||
                    route == "support-matrix" ||
                    route == "licenses" || route.startsWith("license:") || route.startsWith("license-notice:")
                if (isSubRoute) {
                    if (backStack.lastOrNull() != route && motion.frame.value.phase == GlasmioNavigationPhase.Idle) {
                        backStack.add(route)
                    }
                } else {
                    if (backStack.lastOrNull() != route) {
                        detailMenuRoute = null
                        templateMenuRoute = null
                        addRequests.clear()
                        searchRequests.clear()
                        reminderSelection.finish()
                        backStack.clear()
                        backStack.add(route)
                    }
                    if (!isTabletAdaptive) {
                        adaptiveNavigation.sidebarExpanded = false
                    }
                }
            } else if (returningHome) queuedRoute = route
            else if (backStack.lastOrNull() != route &&
                motion.frame.value.phase == GlasmioNavigationPhase.Idle
            ) {
                backStack.add(route)
            }
        }
        fun returnHome() {
            if (backStack.lastOrNull() == "sync/backup" && backupBusy) return
            if (backStack.size > 1) {
                detailMenuRoute = null
                templateMenuRoute = null
                addRequests.clear()
                searchRequests.clear()
                returningHome = !isSidebarHomeActive && backStack.size == 2
                backStack.removeAt(backStack.lastIndex)
            } else if (isSidebarHomeActive && backStack.lastOrNull() != resolvedSidebarHomeRoute) {
                detailMenuRoute = null
                templateMenuRoute = null
                addRequests.clear()
                searchRequests.clear()
                backStack.clear()
                backStack.add(resolvedSidebarHomeRoute)
                adaptiveNavigation.sidebarExpanded = true
            }
        }
        LaunchedEffect(returningHome) {
            if (returningHome) {
                withFrameNanos { }
                snapshotFlow { motion.frame.value }.first {
                    it.phase == GlasmioNavigationPhase.Idle && it.toEntryKey == "home"
                }
                returningHome = false
                queuedRoute?.let { openRoute(it) }
                queuedRoute = null
            }
        }
        val headerEntries = remember { mutableMapOf<String, TodoHeaderEntry>() }
        fun headerEntry(key: String) = headerEntries.getOrPut(key) { TodoHeaderEntry() }
        val pageBackground = (if (skinController.current == AppSkin.Pixel) rememberReminderPixelColors().track else null)
            ?: if (GlasmioTheme.colors.isDark) Color.Black else Color(0xFFF2F1F6)
        var isSearchActive by rememberSaveable { mutableStateOf(false) }
        var secondarySearchQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue())
        }
        LaunchedEffect(backStack.lastOrNull()) {
            isSearchActive = false
            secondarySearchQuery = TextFieldValue()
        }
        var isEditingLists by rememberSaveable { mutableStateOf(false) }
        val homeListState = rememberLazyListState()
        val homeOverscrollY = remember { androidx.compose.animation.core.Animatable(0f) }
        val homeEditScope = rememberCoroutineScope()
        fun finishEditingLists() {
            homeEditScope.launch {
                homeListState.stopScroll()
                homeOverscrollY.snapTo(0f)
                homeListState.scrollToItem(0)
                UserListStore.save(context, userLists)
                UserListStore.saveSmartListPreferences(context, smartListPrefs)
                isEditingLists = false
            }
        }
        var menuExpanded by remember { mutableStateOf(false) }
        var startTemplates by remember { mutableStateOf(false) }
        var showNewListSheet by remember { mutableStateOf(false) }
        var showNewGroupSheet by remember { mutableStateOf(false) }
        var showNewReminderSheet by remember { mutableStateOf(false) }
        remember(context) { AccountSessionStore.initialize(context) }
        var shareListId by remember { mutableStateOf<String?>(null) }
        var shareTemplateTarget by remember { mutableStateOf<ListTemplate?>(null) }
        var showJoinSharedListSheet by remember { mutableStateOf(false) }
        var showShareAccountSheet by remember { mutableStateOf(false) }
        var subtaskSheetListId by remember { mutableStateOf<String?>(null) }
        var newReminderInitialListId by remember { mutableStateOf<String?>(null) }
        var newReminderInitialSectionId by remember { mutableStateOf<String?>(null) }
        var newReminderInitialTags by remember { mutableStateOf<List<String>>(emptyList()) }
        var newReminderInitialDate by remember { mutableStateOf<java.time.LocalDate?>(null) }
        var newReminderStartOnDetails by remember { mutableStateOf(false) }
        var newListInitialName by remember { mutableStateOf("") }
        var newListInitialType by remember { mutableStateOf(UserListType.Standard) }
        var newListInitialFilters by remember { mutableStateOf<SmartListFiltersState?>(null) }
        val allReminderTags = remember(userLists.toList()) { collectReminderTags(userLists) }
        val tagSelectionMap = rememberSaveable(
            saver = androidx.compose.runtime.saveable.mapSaver(
                save = { map -> map.mapValues { it.value.toList() } },
                restore = { saved ->
                    mutableStateMapOf<String, List<String>>().apply {
                        saved.forEach { (k, v) ->
                            @Suppress("UNCHECKED_CAST")
                            (v as? List<String>)?.let { put(k, it) }
                        }
                    }
                },
            ),
        ) { mutableStateMapOf<String, List<String>>() }
        fun parseTagRouteSelection(route: String): List<String> {
            val raw = route.removePrefix("tag:").trim()
            return if (raw.isEmpty()) emptyList() else listOf(raw)
        }
        fun activeTagSelection(route: String): List<String> =
            tagSelectionMap[route] ?: parseTagRouteSelection(route)
        fun openTagBrowser(tag: String?) {
            val clean = tag?.trim()?.removePrefix("#")?.trim()?.takeIf { it.isNotEmpty() }
            val route = if (clean != null) "tag:$clean" else "tag:"
            tagSelectionMap[route] = if (clean != null) listOf(clean) else emptyList()
            openRoute(route)
        }
        var renamingTagTarget by remember { mutableStateOf<Pair<String?, String>?>(null) }
        var renameTagInput by remember { mutableStateOf(TextFieldValue("")) }
        var renameTagOnComplete by remember { mutableStateOf<((String) -> Unit)?>(null) }
        var deletingTagTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
        var retainedDeleteTag by remember { mutableStateOf<String?>(null) }
        deletingTagTarget?.second?.let { retainedDeleteTag = it }
        var editingReminderPair by remember { mutableStateOf<Pair<String, ListReminder>?>(null) }
        val searchExtras = SearchExtras(
            onMoveToRecentlyDeleted = ::moveRemindersToRecentlyDeleted,
        )
        var inlineEditingReminderActive by remember { mutableStateOf(false) }
        var inlineDoneRequest by remember { mutableIntStateOf(0) }
        LaunchedEffect(backStack.lastOrNull()) {
            if (backStack.lastOrNull()?.startsWith("user-list:") != true) {
                inlineEditingReminderActive = false
            }
        }
        var editingUserList by remember { mutableStateOf<UserList?>(null) }
        var editingGroup by remember { mutableStateOf<UserList?>(null) }
        var newGroupInitialIds by remember { mutableStateOf<List<String>>(emptyList()) }
        var highlightedUserListId by remember { mutableStateOf<String?>(null) }
        var pendingOpenUserListId by remember { mutableStateOf<String?>(null) }
        fun createListFromTemplate(template: ListTemplate) {
            val newList = ListTemplateStore.instantiate(template)
            userLists.add(newList)
            UserListStore.save(context, userLists)
            showNewListSheet = false
            pendingOpenUserListId = newList.id
        }
        val moreMenuAnchor = rememberGlasmioMenuAnchorState()
        val homeMenuAnchor = rememberGlasmioMenuAnchorState()
        val appBackdrop = rememberLayerBackdrop()
        val activeSmartCardMenu = remember { mutableStateOf<String?>(null) }
        val activeUserListMenu = remember { mutableStateOf<UserListMenuData?>(null) }
        val activeReminderMenu = remember { mutableStateOf<ReminderMenuData?>(null) }
        val reminderDrag = remember { ReminderListDrag() }
        val reminderDragLock = remember { mutableStateOf(false) }
        val reminderDragScope = rememberCoroutineScope()
        LaunchedEffect(backStack.lastOrNull()) {
            val route = backStack.lastOrNull()
            val hostsReminders = route != null && (
                route.startsWith("user-list:") ||
                    route.startsWith("group:") ||
                    route.startsWith("detail:") ||
                    route.startsWith("tag:")
                )
            if (!hostsReminders) {
                reminderDrag.list = null
                reminderDrag.aggregateId = null
                reminderDrag.sourceOnlyMode = false
                reminderDrag.canNestInCurrentView = true
                reminderDrag.onCommitAggregateMove = null
                reminderDrag.entries = emptyList()
                reminderDrag.bounds = emptyMap()
                reminderDrag.candidate = null
                reminderDrag.hoverCandidate = null
                reminderDrag.hovered = null
            }
        }
        SideEffect {
            reminderDrag.onRemoveFromSource = { srcId, moving ->
                val src = userLists.firstOrNull { it.id == srcId }
                if (src != null) {
                    val updated = when (moving) {
                        is ReminderDragEntry.MainTask -> src.copy(
                            reminders = src.reminders.filterNot { it.id == moving.reminder.id },
                            count = src.reminders.count { it.id != moving.reminder.id && !it.completed },
                        )
                        is ReminderDragEntry.SubTask -> src.copy(
                            reminders = src.reminders.map { r ->
                                if (r.id == moving.parentId) r.copy(subtasks = r.subtasks.filterNot { it.id == moving.subtask.id }) else r
                            },
                        )
                        is ReminderDragEntry.SectionHeader -> {
                            val remaining = src.reminders.filterNot { it.sectionId == moving.sectionId }
                            src.copy(
                                sections = src.sections.filterNot { it.id == moving.sectionId },
                                reminders = remaining,
                                count = remaining.count { !it.completed },
                            )
                        }
                    }
                    changeList(updated)
                }
            }
        }
        val cardBoundsMap = remember { mutableMapOf<String, androidx.compose.ui.geometry.Rect>() }

        fun hideSmartList(id: String) {
            if (id.startsWith("pinned:")) {
                pinnedListIds.remove(id.removePrefix("pinned:"))
                smartListPrefs.removeAll { it.id == id }
                UserListStore.savePinnedListIds(context, pinnedListIds)
            } else {
                val index = smartListPrefs.indexOfFirst { it.id == id }
                if (index < 0) return
                smartListPrefs[index] = smartListPrefs[index].copy(isVisible = false)
            }
            UserListStore.saveSmartListPreferences(context, smartListPrefs)
        }

        LaunchedEffect(pendingOpenUserListId) {
            val targetId = pendingOpenUserListId ?: return@LaunchedEffect
            delay(120)
            highlightedUserListId = targetId
            delay(400)
            highlightedUserListId = null
            pendingOpenUserListId = null
            val targetRoute = "user-list:${currentListId(targetId)}"
            openRoute(targetRoute)
        }

        val hasActiveModal by remember {
            derivedStateOf {
                menuExpanded ||
                    detailMenuRoute != null ||
                    templateMenuRoute != null ||
                    showNewListSheet ||
                    showNewGroupSheet ||
                    showNewReminderSheet ||
                    activeUserListMenu.value != null ||
                    activeReminderMenu.value != null ||
                    activeSmartCardMenu.value != null ||
                    editingTemplate != null ||
                    pendingDeleteList != null ||
                    pendingDeleteTemplate != null ||
                    subtaskSheetListId != null ||
                    recentlyDeletedMoveTargetIds != null ||
                    renamingTagTarget != null ||
                    deletingTagTarget != null
            }
        }
        val modalBlurBackdrop = io.github.neoruaa.glasmio.glass.rememberRasterizedBackdrop(
            source = appBackdrop,
            enabled = hasActiveModal,
        )
        var appRootOrigin by remember { mutableStateOf(Offset.Zero) }
        var appRootCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }

        suspend fun currentSnapshot(): AppSnapshot {
            // An inline editor commits through a short exit animation. Wait for that commit so an
            // export cannot capture the pre-edit list.
            if (inlineEditingReminderActive) {
                inlineDoneRequest++
                withTimeoutOrNull(1_500L) {
                    snapshotFlow { inlineEditingReminderActive }.first { !it }
                }
            }
            val lists = userLists.toList()
            val pinned = pinnedListIds.toList()
            val prefs = smartListPrefs.toList()
            val templateItems = templates.toList()
            val deleted = recentlyDeleted.toList()
            return withContext(Dispatchers.IO) {
                BackupStore.snapshot(
                    context = context,
                    lists = lists,
                    pinnedListIds = pinned,
                    smartListPreferences = prefs,
                    templates = templateItems,
                    recentlyDeleted = deleted,
                )
            }
        }

        remember(context) {
            AccountSessionStore.initialize(context)
            CloudSyncManager.initialize(context)
        }
        var suppressNextCloudSync by remember { mutableStateOf(false) }

        fun applyImportedSnapshot(snapshot: AppSnapshot, fromCloudSync: Boolean = false) {
            if (fromCloudSync) suppressNextCloudSync = true
            isApplyingUndoRedo = true
            userLists.clear()
            userLists.addAll(snapshot.lists)
            templates.clear()
            templates.addAll(snapshot.templates)
            recentlyDeleted.clear()
            recentlyDeleted.addAll(snapshot.recentlyDeleted)
            smartListPrefs.clear()
            smartListPrefs.addAll(snapshot.smartListPreferences)
            pinnedListIds.clear()
            pinnedListIds.addAll(snapshot.pinnedListIds)
            ShareListStore.reload(context)
            SharedTemplateStore.reload(context)
            skinController.reload()
            undoStack.clear()
            redoStack.clear()
            lastCommittedSnapshot = snapshot.lists to snapshot.recentlyDeleted
            isApplyingUndoRedo = false
            dataRevision++
            detailMenuRoute = null
            templateMenuRoute = null
            menuExpanded = false
            val validRoutes = backStack.filter { route ->
                when {
                    route.startsWith("user-list:") -> snapshot.lists.any { it.id == route.removePrefix("user-list:") }
                    route.startsWith("group:") -> snapshot.lists.any { it.id == route.removePrefix("group:") }
                    else -> true
                }
            }
            if (validRoutes.size != backStack.size) {
                backStack.clear()
                if (validRoutes.isEmpty()) {
                    backStack.add(if (isSidebarHomeActive) resolvedSidebarHomeRoute else "home")
                } else {
                    backStack.addAll(validRoutes)
                }
            }
        }

        var cloudSyncObservedInitial by remember { mutableStateOf(false) }
        var hasPendingCloudSyncChanges by remember { mutableStateOf(false) }
        val currentCloudRoute by remember { derivedStateOf { backStack.lastOrNull() ?: "home" } }
        val canAutoSyncNow = if (isSidebarHomeActive) {
            !inlineEditingReminderActive && !hasActiveModal && !isEditingLists && currentCloudRoute != "sync" && !currentCloudRoute.startsWith("sync/")
        } else {
            currentCloudRoute == "home"
        }
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        var appResumed by remember {
            mutableStateOf(
                lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED),
            )
        }
        DisposableEffect(lifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                when (event) {
                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                        appResumed = true
                    }
                    androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> appResumed = false
                    // The process-wide writer survives Activity stop. Sync drains it on IO before export.
                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                        CloudSyncManager.flushPending(
                            context = context,
                            snapshotProvider = { currentSnapshot() },
                            onApplied = { snapshot -> applyImportedSnapshot(snapshot, fromCloudSync = true) },
                        )
                    }
                    else -> {}
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        LaunchedEffect(appResumed, canAutoSyncNow, isSidebarHomeActive, currentCloudRoute) {
            if (!appResumed || !canAutoSyncNow) return@LaunchedEffect
            if (hasPendingCloudSyncChanges || CloudSyncManager.status is CloudSyncStatus.Pending) {
                hasPendingCloudSyncChanges = false
                CloudSyncManager.syncNow(
                    context = context,
                    snapshotProvider = { currentSnapshot() },
                    onApplied = { snapshot -> applyImportedSnapshot(snapshot, fromCloudSync = true) },
                )
            }
            while (true) {
                CloudSyncManager.syncIfIdle(
                    context = context,
                    snapshotProvider = { currentSnapshot() },
                    onApplied = { snapshot -> applyImportedSnapshot(snapshot, fromCloudSync = true) },
                )
                kotlinx.coroutines.delay(CloudSyncManager.POLL_INTERVAL_MILLIS)
            }
        }
        LaunchedEffect(
            userLists.toList(),
            templates.toList(),
            recentlyDeleted.toList(),
            smartListPrefs.toList(),
            pinnedListIds.toList(),
        ) {
            if (!cloudSyncObservedInitial) {
                cloudSyncObservedInitial = true
                return@LaunchedEffect
            }
            if (suppressNextCloudSync) {
                suppressNextCloudSync = false
                return@LaunchedEffect
            }
            if (!isApplyingUndoRedo) {
                LanSyncManager.noteLocalChange(context)
                if (canAutoSyncNow) {
                    CloudSyncManager.scheduleSync(
                        context = context,
                        snapshotProvider = { currentSnapshot() },
                        onApplied = { snapshot -> applyImportedSnapshot(snapshot, fromCloudSync = true) },
                    )
                } else {
                    hasPendingCloudSyncChanges = true
                    CloudSyncManager.markPendingUpload(context)
                }
            }
        }

        // Local network sync runs while the app is in front (so edits reach chosen devices), or
        // on the Sync page even when "Allow Discovery" is off.
        @Suppress("UNUSED_VARIABLE") val lanAutoRevision = LanSyncManager.autoRevision
        LanSyncLifecycle(
            active = appResumed && (LanSyncManager.discoverable(context) || (currentCloudRoute.startsWith("sync/lan") || currentCloudRoute == "sync/web")),
            syncPageOpen = (currentCloudRoute.startsWith("sync/lan") || currentCloudRoute == "sync/web"),
            snapshotProvider = { currentSnapshot() },
            onApplied = { snapshot -> applyImportedSnapshot(snapshot) },
        )

        androidx.activity.compose.BackHandler(enabled = homeAdjust.active && !showDiscardAdjust) { cancelHomeAdjust() }
        val pixelMenuColors = if (skinController.current == AppSkin.Pixel) rememberReminderPixelColors() else null
        val pixelMenuStyle = remember(pixelMenuColors) { pixelMenuColors?.toMenuStyle() }
        val glassColors = GlasmioTheme.colors
        val appColors = remember(glassColors, pixelMenuColors) {
            pixelMenuColors?.let { pixel ->
                glassColors.copy(
                    content = pixel.ink,
                    secondaryContent = pixel.inkDim,
                    tertiaryContent = pixel.inkDim,
                    separator = pixel.inkDim.copy(alpha = 0.7f),
                    groupedBackground = pixel.track,
                    elevatedBackground = pixel.panel,
                )
            } ?: glassColors
        }
        var pendingGuideUrgent by rememberSaveable { mutableStateOf<Boolean?>(null) }
        val onReminderScheduled = remember(context) {
            { reminder: ListReminder, previous: ListReminder? ->
                if (needsBackgroundGuide(reminder, previous, context.backgroundGuideShown())) {
                    pendingGuideUrgent = reminder.ringsAsAlarm
                }
            }
        }
        CompositionLocalProvider(
            LocalReminderScheduled provides onReminderScheduled,
            io.github.neoruaa.glasmio.ui.LocalGlasmioPixelMenu provides pixelMenuStyle,
            io.github.neoruaa.glasmio.ui.LocalGlasmioPixelControls provides pixelMenuStyle,
            io.github.neoruaa.glasmio.core.LocalGlassColors provides appColors,
            LocalReminderPixel provides pixelMenuColors,
            io.github.neoruaa.glasmio.glass.LocalGlassPixelSkin provides remember(pixelMenuColors) { pixelMenuColors?.toGlassSkin() },
            io.github.neoruaa.glasmio.glass.LocalGlassBackdrop provides appBackdrop,
            io.github.neoruaa.glasmio.glass.LocalBlurBackdrop provides modalBlurBackdrop,
            LocalReminderListDrag provides reminderDrag,
            LocalListSwipeDragging provides reminderDragLock,
            LocalTodoDataRevision provides dataRevision,
            LocalTagRenameHandler provides { targetTag, onRenamed ->
                renameTagInput = TextFieldValue(
                    text = targetTag,
                    selection = androidx.compose.ui.text.TextRange(targetTag.length),
                )
                renameTagOnComplete = onRenamed
                renamingTagTarget = null to targetTag
            },
        ) {
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        appRootCoords = coords
                        appRootOrigin = coords.positionInRoot()
                    }
                }
                .pointerInput(reminderDrag.id, reminderDrag.activePointerId) {
                    val pointerId = reminderDrag.activePointerId ?: return@pointerInput
                    if (reminderDrag.id == null) return@pointerInput
                    awaitPointerEventScope {
                        try {
                            while (true) {
                                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: continue
                                val rootPoint = appRootCoords?.takeIf { it.isAttached }?.localToRoot(change.position) ?: change.position
                                reminderDrag.move(rootPoint)
                                change.consume()
                                if (!change.pressed) {
                                    if (reminderDrag.hovered == null) {
                                        reminderDrag.hoverCandidate?.let { targetId ->
                                            val rect = reminderDrag.bounds[targetId]?.translate(Offset(0f, reminderDrag.shiftFor(targetId)))
                                            if (rect != null) {
                                                val centerY = reminderDrag.point.y - reminderDrag.grab.y + reminderDrag.origin.height / 2f
                                                reminderDrag.candidate = targetId
                                                reminderDrag.dropAfter = centerY >= rect.center.y
                                            }
                                            reminderDrag.hoverCandidate = null
                                        }
                                    }
                                    reminderDrag.settling = true
                                    val start = reminderDrag.point
                                    val destination = reminderDrag.settleDestination()
                                    val settleSpec = if (reminderDrag.isDroppingIntoCollapsedSection) {
                                        androidx.compose.animation.core.tween<Float>(
                                            durationMillis = 260,
                                            easing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
                                        )
                                    } else {
                                        tween(160)
                                    }
                                    reminderDragScope.launch {
                                        androidx.compose.animation.core.animate(0f, 1f, animationSpec = settleSpec) { p, _ ->
                                            reminderDrag.point = start + (destination - start) * p
                                        }
                                        reminderDrag.finish()
                                        reminderDrag.clear()
                                        reminderDragLock.value = false
                                    }
                                    break
                                }
                            }
                        } catch (_: Throwable) {
                            if (!reminderDrag.settling) {
                                reminderDrag.clear()
                                reminderDragLock.value = false
                            }
                        }
                    }
                },
        ) {
            // Dock the add button below the list when the tablet sidebar is open.
            val splitBottomDock = isTabletAdaptive && isSidebarHomeActive && adaptiveNavigation.sidebarExpanded
            fun addReminderFromHome() {
                val currentRoute = backStack.lastOrNull()
                if (currentRoute != null &&
                    (currentRoute.startsWith("user-list:") || currentRoute == "detail:today")
                ) {
                    addRequests[currentRoute] = (addRequests[currentRoute] ?: 0) + 1
                    return
                }
                val activeListId = currentRoute
                    ?.takeIf { it.startsWith("user-list:") }
                    ?.removePrefix("user-list:")
                    ?: userLists.firstOrNull { !it.isGroup }?.id
                editingReminderPair = null
                newReminderInitialListId = activeListId
                newReminderInitialSectionId = null
                newReminderInitialTags = if (currentRoute != null && currentRoute.startsWith("tag:")
                ) activeTagSelection(currentRoute) else emptyList()
                newReminderInitialDate = null
                newReminderStartOnDetails = false
                showNewReminderSheet = true
            }
            val renderSidebarDock: @Composable BoxScope.() -> Unit = {
                // GlasmioSidebar already manages Start/End horizontal safe-area and cutout policy;
                // applying horizontal displayCutout here would indent only the dock bar and leave an empty left gap.
                val dockBarInsets = WindowInsets.navigationBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Bottom)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(dockBarInsets),
                ) {
                    val dockRoute = backStack.lastOrNull()
                    val dockCard = if (dockRoute != null && dockRoute.startsWith("detail:")) {
                        cards.firstOrNull { it.id == dockRoute.removePrefix("detail:") }
                    } else null
                    val dockList = if (dockRoute != null && dockRoute.startsWith("user-list:")) {
                        userLists.firstOrNull { it.id == dockRoute.removePrefix("user-list:") }
                    } else null
                    val dockMonoFab = if (GlasmioTheme.colors.isDark) Color.White else Color(0xFF1C1C1E)
                    val dockDetailColor = dockList?.color ?: dockCard?.gradientColors?.lastOrNull()
                    val dockUseMonoFab = dockDetailColor == null
                    val dockFabColor by animateColorAsState(
                        targetValue = dockDetailColor ?: dockMonoFab,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "sidebarDockFabColor",
                    )
                    AnimatedVisibility(
                        visible = routeShowsReminderAdd(dockRoute ?: "home") &&
                            !isSearchActive && !isEditingLists && !reminderSelection.active && !inlineEditingReminderActive,
                        modifier = Modifier.align(Alignment.BottomEnd),
                        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)) +
                            fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)),
                        exit = scaleOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)) +
                            fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)),
                    ) {
                        ReminderAddButton(
                            dockFabColor,
                            iconTint = if (dockUseMonoFab) (if (GlasmioTheme.colors.isDark) Color.Black else Color.White) else Color.White,
                            pixel = if (skinController.current == AppSkin.Pixel) rememberReminderPixelColors() else null,
                            inSidebarDock = true,
                        ) { addReminderFromHome() }
                    }
                }
            }
            val desktopRequest = DesktopWidgetNavigation.request
            LaunchedEffect(desktopRequest) {
                val request = desktopRequest ?: return@LaunchedEffect
                DesktopWidgetNavigation.request = null
                notificationSubtask = null
                reminderOpenedFromNotification = false
                showNewReminderSheet = false
                isSearchActive = false
                newReminderInitialTags = emptyList()
                when (request.kind) {
                    "reminders" -> {
                        // Reminders widget: "smart.<id>" opens that smart list, anything else a user list.
                        val selection = request.selection.orEmpty()
                        val route = when {
                            selection.startsWith("smart.") -> "detail:" + selection.removePrefix("smart.")
                            userLists.any { it.id == selection && !it.isGroup } -> "user-list:$selection"
                            else -> null
                        }
                        if (route != null) openRoute(route)
                    }
                    "reminder" -> {
                        val candidates = userLists.sortedBy { it.id != request.listId }
                        val receivedId = request.selection ?: return@LaunchedEffect
                        fun findList(itemId: String) = candidates.firstOrNull { list ->
                            list.reminders.any { parent ->
                                parent.id == itemId || parent.subtasks.any { child -> child.id == itemId }
                            }
                        }
                        val exactList = findList(receivedId)
                        // Alarms scheduled before the target ID was added used a separate early-alert ID.
                        val itemId = if (exactList == null && request.legacyEarlyAlert) receivedId.removeSuffix("_early") else receivedId
                        val list = exactList ?: findList(itemId)
                        val reminder = list?.reminders?.firstOrNull { it.id == itemId }
                        if (list != null && reminder != null) {
                            editingReminderPair = list.id to reminder
                            newReminderInitialListId = list.id
                            newReminderInitialSectionId = reminder.sectionId
                            newReminderInitialDate = null
                            newReminderStartOnDetails = true
                            reminderOpenedFromNotification = true
                            showNewReminderSheet = true
                        } else if (list != null) {
                            notificationSubtask = list.reminders.firstOrNull { parent ->
                                parent.subtasks.any { it.id == itemId }
                            }?.let { parent ->
                                Triple(list.id, parent.id, itemId)
                            }
                        }
                    }
                }
            }
            val displayedCards = if (homeAdjust.active) {
                homeAdjust.order.mapNotNull { id -> latestAllCards.firstOrNull { it.id == id } }
            } else latestVisibleCards
            val renderHomeScreen: @Composable (Boolean) -> Unit = { sidebarMode ->
              CompositionLocalProvider(
                LocalReminderPixel provides if (skinController.current == AppSkin.Pixel) rememberReminderPixelColors() else null,
              ) {
                Box(Modifier.fillMaxSize()) {
                TodoHomeScreen(
                    cards = displayedCards,
                    allCards = latestAllCards,
                    smartListPrefs = smartListPrefs.toList(),
                    userLists = userLists,
                    pinnedListIds = if (homeAdjust.active) pinnedListIds.filter { "pinned:$it" in homeAdjust.order } else pinnedListIds,
                    isHomeActive = sidebarMode || backStack.lastOrNull() == "home",
                    highlightedUserListId = highlightedUserListId,
                    onHideSmartList = ::hideSmartList,
                    homeAdjust = homeAdjust,
                    hiddenSmartIds = homeHiddenIds,
                    onEnterAdjust = { beginHomeAdjust() },
                    activeSmartCardMenu = activeSmartCardMenu,
                    cardBoundsMap = cardBoundsMap,
                    onOpenSmartList = { id ->
                            val targetRoute = if (id.startsWith("pinned:"))
                                "user-list:${id.removePrefix("pinned:")}" else "detail:$id"
                            openRoute(targetRoute)
                    },
                    onOpenUserList = { id ->
                        val target = userLists.firstOrNull { it.id == id }
                        if (target?.isGroup == true) openRoute("group:$id")
                        else openRoute("user-list:$id")
                    },
                    pageBackgroundColor = if (sidebarMode) Color.Transparent else pageBackground,
                    isSearchActive = isSearchActive,
                    onDismissSearch = { isSearchActive = false },
                    onOpenSearch = { isSearchActive = true },
                    isEditingLists = isEditingLists,
                    listState = homeListState,
                    homeOverscrollY = homeOverscrollY,
                    onStartEditLists = { isEditingLists = true },
                    onOpenTemplates = { startTemplates = true; showNewListSheet = true },
                    onOpenAbout = { openRoute("about") },
                    onOpenSync = { openRoute("sync") },
                    onOpenWidgets = { openRoute("widgets") },
                    onStopEditLists = { finishEditingLists() },
                    onHideSmartRow = { id ->
                        if (id !in hiddenSmartIds) { hiddenSmartIds.add(id); HomeCardSizeStore.saveHidden(context, hiddenSmartIds) }
                    },
                    onToggleSmartListVisibility = { id ->
                        val idx = smartListPrefs.indexOfFirst { it.id == id }
                        if (hiddenSmartIds.remove(id)) HomeCardSizeStore.saveHidden(context, hiddenSmartIds)
                        if (idx >= 0) {
                            smartListPrefs[idx] = smartListPrefs[idx].copy(isVisible = !smartListPrefs[idx].isVisible)
                            UserListStore.saveSmartListPreferences(context, smartListPrefs)
                        }
                    },
                    onReorderSmartLists = { reordered ->
                        smartListPrefs.clear()
                        smartListPrefs.addAll(reordered)
                        UserListStore.saveSmartListPreferences(context, smartListPrefs)
                        val nextPinned = reordered
                            .filter { it.id.startsWith("pinned:") }
                            .map { it.id.removePrefix("pinned:") }
                            .filter { it in pinnedListIds }
                        if (nextPinned != pinnedListIds.toList()) {
                            pinnedListIds.clear()
                            pinnedListIds.addAll(nextPinned)
                            UserListStore.savePinnedListIds(context, pinnedListIds)
                        }
                    },
                    onEditUserLists = ::applyListEdits,
                    onReorderUserLists = { reordered ->
                        val existing = userLists.filter { it.id !in pinnedListIds }
                        val validIds = existing.map { it.id }.toSet()
                        val incoming = reordered.filter { it.id in validIds }.distinctBy { it.id }
                        val incomingIds = incoming.map { it.id }.toSet()
                        val remaining = incoming + existing.filter { it.id !in incomingIds }
                        var nextIndex = 0
                        val merged = userLists.map { original ->
                            if (original.id in pinnedListIds) original
                            else remaining.getOrNull(nextIndex++) ?: original
                        }
                        userLists.clear()
                        userLists.addAll(merged)
                        UserListStore.save(context, userLists)
                    },
                    onCreateGroupFromLists = { first, second ->
                        editingGroup = null
                        newGroupInitialIds = listOf(first.id, second.id)
                        showNewGroupSheet = true
                    },
                    onDeleteUserList = { item -> pendingDeleteList = item },
                    onPinUserList = { item ->
                        if (!item.isGroup && item.id !in pinnedListIds) {
                            pinnedListIds.add(item.id)
                            smartListPrefs.add(SmartListPreference("pinned:${item.id}", true))
                            UserListStore.savePinnedListIds(context, pinnedListIds)
                            UserListStore.saveSmartListPreferences(context, smartListPrefs)
                        }
                    },
                    onPinUserListAt = { item, index ->
                        if (!item.isGroup && item.id !in pinnedListIds) {
                            smartListPrefs.add(index.coerceIn(0, smartListPrefs.size),
                                SmartListPreference("pinned:${item.id}", true))
                            val nextPinned = smartListPrefs
                                .filter { it.id.startsWith("pinned:") }
                                .map { it.id.removePrefix("pinned:") }
                                .distinct()
                            pinnedListIds.clear()
                            pinnedListIds.addAll(nextPinned)
                            UserListStore.savePinnedListIds(context, pinnedListIds)
                            UserListStore.saveSmartListPreferences(context, smartListPrefs)
                        }
                    },
                    onUnpinUserList = { id ->
                        pinnedListIds.remove(id)
                        smartListPrefs.removeAll { it.id == "pinned:$id" }
                        UserListStore.savePinnedListIds(context, pinnedListIds)
                        UserListStore.saveSmartListPreferences(context, smartListPrefs)
                    },
                    recentlyDeletedCount = recentlyDeleted.size,
                    onOpenRecentlyDeleted = { openRoute("recently-deleted") },
                    allTags = allReminderTags,
                    selectedTags = if (sidebarMode && backStack.lastOrNull()?.startsWith("tag:") == true) {
                        activeTagSelection(backStack.last())
                    } else {
                        emptyList()
                    },
                    onOpenTag = ::openTagBrowser,
                    onInfoUserList = { item ->
                        if (item.isGroup) {
                            editingGroup = item
                            showNewGroupSheet = true
                        } else {
                            editingUserList = item
                            showNewListSheet = true
                        }
                    },
                    menuExpanded = menuExpanded,
                    onMenuExpandedChange = { menuExpanded = it },
                    moreMenuAnchor = moreMenuAnchor,
                    isSidebarMode = sidebarMode,
                    onCommitAdjust = { commitHomeAdjust() },
                    onCancelAdjust = { cancelHomeAdjust() },
                    selectedRoute = if (sidebarMode) backStack.lastOrNull() else null,
                    onToggleSidebar = { adaptiveNavigation.toggleSidebar() },
                    onOpenNewList = { showNewListSheet = true },
                    onOpenNewGroup = { newGroupInitialIds = emptyList(); showNewGroupSheet = true },
                    onOpenJoinSharedList = { showJoinSharedListSheet = true },
                    onEditReminder = { listId, reminder, openDetails ->
                        editingReminderPair = listId to reminder
                        newReminderInitialListId = listId
                        newReminderInitialSectionId = reminder.sectionId
                        newReminderStartOnDetails = openDetails
                        showNewReminderSheet = true
                    },
                )
                }
              }
            }
            val configuration = androidx.compose.ui.platform.LocalConfiguration.current
            val effectiveSidebarWidth = when {
                foldSidebarWidth != androidx.compose.ui.unit.Dp.Unspecified -> foldSidebarWidth
                !isTabletAdaptive && sidebarHomeModeEnabled -> {
                    val widthDp = configuration.screenWidthDp.toFloat()
                    val baseWidth = (widthDp * 0.3125f).coerceIn(
                        GlasmioAdaptiveNavigationDefaults.SidebarMinWidth.value,
                        GlasmioAdaptiveNavigationDefaults.NarrowSidebarMaxWidth.value,
                    )
                    ((widthDp + baseWidth) / 2f).dp
                }
                isTabletAdaptive && userSidebarWidthDp > 0f -> userSidebarWidthDp.dp
                else -> androidx.compose.ui.unit.Dp.Unspecified
            }
            val sidebarCaptureBackdrop = rememberLayerBackdrop()
            val sidebarCombinedBackdrop = io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop(
                appBackdrop,
                sidebarCaptureBackdrop,
            )
            GlasmioAdaptiveNavigationScaffold(
                state = adaptiveNavigation,
                contentBackdrop = appBackdrop,
                sidebarCaptureBackdrop = sidebarCaptureBackdrop,
                layout = if (isSidebarHomeActive) GlasmioNavigationLayout.TopTabs else GlasmioNavigationLayout.BottomBar,
                sidebarEnabled = isSidebarHomeActive,
                sidebarWidth = effectiveSidebarWidth,
                onSidebarWidthChange = if (isTabletAdaptive &&
                    foldSidebarWidth == androidx.compose.ui.unit.Dp.Unspecified
                ) ({ userSidebarWidthDp = it.value }) else null,
                sidebarTransition = GlasmioSidebarTransition.SplitView,
                sidebarSolidColor = GlasmioTheme.colors.elevatedBackground,
                sidebar = {
                    if (isSidebarHomeActive) {
                        if (isTabletAdaptive) {
                            Box(Modifier.fillMaxSize()) {
                                // The list runs under the floating dock (the home screen already reserves
                                // bottom scroll padding), and is captured as the dock's glass backdrop so
                                // the bar refracts the list instead of a flat sidebar color.
                                val dockListBackdrop = rememberLayerBackdrop()
                                val dockGlassBackdrop = io.github.neoruaa.glasmio.glass.render.backdrops
                                    .rememberCombinedBackdrop(LocalGlassBackdrop.current, dockListBackdrop)
                                Box(
                                    Modifier.fillMaxSize()
                                        .layerBackdrop(dockListBackdrop, reuseContent = true)
                                        .trackBackdropPosition(dockListBackdrop),
                                ) {
                                    renderHomeScreen(true)
                                }
                                GlasmioBackdropProvider(dockGlassBackdrop) {
                                    Box(Modifier.fillMaxSize()) { renderSidebarDock() }
                                }
                            }
                        } else {
                            renderHomeScreen(true)
                        }
                    }
                },
                overlay = {
                    val activeRouteNow = backStack.lastOrNull() ?: "home"
                    if (isSearchActive && activeRouteNow != "home") {
                        val secondarySearchBackdrop = rememberLayerBackdrop()
                        val filterListId = activeRouteNow
                            .takeIf { it.startsWith("user-list:") }
                            ?.removePrefix("user-list:")
                        val filterSmartListId = activeRouteNow
                            .takeIf { it.startsWith("detail:") }
                            ?.removePrefix("detail:")
                        val filterGroupId = activeRouteNow
                            .takeIf { it.startsWith("group:") }
                            ?.removePrefix("group:")
                        val filterSmartFilters = when {
                            activeRouteNow.startsWith("tag:") -> tagBrowserFilters(activeTagSelection(activeRouteNow))
                            filterListId != null -> userLists.firstOrNull { it.id == filterListId && it.listType == UserListType.SmartList }?.smartFilters
                            else -> null
                        }
                        val showSecondarySearchOverlay =
                            secondarySearchQuery.text.isNotEmpty() && activeRouteNow != "recently-deleted"
                        if (showSecondarySearchOverlay) {
                            val searchBg = if (GlasmioTheme.colors.isDark) Color.Black else Color.White
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(searchBg)
                                    .layerBackdrop(secondarySearchBackdrop, reuseContent = true)
                                    .trackBackdropPosition(secondarySearchBackdrop),
                            ) {
                                CompositionLocalProvider(
                                    LocalSearchExtras provides searchExtras,
                                    LocalUserListMenu provides activeUserListMenu,
                                    LocalReminderContextMenu provides activeReminderMenu,
                                    LocalHomeMenuAnchor provides homeMenuAnchor,
                                ) {
                                HomeSearchResultsContent(
                                    searchQuery = secondarySearchQuery.text,
                                    userLists = userLists,
                                    onUpdateLists = ::applyListEdits,
                                    onEditReminder = { listId, reminder, openDetails ->
                                        editingReminderPair = listId to reminder
                                        newReminderInitialListId = listId
                                        newReminderInitialSectionId = reminder.sectionId
                                        newReminderStartOnDetails = openDetails
                                        showNewReminderSheet = true
                                    },
                                    modifier = Modifier
                                        .matchParentSize()
                                        .safeDrawingPadding(),
                                )
                                }
                            }
                        }
                        val searchBackdrop = when {
                            showSecondarySearchOverlay -> secondarySearchBackdrop
                            isSidebarHomeActive && adaptiveNavigation.sidebarExpanded -> sidebarCombinedBackdrop
                            else -> appBackdrop
                        }
                        GlasmioBackdropProvider(searchBackdrop) {
                            GlasmioBottomSearchBar(
                                visible = true,
                                query = secondarySearchQuery,
                                onQueryChange = { secondarySearchQuery = it },
                                onDismiss = {
                                    isSearchActive = false
                                    secondarySearchQuery = TextFieldValue()
                                },
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                },
            ) {
            GlasmioNavigationScaffold(
                motion = motion,
                contentBackdrop = appBackdrop,
                header = { key ->
                    val route = key as String
                        val selectionActive =
                        (route.startsWith("user-list:") || route.startsWith("group:") || route.startsWith("detail:") || route.startsWith("tag:") || route == "recently-deleted") &&
                        reminderSelection.active
                    val purge = if (route == "recently-deleted") ICloudRemindersController.purgeProgress else null
                    val detailTitle = when {
                        purge != null -> stringResource(R.string.icloud_purge_progress, purge.processed, purge.total)
                        selectionActive -> if (reminderSelection.selected.isNotEmpty()) {
                            androidx.compose.ui.res.stringResource(R.string.copy_main_activity_selected, "${reminderSelection.selected.size}")
                        } else {
                            stringResource(R.string.copy_main_activity_select_reminders)
                        }
                        route == "recently-deleted" -> stringResource(R.string.copy_main_activity_recently_deleted)
                        route == "settings/account" -> stringResource(R.string.account_title)
                        route == "settings/reminders" -> stringResource(R.string.reminder_alarm_permissions)
                        route == "about" -> stringResource(R.string.settings_title)
                        route == "downloads" -> stringResource(R.string.dp_download_other_versions)
                        route == "sync" || route.startsWith("sync/") -> stringResource(syncPageTitle(route))
                        route == "icloud-reminders" -> stringResource(R.string.icloud_reminders_title)
                        route == "widgets" -> stringResource(R.string.desktop_widgets_title)
                        route == "support-matrix" -> stringResource(R.string.support_matrix_title)
                        route == "licenses" -> stringResource(R.string.open_source_licenses_title)
                        route.startsWith("license:") -> {
                            val libId = route.removePrefix("license:")
                            legalLibraries.firstOrNull { it.id == libId }?.name
                                ?: stringResource(R.string.open_source_licenses_title)
                        }
                        route.startsWith("license-notice:") -> stringResource(R.string.license_third_party_notices)
                        route.startsWith("detail:") -> {
                            cards.firstOrNull { it.id == route.removePrefix("detail:") }?.name.orEmpty()
                        }
                        route.startsWith("tag:") -> {
                            val selectedTags = activeTagSelection(route)
                            when {
                                selectedTags.isEmpty() -> stringResource(R.string.tags_all)
                                selectedTags.size == 1 -> "#${selectedTags.first()}"
                                else -> selectedTags.joinToString(", ") { "#$it" }
                            }
                        }
                        route.startsWith("user-list:") -> {
                            userLists.firstOrNull { it.id == route.removePrefix("user-list:") }?.name.orEmpty()
                        }
                        route.startsWith("group:") -> {
                            userLists.firstOrNull { it.id == route.removePrefix("group:") }?.name.orEmpty()
                        }
                        else -> ""
                    }
                    // A list created from a template exposes the template symbol in the
                    // toolbar. Tapping it opens actions for that source template.
                    val linkedTemplate = if (route.startsWith("user-list:")) {
                        val sourceId = userLists.firstOrNull { it.id == route.removePrefix("user-list:") }?.templateId
                        sourceId?.let { id -> templates.firstOrNull { it.id == id } }
                    } else null
                    val templateActions = if (linkedTemplate != null && !selectionActive) listOf(
                        GlasmioHeaderAction(
                            key = "template",
                            visualKey = "square.on.square",
                            contentDescription = stringResource(R.string.action_template),
                            onClick = { templateMenuRoute = route },
                            menuAnchor = templateMenuAnchor,
                        ) { TemplatesMenuIcon(tint = GlasmioTheme.colors.content) },
                    ) else emptyList()
                    val shareTargetList = if (route.startsWith("user-list:") && !selectionActive) {
                        userLists.firstOrNull { it.id == route.removePrefix("user-list:") }
                            ?.takeIf { !it.isGroup && it.listType != UserListType.SmartList }
                    } else null
                    val shareActions = if (shareTargetList != null) listOf(
                        GlasmioHeaderAction(
                            key = "share",
                            visualKey = "square.and.arrow.up",
                            contentDescription = stringResource(R.string.action_share),
                            onClick = { shareListId = shareTargetList.id },
                        ) { SfIcon("square.and.arrow.up", null) },
                    ) else emptyList()
                    val sharedActions = listOf(
                        GlasmioHeaderAction(
                            key = "more",
                            visualKey = "ellipsis",
                            contentDescription = stringResource(R.string.action_more),
                            onClick = { if (route == "home") menuExpanded = true else detailMenuRoute = route },
                            menuAnchor = if (route == "home") moreMenuAnchor else detailMenuAnchor,
                        ) { SfIcon("ellipsis", null) },
                        GlasmioHeaderAction(
                            key = "search",
                            visualKey = "magnifyingglass",
                            contentDescription = stringResource(R.string.action_search),
                            onClick = { isSearchActive = true },
                        ) { SfIcon("magnifyingglass", null) },
                    )
                    val actions = if (route == "home") listOf(
                        GlasmioHeaderAction(
                            key = "new-list",
                            visualKey = "list.bullet.badge.plus",
                            contentDescription = stringResource(R.string.action_new_list),
                            onClick = { showNewListSheet = true },
                        ) { NewListToolbarIcon(tint = GlasmioTheme.colors.content) },
                    ) + sharedActions else templateActions + shareActions + sharedActions
                    val skinActions = emptyList<GlasmioHeaderAction>()
                    val accentColor = GlasmioTheme.colors.accent
                    val trailingGroups = when {
                        route == "home" && homeAdjust.active -> listOf(
                            GlasmioHeaderGroup("adjust-done", listOf(
                                GlasmioHeaderAction("adjust-done", "checkmark", stringResource(R.string.action_done),
                                    surfaceColor = ConfirmationBlue, onClick = { commitHomeAdjust() }) {
                                    SfIcon("checkmark", null, tint = Color.White)
                                }
                            ), style = GlasmioToolbarActionStyle.Separated),
                        )
                        selectionActive -> listOf(
                          GlasmioHeaderGroup("selection-all", listOf(
                            GlasmioHeaderAction(
                                "selection-all", "checklist",
                                if (reminderSelection.allIds.isNotEmpty() && reminderSelection.selected.containsAll(reminderSelection.allIds))
                                    stringResource(R.string.copy_main_activity_deselect_all) else stringResource(R.string.copy_main_activity_select_all),
                                enabled = reminderSelection.allIds.isNotEmpty(),
                                onClick = { reminderSelection.toggleAll() },
                            ) { SfIcon("checklist", null, tint = GlasmioTheme.colors.content) }
                          ), style = GlasmioToolbarActionStyle.Separated),
                          GlasmioHeaderGroup("selection-done", listOf(
                            GlasmioHeaderAction("selection-done", "checkmark", stringResource(R.string.action_done),
                                surfaceColor = ConfirmationBlue, onClick = { reminderSelection.finish() }) {
                                SfIcon("checkmark", null, tint = Color.White)
                            }
                        ), style = GlasmioToolbarActionStyle.Separated))
                        // The widget library has its own in-page search; only back + title up top.
                        route == "widgets" -> emptyList()
                        route == "about" || route == "downloads" || route.startsWith("settings/") || route == "licenses" || route == "sync" || route.startsWith("sync/") || route == "icloud-reminders" -> listOf(
                            GlasmioHeaderGroup(
                                key = "page-search",
                                actions = listOf(
                                    GlasmioHeaderAction(
                                        key = "search",
                                        visualKey = "magnifyingglass",
                                        contentDescription = stringResource(R.string.action_search),
                                        onClick = { isSearchActive = true },
                                    ) { SfIcon("magnifyingglass", null) },
                                ),
                            ),
                        )
                        route.startsWith("license:") || route.startsWith("license-notice:") -> listOf(
                            GlasmioHeaderGroup(
                                key = "license-actions",
                                actions = listOf(
                                    GlasmioHeaderAction(
                                        key = "more",
                                        visualKey = "ellipsis",
                                        contentDescription = stringResource(R.string.action_more),
                                        onClick = { detailMenuRoute = route },
                                        menuAnchor = detailMenuAnchor,
                                    ) { SfIcon("ellipsis", null) },
                                    GlasmioHeaderAction(
                                        key = "search",
                                        visualKey = "magnifyingglass",
                                        contentDescription = stringResource(R.string.action_search),
                                        onClick = { isSearchActive = true },
                                    ) { SfIcon("magnifyingglass", null) },
                                ),
                            ),
                        )
                        isSearchActive -> emptyList()
                        route == "home" && isEditingLists -> listOf(
                            GlasmioHeaderGroup(
                                key = "edit-actions",
                                actions = listOf(
                                    GlasmioHeaderAction(
                                        key = "new-group",
                                        visualKey = "rectangle.stack.badge.plus",
                                        contentDescription = stringResource(R.string.action_new_group),
                                        onClick = { newGroupInitialIds = emptyList(); showNewGroupSheet = true },
                                    ) {
                                        GroupStackIcon(
                                            tint = GlasmioTheme.colors.content,
                                            modifier = Modifier.size(22.dp),
                                            addBadge = true,
                                        )
                                    },
                                    GlasmioHeaderAction(
                                        key = "new-list",
                                        visualKey = "list.bullet.badge.plus",
                                        contentDescription = stringResource(R.string.action_new_list),
                                        onClick = { showNewListSheet = true },
                                    ) { NewListToolbarIcon(tint = GlasmioTheme.colors.content) },
                                ),
                                style = GlasmioToolbarActionStyle.Merged,
                            ),
                            GlasmioHeaderGroup(
                                key = "edit-done",
                                actions = listOf(
                                    GlasmioHeaderAction(
                                        key = "done",
                                        visualKey = "checkmark",
                                        surfaceColor = ConfirmationBlue,
                                        contentDescription = stringResource(R.string.action_done),
                                        onClick = {
                                            finishEditingLists()
                                        },
                                    ) {
                                        SfIcon(
                                            systemName = "checkmark",
                                            contentDescription = null,
                                            tint = Color.White,
                                        )
                                    },
                                ),
                                style = GlasmioToolbarActionStyle.Separated,
                            ),
                        )
                        (route.startsWith("user-list:") || route.startsWith("group:") || route.startsWith("detail:") || route.startsWith("tag:")) && inlineEditingReminderActive -> listOf(
                            GlasmioHeaderGroup("primary", actions.filter { it.key != "search" }),
                            GlasmioHeaderGroup(
                                key = "inline-done",
                                actions = listOf(
                                    GlasmioHeaderAction(
                                        key = "inline-done-btn",
                                        visualKey = "checkmark",
                                        surfaceColor = ConfirmationBlue,
                                        contentDescription = stringResource(R.string.action_done),
                                        onClick = { inlineDoneRequest++ },
                                    ) {
                                        SfIcon("checkmark", null, tint = Color.White)
                                    },
                                ),
                                style = GlasmioToolbarActionStyle.Separated,
                            ),
                        )
                        else -> listOf(GlasmioHeaderGroup("primary", skinActions + actions))
                    }
                    val leadingGroups = when {
                        route == "home" && homeAdjust.active -> listOf(GlasmioHeaderGroup("adjust-cancel", listOf(
                            GlasmioHeaderAction("adjust-cancel", "xmark", stringResource(R.string.action_cancel), onClick = { cancelHomeAdjust() }) {
                                SfIcon("xmark", null)
                            },
                        )))
                        isSidebarHomeActive && backStack.size > 1 -> listOf(
                            GlasmioHeaderGroup("navigation", listOf(
                                GlasmioHeaderAction("back", "chevron.backward", stringResource(R.string.action_back), onClick = {
                                    reminderSelection.finish()
                                    returnHome()
                                }) { SfIcon(SfSymbol.ChevronBack, null, mirrored = true) },
                            )),
                        )
                        isSidebarHomeActive -> {
                            val sidebarToggleGroup = GlasmioHeaderGroup(
                                key = "sidebar-toggle",
                                actions = listOf(
                                    GlasmioHeaderAction(
                                        key = "sidebar-toggle",
                                        visualKey = "sidebar.left",
                                        contentDescription = stringResource(R.string.copy_main_activity_show_sidebar),
                                        onClick = { adaptiveNavigation.toggleSidebar() },
                                    ) {
                                        SidebarLeftIcon()
                                    },
                                ),
                                style = GlasmioToolbarActionStyle.Separated,
                            )
                                val canUndo = undoStack.isNotEmpty()
                                val canRedo = redoStack.isNotEmpty()
                                val historyGroup = GlasmioHeaderGroup(
                                    key = "history",
                                    actions = listOf(
                                        GlasmioHeaderAction(
                                            key = "undo",
                                            visualKey = "arrow.uturn.backward",
                                            contentDescription = stringResource(R.string.copy_main_activity_undo),
                                            onClick = ::performUndo,
                                            enabled = canUndo,
                                        ) {
                                            SfIcon(
                                                "arrow.uturn.backward",
                                                null,
                                                tint = GlasmioTheme.colors.content.copy(alpha = if (canUndo) 1f else 0.35f),
                                            )
                                        },
                                        GlasmioHeaderAction(
                                            key = "redo",
                                            visualKey = "arrow.uturn.forward",
                                            contentDescription = stringResource(R.string.copy_main_activity_redo),
                                            onClick = ::performRedo,
                                            enabled = canRedo,
                                        ) {
                                            SfIcon(
                                                "arrow.uturn.forward",
                                                null,
                                                tint = GlasmioTheme.colors.content.copy(alpha = if (canRedo) 1f else 0.35f),
                                            )
                                        },
                                    ),
                                    style = GlasmioToolbarActionStyle.Merged,
                                )
                                val leftHistory = historyGroup
                                if (!adaptiveNavigation.sidebarExpanded) {
                                    listOfNotNull(sidebarToggleGroup, leftHistory)
                                } else {
                                    listOfNotNull(leftHistory)
                                }
                        }
                        route == "home" -> emptyList()
                        else -> listOf(
                            GlasmioHeaderGroup("navigation", listOf(
                                GlasmioHeaderAction("back", "chevron.backward", stringResource(R.string.action_back), onClick = {
                                    reminderSelection.finish()
                                    returnHome()
                                }) { SfIcon(SfSymbol.ChevronBack, null, mirrored = true) },
                            )),
                        )
                    }
                    GlasmioHeaderSpec(
                        title = detailTitle,
                        leading = leadingGroups,
                        trailing = trailingGroups,
                        scrollState = headerEntry(route).scrollState,
                        colors = GlasmioTheme.colors,
                    )
                },
            ) { _ ->
                BackHandler(
                    enabled = isSidebarHomeActive &&
                        !adaptiveNavigation.sidebarExpanded &&
                        backStack.size == 1 &&
                        backStack.lastOrNull() != resolvedSidebarHomeRoute,
                ) {
                    returnHome()
                }
                GlasmioNavDisplay(
                    backStack = backStack,
                    motion = motion,
                    modifier = Modifier.fillMaxSize(),
                    onBack = {
                        returnHome()
                    },
                    entryProvider = { route ->
                        NavEntry(key = route, contentKey = route) {
                            val entry = headerEntry(route)
                            CompositionLocalProvider(
                                LocalTodoHeaderEntry provides entry,
                                LocalFloatingBottomControlsVisible provides (
                                    !isSearchActive && !isEditingLists && !reminderSelection.active &&
                                        !inlineEditingReminderActive &&
                                        (routeShowsReminderAdd(route) ||
                                            (isTopLevelRoute(route) &&
                                                (!isSidebarHomeActive || backStack.size == 1 || adaptiveNavigation.sidebarExpanded)))
                                    ),
                                LocalUserListMenu provides activeUserListMenu,
                                LocalReminderContextMenu provides activeReminderMenu,
                                LocalSearchExtras provides searchExtras,
                                LocalHomeMenuAnchor provides homeMenuAnchor,
                                // Reminders pages (home, lists, groups, tags, smart lists) follow the pixel skin.
                                LocalReminderPixel provides if (skinController.current == AppSkin.Pixel) rememberReminderPixelColors() else null,
                            ) {
                                    val tabPageBackground = (if (skinController.current == AppSkin.Pixel) rememberReminderPixelColors().track else null)
                                        ?: if (GlasmioTheme.colors.isDark) Color.Black else Color(0xFFF2F1F6)
                                    Box(Modifier.fillMaxSize()) {
                                    if (route == "home") {
                                        renderHomeScreen(false)
                                    } else if (route == "icloud-reminders") {
                                        ICloudRemindersSyncPage(pageBackgroundColor = tabPageBackground)
                                    } else if (route == "sync" || route.startsWith("sync/")) {
                                        when (route) {
                                            "sync/lan" -> AboutPageShell(stringResource(R.string.lan_section_title), tabPageBackground) {
                                                item {
                                                    LanSyncKeepScreenOn()
                                                    LanSyncSection { openRoute(it) }
                                                }
                                            }
                                            "sync/lan/content" -> LanSyncContentPage(tabPageBackground)
                                            "sync/lan/devices" -> LanAutoDevicesPage(tabPageBackground)
                                            "sync/cloud" -> CloudSyncPage(tabPageBackground, { currentSnapshot() }, { openRoute("settings/account") }) {
                                                applyImportedSnapshot(it, fromCloudSync = true)
                                            }
                                            "sync/watch" -> WearSyncScreen(tabPageBackground)
                                            "sync/web" -> WebSyncPage(tabPageBackground)
                                            "sync/backup" -> BackupToolsPage(tabPageBackground, { backupBusy = it }, { currentSnapshot() }) {
                                                applyImportedSnapshot(it)
                                            }
                                            "sync" -> TodoSyncScreen(tabPageBackground) { openRoute(it) }
                                            else -> SyncConflictPage(route, tabPageBackground)
                                        }
                                    } else if (route == "widgets") {
                                        DesktopWidgetsScreen(pageBackgroundColor = tabPageBackground)
                                    } else if (route == "settings/reminders") {
                                        ReminderSettingsPage(tabPageBackground)
                                    } else if (route == "settings/account") {
                                        AccountSheet(
                                            visible = true,
                                            account = AccountSessionStore.current,
                                            onDismiss = { if (backStack.lastOrNull() == route) returnHome() },
                                            onAccountChanged = { AccountSessionStore.current = it },
                                            onSnapshotApplied = { applyImportedSnapshot(it, fromCloudSync = true) },
                                            pageBackground = tabPageBackground,
                                        )
                                    } else if (route == "about") {
                                        AboutScreen(
                                            pageBackgroundColor = tabPageBackground,
                                            onOpenLicenses = { openRoute("licenses") },
                                            onOpenSync = { openRoute("sync") },
                                            onOpenDownloads = { openRoute("downloads") },
                                            onOpenICloudReminders = { openRoute("icloud-reminders") },
                                            onOpenSupportMatrix = { openRoute("support-matrix") },
                                            onOpenAccount = { openRoute("settings/account") },
                                            onOpenReminderSettings = { openRoute("settings/reminders") },
                                            sidebarHomeActive = isSidebarHomeActive,
                                            sidebarHomeModeEnabled = sidebarHomeModeEnabled,
                                            onSidebarHomeModeEnabledChange = { enabled ->
                                                sidebarHomeModeEnabled = enabled
                                                UserListStore.saveSidebarHomeModeEnabled(context, enabled)
                                                if (!isTabletAdaptive) {
                                                    adaptiveNavigation.sidebarExpanded = false
                                                }
                                            },
                                            sidebarHomeRoute = resolvedSidebarHomeRoute,
                                            onSidebarHomeRouteChange = { newRoute ->
                                                sidebarHomeRoute = newRoute
                                                UserListStore.saveSidebarHomeRoute(context, newRoute)
                                            },
                                            userLists = userLists,
                                        )
                                    } else if (route == "downloads") {
                                        DownloadVersionsScreen(
                                            pageBackgroundColor = tabPageBackground,
                                            onOpenSync = { openRoute("sync") },
                                        )
                                    } else if (route == "support-matrix") {
                                        SupportMatrixScreen(
                                            pageBackgroundColor = tabPageBackground,
                                        )
                                    } else if (route == "licenses") {
                                        OpenSourceLicensesScreen(
                                            pageBackgroundColor = tabPageBackground,
                                            onSelectLibrary = { libId -> openRoute("license:$libId") },
                                        )
                                    } else if (route.startsWith("license:")) {
                                        LicenseDetailScreen(
                                            libraryId = route.removePrefix("license:"),
                                            pageBackgroundColor = tabPageBackground,
                                            menuOpen = detailMenuRoute == route,
                                            menuAnchor = detailMenuAnchor,
                                            onCloseMenu = { detailMenuRoute = null },
                                            onOpenNotice = { libId -> openRoute("license-notice:$libId") },
                                        )
                                    } else if (route.startsWith("license-notice:")) {
                                        ThirdPartyNoticeScreen(
                                            libraryId = route.removePrefix("license-notice:"),
                                            pageBackgroundColor = tabPageBackground,
                                            menuOpen = detailMenuRoute == route,
                                            menuAnchor = detailMenuAnchor,
                                            onCloseMenu = { detailMenuRoute = null },
                                        )
                                    } else if (route.startsWith("user-list:")) {
                                        userLists.firstOrNull { it.id == route.removePrefix("user-list:") }?.let { userList ->
                                            if (userList.listType == UserListType.SmartList) {
                                                val customSmartData = SmartListData(
                                                    id = userList.id,
                                                    iconResId = R.drawable.ic_smart_all,
                                                    iconSystemName = userList.resolvedIcon(),
                                                    name = userList.name,
                                                    count = computeCustomSmartListCount(userList, userLists),
                                                    gradientColors = smartCardGradientForColor(userList.color),
                                                    accentColor = userList.color,
                                                )
                                                SmartListDetailScreen(
                                                    smartList = customSmartData,
                                                    selection = reminderSelection,
                                                    menuOpen = detailMenuRoute == route,
                                                    menuAnchor = detailMenuAnchor,
                                                    onCloseMenu = { detailMenuRoute = null },
                                                    userLists = userLists,
                                                    onChange = ::changeList,
                                                    searchRequest = searchRequests[route] ?: 0,
                                                    inlineDoneRequest = inlineDoneRequest,
                                                    inlineEditingActive = inlineEditingReminderActive,
                                                    onInlineEditingChange = { inlineEditingReminderActive = it },
                                                    addRequest = addRequests[route] ?: 0,
                                                    onMoveToRecentlyDeleted = ::moveRemindersToRecentlyDeleted,
                                                    onOpenSubtaskList = { targetList -> subtaskSheetListId = targetList.id },
                                                    onEditReminder = { listId, reminder, openDetails ->
                                                        editingReminderPair = listId to reminder
                                                        newReminderInitialListId = listId
                                                        newReminderInitialSectionId = reminder.sectionId
                                                        newReminderStartOnDetails = openDetails
                                                        showNewReminderSheet = true
                                                    },
                                                    customFilters = userList.smartFilters ?: SmartListFiltersState(),
                                                    onInfo = { editingUserList = userList; showNewListSheet = true },
                                                    onDelete = { pendingDeleteList = userList },
                                                )
                                            } else {
                                            val sourceTemplate = userList.templateId?.let { id -> templates.firstOrNull { it.id == id } }
                                            LaunchedEffect(userList.id, AccountSessionStore.current) {
                                                val session = AccountSessionStore.current ?: return@LaunchedEffect
                                                ShareListStore.initialize(context)
                                                val st = ShareListStore.states[userList.id] ?: return@LaunchedEffect
                                                if (st.isShared && !st.remoteRecordId.isNullOrBlank()) {
                                                    runCatching {
                                                        PocketBaseShareApi.pullSharedList(
                                                            context = context,
                                                            rawSession = session,
                                                            localListId = userList.id,
                                                            currentState = st,
                                                        )
                                                    }.getOrNull()?.let { pulled ->
                                                        val idx = userLists.indexOfFirst { it.id == userList.id }
                                                        if (idx >= 0 && userLists[idx] == userList && userList != pulled &&
                                                            AccountSessionStore.current?.userId == session.userId) {
                                                            userLists[idx] = pulled.copy(parentGroupId = userList.parentGroupId)
                                                            UserListStore.save(context, userLists)
                                                        }
                                                    }
                                                }
                                            }
                                            ListDetailScreen(
                                                id = userList.id,
                                                name = if (reminderSelection.active) {
                                                    if (reminderSelection.selected.isNotEmpty()) {
                                                        androidx.compose.ui.res.stringResource(R.string.copy_main_activity_selected, "${reminderSelection.selected.size}")
                                                    } else {
                                                        stringResource(R.string.copy_main_activity_select_reminders)
                                                    }
                                                } else userList.name,
                                                accentColor = userList.color,
                                                inlineEditingActive = inlineEditingReminderActive,
                                                content = {
                                                    UserListContent(userList, userLists, ::changeList,
                                                        showBottomSpacer = false,
                                                        onMove = { ids, targetId ->
                                                            moveToList(setOf(userList.id), ids, targetId)
                                                        },
                                                        onInfo = { editingUserList = userList; showNewListSheet = true },
                                                        onDelete = { pendingDeleteList = userList },
                                                        menuOpen = detailMenuRoute == route,
                                                        menuAnchor = detailMenuAnchor,
                                                        onCloseMenu = { detailMenuRoute = null },
                                                        addRequest = addRequests[route] ?: 0,
                                                        searchRequest = searchRequests[route] ?: 0,
                                                        onTemplate = { templates.add(it); ListTemplateStore.save(context, templates) },
                                                        selection = reminderSelection,
                                                        templateMenuOpen = templateMenuRoute == route && sourceTemplate != null,
                                                        templateMenuAnchor = templateMenuAnchor,
                                                        onCloseTemplateMenu = { templateMenuRoute = null },
                                                        onEditTemplate = {
                                                            templateMenuRoute = null
                                                            sourceTemplate?.let { editingTemplate = it }
                                                        },
                                                        onShareTemplate = {
                                                            templateMenuRoute = null
                                                            sourceTemplate?.let { shareTemplateTarget = it }
                                                        },
                                                        sourceTemplate = sourceTemplate,
                                                        onUpdateTemplateLink = {
                                                            templateMenuRoute = null
                                                            val tpl = sourceTemplate
                                                            val account = AccountSessionStore.current
                                                            val st = tpl?.let { SharedTemplateStore.states[it.id] }
                                                            if (account == null) {
                                                                showShareAccountSheet = true
                                                            } else if (tpl != null && st != null) {
                                                                BackupOperationScope.scope.launch {
                                                                    runCatching {
                                                                        PocketBaseTemplateShareApi.shareOrUpdateTemplate(
                                                                            context = context,
                                                                            rawSession = account,
                                                                            template = tpl,
                                                                            config = st.config,
                                                                            existingState = st,
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        },
                                                        onSendTemplateLink = {
                                                            templateMenuRoute = null
                                                            val url = sourceTemplate?.let { SharedTemplateStore.states[it.id]?.url }.orEmpty()
                                                            if (url.isNotBlank()) {
                                                                val cb = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                                cb.setPrimaryClip(android.content.ClipData.newPlainText("Template Link", url))
                                                                android.widget.Toast.makeText(context, context.getString(R.string.share_template_link_copied), android.widget.Toast.LENGTH_SHORT).show()
                                                            }
                                                        },
                                                        onStopSharingTemplate = { onResult ->
                                                            val st = sourceTemplate?.let { SharedTemplateStore.states[it.id] }
                                                            if (st != null) {
                                                                BackupOperationScope.scope.launch {
                                                                    val ok = runCatching {
                                                                        PocketBaseTemplateShareApi.stopSharing(context, AccountSessionStore.current, st)
                                                                    }.isSuccess
                                                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                                        onResult(ok)
                                                                    }
                                                                }
                                                            } else {
                                                                onResult(false)
                                                            }
                                                        },
                                                        onNewListFromTemplate = {
                                                            templateMenuRoute = null
                                                            sourceTemplate?.let(::createListFromTemplate)
                                                        },
                                                        onDeleteTemplate = {
                                                            templateMenuRoute = null
                                                            sourceTemplate?.let { pendingDeleteTemplate = it }
                                                        },
                                                        onRequestReminderEditor = { reminder, sectionId, startDetails ->
                                                            editingReminderPair = if (reminder != null) userList.id to reminder else null
                                                            newReminderInitialListId = userList.id
                                                            newReminderInitialSectionId = sectionId
                                                            newReminderStartOnDetails = startDetails
                                                            showNewReminderSheet = true
                                                        },
                                                        inlineDoneRequest = inlineDoneRequest,
                                                        onInlineEditingChange = { inlineEditingReminderActive = it },
                                                        onMoveToRecentlyDeleted = ::moveRemindersToRecentlyDeleted,
                                                    )
                                                },
                                            )
                                            }
                                        }
                                    } else if (route.startsWith("group:")) {
                                        val groupId = route.removePrefix("group:")
                                        userLists.firstOrNull { it.id == groupId && it.isGroup }?.let { group ->
                                            val childLists = userLists.filter { !it.isGroup && it.parentGroupId == group.id }
                                            ListDetailScreen(
                                                id = group.id,
                                                name = if (reminderSelection.active) {
                                                    if (reminderSelection.selected.isNotEmpty()) {
                                                        androidx.compose.ui.res.stringResource(R.string.copy_main_activity_selected, "${reminderSelection.selected.size}")
                                                    } else {
                                                        stringResource(R.string.copy_main_activity_select_reminders)
                                                    }
                                                } else group.name,
                                                accentColor = GlasmioTheme.colors.secondaryContent,
                                                inlineEditingActive = inlineEditingReminderActive,
                                                hostContent = { renderLazyColumn, _ ->
                                                    GroupDetailContent(
                                                        group = group,
                                                        childLists = childLists,
                                                        allLists = userLists,
                                                        onChange = ::changeList,
                                                        onMoveFromList = { sourceListId, ids, targetId ->
                                                            moveToList(setOf(sourceListId), ids, targetId)
                                                        },
                                                        menuOpen = detailMenuRoute == route,
                                                        menuAnchor = detailMenuAnchor,
                                                        onCloseMenu = { detailMenuRoute = null },
                                                        onInfo = { editingGroup = group; showNewGroupSheet = true },
                                                        onDelete = { pendingDeleteList = group },
                                                        selection = reminderSelection,
                                                        onRequestReminderEditor = { listId, reminder, sectionId, startDetails ->
                                                            editingReminderPair = if (reminder != null) listId to reminder else null
                                                            newReminderInitialListId = listId
                                                            newReminderInitialSectionId = sectionId
                                                            newReminderStartOnDetails = startDetails
                                                            showNewReminderSheet = true
                                                        },
                                                        inlineDoneRequest = inlineDoneRequest,
                                                        onInlineEditingChange = { inlineEditingReminderActive = it },
                                                        onMoveToRecentlyDeleted = ::moveRemindersToRecentlyDeleted,
                                                        renderLazyColumn = renderLazyColumn,
                                                    )
                                                },
                                            )
                                        }
                                    } else if (route == "recently-deleted") {
                                        val purge = ICloudRemindersController.purgeProgress
                                        ListDetailScreen(
                                            id = "recently-deleted",
                                            bodySidePadding = 16.dp,
                                            name = if (purge != null) {
                                                stringResource(R.string.icloud_purge_progress, purge.processed, purge.total)
                                            } else if (reminderSelection.active) {
                                                if (reminderSelection.selected.isNotEmpty()) {
                                                    androidx.compose.ui.res.stringResource(R.string.copy_main_activity_selected, "${reminderSelection.selected.size}")
                                                } else {
                                                    stringResource(R.string.copy_main_activity_select_reminders)
                                                }
                                            } else stringResource(R.string.copy_main_activity_recently_deleted),
                                            accentColor = Color(0xFF647582),
                                            hostContent = { renderLazyColumn, _ ->
                                                RecentlyDeletedContent(
                                                    renderLazyColumn = renderLazyColumn,
                                                    items = recentlyDeleted.toList(),
                                                    userLists = userLists,
                                                    selection = reminderSelection,
                                                    menuOpen = detailMenuRoute == route,
                                                    menuAnchor = detailMenuAnchor,
                                                    onCloseMenu = { detailMenuRoute = null },
                                                    onRecoverToDefault = { deleted ->
                                                        recoverDeletedRemindersToList(setOf(deleted.reminder.id), null)
                                                    },
                                                    onRequestMove = { ids ->
                                                        recentlyDeletedMoveTargetIds = ids
                                                    },
                                                    onPermanentDelete = { ids ->
                                                        permanentlyDeleteRecentlyDeleted(ids)
                                                    },
                                                    onReorderByIds = ::reorderRecentlyDeletedByIds,
                                                    onRecoverAll = {
                                                        recoverDeletedRemindersToList(recentlyDeleted.map { it.reminder.id }.toSet(), null)
                                                    },
                                                    onDeleteAll = {
                                                        permanentlyDeleteRecentlyDeleted(null)
                                                    },
                                                    searchQuery = if (isSearchActive && backStack.lastOrNull() == "recently-deleted") secondarySearchQuery.text else "",
                                                )
                                            },
                                        )
                                    } else if (route.startsWith("tag:")) {
                                        val selectedTags = activeTagSelection(route)
                                        val liveReminderTags = remember(userLists.toList()) { collectReminderTags(userLists) }
                                        val tagBlue = Color(0xFFD07252)
                                        val tagTitle = when {
                                            selectedTags.isEmpty() -> stringResource(R.string.tags_all)
                                            selectedTags.size == 1 -> "#${selectedTags.first()}"
                                            else -> selectedTags.joinToString(", ") { "#$it" }
                                        }
                                        val tagSmartData = SmartListData(
                                            id = route,
                                            iconResId = R.drawable.ic_smart_all,
                                            iconSystemName = "number",
                                            name = tagTitle,
                                            count = null,
                                            gradientColors = smartCardGradientForColor(tagBlue),
                                            accentColor = tagBlue,
                                        )
                                        val tagFilters = tagBrowserFilters(selectedTags)
                                        val stripTags = remember(liveReminderTags, selectedTags) {
                                            (liveReminderTags + selectedTags).distinctBy { it.lowercase() }
                                        }
                                        val tagSubtitle = when {
                                            selectedTags.isEmpty() -> stringResource(R.string.tags_filter_any_subtitle)
                                            selectedTags.size == 1 -> stringResource(R.string.tags_filter_single_subtitle, "#${selectedTags.first()}")
                                            else -> stringResource(R.string.tags_filter_multi_subtitle, selectedTags.joinToString(", ") { "#$it" })
                                        }
                                        SmartListDetailScreen(
                                            smartList = tagSmartData,
                                            selection = reminderSelection,
                                            menuOpen = detailMenuRoute == route,
                                            menuAnchor = detailMenuAnchor,
                                            onCloseMenu = { detailMenuRoute = null },
                                            userLists = userLists,
                                            onChange = ::changeList,
                                            searchRequest = searchRequests[route] ?: 0,
                                            inlineDoneRequest = inlineDoneRequest,
                                            inlineEditingActive = inlineEditingReminderActive,
                                            onInlineEditingChange = { inlineEditingReminderActive = it },
                                            addRequest = addRequests[route] ?: 0,
                                            onMoveToRecentlyDeleted = ::moveRemindersToRecentlyDeleted,
                                            onOpenSubtaskList = { targetList -> subtaskSheetListId = targetList.id },
                                            onEditReminder = { listId, reminder, openDetails ->
                                                editingReminderPair = listId to reminder
                                                newReminderInitialListId = listId
                                                newReminderInitialSectionId = reminder.sectionId
                                                newReminderInitialTags = emptyList()
                                                newReminderStartOnDetails = openDetails
                                                showNewReminderSheet = true
                                            },
                                            customFilters = tagFilters,
                                            headerContent = {
                                                TagBrowserFilterHeader(
                                                    tags = stripTags,
                                                    selectedTags = selectedTags,
                                                    subtitle = tagSubtitle,
                                                    onSelectAllTags = {
                                                        tagSelectionMap[route] = emptyList()
                                                    },
                                                    onToggleTag = { tapped ->
                                                        val current = activeTagSelection(route)
                                                        val alreadySelected = current.any { it.equals(tapped, ignoreCase = true) }
                                                        val next = if (alreadySelected) {
                                                            current.filterNot { it.equals(tapped, ignoreCase = true) }
                                                        } else {
                                                            current + tapped
                                                        }
                                                        tagSelectionMap[route] = next
                                                    },
                                                )
                                            },
                                            tagActions = TagBrowserMenuActions(
                                                canRenameOrDelete = selectedTags.size == 1,
                                                onRenameTag = {
                                                    selectedTags.singleOrNull()?.let { targetTag ->
                                                        renameTagInput = TextFieldValue(
                                                            text = targetTag,
                                                            selection = androidx.compose.ui.text.TextRange(targetTag.length),
                                                        )
                                                        renameTagOnComplete = null
                                                        renamingTagTarget = route to targetTag
                                                    }
                                                },
                                                onDeleteTag = {
                                                    selectedTags.singleOrNull()?.let { targetTag ->
                                                        deletingTagTarget = route to targetTag
                                                    }
                                                },
                                                onCreateSmartList = {
                                                    val currentSelected = activeTagSelection(route)
                                                    editingUserList = null
                                                    newListInitialName = if (currentSelected.size == 1) currentSelected.first() else ""
                                                    newListInitialType = UserListType.SmartList
                                                    newListInitialFilters = tagBrowserFilters(currentSelected)
                                                    showNewListSheet = true
                                                },
                                            ),
                                        )
                                    } else {
                                        cards.firstOrNull { it.id == route.removePrefix("detail:") }?.let { card ->
                                            SmartListDetailScreen(
                                                smartList = card,
                                                selection = reminderSelection,
                                                menuOpen = detailMenuRoute == route,
                                                menuAnchor = detailMenuAnchor,
                                                onCloseMenu = { detailMenuRoute = null },
                                                userLists = userLists,
                                                onChange = ::changeList,
                                                searchRequest = searchRequests[route] ?: 0,
                                                inlineDoneRequest = inlineDoneRequest,
                                                inlineEditingActive = inlineEditingReminderActive,
                                                onInlineEditingChange = { inlineEditingReminderActive = it },
                                                addRequest = addRequests[route] ?: 0,
                                                onMoveToRecentlyDeleted = ::moveRemindersToRecentlyDeleted,
                                                onOpenSubtaskList = { targetList -> subtaskSheetListId = targetList.id },
                                                onEditReminder = { listId, reminder, openDetails ->
                                                    editingReminderPair = listId to reminder
                                                    newReminderInitialListId = listId
                                                    newReminderInitialSectionId = reminder.sectionId
                                                    newReminderStartOnDetails = openDetails
                                                    showNewReminderSheet = true
                                                },
                                            )
                                        }
                                    }
                                    }
                                    if (route != "home") {
                                        GlasmioPageTitle(entryKey = route)
                                    }
                            }
                        }
                    },
                )
            }
            }

                // 唯一悬浮于导航容器之上的右下角新建提醒事项 FAB（颜色随当前页面平滑过渡，不被二级界面覆盖）
                val bottomOverlayBackdrop = if (isSidebarHomeActive && adaptiveNavigation.sidebarExpanded) {
                    sidebarCombinedBackdrop
                } else {
                    appBackdrop
                }
                GlasmioBackdropProvider(bottomOverlayBackdrop) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(10f),
                ) {
                    AnimatedVisibility(
                        // Hidden while "More" is open: the panel grows over the "+" spot.
                        visible = sharedReminderAdd && !isSearchActive && !isEditingLists && !reminderSelection.active && !inlineEditingReminderActive &&
                            !splitBottomDock,
                        modifier = Modifier.align(Alignment.BottomEnd),
                        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)) +
                            fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)),
                        exit = scaleOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)) +
                            fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)),
                    ) {
                        val currentRoute = backStack.lastOrNull()
                        val activeCard = if (currentRoute != null && currentRoute.startsWith("detail:")) {
                            cards.firstOrNull { it.id == currentRoute.removePrefix("detail:") }
                        } else null
                        val activeUserList = if (currentRoute != null && currentRoute.startsWith("user-list:")) {
                            userLists.firstOrNull { it.id == currentRoute.removePrefix("user-list:") }
                        } else null
                        val monoFab = if (GlasmioTheme.colors.isDark) Color.White else Color(0xFF1C1C1E)
                            val detailFabColor = activeUserList?.color
                                ?: activeCard?.gradientColors?.lastOrNull()
                                ?: if (currentRoute?.startsWith("tag:") == true) GlasmioTheme.colors.accent else null
                        val useMonoFab = detailFabColor == null
                        val targetFabColor = detailFabColor ?: monoFab
                        val animatedFabColor by animateColorAsState(
                            targetValue = targetFabColor,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "sharedFabColor",
                        )
                        ReminderAddButton(
                            animatedFabColor,
                            iconTint = if (useMonoFab) (if (GlasmioTheme.colors.isDark) Color.Black else Color.White) else Color.White,
                            pixel = if (skinController.current == AppSkin.Pixel) rememberReminderPixelColors() else null,
                        ) {
                            if (currentRoute != null && (currentRoute.startsWith("user-list:") || currentRoute == "detail:today")) {
                                addRequests[currentRoute] = (addRequests[currentRoute] ?: 0) + 1
                                return@ReminderAddButton
                            }
                            val activeListId = currentRoute
                                ?.takeIf { it.startsWith("user-list:") }
                                ?.removePrefix("user-list:")
                                ?: if (ICloudRemindersController.account != null && ICloudRemindersController.enabled) {
                                    userLists.firstOrNull { !it.isGroup && it.id.startsWith(ICLOUD_ID_PREFIX) }?.id
                                } else {
                                    null
                                }
                                ?: userLists.firstOrNull { !it.isGroup }?.id
                            editingReminderPair = null
                            newReminderInitialListId = activeListId
                            newReminderInitialSectionId = null
                            newReminderInitialTags = if (currentRoute != null && currentRoute.startsWith("tag:")) {
                                activeTagSelection(currentRoute)
                            } else {
                                emptyList()
                            }
                            newReminderInitialDate = null
                            newReminderStartOnDetails = false
                            showNewReminderSheet = true
                        }
                    }

                    if (backStack.lastOrNull() == "recently-deleted") {
                        RecentlyDeletedSelectionBar(
                            selection = reminderSelection,
                            userLists = userLists,
                            moveTargetIds = recentlyDeletedMoveTargetIds,
                            onMoveTargetIdsChange = { recentlyDeletedMoveTargetIds = it },
                            onMoveToTargetList = { ids, targetId ->
                                recoverDeletedRemindersToList(ids, targetId)
                            },
                            onPermanentDelete = { ids ->
                                permanentlyDeleteRecentlyDeleted(ids)
                            },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    } else {
                        SelectionToolbarOverlay(
                            selection = reminderSelection,
                            currentRoute = backStack.lastOrNull(),
                            userLists = userLists,
                            onChangeList = ::changeList,
                            onMoveToRecentlyDeleted = ::moveRemindersToRecentlyDeleted,
                            onMoveToList = { ids, targetId ->
                                val sourceRoute = backStack.lastOrNull()
                                val source = selectionSourceList(sourceRoute, userLists)
                                val sourceLists = when {
                                    source != null -> listOf(source)
                                    sourceRoute != null && sourceRoute.startsWith("group:") -> {
                                        val groupId = sourceRoute.removePrefix("group:")
                                        userLists.filter { !it.isGroup && it.parentGroupId == groupId }
                                    }
                                    else -> userLists.filter { it.acceptsReminders }
                                }
                                moveToList(sourceLists.mapTo(mutableSetOf()) { it.id }, ids, targetId)
                            },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
                }

            // Long-press previews are drawn above the pages, so they get the pixel skin here.
            val overlayPixel = if (skinController.current == AppSkin.Pixel) rememberReminderPixelColors() else null
            activeUserListMenu.value?.let { menu ->
                Box(Modifier.matchParentSize().zIndex(3f)) {
                    CompositionLocalProvider(LocalReminderPixel provides overlayPixel) {
                        UserListContextOverlay(menu, homeMenuAnchor) { activeUserListMenu.value = null }
                    }
                }
            }

            activeReminderMenu.value?.let { menu ->
                Box(Modifier.matchParentSize().zIndex(3f)) {
                    CompositionLocalProvider(LocalReminderPixel provides overlayPixel) {
                        ReminderContextMenuOverlay(menu, homeMenuAnchor) { activeReminderMenu.value = null }
                    }
                }
            }

            ReminderListDragOverlay(reminderDrag, appRootOrigin)

            val openCard = allCards.firstOrNull { it.id == activeSmartCardMenu.value }
            val openCardBounds = openCard?.let { cardBoundsMap[it.id] }
            if (openCard != null && openCardBounds != null && (backStack.lastOrNull() == "home" || isSidebarHomeActive)) {
                Box(Modifier.matchParentSize().zIndex(3f)) {
                  CompositionLocalProvider(LocalReminderPixel provides overlayPixel) {
                    SmartCardContextMenuOverlay(
                        data = openCard,
                        anchorState = homeMenuAnchor,
                        cardBounds = openCardBounds,
                        onDismiss = { activeSmartCardMenu.value = null },
                        onHide = {
                            if (homeAdjust.active) {
                                homeAdjust.moveToMyLists(openCard.id)
                            } else {
                                hideSmartList(openCard.id)
                            }
                        },
                        onHideCard = if (!openCard.id.startsWith("pinned:")) ({
                            if (homeAdjust.active) {
                                homeAdjust.hide(openCard.id)
                            } else {
                                if (openCard.id in BuiltInSmartGlyphIds && openCard.id !in hiddenSmartIds) {
                                    hiddenSmartIds.add(openCard.id)
                                    HomeCardSizeStore.saveHidden(context, hiddenSmartIds)
                                }
                                hideSmartList(openCard.id)
                            }
                        }) else null,
                        onPinnedInfo = { userLists.firstOrNull { it.id == openCard.id.removePrefix("pinned:") }?.let { editingUserList = it; showNewListSheet = true } },
                        onPinnedDelete = { pendingDeleteList = userLists.firstOrNull { it.id == openCard.id.removePrefix("pinned:") } },
                    )
                  }
                }
            }


            val groupIconColor = GlasmioTheme.colors.secondaryContent
            NewGroupSheet(
                visible = showNewGroupSheet,
                availableLists = userLists.toList(),
                editingGroup = editingGroup,
                initialIncludedListIds = newGroupInitialIds,
                onDismissRequest = {
                    showNewGroupSheet = false
                    editingGroup = null
                    newGroupInitialIds = emptyList()
                },
                onConfirm = { groupName, includedIds ->
                    val targetGroup = editingGroup
                    val includedSet = includedIds.mapTo(mutableSetOf(), ::currentListId)
                    if (targetGroup != null) {
                        val groupId = currentListId(targetGroup.id)
                        val updatedGroup = targetGroup.copy(id = groupId, name = groupName)
                        val movedChildren = userLists
                            .filter { !it.isGroup && it.id in includedSet }
                            .map { it.copy(parentGroupId = updatedGroup.id) }
                        val remaining = userLists
                            .filter { it.id != updatedGroup.id && it.id !in includedSet }
                            .map { if (it.parentGroupId == updatedGroup.id) it.copy(parentGroupId = null) else it }
                        userLists.clear()
                        userLists.addAll(remaining)
                        userLists.add(updatedGroup)
                        userLists.addAll(movedChildren)
                        UserListStore.save(context, userLists)
                        showNewGroupSheet = false
                        newGroupInitialIds = emptyList()
                        editingGroup = null
                    } else {
                        val newGroup = UserList(
                            id = "group-${userLists.size}-${System.nanoTime()}",
                            name = groupName,
                            color = groupIconColor,
                            icon = "rectangle.stack",
                            isGroup = true,
                        )
                        val movedChildren = userLists
                            .filter { it.id in includedSet }
                            .map { it.copy(parentGroupId = newGroup.id) }
                        val remaining = userLists.filter { it.id !in includedSet }
                        userLists.clear()
                        userLists.addAll(remaining)
                        userLists.add(newGroup)
                        userLists.addAll(movedChildren)
                        UserListStore.save(context, userLists)
                        showNewGroupSheet = false
                        newGroupInitialIds = emptyList()
                    }
                },
            )

            subtaskSheetListId?.let { targetListId ->
                val targetList = userLists.firstOrNull { it.id == targetListId }
                if (targetList != null) {
                    val sourceTemplate = targetList.templateId?.let { id -> templates.firstOrNull { it.id == id } }
                    SubtaskUserListSheet(
                        list = targetList,
                        allLists = userLists,
                        onChange = ::changeList,
                        onMove = { ids, targetId ->
                            moveToList(setOf(targetList.id), ids, targetId)
                        },
                        onInfo = { editingUserList = targetList; showNewListSheet = true },
                        onDelete = { pendingDeleteList = targetList },
                        onTemplate = { templates.add(it); ListTemplateStore.save(context, templates) },
                        sourceTemplate = sourceTemplate,
                        onEditTemplate = { sourceTemplate?.let { editingTemplate = it } },
                        onNewListFromTemplate = { sourceTemplate?.let(::createListFromTemplate) },
                        onDeleteTemplate = { sourceTemplate?.let { pendingDeleteTemplate = it } },
                        onRequestReminderEditor = { reminder, sectionId, startDetails ->
                            editingReminderPair = if (reminder != null) targetList.id to reminder else null
                            newReminderInitialListId = targetList.id
                            newReminderInitialSectionId = sectionId
                            newReminderStartOnDetails = startDetails
                            showNewReminderSheet = true
                        },
                        onMoveToRecentlyDeleted = ::moveRemindersToRecentlyDeleted,
                        onDismissRequest = { subtaskSheetListId = null },
                    )
                } else {
                    LaunchedEffect(targetListId) { subtaskSheetListId = null }
                }
            }

            val existingReminderTags = remember(userLists.toList()) {
                userLists.flatMap { it.reminders }.flatMap { it.tags }.distinct()
            }
            val conversionTargetList = remember(editingUserList, userLists.toList()) {
                editingUserList?.let { defaultConversionTargetList(it, userLists) }
            }
            NewListSheet(
                visible = showNewListSheet,
                editingList = editingUserList,
                templates = templates,
                startWithTemplates = startTemplates,
                initialName = newListInitialName,
                initialListType = newListInitialType,
                initialSmartFilters = newListInitialFilters,
                existingTags = existingReminderTags,
                availableLists = userLists.filter { !it.isGroup && it.listType != UserListType.SmartList },
                conversionTargetList = conversionTargetList,
                onConvertToSmartList = { name, color, icon ->
                    val target = editingUserList
                    if (target != null) {
                        val result = convertListToSmartList(
                            allLists = userLists.toList(),
                            sourceListId = currentListId(target.id),
                            name = name,
                            color = color,
                            icon = icon,
                        )
                        if (result != null) {
                            userLists.clear()
                            userLists.addAll(result.lists)
                            UserListStore.save(context, userLists)
                            val pinIdx = pinnedListIds.indexOf(currentListId(target.id))
                            if (pinIdx >= 0) {
                                pinnedListIds[pinIdx] = result.newSmartListId
                                UserListStore.savePinnedListIds(context, pinnedListIds)
                            }
                            updateTagCatalogPrefs(context, result.tagName, result.tagName)
                            pendingOpenUserListId = result.newSmartListId
                        }
                    }
                    showNewListSheet = false
                    editingUserList = null
                },
                onUseTemplate = { template -> createListFromTemplate(template) },
                onChangeTemplates = { items -> templates.clear(); templates.addAll(items); ListTemplateStore.save(context, templates) },
                onDismissRequest = {
                    showNewListSheet = false
                    startTemplates = false
                    editingUserList = null
                    newListInitialName = ""
                    newListInitialType = UserListType.Standard
                    newListInitialFilters = null
                },
                onConfirmWithFilters = { name, color, icon, listType, smartFilters ->
                    val target = editingUserList
                    if (target != null) {
                        val targetId = currentListId(target.id)
                        val idx = userLists.indexOfFirst { it.id == targetId }
                        if (idx >= 0) {
                            val currentList = userLists[idx]
                            val safeType = when {
                                currentList.id.startsWith("${ICLOUD_ID_PREFIX}SmartList/") -> UserListType.SmartList
                                listType in allowedEditableListTypes(currentList.listType) -> listType
                                else -> currentList.listType
                            }
                            userLists[idx] = currentList.copy(
                                name = name,
                                color = color,
                                icon = icon,
                                listType = safeType,
                                smartFilters = if (safeType == UserListType.SmartList) smartFilters else null,
                            )
                            UserListStore.save(context, userLists)
                        }
                        showNewListSheet = false
                        editingUserList = null
                    } else {
                        val newList = UserList(
                            id = "list-${userLists.size}-${System.nanoTime()}",
                            name = name,
                            color = color,
                            icon = icon,
                            count = 0,
                            listType = listType,
                            smartFilters = smartFilters,
                        )
                        userLists.add(newList)
                        UserListStore.save(context, userLists)
                        showNewListSheet = false
                        newListInitialName = ""
                        newListInitialType = UserListType.Standard
                        newListInitialFilters = null
                        pendingOpenUserListId = newList.id
                    }
                },
            )

            HomeAdjustDialogs(
                showDiscard = showDiscardAdjust,
                onKeepEditing = { showDiscardAdjust = false },
                onDiscard = { showDiscardAdjust = false; homeAdjust.end() },
            )
            notificationSubtask?.let { (listId, parentId, childId) ->
                val list = userLists.firstOrNull { it.id == listId }
                val child = list?.reminders?.firstOrNull { it.id == parentId }?.subtasks?.firstOrNull { it.id == childId }
                if (child != null) {
                    val detail = (child.details ?: ListReminder(id = child.id, title = child.title)).copy(
                        id = child.id, title = child.title, completed = child.completed, subtasks = emptyList(), sectionId = null,
                    )
                    CompositionLocalProvider(LocalSubtaskDetails provides true) {
                        NewReminderSheet(
                            visible = true, userLists = userLists.toList(), initialTargetListId = listId,
                            editingReminder = detail, editingListId = listId, startOnDetails = true,
                            viewOnlyUntilEdit = true, onDismissRequest = { notificationSubtask = null },
                            onSaveReminder = { _, result ->
                                userLists.firstOrNull { it.id == listId }?.let { current ->
                                    changeList(current.copy(reminders = current.reminders.map { parent ->
                                        if (parent.id != parentId) parent else parent.copy(subtasks = parent.subtasks.map {
                                            if (it.id != childId) it else it.copy(
                                                title = result.title, completed = result.completed,
                                                details = result.copy(subtasks = emptyList(), sectionId = null),
                                            )
                                        })
                                    }))
                                    ReminderAlarmScheduler.scheduleReminder(context, result, listId)
                                }
                                notificationSubtask = null
                            },
                        )
                    }
                }
            }
            NewReminderSheet(
                visible = showNewReminderSheet,
                userLists = userLists.toList(),
                initialTargetListId = newReminderInitialListId,
                editingReminder = editingReminderPair?.second,
                editingListId = editingReminderPair?.first,
                initialSectionId = newReminderInitialSectionId,
                initialTags = newReminderInitialTags,
                initialDate = newReminderInitialDate,
                startOnDetails = newReminderStartOnDetails,
                viewOnlyUntilEdit = reminderOpenedFromNotification,
                onDismissRequest = {
                    showNewReminderSheet = false
                    reminderOpenedFromNotification = false
                    editingReminderPair = null
                    newReminderStartOnDetails = false
                    newReminderInitialSectionId = null
                    newReminderInitialTags = emptyList()
                    newReminderInitialDate = null
                },
                onSaveReminder = { targetListId, reminder ->
                    val targetIdx = userLists.indexOfFirst {
                        it.id == targetListId && !it.isGroup && it.listType != UserListType.SmartList
                    }
                    if (targetIdx >= 0) {
                        val oldIdx = if (editingReminderPair == null) -1 else userLists.indexOfFirst { list ->
                            list.reminders.any { it.id == reminder.id }
                        }
                        val targetList = userLists[targetIdx]
                        val existingOld = targetList.reminders.firstOrNull { it.id == reminder.id }
                        val isZh = context.resources.configuration.locales[0].language == "zh"
                        val groceryCoordinator = GroceryListCoordinator(SqliteGroceryLexiconRepository.getInstance(context))
                        val updatedList = if (existingOld != null) {
                            groceryCoordinator.updateReminder(targetList, existingOld, reminder, isZh = isZh)
                        } else {
                            groceryCoordinator.addReminder(
                                list = targetList,
                                reminder = reminder,
                                explicitSectionId = reminder.sectionId,
                                isZh = isZh,
                            ).updatedList
                        }
                        // Only remove from the source once the destination has accepted the edit.
                        if (oldIdx >= 0 && oldIdx != targetIdx && updatedList.reminders.any { it.id == reminder.id }) {
                            val oldList = userLists[oldIdx]
                            val remaining = oldList.reminders.filterNot { it.id == reminder.id }
                            userLists[oldIdx] = oldList.copy(reminders = remaining, count = remaining.count { !it.completed })
                        }
                        val resolvedListId = updatedList.id
                        userLists[targetIdx] = updatedList
                        UserListStore.save(context, userLists)
                        PocketBaseShareApi.pushListUpdateAsync(context, updatedList)
                        if (oldIdx >= 0 && oldIdx != targetIdx) {
                            PocketBaseShareApi.pushListUpdateAsync(context, userLists[oldIdx])
                        }
                        val finalReminder = updatedList.reminders.firstOrNull { it.id == reminder.id } ?: reminder
                        val scheduled = ReminderAlarmScheduler.scheduleReminder(context, finalReminder, resolvedListId)
                        if (scheduled) onReminderScheduled(finalReminder, editingReminderPair?.second.takeIf { oldIdx >= 0 })
                    }
                    editingReminderPair = null
                    reminderOpenedFromNotification = false
                },
            )

            BackgroundGuideDialog(pendingGuideUrgent, showNewReminderSheet || notificationSubtask != null) {
                pendingGuideUrgent = null
            }
            LanSyncConfirmDialog()

            val shareListTarget = shareListId?.let { id -> userLists.firstOrNull { it.id == id } }
            ShareListSheet(
                visible = shareListTarget != null,
                list = shareListTarget,
                account = AccountSessionStore.current,
                onDismiss = { shareListId = null },
                onOpenAccountSheet = { showShareAccountSheet = true },
            )
            ShareTemplateSheet(
                visible = shareTemplateTarget != null,
                template = shareTemplateTarget,
                account = AccountSessionStore.current,
                onDismiss = { shareTemplateTarget = null },
                onOpenAccountSheet = { showShareAccountSheet = true },
            )
            JoinSharedListSheet(
                visible = showJoinSharedListSheet,
                account = AccountSessionStore.current,
                onDismiss = { showJoinSharedListSheet = false },
                onJoined = { joinedList ->
                    val existingIdx = userLists.indexOfFirst { it.id == joinedList.id }
                    if (existingIdx >= 0) {
                        userLists[existingIdx] = joinedList
                    } else {
                        userLists.add(joinedList)
                    }
                    UserListStore.save(context, userLists)
                    pendingOpenUserListId = joinedList.id
                },
                onImportedTemplate = { imported ->
                    templates.add(imported)
                    ListTemplateStore.save(context, templates)
                },
                onOpenAccountSheet = { showShareAccountSheet = true },
            )
            AccountSheet(
                visible = showShareAccountSheet,
                account = AccountSessionStore.current,
                onDismiss = { showShareAccountSheet = false },
                onAccountChanged = { AccountSessionStore.current = it },
            )
            editingTemplate?.let { template ->
                TemplateEditorSheet(template,
                    onSave = { updated ->
                        val index = templates.indexOfFirst { it.id == updated.id }
                        if (index >= 0) templates[index] = updated
                        ListTemplateStore.save(context, templates)
                        editingTemplate = null
                    },
                    onCancel = { editingTemplate = null },
                    onDelete = {
                        pendingDeleteTemplate = template
                        editingTemplate = null
                    },
                    onCreateList = { created ->
                        val index = templates.indexOfFirst { it.id == created.id }
                        if (index >= 0) templates[index] = created.copy(name = template.name)
                        ListTemplateStore.save(context, templates)
                        editingTemplate = null
                        createListFromTemplate(created)
                    })
            }
            var retainedTemplate by remember { mutableStateOf<ListTemplate?>(null) }
            pendingDeleteTemplate?.let { retainedTemplate = it }
            AppUpdateDialog()
            NotesPromoDownloadDialog()
            GlasmioAlertDialog(
                visible = pendingDeleteTemplate != null,
                onDismissRequest = { pendingDeleteTemplate = null },
                title = stringResource(R.string.delete_template_title, retainedTemplate?.name.orEmpty()),
                buttons = listOf(
                    GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { pendingDeleteTemplate = null }, GlasmioAlertButtonRole.Cancel),
                    GlasmioAlertButtonSpec(stringResource(R.string.action_delete), {
                        val id = retainedTemplate?.id
                        templates.removeAll { it.id == id }
                        ListTemplateStore.save(context, templates)
                        val detached = userLists.map { if (it.templateId == id) it.copy(templateId = null) else it }
                        userLists.clear()
                        userLists.addAll(detached)
                        UserListStore.save(context, userLists)
                        templateMenuRoute = null
                        pendingDeleteTemplate = null
                    }, GlasmioAlertButtonRole.Destructive),
                ),
            )
            // Retain the selected record while the library animates the alert out.
            var alertList by remember { mutableStateOf<UserList?>(null) }
            pendingDeleteList?.let { alertList = it }
            val item = alertList
            val deleteSelection: (Boolean) -> Unit = { includeChildren ->
                if (item != null) {
                    val removedIds = userLists.filter {
                        it.id == item.id || (includeChildren && item.isGroup && it.parentGroupId == item.id)
                    }.map { it.id }.toSet()
                    val deletedRemindersFromLists = userLists
                        .filter { it.id in removedIds && !it.isGroup }
                        .flatMap { list -> list.reminders.map { list.id to it } }
                    if (deletedRemindersFromLists.isNotEmpty()) {
                        moveRemindersToRecentlyDeleted(deletedRemindersFromLists)
                    }
                    val remaining = userLists.filter { it.id !in removedIds }.map {
                        if (item.isGroup && it.parentGroupId == item.id) it.copy(parentGroupId = null) else it
                    }
                    userLists.clear()
                    userLists.addAll(remaining)
                    if (backStack.lastOrNull()?.removePrefix("user-list:") in removedIds) returnHome()
                    pinnedListIds.removeAll { it in removedIds }
                    smartListPrefs.removeAll { it.id.startsWith("pinned:") && it.id.removePrefix("pinned:") in removedIds }
                    UserListStore.save(context, userLists)
                    UserListStore.savePinnedListIds(context, pinnedListIds)
                    UserListStore.saveSmartListPreferences(context, smartListPrefs)
                }
                pendingDeleteList = null
            }
            GlasmioAlertDialog(
                visible = pendingDeleteList != null,
                onDismissRequest = { pendingDeleteList = null },
                title = stringResource(if (item?.isGroup == true) R.string.delete_group_title else R.string.delete_list_title, item?.name.orEmpty()),
                message = stringResource(if (item?.isGroup == true) R.string.delete_group_message else R.string.delete_list_message),
                buttonLayout = if (item?.isGroup == true) GlasmioAlertButtonLayout.Stacked else GlasmioAlertButtonLayout.SideBySide,
                buttons = if (item?.isGroup == true) listOf(
                    GlasmioAlertButtonSpec(stringResource(R.string.delete_group_only), { deleteSelection(false) }),
                    GlasmioAlertButtonSpec(stringResource(R.string.delete_group_and_lists), { deleteSelection(true) }, GlasmioAlertButtonRole.Destructive),
                    GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { pendingDeleteList = null }, GlasmioAlertButtonRole.Cancel),
                ) else listOf(
                    GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { pendingDeleteList = null }, GlasmioAlertButtonRole.Cancel),
                    GlasmioAlertButtonSpec(stringResource(R.string.action_delete), { deleteSelection(false) }, GlasmioAlertButtonRole.Destructive),
                ),
            )

            val cleanedRenameTag = renameTagInput.text.trim().removePrefix("#").trim()
            fun confirmRenameTag() {
                val target = renamingTagTarget
                if (target != null && cleanedRenameTag.isNotEmpty()) {
                    val (routeKey, oldTag) = target
                    if (!cleanedRenameTag.equals(oldTag, ignoreCase = false)) {
                        val updated = renameTagInLists(userLists, oldTag, cleanedRenameTag)
                        userLists.clear()
                        userLists.addAll(updated)
                        UserListStore.save(context, userLists)
                        updateTagCatalogPrefs(context, oldTag, cleanedRenameTag)
                        dataRevision++
                        tagSelectionMap.keys.toList().forEach { key ->
                            val current = tagSelectionMap[key] ?: return@forEach
                            if (current.any { it.equals(oldTag, ignoreCase = true) }) {
                                tagSelectionMap[key] = current.map {
                                    if (it.equals(oldTag, ignoreCase = true)) cleanedRenameTag else it
                                }.distinctBy { it.lowercase() }
                            }
                        }
                        if (routeKey != null) {
                            tagSelectionMap[routeKey] = listOf(cleanedRenameTag)
                        }
                        renameTagOnComplete?.invoke(cleanedRenameTag)
                    }
                }
                renamingTagTarget = null
                renameTagOnComplete = null
            }
            GlasmioAlertDialog(
                visible = renamingTagTarget != null,
                onDismissRequest = {
                    renamingTagTarget = null
                    renameTagOnComplete = null
                },
                title = stringResource(R.string.tag_action_rename),
                buttons = listOf(
                    GlasmioAlertButtonSpec(
                        stringResource(R.string.action_cancel),
                        {
                            renamingTagTarget = null
                            renameTagOnComplete = null
                        },
                        GlasmioAlertButtonRole.Cancel,
                    ),
                    GlasmioAlertButtonSpec(
                        label = stringResource(R.string.action_done),
                        enabled = cleanedRenameTag.isNotEmpty(),
                        onClick = { confirmRenameTag() },
                    ),
                ),
            ) {
                val renameFocusRequester = remember { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current
                LaunchedEffect(renamingTagTarget) {
                    if (renamingTagTarget != null) {
                        withFrameNanos { }
                        renameFocusRequester.requestFocus()
                        keyboardController?.show()
                    }
                }
                GlasmioAlertFieldGroup {
                    GlasmioAlertTextField(
                        value = renameTagInput,
                        onValueChange = { renameTagInput = it },
                        modifier = Modifier.focusRequester(renameFocusRequester),
                        placeholder = stringResource(R.string.filter_add_tag_hint),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (cleanedRenameTag.isNotEmpty()) confirmRenameTag()
                        }),
                    )
                }
            }

            GlasmioAlertDialog(
                visible = deletingTagTarget != null,
                onDismissRequest = { deletingTagTarget = null },
                title = stringResource(R.string.tag_delete_title, retainedDeleteTag.orEmpty()),
                message = stringResource(R.string.tag_delete_message),
                buttons = listOf(
                    GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { deletingTagTarget = null }, GlasmioAlertButtonRole.Cancel),
                    GlasmioAlertButtonSpec(
                        label = stringResource(R.string.action_delete),
                        role = GlasmioAlertButtonRole.Destructive,
                        onClick = {
                            val target = deletingTagTarget
                            if (target != null) {
                                val (routeKey, tagToDelete) = target
                                val updated = deleteTagFromLists(userLists, tagToDelete)
                                userLists.clear()
                                userLists.addAll(updated)
                                UserListStore.save(context, userLists)
                                updateTagCatalogPrefs(context, tagToDelete, null)
                                dataRevision++
                                val remainingTags = collectReminderTags(updated)
                                if (remainingTags.isEmpty()) {
                                    tagSelectionMap.remove(routeKey)
                                    if (!isTabletAdaptive && backStack.lastOrNull() == routeKey) {
                                        returnHome()
                                    } else {
                                        tagSelectionMap[routeKey] = emptyList()
                                    }
                                } else {
                                    tagSelectionMap[routeKey] = emptyList()
                                }
                            }
                            deletingTagTarget = null
                        },
                    ),
                ),
            )
        }
        }
    }
}

internal class TodoHeaderEntry {
    var scrollState by mutableStateOf<GlasmioHeaderScrollState?>(null)
}

private val LocalFloatingBottomControlsVisible = staticCompositionLocalOf { false }

internal val LocalTodoHeaderEntry = staticCompositionLocalOf<TodoHeaderEntry> {
    error("Missing Todo header entry")
}

@Composable
private fun ReminderAddButton(
    color: Color,
    iconTint: Color = Color.White,
    pixel: ReminderPixelColors? = null,
    description: String? = null,
    inSidebarDock: Boolean = false,
    onAdd: () -> Unit = {},
) {
    val addDescription = description ?: stringResource(R.string.action_new_reminder)
    val safeSides = if (inSidebarDock) WindowInsetsSides.Bottom else (WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
    val endPadding = if (inSidebarDock) 12.dp else 20.dp
    Box(
        modifier = Modifier
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.displayCutout)
                    .only(safeSides)
            )
            // 46dp button, 3dp extra bottom padding keeps it centred on the 52dp nav bar.
            .padding(end = endPadding, bottom = 23.dp),
    ) {
        if (pixel != null) {
            PixelAddButton(color, iconTint, addDescription, onAdd, pixel)
            return@Box
        }
        GlasmioIconButton(
            onClick = onAdd,
            navigationSurfaceColor = color,
            emphasis = GlassEmphasis.Prominent,
            size = 46.dp,
        ) {
            SfIcon(
                systemName = "plus",
                contentDescription = addDescription,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}


@OptIn(ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun TodoHomeScreen(
    cards: List<SmartListData>,
    allCards: List<SmartListData>,
    smartListPrefs: List<SmartListPreference>,
    userLists: List<UserList>,
    pinnedListIds: List<String>,
    isHomeActive: Boolean,
    highlightedUserListId: String?,
    onOpenSmartList: (String) -> Unit,
    onHideSmartList: (String) -> Unit,
    homeAdjust: HomeAdjustState = remember { HomeAdjustState() },
    hiddenSmartIds: List<String> = emptyList(),
    onEnterAdjust: () -> Unit = {},
    activeSmartCardMenu: MutableState<String?>,
    cardBoundsMap: MutableMap<String, androidx.compose.ui.geometry.Rect>,
    onOpenUserList: (String) -> Unit,
    pageBackgroundColor: Color,
    isSearchActive: Boolean,
    onDismissSearch: () -> Unit,
    onOpenSearch: () -> Unit,
    isEditingLists: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    homeOverscrollY: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    onStartEditLists: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenWidgets: () -> Unit = {},
    onStopEditLists: () -> Unit,
    onToggleSmartListVisibility: (String) -> Unit,
    onHideSmartRow: (String) -> Unit = {},
    onReorderSmartLists: (List<SmartListPreference>) -> Unit,
    onEditUserLists: (List<UserList>) -> Unit,
    onReorderUserLists: (List<UserList>) -> Unit,
    onCreateGroupFromLists: (UserList, UserList) -> Unit,
    onDeleteUserList: (UserList) -> Unit,
    onPinUserList: (UserList) -> Unit,
    onPinUserListAt: (UserList, Int) -> Unit,
    onUnpinUserList: (String) -> Unit,
    onInfoUserList: (UserList) -> Unit,
    recentlyDeletedCount: Int = 0,
    onOpenRecentlyDeleted: () -> Unit = {},
    allTags: List<String> = emptyList(),
    selectedTags: List<String> = emptyList(),
    onOpenTag: (String?) -> Unit = {},
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    moreMenuAnchor: GlasmioMenuAnchorState,
    isSidebarMode: Boolean = false,
    onCommitAdjust: () -> Unit = {},
    onCancelAdjust: () -> Unit = {},
    selectedRoute: String? = null,
    onToggleSidebar: () -> Unit = {},
    onOpenNewList: () -> Unit = {},
    onOpenNewGroup: () -> Unit = {},
    onOpenJoinSharedList: () -> Unit = {},
    onEditReminder: (String, ListReminder, Boolean) -> Unit = { _, _, _ -> },
) {
        val activeSelectedListId = selectedRoute?.let { route ->
            when {
                route.startsWith("user-list:") -> route.removePrefix("user-list:")
                route.startsWith("group:") -> route.removePrefix("group:")
                route == "recently-deleted" -> "recently-deleted"
                else -> null
            }
        }
        val effectiveHighlightedUserListId = highlightedUserListId ?: activeSelectedListId
        BackHandler(enabled = isEditingLists) {
            onStopEditLists()
        }
        val colors = GlasmioTheme.colors
        val density = LocalDensity.current
        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current

        // 滚动状态

        // 搜索状态
        var searchQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue())
        }

        // 焦点与键盘控制
        val focusRequester = remember { FocusRequester() }
        val imeInsets = WindowInsets.ime
        val isImeVisible by remember(imeInsets, density) {
            derivedStateOf { imeInsets.getBottom(density) > 0 }
        }

        // 软键盘主动收起时光标自动清除
        var wasImeVisible by remember { mutableStateOf(false) }
        LaunchedEffect(isImeVisible) {
            if (wasImeVisible && !isImeVisible && isSearchActive) {
                focusManager.clearFocus()
            }
            wasImeVisible = isImeVisible
        }

        // 延迟 0.05 秒弹出键盘，确保搜索控件先稳定在最底部
        LaunchedEffect(isSearchActive) {
            if (isSearchActive) {
                delay(50)
                focusRequester.requestFocus()
                keyboard?.show()
            } else {
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }

        fun dismissSearch() {
            focusManager.clearFocus()
            keyboard?.hide()
            onDismissSearch()
            searchQuery = TextFieldValue()
        }

        BackHandler(enabled = isSearchActive) {
            dismissSearch()
        }

        var editAfterMenuCloses by remember { mutableStateOf(false) }
        var aboutAfterMenuCloses by remember { mutableStateOf(false) }
        var syncAfterMenuCloses by remember { mutableStateOf(false) }
        var widgetsAfterMenuCloses by remember { mutableStateOf(false) }
        var activeSwipeId by remember { mutableStateOf<String?>(null) }
        var editPinTarget by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        val swipeDragging = remember { mutableStateOf(false) }
        val editDragPosition = remember { mutableStateOf<Offset?>(null) }
        val editCrossDrag = remember { EditCrossDragState() }
        val homeListDrag = remember { HomeListDrag() }
        val swipeBounds = remember { mutableMapOf<String, androidx.compose.ui.geometry.Rect>() }
        val homeBounds = remember {
            object {
                var origin = Offset.Zero
                var viewport = androidx.compose.ui.geometry.Rect.Zero
            }
        }
        LaunchedEffect(isEditingLists, isSearchActive, activeSmartCardMenu.value, isHomeActive, menuExpanded) {
            if (isEditingLists || isSearchActive || activeSmartCardMenu.value != null || !isHomeActive || menuExpanded) {
                activeSwipeId = null
            }
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        var myListsOrder by remember { mutableStateOf(UserListStore.loadMyListsOrder(context)) }
        val unpinnedUserLists = userLists.filter { it.id !in pinnedListIds }
        // Smart lists taken off the card grid live in My Lists, and can be reordered alongside the user's own lists.
        val gridIds = cards.map { it.id }.toSet()
        val myListSmartRows = smartListPrefs.filter { it.id in BuiltInSmartGlyphIds && it.id !in gridIds && it.id !in hiddenSmartIds }
            .mapNotNull { pref -> allCards.firstOrNull { it.id == pref.id } }
        val myListDragItems = remember(myListsOrder, myListSmartRows, unpinnedUserLists) {
            mergeMyListsDragItems(myListsOrder, myListSmartRows, unpinnedUserLists)
        }
        SideEffect {
            homeListDrag.items = myListDragItems
            homeListDrag.onReorder = { reordered ->
                val nextOrder = reordered.filter { it.parentGroupId == null }.map { it.id }
                myListsOrder = nextOrder
                UserListStore.saveMyListsOrder(context, nextOrder)
                onReorderUserLists(reordered.filterNot { it.id.startsWith("smart-row:") })
            }
            homeListDrag.onCreate = onCreateGroupFromLists
        }

        // 顶部工具栏高度（状态栏 + 导航栏高度），首帧 WindowInsets 尚未分发时用系统 status_bar_height 兜底，避免内容先出现在状态栏再跳下
        val fallbackStatusBarHeight = remember(context, density) {
            val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (resId > 0) with(density) { context.resources.getDimensionPixelSize(resId).toDp() } else 24.dp
        }
        val headerInsets = WindowInsets.statusBars.union(WindowInsets.captionBar)
            .union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
        val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val statusBarTop = headerInsets.asPaddingValues().calculateTopPadding().let {
            if (it > 0.dp || isLandscape) it else fallbackStatusBarHeight
        }
        val toolbarHeight = statusBarTop + 62.dp
        LaunchedEffect(swipeDragging.value, isEditingLists) {
            if (swipeDragging.value) {
                while (true) {
                    withFrameNanos { }
                    val point = (if (isEditingLists) editDragPosition.value else homeListDrag.point.takeIf { homeListDrag.id != null && !homeListDrag.settling }) ?: continue
                    val topEdge = with(density) { 72.dp.toPx() }
                    val bottomEdge = with(density) { 88.dp.toPx() }
                    val top = homeBounds.viewport.top + with(density) { toolbarHeight.toPx() }
                    val topProbe = if (!isEditingLists && homeListDrag.id != null) minOf(point.y, point.y - homeListDrag.grab.y) else point.y
                    val bottomProbe = if (!isEditingLists && homeListDrag.id != null) maxOf(point.y, point.y - homeListDrag.grab.y + homeListDrag.origin.height) else point.y
                    val delta = when {
                        topProbe < top + topEdge -> -((top + topEdge - topProbe) / topEdge).coerceIn(0f, 1f)
                        bottomProbe > homeBounds.viewport.bottom - bottomEdge -> ((bottomProbe - homeBounds.viewport.bottom + bottomEdge) / bottomEdge).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    if (delta != 0f) {
                        val scrolled = listState.scrollBy(delta * with(density) { 10.dp.toPx() })
                        if (!isEditingLists && homeListDrag.id != null && scrolled != 0f) {
                            homeListDrag.bounds = homeListDrag.bounds.mapValues { (_, rect) -> rect.translate(Offset(0f, -scrolled)) }
                            homeListDrag.move(point)
                        }
                    }
                }
            }
        }

        // 主内容与顶部栏联动上移动画：
        // 搜索激活时，主内容整体向上平移 62.dp（仅工具栏本身的高度），停在状态栏下方，不进入状态栏区域
        val animatedContentOffsetY by animateDpAsState(
            targetValue = if (isSearchActive) (-62).dp else 0.dp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "searchContentOffset"
        )
        val contentOffsetY = if (isSearchActive) animatedContentOffsetY else 0.dp

        val pageBackdrop = rememberLayerBackdrop()
        val homeEdgeProgressState = rememberGlasmioHeaderScrollEdgeState(listState)
        val homeScope = rememberCoroutineScope()
        val homeBlurDistancePx = with(density) { 24.dp.toPx() }
        val homeOverscrollConnection = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPreScroll(
                    available: androidx.compose.ui.geometry.Offset,
                    source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                ): androidx.compose.ui.geometry.Offset {
                    if (activeSmartCardMenu.value == null &&
                        source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput &&
                        homeOverscrollY.value < 0f &&
                        available.y > 0f
                    ) {
                        val next = (homeOverscrollY.value + available.y).coerceAtMost(0f)
                        val consumedY = next - homeOverscrollY.value
                        homeScope.launch { homeOverscrollY.snapTo(next) }
                        return androidx.compose.ui.geometry.Offset(0f, consumedY)
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }

                override fun onPostScroll(
                    consumed: androidx.compose.ui.geometry.Offset,
                    available: androidx.compose.ui.geometry.Offset,
                    source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                ): androidx.compose.ui.geometry.Offset {
                    if (activeSmartCardMenu.value == null &&
                        source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput &&
                        available.y < 0f
                    ) {
                        val distance = -homeOverscrollY.value
                        val resistance = 0.55f / (1f + distance / 260f)
                        val next = (homeOverscrollY.value + available.y * resistance).coerceAtMost(0f)
                        homeScope.launch { homeOverscrollY.snapTo(next) }
                        return androidx.compose.ui.geometry.Offset(0f, available.y)
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }

                override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                    if (activeSmartCardMenu.value == null && homeOverscrollY.value < 0f) {
                        homeScope.launch {
                            homeOverscrollY.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                            )
                        }
                        return available
                    }
                    return androidx.compose.ui.unit.Velocity.Zero
                }

                override suspend fun onPostFling(
                    consumed: androidx.compose.ui.unit.Velocity,
                    available: androidx.compose.ui.unit.Velocity,
                ): androidx.compose.ui.unit.Velocity {
                    if (activeSmartCardMenu.value == null && homeOverscrollY.value < 0f) {
                        homeScope.launch {
                            homeOverscrollY.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                            )
                        }
                        return available
                    }
                    return androidx.compose.ui.unit.Velocity.Zero
                }
            }
        }
        val homeListMenu = LocalUserListMenu.current
        val homeMultiTouch = remember { mutableStateOf(false) }
        LaunchedEffect(activeSmartCardMenu.value, homeListMenu?.value) {
            if (activeSmartCardMenu.value != null || homeListMenu?.value != null) listState.stopScroll()
        }
        val contentPadding = PaddingValues(
            start = 0.dp,
            top = toolbarHeight + 16.dp,
            end = 0.dp,
            // Leave space for the add button and search controls.
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                if (isSidebarMode) 88.dp else 140.dp
        )

        val rootReminderDrag = LocalReminderListDrag.current
        val rootReminderDragLock = LocalListSwipeDragging.current
        SideEffect {
            if (rootReminderDrag != null) {
                val nonGroupIds = userLists.filter { it.acceptsReminders }.map { it.id }.toSet()
                rootReminderDrag.homeDropTargets = swipeBounds.filterKeys { it in nonGroupIds }
                rootReminderDrag.onDropToHomeList = { targetListId ->
                    val moving = rootReminderDrag.movingEntry
                    val srcId = rootReminderDrag.sourceListId
                    if (moving != null && srcId in nonGroupIds && srcId != targetListId && targetListId in nonGroupIds) {
                        if (moving is ReminderDragEntry.SectionHeader) {
                            val srcList = userLists.firstOrNull { it.id == srcId }
                            val movingSection = srcList?.sections?.firstOrNull { it.id == moving.sectionId }
                            if (movingSection != null) {
                                val movedReminders = srcList.reminders.filter { it.sectionId == movingSection.id }
                                val nextLists = userLists.map { list ->
                                    when (list.id) {
                                        srcId -> {
                                            val remaining = list.reminders.filterNot { it.sectionId == movingSection.id }
                                            list.copy(
                                                sections = list.sections.filterNot { it.id == movingSection.id },
                                                reminders = remaining,
                                                count = remaining.count { !it.completed },
                                            )
                                        }
                                        targetListId -> {
                                            val nextSections = if (list.sections.any { it.id == movingSection.id }) {
                                                list.sections
                                            } else {
                                                list.sections + movingSection
                                            }
                                            val updated = list.reminders + movedReminders
                                            list.copy(
                                                sections = nextSections,
                                                reminders = updated,
                                                count = updated.count { !it.completed },
                                            )
                                        }
                                        else -> list
                                    }
                                }
                                onEditUserLists(nextLists)
                            }
                        } else {
                            val movedRem = when (moving) {
                                is ReminderDragEntry.MainTask -> moving.reminder.copy(sectionId = null)
                                is ReminderDragEntry.SubTask -> (moving.subtask.details ?: ListReminder(
                                    id = moving.subtask.id,
                                    title = moving.subtask.title,
                                    completed = moving.subtask.completed,
                                )).copy(
                                    id = moving.subtask.id,
                                    title = moving.subtask.title,
                                    completed = moving.subtask.completed,
                                    sectionId = null,
                                    subtasks = emptyList(),
                                )
                                is ReminderDragEntry.SectionHeader -> null
                            }
                            if (movedRem != null) {
                                val nextLists = userLists.map { list ->
                                    when (list.id) {
                                        srcId -> {
                                            val remaining = when (moving) {
                                                is ReminderDragEntry.MainTask -> list.reminders.filterNot { it.id == moving.reminder.id }
                                                is ReminderDragEntry.SubTask -> list.reminders.map { r ->
                                                    if (r.id == moving.parentId) r.copy(subtasks = r.subtasks.filterNot { it.id == moving.subtask.id }) else r
                                                }
                                                else -> list.reminders
                                            }
                                            list.copy(reminders = remaining, count = remaining.count { !it.completed })
                                        }
                                        targetListId -> {
                                            val updated = list.reminders + movedRem
                                            list.copy(reminders = updated, count = updated.count { !it.completed })
                                        }
                                        else -> list
                                    }
                                }
                                onEditUserLists(nextLists)
                            }
                        }
                    }
                }
            }
        }
        DisposableEffect(rootReminderDrag) {
            onDispose {
                rootReminderDrag?.homeDropTargets = emptyMap()
            }
        }
        val homeBlurProgress: () -> Float = {
            if (isSearchActive) 0f
            else maxOf(
                homeEdgeProgressState.value,
                (-homeOverscrollY.value / homeBlurDistancePx).coerceIn(0f, 1f),
            )
        }
        val homeBlurActive by remember {
            derivedStateOf { homeBlurProgress().coerceIn(0f, 1f) > 0f }
        }
        // Closing keeps rendering the popup until onClosed, even after expanded
        // becomes false. Keep the same backdrop alive through that animation.
        var retainHomeMenuBackdrop by remember { mutableStateOf(false) }
        LaunchedEffect(menuExpanded) {
            if (menuExpanded) retainHomeMenuBackdrop = true
        }
        val homeMenuVisible = menuExpanded || retainHomeMenuBackdrop
        val needsHomeBackdrop = !isSidebarMode || homeBlurActive || homeMenuVisible
        val sidebarParentBackdrop = LocalGlassBackdrop.current
        val activeHomeBackdrop = if (isSidebarMode) {
            if (homeBlurActive || homeMenuVisible) {
                io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop(sidebarParentBackdrop, pageBackdrop)
            } else {
                sidebarParentBackdrop
            }
        } else {
            pageBackdrop
        }
        GlasmioBackdropProvider(activeHomeBackdrop) {
            CompositionLocalProvider(
                LocalActiveSmartCardMenu provides activeSmartCardMenu,
                LocalHomeMultiTouch provides homeMultiTouch,
                LocalListSwipeDragging provides swipeDragging,
                LocalListSwipeBounds provides swipeBounds,
                LocalListEditDragPosition provides editDragPosition,
                LocalEditCrossDrag provides editCrossDrag,
                LocalHomeListDrag provides if (isEditingLists) null else homeListDrag,
            ) {
                Box(Modifier.fillMaxSize().background(pageBackgroundColor)
                    .onGloballyPositioned {
                        homeBounds.origin = it.positionInRoot()
                        homeBounds.viewport = it.boundsInRoot()
                    }
                    .pointerInput(rootReminderDrag) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            homeMultiTouch.value = false
                            val active = activeSwipeId
                            if (active != null && swipeBounds[active]?.contains(down.position + homeBounds.origin) != true) {
                                activeSwipeId = null
                            }
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.count { it.pressed && it.id != rootReminderDrag?.activePointerId } > 1) {
                                    homeMultiTouch.value = true
                                }
                            } while (event.changes.any { it.pressed })
                            homeMultiTouch.value = false
                        }
                    }
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null) { activeSwipeId = null }) {
                    // 1. 底层：页面主体与滚动列表（侧边栏内禁用二次水平安全区缩进，避免与 GlasmioSidebar 叠加挖孔边距）
                    CompositionLocalProvider(
                        io.github.neoruaa.glasmio.core.LocalGlasmioHorizontalSafeAreaEnabled provides !isSidebarMode,
                    ) {
                    GlasmioPageBody(
                        contentPadding = contentPadding,
                        topBarBlurProgress = { 0f },
                        modifier = Modifier.fillMaxSize(),
                        backgroundColor = pageBackgroundColor,
                        backdrop = pageBackdrop,
                        captureBackdrop = needsHomeBackdrop,
                    ) { innerPadding ->
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val homeHorizontalPadding = if (isSidebarMode || maxWidth < 360.dp) 12.dp else 20.dp
                            val smartColumns = when {
                                isSidebarMode -> if (maxWidth < 180.dp) 1 else 2
                                maxWidth < 320.dp -> 1
                                maxWidth < 540.dp -> 2
                                else -> 3
                            }
                            val myListsColumns = if (!isSidebarMode && maxWidth >= 540.dp) 2 else 1
                            val cardWidth = with(density) {
                                val usableWidth = maxWidth.roundToPx() - 2 * homeHorizontalPadding.roundToPx() -
                                    8.dp.roundToPx() * (smartColumns - 1)
                                (usableWidth.coerceAtLeast(0) / smartColumns).toDp()
                            }

                            LazyColumn(
                                state = listState,
                                flingBehavior = rememberIosFlingBehavior(),
                                userScrollEnabled = activeSmartCardMenu.value == null && homeListMenu?.value == null && !swipeDragging.value,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(homeOverscrollConnection)
                                    .offset { IntOffset(0, contentOffsetY.roundToPx() + homeOverscrollY.value.toInt()) },
                                contentPadding = innerPadding,
                                verticalArrangement = Arrangement.Top
                            ) {
                                // 快捷选项区域：正常模式为彩色卡片网格，编辑模式为纵向可排序列表
                                item(key = "smart-lists-section") {
                                    val editSpring = remember {
                                        spring<androidx.compose.ui.unit.IntSize>(
                                            dampingRatio = 0.75f,
                                            stiffness = 228.125102f,
                                        )
                                    }
                                    val fadeSpring = remember {
                                        spring<Float>(
                                            dampingRatio = 0.75f,
                                            stiffness = 228.125102f,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateContentSize(animationSpec = editSpring)
                                    ) {
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = !isEditingLists,
                                            enter = fadeIn(fadeSpring),
                                            exit = fadeOut(fadeSpring),
                                        ) {
                                            HomeCardsArea(
                                                cards = cards,
                                                hiddenCards = hiddenSmartIds.mapNotNull { id -> allCards.firstOrNull { it.id == id } },
                                                adjust = homeAdjust,
                                                horizontalPadding = homeHorizontalPadding,
                                                scrollLock = swipeDragging,
                                                menuOpenId = activeSmartCardMenu.value,
                                                isSelected = { card ->
                                                    isSidebarMode && (
                                                        selectedRoute == "detail:${card.id}" ||
                                                            (card.id.startsWith("pinned:") && selectedRoute == "user-list:${card.id.removePrefix("pinned:")}")
                                                        )
                                                },
                                                onOpen = { id -> activeSwipeId = null; onOpenSmartList(id) },
                                                onEnterAdjust = onEnterAdjust,
                                                onOpenMenu = { id -> activeSmartCardMenu.value = id },
                                                onBoundsChanged = { id, bounds -> cardBoundsMap[id] = bounds },
                                            )
                                        }

                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = isEditingLists,
                                            enter = fadeIn(fadeSpring),
                                            exit = fadeOut(fadeSpring),
                                        ) {
                                            val editItems = remember(smartListPrefs.toList(), allCards) {
                                                smartListPrefs.mapNotNull { pref ->
                                                    allCards.firstOrNull { it.id == pref.id }?.let { data ->
                                                        SmartListEditItem(data = data, isVisible = pref.isVisible)
                                                    }
                                                }
                                            }
                                            SmartListsEditGroup(
                                                items = editItems,
                                                onToggleVisibility = onToggleSmartListVisibility,
                                                onReorder = { reordered ->
                                                    onReorderSmartLists(
                                                        reordered.map { SmartListPreference(it.data.id, it.isVisible) }
                                                    )
                                                },
                                                onUnpin = onUnpinUserList,
                                                onUnpinAt = { id, position, hoveredListId ->
                                                    val moved = userLists.firstOrNull { it.id == id }
                                                    if (moved != null) {
                                                        val hovered = hoveredListId?.let { hId ->
                                                            unpinnedUserLists.firstOrNull { it.id == hId && it.id != id }
                                                        }
                                                        if (hovered != null && !hovered.isGroup) {
                                                            onUnpinUserList(id)
                                                            onCreateGroupFromLists(moved, hovered)
                                                        } else if (hovered != null && hovered.isGroup) {
                                                            val rows = unpinnedUserLists.toMutableList()
                                                            val groupIndex = rows.indexOfFirst { it.id == hovered.id }
                                                            val insertIndex = (groupIndex + 1).coerceIn(0, rows.size)
                                                            rows.add(insertIndex, moved.copy(parentGroupId = hovered.id))
                                                            onUnpinUserList(id)
                                                            onReorderUserLists(rows)
                                                        } else {
                                                            val rows = unpinnedUserLists.toMutableList()
                                                            val index = position.coerceIn(0, rows.size)
                                                            val previous = rows.getOrNull(index - 1)
                                                            val previousParent = if (previous?.isGroup == true) previous.id else previous?.parentGroupId
                                                            val parent = previousParent.takeIf { it == moved.parentGroupId }
                                                            rows.add(index, moved.copy(parentGroupId = parent))
                                                            onUnpinUserList(id)
                                                            onReorderUserLists(rows)
                                                        }
                                                    }
                                                },
                                                onPinnedInfo = { id -> userLists.firstOrNull { it.id == id }?.let(onInfoUserList) },
                                                modifier = Modifier.padding(horizontal = 20.dp)
                                                    .onGloballyPositioned { editPinTarget = it.boundsInRoot(); editCrossDrag.smartBounds = editPinTarget },
                                            )
                                        }
                                    }
                                }

                                // 间距 24dp
                                item(key = "space-before-my-lists") {
                                    Spacer(Modifier.height(24.dp))
                                }

                                // 我的列表标题（与卡片内左侧图标对齐：20dp + 16dp = 36dp）
                                item(key = "my-lists-header") {
                                    ReminderPixelTitle(stringResource(R.string.section_my_lists), colors.content, IosTypography.title2.fontSize, Modifier.padding(horizontal = 36.dp)) {
                                    Text(
                                        text = stringResource(R.string.section_my_lists),
                                        style = IosTypography.title2.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = colors.content
                                        ),
                                        modifier = Modifier.padding(horizontal = 36.dp)
                                    )
                                    }
                                }

                                // 间距 10dp
                                item(key = "space-before-my-lists-container") {
                                    Spacer(Modifier.height(10.dp))
                                }

                                // A Compose layout has a finite maximum height. Large iCloud
                                // collections must be separate lazy items so the bottom rows
                                // remain inside their parent's hit-test bounds.
                                val orderedHomeRows = mergeMyListsDisplayRows(
                                    myListsOrder, myListSmartRows,
                                    unpinnedUserLists.filter { it.parentGroupId == null },
                                )
                                val splitHomeLists = !isEditingLists && myListsColumns == 1 && orderedHomeRows.size > 60
                                if (splitHomeLists) {
                                    val chunks = orderedHomeRows.chunked(40)
                                    items(chunks.size, key = { index -> "my-lists-part-$index" }) { index ->
                                        val rows = chunks[index]
                                        val roots = rows.filterIsInstance<UserList>()
                                        val rootIds = roots.mapTo(HashSet()) { it.id }
                                        val children = unpinnedUserLists.filter { it.parentGroupId in rootIds }
                                        val smart = rows.filterIsInstance<SmartListData>()
                                        val order = rows.map {
                                            when (it) {
                                                is UserList -> it.id
                                                is SmartListData -> "smart-row:${it.id}"
                                                else -> ""
                                            }
                                        }
                                        UserListsGroupedCard(
                                            items = roots + children,
                                            allItems = userLists,
                                            firstSegment = index == 0,
                                            lastSegment = index == chunks.lastIndex,
                                            previousSegmentLastId = chunks.getOrNull(index - 1)?.lastOrNull()?.let {
                                                when (it) {
                                                    is UserList -> it.id
                                                    is SmartListData -> "smart-row:${it.id}"
                                                    else -> null
                                                }
                                            },
                                            smartRows = smart,
                                            rowOrder = order,
                                            onOpenSmart = { activeSwipeId = null; onOpenSmartList(it) },
                                            onPinSmart = { activeSwipeId = null; onToggleSmartListVisibility(it) },
                                            onHideSmart = { activeSwipeId = null; onHideSmartRow(it) },
                                            highlightedUserListId = effectiveHighlightedUserListId,
                                            onOpenUserList = { activeSwipeId = null; onOpenUserList(it) },
                                            activeSwipeId = activeSwipeId,
                                            onActiveSwipeChange = { activeSwipeId = it },
                                            onPin = onPinUserList,
                                            onInfo = onInfoUserList,
                                            onDelete = onDeleteUserList,
                                            swipeEnabled = activeSmartCardMenu.value == null,
                                            recentlyDeletedCount = if (index == chunks.lastIndex) recentlyDeletedCount else 0,
                                            onOpenRecentlyDeleted = onOpenRecentlyDeleted,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = homeHorizontalPadding),
                                        )
                                    }
                                }
                                // 我的列表容器：正常模式 vs 编辑模式平滑过渡
                                if (!splitHomeLists) item(key = "my-lists-container") {
                                    val fadeSpring = remember {
                                        spring<Float>(dampingRatio = 0.75f, stiffness = 228.125102f)
                                    }
                                    AnimatedContent(
                                        targetState = isEditingLists,
                                        modifier = Modifier.fillMaxWidth(),
                                        transitionSpec = { (fadeIn(fadeSpring) togetherWith fadeOut(fadeSpring))
                                            // Animate only the edit-mode transition. The group rows
                                            // animate their own height; do not add animateContentSize
                                            // around them or clip content during this transition.
                                            .using(SizeTransform(clip = false) { _, _ ->
                                                spring(dampingRatio = .86f, stiffness = 380f)
                                            }) },
                                        label = "MyListsEditTransition",
                                    ) { editing ->
                                        if (editing) {
                                            UserListsEditGroup(
                                                items = unpinnedUserLists,
                                                onDelete = onDeleteUserList,
                                                onInfo = onInfoUserList,
                                                onReorder = onReorderUserLists,
                                                onPin = onPinUserListAt,
                                                onCreateGroup = onCreateGroupFromLists,
                                                pinTarget = editPinTarget,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = homeHorizontalPadding),
                                            )
                                        } else if (myListsColumns == 1) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = homeHorizontalPadding)
                                            ) {
                                                UserListsGroupedCard(
                                                    items = unpinnedUserLists,
                                                    allItems = userLists,
                                                    smartRows = myListSmartRows,
                                                    rowOrder = myListsOrder,
                                                    onOpenSmart = { activeSwipeId = null; onOpenSmartList(it) },
                                                    onPinSmart = { activeSwipeId = null; onToggleSmartListVisibility(it) },
                                                    onHideSmart = { activeSwipeId = null; onHideSmartRow(it) },
                                                    highlightedUserListId = effectiveHighlightedUserListId,
                                                    onOpenUserList = { activeSwipeId = null; onOpenUserList(it) },
                                                    activeSwipeId = activeSwipeId,
                                                    onActiveSwipeChange = { activeSwipeId = it },
                                                    onPin = onPinUserList,
                                                    onInfo = onInfoUserList,
                                                    onDelete = onDeleteUserList,
                                                    swipeEnabled = activeSmartCardMenu.value == null,
                                                    recentlyDeletedCount = recentlyDeletedCount,
                                                    onOpenRecentlyDeleted = onOpenRecentlyDeleted,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        } else {
                                            val roots = unpinnedUserLists.filter { it.parentGroupId == null }
                                            val leftIds = roots.filterIndexed { index, _ -> index % 2 == 0 }.map { it.id }.toSet()
                                            val leftLists = unpinnedUserLists.filter { (it.parentGroupId ?: it.id) in leftIds }
                                            val rightLists = unpinnedUserLists.filter { (it.parentGroupId ?: it.id) !in leftIds }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 20.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                UserListsGroupedCard(
                                                    items = leftLists,
                                                    allItems = userLists,
                                                    smartRows = myListSmartRows,
                                                    rowOrder = myListsOrder,
                                                    onOpenSmart = { activeSwipeId = null; onOpenSmartList(it) },
                                                    onPinSmart = { activeSwipeId = null; onToggleSmartListVisibility(it) },
                                                    onHideSmart = { activeSwipeId = null; onHideSmartRow(it) },
                                                    highlightedUserListId = effectiveHighlightedUserListId,
                                                    onOpenUserList = { activeSwipeId = null; onOpenUserList(it) },
                                                    activeSwipeId = activeSwipeId,
                                                    onActiveSwipeChange = { activeSwipeId = it },
                                                    onPin = onPinUserList,
                                                    onInfo = onInfoUserList,
                                                    onDelete = onDeleteUserList,
                                                    swipeEnabled = activeSmartCardMenu.value == null,
                                                    recentlyDeletedCount = if (rightLists.isEmpty()) recentlyDeletedCount else 0,
                                                    onOpenRecentlyDeleted = onOpenRecentlyDeleted,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (rightLists.isNotEmpty()) {
                                                    UserListsGroupedCard(
                                                        items = rightLists,
                                                        allItems = userLists,
                                                        highlightedUserListId = effectiveHighlightedUserListId,
                                                        onOpenUserList = { activeSwipeId = null; onOpenUserList(it) },
                                                        activeSwipeId = activeSwipeId,
                                                        onActiveSwipeChange = { activeSwipeId = it },
                                                        onPin = onPinUserList,
                                                        onInfo = onInfoUserList,
                                                        onDelete = onDeleteUserList,
                                                        swipeEnabled = activeSmartCardMenu.value == null,
                                                        recentlyDeletedCount = recentlyDeletedCount,
                                                        onOpenRecentlyDeleted = onOpenRecentlyDeleted,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                } else {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }

                                if (!isEditingLists && allTags.isNotEmpty()) {
                                    item(key = "space-before-tags") {
                                        Spacer(Modifier.height(24.dp))
                                    }
                                    item(key = "tags-section") {
                                        var tagsCollapsed by rememberSaveable { mutableStateOf(false) }
                                        val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
                                            targetValue = if (tagsCollapsed) -90f else 0f,
                                            label = "homeTagsChevron",
                                        )
                                        val tagsShape = remember { ContinuousRoundedRectangle(18.dp) }
                                        val activeSelectedTagRoute = selectedRoute?.takeIf { it.startsWith("tag:") }
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                    ) { tagsCollapsed = !tagsCollapsed }
                                                    .padding(start = homeHorizontalPadding + 16.dp, end = homeHorizontalPadding + 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                ReminderPixelTitle(stringResource(R.string.filter_tags), colors.content, IosTypography.title2.fontSize) {
                                                Text(
                                                    text = stringResource(R.string.filter_tags),
                                                    style = IosTypography.title2.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.content,
                                                    ),
                                                )
                                                }
                                                SfIcon(
                                                    systemName = "chevron.down",
                                                    contentDescription = null,
                                                    tint = colors.secondaryContent,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .graphicsLayer { rotationZ = chevronRotation },
                                                )
                                            }
                                            AnimatedVisibility(
                                                visible = !tagsCollapsed,
                                                enter = expandVertically() + fadeIn(),
                                                exit = shrinkVertically() + fadeOut(),
                                            ) {
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    Spacer(Modifier.height(10.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = homeHorizontalPadding),
                                                    ) {
                                                        Box {
                                                        GlasmioGroupedList(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .reminderGroupedCard(
                                                                    Modifier
                                                                        .cardClip(tagsShape)
                                                                        .homeCardBackground(
                                                                            shape = tagsShape,
                                                                            color = if (colors.isDark) Color(0xFF3A3A3C) else colors.elevatedBackground,
                                                                        ),
                                                                ),
                                                            framed = false,
                                                        ) {
                                                            FlowRow(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                                            ) {
                                                                TagPillChip(
                                                                    label = stringResource(R.string.tags_all),
                                                                    selected = isSidebarMode && activeSelectedTagRoute != null && selectedTags.isEmpty(),
                                                                    onCardSurface = true,
                                                                    onClick = { activeSwipeId = null; onOpenTag(null) },
                                                                )
                                                                allTags.forEach { tag ->
                                                                    TagPillChip(
                                                                        label = "#$tag",
                                                                        selected = isSidebarMode && activeSelectedTagRoute != null && selectedTags.any { it.equals(tag, ignoreCase = true) },
                                                                        onCardSurface = true,
                                                                        onClick = { activeSwipeId = null; onOpenTag(tag) },
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                            }
                        }
                    }
                    }

                // 状态栏区域渐进模糊遮罩（仅覆盖状态栏区域，不包含工具栏）
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerInsets.asPaddingValues().calculateTopPadding() + 24.dp)
                        .align(Alignment.TopCenter)
                        .progressiveBlurBackdrop(
                            backdrop = pageBackdrop,
                            active = homeBlurActive,
                            alpha = homeBlurProgress,
                        )
                )

                // 2. 上层：顶部工具栏（侧边栏模式下由内部直接渲染，支持液态玻璃胶囊与展开/收起按钮）
                if (isSidebarMode) {
                    CompositionLocalProvider(
                        LocalGlassSurfaceBrightness provides 1f,
                        LocalGlassSurfaceStyle provides GlassSurfaceStyle.Navigation,
                        androidx.compose.material3.LocalContentColor provides colors.content,
                    ) {
                        GlasmioSidebarToolbar(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = statusBarTop, start = 12.dp, end = 12.dp),
                        leading = {
                            if (homeAdjust.active) {
                                GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Separated) {
                                    GlasmioIconButton(onClick = onCancelAdjust) {
                                        SfIcon("xmark", stringResource(R.string.action_cancel))
                                    }
                                }
                            }
                        },
                        trailing = {
                            if (homeAdjust.active) {
                                GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Separated) {
                                    ConfirmationIconButton(
                                        onClick = onCommitAdjust) {
                                        SfIcon(
                                            systemName = "checkmark",
                                            contentDescription = stringResource(R.string.action_done),
                                            tint = Color.White,
                                        )
                                    }
                                }
                            } else if (isEditingLists) {
                                GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                                    GlasmioIconButton(onClick = onOpenNewGroup) {
                                        GroupStackIcon(
                                            tint = colors.content,
                                            modifier = Modifier.size(22.dp),
                                            addBadge = true,
                                        )
                                    }
                                    GlasmioIconButton(onClick = onOpenNewList) {
                                        NewListToolbarIcon(tint = colors.content)
                                    }
                                }
                                GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Separated) {
                                    ConfirmationIconButton(
                                        onClick = onStopEditLists) {
                                        SfIcon(
                                            systemName = "checkmark",
                                            contentDescription = stringResource(R.string.action_done),
                                            tint = Color.White,
                                        )
                                    }
                                }
                            } else {
                                GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                                    GlasmioIconButton(onClick = onOpenNewList) {
                                        NewListToolbarIcon(tint = colors.content)
                                    }
                                    GlasmioIconButton(
                                        onClick = { onMenuExpandedChange(true) },
                                        modifier = Modifier.glasmioMenuAnchor(moreMenuAnchor),
                                    ) {
                                        SfIcon("ellipsis", stringResource(R.string.action_more))
                                    }
                                    GlasmioIconButton(onClick = onToggleSidebar) {
                                        SidebarLeftIcon()
                                    }
                                    GlasmioIconButton(onClick = onOpenSearch) {
                                        SfIcon("magnifyingglass", stringResource(R.string.action_search))
                                    }
                                }
                            }
                        },
                    )
                    }
                }

                // 原方案 Liquid Morph 菜单：同容器液态形变展开
                // expandFromAnchor = Alignment.End 保证菜单以三点按钮为锚点且主体向右侧对齐展开
                EditLiftedRow(editCrossDrag) { homeBounds.origin }
                HomeListDragOverlay(homeListDrag) { homeBounds.origin }

                GlasmioMenu(
                    expanded = menuExpanded,
                    onExpandedChange = onMenuExpandedChange,
                    itemCount = 5,
                    heightOverride = 258.dp,
                    menuAnchorState = moreMenuAnchor,
                    externalAnchorBounds = moreMenuAnchor.bounds,
                    morphFromAnchor = true,
                    onClosed = {
                        retainHomeMenuBackdrop = false
                        if (editAfterMenuCloses) {
                            editAfterMenuCloses = false
                            onStartEditLists()
                        } else if (aboutAfterMenuCloses) {
                            aboutAfterMenuCloses = false
                            onOpenAbout()
                        } else if (syncAfterMenuCloses) {
                            syncAfterMenuCloses = false
                            onOpenSync()
                        } else if (widgetsAfterMenuCloses) {
                            widgetsAfterMenuCloses = false
                            onOpenWidgets()
                        }
                    },
                    expandFromAnchor = Alignment.End,
                    anchor = {}
                ) { menuBackdrop, close ->
                    GlasmioMenuItem(
                        title = stringResource(R.string.action_edit_lists),
                        onClick = {
                            editAfterMenuCloses = true
                            close()
                        },
                        icon = { EditListsMenuIcon(tint = colors.content) },
                        backdrop = menuBackdrop
                    )
                    GlasmioMenuItem(
                        title = stringResource(R.string.action_templates),
                        onClick = { close(); onOpenTemplates() },
                        icon = { TemplatesMenuIcon(tint = colors.content) },
                        backdrop = menuBackdrop
                    )
                    GlasmioMenuItem(
                        title = stringResource(R.string.share_join_title),
                        onClick = { close(); onOpenJoinSharedList() },
                        icon = { SfIcon("square.and.arrow.up", null, tint = colors.content) },
                        backdrop = menuBackdrop
                    )
                    GlasmioMenuSeparator(horizontalInset = 12.dp)
                    GlasmioMenuItem(
                        title = stringResource(R.string.sync_title),
                        onClick = {
                            syncAfterMenuCloses = true
                            close()
                        },
                        icon = { SfIcon("arrow.triangle.2.circlepath", null, tint = colors.content) },
                        backdrop = menuBackdrop
                    )
                    GlasmioMenuItem(
                        title = stringResource(R.string.action_settings),
                        onClick = {
                            aboutAfterMenuCloses = true
                            close()
                        },
                        icon = { MenuSettingsIcon(tint = colors.content) },
                        backdrop = menuBackdrop
                    )
                }

                val homeSearchBackdrop = rememberLayerBackdrop()
                // 搜索结果展示区（当有输入内容时浮现）
                if (isSearchActive && searchQuery.text.isNotEmpty()) {
                    val searchBg = if (colors.isDark) Color.Black else Color.White
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(searchBg)
                            .layerBackdrop(homeSearchBackdrop, reuseContent = true)
                            .trackBackdropPosition(homeSearchBackdrop),
                    ) {
                        CompositionLocalProvider(LocalListSwipeDragging provides rootReminderDragLock) {
                            HomeSearchResultsContent(
                                searchQuery = searchQuery.text,
                                userLists = userLists,
                                onUpdateLists = onEditUserLists,
                                onEditReminder = onEditReminder,
                                modifier = Modifier
                                    .matchParentSize()
                                    .safeDrawingPadding(),
                            )
                        }
                    }
                }

                // 底部搜索控件层
                GlasmioBackdropProvider(
                    if (isSearchActive && searchQuery.text.isNotEmpty()) homeSearchBackdrop else pageBackdrop,
                ) {
                Box(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = isSearchActive,
                    enter = slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(200)
                    ) + fadeOut(tween(150)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.navigationBars
                                    .union(WindowInsets.displayCutout)
                                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                            )
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // 搜索输入框：高度 48dp 的独立液态玻璃胶囊容器
                            GlassSurface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = Capsule()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SfIcon(
                                        systemName = "magnifyingglass",
                                        contentDescription = stringResource(R.string.action_search),
                                        tint = colors.secondaryContent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (searchQuery.text.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.search_hint),
                                                style = IosTypography.body,
                                                color = colors.tertiaryContent
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            singleLine = true,
                                            textStyle = IosTypography.body.copy(color = colors.content),
                                            cursorBrush = SolidColor(colors.accent),
                                            keyboardOptions = KeyboardOptions(
                                                imeAction = ImeAction.Search
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onSearch = { keyboard?.hide() }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(focusRequester)
                                        )
                                    }
                                    if (searchQuery.text.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .calendarChip(colors.tertiaryContent.copy(alpha = 0.35f), CircleShape)
                                                .clickable { searchQuery = TextFieldValue() },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            SfIcon(
                                                systemName = "xmark",
                                                contentDescription = stringResource(R.string.action_clear),
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // 右侧水平对齐的独立圆形 X 掉按钮：高度 48dp，圆形液态玻璃容器
                            GlasmioIconButton(
                                onClick = { dismissSearch() },
                                size = 48.dp
                            ) {
                                SfIcon(
                                    systemName = "xmark",
                                    contentDescription = stringResource(R.string.search_close),
                                    tint = colors.content,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                }
                }

            }
        }
    }
}

@Composable
private fun UserListLeadingIndent(
    id: String,
    targetIndent: androidx.compose.ui.unit.Dp,
    homeListDrag: HomeListDrag?,
) {
    val override = LocalUserListIndent.current
    if (override != null) {
        Spacer(Modifier.width(override.coerceAtLeast(0.dp)))
        return
    }
    val initial = remember(id) {
        val overlay = homeListDrag?.lastOverlayIndent
        if (overlay != null && overlay.first == id) overlay.second.dp else targetIndent
    }
    val anim = remember(id) { androidx.compose.animation.core.Animatable(initial.value) }
    LaunchedEffect(targetIndent) {
        anim.animateTo(
            targetValue = targetIndent.value,
            animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        )
    }
    Spacer(Modifier.width(anim.value.dp.coerceAtLeast(0.dp)))
}

private fun mergeMyListsDisplayRows(
    order: List<String>,
    smartRows: List<SmartListData>,
    topLevelItems: List<UserList>,
): List<Any> {
    val smartById = smartRows.associateBy { "smart-row:${it.id}" }
    val userById = topLevelItems.associateBy { it.id }
    val seen = HashSet<String>()
    val result = ArrayList<Any>(smartRows.size + topLevelItems.size)
    // New smart rows not yet in order default to the top (above user lists).
    for (s in smartRows) {
        val key = "smart-row:${s.id}"
        if (key !in order && seen.add(key)) result.add(s)
    }
    for (id in order) {
        if (!seen.add(id)) continue
        smartById[id]?.let { result.add(it); continue }
        userById[id]?.let { result.add(it) }
    }
    for (u in topLevelItems) {
        if (seen.add(u.id)) result.add(u)
    }
    return result
}

private fun mergeMyListsDragItems(
    order: List<String>,
    smartRows: List<SmartListData>,
    userLists: List<UserList>,
): List<UserList> {
    val topLevel = userLists.filter { it.parentGroupId == null }
    val childrenByGroup = userLists.filter { it.parentGroupId != null }.groupBy { it.parentGroupId!! }
    val ordered = mergeMyListsDisplayRows(order, smartRows, topLevel)
    return buildList(smartRows.size + userLists.size) {
        for (entry in ordered) {
            when (entry) {
                is SmartListData -> add(
                    UserList(
                        id = "smart-row:${entry.id}",
                        name = entry.name,
                        color = entry.accentColor,
                        icon = "",
                    ),
                )
                is UserList -> {
                    add(entry)
                    if (entry.isGroup) {
                        childrenByGroup[entry.id]?.let(::addAll)
                    }
                }
            }
        }
    }
}

/** The grouped card behind the home lists and tags: the page skin's panel while the page shows one. */
@Composable
private fun Modifier.homeCardBackground(color: Color, shape: androidx.compose.ui.graphics.Shape): Modifier =
    glasmioGroupedListBackground(shape = shape, color = color)

@Composable
private fun UserListsGroupedCard(
    items: List<UserList>,
    allItems: List<UserList>,
    highlightedUserListId: String?,
    onOpenUserList: (String) -> Unit,
    activeSwipeId: String?,
    onActiveSwipeChange: (String?) -> Unit,
    onPin: (UserList) -> Unit,
    onInfo: (UserList) -> Unit,
    onDelete: (UserList) -> Unit,
    swipeEnabled: Boolean,
    recentlyDeletedCount: Int = 0,
    onOpenRecentlyDeleted: () -> Unit = {},
    modifier: Modifier = Modifier,
    smartRows: List<SmartListData> = emptyList(),
    rowOrder: List<String> = emptyList(),
    onOpenSmart: (String) -> Unit = {},
    onPinSmart: (String) -> Unit = {},
    onHideSmart: (String) -> Unit = {},
    firstSegment: Boolean = true,
    lastSegment: Boolean = true,
    previousSegmentLastId: String? = null,
) {
    Box {
    val colors = GlasmioTheme.colors
    val myListsShape = remember(firstSegment, lastSegment) {
        ContinuousRoundedRectangle(
            topStart = if (firstSegment) 18.dp else 0.dp,
            topEnd = if (firstSegment) 18.dp else 0.dp,
            bottomStart = if (lastSegment) 18.dp else 0.dp,
            bottomEnd = if (lastSegment) 18.dp else 0.dp,
        )
    }
    val expandedGroupIds = remember { mutableStateListOf<String>() }
    val homeListDrag = LocalHomeListDrag.current
    LaunchedEffect(homeListDrag?.hovered) {
        val groupId = homeListDrag?.hovered
        if (groupId != null && items.any { it.id == groupId && it.isGroup } && groupId !in expandedGroupIds) {
            expandedGroupIds.add(groupId)
        }
    }
    val topLevelItems = remember(items) { items.filter { it.parentGroupId == null } }

    val listsPixel = LocalReminderPixel.current
    val listsRuleColor = listsPixel?.panelShade ?: Color.Transparent
    GlasmioGroupedList(
        modifier = modifier.reminderGroupedCard(
            Modifier
                .cardClip(myListsShape)
                .homeCardBackground(
                    shape = myListsShape,
                    color = if (colors.isDark) Color(0xFF3A3A3C) else colors.elevatedBackground,
                ),
        ),
        framed = false
    ) {
        val orderedRows = remember(smartRows, topLevelItems, rowOrder) {
            mergeMyListsDisplayRows(rowOrder, smartRows, topLevelItems)
        }
        orderedRows.forEachIndexed { rowIndex, entry ->
            val prevRowId = if (rowIndex > 0) {
                when (val prev = orderedRows[rowIndex - 1]) {
                    is SmartListData -> "smart-row:${prev.id}"
                    is UserList -> if (prev.isGroup && prev.id in expandedGroupIds) {
                        items.lastOrNull { it.parentGroupId == prev.id }?.id ?: prev.id
                    } else prev.id
                    else -> null
                }
            } else previousSegmentLastId
            val prevRowHighlighted = prevRowId != null && prevRowId == highlightedUserListId
            val hasPreviousRow = rowIndex > 0 || !firstSegment
            if (entry is SmartListData) {
                val card = entry
                key("smart-row:${card.id}") {
                    val badge = if (card.id == "all") Color(0xFF5B626A) else card.accentColor
                    // Right swipe pins it back as a home card, left swipe hides it; no info for smart lists.
                    SwipeableListRow(
                        id = "smart-row:${card.id}",
                        activeId = activeSwipeId,
                        onActivate = onActiveSwipeChange,
                        onPin = { onPinSmart(card.id) },
                        onInfo = {},
                        onDelete = { onHideSmart(card.id) },
                        enabled = swipeEnabled,
                        leftHide = true,
                        pinLabel = stringResource(R.string.copy_main_activity_pin_to_cards),
                        deleteLabel = stringResource(R.string.copy_main_activity_hide),
                    ) {
                    GlasmioListRow(
                        title = card.name,
                        leading = {
                            Box(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(32.dp)
                                    .calendarChip(badge, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                SmartListGlyph(card.id, Color.White, Modifier.size(19.dp))
                            }
                        },
                        trailing = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                card.count?.let {
                                    Text(text = it.toString(), style = IosTypography.body, color = colors.secondaryContent, maxLines = 1)
                                }
                                SfIcon(
                                    systemName = "chevron.forward",
                                    contentDescription = null,
                                    tint = colors.tertiaryContent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                        onClick = { onActiveSwipeChange(null); onOpenSmart(card.id) },
                        showTopSeparator = listsPixel == null && hasPreviousRow && !LocalUserListPreview.current && !prevRowHighlighted,
                        modifier = Modifier.pixelTopRule(listsPixel != null && hasPreviousRow && !LocalUserListPreview.current && !prevRowHighlighted, listsRuleColor, 60.dp),
                    )
                    }
                }
            } else if (entry is UserList) {
                val listItem = entry
                key(listItem.id) {
            if (listItem.isGroup) {
                val isExpanded = listItem.id in expandedGroupIds
                val children = remember(items, listItem.id) {
                    items.filter { it.parentGroupId == listItem.id }
                }
                val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (isExpanded) 90f else 0f,
                    label = "group chevron rotation",
                )
                val countAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (isExpanded) 0f else 1f,
                    label = "group count visibility",
                )
                SwipeableListRow(
                    id = listItem.id,
                    activeId = activeSwipeId,
                    onActivate = onActiveSwipeChange,
                    onPin = {},
                    onInfo = { onInfo(listItem) },
                    onDelete = { onDelete(listItem) },
                    enabled = swipeEnabled,
                    pinEnabled = false,
                ) {
                GlasmioListRow(
                    title = listItem.name,
                    titleFontWeight = FontWeight.Bold,
                    leading = {
                        Box(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            GroupStackIcon(
                                tint = colors.secondaryContent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    },
                    trailing = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = allItems.filter { it.parentGroupId == listItem.id && !it.isGroup }.sumOf { child ->
                                    if (child.listType == UserListType.SmartList) computeCustomSmartListCount(child, allItems) else child.count
                                }.toString(),
                                style = IosTypography.body,
                                color = colors.secondaryContent,
                                maxLines = 1,
                                modifier = Modifier.graphicsLayer { alpha = countAlpha },
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        onActiveSwipeChange(null)
                                        if (isExpanded) expandedGroupIds.remove(listItem.id)
                                        else expandedGroupIds.add(listItem.id)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(
                                    systemName = "chevron.forward",
                                    contentDescription = null,
                                    tint = colors.tertiaryContent,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer { rotationZ = chevronRotation },
                                )
                            }
                        }
                    },
                    onClick = {
                        if (activeSwipeId == listItem.id) {
                            onActiveSwipeChange(null)
                        } else {
                            onActiveSwipeChange(null)
                            onOpenUserList(listItem.id)
                        }
                    },
                    showTopSeparator = listsPixel == null && hasPreviousRow && !LocalUserListPreview.current && !prevRowHighlighted,
                    highlighted = listItem.id == highlightedUserListId,
                    modifier = Modifier.pixelTopRule(listsPixel != null && hasPreviousRow && !LocalUserListPreview.current && !prevRowHighlighted && listItem.id != highlightedUserListId, listsRuleColor, 60.dp),
                )
                }
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        children.forEachIndexed { childIndex, child ->
                            val prevChildRowId = if (childIndex == 0) listItem.id else children[childIndex - 1].id
                            val prevChildHighlighted = prevChildRowId == highlightedUserListId
                            key(child.id) {
                            SwipeableListRow(
                                id = child.id,
                                activeId = activeSwipeId,
                                onActivate = onActiveSwipeChange,
                                onPin = { onPin(child) },
                                onInfo = { onInfo(child) },
                                onDelete = { onDelete(child) },
                                enabled = swipeEnabled,
                            ) {
                            GlasmioListRow(
                                title = child.name,
                                leading = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        UserListLeadingIndent(child.id, 16.dp, homeListDrag)
                                        Box(
                                            modifier = Modifier
                                                .padding(end = 4.dp)
                                                .size(32.dp)
                                                .calendarChip(child.color, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val childIcon = child.resolvedIcon()
                                            ListBadgeIcon(
                                                systemName = childIcon,
                                                badgeColor = child.color,
                                                modifier = Modifier.size(if (childIcon == SMART_LIST_ICON) 18.dp else 16.dp),
                                            )
                                        }
                                    }
                                },
                                trailing = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (child.isShared) {
                                            SfIcon(
                                                systemName = if (child.sharedPublic) "globe" else "person.2.fill",
                                                contentDescription = null,
                                                tint = colors.tertiaryContent,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                        Text(
                                            text = (if (child.listType == UserListType.SmartList) computeCustomSmartListCount(child, allItems) else child.count).toString(),
                                            style = IosTypography.body,
                                            color = colors.secondaryContent,
                                            maxLines = 1,
                                        )
                                        SfIcon(
                                            systemName = "chevron.forward",
                                            contentDescription = null,
                                            tint = colors.tertiaryContent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                },
                                onClick = {
                                    if (activeSwipeId == child.id) onActiveSwipeChange(null)
                                    else onOpenUserList(child.id)
                                },
                                showTopSeparator = listsPixel == null && !LocalUserListPreview.current && !prevChildHighlighted,
                                modifier = Modifier.pixelTopRule(listsPixel != null && !LocalUserListPreview.current && !prevChildHighlighted && child.id != highlightedUserListId, listsRuleColor, 76.dp),
                                highlighted = child.id == highlightedUserListId,
                            )
                            }
                            }
                        }
                    }
                }
            } else {
                SwipeableListRow(
                    id = listItem.id,
                    activeId = activeSwipeId,
                    onActivate = onActiveSwipeChange,
                    onPin = { onPin(listItem) },
                    onInfo = { onInfo(listItem) },
                    onDelete = { onDelete(listItem) },
                    enabled = swipeEnabled,
                ) {
                GlasmioListRow(
                    title = listItem.name,
                    leading = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserListLeadingIndent(listItem.id, 0.dp, homeListDrag)
                            Box(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(32.dp)
                                    .calendarChip(listItem.color, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                val listIcon = listItem.resolvedIcon()
                                ListBadgeIcon(
                                    systemName = listIcon,
                                    badgeColor = listItem.color,
                                    modifier = Modifier.size(if (listIcon == SMART_LIST_ICON) 18.dp else 16.dp),
                                )
                            }
                        }
                    },
                    trailing = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (listItem.isShared) {
                                SfIcon(
                                    systemName = if (listItem.sharedPublic) "globe" else "person.2.fill",
                                    contentDescription = null,
                                    tint = colors.tertiaryContent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = (if (listItem.listType == UserListType.SmartList) computeCustomSmartListCount(listItem, allItems) else listItem.count).toString(),
                                style = IosTypography.body,
                                color = colors.secondaryContent,
                                maxLines = 1,
                            )
                            SfIcon(
                                systemName = "chevron.forward",
                                contentDescription = null,
                                tint = colors.tertiaryContent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    onClick = {
                        if (activeSwipeId == listItem.id) onActiveSwipeChange(null)
                        else onOpenUserList(listItem.id)
                    },
                    showTopSeparator = listsPixel == null && hasPreviousRow && !LocalUserListPreview.current && !prevRowHighlighted,
                    modifier = Modifier.pixelTopRule(listsPixel != null && hasPreviousRow && !LocalUserListPreview.current && !prevRowHighlighted && listItem.id != highlightedUserListId, listsRuleColor, 60.dp),
                    highlighted = listItem.id == highlightedUserListId,
                )
                }
            }
            }
            }
        }
        if (recentlyDeletedCount > 0) {
            val prevBeforeDeletedId = when (val lastEntry = orderedRows.lastOrNull()) {
                is SmartListData -> "smart-row:${lastEntry.id}"
                is UserList -> if (lastEntry.isGroup && lastEntry.id in expandedGroupIds) {
                    items.lastOrNull { it.parentGroupId == lastEntry.id }?.id ?: lastEntry.id
                } else lastEntry.id
                else -> null
            }
            val prevBeforeDeletedHighlighted = prevBeforeDeletedId != null && prevBeforeDeletedId == highlightedUserListId
            key("recently-deleted-entry") {
                GlasmioListRow(
                    title = stringResource(R.string.copy_main_activity_recently_deleted),
                    showTopSeparator = listsPixel == null && (topLevelItems.isNotEmpty() || smartRows.isNotEmpty()) && !LocalUserListPreview.current && !prevBeforeDeletedHighlighted,
                    modifier = Modifier.pixelTopRule(listsPixel != null && (topLevelItems.isNotEmpty() || smartRows.isNotEmpty()) && !LocalUserListPreview.current && !prevBeforeDeletedHighlighted && highlightedUserListId != "recently-deleted", listsRuleColor, 60.dp),
                    highlighted = highlightedUserListId == "recently-deleted",
                    leading = {
                        Box(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(32.dp)
                                .calendarChip(if (colors.isDark) Color(0xFF2C2C2E)
                                    else Color(0xFFE5E5EA), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            MenuTrashIcon(
                                tint = colors.secondaryContent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    trailing = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = recentlyDeletedCount.toString(),
                                style = IosTypography.body,
                                color = colors.secondaryContent,
                                maxLines = 1,
                            )
                            SfIcon(
                                systemName = "chevron.forward",
                                contentDescription = null,
                                tint = colors.tertiaryContent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    onClick = {
                        onActiveSwipeChange(null)
                        onOpenRecentlyDeleted()
                    },
                )
            }
        }
    }
    }
}

@Composable
private fun SmartListDetailScreen(
    smartList: SmartListData,
    userLists: List<UserList>,
    onChange: (UserList) -> Unit,
    searchRequest: Int = 0,
    addRequest: Int = 0,
    inlineDoneRequest: Int = 0,
    inlineEditingActive: Boolean = false,
    onInlineEditingChange: (Boolean) -> Unit = {},
    onEditReminder: (String, ListReminder, Boolean) -> Unit = { _, _, _ -> },
    selection: ReminderSelection = remember { ReminderSelection() },
    menuOpen: Boolean = false,
    menuAnchor: GlasmioMenuAnchorState? = null,
    onCloseMenu: () -> Unit = {},
    onMoveToRecentlyDeleted: (List<Pair<String?, ListReminder>>) -> Unit = {},
    onOpenSubtaskList: (UserList) -> Unit = {},
    customFilters: SmartListFiltersState? = null,
    headerContent: (@Composable () -> Unit)? = null,
    tagActions: TagBrowserMenuActions? = null,
    onInfo: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    ListDetailScreen(
        id = smartList.id,
        name = if (selection.active) {
            if (selection.selected.isNotEmpty()) {
                androidx.compose.ui.res.stringResource(R.string.copy_main_activity_selected, "${selection.selected.size}")
            } else {
                stringResource(R.string.copy_main_activity_select_reminders)
            }
        } else smartList.name,
        // All has a black identity color; its title must follow the page's
        // foreground color so it remains visible on a dark background.
        accentColor = if (smartList.id == "all") GlasmioTheme.colors.content else smartList.accentColor,
        inlineEditingActive = inlineEditingActive,
        hostContent = { renderLazyColumn, _ ->
            SmartListDetailContent(
                smartList = smartList,
                userLists = userLists,
                onChange = onChange,
                onEditReminder = onEditReminder,
                searchRequest = searchRequest,
                addRequest = addRequest,
                inlineDoneRequest = inlineDoneRequest,
                onInlineEditingChange = onInlineEditingChange,
                selection = selection,
                menuOpen = menuOpen,
                menuAnchor = menuAnchor,
                onCloseMenu = onCloseMenu,
                onMoveToRecentlyDeleted = onMoveToRecentlyDeleted,
                onOpenSubtaskList = onOpenSubtaskList,
                renderLazyColumn = renderLazyColumn,
                customFilters = customFilters,
                headerContent = headerContent,
                tagActions = tagActions,
                onInfo = onInfo,
                onDelete = onDelete,
            )
        },
    )
}

@Composable
private fun TagPillChip(
    label: String,
    selected: Boolean,
    onCardSurface: Boolean,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val accentBlue = Color(0xFFD07252)
    val unselectedBg = when {
        colors.isDark && onCardSurface -> Color(0xFF2C2C2E)
        colors.isDark -> Color(0xFF1C1C1E)
        else -> Color(0xFFE5E5EA)
    }
    Box(
        modifier = Modifier
            .height(34.dp)
            .then(
                if (LocalReminderPixel.current != null) Modifier.pixelChip(if (selected) accentBlue else unselectedBg)
                else Modifier.clip(CircleShape).background(if (selected) accentBlue else unselectedBg),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) Color.White else colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TagBrowserFilterHeader(
    tags: List<String>,
    selectedTags: List<String>,
    subtitle: String,
    onSelectAllTags: () -> Unit,
    onToggleTag: (String) -> Unit,
) {
    val colors = GlasmioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = reminderRowInset + 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TagPillChip(
                label = stringResource(R.string.tags_all),
                selected = selectedTags.isEmpty(),
                onCardSurface = false,
                onClick = onSelectAllTags,
            )
            tags.forEach { tag ->
                val isSelected = selectedTags.any { it.equals(tag, ignoreCase = true) }
                TagPillChip(
                    label = "#$tag",
                    selected = isSelected,
                    onCardSurface = false,
                    onClick = { onToggleTag(tag) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = subtitle,
            fontSize = 13.sp,
            color = colors.secondaryContent,
            modifier = Modifier.padding(horizontal = reminderRowInset + 4.dp),
        )
    }
}

@Composable
private fun ListDetailScreen(
    id: String,
    name: String,
    accentColor: Color,
    inlineEditingActive: Boolean = false,
    pixelColors: ReminderPixelColors? = null,
    content: (@Composable () -> Unit)? = null,
    hostContent: (@Composable (renderLazyColumn: DetailLazyListRenderer, viewportHeight: androidx.compose.ui.unit.Dp) -> Unit)? = null,
    bodySidePadding: androidx.compose.ui.unit.Dp = reminderEditorPageInset,
    titleMenuAnchor: GlasmioMenuAnchorState? = null,
    onTitleClick: (() -> Unit)? = null,
) {
    val colors = GlasmioTheme.colors
    val explicitPixel = pixelColors != null
    val pixelColors = pixelColors ?: LocalReminderPixel.current
    val headerPixelUnit = cellPx(2.dp)
    val density = LocalDensity.current
    val pageBackgroundColor = pixelColors?.track
        ?: if (colors.isDark) Color.Black else Color(0xFFF2F1F6)
    val centerController = remember(id) { ListDetailCenterController() }
    val editCoordinator = remember(id) { InlineEditCoordinator() }
    val isInlineActive = inlineEditingActive || centerController.activeKey != null
    val plusTint = remember { Animatable(colors.accent) }
    LaunchedEffect(id, accentColor) {
        plusTint.animateTo(
            targetValue = accentColor,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )
    }
    val listState = rememberLazyListState()
    // iOS-style rubber-band overscroll at the end of the list. Pulling up past
    // the last row shifts the page with diminishing resistance and springs
    // back on release, so content can never be dragged completely off screen.
    // Disabled temporarily while inline editing + keyboard are active so the
    // list can scroll items freely into the center of the visible area.
    val overscrollY = remember { Animatable(0f) }
    val detailScope = rememberCoroutineScope()
    val latestInlineActive by rememberUpdatedState(isInlineActive)
    LaunchedEffect(isInlineActive) {
        if (isInlineActive && overscrollY.value != 0f) {
            overscrollY.snapTo(0f)
        }
    }
    val overscrollConnection = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (latestInlineActive) return androidx.compose.ui.geometry.Offset.Zero
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput &&
                    overscrollY.value < 0f &&
                    available.y > 0f
                ) {
                    val next = (overscrollY.value + available.y).coerceAtMost(0f)
                    val consumedY = next - overscrollY.value
                    detailScope.launch { overscrollY.snapTo(next) }
                    return androidx.compose.ui.geometry.Offset(0f, consumedY)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (latestInlineActive) return androidx.compose.ui.geometry.Offset.Zero
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput &&
                    available.y < 0f
                ) {
                    val distance = -overscrollY.value
                    val resistance = 0.55f / (1f + distance / 260f)
                    val next = (overscrollY.value + available.y * resistance).coerceAtMost(0f)
                    detailScope.launch { overscrollY.snapTo(next) }
                    return androidx.compose.ui.geometry.Offset(0f, available.y)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (overscrollY.value < 0f) {
                    detailScope.launch {
                        overscrollY.animateTo(
                            0f,
                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                        )
                    }
                    return available
                }
                return androidx.compose.ui.unit.Velocity.Zero
            }

            override suspend fun onPostFling(
                consumed: androidx.compose.ui.unit.Velocity,
                available: androidx.compose.ui.unit.Velocity,
            ): androidx.compose.ui.unit.Velocity {
                if (overscrollY.value < 0f) {
                    detailScope.launch {
                        overscrollY.animateTo(
                            0f,
                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                        )
                    }
                    return available
                }
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }
    val collapseState = rememberGlasmioHeaderCollapseState(
        listState,
        animationSpec = spring(dampingRatio = .92f, stiffness = 380f),
    )
    val scrollEdgeState = rememberGlasmioHeaderScrollEdgeState(listState)
    val headerEntry = LocalTodoHeaderEntry.current
    remember(headerEntry, collapseState, scrollEdgeState) {
        headerEntry.scrollState = GlasmioHeaderScrollState(
            collapseProgress = { collapseState.value },
            scrollEdgeProgress = { scrollEdgeState.value },
        )
        true
    }

    val pageBackdrop = rememberLayerBackdrop()
    var containerTopInRoot by remember { mutableStateOf(0f) }
    var containerHeightPx by remember { mutableStateOf(0f) }
    var titleHeightPx by remember { mutableIntStateOf(0) }
    val statusTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 72.dp
    val navBottomPadding = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        .asPaddingValues().calculateBottomPadding()
    val floatingControlsVisible = LocalFloatingBottomControlsVisible.current
    @OptIn(ExperimentalLayoutApi::class)
    val imeTargetBottomPx = WindowInsets.imeAnimationTarget.getBottom(density)
    val effectiveImeBottomPx = imeTargetBottomPx
    val imeBottomDp = with(density) { effectiveImeBottomPx.toDp() }
    val topPaddingPx = with(density) { statusTopPadding.toPx() }
    val navBottomPx = with(density) { navBottomPadding.toPx() }
    val visibleAboveKeyboardHeightPx = (containerHeightPx - topPaddingPx - maxOf(effectiveImeBottomPx.toFloat(), navBottomPx)).coerceAtLeast(0f)
    val centeringRoomDp = if (isInlineActive && effectiveImeBottomPx > navBottomPx) {
        with(density) { (visibleAboveKeyboardHeightPx * 0.55f).toDp() }
    } else 0.dp
    val targetBottomPadding = if (imeBottomDp > navBottomPadding) {
        imeBottomDp + 24.dp + centeringRoomDp
    } else {
        navBottomPadding + (if (floatingControlsVisible) 88.dp else 24.dp) + centeringRoomDp
    }
    val animatedBottomPadding by animateDpAsState(
        targetValue = targetBottomPadding,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
        label = "detailBottomPadding",
    )

    // Scroll active inline edit/add card cleanly into the vertical center of the
    // visible area above the raised keyboard, starting immediately on frame 0
    // using imeAnimationTarget so scrolling runs simultaneously with the keyboard.
    LaunchedEffect(centerController.activeKey, imeTargetBottomPx > navBottomPx) {
        val key = centerController.activeKey ?: return@LaunchedEffect
        val targetBottom = imeTargetBottomPx
        if (targetBottom <= navBottomPx) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        val coords = centerController.activeCoords ?: return@LaunchedEffect
        if (centerController.activeKey != key || !coords.isAttached || containerHeightPx <= 0f) return@LaunchedEffect
        val rect = coords.boundsInRoot()
        val topSafeY = containerTopInRoot + topPaddingPx
        val bottomSafeY = containerTopInRoot + containerHeightPx - maxOf(targetBottom.toFloat(), navBottomPx)
        if (bottomSafeY <= topSafeY) return@LaunchedEffect
        val targetCenterY = (topSafeY + bottomSafeY) * 0.5f
        val cardCenterY = (rect.top + rect.bottom) * 0.5f
        var delta = cardCenterY - targetCenterY
        val projectedTop = rect.top - delta
        val minAllowedTop = topSafeY + with(density) { 8.dp.toPx() }
        if (projectedTop < minAllowedTop) {
            delta = rect.top - minAllowedTop
        }
        if (kotlin.math.abs(delta) > with(density) { 4.dp.toPx() }) {
            listState.animateScrollBy(
                value = delta,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 340f),
            )
        }
    }

    val reminderDrag = LocalReminderListDrag.current
    val reminderRowBounds = remember(id) { mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    val reminderDragLock = LocalListSwipeDragging.current
    val stickyBlurExtraHeight = remember(id) { mutableStateOf(0.dp) }
    val animatedStickyBlurExtraHeight by animateDpAsState(
        targetValue = stickyBlurExtraHeight.value,
        animationSpec = tween(durationMillis = 160),
        label = "stickyBlurExtraHeight",
    )
    LaunchedEffect(reminderDragLock?.value) {
        if (reminderDragLock?.value == true && reminderDrag != null) {
            while (true) {
                withFrameNanos { }
                val point = reminderDrag.point.takeIf { reminderDrag.id != null && !reminderDrag.settling } ?: continue
                val topEdge = with(density) { 72.dp.toPx() }
                val bottomEdge = with(density) { 88.dp.toPx() }
                val top = containerTopInRoot + topPaddingPx
                val bottom = containerTopInRoot + containerHeightPx - with(density) { navBottomPadding.toPx() }
                val cardTop = point.y - reminderDrag.grab.y
                val cardBottom = cardTop + reminderDrag.origin.height
                val topProbe = minOf(point.y, cardTop)
                val bottomProbe = maxOf(point.y, cardBottom)
                val delta = when {
                    topProbe < top + topEdge -> -((top + topEdge - topProbe) / topEdge).coerceIn(0f, 1f)
                    bottomProbe > bottom - bottomEdge -> ((bottomProbe - bottom + bottomEdge) / bottomEdge).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (delta != 0f) {
                    val scrolled = listState.scrollBy(delta * with(density) { 10.dp.toPx() })
                    if (reminderDrag.id != null && scrolled != 0f) {
                        reminderDrag.bounds = reminderDrag.bounds.mapValues { (_, rect) -> rect.translate(Offset(0f, -scrolled)) }
                        reminderDrag.move(point)
                    }
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    containerTopInRoot = coords.positionInRoot().y
                    containerHeightPx = coords.size.height.toFloat()
                }
            },
    ) {
        CompositionLocalProvider(
            LocalListDetailCenterController provides centerController,
            LocalInlineEditCoordinator provides editCoordinator,
            LocalDetailLazyListState provides listState,
            LocalReminderRowBounds provides reminderRowBounds,
            LocalStickyBlurExtraHeight provides stickyBlurExtraHeight,
        ) {
            var pinnedOverlayAlpha by remember(id) { mutableFloatStateOf(0f) }
            val renderLazyColumn = DetailLazyListRenderer { overlay, lazyItems ->
                Box(Modifier.fillMaxSize()) {
                    GlasmioPageBody(
                        contentPadding = PaddingValues(
                            start = bodySidePadding,
                            top = statusTopPadding,
                            end = bodySidePadding,
                            bottom = animatedBottomPadding,
                        ),
                        topBarBlurProgress = { if (pixelColors != null) 0f else scrollEdgeState.value },
                        topBarBlurAlpha = { if (pixelColors != null) 0f else scrollEdgeState.value * (1f - pinnedOverlayAlpha) },
                        backgroundColor = pageBackgroundColor,
                        backdrop = pageBackdrop,
                        extraTopBlurHeight = animatedStickyBlurExtraHeight,
                    ) { contentPadding ->
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(overscrollConnection)
                                .offset { IntOffset(0, overscrollY.value.toInt()) },
                            state = listState,
                            flingBehavior = rememberIosFlingBehavior(),
                            userScrollEnabled = true,
                            contentPadding = contentPadding,
                            verticalArrangement = Arrangement.Top,
                        ) {
                            item(key = "large-title-$id") {
                                val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                                val titleMeasurement = Modifier.onSizeChanged { titleHeightPx = it.height }
                                val titleBaseModifier = Modifier
                                    .then(if (titleMenuAnchor != null) Modifier.glasmioMenuAnchor(titleMenuAnchor) else Modifier)
                                    .then(if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier)
                                    .padding(horizontal = (20.dp - bodySidePadding).coerceAtLeast(0.dp), vertical = 6.dp)
                                if (onTitleClick != null) {
                                    Row(
                                        modifier = titleMeasurement.then(titleBaseModifier).graphicsLayer {
                                            if (pixelColors == null) {
                                                val collapse = collapseState.value.coerceIn(0f, 1f)
                                                alpha = 1f - collapse
                                                scaleX = 1f - 0.04f * collapse
                                                scaleY = 1f - 0.04f * collapse
                                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (isRtl) 1f else 0f, 0.5f)
                                            }
                                        },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (pixelColors != null) {
                                            PixelLabel(name, if (explicitPixel) pixelColors.ink else accentColor, 34f, Modifier.weight(1f, fill = false), maxLines = 2)
                                        } else {
                                            Text(
                                                text = name,
                                                style = IosTypography.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
                                                color = accentColor,
                                            )
                                        }
                                        SfIcon(
                                            "chevron.down",
                                            contentDescription = null,
                                            tint = if (pixelColors != null) (if (explicitPixel) pixelColors.ink else accentColor) else accentColor.copy(alpha = 0.6f),
                                            size = 16.dp,
                                        )
                                    }
                                } else if (pixelColors != null) PixelLabel(name, if (explicitPixel) pixelColors.ink else accentColor, 34f, titleMeasurement.fillMaxWidth().padding(horizontal = (20.dp - bodySidePadding).coerceAtLeast(0.dp), vertical = 6.dp), maxLines = 3)
                                else Text(
                                    text = name,
                                    style = IosTypography.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
                                    color = accentColor,
                                    modifier = titleMeasurement
                                        .graphicsLayer {
                                            val collapse = collapseState.value.coerceIn(0f, 1f)
                                            alpha = 1f - collapse
                                            scaleX = 1f - 0.04f * collapse
                                            scaleY = 1f - 0.04f * collapse
                                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (isRtl) 1f else 0f, 0.5f)
                                        }
                                        .padding(horizontal = (20.dp - bodySidePadding).coerceAtLeast(0.dp), vertical = 6.dp),
                                )
                            }
                            lazyItems()
                        }
                        // Declared after the list so it measures against this frame's rows; drawn under it.
                    }
                    if (pixelColors != null) Box(
                        Modifier.fillMaxWidth().height(statusTopPadding + 34.dp).drawBehind {
                            drawPixelHeaderFade(pageBackgroundColor, scrollEdgeState.value, headerPixelUnit, 34.dp.toPx())
                        },
                    )
                    if (overlay != null) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .offset { IntOffset(0, overscrollY.value.toInt()) },
                        ) {
                            overlay(
                                PaddingValues(
                                    start = 16.dp,
                                    top = statusTopPadding,
                                    end = 16.dp,
                                    bottom = animatedBottomPadding,
                                ),
                                pageBackdrop,
                                { alpha -> pinnedOverlayAlpha = alpha },
                            )
                        }
                    }
                }
            }
            if (hostContent != null) {
                val viewportHeight = with(density) { (containerHeightPx - titleHeightPx).toDp() } - statusTopPadding - animatedBottomPadding
                hostContent(renderLazyColumn, viewportHeight.coerceAtLeast(0.dp))
            } else {
                renderLazyColumn.Render(null) {
                    if (content != null) item(key = "list-content-$id") { content() }
                }
            }
        }
    }
}


@Composable
private fun NewListToolbarIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .size(22.dp)
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    ) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.088f

        // 外框圆角矩形
        val boxLeft = w * 0.08f
        val boxTop = h * 0.10f
        val boxSize = w * 0.72f
        val corner = w * 0.16f
        drawRoundRect(
            color = tint,
            topLeft = Offset(boxLeft, boxTop),
            size = androidx.compose.ui.geometry.Size(boxSize, boxSize),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner, corner),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
        )

        // 第一行：实心圆点 + 横线
        val dotX = boxLeft + boxSize * 0.28f
        val row1Y = boxTop + boxSize * 0.34f
        val dotR = w * 0.068f
        drawCircle(color = tint, radius = dotR, center = Offset(dotX, row1Y))
        drawLine(
            color = tint,
            start = Offset(boxLeft + boxSize * 0.48f, row1Y),
            end = Offset(boxLeft + boxSize * 0.76f, row1Y),
            strokeWidth = stroke * 0.85f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )

        // 第二行：空心圆圈 + 短横线
        val row2Y = boxTop + boxSize * 0.66f
        drawCircle(
            color = tint,
            radius = dotR * 0.92f,
            center = Offset(dotX, row2Y),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke * 0.78f),
        )
        drawLine(
            color = tint,
            start = Offset(boxLeft + boxSize * 0.48f, row2Y),
            end = Offset(boxLeft + boxSize * 0.64f, row2Y),
            strokeWidth = stroke * 0.85f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )

        // 右下角 "+" 徽章外围镂空，再绘制实心圆与透明加号
        val badgeCx = w * 0.73f
        val badgeCy = h * 0.73f
        val badgeR = w * 0.23f
        drawCircle(
            color = Color.Transparent,
            radius = badgeR + stroke * 0.75f,
            center = Offset(badgeCx, badgeCy),
            blendMode = androidx.compose.ui.graphics.BlendMode.Clear,
        )
        drawCircle(
            color = tint,
            radius = badgeR,
            center = Offset(badgeCx, badgeCy),
        )
        val plusHalf = badgeR * 0.52f
        val plusStroke = stroke * 0.82f
        drawLine(
            color = Color.Transparent,
            start = Offset(badgeCx - plusHalf, badgeCy),
            end = Offset(badgeCx + plusHalf, badgeCy),
            strokeWidth = plusStroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
            blendMode = androidx.compose.ui.graphics.BlendMode.Clear,
        )
        drawLine(
            color = Color.Transparent,
            start = Offset(badgeCx, badgeCy - plusHalf),
            end = Offset(badgeCx, badgeCy + plusHalf),
            strokeWidth = plusStroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
            blendMode = androidx.compose.ui.graphics.BlendMode.Clear,
        )
    }
}

@Composable
private fun EditListsMenuIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val halfWidth = 1.25.dp.toPx()
        val halfLen = 9.0.dp.toPx()
        val tipHeight = 2.8.dp.toPx()
        val capHeight = 2.2.dp.toPx()
        val gap = 1.25.dp.toPx()

        val topY = cy - halfLen
        val bottomY = cy + halfLen
        val capBottomY = topY + capHeight
        val shaftTopY = capBottomY + gap
        val tipBaseY = bottomY - tipHeight

        rotate(degrees = 45f, pivot = Offset(cx, cy)) {
            // Eraser cap at top-right (flat bottom, rounded top)
            val capPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = cx - halfWidth,
                        top = topY,
                        right = cx + halfWidth,
                        bottom = capBottomY,
                        topLeftCornerRadius = CornerRadius(halfWidth, halfWidth),
                        topRightCornerRadius = CornerRadius(halfWidth, halfWidth),
                        bottomLeftCornerRadius = CornerRadius.Zero,
                        bottomRightCornerRadius = CornerRadius.Zero
                    )
                )
            }
            drawPath(capPath, color = tint)

            // Pencil body + sharp tip
            val bodyPath = Path().apply {
                moveTo(cx - halfWidth, shaftTopY)
                lineTo(cx + halfWidth, shaftTopY)
                lineTo(cx + halfWidth, tipBaseY)
                lineTo(cx, bottomY)
                lineTo(cx - halfWidth, tipBaseY)
                close()
            }
            drawPath(bodyPath, color = tint)
        }
    }
}

@Composable
internal fun TemplatesMenuIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(20.dp)) {
        val strokeWidth = 1.55.dp.toPx()
        val boxSize = 11.2.dp.toPx()
        val radius = 2.6.dp.toPx()
        val backOffset = 2.4.dp.toPx()
        val frontOffset = 6.4.dp.toPx()

        val frontClipPath = Path().apply {
            addRoundRect(
                RoundRect(
                    left = frontOffset,
                    top = frontOffset,
                    right = frontOffset + boxSize,
                    bottom = frontOffset + boxSize,
                    cornerRadius = CornerRadius(radius, radius)
                )
            )
        }

        clipPath(frontClipPath, clipOp = ClipOp.Difference) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(backOffset, backOffset),
                size = Size(boxSize, boxSize),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        drawRoundRect(
            color = tint,
            topLeft = Offset(frontOffset, frontOffset),
            size = Size(boxSize, boxSize),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** Non-composable twin of listText for use inside click callbacks. */
