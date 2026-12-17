package com.roboexpo.navigator.domain.positioning

import java.util.Locale
/** One access point averaged across the scans that observed it. */
data class WifiAccessPointFingerprint(
    val bssid: String,
    val ssid: String,
    val averageRssiDbm: Double,
    val observationCount: Int,
)

/** Wi-Fi survey results associated with one venue node. */
data class NodeWifiFingerprint(
    val nodeId: String,
    val accessPoints: List<WifiAccessPointFingerprint>,
)

/** One access point observed in a single Android Wi-Fi scan. */
data class WifiScanReading(
    val bssid: String,
    val ssid: String,
    val rssiDbm: Int,
)

/** A batch of scan readings and whether Android delivered a fresh scan. */
data class WifiScanBatch(
    val accessPoints: List<WifiScanReading>,
    val isFresh: Boolean,
)

/** A coarse Wi-Fi estimate and its closest walkable graph location. */
data class WifiPositionEstimate(
    val xMetres: Double,
    val yMetres: Double,
    val confidence: Double,
    val matchedAccessPointCount: Int,
    val snap: GraphPositionSnap,
)

/** Closest point on a walkable edge, or a node when the graph has no edges. */
data class GraphPositionSnap(
    val xMetres: Double,
    val yMetres: Double,
    val distanceMetres: Double,
    val edgeFromNodeId: String,
    val edgeToNodeId: String,
    val edgeFraction: Double,
    val nodeId: String?,
)

/** A clear failure from Android's Wi-Fi scanning API. */
class WifiScanException(
    val reason: Reason,
    message: String,
) : Exception(message) {
    enum class Reason {
        PERMISSION_REQUIRED,
        WIFI_DISABLED,
        LOCATION_DISABLED,
        NO_ACCESS_POINTS,
        SCAN_TIMEOUT,
        SCAN_FAILED,
    }
}

/** Failure while reading, validating, or writing local Wi-Fi fingerprint data. */
class WifiFingerprintStorageException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Invalid or unsupported fingerprint JSON document. */
class WifiFingerprintFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Averages repeated scans, keeping each AP's mean RSSI and observation count. */
object WifiFingerprintAverager {
    fun average(nodeId: String, scans: List<List<WifiScanReading>>): NodeWifiFingerprint {
        require(nodeId.isNotBlank()) { "A fingerprint needs a node ID." }
        require(scans.isNotEmpty()) { "At least one scan is required." }

        val accessPoints = scans
            .flatten()
            .groupBy { it.bssid.trim().uppercase(Locale.ROOT) }
            .map { (bssid, readings) ->
                require(BSSID_PATTERN.matches(bssid)) { "A scan contains an invalid BSSID." }
                require(readings.all { it.rssiDbm in MIN_RSSI_DBM..MAX_RSSI_DBM }) {
                    "A scan contains an invalid RSSI value."
                }
                WifiAccessPointFingerprint(
                    bssid = bssid,
                    ssid = readings.groupingBy(WifiScanReading::ssid)
                        .eachCount()
                        .maxByOrNull { it.value }
                        ?.key
                        .orEmpty(),
                    averageRssiDbm = readings.map(WifiScanReading::rssiDbm).average(),
                    observationCount = readings.size,
                )
            }
            .sortedBy(WifiAccessPointFingerprint::bssid)

        require(accessPoints.isNotEmpty()) { "The scans did not contain any access points." }
        return NodeWifiFingerprint(nodeId, accessPoints)
    }

    private const val MIN_RSSI_DBM = -127
    private const val MAX_RSSI_DBM = 0
    private val BSSID_PATTERN = Regex("(?:[A-F0-9]{2}:){5}[A-F0-9]{2}")
}
