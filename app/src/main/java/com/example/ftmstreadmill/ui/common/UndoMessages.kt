package com.example.ftmstreadmill.ui.common

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/** "Deleted X. Undo" for a screen that closes as it deletes; the app shell shows it on the screen underneath. */
class UndoEvent(val message: String, val undo: suspend () -> Unit)

@Singleton
class UndoMessages @Inject constructor() {
    private val _events = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UndoEvent> = _events.asSharedFlow()

    fun post(message: String, undo: suspend () -> Unit) {
        _events.tryEmit(UndoEvent(message, undo))
    }
}
