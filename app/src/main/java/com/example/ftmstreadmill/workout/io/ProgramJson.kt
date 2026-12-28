package com.example.ftmstreadmill.workout.io

import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Workout
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.DayOfWeek
import java.util.Locale

/** One run in a program file: a workout plus an optional line shown once it's done. */
data class TemplateRun(val workout: Workout, val milestone: String? = null)

/** A program as it is in a file, without ids, dates or progress. */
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
 * The plan to share. Repeating a week is one runner's pace, not part of the plan, so a week run again is left out.
 * One that was changed since is kept as a week of its own, so no run is lost.
 */
fun Program.toTemplate(): ProgramTemplate {
    val shared = mutableListOf<List<TemplateRun>>()
    weeks.forEach { week ->
        val again = week.first().isRepeat && shared.lastOrNull()?.let { week.repeats(it) } == true
        if (!again) shared += week.map { TemplateRun(it.workout, it.milestone) }
    }
    return ProgramTemplate(name, goal, runDays, reminderMinute, shared)
}

private fun List<ProgramItem>.repeats(before: List<TemplateRun>): Boolean =
    size == before.size && zip(before).all { (run, original) ->
        run.workout == original.workout && (run.milestone == null || run.milestone == original.milestone)
    }

/**
 * Reads and writes the program file format (`"format": "ftms-program"`). Each week is either
 * `{ "runs": [ workout, ... ] }` or `{ "repeat": 3, "run": workout }` for a week that runs the same workout several
 * times. A run is a normal `ftms-workout` object; it may carry a `"milestone"` line. `"runDays"` lists weekday names
 * and `"reminder"` is a 24-hour `"H:mm"` time.
 */
object ProgramJson {
    const val FORMAT = "ftms-program"
    const val VERSION = 1

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = true
        allowTrailingComma = true
        allowComments = true
    }

    fun encode(program: ProgramTemplate): String {
        val root = buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("name", program.name)
            program.goal?.let { put("goal", it) }
            if (!program.runDays.isEmpty) putJsonArray("runDays") { program.runDays.days.forEach { add(it.name) } }
            program.reminderMinute?.let { put("reminder", "%d:%02d".format(Locale.US, it / 60, it % 60)) }
            putJsonArray("weeks") { program.weeks.forEach { add(encodeWeek(it)) } }
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    private fun encodeWeek(runs: List<TemplateRun>): JsonObject = buildJsonObject {
        if (runs.size in 2..MAX_REPEATS && runs.distinct().size == 1) {
            put("repeat", runs.size)
            put("run", encodeRun(runs.first()))
        } else {
            putJsonArray("runs") { runs.forEach { add(encodeRun(it)) } }
        }
    }

    private fun encodeRun(run: TemplateRun): JsonObject = buildJsonObject {
        (json.encodeToJsonElement(run.workout) as JsonObject).forEach { (key, value) -> put(key, value) }
        run.milestone?.let { put("milestone", it) }
    }

    /** True for a file that says it's a program, even one [decode] would then reject as damaged, e.g. cut short. */
    fun isProgram(text: String): Boolean = try {
        (json.parseToJsonElement(text) as? JsonObject)?.string("format") == FORMAT
    } catch (e: SerializationException) {
        formatEntry.containsMatchIn(text)
    }

    private val formatEntry = Regex("\"format\"\\s*:\\s*\"$FORMAT\"")

    /** Decodes and validates. Throws [WorkoutFormatException] with a readable message. */
    fun decode(text: String): ProgramTemplate {
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: SerializationException) {
            throw WorkoutFormatException("This program file is damaged and can't be read.")
        } ?: throw WorkoutFormatException("This file isn't a program.")
        if (root.string("format") != FORMAT) throw WorkoutFormatException("This file isn't a program.")
        val budget = FileBudget("This program is too big to open.")
        budget.checkText(root)
        val name = root.string("name")?.takeIf { it.isNotBlank() } ?: throw WorkoutFormatException("A program needs a name")
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: VERSION
        if (version > VERSION) {
            throw WorkoutFormatException("\"$name\" was made by a newer version of the app (format version $version)")
        }
        val weeksJson = root["weeks"] as? JsonArray ?: throw WorkoutFormatException("\"$name\" has no weeks")
        val weeks = weeksJson.mapIndexed { i, element ->
            val week = element as? JsonObject ?: throw WorkoutFormatException("\"$name\", week ${i + 1} can't be read")
            val label = "\"$name\", week ${i + 1}"
            val runs = week["runs"]
            val repeatRun = week["run"]
            when {
                runs is JsonArray -> runs.mapIndexed { j, r ->
                    run(r as? JsonObject, "$label, run ${j + 1}").also { budget.add(it.workout) }
                }
                repeatRun is JsonObject -> {
                    val times = (week["repeat"] as? JsonPrimitive)?.intOrNull
                        ?: throw WorkoutFormatException("$label needs \"runs\" or a \"repeat\" count")
                    if (times !in 1..MAX_REPEATS) throw WorkoutFormatException("$label repeats $times times; use 1 to $MAX_REPEATS")
                    val one = run(repeatRun, "$label run")
                    budget.add(one.workout, times)
                    List(times) { one }
                }
                else -> throw WorkoutFormatException("$label needs \"runs\" or \"repeat\" and \"run\"")
            }.also { if (it.isEmpty()) throw WorkoutFormatException("$label has no runs") }
        }
        if (weeks.isEmpty()) throw WorkoutFormatException("\"$name\" has no weeks")
        val runDays = (root["runDays"] as? JsonArray)?.map { day ->
            val text = (day as? JsonPrimitive)?.contentOrNull.orEmpty()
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
            throw WorkoutFormatException("$label can't be read")
        } catch (e: IllegalArgumentException) {
            throw WorkoutFormatException("$label can't be read")
        }
        try {
            WorkoutJson.validate(workout)
        } catch (e: WorkoutFormatException) {
            throw WorkoutFormatException("$label: ${e.message}")
        }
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

    private const val MAX_REPEATS = 14
}
