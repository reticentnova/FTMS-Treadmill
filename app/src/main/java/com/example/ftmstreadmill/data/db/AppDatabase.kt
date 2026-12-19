package com.example.ftmstreadmill.data.db

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** A saved workout. [json] is the exact export format, so import/export never needs a separate mapping. */
@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val json: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long? = null,
    /** Starred in the library; starred workouts sort first. Added in database version 2. */
    @ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
)

/** A finished (or ended early) workout run. JSON columns hold the plan and per-segment results. */
@Entity(tableName = "workout_sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long?,
    val workoutName: String,
    val startedAt: Long,
    val endedAt: Long,
    val activeSec: Int,
    val distanceMeters: Int?,
    val kcal: Int?,
    val completed: Boolean,
    val endReason: String,
    val workoutJson: String,
    val segmentsJson: String,
    val samplesJson: String,
    val healthConnectExported: Boolean = false,
    /** The program run this session was for, if any. Added in database version 3. */
    val programItemId: Long? = null,
)

/** A program: weeks of runs toward a goal. Its runs are [ProgramItemEntity] rows. Added in database version 3. */
@Entity(tableName = "programs")
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val goal: String?,
    val presetId: String?,
    /** A [com.example.ftmstreadmill.workout.model.ProgramStatus] name. */
    val status: String,
    /** A [com.example.ftmstreadmill.workout.model.RunDays] bitmask. */
    val runDays: Int,
    val reminderMinute: Int?,
    val createdAt: Long,
    val updatedAt: Long,
)

/** One run of a program, holding its own copy of the workout. Added in database version 3. */
@Entity(
    tableName = "program_items",
    foreignKeys = [ForeignKey(ProgramEntity::class, ["id"], ["programId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("programId")],
)
data class ProgramItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long,
    val week: Int,
    val position: Int,
    val displayWeek: Int,
    val isRepeat: Boolean,
    val workoutJson: String,
    val sourceWorkoutId: Long?,
    /** Epoch day. */
    val plannedDate: Long?,
    val doneAt: Long?,
    val sessionId: Long?,
    val milestone: String?,
)

data class ProgramWithItems(
    @Embedded val program: ProgramEntity,
    @Relation(parentColumn = "id", entityColumn = "programId") val items: List<ProgramItemEntity>,
)

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workouts ORDER BY COALESCE(lastUsedAt, updatedAt) DESC")
    fun observeAll(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts WHERE id = :id")
    fun observe(id: Long): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun get(id: Long): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE id IN (:ids)")
    suspend fun getAll(ids: List<Long>): List<WorkoutEntity>

    @Query("SELECT * FROM workouts ORDER BY name")
    suspend fun getEverything(): List<WorkoutEntity>

    @Query("SELECT name FROM workouts")
    suspend fun names(): List<String>

    @Insert
    suspend fun insert(entity: WorkoutEntity): Long

    @Update
    suspend fun update(entity: WorkoutEntity)

    @Query("UPDATE workouts SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE workouts SET lastUsedAt = :time WHERE id = :id")
    suspend fun markUsed(id: Long, time: Long)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM workout_sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    fun observe(id: Long): Flow<SessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun get(id: Long): SessionEntity?

    @Insert
    suspend fun insert(entity: SessionEntity): Long

    @Query("UPDATE workout_sessions SET healthConnectExported = 1 WHERE id = :id")
    suspend fun markExported(id: Long)

    @Query("DELETE FROM workout_sessions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE workout_sessions SET programItemId = :itemId WHERE id = :id")
    suspend fun setProgramItem(id: Long, itemId: Long?)
}

@Dao
interface ProgramDao {
    @Transaction
    @Query("SELECT * FROM programs ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProgramWithItems>>

    @Transaction
    @Query("SELECT * FROM programs WHERE id = :id")
    fun observe(id: Long): Flow<ProgramWithItems?>

    @Transaction
    @Query("SELECT * FROM programs WHERE id = :id")
    suspend fun get(id: Long): ProgramWithItems?

    @Transaction
    @Query("SELECT * FROM programs ORDER BY createdAt")
    suspend fun getEverything(): List<ProgramWithItems>

    @Query("SELECT * FROM program_items WHERE id = :id")
    suspend fun getItem(id: Long): ProgramItemEntity?

    @Insert
    suspend fun insertProgram(entity: ProgramEntity): Long

    @Update
    suspend fun updateProgram(entity: ProgramEntity)

    @Query("UPDATE programs SET status = 'PAUSED' WHERE status = 'ACTIVE' AND id != :keepId")
    suspend fun pauseActiveExcept(keepId: Long)

    @Insert
    suspend fun insertItems(items: List<ProgramItemEntity>): List<Long>

    @Update
    suspend fun updateItems(items: List<ProgramItemEntity>)

    @Query("DELETE FROM program_items WHERE id IN (:ids)")
    suspend fun deleteItems(ids: List<Long>)

    @Query("DELETE FROM programs WHERE id = :id")
    suspend fun deleteProgram(id: Long)
}

@Database(
    entities = [WorkoutEntity::class, SessionEntity::class, ProgramEntity::class, ProgramItemEntity::class],
    version = 3,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
    abstract fun sessionDao(): SessionDao
    abstract fun programDao(): ProgramDao

    companion object {
        const val NAME = "ftms.db"
    }
}
