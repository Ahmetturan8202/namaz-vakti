package com.example

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.location.Location
import android.media.AudioManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlarmScheduler
import com.example.alarm.ReliableAlarm
import com.example.alarm.SpecialReminderScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.SpecialReminderSettings
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.MosqueEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.repository.MosqueRepository
import com.example.data.repository.PrayerRepository
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.MosqueModeAlarmReceiver
import com.example.geofence.PrayerTimeSilenceManager
import com.example.geofence.PrayerTimeSilenceReceiver
import com.example.geofence.SilenceController
import com.example.receiver.SpecialReminderReceiver
import com.example.service.PrayerForegroundService
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BugFixPackage1013Test {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var alarmManager: AlarmManager
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        Shadows.shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        MosqueGeofenceManager.getPrefs(context).edit().clear().commit()
        context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("deleted_auto_mosques_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun makeLocation(lat: Double, lon: Double, accuracy: Float?, timeMillis: Long): Location {
        return Location("test").apply {
            latitude = lat
            longitude = lon
            time = timeMillis
            if (accuracy != null) {
                this.accuracy = accuracy
            }
        }
    }

    private fun sampleDay(date: String = "2026-12-26"): PrayerDayEntity = PrayerDayEntity(
        date = date,
        fajr = "06:30",
        sunrise = "08:00",
        dhuhr = "13:05",
        asr = "15:35",
        maghrib = "17:45",
        isha = "19:10",
        city = "İstanbul",
        district = "Bağcılar"
    )

    // --- A1 / A2: ReliableAlarm uses setAlarmClock across schedulers ---

    @Test
    fun a1_reliableAlarmSchedulesViaAlarmClock() {
        val triggerAt = System.currentTimeMillis() + 60 * 60_000L
        val pi = PendingIntent.getBroadcast(
            context,
            42001,
            Intent(context, MosqueModeAlarmReceiver::class.java).apply {
                action = MosqueModeAlarmReceiver.ACTION_MOSQUE_MODE_TIMEOUT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val scheduled = ReliableAlarm.schedule(context, triggerAt, pi)
        assertTrue(scheduled)

        val nextClock = alarmManager.nextAlarmClock
        assertNotNull(nextClock)
        assertEquals(triggerAt, nextClock!!.triggerTime)
    }

    @Test
    fun a2_mosqueSafetyTimeoutUsesAlarmClockAndPersistsMetadata() {
        val timeoutAt = System.currentTimeMillis() + 45 * 60_000L
        MosqueModeAlarmReceiver.scheduleSafetyTimeout(context, timeoutAt, "Öğle")

        val prefs = MosqueGeofenceManager.getPrefs(context)
        assertEquals(timeoutAt, prefs.getLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, 0L))
        assertEquals("Öğle", prefs.getString(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_PRAYER_NAME, null))

        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        assertTrue(scheduled.any { it.alarmClockInfo != null && it.triggerAtMs == timeoutAt })

        MosqueModeAlarmReceiver.cancelSafetyTimeout(context)
        assertFalse(prefs.contains(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS))
        assertFalse(prefs.contains(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_PRAYER_NAME))
    }

    @Test
    fun a2_alarmSchedulerMosqueAlarmsUseAlarmClock() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = sampleDay("2026-12-26")
        AlarmScheduler.scheduleMosqueModeAlarms(
            context = context,
            alarmManager = alarmManager,
            todayEntity = today,
            settings = AlarmSettingsEntity(mosqueModeEnabled = true),
            nowMillis = cal.timeInMillis,
            hasActiveMosquesOverride = true
        )

        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        assertTrue(scheduled.isNotEmpty())
        assertTrue(scheduled.all { it.alarmClockInfo != null })
    }

    @Test
    fun a2_prayerTimeSilenceEndAlarmUsesAlarmClock() {
        val endAt = System.currentTimeMillis() + 30 * 60_000L
        PrayerTimeSilenceManager.scheduleEndAlarm(context, endAt, "İkindi")

        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        assertTrue(scheduled.any { it.alarmClockInfo != null && it.triggerAtMs == endAt })
    }

    @Test
    fun a2_specialReminderSchedulerUsesAlarmClock() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 24, 10, 0, 0) // Thursday
            set(Calendar.MILLISECOND, 0)
        }
        val days = (0..7).map { offset ->
            val d = LocalDate.of(2026, 12, 24).plusDays(offset.toLong()).toString()
            sampleDay(d)
        }
        SpecialReminderScheduler.scheduleWithData(
            context = context,
            settings = SpecialReminderSettings(
                fridayReminderEnabled = true,
                thursdayKehfEnabled = true,
                fridayMinutesBefore = 45
            ),
            allDays = days,
            nowMillis = cal.timeInMillis
        )

        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        assertTrue(scheduled.isNotEmpty())
        assertTrue(scheduled.all { it.alarmClockInfo != null })
    }

    // --- A4: PrayerForegroundService refresh evaluation ---

    @Test
    fun a4_evaluateSystemTickRefreshCoversAllConditions() {
        val now = 1_000_000_000L
        val future = now + 60_000L
        val freshUpdated = now - 5 * 60_000L

        val idle = PrayerForegroundService.evaluateSystemTickRefresh(
            nowMillis = now,
            currentDateStr = "2026-12-26",
            notifTargetEpochMillis = future,
            notifDateStr = "2026-12-26",
            widgetTargetEpochMillis = future,
            widgetLastUpdatedAtMillis = freshUpdated
        )
        assertFalse(idle.refreshNotification)
        assertFalse(idle.refreshWidgets)

        val notifExpired = PrayerForegroundService.evaluateSystemTickRefresh(
            nowMillis = now,
            currentDateStr = "2026-12-26",
            notifTargetEpochMillis = now - 1L,
            notifDateStr = "2026-12-26",
            widgetTargetEpochMillis = future,
            widgetLastUpdatedAtMillis = freshUpdated
        )
        assertTrue(notifExpired.refreshNotification)
        assertFalse(notifExpired.refreshWidgets)

        val dayChanged = PrayerForegroundService.evaluateSystemTickRefresh(
            nowMillis = now,
            currentDateStr = "2026-12-27",
            notifTargetEpochMillis = future,
            notifDateStr = "2026-12-26",
            widgetTargetEpochMillis = future,
            widgetLastUpdatedAtMillis = freshUpdated
        )
        assertTrue(dayChanged.refreshNotification)
        assertFalse(dayChanged.refreshWidgets)

        val widgetExpired = PrayerForegroundService.evaluateSystemTickRefresh(
            nowMillis = now,
            currentDateStr = "2026-12-26",
            notifTargetEpochMillis = future,
            notifDateStr = "2026-12-26",
            widgetTargetEpochMillis = now,
            widgetLastUpdatedAtMillis = freshUpdated
        )
        assertFalse(widgetExpired.refreshNotification)
        assertTrue(widgetExpired.refreshWidgets)

        val widgetStale = PrayerForegroundService.evaluateSystemTickRefresh(
            nowMillis = now,
            currentDateStr = "2026-12-26",
            notifTargetEpochMillis = future,
            notifDateStr = "2026-12-26",
            widgetTargetEpochMillis = future,
            widgetLastUpdatedAtMillis = now - PrayerForegroundService.WIDGET_STALE_THRESHOLD_MILLIS
        )
        assertFalse(widgetStale.refreshNotification)
        assertTrue(widgetStale.refreshWidgets)

        val forced = PrayerForegroundService.evaluateSystemTickRefresh(
            nowMillis = now,
            currentDateStr = "2026-12-26",
            notifTargetEpochMillis = future,
            notifDateStr = "2026-12-26",
            widgetTargetEpochMillis = future,
            widgetLastUpdatedAtMillis = freshUpdated,
            forceRefresh = true
        )
        assertTrue(forced.refreshNotification)
        assertTrue(forced.refreshWidgets)
    }

    // --- A5: Late alarm guards ---

    @Test
    fun a5_lateAlarmChecksRespectThresholds() {
        val now = 10_000_000L

        assertFalse(PrayerTimeSilenceReceiver.isAlarmTooLate(0L, now))
        assertFalse(PrayerTimeSilenceReceiver.isAlarmTooLate(now - 10 * 60_000L, now))
        assertTrue(PrayerTimeSilenceReceiver.isAlarmTooLate(now - 10 * 60_000L - 1L, now))

        assertFalse(SpecialReminderReceiver.isAlarmTooLate(0L, now))
        assertFalse(SpecialReminderReceiver.isAlarmTooLate(now - 30 * 60_000L, now))
        assertTrue(SpecialReminderReceiver.isAlarmTooLate(now - 30 * 60_000L - 1L, now))
    }

    // --- B1: reconcileSilenceState ---

    @Test
    fun b1_reconcileSilenceState_expiredTimeSessionRestoresSound() = runBlocking {
        val now = System.currentTimeMillis()
        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("key_active_silence", true)
            .putBoolean("key_muted_by_time_silence", true)
            .putLong("key_active_end_millis", now - 60_000L)
            .putString("key_active_prayer_name", "Öğle")
            .putInt("key_prev_ringer_mode", AudioManager.RINGER_MODE_NORMAL)
            .commit()

        MosqueGeofenceManager.reconcileSilenceState(context, nowMillis = now)

        assertFalse(PrayerTimeSilenceManager.isSessionActiveRaw(context))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audioManager.ringerMode)
    }

    @Test
    fun b1_reconcileSilenceState_activeTimeSessionReschedulesEndAlarm() = runBlocking {
        val now = System.currentTimeMillis()
        val futureEnd = now + 20 * 60_000L
        context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("key_active_silence", true)
            .putBoolean("key_muted_by_time_silence", true)
            .putLong("key_active_end_millis", futureEnd)
            .putString("key_active_prayer_name", "Akşam")
            .commit()

        MosqueGeofenceManager.reconcileSilenceState(context, nowMillis = now)

        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        assertTrue(scheduled.any { it.alarmClockInfo != null && it.triggerAtMs == futureEnd })
    }

    @Test
    fun b1_reconcileSilenceState_mosqueMuteExpiredAndMissingTimeoutFallback() = runBlocking {
        val now = System.currentTimeMillis()
        val mosquePrefs = MosqueGeofenceManager.getPrefs(context)

        // Expired safety timeout restores sound and clears timeout
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        mosquePrefs.edit()
            .putBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, true)
            .putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, false)
            .putInt(MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
            .putLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, now - 10_000L)
            .putString(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_PRAYER_NAME, "Yatsı")
            .commit()

        MosqueGeofenceManager.reconcileSilenceState(context, nowMillis = now)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audioManager.ringerMode)
        assertFalse(mosquePrefs.contains(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS))

        // Missing safety timeout falls back to lastMute + 90m and reschedules
        val lastMute = now - 10 * 60_000L
        val expectedFallback = lastMute + MosqueGeofenceManager.DEFAULT_SAFETY_TIMEOUT_MILLIS
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        mosquePrefs.edit()
            .putBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, true)
            .putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, false)
            .putLong(MosqueGeofenceManager.KEY_LAST_MUTE_TIME_MILLIS, lastMute)
            .remove(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS)
            .commit()

        MosqueGeofenceManager.reconcileSilenceState(context, nowMillis = now)
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)
        assertEquals(expectedFallback, mosquePrefs.getLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, 0L))
    }

    // --- B2: silenceDevice safety timeout scheduling ---

    @Test
    fun b2_silenceDeviceSchedulesSafetyTimeoutOnlyWhenAppropriate() {
        val prefs = MosqueGeofenceManager.getPrefs(context)

        // Normal mute schedules 90m safety timeout
        val before = System.currentTimeMillis()
        assertTrue(MosqueGeofenceManager.silenceDevice(context, vibrateOnly = true, mosqueName = "Test Camii", mosqueId = 1L))
        val savedTimeout = prefs.getLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, 0L)
        assertTrue(savedTimeout >= before + MosqueGeofenceManager.DEFAULT_SAFETY_TIMEOUT_MILLIS - 1_000L)

        // Force silence skips safety timeout when missing
        prefs.edit().clear().commit()
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertTrue(MosqueGeofenceManager.silenceDevice(context, vibrateOnly = true, mosqueName = "Test", mosqueId = 2L, forceSilence = true))
        assertFalse(prefs.contains(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS))

        // Temp location lock skips safety timeout
        prefs.edit().clear().putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, true).commit()
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertTrue(MosqueGeofenceManager.silenceDevice(context, vibrateOnly = true, mosqueName = "Kilit", mosqueId = 3L))
        assertFalse(prefs.contains(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS))
    }

    // --- B3 & B4: Handover during temp lock & unmute userInitiated ---

    @Test
    fun b3_endSilenceSessionWhileTempLockedTransfersPrevModeAndKeepsSilent() {
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        MosqueGeofenceManager.getPrefs(context).edit()
            .putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, true)
            .putBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false)
            .commit()
        context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("key_active_silence", true)
            .putBoolean("key_muted_by_time_silence", true)
            .putInt("key_prev_ringer_mode", AudioManager.RINGER_MODE_VIBRATE)
            .putLong("key_active_end_millis", System.currentTimeMillis() + 60_000L)
            .commit()

        assertTrue(PrayerTimeSilenceManager.endSilenceSession(context, "test"))

        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)
        val mosquePrefs = MosqueGeofenceManager.getPrefs(context)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, mosquePrefs.getInt(MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, -1))
        assertTrue(mosquePrefs.getBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false))
        assertTrue(mosquePrefs.getBoolean(SilenceController.KEY_HAS_SAVED_PREVIOUS_MODE, false))
    }

    @Test
    fun b4_unmuteRespectsUserInitiatedFlag() = runBlocking {
        val now = System.currentTimeMillis()
        // Case 1: userInitiated = false preserves active time session and does not record manual unmute
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        MosqueGeofenceManager.getPrefs(context).edit()
            .putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, true)
            .putLong(MosqueGeofenceManager.KEY_LAST_MUTED_MOSQUE_ID, 7L)
            .putInt(MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
            .commit()
        context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("key_active_silence", true)
            .putBoolean("key_muted_by_time_silence", true)
            .putInt("key_prev_ringer_mode", AudioManager.RINGER_MODE_VIBRATE)
            .putLong("key_active_end_millis", now + 10 * 60_000L)
            .commit()

        SilenceController.unmute(context, showStatusNotification = false, userInitiated = false)
        assertTrue(PrayerTimeSilenceManager.isSessionActiveRaw(context))
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)
        assertEquals(0L, MosqueGeofenceManager.getPrefs(context).getLong(MosqueGeofenceManager.KEY_MANUAL_UNMUTE_TIME_MILLIS, 0L))

        // Case 2: userInitiated = true ends time session, transfers VIBRATE via B3, restores VIBRATE, records manual unmute
        MosqueGeofenceManager.getPrefs(context).edit()
            .putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, true)
            .putLong(MosqueGeofenceManager.KEY_LAST_MUTED_MOSQUE_ID, 7L)
            .commit()

        SilenceController.unmute(context, showStatusNotification = false, userInitiated = true)
        assertFalse(PrayerTimeSilenceManager.isSessionActiveRaw(context))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
        assertTrue(MosqueGeofenceManager.getPrefs(context).getLong(MosqueGeofenceManager.KEY_MANUAL_UNMUTE_TIME_MILLIS, 0L) > 0L)
    }

    @Test
    fun b4_unmuteWithoutTempLockDoesNotClobberRestoredVibrateMode() = runBlocking {
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("key_active_silence", true)
            .putBoolean("key_muted_by_time_silence", true)
            .putInt("key_prev_ringer_mode", AudioManager.RINGER_MODE_VIBRATE)
            .putLong("key_active_end_millis", System.currentTimeMillis() + 10 * 60_000L)
            .commit()

        SilenceController.unmute(context, showStatusNotification = false, userInitiated = true)

        assertFalse(PrayerTimeSilenceManager.isSessionActiveRaw(context))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
    }

    // --- B5: Location freshness and accuracy check ---

    @Test
    fun b5_isLastLocationFreshAndAccurateChecksAgeAndAccuracy() {
        val now = 1_700_000_000_000L
        assertFalse(SilenceController.isLastLocationFreshAndAccurate(null, now))
        assertTrue(SilenceController.isLastLocationFreshAndAccurate(makeLocation(41.0, 29.0, 60f, now - 60_000L), now))
        assertFalse(SilenceController.isLastLocationFreshAndAccurate(makeLocation(41.0, 29.0, 25f, now - 120_000L), now))
        assertFalse(SilenceController.isLastLocationFreshAndAccurate(makeLocation(41.0, 29.0, 61f, now - 10_000L), now))
        assertFalse(SilenceController.isLastLocationFreshAndAccurate(makeLocation(41.0, 29.0, null, now - 10_000L), now))
    }

    // --- C1: Geofence 90 cap selection, status text, and resync distance ---

    @Test
    fun c1_selectMosquesForGeofencingAndStatusFormatting() {
        val mosques = (1..143).map { i ->
            MosqueEntity(
                id = i.toLong(),
                name = "Cami $i",
                latitude = 41.0 + i * 0.001,
                longitude = 29.0
            )
        }

        val closest = MosqueGeofenceManager.selectMosquesForGeofencing(mosques, 41.0, 29.0)
        assertEquals(90, closest.size)
        assertEquals(1L, closest.first().id)
        assertEquals(90L, closest.last().id)

        val fallback = MosqueGeofenceManager.selectMosquesForGeofencing(mosques, null, null)
        assertEquals(90, fallback.size)
        assertEquals(143L, fallback.first().id)
        assertEquals(54L, fallback.last().id)

        assertEquals(
            "90 / 143 cami çiti aktif (en yakınlar)",
            MosqueGeofenceManager.formatActiveGeofencesStatus(90, 143)
        )
        assertEquals(
            "12 cami çiti aktif",
            MosqueGeofenceManager.formatActiveGeofencesStatus(12, 12)
        )

        assertFalse(MosqueGeofenceManager.hasMovedBeyondResyncThreshold(41.0, 29.0, 41.01, 29.0))
        assertTrue(MosqueGeofenceManager.hasMovedBeyondResyncThreshold(41.0, 29.0, 41.05, 29.0))
    }

    // --- C3: Duplicate mosque detection with Turkish locale ---

    @Test
    fun c3_isDuplicateMosqueChecksDistanceAndTurkishCaseInsensitiveName() {
        // < 50m different name -> duplicate
        assertTrue(
            MosqueRepository.isDuplicateMosque("Merkez Camii", 41.0000, 29.0000, "Yeni Cami", 41.0002, 29.0000)
        )
        // Same name (Turkish İ/i) at ~200m -> duplicate
        assertTrue(
            MosqueRepository.isDuplicateMosque("İSTANBUL CAMİİ", 41.0000, 29.0000, "istanbul camii", 41.0018, 29.0000)
        )
        // Same name at ~500m -> not duplicate
        assertFalse(
            MosqueRepository.isDuplicateMosque("Merkez Camii", 41.0000, 29.0000, "Merkez Camii", 41.0050, 29.0000)
        )
        // Different name at ~200m -> not duplicate
        assertFalse(
            MosqueRepository.isDuplicateMosque("Fatih Camii", 41.0000, 29.0000, "Selimiye Camii", 41.0018, 29.0000)
        )
    }

    // --- C5: Deleted auto-imported mosques persistence, cap, and removal ---

    @Test
    fun c5_deletedMosqueCoordsPersistCapAt300AndRemoveOnReAdd() {
        for (i in 1..305) {
            MosqueRepository.recordDeletedMosqueCoord(context, 40.0 + i * 0.01, 29.0)
        }
        val stored = MosqueRepository.getDeletedMosqueCoords(context)
        assertEquals(MosqueRepository.MAX_DELETED_MOSQUE_COORDS, stored.size)
        // Oldest 5 dropped, newest kept
        assertFalse(MosqueRepository.isCoordInDeletedList(stored, 40.01, 29.0))
        assertTrue(MosqueRepository.isCoordInDeletedList(stored, 40.0 + 305 * 0.01, 29.0))

        MosqueRepository.removeDeletedMosqueCoordNear(context, 40.0 + 305 * 0.01, 29.0)
        val afterRemove = MosqueRepository.getDeletedMosqueCoords(context)
        assertFalse(MosqueRepository.isCoordInDeletedList(afterRemove, 40.0 + 305 * 0.01, 29.0))
    }

    // --- D1/D2: Concurrent mutateSettings preserves both updates ---

    @Test
    fun d1_concurrentMutateSettingsPreservesAllFields() = runBlocking {
        db.alarmSettingsDao().insertOrUpdate(AlarmSettingsEntity(id = 1))

        val jobs = listOf(
            async {
                PrayerRepository.mutateSettings(db) { it.copy(mosqueModeEnabled = false) }
            },
            async {
                PrayerRepository.mutateSettings(db) { it.copy(mosqueModeRadiusMeters = 120f) }
            },
            async {
                PrayerRepository.mutateSettings(db) { it.copy(fajrOffsetMinutes = 25) }
            },
            async {
                PrayerRepository.mutateSettings(db) { it.copy(mosqueModeVibrateOnly = false) }
            }
        )
        jobs.awaitAll()

        val finalSettings = db.alarmSettingsDao().getSettings()
        assertNotNull(finalSettings)
        assertFalse(finalSettings!!.mosqueModeEnabled)
        assertEquals(120f, finalSettings.mosqueModeRadiusMeters)
        assertEquals(25, finalSettings.fajrOffsetMinutes)
        assertFalse(finalSettings.mosqueModeVibrateOnly)
    }

    // --- E1: currentDateFlow poll cap and no duplicates ---

    @Test
    fun e1_currentDateFlowCapsDelayAt30SecondsAndDeduplicatesSameDay() = runBlocking {
        val berlin = ZoneId.of("Europe/Berlin")
        val times = ArrayDeque(
            listOf(
                LocalDateTime.of(2026, 6, 15, 10, 0, 0),
                LocalDateTime.of(2026, 6, 15, 10, 0, 30),
                LocalDateTime.of(2026, 6, 16, 0, 0, 1)
            )
        )
        val delays = mutableListOf<Long>()
        val emitted = PrayerRepository.currentDateFlow(
            nowProvider = { times.removeFirst() },
            delayFn = { delays.add(it) },
            maxEmissions = 2,
            zoneId = berlin
        ).toList()

        assertEquals(listOf("2026-06-15", "2026-06-16"), emitted)
        assertEquals(listOf(30_000L, 30_000L), delays)
    }

    // --- E2: PrayerDao.replaceAll atomically replaces rows ---

    @Test
    fun e2_prayerDaoReplaceAllReplacesExistingDaysAtomically() = runBlocking {
        val dao = db.prayerDao()
        dao.insertDays(
            listOf(
                sampleDay("2026-12-20"),
                sampleDay("2026-12-21")
            )
        )
        assertNotNull(dao.getDay("2026-12-20"))

        val replacement = listOf(
            sampleDay("2026-12-26").copy(city = "Ankara", district = "Çankaya"),
            sampleDay("2026-12-27").copy(city = "Ankara", district = "Çankaya")
        )
        dao.replaceAll(replacement)

        assertNull(dao.getDay("2026-12-20"))
        assertNull(dao.getDay("2026-12-21"))
        assertEquals("Ankara", dao.getDay("2026-12-26")?.city)
        assertEquals("Çankaya", dao.getDay("2026-12-27")?.district)
    }
}
