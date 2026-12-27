package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.local.AppDatabase
import com.example.data.local.DayTimelineLogic
import com.example.data.local.DayTimelinePreferences
import com.example.receiver.DayTimelineReminderReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * Günün Zaman Çizelgesi hatırlatıcılarını ReliableAlarm ile planlar ve iptal eder.
 */
object DayTimelineReminderScheduler {

    const val EXTRA_TITLE = "timeline_reminder_title"
    const val EXTRA_MESSAGE = "timeline_reminder_message"
    const val EXTRA_NOTIFICATION_ID = "timeline_reminder_notif_id"
    const val EXTRA_TRIGGER_AT_MS = "timeline_reminder_trigger_at_ms"
    const val EXTRA_TARGET_DATE_ISO = "timeline_reminder_target_date_iso"
    const val EXTRA_TRACKING_KEY = "timeline_reminder_tracking_key"
    const val EXTRA_TARGET_EXIT_MS = "timeline_reminder_target_exit_ms"
    const val EXTRA_LABEL = "timeline_reminder_label"

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        DayTimelineLogic.ALL_REQUEST_CODES.forEach { code ->
            val intent = Intent(context, DayTimelineReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            runCatching { alarmManager.cancel(pi) }
            runCatching { pi.cancel() }
        }
    }

    suspend fun rescheduleAll(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        todayLocal: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        cancelAll(appContext)
        val config = DayTimelinePreferences.read(appContext)
        if (!config.teheccudEnabled && !config.kuslukEnabled && !config.prayerExitEnabled) {
            return@withContext
        }

        val db = AppDatabase.getInstance(appContext)
        val yesterdayIso = todayLocal.minusDays(1).toString()
        val todayIso = todayLocal.toString()
        val tomorrowIso = todayLocal.plusDays(1).toString()

        val yesterdayDay = db.prayerDao().getDay(yesterdayIso)
        val todayDay = db.prayerDao().getDay(todayIso)
        if (yesterdayDay == null && todayDay == null) {
            return@withContext
        }
        val tomorrowDay = db.prayerDao().getDay(tomorrowIso)
        val yesterdayTracking = db.prayerTrackingDao().getDayDirect(yesterdayIso)
        val todayTracking = db.prayerTrackingDao().getDayDirect(todayIso)

        val candidates = DayTimelineLogic.buildReminderCandidatesForDays(
            yesterday = yesterdayDay,
            yesterdayTracking = yesterdayTracking,
            today = todayDay,
            tomorrow = tomorrowDay,
            todayTracking = todayTracking,
            config = config,
            nowMillis = nowMillis,
            zoneId = zoneId
        )

        candidates.forEach { candidate ->
            val intent = Intent(appContext, DayTimelineReminderReceiver::class.java).apply {
                putExtra(EXTRA_TITLE, candidate.title)
                putExtra(EXTRA_MESSAGE, candidate.message)
                putExtra(EXTRA_NOTIFICATION_ID, candidate.requestCode)
                putExtra(EXTRA_TRIGGER_AT_MS, candidate.triggerAtMillis)
                putExtra(EXTRA_TARGET_DATE_ISO, candidate.targetDateIso)
                putExtra(EXTRA_TRACKING_KEY, candidate.trackingKey)
                putExtra(EXTRA_TARGET_EXIT_MS, candidate.targetExitMillis)
                putExtra(EXTRA_LABEL, candidate.label)
            }
            val pi = PendingIntent.getBroadcast(
                appContext,
                candidate.requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            ReliableAlarm.schedule(appContext, candidate.triggerAtMillis, pi)
        }
    }
}
