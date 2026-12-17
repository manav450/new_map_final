package com.roboexpo.navigator.domain.route

import org.junit.Assert.assertEquals
import org.junit.Test

class DistanceFormatterTest {
    @Test
    fun convertsMetresToFeetConsistently() {
        assertEquals(10.0, DistanceFormatter.toDisplayDistance(10.0, useMetric = true), 1e-9)
        assertEquals(32.8084, DistanceFormatter.toDisplayDistance(10.0, useMetric = false), 1e-4)
    }

    @Test
    fun formatsStepInstructionsInMetresAndFeet() {
        val rightTurn = RouteStep(
            distanceMetres = 10.0,
            maneuver = Maneuver.RIGHT,
            landmarkName = "Stall-04",
            instruction = "Walk 10 m, then turn right toward Stall-04.",
        )

        assertEquals(
            "Walk 10 m, then turn right toward Stall-04.",
            DistanceFormatter.formatStepInstruction(rightTurn, useMetric = true),
        )
        assertEquals(
            "Walk 33 ft, then turn right toward Stall-04.",
            DistanceFormatter.formatStepInstruction(rightTurn, useMetric = false),
        )
    }

    @Test
    fun formatsZeroDistanceArrivalWithoutUnits() {
        val arrival = RouteStep(
            distanceMetres = 0.0,
            maneuver = Maneuver.ARRIVE,
            landmarkName = "Exit",
            instruction = "You have arrived at Exit.",
        )

        assertEquals(
            "You have arrived at Exit.",
            DistanceFormatter.formatStepInstruction(arrival, useMetric = false),
        )
    }
}
