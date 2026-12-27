package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DayTimelineReminderConfig(
    val teheccudEnabled: Boolean = false,
    val teheccudMode: TeheccudReminderMode = TeheccudReminderMode.LAST_THIRD_START,
    val teheccudMinutesBeforeImsak: Int = 30,
    val kuslukEnabled: Boolean = false,
    val prayerExitEnabled: Boolean = false,
    val prayerExitMinutes: Int = 30
)

/**
 * Günün Zaman Çizelgesi hatırlatıcı tercihleri. Tüm hatırlatıcılar varsayılan olarak KAPALIDIR.
 */
object DayTimelinePreferences {

    const val PREFS_NAME = "day_timeline_prefs"
    private const val KEY_TEHECCUD_ENABLED = "teheccud_enabled"
    private const val KEY_TEHECCUD_MODE = "teheccud_mode"
    private const val KEY_TEHECCUD_MINUTES_BEFORE_IMSAK = "teheccud_minutes_before_imsak"
    private const val KEY_KUSLUK_ENABLED = "kusluk_enabled"
    private const val KEY_PRAYER_EXIT_ENABLED = "prayer_exit_enabled"
    private const val KEY_PRAYER_EXIT_MINUTES = "prayer_exit_minutes"

    private val _config = MutableStateFlow(DayTimelineReminderConfig())
    val config: StateFlow<DayTimelineReminderConfig> = _config.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                _config.value = read(context)
                initialized = true
            }
        }
    }

    fun read(context: Context): DayTimelineReminderConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawMode = prefs.getString(KEY_TEHECCUD_MODE, TeheccudReminderMode.LAST_THIRD_START.name)
        val mode = TeheccudReminderMode.entries.firstOrNull { it.name == rawMode }
            ?: TeheccudReminderMode.LAST_THIRD_START
        return DayTimelineReminderConfig(
            teheccudEnabled = prefs.getBoolean(KEY_TEHECCUD_ENABLED, false),
            teheccudMode = mode,
            teheccudMinutesBeforeImsak = prefs.getInt(KEY_TEHECCUD_MINUTES_BEFORE_IMSAK, 30).coerceIn(10, 120),
            kuslukEnabled = prefs.getBoolean(KEY_KUSLUK_ENABLED, false),
            prayerExitEnabled = prefs.getBoolean(KEY_PRAYER_EXIT_ENABLED, false),
            prayerExitMinutes = prefs.getInt(KEY_PRAYER_EXIT_MINUTES, 30).coerceIn(10, 90)
        )
    }

    fun save(context: Context, newConfig: DayTimelineReminderConfig) {
        val safe = newConfig.copy(
            teheccudMinutesBeforeImsak = newConfig.teheccudMinutesBeforeImsak.coerceIn(10, 120),
            prayerExitMinutes = newConfig.prayerExitMinutes.coerceIn(10, 90)
        )
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_TEHECCUD_ENABLED, safe.teheccudEnabled)
            .putString(KEY_TEHECCUD_MODE, safe.teheccudMode.name)
            .putInt(KEY_TEHECCUD_MINUTES_BEFORE_IMSAK, safe.teheccudMinutesBeforeImsak)
            .putBoolean(KEY_KUSLUK_ENABLED, safe.kuslukEnabled)
            .putBoolean(KEY_PRAYER_EXIT_ENABLED, safe.prayerExitEnabled)
            .putInt(KEY_PRAYER_EXIT_MINUTES, safe.prayerExitMinutes)
            .apply()
        _config.value = safe
        initialized = true
    }

    fun reload(context: Context) {
        _config.value = read(context)
        initialized = true
    }
}
