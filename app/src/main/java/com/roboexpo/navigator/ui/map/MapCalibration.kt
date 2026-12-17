package com.roboexpo.navigator.ui.map

import androidx.compose.ui.geometry.Offset

/** Converts venue metres from the top-left interior corner to floorplan bitmap pixels. */
object MapCalibration {
    /** Calibrated interior width read from the venue plan. */
    const val VENUE_WIDTH_METRES = 39.829

    /** Calibrated interior height read from the venue plan. */
    const val VENUE_HEIGHT_METRES = 24.994

    /** Maps a venue coordinate to the corresponding floorplan pixel coordinate. */
    fun toPixel(xMetres: Double, yMetres: Double, imageWidth: Int, imageHeight: Int): Offset {
        require(imageWidth > 0 && imageHeight > 0) { "Floorplan dimensions must be positive." }
        return Offset(
            x = (xMetres / VENUE_WIDTH_METRES * imageWidth).toFloat(),
            y = (yMetres / VENUE_HEIGHT_METRES * imageHeight).toFloat(),
        )
    }
}
