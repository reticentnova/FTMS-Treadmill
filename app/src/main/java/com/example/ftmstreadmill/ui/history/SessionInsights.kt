package com.example.ftmstreadmill.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.HistoryStats
import com.example.ftmstreadmill.ui.common.MetricValue
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.ui.common.distanceUnitLabel
import com.example.ftmstreadmill.ui.common.speedUnitLabel
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.Numerals
import com.example.ftmstreadmill.workout.model.Session
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Time, distance, pace, speed, calories and climb, two rows of three, in the user's units. */
@Composable
fun SessionStatGrid(session: Session, imperial: Boolean, modifier: Modifier = Modifier) {
    val distance = session.distanceMeters ?: 0
    val avgKmh = if (session.activeSec > 0 && distance > 0) distance / 1000.0 / (session.activeSec / 3600.0) else null
    val climb = remember(session) { HistoryStats.elevationGainMeters(session.samples) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row {
                MetricValue(stringResource(R.string.metric_time), Units.formatDuration(session.activeSec), "", Modifier.weight(1f))
                MetricValue(stringResource(R.string.metric_distance), Units.formatDistance(session.distanceMeters, imperial), distanceUnitLabel(imperial), Modifier.weight(1f))
                MetricValue(
                    stringResource(R.string.avg_pace),
                    Units.formatPace(avgKmh, imperial),
                    stringResource(if (imperial) R.string.unit_min_per_mi else R.string.unit_min_per_km),
                    Modifier.weight(1f),
                )
            }
            Row {
                MetricValue(stringResource(R.string.avg_speed), Units.formatSpeed(avgKmh, imperial), speedUnitLabel(imperial), Modifier.weight(1f), color = Ftms.colors.speed)
                MetricValue(stringResource(R.string.metric_calories), session.kcal?.toString() ?: "–", stringResource(R.string.unit_kcal), Modifier.weight(1f))
                MetricValue(
                    stringResource(R.string.climb),
                    Units.formatElevation(climb, imperial),
                    stringResource(if (imperial) R.string.unit_ft else R.string.unit_m),
                    Modifier.weight(1f),
                    color = Ftms.colors.incline,
                )
            }
        }
    }
}

/**
 * Speed over time as a blue line on the left axis, incline as an amber area on the right axis, from the samples
 * stored every 10 seconds. Nothing is drawn for runs with too few samples.
 */
@Composable
fun SpeedInclineChart(session: Session, imperial: Boolean, modifier: Modifier = Modifier) {
    val samples = session.samples
    if (samples.size < 3) return
    val speedColor = Ftms.colors.speed
    val inclineColor = Ftms.colors.incline
    val axis = MaterialTheme.colorScheme.outlineVariant
    val start = samples.first().time
    val totalSec = ((samples.last().time - start) / 1000.0).coerceAtLeast(1.0)
    val maxSpeed = ceil(samples.maxOf { Units.speedToDisplay(it.speedKmh, imperial) } + 0.5).coerceAtLeast(1.0)
    val maxIncline = (ceil((samples.maxOf { it.inclinePercent ?: 0.0 }) / 2) * 2 + 2).coerceAtLeast(4.0)
    val minutes = (totalSec / 60).roundToInt()
    val description = stringResource(R.string.chart_description)

    Column(modifier) {
        Row {
            Text(maxSpeed.roundToInt().toString(), style = Numerals.body, color = speedColor, modifier = Modifier.width(28.dp))
            Spacer(Modifier.weight(1f))
            Text(maxIncline.roundToInt().toString(), style = Numerals.body, color = inclineColor, textAlign = TextAlign.End, modifier = Modifier.width(28.dp))
        }
        Canvas(Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = description }) {
            fun x(t: Long) = ((t - start) / 1000.0 / totalSec * size.width).toFloat()
            fun ySpeed(kmh: Double) = (size.height - Units.speedToDisplay(kmh, imperial) / maxSpeed * size.height).toFloat()
            fun yIncline(p: Double) = (size.height - p.coerceAtLeast(0.0) / maxIncline * size.height).toFloat()
            val area = Path().apply {
                moveTo(0f, size.height)
                samples.forEach { lineTo(x(it.time), yIncline(it.inclinePercent ?: 0.0)) }
                lineTo(size.width, size.height)
                close()
            }
            drawPath(area, inclineColor.copy(alpha = 0.35f))
            val line = Path().apply {
                samples.forEachIndexed { i, s -> if (i == 0) moveTo(x(s.time), ySpeed(s.speedKmh)) else lineTo(x(s.time), ySpeed(s.speedKmh)) }
            }
            drawPath(line, speedColor, style = Stroke(2.2.dp.toPx(), join = StrokeJoin.Round))
            drawLine(axis, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(speedUnitLabel(imperial), style = MaterialTheme.typography.labelMedium, color = speedColor)
            Text(
                stringResource(R.string.chart_minutes, minutes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Text(stringResource(R.string.unit_percent), style = MaterialTheme.typography.labelMedium, color = inclineColor)
        }
    }
}

/** Per mile or per kilometer, following the setting; the last partial split shows its length. */
@Composable
fun SplitsTable(session: Session, imperial: Boolean, modifier: Modifier = Modifier) {
    val length = if (imperial) HistoryStats.MILE else 1000.0
    val splits = remember(session, imperial) { HistoryStats.splits(session.samples, length) }
    if (splits.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        splits.forEach { split ->
            Row {
                val partial = split.meters < length - 1
                Text(
                    stringResource(if (imperial) R.string.split_mile else R.string.split_km, split.number) +
                        if (partial) " (" + "%.2f".format(LocalConfiguration.current.locales[0], split.meters / length) + ")" else "",
                    modifier = Modifier.weight(1f),
                )
                Text(Units.formatDuration(split.seconds.roundToInt()), style = Numerals.body, modifier = Modifier.padding(end = 18.dp))
                val kmh = split.meters / split.seconds * 3.6
                Text(
                    "${Units.formatSpeed(kmh, imperial)} ${speedUnitLabel(imperial)}",
                    style = Numerals.body,
                    color = Ftms.colors.speed,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(84.dp),
                )
            }
        }
    }
}
