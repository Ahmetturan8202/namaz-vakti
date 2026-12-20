package com.example.data.local

import android.content.Context
import com.example.data.remote.DiyanetIlce
import com.example.data.remote.DiyanetSehir
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * SharedPreferences cache for official Diyanet API city/district lists
 * and migration verification metadata for the saved selectedDiyanetId.
 */
class DiyanetLocationCache(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    private val cityListType = Types.newParameterizedType(List::class.java, DiyanetSehir::class.java)
    private val districtListType = Types.newParameterizedType(List::class.java, DiyanetIlce::class.java)
    private val cityListAdapter = moshi.adapter<List<DiyanetSehir>>(cityListType)
    private val districtListAdapter = moshi.adapter<List<DiyanetIlce>>(districtListType)

    fun saveCities(cities: List<DiyanetSehir>) {
        if (cities.isEmpty()) return
        val json = cityListAdapter.toJson(cities)
        prefs.edit()
            .putString(KEY_CITIES_JSON, json)
            .putLong(KEY_CITIES_UPDATED_AT, System.currentTimeMillis())
            .apply()
    }

    fun getCachedCities(): List<DiyanetSehir> {
        val json = prefs.getString(KEY_CITIES_JSON, null) ?: return emptyList()
        return runCatching { cityListAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    fun saveDistricts(sehirId: String, districts: List<DiyanetIlce>) {
        if (sehirId.isBlank() || districts.isEmpty()) return
        val json = districtListAdapter.toJson(districts)
        prefs.edit()
            .putString("$KEY_DISTRICTS_PREFIX$sehirId", json)
            .putLong("$KEY_DISTRICTS_UPDATED_PREFIX$sehirId", System.currentTimeMillis())
            .apply()
    }

    fun getCachedDistricts(sehirId: String): List<DiyanetIlce> {
        if (sehirId.isBlank()) return emptyList()
        val json = prefs.getString("$KEY_DISTRICTS_PREFIX$sehirId", null) ?: return emptyList()
        return runCatching { districtListAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    fun needsIdRevalidation(savedDiyanetId: String): Boolean {
        val version = prefs.getInt(KEY_ID_SOURCE_VERSION, 0)
        if (version < CURRENT_ID_SOURCE_VERSION) return true
        if (savedDiyanetId.isBlank()) return true
        if (savedDiyanetId == DiyanetLocationCatalog.LEGACY_WRONG_ISTANBUL_ID) return true
        val verifiedId = prefs.getString(KEY_VERIFIED_DIYANET_ID, null)
        return verifiedId != savedDiyanetId
    }

    fun markIdVerified(diyanetId: String, cityName: String, districtName: String) {
        if (diyanetId.isBlank() || diyanetId == DiyanetLocationCatalog.LEGACY_WRONG_ISTANBUL_ID) return
        prefs.edit()
            .putInt(KEY_ID_SOURCE_VERSION, CURRENT_ID_SOURCE_VERSION)
            .putString(KEY_VERIFIED_DIYANET_ID, diyanetId)
            .putString(KEY_VERIFIED_CITY_NORM, DiyanetLocationCatalog.normalizeName(cityName))
            .putString(KEY_VERIFIED_DISTRICT_NORM, DiyanetLocationCatalog.normalizeName(districtName))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "diyanet_location_cache"
        private const val KEY_CITIES_JSON = "cached_cities_json"
        private const val KEY_CITIES_UPDATED_AT = "cached_cities_updated_at"
        private const val KEY_DISTRICTS_PREFIX = "cached_districts_json_"
        private const val KEY_DISTRICTS_UPDATED_PREFIX = "cached_districts_updated_at_"

        // Version 2: IDs must come strictly from ezanvakti.emushaf.net API (exact normalized match)
        private const val KEY_ID_SOURCE_VERSION = "id_source_version"
        private const val CURRENT_ID_SOURCE_VERSION = 2
        private const val KEY_VERIFIED_DIYANET_ID = "verified_diyanet_id"
        private const val KEY_VERIFIED_CITY_NORM = "verified_city_norm"
        private const val KEY_VERIFIED_DISTRICT_NORM = "verified_district_norm"
    }
}
