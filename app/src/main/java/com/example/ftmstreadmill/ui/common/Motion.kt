package com.example.ftmstreadmill.ui.common

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/** One movement, such as a screen opening. */
internal const val MOVE_MS = 240
internal val Settle = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** A belt takes this long to grow in, however many blocks it has; each block takes [BLOCK_MS] of it. */
private const val BELT_MS = 520
private const val BLOCK_MS = 322

/** Everything that grows in as a screen opens is done by now. */
private const val ENTRANCE_MS = 540

/** The system fades its splash screen away over the first screen for about this long; growing under it would go unseen. */
internal const val SPLASH_MS = 160

/** False in a screen that was underneath and comes back into view. It must look as it was left, so nothing plays. */
internal val LocalScreenOpening = staticCompositionLocalOf { true }

/**
 * A screen's belts and charts growing in once when the screen opens. Everything on the screen shares one, so it starts
 * together and reads as one movement, and what scrolls into view later is already grown.
 */
@Stable
class Entrance internal constructor(grown: Boolean) {
    /** Milliseconds since the start. */
    private val clock = Animatable(if (grown) ENTRANCE_MS.toFloat() else 0f)

    internal var played = grown
        private set

    /** How far along something is, 0 to 1, if it waits [delayMs] and then moves for [durationMs]. Read it only while drawing. */
    fun at(delayMs: Float, durationMs: Int): Float = moved(clock.value, delayMs, durationMs)

    /** Like [at], for number [index] of [count] that move in turn for [eachMs], the last one ending at [totalMs]. */
    fun inTurn(index: Int, count: Int, eachMs: Int, totalMs: Int): Float = at(delayInTurn(index, count, eachMs, totalMs), eachMs)

    /** How grown block [index] of a belt with [count] blocks is, 0 to 1. */
    fun block(index: Int, count: Int): Float = inTurn(index, count, BLOCK_MS, BELT_MS)

    internal suspend fun play(delayMs: Int) {
        if (played) return
        // Counts as played from the start: a screen left halfway is grown when it comes back.
        played = true
        clock.animateTo(ENTRANCE_MS.toFloat(), tween(ENTRANCE_MS, delayMs, LinearEasing))
    }
}

/** Call it for the whole screen, not in a list item or card. It plays when the content is [ready] to be shown. */
@Composable
fun rememberEntrance(ready: Boolean, delayMs: Int = 0): Entrance {
    val still = !LocalScreenOpening.current || !rememberAnimationsOn()
    val entrance = rememberSaveable(saver = Saver(save = { it.played }, restore = { played: Boolean -> Entrance(grown = played || still) })) {
        Entrance(grown = still)
    }
    LaunchedEffect(entrance, ready) { if (ready) entrance.play(delayMs) }
    return entrance
}

/** False when the system's animations are turned off. */
@Composable
internal fun rememberAnimationsOn(): Boolean {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
}

/** How far along something is, 0 to 1, [clock] milliseconds in, if it waits [delayMs] and then moves for [durationMs]. */
internal fun moved(clock: Float, delayMs: Float, durationMs: Int): Float =
    Settle.transform(((clock - delayMs) / durationMs).coerceIn(0f, 1f))

/** When number [index] of [count] starts, if each takes [eachMs] and the last one ends at [totalMs]. */
internal fun delayInTurn(index: Int, count: Int, eachMs: Int, totalMs: Int): Float =
    if (count > 1) (totalMs - eachMs) * index / (count - 1f) else 0f
