package com.example.ftmstreadmill.ui.control

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.TreadmillController
import com.example.ftmstreadmill.ui.common.Measure
import com.example.ftmstreadmill.ui.common.TargetStepper
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.ui.common.distanceUnitLabel
import com.example.ftmstreadmill.ui.common.speedUnitLabel
import com.example.ftmstreadmill.ui.theme.PrimaryButtonShape
import com.example.ftmstreadmill.workout.JustRunGoal
import com.example.ftmstreadmill.workout.WorkoutEngine
import com.example.ftmstreadmill.workout.WorkoutRunState
import com.example.ftmstreadmill.workout.justRunWorkout
import com.example.ftmstreadmill.workout.model.SpeedUnit
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Starts a free run and tells the Treadmill tab whether a workout is already running. */
@HiltViewModel
class JustRunViewModel @Inject constructor(
    private val engine: WorkoutEngine,
    private val controller: TreadmillController,
) : ViewModel() {
    val runState: StateFlow<WorkoutRunState> = engine.state

    /** Starts at the current target speed and incline. Returns false if a workout is already running. */
    fun start(name: String, imperial: Boolean, speedKmh: Double, inclinePercent: Double, goal: JustRunGoal): Boolean {
        if (engine.state.value is WorkoutRunState.Active) return false
        val units = if (imperial) SpeedUnit.MPH else SpeedUnit.KMH
        val range = controller.treadmillState.value.speedRange
        val kmh = range.clampAndSnap(speedKmh.takeIf { it > 0.0 } ?: DEFAULT_START_KMH)
        engine.start(null, justRunWorkout(name, units, kmh, inclinePercent, goal), freeRun = true)
        return true
    }

    private companion object {
        /** When the belt is stopped and no target is set: 2 mph, an easy walk. */
        const val DEFAULT_START_KMH = 2 * SpeedUnit.KM_PER_MILE
    }
}

private enum class GoalKind { NONE, TIME, DISTANCE }

/** Just run: an optional time or distance goal, then Start. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JustRunSheet(
    imperial: Boolean,
    speedKmh: Double,
    inclinePercent: Double,
    onStart: (JustRunGoal) -> Unit,
    onDismiss: () -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(GoalKind.NONE) }
    var minutes by rememberSaveable { mutableIntStateOf(30) }
    // Distance goal in display units: 0.25 mi or 0.5 km steps.
    var distance by rememberSaveable(imperial) { mutableDoubleStateOf(if (imperial) 2.0 else 3.0) }
    val distanceStep = if (imperial) 0.25 else 0.5
    val units = if (imperial) SpeedUnit.MPH else SpeedUnit.KMH

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.just_run), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.just_run_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.goal), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            val choices = listOf(GoalKind.NONE to R.string.goal_none, GoalKind.TIME to R.string.ends_time, GoalKind.DISTANCE to R.string.ends_distance)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                choices.forEachIndexed { i, (k, label) ->
                    SegmentedButton(selected = kind == k, onClick = { kind = k }, shape = SegmentedButtonDefaults.itemShape(i, choices.size)) {
                        Text(stringResource(label))
                    }
                }
            }
            when (kind) {
                GoalKind.NONE -> Text(stringResource(R.string.goal_none_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                GoalKind.TIME -> TargetStepper(
                    Measure.NEUTRAL, stringResource(R.string.ends_time), Units.formatDuration(minutes * 60), "",
                    onStep = { minutes = (minutes + it * 5).coerceIn(5, 240) },
                )
                GoalKind.DISTANCE -> TargetStepper(
                    Measure.NEUTRAL, stringResource(R.string.ends_distance), "%.2f".format(java.util.Locale.getDefault(), distance),
                    distanceUnitLabel(imperial),
                    onStep = { distance = (distance + it * distanceStep).coerceIn(distanceStep, 50.0) },
                )
            }
            Text(
                stringResource(
                    R.string.just_run_starts_at,
                    Units.formatSpeed(speedKmh, imperial),
                    speedUnitLabel(imperial),
                    Units.formatIncline(inclinePercent),
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Button(
                onClick = {
                    onStart(
                        when (kind) {
                            GoalKind.NONE -> JustRunGoal.None
                            GoalKind.TIME -> JustRunGoal.Time(minutes * 60)
                            GoalKind.DISTANCE -> JustRunGoal.Distance(units.distanceToMeters(distance))
                        },
                    )
                },
                shape = PrimaryButtonShape,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.start), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
