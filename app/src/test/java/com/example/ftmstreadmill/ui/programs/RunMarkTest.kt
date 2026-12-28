package com.example.ftmstreadmill.ui.programs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunMarkTest {
    @Test
    fun aRunMarkedDoneGetsItsColorThenItsCheck() {
        val mark = RunMark(1, done = true, inColor = false)
        assertEquals(0f, mark.change.color(), 0f)
        assertEquals(0f, mark.change.check(), 0f)
        assertTrue(mark.colorAt(200f) > 0f)
        assertEquals(0f, mark.checkAt(200f), 0f)
        assertEquals(1f, mark.colorAt(360f), 0f)
        assertEquals(1f, mark.checkAt(360f), 0f)
    }

    @Test
    fun theNextRunNeverLosesItsColorAndGetsItsCheckAtOnce() {
        val mark = RunMark(1, done = true, inColor = true)
        assertEquals(1f, mark.colorAt(0f), 0f)
        assertTrue(mark.checkAt(80f) > 0f)
        assertEquals(1f, mark.checkAt(360f), 0f)
    }

    @Test
    fun aRunMarkedNotDoneFadesOut() {
        val mark = RunMark(1, done = false, inColor = false)
        assertEquals(1f, mark.colorAt(0f), 0f)
        assertEquals(1f, mark.checkAt(0f), 0f)
        assertEquals(0f, mark.colorAt(120f), 0f)
        assertEquals(0f, mark.checkAt(120f), 0f)
    }
}
