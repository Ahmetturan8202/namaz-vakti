package com.example

import coil.request.CachePolicy
import com.example.alarm.AlarmScheduler
import com.example.data.local.MosqueImageLoader
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.repository.PrayerRepository
import com.example.data.update.UpdateInstaller
import com.example.widget.resolveNextPrayerForWidget
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditFixesVerificationTest {

    @Test
    fun mosqueImageLoader_networkCachePolicy_coversAllCombinations() {
        assertTrue(MosqueImageLoader.shouldAllowNetworkFetch(wifiOnly = false, isNetworkMetered = false))
        assertTrue(MosqueImageLoader.shouldAllowNetworkFetch(wifiOnly = false, isNetworkMetered = true))
        assertTrue(MosqueImageLoader.shouldAllowNetworkFetch(wifiOnly = true, isNetworkMetered = false))
        assertFalse(MosqueImageLoader.shouldAllowNetworkFetch(wifiOnly = true, isNetworkMetered = true))

        assertEquals(CachePolicy.ENABLED, MosqueImageLoader.networkCachePolicyFor(wifiOnly = false, isNetworkMetered = false))
        assertEquals(CachePolicy.ENABLED, MosqueImageLoader.networkCachePolicyFor(wifiOnly = false, isNetworkMetered = true))
        assertEquals(CachePolicy.ENABLED, MosqueImageLoader.networkCachePolicyFor(wifiOnly = true, isNetworkMetered = false))
        assertEquals(CachePolicy.DISABLED, MosqueImageLoader.networkCachePolicyFor(wifiOnly = true, isNetworkMetered = true))
    }

    @Test
    fun mosqueImageLoader_disablesStrictCacheHeadersForOfflinePrefetch() {
        assertFalse(MosqueImageLoader.DEFAULT_RESPECT_CACHE_HEADERS)
    }

    @Test
    fun alarmScheduler_parseDateTime_rejectsInvalidAndRolloverValues() {
        assertNull(AlarmScheduler.parseDateTime("2026-06-15", "05:99"))
        assertNull(AlarmScheduler.parseDateTime("2026-06-15", "25:00"))
        assertNull(AlarmScheduler.parseDateTime("2026-02-30", "05:30"))
        assertNull(AlarmScheduler.parseDateTime("2026-06-15", "invalid"))
        assertNull(AlarmScheduler.parseDateTime("15-06-2026", "05:30"))

        val standard = AlarmScheduler.parseDateTime("2026-06-15", "05:30")
        assertNotNull(standard)
        assertEquals(5, standard?.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, standard?.get(Calendar.MINUTE))

        val singleDigitHour = AlarmScheduler.parseDateTime("2026-06-15", "5:05")
        assertNotNull(singleDigitHour)
        assertEquals(5, singleDigitHour?.get(Calendar.HOUR_OF_DAY))
        assertEquals(5, singleDigitHour?.get(Calendar.MINUTE))

        val withSuffix = AlarmScheduler.parseDateTime("2026-06-15", "05:45 (TRT)")
        assertNotNull(withSuffix)
        assertEquals(5, withSuffix?.get(Calendar.HOUR_OF_DAY))
        assertEquals(45, withSuffix?.get(Calendar.MINUTE))
    }

    @Test
    fun updateInstaller_hasSufficientStorage_checksBufferAndLength() {
        val mb = 1024L * 1024L
        assertFalse(UpdateInstaller.hasSufficientStorage(usableBytes = 0L, contentLength = 10L * mb))
        assertFalse(UpdateInstaller.hasSufficientStorage(usableBytes = 20L * mb, contentLength = 10L * mb, minBufferBytes = 16L * mb))
        assertTrue(UpdateInstaller.hasSufficientStorage(usableBytes = 26L * mb, contentLength = 10L * mb, minBufferBytes = 16L * mb))
        assertFalse(UpdateInstaller.hasSufficientStorage(usableBytes = 8L * mb, contentLength = -1L, minBufferBytes = 16L * mb))
        assertTrue(UpdateInstaller.hasSufficientStorage(usableBytes = 20L * mb, contentLength = -1L, minBufferBytes = 16L * mb))
    }

    @Test
    fun updateInstaller_verifyDownloadedApkOrDelete_deletesOnMismatch() {
        val tempFile = File.createTempFile("audit_apk_test", ".apk")
        try {
            val content = "sample-apk-bytes".toByteArray()
            tempFile.writeBytes(content)
            val expectedSha = MessageDigest.getInstance("SHA-256")
                .digest(content)
                .joinToString("") { "%02x".format(it) }

            assertTrue(UpdateInstaller.verifyDownloadedApkOrDelete(tempFile, expectedSha))
            assertTrue(tempFile.exists())

            assertFalse(UpdateInstaller.verifyDownloadedApkOrDelete(tempFile, "0".repeat(64)))
            assertFalse(tempFile.exists())
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    @Test
    fun prayerRepository_currentDateFlow_handlesDstTransitionsExactly() = runBlocking {
        val berlin = ZoneId.of("Europe/Berlin")

        // Spring forward: 2026-03-29 clocks jump 02:00 -> 03:00; poll delay capped at 30s,
        // same-day poll emits no duplicate, and near-midnight delay uses exact remaining time.
        val springDelays = mutableListOf<Long>()
        var springIdx = 0
        val springDates = listOf(
            LocalDateTime.of(2026, 3, 29, 1, 0),
            LocalDateTime.of(2026, 3, 29, 23, 59, 45),
            LocalDateTime.of(2026, 3, 30, 0, 0)
        )
        val springEmissions = PrayerRepository.currentDateFlow(
            nowProvider = { springDates[springIdx++] },
            delayFn = { springDelays.add(it) },
            maxEmissions = 2,
            zoneId = berlin
        ).toList()
        assertEquals(listOf("2026-03-29", "2026-03-30"), springEmissions)
        assertEquals(listOf(PrayerRepository.MAX_DATE_FLOW_POLL_MILLIS, 15_250L), springDelays)

        // Fall back: 2026-10-25 clocks repeat 02:00-03:00; poll delay capped at 30s with no duplicate emission.
        val fallDelays = mutableListOf<Long>()
        var fallIdx = 0
        val fallDates = listOf(
            LocalDateTime.of(2026, 10, 25, 1, 0),
            LocalDateTime.of(2026, 10, 25, 2, 30),
            LocalDateTime.of(2026, 10, 25, 23, 59, 50),
            LocalDateTime.of(2026, 10, 26, 0, 0)
        )
        val fallEmissions = PrayerRepository.currentDateFlow(
            nowProvider = { fallDates[fallIdx++] },
            delayFn = { fallDelays.add(it) },
            maxEmissions = 2,
            zoneId = berlin
        ).toList()
        assertEquals(listOf("2026-10-25", "2026-10-26"), fallEmissions)
        assertEquals(
            listOf(
                PrayerRepository.MAX_DATE_FLOW_POLL_MILLIS,
                PrayerRepository.MAX_DATE_FLOW_POLL_MILLIS,
                10_250L
            ),
            fallDelays
        )
    }

    @Test
    fun widgetSupport_resolveNextPrayerAfterIsha_usesTomorrowFajrWhenAvailable() {
        val today = PrayerDayEntity(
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

        val afterIshaWithTomorrow = resolveNextPrayerForWidget(
            day = today,
            tomorrowDay = tomorrow,
            currentMinutes = 23 * 60
        )
        assertEquals("İmsak", afterIshaWithTomorrow.first)
        assertEquals("04:08", afterIshaWithTomorrow.second)
        assertEquals(60 + 248, afterIshaWithTomorrow.third)

        val afterIshaWithoutTomorrow = resolveNextPrayerForWidget(
            day = today,
            tomorrowDay = null,
            currentMinutes = 23 * 60
        )
        assertEquals("İmsak", afterIshaWithoutTomorrow.first)
        assertEquals("04:10", afterIshaWithoutTomorrow.second)
        assertEquals(60 + 250, afterIshaWithoutTomorrow.third)
    }
}
