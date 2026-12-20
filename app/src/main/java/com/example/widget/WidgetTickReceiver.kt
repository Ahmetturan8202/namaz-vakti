package com.example.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Dedicated BroadcastReceiver for quarter-hour and prayer boundary widget tick alarms.
 * Keeps GlanceAppWidgetReceiver subclasses free of onReceive overrides and double goAsync() calls.
 */
class WidgetTickReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetUpdateHelper.updateAllSuspend(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error handling widget tick update", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "WidgetTickReceiver"
    }
}
