package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.EsmaulHusnaCatalog
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.FeatureTourTargetScreen
import com.example.data.local.HomeCardId
import com.example.data.local.HomeCardPreferences
import com.example.data.local.HomeCardsConfig
import com.example.data.local.KazaPrayerLogic
import com.example.data.local.KazaPrayerRepository
import com.example.data.local.KazaPromptPreferences
import com.example.data.local.PrayerStatsLogic
import com.example.data.local.StatsPeriod
import com.example.data.local.entity.KazaPrayerEntity
import com.example.data.local.entity.PrayerTrackingEntity
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Package2FeaturesTest {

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

    @Test
    fun migration13To14_preservesExistingDataAndCreatesKazaTable() = runBlocking {
        val templateName = "template_v14.db"
        val legacyName = "legacy_v13.db"
        context.deleteDatabase(templateName)
        context.deleteDatabase(legacyName)

        // Capture exact Room table DDL from a real v14 schema (excluding kaza_prayers)
        val v14Template = AppDatabase.configureBuilder(
            Room.databaseBuilder(context, AppDatabase::class.java, templateName)
        ).allowMainThreadQueries().build()
        val tableDdls = mutableListOf<String>()
        val indexDdls = mutableListOf<String>()
        v14Template.openHelper.writableDatabase.let { sdb ->
            sdb.query(
                "SELECT type, name, sql FROM sqlite_master WHERE sql IS NOT NULL AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' AND name != 'room_master_table'"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val type = cursor.getString(0)
                    val name = cursor.getString(1)
                    val sql = cursor.getString(2)
                    if (name == "kaza_prayers") continue
                    if (type == "table") tableDdls.add(sql)
                    if (type == "index") indexDdls.add(sql)
                }
            }
        }
        v14Template.close()

        // Create a real version-13 SQLite database on disk and seed pre-existing rows
        val legacyFile: File = context.getDatabasePath(legacyName)
        legacyFile.parentFile?.mkdirs()
        val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(legacyName)
            .callback(object : SupportSQLiteOpenHelper.Callback(13) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    tableDdls.forEach { db.execSQL(it) }
                    indexDdls.forEach { db.execSQL(it) }
                    db.execSQL(
                        """
                        INSERT INTO `prayer_tracking`
                        (`dateIso`, `fajrDone`, `dhuhrDone`, `asrDone`, `maghribDone`, `ishaDone`, `updatedAt`)
                        VALUES ('2026-12-19', 1, 1, 0, 1, 1, 1000)
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `daily_verse_cache`
                        (`verseKey`, `surahNumber`, `ayahNumber`, `mushafPage`, `arabicText`, `turkishMeal`, `updatedAt`)
                        VALUES ('2:255', 2, 255, 42, 'آية', 'Meal', 1000)
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val rawHelper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
        rawHelper.writableDatabase.close()
        rawHelper.close()

        // Sanity check raw file version is indeed 13 without kaza_prayers
        SQLiteDatabase.openDatabase(legacyFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlDb ->
            assertEquals(13, sqlDb.version)
            sqlDb.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='kaza_prayers'", null).use { c ->
                assertFalse("kaza_prayers must not exist before migration", c.moveToFirst())
            }
        }

        // Open with Room + MIGRATION_13_14 (Room validates full schema match on open!)
        val migratedDb = AppDatabase.configureBuilder(
            Room.databaseBuilder(context, AppDatabase::class.java, legacyName)
        ).allowMainThreadQueries().build()

        try {
            val preservedTracking = migratedDb.prayerTrackingDao().getDayDirect("2026-12-19")
            assertNotNull("Existing prayer_tracking row must be preserved", preservedTracking)
            assertEquals(4, preservedTracking!!.completedCount())

            val preservedVerse = migratedDb.dailyVerseDao().getByKey("2:255")
            assertNotNull("Existing daily_verse_cache row must be preserved", preservedVerse)
            assertEquals(42, preservedVerse!!.mushafPage)

            val kazaDao = migratedDb.kazaPrayerDao()
            kazaDao.ensureDefaults()
            val afterInc = kazaDao.incrementPrayer(KazaPrayerEntity.KEY_FAJR, 3)
            assertEquals(3, afterInc)
            val afterDec = kazaDao.decrementPrayer(KazaPrayerEntity.KEY_FAJR)
            assertEquals(2, afterDec)
        } finally {
            migratedDb.close()
            context.deleteDatabase(templateName)
            context.deleteDatabase(legacyName)
        }
    }

    @Test
    fun kazaWizard_calculatesInclusiveRangeMinusPracticedOverlap() {
        val result = KazaPrayerLogic.calculateDebtFromDateRange(
            startDate = LocalDate.of(2025, 1, 1),
            endDate = LocalDate.of(2025, 1, 10),
            practicedStartDate = LocalDate.of(2025, 1, 3),
            practicedEndDate = LocalDate.of(2025, 1, 5)
        )
        assertEquals(10, result.totalDaysInRange)
        assertEquals(3, result.practicedDaysSubtracted)
        assertEquals(7, result.debtDaysPerPrayer)
        assertEquals(6, result.countsByPrayer.size)
        assertEquals(42, result.totalMissedPrayers)
        KazaPrayerEntity.ORDERED_KEYS.forEach { key ->
            assertEquals(7, result.countsByPrayer[key])
        }
    }

    @Test
    fun kazaWizard_handlesNonOverlappingAndInvertedRangesSafely() {
        val nonOverlap = KazaPrayerLogic.calculateDebtFromDateRange(
            startDate = LocalDate.of(2025, 5, 1),
            endDate = LocalDate.of(2025, 5, 5),
            practicedStartDate = LocalDate.of(2025, 6, 1),
            practicedEndDate = LocalDate.of(2025, 6, 10)
        )
        assertEquals(5, nonOverlap.debtDaysPerPrayer)
        assertEquals(0, nonOverlap.practicedDaysSubtracted)

        val inverted = KazaPrayerLogic.calculateDebtFromDateRange(
            startDate = LocalDate.of(2025, 5, 10),
            endDate = LocalDate.of(2025, 5, 1)
        )
        assertEquals(0, inverted.debtDaysPerPrayer)
        assertEquals(0, inverted.totalMissedPrayers)
    }

    @Test
    fun kazaBounds_andEstimateDays_neverDropBelowZero() = runBlocking {
        assertEquals(0, KazaPrayerLogic.clampDecrement(0))
        assertEquals(0, KazaPrayerLogic.clampDecrement(-5))
        assertEquals(2, KazaPrayerLogic.clampDecrement(3))
        assertEquals(Int.MAX_VALUE, KazaPrayerLogic.clampIncrement(Int.MAX_VALUE, 10))

        val repo = KazaPrayerRepository(db.kazaPrayerDao())
        repo.ensureDefaults()

        assertEquals(0, repo.decrement(KazaPrayerEntity.KEY_FAJR))
        assertEquals(0, repo.decrement(KazaPrayerEntity.KEY_WITR))

        assertEquals(2, repo.increment(KazaPrayerEntity.KEY_FAJR, 2))
        assertEquals(1, repo.decrement(KazaPrayerEntity.KEY_FAJR))
        assertEquals(0, repo.decrement(KazaPrayerEntity.KEY_FAJR))
        assertEquals(0, repo.decrement(KazaPrayerEntity.KEY_FAJR))

        repo.setCounts(
            mapOf(
                KazaPrayerEntity.KEY_FAJR to 4,
                KazaPrayerEntity.KEY_DHUHR to -2,
                KazaPrayerEntity.KEY_WITR to 9
            )
        )
        val counts = repo.countsFlow.first()
        assertEquals(4, counts[KazaPrayerEntity.KEY_FAJR])
        assertEquals(0, counts[KazaPrayerEntity.KEY_DHUHR])
        assertEquals(9, counts[KazaPrayerEntity.KEY_WITR])
        assertEquals(9, KazaPrayerLogic.estimateDaysToComplete(counts))
        assertEquals(13, KazaPrayerLogic.totalRemaining(counts))
    }

    @Test
    fun kazaPrompt_suggestsPastMissedPrayersAndRespectsOncePerDayFlag() {
        val today = LocalDate.of(2026, 12, 20)
        val records = listOf(
            PrayerTrackingEntity(
                dateIso = today.toString(),
                fajrDone = false,
                dhuhrDone = false,
                asrDone = false,
                maghribDone = false,
                ishaDone = false
            ),
            PrayerTrackingEntity(
                dateIso = today.minusDays(1).toString(),
                fajrDone = true,
                dhuhrDone = false,
                asrDone = true,
                maghribDone = true,
                ishaDone = false
            )
        )
        val suggestion = KazaPrayerLogic.findMissedPrayersFromPastDays(records, today)
        assertNotNull(suggestion)
        assertEquals(today.minusDays(1).toString(), suggestion!!.dateIso)
        assertEquals(listOf(KazaPrayerEntity.KEY_DHUHR, KazaPrayerEntity.KEY_ISHA), suggestion.prayerKeys)

        val dayA = "2026-12-20"
        val dayB = "2026-12-21"
        context.getSharedPreferences("kaza_prompt_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        assertTrue(KazaPromptPreferences.shouldPromptToday(context, dayA))
        KazaPromptPreferences.markHandledToday(context, dayA)
        assertFalse(KazaPromptPreferences.shouldPromptToday(context, dayA))
        assertTrue(KazaPromptPreferences.shouldPromptToday(context, dayB))
    }

    @Test
    fun prayerStats_calculatesStreaksPercentagesMostMissedAndHeatmap() {
        val ref = LocalDate.of(2026, 12, 20)
        val records = listOf(
            // Longest streak: 4 days (ref-10..ref-7)
            fullDay(ref.minusDays(10)),
            fullDay(ref.minusDays(9)),
            fullDay(ref.minusDays(8)),
            fullDay(ref.minusDays(7)),
            // Gap at ref-6, partial at ref-5 (missing fajr)
            PrayerTrackingEntity(
                dateIso = ref.minusDays(5).toString(),
                fajrDone = false,
                dhuhrDone = true,
                asrDone = true,
                maghribDone = true,
                ishaDone = true
            ),
            // Current streak: 2 days (ref-1, ref)
            fullDay(ref.minusDays(1)),
            fullDay(ref)
        )

        val weekly = PrayerStatsLogic.buildSnapshot(records, StatsPeriod.WEEKLY, referenceDate = ref)
        assertEquals(7, weekly.barPoints.size)
        assertEquals(2, weekly.currentStreak)
        assertEquals(4, weekly.longestStreak)
        assertNotNull(weekly.mostMissedPrayer)
        assertEquals(PrayerTrackingEntity.KEY_FAJR, weekly.mostMissedPrayer!!.prayerKey)
        // Within last 7 days (ref-6..ref): fajr done 2/7 = 29%, others done 3/7 = 43%
        val fajrStat = weekly.prayerBreakdowns.first { it.prayerKey == PrayerTrackingEntity.KEY_FAJR }
        assertEquals(2, fajrStat.completedDays)
        assertEquals(29, fajrStat.percentage)
        val dhuhrStat = weekly.prayerBreakdowns.first { it.prayerKey == PrayerTrackingEntity.KEY_DHUHR }
        assertEquals(3, dhuhrStat.completedDays)
        assertEquals(43, dhuhrStat.percentage)

        assertEquals(13, weekly.heatmapWeeks.size)
        assertTrue(weekly.heatmapWeeks.all { it.size == 7 })
        val todayCell = weekly.heatmapWeeks.flatten().firstOrNull { it.isToday }
        assertNotNull(todayCell)
        assertEquals(5, todayCell!!.completedCount)

        val monthly = PrayerStatsLogic.buildSnapshot(records, StatsPeriod.MONTHLY, referenceDate = ref)
        assertEquals(30, monthly.barPoints.size)
    }

    @Test
    fun prayerStats_allCompletedReturnsNullMostMissed() {
        val ref = LocalDate.of(2026, 12, 20)
        val fullWeek = (0L..6L).map { fullDay(ref.minusDays(it)) }
        val snap = PrayerStatsLogic.buildSnapshot(fullWeek, StatsPeriod.WEEKLY, referenceDate = ref)
        assertNull(snap.mostMissedPrayer)
        assertEquals(100, snap.overallPercentage)
        assertEquals(7, snap.currentStreak)
        assertEquals(7, snap.longestStreak)
    }

    @Test
    fun esmaulHusnaCatalog_has99CompleteUniqueNamesAndFiltersProperly() {
        val all = EsmaulHusnaCatalog.allNames
        assertEquals(99, all.size)
        assertEquals((1..99).toList(), all.map { it.number })
        assertEquals(99, all.map { it.turkish }.distinct().size)
        all.forEach { item ->
            assertTrue("Arabic blank for #${item.number}", item.arabic.isNotBlank())
            assertTrue("Turkish blank for #${item.number}", item.turkish.isNotBlank())
            assertTrue("Meaning blank for #${item.number}", item.meaning.isNotBlank())
        }

        val searchByNumber = EsmaulHusnaCatalog.filter("99")
        assertEquals(1, searchByNumber.size)
        assertEquals("Es-Sabûr", searchByNumber.first().turkish)

        val searchByText = EsmaulHusnaCatalog.filter("merhamet")
        assertTrue(searchByText.isNotEmpty())

        val dateA = LocalDate.of(2026, 12, 20)
        assertEquals(EsmaulHusnaCatalog.esmaForDate(dateA), EsmaulHusnaCatalog.esmaForDate(dateA))
        val distinctOver99Days = (0L until 99L).map { EsmaulHusnaCatalog.esmaForDate(dateA.plusDays(it)).number }.toSet()
        assertEquals(99, distinctOver99Days.size)
    }

    @Test
    fun homeCardPreferences_esmaHiddenByDefaultAndCanBeUnhidden() {
        val defaultConfig = HomeCardsConfig()
        assertFalse(defaultConfig.isVisible(HomeCardId.ESMAUL_HUSNA))
        assertTrue(defaultConfig.isVisible(HomeCardId.PRAYER_TRACKING))

        assertEquals(HomeCardId.DEFAULT_HIDDEN, HomeCardPreferences.parseHidden(null))
        assertEquals(emptySet<HomeCardId>(), HomeCardPreferences.parseHidden(""))
        assertEquals(setOf(HomeCardId.QURAN), HomeCardPreferences.parseHidden("quran"))
    }

    @Test
    fun featureTourCatalog_v107IncludesPackage2Features() {
        val v107 = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 106,
            currentVersionCode = 107,
            isFreshInstall = false
        )
        val byId = v107.associateBy { it.id }
        assertEquals(FeatureTourTargetScreen.KAZA_NAMAZI, byId["kaza_prayer_tracking_v107"]?.targetScreen)
        assertEquals(FeatureTourTargetScreen.ESMAUL_HUSNA, byId["esmaul_husna_v107"]?.targetScreen)
        assertEquals(FeatureTourTargetScreen.PRAYER_STATS, byId["prayer_statistics_v107"]?.targetScreen)
    }

    private fun fullDay(date: LocalDate): PrayerTrackingEntity = PrayerTrackingEntity(
        dateIso = date.toString(),
        fajrDone = true,
        dhuhrDone = true,
        asrDone = true,
        maghribDone = true,
        ishaDone = true
    )
}
