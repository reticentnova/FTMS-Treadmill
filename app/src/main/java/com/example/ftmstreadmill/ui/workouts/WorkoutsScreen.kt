package com.example.ftmstreadmill.ui.workouts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ftmstreadmill.R
import com.example.ftmstreadmill.ui.common.EmptyBelt
import com.example.ftmstreadmill.ui.common.Entrance
import com.example.ftmstreadmill.ui.common.SegmentedToggle
import com.example.ftmstreadmill.ui.common.Settle
import com.example.ftmstreadmill.ui.common.rememberAnimationsOn
import com.example.ftmstreadmill.ui.common.rememberEntrance
import com.example.ftmstreadmill.ui.common.sinkWhenPressed
import com.example.ftmstreadmill.data.SavedWorkout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.Star
import com.example.ftmstreadmill.ui.common.BeltProfile
import com.example.ftmstreadmill.ui.common.FlightPart
import com.example.ftmstreadmill.ui.common.FlightText
import com.example.ftmstreadmill.ui.common.Units
import com.example.ftmstreadmill.ui.common.WorkoutFormat
import com.example.ftmstreadmill.ui.common.breaksLikeScreen
import com.example.ftmstreadmill.ui.common.cardControls
import com.example.ftmstreadmill.ui.common.distanceUnitLabel
import com.example.ftmstreadmill.ui.common.flightBelt
import com.example.ftmstreadmill.ui.common.flightEnd
import com.example.ftmstreadmill.ui.common.floatsOverCards
import com.example.ftmstreadmill.ui.common.rememberBeltPaint
import com.example.ftmstreadmill.ui.common.rememberFlightCard
import com.example.ftmstreadmill.ui.nav.CardPlace
import com.example.ftmstreadmill.ui.nav.ImportResult
import com.example.ftmstreadmill.ui.nav.Route
import com.example.ftmstreadmill.ui.nav.showImport
import com.example.ftmstreadmill.workout.io.WorkoutJson
import com.example.ftmstreadmill.workout.model.Workout
import com.example.ftmstreadmill.ui.programs.AddToProgramSheet
import com.example.ftmstreadmill.workout.model.WorkoutPlan
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutsScreen(
    onOpen: (Route.WorkoutDetail) -> Unit,
    onNewWorkout: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onNewProgram: (workoutId: Long?, presetId: String?) -> Unit,
    onImportedProgram: (ImportResult) -> Unit,
    viewModel: WorkoutsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var addingToProgram by remember { mutableStateOf<ProgramTarget?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val entrance = rememberEntrance(ready = !state.loading)

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::import)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(WorkoutJson.MIME_TYPE)) { uri ->
        viewModel.writeExport(uri)
    }
    fun export(ids: Collection<Long>?) = scope.launch {
        viewModel.prepareExport(ids)?.let { exportLauncher.launch(it.fileName) }
    }

    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            val res = resources
            when (message) {
                is WorkoutsMessage.Deleted -> {
                    val result = snackbar.showSnackbar(
                        res.getString(R.string.workout_deleted, message.name),
                        actionLabel = res.getString(R.string.undo),
                        withDismissAction = true,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete()
                }
                is WorkoutsMessage.Imported ->
                    if (message.result is ImportResult.ImportedProgram) onImportedProgram(message.result)
                    else snackbar.showImport(message.result, res, onRestore = viewModel::restore)
                WorkoutsMessage.Exported -> snackbar.showSnackbar(res.getString(R.string.export_done))
                WorkoutsMessage.ExportFailed -> snackbar.showSnackbar(res.getString(R.string.export_failed))
                is WorkoutsMessage.Copied -> snackbar.showSnackbar(res.getString(R.string.workout_copied, message.name))
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_workouts)) },
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, stringResource(R.string.workout_settings))
                    }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.menu)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.import_workouts)) },
                                leadingIcon = { Icon(Icons.Outlined.FileOpen, contentDescription = null) },
                                onClick = {
                                    menu = false
                                    importLauncher.launch(IMPORT_TYPES)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.export_all)) },
                                enabled = state.saved.isNotEmpty(),
                                onClick = {
                                    menu = false
                                    export(null)
                                },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewWorkout,
                // The button hides its text from screen readers, so the icon carries the label.
                icon = { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.new_workout)) },
                text = { Text(stringResource(R.string.new_workout)) },
                expanded = scrollBehavior.state.collapsedFraction < 0.5f,
                modifier = Modifier.floatsOverCards(),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchField(state.query, viewModel::setQuery, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp))
            // Without Sort, the toggle ends where the cards do.
            Row(Modifier.padding(start = 16.dp, end = if (state.showPresets) 16.dp else 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SegmentedToggle(
                listOf(false to stringResource(R.string.my_workouts_count, state.saved.size), true to stringResource(R.string.presets)),
                state.showPresets,
                viewModel::showPresets,
                Modifier.weight(1f),
            )
            if (!state.showPresets) SortButton(state.sort, viewModel::setSort)
            }
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.showPresets -> WorkoutList {
                    items(state.presets, key = { it.id }) { preset ->
                        WorkoutCard(
                            workout = preset.workout,
                            imperial = state.imperial,
                            opens = Route.WorkoutDetail(presetId = preset.id, openedFrom = CardPlace.LIST),
                            onOpen = onOpen,
                            entrance = entrance,
                            menu = { close ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.add_to_my_workouts)) },
                                    onClick = { close(); viewModel.duplicate(preset.workout) },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.program_add_to)) },
                                    onClick = { close(); addingToProgram = ProgramTarget(preset.workout, presetId = preset.id) },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export)) },
                                    onClick = {
                                        close()
                                        exportLauncher.launch(viewModel.preparePresetExport(preset.workout).fileName)
                                    },
                                )
                            },
                        )
                    }
                }
                state.saved.isEmpty() -> EmptyWorkouts(onCreate = onNewWorkout, onBrowsePresets = { viewModel.showPresets(true) })
                state.visible.isEmpty() -> NoMatches(state.query) { viewModel.setQuery("") }
                else -> WorkoutList {
                    if (state.query.isBlank() && state.recent.isNotEmpty()) {
                        item(key = "recent") {
                            RecentRow(state.recent, state.imperial, entrance, onOpen)
                        }
                        item(key = "all") {
                            Text(stringResource(R.string.all_workouts), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                    items(state.visible, key = { it.id }) { item ->
                        WorkoutCard(
                            workout = item.workout,
                            imperial = state.imperial,
                            opens = Route.WorkoutDetail(savedId = item.id, openedFrom = CardPlace.LIST),
                            onOpen = onOpen,
                            entrance = entrance,
                            favorite = item.favorite,
                            onFavorite = { viewModel.toggleFavorite(item) },
                            menu = { close ->
                                DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, onClick = { close(); onEdit(item.id) })
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.duplicate)) },
                                    onClick = { close(); viewModel.duplicate(item.workout) },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.program_add_to)) },
                                    onClick = { close(); addingToProgram = ProgramTarget(item.workout, savedId = item.id) },
                                )
                                DropdownMenuItem(text = { Text(stringResource(R.string.export)) }, onClick = { close(); export(listOf(item.id)) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { close(); viewModel.delete(item) })
                            },
                        )
                    }
                }
            }
        }
    }

    addingToProgram?.let { target ->
        AddToProgramSheet(
            workout = target.workout,
            sourceWorkoutId = target.savedId,
            onDismiss = { addingToProgram = null },
            onNewProgram = {
                addingToProgram = null
                onNewProgram(target.savedId, target.presetId)
            },
            onAdded = { name ->
                addingToProgram = null
                scope.launch { snackbar.showSnackbar(resources.getString(R.string.program_added, name)) }
            },
        )
    }
}

/** The workout an Add to program sheet is open for. */
private data class ProgramTarget(val workout: Workout, val savedId: Long? = null, val presetId: String? = null)

@Composable
private fun WorkoutList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
        content = content,
    )
}

/** A workout at a glance: name, profile, length, interval count and estimated distance. */
@Composable
fun WorkoutCard(
    workout: Workout,
    imperial: Boolean,
    opens: Route.WorkoutDetail,
    onOpen: (Route.WorkoutDetail) -> Unit,
    menu: @Composable (close: () -> Unit) -> Unit,
    favorite: Boolean? = null,
    onFavorite: () -> Unit = {},
    entrance: Entrance? = null,
) {
    val plan = remember(workout) { WorkoutPlan.of(workout) }
    val interactions = remember { MutableInteractionSource() }
    val card = rememberFlightCard(opens, workout, imperial, MaterialTheme.colorScheme.surfaceContainer)
    androidx.compose.material3.Card(
        onClick = { onOpen(opens) },
        interactionSource = interactions,
        modifier = Modifier.fillMaxWidth().flightEnd(card).sinkWhenPressed(interactions, card?.drawnSize),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(start = 16.dp, bottom = 16.dp, end = 4.dp, top = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FlightText(
                    workout.name,
                    card,
                    FlightPart.NAME,
                    // The padding only shows around two lines; one is as tall as the buttons beside it.
                    Modifier.weight(1f).padding(top = 8.dp, bottom = 4.dp).breaksLikeScreen(MaterialTheme.typography.titleMedium, MaterialTheme.typography.headlineMedium),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                )
                Row(Modifier.cardControls(card)) {
                    if (favorite != null) {
                        FavoriteStar(favorite, stringResource(R.string.favorite_workout, workout.name), onFavorite)
                    }
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { expanded = true }) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.workout_options, workout.name))
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { menu { expanded = false } }
                    }
                }
            }
            Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                workout.description?.let {
                    FlightText(
                        it,
                        card,
                        FlightPart.DESCRIPTION,
                        Modifier.breaksLikeScreen(MaterialTheme.typography.bodyMedium, MaterialTheme.typography.bodyLarge),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                BeltProfile(plan, Modifier.fillMaxWidth().height(44.dp).flightBelt(card, rememberBeltPaint(plan, entrance)), entrance = entrance)
                FlightText(workoutStats(plan, imperial), card, FlightPart.STATS, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** The star pops once when it's tapped on, and only settles when it's tapped off. */
@Composable
private fun FavoriteStar(favorite: Boolean, description: String, onClick: () -> Unit) {
    val scope = rememberCoroutineScope()
    val animationsOn = rememberAnimationsOn()
    val clock = remember { Animatable(1f) }
    var on by remember { mutableStateOf(favorite) }
    androidx.compose.material3.IconToggleButton(
        checked = favorite,
        onCheckedChange = {
            if (animationsOn) {
                on = it
                scope.launch {
                    clock.snapTo(0f)
                    clock.animateTo(1f, tween(if (it) STAR_ON_MS else STAR_OFF_MS, easing = Settle))
                }
            }
            onClick()
        },
    ) {
        Icon(
            if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
            description,
            Modifier.graphicsLayer {
                val scale = starScale(clock.value, on)
                scaleX = scale
                scaleY = scale
            },
        )
    }
}

private const val STAR_ON_MS = 200
private const val STAR_OFF_MS = 120
private const val STAR_PEAK = 0.55f

/** The star's size at [t], 0 to 1: a pop past full size when it turns [on], a small settle when it turns off. */
internal fun starScale(t: Float, on: Boolean): Float = when {
    !on -> lerp(0.85f, 1f, t)
    t < STAR_PEAK -> lerp(0.7f, 1.22f, t / STAR_PEAK)
    else -> lerp(1.22f, 1f, (t - STAR_PEAK) / (1f - STAR_PEAK))
}

/** "35 min   9 intervals   ≈2.1 mi"; an open-ended workout has no total. */
@Composable
fun workoutStats(plan: WorkoutPlan, imperial: Boolean): String = buildList {
    if (plan.hasOpenSegment) add(stringResource(R.string.open_ended)) else add(WorkoutFormat.approxDuration(plan.totalSec))
    add(pluralStringResource(R.plurals.interval_count, plan.intervalCount, plan.intervalCount))
    if (!plan.hasOpenSegment) {
        add(
            stringResource(
                R.string.approx_distance,
                Units.formatDistance(plan.estimatedDistanceMeters.toInt(), imperial),
                distanceUnitLabel(imperial),
            ),
        )
    }
}.joinToString("   ")

@Composable
private fun EmptyWorkouts(onCreate: () -> Unit, onBrowsePresets: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        EmptyBelt()
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.empty_workouts_title), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_workouts_body),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onCreate) { Text(stringResource(R.string.new_workout)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onBrowsePresets) { Text(stringResource(R.string.browse_presets)) }
    }
}

/** Some file managers don't tag .json files correctly, so accept text and unknown types too. */
/** What the file picker offers for a workout, program or backup file. */
internal val IMPORT_TYPES = arrayOf(WorkoutJson.MIME_TYPE, "text/*", "application/octet-stream")

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.material3.OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(stringResource(R.string.search_workouts)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, stringResource(R.string.clear_search)) } }
        } else {
            null
        },
        singleLine = true,
        shape = com.example.ftmstreadmill.ui.theme.PrimaryButtonShape,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun SortButton(sort: LibrarySort, onSort: (LibrarySort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val labels = mapOf(
        LibrarySort.RECENT to stringResource(R.string.sort_recent),
        LibrarySort.NAME to stringResource(R.string.sort_name),
        LibrarySort.DURATION to stringResource(R.string.sort_duration),
    )
    val description = stringResource(R.string.sort_by, labels.getValue(sort))
    Box {
        androidx.compose.material3.TextButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = description }) {
            Text(labels.getValue(sort))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            labels.forEach { (key, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onSort(key) })
            }
        }
    }
}

/** Workouts run before, as small cards in a horizontal row. */
@Composable
private fun RecentRow(recent: List<SavedWorkout>, imperial: Boolean, entrance: Entrance, onOpen: (Route.WorkoutDetail) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.recently_used), style = MaterialTheme.typography.titleSmall)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(recent, key = { it.id }) { item ->
                val plan = remember(item.workout) { WorkoutPlan.of(item.workout) }
                val interactions = remember { MutableInteractionSource() }
                val opens = Route.WorkoutDetail(savedId = item.id, openedFrom = CardPlace.RECENT)
                val card = rememberFlightCard(opens, item.workout, imperial, MaterialTheme.colorScheme.surfaceContainer)
                androidx.compose.material3.Card(
                    onClick = { onOpen(opens) },
                    interactionSource = interactions,
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.width(140.dp).flightEnd(card).sinkWhenPressed(interactions, card?.drawnSize),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        FlightText(item.workout.name, card, FlightPart.NAME, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        BeltProfile(
                            plan,
                            Modifier.fillMaxWidth().padding(vertical = 8.dp).height(32.dp).flightBelt(card, rememberBeltPaint(plan, entrance)),
                            entrance = entrance,
                        )
                        // Below the belt, like on the larger cards and the workout's screen, so it never crosses the bars.
                        FlightText(
                            if (plan.hasOpenSegment) stringResource(R.string.open_ended) else WorkoutFormat.approxDuration(plan.totalSec),
                            card,
                            FlightPart.STATS,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoMatches(query: String, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.no_matches, query), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        androidx.compose.material3.TextButton(onClick = onClear) { Text(stringResource(R.string.clear_search)) }
    }
}
