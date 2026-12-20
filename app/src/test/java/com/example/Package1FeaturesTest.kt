package com.example

import com.example.data.local.FeatureTourCatalog
import com.example.data.local.FeatureTourTargetScreen
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.RamadanCountdownTarget
import com.example.data.local.RamadanHelper
import com.example.data.local.TesbihatCatalog
import com.example.data.local.TesbihatProgressState
import com.example.data.local.entity.PrayerDayEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Package1FeaturesTest {

    private fun sampleDay(
        date: String,
        fajr: String = "06:15",
        sunrise: String = "07:45",
        dhuhr: String = "13:15",
        asr: String = "16:10",
        maghrib: String = "18:45",
        isha: String = "20:05"
    ) = PrayerDayEntity(
        date = date,
        fajr = fajr,
        sunrise = sunrise,
        dhuhr = dhuhr,
        asr = asr,
        maghrib = maghrib,
        isha = isha,
        city = "İstanbul",
        district = "İstanbul",
        hijriDate = "1 Ramazan 1448",
        diyanetId = "9541",
        calculationMethod = "Diyanet İşleri Başkanlığı",
        timestamp = 0L
    )

    @Test
    fun ramadan2027DateRangeDetection_matchesOfficialStartAndEnd() {
        val start = LocalDate.of(2027, 2, 8)
        val mid = LocalDate.of(2027, 2, 20)
        val last = LocalDate.of(2027, 3, 8)
        val bayram1 = LocalDate.of(2027, 3, 9)
        val before = LocalDate.of(2027, 2, 1)

        val statusStart = RamadanHelper.resolveStatus(start)
        assertTrue(statusStart.isRamadanActive)
        assertEquals(start, statusStart.currentPeriod?.startDate)
        assertEquals(last, statusStart.currentPeriod?.endDate)
        assertEquals(29, statusStart.totalDays)
        assertEquals(1, statusStart.dayOfRamadan)
        assertEquals(29, statusStart.daysRemaining)

        val statusMid = RamadanHelper.resolveStatus(mid)
        assertTrue(statusMid.isRamadanActive)
        assertEquals(13, statusMid.dayOfRamadan)
        assertEquals(17, statusMid.daysRemaining)

        val statusLast = RamadanHelper.resolveStatus(last)
        assertTrue(statusLast.isRamadanActive)
        assertEquals(29, statusLast.dayOfRamadan)
        assertEquals(1, statusLast.daysRemaining)

        val statusBayram = RamadanHelper.resolveStatus(bayram1)
        assertFalse(statusBayram.isRamadanActive)
        assertNotNull(statusBayram.daysUntilNextRamadan)

        val statusBefore = RamadanHelper.resolveStatus(before)
        assertFalse(statusBefore.isRamadanActive)
        assertEquals(7L, statusBefore.daysUntilNextRamadan)
    }

    @Test
    fun ramadanCountdown_switchesBetweenIftarAndSahur() {
        val today = sampleDay(date = "2027-02-10", fajr = "06:10", maghrib = "18:30")

        val beforeImsak = RamadanHelper.computeCountdown(
            now = LocalDateTime.of(2027, 2, 10, 5, 10),
            todayEntity = today
        )
        assertEquals(RamadanCountdownTarget.SAHUR, beforeImsak?.target)
        assertEquals("Sahura (imsaka) kalan", beforeImsak?.label)
        assertEquals(3600L, beforeImsak?.remainingSeconds)

        val duringFast = RamadanHelper.computeCountdown(
            now = LocalDateTime.of(2027, 2, 10, 17, 30),
            todayEntity = today
        )
        assertEquals(RamadanCountdownTarget.IFTAR, duringFast?.target)
        assertEquals("İftara kalan", duringFast?.label)
        assertEquals(3600L, duringFast?.remainingSeconds)

        val afterIftar = RamadanHelper.computeCountdown(
            now = LocalDateTime.of(2027, 2, 10, 20, 0),
            todayEntity = today,
            tomorrowEntity = sampleDay(date = "2027-02-11", fajr = "06:08", maghrib = "18:31")
        )
        assertEquals(RamadanCountdownTarget.SAHUR, afterIftar?.target)
        assertEquals("06:08", afterIftar?.targetTimeText)
    }

    @Test
    fun sahurAndIftarAlarmTimes_areCalculatedCorrectly() {
        val zone = ZoneId.of("Europe/Istanbul")
        val days = mapOf(
            "2027-02-08" to sampleDay("2027-02-08", fajr = "06:15", maghrib = "18:30"),
            "2027-02-09" to sampleDay("2027-02-09", fajr = "06:14", maghrib = "18:31")
        )
        val now = LocalDateTime.of(2027, 2, 8, 4, 0).atZone(zone).toInstant().toEpochMilli()

        val sahurMs = RamadanHelper.computeNextSahurTriggerMillis(
            nowMillis = now,
            daysByIso = days,
            minutesBefore = 45,
            zoneId = zone
        )
        assertNotNull(sahurMs)
        val sahurTime = Instant.ofEpochMilli(sahurMs!!).atZone(zone).toLocalDateTime()
        assertEquals(LocalDateTime.of(2027, 2, 8, 5, 30), sahurTime)

        val iftarMs = RamadanHelper.computeNextIftarTriggerMillis(
            nowMillis = now,
            daysByIso = days,
            zoneId = zone
        )
        assertNotNull(iftarMs)
        val iftarTime = Instant.ofEpochMilli(iftarMs!!).atZone(zone).toLocalDateTime()
        assertEquals(LocalDateTime.of(2027, 2, 8, 18, 30), iftarTime)

        // Sahur saati geçtikten sonra ertesi güne planlanır
        val afterSahur = LocalDateTime.of(2027, 2, 8, 5, 45).atZone(zone).toInstant().toEpochMilli()
        val nextSahurMs = RamadanHelper.computeNextSahurTriggerMillis(
            nowMillis = afterSahur,
            daysByIso = days,
            minutesBefore = 45,
            zoneId = zone
        )
        val nextSahurTime = Instant.ofEpochMilli(nextSahurMs!!).atZone(zone).toLocalDateTime()
        assertEquals(LocalDateTime.of(2027, 2, 9, 5, 29), nextSahurTime)
    }

    @Test
    fun fridayAndThursdayKehfReminderTimes_areCalculatedCorrectly() {
        val zone = ZoneId.of("Europe/Istanbul")
        // 2027-02-11 = Perşembe, 2027-02-12 = Cuma
        val days = mapOf(
            "2027-02-11" to sampleDay("2027-02-11", dhuhr = "13:15", maghrib = "18:35"),
            "2027-02-12" to sampleDay("2027-02-12", dhuhr = "13:16", maghrib = "18:36")
        )
        val now = LocalDateTime.of(2027, 2, 10, 12, 0).atZone(zone).toInstant().toEpochMilli()

        val fridayMs = RamadanHelper.computeNextFridayJumuahTriggerMillis(
            nowMillis = now,
            daysByIso = days,
            minutesBefore = 30,
            zoneId = zone
        )
        assertNotNull(fridayMs)
        assertEquals(
            LocalDateTime.of(2027, 2, 12, 12, 46),
            Instant.ofEpochMilli(fridayMs!!).atZone(zone).toLocalDateTime()
        )

        val kehfMs = RamadanHelper.computeNextThursdayKehfTriggerMillis(
            nowMillis = now,
            daysByIso = days,
            delayMinutes = 15,
            zoneId = zone
        )
        assertNotNull(kehfMs)
        assertEquals(
            LocalDateTime.of(2027, 2, 11, 18, 50),
            Instant.ofEpochMilli(kehfMs!!).atZone(zone).toLocalDateTime()
        )
    }

    @Test
    fun kehfStartPage_isResolvedDynamicallyFromQuranCatalogAndMapsToMushafPageContaining18_1() {
        val kehfCatalogPage = QuranCatalog.surahs.first { it.number == 18 }.startPage
        val resolvedMushafPage = RamadanHelper.resolveKehfStartMushafPage()

        assertEquals(QuranPdfPageMapper.pdfIndexToMushafPage(kehfCatalogPage), resolvedMushafPage)
        assertEquals(kehfCatalogPage, QuranPdfPageMapper.mushafPageToPdfIndex(resolvedMushafPage))
        assertTrue(
            "Resolved mushafPage=$resolvedMushafPage should contain Surah 18 Ayah 1",
            QuranPdfPageMapper.ayahRangeForMushafPage(resolvedMushafPage).contains(18, 1)
        )
    }

    @Test
    fun tesbihatProgressState_autoAdvancesAndCompletesAndResets() {
        var state = TesbihatProgressState()
        assertEquals(8, state.totalSteps)
        assertEquals("istigfar", state.currentStep?.id)

        // Estağfirullah x3
        state = state.incrementCount()
        assertEquals(0, state.currentStepIndex)
        assertEquals(1, state.currentCount)
        state = state.incrementCount()
        assertEquals(2, state.currentCount)
        state = state.incrementCount()
        // 3. dokunuşta otomatik ilerler -> Allahümme entesselam
        assertEquals(1, state.currentStepIndex)
        assertEquals("allahumme_entesselam", state.currentStep?.id)
        assertEquals(0, state.currentCount)

        // Allahümme entesselam (1) -> Âyetel Kürsî (1) -> Sübhanallah (33)
        state = state.advanceToNextStep().advanceToNextStep()
        assertEquals("subhanallah", state.currentStep?.id)
        repeat(33) { state = state.incrementCount() }
        assertEquals("elhamdulillah", state.currentStep?.id)

        repeat(33) { state = state.incrementCount() }
        assertEquals("allahu_ekber", state.currentStep?.id)

        repeat(33) { state = state.incrementCount() }
        assertEquals("tevhid_duasi", state.currentStep?.id)

        state = state.advanceToNextStep()
        assertEquals("namaz_duasi", state.currentStep?.id)
        assertFalse(state.isCompleted)

        state = state.advanceToNextStep()
        assertTrue(state.isCompleted)
        assertEquals(1f, state.overallFraction, 0.001f)

        val reset = state.reset()
        assertFalse(reset.isCompleted)
        assertEquals(0, reset.currentStepIndex)
        assertEquals(0, reset.currentCount)
        assertEquals(TesbihatCatalog.steps.first().id, reset.currentStep?.id)
    }

    @Test
    fun featureTourCatalog_v107EntriesReturnedOnUpgradeFrom106() {
        val entries = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 106,
            currentVersionCode = 107,
            isFreshInstall = false
        )
        assertEquals(6, entries.size)
        assertTrue(entries.any { it.targetScreen == FeatureTourTargetScreen.IMSAKIYE })
        assertTrue(entries.any { it.targetScreen == FeatureTourTargetScreen.SETTINGS && it.targetKey == FeatureTourCatalog.ANCHOR_FRIDAY_REMINDER })
        assertTrue(entries.any { it.targetScreen == FeatureTourTargetScreen.TESBIHAT })
        assertTrue(entries.any { it.targetScreen == FeatureTourTargetScreen.KAZA_NAMAZI })
        assertTrue(entries.any { it.targetScreen == FeatureTourTargetScreen.ESMAUL_HUSNA })
        assertTrue(entries.any { it.targetScreen == FeatureTourTargetScreen.PRAYER_STATS })
    }
}
