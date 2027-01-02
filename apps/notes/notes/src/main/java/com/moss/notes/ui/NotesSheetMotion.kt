package com.moss.notes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioSheetSurface
import kotlinx.coroutines.launch

/**
 * Shared iOS spring physics matching Todo-reminders' ReminderContextMenuOverlay & IosSheetMotion
 * (`ResponseSeconds ≈ 0.344s`, stiffness `≈ 333f..385.5f`).
 */
object NotesMotion {
    val SheetEnterSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 333f)
    val SheetExitSpring = spring<Float>(dampingRatio = 0.92f, stiffness = 380f)
    val MenuOpenSpring = spring<Float>(dampingRatio = 0.8f, stiffness = 385.5f)
    val MenuCloseSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 280f)
    val PopupEnterSpring = spring<Float>(dampingRatio = 0.78f, stiffness = 420f)
}

/**
 * Animated Liquid Glass modal sheet with spring slide-up/down, dimmed scrim fade,
 * back-press dismissal, and vertical drag-to-dismiss rubber-band feel.
 */
@Composable
fun NotesAnimatedSheet(
    visible: Boolean = true,
    heightFraction: Float = 0.94f,
    onDismiss: () -> Unit,
    skipEnterAnimation: Boolean = false,
    stackDepth: Float = 0f,
    solidBackground: Boolean = false,
    onDismissAttempt: (() -> Unit)? = null,
    content: @Composable (requestDismiss: () -> Unit) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val progress = remember { Animatable(if (skipEnterAnimation) 1f else 0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var closing by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible && !skipEnterAnimation) {
            progress.animateTo(1f, NotesMotion.SheetEnterSpring)
        } else if (!visible && !closing) {
            closing = true
            progress.animateTo(0f, NotesMotion.SheetExitSpring)
            onDismiss()
        }
    }

    val requestDismiss: () -> Unit = {
        if (onDismissAttempt != null) {
            onDismissAttempt()
        } else if (!closing) {
            closing = true
            scope.launch {
                progress.animateTo(0f, NotesMotion.SheetExitSpring)
                onDismiss()
            }
        }
    }

    BackHandler(enabled = !closing) { requestDismiss() }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dimmed backdrop scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (if (colors.isDark) 0.50f else 0.22f) * progress.value.coerceIn(0f, 1f)
                }
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = requestDismiss,
                ),
        )

        val dismissThresholdPx = with(density) { 120.dp.toPx() }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(heightFraction)
                .graphicsLayer {
                    val p = progress.value
                    val d = stackDepth.coerceIn(0f, 1f)
                    val s = 1f - 0.055f * d
                    scaleX = s
                    scaleY = s
                    translationY = (1f - p) * size.height + dragOffsetPx.coerceAtLeast(0f) - (16.dp.toPx() * d)
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetPx > dismissThresholdPx) {
                                requestDismiss()
                            } else {
                                scope.launch {
                                    val anim = Animatable(dragOffsetPx)
                                    anim.animateTo(0f, NotesMotion.SheetEnterSpring) {
                                        dragOffsetPx = value
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                val anim = Animatable(dragOffsetPx)
                                anim.animateTo(0f, NotesMotion.SheetEnterSpring) {
                                    dragOffsetPx = value
                                }
                            }
                        },
                        onVerticalDrag = { _, dragAmount ->
                            val next = dragOffsetPx + dragAmount
                            if (next > 0f) dragOffsetPx = next
                        },
                    )
                },
        ) {
            GlasmioSheetSurface(
                modifier = Modifier.fillMaxSize(),
                shape = ContinuousRoundedRectangle(topStart = 38.dp, topEnd = 38.dp),
                glassFraction = if (solidBackground) 0f else 1f,
                solidBackground = solidBackground,
            ) {
                val surfaceBg = if (solidBackground) {
                    if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
                } else {
                    colors.groupedBackground
                }
                GlasmioBackdropProvider(rememberCanvasBackdrop(surfaceBg)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(surfaceBg),
                    ) {
                        content(requestDismiss)
                        if (stackDepth > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = 0.14f * stackDepth.coerceIn(0f, 1f) }
                                    .background(Color.Black),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Spring-animated scale+alpha Liquid Glass popup container for toolbar dropdowns
 * and attachment/table/highlight/list-style menus.
 */
@Composable
fun NotesAnimatedPopup(
    modifier: Modifier = Modifier,
    widthDp: Int = 220,
    transformOrigin: TransformOrigin = TransformOrigin(0.5f, 1f),
    skipEnterAnimation: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val progress = remember { Animatable(if (skipEnterAnimation) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!skipEnterAnimation) {
            progress.animateTo(1f, NotesMotion.PopupEnterSpring)
        }
    }
    NotesGlassPopupCard(
        widthDp = widthDp,
        modifier = modifier.graphicsLayer {
            val p = progress.value.coerceIn(0f, 1.15f)
            val s = 0.86f + 0.14f * p
            scaleX = s
            scaleY = s
            alpha = p.coerceIn(0f, 1f)
            this.transformOrigin = transformOrigin
        },
        content = content,
    )
}
