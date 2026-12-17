package com.roboexpo.navigator.domain.pathfinding

import com.roboexpo.navigator.data.model.VenueGraph
import javax.inject.Inject
import kotlin.math.hypot

/** A* pathfinder using Euclidean distance as an admissible heuristic. */
class AStarPathfinder @Inject constructor() : Pathfinder {
    override fun findPath(graph: VenueGraph, startId: String, destinationId: String): PathResult {
        requireKnownNodes(graph, startId, destinationId)
        if (startId == destinationId) return PathResult(listOf(startId), 0.0, 0.0)

        val destination = graph.nodes.getValue(destinationId)
        val costs = mutableMapOf(startId to 0.0)
        val predecessors = mutableMapOf<String, String>()
        val frontier = BinaryMinHeap(QUEUE_COMPARATOR)
        frontier.add(AStarQueueEntry(startId, 0.0, heuristic(graph, startId, destinationId)))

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
                    frontier.add(
                        AStarQueueEntry(
                            nodeId = connection.nodeId,
                            costMetres = nextCost,
                            priorityMetres = nextCost + heuristic(graph, connection.nodeId, destinationId),
                        ),
                    )
                }
            }
        }

        throw NoRouteException(startId, destinationId)
    }

    private fun heuristic(graph: VenueGraph, nodeId: String, destinationId: String): Double {
        val node = graph.nodes.getValue(nodeId)
        val destination = graph.nodes.getValue(destinationId)
        return hypot(node.xMetres - destination.xMetres, node.yMetres - destination.yMetres)
    }

    private companion object {
        val QUEUE_COMPARATOR = compareBy<AStarQueueEntry> { it.priorityMetres }
            .thenBy { it.costMetres }
            .thenBy { it.nodeId }
    }
}

private data class AStarQueueEntry(
    val nodeId: String,
    val costMetres: Double,
    val priorityMetres: Double,
)
