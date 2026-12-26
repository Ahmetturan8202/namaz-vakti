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
    const val EXTRA_REQUEST_CODE = "extra_request_code"

    const val REQUEST_CODE_BASE = 1000
    const val REQUEST_CODE_EARLY_BASE = 2000
    const val REQUEST_CODE_AGGRESSIVE = 9999

    data class PrayerScheduleConfig(
        val name: String,
        val exactEnabled: Boolean,
        val days: String,
        val earlyEnabled: Boolean,
        val offsetMinutes: Int,
        val timeSelector: (PrayerDayEntity) -> String
    )

    fun scheduleAllAlarms(
        context: Context,
        todayEntity: PrayerDayEntity,
        settings: AlarmSettingsEntity,
        daysMap: Map<String, PrayerDayEntity> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // Check if exact alarm permission is granted on Android 12+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!alarmManager.canScheduleExactAlarms()) {
                Log.w("AlarmScheduler", "Exact alarm permission not granted")
            }
        }

        // 1. Schedule Aggressive Fajr Alarm
        if (settings.aggressiveFajrAlarmEnabled) {
            scheduleAggressiveFajrAlarm(context, alarmManager, todayEntity, settings, daysMap, nowMillis)
        } else {
            cancelAlarm(context, alarmManager, REQUEST_CODE_AGGRESSIVE)
        }

        // 2. Schedule standard prayers with per-prayer exact notification and early reminder
        val prayers = buildPrayerConfigs(settings)

        prayers.forEachIndexed { index, config ->
            val exactCode = REQUEST_CODE_BASE + index
            val earlyCode = REQUEST_CODE_EARLY_BASE + index

            // A) Vakit Girdiğinde Bildirim (Exact time, offset=0)
            if (config.exactEnabled) {
                schedulePrayerAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    anchorEntity = todayEntity,
                    daysMap = daysMap,
                    name = config.name,
                    offsetMinutes = 0,
                    requestCode = exactCode,
                    settings = settings,
                    minTimeMillis = nowMillis,
                    timeSelector = config.timeSelector
                )
            } else {
                cancelAlarm(context, alarmManager, exactCode)
            }

            // B) Vakit Öncesinde Bildirim (Early reminder, offset > 0)
            if (config.earlyEnabled && config.offsetMinutes > 0) {
                schedulePrayerAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    anchorEntity = todayEntity,
                    daysMap = daysMap,
                    name = config.name,
                    offsetMinutes = config.offsetMinutes,
                    requestCode = earlyCode,
                    settings = settings,
                    minTimeMillis = nowMillis,
                    timeSelector = config.timeSelector
                )
            } else {
                cancelAlarm(context, alarmManager, earlyCode)
            }
        }

        // 3. Schedule Smart Mosque Mode Preparation Alarms (20 minutes before each prayer)
        if (settings.mosqueModeEnabled) {
            scheduleMosqueModeAlarms(context, alarmManager, todayEntity, settings, daysMap, nowMillis = nowMillis)
        } else {
            cancelAllMosqueModeAlarms(context, alarmManager)
        }
    }

    /**
     * Reschedules ONLY the triggered alarm identified by [requestCode] so other imminent alarms
     * (e.g., exact prayer alarm 1-2 minutes after an early reminder) are never shifted or cancelled.
     */
    fun rescheduleTriggeredAlarm(
        context: Context,
        requestCode: Int,
        todayEntity: PrayerDayEntity,
        settings: AlarmSettingsEntity,
        daysMap: Map<String, PrayerDayEntity> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val minNextTriggerMillis = nowMillis + 5_000L

        if (requestCode == REQUEST_CODE_AGGRESSIVE) {
            if (settings.aggressiveFajrAlarmEnabled) {
                scheduleAggressiveFajrAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    todayEntity = todayEntity,
                    settings = settings,
                    daysMap = daysMap,
                    minTimeMillis = minNextTriggerMillis
                )
            } else {
                cancelAlarm(context, alarmManager, REQUEST_CODE_AGGRESSIVE)
            }
            return
        }

        val prayers = buildPrayerConfigs(settings)
        when (requestCode) {
            in REQUEST_CODE_BASE until (REQUEST_CODE_BASE + prayers.size) -> {
                val index = requestCode - REQUEST_CODE_BASE
                val config = prayers[index]
                if (config.exactEnabled) {
                    schedulePrayerAlarm(
                        context = context,
                        alarmManager = alarmManager,
                        anchorEntity = todayEntity,
                        daysMap = daysMap,
                        name = config.name,
                        offsetMinutes = 0,
                        requestCode = requestCode,
                        settings = settings,
                        minTimeMillis = minNextTriggerMillis,
                        timeSelector = config.timeSelector
                    )
                } else {
                    cancelAlarm(context, alarmManager, requestCode)
                }
            }

            in REQUEST_CODE_EARLY_BASE until (REQUEST_CODE_EARLY_BASE + prayers.size) -> {
                val index = requestCode - REQUEST_CODE_EARLY_BASE
                val config = prayers[index]
                if (config.earlyEnabled && config.offsetMinutes > 0) {
                    schedulePrayerAlarm(
                        context = context,
                        alarmManager = alarmManager,
                        anchorEntity = todayEntity,
                        daysMap = daysMap,
                        name = config.name,
                        offsetMinutes = config.offsetMinutes,
                        requestCode = requestCode,
                        settings = settings,
                        minTimeMillis = minNextTriggerMillis,
                        timeSelector = config.timeSelector
                    )
                } else {
                    cancelAlarm(context, alarmManager, requestCode)
                }
            }
        }
    }

    fun resolveRequestCode(prayerName: String, offsetMinutes: Int, isAggressive: Boolean): Int {
        if (isAggressive) return REQUEST_CODE_AGGRESSIVE
        val index = when (prayerName.trim()) {
            "İmsak", "Fajr", "Sabah" -> 0
            "Güneş", "Sunrise" -> 1
            "Öğle", "Dhuhr" -> 2
            "İkindi", "Asr" -> 3
            "Akşam", "Maghrib" -> 4
            "Yatsı", "Isha" -> 5
            else -> return -1
        }
        return if (offsetMinutes > 0) REQUEST_CODE_EARLY_BASE + index else REQUEST_CODE_BASE + index
    }

    private fun buildPrayerConfigs(settings: AlarmSettingsEntity): List<PrayerScheduleConfig> = listOf(
        PrayerScheduleConfig("İmsak", settings.fajrEnabled, settings.fajrDays, settings.fajrEarlyEnabled, settings.fajrOffsetMinutes) { it.fajr },
        PrayerScheduleConfig("Güneş", settings.sunriseEnabled, settings.sunriseDays, settings.sunriseEarlyEnabled, settings.sunriseOffsetMinutes) { it.sunrise },
        PrayerScheduleConfig("Öğle", settings.dhuhrEnabled, settings.dhuhrDays, settings.dhuhrEarlyEnabled, settings.dhuhrOffsetMinutes) { it.dhuhr },
        PrayerScheduleConfig("İkindi", settings.asrEnabled, settings.asrDays, settings.asrEarlyEnabled, settings.asrOffsetMinutes) { it.asr },
        PrayerScheduleConfig("Akşam", settings.maghribEnabled, settings.maghribDays, settings.maghribEarlyEnabled, settings.maghribOffsetMinutes) { it.maghrib },
        PrayerScheduleConfig("Yatsı", settings.ishaEnabled, settings.ishaDays, settings.ishaEarlyEnabled, settings.ishaOffsetMinutes) { it.isha }
    )

    private fun scheduleAggressiveFajrAlarm(
        context: Context,
        alarmManager: AlarmManager,
        todayEntity: PrayerDayEntity,
        settings: AlarmSettingsEntity,
        daysMap: Map<String, PrayerDayEntity> = emptyMap(),
        minTimeMillis: Long = System.currentTimeMillis()
    ) {
        val minutesBefore = if (settings.aggressiveFajrMinutesBeforeSunrise > 0) {
            settings.aggressiveFajrMinutesBeforeSunrise
        } else {
            60
        }

        val resolved = resolveNextPrayerTrigger(
            anchorEntity = todayEntity,
            daysMap = daysMap,
            enabledDays = settings.fajrDays,
            offsetMinutes = minutesBefore,
            minTimeMillis = minTimeMillis,
            timeSelector = { it.sunrise }
        )
        if (resolved == null) {
            cancelAlarm(context, alarmManager, REQUEST_CODE_AGGRESSIVE)
            return
        }

        val (calendar, targetSunriseTime) = resolved

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_NAME, "Sabah Namazı Vakti Çıkıyor")
            putExtra(EXTRA_PRAYER_TIME, targetSunriseTime)
            putExtra(EXTRA_OFFSET_MINUTES, minutesBefore)
            putExtra(EXTRA_IS_AGGRESSIVE, true)
            putExtra(EXTRA_REQUEST_CODE, REQUEST_CODE_AGGRESSIVE)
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
            Log.d("AlarmScheduler", "Aggressive Fajr Alarm scheduled for: ${calendar.time} ($minutesBefore mins before sunrise $targetSunriseTime)")
        } catch (se: SecurityException) {
            Log.w("AlarmScheduler", "Exact alarm permission missing for aggressive alarm; using inexact fallback", se)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
            }
        } catch (e: Exception) {
            Log.e("AlarmScheduler", "Failed to schedule aggressive alarm", e)
        }
    }

    private fun schedulePrayerAlarm(
        context: Context,
        alarmManager: AlarmManager,
        anchorEntity: PrayerDayEntity,
        daysMap: Map<String, PrayerDayEntity>,
        name: String,
        offsetMinutes: Int,
        requestCode: Int,
        settings: AlarmSettingsEntity,
        minTimeMillis: Long = System.currentTimeMillis(),
        timeSelector: (PrayerDayEntity) -> String
    ) {
        val prayerDays = when (name) {
            "İmsak" -> settings.fajrDays
            "Güneş" -> settings.sunriseDays
            "Öğle" -> settings.dhuhrDays
            "İkindi" -> settings.asrDays
            "Akşam" -> settings.maghribDays
            "Yatsı" -> settings.ishaDays
            else -> settings.fajrDays
        }

        val resolved = resolveNextPrayerTrigger(
            anchorEntity = anchorEntity,
            daysMap = daysMap,
            enabledDays = prayerDays,
            offsetMinutes = offsetMinutes,
            minTimeMillis = minTimeMillis,
            timeSelector = timeSelector
        )
        if (resolved == null) {
            cancelAlarm(context, alarmManager, requestCode)
            return
        }

        val (calendar, targetTimeStr) = resolved

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_NAME, name)
            putExtra(EXTRA_PRAYER_TIME, targetTimeStr)
            putExtra(EXTRA_OFFSET_MINUTES, offsetMinutes)
            putExtra(EXTRA_IS_AGGRESSIVE, false)
            putExtra(EXTRA_REQUEST_CODE, requestCode)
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
            Log.d("AlarmScheduler", "Prayer alarm for $name scheduled for: ${calendar.time} (time=$targetTimeStr)")
        } catch (se: SecurityException) {
            Log.w("AlarmScheduler", "Exact alarm permission missing for $name; using inexact fallback", se)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
            }
        } catch (e: Exception) {
            Log.e("AlarmScheduler", "Failed to set prayer alarm for $name", e)
        }
    }

    internal fun resolveNextPrayerTrigger(
        anchorEntity: PrayerDayEntity,
        daysMap: Map<String, PrayerDayEntity>,
        enabledDays: String,
        offsetMinutes: Int,
        minTimeMillis: Long,
        timeSelector: (PrayerDayEntity) -> String
    ): Pair<Calendar, String>? {
        val baseCal = parseDateOnly(anchorEntity.date) ?: Calendar.getInstance()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        for (dayOffset in 0..14) {
            val candidateDate = (baseCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            if (!isDayEnabled(candidateDate.get(Calendar.DAY_OF_WEEK), enabledDays)) {
                continue
            }
            val dateKey = sdf.format(candidateDate.time)
            val dayEntity = daysMap[dateKey] ?: anchorEntity
            val timeStr = timeSelector(dayEntity)
            val triggerCal = parseDateTime(dateKey, timeStr) ?: continue
            if (offsetMinutes > 0) {
                triggerCal.add(Calendar.MINUTE, -offsetMinutes)
            }
            if (triggerCal.timeInMillis > minTimeMillis) {
                return triggerCal to timeStr
            }
        }
        return null
    }

    private fun parseDateOnly(dateStr: String): Calendar? {
        return try {
            val cleanDate = dateStr.trim()
            if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(cleanDate)) return null
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
            }
            val date = sdf.parse(cleanDate) ?: return null
            Calendar.getInstance().apply {
                time = date
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (_: Exception) {
            null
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
            val cleanDate = dateStr.trim()
            val cleanTime = timeStr.trim().substringBefore(" ")
            if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(cleanDate)) return null
            if (!Regex("""^\d{1,2}:\d{2}$""").matches(cleanTime)) return null
            val normalizedTime = if (cleanTime.indexOf(':') == 1) "0$cleanTime" else cleanTime
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
                isLenient = false
            }
            val date = sdf.parse("$cleanDate $normalizedTime") ?: return null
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
    const val REQUEST_CODE_MOSQUE_FALLBACK_BASE = 6100

    /**
     * Pure helper resolving the next trigger time (today first, then tomorrow/following days)
     * for a fallback location check at [offsetMinutes] relative to a prayer time.
     * Completely independent of the 20-minute preparation alarm.
     */
    fun resolveNextFallbackTriggerMillis(
        anchorEntity: PrayerDayEntity,
        daysMap: Map<String, PrayerDayEntity> = emptyMap(),
        timeSelector: (PrayerDayEntity) -> String,
        offsetMinutes: Int,
        nowMillis: Long
    ): Long? {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }
        val baseCal = parseDateOnly(anchorEntity.date) ?: Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (dayOffset in 0..7) {
            val candidateDate = (baseCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val dateKey = sdf.format(candidateDate.time)
            val dayEntity = daysMap[dateKey] ?: anchorEntity
            val prayerCal = parseDateTime(dateKey, timeSelector(dayEntity)) ?: continue
            val triggerMillis = prayerCal.timeInMillis + (offsetMinutes * 60 * 1000L)
            if (triggerMillis > nowMillis) {
                return triggerMillis
            }
        }
        return null
    }

    /**
     * Schedules Time-Bound preparation alarms 20 minutes before each congregational prayer time,
     * as well as independent fallback location verification alarms (-5m, +5m, +15m) when active mosques exist.
     */
    fun scheduleMosqueModeAlarms(
        context: Context,
        alarmManager: AlarmManager,
        todayEntity: PrayerDayEntity,
        settings: AlarmSettingsEntity,
        daysMap: Map<String, PrayerDayEntity> = emptyMap(),
        justTriggeredPrayerName: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
        hasActiveMosquesOverride: Boolean? = null
    ) {
        val congregationalPrayers: List<Pair<String, (PrayerDayEntity) -> String>> = listOf(
            "Sabah" to { it.fajr },
            "Öğle" to { it.dhuhr },
            "İkindi" to { it.asr },
            "Akşam" to { it.maghrib },
            "Yatsı" to { it.isha }
        )

        val prepMinutes = if (settings.mosqueModePreparationMinutes > 0) settings.mosqueModePreparationMinutes else 20
        val hasActiveMosques = hasActiveMosquesOverride ?: (
            com.example.geofence.MosqueGeofenceManager.getPrefs(context)
                .getStringSet(com.example.geofence.MosqueGeofenceManager.KEY_REGISTERED_GEOFENCE_IDS, emptySet())?.isNotEmpty() == true
        )
        val fallbackOffsets = listOf(-5, 5, 15) // Minutes relative to actual prayer time

        congregationalPrayers.forEachIndexed { index, (name, timeSelector) ->
            // 1) Preparation alarm (20 min before prayer)
            val minTime = if (name == justTriggeredPrayerName) nowMillis + 5_000L else nowMillis
            val resolved = resolveNextPrayerTrigger(
                anchorEntity = todayEntity,
                daysMap = daysMap,
                enabledDays = "1,2,3,4,5,6,7",
                offsetMinutes = prepMinutes,
                minTimeMillis = minTime,
                timeSelector = timeSelector
            )

            if (resolved != null) {
                val (calendar, _) = resolved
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
                } catch (se: SecurityException) {
                    Log.w("AlarmScheduler", "Exact alarm permission missing for Mosque Mode $name; using inexact fallback", se)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            calendar.timeInMillis,
                            pendingIntent
                        )
                    } else {
                        alarmManager.set(
                            AlarmManager.RTC_WAKEUP,
                            calendar.timeInMillis,
                            pendingIntent
                        )
                    }
                } catch (e: Exception) {
                    Log.e("AlarmScheduler", "Failed to schedule Mosque Mode preparation alarm for $name", e)
                }
            }

            // 2) Independent fallback location checks (-5m, +5m, +15m around prayer time)
            if (hasActiveMosques) {
                fallbackOffsets.forEachIndexed { offsetIndex, offsetMinutes ->
                    val triggerTime = resolveNextFallbackTriggerMillis(
                        anchorEntity = todayEntity,
                        daysMap = daysMap,
                        timeSelector = timeSelector,
                        offsetMinutes = offsetMinutes,
                        nowMillis = nowMillis
                    ) ?: return@forEachIndexed

                    val fbRequestCode = REQUEST_CODE_MOSQUE_FALLBACK_BASE + (index * 3) + offsetIndex
                    val fbIntent = Intent(context, com.example.geofence.GeofenceBroadcastReceiver::class.java).apply {
                        action = com.example.geofence.GeofenceBroadcastReceiver.ACTION_FALLBACK_LOCATION_CHECK
                    }
                    val fbPending = PendingIntent.getBroadcast(
                        context,
                        fbRequestCode,
                        fbIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, fbPending)
                        } else {
                            alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, fbPending)
                        }
                    } catch (se: SecurityException) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, fbPending)
                        } else {
                            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, fbPending)
                        }
                    } catch (e: Exception) {
                        Log.w("AlarmScheduler", "Failed to schedule fallback location check for $name ($offsetMinutes min)", e)
                    }
                }
            }
        }
    }

    fun cancelAllMosqueModeAlarms(context: Context, alarmManager: AlarmManager) {
        // Cancel preparation alarms (6000..6005)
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
        // Cancel fallback location checks (6100..6115)
        for (i in 0..15) {
            val fbRequestCode = REQUEST_CODE_MOSQUE_FALLBACK_BASE + i
            val fbIntent = Intent(context, com.example.geofence.GeofenceBroadcastReceiver::class.java).apply {
                action = com.example.geofence.GeofenceBroadcastReceiver.ACTION_FALLBACK_LOCATION_CHECK
            }
            val fbPending = PendingIntent.getBroadcast(
                context,
                fbRequestCode,
                fbIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (fbPending != null) {
                alarmManager.cancel(fbPending)
            }
        }
        MosqueModeAlarmReceiver.cancelSafetyTimeout(context)
    }
}
