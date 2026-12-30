package com.example.ftmstreadmill.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class EditorRowsTest {
    private fun segment(key: Long) = DraftSegment(key, durationSec = 60, speed = 3.0, incline = 0.0)
    private fun interval(key: Long) = DraftInterval(segment(key))
    private fun block(key: Long, vararg intervals: Long, times: Int = 4) = DraftRepeat(key, times, intervals.map(::segment))

    /** 1, a block 10 of 2 and 3, then 4. */
    private val steps = listOf(interval(1), block(10, 2, 3), interval(4))

    /** "1 10(2 3) 4" */
    private fun List<DraftStep>.shape() = joinToString(" ") { step ->
        if (step is DraftRepeat) "${step.key}(${step.intervals.joinToString(" ") { it.key.toString() }})" else step.key.toString()
    }

    @Test
    fun `a block is a header, its intervals and a footer, or only the header when folded`() {
        assertEquals(listOf(1L, 10L, 2L, 3L, -10L, 4L), steps.toRows().map { it.key })
        assertEquals(listOf(1L, 10L, 4L), steps.toRows(folded = true).map { it.key })
    }

    @Test
    fun `numbers count every repetition, folded or not`() {
        assertEquals(listOf(1, 2, 3, 10), steps.toRows().filterIsInstance<EditorRow.Interval>().map { it.number })
        assertEquals(listOf(1, 10), steps.toRows(folded = true).filterIsInstance<EditorRow.Interval>().map { it.number })
    }

    @Test
    fun `an interval dragged down goes into the block and out the other side`() {
        val first = steps.moved(1, 10)
        assertEquals("10(1 2 3) 4", first.shape())
        val middle = first.moved(1, 2)
        assertEquals("10(2 1 3) 4", middle.shape())
        val last = middle.moved(1, 3)
        assertEquals("10(2 3 1) 4", last.shape())
        assertEquals("10(2 3) 1 4", last.moved(1, EditorRow.endKey(10)).shape())
    }

    @Test
    fun `an interval dragged up goes in at the end of the block`() {
        assertEquals("1 10(2 3 4)", steps.moved(4, EditorRow.endKey(10)).shape())
    }

    @Test
    fun `an interval can go from one block to another`() {
        val two = listOf(block(10, 1, 2), block(20, 3))
        val between = two.moved(2, EditorRow.endKey(10))
        assertEquals("10(1) 2 20(3)", between.shape())
        assertEquals("10(1) 20(2 3)", between.moved(2, 20).shape())
    }

    @Test
    fun `a block's last interval stays in it`() {
        val one = listOf(interval(1), block(10, 2), interval(3))
        assertSame(one, one.moved(2, 10))
        assertSame(one, one.moved(2, EditorRow.endKey(10)))
        assertSame(one, one.moved(2, 3))
    }

    @Test
    fun `a block moves past whole steps and never into another block`() {
        assertEquals("10(2 3) 1 4", steps.moved(10, 1).shape())
        val two = listOf(block(10, 1), block(20, 2, 3), interval(4))
        assertEquals("20(2 3) 10(1) 4", two.moved(10, 20).shape())
        assertEquals("20(2 3) 10(1) 4", two.moved(10, 3).shape())
        assertEquals("20(2 3) 10(1) 4", two.moved(10, EditorRow.endKey(20)).shape())
    }

    @Test
    fun `moving to a row that isn't a step changes nothing`() {
        assertSame(steps, steps.moved(1, 99))
        assertSame(steps, steps.moved(99, 1))
    }

    @Test
    fun `deleting an interval in a block leaves the block`() {
        val removal = steps.removal(2, id = 1)!!
        assertEquals("1 10(3) 4", steps.without(removal).shape())
        assertEquals(steps, steps.without(removal).with(removal))
    }

    @Test
    fun `deleting a block's last interval deletes the block, and undo brings both back`() {
        val one = listOf(interval(1), block(10, 2))
        val removal = one.removal(2, id = 1)!!
        assertEquals("1", one.without(removal).shape())
        assertEquals(one, one.without(removal).with(removal))
    }

    @Test
    fun `several deletes come back one by one, the latest first`() {
        val keys = listOf(2L, 1L, 3L, 4L)
        var now: List<DraftStep> = steps
        val before = mutableListOf<List<DraftStep>>()
        val removals = keys.mapIndexed { i, key ->
            before += now
            now.removal(key, i.toLong())!!.also { now = now.without(it) }
        }
        assertEquals("", now.shape())
        removals.indices.reversed().forEach { i ->
            now = now.with(removals[i])
            assertEquals(before[i], now)
        }
    }

    @Test
    fun `undo works after other changes made its place smaller`() {
        val removal = steps.removal(4, id = 1)!!
        assertEquals("1 4", listOf(interval(1)).with(removal).shape())
        val inBlock = steps.removal(3, id = 2)!!
        assertEquals("1 3", listOf(interval(1)).with(inBlock).shape())
        assertNull(steps.removal(99, id = 3))
    }
}
