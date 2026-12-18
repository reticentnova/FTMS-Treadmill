package com.example.ftmstreadmill.data

import com.example.ftmstreadmill.data.export.CsvWriter
import com.example.ftmstreadmill.data.export.FitWriter
import com.example.ftmstreadmill.data.export.TcxWriter
import com.example.ftmstreadmill.workout.model.EndReason
import com.example.ftmstreadmill.workout.model.Session
import com.example.ftmstreadmill.workout.model.SpeedSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionExportTest {
    private val start = 1_795_000_000_000L

    /** 6 km/h at 2 % for 10 minutes: 1000 m. */
    private val session = Session(
        id = 1, workoutId = null, workoutName = "Hills & <flats>", startedAt = start, endedAt = start + 600_000,
        activeSec = 600, distanceMeters = 1000, kcal = 70, endReason = EndReason.COMPLETED, workout = null,
        segments = emptyList(),
        samples = (0..600 step 10).map { SpeedSample(start + it * 1000L, 6.0, 2.0) },
        healthConnectExported = false,
    )

    @Test
    fun `tcx is metric, escaped and has a trackpoint per sample`() {
        val xml = TcxWriter.write(session)
        assertTrue(xml.startsWith("<?xml"))
        assertTrue(xml, "<DistanceMeters>1000.00</DistanceMeters>" in xml)
        assertTrue("Hills &amp; &lt;flats&gt;" in xml)
        assertEquals(61, Regex("<Trackpoint>").findAll(xml).count())
        assertTrue("<ns3:Speed>1.67</ns3:Speed>" in xml)
    }

    @Test
    fun `csv headers follow the unit setting and never mix`() {
        val imperial = CsvWriter.write(session, imperial = true)
        assertTrue(imperial.startsWith("elapsed_seconds,speed_mph,incline_percent,distance_mi"))
        assertFalse("km" in imperial.lineSequence().first())
        assertTrue(imperial.lines()[1].startsWith("0,3.73,2.0,0.000"))

        val metric = CsvWriter.write(session, imperial = false)
        assertTrue(metric.startsWith("elapsed_seconds,speed_km/h,incline_percent,distance_km"))
        assertTrue(metric.trim().lines().last().startsWith("600,6.00,2.0,1.000"))
    }

    @Test
    fun `fit file has a valid header and CRC`() {
        val fit = FitWriter.write(session)
        assertEquals(14, fit[0].toInt())
        assertEquals(".FIT", String(fit, 8, 4, Charsets.US_ASCII))
        val dataSize = (fit[4].toInt() and 0xFF) or ((fit[5].toInt() and 0xFF) shl 8) or
            ((fit[6].toInt() and 0xFF) shl 16) or ((fit[7].toInt() and 0xFF) shl 24)
        assertEquals("header + data + file CRC", fit.size, 14 + dataSize + 2)
        assertEquals("header CRC checks out", 0, FitWriter.crc(fit.copyOfRange(0, 14)))
        assertEquals("file CRC checks out", 0, FitWriter.crc(fit))
    }
}
