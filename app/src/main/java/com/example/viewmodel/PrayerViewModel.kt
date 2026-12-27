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
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale

enum class PrayerPeriod {
    FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA
}

class PrayerViewModel(application: Application) : AndroidViewModel(application) {

    internal data class CountdownResult(
        val period: PrayerPeriod,
        val nextPrayerName: String,
        val nextPrayerTime: String,
        val remainingSeconds: Long,
        val progress: Float
    )

    companion object {
        private const val SECONDS_IN_DAY = 86400

        internal fun computeCountdownState(
            today: PrayerDayEntity,
            tomorrow: PrayerDayEntity?,
            currentSeconds: Int
        ): CountdownResult {
            val fajrSec = parseTimeToSeconds(today.fajr)
            val sunriseSec = parseTimeToSeconds(today.sunrise)
            val dhuhrSec = parseTimeToSeconds(today.dhuhr)
            val asrSec = parseTimeToSeconds(today.asr)
            val maghribSec = parseTimeToSeconds(today.maghrib)
            val ishaSec = parseTimeToSeconds(today.isha)

            return when {
                currentSeconds < fajrSec -> {
                    val remaining = (fajrSec - currentSeconds).toLong().coerceAtLeast(0L)
                    val span = (fajrSec + (SECONDS_IN_DAY - ishaSec)).coerceAtLeast(1)
                    CountdownResult(
                        period = PrayerPeriod.ISHA,
                        nextPrayerName = "İmsak",
                        nextPrayerTime = today.fajr,
                        remainingSeconds = remaining,
                        progress = (1f - remaining.toFloat() / span.toFloat()).coerceIn(0f, 1f)
                    )
                }
                currentSeconds < sunriseSec -> {
                    val remaining = (sunriseSec - currentSeconds).toLong().coerceAtLeast(0L)
                    val span = (sunriseSec - fajrSec).coerceAtLeast(1)
                    CountdownResult(
                        period = PrayerPeriod.FAJR,
                        nextPrayerName = "Güneş",
                        nextPrayerTime = today.sunrise,
                        remainingSeconds = remaining,
                        progress = (1f - remaining.toFloat() / span.toFloat()).coerceIn(0f, 1f)
                    )
                }
                currentSeconds < dhuhrSec -> {
                    val remaining = (dhuhrSec - currentSeconds).toLong().coerceAtLeast(0L)
                    val span = (dhuhrSec - sunriseSec).coerceAtLeast(1)
                    CountdownResult(
                        period = PrayerPeriod.SUNRISE,
                        nextPrayerName = "Öğle",
                        nextPrayerTime = today.dhuhr,
                        remainingSeconds = remaining,
                        progress = (1f - remaining.toFloat() / span.toFloat()).coerceIn(0f, 1f)
                    )
                }
                currentSeconds < asrSec -> {
                    val remaining = (asrSec - currentSeconds).toLong().coerceAtLeast(0L)
                    val span = (asrSec - dhuhrSec).coerceAtLeast(1)
                    CountdownResult(
                        period = PrayerPeriod.DHUHR,
                        nextPrayerName = "İkindi",
                        nextPrayerTime = today.asr,
                        remainingSeconds = remaining,
                        progress = (1f - remaining.toFloat() / span.toFloat()).coerceIn(0f, 1f)
                    )
                }
                currentSeconds < maghribSec -> {
                    val remaining = (maghribSec - currentSeconds).toLong().coerceAtLeast(0L)
                    val span = (maghribSec - asrSec).coerceAtLeast(1)
                    CountdownResult(
                        period = PrayerPeriod.ASR,
                        nextPrayerName = "Akşam",
                        nextPrayerTime = today.maghrib,
                        remainingSeconds = remaining,
                        progress = (1f - remaining.toFloat() / span.toFloat()).coerceIn(0f, 1f)
                    )
                }
                currentSeconds < ishaSec -> {
                    val remaining = (ishaSec - currentSeconds).toLong().coerceAtLeast(0L)
                    val span = (ishaSec - maghribSec).coerceAtLeast(1)
                    CountdownResult(
                        period = PrayerPeriod.MAGHRIB,
                        nextPrayerName = "Yatsı",
                        nextPrayerTime = today.isha,
                        remainingSeconds = remaining,
                        progress = (1f - remaining.toFloat() / span.toFloat()).coerceIn(0f, 1f)
                    )
                }
                else -> {
                    val nextFajrTime = tomorrow?.fajr ?: today.fajr
                    val nextFajrSec = parseTimeToSeconds(nextFajrTime)
                    val remaining = ((SECONDS_IN_DAY - currentSeconds) + nextFajrSec).toLong().coerceAtLeast(0L)
                    val totalSpan = ((SECONDS_IN_DAY - ishaSec) + nextFajrSec).coerceAtLeast(1)
                    CountdownResult(
                        period = PrayerPeriod.ISHA,
                        nextPrayerName = "İmsak (Yarın)",
                        nextPrayerTime = nextFajrTime,
                        remainingSeconds = remaining,
                        progress = (1f - remaining.toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)
                    )
                }
            }
        }

        internal fun parseTimeToSeconds(timeStr: String): Int {
            return try {
                val parts = timeStr.split(":")
                parts[0].toInt() * 3600 + parts[1].toInt() * 60
            } catch (_: Exception) {
                0
            }
        }
    }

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
                val defaultNotifUri = com.example.data.local.AdhanAudioCatalog.getDefaultNotificationUri(context)?.toString()
                val legacyRawUri = com.example.data.local.AdhanAudioCatalog.getLegacyRawUriString(context)
                var migratedSettings: AlarmSettingsEntity? = null
                repository.mutateSettings { currentSettings ->
                    val migrated = com.example.data.local.AdhanAudioCatalog.migrateLegacySoundSettings(
                        settings = currentSettings,
                        defaultNotificationUri = defaultNotifUri,
                        legacyRawUri = legacyRawUri
                    )
                    if (migrated != currentSettings) {
                        migratedSettings = migrated
                    }
                    migrated
                }
                migratedSettings?.let { migrated ->
                    NotificationHelper.updateNotificationChannelsForNewSound(context, defaultNotifUri)
                    listOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı").forEach { name ->
                        val mode = migrated.getModeForPrayer(name)
                        val uri = NotificationHelper.parseSoundUri(context, migrated.getSoundUriForPrayer(name))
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
            repository.mutateSettings { current ->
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
                when (prayerName) {
                    "İmsak" -> current.copy(fajrDays = newDaysStr)
                    "Güneş" -> current.copy(sunriseDays = newDaysStr)
                    "Öğle" -> current.copy(dhuhrDays = newDaysStr)
                    "İkindi" -> current.copy(asrDays = newDaysStr)
                    "Akşam" -> current.copy(maghribDays = newDaysStr)
                    "Yatsı" -> current.copy(ishaDays = newDaysStr)
                    else -> current
                }
            }
            rescheduleAlarms()
        }
    }

    fun toggleDayOfWeek(dayNumber: Int) { // 1=Mon, 2=Tue... 7=Sun (legacy fallback)
        viewModelScope.launch {
            repository.mutateSettings { current ->
                val currentDays = current.enabledDays.split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
                    .toMutableSet()

                if (currentDays.contains(dayNumber)) {
                    currentDays.remove(dayNumber)
                } else {
                    currentDays.add(dayNumber)
                }

                val newDaysStr = currentDays.sorted().joinToString(",")
                current.copy(enabledDays = newDaysStr)
            }
            rescheduleAlarms()
        }
    }

    fun togglePrayerNotification(prayerName: String) {
        viewModelScope.launch {
            repository.mutateSettings { current ->
                when (prayerName) {
                    "İmsak" -> current.copy(fajrEnabled = !current.fajrEnabled)
                    "Güneş" -> current.copy(sunriseEnabled = !current.sunriseEnabled)
                    "Öğle" -> current.copy(dhuhrEnabled = !current.dhuhrEnabled)
                    "İkindi" -> current.copy(asrEnabled = !current.asrEnabled)
                    "Akşam" -> current.copy(maghribEnabled = !current.maghribEnabled)
                    "Yatsı" -> current.copy(ishaEnabled = !current.ishaEnabled)
                    else -> current
                }
            }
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
            repository.mutateSettings { current ->
                when (prayerName) {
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
            }
            rescheduleAlarms()
        }
    }

    fun setPrayerOffsetMinutes(prayerName: String, offsetMinutes: Int) {
        viewModelScope.launch {
            repository.mutateSettings { current ->
                when (prayerName) {
                    "İmsak" -> current.copy(fajrOffsetMinutes = offsetMinutes)
                    "Güneş" -> current.copy(sunriseOffsetMinutes = offsetMinutes)
                    "Öğle" -> current.copy(dhuhrOffsetMinutes = offsetMinutes)
                    "İkindi" -> current.copy(asrOffsetMinutes = offsetMinutes)
                    "Akşam" -> current.copy(maghribOffsetMinutes = offsetMinutes)
                    "Yatsı" -> current.copy(ishaOffsetMinutes = offsetMinutes)
                    else -> current
                }
            }
            rescheduleAlarms()
        }
    }

    fun toggleAggressiveFajrAlarm() {
        viewModelScope.launch {
            repository.mutateSettings { current ->
                current.copy(aggressiveFajrAlarmEnabled = !current.aggressiveFajrAlarmEnabled)
            }
            rescheduleAlarms()
        }
    }

    fun setAggressiveFajrMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.mutateSettings { current ->
                current.copy(aggressiveFajrMinutesBeforeSunrise = minutes)
            }
            rescheduleAlarms()
        }
    }

    fun setSelectedSound(uri: String, title: String) {
        viewModelScope.launch {
            val updated = repository.mutateSettings { current ->
                current.copy(selectedSoundUri = uri, selectedSoundTitle = title)
            }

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
            val updated = repository.mutateSettings { current ->
                when (prayerName.trim()) {
                    "İmsak", "Fajr", "Sabah" -> current.copy(fajrMode = mode)
                    "Güneş", "Sunrise" -> current.copy(sunriseMode = mode)
                    "Öğle", "Dhuhr" -> current.copy(dhuhrMode = mode)
                    "İkindi", "Asr" -> current.copy(asrMode = mode)
                    "Akşam", "Maghrib" -> current.copy(maghribMode = mode)
                    "Yatsı", "Isha" -> current.copy(ishaMode = mode)
                    else -> current
                }
            }
            val soundUri = NotificationHelper.parseSoundUri(context, updated.getSoundUriForPrayer(prayerName))
            NotificationHelper.ensurePrayerChannelCreated(context, prayerName, mode, soundUri)
            rescheduleAlarms()
        }
    }

    fun setPrayerSound(prayerName: String, uri: String, title: String) {
        viewModelScope.launch {
            val updated = repository.mutateSettings { current ->
                when (prayerName.trim()) {
                    "İmsak", "Fajr", "Sabah" -> current.copy(fajrSoundUri = uri, fajrSoundTitle = title)
                    "Güneş", "Sunrise" -> current.copy(sunriseSoundUri = uri, sunriseSoundTitle = title)
                    "Öğle", "Dhuhr" -> current.copy(dhuhrSoundUri = uri, dhuhrSoundTitle = title)
                    "İkindi", "Asr" -> current.copy(asrSoundUri = uri, asrSoundTitle = title)
                    "Akşam", "Maghrib" -> current.copy(maghribSoundUri = uri, maghribSoundTitle = title)
                    "Yatsı", "Isha" -> current.copy(ishaSoundUri = uri, ishaSoundTitle = title)
                    else -> current.copy(selectedSoundUri = uri, selectedSoundTitle = title)
                }
            }
            val soundUri = NotificationHelper.parseSoundUri(context, uri)
            NotificationHelper.ensurePrayerChannelCreated(context, prayerName, updated.getModeForPrayer(prayerName), soundUri)
            rescheduleAlarms()
        }
    }

    fun setAllPrayersMode(mode: String) {
        viewModelScope.launch {
            val updated = repository.mutateSettings { current ->
                current.copy(
                    fajrMode = mode,
                    sunriseMode = mode,
                    dhuhrMode = mode,
                    asrMode = mode,
                    maghribMode = mode,
                    ishaMode = mode
                )
            }
            listOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı").forEach { name ->
                val soundUri = NotificationHelper.parseSoundUri(context, updated.getSoundUriForPrayer(name))
                NotificationHelper.ensurePrayerChannelCreated(context, name, mode, soundUri)
            }
            rescheduleAlarms()
        }
    }

    fun togglePrayerEnabled(prayerName: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.mutateSettings { current ->
                when (prayerName.trim()) {
                    "İmsak", "Fajr", "Sabah" -> current.copy(fajrEnabled = enabled)
                    "Güneş", "Sunrise" -> current.copy(sunriseEnabled = enabled)
                    "Öğle", "Dhuhr" -> current.copy(dhuhrEnabled = enabled)
                    "İkindi", "Asr" -> current.copy(asrEnabled = enabled)
                    "Akşam", "Maghrib" -> current.copy(maghribEnabled = enabled)
                    "Yatsı", "Isha" -> current.copy(ishaEnabled = enabled)
                    else -> current
                }
            }
            rescheduleAlarms()
        }
    }

    fun testPrayerNotification(context: Context, prayerName: String = "İkindi") {
        viewModelScope.launch {
            val current = repository.getSettings()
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
            val updated = repository.mutateSettings { current ->
                current.copy(foregroundServiceEnabled = !current.foregroundServiceEnabled)
            }
            val newState = updated.foregroundServiceEnabled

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
            "Test alarmı 10 saniye sonrasına kuruldu! Ekranı kilitleyip otomatik açıldığını test edebilirsiniz.",
            android.widget.Toast.LENGTH_LONG
        ).show()

        NotificationHelper.scheduleTestAggressiveAlarm(context, 10)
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
            com.example.alarm.SpecialReminderScheduler.scheduleAll(context)
            com.example.alarm.DayTimelineReminderScheduler.rescheduleAll(context)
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

        val tomorrowIso = runCatching {
            LocalDate.parse(today.date).plusDays(1).toString()
        }.getOrNull()
        val tomorrow = tomorrowIso?.let { iso ->
            upcomingDays.value.firstOrNull { it.date == iso }
        }

        val result = computeCountdownState(
            today = today,
            tomorrow = tomorrow,
            currentSeconds = currentSeconds
        )
        _currentPeriod.value = result.period
        _nextPrayerName.value = result.nextPrayerName
        _nextPrayerTime.value = result.nextPrayerTime
        _remainingSeconds.value = result.remainingSeconds
        _countdownProgress.value = result.progress
    }
}
