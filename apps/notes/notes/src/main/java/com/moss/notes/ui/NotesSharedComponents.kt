package com.moss.notes.ui
import java.time.format.TextStyle as JavaTextStyle
import java.time.format.FormatStyle
import com.moss.notes.R
import androidx.compose.ui.res.stringResource
import android.content.Context

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.notes.data.NoteItemModel
import com.moss.notes.data.NoteSortBy
import com.moss.notes.theme.NotesPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Colored rounded-square badge icon matching Smart Filter rows & Call Recordings card. */
@Composable
fun NotesBadgeIcon(
    systemName: String,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    cornerRadius: Dp = 8.dp,
    iconSize: Dp = 17.dp,
    iconTint: Color = Color.White,
) {
    val shape = ContinuousRoundedRectangle(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        SfIcon(
            systemName = systemName,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Custom-drawn authentic Apple iCloud app icon: crisp white rounded-square tile with hairline border
 * and Apple's iconic 3-lobe cloud filled with a sky-blue to vibrant-blue vertical gradient.
 */
@Composable
fun AppleICloudIcon(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    cornerRadius: Dp = 9.dp,
) {
    val colors = GlasmioTheme.colors
    val shape = ContinuousRoundedRectangle(cornerRadius)
    val tileBg = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF4F6FA)))
    val tileBorder = if (colors.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.10f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tileBg)
            .border(0.6.dp, tileBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            fun px(x: Float) = x / 100f * w
            fun py(y: Float) = y / 100f * h

            val cloud = Path().apply {
                // Authentic Apple iCloud 3-lobe silhouette centered inside 100x100 grid
                moveTo(px(27.5f), py(74.5f))
                lineTo(px(74.5f), py(74.5f))
                // Right lower lobe
                cubicTo(px(85.2f), py(74.5f), px(92.0f), py(66.8f), px(92.0f), py(57.5f))
                cubicTo(px(92.0f), py(49.2f), px(86.2f), py(42.2f), px(78.2f), py(40.8f))
                // Tall upper-right main dome
                cubicTo(px(77.4f), py(27.4f), px(66.6f), py(18.5f), px(53.2f), py(18.5f))
                cubicTo(px(41.8f), py(18.5f), px(32.2f), py(25.8f), px(29.2f), py(36.2f))
                // Subtle upper-left shoulder lobe
                cubicTo(px(26.6f), py(35.3f), px(23.8f), py(35.2f), px(21.0f), py(36.2f))
                cubicTo(px(14.0f), py(38.6f), px(9.5f), py(45.2f), px(9.5f), py(53.2f))
                cubicTo(px(9.5f), py(65.2f), px(17.2f), py(74.5f), px(27.5f), py(74.5f))
                close()
            }

            // Primary Apple iCloud sky-blue -> vibrant iOS blue gradient
            drawPath(
                path = cloud,
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF7AD9FF),
                        0.45f to Color(0xFF33A9FB),
                        1.0f to Color(0xFF007AFF),
                    ),
                    startY = py(18.5f),
                    endY = py(75.0f),
                ),
            )

            // Soft top specular highlight for iOS icon depth
            drawPath(
                path = cloud,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.28f),
                        Color.Transparent,
                    ),
                    start = Offset(px(30f), py(18f)),
                    end = Offset(px(60f), py(52f)),
                ),
            )
        }
    }
}

/** Circular Liquid Glass icon button powered by GlasmioIconButton (Navigation glass + press physics + menu portal). */
@Composable
fun NotesCircularGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    enabled: Boolean = true,
    onBoundsChanged: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    GlasmioIconButton(
        onClick = onClick,
        modifier = modifier.then(
            if (onBoundsChanged != null) {
                Modifier.onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
            } else {
                Modifier
            },
        ),
        style = GlassSurfaceStyle.Navigation,
        enabled = enabled,
        size = size,
    ) {
        content()
    }
}

/** State bridged from [NotesListScreen] to the hoisted persistent [NotesBottomSearchBar]. */
data class NoteSelectionBarState(
    val active: Boolean = false,
    val selectedCount: Int = 0,
    val onMove: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

/**
 * Signature yellow circular checkmark confirm button.
 * Uses strict [CircleShape] clipping and spring press scale without Glasmio's API 36+
 * rectangular RuntimeXfermode press-glow pass, eliminating both the yellow click flash
 * and the rectangular yellow frame during AnimatedContent/AnimatedVisibility exits.
 */
@Composable
fun NotesYellowCheckButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 520f),
        label = "yellowCheckPressScale",
    )
    val disabledBg = if (colors.isDark) Color(0xFF2C2C2E) else NotesPalette.DisabledConfirmBg
    val disabledFg = if (colors.isDark) Color(0xFF636366) else NotesPalette.DisabledConfirmIcon
    val fillBrush = if (enabled) {
        Brush.verticalGradient(listOf(NotesPalette.YellowBright, NotesPalette.Yellow, NotesPalette.YellowDeep))
    } else {
        SolidColor(disabledBg)
    }
    val rimBrush = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (enabled) 0.55f else if (colors.isDark) 0.16f else 0.70f),
            Color.Transparent,
            Color.White.copy(alpha = if (enabled) 0.22f else if (colors.isDark) 0.08f else 0.30f),
        ),
    )
    val fg = if (enabled) Color.White else disabledFg
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (enabled) 4.dp.toPx() else 1.dp.toPx()
                shape = CircleShape
                clip = false
                ambientShadowColor = Color.Black.copy(alpha = if (colors.isDark) 0.40f else 0.16f)
                spotShadowColor = Color.Black.copy(alpha = if (colors.isDark) 0.40f else 0.16f)
            }
            .clip(CircleShape)
            .background(fillBrush, CircleShape)
            .border(0.6.dp, rimBrush, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        SfIcon(
            systemName = "checkmark",
            contentDescription = stringResource(R.string.action_done),
            tint = fg,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Signature bottom Liquid Glass search capsule + detached compose/close button.
 * When [selectionMode] is active, the search capsule continuously morphs into the bottom-left
 * Move (`folder`) circular button while the compose button morphs in place into Delete (`trash`).
 */
@Composable
fun NotesBottomSearchBar(
    query: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    searchActive: Boolean,
    onActivateSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onComposeClick: () -> Unit,
    onMicClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false,
    selectionMode: Boolean = false,
    selectionEnabled: Boolean = false,
    onMoveSelected: () -> Unit = {},
    onDeleteSelected: () -> Unit = {},
) {
    val colors = GlasmioTheme.colors
    val focusRequester = remember { FocusRequester() }
    val selectProgress by animateFloatAsState(
        targetValue = if (selectionMode) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
        label = "bottomBarSelectionMorph",
    )
    val selectionTint by animateColorAsState(
        targetValue = if (selectionEnabled) colors.content else colors.tertiaryContent,
        animationSpec = tween(160),
        label = "bottomBarSelectionTint",
    )

    LaunchedEffect(searchActive, autoFocus, selectionMode) {
        if (searchActive && autoFocus && !selectionMode) {
            kotlinx.coroutines.delay(60)
            runCatching { focusRequester.requestFocus() }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        val barHeight = 44.dp
        val fullCapsuleWidth = (maxWidth - barHeight - 12.dp).coerceAtLeast(barHeight)
        val clampedProgress = selectProgress.coerceIn(0f, 1f)
        val morphWidth = lerp(fullCapsuleWidth, barHeight, clampedProgress)
        val searchContentAlpha = (1f - clampedProgress * 2.2f).coerceIn(0f, 1f)
        val folderIconAlpha = ((clampedProgress - 0.30f) / 0.70f).coerceIn(0f, 1f)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassSurface(
                modifier = Modifier
                    .width(morphWidth)
                    .height(barHeight),
                style = GlassSurfaceStyle.Navigation,
                shape = Capsule(),
                enabled = !selectionMode || selectionEnabled,
                onClick = when {
                    selectionMode -> if (selectionEnabled) onMoveSelected else null
                    !searchActive -> onActivateSearch
                    else -> null
                },
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (searchContentAlpha > 0.01f) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = searchContentAlpha }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SfIcon(
                                systemName = "magnifyingglass",
                                contentDescription = stringResource(R.string.action_search),
                                tint = colors.content.copy(alpha = 0.85f),
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (query.text.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.action_search),
                                        style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Normal),
                                        color = colors.secondaryContent,
                                        maxLines = 1,
                                    )
                                }
                                if (searchActive && !selectionMode) {
                                    BasicTextField(
                                        value = query,
                                        onValueChange = onQueryChange,
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 17.sp, color = colors.content),
                                        cursorBrush = SolidColor(NotesPalette.Yellow),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = {}),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester),
                                    )
                                }
                            }
                            if (searchActive && query.text.isNotEmpty() && !selectionMode) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(colors.tertiaryContent)
                                        .clickable { onQueryChange(TextFieldValue()) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SfIcon(
                                        systemName = "xmark",
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (folderIconAlpha > 0.01f) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                alpha = folderIconAlpha
                                val s = 0.72f + 0.28f * folderIconAlpha
                                scaleX = s
                                scaleY = s
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon(
                                systemName = "folder",
                                contentDescription = stringResource(R.string.action_move),
                                tint = selectionTint,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            val trailingMode = when {
                selectionMode -> "trash"
                searchActive -> "xmark"
                else -> "compose"
            }
            NotesCircularGlassButton(
                onClick = when {
                    selectionMode -> onDeleteSelected
                    searchActive -> onCloseSearch
                    else -> onComposeClick
                },
                enabled = !selectionMode || selectionEnabled,
                size = barHeight,
            ) {
                AnimatedContent(
                    targetState = trailingMode,
                    transitionSpec = {
                        (fadeIn(tween(160)) + scaleIn(spring(0.82f, 420f), initialScale = 0.74f)) togetherWith
                            (fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.74f))
                    },
                    label = "searchBarTrailingIcon",
                ) { mode ->
                    when (mode) {
                        "trash" -> SfIcon(
                            systemName = "trash",
                            contentDescription = stringResource(R.string.action_delete),
                            tint = selectionTint,
                            modifier = Modifier.size(22.dp),
                        )
                        "xmark" -> SfIcon(
                            systemName = "xmark",
                            contentDescription = stringResource(R.string.action_close_search),
                            tint = colors.content,
                            modifier = Modifier.size(22.dp),
                        )
                        else -> SfIcon(
                            systemName = "square.and.pencil",
                            contentDescription = stringResource(R.string.list_new_note),
                            tint = colors.content,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

internal fun NoteItemModel.listTimestamp(sortBy: NoteSortBy): Long =
    if (sortBy == NoteSortBy.CREATED) createdAt else modifiedAt

/** Formats a note's timestamp for list rows using the active locale. */
fun formatNoteRowTime(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val zdt = Instant.ofEpochSecond(epochSec).atZone(zone)
    val today = LocalDate.now(zone)
    val locale = Locale.getDefault()
    return if (zdt.toLocalDate() == today) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(zdt)
    } else {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale).format(zdt)
    }
}

/** Formats a full recording timestamp using the active locale. */
fun formatRecordingDateTime(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val zdt = Instant.ofEpochSecond(epochSec).atZone(zone)
    val locale = Locale.getDefault()
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .format(zdt)
}

/** Groups notes into localized date sections matching Apple Notes (Pinned, Today, Yesterday, month, year). */
fun groupNotesByDate(
    notes: List<NoteItemModel>,
    groupByDate: Boolean,
    context: Context? = null,
    sortBy: NoteSortBy = NoteSortBy.DEFAULT_MODIFIED,
    clock: Clock = Clock.systemDefaultZone(),
): List<Pair<String, List<NoteItemModel>>> {
    if (notes.isEmpty()) return emptyList()
    val pinned = notes.filter { it.pinned }
    val rest = notes.filterNot { it.pinned }
    val result = mutableListOf<Pair<String, List<NoteItemModel>>>()
    val pinnedLabel = context?.getString(R.string.list_pinned) ?: "Pinned"
    if (pinned.isNotEmpty()) {
        result += pinnedLabel to pinned
    }
    if (!groupByDate) {
        if (rest.isNotEmpty()) result += "" to rest
        return result
    }
    val zone = clock.zone
    val today = LocalDate.now(clock)
    val locale = Locale.getDefault()
    val todayLabel = context?.getString(R.string.date_today) ?: "Today"
    val yesterdayLabel = context?.getString(R.string.date_yesterday) ?: "Yesterday"
    val prev7Label = context?.getString(R.string.date_previous_7_days) ?: "Previous 7 Days"
    val prev30Label = context?.getString(R.string.date_previous_30_days) ?: "Previous 30 Days"
    val orderedBuckets = linkedMapOf<String, MutableList<NoteItemModel>>()
    for (note in rest) {
        val timestamp = note.listTimestamp(sortBy)
        val date = if (timestamp > 0L) {
            Instant.ofEpochSecond(timestamp).atZone(zone).toLocalDate()
        } else {
            today
        }
        val label = when {
            date == today -> todayLabel
            date == today.minusDays(1) -> yesterdayLabel
            date.isAfter(today.minusDays(7)) -> prev7Label
            date.isAfter(today.minusDays(30)) -> prev30Label
            date.year == today.year -> date.month.getDisplayName(JavaTextStyle.FULL_STANDALONE, locale)
            else -> date.year.toString()
        }
        orderedBuckets.getOrPut(label) { mutableListOf() }.add(note)
    }
    for ((k, v) in orderedBuckets) result += k to v
    return result
}

/** Helper modifier for crisp iOS 27 hairline border on floating panels. */
fun Modifier.iosHairlineBorder(color: Color = Color(0x14000000), cornerRadius: Dp = 26.dp): Modifier =
    this.border(width = 0.5.dp, color = color, shape = ContinuousRoundedRectangle(cornerRadius))

/** Non-linear rubber-band swipe damping ported 1:1 from Todo-reminders' `ListSwipeActions.kt`. */
internal fun nonLinearSwipeOffset(raw: Float, revealDistance: Float, maxOffset: Float): Float {
    if (raw == 0f || maxOffset <= 0f) return 0f
    val sign = kotlin.math.sign(raw)
    val absRaw = kotlin.math.abs(raw)
    if (absRaw <= revealDistance) return sign * absRaw.coerceAtMost(maxOffset)
    val extra = absRaw - revealDistance
    val limit = (maxOffset - revealDistance).coerceAtLeast(1f)
    val dampedExtra = limit * (1f - kotlin.math.exp((-extra / limit).toDouble()).toFloat())
    return sign * (revealDistance + dampedExtra).coerceAtMost(maxOffset)
}

internal fun inverseNonLinearSwipeOffset(offset: Float, revealDistance: Float, maxOffset: Float): Float {
    if (offset == 0f || maxOffset <= 0f) return 0f
    val sign = kotlin.math.sign(offset)
    val absOff = kotlin.math.abs(offset)
    if (absOff <= revealDistance) return sign * absOff
    val limit = (maxOffset - revealDistance).coerceAtLeast(1f)
    val ratio = ((absOff - revealDistance) / limit).coerceIn(0f, 0.995f)
    return sign * (revealDistance - limit * kotlin.math.ln((1f - ratio).toDouble()).toFloat())
}
