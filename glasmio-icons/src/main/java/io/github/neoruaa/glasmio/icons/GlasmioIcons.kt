package io.github.neoruaa.glasmio.icons

import android.graphics.Typeface
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Resolves semantic system names without requiring a bundled font or a resource ID. */
fun interface GlasmioIconResolver {
    fun resolve(systemName: String): ImageVector?
}

/** Optional host-owned symbol font. The library never ships or loads an Apple font. */
val LocalGlasmioSymbolTypeface = staticCompositionLocalOf<Typeface?> { null }
val LocalGlasmioIconResolver = staticCompositionLocalOf<GlasmioIconResolver> { MaterialGlasmioIconResolver }
/** Evaluated at each icon call site so nested theme and row locals remain visible. */
val LocalGlasmioIconTint = staticCompositionLocalOf<@Composable () -> Color> {
    { LocalContentColor.current }
}

/** An Apache-2.0 Material icon fallback for the controls included in Glasmio. */
object MaterialGlasmioIconResolver : GlasmioIconResolver {
    override fun resolve(systemName: String): ImageVector = when {
        systemName == "xmark" || systemName.startsWith("xmark.circle") -> Icons.Rounded.Close
        systemName.startsWith("checkmark") -> Icons.Rounded.Check
        systemName.startsWith("plus.square.on.square") -> Icons.Rounded.AddToPhotos
        systemName == "plus" || systemName.startsWith("plus.") -> Icons.Rounded.Add
        systemName == "minus" || systemName.startsWith("minus.") -> Icons.Rounded.Remove
        systemName.startsWith("chevron.backward") -> GlasmioChevrons.Backward
        systemName.startsWith("arrow.backward") -> Icons.AutoMirrored.Rounded.ArrowBack
        systemName.startsWith("chevron.forward") -> GlasmioChevrons.Forward
        systemName.startsWith("arrow.forward") -> Icons.AutoMirrored.Rounded.ArrowForward
        systemName.startsWith("arrow.uturn.backward") -> Icons.AutoMirrored.Rounded.Undo
        systemName.startsWith("arrow.uturn.forward") -> Icons.AutoMirrored.Rounded.Redo
        systemName.startsWith("rectangle.portrait.and.arrow") -> Icons.AutoMirrored.Rounded.ExitToApp
        systemName.startsWith("chevron.left") -> GlasmioChevrons.Left
        systemName.startsWith("chevron.right") -> GlasmioChevrons.Right
        systemName.startsWith("chevron.up") -> GlasmioChevrons.Up
        systemName.startsWith("chevron.down") -> GlasmioChevrons.Down
        systemName.startsWith("arrow.left") -> Icons.Rounded.ArrowBack
        systemName.startsWith("arrow.right") -> Icons.Rounded.ArrowForward
        systemName.startsWith("arrow.up.arrow.down") -> Icons.Rounded.SwapVert
        systemName.startsWith("arrow.up") -> Icons.Rounded.ArrowUpward
        systemName.startsWith("arrow.down") -> Icons.Rounded.ArrowDownward
        systemName == "progress.indicator" || systemName.startsWith("arrow.clockwise") ||
            systemName.startsWith("arrow.triangle") -> Icons.Rounded.Refresh
        systemName.startsWith("arrow.counterclockwise") -> Icons.Rounded.Replay
        systemName == "link.slash" -> Icons.Rounded.LinkOff
        systemName == "link.badge.plus" -> Icons.Rounded.AddLink
        systemName == "link" || systemName.startsWith("link.") -> Icons.Rounded.Link
        systemName.startsWith("magnifyingglass") -> Icons.Rounded.Search
        systemName.startsWith("house") -> Icons.Rounded.Home
        systemName.startsWith("gear") -> Icons.Rounded.Settings
        systemName.startsWith("heart") -> Icons.Rounded.Favorite
        systemName.startsWith("star") -> Icons.Rounded.Star
        systemName.startsWith("person") -> Icons.Rounded.Person
        systemName.startsWith("play") -> Icons.Rounded.PlayArrow
        systemName.startsWith("pause") -> Icons.Rounded.Pause
        systemName.startsWith("stop") && !systemName.startsWith("stopwatch") -> Icons.Rounded.Stop
        systemName.startsWith("flame") -> Icons.Rounded.Whatshot
        systemName.startsWith("bolt") -> Icons.Rounded.Bolt
        systemName.startsWith("leaf") -> Icons.Rounded.Eco
        systemName.startsWith("repeat") -> Icons.Rounded.Repeat
        systemName.startsWith("backward") -> Icons.Rounded.SkipPrevious
        systemName.startsWith("forward") -> Icons.Rounded.SkipNext
        systemName.startsWith("music.note.list") -> Icons.Rounded.QueueMusic
        systemName.startsWith("music.note") || systemName == "waveform" -> Icons.Rounded.MusicNote
        systemName.startsWith("mic") -> Icons.Rounded.Mic
        systemName.startsWith("radio") || systemName.startsWith("dot.radiowaves") -> Icons.Rounded.Radio
        systemName.startsWith("safari") -> Icons.Rounded.Explore
        systemName.startsWith("icloud") || systemName.startsWith("cloud") -> Icons.Rounded.Cloud
        systemName.startsWith("stopwatch") -> Icons.Rounded.Timer
        systemName.startsWith("clock") || systemName.startsWith("timer") -> Icons.Rounded.Schedule
        systemName.startsWith("exclamationmark") -> Icons.Rounded.Warning
        systemName.startsWith("ellipsis") -> Icons.Rounded.MoreHoriz
        systemName.startsWith("checklist") -> Icons.Rounded.CheckCircle
        systemName.startsWith("line.3.horizontal") || systemName.startsWith("list.") -> Icons.Rounded.Menu
        systemName.startsWith("trash") -> Icons.Rounded.Delete
        systemName.startsWith("pencil") -> Icons.Rounded.Edit
        systemName.startsWith("square.and.arrow.down") -> Icons.Rounded.Download
        systemName.startsWith("square.and.arrow.up") -> Icons.Rounded.Share
        systemName.startsWith("doc.on.doc") -> Icons.Rounded.ContentCopy
        systemName.startsWith("calendar") -> Icons.Rounded.DateRange
        systemName.startsWith("photo") -> Icons.Rounded.Image
        systemName.startsWith("camera") -> Icons.Rounded.CameraAlt
        systemName.startsWith("lock") -> Icons.Rounded.Lock
        systemName.startsWith("eye") -> Icons.Rounded.Visibility
        systemName.startsWith("bell") -> Icons.Rounded.Notifications
        systemName.startsWith("info") -> Icons.Rounded.Info
        systemName.startsWith("questionmark") -> Icons.Rounded.HelpOutline
        systemName.startsWith("slider") -> Icons.Rounded.Tune
        systemName.startsWith("speaker") -> Icons.Rounded.VolumeUp
        systemName.startsWith("wifi") -> Icons.Rounded.Wifi
        systemName.startsWith("paintpalette") -> Icons.Rounded.Palette
        systemName.startsWith("eyedropper") -> Icons.Rounded.Colorize
        systemName.startsWith("sun") -> Icons.Rounded.Brightness7
        systemName.startsWith("moon") -> Icons.Rounded.Brightness2
        systemName.startsWith("square.stack") -> Icons.Rounded.Layers
        // Matrix tab: must come before the generic "square" rule, which would draw a plain square.
        systemName.startsWith("square.grid.2x2") -> Icons.Rounded.GridView
        systemName.startsWith("rectangle.3.group") -> Icons.Rounded.ViewCarousel
        systemName.startsWith("rectangle.bottomthird") || systemName.startsWith("inset.filled.bottomthird.rectangle") -> Icons.Rounded.VerticalAlignBottom
        systemName.startsWith("rectangle") || systemName.startsWith("square") -> Icons.Rounded.CropSquare
        systemName.startsWith("circle") -> Icons.Rounded.RadioButtonUnchecked
        systemName.startsWith("text") || systemName == "character" -> Icons.Rounded.TextFields
        systemName.startsWith("book") -> Icons.Rounded.Book
        systemName.startsWith("folder") -> Icons.Rounded.Folder
        systemName.startsWith("globe") -> Icons.Rounded.Language
        systemName.startsWith("scissors") -> Icons.Rounded.ContentCut
        systemName.startsWith("flag") -> Icons.Rounded.Flag
        systemName.startsWith("sparkles") || systemName.startsWith("wand") -> Icons.Rounded.AutoAwesome
        systemName == "iphone" -> Icons.Rounded.Smartphone
        systemName.contains("watch") && !systemName.startsWith("stopwatch") -> Icons.Rounded.Watch
        else -> Icons.Rounded.Widgets
    }
}

@Composable
fun GlasmioIconProvider(
    resolver: GlasmioIconResolver = MaterialGlasmioIconResolver,
    symbolTypeface: Typeface? = null,
    defaultTint: @Composable () -> Color = { LocalContentColor.current },
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalGlasmioIconResolver provides resolver,
        LocalGlasmioSymbolTypeface provides symbolTypeface,
        LocalGlasmioIconTint provides defaultTint,
        content = content,
    )
}

@Composable
internal fun GlasmioResolvedIcon(
    systemName: String,
    contentDescription: String?,
    modifier: Modifier,
    tint: Color,
    size: Dp,
    mirrored: Boolean,
) {
    val vector = LocalGlasmioIconResolver.current.resolve(systemName)
        ?: MaterialGlasmioIconResolver.resolve(systemName)
    Icon(vector, contentDescription,
        modifier.size(size).then(if (mirrored && !vector.autoMirror) Modifier.scale(-1f, 1f) else Modifier), tint)
}

@Composable
fun GlasmioIcon(
    systemName: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalGlasmioIconTint.current(),
    size: Dp = 24.dp,
) = SfIcon(systemName, contentDescription, modifier, tint, size)

/** iOS-like chevrons: a heavier round-capped stroke than Material's thin ChevronLeft / ArrowBack. */
object GlasmioChevrons {
    private fun chevronPath(d: String, name: String, mirror: Boolean) = androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f, autoMirror = mirror,
    ).addPath(
        pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toNodes(),
        fill = null,
        stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 2.9f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    ).build()
    private fun chevron(name: String, pointsLeft: Boolean, mirror: Boolean) = chevronPath(
        if (pointsLeft) "M15.5,3.5 L7,12 L15.5,20.5" else "M8.5,3.5 L17,12 L8.5,20.5",
        name,
        mirror,
    )
    val Backward: ImageVector = chevron("ChevronBackward", pointsLeft = true, mirror = true)
    val Forward: ImageVector = chevron("ChevronForward", pointsLeft = false, mirror = true)
    val Left: ImageVector = chevron("ChevronLeft", pointsLeft = true, mirror = false)
    val Right: ImageVector = chevron("ChevronRight", pointsLeft = false, mirror = false)
    val Down: ImageVector = chevronPath("M5.5,9 L12,15.5 L18.5,9", "ChevronDown", mirror = false)
    val Up: ImageVector = chevronPath("M5.5,15 L12,8.5 L18.5,15", "ChevronUp", mirror = false)
}
