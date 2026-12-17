package com.roboexpo.navigator.ui

import androidx.lifecycle.ViewModel
import com.roboexpo.navigator.data.settings.NavigatorSettings
import com.roboexpo.navigator.data.settings.PositioningMode
import com.roboexpo.navigator.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Exposes validated user preferences to the Settings screen. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    val settings: StateFlow<NavigatorSettings> = settingsRepository.settings

    fun setVoiceEnabled(enabled: Boolean) = settingsRepository.setVoiceEnabled(enabled)

    fun setUseMetricUnits(metric: Boolean) = settingsRepository.setUseMetricUnits(metric)

    fun setShowDebugNodes(show: Boolean) = settingsRepository.setShowDebugNodes(show)

    fun setPositioningMode(mode: PositioningMode) = settingsRepository.setPositioningMode(mode)

    fun setStepLengthMetres(stepLengthMetres: Float) = settingsRepository.setStepLengthMetres(stepLengthMetres)

    fun resetStepLengthToDefault() = settingsRepository.resetStepLengthToDefault()

    fun dismissRecoveryNotice() = settingsRepository.dismissRecoveryNotice()
}
