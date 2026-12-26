package com.example

import com.example.widget.fromPreferences
import com.example.widget.writeToPreferences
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

    @Test
    fun testCalculateNextPrayerTriggerMillis_midDayAfterIshaAndEdgeCases() {
        val today = com.example.data.local.entity.PrayerDayEntity(
            date = "2026-06-15",
            fajr = "04:10",
            sunrise = "05:45",
            dhuhr = "13:10",
            asr = "17:05",
            maghrib = "20:35",
            isha = "22:05",
            city = "İstanbul",
            district = "Fatih"
        )
        val tomorrow = today.copy(date = "2026-06-16", fajr = "04:08")

        // Null day -> 0L
        assertEquals(0L, com.example.widget.calculateNextPrayerTriggerMillis(null, tomorrow, 1_700_000_000_000L))

        // Mid-day 14:20 -> next prayer Asr at 17:05 today
        val midDayNow = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 14, 20, 33)
            set(Calendar.MILLISECOND, 123)
        }.timeInMillis
        val expectedAsr = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 17, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedAsr, com.example.widget.calculateNextPrayerTriggerMillis(today, tomorrow, midDayNow))

        // After Isha 23:10 -> tomorrow's Fajr 04:08 on June 16
        val afterIshaNow = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 23, 10, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val expectedTomorrowFajr = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 16, 4, 8, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedTomorrowFajr, com.example.widget.calculateNextPrayerTriggerMillis(today, tomorrow, afterIshaNow))

        // After Isha without tomorrowDay -> falls back to today's Fajr 04:10 on June 16
        val expectedFallbackFajr = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 16, 4, 10, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedFallbackFajr, com.example.widget.calculateNextPrayerTriggerMillis(today, null, afterIshaNow))

        // Malformed time skipped safely, trailing timezone suffix parsed cleanly
        val trickyDay = today.copy(fajr = "bad", sunrise = "05:45 (TRT)")
        val morningNow = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 4, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val expectedSunrise = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 5, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedSunrise, com.example.widget.calculateNextPrayerTriggerMillis(trickyDay, null, morningNow))
    }

    @Test
    fun testWidgetPrayerUiData_nextTriggerAtMillisRoundTrip() {
        val targetMillis = 1_781_550_300_000L
        val initial = com.example.widget.WidgetPrayerUiData(
            prayerDay = null,
            locationText = "İstanbul, Fatih",
            dateText = "15 Haziran",
            hijriDate = "29 Zilhicce",
            nextName = "İkindi",
            nextTime = "17:05",
            countdown = "02:45 kaldı",
            slots = List(6) { com.example.widget.WidgetPrayerSlot("V$it", "0$it:00", it == 3) },
            isLocationLocked = false,
            missingBackgroundLocation = false,
            lastQuranPage = 5,
            nextTriggerAtMillis = targetMillis
        )
        val prefs = androidx.datastore.preferences.core.mutablePreferencesOf()
        initial.writeToPreferences(prefs)
        val restored = initial.copy(nextTriggerAtMillis = 0L).fromPreferences(prefs)
        assertEquals(targetMillis, restored.nextTriggerAtMillis)
    }
}
