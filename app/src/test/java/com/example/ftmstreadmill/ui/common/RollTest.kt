package com.example.ftmstreadmill.ui.common

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun aStoppedRollStaysInPlaceWhileItsAnimationEnds() = runBlocking {
        val roll = Roll()
        val seen = mutableListOf<Float>()
        val frames = object : MonotonicFrameClock {
            var frame = 0
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                if (frame == 4) roll.stop()
                return onFrame(frame++ * 16_000_000L).also { seen += roll.offset }
            }
        }
        roll.start(up = true)
        withContext(frames) { roll.play() }
        assertTrue(seen[3] > 0f)
        assertTrue(seen.size > 5 && seen.drop(4).all { it == 0f })
    }
}
