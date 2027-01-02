package com.example

import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranTextParser
import com.example.ui.kuran.CurlGrip
import com.example.ui.kuran.CurlTurnDirection
import com.example.ui.kuran.PageCurlMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuranPdfAndCurlTest {

    // --- 1. PDF <-> Mushaf Ofset Eşlemesi Testleri ---

    @Test
    fun fatihaAndLastPageOffsetMappingMatchesVerifiedPdf() {
        assertEquals(0, QuranPdfPageMapper.MIN_MUSHAF_PAGE)
        assertEquals(1, QuranPdfPageMapper.FATIHA_PDF_INDEX)
        assertEquals(604, QuranPdfPageMapper.TOTAL_MUSHAF_PAGES)
        assertEquals(604, QuranCatalog.TOTAL_PAGES)

        // Cover is pdf[0], Fatiha is pdf[1] (page 0), printed 1..604 are pdf[2..605]
        assertFalse(QuranPdfPageMapper.isQuranPdfIndex(0))
        assertTrue(QuranPdfPageMapper.isQuranPdfIndex(1))
        assertTrue(QuranPdfPageMapper.isQuranPdfIndex(605))
        assertFalse(QuranPdfPageMapper.isQuranPdfIndex(606))
        assertFalse(QuranPdfPageMapper.isQuranPdfIndex(615))

        assertEquals(1, QuranPdfPageMapper.mushafPageToPdfIndex(0))
        assertEquals(2, QuranPdfPageMapper.mushafPageToPdfIndex(1))
        assertEquals(50, QuranPdfPageMapper.mushafPageToPdfIndex(49))
        assertEquals(440, QuranPdfPageMapper.mushafPageToPdfIndex(439))
        assertEquals(605, QuranPdfPageMapper.mushafPageToPdfIndex(604))

        assertEquals("Fâtiha", QuranPdfPageMapper.printedPageLabel(0))
        assertEquals("1", QuranPdfPageMapper.printedPageLabel(1))
        assertEquals("2", QuranPdfPageMapper.printedPageLabel(2))
        assertEquals("604", QuranPdfPageMapper.printedPageLabel(604))

        assertEquals("Fâtiha", QuranPdfPageMapper.pageBadgeLabel(0))
        assertEquals("Sayfa 2 / 604", QuranPdfPageMapper.pageBadgeLabel(2))
        assertEquals("Sayfa 604 / 604", QuranPdfPageMapper.pageBadgeLabel(604))
    }

    @Test
    fun offsetMappingRoundTripsAndPreservesExistingBookmarks() {
        for (mushafPage in QuranPdfPageMapper.MIN_MUSHAF_PAGE..QuranPdfPageMapper.TOTAL_MUSHAF_PAGES) {
            val pdfIdx = QuranPdfPageMapper.mushafPageToPdfIndex(mushafPage)
            assertEquals(mushafPage, QuranPdfPageMapper.pdfIndexToMushafPage(pdfIdx))
        }

        // Saved bookmarks (0..604) stay intact
        assertEquals(0, QuranPdfPageMapper.normalizeSavedPage(0))
        assertEquals(1, QuranPdfPageMapper.normalizeSavedPage(1))
        assertEquals(250, QuranPdfPageMapper.normalizeSavedPage(250))
        assertEquals(604, QuranPdfPageMapper.normalizeSavedPage(604))
        assertEquals(604, QuranPdfPageMapper.normalizeSavedPage(999))
        assertEquals(0, QuranPdfPageMapper.normalizeSavedPage(-5))

        // Text API: pdfIndex <= 581 (mushafPage 0..580) uses /page/{pdfIndex}; 581..604 uses null (surah + range)
        assertEquals(1, QuranPdfPageMapper.mushafPageToTextApiPage(0))
        assertEquals(2, QuranPdfPageMapper.mushafPageToTextApiPage(1))
        assertEquals(3, QuranPdfPageMapper.mushafPageToTextApiPage(2))
        assertEquals(23, QuranPdfPageMapper.mushafPageToTextApiPage(22))
        assertEquals(581, QuranPdfPageMapper.mushafPageToTextApiPage(580))
        assertEquals(null, QuranPdfPageMapper.mushafPageToTextApiPage(581))
        assertEquals(null, QuranPdfPageMapper.mushafPageToTextApiPage(603))
        assertEquals(null, QuranPdfPageMapper.mushafPageToTextApiPage(604))
    }

    @Test
    fun ayahRangesMatchVerifiedMushafPagesAndCoverAll6236AyahsContiguously() {
        // Doğrulanmış kritik sayfalar
        assertEquals(QuranPdfPageMapper.AyahRange(1, 1, 1, 7), QuranPdfPageMapper.ayahRangeForMushafPage(0))
        assertEquals(QuranPdfPageMapper.AyahRange(2, 1, 2, 5), QuranPdfPageMapper.ayahRangeForMushafPage(1))
        assertEquals(QuranPdfPageMapper.AyahRange(2, 6, 2, 16), QuranPdfPageMapper.ayahRangeForMushafPage(2))
        assertEquals(QuranPdfPageMapper.AyahRange(2, 146, 2, 153), QuranPdfPageMapper.ayahRangeForMushafPage(22))
        assertEquals(QuranPdfPageMapper.AyahRange(77, 20, 77, 50), QuranPdfPageMapper.ayahRangeForMushafPage(580))
        assertEquals(QuranPdfPageMapper.AyahRange(78, 1, 78, 30), QuranPdfPageMapper.ayahRangeForMushafPage(581))
        assertEquals(QuranPdfPageMapper.AyahRange(78, 31, 79, 14), QuranPdfPageMapper.ayahRangeForMushafPage(582))
        assertEquals(QuranPdfPageMapper.AyahRange(109, 1, 111, 5), QuranPdfPageMapper.ayahRangeForMushafPage(603))
        assertEquals(QuranPdfPageMapper.AyahRange(112, 1, 114, 6), QuranPdfPageMapper.ayahRangeForMushafPage(604))

        // Ardışık tüm 605 sayfanın boşluksuz ve çakışmasız olarak 6236 ayetin tamamını kapsaması
        val surahVerseCounts = QuranCatalog.surahs.associate { it.number to it.versesCount }
        assertEquals(6236, surahVerseCounts.values.sum())

        fun nextAyah(surah: Int, ayah: Int): Pair<Int, Int>? {
            val max = surahVerseCounts[surah]!!
            return when {
                ayah < max -> surah to (ayah + 1)
                surah < 114 -> (surah + 1) to 1
                else -> null
            }
        }

        var expectedNext: Pair<Int, Int>? = 1 to 1
        var coveredCount = 0

        for (page in QuranPdfPageMapper.MIN_MUSHAF_PAGE..QuranPdfPageMapper.TOTAL_MUSHAF_PAGES) {
            val range = QuranPdfPageMapper.ayahRangeForMushafPage(page)
            assertNotNull("Expected next ayah before page $page", expectedNext)
            assertEquals("Gap or overlap at page $page", expectedNext, range.startSurah to range.startAyah)

            var cur = range.startSurah to range.startAyah
            while (true) {
                coveredCount++
                if (cur == range.endSurah to range.endAyah) {
                    expectedNext = nextAyah(cur.first, cur.second)
                    break
                }
                cur = nextAyah(cur.first, cur.second)!!
            }
        }

        assertEquals(6236, coveredCount)
        assertEquals(null, expectedNext)
    }

    @Test
    fun surahApiParserAndAmmeRangeFilterWorkTogether() {
        val surah78Json = """
            {
              "code": 200,
              "data": {
                "number": 78,
                "name": "سُورَةُ النَّبَإِ",
                "ayahs": [
                  { "number": 5702, "text": "وَحَمَلْنَا", "numberInSurah": 30, "juz": 30 },
                  { "number": 5703, "text": "إِنَّ لِلْمُتَّقِينَ مَفَازًا", "numberInSurah": 31, "juz": 30 },
                  { "number": 5712, "text": "عَطَآءً حِسَابًا", "numberInSurah": 40, "juz": 30 }
                ]
              }
            }
        """.trimIndent()
        val surah79Json = """
            {
              "code": 200,
              "data": {
                "number": 79,
                "name": "سُورَةُ النَّازِعَاتِ",
                "ayahs": [
                  { "number": 5713, "text": "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ وَٱلنَّٰزِعَٰتِ غَرْقًا", "numberInSurah": 1, "juz": 30 },
                  { "number": 5726, "text": "فَأَوْحَىٰ", "numberInSurah": 14, "juz": 30 },
                  { "number": 5727, "text": "هَلْ أَتَىٰكَ", "numberInSurah": 15, "juz": 30 }
                ]
              }
            }
        """.trimIndent()

        val list78 = QuranTextParser.parseCachedAyahs(QuranTextParser.extractAyahsJsonFromApiResponse(surah78Json)!!)
        val list79 = QuranTextParser.parseCachedAyahs(QuranTextParser.extractAyahsJsonFromApiResponse(surah79Json)!!)
        val range582 = QuranPdfPageMapper.ayahRangeForMushafPage(582) // pdf[583]: 78:31 - 79:14

        val filtered = QuranTextParser.filterByRange(list78 + list79, range582)
        assertEquals(4, filtered.size)
        assertEquals(78 to 31, filtered.first().surahNumber to filtered.first().numberInSurah)
        assertEquals("وَٱلنَّٰزِعَٰتِ غَرْقًا", filtered[2].text)
        assertEquals(79 to 14, filtered.last().surahNumber to filtered.last().numberInSurah)
    }

    // --- 2. Gerçek Sayfa Kıvrılma Sürükleme & Fling Eşiği Testleri ---

    @Test
    fun rtlCurlDirectionMatchesMushafReadingOrder() {
        // Rightward drag (dx > 0) pulls LEFT edge -> NEXT page (page + 1)
        assertEquals(
            CurlTurnDirection.NEXT,
            PageCurlMath.resolveDirectionFromDrag(dragDeltaX = 40f, canGoNext = true, canGoPrev = true)
        )
        // Leftward drag (dx < 0) pulls RIGHT edge -> PREV page (page - 1)
        assertEquals(
            CurlTurnDirection.PREV,
            PageCurlMath.resolveDirectionFromDrag(dragDeltaX = -40f, canGoNext = true, canGoPrev = true)
        )
        // Respects bounds
        assertEquals(
            CurlTurnDirection.NONE,
            PageCurlMath.resolveDirectionFromDrag(dragDeltaX = 40f, canGoNext = false, canGoPrev = true)
        )
        assertEquals(
            CurlTurnDirection.NONE,
            PageCurlMath.resolveDirectionFromDrag(dragDeltaX = -40f, canGoNext = true, canGoPrev = false)
        )
    }

    @Test
    fun curlCompletionRespectsHalfWidthAndFlingThresholds() {
        // Over 50% width completes even with slow speed
        assertTrue(PageCurlMath.shouldCompleteTurn(progress = 0.55f, velocityX = 0f, direction = CurlTurnDirection.NEXT))
        assertTrue(PageCurlMath.shouldCompleteTurn(progress = 0.55f, velocityX = 0f, direction = CurlTurnDirection.PREV))

        // Under 50% with slow speed springs back
        assertFalse(PageCurlMath.shouldCompleteTurn(progress = 0.30f, velocityX = 100f, direction = CurlTurnDirection.NEXT))
        assertFalse(PageCurlMath.shouldCompleteTurn(progress = 0.30f, velocityX = -100f, direction = CurlTurnDirection.PREV))

        // Fast fling in correct direction completes even under 50%
        assertTrue(PageCurlMath.shouldCompleteTurn(progress = 0.15f, velocityX = 1200f, direction = CurlTurnDirection.NEXT))
        assertTrue(PageCurlMath.shouldCompleteTurn(progress = 0.15f, velocityX = -1200f, direction = CurlTurnDirection.PREV))

        // Fast reverse fling cancels turn even past 50%
        assertFalse(PageCurlMath.shouldCompleteTurn(progress = 0.65f, velocityX = -1300f, direction = CurlTurnDirection.NEXT))
        assertFalse(PageCurlMath.shouldCompleteTurn(progress = 0.65f, velocityX = 1300f, direction = CurlTurnDirection.PREV))
    }

    @Test
    fun edgeTapZonesAndFoldTiltBehaveCorrectly() {
        assertEquals(CurlTurnDirection.NEXT, PageCurlMath.resolveEdgeTap(tapX = 50f, width = 1000f, canGoNext = true, canGoPrev = true))
        assertEquals(CurlTurnDirection.PREV, PageCurlMath.resolveEdgeTap(tapX = 950f, width = 1000f, canGoNext = true, canGoPrev = true))
        assertEquals(CurlTurnDirection.NONE, PageCurlMath.resolveEdgeTap(tapX = 500f, width = 1000f, canGoNext = true, canGoPrev = true))
    }

    private fun fold(grip: CurlGrip, dir: CurlTurnDirection, travel: Float = 0.8f, lift: Float = PageCurlMath.defaultLift(grip)) =
        PageCurlMath.computeFold(travel, lift, grip, 0.5f, 1000f, 2000f, dir)!!

    /** Kenardan ölçülen kat çizgisi mesafesi: büyük olan taraf daha çok çevrilmiştir. */
    private fun turnedAt(f: PageCurlMath.PageFold, y: Float, dir: CurlTurnDirection) =
        if (dir == CurlTurnDirection.NEXT) f.creaseXAt(y) else 1000f - f.creaseXAt(y)

    @Test
    fun gripFollowsWhereTheFingerTouches() {
        assertEquals(CurlGrip.TOP, PageCurlMath.resolveGrip(200f, 2000f))
        assertEquals(CurlGrip.MIDDLE, PageCurlMath.resolveGrip(1000f, 2000f))
        assertEquals(CurlGrip.BOTTOM, PageCurlMath.resolveGrip(1800f, 2000f))
    }

    @Test
    fun pageTurnsFromTheGrippedCorner() {
        for (dir in listOf(CurlTurnDirection.NEXT, CurlTurnDirection.PREV)) {
            val bottom = fold(CurlGrip.BOTTOM, dir)
            assertTrue(turnedAt(bottom, 2000f, dir) > turnedAt(bottom, 0f, dir) + 200f)
            val top = fold(CurlGrip.TOP, dir)
            assertTrue(turnedAt(top, 0f, dir) > turnedAt(top, 2000f, dir) + 200f)
            val middle = fold(CurlGrip.MIDDLE, dir)
            assertEquals(middle.creaseXAt(0f), middle.creaseXAt(2000f), 0.1f)

            // Başlangıçta yalnızca tutulan köşe kalkar: üçgen
            assertEquals(6, fold(CurlGrip.BOTTOM, dir, travel = 0.3f).turned.size)
            assertEquals(6, fold(CurlGrip.TOP, dir, travel = 0.3f).turned.size)
            // Tutulan köşe kâğıtla birlikte taşınır
            assertEquals(bottom.heldX, bottom.reflectX(bottom.gripX, bottom.gripY), 0.5f)
            assertEquals(bottom.heldY, bottom.reflectY(bottom.gripX, bottom.gripY), 0.5f)
        }
    }

    @Test
    fun turnStartsAtThePaperCornerNotTheScreenCorner() {
        // 1000x2000 ekranda 1000x1500 kâğıt: üstte ve altta 250 px boşluk
        val paper = PageCurlMath.paperRect(1000f, 2000f, 2000, 3000)
        assertEquals(PageCurlMath.Paper(0f, 250f, 1000f, 1500f), paper)
        val f = PageCurlMath.computeFold(
            0.2f, PageCurlMath.defaultLift(CurlGrip.BOTTOM), CurlGrip.BOTTOM, 1f,
            paper.width, paper.height, CurlTurnDirection.NEXT, paper.left, paper.top
        )!!
        assertEquals(1750f, f.gripY, 0.1f)
        assertEquals(1750f, f.turned.filterIndexed { i, _ -> i % 2 == 1 }.max(), 0.1f)
    }

    @Test
    fun spineNeverTearsAndTurnEndsFullyOpen() {
        val lifts = mapOf(
            CurlGrip.TOP to listOf(PageCurlMath.CORNER_LIFT_MIN, PageCurlMath.CORNER_LIFT_MAX),
            CurlGrip.MIDDLE to listOf(-PageCurlMath.MIDDLE_LIFT_MAX, PageCurlMath.MIDDLE_LIFT_MAX),
            CurlGrip.BOTTOM to listOf(-PageCurlMath.CORNER_LIFT_MIN, -PageCurlMath.CORNER_LIFT_MAX)
        )
        for (dir in listOf(CurlTurnDirection.NEXT, CurlTurnDirection.PREV)) for ((grip, ls) in lifts) for (l in ls) {
            for (k in 1..40) {
                val f = fold(grip, dir, travel = k * 0.05f, lift = l)
                for (y in listOf(0f, 2000f)) assertTrue("$grip $dir $k", turnedAt(f, y, dir) <= 1000.5f)
            }
            val end = fold(grip, dir, travel = PageCurlMath.FULL_TURN, lift = l)
            assertEquals(1000f, turnedAt(end, 0f, dir), 0.5f)
            assertEquals(1000f, turnedAt(end, 2000f, dir), 0.5f)
        }
    }

    @Test
    fun pageEdgeFollowsTheFinger() {
        // Kenar parmağa yetişince tam altında kalır
        assertEquals(0.6f, PageCurlMath.edgeTravel(600f, 500f, 1000f, CurlTurnDirection.NEXT), 0.001f)
        assertEquals(0.6f, PageCurlMath.edgeTravel(400f, -500f, 1000f, CurlTurnDirection.PREV), 0.001f)
        // Geri çekilince sayfa düz durur
        assertEquals(0f, PageCurlMath.edgeTravel(300f, -20f, 1000f, CurlTurnDirection.NEXT), 0f)
        // Parmak yukarı çıktıkça alt köşe daha çok kıvrılır, yön hiç ters dönmez
        assertTrue(PageCurlMath.liftForDrag(CurlGrip.BOTTOM, -200f, 1000f) < PageCurlMath.defaultLift(CurlGrip.BOTTOM))
        assertTrue(PageCurlMath.liftForDrag(CurlGrip.BOTTOM, 900f, 1000f) < 0f)
        assertTrue(PageCurlMath.liftForDrag(CurlGrip.TOP, -900f, 1000f) > 0f)
    }

    @Test
    fun whatsNew_announcesCornerTurn() {
        val entries = com.example.data.local.FeatureTourCatalog.entriesForUpgrade(118, 119, isFreshInstall = false)
        assertEquals(listOf("quran_corner_turn_v119", "widget_fit_v119"), entries.map { it.id })
    }

    // --- 3. Okunaklı Metin API Ayrıştırıcı Testleri ---

    @Test
    fun textParserExtractsAyahsFormatsArabicDigitsAndStripsBismillah() {
        val fakeResponse = """
            {
              "code": 200,
              "data": {
                "ayahs": [
                  {
                    "number": 8,
                    "text": "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ الٓمٓ",
                    "numberInSurah": 1,
                    "juz": 1,
                    "surah": { "number": 2, "name": "سُورَةُ البَقَرَةِ" }
                  },
                  {
                    "number": 9,
                    "text": "ذَٰلِكَ ٱلْكِتَٰبُ لَا رَيْبَ ۛ فِيهِ",
                    "numberInSurah": 2,
                    "juz": 1,
                    "surah": { "number": 2, "name": "سُورَةُ البَقَرَةِ" }
                  }
                ]
              }
            }
        """.trimIndent()

        val compact = QuranTextParser.extractAyahsJsonFromApiResponse(fakeResponse)
        assertNotNull(compact)

        val ayahs = QuranTextParser.parseCachedAyahs(compact!!)
        assertEquals(2, ayahs.size)
        assertEquals("الٓمٓ", ayahs[0].text)
        assertEquals("١٢٣", QuranTextParser.toArabicIndicDigits(123))
        assertEquals("\uFD3F٧\uFD3E", QuranTextParser.formatAyahMarker(7))
    }
}
