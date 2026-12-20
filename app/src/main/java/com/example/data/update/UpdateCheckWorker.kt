package com.example.data.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!UpdateRepository.isUpdaterConfigured() || !UpdatePreferences.isAutoCheckEnabled(applicationContext)) {
            return Result.success()
        }

        val respectWifi = UpdatePreferences.isWifiOnlyEnabled(applicationContext)
        val info = UpdateRepository.checkForUpdate(
            context = applicationContext,
            manifestUrl = BuildConfig.UPDATE_MANIFEST_URL,
            currentVersionCode = BuildConfig.VERSION_CODE,
            respectWifiConstraint = respectWifi
        )

        if (info != null && !UpdatePreferences.hasNotifiedVersion(applicationContext, info.versionCode)) {
            UpdateNotifier.showUpdateAvailableNotification(applicationContext, info)
            UpdatePreferences.markVersionNotified(applicationContext, info.versionCode)
        }
        return Result.success()
    }
}

object UpdateScheduler {
    private const val PERIODIC_WORK_NAME = "namaz_vakti_periodic_update_check"

    fun syncPeriodicCheck(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }
            .getOrNull() ?: return

        if (!UpdateRepository.isUpdaterConfigured() || !UpdatePreferences.isAutoCheckEnabled(context)) {
            workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
