package com.example.ftmstreadmill.ui.programs

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ftmstreadmill.ble.AndroidBleClient
import com.example.ftmstreadmill.data.ConnectionState
import com.example.ftmstreadmill.data.PresetProgram
import com.example.ftmstreadmill.data.ProgramRepository
import com.example.ftmstreadmill.data.SettingsRepository
import com.example.ftmstreadmill.data.TreadmillController
import com.example.ftmstreadmill.ui.common.UndoMessages
import com.example.ftmstreadmill.ui.workouts.PendingExport
import com.example.ftmstreadmill.ui.workouts.WorkoutsViewModel
import com.example.ftmstreadmill.workout.ProgramScheduler
import com.example.ftmstreadmill.workout.WorkoutEngine
import com.example.ftmstreadmill.workout.WorkoutRunState
import com.example.ftmstreadmill.workout.io.ProgramJson
import com.example.ftmstreadmill.workout.io.toTemplate
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramProgress
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.RunDays
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class ProgramsUiState(
    val loading: Boolean = true,
    val programs: List<Program> = emptyList(),
    val selected: Program? = null,
    val progress: ProgramProgress? = null,
    /** Runs not done whose date has passed. */
    val behindCount: Int = 0,
    val today: LocalDate = LocalDate.now(),
    val imperial: Boolean = false,
    val presets: List<PresetProgram> = emptyList(),
    val connection: ConnectionState = ConnectionState.Idle,
    val running: Boolean = false,
) {
    /** Bundled programs the user hasn't started yet. */
    val newPresets: List<PresetProgram> get() = presets.filter { p -> programs.none { it.presetId == p.id } }
}

enum class StartOutcome { STARTED, BUSY, NOT_CONNECTED }

enum class ProgramsMessage { EXPORTED, EXPORT_FAILED }

@HiltViewModel
class ProgramsViewModel @Inject constructor(
    private val repository: ProgramRepository,
    private val engine: WorkoutEngine,
    private val controller: TreadmillController,
    private val settings: SettingsRepository,
    private val undo: UndoMessages,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val selectedId = MutableStateFlow<Long?>(null)

    private val presets = flow { emit(repository.presets()) }

    val uiState: StateFlow<ProgramsUiState> = combine(
        repository.programs,
        selectedId,
        combine(settings.settings.map { it.useImperialUnits }, presets, ::Pair),
        controller.connectionState,
        engine.state,
    ) { programs, id, (imperial, presets), connection, run ->
        val today = repository.today()
        val selected = programs.firstOrNull { it.id == id }
            ?: programs.firstOrNull { it.status == ProgramStatus.ACTIVE }
            ?: programs.firstOrNull()
        val progress = selected?.let { ProgramScheduler.progress(it.items, today) }
        ProgramsUiState(
            loading = false,
            programs = programs,
            selected = selected,
            progress = progress,
            behindCount = selected?.items?.count { !it.done && it.plannedDate?.let { d -> d < today } == true } ?: 0,
            today = today,
            imperial = imperial,
            presets = presets,
            connection = connection,
            running = run is WorkoutRunState.Active,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgramsUiState())

    private val _messages = Channel<ProgramsMessage>(Channel.BUFFERED)
    val messages: Flow<ProgramsMessage> = _messages.receiveAsFlow()

    private var pendingExport: PendingExport? = null

    init {
        // A program just built elsewhere opens here.
        viewModelScope.launch {
            repository.focus.filterNotNull().collect {
                selectedId.value = it
                repository.focus.value = null
            }
        }
    }

    fun select(id: Long) {
        selectedId.value = id
    }

    fun startPreset(id: String) = viewModelScope.launch {
        repository.startPreset(id)?.let { selectedId.value = it }
    }

    fun activate(id: Long) = viewModelScope.launch { repository.activate(id) }

    fun pause(id: Long) = viewModelScope.launch { repository.pause(id) }

    fun restart(id: Long) = viewModelScope.launch { repository.restart(id) }

    fun setDone(item: ProgramItem, done: Boolean) = viewModelScope.launch { repository.setDone(item.id, done) }

    fun move(item: ProgramItem, to: LocalDate) = viewModelScope.launch { repository.move(item.id, to) }

    fun repeatWeek(item: ProgramItem) = viewModelScope.launch { repository.repeatWeek(item.programId, item.week) }

    fun saveSchedule(id: Long, runDays: RunDays, reminderMinute: Int?) =
        viewModelScope.launch { repository.saveSchedule(id, runDays, reminderMinute) }

    fun moveBack(id: Long) = viewModelScope.launch { repository.moveBack(id) }

    /** Deletes the program and offers Undo in the app's snackbar. */
    fun delete(id: Long, message: String) = viewModelScope.launch {
        val removed = repository.delete(id) ?: return@launch
        if (selectedId.value == id) selectedId.value = null
        undo.post(message) { selectedId.value = repository.restore(removed) }
    }

    /** Prepares a file with the plan, without progress. Returns the suggested file name for the system file picker. */
    fun prepareExport(program: Program): String =
        PendingExport(WorkoutsViewModel.fileName(program.name, fallback = "program"), ProgramJson.encode(program.toTemplate()))
            .also { pendingExport = it }
            .fileName

    fun writeExport(uri: Uri?) {
        val export = pendingExport
        pendingExport = null
        if (uri == null) return
        viewModelScope.launch {
            // Nothing is pending when Android closed the app while the file picker was open.
            val saved = export?.writeTo(context, uri) ?: false
            _messages.send(if (saved) ProgramsMessage.EXPORTED else ProgramsMessage.EXPORT_FAILED)
        }
    }

    /** Starts [item] as a program run, so finishing it marks it done. */
    fun start(item: ProgramItem): StartOutcome {
        if (engine.state.value is WorkoutRunState.Active) return StartOutcome.BUSY
        if (controller.connectionState.value !is ConnectionState.Ready) return StartOutcome.NOT_CONNECTED
        engine.start(item.sourceWorkoutId, item.workout, programItemId = item.id)
        return StartOutcome.STARTED
    }

    /** Reconnects to the last treadmill. Returns false when the Treadmill tab must handle it. */
    suspend fun connect(): Boolean {
        val granted = AndroidBleClient.REQUIRED_PERMISSIONS.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        val last = settings.settings.first().lastDevice
        if (!granted || last == null) return false
        controller.connect(last)
        return true
    }
}
