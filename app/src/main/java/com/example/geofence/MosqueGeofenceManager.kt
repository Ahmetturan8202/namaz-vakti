package com.example.geofence

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.entity.MosqueEntity
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Singleton / Helper class for managing Mosque Geofencing operations.
 * Separates system services and GeofencingClient from the UI/ViewModel.
 * All operations are wrapped in safe try-catch blocks.
 */
object MosqueGeofenceManager {

    private const val TAG = "MosqueGeofenceManager"
    private const val PREFS_NAME = "smart_mosque_mode_prefs"

    // Ringer mode & tracking flags
    const val KEY_IS_MUTED_BY_MOSQUE_MODE = "IS_MUTED_BY_MOSQUE_MODE"
    const val KEY_PREVIOUS_RINGER_MODE = "PREVIOUS_RINGER_MODE"

    const val KEY_IS_GEOFENCE_ACTIVE = "key_is_geofence_active"
    const val KEY_IS_SILENCED = "key_is_silenced"
    const val KEY_ORIGINAL_RINGER_MODE = "key_original_ringer_mode"
    const val KEY_ACTIVE_MOSQUE_NAME = "key_active_mosque_name"
    const val KEY_GEOFENCE_RADIUS = "key_geofence_radius"
    const val KEY_GEOFENCE_DWELL_SECONDS = "key_geofence_dwell_seconds"

    // Upgrade & multi-geofence keys
    const val KEY_UPGRADED_DEFAULT_RADIUS_V2 = "upgraded_default_radius_v2"
    const val KEY_REGISTERED_GEOFENCE_IDS = "registered_geofence_ids"
    const val KEY_INSIDE_MOSQUE_IDS = "inside_mosque_ids"
    const val KEY_LAST_MUTE_TIME_MILLIS = "key_last_mute_time_millis"
    const val KEY_LAST_MUTED_MOSQUE_ID = "key_last_muted_mosque_id"
    const val KEY_MANUAL_UNMUTE_TIME_MILLIS = "key_manual_unmute_time_millis"
    const val KEY_MANUAL_UNMUTE_MOSQUE_ID = "key_manual_unmute_mosque_id"
    const val KEY_NO_SILENCE_ZONES = "key_no_silence_zones"

    /** Bundan daha belirsiz bir konumla "camidesiniz" denmez. */
    const val MAX_INSIDE_ACCURACY_METERS = 50f
    /** Kullanıcı sesi açtıktan sonra bu süre ve bu çevrede hiçbir cami telefonu yeniden sessize almaz. */
    const val MANUAL_UNMUTE_HOLD_MILLIS = 90 * 60 * 1000L
    const val MANUAL_UNMUTE_HOLD_METERS = 300f
    const val NO_SILENCE_ZONE_METERS = 75f
    private const val MAX_NO_SILENCE_ZONES = 10
    const val KEY_LEGACY_GEOFENCES_CLEANED_V2 = "legacy_geofences_cleaned_v2"

    // Diagnostics keys (real detection results only)
    const val KEY_LAST_DIAGNOSTIC_TIME = "key_last_diagnostic_time"
    const val KEY_LAST_DIAGNOSTIC_MOSQUE = "key_last_diagnostic_mosque"
    const val KEY_LAST_DIAGNOSTIC_RESULT = "key_last_diagnostic_result"
    const val KEY_LAST_PERMISSION_WARN_DATE = "key_last_permission_warn_date"

    // System / geofence lifecycle status keys (separate from detection diagnostics)
    const val KEY_SYSTEM_STATUS_TIME = "key_system_status_time"
    const val KEY_SYSTEM_STATUS_TEXT = "key_system_status_text"

    // Temporary current location lock
    const val GEOFENCE_ID_TEMP_LOCATION = "TEMP_CURRENT_LOCATION"
    const val KEY_IS_TEMP_LOCATION_LOCKED = "key_is_temp_location_locked"
    const val KEY_TEMP_LOCATION_LAT = "key_temp_location_lat"
    const val KEY_TEMP_LOCATION_LON = "key_temp_location_lon"
    const val TEMP_LOCATION_RADIUS_METERS = 60f

    // Radii bounds
    const val DEFAULT_GEOFENCE_RADIUS = 100f // 100m standart cami + avlu
    const val MIN_GEOFENCE_RADIUS = 50f     // 50m dar avlu
    const val MAX_GEOFENCE_RADIUS = 200f    // 200m genis kulliye
    const val DEFAULT_GEOFENCE_DWELL_SECONDS = 30
    const val MAX_ACTIVE_GEOFENCES = 90
    const val RESYNC_DISTANCE_METERS = 3000f
    const val DEFAULT_SAFETY_TIMEOUT_MILLIS = 90 * 60 * 1000L

    // Last geofence sync point for >3 km re-sync
    const val KEY_LAST_SYNC_LAT = "key_last_sync_lat"
    const val KEY_LAST_SYNC_LON = "key_last_sync_lon"

    const val CHANNEL_ID_MOSQUE_MODE = "channel_mosque_mode_status"
    const val NOTIFICATION_ID_MOSQUE_ACTIVE = 7701
    const val NOTIFICATION_ID_PERMISSION_WARN = 7703
    const val REQUEST_CODE_GEOFENCE = 8801

    fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Reads configured geofence radius.
     * Automatically upgrades legacy default radius (< 100f) to 100f exactly once.
     */
    fun getGeofenceRadius(context: Context): Float {
        return try {
            val prefs = getPrefs(context)
            val hasUpgraded = prefs.getBoolean(KEY_UPGRADED_DEFAULT_RADIUS_V2, false)
            if (!hasUpgraded) {
                val current = prefs.getFloat(KEY_GEOFENCE_RADIUS, 0f)
                if (current < 100f) {
                    prefs.edit()
                        .putFloat(KEY_GEOFENCE_RADIUS, DEFAULT_GEOFENCE_RADIUS)
                        .putBoolean(KEY_UPGRADED_DEFAULT_RADIUS_V2, true)
                        .apply()
                    return DEFAULT_GEOFENCE_RADIUS
                } else {
                    prefs.edit().putBoolean(KEY_UPGRADED_DEFAULT_RADIUS_V2, true).apply()
                }
            }
            prefs.getFloat(KEY_GEOFENCE_RADIUS, DEFAULT_GEOFENCE_RADIUS)
        } catch (e: Exception) {
            DEFAULT_GEOFENCE_RADIUS
        }
    }

    fun setGeofenceRadius(context: Context, radius: Float) {
        try {
            getPrefs(context).edit().putFloat(KEY_GEOFENCE_RADIUS, radius).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error saving geofence radius", e)
        }
    }

    fun getGeofenceDwellSeconds(context: Context): Int {
        return try {
            getPrefs(context).getInt(KEY_GEOFENCE_DWELL_SECONDS, DEFAULT_GEOFENCE_DWELL_SECONDS)
        } catch (e: Exception) {
            DEFAULT_GEOFENCE_DWELL_SECONDS
        }
    }

    fun setGeofenceDwellSeconds(context: Context, seconds: Int) {
        try {
            getPrefs(context).edit().putInt(KEY_GEOFENCE_DWELL_SECONDS, seconds).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error saving geofence dwell seconds", e)
        }
    }

    fun isGeofenceActive(context: Context): Boolean {
        return try {
            getPrefs(context).getBoolean(KEY_IS_GEOFENCE_ACTIVE, false)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking isGeofenceActive", e)
            false
        }
    }

    fun isDeviceSilenced(context: Context): Boolean {
        return try {
            getPrefs(context).getBoolean(KEY_IS_SILENCED, false)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking isDeviceSilenced", e)
            false
        }
    }

    fun getActiveMosqueName(context: Context): String? {
        return try {
            getPrefs(context).getString(KEY_ACTIVE_MOSQUE_NAME, null)
        } catch (e: Exception) {
            Log.e(TAG, "Error reading active mosque name", e)
            null
        }
    }

    // Inside mosque tracking for overlapping areas
    fun getInsideMosqueIds(context: Context): Set<String> {
        return try {
            getPrefs(context).getStringSet(KEY_INSIDE_MOSQUE_IDS, emptySet())?.toSet() ?: emptySet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    fun addInsideMosqueId(context: Context, id: String) {
        try {
            val current = getInsideMosqueIds(context).toMutableSet()
            current.add(id)
            getPrefs(context).edit().putStringSet(KEY_INSIDE_MOSQUE_IDS, current).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error adding inside mosque id", e)
        }
    }

    fun removeInsideMosqueId(context: Context, id: String) {
        try {
            val current = getInsideMosqueIds(context).toMutableSet()
            current.remove(id)
            getPrefs(context).edit().putStringSet(KEY_INSIDE_MOSQUE_IDS, current).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error removing inside mosque id", e)
        }
    }

    fun clearInsideMosqueIds(context: Context) {
        try {
            getPrefs(context).edit().remove(KEY_INSIDE_MOSQUE_IDS).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing inside mosque ids", e)
        }
    }

    /**
     * Checks if Do Not Disturb / Notification Policy access is granted.
     */
    fun hasNotificationPolicyAccess(context: Context): Boolean {
        return try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.isNotificationPolicyAccessGranted == true
        } catch (e: Exception) {
            Log.e(TAG, "Error checking notification policy access", e)
            false
        }
    }

    /**
     * Checks if fine location permission is granted.
     */
    fun hasFineLocationPermission(context: Context): Boolean {
        return try {
            ActivityCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            Log.e(TAG, "Error checking fine location permission", e)
            false
        }
    }

    /**
     * Checks if background location permission is granted (Android 10+).
     */
    fun hasBackgroundLocationPermission(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ActivityCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_BACKGROUND_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking background location permission", e)
            false
        }
    }

    /**
     * Checks if coarse location permission (cellular / Wi-Fi) is granted.
     */
    fun hasCoarseLocationPermission(context: Context): Boolean {
        return try {
            ActivityCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            Log.e(TAG, "Error checking coarse location permission", e)
            false
        }
    }

    /**
     * Checks whether system location provider / service is enabled on device.
     */
    fun isLocationEnabled(context: Context): Boolean {
        return try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                locationManager.isLocationEnabled
            } else {
                @Suppress("DEPRECATION")
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                @Suppress("DEPRECATION")
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking isLocationEnabled", e)
            false
        }
    }

    // Diagnostics record and lookup
    data class MosqueDiagnosticStatus(
        val timestamp: Long,
        val mosqueName: String,
        val result: String
    )

    fun recordDiagnosticStatus(context: Context, mosqueName: String, result: String) {
        try {
            getPrefs(context).edit()
                .putLong(KEY_LAST_DIAGNOSTIC_TIME, System.currentTimeMillis())
                .putString(KEY_LAST_DIAGNOSTIC_MOSQUE, mosqueName)
                .putString(KEY_LAST_DIAGNOSTIC_RESULT, result)
                .apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error recording diagnostic status", e)
        }
    }

    fun getLastDiagnosticStatus(context: Context): MosqueDiagnosticStatus? {
        return try {
            val prefs = getPrefs(context)
            val time = prefs.getLong(KEY_LAST_DIAGNOSTIC_TIME, 0L)
            if (time <= 0L) return null
            val mosque = prefs.getString(KEY_LAST_DIAGNOSTIC_MOSQUE, "Bilinmiyor") ?: "Bilinmiyor"
            val result = prefs.getString(KEY_LAST_DIAGNOSTIC_RESULT, "") ?: ""
            MosqueDiagnosticStatus(time, mosque, result)
        } catch (e: Exception) {
            null
        }
    }

    // Separate geofence / system lifecycle status
    data class MosqueSystemStatus(
        val timestamp: Long,
        val text: String
    )

    fun recordSystemStatus(context: Context, text: String) {
        try {
            getPrefs(context).edit()
                .putLong(KEY_SYSTEM_STATUS_TIME, System.currentTimeMillis())
                .putString(KEY_SYSTEM_STATUS_TEXT, text)
                .apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error recording system status", e)
        }
    }

    fun getSystemStatus(context: Context): MosqueSystemStatus? {
        return try {
            val prefs = getPrefs(context)
            val time = prefs.getLong(KEY_SYSTEM_STATUS_TIME, 0L)
            if (time <= 0L) return null
            val text = prefs.getString(KEY_SYSTEM_STATUS_TEXT, "") ?: ""
            MosqueSystemStatus(time, text)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Sends a once-daily warning notification if critical permissions are missing for Mosque Mode.
     */
    fun checkAndNotifyMissingPermissionsDaily(context: Context) {
        try {
            val hasBg = hasBackgroundLocationPermission(context)
            val hasLoc = isLocationEnabled(context)
            val hasDnd = hasNotificationPolicyAccess(context)

            if (hasBg && hasLoc && hasDnd) return

            val prefs = getPrefs(context)
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val lastWarnDate = prefs.getString(KEY_LAST_PERMISSION_WARN_DATE, null)
            if (lastWarnDate == todayStr) return

            val missingList = mutableListOf<String>()
            if (!hasBg) missingList.add("Arka plan konum")
            if (!hasLoc) missingList.add("Konum servisi")
            if (!hasDnd) missingList.add("Rahatsız Etmeyin")

            val missingText = missingList.joinToString(", ")
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID_MOSQUE_MODE,
                    "Cami Modu",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                notificationManager.createNotificationChannel(channel)
            }

            val notifyIntent = Intent(context, com.example.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val contentPendingIntent = PendingIntent.getActivity(context, 7705, notifyIntent, flags)

            val notification = NotificationCompat.Builder(context, CHANNEL_ID_MOSQUE_MODE)
                .setSmallIcon(R.drawable.ic_stat_silent)
                .setColor(ContextCompat.getColor(context, R.color.brand_primary))
                .setContentTitle("Cami Modu çalışmıyor")
                .setContentText("Cami Modu çalışmıyor: $missingText gerekiyor.")
                .setStyle(NotificationCompat.BigTextStyle().bigText("Cami Modu çalışmıyor: $missingText izni gerekiyor. Lütfen ayarlardan açınız."))
                .setContentIntent(contentPendingIntent)
                .setAutoCancel(true)
                .build()

            notificationManager.notify(NOTIFICATION_ID_PERMISSION_WARN, notification)
            prefs.edit().putString(KEY_LAST_PERMISSION_WARN_DATE, todayStr).apply()
            val statusDetail = when {
                !hasBg -> "Arka plan konum izni yok"
                !hasLoc -> "Konum servisi kapalı"
                else -> "Rahatsız Etmeyin izni yok"
            }
            recordSystemStatus(context, statusDetail)
        } catch (e: Exception) {
            Log.e(TAG, "Error in checkAndNotifyMissingPermissionsDaily", e)
        }
    }

    /**
     * Location fetching bounded to maximum <= 9 seconds total.
     * 1. GPS (PRIORITY_HIGH_ACCURACY) <= 4500ms
     * 2. Network (PRIORITY_BALANCED_POWER_ACCURACY) <= 4000ms
     * 3. lastLocation fallback
     */
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocationWithFallback(context: Context): Location? = withContext(Dispatchers.IO) {
        if (!hasFineLocationPermission(context) && !hasCoarseLocationPermission(context)) {
            Log.w(TAG, "Location permissions not granted, skipping location fetch.")
            return@withContext null
        }

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)

        // 1. Stage: GPS (PRIORITY_HIGH_ACCURACY) 4.5s
        val gpsLocation: Location? = try {
            withTimeoutOrNull(4500L) {
                suspendCancellableCoroutine { continuation ->
                    val cts = CancellationTokenSource()
                    continuation.invokeOnCancellation { cts.cancel() }
                    fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { loc ->
                            if (continuation.isActive) continuation.resume(loc)
                        }
                        .addOnFailureListener { e ->
                            Log.w(TAG, "PRIORITY_HIGH_ACCURACY failure", e)
                            if (continuation.isActive) continuation.resume(null)
                        }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Exception during PRIORITY_HIGH_ACCURACY fetch", e)
            null
        }

        if (gpsLocation != null) {
            Log.d(TAG, "Location obtained via GPS: lat=${gpsLocation.latitude}, lon=${gpsLocation.longitude}, acc=${gpsLocation.accuracy}m")
            return@withContext gpsLocation
        }

        // 2. Stage: Network / Balanced (PRIORITY_BALANCED_POWER_ACCURACY) 4.0s
        val networkLocation: Location? = try {
            withTimeoutOrNull(4000L) {
                suspendCancellableCoroutine { continuation ->
                    val cts = CancellationTokenSource()
                    continuation.invokeOnCancellation { cts.cancel() }
                    fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                        .addOnSuccessListener { loc ->
                            if (continuation.isActive) continuation.resume(loc)
                        }
                        .addOnFailureListener { e ->
                            Log.w(TAG, "PRIORITY_BALANCED_POWER_ACCURACY failure", e)
                            if (continuation.isActive) continuation.resume(null)
                        }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Exception during PRIORITY_BALANCED_POWER_ACCURACY fetch", e)
            null
        }

        if (networkLocation != null) {
            Log.d(TAG, "Location obtained via Network: lat=${networkLocation.latitude}, lon=${networkLocation.longitude}, acc=${networkLocation.accuracy}m")
            return@withContext networkLocation
        }

        // 3. Stage: lastLocation fallback (bounded to keep total fetch <= 9s)
        val lastLocation: Location? = try {
            withTimeoutOrNull(500L) {
                suspendCancellableCoroutine { continuation ->
                    fusedClient.lastLocation
                        .addOnSuccessListener { loc ->
                            if (continuation.isActive) continuation.resume(loc)
                        }
                        .addOnFailureListener { e ->
                            Log.w(TAG, "lastLocation failure", e)
                            if (continuation.isActive) continuation.resume(null)
                        }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Exception fetching lastLocation", e)
            null
        }

        if (lastLocation != null) {
            Log.d(TAG, "Location obtained via lastLocation fallback: lat=${lastLocation.latitude}, lon=${lastLocation.longitude}")
            return@withContext lastLocation
        }

        Log.e(TAG, "All location retrieval methods timed out or returned null.")
        null
    }

    sealed class MosqueLocationMatch {
        data class Inside(val mosque: MosqueEntity) : MosqueLocationMatch()
        data object Outside : MosqueLocationMatch()
        data object Unusable : MosqueLocationMatch()
    }

    /**
     * Three-state pure location evaluator:
     * - Unusable: accuracy > 150m, location older than 3 minutes, or in the uncertain band.
     * - Inside(mosque): accuracy <= 50m AND distance <= configuredRadius (closest wins). The location
     *   error is never added to the radius: that silenced phones in homes near a mosque.
     * - Outside: distance to ALL active mosques > configuredRadius + accuracy
     *   (plus a 50m margin when the location is less precise than 50m).
     */
    fun evaluateMosqueLocation(
        location: Location,
        mosques: List<MosqueEntity>,
        configuredRadius: Float,
        nowMillis: Long = System.currentTimeMillis()
    ): MosqueLocationMatch {
        if (location.accuracy > 150f) {
            Log.w(TAG, "Location unusable: accuracy ${location.accuracy}m > 150m")
            return MosqueLocationMatch.Unusable
        }
        val ageMillis = Math.abs(nowMillis - location.time)
        if (ageMillis > 3 * 60 * 1000L) {
            Log.w(TAG, "Location unusable: age ${ageMillis / 1000}s > 180s")
            return MosqueLocationMatch.Unusable
        }
        if (mosques.isEmpty()) {
            return MosqueLocationMatch.Outside
        }

        val isPrecise = location.accuracy <= MAX_INSIDE_ACCURACY_METERS
        val outsideThreshold = configuredRadius + location.accuracy + (if (isPrecise) 0f else 50f)

        var closestMosque: MosqueEntity? = null
        var minDistance = Float.MAX_VALUE
        var allClearlyOutside = true

        val distResults = FloatArray(1)
        for (mosque in mosques) {
            Location.distanceBetween(
                location.latitude, location.longitude,
                mosque.latitude, mosque.longitude,
                distResults
            )
            val dist = distResults[0]
            if (isPrecise && dist <= configuredRadius) {
                if (dist < minDistance) {
                    minDistance = dist
                    closestMosque = mosque
                }
            }
            if (dist <= outsideThreshold) {
                allClearlyOutside = false
            }
        }
        return when {
            closestMosque != null -> MosqueLocationMatch.Inside(closestMosque)
            allClearlyOutside -> MosqueLocationMatch.Outside
            else -> MosqueLocationMatch.Unusable
        }
    }

    fun getNoSilenceZones(context: Context): List<Pair<Double, Double>> {
        return try {
            getPrefs(context).getString(KEY_NO_SILENCE_ZONES, null).orEmpty()
                .split(";")
                .mapNotNull { entry ->
                    val parts = entry.split(",")
                    val lat = parts.getOrNull(0)?.toDoubleOrNull()
                    val lon = parts.getOrNull(1)?.toDoubleOrNull()
                    if (lat != null && lon != null) lat to lon else null
                }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addNoSilenceZone(context: Context, latitude: Double, longitude: Double) {
        val others = getNoSilenceZones(context).filter {
            distanceMeters(it.first, it.second, latitude, longitude) > NO_SILENCE_ZONE_METERS / 2
        }
        val zones = (others + (latitude to longitude)).takeLast(MAX_NO_SILENCE_ZONES)
        getPrefs(context).edit()
            .putString(KEY_NO_SILENCE_ZONES, zones.joinToString(";") { "${it.first},${it.second}" })
            .apply()
    }

    fun clearNoSilenceZones(context: Context) {
        getPrefs(context).edit().remove(KEY_NO_SILENCE_ZONES).apply()
    }

    private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val out = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, out)
        return out[0]
    }

    /** Konum, kullanıcının "burada sessize alma" dediği yere camiden daha yakınsa true. */
    fun isInNoSilenceZone(context: Context, location: Location, mosque: MosqueEntity): Boolean {
        val toMosque = distanceMeters(location.latitude, location.longitude, mosque.latitude, mosque.longitude)
        return getNoSilenceZones(context).any { (lat, lon) ->
            val toZone = distanceMeters(location.latitude, location.longitude, lat, lon)
            toZone <= NO_SILENCE_ZONE_METERS && toZone < toMosque
        }
    }

    /** Konum bilinmiyorken: caminin çevresinde kullanıcının hariç tuttuğu bir yer var mı? */
    fun hasNoSilenceZoneNear(context: Context, mosque: MosqueEntity): Boolean {
        return getNoSilenceZones(context).any { (lat, lon) ->
            distanceMeters(lat, lon, mosque.latitude, mosque.longitude) <= MANUAL_UNMUTE_HOLD_METERS
        }
    }

    /**
     * Uygulama telefonu sessize almışken ses telefonun kendi tuşlarından açıldıysa bunu
     * kullanıcının kararı olarak kaydeder.
     */
    fun noteUnmuteOutsideApp(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return try {
            val prefs = getPrefs(context)
            if (!prefs.getBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false) || isTempLocationLocked(context)) return false
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            if (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
            recordManualUnmute(context, nowMillis)
            prefs.edit()
                .putBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)
                .putBoolean(KEY_IS_SILENCED, false)
                .remove(KEY_ACTIVE_MOSQUE_NAME)
                .apply()
            MosqueModeAlarmReceiver.cancelSafetyTimeout(context)
            dismissMosqueActiveNotification(context)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error in noteUnmuteOutsideApp", e)
            false
        }
    }

    /** Kullanıcı sesi yakın zamanda bu caminin çevresinde açtıysa true. */
    suspend fun isHeldByManualUnmute(
        context: Context,
        mosque: MosqueEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val prefs = getPrefs(context)
        val unmutedAt = prefs.getLong(KEY_MANUAL_UNMUTE_TIME_MILLIS, 0L)
        if (unmutedAt <= 0L || (nowMillis - unmutedAt) !in 0..MANUAL_UNMUTE_HOLD_MILLIS) return false
        val heldId = prefs.getLong(KEY_MANUAL_UNMUTE_MOSQUE_ID, -1L)
        if (heldId == mosque.id) return true
        val held = AppDatabase.getInstance(context).mosqueDao().getMosqueById(heldId) ?: return false
        return distanceMeters(held.latitude, held.longitude, mosque.latitude, mosque.longitude) <= MANUAL_UNMUTE_HOLD_METERS
    }

    /**
     * Otomatik sessize almadan önceki son denetim. Kullanıcının kararı her zaman önce gelir.
     */
    suspend fun mayAutoSilence(
        context: Context,
        mosque: MosqueEntity,
        location: Location?,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        noteUnmuteOutsideApp(context, nowMillis)
        if (isHeldByManualUnmute(context, mosque, nowMillis)) {
            recordDiagnosticStatus(context, mosque.name, "Sesi siz açtığınız için sessize alınmadı")
            return false
        }
        val excluded = if (location != null) {
            isInNoSilenceZone(context, location, mosque)
        } else {
            hasNoSilenceZoneNear(context, mosque)
        }
        if (excluded) {
            recordDiagnosticStatus(context, mosque.name, "Bu yerde sessize alınmıyor")
            return false
        }
        return true
    }

    /**
     * Pure testable function matching a device location against a list of mosques.
     * Delegates to [evaluateMosqueLocation] and returns the mosque only when strictly Inside.
     */
    fun findMatchingMosque(
        location: Location,
        mosques: List<MosqueEntity>,
        configuredRadius: Float,
        nowMillis: Long = System.currentTimeMillis()
    ): MosqueEntity? {
        return (evaluateMosqueLocation(location, mosques, configuredRadius, nowMillis) as? MosqueLocationMatch.Inside)?.mosque
    }

    /**
     * Android caps geofences at 100 per app. Keeps up to [limit] mosques:
     * closest to (refLat, refLon) when known, otherwise most recently added (highest id).
     */
    fun selectMosquesForGeofencing(
        mosques: List<MosqueEntity>,
        refLat: Double?,
        refLon: Double?,
        limit: Int = MAX_ACTIVE_GEOFENCES
    ): List<MosqueEntity> {
        if (mosques.size <= limit) return mosques
        return if (refLat != null && refLon != null) {
            val dist = FloatArray(1)
            mosques.sortedBy { m ->
                Location.distanceBetween(refLat, refLon, m.latitude, m.longitude, dist)
                dist[0]
            }.take(limit)
        } else {
            mosques.sortedByDescending { it.id }.take(limit)
        }
    }

    internal fun formatActiveGeofencesStatus(registeredCount: Int, totalActiveCount: Int): String {
        return if (totalActiveCount > registeredCount) {
            "$registeredCount / $totalActiveCount cami çiti aktif (en yakınlar)"
        } else {
            "$registeredCount cami çiti aktif"
        }
    }

    internal fun hasMovedBeyondResyncThreshold(
        lastLat: Double,
        lastLon: Double,
        currentLat: Double,
        currentLon: Double,
        thresholdMeters: Float = RESYNC_DISTANCE_METERS
    ): Boolean {
        val dist = FloatArray(1)
        Location.distanceBetween(lastLat, lastLon, currentLat, currentLon, dist)
        return dist[0] > thresholdMeters
    }

    @SuppressLint("MissingPermission")
    private suspend fun getLastLocationQuick(context: Context, timeoutMs: Long = 1000L): Location? {
        if (!hasFineLocationPermission(context) && !hasCoarseLocationPermission(context)) {
            return null
        }
        return runCatching {
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Location?> { continuation ->
                    fusedClient.lastLocation
                        .addOnSuccessListener { loc ->
                            if (continuation.isActive) continuation.resume(loc)
                        }
                        .addOnFailureListener {
                            if (continuation.isActive) continuation.resume(null)
                        }
                }
            }
        }.getOrNull()
    }

    /**
     * Adds geofences around registered mosques with NEVER_EXPIRE and 0 responsiveness.
     */
    @SuppressLint("MissingPermission")
    fun addMosqueGeofences(
        context: Context,
        mosques: List<MosqueEntity>,
        expirationMillis: Long = Geofence.NEVER_EXPIRE,
        totalActiveCount: Int = mosques.size
    ) {
        if (mosques.isEmpty()) {
            Log.d(TAG, "No mosques to register in Geofence.")
            return
        }

        val prefs = getPrefs(context)
        if (!hasFineLocationPermission(context)) {
            Log.w(TAG, "Fine location not granted, cannot add geofence")
            prefs.edit().putBoolean(KEY_IS_GEOFENCE_ACTIVE, false).apply()
            recordSystemStatus(context, "Konum izni yok")
            return
        }
        if (!hasBackgroundLocationPermission(context)) {
            Log.w(TAG, "Background location not granted, cannot add geofence")
            prefs.edit().putBoolean(KEY_IS_GEOFENCE_ACTIVE, false).apply()
            recordSystemStatus(context, "Arka plan konum izni yok")
            return
        }
        if (!isLocationEnabled(context)) {
            Log.w(TAG, "Location service disabled, cannot add geofence")
            prefs.edit().putBoolean(KEY_IS_GEOFENCE_ACTIVE, false).apply()
            recordSystemStatus(context, "Konum servisi kapalı")
            return
        }

        try {
            val geofencingClient = LocationServices.getGeofencingClient(context)

            val configuredRadius = getGeofenceRadius(context).coerceIn(MIN_GEOFENCE_RADIUS, MAX_GEOFENCE_RADIUS)
            val dwellMillis = (getGeofenceDwellSeconds(context) * 1000L).coerceAtLeast(15000L)

            val newRegisteredIds = mutableSetOf<String>()
            val geofenceList = mosques.map { mosque ->
                val reqId = "mosque_${mosque.id}"
                newRegisteredIds.add(reqId)
                Geofence.Builder()
                    .setRequestId(reqId)
                    .setCircularRegion(
                        mosque.latitude,
                        mosque.longitude,
                        configuredRadius
                    )
                    .setExpirationDuration(expirationMillis)
                    .setTransitionTypes(
                        Geofence.GEOFENCE_TRANSITION_ENTER or
                        Geofence.GEOFENCE_TRANSITION_DWELL or
                        Geofence.GEOFENCE_TRANSITION_EXIT
                    )
                    .setLoiteringDelay(dwellMillis.toInt())
                    .setNotificationResponsiveness(0)
                    .build()
            }

            val geofencingRequest = GeofencingRequest.Builder()
                .setInitialTrigger(
                    GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_DWELL
                )
                .addGeofences(geofenceList)
                .build()

            val pendingIntent = getGeofencePendingIntent(context)

            fun registerGeofences() {
                try {
                    geofencingClient.addGeofences(geofencingRequest, pendingIntent)
                        .addOnSuccessListener {
                            Log.d(TAG, "Geofences successfully registered for ${geofenceList.size} mosques (radius=${configuredRadius}m, dwell=${dwellMillis}ms).")
                            prefs.edit()
                                .putBoolean(KEY_IS_GEOFENCE_ACTIVE, true)
                                .putStringSet(KEY_REGISTERED_GEOFENCE_IDS, newRegisteredIds)
                                .apply()
                            recordSystemStatus(context, formatActiveGeofencesStatus(geofenceList.size, totalActiveCount))
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Failed to register geofences", e)
                            prefs.edit().putBoolean(KEY_IS_GEOFENCE_ACTIVE, false).apply()
                            val detail = if (e is com.google.android.gms.common.api.ApiException) {
                                "Hata: Geofence eklenemedi (kod: ${e.statusCode})"
                            } else {
                                "Hata: Geofence eklenemedi"
                            }
                            recordSystemStatus(context, detail)
                        }
                } catch (e: Exception) {
                    Log.e(TAG, "Exception in registerGeofences", e)
                    prefs.edit().putBoolean(KEY_IS_GEOFENCE_ACTIVE, false).apply()
                    recordSystemStatus(context, "Hata: ${e.message}")
                }
            }

            // One-time cleanup of legacy geofences chained before addGeofences to avoid racing on the same pendingIntent
            if (!prefs.getBoolean(KEY_LEGACY_GEOFENCES_CLEANED_V2, false)) {
                val wasTempLocked = isTempLocationLocked(context)
                geofencingClient.removeGeofences(pendingIntent)
                    .addOnCompleteListener {
                        prefs.edit().putBoolean(KEY_LEGACY_GEOFENCES_CLEANED_V2, true).apply()
                        if (wasTempLocked) {
                            val lat = prefs.getFloat(KEY_TEMP_LOCATION_LAT, 0f).toDouble()
                            val lon = prefs.getFloat(KEY_TEMP_LOCATION_LON, 0f).toDouble()
                            if (lat != 0.0 && lon != 0.0) {
                                lockCurrentLocationAndSilence(context, lat, lon)
                            }
                        }
                        registerGeofences()
                    }
            } else {
                // Remove only stale IDs that are no longer in the active list; matching IDs are replaced atomically
                val previouslyRegistered = prefs.getStringSet(KEY_REGISTERED_GEOFENCE_IDS, emptySet()) ?: emptySet()
                val staleIds = previouslyRegistered - newRegisteredIds
                if (staleIds.isNotEmpty()) {
                    geofencingClient.removeGeofences(staleIds.toList())
                }
                registerGeofences()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in addMosqueGeofences", e)
            prefs.edit().putBoolean(KEY_IS_GEOFENCE_ACTIVE, false).apply()
            recordSystemStatus(context, "Hata: ${e.message}")
        }
    }

    /**
     * Removes mosque geofences by ID list rather than pendingIntent to protect temporary location lock.
     */
    fun removeMosqueGeofences(context: Context) {
        try {
            val prefs = getPrefs(context)
            val geofencingClient = LocationServices.getGeofencingClient(context)
            val registeredIds = prefs.getStringSet(KEY_REGISTERED_GEOFENCE_IDS, emptySet()) ?: emptySet()

            if (registeredIds.isNotEmpty()) {
                geofencingClient.removeGeofences(registeredIds.toList())
                    .addOnSuccessListener {
                        Log.d(TAG, "Mosque geofences removed successfully by IDs ($registeredIds).")
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Failed removing mosque geofences by IDs", e)
                    }
            }

            prefs.edit()
                .putBoolean(KEY_IS_GEOFENCE_ACTIVE, false)
                .remove(KEY_ACTIVE_MOSQUE_NAME)
                .remove(KEY_REGISTERED_GEOFENCE_IDS)
                .apply()
            clearInsideMosqueIds(context)
        } catch (e: Exception) {
            Log.e(TAG, "Exception in removeMosqueGeofences", e)
        }
    }

    /**
     * Shared synchronization entry point.
     * Checks if Mosque Mode is enabled and has active mosques.
     * If enabled: registers geofences.
     * If disabled or no mosques: cleans up registered mosque geofences.
     */
    suspend fun syncMosqueGeofences(context: Context) = withContext(Dispatchers.IO) {
        try {
            val db = AppDatabase.getInstance(context)
            val settings = db.alarmSettingsDao().getSettings()
            val isEnabled = settings?.mosqueModeEnabled ?: true
            val activeMosques = if (isEnabled) db.mosqueDao().getActiveMosques() else emptyList()

            if (isEnabled && activeMosques.isNotEmpty()) {
                val refLoc = if (activeMosques.size > MAX_ACTIVE_GEOFENCES) {
                    getLastLocationQuick(context, timeoutMs = 1000L)
                } else {
                    null
                }
                if (refLoc != null) {
                    getPrefs(context).edit()
                        .putFloat(KEY_LAST_SYNC_LAT, refLoc.latitude.toFloat())
                        .putFloat(KEY_LAST_SYNC_LON, refLoc.longitude.toFloat())
                        .apply()
                }
                val selected = selectMosquesForGeofencing(
                    mosques = activeMosques,
                    refLat = refLoc?.latitude,
                    refLon = refLoc?.longitude,
                    limit = MAX_ACTIVE_GEOFENCES
                )
                addMosqueGeofences(
                    context = context,
                    mosques = selected,
                    expirationMillis = Geofence.NEVER_EXPIRE,
                    totalActiveCount = activeMosques.size
                )
            } else {
                removeMosqueGeofences(context)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in syncMosqueGeofences", e)
        }
    }

    /**
     * Reconciles silence state across time-based silence, mosque mode safety timeout,
     * and temporary location lock exit geofence (e.g. after reboot or app resume).
     */
    const val SAFETY_TIMEOUT_MIN_REMAINING_MILLIS = 30 * 60 * 1000L
    const val SAFETY_TIMEOUT_EXTEND_MILLIS = 45 * 60 * 1000L

    internal fun resolveSafetyTimeoutMillis(
        nowMillis: Long,
        savedTimeoutMillis: Long
    ): Long? {
        return when {
            savedTimeoutMillis <= nowMillis -> nowMillis + DEFAULT_SAFETY_TIMEOUT_MILLIS
            (savedTimeoutMillis - nowMillis) < SAFETY_TIMEOUT_MIN_REMAINING_MILLIS ->
                nowMillis + SAFETY_TIMEOUT_EXTEND_MILLIS
            else -> null
        }
    }

    suspend fun reconcileSilenceState(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        forceReregisterTempGeofence: Boolean = false
    ) = withContext(Dispatchers.IO) {
        try {
            // 1. Time-based silence session
            if (PrayerTimeSilenceManager.isSessionActiveRaw(context)) {
                val endMillis = PrayerTimeSilenceManager.getRawActiveEndMillis(context)
                val prayerName = PrayerTimeSilenceManager.getRawActivePrayerName(context) ?: "Namaz Vakti"
                if (endMillis > 0L && nowMillis >= endMillis) {
                    PrayerTimeSilenceManager.endSilenceSession(
                        context = context,
                        reason = "Süre doldu (yeniden eşitleme)"
                    )
                } else if (endMillis > nowMillis) {
                    PrayerTimeSilenceManager.scheduleEndAlarm(context, endMillis, prayerName)
                }
            }

            // 2. Mosque mode safety timeout
            val prefs = getPrefs(context)
            noteUnmuteOutsideApp(context, nowMillis)
            val mutedByMosque = prefs.getBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)
            val tempLocked = isTempLocationLocked(context)
            if (mutedByMosque && !tempLocked) {
                val savedTimeout = prefs.getLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, 0L)
                val savedPrayer = prefs.getString(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_PRAYER_NAME, null) ?: "Namaz"
                val effectiveTimeout = if (savedTimeout > 0L) {
                    savedTimeout
                } else {
                    val lastMute = prefs.getLong(KEY_LAST_MUTE_TIME_MILLIS, 0L)
                    lastMute + DEFAULT_SAFETY_TIMEOUT_MILLIS
                }
                if (nowMillis >= effectiveTimeout) {
                    clearInsideMosqueIds(context)
                    restoreDeviceSound(
                        context = context,
                        reason = "Güvenlik zaman aşımı (yeniden eşitleme)"
                    )
                    MosqueModeAlarmReceiver.cancelSafetyTimeout(context)
                } else {
                    MosqueModeAlarmReceiver.scheduleSafetyTimeout(context, effectiveTimeout, savedPrayer)
                }
            }

            // 3. Temp location lock: re-register exit geofence without modifying ringer mode
            if (tempLocked) {
                SilenceController.reregisterTempExitGeofenceIfLocked(
                    context = context,
                    force = forceReregisterTempGeofence
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in reconcileSilenceState", e)
        }
    }

    enum class MuteDecision {
        MUTE,
        SKIP_USER_UNMUTED,
        ALREADY_MUTED
    }

    /**
     * Pure testable decision function for silencing device on mosque entry.
     */
    fun evaluateMuteDecision(
        alreadyMutedByApp: Boolean,
        currentRingerMode: Int,
        lastMutedMosqueId: Long,
        enteringMosqueId: Long,
        lastMuteTimeMillis: Long,
        currentTimeMillis: Long,
        forceSilence: Boolean = false
    ): MuteDecision {
        if (forceSilence) return MuteDecision.MUTE
        if (currentRingerMode != AudioManager.RINGER_MODE_NORMAL) {
            return if (alreadyMutedByApp) MuteDecision.ALREADY_MUTED else MuteDecision.MUTE
        }
        // Device is currently RINGER_MODE_NORMAL
        if (alreadyMutedByApp) {
            val isSameMosque = (lastMutedMosqueId == enteringMosqueId) && (enteringMosqueId > 0)
            val isWithin90Min = (currentTimeMillis - lastMuteTimeMillis) in 0..(90 * 60 * 1000L)
            if (isSameMosque && isWithin90Min) {
                // User intentionally unmuted for this mosque in the last 90 minutes
                return MuteDecision.SKIP_USER_UNMUTED
            }
            // Stale flag or different mosque: reset and re-mute
            return MuteDecision.MUTE
        }
        return MuteDecision.MUTE
    }

    /**
     * Safely silences device, verifying ringer mode modification.
     */
    fun silenceDevice(
        context: Context,
        vibrateOnly: Boolean = true,
        mosqueName: String? = null,
        mosqueId: Long? = null,
        forceSilence: Boolean = false,
        scheduleSafetyTimeoutIfMissing: Boolean = true
    ): Boolean {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (notificationManager?.isNotificationPolicyAccessGranted != true) {
                Log.w(TAG, "Notification policy access not granted! Skipping silenceDevice.")
                recordDiagnosticStatus(context, mosqueName ?: "Cami", "Rahatsız Etmeyin izni yok")
                return false
            }

            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            val currentRingerMode = audioManager.ringerMode
            val prefs = getPrefs(context)
            val alreadyMutedByApp = prefs.getBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)
            val lastMuteTime = prefs.getLong(KEY_LAST_MUTE_TIME_MILLIS, 0L)
            val lastMosqueId = prefs.getLong(KEY_LAST_MUTED_MOSQUE_ID, -1L)
            val manualUnmuteTime = prefs.getLong(KEY_MANUAL_UNMUTE_TIME_MILLIS, 0L)
            val manualUnmuteMosqueId = prefs.getLong(KEY_MANUAL_UNMUTE_MOSQUE_ID, -1L)
            val enteringId = mosqueId ?: -1L
            val now = System.currentTimeMillis()

            val decision = if (!forceSilence &&
                currentRingerMode == AudioManager.RINGER_MODE_NORMAL &&
                enteringId > 0 &&
                manualUnmuteMosqueId == enteringId &&
                (now - manualUnmuteTime) in 0..(90 * 60 * 1000L)
            ) {
                MuteDecision.SKIP_USER_UNMUTED
            } else {
                evaluateMuteDecision(
                    alreadyMutedByApp = alreadyMutedByApp,
                    currentRingerMode = currentRingerMode,
                    lastMutedMosqueId = lastMosqueId,
                    enteringMosqueId = enteringId,
                    lastMuteTimeMillis = lastMuteTime,
                    currentTimeMillis = now,
                    forceSilence = forceSilence
                )
            }

            when (decision) {
                MuteDecision.SKIP_USER_UNMUTED -> {
                    Log.d(TAG, "User manually unmuted within 90 minutes for $mosqueName. Skipping silence.")
                    recordDiagnosticStatus(context, mosqueName ?: "Cami", "Kullanıcı sesi açtığı için atlandı")
                    return false
                }
                MuteDecision.ALREADY_MUTED -> {
                    Log.d(TAG, "Device already muted by app in this session for $mosqueName.")
                    prefs.edit()
                        .putBoolean(KEY_IS_SILENCED, true)
                        .putString(KEY_ACTIVE_MOSQUE_NAME, mosqueName ?: "Cami")
                        .apply()
                    showMosqueActiveNotification(context, mosqueName ?: "Cami", vibrateOnly)
                    recordDiagnosticStatus(context, mosqueName ?: "Cami", "Zaten sessizde")
                    return true
                }
                MuteDecision.MUTE -> {
                    // If phone is already silent/vibrate prior to entry
                    if (currentRingerMode != AudioManager.RINGER_MODE_NORMAL && !forceSilence) {
                        if (PrayerTimeSilenceManager.isHoldingMute(context)) {
                            val sessionPrevMode = PrayerTimeSilenceManager.getPreviousRingerMode(context)
                            Log.d(TAG, "Phone is muted by time-based silence; taking over with mosque mode (prev=$sessionPrevMode).")
                            prefs.edit()
                                .putBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, true)
                                .putInt(KEY_PREVIOUS_RINGER_MODE, sessionPrevMode)
                                .putBoolean(KEY_IS_SILENCED, true)
                                .putString(KEY_ACTIVE_MOSQUE_NAME, mosqueName ?: "Cami")
                                .putLong(KEY_LAST_MUTE_TIME_MILLIS, now)
                                .putLong(KEY_LAST_MUTED_MOSQUE_ID, enteringId)
                                .apply()
                            if (scheduleSafetyTimeoutIfMissing && !isTempLocationLocked(context)) {
                                val savedTimeout = prefs.getLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, 0L)
                                val nextTimeout = resolveSafetyTimeoutMillis(now, savedTimeout)
                                if (nextTimeout != null) {
                                    MosqueModeAlarmReceiver.scheduleSafetyTimeout(
                                        context = context,
                                        timeoutMillis = nextTimeout,
                                        prayerName = mosqueName ?: "Namaz"
                                    )
                                }
                            }
                            showMosqueActiveNotification(context, mosqueName ?: "Cami", currentRingerMode == AudioManager.RINGER_MODE_VIBRATE)
                            recordDiagnosticStatus(context, mosqueName ?: "Cami", "Sessize alındı (vakit oturumu devralındı)")
                            return true
                        }
                        Log.d(TAG, "Phone already in silent/vibrate by user (ringerMode=$currentRingerMode). Preserving user mode.")
                        prefs.edit()
                            .putBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)
                            .putInt(KEY_PREVIOUS_RINGER_MODE, currentRingerMode)
                            .putBoolean(KEY_IS_SILENCED, true)
                            .putString(KEY_ACTIVE_MOSQUE_NAME, mosqueName ?: "Cami")
                            .apply()
                        showMosqueActiveNotification(context, mosqueName ?: "Cami", currentRingerMode == AudioManager.RINGER_MODE_VIBRATE)
                        recordDiagnosticStatus(context, mosqueName ?: "Cami", "Kullanıcı tercihi korundu")
                        return true
                    }

                    // Phone is NORMAL or forceSilence: mute device
                    val targetMode = if (vibrateOnly) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
                    audioManager.ringerMode = targetMode

                    val newMode = audioManager.ringerMode
                    if (newMode != AudioManager.RINGER_MODE_NORMAL || forceSilence) {
                        val editor = prefs.edit()
                            .putBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, true)
                            .putBoolean(KEY_IS_SILENCED, true)
                            .putString(KEY_ACTIVE_MOSQUE_NAME, mosqueName ?: "Cami")
                            .putLong(KEY_LAST_MUTE_TIME_MILLIS, now)
                            .putLong(KEY_LAST_MUTED_MOSQUE_ID, enteringId)
                        // Preserve original PREVIOUS_RINGER_MODE when already muted by app (e.g. forceSilence test button)
                        if (!(alreadyMutedByApp && currentRingerMode != AudioManager.RINGER_MODE_NORMAL)) {
                            editor.putInt(KEY_PREVIOUS_RINGER_MODE, currentRingerMode)
                        }
                        editor.apply()

                        if (scheduleSafetyTimeoutIfMissing && !forceSilence && !isTempLocationLocked(context)) {
                            val savedTimeout = prefs.getLong(MosqueModeAlarmReceiver.KEY_SAFETY_TIMEOUT_MILLIS, 0L)
                            val nextTimeout = resolveSafetyTimeoutMillis(now, savedTimeout)
                            if (nextTimeout != null) {
                                MosqueModeAlarmReceiver.scheduleSafetyTimeout(
                                    context = context,
                                    timeoutMillis = nextTimeout,
                                    prayerName = mosqueName ?: "Namaz"
                                )
                            }
                        }

                        triggerVibrationConfirmation(context)
                        showMosqueActiveNotification(context, mosqueName ?: "Cami", vibrateOnly)
                        recordDiagnosticStatus(context, mosqueName ?: "Cami", "Sessize alındı")
                        Log.d(TAG, "Device successfully silenced by Mosque Mode for $mosqueName (mode=$newMode)")
                        return true
                    } else {
                        Log.w(TAG, "Failed to change ringer mode away from NORMAL!")
                        recordDiagnosticStatus(context, mosqueName ?: "Cami", "Hata: Ses modu değiştirilemedi")
                        return false
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in silenceDevice", e)
            recordDiagnosticStatus(context, mosqueName ?: "Cami", "Hata: ${e.message}")
            return false
        }
    }

    /**
     * Records that the user explicitly restored sound via manual action for the currently active mosque
     * so fallback checks do not immediately re-mute within 90 minutes.
     */
    fun recordManualUnmute(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        try {
            val prefs = getPrefs(context)
            val lastMosqueId = prefs.getLong(KEY_LAST_MUTED_MOSQUE_ID, -1L)
            if (lastMosqueId > 0L) {
                prefs.edit()
                    .putLong(KEY_MANUAL_UNMUTE_MOSQUE_ID, lastMosqueId)
                    .putLong(KEY_MANUAL_UNMUTE_TIME_MILLIS, nowMillis)
                    .apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error recording manual unmute", e)
        }
    }

    /**
     * Restores device sound when exiting mosque, respecting temp location lock and user preferences.
     */
    fun restoreDeviceSound(context: Context, reason: String = "Cami alanından çıkıldı"): Boolean {
        try {
            if (isTempLocationLocked(context)) {
                Log.d(TAG, "Temp location is currently locked, ignoring restoreDeviceSound ($reason)")
                return false
            }

            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            val prefs = getPrefs(context)
            val isMutedByMosque = prefs.getBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)
            val previousRingerMode = prefs.getInt(KEY_PREVIOUS_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)

            Log.d(TAG, "restoreDeviceSound called ($reason). IS_MUTED_BY_MOSQUE_MODE=$isMutedByMosque, PREVIOUS_RINGER_MODE=$previousRingerMode")

            if (!isMutedByMosque) {
                prefs.edit()
                    .putBoolean(KEY_IS_SILENCED, false)
                    .remove(KEY_ACTIVE_MOSQUE_NAME)
                    .apply()
                dismissMosqueActiveNotification(context)
                recordDiagnosticStatus(context, "Cami", "Ses açıldı (Kullanıcı tercihi)")
                return true
            }

            if (!PrayerTimeSilenceManager.isHoldingMute(context)) {
                audioManager.ringerMode = previousRingerMode
            }

            prefs.edit()
                .putBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)
                .putBoolean(KEY_IS_SILENCED, false)
                .remove(KEY_ACTIVE_MOSQUE_NAME)
                .apply()

            MosqueModeAlarmReceiver.cancelSafetyTimeout(context)
            dismissMosqueActiveNotification(context)
            recordDiagnosticStatus(context, "Cami", "Ses açıldı")
            Log.d(TAG, "Device sound restored ($reason)")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Exception in restoreDeviceSound", e)
            return false
        }
    }

    fun simulateGeofenceEnter(context: Context, mosqueName: String = "Sultanahmet Camii (Test)"): Pair<Boolean, String> {
        if (!hasNotificationPolicyAccess(context)) {
            return Pair(false, "Rahatsız Etmeyin (DND) izni gerekli. Lütfen 3. Adım iznini veriniz.")
        }
        val silenced = silenceDevice(context, vibrateOnly = true, mosqueName = mosqueName, forceSilence = true)
        return if (silenced) {
            Pair(true, "Test Başarılı: Camiye giriş algılandı, telefon sessize alındı")
        } else {
            Pair(false, "Cihaz sessize alınamadı, lütfen izinleri kontrol ediniz.")
        }
    }

    fun simulateGeofenceExit(context: Context, mosqueName: String = "Sultanahmet Camii (Test)"): Pair<Boolean, String> {
        val restored = restoreDeviceSound(context, reason = "$mosqueName alanından çıkış simülasyonu yapıldı")
        return if (restored) {
            Pair(true, "Test Başarılı: Camiden çıkış algılandı, ses açıldı")
        } else {
            Pair(false, "Cihaz sesi açılamadı.")
        }
    }

    fun scheduleTestWakeupAlarm(context: Context): Pair<Boolean, String> {
        return try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                ?: return Pair(false, "AlarmManager servisi alınamadı.")

            val intent = Intent(context, GeofenceBroadcastReceiver::class.java).apply {
                action = GeofenceBroadcastReceiver.ACTION_TEST_WAKEUP
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, 9902, intent, flags)
            val triggerTime = System.currentTimeMillis() + 5000L

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            } else {
                alarmManager.setExact(android.app.AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
            Pair(true, "Test Alarmı Kuruldu: 5 saniye içinde bildirim ile zaman sınırlı sanal çit uyanması raporlanacak.")
        } catch (e: Exception) {
            Log.e(TAG, "Error scheduling test wakeup alarm", e)
            Pair(false, "Test alarmı kurulamadı: ${e.message}")
        }
    }

    fun getGeofencePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        return PendingIntent.getBroadcast(context, REQUEST_CODE_GEOFENCE, intent, flags)
    }

    private fun triggerVibrationConfirmation(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 200, 100, 300), -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(longArrayOf(0, 200, 100, 300), -1)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error vibrating", e)
        }
    }

    private fun showMosqueActiveNotification(context: Context, mosqueName: String, vibrateOnly: Boolean) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID_MOSQUE_MODE,
                    "Cami Modu",
                    NotificationManager.IMPORTANCE_LOW
                )
                manager.createNotificationChannel(channel)
            }

            fun quickAction(requestCode: Int, quickActionName: String): PendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                Intent(context, QuickSilenceBroadcastReceiver::class.java).apply { action = quickActionName },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val modeText = if (vibrateOnly) "Titreşim moduna" else "Sessiz moda"
            val isLocationLock = mosqueName.startsWith("Konum Kilidi")
            val notification = NotificationCompat.Builder(context, CHANNEL_ID_MOSQUE_MODE)
                .setSmallIcon(R.drawable.ic_stat_silent)
                .setColor(ContextCompat.getColor(context, R.color.brand_primary))
                .setContentTitle("Cami Modu Devrede")
                .setContentText("$mosqueName • $modeText alındı.")
                .setOngoing(true)
                .addAction(R.drawable.ic_stat_crescent, "Sesi aç", quickAction(7731, QuickSilenceBroadcastReceiver.ACTION_UNMUTE))
                .apply {
                    if (!isLocationLock) {
                        addAction(
                            R.drawable.ic_stat_silent,
                            "Burada sessize alma",
                            quickAction(7732, QuickSilenceBroadcastReceiver.ACTION_NEVER_SILENCE_HERE)
                        )
                    }
                }
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()

            manager.notify(NOTIFICATION_ID_MOSQUE_ACTIVE, notification)
        } catch (e: Exception) {
            Log.e(TAG, "Error showing mosque notification", e)
        }
    }

    fun dismissMosqueActiveNotification(context: Context) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(NOTIFICATION_ID_MOSQUE_ACTIVE)
        } catch (e: Exception) {
            Log.e(TAG, "Error dismissing notification", e)
        }
    }

    /**
     * Temporary location lock (60m).
     */
    fun isTempLocationLocked(context: Context): Boolean {
        return try {
            getPrefs(context).getBoolean(KEY_IS_TEMP_LOCATION_LOCKED, false)
        } catch (e: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun lockCurrentLocationAndSilence(
        context: Context,
        latitude: Double,
        longitude: Double,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        if (!hasNotificationPolicyAccess(context)) {
            onResult?.invoke(false, "Rahatsız Etmeyin (DND) izni gerekli!")
            return
        }

        try {
            val geofencingClient = LocationServices.getGeofencingClient(context)

            val geofence = Geofence.Builder()
                .setRequestId(GEOFENCE_ID_TEMP_LOCATION)
                .setCircularRegion(latitude, longitude, TEMP_LOCATION_RADIUS_METERS)
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_EXIT)
                .build()

            val request = GeofencingRequest.Builder()
                .setInitialTrigger(0)
                .addGeofence(geofence)
                .build()

            val pendingIntent = getGeofencePendingIntent(context)

            geofencingClient.addGeofences(request, pendingIntent)
                .addOnSuccessListener {
                    getPrefs(context).edit()
                        .putBoolean(KEY_IS_TEMP_LOCATION_LOCKED, true)
                        .putFloat(KEY_TEMP_LOCATION_LAT, latitude.toFloat())
                        .putFloat(KEY_TEMP_LOCATION_LON, longitude.toFloat())
                        .apply()

                    silenceDevice(
                        context = context,
                        vibrateOnly = true,
                        mosqueName = "Konum Kilidi (60m)",
                        scheduleSafetyTimeoutIfMissing = false
                    )
                    onResult?.invoke(true, "Konum kilitlendi ve sessize alındı. 60m uzaklaşınca ses açılacak.")
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Geofence lock failed, applying direct silence fallback", e)
                    silenceDevice(
                        context = context,
                        vibrateOnly = true,
                        mosqueName = "Konum Kilidi",
                        scheduleSafetyTimeoutIfMissing = false
                    )
                    getPrefs(context).edit().putBoolean(KEY_IS_TEMP_LOCATION_LOCKED, true).apply()
                    onResult?.invoke(true, "Telefon sessize alındı.")
                }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in lockCurrentLocationAndSilence", e)
            onResult?.invoke(false, "İşlem sırasında hata oluştu: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun lockCurrentLocationAndSilence(
        context: Context,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        if (!hasNotificationPolicyAccess(context)) {
            onResult?.invoke(false, "Rahatsız Etmeyin (DND) izni gerekli!")
            return
        }

        val location = getCurrentLocationWithFallback(context)
        if (location != null) {
            lockCurrentLocationAndSilence(context, location.latitude, location.longitude, onResult)
        } else {
            silenceDevice(
                context = context,
                vibrateOnly = true,
                mosqueName = "Konum Kilidi",
                scheduleSafetyTimeoutIfMissing = false
            )
            getPrefs(context).edit().putBoolean(KEY_IS_TEMP_LOCATION_LOCKED, true).apply()
            onResult?.invoke(true, "Konum alınamadı, ancak telefon güvenle sessize alındı.")
        }
    }

    fun unlockCurrentLocationAndRestore(
        context: Context,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        try {
            val geofencingClient = LocationServices.getGeofencingClient(context)

            geofencingClient.removeGeofences(listOf(GEOFENCE_ID_TEMP_LOCATION))

            getPrefs(context).edit()
                .putBoolean(KEY_IS_TEMP_LOCATION_LOCKED, false)
                .remove(KEY_TEMP_LOCATION_LAT)
                .remove(KEY_TEMP_LOCATION_LON)
                .apply()

            restoreDeviceSound(context, "Konum kilidi kaldırıldı")
            onResult?.invoke(true, "Konum kilidi kaldırıldı, ses normale döndü.")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in unlockCurrentLocationAndRestore", e)
            onResult?.invoke(false, "Sesi açma sırasında hata oluştu.")
        }
    }
}
