package com.todo.app

import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import io.github.neoruaa.glasmio.core.GlasmioTheme
import org.junit.Assert.*
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class AlarmPermissionDetailsTest {
    @get:Rule val compose = createComposeRule()

    private fun saveDetailsTwice(declineUrgent: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        if (declineUrgent) assumeFalse(ReminderAlarmScheduler.inspectUrgentCapabilities(context).canSetExactUrgentAlarm)
        val english = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        })
        val reminder = mutableStateOf(ListReminder(
            id = "permission-regression", flagged = true, title = "Permission regression",
            dateEnabled = declineUrgent, timeEnabled = declineUrgent,
            dueAt = if (declineUrgent) LocalDate.now().plusDays(1).atTime(9, 0)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() else null,
        ))
        val visible = mutableStateOf(true)
        var saveCount = 0
        compose.setContent {
            GlasmioTheme(isDark = false) {
                CompositionLocalProvider(LocalContext provides english) {
                    val list = UserList(id = "permission-test", name = "Tasks", icon = "list.bullet",
                        color = Color.Blue, reminders = listOf(reminder.value))
                    NewReminderSheet(
                        visible = visible.value, userLists = listOf(list), initialTargetListId = list.id,
                        editingReminder = reminder.value, editingListId = list.id,
                        startOnDetails = true,
                        onDismissRequest = { visible.value = false },
                        onSaveReminder = { _, saved ->
                            reminder.value = saved
                            saveCount++
                        },
                    )
                }
            }
        }
        if (declineUrgent) {
            compose.onNode(isToggleable() and hasAnySibling(
                hasText("Urgent") or hasAnyDescendant(hasText("Urgent")),
            )).performScrollTo().performClick()
            compose.onNodeWithText("Allow Alarm Permissions?").assertIsDisplayed()
            compose.onNodeWithText("Not Now").performClick()
        }
        repeat(2) { index ->
            compose.onNodeWithContentDescription("Done").performClick()
            compose.runOnIdle {
                assertEquals(index + 1, saveCount)
                assertFalse(visible.value)
                assertFalse(reminder.value.urgent)
                assertTrue(reminder.value.flagged)
                assertEquals(declineUrgent, reminder.value.timeEnabled)
            }
            compose.onNodeWithText("Allow Alarm Permissions?").assertDoesNotExist()
            if (index == 0) {
                compose.waitForIdle()
                compose.runOnIdle { visible.value = true }
            }
        }
    }

    @Test fun savingDetailsWithUrgentOffDoesNotAskForAlarmPermission() = saveDetailsTwice(false)

    @Test fun decliningUrgentPermissionDoesNotBlockSavingOrAskAgainOnNextEdit() = saveDetailsTwice(true)
}
