package com.example.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * 4. Widget: 1x1 Mini Sessize Alma Widget'ı - Jetpack Glance + Material You destekli.
 */
class MiniSilenceWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = MiniSilenceGlanceWidget()
}
