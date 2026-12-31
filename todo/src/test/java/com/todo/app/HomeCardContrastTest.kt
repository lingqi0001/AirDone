package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCardContrastTest {

    @Test
    fun builtInSmartListsKeepWhiteInk() {
        val smartGradients = listOf(
            SmartListColors.Today,
            SmartListColors.Scheduled,
            SmartListColors.All,
            SmartListColors.Flagged,
            SmartListColors.Urgent,
            SmartListColors.Completed,
            SmartListColors.Assigned,
        )
        smartGradients.forEach { gradient ->
            assertFalse("Expected white ink for $gradient", isLightCardGradient(gradient))
        }
    }

    @Test
    fun classicNonYellowColorsKeepWhiteInkWhileYellowTurnsDark() {
        val whiteInkAccents = listOf(
            Color(0xFFFF3B30), // Red
            Color(0xFFFF9500), // Orange
            Color(0xFF34C759), // Green
            Color(0xFF5AC8FA), // Sky Blue
            Color(0xFF007AFF), // Blue
            Color(0xFF5856D6), // Indigo
            Color(0xFFFF2D55), // Pink
            Color(0xFFAF52DE), // Purple
            Color(0xFFA2845E), // Brown
            Color(0xFF5E646A), // Gray
            Color(0xFFC69C8E), // Rose
        )
        whiteInkAccents.forEach { accent ->
            assertFalse("Expected white ink for $accent", isLightCardGradient(smartCardGradientForColor(accent)))
        }

        assertTrue(isLightCardGradient(smartCardGradientForColor(Color(0xFFFFCC00))))
    }

    @Test
    fun milkPastelAndVeryLightGradientsSwitchToDarkInk() {
        val lightGradients = listOf(
            listOf(Color(0xFFF7E4E2), Color(0xFFF4D3CF), Color(0xFFEAC0BB)), // Milk Pastel pink
            listOf(Color(0xFFF6F0D8), Color(0xFFF1E9C6), Color(0xFFE4D8AC)), // Milk Pastel yellow
            listOf(Color(0xFFDCDFE5), Color(0xFFCCDDEB), Color(0xFFBACCE0)), // Milk Pastel blue
            listOf(Color(0xFFF5F4F0), Color(0xFFF3F1EC), Color(0xFFE5E2DA)), // White/cream
            listOf(Color(0xFFFFFFFF), Color(0xFFF4F4F4), Color(0xFFE2E2E2)),
        )
        lightGradients.forEach { gradient ->
            assertTrue("Expected dark ink for $gradient", isLightCardGradient(gradient))
        }
    }
}
