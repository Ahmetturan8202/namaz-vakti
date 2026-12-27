package com.example.data.local

import android.content.Context
import android.os.StatFs
import com.example.data.local.dao.QuranMealDao
import com.example.data.local.entity.QuranMealEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

data class QuranMealDownloadState(
    val isDownloading: Boolean = false,
    val errorMessage: String? = null
)

class QuranMealRepository(
    private val mealDao: QuranMealDao
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    val countFlow: Flow<Int> = mealDao.countFlow()

    fun getSurahFlow(surahNumber: Int): Flow<List<QuranMealEntity>> {
        return mealDao.getSurahFlow(surahNumber.coerceIn(1, 114))
    }

    suspend fun getSurahDirect(surahNumber: Int): List<QuranMealEntity> = withContext(Dispatchers.IO) {
        mealDao.getSurahDirect(surahNumber.coerceIn(1, 114))
    }

    suspend fun getMealDirect(surahNumber: Int, ayahNumber: Int): QuranMealEntity? = withContext(Dispatchers.IO) {
        mealDao.getMealDirect(surahNumber, ayahNumber)
    }

    suspend fun getRangeDirect(surahNumber: Int, startAyah: Int, endAyah: Int): List<QuranMealEntity> =
        withContext(Dispatchers.IO) {
            mealDao.getRangeDirect(surahNumber, startAyah, endAyah)
        }

    suspend fun isDownloaded(): Boolean = withContext(Dispatchers.IO) {
        mealDao.countDirect() == QuranMealTextUtils.EXPECTED_TOTAL_AYAH_COUNT
    }

    suspend fun search(rawQuery: String, limit: Int = 200): List<QuranMealEntity> = withContext(Dispatchers.IO) {
        val normalized = QuranMealTextUtils.normalizeForSearch(rawQuery)
        if (normalized.length < 2) return@withContext emptyList()
        val escaped = QuranMealTextUtils.escapeLikePattern(normalized)
        mealDao.searchMeals(escaped, limit)
    }

    /**
     * Application/SupervisorJob kapsamında meal indirmeyi başlatır; kullanıcı ekrandan
     * çıksa bile indirme devam eder ve `cancelDownload()` ile iptal edilebilir.
     */
    fun startFullMealDownload(context: Context) {
        if (activeDownloadJob?.isActive == true || _downloadState.value.isDownloading) return
        val appContext = context.applicationContext
        activeDownloadJob = downloadScope.launch {
            downloadAndSaveFullMeal(appContext)
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        _downloadState.value = QuranMealDownloadState(isDownloading = false, errorMessage = null)
    }

    suspend fun downloadAndSaveFullMeal(
        context: Context? = null,
        availableBytesOverride: Long? = null,
        responseBodyFetcher: (suspend () -> String)? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (_downloadState.value.isDownloading) {
            return@withContext Result.failure(IllegalStateException("İndirme zaten devam ediyor."))
        }

        val freeBytes = availableBytesOverride ?: context?.let { queryAvailableBytes(it) }
        if (freeBytes != null && !hasEnoughStorageForMeal(freeBytes)) {
            val msg = LOW_STORAGE_MESSAGE
            _downloadState.value = QuranMealDownloadState(isDownloading = false, errorMessage = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        _downloadState.value = QuranMealDownloadState(isDownloading = true, errorMessage = null)
        try {
            val body = if (responseBodyFetcher != null) {
                responseBodyFetcher()
            } else {
                val request = Request.Builder()
                    .url(QuranMealTextUtils.MEAL_API_URL)
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Meal indirilemedi (HTTP ${response.code}).")
                    }
                    response.body?.string()
                        ?: throw IllegalStateException("Sunucudan boş yanıt alındı.")
                }
            }

            val parsedResult = QuranMealTextUtils.parseFullMealResponse(body)
            val entities = parsedResult.getOrElse { err ->
                _downloadState.value = QuranMealDownloadState(
                    isDownloading = false,
                    errorMessage = err.message ?: "Meal verisi doğrulanamadı."
                )
                return@withContext Result.failure(err)
            }

            mealDao.replaceAll(entities)
            _downloadState.value = QuranMealDownloadState(isDownloading = false, errorMessage = null)
            Result.success(entities.size)
        } catch (ce: CancellationException) {
            _downloadState.value = QuranMealDownloadState(isDownloading = false, errorMessage = null)
            throw ce
        } catch (e: Exception) {
            val message = when {
                isOutOfSpaceError(e) -> LOW_STORAGE_MESSAGE
                e is java.net.UnknownHostException || e is java.net.ConnectException ->
                    "İnternet bağlantısı yok. Bağlantınızı kontrol edip tekrar deneyin."
                e is java.net.SocketTimeoutException ->
                    "Bağlantı zaman aşımına uğradı. Lütfen tekrar deneyin."
                else -> e.message ?: "Meal indirilemedi."
            }
            _downloadState.value = QuranMealDownloadState(isDownloading = false, errorMessage = message)
            Result.failure(IllegalStateException(message, e))
        }
    }

    fun clearError() {
        if (_downloadState.value.errorMessage != null) {
            _downloadState.value = _downloadState.value.copy(errorMessage = null)
        }
    }

    companion object {
        const val MIN_MEAL_FREE_BYTES: Long = 10L * 1024L * 1024L
        const val LOW_STORAGE_MESSAGE =
            "Yetersiz depolama alanı. Meal verisini kaydetmek için cihazınızda en az 10 MB boş alan açın."

        private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var activeDownloadJob: Job? = null

        private val _downloadState = MutableStateFlow(QuranMealDownloadState())
        val downloadState: StateFlow<QuranMealDownloadState> = _downloadState.asStateFlow()

        @Volatile
        private var INSTANCE: QuranMealRepository? = null

        fun hasEnoughStorageForMeal(availableBytes: Long): Boolean {
            return availableBytes >= MIN_MEAL_FREE_BYTES
        }

        internal fun isOutOfSpaceError(throwable: Throwable?): Boolean {
            var cur = throwable
            while (cur != null) {
                val msg = cur.message?.lowercase().orEmpty()
                if (cur is IOException && (msg.contains("enospc") || msg.contains("no space"))) {
                    return true
                }
                if (msg.contains("sqlite_full") || msg.contains("database or disk is full")) {
                    return true
                }
                cur = cur.cause
            }
            return false
        }

        private fun queryAvailableBytes(context: Context): Long? {
            return runCatching {
                StatFs(context.applicationContext.filesDir.absolutePath).availableBytes
            }.getOrNull()
        }

        fun getInstance(context: Context): QuranMealRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: QuranMealRepository(
                    AppDatabase.getInstance(context.applicationContext).quranMealDao()
                ).also { INSTANCE = it }
            }
        }
    }
}
