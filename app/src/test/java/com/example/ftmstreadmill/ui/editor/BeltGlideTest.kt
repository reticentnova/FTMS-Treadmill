package com.example.ftmstreadmill.ui.editor

import com.example.ftmstreadmill.ui.common.Block
import org.junit.Assert.assertEquals
import org.junit.Test

class BeltGlideTest {
    private fun shape(vararg blocks: Block, maxSpeed: Double = 8.0) = BeltShape(blocks.toList(), maxSpeed, maxIncline = 12.0)

    private val walk = Block(60f, 5.0, 0.0)
    private val run = Block(120f, 8.0, 1.0)

    @Test
    fun aBlockGlidesToItsNewSizeAndTheTotalKeepsUp() {
        val glide = BeltGlide(shape(walk, run)).turnTo(shape(walk, run.copy(seconds = 240f, speedKmh = 10.0), maxSpeed = 10.0), p = 1f)
        assertEquals(0f, glide.progress.value, 0f)
        assertEquals(120f, glide.seconds(1, 0f), 0f)
        assertEquals(180f, glide.seconds(1, 0.5f), 0f)
        assertEquals(240f, glide.totalSeconds(0.5f), 0f)
        assertEquals(9.0, glide.speed(1, 0.5f), 0.001)
        assertEquals(10.0, glide.maxSpeed(1f), 0.0)
    }

    @Test
    fun changingAgainHalfwayStartsFromWhatIsOnScreen() {
        val half = BeltGlide(shape(walk)).turnTo(shape(walk.copy(seconds = 100f)), p = 1f)
        val again = half.turnTo(shape(walk.copy(seconds = 200f)), p = 0.5f)
        assertEquals(80f, again.seconds(0, 0f), 0f)
        assertEquals(200f, again.seconds(0, 1f), 0f)
    }

    @Test
    fun anAddedOrRemovedIntervalIsDrawnAtOnce() {
        val added = BeltGlide(shape(walk)).turnTo(shape(walk, run), p = 1f)
        assertEquals(1f, added.progress.value, 0f)
        assertEquals(2, added.blocks)
        assertEquals(120f, added.seconds(1, 0f), 0f)
    }
}
