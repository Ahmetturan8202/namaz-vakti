package com.example.data.local

import org.json.JSONArray
import org.json.JSONObject

data class QuranAyahItem(
    val numberInQuran: Int,
    val numberInSurah: Int,
    val surahNumber: Int,
    val surahNameAr: String,
    val text: String,
    val juz: Int
)

/**
 * api.alquran.cloud/v1/page/{n}/quran-uthmani ve /v1/surah/{n}/quran-uthmani
 * JSON yanıtlarını güvenli şekilde ayrıştıran ve Doğu Arapça ayet numarası biçimlendirmesi sağlayan yardımcı.
 */
object QuranTextParser {

    private const val BISMILLAH_PREFIX = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"
    private const val BISMILLAH_ALT = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"

    /**
     * API yanıt gövdesini (`{"code":200,"data":{"ayahs":[...]}}`) ham ayahs JSON dizisine dönüştürür.
     * Hem `/v1/page/{n}` (her ayette `surah` nesnesi) hem `/v1/surah/{n}` (üst `data` içinde `number`/`name`)
     * formatlarını destekler.
     */
    fun extractAyahsJsonFromApiResponse(responseBody: String): String? {
        return try {
            val root = JSONObject(responseBody)
            if (root.optInt("code", 0) != 200) return null
            val data = root.optJSONObject("data") ?: return null
            val ayahs = data.optJSONArray("ayahs") ?: return null
            if (ayahs.length() == 0) return null

            val parentSurahNum = data.optInt("number", 0)
            val parentSurahName = data.optString("name", "")

            val compact = JSONArray()
            for (i in 0 until ayahs.length()) {
                val obj = ayahs.getJSONObject(i)
                val surah = obj.optJSONObject("surah")
                val sn = surah?.optInt("number", parentSurahNum) ?: parentSurahNum
                val sa = surah?.optString("name", parentSurahName)?.ifBlank { parentSurahName } ?: parentSurahName
                val entry = JSONObject().apply {
                    put("n", obj.optInt("number", 0))
                    put("ns", obj.optInt("numberInSurah", 0))
                    put("sn", sn)
                    put("sa", sa)
                    put("t", obj.optString("text", "").trim())
                    put("j", obj.optInt("juz", 1))
                }
                compact.put(entry)
            }
            compact.toString()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Room'da saklanan kompakt JSON dizisini ayet listesine dönüştürür.
     */
    fun parseCachedAyahs(ayahsJson: String): List<QuranAyahItem> {
        return try {
            val arr = JSONArray(ayahsJson)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val surahNumber = obj.optInt("sn", 0)
                    val numberInSurah = obj.optInt("ns", 0)
                    val rawText = obj.optString("t", "").trim()
                    val cleanedText = stripLeadingBismillahIfNeeded(rawText, surahNumber, numberInSurah)
                    add(
                        QuranAyahItem(
                            numberInQuran = obj.optInt("n", 0),
                            numberInSurah = numberInSurah,
                            surahNumber = surahNumber,
                            surahNameAr = obj.optString("sa", ""),
                            text = cleanedText,
                            juz = obj.optInt("j", 1)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Birleşik sure ayet listesinden verilen `AyahRange` sınırları içinde kalan ayetleri süzer.
     */
    fun filterByRange(
        ayahs: List<QuranAyahItem>,
        range: QuranPdfPageMapper.AyahRange
    ): List<QuranAyahItem> {
        return ayahs.filter { range.contains(it.surahNumber, it.numberInSurah) }
    }

    /**
     * Fâtiha (1) ve Tevbe (9) hariç diğer surelerin 1. ayetlerinin başında
     * API'nin eklediği Besmele'yi ayırır; UI ayrı Besmele başlığı gösterebilsin.
     */
    fun stripLeadingBismillahIfNeeded(text: String, surahNumber: Int, numberInSurah: Int): String {
        if (numberInSurah != 1 || surahNumber == 1 || surahNumber == 9) return text
        val trimmed = text.trimStart('\uFEFF', ' ')
        return when {
            trimmed.startsWith(BISMILLAH_PREFIX) -> trimmed.removePrefix(BISMILLAH_PREFIX).trim()
            trimmed.startsWith(BISMILLAH_ALT) -> trimmed.removePrefix(BISMILLAH_ALT).trim()
            else -> trimmed
        }
    }

    /**
     * 123 -> ١٢٣ (Doğu Arapça rakamlar).
     */
    fun toArabicIndicDigits(number: Int): String {
        val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        return number.toString().map { ch ->
            if (ch in '0'..'9') arabicDigits[ch - '0'] else ch
        }.joinToString("")
    }

    /**
     * Okunaklı ayet sonu işareti: ﴿١﴾
     */
    fun formatAyahMarker(numberInSurah: Int): String {
        return "\uFD3F${toArabicIndicDigits(numberInSurah)}\uFD3E"
    }
}
