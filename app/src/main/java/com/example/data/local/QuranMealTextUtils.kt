package com.example.data.local

import com.example.data.local.entity.QuranMealEntity
import org.json.JSONObject
import java.text.Normalizer

object QuranMealTextUtils {

    const val EXPECTED_SURAH_COUNT = 114
    const val EXPECTED_TOTAL_AYAH_COUNT = 6236
    const val MEAL_API_URL = "https://api.alquran.cloud/v1/quran/tr.diyanet"
    const val MEAL_SOURCE_LABEL = "Diyanet meali"
    const val EMPTY_MEAL_FALLBACK = "Bu ayetin meali önceki ayetle birlikte verilmiştir"

    private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Türkçe duyarlı arama normalizasyonu:
     * İ/i/I/ı/î -> i, â -> a, û -> u, ç -> c, ş -> s, ğ -> g, ö -> o, ü -> u
     */
    fun normalizeForSearch(input: String): String {
        if (input.isBlank()) return ""
        val preMapped = buildString(input.length) {
            for (ch in input) {
                when (ch) {
                    'İ', 'I', 'ı', 'i', 'î', 'Î', 'ï', 'Ï', 'í', 'Í' -> append('i')
                    'â', 'Â', 'á', 'Á', 'à', 'À', 'ä', 'Ä', 'ã', 'Ã' -> append('a')
                    'û', 'Û', 'ü', 'Ü', 'ú', 'Ú', 'ù', 'Ù' -> append('u')
                    'ç', 'Ç' -> append('c')
                    'ş', 'Ş' -> append('s')
                    'ğ', 'Ğ' -> append('g')
                    'ö', 'Ö', 'ô', 'Ô', 'ó', 'Ó', 'ò', 'Ò' -> append('o')
                    'ê', 'Ê', 'é', 'É', 'è', 'È', 'ë', 'Ë' -> append('e')
                    '\'', '\u2019', '\u2018', '\u02BC', '`' -> { /* kesme işaretini yoksay */ }
                    else -> append(ch.lowercaseChar())
                }
            }
        }
        val decomposed = Normalizer.normalize(preMapped, Normalizer.Form.NFD)
        val stripped = COMBINING_MARKS_REGEX.replace(decomposed, "")
        return WHITESPACE_REGEX.replace(stripped.trim(), " ")
    }

    /**
     * SQLite LIKE özel karakterlerini (%, _, \) kaçış karakteri ile korur (`ESCAPE '\'`).
     */
    fun escapeLikePattern(normalizedQuery: String): String {
        if (normalizedQuery.isEmpty()) return ""
        return buildString(normalizedQuery.length) {
            for (ch in normalizedQuery) {
                if (ch == '\\' || ch == '%' || ch == '_') {
                    append('\\')
                }
                append(ch)
            }
        }
    }

    /**
     * Orijinal metin içinde normalize edilmiş sorgunun karakter aralıklarını bulur.
     * Vurgulama (SpanStyle) için birebir orijinal indeksleri döner.
     */
    fun findHighlightRanges(originalText: String, rawQuery: String): List<IntRange> {
        val normQuery = normalizeForSearch(rawQuery)
        if (normQuery.isBlank() || originalText.isBlank()) return emptyList()

        val normBuilder = StringBuilder(originalText.length)
        val indexMap = ArrayList<Int>(originalText.length)

        for (i in originalText.indices) {
            val ch = originalText[i]
            val mapped = normalizeSingleChar(ch)
            for (mc in mapped) {
                normBuilder.append(mc)
                indexMap.add(i)
            }
        }

        val normText = normBuilder.toString()
        val ranges = mutableListOf<IntRange>()
        var searchFrom = 0
        while (searchFrom <= normText.length - normQuery.length) {
            val matchIndex = normText.indexOf(normQuery, startIndex = searchFrom)
            if (matchIndex < 0) break
            val startOrig = indexMap[matchIndex]
            val endOrig = indexMap[matchIndex + normQuery.length - 1]
            ranges.add(startOrig..endOrig)
            searchFrom = matchIndex + normQuery.length
        }
        return ranges
    }

    private fun normalizeSingleChar(ch: Char): String {
        return when (ch) {
            'İ', 'I', 'ı', 'i', 'î', 'Î', 'ï', 'Ï', 'í', 'Í' -> "i"
            'â', 'Â', 'á', 'Á', 'à', 'À', 'ä', 'Ä', 'ã', 'Ã' -> "a"
            'û', 'Û', 'ü', 'Ü', 'ú', 'Ú', 'ù', 'Ù' -> "u"
            'ç', 'Ç' -> "c"
            'ş', 'Ş' -> "s"
            'ğ', 'Ğ' -> "g"
            'ö', 'Ö', 'ô', 'Ô', 'ó', 'Ó', 'ò', 'Ò' -> "o"
            'ê', 'Ê', 'é', 'É', 'è', 'È', 'ë', 'Ë' -> "e"
            '\'', '\u2019', '\u2018', '\u02BC', '`' -> ""
            else -> {
                val lowered = ch.lowercaseChar().toString()
                val nfd = Normalizer.normalize(lowered, Normalizer.Form.NFD)
                COMBINING_MARKS_REGEX.replace(nfd, "")
            }
        }
    }

    fun displayTextOrFallback(rawText: String?): String {
        return rawText?.trim()?.takeIf { it.isNotEmpty() } ?: EMPTY_MEAL_FALLBACK
    }

    /**
     * `api.alquran.cloud/v1/quran/tr.diyanet` JSON yanıtını ayrıştırır ve
     * tam olarak 114 sure / 6236 ayet içermiyorsa reddeder.
     */
    fun parseFullMealResponse(jsonBody: String): Result<List<QuranMealEntity>> {
        return try {
            val root = JSONObject(jsonBody)
            if (root.optInt("code", 0) != 200) {
                return Result.failure(IllegalStateException("Meal yanıt kodu geçersiz."))
            }
            val data = root.optJSONObject("data")
                ?: return Result.failure(IllegalStateException("Meal verisi bulunamadı."))
            val surahs = data.optJSONArray("surahs")
                ?: return Result.failure(IllegalStateException("Sure listesi bulunamadı."))
            if (surahs.length() != EXPECTED_SURAH_COUNT) {
                return Result.failure(
                    IllegalStateException("Eksik sure verisi (${surahs.length()}/$EXPECTED_SURAH_COUNT).")
                )
            }

            val entities = ArrayList<QuranMealEntity>(EXPECTED_TOTAL_AYAH_COUNT)
            for (s in 0 until surahs.length()) {
                val surahObj = surahs.getJSONObject(s)
                val surahNumber = surahObj.optInt("number", 0)
                if (surahNumber !in 1..EXPECTED_SURAH_COUNT) {
                    return Result.failure(IllegalStateException("Geçersiz sure numarası: $surahNumber"))
                }
                val ayahs = surahObj.optJSONArray("ayahs")
                    ?: return Result.failure(IllegalStateException("$surahNumber. sure ayetleri eksik."))
                for (a in 0 until ayahs.length()) {
                    val ayahObj = ayahs.getJSONObject(a)
                    val ayahNumber = ayahObj.optInt("numberInSurah", 0)
                    if (ayahNumber <= 0) {
                        return Result.failure(IllegalStateException("Geçersiz ayet numarası ($surahNumber)."))
                    }
                    val rawText = ayahObj.optString("text", "").trim()
                    entities.add(
                        QuranMealEntity(
                            surahNumber = surahNumber,
                            ayahNumber = ayahNumber,
                            text = rawText,
                            searchText = normalizeForSearch(rawText)
                        )
                    )
                }
            }

            if (entities.size != EXPECTED_TOTAL_AYAH_COUNT) {
                return Result.failure(
                    IllegalStateException(
                        "Eksik meal indirildi (${entities.size}/$EXPECTED_TOTAL_AYAH_COUNT ayet). Lütfen tekrar deneyin."
                    )
                )
            }
            Result.success(entities)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Meal verisi ayrıştırılamadı: ${e.message ?: "bilinmeyen hata"}", e))
        }
    }
}
