package com.example.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * 5. Widget: 1x1 Kur'an-ı Kerim Hızlı Giriş Kısayol Kartı - Jetpack Glance + Material You destekli.
 */
class KuranWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = KuranGlanceWidget()

    companion object {
        fun updateAllWidgets(context: Context) {
            WidgetUpdateHelper.updateAll(context)
        }
    }
}
