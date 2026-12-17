package com.roboexpo.navigator.domain.positioning

import com.roboexpo.navigator.data.model.VenueGraph
import com.roboexpo.navigator.data.model.VenueNode
import javax.inject.Inject
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.sqrt

/** Estimates coarse venue coordinates with weighted k-NN over overlapping Wi-Fi BSSIDs. */
class WifiFingerprintPositioner @Inject constructor() : PositionEstimator {
    override fun estimate(
        graph: VenueGraph,
        readings: List<WifiScanReading>,
        fingerprints: List<NodeWifiFingerprint>,
    ): WifiPositionEstimate? {
        val observed = readings
            .filter { it.bssid.isNotBlank() }
            .filter { it.rssiDbm >= WEAK_AP_RSSI_THRESHOLD_DBM }
            .associate { it.bssid.trim().uppercase(Locale.ROOT) to it.rssiDbm.toDouble() }
        if (observed.isEmpty()) return null

        val candidates = fingerprints.mapNotNull { fingerprint ->
            val node = graph.nodes[fingerprint.nodeId] ?: return@mapNotNull null
            val expected = fingerprint.accessPoints
                .filter { it.bssid.isNotBlank() }
                .filter { it.averageRssiDbm >= WEAK_AP_RSSI_THRESHOLD_DBM }
                .associate { it.bssid.trim().uppercase(Locale.ROOT) to it.averageRssiDbm }
            compareSignals(observed, expected)?.let { comparison ->
                Candidate(node, comparison.distance, comparison.sharedCount)
            }
        }.sortedBy(Candidate::distance)
            .take(NEIGHBOUR_COUNT)
        if (candidates.isEmpty()) return null

        val weighted = candidates.map { candidate ->
            val weight = 1.0 / (candidate.distance * candidate.distance + DISTANCE_EPSILON)
            candidate to weight
        }
        val totalWeight = weighted.sumOf { it.second }
        val x = weighted.sumOf { (candidate, weight) -> candidate.node.xMetres * weight } / totalWeight
        val y = weighted.sumOf { (candidate, weight) -> candidate.node.yMetres * weight } / totalWeight
        val meanDistance = weighted.sumOf { (candidate, weight) -> candidate.distance * weight } / totalWeight
        val maxShared = candidates.maxOf(Candidate::sharedCount)
        val support = (maxShared / MIN_SHARED_BSSIDS_FOR_FULL_SUPPORT).coerceAtMost(1.0)
        val ambiguity = if (candidates.size > 1) {
            val scoreGap = (candidates[1].distance - candidates[0].distance).coerceAtLeast(0.0)
            MIN_AMBIGUITY_CONFIDENCE +
                (1.0 - MIN_AMBIGUITY_CONFIDENCE) * (scoreGap / AMBIGUITY_SCORE_GAP_FOR_FULL_CONFIDENCE)
                    .coerceAtMost(1.0)
        } else {
            SINGLE_CANDIDATE_CONFIDENCE
        }
        val confidence = (support * ambiguity / (1.0 + meanDistance / RSSI_ERROR_FOR_LOW_CONFIDENCE))
            .coerceIn(0.0, 1.0)

        return WifiPositionEstimate(
            xMetres = x,
            yMetres = y,
            confidence = confidence,
            matchedAccessPointCount = maxShared,
            snap = GraphPositionSnapper.snap(graph, x, y),
        )
    }

    private fun compareSignals(
        observed: Map<String, Double>,
        expected: Map<String, Double>,
    ): SignalComparison? {
        val sharedBssids = observed.keys.intersect(expected.keys)
        if (sharedBssids.isEmpty()) return null
        val missingCount = observed.keys.union(expected.keys).size - sharedBssids.size
        val squaredError = sharedBssids.sumOf { bssid ->
            val delta = observed.getValue(bssid) - expected.getValue(bssid)
            delta * delta
        }
        val penalizedMeanSquare = (
            squaredError + missingCount * MISSING_BSSID_PENALTY_DB * MISSING_BSSID_PENALTY_DB
            ) / (sharedBssids.size + missingCount)
        return SignalComparison(sqrt(penalizedMeanSquare), sharedBssids.size)
    }

    private data class Candidate(
        val node: VenueNode,
        val distance: Double,
        val sharedCount: Int,
    )

    private data class SignalComparison(val distance: Double, val sharedCount: Int)

    private companion object {
        const val NEIGHBOUR_COUNT = 3
        const val WEAK_AP_RSSI_THRESHOLD_DBM = -85.0
        const val MISSING_BSSID_PENALTY_DB = 20.0
        const val MIN_SHARED_BSSIDS_FOR_FULL_SUPPORT = 1.0
        const val RSSI_ERROR_FOR_LOW_CONFIDENCE = 25.0
        const val AMBIGUITY_SCORE_GAP_FOR_FULL_CONFIDENCE = 20.0
        const val MIN_AMBIGUITY_CONFIDENCE = 0.5
        const val SINGLE_CANDIDATE_CONFIDENCE = 0.75
        const val DISTANCE_EPSILON = 1.0
    }
}

/** Projects Wi-Fi coordinates onto the nearest walkable edge in the venue graph. */
object GraphPositionSnapper {
    fun snap(graph: VenueGraph, xMetres: Double, yMetres: Double): GraphPositionSnap {
        require(xMetres.isFinite() && yMetres.isFinite()) { "Position coordinates must be finite." }
        val closest = graph.edges.minByOrNull { edge ->
            val from = graph.nodes.getValue(edge.fromId)
            val to = graph.nodes.getValue(edge.toId)
            project(from, to, xMetres, yMetres).distanceMetres
        }?.let { edge ->
            project(graph.nodes.getValue(edge.fromId), graph.nodes.getValue(edge.toId), xMetres, yMetres)
        }
        if (closest != null) return closest

        val nearestNode = graph.nodes.values.minBy { node ->
            hypot(node.xMetres - xMetres, node.yMetres - yMetres)
        }
        return GraphPositionSnap(
            xMetres = nearestNode.xMetres,
            yMetres = nearestNode.yMetres,
            distanceMetres = hypot(nearestNode.xMetres - xMetres, nearestNode.yMetres - yMetres),
            edgeFromNodeId = nearestNode.id,
            edgeToNodeId = nearestNode.id,
            edgeFraction = 0.0,
            nodeId = nearestNode.id,
        )
    }

    private fun project(
        from: VenueNode,
        to: VenueNode,
        xMetres: Double,
        yMetres: Double,
    ): GraphPositionSnap {
        val dx = to.xMetres - from.xMetres
        val dy = to.yMetres - from.yMetres
        val lengthSquared = dx * dx + dy * dy
        val fraction = if (lengthSquared == 0.0) {
            0.0
        } else {
            (((xMetres - from.xMetres) * dx + (yMetres - from.yMetres) * dy) / lengthSquared)
                .coerceIn(0.0, 1.0)
        }
        val snappedX = from.xMetres + fraction * dx
        val snappedY = from.yMetres + fraction * dy
        val nodeId = when {
            fraction <= ENDPOINT_FRACTION_EPSILON -> from.id
            fraction >= 1.0 - ENDPOINT_FRACTION_EPSILON -> to.id
            else -> null
        }
        return GraphPositionSnap(
            xMetres = snappedX,
            yMetres = snappedY,
            distanceMetres = hypot(xMetres - snappedX, yMetres - snappedY),
            edgeFromNodeId = from.id,
            edgeToNodeId = to.id,
            edgeFraction = fraction,
            nodeId = nodeId,
        )
    }

    private const val ENDPOINT_FRACTION_EPSILON = 1e-6
}
