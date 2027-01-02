package com.moss.photos.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.PhotoSource
import com.moss.photos.data.rememberAssetFullRequest
import com.moss.photos.data.rememberAssetThumbRequest
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import kotlinx.coroutines.delay
import uniffi.quince_mobile.PSize

private fun formatPhotosVideoDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
}

/**
 * Custom hardware-accelerated TextureView + MediaPlayer video surface ported from sibling Notes app.
 * Replaces native Android VideoView / MediaController so playback composes seamlessly under Liquid Glass
 * and Hero/pager/Live Photo crossfade animations with zero SurfaceView black-frame tearing.
 */
@Composable
fun PhotosTextureVideoSurface(
    videoUri: Uri,
    isPlaying: Boolean,
    looping: Boolean = false,
    playbackSpeed: Float = 1.0f,
    volumeFraction: Float = 1.0f,
    seekRequest: Pair<Int, Long>? = null,
    onFirstFrame: () -> Unit = {},
    onPrepared: (MediaPlayer, Int) -> Unit = { _, _ -> },
    onPositionUpdate: (Int) -> Unit = {},
    onCompletion: () -> Unit = {},
    onError: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var mediaPlayer by remember(videoUri) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(videoUri) { mutableStateOf(false) }

    DisposableEffect(videoUri) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            mediaPlayer = null
            prepared = false
        }
    }

    LaunchedEffect(mediaPlayer, prepared, looping) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        runCatching { mp.isLooping = looping }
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
        val v = volumeFraction.coerceIn(0f, 1f)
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
                    setTransform(Matrix().apply { setScale(scaleX, scaleY, viewW / 2f, viewH / 2f) })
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
                            mp.setDataSource(ctx, videoUri)
                            mp.setSurface(surface)
                            mp.isLooping = looping
                            mp.setOnVideoSizeChangedListener { _, w, h ->
                                vidW = w
                                vidH = h
                                updateTransform(this@apply.width, this@apply.height, w, h)
                            }
                            mp.setOnInfoListener { _, what, _ ->
                                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                                    onFirstFrame()
                                }
                                false
                            }
                            mp.setOnPreparedListener { ready ->
                                prepared = true
                                vidW = ready.videoWidth
                                vidH = ready.videoHeight
                                updateTransform(this@apply.width, this@apply.height, vidW, vidH)
                                val vol = volumeFraction.coerceIn(0f, 1f)
                                runCatching { ready.setVolume(vol, vol) }
                                if (playbackSpeed != 1.0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    runCatching {
                                        val p = ready.playbackParams
                                        p.speed = playbackSpeed
                                        ready.playbackParams = p
                                    }
                                }
                                onPrepared(ready, ready.duration.coerceAtLeast(0))
                                if (isPlaying) ready.start()
                                postDelayed({ onFirstFrame() }, 160L)
                            }
                            mp.setOnCompletionListener { onCompletion() }
                            mp.setOnErrorListener { _, _, _ ->
                                onError()
                                true
                            }
                            mp.prepareAsync()
                        }.onFailure {
                            onError()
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

/**
 * Full-featured Liquid Glass video surface for Photos Viewer matching Notes' `VideoQuickLookDialog` 1:1.
 * Includes TextureView playback, center transport controls, bottom scrubber + speed menu, and expandable volume pill.
 */
@Composable
fun PhotosVideoAssetPage(
    asset: PhotoAsset,
    isCurrent: Boolean,
    chromeVisible: Boolean,
    sourceThumbPx: Int,
    statusBarTop: Dp,
    navBarBottom: Dp,
    onToggleChrome: () -> Unit,
    onVideoError: (String) -> Unit,
) {
    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxStreamVol = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }

    var videoUri by remember(asset.id) { mutableStateOf<Uri?>(if (asset.source == PhotoSource.LOCAL) asset.localUri else null) }
    var downloading by remember(asset.id) { mutableStateOf(videoUri == null) }
    var failed by remember(asset.id) { mutableStateOf(false) }

    var isPlaying by remember(asset.id) { mutableStateOf(true) }
    var currentPosMs by remember(asset.id) { mutableIntStateOf(0) }
    var durationMs by remember(asset.id) { mutableIntStateOf(((asset.durationSec ?: 0.0) * 1000).toInt().coerceAtLeast(0)) }
    var volumeExpanded by remember(asset.id) { mutableStateOf(false) }
    var volumeFraction by remember {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxStreamVol
        mutableFloatStateOf((cur.toFloat() / maxStreamVol.toFloat()).coerceIn(0f, 1f))
    }
    var playbackSpeed by remember(asset.id) { mutableFloatStateOf(1.0f) }
    var showSpeedMenu by remember(asset.id) { mutableStateOf(false) }
    val speedMenuAnchor = rememberGlasmioMenuAnchorState()
    var seekReq by remember(asset.id) { mutableStateOf<Pair<Int, Long>?>(null) }

    fun applyVolume(frac: Float) {
        val clamped = frac.coerceIn(0f, 1f)
        volumeFraction = clamped
        val step = (clamped * maxStreamVol).toInt().coerceIn(0, maxStreamVol)
        runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0) }
    }

    fun seekBy(deltaMs: Int) {
        val target = (currentPosMs + deltaMs).coerceIn(0, durationMs.coerceAtLeast(0))
        currentPosMs = target
        seekReq = target to System.nanoTime()
    }

    fun seekToFraction(frac: Float) {
        if (durationMs <= 0) return
        val target = (frac.coerceIn(0f, 1f) * durationMs).toInt().coerceIn(0, durationMs)
        currentPosMs = target
        seekReq = target to System.nanoTime()
    }

    LaunchedEffect(asset.id, isCurrent) {
        if (!isCurrent) {
            isPlaying = false
            return@LaunchedEffect
        }
        if (asset.source == PhotoSource.ICLOUD && videoUri == null && !failed) {
            downloading = true
            val file = PhotoImageLoader.fetchCloudFile(context, asset.rawId, PSize.VIDEO, isVideo = true)
            if (file != null) {
                videoUri = Uri.fromFile(file)
                isPlaying = true
            } else {
                failed = true
                onVideoError("无法下载视频，请检查网络后重试")
            }
            downloading = false
        }
    }

    val volumeWidth by animateDpAsState(
        targetValue = if (volumeExpanded) 174.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "photosVideoVolumeWidth",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(asset.id) {
                detectTapGestures(
                    onTap = {
                        if (volumeExpanded) volumeExpanded = false
                        else onToggleChrome()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // Always keep poster frame underneath until video starts rendering
        AsyncImage(
            model = rememberAssetFullRequest(asset, 1080, sourceThumbPx = sourceThumbPx),
            imageLoader = PhotoImageLoader.get(context),
            contentDescription = asset.filename,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )

        val uri = videoUri
        if (uri != null && isCurrent) {
            PhotosTextureVideoSurface(
                videoUri = uri,
                isPlaying = isPlaying,
                looping = true,
                playbackSpeed = playbackSpeed,
                volumeFraction = volumeFraction,
                seekRequest = seekReq,
                onPrepared = { _, dur -> if (dur > 0) durationMs = dur },
                onPositionUpdate = { pos -> currentPosMs = pos },
                onError = {
                    failed = true
                    onVideoError("视频播放失败，请稍后重试")
                },
            )
        }

        // Download progress pill while fetching video from iCloud
        if (downloading) {
            GlassSurface(
                shape = CircleShape,
                style = GlassSurfaceStyle.Navigation,
                sampleBackdrop = false,
                modifier = Modifier.height(40.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Text("正在下载视频…", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Notes-parity Liquid Glass Video Controls (shown smoothly when chrome is visible and video is ready)
        AnimatedVisibility(
            visible = chromeVisible && uri != null && isCurrent && !downloading,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                // Center transport controls: -10s | Play/Pause | +10s
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    GlassSurface(
                        style = GlassSurfaceStyle.Navigation,
                        shape = CircleShape,
                        sampleBackdrop = false,
                        onClick = { seekBy(-10_000) },
                        modifier = Modifier.size(50.dp),
                    ) {
                        SfIcon("gobackward.10", "后退10秒", tint = Color.White, size = 24.dp)
                    }
                    GlassSurface(
                        style = GlassSurfaceStyle.Navigation,
                        shape = CircleShape,
                        sampleBackdrop = false,
                        onClick = {
                            if (!isPlaying && durationMs > 0 && currentPosMs >= durationMs - 200) {
                                currentPosMs = 0
                                seekReq = 0 to System.nanoTime()
                            }
                            isPlaying = !isPlaying
                        },
                        modifier = Modifier.size(68.dp),
                    ) {
                        SfIcon(
                            systemName = if (isPlaying) "pause.fill" else "play.fill",
                            contentDescription = if (isPlaying) "暂停" else "播放",
                            tint = Color.White,
                            size = 30.dp,
                            modifier = Modifier.offset(x = if (isPlaying) 0.dp else 2.dp),
                        )
                    }
                    GlassSurface(
                        style = GlassSurfaceStyle.Navigation,
                        shape = CircleShape,
                        sampleBackdrop = false,
                        onClick = { seekBy(10_000) },
                        modifier = Modifier.size(50.dp),
                    ) {
                        SfIcon("goforward.10", "前进10秒", tint = Color.White, size = 24.dp)
                    }
                }

                // Bottom-area Liquid Glass scrubber bar + speed menu + expandable volume pill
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

                // Expandable volume pill floated cleanly above bottom scrubber on right
                GlassSurface(
                    style = GlassSurfaceStyle.Navigation,
                    shape = CircleShape,
                    sampleBackdrop = false,
                    onClick = if (!volumeExpanded) ({ volumeExpanded = true }) else null,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = statusBarTop + 62.dp, end = 16.dp)
                        .width(volumeWidth)
                        .height(44.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = if (volumeExpanded) 12.dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (volumeExpanded) Arrangement.spacedBy(8.dp) else Arrangement.Center,
                    ) {
                        if (volumeExpanded) {
                            var sliderW by remember { mutableIntStateOf(1) }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .onSizeChanged { sliderW = it.width.coerceAtLeast(1) }
                                    .pointerInput(Unit) {
                                        detectTapGestures { offset -> applyVolume(offset.x / sliderW.toFloat()) }
                                    }
                                    .pointerInput(Unit) {
                                        detectHorizontalDragGestures { change, _ ->
                                            change.consume()
                                            applyVolume(change.position.x / sliderW.toFloat())
                                        }
                                    },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0x55FFFFFF))) {
                                    Box(Modifier.fillMaxWidth(volumeFraction.coerceIn(0f, 1f)).height(5.dp).clip(CircleShape).background(Color.White))
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(if (volumeExpanded) 28.dp else 44.dp)
                                .clip(CircleShape)
                                .then(if (volumeExpanded) Modifier.clickable { volumeExpanded = false } else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon(
                                systemName = if (volumeFraction <= 0.01f) "speaker.slash.fill" else "speaker.wave.2.fill",
                                contentDescription = "音量",
                                tint = Color.White,
                                size = 19.dp,
                            )
                        }
                    }
                }

                // Scrubber bar + speed pill positioned cleanly above the viewer's filmstrip/bottom toolbar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = navBarBottom + 124.dp, start = 16.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassSurface(
                        style = GlassSurfaceStyle.Navigation,
                        shape = CircleShape,
                        sampleBackdrop = false,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = formatPhotosVideoDuration(currentPosMs.toLong()),
                                color = Color(0xD8FFFFFF),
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
                                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0x4DFFFFFF))) {
                                    Box(Modifier.fillMaxWidth(progress).height(5.dp).clip(CircleShape).background(Color.White))
                                }
                            }
                            Text(
                                text = "-" + formatPhotosVideoDuration(remainingMs.toLong()),
                                color = Color(0xD8FFFFFF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    GlassSurface(
                        style = GlassSurfaceStyle.Navigation,
                        shape = CircleShape,
                        sampleBackdrop = false,
                        onClick = { showSpeedMenu = true },
                        modifier = Modifier
                            .height(44.dp)
                            .widthIn(min = 44.dp)
                            .glasmioMenuAnchor(speedMenuAnchor),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (speedLabel != null) 12.dp else 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SfIcon("gauge.with.dots.needle.67percent", "播放速度", tint = Color.White, size = 19.dp)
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
                anchorBounds = speedMenuAnchor.bounds ?: Rect(700f, 1500f, 920f, 1600f),
                items = speeds.map { (rate, label) ->
                    GlasmioCascadingMenuItem(
                        title = label,
                        systemName = if (playbackSpeed == rate) "checkmark" else null,
                        onClick = {
                            playbackSpeed = rate
                            showSpeedMenu = false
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
}
