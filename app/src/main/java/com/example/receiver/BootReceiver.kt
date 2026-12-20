package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.alarm.AlarmScheduler
import com.example.data.local.AppDatabase
import com.example.service.PrayerForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d("BootReceiver", "Received broadcast: $action")

        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = AppDatabase.getInstance(context)
                    val settings = db.alarmSettingsDao().getSettings() ?: return@launch
                    com.example.notification.NotificationHelper.ensureChannelsInitialized(context)
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
                    val todayEntity = db.prayerDao().getDay(todayStr)
                    if (todayEntity != null) {
                        AlarmScheduler.scheduleAllAlarms(context, todayEntity, settings)
                    }
                    com.example.geofence.PrayerTimeSilenceManager.scheduleAllAlarms(context)
                    com.example.notification.ReligiousDayReminderManager.rescheduleReminders(context)
                    com.example.widget.PrayerWidgetProvider.updateAllWidgets(context)

                    if (settings.foregroundServiceEnabled) {
                        val serviceIntent = Intent(context, PrayerForegroundService::class.java)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            ContextCompat.startForegroundService(context, serviceIntent)
                        } else {
                            context.startService(serviceIntent)
                        }
                    }
                } catch (e: Exception) {
                    Log.e("BootReceiver", "Error restoring alarms on boot", e)
                }
            }
        }
    }
}
