package com.example.geofence

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.media.AudioManager
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.AppDatabase
import com.example.data.local.entity.MosqueEntity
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
 * Smart Mosque Mode Geofencing BroadcastReceiver:
 *
 * 1. On ENTER / DWELL:
 * - Adds triggering mosque ID to inside_mosque_ids set.
 * - Resolves mosque name from Room DB.
 * - Mutes phone if conditions (DND permission, prayer window) are met.
 *
 * 2. On EXIT:
 * - Removes triggering mosque ID from inside_mosque_ids set.
 * - Restores phone sound ONLY IF inside_mosque_ids set is completely empty AND temp location lock is not active.
 *
 * 3. Fallback Location Verification:
 * - Uses pure findMatchingMosque logic with bounded 9-second location check.
 */
class GeofenceBroadcastReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "GeofenceReceiver"
        private const val PRAYER_WINDOW_MINUTES = 45

        const val ACTION_SIMULATE_ENTER = "com.example.geofence.ACTION_SIMULATE_ENTER"
        const val ACTION_SIMULATE_EXIT = "com.example.geofence.ACTION_SIMULATE_EXIT"
        const val ACTION_TEST_WAKEUP = "com.example.geofence.ACTION_TEST_WAKEUP"
        const val ACTION_FALLBACK_LOCATION_CHECK = "com.example.geofence.ACTION_FALLBACK_LOCATION_CHECK"

        internal fun splitExitGeofenceIds(requestIds: List<String>): Pair<List<String>, Boolean> {
            val mosqueIds = requestIds.filter { it != MosqueGeofenceManager.GEOFENCE_ID_TEMP_LOCATION }
            val hasTempExit = requestIds.any { it == MosqueGeofenceManager.GEOFENCE_ID_TEMP_LOCATION }
            return mosqueIds to hasTempExit
        }

        /** Konum kesinse yalnızca konuma, belirsizse yalnızca bekleme (DWELL) olayına güvenir. */
        internal fun resolveGeofenceTarget(
            location: Location?,
            triggered: MosqueEntity,
            activeMosques: List<MosqueEntity>,
            configuredRadius: Float,
            isDwell: Boolean,
            nowMillis: Long = System.currentTimeMillis()
        ): MosqueEntity? {
            val match = location?.let {
                MosqueGeofenceManager.evaluateMosqueLocation(it, activeMosques, configuredRadius, nowMillis)
            }
            if (match is MosqueGeofenceManager.MosqueLocationMatch.Inside) return match.mosque
            val isPreciseFix = location != null &&
                location.accuracy <= MosqueGeofenceManager.MAX_INSIDE_ACCURACY_METERS &&
                Math.abs(nowMillis - location.time) <= 3 * 60 * 1000L
            if (match is MosqueGeofenceManager.MosqueLocationMatch.Outside || isPreciseFix) return null
            return triggered.takeIf { isDwell }
        }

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

        // 1. Simulation: 20 min wake-up test
        if (action == ACTION_TEST_WAKEUP) {
            Log.d(TAG, "Test wakeup alarm received!")
            showWakeupTestNotification(context)
            return
        }

        // 2. Simulation: Mosque Enter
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

        // 3. Simulation: Mosque Exit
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

        // 4. Fallback Location Check (Exact alarm -5m, +5m, +15m around prayer time)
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
            Log.e(TAG, "Geofencing error: ${geofencingEvent.errorCode} -> $errorMessage. Starting fallback location check...")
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

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context)

                when (transitionType) {
                    Geofence.GEOFENCE_TRANSITION_ENTER, Geofence.GEOFENCE_TRANSITION_DWELL -> {
                        var firstResolvedId: Long? = null

                        for (geofence in triggeringGeofences) {
                            val reqId = geofence.requestId
                            if (reqId == MosqueGeofenceManager.GEOFENCE_ID_TEMP_LOCATION) continue

                            MosqueGeofenceManager.addInsideMosqueId(context, reqId)

                            val mId = reqId.substringAfter("mosque_").toLongOrNull()
                            if (mId != null && firstResolvedId == null) {
                                firstResolvedId = mId
                            }
                        }

                        Log.d(TAG, "Geofence ENTER/DWELL: id=$firstResolvedId")

                        val confirmed = confirmGeofenceEvent(
                            context = context,
                            mosqueId = firstResolvedId,
                            isDwell = transitionType == Geofence.GEOFENCE_TRANSITION_DWELL
                        )
                        if (confirmed != null) {
                            handleGeofenceEnterOrDwell(
                                context = context,
                                mosqueName = confirmed.name,
                                mosqueId = confirmed.id,
                                isSimulation = false
                            )
                        }
                    }

                    Geofence.GEOFENCE_TRANSITION_EXIT -> {
                        val (mosqueRequestIds, isTempExit) = splitExitGeofenceIds(triggeringGeofences.map { it.requestId })
                        for (reqId in mosqueRequestIds) {
                            MosqueGeofenceManager.removeInsideMosqueId(context, reqId)
                        }

                        if (isTempExit) {
                            Log.d(TAG, "User exited 60m temporary geofence. Restoring sound.")
                            SilenceController.unmute(
                                context = context,
                                reason = "60m konum alanından çıkıldı",
                                userInitiated = false
                            )
                        } else {
                            val remainingInside = MosqueGeofenceManager.getInsideMosqueIds(context)
                            if (remainingInside.isEmpty()) {
                                if (!MosqueGeofenceManager.isTempLocationLocked(context)) {
                                    val firstId = mosqueRequestIds.firstOrNull()?.substringAfter("mosque_")?.toLongOrNull()
                                    val mosqueName = firstId?.let { db.mosqueDao().getMosqueById(it)?.name } ?: "Cami"
                                    handleGeofenceExit(context, mosqueName)
                                } else {
                                    Log.d(TAG, "Temp location is locked; ignoring geofence exit sound restore.")
                                }
                            } else {
                                Log.d(TAG, "User exited one mosque but still inside overlapping mosques ($remainingInside). Sound remains muted.")
                                MosqueGeofenceManager.recordDiagnosticStatus(context, "Cami", "Diğer cami sınırında, ses kısık kaldı")
                            }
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
                .setContentTitle("Cami Modu Test: 20 Dk Uyanma Başarılı")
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
     * Çit olayını taze konumla doğrular; sessize alınacak camiyi, alınmayacaksa null döndürür.
     * Konum alınamazsa yalnızca bekleme (DWELL) olayına güvenilir.
     */
    private suspend fun confirmGeofenceEvent(context: Context, mosqueId: Long?, isDwell: Boolean): MosqueEntity? {
        val db = AppDatabase.getInstance(context)
        if (db.alarmSettingsDao().getSettings()?.mosqueModeEnabled == false) return null
        val triggered = mosqueId?.let { db.mosqueDao().getMosqueById(it) } ?: return null
        if (!isCurrentTimeNearPrayerWindow(context)) {
            MosqueGeofenceManager.recordDiagnosticStatus(context, triggered.name, "Vakit dışı")
            return null
        }
        val location = MosqueGeofenceManager.getCurrentLocationWithFallback(context)
        val target = resolveGeofenceTarget(
            location = location,
            triggered = triggered,
            activeMosques = db.mosqueDao().getActiveMosques(),
            configuredRadius = MosqueGeofenceManager.getGeofenceRadius(context),
            isDwell = isDwell
        )
        if (target == null) {
            MosqueGeofenceManager.recordDiagnosticStatus(context, triggered.name, "Cami alanında değilsiniz")
            return null
        }
        return target.takeIf { MosqueGeofenceManager.mayAutoSilence(context, it, location) }
    }

    /**
     * Called when ENTER or DWELL triggers.
     * Silences device if prayer window and DND permission match.
     */
    private suspend fun handleGeofenceEnterOrDwell(
        context: Context,
        mosqueName: String,
        mosqueId: Long?,
        isSimulation: Boolean
    ) {
        try {
            val db = AppDatabase.getInstance(context)
            val settings = db.alarmSettingsDao().getSettings()
            if (!isSimulation && settings?.mosqueModeEnabled == false) {
                Log.d(TAG, "Mosque Mode is disabled in settings. Skipping ENTER/DWELL handling.")
                return
            }

            if (!MosqueGeofenceManager.hasNotificationPolicyAccess(context)) {
                Log.w(TAG, "Notification policy access not granted. Skipping automatic silencing.")
                MosqueGeofenceManager.recordDiagnosticStatus(context, mosqueName, "Rahatsız Etmeyin izni yok")
                return
            }

            if (!isSimulation && !isCurrentTimeNearPrayerWindow(context)) {
                Log.d(TAG, "Current time is outside prayer window (±45m). Silencing skipped.")
                MosqueGeofenceManager.recordDiagnosticStatus(context, mosqueName, "Vakit dışı")
                return
            }

            val vibrateOnly = settings?.mosqueModeVibrateOnly ?: true

            Log.d(TAG, "Geofence ENTER/DWELL confirmed. Silencing device: $mosqueName (vibrateOnly=$vibrateOnly)")
            MosqueGeofenceManager.silenceDevice(
                context = context,
                vibrateOnly = vibrateOnly,
                mosqueName = mosqueName,
                mosqueId = mosqueId
            )
            WidgetUpdateHelper.updateAll(context)
        } catch (e: Exception) {
            Log.e(TAG, "Error in handleGeofenceEnterOrDwell", e)
        }
    }

    private fun handleGeofenceExit(context: Context, mosqueName: String) {
        try {
            Log.d(TAG, "User exited $mosqueName area. Calling restoreDeviceSound.")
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
            val todayTimes = db.prayerDao().getDay(todayStr) ?: return true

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
     * Fallback Location Verification:
     * Evaluates user location using pure findMatchingMosque.
     * If user is inside a mosque and phone is NORMAL, silences device.
     * If user is outside all mosques and inside_mosque_ids was not empty, triggers exit.
     */
    suspend fun handleFallbackLocationVerification(context: Context) {
        val db = AppDatabase.getInstance(context)
        val settings = try {
            db.alarmSettingsDao().getSettings()
        } catch (_: Exception) {
            null
        }
        if (settings?.mosqueModeEnabled == false) {
            Log.d(TAG, "Fallback location check skipped: Mosque Mode is disabled.")
            return
        }

        var hasActiveMosques = false
        try {
            val activeMosques = db.mosqueDao().getActiveMosques()
            hasActiveMosques = activeMosques.isNotEmpty()
            if (activeMosques.isEmpty()) {
                Log.d(TAG, "Fallback location check: No active mosques.")
                return
            }

            val location = MosqueGeofenceManager.getCurrentLocationWithFallback(context)
            if (location == null) {
                Log.w(TAG, "Fallback location check: Location could not be retrieved.")
                MosqueGeofenceManager.recordDiagnosticStatus(context, "Bilinmiyor", "Konum alınamadı")
                return
            }

            if (activeMosques.size > MosqueGeofenceManager.MAX_ACTIVE_GEOFENCES) {
                val prefs = MosqueGeofenceManager.getPrefs(context)
                if (prefs.contains(MosqueGeofenceManager.KEY_LAST_SYNC_LAT) &&
                    prefs.contains(MosqueGeofenceManager.KEY_LAST_SYNC_LON)
                ) {
                    val lastLat = prefs.getFloat(MosqueGeofenceManager.KEY_LAST_SYNC_LAT, 0f).toDouble()
                    val lastLon = prefs.getFloat(MosqueGeofenceManager.KEY_LAST_SYNC_LON, 0f).toDouble()
                    if (MosqueGeofenceManager.hasMovedBeyondResyncThreshold(
                            lastLat = lastLat,
                            lastLon = lastLon,
                            currentLat = location.latitude,
                            currentLon = location.longitude
                        )
                    ) {
                        Log.d(TAG, "User moved >3 km from last geofence sync point; re-syncing closest geofences.")
                        MosqueGeofenceManager.syncMosqueGeofences(context)
                    }
                }
            }

            val configuredRadius = MosqueGeofenceManager.getGeofenceRadius(context)
            when (val match = MosqueGeofenceManager.evaluateMosqueLocation(location, activeMosques, configuredRadius)) {
                is MosqueGeofenceManager.MosqueLocationMatch.Inside -> {
                    val matchedMosque = match.mosque
                    Log.d(TAG, "Fallback matched mosque: ${matchedMosque.name}")
                    MosqueGeofenceManager.addInsideMosqueId(context, "mosque_${matchedMosque.id}")
                    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    if (audioManager?.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                        if (!MosqueGeofenceManager.mayAutoSilence(context, matchedMosque, location)) return
                        handleGeofenceEnterOrDwell(
                            context = context,
                            mosqueName = matchedMosque.name,
                            mosqueId = matchedMosque.id,
                            isSimulation = false
                        )
                    } else if (!MosqueGeofenceManager.hasNotificationPolicyAccess(context)) {
                        MosqueGeofenceManager.recordDiagnosticStatus(context, matchedMosque.name, "Rahatsız Etmeyin izni yok")
                    }
                }
                is MosqueGeofenceManager.MosqueLocationMatch.Outside -> {
                    Log.d(TAG, "Fallback location check: Clearly outside all registered mosques.")
                    val insideIds = MosqueGeofenceManager.getInsideMosqueIds(context)
                    val mutedByMosque = MosqueGeofenceManager.getPrefs(context)
                        .getBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false)
                    if (insideIds.isNotEmpty() || mutedByMosque) {
                        MosqueGeofenceManager.clearInsideMosqueIds(context)
                        if (!MosqueGeofenceManager.isTempLocationLocked(context)) {
                            handleGeofenceExit(context, "Cami")
                        }
                    } else {
                        MosqueGeofenceManager.recordDiagnosticStatus(context, "Bilinmiyor", "Kapsama dışı")
                    }
                }
                is MosqueGeofenceManager.MosqueLocationMatch.Unusable -> {
                    Log.d(TAG, "Fallback location check: Location unusable/uncertain; preserving current state.")
                    MosqueGeofenceManager.recordDiagnosticStatus(context, "Bilinmiyor", "Konum yetersiz")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in handleFallbackLocationVerification", e)
            MosqueGeofenceManager.recordDiagnosticStatus(context, "Bilinmiyor", "Hata: ${e.message}")
        } finally {
            try {
                if (settings != null && settings.mosqueModeEnabled && hasActiveMosques) {
                    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                    if (alarmManager != null) {
                        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        val allDays = db.prayerDao().getAllDays()
                        val daysMap = allDays.associateBy { it.date }
                        val anchorDay = db.prayerDao().getDay(todayStr) ?: db.prayerDao().getLatestDay()
                        if (anchorDay != null) {
                            com.example.alarm.AlarmScheduler.scheduleMosqueModeAlarms(
                                context = context,
                                alarmManager = alarmManager,
                                todayEntity = anchorDay,
                                settings = settings,
                                daysMap = daysMap,
                                hasActiveMosquesOverride = true
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to reschedule fallback alarms after check", e)
            }
        }
    }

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
        return distance <= maxDistanceMeters
    }
}
