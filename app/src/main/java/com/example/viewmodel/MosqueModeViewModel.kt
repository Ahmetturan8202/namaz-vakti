package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.MosqueEntity
import com.example.data.remote.MosqueSearchResult
import com.example.data.repository.MosqueRepository
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.PrayerTimeSilenceConfig
import com.example.geofence.PrayerTimeSilenceManager
import com.example.geofence.SilencePrayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Modern, safe ViewModel for Mosque Mode.
 * Rule 1: Real Mosque discovery using Overpass API (OpenStreetMap) and Geocoder/Nominatim.
 * Rule 2: Zero mock data and zero coordinate exposure to user.
 * Rule 3: Single-click add to Room DB and Geofence.
 */
class MosqueModeViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val mosqueRepository: MosqueRepository = MosqueRepository(application)
    private val database: AppDatabase = AppDatabase.getInstance(application)

    val allMosques: StateFlow<List<MosqueEntity>> = mosqueRepository.allMosquesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _settings = MutableStateFlow<AlarmSettingsEntity?>(null)
    val settings: StateFlow<AlarmSettingsEntity?> = _settings.asStateFlow()

    private val _hasFineLocation = MutableStateFlow(false)
    val hasFineLocation: StateFlow<Boolean> = _hasFineLocation.asStateFlow()

    private val _hasBackgroundLocation = MutableStateFlow(false)
    val hasBackgroundLocation: StateFlow<Boolean> = _hasBackgroundLocation.asStateFlow()

    private val _hasDndAccess = MutableStateFlow(false)
    val hasDndAccess: StateFlow<Boolean> = _hasDndAccess.asStateFlow()

    private val _isLocationEnabled = MutableStateFlow(false)
    val isLocationEnabled: StateFlow<Boolean> = _isLocationEnabled.asStateFlow()

    private val _lastDiagnostic = MutableStateFlow<MosqueGeofenceManager.MosqueDiagnosticStatus?>(null)
    val lastDiagnostic: StateFlow<MosqueGeofenceManager.MosqueDiagnosticStatus?> = _lastDiagnostic.asStateFlow()

    private val _systemStatus = MutableStateFlow<MosqueGeofenceManager.MosqueSystemStatus?>(null)
    val systemStatus: StateFlow<MosqueGeofenceManager.MosqueSystemStatus?> = _systemStatus.asStateFlow()

    private val _isGeofenceActive = MutableStateFlow(false)
    val isGeofenceActive: StateFlow<Boolean> = _isGeofenceActive.asStateFlow()

    private val _isSilenced = MutableStateFlow(false)
    val isSilenced: StateFlow<Boolean> = _isSilenced.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // Kural 3: Kullanıcı tarafından ayarlanabilir Mesafe (50m-200m) ve Süre (15s-90s)
    private val _geofenceRadius = MutableStateFlow(MosqueGeofenceManager.getGeofenceRadius(application))
    val geofenceRadius: StateFlow<Float> = _geofenceRadius.asStateFlow()

    private val _geofenceDwellSeconds = MutableStateFlow(MosqueGeofenceManager.getGeofenceDwellSeconds(application))
    val geofenceDwellSeconds: StateFlow<Int> = _geofenceDwellSeconds.asStateFlow()

    // Kullanıcının "burada sessize alma" dediği yerler
    private val _noSilenceZoneCount = MutableStateFlow(MosqueGeofenceManager.getNoSilenceZones(application).size)
    val noSilenceZoneCount: StateFlow<Int> = _noSilenceZoneCount.asStateFlow()

    private val _isSavingNoSilenceZone = MutableStateFlow(false)
    val isSavingNoSilenceZone: StateFlow<Boolean> = _isSavingNoSilenceZone.asStateFlow()

    // Konumdan bağımsız: Vakit gelince sessize alma ayarları
    private val _timeSilenceConfig = MutableStateFlow(PrayerTimeSilenceConfig())
    val timeSilenceConfig: StateFlow<PrayerTimeSilenceConfig> = _timeSilenceConfig.asStateFlow()

    // Real mosque search & nearby discovery states
    private val _nearbyMosques = MutableStateFlow<List<MosqueSearchResult>>(emptyList())
    val nearbyMosques: StateFlow<List<MosqueSearchResult>> = _nearbyMosques.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MosqueSearchResult>>(emptyList())
    val searchResults: StateFlow<List<MosqueSearchResult>> = _searchResults.asStateFlow()

    private val _isLoadingNearby = MutableStateFlow(false)
    val isLoadingNearby: StateFlow<Boolean> = _isLoadingNearby.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private var searchDebounceJob: Job? = null

    init {
        viewModelScope.launch {
            _geofenceRadius.value = MosqueGeofenceManager.getGeofenceRadius(application)
            _geofenceDwellSeconds.value = MosqueGeofenceManager.getGeofenceDwellSeconds(application)
            refreshTimeSilenceConfig()
        }
        viewModelScope.launch {
            database.alarmSettingsDao().getSettingsFlow().collect { s ->
                _settings.value = s ?: AlarmSettingsEntity()
            }
        }
    }

    /**
     * Called explicitly by the UI to evaluate permission states.
     */
    fun refreshPermissionStates() {
        val context = getApplication<Application>()
        _hasFineLocation.value = MosqueGeofenceManager.hasFineLocationPermission(context)
        _hasBackgroundLocation.value = MosqueGeofenceManager.hasBackgroundLocationPermission(context)
        _hasDndAccess.value = MosqueGeofenceManager.hasNotificationPolicyAccess(context)
        _isLocationEnabled.value = MosqueGeofenceManager.isLocationEnabled(context)
        _isGeofenceActive.value = MosqueGeofenceManager.isGeofenceActive(context)
        _isSilenced.value = MosqueGeofenceManager.isDeviceSilenced(context)
        _lastDiagnostic.value = MosqueGeofenceManager.getLastDiagnosticStatus(context)
        _systemStatus.value = MosqueGeofenceManager.getSystemStatus(context)
        _noSilenceZoneCount.value = MosqueGeofenceManager.getNoSilenceZones(context).size
        viewModelScope.launch {
            refreshTimeSilenceConfig()
        }
    }

    private suspend fun refreshTimeSilenceConfig() {
        val context = getApplication<Application>()
        val allDays = database.prayerDao().getAllDays()
        val daysMap = allDays.associateBy { it.date }
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val todayEntity = daysMap[todayStr] ?: allDays.lastOrNull()
        _timeSilenceConfig.value = PrayerTimeSilenceManager.loadConfig(context, todayEntity, daysMap)
    }

    /**
     * 1. Yakınımdaki Camileri Otomatik Listele:
     * GPS konumunu alır ve Overpass API / Nominatim ile 2km çapındaki gerçek camileri çeker.
     */
    fun findNearbyMosques() {
        if (_isLoadingNearby.value) return
        viewModelScope.launch {
            _isLoadingNearby.value = true
            try {
                val loc = mosqueRepository.getCurrentLocation()
                if (loc != null) {
                    val mosques = mosqueRepository.findNearbyMosques(loc.latitude, loc.longitude)
                    _nearbyMosques.value = mosques
                    if (mosques.isEmpty()) {
                        _statusMessage.value = "Yakında cami bulunamadı. Lütfen arama çubuğunu kullanın."
                    }
                } else {
                    // Fallback to last known or central location if GPS is warming up
                    _statusMessage.value = "GPS konumu alınıyor... Lütfen konum servisinizin açık olduğundan emin olun."
                }
            } catch (e: Exception) {
                _statusMessage.value = "Yakındaki camiler yüklenirken bir sorun oluştu."
            } finally {
                _isLoadingNearby.value = false
            }
        }
    }

    /**
     * 2. İsimle Cami Arama:
     * Geocoder & Nominatim ile eşleşen camileri anında bulur.
     */
    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchDebounceJob?.cancel()
        if (query.trim().length < 2) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }

        searchDebounceJob = viewModelScope.launch {
            delay(400) // 400ms debounce
            performSearch(query)
        }
    }

    fun performSearch(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _isSearching.value = true
            try {
                val userLoc = mosqueRepository.getCurrentLocation()
                val results = mosqueRepository.searchMosquesByName(query, userLoc)
                _searchResults.value = results
                if (results.isEmpty()) {
                    _statusMessage.value = "'$query' için sonuç bulunamadı."
                }
            } catch (e: Exception) {
                _statusMessage.value = "Arama sırasında bir hata oluştu."
            } finally {
                _isSearching.value = false
            }
        }
    }

    /**
     * 3. Tek Tıkla Cami Ekle:
     * Koordinatlar arka planda gizlice Room DB'ye ve Geofence'e kaydedilir.
     * Kullanıcı ASLA koordinat görmez.
     */
    fun addMosqueFromSearchResult(result: MosqueSearchResult) {
        viewModelScope.launch {
            val radius = _geofenceRadius.value
            mosqueRepository.addMosque(
                name = result.name,
                latitude = result.latitude,
                longitude = result.longitude,
                address = result.displaySubtitle,
                radiusMeters = radius,
                isEnabled = true
            )
            _statusMessage.value = "${result.name} başarıyla eklendi."
            syncGeofences()
        }
    }

    /**
     * "Şu An Camideyim": Kullanıcının o anki GPS konumunu doğrudan cami olarak kaydeder.
     */
    fun addMosqueFromCurrentLocation(customName: String = "", onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val location = mosqueRepository.getCurrentLocation()
            if (location == null) {
                onComplete(false, "Konum alınamadı. Lütfen GPS ve konum iznini kontrol edin.")
                return@launch
            }

            val address = mosqueRepository.reverseGeocode(location.latitude, location.longitude)
            val name = customName.ifBlank {
                val neighborhood = address.split(",").firstOrNull()?.trim()
                if (!neighborhood.isNullOrBlank() && neighborhood != "100m sanal çit" && neighborhood != "35m sanal çit") {
                    "$neighborhood Camii"
                } else {
                    "Bulunduğum Cami"
                }
            }

            val radius = _geofenceRadius.value
            mosqueRepository.addMosque(
                name = name,
                latitude = location.latitude,
                longitude = location.longitude,
                address = address,
                radiusMeters = radius,
                isEnabled = true
            )
            _statusMessage.value = "$name başarıyla eklendi."
            syncGeofences()
            onComplete(true, "$name kaydedildi.")
        }
    }

    /**
     * Kural 3: Algılama Mesafesi (Yarıçap) Güncelleme: 50m - 200m
     */
    fun setGeofenceRadiusPreview(radius: Float) {
        _geofenceRadius.value = Math.round(radius).toFloat()
    }

    fun commitGeofenceRadius(radius: Float = _geofenceRadius.value) {
        val rounded = Math.round(radius).toFloat().coerceIn(
            MosqueGeofenceManager.MIN_GEOFENCE_RADIUS,
            MosqueGeofenceManager.MAX_GEOFENCE_RADIUS
        )
        _geofenceRadius.value = rounded
        val context = getApplication<Application>()
        MosqueGeofenceManager.setGeofenceRadius(context, rounded)

        viewModelScope.launch {
            val updated = com.example.data.repository.PrayerRepository.mutateSettings(database) { current ->
                current.copy(mosqueModeRadiusMeters = rounded)
            }
            _settings.value = updated
            syncGeofences()
        }
    }

    fun updateGeofenceRadius(radius: Float) {
        commitGeofenceRadius(radius)
    }

    /**
     * Kural 3: Algılama Süresi (Bekleme) Güncelleme: 15s - 90s
     */
    fun updateGeofenceDwellSeconds(seconds: Int) {
        _geofenceDwellSeconds.value = seconds
        val context = getApplication<Application>()
        MosqueGeofenceManager.setGeofenceDwellSeconds(context, seconds)
        syncGeofences()
    }

    fun toggleMosqueMode(enabled: Boolean) {
        viewModelScope.launch {
            val updated = com.example.data.repository.PrayerRepository.mutateSettings(database) { current ->
                current.copy(mosqueModeEnabled = enabled)
            }
            _settings.value = updated

            val context = getApplication<Application>()
            val alarmManager = context.getSystemService(android.content.Context.ALARM_SERVICE) as? android.app.AlarmManager
            if (enabled) {
                syncGeofences()
                if (alarmManager != null) {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val allDays = database.prayerDao().getAllDays()
                    val daysMap = allDays.associateBy { it.date }
                    val anchorDay = database.prayerDao().getDay(todayStr) ?: database.prayerDao().getLatestDay()
                    val hasActiveMosques = database.mosqueDao().getActiveMosques().isNotEmpty()
                    if (anchorDay != null) {
                        com.example.alarm.AlarmScheduler.scheduleMosqueModeAlarms(
                            context = context,
                            alarmManager = alarmManager,
                            todayEntity = anchorDay,
                            settings = updated,
                            daysMap = daysMap,
                            hasActiveMosquesOverride = hasActiveMosques
                        )
                    }
                }
            } else {
                if (alarmManager != null) {
                    com.example.alarm.AlarmScheduler.cancelAllMosqueModeAlarms(context, alarmManager)
                }
                MosqueGeofenceManager.removeMosqueGeofences(context)
                MosqueGeofenceManager.restoreDeviceSound(context, "Cami Modu kapatıldı")
                refreshPermissionStates()
            }
        }
    }

    fun setVibrateOnly(vibrateOnly: Boolean) {
        com.example.geofence.SilenceController.setVibrateOnlyPreference(getApplication(), vibrateOnly)
        viewModelScope.launch {
            val updated = com.example.data.repository.PrayerRepository.mutateSettings(database) { current ->
                current.copy(mosqueModeVibrateOnly = vibrateOnly)
            }
            _settings.value = updated
        }
    }

    fun addNoSilenceZoneHere() {
        if (_isSavingNoSilenceZone.value) return
        viewModelScope.launch {
            _isSavingNoSilenceZone.value = true
            try {
                val (_, message) = com.example.geofence.SilenceController.neverSilenceHere(
                    getApplication<Application>(),
                    showStatusNotification = false
                )
                _statusMessage.value = message
                refreshPermissionStates()
            } finally {
                _isSavingNoSilenceZone.value = false
            }
        }
    }

    fun clearNoSilenceZones() {
        MosqueGeofenceManager.clearNoSilenceZones(getApplication<Application>())
        _noSilenceZoneCount.value = 0
        _statusMessage.value = "Hariç tutulan yerler kaldırıldı."
    }

    fun toggleMosque(id: Long, isEnabled: Boolean) {
        viewModelScope.launch {
            mosqueRepository.toggleMosque(id, isEnabled)
            syncGeofences()
        }
    }

    fun deleteMosque(mosque: MosqueEntity) {
        viewModelScope.launch {
            mosqueRepository.deleteMosque(mosque)
            _statusMessage.value = "${mosque.name} silindi."
            syncGeofences()
        }
    }

    fun syncGeofences() {
        viewModelScope.launch {
            val context = getApplication<Application>()
            MosqueGeofenceManager.syncMosqueGeofences(context)
            refreshPermissionStates()
        }
    }

    fun simulateGeofenceEnter(onResult: (Boolean, String) -> Unit) {
        val context = getApplication<Application>()
        val result = MosqueGeofenceManager.simulateGeofenceEnter(context)
        refreshPermissionStates()
        _statusMessage.value = result.second
        onResult(result.first, result.second)
    }

    fun simulateGeofenceExit(onResult: (Boolean, String) -> Unit) {
        val context = getApplication<Application>()
        val result = MosqueGeofenceManager.simulateGeofenceExit(context)
        refreshPermissionStates()
        _statusMessage.value = result.second
        onResult(result.first, result.second)
    }

    fun testWakeupAlarm(onResult: (Boolean, String) -> Unit) {
        val context = getApplication<Application>()
        val result = MosqueGeofenceManager.scheduleTestWakeupAlarm(context)
        _statusMessage.value = result.second
        onResult(result.first, result.second)
    }

    // ==================== VAKİT GELİNCE SESSİZE AL (ZAMANLI) ====================

    fun toggleTimeBasedSilence(enabled: Boolean) {
        val context = getApplication<Application>()
        PrayerTimeSilenceManager.setMasterEnabled(context, enabled)
        viewModelScope.launch {
            if (enabled) {
                PrayerTimeSilenceManager.scheduleAllAlarms(context)
                _statusMessage.value = if (PrayerTimeSilenceManager.isMasterEnabled(context) &&
                    !MosqueGeofenceManager.hasNotificationPolicyAccess(context)
                ) {
                    "Vakit bazlı sessize alma açıldı. Çalışması için DND izni verin."
                } else {
                    "Vakit gelince sessize alma etkinleştirildi."
                }
            } else {
                PrayerTimeSilenceManager.cancelAllAlarms(context)
                if (PrayerTimeSilenceManager.isCurrentlySilenced(context)) {
                    PrayerTimeSilenceManager.endSilenceSession(context, "Özellik kapatıldı")
                }
                _statusMessage.value = "Vakit gelince sessize alma kapatıldı."
            }
            refreshTimeSilenceConfig()
        }
    }

    fun setTimeBasedSilenceVibrateOnly(vibrateOnly: Boolean) {
        val context = getApplication<Application>()
        PrayerTimeSilenceManager.setVibrateOnly(context, vibrateOnly)
        viewModelScope.launch {
            refreshTimeSilenceConfig()
        }
    }

    fun toggleTimeSilencePrayer(prayer: SilencePrayer, enabled: Boolean) {
        val context = getApplication<Application>()
        PrayerTimeSilenceManager.setPrayerEnabled(context, prayer, enabled)
        viewModelScope.launch {
            PrayerTimeSilenceManager.scheduleAllAlarms(context)
            refreshTimeSilenceConfig()
        }
    }

    fun toggleTimeSilenceDay(prayer: SilencePrayer, dayIndex: Int) {
        val context = getApplication<Application>()
        val currentCsv = PrayerTimeSilenceManager.getPrayerDays(context, prayer)
        val updatedCsv = PrayerTimeSilenceManager.toggleDayInCsv(currentCsv, dayIndex)
        PrayerTimeSilenceManager.setPrayerDays(context, prayer, updatedCsv)
        viewModelScope.launch {
            PrayerTimeSilenceManager.scheduleAllAlarms(context)
            refreshTimeSilenceConfig()
        }
    }

    fun setTimeSilenceDays(prayer: SilencePrayer, daysCsv: String) {
        val context = getApplication<Application>()
        PrayerTimeSilenceManager.setPrayerDays(context, prayer, daysCsv)
        viewModelScope.launch {
            PrayerTimeSilenceManager.scheduleAllAlarms(context)
            refreshTimeSilenceConfig()
        }
    }

    fun setTimeSilenceDuration(prayer: SilencePrayer, minutes: Int) {
        val context = getApplication<Application>()
        PrayerTimeSilenceManager.setPrayerDurationMinutes(context, prayer, minutes)
        viewModelScope.launch {
            PrayerTimeSilenceManager.scheduleAllAlarms(context)
            refreshTimeSilenceConfig()
        }
    }

    fun applyTimeSilenceToAll(daysCsv: String, durationMinutes: Int) {
        val context = getApplication<Application>()
        PrayerTimeSilenceManager.applyDaysAndDurationToAll(context, daysCsv, durationMinutes)
        viewModelScope.launch {
            PrayerTimeSilenceManager.scheduleAllAlarms(context)
            refreshTimeSilenceConfig()
            _statusMessage.value = "Gün ve süre ayarı tüm vakitlere uygulandı."
        }
    }

    fun endTimeBasedSilenceNow() {
        val context = getApplication<Application>()
        PrayerTimeSilenceManager.endSilenceSession(context, "Kullanıcı uygulama içinden açtı")
        viewModelScope.launch {
            refreshTimeSilenceConfig()
            _statusMessage.value = "Sessiz mod kapatıldı."
        }
    }

    fun simulateTimeBasedSilence(onResult: (Boolean, String) -> Unit) {
        val context = getApplication<Application>()
        val result = PrayerTimeSilenceManager.simulateTimeSilence(context, durationMinutes = 1)
        viewModelScope.launch {
            refreshTimeSilenceConfig()
        }
        _statusMessage.value = result.second
        onResult(result.first, result.second)
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
