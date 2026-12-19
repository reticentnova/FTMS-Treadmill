package com.example.ftmstreadmill.workout.io

import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Workout
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.DayOfWeek

/** One run in a program file: a workout plus an optional line shown once it's done. */
data class TemplateRun(val workout: Workout, val milestone: String? = null)

/** A program as read from a file, before it has ids, dates or progress. */
data class ProgramTemplate(
    val name: String,
    val goal: String?,
    val runDays: RunDays,
    val reminderMinute: Int?,
    val weeks: List<List<TemplateRun>>,
) {
    val runCount: Int get() = weeks.sumOf { it.size }
}

/**
 * Reads the program file format (`"format": "ftms-program"`). Each week is either `{ "runs": [ workout, ... ] }`
 * or `{ "repeat": 3, "run": workout }` for a week that runs the same workout several times. A run is a normal
 * `ftms-workout` object; it may carry a `"milestone"` line. `"runDays"` lists weekday names and `"reminder"` is a
 * 24-hour `"H:mm"` time.
 */
object ProgramJson {
    const val FORMAT = "ftms-program"
    const val VERSION = 1

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = true
        allowTrailingComma = true
        allowComments = true
    }

    /** Decodes and validates. Throws [WorkoutFormatException] with a readable message. */
    fun decode(text: String): ProgramTemplate {
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: SerializationException) {
            null
        } ?: throw WorkoutFormatException("This file isn't a program.")
        if (root.string("format") != FORMAT) throw WorkoutFormatException("This file isn't a program.")
        val name = root.string("name")?.takeIf { it.isNotBlank() } ?: throw WorkoutFormatException("A program needs a name")
        val weeksJson = root["weeks"] as? JsonArray ?: throw WorkoutFormatException("\"$name\" has no weeks")
        val weeks = weeksJson.mapIndexed { i, element ->
            val week = element as? JsonObject ?: throw WorkoutFormatException("\"$name\", week ${i + 1} isn't an object")
            val label = "\"$name\", week ${i + 1}"
            val runs = week["runs"]
            val repeatRun = week["run"]
            when {
                runs is JsonArray -> runs.mapIndexed { j, r -> run(r as? JsonObject, "$label, run ${j + 1}") }
                repeatRun is JsonObject -> {
                    val times = (week["repeat"] as? JsonPrimitive)?.intOrNull
                        ?: throw WorkoutFormatException("$label needs \"runs\" or a \"repeat\" count")
                    if (times !in 1..14) throw WorkoutFormatException("$label repeats $times times; use 1 to 14")
                    val one = run(repeatRun, "$label run")
                    List(times) { one }
                }
                else -> throw WorkoutFormatException("$label needs \"runs\" or \"repeat\" and \"run\"")
            }.also { if (it.isEmpty()) throw WorkoutFormatException("$label has no runs") }
        }
        if (weeks.isEmpty()) throw WorkoutFormatException("\"$name\" has no weeks")
        val runDays = (root["runDays"] as? JsonArray)?.map { day ->
            val text = day.jsonPrimitive.contentOrNull.orEmpty()
            runCatching { DayOfWeek.valueOf(text.uppercase()) }.getOrNull()
                ?: throw WorkoutFormatException("\"$name\": \"$text\" isn't a weekday")
        }?.let { RunDays.of(it) } ?: RunDays.NONE
        return ProgramTemplate(
            name = name,
            goal = root.string("goal")?.takeIf { it.isNotBlank() },
            runDays = runDays,
            reminderMinute = root.string("reminder")?.let { parseTime(it, name) },
            weeks = weeks,
        )
    }

    private fun run(obj: JsonObject?, label: String): TemplateRun {
        obj ?: throw WorkoutFormatException("$label isn't a workout")
        val workout = try {
            json.decodeFromJsonElement<Workout>(obj)
        } catch (e: SerializationException) {
            throw WorkoutFormatException("$label: ${e.message?.substringBefore('\n')}")
        } catch (e: IllegalArgumentException) {
            throw WorkoutFormatException("$label: ${e.message}")
        }
        WorkoutJson.validate(workout)
        return TemplateRun(workout, obj.string("milestone")?.takeIf { it.isNotBlank() })
    }

    private fun parseTime(text: String, name: String): Int {
        val parts = text.split(':')
        val h = parts.getOrNull(0)?.toIntOrNull()
        val m = parts.getOrNull(1)?.toIntOrNull()
        if (parts.size != 2 || h == null || m == null || h !in 0..23 || m !in 0..59) {
            throw WorkoutFormatException("\"$name\": reminder \"$text\" isn't a time like 6:30 or 18:00")
        }
        return h * 60 + m
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}
