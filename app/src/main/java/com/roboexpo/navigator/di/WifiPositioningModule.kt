package com.roboexpo.navigator.di

import com.roboexpo.navigator.domain.positioning.FusionEngine
import com.roboexpo.navigator.domain.positioning.MotionSensorProvider
import com.roboexpo.navigator.domain.positioning.PositionEstimator
import com.roboexpo.navigator.domain.positioning.PositioningEngine
import com.roboexpo.navigator.domain.positioning.WifiFingerprintPositioner
import com.roboexpo.navigator.domain.positioning.WifiScanProvider
import com.roboexpo.navigator.positioning.AndroidMotionSensorProvider
import com.roboexpo.navigator.positioning.AndroidWifiScanProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds the system Wi-Fi scanner behind its domain interface. */
@Module
@InstallIn(SingletonComponent::class)
abstract class WifiPositioningModule {
    @Binds
    @Singleton
    abstract fun bindWifiScanProvider(provider: AndroidWifiScanProvider): WifiScanProvider

    @Binds
    @Singleton
    abstract fun bindPositionEstimator(positioner: WifiFingerprintPositioner): PositionEstimator

    @Binds
    @Singleton
    abstract fun bindPositioningEngine(engine: FusionEngine): PositioningEngine

    @Binds
    @Singleton
    abstract fun bindMotionSensorProvider(provider: AndroidMotionSensorProvider): MotionSensorProvider
}
