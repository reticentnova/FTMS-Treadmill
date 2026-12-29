package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate

class ProgramSchedulerTest {
    private val mwf = RunDays.of(MONDAY, WEDNESDAY, FRIDAY)
    private val friday = LocalDate.of(2026, 12, 18)
    private val workout = Workout(name = "Run", intervals = listOf(Segment("Run", 60, 5.0)))

    /** [weeks] × [perWeek] runs, ids 1.., the first [done] of them done. */
    private fun items(weeks: Int = 3, perWeek: Int = 3, done: Int = 0): List<ProgramItem> =
        (0 until weeks * perWeek).map { i ->
            ProgramItem(
                id = i + 1L, programId = 1, week = i / perWeek, position = i % perWeek, displayWeek = i / perWeek + 1,
                isRepeat = false, workout = workout, sourceWorkoutId = null, plannedDate = null,
                doneAt = if (i < done) 1L else null, sessionId = null, milestone = null,
            )
        }

    private fun List<ProgramItem>.dates() = map { it.plannedDate }

    @Test
    fun `a run can move to today or later, but not before the unfinished run ahead of it`() {
        val planned = ProgramScheduler.reflow(items(weeks = 1), mwf, friday)
        assertEquals(friday, ProgramScheduler.earliestMove(planned, 1, friday))
        assertEquals(friday.plusDays(1), ProgramScheduler.earliestMove(planned, 2, friday))
        assertEquals(LocalDate.of(2026, 12, 22), ProgramScheduler.earliestMove(planned, 3, friday))
        // The run before it was missed or is done, so it holds nothing back.
        assertEquals(LocalDate.of(2026, 12, 20), ProgramScheduler.earliestMove(planned, 2, LocalDate.of(2026, 12, 20)))
        val done = planned.map { if (it.id == 1L) it.copy(doneAt = 1L) else it }
        assertEquals(friday, ProgramScheduler.earliestMove(done, 2, friday))
    }

    @Test
    fun `reflow fills Monday Wednesday Friday starting on a Friday`() {
        val out = ProgramScheduler.reflow(items(weeks = 2), mwf, friday)
        assertEquals(
            listOf(18, 21, 23, 25, 28, 30).map { LocalDate.of(2026, 12, it) },
            out.dates(),
        )
    }

    @Test
    fun `reflow crosses a year boundary`() {
        val out = ProgramScheduler.reflow(items(weeks = 1), mwf, LocalDate.of(2026, 12, 30))
        assertEquals(listOf(LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 4)), out.dates())
    }

    @Test
    fun `reflow across a daylight saving change keeps run days`() {
        // US clocks change on Sunday, March 8, 2026.
        val out = ProgramScheduler.reflow(items(weeks = 1), mwf, LocalDate.of(2026, 3, 6))
        assertEquals(listOf(6, 9, 11).map { LocalDate.of(2026, 3, it) }, out.dates())
    }

    @Test
    fun `back-to-back run days are allowed`() {
        val days = RunDays.of(SATURDAY, SUNDAY)
        assertTrue(days.hasBackToBack)
        assertFalse(mwf.hasBackToBack)
        val out = ProgramScheduler.reflow(items(weeks = 1), days, friday)
        assertEquals(listOf(19, 20, 26).map { LocalDate.of(2026, 12, it) }, out.dates())
    }

    @Test
    fun `a single run day gives one run a week`() {
        val out = ProgramScheduler.reflow(items(weeks = 1), RunDays.of(TUESDAY), friday)
        assertEquals(listOf(22, 29).map { LocalDate.of(2026, 12, it) } + LocalDate.of(2027, 1, 5), out.dates())
    }

    @Test
    fun `done runs keep their dates and the next run starts from today`() {
        val earlier = ProgramScheduler.reflow(items(weeks = 1), mwf, LocalDate.of(2026, 12, 7))
        val doneFirst = earlier.mapIndexed { i, it -> if (i == 0) it.copy(doneAt = 1) else it }
        val out = ProgramScheduler.reflow(doneFirst, mwf, friday)
        assertEquals(LocalDate.of(2026, 12, 7), out[0].plannedDate)
        assertEquals(listOf(18, 21).map { LocalDate.of(2026, 12, it) }, out.drop(1).dates())
    }

    @Test
    fun `no run days clears dates of runs not done`() {
        val dated = ProgramScheduler.reflow(items(weeks = 1, done = 1), mwf, friday)
        val out = ProgramScheduler.reflow(dated, RunDays.NONE, friday)
        assertNull(out[1].plannedDate)
        assertNull(out[2].plannedDate)
    }

    @Test
    fun `moving a run later shifts the runs after it`() {
        val dated = ProgramScheduler.reflow(items(weeks = 1), mwf, friday) // 18, 21, 23
        val out = ProgramScheduler.move(dated, itemId = 1, to = LocalDate.of(2026, 12, 19), runDays = mwf)
        assertEquals(listOf(19, 21, 23).map { LocalDate.of(2026, 12, it) }, out.dates())
        val later = ProgramScheduler.move(dated, itemId = 2, to = LocalDate.of(2026, 12, 24), runDays = mwf)
        assertEquals(listOf(18, 24, 25).map { LocalDate.of(2026, 12, it) }, later.dates())
    }

    @Test
    fun `moving a run earlier pulls the runs after it in`() {
        val dated = ProgramScheduler.reflow(items(weeks = 1), mwf, LocalDate.of(2026, 12, 21)) // 21, 23, 25
        val out = ProgramScheduler.move(dated, itemId = 1, to = LocalDate.of(2026, 12, 19), runDays = mwf)
        assertEquals(listOf(19, 21, 23).map { LocalDate.of(2026, 12, it) }, out.dates())
    }

    @Test
    fun `repeating a week inserts a copy after it and keeps the next date`() {
        val dated = ProgramScheduler.reflow(items(weeks = 2, done = 2), mwf, LocalDate.of(2026, 12, 14))
        val nextDate = dated[2].plannedDate // week 1, run 3
        val out = ProgramScheduler.repeatWeek(dated, week = 0, runDays = mwf, from = LocalDate.of(2026, 12, 14))
        assertEquals(9, out.size)
        assertEquals(listOf(0, 0, 0, 1, 1, 1, 2, 2, 2), out.map { it.week })
        assertEquals(listOf(1, 1, 1, 1, 1, 1, 2, 2, 2), out.map { it.displayWeek })
        assertEquals(listOf(false, false, false, true, true, true, false, false, false), out.map { it.isRepeat })
        assertTrue(out.subList(3, 6).all { it.id == 0L && !it.done && it.milestone == null })
        assertEquals(nextDate, out[2].plannedDate)
        assertEquals(LocalDate.of(2026, 12, 16), out[3].plannedDate)
    }

    @Test
    fun `progress finds the next run and whether it is behind`() {
        val dated = ProgramScheduler.reflow(items(weeks = 3, done = 4), mwf, LocalDate.of(2026, 12, 14))
        val p = ProgramScheduler.progress(dated, today = LocalDate.of(2026, 12, 14))
        assertEquals(4, p.done)
        assertEquals(9, p.total)
        assertEquals(5L, p.next!!.id)
        assertEquals(1, p.currentWeek)
        assertEquals(3, p.weekCount)
        assertFalse(p.isBehind)
        assertTrue(ProgramScheduler.progress(dated, today = LocalDate.of(2026, 12, 15)).isBehind)
        assertFalse(p.isFinished)
    }

    @Test
    fun `progress of a finished program`() {
        val p = ProgramScheduler.progress(items(weeks = 1, done = 3), today = friday)
        assertTrue(p.isFinished)
        assertEquals(0, p.currentWeek)
        assertFalse(p.isBehind)
    }

    @Test
    fun `run days toggle and list in Monday-first order`() {
        val days = RunDays.NONE.toggle(SUNDAY).toggle(THURSDAY).toggle(MONDAY)
        assertEquals(listOf(MONDAY, THURSDAY, SUNDAY), days.days)
        assertEquals(3, days.count)
        assertEquals(listOf(MONDAY, SUNDAY), days.toggle(THURSDAY).days)
    }

    @Test
    fun `a program not started is planned again when its first date has passed`() {
        val planned = ProgramScheduler.reflow(items(weeks = 2), mwf, friday)
        val wednesday = LocalDate.of(2026, 12, 30)
        val out = ProgramScheduler.replanUnstarted(planned, mwf, wednesday)
        assertEquals(ProgramScheduler.reflow(items(weeks = 2), mwf, wednesday), out)
        assertEquals(wednesday, out.first().plannedDate)
        assertFalse(ProgramScheduler.progress(out, wednesday).isBehind)
        // From a day that isn't a run day, it starts on the next one.
        assertEquals(LocalDate.of(2027, 1, 1), ProgramScheduler.replanUnstarted(planned, mwf, wednesday.plusDays(1)).first().plannedDate)
    }

    @Test
    fun `a program not started keeps a first date that is today or later`() {
        val planned = ProgramScheduler.reflow(items(weeks = 2), mwf, friday)
        assertEquals(planned, ProgramScheduler.replanUnstarted(planned, mwf, friday))
        assertEquals(planned, ProgramScheduler.replanUnstarted(planned, mwf, friday.minusDays(10)))
        val unscheduled = items(weeks = 2)
        assertEquals(unscheduled, ProgramScheduler.replanUnstarted(unscheduled, RunDays.NONE, friday))
    }

    @Test
    fun `a program with a run done keeps its dates even when they have passed`() {
        val planned = ProgramScheduler.reflow(items(weeks = 2), mwf, friday).mapIndexed { i, item -> if (i == 0) item.copy(doneAt = 1) else item }
        assertEquals(planned, ProgramScheduler.replanUnstarted(planned, mwf, friday.plusDays(12)))
    }
}
