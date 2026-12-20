package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.RamadanHelper
import com.example.data.local.SpecialReminderPreferences
import com.example.data.local.SpecialReminderSettings
import com.example.data.local.entity.PrayerDayEntity
import com.example.receiver.SpecialReminderReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Ramazan (sahur & iftar) ve Cuma (Cuma namazı & Perşembe Kehf) hatırlatma alarmlarını planlar.
 * Mevcut vakit alarm requestCode'larıyla çakışmaması için 71001..71004 aralığını kullanır.
 */
object SpecialReminderScheduler {

    const val ACTION_SAHUR_REMINDER = "com.example.ACTION_SAHUR_REMINDER"
    const val ACTION_IFTAR_REMINDER = "com.example.ACTION_IFTAR_REMINDER"
    const val ACTION_FRIDAY_REMINDER = "com.example.ACTION_FRIDAY_REMINDER"
    const val ACTION_THURSDAY_KEHF_REMINDER = "com.example.ACTION_THURSDAY_KEHF_REMINDER"

    const val EXTRA_MINUTES_BEFORE = "extra_minutes_before"
    const val EXTRA_TARGET_TIME = "extra_target_time"

    const val RC_SAHUR = 71001
    const val RC_IFTAR = 71002
    const val RC_FRIDAY = 71003
    const val RC_THURSDAY_KEHF = 71004

    private const val TAG = "SpecialReminderSched"

    suspend fun scheduleAll(context: Context) = withContext(Dispatchers.IO) {
        try {
            val appCtx = context.applicationContext
            val settings = SpecialReminderPreferences.getInstance(appCtx).getSettings()
            val db = AppDatabase.getInstance(appCtx)
            val allDays = db.prayerDao().getAllDays()
            val latestDay = db.prayerDao().getLatestDay()
            scheduleWithData(appCtx, settings, allDays, latestDay)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule special reminders", e)
        }
    }

    fun scheduleWithData(
        context: Context,
        settings: SpecialReminderSettings,
        allDays: List<PrayerDayEntity>,
        fallbackDay: PrayerDayEntity? = allDays.lastOrNull(),
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val daysByIso = allDays.associateBy { it.date }

        // 1. Sahur hatırlatıcısı (sadece Ramazan modu ve sahur hatırlatıcı açıksa)
        if (settings.ramadanModeEnabled && settings.sahurReminderEnabled) {
            val trigger = RamadanHelper.computeNextSahurTriggerMillis(
                nowMillis = nowMillis,
                daysByIso = daysByIso,
                minutesBefore = settings.sahurMinutesBefore
            )
            if (trigger != null) {
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = RC_SAHUR,
                    action = ACTION_SAHUR_REMINDER,
                    triggerAtMillis = trigger,
                    minutesBefore = settings.sahurMinutesBefore
                )
            } else {
                cancelAlarm(context, alarmManager, RC_SAHUR, ACTION_SAHUR_REMINDER)
            }
        } else {
            cancelAlarm(context, alarmManager, RC_SAHUR, ACTION_SAHUR_REMINDER)
        }

        // 2. İftar bildirimi (sadece Ramazan modu ve iftar bildirimi açıksa)
        if (settings.ramadanModeEnabled && settings.iftarReminderEnabled) {
            val trigger = RamadanHelper.computeNextIftarTriggerMillis(
                nowMillis = nowMillis,
                daysByIso = daysByIso
            )
            if (trigger != null) {
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = RC_IFTAR,
                    action = ACTION_IFTAR_REMINDER,
                    triggerAtMillis = trigger
                )
            } else {
                cancelAlarm(context, alarmManager, RC_IFTAR, ACTION_IFTAR_REMINDER)
            }
        } else {
            cancelAlarm(context, alarmManager, RC_IFTAR, ACTION_IFTAR_REMINDER)
        }

        // 3. Cuma namazı hatırlatıcısı
        if (settings.fridayReminderEnabled) {
            val trigger = RamadanHelper.computeNextFridayJumuahTriggerMillis(
                nowMillis = nowMillis,
                daysByIso = daysByIso,
                fallbackDhuhr = fallbackDay?.dhuhr,
                minutesBefore = settings.fridayMinutesBefore
            )
            if (trigger != null) {
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = RC_FRIDAY,
                    action = ACTION_FRIDAY_REMINDER,
                    triggerAtMillis = trigger,
                    minutesBefore = settings.fridayMinutesBefore
                )
            } else {
                cancelAlarm(context, alarmManager, RC_FRIDAY, ACTION_FRIDAY_REMINDER)
            }
        } else {
            cancelAlarm(context, alarmManager, RC_FRIDAY, ACTION_FRIDAY_REMINDER)
        }

        // 4. Perşembe akşamı Kehf suresi hatırlatıcısı
        if (settings.fridayReminderEnabled && settings.thursdayKehfEnabled) {
            val trigger = RamadanHelper.computeNextThursdayKehfTriggerMillis(
                nowMillis = nowMillis,
                daysByIso = daysByIso,
                fallbackMaghrib = fallbackDay?.maghrib
            )
            if (trigger != null) {
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = RC_THURSDAY_KEHF,
                    action = ACTION_THURSDAY_KEHF_REMINDER,
                    triggerAtMillis = trigger
                )
            } else {
                cancelAlarm(context, alarmManager, RC_THURSDAY_KEHF, ACTION_THURSDAY_KEHF_REMINDER)
            }
        } else {
            cancelAlarm(context, alarmManager, RC_THURSDAY_KEHF, ACTION_THURSDAY_KEHF_REMINDER)
        }
    }

    private fun scheduleExactAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        action: String,
        triggerAtMillis: Long,
        minutesBefore: Int = 0
    ) {
        val intent = Intent(context, SpecialReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_MINUTES_BEFORE, minutesBefore)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm denied for $action, falling back to inexact", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun cancelAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        action: String
    ) {
        val intent = Intent(context, SpecialReminderReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }
}
