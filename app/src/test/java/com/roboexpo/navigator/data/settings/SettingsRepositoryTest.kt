package com.roboexpo.navigator.data.settings

import android.content.SharedPreferences
import com.roboexpo.navigator.domain.positioning.PdrEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {
    @Test
    fun emptyPreferencesUseExpectedDefaults() {
        val prefs = InMemorySharedPreferences()
        val repo = SharedPreferencesSettingsRepository.createForTesting(prefs)

        val settings = repo.settings.value
        assertTrue(settings.voiceEnabled)
        assertTrue(settings.useMetricUnits)
        assertFalse(settings.showDebugNodes)
        assertEquals(PositioningMode.QR_ONLY, settings.positioningMode)
        assertEquals(PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat(), settings.stepLengthMetres, 1e-6f)
        assertFalse(settings.recoveredInvalidPreferences)
    }

    @Test
    fun outOfRangeAndNonFiniteStepLengthsAreClampedSafely() {
        val prefs = InMemorySharedPreferences(
            mutableMapOf<String, Any?>(
                SharedPreferencesSettingsRepository.KEY_STEP_LENGTH to 5.0f,
            ),
        )
        val repo = SharedPreferencesSettingsRepository.createForTesting(prefs)

        assertEquals(PdrEngine.MAX_STEP_LENGTH_METRES.toFloat(), repo.settings.value.stepLengthMetres, 1e-6f)
        assertTrue(repo.settings.value.recoveredInvalidPreferences)

        val nanPrefs = InMemorySharedPreferences(
            mutableMapOf<String, Any?>(
                SharedPreferencesSettingsRepository.KEY_STEP_LENGTH to Float.NaN,
            ),
        )
        val nanRepo = SharedPreferencesSettingsRepository.createForTesting(nanPrefs)
        assertEquals(PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat(), nanRepo.settings.value.stepLengthMetres, 1e-6f)
        assertTrue(nanRepo.settings.value.recoveredInvalidPreferences)

        nanRepo.setStepLengthMetres(0.1f)
        assertEquals(PdrEngine.MIN_STEP_LENGTH_METRES.toFloat(), nanRepo.settings.value.stepLengthMetres, 1e-6f)
    }

    @Test
    fun corruptPreferenceTypesAndUnknownModeRecoverWithoutCrashing() {
        val prefs = InMemorySharedPreferences(
            mutableMapOf<String, Any?>(
                SharedPreferencesSettingsRepository.KEY_VOICE to "not-a-boolean",
                SharedPreferencesSettingsRepository.KEY_STEP_LENGTH to "not-a-float",
                SharedPreferencesSettingsRepository.KEY_MODE to "Unknown mode",
            ),
        )
        val repo = SharedPreferencesSettingsRepository.createForTesting(prefs)

        val settings = repo.settings.value
        assertTrue(settings.voiceEnabled)
        assertEquals(PositioningMode.QR_ONLY, settings.positioningMode)
        assertEquals(PdrEngine.DEFAULT_STEP_LENGTH_METRES.toFloat(), settings.stepLengthMetres, 1e-6f)
        assertTrue(settings.recoveredInvalidPreferences)

        repo.dismissRecoveryNotice()
        assertFalse(repo.settings.value.recoveredInvalidPreferences)
    }

    @Test
    fun settersPersistAndUpdateStateFlow() {
        val prefs = InMemorySharedPreferences()
        val repo = SharedPreferencesSettingsRepository.createForTesting(prefs)

        repo.setVoiceEnabled(false)
        repo.setUseMetricUnits(false)
        repo.setShowDebugNodes(true)
        repo.setPositioningMode(PositioningMode.WIFI_AND_MOTION)
        repo.setStepLengthMetres(0.85f)

        val settings = repo.settings.value
        assertFalse(settings.voiceEnabled)
        assertFalse(settings.useMetricUnits)
        assertTrue(settings.showDebugNodes)
        assertEquals(PositioningMode.WIFI_AND_MOTION, settings.positioningMode)
        assertEquals(0.85f, settings.stepLengthMetres, 1e-6f)

        val reloaded = SharedPreferencesSettingsRepository.createForTesting(prefs)
        assertEquals(settings, reloaded.settings.value)
    }
}

class InMemorySharedPreferences(
    private val data: MutableMap<String, Any?> = mutableMapOf(),
) : SharedPreferences {
    override fun getAll(): MutableMap<String, *> = data.toMutableMap()

    override fun getString(key: String?, defValue: String?): String? =
        if (key == null || !data.containsKey(key)) defValue else data[key] as String?

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        if (key == null || !data.containsKey(key)) defValues else data[key] as MutableSet<String>?

    override fun getInt(key: String?, defValue: Int): Int =
        if (key == null || !data.containsKey(key)) defValue else data[key] as Int

    override fun getLong(key: String?, defValue: Long): Long =
        if (key == null || !data.containsKey(key)) defValue else data[key] as Long

    override fun getFloat(key: String?, defValue: Float): Float =
        if (key == null || !data.containsKey(key)) defValue else data[key] as Float

    override fun getBoolean(key: String?, defValue: Boolean): Boolean =
        if (key == null || !data.containsKey(key)) defValue else data[key] as Boolean

    override fun contains(key: String?): Boolean = key != null && data.containsKey(key)

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private var clearAll = false

        override fun putString(key: String?, value: String?) = apply {
            if (key != null) pending[key] = value
        }

        override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
            if (key != null) pending[key] = values
        }

        override fun putInt(key: String?, value: Int) = apply {
            if (key != null) pending[key] = value
        }

        override fun putLong(key: String?, value: Long) = apply {
            if (key != null) pending[key] = value
        }

        override fun putFloat(key: String?, value: Float) = apply {
            if (key != null) pending[key] = value
        }

        override fun putBoolean(key: String?, value: Boolean) = apply {
            if (key != null) pending[key] = value
        }

        override fun remove(key: String?) = apply {
            if (key != null) pending[key] = REMOVED
        }

        override fun clear() = apply { clearAll = true }

        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            if (clearAll) data.clear()
            pending.forEach { (key, value) ->
                if (value === REMOVED) data.remove(key) else data[key] = value
            }
        }
    }

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    private object REMOVED
}
