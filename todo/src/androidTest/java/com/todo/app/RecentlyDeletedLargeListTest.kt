package com.todo.app

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RecentlyDeletedLargeListTest {
    @get:Rule val compose = createComposeRule()

    @Test fun offscreenRowsStayLazyAndRemainSearchableAndSelectable() {
        val records = List(1173) { DeletedReminder(ListReminder(id = "id$it", title = "Row $it")) }
        val selection = ReminderSelection()
        val query = mutableStateOf("")
        compose.setContent {
            GlasmioTheme(isDark = false) {
                val state = rememberLazyListState()
                CompositionLocalProvider(LocalDetailLazyListState provides state) {
                    RecentlyDeletedContent(
                        renderLazyColumn = DetailLazyListRenderer { _, rows ->
                            LazyColumn(Modifier.testTag("deleted"), state = state, content = rows)
                        },
                        items = records, userLists = emptyList(), selection = selection,
                        menuOpen = false, menuAnchor = rememberGlasmioMenuAnchorState(),
                        onCloseMenu = {}, onRecoverToDefault = {}, onRequestMove = {},
                        onPermanentDelete = {}, onReorderByIds = {}, onDeleteAll = {},
                        searchQuery = query.value,
                    )
                }
            }
        }
        compose.onNodeWithText("Row 0").assertIsDisplayed()
        compose.onNodeWithText("Row 1172").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1173, selection.allIds.size)
            selection.active = true
        }
        compose.onNodeWithTag("deleted").performScrollToIndex(1173)
        compose.onNodeWithText("Row 1172").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(setOf("id1172"), selection.selected)
            selection.toggleAll()
            assertEquals(1173, selection.selected.size)
            query.value = "Row 853"
        }
        compose.onNodeWithText("Row 853").assertIsDisplayed()
        compose.onNodeWithText("Row 1172").assertDoesNotExist()
    }
}
