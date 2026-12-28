package com.example.ftmstreadmill.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.example.ftmstreadmill.data.DarkMode
import com.example.ftmstreadmill.data.ThemeColors
import com.example.ftmstreadmill.data.ThemeSettings
import com.materialkolor.rememberDynamicColorScheme

/**
 * Material 3 theme. Every palette, including custom ones, sits on Deck's neutral graphite surfaces and only sets
 * the speed and incline colors in [LocalFtmsColors]. Wallpaper is the exception: it uses dynamic color for
 * everything, with speed and incline taken from its primary and tertiary. Stop red is the same in every theme.
 */
@Composable
fun FtmsTheme(theme: ThemeSettings = ThemeSettings(), content: @Composable () -> Unit) {
    val dark = theme.isDark()
    val wallpaper = ThemePresets.isWallpaper(theme)
    val scheme = if (wallpaper) rememberColorScheme(null, dark) else deckColorScheme(dark)
    val meaning = when {
        wallpaper -> remember(scheme, dark) { meaningColors(scheme.primary.toArgb(), scheme.tertiary.toArgb(), dark) }
        theme.presetId == ThemeSettings.PRESET_CUSTOM -> remember(theme.custom, dark) {
            meaningColors(theme.custom.primary.toInt(), theme.custom.secondary.toInt(), dark)
        }
        else -> ThemePresets.presetFor(theme).meaning(dark)
    }
    CompositionLocalProvider(LocalFtmsColors provides meaning) {
        MaterialTheme(colorScheme = scheme, typography = FtmsTypography, shapes = FtmsShapes, content = content)
    }
}

@Composable
fun ThemeSettings.isDark(): Boolean = when (darkMode) {
    DarkMode.SYSTEM -> isSystemInDarkTheme()
    DarkMode.LIGHT -> false
    DarkMode.DARK -> true
}

/** The scheme for [colors], or the wallpaper scheme when null. */
@Composable
fun rememberColorScheme(colors: ThemeColors?, dark: Boolean): ColorScheme {
    if (colors == null) {
        val context = LocalContext.current
        return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    return rememberDynamicColorScheme(primary = Color(colors.primary), secondary = Color(colors.secondary), isDark = dark)
}

/**
 * Deck: the dark rubber of the belt, raised deck surfaces and chalk-white text. Primary and tertiary are chalk (or
 * belt in light mode) so the speed, incline and stop colors stay the only hues on screen, whichever palette is on.
 *
 * Material picks text colors by matching the background color, checking surfaceVariant before the surface containers.
 * So surfaceVariant must not share a color with a container that cards use, or their text turns secondary gray.
 */
fun deckColorScheme(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(0xFFEEF0F2), onPrimary = Color(0xFF1C2024),
        primaryContainer = Color(0xFF353B42), onPrimaryContainer = Color(0xFFEEF0F2),
        secondary = Color(0xFFA4ACB5), onSecondary = Color(0xFF1C2024),
        secondaryContainer = Color(0xFF353B42), onSecondaryContainer = Color(0xFFEEF0F2),
        tertiary = Color(0xFFEEF0F2), onTertiary = Color(0xFF1C2024),
        tertiaryContainer = Color(0xFF3D444C), onTertiaryContainer = Color(0xFFEEF0F2),
        background = Color(0xFF1C2024), onBackground = Color(0xFFEEF0F2),
        surface = Color(0xFF1C2024), onSurface = Color(0xFFEEF0F2),
        surfaceVariant = Color(0xFF353B42), onSurfaceVariant = Color(0xFFA4ACB5),
        surfaceContainerLowest = Color(0xFF16191C), surfaceContainerLow = Color(0xFF22262B),
        surfaceContainer = Color(0xFF2A2F35), surfaceContainerHigh = Color(0xFF30363C),
        surfaceContainerHighest = Color(0xFF353B42),
        surfaceBright = Color(0xFF3D444C), surfaceDim = Color(0xFF1C2024),
        outline = Color(0xFF5B636C), outlineVariant = Color(0xFF3D444C),
        error = Color(0xFFFF8A80), onError = Color(0xFF3B0907),
        errorContainer = Color(0xFF5C1712), onErrorContainer = Color(0xFFFFDAD6),
        inverseSurface = Color(0xFFEEF0F2), inverseOnSurface = Color(0xFF1C2024), inversePrimary = Color(0xFF353B42),
        scrim = Color.Black,
    )
} else {
    lightColorScheme(
        primary = Color(0xFF1C2024), onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE0E4E8), onPrimaryContainer = Color(0xFF1C2024),
        secondary = Color(0xFF525A64), onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE0E4E8), onSecondaryContainer = Color(0xFF1C2024),
        tertiary = Color(0xFF1C2024), onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD5DADF), onTertiaryContainer = Color(0xFF1C2024),
        background = Color(0xFFECEEF0), onBackground = Color(0xFF1C2024),
        surface = Color(0xFFECEEF0), onSurface = Color(0xFF1C2024),
        surfaceVariant = Color(0xFFE0E4E8), onSurfaceVariant = Color(0xFF525A64),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF5F6F7),
        surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFF0F2F4),
        surfaceContainerHighest = Color(0xFFE0E4E8),
        surfaceBright = Color(0xFFFFFFFF), surfaceDim = Color(0xFFDCE0E4),
        outline = Color(0xFF8A929B), outlineVariant = Color(0xFFCCD2D8),
        error = Color(0xFFB3261E), onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B),
        inverseSurface = Color(0xFF1C2024), inverseOnSurface = Color(0xFFEEF0F2), inversePrimary = Color(0xFFEEF0F2),
        scrim = Color.Black,
    )
}
