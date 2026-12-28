package com.example.ftmstreadmill.ui.common

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.FtmsColors
import com.example.ftmstreadmill.workout.model.PlannedSegment
import com.example.ftmstreadmill.workout.model.SegmentKind
import com.example.ftmstreadmill.workout.model.WorkoutPlan

/**
 * The workout drawn as a belt: one block per segment, as wide as its duration. Each block is an amber base whose
 * height is the incline with a blue block stacked on it whose height is the speed, so incline lifts the belt.
 *
 * With [progress] (0..1) the part already run is solid and the rest faded, with a marker at "now".
 * [actualSpeedsKmh] draws each segment's average speed as a line across its block, for history.
 * With an [entrance] the blocks grow in when the screen opens; without one they are simply there.
 */
@Composable
fun BeltProfile(
    plan: WorkoutPlan,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    actualSpeedsKmh: List<Double?> = emptyList(),
    description: String? = null,
    /** Draws every block in this one color, e.g. gray for a program run not reached yet. */
    tint: androidx.compose.ui.graphics.Color? = null,
    entrance: Entrance? = null,
) {
    val colors = Ftms.colors.let { if (tint != null) it.copy(speed = tint, incline = tint) else it }
    val marker = MaterialTheme.colorScheme.onSurface
    val total = plan.totalSec.coerceAtLeast(1)
    val maxSpeed = maxOf(plan.maxSpeedKmh, actualSpeedsKmh.filterNotNull().maxOrNull() ?: 0.0, MIN_SCALE_KMH)
    val maxIncline = maxOf(plan.maxInclinePercent, MIN_SCALE_INCLINE)
    val blocks = remember(plan) { plan.segments.map { Block(it.durationSec.toFloat(), it.speedKmh, it.inclinePercent) } }

    Canvas(modifier.semantics { if (description != null) contentDescription = description }) {
        val done = progress?.coerceIn(0f, 1f)?.let { size.width * it }
        drawBelt(blocks, total.toFloat(), maxSpeed, maxIncline, colors, x0 = 0f, scale = size.width / total, doneX = done, entrance = entrance)
        // A session can have more segments than its saved workout (an added warmup or cooldown); the lines would
        // land on the wrong blocks, so draw them only when the two line up.
        if (actualSpeedsKmh.size == plan.segments.size) actualSpeedsKmh.forEachIndexed { i, actual ->
            if (actual == null) return@forEachIndexed
            val start = plan.segments.take(i).sumOf { it.durationSec } * size.width / total
            val w = plan.segments[i].durationSec * size.width / total
            val incH = inclineHeight(plan.segments[i].inclinePercent, maxIncline)
            val y = size.height - incH - speedHeight(actual, maxSpeed)
            drawLine(marker, Offset(start, y), Offset(start + w - 2.dp.toPx(), y), strokeWidth = 2.5.dp.toPx())
        }
        if (done != null) drawPlayhead(done, marker)
    }
}

/** Paints the whole of [plan]'s belt over whatever area it's given, for a belt on its way from one place to another. */
@Composable
internal fun rememberBeltPaint(plan: WorkoutPlan, entrance: Entrance? = null): DrawScope.() -> Unit {
    val colors = Ftms.colors
    return remember(plan, colors, entrance) {
        val total = plan.totalSec.coerceAtLeast(1)
        val maxSpeed = maxOf(plan.maxSpeedKmh, MIN_SCALE_KMH)
        val maxIncline = maxOf(plan.maxInclinePercent, MIN_SCALE_INCLINE)
        val blocks = plan.segments.map { Block(it.durationSec.toFloat(), it.speedKmh, it.inclinePercent) }
        return@remember { drawBelt(blocks, total.toFloat(), maxSpeed, maxIncline, colors, x0 = 0f, scale = size.width / total, doneX = null, entrance = entrance) }
    }
}

/** A gray belt for empty screens: the shape a workout will have, before there is one. Decorative, so not read aloud. */
@Composable
fun EmptyBelt(modifier: Modifier = Modifier) {
    BeltProfile(EmptyBeltPlan, modifier.size(width = 240.dp, height = 72.dp), tint = MaterialTheme.colorScheme.outlineVariant)
}

private val EmptyBeltPlan = WorkoutPlan(
    listOf(
        emptyBlock(240, 4.0, 0.0),
        emptyBlock(120, 6.0, 3.0),
        emptyBlock(120, 8.0, 6.0),
        emptyBlock(150, 10.0, 10.0),
        emptyBlock(120, 8.0, 6.0),
        emptyBlock(120, 6.0, 3.0),
        emptyBlock(240, 4.0, 0.0),
    ),
)

private fun emptyBlock(seconds: Int, speedKmh: Double, inclinePercent: Double) =
    PlannedSegment(SegmentKind.INTERVAL, name = null, seconds, speedKmh, inclinePercent)

/** One segment of the belt: its length in seconds, speed and incline. */
internal data class Block(val seconds: Float, val speedKmh: Double, val inclinePercent: Double)

/**
 * Draws [blocks] from [x0], [scale] pixels per second. Everything left of [doneX] is solid and the rest faded;
 * with a null [doneX] it is all solid. Each block is as tall as [entrance] has it at that moment.
 */
internal fun DrawScope.drawBelt(
    blocks: List<Block>,
    totalSeconds: Float,
    maxSpeed: Double,
    maxIncline: Double,
    colors: FtmsColors,
    x0: Float,
    scale: Float,
    doneX: Float?,
    entrance: Entrance? = null,
) {
    var x = x0
    blocks.forEachIndexed { i, b ->
        val width = b.seconds * scale
        val grown = entrance?.block(i, blocks.size) ?: 1f
        drawBlock(x, width, inclineHeight(b.inclinePercent, maxIncline) * grown, speedHeight(b.speedKmh, maxSpeed) * grown, colors, doneX, grown)
        x += width
    }
}

/** One block from [x], [width] wide with the gap after it: the incline base with the speed block on top. */
internal fun DrawScope.drawBlock(
    x: Float,
    width: Float,
    inclineHeight: Float,
    speedHeight: Float,
    colors: FtmsColors,
    doneX: Float? = null,
    grown: Float = 1f,
) {
    val gap = 1.5.dp.toPx()
    val radius = CornerRadius(2.dp.toPx())
    val w = (width - gap).coerceAtLeast(1f)
    if (x + w < 0f || x > size.width) return
    val lift = if (inclineHeight > 0f) gap * grown else 0f
    fun draw(alpha: Float, width: Float) {
        if (inclineHeight > 0f) drawRoundRect(colors.incline.copy(alpha = alpha), Offset(x, size.height - inclineHeight), Size(width, inclineHeight), radius)
        drawRoundRect(colors.speed.copy(alpha = alpha), Offset(x, size.height - inclineHeight - lift - speedHeight), Size(width, speedHeight), radius)
    }
    if (doneX == null) {
        draw(1f, w)
    } else {
        draw(FADED, w)
        val doneW = (doneX - x).coerceIn(0f, w)
        if (doneW > 0f) draw(1f, doneW)
    }
}

internal fun DrawScope.inclineHeight(incline: Double, maxIncline: Double): Float =
    (size.height * INCLINE_SHARE * (incline / maxIncline).toFloat().coerceIn(0f, 1f))

internal fun DrawScope.speedHeight(speed: Double, maxSpeed: Double): Float =
    size.height * (1 - INCLINE_SHARE) * (MIN_BAR + (1 - MIN_BAR) * (speed / maxSpeed).toFloat().coerceIn(0f, 1f)) - 2.dp.toPx()

internal fun DrawScope.drawPlayhead(x: Float, color: androidx.compose.ui.graphics.Color) {
    drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
    val tri = Path().apply {
        moveTo(x - 6.dp.toPx(), 0f)
        lineTo(x + 6.dp.toPx(), 0f)
        lineTo(x, 7.dp.toPx())
        close()
    }
    drawPath(tri, color)
}

/** A circular countdown ring for the current interval. [drawn] is how much of the arc to show, for a ring that sweeps in. */
@Composable
fun ProgressRing(progress: Float, modifier: Modifier = Modifier, strokeWidth: Float = 10f, drawn: () -> Float = { 1f }) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val fill = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val stroke = strokeWidth.dp.toPx()
        val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
        val topLeft = Offset((size.width - arcSize.width) / 2, (size.height - arcSize.height) / 2)
        drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
        // Remaining time shrinks clockwise from the top.
        drawArc(
            fill, -90f, 360f * (1f - progress.coerceIn(0f, 1f)) * drawn(), false, topLeft, arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

/** Share of the height kept for the incline base. */
private const val INCLINE_SHARE = 0.3f
private const val MIN_BAR = 0.18f
private const val FADED = 0.32f

/** Scales start here so an easy walk doesn't fill the whole strip. */
internal const val MIN_SCALE_KMH = 8.0
internal const val MIN_SCALE_INCLINE = 12.0

/**
 * The run screen's belt: the profile scrolls left under a fixed playhead at 30% of the width, like the belt moving
 * under your feet. What's behind the playhead is solid, what's ahead is faded, and faint tread lines move at a pace
 * that follows [beltKmh]. The tread stops when [paused] or when the system's animations are off.
 */
@androidx.compose.runtime.Composable
fun ScrollingBelt(
    plan: WorkoutPlan,
    positionSec: Float,
    beltKmh: Double,
    paused: Boolean,
    modifier: Modifier = Modifier,
    visibleSeconds: Float = 720f,
    description: String? = null,
) {
    val colors = Ftms.colors
    val marker = MaterialTheme.colorScheme.onSurface
    val tread = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
    val background = MaterialTheme.colorScheme.surfaceContainer
    val context = androidx.compose.ui.platform.LocalContext.current
    val animationsOn = androidx.compose.runtime.remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val moving = animationsOn && !paused && beltKmh > 0.0
    // One tread spacing per cycle; faster belt, shorter cycle.
    val cycleMs = (2_600 / beltKmh.coerceAtLeast(0.5)).toInt().coerceIn(250, 4_000)
    val treadOffset = if (moving) {
        val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "tread")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(cycleMs, easing = androidx.compose.animation.core.LinearEasing),
            ),
            label = "treadOffset",
        ).value
    } else {
        0f
    }
    val blocks = plan.segments.map { Block(it.durationSec.toFloat(), it.speedKmh, it.inclinePercent) }
    val maxSpeed = maxOf(plan.maxSpeedKmh, MIN_SCALE_KMH)
    val maxIncline = maxOf(plan.maxInclinePercent, MIN_SCALE_INCLINE)

    Canvas(modifier.semantics { if (description != null) contentDescription = description }) {
        drawRect(background)
        val spacing = 26.dp.toPx()
        var tx = -treadOffset * spacing
        while (tx < size.width) {
            drawRect(tread, Offset(tx + spacing - 4.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
            tx += spacing
        }
        val scale = size.width / visibleSeconds
        val playhead = size.width * 0.3f
        val x0 = playhead - positionSec * scale
        drawBelt(blocks, plan.totalSec.toFloat(), maxSpeed, maxIncline, colors, x0 = x0, scale = scale, doneX = playhead)
        drawPlayhead(playhead, marker)
    }
}
