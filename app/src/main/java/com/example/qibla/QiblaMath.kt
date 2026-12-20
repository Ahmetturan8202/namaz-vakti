package com.example.qibla

import android.hardware.GeomagneticField
import android.location.Location
import kotlin.math.*

/**
 * Mathematical calculations and formulas for precision Qibla Compass.
 */
object QiblaMath {

    // Holy Kaaba, Mecca fixed coordinates
    const val KAABA_LATITUDE = 21.422487
    const val KAABA_LONGITUDE = 39.826206

    // Target alignment tolerance (±2.0 degrees as requested)
    const val ALIGNMENT_TOLERANCE_DEGREES = 2.0f

    /**
     * Calculates the true bearing (0..360°) towards Kaaba using great-circle initial bearing.
     */
    fun calculateQiblaBearing(userLatitude: Double, userLongitude: Double): Float {
        val lat1 = Math.toRadians(userLatitude)
        val lon1 = Math.toRadians(userLongitude)
        val lat2 = Math.toRadians(KAABA_LATITUDE)
        val lon2 = Math.toRadians(KAABA_LONGITUDE)

        val dLon = lon2 - lon1
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val initialBearingRad = atan2(y, x)
        val initialBearingDeg = Math.toDegrees(initialBearingRad).toFloat()
        return normalize360(initialBearingDeg)
    }

    /**
     * Calculates great-circle distance in kilometers from user location to Kaaba using Haversine formula.
     */
    fun calculateDistanceToKaabaKm(userLatitude: Double, userLongitude: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(KAABA_LATITUDE - userLatitude)
        val dLon = Math.toRadians(KAABA_LONGITUDE - userLongitude)
        val lat1 = Math.toRadians(userLatitude)
        val lat2 = Math.toRadians(KAABA_LATITUDE)

        val a = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }

    /**
     * Calculates magnetic declination in degrees using Android's [GeomagneticField]
     * model based on user's geographic coordinates and current time.
     * Positive is East, negative is West.
     */
    fun calculateMagneticDeclination(
        latitude: Double,
        longitude: Double,
        altitude: Double = 0.0,
        timeMillis: Long = System.currentTimeMillis()
    ): Float {
        return try {
            val geoField = GeomagneticField(
                latitude.toFloat(),
                longitude.toFloat(),
                altitude.toFloat().coerceAtLeast(0f),
                timeMillis
            )
            geoField.declination
        } catch (e: Exception) {
            0.0f
        }
    }

    /**
     * Converts magnetic azimuth (from sensor) into True Geographic North azimuth
     * by applying the local magnetic declination.
     */
    fun calculateTrueNorthAzimuth(magneticAzimuth: Float, declination: Float): Float {
        return normalize360(magneticAzimuth + declination)
    }

    /**
     * Calculates the relative angle between device heading and Qibla bearing.
     * Result is in range [-180°, +180°].
     * 0° means device is pointing directly towards Kaaba.
     * Negative means Qibla is to the left (counter-clockwise).
     * Positive means Qibla is to the right (clockwise).
     */
    fun calculateRelativeQiblaAngle(deviceTrueHeading: Float, qiblaBearing: Float): Float {
        return normalize180(qiblaBearing - deviceTrueHeading)
    }

    /**
     * Checks if the device is aligned with Qibla within the ±2° tolerance.
     */
    fun isAlignedWithQibla(relativeAngle: Float, tolerance: Float = ALIGNMENT_TOLERANCE_DEGREES): Boolean {
        return abs(relativeAngle) <= tolerance
    }

    /**
     * Normalizes an angle into [0, 360) degrees.
     */
    fun normalize360(angle: Float): Float {
        var a = angle % 360f
        if (a < 0f) a += 360f
        return a
    }

    /**
     * Normalizes an angle into [-180, +180] degrees.
     */
    fun normalize180(angle: Float): Float {
        var a = angle % 360f
        while (a <= -180f) a += 360f
        while (a > 180f) a -= 360f
        return a
    }
}

/**
 * Angular Low-Pass Filter to eliminate sensor micro-jitters without delay
 * and handling the 0° / 360° circular discontinuity correctly.
 */
class AngularLowPassFilter(private val alpha: Float = 0.15f) {
    private var smoothed: Float? = null

    /**
     * Feeds a new angle in [0, 360) and returns the smoothed angle.
     */
    fun filter(newAngle: Float): Float {
        val current = smoothed ?: run {
            smoothed = newAngle
            return newAngle
        }

        var diff = newAngle - current
        while (diff < -180f) diff += 360f
        while (diff > 180f) diff -= 360f

        val result = QiblaMath.normalize360(current + alpha * diff)
        smoothed = result
        return result
    }

    fun reset() {
        smoothed = null
    }
}
