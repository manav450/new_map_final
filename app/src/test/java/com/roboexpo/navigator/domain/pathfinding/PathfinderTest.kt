package com.roboexpo.navigator.domain.pathfinding

import com.roboexpo.navigator.data.csv.VenueCsvParser
import com.roboexpo.navigator.data.model.EdgeDefinition
import com.roboexpo.navigator.data.model.GraphValidationException
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PathfinderTest {
    private val aStar = AStarPathfinder()
    private val dijkstra = DijkstraPathfinder()

    @Test
    fun astarAndDijkstraHaveEqualCostForEveryVenueNodePair() {
        val graph = loadVenueGraph()

        graph.nodes.keys.forEach { startId ->
            graph.nodes.keys.forEach { destinationId ->
                val aStarResult = aStar.findPath(graph, startId, destinationId)
                val dijkstraResult = dijkstra.findPath(graph, startId, destinationId)

                assertEquals(
                    "$startId to $destinationId",
                    dijkstraResult.distanceMetres,
                    aStarResult.distanceMetres,
                    COST_TOLERANCE_METRES,
                )
                assertEquals(
                    "$startId to $destinationId",
                    aStarResult.distanceMetres / RoutingConstants.WALKING_SPEED_METRES_PER_SECOND,
                    aStarResult.estimatedWalkingSeconds,
                    COST_TOLERANCE_METRES,
                )
                aStarResult.nodeIds.zipWithNext().forEach { (fromId, toId) ->
                    assertTrue(
                        "$fromId -> $toId must be a listed walkable edge",
                        graph.adjacency.getValue(fromId).any { it.nodeId == toId },
                    )
                }
            }
        }
    }

    @Test
    fun sameStartAndDestinationReturnsZeroDistance() {
        val graph = loadVenueGraph()

        val result = aStar.findPath(graph, "E01", "E01")

        assertEquals(listOf("E01"), result.nodeIds)
        assertEquals(0.0, result.distanceMetres, 0.0)
        assertEquals(0.0, result.estimatedWalkingSeconds, 0.0)
    }

    @Test
    fun unknownStartOrDestinationIsRejected() {
        val graph = loadVenueGraph()

        assertThrows(UnknownNodeException::class.java) {
            aStar.findPath(graph, "UNKNOWN", "E01")
        }
        assertThrows(UnknownNodeException::class.java) {
            dijkstra.findPath(graph, "E01", "UNKNOWN")
        }
    }

    @Test
    fun disconnectedVenueGraphIsRejectedDuringGraphValidation() {
        val error = assertThrows(GraphValidationException::class.java) {
            VenueGraph.create(
                nodes = listOf(node("A", 0.0, 0.0), node("B", 1.0, 0.0)),
                edgeDefinitions = emptyList(),
            )
        }

        assertTrue(error.message.orEmpty().contains("disconnected"))
    }

    private fun loadVenueGraph(): VenueGraph {
        val nodes = resource(NODES_RESOURCE).use { VenueCsvParser.parseNodes(it.reader().readText()) }
        val edges = resource(EDGES_RESOURCE).use { VenueCsvParser.parseEdges(it.reader().readText()) }
        return VenueGraph.create(nodes, edges)
    }

    private fun resource(name: String) =
        checkNotNull(javaClass.classLoader?.getResourceAsStream(name)) { "Missing test resource '$name'." }

    private fun node(id: String, x: Double, y: Double) = VenueNode(
        id = id,
        type = NodeType.JUNCTION,
        name = id,
        xMetres = x,
        yMetres = y,
        qrPayload = null,
    )

    private companion object {
        const val NODES_RESOURCE = "nodes.csv"
        const val EDGES_RESOURCE = "edges.csv"
        const val COST_TOLERANCE_METRES = 1e-9
    }
}
