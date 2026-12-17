package com.roboexpo.navigator.domain.pathfinding

import com.roboexpo.navigator.data.model.EdgeDefinition
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteDeviationDetectorTest {
    @Test
    fun requestsRerouteOnlyWhenSnappedNodeIsMoreThanFourMetresFromRoute() {
        val graph = graph()

        assertFalse(RouteDeviationDetector.shouldReroute(graph, ROUTE, "ON_ROUTE"))
        assertFalse(RouteDeviationDetector.shouldReroute(graph, ROUTE, "AT_THRESHOLD"))
        assertTrue(RouteDeviationDetector.shouldReroute(graph, ROUTE, "OFF_ROUTE"))
    }

    @Test
    fun continuousEstimateUsesTheSameStrictFourMetreThreshold() {
        val graph = graph()

        assertFalse(RouteDeviationDetector.shouldReroute(graph, ROUTE, 5.0, 4.0))
        assertTrue(RouteDeviationDetector.shouldReroute(graph, ROUTE, 5.0, 4.1))
    }

    private fun graph() = VenueGraph.create(
        nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 10.0, 0.0),
            node("ON_ROUTE", 5.0, 0.0),
            node("AT_THRESHOLD", 5.0, RouteDeviationDetector.REROUTE_DISTANCE_METRES),
            node("OFF_ROUTE", 5.0, ROUTE_DEVIATION_METRES),
        ),
        edgeDefinitions = listOf(
            EdgeDefinition("A", "B"),
            EdgeDefinition("A", "ON_ROUTE"),
            EdgeDefinition("A", "AT_THRESHOLD"),
            EdgeDefinition("A", "OFF_ROUTE"),
        ),
    )

    private fun node(id: String, x: Double, y: Double) = VenueNode(
        id = id,
        type = NodeType.JUNCTION,
        name = id,
        xMetres = x,
        yMetres = y,
        qrPayload = null,
    )

    private companion object {
        val ROUTE = listOf("A", "B")
        const val ROUTE_DEVIATION_METRES = 4.1
    }
}
