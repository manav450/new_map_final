package com.roboexpo.navigator.domain.positioning

import org.junit.Assert.assertEquals
import org.junit.Test

class WifiFingerprintAveragerTest {
    @Test
    fun averagesOnlyScansThatObservedEachAccessPoint() {
        val result = WifiFingerprintAverager.average(
            nodeId = "R05",
            scans = listOf(
                listOf(
                    WifiScanReading("aa:bb:cc:dd:ee:01", "Expo", -50),
                    WifiScanReading("aa:bb:cc:dd:ee:02", "Guest", -70),
                ),
                listOf(WifiScanReading("AA:BB:CC:DD:EE:01", "Expo", -60)),
            ),
        )

        assertEquals(2, result.accessPoints.size)
        assertEquals("AA:BB:CC:DD:EE:01", result.accessPoints[0].bssid)
        assertEquals(-55.0, result.accessPoints[0].averageRssiDbm, 0.0)
        assertEquals(2, result.accessPoints[0].observationCount)
        assertEquals(-70.0, result.accessPoints[1].averageRssiDbm, 0.0)
        assertEquals(1, result.accessPoints[1].observationCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsScansWithoutAccessPoints() {
        WifiFingerprintAverager.average("R05", listOf(emptyList()))
    }
}
