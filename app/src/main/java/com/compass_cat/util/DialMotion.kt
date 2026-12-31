package com.compass_cat.util

import kotlin.math.abs
import kotlin.math.exp

/** Bezel index reading. The card's canvas rotation is the opposite of this number. */
internal fun bezelBearing(bezelRotationDeg: Float): Float = wrap360(-bezelRotationDeg)

/**
 * Bearing number after an M/T tap that keeps the same direction on the ground.
 * True = magnetic + [declinationDeg]. [toTrue] is the reference after the tap.
 */
internal fun bearingAfterReferenceSwitch(
    bearingDeg: Float,
    toTrue: Boolean,
    declinationDeg: Float,
): Float {
    val delta = if (toTrue) declinationDeg else -declinationDeg
    return wrap360(bearingDeg + delta)
}

/**
 * Rotation to add to the bezel card for [bearingAfterReferenceSwitch].
 * Positive canvas rotation is clockwise and lowers the BRG number.
 */
internal fun referenceSwitchCardTurn(toTrue: Boolean, declinationDeg: Float): Float {
    return if (toTrue) -declinationDeg else declinationDeg
}

/** Letter N on the bezel. 0 is 12 o'clock, positive is clockwise, matching canvas rotation. */
internal fun bezelNorthScreenAngle(bezelRotationDeg: Float): Float = wrap360(bezelRotationDeg)

/** Red triangle. The rose is rotated counter-clockwise by the magnetic heading. */
internal fun magneticNorthScreenAngle(magneticHeadingDeg: Float): Float = wrap360(-magneticHeadingDeg)

/**
 * Blue triangle. West (negative) declination draws it clockwise of the red triangle,
 * because true north is then east of magnetic north.
 */
internal fun trueNorthScreenAngle(magneticHeadingDeg: Float, declinationDeg: Float): Float {
    return wrap360(-magneticHeadingDeg - declinationDeg)
}

/** Fold any angle into `[0, 360)`. */
internal fun wrap360(deg: Float): Float {
    val wrapped = deg % 360f
    return if (wrapped < 0f) wrapped + 360f else wrapped
}

/** Nearest whole degree in `[0, 360)`. 359.6° reads as 0. */
internal fun roundedBearing(deg: Float): Int {
    val whole = wrap360(deg + 0.5f).toInt()
    return if (whole >= 360) 0 else whole
}

/** Direction 12 o'clock points. True heading adds declination only when the caller has one. */
internal fun displayedHeading(magneticDeg: Float, trueNorth: Boolean, declinationDeg: Float): Float {
    return if (trueNorth) wrap360(magneticDeg + declinationDeg) else wrap360(magneticDeg)
}

/** Shortest signed turn from [from] to [to], in `(-180, 180]`. */
internal fun shortestDelta(from: Float, to: Float): Float {
    var delta = wrap360(to) - wrap360(from)
    if (delta > 180f) delta -= 360f
    if (delta <= -180f) delta += 360f
    return delta
}

/**
 * Move [current] toward [target] by one critically damped step.
 * The result never passes the target.
 */
internal fun approach(current: Float, target: Float, dtSec: Float, tauSec: Float): Float {
    if (dtSec <= 0f) return current
    if (tauSec <= 0f) return target
    val alpha = 1f - exp(-dtSec / tauSec)
    return current + (target - current) * alpha
}

/**
 * Small crown moves keep the full glide time so a detent eases instead of popping.
 * A large backlog shortens the time so a fast spin does not trail the finger.
 */
internal fun followTau(errorDeg: Float, baseTauSec: Float, fullGlideDeg: Float): Float {
    val mag = abs(errorDeg)
    if (mag <= fullGlideDeg || fullGlideDeg <= 0f) return baseTauSec
    val scale = (fullGlideDeg / mag).coerceIn(0.2f, 1f)
    return baseTauSec * scale
}

/**
 * Display angle that eases toward a target.
 * [circular] angles take the short way around 360. A bezel target is not circular:
 * it keeps the direction of the crown so a fast spin cannot reverse.
 */
internal class SmoothAngle(
    private val circular: Boolean,
    private val baseTauSec: Float,
    private val fullGlideDeg: Float,
    private val settleDeg: Float,
    private val wakeDeg: Float,
) {
    var target: Float = 0f
        private set

    var value: Float = 0f
        private set

    fun setTarget(next: Float) {
        target = if (circular) wrap360(next) else next
    }

    fun add(delta: Float) {
        target += delta
    }

    fun snap() {
        if (circular) target = wrap360(target)
        value = if (circular) wrap360(target) else target
    }

    fun shouldWake(): Boolean = abs(error()) > wakeDeg

    /** @return true while the displayed angle still needs another frame */
    fun step(dtSec: Float): Boolean {
        val error = error()
        if (abs(error) <= settleDeg) {
            snap()
            return false
        }
        val tau = followTau(error, baseTauSec, fullGlideDeg)
        value += approach(0f, error, dtSec, tau)
        if (circular) value = wrap360(value)
        if (abs(error()) <= settleDeg) {
            snap()
            return false
        }
        return true
    }

    /** Keep an unwrapped bezel target from growing without bound once it has settled. */
    fun rebase(limit: Float = 100_000f) {
        if (circular || abs(target) < limit) return
        val wrapped = wrap360(target)
        val offset = value - target
        target = wrapped
        value = wrapped + offset
    }

    private fun error(): Float {
        return if (circular) shortestDelta(value, target) else target - value
    }
}
