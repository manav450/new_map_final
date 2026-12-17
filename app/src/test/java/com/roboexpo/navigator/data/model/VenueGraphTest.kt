package com.roboexpo.navigator.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class VenueGraphTest {
    @Test
    fun buildsUndirectedAdjacencyAndEuclideanWeights() {
        val graph = VenueGraph.create(
            nodes = listOf(node("A", 0.0, 0.0), node("B", 3.0, 4.0)),
            edgeDefinitions = listOf(EdgeDefinition("A", "B")),
        )

        assertEquals(5.0, graph.edges.single().distanceMetres, 0.0)
        assertEquals(5.0, graph.adjacency.getValue("A").single().distanceMetres, 0.0)
        assertEquals("A", graph.adjacency.getValue("B").single().nodeId)
    }

    @Test
    fun rejectsDuplicateIds() {
        val error = assertThrows(GraphValidationException::class.java) {
            VenueGraph.create(
                nodes = listOf(node("A", 0.0, 0.0), node("A", 1.0, 1.0)),
                edgeDefinitions = emptyList(),
            )
        }

        assertEquals("Duplicate node ID 'A'.", error.message)
    }

    @Test
    fun rejectsEdgesToUnknownNodes() {
        val error = assertThrows(GraphValidationException::class.java) {
            VenueGraph.create(
                nodes = listOf(node("A", 0.0, 0.0)),
                edgeDefinitions = listOf(EdgeDefinition("A", "MISSING")),
            )
        }

        assertEquals("Edge references unknown node 'MISSING'.", error.message)
    }

    @Test
    fun rejectsDisconnectedGraphs() {
        val error = assertThrows(GraphValidationException::class.java) {
            VenueGraph.create(
                nodes = listOf(node("A", 0.0, 0.0), node("B", 1.0, 1.0), node("C", 2.0, 2.0)),
                edgeDefinitions = listOf(EdgeDefinition("A", "B")),
            )
        }

        assertEquals("The venue graph is disconnected; unreachable nodes: C.", error.message)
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
