package com.roboexpo.navigator.domain.route

import java.util.Locale
import kotlin.math.roundToInt

/** Formats route distances and turn instructions consistently in metric or imperial units. */
object DistanceFormatter {
    const val METRES_TO_FEET = 3.28084

    fun toDisplayDistance(distanceMetres: Double, useMetric: Boolean): Double =
        if (useMetric) distanceMetres else distanceMetres * METRES_TO_FEET

    fun formatStepInstruction(step: RouteStep, useMetric: Boolean): String {
        if (step.maneuver == Maneuver.ARRIVE && step.distanceMetres <= 0.0) {
            return "You have arrived at ${step.landmarkName}."
        }
        val value = toDisplayDistance(step.distanceMetres, useMetric).roundToInt()
        val unit = if (useMetric) "m" else "ft"
        val formatted = String.format(Locale.US, "%d %s", value, unit)
        return when (step.maneuver) {
            Maneuver.STRAIGHT -> "Walk $formatted straight toward ${step.landmarkName}."
            Maneuver.LEFT -> "Walk $formatted, then turn left toward ${step.landmarkName}."
            Maneuver.RIGHT -> "Walk $formatted, then turn right toward ${step.landmarkName}."
            Maneuver.U_TURN -> "Walk $formatted, then make a U-turn toward ${step.landmarkName}."
            Maneuver.ARRIVE -> "Walk $formatted to ${step.landmarkName}."
        }
    }
}
