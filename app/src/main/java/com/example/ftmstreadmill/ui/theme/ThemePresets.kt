package com.example.ftmstreadmill.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.ThemeColors
import com.example.ftmstreadmill.data.ThemeSettings

/**
 * A selectable palette: the speed and incline colors, hand-tuned for [dark] and [light] mode (speed is
 * `primary`, incline is `secondary`). Every palette sits on Deck's neutral graphite surfaces, so the data is the
 * most colorful thing on screen. Null pairs mean the wallpaper scheme, which recolors everything.
 */
data class ThemePreset(val id: String, @StringRes val name: Int, val dark: ThemeColors?, val light: ThemeColors?) {
    /** The speed, incline and stop colors for this palette. */
    fun meaning(isDark: Boolean): FtmsColors {
        if (id == ThemeSettings.PRESET_DECK) return if (isDark) DarkFtmsColors else LightFtmsColors
        val pair = (if (isDark) dark else light) ?: return if (isDark) DarkFtmsColors else LightFtmsColors
        val fixed = if (isDark) DarkFtmsColors else LightFtmsColors
        val speed = Color(pair.primary)
        val incline = Color(pair.secondary)
        val ink = if (isDark) Color(0xFF1C2024) else Color.White
        return FtmsColors(
            speed = speed, onSpeed = ink, speedSoft = speed.copy(alpha = if (isDark) 0.16f else 0.11f),
            incline = incline, onIncline = ink, inclineSoft = incline.copy(alpha = if (isDark) 0.17f else 0.12f),
            stop = fixed.stop, onStop = fixed.onStop,
            imageSpeed = dark?.let { Color(it.primary) } ?: speed,
            imageIncline = dark?.let { Color(it.secondary) } ?: incline,
        )
    }
}

object ThemePresets {
    val all = listOf(
        ThemePreset(
            ThemeSettings.PRESET_DECK, R.string.theme_deck,
            dark = ThemeColors(0xFF5AA9FF, 0xFFF2B33D), light = ThemeColors(0xFF1B65B8, 0xFF8F5B00),
        ),
        ThemePreset(ThemeSettings.PRESET_DYNAMIC, R.string.theme_dynamic, null, null),
        ThemePreset("hivis", R.string.theme_hivis, dark = ThemeColors(0xFFC6EB3A, 0xFF3CCFE8), light = ThemeColors(0xFF4B6800, 0xFF006E87)),
        ThemePreset("trail", R.string.theme_trail, dark = ThemeColors(0xFF7FCC83, 0xFFD9B568), light = ThemeColors(0xFF2D6B33, 0xFF735A10)),
        ThemePreset("glacier", R.string.theme_glacier, dark = ThemeColors(0xFF74D7E8, 0xFFB3A0FF), light = ThemeColors(0xFF00677A, 0xFF5841BF)),
        ThemePreset("nightrun", R.string.theme_night_run, dark = ThemeColors(0xFFF27BD3, 0xFF5EE0B5), light = ThemeColors(0xFFA1257E, 0xFF00704F)),
        ThemePreset("chalk", R.string.theme_chalk, dark = ThemeColors(0xFFEEF0F2, 0xFF8F99A4), light = ThemeColors(0xFF1C2024, 0xFF5E6771)),
    )

    /** The preset for [theme]; unknown ids (including retired presets) fall back to Deck. */
    fun presetFor(theme: ThemeSettings): ThemePreset = all.firstOrNull { it.id == theme.presetId } ?: all.first()

    /** True when [theme] recolors everything from the wallpaper. */
    fun isWallpaper(theme: ThemeSettings): Boolean = theme.presetId == ThemeSettings.PRESET_DYNAMIC

    /** Swatch choices offered when building a custom palette. */
    val palette = listOf(
        0xFFD32F2F, 0xFFC2185B, 0xFF7B1FA2, 0xFF512DA8,
        0xFF303F9F, 0xFF1976D2, 0xFF0288D1, 0xFF0097A7,
        0xFF00796B, 0xFF388E3C, 0xFF689F38, 0xFFAFB42B,
        0xFFFBC02D, 0xFFFFA000, 0xFFF57C00, 0xFF5D4037,
    )
}
