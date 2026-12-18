package com.roboexpo.navigator.ui

import com.roboexpo.navigator.data.GraphRepository
import com.roboexpo.navigator.data.model.EdgeDefinition
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import com.roboexpo.navigator.data.settings.InMemorySharedPreferences
import com.roboexpo.navigator.data.settings.PositioningMode
import com.roboexpo.navigator.data.settings.SettingsRepository
import com.roboexpo.navigator.data.settings.SharedPreferencesSettingsRepository
import com.roboexpo.navigator.domain.pathfinding.AStarPathfinder
import com.roboexpo.navigator.domain.positioning.FusionEngine
import com.roboexpo.navigator.domain.positioning.MotionSensorEvent
import com.roboexpo.navigator.domain.positioning.MotionSensorProvider
import com.roboexpo.navigator.domain.positioning.NodeWifiFingerprint
import com.roboexpo.navigator.domain.positioning.PositionSource
import com.roboexpo.navigator.domain.positioning.WifiAccessPointFingerprint
import com.roboexpo.navigator.domain.positioning.WifiFingerprintPositioner
import com.roboexpo.navigator.domain.positioning.WifiFingerprintStore
import com.roboexpo.navigator.domain.positioning.WifiScanBatch
import com.roboexpo.navigator.domain.positioning.WifiScanProvider
import com.roboexpo.navigator.domain.positioning.WifiScanReading
import com.roboexpo.navigator.domain.route.RouteBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun qrOnlyModeDisablesMotionAndWifiCorrections() = runTest {
        val motionProvider = FakeMotionSensorProvider()
        val settingsRepo = SharedPreferencesSettingsRepository.createForTesting(InMemorySharedPreferences())
        val viewModel = createViewModel(
            settingsRepo = settingsRepo,
            motionProvider = motionProvider,
        )
        awaitUntil { viewModel.state.value.graph != null }

        viewModel.selectStart("A", source = PositionSource.QR)
        viewModel.startMotionTracking()
        viewModel.checkWifiPosition()
        advanceUntilIdle()

        assertFalse(motionProvider.observed)
        assertNull(viewModel.state.value.wifiCorrectionStatus)
        assertEquals(PositionSource.QR, viewModel.state.value.positionEstimate?.source)
    }

    @Test
    fun wifiAssistedModeAppliesFreshWifiCorrectionWithoutStartingMotion() = runTest {
        val motionProvider = FakeMotionSensorProvider()
        val scanProvider = FakeWifiScanProvider()
        val fingerprintStore = FakeWifiFingerprintStore(
            listOf(
                NodeWifiFingerprint(
                    nodeId = "J01",
                    accessPoints = listOf(
                        WifiAccessPointFingerprint("AA:BB:CC:DD:EE:01", "Expo", -50.0, 3),
                        WifiAccessPointFingerprint("AA:BB:CC:DD:EE:02", "Expo", -60.0, 3),
                        WifiAccessPointFingerprint("AA:BB:CC:DD:EE:03", "Expo", -65.0, 3),
                    ),
                ),
            ),
        )
        val settingsRepo = SharedPreferencesSettingsRepository.createForTesting(InMemorySharedPreferences())
        settingsRepo.setPositioningMode(PositioningMode.WIFI_ASSISTED)
        val viewModel = createViewModel(
            settingsRepo = settingsRepo,
            motionProvider = motionProvider,
            scanProvider = scanProvider,
            fingerprintStore = fingerprintStore,
        )
        awaitUntil { viewModel.state.value.graph != null }

        viewModel.selectStart("A", source = PositionSource.QR)
        viewModel.selectDestination("C")
        awaitUntil { viewModel.state.value.route != null }
        viewModel.startMotionTracking()
        advanceUntilIdle()
        assertFalse(motionProvider.observed)

        scanProvider.nextBatch = WifiScanBatch(
            accessPoints = listOf(
                WifiScanReading("AA:BB:CC:DD:EE:01", "Expo", -50),
                WifiScanReading("AA:BB:CC:DD:EE:02", "Expo", -60),
                WifiScanReading("AA:BB:CC:DD:EE:03", "Expo", -65),
            ),
            isFresh = true,
        )
        viewModel.checkWifiPosition()
        awaitUntil { viewModel.state.value.wifiCorrectionStatus != null }
        assertTrue(
            "Wi-Fi status was ${viewModel.state.value.wifiCorrectionStatus}",
            viewModel.state.value.wifiCorrectionStatus is WifiCorrectionStatus.Applied,
        )
        assertEquals(PositionSource.FUSED, viewModel.state.value.positionEstimate?.source)
    }

    @Test
    fun liveWifiModeScansAndCorrectsAutomaticallyWhileMapIsOpen() = runTest {
        val scanProvider = FakeWifiScanProvider().apply {
            nextBatch = WifiScanBatch(
                accessPoints = listOf(
                    WifiScanReading("AA:BB:CC:DD:EE:01", "Expo", -50),
                    WifiScanReading("AA:BB:CC:DD:EE:02", "Expo", -60),
                    WifiScanReading("AA:BB:CC:DD:EE:03", "Expo", -65),
                ),
                isFresh = true,
            )
        }
        val fingerprints = FakeWifiFingerprintStore(
            listOf(
                NodeWifiFingerprint(
                    nodeId = "J01",
                    accessPoints = listOf(
                        WifiAccessPointFingerprint("AA:BB:CC:DD:EE:01", "Expo", -50.0, 3),
                        WifiAccessPointFingerprint("AA:BB:CC:DD:EE:02", "Expo", -60.0, 3),
                        WifiAccessPointFingerprint("AA:BB:CC:DD:EE:03", "Expo", -65.0, 3),
                    ),
                ),
            ),
        )
        val settingsRepo = SharedPreferencesSettingsRepository.createForTesting(InMemorySharedPreferences())
        settingsRepo.setPositioningMode(PositioningMode.LIVE_WIFI)
        val viewModel = createViewModel(
            settingsRepo = settingsRepo,
            scanProvider = scanProvider,
            fingerprintStore = fingerprints,
        )
        awaitUntil { viewModel.state.value.graph != null }
        viewModel.selectStart("A", source = PositionSource.QR)
        viewModel.selectDestination("C")
        awaitUntil { viewModel.state.value.route != null }

        viewModel.startMotionTracking()
        val deadline = System.currentTimeMillis() + 5_000L
        while (
            viewModel.state.value.wifiCorrectionStatus !is WifiCorrectionStatus.Applied &&
            System.currentTimeMillis() < deadline
        ) {
            runCurrent()
            Thread.sleep(10L)
        }
        runCurrent()
        assertTrue(viewModel.state.value.wifiCorrectionStatus is WifiCorrectionStatus.Applied)

        assertEquals(1, scanProvider.scanCount)
        assertEquals("J01", viewModel.state.value.positionEstimate?.snap?.nodeId)
        viewModel.stopMotionTracking()
    }

    @Test
    fun wifiAndMotionModeStartsAndStopsMotionTrackingWithModeChanges() = runTest {
        val motionProvider = FakeMotionSensorProvider()
        val settingsRepo = SharedPreferencesSettingsRepository.createForTesting(InMemorySharedPreferences())
        settingsRepo.setPositioningMode(PositioningMode.WIFI_AND_MOTION)
        val viewModel = createViewModel(
            settingsRepo = settingsRepo,
            motionProvider = motionProvider,
        )
        awaitUntil { viewModel.state.value.graph != null }

        viewModel.selectStart("A", source = PositionSource.QR)
        viewModel.startMotionTracking()
        awaitUntil { viewModel.state.value.motionSensorAvailability != null }

        assertTrue(motionProvider.observed)
        assertNotNull(viewModel.state.value.motionSensorAvailability)

        settingsRepo.setPositioningMode(PositioningMode.QR_ONLY)
        advanceUntilIdle()
        assertNull(viewModel.state.value.motionSensorAvailability)

        viewModel.stopMotionTracking()
    }

    private fun TestScope.awaitUntil(predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000L
        while (!predicate() && System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            if (!predicate()) Thread.sleep(10L)
        }
        advanceUntilIdle()
        assertTrue("Timed out waiting for expected state.", predicate())
    }

    private fun createViewModel(
        settingsRepo: SettingsRepository,
        motionProvider: FakeMotionSensorProvider = FakeMotionSensorProvider(),
        scanProvider: FakeWifiScanProvider = FakeWifiScanProvider(),
        fingerprintStore: FakeWifiFingerprintStore = FakeWifiFingerprintStore(emptyList()),
    ): HomeViewModel {
        val graph = VenueGraph.create(
            nodes = listOf(
                VenueNode("A", NodeType.ENTRANCE, "Main Entrance", 0.0, 0.0, "NAV:A"),
                VenueNode("J01", NodeType.JUNCTION, "Junction 01", 5.0, 0.0, "NAV:J01"),
                VenueNode("C", NodeType.ROOM, "Stall-01", 10.0, 0.0, "NAV:C"),
            ),
            edgeDefinitions = listOf(EdgeDefinition("A", "J01"), EdgeDefinition("J01", "C")),
        )
        return HomeViewModel(
            graphRepository = GraphRepository.fromLoader { graph },
            pathfinder = AStarPathfinder(),
            routeBuilder = RouteBuilder(),
            positioningEngine = FusionEngine(),
            motionSensorProvider = motionProvider,
            wifiScanProvider = scanProvider,
            wifiFingerprintStore = fingerprintStore,
            positionEstimator = WifiFingerprintPositioner(),
            settingsRepository = settingsRepo,
        )
    }
}

private class FakeMotionSensorProvider : MotionSensorProvider {
    var observed = false

    override fun observe(): Flow<MotionSensorEvent> = flow {
        observed = true
        emit(
            MotionSensorEvent.Availability(
                stepSensorAvailable = true,
                accelerometerFallbackAvailable = false,
                headingSensorAvailable = true,
            ),
        )
        emit(MotionSensorEvent.HeadingChanged(90.0))
    }
}

private class FakeWifiScanProvider : WifiScanProvider {
    var nextBatch: WifiScanBatch = WifiScanBatch(emptyList(), isFresh = true)
    var scanCount = 0

    override suspend fun scan(): WifiScanBatch {
        scanCount += 1
        return nextBatch
    }
}

private class FakeWifiFingerprintStore(
    private val items: List<NodeWifiFingerprint>,
) : WifiFingerprintStore {
    override suspend fun save(fingerprint: NodeWifiFingerprint) = Unit

    override suspend fun getAll(): List<NodeWifiFingerprint> = items

    override suspend fun exportJson(): String = "[]"

    override suspend fun importJson(json: String) = Unit
}
