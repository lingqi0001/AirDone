package com.todo.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioColorPicker
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator

/**
 * Color palettes shared across every single-color picker in the Android app (12 colors each; 8 in those that go
 * with a wallpaper). Index 0 is the classic Apple Reminders palette (`newListPalette(isDark)`); indices 1..12 are
 * the curated themed sets; 13..19 go with the Korean-style wallpapers; 20..22 do the same for Sea, Dye, and Reed.
 * Saved and synced by index, so new palettes go at the end.
 */
internal object AndroidColorPaletteCatalog {

    val themedPalettes: List<List<Color>> = listOf(
        // 02 Milk Pastel
        listOf(0xFFF4D3CF, 0xFFF6DFC4, 0xFFF1E9C6, 0xFFDCE8CC, 0xFFCCE6DD, 0xFFCCDDEB,
            0xFFDCD5EC, 0xFFF0D4E2, 0xFFF7D6C8, 0xFFD4E8D4, 0xFFD2E3F0, 0xFFEAD2E4),
        // 03 Nezumi
        listOf(0xFFA88F8C, 0xFF89917F, 0xFF978896, 0xFF7F939B, 0xFFA2927C, 0xFF869A92,
            0xFFA28883, 0xFF8C8AA2, 0xFF9E8990, 0xFF919982, 0xFF7C8F9E, 0xFF9A8D84),
        // 04 Song Glaze
        listOf(0xFFB3CDBA, 0xFFC3CDA9, 0xFFAFC8CC, 0xFFAFBDD3, 0xFFD3B2AF, 0xFFD7CA9F,
            0xFFBFB0C9, 0xFFD9C7A6, 0xFFA7C7C0, 0xFFCBBFA8, 0xFFB8C3D4, 0xFFCCAAB3),
        // 05 Autumn Earth
        listOf(0xFFC08A70, 0xFFC2A066, 0xFFA09D68, 0xFF8C9A72, 0xFFB5847A, 0xFFB79E80,
            0xFFAE7F66, 0xFFBFAA78, 0xFF998772, 0xFF7F947E, 0xFFA68B92, 0xFF7F929A),
        // 06 Neon Candy
        listOf(0xFFD8FF5A, 0xFF5CFFCB, 0xFF6ADFFF, 0xFFFF7EC0, 0xFFFFC14D, 0xFFC4A0FF,
            0xFFFF8F70, 0xFFA6FF78, 0xFFFFE854, 0xFF6E9EFF, 0xFFFF6E8A, 0xFF5EEBFF),
        // 07 Risograph
        listOf(0xFFE8566B, 0xFFF08A3E, 0xFFE6B42E, 0xFF5AA36E, 0xFF2B9A98, 0xFF3C72B8,
            0xFF7A5AA6, 0xFFD0609E, 0xFFE36B52, 0xFF8BB34D, 0xFF4B8CC9, 0xFFA85A9E),
        // 08 Chinese Heavy Pigment
        listOf(0xFF9D2B35, 0xFFC98F2C, 0xFF1F6A8D, 0xFF2E7A58, 0xFF5A4469, 0xFF9A5A36,
            0xFF2D3F6C, 0xFF8F8130, 0xFFB84A39, 0xFF3D7A75, 0xFF7B3B5C, 0xFF5C6F38),
        // 09 Mid-Century
        listOf(0xFFC8582E, 0xFFD8A33B, 0xFF7A8C3A, 0xFF2C7A79, 0xFF2E5E8C, 0xFF8F3F30,
            0xFFB47A48, 0xFF56636F, 0xFFD17A34, 0xFF538253, 0xFF6A5A8C, 0xFFB85A6A),
        // 10 Cloisonne
        listOf(0xFF1F5FA8, 0xFF23889A, 0xFFC9483C, 0xFFD9A23B, 0xFF3E8F5A, 0xFF7A50A0,
            0xFFE07A5F, 0xFF2E3F7A, 0xFFB83B68, 0xFF2B7AB8, 0xFF8DA336, 0xFF8C583C),
        // 11 Tropical
        listOf(0xFFF2665A, 0xFFF7A23A, 0xFFEBC93A, 0xFF76BF4E, 0xFF20AE9C, 0xFF3A8CD6,
            0xFF9070DC, 0xFFEE6DA6, 0xFFFF7F5C, 0xFFA9CF46, 0xFF2BBCE0, 0xFFC86BD6),
        // 12 Highlighter
        listOf(0xFFFFE14A, 0xFFFF9F45, 0xFFFF6B9C, 0xFFC47DFF, 0xFF5ED6FF, 0xFF45F0B4,
            0xFFB8F548, 0xFFFF6060, 0xFF7CF25A, 0xFF6E9EFF, 0xFFFF85D4, 0xFFFFC445),
        // 13 Sunset Gradient
        listOf(0xFFD9455F, 0xFFE5605A, 0xFFEE7D52, 0xFFF29C4C, 0xFFF0BA4E, 0xFFC25E85,
            0xFF9A5A9C, 0xFF6E5AA6, 0xFFEB4D76, 0xFFF5A664, 0xFFA8548C, 0xFF4F649E),
        // 14 Dusty Rose (粉雾蔷薇)
        listOf(0xFFF2D5DE, 0xFFE9B9C8, 0xFFC6A9B3, 0xFFE2C6D6,
            0xFFDBC8E4, 0xFFDDD9DC, 0xFFD7C6CB, 0xFF8C6677),
        // 14 Caramel Cream (焦糖奶油)
        listOf(0xFFF4DDCB, 0xFFE6B692, 0xFFCBB08F, 0xFFEBC7B3, 0xFFE6D3A6, 0xFFDDD5CB, 0xFFCDBDB2, 0xFF8C6E5A),
        // 15 Misty Blue (雾蓝缎带)
        listOf(0xFFD6DDF5, 0xFFA5AFE2, 0xFF9BABC0, 0xFFCFC8EB, 0xFFB5D8DE, 0xFFDADFE6, 0xFFC7CBD6, 0xFF5F7A9E),
        // 16 Taro Candy (香芋软糖)
        listOf(0xFFE0D8F3, 0xFFBFAFE4, 0xFFB0A9C6, 0xFFE4CDE6, 0xFFC6CDEE, 0xFFDDDBE5, 0xFFCCC4D8, 0xFF73678F),
        // 17 Cherry Butter (樱桃黄油)
        listOf(0xFFF8DDB0, 0xFFF0C873, 0xFFD9BF93, 0xFFF3BFAE, 0xFFEFCFC6, 0xFFE6DDC2, 0xFFD5D3A4, 0xFFA8625F),
        // 18 Silver Mist (银灰薄雾)
        listOf(0xFFD5DDEA, 0xFFB2C1D8, 0xFFA7B1C0, 0xFFC6CADF, 0xFFBED3DD, 0xFFDCDFE5, 0xFFC5CCD6, 0xFF64718A),
        // 19 Dusk Rose (暮色蔷薇)
        listOf(0xFF9C6273, 0xFFBB8896, 0xFF6E6670, 0xFF7B6483, 0xFF666D8C, 0xFF585A66, 0xFF7A7079, 0xFFD8BEC6),
        // 20 Sea Glass (海雾浅蓝), for the Sea wallpaper
        listOf(0xFFD0E5F1, 0xFFA6C8E4, 0xFFC3D8CF, 0xFFE8E5D5,
            0xFFB6D9D8, 0xFFCCD5E7, 0xFFDBE4DF, 0xFF5F86A8),
        // 21 Indigo Cloth (靛染棉布), for the Dye wallpaper
        listOf(0xFFDBE3F1, 0xFFA8BFE1, 0xFF809FCE, 0xFFC9D2DC,
            0xFFB9D3E8, 0xFFCECDE4, 0xFFE7E8ED, 0xFF3F619B),
        // 22 Greenhouse (温室草绿), for the Reed wallpaper
        listOf(0xFFE3E8C3, 0xFFBDD2A2, 0xFF9BBB8D, 0xFFF1E8C4,
            0xFFC8DCC8, 0xFFD8D6A3, 0xFFDDE3D5, 0xFF557A5C),
    ).map { group -> group.map { Color(it.toInt()) } }

    fun allPalettes(isDark: Boolean): List<List<Color>> =
        listOf(newListPalette(isDark)) + themedPalettes
}

private fun colorMatches(selected: Color?, candidate: Color, indexInPalette: Int, paletteIndex: Int): Boolean {
    if (selected == null) return false
    val selArgb = selected.toArgb() or (0xFF shl 24)
    if (paletteIndex == 0) {
        val lightMatch = newListPalette(false).getOrNull(indexInPalette)?.toArgb()?.or(0xFF shl 24)
        val darkMatch = newListPalette(true).getOrNull(indexInPalette)?.toArgb()?.or(0xFF shl 24)
        return selArgb == lightMatch || selArgb == darkMatch
    }
    return selArgb == (candidate.toArgb() or (0xFF shl 24))
}

/** Names matching [AndroidColorPaletteCatalog.allPalettes], including the sets added after the shared list. */
@Composable
internal fun paletteFamilyNames(): Array<String> =
    // Some languages list only the first 13 families in palette_families; the rest come from the course array and parity strings.
    stringArrayResource(R.array.palette_families).take(13).toTypedArray() +
        stringArrayResource(R.array.additional_palette_families) +
        arrayOf(
            stringResource(R.string.palette_sea_glass),
            stringResource(R.string.palette_indigo_cloth),
            stringResource(R.string.palette_greenhouse),
        )

@Composable
internal fun UnifiedColorPickerContent(
    selectedColor: Color?,
    onSelectColor: (Color?) -> Unit,
    allowsClear: Boolean = false,
    fallbackCustomColor: Color = Color(0xFF007AFF),
    customTitle: String = stringResource(R.string.list_color_label),
) {
    val colors = LocalGlassColors.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val palettes = remember(colors.isDark) { AndroidColorPaletteCatalog.allPalettes(colors.isDark) }
    var showCustomPicker by remember { mutableStateOf(false) }
    val classicPalette = palettes.first()
    val classicName = paletteFamilyNames().firstOrNull() ?: "Classic"

    Column(Modifier.fillMaxWidth()) {
        // Classic palette only: direct 2 rows × 6 swatches, no family switcher.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            classicPalette.chunked(6).forEachIndexed { row, swatches ->
                Row(Modifier.fillMaxWidth()) {
                    swatches.forEachIndexed { column, swatch ->
                        val index = row * 6 + column
                        val active = colorMatches(selectedColor, swatch, index, 0)
                        Box(
                            Modifier
                                .weight(1f)
                                .height(50.dp)
                                .semantics { contentDescription = "$classicName ${index + 1}" }
                                .selectable(active) { onSelectColor(if (allowsClear && active) null else swatch) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .then(if (active) Modifier.calendarBorder(2.dp, colors.content, CircleShape) else Modifier)
                                    .padding(4.dp)
                                    .calendarChip(swatch, CircleShape)
                                    .calendarBorder(.5.dp, colors.content.copy(alpha = .14f), CircleShape),
                            )
                        }
                    }
                    repeat(6 - swatches.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        // Bottom Custom row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .glasmioGroupedListSeparator(
                    NewReminderPalette.separatorColor(),
                    visible = true,
                    horizontalInset = 20.dp,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    focusManager.clearFocus(force = true)
                    keyboard?.hide()
                    showCustomPicker = true
                }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.repeat_custom_title),
                fontSize = 16.sp,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            RainbowColorWheelDot(color = selectedColor ?: fallbackCustomColor)
        }
    }

    GlasmioColorPicker(
        visible = showCustomPicker,
        selectedColor = selectedColor ?: fallbackCustomColor,
        onColorSelected = { onSelectColor(it) },
        onDismiss = { showCustomPicker = false },
        title = customTitle,
    )
}

@Composable
private fun RainbowColorWheelDot(color: Color) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .drawBehind {
                val stroke = 3.dp.toPx()
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color(0xFFFF3B30),
                            Color(0xFFFF9500),
                            Color(0xFFFFCC00),
                            Color(0xFF34C759),
                            Color(0xFF5AC8FA),
                            Color(0xFF007AFF),
                            Color(0xFFAF52DE),
                            Color(0xFFFF2D55),
                            Color(0xFFFF3B30),
                        ),
                    ),
                    radius = (size.minDimension - stroke) / 2f,
                    style = Stroke(width = stroke),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(17.dp)
                .calendarChip(color, CircleShape),
        )
    }
}
