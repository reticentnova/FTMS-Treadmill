package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ProgramReminderPlanTest {
    private val zone = ZoneId.of("America/Chicago")
    private val workout = Workout(name = "Run", intervals = listOf(Segment("Run", 60, 5.0)))

    /** Wed, Dec 16 2026. */
    private val wed = LocalDate.of(2026, 12, 16)
    private val reminder = 18 * 60 + 30

    private fun ms(date: LocalDate, hour: Int, minute: Int = 0) =
        date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun item(id: Long, position: Int, date: LocalDate?, done: Boolean = false) = ProgramItem(
        id = id, programId = 1, week = 0, position = position, displayWeek = 1, isRepeat = false, workout = workout,
        sourceWorkoutId = null, plannedDate = date, doneAt = if (done) 1L else null, sessionId = null, milestone = null,
    )

    private fun program(
        items: List<ProgramItem>,
        status: ProgramStatus = ProgramStatus.ACTIVE,
        reminderMinute: Int? = reminder,
    ) = Program(
        id = 1, name = "Couch to 5k", goal = null, presetId = null, status = status,
        runDays = RunDays.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), reminderMinute = reminderMinute,
        createdAt = 0, updatedAt = 0, items = items,
    )

    @Test
    fun `next run gets a reminder at its time on its day`() {
        val p = program(listOf(item(1, 0, wed.minusDays(2), done = true), item(2, 1, wed), item(3, 2, wed.plusDays(2))))
        val r = ProgramReminderPlan.next(listOf(p), ms(wed, 9), zone)!!
        assertEquals(2L, r.itemId)
        assertEquals(ReminderKind.TODAY, r.kind)
        assertEquals(ms(wed, 18, 30), r.atMs)
    }

    @Test
    fun `no reminder for a done program, a paused one, one without a time, or reminders turned off`() {
        val done = program(listOf(item(1, 0, wed, done = true)))
        assertNull(ProgramReminderPlan.next(listOf(done), ms(wed, 9), zone))
        val runs = listOf(item(1, 0, wed))
        assertNull(ProgramReminderPlan.next(listOf(program(runs, status = ProgramStatus.PAUSED)), ms(wed, 9), zone))
        assertNull(ProgramReminderPlan.next(listOf(program(runs, reminderMinute = null)), ms(wed, 9), zone))
        assertNull(ProgramReminderPlan.next(listOf(program(runs)), ms(wed, 9), zone, enabled = false))
        assertNull(ProgramReminderPlan.next(listOf(program(listOf(item(1, 0, null)))), ms(wed, 9), zone))
    }

    @Test
    fun `a missed run gets one reminder the next day, then nothing until the plan moves`() {
        val p = program(listOf(item(1, 0, wed)))
        val late = ProgramReminderPlan.next(listOf(p), ms(wed, 19), zone)!!
        assertEquals(ReminderKind.WAITING, late.kind)
        assertEquals(ms(wed.plusDays(1), 18, 30), late.atMs)
        assertEquals(wed, late.runDate)

        assertNull(ProgramReminderPlan.next(listOf(p), ms(wed.plusDays(1), 18, 31), zone))
    }

    @Test
    fun `a reminder is only posted while its run is still next`() {
        val p = program(listOf(item(1, 0, wed), item(2, 1, wed.plusDays(2))))
        assertTrue(ProgramReminderPlan.stillDue(listOf(p), 1, 1))
        assertFalse(ProgramReminderPlan.stillDue(listOf(p), 1, 2))
        assertFalse(ProgramReminderPlan.stillDue(listOf(p), 1, 1, enabled = false))
        val afterRun = program(listOf(item(1, 0, wed, done = true), item(2, 1, wed.plusDays(2))))
        assertFalse(ProgramReminderPlan.stillDue(listOf(afterRun), 1, 1))
    }
}
