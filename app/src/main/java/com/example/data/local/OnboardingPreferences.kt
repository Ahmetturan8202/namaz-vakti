package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.onboardingPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "onboarding_prefs"
)

data class OnboardingState(
    val loaded: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val lastSeenVersionCode: Int = 0,
    val seenCoachMarkIds: Set<String> = emptySet()
)

class OnboardingPreferencesStore(
    private val dataStore: DataStore<Preferences>
) {
    val stateFlow: Flow<OnboardingState> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            OnboardingState(
                loaded = true,
                onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
                lastSeenVersionCode = prefs[KEY_LAST_SEEN_VERSION_CODE] ?: 0,
                seenCoachMarkIds = prefs[KEY_SEEN_COACH_MARKS] ?: emptySet()
            )
        }

    /**
     * İlk kurulum tanıtımını tamamlar ve güncel sürümü kaydeder.
     * Böylece ilk kurulumda ayrıca "Yenilikler" penceresi açılmaz.
     */
    suspend fun completeOnboarding(currentVersionCode: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = true
            val existing = prefs[KEY_LAST_SEEN_VERSION_CODE] ?: 0
            prefs[KEY_LAST_SEEN_VERSION_CODE] = maxOf(existing, currentVersionCode)
        }
    }

    /**
     * Ayarlar > Hakkında > "Tanıtımı tekrar göster" için tanıtım bayrağını sıfırlar.
     */
    suspend fun resetOnboarding() {
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = false
        }
    }

    suspend fun setLastSeenVersionCode(versionCode: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_SEEN_VERSION_CODE] = versionCode
        }
    }

    suspend fun markCoachMarkSeen(id: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_SEEN_COACH_MARKS] ?: emptySet()
            prefs[KEY_SEEN_COACH_MARKS] = current + id
        }
    }

    suspend fun markCoachMarksSeen(ids: Collection<String>) {
        if (ids.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[KEY_SEEN_COACH_MARKS] ?: emptySet()
            prefs[KEY_SEEN_COACH_MARKS] = current + ids
        }
    }

    suspend fun resetCoachMarks() {
        dataStore.edit { prefs ->
            prefs[KEY_SEEN_COACH_MARKS] = emptySet()
        }
    }

    companion object {
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
        val KEY_SEEN_COACH_MARKS = stringSetPreferencesKey("seen_coach_marks")
    }
}

object OnboardingPreferences {
    @Volatile
    private var instance: OnboardingPreferencesStore? = null

    fun get(context: Context): OnboardingPreferencesStore {
        return instance ?: synchronized(this) {
            instance ?: OnboardingPreferencesStore(
                context.applicationContext.onboardingPreferencesDataStore
            ).also { instance = it }
        }
    }
}
