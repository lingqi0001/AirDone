package com.todo.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.LocalGlassPixelSkin
import io.github.neoruaa.glasmio.ui.LocalGlasmioPixelControls
import io.github.neoruaa.glasmio.ui.LocalGlasmioPixelMenu
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.Locale

/** Platform accessibility actions also work on Android 37 preview devices. */
class SecondaryPixelUiTest {
    @get:Rule val activity = ActivityScenarioRule(ComponentActivity::class.java)
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val english get() = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) })

    @Composable
    private fun Theme(pixel: Boolean = true, dark: Boolean = false, content: @Composable () -> Unit) {
        val localized = remember { english }
        GlasmioTheme(isDark = dark) {
            val colors = if (pixel) rememberReminderPixelColors() else null
            val style = remember(colors) { colors?.toMenuStyle() }
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalReminderPixel provides colors,
                LocalGlasmioPixelControls provides style,
                LocalGlasmioPixelMenu provides style,
                LocalGlassPixelSkin provides colors?.toGlassSkin(),
                LocalTodoHeaderEntry provides remember { TodoHeaderEntry() },
                LocalAppSkin provides rememberAppSkinController(),
                LocalAppLanguageController provides AppLanguageController(AppLanguage("en")) {},
                LocalAppThemeController provides AppThemeController(AppThemeMode.LIGHT) {},
            ) { content() }
        }
    }

    private fun setContent(content: @Composable () -> Unit) {
        activity.scenario.onActivity { it.setContent(content = content) }
        instrumentation.waitForIdleSync()
    }

    private fun find(root: AccessibilityNodeInfo?, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (root == null) return null
        if (match(root)) return root
        for (i in 0 until root.childCount) find(root.getChild(i), match)?.let { return it }
        return null
    }

    private fun awaitNode(match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val end = SystemClock.uptimeMillis() + 6_000
        do {
            find(instrumentation.uiAutomation.rootInActiveWindow, match)?.let { return it }
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < end)
        throw AssertionError("Expected accessible UI element did not appear")
    }

    private fun text(value: String) = awaitNode { it.text?.toString() == value }
    private fun click(node: AccessibilityNodeInfo) {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        assertTrue("UI action should be available", target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
        instrumentation.waitForIdleSync()
    }

    private fun switch(scroll: Boolean = false): AccessibilityNodeInfo {
        if (scroll) {
            repeat(4) {
                find(instrumentation.uiAutomation.rootInActiveWindow) { it.isCheckable }?.let { return it }
                find(instrumentation.uiAutomation.rootInActiveWindow) {
                    it.actionList.any { action -> action.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD }
                }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                SystemClock.sleep(200)
            }
        }
        return awaitNode { it.isCheckable }
    }

    private fun capture(name: String) {
        instrumentation.waitForIdleSync()
        File(context.filesDir, "pixel-secondary-$name.png").outputStream().use {
            assertTrue(instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun settingsSwitchKeepsStateAcrossPixelDarkAndGlassThemes() {
        val pixel = mutableStateOf(true)
        val dark = mutableStateOf(false)
        val sidebar = mutableStateOf(false)
        setContent {
            Theme(pixel.value, dark.value) {
                AboutScreen(Color.White, onOpenLicenses = {}, onOpenAccount = {}, sidebarHomeModeEnabled = sidebar.value,
                    onSidebarHomeModeEnabledChange = { sidebar.value = it })
            }
        }
        text("Settings")
        capture("settings-light")
        click(switch(scroll = true))
        awaitNode { it.isCheckable && it.isChecked }
        activity.scenario.onActivity { assertTrue(sidebar.value); dark.value = true }
        awaitNode { it.isCheckable && it.isChecked }
        capture("settings-dark")
        activity.scenario.onActivity { pixel.value = false; dark.value = false }
        awaitNode { it.isCheckable && it.isChecked }
        click(switch())
        awaitNode { it.isCheckable && !it.isChecked }
        activity.scenario.onActivity { assertFalse(sidebar.value) }
    }

    @Test fun syncOpensPixelAccountFormAndPasswordVisibilityStillWorks() {
        AccountSessionStore.initialize(context)
        val originalAccount = AccountSessionStore.current
        AccountSessionStore.current = null
        try {
            setContent {
                Theme {
                    val showAccount = remember { mutableStateOf(false) }
                    CloudSyncPage(Color.White, { AppSnapshot() }, { showAccount.value = true }, {})
                    if (showAccount.value) AccountSheet(
                        visible = true, account = null, onDismiss = { showAccount.value = false },
                        onAccountChanged = {}, onSnapshotApplied = {}, pageBackground = Color.White,
                    )
                }
            }
            assertFalse(switch().isChecked)
            assertFalse(switch().isEnabled)
            capture("sync-light")
            click(text(english.getString(R.string.account_sign_in)))
            text("Welcome Back")
            click(text(english.getString(R.string.account_show)))
            text(english.getString(R.string.account_hide))
        } finally {
            AccountSessionStore.current = originalAccount
        }
    }

    @Test fun pixelTemplatesCreateNamedListAndDeleteInEditMode() {
        val template = ListTemplate(id = "pixel-ui-template", name = "Weekend", color = Color(0xFF237ABA),
            icon = "list.bullet", reminders = listOf(ListReminder(id = "pixel-ui-task", title = "Pack a bag")), sections = emptyList())
        val templates = mutableStateOf(listOf(template))
        val editing = mutableStateOf(false)
        var created: ListTemplate? = null
        setContent {
            Theme {
                TemplateLibraryContent(templates.value, onUse = { created = it }, onChange = { templates.value = it },
                    isEditing = editing.value, modifier = Modifier.fillMaxSize())
            }
        }
        text("Weekend")
        capture("templates-light")
        click(text("Weekend"))
        val field = awaitNode { it.isEditable }
        assertTrue(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "Travel")
        }))
        click(text("Create"))
        activity.scenario.onActivity {
            assertEquals("Travel", created?.name)
            assertEquals(template.reminders, created?.reminders)
            editing.value = true
        }
        click(awaitNode { it.contentDescription?.toString() == "Delete Template: Weekend" })
        click(text("Delete"))
        text("No Templates")
        activity.scenario.onActivity { assertTrue(templates.value.isEmpty()) }
    }
}
