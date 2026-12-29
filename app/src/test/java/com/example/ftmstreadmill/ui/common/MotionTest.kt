package com.example.ftmstreadmill.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test
    fun waitsThenMovesOnceWithoutOvershooting() {
        assertEquals(0f, moved(50f, delayMs = 50f, durationMs = 100), 0f)
        assertEquals(1f, moved(150f, delayMs = 50f, durationMs = 100), 0f)
        var last = 0f
        for (clock in 0..300) {
            val now = moved(clock.toFloat(), delayMs = 50f, durationMs = 100)
            assertTrue(now >= last && now <= 1f)
            last = now
        }
    }

    @Test
    fun theLastInTurnEndsOnTimeHoweverManyThereAre() {
        listOf(2, 9, 60).forEach { count ->
            assertEquals(0f, delayInTurn(0, count, eachMs = 322, totalMs = 520), 0f)
            assertEquals(198f, delayInTurn(count - 1, count, eachMs = 322, totalMs = 520), 0.01f)
        }
        assertEquals(0f, delayInTurn(0, 1, eachMs = 322, totalMs = 520), 0f)
    }

    @Test
    fun aScreenThatIsNotOpeningStartsGrown() {
        assertEquals(1f, Entrance(grown = true).block(8, 9), 0f)
        assertEquals(0f, Entrance(grown = false).block(0, 9), 0f)
    }
}
