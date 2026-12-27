package com.example.data.local

import com.example.data.local.dao.QuranDao
import com.example.data.local.entity.QuranTextSurahEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Sure bazlı Arapça metin yükleme durumu.
 * Sure numarasını verinin içinde taşır; sure değiştiğinde eski ayetlerin yeni sureyle
 * karışmasını önler ve hata durumunda kullanıcıya tekrar deneme imkânı sunar.
 */
data class ArabicSurahTextState(
    val surahNumber: Int = 0,
    val ayahsByNumber: Map<Int, String> = emptyMap(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    fun textFor(requestedSurah: Int, ayahNumber: Int): String? {
        if (surahNumber != requestedSurah) return null
        return ayahsByNumber[ayahNumber]
    }

    companion object {
        const val ERROR_MESSAGE_TR = "Arapça metin alınamadı, tekrar dene"

        fun loadingFor(surahNumber: Int): ArabicSurahTextState =
            ArabicSurahTextState(surahNumber = surahNumber, ayahsByNumber = emptyMap(), isLoading = true, errorMessage = null)

        fun loadedFor(surahNumber: Int, items: List<QuranAyahItem>): ArabicSurahTextState {
            val verified = items
                .filter { it.surahNumber == 0 || it.surahNumber == surahNumber }
                .associate { it.numberInSurah to it.text }
            return ArabicSurahTextState(
                surahNumber = surahNumber,
                ayahsByNumber = verified,
                isLoading = false,
                errorMessage = null
            )
        }

        fun errorFor(surahNumber: Int, message: String = ERROR_MESSAGE_TR): ArabicSurahTextState =
            ArabicSurahTextState(surahNumber = surahNumber, ayahsByNumber = emptyMap(), isLoading = false, errorMessage = message)
    }
}

/**
 * Kur'an Dinle, Meal ve Kur'an'dan Dualar ekranları için sure bazlı Arapça metin yükleyici.
 * Room (`quran_text_surahs`) önbelleğini kullanır; eksikse `api.alquran.cloud`'dan indirir.
 */
class QuranSurahTextLoader(
    private val quranDao: QuranDao
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun getSurahAyahs(surahNumber: Int): Result<List<QuranAyahItem>> = withContext(Dispatchers.IO) {
        val safeSurah = surahNumber.coerceIn(1, 114)
        try {
            val cached = quranDao.getTextSurahDirect(safeSurah)
            if (cached != null && cached.ayahsJson.isNotBlank()) {
                val parsed = QuranTextParser.parseCachedAyahs(cached.ayahsJson)
                if (parsed.isNotEmpty()) {
                    return@withContext Result.success(parsed)
                }
            }

            val request = Request.Builder()
                .url("https://api.alquran.cloud/v1/surah/$safeSurah/quran-uthmani")
                .get()
                .build()
            val rawBody = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Sure metni alınamadı (HTTP ${response.code}).")
                    )
                }
                response.body?.string()
                    ?: return@withContext Result.failure(
                        IllegalStateException("Sure metni boş döndü.")
                    )
            }

            val compact = QuranTextParser.extractAyahsJsonFromApiResponse(rawBody)
                ?: return@withContext Result.failure(
                    IllegalStateException("Sure metni ayrıştırılamadı.")
                )

            quranDao.saveTextSurah(
                QuranTextSurahEntity(
                    surahNumber = safeSurah,
                    ayahsJson = compact,
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(QuranTextParser.parseCachedAyahs(compact))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Arapça metin alınamadı. İnternet bağlantınızı kontrol edin.", e)
            )
        }
    }
}
