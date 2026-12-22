package com.leonidshutov.purga

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import java.util.Locale

object LanguageManager {
    private const val PREFS_NAME = "app_settings"
    private const val KEY_LANGUAGE = "language"
    const val LANGUAGE_SYSTEM = "system"

    fun getSelectedLanguage(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LANGUAGE, LANGUAGE_SYSTEM) ?: LANGUAGE_SYSTEM
    }

    fun setSelectedLanguage(context: Context, languageCode: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putString(KEY_LANGUAGE, languageCode) }
    }

    /**
     * Wraps [baseContext] with the user's selected locale configuration, or returns [baseContext]
     * unchanged when [LANGUAGE_SYSTEM] is selected.
     */
    fun applyLocale(baseContext: Context): Context {
        val languageCode = getSelectedLanguage(baseContext)
        if (languageCode == LANGUAGE_SYSTEM) {
            return baseContext
        }
        val locale = Locale.forLanguageTag(languageCode)
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(locale)
        return baseContext.createConfigurationContext(config)
    }
}
