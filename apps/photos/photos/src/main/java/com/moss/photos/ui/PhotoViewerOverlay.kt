package com.moss.photos.ui

import android.content.Context
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.photos.data.LocalMotionPhotoExtractor
import com.moss.photos.data.PhotoAlbumModel
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.PhotoSource
import com.moss.photos.data.rememberAssetFullRequest
import com.moss.photos.data.rememberAssetThumbRequest
import com.moss.photos.theme.PhotosPalette
import com.moss.photos.theme.PhotosTheme
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionGroup
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.quince_mobile.PSize

private enum class LivePhotoMode(
    val pillLabel: String,
    val menuTitle: String,
    val systemName: String,
) {
    LIVE("实况", "实况", "livephoto"),
    LOOP("循环播放", "循环播放", "livephoto.loop"),
    BOUNCE("来回播放", "来回播放", "livephoto.bounce"),
    LONG_EXPOSURE("长曝光", "长曝光", "livephoto.longexposure"),
    OFF("关闭", "关闭实况", "livephoto.slash"),
}

private enum class VerticalDragMode {
    NONE,
    OPEN_INFO,
    DISMISS_DOWN,
}

private fun rubberBandOvershoot(overshoot: Float, limit: Float = 0.14f): Float {
    if (overshoot <= 0f) return 0f
    return (overshoot * limit) / (overshoot + limit * 2.5f)
}

private data class PhotoExifSummary(
    val cameraTitle: String? = null,
    val formatBadge: String = "JPEG",
    val lensTitle: String? = null,
    val isoText: String? = null,
    val focalText: String? = null,
    val evText: String? = null,
    val apertureText: String? = null,
    val shutterText: String? = null,
)

private fun readLocalExif(context: Context, asset: PhotoAsset): PhotoExifSummary {
    val ext = asset.filename?.substringAfterLast('.', "")?.uppercase(Locale.US).orEmpty()
    val defaultBadge = when {
        asset.isVideo -> "MOV"
        ext == "HEIC" || ext == "HEIF" -> "HEIF"
        ext == "PNG" -> "PNG"
        ext == "WEBP" -> "WEBP"
        ext == "DNG" || ext == "RAW" -> "RAW"
        else -> "JPEG"
    }
    if (asset.source != PhotoSource.LOCAL || asset.localUri == null || asset.isVideo) {
        return PhotoExifSummary(
            cameraTitle = if (asset.source == PhotoSource.ICLOUD) "iCloud 照片" else "本机照片",
            formatBadge = defaultBadge,
        )
    }
    return runCatching {
        context.contentResolver.openInputStream(asset.localUri)?.use { input ->
            val exif = ExifInterface(input)
            val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
            val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
            val camera = when {
                make.isNotEmpty() && model.isNotEmpty() -> {
                    if (model.startsWith(make, ignoreCase = true)) model else "$make $model"
                }
                model.isNotEmpty() -> model
                make.isNotEmpty() -> make
                else -> "本机照片"
            }

            val isoRaw = exif.getAttribute("PhotographicSensitivity")
                ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)
            val iso = isoRaw?.trim()?.takeIf { it.isNotEmpty() }?.let { "ISO $it" }

            val focal35 = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0)
            val focalReal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
            val focalMm = when {
                focal35 > 0 -> "$focal35 mm"
                focalReal > 0.0 -> "${focalReal.roundToInt()} mm"
                else -> null
            }

            val evDouble = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, Double.NaN)
            val ev = if (!evDouble.isNaN()) {
                val rounded = (evDouble * 10.0).roundToInt() / 10.0
                if (rounded == 0.0) "0 ev" else "${if (rounded > 0) "+" else ""}$rounded ev"
            } else {
                "0 ev"
            }

            val fNum = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
            val aperture = if (fNum > 0.0) {
                val s = String.format(Locale.US, "%.2f", fNum).trimEnd('0').trimEnd('.')
                "ƒ$s"
            } else null

            val exp = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
            val shutter = when {
                exp <= 0.0 -> null
                exp >= 1.0 -> "${String.format(Locale.US, "%.1f", exp).trimEnd('0').trimEnd('.')} s"
                else -> "1/${(1.0 / exp).roundToInt()} s"
            }

            val lens = buildString {
                if (focalMm != null || aperture != null) {
                    append("主相机 — ")
                    if (focalMm != null) append(focalMm)
                    if (focalMm != null && aperture != null) append(" ")
                    if (aperture != null) append(aperture)
                }
            }.ifEmpty { null }

            PhotoExifSummary(
                cameraTitle = camera,
                formatBadge = defaultBadge,
                lensTitle = lens,
                isoText = iso,
                focalText = focalMm,
                evText = ev,
                apertureText = aperture,
                shutterText = shutter,
            )
        }
    }.getOrNull() ?: PhotoExifSummary(
        cameraTitle = "本机照片",
        formatBadge = defaultBadge,
    )
}

@Composable
fun PhotoViewerOverlay(
    assets: List<PhotoAsset>,
    initialIndex: Int,
    slideshow: Boolean,
    sourceRect: Rect? = null,
    sourceThumbPx: Int = 260,
    hasICloudSession: Boolean,
    customAlbums: List<PhotoAlbumModel>,
    onLoadPhotoDetail: suspend (PhotoAsset) -> PhotoAsset,
    onDiscoveredLivePhoto: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onShare: (PhotoAsset) -> Unit,
    onToggleFavorite: (PhotoAsset) -> Unit,
    onCopy: (PhotoAsset) -> Unit,
    onDuplicate: (PhotoAsset) -> Unit,
    onToggleHidden: (PhotoAsset) -> Unit,
    onAddToCustomAlbum: (albumId: String, asset: PhotoAsset) -> Unit,
    onRequestCreateAlbumForAsset: (PhotoAsset) -> Unit,
    onAdjustDateTime: (PhotoAsset, Long) -> Unit,
    onAdjustLocation: (PhotoAsset, String?) -> Unit,
    onDelete: (PhotoAsset) -> Unit,
    onSaveOriginal: (PhotoAsset) -> Unit = {},
    onUploadLocalToICloud: (PhotoAsset) -> Unit,
    onLiveError: (String) -> Unit = {},
) {
    if (assets.isEmpty()) {
        onDismiss()
        return
    }

    val isAppDark = GlasmioTheme.colors.isDark
    val context = LocalContext.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val metaPrefs = remember(context) { context.getSharedPreferences("photos_meta_prefs", Context.MODE_PRIVATE) }

    var chromeVisible by remember { mutableStateOf(!slideshow) }
    var playingSlideshow by remember { mutableStateOf(slideshow) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    var adjustDateOpen by remember { mutableStateOf(false) }
    var adjustLocationOpen by remember { mutableStateOf(false) }
    var livePlayRequestToken by remember { mutableStateOf(0) }
    var liveStopRequestToken by remember { mutableStateOf(0) }
    var liveModeMenuOpen by remember { mutableStateOf(false) }
    val liveModeByAssetId = remember { mutableStateMapOf<String, LivePhotoMode>() }
    var livePlaying by remember { mutableStateOf(false) }
    var liveLoading by remember { mutableStateOf(false) }
    var fullResLoading by remember { mutableStateOf(false) }
    var fullResError by remember { mutableStateOf(false) }
    var fullResRetryToken by remember { mutableStateOf(0) }

    // Synchronous float progress for 120fps Info panel enter/exit (0f = fullscreen, 1f = Info view).
    var infoProgressValue by remember { mutableFloatStateOf(0f) }
    var infoAnimJob by remember { mutableStateOf<Job?>(null) }
    var infoDragging by remember { mutableStateOf(false) }
    var closingInfoScrollPx by remember { mutableFloatStateOf(0f) }
    val infoScrollState = rememberScrollState()

    val showInfoLayer by remember {
        derivedStateOf { infoOpen || infoProgressValue > 0.002f }
    }
    val infoSettledAtTopOrBottom by remember {
        derivedStateOf { infoProgressValue <= 0.002f || infoProgressValue >= 0.998f }
    }

    // Light Mode opens on crisp white background when chrome or Info is visible, and smoothly transitions
    // to pure black when chrome hides (authentic iOS 26 Photos). Dark Mode stays pure black.
    val useDarkChrome = isAppDark || (!chromeVisible && !infoOpen)
    val fullscreenBgColor by animateColorAsState(
        targetValue = if (isAppDark || !chromeVisible) Color.Black else Color.White,
        animationSpec = tween(240),
        label = "viewerBgColor",
    )
    val infoBgColor = if (isAppDark) Color.Black else Color.White

    // Unified silky spring Hero open/close progress (0f = thumbnail rect, 1f = fullscreen)
    val openProgress = remember { Animatable(0f) }
    var dismissing by remember { mutableStateOf(false) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    // Interactive swipe-down-to-dismiss state (active when zoom scale <= 1.02f and !infoOpen)
    val dragOffsetY = remember { Animatable(0f) }
    var dismissStartDragY by remember { mutableFloatStateOf(0f) }
    var dismissStartDragScale by remember { mutableFloatStateOf(1f) }
    var currentPageZoomed by remember { mutableStateOf(false) }

    val setInfoOpen: (Boolean, Float) -> Unit = { open, initialVelocity ->
        if (open) {
            if (!infoOpen && infoProgressValue <= 0.002f) {
                closingInfoScrollPx = 0f
            }
            infoOpen = true
            playingSlideshow = false
            moreMenuOpen = false
            liveModeMenuOpen = false
        } else {
            if (infoOpen) {
                closingInfoScrollPx = infoScrollState.value.toFloat()
            }
            infoOpen = false
            focusManager.clearFocus()
        }
        infoAnimJob?.cancel()
        val start = infoProgressValue
        val target = if (open) 1f else 0f
        if (abs(target - start) < 0.001f && abs(initialVelocity) < 0.05f) {
            infoProgressValue = target
            closingInfoScrollPx = 0f
        } else {
            infoAnimJob = scope.launch {
                try {
                    animate(
                        initialValue = start,
                        targetValue = target,
                        initialVelocity = initialVelocity,
                        animationSpec = spring(
                            dampingRatio = if (open) 0.95f else 1.0f,
                            stiffness = if (open) 360f else 390f,
                        ),
                    ) { value, _ ->
                        infoProgressValue = value
                    }
                    infoProgressValue = target
                } finally {
                    if (infoProgressValue <= 0.002f || infoProgressValue >= 0.998f) {
                        closingInfoScrollPx = 0f
                    }
                }
            }
        }
    }

    LaunchedEffect(showInfoLayer) {
        if (!showInfoLayer && infoScrollState.value != 0) {
            infoScrollState.scrollTo(0)
        }
    }

    LaunchedEffect(Unit) {
        openProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.90f, stiffness = 380f),
        )
    }

    val requestDismiss: () -> Unit = {
        if (!dismissing) {
            dismissing = true
            moreMenuOpen = false
            liveModeMenuOpen = false
            infoAnimJob?.cancel()
            infoOpen = false
            infoProgressValue = 0f
            closingInfoScrollPx = 0f
            adjustDateOpen = false
            adjustLocationOpen = false
            focusManager.clearFocus()
            val curDrag = dragOffsetY.value
            val curDragProg = (abs(curDrag) / 360f).coerceIn(0f, 1f)
            dismissStartDragY = curDrag
            dismissStartDragScale = 1f - curDragProg * 0.16f
            scope.launch {
                // Single unified spring from current finger-release position straight back to tile rect.
                openProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 430f),
                )
                onDismiss()
            }
        }
    }

    BackHandler(enabled = !dismissing) {
        when {
            moreMenuOpen -> moreMenuOpen = false
            liveModeMenuOpen -> liveModeMenuOpen = false
            adjustDateOpen -> adjustDateOpen = false
            adjustLocationOpen -> adjustLocationOpen = false
            infoOpen -> setInfoOpen(false, 0f)
            else -> requestDismiss()
        }
    }

    PhotosTheme(darkTheme = useDarkChrome) {
        val colors = GlasmioTheme.colors
        val sheetBackdrop = rememberCanvasBackdrop(colors.groupedBackground)
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        val clampedInitial = initialIndex.coerceIn(0, assets.lastIndex)
        val pagerState = rememberPagerState(initialPage = clampedInitial) { assets.size }
        val moreAnchorState = rememberGlasmioMenuAnchorState()

        LaunchedEffect(playingSlideshow, assets.size) {
            while (playingSlideshow && assets.size > 1) {
                delay(3200L)
                val next = (pagerState.currentPage + 1) % assets.size
                pagerState.animateScrollToPage(next)
            }
        }

        val currentAsset = assets[pagerState.currentPage.coerceIn(0, assets.lastIndex)]

        // Reset live playback & zoom state when swiping to another page
        LaunchedEffect(currentAsset.id) {
            livePlaying = false
            liveLoading = false
            liveModeMenuOpen = false
            currentPageZoomed = false
            fullResLoading = currentAsset.source == PhotoSource.ICLOUD && !currentAsset.isVideo
            fullResError = false
        }

        // On-demand universal Android Motion Photo detection (Xiaomi/Redmi, Pixel, Samsung, OPPO, vivo, Huawei)
        val heroSettled = openProgress.value >= 0.96f && !dismissing
        LaunchedEffect(currentAsset.id, currentAsset.isLive, heroSettled) {
            if (heroSettled && !currentAsset.isLive && !currentAsset.isVideo && currentAsset.source == PhotoSource.LOCAL) {
                val uri = currentAsset.localUri ?: return@LaunchedEffect
                val detected = withContext(Dispatchers.IO) {
                    LocalMotionPhotoExtractor.detectMotionPhotoOffset(context, uri, currentAsset.sizeBytes) != null
                }
                if (detected) {
                    onDiscoveredLivePhoto(currentAsset.id)
                }
            }
        }

        var detailedAsset by remember(currentAsset.id) { mutableStateOf(currentAsset) }
        var exifSummary by remember(currentAsset.id) { mutableStateOf<PhotoExifSummary?>(null) }
        LaunchedEffect(currentAsset.id, showInfoLayer) {
            if (showInfoLayer) {
                detailedAsset = onLoadPhotoDetail(currentAsset)
                exifSummary = withContext(Dispatchers.IO) { readLocalExif(context, detailedAsset) }
            }
        }

        val rootW = rootSize.width.toFloat()
        val rootH = rootSize.height.toFloat()
        val infoSquareHPx = if (rootW > 0f && rootH > 0f) {
            if (rootW <= rootH) rootW else (rootH * 0.56f).coerceAtMost(rootW)
        } else {
            0f
        }
        val infoSquareHDp = with(density) { infoSquareHPx.toDp() }
        val infoTravelPx = (rootH - infoSquareHPx).coerceAtLeast(1f)
        val infoTravelDp = with(density) { infoTravelPx.toDp() }

        val infoNestedScroll = remember(infoTravelPx, density) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    val dy = available.y
                    val cur = infoProgressValue
                    if ((cur < 0.999f && dy != 0f) || (dy > 0f && infoScrollState.value == 0)) {
                        val next = (cur - dy / infoTravelPx).coerceIn(0f, 1f)
                        val consumedDy = (cur - next) * infoTravelPx
                        if (consumedDy != 0f) {
                            infoAnimJob?.cancel()
                            infoProgressValue = next
                            infoDragging = next < 0.999f
                            return Offset(0f, consumedDy)
                        }
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    val dy = available.y
                    if (dy > 0f && infoScrollState.value == 0) {
                        val cur = infoProgressValue
                        val next = (cur - dy / infoTravelPx).coerceIn(0f, 1f)
                        val consumedDy = (cur - next) * infoTravelPx
                        if (consumedDy != 0f) {
                            infoAnimJob?.cancel()
                            infoProgressValue = next
                            infoDragging = next < 0.999f
                            return Offset(0f, consumedDy)
                        }
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    val cur = infoProgressValue
                    if (infoDragging || cur < 0.999f) {
                        infoDragging = false
                        val flickPx = with(density) { 480.dp.toPx() }
                        val shouldClose = when {
                            available.y > flickPx -> true
                            available.y < -flickPx -> false
                            else -> cur < 0.78f
                        }
                        val releaseVel = -available.y / infoTravelPx
                        setInfoOpen(!shouldClose, releaseVel)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        // Safety net if a scroll gesture is cancelled without delivering onPreFling.
        LaunchedEffect(infoScrollState.isScrollInProgress, infoOpen, infoDragging) {
            if (!infoScrollState.isScrollInProgress && !infoDragging && infoOpen && infoProgressValue < 0.998f) {
                val targetOpen = infoProgressValue >= 0.78f
                setInfoOpen(targetOpen, 0f)
            }
        }

        val dragProgress = (abs(dragOffsetY.value) / 360f).coerceIn(0f, 1f)
        val isDragging = abs(dragOffsetY.value) > 2f && !dismissing
        val bgAlpha = if (dismissing) {
            (openProgress.value * (1f - (abs(dismissStartDragY) / 360f).coerceIn(0f, 0.7f))).coerceIn(0f, 1f)
        } else {
            (openProgress.value * (1f - dragProgress * 0.80f)).coerceIn(0f, 1f)
        }
        val chromeAlpha = if (dismissing) {
            ((openProgress.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
        } else {
            (((openProgress.value - 0.25f) / 0.75f).coerceIn(0f, 1f) *
                (1f - dragProgress * 2.4f).coerceIn(0f, 1f))
        }
        val heroBarAlpha = if (dismissing) {
            ((openProgress.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
        } else {
            ((openProgress.value - 0.25f) / 0.75f).coerceIn(0f, 1f)
        }
        // Freeze live glass blur sampling during Hero / drag / Info transitions so 120fps motion has ZERO shader hitch!
        val allowLiveGlassSampling = heroSettled && !isDragging && !dismissing && !infoDragging && infoSettledAtTopOrBottom

        val heroProgress = openProgress.value
        val activeHeroRect = if (dismissing || isDragging || pagerState.currentPage != clampedInitial) {
            GridTileBoundsRegistry.get(currentAsset.id)
                ?: if (pagerState.currentPage == clampedInitial) sourceRect else null
        } else {
            sourceRect ?: GridTileBoundsRegistry.get(currentAsset.id)
        }
        val canUseHeroRect = activeHeroRect != null &&
            activeHeroRect.width > 1f &&
            activeHeroRect.height > 1f &&
            rootSize.width > 0 &&
            rootSize.height > 0

        // High-contrast subtitle color (never washed-out dark-mode gray in light mode!)
        val subtitleColor = colors.content.copy(alpha = if (colors.isDark) 0.78f else 0.72f)

        GlasmioBackdropHost(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { rootSize = it },
            sampledContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val p = infoProgressValue.coerceIn(0f, 1f)
                            drawRect(lerp(fullscreenBgColor, infoBgColor, p).copy(alpha = bgAlpha))
                        }
                        .pointerInput(currentPageZoomed, dismissing, infoOpen, infoTravelPx) {
                            if (currentPageZoomed || dismissing || infoOpen) return@pointerInput
                            val velocityTracker = VelocityTracker()
                            var dragMode = VerticalDragMode.NONE
                            var totalDragY = 0f
                            val dismissThresholdPx = with(density) { 88.dp.toPx() }
                            val flickVelocityPx = with(density) { 480.dp.toPx() }
                            detectVerticalDragGestures(
                                onDragStart = {
                                    velocityTracker.resetTracking()
                                    dragMode = VerticalDragMode.NONE
                                    totalDragY = 0f
                                    infoAnimJob?.cancel()
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (currentPageZoomed || dismissing || infoOpen) return@detectVerticalDragGestures
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    totalDragY += dragAmount
                                    if (dragMode == VerticalDragMode.NONE && abs(totalDragY) > 2f) {
                                        dragMode = if (totalDragY < 0f || infoProgressValue > 0.005f) {
                                            VerticalDragMode.OPEN_INFO
                                        } else {
                                            VerticalDragMode.DISMISS_DOWN
                                        }
                                    }
                                    when (dragMode) {
                                        VerticalDragMode.OPEN_INFO -> {
                                            change.consume()
                                            infoDragging = true
                                            val raw = -totalDragY / infoTravelPx
                                            infoProgressValue = when {
                                                raw <= 0f -> 0f
                                                raw <= 1f -> raw
                                                else -> 1f + rubberBandOvershoot(raw - 1f)
                                            }
                                        }
                                        VerticalDragMode.DISMISS_DOWN -> {
                                            change.consume()
                                            val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                            scope.launch { dragOffsetY.snapTo(next) }
                                        }
                                        VerticalDragMode.NONE -> Unit
                                    }
                                },
                                onDragEnd = {
                                    val velocityY = velocityTracker.calculateVelocity().y
                                    when (dragMode) {
                                        VerticalDragMode.OPEN_INFO -> {
                                            infoDragging = false
                                            val shouldOpen = when {
                                                velocityY < -flickVelocityPx -> true
                                                velocityY > flickVelocityPx -> false
                                                else -> infoProgressValue > 0.20f
                                            }
                                            val releaseVel = -velocityY / infoTravelPx
                                            setInfoOpen(shouldOpen, releaseVel)
                                        }
                                        VerticalDragMode.DISMISS_DOWN -> {
                                            if (dragOffsetY.value > dismissThresholdPx || velocityY > flickVelocityPx * 1.35f) {
                                                requestDismiss()
                                            } else {
                                                scope.launch {
                                                    dragOffsetY.animateTo(
                                                        0f,
                                                        spring(dampingRatio = 0.85f, stiffness = 420f),
                                                    )
                                                }
                                            }
                                        }
                                        VerticalDragMode.NONE -> Unit
                                    }
                                    dragMode = VerticalDragMode.NONE
                                },
                                onDragCancel = {
                                    when (dragMode) {
                                        VerticalDragMode.OPEN_INFO -> {
                                            infoDragging = false
                                            setInfoOpen(false, 0f)
                                        }
                                        VerticalDragMode.DISMISS_DOWN -> {
                                            scope.launch {
                                                dragOffsetY.animateTo(
                                                    0f,
                                                    spring(dampingRatio = 0.85f, stiffness = 420f),
                                                )
                                            }
                                        }
                                        VerticalDragMode.NONE -> Unit
                                    }
                                    dragMode = VerticalDragMode.NONE
                                },
                            )
                        },
                ) {
                    // Track exact interpolated tile clip shape during Hero open/close so landscape/portrait
                    // photos retract crisply inside their square grid cell without spilling over neighbors.
                    val densityForHero = LocalDensity.current
                    val heroClipShape = remember(activeHeroRect, rootSize, heroProgress, canUseHeroRect) {
                        val src = activeHeroRect
                        if (!canUseHeroRect || src == null || heroProgress >= 0.999f) {
                            androidx.compose.ui.graphics.RectangleShape
                        } else {
                            val p = heroProgress.coerceIn(0f, 1f)
                            val rootWidth = rootSize.width.toFloat()
                            val rootHeight = rootSize.height.toFloat()
                            val cornerPx = with(densityForHero) { (4.dp.toPx() * (1f - p)) }
                            val left = src.left * (1f - p)
                            val top = src.top * (1f - p)
                            val right = rootWidth + (src.right - rootWidth) * (1f - p)
                            val bottom = rootHeight + (src.bottom - rootHeight) * (1f - p)
                            RoundedCornerShape(0.dp).let {
                                GenericShape { _, _ ->
                                    addRoundRect(
                                        androidx.compose.ui.geometry.RoundRect(
                                            left = left,
                                            top = top,
                                            right = right,
                                            bottom = bottom,
                                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerPx, cornerPx),
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (canUseHeroRect && heroProgress < 0.999f) Modifier.clip(heroClipShape)
                                else Modifier,
                            ),
                    ) {
                        // Outer zero-allocation clip box moves its bottom edge flush with the rising Info cards.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val pInfo = if (infoOpen || infoDragging) {
                                        infoProgressValue.coerceIn(0f, 1.15f)
                                    } else {
                                        infoProgressValue.coerceIn(0f, 1f)
                                    }
                                    val pInfoClamped = infoProgressValue.coerceIn(0f, 1f)
                                    val scrollPx = if (closingInfoScrollPx > 0f) {
                                        closingInfoScrollPx * pInfoClamped
                                    } else {
                                        infoScrollState.value.toFloat()
                                    }
                                    val outerY = -infoTravelPx * pInfo - scrollPx
                                    translationY = outerY
                                    clip = pInfo > 0.001f || scrollPx > 0.5f
                                },
                        ) {
                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = !currentPageZoomed && !showInfoLayer && !infoDragging && abs(dragOffsetY.value) < 6f && !dismissing,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = heroProgress.coerceIn(0f, 1f)
                                    val pInfo = if (infoOpen || infoDragging) {
                                        infoProgressValue.coerceIn(0f, 1.15f)
                                    } else {
                                        infoProgressValue.coerceIn(0f, 1f)
                                    }
                                    val pInfoClamped = infoProgressValue.coerceIn(0f, 1f)
                                    val effDragY = if (dismissing) dismissStartDragY * p else dragOffsetY.value
                                    val effDragScale = if (dismissing) {
                                        1f + (dismissStartDragScale - 1f) * p
                                    } else {
                                        1f - dragProgress * 0.16f
                                    }
                                    val infoInnerY = (infoTravelPx / 2f) * pInfo
                                    val rootWidth = rootSize.width.toFloat()
                                    val rootHeight = rootSize.height.toFloat()
                                    val aspect = if (currentAsset.width > 0 && currentAsset.height > 0) {
                                        currentAsset.width.toFloat() / currentAsset.height.toFloat()
                                    } else {
                                        1f
                                    }
                                    val rootAspect = if (rootHeight > 0f) rootWidth / rootHeight else 1f
                                    val destW = if (aspect > rootAspect) rootWidth else rootHeight * aspect
                                    val destH = if (aspect > rootAspect) rootWidth / aspect else rootHeight
                                    val infoCropScale = if (currentAsset.width > 0 && currentAsset.height > 0 && infoSquareHPx > 1f) {
                                        maxOf(rootWidth / destW.coerceAtLeast(1f), infoSquareHPx / destH.coerceAtLeast(1f))
                                            .coerceIn(1f, 2.5f)
                                    } else {
                                        1f
                                    }
                                    val infoScale = 1f + (infoCropScale - 1f) * pInfoClamped

                                    if (activeHeroRect != null && canUseHeroRect) {
                                        val src = activeHeroRect
                                        val scaleFromW = (src.width / destW.coerceAtLeast(1f)).coerceIn(0.04f, 1.5f)
                                        val scaleFromH = (src.height / destH.coerceAtLeast(1f)).coerceIn(0.04f, 1.5f)
                                        val startScale = maxOf(scaleFromW, scaleFromH)

                                        val startCenterX = src.left + src.width / 2f
                                        val startCenterY = src.top + src.height / 2f
                                        val endCenterX = rootWidth / 2f
                                        val endCenterY = rootHeight / 2f

                                        val curScale = (startScale + (1f - startScale) * p) * effDragScale * infoScale
                                        scaleX = curScale
                                        scaleY = curScale
                                        translationX = (startCenterX - endCenterX) * (1f - p)
                                        translationY = (startCenterY - endCenterY) * (1f - p) + effDragY + infoInnerY
                                        alpha = if (dismissing) (p / 0.12f).coerceIn(0f, 1f) else 1f
                                    } else {
                                        val fallbackScale = (0.86f + 0.14f * p) * effDragScale * infoScale
                                        scaleX = fallbackScale
                                        scaleY = fallbackScale
                                        translationY = effDragY + infoInnerY
                                        alpha = p
                                    }
                                },
                        ) { page ->
                        val asset = assets[page]
                        val isCurrent = page == pagerState.currentPage
                        if (asset.isVideo) {
                            PhotosVideoAssetPage(
                                asset = asset,
                                isCurrent = isCurrent,
                                chromeVisible = chromeVisible && !showInfoLayer,
                                sourceThumbPx = if (page == clampedInitial) sourceThumbPx else 360,
                                statusBarTop = statusBarTop,
                                navBarBottom = navBarBottom,
                                onToggleChrome = { chromeVisible = !chromeVisible },
                                onVideoError = onLiveError,
                            )
                        } else {
                            ZoomablePhotoPage(
                                asset = asset,
                                isCurrent = isCurrent,
                                heroSettled = heroSettled || page != clampedInitial,
                                sourceThumbPx = if (page == clampedInitial) sourceThumbPx else 360,
                                liveMode = liveModeByAssetId[asset.id] ?: LivePhotoMode.LIVE,
                                livePlayToken = if (isCurrent) livePlayRequestToken else 0,
                                liveStopToken = if (isCurrent) liveStopRequestToken else 0,
                                fullResRetryToken = if (isCurrent) fullResRetryToken else 0,
                                onZoomStateChanged = { zoomed ->
                                    if (isCurrent) currentPageZoomed = zoomed
                                },
                                onFullResStateChanged = { loading, error ->
                                    if (isCurrent) {
                                        fullResLoading = loading
                                        fullResError = error
                                    }
                                },
                                onLivePlayingChanged = { playing ->
                                    if (isCurrent) livePlaying = playing
                                },
                                onLiveLoadingChanged = { loading ->
                                    if (isCurrent) liveLoading = loading
                                },
                                onLiveError = onLiveError,
                                onTap = {
                                    playingSlideshow = false
                                    chromeVisible = !chromeVisible
                                },
                            )
                        }
                    }
                        }
                    }

                    // Authentic iOS 26 Info View: metadata cards rise seamlessly underneath the live photo
                    // and pull down interactively from the photo or top of the cards in one gesture.
                    if (showInfoLayer && infoSquareHPx > 0f) {
                        PhotoInfoPanel(
                            asset = detailedAsset,
                            exif = exifSummary,
                            scrollState = infoScrollState,
                            scrollEnabled = infoOpen && closingInfoScrollPx == 0f,
                            nestedScrollConnection = infoNestedScroll,
                            photoHeight = infoSquareHDp,
                            minCardsHeight = infoTravelDp,
                            cardsSurfaceColor = infoBgColor,
                            cardsTranslationY = {
                                if (closingInfoScrollPx > 0f) {
                                    val pInfoClamped = infoProgressValue.coerceIn(0f, 1f)
                                    (infoTravelPx + closingInfoScrollPx) * (1f - pInfoClamped)
                                } else {
                                    val pInfo = if (infoOpen || infoDragging) {
                                        infoProgressValue.coerceIn(0f, 1.15f)
                                    } else {
                                        infoProgressValue.coerceIn(0f, 1f)
                                    }
                                    infoTravelPx * (1f - pInfo)
                                }
                            },
                            initialCaption = metaPrefs.getString("caption:${currentAsset.id}", "").orEmpty(),
                            initialKeywords = metaPrefs.getString("keywords:${currentAsset.id}", "").orEmpty(),
                            onCaptionChange = { caption ->
                                metaPrefs.edit().putString("caption:${currentAsset.id}", caption).apply()
                            },
                            onKeywordsChange = { kw ->
                                metaPrefs.edit().putString("keywords:${currentAsset.id}", kw).apply()
                            },
                            onTapPhotoToClose = { setInfoOpen(false, 0f) },
                            onOpenAdjustDate = { adjustDateOpen = true },
                            onOpenAdjustLocation = { adjustLocationOpen = true },
                        )
                    }
                }
            },
            overlayContent = {
                // Official iOS Photos behavior: zooming in smoothly hides ALL top & bottom chrome bars!
                val showTopChrome = chromeVisible && !currentPageZoomed && chromeAlpha > 0.02f && infoProgressValue < 0.55f
                val showBottomChrome = !currentPageZoomed && maxOf(chromeAlpha, heroBarAlpha * infoProgressValue.coerceIn(0f, 1f)) > 0.02f
                val showFilmstrip = chromeVisible && !currentPageZoomed && chromeAlpha > 0.02f && infoProgressValue < 0.55f && assets.size > 1

                // Top Liquid Glass Chrome: [Back]   [Date/Time]   [... Menu]
                // Live Photo gray pill sits in its own row directly BELOW the Back button (matches iOS Photos IMG_5223 / IMG_5224).
                if (showTopChrome) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .graphicsLayer {
                                val pInfo = infoProgressValue.coerceIn(0f, 1f)
                                alpha = chromeAlpha * (1f - pInfo * 2.2f).coerceIn(0f, 1f)
                            }
                            .padding(top = statusBarTop + 10.dp, start = 16.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        GlasmioIconButton(
                            onClick = requestDismiss,
                            size = 44.dp,
                            style = GlassSurfaceStyle.Navigation,
                            sampleBackdrop = allowLiveGlassSampling,
                        ) {
                            SfIcon("chevron.left", "返回", size = 20.dp, tint = colors.content)
                        }

                        GlassSurface(
                            shape = Capsule(),
                            style = GlassSurfaceStyle.Navigation,
                            sampleBackdrop = allowLiveGlassSampling,
                            modifier = Modifier
                                .height(44.dp)
                                .weight(1f, fill = false)
                                .padding(horizontal = 8.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterVertically),
                            ) {
                                Text(
                                    text = PhotoFormatters.dateTitle(currentAsset.takenAtSec),
                                    style = TextStyle(
                                        fontSize = 14.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.content,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    text = buildString {
                                        append(PhotoFormatters.timeSubtitle(currentAsset.takenAtSec))
                                        currentAsset.locationLabel?.takeIf { it.isNotBlank() }?.let {
                                            append(" · ")
                                            append(it)
                                        }
                                    },
                                    style = TextStyle(
                                        fontSize = 11.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = subtitleColor,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier.glasmioMenuAnchor(
                                state = moreAnchorState,
                                onOpenMenu = { moreMenuOpen = true },
                            ),
                        ) {
                        GlasmioIconButton(
                            onClick = { moreMenuOpen = true },
                            size = 44.dp,
                            style = GlassSurfaceStyle.Navigation,
                            sampleBackdrop = allowLiveGlassSampling,
                        ) {
                            SfIcon(
                                systemName = "ellipsis",
                                contentDescription = "更多操作",
                                size = 21.dp,
                                tint = colors.content,
                            )
                        }
                    }
                }
                }

                // Authentic iOS Photos gray Live Photo mode switcher pill BELOW the Back button
                // (never turns blue while playing; tapping opens the 5-option Live effect dropdown).
                if (showTopChrome && currentAsset.isLive && !currentAsset.isVideo) {
                    val activeMode = liveModeByAssetId[currentAsset.id] ?: LivePhotoMode.LIVE
                    val pillBg = if (useDarkChrome) {
                        Color(0xFF2C2C2E).copy(alpha = 0.86f)
                    } else {
                        Color(0xFFF2F2F7).copy(alpha = 0.92f)
                    }
                    val pillBorder = if (useDarkChrome) {
                        Color.White.copy(alpha = 0.14f)
                    } else {
                        Color.Black.copy(alpha = 0.06f)
                    }
                    val pillInk = if (useDarkChrome) {
                        Color.White.copy(alpha = 0.82f)
                    } else {
                        Color(0xFF6E6E73)
                    }
                    val pulseTransition = rememberInfiniteTransition(label = "livePillPulse")
                    val pulseScale by pulseTransition.animateFloat(
                        initialValue = 0.90f,
                        targetValue = 1.15f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(520),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "livePillPulseScale",
                    )
                    val pulseAlpha by pulseTransition.animateFloat(
                        initialValue = 0.58f,
                        targetValue = 1.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(520),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "livePillPulseAlpha",
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .graphicsLayer {
                                val pInfo = infoProgressValue.coerceIn(0f, 1f)
                                alpha = chromeAlpha * (1f - pInfo * 2.2f).coerceIn(0f, 1f)
                            }
                            .padding(top = statusBarTop + 62.dp, start = 16.dp),
                    ) {
                        GlasmioMenu(
                            expanded = liveModeMenuOpen,
                            onExpandedChange = { liveModeMenuOpen = it },
                            itemCount = LivePhotoMode.entries.size,
                            menuWidth = 196.dp,
                            heightOverride = 240.dp,
                            keepAnchorVisible = true,
                            fullScreen = true,
                            anchor = { open ->
                                Row(
                                    modifier = Modifier
                                        .height(26.dp)
                                        .clip(Capsule())
                                        .background(pillBg)
                                        .border(0.6.dp, pillBorder, Capsule())
                                        .clickable(onClick = open)
                                        .padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (liveLoading) {
                                        CircularProgressIndicator(
                                            color = pillInk,
                                            strokeWidth = 1.5.dp,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    } else {
                                        SfIcon(
                                            systemName = activeMode.systemName,
                                            contentDescription = "实况模式",
                                            size = 14.dp,
                                            tint = pillInk,
                                            modifier = Modifier.graphicsLayer {
                                                val s = if (livePlaying) pulseScale else 1f
                                                scaleX = s
                                                scaleY = s
                                                alpha = if (livePlaying) pulseAlpha else 1f
                                            },
                                        )
                                    }
                                    Text(
                                        text = activeMode.pillLabel,
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = pillInk,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            lineHeightStyle = LineHeightStyle(
                                                alignment = LineHeightStyle.Alignment.Center,
                                                trim = LineHeightStyle.Trim.Both,
                                            ),
                                        ),
                                        maxLines = 1,
                                    )
                                    SfIcon(
                                        systemName = "chevron.down",
                                        contentDescription = null,
                                        size = 9.dp,
                                        tint = pillInk,
                                    )
                                }
                            },
                        ) { childBackdrop, close ->
                            LivePhotoMode.entries.forEach { mode ->
                                val selected = mode == activeMode
                                GlasmioMenuItem(
                                    title = mode.menuTitle,
                                    backdrop = childBackdrop,
                                    icon = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier.size(14.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (selected) {
                                                    SfIcon(
                                                        systemName = "checkmark",
                                                        contentDescription = null,
                                                        size = 13.dp,
                                                        tint = colors.content,
                                                    )
                                                }
                                            }
                                            SfIcon(
                                                systemName = mode.systemName,
                                                contentDescription = null,
                                                size = 19.dp,
                                                tint = colors.content,
                                            )
                                        }
                                    },
                                    onClick = {
                                        liveModeByAssetId[currentAsset.id] = mode
                                        close()
                                        when (mode) {
                                            LivePhotoMode.LIVE,
                                            LivePhotoMode.LOOP,
                                            LivePhotoMode.BOUNCE,
                                            -> livePlayRequestToken++
                                            LivePhotoMode.LONG_EXPOSURE,
                                            LivePhotoMode.OFF,
                                            -> liveStopRequestToken++
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                // Subtle iOS Photos indicator whenever an iCloud photo is still displaying its thumbnail
                // placeholder (original/HD not yet downloaded) or failed to fetch the full image.
                AnimatedVisibility(
                    visible = !currentAsset.isVideo && currentAsset.source == PhotoSource.ICLOUD &&
                        (fullResLoading || fullResError) && !showInfoLayer && chromeAlpha > 0.02f,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            bottom = if (showBottomChrome) navBarBottom + 122.dp else navBarBottom + 24.dp,
                            end = 16.dp,
                        ),
                ) {
                    GlassSurface(
                        shape = Capsule(),
                        style = GlassSurfaceStyle.Navigation,
                        sampleBackdrop = allowLiveGlassSampling,
                        onClick = if (fullResError) ({ fullResRetryToken++ }) else null,
                        modifier = Modifier.height(30.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (fullResLoading && !fullResError) {
                                CircularProgressIndicator(
                                    color = colors.content,
                                    strokeWidth = 1.6.dp,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "高清图下载中",
                                    color = colors.content,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            } else {
                                SfIcon(
                                    systemName = "exclamationmark.triangle",
                                    contentDescription = null,
                                    size = 12.dp,
                                    tint = PhotosPalette.DestructiveRed,
                                )
                                Text(
                                    text = "原图加载失败 · 重试",
                                    color = colors.content,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                // Authentic iOS Photos "..." Cascading Menu
                if (moreMenuOpen) {
                    val addToChildren = buildList {
                        customAlbums.forEach { album ->
                            add(
                                GlasmioCascadingMenuItem(
                                    title = album.title,
                                    systemName = "folder",
                                    subtitle = "${album.count}个项目",
                                    onClick = { onAddToCustomAlbum(album.id, currentAsset) },
                                ),
                            )
                        }
                        add(
                            GlasmioCascadingMenuItem(
                                title = "新建相簿…",
                                systemName = "folder.badge.plus",
                                separatorBefore = customAlbums.isNotEmpty(),
                                onClick = { onRequestCreateAlbumForAsset(currentAsset) },
                            ),
                        )
                    }

                    val menuItems = buildList {
                        add(
                            GlasmioCascadingMenuItem(
                                title = if (playingSlideshow) "停止幻灯片放映" else "开始播放幻灯片放映",
                                systemName = if (playingSlideshow) "pause.fill" else "play.rectangle",
                                onClick = {
                                    playingSlideshow = !playingSlideshow
                                    if (playingSlideshow) chromeVisible = false
                                },
                            ),
                        )
                        add(
                            GlasmioCascadingMenuItem(
                                title = "添加到",
                                systemName = "folder.badge.plus",
                                separatorBefore = true,
                                children = addToChildren,
                            ),
                        )
                        add(
                            GlasmioCascadingMenuItem(
                                title = "调整日期与时间",
                                systemName = "calendar.badge.clock",
                                separatorBefore = true,
                                onClick = { adjustDateOpen = true },
                            ),
                        )
                        add(
                            GlasmioCascadingMenuItem(
                                title = "调整位置",
                                systemName = "mappin.and.ellipse",
                                onClick = { adjustLocationOpen = true },
                            ),
                        )
                        if (currentAsset.source == PhotoSource.ICLOUD) {
                            add(
                                GlasmioCascadingMenuItem(
                                    title = if (currentAsset.isVideo) "保存原始视频到本机" else "保存原图到本机",
                                    systemName = "square.and.arrow.down",
                                    separatorBefore = true,
                                    onClick = { onSaveOriginal(currentAsset) },
                                ),
                            )
                        }
                        if (currentAsset.source == PhotoSource.LOCAL && hasICloudSession) {
                            add(
                                GlasmioCascadingMenuItem(
                                    title = "上传到 iCloud 照片",
                                    systemName = "icloud.and.arrow.up",
                                    separatorBefore = true,
                                    onClick = { onUploadLocalToICloud(currentAsset) },
                                ),
                            )
                        }
                    }

                    GlasmioCascadingMenu(
                        anchorBounds = moreAnchorState.bounds,
                        menuAnchorState = moreAnchorState,
                        title = "照片操作",
                        expandedDescription = "已展开",
                        collapsedDescription = "已折叠",
                        useAccentIcons = false,
                        headerActions = listOf(
                            GlasmioCascadingMenuItem(
                                title = "拷贝",
                                systemName = "doc.on.doc",
                                onClick = { onCopy(currentAsset) },
                            ),
                            GlasmioCascadingMenuItem(
                                title = "复制",
                                systemName = "plus.square.on.square",
                                onClick = { onDuplicate(currentAsset) },
                            ),
                            GlasmioCascadingMenuItem(
                                title = if (currentAsset.isHidden) "取消隐藏" else "隐藏",
                                systemName = if (currentAsset.isHidden) "eye" else "eye.slash",
                                onClick = { onToggleHidden(currentAsset) },
                            ),
                        ),
                        items = menuItems,
                        onDismiss = { moreMenuOpen = false },
                    )
                }

                // Bottom Thumbnail Filmstrip Scrubber (official iOS Photos swipe-to-scrub strip)
                if (showFilmstrip) {
                    PhotoViewerFilmstripScrubber(
                        assets = assets,
                        currentPage = pagerState.currentPage,
                        onScrubToPage = { target ->
                            val next = if (target != pagerState.currentPage) target else return@PhotoViewerFilmstripScrubber
                            scope.launch { pagerState.scrollToPage(next) }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .graphicsLayer {
                                val pInfo = infoProgressValue.coerceIn(0f, 1f)
                                alpha = chromeAlpha * (1f - pInfo * 2.4f).coerceIn(0f, 1f)
                                translationY = pInfo * with(density) { 18.dp.toPx() }
                            }
                            .padding(bottom = navBarBottom + 74.dp),
                    )
                }

                // Bottom Liquid Glass Action Bar (ALWAYS on TOP Z-order, even when Info panel is open!):
                // [Share 44dp]    [Heart 44dp | Info (hollow/filled) 44dp]    [Trash (3-line) 44dp]
                if (showBottomChrome) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .graphicsLayer {
                                val pInfo = infoProgressValue.coerceIn(0f, 1f)
                                alpha = maxOf(chromeAlpha, heroBarAlpha * pInfo)
                            }
                            .padding(bottom = navBarBottom + 18.dp, start = 20.dp, end = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlasmioIconButton(
                            onClick = { onShare(currentAsset) },
                            size = 44.dp,
                            style = GlassSurfaceStyle.Navigation,
                            sampleBackdrop = allowLiveGlassSampling,
                        ) {
                            SfIcon("square.and.arrow.up", "分享", size = 20.dp, tint = colors.content)
                        }

                        GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                            GlasmioIconButton(
                                onClick = { onToggleFavorite(currentAsset) },
                                size = 44.dp,
                                sampleBackdrop = allowLiveGlassSampling,
                            ) {
                                SfIcon(
                                    systemName = if (currentAsset.isFavorite) "heart.fill" else "heart",
                                    contentDescription = "收藏",
                                    size = 20.dp,
                                    tint = if (currentAsset.isFavorite) PhotosPalette.HeartPink else colors.content,
                                )
                            }
                            GlasmioIconButton(
                                onClick = { setInfoOpen(!infoOpen, 0f) },
                                size = 44.dp,
                                sampleBackdrop = allowLiveGlassSampling,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    SfIcon(
                                        systemName = "info.circle",
                                        contentDescription = if (infoOpen) null else "照片简介",
                                        size = 20.dp,
                                        tint = colors.content,
                                        modifier = Modifier.graphicsLayer {
                                            alpha = (1f - infoProgressValue.coerceIn(0f, 1f))
                                        },
                                    )
                                    SfIcon(
                                        systemName = "info.circle.fill",
                                        contentDescription = if (infoOpen) "关闭照片简介" else null,
                                        size = 20.dp,
                                        tint = colors.content,
                                        modifier = Modifier.graphicsLayer {
                                            alpha = infoProgressValue.coerceIn(0f, 1f)
                                        },
                                    )
                                }
                            }
                        }

                        GlasmioIconButton(
                            onClick = { onDelete(currentAsset) },
                            size = 44.dp,
                            style = GlassSurfaceStyle.Navigation,
                            sampleBackdrop = allowLiveGlassSampling,
                        ) {
                            SfIcon("trash", "删除", size = 20.dp, tint = colors.content)
                        }
                    }
                }

                // Modal Sheets for Adjust Date & Time / Adjust Location
                GlasmioBackdropProvider(sheetBackdrop) {
                    AdjustDateTimeSheet(
                        visible = adjustDateOpen,
                        initialEpochSec = currentAsset.takenAtSec,
                        onSave = { newSec ->
                            onAdjustDateTime(currentAsset, newSec)
                            adjustDateOpen = false
                        },
                        onDismiss = { adjustDateOpen = false },
                    )

                    AdjustLocationSheet(
                        visible = adjustLocationOpen,
                        initialLocation = currentAsset.locationLabel.orEmpty(),
                        onSave = { loc ->
                            onAdjustLocation(currentAsset, loc)
                            adjustLocationOpen = false
                        },
                        onDismiss = { adjustLocationOpen = false },
                    )
                }
            },
        )
    }
}

/**
 * Authentic iOS 26 Photos Info Panel:
 * - Square 1:1 cropped photo at top
 * - 「添加说明」 rounded pill input
 * - EXIF & Media card (Date/Filename + 调整, Camera + Format Badge + Live icon, Lens + MP/Resolution/Size, 5-column EXIF strip)
 * - 「添加位置…」 card
 * - 「添加关键词」 card
 * Scrolls cleanly underneath the floating Liquid Glass bottom action bar.
 */
@Composable
private fun PhotoInfoPanel(
    asset: PhotoAsset,
    exif: PhotoExifSummary?,
    scrollState: ScrollState,
    scrollEnabled: Boolean,
    nestedScrollConnection: NestedScrollConnection,
    photoHeight: Dp,
    minCardsHeight: Dp,
    cardsSurfaceColor: Color,
    cardsTranslationY: () -> Float,
    initialCaption: String,
    initialKeywords: String,
    onCaptionChange: (String) -> Unit,
    onKeywordsChange: (String) -> Unit,
    onTapPhotoToClose: () -> Unit,
    onOpenAdjustDate: () -> Unit,
    onOpenAdjustLocation: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val cardBg = if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    val badgeBg = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val cardShape = ContinuousRoundedRectangle(22.dp)
    val tapInteraction = remember { MutableInteractionSource() }

    var caption by remember(asset.id, initialCaption) { mutableStateOf(initialCaption) }
    var keywords by remember(asset.id, initialKeywords) { mutableStateOf(initialKeywords) }
    var editingKeywords by remember(asset.id) { mutableStateOf(false) }

    val fullDateTime = remember(asset.takenAtSec) {
        val dt = Instant.ofEpochSecond(asset.takenAtSec).atZone(ZoneId.systemDefault())
        dt.format(DateTimeFormatter.ofPattern("yyyy年M月d日 EEEE a h:mm", Locale.CHINA))
    }

    val mpText = remember(asset.width, asset.height) {
        if (asset.width > 0 && asset.height > 0) {
            val mp = (asset.width.toLong() * asset.height.toLong()) / 1_000_000.0
            if (mp >= 1.0) "${mp.roundToInt()} MP" else String.format(Locale.US, "%.1f MP", mp)
        } else null
    }
    val resolutionText = if (asset.width > 0 && asset.height > 0) "${asset.width} × ${asset.height}" else null
    val sizeText = asset.sizeBytes?.let { bytes ->
        when {
            bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
            bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
    val specLine = listOfNotNull(mpText, resolutionText, sizeText).joinToString(" • ").ifEmpty { "未知分辨率" }
    val typeFallback = when {
        asset.isVideo -> "视频"
        asset.isLive -> "实况照片"
        asset.isScreenshot -> "截屏"
        else -> "照片"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(nestedScrollConnection)
            .verticalScroll(scrollState, enabled = scrollEnabled),
    ) {
        // 1. Transparent touch window over the live photo (tapping collapses Info; dragging pulls Info down).
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(photoHeight)
                .clickable(
                    interactionSource = tapInteraction,
                    indication = null,
                    onClick = onTapPhotoToClose,
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minCardsHeight)
                .graphicsLayer { translationY = cardsTranslationY() }
                .background(cardsSurfaceColor)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 2. 「添加说明」 Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(cardBg)
                    .padding(horizontal = 18.dp, vertical = 15.dp),
            ) {
                if (caption.isEmpty()) {
                    Text(
                        text = "添加说明",
                        fontSize = 16.sp,
                        color = colors.secondaryContent,
                    )
                }
                BasicTextField(
                    value = caption,
                    onValueChange = {
                        caption = it
                        onCaptionChange(it)
                    },
                    textStyle = TextStyle(fontSize = 16.sp, color = colors.content),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // 3. Main EXIF & Media Info Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(cardBg),
            ) {
                // Row A: Date/Time + Filename + 调整
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = fullDateTime,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.content,
                        )
                        asset.filename?.takeIf { it.isNotBlank() }?.let { name ->
                            Text(
                                text = name,
                                fontSize = 14.sp,
                                color = colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "调整",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenAdjustDate)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }

                HorizontalDivider(thickness = 0.5.dp, color = colors.separator)

                // Row B: Camera / Device + Format Pill + Live Photo Badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = exif?.cameraTitle ?: if (asset.source == PhotoSource.ICLOUD) "iCloud 照片" else "本机照片",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(badgeBg)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = exif?.formatBadge ?: "JPEG",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.content,
                            )
                        }
                        if (asset.isLive) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(badgeBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(
                                    systemName = "livephoto",
                                    contentDescription = "实况照片",
                                    size = 17.dp,
                                    tint = colors.content,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = colors.separator)

                // Row C: Lens + Megapixels • Resolution • File Size
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = exif?.lensTitle ?: typeFallback,
                        fontSize = 14.sp,
                        color = colors.secondaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = specLine,
                        fontSize = 14.sp,
                        color = colors.secondaryContent,
                    )
                }

                HorizontalDivider(thickness = 0.5.dp, color = colors.separator)

                // Row D: 5-Column EXIF Strip (ISO | mm | ev | ƒ | shutter)
                val exifColumns = listOf(
                    exif?.isoText ?: "ISO —",
                    exif?.focalText ?: "— mm",
                    exif?.evText ?: "0 ev",
                    exif?.apertureText ?: "ƒ—",
                    exif?.shutterText ?: "— s",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    exifColumns.forEachIndexed { idx, value ->
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .width(0.5.dp)
                                    .fillMaxHeight()
                                    .padding(vertical = 2.dp)
                                    .background(colors.separator),
                            )
                        }
                        Text(
                            text = value,
                            fontSize = 13.sp,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 2.dp),
                        )
                    }
                }
            }

            // 4. 「添加位置…」 Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(cardBg)
                    .clickable(onClick = onOpenAdjustLocation)
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val loc = asset.locationLabel
                val hasLoc = !loc.isNullOrBlank()
                Text(
                    text = if (hasLoc) loc else "添加位置…",
                    fontSize = 16.sp,
                    color = if (hasLoc) colors.content else colors.accent,
                    modifier = Modifier.weight(1f),
                )
                if (hasLoc) {
                    Text(
                        text = "调整",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.accent,
                    )
                }
            }

            // 5. 「添加关键词」 Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(cardBg)
                    .clickable { editingKeywords = true }
                    .padding(horizontal = 18.dp, vertical = 15.dp),
            ) {
                if (!editingKeywords && keywords.isEmpty()) {
                    Text(
                        text = "添加关键词",
                        fontSize = 16.sp,
                        color = colors.accent,
                    )
                } else {
                    if (keywords.isEmpty()) {
                        Text(
                            text = "输入关键词，例如：旅行、建筑…",
                            fontSize = 16.sp,
                            color = colors.secondaryContent,
                        )
                    }
                    BasicTextField(
                        value = keywords,
                        onValueChange = {
                            keywords = it
                            onKeywordsChange(it)
                        },
                        textStyle = TextStyle(fontSize = 16.sp, color = colors.content),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.height(navBarBottom + 92.dp))
        }
    }
}

@Composable
private fun AdjustDateTimeSheet(
    visible: Boolean,
    initialEpochSec: Long,
    onSave: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val zone = ZoneId.systemDefault()
    val initDt = remember(initialEpochSec, visible) {
        Instant.ofEpochSecond(initialEpochSec).atZone(zone).toLocalDateTime()
    }
    var dateText by remember(initialEpochSec, visible) {
        mutableStateOf(initDt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")))
    }
    var timeText by remember(initialEpochSec, visible) {
        mutableStateOf(initDt.format(DateTimeFormatter.ofPattern("HH:mm")))
    }
    var errorText by remember(visible) { mutableStateOf<String?>(null) }

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        fitContent = true,
        showGrabber = true,
        title = "调整日期与时间",
        topBar = {
            GlasmioSheetTopToolbar(
                title = "调整日期与时间",
                navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismiss) {
                        SfIcon("xmark", "取消", size = 16.dp, tint = colors.content)
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = sheetPadding.calculateTopPadding() + 6.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 12.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "日期 (YYYY-MM-DD)",
                style = IosTypography.footnote,
                color = colors.secondaryContent,
            )
            GlasmioTextField(
                value = dateText,
                onValueChange = { dateText = it; errorText = null },
                placeholder = "例如 2026-12-31",
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "时间 (HH:MM)",
                style = IosTypography.footnote,
                color = colors.secondaryContent,
            )
            GlasmioTextField(
                value = timeText,
                onValueChange = { timeText = it; errorText = null },
                placeholder = "例如 14:30",
                modifier = Modifier.fillMaxWidth(),
            )
            if (errorText != null) {
                Text(
                    text = errorText!!,
                    style = IosTypography.footnote,
                    color = colors.destructive,
                )
            }
            Spacer(Modifier.height(4.dp))
            GlasmioButton(
                onClick = {
                    val parsed = runCatching {
                        LocalDateTime.parse(
                            "${dateText.trim()}T${timeText.trim()}",
                            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"),
                        )
                    }.getOrNull()
                    if (parsed == null) {
                        errorText = "请按格式输入，例如 2026-12-31 与 14:30"
                    } else {
                        onSave(parsed.atZone(zone).toEpochSecond())
                    }
                },
                size = GlasmioButtonSize.Large,
                emphasis = GlassEmphasis.Prominent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("调整", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AdjustLocationSheet(
    visible: Boolean,
    initialLocation: String,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    var location by remember(initialLocation, visible) { mutableStateOf(initialLocation) }

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        fitContent = true,
        showGrabber = true,
        title = "调整位置",
        topBar = {
            GlasmioSheetTopToolbar(
                title = "调整位置",
                navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismiss) {
                        SfIcon("xmark", "取消", size = 16.dp, tint = colors.content)
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = sheetPadding.calculateTopPadding() + 6.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 12.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "输入地点名称（留空则清除位置）",
                style = IosTypography.footnote,
                color = colors.secondaryContent,
            )
            GlasmioTextField(
                value = location,
                onValueChange = { location = it },
                placeholder = "例如 上海 · 外滩",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            GlasmioButton(
                onClick = { onSave(location.trim().ifEmpty { null }) },
                size = GlasmioButtonSize.Large,
                emphasis = GlassEmphasis.Prominent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("保存位置", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ZoomablePhotoPage(
    asset: PhotoAsset,
    isCurrent: Boolean,
    heroSettled: Boolean,
    sourceThumbPx: Int,
    liveMode: LivePhotoMode,
    livePlayToken: Int,
    liveStopToken: Int,
    fullResRetryToken: Int = 0,
    onZoomStateChanged: (Boolean) -> Unit,
    onFullResStateChanged: (loading: Boolean, error: Boolean) -> Unit = { _, _ -> },
    onLivePlayingChanged: (Boolean) -> Unit,
    onLiveLoadingChanged: (Boolean) -> Unit = {},
    onLiveError: (String) -> Unit = {},
    onTap: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // Synchronous float states read only in graphicsLayer -> zero per-frame recomposition or Animatable contention.
    var scale by remember(asset.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(asset.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(asset.id) { mutableFloatStateOf(0f) }
    var animJob by remember(asset.id) { mutableStateOf<Job?>(null) }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    var lastHandledToken by remember(asset.id) { mutableStateOf(0) }
    var lastHandledStopToken by remember(asset.id) { mutableStateOf(0) }

    var liveVideoUri by remember(asset.id) { mutableStateOf<Uri?>(null) }
    var loadingLive by remember(asset.id) { mutableStateOf(false) }
    var playingLive by remember(asset.id) { mutableStateOf(false) }
    var liveVideoReady by remember(asset.id) { mutableStateOf(false) }
    var triggerCount by remember(asset.id) { mutableStateOf(0) }

    // Smooth Apple Photos-style crossfade & subtle breathing zoom during Live Photo playback
    val liveVideoAlpha by animateFloatAsState(
        targetValue = if (playingLive && liveVideoReady) 1f else 0f,
        animationSpec = tween(220),
        label = "liveVideoAlpha",
    )
    val livePulseScale by animateFloatAsState(
        targetValue = if (playingLive && liveVideoReady) 1.045f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 220f),
        label = "liveMotionScale",
    )

    fun clampOffsetX(raw: Float, s: Float): Float {
        val maxX = (pageSize.width * (s - 1f) / 2f).coerceAtLeast(0f)
        return raw.coerceIn(-maxX, maxX)
    }
    fun clampOffsetY(raw: Float, s: Float): Float {
        val maxY = (pageSize.height * (s - 1f) / 2f).coerceAtLeast(0f)
        return raw.coerceIn(-maxY, maxY)
    }

    fun animateTransformTo(targetScale: Float, targetX: Float, targetY: Float, stiffness: Float = 390f) {
        animJob?.cancel()
        val startScale = scale
        val startX = offsetX
        val startY = offsetY
        if (startScale == targetScale && startX == targetX && startY == targetY) return
        animJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = stiffness),
            ) { t, _ ->
                scale = startScale + (targetScale - startScale) * t
                offsetX = startX + (targetX - startX) * t
                offsetY = startY + (targetY - startY) * t
            }
        }
    }

    val isZoomed by remember(asset.id) { derivedStateOf { scale > 1.02f } }
    LaunchedEffect(isZoomed) {
        onZoomStateChanged(isZoomed)
    }

    // Respond to Live Photo dropdown mode changes / replay requests
    LaunchedEffect(livePlayToken) {
        if (livePlayToken > 0 && livePlayToken != lastHandledToken && asset.isLive && isCurrent) {
            lastHandledToken = livePlayToken
            if (liveMode != LivePhotoMode.OFF && liveMode != LivePhotoMode.LONG_EXPOSURE && !loadingLive) {
                triggerCount++
            }
        }
    }

    LaunchedEffect(liveStopToken, liveMode) {
        val explicitStop = liveStopToken > 0 && liveStopToken != lastHandledStopToken
        if (explicitStop) lastHandledStopToken = liveStopToken
        val modeDisabled = liveMode == LivePhotoMode.OFF || liveMode == LivePhotoMode.LONG_EXPOSURE
        if ((explicitStop || modeDisabled) && (playingLive || liveVideoReady)) {
            playingLive = false
            liveVideoReady = false
            onLivePlayingChanged(false)
        }
    }

    // Fetch / extract & play Live Photo motion video for BOTH iCloud and local Android Motion Photos
    LaunchedEffect(triggerCount) {
        if (triggerCount == 0 || !asset.isLive) return@LaunchedEffect
        if (liveVideoUri == null) {
            loadingLive = true
            onLiveLoadingChanged(true)
            val file = try {
                when (asset.source) {
                    PhotoSource.ICLOUD -> PhotoImageLoader.fetchCloudFile(
                        context,
                        asset.rawId,
                        PSize.VIDEO,
                        isVideo = true,
                    )
                    PhotoSource.LOCAL -> {
                        val uri = asset.localUri
                        if (uri != null) {
                            withContext(Dispatchers.IO) {
                                LocalMotionPhotoExtractor.extractVideoFile(
                                    context = context,
                                    uri = uri,
                                    cacheKey = asset.id,
                                    knownSize = asset.sizeBytes,
                                )
                            }
                        } else null
                    }
                }
            } catch (e: Throwable) {
                null
            }
            liveVideoUri = file?.let { Uri.fromFile(it) }
            loadingLive = false
            onLiveLoadingChanged(false)
        }
        if (liveVideoUri != null) {
            liveVideoReady = false
            playingLive = true
            onLivePlayingChanged(true)
        } else {
            onLivePlayingChanged(false)
            onLiveError("无法获取实况视频，请检查网络或确认该照片包含实况动态内容")
        }
    }

    LaunchedEffect(isCurrent) {
        if (!isCurrent) {
            if (playingLive) {
                playingLive = false
                liveVideoReady = false
                onLivePlayingChanged(false)
            }
            if (loadingLive) {
                loadingLive = false
                onLiveLoadingChanged(false)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { pageSize = it }
            .pointerInput(asset.id, asset.isLive, liveMode) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = {
                        val canPlayLive = liveMode != LivePhotoMode.OFF && liveMode != LivePhotoMode.LONG_EXPOSURE
                        if (asset.isLive && canPlayLive && scale <= 1.05f && !loadingLive) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            triggerCount++
                        }
                    },
                    onDoubleTap = { tapOffset ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (scale > 1.1f) {
                            animateTransformTo(1f, 0f, 0f, stiffness = 380f)
                        } else {
                            val targetScale = 2.6f
                            val cx = pageSize.width / 2f
                            val cy = pageSize.height / 2f
                            val targetX = clampOffsetX((cx - tapOffset.x) * (targetScale - 1f), targetScale)
                            val targetY = clampOffsetY((cy - tapOffset.y) * (targetScale - 1f), targetScale)
                            animateTransformTo(targetScale, targetX, targetY, stiffness = 380f)
                        }
                    },
                )
            }
            .pointerInput(asset.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var interacted = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount == 0) break

                        val curScale = scale
                        if (pressedCount >= 2 || curScale > 1.02f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (pressedCount >= 2) {
                                animJob?.cancel()
                                interacted = true
                                val newScale = (curScale * zoom).coerceIn(0.82f, 5.5f)
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val scaleRatio = if (curScale > 0.01f) newScale / curScale else 1f
                                val cx = pageSize.width / 2f
                                val cy = pageSize.height / 2f
                                val nextX = if (centroid != Offset.Unspecified) {
                                    offsetX * scaleRatio + (cx - centroid.x) * (scaleRatio - 1f) + pan.x
                                } else {
                                    offsetX * scaleRatio + pan.x
                                }
                                val nextY = if (centroid != Offset.Unspecified) {
                                    offsetY * scaleRatio + (cy - centroid.y) * (scaleRatio - 1f) + pan.y
                                } else {
                                    offsetY * scaleRatio + pan.y
                                }
                                scale = newScale
                                offsetX = if (newScale > 1f) clampOffsetX(nextX, newScale) else 0f
                                offsetY = if (newScale > 1f) clampOffsetY(nextY, newScale) else 0f
                                event.changes.forEach { it.consume() }
                            } else if (curScale > 1.02f && pan != Offset.Zero) {
                                animJob?.cancel()
                                interacted = true
                                offsetX = clampOffsetX(offsetX + pan.x, curScale)
                                offsetY = clampOffsetY(offsetY + pan.y, curScale)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                    if (interacted) {
                        val clampedScale = scale.coerceIn(1f, 5f)
                        if (clampedScale <= 1.02f && scale > 1.05f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        val targetX = if (clampedScale <= 1.02f) 0f else clampOffsetX(offsetX, clampedScale)
                        val targetY = if (clampedScale <= 1.02f) 0f else clampOffsetY(offsetY, clampedScale)
                        animateTransformTo(clampedScale, targetX, targetY, stiffness = 400f)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Still photo underneath (scales smoothly during pinch AND subtly pulses during Live Photo playback).
        // Reports Coil loading/error state so user clearly sees when only a thumbnail placeholder is displayed.
        val baseFullReq = rememberAssetFullRequest(asset, 2048, sourceThumbPx = sourceThumbPx)
        androidx.compose.runtime.key(asset.id, fullResRetryToken) {
            AsyncImage(
                model = baseFullReq,
                imageLoader = PhotoImageLoader.get(context),
                contentDescription = asset.filename,
                contentScale = ContentScale.Fit,
                onLoading = {
                    if (asset.source == PhotoSource.ICLOUD) onFullResStateChanged(true, false)
                },
                onSuccess = {
                    onFullResStateChanged(false, false)
                },
                onError = {
                    if (asset.source == PhotoSource.ICLOUD) onFullResStateChanged(false, true)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale * livePulseScale
                        scaleY = scale * livePulseScale
                        translationX = offsetX
                        translationY = offsetY
                    },
            )
        }

        val liveUri = liveVideoUri
        if (playingLive && liveUri != null && isCurrent) {
            val shouldLoop = liveMode == LivePhotoMode.LOOP || liveMode == LivePhotoMode.BOUNCE
            PhotosTextureVideoSurface(
                videoUri = liveUri,
                isPlaying = true,
                looping = shouldLoop,
                onFirstFrame = { liveVideoReady = true },
                onCompletion = {
                    if (!shouldLoop) {
                        liveVideoReady = false
                        playingLive = false
                        onLivePlayingChanged(false)
                    }
                },
                onError = {
                    liveVideoReady = false
                    playingLive = false
                    onLivePlayingChanged(false)
                    onLiveError("实况视频播放失败，请稍后重试")
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = liveVideoAlpha
                        scaleX = scale * livePulseScale
                        scaleY = scale * livePulseScale
                        translationX = offsetX
                        translationY = offsetY
                    },
            )
        }
    }
}

/**
 * Official iOS Photos bottom horizontal thumbnail scrubber strip allowing smooth tap or
 * finger-scrubbing directly across the library without swiping full pages one by one.
 */
@Composable
private fun PhotoViewerFilmstripScrubber(
    assets: List<PhotoAsset>,
    currentPage: Int,
    onScrubToPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var lastCenteredPage by remember { mutableStateOf(currentPage) }
    var userScrubActive by remember { mutableStateOf(false) }
    var programmaticScrollCount by remember { mutableStateOf(0) }

    // Distinguish real finger drags/flings on the filmstrip from programmatic animateScrollToItem()
    // calls triggered by swiping the main HorizontalPager — otherwise the strip's own settle
    // animation emits the old centered index back to pagerState.scrollToPage() and snaps it back!
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userScrubActive = true
            }
        }
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) {
            userScrubActive = false
        }
    }

    // Native smooth momentum scrubbing: ONLY reacts when the user actually dragged the filmstrip.
    LaunchedEffect(listState, assets.size) {
        androidx.compose.runtime.snapshotFlow {
            if (!userScrubActive || programmaticScrollCount > 0 || !listState.isScrollInProgress) {
                return@snapshotFlow null
            }
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2) - center)
            }?.index
        }.collect { centeredIdx ->
            if (centeredIdx != null && centeredIdx in assets.indices && centeredIdx != lastCenteredPage) {
                lastCenteredPage = centeredIdx
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onScrubToPage(centeredIdx)
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(40.dp)) {
        // Exact half viewport width minus half the active slot (40dp width + 5dp*2 horizontal padding = 50dp -> 25dp)
        val sidePad = (maxWidth / 2 - 25.dp).coerceAtLeast(16.dp)

        // When main pager switches pages (not from scrubbing the strip), keep strip dead-centered on active photo
        LaunchedEffect(currentPage, sidePad) {
            if (!userScrubActive && currentPage != lastCenteredPage) {
                val target = currentPage.coerceIn(0, (assets.size - 1).coerceAtLeast(0))
                lastCenteredPage = target
                programmaticScrollCount++
                try {
                    runCatching { listState.animateScrollToItem(target, scrollOffset = 0) }
                } finally {
                    programmaticScrollCount = (programmaticScrollCount - 1).coerceAtLeast(0)
                }
            }
        }
        // Initial placement dead center on frame 0
        LaunchedEffect(Unit) {
            val target = currentPage.coerceIn(0, (assets.size - 1).coerceAtLeast(0))
            lastCenteredPage = target
            programmaticScrollCount++
            try {
                runCatching { listState.scrollToItem(target, scrollOffset = 0) }
            } finally {
                programmaticScrollCount = (programmaticScrollCount - 1).coerceAtLeast(0)
            }
        }

        val scopeStrip = rememberCoroutineScope()
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = sidePad),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(
                items = assets,
                key = { _, item -> "strip:${item.id}" },
            ) { index, asset ->
                val selected = index == currentPage
                val widthDp = if (selected) 40.dp else 22.dp
                val heightDp = if (selected) 36.dp else 30.dp
                Box(
                    modifier = Modifier
                        .padding(horizontal = if (selected) 5.dp else 0.dp)
                        .width(widthDp)
                        .height(heightDp)
                        .clip(RoundedCornerShape(if (selected) 5.dp else 2.dp))
                        .background(Color.Black.copy(alpha = 0.16f))
                        .clickable {
                            userScrubActive = false
                            lastCenteredPage = index
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onScrubToPage(index)
                            scopeStrip.launch {
                                programmaticScrollCount++
                                try {
                                    runCatching { listState.animateScrollToItem(index, scrollOffset = 0) }
                                } finally {
                                    programmaticScrollCount = (programmaticScrollCount - 1).coerceAtLeast(0)
                                }
                            }
                        },
                ) {
                    AsyncImage(
                        model = rememberAssetThumbRequest(asset, 96),
                        imageLoader = PhotoImageLoader.get(context),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
