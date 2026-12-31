package com.todo.app

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

/** Localized resource access for code outside Compose. */
internal object SharedText {
    @Volatile private var applicationContext: Context? = null
    @Volatile private var cached: LocalizedResources? = null

    private data class LocalizedResources(
        val locale: Locale,
        val configuration: Configuration,
        val resources: Resources,
    )

    fun initialize(context: Context) {
        applicationContext = context.applicationContext
        cached = null
    }

    fun string(@StringRes resourceId: Int, vararg arguments: Any): String =
        stringForLanguage(resourceId, null, *arguments)

    fun stringForLanguage(@StringRes resourceId: Int, chinese: Boolean?, vararg arguments: Any): String {
        val resources = resourcesForLanguage(chinese)
        return if (arguments.isEmpty()) resources.getString(resourceId) else resources.getString(resourceId, *arguments)
    }

    fun quantity(@PluralsRes resourceId: Int, quantity: Int): String =
        resourcesForLanguage(null).getQuantityString(resourceId, quantity, quantity)

    fun quantityForLanguage(@PluralsRes resourceId: Int, quantity: Int, chinese: Boolean, vararg arguments: Any): String {
        val resources = resourcesForLanguage(chinese)
        return if (arguments.isEmpty()) resources.getQuantityString(resourceId, quantity)
        else resources.getQuantityString(resourceId, quantity, *arguments)
    }

    private fun resourcesForLanguage(chinese: Boolean?): Resources {
        val context = checkNotNull(applicationContext) { "SharedText must be initialized by TodoApplication" }
        val language = AppLanguageStore.load(context)
        val current = AppLanguageStore.resolveLocale(language)
        val locale = when {
            chinese == null || chinese == (current.language == "zh") -> current
            chinese == true -> Locale.SIMPLIFIED_CHINESE
            else -> Locale.ENGLISH
        }
        val configuration = context.resources.configuration
        return cached?.takeIf { it.locale == locale && it.configuration == configuration }?.resources
            ?: AppLanguageStore.createLocalizedContext(context, locale, configuration).resources.also {
                cached = LocalizedResources(locale, Configuration(configuration), it)
            }
    }
}
