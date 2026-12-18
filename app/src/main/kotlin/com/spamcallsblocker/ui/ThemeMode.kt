package com.spamcallsblocker.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

object ThemeMode {
    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val DARK = "dark"
    private const val PREFS = "theme"
    private const val KEY = "mode"

    var current by mutableStateOf(SYSTEM)
        private set

    fun load(context: Context) {
        current = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, SYSTEM) ?: SYSTEM
    }

    fun set(context: Context, mode: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, mode) }
        current = mode
    }

    @Composable
    fun isDark(): Boolean = when (current) {
        LIGHT -> false
        DARK -> true
        else -> isSystemInDarkTheme()
    }
}
