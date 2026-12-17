package com.roboexpo.navigator.data.model

/** A named navigable point in the venue, with coordinates in metres. */
data class VenueNode(
    val id: String,
    val type: NodeType,
    val name: String,
    val xMetres: Double,
    val yMetres: Double,
    val qrPayload: String?,
)

/** Supported kinds of venue node. */
enum class NodeType {
    ENTRANCE,
    EXIT,
    ROOM,
    ZONE,
    JUNCTION,
}
