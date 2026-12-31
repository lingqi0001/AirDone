package com.todo.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioContextMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioMenuDragHost
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import kotlinx.coroutines.launch

internal data class UserListMenuData(
    val id: String, val bounds: Rect, val pinEnabled: Boolean,
    val content: @Composable BoxScope.() -> Unit,
    val onPin: () -> Unit, val onInfo: () -> Unit, val onDelete: () -> Unit,
    val infoLabel: String? = null, val deleteLabel: String? = null,
    val pinLabel: String? = null,
    val pinned: Boolean = false,
    /** Smart list rows: the menu is just Pin and Hide (no info, nothing destructive). */
    val hideMode: Boolean = false,
    /** Optional extra row shown before the destructive item (e.g. "Add to Reminders Home"). */
    val extraItem: ListMenuExtraItem? = null,
    /** The content draws its own card (journal notes, posters): lift it as is, no row plate or plate shadow. */
    val bare: Boolean = false,
    val toggleItems: List<ListMenuExtraItem> = emptyList(),
) {
    var menuBounds: Rect? = null
}

/** An extra context-menu row: label, SF icon name and action. */

internal data class ListMenuExtraItem(val label: String, val icon: String, val onClick: () -> Unit)

internal val LocalUserListMenu = compositionLocalOf<MutableState<UserListMenuData?>?> { null }
internal val LocalUserListPreview = compositionLocalOf { false }
internal val LocalHomeMenuAnchor = compositionLocalOf<GlasmioMenuAnchorState?> { null }

@Composable
internal fun UserListContextOverlay(data: UserListMenuData, anchorState: GlasmioMenuAnchorState, onDismiss: () -> Unit) {
    val progress = remember(data.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember(data.id) { mutableStateOf(false) }
    val colors = LocalGlassColors.current
    val backdrop = LocalGlassBackdrop.current
    val density = LocalDensity.current
    LaunchedEffect(data.id) { progress.animateTo(1f, spring(dampingRatio = .8f, stiffness = 385.5f)) }
    val dismiss: ((() -> Unit)?) -> Unit = { action ->
        if (!closing) {
            closing = true
            scope.launch {
                progress.animateTo(0f, spring(dampingRatio = .85f, stiffness = 280f))
                onDismiss()
                action?.invoke()
            }
        }
    }
    BackHandler(!closing) { dismiss(null) }
    val p = progress.value.coerceIn(0f, 1f)
    var containerOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned {
            containerOrigin = it.localToRoot(androidx.compose.ui.geometry.Offset.Zero)
        },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (if (colors.isDark) .55f else .25f) * p }
            .background(Color.Black).clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { dismiss(null) })
        val left = with(density) { (data.bounds.left - containerOrigin.x).toDp() }
        val top = with(density) { (data.bounds.top - containerOrigin.y).toDp() }
        val width = with(density) { data.bounds.width.toDp() }
        val height = with(density) { data.bounds.height.toDp() }
        val maxScale = minOf(1.06f, ((maxWidth - 8.dp) / width).coerceAtLeast(1f))
        val scale = 1f + (maxScale - 1f) * p
        val shape = RoundedCornerShape(16.dp)
        val calPx = LocalReminderPixel.current
        val calU = cellPx(2.dp)
        val calInset = pixelCardInset()
        Box(Modifier.offset(x = left, y = top).size(width, height)
            .graphicsLayer {
                scaleX = scale; scaleY = scale; clip = false
                outsets = LayerOutsets(80.dp, 80.dp, 80.dp, 80.dp)
            }
            .then(if (data.bare) Modifier else if (calPx != null) Modifier.drawBehind { drawPixelCard(calU, calPx) }.padding(calInset) else Modifier.drawBehind {
                if (p > .01f) drawIntoCanvas { canvas ->
                    val paint = androidx.compose.ui.graphics.Paint().asFrameworkPaint().apply {
                        isAntiAlias = true
                        color = android.graphics.Color.argb(((if (colors.isDark) .55f else .28f) * p * 255).toInt(), 0, 0, 0)
                        maskFilter = android.graphics.BlurMaskFilter((24.dp.toPx() * p).coerceAtLeast(1f), android.graphics.BlurMaskFilter.Blur.NORMAL)
                    }
                    val y = 8.dp.toPx() * p
                    canvas.nativeCanvas.drawRoundRect(0f, y, size.width, size.height + y, 16.dp.toPx(), 16.dp.toPx(), paint)
                }
            }.clip(shape).background(if (colors.isDark) Color(0xFF3A3A3C) else colors.elevatedBackground))) {
            CompositionLocalProvider(LocalUserListPreview provides true) { data.content(this) }
            // The lifted content is a visual preview, not a second live row. A new
            // tap dismisses the menu instead of opening the item under the finger.
            // The original long-press pointer remains with its drag handler.
            Box(Modifier.matchParentSize().clickable(indication = null, interactionSource = null) { dismiss(null) })
        }
        val menuWidth = minOf(240.dp, maxWidth - 32.dp)
        // Each row is 44.dp and the menu has a 10.dp inset on both edges, so the
        // host must be tall enough for all rows; otherwise the last row is clipped
        // and its highlight capsule renders noticeably shorter than the others.
        val baseItems = if (data.pinEnabled && !data.hideMode) 3 else 2
        val itemCount = baseItems + (if (data.extraItem != null) 1 else 0) + data.toggleItems.size
        val menuHeight = 44.dp * itemCount + 20.dp
        val gap = 16.dp
        val scaledTop = top - height * (scale - 1f) / 2
        val scaledBottom = top + height + height * (scale - 1f) / 2
        val below = maxHeight - scaledBottom - gap - 16.dp
        val above = scaledTop - gap - 16.dp
        val showAbove = below < menuHeight && above > below
        val menuTop = (if (showAbove) scaledTop - gap - menuHeight else scaledBottom + gap)
            .coerceIn(16.dp, (maxHeight - menuHeight - 16.dp).coerceAtLeast(16.dp))
        val menuLeft = (left + width / 2 - menuWidth / 2).coerceIn(16.dp, (maxWidth - menuWidth - 16.dp).coerceAtLeast(16.dp))
        Box(Modifier.offset(x = menuLeft, y = menuTop).width(menuWidth)
            .onGloballyPositioned { data.menuBounds = it.boundsInRoot() }.graphicsLayer {
            alpha = p; scaleX = .88f + .12f * p; scaleY = .88f + .12f * p
            transformOrigin = TransformOrigin(.5f, if (showAbove) 1f else 0f)
        }) {
            GlasmioMenuDragHost(anchorState) { GlasmioContextMenu(visible = true, backdrop = backdrop, compact = true,
                itemCount = itemCount, heightOverride = menuHeight,
                menuWidth = menuWidth, exportChildBackdrop = false) { childBackdrop ->
                if (data.pinEnabled) GlasmioMenuItem(title = data.pinLabel ?: stringResource(R.string.action_pin), icon = { ListMenuOutlineIcon(if (data.pinned) ListMenuIcon.Unpin else ListMenuIcon.Pin) }, backdrop = childBackdrop, onClick = { dismiss(data.onPin) })
                data.toggleItems.forEach { extra ->
                    GlasmioMenuItem(title = extra.label, icon = { io.github.neoruaa.glasmio.icons.SfIcon(extra.icon, null, size = 20.dp) }, backdrop = childBackdrop, onClick = { dismiss(extra.onClick) })
                }
                data.extraItem?.let { extra ->
                    GlasmioMenuItem(title = extra.label, icon = { io.github.neoruaa.glasmio.icons.SfIcon(extra.icon, null, size = 20.dp) }, backdrop = childBackdrop, onClick = { dismiss(extra.onClick) })
                }
                if (data.hideMode) {
                    GlasmioMenuItem(title = data.deleteLabel ?: "", icon = { io.github.neoruaa.glasmio.icons.SfIcon("eye.slash", null, size = 20.dp) }, backdrop = childBackdrop, onClick = { dismiss(data.onDelete) })
                } else {
                GlasmioMenuItem(title = data.infoLabel ?: stringResource(if (data.pinEnabled) R.string.show_list_info else R.string.show_group_info), icon = { ListMenuOutlineIcon(ListMenuIcon.Info) }, backdrop = childBackdrop, onClick = { dismiss(data.onInfo) })
                GlasmioMenuItem(title = data.deleteLabel ?: stringResource(if (data.pinEnabled) R.string.delete_list_action else R.string.delete_group_action), icon = { ListMenuOutlineIcon(ListMenuIcon.Delete) }, destructive = true, backdrop = childBackdrop, onClick = { dismiss(data.onDelete) })
                }
            } }
        }
    }
}
