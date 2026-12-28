package com.example.ftmstreadmill.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class RollTest {
    @Test
    fun aHigherNumberComesFromBelowAndALowerOneFromAbove() {
        assertEquals(1f, Roll().apply { start(up = true) }.offset, 0f)
        assertEquals(-1f, Roll().apply { start(up = false) }.offset, 0f)
    }

    @Test
    fun aChangeHalfwayGoesOnFromWhereTheNumberIs() {
        val roll = Roll()
        roll.start(up = true)
        // The first number hasn't moved yet, but half of it must show on its way out.
        roll.start(up = true)
        assertEquals(1.5f, roll.offset, 0f)
        roll.start(up = false)
        assertEquals(-0.5f, roll.offset, 0f)
    }
}
