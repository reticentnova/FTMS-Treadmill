package com.example.ftmstreadmill.data

import com.example.ftmstreadmill.data.BackupJson.toProgram
import com.example.ftmstreadmill.data.BackupJson.toSession
import com.example.ftmstreadmill.workout.io.WorkoutFormatException
import com.example.ftmstreadmill.workout.io.WorkoutJson
import com.example.ftmstreadmill.workout.model.EndReason
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.Session
import com.example.ftmstreadmill.workout.model.SpeedSample
import com.example.ftmstreadmill.workout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.LocalDate

class BackupJsonTest {
    private val workout = Workout(name = "Hills", intervals = listOf(Segment("Hill", 120, 3.2, 6.0), Segment("Mile", speed = 3.0, distance = 1.0)))
    private val saved = SavedWorkout(7, workout, updatedAt = 1, lastUsedAt = 2, favorite = true)
    private val session = Session(
        3, 7, "Hills", 1_000, 61_000, 60, 100, 9, EndReason.COMPLETED, workout, emptyList(),
        listOf(SpeedSample(1_000, 5.0, 6.0)), healthConnectExported = true,
    )

    @Test
    fun `round trips workouts and sessions`() {
        val text = BackupJson.encode(listOf(saved), listOf(session), now = 99)
        assertTrue("\"format\": \"ftms-backup\"" in text || "\"format\":\"ftms-backup\"" in text)
        val back = BackupJson.decode(text)
        assertEquals(99, back.createdAt)
        assertEquals(workout, back.workouts.single().workout)
        assertTrue(back.workouts.single().favorite)
        assertEquals(session.copy(id = 0, workoutId = null), back.sessions.single().toSession())
    }

    @Test
    fun `tells a backup from the other files the app opens`() {
        assertTrue(BackupJson.isBackup(BackupJson.encode(listOf(saved), listOf(session), now = 99)))
        assertTrue(BackupJson.isBackup(BackupJson.encode(emptyList(), emptyList(), now = 99)))
        assertFalse(BackupJson.isBackup(WorkoutJson.encode(workout)))
        assertFalse(BackupJson.isBackup(WorkoutJson.encodeAll(listOf(workout, workout.copy(name = "Flat")))))
        for (other in listOf("not json", "", "[]", """{ "format": { "a": 1 } }""")) assertFalse(BackupJson.isBackup(other))
    }

    @Test
    fun `rejects other files`() {
        assertThrows(WorkoutFormatException::class.java) { BackupJson.decode("""{ "name": "Hills", "intervals": [] }""") }
        assertThrows(WorkoutFormatException::class.java) { BackupJson.decode("not json") }
    }

    @Test
    fun `round trips programs with progress and session links`() {
        val done = ProgramItem(
            id = 11, programId = 5, week = 0, position = 0, displayWeek = 1, isRepeat = false, workout = workout,
            sourceWorkoutId = 7, plannedDate = LocalDate.of(2026, 12, 14), doneAt = 50_000, sessionId = 3, milestone = "Nice",
        )
        val next = done.copy(id = 12, position = 1, plannedDate = LocalDate.of(2026, 12, 16), doneAt = null, sessionId = null, milestone = null)
        val program = Program(
            id = 5, name = "Hill block", goal = "Climb", presetId = null, status = ProgramStatus.ACTIVE,
            runDays = RunDays.of(MONDAY, FRIDAY), reminderMinute = 390, createdAt = 10, updatedAt = 20, items = listOf(done, next),
        )
        val text = BackupJson.encode(listOf(saved), listOf(session), now = 99, programs = listOf(program))
        val file = BackupJson.decode(text)
        assertEquals(2, file.version)
        val back = file.programs.single()
        assertEquals(1_000L, back.items[0].sessionStartedAt)
        val restored = back.toProgram(sessionIdsByStart = mapOf(1_000L to 42L))
        assertEquals(42L, restored.items[0].sessionId)
        assertEquals(
            program.copy(id = 0, items = program.items.map { it.copy(id = 0, programId = 0, sourceWorkoutId = null) })
                .let { it.copy(items = it.items.mapIndexed { i, item -> if (i == 0) item.copy(sessionId = 42) else item }) },
            restored,
        )
    }

    @Test
    fun `reads version 1 backups without programs`() {
        val v1 = """{"format":"ftms-backup","version":1,"createdAt":5,"workouts":[],"sessions":[]}"""
        val file = BackupJson.decode(v1)
        assertEquals(1, file.version)
        assertTrue(file.programs.isEmpty())
    }
}
