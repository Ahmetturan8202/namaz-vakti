package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.alarm.AlarmActivity
import com.example.alarm.AlarmFullScreenHelper
import com.example.audio.SoundPlaybackPolicy
import com.example.data.local.AdhanAudioCatalog
import com.example.data.local.AppDatabase
import com.example.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AlarmService : Service() {

    companion object {
        private const val TAG = "AlarmService"
        const val ACTION_START_AGGRESSIVE_ALARM = "com.example.ACTION_START_AGGRESSIVE_ALARM"
        const val ACTION_STOP_ALARM = "com.example.ACTION_STOP_ALARM"
        const val ACTION_ALARM_STOPPED = "com.example.ACTION_ALARM_STOPPED"
        const val MAX_AGGRESSIVE_ALARM_DURATION_MS = 10 * 60 * 1000L
        const val CHANNEL_ID = NotificationHelper.CHANNEL_ID_AGGRESSIVE
        const val NOTIFICATION_ID = 2001

        private val _isAlarmActive = MutableStateFlow(false)
        val isAlarmActive: StateFlow<Boolean> = _isAlarmActive.asStateFlow()
    }

    private var mediaPlayer: MediaPlayer? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    @Volatile
    private var isStopped = false
    @Volatile
    private var isForeground = false
    @Volatile
    private var completedPlays = 0
    @Volatile
    private var hasTriedFallback = false
    private var playbackJob: Job? = null
    private var autoStopJob: Job? = null

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
            stopAlarm()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        createNotificationChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            if (!isForeground) {
                promoteToForegroundSafely(buildSafeFallbackNotification())
            }
            stopAlarm()
            return START_NOT_STICKY
        }

        if (intent.action == ACTION_STOP_ALARM) {
            if (!isForeground) {
                promoteToForegroundSafely(buildSafeFallbackNotification())
            }
            stopAlarm()
            return START_NOT_STICKY
        }

        isStopped = false
        completedPlays = 0
        hasTriedFallback = false

        val prayerName = intent.getStringExtra("prayer_name") ?: "Sabah Namazı Vakti Çıkıyor"
        val prayerTime = intent.getStringExtra("prayer_time") ?: ""

        // (b) 10 sn parlak ekran wake lock (alarm başlarken ekranı uyandırır)
        AlarmFullScreenHelper.releaseWakeLockSafely(screenWakeLock)
        screenWakeLock = AlarmFullScreenHelper.acquireScreenWakeLock(
            context = this,
            tag = "PrayerApp:AlarmScreenWakeLock",
            timeoutMs = AlarmFullScreenHelper.DEFAULT_SCREEN_WAKELOCK_TIMEOUT_MS
        )

        val promoted = promoteToForegroundSafely(buildForegroundNotification(prayerName, prayerTime))
            || promoteToForegroundSafely(buildSafeFallbackNotification())
        if (!promoted) {
            Log.e(TAG, "Failed to start foreground alarm service safely")
            stopAlarm()
            return START_NOT_STICKY
        }

        // (c) AlarmActivity'yi doğrudan servisten de başlatmayı dene
        _isAlarmActive.value = true
        launchAlarmActivitySafely(prayerName, prayerTime)

        playbackJob?.cancel()
        playbackJob = serviceScope.launch {
            startSoundPlayback()
        }

        // Agresif sabah alarmı kullanıcı kapatana kadar çalar; güvenlik sınırı 10 dakika.
        autoStopJob?.cancel()
        autoStopJob = serviceScope.launch {
            delay(MAX_AGGRESSIVE_ALARM_DURATION_MS)
            if (!isStopped) {
                Log.i(TAG, "Aggressive alarm reached 10-minute safety cap; stopping.")
                stopAlarm()
            }
        }

        startVibration()

        return START_NOT_STICKY
    }

    private fun launchAlarmActivitySafely(prayerName: String, prayerTime: String) {
        try {
            val activityIntent = Intent(this, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("prayer_name", prayerName)
                putExtra("prayer_time", prayerTime)
            }
            startActivity(activityIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Direct startActivity for AlarmActivity failed; fullScreenIntent handles fallback", e)
        }
    }

    private fun promoteToForegroundSafely(notification: Notification): Boolean {
        return try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            isForeground = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground alarm service", e)
            false
        }
    }

    private fun buildSafeFallbackNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(this, com.example.R.color.brand_primary))
            .setContentTitle("Sabah Namazı Alarmı")
            .setContentText("Alarm hazırlanıyor...")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .build()
    }

    private fun acquireWakeLock() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "PrayerApp:AlarmServiceWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(15 * 60 * 1000L) // 15 min max safety
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire wakelock safely", e)
        }
        AlarmFullScreenHelper.releaseWakeLockSafely(screenWakeLock)
        screenWakeLock = AlarmFullScreenHelper.acquireScreenWakeLock(
            context = this,
            tag = "PrayerApp:AlarmScreenWakeLock",
            timeoutMs = AlarmFullScreenHelper.DEFAULT_SCREEN_WAKELOCK_TIMEOUT_MS
        )
    }

    private fun getSystemAlarmFallbackUri(): Uri? {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    }

    private suspend fun startSoundPlayback() {
        if (isStopped) return
        val settings = try {
            AppDatabase.getInstance(applicationContext).alarmSettingsDao().getSettings()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load alarm settings", e)
            null
        }
        if (isStopped) return

        val uriStr = settings?.selectedSoundUri
        val soundUri: Uri? = when {
            uriStr.isNullOrBlank() || AdhanAudioCatalog.isLegacyRawSoundUri(uriStr) -> {
                getSystemAlarmFallbackUri()
            }
            else -> runCatching { Uri.parse(uriStr) }.getOrNull() ?: getSystemAlarmFallbackUri()
        }

        if (soundUri == null) {
            Log.e(TAG, "No alarm audio URI available")
            stopAlarm()
            return
        }

        playUriAsync(soundUri, isFallback = false)
    }

    private fun playUriAsync(soundUri: Uri, isFallback: Boolean) {
        if (isStopped) return
        if (isFallback) {
            hasTriedFallback = true
        }
        completedPlays = 0

        synchronized(this) {
            if (isStopped) return
            releaseMediaPlayerLocked()

            try {
                requestAudioFocus()
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    // Agresif sabah alarmı kullanıcı kapatana kadar (en fazla 10 dk) döngüde çalar.
                    isLooping = true
                    setDataSource(applicationContext, soundUri)
                    setOnPreparedListener { mp ->
                        if (isStopped || mediaPlayer !== mp) {
                            runCatching { mp.release() }
                            return@setOnPreparedListener
                        }
                        runCatching { mp.start() }.onFailure { err ->
                            Log.e(TAG, "Failed starting alarm MediaPlayer", err)
                            handlePlaybackFailure(isFallback)
                        }
                    }
                    setOnCompletionListener { mp ->
                        if (isStopped || mediaPlayer !== mp) return@setOnCompletionListener
                        completedPlays += 1
                        val durationMs = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                        if (SoundPlaybackPolicy.shouldRepeatAfterCompletion(durationMs, completedPlays)) {
                            Log.d(TAG, "Short alarm audio ($durationMs ms) repeating ($completedPlays/${SoundPlaybackPolicy.MAX_SHORT_AUDIO_PLAYS})")
                            runCatching {
                                mp.seekTo(0)
                                mp.start()
                            }.onFailure { err ->
                                Log.w(TAG, "Failed repeating short alarm audio", err)
                                stopAlarm()
                            }
                        } else {
                            Log.d(TAG, "Alarm audio finished (duration=$durationMs ms, plays=$completedPlays), stopping service")
                            stopAlarm()
                        }
                    }
                    setOnErrorListener { _, what, extra ->
                        Log.e(TAG, "MediaPlayer error: what=$what extra=$extra uri=$soundUri")
                        handlePlaybackFailure(isFallback)
                        true
                    }
                }
                mediaPlayer = player
                player.prepareAsync()
            } catch (e: SecurityException) {
                Log.e(TAG, "SecurityException: no read permission for URI $soundUri, falling back to system alarm", e)
                handlePlaybackFailure(isFallback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to prepare alarm sound $soundUri, falling back to system alarm", e)
                handlePlaybackFailure(isFallback)
            }
        }
    }

    private fun handlePlaybackFailure(alreadyFallback: Boolean) {
        if (isStopped) return
        if (!alreadyFallback && !hasTriedFallback) {
            val fallbackUri = getSystemAlarmFallbackUri()
            if (fallbackUri != null) {
                playUriAsync(fallbackUri, isFallback = true)
                return
            }
        }
        Log.e(TAG, "Alarm fallback playback failed or unavailable; stopping alarm safely")
        stopAlarm()
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                audioFocusRequest = request
                manager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to request alarm audio focus", e)
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(audioFocusChangeListener)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to abandon alarm audio focus", e)
        }
    }

    private fun releaseMediaPlayerLocked() {
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching {
                player.setOnPreparedListener(null)
                player.setOnCompletionListener(null)
                player.setOnErrorListener(null)
            }
            runCatching {
                if (player.isPlaying) {
                    player.stop()
                }
            }
            runCatching { player.release() }
        }
    }

    private fun startVibration() {
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vibratorManager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }

            val pattern = longArrayOf(0, 800, 400, 800, 400, 1000)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start vibration safely", e)
        }
    }

    private fun stopAlarm() {
        val wasActive = !isStopped || _isAlarmActive.value
        isStopped = true
        playbackJob?.cancel()
        playbackJob = null
        autoStopJob?.cancel()
        autoStopJob = null
        _isAlarmActive.value = false

        synchronized(this) {
            releaseMediaPlayerLocked()
        }
        abandonAudioFocus()

        try {
            vibrator?.cancel()
            vibrator = null
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling vibrator", e)
        }

        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing wakelock", e)
        }
        AlarmFullScreenHelper.releaseWakeLockSafely(screenWakeLock)
        screenWakeLock = null

        try {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.cancel(NOTIFICATION_ID)
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling notification", e)
        }

        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        isForeground = false
        if (wasActive) {
            runCatching {
                sendBroadcast(
                    Intent(ACTION_ALARM_STOPPED).setPackage(packageName)
                )
            }
        }
        stopSelf()
    }

    private fun buildForegroundNotification(prayerName: String, prayerTime: String): Notification {
        val fullScreenIntent = Intent(this, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("prayer_name", prayerName)
            putExtra("prayer_time", prayerTime)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(this, AlarmService::class.java).apply {
            action = ACTION_STOP_ALARM
        }
        val dismissPendingIntent = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 1,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (prayerTime.isNotBlank()) {
            "$prayerName ($prayerTime) · Durdurmak için dokunun."
        } else {
            "Sabah namazını kılmayı unutmayın."
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(this, com.example.R.color.brand_primary))
            .setContentTitle(prayerName)
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Durdur", dismissPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        NotificationHelper.ensureAggressiveAlarmChannelCreated(this)
    }

    override fun onDestroy() {
        stopAlarm()
        serviceJob.cancel()
        super.onDestroy()
    }
}
