package com.roboexpo.navigator.domain.route

import com.roboexpo.navigator.data.model.EdgeDefinition
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteProgressTrackerTest {
    @Test
    fun selectsTheClosestRouteSegmentForTheNextInstruction() {
        val graph = VenueGraph.create(
            nodes = listOf(
                node("A", 0.0, 0.0),
                node("B", 10.0, 0.0),
                node("C", 10.0, 10.0),
            ),
            edgeDefinitions = listOf(EdgeDefinition("A", "B"), EdgeDefinition("B", "C")),
        )

        assertEquals(0, RouteProgressTracker.currentStepIndex(graph, listOf("A", "B", "C"), 7.0, 0.0))
        assertEquals(1, RouteProgressTracker.currentStepIndex(graph, listOf("A", "B", "C"), 10.0, 7.0))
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
