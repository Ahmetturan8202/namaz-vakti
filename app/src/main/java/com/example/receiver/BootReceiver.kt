package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.alarm.AlarmScheduler
import com.example.data.local.AppDatabase
import com.example.data.worker.PrayerTimesRefreshScheduler
import com.example.service.PrayerForegroundService
import com.example.widget.scheduleActiveWidgetTickAlarms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class BootReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        const val ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d("BootReceiver", "Received broadcast: $action")

        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == ACTION_QUICKBOOT_POWERON ||
            action == ACTION_HTC_QUICKBOOT_POWERON ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = AppDatabase.getInstance(context)
                    val settings = db.alarmSettingsDao().getSettings()
                    com.example.notification.NotificationHelper.ensureChannelsInitialized(context)
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
                    val allDays = db.prayerDao().getAllDays()
                    val daysMap = allDays.associateBy { it.date }
                    val anchorDay = db.prayerDao().getDay(todayStr) ?: db.prayerDao().getLatestDay()

                    if (anchorDay != null && settings != null) {
                        AlarmScheduler.scheduleAllAlarms(context, anchorDay, settings, daysMap)
                    }
                    com.example.geofence.PrayerTimeSilenceManager.scheduleAllAlarms(context)
                    com.example.geofence.MosqueGeofenceManager.syncMosqueGeofences(context)
                    com.example.geofence.MosqueGeofenceManager.reconcileSilenceState(
                        context = context,
                        forceReregisterTempGeofence = true
                    )
                    if (anchorDay != null && settings?.mosqueModeEnabled == true) {
                        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                        if (alarmManager != null) {
                            val hasActiveMosques = db.mosqueDao().getActiveMosques().isNotEmpty()
                            AlarmScheduler.scheduleMosqueModeAlarms(
                                context = context,
                                alarmManager = alarmManager,
                                todayEntity = anchorDay,
                                settings = settings,
                                daysMap = daysMap,
                                hasActiveMosquesOverride = hasActiveMosques
                            )
                        }
                    }
                    com.example.notification.ReligiousDayReminderManager.rescheduleReminders(context)
                    com.example.alarm.SpecialReminderScheduler.scheduleAll(context)
                    com.example.notification.HatimReminderScheduler.syncSchedule(context)
                    com.example.alarm.DayTimelineReminderScheduler.rescheduleAll(context)
                    com.example.alarm.WeeklySummaryScheduler.syncSchedule(context)
                    com.example.alarm.WakeTaskPreferences.readPendingSnooze(context)?.let { snooze ->
                        val nowMs = System.currentTimeMillis()
                        if (snooze.triggerAtMillis > nowMs) {
                            val snoozeIntent = Intent(context, com.example.receiver.AlarmSnoozeReceiver::class.java).apply {
                                putExtra("prayer_name", snooze.prayerName)
                                putExtra("prayer_time", snooze.prayerTime)
                                putExtra(com.example.receiver.AlarmSnoozeReceiver.EXTRA_USED_SNOOZE_COUNT, snooze.usedCount)
                            }
                            val snoozePi = android.app.PendingIntent.getBroadcast(
                                context,
                                com.example.receiver.AlarmSnoozeReceiver.REQUEST_CODE_SNOOZE,
                                snoozeIntent,
                                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                            )
                            com.example.alarm.ReliableAlarm.schedule(context, snooze.triggerAtMillis, snoozePi)
                        } else {
                            com.example.alarm.WakeTaskPreferences.clearPendingSnooze(context)
                        }
                    }
                    com.example.widget.PrayerWidgetProvider.updateAllWidgets(context)
                    scheduleActiveWidgetTickAlarms(context, anchorDay)
                    PrayerTimesRefreshScheduler.syncPeriodicRefresh(context)

                    if (settings?.foregroundServiceEnabled == true) {
                        runCatching {
                            val serviceIntent = Intent(context, PrayerForegroundService::class.java)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                ContextCompat.startForegroundService(context, serviceIntent)
                            } else {
                                context.startService(serviceIntent)
                            }
                        }.onFailure {
                            Log.w("BootReceiver", "Unable to start foreground service on $action", it)
                        }
                    }
                } catch (e: Exception) {
                    Log.e("BootReceiver", "Error restoring alarms on boot", e)
                } finally {
                    pendingResult?.finish()
                }
            }
        }
    }
}
