package com.roboexpo.navigator.domain.positioning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrPayloadParserTest {
    @Test
    fun extractsOnlyValidVenueNodePayloads() {
        assertEquals("R05", QrPayloadParser.parseNodeId("NAV:R05"))
        assertEquals("J01", QrPayloadParser.parseNodeId("NAV:J01"))
    }

    @Test
    fun rejectsMalformedPayloads() {
        listOf(null, "", "R05", "nav:R05", "NAV:", "NAV:R05:extra", " NAV:R05").forEach { payload ->
            assertNull(QrPayloadParser.parseNodeId(payload))
        }
    }
}
