package com.example.ftmstreadmill.ui.nav

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.example.ftmstreadmill.ui.common.LocalScreenOpening
import com.example.ftmstreadmill.ui.common.MOVE_MS
import com.example.ftmstreadmill.ui.common.Settle

/** NavDisplay's own transition does nothing; [cardMotion] draws all the movement. */
internal val NoNavTransition = EnterTransition.None togetherWith ExitTransition.None

/** A back swipe from end to end. Letting go plays only what's left of it. */
private const val SWIPE_MS = 280

private const val CARD_SCALE = 0.9f
private const val DIM = 0.5f

/** The card fades over the last part of its way out, and never under the finger, so held screens don't mix. */
private const val FADE_FROM = 0.5f

/**
 * One movement for every screen change. The upper screen is a card: it grows into place when it opens and shrinks away
 * on Back, over the dimmed screen below. A tap, a back swipe and a swipe that interrupts an opening all look the same.
 *
 * NavDisplay's transition specs can't promise that: when a swipe interrupts an opening, the opening screen gets the
 * animation meant for the screen below. So [Navigator.card] says which screen is the card, and one value moves it.
 */
internal fun cardMotion(navigator: Navigator, routeOf: (contentKey: Any) -> NavKey?) = NavEntryDecorator<NavKey> { entry ->
    val route = routeOf(entry.contentKey)
    val transition = LocalNavAnimatedContentScope.current.transition
    val settled = transition.currentState == transition.targetState
    SideEffect { if (settled && route != null) navigator.settled(route) }

    // A screen keeps its part until it has come to rest, even if another one starts to move.
    var isCard by remember { mutableStateOf(false) }
    if (route == navigator.card) isCard = true else if (settled) isCard = false

    // Decided once: a screen that Back brings into view is not opening, even after it becomes the card at rest.
    val opening = remember { route == navigator.card }

    val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    // 0 is in place, 1 is gone. Read only while drawing, so moving a screen never recomposes it.
    val away = transition.animateFloat(
        transitionSpec = {
            // Linear under the finger, so the card follows it evenly instead of doing most of its shrinking at first.
            if (dispatcher?.isSwiping() == true) {
                tween(SWIPE_MS, easing = LinearEasing)
            } else {
                tween(MOVE_MS, easing = Settle)
            }
        },
        label = "away",
    ) { if (it == EnterExitState.Visible) 0f else 1f }

    // Where the finger last had the card. Only drawing uses it, so it isn't state.
    val heldAt = remember { floatArrayOf(0f) }

    Box(
        Modifier
            .graphicsLayer {
                val gone = away.value
                if (gone == 0f) heldAt[0] = 0f
                if (!isCard || gone == 0f) return@graphicsLayer
                val swiping = dispatcher?.isSwiping() == true
                if (swiping) heldAt[0] = gone
                scaleX = lerp(1f, CARD_SCALE, gone)
                scaleY = scaleX
                alpha = if (swiping) 1f else cardAlpha(gone, heldAt[0])
                shape = RoundedCornerShape(28.dp * (gone * 4f).coerceAtMost(1f))
                clip = true
            }
            .drawWithContent {
                drawContent()
                if (!isCard) dim(away.value)
            },
    ) { CompositionLocalProvider(LocalScreenOpening provides opening) { entry.Content() } }
}

/** How solid the card is on the rest of its way out, from [heldAt], where the finger let go (0 for a tap), to 1. */
internal fun cardAlpha(gone: Float, heldAt: Float): Float {
    if (gone >= 1f) return 0f
    val rest = ((gone - heldAt) / (1f - heldAt)).coerceIn(0f, 1f)
    return ((1f - rest) / (1f - FADE_FROM)).coerceAtMost(1f)
}

/** Asked at the moment it matters, not observed: following it would recompose the screens on every finger move. */
private fun NavigationEventDispatcher.isSwiping() = transitionState.value is NavigationEventTransitionState.InProgress

private fun DrawScope.dim(amount: Float) {
    if (amount > 0f) drawRect(Color.Black, alpha = DIM * amount)
}
