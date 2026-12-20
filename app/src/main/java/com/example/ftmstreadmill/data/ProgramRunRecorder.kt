package com.example.ftmstreadmill.data

import com.example.ftmstreadmill.di.ApplicationScope
import com.example.ftmstreadmill.workout.WorkoutEngine
import com.example.ftmstreadmill.workout.WorkoutEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Marks a program run done when its workout finishes. A run counts only when it ends as planned; a run ended early
 * can still be counted from the program screen with Mark as done.
 */
@Singleton
class ProgramRunRecorder @Inject constructor(
    private val engine: WorkoutEngine,
    private val programs: ProgramRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            engine.events.collect { event ->
                if (event !is WorkoutEvent.Finished) return@collect
                val session = event.session
                val itemId = session.programItemId ?: return@collect
                if (session.completed && session.id != 0L) programs.setDone(itemId, done = true, sessionId = session.id)
            }
        }
    }
}
