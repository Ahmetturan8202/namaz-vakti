package com.example.data.local

data class QuranSurah(
    val number: Int,
    val nameTr: String,
    val nameAr: String,
    val versesCount: Int,
    val startPage: Int,
    val place: String = "Mekke"
)

data class QuranJuz(
    val number: Int,
    val title: String,
    val startPage: Int
)

object QuranCatalog {

    /**
     * Gömülü Diyanet Mushafı PDF'indeki toplam Kur'an sayfası (Fâtiha + basılı 1..604 = 605).
     * Tüm mushaf sayfaları tamamen çevrimdışı olarak kuran.pdf üzerinden render edilir.
     */
    const val TOTAL_PAGES = QuranPdfPageMapper.TOTAL_MUSHAF_PAGES

    /** Okunaklı metin modu API toplam sayfası (api.alquran.cloud Medine Mushafı). */
    const val TEXT_MODE_TOTAL_PAGES = QuranPdfPageMapper.TEXT_API_TOTAL_PAGES

    val surahs: List<QuranSurah> = listOf(
        QuranSurah(1, "Fâtiha", "الفاتحة", 7, 0, "Mekke"),
        QuranSurah(2, "Bakara", "البقرة", 286, 1, "Medine"),
        QuranSurah(3, "Âl-i İmrân", "آل عمران", 200, 50, "Medine"),
        QuranSurah(4, "Nisâ", "النساء", 176, 77, "Medine"),
        QuranSurah(5, "Mâide", "المائدة", 120, 106, "Medine"),
        QuranSurah(6, "En'âm", "الأنعام", 165, 128, "Mekke"),
        QuranSurah(7, "A'râf", "الأعراف", 206, 151, "Mekke"),
        QuranSurah(8, "Enfâl", "الأنفال", 75, 177, "Medine"),
        QuranSurah(9, "Tevbe", "التوبة", 129, 187, "Medine"),
        QuranSurah(10, "Yûnus", "يونس", 109, 208, "Mekke"),
        QuranSurah(11, "Hûd", "هود", 123, 221, "Mekke"),
        QuranSurah(12, "Yûsuf", "يوسف", 111, 235, "Mekke"),
        QuranSurah(13, "Ra'd", "الرعد", 43, 249, "Medine"),
        QuranSurah(14, "İbrâhîm", "إبراهيم", 52, 255, "Mekke"),
        QuranSurah(15, "Hicr", "الحجر", 99, 262, "Mekke"),
        QuranSurah(16, "Nahl", "النحل", 128, 267, "Mekke"),
        QuranSurah(17, "İsrâ", "الإسراء", 111, 282, "Mekke"),
        QuranSurah(18, "Kehf", "الكهف", 110, 293, "Mekke"),
        QuranSurah(19, "Meryem", "مريم", 98, 305, "Mekke"),
        QuranSurah(20, "Tâhâ", "طه", 135, 312, "Mekke"),
        QuranSurah(21, "Enbiyâ", "الأنبياء", 112, 322, "Mekke"),
        QuranSurah(22, "Hac", "الحج", 78, 332, "Medine"),
        QuranSurah(23, "Mü'minûn", "المؤمنون", 118, 342, "Mekke"),
        QuranSurah(24, "Nûr", "النور", 64, 350, "Medine"),
        QuranSurah(25, "Furkân", "الفرقان", 77, 359, "Mekke"),
        QuranSurah(26, "Şuarâ", "الشعراء", 227, 367, "Mekke"),
        QuranSurah(27, "Neml", "النمل", 93, 377, "Mekke"),
        QuranSurah(28, "Kasas", "القصص", 88, 385, "Mekke"),
        QuranSurah(29, "Ankebût", "العنكبوت", 69, 396, "Mekke"),
        QuranSurah(30, "Rûm", "الروم", 60, 404, "Mekke"),
        QuranSurah(31, "Lokmân", "لقمان", 34, 411, "Mekke"),
        QuranSurah(32, "Secde", "السجدة", 30, 415, "Mekke"),
        QuranSurah(33, "Ahzâb", "الأحزاب", 73, 418, "Medine"),
        QuranSurah(34, "Sebe'", "سبإ", 54, 428, "Mekke"),
        QuranSurah(35, "Fâtır", "فاطر", 45, 434, "Mekke"),
        QuranSurah(36, "Yâsîn", "يس", 83, 440, "Mekke"),
        QuranSurah(37, "Sâffât", "الصافات", 182, 446, "Mekke"),
        QuranSurah(38, "Sâd", "ص", 88, 453, "Mekke"),
        QuranSurah(39, "Zümer", "الزمر", 75, 458, "Mekke"),
        QuranSurah(40, "Mü'min (Gâfir)", "غافر", 85, 467, "Mekke"),
        QuranSurah(41, "Fussilet", "فصلت", 54, 477, "Mekke"),
        QuranSurah(42, "Şûrâ", "الشورى", 53, 483, "Mekke"),
        QuranSurah(43, "Zuhruf", "الزخرف", 89, 489, "Mekke"),
        QuranSurah(44, "Duhân", "الدخان", 59, 496, "Mekke"),
        QuranSurah(45, "Câsiye", "الجاثية", 37, 499, "Mekke"),
        QuranSurah(46, "Ahkâf", "الأحقاف", 35, 502, "Mekke"),
        QuranSurah(47, "Muhammed", "محمد", 38, 507, "Medine"),
        QuranSurah(48, "Fetih", "الفتح", 29, 511, "Medine"),
        QuranSurah(49, "Hucurât", "الحجرات", 18, 515, "Medine"),
        QuranSurah(50, "Kâf", "ق", 45, 518, "Mekke"),
        QuranSurah(51, "Zâriyât", "الذاريات", 60, 520, "Mekke"),
        QuranSurah(52, "Tûr", "الطور", 49, 523, "Mekke"),
        QuranSurah(53, "Necm", "النجم", 62, 526, "Mekke"),
        QuranSurah(54, "Kamer", "القمر", 55, 528, "Mekke"),
        QuranSurah(55, "Rahmân", "الرحمن", 78, 531, "Medine"),
        QuranSurah(56, "Vâkı'a", "الواقعة", 96, 534, "Mekke"),
        QuranSurah(57, "Hadîd", "الحديد", 29, 537, "Medine"),
        QuranSurah(58, "Mücâdele", "المجادلة", 22, 542, "Medine"),
        QuranSurah(59, "Haşr", "الحشر", 24, 545, "Medine"),
        QuranSurah(60, "Mümtehine", "الممتحنة", 13, 549, "Medine"),
        QuranSurah(61, "Saff", "الصف", 14, 551, "Medine"),
        QuranSurah(62, "Cum'a", "الجمعة", 11, 553, "Medine"),
        QuranSurah(63, "Münâfikûn", "المنافقون", 11, 554, "Medine"),
        QuranSurah(64, "Tegâbün", "التغابن", 18, 556, "Medine"),
        QuranSurah(65, "Talâk", "الطلاق", 12, 558, "Medine"),
        QuranSurah(66, "Tahrîm", "التحريم", 12, 560, "Medine"),
        QuranSurah(67, "Mülk (Tebâreke)", "الملك", 30, 562, "Mekke"),
        QuranSurah(68, "Kalem", "القلم", 52, 564, "Mekke"),
        QuranSurah(69, "Hâkka", "الحاقة", 52, 566, "Mekke"),
        QuranSurah(70, "Me'âric", "المعارج", 44, 568, "Mekke"),
        QuranSurah(71, "Nûh", "نوح", 28, 570, "Mekke"),
        QuranSurah(72, "Cin", "الجن", 28, 572, "Mekke"),
        QuranSurah(73, "Müzzemmil", "المزمل", 20, 574, "Mekke"),
        QuranSurah(74, "Müddessir", "المدثر", 56, 575, "Mekke"),
        QuranSurah(75, "Kıyâme", "القيامة", 40, 577, "Mekke"),
        QuranSurah(76, "İnsân", "الإنسان", 31, 578, "Medine"),
        QuranSurah(77, "Mürselât", "المرسلات", 50, 580, "Mekke"),
        QuranSurah(78, "Nebe' (Amme)", "النبإ", 40, 582, "Mekke"),
        QuranSurah(79, "Nâzi'ât", "النازعات", 46, 583, "Mekke"),
        QuranSurah(80, "Abese", "عبس", 42, 585, "Mekke"),
        QuranSurah(81, "Tekvîr", "التكوير", 29, 586, "Mekke"),
        QuranSurah(82, "İnfitâr", "الانفطار", 19, 587, "Mekke"),
        QuranSurah(83, "Mutaffifîn", "المطففين", 36, 587, "Mekke"),
        QuranSurah(84, "İnşikâk", "الانشقاق", 25, 589, "Mekke"),
        QuranSurah(85, "Bürûc", "البروج", 22, 590, "Mekke"),
        QuranSurah(86, "Târık", "الطارق", 17, 591, "Mekke"),
        QuranSurah(87, "A'lâ", "الأعلى", 19, 591, "Mekke"),
        QuranSurah(88, "Gâşiye", "الغاشية", 26, 592, "Mekke"),
        QuranSurah(89, "Fecr", "الفجر", 30, 593, "Mekke"),
        QuranSurah(90, "Beled", "البلد", 20, 594, "Mekke"),
        QuranSurah(91, "Şems", "الشمس", 15, 595, "Mekke"),
        QuranSurah(92, "Leyl", "الليل", 21, 595, "Mekke"),
        QuranSurah(93, "Duhâ", "الضحى", 11, 596, "Mekke"),
        QuranSurah(94, "İnşirâh", "الشرح", 8, 596, "Mekke"),
        QuranSurah(95, "Tîn", "التين", 8, 597, "Mekke"),
        QuranSurah(96, "Alak", "العلق", 19, 597, "Mekke"),
        QuranSurah(97, "Kadir", "القدر", 5, 598, "Mekke"),
        QuranSurah(98, "Beyyine", "البينة", 8, 598, "Medine"),
        QuranSurah(99, "Zilzâl", "الزلزلة", 8, 599, "Medine"),
        QuranSurah(100, "Âdiyât", "العاديات", 11, 599, "Mekke"),
        QuranSurah(101, "Kâri'a", "القارعة", 11, 600, "Mekke"),
        QuranSurah(102, "Tekâsür", "التكاثر", 8, 600, "Mekke"),
        QuranSurah(103, "Asr", "العصر", 3, 601, "Mekke"),
        QuranSurah(104, "Hümeze", "الهمزة", 9, 601, "Mekke"),
        QuranSurah(105, "Fîl", "الفيل", 5, 601, "Mekke"),
        QuranSurah(106, "Kureyş", "قريش", 4, 602, "Mekke"),
        QuranSurah(107, "Mâ'ûn", "الماعون", 7, 602, "Mekke"),
        QuranSurah(108, "Kevser", "الكوثر", 3, 602, "Mekke"),
        QuranSurah(109, "Kâfirûn", "الكافرون", 6, 603, "Mekke"),
        QuranSurah(110, "Nasr", "النصر", 3, 603, "Medine"),
        QuranSurah(111, "Tebbet", "المسد", 5, 603, "Mekke"),
        QuranSurah(112, "İhlâs", "الإخلاص", 4, 604, "Mekke"),
        QuranSurah(113, "Felak", "الفلق", 5, 604, "Mekke"),
        QuranSurah(114, "Nâs", "الناس", 6, 604, "Mekke")
    )

    val juzs: List<QuranJuz> = (1..30).map { juzNum ->
        val startPage = when (juzNum) {
            1 -> 1
            else -> 2 + (juzNum - 1) * 20
        }
        QuranJuz(
            number = juzNum,
            title = "$juzNum. Cüz",
            startPage = startPage
        )
    }

    fun getSurahForPage(page: Int): QuranSurah {
        val clamped = page.coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, TOTAL_PAGES)
        var current = surahs.first()
        for (surah in surahs) {
            if (surah.startPage <= clamped) {
                current = surah
            } else {
                break
            }
        }
        return current
    }

    fun getJuzForPage(page: Int): Int {
        val clamped = page.coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, TOTAL_PAGES)
        return when {
            clamped <= 21 -> 1
            else -> (((clamped - 2) / 20) + 1).coerceIn(1, 30)
        }
    }
}
