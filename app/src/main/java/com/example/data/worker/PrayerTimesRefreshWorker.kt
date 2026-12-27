package com.example.data.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.alarm.AlarmScheduler
import com.example.alarm.SpecialReminderScheduler
import com.example.data.local.AppDatabase
import com.example.data.repository.PrayerRepository
import com.example.geofence.PrayerTimeSilenceManager
import com.example.widget.WidgetUpdateHelper
import com.example.widget.scheduleActiveWidgetTickAlarms
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Günlük arka plan WorkManager görevi:
 * Room'da 7 günden az gelecek vakit verisi kaldığında veya bugünün kaydı eksik olduğunda
 * Diyanet API üzerinden vakitleri sessizce yeniler ve alarmlar ile widget'ları günceller.
 */
class PrayerTimesRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val db = AppDatabase.getInstance(applicationContext)
            val repository = PrayerRepository(applicationContext, db)
            val settings = repository.getSettings()

            if (!repository.isPrayerCacheStale(settings.selectedDiyanetId)) {
                return Result.success()
            }

            val diyanetId = settings.selectedDiyanetId.ifBlank { PrayerRepository.DEFAULT_FALLBACK_DIYANET_ID }
            val city = settings.selectedCity.ifBlank { PrayerRepository.DEFAULT_CITY }
            val district = settings.selectedDistrict.ifBlank { PrayerRepository.DEFAULT_DISTRICT }

            val refreshResult = repository.loadPrayerTimesByDiyanetId(
                diyanetId = diyanetId,
                city = city,
                district = district,
                markVerified = false,
                persistSettingsOnFailure = false
            )

            if (refreshResult.isSuccess) {
                val allDays = db.prayerDao().getAllDays()
                val daysMap = allDays.associateBy { it.date }
                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val anchorDay = db.prayerDao().getDay(todayStr) ?: db.prayerDao().getLatestDay()
                if (anchorDay != null) {
                    AlarmScheduler.scheduleAllAlarms(applicationContext, anchorDay, settings, daysMap)
                    PrayerTimeSilenceManager.scheduleAllAlarms(applicationContext)
                    SpecialReminderScheduler.scheduleAll(applicationContext)
                    com.example.alarm.DayTimelineReminderScheduler.rescheduleAll(applicationContext)
                    scheduleActiveWidgetTickAlarms(applicationContext, anchorDay)
                }
                WidgetUpdateHelper.updateAllSuspend(applicationContext)
                Result.success()
            } else {
                Log.w(TAG, "Background Diyanet refresh failed; will retry later")
                Result.retry()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in PrayerTimesRefreshWorker", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "PrayerTimesRefreshWorker"
    }
}

object PrayerTimesRefreshScheduler {
    const val PERIODIC_WORK_NAME = "namaz_vakti_daily_prayer_refresh"

    fun syncPeriodicRefresh(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }
            .getOrNull() ?: return

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<PrayerTimesRefreshWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
