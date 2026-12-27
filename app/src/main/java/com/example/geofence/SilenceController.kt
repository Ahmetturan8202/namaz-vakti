package com.example.geofence

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.location.Location
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.widget.WidgetUpdateHelper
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

data class SilenceActionResult(
    val silenced: Boolean,
    val appliedMode: Int,
    val usedVibrateFallbackDueToMissingDnd: Boolean,
    val locationLocked: Boolean,
    val locationPending: Boolean,
    val message: String,
    val missingBackgroundLocationPermission: Boolean = false
)

data class UnmuteActionResult(
    val restored: Boolean,
    val restoredMode: Int,
    val message: String
)

/**
 * Tek merkezli sessize alma / sesi açma denetleyicisi.
 * Widget ActionCallback'leri, uygulama içi Cami Modu kartı ve QuickSilenceBroadcastReceiver
 * tarafından ortak kullanılır.
 */
object SilenceController {

    private const val TAG = "SilenceController"

    const val KEY_TEMP_LOCATION_PENDING = "key_temp_location_pending"
    const val KEY_HAS_ACTIVE_EXIT_GEOFENCE = "key_has_active_exit_geofence"
    const val KEY_SILENCE_VIBRATE_ONLY = "key_silence_vibrate_only"
    const val KEY_HAS_SAVED_PREVIOUS_MODE = "key_has_saved_previous_mode"

    const val CHANNEL_ID_SILENT_MODE = "channel_silent_mode_feedback"
    const val CHANNEL_NAME_SILENT_MODE = "Sessiz mod"
    const val NOTIFICATION_ID_STATUS = 7720
    const val NOTIFICATION_ID_DND_PERMISSION = 7721

    internal fun shouldSavePreviousRingerMode(
        alreadyLocked: Boolean,
        hasSavedPrev: Boolean,
        alreadyMutedByMosque: Boolean,
        alreadyMutedByPrayerTime: Boolean
    ): Boolean {
        if (alreadyMutedByMosque || alreadyMutedByPrayerTime) return false
        return !alreadyLocked || !hasSavedPrev
    }
    const val NOTIFICATION_ID_BG_LOCATION_PERMISSION = 7722

    private const val STATUS_NOTIFICATION_TIMEOUT_MS = 10_000L
    private const val LOCATION_FETCH_TIMEOUT_MS = 4_000L
    private const val NEVER_HERE_LOCATION_TIMEOUT_MS = 6_000L
    private const val REQUEST_CODE_DND_SETTINGS = 8821
    private const val REQUEST_CODE_OPEN_APP = 8822
    private const val REQUEST_CODE_BG_LOCATION_SETTINGS = 8823

    fun isSilencedOrLocked(context: Context): Boolean {
        return MosqueGeofenceManager.isTempLocationLocked(context)
    }

    fun hasActiveExitGeofence(context: Context): Boolean {
        return runCatching {
            MosqueGeofenceManager.getPrefs(context).getBoolean(KEY_HAS_ACTIVE_EXIT_GEOFENCE, false)
        }.getOrDefault(false)
    }

    fun isLocationPending(context: Context): Boolean {
        return runCatching {
            MosqueGeofenceManager.getPrefs(context).getBoolean(KEY_TEMP_LOCATION_PENDING, false)
        }.getOrDefault(false)
    }

    fun isVibrateOnlyPreferred(context: Context): Boolean {
        return runCatching {
            MosqueGeofenceManager.getPrefs(context).getBoolean(KEY_SILENCE_VIBRATE_ONLY, false)
        }.getOrDefault(false)
    }

    fun setVibrateOnlyPreference(context: Context, vibrateOnly: Boolean) {
        runCatching {
            MosqueGeofenceManager.getPrefs(context).edit()
                .putBoolean(KEY_SILENCE_VIBRATE_ONLY, vibrateOnly)
                .apply()
        }
    }

    suspend fun toggle(
        context: Context,
        showStatusNotification: Boolean = true
    ): Any = withContext(Dispatchers.IO) {
        if (isSilencedOrLocked(context)) {
            unmute(context, showStatusNotification = showStatusNotification)
        } else {
            silence(context, showStatusNotification = showStatusNotification)
        }
    }

    /**
     * Cihazı anında sessize/titreşime alır, DND izni yoksa bile RINGER_MODE_VIBRATE uygular
     * ve Notification Policy ayarlarına yönlendiren bildirim gösterir.
     * Konumu en fazla 4 sn içinde almaya çalışır; alamazsa yine de sessize alır ve
     * uygulama öne gelince tamamlanmak üzere 'location pending' bayrağı bırakır.
     */
    suspend fun silence(
        context: Context,
        vibrateOnly: Boolean? = null,
        showStatusNotification: Boolean = true
    ): SilenceActionResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val prefs = MosqueGeofenceManager.getPrefs(appContext)
        val hasDndAccess = MosqueGeofenceManager.hasNotificationPolicyAccess(appContext)
        val preferVibrate = vibrateOnly ?: isVibrateOnlyPreferred(appContext)

        // Çift kilitlemede (cami modu, vakit içi sessiz veya tekrar sessize alma) önceki ses modunun üzerine yazmayı önle
        val alreadyLocked = prefs.getBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, false)
        val hasSavedPrev = prefs.getBoolean(KEY_HAS_SAVED_PREVIOUS_MODE, false)
        val alreadyMutedByMosque = prefs.getBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false)
        val alreadyMutedByPrayerTime = PrayerTimeSilenceManager.isHoldingMute(appContext)
        if (audioManager != null && shouldSavePreviousRingerMode(
                alreadyLocked = alreadyLocked,
                hasSavedPrev = hasSavedPrev,
                alreadyMutedByMosque = alreadyMutedByMosque,
                alreadyMutedByPrayerTime = alreadyMutedByPrayerTime
            )
        ) {
            val currentMode = audioManager.ringerMode
            prefs.edit()
                .putInt(MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, currentMode)
                .putBoolean(KEY_HAS_SAVED_PREVIOUS_MODE, true)
                .putBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, true)
                .apply()
        }

        val targetMode = if (hasDndAccess) {
            if (preferVibrate) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
        } else {
            // Android'de RINGER_MODE_VIBRATE için DND izni gerekmez
            AudioManager.RINGER_MODE_VIBRATE
        }

        val appliedMode = applyRingerModeSafely(audioManager, targetMode)
        val usedVibrateFallback = !hasDndAccess

        val hasFine = MosqueGeofenceManager.hasFineLocationPermission(appContext)
        val hasBackgroundLocation = MosqueGeofenceManager.hasBackgroundLocationPermission(appContext)
        val canMonitorBackgroundExit = hasFine && hasBackgroundLocation

        // Önce anında kilit durumunu kaydet ve widget'ı güncelle ki kullanıcı beklemesin
        prefs.edit()
            .putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, true)
            .putBoolean(KEY_TEMP_LOCATION_PENDING, canMonitorBackgroundExit)
            .putBoolean(KEY_HAS_ACTIVE_EXIT_GEOFENCE, false)
            .putBoolean(MosqueGeofenceManager.KEY_IS_SILENCED, true)
            .putString(MosqueGeofenceManager.KEY_ACTIVE_MOSQUE_NAME, "Konum Kilidi")
            .apply()

        triggerConfirmationHaptic(appContext)
        WidgetUpdateHelper.updateAllSuspend(appContext)

        val locationLocked: Boolean
        val locationPending: Boolean
        val missingBgPermission = !canMonitorBackgroundExit

        if (canMonitorBackgroundExit) {
            // En fazla 4 sn içinde konum al ve 60m geofence kilidini kur
            val location = fetchLocationWithShortTimeout(appContext, LOCATION_FETCH_TIMEOUT_MS)
            locationLocked = if (location != null) {
                registerTempExitGeofence(appContext, location.latitude, location.longitude)
            } else {
                false
            }
            locationPending = !locationLocked
            prefs.edit()
                .putBoolean(KEY_TEMP_LOCATION_PENDING, locationPending)
                .putBoolean(KEY_HAS_ACTIVE_EXIT_GEOFENCE, locationLocked)
                .apply()
        } else {
            // Android 10+ arka plan konum izni ('Her zaman izin ver') yoksa KEY_TEMP_LOCATION_PENDING'i
            // açık bırakma ki MainActivity.onResume sürekli tekrar denemesin.
            locationLocked = false
            locationPending = false
            prefs.edit()
                .putBoolean(KEY_TEMP_LOCATION_PENDING, false)
                .putBoolean(KEY_HAS_ACTIVE_EXIT_GEOFENCE, false)
                .apply()
        }

        val statusMessage = when {
            missingBgPermission && usedVibrateFallback ->
                "Titreşim moduna alındı. Çıkışta otomatik ses açma için 'Her zaman izin ver' konum izni ve tam sessiz için DND izni verin."
            missingBgPermission ->
                "Cihaz sessize alındı. 'Her zaman izin ver' arka plan konum izni olmadığı için ayrılınca ses otomatik açılmayacak."
            usedVibrateFallback && locationLocked ->
                "Titreşim moduna alındı (60m konum kilitli). Tam sessiz için izin verin."
            usedVibrateFallback ->
                "Titreşim moduna alındı. Uygulama açılınca konum kilitlenecek."
            locationLocked && appliedMode == AudioManager.RINGER_MODE_SILENT ->
                "Tam sessiz moda alındı. 60m uzaklaşınca ses açılacak."
            locationLocked ->
                "Titreşim moduna alındı. 60m uzaklaşınca ses açılacak."
            appliedMode == AudioManager.RINGER_MODE_SILENT ->
                "Tam sessiz moda alındı. Uygulama açılınca konum kilitlenecek."
            else ->
                "Titreşim moduna alındı. Uygulama açılınca konum kilitlenecek."
        }

        if (showStatusNotification) {
            if (usedVibrateFallback) {
                showDndPermissionPromptNotification(appContext)
            }
            if (missingBgPermission) {
                showBackgroundLocationPromptNotification(appContext)
            } else {
                dismissBackgroundLocationPromptNotification(appContext)
            }
            showStatusNotification(
                context = appContext,
                title = if (appliedMode == AudioManager.RINGER_MODE_SILENT) "Sessiz mod aktif" else "Titreşim modu aktif",
                message = statusMessage
            )
        }

        WidgetUpdateHelper.updateAllSuspend(appContext)

        SilenceActionResult(
            silenced = true,
            appliedMode = appliedMode,
            usedVibrateFallbackDueToMissingDnd = usedVibrateFallback,
            locationLocked = locationLocked,
            locationPending = locationPending,
            message = statusMessage,
            missingBackgroundLocationPermission = missingBgPermission
        )
    }

    /**
     * Uygulama öne geldiğinde bekleyen konum kilidi varsa tamamlar.
     * Arka plan konum izni ('Her zaman izin ver') yoksa sonsuz yeniden denemeyi önlemek için bayrağı temizler.
     */
    suspend fun completePendingLocationLockIfNeeded(context: Context): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefs = MosqueGeofenceManager.getPrefs(appContext)
        val isLocked = prefs.getBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, false)
        val isPending = prefs.getBoolean(KEY_TEMP_LOCATION_PENDING, false)
        if (!isLocked || !isPending) return@withContext false

        if (!MosqueGeofenceManager.hasFineLocationPermission(appContext) ||
            !MosqueGeofenceManager.hasBackgroundLocationPermission(appContext)
        ) {
            prefs.edit()
                .putBoolean(KEY_TEMP_LOCATION_PENDING, false)
                .putBoolean(KEY_HAS_ACTIVE_EXIT_GEOFENCE, false)
                .apply()
            return@withContext false
        }

        val location = fetchLocationWithShortTimeout(appContext, LOCATION_FETCH_TIMEOUT_MS) ?: return@withContext false
        val registered = registerTempExitGeofence(appContext, location.latitude, location.longitude)
        if (registered) {
            prefs.edit()
                .putBoolean(KEY_TEMP_LOCATION_PENDING, false)
                .putBoolean(KEY_HAS_ACTIVE_EXIT_GEOFENCE, true)
                .apply()
            WidgetUpdateHelper.updateAllSuspend(appContext)
        }
        registered
    }

    internal fun shouldReregisterTempExitGeofence(
        isLocked: Boolean,
        hasActiveExitGeofence: Boolean,
        force: Boolean
    ): Boolean {
        return isLocked && (force || !hasActiveExitGeofence)
    }

    suspend fun reregisterTempExitGeofenceIfLocked(
        context: Context,
        force: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefs = MosqueGeofenceManager.getPrefs(appContext)
        val isLocked = prefs.getBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, false)
        val hasActiveExitGeofence = prefs.getBoolean(KEY_HAS_ACTIVE_EXIT_GEOFENCE, false)
        if (!shouldReregisterTempExitGeofence(isLocked, hasActiveExitGeofence, force)) {
            return@withContext false
        }
        val hasLat = prefs.contains(MosqueGeofenceManager.KEY_TEMP_LOCATION_LAT)
        val hasLon = prefs.contains(MosqueGeofenceManager.KEY_TEMP_LOCATION_LON)
        if (!hasLat || !hasLon) {
            return@withContext false
        }
        val lat = prefs.getFloat(MosqueGeofenceManager.KEY_TEMP_LOCATION_LAT, 0f).toDouble()
        val lon = prefs.getFloat(MosqueGeofenceManager.KEY_TEMP_LOCATION_LON, 0f).toDouble()
        if (lat == 0.0 && lon == 0.0) {
            return@withContext false
        }
        val registered = registerTempExitGeofence(
            context = appContext,
            latitude = lat,
            longitude = lon,
            initialTrigger = GeofencingRequest.INITIAL_TRIGGER_EXIT
        )
        prefs.edit().putBoolean(KEY_HAS_ACTIVE_EXIT_GEOFENCE, registered).apply()
        registered
    }

    suspend fun unmute(
        context: Context,
        reason: String = "Kullanıcı sesi açtı",
        showStatusNotification: Boolean = true,
        userInitiated: Boolean = true
    ): UnmuteActionResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefs = MosqueGeofenceManager.getPrefs(appContext)
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        runCatching {
            LocationServices.getGeofencingClient(appContext)
                .removeGeofences(listOf(MosqueGeofenceManager.GEOFENCE_ID_TEMP_LOCATION))
        }

        val wasTempLocked = prefs.getBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, false)
        val wasMutedByMosque = prefs.getBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false)
        var endedTimeSession = false

        if (userInitiated) {
            // If a time-based silence session is active, end it first while temp lock is still set
            // so B3 transfers the session's original ringer mode into KEY_PREVIOUS_RINGER_MODE.
            if (PrayerTimeSilenceManager.isSessionActiveRaw(appContext)) {
                PrayerTimeSilenceManager.endSilenceSession(appContext, reason)
                endedTimeSession = true
            }
            MosqueGeofenceManager.recordManualUnmute(appContext)
        }

        val previousMode = prefs.getInt(
            MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE,
            AudioManager.RINGER_MODE_NORMAL
        )

        val shouldApplyMosqueRestore =
            (userInitiated || !PrayerTimeSilenceManager.isHoldingMute(appContext)) &&
                !(endedTimeSession && !wasTempLocked && !wasMutedByMosque)

        var restoredMode = audioManager?.ringerMode ?: previousMode
        if (audioManager != null && shouldApplyMosqueRestore) {
            restoredMode = applyRingerModeSafely(audioManager, previousMode)
        }

        MosqueModeAlarmReceiver.cancelSafetyTimeout(appContext)

        prefs.edit()
            .putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, false)
            .putBoolean(KEY_TEMP_LOCATION_PENDING, false)
            .putBoolean(KEY_HAS_ACTIVE_EXIT_GEOFENCE, false)
            .putBoolean(KEY_HAS_SAVED_PREVIOUS_MODE, false)
            .putBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false)
            .putBoolean(MosqueGeofenceManager.KEY_IS_SILENCED, false)
            .remove(MosqueGeofenceManager.KEY_TEMP_LOCATION_LAT)
            .remove(MosqueGeofenceManager.KEY_TEMP_LOCATION_LON)
            .remove(MosqueGeofenceManager.KEY_ACTIVE_MOSQUE_NAME)
            .apply()

        MosqueGeofenceManager.dismissMosqueActiveNotification(appContext)
        dismissDndPermissionPromptNotification(appContext)
        dismissBackgroundLocationPromptNotification(appContext)

        val message = "Ses açıldı ve konum kilidi kaldırıldı ($reason)."
        if (showStatusNotification) {
            showStatusNotification(
                context = appContext,
                title = "Ses açıldı",
                message = "Telefon önceki ses moduna döndürüldü."
            )
        }

        WidgetUpdateHelper.updateAllSuspend(appContext)

        UnmuteActionResult(
            restored = true,
            restoredMode = restoredMode,
            message = message
        )
    }

    /**
     * Sesi açar ve bulunulan yeri (örneğin camiye yakın bir ev) Cami Modu'ndan hariç tutar.
     * Kullanıcıya gösterilecek sonucu döndürür.
     */
    suspend fun neverSilenceHere(
        context: Context,
        showStatusNotification: Boolean = true
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (isSilencedOrLocked(appContext) ||
            MosqueGeofenceManager.getPrefs(appContext).getBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false)
        ) {
            unmute(appContext, reason = "Bu yer hariç tutuldu", showStatusNotification = false)
        }
        val location = fetchLocationWithShortTimeout(appContext, NEVER_HERE_LOCATION_TIMEOUT_MS)
        val saved = location != null && location.hasAccuracy() &&
            location.accuracy <= MosqueGeofenceManager.MAX_INSIDE_ACCURACY_METERS
        if (saved && location != null) {
            MosqueGeofenceManager.addNoSilenceZone(appContext, location.latitude, location.longitude)
        }
        val message = if (saved) {
            "Cami Modu burada telefonu artık sessize almayacak."
        } else {
            "Konum net alınamadı, yer kaydedilmedi. Cami Modu ekranından yeniden deneyin."
        }
        if (showStatusNotification) {
            showStatusNotification(appContext, if (saved) "Bu yer kaydedildi" else "Yer kaydedilemedi", message)
        }
        saved to message
    }

    private fun applyRingerModeSafely(audioManager: AudioManager?, desiredMode: Int): Int {
        if (audioManager == null) return desiredMode
        return try {
            audioManager.ringerMode = desiredMode
            audioManager.ringerMode
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException setting ringerMode=$desiredMode, falling back to vibrate", se)
            try {
                audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                audioManager.ringerMode
            } catch (_: Exception) {
                audioManager.ringerMode
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error setting ringerMode=$desiredMode", e)
            audioManager.ringerMode
        }
    }

    internal fun isLastLocationFreshAndAccurate(
        location: Location?,
        nowMillis: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = 2 * 60 * 1000L,
        maxAccuracyMeters: Float = 60f
    ): Boolean {
        if (location == null) return false
        val ageMillis = kotlin.math.abs(nowMillis - location.time)
        return ageMillis < maxAgeMillis && location.hasAccuracy() && location.accuracy <= maxAccuracyMeters
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchLocationWithShortTimeout(
        context: Context,
        timeoutMs: Long
    ): Location? {
        val hasFine = MosqueGeofenceManager.hasFineLocationPermission(context)
        val hasCoarse = MosqueGeofenceManager.hasCoarseLocationPermission(context)
        if (!hasFine && !hasCoarse) {
            return null
        }

        return withTimeoutOrNull(timeoutMs) {
            val fusedClient = runCatching {
                LocationServices.getFusedLocationProviderClient(context)
            }.getOrNull() ?: return@withTimeoutOrNull null

            val lastLoc = runCatching {
                withTimeoutOrNull(1200L) {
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

            if (isLastLocationFreshAndAccurate(lastLoc)) {
                return@withTimeoutOrNull lastLoc
            }

            runCatching {
                suspendCancellableCoroutine<Location?> { continuation ->
                    val cts = CancellationTokenSource()
                    continuation.invokeOnCancellation { cts.cancel() }
                    val priority = if (hasFine) {
                        Priority.PRIORITY_HIGH_ACCURACY
                    } else {
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY
                    }
                    fusedClient.getCurrentLocation(priority, cts.token)
                        .addOnSuccessListener { loc ->
                            if (continuation.isActive) continuation.resume(loc)
                        }
                        .addOnFailureListener {
                            if (continuation.isActive) continuation.resume(null)
                        }
                }
            }.getOrNull()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun registerTempExitGeofence(
        context: Context,
        latitude: Double,
        longitude: Double,
        initialTrigger: Int = 0
    ): Boolean {
        if (!MosqueGeofenceManager.hasFineLocationPermission(context) ||
            !MosqueGeofenceManager.hasBackgroundLocationPermission(context)
        ) {
            return false
        }

        return try {
            val geofencingClient = LocationServices.getGeofencingClient(context)
            val geofence = Geofence.Builder()
                .setRequestId(MosqueGeofenceManager.GEOFENCE_ID_TEMP_LOCATION)
                .setCircularRegion(
                    latitude,
                    longitude,
                    MosqueGeofenceManager.TEMP_LOCATION_RADIUS_METERS
                )
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_EXIT)
                .build()

            val request = GeofencingRequest.Builder()
                .setInitialTrigger(initialTrigger)
                .addGeofence(geofence)
                .build()

            val pendingIntent = MosqueGeofenceManager.getGeofencePendingIntent(context)
            val registered = withTimeoutOrNull(1500L) {
                suspendCancellableCoroutine<Boolean> { continuation ->
                    geofencingClient.addGeofences(request, pendingIntent)
                        .addOnSuccessListener {
                            if (continuation.isActive) continuation.resume(true)
                        }
                        .addOnFailureListener { e ->
                            Log.w(TAG, "Temp geofence registration failed", e)
                            if (continuation.isActive) continuation.resume(false)
                        }
                }
            } ?: false

            if (registered) {
                MosqueGeofenceManager.getPrefs(context).edit()
                    .putFloat(MosqueGeofenceManager.KEY_TEMP_LOCATION_LAT, latitude.toFloat())
                    .putFloat(MosqueGeofenceManager.KEY_TEMP_LOCATION_LON, longitude.toFloat())
                    .apply()
            }
            registered
        } catch (e: Exception) {
            Log.w(TAG, "Exception registering temp geofence", e)
            false
        }
    }

    private fun ensureSilentModeChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_SILENT_MODE,
                CHANNEL_NAME_SILENT_MODE,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun showStatusNotification(
        context: Context,
        title: String,
        message: String
    ) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            ensureSilentModeChannel(manager)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_APP,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID_SILENT_MODE)
                .setSmallIcon(com.example.R.drawable.ic_stat_silent)
                .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setSilent(true)
                .setAutoCancel(true)
                .setTimeoutAfter(STATUS_NOTIFICATION_TIMEOUT_MS)
                .setContentIntent(openPi)
                .build()

            manager.notify(NOTIFICATION_ID_STATUS, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission missing when showing status", e)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to show status notification", e)
        }
    }

    private fun showDndPermissionPromptNotification(context: Context) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            ensureSilentModeChannel(manager)

            val dndSettingsIntent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val settingsPi = PendingIntent.getActivity(
                context,
                REQUEST_CODE_DND_SETTINGS,
                dndSettingsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID_SILENT_MODE)
                .setSmallIcon(com.example.R.drawable.ic_stat_silent)
                .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
                .setContentTitle("Tam sessiz için izin verin")
                .setContentText("Telefon şimdilik titreşim moduna alındı. Tam sessiz için Rahatsız Etmeyin izni verin.")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "Telefon şimdilik titreşim moduna alındı. Tam sessiz için Rahatsız Etmeyin izni verin."
                    )
                )
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setSilent(true)
                .setAutoCancel(true)
                .setTimeoutAfter(STATUS_NOTIFICATION_TIMEOUT_MS)
                .setContentIntent(settingsPi)
                .build()

            manager.notify(NOTIFICATION_ID_DND_PERMISSION, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission missing when showing DND prompt", e)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to show DND permission prompt notification", e)
        }
    }

    private fun dismissDndPermissionPromptNotification(context: Context) {
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(NOTIFICATION_ID_DND_PERMISSION)
        }
    }

    private fun showBackgroundLocationPromptNotification(context: Context) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            ensureSilentModeChannel(manager)

            val settingsIntent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val settingsPi = PendingIntent.getActivity(
                context,
                REQUEST_CODE_BG_LOCATION_SETTINGS,
                settingsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val text = "Çıkışta sesin otomatik açılması için Konum iznini 'Her zaman izin ver' olarak ayarlayın."
            val notification = NotificationCompat.Builder(context, CHANNEL_ID_SILENT_MODE)
                .setSmallIcon(com.example.R.drawable.ic_stat_silent)
                .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
                .setContentTitle("Arka plan konum izni gerekli")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setSilent(true)
                .setAutoCancel(true)
                .setTimeoutAfter(STATUS_NOTIFICATION_TIMEOUT_MS)
                .setContentIntent(settingsPi)
                .build()

            manager.notify(NOTIFICATION_ID_BG_LOCATION_PERMISSION, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission missing when showing background location prompt", e)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to show background location prompt notification", e)
        }
    }

    private fun dismissBackgroundLocationPromptNotification(context: Context) {
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(NOTIFICATION_ID_BG_LOCATION_PERMISSION)
        }
    }

    private fun triggerConfirmationHaptic(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(90L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(90L)
            }
        }
    }
}
