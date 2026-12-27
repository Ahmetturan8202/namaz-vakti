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
import com.example.alarm.DayTimelineReminderScheduler
import com.example.notification.NotificationHelper
import com.example.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DayTimelineReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handleReminderReceive(context, intent)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val MAX_DELAY_MS = 10L * 60_000L

        internal suspend fun handleReminderReceive(
            context: Context,
            intent: Intent,
            nowMs: Long = System.currentTimeMillis(),
            rescheduleAfter: Boolean = true
        ): Boolean {
            try {
                val scheduledTriggerMs = intent.getLongExtra(DayTimelineReminderScheduler.EXTRA_TRIGGER_AT_MS, 0L)
                if (scheduledTriggerMs > 0L && (nowMs - scheduledTriggerMs) > MAX_DELAY_MS) {
                    return false
                }

                val trackingKey = intent.getStringExtra(DayTimelineReminderScheduler.EXTRA_TRACKING_KEY)
                val targetDateIso = intent.getStringExtra(DayTimelineReminderScheduler.EXTRA_TARGET_DATE_ISO).orEmpty()
                val targetExitMs = intent.getLongExtra(DayTimelineReminderScheduler.EXTRA_TARGET_EXIT_MS, 0L)
                val label = intent.getStringExtra(DayTimelineReminderScheduler.EXTRA_LABEL).orEmpty()

                if (!trackingKey.isNullOrBlank() && targetDateIso.isNotBlank()) {
                    val tracking = runCatching {
                        AppDatabase.getInstance(context).prayerTrackingDao().getDayDirect(targetDateIso)
                    }.getOrNull()
                    if (tracking?.isPrayerDone(trackingKey) == true) {
                        return false
                    }
                }

                val title = intent.getStringExtra(DayTimelineReminderScheduler.EXTRA_TITLE) ?: "Vakit Hatırlatıcısı"
                var message = intent.getStringExtra(DayTimelineReminderScheduler.EXTRA_MESSAGE) ?: ""
                if (targetExitMs > 0L && !trackingKey.isNullOrBlank()) {
                    if (nowMs >= targetExitMs) {
                        return false
                    }
                    val minsLeft = ((targetExitMs - nowMs).coerceAtLeast(1L) + 59_999L) / 60_000L
                    if (label.isNotBlank()) {
                        message = "$label namazının çıkmasına $minsLeft dakika kaldı."
                    }
                }

                val notifId = intent.getIntExtra(DayTimelineReminderScheduler.EXTRA_NOTIFICATION_ID, 8299)
                NotificationHelper.ensureChannelsInitialized(context)
                runCatching {
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val contentPi = PendingIntent.getActivity(
                        context,
                        notifId,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID_PRAYER_REMINDER)
                        .setSmallIcon(R.drawable.ic_stat_crescent)
                        .setColor(ContextCompat.getColor(context, R.color.brand_primary))
                        .setContentTitle(title)
                        .setContentText(message)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .setContentIntent(contentPi)
                        .build()

                    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    manager?.notify(notifId, notification)
                }
                return true
            } finally {
                if (rescheduleAfter) {
                    runCatching { DayTimelineReminderScheduler.rescheduleAll(context) }
                }
            }
        }
    }
}
