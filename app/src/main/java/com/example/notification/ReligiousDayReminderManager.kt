package com.example.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.ReligiousDaysCatalog
import com.example.data.model.ReligiousDay
import com.example.receiver.ReligiousDayReminderReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * İsteğe bağlı Dini Gün hatırlatma bildirimleri yöneticisi.
 * Room şemasına dokunmamak için tercihi SharedPreferences üzerinde tutar.
 * Etkin olduğunda yaklaşan dini günler için:
 *  1) 1 gün önce saat 09:00'da
 *  2) O günün akşam (Room'daki maghrib, yoksa 18:30) vaktinde
 * hatırlatma bildirimi planlar.
 */
object ReligiousDayReminderManager {

    private const val TAG = "ReligiousDayReminder"
    private const val PREFS_NAME = "religious_day_reminder_prefs"
    private const val KEY_ENABLED = "reminders_enabled"

    const val CHANNEL_ID_RELIGIOUS_DAYS = "channel_religious_days"
    const val EXTRA_TITLE = "extra_religious_title"
    const val EXTRA_BODY = "extra_religious_body"
    const val EXTRA_NOTIFICATION_ID = "extra_religious_notif_id"

    private const val BASE_REQUEST_CODE = 71000
    private const val MAX_SCHEDULED_DAYS = 8
    private val DAY_BEFORE_TIME: LocalTime = LocalTime.of(9, 0)

    fun isEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()

        if (enabled) {
            ensureChannelCreated(appContext)
            CoroutineScope(Dispatchers.IO).launch {
                rescheduleReminders(appContext)
            }
        } else {
            cancelAllReminders(appContext)
        }
    }

    fun ensureChannelCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID_RELIGIOUS_DAYS,
            "Dini Gün Hatırlatıcıları",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Kandil, bayram ve mübarek günler için 1 gün önce ve aynı akşam hatırlatmaları"
        }
        manager.createNotificationChannel(channel)
    }

    suspend fun rescheduleReminders(context: Context) {
        val appContext = context.applicationContext
        cancelAllReminders(appContext)
        if (!isEnabled(appContext)) return

        ensureChannelCreated(appContext)

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val zoneId = ZoneId.systemDefault()

        val maghribByDate: Map<String, String> = try {
            AppDatabase.getInstance(appContext)
                .prayerDao()
                .getAllDays()
                .associate { it.date to it.maghrib }
        } catch (e: Exception) {
            Log.w(TAG, "Could not load maghrib times for religious day reminders", e)
            emptyMap()
        }

        val upcoming = ReligiousDaysCatalog.getUpcomingDays(today, limit = MAX_SCHEDULED_DAYS)
        upcoming.forEachIndexed { index, day ->
            val dayBeforeCode = BASE_REQUEST_CODE + (index * 2)
            val eveningCode = BASE_REQUEST_CODE + (index * 2) + 1

            // 1) 1 gün önce sabah 09:00
            val dayBeforeDateTime = LocalDateTime.of(day.localDate.minusDays(1), DAY_BEFORE_TIME)
            if (dayBeforeDateTime.isAfter(now)) {
                val eveningNote = day.getEveningStartLabel()?.let { " ($it)" } ?: ""
                val title = "Yarın: ${day.name}"
                val body = buildString {
                    append("${day.getFormattedDate()} ${day.dayOfWeek} · ${day.hijriDate}")
                    append(eveningNote)
                    if (day.isEstimated) append(" · Tahmini")
                }
                scheduleSingle(
                    context = appContext,
                    alarmManager = alarmManager,
                    requestCode = dayBeforeCode,
                    triggerAtMillis = dayBeforeDateTime.atZone(zoneId).toInstant().toEpochMilli(),
                    title = title,
                    body = body
                )
            }

            // 2) O günün akşamı (Room'daki maghrib, yoksa 18:30)
            val maghrib = ReligiousDay.parseTimeOrDefault(maghribByDate[day.dateIso])
            val eveningDateTime = LocalDateTime.of(day.localDate, maghrib)
            if (eveningDateTime.isAfter(now)) {
                val title = if (day.isEveningStart) {
                    "Bu akşam ${day.name} başlıyor"
                } else {
                    "Bugün: ${day.name}"
                }
                val body = buildString {
                    append("${day.hijriDate}")
                    day.getEveningStartLabel()?.let { append(" · $it") }
                    append(". ${day.recommendedWorship}")
                }
                scheduleSingle(
                    context = appContext,
                    alarmManager = alarmManager,
                    requestCode = eveningCode,
                    triggerAtMillis = eveningDateTime.atZone(zoneId).toInstant().toEpochMilli(),
                    title = title,
                    body = body
                )
            }
        }
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        title: String,
        body: String
    ) {
        val intent = Intent(context, ReligiousDayReminderReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIFICATION_ID, requestCode)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to schedule religious day reminder ($requestCode)", e)
        }
    }

    fun cancelAllReminders(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (index in 0 until MAX_SCHEDULED_DAYS) {
            for (slot in 0..1) {
                val requestCode = BASE_REQUEST_CODE + (index * 2) + slot
                val intent = Intent(context, ReligiousDayReminderReceiver::class.java)
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pendingIntent != null) {
                    alarmManager.cancel(pendingIntent)
                    pendingIntent.cancel()
                }
            }
        }
    }

    /** Testler veya durum kontrolü için planlanacak bir sonraki tarihi döner. */
    fun getNextReminderDate(today: LocalDate = LocalDate.now()): ReligiousDay? {
        return ReligiousDaysCatalog.getNextReligiousDay(today)
    }
}
