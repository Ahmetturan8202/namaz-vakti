package com.example.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Merkezi Widget Güncelleme Yardımcısı.
 * Tüm Jetpack Glance widget'larını (Kombo, Vakitler, Hızlı Sessiz, Mini Sessiz, Kur'an ve Uyumlu Vakit)
 * arka plan coroutine üzerinde anında günceller.
 */
object WidgetUpdateHelper {

    private const val TAG = "WidgetUpdateHelper"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            updateAllSuspend(appContext)
        }
    }

    suspend fun updateAllSuspend(context: Context) {
        val appContext = context.applicationContext
        runCatching { ComboPrayerGlanceWidget().updateAll(appContext) }
            .onFailure { Log.w(TAG, "Failed updating ComboPrayerGlanceWidget", it) }
        runCatching { PrayerTimesGlanceWidget().updateAll(appContext) }
            .onFailure { Log.w(TAG, "Failed updating PrayerTimesGlanceWidget", it) }
        runCatching { QuickSilenceGlanceWidget().updateAll(appContext) }
            .onFailure { Log.w(TAG, "Failed updating QuickSilenceGlanceWidget", it) }
        runCatching { MiniSilenceGlanceWidget().updateAll(appContext) }
            .onFailure { Log.w(TAG, "Failed updating MiniSilenceGlanceWidget", it) }
        runCatching { KuranGlanceWidget().updateAll(appContext) }
            .onFailure { Log.w(TAG, "Failed updating KuranGlanceWidget", it) }
        runCatching { PrayerLegacyGlanceWidget().updateAll(appContext) }
            .onFailure { Log.w(TAG, "Failed updating PrayerLegacyGlanceWidget", it) }
    }
}
