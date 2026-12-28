package com.example.ftmstreadmill.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * The Deck segmented control: a recessed track with the chosen option as a solid chalk pill, no borders or
 * checkmarks. The track is one shade darker than both the page and the tiles, the same everywhere, so its rim
 * shows on the page, on tiles and in sheets alike. The pill slides to a new option in 160 ms, like a physical switch; with system
 * animations off it moves instantly.
 *
 * Options share the width equally unless a label needs more, in which case that option grows and the others
 * share what's left.
 */
@Composable
fun <T> SegmentedToggle(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val track = if (dark) colors.surfaceContainerLowest else colors.surfaceDim
    val pill = colors.onSurface
    val index = options.indexOfFirst { it.first == selected }

    // Where each option was placed, written during layout and read when drawing the pill.
    val slots = remember { mutableStateOf(emptyList<Pair<Int, Int>>()) }
    val motion = remember { SlideState(index) }
    LaunchedEffect(index) {
        if (index != motion.to) {
            motion.from = motion.to
            motion.to = index
            motion.progress.snapTo(0f)
            motion.progress.animateTo(1f, Motion)
        }
    }

    Layout(
        content = {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                val content by animateColorAsState(
                    if (isSelected) colors.surface else colors.onSurfaceVariant,
                    ColorMotion,
                    label = "segmentLabel",
                )
                Box(
                    Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(PillRadius))
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = {
                                if (!isSelected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(value)
                            },
                        )
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        modifier = modifier
            .clip(TrackShape)
            .background(track)
            .padding(4.dp)
            .drawBehind {
                val placed = slots.value
                val to = placed.getOrNull(motion.to) ?: return@drawBehind
                val from = placed.getOrNull(motion.from) ?: to
                val p = motion.progress.value
                drawRoundRect(
                    color = pill,
                    topLeft = Offset(lerp(from.first.toFloat(), to.first.toFloat(), p), 0f),
                    size = Size(lerp(from.second.toFloat(), to.second.toFloat(), p), size.height),
                    cornerRadius = CornerRadius(PillRadius.toPx()),
                )
            }
            .selectableGroup(),
    ) { measurables, constraints ->
        val gap = Gap.roundToPx()
        val needs = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val total = if (constraints.hasBoundedWidth) constraints.maxWidth else needs.sum() + gap * (needs.size - 1)
        val widths = shareWidth(total - gap * (needs.size - 1), needs)
        val placeables = measurables.mapIndexed { i, m ->
            m.measure(Constraints(minWidth = widths[i], maxWidth = widths[i], maxHeight = constraints.maxHeight))
        }
        val height = (placeables.maxOfOrNull { it.height } ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(total, height) {
            var x = 0
            val placed = ArrayList<Pair<Int, Int>>(placeables.size)
            placeables.forEach {
                it.place(x, (height - it.height) / 2)
                placed += x to it.width
                x += it.width + gap
            }
            if (placed != slots.value) slots.value = placed
        }
    }
}

/**
 * Splits [available] among options that ideally need [needs]: equal shares, except an option whose label
 * doesn't fit its share gets what it needs and the rest split the remainder. If even that can't fit, every
 * option shrinks in proportion and long labels end in an ellipsis.
 */
internal fun shareWidth(available: Int, needs: List<Int>): List<Int> {
    if (needs.isEmpty()) return emptyList()
    val widths = split(available, needs).toMutableList()
    widths[widths.lastIndex] += available - widths.sum() // rounding leftovers go to the last option
    return widths
}

private fun split(available: Int, needs: List<Int>): List<Int> {
    if (needs.sum() > available) {
        val sum = needs.sum().coerceAtLeast(1)
        return needs.map { it * available / sum }
    }
    val fixed = BooleanArray(needs.size)
    while (true) {
        val free = needs.indices.filter { !fixed[it] }
        val share = (available - needs.indices.filter { fixed[it] }.sumOf { needs[it] }) / free.size
        val grow = free.filter { needs[it] > share }
        if (grow.isEmpty()) return needs.indices.map { if (fixed[it]) needs[it] else share }
        grow.forEach { fixed[it] = true }
    }
}

private class SlideState(index: Int) {
    var from = index
    var to = index
    val progress = Animatable(1f)
}

private val TrackShape = RoundedCornerShape(12.dp)
private val PillRadius = 8.dp // The track's 12 dp minus its 4 dp padding.
private val Gap = 2.dp
private val SwitchEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val Motion = tween<Float>(durationMillis = 160, easing = SwitchEasing)
private val ColorMotion = tween<Color>(durationMillis = 160, easing = SwitchEasing)
