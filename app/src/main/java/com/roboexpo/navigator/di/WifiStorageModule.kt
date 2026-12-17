package com.roboexpo.navigator.di

import android.content.Context
import androidx.room.Room
import com.roboexpo.navigator.data.RoomWifiFingerprintStore
import com.roboexpo.navigator.data.database.NavigatorDatabase
import com.roboexpo.navigator.data.database.WifiFingerprintDao
import com.roboexpo.navigator.domain.positioning.WifiFingerprintStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Builds the local Room database and binds the survey store interface. */
@Module
@InstallIn(SingletonComponent::class)
object WifiDatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): NavigatorDatabase =
        Room.databaseBuilder(context, NavigatorDatabase::class.java, DATABASE_NAME).build()

    @Provides
    fun provideFingerprintDao(database: NavigatorDatabase): WifiFingerprintDao = database.wifiFingerprintDao()

    private const val DATABASE_NAME = "roboexpo-navigator.db"
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WifiStorageBindingModule {
    @Binds
    @Singleton
    abstract fun bindFingerprintStore(store: RoomWifiFingerprintStore): WifiFingerprintStore
}
