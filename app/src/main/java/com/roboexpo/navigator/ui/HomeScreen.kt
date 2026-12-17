package com.roboexpo.navigator.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roboexpo.navigator.R
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import com.roboexpo.navigator.domain.route.DistanceFormatter
import kotlin.math.ceil

/** Searchable manual start, destination selection, and a route preview. */
@Composable
fun HomeScreen(
    onViewDataStatus: () -> Unit,
    onOpenSettings: () -> Unit,
    onScanQr: () -> Unit,
    onStartNavigation: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold { contentPadding ->
        when {
            state.isLoading -> LoadingHome(modifier = Modifier.padding(contentPadding))
            state.graph == null -> HomeLoadError(
                errorMessage = state.loadError.orEmpty(),
                modifier = Modifier.padding(contentPadding),
                onViewDataStatus = onViewDataStatus,
            )
            else -> HomeContent(
                state = state,
                viewModel = viewModel,
                onViewDataStatus = onViewDataStatus,
                onOpenSettings = onOpenSettings,
                onScanQr = onScanQr,
                onStartNavigation = onStartNavigation,
                modifier = Modifier.padding(contentPadding),
            )
        }
    }

    val graph = state.graph
    if (graph != null && state.startPickerOpen) {
        ManualStartPickerDialog(
            state = state,
            graph = graph,
            onQueryChange = viewModel::updateStartSearch,
            onSelect = viewModel::selectStart,
            onDismiss = viewModel::closeStartPicker,
        )
    }
    if (graph != null && state.destinationPickerOpen) {
        DestinationPickerDialog(
            state = state,
            graph = graph,
            onQueryChange = viewModel::updateDestinationSearch,
            onCategoryChange = viewModel::selectDestinationCategory,
            onSelect = viewModel::selectDestination,
            onNearestExit = viewModel::selectNearestExit,
            onDismiss = viewModel::closeDestinationPicker,
        )
    }
}

@Composable
private fun LoadingHome(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.graph_loading))
    }
}

@Composable
private fun HomeLoadError(
    errorMessage: String,
    modifier: Modifier = Modifier,
    onViewDataStatus: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.graph_load_error), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(errorMessage)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onViewDataStatus) {
            Text(stringResource(R.string.home_graph_action))
        }
    }
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    viewModel: HomeViewModel,
    onViewDataStatus: () -> Unit,
    onOpenSettings: () -> Unit,
    onScanQr: () -> Unit,
    onStartNavigation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = checkNotNull(state.graph)
    val startNode = (state.currentPositionNodeId ?: state.selectedStartId)?.let(graph.nodes::get)
    val destinationNode = state.selectedDestinationId?.let(graph.nodes::get)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        stringResource(R.string.home_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(stringResource(R.string.home_subtitle), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.home_active_mode, state.settings.positioningMode.title()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                ) {
                    Text(stringResource(R.string.settings_title))
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.where_are_you),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = startNode?.let { stringResource(R.string.current_location, it.name) }
                            ?: stringResource(R.string.current_location_not_set),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = onScanQr,
                        modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                    ) {
                        Text(stringResource(R.string.scan_qr))
                    }
                    OutlinedButton(
                        onClick = viewModel::openStartPicker,
                        modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                    ) {
                        Text(
                            if (startNode == null) {
                                stringResource(R.string.choose_manually)
                            } else {
                                stringResource(R.string.change_start)
                            },
                        )
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.where_to),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = destinationNode?.let { stringResource(R.string.selected_destination, it.name) }
                            ?: stringResource(R.string.destination_not_set),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = viewModel::openDestinationPicker,
                        modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                    ) {
                        Text(
                            if (destinationNode == null) {
                                stringResource(R.string.choose_destination)
                            } else {
                                stringResource(R.string.change_destination)
                            },
                        )
                    }
                    TextButton(
                        onClick = viewModel::selectNearestExit,
                        enabled = startNode != null,
                    ) {
                        Text(stringResource(R.string.nearest_exit))
                    }
                    if (startNode == null) {
                        Text(
                            stringResource(R.string.choose_start_before_exit),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        if (state.routeLoading) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.planning_route))
                }
            }
        }
        state.selectionError?.let { error ->
            item {
                Text(
                    stringResource(
                        when (error) {
                            SelectionError.INVALID_START -> R.string.selection_invalid_start
                            SelectionError.INVALID_DESTINATION -> R.string.selection_invalid_destination
                        },
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        state.routeError?.let { message ->
            item {
                Text(
                    text = stringResource(R.string.route_error, message),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (state.route != null && state.routeGuidance != null && destinationNode != null) {
            val useMetric = state.settings.useMetricUnits
            item {
                RoutePreviewCard(
                    destination = destinationNode,
                    distanceMetres = state.route.distanceMetres,
                    useMetricUnits = useMetric,
                    etaMinutes = ceil(state.route.estimatedWalkingSeconds / SECONDS_PER_MINUTE).toInt(),
                    nextInstruction = state.routeGuidance.steps.firstOrNull()
                        ?.let { DistanceFormatter.formatStepInstruction(it, useMetric) }
                        .orEmpty(),
                    onStartNavigation = onStartNavigation,
                )
            }
        }
        item {
            TextButton(
                onClick = onViewDataStatus,
                modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET_DP.dp),
            ) {
                Text(stringResource(R.string.home_graph_action))
            }
        }
    }
}

@Composable
private fun RoutePreviewCard(
    destination: VenueNode,
    distanceMetres: Double,
    useMetricUnits: Boolean,
    etaMinutes: Int,
    nextInstruction: String,
    onStartNavigation: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.route_preview),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(destination.name, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(
                    if (useMetricUnits) R.string.route_distance_m else R.string.route_distance_ft,
                    DistanceFormatter.toDisplayDistance(distanceMetres, useMetricUnits),
                ),
            )
            Text(stringResource(R.string.route_eta, etaMinutes))
            Text(stringResource(R.string.next_instruction), style = MaterialTheme.typography.titleSmall)
            Text(nextInstruction, style = MaterialTheme.typography.bodyLarge)
            Button(
                onClick = onStartNavigation,
                modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH_TARGET_DP.dp),
            ) {
                Text(stringResource(R.string.start_navigation))
            }
        }
    }
}

@Composable
private fun ManualStartPickerDialog(
    state: HomeUiState,
    graph: VenueGraph,
    onQueryChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val groups = StartGroup.entries.mapNotNull { group ->
        val locations = graph.nodes.values
            .filter { it.startGroup(graph) == group }
            .filter { it.matchesSearch(state.startSearchQuery) }
            .sortedBy(VenueNode::name)
        locations.takeIf { it.isNotEmpty() }?.let { group to it }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.start_picker_title), style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = state.startSearchQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.search_locations)) },
                    singleLine = true,
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = PICKER_LIST_MAX_HEIGHT_DP.dp),
                ) {
                    if (groups.isEmpty()) {
                        item { Text(stringResource(R.string.no_locations_found), modifier = Modifier.padding(12.dp)) }
                    }
                    groups.forEach { (group, locations) ->
                        item(key = "group_${group.name}") {
                            Text(
                                text = startGroupTitle(group),
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(locations, key = VenueNode::id) { node ->
                            VenueNodeRow(node = node, onClick = { onSelect(node.id) })
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    }
}

@Composable
private fun DestinationPickerDialog(
    state: HomeUiState,
    graph: VenueGraph,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (DestinationCategory?) -> Unit,
    onSelect: (String) -> Unit,
    onNearestExit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val destinations = graph.nodes.values
        .filter { it.type != NodeType.JUNCTION }
        .filter { it.matchesSearch(state.destinationSearchQuery) }
        .filter { state.destinationCategory == null || it.destinationCategory(graph) == state.destinationCategory }
        .sortedBy(VenueNode::name)
    val showRecents = state.destinationSearchQuery.isBlank() && state.destinationCategory == null
    val recentDestinations = if (showRecents) {
        state.recentDestinationIds.mapNotNull(graph.nodes::get)
    } else {
        emptyList()
    }
    val recentIds = recentDestinations.mapTo(mutableSetOf(), VenueNode::id)
    val remainingDestinations = destinations.filterNot { it.id in recentIds }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.destination_picker_title), style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = state.destinationSearchQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.search_destinations)) },
                    singleLine = true,
                )
                DestinationFilters(
                    selectedCategory = state.destinationCategory,
                    onCategoryChange = onCategoryChange,
                )
                Button(
                    onClick = onNearestExit,
                    enabled = state.selectedStartId != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH_TARGET_DP.dp),
                ) {
                    Text(stringResource(R.string.nearest_exit))
                }
                if (state.selectedStartId == null) {
                    Text(stringResource(R.string.choose_start_before_exit), style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = PICKER_LIST_MAX_HEIGHT_DP.dp),
                ) {
                    if (recentDestinations.isNotEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.recent_destinations),
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(recentDestinations, key = { "recent_${it.id}" }) { node ->
                            VenueNodeRow(node = node, onClick = { onSelect(node.id) })
                        }
                    }
                    if (remainingDestinations.isEmpty() && recentDestinations.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.no_destinations_found),
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    items(remainingDestinations, key = VenueNode::id) { node ->
                        VenueNodeRow(node = node, onClick = { onSelect(node.id) })
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    }
}

@Composable
private fun DestinationFilters(
    selectedCategory: DestinationCategory?,
    onCategoryChange: (DestinationCategory?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selectedCategory == null,
            onClick = { onCategoryChange(null) },
            label = { Text(stringResource(R.string.category_all)) },
        )
        DestinationCategory.entries.forEach { category ->
            FilterChip(
                selected = selectedCategory == category,
                onClick = { onCategoryChange(category) },
                label = { Text(destinationCategoryTitle(category)) },
            )
        }
    }
}

@Composable
private fun VenueNodeRow(node: VenueNode, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(node.name) },
        supportingContent = { Text(node.id) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET_DP.dp)
            .clickable(onClick = onClick),
    )
}

@Composable
private fun startGroupTitle(group: StartGroup): String = stringResource(
    when (group) {
        StartGroup.HOME_ZONE -> R.string.group_home_zone
        StartGroup.HOSPITAL -> R.string.group_hospital
        StartGroup.STALLS -> R.string.group_stalls
        StartGroup.PAPER_PRESENTATION -> R.string.group_paper_presentation
        StartGroup.SAR -> R.string.group_sar
        StartGroup.ENTRANCES -> R.string.group_entrances
    },
)

@Composable
private fun destinationCategoryTitle(category: DestinationCategory): String = stringResource(
    when (category) {
        DestinationCategory.STALLS -> R.string.group_stalls
        DestinationCategory.HOSPITAL -> R.string.group_hospital
        DestinationCategory.HOME_ZONE -> R.string.group_home_zone
        DestinationCategory.DEMOS -> R.string.category_demos
        DestinationCategory.EXITS -> R.string.category_exits
    },
)

private fun VenueNode.matchesSearch(query: String): Boolean =
    query.isBlank() || name.contains(query, ignoreCase = true) || id.contains(query, ignoreCase = true)

private const val MIN_TOUCH_TARGET_DP = 56
private const val PICKER_LIST_MAX_HEIGHT_DP = 360
private const val SECONDS_PER_MINUTE = 60.0
