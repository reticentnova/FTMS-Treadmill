package com.example.ftmstreadmill.ui.workouts

import com.example.ftmstreadmill.data.SavedWorkout
import com.example.ftmstreadmill.workout.model.Workout
import com.example.ftmstreadmill.workout.model.WorkoutPlan

enum class LibrarySort { RECENT, NAME, DURATION }

/** Name or description contains [query], ignoring case; a blank query matches everything. */
fun Workout.matches(query: String): Boolean {
    val q = query.trim()
    return q.isEmpty() || name.contains(q, ignoreCase = true) || description.orEmpty().contains(q, ignoreCase = true)
}

/** Planned length used to sort by duration; distance segments count at their estimated time. */
fun Workout.plannedSeconds(): Int = runCatching { WorkoutPlan.of(this).totalSec }.getOrDefault(0)

/** The library list: filtered by [query], ordered by [sort], favorites first. */
fun libraryOrder(saved: List<SavedWorkout>, query: String, sort: LibrarySort): List<SavedWorkout> {
    val filtered = saved.filter { it.workout.matches(query) }
    val ordered = when (sort) {
        LibrarySort.RECENT -> filtered.sortedByDescending { it.lastUsedAt ?: it.updatedAt }
        LibrarySort.NAME -> filtered.sortedBy { it.workout.name.lowercase() }
        LibrarySort.DURATION -> filtered.sortedBy { it.workout.plannedSeconds() }
    }
    // Stable sort keeps the chosen order within favorites and within the rest.
    return ordered.sortedByDescending { it.favorite }
}

/** Workouts run before, most recent first, for the horizontal row at the top. */
fun recentlyUsed(saved: List<SavedWorkout>, limit: Int = 5): List<SavedWorkout> =
    saved.filter { it.lastUsedAt != null }.sortedByDescending { it.lastUsedAt }.take(limit)
