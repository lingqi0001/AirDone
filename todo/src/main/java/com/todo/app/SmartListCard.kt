package com.todo.app

import androidx.compose.foundation.verticalScroll

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioContextMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import kotlin.math.roundToInt

/**
 * 全局共享的 Context Menu 激活状态
 */
val LocalActiveSmartCardMenu = compositionLocalOf<MutableState<String?>?> { null }
internal val LocalHomeMultiTouch = compositionLocalOf<MutableState<Boolean>?> { null }

/**
 * 智能列表卡片渐变配色（对齐 iOS Reminders 轻量化粉彩微光风格）
 */
object SmartListColors {
    val Today = listOf(Color(0xFF7AC6FC), Color(0xFF65B6F2), Color(0xFF4E9FE7))
    val Scheduled = listOf(Color(0xFFF59C9C), Color(0xFFEE8486), Color(0xFFE36C6E))
    val All = listOf(Color(0xFF686D73), Color(0xFF575C62), Color(0xFF44484E))
    val Flagged = listOf(Color(0xFFF8CA97), Color(0xFFF2BA81), Color(0xFFEAA56A))
    val Urgent = listOf(Color(0xFFF193B4), Color(0xFFEB7EA3), Color(0xFFE1658C))
    val Completed = listOf(Color(0xFFA8B0B7), Color(0xFF969EA6), Color(0xFF818991))
    val Assigned = listOf(Color(0xFF9FE3B3), Color(0xFF8CD8A1), Color(0xFF71C789))
}

/**
 * 将列表基础色映射为轻量通透的三段式径向渐变（避免混黑发闷）
 */
fun smartCardGradientForColor(baseColor: Color): List<Color> {
    return when (baseColor.value) {
        Color(0xFFFF3B30).value, Color(0xFFFF453A).value -> SmartListColors.Scheduled
        Color(0xFFFF9500).value, Color(0xFFFF9F0A).value -> listOf(Color(0xFFF8D174), Color(0xFFF2BF5C), Color(0xFFE8AA44))
        Color(0xFFFFCC00).value, Color(0xFFFFD60A).value -> listOf(Color(0xFFFAE27C), Color(0xFFF4D45E), Color(0xFFEAC242))
        Color(0xFF34C759).value, Color(0xFF30D158).value -> SmartListColors.Assigned
        Color(0xFF5AC8FA).value, Color(0xFF64D2FF).value -> listOf(Color(0xFF9AE0FC), Color(0xFF82D2F7), Color(0xFF64C0EE))
        Color(0xFF007AFF).value, Color(0xFF0A84FF).value -> SmartListColors.Today
        Color(0xFF5856D6).value, Color(0xFF5E5CE6).value -> listOf(Color(0xFFA9A8EE), Color(0xFF9391E6), Color(0xFF7B79DB))
        Color(0xFFFF2D55).value, Color(0xFFFF375F).value, Color(0xFFFF5C7C).value, Color(0xFFFF6482).value -> SmartListColors.Urgent
        Color(0xFFAF52DE).value, Color(0xFFBF5AF2).value -> listOf(Color(0xFFDEC1F2), Color(0xFFCE9FE9), Color(0xFFBD85DD))
        Color(0xFFA2845E).value, Color(0xFFAC8E68).value -> listOf(Color(0xFFD9C3A6), Color(0xFFCBB08E), Color(0xFFBA9B76))
        Color(0xFF5E646A).value, Color(0xFF5B626A).value, Color(0xFF686E75).value -> SmartListColors.Completed
        Color(0xFFC69C8E).value, Color(0xFFD49B92).value, Color(0xFFE0A39A).value -> listOf(Color(0xFFECC2BA), Color(0xFFE1AFA6), Color(0xFFD3998F))
        else -> {
            val hsv = FloatArray(3)
            val argb = ((baseColor.alpha * 255f).roundToInt() shl 24) or
                ((baseColor.red * 255f).roundToInt() shl 16) or
                ((baseColor.green * 255f).roundToInt() shl 8) or
                (baseColor.blue * 255f).roundToInt()
            android.graphics.Color.colorToHSV(argb, hsv)
            val hue = hsv[0]
            val sat = hsv[1]
            val glow = Color.hsv(hue, (sat * 0.45f).coerceIn(0.06f, 0.55f), hsv[2].coerceAtLeast(0.95f))
            val mid = Color.hsv(hue, (sat * 0.56f).coerceIn(0.08f, 0.65f), (hsv[2] * 0.94f).coerceIn(0.84f, 0.93f))
            val edge = Color.hsv(hue, (sat * 0.66f).coerceIn(0.10f, 0.75f), (hsv[2] * 0.87f).coerceIn(0.76f, 0.88f))
            listOf(glow, mid, edge)
        }
    }
}

internal val CardDarkInk = Color(0xFF0B0F14)

internal fun Color.cardLuma(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

internal fun isLightCardGradient(gradientColors: List<Color>): Boolean =
    gradientColors.getOrElse(1) { gradientColors.firstOrNull() ?: Color.Black }.cardLuma() > 0.78f

data class SmartListData(
    val id: String,
    val iconResId: Int,
    val name: String,
    val editName: String? = null,
    val count: Int? = null,
    val gradientColors: List<Color>,
    val accentColor: Color,
    val isTodayCard: Boolean = false,
    val iconSystemName: String? = null,
)

/**
 * 单张卡片的内容视图：统一标准尺寸布局（左上图标、右上数量、左下标题）。
 */
@Composable
fun SmartCardContent(
    iconResId: Int,
    name: String,
    count: Int?,
    gradientColors: List<Color>,
    isTodayCard: Boolean,
    iconSystemName: String? = null,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier,
    cardId: String? = null,
) {
    val shape = remember { ContinuousRoundedRectangle(16.dp) }
    val colors = LocalGlassColors.current
    val calPx = LocalReminderPixel.current
    val pixelU = cellPx(2.dp)
    val pixelSelectRing = if (colors.isDark) Color.White else Color(0xFF1C1B19)
    val isLightCard = isLightCardGradient(gradientColors)
    val ink = if (isLightCard) CardDarkInk else Color.White

    val icon: @Composable () -> Unit = {
        Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            if (cardId != null && cardId in BuiltInSmartGlyphIds) {
                SmartListGlyph(cardId, ink, Modifier.fillMaxSize())
            } else if (iconSystemName == SMART_LIST_ICON) {
                SmartListFilterCircleIcon(
                    badgeColor = gradientColors.getOrElse(1) { gradientColors.firstOrNull() ?: Color(0xFF007AFF) },
                    modifier = Modifier.fillMaxSize(),
                    tint = ink,
                )
            } else if (extractEmojiIcon(iconSystemName) != null) {
                ListBadgeIcon(
                    systemName = iconSystemName!!,
                    badgeColor = gradientColors.getOrElse(1) { gradientColors.firstOrNull() ?: Color(0xFF007AFF) },
                    modifier = Modifier.fillMaxSize(),
                    tint = ink,
                )
            } else if (iconSystemName != null || gradientColors == SmartListColors.Assigned) {
                io.github.neoruaa.glasmio.icons.SfIcon(
                    systemName = iconSystemName ?: "person.fill",
                    contentDescription = name,
                    tint = ink,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Image(
                    painter = painterResource(id = iconResId),
                    contentDescription = name,
                    colorFilter = ColorFilter.tint(ink),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
    val countView: @Composable () -> Unit = {
        if (count != null && calPx != null) {
            PixelDigits(count.toString(), ink, cell = 3.dp, modifier = Modifier.padding(top = 2.dp))
        } else if (count != null) {
            Text(
                text = count.toString(),
                style = IosTypography.largeTitle.copy(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = ink),
                maxLines = 1,
            )
        }
    }
    val title: @Composable (Modifier) -> Unit = { m ->
        Text(
            text = name,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = IosTypography.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink),
            modifier = m,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = name }
            .then(
                if (calPx != null) Modifier.drawBehind {
                    drawPixelSmartCard(pixelU, gradientColors, calPx.outline, if (isSelected) pixelSelectRing else null)
                } else Modifier.clip(shape).drawBehind {
                val centerX = size.width * if (gradientColors == SmartListColors.Assigned) 0.25f else 0.28f
                val centerY = size.height * 0.35f
                val radius = size.width * 0.90f
                val brush = Brush.radialGradient(
                    0.0f to gradientColors[0],
                    0.42f to gradientColors[1],
                    1.0f to gradientColors[2],
                    center = Offset(centerX, centerY),
                    radius = radius
                )
                drawRect(brush = brush)
            })
            .then(
                if (isSelected && calPx == null) {
                    Modifier.border(
                        width = 2.5.dp,
                        color = if (colors.isDark) Color.White.copy(alpha = 0.78f) else Color.Black.copy(alpha = 0.45f),
                        shape = shape,
                    )
                } else Modifier
            )
            .padding(12.dp)
    ) {
        Box(Modifier.align(Alignment.TopStart)) { icon() }
        Box(Modifier.align(Alignment.TopEnd)) { countView() }
        title(Modifier.align(Alignment.BottomStart))
    }
}

/**
 * 可复用的 SmartListCard Composable，集成 iOS Context Menu with Preview 长按交互
 */
@Composable
fun SmartListCard(
    id: String,
    iconResId: Int,
    name: String,
    count: Int?,
    gradientColors: List<Color>,
    modifier: Modifier = Modifier,
    isTodayCard: Boolean = false,
    iconSystemName: String? = null,
    isSelected: Boolean = false,
    onClick: () -> Unit = {},
    onHide: () -> Unit = {},
    onBoundsChanged: ((String, Rect) -> Unit)? = null
) {
    var isPressed by remember { mutableStateOf(false) }
    val activeMenuState = LocalActiveSmartCardMenu.current
    val multiTouch = LocalHomeMultiTouch.current
    val menuAnchor = LocalHomeMenuAnchor.current
    var gestureCoordinates by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val isMenuOpen = activeMenuState?.value == id

    val view = LocalView.current
    val density = LocalDensity.current
    val colors = LocalGlassColors.current
    val cardScope = rememberCoroutineScope()

    // 长按手势按压过程中的朝四周扩张动效：
    // 在手指按下（长按等待）期间，卡片以中心 (0.5f, 0.5f) 为锚点向四周连续放大至 1.05f
    // 如果是轻触松开，则迅速回弹至 1f
    val pressProgress = remember { Animatable(0f) }

    val currentPressScale = 1f + 0.05f * pressProgress.value

    Box(
        modifier = modifier
            .onGloballyPositioned {
                gestureCoordinates = it
                if (!isPressed && !isMenuOpen) {
                    val pos = it.positionInWindow()
                    val bounds = Rect(
                        offset = pos,
                        size = androidx.compose.ui.geometry.Size(
                            it.size.width.toFloat(),
                            it.size.height.toFloat()
                        )
                    )
                    onBoundsChanged?.invoke(id, bounds)
                }
            }
            .graphicsLayer {
                // 当长按触发全屏 Context Menu 开启时，当前底层卡片置为不可见，由顶层 Overlay 接管平滑展开
                alpha = if (isMenuOpen) 0f else 1f
                scaleX = currentPressScale
                scaleY = currentPressScale
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            .semantics { role = Role.Button }
            .pointerInput(id) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (activeMenuState?.value != null) return@awaitEachGesture
                    isPressed = true

                    // 启动按压持续向四周饱满放大动效 (持续 750ms，平滑向四周扩散放大至 1.06x)
                    val animJob = cardScope.launch {
                        pressProgress.animateTo(
                            1f,
                            animationSpec = tween(durationMillis = 750, easing = LinearOutSlowInEasing)
                        )
                    }

                    var pointerOutcome = 0 // 0 = timeout(long press), 1 = up(click), 2 = moved/cancelled
                    withTimeoutOrNull(720L) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                pointerOutcome = 1
                                break
                            }
                            if (multiTouch?.value == true || change.isConsumed || (change.position - down.position).getDistance() > touchSlop) {
                                pointerOutcome = 2
                                break
                            }
                        }
                    }

                    if (multiTouch?.value == true) pointerOutcome = 2
                    when (pointerOutcome) {
                        1 -> {
                            // 在 720ms 内抬起手指且未滑动 -> 短按点击
                            animJob.cancel()
                            isPressed = false
                            cardScope.launch {
                                pressProgress.animateTo(
                                    0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                            onClick()
                        }
                        2 -> {
                            // 发生滑动或被列表接管取消 -> 立即回缩，绝不触发点击或长按
                            animJob.cancel()
                            isPressed = false
                            cardScope.launch {
                                pressProgress.animateTo(
                                    0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                        else -> {
                            // 原地按住超过 720ms -> 触发 Context Menu，并立即吞掉后续所有移动事件防止底层列表滚动
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            val selection = menuAnchor?.dragSelection
                            val token = Any()
                            val origin = gestureCoordinates?.takeIf { it.isAttached }?.localToScreen(down.position)
                            val acquired = origin != null && selection?.acquire(token, origin) == true
                            gestureCoordinates?.takeIf { it.isAttached }?.let { coordinates ->
                                onBoundsChanged?.invoke(id, Rect(coordinates.positionInWindow(), androidx.compose.ui.geometry.Size(coordinates.size.width.toFloat(), coordinates.size.height.toFloat())))
                            }
                            activeMenuState?.value = id
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    val point = gestureCoordinates?.takeIf { it.isAttached }?.localToScreen(change.position)
                                    if (acquired && point != null) {
                                        if (!change.pressed) selection?.finish(token, point)
                                        else if ((point - origin!!).getDistance() > 4.dp.toPx() || selection?.position != null) selection?.move(token, point)
                                    }
                                    ev.changes.forEach { it.consume() }
                                    if (!change.pressed) break
                                }
                            } finally {
                                if (acquired) selection?.finish(token)
                            }
                            isPressed = false
                            cardScope.launch {
                                pressProgress.snapTo(0f)
                            }
                        }
                    }
                }
            }
    ) {
        // 卡片主体
        SmartCardContent(
            iconResId = iconResId,
            name = name,
            count = count,
            gradientColors = gradientColors,
            isTodayCard = isTodayCard,
            iconSystemName = iconSystemName,
            isSelected = isSelected,
            cardId = id,
        )
    }
}

/**
 * 独立的 Context Menu 全屏 Modal 浮层：
 * 1. 背景全屏平滑渐进变暗遮罩 (Scrim)
 * 2. 选中的卡片高亮浮起、放大 1.13 倍，且位于遮罩之上（无遮挡），并具有外扩无边缘裁剪的自然弥散阴影
 * 3. 菜单与卡片距离为 2A（16dp），内部仅展示小标题与 Hide（带眼部图标），无额外横线与 Ask Siri
 */
/**
 * 独立的 Context Menu 全屏 Modal 浮层（在同一个 Window 的顶层层级绘制，杜绝系统 Popup 创建 Window 的闪白）：
 * 1. 背景全屏平滑渐进变暗遮罩 (Scrim)
 * 2. 选中的卡片高亮浮起、放大 1.13 倍，且位于遮罩之上（无遮挡），并具有外扩无边缘裁剪的自然弥散阴影
 * 3. 菜单与卡片距离为 2A（16dp），内部仅展示小标题与 Hide（带眼部图标），无额外横线与 Ask Siri
 */
@Composable
fun SmartCardContextMenuOverlay(
    data: SmartListData,
    anchorState: io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState,
    cardBounds: Rect,
    onDismiss: () -> Unit,
    onHide: () -> Unit,
    onPinnedInfo: (() -> Unit)? = null,
    onPinnedDelete: (() -> Unit)? = null,
    onHideCard: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val colors = LocalGlassColors.current
    // 使用精准 16dp 圆角的平滑 RoundedCornerShape，确保阴影绘制时 Outline 100% 为平滑圆角
    val shadowShape = remember { RoundedCornerShape(16.dp) }
    val progress = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        progress.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 385.5f))
    }

    val requestDismiss: (action: (() -> Unit)?) -> Unit = { action ->
        if (!isClosing) {
            isClosing = true
            coroutineScope.launch {
                // 关闭时平滑弹簧衰减至 0f，确保阴影、缩放、遮罩与菜单同步自然消失
                progress.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 280f))
                action?.invoke()
                onDismiss()
            }
        }
    }

    // 处理系统返回键
    androidx.activity.compose.BackHandler(!isClosing) {
        requestDismiss(null)
    }

    val glassBackdrop = LocalGlassBackdrop.current
    val p = progress.value

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 1. 全屏背景变暗遮罩 (Scrim)，消费所有拖动防止底层页面滚动，点击任意外部触发平滑退出动画
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (if (colors.isDark) 0.55f else 0.25f) * p.coerceIn(0f, 1f)
                }
                .background(Color.Black)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        var dragged = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            event.changes.forEach { it.consume() }
                            if (change != null && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                dragged = true
                            }
                            if (change == null || !change.pressed) {
                                if (!dragged) requestDismiss(null)
                                break
                            }
                        }
                    }
                }
        )

        // 2. 选中的卡片预览容器（放置在充裕外扩尺寸的 Shell 中，确保自然的四向大弥散阴影完全不被裁切）
        val margin = 50.dp
        val marginPx = with(density) { margin.toPx() }
        val pixelPreview = LocalReminderPixel.current != null
        val previewScale = 1.13f

        val cardWidthDp = with(density) { cardBounds.width.toDp() }
        val cardHeightDp = with(density) { cardBounds.height.toDp() }

        val cardLeftDp = with(density) { cardBounds.left.toDp() }
        val cardTopDp = with(density) { cardBounds.top.toDp() }

        // 左右列位置判定：根据卡片中心相对容器宽度的位置自适应 1/2/3 列
        val isRightColumn = cardLeftDp + cardWidthDp / 2f > maxWidth / 2f

        // 动效分解：
        // 1) 初始状态 (p = 0): 严格等于 1f，锚点为中心 (0.5f, 0.5f)，完美与原卡片重合
        // 2) 随 p 展开到 (p = 1):
        //    如果是左列卡片：锚点过渡到左上 (0f, 0f)，向右下方放大至 1.13f，左边缘严格对齐；
        //    如果是右列卡片：锚点过渡到右上 (1f, 0f)，向左下方放大至 1.13f，右边缘严格对齐。
        // 3) 关闭时: p 弹簧回缩至 0f，卡片完美缩小回 1f 并精确落在原卡片位置，Overlay 退出时完全无缝且无跳跃！
        val currentScale = 1f + (previewScale - 1f) * p
        val currentOriginX = if (isRightColumn) (0.5f + 0.5f * p) else (0.5f - 0.5f * p)
        val currentOriginY = 0.5f - 0.5f * p

        Box(
            modifier = Modifier
                .offset(x = cardLeftDp - margin, y = cardTopDp - margin)
                .size(cardWidthDp + margin * 2, cardHeightDp + margin * 2)
        ) {
            Box(
                modifier = Modifier
                    .offset(margin, margin)
                    .size(cardWidthDp, cardHeightDp)
                    .graphicsLayer {
                        scaleX = currentScale
                        scaleY = currentScale
                        transformOrigin = TransformOrigin(currentOriginX, currentOriginY)
                        // The native blurred shadow extends beyond the card's layer bounds.
                        // Reserve real recording space; a larger parent alone cannot prevent
                        // HWUI from cropping the child's shadow at its top/bottom edges.
                        clip = false
                        outsets = LayerOutsets(80.dp, 80.dp, 80.dp, 80.dp)
                    }
                    .drawBehind {
                        val clampedP = p.coerceIn(0f, 1f)
                        if (clampedP > 0.01f && !pixelPreview) {
                            val blurRadius = (24.dp.toPx() * clampedP).coerceAtLeast(1f)
                            val yOffset = 8.dp.toPx() * clampedP
                            val cornerRadius = 16.dp.toPx()
                            val shadowAlpha = (if (colors.isDark) 0.55f else 0.28f) * clampedP
                            drawIntoCanvas { canvas ->
                                val paint = androidx.compose.ui.graphics.Paint().asFrameworkPaint().apply {
                                    isAntiAlias = true
                                    color = android.graphics.Color.argb(
                                        (shadowAlpha * 255f).toInt().coerceIn(0, 255),
                                        0, 0, 0,
                                    )
                                    maskFilter = android.graphics.BlurMaskFilter(
                                        blurRadius,
                                        android.graphics.BlurMaskFilter.Blur.NORMAL,
                                    )
                                }
                                canvas.nativeCanvas.drawRoundRect(
                                    0f,
                                    yOffset,
                                    size.width,
                                    size.height + yOffset,
                                    cornerRadius,
                                    cornerRadius,
                                    paint,
                                )
                            }
                        }
                    }
            ) {
                SmartCardContent(
                    iconResId = data.iconResId,
                    name = data.name,
                    count = data.count,
                    gradientColors = data.gradientColors,
                    isTodayCard = data.isTodayCard,
                    iconSystemName = data.iconSystemName,
                    cardId = data.id,
                )
                // Keep the lifted preview from handling new taps while the menu is open.
                Box(Modifier.matchParentSize().clickable(indication = null, interactionSource = null) { requestDismiss(null) })
            }
        }

        // 3. 下方独立展开的液态玻璃菜单
        // 间距设定为 2A = 16dp（A 为卡片垂直间距 8dp）
        val menuSpacingDp = 16.dp
        val menuWidth = 240.dp
        val isPinnedList = data.id.startsWith("pinned:")
        val showHeader = !isPinnedList
        val menuRows = if (isPinnedList) 3 else 1
        val headerHeight = if (showHeader) 36.dp else 0.dp
        val fullMenuHeight = 20.dp + headerHeight + 44.dp * menuRows
        val menuHeight = fullMenuHeight.coerceAtMost((maxHeight * 0.62f).coerceAtLeast(100.dp))
        val menuScrolls = fullMenuHeight > menuHeight

        // 菜单对齐：右侧列卡片右对齐卡片右侧，左侧列卡片左对齐卡片左侧，并限制在屏幕安全范围内
        val rawMenuLeftDp = if (isRightColumn) {
            cardLeftDp + cardWidthDp - menuWidth
        } else {
            cardLeftDp
        }
        val menuLeftDp = rawMenuLeftDp.coerceIn(
            16.dp,
            (maxWidth - menuWidth - 16.dp).coerceAtLeast(16.dp),
        )
        // 考虑卡片缩放后的实际底部位置，保持与放大后卡片底部的垂直间距为 16dp (2A)；横屏矮屏底部空间不足时自动向上展开
        val scaledCardBottomDp = cardTopDp + cardHeightDp * (1f + (previewScale - 1f) * p)
        val preferredMenuTopDp = scaledCardBottomDp + menuSpacingDp
        val showAbove = preferredMenuTopDp + menuHeight > maxHeight - 16.dp &&
            cardTopDp - menuSpacingDp - menuHeight >= 16.dp
        val menuTopDp = if (showAbove) {
            cardTopDp - menuSpacingDp - menuHeight
        } else {
            preferredMenuTopDp.coerceAtMost((maxHeight - menuHeight - 16.dp).coerceAtLeast(16.dp))
        }

        Box(
            modifier = Modifier
                .offset(x = menuLeftDp, y = menuTopDp)
                .width(menuWidth)
                .graphicsLayer {
                    alpha = p.coerceIn(0f, 1f)
                    val scale = 0.88f + 0.12f * p
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(if (isRightColumn) 1f else 0f, if (showAbove) 1f else 0f)
                }
        ) {
            io.github.neoruaa.glasmio.ui.GlasmioMenuDragHost(anchorState) { GlasmioContextMenu(
                visible = true,
                backdrop = glassBackdrop,
                compact = true,
                itemCount = menuRows + (if (showHeader) 1 else 0),
                heightOverride = menuHeight,
                menuWidth = menuWidth,
                exportChildBackdrop = false,
            ) { childBackdrop ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(menuHeight)
                        .then(if (menuScrolls) Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()) else Modifier)
                ) {
                    if (showHeader) {
                        Text(
                            text = data.name,
                            style = IosTypography.subheadline.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = (if (colors.isDark) Color(0xFFC7C7CC) else Color(0xFF6C6C70))
                            ),
                            modifier = Modifier.height(36.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                            maxLines = 1,
                        )
                    }

                    if (isPinnedList) {
                        GlasmioMenuItem(title = stringResource(R.string.action_unpin), icon = { ListMenuOutlineIcon(ListMenuIcon.Unpin) }, backdrop = childBackdrop, onClick = { requestDismiss { onHide() } })
                        GlasmioMenuItem(title = stringResource(R.string.show_list_info), icon = { ListMenuOutlineIcon(ListMenuIcon.Info) }, backdrop = childBackdrop, onClick = { requestDismiss { onPinnedInfo?.invoke() } })
                        GlasmioMenuItem(title = stringResource(R.string.delete_list_action), icon = { ListMenuOutlineIcon(ListMenuIcon.Delete) }, destructive = true, backdrop = childBackdrop, onClick = { requestDismiss { onPinnedDelete?.invoke() } })
                    } else {
                        GlasmioMenuItem(
                            title = stringResource(R.string.copy_smart_list_card_hide),
                            systemName = "eye.slash",
                            backdrop = childBackdrop,
                            onClick = { requestDismiss { (onHideCard ?: onHide).invoke() } },
                        )
                    }
                }
            } }
        }
    }
}

/**
 * 获取当前智能列表卡片数据
 */
@Composable
fun rememberSmartListCards(): List<SmartListData> {
    val todayName = stringResource(R.string.smart_list_today)
    val scheduledName = stringResource(R.string.smart_list_scheduled)
    val allName = stringResource(R.string.smart_list_all)
    val flaggedName = stringResource(R.string.smart_list_flagged)
    val urgentName = stringResource(R.string.smart_list_urgent)
    val completedName = stringResource(R.string.smart_list_completed)
    val assignedName = stringResource(R.string.smart_list_assigned)

    return remember(todayName, scheduledName, allName, flaggedName, urgentName, completedName, assignedName) {
        listOf(
            SmartListData(
                id = "today",
                iconResId = R.drawable.ic_smart_today_frame,
                name = todayName,
                count = 0,
                gradientColors = SmartListColors.Today,
                accentColor = Color(0xFF0A84FF),
                isTodayCard = false,
                iconSystemName = "sun.max.fill"
            ),
            SmartListData(
                id = "scheduled",
                iconResId = R.drawable.ic_smart_scheduled,
                name = scheduledName,
                count = 0,
                gradientColors = SmartListColors.Scheduled,
                accentColor = Color(0xFFFF3B30),
                iconSystemName = "clock.fill"
            ),
            SmartListData(
                id = "all",
                iconResId = R.drawable.ic_smart_all,
                name = allName,
                count = 0,
                gradientColors = SmartListColors.All,
                accentColor = Color(0xFF000000),
                iconSystemName = "square.stack.fill"
            ),
            SmartListData(
                id = "flagged",
                iconResId = R.drawable.ic_smart_flagged,
                name = flaggedName,
                count = 0,
                gradientColors = SmartListColors.Flagged,
                accentColor = Color(0xFFFF9500),
                iconSystemName = "flag.fill"
            ),
            SmartListData(
                id = "urgent",
                iconResId = R.drawable.ic_smart_urgent,
                name = urgentName,
                count = 0,
                gradientColors = SmartListColors.Urgent,
                accentColor = Color(0xFFFF2D55),
                iconSystemName = "bell.fill"
            ),
            SmartListData(
                id = "completed",
                iconResId = R.drawable.ic_smart_completed,
                name = completedName,
                count = null,
                gradientColors = SmartListColors.Completed,
                accentColor = Color(0xFF5C6B73),
                iconSystemName = "checkmark.circle.fill"
            ),
            SmartListData(
                id = "assigned",
                iconResId = R.drawable.ic_smart_today_frame,
                name = assignedName,
                count = 0,
                gradientColors = SmartListColors.Assigned,
                accentColor = Color(0xFF72C88A),
                iconSystemName = "person.fill"
            )
        )
    }
}

/**
 * Pixel-skin smart card: one cell of hard drop shadow, then a bevelled notched panel in the card's colour
 * (light top-left edge, dark bottom-right edge) and a one-cell outline; [selectRing] doubles the outline.
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPixelSmartCard(
    u: Int,
    gradientColors: List<Color>,
    outline: Color,
    selectRing: Color?,
) {
    val uf = u.toFloat()
    val w = kotlin.math.floor(size.width / uf).toInt()
    val h = kotlin.math.floor(size.height / uf).toInt()
    if (w < 4 || h < 4) return
    val fill = gradientColors.getOrElse(1) { gradientColors.first() }
    val hi = gradientColors.first()
    val shade = gradientColors.last()
    drawRect(Color.Black.copy(alpha = 0.22f), Offset(uf, 2 * uf), androidx.compose.ui.geometry.Size((w - 1) * uf, (h - 1) * uf))
    drawPixelPanel(uf, 0f, 0f, w, h, fill, hi, shade, selectRing ?: outline)
    if (selectRing != null) {
        fun cell(x: Int, y: Int, cw: Int, ch: Int) =
            drawRect(selectRing, Offset(x * uf, y * uf), androidx.compose.ui.geometry.Size(cw * uf, ch * uf))
        cell(2, 1, w - 4, 1); cell(2, h - 2, w - 4, 1); cell(1, 2, 1, h - 4); cell(w - 2, 2, 1, h - 4)
    }
}
