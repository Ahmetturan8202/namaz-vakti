package com.example.geofence

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.core.app.ActivityCompat
import com.example.widget.WidgetUpdateHelper
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Widget'lardan ve ana ekrandan gelen 'Buradan Ayrılana Kadar Sessize Al' ve 'Sessizden Çıkar'
 * isteklerini arka planda uygulamayı açmadan anında çalıştıran BroadcastReceiver.
 */
class QuickSilenceBroadcastReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "QuickSilenceReceiver"
        const val ACTION_SILENCE_UNTIL_EXIT = "com.example.geofence.ACTION_SILENCE_UNTIL_EXIT"
        const val ACTION_UNMUTE = "com.example.geofence.ACTION_UNMUTE"
        const val ACTION_TOGGLE_SILENCE = "com.example.geofence.ACTION_TOGGLE_SILENCE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.d(TAG, "QuickSilenceBroadcastReceiver received action: $action")

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_SILENCE_UNTIL_EXIT -> {
                        handleSilenceUntilExit(context)
                    }
                    ACTION_UNMUTE -> {
                        handleUnmute(context)
                    }
                    ACTION_TOGGLE_SILENCE -> {
                        val isLocked = MosqueGeofenceManager.isTempLocationLocked(context)
                        if (isLocked) {
                            handleUnmute(context)
                        } else {
                            handleSilenceUntilExit(context)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in QuickSilenceBroadcastReceiver", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun handleSilenceUntilExit(context: Context) {
        if (!MosqueGeofenceManager.hasNotificationPolicyAccess(context)) {
            showToast(context, "Lütfen önce 'Rahatsız Etmeyin' iznini verin!")
            return
        }

        val location = getCurrentLocation(context)
        if (location != null) {
            MosqueGeofenceManager.lockCurrentLocationAndSilence(
                context = context,
                latitude = location.latitude,
                longitude = location.longitude
            ) { success, message ->
                showToast(context, message)
                WidgetUpdateHelper.updateAll(context)
            }
        } else {
            // Fallback: GPS henüz kilitlenemediyse telefonu doğrudan sessize al
            MosqueGeofenceManager.silenceDevice(
                context = context,
                vibrateOnly = true,
                mosqueName = "Konum Kilidi"
            )
            MosqueGeofenceManager.getPrefs(context).edit()
                .putBoolean(MosqueGeofenceManager.KEY_IS_TEMP_LOCATION_LOCKED, true)
                .apply()
            showToast(context, "Telefon sessize alındı.")
            WidgetUpdateHelper.updateAll(context)
        }
    }

    private fun handleUnmute(context: Context) {
        MosqueGeofenceManager.unlockCurrentLocationAndRestore(context) { success, message ->
            showToast(context, message)
            WidgetUpdateHelper.updateAll(context)
        }
    }

    private suspend fun getCurrentLocation(context: Context): Location? {
        return MosqueGeofenceManager.getCurrentLocationWithFallback(context)
    }

    private fun showToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            try {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e(TAG, "Could not show toast", e)
            }
        }
    }
}
