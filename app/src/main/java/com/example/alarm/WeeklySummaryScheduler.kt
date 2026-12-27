package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.local.WeeklySummaryLogic
import com.example.data.local.WeeklySummaryPreferences
import com.example.receiver.WeeklySummaryReceiver
import java.time.ZoneId

/**
 * İsteğe bağlı Pazar akşamı (20:00) haftalık özet bildirimini ReliableAlarm üzerinden planlar.
 * Varsayılan olarak kapalıdır.
 */
object WeeklySummaryScheduler {

    const val REQUEST_CODE_WEEKLY_SUMMARY = 9410

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context.applicationContext,
            REQUEST_CODE_WEEKLY_SUMMARY,
            Intent(context.applicationContext, WeeklySummaryReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { alarmManager.cancel(pi) }
        runCatching { pi.cancel() }
    }

    fun syncSchedule(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val appContext = context.applicationContext
        cancel(appContext)
        if (!WeeklySummaryPreferences.isNotificationEnabled(appContext)) {
            return null
        }
        val triggerAtMillis = WeeklySummaryLogic.computeNextSundayEveningTriggerMillis(nowMillis, zoneId)
        val intent = Intent(appContext, WeeklySummaryReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_WEEKLY_SUMMARY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        ReliableAlarm.schedule(appContext, triggerAtMillis, pi)
        return triggerAtMillis
    }
}
