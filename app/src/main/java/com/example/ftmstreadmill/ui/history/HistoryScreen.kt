package com.example.ftmstreadmill.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.toArgb
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.ProgramRunLabel
import com.example.ftmstreadmill.ui.common.BeltProfile
import com.example.ftmstreadmill.ui.common.EmptyBelt
import com.example.ftmstreadmill.ui.common.Entrance
import com.example.ftmstreadmill.ui.common.SegmentedToggle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Share
import com.example.ftmstreadmill.data.export.ExportFormat
import com.example.ftmstreadmill.ui.theme.Numerals
import kotlin.math.abs
import com.example.ftmstreadmill.ui.common.ProgressRing
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material3.Surface
import com.example.ftmstreadmill.ui.common.MetricValue
import com.example.ftmstreadmill.ui.common.SettingsAction
import com.example.ftmstreadmill.ui.common.Badge
import com.example.ftmstreadmill.ui.common.HealthConnectButton
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.ui.common.WorkoutFormat
import com.example.ftmstreadmill.ui.common.distanceUnitLabel
import com.example.ftmstreadmill.ui.common.rememberEntrance
import com.example.ftmstreadmill.ui.common.sinkWhenPressed
import com.example.ftmstreadmill.ui.run.SessionSegments
import com.example.ftmstreadmill.ui.run.SessionStats
import com.example.ftmstreadmill.ui.run.endReasonText
import com.example.ftmstreadmill.workout.model.Session
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onOpen: (Long) -> Unit,
    onBrowseWorkouts: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val locale = LocalConfiguration.current.locales[0]
    val monthFormat = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val entrance = rememberEntrance(ready = !state.loading)
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_history)) },
                actions = { SettingsAction(onOpenSettings) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.isEmpty -> EmptyHistory(Modifier.padding(padding), onBrowseWorkouts)
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "week") { WeekCard(state, entrance) }
                item(key = "trends") { TrendsCard(state, entrance) }
                item(key = "records") { RecordsCard(state) }
                state.months.forEach { (month, sessions) ->
                    item(key = "m$month") {
                        Text(
                            month.format(monthFormat),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                        )
                    }
                    items(sessions, key = { it.id }) { session ->
                        SessionRow(session, state.imperial, session.programItemId?.let(state.programRuns::get)) { onOpen(session.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekCard(state: HistoryUiState, entrance: Entrance) {
    val week = state.thisWeek
    val goal = state.weeklyGoal
    val imperial = state.imperial
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val ringLabel = stringResource(R.string.week_goal_progress, week.sessions, goal)
            Box(Modifier.size(64.dp).semantics { contentDescription = ringLabel }, contentAlignment = Alignment.Center) {
                ProgressRing(1f - (week.sessions.toFloat() / goal).coerceIn(0f, 1f), Modifier.fillMaxSize(), strokeWidth = 8f, drawn = { entrance.at(0f, SWEEP_MS) })
                // A reached goal gets one small nudge as the ring closes.
                val nudge = if (week.sessions < goal) Modifier else Modifier.graphicsLayer {
                    val scale = 1f + 0.12f * (1f - abs(2f * entrance.at(NUDGE_DELAY_MS, NUDGE_MS) - 1f))
                    scaleX = scale
                    scaleY = scale
                }
                Text("${week.sessions}/$goal", style = Numerals.body, modifier = nudge)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.workouts_this_week), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        R.string.week_totals,
                        Units.formatDuration(week.activeSec),
                        Units.formatDistance(week.distanceMeters, imperial),
                        distanceUnitLabel(imperial),
                    ),
                    style = Numerals.body,
                )
            }
            if (state.streakWeeks > 0) {
                Row(Modifier.align(Alignment.Top), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        stringResource(R.string.streak_weeks, state.streakWeeks),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private const val SWEEP_MS = 400
private const val NUDGE_DELAY_MS = 360f
private const val NUDGE_MS = 180

/** Bars per week or month, distance or time; the current period is the solid bar. */
@Composable
private fun TrendsCard(state: HistoryUiState, entrance: Entrance) {
    var byTime by rememberSaveable { mutableStateOf(false) }
    var byMonth by rememberSaveable { mutableStateOf(false) }
    val imperial = state.imperial
    val periods = if (byMonth) state.monthTotals else state.weeks
    val values = periods.map { if (byTime) it.activeSec / 3600.0 else it.distanceMeters / if (imperial) 1609.344 else 1000.0 }
    val max = (values.maxOrNull() ?: 0.0).let { if (it <= 0.0) 1.0 else kotlin.math.ceil(it) }
    val labelFormat = remember(byMonth) { DateTimeFormatter.ofPattern(if (byMonth) "MMM" else "MMM d") }
    val unit = if (byTime) stringResource(R.string.hours) else distanceUnitLabel(imperial)
    val description = stringResource(
        R.string.trends_description,
        stringResource(if (byTime) R.string.metric_time else R.string.metric_distance),
        stringResource(if (byMonth) R.string.months else R.string.weeks),
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.trends), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Toggle(stringResource(R.string.metric_distance), stringResource(R.string.metric_time), byTime, { byTime = it }, Modifier.weight(1f))
                Toggle(stringResource(R.string.weeks), stringResource(R.string.months), byMonth, { byMonth = it }, Modifier.weight(1f))
            }
            Row {
                Text("${WorkoutFormat.incline(max)} ${if (byTime) stringResource(R.string.unit_hr) else unit}", style = Numerals.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TrendBars(
                values.map { (it / max).toFloat() },
                view = byTime to byMonth,
                entrance = entrance,
                modifier = Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = description },
            )
            Row(Modifier.fillMaxWidth()) {
                periods.forEachIndexed { i, period ->
                    val show = byMonth || i % 2 == 1 || i == periods.lastIndex
                    Text(
                        if (!show) "" else if (i == periods.lastIndex && !byMonth) stringResource(R.string.this_week_short) else period.start.format(labelFormat),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text(
                stringResource(if (byMonth) R.string.per_month else R.string.per_week, unit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Toggle(off: String, on: String, value: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier) {
    SegmentedToggle(listOf(false to off, true to on), value, onChange, modifier)
}

/** Longest, farthest and fastest, in the current unit system only. */
@Composable
private fun RecordsCard(state: HistoryUiState) {
    val r = state.records
    if (r.longest == null) return
    val imperial = state.imperial
    val dateFormat = remember { DateTimeFormatter.ofPattern("MMM d") }
    fun date(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(dateFormat)
    val rows = buildList {
        add(Triple(stringResource(R.string.record_longest), Units.formatDuration(r.longest.value.toInt()), date(r.longest.at)))
        r.farthest?.let {
            add(Triple(stringResource(R.string.record_farthest), "${Units.formatDistance(it.value.toInt(), imperial)} ${distanceUnitLabel(imperial)}", date(it.at)))
        }
        val names = if (imperial) listOf(R.string.record_fastest_mile, R.string.record_fastest_3mi) else listOf(R.string.record_fastest_km, R.string.record_fastest_5km)
        r.fastest.values.forEachIndexed { i, record ->
            record?.let { add(Triple(stringResource(names[i]), Units.formatDuration(it.value.toInt()), date(it.at))) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.records), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { (label, value, at) ->
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(label, modifier = Modifier.weight(1f))
                        Text(value, style = Numerals.title.copy(fontSize = 20.sp))
                        Text(
                            at,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(64.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionRow(session: Session, imperial: Boolean, programRun: ProgramRunLabel?, onClick: () -> Unit) {
    // Program workouts are often named after the program ("Couch to 5k week 3"); say each part once.
    val namedAfterProgram = programRun != null && session.workoutName.startsWith(programRun.programName, ignoreCase = true)
    val interactions = remember { MutableInteractionSource() }
    androidx.compose.material3.Card(
        onClick = onClick,
        interactionSource = interactions,
        modifier = Modifier.fillMaxWidth().sinkWhenPressed(interactions),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (namedAfterProgram) programRun.programName else session.workoutName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // Most workouts are completed, so only the exceptions are marked.
                if (!session.completed) Badge(stringResource(R.string.ended_early))
            }
            programRun?.let { ProgramRunLine(it, showProgram = !namedAfterProgram) }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(formatDateTime(session.startedAt), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        listOfNotNull(
                            Units.formatDuration(session.activeSec),
                            session.distanceMeters?.let { "${Units.formatDistance(it, imperial)} ${distanceUnitLabel(imperial)}" },
                            session.kcal?.let { "$it ${stringResource(R.string.unit_kcal)}" },
                        ).joinToString("   "),
                        style = Numerals.body,
                    )
                }
                val plan = remember(session) { session.workout?.let(WorkoutPlan::of) }
                plan?.let {
                    // A workout that ended early fades after the point it reached.
                    val reached = if (session.completed) null else session.activeSec.toFloat() / it.totalSec.coerceAtLeast(1)
                    BeltProfile(it, Modifier.size(width = 112.dp, height = 40.dp), progress = reached)
                }
            }
        }
    }
}

/** "Couch to 5k: Week 5, run 3" for a session that was a program run; without [showProgram], "Week 5, run 3". */
@Composable
private fun ProgramRunLine(run: ProgramRunLabel, showProgram: Boolean = true) {
    val name = stringResource(
        if (run.isRepeat) R.string.program_run_name_again else R.string.program_run_name,
        run.displayWeek,
        run.position + 1,
    )
    Text(
        if (showProgram) stringResource(R.string.history_program_run, run.programName, name) else name,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun EmptyHistory(modifier: Modifier, onBrowseWorkouts: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        EmptyBelt()
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.empty_history_title), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_history_body),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBrowseWorkouts) { Text(stringResource(R.string.browse_workouts)) }
    }
}

private fun formatDateTime(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(sessionId: Long, onBack: () -> Unit, onStarted: () -> Unit) {
    val viewModel = hiltViewModel<SessionDetailViewModel, SessionDetailViewModel.Factory>(
        key = "session-$sessionId",
        creationCallback = { it.create(sessionId) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deletedText = stringResource(R.string.session_deleted)
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val snackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
    var showShare by rememberSaveable { mutableStateOf(false) }
    var pendingFormat by rememberSaveable { mutableStateOf<ExportFormat?>(null) }
    val savedText = stringResource(R.string.export_done)
    val failedText = stringResource(R.string.export_failed)
    val createDocument = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val format = pendingFormat
        pendingFormat = null
        if (uri != null && format != null) {
            scope.launch { snackbar.showSnackbar(if (viewModel.writeExport(context, uri, format)) savedText else failedText) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.session?.workoutName.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    IconButton(onClick = { showShare = true }, enabled = state.session != null) {
                        Icon(Icons.Outlined.Share, stringResource(R.string.export_or_share))
                    }
                    IconButton(onClick = { viewModel.delete(deletedText, onBack) }, enabled = state.session != null) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.delete))
                    }
                },
            )
        },
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
    ) { padding ->
        val session = state.session
        if (session == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (state.loading) CircularProgressIndicator() else Text(stringResource(R.string.session_not_found))
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    state.programRun?.let { ProgramRunLine(it) }
                    Text(formatDateTime(session.startedAt), style = MaterialTheme.typography.bodyLarge)
                    endReasonText(session.endReason)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Badge(stringResource(if (session.completed) R.string.completed else R.string.ended_early), emphasized = session.completed)
            }
            SessionStatGrid(session, state.imperial)
            if (session.samples.size >= 3) {
                Text(stringResource(R.string.speed_and_incline), style = MaterialTheme.typography.titleMedium)
                SpeedInclineChart(session, state.imperial)
                Text(stringResource(R.string.splits), style = MaterialTheme.typography.titleMedium)
                SplitsTable(session, state.imperial)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.canRunAgain) {
                    FilledTonalButton(onClick = { if (viewModel.runAgain()) onStarted() }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Text(stringResource(R.string.run_again), modifier = Modifier.padding(start = 6.dp))
                    }
                }
                HealthConnectButton(session.healthConnectExported, viewModel.healthConnectAvailability, viewModel::export)
            }
            SessionSegments(session, state.imperial)
        }
    }

    val shareSession = state.session
    val imageSpeed = com.example.ftmstreadmill.ui.theme.Ftms.colors.imageSpeed.toArgb()
    val imageIncline = com.example.ftmstreadmill.ui.theme.Ftms.colors.imageIncline.toArgb()
    if (showShare && shareSession != null) {
        ExportSheet(
            imperial = state.imperial,
            onExport = { format ->
                showShare = false
                pendingFormat = format
                createDocument.launch(com.example.ftmstreadmill.data.export.exportFileName(shareSession, format))
            },
            onShareImage = {
                showShare = false
                SummaryImage.share(context, shareSession, state.imperial, imageSpeed, imageIncline)
            },
            onDismiss = { showShare = false },
        )
    }

}

/** Export as TCX, FIT or CSV, or share a summary image. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(imperial: Boolean, onExport: (ExportFormat) -> Unit, onShareImage: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            Text(stringResource(R.string.export_or_share), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp))
            val rows = listOf(
                Triple(stringResource(R.string.export_tcx), stringResource(R.string.export_tcx_desc)) { onExport(ExportFormat.TCX) },
                Triple(stringResource(R.string.export_fit), stringResource(R.string.export_fit_desc)) { onExport(ExportFormat.FIT) },
                Triple(
                    stringResource(R.string.export_csv),
                    stringResource(if (imperial) R.string.export_csv_desc_imperial else R.string.export_csv_desc_metric),
                ) { onExport(ExportFormat.CSV) },
                Triple(stringResource(R.string.share_image), stringResource(R.string.share_image_desc), onShareImage),
            )
            rows.forEach { (title, desc, action) ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = action)
                        .padding(vertical = 12.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

