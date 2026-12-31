package com.todo.app

internal object AppAppearance {
    fun isDark(systemDark: Boolean, themeMode: AppThemeMode): Boolean = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
}
