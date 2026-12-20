package com.example.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * Widget 1: Birleşik (Kombo) Widget (4x2 boyutunda) - Jetpack Glance + Material You destekli.
 */
class ComboPrayerWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = ComboPrayerGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleQuarterHourOrPrayerAlarm(
            context = context,
            receiverClass = WidgetTickReceiver::class.java,
            requestCode = 2101,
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
            requestCode = 2101,
            action = ACTION_WIDGET_TICK
        )
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.example.widget.COMBO_REFRESH"
        const val ACTION_WIDGET_TICK = "com.example.widget.COMBO_TICK"
    }
}
