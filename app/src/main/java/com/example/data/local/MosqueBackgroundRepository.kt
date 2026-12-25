package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

object MosqueBackgroundRepository {

    private const val TAG = "MosqueBgRepo"
    private const val CACHE_FILE_NAME = "mosque_backgrounds.json"
    private const val WEEKLY_REFRESH_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L

    private val _catalog = MutableStateFlow<MosqueCatalog?>(null)
    val catalog: StateFlow<MosqueCatalog?> = _catalog.asStateFlow()

    @Volatile
    private var loaded = false

    fun userAgent(): String =
        "NamazVaktiApp/${BuildConfig.VERSION_NAME} (https://github.com/Ahmetturan8202/namaz-vakti)"

    fun getCatalog(context: Context): MosqueCatalog {
        _catalog.value?.let { return it }
        synchronized(this) {
            _catalog.value?.let { return it }
            val resolved = loadBestCatalogSync(context.applicationContext)
            _catalog.value = resolved
            loaded = true
            return resolved
        }
    }

    suspend fun ensureLoaded(context: Context): MosqueCatalog = withContext(Dispatchers.IO) {
        if (loaded) {
            _catalog.value?.let { return@withContext it }
        }
        getCatalog(context)
    }

    private fun loadBestCatalogSync(context: Context): MosqueCatalog {
        val assetCatalog = loadAssetCatalog(context)
        val cachedFile = File(context.filesDir, CACHE_FILE_NAME)
        if (cachedFile.exists()) {
            val remoteCatalog = runCatching {
                MosqueBackgroundCatalog.parseCatalog(cachedFile.readText(Charsets.UTF_8))
            }.getOrNull()
            if (remoteCatalog != null && remoteCatalog.cities.isNotEmpty() && remoteCatalog.version > assetCatalog.version) {
                return remoteCatalog
            }
        }
        return assetCatalog
    }

    fun loadAssetCatalog(context: Context): MosqueCatalog {
        val raw = context.assets.open(MosqueBackgroundCatalog.ASSET_FILE_NAME).bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
        return MosqueBackgroundCatalog.parseCatalog(raw)
    }

    /**
     * Haftada bir güncel mosque_backgrounds.json dosyasını GitHub'dan indirir.
     * `v` alanı asset sürümünden büyükse filesDir'e kaydeder ve aktif kataloğu günceller.
     */
    suspend fun refreshCatalogIfDue(
        context: Context,
        force: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val nowMs = System.currentTimeMillis()
        val lastCheck = MosqueBackgroundPreferences.getLastCatalogCheckMs(appContext)
        if (!force && lastCheck > 0L && (nowMs - lastCheck) < WEEKLY_REFRESH_INTERVAL_MS) {
            return@withContext false
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        val request = Request.Builder()
            .url(MosqueBackgroundCatalog.REMOTE_CATALOG_URL)
            .header("User-Agent", userAgent())
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Remote mosque catalog HTTP ${response.code}")
                    return@withContext false
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext false

                val remoteCatalog = runCatching { MosqueBackgroundCatalog.parseCatalog(body) }.getOrNull()
                if (remoteCatalog == null || remoteCatalog.cities.isEmpty() || remoteCatalog.totalPhotoCount() == 0) {
                    Log.w(TAG, "Remote mosque catalog invalid JSON")
                    return@withContext false
                }

                val assetCatalog = loadAssetCatalog(appContext)
                MosqueBackgroundPreferences.setLastCatalogCheckMs(appContext, nowMs)

                if (remoteCatalog.version > assetCatalog.version) {
                    val tempFile = File(appContext.filesDir, "$CACHE_FILE_NAME.tmp")
                    val targetFile = File(appContext.filesDir, CACHE_FILE_NAME)
                    tempFile.writeText(body, Charsets.UTF_8)
                    if (!tempFile.renameTo(targetFile)) {
                        targetFile.writeText(body, Charsets.UTF_8)
                        tempFile.delete()
                    }
                    _catalog.value = remoteCatalog
                    loaded = true
                    return@withContext true
                }
                return@withContext false
            }
        } catch (e: Exception) {
            Log.w(TAG, "Remote mosque catalog refresh failed", e)
            return@withContext false
        }
    }
}
