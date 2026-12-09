package com.cyberlab.app.core

import android.content.Context
import com.cyberlab.app.i18n.Lang

/** Two cohesive skins: pure obsidian, or the brighter neon-cyan variant. */
enum class ThemeMode { VOID, NEON }

/** Language + theme, both applied instantly and remembered across restarts. */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("yousf-cyber", Context.MODE_PRIVATE)

    fun loadLang(): Lang {
        val raw = prefs.getString(KEY_LANG, Lang.EN.name) ?: Lang.EN.name
        return runCatching { Lang.valueOf(raw) }.getOrDefault(Lang.EN)
    }

    fun saveLang(lang: Lang) {
        prefs.edit().putString(KEY_LANG, lang.name).apply()
    }

    fun loadTheme(): ThemeMode {
        val raw = prefs.getString(KEY_THEME, ThemeMode.VOID.name) ?: ThemeMode.VOID.name
        return runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.VOID)
    }

    fun saveTheme(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    private companion object {
        const val KEY_LANG = "lang"
        const val KEY_THEME = "theme"
    }
}
