package com.example.ftmstreadmill.data

import com.example.ftmstreadmill.workout.model.Session
import com.example.ftmstreadmill.workout.model.SpeedSample
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Totals for one week (starting Monday) or one calendar month. */
data class PeriodTotal(val start: LocalDate, val sessions: Int, val activeSec: Int, val distanceMeters: Int)

enum class Period { WEEK, MONTH }

/** A split: [meters] long (shorter for the last, partial one), run in [seconds]. */
data class Split(val number: Int, val meters: Double, val seconds: Double)

/** A personal best: [value] seconds or meters, set on [sessionId] at [at]. */
data class Record(val value: Double, val sessionId: Long, val at: Long)

data class Records(
    val longest: Record?,
    val farthest: Record?,
    /** Fastest time over each distance in [HistoryStats.recordDistances], keyed by meters. */
    val fastest: Map<Double, Record?>,
)

/**
 * Numbers for the History tab and session detail, all computed from stored sessions and their 10-second speed
 * samples. Pure functions so they're easy to test.
 */
object HistoryStats {

    /** Gaps longer than this between samples are pauses, not running. */
    private const val MAX_SAMPLE_GAP_MS = 30_000L

    fun periodStart(date: LocalDate, period: Period): LocalDate = when (period) {
        Period.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        Period.MONTH -> date.withDayOfMonth(1)
    }

    /** The last [count] weeks or months, oldest first; the last entry is the current one. */
    fun totals(sessions: List<Session>, period: Period, today: LocalDate, zone: ZoneId, count: Int): List<PeriodTotal> {
        val current = periodStart(today, period)
        val starts = (count - 1 downTo 0).map { n ->
            when (period) {
                Period.WEEK -> current.minusWeeks(n.toLong())
                Period.MONTH -> current.minusMonths(n.toLong())
            }
        }
        val byStart = sessions.groupBy { periodStart(it.date(zone), period) }
        return starts.map { start ->
            val list = byStart[start].orEmpty()
            PeriodTotal(start, list.size, list.sumOf { it.activeSec }, list.sumOf { it.distanceMeters ?: 0 })
        }
    }

    /**
     * Consecutive weeks with at least one workout, counting back from this week. A week with nothing yet doesn't
     * break the streak until it's over.
     */
    fun weekStreak(sessions: List<Session>, today: LocalDate, zone: ZoneId): Int {
        val weeks = sessions.map { periodStart(it.date(zone), Period.WEEK) }.toSet()
        var week = periodStart(today, Period.WEEK)
        if (week !in weeks) week = week.minusWeeks(1)
        var streak = 0
        while (week in weeks) {
            streak++
            week = week.minusWeeks(1)
        }
        return streak
    }

    /** Climb in meters: horizontal distance between samples times the incline. Descents don't subtract. */
    fun elevationGainMeters(samples: List<SpeedSample>): Double = samples.zipWithNext().sumOf { (a, b) ->
        val dt = b.time - a.time
        if (dt <= 0 || dt > MAX_SAMPLE_GAP_MS) return@sumOf 0.0
        val incline = (a.inclinePercent ?: 0.0).coerceAtLeast(0.0)
        a.speedKmh / 3.6 * dt / 1000.0 * incline / 100.0
    }

    /** Cumulative (seconds, meters) along the run, skipping pauses. Starts at (0, 0). */
    private fun track(samples: List<SpeedSample>): List<Pair<Double, Double>> {
        val out = ArrayList<Pair<Double, Double>>(samples.size + 1)
        var t = 0.0
        var d = 0.0
        out += 0.0 to 0.0
        samples.zipWithNext().forEach { (a, b) ->
            val dt = b.time - a.time
            if (dt in 1..MAX_SAMPLE_GAP_MS) {
                t += dt / 1000.0
                d += a.speedKmh / 3.6 * dt / 1000.0
                out += t to d
            }
        }
        return out
    }

    /** Time at which [meters] was reached, interpolating between track points; null if never reached. */
    private fun timeAt(track: List<Pair<Double, Double>>, meters: Double): Double? {
        val i = track.indexOfFirst { it.second >= meters }
        if (i < 0) return null
        if (i == 0) return 0.0
        val (t0, d0) = track[i - 1]
        val (t1, d1) = track[i]
        return if (d1 == d0) t1 else t0 + (t1 - t0) * (meters - d0) / (d1 - d0)
    }

    /** Splits every [splitMeters] (a mile or a kilometer); the last one is partial when it's at least 20 m. */
    fun splits(samples: List<SpeedSample>, splitMeters: Double): List<Split> {
        val track = track(samples)
        val total = track.last().second
        val out = mutableListOf<Split>()
        var n = 1
        var prevT = 0.0
        while (n * splitMeters <= total) {
            val t = timeAt(track, n * splitMeters) ?: break
            out += Split(n, splitMeters, t - prevT)
            prevT = t
            n++
        }
        val rest = total - (n - 1) * splitMeters
        if (rest >= MIN_PARTIAL_SPLIT_M) out += Split(n, rest, track.last().first - prevT)
        return out
    }

    /** Fastest time to cover [meters] anywhere in the run (a sliding window over the track); null if shorter. */
    fun fastest(samples: List<SpeedSample>, meters: Double): Double? {
        val track = track(samples)
        if (track.last().second < meters) return null
        var best: Double? = null
        var j = 0
        for (i in track.indices) {
            val (ti, di) = track[i]
            // Earliest start j such that the window [j, i] still covers the distance.
            while (j + 1 <= i && di - track[j + 1].second >= meters) j++
            if (di - track[j].second >= meters) {
                // Interpolate the exact start so the window is exactly [meters] long.
                val target = di - meters
                val start = timeAt(track, target) ?: track[j].first
                val time = ti - start
                if (best == null || time < best) best = time
            }
        }
        return best
    }

    /** Record distances for the unit system: 1 mi and 3 mi, or 1 km and 5 km. Never both. */
    fun recordDistances(imperial: Boolean): List<Double> = if (imperial) listOf(MILE, 3 * MILE) else listOf(1000.0, 5000.0)

    fun records(sessions: List<Session>, imperial: Boolean): Records {
        val longest = sessions.maxByOrNull { it.activeSec }?.let { Record(it.activeSec.toDouble(), it.id, it.startedAt) }
        val farthest = sessions.filter { (it.distanceMeters ?: 0) > 0 }.maxByOrNull { it.distanceMeters!! }
            ?.let { Record(it.distanceMeters!!.toDouble(), it.id, it.startedAt) }
        val fastest = recordDistances(imperial).associateWith { meters ->
            sessions.mapNotNull { s -> fastest(s.samples, meters)?.let { Record(it, s.id, s.startedAt) } }.minByOrNull { it.value }
        }
        return Records(longest, farthest, fastest)
    }

    private fun Session.date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(startedAt).atZone(zone).toLocalDate()

    const val MILE = 1609.344
    private const val MIN_PARTIAL_SPLIT_M = 20.0
}
