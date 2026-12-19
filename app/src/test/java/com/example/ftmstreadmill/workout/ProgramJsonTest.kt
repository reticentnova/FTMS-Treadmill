package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.io.ProgramJson
import com.example.ftmstreadmill.workout.io.WorkoutFormatException
import com.example.ftmstreadmill.workout.model.Repeat
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY

class ProgramJsonTest {
    private val couchTo5k by lazy { ProgramJson.decode(File("src/main/assets/programs/couch_to_5k.json").readText()) }

    private fun Workout.totalSec(): Int =
        listOfNotNull(warmup, cooldown).sumOf { it.durationSec } + intervals.sumOf { step ->
            when (step) {
                is Segment -> step.durationSec
                is Repeat -> step.times * step.intervals.sumOf { it.durationSec }
            }
        }

    @Test
    fun `Couch to 5k has nine weeks of three runs on Monday Wednesday Friday`() {
        assertEquals("Couch to 5k", couchTo5k.name)
        assertEquals(9, couchTo5k.weeks.size)
        assertTrue(couchTo5k.weeks.all { it.size == 3 })
        assertEquals(27, couchTo5k.runCount)
        assertEquals(RunDays.of(MONDAY, WEDNESDAY, FRIDAY), couchTo5k.runDays)
        assertEquals(6 * 60 + 30, couchTo5k.reminderMinute)
    }

    @Test
    fun `Couch to 5k run times match the NHS plan`() {
        val minutes = couchTo5k.weeks.map { week -> week.map { it.workout.totalSec() / 60.0 } }
        val nhs = listOf(
            List(3) { 28.5 }, List(3) { 29.0 }, List(3) { 25.0 }, List(3) { 31.5 },
            listOf(31.0, 31.0, 30.0), listOf(34.0, 33.0, 35.0),
            List(3) { 35.0 }, List(3) { 38.0 }, List(3) { 40.0 },
        )
        assertEquals(nhs, minutes)
    }

    @Test
    fun `Couch to 5k marks the first nonstop run and the last run`() {
        val milestones = couchTo5k.weeks.flatten().mapIndexedNotNull { i, run -> run.milestone?.let { i } }
        assertEquals(listOf(14, 26), milestones)
    }

    @Test
    fun `a repeated week reads as that many runs`() {
        val text = """{"format":"ftms-program","version":1,"name":"Test",
            "weeks":[{"repeat":2,"run":{"name":"Easy","intervals":[{"duration":"10:00","speed":5}]}}]}"""
        val t = ProgramJson.decode(text)
        assertEquals(2, t.weeks.single().size)
        assertEquals(RunDays.NONE, t.runDays)
        assertNull(t.reminderMinute)
        assertNull(t.goal)
    }

    @Test
    fun `bad files explain what is wrong`() {
        val notProgram = assertThrows(WorkoutFormatException::class.java) { ProgramJson.decode("""{"name":"Hills"}""") }
        assertEquals("This file isn't a program.", notProgram.message)
        val noWeeks = assertThrows(WorkoutFormatException::class.java) {
            ProgramJson.decode("""{"format":"ftms-program","name":"Empty","weeks":[]}""")
        }
        assertEquals("\"Empty\" has no weeks", noWeeks.message)
        val badDay = assertThrows(WorkoutFormatException::class.java) {
            ProgramJson.decode(
                """{"format":"ftms-program","name":"P","runDays":["Funday"],
                "weeks":[{"runs":[{"name":"E","intervals":[{"duration":60,"speed":5}]}]}]}""",
            )
        }
        assertEquals("\"P\": \"Funday\" isn't a weekday", badDay.message)
        val badTime = assertThrows(WorkoutFormatException::class.java) {
            ProgramJson.decode(
                """{"format":"ftms-program","name":"P","reminder":"25:00",
                "weeks":[{"runs":[{"name":"E","intervals":[{"duration":60,"speed":5}]}]}]}""",
            )
        }
        assertTrue(badTime.message!!.contains("isn't a time"))
    }
}
