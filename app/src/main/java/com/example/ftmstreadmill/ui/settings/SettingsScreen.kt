package com.example.ftmstreadmill.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.SegmentedToggle
import com.example.ftmstreadmill.data.ConnectionState
import com.example.ftmstreadmill.data.DarkMode
import com.example.ftmstreadmill.data.DeviceInfo
import com.example.ftmstreadmill.data.SegmentDefaults
import com.example.ftmstreadmill.data.Settings
import com.example.ftmstreadmill.data.SettingsRepository
import com.example.ftmstreadmill.data.ThemeColors
import com.example.ftmstreadmill.data.TreadmillController
import com.example.ftmstreadmill.data.TreadmillState
import com.example.ftmstreadmill.health.HealthConnectAvailability
import com.example.ftmstreadmill.health.HealthConnectExporter
import com.example.ftmstreadmill.ui.common.DurationEditDialog
import com.example.ftmstreadmill.ui.common.Measure
import com.example.ftmstreadmill.ui.common.NumberEditDialog
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.ui.common.ValueStepper
import com.example.ftmstreadmill.ui.common.WorkoutFormat
import com.example.ftmstreadmill.ui.common.openHealthConnectInstall
import com.example.ftmstreadmill.ui.common.speedUnitLabel
import com.example.ftmstreadmill.ui.editor.durationStep
import com.example.ftmstreadmill.ui.editor.round1
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.Numerals
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val exporter: HealthConnectExporter,
    private val controller: TreadmillController,
    private val backup: com.example.ftmstreadmill.data.BackupManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {
    val settings: StateFlow<Settings> = repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())
    val connection: StateFlow<ConnectionState> = controller.connectionState
    val treadmill: StateFlow<TreadmillState> = controller.treadmillState

    val healthConnectAvailability: HealthConnectAvailability get() = exporter.availability

    suspend fun hasHealthConnectPermissions() = exporter.hasPermissions()

    fun setImperial(value: Boolean) = launch { repository.setUseImperialUnits(value) }
    fun setAutoReconnect(value: Boolean) = launch { repository.setAutoReconnect(value) }
    fun setCueSound(value: Boolean) = launch { repository.setCueSound(value) }
    fun setCueVoice(value: Boolean) = launch { repository.setCueVoice(value) }
    fun setCueVibrate(value: Boolean) = launch { repository.setCueVibrate(value) }
    fun setAutoExport(value: Boolean) = launch { repository.setHealthConnectAutoExport(value) }
    fun setWarmup(value: SegmentDefaults) = launch { repository.setWarmupDefaults(value.sanitized()) }
    fun setCooldown(value: SegmentDefaults) = launch { repository.setCooldownDefaults(value.sanitized()) }
    fun setDarkMode(value: DarkMode) = launch { repository.setDarkMode(value) }
    fun setThemePreset(id: String) = launch { repository.setThemePreset(id) }
    fun setCustomTheme(value: ThemeColors) = launch { repository.setCustomThemeColors(value) }
    fun setSpeedShortcuts(imperial: Boolean, values: List<Double>) = launch { repository.setSpeedShortcuts(imperial, values) }
    fun setInclineShortcuts(values: List<Double>) = launch { repository.setInclineShortcuts(values) }
    fun setWeeklyGoal(value: Int) = launch { repository.setWeeklyGoal(value) }
    fun setProgramReminders(value: Boolean) = launch { repository.setProgramReminders(value) }

    /** Writes everything to [uri]. */
    suspend fun backUp(uri: android.net.Uri): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val text = backup.export()
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } != null
        } catch (e: java.io.IOException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    /** Adds what's missing from the backup at [uri]; null if the file couldn't be read. */
    suspend fun restore(uri: android.net.Uri): com.example.ftmstreadmill.data.RestoreResult? = try {
        val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }
        text?.let { backup.restore(it) }
    } catch (e: com.example.ftmstreadmill.workout.io.WorkoutFormatException) {
        null
    } catch (e: java.io.IOException) {
        null
    } catch (e: SecurityException) {
        null
    }

    /** Disconnects and forgets the saved treadmill; [restore] puts it back for Undo. */
    fun forget() {
        if (connection.value !is ConnectionState.Idle) controller.disconnect()
        launch { repository.clearLastDevice() }
    }

    fun restore(device: DeviceInfo) = launch { repository.setLastDevice(device) }

    private fun SegmentDefaults.sanitized() = copy(
        durationSec = durationSec.coerceIn(10, 3600),
        speedKmh = speedKmh.coerceIn(0.5, 20.0),
        inclinePercent = inclinePercent.coerceIn(0.0, 15.0),
    )

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

private enum class DefaultField { DURATION, SPEED, INCLINE }

/** Everything configurable, in one place, reached from the gear on every tab. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val treadmill by viewModel.treadmill.collectAsStateWithLifecycle()
    val workout = settings.workout
    val imperial = settings.useImperialUnits
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Pair<Boolean, DefaultField>?>(null) }
    var editingShortcuts by remember { mutableStateOf<Measure?>(null) }

    // Re-check on resume: the user may have granted or revoked access in Health Connect itself.
    var hcGranted by remember { mutableStateOf(false) }
    var hcCheck by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        hcCheck++
        onPauseOrDispose { }
    }
    LaunchedEffect(hcCheck) { hcGranted = viewModel.hasHealthConnectPermissions() }
    val permissionLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        hcGranted = granted.containsAll(HealthConnectExporter.PERMISSIONS)
        if (hcGranted) viewModel.setAutoExport(true)
    }
    val backupSaved = stringResource(R.string.backup_saved)
    val backupFailed = stringResource(R.string.backup_failed)
    val restoreFailed = stringResource(R.string.restore_failed)
    val res = androidx.compose.ui.platform.LocalResources.current
    val backupLauncher = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) scope.launch { snackbar.showSnackbar(if (viewModel.backUp(uri)) backupSaved else backupFailed) }
    }
    val restoreLauncher = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = viewModel.restore(uri)
                snackbar.showSnackbar(result?.let { res.getString(R.string.restored, it.workouts, it.sessions) } ?: restoreFailed)
            }
        }
    }
    val forgotText = stringResource(R.string.settings_forgot, settings.lastDevice?.name ?: stringResource(R.string.unknown_device))
    val undo = stringResource(R.string.undo)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            ) {
                Section(stringResource(R.string.settings_treadmill)) {
                    val device = settings.lastDevice
                    if (device == null) {
                        Text(
                            stringResource(R.string.settings_no_treadmill),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        val connected = connection is ConnectionState.Ready
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(connected)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(device.name ?: stringResource(R.string.unknown_device), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(if (connected) R.string.state_connected else R.string.settings_saved_not_connected),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (connected) {
                            RowDivider()
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    stringResource(R.string.settings_reported_range),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text(
                                        stringResource(
                                            R.string.settings_speed_range,
                                            Units.formatSpeed(treadmill.speedRange.min, imperial),
                                            Units.formatSpeed(treadmill.speedRange.max, imperial),
                                            speedUnitLabel(imperial),
                                        ),
                                        style = Numerals.body,
                                        color = Ftms.colors.speed,
                                    )
                                    Text(
                                        stringResource(R.string.settings_incline_range, WorkoutFormat.incline(treadmill.inclineRange.max)),
                                        style = Numerals.body,
                                        color = Ftms.colors.incline,
                                    )
                                }
                            }
                        }
                    }
                    RowDivider()
                    SwitchRow(
                        stringResource(R.string.settings_auto_reconnect),
                        stringResource(R.string.settings_auto_reconnect_desc),
                        settings.autoReconnect,
                        viewModel::setAutoReconnect,
                    )
                    settings.lastDevice?.let { device ->
                        RowDivider()
                        Text(
                            stringResource(R.string.settings_forget),
                            style = MaterialTheme.typography.titleSmall,
                            color = Ftms.colors.stop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    viewModel.forget()
                                    scope.launch {
                                        if (snackbar.showSnackbar(forgotText, undo, withDismissAction = true) == SnackbarResult.ActionPerformed) {
                                            viewModel.restore(device)
                                        }
                                    }
                                }
                                .heightIn(min = 56.dp)
                                .padding(16.dp),
                        )
                    }
                }

                Heading(stringResource(R.string.settings_units))
                SegmentedToggle(
                    listOf(true to stringResource(R.string.units_miles), false to stringResource(R.string.units_kilometers)),
                    imperial,
                    viewModel::setImperial,
                    Modifier.fillMaxWidth(),
                )

                Heading(stringResource(R.string.settings_appearance))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSettings(settings.theme, viewModel::setDarkMode, viewModel::setThemePreset, viewModel::setCustomTheme)
                }

                Section(stringResource(R.string.settings_shortcuts)) {
                    ShortcutRow(
                        stringResource(R.string.metric_speed), Ftms.colors.speed, settings.shortcuts.speeds(imperial),
                    ) { editingShortcuts = Measure.SPEED }
                    RowDivider()
                    ShortcutRow(
                        stringResource(R.string.metric_incline), Ftms.colors.incline, settings.shortcuts.inclines,
                    ) { editingShortcuts = Measure.INCLINE }
                }
                Text(
                    stringResource(R.string.shortcuts_speed_note, speedUnitLabel(imperial)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                )

                Section(stringResource(R.string.settings_cues)) {
                    SwitchRow(stringResource(R.string.cue_sound), stringResource(R.string.cue_sound_desc), workout.cueSound, viewModel::setCueSound)
                    RowDivider()
                    SwitchRow(stringResource(R.string.cue_voice), stringResource(R.string.cue_voice_desc), workout.cueVoice, viewModel::setCueVoice)
                    RowDivider()
                    SwitchRow(stringResource(R.string.cue_vibrate), stringResource(R.string.cue_vibrate_desc), workout.cueVibrate, viewModel::setCueVibrate)
                }

                Section(stringResource(R.string.settings_workouts)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.weekly_goal), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        com.example.ftmstreadmill.ui.common.StepButton(
                            false, Measure.NEUTRAL, stringResource(R.string.weekly_goal),
                            { viewModel.setWeeklyGoal(settings.weeklyGoal - 1) }, size = 44.dp, enabled = settings.weeklyGoal > 1,
                        )
                        Text(
                            stringResource(R.string.weekly_goal_value, settings.weeklyGoal),
                            style = Numerals.body,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.widthIn(min = 104.dp),
                        )
                        com.example.ftmstreadmill.ui.common.StepButton(
                            true, Measure.NEUTRAL, stringResource(R.string.weekly_goal),
                            { viewModel.setWeeklyGoal(settings.weeklyGoal + 1) }, size = 44.dp, enabled = settings.weeklyGoal < 14,
                        )
                    }
                }

                Section(stringResource(R.string.settings_programs)) {
                    SwitchRow(
                        stringResource(R.string.settings_program_reminders),
                        stringResource(R.string.settings_program_reminders_desc),
                        settings.programReminders,
                        viewModel::setProgramReminders,
                    )
                }

                Section(stringResource(R.string.settings_defaults)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.settings_defaults_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        DefaultsEditor(stringResource(R.string.segment_warmup), workout.warmup, imperial, viewModel::setWarmup) { editing = true to it }
                        DefaultsEditor(stringResource(R.string.segment_cooldown), workout.cooldown, imperial, viewModel::setCooldown) { editing = false to it }
                    }
                }

                Section(stringResource(R.string.health_connect)) {
                    when (viewModel.healthConnectAvailability) {
                        HealthConnectAvailability.UNAVAILABLE -> Text(
                            stringResource(R.string.hc_not_available),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                        HealthConnectAvailability.NEEDS_INSTALL_OR_UPDATE -> Column(Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.hc_needs_install), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { openHealthConnectInstall(context) }) { Text(stringResource(R.string.hc_install)) }
                        }
                        HealthConnectAvailability.AVAILABLE -> SwitchRow(
                            stringResource(R.string.hc_auto_export),
                            stringResource(if (hcGranted) R.string.hc_auto_export_desc else R.string.hc_permission_needed),
                            workout.healthConnectAutoExport && hcGranted,
                        ) { on ->
                            if (on && !hcGranted) permissionLauncher.launch(HealthConnectExporter.PERMISSIONS) else viewModel.setAutoExport(on)
                        }
                    }
                }

                Section(stringResource(R.string.settings_backup)) {
                    Text(
                        stringResource(R.string.backup_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
                    )
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.OutlinedButton(
                            onClick = {
                                val date = java.time.LocalDate.now().toString()
                                backupLauncher.launch("FTMS Treadmill backup $date.json")
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.back_up)) }
                        androidx.compose.material3.OutlinedButton(
                            onClick = { restoreLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.restore)) }
                    }
                }
            }
        }
    }

    editingShortcuts?.let { measure ->
        val speed = measure == Measure.SPEED
        ShortcutsDialog(
            title = stringResource(if (speed) R.string.edit_speed_shortcuts else R.string.edit_incline_shortcuts),
            unit = if (speed) speedUnitLabel(imperial) else stringResource(R.string.unit_percent),
            initial = if (speed) settings.shortcuts.speeds(imperial) else settings.shortcuts.inclines,
            range = if (speed) 0.5..25.0 else 0.0..15.0,
            onDismiss = { editingShortcuts = null },
            onSave = {
                if (speed) viewModel.setSpeedShortcuts(imperial, it) else viewModel.setInclineShortcuts(it)
                editingShortcuts = null
            },
        )
    }

    editing?.let { (isWarmup, field) ->
        val current = if (isWarmup) workout.warmup else workout.cooldown
        val save: (SegmentDefaults) -> Unit = if (isWarmup) viewModel::setWarmup else viewModel::setCooldown
        val close = { editing = null }
        when (field) {
            DefaultField.DURATION -> DurationEditDialog(stringResource(R.string.duration), current.durationSec, close) {
                save(current.copy(durationSec = it)); close()
            }
            DefaultField.SPEED -> NumberEditDialog(
                stringResource(R.string.metric_speed),
                Units.formatSpeed(current.speedKmh, imperial),
                speedUnitLabel(imperial),
                close,
            ) { save(current.copy(speedKmh = Units.speedFromDisplay(it, imperial))); close() }
            DefaultField.INCLINE -> NumberEditDialog(
                stringResource(R.string.metric_incline),
                WorkoutFormat.incline(current.inclinePercent),
                stringResource(R.string.unit_percent),
                close,
            ) { save(current.copy(inclinePercent = it)); close() }
        }
    }
}

@Composable
private fun DefaultsEditor(
    title: String,
    value: SegmentDefaults,
    imperial: Boolean,
    onChange: (SegmentDefaults) -> Unit,
    onEdit: (DefaultField) -> Unit,
) {
    val displaySpeed = round1(Units.speedToDisplay(value.speedKmh, imperial))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        ValueStepper(
            label = stringResource(R.string.duration),
            value = Units.formatDuration(value.durationSec),
            unit = "",
            onDecrease = { onChange(value.copy(durationSec = value.durationSec - durationStep(value.durationSec, up = false))) },
            onIncrease = { onChange(value.copy(durationSec = value.durationSec + durationStep(value.durationSec, up = true))) },
            onEdit = { onEdit(DefaultField.DURATION) },
            compact = true,
        )
        ValueStepper(
            label = stringResource(R.string.metric_speed),
            value = WorkoutFormat.number(displaySpeed),
            unit = speedUnitLabel(imperial),
            onDecrease = { onChange(value.copy(speedKmh = Units.speedFromDisplay(displaySpeed - 0.1, imperial))) },
            onIncrease = { onChange(value.copy(speedKmh = Units.speedFromDisplay(displaySpeed + 0.1, imperial))) },
            onEdit = { onEdit(DefaultField.SPEED) },
            compact = true,
        )
        ValueStepper(
            label = stringResource(R.string.metric_incline),
            value = WorkoutFormat.incline(value.inclinePercent),
            unit = stringResource(R.string.unit_percent),
            onDecrease = { onChange(value.copy(inclinePercent = value.inclinePercent - 0.5)) },
            onIncrease = { onChange(value.copy(inclinePercent = value.inclinePercent + 0.5)) },
            onEdit = { onEdit(DefaultField.INCLINE) },
            compact = true,
        )
    }
}

@Composable
internal fun Heading(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp),
    )
}

/** A heading over a card of rows, separated by [RowDivider]s. */
@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Heading(title)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(content = content)
    }
}

@Composable
internal fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun StatusDot(connected: Boolean) {
    val color = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .size(10.dp)
            .then(
                if (connected) {
                    Modifier.background(color, CircleShape)
                } else {
                    Modifier.background(MaterialTheme.colorScheme.outline, CircleShape)
                },
            ),
    )
}

@Composable
internal fun SwitchRow(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onChange(!checked) }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            description?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ShortcutRow(label: String, color: androidx.compose.ui.graphics.Color, values: List<Double>, onEdit: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.widthIn(min = 72.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            values.forEach {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(WorkoutFormat.incline(it), style = Numerals.body, modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp))
                }
            }
        }
        TextButton(onClick = onEdit) { Text(stringResource(R.string.edit)) }
    }
}

/** Four number fields; saved sorted, and only when every field holds a number in [range]. */
@Composable
private fun ShortcutsDialog(
    title: String,
    unit: String,
    initial: List<Double>,
    range: ClosedFloatingPointRange<Double>,
    onDismiss: () -> Unit,
    onSave: (List<Double>) -> Unit,
) {
    var texts by remember { mutableStateOf(initial.map { WorkoutFormat.incline(it) }) }
    val parsed = texts.map { it.replace(',', '.').toDoubleOrNull()?.takeIf { v -> v in range } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                texts.forEachIndexed { i, text ->
                    androidx.compose.material3.OutlinedTextField(
                        value = text,
                        onValueChange = { new -> texts = texts.toMutableList().also { it[i] = new.take(5) } },
                        label = { Text(stringResource(R.string.shortcut_n, i + 1)) },
                        suffix = { Text(unit) },
                        isError = parsed[i] == null,
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(parsed.filterNotNull().sorted()) }, enabled = parsed.none { it == null }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
