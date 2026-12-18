package com.roboexpo.navigator.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roboexpo.navigator.R
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import com.roboexpo.navigator.domain.route.DistanceFormatter
import com.roboexpo.navigator.ui.components.CampusBackdropContainer
import com.roboexpo.navigator.ui.components.DishaSetuEmblem
import com.roboexpo.navigator.ui.components.DishaSetuSectionCard
import com.roboexpo.navigator.ui.components.InlineNoticeBanner
import com.roboexpo.navigator.ui.components.NoticeTone
import com.roboexpo.navigator.ui.components.StatusPill
import com.roboexpo.navigator.ui.theme.DishaSetuBrand
import com.roboexpo.navigator.ui.theme.DishaSetuTokens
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
    CampusBackdropContainer {
        Scaffold(containerColor = Color.Transparent) { contentPadding ->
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
                    onOpenSettings = onOpenSettings,
                    onScanQr = onScanQr,
                    onStartNavigation = onStartNavigation,
                    modifier = Modifier.padding(contentPadding),
                )
            }
        }
    }

    val graph = state.graph
    if (graph != null && state.startPickerOpen) {
        ManualStartPickerSheet(
            state = state,
            graph = graph,
            onQueryChange = viewModel::updateStartSearch,
            onSelect = viewModel::selectStart,
            onDismiss = viewModel::closeStartPicker,
        )
    }
    if (graph != null && state.destinationPickerOpen) {
        DestinationPickerSheet(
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
            .padding(DishaSetuTokens.spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(DishaSetuTokens.spacing.lg))
        Text(
            text = stringResource(R.string.graph_loading),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
            .padding(DishaSetuTokens.spacing.xxl),
        verticalArrangement = Arrangement.Center,
    ) {
        DishaSetuSectionCard {
            InlineNoticeBanner(
                text = stringResource(R.string.graph_load_error),
                tone = NoticeTone.ERROR,
            )
            if (errorMessage.isNotBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onViewDataStatus,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
            ) {
                Text(stringResource(R.string.home_graph_action))
            }
        }
    }
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    viewModel: HomeViewModel,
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
        contentPadding = PaddingValues(
            horizontal = DishaSetuTokens.spacing.xl,
            vertical = DishaSetuTokens.spacing.lg,
        ),
        verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.lg),
    ) {
        item {
            HomeHeader(
                positioningModeLabel = stringResource(
                    R.string.home_active_mode,
                    state.settings.positioningMode.title(),
                ),
                onOpenSettings = onOpenSettings,
            )
        }
        if (startNode == null || destinationNode == null) {
            item {
                InlineNoticeBanner(
                    text = stringResource(R.string.home_orientation_hint),
                    tone = NoticeTone.INFO,
                )
            }
        }
        item {
            StartLocationCard(
                startNode = startNode,
                onScanQr = onScanQr,
                onOpenStartPicker = viewModel::openStartPicker,
            )
        }
        item {
            DestinationCard(
                startSelected = startNode != null,
                destinationNode = destinationNode,
                onOpenDestinationPicker = viewModel::openDestinationPicker,
                onSelectNearestExit = viewModel::selectNearestExit,
            )
        }
        if (state.routeLoading) {
            item {
                DishaSetuSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = stringResource(R.string.planning_route),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }
        state.selectionError?.let { error ->
            item {
                InlineNoticeBanner(
                    text = stringResource(
                        when (error) {
                            SelectionError.INVALID_START -> R.string.selection_invalid_start
                            SelectionError.INVALID_DESTINATION -> R.string.selection_invalid_destination
                        },
                    ),
                    tone = NoticeTone.ERROR,
                )
            }
        }
        state.routeError?.let { message ->
            item {
                InlineNoticeBanner(
                    text = stringResource(R.string.route_error, message),
                    tone = NoticeTone.ERROR,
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
    }
}

@Composable
private fun HomeHeader(
    positioningModeLabel: String,
    onOpenSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.md)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(DishaSetuBrand.LaunchBackgroundBlue),
                    contentAlignment = Alignment.Center,
                ) {
                    DishaSetuEmblem(size = 32.dp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(DishaSetuBrand.appNameRes),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(DishaSetuBrand.taglineRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(DishaSetuTokens.spacing.minTouchTarget),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = stringResource(R.string.settings_title),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusPill(
                label = stringResource(DishaSetuBrand.venueTitleRes),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
            StatusPill(
                label = positioningModeLabel,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun StartLocationCard(
    startNode: VenueNode?,
    onScanQr: () -> Unit,
    onOpenStartPicker: () -> Unit,
) {
    DishaSetuSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusPill(
                label = stringResource(R.string.home_step_start_badge),
                containerColor = if (startNode != null) {
                    DishaSetuTokens.colors.successContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (startNode != null) {
                    DishaSetuTokens.colors.onSuccessContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
            )
            if (startNode != null) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = null,
                    tint = DishaSetuTokens.colors.success,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = stringResource(R.string.where_are_you),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
            color = if (startNode != null) {
                DishaSetuTokens.colors.successContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ) {
            Row(
                modifier = Modifier.padding(DishaSetuTokens.spacing.md),
                horizontalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_my_location),
                    contentDescription = null,
                    tint = if (startNode != null) {
                        DishaSetuTokens.colors.success
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = startNode?.let { stringResource(R.string.current_location, it.name) }
                        ?: stringResource(R.string.current_location_not_set),
                    style = if (startNode != null) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (startNode != null) {
                        DishaSetuTokens.colors.onSuccessContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        Button(
            onClick = onScanQr,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_qr_code_scanner),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(DishaSetuTokens.spacing.sm))
            Text(stringResource(R.string.scan_qr))
        }
        OutlinedButton(
            onClick = onOpenStartPicker,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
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

@Composable
private fun DestinationCard(
    startSelected: Boolean,
    destinationNode: VenueNode?,
    onOpenDestinationPicker: () -> Unit,
    onSelectNearestExit: () -> Unit,
) {
    DishaSetuSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusPill(
                label = stringResource(R.string.home_step_destination_badge),
                containerColor = if (destinationNode != null) {
                    DishaSetuTokens.colors.successContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                contentColor = if (destinationNode != null) {
                    DishaSetuTokens.colors.onSuccessContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (destinationNode != null) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = null,
                    tint = DishaSetuTokens.colors.success,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = stringResource(R.string.where_to),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
            color = if (destinationNode != null) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ) {
            Row(
                modifier = Modifier.padding(DishaSetuTokens.spacing.md),
                horizontalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_place_pin),
                    contentDescription = null,
                    tint = if (destinationNode != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = destinationNode?.let { stringResource(R.string.selected_destination, it.name) }
                        ?: stringResource(R.string.destination_not_set),
                    style = if (destinationNode != null) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (destinationNode != null) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        Button(
            onClick = onOpenDestinationPicker,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(DishaSetuTokens.spacing.sm))
            Text(
                if (destinationNode == null) {
                    stringResource(R.string.choose_destination)
                } else {
                    stringResource(R.string.change_destination)
                },
            )
        }
        OutlinedButton(
            onClick = onSelectNearestExit,
            enabled = startSelected,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
            shape = RoundedCornerShape(DishaSetuTokens.radii.md),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_exit_to_app),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(DishaSetuTokens.spacing.sm))
            Text(stringResource(R.string.nearest_exit))
        }
        if (!startSelected) {
            Text(
                text = stringResource(R.string.choose_start_before_exit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DishaSetuTokens.radii.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(DishaSetuTokens.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.route_preview),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                StatusPill(
                    label = stringResource(R.string.home_step_route_badge),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                text = destination.name,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.sm),
            ) {
                MetricChip(
                    text = stringResource(
                        if (useMetricUnits) R.string.route_distance_m else R.string.route_distance_ft,
                        DistanceFormatter.toDisplayDistance(distanceMetres, useMetricUnits),
                    ),
                    modifier = Modifier.weight(1f),
                )
                MetricChip(
                    text = stringResource(R.string.route_eta, etaMinutes),
                    modifier = Modifier.weight(1f),
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.padding(DishaSetuTokens.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.next_instruction),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = nextInstruction,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Button(
                onClick = onStartNavigation,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DishaSetuTokens.spacing.primaryButtonHeight),
                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_navigation),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(DishaSetuTokens.spacing.sm))
                Text(stringResource(R.string.start_navigation))
            }
        }
    }
}

@Composable
private fun MetricChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(DishaSetuTokens.radii.sm),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualStartPickerSheet(
    state: HomeUiState,
    graph: VenueGraph,
    onQueryChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val groups = StartGroup.entries.mapNotNull { group ->
        val locations = graph.nodes.values
            .filter { it.startGroup(graph) == group }
            .filter { it.matchesSearch(state.startSearchQuery) }
            .sortedBy(VenueNode::name)
        locations.takeIf { it.isNotEmpty() }?.let { group to it }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = DishaSetuTokens.spacing.xl)
                .padding(bottom = DishaSetuTokens.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.md),
        ) {
            PickerSheetHeader(
                title = stringResource(R.string.start_picker_title),
                subtitle = stringResource(R.string.start_picker_subtitle),
                onDismiss = onDismiss,
            )
            LocationSearchField(
                query = state.startSearchQuery,
                label = stringResource(R.string.search_locations),
                onQueryChange = onQueryChange,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = PICKER_LIST_MAX_HEIGHT_DP.dp),
            ) {
                if (groups.isEmpty()) {
                    item {
                        EmptySearchBanner(text = stringResource(R.string.no_locations_found))
                    }
                }
                groups.forEach { (group, locations) ->
                    item(key = "group_${group.name}") {
                        Text(
                            text = startGroupTitle(group),
                            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(locations, key = VenueNode::id) { node ->
                        VenueNodeRow(node = node, onClick = { onSelect(node.id) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DestinationPickerSheet(
    state: HomeUiState,
    graph: VenueGraph,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (DestinationCategory?) -> Unit,
    onSelect: (String) -> Unit,
    onNearestExit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = DishaSetuTokens.spacing.xl)
                .padding(bottom = DishaSetuTokens.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.md),
        ) {
            PickerSheetHeader(
                title = stringResource(R.string.destination_picker_title),
                subtitle = stringResource(R.string.destination_picker_subtitle),
                onDismiss = onDismiss,
            )
            LocationSearchField(
                query = state.destinationSearchQuery,
                label = stringResource(R.string.search_destinations),
                onQueryChange = onQueryChange,
            )
            DestinationFilters(
                selectedCategory = state.destinationCategory,
                onCategoryChange = onCategoryChange,
            )
            OutlinedButton(
                onClick = onNearestExit,
                enabled = state.selectedStartId != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
                shape = RoundedCornerShape(DishaSetuTokens.radii.md),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_exit_to_app),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(DishaSetuTokens.spacing.sm))
                Text(stringResource(R.string.nearest_exit))
            }
            if (state.selectedStartId == null) {
                Text(
                    text = stringResource(R.string.choose_start_before_exit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = PICKER_LIST_MAX_HEIGHT_DP.dp),
            ) {
                if (recentDestinations.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.recent_destinations),
                            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(recentDestinations, key = { "recent_${it.id}" }) { node ->
                        VenueNodeRow(node = node, onClick = { onSelect(node.id) })
                    }
                    if (remainingDestinations.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.all_destinations_heading),
                                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                if (remainingDestinations.isEmpty() && recentDestinations.isEmpty()) {
                    item {
                        EmptySearchBanner(text = stringResource(R.string.no_destinations_found))
                    }
                }
                items(remainingDestinations, key = VenueNode::id) { node ->
                    VenueNodeRow(node = node, onClick = { onSelect(node.id) })
                }
            }
        }
    }
}

@Composable
private fun PickerSheetHeader(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.heightIn(min = DishaSetuTokens.spacing.minTouchTarget),
        ) {
            Text(stringResource(R.string.cancel))
        }
    }
}

@Composable
private fun LocationSearchField(
    query: String,
    label: String,
    onQueryChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.clear_search),
                    )
                }
            }
        } else {
            null
        },
        singleLine = true,
        shape = RoundedCornerShape(DishaSetuTokens.radii.md),
    )
}

@Composable
private fun EmptySearchBanner(text: String) {
    InlineNoticeBanner(
        text = text,
        tone = NoticeTone.INFO,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun DestinationFilters(
    selectedCategory: DestinationCategory?,
    onCategoryChange: (DestinationCategory?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.sm),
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
    val iconRes = when (node.type) {
        NodeType.ENTRANCE -> R.drawable.ic_my_location
        NodeType.EXIT -> R.drawable.ic_exit_to_app
        else -> R.drawable.ic_place_pin
    }
    ListItem(
        headlineContent = {
            Text(
                text = node.name,
                style = MaterialTheme.typography.titleSmall,
            )
        },
        supportingContent = {
            Text(
                text = node.id,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        leadingContent = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DishaSetuTokens.radii.sm))
            .heightIn(min = MIN_ROW_TOUCH_TARGET_DP.dp)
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

private const val MIN_ROW_TOUCH_TARGET_DP = 56
private const val PICKER_LIST_MAX_HEIGHT_DP = 380
private const val SECONDS_PER_MINUTE = 60.0
