package com.roboexpo.navigator.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** Top-level navigation host for the single-activity app. */
@Composable
fun NavigatorApp() {
    val homeViewModel: HomeViewModel = hiltViewModel()
    val homeState by homeViewModel.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = HOME_ROUTE) {
        composable(HOME_ROUTE) {
            HomeScreen(
                onViewDataStatus = { navController.navigate(GRAPH_ROUTE) },
                onOpenSettings = { navController.navigate(SETTINGS_ROUTE) },
                onScanQr = { navController.navigate(SCANNER_ROUTE) },
                onStartNavigation = { navController.navigate(MAP_ROUTE) },
                viewModel = homeViewModel,
            )
        }
        composable(SETTINGS_ROUTE) { SettingsScreen(onBack = { navController.popBackStack() }) }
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
    Scaffold { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.graph_screen_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.combinedClickable(
                    onClick = {},
                    onLongClick = onOpenWifiSurvey,
                    onLongClickLabel = stringResource(R.string.wifi_survey_open_action),
                ),
            )
            Spacer(Modifier.height(16.dp))
            when (state) {
                GraphLoadState.Loading -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.graph_loading))
                }
                is GraphLoadState.Ready -> {
                    Text(stringResource(R.string.graph_ready), style = MaterialTheme.typography.titleLarge)
                    Text(
                        pluralStringResource(
                            R.plurals.graph_nodes_count,
                            state.graph.nodes.size,
                            state.graph.nodes.size,
                        ),
                    )
                }
                is GraphLoadState.Failed -> {
                    Text(stringResource(R.string.graph_load_error), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.graph_data_hint))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.graph_error_details, state.message),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.navigate_back))
            }
        }
    }
}

private const val HOME_ROUTE = "home"
private const val SCANNER_ROUTE = "scanner"
private const val MAP_ROUTE = "map"
private const val GRAPH_ROUTE = "graph"
private const val WIFI_SURVEY_ROUTE = "wifi-survey"
private const val SETTINGS_ROUTE = "settings"
