package com.example.ftmstreadmill.ui.programs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.DraftRun
import com.example.ftmstreadmill.data.ProgramRepository
import com.example.ftmstreadmill.ui.theme.PrimaryButtonShape
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.Workout
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AddToProgramViewModel @Inject constructor(private val repository: ProgramRepository) : ViewModel() {
    /** Null while loading. Active program first, then the rest by last change. */
    val programs: StateFlow<List<Program>?> = repository.programs
        .map { list -> list.sortedByDescending { it.status == ProgramStatus.ACTIVE } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(programId: Long, workout: Workout, sourceWorkoutId: Long?, week: Int?) = viewModelScope.launch {
        repository.addRuns(programId, listOf(DraftRun(workout, sourceWorkoutId)), week)
    }
}

/**
 * Adds one workout to the end of a program: to its last week or as a new week. [onNewProgram] opens the builder
 * with the workout in week 1 instead. [onAdded] gets the program's name, for a confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AddToProgramSheet(
    workout: Workout,
    sourceWorkoutId: Long?,
    onDismiss: () -> Unit,
    onNewProgram: () -> Unit,
    onAdded: (String) -> Unit,
) {
    val viewModel = hiltViewModel<AddToProgramViewModel>()
    val programs by viewModel.programs.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var newWeek by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(programs) {
        if (selectedId == null || programs?.none { it.id == selectedId } == true) selectedId = programs?.firstOrNull()?.id
    }
    val selected = programs?.firstOrNull { it.id == selectedId }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Text(stringResource(R.string.program_add_to_title, workout.name), style = MaterialTheme.typography.headlineSmall)
            val list = programs ?: return@Column
            if (list.isEmpty()) {
                Text(
                    stringResource(R.string.program_add_to_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
                )
                Button(onClick = onNewProgram, shape = PrimaryButtonShape, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.program_new), style = MaterialTheme.typography.titleMedium)
                }
                return@Column
            }
            Column(Modifier.padding(top = 8.dp).selectableGroup()) {
                list.forEach { program ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .selectable(selected = program.id == selectedId, role = Role.RadioButton, onClick = { selectedId = program.id }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = program.id == selectedId, onClick = null)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(program.name, style = MaterialTheme.typography.bodyLarge)
                            program.goal?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (selected != null) {
                val lastWeek = selected.weeks.lastOrNull()
                Text(stringResource(R.string.program_add_to_week), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (lastWeek != null) {
                        FilterChip(
                            selected = !newWeek,
                            onClick = { newWeek = false },
                            label = { Text(stringResource(R.string.program_add_to_last_week, lastWeek.first().displayWeek)) },
                        )
                    }
                    FilterChip(
                        selected = newWeek || lastWeek == null,
                        onClick = { newWeek = true },
                        label = { Text(stringResource(R.string.program_add_to_new_week)) },
                    )
                }
                Button(
                    onClick = {
                        val week = if (newWeek || lastWeek == null) null else lastWeek.first().week
                        viewModel.add(selected.id, workout, sourceWorkoutId, week)
                        onAdded(selected.name)
                    },
                    shape = PrimaryButtonShape,
                    modifier = Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.program_add), style = MaterialTheme.typography.titleMedium) }
            }
            TextButton(onClick = onNewProgram, modifier = Modifier.padding(top = 8.dp)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text(stringResource(R.string.program_new), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}
