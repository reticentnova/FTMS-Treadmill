package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.SpeedUnit
import com.example.ftmstreadmill.workout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class ProgramTodayTest {
    private val workout = Workout(
        name = "C25k",
        units = SpeedUnit.MPH,
        warmup = Segment("Walk", 300, 3.3, 1.0),
        intervals = listOf(Segment("Run", 60, 4.8, 1.0), Segment("Walk", 90, 3.3, 1.0)),
        cooldown = Segment("Cool down", 300, 3.0, 1.0),
    )

    /** Fri, Dec 18 2026. */
    private val today = LocalDate.of(2026, 12, 18)

    private fun item(
        id: Long,
        week: Int,
        position: Int,
        date: LocalDate? = null,
        doneOn: LocalDate? = null,
        milestone: String? = null,
    ) = ProgramItem(
        id = id, programId = 1, week = week, position = position, displayWeek = week + 1, isRepeat = false,
        workout = workout, sourceWorkoutId = null, plannedDate = date,
        doneAt = doneOn?.atTime(18, 0)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli(),
        sessionId = null, milestone = milestone,
    )

    private fun program(items: List<ProgramItem>) = Program(
        id = 1, name = "Couch to 5k", goal = null, presetId = null, status = ProgramStatus.ACTIVE,
        runDays = RunDays.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), reminderMinute = null,
        createdAt = 0, updatedAt = 0, items = items,
    )

    @Test
    fun `headline says today, tomorrow, a later day, waiting or unscheduled`() {
        assertEquals(TodayHeadline.Today, ProgramToday.headline(item(1, 0, 0, today), today))
        assertEquals(TodayHeadline.Tomorrow, ProgramToday.headline(item(1, 0, 0, today.plusDays(1)), today))
        assertEquals(TodayHeadline.Later(today.plusDays(3)), ProgramToday.headline(item(1, 0, 0, today.plusDays(3)), today))
        assertEquals(TodayHeadline.Waiting(today.minusDays(2)), ProgramToday.headline(item(1, 0, 0, today.minusDays(2)), today))
        assertEquals(TodayHeadline.Unscheduled, ProgramToday.headline(item(1, 0, 0), today))
    }

    @Test
    fun `run it today is offered only when the next run is on a later day`() {
        assertTrue(ProgramToday.canRunEarly(item(1, 0, 0, today.plusDays(3)), today))
        assertFalse(ProgramToday.canRunEarly(item(1, 0, 0, today), today))
        assertFalse(ProgramToday.canRunEarly(item(1, 0, 0, today.minusDays(1)), today))
        assertEquals(listOf(today.plusDays(1), today.plusDays(2), today.plusDays(3)), ProgramToday.moveOptions(today))
    }

    @Test
    fun `week strip marks done, missed, planned and rest days from the locale's first day`() {
        val mon = LocalDate.of(2026, 12, 14)
        val items = listOf(
            item(1, 0, 0, mon, doneOn = mon),
            item(2, 0, 1, mon.plusDays(2)), // Wednesday, missed
            item(3, 0, 2, today),
        )
        val strip = ProgramToday.weekStrip(items, today, DayOfWeek.MONDAY)
        assertEquals(mon, strip.first().date)
        assertEquals(
            listOf(StripMark.DONE, StripMark.REST, StripMark.MISSED, StripMark.REST, StripMark.PLANNED, StripMark.REST, StripMark.REST),
            strip.map { it.mark },
        )
        assertTrue(strip[4].isToday)

        val sunday = ProgramToday.weekStrip(items, today, DayOfWeek.SUNDAY)
        assertEquals(LocalDate.of(2026, 12, 13), sunday.first().date)
        assertEquals(StripMark.DONE, sunday[1].mark)
    }

    @Test
    fun `moment headline puts the finish first, then a milestone, then the week, then the run`() {
        val d = today
        val finished = program(listOf(item(1, 0, 0, doneOn = d), item(2, 1, 0, doneOn = d)))
        assertEquals(MomentHeadline.ProgramFinished(2, 2), ProgramToday.momentHeadline(finished, 2))

        val milestone = program(listOf(item(1, 0, 0, doneOn = d, milestone = "No walking"), item(2, 1, 0)))
        assertEquals(MomentHeadline.Milestone("No walking"), ProgramToday.momentHeadline(milestone, 1))

        val week = program(listOf(item(1, 0, 0, doneOn = d), item(2, 0, 1, doneOn = d), item(3, 1, 0), item(4, 2, 0)))
        assertEquals(MomentHeadline.WeekDone(runs = 2, weeksLeft = 2), ProgramToday.momentHeadline(week, 2))

        val run = program(listOf(item(1, 0, 0, doneOn = d), item(2, 0, 1), item(3, 0, 2)))
        assertEquals(MomentHeadline.RunDone(runsLeft = 2), ProgramToday.momentHeadline(run, 1))
        assertEquals(1 to 3, ProgramToday.doneThisWeek(run, 1))
    }

    @Test
    fun `graduation run warms up then runs a distance at the last run's pace`() {
        val mi = ProgramToday.graduationRun(workout, imperial = true, name = "Graduation", description = "5k")
        assertEquals(SpeedUnit.MPH, mi.units)
        assertEquals(300, mi.warmup?.durationSec)
        assertEquals(3.3, mi.warmup!!.speed, 1e-9)
        val run = mi.intervals.single() as Segment
        assertEquals(4.8, run.speed, 1e-9)
        assertEquals(3.1, run.distance!!, 1e-9)
        assertEquals(3.0, mi.cooldown!!.speed, 1e-9)

        val km = ProgramToday.graduationRun(workout, imperial = false, name = "Graduation", description = "5k")
        assertEquals(SpeedUnit.KMH, km.units)
        val kmRun = km.intervals.single() as Segment
        assertEquals(5.0, kmRun.distance!!, 1e-9)
        assertEquals(4.8 * SpeedUnit.KM_PER_MILE, kmRun.speed, 1e-9)
        assertEquals("Run", kmRun.name)
    }
}
