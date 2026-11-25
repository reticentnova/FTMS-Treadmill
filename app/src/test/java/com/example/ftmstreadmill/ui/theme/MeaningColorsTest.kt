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

    @Test fun everyPresetKeepsSpeedAndInclineApartFromStopAndEachOther() {
        ThemePresets.all.mapNotNull { it.colors }.forEach { seeds ->
            listOf(true, false).forEach { dark ->
                val c = meaningColors(seeds.primary.toInt(), seeds.secondary.toInt(), dark)
                val stop = hue(c.stop)
                assertTrue("speed near stop for $seeds", distance(hue(c.speed), stop) >= 30.0)
                assertTrue("incline near stop for $seeds", distance(hue(c.incline), stop) >= 30.0)
                assertTrue("speed and incline alike for $seeds", distance(hue(c.speed), hue(c.incline)) >= 30.0)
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
