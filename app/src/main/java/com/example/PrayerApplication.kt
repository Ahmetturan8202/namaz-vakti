package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.local.MosqueBackgroundPreferences
import com.example.data.local.MosqueBackgroundRepository
import com.example.data.local.MosqueImageLoader
import com.example.data.update.UpdateNotifier
import com.example.data.update.UpdateScheduler
import com.example.data.worker.MosqueBackgroundPrefetchScheduler
import com.example.data.worker.PrayerTimesRefreshScheduler
import com.example.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader = MosqueImageLoader.get(this)

    override fun onCreate() {
        super.onCreate()

        MosqueBackgroundPreferences.ensureInitialized(this)

        // Initialize notification channels & schedulers without starting a foreground service from Application.onCreate()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NotificationHelper.ensureChannelsInitialized(this@PrayerApplication)
                UpdateNotifier.ensureChannelCreated(this@PrayerApplication)
                UpdateScheduler.syncPeriodicCheck(this@PrayerApplication)
                PrayerTimesRefreshScheduler.syncPeriodicRefresh(this@PrayerApplication)
                MosqueBackgroundRepository.ensureLoaded(this@PrayerApplication)
                MosqueBackgroundPrefetchScheduler.syncDailyPrefetch(this@PrayerApplication)
            } catch (_: Exception) {
                // Ignore initialization errors
            }
        }
    }
}
