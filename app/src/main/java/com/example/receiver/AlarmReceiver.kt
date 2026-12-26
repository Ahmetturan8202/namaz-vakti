package com.example.receiver

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.alarm.AlarmFullScreenHelper
import com.example.alarm.AlarmScheduler
import com.example.data.local.AppDatabase
import com.example.notification.NotificationHelper
import com.example.service.AlarmService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val STANDARD_CHANNEL_ID = NotificationHelper.CHANNEL_ID_PRAYER_REMINDER
        const val ACTION_DISMISS_NOTIFICATION = "com.example.ACTION_DISMISS_NOTIFICATION"
        const val WIDGET_UPDATE_TIMEOUT_MILLIS = 8_000L

        internal suspend fun runPostAlarmTasks(
            reschedule: suspend () -> Unit,
            updateWidgets: suspend () -> Unit,
            widgetTimeoutMillis: Long = WIDGET_UPDATE_TIMEOUT_MILLIS
        ): Boolean {
            reschedule()
            return withTimeoutOrNull(widgetTimeoutMillis) {
                updateWidgets()
                true
            } ?: false
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_DISMISS_NOTIFICATION) {
            val notifId = intent.getIntExtra("notification_id", 0)
            if (notifId != 0) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager?.cancel(notifId)
            }
            return
        }

        val prayerName = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_NAME) ?: "Namaz Vakti"
        val prayerTime = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_TIME) ?: ""
        val offsetMinutes = intent.getIntExtra(AlarmScheduler.EXTRA_OFFSET_MINUTES, 0)
        val isAggressive = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_AGGRESSIVE, false)
        val triggeredRequestCode = intent.getIntExtra(
            AlarmScheduler.EXTRA_REQUEST_CODE,
            AlarmScheduler.resolveRequestCode(prayerName, offsetMinutes, isAggressive)
        )

        Log.d("AlarmReceiver", "Received alarm: $prayerName, offset: $offsetMinutes, aggressive: $isAggressive, code: $triggeredRequestCode")

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (isAggressive) {
                    AlarmFullScreenHelper.acquireScreenWakeLock(
                        context = context,
                        tag = "PrayerApp:AlarmReceiverWakeLock",
                        timeoutMs = AlarmFullScreenHelper.DEFAULT_SCREEN_WAKELOCK_TIMEOUT_MS
                    )

                    // Start Aggressive Foreground Service with looping MediaPlayer
                    val serviceIntent = Intent(context, AlarmService::class.java).apply {
                        action = AlarmService.ACTION_START_AGGRESSIVE_ALARM
                        putExtra("prayer_name", prayerName)
                        putExtra("prayer_time", prayerTime)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        ContextCompat.startForegroundService(context, serviceIntent)
                    } else {
                        context.startService(serviceIntent)
                    }

                    // Also launch full-screen AlarmActivity
                    try {
                        val activityIntent = Intent(context, com.example.alarm.AlarmActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra("prayer_name", prayerName)
                            putExtra("prayer_time", prayerTime)
                        }
                        context.startActivity(activityIntent)
                    } catch (e: Exception) {
                        Log.d("AlarmReceiver", "startActivity fallback, fullScreenIntent handles lockscreen", e)
                    }
                } else {
                    // Fetch prayer-specific sound mode and sound URI from Room Database
                    val db = AppDatabase.getInstance(context)
                    val settings = db.alarmSettingsDao().getSettings()
                    val prayerMode = settings?.getModeForPrayer(prayerName) ?: "SOUND"
                    val prayerSoundUriString = settings?.getSoundUriForPrayer(prayerName)
                    val soundUri = NotificationHelper.parseSoundUri(context, prayerSoundUriString)

                    // Ensure prayer channel is configured for this specific prayer and mode
                    val channelId = NotificationHelper.ensurePrayerChannelCreated(context, prayerName, prayerMode, soundUri)

                    // Launch Full-Screen Dialog Popup Activity (if not silent)
                    if (prayerMode != "SILENT") {
                        AlarmFullScreenHelper.acquireScreenWakeLock(
                            context = context,
                            tag = "PrayerApp:PrayerPopupReceiverWakeLock",
                            timeoutMs = AlarmFullScreenHelper.DEFAULT_SCREEN_WAKELOCK_TIMEOUT_MS
                        )
                        try {
                            val popupIntent = Intent(context, com.example.alarm.PrayerPopupActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                putExtra(AlarmScheduler.EXTRA_PRAYER_NAME, prayerName)
                                putExtra(AlarmScheduler.EXTRA_PRAYER_TIME, prayerTime)
                                putExtra(AlarmScheduler.EXTRA_OFFSET_MINUTES, offsetMinutes)
                                putExtra("extra_mode", prayerMode)
                                putExtra("extra_sound_uri", soundUri.toString())
                                putExtra("extra_sound_handled_by_channel", true)
                            }
                            context.startActivity(popupIntent)
                        } catch (e: Exception) {
                            Log.d("AlarmReceiver", "Could not start PrayerPopupActivity directly, fullScreenIntent will handle", e)
                        }
                    }

                    // Show notification with custom mode and sound
                    showStandardPrayerNotification(context, prayerName, prayerTime, offsetMinutes, soundUri, prayerMode, channelId)
                }

                // Reschedule the triggered alarm BEFORE updating widgets so slow widget fetches cannot drop the next alarm
                val isTest = prayerName.contains("Test", ignoreCase = true)
                if (!isTest) {
                    val completed = runPostAlarmTasks(
                        reschedule = {
                            if (triggeredRequestCode >= 0) {
                                val db = AppDatabase.getInstance(context)
                                val settings = db.alarmSettingsDao().getSettings()
                                val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                                    .format(java.util.Calendar.getInstance().time)
                                val allDays = db.prayerDao().getAllDays()
                                val daysMap = allDays.associateBy { it.date }
                                val anchorDay = db.prayerDao().getDay(todayStr) ?: db.prayerDao().getLatestDay()
                                if (anchorDay != null && settings != null) {
                                    AlarmScheduler.rescheduleTriggeredAlarm(
                                        context = context,
                                        requestCode = triggeredRequestCode,
                                        todayEntity = anchorDay,
                                        settings = settings,
                                        daysMap = daysMap
                                    )
                                }
                            }
                        },
                        updateWidgets = {
                            runCatching {
                                com.example.widget.WidgetUpdateHelper.updateAllSuspend(context)
                            }.onFailure {
                                Log.w("AlarmReceiver", "Failed updating widgets on prayer alarm", it)
                            }
                        }
                    )
                    if (!completed) {
                        Log.w("AlarmReceiver", "Widget update timed out after ${WIDGET_UPDATE_TIMEOUT_MILLIS}ms")
                    }
                }
            } catch (e: Exception) {
                Log.e("AlarmReceiver", "Error processing alarm broadcast", e)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    private fun showStandardPrayerNotification(
        context: Context,
        prayerName: String,
        prayerTime: String,
        offsetMinutes: Int,
        soundUri: Uri,
        mode: String,
        channelId: String
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Full Screen Intent to wake screen and show PrayerPopupActivity when device is locked
        val popupIntent = Intent(context, com.example.alarm.PrayerPopupActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_PRAYER_NAME, prayerName)
            putExtra(AlarmScheduler.EXTRA_PRAYER_TIME, prayerTime)
            putExtra(AlarmScheduler.EXTRA_OFFSET_MINUTES, offsetMinutes)
            putExtra("extra_mode", mode)
            putExtra("extra_sound_uri", soundUri.toString())
            putExtra("extra_sound_handled_by_channel", true)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            prayerName.hashCode() + 3000,
            popupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            prayerName.hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_DISMISS_NOTIFICATION
            putExtra("notification_id", prayerName.hashCode())
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            prayerName.hashCode() + 5000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (offsetMinutes > 0) {
            "$prayerName Vakti Yaklaşıyor"
        } else {
            "$prayerName Vakti"
        }

        val timeRemainingStr = if (offsetMinutes >= 60) {
            val h = offsetMinutes / 60
            val m = offsetMinutes % 60
            if (m > 0) "$h saat $m dakika" else "$h saat"
        } else {
            "$offsetMinutes dakika"
        }

        val modeHint = when (mode) {
            "VIBRATE" -> " [Titreşim]"
            "SILENT" -> " [Sessiz]"
            else -> ""
        }

        val text = if (offsetMinutes > 0) {
            "$prayerName namazına $timeRemainingStr kaldı ($prayerTime).$modeHint"
        } else {
            "$prayerName vakti girdi ($prayerTime). Haydin namaza, haydin kurtuluşa!$modeHint"
        }

        val openTesbihatIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TESBIHAT, true)
        }
        val openTesbihatPendingIntent = PendingIntent.getActivity(
            context,
            prayerName.hashCode() + 7000,
            openTesbihatIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_menu_compass, "Tesbihatı aç", openTesbihatPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Tamam", dismissPendingIntent)

        when (mode) {
            "SILENT" -> {
                builder.setPriority(NotificationCompat.PRIORITY_LOW)
                builder.setSilent(true)
            }
            "VIBRATE" -> {
                builder.setPriority(NotificationCompat.PRIORITY_HIGH)
                builder.setVibrate(longArrayOf(0, 500, 250, 500))
                builder.setSound(null)
                builder.setFullScreenIntent(fullScreenPendingIntent, true)
            }
            else -> { // SOUND
                builder.setPriority(NotificationCompat.PRIORITY_MAX)
                builder.setSound(soundUri)
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE)
                builder.setFullScreenIntent(fullScreenPendingIntent, true)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            manager.notify(prayerName.hashCode(), builder.build())
        } catch (se: SecurityException) {
            Log.w("AlarmReceiver", "Missing notification permission for $prayerName", se)
        }
    }
}
