package com.example.ftmstreadmill.ui.nav

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Test

/** [Navigator.card] is the screen that moves: the one opening, or the one closing. The other stays still below it. */
class NavigatorTest {
    private val stack = mutableListOf<NavKey>(Route.Control)
    private val navigator = Navigator(stack)

    @Test
    fun openingMovesTheNewScreen() {
        navigator.selectTab(Route.Programs)
        assertEquals(Route.Programs, navigator.card)
        navigator.push(Route.Settings)
        assertEquals(Route.Settings, navigator.card)
    }

    @Test
    fun backMovesTheClosingScreen() {
        navigator.selectTab(Route.Programs)
        navigator.push(Route.Settings)
        navigator.back()
        assertEquals(Route.Settings, navigator.card)
        assertEquals(Route.Programs, stack.last())
    }

    @Test
    fun switchingTabsOpensTheNewTab() {
        navigator.selectTab(Route.Workouts)
        navigator.selectTab(Route.History)
        assertEquals(Route.History, navigator.card)
    }

    @Test
    fun returningToATabUnderneathClosesTheScreenAboveIt() {
        navigator.selectTab(Route.Workouts)
        navigator.push(Route.WorkoutDetail(savedId = 1))
        navigator.selectTab(Route.Workouts)
        assertEquals(Route.WorkoutDetail(savedId = 1), navigator.card)
        navigator.selectTab(Route.Control)
        assertEquals(Route.Workouts, navigator.card)
    }

    @Test
    fun theSameWorkoutOpensFromTheCardThatWasTapped() {
        val inList = Route.WorkoutDetail(savedId = 1, openedFrom = CardPlace.LIST)
        val recent = Route.WorkoutDetail(savedId = 1, openedFrom = CardPlace.RECENT)
        navigator.selectTab(Route.Workouts)
        navigator.push(recent)
        navigator.push(recent) // a double tap
        assertEquals(listOf(Route.Control, Route.Workouts, recent), stack)
        navigator.back()
        assertEquals(recent, navigator.card)
        navigator.push(inList)
        assertEquals(inList, navigator.card)
    }

    @Test
    fun aSettledScreenIsTheOneTheNextBackCloses() {
        navigator.selectTab(Route.Programs)
        navigator.push(Route.Settings)
        navigator.back()
        navigator.settled(Route.Settings) // no longer on the stack, so it changes nothing
        assertEquals(Route.Settings, navigator.card)
        navigator.settled(Route.Programs)
        assertEquals(Route.Programs, navigator.card)
    }

    @Test
    fun backOnTheFirstScreenChangesNothing() {
        navigator.back()
        assertEquals(listOf<NavKey>(Route.Control), stack)
        assertEquals(Route.Control, navigator.card)
    }

    @Test
    fun theCardStartsSolidWhereverTheFingerLetGoAndEndsGone() {
        for (heldAt in listOf(0f, 0.35f, 0.95f)) {
            assertEquals(1f, cardAlpha(heldAt, heldAt), 0.001f)
            assertEquals(0f, cardAlpha(1f, heldAt), 0.001f)
        }
        // Let go but not far enough: it comes back solid.
        assertEquals(1f, cardAlpha(0.1f, heldAt = 0.35f), 0.001f)
    }
}
