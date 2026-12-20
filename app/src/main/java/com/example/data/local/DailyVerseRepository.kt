package com.example.data.local

import com.example.data.local.dao.DailyVerseDao
import com.example.data.local.dao.QuranDao
import com.example.data.local.entity.DailyVerseCacheEntity
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate
import java.util.concurrent.TimeUnit

data class DailyVerseContent(
    val spec: DailyVerseSpec,
    val arabicText: String,
    val turkishMeal: String?,
    val surahNameTr: String,
    val mushafPage: Int
)

@JsonClass(generateAdapter = true)
internal data class AyahEditionResponseDto(
    val code: Int = 0,
    val data: AyahEditionDataDto? = null
)

@JsonClass(generateAdapter = true)
internal data class AyahEditionDataDto(
    val text: String? = null
)

/**
 * Günün Ayeti deposu:
 * - Seçilen ayetin Arapça metnini QuranTextRepository önbelleğinden alır (yoksa indirir; çevrimdışıysa yedek Arapça metni korur).
 * - Türkçe meal için api.alquran.cloud `tr.diyanet` sürümünü indirip Room'da (`daily_verse_cache`) önbellekler.
 * - İnternet yoksa meal null döner ve kart yalnızca Arapça metni gösterir.
 */
class DailyVerseRepository(
    private val quranDao: QuranDao,
    private val dailyVerseDao: DailyVerseDao,
    private val textRepository: QuranTextRepository = QuranTextRepository(quranDao),
    private val allowNetwork: Boolean = true
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun getVerseForDate(date: LocalDate = LocalDate.now()): DailyVerseContent =
        withContext(Dispatchers.IO) {
            val spec = DailyVerseCatalog.selectVerseForDate(date)
            val mushafPage = spec.mushafPage
            val cached = dailyVerseDao.getByKey(spec.verseKey)

            // 1. Öncelik: Yerel önbellek (Medine: apiPage, Amme: sure aralığı); yoksa (izinliyse) API
            val textApiPage = QuranPdfPageMapper.mushafPageToTextApiPage(mushafPage)
            val isLocallyCached = if (textApiPage != null) {
                quranDao.getTextPageDirect(textApiPage) != null
            } else {
                val range = QuranPdfPageMapper.ayahRangeForMushafPage(mushafPage)
                (range.startSurah..range.endSurah).all { surahNum ->
                    quranDao.getTextSurahDirect(surahNum) != null
                }
            }
            val pageAyahs = when {
                isLocallyCached || allowNetwork -> runCatching {
                    textRepository.getPageAyahs(mushafPage).getOrNull()
                }.getOrNull()
                else -> null
            }
            val repoArabic = pageAyahs
                ?.firstOrNull { it.surahNumber == spec.surahNumber && it.numberInSurah == spec.ayahNumber }
                ?.text
                ?.takeIf { it.isNotBlank() }

            val arabicText = repoArabic
                ?: cached?.arabicText?.takeIf { it.isNotBlank() }
                ?: spec.fallbackArabic

            // 2. Öncelik: Room'daki tr.diyanet meal önbelleği; yoksa API'den getir
            val meal = if (cached != null && cached.turkishMeal.isNotBlank()) {
                cached.turkishMeal
            } else if (allowNetwork) {
                val fetchedMeal = fetchDiyanetMeal(spec.surahNumber, spec.ayahNumber)
                if (!fetchedMeal.isNullOrBlank()) {
                    dailyVerseDao.upsert(
                        DailyVerseCacheEntity(
                            verseKey = spec.verseKey,
                            surahNumber = spec.surahNumber,
                            ayahNumber = spec.ayahNumber,
                            mushafPage = mushafPage,
                            arabicText = arabicText,
                            turkishMeal = fetchedMeal,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                } else if (cached == null && repoArabic != null) {
                    dailyVerseDao.upsert(
                        DailyVerseCacheEntity(
                            verseKey = spec.verseKey,
                            surahNumber = spec.surahNumber,
                            ayahNumber = spec.ayahNumber,
                            mushafPage = mushafPage,
                            arabicText = arabicText,
                            turkishMeal = "",
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                fetchedMeal
            } else {
                null
            }

            DailyVerseContent(
                spec = spec,
                arabicText = arabicText,
                turkishMeal = meal?.takeIf { it.isNotBlank() },
                surahNameTr = spec.surahNameTr,
                mushafPage = mushafPage
            )
        }

    private fun fetchDiyanetMeal(surahNumber: Int, ayahNumber: Int): String? {
        val url = "https://api.alquran.cloud/v1/ayah/$surahNumber:$ayahNumber/tr.diyanet"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parseDiyanetMealResponse(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val moshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        private val adapter = moshi.adapter(AyahEditionResponseDto::class.java)

        fun parseDiyanetMealResponse(json: String): String? {
            return try {
                val parsed = adapter.fromJson(json) ?: return null
                if (parsed.code != 200) return null
                parsed.data?.text?.trim()?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        }
    }
}
