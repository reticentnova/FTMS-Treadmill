package com.example.ftmstreadmill.ui.nav

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.BackupJson
import com.example.ftmstreadmill.data.BackupManager
import com.example.ftmstreadmill.data.ProgramRepository
import com.example.ftmstreadmill.data.SettingsRepository
import com.example.ftmstreadmill.data.ThemeSettings
import com.example.ftmstreadmill.data.WorkoutRepository
import com.example.ftmstreadmill.workout.WorkoutEngine
import com.example.ftmstreadmill.workout.io.ProgramJson
import com.example.ftmstreadmill.workout.io.WorkoutFormatException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

sealed interface ImportResult {
    data class Imported(val count: Int) : ImportResult
    data class ImportedProgram(val name: String) : ImportResult
    data class Failed(val reason: String?) : ImportResult

    /** The file is a whole backup, not workouts. Nothing is restored yet. */
    data class Backup(val text: String) : ImportResult
    data class Restored(val workouts: Int, val sessions: Int) : ImportResult
}

/** Activity-wide state: the running workout for the mini bar, and file imports from other apps. */
@HiltViewModel
class AppViewModel @Inject constructor(
    val engine: WorkoutEngine,
    private val workouts: WorkoutRepository,
    private val programs: ProgramRepository,
    private val backup: BackupManager,
    settings: SettingsRepository,
    undoMessages: com.example.ftmstreadmill.ui.common.UndoMessages,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    /** Deletions made on screens that have closed; shown with Undo in the shell's snackbar. */
    val undoEvents = undoMessages.events

    fun runUndo(event: com.example.ftmstreadmill.ui.common.UndoEvent) {
        viewModelScope.launch { event.undo() }
    }

    val runState = engine.state

    val imperial = settings.settings.map { it.useImperialUnits }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Null until the stored theme has loaded, so the first frame isn't drawn in the wrong colors. */
    val theme: StateFlow<ThemeSettings?> = settings.settings.map { it.theme }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _imports = Channel<ImportResult>(Channel.BUFFERED)
    val imports: Flow<ImportResult> = _imports.receiveAsFlow()

    private val _openToday = Channel<Unit>(Channel.CONFLATED)

    /** A program reminder was tapped; the shell switches to the Treadmill tab. */
    val openTodayEvents: Flow<Unit> = _openToday.receiveAsFlow()

    fun openToday() {
        _openToday.trySend(Unit)
    }

    fun import(uri: Uri) {
        viewModelScope.launch { _imports.send(importFrom(context, workouts, programs, uri)) }
    }

    /** Shows the result of an import made on a screen that is about to close. */
    fun showImport(result: ImportResult) {
        _imports.trySend(result)
    }

    fun restore(text: String) {
        viewModelScope.launch { _imports.send(restoreFrom(context, backup, text)) }
    }
}

/** Reads a workout or program file through the content resolver and saves what's in it. A backup is only recognized. */
suspend fun importFrom(context: Context, workouts: WorkoutRepository, programs: ProgramRepository, uri: Uri): ImportResult = try {
    val text = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    } ?: throw IOException("Could not open file")
    when {
        withContext(Dispatchers.Default) { BackupJson.isBackup(text) } -> ImportResult.Backup(text)
        withContext(Dispatchers.Default) { ProgramJson.isProgram(text) } -> ImportResult.ImportedProgram(programs.import(text))
        else -> ImportResult.Imported(workouts.import(text))
    }
} catch (e: WorkoutFormatException) {
    ImportResult.Failed(e.message)
} catch (e: IOException) {
    ImportResult.Failed(null)
} catch (e: SecurityException) {
    ImportResult.Failed(null)
}

/** Adds what's missing from a backup's [text]. */
suspend fun restoreFrom(context: Context, backup: BackupManager, text: String): ImportResult = try {
    val restored = backup.restore(text)
    ImportResult.Restored(restored.workouts, restored.sessions)
} catch (e: WorkoutFormatException) {
    ImportResult.Failed(context.getString(R.string.restore_failed))
}
