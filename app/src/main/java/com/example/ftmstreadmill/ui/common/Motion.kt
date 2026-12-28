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

/** One movement: a screen opening, or a bar growing. */
internal const val MOVE_MS = 240
internal val Settle = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** How much later the right end of a belt starts to grow than its left end. */
private const val SPREAD_MS = 120
private const val ENTRANCE_MS = MOVE_MS + SPREAD_MS

/** The system fades its splash screen away over the first screen for about this long; growing under it would go unseen. */
internal const val SPLASH_MS = 160

/** False in a screen that was underneath and comes back into view. It must look as it was left, so nothing plays. */
internal val LocalScreenOpening = staticCompositionLocalOf { true }

/**
 * A screen's belts growing up from their baseline, left to right, once when the screen opens. All belts on the screen
 * share one, so they finish at the same moment, and a belt that scrolls into view later is already grown.
 */
@Stable
class Entrance internal constructor(grown: Boolean) {
    private val clock = Animatable(if (grown) 1f else 0f)

    internal var played = grown
        private set

    /** How grown something is, 0 to 1, at [x] from the left (0) to the right (1) of its belt. Read it only while drawing. */
    fun at(x: Float): Float = growth(clock.value, x)

    internal suspend fun play(delayMs: Int) {
        if (played) return
        // Counts as played from the start: a screen left halfway is grown when it comes back.
        played = true
        clock.animateTo(1f, tween(ENTRANCE_MS, delayMs, LinearEasing))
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

/** [clock] runs evenly from 0 to 1 over the entrance; every point along the belt has the same quick start and soft stop. */
internal fun growth(clock: Float, x: Float): Float =
    Settle.transform(((clock * ENTRANCE_MS - x * SPREAD_MS) / MOVE_MS).coerceIn(0f, 1f))
