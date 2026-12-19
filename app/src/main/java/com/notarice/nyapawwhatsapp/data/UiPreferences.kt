package com.notarice.nyapawwhatsapp.data

import android.content.Context
import java.util.Locale

/** App-wide appearance override. The default keeps following the system theme. */
enum class AppearanceMode {
    SYSTEM,
    LIGHT,
    DARK;

    fun resolveDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

/**
 * App-wide language setting. SYSTEM follows the device, mapping Indonesian
 * locales to Indonesian and every other locale to English.
 */
enum class AppLanguage(val locale: Locale?) {
    SYSTEM(null),
    ENGLISH(Locale.ENGLISH),
    INDONESIAN(Locale("id", "ID"));

    companion object {
        fun fromLocale(locale: Locale?): AppLanguage {
            val language = locale?.language
            return if (language.equals("in", ignoreCase = true) ||
                language.equals("id", ignoreCase = true)
            ) {
                INDONESIAN
            } else {
                ENGLISH
            }
        }
    }

    /** Resolves the follow-system mode at the activity boundary, never in resources. */
    fun resolve(locale: Locale?): AppLanguage = when (this) {
        SYSTEM -> fromLocale(locale)
        else -> this
    }
}

data class UiPreferences(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
)

/** Persists the small set of appearance/language choices exposed in the Home controls. */
class UiPreferencesStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun load(): UiPreferences = UiPreferences(
        appearanceMode = readEnum(KEY_APPEARANCE, AppearanceMode.SYSTEM),
        appLanguage = readEnum(KEY_LANGUAGE, AppLanguage.SYSTEM),
    )

    fun setAppearanceMode(mode: AppearanceMode) {
        preferences.edit().putString(KEY_APPEARANCE, mode.name).apply()
    }

    fun setAppLanguage(language: AppLanguage) {
        preferences.edit().putString(KEY_LANGUAGE, language.name).apply()
    }

    private inline fun <reified T : Enum<T>> readEnum(key: String, default: T): T =
        preferences.getString(key, null)
            ?.let { stored ->
                enumValues<T>().firstOrNull { it.name.equals(stored, ignoreCase = true) }
            }
            ?: default

    private companion object {
        const val FILE_NAME = "ui_preferences"
        const val KEY_APPEARANCE = "appearance_mode"
        const val KEY_LANGUAGE = "app_language"
    }
}
