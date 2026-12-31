package com.todo.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AppLanguageTest {
    @Test
    fun fromStorageKey_defaultsToSystem() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromStorageKey(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromStorageKey("unknown"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromStorageKey("system"))
        assertEquals(AppLanguage("en"), AppLanguage.fromStorageKey("en"))
        assertEquals(AppLanguage("zh-Hans"), AppLanguage.fromStorageKey("zh"))
    }

    @Test
    fun resolveLocale_mapsAllOptions() {
        val systemLocale = Locale.JAPANESE
        assertEquals(systemLocale, AppLanguageStore.resolveLocale(AppLanguage.SYSTEM, systemLocale))
        assertEquals(Locale.ENGLISH, AppLanguageStore.resolveLocale(AppLanguage("en"), systemLocale))
        assertEquals(Locale.SIMPLIFIED_CHINESE, AppLanguageStore.resolveLocale(AppLanguage("zh-Hans"), systemLocale))
    }
}
