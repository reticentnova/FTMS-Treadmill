package com.example.ftmstreadmill.workout.model

import com.example.ftmstreadmill.workout.io.DurationSerializer
import com.example.ftmstreadmill.workout.io.WorkoutStepSerializer
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * A workout exactly as it appears in an exported `.json` file. Speeds are in [units] so a file
 * written in mph stays readable in mph; convert with [SpeedUnit.toKmh] before driving the treadmill.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Workout(
    @EncodeDefault val format: String = FORMAT,
    @EncodeDefault val version: Int = VERSION,
    val name: String,
    val description: String? = null,
    @EncodeDefault val units: SpeedUnit = SpeedUnit.MPH,
    val warmup: Segment? = null,
    val intervals: List<WorkoutStep> = emptyList(),
    val cooldown: Segment? = null,
) {
    companion object {
        const val FORMAT = "ftms-workout"
        /** 2 added distance and open-ended segments; version 1 files still load. */
        const val VERSION = 2
    }
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
enum class SpeedUnit {
    @SerialName("mph") @JsonNames("MPH", "mi/h") MPH,
    @SerialName("km/h") @JsonNames("kmh", "kph", "KMH", "km/h") KMH;

    fun toKmh(value: Double): Double = if (this == MPH) value * KM_PER_MILE else value

    fun fromKmh(kmh: Double): Double = if (this == MPH) kmh / KM_PER_MILE else kmh

    /** Segment distances are in miles for mph workouts and kilometers for km/h ones. */
    fun distanceToMeters(value: Double): Double = if (this == MPH) value * METERS_PER_MILE else value * 1000.0

    fun distanceFromMeters(meters: Double): Double = if (this == MPH) meters / METERS_PER_MILE else meters / 1000.0

    companion object {
        const val KM_PER_MILE = 1.609344
        const val METERS_PER_MILE = 1609.344
    }
}

/** What ends a segment. */
enum class SegmentEnd { TIME, DISTANCE, OPEN }

/** One step of a workout. In JSON an interval is a plain object; a repeat block has a `"repeat"` count. */
@Serializable(with = WorkoutStepSerializer::class)
sealed interface WorkoutStep

/**
 * A constant speed/incline period: an interval, warmup or cooldown. It ends after [durationSec], after [distance]
 * (miles or kilometers, matching the workout's units), or, with neither, when the runner taps Skip.
 */
@Serializable
data class Segment(
    val name: String? = null,
    @Serializable(with = DurationSerializer::class)
    @SerialName("duration") val durationSec: Int = 0,
    val speed: Double,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val incline: Double = 0.0,
    val distance: Double? = null,
) : WorkoutStep {
    val ends: SegmentEnd
        get() = when {
            distance != null -> SegmentEnd.DISTANCE
            durationSec > 0 -> SegmentEnd.TIME
            else -> SegmentEnd.OPEN
        }
}

/** [intervals] run in order, [times] times over. */
@Serializable
data class Repeat(
    @SerialName("repeat") val times: Int,
    val intervals: List<Segment>,
) : WorkoutStep
