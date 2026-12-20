package com.example

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.PrayerSilenceSchedule
import com.example.geofence.PrayerTimeSilenceManager
import com.example.geofence.SilencePrayer
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrayerTimeSilenceTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PrayerTimeSilenceManager.getPrefs(context).edit().clear().apply()
        MosqueGeofenceManager.getPrefs(context).edit().clear().apply()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
    }

    @Test
    fun testDaysFormattingAndToggle() {
        assertEquals("Her gün", PrayerTimeSilenceManager.formatDaysSummary("1,2,3,4,5,6,7"))
        assertEquals("Hafta içi", PrayerTimeSilenceManager.formatDaysSummary("1,2,3,4,5"))
        assertEquals("Hafta sonu", PrayerTimeSilenceManager.formatDaysSummary("6,7"))
        assertEquals("Sadece Cuma", PrayerTimeSilenceManager.formatDaysSummary("5"))
        assertEquals("Pzt, Çar, Cum", PrayerTimeSilenceManager.formatDaysSummary("3,1,5"))
        assertEquals("Gün seçilmedi", PrayerTimeSilenceManager.formatDaysSummary(""))

        val toggledOff = PrayerTimeSilenceManager.toggleDayInCsv("1,2,3,4,5,6,7", 3)
        assertEquals("1,2,4,5,6,7", toggledOff)

        val toggledOn = PrayerTimeSilenceManager.toggleDayInCsv(toggledOff, 3)
        assertEquals("1,2,3,4,5,6,7", toggledOn)
    }

    @Test
    fun testNextOccurrenceSkipsToFridayOnly() {
        // Saturday, 2026-12-19 12:00 local time
        val satNoon = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 19, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val fridayOnlyDhuhr = PrayerSilenceSchedule(
            prayer = SilencePrayer.DHUHR,
            enabled = true,
            daysCsv = PrayerTimeSilenceManager.FRIDAY_ONLY_CSV,
            durationMinutes = 45
        )

        val next = PrayerTimeSilenceManager.computeNextOccurrenceForPrayer(
            schedule = fridayOnlyDhuhr,
            nowMillis = satNoon
        ) { "13:05" }

        assertNotNull("Next Friday occurrence should be found", next)
        val cal = Calendar.getInstance().apply { timeInMillis = next!!.triggerMillis }
        assertEquals(Calendar.FRIDAY, cal.get(Calendar.DAY_OF_WEEK))
        assertEquals(13, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(5, cal.get(Calendar.MINUTE))
        assertEquals(45, next!!.durationMinutes)
        assertFalse(next.isToday)
    }

    @Test
    fun testNextOccurrenceAdvancesToTomorrowWhenPassed() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 19, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val dailyDhuhr = PrayerSilenceSchedule(
            prayer = SilencePrayer.DHUHR,
            enabled = true,
            daysCsv = PrayerTimeSilenceManager.ALL_DAYS_CSV,
            durationMinutes = 30
        )

        val next = PrayerTimeSilenceManager.computeNextOccurrenceForPrayer(
            schedule = dailyDhuhr,
            nowMillis = now
        ) { "13:00" }

        assertNotNull(next)
        assertFalse("13:00 already passed at 14:00, should advance to tomorrow", next!!.isToday)
        val cal = Calendar.getInstance().apply { timeInMillis = next.triggerMillis }
        assertEquals(20, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun testActivateAndEndRestoresNormalSound() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL

        val started = PrayerTimeSilenceManager.activateSilenceSession(
            context = context,
            prayerName = "Öğle",
            durationMinutes = 30,
            vibrateOnly = true
        )
        assertTrue(started)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, am.ringerMode)
        assertTrue(PrayerTimeSilenceManager.isHoldingMute(context))
        assertTrue(PrayerTimeSilenceManager.isCurrentlySilenced(context))

        val ended = PrayerTimeSilenceManager.endSilenceSession(context, "Test end")
        assertTrue(ended)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, am.ringerMode)
        assertFalse(PrayerTimeSilenceManager.isHoldingMute(context))
        assertFalse(PrayerTimeSilenceManager.isCurrentlySilenced(context))
    }

    @Test
    fun testActivateWhenAlreadyVibratePreservesUserPreference() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = AudioManager.RINGER_MODE_VIBRATE

        val started = PrayerTimeSilenceManager.activateSilenceSession(
            context = context,
            prayerName = "İkindi",
            durationMinutes = 20,
            vibrateOnly = true
        )
        assertTrue(started)
        assertFalse(PrayerTimeSilenceManager.isHoldingMute(context))

        PrayerTimeSilenceManager.endSilenceSession(context, "Test end")
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, am.ringerMode)
    }

    @Test
    fun testLocationMosqueExitDoesNotUnmuteDuringTimeBasedSilence() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL

        // Time-based silence is active and holding mute
        PrayerTimeSilenceManager.activateSilenceSession(
            context = context,
            prayerName = "Akşam",
            durationMinutes = 30,
            vibrateOnly = true
        )
        // Simulate location mosque mode also thinking it muted the phone
        MosqueGeofenceManager.getPrefs(context).edit()
            .putBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, true)
            .putInt(MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
            .apply()

        MosqueGeofenceManager.restoreDeviceSound(context, "Geofence EXIT")
        // Should stay silent until time-based silence expires
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, am.ringerMode)

        // Ending time-based silence now restores sound
        PrayerTimeSilenceManager.endSilenceSession(context, "Timer ended")
        assertEquals(AudioManager.RINGER_MODE_NORMAL, am.ringerMode)
    }

    @Test
    fun testApplyDaysAndDurationToAll() {
        PrayerTimeSilenceManager.applyDaysAndDurationToAll(
            context = context,
            daysCsv = PrayerTimeSilenceManager.WEEKDAYS_CSV,
            durationMinutes = 45
        )
        SilencePrayer.entries.forEach { prayer ->
            assertEquals(PrayerTimeSilenceManager.WEEKDAYS_CSV, PrayerTimeSilenceManager.getPrayerDays(context, prayer))
            assertEquals(45, PrayerTimeSilenceManager.getPrayerDurationMinutes(context, prayer))
        }
    }
}
