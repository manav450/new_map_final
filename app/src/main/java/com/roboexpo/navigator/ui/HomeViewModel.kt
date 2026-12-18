package com.roboexpo.navigator.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roboexpo.navigator.data.GraphRepository
import com.roboexpo.navigator.data.VenueDataException
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import com.roboexpo.navigator.data.settings.NavigatorSettings
import com.roboexpo.navigator.data.settings.SettingsRepository
import com.roboexpo.navigator.domain.pathfinding.NoRouteException
import com.roboexpo.navigator.domain.pathfinding.PathResult
import com.roboexpo.navigator.domain.pathfinding.Pathfinder
import com.roboexpo.navigator.domain.pathfinding.RouteDeviationDetector
import com.roboexpo.navigator.domain.positioning.AccelerometerPeakDetector
import com.roboexpo.navigator.domain.positioning.MotionSensorEvent
import com.roboexpo.navigator.domain.positioning.MotionSensorProvider
import com.roboexpo.navigator.domain.positioning.NodeWifiFingerprint
import com.roboexpo.navigator.domain.positioning.PositionEstimate
import com.roboexpo.navigator.domain.positioning.PositionEstimator
import com.roboexpo.navigator.domain.positioning.PositionSource
import com.roboexpo.navigator.domain.positioning.PositioningEngine
import com.roboexpo.navigator.domain.positioning.WifiFingerprintStorageException
import com.roboexpo.navigator.domain.positioning.WifiFingerprintStore
import com.roboexpo.navigator.domain.positioning.WifiScanException
import com.roboexpo.navigator.domain.positioning.WifiScanProvider
import com.roboexpo.navigator.domain.route.RouteBuilder
import com.roboexpo.navigator.domain.route.RouteGuidance
import com.roboexpo.navigator.domain.route.RouteProgressTracker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.hypot

/** Owns home-screen selection, filtering, recents, positioning mode behavior, and route state. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val graphRepository: GraphRepository,
    private val pathfinder: Pathfinder,
    private val routeBuilder: RouteBuilder,
    private val positioningEngine: PositioningEngine,
    private val motionSensorProvider: MotionSensorProvider,
    private val wifiScanProvider: WifiScanProvider,
    private val wifiFingerprintStore: WifiFingerprintStore,
    private val positionEstimator: PositionEstimator,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        HomeUiState(settings = settingsRepository.settings.value),
    )
    val state: StateFlow<HomeUiState> = mutableState.asStateFlow()
    private var routeJob: Job? = null
    private var motionJob: Job? = null
    private var wifiJob: Job? = null
    private var liveWifiJob: Job? = null
    private var mapVisible: Boolean = false
    private var accelerometerPeakDetector = AccelerometerPeakDetector()

    init {
        positioningEngine.setStepLengthMetres(settingsRepository.settings.value.stepLengthMetres.toDouble())
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                positioningEngine.setStepLengthMetres(settings.stepLengthMetres.toDouble())
                mutableState.update { current ->
                    current.copy(
                        settings = settings,
                        motionSensorAvailability = if (settings.positioningMode.allowsMotionUpdates) {
                            current.motionSensorAvailability
                        } else {
                            null
                        },
                        wifiCorrectionStatus = if (settings.positioningMode.allowsWifiCorrections) {
                            current.wifiCorrectionStatus
                        } else {
                            null
                        },
                    )
                }
                if (!settings.positioningMode.allowsMotionUpdates) {
                    cancelMotionCollection()
                } else if (mapVisible) {
                    startMotionSensorCollection()
                }
                if (!settings.positioningMode.allowsWifiCorrections) {
                    wifiJob?.cancel()
                    wifiJob = null
                    mutableState.update { it.copy(wifiChecking = false) }
                }
                updateLiveWifiTracking(settings.positioningMode.allowsAutomaticWifiUpdates)
            }
        }
        viewModelScope.launch {
            positioningEngine.estimates.collect { estimate ->
                if (estimate != null) onPositionEstimate(estimate)
            }
        }
        viewModelScope.launch {
            try {
                val graph = withContext(Dispatchers.IO) { graphRepository.loadGraph() }
                mutableState.update { it.copy(graph = graph, isLoading = false) }
                recalculateRoute()
            } catch (error: VenueDataException) {
                Log.e(TAG, "Venue graph failed to load on home screen: ${error.message}", error)
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        loadError = error.message ?: "Venue data is invalid.",
                    )
                }
            }
        }
    }

    fun setStepLengthMetres(value: Float) {
        settingsRepository.setStepLengthMetres(value)
    }

    fun setShowDebugNodes(show: Boolean) {
        settingsRepository.setShowDebugNodes(show)
    }

    fun openStartPicker() = mutableState.update { it.copy(startPickerOpen = true, startSearchQuery = "") }

    fun closeStartPicker() = mutableState.update { it.copy(startPickerOpen = false) }

    fun updateStartSearch(query: String) = mutableState.update { it.copy(startSearchQuery = query) }

    fun selectStart(
        nodeId: String,
        allowJunction: Boolean = false,
        source: PositionSource = PositionSource.MANUAL,
    ) {
        val graph = mutableState.value.graph ?: return
        val node = graph.nodes[nodeId]
        if (node == null || (!allowJunction && node.type == NodeType.JUNCTION)) {
            mutableState.update { it.copy(selectionError = SelectionError.INVALID_START) }
            return
        }
        mutableState.update {
            it.copy(
                selectedStartId = nodeId,
                currentPositionNodeId = nodeId,
                startPickerOpen = false,
                selectionError = null,
                routeError = null,
                wifiCorrectionStatus = null,
            )
        }
        positioningEngine.anchor(graph, nodeId, source)
        recalculateRoute()
    }

    /** Starts sensor collection only while the route map is visible and motion fusion is enabled. */
    fun startMotionTracking() {
        mapVisible = true
        updateLiveWifiTracking(settingsRepository.settings.value.positioningMode.allowsAutomaticWifiUpdates)
        if (!settingsRepository.settings.value.positioningMode.allowsMotionUpdates) return
        startMotionSensorCollection()
    }

    private fun startMotionSensorCollection() {
        if (motionJob?.isActive == true) return
        accelerometerPeakDetector = AccelerometerPeakDetector()
        motionJob = viewModelScope.launch {
            motionSensorProvider.observe().collect { event ->
                if (!settingsRepository.settings.value.positioningMode.allowsMotionUpdates) {
                    return@collect
                }
                when (event) {
                    is MotionSensorEvent.Availability -> mutableState.update {
                        it.copy(motionSensorAvailability = event)
                    }
                    MotionSensorEvent.StepDetected -> {
                        if (mutableState.value.motionSensorAvailability?.headingSensorAvailable == true) {
                            positioningEngine.onStepDetected()
                        }
                    }
                    is MotionSensorEvent.AccelerationSample -> {
                        if (
                            accelerometerPeakDetector.addSample(
                                event.xMetresPerSecondSquared,
                                event.yMetresPerSecondSquared,
                                event.zMetresPerSecondSquared,
                                event.timestampNanos,
                            )
                        ) {
                            if (mutableState.value.motionSensorAvailability?.headingSensorAvailable != true) {
                                return@collect
                            }
                            positioningEngine.onStepDetected()
                        }
                    }
                    is MotionSensorEvent.HeadingChanged -> positioningEngine.updateHeading(event.headingDegrees)
                }
            }
        }
    }

    /** Releases Android sensor listeners when leaving the route map. */
    fun stopMotionTracking() {
        mapVisible = false
        cancelMotionCollection()
        liveWifiJob?.cancel()
        liveWifiJob = null
        wifiJob?.cancel()
        wifiJob = null
        mutableState.update { it.copy(wifiChecking = false) }
    }

    private fun updateLiveWifiTracking(enabled: Boolean) {
        if (!mapVisible || !enabled || liveWifiJob?.isActive == true) {
            if (!enabled || !mapVisible) {
                liveWifiJob?.cancel()
                liveWifiJob = null
            }
            return
        }
        liveWifiJob = viewModelScope.launch {
            while (mapVisible && settingsRepository.settings.value.positioningMode.allowsAutomaticWifiUpdates) {
                checkWifiPosition()
                wifiJob?.join()
                val scanStatus = mutableState.value.wifiCorrectionStatus
                delay(
                    if (scanStatus == WifiCorrectionStatus.ScanThrottled) {
                        LIVE_WIFI_THROTTLE_BACKOFF_MILLIS
                    } else {
                        LIVE_WIFI_SCAN_INTERVAL_MILLIS
                    },
                )
            }
        }
    }

    private fun cancelMotionCollection() {
        motionJob?.cancel()
        motionJob = null
    }

    /**
     * Triggers an explicit, on-demand bounded Wi-Fi position correction when enabled by the
     * active positioning mode. Never uses cached/throttled Android scan results.
     */
    fun checkWifiPosition() {
        val current = mutableState.value
        if (!current.settings.positioningMode.allowsWifiCorrections) return
        val graph = current.graph ?: return
        if (current.wifiChecking) return

        wifiJob = viewModelScope.launch {
            mutableState.update { it.copy(wifiChecking = true, wifiCorrectionStatus = null) }
            try {
                val fingerprints = withContext(Dispatchers.IO) { wifiFingerprintStore.getAll() }
                if (fingerprints.isEmpty()) {
                    mutableState.update {
                        it.copy(
                            wifiChecking = false,
                            wifiCorrectionStatus = WifiCorrectionStatus.NoFingerprintsSaved,
                        )
                    }
                    return@launch
                }

                val batch = wifiScanProvider.scan()
                if (!batch.isFresh) {
                    mutableState.update {
                        it.copy(
                            wifiChecking = false,
                            wifiCorrectionStatus = WifiCorrectionStatus.ScanThrottled,
                        )
                    }
                    return@launch
                }

                val estimate = withContext(Dispatchers.Default) {
                    findForwardWifiAnchor(
                        graph = graph,
                        routeNodeIds = current.route?.nodeIds,
                        currentXMetres = current.positionEstimate?.xMetres
                            ?: current.currentPositionNodeId?.let { graph.nodes[it]?.xMetres },
                        currentYMetres = current.positionEstimate?.yMetres
                            ?: current.currentPositionNodeId?.let { graph.nodes[it]?.yMetres },
                        readings = batch.accessPoints,
                        fingerprints = fingerprints,
                    )
                }
                if (estimate == null) {
                    mutableState.update {
                        it.copy(
                            wifiChecking = false,
                            wifiCorrectionStatus = WifiCorrectionStatus.NoMatchingAccessPoints,
                        )
                    }
                    return@launch
                }

                positioningEngine.snapToWifiAnchor(graph, estimate)
                mutableState.update {
                    it.copy(
                        wifiChecking = false,
                        wifiCorrectionStatus = WifiCorrectionStatus.Applied(PERCENT_MULTIPLIER),
                    )
                }
            } catch (error: WifiScanException) {
                mutableState.update {
                    it.copy(
                        wifiChecking = false,
                        wifiCorrectionStatus = WifiCorrectionStatus.ScanError(error.reason),
                    )
                }
            } catch (error: WifiFingerprintStorageException) {
                Log.e(TAG, "Could not read Wi-Fi fingerprints during navigation: ${error.message}", error)
                mutableState.update {
                    it.copy(
                        wifiChecking = false,
                        wifiCorrectionStatus = WifiCorrectionStatus.StorageError,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } finally {
                mutableState.update { it.copy(wifiChecking = false) }
            }
        }
    }

    private fun findForwardWifiAnchor(
        graph: VenueGraph,
        routeNodeIds: List<String>?,
        currentXMetres: Double?,
        currentYMetres: Double?,
        readings: List<com.roboexpo.navigator.domain.positioning.WifiScanReading>,
        fingerprints: List<NodeWifiFingerprint>,
    ): String? {
        if (routeNodeIds.isNullOrEmpty() || currentXMetres == null || currentYMetres == null) return null
        val strongReadings = readings
            .filter { it.rssiDbm >= STRONG_WIFI_RSSI_DBM && it.bssid.isNotBlank() }
            .associate { it.bssid.trim().uppercase(java.util.Locale.ROOT) to it.rssiDbm.toDouble() }
        if (strongReadings.isEmpty()) return null

        val routePositions = routeNodeIds.mapNotNull { graph.nodes[it] }
        if (routePositions.size < 2) return null
        var closestSegmentIndex = 0
        var closestDistance = Double.POSITIVE_INFINITY
        var traveledDistance = 0.0
        for (index in 0 until routePositions.lastIndex) {
            val segment = routePositions[index]
            val next = routePositions[index + 1]
            val dx = next.xMetres - segment.xMetres
            val dy = next.yMetres - segment.yMetres
            val lengthSquared = dx * dx + dy * dy
            val fraction = if (lengthSquared == 0.0) {
                0.0
            } else {
                (((currentXMetres - segment.xMetres) * dx + (currentYMetres - segment.yMetres) * dy) /
                    lengthSquared).coerceIn(0.0, 1.0)
            }
            val projectedX = segment.xMetres + fraction * dx
            val projectedY = segment.yMetres + fraction * dy
            val distance = hypot(currentXMetres - projectedX, currentYMetres - projectedY)
            val segmentDistance = graph.adjacency[segment.id]
                ?.firstOrNull { it.nodeId == next.id }?.distanceMetres
                ?: hypot(dx, dy)
            if (distance < closestDistance) {
                closestDistance = distance
                closestSegmentIndex = index
            }
            traveledDistance += segmentDistance
        }

        val matchedAnchors = fingerprints
            .filter { it.nodeId in WIFI_ANCHOR_NODE_IDS && it.nodeId in graph.nodes }
            .mapNotNull { fingerprint ->
                val routeIndex = routeNodeIds.indexOf(fingerprint.nodeId)
                if (routeIndex < closestSegmentIndex) return@mapNotNull null
                val expected = fingerprint.accessPoints
                    .filter { it.averageRssiDbm >= STRONG_WIFI_RSSI_DBM }
                    .associate { it.bssid.trim().uppercase(java.util.Locale.ROOT) to it.averageRssiDbm }
                val shared = strongReadings.keys.intersect(expected.keys)
                if (shared.size < WIFI_MIN_SHARED_ACCESS_POINTS) return@mapNotNull null
                val node = graph.nodes.getValue(fingerprint.nodeId)
                val distanceFromCurrent = hypot(node.xMetres - currentXMetres, node.yMetres - currentYMetres)
                val rssError = shared.sumOf { bssid ->
                    kotlin.math.abs(strongReadings.getValue(bssid) - expected.getValue(bssid))
                } / shared.size
                if (rssError > WIFI_MAX_MEAN_RSSI_ERROR_DBM) return@mapNotNull null
                WifiAnchorCandidate(
                    nodeId = fingerprint.nodeId,
                    routeIndex = routeIndex,
                    distanceFromCurrent = distanceFromCurrent,
                    rssError = rssError,
                )
            }
        if (matchedAnchors.isEmpty()) return null

        val withinRadius = matchedAnchors.filter { it.distanceFromCurrent <= WIFI_AUTO_SNAP_RADIUS_METRES }
        return withinRadius.minWithOrNull(
            compareBy<WifiAnchorCandidate> { it.distanceFromCurrent }.thenBy { it.rssError },
        )?.nodeId
    }

    private data class WifiAnchorCandidate(
        val nodeId: String,
        val routeIndex: Int,
        val distanceFromCurrent: Double,
        val rssError: Double,
    )

    fun clearWifiStatus() {
        mutableState.update { it.copy(wifiCorrectionStatus = null) }
    }

    fun openDestinationPicker() = mutableState.update {
        it.copy(destinationPickerOpen = true, destinationSearchQuery = "", destinationCategory = null)
    }

    fun closeDestinationPicker() = mutableState.update { it.copy(destinationPickerOpen = false) }

    fun updateDestinationSearch(query: String) = mutableState.update { it.copy(destinationSearchQuery = query) }

    fun selectDestinationCategory(category: DestinationCategory?) =
        mutableState.update { it.copy(destinationCategory = category) }

    fun selectDestination(nodeId: String) {
        val graph = mutableState.value.graph ?: return
        if (nodeId !in graph.nodes || graph.nodes.getValue(nodeId).type == NodeType.JUNCTION) {
            mutableState.update { it.copy(selectionError = SelectionError.INVALID_DESTINATION) }
            return
        }
        mutableState.update { current ->
            current.copy(
                selectedDestinationId = nodeId,
                destinationPickerOpen = false,
                recentDestinationIds = (listOf(nodeId) + current.recentDestinationIds.filterNot { it == nodeId })
                    .take(MAX_RECENT_DESTINATIONS),
                selectionError = null,
                routeError = null,
            )
        }
        recalculateRoute()
    }

    /** Updates the snapped position and reroutes only after the configured off-route distance is exceeded. */
    fun onPositionSnappedToNode(nodeId: String) {
        val current = mutableState.value
        val graph = current.graph ?: return
        if (nodeId !in graph.nodes) {
            mutableState.update { it.copy(selectionError = SelectionError.INVALID_START) }
            return
        }

        val shouldReroute = current.route?.let { route ->
            RouteDeviationDetector.shouldReroute(graph, route.nodeIds, nodeId)
        } ?: true
        mutableState.update {
            it.copy(
                currentPositionNodeId = nodeId,
                selectedStartId = if (shouldReroute) nodeId else it.selectedStartId,
                routeError = null,
            )
        }
        if (shouldReroute) recalculateRoute()
    }

    fun finishNavigation() {
        routeJob?.cancel()
        wifiJob?.cancel()
        mutableState.update {
            it.copy(
                selectedDestinationId = null,
                route = null,
                routeGuidance = null,
                routeStepIndex = 0,
                routeLoading = false,
                routeError = null,
                wifiChecking = false,
                wifiCorrectionStatus = null,
            )
        }
    }

    fun selectNearestExit() {
        val current = mutableState.value
        val graph = current.graph ?: return
        val startId = current.currentPositionNodeId ?: current.selectedStartId ?: return
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            mutableState.update { it.copy(routeLoading = true, routeError = null) }
            try {
                val nearestExit = withContext(Dispatchers.Default) {
                    graph.nodes.values
                        .filter { it.type == NodeType.EXIT }
                        .map { exit -> pathfinder.findPath(graph, startId, exit.id) }
                        .minByOrNull(PathResult::distanceMetres)
                        ?: throw NoRouteException(startId, "any exit")
                }
                mutableState.update {
                    it.copy(
                        selectedDestinationId = nearestExit.nodeIds.last(),
                        destinationPickerOpen = false,
                        recentDestinationIds = (
                            listOf(nearestExit.nodeIds.last()) + it.recentDestinationIds
                                .filterNot { recentId -> recentId == nearestExit.nodeIds.last() }
                        ).take(MAX_RECENT_DESTINATIONS),
                        route = nearestExit,
                        routeGuidance = routeBuilder.build(graph, nearestExit),
                        routeStepIndex = 0,
                        routeLoading = false,
                        routeError = null,
                    )
                }
            } catch (error: NoRouteException) {
                mutableState.update { it.copy(routeLoading = false, routeError = error.message) }
            } catch (error: CancellationException) {
                throw error
            }
        }
    }

    private fun recalculateRoute() {
        routeJob?.cancel()
        val current = mutableState.value
        val graph = current.graph
        val startId = current.currentPositionNodeId ?: current.selectedStartId
        val destinationId = current.selectedDestinationId
        if (graph == null || startId == null || destinationId == null) {
            mutableState.update {
                it.copy(route = null, routeGuidance = null, routeLoading = false, routeError = null)
            }
            return
        }

        routeJob = viewModelScope.launch {
            mutableState.update { it.copy(routeLoading = true, routeError = null) }
            try {
                val route = withContext(Dispatchers.Default) {
                    pathfinder.findPath(graph, startId, destinationId)
                }
                val guidance = withContext(Dispatchers.Default) { routeBuilder.build(graph, route) }
                mutableState.update { state ->
                    if (
                        (state.currentPositionNodeId ?: state.selectedStartId) == startId &&
                        state.selectedDestinationId == destinationId
                    ) {
                        state.copy(
                            route = route,
                            routeGuidance = guidance,
                            routeStepIndex = 0,
                            routeLoading = false,
                            routeError = null,
                        )
                    } else {
                        state
                    }
                }
            } catch (error: NoRouteException) {
                mutableState.update {
                    it.copy(route = null, routeGuidance = null, routeLoading = false, routeError = error.message)
                }
            } catch (error: CancellationException) {
                throw error
            }
        }
    }

    private fun onPositionEstimate(estimate: PositionEstimate) {
        val current = mutableState.value
        val graph = current.graph ?: return
        val nearestNode = estimate.snap.nodeId?.let(graph.nodes::get) ?: graph.nodes[
            if (estimate.snap.edgeFraction <= NEAREST_EDGE_ENDPOINT_THRESHOLD) {
                estimate.snap.edgeFromNodeId
            } else {
                estimate.snap.edgeToNodeId
            },
        ] ?: return
        val route = current.route
        val deviated = route != null && RouteDeviationDetector.shouldReroute(
            graph = graph,
            routeNodeIds = route.nodeIds,
            positionXMetres = estimate.xMetres,
            positionYMetres = estimate.yMetres,
        )
        val shouldReroute = deviated && nearestNode.id != current.selectedStartId
        val stepIndex = if (route != null && current.routeGuidance != null) {
            RouteProgressTracker.currentStepIndex(
                graph,
                current.routeGuidance.simplifiedPath,
                estimate.xMetres,
                estimate.yMetres,
            )
        } else {
            current.routeStepIndex
        }
        mutableState.update {
            it.copy(
                positionEstimate = estimate,
                currentPositionNodeId = when {
                    shouldReroute -> nearestNode.id
                    estimate.snap.nodeId != null -> estimate.snap.nodeId
                    else -> it.currentPositionNodeId
                },
                selectedStartId = if (shouldReroute) nearestNode.id else it.selectedStartId,
                routeStepIndex = if (shouldReroute) 0 else maxOf(it.routeStepIndex, stepIndex),
                routeError = if (shouldReroute) null else it.routeError,
            )
        }
        if (shouldReroute) recalculateRoute()
    }

    private companion object {
        const val TAG = "HomeViewModel"
        const val MAX_RECENT_DESTINATIONS = 5
        const val NEAREST_EDGE_ENDPOINT_THRESHOLD = 0.5
        const val PERCENT_MULTIPLIER = 100
        const val STRONG_WIFI_RSSI_DBM = -85.0
        const val WIFI_MIN_SHARED_ACCESS_POINTS = 2
        const val WIFI_MAX_MEAN_RSSI_ERROR_DBM = 18.0
        const val WIFI_AUTO_SNAP_RADIUS_METRES = 10.0
        const val LIVE_WIFI_SCAN_INTERVAL_MILLIS = 20_000L
        const val LIVE_WIFI_THROTTLE_BACKOFF_MILLIS = 120_000L
        val WIFI_ANCHOR_NODE_IDS = setOf(
            "J01", "J02", "J05", "J08", "J12", "J15", "J17", "J20", "J23", "J26",
        )
    }
}

/** Status of an explicit on-demand Wi-Fi position correction attempt. */
sealed interface WifiCorrectionStatus {
    data class Applied(val confidencePercent: Int) : WifiCorrectionStatus
    data object NoFingerprintsSaved : WifiCorrectionStatus
    data object ScanThrottled : WifiCorrectionStatus
    data object NoMatchingAccessPoints : WifiCorrectionStatus
    data class LowConfidence(val confidencePercent: Int) : WifiCorrectionStatus
    data class ScanError(val reason: WifiScanException.Reason) : WifiCorrectionStatus
    data object StorageError : WifiCorrectionStatus
}

/** Home-page data and view state exposed to Compose. */
data class HomeUiState(
    val graph: VenueGraph? = null,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val settings: NavigatorSettings = NavigatorSettings(),
    val selectedStartId: String? = null,
    val currentPositionNodeId: String? = null,
    val positionEstimate: PositionEstimate? = null,
    val motionSensorAvailability: MotionSensorEvent.Availability? = null,
    val wifiChecking: Boolean = false,
    val wifiCorrectionStatus: WifiCorrectionStatus? = null,
    val selectedDestinationId: String? = null,
    val route: PathResult? = null,
    val routeGuidance: RouteGuidance? = null,
    val routeStepIndex: Int = 0,
    val routeLoading: Boolean = false,
    val routeError: String? = null,
    val selectionError: SelectionError? = null,
    val startPickerOpen: Boolean = false,
    val startSearchQuery: String = "",
    val destinationPickerOpen: Boolean = false,
    val destinationSearchQuery: String = "",
    val destinationCategory: DestinationCategory? = null,
    val recentDestinationIds: List<String> = emptyList(),
)

/** Groups used to help visitors find their manual starting point. */
enum class StartGroup {
    HOME_ZONE,
    HOSPITAL,
    STALLS,
    PAPER_PRESENTATION,
    SAR,
    ENTRANCES,
}

/** Destination filter categories available in the picker. */
enum class DestinationCategory {
    STALLS,
    HOSPITAL,
    HOME_ZONE,
    DEMOS,
    EXITS,
}

/** User selection error to be rendered using localized resources. */
enum class SelectionError {
    INVALID_START,
    INVALID_DESTINATION,
}

/** Assigns a node to a user-facing manual-start section. */
fun VenueNode.startGroup(graph: VenueGraph): StartGroup? = when (type) {
    NodeType.ENTRANCE, NodeType.EXIT -> StartGroup.ENTRANCES
    NodeType.JUNCTION -> null
    NodeType.ZONE -> zoneGroup(name)
    NodeType.ROOM -> when {
        name.contains(PAPER_PRESENTATION_KEYWORD, ignoreCase = true) -> StartGroup.PAPER_PRESENTATION
        name.equals(SAR_NAME, ignoreCase = true) -> StartGroup.SAR
        name.isStallOrDemoStall() -> StartGroup.STALLS
        else -> nearestZoneGroup(graph, this)
    }
}

/** Assigns a node to a searchable destination filter category. */
fun VenueNode.destinationCategory(graph: VenueGraph): DestinationCategory = when {
    type == NodeType.ENTRANCE || type == NodeType.EXIT -> DestinationCategory.EXITS
    name.isDemoLandmark() -> DestinationCategory.DEMOS
    name.isStallOrDemoStall() -> DestinationCategory.STALLS
    else -> when (nearestZoneGroup(graph, this)) {
        StartGroup.HOSPITAL -> DestinationCategory.HOSPITAL
        else -> DestinationCategory.HOME_ZONE
    }
}

private fun nearestZoneGroup(graph: VenueGraph, node: VenueNode): StartGroup {
    val nearestZone = graph.nodes.values
        .asSequence()
        .filter { it.type == NodeType.ZONE }
        .minByOrNull { zone ->
            hypot(zone.xMetres - node.xMetres, zone.yMetres - node.yMetres)
        }
    return nearestZone?.let { zoneGroup(it.name) } ?: StartGroup.STALLS
}

private fun zoneGroup(name: String): StartGroup =
    if (name.contains(HOSPITAL_KEYWORD, ignoreCase = true)) StartGroup.HOSPITAL else StartGroup.HOME_ZONE

private fun String.isStallOrDemoStall(): Boolean =
    contains(STALL_KEYWORD, ignoreCase = true) ||
        contains(JUICE_KEYWORD, ignoreCase = true) ||
        contains(COCONUT_KEYWORD, ignoreCase = true)

private fun String.isDemoLandmark(): Boolean =
    contains(INTERACTIVE_KEYWORD, ignoreCase = true) ||
        contains(PLATFORM_KEYWORD, ignoreCase = true) ||
        contains(PAPER_PRESENTATION_KEYWORD, ignoreCase = true) ||
        equals(SAR_NAME, ignoreCase = true)

private const val HOSPITAL_KEYWORD = "hospital"
private const val PAPER_PRESENTATION_KEYWORD = "paper presentation"
private const val SAR_NAME = "sar"
private const val STALL_KEYWORD = "stall"
private const val JUICE_KEYWORD = "juice"
private const val COCONUT_KEYWORD = "coconut"
private const val INTERACTIVE_KEYWORD = "interactive"
private const val PLATFORM_KEYWORD = "platform"
