package com.roboexpo.navigator.domain.positioning

/** Local persistence contract for venue Wi-Fi surveys. */
interface WifiFingerprintStore {
    suspend fun getAll(): List<NodeWifiFingerprint>

    suspend fun save(fingerprint: NodeWifiFingerprint)

    /** Merges imported fingerprints by node ID, replacing matching nodes only. */
    suspend fun importJson(json: String)

    suspend fun exportJson(): String
}

/** Provides Android Wi-Fi scan results to survey and positioning flows. */
interface WifiScanProvider {
    suspend fun scan(): WifiScanBatch
}
