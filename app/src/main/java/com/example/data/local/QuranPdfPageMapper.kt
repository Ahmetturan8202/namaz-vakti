package com.example.data.local

/**
 * Gömülü Diyanet Mushafı PDF'i (616 sayfa, 0-indeksli) ile standart 604 sayfalık
 * mushaf numaralandırması arasındaki doğrulanmış ofset eşlemesini yönetir.
 *
 * Doğrulanmış PDF yapısı (kuran.pdf):
 * - pdf[0]       : Kapak sayfası (hariç)
 * - pdf[1]       : Fâtiha Suresi (mushafPage = 0, "Fâtiha" etiketi)
 * - pdf[2]       : Bakara 1–5 (mushafPage = 1, basılı 1)
 * - pdf[3..605]  : Basılı sayfa 2..604 (mushafPage = 2..604)
 * - pdf[606..615]: Hatim duası, tecvid/secde bilgileri, fihrist ve künye (hariç)
 *
 * PDF vs Medine Mushafı eşlemesi:
 * - pdf[1..581] (mushafPage 0..580): api.alquran.cloud Medine sayfası `pdfIndex` ile birebir aynıdır.
 * - pdf[582..605] (mushafPage 581..604): Amme Cüzü bu PDF'te 24 sayfadır; her PDF sayfasının
 *   görsel olarak doğrulanmış başlangıç sure:ayet tablosu kullanılır.
 */
object QuranPdfPageMapper {

    data class AyahRange(
        val startSurah: Int,
        val startAyah: Int,
        val endSurah: Int,
        val endAyah: Int
    ) {
        fun contains(surah: Int, ayah: Int): Boolean {
            if (surah < startSurah || surah > endSurah) return false
            if (surah == startSurah && ayah < startAyah) return false
            if (surah == endSurah && ayah > endAyah) return false
            return true
        }
    }

    /** PDF içinde Fâtiha suresinin başladığı 0-tabanlı sayfa indeksi. */
    const val FATIHA_PDF_INDEX = 1

    /** PDF'teki son Kur'an sayfasının (İhlâs/Felak/Nâs, basılı 604) 0-tabanlı indeksi. */
    const val LAST_QURAN_PDF_INDEX = 605

    /** Fâtiha serlevha sayfası indeksi (standart 1..604 numaralandırmasından önce). */
    const val MIN_MUSHAF_PAGE = 0

    /** Standart Mushaf toplam numaralı sayfa sayısı (1..604). */
    const val TOTAL_MUSHAF_PAGES = 604

    /** Uygulamadaki toplam Kur'an sayfası sayısı (0=Fâtiha + 1..604 = 605 sayfa). */
    const val TOTAL_PAGE_COUNT = TOTAL_MUSHAF_PAGES + 1

    /** Medine Mushafı /page/{n} API'si ile birebir eşleşen son PDF indeksi (0..580 -> 1..581). */
    const val LAST_MEDINA_IDENTICAL_PDF_INDEX = 581

    /**
     * api.alquran.cloud metin modu toplam sayfa sayısı (Mushaf ile aynı 605 sayfa: 0..604).
     */
    const val TEXT_API_TOTAL_PAGES = TOTAL_PAGE_COUNT

    /** Amme Cüzü (pdfIndex 582..605) için görsel olarak doğrulanmış sure:ayet başlangıçları. */
    const val FIRST_AMME_SURAH = 78
    const val LAST_AMME_SURAH = 114

    /**
     * Her PDF sayfasının (pdfIndex 1..605 -> mushafPage 0..604) başlangıç (sure * 1000 + ayet) tablosu.
     * - 1..581: Medine Mushafı 1..581 ile birebir aynı
     * - 582..605: Görsel olarak doğrulanmış Amme Cüzü başlangıçları
     */
    private val PAGE_START_CODES = intArrayOf(
        1001, 2001, 2006, 2017, 2025, 2030, 2038, 2049, 2058, 2062, 2070, 2077, 2084, 2089, 2094,
        2102, 2106, 2113, 2120, 2127, 2135, 2142, 2146, 2154, 2164, 2170, 2177, 2182, 2187, 2191,
        2197, 2203, 2211, 2216, 2220, 2225, 2231, 2234, 2238, 2246, 2249, 2253, 2257, 2260, 2265,
        2270, 2275, 2282, 2283, 3001, 3010, 3016, 3023, 3030, 3038, 3046, 3053, 3062, 3071, 3078,
        3084, 3092, 3101, 3109, 3116, 3122, 3133, 3141, 3149, 3154, 3158, 3166, 3174, 3181, 3187,
        3195, 4001, 4007, 4012, 4015, 4020, 4024, 4027, 4034, 4038, 4045, 4052, 4060, 4066, 4075,
        4080, 4087, 4092, 4095, 4102, 4106, 4114, 4122, 4128, 4135, 4141, 4148, 4155, 4163, 4171,
        4176, 5003, 5006, 5010, 5014, 5018, 5024, 5032, 5037, 5042, 5046, 5051, 5058, 5065, 5071,
        5077, 5083, 5090, 5096, 5104, 5109, 5114, 6001, 6009, 6019, 6028, 6036, 6045, 6053, 6060,
        6069, 6074, 6082, 6091, 6095, 6102, 6111, 6119, 6125, 6132, 6138, 6143, 6147, 6152, 6158,
        7001, 7012, 7023, 7031, 7038, 7044, 7052, 7058, 7068, 7074, 7082, 7088, 7096, 7105, 7121,
        7131, 7138, 7144, 7150, 7156, 7160, 7164, 7171, 7179, 7188, 7196, 8001, 8009, 8017, 8026,
        8034, 8041, 8046, 8053, 8062, 8070, 9001, 9007, 9014, 9021, 9027, 9032, 9037, 9041, 9048,
        9055, 9062, 9069, 9073, 9080, 9087, 9094, 9100, 9107, 9112, 9118, 9123, 10001, 10007, 10015,
        10021, 10026, 10034, 10043, 10054, 10062, 10071, 10079, 10089, 10098, 10107, 11006, 11013, 11020, 11029,
        11038, 11046, 11054, 11063, 11072, 11082, 11089, 11098, 11109, 11118, 12005, 12015, 12023, 12031, 12038,
        12044, 12053, 12064, 12070, 12079, 12087, 12096, 12104, 13001, 13006, 13014, 13019, 13029, 13035, 13043,
        14006, 14011, 14019, 14025, 14034, 14043, 15001, 15016, 15032, 15052, 15071, 15091, 16007, 16015, 16027,
        16035, 16043, 16055, 16065, 16073, 16080, 16088, 16094, 16103, 16111, 16119, 17001, 17008, 17018, 17028,
        17039, 17050, 17059, 17067, 17076, 17087, 17097, 17105, 18005, 18016, 18021, 18028, 18035, 18046, 18054,
        18062, 18075, 18084, 18098, 19001, 19012, 19026, 19039, 19052, 19065, 19077, 19096, 20013, 20038, 20052,
        20065, 20077, 20088, 20099, 20114, 20126, 21001, 21011, 21025, 21036, 21045, 21058, 21073, 21082, 21091,
        21102, 22001, 22006, 22016, 22024, 22031, 22039, 22047, 22056, 22065, 22073, 23001, 23018, 23028, 23043,
        23060, 23075, 23090, 23105, 24001, 24011, 24021, 24028, 24032, 24037, 24044, 24054, 24059, 24062, 25003,
        25012, 25021, 25033, 25044, 25056, 25068, 26001, 26020, 26040, 26061, 26084, 26112, 26137, 26160, 26184,
        26207, 27001, 27014, 27023, 27036, 27045, 27056, 27064, 27077, 27089, 28006, 28014, 28022, 28029, 28036,
        28044, 28051, 28060, 28071, 28078, 28085, 29007, 29015, 29024, 29031, 29039, 29046, 29053, 29064, 30006,
        30016, 30025, 30033, 30042, 30051, 31001, 31012, 31020, 31029, 32001, 32012, 32021, 33001, 33007, 33016,
        33023, 33031, 33036, 33044, 33051, 33055, 33063, 34001, 34008, 34015, 34023, 34032, 34040, 34049, 35004,
        35012, 35019, 35031, 35039, 35045, 36013, 36028, 36041, 36055, 36071, 37001, 37025, 37052, 37077, 37103,
        37127, 37154, 38001, 38017, 38027, 38043, 38062, 38084, 39006, 39011, 39022, 39032, 39041, 39048, 39057,
        39068, 39075, 40008, 40017, 40026, 40034, 40041, 40050, 40059, 40067, 40078, 41001, 41012, 41021, 41030,
        41039, 41047, 42001, 42011, 42016, 42023, 42032, 42045, 42052, 43011, 43023, 43034, 43048, 43061, 43074,
        44001, 44019, 44040, 45001, 45014, 45023, 45033, 46006, 46015, 46021, 46029, 47001, 47012, 47020, 47030,
        48001, 48010, 48016, 48024, 48029, 49005, 49012, 50001, 50016, 50036, 51007, 51031, 51052, 52015, 52032,
        53001, 53027, 53045, 54007, 54028, 54050, 55017, 55041, 55068, 56017, 56051, 56077, 57004, 57012, 57019,
        57025, 58001, 58007, 58012, 58022, 59004, 59010, 59017, 60001, 60006, 60012, 61006, 62001, 62009, 63005,
        64001, 64010, 65001, 65006, 66001, 66008, 67001, 67013, 67027, 68016, 68043, 69009, 69035, 70011, 70040,
        71011, 72001, 72014, 73001, 73020, 74018, 74048, 75020, 76006, 76026, 77020,
        // Amme Cüzü (pdfIndex 582..605 -> mushafPage 581..604)
        78001, 78031, 79015, 80001, 80034, 81021, 83001, 83027, 84014, 85012, 87001, 88012,
        89015, 90008, 92001, 93004, 95006, 97001, 99001, 101001, 103001, 106001, 109001, 112001
    )

    /**
     * Uygulama mushaf sayfa numarasını (0=Fâtiha, 1..604=basılı sayfa) PDF 0-tabanlı indeksine çevirir.
     */
    fun mushafPageToPdfIndex(mushafPage: Int): Int {
        val clamped = mushafPage.coerceIn(MIN_MUSHAF_PAGE, TOTAL_MUSHAF_PAGES)
        return clamped + FATIHA_PDF_INDEX
    }

    /**
     * PDF 0-tabanlı sayfa indeksini uygulama mushaf sayfa numarasına (0..604) çevirir.
     */
    fun pdfIndexToMushafPage(pdfIndex: Int): Int {
        val raw = pdfIndex - FATIHA_PDF_INDEX
        return raw.coerceIn(MIN_MUSHAF_PAGE, TOTAL_MUSHAF_PAGES)
    }

    /**
     * Verilen PDF sayfa indeksinin gerçekten Kur'an sayfalarına (kapak/dua/fihrist hariç)
     * düşüp düşmediğini kontrol eder.
     */
    fun isQuranPdfIndex(pdfIndex: Int): Boolean {
        return pdfIndex in FATIHA_PDF_INDEX..LAST_QURAN_PDF_INDEX
    }

    /**
     * Sadece pdfIndex <= 581 (mushafPage 0..580) için Medine Mushafı `/v1/page/{n}` numarasını döner.
     * Amme cüzü sayfaları (pdfIndex 582..605, mushafPage 581..604) için null döner çünkü dizilimleri
     * Medine Mushafından farklıdır ve sure + ayet aralığı ile yüklenir.
     */
    fun mushafPageToTextApiPage(mushafPage: Int): Int? {
        if (mushafPage !in MIN_MUSHAF_PAGE..TOTAL_MUSHAF_PAGES) return null
        val pdfIndex = mushafPageToPdfIndex(mushafPage)
        return if (pdfIndex in FATIHA_PDF_INDEX..LAST_MEDINA_IDENTICAL_PDF_INDEX) pdfIndex else null
    }

    /**
     * Verilen mushaf sayfası (0..604) için PDF sayfasındaki kesin sure:ayet aralığını döner.
     * Bitiş ayeti, bir sonraki sayfanın başlangıcından hemen önceki ayettir (son sayfada 114:6).
     */
    fun ayahRangeForMushafPage(mushafPage: Int): AyahRange {
        val safePage = mushafPage.coerceIn(MIN_MUSHAF_PAGE, TOTAL_MUSHAF_PAGES)
        val startCode = PAGE_START_CODES[safePage]
        val startSurah = startCode / 1000
        val startAyah = startCode % 1000

        val (endSurah, endAyah) = if (safePage >= TOTAL_MUSHAF_PAGES) {
            114 to 6
        } else {
            val nextCode = PAGE_START_CODES[safePage + 1]
            val nextSurah = nextCode / 1000
            val nextAyah = nextCode % 1000
            if (nextAyah > 1) {
                nextSurah to (nextAyah - 1)
            } else {
                val prevSurahNum = (nextSurah - 1).coerceAtLeast(1)
                val prevSurahVerses = QuranCatalog.surahs
                    .getOrNull(prevSurahNum - 1)
                    ?.versesCount
                    ?: 7
                prevSurahNum to prevSurahVerses
            }
        }

        return AyahRange(
            startSurah = startSurah,
            startAyah = startAyah,
            endSurah = endSurah,
            endAyah = endAyah
        )
    }

    /**
     * Verilen (sure, ayet) konumunun uygulamadaki gömülü Diyanet Mushafı PDF'inde
     * karşılık geldiği kesin mushaf sayfasını (0=Fâtiha, 1..604=basılı sayfa) döner.
     * 581..604 arası Amme cüzü sayfa farkı da `PAGE_START_CODES` tablosundan birebir hesaplanır.
     */
    fun mushafPageForAyah(surahNumber: Int, ayahNumber: Int): Int {
        val safeSurah = surahNumber.coerceIn(1, 114)
        val maxAyah = QuranCatalog.surahs.getOrNull(safeSurah - 1)?.versesCount ?: 1
        val safeAyah = ayahNumber.coerceIn(1, maxAyah)
        val targetCode = safeSurah * 1000 + safeAyah

        var matchedPage = MIN_MUSHAF_PAGE
        for (page in MIN_MUSHAF_PAGE..TOTAL_MUSHAF_PAGES) {
            if (PAGE_START_CODES[page] <= targetCode) {
                matchedPage = page
            } else {
                break
            }
        }
        return matchedPage
    }

    /**
     * PDF altbilgisinde basılı olan klasik mushaf sayfa numarası etiketini döner.
     */
    fun printedPageLabel(mushafPage: Int): String {
        val clamped = mushafPage.coerceIn(MIN_MUSHAF_PAGE, TOTAL_MUSHAF_PAGES)
        return if (clamped == 0) "Fâtiha" else clamped.toString()
    }

    /**
     * Alt/üst barda gösterilen standart sayfa rozeti: "Fâtiha" veya "Sayfa X / 604".
     */
    fun pageBadgeLabel(mushafPage: Int): String {
        val clamped = mushafPage.coerceIn(MIN_MUSHAF_PAGE, TOTAL_MUSHAF_PAGES)
        return if (clamped == 0) "Fâtiha" else "Sayfa $clamped / $TOTAL_MUSHAF_PAGES"
    }

    /**
     * Mevcut kayıtlı yer imi veya son okunan sayfayı geçerli aralığa (0..604) koruyarak sığdırır.
     */
    fun normalizeSavedPage(savedPage: Int): Int {
        return savedPage.coerceIn(MIN_MUSHAF_PAGE, TOTAL_MUSHAF_PAGES)
    }
}
