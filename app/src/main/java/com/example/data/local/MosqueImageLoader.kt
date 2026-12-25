package com.example.data.local

import android.content.Context
import android.net.ConnectivityManager
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

object MosqueImageLoader {

    const val DISK_CACHE_SIZE_BYTES: Long = 80L * 1024L * 1024L // 80 MB
    const val DEFAULT_RESPECT_CACHE_HEADERS: Boolean = false
    private const val DISK_CACHE_DIR = "mosque_image_cache"

    @Volatile
    private var instance: ImageLoader? = null

    fun isActiveNetworkMetered(context: Context): Boolean {
        return runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching false
            cm.isActiveNetworkMetered
        }.getOrDefault(false)
    }

    fun shouldAllowNetworkFetch(wifiOnly: Boolean, isNetworkMetered: Boolean): Boolean =
        !(wifiOnly && isNetworkMetered)

    fun networkCachePolicyFor(wifiOnly: Boolean, isNetworkMetered: Boolean): CachePolicy =
        if (shouldAllowNetworkFetch(wifiOnly, isNetworkMetered)) {
            CachePolicy.ENABLED
        } else {
            CachePolicy.DISABLED
        }

    fun createOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", MosqueBackgroundRepository.userAgent())
                .build()
            chain.proceed(request)
        }
        .build()

    fun get(context: Context): ImageLoader {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }
    }

    fun build(context: Context): ImageLoader {
        val appContext = context.applicationContext
        return ImageLoader.Builder(appContext)
            .okHttpClient { createOkHttpClient() }
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, DISK_CACHE_DIR))
                    .maxSizeBytes(DISK_CACHE_SIZE_BYTES)
                    .build()
            }
            .respectCacheHeaders(DEFAULT_RESPECT_CACHE_HEADERS)
            .crossfade(800)
            .build()
    }
}
