package com.todo.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.AddToPhotos
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** The same stacked-list symbol is used for a group and for the add-group action. */
@Composable
internal fun GroupStackIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    addBadge: Boolean = false,
) {
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val w = size.width
        val h = size.height
        val stroke = 1.7.dp.toPx()
        val cap = StrokeCap.Round

        drawLine(tint, Offset(w * .31f, h * .11f), Offset(w * .68f, h * .11f), stroke, cap)
        drawLine(tint, Offset(w * .24f, h * .23f), Offset(w * .75f, h * .23f), stroke, cap)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * .14f, h * .36f),
            size = Size(w * .72f, h * .52f),
            cornerRadius = CornerRadius(w * .09f),
            style = Stroke(stroke),
        )

        if (addBadge) {
            val center = Offset(w * .19f, h * .78f)
            val radius = w * .17f
            // Clear only this icon's pixels, so the glass button remains visible inside the badge.
            drawCircle(Color.Transparent, radius + stroke * .85f, center,
                blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
            drawCircle(tint, radius, center, style = Stroke(stroke))
            val half = radius * .48f
            drawLine(tint, Offset(center.x - half, center.y), Offset(center.x + half, center.y),
                stroke * .85f, cap)
            drawLine(tint, Offset(center.x, center.y - half), Offset(center.x, center.y + half),
                stroke * .85f, cap)
        }
    }
}

/** An outlined blue information mark, independent of the current app accent. */
@Composable
internal fun BlueInfoIcon(modifier: Modifier = Modifier, blue: Color = Color(0xFF0A84FF)) {
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val stroke = 1.8.dp.toPx()
        drawCircle(blue, radius = size.minDimension / 2f - stroke / 2f,
            center = center, style = Stroke(stroke))
        drawCircle(blue, radius = stroke * .57f,
            center = Offset(center.x, size.height * .32f))
        drawLine(blue, Offset(center.x, size.height * .46f),
            Offset(center.x, size.height * .70f), stroke, StrokeCap.Round)
        drawLine(blue, Offset(center.x - stroke * 1.15f, size.height * .71f),
            Offset(center.x + stroke * 1.15f, size.height * .71f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun MenuVectorIcon(vector: ImageVector, tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Icon(vector, contentDescription = null, tint = tint, modifier = modifier)
}

@Composable internal fun MenuSettingsIcon(tint: Color) = MenuVectorIcon(Icons.Outlined.Settings, tint)
@Composable internal fun MenuTrashIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) = MenuVectorIcon(Icons.Outlined.Delete, tint, modifier)
@Composable internal fun MenuCheckCircleIcon(tint: Color) = MenuVectorIcon(Icons.Outlined.CheckCircleOutline, tint)
@Composable internal fun MenuEyeIcon(tint: Color) = MenuVectorIcon(Icons.Outlined.Visibility, tint)
@Composable internal fun MenuPrintIcon(tint: Color) = MenuVectorIcon(Icons.Outlined.Print, tint)
@Composable internal fun MenuChevronIcon(tint: Color) = MenuVectorIcon(Icons.AutoMirrored.Outlined.NavigateNext, tint)
@Composable internal fun MenuListIcon(tint: Color) = MenuVectorIcon(Icons.AutoMirrored.Outlined.FormatListBulleted, tint)
@Composable internal fun MenuTemplateIcon(tint: Color) = MenuVectorIcon(Icons.Outlined.AddToPhotos, tint)
@Composable internal fun MenuSortIcon(tint: Color) = MenuVectorIcon(Icons.AutoMirrored.Outlined.Sort, tint)
@Composable internal fun MenuPencilIcon(tint: Color) = MenuVectorIcon(Icons.Outlined.Edit, tint)

/** No clean outlined Material counterpart, so keep an SF-like circled i. */
@Composable
internal fun MenuInfoIcon(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * .40f
        drawCircle(tint, r, c, style = stroke)
        drawCircle(tint, stroke.width * .70f, Offset(c.x, c.y - r * .46f))
        drawLine(tint, Offset(c.x, c.y - r * .16f), Offset(c.x, c.y + r * .50f), stroke.width, stroke.cap)
    }
}

/** Rounded outline with filled rounded columns, matching rectangle.split.3x1. */
@Composable
internal fun MenuColumnsIcon(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val left = size.width * .08f
        val top = size.height * .23f
        val w = size.width * .84f
        val h = size.height * .54f
        drawRoundRect(tint, Offset(left, top), Size(w, h),
            CornerRadius(2.dp.toPx()), style = stroke)

        val inset = w * .12f
        val gap = w * .07f
        val barW = (w - inset * 2f - gap * 2f) / 3f
        val barTop = top + h * .18f
        val barH = h * .64f
        for (i in 0 until 3) {
            drawRoundRect(
                tint,
                topLeft = Offset(left + inset + i * (barW + gap), barTop),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW * .22f),
            )
        }
    }
}

/** Sidebar toggle icon matching iOS `sidebar.left`: rounded rect with left pane divider and 3 lines. */
@Composable
internal fun SidebarLeftIcon(
    tint: Color = if (io.github.neoruaa.glasmio.core.GlasmioTheme.colors.isDark) Color.White else Color.Black,
    modifier: Modifier = Modifier.size(22.dp),
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.65.dp.toPx()
        val cap = StrokeCap.Round
        val left = w * .08f
        val top = h * .16f
        val boxW = w * .84f
        val boxH = h * .68f
        drawRoundRect(
            color = tint,
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(w * .14f),
            style = Stroke(stroke),
        )
        val dividerX = left + boxW * .35f
        drawLine(tint, Offset(dividerX, top), Offset(dividerX, top + boxH), stroke)
        val lineStart = left + boxW * .11f
        val lineEnd = dividerX - boxW * .10f
        drawLine(tint, Offset(lineStart, top + boxH * .27f), Offset(lineEnd, top + boxH * .27f), stroke * .85f, cap)
        drawLine(tint, Offset(lineStart, top + boxH * .50f), Offset(lineEnd, top + boxH * .50f), stroke * .85f, cap)
        drawLine(tint, Offset(lineStart, top + boxH * .73f), Offset(lineEnd, top + boxH * .73f), stroke * .85f, cap)
    }
}
