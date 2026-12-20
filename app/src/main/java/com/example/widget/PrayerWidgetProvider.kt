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

class PrayerWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = PrayerLegacyGlanceWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_REFRESH,
            ACTION_WIDGET_TICK,
            ACTION_PRAYER_TIMES_UPDATED,
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        glanceAppWidget.updateAll(context)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error updating PrayerWidgetProvider", e)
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
            receiverClass = PrayerWidgetProvider::class.java,
            requestCode = 2001,
            action = ACTION_WIDGET_TICK
        )
    }

    companion object {
        private const val TAG = "PrayerWidgetProvider"
        const val ACTION_WIDGET_REFRESH = "com.example.widget.ACTION_REFRESH"
        const val ACTION_WIDGET_TICK = "com.example.widget.ACTION_TICK"
        const val ACTION_PRAYER_TIMES_UPDATED = "com.example.widget.ACTION_PRAYER_TIMES_UPDATED"

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { PrayerLegacyGlanceWidget().updateAll(appContext) }
                    .onFailure { Log.w(TAG, "Unable to update legacy Glance widgets safely", it) }
                runCatching { ComboPrayerGlanceWidget().updateAll(appContext) }
                runCatching { PrayerTimesGlanceWidget().updateAll(appContext) }
            }
        }
    }
}
