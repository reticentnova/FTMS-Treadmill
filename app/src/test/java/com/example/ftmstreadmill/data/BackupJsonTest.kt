package com.example.ftmstreadmill.data

import com.example.ftmstreadmill.data.BackupJson.toSession
import com.example.ftmstreadmill.workout.io.WorkoutFormatException
import com.example.ftmstreadmill.workout.model.EndReason
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.Session
import com.example.ftmstreadmill.workout.model.SpeedSample
import com.example.ftmstreadmill.workout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun `rejects other files`() {
        assertThrows(WorkoutFormatException::class.java) { BackupJson.decode("""{ "name": "Hills", "intervals": [] }""") }
        assertThrows(WorkoutFormatException::class.java) { BackupJson.decode("not json") }
    }
}
