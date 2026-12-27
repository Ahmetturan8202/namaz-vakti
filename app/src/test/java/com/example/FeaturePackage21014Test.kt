package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.WakeTaskConfig
import com.example.alarm.WakeTaskDifficulty
import com.example.alarm.WakeTaskLogic
import com.example.alarm.WakeTaskType
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupParseResult
import com.example.data.backup.RestoreMode
import com.example.data.local.AppDatabase
import com.example.data.local.DayTimelineLogic
import com.example.data.local.DayTimelineReminderConfig
import com.example.data.local.DiscoverCatalog
import com.example.data.local.DiscoverTarget
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.HomeCardId
import com.example.data.local.HomeCardPreferences
import com.example.data.local.KazaAddedGuardPreferences
import com.example.data.local.KazaPrayerLogic
import com.example.data.local.TeheccudReminderMode
import com.example.data.local.TimelinePeriodType
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.CustomDhikrEntity
import com.example.data.local.entity.ExtraCityTimesEntity
import com.example.data.local.entity.KazaPrayerEntity
import com.example.data.local.entity.MosqueEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.PrayerTrackingEntity
import com.example.data.local.entity.QuranBookmarkEntity
import com.example.data.local.entity.QuranMealEntity
import com.example.data.repository.ExtraCityRepository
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeaturePackage21014Test {

    private fun sampleDay(
        date: String = "2026-06-15",
        fajr: String = "03:30",
        sunrise: String = "05:30",
        dhuhr: String = "13:00",
        asr: String = "17:00",
        maghrib: String = "20:30",
        isha: String = "22:30"
    ) = PrayerDayEntity(
        date = date,
        fajr = fajr,
        sunrise = sunrise,
        dhuhr = dhuhr,
        asr = asr,
        maghrib = maghrib,
        isha = isha,
        city = "İstanbul",
        district = "Fatih",
        diyanetId = "9541"
    )

    @Test
    fun timeline_computesAllIntervalsAndKerahatBoundaries() {
        val zone = ZoneId.of("Europe/Istanbul")
        val today = sampleDay()
        val tomorrow = sampleDay(date = "2026-06-16", fajr = "03:30")

        // 05:45 sabah kerahat içinde (güneş 05:30 + 45 dk = 06:15)
        val nowInSunriseKerahat = DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 15), LocalTime.of(5, 45), zone)
        val snap = DayTimelineLogic.computeTimeline(today, tomorrow, nowInSunriseKerahat, zone)!!

        assertFalse(snap.usedTomorrowFallback)
        assertNotNull(snap.activeKerahat)
        assertEquals(TimelinePeriodType.KERAHAT_SUNRISE, snap.activeKerahat?.type)
        assertEquals(30L, snap.activeKerahatMinutesLeft)

        val kusluk = snap.intervals.first { it.type == TimelinePeriodType.ISRAK_KUSLUK }
        assertEquals("06:15", kusluk.startText)
        assertEquals("12:15", kusluk.endText)

        val istiva = snap.intervals.first { it.type == TimelinePeriodType.KERAHAT_ISTIVA }
        assertEquals("12:15", istiva.startText)
        assertEquals("13:00", istiva.endText)

        val sunsetKerahat = snap.intervals.first { it.type == TimelinePeriodType.KERAHAT_SUNSET }
        assertEquals("19:45", sunsetKerahat.startText)
        assertEquals("20:30", sunsetKerahat.endText)

        val evvabin = snap.intervals.first { it.type == TimelinePeriodType.EVVABIN }
        assertEquals("20:30", evvabin.startText)
        assertEquals("22:30", evvabin.endText)

        // Gece 20:30 -> 03:30 = 7 saat = 420 dk. Yarısı +210 dk = 00:00. Son 1/3 = 140 dk önce = 01:10.
        val geceYarisi = snap.intervals.first { it.type == TimelinePeriodType.GECE_YARISI }
        assertEquals("00:00", geceYarisi.startText)
        val teheccud = snap.intervals.first { it.type == TimelinePeriodType.TEHECCUD }
        assertEquals("01:10", teheccud.startText)
        assertEquals("03:30", teheccud.endText)
    }

    @Test
    fun timeline_fallsBackToTodayImsakWhenTomorrowMissing() {
        val zone = ZoneId.of("Europe/Istanbul")
        val today = sampleDay(fajr = "04:00")
        val now = DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 15), LocalTime.of(10, 0), zone)
        val snap = DayTimelineLogic.computeTimeline(today, null, now, zone)!!
        assertTrue(snap.usedTomorrowFallback)
        val teheccud = snap.intervals.first { it.type == TimelinePeriodType.TEHECCUD }
        assertEquals("04:00", teheccud.endText)
    }

    @Test
    fun timeline_handlesDstSpringForwardAndFallBack() {
        val berlin = ZoneId.of("Europe/Berlin")

        // Spring forward: 2026-03-29 (02:00 -> 03:00), night is 1 hour shorter!
        val springDay = sampleDay(date = "2026-03-28", fajr = "04:30", sunrise = "06:00", maghrib = "18:30", isha = "20:00")
        val springNext = sampleDay(date = "2026-03-29", fajr = "05:30")
        val springSnap = DayTimelineLogic.computeTimeline(
            springDay,
            springNext,
            DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 3, 28), LocalTime.of(12, 0), berlin),
            berlin
        )!!
        val springNightHours = (springSnap.nextFajrMillis - springSnap.maghribMillis) / 3_600_000.0
        assertEquals(10.0, springNightHours, 0.01) // 18:30 CET -> 05:30 CEST = 10h

        // Fall back: 2026-10-25 (03:00 -> 02:00), night is 1 hour longer!
        val fallDay = sampleDay(date = "2026-10-24", fajr = "06:00", sunrise = "07:45", maghrib = "18:00", isha = "19:30")
        val fallNext = sampleDay(date = "2026-10-25", fajr = "05:00")
        val fallSnap = DayTimelineLogic.computeTimeline(
            fallDay,
            fallNext,
            DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 10, 24), LocalTime.of(12, 0), berlin),
            berlin
        )!!
        val fallNightHours = (fallSnap.nextFajrMillis - fallSnap.maghribMillis) / 3_600_000.0
        assertEquals(12.0, fallNightHours, 0.01) // 18:00 CEST -> 05:00 CET = 12h
    }

    @Test
    fun timelineReminders_skipsPastAndCompletedPrayers() {
        val zone = ZoneId.of("Europe/Istanbul")
        val today = sampleDay(fajr = "04:00", sunrise = "05:30", dhuhr = "13:00", asr = "17:00", maghrib = "20:00", isha = "21:30")
        val tomorrow = sampleDay(date = "2026-06-16", fajr = "04:00")
        val now = DayTimelineLogic.toEpochMillis(LocalDate.of(2026, 6, 15), LocalTime.of(14, 0), zone)

        val tracking = PrayerTrackingEntity(
            dateIso = "2026-06-15",
            asrDone = true // İkindi kılındı -> çıkış uyarısı ATLANMALI
        )
        val config = DayTimelineReminderConfig(
            teheccudEnabled = true,
            teheccudMode = TeheccudReminderMode.BEFORE_IMSAK,
            teheccudMinutesBeforeImsak = 30,
            kuslukEnabled = true, // geçmiş (06:15 < 14:00) -> ATLANMALI
            prayerExitEnabled = true,
            prayerExitMinutes = 30
        )

        val candidates = DayTimelineLogic.buildReminderCandidates(today, tomorrow, tracking, config, now, zone)
        assertTrue(candidates.none { it.tag == "kusluk" })
        assertTrue(candidates.none { it.tag == "exit_asr" })
        assertTrue(candidates.any { it.tag == "exit_isha" })
        assertTrue(candidates.any { it.tag == "teheccud" })
    }

    @Test
    fun wakeTask_mathSequenceShakeFallbackSnoozeAndForceDismiss() {
        val questions = WakeTaskLogic.generateMathQuestions(WakeTaskDifficulty.HARD, 3, Random(42))
        assertEquals(3, questions.size)
        assertTrue(WakeTaskLogic.verifyMathAnswer(questions[0], questions[0].answer.toString()))
        assertFalse(WakeTaskLogic.verifyMathAnswer(questions[0], (questions[0].answer + 1).toString()))

        val seq = WakeTaskLogic.generateSequenceChallenge(WakeTaskDifficulty.MEDIUM, Random(7))
        assertEquals(6, seq.numbers.size)
        assertTrue(WakeTaskLogic.isNextSequenceNumber(seq, 0, seq.expectedOrder.first()))
        assertFalse(WakeTaskLogic.isNextSequenceNumber(seq, 0, seq.expectedOrder.last()))

        // İvmeölçer yoksa salla görevi otomatik matematiğe düşmeli
        val shakeCfg = WakeTaskConfig(taskType = WakeTaskType.SHAKE)
        assertEquals(WakeTaskType.SHAKE, WakeTaskLogic.resolveEffectiveTask(shakeCfg, hasAccelerometer = true))
        assertEquals(WakeTaskType.MATH, WakeTaskLogic.resolveEffectiveTask(shakeCfg, hasAccelerometer = false))

        // Erteleme limiti ve 3 dakika güvenlik çıkışı
        assertFalse(WakeTaskLogic.canSnooze(usedSnoozes = 0, maxSnoozes = 0))
        assertTrue(WakeTaskLogic.canSnooze(usedSnoozes = 1, maxSnoozes = 2))
        assertFalse(WakeTaskLogic.canSnooze(usedSnoozes = 2, maxSnoozes = 2))
        assertFalse(WakeTaskLogic.shouldShowForceDismiss(179_999L))
        assertTrue(WakeTaskLogic.shouldShowForceDismiss(180_000L))

        // Kademeli ses artışı 30 sn
        assertEquals(0.10f, WakeTaskLogic.computeRampVolume(0L), 0.01f)
        assertEquals(1.00f, WakeTaskLogic.computeRampVolume(30_000L), 0.01f)
    }

    @Test
    fun extraCity_unknownTimezoneHidesCountdownAndLeavesMainCityUntouched() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.prayerDao().replaceAll(listOf(sampleDay()))
            db.alarmSettingsDao().insertOrUpdate(AlarmSettingsEntity(selectedCity = "İstanbul", selectedDistrict = "Fatih"))

            val unknownTzRows = listOf(
                ExtraCityTimesEntity(
                    diyanetId = "99999",
                    date = "2026-06-15",
                    city = "BilinmeyenŞehir",
                    district = "Merkez",
                    fajr = "04:00",
                    sunrise = "05:45",
                    dhuhr = "12:30",
                    asr = "16:00",
                    maghrib = "19:45",
                    isha = "21:15",
                    timezoneId = ExtraCityRepository.resolveKnownTimezoneId("BilinmeyenŞehir", "Merkez")
                )
            )
            db.extraCityTimesDao().upsertAll(unknownTzRows)

            val summary = ExtraCityRepository.buildSummaryForCity(unknownTzRows)!!
            assertNull(summary.timezoneId)
            assertNull(summary.remainingText)
            assertNull(summary.nextPrayerName)

            // Ana şehir dokunulmadan kaldı
            assertEquals("İstanbul", db.alarmSettingsDao().getSettings()?.selectedCity)
            assertEquals("9541", db.prayerDao().getDay("2026-06-15")?.diyanetId)
        } finally {
            db.close()
        }
    }

    @Test
    fun backup_roundTripMergeOverwriteAndRejectCorruptOrFuture() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.prayerTrackingDao().upsertDay(PrayerTrackingEntity("2026-06-10", fajrDone = true, dhuhrDone = true))
            db.kazaPrayerDao().upsertAll(listOf(KazaPrayerEntity(KazaPrayerEntity.KEY_FAJR, 5)))
            db.customDhikrDao().insertCustomDhikr(CustomDhikrEntity(title = "Özel Zikir", target = 33, count = 10))
            db.quranDao().insertBookmark(QuranBookmarkEntity(pageNumber = 12, surahName = "Bakara", juzNumber = 1))
            db.mosqueDao().insert(MosqueEntity(name = "Test Camii", latitude = 41.0, longitude = 29.0))
            // Meal metni yedekten HARİÇ tutulmalı
            db.quranMealDao().insertAll(listOf(QuranMealEntity(1, 1, "Rahmân ve Rahîm olan Allah'ın adıyla.", "rahman")))

            val exported = BackupManager.exportToJson(context, db)
            assertFalse(exported.contains("quran_meal"))
            assertFalse(exported.contains("Rahmân ve Rahîm"))

            val parsed = BackupManager.parseAndValidate(exported)
            assertTrue(parsed is BackupParseResult.Valid)
            val summary = (parsed as BackupParseResult.Valid).summary
            assertEquals(1, summary.prayerTrackingCount)
            assertEquals(1, summary.mosqueCount)

            // Bozuk ve gelecek sürüm reddedilmeli
            assertTrue(BackupManager.parseAndValidate("{bozuk json").let { it is BackupParseResult.Invalid })
            assertTrue(BackupManager.parseAndValidate("""{"formatVersion": 999}""").let { it is BackupParseResult.Invalid })
            assertTrue(
                BackupManager.restoreFromJson(context, """{"formatVersion": 999}""", RestoreMode.OVERWRITE, db, false)
                    .isFailure
            )
            // Hatalı geri yükleme mevcut veriyi silmemiş olmalı
            assertEquals(1, db.mosqueDao().getCount())

            // Merge testi: mevcut günün ikindi kaydı korunurken yedekteki sabah/öğle birleşmeli
            db.prayerTrackingDao().upsertDay(PrayerTrackingEntity("2026-06-10", asrDone = true))
            val mergeRes = BackupManager.restoreFromJson(context, exported, RestoreMode.MERGE, db, false)
            assertTrue(mergeRes.isSuccess)
            val merged = db.prayerTrackingDao().getDayDirect("2026-06-10")!!
            assertTrue(merged.fajrDone)
            assertTrue(merged.dhuhrDone)
            assertTrue(merged.asrDone)
            // Meal önbelleği silinmemeli
            assertEquals(1, db.quranMealDao().countDirect())

            // Overwrite testi
            val overwriteRes = BackupManager.restoreFromJson(context, exported, RestoreMode.OVERWRITE, db, false)
            assertTrue(overwriteRes.isSuccess)
            val overwritten = db.prayerTrackingDao().getDayDirect("2026-06-10")!!
            assertTrue(overwritten.fajrDone)
            assertFalse(overwritten.asrDone)
        } finally {
            db.close()
        }
    }

    @Test
    fun kazaTracking_yesterdayOnlyAndNoDuplicateAdd() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(KazaAddedGuardPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()

        val today = LocalDate.of(2026, 6, 15)
        val records = listOf(
            PrayerTrackingEntity("2026-06-13", fajrDone = false), // 2 gün önce -> gösterilmemeli
            PrayerTrackingEntity("2026-06-14", fajrDone = true, dhuhrDone = false, asrDone = false)
        )
        val suggestion = KazaPrayerLogic.findYesterdayMissedPrayers(records, emptySet(), today)!!
        assertEquals("2026-06-14", suggestion.dateIso)
        assertEquals(4, suggestion.totalCount)

        val firstClaim = KazaAddedGuardPreferences.claimUnaddedKeys(context, "2026-06-14", suggestion.prayerKeys)
        assertEquals(4, firstClaim.size)
        // İkinci kez aynı tarih + vakitler eklenmeye çalışılırsa boş dönmeli!
        val secondClaim = KazaAddedGuardPreferences.claimUnaddedKeys(context, "2026-06-14", suggestion.prayerKeys)
        assertTrue(secondClaim.isEmpty())

        val afterHandled = KazaPrayerLogic.findYesterdayMissedPrayers(
            records,
            KazaAddedGuardPreferences.getHandledKeys(context),
            today
        )
        assertNull(afterHandled)
    }

    @Test
    fun migration_15_to_16_createsExtraCityTimesWithoutDroppingExistingData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_15_16_test.db"
        context.deleteDatabase(dbName)
        val callback = object : SupportSQLiteOpenHelper.Callback(15) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `quran_meal` (`surahNumber` INTEGER NOT NULL, `ayahNumber` INTEGER NOT NULL, `text` TEXT NOT NULL, `searchText` TEXT NOT NULL, PRIMARY KEY(`surahNumber`, `ayahNumber`))")
                db.execSQL("INSERT INTO `quran_meal` VALUES (1, 1, 'Test meal', 'test meal')")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        val sqlite = helper.writableDatabase
        AppDatabase.MIGRATION_15_16.migrate(sqlite)

        sqlite.query("SELECT text FROM quran_meal WHERE surahNumber = 1 AND ayahNumber = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Test meal", c.getString(0))
        }
        sqlite.execSQL(
            "INSERT INTO extra_city_times VALUES ('9541','2026-06-15','İstanbul','Fatih','03:30','05:30','13:00','17:00','20:30','22:30','','Europe/Istanbul',1234)"
        )
        sqlite.query("SELECT COUNT(*) FROM extra_city_times").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun homeCardsAndCatalogs_preserveExistingUserOrderAndRegisterV114Tools() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("home_cards_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("card_order_csv", "zikir,next_prayer")
            .putString("card_hidden_csv", "qibla")
            .remove("timeline_card_opt_in_seeded")
            .commit()

        val cfg = HomeCardPreferences.readConfig(context)
        assertEquals(HomeCardId.ZIKIR, cfg.order[0])
        assertEquals(HomeCardId.NEXT_PRAYER, cfg.order[1])
        assertTrue(HomeCardId.QIBLA in cfg.hiddenIds)
        assertTrue(HomeCardId.DAY_TIMELINE in cfg.hiddenIds) // isteğe bağlı ve başlangıçta gizli

        val discoverTargets = DiscoverCatalog.items.map { it.target }.toSet()
        assertTrue(DiscoverTarget.DAY_TIMELINE in discoverTargets)
        assertTrue(DiscoverTarget.EXTRA_CITIES in discoverTargets)

        val v114Ids = FeatureTourCatalog.entries.filter { it.versionCode == 114 }.map { it.id }.toSet()
        assertTrue("day_timeline_v114" in v114Ids)
        assertTrue("wake_task_snooze_v114" in v114Ids)
        assertTrue("extra_cities_v114" in v114Ids)
        assertTrue("backup_restore_v114" in v114Ids)
    }
}
