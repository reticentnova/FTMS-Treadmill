package com.example.ftmstreadmill.ui.control

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.BeltProfile
import com.example.ftmstreadmill.ui.common.Entrance
import com.example.ftmstreadmill.ui.programs.DoneBadge
import com.example.ftmstreadmill.ui.programs.formatDay
import com.example.ftmstreadmill.ui.programs.relativeDay
import com.example.ftmstreadmill.ui.programs.rememberPlan
import com.example.ftmstreadmill.ui.programs.runName
import com.example.ftmstreadmill.ui.programs.weekLabel
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.PrimaryButtonShape
import com.example.ftmstreadmill.workout.ProgramToday
import com.example.ftmstreadmill.workout.StripDay
import com.example.ftmstreadmill.workout.StripMark
import com.example.ftmstreadmill.workout.TodayHeadline
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields

/**
 * The active program's next run, at the top of the Treadmill tab: when it is, what it is, this week at a glance,
 * and Start. With no active program the card isn't shown.
 */
@Composable
fun TodayCard(
    state: TodayUiState,
    onStart: (ProgramItem) -> Unit,
    onNotToday: (ProgramItem) -> Unit,
    onRunEarly: (ProgramItem) -> Unit,
    onDismissFinish: (Program) -> Unit,
    entrance: Entrance? = null,
) {
    val finished = state.finished
    if (finished != null) {
        FinishedCard(finished, onDismiss = { onDismissFinish(finished) })
        return
    }
    val program = state.program ?: return
    val next = state.progress?.next ?: return
    val today = state.today
    val headline = ProgramToday.headline(next, today)
    val plan = rememberPlan(next)
    val weeks = program.items.maxOf { it.displayWeek }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    program.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Text(
                    stringResource(R.string.today_week_of, weekLabel(next), weeks),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                headlineText(headline),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp),
            )
            val minutes = plan?.let { stringResource(R.string.program_minutes, (it.totalSec + 30) / 60) }
            Text(
                if (minutes != null) stringResource(R.string.today_run_line, runName(next), minutes) else runName(next),
                style = MaterialTheme.typography.titleMedium,
            )
            next.workout.description?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            plan?.let {
                BeltProfile(
                    it,
                    Modifier.fillMaxWidth().padding(top = 8.dp).height(44.dp),
                    description = stringResource(R.string.profile_chart_description),
                    entrance = entrance,
                )
            }
            WeekStrip(ProgramToday.weekStrip(program.items, today, firstDayOfWeek()), Modifier.padding(vertical = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { onStart(next) },
                    shape = PrimaryButtonShape,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text(stringResource(R.string.today_start), modifier = Modifier.padding(start = 6.dp))
                }
                if (program.isScheduled) {
                    val early = ProgramToday.canRunEarly(next, today)
                    OutlinedButton(
                        onClick = { if (early) onRunEarly(next) else onNotToday(next) },
                        shape = PrimaryButtonShape,
                        modifier = Modifier.heightIn(min = 52.dp),
                    ) {
                        Text(stringResource(if (early) R.string.today_run_early else R.string.today_not_today))
                    }
                }
            }
        }
    }
}

@Composable
private fun headlineText(headline: TodayHeadline): String = when (headline) {
    TodayHeadline.Today -> stringResource(R.string.today_today)
    TodayHeadline.Tomorrow -> stringResource(R.string.today_tomorrow)
    is TodayHeadline.Later -> stringResource(R.string.today_later, formatDay(headline.date))
    is TodayHeadline.Waiting -> stringResource(
        R.string.today_waiting,
        headline.date.dayOfWeek.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0]),
    )
    TodayHeadline.Unscheduled -> stringResource(R.string.today_unscheduled)
}

@Composable
private fun firstDayOfWeek() = WeekFields.of(LocalConfiguration.current.locales[0]).firstDayOfWeek

/** Seven days in locale order: done runs checked, planned runs ringed, missed runs gray, rest days a dash. */
@Composable
private fun WeekStrip(days: List<StripDay>, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val rest = stringResource(R.string.today_strip_rest)
    val done = stringResource(R.string.program_cal_done)
    val planned = stringResource(R.string.program_cal_planned)
    val missed = stringResource(R.string.program_cal_missed)
    val label = stringResource(R.string.today_strip)
    Row(modifier.fillMaxWidth().semantics { contentDescription = label }) {
        days.forEach { day ->
            val dayName = day.date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            val run = day.item?.let { runName(it) }
            val description = when (day.mark) {
                StripMark.REST -> "$dayName: $rest"
                StripMark.DONE -> "$dayName: $run, $done"
                StripMark.PLANNED -> "$dayName: $run, $planned"
                StripMark.MISSED -> "$dayName: $run, $missed"
            }
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (day.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (day.isToday) FontWeight.SemiBold else FontWeight.Normal,
                )
                val ring = if (day.isToday) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape).padding(4.dp) else Modifier.padding(4.dp)
                Box(ring.size(32.dp), contentAlignment = Alignment.Center) {
                    when (day.mark) {
                        StripMark.DONE -> DoneBadge(size = 24)
                        StripMark.PLANNED -> Box(Modifier.size(24.dp).border(2.dp, Ftms.colors.speed, CircleShape))
                        StripMark.MISSED -> Box(Modifier.size(24.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
                        StripMark.REST -> Text("–", color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** Shown once after the last run of a program, until dismissed. */
@Composable
private fun FinishedCard(program: Program, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.Flag, contentDescription = null, tint = Ftms.colors.speed, modifier = Modifier.size(32.dp))
            Text(
                stringResource(R.string.today_finished_title, program.name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            val runs = program.items.size
            val weeks = program.weeks.size
            Text(
                stringResource(
                    R.string.today_finished_body,
                    pluralStringResource(R.plurals.today_runs, runs, runs),
                    pluralStringResource(R.plurals.today_weeks, weeks, weeks),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.today_finished_dismiss))
            }
        }
    }
}

/** Not today: moves the run to one of the next three days; the runs after it follow. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MoveRunSheet(item: ProgramItem, today: LocalDate, onMove: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = remember(today) { ProgramToday.moveOptions(today) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.today_move_title, runName(item)),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.today_move_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                options.forEach { date ->
                    FilterChip(selected = false, onClick = { onMove(date) }, label = { Text(relativeDay(date, today)) })
                }
            }
        }
    }
}
