package com.example.ftmstreadmill.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import kotlin.math.abs
import kotlin.math.max

/**
 * Colors that carry meaning. Speed and incline take the chosen palette's two colors (blue and amber in Deck);
 * safety red is the same in every theme and kept for stopping the belt and deleting, so speed and incline are
 * moved away from it. [imageSpeed] and [imageIncline] are the dark-mode versions, for the shareable summary
 * image, which always has a dark background.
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
    val imageSpeed: Color = speed,
    val imageIncline: Color = incline,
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
    imageSpeed = DarkFtmsColors.speed, imageIncline = DarkFtmsColors.incline,
)

/**
 * Speed and incline colors from a palette's two colors ([speedSeed] and [inclineSeed], ARGB), keeping each hue but
 * setting the lightness for readable text on the [dark] or light background. A hue too close to the stop red is
 * turned away from it, and incline is turned away from speed if the two would look alike.
 */
fun meaningColors(speedSeed: Int, inclineSeed: Int, dark: Boolean): FtmsColors {
    val fixed = if (dark) DarkFtmsColors else LightFtmsColors
    val stopHue = Hct.fromInt(DarkFtmsColors.stop.toArgb()).hue
    val speed = awayFrom(Hct.fromInt(speedSeed), stopHue, MIN_STOP_DISTANCE)
    val incline = awayFrom(awayFrom(Hct.fromInt(inclineSeed), speed.hue, MIN_PAIR_DISTANCE), stopHue, MIN_STOP_DISTANCE)
    fun ink(h: Hct, darkMode: Boolean) = Color(h.withChroma(max(h.chroma, MIN_CHROMA)).withTone(if (darkMode) 72.0 else 42.0).toInt())
    fun on(h: Hct) = if (dark) Color(h.withChroma(max(h.chroma, MIN_CHROMA)).withTone(15.0).toInt()) else Color.White
    val sp = ink(speed, dark)
    val inc = ink(incline, dark)
    return FtmsColors(
        speed = sp, onSpeed = on(speed), speedSoft = sp.copy(alpha = if (dark) 0.16f else 0.11f),
        incline = inc, onIncline = on(incline), inclineSoft = inc.copy(alpha = if (dark) 0.17f else 0.12f),
        stop = fixed.stop, onStop = fixed.onStop,
        imageSpeed = ink(speed, true), imageIncline = ink(incline, true),
    )
}

/** [h] turned so its hue is at least [distance] degrees from [hue], toward the side it already leans. */
private fun awayFrom(h: Hct, hue: Double, distance: Double): Hct {
    val diff = ((h.hue - hue + 540.0) % 360.0) - 180.0 // -180..180
    if (abs(diff) >= distance) return h
    val side = if (diff > 5.0) 1.0 else -1.0
    return h.withHue((hue + side * distance + 360.0) % 360.0)
}

private const val MIN_STOP_DISTANCE = 35.0
private const val MIN_PAIR_DISTANCE = 40.0
private const val MIN_CHROMA = 36.0

val LocalFtmsColors = staticCompositionLocalOf { DarkFtmsColors }

/** Shorthand for the app's fixed meaning colors: `Ftms.colors.speed`. */
object Ftms {
    val colors: FtmsColors
        @Composable @ReadOnlyComposable get() = LocalFtmsColors.current
}
