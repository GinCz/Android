package com.gincz.ginlauncher

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import java.util.Locale

object LanguageManager {
    const val PREFS_NAME = "gin_launcher_prefs"
    const val KEY_LANGUAGE = "app_language"

    const val LANG_EN = "en"
    const val LANG_RU = "ru"
    const val LANG_CS = "cs"

    val supportedCodes = arrayOf(LANG_EN, LANG_RU, LANG_CS)

    fun getLanguage(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_LANGUAGE, LANG_EN) ?: LANG_EN
        return if (saved in supportedCodes) saved else LANG_EN
    }

    fun setLanguage(context: Context, languageCode: String) {
        val validCode = if (languageCode in supportedCodes) languageCode else LANG_EN
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, validCode)
            .commit()
    }

    fun getLocale(languageCode: String): Locale {
        return when (languageCode) {
            LANG_RU -> Locale("ru", "RU")
            LANG_CS -> Locale("cs", "CZ")
            else -> Locale("en", "US")
        }
    }

    fun getDisplayName(languageCode: String): String {
        return when (languageCode) {
            LANG_RU -> "Русский"
            LANG_CS -> "Čeština"
            else -> "English"
        }
    }

    fun getDisplayNames(): Array<String> {
        return supportedCodes.map { getDisplayName(it) }.toTypedArray()
    }

    fun wrapContext(base: Context): Context {
        val langCode = getLanguage(base)
        val locale = getLocale(langCode)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }
}
