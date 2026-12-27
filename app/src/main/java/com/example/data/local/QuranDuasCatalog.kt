package com.example.data.local

data class QuranDuaRef(
    val id: String,
    val topic: String,
    val surahNumber: Int,
    val startAyah: Int,
    val endAyah: Int = startAyah
) {
    val referenceLabel: String
        get() {
            val surahName = QuranCatalog.surahs.firstOrNull { it.number == surahNumber }?.nameTr
                ?: "$surahNumber. Sure"
            return if (startAyah == endAyah) {
                "$surahName $surahNumber:$startAyah"
            } else {
                "$surahName $surahNumber:$startAyah-$endAyah"
            }
        }
}

data class QuranDuaTopicGroup(
    val topic: String,
    val refs: List<QuranDuaRef>
)

/**
 * Kur'an'dan dualar: SADECE ayet referansları içerir.
 * Arapça metin api.alquran.cloud'dan, Türkçe meal quran_meal (Diyanet meali) tablosundan yüklenir.
 */
object QuranDuasCatalog {

    val entries: List<QuranDuaRef> = listOf(
        // Hidayet ve sebat
        QuranDuaRef("hidayet_3_8", "Hidayet ve sebat", 3, 8),
        QuranDuaRef("hidayet_1_6_7", "Hidayet ve sebat", 1, 6, 7),

        // Bağışlanma
        QuranDuaRef("bagislanma_7_23", "Bağışlanma", 7, 23),
        QuranDuaRef("bagislanma_21_87", "Bağışlanma", 21, 87),
        QuranDuaRef("bagislanma_23_118", "Bağışlanma", 23, 118),
        QuranDuaRef("bagislanma_3_147", "Bağışlanma", 3, 147),

        // Dünya ve ahiret iyiliği
        QuranDuaRef("iyilik_2_201", "Dünya ve ahiret iyiliği", 2, 201),
        QuranDuaRef("iyilik_2_286", "Dünya ve ahiret iyiliği", 2, 286),

        // Aile ve çocuklar
        QuranDuaRef("aile_14_40_41", "Aile ve çocuklar", 14, 40, 41),
        QuranDuaRef("aile_25_74", "Aile ve çocuklar", 25, 74),
        QuranDuaRef("aile_17_24", "Aile ve çocuklar", 17, 24),
        QuranDuaRef("aile_46_15", "Aile ve çocuklar", 46, 15),

        // İlim ve kolaylık
        QuranDuaRef("ilim_20_114", "İlim ve kolaylık", 20, 114),
        QuranDuaRef("ilim_20_25_28", "İlim ve kolaylık", 20, 25, 28),

        // Şükür
        QuranDuaRef("sukur_27_19", "Şükür", 27, 19),

        // Kardeşlik
        QuranDuaRef("kardeslik_59_10", "Kardeşlik", 59, 10),

        // Korunma
        QuranDuaRef("korunma_113_1_5", "Korunma", 113, 1, 5),
        QuranDuaRef("korunma_114_1_6", "Korunma", 114, 1, 6),
        QuranDuaRef("korunma_23_97_98", "Korunma", 23, 97, 98),

        // Sabır ve güven
        QuranDuaRef("sabir_2_250", "Sabır ve güven", 2, 250),
        QuranDuaRef("sabir_3_173", "Sabır ve güven", 3, 173),
        QuranDuaRef("sabir_9_129", "Sabır ve güven", 9, 129)
    )

    val topics: List<String> = entries.map { it.topic }.distinct()

    fun groupedByTopic(onlyFavorites: Set<String>? = null): List<QuranDuaTopicGroup> {
        val source = if (onlyFavorites == null) entries else entries.filter { it.id in onlyFavorites }
        return topics.mapNotNull { topic ->
            val refs = source.filter { it.topic == topic }
            if (refs.isEmpty()) null else QuranDuaTopicGroup(topic, refs)
        }
    }
}
