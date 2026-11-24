package com.example.ftmstreadmill.data

import com.example.ftmstreadmill.workout.io.WorkoutFormatException
import com.example.ftmstreadmill.workout.model.EndReason
import com.example.ftmstreadmill.workout.model.SegmentResult
import com.example.ftmstreadmill.workout.model.Session
import com.example.ftmstreadmill.workout.model.SpeedSample
import com.example.ftmstreadmill.workout.model.Workout
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Everything worth keeping, in one JSON file: saved workouts (with favorites) and the whole history. */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = 1,
    val createdAt: Long,
    val workouts: List<BackupWorkout>,
    val sessions: List<BackupSession>,
) {
    companion object {
        const val FORMAT = "ftms-backup"
    }
}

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

data class RestoreResult(val workouts: Int, val sessions: Int)

object BackupJson {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    fun encode(workouts: List<SavedWorkout>, sessions: List<Session>, now: Long): String = json.encodeToString(
        BackupFile.serializer(),
        BackupFile(
            createdAt = now,
            workouts = workouts.map { BackupWorkout(it.workout, it.favorite, it.lastUsedAt) },
            sessions = sessions.map {
                BackupSession(
                    it.workoutName, it.startedAt, it.endedAt, it.activeSec, it.distanceMeters, it.kcal,
                    it.endReason.name, it.workout, it.segments, it.samples, it.healthConnectExported,
                )
            },
        ),
    )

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
) {
    suspend fun export(now: Long = System.currentTimeMillis()): String =
        BackupJson.encode(workouts.workouts.first(), history.sessions.first(), now)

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
        return RestoreResult(addedWorkouts, addedSessions)
    }
}
