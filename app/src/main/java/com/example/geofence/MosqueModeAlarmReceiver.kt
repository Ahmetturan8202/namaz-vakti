package com.example.geofence

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.alarm.AlarmScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.entity.MosqueEntity
import com.example.widget.WidgetUpdateHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * BroadcastReceiver responsible for the Time-Bound scheduling of Smart Mosque Mode:
 * 1. 20 minutes BEFORE prayer time (ACTION_PREPARE_MOSQUE_MODE):
 *    - Checks and notifies once daily if permissions are missing.
 *    - Calls syncMosqueGeofences (NEVER_EXPIRE).
 *    - Schedules 45-minute post-prayer safety timeout.
 *    - Checks user location with findMatchingMosque; silences phone directly if already inside mosque.
 *    - Reschedules next day's Mosque Mode preparation alarms.
 * 2. 45 minutes AFTER prayer time (ACTION_MOSQUE_MODE_TIMEOUT):
 *    - Restores sound if muted by app (and not locked by temp location).
 *    - Does NOT remove geofences so future prayers remain active.
 * 3. Manual sound restore (ACTION_MANUAL_RESTORE_SOUND):
 *    - Restores sound without deleting geofences.
 */
class MosqueModeAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "MosqueModeAlarmReceiver"

        const val ACTION_PREPARE_MOSQUE_MODE = "com.example.geofence.ACTION_PREPARE_MOSQUE_MODE"
        const val ACTION_MOSQUE_MODE_TIMEOUT = "com.example.geofence.ACTION_MOSQUE_MODE_TIMEOUT"
        const val ACTION_MANUAL_RESTORE_SOUND = "com.example.geofence.ACTION_MANUAL_RESTORE_SOUND"

        const val EXTRA_PRAYER_NAME = "extra_prayer_name"
        const val EXTRA_PRAYER_TIME_MILLIS = "extra_prayer_time_millis"

        const val REQUEST_CODE_PREPARATION_BASE = 5000
        const val REQUEST_CODE_SAFETY_TIMEOUT = 5999
        const val KEY_SAFETY_TIMEOUT_MILLIS = "key_safety_timeout_millis"
        const val KEY_SAFETY_TIMEOUT_PRAYER_NAME = "key_safety_timeout_prayer_name"

        /**
         * Schedules safety timeout 45 minutes after prayer time.
         */
        fun scheduleSafetyTimeout(context: Context, timeoutMillis: Long, prayerName: String) {
            val intent = Intent(context, MosqueModeAlarmReceiver::class.java).apply {
                action = ACTION_MOSQUE_MODE_TIMEOUT
                putExtra(EXTRA_PRAYER_NAME, prayerName)
            }

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = PendingIntent.getBroadcast(context, REQUEST_CODE_SAFETY_TIMEOUT, intent, flags)

            com.example.alarm.ReliableAlarm.schedule(context, timeoutMillis, pendingIntent)
            MosqueGeofenceManager.getPrefs(context).edit()
                .putLong(KEY_SAFETY_TIMEOUT_MILLIS, timeoutMillis)
                .putString(KEY_SAFETY_TIMEOUT_PRAYER_NAME, prayerName)
                .apply()
            Log.d(TAG, "Safety Timeout scheduled for: ${Date(timeoutMillis)} (45 mins after $prayerName)")
        }

        fun cancelSafetyTimeout(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            val intent = Intent(context, MosqueModeAlarmReceiver::class.java).apply {
                action = ACTION_MOSQUE_MODE_TIMEOUT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_SAFETY_TIMEOUT,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager?.cancel(pendingIntent)
            }
            MosqueGeofenceManager.getPrefs(context).edit()
                .remove(KEY_SAFETY_TIMEOUT_MILLIS)
                .remove(KEY_SAFETY_TIMEOUT_PRAYER_NAME)
                .apply()
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.d(TAG, "Received broadcast action: $action")

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_PREPARE_MOSQUE_MODE -> {
                        val prayerName = intent.getStringExtra(EXTRA_PRAYER_NAME) ?: "Namaz"
                        val prayerTimeMillis = intent.getLongExtra(EXTRA_PRAYER_TIME_MILLIS, 0L)
                        Log.d(TAG, "Woke up before $prayerName. Preparing geofences and checking location.")

                        val db = AppDatabase.getInstance(context)
                        val settings = db.alarmSettingsDao().getSettings()
                        val isMosqueModeEnabled = settings?.mosqueModeEnabled ?: true

                        if (!isMosqueModeEnabled) {
                            Log.d(TAG, "Smart Mosque Mode is disabled in settings. Ignoring preparation.")
                            return@launch
                        }

                        var hasActiveMosques = false
                        try {
                            val activeMosques = db.mosqueDao().getActiveMosques()
                            hasActiveMosques = activeMosques.isNotEmpty()
                            if (activeMosques.isEmpty()) {
                                Log.d(TAG, "No active mosques defined in Room DB. Skipping geofence creation.")
                            } else {
                                // Check daily permissions warning only when mode is enabled AND at least one active mosque exists
                                MosqueGeofenceManager.checkAndNotifyMissingPermissionsDaily(context)

                                // Sync geofences with NEVER_EXPIRE
                                MosqueGeofenceManager.syncMosqueGeofences(context)

                                // Schedule 45-minute post-prayer safety timeout
                                val safetyTimeoutTimeMillis = if (prayerTimeMillis > 0L) {
                                    prayerTimeMillis + (45 * 60 * 1000L)
                                } else {
                                    System.currentTimeMillis() + (65 * 60 * 1000L)
                                }
                                scheduleSafetyTimeout(context, safetyTimeoutTimeMillis, prayerName)

                                // Check current user location once
                                val vibrateOnly = settings?.mosqueModeVibrateOnly ?: true
                                checkAndSilenceIfAlreadyInMosque(context, activeMosques, vibrateOnly)
                            }
                        } finally {
                            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                            if (alarmManager != null && settings != null) {
                                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                val allDays = db.prayerDao().getAllDays()
                                val daysMap = allDays.associateBy { it.date }
                                val anchorDay = db.prayerDao().getDay(todayStr) ?: db.prayerDao().getLatestDay()
                                if (anchorDay != null) {
                                    AlarmScheduler.scheduleMosqueModeAlarms(
                                        context = context,
                                        alarmManager = alarmManager,
                                        todayEntity = anchorDay,
                                        settings = settings,
                                        daysMap = daysMap,
                                        justTriggeredPrayerName = prayerName,
                                        hasActiveMosquesOverride = hasActiveMosques
                                    )
                                }
                            }
                        }
                    }

                    ACTION_MOSQUE_MODE_TIMEOUT -> {
                        val prayerName = intent.getStringExtra(EXTRA_PRAYER_NAME) ?: "Namaz"
                        Log.d(TAG, "45-minute safety timeout reached for $prayerName. Restoring sound if muted by app.")

                        MosqueGeofenceManager.clearInsideMosqueIds(context)
                        MosqueGeofenceManager.noteUnmuteOutsideApp(context)
                        if (!MosqueGeofenceManager.isTempLocationLocked(context)) {
                            MosqueGeofenceManager.restoreDeviceSound(
                                context = context,
                                reason = "45 dk namaz süresi doldu (Güvenlik Önlemi)"
                            )
                        }
                        // Do NOT remove geofences so subsequent prayers trigger properly
                        WidgetUpdateHelper.updateAll(context)
                    }

                    ACTION_MANUAL_RESTORE_SOUND -> {
                        Log.d(TAG, "User manually requested to restore sound.")
                        MosqueGeofenceManager.recordManualUnmute(context)
                        MosqueGeofenceManager.clearInsideMosqueIds(context)
                        MosqueGeofenceManager.restoreDeviceSound(
                            context = context,
                            reason = "Kullanıcı tarafından açıldı"
                        )
                        // Do NOT remove geofences
                        cancelSafetyTimeout(context)
                        WidgetUpdateHelper.updateAll(context)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling mosque mode alarm action: $action", e)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    /**
     * One-time check on preparation alarm.
     * Uses pure findMatchingMosque to eliminate code duplication.
     */
    @SuppressLint("MissingPermission")
    private suspend fun checkAndSilenceIfAlreadyInMosque(
        context: Context,
        mosques: List<MosqueEntity>,
        vibrateOnly: Boolean
    ) {
        if (!MosqueGeofenceManager.hasFineLocationPermission(context)) {
            Log.d(TAG, "Fine location permission not granted, skipping one-time check.")
            return
        }

        if (!MosqueGeofenceManager.hasNotificationPolicyAccess(context)) {
            Log.d(TAG, "Notification policy access not granted, skipping one-time check.")
            return
        }

        try {
            val location = MosqueGeofenceManager.getCurrentLocationWithFallback(context)

            if (location != null) {
                val configuredRadius = MosqueGeofenceManager.getGeofenceRadius(context)
                when (val match = MosqueGeofenceManager.evaluateMosqueLocation(location, mosques, configuredRadius)) {
                    is MosqueGeofenceManager.MosqueLocationMatch.Inside -> {
                        val matchedMosque = match.mosque
                        if (!MosqueGeofenceManager.mayAutoSilence(context, matchedMosque, location)) return
                        Log.d(TAG, "User already inside ${matchedMosque.name} 20m before prayer. Silencing phone directly.")
                        MosqueGeofenceManager.addInsideMosqueId(context, "mosque_${matchedMosque.id}")
                        MosqueGeofenceManager.silenceDevice(
                            context = context,
                            vibrateOnly = vibrateOnly,
                            mosqueName = matchedMosque.name,
                            mosqueId = matchedMosque.id
                        )
                        WidgetUpdateHelper.updateAll(context)
                    }
                    is MosqueGeofenceManager.MosqueLocationMatch.Outside -> {
                        Log.d(TAG, "User is not currently inside any mosque. Waiting for geofence.")
                    }
                    is MosqueGeofenceManager.MosqueLocationMatch.Unusable -> {
                        Log.d(TAG, "Preparation location check unusable/uncertain; skipping change.")
                        MosqueGeofenceManager.recordDiagnosticStatus(context, "Bilinmiyor", "Konum yetersiz")
                    }
                }
            } else {
                Log.d(TAG, "Location could not be fetched on preparation check, waiting for geofence.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking location in checkAndSilenceIfAlreadyInMosque", e)
        }
    }
}
