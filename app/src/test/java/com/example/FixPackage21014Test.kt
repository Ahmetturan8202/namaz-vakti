package com.example

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.DayTimelineReminderScheduler
import com.example.alarm.WakeTaskConfig
import com.example.alarm.WakeTaskDifficulty
import com.example.alarm.WakeTaskLogic
import com.example.alarm.WakeTaskPanel
import com.example.alarm.WakeTaskPreferences
import com.example.alarm.WakeTaskType
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupParseResult
import com.example.data.backup.RestoreMode
import com.example.data.local.AppDatabase
import com.example.data.local.DayTimelineLogic
import com.example.data.local.DayTimelinePreferences
import com.example.data.local.DayTimelineReminderConfig
import com.example.data.local.HatimRepository
import com.example.data.local.HomeCardId
import com.example.data.local.HomeCardPreferences
import com.example.data.local.KazaAddedGuardPreferences
import com.example.data.local.KazaPrayerLogic
import com.example.data.local.MosqueBackgroundPreferences
import com.example.data.local.SpecialReminderPreferences
import com.example.data.local.SpecialReminderSettings
import com.example.data.local.TeheccudReminderMode
import com.example.data.local.TimelinePeriodType
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.ExtraCityTimesEntity
import com.example.data.local.entity.KazaPrayerEntity
import com.example.data.local.entity.MosqueEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.PrayerTrackingEntity
import com.example.data.local.entity.QuranBookmarkEntity
import com.example.data.local.entity.QuranLastReadEntity
import com.example.data.repository.ExtraCityRepository
import com.example.receiver.AlarmSnoozeReceiver
import com.example.receiver.DayTimelineReminderReceiver
import com.example.service.AlarmService
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.viewmodel.QuranReaderMode
import com.example.viewmodel.QuranViewModel
import com.example.viewmodel.ZikirmatikViewModel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FixPackage21014Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleDay(
        date: String,
        fajr: String = "03:30",
        sunrise: String = "05:30",
        dhuhr: String = "13:00",
        asr: String = "17:00",
        maghrib: String = "20:30",
        isha: String = "22:30",
        diyanetId: String = "9541",
        city: String = "İstanbul",
        district: String = "Fatih"
    ) = PrayerDayEntity(
        date = date,
        fajr = fajr,
        sunrise = sunrise,
        dhuhr = dhuhr,
        asr = asr,
        maghrib = maghrib,
        isha = isha,
        city = city,
        district = district,
        diyanetId = diyanetId
    )

    @After
    fun cleanupAfterEach() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val undoDir = File(context.filesDir, BackupManager.UNDO_DIR_NAME)
        if (undoDir.exists()) undoDir.deleteRecursively()
        WakeTaskPreferences.clearPendingSnooze(context)
        AlarmService.cancelSnoozeNotification(context)
    }

    // --- A1 & A2: Zaman Çizelgesi Gece Yarısı Sonrası & Hesaplama ---

    @Test
    fun timeline_afterMidnightEvaluatesYesterdayNightAndChecksYesterdayTracking() = runBlocking {
        val zone = ZoneId.of("Europe/Istanbul")
        val yesterday = sampleDay("2026-06-15")
        val today = sampleDay("2026-06-16")
        val tomorrow = sampleDay("2026-06-17")
        val nowAt0100 = DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 16), LocalTime.of(1, 0), zone)

        val config = DayTimelineReminderConfig(
            teheccudEnabled = true,
            teheccudMode = TeheccudReminderMode.LAST_THIRD_START,
            kuslukEnabled = true,
            prayerExitEnabled = true,
            prayerExitMinutes = 30
        )

        // Dünün yatsısı kılınmamışsa 01:00'da dün geceye ait teheccüd (01:10) ve yatsı çıkış (03:00) kurulmalı
        val withYesterdayIshaPending = DayTimelineLogic.buildReminderCandidatesForDays(
            yesterday = yesterday,
            yesterdayTracking = PrayerTrackingEntity("2026-06-15", ishaDone = false),
            today = today,
            tomorrow = tomorrow,
            todayTracking = PrayerTrackingEntity("2026-06-16", ishaDone = true),
            config = config,
            nowMillis = nowAt0100,
            zoneId = zone
        )
        val teheccudCand = withYesterdayIshaPending.firstOrNull { it.requestCode == DayTimelineLogic.REQ_TEHECCUD }
        assertNotNull(teheccudCand)
        assertEquals(
            DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 16), LocalTime.of(1, 10), zone),
            teheccudCand!!.triggerAtMillis
        )
        val ishaExitCand = withYesterdayIshaPending.firstOrNull { it.requestCode == DayTimelineLogic.REQ_EXIT_ISHA }
        assertNotNull(ishaExitCand)
        assertEquals("2026-06-15", ishaExitCand!!.targetDateIso)
        assertEquals("isha", ishaExitCand.trackingKey)
        assertEquals(
            DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 16), LocalTime.of(3, 0), zone),
            ishaExitCand.triggerAtMillis
        )

        // Dünün yatsısı kılınmışsa bugünün yatsısına değil (03:00'da yok), bir sonraki yatsı çıkışına (17 Haziran 03:00) kurar
        val withYesterdayIshaDone = DayTimelineLogic.buildReminderCandidatesForDays(
            yesterday = yesterday,
            yesterdayTracking = PrayerTrackingEntity("2026-06-15", ishaDone = true),
            today = today,
            tomorrow = tomorrow,
            todayTracking = PrayerTrackingEntity("2026-06-16", ishaDone = false),
            config = config,
            nowMillis = nowAt0100,
            zoneId = zone
        )
        val nextIshaExit = withYesterdayIshaDone.firstOrNull { it.requestCode == DayTimelineLogic.REQ_EXIT_ISHA }
        assertNotNull(nextIshaExit)
        assertEquals("2026-06-16", nextIshaExit!!.targetDateIso)
        assertEquals(
            DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 17), LocalTime.of(3, 0), zone),
            nextIshaExit.triggerAtMillis
        )
    }

    @Test
    fun timelineClock_betweenMidnightAndImsakUsesYesterdaysNightAndKeeps45MinIstiva() {
        val zone = ZoneId.of("Europe/Istanbul")
        val yesterday = sampleDay("2026-06-15", fajr = "03:30", maghrib = "20:30")
        val today = sampleDay("2026-06-16", fajr = "03:30", dhuhr = "13:00", maghrib = "20:30")
        val tomorrow = sampleDay("2026-06-17", fajr = "03:30")

        val at0130 = DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 16), LocalTime.of(1, 30), zone)
        val nightSnap = DayTimelineLogic.computeTimelineForClock(yesterday, today, tomorrow, at0130, zone)!!
        assertEquals("2026-06-15", nightSnap.dateIso)
        assertTrue(nightSnap.activePeriods.any { it.type == TimelinePeriodType.TEHECCUD })

        val at1230 = DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 16), LocalTime.of(12, 30), zone)
        val noonSnap = DayTimelineLogic.computeTimelineForClock(yesterday, today, tomorrow, at1230, zone)!!
        assertEquals("2026-06-16", noonSnap.dateIso)
        val istiva = noonSnap.intervals.first { it.type == TimelinePeriodType.KERAHAT_ISTIVA }
        assertEquals("12:15", istiva.startText)
        assertEquals("13:00", istiva.endText)
    }

    // --- A3: DayTimelineReminderReceiver Gecikme, Güncel Takip, Dinamik Dakika ---

    @Test
    fun timelineReceiver_suppressesDelayedOrCompletedAndCalculatesDynamicMinutes() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.prayerTrackingDao().upsertDay(PrayerTrackingEntity("2026-06-15", ishaDone = false, asrDone = true))
        DayTimelinePreferences.save(context, DayTimelineReminderConfig(teheccudEnabled = false, kuslukEnabled = false, prayerExitEnabled = false))

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)
        nm.cancelAll()

        val scheduledAt = 1_780_000_000_000L
        val targetExitAt = scheduledAt + 30L * 60_000L

        val baseIntent = Intent(context, DayTimelineReminderReceiver::class.java).apply {
            putExtra(DayTimelineReminderScheduler.EXTRA_TITLE, "Yatsı Vakti Çıkıyor")
            putExtra(DayTimelineReminderScheduler.EXTRA_MESSAGE, "Yatsı namazının çıkmasına 30 dakika kaldı.")
            putExtra(DayTimelineReminderScheduler.EXTRA_NOTIFICATION_ID, 8205)
            putExtra(DayTimelineReminderScheduler.EXTRA_TRIGGER_AT_MS, scheduledAt)
            putExtra(DayTimelineReminderScheduler.EXTRA_TARGET_DATE_ISO, "2026-06-15")
            putExtra(DayTimelineReminderScheduler.EXTRA_TRACKING_KEY, PrayerTrackingEntity.KEY_ISHA)
            putExtra(DayTimelineReminderScheduler.EXTRA_TARGET_EXIT_MS, targetExitAt)
            putExtra(DayTimelineReminderScheduler.EXTRA_LABEL, "Yatsı")
        }

        // 1) 11 dk gecikmişse bildirim gösterilmez
        val delayedRes = DayTimelineReminderReceiver.handleReminderReceive(
            context,
            baseIntent,
            nowMs = scheduledAt + 11L * 60_000L,
            rescheduleAfter = false
        )
        assertFalse(delayedRes)
        assertNull(shadowNm.getNotification(8205))

        // 2) Kılındı işaretliyse bildirim gösterilmez
        val completedIntent = Intent(baseIntent).apply {
            putExtra(DayTimelineReminderScheduler.EXTRA_TRACKING_KEY, PrayerTrackingEntity.KEY_ASR)
            putExtra(DayTimelineReminderScheduler.EXTRA_NOTIFICATION_ID, 8204)
        }
        val completedRes = DayTimelineReminderReceiver.handleReminderReceive(
            context,
            completedIntent,
            nowMs = scheduledAt,
            rescheduleAfter = false
        )
        assertFalse(completedRes)
        assertNull(shadowNm.getNotification(8204))

        // 3) Kılınmamış, gecikme <= 10 dk (8 dk) ve çıkışa 12 dk kalmışsa dinamik "12 dakika kaldı" yazar
        val okNow = scheduledAt + 8L * 60_000L
        val okExit = okNow + 12L * 60_000L
        val okIntent = Intent(baseIntent).apply {
            putExtra(DayTimelineReminderScheduler.EXTRA_TARGET_EXIT_MS, okExit)
        }
        val okRes = DayTimelineReminderReceiver.handleReminderReceive(
            context,
            okIntent,
            nowMs = okNow,
            rescheduleAfter = false
        )
        assertTrue(okRes)
        val notif = shadowNm.getNotification(8205)
        assertNotNull(notif)
        val text = notif!!.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertTrue("Expected dynamic remaining minutes in '$text'", text.contains("12 dakika kaldı"))
    }

    // --- B1 & B2: Erteleme Varsayılanı & Güneş Sınırı ---

    @Test
    fun wakeTask_defaultMaxSnoozesZeroAndCannotPassSunrise() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(WakeTaskPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        assertEquals(0, WakeTaskConfig().maxSnoozes)
        assertEquals(0, WakeTaskPreferences.readConfig(context).maxSnoozes)

        val sunriseMs = 1_780_000_000_000L
        // Güneş - 5 dk tam sınırında: izin verilir
        assertTrue(
            WakeTaskLogic.canSnoozeBeforeSunrise(
                usedSnoozes = 0,
                maxSnoozes = 3,
                snoozeMinutes = 5,
                nowMillis = sunriseMs - 10L * 60_000L,
                sunriseMillis = sunriseMs
            )
        )
        // Güneş - 4 dk'ya taşarsa: engellenir
        assertFalse(
            WakeTaskLogic.canSnoozeBeforeSunrise(
                usedSnoozes = 0,
                maxSnoozes = 3,
                snoozeMinutes = 5,
                nowMillis = sunriseMs - 9L * 60_000L,
                sunriseMillis = sunriseMs
            )
        )
        // Güneş verisi yoksa en fazla 1 kez
        assertTrue(WakeTaskLogic.canSnoozeBeforeSunrise(0, 3, 5, sunriseMs, null))
        assertFalse(WakeTaskLogic.canSnoozeBeforeSunrise(1, 3, 5, sunriseMs, null))
    }

    // --- B3, B4, B5: AlarmService Erteleme Bildirimi, İptal, Arama Sonrası Titreşim, Pasif Red ---

    @Test
    fun alarmService_handlesSnoozeStatusNotificationCancelInactiveGuardAndCallVibration() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAm = shadowOf(alarmManager)

        WakeTaskPreferences.saveConfig(context, WakeTaskConfig(maxSnoozes = 2, snoozeMinutes = 5))
        WakeTaskPreferences.clearPendingSnooze(context)
        nm.cancelAll()

        val service = Robolectric.buildService(AlarmService::class.java).create().get()
        try {
            // B5: Alarm aktif değilken ACTION_SNOOZE_ALARM yoksayılmalı
            service.onStartCommand(Intent(context, AlarmService::class.java).setAction(AlarmService.ACTION_SNOOZE_ALARM), 0, 1)
            assertNull(WakeTaskPreferences.readPendingSnooze(context))

            // B4: Arama esnasında alarm başlatılırsa sessiz/titreşimsiz başlar, arama bitince titreşim tekrar başlar
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.mode = AudioManager.MODE_IN_CALL

            val futureSunrise = System.currentTimeMillis() + 3_600_000L
            val startIntent = Intent(context, AlarmService::class.java).apply {
                action = AlarmService.ACTION_START_AGGRESSIVE_ALARM
                putExtra("prayer_name", "Sabah Namazı")
                putExtra("prayer_time", "04:00")
                putExtra(AlarmService.EXTRA_SUNRISE_MILLIS, futureSunrise)
            }
            service.onStartCommand(startIntent, 0, 2)
            assertTrue(service.isSilencedForCall)
            assertFalse(service.isVibratingForTest)

            audioManager.mode = AudioManager.MODE_NORMAL
            service.pauseForCallIfNeeded(false)
            assertFalse(service.isSilencedForCall)
            assertTrue(service.isVibratingForTest)

            // B3: Aktif alarmda erteleme sessiz bildirim + iptal aksiyonu oluşturur
            service.onStartCommand(
                Intent(context, AlarmService::class.java).apply {
                    action = AlarmService.ACTION_SNOOZE_ALARM
                    putExtra("prayer_name", "Sabah Namazı")
                    putExtra("prayer_time", "04:00")
                    putExtra(AlarmService.EXTRA_SUNRISE_MILLIS, futureSunrise)
                },
                0,
                3
            )
            assertNotNull(WakeTaskPreferences.readPendingSnooze(context))
            val snoozeNotif = shadowNm.getNotification(AlarmService.SNOOZE_NOTIFICATION_ID)
            assertNotNull(snoozeNotif)
            val title = snoozeNotif!!.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            assertTrue(title.contains("ertelendi"))
            assertTrue(snoozeNotif.actions?.any { it.title?.toString() == "Ertelemeyi iptal et" } == true)
            assertTrue(shadowAm.scheduledAlarms.isNotEmpty())

            // AlarmSnoozeReceiver ACTION_CANCEL_SNOOZE ertelemeyi ve bildirimi iptal eder
            AlarmSnoozeReceiver().onReceive(context, Intent(AlarmSnoozeReceiver.ACTION_CANCEL_SNOOZE))
            assertNull(WakeTaskPreferences.readPendingSnooze(context))
            assertNull(shadowNm.getNotification(AlarmService.SNOOZE_NOTIFICATION_ID))
        } finally {
            service.stopAlarm()
            (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode = AudioManager.MODE_NORMAL
        }
    }

    // --- B6: WakeTaskPanel NONE LaunchedEffect & Ekran Döndürmede Durum Korunması ---

    @Test
    fun wakeTaskPanel_noneCompletesOnce() {
        val noneCalls = AtomicInteger(0)
        composeRule.setContent {
            WakeTaskPanel(
                config = WakeTaskConfig(taskType = WakeTaskType.NONE),
                showForceDismiss = false,
                onCompleted = { noneCalls.incrementAndGet() },
                onCancelTask = {},
                onForceDismiss = {}
            )
        }
        composeRule.waitForIdle()
        assertEquals(1, noneCalls.get())
    }

    @Test
    fun wakeTaskPanel_rotationPreservesChallengeState() {
        val mathTester = StateRestorationTester(composeRule)
        mathTester.setContent {
            WakeTaskPanel(
                config = WakeTaskConfig(
                    taskType = WakeTaskType.MATH,
                    difficulty = WakeTaskDifficulty.EASY,
                    mathQuestionCount = 2
                ),
                showForceDismiss = true,
                onCompleted = {},
                onCancelTask = {},
                onForceDismiss = {}
            )
        }
        composeRule.onNodeWithTag("wake_task_math_input").performTextInput("42")
        mathTester.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithTag("wake_task_math_submit").assertIsDisplayed()
        composeRule.onNodeWithTag("wake_task_force_dismiss_button").assertIsDisplayed()
    }

    // --- C1: Katı Şema Doğrulaması, Seçici OVERWRITE ve Geri Alma (Undo) ---

    @Test
    fun backup_validationSelectiveOverwriteAndSafetyUndoLimitTwo() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            // Geçersiz JSON'lar reddedilmeli
            assertTrue(BackupManager.parseAndValidate("""{"formatVersion": 1, "mosques": []}""") is BackupParseResult.Invalid) // app eksik
            assertTrue(BackupManager.parseAndValidate("""{"app": "baska-app", "formatVersion": 1, "mosques": []}""") is BackupParseResult.Invalid)
            assertTrue(BackupManager.parseAndValidate("""{"app": "namaz-vakti", "formatVersion": 1}""") is BackupParseResult.Invalid) // bölüm yok
            assertTrue(
                BackupManager.parseAndValidate(
                    """{"app": "namaz-vakti", "formatVersion": 1, "kaza_prayers": [{"prayerKey": "fajr", "remainingCount": -3}]}"""
                ) is BackupParseResult.Invalid
            )
            assertTrue(
                BackupManager.parseAndValidate(
                    """{"app": "namaz-vakti", "formatVersion": 1, "mosques": [{"name": "A", "latitude": 99.0, "longitude": 29.0}]}"""
                ) is BackupParseResult.Invalid
            )
            assertTrue(
                BackupManager.parseAndValidate(
                    """{"app": "namaz-vakti", "formatVersion": 1, "quran_bookmarks": [{"pageNumber": 700}]}"""
                ) is BackupParseResult.Invalid
            )

            // Seçici OVERWRITE: sadece prayer_tracking içeren yedek mosques tablosunu silmemeli
            db.mosqueDao().insert(MosqueEntity(name = "Mevcut Cami", latitude = 41.0, longitude = 29.0))
            val partialJson = """
                {
                  "app": "namaz-vakti",
                  "formatVersion": 1,
                  "exportedAtMillis": 1780000000000,
                  "prayer_tracking": [{"dateIso": "2026-06-15", "fajrDone": true}]
                }
            """.trimIndent()
            assertTrue(BackupManager.restoreFromJson(context, partialJson, RestoreMode.OVERWRITE, db, false).isSuccess)
            assertEquals(1, db.mosqueDao().getCount())
            assertTrue(db.prayerTrackingDao().getDayDirect("2026-06-15")?.fajrDone == true)

            // Undo limit 2 ve geri alma testi: 3 OVERWRITE sonrası en fazla 2 güvenlik yedeği kalmalı
            val v1Partial = """{"app": "namaz-vakti", "formatVersion": 1, "kaza_prayers": [{"prayerKey": "fajr", "remainingCount": 1}]}"""
            val v2Partial = """{"app": "namaz-vakti", "formatVersion": 1, "kaza_prayers": [{"prayerKey": "fajr", "remainingCount": 2}]}"""
            val v3Partial = """{"app": "namaz-vakti", "formatVersion": 1, "kaza_prayers": [{"prayerKey": "fajr", "remainingCount": 3}]}"""
            BackupManager.restoreFromJson(context, v1Partial, RestoreMode.OVERWRITE, db, false)
            BackupManager.restoreFromJson(context, v2Partial, RestoreMode.OVERWRITE, db, false)
            BackupManager.restoreFromJson(context, v3Partial, RestoreMode.OVERWRITE, db, false)
            assertEquals(2, BackupManager.getUndoBackupCount(context))
            assertEquals(3, db.kazaPrayerDao().getAllDirect().first { it.prayerKey == KazaPrayerEntity.KEY_FAJR }.remainingCount)

            val undoRes = BackupManager.undoLastRestore(context, db, false)
            assertTrue(undoRes.isSuccess)
            assertEquals(2, db.kazaPrayerDao().getAllDirect().first { it.prayerKey == KazaPrayerEntity.KEY_FAJR }.remainingCount)
        } finally {
            db.close()
        }
    }

    // --- C2: Singleton & ViewModel Yenileme ---

    @Test
    fun backup_reloadsSingletonsAndViewModelsOnRestore() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val singletonDb = AppDatabase.getInstance(app)
        singletonDb.quranDao().saveLastRead(QuranLastReadEntity(id = 1, pageNumber = 42, surahName = "Bakara", juzNumber = 3))

        HomeCardPreferences.setCardVisible(app, HomeCardId.DAILY_VERSE, false)
        ThemePreferences.setThemeMode(app, ThemeMode.DARK)
        MosqueBackgroundPreferences.setEnabled(app, false)
        WakeTaskPreferences.saveConfig(app, WakeTaskConfig(taskType = WakeTaskType.MATH, maxSnoozes = 2))
        DayTimelinePreferences.save(app, DayTimelinePreferences.read(app).copy(teheccudEnabled = true))

        val zikirVm = ZikirmatikViewModel(app)
        val quranVm = QuranViewModel(app)
        zikirVm.toggleSound() // true -> false
        quranVm.setReaderMode(QuranReaderMode.TEXT)

        val exported = BackupManager.exportToJson(app, singletonDb)

        // Geri yükleme öncesi yerel değerleri değiştir
        HomeCardPreferences.setCardVisible(app, HomeCardId.DAILY_VERSE, true)
        ThemePreferences.setThemeMode(app, ThemeMode.LIGHT)
        MosqueBackgroundPreferences.setEnabled(app, true)
        WakeTaskPreferences.saveConfig(app, WakeTaskConfig(taskType = WakeTaskType.NONE, maxSnoozes = 0))
        DayTimelinePreferences.save(app, DayTimelinePreferences.read(app).copy(teheccudEnabled = false))
        zikirVm.toggleSound() // false -> true
        quranVm.setReaderMode(QuranReaderMode.MUSHAF)
        singletonDb.quranDao().saveLastRead(QuranLastReadEntity(id = 1, pageNumber = 5, surahName = "Bakara", juzNumber = 1))

        val res = BackupManager.restoreFromJson(app, exported, RestoreMode.OVERWRITE, singletonDb, false)
        assertTrue(res.isSuccess)
        // Ana iş parçacığı / coroutine güncellemesinin tamamlanması için looper'ı boşalt
        kotlinx.coroutines.delay(150L)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        kotlinx.coroutines.delay(100L)
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertFalse(HomeCardPreferences.config.value.isVisible(HomeCardId.DAILY_VERSE))
        assertEquals(ThemeMode.DARK, ThemePreferences.settings.value.themeMode)
        assertFalse(MosqueBackgroundPreferences.settings.value.enabled)
        assertEquals(WakeTaskType.MATH, WakeTaskPreferences.config.value.taskType)
        assertTrue(DayTimelinePreferences.config.value.teheccudEnabled)
        assertFalse(zikirVm.isSoundEnabled.value)
        assertEquals(QuranReaderMode.TEXT, quranVm.readerMode.value)
        assertEquals(42, quranVm.currentPage.value)
    }

    // --- C3: Şehir Değişimi ve Çevrimdışı Geri Alma ---

    @Test
    fun backup_cityChangeRevertsCityWhenOfflineOrKeepsOnSuccess() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.alarmSettingsDao().insertOrUpdate(
                AlarmSettingsEntity(
                    selectedCity = "İstanbul",
                    selectedDistrict = "Fatih",
                    selectedDiyanetId = "9541",
                    vibrateEnabled = true
                )
            )
            val incomingBackup = JSONObject().apply {
                put("app", BackupManager.APP_MARKER)
                put("formatVersion", 1)
                put(
                    "alarm_settings",
                    JSONObject()
                        .put("selectedCity", "Ankara")
                        .put("selectedDistrict", "Çankaya")
                        .put("selectedDiyanetId", "9206")
                        .put("vibrateEnabled", false)
                )
            }.toString()

            // Çevrimdışı simülasyonu (fetcher false döner): şehir İstanbul kalmalı ama vibrateEnabled=false yüklenmeli
            val offlineRes = BackupManager.restoreFromJson(
                context = context,
                rawJson = incomingBackup,
                mode = RestoreMode.OVERWRITE,
                db = db,
                rescheduleAfterRestore = false,
                cityTimesFetcher = { _, _, _ -> false }
            )
            assertTrue(offlineRes.isSuccess)
            val offlineSummary = offlineRes.getOrThrow()
            assertNotNull(offlineSummary.warningMessageTr)
            val settingsAfterOffline = db.alarmSettingsDao().getSettings()!!
            assertEquals("9541", settingsAfterOffline.selectedDiyanetId)
            assertEquals("İstanbul", settingsAfterOffline.selectedCity)
            assertFalse(settingsAfterOffline.vibrateEnabled)

            // Çevrimiçi başarı simülasyonu (fetcher true döner): Ankara korunur ve uyarı yok
            val onlineRes = BackupManager.restoreFromJson(
                context = context,
                rawJson = incomingBackup,
                mode = RestoreMode.OVERWRITE,
                db = db,
                rescheduleAfterRestore = false,
                cityTimesFetcher = { _, _, _ -> true }
            )
            assertTrue(onlineRes.isSuccess)
            assertNull(onlineRes.getOrThrow().warningMessageTr)
            assertEquals("9206", db.alarmSettingsDao().getSettings()!!.selectedDiyanetId)
        } finally {
            db.close()
        }
    }

    // --- C4: Tüm Yeni Preference Depoları & Çalışma Zamanı Koruması ---

    @Test
    fun backup_exportsAllMissingStoresAndProtectsRuntimeKeys() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE).edit()
                .putString("reader_mode", "text").commit()
            context.getSharedPreferences("zikirmatik_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("key_sound_enabled", false).commit()
            context.getSharedPreferences("deleted_auto_mosques_prefs", Context.MODE_PRIVATE).edit()
                .putStringSet("deleted_keys", setOf("cami_1")).commit()
            context.getSharedPreferences("mosque_background_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("mosque_bg_enabled", false)
                .putString("mosque_bg_prefetch_url", "https://runtime-cache").commit()
            context.getSharedPreferences("religious_day_reminder_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("enabled", false).commit()
            context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("key_master_enabled", true)
                .putBoolean("key_active_silence", true)
                .putInt("key_prev_ringer_mode", 2).commit()
            SpecialReminderPreferences.getInstance(context).restoreSettings(
                SpecialReminderSettings(ramadanModeEnabled = true, thursdayKehfEnabled = true),
                overwrite = true
            )

            val exported = BackupManager.exportToJson(context, db)
            assertFalse(exported.contains("mosque_bg_prefetch_url"))
            assertFalse(exported.contains("key_active_silence"))
            assertFalse(exported.contains("key_prev_ringer_mode"))
            assertFalse(exported.contains("pending_snooze_at_ms"))
            assertTrue(exported.contains("zikirmatik_prefs"))
            assertTrue(exported.contains("special_reminder_prefs"))

            // Ayarları boz ve runtime anahtarları ekle
            context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE).edit().clear().commit()
            context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("key_master_enabled", false)
                .putBoolean("key_active_silence", true)
                .putInt("key_prev_ringer_mode", 1).commit()
            context.getSharedPreferences(WakeTaskPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putLong("pending_snooze_at_ms", 999_999L).commit()
            SpecialReminderPreferences.getInstance(context).restoreSettings(
                SpecialReminderSettings(),
                overwrite = true
            )

            val res = BackupManager.restoreFromJson(context, exported, RestoreMode.OVERWRITE, db, false)
            assertTrue(res.isSuccess)

            assertEquals("text", context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE).getString("reader_mode", null))
            assertFalse(context.getSharedPreferences("zikirmatik_prefs", Context.MODE_PRIVATE).getBoolean("key_sound_enabled", true))
            assertEquals(setOf("cami_1"), context.getSharedPreferences("deleted_auto_mosques_prefs", Context.MODE_PRIVATE).getStringSet("deleted_keys", emptySet()))
            assertTrue(context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).getBoolean("key_master_enabled", false))
            // Runtime anahtarlar korunmalı
            assertTrue(context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).getBoolean("key_active_silence", false))
            assertEquals(1, context.getSharedPreferences("prayer_time_silence_prefs", Context.MODE_PRIVATE).getInt("key_prev_ringer_mode", -1))
            assertEquals(999_999L, context.getSharedPreferences(WakeTaskPreferences.PREFS_NAME, Context.MODE_PRIVATE).getLong("pending_snooze_at_ms", 0L))
            val special = SpecialReminderPreferences.getInstance(context).getSettings()
            assertTrue(special.ramadanModeEnabled)
            assertTrue(special.thursdayKehfEnabled)
        } finally {
            db.close()
        }
    }

    // --- C5: Hatim MERGE Atomik Seçim ---

    @Test
    fun backup_hatimMergeChoosesAtomicProgressSideWithoutMixing() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val hatimPrefs = context.getSharedPreferences(HatimRepository.PREFS_NAME, Context.MODE_PRIVATE)
            hatimPrefs.edit().clear()
                .putInt("hatim_completed_count", 1)
                .putInt("hatim_total_read_pages", 50)
                .putString("hatim_today_date", "2026-06-15")
                .putString("hatim_today_pages_csv", "1,2")
                .commit()

            val olderBackup = JSONObject().apply {
                put("app", BackupManager.APP_MARKER)
                put("formatVersion", 1)
                put(
                    "preferences",
                    JSONObject().put(
                        HatimRepository.PREFS_NAME,
                        JSONObject()
                            .put("hatim_completed_count", JSONObject().put("type", "int").put("value", 0))
                            .put("hatim_total_read_pages", JSONObject().put("type", "int").put("value", 300))
                            .put("hatim_today_date", JSONObject().put("type", "string").put("value", "2026-06-16"))
                            .put("hatim_today_pages_csv", JSONObject().put("type", "string").put("value", "9,10,11"))
                    )
                )
            }.toString()

            BackupManager.restoreFromJson(context, olderBackup, RestoreMode.MERGE, db, false)
            assertEquals(1, hatimPrefs.getInt("hatim_completed_count", -1))
            assertEquals(50, hatimPrefs.getInt("hatim_total_read_pages", -1))
            assertEquals("1,2", hatimPrefs.getString("hatim_today_pages_csv", ""))

            val newerBackup = JSONObject().apply {
                put("app", BackupManager.APP_MARKER)
                put("formatVersion", 1)
                put(
                    "preferences",
                    JSONObject().put(
                        HatimRepository.PREFS_NAME,
                        JSONObject()
                            .put("hatim_completed_count", JSONObject().put("type", "int").put("value", 2))
                            .put("hatim_total_read_pages", JSONObject().put("type", "int").put("value", 10))
                            .put("hatim_today_date", JSONObject().put("type", "string").put("value", "2026-06-16"))
                            .put("hatim_today_pages_csv", JSONObject().put("type", "string").put("value", "5"))
                    )
                )
            }.toString()

            BackupManager.restoreFromJson(context, newerBackup, RestoreMode.MERGE, db, false)
            assertEquals(2, hatimPrefs.getInt("hatim_completed_count", -1))
            assertEquals(10, hatimPrefs.getInt("hatim_total_read_pages", -1))
            assertEquals("2026-06-16", hatimPrefs.getString("hatim_today_date", ""))
            assertEquals("5", hatimPrefs.getString("hatim_today_pages_csv", ""))
        } finally {
            db.close()
        }
    }

    // --- D1 & D2: Ek Şehirler Eski Veri / Geçersiz Saat ---

    @Test
    fun extraCity_missingTodayReturnsNullTodayAndRejectsBlankTimes() {
        val zone = ZoneId.of("Europe/Istanbul")
        val nowJune15 = DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 15), LocalTime.of(12, 0), zone)
        val staleRows = listOf(
            ExtraCityTimesEntity(
                diyanetId = "9206",
                date = "2026-06-01",
                city = "Ankara",
                district = "Çankaya",
                fajr = "03:40",
                sunrise = "05:15",
                dhuhr = "12:50",
                asr = "16:45",
                maghrib = "20:15",
                isha = "21:55",
                timezoneId = "Europe/Istanbul"
            )
        )
        val summary = ExtraCityRepository.buildSummaryForCity(staleRows, nowJune15)!!
        assertNull(summary.today)
        assertNull(summary.nextPrayerName)
        assertNull(summary.nextPrayerTime)
        assertNull(summary.remainingText)

        assertNull(ExtraCityRepository.cleanTimeOrNull(null))
        assertNull(ExtraCityRepository.cleanTimeOrNull(""))
        assertNull(ExtraCityRepository.cleanTimeOrNull("   "))
        assertNull(ExtraCityRepository.cleanTimeOrNull("25:99"))
        assertEquals("04:05", ExtraCityRepository.cleanTimeOrNull("04:05:00"))
    }

    // --- E1: Kaza Bağı Gece Yarısı - İmsak Arası ---

    @Test
    fun kazaTracking_excludesYesterdayIshaBeforeTodayFajr() {
        val today = LocalDate.of(2026, 6, 15)
        val todayPrayer = sampleDay("2026-06-15", fajr = "04:00")
        val records = listOf(
            PrayerTrackingEntity(
                dateIso = "2026-06-14",
                fajrDone = true,
                dhuhrDone = true,
                asrDone = false,
                maghribDone = true,
                ishaDone = false
            )
        )

        val beforeFajr = KazaPrayerLogic.isBeforeFajr(todayPrayer, LocalTime.of(1, 30))
        assertTrue(beforeFajr)
        val suggestionBeforeFajr = KazaPrayerLogic.findYesterdayMissedPrayers(records, emptySet(), today, beforeFajr)!!
        assertEquals(listOf(KazaPrayerEntity.KEY_ASR), suggestionBeforeFajr.prayerKeys)

        val afterFajr = KazaPrayerLogic.isBeforeFajr(todayPrayer, LocalTime.of(4, 15))
        assertFalse(afterFajr)
        val suggestionAfterFajr = KazaPrayerLogic.findYesterdayMissedPrayers(records, emptySet(), today, afterFajr)!!
        assertEquals(listOf(KazaPrayerEntity.KEY_ASR, KazaPrayerEntity.KEY_ISHA), suggestionAfterFajr.prayerKeys)
    }
}
