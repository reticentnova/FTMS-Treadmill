package com.example.ftmstreadmill.ui.control

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ble.AndroidBleClient
import com.example.ftmstreadmill.data.ConnectionState
import com.example.ftmstreadmill.ui.common.Measure
import com.example.ftmstreadmill.ui.common.MetricValue
import com.example.ftmstreadmill.ui.common.Readout
import com.example.ftmstreadmill.ui.common.SPLASH_MS
import com.example.ftmstreadmill.ui.common.SettingsAction
import com.example.ftmstreadmill.ui.common.ShortcutChips
import com.example.ftmstreadmill.ui.common.StopBeltButton
import com.example.ftmstreadmill.ui.common.TargetStepper
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.ui.common.WorkoutFormat
import com.example.ftmstreadmill.ui.common.distanceUnitLabel
import com.example.ftmstreadmill.ui.common.rememberEntrance
import com.example.ftmstreadmill.ui.common.speedUnitLabel
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.PrimaryButtonShape
import com.example.ftmstreadmill.workout.WorkoutRunState
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.example.ftmstreadmill.ui.programs.StartOutcome
import com.example.ftmstreadmill.ui.common.rememberNotificationPermission

/**
 * The Treadmill tab. Connected: speed and incline readouts, the metrics the treadmill reports, steppers with
 * shortcut chips, and a large Stop belt. Not connected: one card with what to do next.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlScreen(
    onOpenSettings: () -> Unit,
    onBrowseWorkouts: () -> Unit,
    onOpenRun: () -> Unit,
    viewModel: ControlViewModel = hiltViewModel(),
    justRun: JustRunViewModel = hiltViewModel(),
    todayViewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val today by todayViewModel.uiState.collectAsStateWithLifecycle()
    // This tab stays underneath the others, so it only ever opens with the app.
    val entrance = rememberEntrance(ready = today.program != null, delayMs = SPLASH_MS)
    val firstNumbers = rememberFirstNumbers(state.connection, state.treadmill.data.speedKmh)
    var moveItemId by rememberSaveable { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    val runState by justRun.runState.collectAsStateWithLifecycle()
    var showJustRun by rememberSaveable { mutableStateOf(false) }
    val justRunName = stringResource(R.string.just_run)
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var statusOpen by rememberSaveable { mutableStateOf(false) }

    // Permissions are re-checked on every resume because the user can revoke them in Settings.
    // Seeded with the real check so the permission screen doesn't flash when the tab is re-entered.
    val checkPermissions = {
        AndroidBleClient.REQUIRED_PERMISSIONS.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
    var hasPermissions by remember { mutableStateOf(checkPermissions()) }
    val notifications = rememberNotificationPermission()
    val hasNotifications = notifications.granted
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        hasPermissions = checkPermissions()
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasPermissions = AndroidBleClient.REQUIRED_PERMISSIONS.all { result[it] == true }
    }
    val enableBluetoothLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    /** Asks for notifications once, on the first Connect after Bluetooth is allowed. */
    val askNotificationsOnce = {
        if (!hasNotifications && !askedNotifications && !state.settings.notificationPromptDismissed &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            askedNotifications = true
            notifications.request()
        }
    }

    LaunchedEffect(hasPermissions) {
        if (hasPermissions) viewModel.onPermissionsGranted()
    }

    val messages = messageStrings()
    LaunchedEffect(viewModel) {
        viewModel.messages.collectLatest { snackbarHostState.showSnackbar(messages(it)) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_treadmill)) },
                actions = { SettingsAction(onOpenSettings) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!hasPermissions) {
                    FindTreadmill(
                        onGrant = { permissionLauncher.launch(AndroidBleClient.REQUIRED_PERMISSIONS) },
                        onOpenSettings = {
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                            )
                        },
                    )
                    return@Column
                }

                if (state.showSafetyWarning) SafetyWarningCard(onDismiss = viewModel::dismissSafetyWarning)

                if (today.visible) {
                    val connectingText = stringResource(R.string.program_connecting)
                    TodayCard(
                        state = today,
                        onStart = { item ->
                            when (todayViewModel.start(item)) {
                                StartOutcome.STARTED, StartOutcome.BUSY -> onOpenRun()
                                StartOutcome.NOT_CONNECTED -> scope.launch {
                                    askNotificationsOnce()
                                    if (todayViewModel.connect()) snackbarHostState.showSnackbar(connectingText) else showPicker = true
                                }
                            }
                        },
                        onNotToday = { moveItemId = it.id },
                        onRunEarly = { todayViewModel.move(it, today.today) },
                        onDismissFinish = { todayViewModel.dismissFinish(it.id) },
                        entrance = entrance,
                    )
                }

                val connection = state.connection
                if (connection is ConnectionState.Ready) {
                    StatusRow(
                        name = connection.device.name ?: stringResource(R.string.unknown_device),
                        label = if (connection.hasControl) null else stringResource(R.string.state_connected_no_control),
                        open = statusOpen,
                        onToggle = { statusOpen = !statusOpen },
                        state = state,
                        onDisconnect = viewModel::disconnect,
                        onChooseAnother = { showPicker = true },
                    )
                } else {
                    ConnectionCard(
                        state = state,
                        // The Today card's Start also connects, so it stays the one main button.
                        prominent = !today.visible || today.finished != null,
                        onConnect = {
                            askNotificationsOnce()
                            if (state.settings.lastDevice != null) viewModel.reconnectLast() else showPicker = true
                        },
                        onChooseDevice = {
                            askNotificationsOnce()
                            showPicker = true
                        },
                        onCancel = viewModel::disconnect,
                        onEnableBluetooth = { enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                    )
                }

                if (!hasNotifications && askedNotifications.not() && !state.settings.notificationPromptDismissed &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && state.settings.lastDevice != null
                ) {
                    NotificationCard(
                        onAllow = {
                            askedNotifications = true
                            notifications.request()
                        },
                        onNotNow = viewModel::dismissNotificationPrompt,
                    )
                }

                if (state.isReady) {
                    ConnectedContent(
                        state = state,
                        firstNumbers = firstNumbers,
                        onSpeedStep = viewModel::adjustSpeed,
                        onSpeedPick = { viewModel.setSpeed(it) },
                        onInclineStep = viewModel::adjustIncline,
                        onInclinePick = viewModel::setIncline,
                        running = (runState as? WorkoutRunState.Active)?.workout?.name,
                        onJustRun = { showJustRun = true },
                        onOpenRun = onOpenRun,
                        onResume = viewModel::start,
                        onPause = viewModel::pause,
                        onStop = viewModel::stop,
                    )
                } else {
                    DisconnectedContent(state.settings.useImperialUnits, firstNumbers, onBrowseWorkouts = onBrowseWorkouts)
                }
            }
        }
    }

    if (showJustRun) {
        JustRunSheet(
            imperial = state.settings.useImperialUnits,
            speedKmh = state.displayedSpeedTargetKmh?.takeIf { it > 0 } ?: (2 * 1.609344),
            inclinePercent = state.displayedInclineTargetPercent ?: 0.0,
            onStart = { goal ->
                showJustRun = false
                val imperial = state.settings.useImperialUnits
                if (justRun.start(justRunName, imperial, state.displayedSpeedTargetKmh ?: 0.0, state.displayedInclineTargetPercent ?: 0.0, goal)) {
                    onOpenRun()
                }
            },
            onDismiss = { showJustRun = false },
        )
    }

    val moveItem = moveItemId?.let { id -> today.program?.items?.firstOrNull { it.id == id } }
    if (moveItem != null) {
        MoveRunSheet(
            item = moveItem,
            today = today.today,
            onMove = { date ->
                moveItemId = null
                todayViewModel.move(moveItem, date)
            },
            onDismiss = { moveItemId = null },
        )
    }

    if (showPicker && hasPermissions) {
        DevicePickerSheet(
            scan = state.scan,
            lastUsedAddress = state.settings.lastDevice?.address,
            onStartScan = viewModel::startScan,
            onStopScan = viewModel::stopScan,
            onSelect = {
                showPicker = false
                statusOpen = false
                viewModel.connect(it)
            },
            onDismiss = {
                viewModel.stopScan()
                showPicker = false
            },
        )
    }
}

@Composable
private fun FindTreadmill(onGrant: () -> Unit, onOpenSettings: () -> Unit) {
    Column(Modifier.padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.find_treadmill_title), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.find_treadmill_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        Button(onClick = onGrant, shape = PrimaryButtonShape, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Icon(Icons.Filled.Bluetooth, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.allow_nearby_devices), style = MaterialTheme.typography.titleMedium)
        }
        TextButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_app_settings)) }
    }
}

@Composable
private fun SafetyWarningCard(onDismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.safety_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.safety_body))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.dismiss)) }
        }
    }
}

/** Connected: one compact row. It expands for Disconnect and Choose another. */
@Composable
private fun StatusRow(
    name: String,
    label: String?,
    open: Boolean,
    onToggle: () -> Unit,
    state: ControlUiState,
    onDisconnect: () -> Unit,
    onChooseAnother: () -> Unit,
) {
    val imperial = state.settings.useImperialUnits
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .heightIn(min = 52.dp)
                    .padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape))
                Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 12.dp))
                Text(
                    label ?: stringResource(R.string.status_connected_suffix),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp).weight(1f),
                    maxLines = 1,
                )
                Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
            }
            AnimatedVisibility(open) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(
                            stringResource(
                                R.string.settings_speed_range,
                                Units.formatSpeed(state.treadmill.speedRange.min, imperial),
                                Units.formatSpeed(state.treadmill.speedRange.max, imperial),
                                speedUnitLabel(imperial),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(R.string.settings_incline_range, WorkoutFormat.incline(state.treadmill.inclineRange.max)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onDisconnect, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.disconnect)) }
                        OutlinedButton(onClick = onChooseAnother, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.choose_another)) }
                    }
                }
            }
        }
    }
}

/** Not connected (or connecting): the status, the last-used treadmill and what to do. */
@Composable
private fun ConnectionCard(
    state: ControlUiState,
    prominent: Boolean,
    onConnect: () -> Unit,
    onChooseDevice: () -> Unit,
    onCancel: () -> Unit,
    onEnableBluetooth: () -> Unit,
) {
    val connection = state.connection
    val busy = connection.isConnecting
    val lastName = state.settings.lastDevice?.let { it.name ?: stringResource(R.string.unknown_device) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ConnectionDot(connecting = busy)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(connectionLabel(connection), style = MaterialTheme.typography.titleMedium)
                    if (lastName != null) {
                        Text(
                            stringResource(R.string.last_used, lastName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    connection is ConnectionState.BluetoothOff -> {
                        Button(onClick = onEnableBluetooth, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.turn_on_bluetooth)) }
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                    }
                    busy -> OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                    else -> {
                        val label = stringResource(if (connection is ConnectionState.Failed) R.string.retry else R.string.connect)
                        if (prominent) {
                            Button(onClick = onConnect, modifier = Modifier.weight(1f)) { Text(label) }
                        } else {
                            FilledTonalButton(onClick = onConnect, modifier = Modifier.weight(1f)) { Text(label) }
                        }
                        OutlinedButton(onClick = onChooseDevice, modifier = Modifier.weight(1f)) {
                            Text(stringResource(if (lastName != null) R.string.choose_another else R.string.choose_device), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationCard(onAllow: () -> Unit, onNotNow: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Notifications, contentDescription = null)
                Column {
                    Text(stringResource(R.string.notif_card_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.notif_card_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.align(Alignment.End).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onNotNow) { Text(stringResource(R.string.not_now)) }
                OutlinedButton(onClick = onAllow) { Text(stringResource(R.string.allow)) }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.DisconnectedContent(imperial: Boolean, firstNumbers: FirstNumbers, onBrowseWorkouts: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Readout(
            stringResource(R.string.metric_speed), "–", speedUnitLabel(imperial), Ftms.colors.speed.copy(alpha = DASH_ALPHA), Modifier.weight(1f),
            onNumberLayout = firstNumbers.speed::onTextLayout,
        )
        Readout(
            stringResource(R.string.metric_incline), "–", stringResource(R.string.unit_percent), Ftms.colors.incline.copy(alpha = DASH_ALPHA), Modifier.weight(1f),
            onNumberLayout = firstNumbers.incline::onTextLayout,
        )
    }
    Text(
        stringResource(R.string.control_empty),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
    )
    TextButton(onClick = onBrowseWorkouts, modifier = Modifier.align(Alignment.CenterHorizontally)) {
        Text(stringResource(R.string.browse_workouts))
    }
}

@Composable
private fun ConnectedContent(
    state: ControlUiState,
    firstNumbers: FirstNumbers,
    onSpeedStep: (Int) -> Unit,
    onSpeedPick: (Double) -> Unit,
    onInclineStep: (Int) -> Unit,
    onInclinePick: (Double) -> Unit,
    running: String?,
    onJustRun: () -> Unit,
    onOpenRun: () -> Unit,
    onResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
) {
    val imperial = state.settings.useImperialUnits
    val data = state.treadmill.data
    val moving = state.treadmill.isBeltMoving
    val speedLabel = stringResource(R.string.metric_speed)
    val inclineLabel = stringResource(R.string.metric_incline)
    val speedUnit = speedUnitLabel(imperial)

    // Only for the moment the dashes make way, and never on a moving belt; the numbers themselves are always the latest.
    val speedRoll = if (moving) Modifier else firstNumbers.speed.run { Modifier.rolling(Ftms.colors.speed.copy(alpha = DASH_ALPHA)) }
    val inclineRoll = if (moving) Modifier else firstNumbers.incline.run { Modifier.rolling(Ftms.colors.incline.copy(alpha = DASH_ALPHA)) }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Readout(speedLabel, Units.formatSpeed(data.speedKmh ?: 0.0, imperial), speedUnit, Ftms.colors.speed, Modifier.weight(1f), numberModifier = speedRoll)
        Readout(inclineLabel, Units.formatIncline(data.inclinePercent ?: 0.0), stringResource(R.string.unit_percent), Ftms.colors.incline, Modifier.weight(1f), numberModifier = inclineRoll)
    }

    // Only what this treadmill reports.
    val metrics = buildList {
        data.totalDistanceMeters?.let {
            add(Triple(stringResource(R.string.metric_distance), Units.formatDistance(it, imperial), distanceUnitLabel(imperial)))
        }
        data.elapsedTimeSeconds?.let { add(Triple(stringResource(R.string.metric_time), Units.formatDuration(it), "")) }
        if (data.speedKmh != null) {
            add(
                Triple(
                    stringResource(R.string.metric_pace),
                    Units.formatPace(data.speedKmh, imperial),
                    stringResource(if (imperial) R.string.unit_min_per_mi else R.string.unit_min_per_km),
                ),
            )
        }
        data.totalEnergyKcal?.let { add(Triple(stringResource(R.string.metric_calories), it.toString(), stringResource(R.string.unit_kcal))) }
        data.heartRateBpm?.let { add(Triple(stringResource(R.string.metric_heart_rate), it.toString(), stringResource(R.string.unit_bpm))) }
    }
    metrics.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            row.forEach { (label, value, unit) -> MetricValue(label, value, unit, Modifier.weight(1f)) }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    ControlBlock(speedLabel, Ftms.colors.speed) {
        TargetStepper(
            Measure.SPEED, speedLabel,
            Units.formatSpeed(state.displayedSpeedTargetKmh ?: 0.0, imperial), speedUnit,
            onStep = onSpeedStep,
        )
        ShortcutChips(
            Measure.SPEED,
            values = state.settings.shortcuts.speeds(imperial),
            current = state.displayedSpeedTargetKmh?.let { Units.speedToDisplay(it, imperial) },
            onPick = { onSpeedPick(Units.speedFromDisplay(it, imperial)) },
            describe = { stringResource(R.string.set_speed_to, it, speedUnit) },
            modifier = Modifier.padding(top = 10.dp),
        )
    }
    ControlBlock(inclineLabel, Ftms.colors.incline) {
        TargetStepper(
            Measure.INCLINE, inclineLabel,
            Units.formatIncline(state.displayedInclineTargetPercent ?: 0.0), stringResource(R.string.unit_percent),
            onStep = onInclineStep,
        )
        ShortcutChips(
            Measure.INCLINE,
            values = state.settings.shortcuts.inclines,
            current = state.displayedInclineTargetPercent,
            onPick = onInclinePick,
            describe = { stringResource(R.string.set_incline_to, it) },
            modifier = Modifier.padding(top = 10.dp),
        )
    }

    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // The primary action records a run: start one, or go back to the one in progress.
        Button(
            onClick = if (running != null) onOpenRun else onJustRun,
            shape = PrimaryButtonShape,
            colors = ButtonDefaults.buttonColors(),
            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(
                if (running != null) stringResource(R.string.open_running, running) else stringResource(R.string.just_run),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
        }
        // Pause and resume the belt itself, outside any workout.
        FilledTonalButton(
            onClick = if (moving) onPause else onResume,
            shape = PrimaryButtonShape,
            modifier = Modifier.heightIn(min = 56.dp),
        ) {
            Icon(if (moving) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(if (moving) R.string.pause else R.string.resume), style = MaterialTheme.typography.titleMedium)
        }
    }
    StopBeltButton(beltMoving = moving, onClick = onStop)
}

@Composable
private fun ControlBlock(title: String, color: androidx.compose.ui.graphics.Color, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.target), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
    }
}

@Composable
private fun connectionLabel(state: ConnectionState): String = when (state) {
    ConnectionState.Idle -> stringResource(R.string.state_idle)
    is ConnectionState.BluetoothOff -> stringResource(R.string.state_bluetooth_off)
    is ConnectionState.Connecting ->
        if (state.attempt > 1) stringResource(R.string.state_connecting_attempt, state.attempt) else stringResource(R.string.state_connecting)
    is ConnectionState.Initializing -> stringResource(R.string.state_initializing)
    is ConnectionState.Ready ->
        stringResource(if (state.hasControl) R.string.state_connected else R.string.state_connected_no_control)
    is ConnectionState.Reconnecting ->
        stringResource(R.string.state_reconnecting_in, (state.delayMs / 1000).toInt().coerceAtLeast(1), state.attempt)
    is ConnectionState.Failed -> stringResource(R.string.state_failed, bleErrorText(state.error))
}
