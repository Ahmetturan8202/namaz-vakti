package com.example

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlarmActivity
import com.example.alarm.AlarmFullScreenHelper
import com.example.data.local.AppDatabase
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.entity.DhikrEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.PrayerTrackingEntity
import com.example.data.repository.PrayerRepository
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.SilenceController
import com.example.notification.NotificationHelper
import com.example.service.AlarmService
import com.example.viewmodel.PrayerPeriod
import com.example.viewmodel.PrayerViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Audit2BugFixesTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // Item 1: Overlay helper does not throw and builds OEM guidance referencing overlay permission
    @Test
    fun item1_oemGuidanceReferencesOverlayPermission() {
        val guidance = AlarmFullScreenHelper.buildOemGuidance(context, "Xiaomi")
        assertTrue(guidance.steps.any { it.contains("Diğer uygulamaların üzerinde gösterme", ignoreCase = true) })
    }

    // Item 3: AlarmActivity should only dismiss on destroy when finishing and NOT changing configs
    @Test
    fun item3_alarmActivityDismissGuardRespectsConfigChange() {
        assertFalse(AlarmActivity.shouldDismissOnDestroy(isFinishing = true, isChangingConfigurations = true))
        assertFalse(AlarmActivity.shouldDismissOnDestroy(isFinishing = false, isChangingConfigurations = false))
        assertFalse(AlarmActivity.shouldDismissOnDestroy(isFinishing = false, isChangingConfigurations = true))
        assertTrue(AlarmActivity.shouldDismissOnDestroy(isFinishing = true, isChangingConfigurations = false))
    }

    // Item 4: AlarmService exposes 10-minute safety cap and stop broadcast action
    @Test
    fun item4_alarmServiceConstantsAndInitialState() {
        assertEquals(10 * 60 * 1000L, AlarmService.MAX_AGGRESSIVE_ALARM_DURATION_MS)
        assertEquals("com.example.ACTION_ALARM_STOPPED", AlarmService.ACTION_ALARM_STOPPED)
        assertFalse(AlarmService.isAlarmActive.value)
    }

    // Item 5: SilenceController must not overwrite previous ringer mode when already muted
    @Test
    fun item5_shouldSavePreviousRingerModeGuardsDoubleMute() {
        assertTrue(
            SilenceController.shouldSavePreviousRingerMode(
                alreadyLocked = false,
                hasSavedPrev = false,
                alreadyMutedByMosque = false,
                alreadyMutedByPrayerTime = false
            )
        )
        assertFalse(
            SilenceController.shouldSavePreviousRingerMode(
                alreadyLocked = true,
                hasSavedPrev = true,
                alreadyMutedByMosque = false,
                alreadyMutedByPrayerTime = false
            )
        )
        assertFalse(
            SilenceController.shouldSavePreviousRingerMode(
                alreadyLocked = false,
                hasSavedPrev = false,
                alreadyMutedByMosque = true,
                alreadyMutedByPrayerTime = false
            )
        )
        assertFalse(
            SilenceController.shouldSavePreviousRingerMode(
                alreadyLocked = false,
                hasSavedPrev = false,
                alreadyMutedByMosque = false,
                alreadyMutedByPrayerTime = true
            )
        )
    }

    @Test
    fun item5_silenceControllerPreservesNormalRingerModeWhenMosqueModeActive() = runBlocking {
        val prefs = MosqueGeofenceManager.getPrefs(context)
        prefs.edit()
            .putInt(MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
            .putBoolean(SilenceController.KEY_HAS_SAVED_PREVIOUS_MODE, true)
            .putBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, true)
            .putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, false)
            .commit()

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT

        SilenceController.silence(context, vibrateOnly = true, showStatusNotification = false)

        assertEquals(
            AudioManager.RINGER_MODE_NORMAL,
            prefs.getInt(MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, -1)
        )
    }

    // Item 7: DhikrDao atomic increment preserves every rapid tap and wraps cleanly at target
    @Test
    fun item7_dhikrAtomicIncrementPreservesAllRapidTapsAndWraps() = runBlocking {
        val dao = db.dhikrDao()
        dao.insertOrUpdate(
            DhikrEntity(id = 1, title = "Sübhanallah", arabicText = "سُبْحَانَ اللَّهِ", count = 0, target = 33, totalCount = 0L)
        )

        val jobs = (1..35).map {
            async { dao.incrementAndGet(id = 1) }
        }
        jobs.awaitAll()

        val result = dao.getDhikr(1)
        assertNotNull(result)
        assertEquals(35L, result!!.totalCount)
        assertEquals(2, result.count) // 33 -> 1 (34) -> 2 (35)
    }

    // Item 8: PrayerRepository.currentDateFlow rolls over to next day after midnight
    @Test
    fun item8_currentDateFlowRollsOverAtMidnight() = runBlocking {
        val times = ArrayDeque(
            listOf(
                LocalDateTime.of(2026, 12, 20, 23, 59, 50),
                LocalDateTime.of(2026, 12, 21, 0, 0, 1)
            )
        )
        val recordedDelays = mutableListOf<Long>()
        val emissions = PrayerRepository.currentDateFlow(
            nowProvider = { times.removeFirst() },
            delayFn = { recordedDelays.add(it) },
            maxEmissions = 2
        ).toList()

        assertEquals(listOf("2026-12-20", "2026-12-21"), emissions)
        assertEquals(1, recordedDelays.size)
        assertTrue(recordedDelays.first() in 10_000L..11_000L)
    }

    // Item 9: After-Isha countdown uses tomorrow's Fajr and overnight span for progress
    @Test
    fun item9_afterIshaCountdownUsesTomorrowFajrAndProducesPositiveProgress() {
        val today = PrayerDayEntity(
            date = "2026-12-20",
            fajr = "06:30",
            sunrise = "08:00",
            dhuhr = "13:00",
            asr = "15:30",
            maghrib = "17:40",
            isha = "19:00",
            city = "İstanbul",
            district = "Fatih"
        )
        val tomorrow = today.copy(date = "2026-12-21", fajr = "06:32")

        // 23:00 -> 1 hour left until midnight + 6h32m = 7h32m (27120s)
        // Span: 19:00 -> 06:32 = 11h32m (41520s)
        // Elapsed: 4h (14400s) -> progress ~= 14400 / 41520 ~= 0.3468f
        val result = PrayerViewModel.computeCountdownState(
            today = today,
            tomorrow = tomorrow,
            currentSeconds = 23 * 3600
        )

        assertEquals(PrayerPeriod.ISHA, result.period)
        assertEquals("İmsak (Yarın)", result.nextPrayerName)
        assertEquals("06:32", result.nextPrayerTime)
        assertEquals(27120L, result.remainingSeconds)
        assertTrue(result.progress > 0.3f && result.progress < 0.4f)
    }

    // Item 10: Standard notification channel ID is versioned/hashed by sound URI
    @Test
    fun item10_standardNotificationChannelIdChangesWithSoundUri() {
        val idA = NotificationHelper.getStandardChannelIdForSound("content://media/audio/1")
        val idB = NotificationHelper.getStandardChannelIdForSound("content://media/audio/2")
        assertNotEquals(idA, idB)
        assertNotEquals(NotificationHelper.CHANNEL_ID_PRAYER_REMINDER, idA)

        val uri42 = Uri.parse("content://media/audio/42")
        val createdId = NotificationHelper.recreateStandardNotificationChannel(context, uri42)
        assertEquals(NotificationHelper.getStandardChannelIdForSound("content://media/audio/42"), createdId)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val createdChannel = nm.getNotificationChannel(createdId)
        assertNotNull(createdChannel)
        assertEquals(uri42, createdChannel.sound)
        assertEquals(android.app.NotificationManager.IMPORTANCE_HIGH, createdChannel.importance)
    }

    // Item 12: PrayerTrackingDao atomic toggles preserve both prayers when tapped rapidly
    @Test
    fun item12_prayerTrackingAtomicTogglesDoNotOverwriteEachOther() = runBlocking {
        val dao = db.prayerTrackingDao()
        val dateIso = "2026-12-20"

        listOf(
            async { dao.togglePrayer(dateIso, PrayerTrackingEntity.KEY_FAJR) },
            async { dao.togglePrayer(dateIso, PrayerTrackingEntity.KEY_DHUHR) }
        ).awaitAll()

        val row = dao.getDayDirect(dateIso)
        assertNotNull(row)
        assertTrue(row!!.fajrDone)
        assertTrue(row.dhuhrDone)
        assertFalse(row.asrDone)
        assertFalse(row.maghribDone)
        assertFalse(row.ishaDone)
    }

    // Item 14: QuranPdfPageMapper maps Medina pages 0..580 and returns null for Amme 581..604
    @Test
    fun item14_mushafPageToTextApiPageMapping() {
        assertEquals(1, QuranPdfPageMapper.mushafPageToTextApiPage(0))
        assertEquals(581, QuranPdfPageMapper.mushafPageToTextApiPage(580))
        assertNull(QuranPdfPageMapper.mushafPageToTextApiPage(581))
        assertNull(QuranPdfPageMapper.mushafPageToTextApiPage(604))
    }

    // Item 15: Turkish locale casing keeps dotted İ and dotless I correct
    @Test
    fun item15_turkishLocaleCasing() {
        val trLocale = Locale.forLanguageTag("tr")
        assertEquals("İKİNDİ", "İkindi".uppercase(trLocale))
        assertEquals("İMSAK", "İmsak".uppercase(trLocale))
        assertEquals("YATSI", "Yatsı".uppercase(trLocale))
        assertEquals("cami", "CAMİ".lowercase(trLocale))
    }
}
