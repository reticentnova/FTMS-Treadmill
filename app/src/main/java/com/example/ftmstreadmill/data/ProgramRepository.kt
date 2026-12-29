package com.example.ftmstreadmill.data

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.ftmstreadmill.data.db.AppDatabase
import com.example.ftmstreadmill.data.db.ProgramDao
import com.example.ftmstreadmill.data.db.ProgramEntity
import com.example.ftmstreadmill.data.db.ProgramItemEntity
import com.example.ftmstreadmill.data.db.ProgramWithItems
import com.example.ftmstreadmill.workout.Clock
import com.example.ftmstreadmill.workout.EditWeek
import com.example.ftmstreadmill.workout.ProgramEdit
import com.example.ftmstreadmill.workout.ProgramScheduler
import com.example.ftmstreadmill.workout.io.ProgramJson
import com.example.ftmstreadmill.workout.io.ProgramTemplate
import com.example.ftmstreadmill.workout.io.WorkoutFormatException
import com.example.ftmstreadmill.workout.io.WorkoutJson
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Workout
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** A program bundled in `assets/programs`. [id] is the file name without `.json`. */
data class PresetProgram(val id: String, val template: ProgramTemplate)

/** Names a program run, e.g. "Couch to 5k: Week 5, run 3". [position] is 0-based. */
data class ProgramRunLabel(val programName: String, val displayWeek: Int, val position: Int, val isRepeat: Boolean)

/** One run for a new program: a workout and the library workout it was copied from, if any. */
data class DraftRun(val workout: Workout, val sourceWorkoutId: Long? = null, val milestone: String? = null)

/**
 * Programs and their progress. Every change that affects dates goes through [ProgramScheduler] and is written in
 * one transaction, so the stored dates are always the ones the calendar, the Today card and reminders show.
 */
@Singleton
class ProgramRepository @Inject constructor(
    private val db: AppDatabase,
    private val dao: ProgramDao,
    private val clock: Clock,
    @ApplicationContext private val context: Context,
) {
    val programs: Flow<List<Program>> = dao.observeAll().map { list -> list.map { it.toProgram() } }

    fun observe(id: Long): Flow<Program?> = dao.observe(id).map { it?.toProgram() }

    suspend fun get(id: Long): Program? = dao.get(id)?.toProgram()

    suspend fun getEverything(): List<Program> = dao.getEverything().map { it.toProgram() }

    fun today(): LocalDate = Instant.ofEpochMilli(clock.wallMs()).atZone(ZoneId.systemDefault()).toLocalDate()

    // ---- Presets ---------------------------------------------------------------------------------------------

    suspend fun presets(): List<PresetProgram> = withContext(Dispatchers.IO) {
        presetCache ?: loadPresets().also { presetCache = it }
    }

    @Volatile private var presetCache: List<PresetProgram>? = null

    private fun loadPresets(): List<PresetProgram> {
        val files = context.assets.list(PRESET_DIR).orEmpty().filter { it.endsWith(".json") }.sorted()
        return files.mapNotNull { file ->
            try {
                val text = context.assets.open("$PRESET_DIR/$file").bufferedReader().use { it.readText() }
                PresetProgram(file.removeSuffix(".json"), ProgramJson.decode(text))
            } catch (e: WorkoutFormatException) {
                Log.e(TAG, "Bad program preset $file", e)
                null
            }
        }
    }

    /** Starts a copy of a bundled program as the active program. Returns its id, or null for an unknown preset. */
    suspend fun startPreset(presetId: String): Long? {
        val preset = presets().firstOrNull { it.id == presetId } ?: return null
        val t = preset.template
        return create(
            name = t.name, goal = t.goal, presetId = preset.id, runDays = t.runDays, reminderMinute = t.reminderMinute,
            weeks = t.draftWeeks(),
        )
    }

    private fun ProgramTemplate.draftWeeks() = weeks.map { week -> week.map { DraftRun(it.workout, milestone = it.milestone) } }

    // ---- Creating and status ---------------------------------------------------------------------------------

    /** Creates a program from its weeks of runs. With [activate] it becomes the one active program. */
    suspend fun create(
        name: String,
        goal: String?,
        weeks: List<List<DraftRun>>,
        runDays: RunDays,
        reminderMinute: Int?,
        presetId: String? = null,
        activate: Boolean = true,
    ): Long = db.withTransaction {
        val now = clock.wallMs()
        val id = dao.insertProgram(
            ProgramEntity(
                name = name, goal = goal, presetId = presetId,
                status = (if (activate) ProgramStatus.ACTIVE else ProgramStatus.PAUSED).name,
                runDays = runDays.mask, reminderMinute = reminderMinute, createdAt = now, updatedAt = now,
            ),
        )
        if (activate) dao.pauseActiveExcept(id)
        val items = weeks.filter { it.isNotEmpty() }.flatMapIndexed { w, week ->
            week.mapIndexed { p, run ->
                ProgramItem(
                    id = 0, programId = id, week = w, position = p, displayWeek = w + 1, isRepeat = false,
                    workout = run.workout, sourceWorkoutId = run.sourceWorkoutId, plannedDate = null,
                    doneAt = null, sessionId = null, milestone = run.milestone,
                )
            }
        }
        dao.insertItems(ProgramScheduler.reflow(items, runDays, today()).map { it.toEntity() })
        id
    }

    /**
     * Adds the program in a program file's [text] and has the Programs tab show it. It starts paused, so opening a
     * file never replaces the active program or turns on reminders. Returns the name it was saved with.
     */
    suspend fun import(text: String): String {
        val t = withContext(Dispatchers.Default) { ProgramJson.decode(text) }
        val (id, name) = db.withTransaction {
            val name = uniqueName(t.name, dao.getEverything().map { it.program.name }.toSet())
            create(name, t.goal, t.draftWeeks(), t.runDays, t.reminderMinute, activate = false) to name
        }
        focus.value = id
        return name
    }

    /** Makes [id] the active program and pauses the one that was active. One not started yet starts from today. */
    suspend fun activate(id: Long) = db.withTransaction {
        val stored = dao.get(id) ?: return@withTransaction
        val program = stored.program
        if (program.status == ProgramStatus.FINISHED.name) return@withTransaction
        val items = stored.items.mapNotNull { it.toItem() }
        val planned = ProgramScheduler.replanUnstarted(items, RunDays(program.runDays), today())
        if (planned != items) writeItems(stored, planned)
        dao.updateProgram(program.copy(status = ProgramStatus.ACTIVE.name, updatedAt = clock.wallMs()))
        dao.pauseActiveExcept(id)
    }

    /** Keeps progress and the calendar; a paused program sends no reminders. */
    suspend fun pause(id: Long) = db.withTransaction {
        val program = dao.get(id)?.program ?: return@withTransaction
        if (program.status != ProgramStatus.ACTIVE.name) return@withTransaction
        dao.updateProgram(program.copy(status = ProgramStatus.PAUSED.name, updatedAt = clock.wallMs()))
    }

    /** Deletes a program and returns it, so the caller can offer Undo with [restore]. */
    suspend fun delete(id: Long): Program? = db.withTransaction {
        val program = dao.get(id)?.toProgram() ?: return@withTransaction null
        dao.deleteProgram(id)
        program
    }

    /** Puts back a program from [delete] or a backup, with its progress and dates. Returns the new id. */
    suspend fun restore(program: Program): Long = db.withTransaction {
        val id = dao.insertProgram(program.toEntity().copy(id = 0))
        if (program.status == ProgramStatus.ACTIVE) dao.pauseActiveExcept(id)
        dao.insertItems(program.items.map { it.copy(id = 0, programId = id).toEntity() })
        id
    }

    // ---- Progress ----------------------------------------------------------------------------------------------

    /**
     * Marks a run done or not done. [sessionId] links the run that completed it. After a run is done, the next
     * one keeps its date unless that date has passed, in which case it moves to the next run day after today.
     */
    suspend fun setDone(itemId: Long, done: Boolean, sessionId: Long? = null) = db.withTransaction {
        val item = dao.getItem(itemId) ?: return@withTransaction
        val program = dao.get(item.programId) ?: return@withTransaction
        val now = clock.wallMs()
        val items = program.items.mapNotNull { it.toItem() }.map {
            if (it.id != itemId) it
            else it.copy(doneAt = if (done) now else null, sessionId = if (done) sessionId ?: it.sessionId else null)
        }
        val runDays = RunDays(program.program.runDays)
        val from = if (done) today().plusDays(1) else today()
        val updated = ProgramScheduler.reflowKeepingAhead(items, runDays, from)
        writeItems(program, updated)
        val finished = updated.all { it.done }
        val status = when {
            finished -> ProgramStatus.FINISHED.name
            program.program.status == ProgramStatus.FINISHED.name -> ProgramStatus.PAUSED.name
            else -> program.program.status
        }
        dao.updateProgram(program.program.copy(status = status, updatedAt = now))
    }

    /** Moves one run to [date]; the runs after it follow on the run days after it. */
    suspend fun move(itemId: Long, date: LocalDate) = db.withTransaction {
        val item = dao.getItem(itemId) ?: return@withTransaction
        val program = dao.get(item.programId) ?: return@withTransaction
        val runDays = RunDays(program.program.runDays)
        if (runDays.isEmpty) return@withTransaction
        writeItems(program, ProgramScheduler.move(program.items.mapNotNull { it.toItem() }, itemId, date, runDays))
        touch(program.program)
    }

    /** Runs a week again before moving on: inserts a copy of [week] right after it. */
    suspend fun repeatWeek(programId: Long, week: Int) = db.withTransaction {
        val program = dao.get(programId) ?: return@withTransaction
        val updated = ProgramScheduler.repeatWeek(
            program.items.mapNotNull { it.toItem() }, week, RunDays(program.program.runDays), today(),
        )
        writeItems(program, updated)
        touch(program.program)
    }

    /** Saves run days and the reminder time, and plans the remaining runs again from today. */
    suspend fun saveSchedule(programId: Long, runDays: RunDays, reminderMinute: Int?) = db.withTransaction {
        val program = dao.get(programId) ?: return@withTransaction
        writeItems(program, ProgramScheduler.reflow(program.items.mapNotNull { it.toItem() }, runDays, today()))
        dao.updateProgram(
            program.program.copy(runDays = runDays.mask, reminderMinute = reminderMinute, updatedAt = clock.wallMs()),
        )
    }

    /** After a missed run: plans the remaining runs again from today, so the next run is today if it's a run day. */
    suspend fun moveBack(programId: Long) = db.withTransaction {
        val program = dao.get(programId) ?: return@withTransaction
        val runDays = RunDays(program.program.runDays)
        if (runDays.isEmpty) return@withTransaction
        val items = program.items.mapNotNull { it.toItem() }
        val next = items.sortedWith(compareBy({ it.week }, { it.position })).firstOrNull { !it.done }
        val today = today()
        // Run it today even when today isn't a run day: the user is catching up.
        writeItems(program, ProgramScheduler.reflow(items, runDays, today, startWith = today.takeIf { next != null }))
        touch(program.program)
    }

    /**
     * A program the Programs tab should show next, e.g. one just built. The tab takes it and clears it.
     */
    val focus = MutableStateFlow<Long?>(null)

    suspend fun getItem(itemId: Long): ProgramItem? = dao.getItem(itemId)?.toItem()

    /**
     * Saves the builder's version of a program. Runs keep their progress by id; new runs have id 0. Done runs keep
     * their dates and the rest are planned again, keeping the next run's date when it still fits.
     */
    suspend fun update(
        programId: Long,
        name: String,
        goal: String?,
        weeks: List<EditWeek>,
        runDays: RunDays,
        reminderMinute: Int?,
    ) = db.withTransaction {
        val program = dao.get(programId) ?: return@withTransaction
        val existing = program.items.mapNotNull { it.toItem() }.associateBy { it.id }
        val merged = weeks.map { week ->
            week.copy(
                runs = week.runs.map { run ->
                    existing[run.id]?.let { run.copy(doneAt = it.doneAt, sessionId = it.sessionId, plannedDate = it.plannedDate) }
                        ?: run.copy(id = 0, doneAt = null, sessionId = null, plannedDate = null)
                },
            )
        }
        val updated = ProgramScheduler.reflowKeepingAhead(ProgramEdit.layout(programId, merged), runDays, today())
        writeItems(program, updated)
        dao.updateProgram(
            program.program.copy(
                name = name, goal = goal, runDays = runDays.mask, reminderMinute = reminderMinute,
                status = statusAfterEdit(program.program.status, updated), updatedAt = clock.wallMs(),
            ),
        )
    }

    /** Replaces one run's copy of its workout, from Edit this run. Progress and dates stay. */
    suspend fun updateRunWorkout(itemId: Long, workout: Workout) = db.withTransaction {
        val item = dao.getItem(itemId) ?: return@withTransaction
        dao.updateItems(listOf(item.copy(workoutJson = WorkoutJson.encode(workout))))
        dao.get(item.programId)?.let { touch(it.program) }
    }

    /** Adds workouts to the end of [week], or as a new last week when [week] is null. */
    suspend fun addRuns(programId: Long, runs: List<DraftRun>, week: Int?) = db.withTransaction {
        val program = dao.get(programId) ?: return@withTransaction
        val items = program.items.mapNotNull { it.toItem() }
        val fresh = runs.map { run ->
            ProgramItem(
                id = 0, programId = programId, week = 0, position = 0, displayWeek = 1, isRepeat = false,
                workout = run.workout, sourceWorkoutId = run.sourceWorkoutId, plannedDate = null, doneAt = null,
                sessionId = null, milestone = run.milestone,
            )
        }
        val runDays = RunDays(program.program.runDays)
        val updated = ProgramScheduler.reflowKeepingAhead(ProgramEdit.append(programId, items, fresh, week), runDays, today())
        writeItems(program, updated)
        dao.updateProgram(
            program.program.copy(status = statusAfterEdit(program.program.status, updated), updatedAt = clock.wallMs()),
        )
    }

    /** Adds a graduation run as one more week and makes the program active again. */
    suspend fun addGraduationRun(programId: Long, workout: Workout) = db.withTransaction {
        addRuns(programId, listOf(DraftRun(workout)), week = null)
        activate(programId)
    }

    /** Every program run by id, for labeling sessions in History. */
    val runLabels: Flow<Map<Long, ProgramRunLabel>> = programs.map { list ->
        list.flatMap { program ->
            program.items.map { it.id to ProgramRunLabel(program.name, it.displayWeek, it.position, it.isRepeat) }
        }.toMap()
    }

    /** Finished when every run is done; a finished program that gains a run is paused until made active. */
    private fun statusAfterEdit(status: String, items: List<ProgramItem>): String = when {
        items.isNotEmpty() && items.all { it.done } -> ProgramStatus.FINISHED.name
        status == ProgramStatus.FINISHED.name -> ProgramStatus.PAUSED.name
        else -> status
    }

    /** Clears all progress and plans every run again from today. Sessions stay in History. */
    suspend fun restart(programId: Long) = db.withTransaction {
        val program = dao.get(programId) ?: return@withTransaction
        val items = program.items.mapNotNull { it.toItem() }.map { it.copy(doneAt = null, sessionId = null) }
        writeItems(program, ProgramScheduler.reflow(items, RunDays(program.program.runDays), today()))
        val status = if (program.program.status == ProgramStatus.FINISHED.name) ProgramStatus.PAUSED.name else program.program.status
        dao.updateProgram(program.program.copy(status = status, updatedAt = clock.wallMs()))
    }

    // ---- Writing -------------------------------------------------------------------------------------------------

    private suspend fun touch(program: ProgramEntity) = dao.updateProgram(program.copy(updatedAt = clock.wallMs()))

    /** Writes [updated] over [program]'s items: updates kept ids, inserts id 0, deletes ids no longer present. */
    private suspend fun writeItems(program: ProgramWithItems, updated: List<ProgramItem>) {
        val keep = updated.filter { it.id != 0L }
        val keepIds = keep.map { it.id }.toSet()
        val removed = program.items.map { it.id }.filterNot { it in keepIds }
        if (removed.isNotEmpty()) dao.deleteItems(removed)
        if (keep.isNotEmpty()) dao.updateItems(keep.map { it.toEntity() })
        val added = updated.filter { it.id == 0L }
        if (added.isNotEmpty()) dao.insertItems(added.map { it.toEntity() })
    }

    // ---- Mapping ---------------------------------------------------------------------------------------------------

    private fun ProgramWithItems.toProgram(): Program = Program(
        id = program.id,
        name = program.name,
        goal = program.goal,
        presetId = program.presetId,
        status = runCatching { ProgramStatus.valueOf(program.status) }.getOrDefault(ProgramStatus.PAUSED),
        runDays = RunDays(program.runDays),
        reminderMinute = program.reminderMinute,
        createdAt = program.createdAt,
        updatedAt = program.updatedAt,
        items = items.mapNotNull { it.toItem() }.sortedWith(compareBy({ it.week }, { it.position })),
    )

    private fun ProgramItemEntity.toItem(): ProgramItem? = try {
        ProgramItem(
            id = id, programId = programId, week = week, position = position, displayWeek = displayWeek,
            isRepeat = isRepeat, workout = WorkoutJson.decodeSingle(workoutJson), sourceWorkoutId = sourceWorkoutId,
            plannedDate = plannedDate?.let(LocalDate::ofEpochDay), doneAt = doneAt, sessionId = sessionId,
            milestone = milestone,
        )
    } catch (e: WorkoutFormatException) {
        Log.e(TAG, "Program run $id is unreadable", e)
        null
    }

    private fun ProgramItem.toEntity() = ProgramItemEntity(
        id = id, programId = programId, week = week, position = position, displayWeek = displayWeek,
        isRepeat = isRepeat, workoutJson = WorkoutJson.encode(workout), sourceWorkoutId = sourceWorkoutId,
        plannedDate = plannedDate?.toEpochDay(), doneAt = doneAt, sessionId = sessionId, milestone = milestone,
    )

    private fun Program.toEntity() = ProgramEntity(
        id = id, name = name, goal = goal, presetId = presetId, status = status.name, runDays = runDays.mask,
        reminderMinute = reminderMinute, createdAt = createdAt, updatedAt = updatedAt,
    )

    private companion object {
        const val TAG = "ProgramRepository"
        const val PRESET_DIR = "programs"
    }
}
