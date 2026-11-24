package com.example.ftmstreadmill.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Colors that carry meaning and stay the same in every theme: speed is always blue, incline always amber, and
 * safety red is kept for stopping the belt and deleting.
 */
@Immutable
data class FtmsColors(
    val speed: Color,
    val onSpeed: Color,
    val speedSoft: Color,
    val incline: Color,
    val onIncline: Color,
    val inclineSoft: Color,
    val stop: Color,
    val onStop: Color,
)

val DarkFtmsColors = FtmsColors(
    speed = Color(0xFF5AA9FF), onSpeed = Color(0xFF0B2440), speedSoft = Color(0x295AA9FF),
    incline = Color(0xFFF2B33D), onIncline = Color(0xFF3A2700), inclineSoft = Color(0x2BF2B33D),
    stop = Color(0xFFE8392F), onStop = Color.White,
)

val LightFtmsColors = FtmsColors(
    speed = Color(0xFF1B65B8), onSpeed = Color.White, speedSoft = Color(0x1C1B65B8),
    incline = Color(0xFF8F5B00), onIncline = Color.White, inclineSoft = Color(0x1F8F5B00),
    stop = Color(0xFFD02C23), onStop = Color.White,
)

val LocalFtmsColors = staticCompositionLocalOf { DarkFtmsColors }

/** Shorthand for the app's fixed meaning colors: `Ftms.colors.speed`. */
object Ftms {
    val colors: FtmsColors
        @Composable @ReadOnlyComposable get() = LocalFtmsColors.current
}
