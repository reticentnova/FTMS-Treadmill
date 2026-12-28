package com.example.ftmstreadmill.ui.run

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.ui.common.distanceUnitLabel
import com.example.ftmstreadmill.ui.common.rememberAnimationsOn
import com.example.ftmstreadmill.ui.programs.CellChange
import com.example.ftmstreadmill.ui.programs.ProgramRuler
import com.example.ftmstreadmill.ui.programs.ProgramWall
import com.example.ftmstreadmill.ui.programs.formatMinuteOfDay
import com.example.ftmstreadmill.ui.programs.relativeDay
import com.example.ftmstreadmill.ui.programs.runName
import com.example.ftmstreadmill.ui.programs.weekLabel
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.Numerals
import com.example.ftmstreadmill.ui.theme.PrimaryButtonShape
import com.example.ftmstreadmill.workout.MomentHeadline
import com.example.ftmstreadmill.workout.ProgramToday
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.Session

/**
 * Shown first when a program run finishes: what the run meant for the program. The run's cell on the wall fills
 * in, then the next run and its day. Summary opens the regular workout summary; Done closes.
 */
@Composable
fun ProgramMoment(
    session: Session,
    itemId: Long,
    onSummary: () -> Unit,
    onDone: () -> Unit,
) {
    val viewModel = hiltViewModel<ProgramMomentViewModel, ProgramMomentViewModel.Factory>(
        key = "moment-$itemId-${session.startedAt}",
        creationCallback = { it.create(itemId) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val program = state.program
    val item = state.item

    // The program or run was deleted mid-run: there's nothing to celebrate, so show the summary.
    LaunchedEffect(state.loading, item == null) {
        if (!state.loading && item == null) onSummary()
    }
    // A completed run is marked done just after the session is saved; wait for it rather than flash "ended early".
    if (program == null || item == null || (session.completed && !item.done)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text(stringResource(R.string.moment_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val animationsOn = rememberAnimationsOn()
    val fill = remember { Animatable(0f) }
    // The run's color fills in left to right, then it gets its check.
    val change = remember(item.id) { CellChange(item.id, color = { fill.value }, check = { if (fill.value >= 1f) 1f else 0f }) }
    LaunchedEffect(item.done) {
        if (!item.done) return@LaunchedEffect
        if (animationsOn) fill.animateTo(1f, tween(FILL_MS, delayMillis = FILL_DELAY_MS, easing = FastOutSlowInEasing))
        else fill.snapTo(1f)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) { Icon(Icons.Default.Close, stringResource(R.string.moment_close)) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSummary) { Text(stringResource(R.string.moment_summary)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProgramChip(program.name)
                Headline(program, item, state.headline)
                val progress = state.progress
                if (progress != null) {
                    ProgramRuler(program, progress, Modifier.padding(top = 8.dp))
                    Text(
                        stringResource(R.string.program_runs_done, progress.done, progress.total),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ProgramWall(
                        program,
                        progress,
                        onOpen = null,
                        change = change.takeIf { item.done },
                    )
                }
                if (!item.done) {
                    FilledTonalButton(onClick = { viewModel.countAsDone(session.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Text(stringResource(R.string.moment_count_it), modifier = Modifier.padding(start = 6.dp))
                    }
                }
                Stats(session, program, item, state.imperial)
                val headline = state.headline
                when {
                    state.graduationAdded -> progress?.next?.let { next ->
                        InfoTile(stringResource(R.string.moment_grad_added, weekLabel(next)), null)
                    }
                    headline is MomentHeadline.ProgramFinished -> GraduationTile(
                        imperial = state.imperial,
                        onAdd = viewModel::addGraduationRun,
                    )
                    item.done -> progress?.next?.let { NextTile(program, it, state.today) }
                }
            }
        }
        Button(
            onClick = onDone,
            shape = PrimaryButtonShape,
            modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.moment_done)) }
    }
}

@Composable
private fun ProgramChip(name: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Check, contentDescription = null, tint = Ftms.colors.speed, modifier = Modifier.size(16.dp))
            Text(name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun Headline(program: Program, item: ProgramItem, headline: MomentHeadline?) {
    val (title, lead) = when (headline) {
        null -> stringResource(R.string.moment_ended_early, runName(item)) to stringResource(R.string.moment_ended_early_lead)
        is MomentHeadline.ProgramFinished -> {
            val runs = pluralStringResource(R.plurals.today_runs, headline.runs, headline.runs)
            val weeks = pluralStringResource(R.plurals.today_weeks, headline.weeks, headline.weeks)
            stringResource(R.string.moment_finished, program.name) to
                (program.goal?.let { stringResource(R.string.moment_finished_lead_goal, runs, weeks, it) }
                    ?: stringResource(R.string.moment_finished_lead, runs, weeks))
        }
        is MomentHeadline.Milestone -> stringResource(R.string.moment_run_done, runName(item)) to headline.text
        is MomentHeadline.WeekDone -> stringResource(R.string.moment_week_done, weekLabel(item)) to
            if (headline.weeksLeft == 1) stringResource(R.string.moment_week_done_last, headline.runs)
            else pluralStringResource(R.plurals.moment_week_done_lead, headline.weeksLeft, headline.runs, headline.weeksLeft)
        is MomentHeadline.RunDone -> stringResource(R.string.moment_run_done, runName(item)) to
            pluralStringResource(R.plurals.moment_runs_left, headline.runsLeft, headline.runsLeft)
    }
    Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
    Text(lead, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Stats(session: Session, program: Program, item: ProgramItem, imperial: Boolean) {
    val (doneThisWeek, weekSize) = ProgramToday.doneThisWeek(program, item.id)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Stat(Units.formatDuration(session.activeSec), stringResource(R.string.moment_stat_time), Modifier.weight(1f))
        Stat(Units.formatDistance(session.distanceMeters, imperial), distanceUnitLabel(imperial), Modifier.weight(1f))
        Stat(stringResource(R.string.moment_week_count, doneThisWeek, weekSize), stringResource(R.string.moment_stat_week), Modifier.weight(1f))
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = Numerals.title)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NextTile(program: Program, next: ProgramItem, today: java.time.LocalDate) {
    val date = next.plannedDate
    val sub = when {
        date == null -> stringResource(R.string.moment_next_unscheduled)
        program.reminderMinute != null -> stringResource(R.string.moment_next_at, relativeDay(date, today), formatMinuteOfDay(program.reminderMinute))
        else -> relativeDay(date, today)
    }
    InfoTile(stringResource(R.string.moment_next, runName(next)), sub)
}

@Composable
private fun InfoTile(title: String, sub: String?) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                sub?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
private fun GraduationTile(imperial: Boolean, onAdd: (String, (Boolean) -> String) -> Unit) {
    val res = LocalResources.current
    val distance = stringResource(if (imperial) R.string.moment_grad_mi else R.string.moment_grad_km)
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.moment_grad_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.moment_grad_body, distance), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(
                onClick = {
                    onAdd(res.getString(R.string.moment_grad_name)) { imp ->
                        res.getString(R.string.moment_grad_description, res.getString(if (imp) R.string.moment_grad_mi else R.string.moment_grad_km))
                    }
                },
                modifier = Modifier.padding(top = 4.dp),
            ) { Text(stringResource(R.string.moment_grad_add)) }
        }
    }
}

private const val FILL_MS = 1_000
private const val FILL_DELAY_MS = 250
