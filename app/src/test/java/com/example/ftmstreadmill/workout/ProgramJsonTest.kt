package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.workout.io.ProgramJson
import com.example.ftmstreadmill.workout.io.ProgramTemplate
import com.example.ftmstreadmill.workout.io.TemplateRun
import com.example.ftmstreadmill.workout.io.WorkoutFormatException
import com.example.ftmstreadmill.workout.io.WorkoutJson
import com.example.ftmstreadmill.workout.io.toTemplate
import com.example.ftmstreadmill.workout.model.Program
import com.example.ftmstreadmill.workout.model.ProgramItem
import com.example.ftmstreadmill.workout.model.ProgramStatus
import com.example.ftmstreadmill.workout.model.Repeat
import com.example.ftmstreadmill.workout.model.RunDays
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.SpeedUnit
import com.example.ftmstreadmill.workout.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate

class ProgramJsonTest {
    private val couchTo5k by lazy { ProgramJson.decode(File("src/main/assets/programs/couch_to_5k.json").readText()) }

    private fun Workout.totalSec(): Int =
        listOfNotNull(warmup, cooldown).sumOf { it.durationSec } + intervals.sumOf { step ->
            when (step) {
                is Segment -> step.durationSec
                is Repeat -> step.times * step.intervals.sumOf { it.durationSec }
            }
        }

    @Test
    fun `Couch to 5k has nine weeks of three runs on Monday Wednesday Friday`() {
        assertEquals("Couch to 5k", couchTo5k.name)
        assertEquals(9, couchTo5k.weeks.size)
        assertTrue(couchTo5k.weeks.all { it.size == 3 })
        assertEquals(27, couchTo5k.runCount)
        assertEquals(RunDays.of(MONDAY, WEDNESDAY, FRIDAY), couchTo5k.runDays)
        assertEquals(6 * 60 + 30, couchTo5k.reminderMinute)
    }

    @Test
    fun `Couch to 5k run times match the NHS plan`() {
        val minutes = couchTo5k.weeks.map { week -> week.map { it.workout.totalSec() / 60.0 } }
        val nhs = listOf(
            List(3) { 28.5 }, List(3) { 29.0 }, List(3) { 25.0 }, List(3) { 31.5 },
            listOf(31.0, 31.0, 30.0), listOf(34.0, 33.0, 35.0),
            List(3) { 35.0 }, List(3) { 38.0 }, List(3) { 40.0 },
        )
        assertEquals(nhs, minutes)
    }

    @Test
    fun `Couch to 5k marks the first nonstop run and the last run`() {
        val milestones = couchTo5k.weeks.flatten().mapIndexedNotNull { i, run -> run.milestone?.let { i } }
        assertEquals(listOf(14, 26), milestones)
    }

    @Test
    fun `a repeated week reads as that many runs`() {
        val text = """{"format":"ftms-program","version":1,"name":"Test",
            "weeks":[{"repeat":2,"run":{"name":"Easy","intervals":[{"duration":"10:00","speed":5}]}}]}"""
        val t = ProgramJson.decode(text)
        assertEquals(2, t.weeks.single().size)
        assertEquals(RunDays.NONE, t.runDays)
        assertNull(t.reminderMinute)
        assertNull(t.goal)
    }

    @Test
    fun `bad files explain what is wrong`() {
        val notProgram = assertThrows(WorkoutFormatException::class.java) { ProgramJson.decode("""{"name":"Hills"}""") }
        assertEquals("This file isn't a program.", notProgram.message)
        val noWeeks = assertThrows(WorkoutFormatException::class.java) {
            ProgramJson.decode("""{"format":"ftms-program","name":"Empty","weeks":[]}""")
        }
        assertEquals("\"Empty\" has no weeks", noWeeks.message)
        val badDay = assertThrows(WorkoutFormatException::class.java) {
            ProgramJson.decode(
                """{"format":"ftms-program","name":"P","runDays":["Funday"],
                "weeks":[{"runs":[{"name":"E","intervals":[{"duration":60,"speed":5}]}]}]}""",
            )
        }
        assertEquals("\"P\": \"Funday\" isn't a weekday", badDay.message)
        val badTime = assertThrows(WorkoutFormatException::class.java) {
            ProgramJson.decode(
                """{"format":"ftms-program","name":"P","reminder":"25:00",
                "weeks":[{"runs":[{"name":"E","intervals":[{"duration":60,"speed":5}]}]}]}""",
            )
        }
        assertTrue(badTime.message!!.contains("isn't a time"))
    }

    private val easy = Workout(name = "Easy", intervals = listOf(Segment("Run", 600, 5.0)))
    private val hills = Workout(
        name = "Hills \"steep\" \\ 50% \u00e9\u4e16\ud83c\udfc3",
        description = "Line one\nline two, </end> & 'more'",
        units = SpeedUnit.KMH,
        warmup = Segment(durationSec = 300, speed = 4.0),
        intervals = listOf(
            Repeat(3, listOf(Segment("Up", 90, 6.5, 8.5), Segment("Mile", speed = 5.0, distance = 1.5))),
            Segment("Until you skip", speed = 7.0, incline = -1.5),
        ),
        cooldown = Segment(durationSec = 3_700, speed = 3.0),
    )

    /** A program with progress; every other run is done. */
    private fun program(weeks: List<EditWeek>, goal: String? = null, runDays: RunDays = RunDays.NONE, reminder: Int? = null) = Program(
        id = 5, name = "Plan", goal = goal, presetId = "couch_to_5k", status = ProgramStatus.ACTIVE, runDays = runDays,
        reminderMinute = reminder, createdAt = 1, updatedAt = 2, items = ProgramEdit.layout(5, weeks),
    )

    private fun run(workout: Workout, milestone: String? = null, doneAt: Long? = null) = ProgramItem(
        id = 9, programId = 5, week = 0, position = 0, displayWeek = 1, isRepeat = false, workout = workout,
        sourceWorkoutId = 4, plannedDate = LocalDate.of(2026, 12, 14), doneAt = doneAt, sessionId = doneAt?.let { 3 },
        milestone = milestone,
    )

    private fun roundTrip(template: ProgramTemplate) = ProgramJson.decode(ProgramJson.encode(template))

    @Test
    fun `every bundled program round trips`() {
        val files = File("src/main/assets/programs").listFiles { f -> f.extension == "json" }!!
        assertTrue(files.isNotEmpty())
        for (file in files) {
            val template = ProgramJson.decode(file.readText())
            assertEquals(template, roundTrip(template))
        }
    }

    @Test
    fun `an exported program round trips with mixed units and special characters`() {
        val weeks = listOf(
            EditWeek(false, listOf(run(easy), run(easy))),
            EditWeek(false, listOf(run(easy), run(hills, milestone = "You \"did\" it\n\u2713"))),
            EditWeek(false, listOf(run(hills))),
        )
        val template = program(weeks, "Run \"5k\" \\ {fast}", RunDays.of(MONDAY, FRIDAY), 18 * 60 + 5).toTemplate()
        assertEquals(template, roundTrip(template))
        assertEquals("You \"did\" it\n\u2713", template.weeks[1][1].milestone)
    }

    @Test
    fun `a program without a goal, run days or reminder round trips`() {
        val template = program(listOf(EditWeek(false, listOf(run(easy))))).toTemplate()
        assertEquals(ProgramTemplate("Plan", null, RunDays.NONE, null, listOf(listOf(TemplateRun(easy)))), roundTrip(template))
        assertEquals(0, roundTrip(template.copy(reminderMinute = 0)).reminderMinute)
    }

    @Test
    fun `a long week of the same run round trips`() {
        val template = ProgramTemplate("Daily", null, RunDays.NONE, null, listOf(List(15) { TemplateRun(easy) }))
        assertEquals(template, roundTrip(template))
    }

    @Test
    fun `an export has no progress`() {
        val done = program(listOf(EditWeek(false, listOf(run(easy, doneAt = 50_000), run(hills)))), runDays = RunDays.of(MONDAY))
        val fresh = program(listOf(EditWeek(false, listOf(run(easy), run(hills)))), runDays = RunDays.of(MONDAY))
        val text = ProgramJson.encode(done.toTemplate())
        assertEquals(ProgramJson.encode(fresh.toTemplate()), text)
        for (key in listOf("doneAt", "plannedDate", "sessionId", "status", "presetId")) assertFalse(key, key in text)
    }

    @Test
    fun `a week run again is left out unless it was changed`() {
        val first = EditWeek(false, listOf(run(easy), run(hills, milestone = "Halfway")))
        val again = EditWeek(true, listOf(run(easy), run(hills)))
        val easier = EditWeek(true, listOf(run(easy), run(easy)))
        val last = EditWeek(false, listOf(run(hills)))
        assertEquals(
            program(listOf(first, last)).toTemplate(),
            program(listOf(first, again, again, last)).toTemplate(),
        )
        assertEquals(
            listOf(listOf(easy, hills), listOf(easy, easy), listOf(hills)),
            program(listOf(first, again, easier, last)).toTemplate().weeks.map { week -> week.map { it.workout } },
        )
        // Two weeks that happen to match are still two weeks.
        assertEquals(2, program(listOf(last, last)).toTemplate().weeks.size)
    }

    @Test
    fun `tells a program from the other files the app opens`() {
        val text = ProgramJson.encode(couchTo5k)
        assertTrue(ProgramJson.isProgram(text))
        assertTrue(ProgramJson.isProgram(text.take(text.length / 2)))
        assertTrue(ProgramJson.isProgram(text.filterNot { it.isWhitespace() }.dropLast(1)))
        assertFalse(ProgramJson.isProgram(WorkoutJson.encode(hills)))
        assertFalse(ProgramJson.isProgram(WorkoutJson.encodeAll(listOf(easy, hills))))
        assertFalse(ProgramJson.isProgram(WorkoutJson.encode(easy.copy(description = "\"format\": \"ftms-program\"")).dropLast(3)))
        for (other in listOf("not json", "", "[]", """{ "format": "ftms-backup" }""")) assertFalse(ProgramJson.isProgram(other))
    }

    @Test
    fun `damaged files get a readable message`() {
        fun message(text: String) = assertThrows(WorkoutFormatException::class.java) { ProgramJson.decode(text) }.message
        fun file(week: String, extra: String = "") = """{"format":"ftms-program","name":"P",$extra"weeks":[$week]}"""
        val text = ProgramJson.encode(couchTo5k)
        assertEquals("This program file is damaged and can't be read.", message(text.take(text.length / 2)))
        assertEquals("\"P\", week 1, run 1 can't be read", message(file("""{"runs":[{"name":"E","intervals":[{"duration":60}]}]}""")))
        assertEquals("\"P\", week 1, run 1 can't be read", message(file("""{"runs":[{"name":"E","intervals":[{"duration":"x","speed":5}]}]}""")))
        assertEquals(
            "\"P\", week 1, run 2: \"Fast\" interval 1: speed 90.0 mph must be above 0 and at most 18.6",
            message(file("""{"runs":[{"name":"E","intervals":[{"speed":5}]},{"name":"Fast","intervals":[{"speed":90}]}]}""")),
        )
        assertEquals("\"P\", week 1 can't be read", message(file("5")))
        assertEquals("\"P\": \"\" isn't a weekday", message(file("5", """"runDays":[{}],""").replace("[5]", """[{"runs":[{"name":"E","intervals":[{"duration":60,"speed":5}]}]}]""")))
        assertEquals("\"P\" was made by a newer version of the app (format version 2)", message(file("5", """"version":2,""")))
    }

    private val tooBig = "This program is too big to open."

    private fun decodeError(text: String) = assertThrows(WorkoutFormatException::class.java) { ProgramJson.decode(text) }.message

    @Test
    fun `text too long to save is refused`() {
        val long = "x".repeat(3_000_000)
        val run = """{"name":"E","intervals":[{"duration":60,"speed":5}]}"""
        assertEquals(tooBig, decodeError("""{"format":"ftms-program","name":"$long","weeks":[{"runs":[$run]}]}"""))
        assertEquals(tooBig, decodeError("""{"format":"ftms-program","name":"$long"}"""))
        assertEquals(tooBig, decodeError("""{"format":"ftms-program","name":"P","goal":"$long","weeks":[{"runs":[$run]}]}"""))
        assertEquals(tooBig, decodeError("""{"format":"ftms-program","name":"P","runDays":["$long"],"weeks":[{"runs":[$run]}]}"""))
        val milestone = ProgramTemplate("P", null, RunDays.NONE, null, listOf(listOf(TemplateRun(easy, milestone = long))))
        assertEquals(tooBig, decodeError(ProgramJson.encode(milestone)))
        val described = ProgramTemplate("P", null, RunDays.NONE, null, listOf(listOf(TemplateRun(easy.copy(description = long)))))
        assertEquals(tooBig, decodeError(ProgramJson.encode(described)))
    }

    @Test
    fun `a small file that repeats into too many runs is refused`() {
        val week = """{"repeat":14,"run":{"name":"E","intervals":[{"speed":5}]}}"""
        fun file(weeks: Int) = """{"format":"ftms-program","name":"P","weeks":[${List(weeks) { week }.joinToString(",")}]}"""
        assertEquals(tooBig, decodeError(file(20_000)))
        assertEquals(tooBig, decodeError(file(72)))
        assertEquals(994, ProgramJson.decode(file(71)).runCount)
    }

    @Test
    fun `runs too big to save or draw are refused`() {
        fun file(intervals: String, weeks: Int = 1) = """{"format":"ftms-program","name":"P","weeks":[""" +
            List(weeks) { """{"repeat":14,"run":{"name":"E","intervals":[$intervals]}}""" }.joinToString(",") + "]}"
        val step = """{"speed":5}"""
        // One run that takes more than a database row can hold once it's saved.
        assertEquals(tooBig, decodeError(file(List(10_000) { step }.joinToString(","))))
        // A few big runs repeated into more than the app can load.
        assertEquals(tooBig, decodeError(file(List(1_500) { step }.joinToString(","), weeks = 10)))
        // Repeats that expand into far more intervals than the file has.
        val repeat = """{"repeat":99,"intervals":[${List(250) { step }.joinToString(",")}]}"""
        assertEquals(tooBig, decodeError(file(repeat)))
        assertEquals(tooBig, decodeError(file("""{"repeat":99,"intervals":[$step,$step,$step]}""", weeks = 71)))
    }

    @Test
    fun `a program far bigger than anyone would build still opens`() {
        // Every day for two years, each run different, with 30 separate intervals and a long note.
        val weeks = List(104) { w ->
            List(7) { d ->
                val steps = List(30) { Segment("Interval $it", 60 + it, 5.0 + it / 10.0, 1.5) }
                TemplateRun(Workout(name = "Week $w day $d", description = "Note ".repeat(100), intervals = steps), "Milestone $w $d")
            }
        }
        val template = ProgramTemplate("Two years", "Goal", RunDays.of(MONDAY), 390, weeks)
        assertEquals(template, roundTrip(template))
    }
}
