package com.compass_cat.util

import java.util.Locale

internal fun formatCoordinate(value: Double): String {
    return String.format(Locale.US, "%.4f", value)
}

internal fun speedReadout(speedKmh: Float?): String {
    if (speedKmh == null || speedKmh.isNaN()) return "Spd: ---"
    return "Spd: ${String.format(Locale.US, "%.1f", speedKmh)} km/h"
}

internal fun altitudeReadout(altitudeM: Float?): String {
    if (altitudeM == null || altitudeM.isNaN()) return "Alt: ---"
    return "Alt: ${String.format(Locale.US, "%.0f", altitudeM)} m"
}

internal fun declinationReadout(declinationDeg: Float?): String {
    if (declinationDeg == null || declinationDeg.isNaN()) return "Decl: ---"
    return "Decl: ${String.format(Locale.US, "%+.1f", declinationDeg)}°"
}

/** [bearingDeg] is unrounded. A missing heading stays blank instead of looking like 0°. */
internal fun courseReadout(prefix: String, bearingDeg: Float?, trueNorth: Boolean): String {
    if (bearingDeg == null || bearingDeg.isNaN()) return "$prefix ---"
    val suffix = if (trueNorth) "°T" else "°M"
    return "$prefix ${roundedBearing(bearingDeg)}$suffix"
}
