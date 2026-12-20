package com.example.ftmstreadmill.ui.run

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.Measure
import com.example.ftmstreadmill.ui.common.MetricValue
import com.example.ftmstreadmill.ui.common.ProgressRing
import com.example.ftmstreadmill.ui.common.Readout
import com.example.ftmstreadmill.ui.common.ScrollingBelt
import com.example.ftmstreadmill.ui.common.ShortcutChips
import com.example.ftmstreadmill.ui.common.StepButton
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.ui.common.WorkoutFormat
import com.example.ftmstreadmill.ui.common.distanceUnitLabel
import com.example.ftmstreadmill.ui.common.segmentSummary
import com.example.ftmstreadmill.ui.common.segmentTitle
import com.example.ftmstreadmill.ui.common.speedUnitLabel
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.Numerals
import com.example.ftmstreadmill.ui.theme.PrimaryButtonShape
import com.example.ftmstreadmill.workout.PauseReason
import com.example.ftmstreadmill.workout.RunPhase
import com.example.ftmstreadmill.workout.WorkoutRunState
import com.example.ftmstreadmill.workout.model.SegmentEnd
import com.example.ftmstreadmill.workout.model.SegmentKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Everything the run layouts need, bundled so the three layouts share one signature. */
private class RunActions(
    val minimize: () -> Unit,
    val pause: () -> Unit,
    val resume: () -> Unit,
    val skip: () -> Unit,
    val end: () -> Unit,
    val speedStep: (Int) -> Unit,
    val inclineStep: (Int) -> Unit,
    val speedPick: (Double) -> Unit,
    val inclinePick: (Double) -> Unit,
    val resetToPlan: () -> Unit,
    val toggleGlance: () -> Unit,
    val lock: () -> Unit,
    val unlock: () -> Unit,
)

/**
 * The running workout. Standard view: the scrolling belt, the interval ring, speed and incline tiles with
 * shortcuts, and Stop / Pause / Skip. Glanceable view: time left, speed and incline in display sizes and a
 * full-width Pause. Landscape: ring on the left, controls on the right. Locking disables everything but Pause.
 */
@Composable
fun ActiveWorkoutScreen(
    onMinimize: () -> Unit,
    onDone: () -> Unit,
    viewModel: ActiveWorkoutViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmEnd by remember { mutableStateOf(false) }
    var locked by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val unlockedText = stringResource(R.string.controls_unlocked)

    // The screen is glanced at from a distance mid-run; don't let it sleep.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    when (val run = state.run) {
        is WorkoutRunState.Finished -> {
            locked = false
            var showSummary by rememberSaveable(run.session.startedAt) { mutableStateOf(false) }
            val programItemId = run.session.programItemId
            if (programItemId != null && !showSummary) {
                ProgramMoment(
                    session = run.session,
                    itemId = programItemId,
                    onSummary = { showSummary = true },
                    onDone = {
                        viewModel.done()
                        onDone()
                    },
                )
            } else WorkoutSummary(
                session = run.session,
                imperial = state.imperial,
                healthConnect = viewModel.healthConnectAvailability,
                autoExport = state.healthConnectAutoExport,
                export = viewModel::exportToHealthConnect,
                onDone = {
                    viewModel.done()
                    onDone()
                },
                onDiscard = {
                    viewModel.discard()
                    onDone()
                },
            )
        }
        WorkoutRunState.Idle -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // The engine starts asynchronously, so give it a moment before saying nothing is running.
            var waited by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(IDLE_GRACE_MS)
                waited = true
            }
            if (!waited) {
                CircularProgressIndicator()
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(R.string.no_workout_running), style = MaterialTheme.typography.titleMedium)
                    Button(onClick = onDone) { Text(stringResource(R.string.back)) }
                }
            }
        }
        is WorkoutRunState.Active -> {
            val actions = RunActions(
                minimize = onMinimize,
                pause = viewModel::pause,
                resume = viewModel::resume,
                skip = viewModel::skip,
                end = { confirmEnd = true },
                speedStep = viewModel::adjustSpeed,
                inclineStep = viewModel::adjustIncline,
                speedPick = viewModel::setSpeed,
                inclinePick = viewModel::setIncline,
                resetToPlan = viewModel::resetToPlan,
                toggleGlance = { viewModel.setGlanceable(!state.glanceable) },
                lock = { locked = true },
                unlock = {
                    locked = false
                    scope.launch { snackbar.showSnackbar(unlockedText) }
                },
            )
            val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    when {
                        landscape -> LandscapeRun(state, run, locked, actions)
                        state.glanceable -> GlanceRun(state, run, locked, actions)
                        else -> StandardRun(state, run, locked, actions)
                    }
                    AnimatedVisibility(run.phase == RunPhase.COUNTDOWN, enter = fadeIn(), exit = fadeOut()) {
                        CountdownOverlay(run.countdown)
                    }
                    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }

    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text(stringResource(R.string.end_workout_title)) },
            text = { Text(stringResource(R.string.end_workout_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmEnd = false
                    viewModel.end()
                }) { Text(stringResource(R.string.end_workout)) }
            },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text(stringResource(R.string.keep_going)) } },
        )
    }
}

// ---- Layouts ----------------------------------------------------------------------------------

@Composable
private fun StandardRun(state: RunUiState, run: WorkoutRunState.Active, locked: Boolean, a: RunActions) {
    Column(Modifier.fillMaxSize()) {
        RunTopBar(run, glance = false, locked = locked, a = a)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (locked) LockNote()
            if (run.phase == RunPhase.PAUSED) PausedBanner(run.pauseReason, state.isConnected)
            ScrollingBelt(
                run.plan,
                positionSec = planPositionSec(run),
                beltKmh = state.treadmill.data.speedKmh ?: 0.0,
                paused = run.phase != RunPhase.RUNNING,
                modifier = Modifier.fillMaxWidth().height(76.dp),
                description = stringResource(R.string.belt_profile_description, (run.planProgress * 100).roundToInt()),
            )
            ElapsedRemaining(run, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            IntervalRing(run, state.imperial, Modifier.widthIn(max = 240.dp).fillMaxWidth(0.6f))
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeedTile(state, run, locked, a, Modifier.weight(1f))
                InclineTile(state, run, locked, a, Modifier.weight(1f))
            }
            if (run.isAdjusted) ResetRow(locked, a)
            UpNextLine(run, state.imperial, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
            LiveStats(state, run, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        RunButtons(run, state.isConnected, locked, a, Modifier.padding(vertical = 12.dp))
    }
}

@Composable
private fun GlanceRun(state: RunUiState, run: WorkoutRunState.Active, locked: Boolean, a: RunActions) {
    val imperial = state.imperial
    val data = state.treadmill.data
    Column(Modifier.fillMaxSize().padding(bottom = 16.dp)) {
        RunTopBar(run, glance = true, locked = locked, a = a)
        if (locked) LockNote()
        SegmentBar(run, Modifier.padding(horizontal = 16.dp))
        Text(
            whereLabel(run),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        )
        val (big, caption) = bigCountdown(run, imperial)
        Text(big, style = Numerals.hero, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Text(caption, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Readout(null, Units.formatSpeed(data.speedKmh ?: run.targetSpeedKmh, imperial), speedUnitLabel(imperial), Ftms.colors.speed, Modifier.weight(1f), Numerals.display.copy(fontSize = 88.sp))
            Readout(null, Units.formatIncline(data.inclinePercent ?: run.targetInclinePercent), stringResource(R.string.unit_percent), Ftms.colors.incline, Modifier.weight(1f), Numerals.display.copy(fontSize = 88.sp))
        }
        UpNextLine(run, imperial, Modifier.fillMaxWidth().padding(16.dp), center = true)
        Spacer(Modifier.weight(1f))
        PauseButton(run, state.isConnected, a, Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 96.dp), big = true)
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            val enabled = !locked && run.phase != RunPhase.COUNTDOWN
            val speed = stringResource(R.string.metric_speed)
            StepButton(false, Measure.SPEED, speed, { a.speedStep(-1) }, enabled = enabled)
            StepButton(true, Measure.SPEED, speed, { a.speedStep(1) }, enabled = enabled)
            RoundIcon(Icons.Filled.SkipNext, stringResource(R.string.skip_interval), a.skip, enabled)
            RoundIcon(Icons.Filled.Stop, stringResource(R.string.end_workout), a.end, enabled = !locked, stop = true)
        }
    }
}

@Composable
private fun LandscapeRun(state: RunUiState, run: WorkoutRunState.Active, locked: Boolean, a: RunActions) {
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.width(330.dp).fillMaxHeight().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            IntervalRing(run, state.imperial, Modifier.size(180.dp))
            UpNextLine(run, state.imperial, Modifier.fillMaxWidth().padding(top = 10.dp), center = true)
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                IconButton(onClick = a.minimize, enabled = !locked) { Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.minimize)) }
                Text(run.workout.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                SegmentBar(run, Modifier.weight(1f).padding(horizontal = 12.dp))
                Text(
                    Units.formatDuration((run.elapsedMs / 1000).toInt()) +
                        (if (run.hasKnownEnd) " / " + Units.formatDuration(run.plan.totalSec) else ""),
                    style = Numerals.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LockButton(locked, a)
            }
            if (locked) LockNote()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeedTile(state, run, locked, a, Modifier.weight(1f), compact = true)
                InclineTile(state, run, locked, a, Modifier.weight(1f), compact = true)
            }
            Spacer(Modifier.weight(1f))
            RunButtons(run, state.isConnected, locked, a, Modifier.padding(vertical = 8.dp), small = true)
        }
    }
}

// ---- Pieces -----------------------------------------------------------------------------------

@Composable
private fun RunTopBar(run: WorkoutRunState.Active, glance: Boolean, locked: Boolean, a: RunActions) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = a.minimize, enabled = !locked) { Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.minimize)) }
        Text(
            run.workout.name,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = a.toggleGlance, enabled = !locked) {
            Icon(
                if (glance) Icons.Filled.GridView else Icons.Outlined.Visibility,
                stringResource(if (glance) R.string.standard_view else R.string.glanceable_view),
            )
        }
        LockButton(locked, a)
    }
}

/**
 * Tap to lock. While locked, hold for a second to unlock: a ring fills around the button as you hold, and lifting
 * early cancels. TalkBack users get a plain "Hold to unlock" action that unlocks directly.
 */
@Composable
private fun LockButton(locked: Boolean, a: RunActions) {
    val haptics = LocalHapticFeedback.current
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val ring = MaterialTheme.colorScheme.onSurface
    val label = stringResource(if (locked) R.string.hold_to_unlock else R.string.lock_controls)
    Box(
        Modifier
            .size(48.dp)
            .background(if (locked) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.background, CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick { if (locked) a.unlock() else a.lock(); true }
            }
            .pointerInput(locked) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (!locked) {
                        if (waitForUpOrCancellation() != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
                            a.lock()
                        }
                        return@awaitEachGesture
                    }
                    val fill = scope.launch {
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(UNLOCK_HOLD_MS, easing = LinearEasing))
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        a.unlock()
                    }
                    waitForUpOrCancellation()
                    if (fill.isActive) {
                        fill.cancel()
                        scope.launch { progress.snapTo(0f) }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (locked) Icons.Filled.Lock else Icons.Filled.LockOpen, contentDescription = null)
        if (locked) {
            Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                drawArc(ring, -90f, 360f * progress.value, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
private fun LockNote() {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.medium)
            .padding(12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(stringResource(R.string.controls_locked), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PausedBanner(reason: PauseReason?, connected: Boolean) {
    Surface(
        color = if (reason == PauseReason.DISCONNECTED) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.run_paused), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                stringResource(
                    when {
                        reason == PauseReason.DISCONNECTED && !connected -> R.string.paused_disconnected
                        reason == PauseReason.DISCONNECTED -> R.string.paused_reconnected
                        reason == PauseReason.TREADMILL -> R.string.paused_treadmill
                        else -> R.string.paused_user
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ElapsedRemaining(run: WorkoutRunState.Active, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.run_elapsed) + " ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(Units.formatDuration((run.elapsedMs / 1000).toInt()), style = Numerals.body)
        Spacer(Modifier.weight(1f))
        if (run.hasKnownEnd) {
            Text(stringResource(R.string.run_remaining) + " ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Units.formatDuration(run.totalRemainingSec), style = Numerals.body)
        }
    }
}

/** Where the runner is in the plan, in seconds along the belt. Open segments advance up to their drawn width. */
private fun planPositionSec(run: WorkoutRunState.Active): Float {
    val start = run.plan.startOffsets[run.index].toFloat()
    return if (run.current.open) {
        start + (run.segmentElapsedMs / 1000f).coerceAtMost(run.current.durationSec.toFloat())
    } else {
        start + run.current.durationSec * run.segmentProgress
    }
}

@Composable
private fun intervalLabel(run: WorkoutRunState.Active): String = when (run.current.kind) {
    SegmentKind.WARMUP -> stringResource(R.string.segment_warmup)
    SegmentKind.COOLDOWN -> stringResource(R.string.segment_cooldown)
    SegmentKind.INTERVAL -> stringResource(R.string.interval_of, run.current.intervalNumber ?: 0, run.plan.intervalCount)
}

@Composable
private fun whereLabel(run: WorkoutRunState.Active): String {
    val name = if (run.phase == RunPhase.PAUSED) stringResource(R.string.run_paused) else segmentTitle(run.current)
    return if (run.current.kind == SegmentKind.INTERVAL && run.current.name != null) "${intervalLabel(run)}, $name" else name
}

/** The number the ring and glanceable view lead with: time left, distance left, or time elapsed for an open segment. */
@Composable
private fun bigCountdown(run: WorkoutRunState.Active, imperial: Boolean): Pair<String, String> = when (run.current.ends) {
    SegmentEnd.TIME -> Units.formatDuration(run.segmentRemainingSec) to stringResource(R.string.left_in_interval)
    SegmentEnd.DISTANCE -> Units.formatDistance(run.segmentRemainingMeters?.roundToInt(), imperial) to
        stringResource(R.string.distance_left, distanceUnitLabel(imperial))
    SegmentEnd.OPEN -> Units.formatDuration((run.segmentElapsedMs / 1000).toInt()) to stringResource(R.string.elapsed_label)
}

@Composable
private fun IntervalRing(run: WorkoutRunState.Active, imperial: Boolean, modifier: Modifier) {
    val (big, caption) = bigCountdown(run, imperial)
    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        ProgressRing(run.segmentProgress, Modifier.fillMaxSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(intervalLabel(run), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AnimatedContent(big, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "remaining") {
                Text(it, style = Numerals.ring, maxLines = 1)
            }
            Text(
                if (run.phase == RunPhase.PAUSED) stringResource(R.string.run_paused) else segmentTitle(run.current),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (run.current.ends != SegmentEnd.TIME) {
                Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SpeedTile(state: RunUiState, run: WorkoutRunState.Active, locked: Boolean, a: RunActions, modifier: Modifier, compact: Boolean = false) {
    val imperial = state.imperial
    val unit = speedUnitLabel(imperial)
    TargetTile(
        label = stringResource(R.string.metric_speed),
        measure = Measure.SPEED,
        value = Units.formatSpeed(run.targetSpeedKmh, imperial),
        unit = unit,
        planned = if (run.speedOverrideKmh != null) Units.formatSpeed(run.current.speedKmh, imperial) else null,
        enabled = !locked && run.phase != RunPhase.COUNTDOWN,
        onStep = a.speedStep,
        chips = state.shortcuts.speeds(imperial),
        current = Units.speedToDisplay(run.targetSpeedKmh, imperial),
        onPick = a.speedPick,
        describe = { stringResource(R.string.set_speed_to, it, unit) },
        compact = compact,
        modifier = modifier,
    )
}

@Composable
private fun InclineTile(state: RunUiState, run: WorkoutRunState.Active, locked: Boolean, a: RunActions, modifier: Modifier, compact: Boolean = false) {
    TargetTile(
        label = stringResource(R.string.metric_incline),
        measure = Measure.INCLINE,
        value = Units.formatIncline(run.targetInclinePercent),
        unit = stringResource(R.string.unit_percent),
        planned = if (run.inclineOverridePercent != null) WorkoutFormat.incline(run.current.inclinePercent) else null,
        enabled = !locked && run.phase != RunPhase.COUNTDOWN,
        onStep = a.inclineStep,
        chips = state.shortcuts.inclines,
        current = run.targetInclinePercent,
        onPick = a.inclinePick,
        describe = { stringResource(R.string.set_incline_to, it) },
        compact = compact,
        modifier = modifier,
    )
}

/** Target value in its meaning color, "Planned x" when changed, − / +, and shortcut chips. */
@Composable
private fun TargetTile(
    label: String,
    measure: Measure,
    value: String,
    unit: String,
    planned: String?,
    enabled: Boolean,
    onStep: (Int) -> Unit,
    chips: List<Double>,
    current: Double,
    onPick: (Double) -> Unit,
    describe: @Composable (String) -> String,
    compact: Boolean,
    modifier: Modifier,
) {
    val color = if (measure == Measure.SPEED) Ftms.colors.speed else Ftms.colors.incline
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium, modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleSmall, color = color)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(value, style = if (compact) Numerals.headline.copy(fontSize = 34.sp) else Numerals.headline, color = color)
                        Text(
                            unit,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 3.dp, bottom = 6.dp),
                        )
                    }
                    Text(
                        planned?.let { stringResource(R.string.planned_value, it) } ?: stringResource(R.string.as_planned),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (compact) {
                    StepButton(false, measure, label, { onStep(-1) }, enabled = enabled, size = 48.dp)
                    Spacer(Modifier.width(6.dp))
                    StepButton(true, measure, label, { onStep(1) }, enabled = enabled, size = 48.dp)
                }
            }
            if (!compact) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    StepButton(false, measure, label, { onStep(-1) }, enabled = enabled, size = 52.dp)
                    StepButton(true, measure, label, { onStep(1) }, enabled = enabled, size = 52.dp)
                }
            }
            ShortcutChips(
                measure, chips, current, onPick, describe,
                modifier = Modifier.padding(top = 8.dp),
                enabled = enabled,
                columns = if (compact) 4 else 2,
            )
        }
    }
}

@Composable
private fun ResetRow(locked: Boolean, a: RunActions) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.adjusted_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = a.resetToPlan, enabled = !locked) {
            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.reset_to_plan), modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun UpNextLine(run: WorkoutRunState.Active, imperial: Boolean, modifier: Modifier, center: Boolean = false) {
    val next = run.next
    Text(
        if (next == null) stringResource(R.string.last_interval)
        else stringResource(R.string.up_next_line, "${segmentTitle(next)}, ${segmentSummary(next, imperial)}"),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = modifier,
    )
}

@Composable
private fun LiveStats(state: RunUiState, run: WorkoutRunState.Active, modifier: Modifier) {
    val imperial = state.imperial
    val data = state.treadmill.data
    Row(modifier.fillMaxWidth()) {
        MetricValue(stringResource(R.string.metric_distance), Units.formatDistance(run.distanceMeters.toInt(), imperial), distanceUnitLabel(imperial), Modifier.weight(1f))
        MetricValue(
            stringResource(R.string.metric_pace),
            Units.formatPace(data.speedKmh, imperial),
            stringResource(if (imperial) R.string.unit_min_per_mi else R.string.unit_min_per_km),
            Modifier.weight(1f),
        )
        run.kcal?.let { MetricValue(stringResource(R.string.metric_calories), it.toString(), stringResource(R.string.unit_kcal), Modifier.weight(1f)) }
        data.heartRateBpm?.let {
            MetricValue(stringResource(R.string.metric_heart_rate), it.toString(), stringResource(R.string.unit_bpm), Modifier.weight(1f))
        }
    }
}

/** One segment per interval: done, current, ahead. */
@Composable
private fun SegmentBar(run: WorkoutRunState.Active, modifier: Modifier) {
    val done = MaterialTheme.colorScheme.onSurfaceVariant
    val current = MaterialTheme.colorScheme.onSurface
    val ahead = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val total = run.plan.totalSec.toFloat()
        val gap = 3.dp.toPx()
        var x = 0f
        run.plan.segments.forEachIndexed { i, s ->
            val w = size.width * s.durationSec / total
            drawRoundRect(
                when {
                    i < run.index -> done
                    i == run.index -> current
                    else -> ahead
                },
                Offset(x, 0f),
                Size((w - gap).coerceAtLeast(1f), size.height),
                androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            )
            x += w
        }
    }
}

@Composable
private fun RunButtons(run: WorkoutRunState.Active, connected: Boolean, locked: Boolean, a: RunActions, modifier: Modifier, small: Boolean = false) {
    val enabled = !locked && run.phase != RunPhase.COUNTDOWN
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Top,
    ) {
        LabeledRound(stringResource(R.string.stop_workout)) {
            RoundIcon(Icons.Filled.Stop, stringResource(R.string.end_workout), a.end, enabled = !locked, stop = true, size = if (small) 56.dp else 64.dp)
        }
        val paused = run.phase == RunPhase.PAUSED
        LabeledRound(stringResource(if (paused) R.string.resume else R.string.pause)) {
            PauseButton(run, connected, a, Modifier.size(if (small) 68.dp else 84.dp), big = false)
        }
        LabeledRound(stringResource(R.string.skip)) {
            RoundIcon(Icons.Filled.SkipNext, stringResource(R.string.skip_interval), a.skip, enabled, size = if (small) 56.dp else 64.dp)
        }
    }
}

@Composable
private fun LabeledRound(label: String, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        content()
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Pause stays usable while locked: it's the one control that must always work. */
@Composable
private fun PauseButton(run: WorkoutRunState.Active, connected: Boolean, a: RunActions, modifier: Modifier, big: Boolean) {
    val haptics = LocalHapticFeedback.current
    val paused = run.phase == RunPhase.PAUSED
    Button(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            if (paused) a.resume() else a.pause()
        },
        enabled = run.phase != RunPhase.COUNTDOWN && (!paused || connected),
        shape = if (big) PrimaryButtonShape else CircleShape,
        contentPadding = ButtonDefaults.TextButtonContentPadding,
        modifier = modifier,
    ) {
        Icon(
            if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
            contentDescription = if (big) null else stringResource(if (paused) R.string.resume else R.string.pause),
            modifier = Modifier.size(if (big) 32.dp else 36.dp),
        )
        if (big) {
            Spacer(Modifier.width(12.dp))
            Text(stringResource(if (paused) R.string.resume else R.string.pause), style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun RoundIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    stop: Boolean = false,
    size: Dp = 56.dp,
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = if (stop) {
            IconButtonDefaults.filledIconButtonColors(containerColor = Ftms.colors.stop, contentColor = Ftms.colors.onStop)
        } else {
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
        },
        modifier = Modifier.size(size),
    ) { Icon(icon, label) }
}

@Composable
private fun CountdownOverlay(seconds: Int) {
    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), modifier = Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.get_ready), style = MaterialTheme.typography.headlineSmall)
                AnimatedContent(seconds, transitionSpec = { (scaleIn() + fadeIn()) togetherWith fadeOut() }, label = "countdown") {
                    Text(
                        // 0 = countdown done, waiting for the treadmill's belt to start.
                        if (it > 0) it.toString() else stringResource(R.string.countdown_go),
                        style = Numerals.hero.copy(fontSize = 140.sp, lineHeight = 140.sp),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
            }
        }
    }
}

private const val IDLE_GRACE_MS = 1_500L
private const val UNLOCK_HOLD_MS = 1_000
