package com.example.widget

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
 * 5. Widget: 1x1 Kur'an-ı Kerim Hızlı Giriş Kısayol Kartı - Jetpack Glance + Material You destekli.
 */
class KuranWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = KuranGlanceWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                glanceAppWidget.updateAll(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error updating KuranWidgetProvider", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "KuranWidgetProvider"

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { KuranGlanceWidget().updateAll(appContext) }
                    .onFailure { Log.w(TAG, "Unable to update Kuran Glance widgets", it) }
            }
        }
    }
}
