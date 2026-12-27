package com.example.alarm

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PendingSnoozeState(
    val triggerAtMillis: Long,
    val prayerName: String,
    val prayerTime: String,
    val usedCount: Int
)

/**
 * Agresif sabah/güneş alarmı için uyandırma görevi ve erteleme ayarları.
 * Varsayılan olarak görev KAPALIDIR (NONE).
 */
object WakeTaskPreferences {

    const val PREFS_NAME = "wake_task_prefs"
    private const val KEY_TASK_TYPE = "task_type"
    private const val KEY_DIFFICULTY = "difficulty"
    private const val KEY_MATH_COUNT = "math_count"
    private const val KEY_SHAKE_TARGET = "shake_target"
    private const val KEY_SNOOZE_MINUTES = "snooze_minutes"
    private const val KEY_MAX_SNOOZES = "max_snoozes"
    private const val KEY_GRADUAL_VOLUME = "gradual_volume_enabled"

    private const val KEY_PENDING_SNOOZE_AT = "pending_snooze_at_ms"
    private const val KEY_PENDING_SNOOZE_NAME = "pending_snooze_prayer_name"
    private const val KEY_PENDING_SNOOZE_TIME = "pending_snooze_prayer_time"
    private const val KEY_PENDING_SNOOZE_COUNT = "pending_snooze_count"

    private val _config = MutableStateFlow(WakeTaskConfig())
    val config: StateFlow<WakeTaskConfig> = _config.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                _config.value = readConfig(context)
                initialized = true
            }
        }
    }

    fun readConfig(context: Context): WakeTaskConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawSnooze = prefs.getInt(KEY_SNOOZE_MINUTES, 5)
        val safeSnooze = if (rawSnooze in WakeTaskLogic.VALID_SNOOZE_MINUTES) rawSnooze else 5
        return WakeTaskConfig(
            taskType = WakeTaskType.fromStored(prefs.getString(KEY_TASK_TYPE, WakeTaskType.NONE.name)),
            difficulty = WakeTaskDifficulty.fromStored(prefs.getString(KEY_DIFFICULTY, WakeTaskDifficulty.EASY.name)),
            mathQuestionCount = prefs.getInt(KEY_MATH_COUNT, 1).coerceIn(1, 3),
            shakeTargetCount = prefs.getInt(KEY_SHAKE_TARGET, 25).coerceIn(20, 40),
            snoozeMinutes = safeSnooze,
            maxSnoozes = prefs.getInt(KEY_MAX_SNOOZES, 0).coerceIn(0, 3),
            gradualVolumeEnabled = prefs.getBoolean(KEY_GRADUAL_VOLUME, false)
        )
    }

    fun saveConfig(context: Context, config: WakeTaskConfig) {
        val safeSnooze = if (config.snoozeMinutes in WakeTaskLogic.VALID_SNOOZE_MINUTES) config.snoozeMinutes else 5
        val safe = config.copy(
            mathQuestionCount = config.mathQuestionCount.coerceIn(1, 3),
            shakeTargetCount = config.shakeTargetCount.coerceIn(20, 40),
            snoozeMinutes = safeSnooze,
            maxSnoozes = config.maxSnoozes.coerceIn(0, 3)
        )
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TASK_TYPE, safe.taskType.name)
            .putString(KEY_DIFFICULTY, safe.difficulty.name)
            .putInt(KEY_MATH_COUNT, safe.mathQuestionCount)
            .putInt(KEY_SHAKE_TARGET, safe.shakeTargetCount)
            .putInt(KEY_SNOOZE_MINUTES, safe.snoozeMinutes)
            .putInt(KEY_MAX_SNOOZES, safe.maxSnoozes)
            .putBoolean(KEY_GRADUAL_VOLUME, safe.gradualVolumeEnabled)
            .apply()
        _config.value = safe
        initialized = true
    }

    fun reload(context: Context) {
        _config.value = readConfig(context)
        initialized = true
    }

    fun savePendingSnooze(context: Context, state: PendingSnoozeState) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_PENDING_SNOOZE_AT, state.triggerAtMillis)
            .putString(KEY_PENDING_SNOOZE_NAME, state.prayerName)
            .putString(KEY_PENDING_SNOOZE_TIME, state.prayerTime)
            .putInt(KEY_PENDING_SNOOZE_COUNT, state.usedCount)
            .apply()
    }

    fun readPendingSnooze(context: Context): PendingSnoozeState? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val at = prefs.getLong(KEY_PENDING_SNOOZE_AT, 0L)
        if (at <= 0L) return null
        return PendingSnoozeState(
            triggerAtMillis = at,
            prayerName = prefs.getString(KEY_PENDING_SNOOZE_NAME, "Sabah Namazı") ?: "Sabah Namazı",
            prayerTime = prefs.getString(KEY_PENDING_SNOOZE_TIME, "") ?: "",
            usedCount = prefs.getInt(KEY_PENDING_SNOOZE_COUNT, 0).coerceAtLeast(0)
        )
    }

    fun clearPendingSnooze(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PENDING_SNOOZE_AT)
            .remove(KEY_PENDING_SNOOZE_NAME)
            .remove(KEY_PENDING_SNOOZE_TIME)
            .remove(KEY_PENDING_SNOOZE_COUNT)
            .apply()
    }
}
