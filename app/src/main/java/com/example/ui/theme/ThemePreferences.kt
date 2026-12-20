package com.example.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("Sistem"),
    LIGHT("Açık"),
    DARK("Koyu");

    companion object {
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = false,
    val highContrastEnabled: Boolean = false
)

object ThemePreferences {
    private const val PREFS_NAME = "appearance_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
    private const val KEY_HIGH_CONTRAST = "high_contrast_enabled"

    private val _settings = MutableStateFlow(AppearanceSettings())
    val settings: StateFlow<AppearanceSettings> = _settings.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _settings.value = AppearanceSettings(
                themeMode = ThemeMode.fromStored(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)),
                dynamicColorEnabled = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
                highContrastEnabled = prefs.getBoolean(KEY_HIGH_CONTRAST, false)
            )
            initialized = true
        }
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setDynamicColorEnabled(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DYNAMIC_COLOR, enabled)
            .apply()
        _settings.value = _settings.value.copy(dynamicColorEnabled = enabled)
        runCatching { com.example.widget.WidgetUpdateHelper.updateAll(context) }
    }

    fun setHighContrastEnabled(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HIGH_CONTRAST, enabled)
            .apply()
        _settings.value = _settings.value.copy(highContrastEnabled = enabled)
    }
}
