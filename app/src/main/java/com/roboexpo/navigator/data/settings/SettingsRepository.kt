package com.roboexpo.navigator.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.roboexpo.navigator.domain.positioning.PdrEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** User-selectable positioning modes with explicit sensor and Wi-Fi semantics. */
enum class PositioningMode(val persistedValue: String) {
    QR_ONLY("QR only"),
    WIFI_ASSISTED("Wi-Fi assisted"),
    WIFI_AND_MOTION("Wi-Fi + motion"),
    LIVE_WIFI("Live Wi-Fi"),
    ;

    val allowsWifiCorrections: Boolean
        get() = this != QR_ONLY

    val allowsMotionUpdates: Boolean
        get() = this == WIFI_AND_MOTION

    val allowsAutomaticWifiUpdates: Boolean
        get() = this == LIVE_WIFI

    companion object {
        fun fromPersistedValue(value: String?): PositioningMode? =
            entries.firstOrNull { it.persistedValue == value }
    }
}

/** Validated, observable navigation settings. */
data class NavigatorSettings(
    val voiceEnabled: Boolean = true,
    val useMetricUnits: Boolean = true,
    val showDebugNodes: Boolean = false,
    val positioningMode: PositioningMode = PositioningMode.QR_ONLY,
    val stepLengthMetres: Float = PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat(),
    val recoveredInvalidPreferences: Boolean = false,
)

/** Reads, validates, and persists app settings. */
interface SettingsRepository {
    val settings: StateFlow<NavigatorSettings>

    fun setVoiceEnabled(enabled: Boolean)

    fun setUseMetricUnits(metric: Boolean)

    fun setShowDebugNodes(show: Boolean)

    fun setPositioningMode(mode: PositioningMode)

    fun setStepLengthMetres(stepLengthMetres: Float)

    fun resetStepLengthToDefault()

    fun dismissRecoveryNotice()
}

/** Hilt-injected SharedPreferences settings repository. */
@Singleton
class SharedPreferencesSettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
) : SettingsRepository {
    private val store = PreferencesSettingsStore(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    override val settings: StateFlow<NavigatorSettings> = store.settings

    override fun setVoiceEnabled(enabled: Boolean) = store.setVoiceEnabled(enabled)

    override fun setUseMetricUnits(metric: Boolean) = store.setUseMetricUnits(metric)

    override fun setShowDebugNodes(show: Boolean) = store.setShowDebugNodes(show)

    override fun setPositioningMode(mode: PositioningMode) = store.setPositioningMode(mode)

    override fun setStepLengthMetres(stepLengthMetres: Float) = store.setStepLengthMetres(stepLengthMetres)

    override fun resetStepLengthToDefault() = store.resetStepLengthToDefault()

    override fun dismissRecoveryNotice() = store.dismissRecoveryNotice()

    companion object {
        const val PREFS_NAME = "navigator_settings"
        const val KEY_VOICE = "voice"
        const val KEY_METRIC = "metric"
        const val KEY_DEBUG = "debug"
        const val KEY_MODE = "mode"
        const val KEY_STEP_LENGTH = "step_length"

        fun createForTesting(prefs: SharedPreferences): SettingsRepository =
            PreferencesSettingsStore(prefs)

        fun clampStepLength(value: Float): Float {
            val min = PdrEngine.MIN_STEP_LENGTH_METRES.toFloat()
            val max = PdrEngine.MAX_STEP_LENGTH_METRES.toFloat()
            if (!value.isFinite()) return PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat()
            return value.coerceIn(min, max)
        }
    }
}

/** Pure SharedPreferences-backed settings store that safely recovers from corrupt values. */
internal class PreferencesSettingsStore(
    private val prefs: SharedPreferences,
) : SettingsRepository {
    private val mutableSettings = MutableStateFlow(loadAndSanitize())
    override val settings: StateFlow<NavigatorSettings> = mutableSettings.asStateFlow()

    override fun setVoiceEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(SharedPreferencesSettingsRepository.KEY_VOICE, enabled) }
        mutableSettings.update { it.copy(voiceEnabled = enabled) }
    }

    override fun setUseMetricUnits(metric: Boolean) {
        prefs.edit { putBoolean(SharedPreferencesSettingsRepository.KEY_METRIC, metric) }
        mutableSettings.update { it.copy(useMetricUnits = metric) }
    }

    override fun setShowDebugNodes(show: Boolean) {
        prefs.edit { putBoolean(SharedPreferencesSettingsRepository.KEY_DEBUG, show) }
        mutableSettings.update { it.copy(showDebugNodes = show) }
    }

    override fun setPositioningMode(mode: PositioningMode) {
        prefs.edit { putString(SharedPreferencesSettingsRepository.KEY_MODE, mode.persistedValue) }
        mutableSettings.update { it.copy(positioningMode = mode) }
    }

    override fun setStepLengthMetres(stepLengthMetres: Float) {
        val clamped = SharedPreferencesSettingsRepository.clampStepLength(stepLengthMetres)
        prefs.edit { putFloat(SharedPreferencesSettingsRepository.KEY_STEP_LENGTH, clamped) }
        mutableSettings.update { it.copy(stepLengthMetres = clamped) }
    }

    override fun resetStepLengthToDefault() {
        setStepLengthMetres(PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat())
    }

    override fun dismissRecoveryNotice() {
        mutableSettings.update { it.copy(recoveredInvalidPreferences = false) }
    }

    private fun loadAndSanitize(): NavigatorSettings {
        var recovered = false

        val voice = readBoolean(SharedPreferencesSettingsRepository.KEY_VOICE, defaultValue = true) {
            recovered = true
        }
        val metric = readBoolean(SharedPreferencesSettingsRepository.KEY_METRIC, defaultValue = true) {
            recovered = true
        }
        val debug = readBoolean(SharedPreferencesSettingsRepository.KEY_DEBUG, defaultValue = false) {
            recovered = true
        }
        val mode = readMode { recovered = true }
        val stepLength = readStepLength { recovered = true }

        if (recovered) {
            prefs.edit {
                putBoolean(SharedPreferencesSettingsRepository.KEY_VOICE, voice)
                putBoolean(SharedPreferencesSettingsRepository.KEY_METRIC, metric)
                putBoolean(SharedPreferencesSettingsRepository.KEY_DEBUG, debug)
                putString(SharedPreferencesSettingsRepository.KEY_MODE, mode.persistedValue)
                putFloat(SharedPreferencesSettingsRepository.KEY_STEP_LENGTH, stepLength)
            }
        }

        return NavigatorSettings(
            voiceEnabled = voice,
            useMetricUnits = metric,
            showDebugNodes = debug,
            positioningMode = mode,
            stepLengthMetres = stepLength,
            recoveredInvalidPreferences = recovered,
        )
    }

    private fun readBoolean(key: String, defaultValue: Boolean, onCorrupt: () -> Unit): Boolean = try {
        prefs.getBoolean(key, defaultValue)
    } catch (_: ClassCastException) {
        onCorrupt()
        defaultValue
    }

    private fun readMode(onCorrupt: () -> Unit): PositioningMode {
        val raw = try {
            prefs.getString(SharedPreferencesSettingsRepository.KEY_MODE, null)
        } catch (_: ClassCastException) {
            onCorrupt()
            return PositioningMode.QR_ONLY
        }
        if (raw == null) return PositioningMode.QR_ONLY
        return PositioningMode.fromPersistedValue(raw) ?: run {
            onCorrupt()
            PositioningMode.QR_ONLY
        }
    }

    private fun readStepLength(onCorrupt: () -> Unit): Float {
        if (!prefs.contains(SharedPreferencesSettingsRepository.KEY_STEP_LENGTH)) {
            return PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat()
        }
        val raw = try {
            prefs.getFloat(
                SharedPreferencesSettingsRepository.KEY_STEP_LENGTH,
                PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat(),
            )
        } catch (_: ClassCastException) {
            onCorrupt()
            return PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat()
        }
        val clamped = SharedPreferencesSettingsRepository.clampStepLength(raw)
        if (!raw.isFinite() || clamped != raw) {
            onCorrupt()
        }
        return clamped
    }
}
