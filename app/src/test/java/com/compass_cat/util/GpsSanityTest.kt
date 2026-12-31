package com.compass_cat.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsSanityTest {

    @Test
    fun horizontalFixRejectsALargeReportedError() {
        assertTrue(acceptHorizontal(null))
        assertTrue(acceptHorizontal(12f))
        assertFalse(acceptHorizontal(80f))
        assertFalse(acceptHorizontal(Float.NaN))
    }

    @Test
    fun speedSpikeOf376DoesNotReachTheFace() {
        val first = filterSpeed(SpeedFilter(null, null), sampleKmh = 376f, speedAccuracyMps = 1f)
        assertNull(first.shownKmh)
        val walking = filterSpeed(first, sampleKmh = 5f, speedAccuracyMps = 1f)
        assertEquals(5f, walking.shownKmh!!, 0.01f)
    }

    @Test
    fun oneSpeedJumpDoesNotReplaceAGoodPace() {
        val walking = SpeedFilter(shownKmh = 5f, pendingKmh = null)
        val spiked = filterSpeed(walking, sampleKmh = 90f, speedAccuracyMps = null)
        assertEquals(5f, spiked.shownKmh!!, 0.01f)
        val confirmed = filterSpeed(spiked, sampleKmh = 92f, speedAccuracyMps = null)
        assertEquals(92f, confirmed.shownKmh!!, 0.01f)
    }

    @Test
    fun poorSpeedAccuracyIsIgnored() {
        val kept = filterSpeed(SpeedFilter(6f, null), sampleKmh = 40f, speedAccuracyMps = 12f)
        assertEquals(6f, kept.shownKmh!!, 0.01f)
        assertNull(kept.pendingKmh)
    }

    @Test
    fun singleWildAltitudeStaysHiddenUntilItRepeats() {
        val spike = filterAltitude(AltitudeFilter(null, null), sampleM = 1139f, verticalAccuracyM = null)
        assertNull(spike.shownM)
        val city = filterAltitude(spike, sampleM = 120f, verticalAccuracyM = null)
        assertNull(city.shownM)
        val confirmed = filterAltitude(city, sampleM = 125f, verticalAccuracyM = null)
        assertEquals(125f, confirmed.shownM!!, 0.01f)
    }

    @Test
    fun looseVerticalAccuracyCannotPaintAltitude() {
        val rejected = filterAltitude(AltitudeFilter(null, null), sampleM = 1139f, verticalAccuracyM = 80f)
        assertNull(rejected.shownM)
        assertNull(rejected.pendingM)
    }

    @Test
    fun tightVerticalAccuracyShowsImmediately() {
        val shown = filterAltitude(AltitudeFilter(null, null), sampleM = 120f, verticalAccuracyM = 8f)
        assertEquals(120f, shown.shownM!!, 0.01f)
    }

    @Test
    fun standingOnTheWaypointHidesTheNorthBearing() {
        val cue = waypointCue(distanceM = 0f, bearingDeg = 0f)
        assertTrue(cue.arrived)
        assertNull(cue.bearingDeg)
        assertFalse(waypointCue(distanceM = 20f, bearingDeg = 90f).arrived)
        assertEquals(90f, waypointCue(distanceM = 20f, bearingDeg = 90f).bearingDeg!!, 0.01f)
    }

    @Test
    fun barometerRoundTripsAKnownHeight() {
        val sea = seaLevelPressureHpa(pressureHpa = 954.6f, altitudeM = 500f)
        val height = altitudeFromPressureHpa(pressureHpa = 954.6f, sea)
        assertEquals(500f, height, 1f)
    }

    @Test
    fun seaLevelBlendStartsFromTheFirstSample() {
        assertEquals(1013f, blend(null, 1013f, 0.2f), 0.01f)
        assertEquals(1011.4f, blend(1010f, 1017f, 0.2f), 0.01f)
    }
}
