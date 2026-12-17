package com.roboexpo.navigator.domain.positioning

/** Validates the venue QR format and extracts its node ID. */
object QrPayloadParser {
    /** Returns the node ID for a payload in the exact `NAV:<nodeId>` format, or null if malformed. */
    fun parseNodeId(payload: String?): String? =
        payload?.let { PAYLOAD_PATTERN.matchEntire(it)?.groupValues?.get(NODE_ID_GROUP) }

    private const val NODE_ID_GROUP = 1
    private val PAYLOAD_PATTERN = Regex("^NAV:([A-Za-z0-9_-]+)$")
}
