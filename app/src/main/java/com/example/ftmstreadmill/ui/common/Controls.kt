package com.example.ftmstreadmill.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.Numerals

/** Which meaning color a control carries. */
enum class Measure { SPEED, INCLINE, NEUTRAL }

@Composable
private fun Measure.colors(): Triple<Color, Color, Color> = when (this) {
    // (accent, on-accent, soft background)
    Measure.SPEED -> Triple(Ftms.colors.speed, Ftms.colors.onSpeed, Ftms.colors.speedSoft)
    Measure.INCLINE -> Triple(Ftms.colors.incline, Ftms.colors.onIncline, Ftms.colors.inclineSoft)
    Measure.NEUTRAL -> Triple(
        MaterialTheme.colorScheme.onSurface,
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.surfaceContainerHighest,
    )
}

/** A round − or + button tinted for [measure], with a light tick on each press. */
@Composable
fun StepButton(
    increase: Boolean,
    measure: Measure,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 56.dp,
) {
    val (accent, _, soft) = measure.colors()
    val haptics = LocalHapticFeedback.current
    val action = stringResource(if (increase) R.string.increase else R.string.decrease)
    FilledIconButton(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = soft, contentColor = accent),
        modifier = modifier.size(size).semantics { contentDescription = "$action $label" },
    ) { Icon(if (increase) Icons.Filled.Add else Icons.Filled.Remove, contentDescription = null) }
}

/** − value + in a row, the value in tabular numerals with its unit. */
@Composable
fun TargetStepper(
    measure: Measure,
    label: String,
    value: String,
    unit: String,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    buttonSize: Dp = 56.dp,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton(false, measure, label, { onStep(-1) }, enabled = enabled, size = buttonSize)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
            Text(value, style = Numerals.title)
            if (unit.isNotEmpty()) {
                Text(
                    unit,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
        }
        StepButton(true, measure, label, { onStep(1) }, enabled = enabled, size = buttonSize)
    }
}

/**
 * One-tap values. The chip matching [current] is filled. [values] are in display units; [describe] gives each
 * chip's spoken label.
 */
@Composable
fun ShortcutChips(
    measure: Measure,
    values: List<Double>,
    current: Double?,
    onPick: (Double) -> Unit,
    describe: @Composable (String) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    columns: Int = values.size,
) {
    val (accent, onAccent, _) = measure.colors()
    val haptics = LocalHapticFeedback.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { v ->
                    val text = WorkoutFormat.incline(v)
                    val selected = current != null && kotlin.math.abs(current - v) < 0.05
                    val spoken = describe(text)
                    val shape = MaterialTheme.shapes.small
                    val chipModifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .semantics {
                            contentDescription = spoken
                            this.selected = selected
                        }
                    val onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                        onPick(v)
                    }
                    if (selected) {
                        Button(
                            onClick = onClick,
                            enabled = enabled,
                            shape = shape,
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent),
                            contentPadding = ButtonDefaults.TextButtonContentPadding,
                            modifier = chipModifier,
                        ) { Text(text, style = Numerals.body, textAlign = TextAlign.Center) }
                    } else {
                        OutlinedButton(
                            onClick = onClick,
                            enabled = enabled,
                            shape = shape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                            contentPadding = ButtonDefaults.TextButtonContentPadding,
                            modifier = chipModifier,
                        ) { Text(text, style = Numerals.body, textAlign = TextAlign.Center) }
                    }
                }
                // Keep a short last row aligned to the grid.
                repeat(columns - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * The largest control on the Treadmill tab, in safety red. While the belt isn't moving it is disabled and drawn
 * outlined in gray, with the reason underneath, so it's obvious at a glance whether it will do anything.
 */
@Composable
fun StopBeltButton(beltMoving: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val content: @Composable RowScope.() -> Unit = {
        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(28.dp))
        Column(Modifier.padding(start = 10.dp)) {
            Text(stringResource(R.string.action_stop), style = MaterialTheme.typography.headlineSmall)
            if (!beltMoving) Text(stringResource(R.string.belt_not_moving), style = MaterialTheme.typography.bodySmall)
        }
    }
    val big = modifier.fillMaxWidth().heightIn(min = 72.dp)
    if (beltMoving) {
        val haptics = LocalHapticFeedback.current
        Button(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            },
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = Ftms.colors.stop, contentColor = Ftms.colors.onStop),
            modifier = big,
            content = content,
        )
    } else {
        OutlinedButton(
            onClick = {},
            enabled = false,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = big,
            content = content,
        )
    }
}

/** Spacer helper so callers can keep imports short. */
@Composable
fun HSpace(width: Dp) = androidx.compose.foundation.layout.Spacer(Modifier.width(width))
