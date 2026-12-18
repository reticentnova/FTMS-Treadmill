package com.example.ftmstreadmill.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.ftmstreadmill.ui.settings.parseHex
import com.example.ftmstreadmill.ui.theme.ThemePresets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsRepositoryThemeTest {
    private val dataStore = InMemoryPreferencesDataStore()
    private val repository = SettingsRepository(dataStore)

    private suspend fun theme() = repository.settings.first().theme

    @Test
    fun defaultsToDeckThemeFollowingSystem() = runTest {
        assertEquals(ThemeSettings(), theme())
        assertEquals(ThemeSettings.PRESET_DECK, theme().presetId)
        assertEquals(ThemeSettings.PRESET_DECK, ThemePresets.presetFor(theme()).id)
        assertFalse(ThemePresets.isWallpaper(theme()))
    }

    @Test
    fun wallpaperIsWallpaper() = runTest {
        repository.setThemePreset(ThemeSettings.PRESET_DYNAMIC)
        assertTrue(ThemePresets.isWallpaper(theme()))
    }

    @Test
    fun presetAndDarkModeRoundTrip() = runTest {
        repository.setThemePreset("trail")
        repository.setDarkMode(DarkMode.DARK)

        assertEquals("trail", theme().presetId)
        assertEquals(DarkMode.DARK, theme().darkMode)
        assertEquals("trail", ThemePresets.presetFor(theme()).id)
    }

    @Test
    fun savingCustomColorsSelectsCustomTheme() = runTest {
        val colors = ThemeColors(primary = 0xFF123456, secondary = 0xFFABCDEF)
        repository.setCustomThemeColors(colors)

        assertEquals(ThemeSettings.PRESET_CUSTOM, theme().presetId)
        assertEquals(colors, theme().custom)
    }

    @Test
    fun unknownStoredValuesFallBack() = runTest {
        dataStore.edit {
            it[stringPreferencesKey("theme_dark_mode")] = "SEPIA"
            it[stringPreferencesKey("theme_preset")] = "removed_preset"
        }

        assertEquals(DarkMode.SYSTEM, theme().darkMode)
        assertEquals(ThemeSettings.PRESET_DECK, ThemePresets.presetFor(theme()).id)
    }

    @Test
    fun retiredPresetsFallBackToDeck() = runTest {
        repository.setThemePreset("forest")
        assertEquals(ThemeSettings.PRESET_DECK, ThemePresets.presetFor(theme()).id)
    }

    @Test
    fun parsesHexColors() {
        assertEquals(0xFF1E88E5, parseHex("#1e88e5"))
        assertEquals(0xFF1E88E5, parseHex("1E88E5"))
        assertNull(parseHex("#1E88E"))
        assertNull(parseHex("#GGGGGG"))
    }
}
