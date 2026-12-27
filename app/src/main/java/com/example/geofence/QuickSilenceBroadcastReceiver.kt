package com.example.geofence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget'lardan veya sistem/bildirim kısayollarından gelen 'Buradan Ayrılana Kadar Sessize Al',
 * 'Sesi Aç' ve 'Durumu Değiştir' isteklerini arka planda çalıştıran BroadcastReceiver.
 */
class QuickSilenceBroadcastReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "QuickSilenceReceiver"
        const val ACTION_SILENCE_UNTIL_EXIT = "com.example.geofence.ACTION_SILENCE_UNTIL_EXIT"
        const val ACTION_UNMUTE = "com.example.geofence.ACTION_UNMUTE"
        const val ACTION_NEVER_SILENCE_HERE = "com.example.geofence.ACTION_NEVER_SILENCE_HERE"
        const val ACTION_TOGGLE_SILENCE = "com.example.geofence.ACTION_TOGGLE_SILENCE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.d(TAG, "QuickSilenceBroadcastReceiver received action: $action")

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_SILENCE_UNTIL_EXIT -> SilenceController.silence(context)
                    ACTION_UNMUTE -> SilenceController.unmute(context)
                    ACTION_NEVER_SILENCE_HERE -> SilenceController.neverSilenceHere(context)
                    ACTION_TOGGLE_SILENCE -> SilenceController.toggle(context)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in QuickSilenceBroadcastReceiver", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
