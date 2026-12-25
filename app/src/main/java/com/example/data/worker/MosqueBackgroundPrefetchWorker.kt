package com.example.data.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.local.AppDatabase
import com.example.data.local.MosqueBackgroundCatalog
import com.example.data.local.MosqueBackgroundPreferences
import com.example.data.local.MosqueBackgroundRepository
import com.example.data.local.MosqueImageLoader
import com.example.data.repository.PrayerRepository
import com.example.widget.WidgetUpdateHelper
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Her gece ~03:00'te yalnızca o günün 4 vakit dönemi (dawn, day, sunset, night) cami fotoğrafını
 * önbelleğe indirir ve haftada bir güncel mosque_backgrounds.json listesini kontrol eder.
 * Aynı gün en fazla 3 deneme yapar; 429/ağ hatalarında üstel geri çekilme ile tekrar dener.
 */
class MosqueBackgroundPrefetchWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        MosqueBackgroundPreferences.ensureInitialized(applicationContext)
        if (!MosqueBackgroundPreferences.settings.value.enabled) {
            return Result.success()
        }

        val today = LocalDate.now()
        val todayIso = today.toString()
        val priorAttempts = MosqueBackgroundPreferences.getPrefetchAttemptsForDate(applicationContext, todayIso)
        if (priorAttempts >= MAX_ATTEMPTS_PER_DAY) {
            Log.i(TAG, "Daily prefetch attempt cap ($MAX_ATTEMPTS_PER_DAY) reached for $todayIso")
            return Result.success()
        }

        val attemptNumber = MosqueBackgroundPreferences.recordPrefetchAttempt(applicationContext, todayIso)

        return try {
            // Haftalık katalog güncellemesini kontrol et (başarısızsa asset ile devam edilir)
            MosqueBackgroundRepository.refreshCatalogIfDue(applicationContext)
            val catalog = MosqueBackgroundRepository.ensureLoaded(applicationContext)

            val db = AppDatabase.getInstance(applicationContext)
            val selectedCity = runCatching {
                val settings = db.alarmSettingsDao().getSettings()
                val todayRow = db.prayerDao().getDay(todayIso) ?: db.prayerDao().getLatestDay()
                todayRow?.city?.ifBlank { null }
                    ?: settings?.selectedCity?.ifBlank { null }
                    ?: PrayerRepository.DEFAULT_CITY
            }.getOrDefault(PrayerRepository.DEFAULT_CITY)

            val targets = MosqueBackgroundCatalog.resolveDailyPrefetchItems(
                catalog = catalog,
                selectedCityName = selectedCity,
                date = today
            )

            val imageLoader = MosqueImageLoader.get(applicationContext)
            var hadFailure = false
            for (item in targets) {
                val request = ImageRequest.Builder(applicationContext)
                    .data(item.imageUrl)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()

                val outcome = imageLoader.execute(request)
                if (outcome is ErrorResult) {
                    Log.w(TAG, "Prefetch failed for ${item.imageUrl}", outcome.throwable)
                    hadFailure = true
                } else if (outcome is SuccessResult) {
                    // Başarıyla disk önbelleğine alındı
                }
            }

            runCatching {
                WidgetUpdateHelper.updateAllSuspend(applicationContext)
            }.onFailure {
                Log.w(TAG, "Failed refreshing widgets after mosque prefetch", it)
            }

            if (hadFailure && attemptNumber < MAX_ATTEMPTS_PER_DAY) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: Exception) {
            Log.w(TAG, "MosqueBackgroundPrefetchWorker failed on attempt $attemptNumber", e)
            if (attemptNumber < MAX_ATTEMPTS_PER_DAY) {
                Result.retry()
            } else {
                Result.success()
            }
        }
    }

    companion object {
        private const val TAG = "MosquePrefetchWorker"
        const val MAX_ATTEMPTS_PER_DAY = 3
    }
}

object MosqueBackgroundPrefetchScheduler {
    const val PERIODIC_WORK_NAME = "namaz_vakti_mosque_bg_prefetch"

    fun computeInitialDelayMinutes(now: LocalDateTime = LocalDateTime.now()): Long {
        val targetToday = LocalDateTime.of(now.toLocalDate(), LocalTime.of(3, 0))
        val nextRun = if (now.isBefore(targetToday)) targetToday else targetToday.plusDays(1)
        return Duration.between(now, nextRun).toMinutes().coerceAtLeast(1L)
    }

    fun syncDailyPrefetch(
        context: Context,
        replaceExisting: Boolean = false
    ) {
        val appContext = context.applicationContext
        MosqueBackgroundPreferences.ensureInitialized(appContext)
        val settings = MosqueBackgroundPreferences.settings.value

        val workManager = runCatching { WorkManager.getInstance(appContext) }.getOrNull() ?: return
        if (!settings.enabled) {
            workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }

        val networkType = if (settings.wifiOnly) {
            NetworkType.UNMETERED
        } else {
            NetworkType.CONNECTED
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .build()

        val request = PeriodicWorkRequestBuilder<MosqueBackgroundPrefetchWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(computeInitialDelayMinutes(), TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        val policy = if (replaceExisting) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }

        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            policy,
            request
        )
    }
}
