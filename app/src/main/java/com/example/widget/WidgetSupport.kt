package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.material3.ColorProviders
import com.example.data.local.AppDatabase
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.entity.PrayerDayEntity
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.SilenceController
import com.example.ui.theme.AppDarkColorScheme
import com.example.ui.theme.AppLightColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal data class WidgetPrayerSlot(
    val label: String,
    val time: String,
    val isNext: Boolean
)

internal data class WidgetPrayerUiData(
    val prayerDay: PrayerDayEntity?,
    val locationText: String,
    val dateText: String,
    val hijriDate: String,
    val nextName: String,
    val nextTime: String,
    val countdown: String,
    val slots: List<WidgetPrayerSlot>,
    val isLocationLocked: Boolean,
    val missingBackgroundLocation: Boolean,
    val lastQuranPage: Int
)

internal object WidgetStateKeys {
    val IS_LOCATION_LOCKED = booleanPreferencesKey("widget_is_location_locked")
    val MISSING_BG_LOCATION = booleanPreferencesKey("widget_missing_bg_location")
    val LAST_QURAN_PAGE = intPreferencesKey("widget_last_quran_page")
    val LOCATION_TEXT = stringPreferencesKey("widget_location_text")
    val DATE_TEXT = stringPreferencesKey("widget_date_text")
    val HIJRI_DATE = stringPreferencesKey("widget_hijri_date")
    val NEXT_NAME = stringPreferencesKey("widget_next_name")
    val NEXT_TIME = stringPreferencesKey("widget_next_time")
    val COUNTDOWN = stringPreferencesKey("widget_countdown")
    val SLOTS_PACKED = stringPreferencesKey("widget_slots_packed")
    val STATE_UPDATED_AT = longPreferencesKey("widget_state_updated_at")
}

internal fun WidgetPrayerUiData.writeToPreferences(prefs: MutablePreferences) {
    prefs[WidgetStateKeys.IS_LOCATION_LOCKED] = isLocationLocked
    prefs[WidgetStateKeys.MISSING_BG_LOCATION] = missingBackgroundLocation
    prefs[WidgetStateKeys.LAST_QURAN_PAGE] = lastQuranPage
    prefs[WidgetStateKeys.LOCATION_TEXT] = locationText
    prefs[WidgetStateKeys.DATE_TEXT] = dateText
    prefs[WidgetStateKeys.HIJRI_DATE] = hijriDate
    prefs[WidgetStateKeys.NEXT_NAME] = nextName
    prefs[WidgetStateKeys.NEXT_TIME] = nextTime
    prefs[WidgetStateKeys.COUNTDOWN] = countdown
    prefs[WidgetStateKeys.SLOTS_PACKED] = slots.joinToString(";;") {
        "${it.label}|${it.time}|${it.isNext}"
    }
    prefs[WidgetStateKeys.STATE_UPDATED_AT] = System.currentTimeMillis()
}

internal fun WidgetPrayerUiData.fromPreferences(prefs: Preferences): WidgetPrayerUiData {
    val packedSlots = prefs[WidgetStateKeys.SLOTS_PACKED]
    val decodedSlots = if (!packedSlots.isNullOrBlank()) {
        packedSlots.split(";;").mapNotNull { entry ->
            val parts = entry.split("|")
            if (parts.size == 3) {
                WidgetPrayerSlot(
                    label = parts[0],
                    time = parts[1],
                    isNext = parts[2].toBooleanStrictOrNull() ?: false
                )
            } else {
                null
            }
        }.takeIf { it.size == 6 } ?: slots
    } else {
        slots
    }

    return copy(
        locationText = prefs[WidgetStateKeys.LOCATION_TEXT] ?: locationText,
        dateText = prefs[WidgetStateKeys.DATE_TEXT] ?: dateText,
        hijriDate = prefs[WidgetStateKeys.HIJRI_DATE] ?: hijriDate,
        nextName = prefs[WidgetStateKeys.NEXT_NAME] ?: nextName,
        nextTime = prefs[WidgetStateKeys.NEXT_TIME] ?: nextTime,
        countdown = prefs[WidgetStateKeys.COUNTDOWN] ?: countdown,
        slots = decodedSlots,
        isLocationLocked = prefs[WidgetStateKeys.IS_LOCATION_LOCKED] ?: isLocationLocked,
        missingBackgroundLocation = prefs[WidgetStateKeys.MISSING_BG_LOCATION] ?: missingBackgroundLocation,
        lastQuranPage = prefs[WidgetStateKeys.LAST_QURAN_PAGE] ?: lastQuranPage
    )
}

private val AppGlanceColorProviders = ColorProviders(
    light = AppLightColorScheme,
    dark = AppDarkColorScheme
)

@Composable
internal fun ExpressiveGlanceTheme(
    context: Context,
    content: @Composable () -> Unit
) {
    val prefs = context.getSharedPreferences("appearance_prefs", Context.MODE_PRIVATE)
    val useDynamicColor = prefs.getBoolean("dynamic_color_enabled", false) &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    if (useDynamicColor) {
        GlanceTheme(content = content)
    } else {
        GlanceTheme(colors = AppGlanceColorProviders, content = content)
    }
}

internal suspend fun loadWidgetPrayerUiData(context: Context): WidgetPrayerUiData =
    withContext(Dispatchers.IO) {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val prayerDao = AppDatabase.getInstance(context).prayerDao()
        val day = runCatching { prayerDao.getDay(todayStr) ?: prayerDao.getLatestDay() }.getOrNull()
        val isLocked = runCatching { MosqueGeofenceManager.isTempLocationLocked(context) }.getOrDefault(false)
        val missingBgLocation = isLocked &&
            !SilenceController.hasActiveExitGeofence(context) &&
            !MosqueGeofenceManager.hasBackgroundLocationPermission(context)
        val lastPage = context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
            .getInt("last_read_page", 0)
            .coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, QuranCatalog.TOTAL_PAGES)

        if (day == null) {
            return@withContext WidgetPrayerUiData(
                prayerDay = null,
                locationText = "Konum Belirleniyor...",
                dateText = SimpleDateFormat("d MMMM EEEE", Locale.forLanguageTag("tr-TR")).format(Date()),
                hijriDate = "",
                nextName = "Vakitler",
                nextTime = "--:--",
                countdown = "--:-- kaldı",
                slots = listOf(
                    WidgetPrayerSlot("İmsak", "--:--", false),
                    WidgetPrayerSlot("Güneş", "--:--", false),
                    WidgetPrayerSlot("Öğle", "--:--", false),
                    WidgetPrayerSlot("İkindi", "--:--", false),
                    WidgetPrayerSlot("Akşam", "--:--", false),
                    WidgetPrayerSlot("Yatsı", "--:--", false)
                ),
                isLocationLocked = isLocked,
                missingBackgroundLocation = missingBgLocation,
                lastQuranPage = lastPage
            )
        }

        val locationText = buildString {
            if (day.city.isNotBlank()) append(day.city)
            if (day.district.isNotBlank()) {
                if (isNotEmpty()) append(", ")
                append(day.district)
            }
        }.ifBlank { "Konum Belirlendi" }

        val dateText = runCatching {
            SimpleDateFormat("d MMMM EEEE", Locale.forLanguageTag("tr-TR")).format(Date())
        }.getOrElse { day.date }

        val prayers = listOf(
            "İmsak" to day.fajr,
            "Güneş" to day.sunrise,
            "Öğle" to day.dhuhr,
            "İkindi" to day.asr,
            "Akşam" to day.maghrib,
            "Yatsı" to day.isha
        )

        val now = Calendar.getInstance()
        val currentMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        var nextName = "İmsak"
        var nextTime = day.fajr
        var diffMinutes = (1440 - currentMinutes) + toMinutesSafe(day.fajr)

        for ((name, timeStr) in prayers) {
            val mins = toMinutesSafe(timeStr)
            if (mins > currentMinutes) {
                nextName = name
                nextTime = timeStr
                diffMinutes = mins - currentMinutes
                break
            }
        }

        val countdown = String.format(
            Locale.getDefault(),
            "%02d:%02d kaldı",
            diffMinutes / 60,
            diffMinutes % 60
        )

        val slots = prayers.map { (label, time) ->
            WidgetPrayerSlot(
                label = label,
                time = time,
                isNext = label.equals(nextName, ignoreCase = true)
            )
        }

        WidgetPrayerUiData(
            prayerDay = day,
            locationText = locationText,
            dateText = dateText,
            hijriDate = day.hijriDate,
            nextName = nextName,
            nextTime = nextTime,
            countdown = countdown,
            slots = slots,
            isLocationLocked = isLocked,
            missingBackgroundLocation = missingBgLocation,
            lastQuranPage = lastPage
        )
    }

private fun toMinutesSafe(timeStr: String): Int {
    return try {
        val parts = timeStr.trim().split(":")
        (parts[0].toInt() * 60) + parts[1].toInt()
    } catch (_: Exception) {
        0
    }
}

internal fun scheduleActiveWidgetTickAlarms(
    context: Context,
    day: PrayerDayEntity?,
    triggeredAction: String? = null
) {
    val appContext = context.applicationContext
    val appWidgetManager = runCatching { AppWidgetManager.getInstance(appContext) }.getOrNull()
    val targets = listOf(
        Triple(ComboPrayerWidgetProvider::class.java, 2101, ComboPrayerWidgetProvider.ACTION_WIDGET_TICK),
        Triple(PrayerTimesWidgetProvider::class.java, 2201, PrayerTimesWidgetProvider.ACTION_WIDGET_TICK),
        Triple(PrayerWidgetProvider::class.java, 2001, PrayerWidgetProvider.ACTION_WIDGET_TICK)
    )

    targets.forEach { (providerClass, requestCode, action) ->
        val hasPlacedWidgets = runCatching {
            appWidgetManager?.getAppWidgetIds(ComponentName(appContext, providerClass))?.isNotEmpty() == true
        }.getOrDefault(false)
        if (hasPlacedWidgets || triggeredAction == action) {
            scheduleQuarterHourOrPrayerAlarm(
                context = appContext,
                receiverClass = providerClass,
                requestCode = requestCode,
                action = action,
                day = day
            )
        }
    }
}

internal fun scheduleQuarterHourOrPrayerAlarm(
    context: Context,
    receiverClass: Class<*>,
    requestCode: Int,
    action: String,
    day: PrayerDayEntity?
) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val intent = Intent(context, WidgetTickReceiver::class.java).apply {
        this.action = action
    }
    val pendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val now = System.currentTimeMillis()
    val quarterCal = Calendar.getInstance().apply {
        val currentMinute = get(Calendar.MINUTE)
        val remainder = currentMinute % 15
        val addMinutes = if (remainder == 0) 15 else (15 - remainder)
        add(Calendar.MINUTE, addMinutes)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val nextQuarterHourMillis = quarterCal.timeInMillis

    var nextPrayerTimestamp: Long? = null
    if (day != null) {
        val prayers = listOf(day.fajr, day.sunrise, day.dhuhr, day.asr, day.maghrib, day.isha)
        for (timeStr in prayers) {
            val parts = timeStr.trim().split(":")
            if (parts.size >= 2) {
                val pCal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, parts[0].toIntOrNull() ?: 0)
                    set(Calendar.MINUTE, parts[1].toIntOrNull() ?: 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (pCal.timeInMillis > now) {
                    nextPrayerTimestamp = pCal.timeInMillis
                    break
                }
            }
        }
        if (nextPrayerTimestamp == null) {
            val parts = day.fajr.trim().split(":")
            if (parts.size >= 2) {
                val pCal = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, parts[0].toIntOrNull() ?: 0)
                    set(Calendar.MINUTE, parts[1].toIntOrNull() ?: 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                nextPrayerTimestamp = pCal.timeInMillis
            }
        }
    }

    val triggerAtMillis = if (
        nextPrayerTimestamp != null &&
        nextPrayerTimestamp > now &&
        nextPrayerTimestamp < nextQuarterHourMillis
    ) {
        nextPrayerTimestamp
    } else {
        nextQuarterHourMillis
    }

    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.setExact(AlarmManager.RTC, triggerAtMillis, pendingIntent)
        }
    } catch (_: SecurityException) {
        alarmManager.set(AlarmManager.RTC, triggerAtMillis, pendingIntent)
    } catch (e: Exception) {
        Log.w("WidgetSupport", "Unable to schedule widget alarm", e)
    }
}

internal fun cancelWidgetTickAlarm(
    context: Context,
    receiverClass: Class<*>,
    requestCode: Int,
    action: String
) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val intent = Intent(context, WidgetTickReceiver::class.java).apply {
        this.action = action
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

class PrayerRefreshActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        WidgetUpdateHelper.updateAllSuspend(context)
    }
}
