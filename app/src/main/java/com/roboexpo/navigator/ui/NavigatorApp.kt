package com.roboexpo.navigator.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.roboexpo.navigator.R
import com.roboexpo.navigator.domain.positioning.PositionSource
import com.roboexpo.navigator.ui.components.CampusBackdropContainer
import com.roboexpo.navigator.ui.components.DishaSetuSectionCard
import com.roboexpo.navigator.ui.components.DishaSetuTopBar
import com.roboexpo.navigator.ui.components.InlineNoticeBanner
import com.roboexpo.navigator.ui.components.NoticeTone
import com.roboexpo.navigator.ui.components.StatusPill
import com.roboexpo.navigator.ui.theme.DishaSetuBrand
import com.roboexpo.navigator.ui.theme.DishaSetuTokens

/** Top-level navigation host for the single-activity app. */
@Composable
fun NavigatorApp() {
    val homeViewModel: HomeViewModel = hiltViewModel()
    val homeState by homeViewModel.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = LAUNCH_ROUTE,
        enterTransition = { fadeIn(tween(NAV_TRANSITION_MS)) },
        exitTransition = { fadeOut(tween(NAV_TRANSITION_MS)) },
    ) {
        composable(
            route = LAUNCH_ROUTE,
            exitTransition = { fadeOut(tween(DishaSetuBrand.LAUNCH_FADE_DURATION_MS)) },
        ) {
            LaunchScreen(
                onFinished = {
                    navController.navigate(HOME_ROUTE) {
                        popUpTo(LAUNCH_ROUTE) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(
            route = HOME_ROUTE,
            enterTransition = { fadeIn(tween(DishaSetuBrand.LAUNCH_FADE_DURATION_MS)) },
        ) {
            HomeScreen(
                onViewDataStatus = { navController.navigate(GRAPH_ROUTE) },
                onOpenSettings = { navController.navigate(SETTINGS_ROUTE) },
                onScanQr = { navController.navigate(SCANNER_ROUTE) },
                onStartNavigation = { navController.navigate(MAP_ROUTE) },
                viewModel = homeViewModel,
            )
        }
        composable(SETTINGS_ROUTE) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenDataStatus = { navController.navigate(GRAPH_ROUTE) },
            )
        }
        composable(MAP_ROUTE) {
            com.roboexpo.navigator.ui.map.RouteMapScreen(
                viewModel = homeViewModel,
                onBack = { navController.popBackStack() },
                onChangeDestination = {
                    homeViewModel.openDestinationPicker()
                    navController.popBackStack()
                },
                onRescanQr = { navController.navigate(SCANNER_ROUTE) },
                onDone = {
                    homeViewModel.finishNavigation()
                    navController.popBackStack()
                },
            )
        }
        composable(SCANNER_ROUTE) {
            QrScannerScreen(
                validNodeIds = homeState.graph?.nodes?.keys.orEmpty(),
                onNodeScanned = { nodeId ->
                    homeViewModel.selectStart(nodeId, allowJunction = true, source = PositionSource.QR)
                    navController.popBackStack()
                },
                onPickManually = {
                    homeViewModel.openStartPicker()
                    navController.popBackStack(HOME_ROUTE, inclusive = false)
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable(GRAPH_ROUTE) {
            val viewModel: GraphStatusViewModel = hiltViewModel()
            val graphState by viewModel.state.collectAsStateWithLifecycle()
            GraphStatusScreen(
                state = graphState,
                onBack = { navController.popBackStack() },
                onOpenWifiSurvey = { navController.navigate(WIFI_SURVEY_ROUTE) },
            )
        }
        composable(WIFI_SURVEY_ROUTE) {
            WifiSurveyScreen(onBack = { navController.popBackStack() })
        }
    }
}

@Composable
private fun GraphStatusScreen(
    state: GraphLoadState,
    onBack: () -> Unit,
    onOpenWifiSurvey: () -> Unit,
) {
    CampusBackdropContainer {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                DishaSetuTopBar(
                    title = stringResource(R.string.graph_screen_title),
                    subtitle = stringResource(R.string.graph_screen_subtitle),
                    onBack = onBack,
                )
            },
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = DishaSetuTokens.spacing.xl,
                        vertical = DishaSetuTokens.spacing.lg,
                    ),
                verticalArrangement = Arrangement.spacedBy(DishaSetuTokens.spacing.lg),
            ) {
                DishaSetuSectionCard {
                    Text(
                        text = stringResource(R.string.graph_screen_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.combinedClickable(
                            onClick = {},
                            onLongClick = onOpenWifiSurvey,
                            onLongClickLabel = stringResource(R.string.wifi_survey_open_action),
                        ),
                    )
                    when (state) {
                        GraphLoadState.Loading -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                Text(
                                    text = stringResource(R.string.graph_loading),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                        is GraphLoadState.Ready -> {
                            val edgeCount = state.graph.adjacency.values.sumOf { it.size } / 2
                            StatusPill(
                                label = stringResource(R.string.graph_ready),
                                iconRes = R.drawable.ic_check_circle,
                                containerColor = DishaSetuTokens.colors.successContainer,
                                contentColor = DishaSetuTokens.colors.onSuccessContainer,
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.graph_nodes_count,
                                    state.graph.nodes.size,
                                    state.graph.nodes.size,
                                ),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(
                                    R.string.graph_metrics_summary,
                                    state.graph.nodes.size,
                                    edgeCount,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        is GraphLoadState.Failed -> {
                            InlineNoticeBanner(
                                text = stringResource(R.string.graph_load_error),
                                tone = NoticeTone.ERROR,
                            )
                            Text(
                                text = stringResource(R.string.graph_data_hint),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.graph_error_details, state.message),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_info),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.graph_survey_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private const val LAUNCH_ROUTE = "launch"
private const val HOME_ROUTE = "home"
private const val SCANNER_ROUTE = "scanner"
private const val MAP_ROUTE = "map"
private const val GRAPH_ROUTE = "graph"
private const val WIFI_SURVEY_ROUTE = "wifi-survey"
private const val SETTINGS_ROUTE = "settings"
private const val NAV_TRANSITION_MS = 220
