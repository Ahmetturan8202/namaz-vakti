package com.example.receiver

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.alarm.WeeklySummaryScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.QuranReadingTracker
import com.example.data.local.WeeklySummaryLogic
import com.example.data.local.WeeklySummaryPreferences
import com.example.data.local.ZikirDailyTracker
import com.example.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WeeklySummaryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                if (!WeeklySummaryPreferences.isNotificationEnabled(appContext)) {
                    return@launch
                }
                val db = AppDatabase.getInstance(appContext)
                val records = runCatching { db.prayerTrackingDao().getRecentDaysDirect(30) }
                    .getOrDefault(emptyList())
                val quranMap = QuranReadingTracker.readDailyMap(appContext)
                val zikirMap = ZikirDailyTracker.readDailyCounts(appContext)
                val summary = WeeklySummaryLogic.buildSummary(
                    records = records,
                    quranDailyMap = quranMap,
                    zikirDailyMap = zikirMap
                )

                NotificationHelper.ensureChannelsInitialized(appContext)
                NotificationHelper.ensureWeeklySummaryChannelCreated(appContext)

                val openIntent = Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_WEEKLY_SUMMARY, true)
                }
                val contentPi = PendingIntent.getActivity(
                    appContext,
                    NOTIFICATION_ID,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notification = NotificationCompat.Builder(
                    appContext,
                    NotificationHelper.CHANNEL_ID_WEEKLY_SUMMARY
                )
                    .setSmallIcon(R.drawable.ic_stat_crescent)
                    .setColor(ContextCompat.getColor(appContext, R.color.brand_primary))
                    .setContentTitle("Haftalık İbadet Özeti")
                    .setContentText(summary.notificationSummaryText)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(summary.notificationSummaryText))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .setContentIntent(contentPi)
                    .build()

                val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager?.notify(NOTIFICATION_ID, notification)

                // Gelecek Pazar 20:00 için yeniden planla
                WeeklySummaryScheduler.syncSchedule(
                    context = appContext,
                    nowMillis = System.currentTimeMillis() + 60_000L
                )
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val NOTIFICATION_ID = 9411
    }
}
