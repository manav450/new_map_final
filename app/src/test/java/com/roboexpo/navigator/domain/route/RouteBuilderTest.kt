package com.roboexpo.navigator.domain.route

import com.roboexpo.navigator.data.model.EdgeDefinition
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import com.roboexpo.navigator.domain.pathfinding.PathResult
import com.roboexpo.navigator.domain.pathfinding.RoutingConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class RouteBuilderTest {
    @Test
    fun collapsesStraightJunctionsAndDescribesTurnsWithNamedLandmarks() {
        val graph = graph()
        val path = PathResult(
            listOf("START", "J01", "J02", "DEST"),
            4.0,
            4.0 / RoutingConstants.WALKING_SPEED_METRES_PER_SECOND,
        )

        val guidance = RouteBuilder().build(graph, path)

        assertEquals(listOf("START", "J02", "DEST"), guidance.simplifiedPath)
        assertEquals(Maneuver.RIGHT, guidance.steps.first().maneuver)
        assertEquals(2.0, guidance.steps.first().distanceMetres, 0.0)
        assertEquals("Stall-04", guidance.steps.first().landmarkName)
        assertTrue(guidance.steps.first().instruction.contains("turn right toward Stall-04"))
        assertEquals(Maneuver.ARRIVE, guidance.steps.last().maneuver)
        assertEquals(2.0, guidance.steps.last().distanceMetres, 0.0)
    }

    @Test
    fun routeAtDestinationHasArrivalWithoutMovement() {
        val graph = VenueGraph.create(
            nodes = listOf(node("DEST", NodeType.ROOM, 0.0, 0.0)),
            edgeDefinitions = emptyList(),
        )

        val guidance = RouteBuilder().build(graph, PathResult(listOf("DEST"), 0.0, 0.0))

        assertEquals(listOf("DEST"), guidance.simplifiedPath)
        assertEquals(Maneuver.ARRIVE, guidance.steps.single().maneuver)
        assertEquals(0.0, guidance.steps.single().distanceMetres, 0.0)
    }

    @Test
    fun usesTheSpecifiedTurnAngleBoundaries() {
        assertEquals(listOf("START", "DEST"), guidanceForTurn(19.0).simplifiedPath)
        assertEquals(Maneuver.RIGHT, guidanceForTurn(20.0).steps.first().maneuver)
        assertEquals(Maneuver.RIGHT, guidanceForTurn(135.0).steps.first().maneuver)
        assertEquals(Maneuver.U_TURN, guidanceForTurn(136.0).steps.first().maneuver)
        assertEquals(Maneuver.LEFT, guidanceForTurn(-90.0).steps.first().maneuver)
    }

    private fun graph() = VenueGraph.create(
        nodes = listOf(
            node("START", NodeType.ENTRANCE, 0.0, 0.0),
            node("J01", NodeType.JUNCTION, 1.0, 0.0),
            node("J02", NodeType.JUNCTION, 2.0, 0.0),
            node("DEST", NodeType.ROOM, 2.0, 2.0, "Stall-04"),
        ),
        edgeDefinitions = listOf(
            EdgeDefinition("START", "J01"),
            EdgeDefinition("J01", "J02"),
            EdgeDefinition("J02", "DEST"),
        ),
    )

    private fun node(id: String, type: NodeType, x: Double, y: Double, name: String = id) = VenueNode(
        id = id,
        type = type,
        name = name,
        xMetres = x,
        yMetres = y,
        qrPayload = null,
    )

    private fun guidanceForTurn(turnDegrees: Double): RouteGuidance {
        val bearingRadians = Math.toRadians(90.0 + turnDegrees)
        val destinationX = 1.0 + sin(bearingRadians)
        val destinationY = -cos(bearingRadians)
        val graph = VenueGraph.create(
            nodes = listOf(
                node("START", NodeType.ENTRANCE, 0.0, 0.0),
                node("JUNCTION", NodeType.JUNCTION, 1.0, 0.0),
                node("DEST", NodeType.ROOM, destinationX, destinationY),
            ),
            edgeDefinitions = listOf(
                EdgeDefinition("START", "JUNCTION"),
                EdgeDefinition("JUNCTION", "DEST"),
            ),
        )
        return RouteBuilder().build(
            graph,
            PathResult(
                listOf("START", "JUNCTION", "DEST"),
                2.0,
                2.0 / RoutingConstants.WALKING_SPEED_METRES_PER_SECOND,
            ),
        )
    }
}
