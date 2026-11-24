package com.example.ftmstreadmill.ui.control

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.data.DeviceInfo
import com.example.ftmstreadmill.ui.theme.Ftms

/** Nearby FTMS treadmills, the last-used one first, with signal bars instead of dBm. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicePickerSheet(
    scan: ScanUiState,
    lastUsedAddress: String?,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSelect: (DeviceInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    // Scan only while the sheet is visible.
    DisposableEffect(Unit) {
        onStartScan()
        onDispose(onStopScan)
    }
    val devices = scan.devices.sortedByDescending { it.address == lastUsedAddress }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.picker_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                if (scan.isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    TextButton(onClick = onStartScan) { Text(stringResource(R.string.picker_scan_again)) }
                }
            }
            when {
                devices.isEmpty() && scan.isScanning -> Text(
                    stringResource(R.string.picker_scanning),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
                devices.isEmpty() -> Text(stringResource(R.string.picker_empty), modifier = Modifier.padding(vertical = 16.dp))
                else -> LazyColumn(Modifier.padding(top = 8.dp)) {
                    items(devices, key = { it.address }) { device ->
                        val lastUsed = device.address == lastUsedAddress
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .clickable { onSelect(DeviceInfo(device.address, device.name)) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Icon(Icons.Outlined.Speed, contentDescription = null)
                            Column(Modifier.weight(1f)) {
                                Text(device.name ?: stringResource(R.string.unknown_device), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (lastUsed) stringResource(R.string.picker_last_used, device.address) else device.address,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            SignalBars(signalLevel(device.rssi))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
            Text(
                stringResource(R.string.picker_tip),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

/** 0 to 4 bars from a received signal strength in dBm. */
internal fun signalLevel(rssi: Int): Int = when {
    rssi >= -60 -> 4
    rssi >= -70 -> 3
    rssi >= -80 -> 2
    rssi >= -90 -> 1
    else -> 0
}

@Composable
private fun SignalBars(level: Int) {
    val on = Ftms.colors.speed
    val off = MaterialTheme.colorScheme.outlineVariant
    val label = stringResource(R.string.signal_strength, level)
    Canvas(Modifier.size(width = 24.dp, height = 18.dp).semantics { contentDescription = label }) {
        val w = size.width / 4 - 2.dp.toPx()
        repeat(4) { k ->
            val h = size.height * (k + 1) / 4
            drawRoundRect(
                if (k < level) on else off,
                Offset(k * (w + 2.dp.toPx()), size.height - h),
                Size(w, h),
                CornerRadius(1.dp.toPx()),
            )
        }
    }
}
