package com.example.ftmstreadmill.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.util.lerp
import com.example.ftmstreadmill.ui.common.Block
import com.example.ftmstreadmill.ui.common.MIN_SCALE_INCLINE
import com.example.ftmstreadmill.ui.common.MIN_SCALE_KMH
import com.example.ftmstreadmill.ui.common.Settle
import com.example.ftmstreadmill.ui.common.drawBlock
import com.example.ftmstreadmill.ui.common.inclineHeight
import com.example.ftmstreadmill.ui.common.rememberAnimationsOn
import com.example.ftmstreadmill.ui.common.speedHeight
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.workout.model.WorkoutPlan

/**
 * The workout as a belt, like BeltProfile, for a workout being edited: when an interval changes, its block glides to
 * the new size and the others make room. When intervals are added or removed, the new belt is just drawn.
 */
@Composable
internal fun GlidingBelt(plan: WorkoutPlan, description: String, modifier: Modifier = Modifier) {
    val colors = Ftms.colors
    val animationsOn = rememberAnimationsOn()
    val shape = remember(plan) { BeltShape(plan) }
    val shown = remember { mutableStateOf(BeltGlide(shape)) }
    LaunchedEffect(shape) {
        val old = shown.value
        if (shape == old.to) return@LaunchedEffect
        val new = if (animationsOn) old.turnTo(shape, old.progress.value) else BeltGlide(shape)
        shown.value = new
        if (new.progress.value < 1f) new.progress.animateTo(1f, tween(GLIDE_MS, easing = Settle))
    }
    Canvas(modifier.semantics { contentDescription = description }) {
        val glide = shown.value
        val p = glide.progress.value
        val scale = size.width / glide.totalSeconds(p)
        val maxSpeed = glide.maxSpeed(p)
        val maxIncline = glide.maxIncline(p)
        var x = 0f
        for (i in 0 until glide.blocks) {
            val width = glide.seconds(i, p) * scale
            drawBlock(x, width, inclineHeight(glide.incline(i, p), maxIncline), speedHeight(glide.speed(i, p), maxSpeed), colors)
            x += width
        }
    }
}

private const val GLIDE_MS = 200

/** What a belt looks like: its blocks and the speed and incline that reach the top. */
internal data class BeltShape(val blocks: List<Block>, val maxSpeed: Double, val maxIncline: Double) {
    constructor(plan: WorkoutPlan) : this(
        plan.segments.map { Block(it.durationSec.toFloat(), it.speedKmh, it.inclinePercent) },
        maxOf(plan.maxSpeedKmh, MIN_SCALE_KMH),
        maxOf(plan.maxInclinePercent, MIN_SCALE_INCLINE),
    )

    val totalSeconds = blocks.fold(0f) { sum, block -> sum + block.seconds }.coerceAtLeast(1f)
}

/** A belt on its way from one shape to another with the same number of blocks. */
internal class BeltGlide private constructor(private val from: BeltShape, val to: BeltShape, start: Float) {
    constructor(shape: BeltShape) : this(shape, shape, start = 1f)

    val progress = Animatable(start)
    val blocks get() = to.blocks.size

    fun totalSeconds(p: Float) = lerp(from.totalSeconds, to.totalSeconds, p)
    fun maxSpeed(p: Float) = lerp(from.maxSpeed, to.maxSpeed, p)
    fun maxIncline(p: Float) = lerp(from.maxIncline, to.maxIncline, p)
    fun seconds(i: Int, p: Float) = lerp(from.blocks[i].seconds, to.blocks[i].seconds, p)
    fun speed(i: Int, p: Float) = lerp(from.blocks[i].speedKmh, to.blocks[i].speedKmh, p)
    fun incline(i: Int, p: Float) = lerp(from.blocks[i].inclinePercent, to.blocks[i].inclinePercent, p)

    /** A glide to [shape] from what's on screen at [p], so holding a button moves on without jumping. */
    fun turnTo(shape: BeltShape, p: Float): BeltGlide {
        if (shape.blocks.size != blocks) return BeltGlide(shape)
        val now = BeltShape(List(blocks) { Block(seconds(it, p), speed(it, p), incline(it, p)) }, maxSpeed(p), maxIncline(p))
        return BeltGlide(now, shape, start = 0f)
    }

    private fun lerp(from: Double, to: Double, p: Float) = from + (to - from) * p
}
