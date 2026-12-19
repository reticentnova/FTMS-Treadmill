package com.example.ftmstreadmill.ui.run

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ftmstreadmill.data.ProgramRepository
import com.example.ftmstreadmill.data.SettingsRepository
import com.example.ftmstreadmill.workout.MomentHeadline
import com.example.ftmstreadmill.workout.ProgramScheduler
import com.example.ftmstreadmill.workout.ProgramToday
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramProgress
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class MomentUiState(
    val loading: Boolean = true,
    val program: Program? = null,
    val item: ProgramItem? = null,
    val progress: ProgramProgress? = null,
    /** Fixed when the run is first seen done, so later changes (a graduation run) don't rewrite it. */
    val headline: MomentHeadline? = null,
    val today: LocalDate = LocalDate.now(),
    val imperial: Boolean = false,
    /** A graduation run was just added from this screen. */
    val graduationAdded: Boolean = false,
)

/** Backs the screen shown after a program run: what this run meant for the program. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = ProgramMomentViewModel.Factory::class)
class ProgramMomentViewModel @AssistedInject constructor(
    @Assisted private val itemId: Long,
    private val programs: ProgramRepository,
    settings: SettingsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(itemId: Long): ProgramMomentViewModel
    }

    private var headline: MomentHeadline? = null
    private val graduationAdded = MutableStateFlow(false)

    private val program = flow { emit(programs.getItem(itemId)?.programId) }
        .flatMapLatest { id -> if (id == null) flowOf(null) else programs.observe(id) }

    val uiState: StateFlow<MomentUiState> = combine(program, settings.settings, graduationAdded) { program, settings, added ->
        val today = programs.today()
        val item = program?.items?.firstOrNull { it.id == itemId }
        if (program != null && item != null && item.done && headline == null) {
            headline = ProgramToday.momentHeadline(program, itemId)
        }
        MomentUiState(
            loading = false,
            program = program,
            item = item,
            progress = program?.let { ProgramScheduler.progress(it.items, today) },
            headline = headline,
            today = today,
            imperial = settings.useImperialUnits,
            graduationAdded = added,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MomentUiState())

    /** Counts a run that ended early, from Count it as done. */
    fun countAsDone(sessionId: Long) = viewModelScope.launch {
        programs.setDone(itemId, done = true, sessionId = sessionId.takeIf { it != 0L })
    }

    fun addGraduationRun(name: String, description: (imperial: Boolean) -> String) = viewModelScope.launch {
        val state = uiState.value
        val program = state.program ?: return@launch
        val last = program.items.maxWithOrNull(compareBy({ it.week }, { it.position })) ?: return@launch
        val workout = ProgramToday.graduationRun(last.workout, state.imperial, name, description(state.imperial))
        programs.addGraduationRun(program.id, workout)
        graduationAdded.value = true
    }
}
