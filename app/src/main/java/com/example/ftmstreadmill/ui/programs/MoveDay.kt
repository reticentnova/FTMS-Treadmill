package com.example.ftmstreadmill.ui.programs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.ftmstreadmill.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Moves a run: Tomorrow in one tap, or any day from [earliest] on in a calendar. */
@Composable
fun MoveDayButtons(planned: LocalDate?, earliest: LocalDate, today: LocalDate, onMove: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val tomorrow = today.plusDays(1)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (planned != tomorrow && earliest <= tomorrow) {
            OutlinedButton(onClick = { onMove(tomorrow) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.program_tomorrow))
            }
        }
        OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.program_pick_day), modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (picking) {
        MoveDayDialog(
            planned = planned,
            earliest = earliest,
            onMove = {
                picking = false
                onMove(it)
            },
            onDismiss = { picking = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoveDayDialog(planned: LocalDate?, earliest: LocalDate, onMove: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val current = planned?.takeIf { it >= earliest }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = current?.utcMillis(),
        initialDisplayedMonthMillis = (current ?: earliest).utcMillis(),
        yearRange = earliest.year..(current ?: earliest).year + 1,
        selectableDates = remember(earliest) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= earliest.utcMillis()
                override fun isSelectableYear(year: Int) = year >= earliest.year
            }
        },
    )
    val picked = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { picked?.let(onMove) }, enabled = picked != null && picked != planned) {
                Text(stringResource(R.string.program_move_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state, modifier = Modifier.verticalScroll(rememberScrollState()), showModeToggle = false)
    }
}

/** The date picker counts days in UTC. */
private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
