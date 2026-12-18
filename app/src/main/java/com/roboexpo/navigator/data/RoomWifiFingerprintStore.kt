package com.roboexpo.navigator.data

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.core.content.edit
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
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject

/** Persists averaged Wi-Fi surveys in Room and transfers them as validated JSON. */
class RoomWifiFingerprintStore @Inject constructor(
    private val dao: WifiFingerprintDao,
    @param:ApplicationContext private val context: Context,
) : WifiFingerprintStore {
    private val gson = Gson()
    private val codec = WifiFingerprintJsonCodec(gson)

    override suspend fun getAll(): List<NodeWifiFingerprint> = withStorageErrors {
        ensureBundledFingerprintsLoaded()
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

    private suspend fun ensureBundledFingerprintsLoaded() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_BUNDLED_FINGERPRINTS_LOADED, false)) return
        if (dao.getAll().isNotEmpty()) return

        val json = try {
            context.assets.open(BUNDLED_FINGERPRINTS_FILE).bufferedReader().use { it.readText() }
        } catch (_: IOException) {
            return
        }
        val fingerprints = try {
            codec.decode(json)
        } catch (error: WifiFingerprintFormatException) {
            throw WifiFingerprintStorageException("Bundled Wi-Fi fingerprints are invalid.", error)
        }
        if (fingerprints.isNotEmpty()) {
            dao.upsertAll(fingerprints.map(::toEntity))
            prefs.edit { putBoolean(KEY_BUNDLED_FINGERPRINTS_LOADED, true) }
        }
    }

    private companion object {
        const val PREFS_NAME = "wifi_fingerprint_bundle"
        const val KEY_BUNDLED_FINGERPRINTS_LOADED = "bundled_fingerprints_loaded"
        const val BUNDLED_FINGERPRINTS_FILE = "expo_wifi_fingerprints.json"
    }
}
