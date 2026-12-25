package com.example.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * 5. Widget: 1x1 Kur'an-ı Kerim Hızlı Giriş Kısayol Kartı - Jetpack Glance + Material You destekli.
 */
class KuranWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = KuranGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleUtilityPeriodBoundaryAlarm(context, null)
        WidgetUpdateHelper.updateAll(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetUpdateHelper.updateAll(context)
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            WidgetUpdateHelper.updateAll(context)
        }
    }
}
