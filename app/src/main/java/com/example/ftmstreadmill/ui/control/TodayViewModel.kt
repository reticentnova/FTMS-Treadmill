package com.example.ftmstreadmill.ui.control

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ftmstreadmill.data.ConnectionState
import com.example.ftmstreadmill.data.ProgramRepository
import com.example.ftmstreadmill.data.SettingsRepository
import com.example.ftmstreadmill.data.TreadmillController
import com.example.ftmstreadmill.ui.programs.StartOutcome
import com.example.ftmstreadmill.workout.ProgramScheduler
import com.example.ftmstreadmill.workout.WorkoutEngine
import com.example.ftmstreadmill.workout.WorkoutRunState
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramProgress
import com.example.ftmstreadmill.workout.model.ProgramStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class TodayUiState(
    /** The active program, when it has a run left. */
    val program: Program? = null,
    val progress: ProgramProgress? = null,
    /** A program that just finished and whose finish hasn't been shown yet. */
    val finished: Program? = null,
    val today: LocalDate = LocalDate.now(),
    val running: Boolean = false,
) {
    val visible: Boolean get() = !running && (progress?.next != null || finished != null)
}

/** The Today card on the Treadmill tab: the active program's next run. */
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val programs: ProgramRepository,
    private val engine: WorkoutEngine,
    private val controller: TreadmillController,
    private val settings: SettingsRepository,
) : ViewModel() {

    val uiState: StateFlow<TodayUiState> = combine(programs.programs, settings.settings, engine.state) { list, settings, run ->
        val today = programs.today()
        val active = list.firstOrNull { it.status == ProgramStatus.ACTIVE }
        val progress = active?.let { ProgramScheduler.progress(it.items, today) }
        val finished = if (active == null) {
            list.filter { it.status == ProgramStatus.FINISHED }.maxByOrNull { it.updatedAt }
                ?.takeIf { it.id != settings.programFinishSeen }
        } else null
        TodayUiState(
            program = active.takeIf { progress?.next != null },
            progress = progress?.takeIf { it.next != null },
            finished = finished,
            today = today,
            running = run is WorkoutRunState.Active,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    fun start(item: ProgramItem): StartOutcome {
        if (engine.state.value is WorkoutRunState.Active) return StartOutcome.BUSY
        if (controller.connectionState.value !is ConnectionState.Ready) return StartOutcome.NOT_CONNECTED
        engine.start(item.sourceWorkoutId, item.workout, programItemId = item.id)
        return StartOutcome.STARTED
    }

    /** Reconnects to the last treadmill. Returns false when there isn't one, so the device picker should open. */
    suspend fun connect(): Boolean {
        val last = settings.settings.first().lastDevice ?: return false
        if (controller.connectionState.value is ConnectionState.Idle || controller.connectionState.value is ConnectionState.Failed) {
            controller.connect(last)
        }
        return true
    }

    fun move(item: ProgramItem, to: LocalDate) = viewModelScope.launch { programs.move(item.id, to) }

    fun dismissFinish(programId: Long) = viewModelScope.launch { settings.setProgramFinishSeen(programId) }
}
