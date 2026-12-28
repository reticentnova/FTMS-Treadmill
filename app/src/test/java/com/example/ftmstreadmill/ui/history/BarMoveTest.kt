package com.example.ftmstreadmill.ui.history

import org.junit.Assert.assertEquals
import org.junit.Test

/** Bars are newest first, so index 0 is the current week or month at the right edge. */
class BarMoveTest {
    private val weeks = BarMove("weeks", listOf(0.5f, 1f, 0f, 0.2f))

    @Test
    fun atRestShowsItsOwnBars() {
        assertEquals(1f, weeks.progress.value, 0f)
        assertEquals(4f, weeks.count(1f), 0f)
        assertEquals(0.2f, weeks.height(3, 1f), 0f)
    }

    @Test
    fun movesFromTheOldHeightsToTheNew() {
        val move = weeks.turnTo("time", listOf(1f, 0f, 0f, 0.2f), p = 1f)
        assertEquals(0f, move.progress.value, 0f)
        assertEquals(0.5f, move.height(0, 0f), 0f)
        assertEquals(0.75f, move.height(0, 0.5f), 0.001f)
        assertEquals(1f, move.height(0, 1f), 0f)
    }

    @Test
    fun barsThatLeaveKeepTheirHeight() {
        val move = weeks.turnTo("months", listOf(1f, 1f), p = 1f)
        assertEquals(4, move.bars)
        assertEquals(3f, move.count(0.5f), 0f)
        assertEquals(0.2f, move.height(3, 1f), 0f)
    }

    @Test
    fun barsThatEnterHaveTheirHeightAlready() {
        val move = BarMove("months", listOf(1f, 1f)).turnTo("weeks", listOf(0.5f, 1f, 0f, 0.2f), p = 1f)
        assertEquals(0.2f, move.height(3, 0f), 0f)
        assertEquals(4f, move.count(1f), 0f)
    }

    @Test
    fun changingAgainHalfwayStartsFromWhatIsOnScreen() {
        val half = weeks.turnTo("months", listOf(1f, 1f), p = 1f)
        val back = half.turnTo("weeks", listOf(0.5f, 1f, 0f, 0.2f), p = 0.5f)
        assertEquals(half.count(0.5f), back.count(0f), 0f)
        assertEquals(half.height(0, 0.5f), back.height(0, 0f), 0f)
        assertEquals(4f, back.count(1f), 0f)
    }
}
