package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.specialReminderDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "special_reminder_prefs"
)

data class SpecialReminderSettings(
    val ramadanModeEnabled: Boolean = true,
    val sahurReminderEnabled: Boolean = true,
    val sahurMinutesBefore: Int = RamadanHelper.DEFAULT_SAHUR_MINUTES_BEFORE,
    val iftarReminderEnabled: Boolean = true,
    val fridayReminderEnabled: Boolean = true,
    val fridayMinutesBefore: Int = RamadanHelper.DEFAULT_FRIDAY_MINUTES_BEFORE,
    val thursdayKehfEnabled: Boolean = true
)

/**
 * Ramazan modu, sahur/iftar ve Cuma/Kehf hatırlatma tercihlerini DataStore'da saklar.
 * Testlerde özel [DataStore] örneği enjekte edilebilir.
 */
class SpecialReminderPreferences(
    private val dataStore: DataStore<Preferences>
) {
    val settingsFlow: Flow<SpecialReminderSettings> = dataStore.data.map { prefs ->
        SpecialReminderSettings(
            ramadanModeEnabled = prefs[KEY_RAMADAN_MODE_ENABLED] ?: true,
            sahurReminderEnabled = prefs[KEY_SAHUR_REMINDER_ENABLED] ?: true,
            sahurMinutesBefore = (prefs[KEY_SAHUR_MINUTES_BEFORE] ?: RamadanHelper.DEFAULT_SAHUR_MINUTES_BEFORE)
                .coerceIn(5, 180),
            iftarReminderEnabled = prefs[KEY_IFTAR_REMINDER_ENABLED] ?: true,
            fridayReminderEnabled = prefs[KEY_FRIDAY_REMINDER_ENABLED] ?: true,
            fridayMinutesBefore = (prefs[KEY_FRIDAY_MINUTES_BEFORE] ?: RamadanHelper.DEFAULT_FRIDAY_MINUTES_BEFORE)
                .coerceIn(5, 180),
            thursdayKehfEnabled = prefs[KEY_THURSDAY_KEHF_ENABLED] ?: true
        )
    }

    suspend fun getSettings(): SpecialReminderSettings = settingsFlow.first()

    suspend fun setRamadanModeEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_RAMADAN_MODE_ENABLED] = enabled }
    }

    suspend fun setSahurReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SAHUR_REMINDER_ENABLED] = enabled }
    }

    suspend fun setSahurMinutesBefore(minutes: Int) {
        dataStore.edit { it[KEY_SAHUR_MINUTES_BEFORE] = minutes.coerceIn(5, 180) }
    }

    suspend fun setIftarReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_IFTAR_REMINDER_ENABLED] = enabled }
    }

    suspend fun setFridayReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_FRIDAY_REMINDER_ENABLED] = enabled }
    }

    suspend fun setFridayMinutesBefore(minutes: Int) {
        dataStore.edit { it[KEY_FRIDAY_MINUTES_BEFORE] = minutes.coerceIn(5, 180) }
    }

    suspend fun setThursdayKehfEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_THURSDAY_KEHF_ENABLED] = enabled }
    }

    suspend fun restoreSettings(settings: SpecialReminderSettings, overwrite: Boolean) {
        dataStore.edit { prefs ->
            if (overwrite || KEY_RAMADAN_MODE_ENABLED !in prefs) {
                prefs[KEY_RAMADAN_MODE_ENABLED] = settings.ramadanModeEnabled
            }
            if (overwrite || KEY_SAHUR_REMINDER_ENABLED !in prefs) {
                prefs[KEY_SAHUR_REMINDER_ENABLED] = settings.sahurReminderEnabled
            }
            if (overwrite || KEY_SAHUR_MINUTES_BEFORE !in prefs) {
                prefs[KEY_SAHUR_MINUTES_BEFORE] = settings.sahurMinutesBefore.coerceIn(5, 180)
            }
            if (overwrite || KEY_IFTAR_REMINDER_ENABLED !in prefs) {
                prefs[KEY_IFTAR_REMINDER_ENABLED] = settings.iftarReminderEnabled
            }
            if (overwrite || KEY_FRIDAY_REMINDER_ENABLED !in prefs) {
                prefs[KEY_FRIDAY_REMINDER_ENABLED] = settings.fridayReminderEnabled
            }
            if (overwrite || KEY_FRIDAY_MINUTES_BEFORE !in prefs) {
                prefs[KEY_FRIDAY_MINUTES_BEFORE] = settings.fridayMinutesBefore.coerceIn(5, 180)
            }
            if (overwrite || KEY_THURSDAY_KEHF_ENABLED !in prefs) {
                prefs[KEY_THURSDAY_KEHF_ENABLED] = settings.thursdayKehfEnabled
            }
        }
    }

    companion object {
        private val KEY_RAMADAN_MODE_ENABLED = booleanPreferencesKey("ramadan_mode_enabled")
        private val KEY_SAHUR_REMINDER_ENABLED = booleanPreferencesKey("sahur_reminder_enabled")
        private val KEY_SAHUR_MINUTES_BEFORE = intPreferencesKey("sahur_minutes_before")
        private val KEY_IFTAR_REMINDER_ENABLED = booleanPreferencesKey("iftar_reminder_enabled")
        private val KEY_FRIDAY_REMINDER_ENABLED = booleanPreferencesKey("friday_reminder_enabled")
        private val KEY_FRIDAY_MINUTES_BEFORE = intPreferencesKey("friday_minutes_before")
        private val KEY_THURSDAY_KEHF_ENABLED = booleanPreferencesKey("thursday_kehf_enabled")

        @Volatile
        private var instance: SpecialReminderPreferences? = null

        fun getInstance(context: Context): SpecialReminderPreferences {
            return instance ?: synchronized(this) {
                instance ?: SpecialReminderPreferences(
                    context.applicationContext.specialReminderDataStore
                ).also { instance = it }
            }
        }
    }
}
