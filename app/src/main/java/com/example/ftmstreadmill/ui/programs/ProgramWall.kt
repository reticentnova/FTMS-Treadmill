package com.example.ftmstreadmill.ui.programs

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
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
import com.example.ftmstreadmill.ui.common.sinkWhenPressed
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramProgress
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

// ---- Names and dates ---------------------------------------------------------------------------------------------

@Composable
fun weekLabel(item: ProgramItem): String =
    stringResource(if (item.isRepeat) R.string.program_week_again else R.string.program_week, item.displayWeek)

@Composable
fun runName(item: ProgramItem): String =
    stringResource(if (item.isRepeat) R.string.program_run_name_again else R.string.program_run_name, item.displayWeek, item.position + 1)

private val dayFormat = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

/** "Today", "Tomorrow" or "Fri, Dec 18". */
@Composable
fun relativeDay(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.program_today)
    today.plusDays(1) -> stringResource(R.string.program_tomorrow)
    else -> date.format(dayFormat)
}

fun formatDay(date: LocalDate): String = date.format(dayFormat)

fun formatMinuteOfDay(minute: Int): String =
    LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** The run as a belt profile; null if the stored workout can't be planned. */
@Composable
fun rememberPlan(item: ProgramItem): WorkoutPlan? = remember(item.workout) { runCatching { WorkoutPlan.of(item.workout) }.getOrNull() }

// ---- Status ------------------------------------------------------------------------------------------------------

@Composable
fun StatusChip(program: Program, progress: ProgramProgress, behindCount: Int) {
    val (icon, text) = when {
        progress.isFinished -> Icons.Outlined.Flag to stringResource(R.string.program_status_finished)
        program.status == ProgramStatus.PAUSED -> Icons.Outlined.PauseCircle to stringResource(R.string.program_status_paused)
        !program.isScheduled -> Icons.Outlined.CalendarMonth to stringResource(R.string.program_status_unscheduled)
        behindCount > 0 -> Icons.Outlined.ErrorOutline to pluralStringResource(R.plurals.program_status_behind, behindCount, behindCount)
        else -> Icons.Default.Check to stringResource(R.string.program_status_on_track)
    }
    ChipLabel(icon, text)
}

@Composable
private fun ChipLabel(icon: ImageVector, text: String) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

/**
 * One tick per run, grouped by week: done ticks solid, the next one in the speed color. With an [entrance] those fill
 * in, one after the other, when the screen opens.
 */
@Composable
fun ProgramRuler(program: Program, progress: ProgramProgress, modifier: Modifier = Modifier, entrance: Entrance? = null) {
    val done = MaterialTheme.colorScheme.onSurface
    val next = Ftms.colors.speed
    val later = MaterialTheme.colorScheme.outlineVariant
    val description = stringResource(R.string.program_progress_description, progress.done, progress.total)
    val filled = program.items.count { it.done || it.id == progress.next?.id }
    var index = 0
    Row(
        modifier.fillMaxWidth().height(10.dp).clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        program.weeks.forEach { week ->
            Row(Modifier.weight(week.size.toFloat()).fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                week.forEach { item ->
                    val color = when {
                        item.done -> done
                        item.id == progress.next?.id -> next
                        else -> null
                    }
                    val turn = if (color != null) index++ else 0
                    Box(
                        Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(2.dp)).drawBehind {
                            val shown = if (color == null) 0f else entrance?.inTurn(turn, filled, TICK_MS, RULER_MS) ?: 1f
                            if (shown < 1f) drawRect(later)
                            if (color != null) drawRect(color, size = size.copy(width = size.width * shown))
                        },
                    )
                }
            }
        }
    }
}

private const val TICK_MS = 130
private const val RULER_MS = 350

// ---- Wall --------------------------------------------------------------------------------------------------------

/**
 * Every run as its own belt profile, one row per week. Done runs are in color with a check; the next run has a
 * speed-colored outline; runs not reached yet are gray, so the plan visibly fills in as it goes.
 */
@Composable
fun ProgramWall(
    program: Program,
    progress: ProgramProgress,
    onOpen: ((ProgramItem) -> Unit)?,
    modifier: Modifier = Modifier,
    /** A run that just turned done or not done, while its cell changes. */
    change: CellChange? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        program.weeks.forEach { week ->
            val current = week.any { it.id == progress.next?.id }
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    weekLabel(week.first()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(64.dp).padding(top = 14.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    week.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { item ->
                                WallCell(
                                    item,
                                    isNext = item.id == progress.next?.id,
                                    onClick = onOpen?.let { open -> { open(item) } },
                                    modifier = Modifier.weight(1f),
                                    change = change?.takeIf { it.itemId == item.id },
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WallCell(item: ProgramItem, isNext: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, change: CellChange? = null) {
    val plan = rememberPlan(item)
    val shape = RoundedCornerShape(8.dp)
    val state = stringResource(
        when {
            item.done -> R.string.program_cell_done
            isNext -> R.string.program_cell_next
            else -> R.string.program_cell_later
        },
    )
    val name = runName(item)
    val description = listOfNotNull(name, state, item.plannedDate?.let(::formatDay)).joinToString(", ")
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(48.dp)
            .sinkWhenPressed(interactions)
            .clip(shape)
            .background(if (item.done || isNext) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow)
            .then(if (isNext) Modifier.border(2.dp, Ftms.colors.speed, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(interactions, LocalIndication.current, onClick = onClick) else Modifier)
            .semantics { contentDescription = description },
    ) {
        if (plan != null) {
            val inset = Modifier.fillMaxSize().padding(8.dp)
            val gray = MaterialTheme.colorScheme.outlineVariant
            if (change != null) {
                BeltProfile(plan, inset, tint = if (!isNext) gray else null)
                BeltProfile(
                    plan,
                    if (item.done) {
                        inset.drawWithContent { clipRect(right = size.width * change.color()) { this@drawWithContent.drawContent() } }
                    } else {
                        inset.graphicsLayer { alpha = change.color() }
                    },
                )
            } else {
                BeltProfile(plan, inset, tint = if (!item.done && !isNext) gray else null)
            }
        }
        if (item.done || change != null) {
            DoneBadge(
                Modifier.align(Alignment.TopEnd).padding(3.dp).then(if (change != null) Modifier.graphicsLayer { alpha = change.check() } else Modifier),
                drawn = { if (change != null && item.done) change.check() else 1f },
            )
        }
    }
}

/** A check in a filled circle. [drawn] is how much of the check to show, for one that draws itself. */
@Composable
fun DoneBadge(modifier: Modifier = Modifier, size: Int = 15, drawn: () -> Float = { 1f }) {
    Box(
        modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.surface,
            modifier = Modifier.size((size * 0.7f).dp).drawWithContent { clipRect(right = this.size.width * drawn()) { this@drawWithContent.drawContent() } },
        )
    }
}

// ---- Calendar ----------------------------------------------------------------------------------------------------

/** A month of the program: run days marked done, planned or missed. Tapping a run day opens that run. */
@Composable
fun ProgramCalendar(
    program: Program,
    today: LocalDate,
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    onOpen: (ProgramItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val byDate = remember(program.items) {
        program.items.filter { it.plannedDate != null }.groupBy { it.plannedDate!! }.mapValues { (_, items) -> items.firstOrNull { !it.done } ?: items.first() }
    }
    val res = LocalResources.current
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonth(month.minusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.program_calendar_prev))
            }
            Text(
                "${month.month.getDisplayName(TextStyle.FULL, locale)} ${month.year}",
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onMonth(month.plusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.program_calendar_next))
            }
        }
        Row {
            repeat(7) { i ->
                Text(
                    firstDay.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                )
            }
        }
        val lead = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
        val cells: List<LocalDate?> = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                week.forEach { date ->
                    val item = date?.let(byDate::get)
                    if (date == null) Spacer(Modifier.weight(1f)) else CalendarDay(
                        date = date,
                        item = item,
                        today = today,
                        description = item?.let {
                            res.getString(
                                R.string.program_cal_day_run,
                                formatDay(date),
                                runNameFor(res, it),
                                res.getString(
                                    when {
                                        it.done -> R.string.program_cal_done
                                        date < today -> R.string.program_cal_missed
                                        else -> R.string.program_cal_planned
                                    },
                                ).lowercase(locale),
                            )
                        } ?: formatDay(date),
                        onClick = item?.let { { onOpen(it) } },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 6.dp)) {
            Legend(DayMark.DONE, stringResource(R.string.program_cal_done))
            Legend(DayMark.PLANNED, stringResource(R.string.program_cal_planned))
            Legend(DayMark.MISSED, stringResource(R.string.program_cal_missed))
        }
    }
}

fun runNameFor(res: android.content.res.Resources, item: ProgramItem): String =
    res.getString(if (item.isRepeat) R.string.program_run_name_again else R.string.program_run_name, item.displayWeek, item.position + 1)

private enum class DayMark { DONE, PLANNED, MISSED }

@Composable
private fun CalendarDay(
    date: LocalDate,
    item: ProgramItem?,
    today: LocalDate,
    description: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    val isToday = date == today
    Column(
        modifier
            .height(56.dp)
            .clip(shape)
            .then(if (item != null) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier)
            .then(if (isToday) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
            color = if (date < today && !isToday) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
        )
        if (item != null) {
            DayMarker(
                when {
                    item.done -> DayMark.DONE
                    date < today -> DayMark.MISSED
                    else -> DayMark.PLANNED
                },
            )
        }
    }
}

@Composable
private fun DayMarker(mark: DayMark, size: Int = 18) {
    when (mark) {
        DayMark.DONE -> DoneBadge(size = size)
        DayMark.PLANNED -> Box(Modifier.size(size.dp).border(2.dp, Ftms.colors.speed, CircleShape))
        DayMark.MISSED -> Box(Modifier.size(size.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
    }
}

@Composable
private fun Legend(mark: DayMark, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DayMarker(mark, size = 14)
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
    }
}
