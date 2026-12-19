package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.Repeat
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.SpeedUnit
import com.example.ftmstreadmill.workout.model.Workout
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** What the Today card says about the next run. */
sealed interface TodayHeadline {
    data object Today : TodayHeadline
    data object Tomorrow : TodayHeadline
    data class Later(val date: LocalDate) : TodayHeadline
    /** The run's day has passed and it isn't done. */
    data class Waiting(val date: LocalDate) : TodayHeadline
    /** The program has no run days, so the run has no date. */
    data object Unscheduled : TodayHeadline
}

enum class StripMark { DONE, PLANNED, MISSED, REST }

data class StripDay(val date: LocalDate, val mark: StripMark, val isToday: Boolean, val item: ProgramItem?)

/** The celebration's headline, in priority order. */
sealed interface MomentHeadline {
    data class ProgramFinished(val runs: Int, val weeks: Int) : MomentHeadline
    data class Milestone(val text: String) : MomentHeadline
    /** [runs] in the week, [weeksLeft] after it. */
    data class WeekDone(val runs: Int, val weeksLeft: Int) : MomentHeadline
    /** [runsLeft] in the week. */
    data class RunDone(val runsLeft: Int) : MomentHeadline
}

/** Pure helpers behind the Today card and the after-run celebration. */
object ProgramToday {
    private val order = compareBy<ProgramItem>({ it.week }, { it.position })

    fun headline(next: ProgramItem, today: LocalDate): TodayHeadline {
        val date = next.plannedDate ?: return TodayHeadline.Unscheduled
        return when {
            date < today -> TodayHeadline.Waiting(date)
            date == today -> TodayHeadline.Today
            date == today.plusDays(1) -> TodayHeadline.Tomorrow
            else -> TodayHeadline.Later(date)
        }
    }

    /** True when the card's second button moves the run to today rather than offering later days. */
    fun canRunEarly(next: ProgramItem, today: LocalDate): Boolean = next.plannedDate?.let { it > today } == true

    /** The days Not today offers: the three days after today. */
    fun moveOptions(today: LocalDate): List<LocalDate> = (1L..3L).map(today::plusDays)

    /** This week, starting on [firstDay], with each day's run, if any. */
    fun weekStrip(items: List<ProgramItem>, today: LocalDate, firstDay: DayOfWeek): List<StripDay> {
        val start = today.with(TemporalAdjusters.previousOrSame(firstDay))
        val byDate = items.sortedWith(order).filter { it.plannedDate != null || it.done }
        return (0L until 7L).map { offset ->
            val date = start.plusDays(offset)
            // A done run sits on the day it was done; one not done on its planned day.
            val item = byDate.firstOrNull { it.done && it.doneDate() == date }
                ?: byDate.firstOrNull { !it.done && it.plannedDate == date }
            val mark = when {
                item == null -> StripMark.REST
                item.done -> StripMark.DONE
                date < today -> StripMark.MISSED
                else -> StripMark.PLANNED
            }
            StripDay(date, mark, date == today, item)
        }
    }

    private fun ProgramItem.doneDate(): LocalDate? = doneAt?.let {
        java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    }

    /** The celebration headline after [itemId] is done. */
    fun momentHeadline(program: Program, itemId: Long): MomentHeadline {
        val items = program.items.sortedWith(order)
        val item = items.first { it.id == itemId }
        val weeks = items.map { it.week }.distinct()
        if (items.all { it.done }) return MomentHeadline.ProgramFinished(items.size, weeks.size)
        item.milestone?.let { return MomentHeadline.Milestone(it) }
        val week = items.filter { it.week == item.week }
        val left = week.count { !it.done }
        return if (left == 0) MomentHeadline.WeekDone(week.size, weeks.size - weeks.indexOf(item.week) - 1)
        else MomentHeadline.RunDone(left)
    }

    /** Runs done in the same week as [itemId]. */
    fun doneThisWeek(program: Program, itemId: Long): Pair<Int, Int> {
        val week = program.items.first { it.id == itemId }.week
        val runs = program.items.filter { it.week == week }
        return runs.count { it.done } to runs.size
    }

    /**
     * A run to graduate on: a 5-minute warm-up, then a run that ends at 3.1 mi (or 5 km) at the pace of the
     * program's last run, then its cool-down. Speeds come from [last] so the run feels familiar.
     */
    fun graduationRun(last: Workout, imperial: Boolean, name: String, description: String): Workout {
        val units = if (imperial) SpeedUnit.MPH else SpeedUnit.KMH
        fun speed(segment: Segment) = units.fromKmh(last.units.toKmh(segment.speed))
        val segments = last.intervals.flatMap {
            when (it) {
                is Segment -> listOf(it)
                is Repeat -> it.intervals
            }
        }
        val run = segments.maxByOrNull { it.speed }
        val warm = last.warmup ?: segments.minByOrNull { it.speed }
        val incline = run?.incline ?: 1.0
        return Workout(
            name = name,
            description = description,
            units = units,
            warmup = Segment(
                durationSec = WARMUP_SEC,
                speed = warm?.let(::speed) ?: units.fromKmh(DEFAULT_WALK_KMH),
                incline = warm?.incline ?: incline,
            ),
            intervals = listOf(
                Segment(
                    name = run?.name,
                    speed = run?.let(::speed) ?: units.fromKmh(DEFAULT_RUN_KMH),
                    incline = incline,
                    distance = if (imperial) 3.1 else 5.0,
                ),
            ),
            cooldown = last.cooldown?.let { it.copy(speed = speed(it)) },
        )
    }

    private const val WARMUP_SEC = 300
    private const val DEFAULT_WALK_KMH = 5.3
    private const val DEFAULT_RUN_KMH = 7.7
}
