package com.notarice.nyapawwhatsapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class UiPreferencesTest {
    @Test
    fun appearanceModeResolvesSystemAndExplicitOverrides() {
        assertFalse(AppearanceMode.SYSTEM.resolveDark(systemDark = false))
        assertTrue(AppearanceMode.SYSTEM.resolveDark(systemDark = true))
        assertFalse(AppearanceMode.LIGHT.resolveDark(systemDark = true))
        assertTrue(AppearanceMode.DARK.resolveDark(systemDark = false))
    }

    @Test
    fun languageRecognizesLegacyAndModernIndonesianCodes() {
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromLocale(Locale("in", "ID")))
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromLocale(Locale("id", "ID")))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLocale(Locale.ENGLISH))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLocale(Locale.FRENCH))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLocale(null))
    }

    @Test
    fun explicitLanguageLocalesAreStable() {
        assertNull(AppLanguage.SYSTEM.locale)
        assertEquals(Locale.ENGLISH, AppLanguage.ENGLISH.locale)
        assertEquals("id", AppLanguage.INDONESIAN.locale?.language)
        assertEquals(
            AppLanguage.INDONESIAN,
            AppLanguage.fromLocale(AppLanguage.INDONESIAN.locale),
        )
    }

    @Test
    fun systemLanguageDefaultsToIndonesianOrEnglishAndExplicitChoicesWin() {
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.SYSTEM.resolve(Locale("id", "ID")))
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.SYSTEM.resolve(Locale("in", "ID")))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.SYSTEM.resolve(Locale.ENGLISH))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.SYSTEM.resolve(Locale.FRENCH))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.SYSTEM.resolve(null))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.ENGLISH.resolve(Locale("id", "ID")))
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.INDONESIAN.resolve(Locale.ENGLISH))
    }

    @Test
    fun defaultsFollowSystemThemeAndLanguage() {
        val preferences = UiPreferences()
        assertEquals(AppearanceMode.SYSTEM, preferences.appearanceMode)
        assertEquals(AppLanguage.SYSTEM, preferences.appLanguage)
    }
}
