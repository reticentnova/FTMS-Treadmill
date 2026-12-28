package com.example.ftmstreadmill.ui.common

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText

/**
 * A number rolling to its new value like a counter. The new text is in place at once, for layout and for TalkBack;
 * only where it's drawn moves, with the old text drawn next to it on its way out.
 */
@Stable
internal class Roll {
    /** How far the text still has to go, in lines: positive from below, negative from above. */
    var offset by mutableFloatStateOf(0f)
        private set
    private var direction = 0f
    private var rolls = 0
    private var old: TextLayoutResult? = null
    private var current: TextLayoutResult? = null

    fun onTextLayout(result: TextLayoutResult) {
        current = result
    }

    /**
     * Starts a roll to a new text, before it's laid out. One that's still rolling goes on from about where it is, but
     * the text on its way out must be at least half in view, or fast changes would leave an empty space.
     */
    fun start(up: Boolean) {
        direction = if (up) 1f else -1f
        offset = direction + offset.coerceIn(-0.5f, 0.5f)
        old = current
        rolls++
    }

    /** Puts the text in place at once, whatever is still playing. */
    fun stop() {
        offset = 0f
        rolls++
    }

    suspend fun play() {
        val roll = rolls
        animate(offset, 0f, animationSpec = tween(ROLL_MS, easing = Settle)) { value, _ -> if (roll == rolls) offset = value }
    }

    fun Modifier.rolling(oldColor: Color): Modifier = drawWithContent {
        if (offset == 0f) return@drawWithContent drawContent()
        // Room at the sides, for an old text wider than the new one.
        clipRect(left = -size.width, right = size.width * 2) {
            translate(top = offset * size.height) { this@drawWithContent.drawContent() }
            old?.let { drawText(it, oldColor, Offset((size.width - it.size.width) / 2, (offset - direction) * size.height)) }
        }
    }
}

/** Rolls up when [amount] goes up and down when it goes down. */
@Composable
internal fun rememberRoll(amount: Double): Roll {
    val roll = remember { Roll() }
    val animationsOn = rememberAnimationsOn()
    val last = remember { doubleArrayOf(amount) }
    SideEffect {
        if (amount != last[0] && animationsOn) roll.start(up = amount > last[0])
        last[0] = amount
    }
    LaunchedEffect(amount) { if (roll.offset != 0f) roll.play() }
    return roll
}

private const val ROLL_MS = 160
