package com.roboexpo.navigator.domain.positioning

import com.roboexpo.navigator.data.model.EdgeDefinition
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FusionEngineTest {
    private val graph = VenueGraph.create(
        nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 10.0, 0.0),
            node("C", 10.0, 10.0),
            node("D", 9.0, 1.0),
            node("E", 0.0, 1.0),
        ),
        edgeDefinitions = listOf(
            EdgeDefinition("A", "B"),
            EdgeDefinition("B", "C"),
            EdgeDefinition("C", "D"),
            EdgeDefinition("D", "E"),
        ),
    )

    @Test
    fun qrAnchorOverridesPdrAndResetsConfidenceAndUncertainty() {
        val engine = FusionEngine()
        engine.anchor(graph, "A", PositionSource.MANUAL)
        engine.updateHeading(90.0)
        engine.onStepDetected()
        assertTrue(requireNotNull(engine.estimates.value).xMetres > 0.0)

        engine.anchor(graph, "C", PositionSource.QR)
        val estimate = requireNotNull(engine.estimates.value)

        assertEquals(10.0, estimate.xMetres, 0.0)
        assertEquals(10.0, estimate.yMetres, 0.0)
        assertEquals(1.0, estimate.confidence, 0.0)
        assertEquals(0.0, estimate.uncertaintyMetres, 0.0)
        assertEquals(PositionSource.QR, estimate.source)
    }

    @Test
    fun pdrStaysOnWalkableEdgesInsteadOfJumpingToNearbyParallelCorridor() {
        val engine = FusionEngine()
        engine.anchor(graph, "A", PositionSource.MANUAL)
        engine.updateHeading(90.0)
        engine.onStepDetected()
        val current = requireNotNull(engine.estimates.value).snap

        val advanced = GraphConstrainedMotionMatcher.advance(
            graph = graph,
            current = current,
            targetXMetres = 5.7,
            targetYMetres = 1.0,
            headingDegrees = 90.0,
            maxTravelMetres = 0.7,
        )

        assertEquals("A", advanced.edgeFromNodeId)
        assertEquals("B", advanced.edgeToNodeId)
        assertEquals(0.0, advanced.yMetres, 0.0)
        assertTrue(advanced.xMetres <= current.xMetres + 0.7 + 1e-9)
    }

    @Test
    fun wifiCorrectionIsBoundedAndFusedAlongWalkableEdges() {
        val engine = FusionEngine()
        engine.anchor(graph, "A", PositionSource.MANUAL)
        val rawWifiPosition = GraphPositionSnapper.snap(graph, 9.0, 1.0)

        engine.correctWithWifi(
            WifiPositionEstimate(
                xMetres = 9.0,
                yMetres = 1.0,
                confidence = 0.9,
                matchedAccessPointCount = 4,
                snap = rawWifiPosition,
            ),
        )

        val estimate = requireNotNull(engine.estimates.value)
        assertEquals(PositionSource.FUSED, estimate.source)
        assertTrue(estimate.xMetres <= 1.5 + 1e-9)
        assertEquals(0.0, estimate.yMetres, 0.0)
        assertNotNull(estimate.snap.edgeFromNodeId)
    }

    private fun node(id: String, x: Double, y: Double) = VenueNode(
        id = id,
        type = NodeType.JUNCTION,
        name = id,
        xMetres = x,
        yMetres = y,
        qrPayload = null,
    )
}
