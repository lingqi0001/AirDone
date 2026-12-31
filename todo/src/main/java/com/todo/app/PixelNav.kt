package com.todo.app

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.setValue
import androidx.compose.ui.util.lerp

private val PlusGrid = arrayOf(
    "..##..",
    "..##..",
    "######",
    "######",
    "..##..",
    "..##..",
)

/** The square pixel "+" button that replaces the round glass one on a pixel skin. */
@Composable
internal fun PixelAddButton(color: Color, iconTint: Color, description: String, onAdd: () -> Unit, px: ReminderPixelColors) {
    CompositionLocalProvider(LocalPixelControlsPalette provides px) {
        PixelButton(
            onClick = onAdd,
            modifier = Modifier.size(48.dp, 50.dp),
            fill = color,
            hi = lerp(color, Color.White, 0.3f),
            shade = lerp(color, Color.Black, 0.25f),
            description = description,
        ) {
            PixelIcon(PlusGrid, iconTint, cell = 2.5.dp)
        }
    }
}

/** The pixel chrome colours mapped onto the shared menu skin, so every menu and submenu follows the pixel theme. */
internal fun ReminderPixelColors.toMenuStyle() = io.github.neoruaa.glasmio.ui.GlasmioPixelMenuStyle(
    panel = panel,
    panelHi = panelHi,
    panelShade = panelShade,
    outline = outline,
    shadow = shadow,
    ink = ink,
    inkDim = inkDim,
    accent = accent,
    accentHi = accentHi,
    accentShade = accentShade,
    onAccent = onAccent,
)

/** The pixel chrome colours for glass controls (floating buttons, toolbars, search capsules). */
internal fun ReminderPixelColors.toGlassSkin() = io.github.neoruaa.glasmio.glass.GlassPixelSkin(
    panel = panel,
    panelHi = panelHi,
    panelShade = panelShade,
    outline = outline,
    shadow = shadow,
    ink = ink,
    page = track,
)
