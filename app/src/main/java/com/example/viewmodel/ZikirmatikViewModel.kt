package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.ZikirDailyTracker
import com.example.data.local.entity.CustomDhikrEntity
import com.example.data.local.entity.DhikrEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DhikrHapticFeedback {
    object Light : DhikrHapticFeedback
    object MediumCheckpoint : DhikrHapticFeedback
    object LongMilestone : DhikrHapticFeedback
}

data class DhikrPreset(
    val title: String,
    val arabic: String,
    val meaning: String,
    val defaultTarget: Int = 99
)

class ZikirmatikViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val dhikrDao = db.dhikrDao()
    private val customDhikrDao = db.customDhikrDao()

    private val prefs = application.getSharedPreferences("zikirmatik_prefs", Context.MODE_PRIVATE)

    private val _isSoundEnabled = MutableStateFlow(prefs.getBoolean("key_sound_enabled", true))
    val isSoundEnabled: StateFlow<Boolean> = _isSoundEnabled.asStateFlow()

    private val _isVibrationEnabled = MutableStateFlow(prefs.getBoolean("key_vibration_enabled", true))
    val isVibrationEnabled: StateFlow<Boolean> = _isVibrationEnabled.asStateFlow()

    private val _dhikrState = MutableStateFlow(
        DhikrEntity(
            id = 1,
            title = "Sübhanallah",
            arabicText = "سُبْحَانَ اللَّهِ",
            count = 0,
            target = 99,
            totalCount = 0L
        )
    )
    val dhikrState: StateFlow<DhikrEntity> = _dhikrState.asStateFlow()

    val customDhikrs: StateFlow<List<CustomDhikrEntity>> = customDhikrDao.getAllCustomDhikrsFlow()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _hapticEvent = MutableSharedFlow<DhikrHapticFeedback>(extraBufferCapacity = 1)
    val hapticEvent: SharedFlow<DhikrHapticFeedback> = _hapticEvent.asSharedFlow()

    // ToneGenerator for crisp click sounds
    private var toneGenerator: ToneGenerator? = null

    val availablePresets = listOf(
        DhikrPreset("Sübhanallah", "سُبْحَانَ اللَّهِ", "Allah noksan sıfatlardan münezzehtir", 99),
        DhikrPreset("Elhamdülillah", "الْحَمْدُ لِلَّهِ", "Hamd ve övgü yalnız Allah'adır", 99),
        DhikrPreset("Allahu Ekber", "اللَّهُ أَكْبَرُ", "Allah en büyüktür", 99),
        DhikrPreset("Lâ İlâhe İllallâh", "لَا إِلٰهَ إِلَّا اللَّهُ", "Allah'tan başka ilah yoktur", 100),
        DhikrPreset("Estağfirullah", "أَسْتَغْفِرُ اللَّهَ", "Allah'tan bağışlanma dilerim", 100),
        DhikrPreset("Salavat-ı Şerife", "اللَّهُمَّ صَلِّ عَلَى سَيِّدِنَا مُحَمَّدٍ", "Peygamber Efendimiz'e salat ve selam", 100)
    )

    init {
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
        } catch (e: Exception) {
            Log.w("ZikirmatikVM", "Could not init ToneGenerator", e)
        }

        ZikirDailyTracker.refresh(application)

        viewModelScope.launch(Dispatchers.IO) {
            dhikrDao.insertIfAbsent(
                DhikrEntity(
                    id = 1,
                    title = "Sübhanallah",
                    arabicText = "سُبْحَانَ اللَّهِ",
                    count = 0,
                    target = 99,
                    totalCount = 0L
                )
            )
            dhikrDao.getDhikrFlow(1)
                .distinctUntilChanged()
                .collect { entity ->
                    if (entity != null) {
                        _dhikrState.value = entity
                    }
                }
        }
        viewModelScope.launch {
            com.example.data.backup.BackupManager.restoreRevision
                .drop(1)
                .collect {
                    reloadFromPreferences()
                }
        }
    }

    fun reloadFromPreferences() {
        _isSoundEnabled.value = prefs.getBoolean("key_sound_enabled", true)
        _isVibrationEnabled.value = prefs.getBoolean("key_vibration_enabled", true)
        ZikirDailyTracker.refresh(getApplication())
    }

    fun toggleSound() {
        val newVal = !_isSoundEnabled.value
        _isSoundEnabled.value = newVal
        prefs.edit().putBoolean("key_sound_enabled", newVal).apply()
        if (newVal) playClickSound()
    }

    fun toggleVibration() {
        val newVal = !_isVibrationEnabled.value
        _isVibrationEnabled.value = newVal
        prefs.edit().putBoolean("key_vibration_enabled", newVal).apply()
        if (newVal) {
            _hapticEvent.tryEmit(DhikrHapticFeedback.Light)
        }
    }

    fun playClickSound() {
        if (!_isSoundEnabled.value) return
        try {
            val audioManager = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        } catch (e: Exception) {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 25)
            } catch (ignored: Exception) {}
        }
    }

    /**
     * Atomically increments count in Room DB so rapid taps never overwrite each other.
     * UI state updates strictly from the Room Flow emission.
     */
    fun incrementCount() {
        playClickSound()

        viewModelScope.launch(Dispatchers.IO) {
            val updated = dhikrDao.incrementAndGet(id = 1) ?: return@launch
            ZikirDailyTracker.recordIncrement(getApplication(), delta = 1)
            if (_isVibrationEnabled.value) {
                val hapticType = when {
                    updated.count == 99 || (updated.target > 0 && updated.count == updated.target) ->
                        DhikrHapticFeedback.LongMilestone
                    updated.count == 33 || updated.count == 66 ->
                        DhikrHapticFeedback.MediumCheckpoint
                    else -> DhikrHapticFeedback.Light
                }
                _hapticEvent.tryEmit(hapticType)
            }
        }
    }

    fun resetCount() {
        if (_isVibrationEnabled.value) {
            _hapticEvent.tryEmit(DhikrHapticFeedback.MediumCheckpoint)
        }
        viewModelScope.launch(Dispatchers.IO) {
            dhikrDao.resetCount(1, System.currentTimeMillis())
        }
    }

    fun selectPreset(preset: DhikrPreset) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val current = dhikrDao.getDhikr(1)
            val updated = (current ?: DhikrEntity(id = 1, title = preset.title, arabicText = preset.arabic)).copy(
                title = preset.title,
                arabicText = preset.arabic,
                target = preset.defaultTarget,
                count = 0,
                lastUpdated = now
            )
            dhikrDao.insertOrUpdate(updated)
        }
    }

    fun selectCustomDhikr(custom: CustomDhikrEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val current = dhikrDao.getDhikr(1)
            val updated = (current ?: DhikrEntity(id = 1, title = custom.title, arabicText = custom.arabicText.ifBlank { custom.title })).copy(
                title = custom.title,
                arabicText = custom.arabicText.ifBlank { custom.title },
                target = custom.target,
                count = 0,
                lastUpdated = now
            )
            dhikrDao.insertOrUpdate(updated)
        }
    }

    fun addCustomDhikr(title: String, target: Int, arabicText: String = "", meaning: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            val entity = CustomDhikrEntity(
                title = title.trim(),
                target = if (target > 0) target else 100,
                arabicText = arabicText.trim(),
                meaning = meaning.trim(),
                count = 0
            )
            customDhikrDao.insertCustomDhikr(entity)
            selectCustomDhikr(entity)
        }
    }

    fun deleteCustomDhikr(dhikr: CustomDhikrEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            customDhikrDao.deleteCustomDhikr(dhikr)
        }
    }

    fun setTarget(newTarget: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dhikrDao.getDhikr(1) ?: return@launch
            dhikrDao.updatePreset(
                id = 1,
                title = current.title,
                arabicText = current.arabicText,
                target = newTarget,
                timestamp = System.currentTimeMillis()
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            toneGenerator?.release()
            toneGenerator = null
        } catch (e: Exception) {
            // ignore
        }
    }
}
