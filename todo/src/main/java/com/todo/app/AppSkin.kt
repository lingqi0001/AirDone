package com.todo.app

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

internal enum class AppSkin(val titleRes: Int) {
    Liquid(R.string.copy_app_skin_liquid),
    Frosted(R.string.copy_app_skin_frosted),
    Pixel(R.string.copy_app_skin_pixel),
}

internal class AppSkinController(private val context: Context) {
    /** Skin switching is removed in the Reminders-only build: always Liquid Glass. */
    var current by mutableStateOf(AppSkin.Liquid)
        private set

    fun reload() {
        current = AppSkin.Liquid
    }

    fun select(skin: AppSkin) {
        current = AppSkin.Liquid
    }

}

internal val LocalAppSkin = staticCompositionLocalOf<AppSkinController> { error("App skin is not provided") }

@Composable
internal fun rememberAppSkinController(): AppSkinController {
    val context = LocalContext.current.applicationContext
    return remember(context) { AppSkinController(context) }
}
