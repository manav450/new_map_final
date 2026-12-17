package com.roboexpo.navigator.domain.pathfinding

import com.roboexpo.navigator.data.model.VenueGraph

internal fun requireKnownNodes(graph: VenueGraph, startId: String, destinationId: String) {
    if (startId !in graph.nodes) throw UnknownNodeException(startId)
    if (destinationId !in graph.nodes) throw UnknownNodeException(destinationId)
}

internal fun buildResult(nodeIds: List<String>, distanceMetres: Double) = PathResult(
    nodeIds = nodeIds,
    distanceMetres = distanceMetres,
    estimatedWalkingSeconds = distanceMetres / RoutingConstants.WALKING_SPEED_METRES_PER_SECOND,
)

internal fun reconstructPath(
    predecessors: Map<String, String>,
    startId: String,
    destinationId: String,
): List<String> {
    val reversePath = mutableListOf(destinationId)
    var currentId = destinationId
    while (currentId != startId) {
        currentId = predecessors[currentId] ?: throw NoRouteException(startId, destinationId)
        reversePath += currentId
    }
    return reversePath.asReversed()
}
