package com.example.data.update

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UpdateSettingsState(
    val autoCheckEnabled: Boolean = true,
    val wifiOnlyEnabled: Boolean = true,
    val lastCheckTimestamp: Long = 0L
)

object UpdatePreferences {
    private const val PREFS_NAME = "app_update_prefs"
    private const val KEY_AUTO_CHECK = "auto_check_enabled"
    private const val KEY_WIFI_ONLY = "wifi_only_enabled"
    private const val KEY_LAST_CHECK_TS = "last_check_timestamp"
    private const val KEY_LAST_AUTO_DAY = "last_auto_check_day"
    private const val KEY_NOTIFIED_VERSION = "last_notified_version_code"

    private val _settings = MutableStateFlow(UpdateSettingsState())
    val settings: StateFlow<UpdateSettingsState> = _settings.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _settings.value = UpdateSettingsState(
                autoCheckEnabled = prefs.getBoolean(KEY_AUTO_CHECK, true),
                wifiOnlyEnabled = prefs.getBoolean(KEY_WIFI_ONLY, true),
                lastCheckTimestamp = prefs.getLong(KEY_LAST_CHECK_TS, 0L)
            )
            initialized = true
        }
    }

    fun isAutoCheckEnabled(context: Context): Boolean {
        ensureInitialized(context)
        return _settings.value.autoCheckEnabled
    }

    fun isWifiOnlyEnabled(context: Context): Boolean {
        ensureInitialized(context)
        return _settings.value.wifiOnlyEnabled
    }

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_CHECK, enabled)
            .apply()
        _settings.value = _settings.value.copy(autoCheckEnabled = enabled)
        UpdateScheduler.syncPeriodicCheck(context)
    }

    fun setWifiOnlyEnabled(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WIFI_ONLY, enabled)
            .apply()
        _settings.value = _settings.value.copy(wifiOnlyEnabled = enabled)
    }

    fun recordCheckCompleted(context: Context, timestampMillis: Long = System.currentTimeMillis()) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CHECK_TS, timestampMillis)
            .apply()
        _settings.value = _settings.value.copy(lastCheckTimestamp = timestampMillis)
    }

    fun shouldRunDailyAutoCheck(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        return prefs.getString(KEY_LAST_AUTO_DAY, null) != today
    }

    fun markDailyAutoCheckRan(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_AUTO_DAY, today)
            .apply()
    }

    fun hasNotifiedVersion(context: Context, versionCode: Int): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_NOTIFIED_VERSION, -1) == versionCode
    }

    fun markVersionNotified(context: Context, versionCode: Int) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_NOTIFIED_VERSION, versionCode)
            .apply()
    }

    fun formatLastCheckTime(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return "Henüz kontrol edilmedi"
        return SimpleDateFormat("d MMMM HH:mm", Locale.forLanguageTag("tr-TR"))
            .format(Date(timestampMillis))
    }
}
