package com.example

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.entity.MosqueEntity
import com.example.data.repository.MosqueRepository
import com.example.data.remote.MosqueSearchResult
import com.example.geofence.GeofenceBroadcastReceiver
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.MosqueModeAlarmReceiver
import com.example.geofence.PrayerTimeSilenceManager
import com.example.geofence.SilenceController
import com.example.receiver.AlarmReceiver
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinalCheck1013Test {

    private lateinit var context: Context
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        Shadows.shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        MosqueGeofenceManager.getPrefs(context).edit().clear().commit()
        context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    // --- 1. Temp exit geofence re-registration ---

    @Test
    fun item1_shouldReregisterTempExitGeofenceRespectsActiveAndForceFlags() {
        assertFalse(SilenceController.shouldReregisterTempExitGeofence(isLocked = false, hasActiveExitGeofence = false, force = false))
        assertFalse(SilenceController.shouldReregisterTempExitGeofence(isLocked = false, hasActiveExitGeofence = false, force = true))
        assertFalse(SilenceController.shouldReregisterTempExitGeofence(isLocked = true, hasActiveExitGeofence = true, force = false))
        assertTrue(SilenceController.shouldReregisterTempExitGeofence(isLocked = true, hasActiveExitGeofence = false, force = false))
        assertTrue(SilenceController.shouldReregisterTempExitGeofence(isLocked = true, hasActiveExitGeofence = true, force = true))

        val sourceFile = File("src/main/java/com/example/geofence/SilenceController.kt")
        assertTrue(sourceFile.exists())
        val source = sourceFile.readText()
        assertTrue(source.contains("initialTrigger = GeofencingRequest.INITIAL_TRIGGER_EXIT"))
        assertTrue(source.contains("initialTrigger: Int = 0"))
    }

    // --- 2. AlarmReceiver ordering and timeout ---

    @Test
    fun item2_alarmReceiverReschedulesBeforeUpdatingWidgetsAndTimesOutSafely() = runBlocking {
        val order = mutableListOf<String>()
        val completed = AlarmReceiver.runPostAlarmTasks(
            reschedule = { order.add("reschedule") },
            updateWidgets = { order.add("widgets") },
            widgetTimeoutMillis = 500L
        )
        assertTrue(completed)
        assertEquals(listOf("reschedule", "widgets"), order)

        val orderOnTimeout = mutableListOf<String>()
        val timedOutCompleted = AlarmReceiver.runPostAlarmTasks(
            reschedule = { orderOnTimeout.add("reschedule") },
            updateWidgets = {
                orderOnTimeout.add("widgets_start")
                delay(500L)
                orderOnTimeout.add("widgets_end")
            },
            widgetTimeoutMillis = 50L
        )
        assertFalse(timedOutCompleted)
        assertEquals(listOf("reschedule", "widgets_start"), orderOnTimeout)
        assertEquals(8_000L, AlarmReceiver.WIDGET_UPDATE_TIMEOUT_MILLIS)
    }

    // --- 3. Auto-import idempotence with closest 60 candidates ---

    @Test
    fun item3_autoImportFiltersDeletedTakesClosest60AndSecondImportAddsZero() {
        val discovered = (1..120).map { i ->
            MosqueSearchResult(
                name = "Cami $i",
                latitude = 41.0 + i * 0.002,
                longitude = 29.0,
                distanceMeters = i * 50f,
                displaySubtitle = "${i * 50}m"
            )
        }
        val deleted = listOf(discovered[0].latitude to discovered[0].longitude)

        val firstBatch = MosqueRepository.selectAutoImportCandidates(
            discovered = discovered,
            deletedCoords = deleted,
            existing = emptyList(),
            limit = 60
        )
        assertEquals(60, firstBatch.size)
        // Candidate #1 was deleted, so closest 60 should be #2..#61
        assertEquals("Cami 2", firstBatch.first().name)
        assertEquals("Cami 61", firstBatch.last().name)

        val existingAfterFirst = firstBatch.mapIndexed { idx, r ->
            MosqueEntity(
                id = (idx + 1).toLong(),
                name = r.name,
                latitude = r.latitude,
                longitude = r.longitude
            )
        }

        val secondBatch = MosqueRepository.selectAutoImportCandidates(
            discovered = discovered,
            deletedCoords = deleted,
            existing = existingAfterFirst,
            limit = 60
        )
        assertEquals(0, secondBatch.size)
    }

    // --- 4. Mosque entry during active time-based silence ---

    @Test
    fun item4_silenceDeviceTakesOverActiveTimeSilenceSession_bothExitOrders() {
        val now = System.currentTimeMillis()
        val timePrefs = context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE)
        val mosquePrefs = MosqueGeofenceManager.getPrefs(context)

        // Scenario A: time session ends while still inside mosque -> stays silent until mosque exit
        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        timePrefs.edit()
            .putBoolean("key_active_silence", true)
            .putBoolean("key_muted_by_time_silence", true)
            .putInt("key_prev_ringer_mode", AudioManager.RINGER_MODE_NORMAL)
            .putLong("key_active_end_millis", now + 10 * 60_000L)
            .commit()

        assertTrue(MosqueGeofenceManager.silenceDevice(context, vibrateOnly = true, mosqueName = "Merkez Camii", mosqueId = 11L))
        assertTrue(mosquePrefs.getBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, mosquePrefs.getInt(MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, -1))
        assertTrue(mosquePrefs.getLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, 0L) > now)

        assertTrue(PrayerTimeSilenceManager.endSilenceSession(context, "vakit bitti"))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)

        assertTrue(MosqueGeofenceManager.restoreDeviceSound(context, "camiden cikildi"))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audioManager.ringerMode)

        // Scenario B: user exits mosque before time session ends -> stays silent until time session ends
        mosquePrefs.edit().clear().commit()
        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        timePrefs.edit()
            .putBoolean("key_active_silence", true)
            .putBoolean("key_muted_by_time_silence", true)
            .putInt("key_prev_ringer_mode", AudioManager.RINGER_MODE_NORMAL)
            .putLong("key_active_end_millis", now + 10 * 60_000L)
            .commit()

        assertTrue(MosqueGeofenceManager.silenceDevice(context, vibrateOnly = true, mosqueName = "Merkez Camii", mosqueId = 12L))
        assertTrue(MosqueGeofenceManager.restoreDeviceSound(context, "erken cikis"))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
        assertFalse(mosquePrefs.getBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, true))

        assertTrue(PrayerTimeSilenceManager.endSilenceSession(context, "vakit bitti"))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audioManager.ringerMode)
    }

    // --- 5. Combined temp exit + mosque exit clears mosque IDs ---

    @Test
    fun item5_combinedExitRemovesAllMosqueIdsBeforeTempExit() {
        MosqueGeofenceManager.addInsideMosqueId(context, "mosque_1")
        MosqueGeofenceManager.addInsideMosqueId(context, "mosque_2")

        val (mosqueIds, isTempExit) = GeofenceBroadcastReceiver.splitExitGeofenceIds(
            listOf("mosque_1", MosqueGeofenceManager.GEOFENCE_ID_TEMP_LOCATION, "mosque_2")
        )
        assertTrue(isTempExit)
        assertEquals(listOf("mosque_1", "mosque_2"), mosqueIds)

        for (reqId in mosqueIds) {
            MosqueGeofenceManager.removeInsideMosqueId(context, reqId)
        }
        assertTrue(MosqueGeofenceManager.getInsideMosqueIds(context).isEmpty())
    }

    // --- 6. Safety timeout floor for late mosque arrivals ---

    @Test
    fun item6_safetyTimeoutExtendsTo45MinutesWhenLessThan30MinutesRemain() {
        val now = 1_000_000_000L

        assertEquals(
            now + MosqueGeofenceManager.DEFAULT_SAFETY_TIMEOUT_MILLIS,
            MosqueGeofenceManager.resolveSafetyTimeoutMillis(now, 0L)
        )
        assertEquals(
            now + MosqueGeofenceManager.DEFAULT_SAFETY_TIMEOUT_MILLIS,
            MosqueGeofenceManager.resolveSafetyTimeoutMillis(now, now - 1_000L)
        )
        assertEquals(
            now + MosqueGeofenceManager.SAFETY_TIMEOUT_EXTEND_MILLIS,
            MosqueGeofenceManager.resolveSafetyTimeoutMillis(now, now + 10 * 60_000L)
        )
        assertNull(
            MosqueGeofenceManager.resolveSafetyTimeoutMillis(now, now + 35 * 60_000L)
        )

        // End-to-end via silenceDevice: saved timeout 10m away gets pushed to ~45m away
        val prefs = MosqueGeofenceManager.getPrefs(context)
        val realNow = System.currentTimeMillis()
        prefs.edit()
            .putLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, realNow + 10 * 60_000L)
            .commit()

        assertTrue(MosqueGeofenceManager.silenceDevice(context, vibrateOnly = true, mosqueName = "Geç Camii", mosqueId = 21L))
        val updatedTimeout = prefs.getLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, 0L)
        assertTrue(
            "Expected timeout extended to >= 45m from now, got ${updatedTimeout - realNow}ms",
            updatedTimeout >= realNow + 44 * 60_000L
        )
    }
}
