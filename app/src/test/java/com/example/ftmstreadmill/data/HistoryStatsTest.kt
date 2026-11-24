package com.example.ftmstreadmill.data

import com.example.ftmstreadmill.workout.model.EndReason
import com.example.ftmstreadmill.workout.model.Session
import com.example.ftmstreadmill.workout.model.SpeedSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class HistoryStatsTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 11, 24) // a Tuesday

    private fun at(date: LocalDate) = date.atTime(7, 0).toInstant(zone).toEpochMilli()

    private fun session(id: Long, date: LocalDate, sec: Int = 1800, meters: Int? = 3000, samples: List<SpeedSample> = emptyList()) =
        Session(id, null, "Run", at(date), at(date) + sec * 1000L, sec, meters, null, EndReason.COMPLETED, null, emptyList(), samples, false)

    /** Constant speed and incline, one sample every 10 s for [seconds]. */
    private fun steady(kmh: Double, incline: Double, seconds: Int, from: Long = 0) =
        (0..seconds step 10).map { SpeedSample(from + it * 1000L, kmh, incline) }

    @Test
    fun `weekly totals end with this week`() {
        val sessions = listOf(
            session(1, today, sec = 600, meters = 1000),
            session(2, today.minusDays(1), sec = 1200, meters = 2000), // Monday, same week
            session(3, today.minusDays(7), sec = 900, meters = 1500),
        )
        val weeks = HistoryStats.totals(sessions, Period.WEEK, today, zone, count = 3)
        assertEquals(LocalDate.of(2026, 11, 23), weeks.last().start)
        assertEquals(listOf(0, 1, 2), weeks.map { it.sessions })
        assertEquals(3000, weeks.last().distanceMeters)
        assertEquals(1800, weeks.last().activeSec)
    }

    @Test
    fun `monthly totals`() {
        val months = HistoryStats.totals(listOf(session(1, LocalDate.of(2026, 10, 30))), Period.MONTH, today, zone, count = 2)
        assertEquals(listOf(1, 0), months.map { it.sessions })
        assertEquals(LocalDate.of(2026, 10, 1), months.first().start)
    }

    @Test
    fun `streak counts back and an empty current week doesn't break it`() {
        val weeks = listOf(7L, 14L, 28L).map { session(it, today.minusDays(it)) }
        assertEquals("last week and the one before; three weeks ago is a gap", 2, HistoryStats.weekStreak(weeks, today, zone))
        assertEquals(3, HistoryStats.weekStreak(weeks + session(1, today), today, zone))
        assertEquals(0, HistoryStats.weekStreak(emptyList(), today, zone))
    }

    @Test
    fun `elevation gain from speed and incline`() {
        // 6 km/h for 600 s = 1000 m at 10 % = 100 m climbed.
        assertEquals(100.0, HistoryStats.elevationGainMeters(steady(6.0, 10.0, 600)), 0.5)
        assertEquals(0.0, HistoryStats.elevationGainMeters(steady(6.0, -2.0, 600)), 0.001)
    }

    @Test
    fun `pauses are not counted`() {
        val first = steady(6.0, 0.0, 300)
        val second = steady(6.0, 0.0, 300, from = first.last().time + 600_000)
        val splits = HistoryStats.splits(first + second, 1000.0)
        assertEquals(1, splits.size)
        assertEquals(600.0, splits.single().seconds, 1.0)
    }

    @Test
    fun `splits with a partial last split`() {
        // 6 km/h for 1500 s = 2500 m: two full kilometers of 600 s and 500 m in 300 s.
        val splits = HistoryStats.splits(steady(6.0, 0.0, 1500), 1000.0)
        assertEquals(3, splits.size)
        assertEquals(600.0, splits[0].seconds, 1.0)
        assertEquals(600.0, splits[1].seconds, 1.0)
        assertEquals(500.0, splits[2].meters, 1.0)
        assertEquals(300.0, splits[2].seconds, 1.0)
    }

    @Test
    fun `fastest window finds the quickest stretch`() {
        // 10 minutes at 6 km/h, then 10 minutes at 12 km/h: the fastest km is the 12 km/h part, 300 s.
        val slow = steady(6.0, 0.0, 600)
        val fast = (10..600 step 10).map { SpeedSample(slow.last().time + it * 1000L, 12.0, 0.0) }
        val samples = slow.dropLast(1) + SpeedSample(slow.last().time, 12.0, 0.0) + fast
        assertEquals(300.0, HistoryStats.fastest(samples, 1000.0)!!, 2.0)
        assertNull(HistoryStats.fastest(steady(6.0, 0.0, 60), 1000.0))
    }

    @Test
    fun `records use one unit system`() {
        assertEquals(listOf(1609.344, 3 * 1609.344), HistoryStats.recordDistances(imperial = true))
        assertEquals(listOf(1000.0, 5000.0), HistoryStats.recordDistances(imperial = false))
        val records = HistoryStats.records(
            listOf(session(1, today, sec = 1800, meters = 3000, samples = steady(6.0, 0.0, 1800)), session(2, today, sec = 2700, meters = 2000)),
            imperial = false,
        )
        assertEquals(2L, records.longest!!.sessionId)
        assertEquals(1L, records.farthest!!.sessionId)
        assertEquals(600.0, records.fastest.getValue(1000.0)!!.value, 2.0)
        assertNull(records.fastest.getValue(5000.0))
    }
}
