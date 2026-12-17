package com.roboexpo.navigator.domain.positioning

import com.roboexpo.navigator.data.model.EdgeDefinition
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiFingerprintPositionerTest {
    private val positioner = WifiFingerprintPositioner()
    private val graph = VenueGraph.create(
        nodes = listOf(
            VenueNode("A", NodeType.ROOM, "A", 0.0, 0.0, null),
            VenueNode("B", NodeType.ROOM, "B", 10.0, 0.0, null),
            VenueNode("C", NodeType.ROOM, "C", 20.0, 0.0, null),
        ),
        edgeDefinitions = listOf(EdgeDefinition("A", "B"), EdgeDefinition("B", "C")),
    )

    @Test
    fun missingAccessPointsArePenalizedAndEstimateIsSnappedToWalkableEdge() {
        val estimate = positioner.estimate(
            graph = graph,
            readings = listOf(
                WifiScanReading("AA:AA:AA:AA:AA:01", "one", -50),
                WifiScanReading("AA:AA:AA:AA:AA:02", "two", -60),
            ),
            fingerprints = listOf(
                fingerprint("A", "AA:AA:AA:AA:AA:01" to -50.0, "AA:AA:AA:AA:AA:02" to -60.0),
                fingerprint("B", "AA:AA:AA:AA:AA:01" to -50.0),
                fingerprint("C", "AA:AA:AA:AA:AA:01" to -90.0, "AA:AA:AA:AA:AA:02" to -90.0),
            ),
        )

        requireNotNull(estimate)
        assertTrue("The exact fingerprint should outweigh missing and distant APs.", estimate.xMetres < 4.0)
        assertEquals(0.0, estimate.snap.yMetres, 0.0)
        assertEquals(0.0, estimate.snap.distanceMetres, 1e-6)
        assertTrue(estimate.confidence in 0.0..1.0)
    }

    @Test
    fun returnsNullWhenThereAreNoSharedBssids() {
        val result = positioner.estimate(
            graph,
            listOf(WifiScanReading("AA:AA:AA:AA:AA:01", "one", -50)),
            listOf(fingerprint("A", "BB:BB:BB:BB:BB:01" to -50.0)),
        )

        assertNull(result)
    }

    @Test
    fun snapperProjectsToEdgeAndIdentifiesAnEndpointNode() {
        val edgeSnap = GraphPositionSnapper.snap(graph, 5.0, 4.0)
        val nodeSnap = GraphPositionSnapper.snap(graph, 0.0, 1.0)

        assertEquals(5.0, edgeSnap.xMetres, 0.0)
        assertEquals(0.0, edgeSnap.yMetres, 0.0)
        assertEquals(4.0, edgeSnap.distanceMetres, 0.0)
        assertNull(edgeSnap.nodeId)
        assertEquals("A", nodeSnap.nodeId)
    }

    private fun fingerprint(nodeId: String, vararg accessPoints: Pair<String, Double>) =
        NodeWifiFingerprint(
            nodeId,
            accessPoints.map { (bssid, rssi) -> WifiAccessPointFingerprint(bssid, "", rssi, 3) },
        )
}
