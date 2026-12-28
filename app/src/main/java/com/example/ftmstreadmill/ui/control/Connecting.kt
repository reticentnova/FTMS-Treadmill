package com.example.ftmstreadmill.ui.control

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.ftmstreadmill.data.ConnectionState
import com.example.ftmstreadmill.data.DeviceInfo
import com.example.ftmstreadmill.ui.common.Readout
import com.example.ftmstreadmill.ui.common.Roll
import com.example.ftmstreadmill.ui.common.rememberAnimationsOn
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.FtmsTheme
import kotlinx.coroutines.launch

/** The app is on its way to the treadmill, so there's something to wait for. */
internal val ConnectionState.isConnecting: Boolean
    get() = this is ConnectionState.Connecting || this is ConnectionState.Initializing || this is ConnectionState.Reconnecting

/** The dot in front of the connection status. It breathes while [connecting], the app's one animation that loops. */
@Composable
internal fun ConnectionDot(connecting: Boolean, modifier: Modifier = Modifier) {
    if (!connecting) {
        Box(modifier.size(10.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
        return
    }
    val alpha = if (rememberAnimationsOn()) {
        rememberInfiniteTransition(label = "connecting").animateFloat(
            initialValue = 1f,
            targetValue = 0.3f,
            animationSpec = infiniteRepeatable(tween(BREATH_MS / 2, easing = EaseInOut), RepeatMode.Reverse),
            label = "dot",
        )
    } else {
        null
    }
    Box(
        modifier
            .progressSemantics()
            .size(10.dp)
            .graphicsLayer { this.alpha = alpha?.value ?: 1f }
            .background(Ftms.colors.speed, CircleShape),
    )
}

private const val BREATH_MS = 900
private val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/**
 * The dashes for speed and incline roll once into the first numbers when the treadmill connects. That's only drawing:
 * the numbers under it are the live ones from the first moment, and once it's over nothing here touches them again.
 */
@Stable
internal class FirstNumbers {
    val speed = Roll()
    val incline = Roll()
    private var waiting = false

    /** Call it with every new state. Only a connection seen being made on this screen rolls. */
    fun onState(connecting: Boolean, ready: Boolean) {
        if (waiting && ready) {
            speed.start(up = true)
            incline.start(up = true)
        }
        waiting = connecting
    }
}

@Composable
internal fun rememberFirstNumbers(connection: ConnectionState): FirstNumbers {
    val numbers = remember { FirstNumbers() }
    val animationsOn = rememberAnimationsOn()
    val ready = connection is ConnectionState.Ready
    SideEffect { if (animationsOn) numbers.onState(connection.isConnecting, ready) }
    LaunchedEffect(ready) {
        if (!ready || numbers.speed.offset == 0f) return@LaunchedEffect
        launch { numbers.speed.play() }
        launch { numbers.incline.play() }
    }
    return numbers
}

/** The connection can't be made without a treadmill, so this shows it: run it on a device and tap the button. */
@Preview
@Composable
private fun ConnectingPreview() = FtmsTheme {
    var step by remember { mutableIntStateOf(0) }
    val device = remember { DeviceInfo("00:00:00:00:00:00", "Treadmill") }
    val connection = when (step % 3) {
        0 -> ConnectionState.Idle
        1 -> ConnectionState.Connecting(device, attempt = 1)
        else -> ConnectionState.Ready(device, hasControl = true)
    }
    val numbers = rememberFirstNumbers(connection)
    val color = Ftms.colors.speed
    Surface {
        Column(Modifier.padding(24.dp)) {
            Row(Modifier.padding(bottom = 24.dp)) { ConnectionDot(connection.isConnecting) }
            if (connection is ConnectionState.Ready) {
                Readout("Speed", "0.0", "mph", color, numberModifier = numbers.speed.run { Modifier.rolling(color.copy(alpha = DASH_ALPHA)) })
            } else {
                Readout("Speed", "–", "mph", color.copy(alpha = DASH_ALPHA), onNumberLayout = numbers.speed::onTextLayout)
            }
            Button(onClick = { step++ }) { Text("Next") }
        }
    }
}

/** The dashes shown instead of numbers are fainter than the numbers. */
internal const val DASH_ALPHA = 0.5f
