package com.example.ftmstreadmill.ui.programs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.openNotificationSettings
import com.example.ftmstreadmill.ui.common.rememberNotificationPermission
import com.example.ftmstreadmill.ui.theme.Ftms
import com.example.ftmstreadmill.ui.theme.Numerals
import com.example.ftmstreadmill.workout.model.RunDays
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

val DEFAULT_RUN_DAYS = RunDays.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
const val DEFAULT_REMINDER = 18 * 60
private const val EARLIEST = 5 * 60
private const val LATEST = 22 * 60

/**
 * Run-day chips in the locale's week order, the back-to-back warning, and Remind me with a time stepper in
 * 15-minute steps. Used by the schedule sheet and the builder.
 */
@Composable
fun ScheduleFields(
    days: RunDays,
    onDays: (RunDays) -> Unit,
    remind: Boolean,
    onRemind: (Boolean) -> Unit,
    minute: Int,
    onMinute: (Int) -> Unit,
) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val first = WeekFields.of(locale).firstDayOfWeek
    val context = androidx.compose.ui.platform.LocalContext.current
    val notifications = rememberNotificationPermission { granted -> if (granted) onRemind(true) }
    val toggleRemind = {
        when {
            remind -> onRemind(false)
            notifications.granted -> onRemind(true)
            notifications.canAsk -> notifications.request()
            else -> onRemind(true)
        }
    }
    Column {
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (0L until 7L).map { first.plus(it) }.forEach { day ->
                FilterChip(
                    selected = day in days,
                    onClick = { onDays(days.toggle(day)) },
                    label = { Text(day.getDisplayName(TextStyle.NARROW, locale), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                    modifier = Modifier.weight(1f).semantics { stateDescription = day.getDisplayName(TextStyle.FULL, locale) },
                )
            }
        }
        if (days.hasBackToBack) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.padding(top = 12.dp)) {
                Row(Modifier.padding(12.dp)) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = Ftms.colors.incline)
                    Text(stringResource(R.string.program_back_to_back), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp))
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .clickable(role = Role.Switch, onClick = toggleRemind),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.program_remind_me), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.program_remind_me_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = remind, onCheckedChange = null)
        }
        if (remind && !notifications.granted) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.padding(top = 12.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(stringResource(R.string.reminder_denied), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.TextButton(onClick = { openNotificationSettings(context) }) {
                        Text(stringResource(R.string.reminder_open_settings))
                    }
                }
            }
        }
        if (remind) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.program_time), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { onMinute((minute - 15).coerceAtLeast(EARLIEST)) }) { Icon(Icons.Default.Remove, stringResource(R.string.program_earlier)) }
                Text(formatMinuteOfDay(minute), style = Numerals.title, modifier = Modifier.padding(horizontal = 8.dp))
                IconButton(onClick = { onMinute((minute + 15).coerceAtMost(LATEST)) }) { Icon(Icons.Default.Add, stringResource(R.string.program_later)) }
            }
        }
    }
}
