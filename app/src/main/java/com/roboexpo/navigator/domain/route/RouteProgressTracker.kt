package com.roboexpo.navigator.domain.route

import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.domain.pathfinding.UnknownNodeException
import kotlin.math.hypot

/** Finds the active route step by projecting a continuous position onto the simplified route. */
object RouteProgressTracker {
    fun currentStepIndex(
        graph: VenueGraph,
        simplifiedPath: List<String>,
        xMetres: Double,
        yMetres: Double,
    ): Int {
        require(simplifiedPath.isNotEmpty()) { "A route must contain at least one node." }
        require(xMetres.isFinite() && yMetres.isFinite()) { "Position coordinates must be finite." }
        val routeNodes = simplifiedPath.map { nodeId ->
            graph.nodes[nodeId] ?: throw UnknownNodeException(nodeId)
        }
        if (routeNodes.size == 1) return 0

        return routeNodes.zipWithNext().mapIndexed { index, (from, to) ->
            index to distanceToSegment(
                xMetres,
                yMetres,
                from.xMetres,
                from.yMetres,
                to.xMetres,
                to.yMetres,
            )
        }.minBy { it.second }.first
    }

    private fun distanceToSegment(
        pointX: Double,
        pointY: Double,
        startX: Double,
        startY: Double,
        endX: Double,
        endY: Double,
    ): Double {
        val dx = endX - startX
        val dy = endY - startY
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0) return hypot(pointX - startX, pointY - startY)
        val fraction = (((pointX - startX) * dx + (pointY - startY) * dy) / lengthSquared)
            .coerceIn(0.0, 1.0)
        return hypot(pointX - (startX + fraction * dx), pointY - (startY + fraction * dy))
    }
}
