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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.example.ftmstreadmill.ui.common.CardFlight
import com.example.ftmstreadmill.ui.common.CardFlights
import com.example.ftmstreadmill.ui.common.LocalCardFlight
import com.example.ftmstreadmill.ui.common.LocalCardFlights
import com.example.ftmstreadmill.ui.common.LocalScreenOpening
import com.example.ftmstreadmill.ui.common.MOVE_MS
import com.example.ftmstreadmill.ui.common.Settle
import com.example.ftmstreadmill.ui.common.screenOnly

/** NavDisplay's own transition does nothing; [cardMotion] draws all the movement. */
internal val NoNavTransition = EnterTransition.None togetherWith ExitTransition.None

/** A back swipe from end to end. Letting go plays only what's left of it. */
private const val SWIPE_MS = 280

private const val CARD_SCALE = 0.9f
private const val DIM = 0.5f

/** A workout growing from its card takes a little longer than other screens: it has further to go. */
private const val OPEN_CARD_MS = 280
private const val SHEET_DIM = 0.35f
private const val PRESSABLE = 0.4f

/** The card fades over the last part of its way out, and never under the finger, so held screens don't mix. */
private const val FADE_FROM = 0.5f

/**
 * One movement for every screen change. The upper screen is a card: it grows into place when it opens and shrinks away
 * on Back, over the dimmed screen below. A tap, a back swipe and a swipe that interrupts an opening all look the same.
 *
 * NavDisplay's transition specs can't promise that: when a swipe interrupts an opening, the opening screen gets the
 * animation meant for the screen below. So [Navigator.card] says which screen is the card, and one value moves it.
 *
 * A workout opened from its own card is the exception: the same value takes its [CardFlight] there and back. Whenever
 * that card can't be seen, it moves like every other screen.
 */
internal fun cardMotion(navigator: Navigator, flights: CardFlights, routeOf: (contentKey: Any) -> NavKey?) = NavEntryDecorator<NavKey> { entry ->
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
                // The upper screen comes in as the lower one goes out, so both ask for the same time.
                val coming = isCard == (targetState == EnterExitState.Visible)
                val fromCard = coming && flights.visibleCard(navigator.card) != null
                tween(if (fromCard) OPEN_CARD_MS else MOVE_MS, easing = Settle)
            }
        },
        label = "away",
    ) { if (it == EnterExitState.Visible) 0f else 1f }

    val flight = if (route is Route.WorkoutDetail && route.openedFrom != null) remember(route) { CardFlight(flights, route) { away.value } } else null
    // The bars came along from the card, so they don't grow in as well.
    val growsFromCard = opening && remember { flight?.from != null }
    if (flight != null && route != null) {
        SideEffect { flight.move(isCard && !settled) }
        DisposableEffect(route) {
            flights.screens[route] = flight
            onDispose { flights.screens.remove(route) }
        }
    }

    // Where the finger last had the card. Only drawing uses it, so it isn't state.
    val heldAt = remember { floatArrayOf(0f) }

    val sheetColor = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .graphicsLayer {
                val gone = away.value
                if (flight?.card(gone) != null) return@graphicsLayer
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
            .then(if (flight != null) Modifier.flying(flight, sheetColor) { away.value } else Modifier)
            .drawWithContent {
                drawContent()
                if (!isCard) {
                    val gone = away.value
                    val underSheet = gone > 0f && flights.screens[navigator.card]?.card(gone) != null
                    dim(gone * if (underSheet) SHEET_DIM else DIM)
                }
            },
    ) {
        CompositionLocalProvider(
            LocalScreenOpening provides (opening && !growsFromCard),
            LocalCardFlights provides flights,
            LocalCardFlight provides flight,
        ) {
            if (flight == null) {
                entry.Content()
            } else {
                Box(Modifier.graphicsLayer { alpha = if (flight.card(away.value) != null) screenOnly(away.value) else 1f }) { entry.Content() }
            }
        }
    }
}

/** Draws the sheet under the screen and everything that travels over it. */
private fun Modifier.flying(flight: CardFlight, color: Color, gone: () -> Float): Modifier = this
    .onPlaced { flight.screen.coordinates = it }
    // Nothing can be pressed before it can be seen, or while it goes away.
    .pointerInput(flight) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (flight.card(gone()) != null && screenOnly(gone()) < PRESSABLE) event.changes.forEach { it.consume() }
            }
        }
    }
    .drawWithContent {
        val card = flight.card(gone())
        if (card == null) {
            drawContent()
        } else {
            with(flight) { drawFlight(card, color, gone()) { this@drawWithContent.drawContent() } }
        }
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
    if (amount > 0f) drawRect(Color.Black, alpha = amount)
}
