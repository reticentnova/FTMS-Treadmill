package com.example.ftmstreadmill.ui.workouts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.WorkoutFormat
import com.example.ftmstreadmill.ui.common.Units
import androidx.compose.foundation.layout.heightIn
import com.example.ftmstreadmill.data.ConnectionState
import com.example.ftmstreadmill.ui.common.BeltProfile
import com.example.ftmstreadmill.ui.common.FlightEnd
import com.example.ftmstreadmill.ui.common.FlightPart
import com.example.ftmstreadmill.ui.common.FlightText
import com.example.ftmstreadmill.ui.common.LocalCardFlight
import com.example.ftmstreadmill.ui.common.flightBelt
import com.example.ftmstreadmill.ui.common.follows
import com.example.ftmstreadmill.ui.common.rememberBeltPaint
import com.example.ftmstreadmill.ui.common.screenTextWidth
import com.example.ftmstreadmill.ui.common.rememberEntrance
import com.example.ftmstreadmill.ui.common.segmentSummary
import com.example.ftmstreadmill.ui.nav.Route
import com.example.ftmstreadmill.ui.programs.AddToProgramSheet
import com.example.ftmstreadmill.workout.io.WorkoutJson
import com.example.ftmstreadmill.workout.model.Repeat
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import com.example.ftmstreadmill.workout.model.SpeedUnit
import com.example.ftmstreadmill.workout.model.Workout
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailScreen(
    route: Route.WorkoutDetail,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onCustomize: (String) -> Unit,
    onStarted: () -> Unit,
    onConnect: () -> Unit,
    onNewProgram: (workoutId: Long?, presetId: String?) -> Unit,
) {
    val viewModel = hiltViewModel<WorkoutDetailViewModel, WorkoutDetailViewModel.Factory>(
        key = route.toString(),
        creationCallback = { it.create(route) },
    )
    val loaded by viewModel.uiState.collectAsStateWithLifecycle()
    val flight = LocalCardFlight.current
    val screen = flight?.screen
    // The tapped card already has the workout, so it can start to grow without waiting for it to load.
    val state = if (loaded.loading) loaded.startingWith(flight?.from) else loaded
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val entrance = rememberEntrance(ready = !state.loading)
    val deletedText = stringResource(R.string.workout_deleted, state.workout?.name.orEmpty())
    var showBusy by remember { mutableStateOf(false) }
    var addingToProgram by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(WorkoutJson.MIME_TYPE)) { uri ->
        viewModel.writeExport(uri) { ok ->
            scope.launch { snackbar.showSnackbar(resources.getString(if (ok) R.string.export_done else R.string.export_failed)) }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { FlightText(state.workout?.name.orEmpty(), screen, FlightPart.NAME, Modifier.widthIn(max = screenTextWidth()), maxLines = 2) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    if (state.workout != null) {
                        if (state.isPreset) {
                            TextButton(onClick = { state.presetId?.let(onCustomize) }) { Text(stringResource(R.string.customize)) }
                        } else {
                            IconButton(onClick = { state.savedId?.let(onEdit) }) { Icon(Icons.Outlined.Edit, stringResource(R.string.edit)) }
                        }
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.menu)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (state.isPreset) R.string.add_to_my_workouts else R.string.duplicate)) },
                                    onClick = {
                                        menu = false
                                        scope.launch {
                                            viewModel.saveCopy()
                                            snackbar.showSnackbar(resources.getString(R.string.workout_copied, state.workout?.name.orEmpty()))
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.program_add_to)) },
                                    onClick = {
                                        menu = false
                                        addingToProgram = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export)) },
                                    onClick = {
                                        menu = false
                                        exportLauncher.launch(viewModel.exportFileName())
                                    },
                                )
                                if (!state.isPreset) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.delete)) },
                                        onClick = {
                                            menu = false
                                            viewModel.delete(deletedText, onBack)
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            if (state.workout != null) {
                StartPanel(
                    state = state,
                    onStart = {
                        if (viewModel.start()) onStarted() else showBusy = true
                    },
                    onOpenRunning = onStarted,
                    onConnect = { scope.launch { if (!viewModel.connect()) onConnect() } },
                    modifier = if (screen == null) Modifier else Modifier.onPlaced { screen.bottomBar.coordinates = it },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val density = LocalDensity.current
        if (screen != null) SideEffect {
            screen.topBarHeight = with(density) { padding.calculateTopPadding().toPx() }
            screen.titleCollapsed = { scrollBehavior.state.collapsedFraction > 0.5f }
        }
        val workout = state.workout
        val plan = state.plan
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            workout == null || plan == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.workout_not_found))
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                workout.description?.let {
                    item {
                        FlightText(
                            it,
                            screen,
                            FlightPart.DESCRIPTION,
                            Modifier.follows(FlightPart.NAME, own = FlightPart.DESCRIPTION),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                item {
                    BeltProfile(
                        plan,
                        Modifier.fillMaxWidth().height(140.dp).flightBelt(screen, rememberBeltPaint(plan)),
                        description = stringResource(R.string.profile_chart_description),
                        entrance = entrance,
                    )
                }
                item { FlightText(workoutStats(plan, state.imperial), screen, FlightPart.STATS, style = MaterialTheme.typography.titleSmall) }
                item {
                    Text(
                        stringResource(R.string.segments),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.follows(FlightPart.STATS).padding(top = 8.dp),
                    )
                }
                item { Box(Modifier.follows(FlightPart.STATS)) { WorkoutStructure(workout, state.imperial) } }
            }
        }
    }

    val workout = state.workout
    if (addingToProgram && workout != null) {
        AddToProgramSheet(
            workout = workout,
            sourceWorkoutId = state.savedId,
            onDismiss = { addingToProgram = false },
            onNewProgram = {
                addingToProgram = false
                onNewProgram(state.savedId, state.presetId)
            },
            onAdded = { name ->
                addingToProgram = false
                scope.launch { snackbar.showSnackbar(resources.getString(R.string.program_added, name)) }
            },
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

/** While the workout loads, it's the one on the [card] that was tapped. */
private fun WorkoutDetailUiState.startingWith(card: FlightEnd?): WorkoutDetailUiState {
    val workout = card?.workout ?: return this
    return copy(loading = false, workout = workout, plan = WorkoutPlan.of(workout), imperial = card.imperial)
}

/** The bottom action area: Start when the treadmill is ready, otherwise what's needed to get there. */
@Composable
private fun StartPanel(
    state: WorkoutDetailUiState,
    onStart: () -> Unit,
    onOpenRunning: () -> Unit,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val connection = state.connection
            val buttonModifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            when {
                state.isThisRunning -> Button(onClick = onOpenRunning, modifier = buttonModifier) {
                    Text(stringResource(R.string.open_workout), style = MaterialTheme.typography.titleMedium)
                }
                connection is ConnectionState.Ready -> {
                    if (!connection.hasControl) {
                        Text(
                            stringResource(R.string.monitor_only_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Button(onClick = onStart, modifier = buttonModifier) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Text(
                            stringResource(R.string.start_workout),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
                connection is ConnectionState.Connecting || connection is ConnectionState.Initializing ||
                    connection is ConnectionState.Reconnecting -> FilledTonalButton(onClick = {}, enabled = false, modifier = buttonModifier) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.state_connecting), modifier = Modifier.padding(start = 12.dp))
                }
                else -> {
                    Text(
                        stringResource(R.string.connect_to_start),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = onConnect, modifier = buttonModifier) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null)
                        Text(stringResource(R.string.connect_treadmill), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

/** Warmup, intervals (with repeat blocks grouped) and cooldown as written. */
@Composable
fun WorkoutStructure(workout: Workout, imperial: Boolean) {
    val units = workout.units
    val maxIncline = remember(workout) { maxOf(10.0, maxIncline(workout)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        workout.warmup?.let { SegmentRow(stringResource(R.string.segment_warmup), it, units, imperial, null) }
        var number = 0
        workout.intervals.forEach { step ->
            when (step) {
                is Segment -> {
                    number++
                    SegmentRow(step.name ?: stringResource(R.string.segment_interval_n, number), step, units, imperial, step.incline / maxIncline)
                }
                is Repeat -> OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                stringResource(R.string.repeat_times, step.times),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        val start = number
                        step.intervals.forEachIndexed { i, s ->
                            SegmentRow(s.name ?: stringResource(R.string.segment_interval_n, start + i + 1), s, units, imperial, s.incline / maxIncline)
                        }
                        number += step.times * step.intervals.size
                    }
                }
            }
        }
        workout.cooldown?.let { SegmentRow(stringResource(R.string.segment_cooldown), it, units, imperial, null) }
    }
}

/** Name, length, speed in blue and incline in amber, matching the belt strip above. */
@Composable
private fun SegmentRow(title: String, segment: Segment, units: SpeedUnit, imperial: Boolean, @Suppress("UNUSED_PARAMETER") intensity: Double?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            com.example.ftmstreadmill.ui.common.segmentLength(segment.ends, segment.durationSec, segment.distance?.let(units::distanceToMeters), imperial),
            style = com.example.ftmstreadmill.ui.theme.Numerals.body,
            modifier = Modifier.padding(start = 8.dp),
        )
        Text(
            "${Units.formatSpeed(units.toKmh(segment.speed), imperial)} ${com.example.ftmstreadmill.ui.common.speedUnitLabel(imperial)}",
            style = com.example.ftmstreadmill.ui.theme.Numerals.body,
            color = com.example.ftmstreadmill.ui.theme.Ftms.colors.speed,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.width(84.dp),
        )
        Text(
            "${WorkoutFormat.incline(segment.incline)}%",
            style = com.example.ftmstreadmill.ui.theme.Numerals.body,
            color = com.example.ftmstreadmill.ui.theme.Ftms.colors.incline,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.width(52.dp),
        )
    }
}

private fun maxIncline(workout: Workout): Double = workout.intervals.flatMap { step ->
    when (step) {
        is Segment -> listOf(step.incline)
        is Repeat -> step.intervals.map { it.incline }
    }
}.maxOrNull() ?: 0.0
