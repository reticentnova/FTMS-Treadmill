package com.example.ftmstreadmill.ui.programs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ftmstreadmill.data.DraftRun
import com.example.ftmstreadmill.data.PresetWorkout
import com.example.ftmstreadmill.data.ProgramRepository
import com.example.ftmstreadmill.data.SavedWorkout
import com.example.ftmstreadmill.data.SettingsRepository
import com.example.ftmstreadmill.data.WorkoutRepository
import com.example.ftmstreadmill.ui.nav.Route
import com.example.ftmstreadmill.workout.EditWeek
import com.example.ftmstreadmill.workout.ProgramEdit
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Workout
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One run in the builder. [key] is stable while editing; [item] carries the id (0 when new) and any progress. */
data class BuilderRun(val key: Long, val item: ProgramItem)

data class BuilderWeek(val key: Long, val isRepeat: Boolean, val runs: List<BuilderRun>)

data class BuilderUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val notFound: Boolean = false,
    val name: String = "",
    val goal: String = "",
    val weeks: List<BuilderWeek> = emptyList(),
    val runDays: RunDays = DEFAULT_RUN_DAYS,
    val remind: Boolean = false,
    val reminderMinute: Int = DEFAULT_REMINDER,
    val nameError: Boolean = false,
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val imperial: Boolean = false,
) {
    /** The number each week shows, e.g. 3 for "Week 3" or "Week 3 again". */
    val weekNumbers: List<Int> get() = ProgramEdit.weekNumbers(weeks.map { it.isRepeat })
    val runCount: Int get() = weeks.sumOf { it.runs.size }
}

/** A workout chosen in the picker: a copy of it goes into the program. */
data class Pick(val workout: Workout, val sourceWorkoutId: Long?)

data class PickerLibrary(val saved: List<SavedWorkout> = emptyList(), val presets: List<PresetWorkout> = emptyList())

sealed interface BuilderMessage {
    data object NameMissing : BuilderMessage
    data object NoRuns : BuilderMessage
}

@HiltViewModel(assistedFactory = ProgramBuilderViewModel.Factory::class)
class ProgramBuilderViewModel @AssistedInject constructor(
    @Assisted private val route: Route.ProgramBuilder,
    private val programs: ProgramRepository,
    private val workouts: WorkoutRepository,
    settings: SettingsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(route: Route.ProgramBuilder): ProgramBuilderViewModel
    }

    private val _state = MutableStateFlow(BuilderUiState(isNew = route.programId == null))
    val state: StateFlow<BuilderUiState> = _state.asStateFlow()

    private val _messages = MutableStateFlow<BuilderMessage?>(null)
    val messages: StateFlow<BuilderMessage?> = _messages.asStateFlow()

    val library: StateFlow<PickerLibrary> = combine(workouts.workouts, flow { emit(workouts.presets()) }) { saved, presets ->
        PickerLibrary(saved.sortedByDescending { it.lastUsedAt ?: it.updatedAt }, presets)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PickerLibrary())

    private var nextKey = 1L
    private fun key() = nextKey++

    init {
        viewModelScope.launch {
            val imperial = settings.settings.first().useImperialUnits
            val programId = route.programId
            if (programId != null) {
                val program = programs.get(programId)
                if (program == null) {
                    _state.update { it.copy(loading = false, notFound = true, imperial = imperial) }
                    return@launch
                }
                _state.value = BuilderUiState(
                    loading = false,
                    isNew = false,
                    name = program.name,
                    goal = program.goal.orEmpty(),
                    weeks = ProgramEdit.weeks(program.items).map { week ->
                        BuilderWeek(key(), week.isRepeat, week.runs.map { BuilderRun(key(), it) })
                    },
                    runDays = program.runDays,
                    remind = program.reminderMinute != null,
                    reminderMinute = program.reminderMinute ?: DEFAULT_REMINDER,
                    imperial = imperial,
                )
            } else {
                val first: Pick? = when {
                    route.workoutId != null -> workouts.get(route.workoutId)?.let { Pick(it.workout, it.id) }
                    route.presetId != null -> workouts.preset(route.presetId)?.let { Pick(it.workout, null) }
                    else -> null
                }
                _state.value = BuilderUiState(
                    loading = false,
                    isNew = true,
                    weeks = listOf(BuilderWeek(key(), false, listOfNotNull(first).map { newRun(it) })),
                    imperial = imperial,
                )
            }
        }
    }

    private fun newRun(pick: Pick) = BuilderRun(
        key(),
        ProgramItem(
            id = 0, programId = route.programId ?: 0, week = 0, position = 0, displayWeek = 1, isRepeat = false,
            workout = pick.workout, sourceWorkoutId = pick.sourceWorkoutId, plannedDate = null, doneAt = null,
            sessionId = null, milestone = null,
        ),
    )

    private fun edit(transform: (BuilderUiState) -> BuilderUiState) = _state.update { transform(it).copy(dirty = true) }

    fun setName(name: String) = edit { it.copy(name = name, nameError = false) }

    fun setGoal(goal: String) = edit { it.copy(goal = goal) }

    fun setRunDays(days: RunDays) = edit { it.copy(runDays = days) }

    fun setRemind(on: Boolean) = edit { it.copy(remind = on) }

    fun setReminderMinute(minute: Int) = edit { it.copy(reminderMinute = minute) }

    fun addWeek() = edit { it.copy(weeks = it.weeks + BuilderWeek(key(), false, emptyList())) }

    fun removeWeek(weekKey: Long) = edit { s ->
        val left = s.weeks.filterNot { it.key == weekKey }
        s.copy(weeks = left.ifEmpty { listOf(BuilderWeek(key(), false, emptyList())) })
    }

    fun addRuns(weekKey: Long, picks: List<Pick>) = edit { s ->
        s.copy(weeks = s.weeks.map { w -> if (w.key == weekKey) w.copy(runs = w.runs + picks.map(::newRun)) else w })
    }

    fun removeRun(runKey: Long) = edit { s ->
        s.copy(weeks = s.weeks.map { w -> w.copy(runs = w.runs.filterNot { it.key == runKey }) })
    }

    /** Moves a run to the end of the week before ([delta] -1) or the start of the week after (+1). */
    fun moveToWeek(runKey: Long, delta: Int) = edit { s ->
        val from = s.weeks.indexOfFirst { w -> w.runs.any { it.key == runKey } }
        val to = from + delta
        if (from < 0 || to !in s.weeks.indices) return@edit s
        val run = s.weeks[from].runs.first { it.key == runKey }
        s.copy(
            weeks = s.weeks.mapIndexed { i, w ->
                when (i) {
                    from -> w.copy(runs = w.runs - run)
                    to -> w.copy(runs = if (delta < 0) w.runs + run else listOf(run) + w.runs)
                    else -> w
                }
            },
        )
    }

    /**
     * Drag and drop over the flat list of week headers and runs. [toKey] is a run key (Long) or a week header key
     * ([weekHeaderKey]); passing a header moves the run across into the neighboring week.
     */
    fun move(fromKey: Long, toKey: Any) = _state.update { s ->
        val flat = flatten(s.weeks)
        val from = flat.indexOfFirst { it is Entry.Run && it.run.key == fromKey }
        val to = flat.indexOfFirst { entry ->
            when (entry) {
                is Entry.Run -> entry.run.key == toKey
                is Entry.Header -> weekHeaderKey(entry.week.key) == toKey
            }
        }
        if (from < 0 || to <= 0) return@update s // nothing can go above the first week's header
        val list = flat.toMutableList()
        list.add(to, list.removeAt(from))
        if (list.first() !is Entry.Header) return@update s
        s.copy(weeks = unflatten(list), dirty = true)
    }

    fun clearMessage() {
        _messages.value = null
    }

    /** Validates and saves. Calls [onSaved] with the program id. */
    fun save(onSaved: (Long) -> Unit) {
        val s = _state.value
        if (s.name.isBlank()) {
            _state.update { it.copy(nameError = true) }
            _messages.value = BuilderMessage.NameMissing
            return
        }
        if (s.runCount == 0) {
            _messages.value = BuilderMessage.NoRuns
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val reminder = if (s.remind) s.reminderMinute else null
            val goal = s.goal.trim().ifEmpty { null }
            val id = route.programId?.also { id ->
                programs.update(
                    id, s.name.trim(), goal,
                    s.weeks.map { w -> EditWeek(w.isRepeat, w.runs.map { it.item }) },
                    s.runDays, reminder,
                )
            } ?: programs.create(
                name = s.name.trim(),
                goal = goal,
                weeks = s.weeks.map { w -> w.runs.map { DraftRun(it.item.workout, it.item.sourceWorkoutId, it.item.milestone) } },
                runDays = s.runDays,
                reminderMinute = reminder,
                // Only one program is active; a new one doesn't take over from one already under way.
                activate = programs.programs.first().none { it.status == ProgramStatus.ACTIVE },
            )
            programs.focus.value = id
            _state.update { it.copy(saving = false, dirty = false) }
            onSaved(id)
        }
    }

    private sealed interface Entry {
        data class Header(val week: BuilderWeek) : Entry
        data class Run(val run: BuilderRun) : Entry
    }

    private fun flatten(weeks: List<BuilderWeek>): List<Entry> =
        weeks.flatMap { w -> listOf(Entry.Header(w)) + w.runs.map { Entry.Run(it) } }

    private fun unflatten(list: List<Entry>): List<BuilderWeek> {
        val out = mutableListOf<BuilderWeek>()
        list.forEach { entry ->
            when (entry) {
                is Entry.Header -> out += entry.week.copy(runs = emptyList())
                is Entry.Run -> out[out.lastIndex] = out.last().let { it.copy(runs = it.runs + entry.run) }
            }
        }
        return out
    }
}

/** The lazy-list key of a week's header row; runs use their Long key. */
fun weekHeaderKey(weekKey: Long): String = "week-$weekKey"
