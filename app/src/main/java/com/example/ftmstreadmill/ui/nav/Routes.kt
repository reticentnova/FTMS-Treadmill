package com.example.ftmstreadmill.ui.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Destinations. Top-level tabs show the navigation bar; everything else is full screen. */
sealed interface Route : NavKey {
    @Serializable data object Control : Route
    @Serializable data object Workouts : Route
    @Serializable data object Programs : Route
    @Serializable data object History : Route

    /** [openedFrom] is the card that was tapped, so the screen can grow from it and shrink back into it. */
    @Serializable data class WorkoutDetail(
        val savedId: Long? = null,
        val presetId: String? = null,
        val openedFrom: CardPlace? = null,
    ) : Route

    /**
     * New workout when all ids are null; [presetId] starts from a copy of that preset. [programItemId] edits one
     * program run's own copy of its workout.
     */
    @Serializable data class Editor(val workoutId: Long? = null, val presetId: String? = null, val programItemId: Long? = null) : Route

    /** Edits [programId], or builds a new program, starting with the saved workout or preset given, if any. */
    @Serializable data class ProgramBuilder(
        val programId: Long? = null,
        val workoutId: Long? = null,
        val presetId: String? = null,
    ) : Route

    @Serializable data object Run : Route
    @Serializable data class SessionDetail(val sessionId: Long) : Route
    @Serializable data object Settings : Route
}

/** Where a workout's card is on the Workouts tab. The same workout can have one in each place. */
@Serializable enum class CardPlace { LIST, RECENT }

val Route.isTopLevel: Boolean get() = this == Route.Control || this == Route.Workouts || this == Route.Programs || this == Route.History

/**
 * Navigation actions. There is one back stack: the start tab (Control) is always at the bottom, so
 * Back from another tab returns there, as Material navigation guidance recommends.
 */
class Navigator(private val backStack: MutableList<NavKey>) {
    val current: Route get() = backStack.last() as Route

    /** The upper of the two screens in a change: the one opening, or the one closing. It moves over the other. */
    var card: NavKey by mutableStateOf(backStack.last())
        private set

    /** [route] has come to rest. If it's the current screen, it's the one the next Back closes. */
    fun settled(route: NavKey) {
        if (route == backStack.last()) card = route
    }

    val currentTab: Route get() = backStack.filterIsInstance<Route>().lastOrNull { it.isTopLevel } ?: Route.Control

    fun selectTab(tab: Route) {
        // Going to a tab that's already underneath closes what's above it; any other tab opens on top.
        card = if (tab in backStack) backStack.last() else tab
        backStack.clear()
        backStack += Route.Control
        if (tab != Route.Control) backStack += tab
    }

    fun push(route: Route) {
        // A destination may only appear once; bring an existing Run screen forward instead.
        card = route
        backStack.remove(route)
        backStack += route
    }

    /** Replaces the current destination, e.g. editor → detail after saving a new workout. */
    fun replace(route: Route) {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        push(route)
    }

    fun back() {
        if (backStack.size > 1) card = backStack.removeAt(backStack.lastIndex)
    }

    fun openRun() = push(Route.Run)
}
