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
import com.example.alarm.ReliableAlarm
import com.example.alarm.WakeTaskLogic
import com.example.alarm.WakeTaskPreferences
import com.example.alarm.WakeTaskType
import com.example.alarm.PendingSnoozeState
import com.example.audio.SoundPlaybackPolicy
import com.example.data.local.AdhanAudioCatalog
import com.example.data.local.AppDatabase
import com.example.data.local.DayTimelineLogic
import com.example.notification.NotificationHelper
import com.example.receiver.AlarmSnoozeReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale

class AlarmService : Service() {

    companion object {
        private const val TAG = "AlarmService"
        const val ACTION_START_AGGRESSIVE_ALARM = "com.example.ACTION_START_AGGRESSIVE_ALARM"
        const val ACTION_STOP_ALARM = "com.example.ACTION_STOP_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.example.ACTION_SNOOZE_ALARM"
        const val ACTION_ALARM_STOPPED = "com.example.ACTION_ALARM_STOPPED"
        const val EXTRA_ALARM_STARTED_AT_MS = "extra_alarm_started_at_ms"
        const val EXTRA_SUNRISE_MILLIS = "extra_sunrise_millis"
        const val MAX_AGGRESSIVE_ALARM_DURATION_MS = 10 * 60 * 1000L
        const val CHANNEL_ID = NotificationHelper.CHANNEL_ID_AGGRESSIVE
        const val CHANNEL_ID_SNOOZE_STATUS = "channel_alarm_snooze_status"
        const val NOTIFICATION_ID = 2001
        const val SNOOZE_NOTIFICATION_ID = 2002

        private val _isAlarmActive = MutableStateFlow(false)
        val isAlarmActive: StateFlow<Boolean> = _isAlarmActive.asStateFlow()

        private val _alarmStartedAtMs = MutableStateFlow(0L)
        val alarmStartedAtMs: StateFlow<Long> = _alarmStartedAtMs.asStateFlow()

        internal fun resolveSunriseMillis(
            prayerTime: String?,
            intentSunriseMillis: Long,
            dbSunriseTime: String?,
            nowMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Long? {
            if (intentSunriseMillis > 0L) return intentSunriseMillis
            val time = DayTimelineLogic.parseTime(prayerTime)
                ?: DayTimelineLogic.parseTime(dbSunriseTime)
                ?: return null
            val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
            val candidateToday = DayTimelineLogic.toEpochMillis(today, time, zoneId)
            return if (nowMillis - candidateToday > 12L * 3_600_000L) {
                DayTimelineLogic.toEpochMillis(today.plusDays(1), time, zoneId)
            } else {
                candidateToday
            }
        }

        fun cancelSnoozeNotification(context: Context) {
            runCatching {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager?.cancel(SNOOZE_NOTIFICATION_ID)
            }
        }

        fun cancelPendingSnooze(context: Context) {
            val appContext = context.applicationContext
            runCatching {
                val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                val cancelIntent = Intent(appContext, AlarmSnoozeReceiver::class.java)
                val pi = PendingIntent.getBroadcast(
                    appContext,
                    AlarmSnoozeReceiver.REQUEST_CODE_SNOOZE,
                    cancelIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager?.cancel(pi)
                pi.cancel()
            }
            WakeTaskPreferences.clearPendingSnooze(appContext)
            cancelSnoozeNotification(appContext)
        }

        internal fun showSnoozePendingNotification(
            context: Context,
            triggerAtMillis: Long,
            prayerName: String
        ) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID_SNOOZE_STATUS,
                    "Erteleme Durumu",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Ertelenen sabah alarmı bilgisini sessiz olarak gösterir"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }

            val formattedTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(triggerAtMillis))
            val cancelIntent = Intent(context, AlarmSnoozeReceiver::class.java).apply {
                action = AlarmSnoozeReceiver.ACTION_CANCEL_SNOOZE
            }
            val cancelPi = PendingIntent.getBroadcast(
                context,
                AlarmSnoozeReceiver.REQUEST_CODE_SNOOZE + 1,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val openAppPi = PendingIntent.getActivity(
                context,
                SNOOZE_NOTIFICATION_ID,
                Intent(context, com.example.MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID_SNOOZE_STATUS)
                .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
                .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
                .setContentTitle("Alarm $formattedTime'a ertelendi")
                .setContentText("$prayerName ertelemesi beklemede.")
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(openAppPi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Ertelemeyi iptal et", cancelPi)
                .build()

            runCatching { manager.notify(SNOOZE_NOTIFICATION_ID, notification) }
        }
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
    private var volumeRampJob: Job? = null
    private var callMonitorJob: Job? = null
    private var currentPrayerName: String = "Sabah Namazı Vakti Çıkıyor"
    private var currentPrayerTime: String = ""
    private var currentUsedSnoozeCount: Int = 0
    @Volatile
    private var currentSunriseMillis: Long? = null
    @Volatile
    internal var isSilencedForCall = false
    @Volatile
    internal var isVibratingForTest = false
    @Volatile
    private var currentVolume = 1f

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> stopAlarm()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pauseForCallIfNeeded(true)
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (!isInPhoneCall()) {
                    pauseForCallIfNeeded(false)
                }
            }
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
            cancelPendingSnooze(this)
            stopAlarm()
            return START_NOT_STICKY
        }

        if (intent.action == ACTION_SNOOZE_ALARM) {
            if (!_isAlarmActive.value || isStopped) {
                if (!isForeground) {
                    promoteToForegroundSafely(buildSafeFallbackNotification())
                }
                stopAlarm()
                return START_NOT_STICKY
            }
            if (!isForeground) {
                promoteToForegroundSafely(buildSafeFallbackNotification())
            }
            val cfg = WakeTaskPreferences.readConfig(this)
            val prayerName = intent.getStringExtra("prayer_name") ?: currentPrayerName
            val prayerTime = intent.getStringExtra("prayer_time") ?: currentPrayerTime
            val used = intent.getIntExtra(AlarmSnoozeReceiver.EXTRA_USED_SNOOZE_COUNT, currentUsedSnoozeCount)
            val nowMs = System.currentTimeMillis()
            val sunriseMs = resolveSunriseMillis(
                prayerTime = prayerTime,
                intentSunriseMillis = intent.getLongExtra(EXTRA_SUNRISE_MILLIS, currentSunriseMillis ?: 0L),
                dbSunriseTime = null,
                nowMillis = nowMs
            )
            if (WakeTaskLogic.canSnoozeBeforeSunrise(used, cfg.maxSnoozes, cfg.snoozeMinutes, nowMs, sunriseMs)) {
                val triggerAt = nowMs + cfg.snoozeMinutes * 60_000L
                val nextUsed = used + 1
                WakeTaskPreferences.savePendingSnooze(
                    this,
                    PendingSnoozeState(
                        triggerAtMillis = triggerAt,
                        prayerName = prayerName,
                        prayerTime = prayerTime,
                        usedCount = nextUsed
                    )
                )
                val snoozeIntent = Intent(this, AlarmSnoozeReceiver::class.java).apply {
                    putExtra("prayer_name", prayerName)
                    putExtra("prayer_time", prayerTime)
                    putExtra(AlarmSnoozeReceiver.EXTRA_USED_SNOOZE_COUNT, nextUsed)
                    if (sunriseMs != null) {
                        putExtra(EXTRA_SUNRISE_MILLIS, sunriseMs)
                    }
                }
                val snoozePi = PendingIntent.getBroadcast(
                    this,
                    AlarmSnoozeReceiver.REQUEST_CODE_SNOOZE,
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                ReliableAlarm.schedule(this, triggerAt, snoozePi)
                showSnoozePendingNotification(this, triggerAt, prayerName)
                stopAlarm()
            } else {
                // Erteleme artık mümkün değil: alarm ÇALMAYA DEVAM EDER, bildirim "Ertele" düğmesi olmadan yenilenir
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                runCatching {
                    nm?.notify(
                        NOTIFICATION_ID,
                        buildForegroundNotification(
                            currentPrayerName, currentPrayerTime, currentUsedSnoozeCount,
                            _alarmStartedAtMs.value, sunriseMs ?: currentSunriseMillis
                        )
                    )
                }
            }
            return START_NOT_STICKY
        }

        isStopped = false
        isSilencedForCall = isInPhoneCall()
        completedPlays = 0
        hasTriedFallback = false

        val prayerName = intent.getStringExtra("prayer_name") ?: "Sabah Namazı Vakti Çıkıyor"
        val prayerTime = intent.getStringExtra("prayer_time") ?: ""
        val usedSnoozes = intent.getIntExtra(AlarmSnoozeReceiver.EXTRA_USED_SNOOZE_COUNT, 0)
        val startedAt = System.currentTimeMillis()
        currentPrayerName = prayerName
        currentPrayerTime = prayerTime
        currentUsedSnoozeCount = usedSnoozes
        currentSunriseMillis = resolveSunriseMillis(
            prayerTime = prayerTime,
            intentSunriseMillis = intent.getLongExtra(EXTRA_SUNRISE_MILLIS, 0L),
            dbSunriseTime = null,
            nowMillis = startedAt
        )
        _alarmStartedAtMs.value = startedAt
        WakeTaskPreferences.clearPendingSnooze(this)
        cancelSnoozeNotification(this)

        // (b) 10 sn parlak ekran wake lock (alarm başlarken ekranı uyandırır)
        AlarmFullScreenHelper.releaseWakeLockSafely(screenWakeLock)
        screenWakeLock = AlarmFullScreenHelper.acquireScreenWakeLock(
            context = this,
            tag = "PrayerApp:AlarmScreenWakeLock",
            timeoutMs = AlarmFullScreenHelper.DEFAULT_SCREEN_WAKELOCK_TIMEOUT_MS
        )

        val promoted = promoteToForegroundSafely(
            buildForegroundNotification(prayerName, prayerTime, usedSnoozes, startedAt, currentSunriseMillis)
        ) || promoteToForegroundSafely(buildSafeFallbackNotification())
        if (!promoted) {
            Log.e(TAG, "Failed to start foreground alarm service safely")
            stopAlarm()
            return START_NOT_STICKY
        }

        // (c) AlarmActivity'yi doğrudan servisten de başlatmayı dene
        _isAlarmActive.value = true
        launchAlarmActivitySafely(prayerName, prayerTime, usedSnoozes, startedAt, currentSunriseMillis)

        playbackJob?.cancel()
        playbackJob = serviceScope.launch {
            if (currentSunriseMillis == null) {
                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(startedAt))
                val todayDay = runCatching { AppDatabase.getInstance(applicationContext).prayerDao().getDay(todayStr) }.getOrNull()
                val resolvedFromDb = resolveSunriseMillis(prayerTime, 0L, todayDay?.sunrise, startedAt)
                if (resolvedFromDb != null && !isStopped) {
                    currentSunriseMillis = resolvedFromDb
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    runCatching {
                        nm?.notify(
                            NOTIFICATION_ID,
                            buildForegroundNotification(prayerName, prayerTime, usedSnoozes, startedAt, resolvedFromDb)
                        )
                    }
                }
            }
            startSoundPlayback()
        }

        callMonitorJob?.cancel()
        callMonitorJob = serviceScope.launch {
            while (!isStopped) {
                val inCall = isInPhoneCall()
                if (inCall != isSilencedForCall) {
                    pauseForCallIfNeeded(inCall)
                }
                delay(1_000L)
            }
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

        if (!isSilencedForCall) {
            startVibration()
        }

        return START_NOT_STICKY
    }

    private fun isInPhoneCall(): Boolean {
        val mode = runCatching { audioManager?.mode }.getOrNull() ?: AudioManager.MODE_NORMAL
        return mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
    }

    internal fun pauseForCallIfNeeded(silence: Boolean) {
        isSilencedForCall = silence
        synchronized(this) {
            val mp = mediaPlayer
            if (mp != null) {
                runCatching {
                    if (silence) {
                        mp.setVolume(0f, 0f)
                    } else {
                        mp.setVolume(currentVolume, currentVolume)
                    }
                }
            }
        }
        if (silence) {
            runCatching { vibrator?.cancel() }
            isVibratingForTest = false
        } else if (!isStopped) {
            startVibration()
        }
    }

    private fun launchAlarmActivitySafely(
        prayerName: String,
        prayerTime: String,
        usedSnoozes: Int,
        startedAtMs: Long,
        sunriseMillis: Long?
    ) {
        try {
            val activityIntent = Intent(this, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("prayer_name", prayerName)
                putExtra("prayer_time", prayerTime)
                putExtra(AlarmSnoozeReceiver.EXTRA_USED_SNOOZE_COUNT, usedSnoozes)
                putExtra(EXTRA_ALARM_STARTED_AT_MS, startedAtMs)
                if (sunriseMillis != null) {
                    putExtra(EXTRA_SUNRISE_MILLIS, sunriseMillis)
                }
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
            Log.e(TAG, "No alarm audio URI available; continuing with vibration only")
            keepAlarmWithoutSound()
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
                        val wakeCfg = WakeTaskPreferences.readConfig(applicationContext)
                        if (wakeCfg.gradualVolumeEnabled) {
                            currentVolume = WakeTaskLogic.computeRampVolume(0L)
                            runCatching { mp.setVolume(if (isSilencedForCall) 0f else currentVolume, if (isSilencedForCall) 0f else currentVolume) }
                            volumeRampJob?.cancel()
                            val rampStart = System.currentTimeMillis()
                            volumeRampJob = serviceScope.launch {
                                while (!isStopped) {
                                    val elapsed = System.currentTimeMillis() - rampStart
                                    val vol = WakeTaskLogic.computeRampVolume(elapsed)
                                    currentVolume = vol
                                    synchronized(this@AlarmService) {
                                        if (mediaPlayer === mp) {
                                            val applied = if (isSilencedForCall) 0f else vol
                                            runCatching { mp.setVolume(applied, applied) }
                                        }
                                    }
                                    if (elapsed >= WakeTaskLogic.GRADUAL_VOLUME_RAMP_MS) break
                                    delay(500L)
                                }
                            }
                        } else {
                            currentVolume = 1f
                            val applied = if (isSilencedForCall) 0f else 1f
                            runCatching { mp.setVolume(applied, applied) }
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
        Log.e(TAG, "Alarm fallback playback failed or unavailable; continuing with vibration only")
        keepAlarmWithoutSound()
    }

    /** Ses açılamazsa alarm susup kaybolmaz: ekran ve titreşimle, kullanıcı kapatana ya da 10 dk sınırına kadar sürer. */
    private fun keepAlarmWithoutSound() {
        if (isStopped) return
        synchronized(this) {
            releaseMediaPlayerLocked()
        }
        if (!isSilencedForCall && !isVibratingForTest) {
            startVibration()
        }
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
            vibrator?.cancel()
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
            isVibratingForTest = true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start vibration safely", e)
        }
    }

    internal fun stopAlarm() {
        val wasActive = !isStopped || _isAlarmActive.value
        isStopped = true
        playbackJob?.cancel()
        playbackJob = null
        autoStopJob?.cancel()
        autoStopJob = null
        volumeRampJob?.cancel()
        volumeRampJob = null
        callMonitorJob?.cancel()
        callMonitorJob = null
        _isAlarmActive.value = false

        synchronized(this) {
            releaseMediaPlayerLocked()
        }
        abandonAudioFocus()

        try {
            vibrator?.cancel()
            vibrator = null
            isVibratingForTest = false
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

    private fun buildForegroundNotification(
        prayerName: String,
        prayerTime: String,
        usedSnoozes: Int,
        startedAtMs: Long,
        sunriseMillis: Long?
    ): Notification {
        val wakeCfg = WakeTaskPreferences.readConfig(this)
        val hasTask = wakeCfg.taskType != WakeTaskType.NONE

        val fullScreenIntent = Intent(this, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("prayer_name", prayerName)
            putExtra("prayer_time", prayerTime)
            putExtra(AlarmSnoozeReceiver.EXTRA_USED_SNOOZE_COUNT, usedSnoozes)
            putExtra(EXTRA_ALARM_STARTED_AT_MS, startedAtMs)
            if (sunriseMillis != null) {
                putExtra(EXTRA_SUNRISE_MILLIS, sunriseMillis)
            }
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Görev açıksa bildirimdeki kapatma düğmesi doğrudan görev ekranını açar
        val dismissPendingIntent = if (hasTask) {
            PendingIntent.getActivity(
                this,
                NOTIFICATION_ID + 1,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            val dismissIntent = Intent(this, AlarmService::class.java).apply {
                action = ACTION_STOP_ALARM
            }
            PendingIntent.getService(
                this,
                NOTIFICATION_ID + 1,
                dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val contentText = if (hasTask) {
            "Durdurmak için uyandırma görevini tamamlayın."
        } else if (prayerTime.isNotBlank()) {
            "$prayerName ($prayerTime) · Durdurmak için dokunun."
        } else {
            "Sabah namazını kılmayı unutmayın."
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(this, com.example.R.color.brand_primary))
            .setContentTitle(prayerName)
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                if (hasTask) "Görevi Aç" else "Durdur",
                dismissPendingIntent
            )

        if (WakeTaskLogic.canSnoozeBeforeSunrise(
                usedSnoozes = usedSnoozes,
                maxSnoozes = wakeCfg.maxSnoozes,
                snoozeMinutes = wakeCfg.snoozeMinutes,
                nowMillis = System.currentTimeMillis(),
                sunriseMillis = sunriseMillis
            )
        ) {
            val snoozeIntent = Intent(this, AlarmService::class.java).apply {
                action = ACTION_SNOOZE_ALARM
                putExtra("prayer_name", prayerName)
                putExtra("prayer_time", prayerTime)
                putExtra(AlarmSnoozeReceiver.EXTRA_USED_SNOOZE_COUNT, usedSnoozes)
                if (sunriseMillis != null) {
                    putExtra(EXTRA_SUNRISE_MILLIS, sunriseMillis)
                }
            }
            val snoozePi = PendingIntent.getService(
                this,
                NOTIFICATION_ID + 2,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_lock_idle_alarm, "Ertele (${wakeCfg.snoozeMinutes} dk)", snoozePi)
        }

        return builder.build()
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
