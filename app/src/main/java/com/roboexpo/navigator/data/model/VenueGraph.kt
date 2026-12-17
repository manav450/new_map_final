package com.roboexpo.navigator.data.model

import kotlin.math.hypot

/** One undirected, walkable graph edge with a load-time Euclidean weight. */
data class GraphEdge(
    val fromId: String,
    val toId: String,
    val distanceMetres: Double,
)

/** One neighbouring node and the distance of the walkable connection to it. */
data class GraphConnection(
    val nodeId: String,
    val distanceMetres: Double,
)

/** Immutable venue graph and its undirected adjacency list. */
class VenueGraph private constructor(
    val nodes: Map<String, VenueNode>,
    val edges: List<GraphEdge>,
    val adjacency: Map<String, List<GraphConnection>>,
) {
    companion object {
        /**
         * Validates venue data and builds an undirected adjacency list.
         *
         * @throws GraphValidationException if node IDs, coordinates, edges, or connectivity are invalid.
         */
        fun create(nodes: List<VenueNode>, edgeDefinitions: List<EdgeDefinition>): VenueGraph {
            if (nodes.isEmpty()) {
                throw GraphValidationException("The venue must contain at least one node.")
            }

            val nodesById = linkedMapOf<String, VenueNode>()
            nodes.forEach { node ->
                if (node.id.isBlank()) {
                    throw GraphValidationException("A node has a blank ID.")
                }
                if (nodesById.put(node.id, node) != null) {
                    throw GraphValidationException("Duplicate node ID '${node.id}'.")
                }
                if (!node.xMetres.isFinite() || !node.yMetres.isFinite()) {
                    throw GraphValidationException("Node '${node.id}' has a non-finite coordinate.")
                }
            }

            val adjacency = nodesById.keys.associateWith { mutableListOf<GraphConnection>() }
            val edges = mutableListOf<GraphEdge>()
            val seenEdges = mutableSetOf<Set<String>>()

            edgeDefinitions.forEach { definition ->
                val from = nodesById[definition.fromId]
                    ?: throw GraphValidationException("Edge references unknown node '${definition.fromId}'.")
                val to = nodesById[definition.toId]
                    ?: throw GraphValidationException("Edge references unknown node '${definition.toId}'.")
                if (from.id == to.id) {
                    throw GraphValidationException("Self-edge at node '${from.id}' is not allowed.")
                }
                if (!seenEdges.add(setOf(from.id, to.id))) {
                    throw GraphValidationException("Duplicate edge between '${from.id}' and '${to.id}'.")
                }

                val distance = hypot(from.xMetres - to.xMetres, from.yMetres - to.yMetres)
                edges += GraphEdge(from.id, to.id, distance)
                adjacency.getValue(from.id) += GraphConnection(to.id, distance)
                adjacency.getValue(to.id) += GraphConnection(from.id, distance)
            }

            val connectedNodeIds = linkedSetOf(nodesById.keys.first())
            val pending = ArrayDeque<String>().apply { add(connectedNodeIds.first()) }
            while (pending.isNotEmpty()) {
                adjacency.getValue(pending.removeFirst()).forEach { connection ->
                    if (connectedNodeIds.add(connection.nodeId)) {
                        pending.addLast(connection.nodeId)
                    }
                }
            }
            if (connectedNodeIds.size != nodesById.size) {
                val unreachable = nodesById.keys - connectedNodeIds
                throw GraphValidationException(
                    "The venue graph is disconnected; unreachable nodes: ${unreachable.joinToString()}.",
                )
            }

            return VenueGraph(
                nodes = nodesById.toMap(),
                edges = edges.toList(),
                adjacency = adjacency.mapValues { (_, connections) -> connections.toList() },
            )
        }
    }
}

/** CSV representation of one undirected walkable connection. */
data class EdgeDefinition(val fromId: String, val toId: String)

/** Invalid venue graph data with a human-readable diagnostic. */
class GraphValidationException(message: String) : IllegalArgumentException(message)
