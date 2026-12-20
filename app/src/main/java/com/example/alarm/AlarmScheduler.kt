package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.geofence.MosqueModeAlarmReceiver
import com.example.receiver.AlarmReceiver
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object AlarmScheduler {

    const val EXTRA_PRAYER_NAME = "extra_prayer_name"
    const val EXTRA_PRAYER_TIME = "extra_prayer_time"
    const val EXTRA_OFFSET_MINUTES = "extra_offset_minutes"
    const val EXTRA_IS_AGGRESSIVE = "extra_is_aggressive"

    const val REQUEST_CODE_BASE = 1000
    const val REQUEST_CODE_EARLY_BASE = 2000
    const val REQUEST_CODE_AGGRESSIVE = 9999

    data class PrayerScheduleConfig(
        val name: String,
        val timeStr: String,
        val exactEnabled: Boolean,
        val days: String,
        val earlyEnabled: Boolean,
        val offsetMinutes: Int
    )

    fun scheduleAllAlarms(context: Context, todayEntity: PrayerDayEntity, settings: AlarmSettingsEntity) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // Check if exact alarm permission is granted on Android 12+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!alarmManager.canScheduleExactAlarms()) {
                Log.w("AlarmScheduler", "Exact alarm permission not granted")
            }
        }

        // 1. Schedule Aggressive Fajr Alarm (Sunrise minus 60 minutes)
        if (settings.aggressiveFajrAlarmEnabled) {
            scheduleAggressiveFajrAlarm(context, alarmManager, todayEntity, settings)
        } else {
            cancelAlarm(context, alarmManager, REQUEST_CODE_AGGRESSIVE)
        }

        // 2. Schedule standard prayers with per-prayer exact notification and early reminder
        val prayers = listOf(
            PrayerScheduleConfig("İmsak", todayEntity.fajr, settings.fajrEnabled, settings.fajrDays, settings.fajrEarlyEnabled, settings.fajrOffsetMinutes),
            PrayerScheduleConfig("Güneş", todayEntity.sunrise, settings.sunriseEnabled, settings.sunriseDays, settings.sunriseEarlyEnabled, settings.sunriseOffsetMinutes),
            PrayerScheduleConfig("Öğle", todayEntity.dhuhr, settings.dhuhrEnabled, settings.dhuhrDays, settings.dhuhrEarlyEnabled, settings.dhuhrOffsetMinutes),
            PrayerScheduleConfig("İkindi", todayEntity.asr, settings.asrEnabled, settings.asrDays, settings.asrEarlyEnabled, settings.asrOffsetMinutes),
            PrayerScheduleConfig("Akşam", todayEntity.maghrib, settings.maghribEnabled, settings.maghribDays, settings.maghribEarlyEnabled, settings.maghribOffsetMinutes),
            PrayerScheduleConfig("Yatsı", todayEntity.isha, settings.ishaEnabled, settings.ishaDays, settings.ishaEarlyEnabled, settings.ishaOffsetMinutes)
        )

        prayers.forEachIndexed { index, config ->
            val exactCode = REQUEST_CODE_BASE + index
            val earlyCode = REQUEST_CODE_EARLY_BASE + index

            // A) Vakit Girdiğinde Bildirim (Exact time, offset=0)
            if (config.exactEnabled) {
                schedulePrayerAlarm(context, alarmManager, todayEntity.date, config.name, config.timeStr, 0, exactCode, settings)
            } else {
                cancelAlarm(context, alarmManager, exactCode)
            }

            // B) Vakit Öncesinde Bildirim (Early reminder, offset > 0)
            if (config.earlyEnabled && config.offsetMinutes > 0) {
                schedulePrayerAlarm(context, alarmManager, todayEntity.date, config.name, config.timeStr, config.offsetMinutes, earlyCode, settings)
            } else {
                cancelAlarm(context, alarmManager, earlyCode)
            }
        }

        // 3. Schedule Smart Mosque Mode Preparation Alarms (20 minutes before each prayer)
        if (settings.mosqueModeEnabled) {
            scheduleMosqueModeAlarms(context, alarmManager, todayEntity, settings)
        } else {
            cancelAllMosqueModeAlarms(context, alarmManager)
        }
    }

    private fun scheduleAggressiveFajrAlarm(
        context: Context,
        alarmManager: AlarmManager,
        todayEntity: PrayerDayEntity,
        settings: AlarmSettingsEntity
    ) {
        val calendar = parseDateTime(todayEntity.date, todayEntity.sunrise) ?: return
        // Subtract user selected minutes (e.g. 15, 30, 45, 60, 90) for aggressive alarm
        val minutesBefore = if (settings.aggressiveFajrMinutesBeforeSunrise > 0) {
            settings.aggressiveFajrMinutesBeforeSunrise
        } else {
            60
        }
        calendar.add(Calendar.MINUTE, -minutesBefore)

        val now = System.currentTimeMillis()
        // If it already passed today or is within 2 minutes of now (currently firing or just fired), advance to tomorrow!
        if (calendar.timeInMillis <= now + 2 * 60 * 1000L) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }

        // Find next enabled day
        var daysChecked = 0
        while (!isDayEnabled(calendar.get(Calendar.DAY_OF_WEEK), settings.fajrDays) && daysChecked < 7) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
            daysChecked++
        }
        if (daysChecked >= 7) {
            cancelAlarm(context, alarmManager, REQUEST_CODE_AGGRESSIVE)
            return
        }

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_NAME, "Sabah Namazı Vakti Çıkıyor")
            putExtra(EXTRA_PRAYER_TIME, todayEntity.sunrise)
            putExtra(EXTRA_OFFSET_MINUTES, minutesBefore)
            putExtra(EXTRA_IS_AGGRESSIVE, true)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_AGGRESSIVE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context, MainActivity::class.java)
        val showPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_AGGRESSIVE,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmClockInfo = AlarmManager.AlarmClockInfo(calendar.timeInMillis, showPendingIntent)
        try {
            alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
            Log.d("AlarmScheduler", "Aggressive Fajr Alarm scheduled for: ${calendar.time} ($minutesBefore mins before sunrise)")
        } catch (e: Exception) {
            Log.e("AlarmScheduler", "Failed to schedule aggressive alarm", e)
        }
    }

    private fun schedulePrayerAlarm(
        context: Context,
        alarmManager: AlarmManager,
        dateStr: String,
        name: String,
        timeStr: String,
        offsetMinutes: Int,
        requestCode: Int,
        settings: AlarmSettingsEntity
    ) {
        val calendar = parseDateTime(dateStr, timeStr) ?: return
        if (offsetMinutes > 0) {
            calendar.add(Calendar.MINUTE, -offsetMinutes)
        }

        val prayerDays = when (name) {
            "İmsak" -> settings.fajrDays
            "Güneş" -> settings.sunriseDays
            "Öğle" -> settings.dhuhrDays
            "İkindi" -> settings.asrDays
            "Akşam" -> settings.maghribDays
            "Yatsı" -> settings.ishaDays
            else -> settings.fajrDays
        }

        val now = System.currentTimeMillis()
        // If it already passed today or is within 2 minutes of now (currently firing or just fired), advance to next day!
        if (calendar.timeInMillis <= now + 2 * 60 * 1000L) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }

        // Find next enabled day
        var daysChecked = 0
        while (!isDayEnabled(calendar.get(Calendar.DAY_OF_WEEK), prayerDays) && daysChecked < 7) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
            daysChecked++
        }
        if (daysChecked >= 7) {
            cancelAlarm(context, alarmManager, requestCode)
            return
        }

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_NAME, name)
            putExtra(EXTRA_PRAYER_TIME, timeStr)
            putExtra(EXTRA_OFFSET_MINUTES, offsetMinutes)
            putExtra(EXTRA_IS_AGGRESSIVE, false)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context, MainActivity::class.java)
        val showPendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmClockInfo = AlarmManager.AlarmClockInfo(calendar.timeInMillis, showPendingIntent)
        try {
            alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
            Log.d("AlarmScheduler", "Prayer alarm for $name scheduled for: ${calendar.time}")
        } catch (e: Exception) {
            Log.e("AlarmScheduler", "Failed to set prayer alarm for $name", e)
        }
    }

    fun cancelAlarm(context: Context, alarmManager: AlarmManager, requestCode: Int) {
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
        }
    }

    fun isDayEnabled(calendarDayOfWeek: Int, enabledDaysStr: String): Boolean {
        // Calendar.MONDAY = 2, Calendar.SUNDAY = 1
        // Map to 1=Mon, 2=Tue, 3=Wed, 4=Thu, 5=Fri, 6=Sat, 7=Sun
        val dayIndex = when (calendarDayOfWeek) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
        val daysList = enabledDaysStr.split(",").mapNotNull { it.trim().toIntOrNull() }
        return daysList.contains(dayIndex)
    }

    fun parseDateTime(dateStr: String, timeStr: String): Calendar? {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            val date = sdf.parse("$dateStr $timeStr") ?: return null
            Calendar.getInstance().apply {
                time = date
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (e: Exception) {
            null
        }
    }

    const val REQUEST_CODE_MOSQUE_BASE = 6000

    /**
     * Schedules Time-Bound preparation alarms 20 minutes before each congregational prayer time.
     * Batarya tüketimini kelimenin tam anlamıyla sıfıra indiren mimari: Konum dinleyicisi sürekli
     * açık tutulmaz, sadece namazdan 20 dakika önce kurulan sanal çit (Geofence) ile uyanır.
     */
    fun scheduleMosqueModeAlarms(
        context: Context,
        alarmManager: AlarmManager,
        todayEntity: PrayerDayEntity,
        settings: AlarmSettingsEntity
    ) {
        val congregationalPrayers = listOf(
            Pair("Sabah", todayEntity.fajr),
            Pair("Öğle", todayEntity.dhuhr),
            Pair("İkindi", todayEntity.asr),
            Pair("Akşam", todayEntity.maghrib),
            Pair("Yatsı", todayEntity.isha)
        )

        congregationalPrayers.forEachIndexed { index, (name, timeStr) ->
            val calendar = parseDateTime(todayEntity.date, timeStr) ?: return@forEachIndexed
            val prayerTimeMillis = calendar.timeInMillis

            // Exactly 20 minutes before prayer
            val prepMinutes = if (settings.mosqueModePreparationMinutes > 0) settings.mosqueModePreparationMinutes else 20
            calendar.add(Calendar.MINUTE, -prepMinutes)

            val now = System.currentTimeMillis()
            if (calendar.timeInMillis <= now + 2 * 60 * 1000L) {
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }

            val actualPrayerTimeMillis = calendar.timeInMillis + (prepMinutes * 60 * 1000L)

            val requestCode = REQUEST_CODE_MOSQUE_BASE + index
            val intent = Intent(context, MosqueModeAlarmReceiver::class.java).apply {
                action = MosqueModeAlarmReceiver.ACTION_PREPARE_MOSQUE_MODE
                putExtra(MosqueModeAlarmReceiver.EXTRA_PRAYER_NAME, name)
                putExtra(MosqueModeAlarmReceiver.EXTRA_PRAYER_TIME_MILLIS, actualPrayerTimeMillis)
            }

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        calendar.timeInMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        calendar.timeInMillis,
                        pendingIntent
                    )
                }
                Log.d("AlarmScheduler", "Mosque Mode Preparation for $name scheduled for: ${calendar.time} ($prepMinutes min before prayer)")
            } catch (e: Exception) {
                Log.e("AlarmScheduler", "Failed to schedule Mosque Mode preparation alarm for $name", e)
            }
        }
    }

    fun cancelAllMosqueModeAlarms(context: Context, alarmManager: AlarmManager) {
        for (i in 0..5) {
            val requestCode = REQUEST_CODE_MOSQUE_BASE + i
            val intent = Intent(context, MosqueModeAlarmReceiver::class.java).apply {
                action = MosqueModeAlarmReceiver.ACTION_PREPARE_MOSQUE_MODE
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
            }
        }
        MosqueModeAlarmReceiver.cancelSafetyTimeout(context)
    }
}
