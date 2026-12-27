package com.example.data.local

import android.content.Context
import android.net.ConnectivityManager
import android.os.StatFs
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SurahDownloadProgress(
    val reciterId: String,
    val surahNumber: Int,
    val completed: Int,
    val total: Int,
    val isDownloading: Boolean,
    val errorMessage: String? = null
)

data class LastAudioPosition(
    val reciterId: String,
    val surahNumber: Int,
    val ayahNumber: Int
)

private data class QueuedSurahDownload(
    val appContext: Context,
    val reciter: QuranReciter,
    val surahNumber: Int,
    val key: String
)

/**
 * Kur'an ses önbelleği ve çevrimdışı sure indirici:
 * - ExoPlayer akışları için 300 MB LRU SimpleCache (`cacheDir/quran_audio_cache`)
 * - Application/SupervisorJob kapsamında sıralı FIFO indirme kuyruğu (`filesDir/quran_audio_offline/{reciter}/{surah}`)
 * - Aktif ve kuyruktaki indirmeleri iptal edebilme + depolama boş alan kontrolü
 * - İlk mobil veri uyarısı ve son dinlenen konum saklama
 */
@OptIn(UnstableApi::class)
object QuranAudioCache {

    private const val PREFS_NAME = "quran_audio_prefs"
    private const val KEY_METERED_WARNING_ACK = "metered_data_warning_acknowledged"
    private const val KEY_LAST_RECITER = "last_reciter_id"
    private const val KEY_LAST_SURAH = "last_surah_number"
    private const val KEY_LAST_AYAH = "last_ayah_number"
    private const val CACHE_DIR_NAME = "quran_audio_cache"
    private const val OFFLINE_DIR_NAME = "quran_audio_offline"

    private const val ESTIMATED_BYTES_PER_AYAH = 65L * 1024L
    private const val MIN_FREE_BUFFER_BYTES = 2L * 1024L * 1024L
    const val LOW_STORAGE_WARNING_TR =
        "Yetersiz depolama alanı. Sureyi indirmek için cihazınızda boş alan açın."

    @Volatile
    private var simpleCache: SimpleCache? = null

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueMutex = Mutex()
    private val pendingQueue = ArrayDeque<QueuedSurahDownload>()

    @Volatile
    private var queueWorkerJob: Job? = null

    @Volatile
    private var activeTaskJob: Job? = null

    @Volatile
    private var activeTaskKey: String? = null

    private val _downloadProgress = MutableStateFlow<SurahDownloadProgress?>(null)
    val downloadProgress: StateFlow<SurahDownloadProgress?> = _downloadProgress.asStateFlow()

    private val _queuedKeys = MutableStateFlow<Set<String>>(emptySet())
    val queuedKeys: StateFlow<Set<String>> = _queuedKeys.asStateFlow()

    private val _downloadedKeys = MutableStateFlow<Set<String>>(emptySet())
    val downloadedKeys: StateFlow<Set<String>> = _downloadedKeys.asStateFlow()

    // Testler için opsiyonel enjeksiyon kancaları
    @Volatile
    internal var freeBytesProviderOverride: ((Context) -> Long?)? = null

    @Volatile
    internal var fileDownloaderOverride: (suspend (url: String, destination: File) -> Unit)? = null

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun getSimpleCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val appContext = context.applicationContext
                val dir = File(appContext.cacheDir, CACHE_DIR_NAME)
                if (!dir.exists()) dir.mkdirs()
                val evictor = LeastRecentlyUsedCacheEvictor(QuranAudioCatalog.MAX_CACHE_BYTES)
                val dbProvider = StandaloneDatabaseProvider(appContext)
                SimpleCache(dir, evictor, dbProvider).also { simpleCache = it }
            }
        }
    }

    fun isNetworkMetered(context: Context): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return cm.isActiveNetworkMetered
    }

    fun isMeteredWarningAcknowledged(context: Context): Boolean {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_METERED_WARNING_ACK, false)
    }

    fun acknowledgeMeteredWarning(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_METERED_WARNING_ACK, true)
            .apply()
    }

    fun shouldShowMeteredWarning(context: Context): Boolean {
        return isNetworkMetered(context) && !isMeteredWarningAcknowledged(context)
    }

    fun saveLastPosition(context: Context, reciterId: String, surahNumber: Int, ayahNumber: Int) {
        val safeSurah = surahNumber.coerceIn(1, 114)
        val maxAyah = QuranAudioCatalog.ayahCountForSurah(safeSurah).coerceAtLeast(1)
        val safeAyah = ayahNumber.coerceIn(1, maxAyah)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_RECITER, reciterId)
            .putInt(KEY_LAST_SURAH, safeSurah)
            .putInt(KEY_LAST_AYAH, safeAyah)
            .apply()
    }

    fun readLastPosition(context: Context): LastAudioPosition {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val reciterId = prefs.getString(KEY_LAST_RECITER, QuranAudioCatalog.defaultReciter.id)
            ?: QuranAudioCatalog.defaultReciter.id
        val surah = prefs.getInt(KEY_LAST_SURAH, 1).coerceIn(1, 114)
        val maxAyah = QuranAudioCatalog.ayahCountForSurah(surah).coerceAtLeast(1)
        val ayah = prefs.getInt(KEY_LAST_AYAH, 1).coerceIn(1, maxAyah)
        return LastAudioPosition(reciterId, surah, ayah)
    }

    fun surahKey(reciterId: String, surahNumber: Int): String = "${reciterId}_$surahNumber"

    fun requiredStorageBytesForSurah(surahNumber: Int): Long {
        val count = QuranAudioCatalog.ayahCountForSurah(surahNumber.coerceIn(1, 114)).coerceAtLeast(1)
        return count * ESTIMATED_BYTES_PER_AYAH + MIN_FREE_BUFFER_BYTES
    }

    fun hasEnoughStorageForSurah(context: Context, surahNumber: Int): Boolean {
        val available = queryAvailableBytes(context) ?: return true
        return available >= requiredStorageBytesForSurah(surahNumber)
    }

    private fun queryAvailableBytes(context: Context): Long? {
        freeBytesProviderOverride?.let { return it(context) }
        return runCatching {
            StatFs(context.applicationContext.filesDir.absolutePath).availableBytes
        }.getOrNull()
    }

    private fun surahOfflineDir(context: Context, reciterId: String, surahNumber: Int): File {
        return File(context.applicationContext.filesDir, "$OFFLINE_DIR_NAME/$reciterId/$surahNumber")
    }

    private fun ayahFileName(surahNumber: Int, ayahNumber: Int): String {
        return "${surahNumber.toString().padStart(3, '0')}${ayahNumber.toString().padStart(3, '0')}.mp3"
    }

    private fun basmalaOfflineFile(context: Context, reciterId: String): File {
        return File(context.applicationContext.filesDir, "$OFFLINE_DIR_NAME/$reciterId/001001_basmala.mp3")
    }

    fun getLocalAudioFileIfAvailable(
        context: Context,
        reciterId: String,
        surahNumber: Int,
        ayahNumber: Int,
        isBasmala: Boolean
    ): File? {
        val file = if (isBasmala) {
            basmalaOfflineFile(context, reciterId)
        } else {
            File(surahOfflineDir(context, reciterId, surahNumber), ayahFileName(surahNumber, ayahNumber))
        }
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    fun isSurahDownloaded(context: Context, reciterId: String, surahNumber: Int): Boolean {
        val ayahCount = QuranAudioCatalog.ayahCountForSurah(surahNumber)
        if (ayahCount <= 0) return false
        val dir = surahOfflineDir(context, reciterId, surahNumber)
        if (!dir.exists()) return false
        val first = File(dir, ayahFileName(surahNumber, 1))
        val last = File(dir, ayahFileName(surahNumber, ayahCount))
        return first.exists() && first.length() > 0L && last.exists() && last.length() > 0L &&
            (dir.listFiles()?.count { it.extension == "mp3" && it.length() > 0L } ?: 0) >= ayahCount
    }

    suspend fun refreshDownloadedSet(context: Context, reciterId: String) = withContext(Dispatchers.IO) {
        val baseDir = File(context.applicationContext.filesDir, "$OFFLINE_DIR_NAME/$reciterId")
        val updated = _downloadedKeys.value.filterNot { it.startsWith("${reciterId}_") }.toMutableSet()
        if (baseDir.exists()) {
            baseDir.listFiles()?.forEach { child ->
                val surahNum = child.name.toIntOrNull()
                if (surahNum != null && child.isDirectory && isSurahDownloaded(context, reciterId, surahNum)) {
                    updated.add(surahKey(reciterId, surahNum))
                }
            }
        }
        _downloadedKeys.value = updated
    }

    /**
     * Sure indirme isteğini Application/SupervisorJob kapsamındaki sıralı kuyruğa ekler.
     * Ekrandan çıkılsa da indirme sürer; yetersiz alan varsa hata uyarısı yayınlanır.
     */
    fun enqueueSurahDownload(
        context: Context,
        reciter: QuranReciter,
        surahNumber: Int
    ) {
        val safeSurah = surahNumber.coerceIn(1, 114)
        val appContext = context.applicationContext
        val key = surahKey(reciter.id, safeSurah)

        if (!hasEnoughStorageForSurah(appContext, safeSurah)) {
            _downloadProgress.value = SurahDownloadProgress(
                reciterId = reciter.id,
                surahNumber = safeSurah,
                completed = 0,
                total = QuranAudioCatalog.ayahCountForSurah(safeSurah),
                isDownloading = false,
                errorMessage = LOW_STORAGE_WARNING_TR
            )
            return
        }

        downloadScope.launch {
            queueMutex.withLock {
                if (activeTaskKey == key || pendingQueue.any { it.key == key }) {
                    return@withLock
                }
                pendingQueue.addLast(
                    QueuedSurahDownload(
                        appContext = appContext,
                        reciter = reciter,
                        surahNumber = safeSurah,
                        key = key
                    )
                )
                _queuedKeys.value = pendingQueue.mapTo(linkedSetOf()) { it.key }
                if (queueWorkerJob?.isActive != true) {
                    queueWorkerJob = downloadScope.launch {
                        processDownloadQueue()
                    }
                }
            }
        }
    }

    fun cancelSurahDownload(reciterId: String, surahNumber: Int) {
        val key = surahKey(reciterId, surahNumber.coerceIn(1, 114))
        downloadScope.launch {
            var removedFromQueue = false
            queueMutex.withLock {
                if (pendingQueue.any { it.key == key }) {
                    val iter = pendingQueue.iterator()
                    while (iter.hasNext()) {
                        if (iter.next().key == key) {
                            iter.remove()
                            removedFromQueue = true
                        }
                    }
                    _queuedKeys.value = pendingQueue.mapTo(linkedSetOf()) { it.key }
                }
                if (activeTaskKey == key) {
                    activeTaskJob?.cancel()
                }
            }
            if (!removedFromQueue && activeTaskKey != key) {
                clearDownloadError()
            }
        }
    }

    fun cancelAllDownloads() {
        downloadScope.launch {
            queueMutex.withLock {
                pendingQueue.clear()
                _queuedKeys.value = emptySet()
                activeTaskJob?.cancel()
            }
        }
    }

    private suspend fun processDownloadQueue() {
        while (true) {
            val next = queueMutex.withLock {
                val polled = if (pendingQueue.isEmpty()) null else pendingQueue.removeFirst()
                _queuedKeys.value = pendingQueue.mapTo(linkedSetOf()) { it.key }
                activeTaskKey = polled?.key
                polled
            } ?: break

            val job = downloadScope.launch {
                downloadSurahOffline(next.appContext, next.reciter, next.surahNumber)
            }
            activeTaskJob = job
            job.join()

            queueMutex.withLock {
                activeTaskJob = null
                activeTaskKey = null
            }
        }
    }

    suspend fun downloadSurahOffline(
        context: Context,
        reciter: QuranReciter,
        surahNumber: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeSurah = surahNumber.coerceIn(1, 114)
        val totalAyahs = QuranAudioCatalog.ayahCountForSurah(safeSurah)
        if (totalAyahs <= 0) {
            return@withContext Result.failure(IllegalArgumentException("Geçersiz sure."))
        }
        if (!hasEnoughStorageForSurah(context, safeSurah)) {
            _downloadProgress.value = SurahDownloadProgress(
                reciterId = reciter.id,
                surahNumber = safeSurah,
                completed = 0,
                total = totalAyahs,
                isDownloading = false,
                errorMessage = LOW_STORAGE_WARNING_TR
            )
            return@withContext Result.failure(IllegalStateException(LOW_STORAGE_WARNING_TR))
        }

        val dir = surahOfflineDir(context, reciter.id, safeSurah)
        if (!dir.exists()) dir.mkdirs()

        val includeBasmala = QuranAudioCatalog.shouldPlayBasmala(safeSurah)
        val totalSteps = totalAyahs + if (includeBasmala) 1 else 0
        var done = 0

        _downloadProgress.value = SurahDownloadProgress(
            reciterId = reciter.id,
            surahNumber = safeSurah,
            completed = 0,
            total = totalSteps,
            isDownloading = true
        )

        try {
            if (includeBasmala) {
                currentCoroutineContext().ensureActive()
                val bFile = basmalaOfflineFile(context, reciter.id)
                if (!bFile.exists() || bFile.length() == 0L) {
                    bFile.parentFile?.mkdirs()
                    fetchFile(QuranAudioCatalog.buildBasmalaUrl(reciter.folder), bFile)
                }
                done += 1
                _downloadProgress.value = SurahDownloadProgress(reciter.id, safeSurah, done, totalSteps, true)
            }

            for (ayah in 1..totalAyahs) {
                currentCoroutineContext().ensureActive()
                val targetFile = File(dir, ayahFileName(safeSurah, ayah))
                if (!targetFile.exists() || targetFile.length() == 0L) {
                    val url = QuranAudioCatalog.buildAyahAudioUrl(reciter.folder, safeSurah, ayah)
                    fetchFile(url, targetFile)
                }
                done += 1
                _downloadProgress.value = SurahDownloadProgress(reciter.id, safeSurah, done, totalSteps, true)
            }

            _downloadedKeys.value = _downloadedKeys.value + surahKey(reciter.id, safeSurah)
            _downloadProgress.value = null
            Result.success(Unit)
        } catch (ce: CancellationException) {
            _downloadProgress.value = null
            throw ce
        } catch (e: Exception) {
            val msg = if (isOutOfSpaceError(e)) {
                LOW_STORAGE_WARNING_TR
            } else {
                "Sure indirilemedi. İnternet bağlantınızı kontrol edin."
            }
            _downloadProgress.value = SurahDownloadProgress(reciter.id, safeSurah, done, totalSteps, false, msg)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun deleteDownloadedSurah(context: Context, reciterId: String, surahNumber: Int) =
        withContext(Dispatchers.IO) {
            val dir = surahOfflineDir(context, reciterId, surahNumber)
            if (dir.exists()) {
                dir.deleteRecursively()
            }
            _downloadedKeys.value = _downloadedKeys.value - surahKey(reciterId, surahNumber)
        }

    fun getSurahDownloadedSizeBytes(context: Context, reciterId: String, surahNumber: Int): Long {
        val dir = surahOfflineDir(context, reciterId, surahNumber)
        if (!dir.exists()) return 0L
        return dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearDownloadError() {
        val current = _downloadProgress.value
        if (current != null && !current.isDownloading) {
            _downloadProgress.value = null
        }
    }

    private suspend fun fetchFile(url: String, destination: File) {
        val override = fileDownloaderOverride
        if (override != null) {
            override(url, destination)
            return
        }
        downloadFile(url, destination)
    }

    private fun downloadFile(url: String, destination: File) {
        val temp = File(destination.parentFile, "${destination.name}.tmp")
        val request = Request.Builder().url(url).get().build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Boş ses dosyası")
                temp.outputStream().use { out ->
                    body.byteStream().copyTo(out)
                }
            }
            if (temp.length() <= 0L) {
                temp.delete()
                throw IllegalStateException("Geçersiz ses dosyası")
            }
            if (destination.exists()) destination.delete()
            if (!temp.renameTo(destination)) {
                temp.copyTo(destination, overwrite = true)
                temp.delete()
            }
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    private fun isOutOfSpaceError(throwable: Throwable?): Boolean {
        var cur = throwable
        while (cur != null) {
            val msg = cur.message?.lowercase().orEmpty()
            if (cur is IOException && (msg.contains("enospc") || msg.contains("no space"))) {
                return true
            }
            cur = cur.cause
        }
        return false
    }
}
