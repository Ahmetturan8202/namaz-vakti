package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.MusabihRepository
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranPdfRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MusabihHifzTest {

    private val data by lazy {
        MusabihRepository.load(ApplicationProvider.getApplicationContext<Application>())
    }

    @Test
    fun everyRegion_isInsideFrame_andBelongsToItsPage() {
        assertTrue("Renkli sayfa sayısı: ${data.regionsByPage.size}", data.regionsByPage.size > 550)
        for ((page, regions) in data.regionsByPage) {
            val range = QuranPdfPageMapper.ayahRangeForMushafPage(page)
            for (region in regions) {
                assertTrue("$page $region", range.contains(region.surah, region.ayah))
                assertTrue("$page $region", region.left >= 75f && region.right <= 510f && region.left < region.right)
                assertTrue("$page $region", region.top >= 60f && region.bottom <= 785f)
                val group = data.groups[region.group]
                assertTrue("$page $region", group.any { it.surah == region.surah && it.ayah == region.ayah })
            }
        }
    }

    @Test
    fun colouredRegions_neverOverlap() {
        for ((page, regions) in data.regionsByPage) {
            val visible = regions.filter { it.colorIndex >= 0 }
            for (i in visible.indices) for (j in 0 until i) {
                val a = visible[i]
                val b = visible[j]
                val sharedWidth = minOf(a.right, b.right) - maxOf(a.left, b.left)
                assertTrue("$page $a $b", a.top != b.top || sharedWidth <= 4f)
            }
        }
    }

    @Test
    fun everyGroup_hasAtLeastTwoAyahs_withCorrectPages() {
        for (group in data.groups) {
            assertTrue(group.distinct().size >= 2)
            for (ref in group) {
                assertEquals(QuranPdfPageMapper.mushafPageForAyah(ref.surah, ref.ayah), ref.mushafPage)
            }
        }
    }

    @Test
    fun tappingColouredAyah_listsSimilarAyahs_withTappedFirst() {
        // Sâffât 178, aynı surenin 174. ayetine benzer
        val page = QuranPdfPageMapper.mushafPageForAyah(37, 178)
        val region = data.regionsByPage.getValue(page).first { it.surah == 37 && it.ayah == 178 }
        val hits = MusabihRepository.regionsAt(
            data, page, (region.left + region.right) / 2f, (region.top + region.bottom) / 2f
        )
        val similar = MusabihRepository.similarAyahs(data, hits)
        assertEquals(37 to 178, similar.first().let { it.surah to it.ayah })
        assertTrue(similar.any { it.surah == 37 && it.ayah == 174 })
        assertNotNull(MusabihRepository.verticalRange(data, similar.first(), hits.map { it.group }.toSet()))
        assertTrue(MusabihRepository.regionsAt(data, page, 5f, 5f).isEmpty())
    }

    @Test
    fun screenToPage_undoesFitZoomAndPan() {
        val w = 1080f
        val h = 2400f
        val scale = w / MusabihRepository.PAGE_WIDTH
        val top = (h - MusabihRepository.PAGE_HEIGHT * scale) / 2f
        val zoom = 2.2f
        val panX = 120f
        val panY = -260f
        val screenX = (300f * scale - w / 2f) * zoom + w / 2f + panX
        val screenY = (400f * scale + top - h / 2f) * zoom + h / 2f + panY
        val point = MusabihRepository.screenToPage(screenX, screenY, w, h, zoom, panX, panY)!!
        assertEquals(300f, point.first, 0.1f)
        assertEquals(400f, point.second, 0.1f)
        assertNull(MusabihRepository.screenToPage(540f, 10f, w, h, 1f, 0f, 0f))
    }

    @Test
    fun similarAyahs_areAlwaysInTheSameJuz() {
        fun juz(page: Int) = ((page - 1).coerceAtLeast(0) / 20 + 1).coerceAtMost(30)
        for (group in data.groups) {
            assertEquals("$group", 1, group.map { juz(it.mushafPage) }.distinct().size)
        }
    }

    @Test
    fun hifzPrint_hasAllPages_andKeepsDecoratedOpeningPages() {
        val bytes = ApplicationProvider.getApplicationContext<Application>()
            .assets.open(QuranPdfRepository.HIFZ_PDF_NAME).use { it.readBytes() }
        val text = String(bytes, Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-") && text.trimEnd().endsWith("%%EOF"))
        assertTrue(text.contains("/Type/Pages/Count ${QuranPdfPageMapper.TOTAL_MUSHAF_PAGES + 1}"))
        assertFalse(QuranPdfRepository.usesHifzPrint(0, true))
        assertFalse(QuranPdfRepository.usesHifzPrint(1, true))
        assertTrue(QuranPdfRepository.usesHifzPrint(2, true))
        assertFalse(QuranPdfRepository.usesHifzPrint(300, false))
    }

    @Test
    fun nightMatrix_turnsPaperDark_inkLight_andKeepsHue() {
        fun night(r: Int, g: Int, b: Int): List<Float> = (0..2).map { row ->
            val m = QuranPdfRepository.HIFZ_NIGHT_MATRIX
            (m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 4]).coerceIn(0f, 255f)
        }
        assertTrue(night(248, 241, 222).all { it < 60f })
        assertTrue(night(28, 26, 26).all { it > 190f })
        val pink = night(204, 31, 107)
        assertTrue("$pink", pink[0] > pink[2] && pink[2] > pink[1])
        val blue = night(26, 112, 189)
        assertTrue("$blue", blue[2] > blue[1] && blue[1] > blue[0])
    }

    @Test
    fun whatsNew_announcesHifzMushaf() {
        val entries = FeatureTourCatalog.entriesForUpgrade(116, 117, isFreshInstall = false)
        assertEquals(listOf("hifz_design_v117"), entries.map { it.id })
    }
}