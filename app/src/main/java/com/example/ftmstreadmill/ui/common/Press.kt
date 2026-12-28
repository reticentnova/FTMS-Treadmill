package com.example.ftmstreadmill.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * For every card that opens something: it sinks slightly under the finger. Give the card the same [interactions]; its
 * click waits out the start of a scroll before it counts as a press, so scrolling moves nothing. Only the drawing gets
 * smaller, so a press near the edge still counts and TalkBack sees the same bounds. [drawnSize] follows how large it's drawn.
 */
@Composable
internal fun Modifier.sinkWhenPressed(
    interactions: InteractionSource,
    drawnSize: Animatable<Float, AnimationVector1D>? = null,
): Modifier {
    if (!rememberAnimationsOn()) return this
    val size = drawnSize ?: remember { Animatable(1f) }
    LaunchedEffect(interactions) {
        var last: Job? = null
        interactions.interactions.collect { interaction ->
            val before = last
            when (interaction) {
                is PressInteraction.Press -> last = launch {
                    before?.cancel()
                    size.animateTo(SUNK, tween(SINK_MS, easing = Settle))
                }
                // A quick tap still goes all the way down first.
                is PressInteraction.Release -> last = launch {
                    before?.join()
                    size.animateTo(1f, tween(SINK_MS, easing = Settle))
                }
                is PressInteraction.Cancel -> last = launch {
                    before?.cancel()
                    size.animateTo(1f, tween(SINK_MS, easing = Settle))
                }
            }
        }
    }
    return drawWithContent {
        if (size.value == 1f) drawContent() else scale(size.value) { this@drawWithContent.drawContent() }
    }
}

private const val SUNK = 0.97f
private const val SINK_MS = 100
