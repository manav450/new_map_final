package com.roboexpo.navigator.data.csv

import com.roboexpo.navigator.data.model.NodeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class VenueCsvParserTest {
    @Test
    fun parsesNodeFieldsAndQuotedNames() {
        val nodes = VenueCsvParser.parseNodes(
            """
                id,type,name,x_m,y_m,qr_payload
                R05,room,"Stall, Five",12.5,7.25,NAV:R05
                J01,junction,Main Hall,1,2,
            """.trimIndent(),
        )

        assertEquals(2, nodes.size)
        assertEquals("Stall, Five", nodes.first().name)
        assertEquals(NodeType.ROOM, nodes.first().type)
        assertEquals(12.5, nodes.first().xMetres, 0.0)
        assertEquals("NAV:R05", nodes.first().qrPayload)
        assertNull(nodes.last().qrPayload)
    }

    @Test
    fun rejectsIncorrectHeader() {
        val error = assertThrows(CsvFormatException::class.java) {
            VenueCsvParser.parseEdges("to,from\nA,B")
        }

        assertEquals("edges.csv header must be from, to, but was to, from.", error.message)
    }

    @Test
    fun rejectsMalformedCoordinates() {
        val error = assertThrows(CsvFormatException::class.java) {
            VenueCsvParser.parseNodes("id,type,name,x_m,y_m,qr_payload\nA,zone,Hall,nope,2,")
        }

        assertEquals("nodes.csv line 2 has invalid x_m 'nope'.", error.message)
    }
}
