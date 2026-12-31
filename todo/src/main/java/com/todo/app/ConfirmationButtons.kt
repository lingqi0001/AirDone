package com.todo.app

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassDimensions
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle

internal val ConfirmationBlue = Color(0xFFD07252) // app-icon clay (app-wide accent)

/** The "Done" capsule at the top right of a sheet, as on iOS: white on the app's clay. */
@Composable
internal fun ConfirmationTextButton(label: String, onClick: () -> Unit) {
    GlassSurface(
        modifier = Modifier.height(LocalGlassDimensions.current.iconButtonSize),
        shape = RoundedCornerShape(50),
        style = GlassSurfaceStyle.Navigation,
        emphasis = GlassEmphasis.Prominent,
        navigationSurfaceColor = ConfirmationBlue,
        onClick = onClick,
        pixelSkinEnabled = false,
    ) {
        Text(label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** Reuses the toolbar's prominent liquid glass, with a fixed blue surface and white content. */
@Composable
internal fun ConfirmationIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassSurface(
        modifier = modifier.size(size ?: LocalGlassDimensions.current.iconButtonSize)
            .alpha(if (enabled) 1f else 0.45f),
        shape = CircleShape,
        style = GlassSurfaceStyle.Navigation,
        emphasis = GlassEmphasis.Prominent,
        navigationSurfaceColor = ConfirmationBlue,
        enabled = enabled,
        onClick = onClick,
        pixelSkinEnabled = false,
    ) {
        // Prominent glass can choose black content in dark mode; confirmations always use white.
        CompositionLocalProvider(
            LocalGlassColors provides LocalGlassColors.current.copy(content = Color.White),
            LocalContentColor provides Color.White,
            LocalGlassContentColor provides Color.White,
        ) {
            content()
        }
    }
}
