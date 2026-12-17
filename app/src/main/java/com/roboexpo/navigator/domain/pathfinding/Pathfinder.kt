package com.roboexpo.navigator.domain.pathfinding

import com.roboexpo.navigator.data.model.VenueGraph

/** Finds a shortest walkable route in the venue graph. */
interface Pathfinder {
    /** Returns the shortest route between two graph nodes. */
    fun findPath(graph: VenueGraph, startId: String, destinationId: String): PathResult
}

/** A node sequence, its total walkable distance, and estimated walking time. */
data class PathResult(
    val nodeIds: List<String>,
    val distanceMetres: Double,
    val estimatedWalkingSeconds: Double,
)

/** Shared routing constants used by pathfinders. */
object RoutingConstants {
    /** Baseline indoor walking speed used for route ETA. */
    const val WALKING_SPEED_METRES_PER_SECOND = 1.2
}

/** A requested start or destination node does not exist in the graph. */
class UnknownNodeException(nodeId: String) :
    IllegalArgumentException("Unknown venue node '$nodeId'.")

/** No walkable graph route exists between the requested nodes. */
class NoRouteException(startId: String, destinationId: String) :
    IllegalStateException("No walkable route exists from '$startId' to '$destinationId'.")
