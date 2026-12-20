package com.example.ftmstreadmill.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class Settings(
    val lastDevice: DeviceInfo? = null,
    val useImperialUnits: Boolean = defaultImperial(),
    val autoReconnect: Boolean = true,
    val workout: WorkoutSettings = WorkoutSettings(),
    val theme: ThemeSettings = ThemeSettings(),
    val shortcuts: Shortcuts = Shortcuts(),
    /** The user said "Not now" to the notification permission card. */
    val notificationPromptDismissed: Boolean = false,
    /** The run screen opens in glanceable mode. */
    val runGlanceable: Boolean = false,
    /** Workouts per week the History tab's ring counts toward. */
    val weeklyGoal: Int = DEFAULT_WEEKLY_GOAL,
    /** The finished program whose finish the Today card has already shown. */
    val programFinishSeen: Long? = null,
    /** Run-day reminders for programs; off silences them all without changing each program's time. */
    val programReminders: Boolean = true,
)

const val DEFAULT_WEEKLY_GOAL = 3

/**
 * One-tap speed and incline values. Speeds are kept per unit system, in that system's own numbers, so switching
 * units never turns 3 mph into 4.8 km/h.
 */
data class Shortcuts(
    val speedsMph: List<Double> = DEFAULT_MPH,
    val speedsKmh: List<Double> = DEFAULT_KMH,
    val inclines: List<Double> = DEFAULT_INCLINES,
) {
    /** Speed shortcuts in the display unit. */
    fun speeds(imperial: Boolean): List<Double> = if (imperial) speedsMph else speedsKmh

    companion object {
        const val COUNT = 4
        val DEFAULT_MPH = listOf(2.0, 3.0, 4.0, 6.0)
        val DEFAULT_KMH = listOf(3.0, 5.0, 8.0, 10.0)
        val DEFAULT_INCLINES = listOf(0.0, 2.0, 5.0, 10.0)

        /** "2,3,4,6" ↔ list; anything malformed falls back to [default]. */
        fun decode(text: String?, default: List<Double>): List<Double> =
            text?.split(',')?.mapNotNull { it.trim().toDoubleOrNull() }?.takeIf { it.size == COUNT } ?: default

        fun encode(values: List<Double>): String = values.joinToString(",")
    }
}

/** A default warmup or cooldown. Speed is stored in km/h like all data-layer speeds. */
data class SegmentDefaults(val durationSec: Int, val speedKmh: Double, val inclinePercent: Double)

data class WorkoutSettings(
    val warmup: SegmentDefaults = DEFAULT_WARMUP,
    val cooldown: SegmentDefaults = DEFAULT_WARMUP,
    val cueSound: Boolean = true,
    val cueVoice: Boolean = true,
    val cueVibrate: Boolean = true,
    val healthConnectAutoExport: Boolean = false,
) {
    companion object {
        /** 2 mph, 0 %, 5 minutes. */
        val DEFAULT_WARMUP = SegmentDefaults(durationSec = 300, speedKmh = 2 * 1.609344, inclinePercent = 0.0)
    }
}

/** Imperial by default only in locales that use miles on the road. */
internal fun defaultImperial(): Boolean = Locale.getDefault().country in setOf("US", "GB", "LR", "MM")

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<Settings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val address = prefs[LAST_DEVICE_ADDRESS]
            Settings(
                lastDevice = address?.let { DeviceInfo(it, prefs[LAST_DEVICE_NAME]) },
                useImperialUnits = prefs[USE_IMPERIAL] ?: defaultImperial(),
                autoReconnect = prefs[AUTO_RECONNECT] ?: true,
                workout = WorkoutSettings(
                    warmup = prefs.segmentDefaults(WARMUP_SEC, WARMUP_SPEED, WARMUP_INCLINE),
                    cooldown = prefs.segmentDefaults(COOLDOWN_SEC, COOLDOWN_SPEED, COOLDOWN_INCLINE),
                    cueSound = prefs[CUE_SOUND] ?: true,
                    cueVoice = prefs[CUE_VOICE] ?: true,
                    cueVibrate = prefs[CUE_VIBRATE] ?: true,
                    healthConnectAutoExport = prefs[HEALTH_CONNECT_AUTO] ?: false,
                ),
                theme = ThemeSettings(
                    presetId = prefs[THEME_PRESET] ?: ThemeSettings.PRESET_DECK,
                    custom = ThemeColors(
                        primary = prefs[THEME_CUSTOM_PRIMARY] ?: ThemeSettings.DEFAULT_CUSTOM.primary,
                        secondary = prefs[THEME_CUSTOM_SECONDARY] ?: ThemeSettings.DEFAULT_CUSTOM.secondary,
                    ),
                    darkMode = prefs[THEME_DARK_MODE]?.let { name -> DarkMode.entries.firstOrNull { it.name == name } }
                        ?: DarkMode.SYSTEM,
                ),
                shortcuts = Shortcuts(
                    speedsMph = Shortcuts.decode(prefs[SHORTCUTS_MPH], Shortcuts.DEFAULT_MPH),
                    speedsKmh = Shortcuts.decode(prefs[SHORTCUTS_KMH], Shortcuts.DEFAULT_KMH),
                    inclines = Shortcuts.decode(prefs[SHORTCUTS_INCLINE], Shortcuts.DEFAULT_INCLINES),
                ),
                notificationPromptDismissed = prefs[NOTIFICATION_PROMPT_DISMISSED] ?: false,
                runGlanceable = prefs[RUN_GLANCEABLE] ?: false,
                weeklyGoal = prefs[WEEKLY_GOAL] ?: DEFAULT_WEEKLY_GOAL,
                programFinishSeen = prefs[PROGRAM_FINISH_SEEN],
                programReminders = prefs[PROGRAM_REMINDERS] ?: true,
            )
        }

    suspend fun setLastDevice(device: DeviceInfo) {
        dataStore.edit {
            it[LAST_DEVICE_ADDRESS] = device.address
            if (device.name != null) it[LAST_DEVICE_NAME] = device.name else it.remove(LAST_DEVICE_NAME)
        }
    }

    suspend fun clearLastDevice() {
        dataStore.edit {
            it.remove(LAST_DEVICE_ADDRESS)
            it.remove(LAST_DEVICE_NAME)
        }
    }

    suspend fun setUseImperialUnits(value: Boolean) {
        dataStore.edit { it[USE_IMPERIAL] = value }
    }

    suspend fun setAutoReconnect(value: Boolean) {
        dataStore.edit { it[AUTO_RECONNECT] = value }
    }

    suspend fun setWarmupDefaults(value: SegmentDefaults) = setSegmentDefaults(value, WARMUP_SEC, WARMUP_SPEED, WARMUP_INCLINE)

    suspend fun setCooldownDefaults(value: SegmentDefaults) =
        setSegmentDefaults(value, COOLDOWN_SEC, COOLDOWN_SPEED, COOLDOWN_INCLINE)

    suspend fun setCueSound(value: Boolean) {
        dataStore.edit { it[CUE_SOUND] = value }
    }

    suspend fun setCueVoice(value: Boolean) {
        dataStore.edit { it[CUE_VOICE] = value }
    }

    suspend fun setCueVibrate(value: Boolean) {
        dataStore.edit { it[CUE_VIBRATE] = value }
    }

    suspend fun setHealthConnectAutoExport(value: Boolean) {
        dataStore.edit { it[HEALTH_CONNECT_AUTO] = value }
    }

    suspend fun setThemePreset(id: String) {
        dataStore.edit { it[THEME_PRESET] = id }
    }

    /** Saves the custom colors and switches to the custom theme. */
    suspend fun setCustomThemeColors(value: ThemeColors) {
        dataStore.edit {
            it[THEME_CUSTOM_PRIMARY] = value.primary
            it[THEME_CUSTOM_SECONDARY] = value.secondary
            it[THEME_PRESET] = ThemeSettings.PRESET_CUSTOM
        }
    }

    /** Saves speed shortcuts for one unit system, in that system's numbers. */
    suspend fun setSpeedShortcuts(imperial: Boolean, values: List<Double>) {
        require(values.size == Shortcuts.COUNT)
        dataStore.edit { it[if (imperial) SHORTCUTS_MPH else SHORTCUTS_KMH] = Shortcuts.encode(values) }
    }

    suspend fun setInclineShortcuts(values: List<Double>) {
        require(values.size == Shortcuts.COUNT)
        dataStore.edit { it[SHORTCUTS_INCLINE] = Shortcuts.encode(values) }
    }

    suspend fun setWeeklyGoal(value: Int) {
        dataStore.edit { it[WEEKLY_GOAL] = value.coerceIn(1, 14) }
    }

    suspend fun setRunGlanceable(value: Boolean) {
        dataStore.edit { it[RUN_GLANCEABLE] = value }
    }

    suspend fun setProgramReminders(value: Boolean) {
        dataStore.edit { it[PROGRAM_REMINDERS] = value }
    }

    suspend fun setProgramFinishSeen(programId: Long) {
        dataStore.edit { it[PROGRAM_FINISH_SEEN] = programId }
    }

    suspend fun setNotificationPromptDismissed(value: Boolean) {
        dataStore.edit { it[NOTIFICATION_PROMPT_DISMISSED] = value }
    }

    suspend fun setDarkMode(value: DarkMode) {
        dataStore.edit { it[THEME_DARK_MODE] = value.name }
    }

    private suspend fun setSegmentDefaults(
        value: SegmentDefaults,
        sec: Preferences.Key<Int>,
        speed: Preferences.Key<Double>,
        incline: Preferences.Key<Double>,
    ) {
        dataStore.edit {
            it[sec] = value.durationSec
            it[speed] = value.speedKmh
            it[incline] = value.inclinePercent
        }
    }

    private fun Preferences.segmentDefaults(
        sec: Preferences.Key<Int>,
        speed: Preferences.Key<Double>,
        incline: Preferences.Key<Double>,
    ): SegmentDefaults {
        val default = WorkoutSettings.DEFAULT_WARMUP
        return SegmentDefaults(
            durationSec = this[sec] ?: default.durationSec,
            speedKmh = this[speed] ?: default.speedKmh,
            inclinePercent = this[incline] ?: default.inclinePercent,
        )
    }

    private companion object {
        val LAST_DEVICE_ADDRESS = stringPreferencesKey("last_device_address")
        val LAST_DEVICE_NAME = stringPreferencesKey("last_device_name")
        val USE_IMPERIAL = booleanPreferencesKey("use_imperial_units")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val WARMUP_SEC = intPreferencesKey("warmup_sec")
        val WARMUP_SPEED = doublePreferencesKey("warmup_speed_kmh")
        val WARMUP_INCLINE = doublePreferencesKey("warmup_incline")
        val COOLDOWN_SEC = intPreferencesKey("cooldown_sec")
        val COOLDOWN_SPEED = doublePreferencesKey("cooldown_speed_kmh")
        val COOLDOWN_INCLINE = doublePreferencesKey("cooldown_incline")
        val CUE_SOUND = booleanPreferencesKey("cue_sound")
        val CUE_VOICE = booleanPreferencesKey("cue_voice")
        val CUE_VIBRATE = booleanPreferencesKey("cue_vibrate")
        val HEALTH_CONNECT_AUTO = booleanPreferencesKey("health_connect_auto_export")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val THEME_CUSTOM_PRIMARY = longPreferencesKey("theme_custom_primary")
        val THEME_CUSTOM_SECONDARY = longPreferencesKey("theme_custom_secondary")
        val THEME_DARK_MODE = stringPreferencesKey("theme_dark_mode")
        val SHORTCUTS_MPH = stringPreferencesKey("shortcuts_speed_mph")
        val SHORTCUTS_KMH = stringPreferencesKey("shortcuts_speed_kmh")
        val SHORTCUTS_INCLINE = stringPreferencesKey("shortcuts_incline")
        val NOTIFICATION_PROMPT_DISMISSED = booleanPreferencesKey("notification_prompt_dismissed")
        val RUN_GLANCEABLE = booleanPreferencesKey("run_glanceable")
        val WEEKLY_GOAL = intPreferencesKey("weekly_goal")
        val PROGRAM_FINISH_SEEN = longPreferencesKey("program_finish_seen")
        val PROGRAM_REMINDERS = booleanPreferencesKey("program_reminders")
    }
}
