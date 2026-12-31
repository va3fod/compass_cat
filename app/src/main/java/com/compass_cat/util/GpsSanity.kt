package com.compass_cat.util

import kotlin.math.abs
import kotlin.math.pow

internal const val MAX_HORIZONTAL_ACCURACY_M = 50f
internal const val MAX_PLAUSIBLE_SPEED_KMH = 180f
internal const val MAX_SPEED_ACCURACY_MPS = 8f
internal const val IMMEDIATE_SPEED_KMH = 40f
internal const val SPEED_AGREE_KMH = 15f
internal const val SPEED_SPIKE_KMH = 25f
internal const val SPEED_SMOOTH = 0.35f

internal const val MAX_VERTICAL_ACCURACY_M = 30f
internal const val TRUSTED_VERTICAL_ACCURACY_M = 15f
internal const val ALTITUDE_AGREE_M = 20f
internal const val ALTITUDE_SMOOTH_WINDOW_M = 40f
internal const val ALTITUDE_SMOOTH = 0.3f

internal const val WAYPOINT_ARRIVED_M = 20f

private const val BARO_EXPONENT = 5.255
private const val BARO_SCALE_M = 44330.0

internal data class SpeedFilter(
    val shownKmh: Float?,
    val pendingKmh: Float?,
)

internal data class AltitudeFilter(
    val shownM: Float?,
    val pendingM: Float?,
)

internal data class WaypointCue(
    val bearingDeg: Float?,
    val arrived: Boolean,
)

/** A missing accuracy is accepted. A reported error above [MAX_HORIZONTAL_ACCURACY_M] is not. */
internal fun acceptHorizontal(accuracyM: Float?): Boolean {
    if (accuracyM == null) return true
    if (accuracyM.isNaN() || accuracyM < 0f) return false
    return accuracyM <= MAX_HORIZONTAL_ACCURACY_M
}

/**
 * Reject impossible speeds and one-off spikes. A walking pace can show on the first
 * sample. A large jump has to repeat before it replaces the value on the face.
 */
internal fun filterSpeed(
    current: SpeedFilter,
    sampleKmh: Float?,
    speedAccuracyMps: Float?,
): SpeedFilter {
    val shown = current.shownKmh
    if (sampleKmh == null || sampleKmh.isNaN() || sampleKmh < 0f || sampleKmh > MAX_PLAUSIBLE_SPEED_KMH) {
        return SpeedFilter(shown, null)
    }
    if (speedAccuracyMps != null && (speedAccuracyMps.isNaN() || speedAccuracyMps > MAX_SPEED_ACCURACY_MPS)) {
        return SpeedFilter(shown, null)
    }
    if (shown == null) {
        if (sampleKmh <= IMMEDIATE_SPEED_KMH) return SpeedFilter(sampleKmh, null)
        val pending = current.pendingKmh
        if (pending != null && abs(sampleKmh - pending) <= SPEED_AGREE_KMH) {
            return SpeedFilter(sampleKmh, null)
        }
        return SpeedFilter(null, sampleKmh)
    }
    if (abs(sampleKmh - shown) > SPEED_SPIKE_KMH) {
        val pending = current.pendingKmh
        if (pending != null && abs(sampleKmh - pending) <= SPEED_AGREE_KMH) {
            return SpeedFilter(sampleKmh, null)
        }
        return SpeedFilter(shown, sampleKmh)
    }
    return SpeedFilter(shown + SPEED_SMOOTH * (sampleKmh - shown), null)
}

/**
 * GPS height is shown only from a tight vertical error, or from two nearby samples.
 * A single wild height, like a 1000 m spike at city elevation, stays off the face.
 */
internal fun filterAltitude(
    current: AltitudeFilter,
    sampleM: Float?,
    verticalAccuracyM: Float?,
): AltitudeFilter {
    val shown = current.shownM
    if (sampleM == null || sampleM.isNaN() || sampleM < -500f || sampleM > 9000f) {
        return AltitudeFilter(shown, current.pendingM)
    }
    if (verticalAccuracyM != null && (verticalAccuracyM.isNaN() || verticalAccuracyM > MAX_VERTICAL_ACCURACY_M)) {
        return AltitudeFilter(shown, current.pendingM)
    }
    val trusted = verticalAccuracyM != null && verticalAccuracyM <= TRUSTED_VERTICAL_ACCURACY_M
    if (trusted) {
        val next = if (shown == null) sampleM else shown + ALTITUDE_SMOOTH * (sampleM - shown)
        return AltitudeFilter(next, null)
    }
    if (shown == null) {
        val pending = current.pendingM
        if (pending != null && abs(sampleM - pending) <= ALTITUDE_AGREE_M) {
            return AltitudeFilter(sampleM, null)
        }
        return AltitudeFilter(null, sampleM)
    }
    if (abs(sampleM - shown) <= ALTITUDE_SMOOTH_WINDOW_M) {
        return AltitudeFilter(shown + ALTITUDE_SMOOTH * (sampleM - shown), null)
    }
    val pending = current.pendingM
    if (pending != null && abs(sampleM - pending) <= ALTITUDE_AGREE_M) {
        return AltitudeFilter(sampleM, null)
    }
    return AltitudeFilter(shown, sampleM)
}

internal fun isAtWaypoint(distanceM: Float): Boolean {
    return distanceM.isFinite() && distanceM >= 0f && distanceM < WAYPOINT_ARRIVED_M
}

/** Hide the needle on top of the saved point. [bearingDeg] is ignored once you have arrived. */
internal fun waypointCue(distanceM: Float?, bearingDeg: Float?): WaypointCue {
    if (distanceM == null || distanceM.isNaN()) return WaypointCue(bearingDeg = null, arrived = false)
    if (isAtWaypoint(distanceM)) return WaypointCue(bearingDeg = null, arrived = true)
    return WaypointCue(bearingDeg = bearingDeg, arrived = false)
}

/** International Standard Atmosphere: pressure (hPa) and height (m) to sea-level pressure. */
internal fun seaLevelPressureHpa(pressureHpa: Float, altitudeM: Float): Float {
    val clamped = altitudeM.toDouble().coerceIn(-500.0, 8000.0)
    val factor = (1.0 - clamped / BARO_SCALE_M).coerceAtLeast(0.12)
    return (pressureHpa / factor.pow(BARO_EXPONENT)).toFloat()
}

/** Height from station pressure and a calibrated sea-level pressure. */
internal fun altitudeFromPressureHpa(pressureHpa: Float, seaLevelHpa: Float): Float {
    if (pressureHpa <= 0f || seaLevelHpa <= 0f || pressureHpa.isNaN() || seaLevelHpa.isNaN()) {
        return Float.NaN
    }
    val ratio = (pressureHpa.toDouble() / seaLevelHpa.toDouble()).coerceIn(0.05, 1.2)
    return (BARO_SCALE_M * (1.0 - ratio.pow(1.0 / BARO_EXPONENT))).toFloat()
}

internal fun blend(previous: Float?, sample: Float, alpha: Float): Float {
    if (previous == null || previous.isNaN()) return sample
    return previous + (sample - previous) * alpha
}
