package com.roboexpo.navigator.data

import com.roboexpo.navigator.domain.positioning.NodeWifiFingerprint
import com.roboexpo.navigator.domain.positioning.WifiAccessPointFingerprint
import com.roboexpo.navigator.domain.positioning.WifiFingerprintFormatException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WifiFingerprintJsonCodecTest {
    private val codec = WifiFingerprintJsonCodec()

    @Test
    fun exportedDocumentCanBeImportedWithoutLosingAverages() {
        val source = listOf(
            NodeWifiFingerprint(
                nodeId = "R05",
                accessPoints = listOf(
                    WifiAccessPointFingerprint("AA:BB:CC:DD:EE:FF", "Expo", -54.5, 3),
                ),
            ),
        )

        assertEquals(source, codec.decode(codec.encode(source)))
    }

    @Test
    fun rejectsUnsupportedSchemaAndInvalidBssid() {
        assertThrows(WifiFingerprintFormatException::class.java) {
            codec.decode("""{"schemaVersion":2,"fingerprints":[]}""")
        }
        assertThrows(WifiFingerprintFormatException::class.java) {
            codec.decode(
                """{"schemaVersion":1,"fingerprints":[{"nodeId":"R05","accessPoints":[""" +
                    """{"bssid":"invalid","ssid":"Expo","averageRssiDbm":-50,"observationCount":1}]}]}""",
            )
        }
    }
}
