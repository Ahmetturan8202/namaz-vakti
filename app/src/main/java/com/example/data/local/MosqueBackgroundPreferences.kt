package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MosqueBackgroundSettings(
    val enabled: Boolean = true,
    val wifiOnly: Boolean = false,
    val showOnWidgets: Boolean = true
)

object MosqueBackgroundPreferences {
    private const val PREFS_NAME = "mosque_background_prefs"
    private const val KEY_ENABLED = "mosque_bg_enabled"
    private const val KEY_WIFI_ONLY = "mosque_bg_wifi_only"
    private const val KEY_SHOW_ON_WIDGETS = "mosque_bg_show_on_widgets"
    private const val KEY_LAST_CATALOG_CHECK_MS = "mosque_bg_last_catalog_check_ms"
    private const val KEY_PREFETCH_DATE = "mosque_bg_prefetch_date"
    private const val KEY_PREFETCH_ATTEMPTS = "mosque_bg_prefetch_attempts"

    private val _settings = MutableStateFlow(MosqueBackgroundSettings())
    val settings: StateFlow<MosqueBackgroundSettings> = _settings.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            _settings.value = readSettings(context)
            initialized = true
        }
    }

    fun readSettings(context: Context): MosqueBackgroundSettings {
        val prefs = prefs(context)
        return MosqueBackgroundSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, false),
            showOnWidgets = prefs.getBoolean(KEY_SHOW_ON_WIDGETS, true)
        )
    }

    fun reload(context: Context) {
        _settings.value = readSettings(context)
        initialized = true
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(enabled = enabled)
    }

    fun setWifiOnly(context: Context, wifiOnly: Boolean) {
        ensureInitialized(context)
        prefs(context).edit().putBoolean(KEY_WIFI_ONLY, wifiOnly).apply()
        _settings.value = _settings.value.copy(wifiOnly = wifiOnly)
    }

    fun setShowOnWidgets(context: Context, showOnWidgets: Boolean) {
        ensureInitialized(context)
        prefs(context).edit().putBoolean(KEY_SHOW_ON_WIDGETS, showOnWidgets).apply()
        _settings.value = _settings.value.copy(showOnWidgets = showOnWidgets)
    }

    fun getLastCatalogCheckMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_CATALOG_CHECK_MS, 0L)

    fun setLastCatalogCheckMs(context: Context, timestampMs: Long) {
        prefs(context).edit().putLong(KEY_LAST_CATALOG_CHECK_MS, timestampMs).apply()
    }

    fun getPrefetchAttemptsForDate(context: Context, dateIso: String): Int {
        val p = prefs(context)
        val storedDate = p.getString(KEY_PREFETCH_DATE, null)
        return if (storedDate == dateIso) p.getInt(KEY_PREFETCH_ATTEMPTS, 0) else 0
    }

    fun recordPrefetchAttempt(context: Context, dateIso: String): Int {
        val nextCount = getPrefetchAttemptsForDate(context, dateIso) + 1
        prefs(context).edit()
            .putString(KEY_PREFETCH_DATE, dateIso)
            .putInt(KEY_PREFETCH_ATTEMPTS, nextCount)
            .apply()
        return nextCount
    }

    fun resetPrefetchAttemptsForDate(context: Context, dateIso: String) {
        val p = prefs(context)
        if (p.getString(KEY_PREFETCH_DATE, null) == dateIso) {
            p.edit().putInt(KEY_PREFETCH_ATTEMPTS, 0).apply()
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
