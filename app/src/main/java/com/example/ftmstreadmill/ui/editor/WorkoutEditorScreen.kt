package com.example.ftmstreadmill.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.SegmentedToggle
import com.example.ftmstreadmill.ui.common.distanceUnitLabel
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import com.example.ftmstreadmill.workout.model.SpeedUnit
import com.example.ftmstreadmill.workout.model.SegmentEnd
import com.example.ftmstreadmill.ui.common.DurationEditDialog
import com.example.ftmstreadmill.ui.common.NumberEditDialog
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.ui.common.ValueStepper
import com.example.ftmstreadmill.ui.common.WorkoutFormat
import com.example.ftmstreadmill.ui.common.speedUnitLabel
import com.example.ftmstreadmill.ui.nav.Route
import com.example.ftmstreadmill.ui.workouts.workoutStats
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private enum class Field { DURATION, DISTANCE, SPEED, INCLINE }

private data class EditTarget(val key: Long, val field: Field, val segment: DraftSegment)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutEditorScreen(route: Route.Editor, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val viewModel = hiltViewModel<WorkoutEditorViewModel, WorkoutEditorViewModel.Factory>(
        key = route.toString(),
        creationCallback = { it.create(route) },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    var confirmDiscard by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<EditTarget?>(null) }

    BackHandler(enabled = state.dirty) { confirmDiscard = true }

    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            notice = when (message) {
                EditorMessage.NameMissing -> resources.getString(R.string.editor_name_missing)
                EditorMessage.NeedsInterval -> resources.getString(R.string.editor_needs_interval)
                is EditorMessage.Invalid -> message.reason
            }
        }
    }
    // One message at a time: a new one replaces what's showing, and Undo comes back after it.
    val removal = state.removals.lastOrNull()
    LaunchedEffect(notice, removal?.id) {
        val text = notice
        if (text != null) {
            snackbar.showSnackbar(text, withDismissAction = true, duration = SnackbarDuration.Long)
            notice = null
        } else if (removal != null) {
            val result = snackbar.showSnackbar(
                resources.getString(if (removal.step is DraftRepeat) R.string.block_removed else R.string.interval_removed),
                actionLabel = resources.getString(R.string.undo),
                withDismissAction = true,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoRemove() else viewModel.forgetRemovals()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.new_workout else R.string.edit_workout)) },
                navigationIcon = {
                    IconButton(onClick = { if (state.dirty) confirmDiscard = true else onClose() }) {
                        Icon(Icons.Default.Close, stringResource(R.string.close))
                    }
                },
                actions = {
                    Button(
                        onClick = { viewModel.save(onSaved) },
                        enabled = !state.saving && state.draft != null,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(R.string.save)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val draft = state.draft
        if (draft == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val imperial = state.imperial
        val plan = remember(draft) { state.plan }
        val unit = speedUnitLabel(imperial)
        val listState = rememberLazyListState()
        val haptics = LocalHapticFeedback.current
        val reorderState = rememberReorderableLazyListState(listState) { from, to ->
            val fromKey = from.key as? Long ?: return@rememberReorderableLazyListState
            val toKey = to.key as? Long ?: return@rememberReorderableLazyListState
            if (viewModel.move(fromKey, toKey)) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
        var dragKey by remember { mutableStateOf<Long?>(null) }
        // Every block folds to its header while one is dragged.
        val folded = draft.steps.any { it is DraftRepeat && it.key == dragKey }
        val rows = remember(draft.steps, folded) { draft.steps.toRows(folded) }
        val places = remember { mutableStateMapOf<Long, RowPlace>() }
        // Rows glide when they change places. While one opens or closes, the rows below stay right behind it instead.
        val rowKeys = rows.map { it.key }
        val gliding = remember(rowKeys) { mutableStateOf(true) }
        LaunchedEffect(rowKeys) {
            delay(GLIDE_MS)
            gliding.value = false
        }
        fun startDrag(row: EditorRow) {
            dragKey = row.key
            viewModel.collapse()
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            if (row is EditorRow.BlockStart) {
                // Folding the blocks above must not move the dragged one off the screen.
                val offset = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == row.key }?.offset ?: return
                listState.requestScrollToItem(ROWS_BEFORE_STEPS + draft.steps.indexOfFirst { it.key == row.key }, -offset)
            }
        }
        fun stopDrag() {
            dragKey = null
            haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
        }

        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            // Pinned summary so the shape of the workout is always visible while editing.
            Surface(tonalElevation = 1.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (plan != null && plan.segments.isNotEmpty()) {
                        GlidingBelt(plan, stringResource(R.string.profile_chart_description), Modifier.fillMaxWidth().height(56.dp))
                        Text(workoutStats(plan, imperial), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(16.dp),
                // Readable line lengths on tablets and unfolded phones.
                modifier = Modifier.fillMaxSize().wrapContentWidth().widthIn(max = 640.dp),
            ) {
                item(key = "name") {
                    Column(Modifier.padding(bottom = ROW_GAP), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft.name,
                            onValueChange = viewModel::setName,
                            label = { Text(stringResource(R.string.workout_name)) },
                            isError = state.nameError,
                            supportingText = if (state.nameError) ({ Text(stringResource(R.string.editor_name_missing)) }) else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = draft.description,
                            onValueChange = viewModel::setDescription,
                            label = { Text(stringResource(R.string.workout_description)) },
                            maxLines = 3,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item(key = "warmup") {
                    BookendCard(
                        title = stringResource(R.string.segment_warmup),
                        enabled = draft.warmupEnabled,
                        onEnabledChange = viewModel::setWarmupEnabled,
                        segment = draft.warmup,
                        expanded = state.expandedKey == draft.warmup.key,
                        imperial = imperial,
                        onToggle = { viewModel.toggleExpanded(draft.warmup.key) },
                    ) {
                        SegmentFields(draft.warmup, unit, viewModel, onEdit = { field -> editing = EditTarget(draft.warmup.key, field, draft.warmup) }, allowOpen = false)
                    }
                }
                item(key = "intervals-header") {
                    Text(
                        stringResource(R.string.intervals),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp, bottom = ROW_GAP),
                    )
                }
                itemsIndexed(rows, key = { _, row -> row.key }) { i, row ->
                    val blockKey = when (row) {
                        is EditorRow.Interval -> row.blockKey
                        is EditorRow.BlockStart -> row.repeat.key.takeIf { !folded }
                        is EditorRow.BlockEnd -> row.repeat.key
                    }
                    // The dragged row leaves its place, so the row above it fills in the block behind it.
                    val below = rows.drop(i + 1).firstOrNull { it.key != dragKey }
                    val backdrop = if (blockKey == null || row.key == dragKey) Modifier else Modifier.blockBackdrop(
                        row,
                        nextKey = below?.key.takeIf { row !is EditorRow.BlockEnd },
                        places = places,
                    )
                    val bottom = if (blockKey != null && row !is EditorRow.BlockEnd) 0.dp else ROW_GAP
                    ReorderableItem(
                        reorderState,
                        key = row.key,
                        enabled = row !is EditorRow.BlockEnd || !folded,
                        modifier = Modifier.padding(bottom = bottom).then(backdrop),
                        animateItemModifier = Modifier.animateItem(placementSpec = glide(gliding.value)),
                    ) { dragging ->
                        val handle = Modifier.draggableHandle(onDragStarted = { startDrag(row) }, onDragStopped = { stopDrag() })
                        when (row) {
                            is EditorRow.Interval -> {
                                val segment = row.segment
                                val inset by animateDpAsState(if (row.blockKey != null) 12.dp else 0.dp)
                                Box(Modifier.padding(horizontal = inset).padding(bottom = if (row.blockKey != null) 8.dp else 0.dp)) {
                                    SwipeToDelete(onDelete = { viewModel.remove(row.key) }) {
                                        IntervalCard(
                                            segment = segment,
                                            title = segment.name.ifBlank { stringResource(R.string.segment_interval_n, row.number) },
                                            expanded = state.expandedKey == row.key,
                                            imperial = imperial,
                                            dragging = dragging,
                                            handle = handle,
                                            onToggle = { viewModel.toggleExpanded(row.key) },
                                        ) {
                                            NameField(segment, viewModel)
                                            SegmentFields(segment, unit, viewModel, onEdit = { editing = EditTarget(row.key, it, segment) })
                                            ItemActions(onDuplicate = { viewModel.duplicate(row.key) }, onDelete = { viewModel.remove(row.key) }) {
                                                if (row.blockKey != null) {
                                                    IconButton(onClick = { viewModel.moveInRepeat(row.key, -1) }, enabled = row.index > 0) {
                                                        Icon(Icons.Default.ArrowUpward, stringResource(R.string.move_up))
                                                    }
                                                    IconButton(onClick = { viewModel.moveInRepeat(row.key, 1) }, enabled = row.index < row.siblings - 1) {
                                                        Icon(Icons.Default.ArrowDownward, stringResource(R.string.move_down))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            is EditorRow.BlockStart -> BlockHeader(row.repeat, folded, dragging, handle, viewModel)
                            is EditorRow.BlockEnd -> BlockFooter(row.repeat, viewModel)
                        }
                    }
                }
                item(key = "add") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.animateItem(placementSpec = glide(gliding.value)).fillMaxWidth().padding(bottom = ROW_GAP)) {
                        FilledTonalButton(onClick = viewModel::addInterval, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text(stringResource(R.string.add_interval), modifier = Modifier.padding(start = 6.dp))
                        }
                        OutlinedButton(onClick = viewModel::addRepeat, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Repeat, contentDescription = null)
                            Text(stringResource(R.string.add_repeat), modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
                item(key = "cooldown") {
                    BookendCard(
                        modifier = Modifier.animateItem(placementSpec = glide(gliding.value)),
                        title = stringResource(R.string.segment_cooldown),
                        enabled = draft.cooldownEnabled,
                        onEnabledChange = viewModel::setCooldownEnabled,
                        segment = draft.cooldown,
                        expanded = state.expandedKey == draft.cooldown.key,
                        imperial = imperial,
                        onToggle = { viewModel.toggleExpanded(draft.cooldown.key) },
                    ) {
                        SegmentFields(draft.cooldown, unit, viewModel, onEdit = { field -> editing = EditTarget(draft.cooldown.key, field, draft.cooldown) }, allowOpen = false)
                    }
                }
                item(key = "bottom") { Spacer(Modifier.height(48.dp)) }
            }
        }
    }

    editing?.let { target ->
        val close = { editing = null }
        val imperial = state.imperial
        when (target.field) {
            Field.DURATION -> DurationEditDialog(
                title = stringResource(R.string.duration),
                initialSec = target.segment.durationSec,
                onDismiss = close,
                onConfirm = { sec -> viewModel.updateSegment(target.key) { it.copy(durationSec = sec) }; close() },
            )
            Field.DISTANCE -> NumberEditDialog(
                title = stringResource(R.string.ends_distance),
                initial = target.segment.distance.toString(),
                unit = distanceUnitLabel(imperial),
                onDismiss = close,
                onConfirm = { v -> viewModel.updateSegment(target.key) { it.copy(distance = v) }; close() },
            )
            Field.SPEED -> NumberEditDialog(
                title = stringResource(R.string.metric_speed),
                initial = WorkoutFormat.number(target.segment.speed),
                unit = speedUnitLabel(imperial),
                onDismiss = close,
                onConfirm = { v -> viewModel.updateSegment(target.key) { it.copy(speed = v) }; close() },
            )
            Field.INCLINE -> NumberEditDialog(
                title = stringResource(R.string.metric_incline),
                initial = WorkoutFormat.incline(target.segment.incline),
                unit = stringResource(R.string.unit_percent),
                onDismiss = close,
                onConfirm = { v -> viewModel.updateSegment(target.key) { it.copy(incline = v) }; close() },
            )
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.discard_changes_title)) },
            text = { Text(stringResource(R.string.discard_changes_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onClose()
                }) { Text(stringResource(R.string.discard)) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.keep_editing)) } },
        )
    }
}

/** How the segment ends (time, distance or skip), then its length, speed and incline. */
@Composable
private fun SegmentFields(
    segment: DraftSegment,
    speedUnit: String,
    viewModel: WorkoutEditorViewModel,
    onEdit: (Field) -> Unit,
    allowOpen: Boolean = true,
) {
    val imperial = speedUnit == stringResource(R.string.unit_mph)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.ends_after), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val choices = buildList {
            add(SegmentEnd.TIME to R.string.ends_time)
            add(SegmentEnd.DISTANCE to R.string.ends_distance)
            if (allowOpen) add(SegmentEnd.OPEN to R.string.ends_skip)
        }
        SegmentedToggle(
            choices.map { (ends, label) -> ends to stringResource(label) },
            segment.ends,
            { viewModel.setEnds(segment.key, it) },
            Modifier.fillMaxWidth(),
        )
        when (segment.ends) {
            SegmentEnd.TIME -> ValueStepper(
                label = stringResource(R.string.duration),
                value = Units.formatDuration(segment.durationSec),
                unit = "",
                onDecrease = { viewModel.stepDuration(segment.key, up = false) },
                onIncrease = { viewModel.stepDuration(segment.key, up = true) },
                onEdit = { onEdit(Field.DURATION) },
                amount = segment.durationSec.toDouble(),
            )
            SegmentEnd.DISTANCE -> ValueStepper(
                label = stringResource(R.string.ends_distance),
                value = "%.2f".format(LocalConfiguration.current.locales[0], segment.distance),
                unit = distanceUnitLabel(imperial),
                onDecrease = { viewModel.stepDistance(segment.key, up = false) },
                onIncrease = { viewModel.stepDistance(segment.key, up = true) },
                onEdit = { onEdit(Field.DISTANCE) },
                amount = segment.distance,
            )
            SegmentEnd.OPEN -> Text(
                stringResource(R.string.ends_skip_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ValueStepper(
            label = stringResource(R.string.metric_speed),
            value = WorkoutFormat.number(segment.speed),
            unit = speedUnit,
            onDecrease = { viewModel.stepSpeed(segment.key, up = false) },
            onIncrease = { viewModel.stepSpeed(segment.key, up = true) },
            onEdit = { onEdit(Field.SPEED) },
            amount = segment.speed,
        )
        ValueStepper(
            label = stringResource(R.string.metric_incline),
            value = WorkoutFormat.incline(segment.incline),
            unit = stringResource(R.string.unit_percent),
            onDecrease = { viewModel.stepIncline(segment.key, up = false) },
            onIncrease = { viewModel.stepIncline(segment.key, up = true) },
            onEdit = { onEdit(Field.INCLINE) },
            amount = segment.incline,
        )
        if (segment.ends == SegmentEnd.DISTANCE && segment.speed > 0) {
            val units = if (imperial) SpeedUnit.MPH else SpeedUnit.KMH
            val seconds = WorkoutPlan.estimateSeconds(units.distanceToMeters(segment.distance), units.toKmh(segment.speed))
            Text(
                stringResource(R.string.distance_estimate, Units.formatDuration(seconds)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NameField(segment: DraftSegment, viewModel: WorkoutEditorViewModel) {
    OutlinedTextField(
        value = segment.name,
        onValueChange = { name -> viewModel.updateSegment(segment.key) { it.copy(name = name) } },
        label = { Text(stringResource(R.string.interval_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ItemActions(onDuplicate: () -> Unit, onDelete: () -> Unit, extra: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        extra()
        TextButton(onClick = onDuplicate) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.duplicate), modifier = Modifier.padding(start = 6.dp))
        }
        TextButton(onClick = onDelete) {
            Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.delete), modifier = Modifier.padding(start = 6.dp))
        }
    }
}

/** Swipe left to delete; the screen shows an Undo snackbar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    // Not saved: an interval that Undo brings back would come back swiped away, and delete itself again.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val dismissState = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete() },
        backgroundContent = {
            // Only there during a swipe, so it can't show around a card that is changing size.
            if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Outlined.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) { content() }
}

/** Warmup or cooldown: a switch to include it plus the same fields as an interval. */
@Composable
private fun BookendCard(
    title: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    segment: DraftSegment,
    expanded: Boolean,
    imperial: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth().padding(bottom = ROW_GAP),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onToggle).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (enabled) draftSummary(segment, imperial) else stringResource(R.string.not_included),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Named for TalkBack; the row itself expands the fields.
            Switch(checked = enabled, onCheckedChange = onEnabledChange, modifier = Modifier.semantics { contentDescription = title })
        }
        AnimatedVisibility(enabled && expanded) {
            Column(Modifier.animateContentSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { content() }
        }
    }
}

@Suppress("ModifierParameter")
@Composable
private fun IntervalCard(
    segment: DraftSegment,
    title: String,
    expanded: Boolean,
    imperial: Boolean,
    dragging: Boolean,
    handle: Modifier,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // Flat tiles like the rest of the app. Lighter and with a shadow only while dragged, to stand out from the ones below.
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (dragging) colors.surfaceBright else colors.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = if (dragging) 8.dp else 0.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val label = stringResource(R.string.reorder)
            Icon(
                Icons.Default.DragHandle,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = handle.padding(horizontal = 12.dp).size(24.dp).semantics { contentDescription = label },
            )
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(draftSummary(segment, imperial), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.animateContentSize().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                content()
            }
        }
    }
}

/** The top of a repeat block. [folded] to a card of its own while a block is dragged. */
@Suppress("ModifierParameter")
@Composable
private fun BlockHeader(repeat: DraftRepeat, folded: Boolean, dragging: Boolean, handle: Modifier, viewModel: WorkoutEditorViewModel) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = when {
            dragging -> colors.surfaceBright
            folded -> colors.surfaceContainerHigh
            else -> Color.Transparent
        },
        contentColor = colors.onSurface,
        shape = MaterialTheme.shapes.medium,
        shadowElevation = if (dragging) 8.dp else 0.dp,
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(R.string.reorder)
            Icon(
                Icons.Default.DragHandle,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = handle.padding(horizontal = 12.dp).size(24.dp).semantics { contentDescription = label },
            )
            Icon(Icons.Default.Repeat, contentDescription = null, tint = colors.primary)
            Text(
                stringResource(R.string.repeat),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp).weight(1f),
            )
            ValueStepper(
                label = stringResource(R.string.repetitions),
                showLabel = false,
                value = "×${repeat.times}",
                unit = "",
                onDecrease = { viewModel.setRepeatTimes(repeat.key, repeat.times - 1) },
                onIncrease = { viewModel.setRepeatTimes(repeat.key, repeat.times + 1) },
                compact = true,
                modifier = Modifier.width(160.dp),
                amount = repeat.times.toDouble(),
            )
            IconButton(onClick = { viewModel.duplicate(repeat.key) }) {
                Icon(Icons.Default.ContentCopy, stringResource(R.string.duplicate))
            }
        }
    }
}

@Composable
private fun BlockFooter(repeat: DraftRepeat, viewModel: WorkoutEditorViewModel) {
    Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            TextButton(onClick = { viewModel.addToRepeat(repeat.key) }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.add_to_block), modifier = Modifier.padding(start = 6.dp))
            }
            TextButton(onClick = { viewModel.remove(repeat.key) }) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.delete_block), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Where a row is on the screen. Only the space between two rows is read, so scrolling changes nothing. */
@Stable
private class RowPlace {
    var top by mutableFloatStateOf(0f)
    var bottom by mutableFloatStateOf(0f)
}

/**
 * Draws a repeat block's background behind one of its rows and on down to the row [nextKey], so the block stays in one
 * piece while its rows glide or one is dragged away.
 */
@Composable
private fun Modifier.blockBackdrop(row: EditorRow, nextKey: Long?, places: SnapshotStateMap<Long, RowPlace>): Modifier {
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    val place = remember(row.key) { RowPlace() }
    DisposableEffect(row.key) {
        places[row.key] = place
        onDispose { if (places[row.key] === place) places.remove(row.key) }
    }
    val gap by remember(nextKey, place) {
        derivedStateOf { nextKey?.let(places::get)?.let { (it.top - place.bottom).coerceAtLeast(0f) } ?: 0f }
    }
    return onGloballyPositioned {
        place.top = it.positionInRoot().y
        place.bottom = place.top + it.size.height
    }.drawBehind {
        val corner = CornerRadius(12.dp.toPx())
        val top = if (row is EditorRow.BlockStart) corner else CornerRadius.Zero
        val bottom = if (row is EditorRow.BlockEnd) corner else CornerRadius.Zero
        val shape = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height + gap, top, top, bottom, bottom)) }
        drawPath(shape, color)
    }
}

/** Null puts a row straight where it belongs. */
private fun glide(on: Boolean): FiniteAnimationSpec<IntOffset>? =
    if (on) spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold) else null

private val ROW_GAP = 12.dp

/** Long enough for rows to settle after one is added, deleted or moved. */
private const val GLIDE_MS = 600L

/** The name, the warmup and the Intervals title. */
private const val ROWS_BEFORE_STEPS = 3

/** "2:00, 3.5 mph, 6%" for a draft, whose speed is already in display units. */
@Composable
private fun draftSummary(segment: DraftSegment, imperial: Boolean): String = stringResource(
    R.string.segment_summary,
    when (segment.ends) {
        SegmentEnd.TIME -> Units.formatDuration(segment.durationSec)
        SegmentEnd.DISTANCE -> "%.2f %s".format(LocalConfiguration.current.locales[0], segment.distance, distanceUnitLabel(imperial))
        SegmentEnd.OPEN -> stringResource(R.string.until_skipped)
    },
    WorkoutFormat.number(segment.speed),
    speedUnitLabel(imperial),
    WorkoutFormat.incline(segment.incline),
)
