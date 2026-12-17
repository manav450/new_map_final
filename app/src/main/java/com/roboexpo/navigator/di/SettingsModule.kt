package com.roboexpo.navigator.di

import com.roboexpo.navigator.data.settings.SettingsRepository
import com.roboexpo.navigator.data.settings.SharedPreferencesSettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds the persistent user settings repository. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SettingsModule {
    @Binds
    @Singleton
    abstract fun bindSettingsRepository(repository: SharedPreferencesSettingsRepository): SettingsRepository
}
