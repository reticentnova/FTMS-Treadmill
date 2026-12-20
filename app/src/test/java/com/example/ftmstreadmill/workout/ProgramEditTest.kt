package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProgramEditTest {
    private val workout = Workout(name = "Run", intervals = listOf(Segment("Run", 60, 5.0)))

    private fun run(id: Long, done: Boolean = false) = ProgramItem(
        id = id, programId = 7, week = 99, position = 99, displayWeek = 99, isRepeat = false, workout = workout,
        sourceWorkoutId = null, plannedDate = null, doneAt = if (done) 5L else null, sessionId = if (done) 9L else null,
        milestone = null,
    )

    @Test
    fun `week numbers count up and repeats show the week before`() {
        assertEquals(listOf(1, 2, 2, 3), ProgramEdit.weekNumbers(listOf(false, false, true, false)))
        assertEquals(listOf(1, 1), ProgramEdit.weekNumbers(listOf(true, true)))
    }

    @Test
    fun `layout renumbers runs, drops empty weeks and keeps progress`() {
        val out = ProgramEdit.layout(
            1,
            listOf(
                EditWeek(false, listOf(run(3, done = true), run(1))),
                EditWeek(false, emptyList()),
                EditWeek(true, listOf(run(2))),
            ),
        )
        assertEquals(listOf(3L, 1L, 2L), out.map { it.id })
        assertEquals(listOf(0, 0, 1), out.map { it.week })
        assertEquals(listOf(0, 1, 0), out.map { it.position })
        assertEquals(listOf(1, 1, 1), out.map { it.displayWeek })
        assertEquals(listOf(false, false, true), out.map { it.isRepeat })
        assertEquals(5L, out[0].doneAt)
        assertEquals(1L, out[0].programId)
    }

    @Test
    fun `a repeat that ends up first becomes a new week`() {
        val out = ProgramEdit.layout(1, listOf(EditWeek(true, listOf(run(1)))))
        assertFalse(out.single().isRepeat)
        assertEquals(1, out.single().displayWeek)
    }

    @Test
    fun `append adds to a week or a new last week`() {
        val items = ProgramEdit.layout(7, listOf(EditWeek(false, listOf(run(1), run(2))), EditWeek(false, listOf(run(3)))))

        val toFirst = ProgramEdit.append(7, items, listOf(run(50, done = true)), week = 0)
        assertEquals(listOf(1L, 2L, 0L, 3L), toFirst.map { it.id })
        assertEquals(2, toFirst[2].position)
        assertEquals(null, toFirst[2].doneAt)

        val toNew = ProgramEdit.append(7, items, listOf(run(50), run(51)), week = null)
        assertEquals(listOf(0, 0, 1, 2, 2), toNew.map { it.week })
        assertEquals(3, toNew.last().displayWeek)
    }
}
