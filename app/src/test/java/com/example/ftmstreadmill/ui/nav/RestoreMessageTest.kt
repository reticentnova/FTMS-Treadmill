package com.example.ftmstreadmill.ui.nav

import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.RestoreResult
import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreMessageTest {
    private val workouts = R.plurals.restored_workouts
    private val sessions = R.plurals.restored_sessions
    private val programs = R.plurals.restored_programs

    private fun counts(workouts: Int, sessions: Int, programs: Int) = RestoreResult(workouts, sessions, programs).addedCounts()

    @Test fun nothingAddedNamesNothing() = assertEquals(emptyList<Pair<Int, Int>>(), counts(0, 0, 0))

    @Test fun oneKind() {
        assertEquals(listOf(workouts to 1), counts(1, 0, 0))
        assertEquals(listOf(sessions to 3), counts(0, 3, 0))
        assertEquals(listOf(programs to 1), counts(0, 0, 1))
    }

    @Test fun twoKinds() {
        assertEquals(listOf(workouts to 1, sessions to 3), counts(1, 3, 0))
        assertEquals(listOf(workouts to 2, programs to 1), counts(2, 0, 1))
        assertEquals(listOf(sessions to 3, programs to 1), counts(0, 3, 1))
    }

    @Test fun allKinds() = assertEquals(listOf(workouts to 2, sessions to 3, programs to 1), counts(2, 3, 1))
}
