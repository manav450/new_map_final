package com.roboexpo.navigator.domain.pathfinding

import com.roboexpo.navigator.data.model.VenueGraph
import kotlin.math.hypot

/** Detects when a map-matched position has moved far enough from the active route to reroute. */
object RouteDeviationDetector {
    /** Maximum route offset tolerated before a reroute is requested. */
    const val REROUTE_DISTANCE_METRES = 4.0

    /** Returns true when the snapped node lies strictly farther than the reroute threshold. */
    fun shouldReroute(
        graph: VenueGraph,
        routeNodeIds: List<String>,
        snappedNodeId: String,
    ): Boolean {
        val snappedNode = graph.nodes[snappedNodeId] ?: throw UnknownNodeException(snappedNodeId)
        return shouldReroute(graph, routeNodeIds, snappedNode.xMetres, snappedNode.yMetres)
    }

    /** Returns true when a continuous map position lies strictly farther than the threshold. */
    fun shouldReroute(
        graph: VenueGraph,
        routeNodeIds: List<String>,
        positionXMetres: Double,
        positionYMetres: Double,
    ): Boolean {
        require(routeNodeIds.isNotEmpty()) { "An active route must contain at least one node." }
        require(positionXMetres.isFinite() && positionYMetres.isFinite()) {
            "Position coordinates must be finite."
        }
        val routeNodes = routeNodeIds.map { nodeId ->
            graph.nodes[nodeId] ?: throw UnknownNodeException(nodeId)
        }
        val minimumDistance = when (routeNodes.size) {
            1 -> distance(
                positionXMetres,
                positionYMetres,
                routeNodes.single().xMetres,
                routeNodes.single().yMetres,
            )
            else -> routeNodes.zipWithNext().minOf { (from, to) ->
                distanceToSegment(
                    pointX = positionXMetres,
                    pointY = positionYMetres,
                    startX = from.xMetres,
                    startY = from.yMetres,
                    endX = to.xMetres,
                    endY = to.yMetres,
                )
            }
        }
        return minimumDistance > REROUTE_DISTANCE_METRES
    }

    private fun distanceToSegment(
        pointX: Double,
        pointY: Double,
        startX: Double,
        startY: Double,
        endX: Double,
        endY: Double,
    ): Double {
        val segmentX = endX - startX
        val segmentY = endY - startY
        val segmentLengthSquared = segmentX * segmentX + segmentY * segmentY
        if (segmentLengthSquared == 0.0) return distance(pointX, pointY, startX, startY)

        val projection = (
            (pointX - startX) * segmentX + (pointY - startY) * segmentY
            ) / segmentLengthSquared
        val clampedProjection = projection.coerceIn(MIN_SEGMENT_PROJECTION, MAX_SEGMENT_PROJECTION)
        val closestX = startX + clampedProjection * segmentX
        val closestY = startY + clampedProjection * segmentY
        return distance(pointX, pointY, closestX, closestY)
    }

    private fun distance(fromX: Double, fromY: Double, toX: Double, toY: Double): Double =
        hypot(fromX - toX, fromY - toY)

    private const val MIN_SEGMENT_PROJECTION = 0.0
    private const val MAX_SEGMENT_PROJECTION = 1.0
}
