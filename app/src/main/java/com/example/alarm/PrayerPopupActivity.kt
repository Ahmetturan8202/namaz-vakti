package com.example.alarm

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

open class PrayerPopupActivity : ComponentActivity() {

    private var mediaPlayer: MediaPlayer? = null
    private var screenWakeLock: android.os.PowerManager.WakeLock? = null
    private val timeoutHandler = Handler(Looper.getMainLooper())
    private val timeoutRunnable = Runnable {
        Log.d("PrayerPopupActivity", "30-second timeout elapsed, auto-closing popup to save battery")
        dismissPopup()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 1. Ekranı uyandır ve kilit ekranı üzerinde göster (super.onCreate'ten önce; FLAG_KEEP_SCREEN_ON eklenmez)
        turnScreenOnAndShowWhenLocked()
        super.onCreate(savedInstanceState)

        // 1b. Ekranı garanti uyandırmak için kısa süreli (10 sn) parlak wake lock al
        screenWakeLock = AlarmFullScreenHelper.acquireScreenWakeLock(
            context = this,
            tag = "PrayerApp:PrayerPopupWakeLock",
            timeoutMs = AlarmFullScreenHelper.DEFAULT_SCREEN_WAKELOCK_TIMEOUT_MS
        )

        // 2. Uygulama içine gömülü özel bildirim sesini çal
        playCustomNotificationSound()

        // 3. 30 Saniyelik Auto-Timeout kur (Ekranın sonsuza dek açık kalmasını ve şarj bitirmesini engeller)
        timeoutHandler.postDelayed(timeoutRunnable, 30_000L)

        val prayerName = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_NAME) ?: "Namaz"
        val prayerTime = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_TIME) ?: ""
        val offsetMinutes = intent.getIntExtra(AlarmScheduler.EXTRA_OFFSET_MINUTES, 0)

        setContent {
            MyApplicationTheme {
                PrayerPopupScreen(
                    prayerName = prayerName,
                    prayerTime = prayerTime,
                    offsetMinutes = offsetMinutes,
                    onDismiss = {
                        dismissPopup()
                    }
                )
            }
        }
    }

    /**
     * Kural 4: Fiziksel tuşlar (Ses Açma/Kısma, Güç tuşu) basıldığında
     * çalan sesi ANINDA SUSTUR, ancak return super.onKeyDown döndürerek
     * sistem ses çubuğunun çalışmasını sağla ve tuş kilitlenmesini engelle.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_POWER -> {
                Log.d("PrayerPopupActivity", "Hardware volume/power key pressed ($keyCode), muting audio immediately")
                stopSound()
                cancelActiveNotification()
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun playCustomNotificationSound() {
        val mode = intent.getStringExtra("extra_mode") ?: "SOUND"
        val customUriString = intent.getStringExtra("extra_sound_uri")

        // 1. Sessiz mod: Hiçbir ses çalma ve titreşim yapma
        if (mode.equals("SILENT", ignoreCase = true)) {
            Log.d("PrayerPopupActivity", "Silent mode active for prayer, audio/vibration skipped")
            return
        }

        // 2. Titreşim modu: Yalnızca titret, ses çalma
        if (mode.equals("VIBRATE", ignoreCase = true)) {
            try {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
                    vm?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 500, 250, 500), -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(longArrayOf(0, 500, 250, 500), -1)
                }
            } catch (e: Exception) {
                Log.w("PrayerPopupActivity", "Vibration failed in VIBRATE mode", e)
            }
            return
        }

        // 3. Çift ses engeli: Android bildirim kanalı sesi zaten çalıyorsa MediaPlayer başlatma
        val soundHandledByChannel = intent.getBooleanExtra("extra_sound_handled_by_channel", false)
        if (soundHandledByChannel) {
            Log.d("PrayerPopupActivity", "Audio already handled by notification channel; skipping MediaPlayer")
            return
        }

        // 4. Doğrudan açılış fallback'i: sistem varsayılan bildirim sesi veya seçili URI (prepareAsync)
        val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val soundUri = if (!customUriString.isNullOrBlank() &&
            !com.example.data.local.AdhanAudioCatalog.isLegacyRawSoundUri(customUriString)
        ) {
            runCatching { Uri.parse(customUriString) }.getOrNull() ?: fallbackUri
        } else {
            fallbackUri
        } ?: return

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                )
                isLooping = false
                setDataSource(this@PrayerPopupActivity, soundUri)
                setOnPreparedListener { mp -> mp.start() }
                setOnCompletionListener { stopSound() }
                setOnErrorListener { _, what, extra ->
                    Log.w("PrayerPopupActivity", "Sound playback error: what=$what extra=$extra")
                    stopSound()
                    true
                }
                prepareAsync()
            }
            Log.d("PrayerPopupActivity", "Notification sound started playing with URI: $soundUri")
        } catch (e: SecurityException) {
            Log.w("PrayerPopupActivity", "No permission for custom sound URI, falling back to default", e)
            playPopupFallback(fallbackUri)
        } catch (e: Exception) {
            Log.w("PrayerPopupActivity", "Custom sound playback failed, attempting fallback ringtone", e)
            playPopupFallback(fallbackUri)
        }
    }

    private fun playPopupFallback(fallbackUri: Uri?) {
        if (fallbackUri == null) return
        try {
            stopSound()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                )
                isLooping = false
                setDataSource(this@PrayerPopupActivity, fallbackUri)
                setOnPreparedListener { mp -> mp.start() }
                setOnCompletionListener { stopSound() }
                prepareAsync()
            }
        } catch (e2: Exception) {
            Log.e("PrayerPopupActivity", "Fallback sound playback also failed", e2)
        }
    }

    private fun stopSound() {
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.stop()
            }
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (e: Exception) {
            Log.e("PrayerPopupActivity", "Error stopping mediaPlayer", e)
        }
    }

    private fun cancelActiveNotification() {
        try {
            val prayerName = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_NAME) ?: "Namaz"
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(prayerName.hashCode())
            manager?.cancel(prayerName.hashCode() + 3000)
            manager?.cancel(com.example.notification.NotificationHelper.TEST_NOTIFICATION_ID)
        } catch (e: Exception) {
            Log.e("PrayerPopupActivity", "Error cancelling notification", e)
        }
    }

    private fun dismissPopup() {
        timeoutHandler.removeCallbacks(timeoutRunnable)
        AlarmFullScreenHelper.releaseWakeLockSafely(screenWakeLock)
        screenWakeLock = null
        stopSound()
        cancelActiveNotification()
        finish()
    }

    override fun onDestroy() {
        timeoutHandler.removeCallbacks(timeoutRunnable)
        AlarmFullScreenHelper.releaseWakeLockSafely(screenWakeLock)
        screenWakeLock = null
        stopSound()
        super.onDestroy()
    }

    /**
     * Kural 3: FLAG_KEEP_SCREEN_ON KODU ÇIKARILDI!
     * Ekran 30 saniyelik timeout dolduğunda veya kullanıcı bastığında finish() ile normalce kapanır.
     */
    private fun turnScreenOnAndShowWhenLocked() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window?.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        }
        // FLAG_KEEP_SCREEN_ON is intentionally NOT added here!
    }
}

@Composable
fun PrayerPopupScreen(
    prayerName: String,
    prayerTime: String,
    offsetMinutes: Int,
    onDismiss: () -> Unit
) {
    // Subtle pulsating animation for icon glow
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scaleAnim by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val timeRemainingStr = if (offsetMinutes >= 60) {
        val h = offsetMinutes / 60
        val m = offsetMinutes % 60
        if (m > 0) "$h saat $m dakika" else "$h saat"
    } else {
        "$offsetMinutes dakika"
    }

    val primaryMessage = if (offsetMinutes > 0) {
        "$prayerName namazına $timeRemainingStr kaldı"
    } else {
        "$prayerName namazı vakti girdi!"
    }

    val subMessage = if (offsetMinutes > 0) {
        "Vaktin girmesine az bir zaman kaldı. Abdestinizi alıp namaza hazırlanabilirsiniz."
    } else {
        "Haydin namaza, haydin kurtuluşa!"
    }

    // Full screen translucent dialog backdrop
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
            .padding(AppDimens.SpaceXL),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(AppDimens.CardRadius),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            border = BorderStroke(
                1.5.dp,
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                )
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("prayer_popup_dialog_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpaceXL, vertical = AppDimens.CardRadius),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
            ) {
                // Header badge
                Surface(
                    shape = RoundedCornerShape(AppDimens.PillRadius),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = if (offsetMinutes > 0) "VAKİT HATIRLATICISI" else "NAMAZ VAKTİ",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = AppDimens.SpaceMD, vertical = 6.dp)
                    )
                }

                // Pulsing Icon
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .scale(scaleAnim)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    Color.Transparent
                                )
                            )
                        )
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Bildirim",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                }

                // Büyük Okunaklı Dinamik Metin
                Text(
                    text = primaryMessage,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("popup_primary_message")
                )

                // Vakit Saati Bilgisi
                if (prayerTime.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(AppDimens.ChipRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceXS),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccessTime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Vakit Saati: $prayerTime",
                                style = TabularNumberSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Alt Açıklama
                Text(
                    text = subMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = AppDimens.SpaceXS)
                )

                Text(
                    text = "30 saniye sonra otomatik kapanır. Ses tuşları sesi susturur.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(AppDimens.SpaceXXS))

                // Belirgin "Tamam" (Kapat) Butonu
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(AppDimens.PillRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("popup_dismiss_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(AppDimens.SpaceXS))
                        Text(
                            text = "Tamam",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}
