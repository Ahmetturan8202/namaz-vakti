package com.example.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.entity.MosqueEntity
import com.example.data.remote.MosqueApiFactory
import com.example.data.remote.MosqueSearchResult
import com.example.geofence.MosqueGeofenceManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

class MosqueRepository(
    private val context: Context,
    private val database: AppDatabase = AppDatabase.getInstance(context)
) {
    private val mosqueDao = database.mosqueDao()
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    val allMosquesFlow: Flow<List<MosqueEntity>> = mosqueDao.getAllMosquesFlow()

    suspend fun getActiveMosques(): List<MosqueEntity> = withContext(Dispatchers.IO) {
        mosqueDao.getActiveMosques()
    }

    suspend fun addMosque(
        name: String,
        latitude: Double,
        longitude: Double,
        address: String = "",
        radiusMeters: Float = 100f,
        isEnabled: Boolean = true
    ): Long = withContext(Dispatchers.IO) {
        val safeAddress = when {
            address.isBlank() || address.startsWith("Koordinat:") || address.startsWith("Enlem:") -> "100m sanal çit"
            else -> address
        }
        val entity = MosqueEntity(
            name = name,
            latitude = latitude,
            longitude = longitude,
            address = safeAddress,
            radiusMeters = radiusMeters,
            isEnabled = isEnabled
        )
        mosqueDao.insert(entity)
    }

    suspend fun updateMosque(mosque: MosqueEntity) = withContext(Dispatchers.IO) {
        mosqueDao.update(mosque)
    }

    suspend fun toggleMosque(id: Long, isEnabled: Boolean) = withContext(Dispatchers.IO) {
        val mosque = mosqueDao.getMosqueById(id)
        if (mosque != null) {
            mosqueDao.update(mosque.copy(isEnabled = isEnabled))
        }
    }

    suspend fun deleteMosque(mosque: MosqueEntity) = withContext(Dispatchers.IO) {
        mosqueDao.delete(mosque)
    }

    suspend fun deleteMosqueById(id: Long) = withContext(Dispatchers.IO) {
        mosqueDao.deleteById(id)
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): Location? = withContext(Dispatchers.IO) {
        MosqueGeofenceManager.getCurrentLocationWithFallback(context)
    }

    /**
     * 1. Overpass API üzerinden kullanıcının 2km çevresindeki TÜM GERÇEK CAMİLERİ çeker.
     * Overpass sunucusu yoğunsa yedek olarak Nominatim çevresel aramasını kullanır.
     * Kullanıcıya asla koordinat göstermez, mesafeleri (örn: 250m uzaklıkta) hesaplar.
     */
    suspend fun findNearbyMosques(userLat: Double, userLon: Double): List<MosqueSearchResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MosqueSearchResult>()

        // 1. Overpass API Denemesi (API Key gerektirmez, doğrudan gerçek camileri çeker)
        try {
            val query = """[out:json][timeout:15];(node["amenity"="place_of_worship"]["religion"="muslim"](around:2000,$userLat,$userLon);way["amenity"="place_of_worship"]["religion"="muslim"](around:2000,$userLat,$userLon););out center;"""
            val response = MosqueApiFactory.overpassApi.getNearby(query)
            for (element in response.elements) {
                val lat = element.lat ?: element.center?.lat
                val lon = element.lon ?: element.center?.lon
                if (lat != null && lon != null) {
                    val rawName = element.tags?.get("name")
                        ?: element.tags?.get("name:tr")
                        ?: element.tags?.get("official_name")
                        ?: element.tags?.get("alt_name")
                        ?: "Cami / Mescit"

                    val distanceArr = FloatArray(1)
                    Location.distanceBetween(userLat, userLon, lat, lon, distanceArr)
                    val distanceMeters = distanceArr[0]

                    val distStr = if (distanceMeters < 1000) {
                        "${distanceMeters.roundToInt()}m uzaklıkta"
                    } else {
                        "%.1f km uzaklıkta".format(Locale.US, distanceMeters / 1000f)
                    }

                    results.add(
                        MosqueSearchResult(
                            name = rawName,
                            latitude = lat,
                            longitude = lon,
                            distanceMeters = distanceMeters,
                            displaySubtitle = distStr
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("MosqueRepository", "Overpass API temporarily unavailable, falling back to Nominatim", e)
        }

        // 2. Overpass boş döndüyse veya hata verdiyse yedek olarak Nominatim çevresel arama
        if (results.isEmpty()) {
            try {
                // 2km yarıçap için yaklaşık bounding box (0.02 derece ~ 2.2km)
                val left = userLon - 0.02
                val right = userLon + 0.02
                val top = userLat + 0.02
                val bottom = userLat - 0.02
                val viewbox = "$left,$top,$right,$bottom"

                val nominatimList = MosqueApiFactory.nominatimApi.searchNearby(
                    query = "cami",
                    viewBox = viewbox,
                    bounded = 1,
                    limit = 25
                )

                for (place in nominatimList) {
                    val lat = place.lat?.toDoubleOrNull()
                    val lon = place.lon?.toDoubleOrNull()
                    if (lat != null && lon != null) {
                        val name = place.name
                            ?: place.displayName?.split(",")?.firstOrNull()?.trim()
                            ?: "Cami"

                        val distanceArr = FloatArray(1)
                        Location.distanceBetween(userLat, userLon, lat, lon, distanceArr)
                        val distanceMeters = distanceArr[0]

                        val distStr = if (distanceMeters < 1000) {
                            "${distanceMeters.roundToInt()}m uzaklıkta"
                        } else {
                            "%.1f km uzaklıkta".format(Locale.US, distanceMeters / 1000f)
                        }

                        results.add(
                            MosqueSearchResult(
                                name = name,
                                latitude = lat,
                                longitude = lon,
                                distanceMeters = distanceMeters,
                                displaySubtitle = distStr
                            )
                        )
                    }
                }
            } catch (e2: Exception) {
                Log.e("MosqueRepository", "Nominatim nearby search also failed", e2)
            }
        }

        // İsim ve mesafeye göre tekilleştir ve en yakından uzağa sırala
        results.distinctBy { it.name.lowercase(Locale.ROOT) to (it.latitude * 1000).toInt() }
            .sortedBy { it.distanceMeters ?: Float.MAX_VALUE }
    }

    /**
     * 2. İsimle Cami Arama:
     * Android Geocoder ve Nominatim API kullanarak eşleşen camileri bulur ve listeler.
     */
    suspend fun searchMosquesByName(
        query: String,
        userLocation: Location? = null
    ): List<MosqueSearchResult> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        val results = mutableListOf<MosqueSearchResult>()

        // 1. Android Geocoder ile arama
        try {
            val geocoder = Geocoder(context, Locale.forLanguageTag("tr-TR"))
            val trLocale = Locale.forLanguageTag("tr")
            val normalizedQuery = cleanQuery.lowercase(trLocale)
            val searchQuery = if (!normalizedQuery.contains("cami") && !normalizedQuery.contains("mescit")) {
                "$cleanQuery Camii"
            } else {
                cleanQuery
            }

            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocationName(searchQuery, 8)
            if (!addresses.isNullOrEmpty()) {
                for (addr in addresses) {
                    val name = addr.featureName?.takeIf { it.isNotBlank() } ?: cleanQuery
                    val lat = addr.latitude
                    val lon = addr.longitude

                    val subAdmin = addr.subAdminArea ?: ""
                    val admin = addr.adminArea ?: ""
                    val addressText = listOf(subAdmin, admin).filter { it.isNotBlank() }.joinToString(", ")

                    val distMeters: Float? = userLocation?.let {
                        val distArr = FloatArray(1)
                        Location.distanceBetween(it.latitude, it.longitude, lat, lon, distArr)
                        distArr[0]
                    }

                    val subtitle = if (distMeters != null) {
                        val distStr = if (distMeters < 1000) "${distMeters.roundToInt()}m" else "%.1f km".format(Locale.US, distMeters / 1000f)
                        if (addressText.isNotBlank()) "$distStr • $addressText" else "$distStr uzaklıkta"
                    } else {
                        addressText.ifEmpty { "Türkiye" }
                    }

                    results.add(
                        MosqueSearchResult(
                            name = name,
                            latitude = lat,
                            longitude = lon,
                            distanceMeters = distMeters,
                            displaySubtitle = subtitle
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("MosqueRepository", "Geocoder search failed or not available", e)
        }

        // 2. Nominatim API ile arama (Geocoder yetersiz kalırsa veya emülatörde çalışmazsa)
        if (results.size < 3) {
            try {
                val trLocale = Locale.forLanguageTag("tr")
                val normalizedQuery = cleanQuery.lowercase(trLocale)
                val searchQuery = if (!normalizedQuery.contains("cami") && !normalizedQuery.contains("mescit")) {
                    "$cleanQuery Camii"
                } else {
                    cleanQuery
                }

                val places = MosqueApiFactory.nominatimApi.searchByName(query = searchQuery, limit = 8)
                for (place in places) {
                    val lat = place.lat?.toDoubleOrNull()
                    val lon = place.lon?.toDoubleOrNull()
                    if (lat != null && lon != null) {
                        val name = place.name ?: place.displayName?.split(",")?.firstOrNull()?.trim() ?: cleanQuery
                        val parts = place.displayName?.split(",")?.map { it.trim() } ?: emptyList()
                        val addressSubtitle = if (parts.size > 2) {
                            parts.drop(1).take(2).joinToString(", ")
                        } else {
                            parts.drop(1).joinToString(", ").ifEmpty { "Türkiye" }
                        }

                        val distMeters: Float? = userLocation?.let {
                            val distArr = FloatArray(1)
                            Location.distanceBetween(it.latitude, it.longitude, lat, lon, distArr)
                            distArr[0]
                        }

                        val subtitle = if (distMeters != null) {
                            val distStr = if (distMeters < 1000) "${distMeters.roundToInt()}m" else "%.1f km".format(Locale.US, distMeters / 1000f)
                            if (addressSubtitle.isNotBlank()) "$distStr • $addressSubtitle" else "$distStr uzaklıkta"
                        } else {
                            addressSubtitle
                        }

                        results.add(
                            MosqueSearchResult(
                                name = name,
                                latitude = lat,
                                longitude = lon,
                                distanceMeters = distMeters,
                                displaySubtitle = subtitle
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e("MosqueRepository", "Nominatim search failed", e)
            }
        }

        results.distinctBy { it.name.lowercase(Locale.ROOT) to (it.latitude * 1000).toInt() }
            .sortedBy { it.distanceMeters ?: Float.MAX_VALUE }
    }

    suspend fun reverseGeocode(latitude: Double, longitude: Double): String = withContext(Dispatchers.IO) {
        try {
            val geocoder = Geocoder(context, Locale.forLanguageTag("tr-TR"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(5000L) {
                    suspendCancellableCoroutine { continuation ->
                        geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                val addr = addresses.firstOrNull()
                                val text = addr?.let {
                                    val thoroughfare = it.thoroughfare ?: it.subLocality ?: ""
                                    val subAdmin = it.subAdminArea ?: ""
                                    val admin = it.adminArea ?: ""
                                    listOf(thoroughfare, subAdmin, admin).filter { s -> s.isNotBlank() }.joinToString(", ")
                                } ?: "100m sanal çit"
                                if (continuation.isActive) {
                                    continuation.resume(text)
                                }
                            }

                            override fun onError(errorMessage: String?) {
                                if (continuation.isActive) {
                                    continuation.resume("100m sanal çit")
                                }
                            }
                        })
                    }
                } ?: "100m sanal çit"
            } else {
                @Suppress("DEPRECATION")
                val list = geocoder.getFromLocation(latitude, longitude, 1)
                val addr = list?.firstOrNull()
                addr?.let {
                    val thoroughfare = it.thoroughfare ?: it.subLocality ?: ""
                    val subAdmin = it.subAdminArea ?: ""
                    val admin = it.adminArea ?: ""
                    listOf(thoroughfare, subAdmin, admin).filter { s -> s.isNotBlank() }.joinToString(", ")
                } ?: "100m sanal çit"
            }
        } catch (e: Exception) {
            "100m sanal çit"
        }
    }

    /**
     * Namaz vakitleri için konum alındığında (GPS veya şehir/ilçe seçimi),
     * kullanıcının bulunduğu şehirdeki / çevresindeki gerçek camileri
     * Overpass API / Geocoder / Nominatim servislerinden otomatik olarak çeker
     * ve Room veritabanına ekler (mükerrer kayıtları engeller).
     */
    suspend fun autoImportCityMosques(
        city: String,
        district: String = "",
        userLat: Double? = null,
        userLon: Double? = null
    ): Int = withContext(Dispatchers.IO) {
        val cleanCity = city.trim()
        val cleanDistrict = district.trim()
        if (cleanCity.isBlank() && cleanDistrict.isBlank() && (userLat == null || userLon == null)) {
            return@withContext 0
        }

        val existing = mosqueDao.getAllMosques()
        val discoveredMosques = mutableListOf<MosqueSearchResult>()

        // 1. Koordinat varsa Overpass ile geniş çevredeki (5km) tüm gerçek camileri çek
        if (userLat != null && userLon != null) {
            try {
                val query = """[out:json][timeout:20];(node["amenity"="place_of_worship"]["religion"="muslim"](around:5000,$userLat,$userLon);way["amenity"="place_of_worship"]["religion"="muslim"](around:5000,$userLat,$userLon););out center 60;"""
                val response = MosqueApiFactory.overpassApi.getNearby(query)
                for (element in response.elements) {
                    val lat = element.lat ?: element.center?.lat
                    val lon = element.lon ?: element.center?.lon
                    if (lat != null && lon != null) {
                        val rawName = element.tags?.get("name")
                            ?: element.tags?.get("name:tr")
                            ?: element.tags?.get("official_name")
                            ?: element.tags?.get("alt_name")
                            ?: "Cami"

                        val distanceArr = FloatArray(1)
                        Location.distanceBetween(userLat, userLon, lat, lon, distanceArr)
                        val dist = distanceArr[0]
                        val distStr = if (dist < 1000) "${dist.roundToInt()}m" else "%.1f km".format(Locale.US, dist / 1000f)
                        val subtitle = if (cleanDistrict.isNotBlank()) "$distStr • $cleanDistrict, $cleanCity" else "$distStr • $cleanCity"

                        discoveredMosques.add(
                            MosqueSearchResult(
                                name = rawName,
                                latitude = lat,
                                longitude = lon,
                                distanceMeters = dist,
                                displaySubtitle = subtitle
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w("MosqueRepository", "Auto-import Overpass failed, falling back to Geocoder/Nominatim", e)
            }
        }

        // 2. Eğer Overpass boş kaldıysa veya koordinat yoksa, şehir ve ilçe adı ile arama yap
        if (discoveredMosques.isEmpty()) {
            val queries = listOfNotNull(
                if (cleanDistrict.isNotBlank() && cleanCity.isNotBlank()) "$cleanDistrict $cleanCity cami" else null,
                if (cleanCity.isNotBlank()) "$cleanCity camileri" else null,
                if (cleanDistrict.isNotBlank()) "$cleanDistrict cami" else null
            )
            for (q in queries) {
                val searchList = searchMosquesByName(q)
                discoveredMosques.addAll(searchList)
                if (discoveredMosques.size >= 15) break
            }
        }

        // 3. Mevcut veritabanındaki camilerle karşılaştır ve mükerrer kayıtları engelle
        var addedCount = 0
        val uniqueDiscovered = discoveredMosques.distinctBy {
            it.name.lowercase(Locale.ROOT) to (it.latitude * 1000).toInt()
        }

        for (item in uniqueDiscovered) {
            val isDuplicate = existing.any { ex ->
                val nameMatch = ex.name.equals(item.name, ignoreCase = true)
                val distArr = FloatArray(1)
                Location.distanceBetween(ex.latitude, ex.longitude, item.latitude, item.longitude, distArr)
                nameMatch || distArr[0] < 50f
            }

            if (!isDuplicate) {
                mosqueDao.insert(
                    MosqueEntity(
                        name = item.name,
                        latitude = item.latitude,
                        longitude = item.longitude,
                        address = item.displaySubtitle.ifBlank {
                            if (cleanDistrict.isNotBlank()) "$cleanDistrict, $cleanCity" else cleanCity
                        },
                        radiusMeters = 100f,
                        isEnabled = true
                    )
                )
                addedCount++
            }
        }

        Log.d("MosqueRepository", "Auto-imported $addedCount new mosques for $cleanDistrict, $cleanCity")
        addedCount
    }
}
