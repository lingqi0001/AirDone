package com.moss.notes.ui
import com.moss.notes.R
import androidx.compose.ui.res.stringResource

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import kotlin.math.roundToInt
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.notes.editor.DrawingStrokeData
import com.moss.notes.theme.NotesPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.icons.SfIcon
import android.graphics.BitmapFactory
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scrollable Liquid Glass editing toolbar above the keyboard, matching pages 1–3
 * in references/05-编辑工具栏与格式/01..03.png and 10-引用块激活态.png.
 */
@Composable
fun NoteEditorKeyboardToolbar(
    toolbarPage: Int,
    quoteActive: Boolean,
    boldActive: Boolean,
    italicActive: Boolean,
    underlineActive: Boolean,
    strikeActive: Boolean,
    highlightActive: Boolean = false,
    onOpenFormatPanel: () -> Unit,
    onToggleChecklist: () -> Unit,
    onInsertTable: () -> Unit,
    onOpenAttachmentMenu: () -> Unit,
    onOpenDrawing: () -> Unit,
    onToggleBold: () -> Unit,
    onToggleItalic: () -> Unit,
    onToggleUnderline: () -> Unit,
    onToggleStrike: () -> Unit,
    onOpenHighlightMenu: () -> Unit,
    onOpenAddLink: () -> Unit,
    onOutdent: () -> Unit,
    onIndent: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleQuote: () -> Unit,
    onOpenListStyleMenu: () -> Unit,
    attachAnchor: GlasmioMenuAnchorState? = null,
    highlightAnchor: GlasmioMenuAnchorState? = null,
    listStyleAnchor: GlasmioMenuAnchorState? = null,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val pagerState = rememberPagerState(
        initialPage = toolbarPage.coerceIn(0, 2),
        pageCount = { 3 },
    )
    val snapFling = PagerDefaults.flingBehavior(
        state = pagerState,
        snapPositionalThreshold = 0.25f,
        snapAnimationSpec = spring(dampingRatio = 0.84f, stiffness = 380f),
    )

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .height(48.dp),
        style = GlassSurfaceStyle.Navigation,
        shape = Capsule(),
    ) {
        HorizontalPager(
            state = pagerState,
            flingBehavior = snapFling,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                when (page) {
                    0 -> {
                        // 第一段: 格式 | 核对清单 | 表格 | 附件 | 涂鸦
                        Text(
                            text = stringResource(R.string.editor_format),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.content,
                            modifier = Modifier
                                .clip(Capsule())
                                .clickable(onClick = onOpenFormatPanel)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                        ToolbarIconBtn("checklist", stringResource(R.string.editor_checklist), false, onToggleChecklist)
                        ToolbarIconBtn("tablecells", stringResource(R.string.editor_table), false, onInsertTable)
                        ToolbarIconBtn(
                            icon = "paperclip",
                            desc = stringResource(R.string.editor_attachments),
                            active = false,
                            onClick = onOpenAttachmentMenu,
                            modifier = if (attachAnchor != null) {
                                Modifier.glasmioMenuAnchor(attachAnchor, onOpenMenu = onOpenAttachmentMenu)
                            } else {
                                Modifier
                            },
                        )
                        ToolbarIconBtn("pencil.tip.crop.circle", stringResource(R.string.editor_drawing), false, onOpenDrawing)
                    }
                    1 -> {
                        // 第二段: B | I | U | S | 高亮 | 链接
                        ToolbarTextBtn("B", boldActive, FontWeight.Bold, FontStyle.Normal, TextDecoration.None, onToggleBold)
                        ToolbarTextBtn("I", italicActive, FontWeight.Normal, FontStyle.Italic, TextDecoration.None, onToggleItalic)
                        ToolbarTextBtn("U", underlineActive, FontWeight.Normal, FontStyle.Normal, TextDecoration.Underline, onToggleUnderline)
                        ToolbarTextBtn("S", strikeActive, FontWeight.Normal, FontStyle.Normal, TextDecoration.LineThrough, onToggleStrike)
                        ToolbarIconBtn(
                            icon = "highlighter",
                            desc = stringResource(R.string.editor_highlight),
                            active = highlightActive,
                            onClick = onOpenHighlightMenu,
                            modifier = if (highlightAnchor != null) {
                                Modifier.glasmioMenuAnchor(highlightAnchor, onOpenMenu = onOpenHighlightMenu)
                            } else {
                                Modifier
                            },
                        )
                        ToolbarIconBtn("link", stringResource(R.string.editor_link), false, onOpenAddLink)
                    }
                    else -> {
                        // 第三段: 缩进 | 上移 | 下移 | 引用块 | 列表样式
                        ToolbarIconBtn("decrease.indent", stringResource(R.string.editor_decrease_indent), false, onOutdent)
                        ToolbarIconBtn("increase.indent", stringResource(R.string.editor_increase_indent), false, onIndent)
                        ToolbarIconBtn("arrow.up.to.line", stringResource(R.string.action_move_up), false, onMoveUp)
                        ToolbarIconBtn("arrow.down.to.line", stringResource(R.string.action_move_down), false, onMoveDown)
                        ToolbarIconBtn("text.quote", stringResource(R.string.editor_block_quote), quoteActive, onToggleQuote)
                        ToolbarIconBtn(
                            icon = "list.bullet",
                            desc = stringResource(R.string.editor_list_style),
                            active = false,
                            onClick = onOpenListStyleMenu,
                            modifier = if (listStyleAnchor != null) {
                                Modifier.glasmioMenuAnchor(listStyleAnchor, onOpenMenu = onOpenListStyleMenu)
                            } else {
                                Modifier
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarDivider() {
    Box(
        modifier = Modifier
            .width(0.5.dp)
            .height(22.dp)
            .background(GlasmioTheme.colors.separator),
    )
}

@Composable
private fun ToolbarIconBtn(
    icon: String,
    desc: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (active) NotesPalette.Yellow else Color.Transparent
    val fg = if (active) Color.White else GlasmioTheme.colors.content
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 34.dp)
            .clip(Capsule())
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SfIcon(icon, desc, tint = fg, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ToolbarTextBtn(
    letter: String,
    active: Boolean,
    weight: FontWeight,
    fontStyle: FontStyle,
    decoration: TextDecoration,
    onClick: () -> Unit,
) {
    val bg = if (active) NotesPalette.Yellow else Color.Transparent
    val fg = if (active) Color.White else GlasmioTheme.colors.content
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            fontSize = 18.sp,
            fontWeight = weight,
            fontStyle = fontStyle,
            textDecoration = decoration,
            color = fg,
        )
    }
}

/**
 * Format panel ("格式") matching the iOS 26 Apple Notes screenshots:
 * - Floating Liquid Glass card with bold "格式" header and circular 42dp close button
 * - Single capsule horizontal style track (标题 / 小标题 / 副标题 / 正文 / 等宽样式)
 * - Segmented B | I | U | S pill (solid yellow active capsule) + Highlighter | ColorDot pill
 * - Segmented List pill + Indent pill + standalone Block Quote capsule with Apple-style glyph
 */
@Composable
fun NoteFormatPanel(
    selectedStyle: Int?,
    bold: Boolean,
    italic: Boolean,
    underline: Boolean,
    strike: Boolean,
    highlightActive: Boolean,
    highlightEmphasis: Int,
    quoteActive: Boolean,
    onSelectStyle: (Int?) -> Unit,
    onToggleMark: (String) -> Unit,
    onToggleHighlight: () -> Unit,
    onOpenHighlightMenu: () -> Unit,
    onSelectListStyle: (Int) -> Unit,
    onOutdent: () -> Unit,
    onIndent: () -> Unit,
    onToggleQuote: () -> Unit,
    onClose: () -> Unit,
    highlightAnchor: GlasmioMenuAnchorState? = null,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val pillBg = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)
    val dividerColor = if (colors.isDark) Color(0xFF48484A) else Color.White
    val activeHighlightColor = NotesPalette.highlightColor(highlightEmphasis) ?: NotesPalette.HighlightPurple

    val sheetShape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)
    val sheetBg = if (colors.isDark) Color(0xF01C1C1E) else Color(0xF5F7F7FA)
    val sheetBorder = if (colors.isDark) Color(0x28FFFFFF) else Color(0x99FFFFFF)
    val closeBg = if (colors.isDark) Color(0xFF3A3A3C) else Color.White
    val closeBorder = if (colors.isDark) Color(0x33FFFFFF) else Color(0x14000000)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(18.dp, sheetShape, ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
            .clip(sheetShape)
            .background(sheetBg)
            .border(0.75.dp, sheetBorder, sheetShape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.editor_format),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .shadow(4.dp, CircleShape, ambientColor = Color(0x1F000000), spotColor = Color(0x1F000000))
                        .clip(CircleShape)
                        .background(closeBg)
                        .border(0.5.dp, closeBorder, CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("xmark", stringResource(R.string.action_close), tint = colors.content, modifier = Modifier.size(18.dp))
                }
            }

            // Row 1: Single full-width capsule track with concentric inset & sliding yellow pill indicator
            val styleOptions = remember {
                listOf(
                    Triple(0, R.string.editor_style_title, 22.sp to FontWeight.Bold),
                    Triple(1, R.string.editor_style_heading, 18.sp to FontWeight.Bold),
                    Triple(2, R.string.editor_style_subheading, 16.sp to FontWeight.SemiBold),
                    Triple(null, R.string.editor_style_body, 16.sp to FontWeight.Normal),
                    Triple(4, R.string.editor_style_monospaced, 14.sp to FontWeight.Normal),
                )
            }
            val density = LocalDensity.current
            val selectedIndex = styleOptions.indexOfFirst { it.first == selectedStyle }
            val itemBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
            val activeBounds = if (selectedIndex >= 0) itemBounds[selectedIndex] else null
            var indicatorInitialized by remember { mutableStateOf(false) }
            LaunchedEffect(activeBounds != null) {
                if (activeBounds != null && !indicatorInitialized) {
                    indicatorInitialized = true
                }
            }
            val targetX = activeBounds?.first ?: 0f
            val targetW = activeBounds?.second ?: 0f
            val animatedX by animateFloatAsState(
                targetValue = targetX,
                animationSpec = if (indicatorInitialized) {
                    spring(dampingRatio = 0.82f, stiffness = 420f)
                } else {
                    spring(stiffness = 10_000f)
                },
                label = "stylePillX",
            )
            val animatedW by animateFloatAsState(
                targetValue = targetW,
                animationSpec = if (indicatorInitialized) {
                    spring(dampingRatio = 0.82f, stiffness = 420f)
                } else {
                    spring(stiffness = 10_000f)
                },
                label = "stylePillW",
            )
            val styleScrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(Capsule())
                    .background(pillBg)
                    .padding(3.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(styleScrollState),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (activeBounds != null && animatedW > 0f) {
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(animatedX.roundToInt(), 0) }
                                .width(with(density) { animatedW.toDp() })
                                .height(42.dp)
                                .clip(Capsule())
                                .background(NotesPalette.Yellow),
                        )
                    }
                    Row(
                        modifier = Modifier.height(42.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        styleOptions.forEachIndexed { idx, (code, labelRes, typ) ->
                            val isSelected = selectedStyle == code
                            val textColor by animateColorAsState(
                                targetValue = if (isSelected) Color.White else colors.content,
                                animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                                label = "styleTextColor_$idx",
                            )
                            Box(
                                modifier = Modifier
                                    .height(42.dp)
                                    .onGloballyPositioned { coords ->
                                        itemBounds[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                                    }
                                    .clip(Capsule())
                                    .background(
                                        if (isSelected && activeBounds == null) NotesPalette.Yellow else Color.Transparent,
                                    )
                                    .clickable { onSelectStyle(code) }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    fontSize = typ.first,
                                    fontWeight = typ.second,
                                    fontFamily = if (code == 4) FontFamily.Monospace else FontFamily.Default,
                                    color = textColor,
                                )
                            }
                        }
                    }
                }
            }

            // Row 2: B | I | U | S segmented pill + Highlighter | ColorDot pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(Capsule())
                        .background(pillBg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatSegBtn("B", bold, FontWeight.Bold, FontStyle.Normal, TextDecoration.None, Modifier.weight(1f)) { onToggleMark("bold") }
                    FormatSegDivider(dividerColor)
                    FormatSegBtn("I", italic, FontWeight.Normal, FontStyle.Italic, TextDecoration.None, Modifier.weight(1f)) { onToggleMark("italic") }
                    FormatSegDivider(dividerColor)
                    FormatSegBtn("U", underline, FontWeight.Normal, FontStyle.Normal, TextDecoration.Underline, Modifier.weight(1f)) { onToggleMark("underline") }
                    FormatSegDivider(dividerColor)
                    FormatSegBtn("S", strike, FontWeight.Normal, FontStyle.Normal, TextDecoration.LineThrough, Modifier.weight(1f)) { onToggleMark("strike") }
                }
                Row(
                    modifier = Modifier
                        .height(46.dp)
                        .clip(Capsule())
                        .background(pillBg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(46.dp)
                            .background(if (highlightActive) NotesPalette.Yellow else Color.Transparent)
                            .clickable(onClick = onToggleHighlight),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            "highlighter",
                            stringResource(R.string.editor_highlight),
                            tint = if (highlightActive) Color.White else colors.content,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    FormatSegDivider(dividerColor)
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(46.dp)
                            .then(
                                if (highlightAnchor != null) {
                                    Modifier.glasmioMenuAnchor(
                                        state = highlightAnchor,
                                        onOpenMenu = onOpenHighlightMenu,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(onClick = onOpenHighlightMenu),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(activeHighlightColor),
                        )
                    }
                }
            }

            // Row 3: List styles (3-seg) + Indent (2-seg) + standalone Block Quote button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1.45f)
                        .height(46.dp)
                        .clip(Capsule())
                        .background(pillBg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatIconSegBtn("list.bullet", selectedStyle == 100, Modifier.weight(1f)) { onSelectListStyle(100) }
                    FormatSegDivider(dividerColor)
                    FormatIconSegBtn("list.dash", selectedStyle == 101, Modifier.weight(1f)) { onSelectListStyle(101) }
                    FormatSegDivider(dividerColor)
                    FormatIconSegBtn("list.number", selectedStyle == 102, Modifier.weight(1f)) { onSelectListStyle(102) }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(Capsule())
                        .background(pillBg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatIconSegBtn("decrease.indent", false, Modifier.weight(1f), onOutdent)
                    FormatSegDivider(dividerColor)
                    FormatIconSegBtn("increase.indent", false, Modifier.weight(1f), onIndent)
                }
                Box(
                    modifier = Modifier
                        .size(width = 50.dp, height = 46.dp)
                        .clip(Capsule())
                        .background(if (quoteActive) NotesPalette.Yellow else pillBg)
                        .clickable(onClick = onToggleQuote),
                    contentAlignment = Alignment.Center,
                ) {
                    BlockQuoteGlyph(
                        active = quoteActive,
                        isDark = colors.isDark,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatSegDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(1.5.dp)
            .height(46.dp)
            .background(color),
    )
}

@Composable
private fun BlockQuoteGlyph(active: Boolean, isDark: Boolean, modifier: Modifier = Modifier) {
    val barColor = when {
        active -> Color.White
        isDark -> Color(0xFFEBEBF5)
        else -> Color(0xFF1C1C1E)
    }
    val blockColor = when {
        active -> Color.White.copy(alpha = 0.50f)
        isDark -> Color(0xFFAEAEB2)
        else -> Color(0xFF6E6E73)
    }
    Canvas(modifier = modifier) {
        val barWidth = size.width * 0.08f
        val barHeight = size.height * 0.74f
        val barTopY = (size.height - barHeight) * 0.5f
        val leftX = size.width * 0.16f
        drawRoundRect(
            color = barColor,
            topLeft = Offset(leftX, barTopY),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
        )
        val rectX = leftX + barWidth + size.width * 0.11f
        val rectW = size.width * 0.48f
        val rectH = size.height * 0.62f
        val rectTopY = (size.height - rectH) * 0.5f
        drawRoundRect(
            color = blockColor,
            topLeft = Offset(rectX, rectTopY),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(size.width * 0.13f, size.width * 0.13f),
        )
    }
}

@Composable
private fun FormatSegBtn(
    label: String,
    active: Boolean,
    weight: FontWeight,
    style: FontStyle,
    decoration: TextDecoration,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (active) NotesPalette.Yellow else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 17.sp,
            fontWeight = if (active) FontWeight.Bold else weight,
            fontStyle = style,
            textDecoration = decoration,
            color = if (active) Color.White else colors.content,
        )
    }
}

@Composable
private fun FormatIconSegBtn(
    icon: String,
    active: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (active) NotesPalette.Yellow else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SfIcon(
            icon,
            null,
            tint = if (active) Color.White else GlasmioTheme.colors.content,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Floating 5-color Liquid Glass highlight popover matching iOS 26 Apple Notes:
 * exact order 蓝色 / 薄荷色 / 橙色 / 粉色 / 紫色, left checkmark, solid 20dp dots, no header.
 */
@Composable
fun NoteHighlightColorPopover(
    selectedEmphasis: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val options = listOf(
        Triple(5, stringResource(R.string.editor_color_blue), NotesPalette.HighlightBlue),
        Triple(4, stringResource(R.string.editor_color_mint), NotesPalette.HighlightMint),
        Triple(3, stringResource(R.string.editor_color_orange), NotesPalette.HighlightOrange),
        Triple(2, stringResource(R.string.editor_color_pink), NotesPalette.HighlightPink),
        Triple(1, stringResource(R.string.editor_color_purple), NotesPalette.HighlightPurple),
    )
    GlassSurface(
        modifier = modifier.width(214.dp),
        style = GlassSurfaceStyle.Navigation,
        shape = ContinuousRoundedRectangle(28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            options.forEach { (id, label, dotColor) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(ContinuousRoundedRectangle(18.dp))
                        .clickable { onSelect(id) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.size(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selectedEmphasis == id) {
                            SfIcon(
                                "checkmark",
                                null,
                                tint = colors.content,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.content,
                    )
                }
            }
        }
    }
}

private data class CanvasStroke(
    val points: List<Offset>,
    val color: Color,
    val strokeWidthPx: Float,
    val isEraser: Boolean,
)

/**
 * 07-涂鸦绘图工具栏 matching references/05-编辑工具栏与格式/07-涂鸦绘图工具栏.png.
 * Preserves per-stroke tool width, alpha, and color, and exports strokes on Done.
 */
@Composable
fun NoteDrawingOverlay(
    onDone: () -> Unit,
    onStrokesChanged: ((List<DrawingStrokeData>, Int, Int) -> Unit)? = null,
    initialStrokes: List<DrawingStrokeData> = emptyList(),
    existingAttachmentId: String? = null,
    baseImagePath: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val defaultInk = if (colors.isDark) Color.White else Color.Black
    val eraserColor = if (colors.isDark) NotesPalette.DarkNoteCanvas else NotesPalette.NoteCanvas
    var baseBitmap by remember(existingAttachmentId, baseImagePath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(existingAttachmentId, baseImagePath, initialStrokes.isEmpty()) {
        if (initialStrokes.isEmpty() && !baseImagePath.isNullOrBlank()) {
            baseBitmap = withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(baseImagePath)?.asImageBitmap() }.getOrNull()
            }
        } else {
            baseBitmap = null
        }
    }
    val strokes = remember(existingAttachmentId, initialStrokes) {
        mutableStateListOf<CanvasStroke>().apply {
            initialStrokes.forEach { s ->
                add(
                    CanvasStroke(
                        points = s.points.map { (x, y) -> Offset(x, y) },
                        color = if (s.isEraser) eraserColor else Color(s.colorArgb),
                        strokeWidthPx = s.strokeWidthPx,
                        isEraser = s.isEraser,
                    ),
                )
            }
        }
    }
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var selectedTool by remember { mutableIntStateOf(0) }
    var selectedColor by remember(colors.isDark) { mutableStateOf(defaultInk) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    fun activeStrokeColor(): Color = when (selectedTool) {
        2 -> selectedColor.copy(alpha = 0.45f)
        3 -> eraserColor
        else -> selectedColor
    }

    fun activeStrokeWidth(): Float = when (selectedTool) {
        1 -> 14f
        2 -> 28f
        3 -> 40f
        else -> 7f
    }

    fun notifyStrokes() {
        onStrokesChanged?.invoke(
            strokes.map { s ->
                DrawingStrokeData(
                    points = s.points.map { it.x to it.y },
                    colorArgb = s.color.toArgb(),
                    strokeWidthPx = s.strokeWidthPx,
                    isEraser = s.isEraser,
                )
            },
            canvasSize.width,
            canvasSize.height,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(eraserColor.copy(alpha = 0.96f)),
    ) {
        // Drawing canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged {
                    canvasSize = it
                    if (strokes.isNotEmpty()) notifyStrokes()
                }
                .pointerInput(selectedTool, selectedColor, eraserColor) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            currentPoints = listOf(offset)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            currentPoints = currentPoints + change.position
                        },
                        onDragEnd = {
                            if (currentPoints.isNotEmpty()) {
                                strokes.add(
                                    CanvasStroke(
                                        points = currentPoints,
                                        color = activeStrokeColor(),
                                        strokeWidthPx = activeStrokeWidth(),
                                        isEraser = selectedTool == 3,
                                    ),
                                )
                                currentPoints = emptyList()
                                notifyStrokes()
                            }
                        },
                        onDragCancel = {
                            currentPoints = emptyList()
                        },
                    )
                },
        ) {
            baseBitmap?.let { bmp ->
                val srcW = bmp.width.coerceAtLeast(1).toFloat()
                val srcH = bmp.height.coerceAtLeast(1).toFloat()
                val scale = minOf(size.width / srcW, size.height / srcH)
                val dstW = (srcW * scale).toInt().coerceAtLeast(1)
                val dstH = (srcH * scale).toInt().coerceAtLeast(1)
                val left = ((size.width - dstW) / 2f).toInt()
                val top = ((size.height - dstH) / 2f).toInt()
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(left, top),
                    dstSize = IntSize(dstW, dstH),
                )
            }
            val activeStroke = if (currentPoints.isNotEmpty()) {
                CanvasStroke(
                    points = currentPoints,
                    color = activeStrokeColor(),
                    strokeWidthPx = activeStrokeWidth(),
                    isEraser = selectedTool == 3,
                )
            } else {
                null
            }
            val all = if (activeStroke != null) strokes + activeStroke else strokes
            for (stroke in all) {
                val pts = stroke.points
                if (pts.isEmpty()) continue
                if (pts.size == 1) {
                    drawCircle(
                        color = stroke.color,
                        radius = stroke.strokeWidthPx / 2f,
                        center = pts.first(),
                    )
                    continue
                }
                val path = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val cur = pts[i]
                        quadraticTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
                    }
                    lineTo(pts.last().x, pts.last().y)
                }
                drawPath(
                    path = path,
                    color = stroke.color,
                    style = Stroke(
                        width = stroke.strokeWidthPx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }

        // Bottom floating Markup tool palette
        GlassSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .height(88.dp)
                .fillMaxWidth(),
            style = GlassSurfaceStyle.Navigation,
            shape = ContinuousRoundedRectangle(44.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(Capsule())
                        .background(if (colors.isDark) Color(0x4DEBEBF5) else Color(0x333C3C43)),
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    DrawingToolStylus("pen", defaultInk, selectedTool == 0) { selectedTool = 0 }
                    DrawingToolStylus("marker", defaultInk, selectedTool == 1) { selectedTool = 1 }
                    DrawingToolStylus("highlighter", NotesPalette.YellowBright, selectedTool == 2) { selectedTool = 2 }
                    DrawingToolStylus("eraser", Color(0xFFF29D98), selectedTool == 3) { selectedTool = 3 }
                    DrawingToolStylus("lasso", Color(0xFF8E8E93), selectedTool == 4) { selectedTool = 4 }

                    // Color wheel button
                    Box(
                        modifier = Modifier
                            .padding(bottom = 22.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .border(
                                width = 3.dp,
                                brush = Brush.sweepGradient(
                                    listOf(
                                        Color.Red,
                                        Color.Yellow,
                                        Color.Green,
                                        Color.Cyan,
                                        Color.Blue,
                                        Color.Magenta,
                                        Color.Red,
                                    ),
                                ),
                                shape = CircleShape,
                            )
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(selectedColor)
                            .clickable {
                                selectedColor = when (selectedColor) {
                                    defaultInk -> NotesPalette.HighlightBlue
                                    NotesPalette.HighlightBlue -> NotesPalette.HighlightPink
                                    NotesPalette.HighlightPink -> NotesPalette.HighlightPurple
                                    else -> defaultInk
                                }
                            },
                    )
                    // Confirm / save drawing button
                    Box(
                        modifier = Modifier
                            .padding(bottom = 22.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) Color(0x28EBEBF5) else Color(0x183C3C43))
                            .clickable(onClick = onDone),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("checkmark", stringResource(R.string.editor_done_drawing), tint = colors.content, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawingToolStylus(
    kind: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val lift = if (selected) 70.dp else 56.dp
    Column(
        modifier = Modifier
            .width(28.dp)
            .height(lift)
            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        when (kind) {
            "pen" -> {
                Box(Modifier.width(4.dp).height(10.dp).background(accent))
                Box(Modifier.width(16.dp).height(26.dp).background(Color(0xFFF2F2F7)))
                Box(Modifier.width(22.dp).height(6.dp).background(accent))
                Box(Modifier.width(22.dp).height(20.dp).background(Color(0xFFE5E5EA)))
            }
            "marker" -> {
                Box(Modifier.width(6.dp).height(8.dp).background(accent))
                Box(Modifier.width(14.dp).height(12.dp).background(Color(0xFFE5E5EA)))
                Box(Modifier.width(22.dp).height(34.dp).background(Color(0xFFF2F2F7)))
            }
            "highlighter" -> {
                Box(Modifier.width(12.dp).height(12.dp).background(accent))
                Box(Modifier.width(24.dp).height(32.dp).background(Color(0xFFF7F7FA)))
                Box(Modifier.width(24.dp).height(16.dp).background(accent.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                    Text("80", fontSize = 8.sp, color = Color(0xFF3A3A3C))
                }
            }
            "eraser" -> {
                Box(Modifier.width(22.dp).height(18.dp).clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)).background(accent))
                Box(Modifier.width(22.dp).height(34.dp).background(Color(0xFFF2F2F7)))
            }
            else -> {
                Box(Modifier.width(12.dp).height(18.dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(accent))
                Box(Modifier.width(22.dp).height(32.dp).background(Color(0xFFE5E5EA)))
            }
        }
    }
}

/**
 * 09-添加链接弹窗 matching references/05-编辑工具栏与格式/09-添加链接弹窗.png.
 */
@Composable
fun NoteAddLinkSheet(
    onDismiss: () -> Unit,
    onConfirm: (urlOrTitle: String, displayName: String) -> Unit,
    skipEnterAnimation: Boolean = false,
) {
    val colors = GlasmioTheme.colors
    var urlOrTitle by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }

    NotesAnimatedSheet(
        heightFraction = 0.95f,
        onDismiss = onDismiss,
        skipEnterAnimation = skipEnterAnimation,
    ) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NotesCircularGlassButton(onClick = dismiss, size = 44.dp) {
                    SfIcon("xmark", stringResource(R.string.action_close), tint = colors.content, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = stringResource(R.string.editor_add_link),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                NotesYellowCheckButton(
                    onClick = { onConfirm(urlOrTitle, displayName) },
                    enabled = urlOrTitle.isNotBlank(),
                    size = 44.dp,
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = stringResource(R.string.editor_link_to),
                fontSize = 15.sp,
                color = colors.secondaryContent,
                modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(ContinuousRoundedRectangle(24.dp))
                    .background(colors.elevatedBackground)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (urlOrTitle.isEmpty()) {
                        Text(
                            text = stringResource(R.string.editor_link_placeholder),
                            fontSize = 17.sp,
                            color = colors.tertiaryContent,
                        )
                    }
                    BasicTextField(
                        value = urlOrTitle,
                        onValueChange = { urlOrTitle = it },
                        textStyle = TextStyle(fontSize = 17.sp, color = colors.content),
                        cursorBrush = SolidColor(NotesPalette.Yellow),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, NotesPalette.Yellow, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("plus", stringResource(R.string.editor_choose_note), tint = NotesPalette.Yellow, modifier = Modifier.size(15.dp))
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(Capsule())
                    .background(colors.elevatedBackground)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.editor_link_to_section), fontSize = 17.sp, color = colors.content, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.action_none), fontSize = 17.sp, color = colors.secondaryContent)
                Spacer(Modifier.width(4.dp))
                SfIcon("chevron.right", null, tint = colors.tertiaryContent, modifier = Modifier.size(15.dp))
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = stringResource(R.string.editor_link_name),
                fontSize = 15.sp,
                color = colors.secondaryContent,
                modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(Capsule())
                    .background(colors.elevatedBackground)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (displayName.isEmpty()) {
                    Text(stringResource(R.string.editor_optional), fontSize = 17.sp, color = colors.tertiaryContent)
                }
                BasicTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 17.sp, color = colors.content),
                    cursorBrush = SolidColor(NotesPalette.Yellow),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Legacy helper retained only for compatibility; all active menus now use GlasmioCascadingMenu.
 */
@Composable
fun NotesGlassPopupCard(
    modifier: Modifier = Modifier,
    widthDp: Int = 220,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    GlassSurface(
        modifier = modifier.width(widthDp.dp),
        style = GlassSurfaceStyle.Navigation,
        shape = ContinuousRoundedRectangle(26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            content = content,
        )
    }
}
