package com.example.receiver

import android.Manifest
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
import com.example.notification.ReligiousDayReminderManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReligiousDayReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!ReligiousDayReminderManager.isEnabled(context)) return

        val title = intent.getStringExtra(ReligiousDayReminderManager.EXTRA_TITLE) ?: return
        val body = intent.getStringExtra(ReligiousDayReminderManager.EXTRA_BODY) ?: ""
        val notifId = intent.getIntExtra(ReligiousDayReminderManager.EXTRA_NOTIFICATION_ID, 71000)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReligiousDayReminderManager.ensureChannelCreated(context)

                val canPost = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED

                if (canPost) {
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val contentPendingIntent = PendingIntent.getActivity(
                        context,
                        notifId,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val notification = NotificationCompat.Builder(
                        context,
                        ReligiousDayReminderManager.CHANNEL_ID_RELIGIOUS_DAYS
                    )
                        .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
                        .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .setAutoCancel(true)
                        .setContentIntent(contentPendingIntent)
                        .build()

                    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    manager?.notify(notifId, notification)
                }

                // Bir sonraki dini günlerin hatırlatmalarını güncel tut
                ReligiousDayReminderManager.rescheduleReminders(context)
            } catch (e: Exception) {
                Log.e("ReligiousDayReceiver", "Error posting religious day reminder", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
