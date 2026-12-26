package com.example.geofence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.widget.WidgetUpdateHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Vakit Gelince Sessize Al özelliği için BroadcastReceiver.
 * 1. ACTION_START_TIME_SILENCE: Vakit girdiğinde günü ve vakit ayarını doğrulayıp sessize alır,
 *    belirlenen dakika sonuna bitiş alarmı kurar ve sonraki günün alarmını yeniden planlar.
 * 2. ACTION_END_TIME_SILENCE / ACTION_MANUAL_END_TIME_SILENCE:
 *    Süre dolduğunda veya kullanıcı bildirimden kapattığında sesi güvenle geri açar.
 */
class PrayerTimeSilenceReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "PrayerTimeSilenceRcv"

        const val ACTION_START_TIME_SILENCE = "com.example.geofence.ACTION_START_TIME_SILENCE"
        const val ACTION_END_TIME_SILENCE = "com.example.geofence.ACTION_END_TIME_SILENCE"
        const val ACTION_MANUAL_END_TIME_SILENCE = "com.example.geofence.ACTION_MANUAL_END_TIME_SILENCE"

        const val EXTRA_PRAYER_KEY = "extra_silence_prayer_key"
        const val EXTRA_PRAYER_NAME = "extra_silence_prayer_name"
        const val EXTRA_DURATION_MINUTES = "extra_silence_duration_minutes"
        const val EXTRA_PRAYER_TIME_STR = "extra_silence_prayer_time_str"
        const val EXTRA_PLANNED_TRIGGER_MILLIS = "extra_planned_trigger_millis"

        const val MAX_LATENESS_MILLIS = 10 * 60_000L

        internal fun isAlarmTooLate(
            plannedMillis: Long,
            nowMillis: Long,
            maxLatenessMillis: Long = MAX_LATENESS_MILLIS
        ): Boolean {
            return plannedMillis > 0L && (nowMillis - plannedMillis) > maxLatenessMillis
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.d(TAG, "Received action: $action")

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_START_TIME_SILENCE -> {
                        val plannedMillis = intent.getLongExtra(EXTRA_PLANNED_TRIGGER_MILLIS, 0L)
                        if (isAlarmTooLate(plannedMillis, System.currentTimeMillis())) {
                            Log.w(TAG, "ACTION_START_TIME_SILENCE arrived >10 min late; skipping silence and rescheduling")
                        } else {
                            val prayerKey = intent.getStringExtra(EXTRA_PRAYER_KEY)
                            val prayer = SilencePrayer.fromKey(prayerKey)
                            if (prayer != null && PrayerTimeSilenceManager.isMasterEnabled(context)) {
                                val isPrayerEnabled = PrayerTimeSilenceManager.isPrayerEnabled(context, prayer)
                                val daysCsv = PrayerTimeSilenceManager.getPrayerDays(context, prayer)
                                val todayDow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
                                val isTodayEnabled = PrayerTimeSilenceManager.isDayEnabled(todayDow, daysCsv)

                                if (isPrayerEnabled && isTodayEnabled) {
                                    val duration = PrayerTimeSilenceManager.getPrayerDurationMinutes(context, prayer)
                                    PrayerTimeSilenceManager.activateSilenceSession(
                                        context = context,
                                        prayerName = prayer.displayName,
                                        durationMinutes = duration,
                                        vibrateOnly = PrayerTimeSilenceManager.isVibrateOnly(context)
                                    )
                                    WidgetUpdateHelper.updateAll(context)
                                } else {
                                    Log.d(TAG, "Skipping ${prayer.displayName}: enabled=$isPrayerEnabled, todayEnabled=$isTodayEnabled")
                                }
                            }
                        }
                        // Bir sonraki gün/vakit için alarmları yenile
                        PrayerTimeSilenceManager.scheduleAllAlarms(context)
                    }

                    ACTION_END_TIME_SILENCE -> {
                        val prayerName = intent.getStringExtra(EXTRA_PRAYER_NAME) ?: "Namaz Vakti"
                        PrayerTimeSilenceManager.endSilenceSession(
                            context = context,
                            reason = "$prayerName sessizlik süresi doldu"
                        )
                        WidgetUpdateHelper.updateAll(context)
                    }

                    ACTION_MANUAL_END_TIME_SILENCE -> {
                        PrayerTimeSilenceManager.endSilenceSession(
                            context = context,
                            reason = "Kullanıcı sesi bildirimden açtı"
                        )
                        WidgetUpdateHelper.updateAll(context)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling $action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
