package com.roboexpo.navigator.domain.positioning

import com.roboexpo.navigator.data.model.VenueGraph

/** Estimates a coarse venue position from a Wi-Fi observation and saved node fingerprints. */
interface PositionEstimator {
    fun estimate(
        graph: VenueGraph,
        readings: List<WifiScanReading>,
        fingerprints: List<NodeWifiFingerprint>,
    ): WifiPositionEstimate?
}
