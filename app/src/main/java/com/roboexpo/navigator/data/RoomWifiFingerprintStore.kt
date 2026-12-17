package com.roboexpo.navigator.data

import android.database.sqlite.SQLiteException
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import com.roboexpo.navigator.data.database.WifiFingerprintDao
import com.roboexpo.navigator.data.database.WifiFingerprintEntity
import com.roboexpo.navigator.domain.positioning.NodeWifiFingerprint
import com.roboexpo.navigator.domain.positioning.WifiAccessPointFingerprint
import com.roboexpo.navigator.domain.positioning.WifiFingerprintFormatException
import com.roboexpo.navigator.domain.positioning.WifiFingerprintStorageException
import com.roboexpo.navigator.domain.positioning.WifiFingerprintStore
import javax.inject.Inject

/** Persists averaged Wi-Fi surveys in Room and transfers them as validated JSON. */
class RoomWifiFingerprintStore @Inject constructor(
    private val dao: WifiFingerprintDao,
) : WifiFingerprintStore {
    private val gson = Gson()
    private val codec = WifiFingerprintJsonCodec(gson)

    override suspend fun getAll(): List<NodeWifiFingerprint> = withStorageErrors {
        dao.getAll().map(::toDomain)
    }

    override suspend fun save(fingerprint: NodeWifiFingerprint) = withStorageErrors {
        codec.encode(listOf(fingerprint))
        dao.upsertAll(listOf(toEntity(fingerprint)))
    }

    override suspend fun importJson(json: String) {
        val fingerprints = codec.decode(json)
        withStorageErrors {
            dao.upsertAll(fingerprints.map(::toEntity))
        }
    }

    override suspend fun exportJson(): String = codec.encode(getAll())

    private fun toEntity(fingerprint: NodeWifiFingerprint): WifiFingerprintEntity =
        WifiFingerprintEntity(
            nodeId = fingerprint.nodeId,
            accessPointsJson = gson.toJson(fingerprint.accessPoints),
        )

    private fun toDomain(entity: WifiFingerprintEntity): NodeWifiFingerprint {
        val accessPointsType = object : TypeToken<List<WifiAccessPointFingerprint>>() {}.type
        val accessPoints = try {
            gson.fromJson<List<WifiAccessPointFingerprint>>(entity.accessPointsJson, accessPointsType)
        } catch (error: JsonParseException) {
            throw WifiFingerprintStorageException("Stored fingerprint '${entity.nodeId}' is invalid.", error)
        } ?: throw WifiFingerprintStorageException("Stored fingerprint '${entity.nodeId}' is empty.")
        val fingerprint = NodeWifiFingerprint(entity.nodeId, accessPoints)
        try {
            codec.encode(listOf(fingerprint))
        } catch (error: WifiFingerprintFormatException) {
            throw WifiFingerprintStorageException("Stored fingerprint '${entity.nodeId}' is invalid.", error)
        }
        return fingerprint
    }

    private inline fun <T> withStorageErrors(operation: () -> T): T = try {
        operation()
    } catch (error: SQLiteException) {
        throw WifiFingerprintStorageException("Could not access locally stored Wi-Fi fingerprints.", error)
    }
}
