package com.example.ftmstreadmill.ui.theme

import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MeaningColorsTest {
    private fun hue(c: androidx.compose.ui.graphics.Color) = Hct.fromInt(c.toArgb()).hue
    private fun tone(c: androidx.compose.ui.graphics.Color) = Hct.fromInt(c.toArgb()).tone
    private fun distance(a: Double, b: Double) = abs(((a - b + 540.0) % 360.0) - 180.0)

    private fun lum(c: androidx.compose.ui.graphics.Color): Double {
        fun ch(v: Float) = if (v <= 0.03928f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }
    private fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val (x, y) = listOf(lum(a), lum(b)).sortedDescending()
        return (x + 0.05) / (y + 0.05)
    }

    @Test fun everyPresetIsReadableOnPageAndTiles() {
        ThemePresets.all.filter { it.dark != null }.forEach { preset ->
            listOf(true, false).forEach { dark ->
                val c = preset.meaning(dark)
                val surfaces = deckColorScheme(dark).let { listOf(it.surface, it.surfaceContainer) }
                surfaces.forEach { bg ->
                    assertTrue("${preset.id} speed dark=$dark", contrast(c.speed, bg) >= 4.5)
                    assertTrue("${preset.id} incline dark=$dark", contrast(c.incline, bg) >= 4.5)
                }
            }
        }
    }

    @Test fun everyColoredPresetStaysClearOfStop() {
        ThemePresets.all.filter { it.dark != null && it.id != "chalk" }.forEach { preset ->
            listOf(true, false).forEach { dark ->
                val c = preset.meaning(dark)
                assertTrue("${preset.id} speed near stop", distance(hue(c.speed), hue(c.stop)) >= 30.0)
                assertTrue("${preset.id} incline near stop", distance(hue(c.incline), hue(c.stop)) >= 30.0)
            }
        }
    }

    @Test fun customColorsStayApartFromStopAndEachOther() {
        ThemePresets.palette.forEach { a ->
            ThemePresets.palette.forEach { b ->
                val c = meaningColors(a.toInt(), b.toInt(), dark = true)
                assertTrue(distance(hue(c.speed), hue(c.stop)) >= 30.0)
                assertTrue(distance(hue(c.incline), hue(c.stop)) >= 30.0)
            }
        }
    }

    @Test fun keepsTheSeedHueWhenItIsClearOfStop() {
        val ocean = meaningColors(0xFF1565C0.toInt(), 0xFF00838F.toInt(), dark = false)
        assertEquals(Hct.fromInt(0xFF1565C0.toInt()).hue, hue(ocean.speed), 2.0)
    }

    @Test fun lighterInDarkModeAndDarkerInLight() {
        val dark = meaningColors(0xFF2E7D32.toInt(), 0xFF9E9D24.toInt(), dark = true)
        val light = meaningColors(0xFF2E7D32.toInt(), 0xFF9E9D24.toInt(), dark = false)
        assertTrue(tone(dark.speed) > 65 && tone(light.speed) < 50)
        assertEquals(dark.speed, light.imageSpeed)
    }

    @Test fun stopStaysTheSafetyRed() {
        assertEquals(DarkFtmsColors.stop, meaningColors(0xFFC62828.toInt(), 0xFFFFB300.toInt(), dark = true).stop)
    }
}
