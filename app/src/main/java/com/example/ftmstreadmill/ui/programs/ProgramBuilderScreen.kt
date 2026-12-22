package com.example.ftmstreadmill.ui.programs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.BeltProfile
import com.example.ftmstreadmill.ui.nav.Route
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** What is waiting for the user to confirm removing, because it holds runs already done. */
private sealed interface PendingRemoval {
    data class Run(val key: Long) : PendingRemoval
    data class Week(val key: Long) : PendingRemoval
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramBuilderScreen(route: Route.ProgramBuilder, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val viewModel = hiltViewModel<ProgramBuilderViewModel, ProgramBuilderViewModel.Factory>(
        key = route.toString(),
        creationCallback = { it.create(route) },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val message by viewModel.messages.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val res = LocalResources.current
    var confirmDiscard by remember { mutableStateOf(false) }
    var pickingFor by remember { mutableStateOf<Long?>(null) }
    var pendingRemoval by remember { mutableStateOf<PendingRemoval?>(null) }

    val close = { if (state.dirty) confirmDiscard = true else onClose() }
    BackHandler(enabled = state.dirty) { confirmDiscard = true }

    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        viewModel.clearMessage()
        snackbar.showSnackbar(
            res.getString(
                when (m) {
                    BuilderMessage.NameMissing -> R.string.program_name_missing
                    BuilderMessage.NoRuns -> R.string.program_no_runs
                },
            ),
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.program_new else R.string.program_edit)) },
                navigationIcon = { IconButton(onClick = close) { Icon(Icons.Default.Close, stringResource(R.string.close)) } },
                actions = {
                    Button(
                        onClick = { viewModel.save(onSaved) },
                        enabled = !state.loading && !state.notFound && !state.saving,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(R.string.save)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.notFound -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.program_not_found))
            }
            else -> BuilderContent(
                state = state,
                viewModel = viewModel,
                padding = padding,
                onAddWorkouts = { pickingFor = it },
                onRemoveRun = { run ->
                    if (run.item.done) pendingRemoval = PendingRemoval.Run(run.key) else viewModel.removeRun(run.key)
                },
                onRemoveWeek = { week ->
                    if (week.runs.any { it.item.done }) pendingRemoval = PendingRemoval.Week(week.key) else viewModel.removeWeek(week.key)
                },
            )
        }
    }

    pickingFor?.let { weekKey ->
        WorkoutPickerSheet(
            library = library,
            onDismiss = { pickingFor = null },
            onAdd = { picks ->
                pickingFor = null
                viewModel.addRuns(weekKey, picks)
            },
        )
    }

    pendingRemoval?.let { removal ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(stringResource(if (removal is PendingRemoval.Run) R.string.program_remove_done_title else R.string.program_remove_week)) },
            text = { Text(stringResource(if (removal is PendingRemoval.Run) R.string.program_remove_done_body else R.string.program_remove_week_done_body)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRemoval = null
                    when (removal) {
                        is PendingRemoval.Run -> viewModel.removeRun(removal.key)
                        is PendingRemoval.Week -> viewModel.removeWeek(removal.key)
                    }
                }) { Text(stringResource(R.string.program_remove)) }
            },
            dismissButton = { TextButton(onClick = { pendingRemoval = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.discard_changes_title)) },
            text = { Text(stringResource(R.string.program_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onClose()
                }) { Text(stringResource(R.string.discard)) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.keep_editing)) } },
        )
    }
}

@Composable
private fun BuilderContent(
    state: BuilderUiState,
    viewModel: ProgramBuilderViewModel,
    padding: PaddingValues,
    onAddWorkouts: (Long) -> Unit,
    onRemoveRun: (BuilderRun) -> Unit,
    onRemoveWeek: (BuilderWeek) -> Unit,
) {
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromKey = from.key as? Long ?: return@rememberReorderableLazyListState
        viewModel.move(fromKey, to.key)
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }
    val numbers = state.weekNumbers

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize().imePadding().wrapContentWidth().widthIn(max = 640.dp),
    ) {
        item(key = "name") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::setName,
                    label = { Text(stringResource(R.string.program_name)) },
                    placeholder = { Text(stringResource(R.string.program_name_hint)) },
                    isError = state.nameError,
                    supportingText = if (state.nameError) ({ Text(stringResource(R.string.program_name_missing)) }) else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.goal,
                    onValueChange = viewModel::setGoal,
                    label = { Text(stringResource(R.string.program_goal)) },
                    placeholder = { Text(stringResource(R.string.program_goal_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item(key = "weeks") {
            Column(Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.program_weeks_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.program_weeks_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.weeks.forEachIndexed { index, week ->
            // Headers take part in reordering only as drop targets, so a run can cross into another week.
            item(key = weekHeaderKey(week.key)) {
                ReorderableItem(reorderState, key = weekHeaderKey(week.key)) {
                    WeekHeader(
                        label = stringResource(if (week.isRepeat && index > 0) R.string.program_week_again else R.string.program_week, numbers[index]),
                        canRemove = state.weeks.size > 1 || week.runs.isNotEmpty(),
                        onAdd = { onAddWorkouts(week.key) },
                        onRemove = { onRemoveWeek(week) },
                    )
                }
            }
            if (week.runs.isEmpty()) {
                item(key = "empty-${week.key}") {
                    Text(
                        stringResource(R.string.program_week_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
                    )
                }
            }
            week.runs.forEach { run ->
                item(key = run.key) {
                    ReorderableItem(reorderState, key = run.key) { dragging ->
                        RunRow(
                            run = run,
                            dragging = dragging,
                            handle = Modifier.draggableHandle(
                                onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                                onDragStopped = { haptics.performHapticFeedback(HapticFeedbackType.GestureEnd) },
                            ),
                            canMoveEarlier = index > 0,
                            canMoveLater = index < state.weeks.lastIndex,
                            onMoveEarlier = { viewModel.moveToWeek(run.key, -1) },
                            onMoveLater = { viewModel.moveToWeek(run.key, 1) },
                            onRemove = { onRemoveRun(run) },
                        )
                    }
                }
            }
        }
        item(key = "addWeek") {
            OutlinedButton(onClick = viewModel::addWeek, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text(stringResource(R.string.program_add_week), modifier = Modifier.padding(start = 6.dp))
            }
        }
        item(key = "schedule") {
            Column(Modifier.padding(top = 16.dp)) {
                Text(stringResource(R.string.program_schedule_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.program_schedule_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ScheduleFields(
                    days = state.runDays,
                    onDays = viewModel::setRunDays,
                    remind = state.remind,
                    onRemind = viewModel::setRemind,
                    minute = state.reminderMinute,
                    onMinute = viewModel::setReminderMinute,
                )
            }
        }
    }
}

@Composable
private fun WeekHeader(label: String, canRemove: Boolean, onAdd: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        TextButton(onClick = onAdd) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.program_add_workouts), modifier = Modifier.padding(start = 6.dp))
        }
        if (canRemove) {
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.menu)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.program_remove_week)) },
                        onClick = {
                            menu = false
                            onRemove()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RunRow(
    run: BuilderRun,
    dragging: Boolean,
    handle: Modifier,
    canMoveEarlier: Boolean,
    canMoveLater: Boolean,
    onMoveEarlier: () -> Unit,
    onMoveLater: () -> Unit,
    onRemove: () -> Unit,
) {
    val workout = run.item.workout
    val plan = remember(workout) { runCatching { WorkoutPlan.of(workout) }.getOrNull() }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = if (dragging) 6.dp else 0.dp,
        shadowElevation = if (dragging) 6.dp else 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {}, modifier = handle) {
                Icon(Icons.Default.DragHandle, stringResource(R.string.program_drag_run, workout.name))
            }
            plan?.let { BeltProfile(it, Modifier.width(64.dp).height(30.dp)) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(workout.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                plan?.let {
                    Text(
                        stringResource(R.string.program_minutes, (it.totalSec + 30) / 60),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (run.item.done) DoneBadge(size = 18)
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.program_run_options, workout.name)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (canMoveEarlier) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.program_move_earlier_week)) }, onClick = { menu = false; onMoveEarlier() })
                    }
                    if (canMoveLater) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.program_move_later_week)) }, onClick = { menu = false; onMoveLater() })
                    }
                    DropdownMenuItem(text = { Text(stringResource(R.string.program_remove_run)) }, onClick = { menu = false; onRemove() })
                }
            }
        }
    }
}
