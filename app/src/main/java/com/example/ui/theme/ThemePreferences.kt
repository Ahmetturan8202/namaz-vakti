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

enum class AppColorTheme(
    val label: String,
    val descriptionTr: String
) {
    NIGHT_GOLD("Gece Altını", "Sıcak kehribar ve derin lacivert"),
    EMERALD("Zümrüt", "Dingin zümrüt yeşili"),
    TURQUOISE("Turkuaz Çini", "Geleneksel çini turkuazı"),
    ROSE("Gül Kurusu", "Zarif gül kurusu tonları"),
    OCEAN("Okyanus", "Berrak okyanus mavisi"),
    MINIMAL("Sade", "Yalın ve sakin monokrom");

    companion object {
        fun fromStored(value: String?): AppColorTheme =
            entries.firstOrNull { it.name == value } ?: NIGHT_GOLD
    }
}

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: AppColorTheme = AppColorTheme.NIGHT_GOLD,
    val dynamicColorEnabled: Boolean = false,
    val amoledBlackEnabled: Boolean = false,
    val highContrastEnabled: Boolean = false
)

object ThemePreferences {
    private const val PREFS_NAME = "appearance_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_COLOR_THEME = "color_theme"
    private const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
    private const val KEY_AMOLED_BLACK = "amoled_black_enabled"
    private const val KEY_HIGH_CONTRAST = "high_contrast_enabled"

    private val _settings = MutableStateFlow(AppearanceSettings())
    val settings: StateFlow<AppearanceSettings> = _settings.asStateFlow()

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

    fun readSettings(context: Context): AppearanceSettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppearanceSettings(
            themeMode = ThemeMode.fromStored(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)),
            colorTheme = AppColorTheme.fromStored(prefs.getString(KEY_COLOR_THEME, AppColorTheme.NIGHT_GOLD.name)),
            dynamicColorEnabled = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
            amoledBlackEnabled = prefs.getBoolean(KEY_AMOLED_BLACK, false),
            highContrastEnabled = prefs.getBoolean(KEY_HIGH_CONTRAST, false)
        )
    }

    fun reload(context: Context) {
        _settings.value = readSettings(context)
        initialized = true
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun selectColorTheme(context: Context, theme: AppColorTheme) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COLOR_THEME, theme.name)
            .putBoolean(KEY_DYNAMIC_COLOR, false)
            .apply()
        _settings.value = _settings.value.copy(
            colorTheme = theme,
            dynamicColorEnabled = false
        )
        runCatching { com.example.widget.WidgetUpdateHelper.updateAll(context) }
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

    fun setAmoledBlackEnabled(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AMOLED_BLACK, enabled)
            .apply()
        _settings.value = _settings.value.copy(amoledBlackEnabled = enabled)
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
