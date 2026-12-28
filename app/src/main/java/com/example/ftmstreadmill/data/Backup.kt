package com.example.ftmstreadmill.data

import com.example.ftmstreadmill.workout.io.WorkoutFormatException
import com.example.ftmstreadmill.workout.model.EndReason
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.SegmentResult
import com.example.ftmstreadmill.workout.model.Session
import com.example.ftmstreadmill.workout.model.SpeedSample
import com.example.ftmstreadmill.workout.model.Workout
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything worth keeping, in one JSON file: saved workouts (with favorites), the whole history and, from
 * version 2, programs with their progress. Version 1 files still restore.
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val createdAt: Long,
    val workouts: List<BackupWorkout>,
    val sessions: List<BackupSession>,
    val programs: List<BackupProgram> = emptyList(),
) {
    companion object {
        const val FORMAT = "ftms-backup"
        const val VERSION = 2
    }
}

@Serializable
data class BackupProgram(
    val name: String,
    val goal: String? = null,
    val presetId: String? = null,
    val status: String,
    val runDays: Int,
    val reminderMinute: Int? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val items: List<BackupProgramItem>,
)

/** A program run. The session that completed it is found again by its start time. */
@Serializable
data class BackupProgramItem(
    val week: Int,
    val position: Int,
    val displayWeek: Int,
    val isRepeat: Boolean = false,
    val workout: Workout,
    /** Epoch day. */
    val plannedDate: Long? = null,
    val doneAt: Long? = null,
    val sessionStartedAt: Long? = null,
    val milestone: String? = null,
)

@Serializable
data class BackupWorkout(val workout: Workout, val favorite: Boolean = false, val lastUsedAt: Long? = null)

@Serializable
data class BackupSession(
    val workoutName: String,
    val startedAt: Long,
    val endedAt: Long,
    val activeSec: Int,
    val distanceMeters: Int?,
    val kcal: Int?,
    val endReason: String,
    val workout: Workout?,
    val segments: List<SegmentResult>,
    val samples: List<SpeedSample>,
    val healthConnectExported: Boolean,
)

data class RestoreResult(val workouts: Int, val sessions: Int, val programs: Int = 0)

object BackupJson {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    fun encode(
        workouts: List<SavedWorkout>,
        sessions: List<Session>,
        now: Long,
        programs: List<Program> = emptyList(),
    ): String {
        val sessionStarts = sessions.associate { it.id to it.startedAt }
        val file = BackupFile(
            createdAt = now,
            workouts = workouts.map { BackupWorkout(it.workout, it.favorite, it.lastUsedAt) },
            sessions = sessions.map {
                BackupSession(
                    it.workoutName, it.startedAt, it.endedAt, it.activeSec, it.distanceMeters, it.kcal,
                    it.endReason.name, it.workout, it.segments, it.samples, it.healthConnectExported,
                )
            },
            programs = programs.map { p ->
                BackupProgram(
                    p.name, p.goal, p.presetId, p.status.name, p.runDays.mask, p.reminderMinute, p.createdAt, p.updatedAt,
                    p.items.map {
                        BackupProgramItem(
                            it.week, it.position, it.displayWeek, it.isRepeat, it.workout, it.plannedDate?.toEpochDay(),
                            it.doneAt, it.sessionId?.let(sessionStarts::get), it.milestone,
                        )
                    },
                )
            },
        )
        return json.encodeToString(BackupFile.serializer(), file)
    }

    /** True for a file that says it's a backup, even one [decode] would then reject as damaged. */
    fun isBackup(text: String): Boolean = try {
        val root = json.parseToJsonElement(text) as? JsonObject
        (root?.get("format") as? JsonPrimitive)?.contentOrNull == BackupFile.FORMAT
    } catch (e: SerializationException) {
        false
    }

    /** Throws [WorkoutFormatException] with a readable message when the file isn't a backup. */
    fun decode(text: String): BackupFile {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            throw WorkoutFormatException("This file isn't an FTMS Treadmill backup.")
        } catch (e: IllegalArgumentException) {
            throw WorkoutFormatException("This file isn't an FTMS Treadmill backup.")
        }
        if (file.format != BackupFile.FORMAT) throw WorkoutFormatException("This file isn't an FTMS Treadmill backup.")
        return file
    }

    /** The program as it was, with session links resolved through [sessionIdsByStart]; ids are left 0. */
    fun BackupProgram.toProgram(sessionIdsByStart: Map<Long, Long>) = Program(
        id = 0, name = name, goal = goal, presetId = presetId,
        status = runCatching { ProgramStatus.valueOf(status) }.getOrDefault(ProgramStatus.PAUSED),
        runDays = RunDays(runDays), reminderMinute = reminderMinute, createdAt = createdAt, updatedAt = updatedAt,
        items = items.map {
            ProgramItem(
                id = 0, programId = 0, week = it.week, position = it.position, displayWeek = it.displayWeek,
                isRepeat = it.isRepeat, workout = it.workout, sourceWorkoutId = null,
                plannedDate = it.plannedDate?.let(LocalDate::ofEpochDay), doneAt = it.doneAt,
                sessionId = it.sessionStartedAt?.let(sessionIdsByStart::get), milestone = it.milestone,
            )
        },
    )

    fun BackupSession.toSession() = Session(
        id = 0, workoutId = null, workoutName = workoutName, startedAt = startedAt, endedAt = endedAt,
        activeSec = activeSec, distanceMeters = distanceMeters, kcal = kcal,
        endReason = runCatching { EndReason.valueOf(endReason) }.getOrDefault(EndReason.ENDED_IN_APP),
        workout = workout, segments = segments, samples = samples, healthConnectExported = healthConnectExported,
    )
}

/**
 * Backs up and restores through [BackupJson]. Restoring adds what's missing and never deletes: sessions already
 * present (same start time) and workouts with the same name and content are skipped, so restoring twice is safe.
 */
@Singleton
class BackupManager @Inject constructor(
    private val workouts: WorkoutRepository,
    private val history: HistoryRepository,
    private val programs: ProgramRepository,
) {
    suspend fun export(now: Long = System.currentTimeMillis()): String =
        BackupJson.encode(workouts.workouts.first(), history.sessions.first(), now, programs.getEverything())

    suspend fun restore(text: String): RestoreResult {
        val file = BackupJson.decode(text)
        val existingWorkouts = workouts.workouts.first().map { it.workout }.toSet()
        var addedWorkouts = 0
        file.workouts.forEach { w ->
            if (w.workout !in existingWorkouts) {
                val id = workouts.save(null, w.workout)
                if (w.favorite) workouts.setFavorite(id, true)
                addedWorkouts++
            }
        }
        val existingStarts = history.sessions.first().map { it.startedAt }.toSet()
        var addedSessions = 0
        with(BackupJson) {
            file.sessions.filter { it.startedAt !in existingStarts }.forEach {
                history.insert(it.toSession())
                addedSessions++
            }
        }
        // Programs already here (same name and start time) are skipped; restored runs link back to their sessions.
        val existingPrograms = programs.getEverything().map { it.name to it.createdAt }.toSet()
        val sessionIdsByStart = history.sessions.first().associate { it.startedAt to it.id }
        var addedPrograms = 0
        with(BackupJson) {
            file.programs.filter { (it.name to it.createdAt) !in existingPrograms }.forEach { backup ->
                val id = programs.restore(backup.toProgram(sessionIdsByStart))
                programs.get(id)?.items?.forEach { item -> item.sessionId?.let { history.setProgramItem(it, item.id) } }
                addedPrograms++
            }
        }
        return RestoreResult(addedWorkouts, addedSessions, addedPrograms)
    }
}
