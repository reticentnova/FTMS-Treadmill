package com.example.ftmstreadmill.ui.history

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.ftmstreadmill.ui.common.Entrance
import com.example.ftmstreadmill.ui.common.MOVE_MS
import com.example.ftmstreadmill.ui.common.Settle
import com.example.ftmstreadmill.ui.common.rememberAnimationsOn

/**
 * One bar per period, the last one solid. [heights] are shares of the chart's height, oldest first. When [view] (what
 * the bars show) changes, they move to their new heights and widths; when only the data changes, they're just redrawn.
 */
@Composable
internal fun TrendBars(heights: List<Float>, view: Any, entrance: Entrance, modifier: Modifier = Modifier) {
    // Quieter than the current period, but still about 3:1 against the card.
    val bar = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val current = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val animationsOn = rememberAnimationsOn()
    val newestFirst = heights.asReversed()
    val shown = remember { mutableStateOf(BarMove(view, newestFirst)) }
    LaunchedEffect(view, heights) {
        val old = shown.value
        val new = if (view == old.view || !animationsOn) BarMove(view, newestFirst) else old.turnTo(view, newestFirst, old.progress.value)
        shown.value = new
        if (new.progress.value < 1f) new.progress.animateTo(1f, tween(MOVE_MS, easing = Settle))
    }
    Canvas(modifier.clipToBounds()) {
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height))
        val move = shown.value
        val p = move.progress.value
        val slot = size.width / move.count(p).coerceAtLeast(1f)
        for (i in 0 until move.bars) {
            val x = size.width - (i + 1) * slot
            if (x + slot <= 0f) break
            val h = move.height(i, p) * size.height * entrance.at((move.bars - 1 - i) * RISE_STEP_MS, RISE_MS)
            drawRoundRect(if (i == 0) current else bar, Offset(x + slot * 0.18f, size.height - h), Size(slot * 0.64f, h), CornerRadius(3.dp.toPx()))
        }
    }
}

/** When the screen opens, each bar takes this long to rise, a little after the one before it. */
private const val RISE_MS = 220
private const val RISE_STEP_MS = 12f

/**
 * Bars on their way from one view to another, newest first. The newest bar stays at the right edge; if the number of
 * bars changes, they get wider or narrower and the oldest ones leave or enter on the left.
 */
internal class BarMove private constructor(val view: Any, private val from: List<Float>, private val fromCount: Float, private val to: List<Float>, start: Float) {
    constructor(view: Any, heights: List<Float>) : this(view, heights, heights.size.toFloat(), heights, start = 1f)

    val progress = Animatable(start)
    val bars = maxOf(from.size, to.size)

    fun count(p: Float): Float = lerp(fromCount, to.size.toFloat(), p)

    fun height(i: Int, p: Float): Float = lerp(from.getOrElse(i) { to[i] }, to.getOrElse(i) { from[i] }, p)

    /** A new move that starts from what's on screen at [p], so changing views twice quickly doesn't jump. */
    fun turnTo(view: Any, heights: List<Float>, p: Float) = BarMove(view, List(bars) { height(it, p) }, count(p), heights, start = 0f)
}
