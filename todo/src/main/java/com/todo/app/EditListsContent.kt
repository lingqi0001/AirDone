package com.todo.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import kotlin.math.roundToInt
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.floor
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioReorderableGroup

internal data class SmartListEditItem(
    val data: SmartListData,
    val isVisible: Boolean,
)

@Composable
internal fun EditLiftedRow(state: EditCrossDragState, rootOrigin: () -> Offset) {
    val point = state.settlePoint ?: state.point ?: return
    val content = state.overlay ?: return
    if (state.source == null || state.rowWidth <= 0f) return
    val width = with(LocalDensity.current) { state.rowWidth.toDp() }
    val colors = GlasmioTheme.colors
    val pixel = LocalReminderPixel.current
    val cell = cellPx(2.dp)
    Box(
        Modifier.offset {
            val origin = rootOrigin()
            IntOffset((point.x - state.grabOffset.x - origin.x).roundToInt(),
                (point.y - state.grabOffset.y - origin.y).roundToInt())
        }
            .width(width).height(52.dp).zIndex(20f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxSize()
                .alpha(0.9f)
                .then(if (pixel != null) Modifier.drawBehind { drawPixelCard(cell, pixel) } else Modifier.glasmioGroupedListBackground())
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                content()
                Box(Modifier.width(38.dp), contentAlignment = Alignment.Center) {
                    SfIcon("line.3.horizontal", null, tint = colors.tertiaryContent, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
internal fun SmartListsEditGroup(
    items: List<SmartListEditItem>,
    onToggleVisibility: (String) -> Unit,
    onReorder: (List<SmartListEditItem>) -> Unit,
    onUnpin: (String) -> Unit,
    onUnpinAt: (String, Int, String?) -> Unit,
    onPinnedInfo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val shape = remember { ContinuousRoundedRectangle(26.dp) }
    val crossDrag = LocalEditCrossDrag.current
    val dragPosition = LocalListEditDragPosition.current
    val scrollLock = LocalListSwipeDragging.current
    val pinnableContainer = LocalPinnableContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rowHeightPx = with(LocalDensity.current) { 52.dp.toPx() }
    var lastPoint by remember { mutableStateOf(Offset.Zero) }
    var pinHandle by remember { mutableStateOf<PinnableContainer.PinnedHandle?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { pinHandle?.release(); if (crossDrag?.source?.startsWith("smart") == true) { crossDrag.settlePoint = null; crossDrag.source = null; crossDrag.point = null; dragPosition?.value = null; scrollLock?.value = false } }
    }
    val smartBounds = crossDrag?.smartBounds
    val incomingY = crossDrag?.point?.let { it.y - (crossDrag?.grabOffset?.y ?: 0f) + rowHeightPx / 2f }
    val acceptsUserDrag = crossDrag?.source == "user" && smartBounds != null && incomingY != null && incomingY in smartBounds.top..smartBounds.bottom
    val incomingIndex = if (acceptsUserDrag)
        floor((incomingY!! - smartBounds!!.top) / rowHeightPx).toInt().coerceIn(0, items.size)
    else -1
    SideEffect { if (crossDrag?.source == "user") crossDrag.smartIndex = incomingIndex }
    GlasmioReorderableGroup(
        items = items,
        onReorder = onReorder,
        dragHandleContentDescription = stringResource(R.string.edit_lists_drag_handle),
        moveUpLabel = stringResource(R.string.edit_lists_move_up),
        moveDownLabel = stringResource(R.string.edit_lists_move_down),
        externalGapIndex = incomingIndex.takeIf { it >= 0 },
        hideDraggedItem = crossDrag?.source?.startsWith("smart") == true,
        hideItem = { item -> crossDrag?.source?.startsWith("smart") == true && crossDrag?.draggedId == item.data.id },
        onExternalDragStart = { item, rowBounds ->
            pinHandle = pinnableContainer?.pin()
            crossDrag?.source = if (item.data.id.startsWith("pinned:")) "smartPinned" else "smartBuiltin"
            crossDrag?.draggedId = item.data.id
            val bounds = crossDrag?.smartBounds
            if (bounds != null && crossDrag != null) {
                val index = items.indexOfFirst { it.data.id == item.data.id }.coerceAtLeast(0)
                // Anchor to the dragged row's own bounds rather than deriving the top from
                // group bounds + index; any row spacing or scroll offset then cancels out.
                val left = if (rowBounds == Rect.Zero) bounds.left else rowBounds.left
                val top = if (rowBounds == Rect.Zero) bounds.top + index * rowHeightPx else rowBounds.top
                crossDrag.grabOffset = Offset(lastPoint.x - left, lastPoint.y - top)
                crossDrag.rowWidth = if (rowBounds == Rect.Zero) bounds.width else rowBounds.width
                crossDrag.point = lastPoint
                crossDrag.overlay = {
                    SmartListEditRowContent(item, {}, Color(0xFF0A84FF), colors.tertiaryContent, colors.content, {}, {})
                }
            }
            scrollLock?.value = true
        },
        onExternalDragPosition = { point ->
            lastPoint = point
            if (crossDrag?.source?.startsWith("smart") == true) {
                crossDrag.point = point
                dragPosition?.value = point
            }
        },
        onExternalDragEnd = { item ->
            val point = crossDrag?.point
            val target = crossDrag?.userBounds
            val centerY = point?.let { it.y - (crossDrag?.grabOffset?.y ?: 0f) + rowHeightPx / 2f }
            val accepted = item.data.id.startsWith("pinned:") && centerY != null && target != null && centerY in target.top..target.bottom
            if (accepted) {
                val hoveredId = crossDrag?.hoveredUserListId
                val index = crossDrag?.userIndex?.takeIf { it >= 0 }
                    ?: floor((centerY!! - target!!.top) / rowHeightPx).toInt().coerceAtLeast(0)
                val start = point!!
                val endY = target.top + index * rowHeightPx + (crossDrag?.grabOffset?.y ?: 0f)
                crossDrag?.hoveredUserListId = null
                scope.launch {
                    animate(0f, 1f, animationSpec = tween(durationMillis = 160)) { progress, _ ->
                        crossDrag?.settlePoint = Offset(start.x, start.y + (endY - start.y) * progress)
                    }
                    onUnpinAt(item.data.id.removePrefix("pinned:"), index, hoveredId)
                    pinHandle?.release(); pinHandle = null
                    crossDrag?.settlePoint = null
                    crossDrag?.source = null; crossDrag?.point = null; crossDrag?.overlay = null
                }
            } else if (!item.data.id.startsWith("pinned:") && point != null && target != null && target.contains(point)) {
                Toast.makeText(context, R.string.edit_lists_builtin_cannot_move, Toast.LENGTH_SHORT).show()
            }
            if (!accepted) {
                crossDrag?.hoveredUserListId = null
                pinHandle?.release(); pinHandle = null
                crossDrag?.settlePoint = null
                crossDrag?.source = null; crossDrag?.point = null; crossDrag?.overlay = null
            }
            dragPosition?.value = null; scrollLock?.value = false
            accepted
        },
        modifier = modifier.fillMaxWidth(),
    ) { item ->
        SmartListEditRowContent(
            item = item,
            onToggle = { onToggleVisibility(item.data.id) },
            accentColor = Color(0xFF0A84FF),
            secondaryColor = colors.tertiaryContent,
            contentColor = colors.content,
            onUnpin = onUnpin,
            onPinnedInfo = onPinnedInfo,
        )
    }
}

@Composable
private fun RowScope.SmartListEditRowContent(
    item: SmartListEditItem,
    onToggle: () -> Unit,
    accentColor: Color,
    secondaryColor: Color,
    contentColor: Color,
    onUnpin: (String) -> Unit,
    onPinnedInfo: (String) -> Unit,
) {
    val pinnedId = item.data.id.removePrefix("pinned:").takeIf { item.data.id.startsWith("pinned:") }
    Row(
        modifier = Modifier
            .weight(1f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = if (pinnedId == null) Role.Checkbox else Role.Button,
                enabled = pinnedId == null,
                onClick = onToggle,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (pinnedId != null) {
            Box(Modifier.size(22.dp).calendarChip(Color(0xFFFF453A), CircleShape)
                .clickable(role = Role.Button) { onUnpin(pinnedId) },
                contentAlignment = Alignment.Center) {
                SfIcon("minus", null, tint = Color.White, modifier = Modifier.size(12.dp))
            }
        } else if (item.isVisible) {
            if (reminderPixelOn()) PixelSelectionMark(true, accentColor, secondaryColor)
            else Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(
                    systemName = "checkmark",
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        } else {
            if (reminderPixelOn()) PixelSelectionMark(false, accentColor, secondaryColor)
            else Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, secondaryColor, CircleShape),
            )
        }

        Box(
            modifier = Modifier
                .size(32.dp)
                .calendarChip(item.data.accentColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val iconName = item.data.iconSystemName ?: smartListSystemIcon(item.data.id)
            if (item.data.id in BuiltInSmartGlyphIds) {
                SmartListGlyph(item.data.id, Color.White, Modifier.size(19.dp))
            } else {
                ListBadgeIcon(
                    systemName = iconName,
                    badgeColor = item.data.accentColor,
                    modifier = Modifier.size(if (iconName == SMART_LIST_ICON) 18.dp else 16.dp),
                )
            }
        }

        Text(
            text = item.data.editName ?: item.data.name,
            style = IosTypography.body,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (pinnedId != null) {
            Box(Modifier.size(28.dp).clip(CircleShape).clickable { onPinnedInfo(pinnedId) },
                contentAlignment = Alignment.Center) {
                BlueInfoIcon(Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun UserListsEditGroup(
    items: List<UserList>,
    onDelete: (UserList) -> Unit,
    onInfo: (UserList) -> Unit,
    onReorder: (List<UserList>) -> Unit,
    onPin: (UserList, Int) -> Unit,
    onCreateGroup: (UserList, UserList) -> Unit,
    pinTarget: Rect?,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    UserListDragGroup(
        items = items,
        onReorder = onReorder,
        onPin = onPin,
        onCreateGroup = onCreateGroup,
        pinTarget = pinTarget,
        modifier = modifier.fillMaxWidth(),
    ) { item ->
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .calendarChip(Color(0xFFFF3B30), CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.action_delete),
                        onClick = { onDelete(item) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(
                    systemName = "minus",
                    contentDescription = stringResource(R.string.action_delete),
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }

            val indentation by animateDpAsState(
                targetValue = if (item.parentGroupId != null) 12.dp else 0.dp,
                // A critically damped spring never overshoots below 0.dp; an underdamped
                // spring (dampingRatio < 1f) dips negative while settling to 0 and makes
                // Modifier.padding throw "Padding must be non-negative" mid-drag.
                animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
                label = "groupRowIndent",
            )
            Row(
                modifier = Modifier.weight(1f).padding(start = indentation.coerceAtLeast(0.dp)),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            if (item.isGroup) {
                Box(
                    modifier = Modifier.size(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GroupStackIcon(
                        tint = colors.secondaryContent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .calendarChip(item.color, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon(
                        systemName = item.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Text(
                text = item.name,
                style = IosTypography.body.copy(
                    fontWeight = if (item.isGroup) FontWeight.Bold else FontWeight.Normal,
                ),
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.action_info),
                        onClick = { onInfo(item) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                BlueInfoIcon(Modifier.size(20.dp))
            }
        }
    }
}

private fun smartListSystemIcon(id: String): String = when (id) {
    "today" -> "calendar"
    "scheduled" -> "calendar.badge.clock"
    "all" -> "tray.fill"
    "flagged" -> "flag.fill"
    "urgent" -> "alarm.fill"
    "completed" -> "checkmark"
    "assigned" -> "person.fill"
    else -> "list.bullet"
}
