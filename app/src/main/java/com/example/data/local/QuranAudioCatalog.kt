package com.example.data.local

data class QuranReciter(
    val id: String,
    val displayName: String,
    val folder: String,
    val qualityLabel: String
)

enum class QuranRepeatMode(val label: String) {
    OFF("Kapalı"),
    AYAH("Ayet"),
    SURAH("Sure")
}

enum class QuranSleepTimerOption(val label: String, val durationMinutes: Int?) {
    OFF("Kapalı", null),
    MIN_15("15 dk", 15),
    MIN_30("30 dk", 30),
    MIN_60("60 dk", 60),
    END_OF_SURAH("Sure sonu", -1)
}

data class QuranAudioPosition(
    val surahNumber: Int,
    val ayahNumber: Int,
    val isBasmala: Boolean = false
)

object QuranAudioCatalog {

    const val BASE_URL = "https://everyayah.com/data"
    const val MAX_CACHE_BYTES: Long = 300L * 1024L * 1024L

    val SPEED_OPTIONS: List<Float> = listOf(0.75f, 1.0f, 1.25f)

    val reciters: List<QuranReciter> = listOf(
        QuranReciter(
            id = "alafasy",
            displayName = "Mişari Raşid el-Afasi",
            folder = "Alafasy_128kbps",
            qualityLabel = "128 kbps"
        ),
        QuranReciter(
            id = "abdul_basit",
            displayName = "Abdülbasit Abdüssamed",
            folder = "Abdul_Basit_Murattal_192kbps",
            qualityLabel = "192 kbps"
        ),
        QuranReciter(
            id = "husary",
            displayName = "Mahmud Halil el-Husari",
            folder = "Husary_128kbps",
            qualityLabel = "128 kbps"
        ),
        QuranReciter(
            id = "sudais",
            displayName = "Abdurrahman es-Sudeys",
            folder = "Abdurrahmaan_As-Sudais_192kbps",
            qualityLabel = "192 kbps"
        )
    )

    val defaultReciter: QuranReciter = reciters.first()

    fun findReciter(id: String?): QuranReciter {
        if (id.isNullOrBlank()) return defaultReciter
        return reciters.firstOrNull { it.id == id || it.folder == id } ?: defaultReciter
    }

    fun buildAyahAudioUrl(reciterFolder: String, surahNumber: Int, ayahNumber: Int): String {
        val safeSurah = surahNumber.coerceIn(1, 114).toString().padStart(3, '0')
        val maxAyah = QuranCatalog.surahs.firstOrNull { it.number == surahNumber.coerceIn(1, 114) }?.versesCount ?: 1
        val safeAyah = ayahNumber.coerceIn(1, maxAyah).toString().padStart(3, '0')
        return "$BASE_URL/$reciterFolder/$safeSurah$safeAyah.mp3"
    }

    fun buildBasmalaUrl(reciterFolder: String): String {
        return "$BASE_URL/$reciterFolder/001001.mp3"
    }

    /**
     * Fâtiha (1) ve Tevbe (9) hariç her surenin başında besmele okunur.
     * Besmele ayet numarası sayılmaz.
     */
    fun shouldPlayBasmala(surahNumber: Int): Boolean {
        return surahNumber in 1..114 && surahNumber != 1 && surahNumber != 9
    }

    fun ayahCountForSurah(surahNumber: Int): Int {
        return QuranCatalog.surahs.firstOrNull { it.number == surahNumber }?.versesCount ?: 0
    }

    fun buildSurahQueue(surahNumber: Int, includeBasmalaIfEligible: Boolean = true): List<QuranAudioPosition> {
        val count = ayahCountForSurah(surahNumber)
        if (count <= 0) return emptyList()
        val list = mutableListOf<QuranAudioPosition>()
        if (includeBasmalaIfEligible && shouldPlayBasmala(surahNumber)) {
            list.add(QuranAudioPosition(surahNumber = surahNumber, ayahNumber = 0, isBasmala = true))
        }
        for (ayah in 1..count) {
            list.add(QuranAudioPosition(surahNumber = surahNumber, ayahNumber = ayah, isBasmala = false))
        }
        return list
    }

    fun nextAyah(surahNumber: Int, ayahNumber: Int): QuranAudioPosition? {
        val currentSurah = surahNumber.coerceIn(1, 114)
        val count = ayahCountForSurah(currentSurah)
        if (count <= 0) return null
        if (ayahNumber < count) {
            return QuranAudioPosition(currentSurah, (ayahNumber + 1).coerceAtLeast(1))
        }
        return if (currentSurah < 114) {
            QuranAudioPosition(currentSurah + 1, 1)
        } else {
            null
        }
    }

    fun previousAyah(surahNumber: Int, ayahNumber: Int): QuranAudioPosition? {
        val currentSurah = surahNumber.coerceIn(1, 114)
        if (ayahNumber > 1) {
            return QuranAudioPosition(currentSurah, ayahNumber - 1)
        }
        return if (currentSurah > 1) {
            val prevSurah = currentSurah - 1
            val prevCount = ayahCountForSurah(prevSurah)
            QuranAudioPosition(prevSurah, prevCount.coerceAtLeast(1))
        } else {
            null
        }
    }

    fun computeSleepTimerTargetMillis(
        option: QuranSleepTimerOption,
        nowMillis: Long
    ): Long? {
        val mins = option.durationMinutes ?: return null
        if (mins <= 0) return null
        return nowMillis + mins * 60_000L
    }

    fun isSleepTimerExpired(
        option: QuranSleepTimerOption,
        targetMillis: Long?,
        nowMillis: Long
    ): Boolean {
        if (option == QuranSleepTimerOption.OFF || option == QuranSleepTimerOption.END_OF_SURAH) {
            return false
        }
        val target = targetMillis ?: return false
        return nowMillis >= target
    }

    fun shouldStopAtEndOfSurah(option: QuranSleepTimerOption): Boolean {
        return option == QuranSleepTimerOption.END_OF_SURAH
    }

    fun formatSpeedLabel(speed: Float): String {
        return when (speed) {
            0.75f -> "0,75x"
            1.25f -> "1,25x"
            else -> "1,0x"
        }
    }
}
