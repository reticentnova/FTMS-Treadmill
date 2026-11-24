package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.io.WorkoutJson
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.SegmentEnd
import com.example.ftmstreadmill.workout.model.SpeedUnit
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JustRunTest {
    private fun only(goal: JustRunGoal, units: SpeedUnit = SpeedUnit.MPH) =
        justRunWorkout("Just run", units, speedKmh = 3.4 * SpeedUnit.KM_PER_MILE, inclinePercent = 2.0, goal).intervals.single() as Segment

    @Test
    fun `no goal is open-ended at the current target`() {
        val s = only(JustRunGoal.None)
        assertEquals(SegmentEnd.OPEN, s.ends)
        assertEquals(3.4, s.speed, 0.001)
        assertEquals(2.0, s.incline, 0.001)
    }

    @Test
    fun `time and distance goals`() {
        assertEquals(1800, only(JustRunGoal.Time(1800)).durationSec)
        assertEquals(2.0, only(JustRunGoal.Distance(2 * SpeedUnit.METERS_PER_MILE)).distance!!, 0.001)
        assertEquals(5.0, only(JustRunGoal.Distance(5000.0), SpeedUnit.KMH).distance!!, 0.001)
    }

    @Test
    fun `every goal makes a valid workout`() {
        listOf(JustRunGoal.None, JustRunGoal.Time(600), JustRunGoal.Distance(1000.0)).forEach { goal ->
            val workout = justRunWorkout("Just run", SpeedUnit.KMH, 5.0, 0.0, goal)
            WorkoutJson.validate(workout)
            assertTrue(WorkoutPlan.of(workout).segments.isNotEmpty())
        }
    }
}
