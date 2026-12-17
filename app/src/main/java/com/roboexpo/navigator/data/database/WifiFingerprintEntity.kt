package com.roboexpo.navigator.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Room row containing the serialized access-point averages for one venue node. */
@Entity(tableName = "wifi_fingerprints")
data class WifiFingerprintEntity(
    @PrimaryKey val nodeId: String,
    val accessPointsJson: String,
)
