package com.roboexpo.navigator.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/** Queries and updates locally stored node fingerprints. */
@Dao
interface WifiFingerprintDao {
    @Query("SELECT * FROM wifi_fingerprints ORDER BY nodeId")
    suspend fun getAll(): List<WifiFingerprintEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(fingerprints: List<WifiFingerprintEntity>)

    @Transaction
    suspend fun merge(fingerprints: List<WifiFingerprintEntity>) {
        upsertAll(fingerprints)
    }
}
