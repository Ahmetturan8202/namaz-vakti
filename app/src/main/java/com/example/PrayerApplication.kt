package com.example

import android.app.Application
import com.example.data.update.UpdateNotifier
import com.example.data.update.UpdateScheduler
import com.example.data.worker.PrayerTimesRefreshScheduler
import com.example.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // Initialize notification channels & schedulers without starting a foreground service from Application.onCreate()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NotificationHelper.ensureChannelsInitialized(this@PrayerApplication)
                UpdateNotifier.ensureChannelCreated(this@PrayerApplication)
                UpdateScheduler.syncPeriodicCheck(this@PrayerApplication)
                PrayerTimesRefreshScheduler.syncPeriodicRefresh(this@PrayerApplication)
            } catch (_: Exception) {
                // Ignore initialization errors
            }
        }
    }
}
