package com.example.ftmstreadmill.ui.programs

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import com.example.ftmstreadmill.ui.common.moved

/**
 * The cell of run [itemId] on the wall while its run turns done or not done. [color] is how much of the belt is in
 * color and [check] how much of the check is drawn, 0 to 1. Both are read only while drawing.
 */
@Stable
class CellChange(val itemId: Long, val color: () -> Float, val check: () -> Float)

/**
 * A run the user just marked done or not done on the Programs screen. Done: its gray belt turns to color from left to
 * right and the check draws in. Not done: both fade. The next run's belt is [inColor] already, so it only gets its check.
 */
@Stable
internal class RunMark(val itemId: Long, val done: Boolean, private val inColor: Boolean) {
    private val clock = Animatable(0f)

    val change = CellChange(itemId, color = { colorAt(clock.value) }, check = { checkAt(clock.value) })

    suspend fun play() {
        val total = if (done) CHECK_DELAY_MS + CHECK_MS else FADE_MS
        clock.animateTo(total.toFloat(), tween(total, easing = LinearEasing))
    }

    internal fun colorAt(ms: Float): Float = when {
        !done -> 1f - moved(ms, 0f, FADE_MS)
        inColor -> 1f
        else -> moved(ms, 0f, COLOR_MS)
    }

    internal fun checkAt(ms: Float): Float = when {
        !done -> 1f - moved(ms, 0f, FADE_MS)
        else -> moved(ms, if (inColor) 0f else CHECK_DELAY_MS.toFloat(), CHECK_MS)
    }

    private companion object {
        const val COLOR_MS = 320
        const val CHECK_DELAY_MS = 200
        const val CHECK_MS = 160
        const val FADE_MS = 120
    }
}
