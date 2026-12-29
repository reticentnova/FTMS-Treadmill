package com.example.ftmstreadmill.ui.programs

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.BeltProfile
import com.example.ftmstreadmill.ui.common.Entrance
import com.example.ftmstreadmill.ui.common.SettingsAction
import com.example.ftmstreadmill.ui.common.rememberAnimationsOn
import com.example.ftmstreadmill.ui.common.rememberEntrance
import com.example.ftmstreadmill.ui.common.sinkWhenPressed
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.Numerals
import com.example.ftmstreadmill.ui.theme.PrimaryButtonShape
import com.example.ftmstreadmill.workout.ProgramScheduler
import com.example.ftmstreadmill.ui.workouts.IMPORT_TYPES
import com.example.ftmstreadmill.workout.io.WorkoutJson
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramProgress
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.RunDays
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private sealed interface ProgramSheet {
    data class Run(val itemId: Long) : ProgramSheet
    data object Schedule : ProgramSheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramsScreen(
    onOpenSettings: () -> Unit,
    onStarted: () -> Unit,
    onConnect: () -> Unit,
    onNewProgram: () -> Unit,
    onEditProgram: (Long) -> Unit,
    onEditRun: (Long) -> Unit,
    onImport: (Uri) -> Unit,
) {
    val viewModel = hiltViewModel<ProgramsViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val res = LocalResources.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val entrance = rememberEntrance(ready = !state.loading)
    var sheet by remember { mutableStateOf<ProgramSheet?>(null) }
    var mark by remember { mutableStateOf<RunMark?>(null) }
    val animationsOn = rememberAnimationsOn()
    var showBusy by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }
    val program = state.selected
    val progress = state.progress

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(WorkoutJson.MIME_TYPE)) { uri ->
        viewModel.writeExport(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(onImport) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbar.showSnackbar(
                res.getString(
                    when (message) {
                        ProgramsMessage.EXPORTED -> R.string.program_exported
                        ProgramsMessage.EXPORT_FAILED -> R.string.export_failed
                    },
                ),
            )
        }
    }

    fun startRun(item: ProgramItem) {
        sheet = null
        when (viewModel.start(item)) {
            StartOutcome.STARTED -> onStarted()
            StartOutcome.BUSY -> showBusy = true
            StartOutcome.NOT_CONNECTED -> scope.launch {
                if (viewModel.connect()) snackbar.showSnackbar(res.getString(R.string.program_connecting)) else onConnect()
            }
        }
    }

    // The change on the wall starts when the run itself has changed.
    val marked = mark?.takeIf { m -> program?.items?.any { it.id == m.itemId && it.done == m.done } == true }
    LaunchedEffect(marked) {
        if (marked == null) return@LaunchedEffect
        marked.play()
        mark = null
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { ProgramSwitcher(state, onSelect = viewModel::select, onStartPreset = { viewModel.startPreset(it) }, onNewProgram = onNewProgram) },
                actions = {
                    SettingsAction(onOpenSettings)
                    ProgramMenu(
                        program = program,
                        onEdit = { onEditProgram(it.id) },
                        onActivate = { viewModel.activate(it.id) },
                        onPause = { viewModel.pause(it.id) },
                        onRestart = { confirmRestart = true },
                        onImport = { importLauncher.launch(IMPORT_TYPES) },
                        onExport = { exportLauncher.launch(viewModel.prepareExport(it)) },
                        onDelete = { viewModel.delete(it.id, res.getString(R.string.program_deleted, it.name)) },
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when {
            state.loading -> Unit
            program == null || progress == null -> EmptyPrograms(state, Modifier.padding(padding), onStart = { viewModel.startPreset(it) }, onBuild = onNewProgram)
            else -> ProgramContent(
                state = state,
                program = program,
                progress = progress,
                padding = padding,
                entrance = entrance,
                change = marked?.change,
                onStart = ::startRun,
                onOpenRun = { sheet = ProgramSheet.Run(it.id) },
                onSchedule = { sheet = ProgramSheet.Schedule },
                onMoveBack = {
                    viewModel.moveBack(program.id)
                    scope.launch { snackbar.showSnackbar(res.getString(R.string.program_moved_back)) }
                },
            )
        }
    }

    if (program != null) when (val s = sheet) {
        is ProgramSheet.Run -> program.items.firstOrNull { it.id == s.itemId }?.let { item ->
            RunSheet(
                item = item,
                program = program,
                next = progress?.next,
                today = state.today,
                onDismiss = { sheet = null },
                onStart = { startRun(item) },
                onEdit = {
                    sheet = null
                    onEditRun(item.id)
                },
                onMove = { date ->
                    sheet = null
                    viewModel.move(item, date)
                    scope.launch { snackbar.showSnackbar(res.getString(R.string.program_moved, formatDay(date))) }
                },
                onSetDone = { done ->
                    sheet = null
                    if (animationsOn) mark = RunMark(item.id, done, inColor = item.id == progress?.next?.id)
                    viewModel.setDone(item, done)
                    val name = runNameFor(res, item)
                    scope.launch {
                        snackbar.showSnackbar(res.getString(if (done) R.string.program_marked_done else R.string.program_marked_not_done, name))
                    }
                },
                onRepeatWeek = {
                    sheet = null
                    viewModel.repeatWeek(item)
                    val week = res.getString(if (item.isRepeat) R.string.program_week_again else R.string.program_week, item.displayWeek)
                    scope.launch { snackbar.showSnackbar(res.getString(R.string.program_week_repeated, week)) }
                },
            )
        }
        ProgramSheet.Schedule -> ScheduleSheet(
            program = program,
            today = state.today,
            onDismiss = { sheet = null },
            onSave = { days, minute ->
                sheet = null
                viewModel.saveSchedule(program.id, days, minute)
                scope.launch { snackbar.showSnackbar(res.getString(R.string.program_schedule_saved)) }
            },
        )
        null -> Unit
    }

    if (confirmRestart && program != null) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text(stringResource(R.string.program_restart_title, program.name)) },
            text = { Text(stringResource(R.string.program_restart_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestart = false
                    viewModel.restart(program.id)
                }) { Text(stringResource(R.string.program_restart_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmRestart = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (showBusy) {
        AlertDialog(
            onDismissRequest = { showBusy = false },
            title = { Text(stringResource(R.string.already_running_title)) },
            text = { Text(stringResource(R.string.already_running_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showBusy = false
                    onStarted()
                }) { Text(stringResource(R.string.open_workout)) }
            },
            dismissButton = { TextButton(onClick = { showBusy = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ---- Top bar -----------------------------------------------------------------------------------------------------

@Composable
private fun ProgramSwitcher(state: ProgramsUiState, onSelect: (Long) -> Unit, onStartPreset: (String) -> Unit, onNewProgram: () -> Unit) {
    val program = state.selected
    if (program == null) {
        Text(stringResource(R.string.tab_programs))
        return
    }
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = stringResource(R.string.program_switch)) { open = true }
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(program.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            state.programs.forEach { p ->
                DropdownMenuItem(
                    text = { Text(p.name) },
                    leadingIcon = { if (p.id == program.id) Icon(Icons.Default.Check, contentDescription = null) },
                    onClick = {
                        open = false
                        onSelect(p.id)
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.program_new)) },
                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                onClick = {
                    open = false
                    onNewProgram()
                },
            )
            state.newPresets.forEach { preset ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.program_start_preset, preset.template.name)) },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                    onClick = {
                        open = false
                        onStartPreset(preset.id)
                    },
                )
            }
        }
    }
}

/** With no [program] yet, the menu only imports one. */
@Composable
private fun ProgramMenu(
    program: Program?,
    onEdit: (Program) -> Unit,
    onActivate: (Program) -> Unit,
    onPause: (Program) -> Unit,
    onRestart: () -> Unit,
    onImport: () -> Unit,
    onExport: (Program) -> Unit,
    onDelete: (Program) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.menu)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (program != null) {
                DropdownMenuItem(text = { Text(stringResource(R.string.program_edit)) }, onClick = { open = false; onEdit(program) })
                when (program.status) {
                    ProgramStatus.ACTIVE -> DropdownMenuItem(text = { Text(stringResource(R.string.program_pause)) }, onClick = { open = false; onPause(program) })
                    ProgramStatus.PAUSED -> DropdownMenuItem(text = { Text(stringResource(R.string.program_make_active)) }, onClick = { open = false; onActivate(program) })
                    ProgramStatus.FINISHED -> Unit
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.program_restart)) }, onClick = { open = false; onRestart() })
                // A program whose runs can't be read has no plan to export.
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.export)) },
                    onClick = { open = false; onExport(program) },
                    enabled = program.items.isNotEmpty(),
                )
                DropdownMenuItem(text = { Text(stringResource(R.string.program_delete)) }, onClick = { open = false; onDelete(program) })
                HorizontalDivider()
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.program_import)) }, onClick = { open = false; onImport() })
        }
    }
}

// ---- Content -----------------------------------------------------------------------------------------------------

@Composable
private fun EmptyPrograms(state: ProgramsUiState, modifier: Modifier, onStart: (String) -> Unit, onBuild: () -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.programs_empty_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.programs_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        state.presets.forEach { preset ->
            Button(onClick = { onStart(preset.id) }, shape = PrimaryButtonShape, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.program_start_preset, preset.template.name), style = MaterialTheme.typography.titleMedium)
            }
            preset.template.goal?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                )
            }
        }
        OutlinedButton(onClick = onBuild, shape = PrimaryButtonShape, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.program_build_own), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ProgramContent(
    state: ProgramsUiState,
    program: Program,
    progress: ProgramProgress,
    padding: PaddingValues,
    entrance: Entrance,
    change: CellChange?,
    onStart: (ProgramItem) -> Unit,
    onOpenRun: (ProgramItem) -> Unit,
    onSchedule: () -> Unit,
    onMoveBack: () -> Unit,
) {
    var month by rememberSaveable(program.id) { mutableStateOf(YearMonth.from(progress.next?.plannedDate ?: state.today).toString()) }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                program.goal?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                StatusChip(program, progress, state.behindCount)
                ProgramRuler(program, progress, Modifier.padding(top = 4.dp), entrance)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(R.string.program_runs_done, progress.done, progress.total), style = MaterialTheme.typography.bodyMedium)
                    if (!progress.isFinished) {
                        Text(
                            stringResource(R.string.program_week_of, progress.next?.displayWeek ?: 1, program.weeks.lastOrNull()?.first()?.displayWeek ?: 1),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (program.status == ProgramStatus.PAUSED) {
            item { Text(stringResource(R.string.program_paused_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        val next = progress.next
        val nextDate = next?.plannedDate
        if (program.status != ProgramStatus.PAUSED && next != null && nextDate != null && nextDate < state.today) {
            item { BehindBanner(nextDate, onMoveBack = onMoveBack, onRunNow = { onStart(next) }) }
        }
        if (next != null) {
            item { SectionTitle(stringResource(R.string.program_up_next)) }
            item { UpNextCard(next, program, state.today, entrance, onStart = { onStart(next) }) }
        } else {
            item { Text(stringResource(R.string.program_finished_body), style = MaterialTheme.typography.bodyLarge) }
        }
        item { ScheduleRow(program, onSchedule) }
        if (program.isScheduled) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    ProgramCalendar(
                        program = program,
                        today = state.today,
                        month = YearMonth.parse(month),
                        onMonth = { month = it.toString() },
                        onOpen = onOpenRun,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }
        item { SectionTitle(stringResource(R.string.program_all_runs)) }
        item { ProgramWall(program, progress, onOpen = onOpenRun, change = change) }
        item {
            Text(stringResource(R.string.program_all_runs_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun BehindBanner(date: LocalDate, onMoveBack: () -> Unit, onRunNow: () -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.program_behind_title, date.dayOfWeek.getDisplayName(TextStyle.FULL, androidx.compose.ui.platform.LocalConfiguration.current.locales[0])),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(stringResource(R.string.program_behind_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onMoveBack) { Text(stringResource(R.string.program_move_back)) }
                TextButton(onClick = onRunNow) { Text(stringResource(R.string.program_run_now)) }
            }
        }
    }
}

@Composable
private fun UpNextCard(item: ProgramItem, program: Program, today: LocalDate, entrance: Entrance, onStart: () -> Unit) {
    val plan = rememberPlan(item)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(runName(item), style = MaterialTheme.typography.titleLarge)
                    Text(whenText(item, program, today), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                plan?.let { Text(stringResource(R.string.program_minutes, (it.totalSec + 30) / 60), style = Numerals.title) }
            }
            (item.workout.description ?: item.workout.name).let {
                Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
            }
            plan?.let { BeltProfile(it, Modifier.fillMaxWidth().height(56.dp), description = stringResource(R.string.profile_chart_description), entrance = entrance) }
            Button(onClick = onStart, shape = PrimaryButtonShape, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 56.dp)) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text(stringResource(R.string.program_start_run), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun whenText(item: ProgramItem, program: Program, today: LocalDate): String {
    val date = item.plannedDate ?: return stringResource(R.string.program_unscheduled_next)
    val day = relativeDay(date, today)
    val minute = program.reminderMinute
    return if (minute != null && program.status == ProgramStatus.ACTIVE) stringResource(R.string.program_when_reminder, day, formatMinuteOfDay(minute)) else day
}

@Composable
private fun ScheduleRow(program: Program, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactions,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().sinkWhenPressed(interactions),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (program.isScheduled) Icons.Outlined.Notifications else Icons.Outlined.CalendarMonth, contentDescription = null)
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(
                    if (program.isScheduled) runDaysText(program.runDays) else stringResource(R.string.program_schedule_none),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    when {
                        !program.isScheduled -> stringResource(R.string.program_schedule_none_sub)
                        program.reminderMinute != null -> stringResource(R.string.program_reminder_at, formatMinuteOfDay(program.reminderMinute))
                        else -> stringResource(R.string.program_no_reminder)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** "Mon, Wed, Fri" in the locale's week order. */
fun runDaysText(days: RunDays): String {
    val locale = Locale.getDefault()
    val first = WeekFields.of(locale).firstDayOfWeek
    return (0L until 7L).map { first.plus(it) }.filter { it in days }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
}

// ---- Run sheet ---------------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RunSheet(
    item: ProgramItem,
    program: Program,
    next: ProgramItem?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onMove: (LocalDate) -> Unit,
    onSetDone: (Boolean) -> Unit,
    onRepeatWeek: () -> Unit,
) {
    val plan = rememberPlan(item)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            Text(runName(item), style = MaterialTheme.typography.headlineSmall)
            val status = when {
                item.done -> stringResource(R.string.program_run_done)
                item.plannedDate != null -> stringResource(R.string.program_run_planned, relativeDay(item.plannedDate, today))
                else -> stringResource(R.string.program_run_unscheduled)
            }
            val minutes = plan?.let { stringResource(R.string.program_minutes, (it.totalSec + 30) / 60) }
            Text(listOfNotNull(status, minutes).joinToString(". "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(item.workout.description ?: item.workout.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp, bottom = 12.dp))
            plan?.let { BeltProfile(it, Modifier.fillMaxWidth().height(72.dp), description = stringResource(R.string.profile_chart_description)) }

            val isNext = item.id == next?.id
            if (isNext) {
                Button(onClick = onStart, shape = PrimaryButtonShape, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 56.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text(stringResource(R.string.program_start_run), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
                }
            } else if (!item.done && next != null) {
                Text(
                    stringResource(R.string.program_run_locked, runName(next).lowercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }

            if (!item.done && program.isScheduled) {
                Text(stringResource(R.string.program_move_to), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                val earliest = remember(program.items, item.id, today) { ProgramScheduler.earliestMove(program.items, item.id, today) }
                MoveDayButtons(planned = item.plannedDate, earliest = earliest, today = today, onMove = onMove)
            }

            // Pulled left by the buttons' own padding, so their text lines up with the rest of the sheet.
            FlowRow(Modifier.padding(top = 12.dp).offset(x = (-12).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onSetDone(!item.done) }) {
                    Text(stringResource(if (item.done) R.string.program_mark_not_done else R.string.program_mark_done))
                }
                TextButton(onClick = onRepeatWeek) {
                    Text(stringResource(R.string.program_repeat_week, weekLabel(item).lowercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])))
                }
                TextButton(onClick = onEdit) { Text(stringResource(R.string.program_edit_run)) }
            }
            Text(stringResource(R.string.program_run_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---- Schedule sheet ----------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleSheet(program: Program, today: LocalDate, onDismiss: () -> Unit, onSave: (RunDays, Int?) -> Unit) {
    val initialDays = if (program.isScheduled) program.runDays else DEFAULT_RUN_DAYS
    var mask by rememberSaveable { mutableIntStateOf(initialDays.mask) }
    var remind by rememberSaveable { mutableStateOf(program.reminderMinute != null || !program.isScheduled) }
    var minute by rememberSaveable { mutableIntStateOf(program.reminderMinute ?: DEFAULT_REMINDER) }
    val days = RunDays(mask)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            Text(stringResource(R.string.program_run_days), style = MaterialTheme.typography.headlineSmall)
            Text(
                if (days.isEmpty) stringResource(R.string.program_pick_days) else pluralStringResource(R.plurals.program_runs_per_week, days.count, days.count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ScheduleFields(
                days = days,
                onDays = { mask = it.mask },
                remind = remind,
                onRemind = { remind = it },
                minute = minute,
                onMinute = { minute = it },
            )
            if (!days.isEmpty) {
                val preview = remember(mask, program.items) {
                    ProgramScheduler.reflow(program.items, days, today).filter { !it.done }.take(4)
                }
                Text(stringResource(R.string.program_next_runs), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                preview.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(runName(item), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        item.plannedDate?.let { Text(relativeDay(it, today), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            Button(
                onClick = { onSave(days, if (remind) minute else null) },
                enabled = !days.isEmpty,
                shape = PrimaryButtonShape,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.program_save_schedule), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

