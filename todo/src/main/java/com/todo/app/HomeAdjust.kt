package com.todo.app

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * Draft of the home card list while it is being adjusted. Nothing is saved until committed on Done;
 * Cancel simply drops the draft.
 */
internal class HomeAdjustState {
    var active by mutableStateOf(false)
        private set
    val order = mutableStateListOf<String>()
    val hidden = mutableStateListOf<String>()
    var dragId by mutableStateOf<String?>(null)

    private var initialOrder: List<String> = emptyList()
    private var initialHidden: List<String> = emptyList()

    val dirty: Boolean
        get() = order.toList() != initialOrder || hidden.toSet() != initialHidden.toSet()

    fun begin(
        cardIds: List<String>,
        hiddenIds: List<String>,
    ) {
        order.clear()
        order.addAll(cardIds.filter { it !in hiddenIds }.distinct())
        hidden.clear()
        hidden.addAll(hiddenIds)
        initialOrder = order.toList()
        initialHidden = hiddenIds.toList()
        dragId = null
        active = true
    }

    fun end() {
        active = false
        dragId = null
    }

    fun moveToMyLists(id: String) {
        order.remove(id)
    }

    fun hide(id: String) {
        order.remove(id)
        if (id !in hidden) hidden.add(id)
    }

    fun restore(id: String) {
        hidden.remove(id)
        if (id !in order) order.add(id)
    }

    fun startDrag(id: String) {
        dragId = id
    }

    fun moveCard(id: String, targetIndex: Int): Boolean {
        val from = order.indexOf(id)
        if (from < 0 || order.isEmpty()) return false
        val to = targetIndex.coerceIn(0, order.lastIndex)
        if (from == to) return false
        val item = order.removeAt(from)
        order.add(to, item)
        return true
    }

    fun endDrag() {
        dragId = null
    }
}

private val CornerInset = 4.dp
private val CornerButton = 24.dp
private val CardSpring = spring<IntOffset>(dampingRatio = 0.82f, stiffness = 380f)

/**
 * Sequential 2-column home card layout with uniform card size and zero gaps.
 * Tap opens, long-press without drag opens the card context menu, long-press and drag reorders cards.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeCardsArea(
    cards: List<SmartListData>,
    hiddenCards: List<SmartListData>,
    adjust: HomeAdjustState,
    horizontalPadding: Dp,
    scrollLock: MutableState<Boolean>?,
    menuOpenId: String?,
    isSelected: (SmartListData) -> Boolean,
    onOpen: (String) -> Unit,
    onEnterAdjust: () -> Unit,
    onOpenMenu: (String) -> Unit,
    onBoundsChanged: (String, Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val colors = LocalGlassColors.current
    val rowH = with(density) { 80.dp.roundToPx() }
    val gap = with(density) { 8.dp.roundToPx() }
    val columns = 2

    Column(modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 3.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val width = constraints.maxWidth
            val cardWidthPx = ((width - gap * (columns - 1)).coerceAtLeast(0)) / columns.toFloat()
            val rects = cards.indices.associate { i ->
                val c = i % columns
                val r = i / columns
                val left = (c * (cardWidthPx + gap)).roundToInt()
                val top = r * (rowH + gap)
                val right = if (c == columns - 1) width else (left + cardWidthPx).roundToInt()
                cards[i].id to android.graphics.Rect(left, top, right, top + rowH)
            }
            val rows = (cards.size + columns - 1) / columns
            val totalPx = if (rows == 0) 0 else rows * rowH + (rows - 1) * gap
            val totalHeight by animateDpAsState(with(density) { totalPx.toDp() }, spring(0.86f, 380f), label = "homeCardsHeight")
            val latestCardCount by rememberUpdatedState(cards.size)

            Box(Modifier.fillMaxWidth().height(totalHeight)) {
                cards.forEach { card ->
                    key(card.id) {
                        val target = rects.getValue(card.id)
                        val pos = remember { Animatable(IntOffset(target.left, target.top), IntOffset.VectorConverter) }
                        val dragging = adjust.dragId == card.id
                        LaunchedEffect(target.left, target.top, dragging) {
                            if (!dragging) pos.animateTo(IntOffset(target.left, target.top), CardSpring)
                        }
                        val w = with(density) { target.width().toDp() }
                        val h = with(density) { target.height().toDp() }
                        val lift by animateFloatAsState(if (dragging) 1.04f else 1f, spring(0.7f, Spring.StiffnessMedium), label = "cardLift")
                        val scope = rememberCoroutineScope()
                        val latestActive by rememberUpdatedState(adjust.active)
                        var held by remember { mutableStateOf(false) }
                        val cardWindowPos = remember { mutableStateOf(Offset.Zero) }
                        val isPinnedCard = card.id.startsWith("pinned:")

                        Box(
                            Modifier
                                .zIndex(if (dragging || held) 2f else if (adjust.active) 1f else 0f)
                                .offset { pos.value }
                                .width(w)
                                .height(h)
                                .graphicsLayer {
                                    scaleX = lift
                                    scaleY = lift
                                    alpha = if (menuOpenId == card.id) 0f else 1f
                                }
                                .onGloballyPositioned {
                                    cardWindowPos.value = it.positionInWindow()
                                    onBoundsChanged(
                                        card.id,
                                        Rect(
                                            it.positionInWindow(),
                                            androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat()),
                                        ),
                                    )
                                }
                                .pointerInput(card.id) {
                                    val slop = viewConfiguration.touchSlop
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val inAdjust = latestActive
                                        if (inAdjust) {
                                            val zone = (CornerInset + CornerButton + CornerInset).toPx()
                                            val p = down.position
                                            if (p.x < zone && p.y < zone) return@awaitEachGesture
                                        }
                                        val holdMs = if (inAdjust) 280L else viewConfiguration.longPressTimeoutMillis
                                        var outcome = 0
                                        val downWindow = cardWindowPos.value
                                        fun scrolledAway() = (cardWindowPos.value - downWindow).getDistance() > slop / 2
                                        withTimeoutOrNull(holdMs) {
                                            while (true) {
                                                val e = awaitPointerEvent()
                                                val c = e.changes.firstOrNull { it.id == down.id }
                                                if (c == null || !c.pressed) {
                                                    outcome = if (scrolledAway()) 2 else 1
                                                    break
                                                }
                                                if (c.isConsumed || (c.position - down.position).getDistance() > slop || scrolledAway()) {
                                                    outcome = 2
                                                    break
                                                }
                                            }
                                        }
                                        when (outcome) {
                                            1 -> if (!inAdjust) onOpen(card.id)
                                            2 -> Unit
                                            else -> {
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                held = true
                                                var dragged = false
                                                var cardPos = pos.value
                                                try {
                                                    while (true) {
                                                        val e = awaitPointerEvent()
                                                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                                        val d = c.positionChangeIgnoreConsumed()
                                                        e.changes.forEach { it.consume() }
                                                        if (!c.pressed) break
                                                        if (!dragged && (c.position - down.position).getDistance() > slop) {
                                                            dragged = true
                                                            if (!latestActive) onEnterAdjust()
                                                            adjust.startDrag(card.id)
                                                            scrollLock?.value = true
                                                        }
                                                        if (dragged) {
                                                            cardPos = IntOffset(cardPos.x + d.x.roundToInt(), cardPos.y + d.y.roundToInt())
                                                            scope.launch { pos.snapTo(cardPos) }
                                                            val maxRow = ((latestCardCount + columns - 1) / columns - 1).coerceAtLeast(0)
                                                            val col = ((cardPos.x + cardWidthPx / 2f) / (cardWidthPx + gap)).toInt().coerceIn(0, columns - 1)
                                                            val row = ((cardPos.y + rowH / 2f) / (rowH + gap)).toInt().coerceIn(0, maxRow)
                                                            val targetIdx = (row * columns + col).coerceIn(0, (latestCardCount - 1).coerceAtLeast(0))
                                                            if (adjust.moveCard(card.id, targetIdx)) {
                                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                            }
                                                        }
                                                    }
                                                } finally {
                                                    held = false
                                                    if (dragged) {
                                                        adjust.endDrag()
                                                        scrollLock?.value = false
                                                    }
                                                }
                                                if (!dragged) onOpenMenu(card.id)
                                            }
                                        }
                                    }
                                }
                        ) {
                            val cardBackdrop = rememberLayerBackdrop()
                            Box(Modifier.matchParentSize().layerBackdrop(cardBackdrop)) {
                                SmartCardContent(
                                    iconResId = card.iconResId,
                                    name = card.name,
                                    count = card.count,
                                    gradientColors = card.gradientColors,
                                    isTodayCard = false,
                                    iconSystemName = card.iconSystemName,
                                    isSelected = isSelected(card),
                                    cardId = card.id,
                                )
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = adjust.active && !dragging && (isPinnedCard || card.id in BuiltInSmartGlyphIds),
                                enter = fadeIn() + scaleIn(initialScale = 0.4f),
                                exit = fadeOut() + scaleOut(targetScale = 0.4f),
                                modifier = Modifier.align(Alignment.TopStart).padding(CornerInset),
                            ) {
                                if (isPinnedCard) {
                                    GlasmioIconButton(onClick = { adjust.moveToMyLists(card.id) }, backdrop = cardBackdrop, size = CornerButton) {
                                        SfIcon("pin.slash.fill", stringResource(R.string.action_unpin), tint = colors.content, size = 13.dp)
                                    }
                                } else {
                                    GlasmioIconButton(onClick = { adjust.hide(card.id) }, backdrop = cardBackdrop, size = CornerButton) {
                                        SfIcon("eye.slash", stringResource(R.string.copy_home_adjust_hide), tint = colors.content, size = 13.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Hidden cards, shown only while adjusting; tap one to put it back at the end.
        AnimatedVisibility(
            visible = adjust.active && hiddenCards.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(Modifier.padding(top = 14.dp)) {
                Text(stringResource(R.string.copy_home_adjust_hidden), fontSize = 13.sp, color = colors.secondaryContent, modifier = Modifier.padding(start = 12.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    hiddenCards.forEach { card ->
                        GlasmioButton(onClick = { adjust.restore(card.id) }, sampleBackdrop = false) {
                            SmartListGlyph(card.id, if (card.id == "all") Color(0xFF5B626A) else card.accentColor, Modifier.size(18.dp))
                            Text(card.name, modifier = Modifier.padding(start = 6.dp), color = colors.content)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeAdjustDialogs(
    showDiscard: Boolean,
    onKeepEditing: () -> Unit,
    onDiscard: () -> Unit,
) {
    if (showDiscard) {
        io.github.neoruaa.glasmio.ui.GlasmioAlertDialog(
            visible = true,
            title = stringResource(R.string.copy_home_adjust_discard_changes),
            message = stringResource(R.string.copy_home_adjust_your_changes_to_the_home_cards_will_be_lost),
            onDismissRequest = onKeepEditing,
            buttons = listOf(
                io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec(label = stringResource(R.string.copy_home_adjust_keep_editing), role = io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole.Cancel, onClick = onKeepEditing),
                io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec(label = stringResource(R.string.copy_home_adjust_discard), role = io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole.Destructive, onClick = onDiscard),
            ),
        )
    }
}
