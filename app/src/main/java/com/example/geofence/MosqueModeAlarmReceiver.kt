package com.example.geofence

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Build
import android.util.Log
import com.example.alarm.AlarmScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.entity.MosqueEntity
import com.example.widget.WidgetUpdateHelper
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/**
 * BroadcastReceiver responsible for the Time-Bound scheduling of Smart Mosque Mode:
 * 1. 20 minutes BEFORE prayer time (ACTION_PREPARE_MOSQUE_MODE):
 *    - Wakes up using setExactAndAllowWhileIdle.
 *    - Sets up Geofence (ENTER + DWELL 20s).
 *    - Schedules 45-minute post-prayer safety timeout.
 *    - Kural 3: Immediately checks user location once with getCurrentLocation(PRIORITY_BALANCED_POWER_ACCURACY);
 *      if user is already within radius (>= 45m) of any registered mosque, silences phone directly!
 *    - Reschedules next day's Mosque Mode preparation alarms using daysMap.
 * 2. 45 minutes AFTER prayer time (ACTION_MOSQUE_MODE_TIMEOUT):
 *    - Safety timeout restores sound IF and ONLY IF IS_MUTED_BY_MOSQUE_MODE == true.
 *    - If user was already on silent/vibrate, ringer mode is NOT touched!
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

        /**
         * Schedules the safety timeout (Şart B) for 45 minutes after the prayer time.
         * Uses setExactAndAllowWhileIdle to guarantee execution during Android Doze mode.
         */
        fun scheduleSafetyTimeout(context: Context, timeoutMillis: Long, prayerName: String) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

            val intent = Intent(context, MosqueModeAlarmReceiver::class.java).apply {
                action = ACTION_MOSQUE_MODE_TIMEOUT
                putExtra(EXTRA_PRAYER_NAME, prayerName)
            }

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = PendingIntent.getBroadcast(context, REQUEST_CODE_SAFETY_TIMEOUT, intent, flags)

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeoutMillis, pendingIntent)
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, timeoutMillis, pendingIntent)
                }
                Log.d(TAG, "Safety Timeout scheduled for: ${java.util.Date(timeoutMillis)} (45 mins after $prayerName)")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to schedule safety timeout alarm", e)
            }
        }

        fun cancelSafetyTimeout(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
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
                alarmManager.cancel(pendingIntent)
            }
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
                        // 1. Zamana Bağlı Tetikleyici: Namazdan 20 dk önce uyan
                        val prayerName = intent.getStringExtra(EXTRA_PRAYER_NAME) ?: "Namaz"
                        val prayerTimeMillis = intent.getLongExtra(EXTRA_PRAYER_TIME_MILLIS, 0L)
                        Log.d(TAG, "Woke up 20 minutes before $prayerName. Preparing geofence and checking location.")

                        val db = AppDatabase.getInstance(context)
                        val settings = db.alarmSettingsDao().getSettings()
                        val isMosqueModeEnabled = settings?.mosqueModeEnabled ?: true

                        if (!isMosqueModeEnabled) {
                            Log.d(TAG, "Smart Mosque Mode is disabled in settings. Ignoring preparation.")
                            return@launch
                        }

                        try {
                            val activeMosques = db.mosqueDao().getActiveMosques()
                            if (activeMosques.isEmpty()) {
                                Log.d(TAG, "No active mosques defined in Room DB. Skipping geofence creation.")
                            } else {
                                // Sanal çiti (Geofence) kur - ENTER ve 20s DWELL ile
                                MosqueGeofenceManager.addMosqueGeofences(
                                    context = context,
                                    mosques = activeMosques,
                                    expirationMillis = 65 * 60 * 1000L // 20m before + 45m after prayer
                                )

                                // Namaz vaktinin girmesinden 45 dakika sonrasına çalışan güvenlik alarmı kur
                                val safetyTimeoutTimeMillis = if (prayerTimeMillis > 0L) {
                                    prayerTimeMillis + (45 * 60 * 1000L)
                                } else {
                                    System.currentTimeMillis() + (65 * 60 * 1000L)
                                }
                                scheduleSafetyTimeout(context, safetyTimeoutTimeMillis, prayerName)

                                // Kural 3: O saniyede bir defaya mahsus kullanıcının mevcut konumunu kontrol et.
                                // Kullanıcı o an zaten cami yarıçapı içindeyse doğrudan sessize al!
                                val vibrateOnly = settings?.mosqueModeVibrateOnly ?: true
                                checkAndSilenceIfAlreadyInMosque(context, activeMosques, vibrateOnly)
                            }
                        } finally {
                            // Her durumda bir sonraki günün cami modu hazırlık alarmlarını planla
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
                                        justTriggeredPrayerName = prayerName
                                    )
                                }
                            }
                        }
                    }

                    ACTION_MOSQUE_MODE_TIMEOUT -> {
                        // 45 dakika sonraki güvenlik alarmı
                        val prayerName = intent.getStringExtra(EXTRA_PRAYER_NAME) ?: "Namaz"
                        Log.d(TAG, "45-minute safety timeout reached for $prayerName. Restoring sound if muted by app and removing geofences.")

                        // Kural 1: restoreDeviceSound içinde IS_MUTED_BY_MOSQUE_MODE kontrol edilir;
                        // uygulama sessize almadıysa telefona kesinlikle dokunulmaz.
                        MosqueGeofenceManager.restoreDeviceSound(
                            context = context,
                            reason = "45 dk namaz süresi doldu (Güvenlik Önlemi)"
                        )
                        MosqueGeofenceManager.removeMosqueGeofences(context)
                        WidgetUpdateHelper.updateAll(context)
                    }

                    ACTION_MANUAL_RESTORE_SOUND -> {
                        Log.d(TAG, "User manually requested to restore sound.")
                        MosqueGeofenceManager.restoreDeviceSound(
                            context = context,
                            reason = "Kullanıcı tarafından açıldı"
                        )
                        MosqueGeofenceManager.removeMosqueGeofences(context)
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
     * Kural 3: Alarm tetiklendiğinde (namaza 20 dk kala), o saniyede bir defaya mahsus
     * FusedLocationProviderClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
     * ile kullanıcının mevcut konumunu kontrol eder: Eğer kullanıcı o an zaten kayıtlı camilerden
     * birinin yarıçapı (>= 45 metre) içindeyse, Geofence tetiklenmesini beklemeden doğrudan sessize alır!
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
                val configuredRadius = MosqueGeofenceManager.getGeofenceRadius(context).coerceAtLeast(45f)
                Log.d(TAG, "One-time location check: lat=${location.latitude}, lon=${location.longitude}, accuracy=${location.accuracy}m (targetRadius=${configuredRadius}m)")

                val matchedMosque = mosques.firstOrNull { mosque ->
                    val mosqueLoc = Location("mosque").apply {
                        latitude = mosque.latitude
                        longitude = mosque.longitude
                    }
                    val distance = location.distanceTo(mosqueLoc)
                    Log.d(TAG, "Distance to ${mosque.name}: ${distance}m (allowed: ${configuredRadius}m)")
                    distance <= configuredRadius
                }

                if (matchedMosque != null) {
                    Log.d(TAG, "Kullanıcı namazdan 20 dk önce zaten ${matchedMosque.name} içinde! Geofence beklemeden doğrudan sessize alınıyor.")
                    MosqueGeofenceManager.silenceDevice(
                        context = context,
                        vibrateOnly = vibrateOnly,
                        mosqueName = matchedMosque.name
                    )
                    WidgetUpdateHelper.updateAll(context)
                } else {
                    Log.d(TAG, "Kullanıcı şu an hiçbir kayıtlı caminin yarıçapı içinde değil. Geofence bekleniyor.")
                }
            } else {
                Log.d(TAG, "Anlık konum alınamadı, Geofence tetikleyicisi bekleniyor.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking location in checkAndSilenceIfAlreadyInMosque", e)
        }
    }
}
