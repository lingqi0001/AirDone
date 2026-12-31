package io.github.neoruaa.glasmio.ui

import android.os.Build
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import android.view.RoundedCorner
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow

/**
 * Tuning parameters for [GlasmioFluidZoomHost].
 *
 * Defaults follow iOS Fluid Zoom Transition:
 * - Enter settles in ~450-550ms with quick initial response and smooth deceleration.
 * - Exit settles in ~350-450ms with controlled deceleration into the source card.
 */
@Immutable
data class GlasmioFluidZoomConfig(
    val enterSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.88f,
        stiffness = 160f,
        visibilityThreshold = 0.0005f,
    ),
    val exitSpring: AnimationSpec<Float> = spring(
        dampingRatio = 1.0f,
        stiffness = 195f,
        visibilityThreshold = 0.0005f,
    ),
    val recoverSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.88f,
        stiffness = 200f,
        visibilityThreshold = 0.0005f,
    ),
    val recoverOffsetSpring: AnimationSpec<Offset> = spring(
        dampingRatio = 0.88f,
        stiffness = 200f,
        visibilityThreshold = Offset(0.5f, 0.5f),
    ),
    val backgroundHiddenScale: Float = 0.82f,
    val backgroundDimAlpha: Float = 0.22f,
    val sourceCornerRadius: Dp = 18.dp,
    val movingCornerRadius: Dp = 0.dp,
    val detachedCornerRadius: Dp = 36.dp,
    val containerMinAlpha: Float = 0.65f,
    val dismissDragThreshold: Dp = 140.dp,
    val dismissDistanceRange: Dp = 240.dp,
    val dismissVelocityThreshold: Dp = 900.dp,
    val enableDragToDismiss: Boolean = true,
    val enablePredictiveBack: Boolean = true,
)

/** Per-frame geometry snapshot read inside draw/graphicsLayer scopes without recomposing lists. */
@Immutable
data class GlasmioFluidZoomFrame(
    val progress: Float,
    val rawProgress: Float,
    val outerRect: Rect,
    val sourceRect: Rect,
    val hostSize: Size,
    val topStartRadiusPx: Float,
    val topEndRadiusPx: Float,
    val bottomEndRadiusPx: Float,
    val bottomStartRadiusPx: Float,
    val outerContainerAlpha: Float,
    val isFallbackDismiss: Boolean,
    val isSettledOpen: Boolean,
    val isDragging: Boolean,
    val dragFraction: Float,
    val dragScale: Float = 1f,
    val sourceTopRadiusPx: Float = 0f,
    val sourceBottomRadiusPx: Float = 0f,
    // Layout follows the flight, independent of the dimming caused by a finger pull.
    val layoutProgress: Float = rawProgress.coerceIn(0f, 1f),
)

@Stable
class GlasmioFluidZoomState<K : Any> internal constructor(
    internal val scope: CoroutineScope,
    internal val config: GlasmioFluidZoomConfig,
) {
    var activeKey by mutableStateOf<K?>(null)
        private set

    var isClosing by mutableStateOf(false)
        private set

    /** Scales the background dim for the current zoom (0 = no dim, e.g. a card that grows into a lit page). */
    var backgroundDimScale by mutableFloatStateOf(1f)

    var isDragging by mutableStateOf(false)
        internal set

    var isPredictiveBacking by mutableStateOf(false)
        internal set

    internal val openProgress = Animatable(0f)
    internal val gesturePull = Animatable(0f)
    internal val gestureOffset = Animatable(Offset.Zero, Offset.VectorConverter)
    internal var liveGestureActive by mutableStateOf(false)
    internal var liveGesturePull by mutableFloatStateOf(0f)
    internal var liveGestureOffset by mutableStateOf(Offset.Zero)

    private val currentPullValue: Float
        get() = if (liveGestureActive) liveGesturePull else gesturePull.value

    private val currentOffsetValue: Offset
        get() = if (liveGestureActive) liveGestureOffset else gestureOffset.value

    internal var hostOriginInRoot by mutableStateOf(Offset.Zero)
    internal var hostSize by mutableStateOf(Size.Zero)
    internal var densityPx by mutableFloatStateOf(1f)
    private var sourceRadius by mutableStateOf(config.sourceCornerRadius)
    private val sourceCorners = HashMap<K, Pair<Dp, Dp>>()
    private var sourceTopRadius by mutableStateOf(config.sourceCornerRadius)
    private var sourceBottomRadius by mutableStateOf(config.sourceCornerRadius)
    internal var windowTopLeftRadiusPx by mutableFloatStateOf(0f)
    internal var windowTopRightRadiusPx by mutableFloatStateOf(0f)
    internal var windowBottomRightRadiusPx by mutableFloatStateOf(0f)
    internal var windowBottomLeftRadiusPx by mutableFloatStateOf(0f)

    internal val sourceBounds = HashMap<K, Rect>()
    private var snapshotOriginBounds by mutableStateOf<Rect?>(null)
    private var dismissStartRect by mutableStateOf<Rect?>(null)
    private var dismissStartProgress by mutableFloatStateOf(1f)
    private var dismissStartLayout by mutableFloatStateOf(1f)
    private var dismissStartListScale by mutableFloatStateOf(1f)
    private var dismissStartTopLeftRadiusPx by mutableFloatStateOf(0f)
    private var dismissStartTopRightRadiusPx by mutableFloatStateOf(0f)
    private var dismissStartBottomRightRadiusPx by mutableFloatStateOf(0f)
    private var dismissStartBottomLeftRadiusPx by mutableFloatStateOf(0f)
    internal var listPivotInHost by mutableStateOf<Offset?>(null)
    internal var isFallbackDismiss by mutableStateOf(false)
        private set

    private var animationJob: Job? = null

    /** Effective zoom progress [0..1], combining open spring with interactive pull-down/predictive back. */
    val effectiveProgress: Float
        get() {
            val open = openProgress.value.coerceIn(0f, 1.05f)
            if (isClosing) return open.coerceIn(0f, 1f)
            val pull = currentPullValue.coerceIn(0f, 1f)
            return (open * (1f - pull * 0.50f)).coerceIn(0f, 1f)
        }

    /** True while an item is presented or animating. */
    val isActive: Boolean
        get() = activeKey != null && (openProgress.value > 0.001f || !isClosing)

    /** Source card in the background list is hidden while the overlay owns its visual representation. */
    val hiddenSourceKey: K?
        get() = if (activeKey != null && !isFallbackDismiss) activeKey else null

    /**
     * List-only scale transform:
     * - While opening (0..0.85), stays strictly 1.0f so the background list does not visibly move or animate.
     * - Once completely occluded behind the opaque detail screen (0.85..0.96), quietly shrinks in the
     *   background to [config.backgroundHiddenScale] (0.92f).
     * - When closing, scales 0.92f -> 1.0f with a non-linear fast-start / slow-finish curve, landing
     *   at exact 1.0f when the closing card returns to its row.
     */
    val listContentScale: Float
        get() {
            if (activeKey == null) return 1f
            if (isClosing) {
                val denom = dismissStartProgress.coerceAtLeast(0.05f)
                val closeT = 1f - (openProgress.value / denom).coerceIn(0f, 1f)
                // Gentle exponent on top of exitSpring (which is already fast-start / slow-end)
                // keeps the scale-up visible across the entire ~450ms exit without finishing early.
                val fastStartSlowEnd = 1f - (1f - closeT).pow(1.25f)
                return lerp(dismissStartListScale, 1f, fastStartSlowEnd)
            }
            val open = openProgress.value.coerceIn(0f, 1f)
            val pull = currentPullValue.coerceIn(0f, 1f)
            val hiddenScale = if (open >= 0.85f) {
                lerp(1f, config.backgroundHiddenScale, smoothstep(0.85f, 0.96f, open))
            } else {
                1f
            }
            return if (pull > 0f && hiddenScale < 1f) {
                lerp(hiddenScale, 1f, smoothstep(0f, 1f, pull) * 0.35f)
            } else {
                hiddenScale
            }
        }

    internal fun recordSourceBounds(key: K, rootBounds: Rect, ancestorScale: Float = 1f) {
        if (rootBounds.width <= 0f || rootBounds.height <= 0f) return
        val local = rootBounds.translate(-hostOriginInRoot)
        val pivot = listPivotInHost
        val unscaled = if (ancestorScale in 0.5f..0.9995f && pivot != null) {
            Rect(
                left = pivot.x + (local.left - pivot.x) / ancestorScale,
                top = pivot.y + (local.top - pivot.y) / ancestorScale,
                right = pivot.x + (local.right - pivot.x) / ancestorScale,
                bottom = pivot.y + (local.bottom - pivot.y) / ancestorScale,
            )
        } else {
            local
        }
        sourceBounds[key] = unscaled
    }

    internal fun removeSourceBounds(key: K) {
        sourceBounds.remove(key)
        sourceCorners.remove(key)
    }

    internal fun recordSourceCorners(key: K, top: Dp, bottom: Dp) {
        sourceCorners[key] = top to bottom
    }

    /** Returns true when [key] currently has registered bounds in the background host. */
    fun hasSourceBounds(key: K): Boolean = sourceBounds.containsKey(key)

    private fun resolveFallbackCenterRect(size: Size): Rect {
        val w = if (size.width > 0f) size.width else 1080f
        val h = if (size.height > 0f) size.height else 2200f
        return Rect(w * 0.06f, h * 0.44f, w * 0.94f, h * 0.54f)
    }

    private fun isVisibleInViewport(rect: Rect, size: Size): Boolean {
        if (rect.width <= 0f || rect.height <= 0f) return false
        if (size.width <= 0f || size.height <= 0f) return true
        return rect.bottom > 0f && rect.top < size.height && rect.right > 0f && rect.left < size.width
    }

    private fun currentTargetSourceRect(): Rect {
        val key = activeKey
        val live = key?.let { sourceBounds[it] }
        if (live != null && isVisibleInViewport(live, hostSize)) return live
        val snap = snapshotOriginBounds
        if (snap != null && isVisibleInViewport(snap, hostSize)) return snap
        return resolveFallbackCenterRect(hostSize)
    }

    private fun computeGestureTargetRect(fullRect: Rect): Rect {
        val pull = currentPullValue.coerceIn(0f, 1f)
        val offset = currentOffsetValue
        if (pull <= 0.0001f && offset == Offset.Zero) return fullRect
        val scale = lerp(1f, 0.78f, pull)
        val newW = fullRect.width * scale
        val newH = fullRect.height * scale
        val centerX = fullRect.center.x + offset.x
        val centerY = fullRect.center.y + offset.y
        return Rect(
            left = centerX - newW * 0.5f,
            top = centerY - newH * 0.5f,
            right = centerX + newW * 0.5f,
            bottom = centerY + newH * 0.5f,
        )
    }

    /** Computes the live frame geometry; call from draw/graphicsLayer phases. */
    fun currentFrame(): GlasmioFluidZoomFrame {
        val size = if (hostSize.width > 0f && hostSize.height > 0f) hostSize else Size(1080f, 2200f)
        val fullRect = Rect(0f, 0f, size.width, size.height)
        val srcRect = currentTargetSourceRect()
        val srcTopPx = sourceTopRadius.value * densityPx
        val srcBottomPx = sourceBottomRadius.value * densityPx
        val detachedCornerPx = config.detachedCornerRadius.value * densityPx

        val open = openProgress.value
        val eff = effectiveProgress
        val pull = currentPullValue.coerceIn(0f, 1f)

        val outerRect: Rect
        var tl: Float
        var tr: Float
        var br: Float
        var bl: Float
        val containerAlpha: Float

        val capturedStart = dismissStartRect
        val isFromFullScreenDismiss = isClosing && capturedStart != null && !isFallbackDismiss &&
            abs(capturedStart.left) < 1f && abs(capturedStart.top) < 1f &&
            abs(capturedStart.width - size.width) < 1f && abs(capturedStart.height - size.height) < 1f

        if (isClosing && capturedStart != null && !isFromFullScreenDismiss) {
            val denom = dismissStartProgress.coerceAtLeast(0.05f)
            val u = (open / denom).coerceIn(0f, 1.02f)
            if (isFallbackDismiss) {
                val fallbackRect = Rect(
                    left = size.width * 0.08f,
                    top = size.height * 0.14f,
                    right = size.width * 0.92f,
                    bottom = size.height * 0.86f,
                )
                outerRect = lerpRect(fallbackRect, capturedStart, u)
                tl = lerp(detachedCornerPx, dismissStartTopLeftRadiusPx, u.coerceIn(0f, 1f))
                tr = lerp(detachedCornerPx, dismissStartTopRightRadiusPx, u.coerceIn(0f, 1f))
                br = lerp(detachedCornerPx, dismissStartBottomRightRadiusPx, u.coerceIn(0f, 1f))
                bl = lerp(detachedCornerPx, dismissStartBottomLeftRadiusPx, u.coerceIn(0f, 1f))
                containerAlpha = u.coerceIn(0f, 1f)
            } else {
                outerRect = lerpRect(srcRect, capturedStart, u)
                val uc = u.coerceIn(0f, 1f)
                tl = lerp(srcTopPx, dismissStartTopLeftRadiusPx, uc)
                tr = lerp(srcTopPx, dismissStartTopRightRadiusPx, uc)
                br = lerp(srcBottomPx, dismissStartBottomRightRadiusPx, uc)
                bl = lerp(srcBottomPx, dismissStartBottomLeftRadiusPx, uc)
                val movingRadius = config.movingCornerRadius.value * densityPx * 4f * uc * (1f - uc)
                tl = maxOf(tl, movingRadius)
                tr = maxOf(tr, movingRadius)
                br = maxOf(br, movingRadius)
                bl = maxOf(bl, movingRadius)
                val alphaT = smoothstep(0f, 0.72f, eff)
                containerAlpha = lerp(config.containerMinAlpha, 1f, alphaT)
            }
        } else {
            val targetRect = computeGestureTargetRect(fullRect)
            val oc = open.coerceIn(0f, 1f)
            // Width fills screen edges earlier than vertical top/bottom; top leads slightly while
            // bottom catches up so both settle together at p = 1.
            val tX = smoothstep(0f, 0.56f, oc)
            val tTop = 1f - (1f - oc).pow(1.45f)
            val tBottom = oc.pow(1.18f)
            val overshoot = (open - 1f).coerceAtLeast(0f) * 0.4f
            outerRect = Rect(
                left = lerp(srcRect.left, targetRect.left, (tX + overshoot).coerceAtMost(1.02f)),
                top = lerp(srcRect.top, targetRect.top, (tTop + overshoot).coerceAtMost(1.02f)),
                right = lerp(srcRect.right, targetRect.right, (tX + overshoot).coerceAtMost(1.02f)),
                bottom = lerp(srcRect.bottom, targetRect.bottom, (tBottom + overshoot).coerceAtMost(1.02f)),
            )
            val detachBlend = smoothstep(0f, 0.25f, pull)
            val endTl = lerp(windowTopLeftRadiusPx, maxOf(windowTopLeftRadiusPx, detachedCornerPx), detachBlend)
            val endTr = lerp(windowTopRightRadiusPx, maxOf(windowTopRightRadiusPx, detachedCornerPx), detachBlend)
            val endBr = lerp(windowBottomRightRadiusPx, maxOf(windowBottomRightRadiusPx, detachedCornerPx), detachBlend)
            val endBl = lerp(windowBottomLeftRadiusPx, maxOf(windowBottomLeftRadiusPx, detachedCornerPx), detachBlend)
            tl = lerp(srcTopPx, endTl, oc)
            tr = lerp(srcTopPx, endTr, oc)
            br = lerp(srcBottomPx, endBr, oc)
            bl = lerp(srcBottomPx, endBl, oc)
            // A temporary rounding appears only during travel, and is exactly zero
            // at both the source and the fully expanded destination.
            val movingRadius = config.movingCornerRadius.value * densityPx * 4f * oc * (1f - oc)
            tl = maxOf(tl, movingRadius)
            tr = maxOf(tr, movingRadius)
            br = maxOf(br, movingRadius)
            bl = maxOf(bl, movingRadius)
            val alphaT = smoothstep(0f, 0.72f, eff)
            containerAlpha = lerp(config.containerMinAlpha, 1f, alphaT)
        }

        val settledOpen = !isClosing &&
            !isDragging &&
            !isPredictiveBacking &&
            !liveGestureActive &&
            open >= 0.999f &&
            pull <= 0.001f &&
            currentOffsetValue == Offset.Zero

        val liveDragScale = if (isClosing && capturedStart != null && !isFromFullScreenDismiss) {
            val u = (open / dismissStartProgress.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
            lerp(1f, (capturedStart.width / size.width.coerceAtLeast(1f)).coerceIn(0.65f, 1f), u)
        } else {
            lerp(1f, 0.78f, pull)
        }

        return GlasmioFluidZoomFrame(
            progress = eff,
            rawProgress = open.coerceIn(0f, 1.03f),
            layoutProgress = if (isClosing) {
                dismissStartLayout * (open / dismissStartProgress).coerceIn(0f, 1f)
            } else open.coerceIn(0f, 1f),
            outerRect = outerRect,
            sourceRect = srcRect,
            hostSize = size,
            topStartRadiusPx = tl.coerceAtLeast(0f),
            topEndRadiusPx = tr.coerceAtLeast(0f),
            bottomEndRadiusPx = br.coerceAtLeast(0f),
            bottomStartRadiusPx = bl.coerceAtLeast(0f),
            outerContainerAlpha = containerAlpha.coerceIn(0f, 1f),
            isFallbackDismiss = isFallbackDismiss,
            isSettledOpen = settledOpen,
            isDragging = isDragging || isPredictiveBacking,
            dragFraction = pull,
            dragScale = liveDragScale,
            sourceTopRadiusPx = srcTopPx,
            sourceBottomRadiusPx = srcBottomPx,
        )
    }

    /** Opens [key] from its registered bounds (or [fallbackBoundsInRoot] if not yet registered). */
    fun open(key: K, fallbackBoundsInRoot: Rect? = null, sourceCornerRadius: Dp = config.sourceCornerRadius) {
        animationJob?.cancel()
        val fallbackLocal = fallbackBoundsInRoot?.translate(-hostOriginInRoot)
        val resumingSame = activeKey == key && (openProgress.value > 0.001f || isClosing)
        if (resumingSame) {
            val resumeFrame = currentFrame()
            isClosing = false
            isFallbackDismiss = false
            dismissStartRect = null
            // Preserve the live center offset so interrupting a dismiss mid-flight never jumps.
            val fullCenter = Offset(resumeFrame.hostSize.width * 0.5f, resumeFrame.hostSize.height * 0.5f)
            val liveCenter = resumeFrame.outerRect.center
            val resumedPull = (1f - (resumeFrame.outerRect.width / resumeFrame.hostSize.width.coerceAtLeast(1f)))
                .div(0.22f).coerceIn(0f, 1f)
            val resumedOpen = resumeFrame.progress.coerceIn(0.05f, 1f)
            activeKey = key
            liveGestureActive = false
            animationJob = scope.launch {
                openProgress.snapTo(resumedOpen)
                gesturePull.snapTo(resumedPull)
                gestureOffset.snapTo(liveCenter - fullCenter)
                coroutineScope {
                    launch { openProgress.animateTo(1f, config.enterSpring) }
                    launch { gesturePull.animateTo(0f, config.recoverSpring) }
                    launch { gestureOffset.animateTo(Offset.Zero, config.recoverOffsetSpring) }
                }
            }
            return
        }

        sourceRadius = sourceCornerRadius
        val corners = sourceCorners[key]
        sourceTopRadius = corners?.first ?: sourceCornerRadius
        sourceBottomRadius = corners?.second ?: sourceCornerRadius
        snapshotOriginBounds = sourceBounds[key] ?: fallbackLocal
        isClosing = false
        isFallbackDismiss = false
        isDragging = false
        isPredictiveBacking = false
        liveGestureActive = false
        liveGesturePull = 0f
        liveGestureOffset = Offset.Zero
        dismissStartRect = null
        activeKey = key
        animationJob = scope.launch {
            openProgress.snapTo(0f)
            gesturePull.snapTo(0f)
            gestureOffset.snapTo(Offset.Zero)
            openProgress.animateTo(1f, config.enterSpring)
        }
    }

    /** Dismisses the currently open item back into its source card (or fallback if offscreen/deleted). */
    fun close(initialVelocity: Float = 0f) {
        if (activeKey == null || isClosing) return
        val key = activeKey!!
        val liveFrame = currentFrame()
        val liveBounds = sourceBounds[key]
        val hasValidTarget = liveBounds != null && isVisibleInViewport(liveBounds, hostSize)
        val hasFallbackSnap = !hasValidTarget && snapshotOriginBounds != null &&
            sourceBounds.containsKey(key) && isVisibleInViewport(snapshotOriginBounds!!, hostSize)

        isFallbackDismiss = !(hasValidTarget || hasFallbackSnap)
        dismissStartRect = liveFrame.outerRect
        dismissStartProgress = liveFrame.progress.coerceAtLeast(0.05f)
        dismissStartLayout = liveFrame.layoutProgress
        dismissStartListScale = listContentScale
        dismissStartTopLeftRadiusPx = liveFrame.topStartRadiusPx
        dismissStartTopRightRadiusPx = liveFrame.topEndRadiusPx
        dismissStartBottomRightRadiusPx = liveFrame.bottomEndRadiusPx
        dismissStartBottomLeftRadiusPx = liveFrame.bottomStartRadiusPx
        isClosing = true
        isDragging = false
        isPredictiveBacking = false
        liveGestureActive = false
        liveGesturePull = 0f
        liveGestureOffset = Offset.Zero

        animationJob?.cancel()
        animationJob = scope.launch {
            openProgress.snapTo(dismissStartProgress)
            gesturePull.snapTo(0f)
            gestureOffset.snapTo(Offset.Zero)
            openProgress.animateTo(
                targetValue = 0f,
                animationSpec = config.exitSpring,
                initialVelocity = initialVelocity,
            )
            if (isClosing) {
                openProgress.snapTo(0f)
                activeKey = null
                isClosing = false
                isFallbackDismiss = false
                dismissStartRect = null
            }
        }
    }

    /** Close to an explicitly measured destination in root coordinates. */
    fun closeToBounds(rootBounds: Rect, targetCornerRadius: Dp = sourceRadius) {
        val key = activeKey ?: return
        if (rootBounds.width <= 0f || rootBounds.height <= 0f) {
            close()
            return
        }
        recordSourceBounds(key, rootBounds)
        sourceRadius = targetCornerRadius
        sourceTopRadius = targetCornerRadius
        sourceBottomRadius = targetCornerRadius
        close()
    }

    internal fun cancelGestureToOpen() {
        if (activeKey == null || isClosing) return
        val startPull = currentPullValue
        val startOffset = currentOffsetValue
        isDragging = false
        isPredictiveBacking = false
        animationJob?.cancel()
        animationJob = scope.launch {
            gesturePull.snapTo(startPull)
            gestureOffset.snapTo(startOffset)
            liveGestureActive = false
            coroutineScope {
                launch { openProgress.animateTo(1f, config.recoverSpring) }
                launch { gesturePull.animateTo(0f, config.recoverSpring) }
                launch { gestureOffset.animateTo(Offset.Zero, config.recoverOffsetSpring) }
            }
        }
    }

    internal fun updateGestureSync(pull: Float, offset: Offset) {
        if (isClosing) return
        animationJob?.cancel()
        liveGestureActive = true
        liveGesturePull = pull.coerceIn(0f, 1f)
        liveGestureOffset = offset
    }
}

@Composable
fun <K : Any> rememberGlasmioFluidZoomState(
    config: GlasmioFluidZoomConfig = GlasmioFluidZoomConfig(),
): GlasmioFluidZoomState<K> {
    val scope = rememberCoroutineScope()
    return remember(scope, config) { GlasmioFluidZoomState(scope, config) }
}

/**
 * Marks a card or row as a source element for [GlasmioFluidZoomHost].
 * Tracks its resting bounds (inverting background scale while zoomed) and hides the source
 * during transition in the graphics layer without triggering recomposition.
 */
@Composable
fun <K : Any> Modifier.fluidZoomSource(
    state: GlasmioFluidZoomState<K>,
    key: K,
    topCornerRadius: Dp = state.config.sourceCornerRadius,
    bottomCornerRadius: Dp = topCornerRadius,
    /** Record the full layout rect even when scrolled partly out of view (keeps the source's real aspect). */
    unclipped: Boolean = false,
): Modifier {
    val currentState by rememberUpdatedState(state)
    SideEffect { currentState.recordSourceCorners(key, topCornerRadius, bottomCornerRadius) }
    DisposableEffect(state, key) {
        onDispose { currentState.removeSourceBounds(key) }
    }
    return this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                val p0 = coords.localToRoot(Offset.Zero)
                val pX = coords.localToRoot(Offset(100f, 0f))
                val ancestorScale = ((pX.x - p0.x) / 100f).coerceIn(0.5f, 1.5f)
                val bounds = if (unclipped) {
                    val br = coords.localToRoot(Offset(coords.size.width.toFloat(), coords.size.height.toFloat()))
                    androidx.compose.ui.geometry.Rect(p0, br)
                } else coords.boundsInRoot()
                currentState.recordSourceBounds(key, bounds, ancestorScale)
            }
        }
        .graphicsLayer {
            alpha = if (currentState.hiddenSourceKey == key) 0f else 1f
        }
}

/**
 * Applies the list-only zoom scale transform (stays at 1.0f while opening, quietly shrinks once
 * occluded behind the opaque detail view, and smoothly zooms back to 1.0f on close).
 * Controls, navigation bars, page titles, and FAB remain outside this modifier and stay fixed.
 */
@Composable
fun <K : Any> Modifier.fluidZoomListContent(
    state: GlasmioFluidZoomState<K>,
): Modifier {
    val currentState by rememberUpdatedState(state)
    DisposableEffect(state) {
        onDispose { currentState.listPivotInHost = null }
    }
    return this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                val root = coords.boundsInRoot()
                val localPivot = Offset(
                    x = root.left + root.width * 0.5f,
                    y = root.top + root.height * 0.35f,
                )
                currentState.listPivotInHost = localPivot - currentState.hostOriginInRoot
            }
        }
        .graphicsLayer {
            val s = currentState.listContentScale
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(0.5f, 0.35f)
        }
}

/**
 * Hosts a background screen and a fluid-zooming detail overlay.
 *
 * Keeps headers, bottom navigation bars, and floating action buttons completely fixed while
 * coordinating the fluid zoom overlay and subtle background dim scrim.
 */
@Composable
fun <K : Any> GlasmioFluidZoomHost(
    state: GlasmioFluidZoomState<K>,
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.(itemKey: K, frame: () -> GlasmioFluidZoomFrame, requestClose: () -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    state.densityPx = density.density
    val rootInsets = view.rootWindowInsets
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && rootInsets != null) {
        state.windowTopLeftRadiusPx = (rootInsets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0).toFloat()
        state.windowTopRightRadiusPx = (rootInsets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0).toFloat()
        state.windowBottomRightRadiusPx = (rootInsets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0).toFloat()
        state.windowBottomLeftRadiusPx = (rootInsets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0).toFloat()
    }

    val under = remember(state) { GlasmioUnderChrome(state) }
    val overlayVisible by remember(state) {
        derivedStateOf { state.activeKey != null }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { state.hostSize = Size(it.width.toFloat(), it.height.toFloat()) }
            .onGloballyPositioned {
                if (it.isAttached) state.hostOriginInRoot = it.positionInRoot()
            },
    ) {
        // Background content layer: stays stationary at 1.0f; only list content marked with
        // Modifier.fluidZoomListContent scales silently when occluded and recovers on close.
        Box(Modifier.fillMaxSize()) {
            androidx.compose.runtime.CompositionLocalProvider(LocalGlasmioUnderChrome provides under) {
                background()
            }
        }

        // Background dim scrim & touch blocker while zoom overlay is active.
        if (overlayVisible) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = state.effectiveProgress.coerceIn(0f, 1f)
                        alpha = p * state.config.backgroundDimAlpha * state.backgroundDimScale
                    }
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    },
            )
        }

        // Foreground fluid zoom container.
        val currentKey = state.activeKey
        if (currentKey != null) {
            val reusablePath = remember { Path() }
            val containerShape = remember(state) {
                object : Shape {
                    override fun createOutline(
                        size: Size,
                        layoutDirection: LayoutDirection,
                        density: Density,
                    ): Outline {
                        val frame = state.currentFrame()
                        if (frame.isSettledOpen) {
                            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
                        }
                        val rect = frame.outerRect
                        if (rect.width <= 0f || rect.height <= 0f) {
                            return Outline.Rectangle(Rect.Zero)
                        }
                        val maxR = minOf(rect.width, rect.height) * 0.5f
                        val shape = ContinuousRoundedRectangle(
                            topStart = frame.topStartRadiusPx.coerceIn(0f, maxR),
                            topEnd = frame.topEndRadiusPx.coerceIn(0f, maxR),
                            bottomEnd = frame.bottomEndRadiusPx.coerceIn(0f, maxR),
                            bottomStart = frame.bottomStartRadiusPx.coerceIn(0f, maxR),
                        )
                        val localOutline = shape.createOutline(
                            Size(rect.width, rect.height),
                            layoutDirection,
                            density,
                        )
                        reusablePath.rewind()
                        when (localOutline) {
                            is Outline.Generic -> {
                                reusablePath.addPath(localOutline.path, Offset(rect.left, rect.top))
                            }
                            is Outline.Rounded -> {
                                val rr = localOutline.roundRect
                                reusablePath.addRoundRect(
                                    RoundRect(
                                        left = rect.left + rr.left,
                                        top = rect.top + rr.top,
                                        right = rect.left + rr.right,
                                        bottom = rect.top + rr.bottom,
                                        topLeftCornerRadius = rr.topLeftCornerRadius,
                                        topRightCornerRadius = rr.topRightCornerRadius,
                                        bottomRightCornerRadius = rr.bottomRightCornerRadius,
                                        bottomLeftCornerRadius = rr.bottomLeftCornerRadius,
                                    ),
                                )
                            }
                            is Outline.Rectangle -> {
                                reusablePath.addRect(rect)
                            }
                        }
                        return Outline.Generic(reusablePath)
                    }
                }
            }

            if (state.config.enablePredictiveBack) {
                PredictiveBackHandler(enabled = !state.isClosing) { progressFlow ->
                    state.isPredictiveBacking = true
                    var lastProgress = 0f
                    try {
                        progressFlow.collect { event ->
                            lastProgress = event.progress.coerceIn(0f, 1f)
                            val pull = (lastProgress * 0.85f).coerceIn(0f, 1f)
                            val edgeSign = when (event.swipeEdge) {
                                BackEventCompat.EDGE_LEFT -> 1f
                                BackEventCompat.EDGE_RIGHT -> -1f
                                else -> 0f
                            }
                            val dx = edgeSign * 28f * state.densityPx * lastProgress
                            val dy = 18f * state.densityPx * lastProgress
                            state.updateGestureSync(pull, Offset(dx, dy))
                        }
                        state.isPredictiveBacking = false
                        state.close(initialVelocity = -1.2f)
                    } catch (_: CancellationException) {
                        state.isPredictiveBacking = false
                        state.cancelGestureToOpen()
                    }
                }
            }

            val dragThresholdPx = with(density) { state.config.dismissDragThreshold.toPx() }
            val dragRangePx = with(density) { state.config.dismissDistanceRange.toPx() }.coerceAtLeast(1f)
            val velocityThresholdPx = with(density) { state.config.dismissVelocityThreshold.toPx() }

            val dragModifier = if (state.config.enableDragToDismiss) {
                Modifier.pointerInput(currentKey) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (state.isClosing) return@awaitEachGesture
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        var started = false
                        var totalDelta = Offset.Zero
                        var dismissedOrCancelled = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (started) {
                                    val velocity = velocityTracker.calculateVelocity()
                                    val shouldDismiss = velocity.y > velocityThresholdPx ||
                                        (totalDelta.y > dragThresholdPx && velocity.y > -velocityThresholdPx * 0.25f)
                                    if (shouldDismiss) {
                                        val normVel = (-abs(velocity.y) / dragRangePx).coerceIn(-6f, -0.5f)
                                        state.close(initialVelocity = normVel)
                                    } else {
                                        state.cancelGestureToOpen()
                                    }
                                }
                                dismissedOrCancelled = true
                                break
                            }
                            val delta = change.positionChange()
                            if (delta != Offset.Zero) {
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                totalDelta += delta
                                if (!started) {
                                    // Only claim gesture when dragging clearly downward.
                                    if (totalDelta.y > touchSlop && totalDelta.y > abs(totalDelta.x) * 1.15f) {
                                        started = true
                                        state.isDragging = true
                                    } else if (abs(totalDelta.x) > touchSlop * 1.4f || totalDelta.y < -touchSlop) {
                                        break
                                    }
                                }
                                if (started) {
                                    change.consume()
                                    val resistedY = if (totalDelta.y >= 0f) totalDelta.y else totalDelta.y * 0.25f
                                    val resistedX = totalDelta.x * 0.85f
                                    val pull = (resistedY.coerceAtLeast(0f) / dragRangePx).coerceIn(0f, 1f)
                                    state.updateGestureSync(pull, Offset(resistedX, resistedY))
                                }
                            }
                        }
                        if (started && !dismissedOrCancelled) {
                            state.cancelGestureToOpen()
                        }
                    }
                }
            } else {
                Modifier
            }

            val frameProvider = remember(state) { { state.currentFrame() } }
            val closeAction = remember(state) { { state.close() } }
            val flight = rememberGraphicsLayer()
            under.layer = flight
            // While closing, the same picture is also drawn under the glass chrome (GlasmioUnderChrome); this top
            // copy fades out as the card shrinks, so the bars end up over the card without popping in front of it.
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        flight.record { this@drawWithContent.drawContent() }
                        val a = if (under.active) smoothstep(0.25f, 0.75f, state.effectiveProgress) else 1f
                        if (a >= 0.999f) {
                            drawLayer(flight)
                        } else if (a > 0.001f) {
                            drawIntoCanvas { c ->
                                c.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { alpha = a })
                                drawLayer(flight)
                                c.restore()
                            }
                        }
                    },
            ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(dragModifier)
                    .graphicsLayer {
                        val frame = frameProvider()
                        clip = !frame.isSettledOpen
                        shape = if (frame.isSettledOpen) RectangleShape else containerShape
                    },
            ) {
                overlay(currentKey, frameProvider, closeAction)
            }
            }
        }
    }
}

/**
 * The closing fluid zoom's picture, handed to the page content so it can be drawn beneath the glass chrome
 * (and captured into the chrome's backdrop) instead of only above everything.
 */
class GlasmioUnderChrome internal constructor(private val state: GlasmioFluidZoomState<*>) {
    internal var layer: androidx.compose.ui.graphics.layer.GraphicsLayer? = null
    /** Places that draw the card under their chrome; with none, the card stays on top as before. */
    internal var consumers by androidx.compose.runtime.mutableIntStateOf(0)
    internal val active: Boolean get() = state.activeKey != null && state.isClosing && consumers > 0

    /** Draws the flying card at its place; [originInRoot] is where this draw scope sits in the root. */
    fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, originInRoot: Offset) {
        if (!active) return
        // Read every frame so the content redraws as the card flies.
        state.effectiveProgress
        val l = layer ?: return
        val d = state.hostOriginInRoot - originInRoot
        with(scope) { translate(d.x, d.y) { drawLayer(l) } }
    }
}

val LocalGlasmioUnderChrome = androidx.compose.runtime.staticCompositionLocalOf<GlasmioUnderChrome?> { null }

/**
 * Draws a closing fluid zoom card after this node's content: put it on the layer holding the list, below the page's
 * scroll-edge mask and controls, so the card flies back under them instead of over them.
 */
@Composable
fun Modifier.glasmioUnderChromeFlight(): Modifier {
    val under = LocalGlasmioUnderChrome.current ?: return this
    val origin = remember { floatArrayOf(0f, 0f) }
    DisposableEffect(under) {
        under.consumers++
        onDispose { under.consumers-- }
    }
    return this
        .onGloballyPositioned { val p = it.positionInRoot(); origin[0] = p.x; origin[1] = p.y }
        .drawWithContent {
            drawContent()
            under.draw(this, Offset(origin[0], origin[1]))
        }
}

/** A full-size layer drawing the closing card; place it right above a page's list, below its mask. */
@Composable
fun GlasmioUnderChromeFlight(modifier: Modifier = Modifier) {
    if (LocalGlasmioUnderChrome.current == null) return
    Box(modifier.fillMaxSize().glasmioUnderChromeFlight())
}

private fun lerpRect(a: Rect, b: Rect, t: Float): Rect = Rect(
    left = lerp(a.left, b.left, t),
    top = lerp(a.top, b.top, t),
    right = lerp(a.right, b.right, t),
    bottom = lerp(a.bottom, b.bottom, t),
)

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
