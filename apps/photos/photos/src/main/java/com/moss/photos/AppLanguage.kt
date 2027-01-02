package com.moss.photos

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/**
 * In-app language selection matching sibling apps (`Notes` & `Todo-reminders`):
 * "system" or one of the 11 shipped BCP 47 locales in `res/values/app_locales.xml`.
 */
data class AppLanguage(val storageKey: String) {
    val isSystem: Boolean get() = storageKey == SYSTEM.storageKey

    val locale: Locale?
        get() = when {
            isSystem -> null
            storageKey == "zh-Hans" -> Locale.SIMPLIFIED_CHINESE
            else -> Locale.forLanguageTag(storageKey)
        }

    companion object {
        val SYSTEM = AppLanguage("system")

        fun fromStorageKey(key: String?, shipped: List<String> = BUILT_IN): AppLanguage = when (key) {
            null, "", "system" -> SYSTEM
            "zh" -> AppLanguage("zh-Hans")
            in shipped -> AppLanguage(key)
            else -> SYSTEM
        }

        private val BUILT_IN = listOf("en", "zh-Hans", "zh-Hant", "ja", "es", "ko", "it", "fr", "ar", "nl", "de")

        fun entries(context: Context): List<AppLanguage> =
            listOf(SYSTEM) + context.resources.getStringArray(R.array.app_locale_tags).map(::AppLanguage)

        /** Native display name (English, 简体中文, 日本語 …), never translated. */
        fun displayName(context: Context, language: AppLanguage): String {
            val tags = context.resources.getStringArray(R.array.app_locale_tags)
            val names = context.resources.getStringArray(R.array.app_locale_names)
            return names.getOrNull(tags.indexOf(language.storageKey)) ?: language.storageKey
        }
    }
}

data class AppLanguageController(
    val current: AppLanguage,
    val setLanguage: (AppLanguage) -> Unit,
)

val LocalAppLanguageController = staticCompositionLocalOf<AppLanguageController> {
    AppLanguageController(AppLanguage.SYSTEM) {}
}

object AppLanguageStore {
    private const val PREFS_NAME = "photos_app_prefs"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"

    fun load(context: Context): AppLanguage {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val shipped = context.resources.getStringArray(R.array.app_locale_tags).toList()
        return AppLanguage.fromStorageKey(prefs.getString(KEY_LANGUAGE, null), shipped)
    }

    fun save(context: Context, language: AppLanguage) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.storageKey)
            .apply()
    }

    fun autoCheckUpdatesEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_CHECK_UPDATES, true)

    fun setAutoCheckUpdatesEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_CHECK_UPDATES, enabled)
            .apply()
    }

    fun systemDefaultLocale(): Locale {
        val systemLocales = Resources.getSystem().configuration.locales
        return if (!systemLocales.isEmpty) systemLocales[0] else Locale.getDefault()
    }

    fun resolveLocale(
        language: AppLanguage,
        systemLocale: Locale = systemDefaultLocale(),
    ): Locale = language.locale ?: systemLocale

    fun createLocalizedContext(
        base: Context,
        targetLocale: Locale,
        configuration: Configuration = base.resources.configuration,
    ): Context {
        val config = Configuration(configuration)
        config.setLocale(targetLocale)
        config.setLocales(LocaleList(targetLocale))
        val resContext = base.createConfigurationContext(config)
        return object : ContextWrapper(base) {
            override fun getResources(): Resources = resContext.resources
        }
    }

    fun wrapContext(base: Context): Context {
        val language = load(base)
        val targetLocale = resolveLocale(language)
        Locale.setDefault(targetLocale)
        return createLocalizedContext(base, targetLocale)
    }
}
