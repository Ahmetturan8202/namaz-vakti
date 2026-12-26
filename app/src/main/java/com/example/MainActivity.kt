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
    }

    private val prayerViewModel: PrayerViewModel by viewModels()
    private val openTesbihatNonce = kotlinx.coroutines.flow.MutableStateFlow(0)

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
        }

        setContent {
            val tesbihatNonce by openTesbihatNonce.collectAsState()
            MyApplicationTheme {
                MainScreen(
                    viewModel = prayerViewModel,
                    openTesbihatNonce = tesbihatNonce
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
