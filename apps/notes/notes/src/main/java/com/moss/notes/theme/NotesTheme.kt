package com.moss.notes.theme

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

/**
 * Zero-ripple indication so Android Material gray press ripples never appear anywhere in Notes.
 */
private object NoRippleIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node(), DrawModifierNode {
        override fun ContentDrawScope.draw() {
            drawContent()
        }
    }

    override fun hashCode(): Int = 0
    override fun equals(other: Any?): Boolean = other === this
}

/**
 * Exact colors sampled from the iOS Apple Notes reference screenshots (1320×2868 sRGB).
 */
object NotesPalette {
    val GroupedBackground = Color(0xFFF4F4F8)
    val CardBackground = Color(0xFFFFFFFF)
    val NoteCanvas = Color(0xFFFFFFFF)
    val Separator = Color(0x1F3C3C43)
    val PrimaryText = Color(0xFF000000)
    val SecondaryText = Color(0xFF8E8E93)
    val TertiaryText = Color(0xFFC7C7CC)
    val DimmedText = Color(0xFFAEAEB2)

    // Apple Notes signature gold/yellow accent (exact sampled values from IMG_5137 & IMG_5136).
    val Yellow = Color(0xFFDCB13D)
    val YellowBright = Color(0xFFE1B743)
    val YellowDeep = Color(0xFFD5A834)
    val YellowText = Color(0xFFD2A42B)
    val YellowTint = Color(0x24DCB13D)
    val DisabledConfirmBg = Color(0xFFE5E5EA)
    val DisabledConfirmIcon = Color(0xFFAEAEB2)

    // Unified Terracotta ("陶土色") CTA accent shared with Reminders on Android.
    val Terracotta = Color(0xFFD07252)
    val TerracottaOnPrimary = Color(0xFFF5F1E3)

    val DestructiveRed = Color(0xFFFF3B30)
    val CallRecordingGreen = Color(0xFF77CF7B)

    // Smart folder filter badge colors (sampled from 02-智能文件夹过滤条件/01-过滤条件总览.png).
    val FilterTag = Color(0xFFEAC253)
    val FilterCreated = Color(0xFFF1675A)
    val FilterEdited = Color(0xFF6DD0DD)
    val FilterChecklist = Color(0xFFA8BBD1)
    val FilterAttachment = Color(0xFFA8A8AD)
    val FilterFolder = Color(0xFFE9C353)
    val FilterQuickNote = Color(0xFFE9C353)
    val FilterPinned = Color(0xFFF5A959)
    val FilterLocked = Color(0xFF7977F8)

    // Text highlight / emphasis colors matching Apple Notes IDs 1..5.
    val HighlightPurple = Color(0xFFBF5AF2)
    val HighlightPink = Color(0xFFFF375F)
    val HighlightOrange = Color(0xFFFF9500)
    val HighlightMint = Color(0xFF00C7BE)
    val HighlightBlue = Color(0xFF007AFF)

    val DarkGroupedBackground = Color(0xFF000000)
    val DarkCardBackground = Color(0xFF1C1C1E)
    val DarkNoteCanvas = Color(0xFF000000)

    fun highlightColor(emphasis: Int?): Color? = when (emphasis) {
        1 -> HighlightPurple
        2 -> HighlightPink
        3 -> HighlightOrange
        4 -> HighlightMint
        5 -> HighlightBlue
        else -> null
    }
}

@Composable
fun NotesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val accent = NotesPalette.Yellow
    val baseColors = defaultGlassColors(isDark = darkTheme, accent = accent)
    val colors = if (darkTheme) {
        baseColors.copy(
            groupedBackground = NotesPalette.DarkGroupedBackground,
            elevatedBackground = NotesPalette.DarkCardBackground,
            accent = accent,
            destructive = NotesPalette.DestructiveRed,
        )
    } else {
        baseColors.copy(
            groupedBackground = NotesPalette.GroupedBackground,
            elevatedBackground = NotesPalette.CardBackground,
            content = NotesPalette.PrimaryText,
            secondaryContent = NotesPalette.SecondaryText,
            tertiaryContent = NotesPalette.TertiaryText,
            separator = NotesPalette.Separator,
            accent = accent,
            destructive = NotesPalette.DestructiveRed,
        )
    }
    val selectionColors = TextSelectionColors(
        handleColor = NotesPalette.Yellow,
        backgroundColor = NotesPalette.Yellow.copy(alpha = if (darkTheme) 0.36f else 0.30f),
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
