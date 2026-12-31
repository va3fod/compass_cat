package com.compass_cat.util

import org.junit.Assert.assertEquals
import org.junit.Test

class CompassMathTest {

    @Test
    fun bearingNormalizationUsesTheRealHelper() {
        assertEquals(10f, wrap360(370f), 0.01f)
        assertEquals(350f, wrap360(-10f), 0.01f)
    }

    @Test
    fun bearingRoundsToTheNearestDegreeAcrossNorth() {
        assertEquals(0, roundedBearing(359.6f))
        assertEquals(359, roundedBearing(359.4f))
        assertEquals(0, roundedBearing(0.4f))
        assertEquals(1, roundedBearing(0.6f))
        assertEquals(0, roundedBearing(-0.2f))
    }

    @Test
    fun trueHeadingAddsDeclination() {
        assertEquals(338f, displayedHeading(350f, trueNorth = true, declinationDeg = -12f), 0.01f)
        assertEquals(350f, displayedHeading(350f, trueNorth = false, declinationDeg = -12f), 0.01f)
    }

    @Test
    fun coordinateFormattingUsesAFixedDecimalPoint() {
        assertEquals("45.1235", formatCoordinate(45.123456))
        assertEquals("-79.3686", formatCoordinate(-79.36864))
    }

    @Test
    fun missingSamplesStayBlank() {
        assertEquals("Spd: ---", speedReadout(null))
        assertEquals("Alt: ---", altitudeReadout(null))
        assertEquals("Decl: ---", declinationReadout(null))
        assertEquals("HDG ---", courseReadout("HDG", null, trueNorth = true))
    }

    @Test
    fun readoutsUseTheSelectedReference() {
        assertEquals("BRG 0°M", courseReadout("BRG", 359.6f, trueNorth = false))
        assertEquals("HDG 339°T", courseReadout("HDG", 338.6f, trueNorth = true))
        assertEquals("Spd: 4.3 km/h", speedReadout(4.26f))
        assertEquals("Alt: 120 m", altitudeReadout(119.6f))
        assertEquals("Decl: -10.2°", declinationReadout(-10.16f))
        assertEquals("Decl: +10.0°", declinationReadout(10f))
    }
}
