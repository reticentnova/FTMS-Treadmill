package com.example.ftmstreadmill.ui.control

import com.example.ftmstreadmill.data.ConnectionState
import com.example.ftmstreadmill.data.DeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class FirstNumbersTest {
    private val numbers = FirstNumbers()
    private val device = DeviceInfo("00:00:00:00:00:00", "Treadmill")
    private val connecting = ConnectionState.Connecting(device, attempt = 1)
    private val initializing = ConnectionState.Initializing(device)
    private val ready = ConnectionState.Ready(device, hasControl = true)
    private val reconnecting = ConnectionState.Reconnecting(device, attempt = 1, delayMs = 1000)

    private fun assertRolling(rolling: Boolean) {
        assertEquals(if (rolling) 1f else 0f, numbers.speed.offset, 0f)
        assertEquals(if (rolling) 1f else 0f, numbers.incline.offset, 0f)
    }

    @Test
    fun aConnectionMadeOnThisScreenRollsBothNumbersIn() {
        numbers.onState(ConnectionState.Idle, null)
        numbers.onState(connecting, null)
        numbers.onState(initializing, null)
        numbers.onState(initializing, 0.0)
        assertRolling(false)
        numbers.onState(ready, 0.0)
        assertRolling(true)
    }

    @Test
    fun aMovingBeltShowsItsSpeedAtOnce() {
        numbers.onState(connecting, null)
        numbers.onState(initializing, 8.0)
        numbers.onState(ready, 8.0)
        assertRolling(false)
    }

    @Test
    fun aBeltThatIsNotKnownToBeStoppedDoesNotRoll() {
        numbers.onState(connecting, null)
        numbers.onState(ready, null)
        assertRolling(false)
        // Nor when the first reading comes, whatever it is.
        numbers.onState(ready, 0.0)
        assertRolling(false)
    }

    @Test
    fun aMovingReadingEndsTheRollForGood() {
        numbers.onState(connecting, null)
        numbers.onState(ready, 0.0)
        assertRolling(true)
        numbers.onState(ready, 0.8)
        assertRolling(false)
        numbers.onState(ready, 0.0)
        assertRolling(false)
    }

    @Test
    fun aSpeedFromBeforeTheConnectionWasLostSaysNothing() {
        numbers.onState(ready, 0.0)
        numbers.onState(reconnecting, 0.0)
        numbers.onState(connecting, 0.0)
        numbers.onState(initializing, 0.0)
        numbers.onState(ready, 0.0)
        assertRolling(false)
    }

    @Test
    fun aConnectionLostHalfwayLeavesTheNumbersInPlace() {
        numbers.onState(connecting, null)
        numbers.onState(ready, 0.0)
        numbers.onState(reconnecting, 0.0)
        assertRolling(false)
    }

    @Test
    fun aTreadmillThatWasAlreadyConnectedDoesNot() {
        // The first state is a placeholder, before the real one arrives.
        numbers.onState(ConnectionState.Idle, null)
        numbers.onState(ready, 0.0)
        assertRolling(false)
    }

    @Test
    fun newReadingsNeverMoveTheNumbers() {
        listOf(0.0, 5.0, 0.0, 3.0, 0.0).forEach {
            numbers.onState(ready, it)
            assertRolling(false)
        }
    }

    @Test
    fun aFailedConnectionDoesNot() {
        numbers.onState(connecting, null)
        numbers.onState(ConnectionState.Idle, null)
        numbers.onState(ready, 0.0)
        assertRolling(false)
    }
}
