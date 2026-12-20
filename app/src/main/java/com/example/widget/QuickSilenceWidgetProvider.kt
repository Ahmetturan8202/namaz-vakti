package com.example.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * Widget 3: Sadece Hızlı Sessize Alma Widget'ı (2x1 veya 4x1 boyutunda) - Jetpack Glance + Material You.
 */
class QuickSilenceWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = QuickSilenceGlanceWidget()
}
