package com.roboexpo.navigator.data.database

import androidx.room.Database
import androidx.room.RoomDatabase

/** Offline Room database for venue-specific positioning surveys. */
@Database(entities = [WifiFingerprintEntity::class], version = 1, exportSchema = false)
abstract class NavigatorDatabase : RoomDatabase() {
    abstract fun wifiFingerprintDao(): WifiFingerprintDao
}
