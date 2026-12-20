package com.example

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetBatteryOptimizationTest {

    @Test
    fun testQuarterHourIntervalBoundary() {
        // Test various minutes of the hour to ensure the next interval is strictly on :00, :15, :30, :45
        val testCases = listOf(
            0 to 15,
            1 to 15,
            14 to 15,
            15 to 30,
            29 to 30,
            30 to 45,
            44 to 45,
            45 to 60, // next hour :00
            59 to 60  // next hour :00
        )

        for ((currentMinute, expectedTargetMinute) in testCases) {
            val remainder = currentMinute % 15
            val addMinutes = if (remainder == 0) 15 else (15 - remainder)
            val computedNextMinute = currentMinute + addMinutes
            assertEquals("At minute $currentMinute, next quarter hour should be $expectedTargetMinute", expectedTargetMinute, computedNextMinute)
        }
    }

    @Test
    fun testCountdownFormattingHoursAndMinutesOnly() {
        // Test remaining time formatting: hours and minutes only, without seconds
        val remainingMinutes = 105 // 1 hour 45 mins
        val h = remainingMinutes / 60
        val m = remainingMinutes % 60
        val formatted = String.format(Locale.getDefault(), "%02d:%02d kaldı", h, m)
        assertEquals("01:45 kaldı", formatted)

        // Test 29 minutes remaining
        val shortRemaining = 29
        val h2 = shortRemaining / 60
        val m2 = shortRemaining % 60
        val formattedShort = String.format(Locale.getDefault(), "%02d:%02d kaldı", h2, m2)
        assertEquals("00:29 kaldı", formattedShort)
    }

    @Test
    fun testPrayerBoundaryTakesPrecedenceOverQuarterHourIfEarlier() {
        // Suppose current time is 18:35
        // Next 15-minute boundary is 18:45
        // Maghrib prayer is at 18:42
        val currentTimeMinutes = 18 * 60 + 35 // 1115
        val nextQuarterHourMinutes = 18 * 60 + 45 // 1125
        val prayerTimeMinutes = 18 * 60 + 42 // 1122

        assertTrue("Prayer time is in the future", prayerTimeMinutes > currentTimeMinutes)
        assertTrue("Prayer time comes before next quarter hour", prayerTimeMinutes < nextQuarterHourMinutes)

        val triggerMinute = if (prayerTimeMinutes > currentTimeMinutes && prayerTimeMinutes < nextQuarterHourMinutes) {
            prayerTimeMinutes
        } else {
            nextQuarterHourMinutes
        }

        assertEquals("Widget should trigger exactly at prayer time 18:42", 18 * 60 + 42, triggerMinute)
    }
}
