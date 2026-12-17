package com.roboexpo.navigator.domain.route

import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.domain.pathfinding.PathResult
import com.roboexpo.navigator.domain.pathfinding.RoutingConstants
import com.roboexpo.navigator.domain.pathfinding.UnknownNodeException
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Builds concise turn-by-turn guidance from a graph path. */
class RouteBuilder @Inject constructor() {
    /** Collapses straight junctions and creates distance-based instructions. */
    fun build(graph: VenueGraph, path: PathResult): RouteGuidance {
        require(path.nodeIds.isNotEmpty()) { "A route must contain at least one node." }
        path.nodeIds.firstOrNull { it !in graph.nodes }?.let { throw UnknownNodeException(it) }

        if (path.nodeIds.size == 1) {
            val destination = graph.nodes.getValue(path.nodeIds.single())
            return RouteGuidance(
                simplifiedPath = path.nodeIds,
                steps = listOf(RouteStep(0.0, Maneuver.ARRIVE, destination.name, "You have arrived at ${destination.name}.")),
            )
        }

        val simplifiedPath = collapseStraightJunctions(graph, path.nodeIds)
        val steps = simplifiedPath.indices.drop(1).map { index ->
            val fromIndex = path.nodeIds.indexOf(simplifiedPath[index - 1])
            val toIndex = path.nodeIds.indexOf(simplifiedPath[index])
            val distance = pathDistance(graph, path.nodeIds, fromIndex, toIndex)
            val target = graph.nodes.getValue(simplifiedPath[index])
            val maneuver = if (index == simplifiedPath.lastIndex) {
                Maneuver.ARRIVE
            } else {
                maneuverAt(graph, path.nodeIds, toIndex)
            }
            val landmark = if (maneuver == Maneuver.ARRIVE) {
                target.name
            } else {
                val nextNode = graph.nodes.getValue(path.nodeIds[toIndex + 1])
                nearestLandmark(graph, nextNode.xMetres, nextNode.yMetres)?.name ?: nextNode.name
            }
            RouteStep(distance, maneuver, landmark, instruction(distance, maneuver, landmark))
        }
        return RouteGuidance(simplifiedPath, steps)
    }

    private fun collapseStraightJunctions(graph: VenueGraph, nodeIds: List<String>): List<String> {
        if (nodeIds.size < MIN_PATH_SIZE_FOR_COLLAPSING) return nodeIds
        return buildList {
            add(nodeIds.first())
            for (index in 1 until nodeIds.lastIndex) {
                val node = graph.nodes.getValue(nodeIds[index])
                val change = bearingChange(graph, nodeIds[index - 1], nodeIds[index], nodeIds[index + 1])
                if (node.type != NodeType.JUNCTION || abs(change) >= STRAIGHT_TURN_THRESHOLD_DEGREES) {
                    add(node.id)
                }
            }
            add(nodeIds.last())
        }
    }

    private fun maneuverAt(graph: VenueGraph, path: List<String>, index: Int): Maneuver {
        val change = bearingChange(graph, path[index - 1], path[index], path[index + 1])
        return when {
            abs(change) < STRAIGHT_TURN_THRESHOLD_DEGREES -> Maneuver.STRAIGHT
            abs(change) > U_TURN_THRESHOLD_DEGREES -> Maneuver.U_TURN
            change > 0 -> Maneuver.RIGHT
            else -> Maneuver.LEFT
        }
    }

    private fun bearingChange(graph: VenueGraph, previousId: String, currentId: String, nextId: String): Double {
        val previous = graph.nodes.getValue(previousId)
        val current = graph.nodes.getValue(currentId)
        val next = graph.nodes.getValue(nextId)
        val incomingBearing = bearing(previous.xMetres, previous.yMetres, current.xMetres, current.yMetres)
        val outgoingBearing = bearing(current.xMetres, current.yMetres, next.xMetres, next.yMetres)
        return normalizeDegrees(outgoingBearing - incomingBearing)
    }

    private fun pathDistance(graph: VenueGraph, path: List<String>, fromIndex: Int, toIndex: Int): Double =
        (fromIndex until toIndex).sumOf { index ->
            val fromId = path[index]
            graph.adjacency.getValue(fromId)
                .firstOrNull { it.nodeId == path[index + 1] }
                ?.distanceMetres
                ?: error("Path contains non-adjacent nodes '$fromId' and '${path[index + 1]}'.")
        }

    private fun nearestLandmark(graph: VenueGraph, xMetres: Double, yMetres: Double) =
        graph.nodes.values
            .asSequence()
            .filter { it.type == NodeType.ZONE || it.type == NodeType.ROOM }
            .minByOrNull { hypot(it.xMetres - xMetres, it.yMetres - yMetres) }

    private fun instruction(distanceMetres: Double, maneuver: Maneuver, landmarkName: String): String {
        val formattedDistance = DISTANCE_FORMAT.format(distanceMetres)
        return when (maneuver) {
            Maneuver.STRAIGHT -> "Walk $formattedDistance m straight toward $landmarkName."
            Maneuver.LEFT -> "Walk $formattedDistance m, then turn left toward $landmarkName."
            Maneuver.RIGHT -> "Walk $formattedDistance m, then turn right toward $landmarkName."
            Maneuver.U_TURN -> "Walk $formattedDistance m, then make a U-turn toward $landmarkName."
            Maneuver.ARRIVE -> "Walk $formattedDistance m to $landmarkName."
        }
    }

    private fun bearing(fromX: Double, fromY: Double, toX: Double, toY: Double): Double =
        Math.toDegrees(atan2(toX - fromX, fromY - toY))

    private fun normalizeDegrees(degrees: Double): Double =
        ((degrees + FULL_CIRCLE_DEGREES + HALF_CIRCLE_DEGREES) % FULL_CIRCLE_DEGREES) - HALF_CIRCLE_DEGREES

    private companion object {
        const val MIN_PATH_SIZE_FOR_COLLAPSING = 3
        const val STRAIGHT_TURN_THRESHOLD_DEGREES = 20.0
        const val U_TURN_THRESHOLD_DEGREES = 135.0
        const val FULL_CIRCLE_DEGREES = 360.0
        const val HALF_CIRCLE_DEGREES = 180.0
        const val DISTANCE_DECIMAL_PLACES = 0
        val DISTANCE_FORMAT = "%.${DISTANCE_DECIMAL_PLACES}f"
    }
}

/** Guidance produced from a graph path. */
data class RouteGuidance(
    val simplifiedPath: List<String>,
    val steps: List<RouteStep>,
)

/** A walk segment ending with a turn or arrival action. */
data class RouteStep(
    val distanceMetres: Double,
    val maneuver: Maneuver,
    val landmarkName: String,
    val instruction: String,
)

/** Turn or arrival action at the end of one route segment. */
enum class Maneuver {
    STRAIGHT,
    LEFT,
    RIGHT,
    U_TURN,
    ARRIVE,
}
