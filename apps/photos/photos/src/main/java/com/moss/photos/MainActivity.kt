package com.moss.photos

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import com.moss.photos.data.PhotosThemeMode
import com.moss.photos.theme.PhotosTheme
import com.moss.photos.ui.PhotosApp
import com.moss.photos.ui.PhotosIconResolver
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider

class MainActivity : ComponentActivity() {
    private var systemUiMode by mutableStateOf<Int?>(null)
    private var themeMode by mutableStateOf(PhotosThemeMode.SYSTEM)
    private var appLanguage by mutableStateOf(AppLanguage.SYSTEM)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageStore.wrapContext(newBase))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemUiMode = newConfig.uiMode
    }

    override fun onResume() {
        super.onResume()
        (application as PhotosApplication).repository.refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("photos_app_prefs", Context.MODE_PRIVATE)
        themeMode = runCatching {
            PhotosThemeMode.valueOf(prefs.getString("theme_mode", PhotosThemeMode.SYSTEM.name) ?: PhotosThemeMode.SYSTEM.name)
        }.getOrDefault(PhotosThemeMode.SYSTEM)
        appLanguage = AppLanguageStore.load(this)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val repository = (application as PhotosApplication).repository
        setContent {
            val config = LocalConfiguration.current
            val effectiveUiMode = systemUiMode ?: config.uiMode
            val systemDark = (effectiveUiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val darkTheme = when (themeMode) {
                PhotosThemeMode.SYSTEM -> systemDark
                PhotosThemeMode.LIGHT -> false
                PhotosThemeMode.DARK -> true
            }

            LaunchedEffect(darkTheme) {
                val style = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            val languageController = remember(appLanguage) {
                AppLanguageController(
                    current = appLanguage,
                    setLanguage = { next ->
                        if (next != appLanguage) {
                            appLanguage = next
                            AppLanguageStore.save(this@MainActivity, next)
                            recreate()
                        }
                    },
                )
            }

            CompositionLocalProvider(LocalAppLanguageController provides languageController) {
                PhotosTheme(darkTheme = darkTheme) {
                    GlasmioIconProvider(resolver = PhotosIconResolver) {
                        PhotosApp(
                            repository = repository,
                            themeMode = themeMode,
                            onChangeThemeMode = { next ->
                                themeMode = next
                                prefs.edit().putString("theme_mode", next.name).apply()
                            },
                        )
                    }
                }
            }
        }
    }
}
