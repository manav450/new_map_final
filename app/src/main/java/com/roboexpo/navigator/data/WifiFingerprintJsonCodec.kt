package com.roboexpo.navigator.data

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.roboexpo.navigator.domain.positioning.NodeWifiFingerprint
import com.roboexpo.navigator.domain.positioning.WifiAccessPointFingerprint
import com.roboexpo.navigator.domain.positioning.WifiFingerprintFormatException
import java.util.Locale

/** Encodes versioned survey files and validates imported Wi-Fi fingerprint JSON. */
internal class WifiFingerprintJsonCodec(
    private val gson: Gson = Gson(),
) {
    fun encode(fingerprints: List<NodeWifiFingerprint>): String {
        validateFingerprints(fingerprints)
        return gson.toJson(
            FingerprintDocument(
                schemaVersion = SCHEMA_VERSION,
                fingerprints = fingerprints.map { fingerprint ->
                    FingerprintDto(
                        nodeId = fingerprint.nodeId,
                        accessPoints = fingerprint.accessPoints.map { accessPoint ->
                            AccessPointDto(
                                bssid = accessPoint.bssid,
                                ssid = accessPoint.ssid,
                                averageRssiDbm = accessPoint.averageRssiDbm,
                                observationCount = accessPoint.observationCount,
                            )
                        },
                    )
                },
            ),
        )
    }

    fun decode(json: String): List<NodeWifiFingerprint> {
        if (json.isBlank()) throw WifiFingerprintFormatException("The selected JSON file is empty.")
        val document = try {
            gson.fromJson(json, FingerprintDocument::class.java)
        } catch (error: JsonParseException) {
            throw WifiFingerprintFormatException("The selected file is not valid fingerprint JSON.", error)
        } ?: throw WifiFingerprintFormatException("The selected JSON file has no document.")

        if (document.schemaVersion != SCHEMA_VERSION) {
            throw WifiFingerprintFormatException("Unsupported fingerprint JSON version.")
        }
        val encodedFingerprints = document.fingerprints
            ?: throw WifiFingerprintFormatException("The JSON document has no fingerprints list.")
        val fingerprints = encodedFingerprints.map { fingerprint ->
            val nodeId = fingerprint.nodeId?.takeIf(String::isNotBlank)
                ?: throw WifiFingerprintFormatException("A fingerprint is missing its node ID.")
            val accessPoints = fingerprint.accessPoints
                ?: throw WifiFingerprintFormatException("Fingerprint '$nodeId' has no access point list.")
            NodeWifiFingerprint(
                nodeId = nodeId,
                accessPoints = accessPoints.map { accessPoint ->
                    WifiAccessPointFingerprint(
                        bssid = accessPoint.bssid
                            ?: throw WifiFingerprintFormatException("Fingerprint '$nodeId' has an AP without a BSSID."),
                        ssid = accessPoint.ssid.orEmpty(),
                        averageRssiDbm = accessPoint.averageRssiDbm
                            ?: throw WifiFingerprintFormatException("Fingerprint '$nodeId' has an AP without an RSSI."),
                        observationCount = accessPoint.observationCount
                            ?: throw WifiFingerprintFormatException(
                                "Fingerprint '$nodeId' has an AP without an observation count.",
                            ),
                    )
                },
            )
        }
        validateFingerprints(fingerprints)
        return fingerprints
    }

    private fun validateFingerprints(fingerprints: List<NodeWifiFingerprint>) {
        val nodeIds = mutableSetOf<String>()
        fingerprints.forEach { fingerprint ->
            if (fingerprint.nodeId.isBlank() || !nodeIds.add(fingerprint.nodeId)) {
                throw WifiFingerprintFormatException("Fingerprint node IDs must be non-empty and unique.")
            }
            if (fingerprint.accessPoints.isEmpty()) {
                throw WifiFingerprintFormatException("Fingerprint '${fingerprint.nodeId}' has no access points.")
            }
            val bssids = mutableSetOf<String>()
            fingerprint.accessPoints.forEach { accessPoint ->
                val bssid = accessPoint.bssid.trim().uppercase(Locale.ROOT)
                if (!BSSID_PATTERN.matches(bssid) || !bssids.add(bssid)) {
                    throw WifiFingerprintFormatException(
                        "Fingerprint '${fingerprint.nodeId}' has an invalid or duplicate BSSID.",
                    )
                }
                if (!accessPoint.averageRssiDbm.isFinite() || accessPoint.averageRssiDbm !in MIN_RSSI..MAX_RSSI) {
                    throw WifiFingerprintFormatException(
                        "Fingerprint '${fingerprint.nodeId}' has an invalid RSSI value.",
                    )
                }
                if (accessPoint.observationCount < 1) {
                    throw WifiFingerprintFormatException(
                        "Fingerprint '${fingerprint.nodeId}' has an invalid observation count.",
                    )
                }
            }
        }
    }

    private data class FingerprintDocument(
        val schemaVersion: Int? = null,
        val fingerprints: List<FingerprintDto>? = null,
    )

    private data class FingerprintDto(
        val nodeId: String? = null,
        val accessPoints: List<AccessPointDto>? = null,
    )

    private data class AccessPointDto(
        val bssid: String? = null,
        val ssid: String? = null,
        val averageRssiDbm: Double? = null,
        val observationCount: Int? = null,
    )

    private companion object {
        const val SCHEMA_VERSION = 1
        const val MIN_RSSI = -127.0
        const val MAX_RSSI = 0.0
        val BSSID_PATTERN = Regex("(?:[A-F0-9]{2}:){5}[A-F0-9]{2}")
    }
}
