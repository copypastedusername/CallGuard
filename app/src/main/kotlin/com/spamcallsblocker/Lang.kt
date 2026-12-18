package com.spamcallsblocker

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

object Lang {
    const val ENGLISH = "en"
    const val KAZAKH = "kk"
    const val RUSSIAN = "ru"
    private val SUPPORTED = setOf(RUSSIAN, KAZAKH, ENGLISH)
    private const val PREFS = "language"
    private const val KEY = "tag"

    fun current(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val app = context.getSystemService(LocaleManager::class.java).applicationLocales
            if (!app.isEmpty) return normalize(app[0].language)
        }
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return if (saved != null) normalize(saved) else system()
    }

    private fun system(): String {
        val locales = Resources.getSystem().configuration.locales
        for (i in 0 until locales.size()) {
            val lang = locales[i].language
            if (lang in SUPPORTED) return lang
        }
        return ENGLISH
    }

    private fun normalize(tag: String?): String = if (tag in SUPPORTED) tag!! else system()

    fun set(activity: Activity, tag: String) {
        if (tag == current(activity)) return
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            prefs.edit { remove(KEY) }
            activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        } else {
            prefs.edit { putString(KEY, tag) }
            activity.recreate()
        }
        Protection.updateUi(activity)
        Notifications.createChannels(activity)
        Notifications.refreshBlocked(activity)
        Shortcuts.publish(activity)
    }

    fun syncSystem(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY, null) ?: return
        val manager = context.getSystemService(LocaleManager::class.java)
        if (manager.applicationLocales.isEmpty) {
            manager.applicationLocales = LocaleList.forLanguageTags(normalize(saved))
        }
        prefs.edit { remove(KEY) }
    }

    fun wrap(context: Context): Context {
        val tag = current(context)
        val locale = Locale.forLanguageTag(tag)
        val locales = context.resources.configuration.locales
        // Default values/ is Russian with no values-ru/, so a multi-locale list like [ru-RU, en-US]
        // would fall through to values-en/ unless narrowed to [ru].
        if (!locales.isEmpty && locales[0].language == locale.language && (tag != RUSSIAN || locales.size() == 1)) {
            return context
        }
        val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
        return context.createConfigurationContext(config)
    }
}
