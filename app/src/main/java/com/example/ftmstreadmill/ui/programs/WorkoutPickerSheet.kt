package com.example.ftmstreadmill.ui.programs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.BeltProfile
import com.example.ftmstreadmill.ui.theme.Numerals
import com.example.ftmstreadmill.ui.theme.PrimaryButtonShape
import com.example.ftmstreadmill.ui.workouts.matches
import com.example.ftmstreadmill.workout.model.Workout
import com.example.ftmstreadmill.workout.model.WorkoutPlan

/**
 * Picks several workouts at once, from the user's own and the presets. Picks are numbered in the order they were
 * tapped, which is the order they are added in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutPickerSheet(library: PickerLibrary, onDismiss: () -> Unit, onAdd: (List<Pick>) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    val byKey = remember(library) {
        library.saved.associate { "s${it.id}" to Pick(it.workout, it.id) } +
            library.presets.associate { "p${it.id}" to Pick(it.workout, null) }
    }
    val saved = library.saved.filter { it.workout.matches(query) }
    val presets = library.presets.filter { it.workout.matches(query) }

    fun toggle(key: String) {
        if (!picked.remove(key)) picked += key
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).navigationBarsPadding()) {
            Text(
                stringResource(R.string.program_pick_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_workouts)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (saved.isNotEmpty()) {
                    item(key = "saved") { PickerSection(stringResource(R.string.program_pick_my_workouts)) }
                    items(saved, key = { "s${it.id}" }) { w ->
                        PickerRow(w.workout, picked.indexOf("s${w.id}") + 1, onToggle = { toggle("s${w.id}") })
                    }
                }
                if (presets.isNotEmpty()) {
                    item(key = "presets") { PickerSection(stringResource(R.string.program_pick_presets)) }
                    items(presets, key = { "p${it.id}" }) { p ->
                        PickerRow(p.workout, picked.indexOf("p${p.id}") + 1, onToggle = { toggle("p${p.id}") })
                    }
                }
                if (saved.isEmpty() && presets.isEmpty()) {
                    item(key = "none") {
                        Text(
                            stringResource(R.string.program_pick_none),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
            Button(
                onClick = { onAdd(picked.mapNotNull(byKey::get)) },
                enabled = picked.isNotEmpty(),
                shape = PrimaryButtonShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).heightIn(min = 56.dp),
            ) {
                Text(
                    if (picked.isEmpty()) stringResource(R.string.program_add_workouts)
                    else pluralStringResource(R.plurals.program_pick_add, picked.size, picked.size),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun PickerSection(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp))
}

/** [order] is the pick number, or 0 when not picked. */
@Composable
private fun PickerRow(workout: Workout, order: Int, onToggle: () -> Unit) {
    val plan = remember(workout) { runCatching { WorkoutPlan.of(workout) }.getOrNull() }
    val pickedText = stringResource(R.string.program_pick_order, order)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(value = order > 0, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { if (order > 0) stateDescription = pickedText }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PickBadge(order)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(workout.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            plan?.let {
                Text(
                    stringResource(R.string.program_minutes, (it.totalSec + 30) / 60),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        plan?.let { BeltProfile(it, Modifier.width(72.dp).height(32.dp)) }
    }
}

@Composable
private fun PickBadge(order: Int) {
    val modifier = Modifier.size(28.dp).clip(CircleShape)
    if (order > 0) {
        Box(modifier.background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            Text(order.toString(), style = Numerals.body, color = MaterialTheme.colorScheme.onPrimary)
        }
    } else {
        Box(modifier.border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
    }
}
