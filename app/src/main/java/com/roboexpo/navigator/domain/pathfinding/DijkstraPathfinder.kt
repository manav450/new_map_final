package com.roboexpo.navigator.domain.pathfinding

import com.roboexpo.navigator.data.model.VenueGraph

/** Dijkstra pathfinder used as an independent shortest-path implementation and test oracle. */
class DijkstraPathfinder : Pathfinder {
    override fun findPath(graph: VenueGraph, startId: String, destinationId: String): PathResult {
        requireKnownNodes(graph, startId, destinationId)
        if (startId == destinationId) return PathResult(listOf(startId), 0.0, 0.0)

        val costs = mutableMapOf(startId to 0.0)
        val predecessors = mutableMapOf<String, String>()
        val frontier = BinaryMinHeap(QUEUE_COMPARATOR)
        frontier.add(DijkstraQueueEntry(startId, 0.0))

        while (!frontier.isEmpty) {
            val current = checkNotNull(frontier.removeMin())
            if (current.costMetres > costs.getValue(current.nodeId)) continue
            if (current.nodeId == destinationId) {
                return buildResult(reconstructPath(predecessors, startId, destinationId), current.costMetres)
            }

            graph.adjacency.getValue(current.nodeId).forEach { connection ->
                val nextCost = current.costMetres + connection.distanceMetres
                if (nextCost < costs.getOrDefault(connection.nodeId, Double.POSITIVE_INFINITY)) {
                    costs[connection.nodeId] = nextCost
                    predecessors[connection.nodeId] = current.nodeId
                    frontier.add(DijkstraQueueEntry(connection.nodeId, nextCost))
                }
            }
        }

        throw NoRouteException(startId, destinationId)
    }

    private companion object {
        val QUEUE_COMPARATOR = compareBy<DijkstraQueueEntry> { it.costMetres }.thenBy { it.nodeId }
    }
}

private data class DijkstraQueueEntry(
    val nodeId: String,
    val costMetres: Double,
)
