package com.example

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DiscoverCatalog
import com.example.data.local.DiscoverTarget
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.FeatureTourTargetScreen
import com.example.data.local.HatimLogic
import com.example.data.local.HatimPlanConfig
import com.example.data.local.HatimScheduleStatus
import com.example.data.local.QuranAudioCatalog
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranDuasCatalog
import com.example.data.local.QuranMealTextUtils
import com.example.data.local.QuranSleepTimerOption
import com.example.notification.HatimReminderScheduler
import com.example.ui.navigation.MainOverlayStack
import com.example.ui.navigation.OverlayRoute
import org.json.JSONArray
import org.json.JSONObject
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
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeaturePackage1014Test {

    // 1. URL generation
    @Test
    fun audioUrlBuilder_formatsAyatAlKursiAndRecitersCorrectly() {
        val url = QuranAudioCatalog.buildAyahAudioUrl("Alafasy_128kbps", 2, 255)
        assertEquals("https://everyayah.com/data/Alafasy_128kbps/002255.mp3", url)

        val basmala = QuranAudioCatalog.buildBasmalaUrl("Husary_128kbps")
        assertEquals("https://everyayah.com/data/Husary_128kbps/001001.mp3", basmala)

        assertEquals(4, QuranAudioCatalog.reciters.size)
        assertEquals("Abdul_Basit_Murattal_192kbps", QuranAudioCatalog.findReciter("abdul_basit").folder)
        assertEquals("Abdurrahmaan_As-Sudais_192kbps", QuranAudioCatalog.findReciter("sudais").folder)
    }

    // 2. Basmala rule
    @Test
    fun basmalaRule_skipsFatihaAndTawbahAndDoesNotCountAsAyah() {
        assertFalse(QuranAudioCatalog.shouldPlayBasmala(1))
        assertFalse(QuranAudioCatalog.shouldPlayBasmala(9))
        for (surah in 1..114) {
            if (surah != 1 && surah != 9) {
                assertTrue("Surah $surah should play basmala", QuranAudioCatalog.shouldPlayBasmala(surah))
            }
        }
        val fatihaQueue = QuranAudioCatalog.buildSurahQueue(1)
        assertEquals(7, fatihaQueue.size)
        assertFalse(fatihaQueue.first().isBasmala)

        val bakaraQueue = QuranAudioCatalog.buildSurahQueue(2)
        assertEquals(287, bakaraQueue.size) // 1 basmala + 286 ayahs
        assertTrue(bakaraQueue.first().isBasmala)
        assertEquals(0, bakaraQueue.first().ayahNumber)
        assertEquals(1, bakaraQueue[1].ayahNumber)
        assertEquals(286, bakaraQueue.last().ayahNumber)
    }

    // 3. Next / Previous ayah boundaries
    @Test
    fun ayahNavigation_handlesIntraSurahAndCrossSurahBoundaries() {
        // Middle of surah
        val nextMid = QuranAudioCatalog.nextAyah(2, 10)
        assertEquals(2, nextMid?.surahNumber)
        assertEquals(11, nextMid?.ayahNumber)

        // End of Fatiha -> start of Bakara
        val nextCross = QuranAudioCatalog.nextAyah(1, 7)
        assertEquals(2, nextCross?.surahNumber)
        assertEquals(1, nextCross?.ayahNumber)

        // End of Quran
        assertNull(QuranAudioCatalog.nextAyah(114, 6))

        // Start of Quran
        assertNull(QuranAudioCatalog.previousAyah(1, 1))

        // Start of Bakara -> end of Fatiha
        val prevCross = QuranAudioCatalog.previousAyah(2, 1)
        assertEquals(1, prevCross?.surahNumber)
        assertEquals(7, prevCross?.ayahNumber)

        // Start of Nas -> end of Felak
        val prevLast = QuranAudioCatalog.previousAyah(114, 1)
        assertEquals(113, prevLast?.surahNumber)
        assertEquals(5, prevLast?.ayahNumber)
    }

    // 4. Sleep timer
    @Test
    fun sleepTimer_computesExpiryAndEndOfSurahProperly() {
        val now = 1_000_000L
        assertNull(QuranAudioCatalog.computeSleepTimerTargetMillis(QuranSleepTimerOption.OFF, now))
        assertNull(QuranAudioCatalog.computeSleepTimerTargetMillis(QuranSleepTimerOption.END_OF_SURAH, now))
        assertTrue(QuranAudioCatalog.shouldStopAtEndOfSurah(QuranSleepTimerOption.END_OF_SURAH))
        assertFalse(QuranAudioCatalog.shouldStopAtEndOfSurah(QuranSleepTimerOption.MIN_15))

        val target15 = QuranAudioCatalog.computeSleepTimerTargetMillis(QuranSleepTimerOption.MIN_15, now)
        assertEquals(now + 15 * 60_000L, target15)
        assertFalse(QuranAudioCatalog.isSleepTimerExpired(QuranSleepTimerOption.MIN_15, target15, now + 60_000L))
        assertTrue(QuranAudioCatalog.isSleepTimerExpired(QuranSleepTimerOption.MIN_15, target15, now + 15 * 60_000L))
    }

    // 5. Meal JSON parsing & rejecting incomplete downloads (<6236)
    @Test
    fun mealParser_acceptsComplete6236AndRejectsIncompleteOrInvalid() {
        val fullJson = buildFakeMealJson(QuranCatalog.surahs.map { it.number to it.versesCount })
        val successResult = QuranMealTextUtils.parseFullMealResponse(fullJson)
        assertTrue(successResult.isSuccess)
        assertEquals(6236, successResult.getOrThrow().size)

        // Missing 1 ayah (6235 total) -> MUST reject
        val incompleteCounts = QuranCatalog.surahs.map {
            if (it.number == 114) it.number to (it.versesCount - 1) else it.number to it.versesCount
        }
        val incompleteResult = QuranMealTextUtils.parseFullMealResponse(buildFakeMealJson(incompleteCounts))
        assertTrue(incompleteResult.isFailure)

        // Missing 1 surah -> MUST reject
        val fewerSurahs = QuranCatalog.surahs.dropLast(1).map { it.number to it.versesCount }
        assertTrue(QuranMealTextUtils.parseFullMealResponse(buildFakeMealJson(fewerSurahs)).isFailure)

        // Bad code -> MUST reject
        assertTrue(QuranMealTextUtils.parseFullMealResponse("""{"code":500,"data":{}}""").isFailure)

        // Empty fallback text
        assertEquals(
            "Bu ayetin meali önceki ayetle birlikte verilmiştir",
            QuranMealTextUtils.displayTextOrFallback("   ")
        )
    }

    // 6. Turkish search normalization and highlight ranges
    @Test
    fun turkishSearchNormalization_handlesDiacriticsAndCase() {
        assertEquals("isik", QuranMealTextUtils.normalizeForSearch("IŞIK"))
        assertEquals("iman", QuranMealTextUtils.normalizeForSearch("Îmân"))
        assertEquals("sukur", QuranMealTextUtils.normalizeForSearch("ŞÜKÜR"))
        assertEquals("cagri", QuranMealTextUtils.normalizeForSearch("Çağrı"))
        assertEquals("gok yuzu", QuranMealTextUtils.normalizeForSearch("Gök   yüzü"))
        assertEquals("kuran", QuranMealTextUtils.normalizeForSearch("Kur'an"))

        val sample = "Şükredenlere rahmet ve îmân verilir."
        val ranges = QuranMealTextUtils.findHighlightRanges(sample, "iman")
        assertEquals(1, ranges.size)
        assertEquals("îmân", sample.substring(ranges.first()))
    }

    // 7. Hatim calculations & same-day deduplication
    @Test
    fun hatimLogic_computesFinishDateAheadBehindAndDeduplicates() {
        assertEquals(21, HatimLogic.dailyTargetForDays(startPage = 1, targetDays = 30))
        assertEquals(11, HatimLogic.dailyTargetForDays(startPage = 1, targetDays = 60))

        val start = LocalDate.of(2026, 12, 1)
        val config = HatimPlanConfig(
            isActive = true,
            startDateIso = start.toString(),
            startPage = 1,
            dailyTargetPages = 20,
            targetDays = 31
        )

        // Day 3 (expected 60), read 75 -> ahead by 15
        val ahead = HatimLogic.computeSummary(
            config = config,
            totalReadPages = 75,
            pagesReadToday = 20,
            completedHatimCount = 1,
            today = start.plusDays(2)
        )
        assertEquals(HatimScheduleStatus.AHEAD, ahead.status)
        assertEquals(15, ahead.deltaPages)
        assertEquals(1, ahead.completedHatimCount)

        // Day 3 (expected 60), read 40 -> behind by 20
        val behind = HatimLogic.computeSummary(
            config = config,
            totalReadPages = 40,
            pagesReadToday = 10,
            completedHatimCount = 0,
            today = start.plusDays(2)
        )
        assertEquals(HatimScheduleStatus.BEHIND, behind.status)
        assertEquals(-20, behind.deltaPages)
        assertTrue(behind.estimatedFinishDate.isAfter(start.plusDays(2)))

        // Completed
        val completed = HatimLogic.computeSummary(
            config = config,
            totalReadPages = 604,
            pagesReadToday = 20,
            completedHatimCount = 2,
            today = start.plusDays(30)
        )
        assertEquals(HatimScheduleStatus.COMPLETED, completed.status)
        assertEquals(0, completed.remainingPages)

        // Deduplication
        val (afterFirst, added1) = HatimLogic.addPageForDay(emptySet(), 12)
        assertTrue(added1)
        val (afterSecond, added2) = HatimLogic.addPageForDay(afterFirst, 12)
        assertFalse(added2)
        assertEquals(1, afterSecond.size)

        // Reminder initial delay sanity
        val delayMs = HatimReminderScheduler.computeInitialDelayMillis(
            now = LocalDateTime.of(2026, 12, 10, 20, 0),
            targetHour = 21,
            targetMinute = 30
        )
        assertEquals(90 * 60_000L, delayMs)
    }

    // 8. Overlay stack back behavior
    @Test
    fun mainOverlayStack_supportsPushPopNoDuplicatesAndSaveRestore() {
        val empty = MainOverlayStack()
        assertTrue(empty.isEmpty)
        assertNull(empty.current)

        val s1 = empty.push(OverlayRoute.QURAN_MEAL)
        assertEquals(OverlayRoute.QURAN_MEAL, s1.current)

        val s2 = s1.push(OverlayRoute.QURAN_AUDIO)
        assertEquals(OverlayRoute.QURAN_AUDIO, s2.current)
        assertEquals(2, s2.routes.size)

        // Re-pushing existing moves it to top without duplicating
        val s3 = s2.push(OverlayRoute.QURAN_MEAL)
        assertEquals(listOf(OverlayRoute.QURAN_AUDIO, OverlayRoute.QURAN_MEAL), s3.routes)

        // Pop returns to previous screen
        val s4 = s3.pop()
        assertEquals(OverlayRoute.QURAN_AUDIO, s4.current)

        val s5 = s4.pop()
        assertTrue(s5.isEmpty)

        // Saver round-trip
        val saverScope = androidx.compose.runtime.saveable.SaverScope { true }
        val savedRaw = with(MainOverlayStack.Saver) { saverScope.save(s3) }
        assertEquals("QURAN_AUDIO,QURAN_MEAL", savedRaw)
        val restored = MainOverlayStack.Saver.restore(savedRaw!!)
        assertEquals(s3, restored)
    }

    // 9. DiscoverCatalog search
    @Test
    fun discoverCatalog_groupsAndFiltersTurkishCaseInsensitive() {
        val allGroups = DiscoverCatalog.groupedItems("")
        assertEquals(4, allGroups.size)

        val quranResults = DiscoverCatalog.groupedItems("kuran")
        val titles = quranResults.flatMap { it.items }.map { it.target }
        assertTrue(titles.contains(DiscoverTarget.QURAN_READER))
        assertTrue(titles.contains(DiscoverTarget.QURAN_AUDIO))
        assertTrue(titles.contains(DiscoverTarget.QURAN_DUAS))

        val imsakiyeResults = DiscoverCatalog.groupedItems("İMSAKİYE")
        assertEquals(1, imsakiyeResults.flatMap { it.items }.size)
        assertEquals(DiscoverTarget.IMSAKIYE, imsakiyeResults.first().items.first().target)

        assertTrue(DiscoverCatalog.groupedItems("olmayanaracxyz").isEmpty())
    }

    // 10. All dua references within QuranCatalog surah ayah bounds
    @Test
    fun quranDuasCatalog_allReferencesWithinValidBounds() {
        assertEquals(9, QuranDuasCatalog.topics.size)
        assertEquals(22, QuranDuasCatalog.entries.size)

        for (ref in QuranDuasCatalog.entries) {
            val surah = QuranCatalog.surahs.firstOrNull { it.number == ref.surahNumber }
            assertNotNull("Surah ${ref.surahNumber} must exist for ${ref.id}", surah)
            assertTrue("startAyah >= 1 for ${ref.id}", ref.startAyah >= 1)
            assertTrue("endAyah >= startAyah for ${ref.id}", ref.endAyah >= ref.startAyah)
            assertTrue(
                "endAyah <= ${surah!!.versesCount} for ${ref.id}",
                ref.endAyah <= surah.versesCount
            )
        }
    }

    // 11. Room MIGRATION_14_15
    @Test
    fun migration14To15_createsQuranMealTableAndPreservesExistingData() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "test_migration_14_15.db"
        context.deleteDatabase(dbName)

        val factory = FrameworkSQLiteOpenHelperFactory()
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(14) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `kaza_prayers` (" +
                            "`prayerKey` TEXT NOT NULL, " +
                            "`remainingCount` INTEGER NOT NULL, " +
                            "`updatedAt` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`prayerKey`))"
                    )
                    db.execSQL("INSERT INTO kaza_prayers VALUES ('fajr', 7, 123456)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = factory.create(config)
        val db14 = helper.writableDatabase
        AppDatabase.MIGRATION_14_15.migrate(db14)

        // Existing data preserved
        db14.query("SELECT remainingCount FROM kaza_prayers WHERE prayerKey = 'fajr'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7, cursor.getInt(0))
        }

        // New table exists and accepts inserts
        db14.execSQL("INSERT INTO quran_meal (surahNumber, ayahNumber, text, searchText) VALUES (1, 1, 'Test', 'test')")
        db14.query("SELECT text FROM quran_meal WHERE surahNumber = 1 AND ayahNumber = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Test", cursor.getString(0))
        }

        // Redundant indices removed in favor of fast startup/inserts
        val indexNames = mutableSetOf<String>()
        db14.query("PRAGMA index_list('quran_meal')").use { cursor ->
            while (cursor.moveToNext()) {
                indexNames.add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
            }
        }
        assertFalse(indexNames.contains("index_quran_meal_searchText"))
        assertFalse(indexNames.contains("index_quran_meal_surahNumber"))

        db14.close()
        helper.close()

        // Sanity check Room v15 compiles & opens cleanly
        val memDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        assertEquals(0, memDb.openHelper.writableDatabase.query("SELECT COUNT(*) FROM quran_meal").use {
            it.moveToFirst(); it.getInt(0)
        })
        memDb.close()
        context.deleteDatabase(dbName)
    }

    // 12. FeatureTourCatalog v114 entries
    @Test
    fun featureTourCatalog_containsV114EntriesWithCorrectTargets() {
        val entries = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 113,
            currentVersionCode = 114,
            isFreshInstall = false
        )
        assertEquals(13, entries.size)
        val targets = entries.map { it.targetScreen }.toSet()
        assertTrue(targets.contains(FeatureTourTargetScreen.DISCOVER))
        assertTrue(targets.contains(FeatureTourTargetScreen.QURAN_AUDIO))
        assertTrue(targets.contains(FeatureTourTargetScreen.QURAN_MEAL))
        assertTrue(targets.contains(FeatureTourTargetScreen.HATIM_PLAN))
        assertTrue(targets.contains(FeatureTourTargetScreen.QURAN_DUAS))
        assertTrue(targets.contains(FeatureTourTargetScreen.DAY_TIMELINE))
        assertTrue(targets.contains(FeatureTourTargetScreen.EXTRA_CITIES))
        assertTrue(targets.contains(FeatureTourTargetScreen.SETTINGS))
        assertTrue(targets.contains(FeatureTourTargetScreen.BADGES))
        assertTrue(targets.contains(FeatureTourTargetScreen.WEEKLY_SUMMARY))
    }

    private fun buildFakeMealJson(surahAyahCounts: List<Pair<Int, Int>>): String {
        val surahsArr = JSONArray()
        for ((surahNum, ayahCount) in surahAyahCounts) {
            val ayahsArr = JSONArray()
            for (a in 1..ayahCount) {
                ayahsArr.put(
                    JSONObject().apply {
                        put("numberInSurah", a)
                        put("text", "Örnek meal metni $surahNum:$a")
                    }
                )
            }
            surahsArr.put(
                JSONObject().apply {
                    put("number", surahNum)
                    put("ayahs", ayahsArr)
                }
            )
        }
        return JSONObject().apply {
            put("code", 200)
            put("data", JSONObject().apply { put("surahs", surahsArr) })
        }.toString()
    }
}
