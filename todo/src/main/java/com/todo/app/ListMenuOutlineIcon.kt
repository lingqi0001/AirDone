package com.todo.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.LocalGlassColors

internal enum class ListMenuIcon { Pin, Unpin, Info, Delete }

@Composable
internal fun ListMenuOutlineIcon(icon: ListMenuIcon) {
    val colors = LocalGlassColors.current
    val color = if (icon == ListMenuIcon.Delete) colors.destructive else colors.content
    Canvas(Modifier.size(20.dp)) {
        val unit = size.width / 24f
        val stroke = 1.8f * unit
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, Offset(x1 * unit, y1 * unit), Offset(x2 * unit, y2 * unit), stroke, cap = StrokeCap.Round)
        when (icon) {
            ListMenuIcon.Info -> {
                drawCircle(color, radius = 9f * unit, style = Stroke(stroke))
                drawCircle(color, radius = 1.05f * unit, center = Offset(12f * unit, 7.5f * unit))
                line(12f, 11f, 12f, 16.5f)
            }
            ListMenuIcon.Delete -> {
                line(4f, 6f, 20f, 6f); line(9f, 3.5f, 15f, 3.5f)
                val bin = Path().apply { moveTo(6f * unit, 6f * unit); lineTo(7f * unit, 20f * unit); quadraticTo(7.1f * unit, 21f * unit, 8.3f * unit, 21f * unit); lineTo(15.7f * unit, 21f * unit); quadraticTo(16.9f * unit, 21f * unit, 17f * unit, 20f * unit); lineTo(18f * unit, 6f * unit) }
                drawPath(bin, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                line(9.5f, 9f, 9.5f, 17.5f); line(12f, 9f, 12f, 17.5f); line(14.5f, 9f, 14.5f, 17.5f)
            }
            ListMenuIcon.Pin, ListMenuIcon.Unpin -> {
                val pin = Path().apply { moveTo(8f * unit, 3f * unit); lineTo(16f * unit, 3f * unit); lineTo(15f * unit, 5f * unit); lineTo(15f * unit, 10f * unit); lineTo(18f * unit, 13f * unit); lineTo(18f * unit, 15f * unit); lineTo(6f * unit, 15f * unit); lineTo(6f * unit, 13f * unit); lineTo(9f * unit, 10f * unit); lineTo(9f * unit, 5f * unit); close() }
                drawPath(pin, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                line(12f, 15f, 12f, 22f)
                if (icon == ListMenuIcon.Unpin) line(4f, 4f, 20f, 20f)
            }
        }
    }
}
