package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.SpeedUnit
import com.example.ftmstreadmill.workout.model.Workout
import kotlin.math.roundToInt

/** What ends a Just run. */
sealed interface JustRunGoal {
    /** Runs until stopped. */
    data object None : JustRunGoal

    data class Time(val seconds: Int) : JustRunGoal

    /** [meters] is stored metric; the workout gets it in [SpeedUnit] distance. */
    data class Distance(val meters: Double) : JustRunGoal
}

/**
 * A one-segment workout at the current target speed and incline, so a free run goes through the engine like any
 * workout: recording, History, the summary, the notification and Health Connect all work unchanged.
 */
fun justRunWorkout(name: String, units: SpeedUnit, speedKmh: Double, inclinePercent: Double, goal: JustRunGoal): Workout {
    val speed = (units.fromKmh(speedKmh) * 10).roundToInt() / 10.0
    val segment = when (goal) {
        JustRunGoal.None -> Segment(name = name, speed = speed, incline = inclinePercent)
        is JustRunGoal.Time -> Segment(name = name, durationSec = goal.seconds, speed = speed, incline = inclinePercent)
        is JustRunGoal.Distance -> Segment(
            name = name,
            speed = speed,
            incline = inclinePercent,
            distance = (units.distanceFromMeters(goal.meters) * 100).roundToInt() / 100.0,
        )
    }
    return Workout(name = name, units = units, intervals = listOf(segment))
}
