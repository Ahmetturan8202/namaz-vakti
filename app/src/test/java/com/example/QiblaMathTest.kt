package com.example

import com.example.qibla.AngularLowPassFilter
import com.example.qibla.QiblaMath
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QiblaMathTest {

    @Test
    fun testIstanbulQiblaBearingAndDistance() {
        // Istanbul coordinates
        val istanbulLat = 41.0082
        val istanbulLon = 28.9784

        val bearing = QiblaMath.calculateQiblaBearing(istanbulLat, istanbulLon)
        // Istanbul to Mecca bearing is roughly 150° - 153° (South-East)
        assertTrue("Istanbul bearing should be between 145 and 155, was: $bearing", bearing in 145f..155f)

        val distanceKm = QiblaMath.calculateDistanceToKaabaKm(istanbulLat, istanbulLon)
        // Distance Istanbul to Mecca is roughly 2400 km
        assertTrue("Distance should be around 2400km, was: $distanceKm", distanceKm in 2300.0..2600.0)
    }

    @Test
    fun testTrueNorthAzimuthWrapAround() {
        val normal = QiblaMath.calculateTrueNorthAzimuth(120f, 5.5f)
        assertEquals(125.5f, normal, 0.01f)

        // Wrap around 360
        val wrapped = QiblaMath.calculateTrueNorthAzimuth(358f, 5f)
        assertEquals(3.0f, wrapped, 0.01f)

        // Negative declination wrap around 0
        val negativeWrap = QiblaMath.calculateTrueNorthAzimuth(2f, -5f)
        assertEquals(357.0f, negativeWrap, 0.01f)
    }

    @Test
    fun testRelativeQiblaAngle() {
        // Exactly pointing to Qibla
        val exact = QiblaMath.calculateRelativeQiblaAngle(150f, 150f)
        assertEquals(0f, exact, 0.01f)

        // Device is at 145°, Qibla is at 150° -> need to turn right by 5°
        val rightTurn = QiblaMath.calculateRelativeQiblaAngle(145f, 150f)
        assertEquals(5f, rightTurn, 0.01f)

        // Device is at 155°, Qibla is at 150° -> need to turn left by 5°
        val leftTurn = QiblaMath.calculateRelativeQiblaAngle(155f, 150f)
        assertEquals(-5f, leftTurn, 0.01f)

        // Circular wrap: Device at 10°, Qibla at 350° -> turn left by 20°
        val crossZero = QiblaMath.calculateRelativeQiblaAngle(10f, 350f)
        assertEquals(-20f, crossZero, 0.01f)
    }

    @Test
    fun testQiblaAlignmentTolerance() {
        // Within ±2.0°
        assertTrue(QiblaMath.isAlignedWithQibla(0f))
        assertTrue(QiblaMath.isAlignedWithQibla(1.0f))
        assertTrue(QiblaMath.isAlignedWithQibla(-1.0f))
        assertTrue(QiblaMath.isAlignedWithQibla(2.0f))
        assertTrue(QiblaMath.isAlignedWithQibla(-2.0f))

        // Outside ±2.0°
        assertFalse(QiblaMath.isAlignedWithQibla(2.1f))
        assertFalse(QiblaMath.isAlignedWithQibla(-2.1f))
        assertFalse(QiblaMath.isAlignedWithQibla(15.0f))
        assertFalse(QiblaMath.isAlignedWithQibla(-45.0f))
    }

    @Test
    fun testAngularLowPassFilterWrapAround() {
        val filter = AngularLowPassFilter(alpha = 0.5f)

        // First sample
        val first = filter.filter(359f)
        assertEquals(359f, first, 0.01f)

        // Second sample across the 0°/360° boundary to 1°
        // Difference across boundary is +2° (not -358°!)
        // Filter result should be around 359° + 0.5 * 2° = 360° (or 0°)
        val second = filter.filter(1f)
        assertTrue(
            "Filter should smoothly interpolate around 0°, got: $second",
            second in 359.5f..360f || second in 0f..0.5f
        )
    }
}
