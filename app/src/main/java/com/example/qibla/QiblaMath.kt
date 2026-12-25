package com.example.qibla

import android.hardware.GeomagneticField
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.*

data class SolarPosition(
    val azimuthDeg: Float,
    val elevationDeg: Float
)

data class QiblaSolarTime(
    val time: LocalTime,
    val sunAzimuthDeg: Float,
    val sunElevationDeg: Float,
    val formattedTime: String
)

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
     * NOAA solar position equations for a given local date, minute of day (0..1439),
     * timezone offset in hours, latitude (+N), and longitude (+E).
     */
    fun calculateSolarPosition(
        latitude: Double,
        longitude: Double,
        date: LocalDate,
        minuteOfDay: Int,
        timezoneOffsetHours: Double
    ): SolarPosition {
        val daysInYear = if (date.isLeapYear) 366.0 else 365.0
        val dayOfYear = date.dayOfYear.toDouble()
        val fractionalHour = minuteOfDay / 60.0

        val gamma = (2.0 * Math.PI / daysInYear) * (dayOfYear - 1.0 + (fractionalHour - 12.0) / 24.0)

        val eqTimeMinutes = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )

        val declRad = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

        val timeOffset = eqTimeMinutes + 4.0 * longitude - 60.0 * timezoneOffsetHours
        val trueSolarTime = minuteOfDay.toDouble() + timeOffset
        val haDeg = (trueSolarTime / 4.0) - 180.0
        val haRad = Math.toRadians(haDeg)
        val latRad = Math.toRadians(latitude)

        val cosZenith = (sin(latRad) * sin(declRad) + cos(latRad) * cos(declRad) * cos(haRad))
            .coerceIn(-1.0, 1.0)
        val zenithDeg = Math.toDegrees(acos(cosZenith))
        val elevationDeg = (90.0 - zenithDeg).toFloat()

        // Clockwise azimuth from True North: East=90, South=180, West=270
        val azY = -cos(declRad) * sin(haRad)
        val azX = sin(declRad) * cos(latRad) - cos(declRad) * sin(latRad) * cos(haRad)
        val azimuthDeg = normalize360(Math.toDegrees(atan2(azY, azX)).toFloat())

        return SolarPosition(azimuthDeg = azimuthDeg, elevationDeg = elevationDeg)
    }

    /**
     * Finds the local minute of day when the Sun's azimuth matches the Qibla bearing
     * while the Sun is above the horizon (elevation > 0°), scanning in 1-minute steps.
     * Returns null if the Sun never matches Qibla azimuth above the horizon on [date].
     */
    fun calculateQiblaTime(
        latitude: Double,
        longitude: Double,
        date: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): QiblaSolarTime? {
        val qiblaBearing = calculateQiblaBearing(latitude, longitude)
        val noonInstant = date.atTime(12, 0).atZone(zoneId).toInstant()
        val timezoneOffsetHours = zoneId.rules.getOffset(noonInstant).totalSeconds / 3600.0

        var bestMinute = -1
        var bestDiff = Float.MAX_VALUE
        var bestSolarPos: SolarPosition? = null

        for (minute in 0 until 1440) {
            val solarPos = calculateSolarPosition(
                latitude = latitude,
                longitude = longitude,
                date = date,
                minuteOfDay = minute,
                timezoneOffsetHours = timezoneOffsetHours
            )
            if (solarPos.elevationDeg <= 0f) continue

            val diff = abs(normalize180(solarPos.azimuthDeg - qiblaBearing))
            if (diff < bestDiff) {
                bestDiff = diff
                bestMinute = minute
                bestSolarPos = solarPos
            }
        }

        if (bestMinute < 0 || bestSolarPos == null || bestDiff > 2.0f) {
            return null
        }

        val time = LocalTime.of(bestMinute / 60, bestMinute % 60)
        return QiblaSolarTime(
            time = time,
            sunAzimuthDeg = bestSolarPos.azimuthDeg,
            sunElevationDeg = bestSolarPos.elevationDeg,
            formattedTime = String.format(Locale.US, "%02d:%02d", time.hour, time.minute)
        )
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
