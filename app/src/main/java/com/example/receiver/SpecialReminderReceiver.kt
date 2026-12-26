package com.example.receiver

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.alarm.SpecialReminderScheduler
import com.example.data.local.RamadanHelper
import com.example.ui.kuran.KuranActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Ramazan (sahur & iftar) ve Cuma / Perşembe Kehf hatırlatmalarını ayrı bildirim kanallarıyla gösterir
 * ve tetiklendikten sonra bir sonraki günü yeniden planlar.
 */
class SpecialReminderReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID_RAMADAN = "ramadan_reminders_v1"
        const val CHANNEL_ID_FRIDAY = "friday_reminders_v1"

        private const val NOTIF_ID_SAHUR = 72001
        private const val NOTIF_ID_IFTAR = 72002
        private const val NOTIF_ID_FRIDAY = 72003
        private const val NOTIF_ID_THURSDAY_KEHF = 72004

        private const val TAG = "SpecialReminderReceiver"

        const val MAX_LATENESS_MILLIS = 30 * 60_000L

        internal fun isAlarmTooLate(
            plannedMillis: Long,
            nowMillis: Long,
            maxLatenessMillis: Long = MAX_LATENESS_MILLIS
        ): Boolean {
            return plannedMillis > 0L && (nowMillis - plannedMillis) > maxLatenessMillis
        }

        private fun canPostNotifications(context: Context): Boolean {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        }

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            if (manager.getNotificationChannel(CHANNEL_ID_RAMADAN) == null) {
                val ramadanChannel = NotificationChannel(
                    CHANNEL_ID_RAMADAN,
                    "Ramazan (Sahur ve İftar)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Sahur hatırlatıcısı ve iftar vakti bildirimleri"
                    enableVibration(true)
                }
                manager.createNotificationChannel(ramadanChannel)
            }

            if (manager.getNotificationChannel(CHANNEL_ID_FRIDAY) == null) {
                val fridayChannel = NotificationChannel(
                    CHANNEL_ID_FRIDAY,
                    "Cuma Hatırlatmaları",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Cuma namazı ve Perşembe akşamı Kehf suresi hatırlatmaları"
                    enableVibration(true)
                }
                manager.createNotificationChannel(fridayChannel)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val minutesBefore = intent.getIntExtra(SpecialReminderScheduler.EXTRA_MINUTES_BEFORE, 0)
        val plannedMillis = intent.getLongExtra(SpecialReminderScheduler.EXTRA_PLANNED_TRIGGER_MILLIS, 0L)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (isAlarmTooLate(plannedMillis, System.currentTimeMillis())) {
                    Log.w(TAG, "Special reminder $action arrived >30 min late; skipping notification and rescheduling")
                } else {
                    ensureChannels(context)
                    when (action) {
                        SpecialReminderScheduler.ACTION_SAHUR_REMINDER -> showSahurNotification(context, minutesBefore)
                        SpecialReminderScheduler.ACTION_IFTAR_REMINDER -> showIftarNotification(context)
                        SpecialReminderScheduler.ACTION_FRIDAY_REMINDER -> showFridayNotification(context, minutesBefore)
                        SpecialReminderScheduler.ACTION_THURSDAY_KEHF_REMINDER -> showThursdayKehfNotification(context)
                    }
                }
                SpecialReminderScheduler.scheduleAll(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error handling special reminder broadcast: $action", e)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    private fun showSahurNotification(context: Context, minutesBefore: Int) {
        if (!canPostNotifications(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val safeMin = if (minutesBefore > 0) minutesBefore else RamadanHelper.DEFAULT_SAHUR_MINUTES_BEFORE

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_SAHUR,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val text = "İmsak vaktine $safeMin dakika kaldı. Sahura kalkmayı ve niyet etmeyi unutmayın."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_RAMADAN)
            .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
            .setColor(ContextCompat.getColor(context, com.example.R.color.brand_primary))
            .setContentTitle("Sahur Vakti Yaklaşıyor")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching { manager.notify(NOTIF_ID_SAHUR, notification) }
            .onFailure { Log.w(TAG, "Failed to post sahur notification", it) }
    }

    private fun showIftarNotification(context: Context) {
        if (!canPostNotifications(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_IFTAR,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val duaText = "${RamadanHelper.IFTAR_DUA_TR}\n${RamadanHelper.IFTAR_DUA_MEANING}"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_RAMADAN)
            .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
            .setColor(ContextCompat.getColor(context, com.example.R.color.brand_primary))
            .setContentTitle(RamadanHelper.IFTAR_NOTIFICATION_TITLE)
            .setContentText(RamadanHelper.IFTAR_DUA_TR)
            .setStyle(NotificationCompat.BigTextStyle().bigText(duaText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching { manager.notify(NOTIF_ID_IFTAR, notification) }
            .onFailure { Log.w(TAG, "Failed to post iftar notification", it) }
    }

    private fun showFridayNotification(context: Context, minutesBefore: Int) {
        if (!canPostNotifications(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val safeMin = if (minutesBefore > 0) minutesBefore else RamadanHelper.DEFAULT_FRIDAY_MINUTES_BEFORE

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_FRIDAY,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val text = "Öğle (Cuma) namazına $safeMin dakika kaldı. Hayırlı cumalar!"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_FRIDAY)
            .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
            .setColor(ContextCompat.getColor(context, com.example.R.color.brand_primary))
            .setContentTitle("Cuma namazı yaklaşıyor")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching { manager.notify(NOTIF_ID_FRIDAY, notification) }
            .onFailure { Log.w(TAG, "Failed to post Friday notification", it) }
    }

    private fun showThursdayKehfNotification(context: Context) {
        if (!canPostNotifications(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val kehfPage = RamadanHelper.resolveKehfStartMushafPage()
        val openKehfIntent = Intent(context, KuranActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("EXTRA_START_PAGE", kehfPage)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_THURSDAY_KEHF,
            openKehfIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_FRIDAY)
            .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
            .setColor(ContextCompat.getColor(context, com.example.R.color.brand_primary))
            .setContentTitle("Cuma gecesi: Kehf suresi okumayı unutmayın")
            .setContentText("Kehf suresini açmak için dokunun.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching { manager.notify(NOTIF_ID_THURSDAY_KEHF, notification) }
            .onFailure { Log.w(TAG, "Failed to post Thursday Kehf notification", it) }
    }
}
