package com.example

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.media3.common.Player
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.WeeklySummaryScheduler
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupParseResult
import com.example.data.backup.RestoreMode
import com.example.data.local.AppDatabase
import com.example.data.local.BadgeCatalog
import com.example.data.local.BadgeLogic
import com.example.data.local.BadgeManager
import com.example.data.local.BadgeMetrics
import com.example.data.local.DiscoverCatalog
import com.example.data.local.DiscoverTarget
import com.example.data.local.EsmaulHusnaPreferences
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.FeatureTourTargetScreen
import com.example.data.local.HomeCardId
import com.example.data.local.HomeCardPreferences
import com.example.data.local.HomeGreetingLogic
import com.example.data.local.KazaStatsPreferences
import com.example.data.local.QuranAudioPosition
import com.example.data.local.QuranReadingTracker
import com.example.data.local.QuranRepeatMode
import com.example.data.local.QuranSleepTimerOption
import com.example.data.local.WeeklySummaryLogic
import com.example.data.local.WeeklySummaryPreferences
import com.example.data.local.ZikirDailyTracker
import com.example.data.local.entity.PrayerTrackingEntity
import com.example.service.QuranAudioController
import com.example.service.QuranAudioPlaybackLogic
import com.example.service.QuranAudioUiState
import com.example.ui.theme.AppColorTheme
import com.example.ui.theme.ThemeColorContrast
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.buildStaticColorScheme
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeaturePackage3A1014Test {

    // --- Ö) Kur'an Ses Servisi 4 Hata Düzeltmesi ---

    @Test
    fun quranAudio_repeatAyah_disablesRepeatDuringBasmalaAndReEnablesOnAyah() {
        assertEquals(
            Player.REPEAT_MODE_OFF,
            QuranAudioPlaybackLogic.resolveExoRepeatMode(QuranRepeatMode.AYAH, isBasmala = true)
        )
        assertEquals(
            Player.REPEAT_MODE_ONE,
            QuranAudioPlaybackLogic.resolveExoRepeatMode(QuranRepeatMode.AYAH, isBasmala = false)
        )
        assertEquals(
            Player.REPEAT_MODE_ALL,
            QuranAudioPlaybackLogic.resolveExoRepeatMode(QuranRepeatMode.SURAH, isBasmala = true)
        )
        assertEquals(
            Player.REPEAT_MODE_OFF,
            QuranAudioPlaybackLogic.resolveExoRepeatMode(QuranRepeatMode.OFF, isBasmala = false)
        )
    }

    @Test
    fun quranAudio_endOfSurahSleepTimer_stopsOnAutoWrapFromLastAyahButIgnoresManualSeek() {
        // Fatiha 7 ayet; Sure tekrarında 7. ayetten başa REASON_AUTO ile dönünce durmalı
        assertTrue(
            QuranAudioPlaybackLogic.shouldStopAtEndOfSurahTransition(
                sleepTimerOption = QuranSleepTimerOption.END_OF_SURAH,
                previousSurah = 1,
                previousAyah = 7,
                wasBasmala = false,
                newPosition = QuranAudioPosition(surahNumber = 1, ayahNumber = 1, isBasmala = false),
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isManualSeek = false
            )
        )
        // Bakara 286 ayet; son ayetten besmeleye REASON_AUTO ile dönüş de sure sonudur
        assertTrue(
            QuranAudioPlaybackLogic.shouldStopAtEndOfSurahTransition(
                sleepTimerOption = QuranSleepTimerOption.END_OF_SURAH,
                previousSurah = 2,
                previousAyah = 286,
                wasBasmala = false,
                newPosition = QuranAudioPosition(surahNumber = 2, ayahNumber = 0, isBasmala = true),
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isManualSeek = false
            )
        )
        // Kullanıcı elle sonraki/önceki ayete geçtiyse durmamalı
        assertFalse(
            QuranAudioPlaybackLogic.shouldStopAtEndOfSurahTransition(
                sleepTimerOption = QuranSleepTimerOption.END_OF_SURAH,
                previousSurah = 1,
                previousAyah = 7,
                wasBasmala = false,
                newPosition = QuranAudioPosition(surahNumber = 1, ayahNumber = 1, isBasmala = false),
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isManualSeek = true
            )
        )
        // Ara ayetlerde durmamalı
        assertFalse(
            QuranAudioPlaybackLogic.shouldStopAtEndOfSurahTransition(
                sleepTimerOption = QuranSleepTimerOption.END_OF_SURAH,
                previousSurah = 2,
                previousAyah = 5,
                wasBasmala = false,
                newPosition = QuranAudioPosition(surahNumber = 2, ayahNumber = 6, isBasmala = false),
                reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                isManualSeek = false
            )
        )
    }

    @Test
    fun quranAudioController_forwardsPrePlaybackSpeedRepeatAndSleepTimerArgs() {
        val preConfiguredState = QuranAudioUiState(
            hasActiveSession = false,
            repeatMode = QuranRepeatMode.SURAH,
            playbackSpeed = 1.5f,
            sleepTimerOption = QuranSleepTimerOption.MIN_30
        )
        val args = QuranAudioController.buildPlayCommandArgs(
            surahNumber = 36,
            ayahNumber = 1,
            reciterId = null,
            autoPlay = true,
            uiState = preConfiguredState
        )
        assertEquals(36, args.getInt(QuranAudioController.EXTRA_SURAH))
        assertEquals(1, args.getInt(QuranAudioController.EXTRA_AYAH))
        assertEquals(QuranRepeatMode.SURAH.name, args.getString(QuranAudioController.EXTRA_REPEAT_MODE))
        assertEquals(1.5f, args.getFloat(QuranAudioController.EXTRA_PLAYBACK_SPEED), 0.001f)
        assertEquals(
            QuranSleepTimerOption.MIN_30.name,
            args.getString(QuranAudioController.EXTRA_SLEEP_TIMER)
        )
    }

    // --- A) 6 Renk Teması, AMOLED Siyah ve WCAG Kontrast ---

    @Test
    fun colorThemes_allSixPassWcagAaContrastInLightDarkAndAmoled() {
        val configs = listOf(
            Triple(false, false, "Light"),
            Triple(true, false, "Dark"),
            Triple(true, true, "AMOLED Dark")
        )
        AppColorTheme.entries.forEach { theme ->
            configs.forEach { (dark, amoled, modeLabel) ->
                val scheme = buildStaticColorScheme(
                    theme = theme,
                    darkTheme = dark,
                    amoledBlack = amoled
                )
                if (dark && amoled) {
                    assertEquals("${theme.name} AMOLED background", Color(0xFF000000), scheme.background)
                    assertEquals("${theme.name} AMOLED surface", Color(0xFF000000), scheme.surface)
                    assertEquals("${theme.name} AMOLED lowest", Color(0xFF000000), scheme.surfaceContainerLowest)
                }

                val pairs = listOf(
                    "onBackground/background" to (scheme.onBackground to scheme.background),
                    "onSurface/surface" to (scheme.onSurface to scheme.surface),
                    "onSurfaceVariant/surface" to (scheme.onSurfaceVariant to scheme.surface),
                    "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
                    "onPrimaryContainer/primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                    "onSecondaryContainer/secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                    "onTertiaryContainer/tertiaryContainer" to (scheme.onTertiaryContainer to scheme.tertiaryContainer)
                )
                pairs.forEach { (pairName, colors) ->
                    val ratio = ThemeColorContrast.contrastRatio(colors.first, colors.second)
                    assertTrue(
                        "${theme.name} $modeLabel $pairName kontrastı >= 4.5 olmalıydı (gerçek: $ratio)",
                        ratio >= 4.5
                    )
                }
            }
        }
    }

    @Test
    fun themePreferences_persistsColorThemeAndAmoledBlack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ThemePreferences.selectColorTheme(context, AppColorTheme.TURQUOISE)
        ThemePreferences.setThemeMode(context, ThemeMode.DARK)
        ThemePreferences.setAmoledBlackEnabled(context, true)

        ThemePreferences.reload(context)
        val restored = ThemePreferences.settings.value
        assertEquals(AppColorTheme.TURQUOISE, restored.colorTheme)
        assertFalse(restored.dynamicColorEnabled)
        assertEquals(ThemeMode.DARK, restored.themeMode)
        assertTrue(restored.amoledBlackEnabled)
    }

    // --- B) Ana Ekran Selamlama, Günlük Sayaçlar ve İsteğe Bağlı Bugün Kartı ---

    @Test
    fun homeGreeting_returnsExpectedTurkishGreetingAcrossAllHours() {
        assertEquals("Hayırlı sabahlar", HomeGreetingLogic.greetingForTime(LocalTime.of(6, 15)))
        assertEquals("Hayırlı günler", HomeGreetingLogic.greetingForTime(LocalTime.of(13, 30)))
        assertEquals("Hayırlı akşamlar", HomeGreetingLogic.greetingForTime(LocalTime.of(19, 0)))
        assertEquals("Hayırlı geceler", HomeGreetingLogic.greetingForTime(LocalTime.of(23, 45)))
        assertEquals("Hayırlı geceler", HomeGreetingLogic.greetingForTime(LocalTime.of(3, 10)))
    }

    @Test
    fun dailyTrackers_accumulateZikirAndQuranPagesWithoutDoubleCountingSamePageSameDay() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val day1 = LocalDate.of(2026, 6, 1)
        val day2 = LocalDate.of(2026, 6, 2)

        context.getSharedPreferences(ZikirDailyTracker.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(QuranReadingTracker.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()

        ZikirDailyTracker.recordIncrement(context, 33, day1)
        ZikirDailyTracker.recordIncrement(context, 10, day1)
        ZikirDailyTracker.recordIncrement(context, 50, day2)
        assertEquals(43, ZikirDailyTracker.getCountForDate(context, day1))
        assertEquals(50, ZikirDailyTracker.getCountForDate(context, day2))
        assertEquals(93, ZikirDailyTracker.getCountInRange(context, day1, day2))

        QuranReadingTracker.recordPageChanged(context, 1, day1)
        QuranReadingTracker.recordPageChanged(context, 1, day1) // aynı sayfa aynı gün tekrar sayılmaz
        QuranReadingTracker.recordPageChanged(context, 2, day1)
        QuranReadingTracker.recordPageChanged(context, 1, day2) // yeni günde yeniden sayılır
        assertEquals(3, QuranReadingTracker.getPagesCountInRange(context, day1, day2, today = day2))
        assertEquals(3, QuranReadingTracker.getTotalPagesRead(context))
    }

    @Test
    fun todaySummaryCard_isVisibleByDefaultAndCanBeHidden() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("home_cards_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        HomeCardPreferences.reload(context)
        val config = HomeCardPreferences.config.value
        assertFalse(HomeCardId.TODAY_SUMMARY in config.hiddenIds)
        assertTrue(HomeCardId.TODAY_SUMMARY in config.order)

        HomeCardPreferences.setCardVisible(context, HomeCardId.TODAY_SUMMARY, false)
        assertTrue(HomeCardPreferences.config.value.hiddenIds.contains(HomeCardId.TODAY_SUMMARY))
    }

    // --- C) Rozetler & Haftalık Özet ---

    @Test
    fun badgeLogic_evaluatesAll11MilestonesAndConsolidatedHistoricalBatch() {
        assertEquals(11, BadgeCatalog.allBadges.size)

        val metrics = BadgeMetrics(
            longestPrayerStreak = 32,
            perfectPrayerDaysCount = 35,
            completedHatimCount = 1,
            quranPagesReadTotal = 140,
            totalZikirCount = 1200,
            kazaPaidTotal = 52,
            esmaViewedCount = 99
        )
        val result = BadgeLogic.evaluate(metrics, previouslyUnlockedIds = emptySet())
        val expectedUnlocked = setOf(
            BadgeCatalog.ID_FIRST_PERFECT_DAY,
            BadgeCatalog.ID_STREAK_7,
            BadgeCatalog.ID_STREAK_30,
            BadgeCatalog.ID_FIRST_HATIM,
            BadgeCatalog.ID_QURAN_100,
            BadgeCatalog.ID_ZIKIR_1000,
            BadgeCatalog.ID_KAZA_50,
            BadgeCatalog.ID_ESMA_99
        )
        assertEquals(expectedUnlocked, result.qualifiedIds)
        assertEquals(expectedUnlocked.size, result.newlyUnlockedIds.size)
        assertFalse(BadgeCatalog.ID_STREAK_100 in result.qualifiedIds)
        assertFalse(BadgeCatalog.ID_QURAN_500 in result.qualifiedIds)
        assertFalse(BadgeCatalog.ID_ZIKIR_10000 in result.qualifiedIds)

        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(BadgeManager.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        val snap1 = BadgeManager.evaluateAndPersist(context, metrics)
        assertEquals(expectedUnlocked.size, snap1.unlockedCount)
        assertEquals(expectedUnlocked.size, snap1.pendingCelebrations.size)
        assertTrue(BadgeLogic.formatBatchCelebrationTitle(snap1.pendingCelebrations).contains("${expectedUnlocked.size}"))

        BadgeManager.markCelebrationSeen(context)
        val snap2 = BadgeManager.evaluateAndPersist(context, metrics)
        assertEquals(0, snap2.pendingCelebrations.size)
        assertEquals(expectedUnlocked.size, snap2.unlockedCount)
    }

    @Test
    fun kazaAndEsmaPreferences_trackIncrementAndUnique99Names() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(KazaStatsPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(EsmaulHusnaPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()

        KazaStatsPreferences.incrementPaid(context)
        KazaStatsPreferences.incrementPaid(context, 4)
        assertEquals(5, KazaStatsPreferences.getTotalPaid(context))

        (1..99).forEach { n -> EsmaulHusnaPreferences.recordViewed(context, n) }
        EsmaulHusnaPreferences.recordViewed(context, 50) // duplicate ignored
        EsmaulHusnaPreferences.recordViewed(context, 0)  // out of range ignored
        assertEquals(99, EsmaulHusnaPreferences.getViewedCount(context))
    }

    @Test
    fun weeklySummary_comparesLast7DaysAgainstPrevious7DaysAndCalculatesSundaySchedule() {
        val today = LocalDate.of(2026, 6, 14) // Pazar
        val currentWeekRecords = (0..6).map { offset ->
            val d = today.minusDays(offset.toLong())
            PrayerTrackingEntity(
                dateIso = d.toString(),
                fajrDone = true,
                dhuhrDone = true,
                asrDone = true,
                maghribDone = true,
                ishaDone = offset % 2 == 0
            )
        }
        val prevWeekRecords = (7..13).map { offset ->
            val d = today.minusDays(offset.toLong())
            PrayerTrackingEntity(
                dateIso = d.toString(),
                fajrDone = true,
                dhuhrDone = true
            )
        }
        val quranMap = mapOf(
            today.minusDays(1).toString() to 10,
            today.toString() to 12,
            today.minusDays(9).toString() to 8
        )
        val zikirMap = mapOf(
            today.toString() to 200,
            today.minusDays(10).toString() to 150
        )

        val report = WeeklySummaryLogic.buildSummary(
            records = currentWeekRecords + prevWeekRecords,
            quranDailyMap = quranMap,
            zikirDailyMap = zikirMap,
            today = today
        )

        assertEquals(32, report.prayerCompletedCurrent)
        assertEquals(91, report.prayerRateCurrent)
        assertEquals(14, report.prayerCompletedPrevious)
        assertEquals(40, report.prayerRatePrevious)
        assertEquals(51, report.prayerRateDelta)
        assertEquals(22, report.quranPagesCurrent)
        assertEquals(8, report.quranPagesPrevious)
        assertEquals(14, report.quranPagesDelta)
        assertEquals(200, report.zikirCountCurrent)
        assertEquals(150, report.zikirCountPrevious)
        assertEquals(50, report.zikirCountDelta)
        assertEquals(7, report.dailyPrayerBars.size)

        // Pazar 14:00 -> aynı Pazar 20:00
        val zone = ZoneId.of("Europe/Istanbul")
        val sundayAfternoonMs = LocalDateTime.of(2026, 6, 14, 14, 0).atZone(zone).toInstant().toEpochMilli()
        val expectedSameEveningMs = LocalDateTime.of(2026, 6, 14, 20, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedSameEveningMs, WeeklySummaryLogic.computeNextSundayEveningTriggerMillis(sundayAfternoonMs, zone))

        // Pazar 21:00 -> gelecek Pazar (21 Haziran) 20:00
        val sundayNightMs = LocalDateTime.of(2026, 6, 14, 21, 0).atZone(zone).toInstant().toEpochMilli()
        val expectedNextSundayMs = LocalDateTime.of(2026, 6, 21, 20, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedNextSundayMs, WeeklySummaryLogic.computeNextSundayEveningTriggerMillis(sundayNightMs, zone))
    }

    @Test
    fun weeklySummaryNotification_defaultsOffAndReschedulesWhenEnabled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(WeeklySummaryPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()

        assertFalse(WeeklySummaryPreferences.isNotificationEnabled(context))
        assertNull(WeeklySummaryScheduler.syncSchedule(context))

        WeeklySummaryPreferences.setNotificationEnabled(context, true)
        assertTrue(WeeklySummaryPreferences.isNotificationEnabled(context))
        val scheduled = WeeklySummaryScheduler.syncSchedule(context, Instant.parse("2026-06-14T10:00:00Z").toEpochMilli())
        assertNotNull(scheduled)
    }

    @Test
    fun discoverFeatureTourAndBackup_includeBadgesAndWeeklySummary() = runBlocking {
        val targets = DiscoverCatalog.items.map { it.target }.toSet()
        assertTrue(DiscoverTarget.BADGES in targets)
        assertTrue(DiscoverTarget.WEEKLY_SUMMARY in targets)

        val v114Entries = FeatureTourCatalog.entries.filter { it.versionCode == 114 }
        val v114Targets = v114Entries.map { it.targetScreen }.toSet()
        assertTrue(FeatureTourTargetScreen.BADGES in v114Targets)
        assertTrue(FeatureTourTargetScreen.WEEKLY_SUMMARY in v114Targets)
        assertTrue(v114Entries.any { it.id == "color_themes_v114" })
        assertTrue(v114Entries.any { it.id == "today_summary_card_v114" })

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            KazaStatsPreferences.incrementPaid(context, 7)
            EsmaulHusnaPreferences.recordViewed(context, 12)
            WeeklySummaryPreferences.setNotificationEnabled(context, true)

            val json = BackupManager.exportToJson(context, db)
            KazaStatsPreferences.incrementPaid(context, 0)
            context.getSharedPreferences(KazaStatsPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
            context.getSharedPreferences(EsmaulHusnaPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
            context.getSharedPreferences(WeeklySummaryPreferences.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()

            val parsed = BackupManager.parseAndValidate(json)
            assertTrue(parsed is BackupParseResult.Valid)
            BackupManager.restoreFromJson(
                context = context,
                rawJson = json,
                mode = RestoreMode.OVERWRITE,
                db = db,
                rescheduleAfterRestore = false
            )
            assertEquals(7, KazaStatsPreferences.getTotalPaid(context))
            assertTrue(12 in EsmaulHusnaPreferences.getViewedNumbers(context))
            assertTrue(WeeklySummaryPreferences.isNotificationEnabled(context))
        } finally {
            db.close()
        }
    }
}
