package com.example.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated BroadcastReceiver for quarter-hour and prayer boundary widget tick alarms.
 * Keeps GlanceAppWidgetReceiver subclasses free of onReceive overrides and double goAsync() calls,
 * and reschedules the next tick alarm independently of Glance's ~45s session window.
 */
class WidgetTickReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val incomingAction = intent.action
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetUpdateHelper.updateAllSuspend(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error handling widget tick update", e)
            } finally {
                try {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val prayerDao = AppDatabase.getInstance(context).prayerDao()
                    val day = runCatching { prayerDao.getDay(todayStr) ?: prayerDao.getLatestDay() }.getOrNull()
                    scheduleActiveWidgetTickAlarms(
                        context = context,
                        day = day,
                        triggeredAction = incomingAction
                    )
                } catch (e2: Exception) {
                    Log.e(TAG, "Error rescheduling widget tick alarm", e2)
                } finally {
                    pendingResult?.finish()
                }
            }
        }
    }

    companion object {
        private const val TAG = "WidgetTickReceiver"
    }
}
