package com.roboexpo.navigator.ui.map

import org.junit.Assert.assertEquals
import org.junit.Test

class MapCalibrationTest {
    @Test
    fun mapsTheInteriorCornersToFloorplanBounds() {
        val topLeft = MapCalibration.toPixel(0.0, 0.0, IMAGE_WIDTH, IMAGE_HEIGHT)
        val bottomRight = MapCalibration.toPixel(
            MapCalibration.VENUE_WIDTH_METRES,
            MapCalibration.VENUE_HEIGHT_METRES,
            IMAGE_WIDTH,
            IMAGE_HEIGHT,
        )

        assertEquals(0f, topLeft.x, 0f)
        assertEquals(0f, topLeft.y, 0f)
        assertEquals(IMAGE_WIDTH.toFloat(), bottomRight.x, 0f)
        assertEquals(IMAGE_HEIGHT.toFloat(), bottomRight.y, 0f)
    }

    private companion object {
        const val IMAGE_WIDTH = 2076
        const val IMAGE_HEIGHT = 1302
    }
}
