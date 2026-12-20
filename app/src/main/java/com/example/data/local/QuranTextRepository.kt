package com.example.data.local

import com.example.data.local.dao.QuranDao
import com.example.data.local.entity.QuranTextPageEntity
import com.example.data.local.entity.QuranTextSurahEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class QuranTextDownloadState(
    val isDownloading: Boolean = false,
    val downloadedCount: Int = 0,
    val totalCount: Int = QuranPdfPageMapper.TEXT_API_TOTAL_PAGES,
    val errorMessage: String? = null
)

/**
 * Okunaklı metin modu için Room önbellekli ve api.alquran.cloud kaynaklı depo:
 * - pdfIndex 1..581 (mushafPage 0..580): `api.alquran.cloud/v1/page/{n}/quran-uthmani`
 *   doğrudan Medine Mushafı sayfa düzeniyle eşleşir (`quran_text_pages`).
 * - pdfIndex 582..605 (mushafPage 581..604, Amme Cüzü): ilgili sureler
 *   `api.alquran.cloud/v1/surah/{n}/quran-uthmani` üzerinden alınıp Room'da
 *   (`quran_text_surahs`) önbelleklenir ve sayfanın `AyahRange` aralığına göre süzülür.
 */
class QuranTextRepository(
    private val quranDao: QuranDao
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _downloadState = MutableStateFlow(QuranTextDownloadState())
    val downloadState: StateFlow<QuranTextDownloadState> = _downloadState.asStateFlow()

    val cachedPagesCountFlow: Flow<Int> = combine(
        quranDao.getCachedPageNumbersFlow(),
        quranDao.getCachedSurahNumbersFlow()
    ) { cachedPages, cachedSurahs ->
        computeTotalCachedMushafPages(cachedPages.toSet(), cachedSurahs.toSet())
    }

    /**
     * Verilen Mushaf sayfasının (`0..604`) ayetlerini önce Room önbelleğinden okur;
     * yoksa internetten indirip önbelleğe yazar.
     */
    suspend fun getPageAyahs(mushafPage: Int): Result<List<QuranAyahItem>> = withContext(Dispatchers.IO) {
        val safePage = QuranPdfPageMapper.normalizeSavedPage(mushafPage)
        val medinaApiPage = QuranPdfPageMapper.mushafPageToTextApiPage(safePage)
        try {
            if (medinaApiPage != null) {
                loadMedinaPage(medinaApiPage)
            } else {
                loadAmmeRangePage(safePage)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun loadMedinaPage(apiPage: Int): Result<List<QuranAyahItem>> {
        val cached = quranDao.getTextPageDirect(apiPage)
        if (cached != null && cached.ayahsJson.isNotBlank()) {
            val parsed = QuranTextParser.parseCachedAyahs(cached.ayahsJson)
            if (parsed.isNotEmpty()) {
                return Result.success(parsed)
            }
        }

        val fetchedJson = fetchJsonFromApi("https://api.alquran.cloud/v1/page/$apiPage/quran-uthmani")
            ?: return Result.failure(
                IllegalStateException("Sayfa metni alınamadı. İnternet bağlantınızı kontrol edin.")
            )

        quranDao.saveTextPage(
            QuranTextPageEntity(
                pageNumber = apiPage,
                ayahsJson = fetchedJson,
                updatedAt = System.currentTimeMillis()
            )
        )
        val parsed = QuranTextParser.parseCachedAyahs(fetchedJson)
        return if (parsed.isEmpty()) {
            Result.failure(IllegalStateException("Sayfa metni ayrıştırılamadı."))
        } else {
            Result.success(parsed)
        }
    }

    private suspend fun loadAmmeRangePage(mushafPage: Int): Result<List<QuranAyahItem>> {
        val range = QuranPdfPageMapper.ayahRangeForMushafPage(mushafPage)
        val combinedAyahs = mutableListOf<QuranAyahItem>()

        for (surahNum in range.startSurah..range.endSurah) {
            val surahAyahs = getOrFetchSurahAyahs(surahNum)
                ?: return Result.failure(
                    IllegalStateException("Sayfa metni alınamadı. İnternet bağlantınızı kontrol edin.")
                )
            combinedAyahs.addAll(surahAyahs)
        }

        val filtered = QuranTextParser.filterByRange(combinedAyahs, range)
        return if (filtered.isEmpty()) {
            Result.failure(IllegalStateException("Sayfa ayet aralığı ayrıştırılamadı."))
        } else {
            Result.success(filtered)
        }
    }

    private suspend fun getOrFetchSurahAyahs(surahNumber: Int): List<QuranAyahItem>? {
        val cached = quranDao.getTextSurahDirect(surahNumber)
        if (cached != null && cached.ayahsJson.isNotBlank()) {
            val parsed = QuranTextParser.parseCachedAyahs(cached.ayahsJson)
            if (parsed.isNotEmpty() && parsed.first().surahNumber == surahNumber) {
                return parsed
            }
        }

        val fetchedJson = fetchJsonFromApi("https://api.alquran.cloud/v1/surah/$surahNumber/quran-uthmani")
            ?: return null

        quranDao.saveTextSurah(
            QuranTextSurahEntity(
                surahNumber = surahNumber,
                ayahsJson = fetchedJson,
                updatedAt = System.currentTimeMillis()
            )
        )
        return QuranTextParser.parseCachedAyahs(fetchedJson).takeIf { it.isNotEmpty() }
    }

    /**
     * Önbellekte eksik olan tüm 605 Mushaf sayfasını (1..581 Medine sayfaları + 78..114 Amme sureleri)
     * arka planda sırayla indirip Room'a kaydeder.
     */
    suspend fun downloadAllPages(): Result<Int> = withContext(Dispatchers.IO) {
        val total = QuranPdfPageMapper.TEXT_API_TOTAL_PAGES
        val cachedPages = quranDao.getCachedPageNumbersDirect().toMutableSet()
        val cachedSurahs = quranDao.getCachedSurahNumbersDirect().toMutableSet()
        var currentCachedCount = computeTotalCachedMushafPages(cachedPages, cachedSurahs)

        _downloadState.value = QuranTextDownloadState(
            isDownloading = true,
            downloadedCount = currentCachedCount,
            totalCount = total,
            errorMessage = null
        )

        var consecutiveFailures = 0

        try {
            // 1. Bölüm: pdfIndex 1..581 -> /v1/page/{n}/quran-uthmani
            for (apiPage in 1..QuranPdfPageMapper.LAST_MEDINA_IDENTICAL_PDF_INDEX) {
                val existing = quranDao.getTextPageDirect(apiPage)
                if (existing != null && existing.ayahsJson.isNotBlank()) {
                    cachedPages.add(apiPage)
                    continue
                }

                val json = fetchJsonFromApi("https://api.alquran.cloud/v1/page/$apiPage/quran-uthmani")
                if (json != null) {
                    quranDao.saveTextPage(
                        QuranTextPageEntity(
                            pageNumber = apiPage,
                            ayahsJson = json,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    cachedPages.add(apiPage)
                    consecutiveFailures = 0
                    currentCachedCount = computeTotalCachedMushafPages(cachedPages, cachedSurahs)
                    _downloadState.value = _downloadState.value.copy(
                        downloadedCount = currentCachedCount.coerceAtMost(total)
                    )
                } else {
                    consecutiveFailures++
                    if (consecutiveFailures >= 5) {
                        val msg = "Bağlantı kesildi ($currentCachedCount / $total indirildi). Daha sonra devam edebilirsiniz."
                        _downloadState.value = QuranTextDownloadState(
                            isDownloading = false,
                            downloadedCount = currentCachedCount,
                            totalCount = total,
                            errorMessage = msg
                        )
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                    delay(400L)
                }
            }

            // 2. Bölüm: Amme Cüzü (pdfIndex 582..605) -> 78..114. sureler Room'da önbelleklenir
            for (surahNum in QuranPdfPageMapper.FIRST_AMME_SURAH..QuranPdfPageMapper.LAST_AMME_SURAH) {
                val existing = quranDao.getTextSurahDirect(surahNum)
                if (existing != null && existing.ayahsJson.isNotBlank()) {
                    val parsed = QuranTextParser.parseCachedAyahs(existing.ayahsJson)
                    if (parsed.isNotEmpty() && parsed.first().surahNumber == surahNum) {
                        cachedSurahs.add(surahNum)
                        continue
                    }
                }

                val json = fetchJsonFromApi("https://api.alquran.cloud/v1/surah/$surahNum/quran-uthmani")
                if (json != null) {
                    quranDao.saveTextSurah(
                        QuranTextSurahEntity(
                            surahNumber = surahNum,
                            ayahsJson = json,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    cachedSurahs.add(surahNum)
                    consecutiveFailures = 0
                    currentCachedCount = computeTotalCachedMushafPages(cachedPages, cachedSurahs)
                    _downloadState.value = _downloadState.value.copy(
                        downloadedCount = currentCachedCount.coerceAtMost(total)
                    )
                } else {
                    consecutiveFailures++
                    if (consecutiveFailures >= 5) {
                        val msg = "Bağlantı kesildi ($currentCachedCount / $total indirildi). Daha sonra devam edebilirsiniz."
                        _downloadState.value = QuranTextDownloadState(
                            isDownloading = false,
                            downloadedCount = currentCachedCount,
                            totalCount = total,
                            errorMessage = msg
                        )
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                    delay(400L)
                }
            }

            val finalCount = computeTotalCachedMushafPages(
                quranDao.getCachedPageNumbersDirect().toSet(),
                quranDao.getCachedSurahNumbersDirect().toSet()
            )
            _downloadState.value = QuranTextDownloadState(
                isDownloading = false,
                downloadedCount = finalCount,
                totalCount = total,
                errorMessage = null
            )
            Result.success(finalCount)
        } catch (ce: CancellationException) {
            val currentCount = try {
                computeTotalCachedMushafPages(
                    quranDao.getCachedPageNumbersDirect().toSet(),
                    quranDao.getCachedSurahNumbersDirect().toSet()
                )
            } catch (_: Exception) {
                currentCachedCount
            }
            _downloadState.value = QuranTextDownloadState(
                isDownloading = false,
                downloadedCount = currentCount,
                totalCount = total,
                errorMessage = null
            )
            throw ce
        } catch (e: Exception) {
            _downloadState.value = QuranTextDownloadState(
                isDownloading = false,
                downloadedCount = currentCachedCount,
                totalCount = total,
                errorMessage = "İndirme sırasında hata oluştu: ${e.localizedMessage ?: "Bilinmeyen hata"}"
            )
            Result.failure(e)
        }
    }

    fun resetDownloadError() {
        _downloadState.value = _downloadState.value.copy(errorMessage = null)
    }

    private fun computeTotalCachedMushafPages(
        cachedMedinaPages: Set<Int>,
        cachedSurahs: Set<Int>
    ): Int {
        var count = 0
        for (mushafPage in QuranPdfPageMapper.MIN_MUSHAF_PAGE..QuranPdfPageMapper.TOTAL_MUSHAF_PAGES) {
            val apiPage = QuranPdfPageMapper.mushafPageToTextApiPage(mushafPage)
            if (apiPage != null) {
                if (cachedMedinaPages.contains(apiPage)) count++
            } else {
                val range = QuranPdfPageMapper.ayahRangeForMushafPage(mushafPage)
                val allSurahsReady = (range.startSurah..range.endSurah).all { cachedSurahs.contains(it) }
                if (allSurahsReady) count++
            }
        }
        return count
    }

    private fun fetchJsonFromApi(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                QuranTextParser.extractAyahsJsonFromApiResponse(body)
            }
        } catch (_: Exception) {
            null
        }
    }
}
