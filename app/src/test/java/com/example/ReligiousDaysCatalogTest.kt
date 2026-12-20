package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ReligiousDaysCatalog
import com.example.data.model.ReligiousCategory
import com.example.data.model.ReligiousDay
import com.example.notification.ReligiousDayReminderManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReligiousDaysCatalogTest {

    @Test
    fun verifiedDiyanetDates2026And2027ArePreservedExactly() {
        val all = ReligiousDaysCatalog.getDaysThroughYear(2030)

        fun expect(name: String, dateIso: String, expectedDayOfWeek: String) {
            val match = all.firstOrNull { it.name == name && it.dateIso == dateIso }
            assertNotNull("Beklenen kayıt bulunamadı: $name ($dateIso)", match)
            assertEquals("$name haftanın günü uyuşmuyor", expectedDayOfWeek, match!!.dayOfWeek)
            assertFalse("$name resmi kayıt olmalı (tahmini değil)", match.isEstimated)
        }

        // 2026 doğrulanmış tarihler
        expect("Miraç Kandili", "2026-01-15", "Perşembe")
        expect("Berat Kandili", "2026-02-02", "Pazartesi")
        expect("Kadir Gecesi", "2026-03-16", "Pazartesi")
        expect("Mevlid Kandili", "2026-08-24", "Pazartesi")
        expect("Üç Ayların Başlangıcı", "2026-12-10", "Perşembe")
        expect("Regaip Kandili", "2026-12-10", "Perşembe")

        // 2027 doğrulanmış tarihler
        expect("Miraç Kandili", "2027-01-04", "Pazartesi")
        expect("Berat Kandili", "2027-01-22", "Cuma")
        expect("Kadir Gecesi", "2027-03-05", "Cuma")
        expect("Mevlid Kandili", "2027-08-13", "Cuma")
    }

    @Test
    fun december2026UcAylarAndRegaipAreSeparateRecords() {
        val dec10 = ReligiousDaysCatalog.getDaysForYear(2026)
            .filter { it.dateIso == "2026-12-10" }
        assertEquals(2, dec10.size)

        val ucAylar = dec10.firstOrNull { it.name == "Üç Ayların Başlangıcı" }
        val regaip = dec10.firstOrNull { it.name == "Regaip Kandili" }
        assertNotNull(ucAylar)
        assertNotNull(regaip)
        assertEquals(ReligiousCategory.MUBARAK_MONTH, ucAylar!!.category)
        assertEquals(ReligiousCategory.KANDIL, regaip!!.category)
        assertTrue(regaip.isEveningStart)
        assertFalse(ucAylar.isEveningStart)
    }

    @Test
    fun mevlidHijriDateShowsTwelfthNightFormat() {
        val days = ReligiousDaysCatalog.getDaysThroughYear(2030)
        val mevlid2026 = days.first { it.name == "Mevlid Kandili" && it.dateIso == "2026-08-24" }
        val mevlid2027 = days.first { it.name == "Mevlid Kandili" && it.dateIso == "2027-08-13" }
        assertEquals("Rebiülevvel 1448 - 12. gece", mevlid2026.hijriDate)
        assertEquals("Rebiülevvel 1449 - 12. gece", mevlid2027.hijriDate)

        // Dinamik üretilen Mevlid kayıtları da aynı biçimi kullanmalı
        val futureMevlids = days.filter { it.name == "Mevlid Kandili" && it.year >= 2028 }
        assertTrue(futureMevlids.isNotEmpty())
        futureMevlids.forEach {
            assertTrue("Beklenen biçim uyuşmuyor: ${it.hijriDate}", it.hijriDate.matches(Regex("Rebiülevvel \\d{4} - 12\\. gece")))
        }
    }

    @Test
    fun bayramDayCountsAndConsecutiveDatesAreCompleteEveryYear() {
        val all = ReligiousDaysCatalog.getDaysThroughYear(2030)
        for (year in 2025..2030) {
            val yearDays = all.filter { it.year == year }

            // Ramazan Bayramı: Arife + 1, 2, 3. Gün
            val ramazanArife = yearDays.filter { it.name == "Ramazan Bayramı Arifesi" }
            val ramazanDays = (1..3).map { d -> yearDays.firstOrNull { it.name == "Ramazan Bayramı ($d. Gün)" } }
            assertEquals("$year Ramazan Arifesi eksik", 1, ramazanArife.size)
            ramazanDays.forEachIndexed { idx, day ->
                assertNotNull("$year Ramazan Bayramı ${idx + 1}. Gün eksik", day)
            }
            val r1 = ramazanDays[0]!!.localDate
            assertEquals("$year Ramazan Arifesi 1. günden 1 gün önce olmalı", r1.minusDays(1), ramazanArife[0].localDate)
            assertEquals("$year Ramazan 2. Gün ardışık olmalı", r1.plusDays(1), ramazanDays[1]!!.localDate)
            assertEquals("$year Ramazan 3. Gün ardışık olmalı", r1.plusDays(2), ramazanDays[2]!!.localDate)

            // Kurban Bayramı: Arife + 1, 2, 3, 4. Gün
            val kurbanArife = yearDays.filter { it.name == "Kurban Bayramı Arifesi" }
            val kurbanDays = (1..4).map { d -> yearDays.firstOrNull { it.name == "Kurban Bayramı ($d. Gün)" } }
            assertEquals("$year Kurban Arifesi eksik", 1, kurbanArife.size)
            kurbanDays.forEachIndexed { idx, day ->
                assertNotNull("$year Kurban Bayramı ${idx + 1}. Gün eksik", day)
            }
            val k1 = kurbanDays[0]!!.localDate
            assertEquals("$year Kurban Arifesi 1. günden 1 gün önce olmalı", k1.minusDays(1), kurbanArife[0].localDate)
            assertEquals("$year Kurban 2. Gün ardışık olmalı", k1.plusDays(1), kurbanDays[1]!!.localDate)
            assertEquals("$year Kurban 3. Gün ardışık olmalı", k1.plusDays(2), kurbanDays[2]!!.localDate)
            assertEquals("$year Kurban 4. Gün ardışık olmalı", k1.plusDays(3), kurbanDays[3]!!.localDate)
        }
    }

    @Test
    fun allEntriesHaveUniqueIdsAndConsistentTurkishWeekdays() {
        val all = ReligiousDaysCatalog.getDaysThroughYear(2031)
        val ids = all.map { it.id }
        assertEquals("Yinelenen ID var", ids.size, ids.distinct().size)

        val expectedWeekdays = mapOf(
            DayOfWeek.MONDAY to "Pazartesi",
            DayOfWeek.TUESDAY to "Salı",
            DayOfWeek.WEDNESDAY to "Çarşamba",
            DayOfWeek.THURSDAY to "Perşembe",
            DayOfWeek.FRIDAY to "Cuma",
            DayOfWeek.SATURDAY to "Cumartesi",
            DayOfWeek.SUNDAY to "Pazar"
        )
        all.forEach { day ->
            val actual = expectedWeekdays[LocalDate.parse(day.dateIso).dayOfWeek]
            assertEquals("${day.name} (${day.dateIso}) haftanın günü hatalı", actual, day.dayOfWeek)
        }
    }

    @Test
    fun missing2028AndFutureYearsAreGeneratedWithEstimatedFlag() {
        val days2028 = ReligiousDaysCatalog.getDaysForYear(2028)
        val required2028Names = listOf(
            "Ramazan Bayramı Arifesi",
            "Kurban Bayramı Arifesi",
            "Hicri Yılbaşı",
            "Aşure Günü",
            "Mevlid Kandili",
            "Üç Ayların Başlangıcı",
            "Regaip Kandili"
        )
        required2028Names.forEach { name ->
            assertTrue("2028 yılında '$name' bulunamadı", days2028.any { it.name == name })
        }

        // 2028 resmi olmayan Hicri Yılbaşı, Aşure, Mevlid, Üç Aylar, Regaip tahmini işaretlenmeli
        assertTrue(days2028.first { it.name == "Hicri Yılbaşı" }.isEstimated)
        assertTrue(days2028.first { it.name == "Aşure Günü" }.isEstimated)
        assertTrue(days2028.first { it.name == "Mevlid Kandili" }.isEstimated)

        // 2029 ve sonrası katalog bitince de boş kalmamalı
        val upcoming2030 = ReligiousDaysCatalog.getUpcomingDays(LocalDate.of(2030, 1, 1), limit = 10)
        assertTrue(upcoming2030.isNotEmpty())
        assertTrue(upcoming2030.all { it.isEstimated })
    }

    @Test
    fun kandilEveningLabelAndMaghribCountdownWork() {
        val regaip2026 = ReligiousDaysCatalog.getDaysForYear(2026)
            .first { it.name == "Regaip Kandili" && it.dateIso == "2026-12-10" }

        assertEquals("Perşembe akşamı (Cuma gecesi)", regaip2026.getEveningStartLabel())

        // Akşam ezanından önce
        val beforeMaghrib = LocalDateTime.of(2026, 12, 10, 15, 20)
        val textBefore = regaip2026.getEveningCountdownText(beforeMaghrib, "17:35")
        assertEquals("Akşama (17:35) 2 sa 15 dk kaldı", textBefore)

        // Akşam ezanından sonra
        val afterMaghrib = LocalDateTime.of(2026, 12, 10, 18, 0)
        val textAfter = regaip2026.getEveningCountdownText(afterMaghrib, "17:35")
        assertEquals("Bu gece başladı (17:35)", textAfter)
    }

    @Test
    fun localDateDifferenceHasNoUtcShift() {
        val kandil = ReligiousDaysCatalog.getDaysForYear(2026)
            .first { it.name == "Mevlid Kandili" && it.dateIso == "2026-08-24" }

        assertEquals(0L, kandil.getDaysDifference(LocalDate.of(2026, 8, 24)))
        assertEquals(1L, kandil.getDaysDifference(LocalDate.of(2026, 8, 23)))
        assertEquals(-1L, kandil.getDaysDifference(LocalDate.of(2026, 8, 25)))
        assertEquals("Bu akşam", kandil.getRemainingDaysText(LocalDate.of(2026, 8, 24)))
        assertEquals("Yarın akşam", kandil.getRemainingDaysText(LocalDate.of(2026, 8, 23)))
    }

    @Test
    fun religiousDayReminderTogglePersistsSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(ReligiousDayReminderManager.isEnabled(context))
        ReligiousDayReminderManager.setEnabled(context, true)
        assertTrue(ReligiousDayReminderManager.isEnabled(context))
        ReligiousDayReminderManager.setEnabled(context, false)
        assertFalse(ReligiousDayReminderManager.isEnabled(context))
    }
}
