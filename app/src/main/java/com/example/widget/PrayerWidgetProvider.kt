package com.example.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class PrayerWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = PrayerLegacyGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleQuarterHourOrPrayerAlarm(
            context = context,
            receiverClass = WidgetTickReceiver::class.java,
            requestCode = 2001,
            action = ACTION_WIDGET_TICK,
            day = null
        )
        WidgetUpdateHelper.updateAll(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelWidgetTickAlarm(
            context = context,
            receiverClass = WidgetTickReceiver::class.java,
            requestCode = 2001,
            action = ACTION_WIDGET_TICK
        )
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.example.widget.ACTION_REFRESH"
        const val ACTION_WIDGET_TICK = "com.example.widget.ACTION_TICK"
        const val ACTION_PRAYER_TIMES_UPDATED = "com.example.widget.ACTION_PRAYER_TIMES_UPDATED"

        fun updateAllWidgets(context: Context) {
            WidgetUpdateHelper.updateAll(context)
        }
    }
}
