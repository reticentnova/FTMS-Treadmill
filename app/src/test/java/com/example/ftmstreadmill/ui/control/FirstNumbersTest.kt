package com.example.ftmstreadmill.ui.control

import org.junit.Assert.assertEquals
import org.junit.Test

class FirstNumbersTest {
    private val numbers = FirstNumbers()

    @Test
    fun aConnectionMadeOnThisScreenRollsBothNumbersIn() {
        numbers.onState(connecting = false, ready = false)
        numbers.onState(connecting = true, ready = false)
        assertEquals(0f, numbers.speed.offset, 0f)
        numbers.onState(connecting = false, ready = true)
        assertEquals(1f, numbers.speed.offset, 0f)
        assertEquals(1f, numbers.incline.offset, 0f)
    }

    @Test
    fun aTreadmillThatWasAlreadyConnectedDoesNot() {
        // The first state is a placeholder, before the real one arrives.
        numbers.onState(connecting = false, ready = false)
        numbers.onState(connecting = false, ready = true)
        assertEquals(0f, numbers.speed.offset, 0f)
    }

    @Test
    fun newReadingsNeverMoveTheNumbers() {
        numbers.onState(connecting = false, ready = true)
        repeat(5) { numbers.onState(connecting = false, ready = true) }
        assertEquals(0f, numbers.speed.offset, 0f)
    }

    @Test
    fun aFailedConnectionDoesNot() {
        numbers.onState(connecting = true, ready = false)
        numbers.onState(connecting = false, ready = false)
        numbers.onState(connecting = false, ready = true)
        assertEquals(0f, numbers.speed.offset, 0f)
    }
}
