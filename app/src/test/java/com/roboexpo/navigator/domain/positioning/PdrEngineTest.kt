package com.roboexpo.navigator.domain.positioning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdrEngineTest {
    @Test
    fun displacementUsesMapHeadingAndCalibratedStepLength() {
        val engine = PdrEngine()
        engine.calibrate(0.8)

        val east = engine.displacement(90.0)
        val north = engine.displacement(0.0)

        assertEquals(0.8, east.first, 1e-10)
        assertEquals(0.0, east.second, 1e-10)
        assertEquals(0.0, north.first, 1e-10)
        assertEquals(-0.8, north.second, 1e-10)
    }

    @Test
    fun accelerometerFallbackDetectsFilteredPeaksAndAppliesRefractoryPeriod() {
        val detector = AccelerometerPeakDetector()

        assertFalseStep(detector.addSample(0f, 0f, 9.81f, 0L))
        assertFalseStep(detector.addSample(0f, 0f, 12.81f, 100_000_000L))
        assertTrue(detector.addSample(0f, 0f, 9.81f, 200_000_000L))
        assertFalseStep(detector.addSample(0f, 0f, 12.81f, 300_000_000L))
        assertFalseStep(detector.addSample(0f, 0f, 9.81f, 400_000_000L))
        assertFalseStep(detector.addSample(0f, 0f, 12.81f, 700_000_000L))
        assertTrue(detector.addSample(0f, 0f, 9.81f, 800_000_000L))
    }

    private fun assertFalseStep(detected: Boolean) = assertEquals(false, detected)
}
