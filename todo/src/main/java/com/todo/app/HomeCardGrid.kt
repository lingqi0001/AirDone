package com.todo.app

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas

internal object HomeCardSizeStore {
    private const val PREFS = "todo_home_cards"

    /** Smart lists hidden from both the card grid and My Lists. */
    fun loadHidden(context: Context): List<String> =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("hidden", null)?.split(',')?.filter { it in BuiltInSmartGlyphIds } ?: emptyList()

    fun saveHidden(context: Context, ids: List<String>) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("hidden", ids.joinToString(",")).apply()
    }
}

internal val BuiltInSmartGlyphIds = setOf("today", "scheduled", "all", "flagged", "urgent", "completed")

/**
 * The app's own smart list glyphs (rounded solid, 24pt grid; drawings in ITD/design/icons/smartset.html).
 * Cut-outs are cleared, so whatever is behind the glyph shows through.
 */
@Composable
internal fun SmartListGlyph(id: String, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val u = size.minDimension / 24f
        val ox = (size.width - 24f * u) / 2f
        val oy = (size.height - 24f * u) / 2f
        fun p(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        when (id) {
            "today" -> {
                // Calendar page: two binder tabs, a row of tear-off holes, today's date cut out (design B0).
                val r = CornerRadius(1.3f * u)
                drawRoundRect(tint, p(7f, 2.4f), Size(2.6f * u, 5f * u), r)
                drawRoundRect(tint, p(14.4f, 2.4f), Size(2.6f * u, 5f * u), r)
                drawRoundRect(tint, p(3.4f, 4.8f), Size(17.2f * u, 17f * u), CornerRadius(3.2f * u))
                for (x in floatArrayOf(7.2f, 10.4f, 13.6f, 16.8f)) {
                    drawCircle(Color.Black, 0.95f * u, p(x, 10.1f), blendMode = BlendMode.Clear)
                }
                val day = java.time.LocalDate.now().dayOfMonth.toString()
                val origin = p(12f, 19.4f)
                drawContext.canvas.nativeCanvas.drawText(day, origin.x, origin.y, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = android.graphics.Paint.Align.CENTER
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 800, false)
                    textSize = (if (day.length > 1) 8.4f * 0.86f else 8.4f) * u
                    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
                })
            }
            "scheduled" -> {
                drawCircle(tint, 9.2f * u, p(12f, 12f))
                val hands = Path().apply {
                    moveTo(p(12f, 7.4f).x, p(12f, 7.4f).y)
                    lineTo(p(12f, 12f).x, p(12f, 12f).y)
                    lineTo(p(15.9f, 12f).x, p(15.9f, 12f).y)
                }
                drawPath(hands, Color.Black, style = Stroke(2.3f * u, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Clear)
            }
            "all" -> {
                drawRoundRect(tint, p(3.4f, 3.6f), Size(17.2f * u, 8.4f * u), CornerRadius(2.6f * u))
                drawRoundRect(tint, p(5.2f, 13.6f), Size(13.6f * u, 3.1f * u), CornerRadius(1.55f * u))
                drawRoundRect(tint, p(7.4f, 18.3f), Size(9.2f * u, 2.7f * u), CornerRadius(1.35f * u))
            }
            "flagged" -> {
                val flag = flagBodyPath(u).apply { translate(Offset(ox, oy)) }
                drawPath(flag, tint, style = Fill)
                drawPath(flag, tint, style = Stroke(1.6f * u, join = StrokeJoin.Round))
                drawLine(
                    color = tint,
                    start = p(5.4f, 4.4f),
                    end = p(5.4f, 20.4f),
                    strokeWidth = 2.2f * u,
                    cap = StrokeCap.Round,
                )
            }
            "urgent" -> {
                fun Path.c(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) =
                    cubicTo(p(x1, y1).x, p(x1, y1).y, p(x2, y2).x, p(x2, y2).y, p(x, y).x, p(x, y).y)
                val bell = Path().apply {
                    moveTo(p(12f, 3.6f).x, p(12f, 3.6f).y)
                    c(8.5f, 3.6f, 6.3f, 6.3f, 6.3f, 9.7f)
                    lineTo(p(6.3f, 13f).x, p(6.3f, 13f).y)
                    c(6.3f, 14.6f, 5.5f, 15.6f, 4.5f, 16.4f)
                    c(3.9f, 16.9f, 4.2f, 17.8f, 5.0f, 17.8f)
                    lineTo(p(19f, 17.8f).x, p(19f, 17.8f).y)
                    c(19.8f, 17.8f, 20.1f, 16.9f, 19.5f, 16.4f)
                    c(18.5f, 15.6f, 17.7f, 14.6f, 17.7f, 13f)
                    lineTo(p(17.7f, 9.7f).x, p(17.7f, 9.7f).y)
                    c(17.7f, 6.3f, 15.5f, 3.6f, 12f, 3.6f)
                    close()
                    moveTo(p(9.7f, 19.4f).x, p(9.7f, 19.4f).y)
                    c(10.0f, 20.5f, 10.9f, 21.3f, 12f, 21.3f)
                    c(13.1f, 21.3f, 14.0f, 20.5f, 14.3f, 19.4f)
                    close()
                }
                drawPath(bell, tint, style = Fill)
                drawCircle(tint, 1.2f * u, p(12f, 2.9f))
            }
            "completed" -> {
                drawCircle(tint, 9.2f * u, p(12f, 12f))
                val check = Path().apply {
                    moveTo(p(7.75f, 12.35f).x, p(7.75f, 12.35f).y)
                    lineTo(p(10.45f, 14.95f).x, p(10.45f, 14.95f).y)
                    lineTo(p(16.15f, 9.3f).x, p(16.15f, 9.3f).y)
                }
                drawPath(check, Color.Black, style = Stroke(2.3f * u, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Clear)
            }
        }
    }
}
