package com.example

import android.content.Intent
import android.provider.CalendarContract
import com.example.data.local.ReligiousDaysCatalog
import com.example.data.model.ReligiousCategory
import com.example.ui.components.ReligiousTimelineEntry
import com.example.ui.components.buildAddToCalendarIntent
import com.example.ui.components.buildNext12HijriMonths
import com.example.ui.components.buildTimelineSections
import com.example.ui.components.categoryPaletteFor
import com.example.ui.components.computeHeroCountdownBreakdown
import com.example.ui.components.formatEntryDateRangeLabel
import com.example.ui.components.groupBayramEntries
import com.example.ui.components.parseHijriMonthYear
import com.example.ui.components.parseWorshipBullets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReligiousDaysRedesignTest {

    @Test
    fun buildNext12HijriMonths_returns12SequentialMonthsWithEventDots() {
        val refDate = LocalDate.of(2026, 12, 20)
        val days = ReligiousDaysCatalog.getDaysThroughYear(2028)
        val tabs = buildNext12HijriMonths(refDate, days)

        assertEquals(12, tabs.size)
        assertEquals(12, tabs.map { it.monthYear.key }.distinct().size)
        assertTrue(tabs.any { it.hasEvents && it.indicatorCategory != null })
        assertTrue(tabs.first().showYearInPill)
    }

    @Test
    fun parseHijriMonthYear_handlesBothStandardAndMevlidFormats() {
        val standard = parseHijriMonthYear("1 Receb 1448")
        assertNotNull(standard)
        assertEquals("Receb", standard!!.monthName)
        assertEquals(1448, standard.year)

        val mevlid = parseHijriMonthYear("Rebiülevvel 1448 - 12. gece")
        assertNotNull(mevlid)
        assertEquals("Rebiülevvel", mevlid!!.monthName)
        assertEquals(1448, mevlid.year)
    }

    @Test
    fun groupBayramEntries_mergesRamazan3DaysAndKurban4DaysKeepingArifeSeparate() {
        val days2026 = ReligiousDaysCatalog.getDaysForYear(2026)
        val grouped = groupBayramEntries(days2026)

        val ramazanGroup = grouped.filterIsInstance<ReligiousTimelineEntry.BayramGroup>()
            .firstOrNull { it.baseName == "Ramazan Bayramı" }
        assertNotNull(ramazanGroup)
        assertEquals(3, ramazanGroup!!.days.size)
        assertEquals("Ramazan Bayramı · 3 gün", ramazanGroup.title)

        val kurbanGroup = grouped.filterIsInstance<ReligiousTimelineEntry.BayramGroup>()
            .firstOrNull { it.baseName == "Kurban Bayramı" }
        assertNotNull(kurbanGroup)
        assertEquals(4, kurbanGroup!!.days.size)
        assertEquals("Kurban Bayramı · 4 gün", kurbanGroup.title)

        val singles = grouped.filterIsInstance<ReligiousTimelineEntry.Single>()
        assertTrue(singles.any { it.day.name == "Ramazan Bayramı Arifesi" })
        assertTrue(singles.any { it.day.name == "Kurban Bayramı Arifesi" })
        assertFalse(singles.any { it.day.name.startsWith("Ramazan Bayramı (") })
        assertFalse(singles.any { it.day.name.startsWith("Kurban Bayramı (") })
        assertTrue(formatEntryDateRangeLabel(ramazanGroup).contains("–"))
    }

    @Test
    fun buildTimelineSections_formatsMonthHeadersAndHijriKeys() {
        val days2027 = ReligiousDaysCatalog.getDaysForYear(2027)
        val grouped = groupBayramEntries(days2027)
        val sections = buildTimelineSections(grouped, descending = false)

        assertTrue(sections.isNotEmpty())
        val janSection = sections.firstOrNull { it.key == "section_2027_1" }
        assertNotNull(janSection)
        assertTrue(janSection!!.headerTitle.startsWith("Ocak 2027 · "))
        assertTrue(janSection.hijriMonthKeys.isNotEmpty())
    }

    @Test
    fun heroCountdownWorshipBulletsAndCalendarIntentWorkProperly() {
        val kandil = ReligiousDaysCatalog.getDaysForYear(2026)
            .first { it.name == "Regaip Kandili" && it.dateIso == "2026-12-10" }

        val before = computeHeroCountdownBreakdown(
            day = kandil,
            nowDateTime = LocalDateTime.of(2026, 12, 10, 15, 20),
            maghribTime = "17:55"
        )
        assertFalse(before.hasStarted)
        assertEquals(0L, before.days)
        assertEquals(2L, before.hours)
        assertEquals(35L, before.minutes)
        assertEquals("17:55", before.eveningTimeLabel)

        val after = computeHeroCountdownBreakdown(
            day = kandil,
            nowDateTime = LocalDateTime.of(2026, 12, 10, 18, 10),
            maghribTime = "17:55"
        )
        assertTrue(after.hasStarted)

        val bullets = parseWorshipBullets(kandil.recommendedWorship)
        assertTrue(bullets.size >= 2)

        val intent = buildAddToCalendarIntent(ReligiousTimelineEntry.Single(kandil))
        assertEquals(Intent.ACTION_INSERT, intent.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, intent.data)
        assertEquals("Regaip Kandili", intent.getStringExtra(CalendarContract.Events.TITLE))
        assertTrue(intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false))

        // Farklı kategoriler farklı gradyan paletlerine sahip olmalı
        val kandilPalette = categoryPaletteFor(ReligiousCategory.KANDIL)
        val bayramPalette = categoryPaletteFor(ReligiousCategory.BAYRAM)
        val mubarakPalette = categoryPaletteFor(ReligiousCategory.MUBARAK_MONTH)
        assertNotEquals(kandilPalette.gradientStart, bayramPalette.gradientStart)
        assertNotEquals(bayramPalette.gradientStart, mubarakPalette.gradientStart)
    }
}
