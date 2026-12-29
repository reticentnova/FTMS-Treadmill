package com.example.ftmstreadmill.ui.workouts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StarScaleTest {
    @Test
    fun turningOnPopsPastFullSizeOnce() {
        assertEquals(0.7f, starScale(0f, on = true), 0.001f)
        assertEquals(1.22f, starScale(0.55f, on = true), 0.001f)
        assertEquals(1f, starScale(1f, on = true), 0f)
    }

    @Test
    fun turningOffNeverGetsBiggerThanFullSize() {
        for (i in 0..100) assertTrue(starScale(i / 100f, on = false) <= 1f)
        assertEquals(1f, starScale(1f, on = false), 0f)
    }
}
