package com.example.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Merkezi Widget Güncelleme Yardımcısı.
 * Tüm Jetpack Glance widget'larını (Kombo, Vakitler, Hızlı Sessiz, Mini Sessiz, Kur'an ve Uyumlu Vakit)
 * Glance Preferences state ile senkronize ederek arka plan coroutine üzerinde anında günceller.
 */
object WidgetUpdateHelper {

    private const val TAG = "WidgetUpdateHelper"
    private const val META_PREFS_NAME = "widget_update_meta_prefs"
    private const val KEY_LAST_TARGET_EPOCH_MILLIS = "last_target_epoch_millis"
    private const val KEY_LAST_UPDATED_AT_MILLIS = "last_updated_at_millis"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun getLastTargetEpochMillis(context: Context): Long =
        context.applicationContext
            .getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_TARGET_EPOCH_MILLIS, 0L)

    fun getLastUpdatedAtMillis(context: Context): Long =
        context.applicationContext
            .getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_UPDATED_AT_MILLIS, 0L)

    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            updateAllSuspend(appContext)
        }
    }

    suspend fun updateAllSuspend(context: Context) {
        val appContext = context.applicationContext
        val data = loadWidgetPrayerUiData(appContext)
        appContext.getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_TARGET_EPOCH_MILLIS, data.nextTriggerAtMillis)
            .putLong(KEY_LAST_UPDATED_AT_MILLIS, System.currentTimeMillis())
            .apply()
        val widgets: List<GlanceAppWidget> = listOf(
            ComboPrayerGlanceWidget(),
            PrayerTimesGlanceWidget(),
            QuickSilenceGlanceWidget(),
            MiniSilenceGlanceWidget(),
            KuranGlanceWidget(),
            PrayerLegacyGlanceWidget()
        )
        val manager = runCatching { GlanceAppWidgetManager(appContext) }.getOrNull()

        widgets.forEach { widget ->
            runCatching {
                val glanceIds = manager?.getGlanceIds(widget::class.java).orEmpty()
                glanceIds.forEach { glanceId ->
                    updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            data.writeToPreferences(this)
                        }
                    }
                    widget.update(appContext, glanceId)
                }
            }.onFailure {
                Log.w(TAG, "Failed updating ${widget::class.java.simpleName}", it)
            }
        }

        runCatching {
            scheduleActiveWidgetTickAlarms(appContext, data.prayerDay)
        }.onFailure {
            Log.w(TAG, "Failed scheduling widget tick alarms", it)
        }
    }
}
