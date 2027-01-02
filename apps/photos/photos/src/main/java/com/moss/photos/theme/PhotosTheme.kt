package com.moss.photos.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.core.glasmioColorScheme

private object NoRippleIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node(), DrawModifierNode {
            override fun ContentDrawScope.draw() = drawContent()
        }

    override fun hashCode(): Int = 0
    override fun equals(other: Any?): Boolean = other === this
}

object PhotosPalette {
    val AccentBlue = Color(0xFF007AFF)
    val AccentBlueDark = Color(0xFF0A84FF)
    val Terracotta = Color(0xFFD07252)
    val TerracottaOnPrimary = Color(0xFFF5F1E3)
    val DestructiveRed = Color(0xFFFF3B30)
    val HeartPink = Color(0xFFFF2D55)

    // Light mode: iOS standard grouped surface (#F2F2F7) + elevated white cards (#FFFFFF)
    val LightCanvas = Color(0xFFFFFFFF)
    val LightGrouped = Color(0xFFF2F2F7)
    val LightCard = Color(0xFFFFFFFF)
    val LightText = Color(0xFF000000)
    val LightSecondary = Color(0xFF8E8E93)
    val LightTertiary = Color(0xFFC7C7CC)
    val LightSeparator = Color(0x1F3C3C43)

    // Dark mode: pure black background (#000000) + elevated dark gray cards (#1C1C1E)
    val DarkCanvas = Color(0xFF000000)
    val DarkGrouped = Color(0xFF000000)
    val DarkCard = Color(0xFF1C1C1E)
    val DarkText = Color(0xFFFFFFFF)
    val DarkSecondary = Color(0xFF98989D)
    val DarkTertiary = Color(0xFF48484A)
    val DarkSeparator = Color(0x2EFFFFFF)
}

@Composable
fun PhotosTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val accent = if (darkTheme) PhotosPalette.AccentBlueDark else PhotosPalette.AccentBlue
    val baseColors = defaultGlassColors(isDark = darkTheme, accent = accent)
    val colors = if (darkTheme) {
        baseColors.copy(
            groupedBackground = PhotosPalette.DarkGrouped,
            elevatedBackground = PhotosPalette.DarkCard,
            content = PhotosPalette.DarkText,
            secondaryContent = PhotosPalette.DarkSecondary,
            tertiaryContent = PhotosPalette.DarkTertiary,
            separator = PhotosPalette.DarkSeparator,
            accent = accent,
            prominentContainer = accent,
            destructive = PhotosPalette.DestructiveRed,
        )
    } else {
        baseColors.copy(
            groupedBackground = PhotosPalette.LightGrouped,
            elevatedBackground = PhotosPalette.LightCard,
            content = PhotosPalette.LightText,
            secondaryContent = PhotosPalette.LightSecondary,
            tertiaryContent = PhotosPalette.LightTertiary,
            separator = PhotosPalette.LightSeparator,
            accent = accent,
            prominentContainer = accent,
            destructive = PhotosPalette.DestructiveRed,
        )
    }
    val selectionColors = TextSelectionColors(
        handleColor = accent,
        backgroundColor = accent.copy(alpha = if (darkTheme) 0.36f else 0.25f),
    )
    GlasmioTheme(
        isDark = darkTheme,
        colorScheme = glasmioColorScheme(isDark = darkTheme, accent = accent),
        colors = colors,
    ) {
        CompositionLocalProvider(
            LocalIndication provides NoRippleIndication,
            LocalTextSelectionColors provides selectionColors,
            content = content,
        )
    }
}
