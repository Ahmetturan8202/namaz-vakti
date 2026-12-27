package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.example.data.local.AppDatabase
import com.example.data.update.UpdateInstaller
import com.example.data.update.UpdateNotifier
import com.example.service.PrayerForegroundService
import com.example.ui.screens.MainScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.PrayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_TESBIHAT = "com.example.EXTRA_OPEN_TESBIHAT"
        const val EXTRA_OPEN_QURAN_AUDIO = "com.example.EXTRA_OPEN_QURAN_AUDIO"
        const val EXTRA_OPEN_WEEKLY_SUMMARY = "com.example.EXTRA_OPEN_WEEKLY_SUMMARY"
    }

    private val prayerViewModel: PrayerViewModel by viewModels()
    private val openTesbihatNonce = kotlinx.coroutines.flow.MutableStateFlow(0)
    private val openQuranAudioNonce = kotlinx.coroutines.flow.MutableStateFlow(0)
    private val openWeeklySummaryNonce = kotlinx.coroutines.flow.MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            UpdateNotifier.consumeUpdateFromIntent(intent)?.let { info ->
                UpdateInstaller.startDownloadAndInstall(this, info)
            }
            if (intent?.getBooleanExtra(EXTRA_OPEN_TESBIHAT, false) == true) {
                openTesbihatNonce.value += 1
                intent.removeExtra(EXTRA_OPEN_TESBIHAT)
            }
            if (intent?.getBooleanExtra(EXTRA_OPEN_QURAN_AUDIO, false) == true) {
                openQuranAudioNonce.value += 1
                intent.removeExtra(EXTRA_OPEN_QURAN_AUDIO)
            }
            if (intent?.getBooleanExtra(EXTRA_OPEN_WEEKLY_SUMMARY, false) == true) {
                openWeeklySummaryNonce.value += 1
                intent.removeExtra(EXTRA_OPEN_WEEKLY_SUMMARY)
            }
        }

        setContent {
            val tesbihatNonce by openTesbihatNonce.collectAsState()
            val quranAudioNonce by openQuranAudioNonce.collectAsState()
            val weeklySummaryNonce by openWeeklySummaryNonce.collectAsState()
            MyApplicationTheme {
                MainScreen(
                    viewModel = prayerViewModel,
                    openTesbihatNonce = tesbihatNonce,
                    openQuranAudioNonce = quranAudioNonce,
                    openWeeklySummaryNonce = weeklySummaryNonce
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        UpdateNotifier.consumeUpdateFromIntent(intent)?.let { info ->
            UpdateInstaller.startDownloadAndInstall(this, info)
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_TESBIHAT, false)) {
            openTesbihatNonce.value += 1
            intent.removeExtra(EXTRA_OPEN_TESBIHAT)
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_QURAN_AUDIO, false)) {
            openQuranAudioNonce.value += 1
            intent.removeExtra(EXTRA_OPEN_QURAN_AUDIO)
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_WEEKLY_SUMMARY, false)) {
            openWeeklySummaryNonce.value += 1
            intent.removeExtra(EXTRA_OPEN_WEEKLY_SUMMARY)
        }
    }

    override fun onResume() {
        super.onResume()
        startPrayerForegroundServiceIfAllowed()
        lifecycleScope.launch {
            runCatching {
                com.example.geofence.SilenceController.completePendingLocationLockIfNeeded(applicationContext)
                com.example.geofence.MosqueGeofenceManager.syncMosqueGeofences(applicationContext)
                com.example.geofence.MosqueGeofenceManager.reconcileSilenceState(applicationContext)
            }
        }
    }

    private fun startPrayerForegroundServiceIfAllowed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        lifecycleScope.launch {
            try {
                val shouldStart = withContext(Dispatchers.IO) {
                    val db = AppDatabase.getInstance(applicationContext)
                    val settings = db.alarmSettingsDao().getSettings()
                    settings?.foregroundServiceEnabled != false
                }
                if (shouldStart &&
                    !isFinishing &&
                    !isDestroyed &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                ) {
                    val serviceIntent = Intent(applicationContext, PrayerForegroundService::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        ContextCompat.startForegroundService(applicationContext, serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }
                }
            } catch (e: Exception) {
                Log.w("MainActivity", "Skipping foreground service start safely", e)
            }
        }
    }
}
