package com.example.geofence

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.AppDatabase
import com.example.widget.WidgetUpdateHelper
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Akıllı Cami Modu Geofencing BroadcastReceiver:
 *
 * 1. Girişte Durum Tespiti ve Bayrak Kaydı (ENTER / DWELL):
 * - Telefonun o anki ses modunu kontrol et: val currentMode = audioManager.ringerMode.
 * - Eğer currentMode != AudioManager.RINGER_MODE_NORMAL ise (kullanıcı zaten kendisi sessize veya titreşime almışsa):
 *   Uygulama kesinlikle ses moduna dokunmaz ve IS_MUTED_BY_MOSQUE_MODE = false olarak kaydeder.
 * - Eğer currentMode == AudioManager.RINGER_MODE_NORMAL ise (telefon sesliyse):
 *   Uygulama telefonu sessize alır, o anki orijinal modu PREVIOUS_RINGER_MODE olarak kaydeder ve IS_MUTED_BY_MOSQUE_MODE = true set eder.
 * - DWELL veya tekrarlanan geofence girişlerinde mevcut IS_MUTED_BY_MOSQUE_MODE = true bayrağı korunur.
 *
 * 2. Çıkışta Güvenli Eski Hale Döndürme (EXIT):
 * - IS_MUTED_BY_MOSQUE_MODE == true ise: Telefonun sesini kaydedilen eski moda (PREVIOUS_RINGER_MODE) geri getirir
 *   ve IS_MUTED_BY_MOSQUE_MODE = false yaparak bayrağı sıfırlar.
 * - IS_MUTED_BY_MOSQUE_MODE == false ise: Kullanıcı zaten sessizde girdiği için telefonun ses moduna ASLA DOKUNULMAZ.
 *
 * 3. Çift Hassasiyetli Konum Fallback (GPS + Hücresel / Ağ Konumu):
 * - GPS uydularının geç yanıt verdiği yurt dışı cihazlarda veya kapalı cami binalarında
 *   MosqueGeofenceManager.getCurrentLocationWithFallback ile PRIORITY_HIGH_ACCURACY (5 sn) ->
 *   PRIORITY_BALANCED_POWER_ACCURACY (5 sn) -> lastLocation sırasıyla çalışarak güvenli konum tespiti sağlanır.
 */
class GeofenceBroadcastReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "GeofenceReceiver"
        private const val PRAYER_WINDOW_MINUTES = 45

        const val ACTION_SIMULATE_ENTER = "com.example.geofence.ACTION_SIMULATE_ENTER"
        const val ACTION_SIMULATE_EXIT = "com.example.geofence.ACTION_SIMULATE_EXIT"
        const val ACTION_TEST_WAKEUP = "com.example.geofence.ACTION_TEST_WAKEUP"
        const val ACTION_FALLBACK_LOCATION_CHECK = "com.example.geofence.ACTION_FALLBACK_LOCATION_CHECK"

        internal fun isDebugSimulationAllowed(action: String?, isDebugBuild: Boolean = BuildConfig.DEBUG): Boolean {
            val isDebugAction = action == ACTION_TEST_WAKEUP ||
                action == ACTION_SIMULATE_ENTER ||
                action == ACTION_SIMULATE_EXIT
            return !isDebugAction || isDebugBuild
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action

        if (!isDebugSimulationAllowed(action, BuildConfig.DEBUG)) {
            Log.w(TAG, "Debug simulation action $action ignored in non-debug build")
            return
        }

        // 1. Geliştirici Test Simülasyonu: 20 Dk Kala Uyanma Testi
        if (action == ACTION_TEST_WAKEUP) {
            Log.d(TAG, "Test wakeup alarm received!")
            showWakeupTestNotification(context)
            return
        }

        // 2. Geliştirici Test Simülasyonu: Camiye Giriş (Simülasyon modunda vakit kontrolü atlanır)
        if (action == ACTION_SIMULATE_ENTER) {
            Log.d(TAG, "Simulate enter action received!")
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    handleGeofenceEnterOrDwell(
                        context = context,
                        mosqueName = "Sultanahmet Camii (Test Simülasyonu)",
                        mosqueId = null,
                        isSimulation = true
                    )
                } finally {
                    pendingResult?.finish()
                }
            }
            return
        }

        // 3. Geliştirici Test Simülasyonu: Camiden Çıkış
        if (action == ACTION_SIMULATE_EXIT) {
            Log.d(TAG, "Simulate exit action received!")
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    handleGeofenceExit(context, "Sultanahmet Camii (Test Simülasyonu)")
                } finally {
                    pendingResult?.finish()
                }
            }
            return
        }

        // 4. Çift Hassasiyetli Yedek Konum Kontrolü (GPS + Ağ Konumu Fallback)
        if (action == ACTION_FALLBACK_LOCATION_CHECK) {
            Log.d(TAG, "Fallback location check action received!")
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    handleFallbackLocationVerification(context)
                } finally {
                    pendingResult?.finish()
                }
            }
            return
        }

        // Normal Geofencing Event
        val geofencingEvent = try {
            GeofencingEvent.fromIntent(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing GeofencingEvent from intent", e)
            null
        } ?: return

        if (geofencingEvent.hasError()) {
            val errorMessage = GeofenceStatusCodes.getStatusCodeString(geofencingEvent.errorCode)
            Log.e(TAG, "Geofencing error: ${geofencingEvent.errorCode} -> $errorMessage. Çift hassasiyetli yedek konum kontrolü (GPS + Ağ Fallback) başlatılıyor...")
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    handleFallbackLocationVerification(context)
                } finally {
                    pendingResult?.finish()
                }
            }
            return
        }

        val transitionType = geofencingEvent.geofenceTransition
        val triggeringGeofences = geofencingEvent.triggeringGeofences ?: emptyList()
        val firstGeofence = triggeringGeofences.firstOrNull()
        val requestId = firstGeofence?.requestId ?: ""
        val mosqueId = requestId.substringAfter("mosque_").substringBefore("_").toLongOrNull()
        val mosqueName = if (requestId.contains("_")) {
            requestId.replace(Regex("^mosque_\\d+_"), "")
        } else "Cami"

        Log.d(TAG, "Geofence event triggered: transition=$transitionType for mosque=$mosqueName (id=$mosqueId)")

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (transitionType) {
                    Geofence.GEOFENCE_TRANSITION_ENTER, Geofence.GEOFENCE_TRANSITION_DWELL -> {
                        // Kural 2: Hem ENTER hem DWELL ile anında ve güvenle algıla
                        handleGeofenceEnterOrDwell(
                            context = context,
                            mosqueName = mosqueName,
                            mosqueId = mosqueId,
                            isSimulation = false
                        )
                    }

                    Geofence.GEOFENCE_TRANSITION_EXIT -> {
                        val isTempExit = requestId == MosqueGeofenceManager.GEOFENCE_ID_TEMP_LOCATION ||
                                triggeringGeofences.any { it.requestId == MosqueGeofenceManager.GEOFENCE_ID_TEMP_LOCATION }
                        if (isTempExit) {
                            Log.d(TAG, "User exited 60m temporary geofence. Restoring sound and removing temp geofence.")
                            SilenceController.unmute(
                                context = context,
                                reason = "60m konum alanından çıkıldı"
                            )
                        } else {
                            handleGeofenceExit(context, mosqueName)
                        }
                    }

                    else -> {
                        Log.d(TAG, "Unhandled transition: $transitionType")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in GeofenceBroadcastReceiver processing", e)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    private fun showWakeupTestNotification(context: Context) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val channel = android.app.NotificationChannel(
                    MosqueGeofenceManager.CHANNEL_ID_MOSQUE_MODE,
                    "Cami Modu",
                    NotificationManager.IMPORTANCE_HIGH
                )
                manager.createNotificationChannel(channel)
            }

            val notification = androidx.core.app.NotificationCompat.Builder(
                context, MosqueGeofenceManager.CHANNEL_ID_MOSQUE_MODE
            )
                .setSmallIcon(com.example.R.drawable.ic_stat_silent)
                .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
                .setContentTitle("🕌 Cami Modu Test: 20 Dk Uyanma Başarılı")
                .setContentText("5 saniyelik test alarmı çalıştı! Zaman sınırlı sanal çit başarıyla uyandırıldı.")
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            manager.notify(7702, notification)
        } catch (e: Exception) {
            Log.e(TAG, "Error showing wakeup test notification", e)
        }
    }

    /**
     * ENTER veya DWELL Tetiklendiğinde:
     * Kural 2: Katı accuracy > 25f engeli kaldırıldı! Kalın cami duvarları sinyali zayıflatsa da
     * Geofencing API'nin tetiklemesi kabul edilir.
     * Vakit penceresi (±45 dk) ve DND izni doğrulanarak sessize alınır.
     */
    private suspend fun handleGeofenceEnterOrDwell(
        context: Context,
        mosqueName: String,
        mosqueId: Long?,
        isSimulation: Boolean
    ) {
        try {
            val db = AppDatabase.getInstance(context)

            // 1. Rahatsız Etmeyin (NotificationPolicyAccess) İzin Kontrolü
            if (!MosqueGeofenceManager.hasNotificationPolicyAccess(context)) {
                Log.w(TAG, "Notification policy access not granted. Skipping automatic silencing.")
                return
            }

            // 2. Vakit Penceresi Kontrolü (± 45 dk)
            if (!isSimulation && !isCurrentTimeNearPrayerWindow(context)) {
                Log.d(TAG, "Current time is outside prayer window (±45m). Silencing skipped.")
                return
            }

            val settings = db.alarmSettingsDao().getSettings()
            val vibrateOnly = settings?.mosqueModeVibrateOnly ?: true

            Log.d(TAG, "Geofence ENTER/DWELL onaylandı. Cihaz sessize alınıyor: $mosqueName (vibrateOnly=$vibrateOnly)")
            MosqueGeofenceManager.silenceDevice(
                context = context,
                vibrateOnly = vibrateOnly,
                mosqueName = mosqueName
            )
            WidgetUpdateHelper.updateAll(context)
        } catch (e: Exception) {
            Log.e(TAG, "Error in handleGeofenceEnterOrDwell", e)
        }
    }

    private fun handleGeofenceExit(context: Context, mosqueName: String) {
        try {
            Log.d(TAG, "User exited $mosqueName area. Calling restoreDeviceSound.")
            // Kural 1: restoreDeviceSound içinde IS_MUTED_BY_MOSQUE_MODE kontrol edilir;
            // uygulama sessize almadıysa telefona kesinlikle dokunulmaz.
            MosqueGeofenceManager.restoreDeviceSound(
                context = context,
                reason = "$mosqueName alanından çıkıldı (Geofence EXIT)"
            )
            WidgetUpdateHelper.updateAll(context)
        } catch (e: Exception) {
            Log.e(TAG, "Error in handleGeofenceExit", e)
        }
    }

    /**
     * Checks whether current device time is within ±45 minutes of any prayer time today.
     */
    private suspend fun isCurrentTimeNearPrayerWindow(context: Context): Boolean {
        return try {
            val db = AppDatabase.getInstance(context)
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val todayTimes = db.prayerDao().getDay(todayStr) ?: return true // If no times, default permit

            val prayerTimesList: List<String> = listOf(
                todayTimes.fajr,
                todayTimes.sunrise,
                todayTimes.dhuhr,
                todayTimes.asr,
                todayTimes.maghrib,
                todayTimes.isha
            )

            val nowMillis = System.currentTimeMillis()
            val windowMillis = PRAYER_WINDOW_MINUTES * 60 * 1000L

            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            for (timeStr in prayerTimesList) {
                val parsed = sdf.parse("$todayStr $timeStr")
                if (parsed != null) {
                    val diff = Math.abs(nowMillis - parsed.time)
                    if (diff <= windowMillis) {
                        return true
                    }
                }
            }
            false
        } catch (e: Exception) {
            Log.e(TAG, "Error checking prayer window, defaulting to true", e)
            true
        }
    }

    /**
     * Yurt dışı cihazlarda veya Play Services Geofence arızalarında Çift Hassasiyetli Yedek Mekanizma:
     * 1. PRIORITY_HIGH_ACCURACY (GPS uyduları) 5 saniye
     * 2. PRIORITY_BALANCED_POWER_ACCURACY (Hücresel baz istasyonu / Wi-Fi) 5 saniye
     * 3. Son bilinen konum (lastLocation)
     * sırasıyla kontrol edilir. Kullanıcı cami yarıçapı içindeyse ve vakit penceresi uygunsa sessize alınır.
     */
    suspend fun handleFallbackLocationVerification(context: Context) {
        try {
            val db = AppDatabase.getInstance(context)
            val activeMosques = db.mosqueDao().getActiveMosques()
            if (activeMosques.isEmpty()) {
                Log.d(TAG, "Fallback location check: Kayıtlı aktif cami yok.")
                return
            }

            val location = MosqueGeofenceManager.getCurrentLocationWithFallback(context)
            if (location == null) {
                Log.w(TAG, "Fallback location check: Konum (GPS/Ağ/Son Konum) alınamadı.")
                return
            }

            Log.d(TAG, "Fallback location check: lat=${location.latitude}, lon=${location.longitude}, acc=${location.accuracy}m")

            val configuredRadius = MosqueGeofenceManager.getGeofenceRadius(context).coerceAtLeast(35f)
            val matchedMosque = activeMosques.firstOrNull { mosque ->
                val distanceArr = FloatArray(1)
                Location.distanceBetween(
                    location.latitude, location.longitude,
                    mosque.latitude, mosque.longitude,
                    distanceArr
                )
                val distance = distanceArr[0]
                Log.d(TAG, "Mesafe to ${mosque.name}: ${distance}m (Hedef: ${configuredRadius}m)")
                distance <= (configuredRadius + 15f) // Hücresel veya bina içi konum toleransı
            }

            if (matchedMosque != null) {
                Log.d(TAG, "Yedek konum kontrolüyle kullanıcı ${matchedMosque.name} içinde tespit edildi!")
                handleGeofenceEnterOrDwell(
                    context = context,
                    mosqueName = matchedMosque.name,
                    mosqueId = matchedMosque.id,
                    isSimulation = false
                )
            } else {
                Log.d(TAG, "Fallback location check: Kullanıcı hiçbir kayıtlı caminin sınırları içinde değil.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in handleFallbackLocationVerification", e)
        }
    }

    /**
     * Çift Hassasiyetli Konum Doğrulaması (GPS + Network Fallback):
     * Cihazın belirli bir koordinata mesafesini uydudan veya hücresel ağdan en güncel konum ile test eder.
     */
    suspend fun verifyLocationWithDualAccuracyFallback(
        context: Context,
        targetLat: Double,
        targetLon: Double,
        maxDistanceMeters: Float
    ): Boolean {
        val location = MosqueGeofenceManager.getCurrentLocationWithFallback(context) ?: return true
        val distanceArr = FloatArray(1)
        Location.distanceBetween(
            location.latitude, location.longitude,
            targetLat, targetLon,
            distanceArr
        )
        val distance = distanceArr[0]
        Log.d(TAG, "Dual-accuracy fallback distance check: distance=${distance}m, maxAllowed=${maxDistanceMeters}m, sourceAccuracy=${location.accuracy}m")
        return distance <= maxDistanceMeters
    }
}
