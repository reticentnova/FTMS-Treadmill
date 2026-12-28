package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.io.DurationSerializer
import com.example.ftmstreadmill.workout.io.WorkoutFormatException
import com.example.ftmstreadmill.workout.io.WorkoutJson
import com.example.ftmstreadmill.workout.model.Repeat
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.SegmentKind
import com.example.ftmstreadmill.workout.model.SpeedUnit
import com.example.ftmstreadmill.workout.model.Workout
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import com.example.ftmstreadmill.workout.model.SegmentEnd
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class WorkoutJsonTest {

    private val sample = Workout(
        name = "Hills",
        description = "Up and down",
        units = SpeedUnit.MPH,
        warmup = Segment(durationSec = 300, speed = 2.0),
        intervals = listOf(
            Segment("Climb", 120, 3.5, 6.0),
            Repeat(4, listOf(Segment("Push", 60, 5.0, 2.0), Segment("Easy", 90, 3.0))),
        ),
        cooldown = Segment(durationSec = 300, speed = 2.0),
    )

    @Test
    fun `round trips and is human readable`() {
        val text = WorkoutJson.encode(sample)
        assertTrue(text, "\"duration\": \"5:00\"" in text)
        assertTrue(text, "\"units\": \"mph\"" in text)
        assertTrue(text, "\"repeat\": 4" in text)
        assertTrue(text, "\"format\": \"ftms-workout\"" in text)
        assertEquals(sample, WorkoutJson.decodeSingle(text))
    }

    @Test
    fun `accepts hand-written variations`() {
        val text = """
            {
              // comments and trailing commas are fine when editing by hand
              "name": "Quick",
              "units": "kmh",
              "intervals": [
                { "duration": 90, "speed": 8 },
                { "duration": "1:00:00", "speed": 6.5, "incline": 1, },
              ],
            }
        """.trimIndent()
        val workout = WorkoutJson.decodeSingle(text)
        assertEquals(SpeedUnit.KMH, workout.units)
        assertNull(workout.warmup)
        assertEquals(90, (workout.intervals[0] as Segment).durationSec)
        assertEquals(3600, (workout.intervals[1] as Segment).durationSec)
    }

    @Test
    fun `reads export-all files and arrays`() {
        val two = WorkoutJson.encodeAll(listOf(sample, sample.copy(name = "Other")))
        assertEquals(listOf("Hills", "Other"), WorkoutJson.decode(two).map { it.name })
        val array = "[${WorkoutJson.encode(sample)}]"
        assertEquals(1, WorkoutJson.decode(array).size)
    }

    @Test
    fun `explains what is wrong`() {
        fun error(text: String) = assertThrows(WorkoutFormatException::class.java) { WorkoutJson.decode(text) }.message!!

        assertTrue(error("{ nope"), error("{ nope").contains("not valid JSON"))
        val tooFast = """{ "name": "X", "units": "mph", "intervals": [ { "duration": "1:00", "speed": 40 } ] }"""
        assertTrue(error(tooFast), error(tooFast).contains("\"X\" interval 1: speed 40.0 mph"))
        val badDuration = """{ "name": "X", "intervals": [ { "duration": "1:75", "speed": 3 } ] }"""
        assertTrue(error(badDuration), error(badDuration).contains("1:75"))
        val empty = """{ "name": "X", "intervals": [] }"""
        assertTrue(error(empty), error(empty).contains("no intervals"))
    }

    @Test
    fun `duration formatting`() {
        assertEquals("0:30", DurationSerializer.format(30))
        assertEquals("1:02:03", DurationSerializer.format(3723))
        assertEquals(3723, DurationSerializer.parse("1:02:03"))
    }

    @Test
    fun `plan expands repeats and converts units`() {
        val plan = WorkoutPlan.of(sample)
        assertEquals(1 + 1 + 8 + 1, plan.segments.size)
        assertEquals(SegmentKind.WARMUP, plan.segments.first().kind)
        assertEquals(SegmentKind.COOLDOWN, plan.segments.last().kind)
        assertEquals(9, plan.intervalCount)
        assertEquals(300 + 120 + 4 * 150 + 300, plan.totalSec)
        assertEquals(3.5 * SpeedUnit.KM_PER_MILE, plan.segments[1].speedKmh, 1e-9)
        assertEquals(4, plan.segments.last { it.repeat != null }.repeat!!.round)
        assertEquals(420, plan.startOffsets[2])
    }

    @Test
    fun `version 2 adds distance and open segments`() {
        val v2 = Workout(
            name = "Mixed",
            units = SpeedUnit.MPH,
            intervals = listOf(Segment("Mile", speed = 4.0, distance = 1.0), Segment("Easy", speed = 3.0)),
        )
        val text = WorkoutJson.encode(v2)
        assertTrue(text, "\"version\": 2" in text)
        assertTrue(text, "\"distance\": 1.0" in text)
        assertFalse("open segment has no duration", "\"duration\"" in text)
        val back = WorkoutJson.decodeSingle(text)
        assertEquals(v2, back)
        assertEquals(SegmentEnd.DISTANCE, (back.intervals[0] as Segment).ends)
        assertEquals(SegmentEnd.OPEN, (back.intervals[1] as Segment).ends)

        val plan = WorkoutPlan.of(back)
        assertEquals(1609.344, plan.segments[0].distanceMeters!!, 0.001)
        assertEquals("1 mi at 4 mph", 900, plan.segments[0].durationSec)
        assertTrue(plan.hasOpenSegment)
    }

    @Test
    fun `version 1 files still load`() {
        val text = """{ "format": "ftms-workout", "version": 1, "name": "Old", "units": "mph",
            "intervals": [ { "duration": "2:00", "speed": 3.0, "incline": 1 } ] }"""
        val workout = WorkoutJson.decodeSingle(text)
        assertEquals(SegmentEnd.TIME, (workout.intervals[0] as Segment).ends)
        assertEquals(120, (workout.intervals[0] as Segment).durationSec)
    }

    @Test
    fun `rejects a bad distance`() {
        val text = """{ "name": "Bad", "units": "km/h", "intervals": [ { "distance": -1, "speed": 5 } ] }"""
        assertThrows(WorkoutFormatException::class.java) { WorkoutJson.decode(text) }
    }

    @Test
    fun `every bundled preset is valid`() {
        val dir = File("src/main/assets/presets")
        val files = dir.listFiles { f -> f.extension == "json" }.orEmpty()
        assertTrue("presets found in ${dir.absolutePath}", files.isNotEmpty())
        files.forEach { WorkoutJson.decodeSingle(it.readText()) }
    }

    @Test
    fun `an opened file too big to save is refused`() {
        fun error(text: String) = assertThrows(WorkoutFormatException::class.java) { WorkoutJson.decodeFile(text) }.message
        val tooBig = "This file is too big to open."
        val long = "x".repeat(3_000_000)
        assertEquals(tooBig, error(WorkoutJson.encode(sample.copy(name = long))))
        assertEquals(tooBig, error(WorkoutJson.encode(sample.copy(description = long))))
        assertEquals(tooBig, error(WorkoutJson.encodeAll(listOf(sample, sample.copy(name = long)))))
        val step = """{"speed":5}"""
        assertEquals(tooBig, error("""{"name":"Long","intervals":[${List(10_000) { step }.joinToString(",")}]}"""))
        assertEquals(tooBig, error("[" + List(1_001) { """{"name":"E","intervals":[$step]}""" }.joinToString(",") + "]"))
    }

    @Test
    fun `an opened file with a big library still opens`() {
        val library = List(1_000) { sample.copy(name = "Workout $it") }
        assertEquals(library, WorkoutJson.decodeFile(WorkoutJson.encodeAll(library)))
    }

    @Test
    fun `workouts already saved have no size limit`() {
        val long = sample.copy(description = "x".repeat(50_000))
        assertEquals(long, WorkoutJson.decodeSingle(WorkoutJson.encode(long)))
    }
}
