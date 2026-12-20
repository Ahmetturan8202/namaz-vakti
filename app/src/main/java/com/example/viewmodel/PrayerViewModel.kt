package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmActivity
import com.example.alarm.AlarmScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.DiyanetLocationCatalog
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.remote.DiyanetIlce
import com.example.data.remote.DiyanetSehir
import com.example.data.repository.DiyanetResolutionResult
import com.example.data.repository.MosqueRepository
import com.example.data.repository.PrayerRepository
import com.example.notification.NotificationHelper
import com.example.service.AlarmService
import com.example.service.PrayerForegroundService
import com.example.widget.PrayerWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class PrayerPeriod {
    FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA
}

class PrayerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PrayerRepository(application)
    private val mosqueRepository = MosqueRepository(application)
    private val context = application.applicationContext

    val todayPrayer: StateFlow<PrayerDayEntity?> = repository.getTodayFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val upcomingDays: StateFlow<List<PrayerDayEntity>> = repository.allDaysFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alarmSettings: StateFlow<AlarmSettingsEntity> = repository.alarmSettingsFlow
        .map { it ?: AlarmSettingsEntity() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AlarmSettingsEntity())

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Geocoder status & manual Diyanet picker states
    private val _geocoderFailed = MutableStateFlow(false)
    val geocoderFailed: StateFlow<Boolean> = _geocoderFailed.asStateFlow()

    private val isNetworkOnline: Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        trySend(PrayerRepository.isNetworkAvailable(context))
        if (cm == null) {
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(PrayerRepository.isNetworkAvailable(context))
            }

            override fun onLost(network: Network) {
                trySend(PrayerRepository.isNetworkAvailable(context))
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: android.net.NetworkCapabilities
            ) {
                trySend(PrayerRepository.isNetworkAvailable(context))
            }
        }
        val registered = runCatching {
            cm.registerDefaultNetworkCallback(callback)
            true
        }.getOrDefault(false)
        awaitClose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }.distinctUntilChanged()

    val isOfflineData: StateFlow<Boolean> = combine(
        todayPrayer,
        upcomingDays,
        isNetworkOnline,
        repository.isOfflineData
    ) { today, allDays, hasNetwork, _ ->
        val todayStr = repository.getTodayDateString()
        val upcomingCount = allDays.count { it.date >= todayStr }
        PrayerRepository.shouldShowOfflineBanner(
            todayEntity = today,
            upcomingDaysCount = upcomingCount,
            hasNetwork = hasNetwork
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _showDistrictPicker = MutableStateFlow(false)
    val showDistrictPicker: StateFlow<Boolean> = _showDistrictPicker.asStateFlow()

    private val _diyanetCities = MutableStateFlow<List<DiyanetSehir>>(emptyList())
    val diyanetCities: StateFlow<List<DiyanetSehir>> = _diyanetCities.asStateFlow()

    private val _diyanetDistricts = MutableStateFlow<List<DiyanetIlce>>(emptyList())
    val diyanetDistricts: StateFlow<List<DiyanetIlce>> = _diyanetDistricts.asStateFlow()

    private val _selectedDiyanetCity = MutableStateFlow<DiyanetSehir?>(null)
    val selectedDiyanetCity: StateFlow<DiyanetSehir?> = _selectedDiyanetCity.asStateFlow()

    private val _selectedDiyanetDistrict = MutableStateFlow<DiyanetIlce?>(null)
    val selectedDiyanetDistrict: StateFlow<DiyanetIlce?> = _selectedDiyanetDistrict.asStateFlow()

    private val _isDiyanetDataLoading = MutableStateFlow(false)
    val isDiyanetDataLoading: StateFlow<Boolean> = _isDiyanetDataLoading.asStateFlow()

    private val _diyanetSuccessMessage = MutableStateFlow<String?>(null)
    val diyanetSuccessMessage: StateFlow<String?> = _diyanetSuccessMessage.asStateFlow()

    private val _currentPeriod = MutableStateFlow(PrayerPeriod.DHUHR)
    val currentPeriod: StateFlow<PrayerPeriod> = _currentPeriod.asStateFlow()

    private val _nextPrayerName = MutableStateFlow("Öğle")
    val nextPrayerName: StateFlow<String> = _nextPrayerName.asStateFlow()

    private val _nextPrayerTime = MutableStateFlow("13:00")
    val nextPrayerTime: StateFlow<String> = _nextPrayerTime.asStateFlow()

    private val _remainingSeconds = MutableStateFlow(0L)
    val remainingSeconds: StateFlow<Long> = _remainingSeconds.asStateFlow()

    private val _countdownProgress = MutableStateFlow(0f)
    val countdownProgress: StateFlow<Float> = _countdownProgress.asStateFlow()

    private val _isIgnoringBattery = MutableStateFlow(checkBatteryOptimization())
    val isIgnoringBattery: StateFlow<Boolean> = _isIgnoringBattery.asStateFlow()

    init {
        // Initial setup: migrate legacy IDs & legacy raw/fake adhan sound settings, check 7-day freshness
        viewModelScope.launch {
            try {
                val currentSettings = repository.getSettings()
                val defaultNotifUri = com.example.data.local.AdhanAudioCatalog.getDefaultNotificationUri(context)?.toString()
                val legacyRawUri = com.example.data.local.AdhanAudioCatalog.getLegacyRawUriString(context)
                val migratedSettings = com.example.data.local.AdhanAudioCatalog.migrateLegacySoundSettings(
                    settings = currentSettings,
                    defaultNotificationUri = defaultNotifUri,
                    legacyRawUri = legacyRawUri
                )
                if (migratedSettings != currentSettings) {
                    repository.updateSettings(migratedSettings)
                    NotificationHelper.updateNotificationChannelsForNewSound(context, defaultNotifUri)
                    listOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı").forEach { name ->
                        val mode = migratedSettings.getModeForPrayer(name)
                        val uri = NotificationHelper.parseSoundUri(context, migratedSettings.getSoundUriForPrayer(name))
                        NotificationHelper.ensurePrayerChannelCreated(context, name, mode, uri)
                    }
                }
            } catch (e: Exception) {
                Log.w("PrayerViewModel", "Legacy sound settings migration failed safely", e)
            }

            try {
                val result = repository.refreshLocationAndTimes(hasLocationPermission = false)
                if (result.needsDistrictSelection) {
                    openDistrictPickerForCity(result.suggestedCity)
                }
                rescheduleAlarms()
            } catch (e: Exception) {
                Log.e("PrayerViewModel", "Initial refresh failed safely", e)
            }
        }

        // Live countdown timer loop ticking every second
        viewModelScope.launch {
            while (isActive) {
                calculateNextPrayerCountdown()
                delay(1000L)
            }
        }
    }

    fun checkBatteryOptimization(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        } else {
            true
        }
    }

    fun requestIgnoreBatteryOptimization(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            }
        }
    }

    fun refreshLocation(hasPermission: Boolean, forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = repository.refreshLocationAndTimes(hasPermission, forceRefresh = forceRefresh)
                _geocoderFailed.value = result.geocoderFailed
                if (result.needsDistrictSelection) {
                    openDistrictPickerForCity(result.suggestedCity)
                }
                rescheduleAlarms()

                // Namaz vakitleri için konum alındığında, bulunduğu şehirdeki tüm gerçek camileri otomatik olarak ekle
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        mosqueRepository.autoImportCityMosques(
                            city = result.city,
                            district = result.district,
                            userLat = result.latitude,
                            userLon = result.longitude
                        )
                    } catch (e: Exception) {
                        Log.e("PrayerViewModel", "Şehir camileri otomatik eklenirken hata", e)
                    }
                }
            } catch (e: Exception) {
                Log.e("PrayerViewModel", "Location/times refresh failed safely", e)
            } finally {
                _isLoading.value = false
                _isIgnoringBattery.value = checkBatteryOptimization()
            }
        }
    }

    fun openDistrictPicker() {
        _showDistrictPicker.value = true
        loadDiyanetCities()
    }

    private fun openDistrictPickerForCity(suggestedCity: DiyanetSehir?) {
        _showDistrictPicker.value = true
        if (suggestedCity != null) {
            selectDiyanetCity(suggestedCity)
        }
        loadDiyanetCities()
    }

    fun closeDistrictPicker() {
        _showDistrictPicker.value = false
    }

    fun dismissGeocoderAlert() {
        _geocoderFailed.value = false
    }

    fun clearDiyanetSuccessMessage() {
        _diyanetSuccessMessage.value = null
    }

    fun loadDiyanetCities() {
        viewModelScope.launch {
            if (_diyanetCities.value.isEmpty()) {
                _isDiyanetDataLoading.value = true
                val cities = repository.fetchDiyanetCities()
                _diyanetCities.value = cities
                // Set default city to Istanbul if none selected (exact normalized match)
                if (_selectedDiyanetCity.value == null) {
                    val defaultCity = cities.firstOrNull {
                        DiyanetLocationCatalog.normalizeName(it.sehirAdi) == "ISTANBUL"
                    } ?: cities.firstOrNull()
                    if (defaultCity != null) {
                        selectDiyanetCity(defaultCity)
                    }
                }
                _isDiyanetDataLoading.value = false
            }
        }
    }

    fun selectDiyanetCity(city: DiyanetSehir) {
        _selectedDiyanetCity.value = city
        _selectedDiyanetDistrict.value = null
        viewModelScope.launch {
            _isDiyanetDataLoading.value = true
            val districts = repository.fetchDiyanetDistricts(city.sehirID, city.sehirAdi)
            _diyanetDistricts.value = districts
            _isDiyanetDataLoading.value = false
        }
    }

    fun selectDiyanetDistrict(city: DiyanetSehir, district: DiyanetIlce) {
        if (district.ilceID.isBlank()) {
            Log.w("PrayerViewModel", "Refusing to select district with blank Diyanet ID: ${district.ilceAdi}")
            return
        }
        _selectedDiyanetDistrict.value = district
        viewModelScope.launch {
            _isDiyanetDataLoading.value = true
            val res = repository.loadPrayerTimesByDiyanetId(
                diyanetId = district.ilceID,
                city = city.sehirAdi,
                district = district.ilceAdi,
                markVerified = true,
                persistSettingsOnFailure = false
            )
            rescheduleAlarms()
            _isDiyanetDataLoading.value = false
            _geocoderFailed.value = false
            _showDistrictPicker.value = false
            if (res.isSuccess && !repository.lastRemoteFetchFailed.value) {
                _diyanetSuccessMessage.value = "${city.sehirAdi} - ${district.ilceAdi} (Diyanet ID: ${district.ilceID}) vakitleri başarıyla kaydedildi."
            }

            // Seçilen şehir ve ilçe camilerini otomatik bul ve ekle
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    mosqueRepository.autoImportCityMosques(
                        city = city.sehirAdi,
                        district = district.ilceAdi
                    )
                } catch (e: Exception) {
                    Log.e("PrayerViewModel", "Seçilen şehir camileri eklenirken hata", e)
                }
            }
        }
    }

    fun setManualCity(cityName: String, districtName: String, lat: Double, lng: Double) {
        viewModelScope.launch {
            _isLoading.value = true
            when (val resolution = repository.resolveDiyanetDistrict(cityName, districtName)) {
                is DiyanetResolutionResult.Resolved -> {
                    repository.loadPrayerTimesByDiyanetId(
                        diyanetId = resolution.district.ilceID,
                        city = resolution.city.sehirAdi,
                        district = resolution.district.ilceAdi,
                        latitude = lat,
                        longitude = lng,
                        markVerified = true
                    )
                    rescheduleAlarms()
                }
                is DiyanetResolutionResult.DistrictNotFound -> {
                    openDistrictPickerForCity(resolution.city)
                }
                DiyanetResolutionResult.Unresolved -> {
                    openDistrictPicker()
                }
            }
            _isLoading.value = false

            // Şehir camilerini otomatik bul ve ekle
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    mosqueRepository.autoImportCityMosques(
                        city = cityName,
                        district = districtName,
                        userLat = lat,
                        userLon = lng
                    )
                } catch (e: Exception) {
                    Log.e("PrayerViewModel", "Manuel şehir camileri eklenirken hata", e)
                }
            }
        }
    }

    fun toggleDayForPrayer(prayerName: String, dayNumber: Int) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val currentDaysRaw = when (prayerName) {
                "İmsak" -> current.fajrDays
                "Güneş" -> current.sunriseDays
                "Öğle" -> current.dhuhrDays
                "İkindi" -> current.asrDays
                "Akşam" -> current.maghribDays
                "Yatsı" -> current.ishaDays
                else -> current.fajrDays
            }

            val currentDays = currentDaysRaw.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .toMutableSet()

            if (currentDays.contains(dayNumber)) {
                currentDays.remove(dayNumber)
            } else {
                currentDays.add(dayNumber)
            }

            val newDaysStr = currentDays.sorted().joinToString(",")
            val updated = when (prayerName) {
                "İmsak" -> current.copy(fajrDays = newDaysStr)
                "Güneş" -> current.copy(sunriseDays = newDaysStr)
                "Öğle" -> current.copy(dhuhrDays = newDaysStr)
                "İkindi" -> current.copy(asrDays = newDaysStr)
                "Akşam" -> current.copy(maghribDays = newDaysStr)
                "Yatsı" -> current.copy(ishaDays = newDaysStr)
                else -> current
            }
            repository.updateSettings(updated)
            rescheduleAlarms()
        }
    }

    fun toggleDayOfWeek(dayNumber: Int) { // 1=Mon, 2=Tue... 7=Sun (legacy fallback)
        viewModelScope.launch {
            val current = alarmSettings.value
            val currentDays = current.enabledDays.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .toMutableSet()

            if (currentDays.contains(dayNumber)) {
                currentDays.remove(dayNumber)
            } else {
                currentDays.add(dayNumber)
            }

            val newDaysStr = currentDays.sorted().joinToString(",")
            val updated = current.copy(enabledDays = newDaysStr)
            repository.updateSettings(updated)
            rescheduleAlarms()
        }
    }

    fun togglePrayerNotification(prayerName: String) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = when (prayerName) {
                "İmsak" -> current.copy(fajrEnabled = !current.fajrEnabled)
                "Güneş" -> current.copy(sunriseEnabled = !current.sunriseEnabled)
                "Öğle" -> current.copy(dhuhrEnabled = !current.dhuhrEnabled)
                "İkindi" -> current.copy(asrEnabled = !current.asrEnabled)
                "Akşam" -> current.copy(maghribEnabled = !current.maghribEnabled)
                "Yatsı" -> current.copy(ishaEnabled = !current.ishaEnabled)
                else -> current
            }
            repository.updateSettings(updated)
            rescheduleAlarms()
        }
    }

    fun updatePrayerAlarmSettings(
        prayerName: String,
        exactEnabled: Boolean,
        days: String,
        earlyEnabled: Boolean,
        offsetMinutes: Int
    ) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = when (prayerName) {
                "İmsak" -> current.copy(
                    fajrEnabled = exactEnabled,
                    fajrDays = days,
                    fajrEarlyEnabled = earlyEnabled,
                    fajrOffsetMinutes = offsetMinutes
                )
                "Güneş" -> current.copy(
                    sunriseEnabled = exactEnabled,
                    sunriseDays = days,
                    sunriseEarlyEnabled = earlyEnabled,
                    sunriseOffsetMinutes = offsetMinutes
                )
                "Öğle" -> current.copy(
                    dhuhrEnabled = exactEnabled,
                    dhuhrDays = days,
                    dhuhrEarlyEnabled = earlyEnabled,
                    dhuhrOffsetMinutes = offsetMinutes
                )
                "İkindi" -> current.copy(
                    asrEnabled = exactEnabled,
                    asrDays = days,
                    asrEarlyEnabled = earlyEnabled,
                    asrOffsetMinutes = offsetMinutes
                )
                "Akşam" -> current.copy(
                    maghribEnabled = exactEnabled,
                    maghribDays = days,
                    maghribEarlyEnabled = earlyEnabled,
                    maghribOffsetMinutes = offsetMinutes
                )
                "Yatsı" -> current.copy(
                    ishaEnabled = exactEnabled,
                    ishaDays = days,
                    ishaEarlyEnabled = earlyEnabled,
                    ishaOffsetMinutes = offsetMinutes
                )
                else -> current
            }
            repository.updateSettings(updated)
            rescheduleAlarms()
        }
    }

    fun setPrayerOffsetMinutes(prayerName: String, offsetMinutes: Int) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = when (prayerName) {
                "İmsak" -> current.copy(fajrOffsetMinutes = offsetMinutes)
                "Güneş" -> current.copy(sunriseOffsetMinutes = offsetMinutes)
                "Öğle" -> current.copy(dhuhrOffsetMinutes = offsetMinutes)
                "İkindi" -> current.copy(asrOffsetMinutes = offsetMinutes)
                "Akşam" -> current.copy(maghribOffsetMinutes = offsetMinutes)
                "Yatsı" -> current.copy(ishaOffsetMinutes = offsetMinutes)
                else -> current
            }
            repository.updateSettings(updated)
            rescheduleAlarms()
        }
    }

    fun toggleAggressiveFajrAlarm() {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = current.copy(aggressiveFajrAlarmEnabled = !current.aggressiveFajrAlarmEnabled)
            repository.updateSettings(updated)
            rescheduleAlarms()
        }
    }

    fun setAggressiveFajrMinutes(minutes: Int) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = current.copy(aggressiveFajrMinutesBeforeSunrise = minutes)
            repository.updateSettings(updated)
            rescheduleAlarms()
        }
    }

    fun setSelectedSound(uri: String, title: String) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = current.copy(selectedSoundUri = uri, selectedSoundTitle = title)
            repository.updateSettings(updated)

            // Android'de kanal sesi sonradan değiştirilemediği için kanalı silip yeni ses URI'si ile baştan oluştur
            NotificationHelper.updateNotificationChannelsForNewSound(context, uri)

            // Eğer Foreground Service aktifse servis kanalını da güncelle
            if (updated.foregroundServiceEnabled) {
                try {
                    val serviceIntent = Intent(context, PrayerForegroundService::class.java).apply {
                        action = PrayerForegroundService.ACTION_UPDATE_SOUND
                        putExtra("sound_uri", uri)
                    }
                    context.startService(serviceIntent)
                } catch (e: Exception) {
                    // Ignore service intent failure
                }
            }
        }
    }

    fun setPrayerSoundMode(prayerName: String, mode: String) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = when (prayerName.trim()) {
                "İmsak", "Fajr", "Sabah" -> current.copy(fajrMode = mode)
                "Güneş", "Sunrise" -> current.copy(sunriseMode = mode)
                "Öğle", "Dhuhr" -> current.copy(dhuhrMode = mode)
                "İkindi", "Asr" -> current.copy(asrMode = mode)
                "Akşam", "Maghrib" -> current.copy(maghribMode = mode)
                "Yatsı", "Isha" -> current.copy(ishaMode = mode)
                else -> current
            }
            repository.updateSettings(updated)
            val soundUri = NotificationHelper.parseSoundUri(context, updated.getSoundUriForPrayer(prayerName))
            NotificationHelper.ensurePrayerChannelCreated(context, prayerName, mode, soundUri)
            rescheduleAlarms()
        }
    }

    fun setPrayerSound(prayerName: String, uri: String, title: String) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = when (prayerName.trim()) {
                "İmsak", "Fajr", "Sabah" -> current.copy(fajrSoundUri = uri, fajrSoundTitle = title)
                "Güneş", "Sunrise" -> current.copy(sunriseSoundUri = uri, sunriseSoundTitle = title)
                "Öğle", "Dhuhr" -> current.copy(dhuhrSoundUri = uri, dhuhrSoundTitle = title)
                "İkindi", "Asr" -> current.copy(asrSoundUri = uri, asrSoundTitle = title)
                "Akşam", "Maghrib" -> current.copy(maghribSoundUri = uri, maghribSoundTitle = title)
                "Yatsı", "Isha" -> current.copy(ishaSoundUri = uri, ishaSoundTitle = title)
                else -> current.copy(selectedSoundUri = uri, selectedSoundTitle = title)
            }
            repository.updateSettings(updated)
            val soundUri = NotificationHelper.parseSoundUri(context, uri)
            NotificationHelper.ensurePrayerChannelCreated(context, prayerName, updated.getModeForPrayer(prayerName), soundUri)
            rescheduleAlarms()
        }
    }

    fun setAllPrayersMode(mode: String) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = current.copy(
                fajrMode = mode,
                sunriseMode = mode,
                dhuhrMode = mode,
                asrMode = mode,
                maghribMode = mode,
                ishaMode = mode
            )
            repository.updateSettings(updated)
            listOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı").forEach { name ->
                val soundUri = NotificationHelper.parseSoundUri(context, updated.getSoundUriForPrayer(name))
                NotificationHelper.ensurePrayerChannelCreated(context, name, mode, soundUri)
            }
            rescheduleAlarms()
        }
    }

    fun togglePrayerEnabled(prayerName: String, enabled: Boolean) {
        viewModelScope.launch {
            val current = alarmSettings.value
            val updated = when (prayerName.trim()) {
                "İmsak", "Fajr", "Sabah" -> current.copy(fajrEnabled = enabled)
                "Güneş", "Sunrise" -> current.copy(sunriseEnabled = enabled)
                "Öğle", "Dhuhr" -> current.copy(dhuhrEnabled = enabled)
                "İkindi", "Asr" -> current.copy(asrEnabled = enabled)
                "Akşam", "Maghrib" -> current.copy(maghribEnabled = enabled)
                "Yatsı", "Isha" -> current.copy(ishaEnabled = enabled)
                else -> current
            }
            repository.updateSettings(updated)
            rescheduleAlarms()
        }
    }

    fun testPrayerNotification(context: Context, prayerName: String = "İkindi") {
        viewModelScope.launch {
            val current = alarmSettings.value
            val mode = current.getModeForPrayer(prayerName)
            val soundUri = NotificationHelper.parseSoundUri(context, current.getSoundUriForPrayer(prayerName))
            val channelId = NotificationHelper.ensurePrayerChannelCreated(context, prayerName, mode, soundUri)
            NotificationHelper.triggerTestNotificationWithDelay(
                context = context,
                delayMillis = 1500L,
                prayerName = prayerName,
                mode = mode,
                soundUri = soundUri,
                channelId = channelId
            )
        }
    }

    fun toggleForegroundService() {
        viewModelScope.launch {
            val current = alarmSettings.value
            val newState = !current.foregroundServiceEnabled
            val updated = current.copy(foregroundServiceEnabled = newState)
            repository.updateSettings(updated)

            val serviceIntent = Intent(context, PrayerForegroundService::class.java)
            try {
                if (newState) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        ContextCompat.startForegroundService(context, serviceIntent)
                    } else {
                        context.startService(serviceIntent)
                    }
                } else {
                    serviceIntent.action = PrayerForegroundService.ACTION_STOP
                    context.startService(serviceIntent)
                }
            } catch (e: Exception) {
                Log.w("PrayerViewModel", "Unable to toggle foreground service", e)
            }
        }
    }

    fun testStandardNotification(context: Context) {
        android.widget.Toast.makeText(
            context,
            "Bildirim 3 saniye sonra gönderilecek. Ana ekrana dönüp bildirimin yukarıdan düşüşünü izleyebilirsiniz.",
            android.widget.Toast.LENGTH_LONG
        ).show()

        viewModelScope.launch(Dispatchers.IO) {
            NotificationHelper.triggerTestNotificationWithDelay(context, 3000L)
        }
    }

    fun testAggressiveAlarm(context: Context) {
        android.widget.Toast.makeText(
            context,
            "Agresif Alarm 5 saniye sonrasına kuruldu! Ekranınızı hemen kilitleyip uyanmasını test edebilirsiniz.",
            android.widget.Toast.LENGTH_LONG
        ).show()

        NotificationHelper.scheduleTestAggressiveAlarm(context, 5)
    }

    fun triggerTestAlarm(context: Context) {
        testAggressiveAlarm(context)
    }

    private suspend fun rescheduleAlarms() = withContext(Dispatchers.IO) {
        try {
            val today = repository.getTodayEntity() ?: return@withContext
            val settings = repository.getSettings()
            val daysMap = AppDatabase.getInstance(context).prayerDao().getAllDays().associateBy { it.date }
            AlarmScheduler.scheduleAllAlarms(context, today, settings, daysMap)
            com.example.geofence.PrayerTimeSilenceManager.scheduleAllAlarms(context)
            PrayerWidgetProvider.updateAllWidgets(context)
        } catch (e: Exception) {
            Log.e("PrayerViewModel", "Failed to reschedule alarms safely", e)
        }
    }

    private fun calculateNextPrayerCountdown() {
        val today = todayPrayer.value ?: return
        val now = Calendar.getInstance()
        val currentSeconds = now.get(Calendar.HOUR_OF_DAY) * 3600 +
                now.get(Calendar.MINUTE) * 60 +
                now.get(Calendar.SECOND)

        val fajrSec = timeToSeconds(today.fajr)
        val sunriseSec = timeToSeconds(today.sunrise)
        val dhuhrSec = timeToSeconds(today.dhuhr)
        val asrSec = timeToSeconds(today.asr)
        val maghribSec = timeToSeconds(today.maghrib)
        val ishaSec = timeToSeconds(today.isha)

        when {
            currentSeconds < fajrSec -> {
                _currentPeriod.value = PrayerPeriod.ISHA
                _nextPrayerName.value = "İmsak"
                _nextPrayerTime.value = today.fajr
                _remainingSeconds.value = (fajrSec - currentSeconds).toLong()
                _countdownProgress.value = 1f - (_remainingSeconds.value.toFloat() / (fajrSec + (86400 - ishaSec)))
            }
            currentSeconds < sunriseSec -> {
                _currentPeriod.value = PrayerPeriod.FAJR
                _nextPrayerName.value = "Güneş"
                _nextPrayerTime.value = today.sunrise
                _remainingSeconds.value = (sunriseSec - currentSeconds).toLong()
                _countdownProgress.value = 1f - (_remainingSeconds.value.toFloat() / (sunriseSec - fajrSec).coerceAtLeast(1))
            }
            currentSeconds < dhuhrSec -> {
                _currentPeriod.value = PrayerPeriod.SUNRISE
                _nextPrayerName.value = "Öğle"
                _nextPrayerTime.value = today.dhuhr
                _remainingSeconds.value = (dhuhrSec - currentSeconds).toLong()
                _countdownProgress.value = 1f - (_remainingSeconds.value.toFloat() / (dhuhrSec - sunriseSec).coerceAtLeast(1))
            }
            currentSeconds < asrSec -> {
                _currentPeriod.value = PrayerPeriod.DHUHR
                _nextPrayerName.value = "İkindi"
                _nextPrayerTime.value = today.asr
                _remainingSeconds.value = (asrSec - currentSeconds).toLong()
                _countdownProgress.value = 1f - (_remainingSeconds.value.toFloat() / (asrSec - dhuhrSec).coerceAtLeast(1))
            }
            currentSeconds < maghribSec -> {
                _currentPeriod.value = PrayerPeriod.ASR
                _nextPrayerName.value = "Akşam"
                _nextPrayerTime.value = today.maghrib
                _remainingSeconds.value = (maghribSec - currentSeconds).toLong()
                _countdownProgress.value = 1f - (_remainingSeconds.value.toFloat() / (maghribSec - asrSec).coerceAtLeast(1))
            }
            currentSeconds < ishaSec -> {
                _currentPeriod.value = PrayerPeriod.MAGHRIB
                _nextPrayerName.value = "Yatsı"
                _nextPrayerTime.value = today.isha
                _remainingSeconds.value = (ishaSec - currentSeconds).toLong()
                _countdownProgress.value = 1f - (_remainingSeconds.value.toFloat() / (ishaSec - maghribSec).coerceAtLeast(1))
            }
            else -> {
                _currentPeriod.value = PrayerPeriod.ISHA
                _nextPrayerName.value = "İmsak (Yarın)"
                _nextPrayerTime.value = today.fajr
                val secUntilMidnight = 86400 - currentSeconds
                _remainingSeconds.value = (secUntilMidnight + fajrSec).toLong()
                _countdownProgress.value = 1f - (_remainingSeconds.value.toFloat() / (secUntilMidnight + fajrSec).coerceAtLeast(1))
            }
        }
    }

    private fun timeToSeconds(timeStr: String): Int {
        return try {
            val parts = timeStr.split(":")
            parts[0].toInt() * 3600 + parts[1].toInt() * 60
        } catch (e: Exception) {
            0
        }
    }
}
