package com.example.ftmstreadmill.ui

import com.example.ftmstreadmill.data.SavedWorkout
import com.example.ftmstreadmill.ui.workouts.LibrarySort
import com.example.ftmstreadmill.ui.workouts.libraryOrder
import com.example.ftmstreadmill.ui.workouts.recentlyUsed
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryTest {
    private fun saved(id: Long, name: String, minutes: Int, used: Long?, favorite: Boolean = false, description: String? = null) =
        SavedWorkout(
            id = id,
            workout = Workout(name = name, description = description, intervals = listOf(Segment(durationSec = minutes * 60, speed = 3.0))),
            updatedAt = 0,
            lastUsedAt = used,
            favorite = favorite,
        )

    private val all = listOf(
        saved(1, "Rolling Hills", 30, used = 300, description = "Climbs and flats"),
        saved(2, "Tempo 5K", 45, used = 100),
        saved(3, "Incline ladder", 31, used = 200, favorite = true),
        saved(4, "Lunch walk", 25, used = null),
    )

    private fun ids(list: List<SavedWorkout>) = list.map { it.id }

    @Test
    fun `favorites come first, then the chosen order`() {
        assertEquals(listOf(3L, 1L, 2L, 4L), ids(libraryOrder(all, "", LibrarySort.RECENT)))
        assertEquals(listOf(3L, 4L, 1L, 2L), ids(libraryOrder(all, "", LibrarySort.NAME)))
        assertEquals(listOf(3L, 4L, 1L, 2L), ids(libraryOrder(all, "", LibrarySort.DURATION)))
    }

    @Test
    fun `search matches name and description, ignoring case`() {
        assertEquals(listOf(1L), ids(libraryOrder(all, "FLATS", LibrarySort.NAME)))
        assertEquals(listOf(3L, 1L), ids(libraryOrder(all, "in", LibrarySort.RECENT)))
        assertEquals(emptyList<Long>(), ids(libraryOrder(all, "nothing", LibrarySort.NAME)))
    }

    @Test
    fun `recently used skips workouts never run`() {
        assertEquals(listOf(1L, 3L, 2L), ids(recentlyUsed(all)))
    }
}
