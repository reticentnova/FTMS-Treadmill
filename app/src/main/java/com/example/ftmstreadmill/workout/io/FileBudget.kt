package com.example.ftmstreadmill.workout.io

import com.example.ftmstreadmill.workout.model.Repeat
import com.example.ftmstreadmill.workout.model.Workout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Keeps a file from adding more than the app can load again. A saved workout or program run is one database row,
 * which has to fit in Android's 2 MB cursor window, and the Programs tab draws every run of a program at once. The
 * editor and the builder have no limits of their own, so these are far above what anyone makes by hand.
 *
 * Throws [WorkoutFormatException] with [message] as soon as a limit is passed.
 */
internal class FileBudget(private val message: String) {
    private var workouts = 0
    private var chars = 0L
    private var steps = 0L

    /** Checks every text in the file, before any of it is used in a message. */
    fun checkText(element: JsonElement) {
        when (element) {
            is JsonObject -> element.values.forEach(::checkText)
            is JsonArray -> element.forEach(::checkText)
            is JsonPrimitive -> check(element.content.length <= MAX_TEXT_CHARS)
        }
    }

    /** Counts a valid [workout] that is saved [times] times, at the size it takes when saved. */
    fun add(workout: Workout, times: Int = 1) {
        workouts += times
        check(workouts <= MAX_WORKOUTS)
        val workoutSteps = workout.intervals.sumOf { if (it is Repeat) it.times * it.intervals.size.toLong() else 1L }
        steps += workoutSteps * times
        check(workoutSteps <= MAX_WORKOUT_STEPS && steps <= MAX_STEPS)
        val workoutChars = WorkoutJson.encode(workout).length
        chars += workoutChars.toLong() * times
        check(workoutChars <= MAX_WORKOUT_CHARS && chars <= MAX_CHARS)
    }

    private fun check(fits: Boolean) {
        if (!fits) throw WorkoutFormatException(message)
    }

    companion object {
        /** One name, goal, description or milestone. */
        const val MAX_TEXT_CHARS = 10_000

        /** One saved workout: about 2,000 intervals. At 3 bytes a character it still fits in a row. */
        const val MAX_WORKOUT_CHARS = 250_000

        /** Workouts in a file, or runs in a program: over six years at three a week. */
        const val MAX_WORKOUTS = 1_000

        /** All the workouts in a file, as saved. */
        const val MAX_CHARS = 4_000_000

        /** Intervals with repeats expanded, which is how they are drawn: in one workout, and in the whole file. */
        const val MAX_WORKOUT_STEPS = 20_000
        const val MAX_STEPS = 200_000
    }
}
