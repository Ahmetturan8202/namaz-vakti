package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget 2: Sadece Namaz Vakitleri Widget'ı (4x2 boyutunda) - Jetpack Glance + Material You destekli.
 */
class PrayerTimesWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = PrayerTimesGlanceWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_REFRESH,
            ACTION_WIDGET_TICK,
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        glanceAppWidget.updateAll(context)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error updating PrayerTimesWidgetProvider", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelWidgetTickAlarm(
            context = context,
            receiverClass = PrayerTimesWidgetProvider::class.java,
            requestCode = 2201,
            action = ACTION_WIDGET_TICK
        )
    }

    companion object {
        private const val TAG = "PrayerTimesWidget"
        const val ACTION_WIDGET_REFRESH = "com.example.widget.TIMES_REFRESH"
        const val ACTION_WIDGET_TICK = "com.example.widget.TIMES_TICK"
    }
}
