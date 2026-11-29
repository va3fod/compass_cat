package com.compass_cat.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialMotionTest {

    @Test
    fun magneticToTrueAddsEastDeclination() {
        assertEquals(55f, bearingAfterReferenceSwitch(45f, toTrue = true, declinationDeg = 10f), 0.001f)
        assertEquals(-10f, referenceSwitchCardTurn(toTrue = true, declinationDeg = 10f), 0.001f)
        val turned = wrap360(-45f + referenceSwitchCardTurn(toTrue = true, declinationDeg = 10f))
        assertEquals(55f, bezelBearing(turned), 0.001f)
    }

    @Test
    fun magneticToTrueSubtractsWestDeclination() {
        assertEquals(33f, bearingAfterReferenceSwitch(45f, toTrue = true, declinationDeg = -12f), 0.001f)
        assertEquals(353f, bearingAfterReferenceSwitch(5f, toTrue = true, declinationDeg = -12f), 0.001f)
    }

    @Test
    fun trueToMagneticReversesTheSameShift() {
        val asTrue = bearingAfterReferenceSwitch(45f, toTrue = true, declinationDeg = -12f)
        val back = bearingAfterReferenceSwitch(asTrue, toTrue = false, declinationDeg = -12f)
        assertEquals(45f, back, 0.001f)
        assertEquals(-12f, referenceSwitchCardTurn(toTrue = false, declinationDeg = -12f), 0.001f)
    }

    @Test
    fun westDeclinationMovesBezelNorthFromTheRedTriangleOntoTheBlueOne() {
        val decl = -12f
        val heading = 40f
        val bezel = 15f
        val redGap = shortestDelta(
            bezelNorthScreenAngle(bezel),
            magneticNorthScreenAngle(heading),
        )
        val turned = bezel + referenceSwitchCardTurn(toTrue = true, declinationDeg = decl)
        val blueGap = shortestDelta(
            bezelNorthScreenAngle(turned),
            trueNorthScreenAngle(heading, decl),
        )
        assertEquals(redGap, blueGap, 0.001f)
        assertEquals(333f, bezelBearing(turned), 0.001f)
    }

    @Test
    fun alignedMagneticNorthLandsOnTrueNorthWithoutChangingTheFacing() {
        val decl = -12.5f
        val bezel = -20f
        val headingWhenRedIsOnN = wrap360(-bezel)
        assertEquals(
            0f,
            shortestDelta(
                bezelNorthScreenAngle(bezel),
                magneticNorthScreenAngle(headingWhenRedIsOnN),
            ),
            0.001f,
        )
        val turned = bezel + referenceSwitchCardTurn(toTrue = true, declinationDeg = decl)
        assertEquals(
            0f,
            shortestDelta(
                bezelNorthScreenAngle(turned),
                trueNorthScreenAngle(headingWhenRedIsOnN, decl),
            ),
            0.001f,
        )
        assertEquals(
            bearingAfterReferenceSwitch(bezelBearing(bezel), toTrue = true, declinationDeg = decl),
            bezelBearing(turned),
            0.001f,
        )
    }

    @Test
    fun zeroDeclinationLeavesTheCardStill() {
        assertEquals(45f, bearingAfterReferenceSwitch(45f, toTrue = true, declinationDeg = 0f), 0.001f)
        assertEquals(0f, referenceSwitchCardTurn(toTrue = true, declinationDeg = 0f), 0.001f)
    }

    @Test
    fun wrap360HandlesNegativeAndLargeAngles() {
        assertEquals(0f, wrap360(0f), 0.001f)
        assertEquals(0f, wrap360(360f), 0.001f)
        assertEquals(10f, wrap360(370f), 0.001f)
        assertEquals(350f, wrap360(-10f), 0.001f)
        assertEquals(350f, wrap360(710f), 0.001f)
    }

    @Test
    fun shortestDeltaCrossesZero() {
        assertEquals(-10f, shortestDelta(0f, 350f), 0.001f)
        assertEquals(10f, shortestDelta(350f, 0f), 0.001f)
        assertEquals(20f, shortestDelta(10f, 30f), 0.001f)
        assertEquals(180f, shortestDelta(0f, 180f), 0.001f)
    }

    @Test
    fun approachDoesNotPassTheTarget() {
        val stepped = approach(0f, 4f, dtSec = 1f / 60f, tauSec = 0.055f)
        assertTrue(stepped > 0f)
        assertTrue(stepped < 4f)
    }

    @Test
    fun fastErrorUsesAShorterTau() {
        val glide = followTau(4f, baseTauSec = 0.055f, fullGlideDeg = 6f)
        val flick = followTau(40f, baseTauSec = 0.055f, fullGlideDeg = 6f)
        assertEquals(0.055f, glide, 0.0001f)
        assertTrue(flick < glide)
    }

    @Test
    fun bezelDetentEasesForwardAndSettlesOnTheTarget() {
        val angle = SmoothAngle(
            circular = false,
            baseTauSec = 0.055f,
            fullGlideDeg = 6f,
            settleDeg = 0.03f,
            wakeDeg = 0f,
        )
        angle.add(4f)
        angle.add(4f)
        angle.add(-1f)
        var previous = 0f
        var settled = false
        repeat(90) {
            val moving = angle.step(1f / 60f)
            assertTrue(angle.value >= previous - 0.0001f)
            assertTrue(angle.value <= 7f + 0.0001f)
            previous = angle.value
            if (!moving) {
                settled = true
                return@repeat
            }
        }
        assertTrue(settled)
        assertEquals(7f, angle.value, 0.05f)
    }

    @Test
    fun headingTakesTheShortWayAcrossNorth() {
        val angle = SmoothAngle(
            circular = true,
            baseTauSec = 0.06f,
            fullGlideDeg = 12f,
            settleDeg = 0.04f,
            wakeDeg = 0.35f,
        )
        angle.setTarget(350f)
        assertTrue(angle.shouldWake())
        var settled = false
        repeat(90) {
            val moving = angle.step(1f / 60f)
            assertTrue(angle.value < 30f || angle.value > 330f)
            if (!moving) {
                settled = true
                return@repeat
            }
        }
        assertTrue(settled)
        assertEquals(350f, angle.value, 0.05f)
        assertFalse(angle.shouldWake())
    }

    @Test
    fun noiseBelowTheWakeThresholdDoesNotStartAFrameLoop() {
        val angle = SmoothAngle(
            circular = true,
            baseTauSec = 0.06f,
            fullGlideDeg = 12f,
            settleDeg = 0.04f,
            wakeDeg = 0.35f,
        )
        angle.setTarget(0.2f)
        assertFalse(angle.shouldWake())
    }

    @Test
    fun unevenFrameSpacingStillLandsOnTheCrownTarget() {
        val angle = SmoothAngle(
            circular = false,
            baseTauSec = 0.055f,
            fullGlideDeg = 6f,
            settleDeg = 0.03f,
            wakeDeg = 0f,
        )
        angle.add(12.5f)
        val frames = floatArrayOf(0.004f, 0.03f, 0.008f, 0.05f, 0.016f, 0.016f, 0.02f)
        var settled = false
        var guard = 0
        while (!settled && guard < 80) {
            val dt = frames[guard % frames.size]
            settled = !angle.step(dt)
            guard++
        }
        assertTrue(settled)
        assertEquals(12.5f, angle.value, 0.05f)
    }
}
