package com.example.ftmstreadmill.workout

import com.example.ftmstreadmill.data.CommandOutcome
import com.example.ftmstreadmill.data.ConnectionState
import com.example.ftmstreadmill.data.DeviceInfo
import com.example.ftmstreadmill.data.FakeSessionDao
import com.example.ftmstreadmill.data.FakeTreadmillController
import com.example.ftmstreadmill.data.HistoryRepository
import com.example.ftmstreadmill.data.TreadmillEvent
import com.example.ftmstreadmill.ftms.model.ControlResult
import com.example.ftmstreadmill.ftms.model.MachineStatus
import com.example.ftmstreadmill.ftms.model.TreadmillData
import com.example.ftmstreadmill.workout.model.EndReason
import com.example.ftmstreadmill.workout.model.Repeat
import com.example.ftmstreadmill.workout.model.Segment
import com.example.ftmstreadmill.workout.model.SegmentEnd
import com.example.ftmstreadmill.workout.model.SpeedUnit
import com.example.ftmstreadmill.workout.model.Workout
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutEngineTest {

    private val controller = FakeTreadmillController()
    private val dao = FakeSessionDao()

    /** 1:00 warmup, then 2 × [0:30 @ 8 km/h 2 %, 0:30 @ 4 km/h]: five segments, 3:00 in total. */
    private val workout = Workout(
        name = "Test",
        units = SpeedUnit.KMH,
        warmup = Segment("Warmup", 60, 3.0, 0.0),
        intervals = listOf(
            Repeat(2, listOf(Segment("Fast", 30, 8.0, 2.0), Segment("Easy", 30, 4.0, 0.0))),
        ),
    )

    private fun TestScope.newEngine(): WorkoutEngine {
        val clock = object : Clock {
            override fun elapsedMs() = testScheduler.currentTime
            override fun wallMs() = WALL_START + testScheduler.currentTime
        }
        return WorkoutEngine(controller, HistoryRepository(dao), clock, backgroundScope).also { runCurrent() }
    }

    private fun WorkoutEngine.active() = state.value as WorkoutRunState.Active

    private fun TestScope.startRunning(engine: WorkoutEngine) {
        engine.start(null, workout, countdown = false)
        runCurrent()
    }

    private fun beltMoving(kmh: Double) {
        controller.treadmillState.value = controller.treadmillState.value.copy(data = TreadmillData(speedKmh = kmh))
    }

    @Test
    fun `start is sent with the countdown and the clock starts when the belt moves`() = runTest {
        val engine = newEngine()
        engine.start(null, workout)
        runCurrent()
        assertEquals(RunPhase.COUNTDOWN, engine.active().phase)
        assertEquals("treadmill counts down alongside the app", listOf("start"), controller.commands)

        advanceTimeBy(3_001)
        runCurrent()
        assertEquals("still waiting for the belt", RunPhase.COUNTDOWN, engine.active().phase)
        assertEquals(0, engine.active().countdown)

        beltMoving(1.0)
        runCurrent()
        assertEquals(RunPhase.RUNNING, engine.active().phase)
        assertEquals(listOf("start", "speed 3.0", "incline 0.0"), controller.commands)
        assertEquals(0L, engine.active().elapsedMs)
    }

    @Test
    fun `clock starts anyway if the belt never reports moving`() = runTest {
        val engine = newEngine()
        engine.start(null, workout)
        runCurrent()

        advanceTimeBy(3_000 + WorkoutEngine.BELT_START_TIMEOUT_MS + 1)
        runCurrent()
        assertEquals(RunPhase.RUNNING, engine.active().phase)
        assertEquals(listOf("start", "speed 3.0", "incline 0.0"), controller.commands)
    }

    @Test
    fun `belt already moving starts right after the countdown`() = runTest {
        beltMoving(3.0)
        val engine = newEngine()
        engine.start(null, workout)
        runCurrent()

        advanceTimeBy(3_001)
        runCurrent()
        assertEquals(RunPhase.RUNNING, engine.active().phase)
    }

    @Test
    fun `cancelling during the countdown stops the treadmill`() = runTest {
        val engine = newEngine()
        engine.start(null, workout)
        runCurrent()
        advanceTimeBy(1_500)

        engine.pause()
        runCurrent()
        assertEquals(WorkoutRunState.Idle, engine.state.value)
        assertEquals(listOf("start", "stop"), controller.commands)

        advanceTimeBy(20_000)
        runCurrent()
        assertEquals("countdown doesn't restart the run", WorkoutRunState.Idle, engine.state.value)
    }

    @Test
    fun `targets are sent at each segment boundary`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        controller.commands.clear()

        advanceTimeBy(60_300)
        runCurrent()
        assertEquals(1, engine.active().index)
        assertEquals(listOf("speed 8.0", "incline 2.0"), controller.commands)
        assertEquals(1, engine.active().current.intervalNumber)

        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(2, engine.active().index)
        assertEquals(listOf("speed 8.0", "incline 2.0", "speed 4.0", "incline 0.0"), controller.commands)
    }

    @Test
    fun `in-app tweak applies to the current interval only`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        controller.commands.clear()

        engine.setSpeed(5.0)
        runCurrent()
        assertEquals(5.0, engine.active().speedOverrideKmh!!, 1e-9)
        assertTrue("debounced", controller.commands.isEmpty())
        advanceTimeBy(400)
        runCurrent()
        assertEquals(listOf("speed 5.0"), controller.commands)

        advanceTimeBy(60_000)
        runCurrent()
        assertNull(engine.active().speedOverrideKmh)
        assertEquals(8.0, engine.active().targetSpeedKmh, 1e-9)
        assertEquals("speed 8.0", controller.commands[1])
    }

    @Test
    fun `speed change on the treadmill becomes a temporary override`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        controller.commands.clear()

        controller.treadmillState.value = controller.treadmillState.value.copy(targetSpeedKmh = 6.0)
        runCurrent()
        assertEquals(6.0, engine.active().speedOverrideKmh!!, 1e-9)
        assertTrue("no command echoed back", controller.commands.isEmpty())

        advanceTimeBy(60_300)
        runCurrent()
        assertNull(engine.active().speedOverrideKmh)
        assertEquals(listOf("speed 8.0", "incline 2.0"), controller.commands)
    }

    @Test
    fun `pause and resume from the treadmill`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        advanceTimeBy(10_000)
        controller.commands.clear()

        controller.events.emit(TreadmillEvent.Status(MachineStatus.PausedByUser))
        runCurrent()
        val paused = engine.active()
        assertEquals(RunPhase.PAUSED, paused.phase)
        assertEquals(PauseReason.TREADMILL, paused.pauseReason)
        assertTrue("treadmill already paused itself", controller.commands.isEmpty())

        advanceTimeBy(30_000)
        runCurrent()
        assertEquals("clock frozen while paused", paused.elapsedMs, engine.active().elapsedMs)

        controller.events.emit(TreadmillEvent.Status(MachineStatus.StartedOrResumedByUser))
        runCurrent()
        assertEquals(RunPhase.RUNNING, engine.active().phase)
        assertEquals(listOf("speed 3.0", "incline 0.0"), controller.commands)
    }

    @Test
    fun `stop on the treadmill ends and saves the workout`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        advanceTimeBy(20_000)
        runCurrent()
        controller.commands.clear()

        controller.events.emit(TreadmillEvent.Status(MachineStatus.StoppedByUser))
        runCurrent()
        val finished = engine.state.value as WorkoutRunState.Finished
        assertEquals(EndReason.STOPPED_ON_TREADMILL, finished.session.endReason)
        assertEquals(20, finished.session.activeSec)
        assertEquals(1, dao.inserted.size)
        assertFalse("no stop sent", "stop" in controller.commands)
    }

    @Test
    fun `app pause falls back to stop and ignores its echo`() = runTest {
        controller.pauseOutcome = CommandOutcome.Rejected(
            ControlResult.NOT_SUPPORTED,
        )
        val engine = newEngine()
        startRunning(engine)
        advanceTimeBy(5_000)
        engine.pause()
        runCurrent()
        assertEquals(listOf("pause", "stop"), controller.commands.takeLast(2))

        controller.events.emit(TreadmillEvent.Status(MachineStatus.StoppedByUser))
        runCurrent()
        assertEquals(RunPhase.PAUSED, engine.active().phase)
    }

    @Test
    fun `connection loss pauses and stays paused after reconnecting`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        advanceTimeBy(5_000)
        val device = DeviceInfo("AA:BB:CC:DD:EE:FF", "Treadmill")

        controller.connectionState.value = ConnectionState.Reconnecting(device, 1, 1_000)
        runCurrent()
        assertEquals(PauseReason.DISCONNECTED, engine.active().pauseReason)

        controller.connectionState.value = ConnectionState.Ready(device, hasControl = true)
        runCurrent()
        assertEquals(RunPhase.PAUSED, engine.active().phase)

        controller.commands.clear()
        engine.resume()
        runCurrent()
        assertEquals(RunPhase.RUNNING, engine.active().phase)
        assertEquals(listOf("start", "speed 3.0", "incline 0.0"), controller.commands)
    }

    @Test
    fun `belt stopping without a status notification pauses`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        controller.treadmillState.value = controller.treadmillState.value.copy(data = TreadmillData(speedKmh = 3.0))
        advanceTimeBy(2_000)
        controller.treadmillState.value = controller.treadmillState.value.copy(data = TreadmillData(speedKmh = 0.0))
        advanceTimeBy(3_500)
        runCurrent()
        assertEquals(PauseReason.TREADMILL, engine.active().pauseReason)
    }

    @Test
    fun `skip moves to the next interval`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        advanceTimeBy(5_000)
        engine.skip()
        runCurrent()
        assertEquals(1, engine.active().index)
        assertEquals(0L, engine.active().segmentElapsedMs)
    }

    @Test
    fun `runs to completion and records every segment`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        controller.treadmillState.value = controller.treadmillState.value.copy(
            data = TreadmillData(speedKmh = 6.0, totalDistanceMeters = 100),
        )
        advanceTimeBy(60_000)
        controller.treadmillState.value = controller.treadmillState.value.copy(
            data = TreadmillData(speedKmh = 6.0, totalDistanceMeters = 200),
        )
        advanceTimeBy(121_000)
        runCurrent()

        val session = (engine.state.value as WorkoutRunState.Finished).session
        assertEquals(EndReason.COMPLETED, session.endReason)
        assertEquals(5, session.segments.size)
        assertEquals(180, session.activeSec)
        assertEquals(100, session.distanceMeters)
        assertEquals("stop", controller.commands.last())
        assertEquals(1L, session.id)

        engine.dismiss()
        runCurrent()
        assertEquals(WorkoutRunState.Idle, engine.state.value)
    }

    @Test
    fun `a program run records its run on the saved session`() = runTest {
        val engine = newEngine()
        engine.start(null, workout, countdown = false, programItemId = 42L)
        runCurrent()
        assertEquals(42L, engine.active().programItemId)
        advanceTimeBy(181_000)
        runCurrent()

        val session = (engine.state.value as WorkoutRunState.Finished).session
        assertEquals(EndReason.COMPLETED, session.endReason)
        assertEquals(42L, session.programItemId)
    }

    @Test
    fun `a distance segment ends when the distance is covered`() = runTest {
        val engine = newEngine()
        val byDistance = Workout(
            name = "Distance",
            units = SpeedUnit.KMH,
            intervals = listOf(Segment("Half km", speed = 6.0, distance = 0.5), Segment("Easy", 60, 4.0)),
        )
        engine.start(null, byDistance, countdown = false)
        runCurrent()
        assertEquals(SegmentEnd.DISTANCE, engine.active().current.ends)
        assertEquals("estimate at 6 km/h", 300, engine.active().current.durationSec)

        controller.treadmillState.value = controller.treadmillState.value.copy(data = TreadmillData(speedKmh = 6.0, totalDistanceMeters = 1000))
        advanceTimeBy(1_000)
        controller.treadmillState.value = controller.treadmillState.value.copy(data = TreadmillData(speedKmh = 6.0, totalDistanceMeters = 1400))
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals("400 m of 500 m", 0, engine.active().index)
        assertEquals(100.0, engine.active().segmentRemainingMeters!!, 0.01)

        controller.treadmillState.value = controller.treadmillState.value.copy(data = TreadmillData(speedKmh = 6.0, totalDistanceMeters = 1510))
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1, engine.active().index)
        assertEquals(0.0, engine.active().segmentDistanceMeters, 0.01)
    }

    @Test
    fun `an open segment runs until skipped and hides the total`() = runTest {
        val engine = newEngine()
        val open = Workout(name = "Open", units = SpeedUnit.KMH, intervals = listOf(Segment("Until I stop", speed = 5.0)))
        engine.start(null, open, countdown = false)
        runCurrent()
        beltMoving(5.0)
        assertEquals(SegmentEnd.OPEN, engine.active().current.ends)
        assertFalse(engine.active().hasKnownEnd)

        advanceTimeBy(3_600_000)
        runCurrent()
        assertEquals("still running after an hour", RunPhase.RUNNING, engine.active().phase)

        engine.skip()
        runCurrent()
        val session = (engine.state.value as WorkoutRunState.Finished).session
        assertEquals(EndReason.COMPLETED, session.endReason)
    }

    @Test
    fun `speed changes in a free run are not adjustments`() = runTest {
        val engine = newEngine()
        val free = Workout(name = "Just run", units = SpeedUnit.KMH, intervals = listOf(Segment(speed = 5.0)))
        engine.start(null, free, countdown = false, freeRun = true)
        runCurrent()
        beltMoving(5.0)
        engine.setSpeed(7.0)
        advanceTimeBy(1_000)
        engine.skip()
        runCurrent()
        val session = (engine.state.value as WorkoutRunState.Finished).session
        assertFalse(session.segments.single().adjusted)
    }

    @Test
    fun `the last segment is recorded once even when time passes while finishing`() = runTest {
        // Every clock read moves time on by a millisecond, as on a real device.
        var drift = 0L
        val clock = object : Clock {
            override fun elapsedMs() = testScheduler.currentTime + drift++
            override fun wallMs() = WALL_START + testScheduler.currentTime + drift
        }
        val engine = WorkoutEngine(controller, HistoryRepository(dao), clock, backgroundScope).also { runCurrent() }
        startRunning(engine)
        beltMoving(3.0)
        advanceTimeBy(181_000)
        runCurrent()
        val session = (engine.state.value as WorkoutRunState.Finished).session
        assertEquals(listOf("Warmup", "Fast", "Easy", "Fast", "Easy"), session.segments.map { it.planned.name })
    }

    @Test
    fun `brief target echoes from the treadmill are not adjustments`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        beltMoving(3.0)
        advanceTimeBy(5_000)
        runCurrent()
        // The treadmill ramps its own target and echoes it back for a moment.
        controller.treadmillState.value = controller.treadmillState.value.copy(targetSpeedKmh = 2.4)
        runCurrent()
        advanceTimeBy(2_000)
        runCurrent()
        controller.treadmillState.value = controller.treadmillState.value.copy(targetSpeedKmh = 3.0)
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        engine.end()
        runCurrent()
        val session = (engine.state.value as WorkoutRunState.Finished).session
        assertFalse(session.segments.first().adjusted)
    }

    @Test
    fun `a lasting change on the treadmill is an adjustment`() = runTest {
        val engine = newEngine()
        startRunning(engine)
        beltMoving(3.0)
        advanceTimeBy(5_000)
        runCurrent()
        controller.treadmillState.value = controller.treadmillState.value.copy(targetSpeedKmh = 4.5)
        runCurrent()
        advanceTimeBy(WorkoutEngine.EXTERNAL_ADJUST_MIN_MS + 1_000)
        runCurrent()
        engine.skip()
        runCurrent()
        engine.end()
        runCurrent()
        val session = (engine.state.value as WorkoutRunState.Finished).session
        assertTrue(session.segments.first().adjusted)
    }

    private companion object {
        const val WALL_START = 1_700_000_000_000L
    }
}
