package com.todo.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ReminderCalendarIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 1.65f * u
        // Outer rounded box
        drawRoundRect(
            color = tint,
            topLeft = Offset(3f * u, 4.5f * u),
            size = Size(18f * u, 16f * u),
            cornerRadius = CornerRadius(3.2f * u, 3.2f * u),
            style = Stroke(width = stroke, join = StrokeJoin.Round),
        )
        // Header divider line
        drawLine(
            color = tint,
            start = Offset(3f * u, 9.2f * u),
            end = Offset(21f * u, 9.2f * u),
            strokeWidth = stroke * 0.9f,
        )
        // Top rings
        drawLine(tint, Offset(7.8f * u, 2.8f * u), Offset(7.8f * u, 5.8f * u), stroke, StrokeCap.Round)
        drawLine(tint, Offset(16.2f * u, 2.8f * u), Offset(16.2f * u, 5.8f * u), stroke, StrokeCap.Round)
        // Calendar grid dots
        val dotR = 0.85f * u
        val xs = listOf(7.2f, 10.4f, 13.6f, 16.8f)
        val ys = listOf(12.6f, 15.6f, 18.2f)
        for (row in ys.indices) {
            for (col in xs.indices) {
                if (row == 2 && col == 3) continue
                drawCircle(tint, radius = dotR, center = Offset(xs[col] * u, ys[row] * u))
            }
        }
    }
}

@Composable
internal fun ReminderClockIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 1.65f * u
        val c = Offset(12f * u, 12f * u)
        drawCircle(color = tint, radius = 8.8f * u, center = c, style = Stroke(width = stroke))
        // Hands (12 and ~4 o'clock)
        drawLine(tint, c, Offset(12f * u, 6.8f * u), stroke, StrokeCap.Round)
        drawLine(tint, c, Offset(15.6f * u, 14.2f * u), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun ReminderUrgentAlarmIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 1.5f * u
        val c = Offset(12f * u, 12.8f * u)
        // Clock circle
        drawCircle(tint, radius = 6.2f * u, center = c, style = Stroke(width = stroke))
        // Hands
        drawLine(tint, c, Offset(12f * u, 9.2f * u), stroke * 0.9f, StrokeCap.Round)
        drawLine(tint, c, Offset(14.3f * u, 14.3f * u), stroke * 0.9f, StrokeCap.Round)
        // Top bells
        drawArc(
            color = tint,
            startAngle = 200f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(5.2f * u, 4.0f * u),
            size = Size(5.0f * u, 5.0f * u),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = tint,
            startAngle = 270f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(13.8f * u, 4.0f * u),
            size = Size(5.0f * u, 5.0f * u),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        // Feet
        drawLine(tint, Offset(7.4f * u, 17.8f * u), Offset(6.2f * u, 19.6f * u), stroke, StrokeCap.Round)
        drawLine(tint, Offset(16.6f * u, 17.8f * u), Offset(17.8f * u, 19.6f * u), stroke, StrokeCap.Round)
        // Vibration waves left
        drawArc(
            color = tint,
            startAngle = 142f,
            sweepAngle = 76f,
            useCenter = false,
            topLeft = Offset(2.6f * u, 8.3f * u),
            size = Size(6.0f * u, 9.0f * u),
            style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round),
        )
        drawArc(
            color = tint,
            startAngle = 148f,
            sweepAngle = 64f,
            useCenter = false,
            topLeft = Offset(0.6f * u, 7.1f * u),
            size = Size(6.8f * u, 11.4f * u),
            style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round),
        )
        // Vibration waves right
        drawArc(
            color = tint,
            startAngle = -38f,
            sweepAngle = 76f,
            useCenter = false,
            topLeft = Offset(15.4f * u, 8.3f * u),
            size = Size(6.0f * u, 9.0f * u),
            style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round),
        )
        drawArc(
            color = tint,
            startAngle = -32f,
            sweepAngle = 64f,
            useCenter = false,
            topLeft = Offset(16.6f * u, 7.1f * u),
            size = Size(6.8f * u, 11.4f * u),
            style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun ReminderGlobeIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 1.5f * u
        val c = Offset(12f * u, 12f * u)
        val r = 8.8f * u
        drawCircle(tint, radius = r, center = c, style = Stroke(width = stroke))
        drawOval(
            color = tint,
            topLeft = Offset(c.x - 4.2f * u, c.y - r),
            size = Size(8.4f * u, r * 2f),
            style = Stroke(width = stroke * 0.9f),
        )
        drawLine(tint, Offset(c.x - r, c.y), Offset(c.x + r, c.y), stroke * 0.85f)
        drawLine(tint, Offset(c.x - r * 0.86f, c.y - 4.4f * u), Offset(c.x + r * 0.86f, c.y - 4.4f * u), stroke * 0.85f)
        drawLine(tint, Offset(c.x - r * 0.86f, c.y + 4.4f * u), Offset(c.x + r * 0.86f, c.y + 4.4f * u), stroke * 0.85f)
    }
}

@Composable
internal fun ReminderRepeatIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Top arrow left-to-right
        val topPath = Path().apply {
            moveTo(4.2f * u, 11.2f * u)
            lineTo(4.2f * u, 9.0f * u)
            quadraticTo(4.2f * u, 6.4f * u, 6.8f * u, 6.4f * u)
            lineTo(18.6f * u, 6.4f * u)
        }
        drawPath(topPath, tint, style = stroke)
        val topHead = Path().apply {
            moveTo(15.8f * u, 3.8f * u)
            lineTo(19.0f * u, 6.4f * u)
            lineTo(15.8f * u, 9.0f * u)
        }
        drawPath(topHead, tint, style = stroke)

        // Bottom arrow right-to-left
        val bottomPath = Path().apply {
            moveTo(19.8f * u, 12.8f * u)
            lineTo(19.8f * u, 15.0f * u)
            quadraticTo(19.8f * u, 17.6f * u, 17.2f * u, 17.6f * u)
            lineTo(5.4f * u, 17.6f * u)
        }
        drawPath(bottomPath, tint, style = stroke)
        val bottomHead = Path().apply {
            moveTo(8.2f * u, 15.0f * u)
            lineTo(5.0f * u, 17.6f * u)
            lineTo(8.2f * u, 20.2f * u)
        }
        drawPath(bottomHead, tint, style = stroke)
    }
}

@Composable
internal fun ReminderEndRepeatIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Top arrow (shorter so badge fits at top-right)
        val topPath = Path().apply {
            moveTo(4.0f * u, 11.4f * u)
            lineTo(4.0f * u, 9.2f * u)
            quadraticTo(4.0f * u, 6.8f * u, 6.4f * u, 6.8f * u)
            lineTo(12.2f * u, 6.8f * u)
        }
        drawPath(topPath, tint, style = stroke)
        // Bottom arrow
        val bottomPath = Path().apply {
            moveTo(19.6f * u, 13.0f * u)
            lineTo(19.6f * u, 15.2f * u)
            quadraticTo(19.6f * u, 17.8f * u, 17.0f * u, 17.8f * u)
            lineTo(5.2f * u, 17.8f * u)
        }
        drawPath(bottomPath, tint, style = stroke)
        val bottomHead = Path().apply {
            moveTo(8.0f * u, 15.2f * u)
            lineTo(4.8f * u, 17.8f * u)
            lineTo(8.0f * u, 20.4f * u)
        }
        drawPath(bottomHead, tint, style = stroke)

        // Small x-circle badge at top right
        val bc = Offset(17.5f * u, 6.6f * u)
        drawCircle(tint, radius = 3.4f * u, center = bc, style = Stroke(width = 1.4f * u))
        val d = 1.35f * u
        drawLine(tint, Offset(bc.x - d, bc.y - d), Offset(bc.x + d, bc.y + d), 1.3f * u, StrokeCap.Round)
        drawLine(tint, Offset(bc.x + d, bc.y - d), Offset(bc.x - d, bc.y + d), 1.3f * u, StrokeCap.Round)
    }
}

@Composable
internal fun ReminderInfoCircleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 1.65f * u
        val c = Offset(12f * u, 12f * u)
        drawCircle(tint, radius = 8.8f * u, center = c, style = Stroke(width = stroke))
        drawCircle(tint, radius = 1.05f * u, center = Offset(12f * u, 7.9f * u))
        drawLine(tint, Offset(12f * u, 10.9f * u), Offset(12f * u, 16.6f * u), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun ReminderUpDownChevronIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 16f
        val stroke = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val up = Path().apply {
            moveTo(4.2f * u, 6.2f * u)
            lineTo(8.0f * u, 2.4f * u)
            lineTo(11.8f * u, 6.2f * u)
        }
        drawPath(up, tint, style = stroke)
        val down = Path().apply {
            moveTo(4.2f * u, 9.8f * u)
            lineTo(8.0f * u, 13.6f * u)
            lineTo(11.8f * u, 9.8f * u)
        }
        drawPath(down, tint, style = stroke)
    }
}

@Composable
internal fun ReminderChevronIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    pointingLeft: Boolean? = null,
) {
    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val left = pointingLeft ?: isRtl
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 16f
        val stroke = Stroke(width = 1.85f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            if (left) {
                moveTo(10.2f * u, 3.0f * u)
                lineTo(5.2f * u, 8.0f * u)
                lineTo(10.2f * u, 13.0f * u)
            } else {
                moveTo(5.8f * u, 3.0f * u)
                lineTo(10.8f * u, 8.0f * u)
                lineTo(5.8f * u, 13.0f * u)
            }
        }
        drawPath(path, tint, style = stroke)
    }
}

@Composable
internal fun ReminderXmarkIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 20f
        val stroke = 1.9f * u
        drawLine(tint, Offset(4.5f * u, 4.5f * u), Offset(15.5f * u, 15.5f * u), stroke, StrokeCap.Round)
        drawLine(tint, Offset(15.5f * u, 4.5f * u), Offset(4.5f * u, 15.5f * u), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun ReminderCheckmarkIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 20f
        val stroke = Stroke(width = 2.0f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(3.6f * u, 10.6f * u)
            lineTo(8.0f * u, 15.0f * u)
            lineTo(16.4f * u, 5.4f * u)
        }
        drawPath(path, tint, style = stroke)
    }
}

@Composable
internal fun ReminderBellIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.65f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bell = Path().apply {
            moveTo(6.2f * u, 15.6f * u)
            lineTo(6.8f * u, 10.6f * u)
            cubicTo(6.8f * u, 7.2f * u, 9.0f * u, 5.2f * u, 12.0f * u, 5.2f * u)
            cubicTo(15.0f * u, 5.2f * u, 17.2f * u, 7.2f * u, 17.2f * u, 10.6f * u)
            lineTo(17.8f * u, 15.6f * u)
            quadraticTo(18.6f * u, 17.0f * u, 19.4f * u, 17.4f * u)
            lineTo(4.6f * u, 17.4f * u)
            quadraticTo(5.4f * u, 17.0f * u, 6.2f * u, 15.6f * u)
            close()
        }
        drawPath(bell, tint, style = stroke)
        drawLine(tint, Offset(12f * u, 3.2f * u), Offset(12f * u, 5.1f * u), 1.65f * u, StrokeCap.Round)
        drawArc(
            color = tint,
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(9.7f * u, 16.3f * u),
            size = Size(4.6f * u, 4.0f * u),
            style = stroke,
        )
    }
}

@Composable
internal fun ReminderSectionIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 1.65f * u
        // Top header pill
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.5f * u, 5.2f * u),
            size = Size(17.0f * u, 4.2f * u),
            cornerRadius = CornerRadius(1.8f * u, 1.8f * u),
            style = Stroke(width = stroke),
        )
        // Two bullets + lines underneath
        drawCircle(tint, radius = 1.15f * u, center = Offset(5.2f * u, 13.4f * u))
        drawLine(tint, Offset(9.0f * u, 13.4f * u), Offset(20.2f * u, 13.4f * u), stroke, StrokeCap.Round)
        drawCircle(tint, radius = 1.15f * u, center = Offset(5.2f * u, 18.0f * u))
        drawLine(tint, Offset(9.0f * u, 18.0f * u), Offset(20.2f * u, 18.0f * u), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun ReminderHashTagIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 1.75f * u
        drawLine(tint, Offset(4.4f * u, 9.2f * u), Offset(20.2f * u, 9.2f * u), stroke, StrokeCap.Round)
        drawLine(tint, Offset(3.8f * u, 14.8f * u), Offset(19.6f * u, 14.8f * u), stroke, StrokeCap.Round)
        drawLine(tint, Offset(9.8f * u, 4.2f * u), Offset(7.6f * u, 19.8f * u), stroke, StrokeCap.Round)
        drawLine(tint, Offset(16.4f * u, 4.2f * u), Offset(14.2f * u, 19.8f * u), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun ReminderSubtasksIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 1.65f * u
        drawCircle(tint, radius = 2.6f * u, center = Offset(6.6f * u, 7.6f * u), style = Stroke(stroke))
        drawLine(tint, Offset(11.8f * u, 7.6f * u), Offset(20.2f * u, 7.6f * u), stroke, StrokeCap.Round)
        drawCircle(tint, radius = 2.6f * u, center = Offset(6.6f * u, 16.4f * u), style = Stroke(stroke))
        drawLine(tint, Offset(11.8f * u, 16.4f * u), Offset(20.2f * u, 16.4f * u), stroke, StrokeCap.Round)
    }
}

/** Rounded five-point star on the 24pt grid (the app's "Starred" mark; replaces the old flag). */
internal fun starPath(u: Float, inset: Float = 0f): Path {
    val pts = floatArrayOf(
        12f, 4.4f, 14.59f, 9.24f, 20.18f, 10.14f, 16.18f, 14.16f, 17.05f, 19.76f,
        12f, 17.2f, 6.95f, 19.76f, 7.82f, 14.16f, 3.82f, 10.14f, 9.41f, 9.24f,
    )
    val k = 1f - inset
    return Path().apply {
        for (i in 0 until 10) {
            val x = (12f + (pts[i * 2] - 12f) * k) * u
            val y = (12.8f + (pts[i * 2 + 1] - 12.8f) * k) * u
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

internal fun flagBodyPath(u: Float): Path = Path().apply {
    // Classic Apple Reminders waving flag anchored on the pole at x = 5.4u.
    moveTo(5.4f * u, 4.6f * u)
    cubicTo(9.2f * u, 2.8f * u, 13.6f * u, 6.2f * u, 18.8f * u, 4.6f * u)
    lineTo(18.8f * u, 13.4f * u)
    cubicTo(13.6f * u, 15.0f * u, 9.2f * u, 11.6f * u, 5.4f * u, 13.4f * u)
    close()
}

@Composable
internal fun ReminderFlagOutlineIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        drawPath(flagBodyPath(u), tint, style = Stroke(width = 1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(
            color = tint,
            start = Offset(5.4f * u, 4.4f * u),
            end = Offset(5.4f * u, 20.4f * u),
            strokeWidth = 1.8f * u,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun ReminderFlagFillIcon(
    tint: Color = Color(0xFFFF9500),
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val flag = flagBodyPath(u)
        drawPath(flag, tint, style = Fill)
        drawPath(flag, tint, style = Stroke(width = 1.4f * u, join = StrokeJoin.Round))
        drawLine(
            color = tint,
            start = Offset(5.4f * u, 4.4f * u),
            end = Offset(5.4f * u, 20.4f * u),
            strokeWidth = 2.0f * u,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun ReminderUnflagIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(
        modifier
            .size(size)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        val u = this.size.minDimension / 24f
        val flag = flagBodyPath(u)
        drawPath(flag, tint, style = Fill)
        drawPath(flag, tint, style = Stroke(width = 1.4f * u, join = StrokeJoin.Round))
        drawLine(
            color = tint,
            start = Offset(5.4f * u, 4.4f * u),
            end = Offset(5.4f * u, 20.4f * u),
            strokeWidth = 2.0f * u,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.Transparent,
            start = Offset(3.8f * u, 3.8f * u),
            end = Offset(20.2f * u, 20.2f * u),
            strokeWidth = 3.5f * u,
            cap = StrokeCap.Round,
            blendMode = BlendMode.Clear,
        )
        drawLine(
            color = tint,
            start = Offset(4.0f * u, 4.0f * u),
            end = Offset(20.0f * u, 20.0f * u),
            strokeWidth = 1.9f * u,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun ReminderPriorityBangIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        drawLine(tint, Offset(12f * u, 4.6f * u), Offset(12f * u, 14.4f * u), 2.1f * u, StrokeCap.Round)
        drawCircle(tint, radius = 1.3f * u, center = Offset(12f * u, 18.6f * u))
    }
}

@Composable
internal fun ReminderLocationArrowIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    filled: Boolean = false,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val arrow = Path().apply {
            moveTo(19.6f * u, 4.4f * u)
            lineTo(3.6f * u, 11.2f * u)
            lineTo(11.4f * u, 12.6f * u)
            lineTo(12.8f * u, 20.4f * u)
            close()
        }
        if (filled) {
            drawPath(arrow, tint, style = Fill)
        } else {
            drawPath(arrow, tint, style = Stroke(width = 1.65f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun ReminderPinStandIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 1.65f * u
        drawCircle(tint, radius = 4.2f * u, center = Offset(12f * u, 7.6f * u), style = Stroke(stroke))
        drawLine(tint, Offset(12f * u, 11.8f * u), Offset(12f * u, 19.2f * u), stroke, StrokeCap.Round)
        drawOval(
            color = tint,
            topLeft = Offset(7.2f * u, 17.8f * u),
            size = Size(9.6f * u, 3.2f * u),
            style = Stroke(stroke * 0.9f),
        )
    }
}

@Composable
internal fun ReminderHomeIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val roof = Path().apply {
            moveTo(12f * u, 3.6f * u)
            lineTo(3.2f * u, 11.0f * u)
            lineTo(5.6f * u, 11.0f * u)
            lineTo(5.6f * u, 19.8f * u)
            lineTo(10.0f * u, 19.8f * u)
            lineTo(10.0f * u, 14.2f * u)
            lineTo(14.0f * u, 14.2f * u)
            lineTo(14.0f * u, 19.8f * u)
            lineTo(18.4f * u, 19.8f * u)
            lineTo(18.4f * u, 11.0f * u)
            lineTo(20.8f * u, 11.0f * u)
            close()
        }
        drawPath(roof, tint, style = Fill)
    }
}

@Composable
internal fun ReminderCarIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        // Windshield & roof silhouette
        val cabin = Path().apply {
            moveTo(5.8f * u, 10.6f * u)
            lineTo(7.6f * u, 6.0f * u)
            quadraticTo(8.1f * u, 5.0f * u, 9.4f * u, 5.0f * u)
            lineTo(14.6f * u, 5.0f * u)
            quadraticTo(15.9f * u, 5.0f * u, 16.4f * u, 6.0f * u)
            lineTo(18.2f * u, 10.6f * u)
            close()
        }
        drawPath(cabin, tint, style = Stroke(width = 1.9f * u, join = StrokeJoin.Round))
        // Body bumper
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.8f * u, 10.6f * u),
            size = Size(16.4f * u, 6.0f * u),
            cornerRadius = CornerRadius(2.2f * u, 2.2f * u),
        )
        // Wheels
        drawRoundRect(tint, Offset(5.0f * u, 16.2f * u), Size(3.0f * u, 3.0f * u), CornerRadius(1.0f * u))
        drawRoundRect(tint, Offset(16.0f * u, 16.2f * u), Size(3.0f * u, 3.0f * u), CornerRadius(1.0f * u))
        // Headlight cutouts
        val headlightColor = Color.Black.copy(alpha = 0.25f)
        drawCircle(headlightColor, 1.3f * u, Offset(6.8f * u, 13.6f * u))
        drawCircle(headlightColor, 1.3f * u, Offset(17.2f * u, 13.6f * u))
    }
}

@Composable
internal fun ReminderEllipsisIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val r = 1.9f * u
        drawCircle(tint, r, Offset(6.2f * u, 12f * u))
        drawCircle(tint, r, Offset(12.0f * u, 12f * u))
        drawCircle(tint, r, Offset(17.8f * u, 12f * u))
    }
}

@Composable
internal fun ReminderMessageBubbleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.65f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bubble = Path().apply {
            moveTo(4.0f * u, 11.4f * u)
            cubicTo(4.0f * u, 6.8f * u, 7.6f * u, 4.4f * u, 12.0f * u, 4.4f * u)
            cubicTo(16.4f * u, 4.4f * u, 20.0f * u, 6.8f * u, 20.0f * u, 11.4f * u)
            cubicTo(20.0f * u, 15.8f * u, 16.4f * u, 18.2f * u, 12.0f * u, 18.2f * u)
            lineTo(8.6f * u, 18.2f * u)
            lineTo(5.0f * u, 20.2f * u)
            lineTo(6.0f * u, 16.6f * u)
            cubicTo(4.7f * u, 15.2f * u, 4.0f * u, 13.5f * u, 4.0f * u, 11.4f * u)
            close()
        }
        drawPath(bubble, tint, style = stroke)
    }
}

@Composable
internal fun ReminderPersonCircleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val c = Offset(12f * u, 12f * u)
        drawCircle(tint, radius = 8.8f * u, center = c, style = stroke)
        drawCircle(tint, radius = 2.6f * u, center = Offset(12f * u, 9.6f * u), style = stroke)
        drawArc(
            color = tint,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(7.2f * u, 14.0f * u),
            size = Size(9.6f * u, 6.4f * u),
            style = stroke,
        )
    }
}

@Composable
internal fun ReminderPhotoIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.4f * u, 4.8f * u),
            size = Size(17.2f * u, 14.4f * u),
            cornerRadius = CornerRadius(2.8f * u, 2.8f * u),
            style = stroke,
        )
        drawCircle(tint, radius = 1.3f * u, center = Offset(8.4f * u, 9.4f * u))
        val hills = Path().apply {
            moveTo(4.0f * u, 17.6f * u)
            lineTo(9.2f * u, 12.6f * u)
            lineTo(12.8f * u, 15.8f * u)
            lineTo(15.8f * u, 11.4f * u)
            lineTo(20.0f * u, 17.6f * u)
        }
        drawPath(hills, tint, style = stroke)
    }
}

/** Multi-color favicon circle for Google or clean initial badge for other URL hosts. */
@Composable
internal fun ReminderFaviconBadge(
    hostLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    val measurer = rememberTextMeasurer()
    val lower = hostLabel.lowercase()
    val isGoogle = lower.contains("google.")
    val letter = hostLabel.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "W"
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension / 2f
        if (isGoogle) {
            drawCircle(Color.White, radius = r, center = c)
            val u = this.size.minDimension / 24f
            val arcRect = Rect(center = c, radius = 7.4f * u)
            val arcStroke = Stroke(width = 3.2f * u, cap = StrokeCap.Butt)
            drawArc(Color(0xFFEA4335), -145f, 100f, false, arcRect.topLeft, arcRect.size, style = arcStroke)
            drawArc(Color(0xFFFBBC05), 145f, 70f, false, arcRect.topLeft, arcRect.size, style = arcStroke)
            drawArc(Color(0xFF34A853), 45f, 100f, false, arcRect.topLeft, arcRect.size, style = arcStroke)
            drawArc(Color(0xFF4285F4), -5f, 52f, false, arcRect.topLeft, arcRect.size, style = arcStroke)
            drawLine(
                Color(0xFF4285F4),
                Offset(c.x - 0.3f * u, c.y + 0.5f * u),
                Offset(c.x + 8.6f * u, c.y + 0.5f * u),
                strokeWidth = 3.0f * u,
            )
        } else {
            drawCircle(Color(0xFF0A84FF), radius = r, center = c)
            val result = measurer.measure(
                text = letter,
                style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            )
            drawText(
                textLayoutResult = result,
                topLeft = Offset(
                    c.x - result.size.width / 2f,
                    c.y - result.size.height / 2f,
                ),
            )
        }
    }
}

@Composable
internal fun ReminderIndentIcon(
    tint: Color,
    outdent: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = 2.0f * u
        val barX = if (outdent) 5.2f * u else 18.8f * u
        drawLine(tint, Offset(barX, 6.2f * u), Offset(barX, 17.8f * u), stroke, StrokeCap.Round)
        val shaftStart = if (outdent) 18.8f * u else 5.2f * u
        val tipX = if (outdent) 8.4f * u else 15.6f * u
        drawLine(tint, Offset(shaftStart, 12.0f * u), Offset(tipX, 12.0f * u), stroke, StrokeCap.Round)
        val arrowDir = if (outdent) 1f else -1f
        val arrowPath = Path().apply {
            moveTo(tipX + arrowDir * 3.8f * u, 8.2f * u)
            lineTo(tipX, 12.0f * u)
            lineTo(tipX + arrowDir * 3.8f * u, 15.8f * u)
        }
        drawPath(arrowPath, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
