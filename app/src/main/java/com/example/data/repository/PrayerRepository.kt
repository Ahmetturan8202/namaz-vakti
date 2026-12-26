package com.example.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.DiyanetLocationCache
import com.example.data.local.DiyanetLocationCatalog
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.remote.DiyanetApiService
import com.example.data.remote.DiyanetIlce
import com.example.data.remote.DiyanetSehir
import com.example.data.remote.DiyanetVakit
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale
import kotlin.coroutines.resume

sealed interface DiyanetResolutionResult {
    data class Resolved(
        val city: DiyanetSehir,
        val district: DiyanetIlce,
        val usedCenterFallback: Boolean
    ) : DiyanetResolutionResult

    data class DistrictNotFound(val city: DiyanetSehir) : DiyanetResolutionResult

    object Unresolved : DiyanetResolutionResult
}

class PrayerRepository(
    private val context: Context,
    private val database: AppDatabase = AppDatabase.getInstance(context.applicationContext),
    private val diyanetApiService: DiyanetApiService = DiyanetApiService.create(),
    private val locationCache: DiyanetLocationCache = DiyanetLocationCache(context.applicationContext)
) {
    private val prayerDao = database.prayerDao()
    private val alarmSettingsDao = database.alarmSettingsDao()
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    val allDaysFlow: Flow<List<PrayerDayEntity>> = prayerDao.getAllDaysFlow()
    val alarmSettingsFlow: Flow<AlarmSettingsEntity?> = alarmSettingsDao.getSettingsFlow()

    private val _isOfflineData = MutableStateFlow(false)
    val isOfflineData: StateFlow<Boolean> = _isOfflineData.asStateFlow()

    private val _lastRemoteFetchFailed = MutableStateFlow(false)
    val lastRemoteFetchFailed: StateFlow<Boolean> = _lastRemoteFetchFailed.asStateFlow()

    private suspend fun refreshOfflineBannerState() {
        val todayStr = getTodayDateString()
        val todayEntity = prayerDao.getDay(todayStr)
        val upcomingCount = prayerDao.getUpcomingCount(todayStr)
        _isOfflineData.value = shouldShowOfflineBanner(
            todayEntity = todayEntity,
            upcomingDaysCount = upcomingCount,
            hasNetwork = isNetworkAvailable(context)
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getTodayFlow(): Flow<PrayerDayEntity?> {
        return currentDateFlow()
            .distinctUntilChanged()
            .flatMapLatest { todayStr -> prayerDao.getDayFlow(todayStr) }
    }

    suspend fun getTodayEntity(): PrayerDayEntity? {
        val todayStr = getTodayDateString()
        return prayerDao.getDay(todayStr)
    }

    suspend fun getSettings(): AlarmSettingsEntity {
        return alarmSettingsDao.getSettings() ?: AlarmSettingsEntity().also {
            alarmSettingsDao.insertOrUpdate(it)
        }
    }

    suspend fun updateSettings(settings: AlarmSettingsEntity) {
        mutateSettings { settings }
    }

    suspend fun mutateSettings(
        transform: (AlarmSettingsEntity) -> AlarmSettingsEntity
    ): AlarmSettingsEntity = Companion.mutateSettings(database, transform)

    fun getTodayDateString(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Calendar.getInstance().time)
    }

    /**
     * Fetch Diyanet provinces directly from official Diyanet API and cache in SharedPreferences.
     * Falls back ONLY to previously cached API cities (never hardcoded catalog IDs).
     */
    suspend fun fetchDiyanetCities(): List<DiyanetSehir> = withContext(Dispatchers.IO) {
        try {
            val remote = diyanetApiService.getCities()
            if (remote.isNotEmpty()) {
                locationCache.saveCities(remote)
                return@withContext remote
            }
        } catch (e: Exception) {
            Log.w("PrayerRepo", "Diyanet cities remote fetch failed, checking SharedPreferences cache", e)
        }
        locationCache.getCachedCities()
    }

    /**
     * Fetch Diyanet districts for a province directly from official Diyanet API and cache in SharedPreferences.
     * Falls back ONLY to previously cached API districts (never hardcoded catalog IDs).
     */
    suspend fun fetchDiyanetDistricts(sehirId: String, cityName: String): List<DiyanetIlce> =
        withContext(Dispatchers.IO) {
            if (sehirId.isBlank()) return@withContext emptyList()
            try {
                val remote = diyanetApiService.getDistricts(sehirId)
                if (remote.isNotEmpty()) {
                    locationCache.saveDistricts(sehirId, remote)
                    return@withContext remote
                }
            } catch (e: Exception) {
                Log.w("PrayerRepo", "Diyanet districts remote fetch failed for $sehirId ($cityName), checking cache", e)
            }
            locationCache.getCachedDistricts(sehirId)
        }

    /**
     * Resolves city & district strictly against the official Diyanet API (or cached API lists).
     * Never uses DiyanetLocationCatalog IDs, never uses contains(), and never falls back to districts.firstOrNull().
     */
    suspend fun resolveDiyanetDistrict(cityName: String, districtName: String): DiyanetResolutionResult =
        withContext(Dispatchers.IO) {
            val cities = fetchDiyanetCities()
            if (cities.isEmpty()) return@withContext DiyanetResolutionResult.Unresolved

            val matchedCity = matchCityExact(cities, cityName)
                ?: return@withContext DiyanetResolutionResult.Unresolved

            val districts = fetchDiyanetDistricts(matchedCity.sehirID, matchedCity.sehirAdi)
            if (districts.isEmpty()) return@withContext DiyanetResolutionResult.Unresolved

            matchDistrictExact(matchedCity, districts, districtName)
        }

    /**
     * Matches a city & district name to an official Diyanet ID strictly via API/cache lookup.
     * Returns null when no exact district or center city record matches (caller should prompt user).
     */
    suspend fun resolveDiyanetId(cityName: String, districtName: String): String? =
        withContext(Dispatchers.IO) {
            when (val result = resolveDiyanetDistrict(cityName, districtName)) {
                is DiyanetResolutionResult.Resolved -> result.district.ilceID
                is DiyanetResolutionResult.DistrictNotFound -> null
                DiyanetResolutionResult.Unresolved -> null
            }
        }

    /**
     * Returns true if today's record is missing or fewer than [MIN_FUTURE_DAYS] upcoming days exist in Room.
     */
    suspend fun isPrayerCacheStale(activeDiyanetId: String? = null): Boolean =
        withContext(Dispatchers.IO) {
            val todayStr = getTodayDateString()
            val todayEntity = prayerDao.getDay(todayStr) ?: return@withContext true
            if (!activeDiyanetId.isNullOrBlank() && todayEntity.diyanetId != activeDiyanetId) {
                return@withContext true
            }
            prayerDao.getUpcomingCount(todayStr) < MIN_FUTURE_DAYS
        }

    /**
     * Loads 1-month prayer times directly using the official Diyanet ID.
     * Fetches raw JSON from Diyanet API, extracts text times verbatim (e.g. "19:39")
     * with ZERO timezone alteration or mathematical offset, and saves directly to Room Database.
     */
    suspend fun loadPrayerTimesByDiyanetId(
        diyanetId: String,
        city: String,
        district: String,
        latitude: Double? = null,
        longitude: Double? = null,
        markVerified: Boolean = true,
        persistSettingsOnFailure: Boolean = false
    ): Result<List<PrayerDayEntity>> = withContext(Dispatchers.IO) {
        val safeDiyanetId = if (diyanetId.isBlank() || diyanetId == DiyanetLocationCatalog.LEGACY_WRONG_ISTANBUL_ID) {
            DEFAULT_FALLBACK_DIYANET_ID
        } else {
            diyanetId
        }

        // 1. Directly fetch 1-month Diyanet JSON from the official endpoint using this Diyanet ID
        try {
            val diyanetVakitler = diyanetApiService.getPrayerTimesByDistrictId(safeDiyanetId)
            if (diyanetVakitler.isNotEmpty()) {
                val entities = diyanetVakitler.mapNotNull { item ->
                    val isoDate = parseDiyanetDate(item) ?: return@mapNotNull null

                    // Direct text times from Diyanet JSON: no offsets, no timezone shift
                    PrayerDayEntity(
                        date = isoDate,
                        fajr = cleanDiyanetTime(item.imsak),
                        sunrise = cleanDiyanetTime(item.gunes),
                        dhuhr = cleanDiyanetTime(item.ogle),
                        asr = cleanDiyanetTime(item.ikindi),
                        maghrib = cleanDiyanetTime(item.aksam),
                        isha = cleanDiyanetTime(item.yatsi),
                        city = city,
                        district = district,
                        hijriDate = item.hicriTarihUzun ?: item.hicriTarihKisa ?: "",
                        diyanetId = safeDiyanetId,
                        calculationMethod = "Diyanet İşleri Başkanlığı",
                        timestamp = System.currentTimeMillis()
                    )
                }
                if (entities.isNotEmpty()) {
                    mutateSettings { currentSettings ->
                        currentSettings.copy(
                            selectedCity = city,
                            selectedDistrict = district,
                            selectedDiyanetId = safeDiyanetId,
                            calculationMethod = "Diyanet İşleri Başkanlığı"
                        )
                    }
                    if (markVerified) {
                        locationCache.markIdVerified(safeDiyanetId, city, district)
                    }
                    prayerDao.replaceAll(entities)
                    _lastRemoteFetchFailed.value = false
                    _isOfflineData.value = false
                    Log.d("PrayerRepo", "Diyanet JSON with ID $safeDiyanetId saved: ${entities.size} days inserted")
                    return@withContext Result.success(entities)
                }
            }
        } catch (e: Exception) {
            Log.w("PrayerRepo", "Direct Diyanet API call failed for ID $safeDiyanetId", e)
        }

        if (persistSettingsOnFailure) {
            mutateSettings { currentSettings ->
                currentSettings.copy(
                    selectedCity = city,
                    selectedDistrict = district,
                    selectedDiyanetId = safeDiyanetId,
                    calculationMethod = "Diyanet İşleri Başkanlığı"
                )
            }
        }

        // 2. If network call fails, only show offline banner when today's valid cache is missing or < 7 days remain and network is down
        _lastRemoteFetchFailed.value = true
        refreshOfflineBannerState()
        val cachedDays = prayerDao.getAllDays()
        if (cachedDays.isNotEmpty()) {
            return@withContext Result.success(cachedDays)
        }

        Result.failure(Exception("Diyanet vakitleri indirilemedi."))
    }

    /**
     * Startup migration + freshness check + optional single-shot location refresh.
     * - Re-validates legacy/unverified selectedDiyanetId against the live Diyanet API on startup.
     * - Re-downloads prayer times whenever the ID changes, today's record is missing, or < 7 future days remain.
     * - Flags [LocationRefreshResult.isOfflineData] when falling back to stale/cached Room data.
     * - Flags [LocationRefreshResult.needsDistrictSelection] when neither exact district nor center city record matches.
     */
    @SuppressLint("MissingPermission")
    suspend fun refreshLocationAndTimes(
        hasLocationPermission: Boolean,
        forceRefresh: Boolean = false
    ): LocationRefreshResult = withContext(Dispatchers.IO) {
        val settings = getSettings()
        var city = settings.selectedCity.ifBlank { DEFAULT_CITY }
        var district = settings.selectedDistrict.ifBlank { DEFAULT_DISTRICT }
        val savedId = settings.selectedDiyanetId
        var diyanetId = if (savedId.isBlank() || savedId == DiyanetLocationCatalog.LEGACY_WRONG_ISTANBUL_ID) {
            DEFAULT_FALLBACK_DIYANET_ID
        } else {
            savedId
        }
        var geocoderFailed = false
        var needsDistrictSelection = false
        var suggestedCity: DiyanetSehir? = null
        var idChanged = savedId != diyanetId
        var markVerifiedOnSuccess = false
        var resolutionAttemptedAndFailed = false

        var userLat: Double? = null
        var userLon: Double? = null

        if (hasLocationPermission) {
            try {
                val location = getCurrentLocationSingleShot()
                if (location != null) {
                    userLat = location.latitude
                    userLon = location.longitude
                    val geo = reverseGeocode(location.latitude, location.longitude)
                    if (geo != null) {
                        city = geo.first
                        district = geo.second
                        when (val resolution = resolveDiyanetDistrict(city, district)) {
                            is DiyanetResolutionResult.Resolved -> {
                                val resolvedId = resolution.district.ilceID
                                idChanged = resolvedId != savedId
                                diyanetId = resolvedId
                                city = resolution.city.sehirAdi
                                district = resolution.district.ilceAdi
                                markVerifiedOnSuccess = true
                            }
                            is DiyanetResolutionResult.DistrictNotFound -> {
                                suggestedCity = resolution.city
                                needsDistrictSelection = true
                            }
                            DiyanetResolutionResult.Unresolved -> {
                                resolutionAttemptedAndFailed = true
                            }
                        }
                    } else {
                        geocoderFailed = true
                    }
                } else {
                    geocoderFailed = true
                }
            } catch (e: Exception) {
                Log.e("PrayerRepo", "Location/Geocoder fetch error", e)
                geocoderFailed = true
            }
        }

        // Migration check: if saved selectedDiyanetId is from the legacy catalog or unverified,
        // re-resolve it from the API using the saved city & district names.
        if (!markVerifiedOnSuccess && !needsDistrictSelection && locationCache.needsIdRevalidation(savedId)) {
            when (val resolution = resolveDiyanetDistrict(city, district)) {
                is DiyanetResolutionResult.Resolved -> {
                    val resolvedId = resolution.district.ilceID
                    idChanged = resolvedId != savedId
                    diyanetId = resolvedId
                    city = resolution.city.sehirAdi
                    district = resolution.district.ilceAdi
                    markVerifiedOnSuccess = true
                }
                is DiyanetResolutionResult.DistrictNotFound -> {
                    suggestedCity = resolution.city
                    needsDistrictSelection = true
                }
                DiyanetResolutionResult.Unresolved -> {
                    resolutionAttemptedAndFailed = true
                }
            }
        }

        val shouldDownload = forceRefresh ||
            idChanged ||
            isPrayerCacheStale(activeDiyanetId = diyanetId) ||
            (hasLocationPermission && !geocoderFailed && !needsDistrictSelection && !resolutionAttemptedAndFailed)

        if (shouldDownload && !needsDistrictSelection) {
            loadPrayerTimesByDiyanetId(
                diyanetId = diyanetId,
                city = city,
                district = district,
                latitude = userLat,
                longitude = userLon,
                markVerified = markVerifiedOnSuccess,
                persistSettingsOnFailure = false
            )
        } else if (resolutionAttemptedAndFailed) {
            _lastRemoteFetchFailed.value = true
            refreshOfflineBannerState()
        } else {
            if (markVerifiedOnSuccess) {
                locationCache.markIdVerified(diyanetId, city, district)
            }
            _lastRemoteFetchFailed.value = false
            _isOfflineData.value = false
        }

        val today = prayerDao.getDay(getTodayDateString())
        LocationRefreshResult(
            todayEntity = today,
            geocoderFailed = geocoderFailed,
            city = city,
            district = district,
            diyanetId = diyanetId,
            latitude = userLat,
            longitude = userLon,
            isOfflineData = _isOfflineData.value,
            needsDistrictSelection = needsDistrictSelection,
            suggestedCity = suggestedCity
        )
    }

    /**
     * Extracts pure time string (e.g. "19:39") directly from Diyanet JSON.
     * ZERO mathematical alteration, offset, or timezone shift.
     */
    private fun cleanDiyanetTime(raw: String?): String {
        if (raw.isNullOrBlank()) return "00:00"
        return raw.trim()
    }

    /**
     * Parses Diyanet date format to standard "yyyy-MM-dd"
     */
    private fun parseDiyanetDate(item: DiyanetVakit): String? {
        val uzun = item.miladiTarihUzunIso8601
        if (!uzun.isNullOrBlank() && uzun.length >= 10 && uzun.contains("-")) {
            return uzun.substring(0, 10)
        }
        val kisaIso = item.miladiTarihKisaIso8601
        if (!kisaIso.isNullOrBlank()) {
            val parts = kisaIso.split(".")
            if (parts.size == 3) {
                return "${parts[2]}-${parts[1]}-${parts[0]}"
            }
        }
        val kisa = item.miladiTarihKisa
        if (!kisa.isNullOrBlank()) {
            val parts = kisa.split(".")
            if (parts.size == 3) {
                return "${parts[2]}-${parts[1]}-${parts[0]}"
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun getCurrentLocationSingleShot(): Location? = withTimeoutOrNull(8000L) {
        suspendCancellableCoroutine { continuation ->
            val cts = CancellationTokenSource()
            fun resumeSafely(location: Location?) {
                if (continuation.isActive) {
                    continuation.resume(location)
                }
            }

            fun fallbackToLastLocation() {
                try {
                    fusedLocationClient.lastLocation
                        .addOnSuccessListener { lastLoc ->
                            resumeSafely(lastLoc)
                        }
                        .addOnFailureListener {
                            resumeSafely(null)
                        }
                        .addOnCanceledListener {
                            resumeSafely(null)
                        }
                } catch (e: Exception) {
                    Log.w("PrayerRepo", "lastLocation fallback failed", e)
                    resumeSafely(null)
                }
            }

            try {
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cts.token
                ).addOnSuccessListener { location ->
                    if (location != null) {
                        resumeSafely(location)
                    } else if (continuation.isActive) {
                        fallbackToLastLocation()
                    }
                }.addOnFailureListener { e ->
                    Log.w("PrayerRepo", "getCurrentLocation failed, trying lastLocation", e)
                    if (continuation.isActive) {
                        fallbackToLastLocation()
                    }
                }.addOnCanceledListener {
                    resumeSafely(null)
                }
            } catch (e: Exception) {
                Log.w("PrayerRepo", "getCurrentLocation threw synchronously", e)
                if (continuation.isActive) {
                    fallbackToLastLocation()
                }
            }

            continuation.invokeOnCancellation {
                try {
                    cts.cancel()
                } catch (_: Exception) {
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocode(latitude: Double, longitude: Double): Pair<String, String>? {
        return try {
            val geocoder = Geocoder(context.applicationContext, Locale.forLanguageTag("tr-TR"))
            val addresses: List<Address>? = geocoder.getFromLocation(latitude, longitude, 1)
            if (!addresses.isNullOrEmpty()) {
                val address = addresses[0]
                val rawCity = address.adminArea ?: address.locality ?: DEFAULT_CITY
                val rawDistrict = address.subAdminArea ?: address.subLocality ?: address.locality ?: rawCity
                Pair(cleanLocationName(rawCity), cleanLocationName(rawDistrict))
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e("PrayerRepo", "Geocoder failed", e)
            null
        }
    }

    private fun cleanLocationName(raw: String): String {
        return raw.replace(Regex("(?i)\\b(ili|ilçesi|belediyesi|province|district|kaymakamlığı|merkez|büyükşehir)\\b"), "")
            .trim()
            .ifBlank { raw.trim() }
    }

    companion object {
        const val DEFAULT_FALLBACK_DIYANET_ID = DiyanetLocationCatalog.DEFAULT_FALLBACK_DIYANET_ID // "9541"
        const val DEFAULT_CITY = "İstanbul"
        const val DEFAULT_DISTRICT = "İSTANBUL"
        const val MIN_FUTURE_DAYS = 7
        private val TIME_PATTERN = Regex("^\\d{1,2}:\\d{2}$")

        fun isValidPrayerDay(day: PrayerDayEntity?): Boolean {
            if (day == null) return false
            val times = listOf(day.fajr, day.sunrise, day.dhuhr, day.asr, day.maghrib, day.isha)
            return times.all { raw ->
                val clean = raw.trim().take(5)
                TIME_PATTERN.matches(clean) && clean != "00:00"
            }
        }

        fun shouldShowOfflineBanner(
            todayEntity: PrayerDayEntity?,
            upcomingDaysCount: Int,
            hasNetwork: Boolean
        ): Boolean {
            val hasValidToday = isValidPrayerDay(todayEntity)
            val hasEnoughDays = upcomingDaysCount >= MIN_FUTURE_DAYS
            if (hasValidToday && hasEnoughDays) {
                return false
            }
            return !hasNetwork
        }

        fun isNetworkAvailable(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        /**
         * Matches a city strictly by exact equality after Turkish normalization (no contains()).
         */
        fun matchCityExact(cities: List<DiyanetSehir>, cityName: String): DiyanetSehir? {
            val targetCity = DiyanetLocationCatalog.normalizeName(cityName)
            if (targetCity.isEmpty()) return null
            return cities.firstOrNull { city ->
                DiyanetLocationCatalog.normalizeName(city.sehirAdi) == targetCity ||
                    city.sehirAdiEn?.let { DiyanetLocationCatalog.normalizeName(it) == targetCity } == true
            }
        }

        /**
         * Matches a district strictly by exact equality after Turkish normalization (no contains()).
         * Never falls back to districts.firstOrNull().
         * If the district is missing from the Diyanet list, falls back only to the center entry
         * whose normalized name equals the city's name (e.g. İSTANBUL -> 9541).
         * Otherwise returns DistrictNotFound so the UI prompts the user to select a district.
         */
        fun matchDistrictExact(
            city: DiyanetSehir,
            districts: List<DiyanetIlce>,
            districtName: String
        ): DiyanetResolutionResult {
            val targetDistrict = DiyanetLocationCatalog.normalizeName(districtName)
            if (targetDistrict.isNotEmpty()) {
                val exactDistrict = districts.firstOrNull { d ->
                    DiyanetLocationCatalog.normalizeName(d.ilceAdi) == targetDistrict ||
                        d.ilceAdiEn?.let { DiyanetLocationCatalog.normalizeName(it) == targetDistrict } == true
                }
                if (exactDistrict != null) {
                    return DiyanetResolutionResult.Resolved(
                        city = city,
                        district = exactDistrict,
                        usedCenterFallback = false
                    )
                }
            }

            val cityNorm = DiyanetLocationCatalog.normalizeName(city.sehirAdi)
            val cityEnNorm = city.sehirAdiEn?.let { DiyanetLocationCatalog.normalizeName(it) }
            val centerDistrict = districts.firstOrNull { d ->
                val dNorm = DiyanetLocationCatalog.normalizeName(d.ilceAdi)
                val dEnNorm = d.ilceAdiEn?.let { DiyanetLocationCatalog.normalizeName(it) }
                dNorm == cityNorm ||
                    (cityEnNorm != null && dNorm == cityEnNorm) ||
                    (dEnNorm != null && (dEnNorm == cityNorm || (cityEnNorm != null && dEnNorm == cityEnNorm)))
            }
            if (centerDistrict != null) {
                return DiyanetResolutionResult.Resolved(
                    city = city,
                    district = centerDistrict,
                    usedCenterFallback = true
                )
            }

            return DiyanetResolutionResult.DistrictNotFound(city)
        }
        const val MAX_DATE_FLOW_POLL_MILLIS = 30_000L

        private val settingsMutex = Mutex()

        suspend fun mutateSettings(
            database: AppDatabase,
            transform: (AlarmSettingsEntity) -> AlarmSettingsEntity
        ): AlarmSettingsEntity = settingsMutex.withLock {
            val dao = database.alarmSettingsDao()
            val current = dao.getSettings() ?: AlarmSettingsEntity()
            val updated = transform(current)
            dao.insertOrUpdate(updated)
            updated
        }

        /**
         * Emits current ISO date (YYYY-MM-DD) immediately and emits again when the calendar date changes.
         * Polls at most every 30 seconds so deep sleep / doze does not stall rollover.
         */
        fun currentDateFlow(
            nowProvider: () -> LocalDateTime = { LocalDateTime.now() },
            delayFn: suspend (Long) -> Unit = { delay(it) },
            maxEmissions: Int = Int.MAX_VALUE,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Flow<String> = flow {
            var emissions = 0
            var lastEmittedDate: String? = null
            while (emissions < maxEmissions) {
                val now = nowProvider()
                val dateStr = now.toLocalDate().toString()
                if (dateStr != lastEmittedDate) {
                    emit(dateStr)
                    lastEmittedDate = dateStr
                    emissions++
                    if (emissions >= maxEmissions) break
                }
                val nowZoned = now.atZone(zoneId)
                val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(zoneId)
                val millisUntilMidnight = Duration.between(nowZoned, nextMidnight).toMillis().coerceAtLeast(1_000L) + 250L
                delayFn(minOf(millisUntilMidnight, MAX_DATE_FLOW_POLL_MILLIS))
            }
        }
    }
}

data class LocationRefreshResult(
    val todayEntity: PrayerDayEntity?,
    val geocoderFailed: Boolean,
    val city: String,
    val district: String,
    val diyanetId: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isOfflineData: Boolean = false,
    val needsDistrictSelection: Boolean = false,
    val suggestedCity: DiyanetSehir? = null
)
