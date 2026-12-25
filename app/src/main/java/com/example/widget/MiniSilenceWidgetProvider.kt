package com.example.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * 4. Widget: 1x1 Mini Sessize Alma Widget'ı - Jetpack Glance + Material You destekli.
 */
class MiniSilenceWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = MiniSilenceGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleUtilityPeriodBoundaryAlarm(context, null)
        WidgetUpdateHelper.updateAll(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetUpdateHelper.updateAll(context)
    }
}
