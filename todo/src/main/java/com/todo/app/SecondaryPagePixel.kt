package com.todo.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle

/**
 * Top-bar title alignment matching ITD `menusPixelPage(title:leadingOnPhone:)`.
 * On phones (`smallestScreenWidthDp < 600`) with a wide trailing button group, aligning the bitmap
 * title to the leading edge prevents it from shrinking to `"…"`.
 */
@Composable
internal fun secondaryPageTitleAlignment(leadingOnPhone: Boolean): Alignment =
    if (leadingOnPhone && LocalConfiguration.current.smallestScreenWidthDp < 600) {
        Alignment.CenterStart
    } else {
        Alignment.Center
    }

/**
 * Bitmap top-bar title matching ITD `MenusPixelPageModifier`.
 * When [leadingOnPhone] is true on phone (`smallestScreenWidthDp < 600`), the title renders at full
 * width instead of fitting/ellipsizing to `"…"` beside a wide trailing button group.
 */
@Composable
internal fun SecondaryPagePixelTitle(
    title: String,
    color: Color,
    modifier: Modifier = Modifier,
    leadingOnPhone: Boolean = false,
    rows: Int = 12,
    cell: Dp = 2.dp,
) {
    val useLeading = leadingOnPhone && LocalConfiguration.current.smallestScreenWidthDp < 600
    PixelChromeText(
        text = title,
        color = color,
        modifier = modifier.semantics { heading() },
        rows = rows,
        cell = cell,
        fit = !useLeading,
    )
}

/** Secondary pages and their sheets use the same headings as the main pixel pages. */
@Composable
internal fun SecondaryPageHeading(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 28.sp,
    textAlign: TextAlign = TextAlign.Start,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    if (LocalReminderPixel.current == null) {
        androidx.compose.material3.Text(text = text, modifier = modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, textAlign = textAlign)
    } else {
        Box(modifier, contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart) {
            PixelLabel(text, color, fontSize.value, maxLines = 3)
        }
    }
}

@Composable
internal fun SecondaryPageSectionTitle(title: String, modifier: Modifier = Modifier) {
    val pixel = LocalReminderPixel.current
    if (pixel == null) {
        GlasmioSectionTitle(title, modifier)
    } else {
        Box(
            modifier.fillMaxWidth().height(39.dp).padding(horizontal = 16.dp).padding(bottom = 9.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            PixelLabel(title, pixel.inkDim, 17f, fit = true)
        }
    }
}

/** Read-only template previews share the completion-box silhouette without adding a click action. */
@Composable
internal fun Modifier.templatePreviewCheck(): Modifier {
    val color = GlasmioTheme.colors.secondaryContent.copy(alpha = 0.5f)
    if (LocalReminderPixel.current == null) return border(1.5.dp, color, CircleShape)
    val u = cellPx(1.75.dp)
    return drawBehind { drawPixelCheckBox(color, color, 0f, u) }
}
