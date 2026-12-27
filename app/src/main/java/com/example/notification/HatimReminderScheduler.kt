package com.example.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.local.HatimRepository
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranReadingTracker
import com.example.ui.kuran.KuranActivity
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Günlük hatim hatırlatıcısı: WorkManager kullanır (ReliableAlarm KULLANMAZ).
 * Varsayılan olarak kapalıdır; cihaz yeniden başlatıldığında veya saat/saat dilimi değiştiğinde yeniden planlanır.
 */
object HatimReminderScheduler {

    private const val UNIQUE_WORK_NAME = "hatim_daily_reminder_work"
    const val CHANNEL_ID = "hatim_reminder_channel"
    private const val NOTIFICATION_ID = 3102

    fun syncSchedule(context: Context) {
        val appContext = context.applicationContext
        val config = HatimRepository.readConfig(appContext)
        val wm = WorkManager.getInstance(appContext)
        if (!config.isActive || !config.reminderEnabled) {
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val delayMillis = computeInitialDelayMillis(
            now = LocalDateTime.now(),
            targetHour = config.reminderHour,
            targetMinute = config.reminderMinute
        )

        val request = PeriodicWorkRequestBuilder<HatimReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        wm.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    internal fun computeInitialDelayMillis(
        now: LocalDateTime,
        targetHour: Int,
        targetMinute: Int
    ): Long {
        var next = now.withHour(targetHour.coerceIn(0, 23))
            .withMinute(targetMinute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (!next.isAfter(now)) {
            next = next.plusDays(1)
        }
        return Duration.between(now, next).toMillis().coerceAtLeast(60_000L)
    }

    fun showReminderNotification(context: Context) {
        val appContext = context.applicationContext
        val snap = HatimRepository.readSnapshot(appContext)
        if (!snap.config.isActive || !snap.config.reminderEnabled) return

        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Hatim Hatırlatıcısı",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Günlük hatim okuma hatırlatma bildirimi"
            }
            manager.createNotificationChannel(channel)
        }

        val lastPage = QuranPdfPageMapper.normalizeSavedPage(
            appContext.getSharedPreferences(QuranReadingTracker.PREFS_NAME, Context.MODE_PRIVATE)
                .getInt("last_read_page", snap.config.startPage)
        )
        val openIntent = Intent(appContext, KuranActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("EXTRA_START_PAGE", lastPage)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remainingToday = (snap.summary.dailyTargetPages - snap.summary.pagesReadToday).coerceAtLeast(0)
        val bodyText = if (remainingToday > 0) {
            "Bugünkü hedefinize $remainingToday sayfa kaldı. Kaldığınız yerden devam edebilirsiniz."
        } else {
            "Bugünkü hatim hedefinizi tamamladınız. Dilerseniz okumaya devam edebilirsiniz."
        }

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_prayer)
            .setContentTitle("Hatim Hatırlatıcısı")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            manager.notify(NOTIFICATION_ID, notification)
        }
    }
}

class HatimReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {
    override fun doWork(): Result {
        HatimReminderScheduler.showReminderNotification(applicationContext)
        return Result.success()
    }
}
