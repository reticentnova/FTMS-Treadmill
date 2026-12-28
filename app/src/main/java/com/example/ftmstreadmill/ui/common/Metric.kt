package com.example.ftmstreadmill.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.example.ftmstreadmill.ui.theme.Numerals

/**
 * A number with its label underneath ("0.42" over "Distance, mi"). Numbers use the tabular numeral styles so they
 * don't jitter; [color] tints the number only (speed blue, incline amber). Read by TalkBack as one phrase.
 */
@Composable
fun MetricValue(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = Numerals.title,
    alignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    val caption = if (unit.isEmpty()) label else "$label, $unit"
    Column(
        modifier.clearAndSetSemantics { contentDescription = listOf(label, value, unit).filter { it.isNotEmpty() }.joinToString(" ") },
        horizontalAlignment = alignment,
    ) {
        Text(
            value,
            style = style,
            color = if (color == Color.Unspecified) LocalContentColor.current else color,
            textAlign = if (alignment == Alignment.Start) TextAlign.Start else TextAlign.Center,
            maxLines = 1,
        )
        Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/**
 * A large readout: label in its meaning color, the number at display size, the unit underneath. Used for speed and
 * incline on the Treadmill tab and in glanceable mode. [numberModifier] and [onNumberLayout] let the Treadmill tab roll
 * its first number in.
 */
@Composable
fun Readout(
    label: String?,
    value: String,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = Numerals.display,
    numberModifier: Modifier = Modifier,
    onNumberLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    Column(
        modifier.clearAndSetSemantics { contentDescription = listOfNotNull(label, value, unit).joinToString(" ") },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (label != null) Text(label, style = MaterialTheme.typography.titleSmall, color = color)
        Text(value, style = style, color = color, maxLines = 1, modifier = numberModifier, onTextLayout = onNumberLayout)
        Text(unit, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
