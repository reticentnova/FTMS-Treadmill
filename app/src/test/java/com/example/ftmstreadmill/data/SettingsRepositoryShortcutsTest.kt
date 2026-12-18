package com.example.ftmstreadmill.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryShortcutsTest {
    private val dataStore = InMemoryPreferencesDataStore()
    private val repository = SettingsRepository(dataStore)

    private suspend fun shortcuts() = repository.settings.first().shortcuts

    @Test
    fun defaultsAreRoundNumbersInEachUnitSystem() = runTest {
        assertEquals(listOf(2.0, 3.0, 4.0, 6.0), shortcuts().speeds(imperial = true))
        assertEquals(listOf(3.0, 5.0, 8.0, 10.0), shortcuts().speeds(imperial = false))
        assertEquals(listOf(0.0, 2.0, 5.0, 10.0), shortcuts().inclines)
    }

    @Test
    fun speedShortcutsAreKeptPerUnitSystem() = runTest {
        repository.setSpeedShortcuts(imperial = true, listOf(2.5, 3.5, 4.5, 7.0))

        assertEquals(listOf(2.5, 3.5, 4.5, 7.0), shortcuts().speedsMph)
        assertEquals(Shortcuts.DEFAULT_KMH, shortcuts().speedsKmh)
    }

    @Test
    fun inclineShortcutsRoundTrip() = runTest {
        repository.setInclineShortcuts(listOf(1.0, 3.0, 6.0, 12.0))
        assertEquals(listOf(1.0, 3.0, 6.0, 12.0), shortcuts().inclines)
    }

    @Test
    fun malformedStoredValuesFallBackToDefaults() = runTest {
        dataStore.edit {
            it[stringPreferencesKey("shortcuts_speed_mph")] = "2,three,4"
            it[stringPreferencesKey("shortcuts_incline")] = "1,2,3"
        }
        assertEquals(Shortcuts.DEFAULT_MPH, shortcuts().speedsMph)
        assertEquals(Shortcuts.DEFAULT_INCLINES, shortcuts().inclines)
    }

    @Test
    fun notificationPromptDismissal() = runTest {
        assertFalse(repository.settings.first().notificationPromptDismissed)
        repository.setNotificationPromptDismissed(true)
        assertTrue(repository.settings.first().notificationPromptDismissed)
    }
}
