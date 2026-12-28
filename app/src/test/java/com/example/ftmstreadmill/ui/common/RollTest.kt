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
    fun separateTapsEachRoll() {
        val roll = Roll()
        roll.change(up = true, nowMs = 0)
        assertEquals(1f, roll.offset, 0f)
        roll.change(up = false, nowMs = ROLL_MS.toLong())
        assertEquals(-1f, roll.offset, 0f)
    }

    @Test
    fun aHeldButtonRollsOnlyItsFirstNumber() {
        val roll = Roll()
        roll.onPress()
        roll.change(up = true, nowMs = 0)
        assertEquals(1f, roll.offset, 0f)
        // The button waits a moment before it repeats, longer than a roll takes.
        for (time in 450L..1800L step 90) {
            roll.change(up = true, nowMs = time)
            assertEquals(0f, roll.offset, 0f)
        }
        roll.onRelease()
        roll.onPress()
        roll.change(up = true, nowMs = 2500)
        assertEquals(1f, roll.offset, 0f)
    }

    @Test
    fun quickTapsShowEveryNumberAtOnceAfterTheFirst() {
        val roll = Roll()
        roll.change(up = true, nowMs = 1000)
        for (time in 1090L..2000L step 90) {
            roll.change(up = true, nowMs = time)
            assertEquals(0f, roll.offset, 0f)
        }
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
