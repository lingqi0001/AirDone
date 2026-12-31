package com.todo.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import io.github.neoruaa.glasmio.core.GlasmioTheme
import org.junit.Rule
import org.junit.Test

class WearSyncUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun syncCardOpensWatchStatusAndManualSync() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val screen = mutableStateOf("sync")
        compose.setContent {
            GlasmioTheme(isDark = false) {
                if (screen.value == "sync/watch") WearSyncScreen(Color.White)
                else TodoSyncScreen(Color.White) { screen.value = it }
            }
        }
        compose.onNodeWithText(context.getString(R.string.wear_sync_title)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.wear_sync_connectivity)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.sync_now)).performScrollTo().assertIsDisplayed()
    }
}
