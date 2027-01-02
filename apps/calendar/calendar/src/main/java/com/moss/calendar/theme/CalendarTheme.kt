package com.moss.calendar.theme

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
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node(), DrawModifierNode {
        override fun ContentDrawScope.draw() { drawContent() }
    }
    override fun hashCode(): Int = 0
    override fun equals(other: Any?): Boolean = other === this
}

/**
 * Exact Apple Calendar iOS 26 palette sampled from references/ screenshots.
 */
object CalendarPalette {
    val Red = Color(0xFFFF3B30)
    val RedDark = Color(0xFFFF453A)
    // Unified Terracotta ("陶土色") accent for iCloud onboarding & sign-in across all 4 apps.
    val Terracotta = Color(0xFFD07252)
    val TerracottaOnPrimary = Color(0xFFF5F1E3)
    val Blue = Color(0xFF007AFF)
    val SkyBlue = Color(0xFF6BB8F8)
    val SkyBlueDark = Color(0xFF5AC8FA)
    val ReminderBarLight = Color(0xFFDCDCE0)
    val ReminderBarDark = Color(0xFF48484A)
    val ReminderDotLight = Color(0xFFD1D1D6)
    val ReminderDotDark = Color(0xFF545458)
    val DetailChipLight = Color(0xFFF2F2F7)
    val DetailChipDark = Color(0xFF2C2C2E)
    val Purple = Color(0xFFAF52DE)
    val Green = Color(0xFF34C759)
    val Orange = Color(0xFFFF9500)
    val Yellow = Color(0xFFFFCC00)
    val Pink = Color(0xFFFF2D55)
    val Teal = Color(0xFF30B0C7)
    val Brown = Color(0xFFA2845E)
    val Indigo = Color(0xFF5856D6)

    val BackgroundLight = Color(0xFFFFFFFF)
    val GroupedBackgroundLight = Color(0xFFF2F2F7)
    val CardBackgroundLight = Color(0xFFFFFFFF)
    val PrimaryTextLight = Color(0xFF000000)
    val SecondaryTextLight = Color(0xFF8E8E93)
    val TertiaryTextLight = Color(0xFFC7C7CC)
    val SeparatorLight = Color(0x1F3C3C43)

    val BackgroundDark = Color(0xFF000000)
    val GroupedBackgroundDark = Color(0xFF000000)
    val CardBackgroundDark = Color(0xFF1C1C1E)
    val PrimaryTextDark = Color(0xFFFFFFFF)
    val SecondaryTextDark = Color(0xFF8E8E93)
    val TertiaryTextDark = Color(0xFF48484A)
    val SeparatorDark = Color(0x33545458)

    val CalendarColorChoices = listOf(
        "红色" to Red,
        "橙色" to Orange,
        "黄色" to Yellow,
        "绿色" to Green,
        "蓝色" to Blue,
        "紫色" to Purple,
        "棕色" to Brown,
    )
}

@Composable
fun CalendarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val accent = if (darkTheme) CalendarPalette.RedDark else CalendarPalette.Red
    val baseColors = defaultGlassColors(isDark = darkTheme, accent = accent)
    val colors = if (darkTheme) {
        baseColors.copy(
            groupedBackground = CalendarPalette.GroupedBackgroundDark,
            elevatedBackground = CalendarPalette.CardBackgroundDark,
            content = CalendarPalette.PrimaryTextDark,
            secondaryContent = CalendarPalette.SecondaryTextDark,
            tertiaryContent = CalendarPalette.TertiaryTextDark,
            separator = CalendarPalette.SeparatorDark,
            accent = accent,
            destructive = CalendarPalette.RedDark,
        )
    } else {
        baseColors.copy(
            groupedBackground = CalendarPalette.GroupedBackgroundLight,
            elevatedBackground = CalendarPalette.CardBackgroundLight,
            content = CalendarPalette.PrimaryTextLight,
            secondaryContent = CalendarPalette.SecondaryTextLight,
            tertiaryContent = CalendarPalette.TertiaryTextLight,
            separator = CalendarPalette.SeparatorLight,
            accent = accent,
            destructive = CalendarPalette.Red,
        )
    }
    val selectionColors = TextSelectionColors(
        handleColor = accent,
        backgroundColor = accent.copy(alpha = 0.28f),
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
