package com.example.ftmstreadmill.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test
    fun startsFlatAndEndsFullyGrownEverywhere() {
        listOf(0f, 0.3f, 1f).forEach { x ->
            assertEquals(0f, growth(0f, x), 0f)
            assertEquals(1f, growth(1f, x), 0f)
        }
    }

    @Test
    fun growsFromLeftToRight() {
        listOf(0.2f, 0.4f, 0.6f).forEach { clock ->
            assertTrue(growth(clock, 0f) > growth(clock, 0.5f))
            assertTrue(growth(clock, 0.5f) > growth(clock, 1f))
        }
    }

    @Test
    fun neverShrinksOrOvershoots() {
        var last = 0f
        for (i in 0..100) {
            val now = growth(i / 100f, 0.5f)
            assertTrue(now >= last && now <= 1f)
            last = now
        }
    }

    @Test
    fun aScreenThatIsNotOpeningStartsGrown() {
        assertEquals(1f, Entrance(grown = true).at(1f), 0f)
        assertEquals(0f, Entrance(grown = false).at(0f), 0f)
    }
}
