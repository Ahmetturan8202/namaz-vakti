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
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.location.Location
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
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
import kotlin.coroutines.resume

/**
 * Singleton / Helper class for managing Mosque Geofencing operations.
 * Separates system services and GeofencingClient from the UI/ViewModel.
 * All operations are wrapped in safe try-catch blocks.
 */
object MosqueGeofenceManager {

    private const val TAG = "MosqueGeofenceManager"
    private const val PREFS_NAME = "smart_mosque_mode_prefs"
    // Kural 1: Kullanıcı Tercihini Koruma (isMutedByApp Durum Bayrakları)
    const val KEY_IS_MUTED_BY_MOSQUE_MODE = "IS_MUTED_BY_MOSQUE_MODE"
    const val KEY_PREVIOUS_RINGER_MODE = "PREVIOUS_RINGER_MODE"

    const val KEY_IS_GEOFENCE_ACTIVE = "key_is_geofence_active"
    const val KEY_IS_SILENCED = "key_is_silenced"
    const val KEY_ORIGINAL_RINGER_MODE = "key_original_ringer_mode"
    const val KEY_ACTIVE_MOSQUE_NAME = "key_active_mosque_name"
    const val KEY_GEOFENCE_RADIUS = "key_geofence_radius"
    const val KEY_GEOFENCE_DWELL_SECONDS = "key_geofence_dwell_seconds"

    // Kural 1: Geçici Konum Kilidi (Bulunduğum Bölgeden Ayrılana Kadar Sessize Al)
    const val GEOFENCE_ID_TEMP_LOCATION = "TEMP_CURRENT_LOCATION"
    const val KEY_IS_TEMP_LOCATION_LOCKED = "key_is_temp_location_locked"
    const val KEY_TEMP_LOCATION_LAT = "key_temp_location_lat"
    const val KEY_TEMP_LOCATION_LON = "key_temp_location_lon"
    const val TEMP_LOCATION_RADIUS_METERS = 60f // 60 metrelik geçici sanal çit

    const val DEFAULT_GEOFENCE_RADIUS = 35f // Varsayılan 35 metre (Cami ve avlu)
    const val DEFAULT_GEOFENCE_DWELL_SECONDS = 30 // Varsayılan 30 saniye bekleme süresi

    const val CHANNEL_ID_MOSQUE_MODE = "channel_mosque_mode_status"
    const val NOTIFICATION_ID_MOSQUE_ACTIVE = 7701
    const val REQUEST_CODE_GEOFENCE = 8801

    fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getGeofenceRadius(context: Context): Float {
        return try {
            getPrefs(context).getFloat(KEY_GEOFENCE_RADIUS, DEFAULT_GEOFENCE_RADIUS)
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
     * Yurt dışı cihazlar ve kapalı alanlar için Çift Hassasiyetli Konum İstegi (GPS + Network Fallback):
     * 1. PRIORITY_HIGH_ACCURACY (GPS) çağrısı yapılır ve 5 saniye zaman aşımı (timeout) uygulanır.
     * 2. Eğer 5 saniye içinde sonuç alınamazsa otomatik olarak Priority.PRIORITY_BALANCED_POWER_ACCURACY
     *    (Hücresel Baz İstasyonu / Wi-Fi / Ağ Konumu) ile yedek konum çekilir.
     * 3. Eğer balanced çağrısı da yanıt vermezse fusedLocationClient.lastLocation (Son Bilinen Konum) kontrol edilir.
     */
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocationWithFallback(context: Context): Location? = withContext(Dispatchers.IO) {
        if (!hasFineLocationPermission(context) && !hasCoarseLocationPermission(context)) {
            Log.w(TAG, "Location permissions not granted, skipping location fetch.")
            return@withContext null
        }

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)

        // 1. Aşama: GPS (PRIORITY_HIGH_ACCURACY) ile 5 saniyelik istek
        val gpsLocation: Location? = try {
            withTimeoutOrNull(5000L) {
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
            Log.d(TAG, "Location obtained via PRIORITY_HIGH_ACCURACY (GPS): lat=${gpsLocation.latitude}, lon=${gpsLocation.longitude}, acc=${gpsLocation.accuracy}m")
            return@withContext gpsLocation
        }

        Log.w(TAG, "GPS (HIGH_ACCURACY) 5 saniyede yanıt vermedi veya null döndü. Hücresel/Ağ konumuna (PRIORITY_BALANCED_POWER_ACCURACY) geçiliyor...")

        // 2. Aşama: Hücresel / Wi-Fi / Ağ konumu (PRIORITY_BALANCED_POWER_ACCURACY) ile 5 saniyelik yedek istek
        val networkLocation: Location? = try {
            withTimeoutOrNull(5000L) {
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
            Log.d(TAG, "Location obtained via PRIORITY_BALANCED_POWER_ACCURACY (Network/Cell): lat=${networkLocation.latitude}, lon=${networkLocation.longitude}, acc=${networkLocation.accuracy}m")
            return@withContext networkLocation
        }

        Log.w(TAG, "Ağ konumu da yanıt vermedi. Son bilinen konuma (lastLocation) başvuruluyor...")

        // 3. Aşama: Son Bilinen Konum (lastLocation) Fallback Güvencesi
        val lastLocation: Location? = try {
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
        } catch (e: Exception) {
            Log.w(TAG, "Exception fetching lastLocation", e)
            null
        }

        if (lastLocation != null) {
            Log.d(TAG, "Location obtained via lastLocation fallback: lat=${lastLocation.latitude}, lon=${lastLocation.longitude}")
            return@withContext lastLocation
        }

        Log.e(TAG, "Tüm konum alma yöntemleri (GPS -> Ağ/Hücresel -> Son Bilinen Konum) başarısız oldu.")
        null
    }

    /**
     * Adds geofences around the registered mosques.
     * All calls are protected inside try-catch.
     *
     * Kural 1 Güvenliği:
     * - Varsayılan yarıçap: 35 metre (sadece cami binasını ve avlusunu kapsar).
     * - Tetikleyici: INITIAL_TRIGGER_DWELL ve GEOFENCE_TRANSITION_DWELL.
     * - Bekleme süresi: 30 saniye (.setLoiteringDelay(30000)).
     */
    @SuppressLint("MissingPermission")
    fun addMosqueGeofences(
        context: Context,
        mosques: List<MosqueEntity>,
        expirationMillis: Long = Geofence.NEVER_EXPIRE
    ) {
        if (mosques.isEmpty()) {
            Log.d(TAG, "No mosques to register in Geofence.")
            return
        }

        if (!hasFineLocationPermission(context)) {
            Log.w(TAG, "Fine location not granted, cannot add geofence")
            return
        }

        try {
            val geofencingClient = LocationServices.getGeofencingClient(context)
            val configuredRadius = getGeofenceRadius(context).coerceAtLeast(35f)
            val dwellMillis = 20000 // 20 saniye bekleme süresi (Dwell)

            val geofenceList = mosques.map { mosque ->
                Geofence.Builder()
                    .setRequestId("mosque_${mosque.id}_${mosque.name}")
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
                    .setLoiteringDelay(dwellMillis)
                    .build()
            }

            val geofencingRequest = GeofencingRequest.Builder()
                .setInitialTrigger(
                    GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_DWELL
                )
                .addGeofences(geofenceList)
                .build()

            val pendingIntent = getGeofencePendingIntent(context)

            geofencingClient.addGeofences(geofencingRequest, pendingIntent)
                .addOnSuccessListener {
                    Log.d(TAG, "Geofences successfully registered for ${geofenceList.size} mosques (radius=${configuredRadius}m, loiteringDelay=20s, initialTrigger=ENTER|DWELL).")
                    getPrefs(context).edit()
                        .putBoolean(KEY_IS_GEOFENCE_ACTIVE, true)
                        .apply()
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed to register geofences", e)
                }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in addMosqueGeofences", e)
        }
    }

    /**
     * Removes all geofences from GeofencingClient.
     */
    fun removeMosqueGeofences(context: Context) {
        try {
            val geofencingClient = LocationServices.getGeofencingClient(context)
            val pendingIntent = getGeofencePendingIntent(context)

            geofencingClient.removeGeofences(pendingIntent)
                .addOnSuccessListener {
                    Log.d(TAG, "Geofences removed successfully.")
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed removing geofences", e)
                }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in removeMosqueGeofences", e)
        }

        try {
            getPrefs(context).edit()
                .putBoolean(KEY_IS_GEOFENCE_ACTIVE, false)
                .remove(KEY_ACTIVE_MOSQUE_NAME)
                .apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error updating prefs in removeMosqueGeofences", e)
        }
    }

    /**
     * Safely silences the device when enter/dwell is triggered and conditions match.
     * Adheres to Rule 1:
     * 1. Girişte Durum Tespiti ve Bayrak Kaydı:
     * - Eğer bu cami oturumunda telefon zaten uygulama tarafından sessize alınmışsa (alreadyMutedByApp == true),
     *   bayrağı ve PREVIOUS_RINGER_MODE değerini ASLA bozma, koru (DWELL veya peş peşe tetiklenen geofence'lerde sıfırlanmayı önler).
     * - Eğer currentMode != AudioManager.RINGER_MODE_NORMAL ise (kullanıcı zaten kendisi sessize veya titreşime almışsa):
     *   Uygulama kesinlikle ses moduna dokunmasın ve SharedPreferences içine IS_MUTED_BY_MOSQUE_MODE = false olarak kaydetsin.
     * - Eğer currentMode == AudioManager.RINGER_MODE_NORMAL ise (Telefon sesliyse):
     *   Uygulama telefonu sessize alsın, o anki orijinal modu PREVIOUS_RINGER_MODE olarak kaydetsin
     *   ve IS_MUTED_BY_MOSQUE_MODE = true bayrağını set etsin.
     */
    fun silenceDevice(
        context: Context,
        vibrateOnly: Boolean = true,
        mosqueName: String? = null,
        forceSilence: Boolean = false
    ): Boolean {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (notificationManager?.isNotificationPolicyAccessGranted != true) {
                Log.w(TAG, "Notification policy access not granted! Skipping silenceDevice.")
                return false
            }

            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            val currentRingerMode = audioManager.ringerMode
            val prefs = getPrefs(context)
            val alreadyMutedByApp = prefs.getBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)

            // KRİTİK KORUMA: Eğer telefon bu oturumda zaten uygulama tarafından sessize alınmışsa
            // (Örn: ENTER sonrası gelen 30 sn DWELL olayında veya peş peşe geofence tetiklenmelerinde):
            // ringerMode şu an sessiz/titreşim olsa dahi IS_MUTED_BY_MOSQUE_MODE bayrağını false yapma!
            if (alreadyMutedByApp) {
                Log.d(TAG, "Cihaz bu cami oturumunda zaten uygulama tarafından sessize alınmış. IS_MUTED_BY_MOSQUE_MODE=true ve PREVIOUS_RINGER_MODE korunuyor.")
                prefs.edit()
                    .putBoolean(KEY_IS_SILENCED, true)
                    .putString(KEY_ACTIVE_MOSQUE_NAME, mosqueName ?: "Cami")
                    .apply()
                showMosqueActiveNotification(context, mosqueName ?: "Cami", vibrateOnly)
                return true
            }

            // 1. Camiye Girişte: Kullanıcı telefonunu ZATEN kendisi sessize veya titreşime almışsa
            if (currentRingerMode != AudioManager.RINGER_MODE_NORMAL && !forceSilence) {
                Log.d(TAG, "Girişte telefon zaten kullanıcı tarafından sessizde/titreşimde bırakılmış (ringerMode=$currentRingerMode). Kendi tercihi korunuyor: IS_MUTED_BY_MOSQUE_MODE=false.")
                prefs.edit()
                    .putBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)
                    .putInt(KEY_PREVIOUS_RINGER_MODE, currentRingerMode)
                    .putBoolean(KEY_IS_SILENCED, true)
                    .putString(KEY_ACTIVE_MOSQUE_NAME, mosqueName ?: "Cami")
                    .apply()

                showMosqueActiveNotification(context, mosqueName ?: "Cami", currentRingerMode == AudioManager.RINGER_MODE_VIBRATE)
                return true
            }

            // 2. Telefon SESLİ (RINGER_MODE_NORMAL) moddaysa:
            Log.d(TAG, "Girişte telefon SESLİ modda tespit edildi (RINGER_MODE_NORMAL). PREVIOUS_RINGER_MODE kaydedilip sessize alınıyor: IS_MUTED_BY_MOSQUE_MODE=true.")
            prefs.edit()
                .putBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, true)
                .putInt(KEY_PREVIOUS_RINGER_MODE, currentRingerMode) // RINGER_MODE_NORMAL
                .apply()

            val targetMode = if (vibrateOnly) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
            audioManager.ringerMode = targetMode

            prefs.edit()
                .putBoolean(KEY_IS_SILENCED, true)
                .putString(KEY_ACTIVE_MOSQUE_NAME, mosqueName ?: "Cami")
                .apply()

            triggerVibrationConfirmation(context)
            showMosqueActiveNotification(context, mosqueName ?: "Cami", vibrateOnly)
            Log.d(TAG, "Device silenced successfully by Mosque Mode (IS_MUTED_BY_MOSQUE_MODE=true) for $mosqueName")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Exception in silenceDevice", e)
            return false
        }
    }

    /**
     * 2. Çıkışta Güvenli Eski Hale Döndürme (EXIT):
     * Cami alanından çıkıldığında (GEOFENCE_TRANSITION_EXIT):
     * - IS_MUTED_BY_MOSQUE_MODE değerini oku.
     * - Eğer true ise: Telefonun sesini kaydettiğimiz eski moda (PREVIOUS_RINGER_MODE, varsayılan RINGER_MODE_NORMAL) geri getir
     *   ve IS_MUTED_BY_MOSQUE_MODE = false yapıp bayrağı sıfırla.
     * - Eğer false ise: Telefonun ses moduna ASLA DOKUNMA, olduğu gibi bırak!
     */
    fun restoreDeviceSound(context: Context, reason: String = "Cami alanından çıkıldı"): Boolean {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            val prefs = getPrefs(context)
            val isMutedByMosque = prefs.getBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)
            val previousRingerMode = prefs.getInt(KEY_PREVIOUS_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)

            Log.d(TAG, "restoreDeviceSound çağrıldı ($reason). IS_MUTED_BY_MOSQUE_MODE=$isMutedByMosque, PREVIOUS_RINGER_MODE=$previousRingerMode")

            // 2. Eğer IS_MUTED_BY_MOSQUE_MODE false ise:
            // (Yani kullanıcı zaten camiye girmeden önce telefonunu kendisi sessizde kullanıyorduysa):
            // Telefonun ses moduna ASLA DOKUNMA, olduğu gibi bırak!
            if (!isMutedByMosque) {
                Log.d(TAG, "IS_MUTED_BY_MOSQUE_MODE false olduğu için ses moduna ASLA DOKUNULMADI (Kullanıcı tercihi korundu).")
                prefs.edit()
                    .putBoolean(KEY_IS_SILENCED, false)
                    .remove(KEY_ACTIVE_MOSQUE_NAME)
                    .apply()
                dismissMosqueActiveNotification(context)
                return true
            }

            // 1. Eğer IS_MUTED_BY_MOSQUE_MODE true ise:
            // (Yani camiye girerken telefon sesliydi ve sesi bu uygulama kıstıysa):
            // Eğer ayrı vakit-bazlı sessizlik oturumu halen aktifse ringer modunu erken açma:
            if (!PrayerTimeSilenceManager.isHoldingMute(context)) {
                audioManager.ringerMode = previousRingerMode
            } else {
                Log.d(TAG, "Vakit bazlı sessizlik oturumu halen aktif olduğu için ses şimdilik açılmadı. ($reason)")
            }

            // IS_MUTED_BY_MOSQUE_MODE = false yapıp bayrağı sıfırla:
            prefs.edit()
                .putBoolean(KEY_IS_MUTED_BY_MOSQUE_MODE, false)
                .putBoolean(KEY_IS_SILENCED, false)
                .remove(KEY_ACTIVE_MOSQUE_NAME)
                .apply()

            dismissMosqueActiveNotification(context)
            Log.d(TAG, "Telefon sesi kontrol edildi ve IS_MUTED_BY_MOSQUE_MODE sıfırlandı. ($reason)")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Exception in restoreDeviceSound", e)
            return false
        }
    }

    /**
     * Simulation Method 1: Simulates entering a mosque without waiting for GPS / Geofence.
     */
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

    /**
     * Simulation Method 2: Simulates exiting the mosque and restores normal ringer mode.
     */
    fun simulateGeofenceExit(context: Context, mosqueName: String = "Sultanahmet Camii (Test)"): Pair<Boolean, String> {
        val restored = restoreDeviceSound(context, reason = "$mosqueName alanından çıkış simülasyonu yapıldı")
        return if (restored) {
            Pair(true, "Test Başarılı: Camiden çıkış algılandı, ses açıldı")
        } else {
            Pair(false, "Cihaz sesi açılamadı.")
        }
    }

    /**
     * Simulation Method 3: Schedules an AlarmManager exact alarm for 5 seconds later
     * to verify the 20-minute wake-up mechanism.
     */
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

            val modeText = if (vibrateOnly) "Titreşim Modu" else "Sessiz Mod"
            val notification = NotificationCompat.Builder(context, CHANNEL_ID_MOSQUE_MODE)
                .setSmallIcon(com.example.R.drawable.ic_stat_silent)
                .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
                .setContentTitle("🕌 Cami Modu Devrede")
                .setContentText("$mosqueName içinde olduğunuz tespit edildi. Telefon $modeText'na alındı.")
                .setOngoing(true)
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
     * Kural 1: 'Buradan Ayrılana Kadar Sessize Al'
     * Kullanıcının anlık konumuna 60 metrelik geçici sanal çit (TEMP_CURRENT_LOCATION) kurar
     * ve telefonu sessize/titreşime alır.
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
                .setInitialTrigger(0) // Çıkış beklenir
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

                    silenceDevice(context, vibrateOnly = true, mosqueName = "Konum Kilidi (60m)")
                    onResult?.invoke(true, "Konum kilitlendi ve sessize alındı. 60m uzaklaşınca ses açılacak.")
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Geofence lock failed, applying direct silence fallback", e)
                    silenceDevice(context, vibrateOnly = true, mosqueName = "Konum Kilidi")
                    getPrefs(context).edit().putBoolean(KEY_IS_TEMP_LOCATION_LOCKED, true).apply()
                    onResult?.invoke(true, "Telefon sessize alındı.")
                }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in lockCurrentLocationAndSilence", e)
            onResult?.invoke(false, "İşlem sırasında hata oluştu: ${e.message}")
        }
    }

    /**
     * Yurt dışı cihazlar ve kapalı alanlar için Çift Hassasiyetli Konum Fallback'li Geçici Konum Kilidi:
     * Önce getCurrentLocationWithFallback ile konum arar (GPS -> Ağ -> lastLocation).
     * Konum alınabilirse 60 metrelik sanal çit kurar, alınamazsa doğrudan sessize alarak güvenli fallback sağlar.
     */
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
            // Konum alınamazsa kullanıcıyı mağdur etmemek için doğrudan sessize al
            silenceDevice(context, vibrateOnly = true, mosqueName = "Konum Kilidi")
            getPrefs(context).edit().putBoolean(KEY_IS_TEMP_LOCATION_LOCKED, true).apply()
            onResult?.invoke(true, "Konum alınamadı, ancak telefon güvenle sessize alındı.")
        }
    }

    /**
     * Kural 1: 'Sessizden Çıkar'
     * Geçici sanal çiti iptal eder ve sesi normale döndürür.
     */
    fun unlockCurrentLocationAndRestore(
        context: Context,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        try {
            val geofencingClient = LocationServices.getGeofencingClient(context)
            val pendingIntent = getGeofencePendingIntent(context)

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
