package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.alarm.AlarmFullScreenHelper
import com.example.alarm.WakeTaskPreferences
import com.example.service.AlarmService

class AlarmSnoozeReceiver : BroadcastReceiver() {

    companion object {
        const val REQUEST_CODE_SNOOZE = 8301
        const val EXTRA_USED_SNOOZE_COUNT = "extra_used_snooze_count"
        const val ACTION_CANCEL_SNOOZE = "com.example.ACTION_CANCEL_SNOOZE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CANCEL_SNOOZE) {
            AlarmService.cancelPendingSnooze(context)
            return
        }

        val prayerName = intent.getStringExtra("prayer_name") ?: "Sabah Namazı"
        val prayerTime = intent.getStringExtra("prayer_time") ?: ""
        val usedCount = intent.getIntExtra(EXTRA_USED_SNOOZE_COUNT, 1)
        val sunriseMillis = intent.getLongExtra(AlarmService.EXTRA_SUNRISE_MILLIS, 0L)

        WakeTaskPreferences.clearPendingSnooze(context)
        AlarmService.cancelSnoozeNotification(context)

        AlarmFullScreenHelper.acquireScreenWakeLock(
            context = context,
            tag = "PrayerApp:AlarmSnoozeWakeLock",
            timeoutMs = AlarmFullScreenHelper.DEFAULT_SCREEN_WAKELOCK_TIMEOUT_MS
        )

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_AGGRESSIVE_ALARM
            putExtra("prayer_name", prayerName)
            putExtra("prayer_time", prayerTime)
            putExtra(EXTRA_USED_SNOOZE_COUNT, usedCount)
            if (sunriseMillis > 0L) {
                putExtra(AlarmService.EXTRA_SUNRISE_MILLIS, sunriseMillis)
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        }
    }
}
