package com.example.data.local

import java.time.LocalDate

data class DailyVerseSpec(
    val surahNumber: Int,
    val ayahNumber: Int,
    val fallbackArabic: String
) {
    val verseKey: String get() = "$surahNumber:$ayahNumber"

    val surahNameTr: String
        get() = QuranCatalog.surahs.getOrNull(surahNumber - 1)?.nameTr ?: "$surahNumber. Sure"

    val surahNameAr: String
        get() = QuranCatalog.surahs.getOrNull(surahNumber - 1)?.nameAr.orEmpty()

    val mushafPage: Int
        get() = DailyVerseCatalog.findMushafPageForAyah(surahNumber, ayahNumber)
}

/**
 * Tarihe göre deterministik olarak günlük seçilen ayet kataloğu.
 * Sayfa numaraları QuranPdfPageMapper ile birebir çözülür.
 */
object DailyVerseCatalog {

    val ENTRIES: List<DailyVerseSpec> = listOf(
        DailyVerseSpec(2, 152, "فَٱذْكُرُونِىٓ أَذْكُرْكُمْ وَٱشْكُرُوا۟ لِى وَلَا تَكْفُرُونِ"),
        DailyVerseSpec(2, 153, "يَٰٓأَيُّهَا ٱلَّذِينَ ءَامَنُوا۟ ٱسْتَعِينُوا۟ بِٱلصَّبْرِ وَٱلصَّلَوٰةِ ۚ إِنَّ ٱللَّهَ مَعَ ٱلصَّٰبِرِينَ"),
        DailyVerseSpec(2, 186, "وَإِذَا سَأَلَكَ عِبَادِى عَنِّى فَإِنِّى قَرِيبٌ ۖ أُجِيبُ دَعْوَةَ ٱلدَّاعِ إِذَا دَعَانِ"),
        DailyVerseSpec(2, 286, "لَا يُكَلِّفُ ٱللَّهُ نَفْسًا إِلَّا وُسْعَهَا"),
        DailyVerseSpec(3, 139, "وَلَا تَهِنُوا۟ وَلَا تَحْزَنُوا۟ وَأَنتُمُ ٱلْأَعْلَوْنَ إِن كُنتُم مُّؤْمِنِينَ"),
        DailyVerseSpec(3, 159, "فَإِذَا عَزَمْتَ فَتَوَكَّلْ عَلَى ٱللَّهِ ۚ إِنَّ ٱللَّهَ يُحِبُّ ٱلْمُتَوَكِّلِينَ"),
        DailyVerseSpec(3, 173, "حَسْبُنَا ٱللَّهُ وَنِعْمَ ٱلْوَكِيلُ"),
        DailyVerseSpec(3, 200, "يَٰٓأَيُّهَا ٱلَّذِينَ ءَامَنُوا۟ ٱصْبِرُوا۟ وَصَابِرُوا۟ وَرَابِطُوا۟ وَٱتَّقُوا۟ ٱللَّهَ لَعَلَّكُمْ تُفْلِحُونَ"),
        DailyVerseSpec(5, 2, "وَتَعَاوَنُوا۟ عَلَى ٱلْبِرِّ وَٱلتَّقْوَىٰ ۖ وَلَا تَعَاوَنُوا۟ عَلَى ٱلْإِثْمِ وَٱلْعُدْوَٰنِ"),
        DailyVerseSpec(6, 162, "قُلْ إِنَّ صَلَاتِى وَنُسُكِى وَمَحْيَاىَ وَمَمَاتِى لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ"),
        DailyVerseSpec(7, 56, "إِنَّ رَحْمَتَ ٱللَّهِ قَرِيبٌ مِّنَ ٱلْمُحْسِنِينَ"),
        DailyVerseSpec(8, 46, "وَٱصْبِرُوٓا۟ ۚ إِنَّ ٱللَّهَ مَعَ ٱلصَّٰبِرِينَ"),
        DailyVerseSpec(9, 40, "لَا تَحْزَنْ إِنَّ ٱللَّهَ مَعَنَا"),
        DailyVerseSpec(9, 51, "قُل لَّن يُصِيبَنَآ إِلَّا مَا كَتَبَ ٱللَّهُ لَنَا هُوَ مَوْلَىٰنَا"),
        DailyVerseSpec(11, 88, "وَمَا تَوْفِيقِىٓ إِلَّا بِٱللَّهِ ۚ عَلَيْهِ تَوَكَّلْتُ وَإِلَيْهِ أُنِيبُ"),
        DailyVerseSpec(13, 28, "أَلَا بِذِكْرِ ٱللَّهِ تَطْمَئِنُّ ٱلْقُلُوبُ"),
        DailyVerseSpec(14, 7, "لَئِن شَكَرْتُمْ لَأَزِيدَنَّكُمْ"),
        DailyVerseSpec(16, 90, "إِنَّ ٱللَّهَ يَأْمُرُ بِٱلْعَدْلِ وَٱلْإِحْسَٰنِ وَإِيتَآىِٕ ذِى ٱلْقُرْبَىٰ"),
        DailyVerseSpec(16, 97, "مَنْ عَمِلَ صَٰلِحًا مِّن ذَكَرٍ أَوْ أُنثَىٰ وَهُوَ مُؤْمِنٌ فَلَنُحْيِيَنَّهُۥ حَيَوٰةً طَيِّبَةً"),
        DailyVerseSpec(17, 78, "أَقِمِ ٱلصَّلَوٰةَ لِدُلُوكِ ٱلشَّمْسِ إِلَىٰ غَسَقِ ٱلَّيْلِ وَقُرْءَانَ ٱلْفَجْرِ"),
        DailyVerseSpec(17, 82, "وَنُنَزِّلُ مِنَ ٱلْقُرْءَانِ مَا هُوَ شِفَآءٌ وَرَحْمَةٌ لِّلْمُؤْمِنِينَ"),
        DailyVerseSpec(20, 114, "وَقُل رَّبِّ زِدْنِى عِلْمًا"),
        DailyVerseSpec(21, 87, "لَّآ إِلَٰهَ إِلَّآ أَنتَ سُبْحَٰنَكَ إِنِّى كُنتُ مِنَ ٱلظَّٰلِمِينَ"),
        DailyVerseSpec(23, 118, "وَقُل رَّبِّ ٱغْفِرْ وَٱرْحَمْ وَأَنتَ خَيْرُ ٱلرَّٰحِمِينَ"),
        DailyVerseSpec(24, 35, "ٱللَّهُ نُورُ ٱلسَّمَٰوَٰتِ وَٱلْأَرْضِ"),
        DailyVerseSpec(29, 45, "إِنَّ ٱلصَّلَوٰةَ تَنْهَىٰ عَنِ ٱلْفَحْشَآءِ وَٱلْمُنكَرِ ۗ وَلَذِكْرُ ٱللَّهِ أَكْبَرُ"),
        DailyVerseSpec(29, 69, "وَٱلَّذِينَ جَٰهَدُوا۟ فِينَا لَنَهْدِيَنَّهُمْ سُبُلَنَا ۚ وَإِنَّ ٱللَّهَ لَمَعَ ٱلْمُحْسِنِينَ"),
        DailyVerseSpec(31, 17, "يَٰبُنَىَّ أَقِمِ ٱلصَّلَوٰةَ وَأْمُرْ بِٱلْمَعْرُوفِ وَٱنْهَ عَنِ ٱلْمُنكَرِ وَٱصْبِرْ عَلَىٰ مَآ أَصَابَكَ"),
        DailyVerseSpec(33, 41, "يَٰٓأَيُّهَا ٱلَّذِينَ ءَامَنُوا۟ ٱذْكُرُوا۟ ٱللَّهَ ذِكْرًا كَثِيرًا"),
        DailyVerseSpec(39, 53, "قُلْ يَٰعِبَادِىَ ٱلَّذِينَ أَسْرَفُوا۟ عَلَىٰٓ أَنفُسِهِمْ لَا تَقْنَطُوا۟ مِن رَّحْمَةِ ٱللَّهِ"),
        DailyVerseSpec(40, 60, "وَقَالَ رَبُّكُمُ ٱدْعُونِىٓ أَسْتَجِبْ لَكُمْ"),
        DailyVerseSpec(42, 43, "وَلَمَن صَبَرَ وَغَفَرَ إِنَّ ذَٰلِكَ لَمِنْ عَزْمِ ٱلْأُمُورِ"),
        DailyVerseSpec(49, 13, "إِنَّ أَكْرَمَكُمْ عِندَ ٱللَّهِ أَتْقَىٰكُمْ"),
        DailyVerseSpec(55, 60, "هَلْ جَزَآءُ ٱلْإِحْسَٰنِ إِلَّا ٱلْإِحْسَٰنُ"),
        DailyVerseSpec(57, 4, "وَهُوَ مَعَكُمْ أَيْنَ مَا كُنتُمْ ۚ وَٱللَّهُ بِمَا تَعْمَلُونَ بَصِيرٌ"),
        DailyVerseSpec(59, 18, "يَٰٓأَيُّهَا ٱلَّذِينَ ءَامَنُوا۟ ٱتَّقُوا۟ ٱللَّهَ وَلْتَنظُرْ نَفْسٌ مَّا قَدَّمَتْ لِغَدٍ"),
        DailyVerseSpec(65, 3, "وَمَن يَتَوَكَّلْ عَلَى ٱللَّهِ فَهُوَ حَسْبُهُۥ"),
        DailyVerseSpec(94, 5, "فَإِنَّ مَعَ ٱلْعُسْرِ يُسْرًا"),
        DailyVerseSpec(94, 6, "إِنَّ مَعَ ٱلْعُسْرِ يُسْرًا"),
        DailyVerseSpec(112, 1, "قُلْ هُوَ ٱللَّهُ أَحَدٌ")
    )

    fun selectVerseForDate(date: LocalDate = LocalDate.now()): DailyVerseSpec {
        val epochDay = date.toEpochDay()
        val idx = Math.floorMod(epochDay, ENTRIES.size.toLong()).toInt()
        return ENTRIES[idx]
    }

    fun findMushafPageForAyah(surahNumber: Int, ayahNumber: Int): Int {
        for (page in QuranPdfPageMapper.MIN_MUSHAF_PAGE..QuranPdfPageMapper.TOTAL_MUSHAF_PAGES) {
            if (QuranPdfPageMapper.ayahRangeForMushafPage(page).contains(surahNumber, ayahNumber)) {
                return page
            }
        }
        return QuranCatalog.surahs.getOrNull(surahNumber - 1)?.startPage ?: 0
    }
}
