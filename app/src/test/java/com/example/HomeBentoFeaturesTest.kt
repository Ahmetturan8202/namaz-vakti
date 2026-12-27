package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DailyVerseCatalog
import com.example.data.local.DailyVerseRepository
import com.example.data.local.HomeCardId
import com.example.data.local.HomeCardPreferences
import com.example.data.local.PrayerTrackingLogic
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranReadingTracker
import com.example.data.local.entity.DailyVerseCacheEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.PrayerTrackingEntity
import com.example.data.model.ReligiousCategory
import com.example.data.model.ReligiousDay
import com.example.data.repository.PrayerRepository
import com.example.ui.components.formatReligiousCountdownBig
import kotlinx.coroutines.runBlocking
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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeBentoFeaturesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(QuranReadingTracker.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        HomeCardPreferences.resetToDefault(context)
    }

    // --- 1. Namaz Takibi: gece yarısı sıfırlama, vakit girişi ve seri (streak) ---

    @Test
    fun prayerTracking_midnightResetAndEnteredTimeGating() {
        val sampleDay = PrayerDayEntity(
            date = "2026-12-20",
            hijriDate = "10 Receb 1448",
            fajr = "06:30",
            sunrise = "08:05",
            dhuhr = "13:05",
            asr = "15:35",
            maghrib = "17:45",
            isha = "19:10",
            city = "İstanbul",
            district = "İstanbul"
        )

        val yesterdayRecord = PrayerTrackingEntity(
            dateIso = "2026-12-19",
            fajrDone = true,
            dhuhrDone = true,
            asrDone = true,
            maghribDone = true,
            ishaDone = true
        )

        // Yeni gün başladığında bugünün kaydı null => tüm vakitler işaretsiz (sıfırlanmış)
        val morningSlots = PrayerTrackingLogic.buildSlotsForDay(
            dayEntity = sampleDay,
            tracking = null,
            nowTime = LocalTime.of(14, 0)
        )
        assertEquals(5, morningSlots.size)
        assertTrue(morningSlots[0].isEntered) // Sabah 06:30 <= 14:00
        assertTrue(morningSlots[1].isEntered) // Öğle 13:05 <= 14:00
        assertFalse(morningSlots[2].isEntered) // İkindi 15:35 > 14:00 (soluk ve pasif)
        assertFalse(morningSlots[3].isEntered) // Akşam 17:45 > 14:00
        assertFalse(morningSlots[4].isEntered) // Yatsı 19:10 > 14:00
        assertTrue(morningSlots.none { it.isDone })
        assertEquals(5, yesterdayRecord.completedCount())
    }

    @Test
    fun prayerTracking_streakCalculationAnd7DayChart() {
        val today = LocalDate.of(2026, 12, 20)
        fun fullDay(d: LocalDate) = PrayerTrackingEntity(
            dateIso = d.toString(),
            fajrDone = true,
            dhuhrDone = true,
            asrDone = true,
            maghribDone = true,
            ishaDone = true
        )

        // Dün ve önceki 2 gün 5/5 tamamlanmış, bugün henüz tamamlanmamış -> seri 3 gün korunur
        val recordsPreserved = listOf(
            fullDay(today.minusDays(1)),
            fullDay(today.minusDays(2)),
            fullDay(today.minusDays(3)),
            PrayerTrackingEntity(dateIso = today.toString(), fajrDone = true, dhuhrDone = true)
        )
        assertEquals(3, PrayerTrackingLogic.calculateStreak(recordsPreserved, today))

        // Bugün de 5/5 tamamlandığında seri 4 güne çıkar
        val recordsWithToday = recordsPreserved.filterNot { it.dateIso == today.toString() } + fullDay(today)
        assertEquals(4, PrayerTrackingLogic.calculateStreak(recordsWithToday, today))

        // Dün eksik kaldıysa (4/5), bugün 0 ise seri kırılır (0)
        val broken = listOf(
            PrayerTrackingEntity(
                dateIso = today.minusDays(1).toString(),
                fajrDone = true, dhuhrDone = true, asrDone = true, maghribDone = true, ishaDone = false
            ),
            fullDay(today.minusDays(2))
        )
        assertEquals(0, PrayerTrackingLogic.calculateStreak(broken, today))

        // 7 günlük grafik doğrulaması
        val chart = PrayerTrackingLogic.buildLast7DaysChart(recordsWithToday, today)
        assertEquals(7, chart.size)
        assertTrue(chart.last().isToday)
        assertEquals(5, chart.last().completedCount)
        assertEquals(5, chart[5].completedCount)
        assertEquals(0, chart.first().completedCount)
    }

    // --- 2. Günün Ayeti: deterministik seçim, Mushaf sayfa eşlemesi ve meal cache ---

    @Test
    fun dailyVerse_deterministicSelectionAndValidMushafPageMapping() {
        val d1 = LocalDate.of(2026, 12, 20)
        val d2 = LocalDate.of(2026, 12, 21)

        val v1First = DailyVerseCatalog.selectVerseForDate(d1)
        val v1Second = DailyVerseCatalog.selectVerseForDate(d1)
        val v2 = DailyVerseCatalog.selectVerseForDate(d2)

        assertEquals(v1First, v1Second)
        assertNotEquals(v1First.verseKey, v2.verseKey)

        // Tüm katalogdaki ayetler geçerli Mushaf sayfasına (0..604) çözülmeli
        DailyVerseCatalog.ENTRIES.forEach { spec ->
            val page = DailyVerseCatalog.findMushafPageForAyah(spec.surahNumber, spec.ayahNumber)
            assertTrue(
                "Invalid mushaf page $page for ${spec.verseKey}",
                page in QuranPdfPageMapper.MIN_MUSHAF_PAGE..QuranPdfPageMapper.TOTAL_MUSHAF_PAGES
            )
            assertTrue(
                "Page $page range does not contain ${spec.verseKey}",
                QuranPdfPageMapper.ayahRangeForMushafPage(page).contains(spec.surahNumber, spec.ayahNumber)
            )
        }
    }

    @Test
    fun dailyVerse_parsesDiyanetJsonAndUsesOfflineRoomCache() = runBlocking {
        val validJson = """
            {"code":200,"status":"OK","data":{"number":1,"text":"Hamd, Alemlerin Rabbi Allah'a mahsustur."}}
        """.trimIndent()
        assertEquals("Hamd, Alemlerin Rabbi Allah'a mahsustur.", DailyVerseRepository.parseDiyanetMealResponse(validJson))
        assertNull(DailyVerseRepository.parseDiyanetMealResponse("""{"code":404}"""))

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val targetDate = LocalDate.of(2026, 12, 20)
            val spec = DailyVerseCatalog.selectVerseForDate(targetDate)
            val offlineRepo = DailyVerseRepository(
                quranDao = db.quranDao(),
                dailyVerseDao = db.dailyVerseDao(),
                allowNetwork = false
            )

            // Çevrimdışı ve önbelleksiz iken: Arapça yedek metin gelir, Türkçe meal null döner
            val offlineUncached = offlineRepo.getVerseForDate(targetDate)
            assertEquals(spec.fallbackArabic, offlineUncached.arabicText)
            assertNull(offlineUncached.turkishMeal)

            // Önbelleğe Türkçe meal yazılınca çevrimdışı modda da Room'dan okur
            db.dailyVerseDao().upsert(
                DailyVerseCacheEntity(
                    verseKey = spec.verseKey,
                    surahNumber = spec.surahNumber,
                    ayahNumber = spec.ayahNumber,
                    mushafPage = spec.mushafPage,
                    arabicText = "Arapça Önbellek",
                    turkishMeal = "Türkçe Meal Önbellek",
                    updatedAt = 1L
                )
            )
            val offlineCached = offlineRepo.getVerseForDate(targetDate)
            assertEquals("Arapça Önbellek", offlineCached.arabicText)
            assertEquals("Türkçe Meal Önbellek", offlineCached.turkishMeal)
        } finally {
            db.close()
        }
    }

    // --- 3. Kur'an günlük okuma sayacı, Dini günler geri sayımı ve Kart Tercihleri ---

    @Test
    fun quranReadingTracker_incrementsDistinctPagesAndResetsOnNewDay() {
        val day1 = LocalDate.of(2026, 12, 20)
        val day2 = LocalDate.of(2026, 12, 21)

        val initial = QuranReadingTracker.readProgress(context, day1)
        assertEquals(5, initial.dailyGoal)
        assertEquals(0, initial.pagesReadToday)

        QuranReadingTracker.recordPageChanged(context, 1, day1)
        QuranReadingTracker.recordPageChanged(context, 2, day1)
        val afterRepeated = QuranReadingTracker.recordPageChanged(context, 1, day1)
        assertEquals(2, afterRepeated.pagesReadToday)

        val afterGoalChange = QuranReadingTracker.setDailyGoal(context, 10, day1)
        assertEquals(10, afterGoalChange.dailyGoal)
        assertEquals(2, afterGoalChange.pagesReadToday)

        // Yeni gün başladığında günlük sayfa sayacı sıfırlanır, hedef korunur
        val nextDay = QuranReadingTracker.readProgress(context, day2)
        assertEquals(0, nextDay.pagesReadToday)
        assertEquals(10, nextDay.dailyGoal)
    }

    @Test
    fun religiousDaysCountdown_handlesMaghribEveningAndMultiDayFormat() {
        val kandil = ReligiousDay(
            id = "regaib_test",
            name = "Regaip Kandili",
            dateIso = "2026-12-20",
            hijriDate = "1 Receb 1448",
            category = ReligiousCategory.KANDIL,
            description = "",
            spiritualSignificance = "",
            recommendedWorship = "",
            isEveningStart = true
        )

        // Aynı gün akşam öncesi -> "Bu akşam"
        val sameDayBeforeMaghrib = LocalDateTime.of(2026, 12, 20, 14, 0)
        assertEquals("Bu akşam", formatReligiousCountdownBig(kandil, sameDayBeforeMaghrib, "17:45"))

        // 16 gün + ~4 saat önce -> "16 gün 4 saat"
        val futureKandil = kandil.copy(dateIso = "2027-01-05")
        val now = LocalDateTime.of(2026, 12, 20, 13, 30)
        val formatted = formatReligiousCountdownBig(futureKandil, now, "17:45")
        assertEquals("16 gün 4 saat", formatted)
    }

    @Test
    fun homeCardPreferences_defaultOrderToggleAndReorderPersist() {
        HomeCardPreferences.ensureInitialized(context)
        val defaultConfig = HomeCardPreferences.readConfig(context)
        assertEquals(
            listOf(
                HomeCardId.NEXT_PRAYER,
                HomeCardId.TODAY_SUMMARY,
                HomeCardId.PRAYER_TRACKING,
                HomeCardId.QURAN,
                HomeCardId.RELIGIOUS_DAYS,
                HomeCardId.QIBLA,
                HomeCardId.ZIKIR,
                HomeCardId.DAILY_VERSE,
                HomeCardId.ESMAUL_HUSNA,
                HomeCardId.DAY_TIMELINE,
                HomeCardId.MOSQUE_MODE
            ),
            defaultConfig.order
        )
        assertTrue(defaultConfig.isVisible(HomeCardId.TODAY_SUMMARY))
        assertFalse(defaultConfig.isVisible(HomeCardId.ESMAUL_HUSNA))
        assertFalse(defaultConfig.isVisible(HomeCardId.DAY_TIMELINE))
        assertEquals(9, defaultConfig.visibleOrderedCards().size)

        HomeCardPreferences.setCardVisible(context, HomeCardId.MOSQUE_MODE, false)
        val customOrder = listOf(HomeCardId.QURAN, HomeCardId.NEXT_PRAYER)
        HomeCardPreferences.setOrder(context, customOrder)

        val reloaded = HomeCardPreferences.readConfig(context)
        assertNotNull(reloaded)
        assertFalse(reloaded.isVisible(HomeCardId.MOSQUE_MODE))
        assertEquals(HomeCardId.QURAN, reloaded.order.first())
        assertEquals(11, reloaded.order.size)
        assertEquals(8, reloaded.visibleOrderedCards().size)
    }

    @Test
    fun offlineBanner_showsOnlyWhenDataMissingOrBelow7DaysAndOffline() {
        val validToday = PrayerDayEntity(
            date = "2026-12-20",
            hijriDate = "10 Receb 1448",
            fajr = "06:30",
            sunrise = "08:05",
            dhuhr = "13:05",
            asr = "15:35",
            maghrib = "17:45",
            isha = "19:10",
            city = "İstanbul",
            district = "İstanbul"
        )
        val invalidToday = validToday.copy(fajr = "00:00", maghrib = "00:00")

        // Bugün geçerli ve >= 7 gün varsa ağ olmasa da bant GÖSTERİLMEZ
        assertFalse(PrayerRepository.shouldShowOfflineBanner(validToday, 15, hasNetwork = false))
        assertFalse(PrayerRepository.shouldShowOfflineBanner(validToday, 7, hasNetwork = false))

        // 7 günden az kaldıysa ve ağ yoksa GÖSTERİLİR; ağ varsa gösterilmez
        assertTrue(PrayerRepository.shouldShowOfflineBanner(validToday, 6, hasNetwork = false))
        assertFalse(PrayerRepository.shouldShowOfflineBanner(validToday, 6, hasNetwork = true))

        // Bugünün verisi yoksa veya geçersizse ve ağ yoksa GÖSTERİLİR; ağ varsa gösterilmez
        assertTrue(PrayerRepository.shouldShowOfflineBanner(null, 0, hasNetwork = false))
        assertTrue(PrayerRepository.shouldShowOfflineBanner(invalidToday, 10, hasNetwork = false))
        assertFalse(PrayerRepository.shouldShowOfflineBanner(null, 0, hasNetwork = true))

        // Kur'an kartı sayfa 0 rozet kuralı
        assertEquals("Fâtiha", QuranPdfPageMapper.pageBadgeLabel(0))
        assertEquals("Sayfa 5 / 604", QuranPdfPageMapper.pageBadgeLabel(5))
    }
}
