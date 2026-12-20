package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.entity.PrayerDayEntity
import com.example.notification.NotificationHelper
import android.media.AudioAttributes
import android.net.Uri
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class PrayerForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = NotificationHelper.CHANNEL_ID_FOREGROUND
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.example.ACTION_START_FOREGROUND"
        const val ACTION_STOP = "com.example.ACTION_STOP_FOREGROUND"
        const val ACTION_UPDATE_SOUND = "com.example.ACTION_UPDATE_NOTIFICATION_SOUND"
    }

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private var isRunning = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            if (!isRunning) {
                promoteToForegroundSafely(buildSafeFallbackNotification())
            }
            try {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            } catch (_: Exception) {
            }
            isRunning = false
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_UPDATE_SOUND) {
            val soundUriStr = intent.getStringExtra("sound_uri")
            val soundUri = soundUriStr?.let { NotificationHelper.parseSoundUri(it) }
            updateNotificationChannelSound(soundUri)
            if (!isRunning) {
                promoteToForegroundSafely(buildSafeFallbackNotification())
                try {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                } catch (_: Exception) {
                }
                stopSelf()
                return START_NOT_STICKY
            }
            return START_STICKY
        }

        if (!isRunning) {
            val promoted = promoteToForegroundSafely(buildInitialNotification())
                || promoteToForegroundSafely(buildSafeFallbackNotification())
            if (promoted) {
                isRunning = true
                startPeriodicUpdate()
            } else {
                Log.w("PrayerForegroundService", "Unable to promote service to foreground; stopping safely")
                isRunning = false
                stopSelf()
                return START_NOT_STICKY
            }
        }

        return START_STICKY
    }

    private fun promoteToForegroundSafely(notification: Notification): Boolean {
        return try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        } catch (e: Exception) {
            Log.w("PrayerForegroundService", "Unable to start foreground service safely", e)
            false
        }
    }

    private fun buildSafeFallbackNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_prayer)
            .setColor(0xFFE8B24A.toInt())
            .setContentTitle("Namaz Vakitleri")
            .setContentText("Vakitler hazırlanıyor...")
            .setShowWhen(false)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun startPeriodicUpdate() {
        serviceScope.launch {
            val db = AppDatabase.getInstance(applicationContext)
            var cachedDate = ""
            var cachedPrayerDay: PrayerDayEntity? = null

            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return@launch

            while (isActive) {
                try {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    if (todayStr != cachedDate || cachedPrayerDay == null) {
                        cachedDate = todayStr
                        cachedPrayerDay = db.prayerDao().getDay(todayStr)
                    }

                    if (cachedPrayerDay != null) {
                        val notification = buildNotification(cachedPrayerDay)
                        manager.notify(NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    // Ignore transient errors
                }
                delay(1000L) // Real-time 1-second countdown update
            }
        }
    }

    private fun buildInitialNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_prayer)
            .setColor(0xFFE8B24A.toInt())
            .setContentTitle("Namaz Vakitleri")
            .setContentText("Vakitler yükleniyor...")
            .setShowWhen(false)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)

        try {
            val collapsedViews = RemoteViews(packageName, R.layout.notification_prayer_collapsed).apply {
                setTextViewText(R.id.notif_collapsed_next_name, "VAKİTLER")
                setTextViewText(R.id.notif_collapsed_countdown, "Yükleniyor...")
            }
            builder.setCustomContentView(collapsedViews)
        } catch (e: Exception) {
            Log.w("PrayerForegroundService", "RemoteViews fallback for initial notification", e)
        }

        return builder.build()
    }

    private fun buildNotification(prayerDay: PrayerDayEntity): Notification {
        val nextPrayerInfo = calculateNextPrayerWithSeconds(prayerDay)
        val nextName = nextPrayerInfo.name
        val countdownHms = nextPrayerInfo.hmsCountdown // e.g. "02:25:13"
        val headerText = "Sıradaki: ${nextName.uppercase()} • $countdownHms"

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val locationText = if (prayerDay.district.isNotBlank()) {
            "• ${prayerDay.city}, ${prayerDay.district}"
        } else if (prayerDay.city.isNotBlank()) {
            "• ${prayerDay.city}"
        } else {
            ""
        }

        val plainSummary = "$headerText | İmsak ${prayerDay.fajr} • Güneş ${prayerDay.sunrise} • Öğle ${prayerDay.dhuhr} • İkindi ${prayerDay.asr} • Akşam ${prayerDay.maghrib} • Yatsı ${prayerDay.isha}"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_prayer)
            .setColor(0xFFE8B24A.toInt())
            .setContentTitle(headerText)
            .setContentText(plainSummary)
            .setShowWhen(false)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)

        try {
            // 1. Collapsed View (Dar Görünüm - Yalnızca Odak Noktası: Sıradaki Vakit ve Geri Sayım)
            val collapsedView = RemoteViews(packageName, R.layout.notification_prayer_collapsed).apply {
                setTextViewText(R.id.notif_collapsed_next_name, nextName.uppercase())
                setTextViewText(R.id.notif_collapsed_countdown, countdownHms)
            }

            // 2. Expanded View (Genişletilmiş İki Katmanlı Görünüm: Üstte Odak + Altta 6 Vakit Eşit Dağılım)
            val expandedView = RemoteViews(packageName, R.layout.notification_prayer_expanded).apply {
                setTextViewText(R.id.notif_expanded_next_name, nextName.uppercase())
                setTextViewText(R.id.notif_expanded_location, locationText)
                setTextViewText(R.id.notif_expanded_countdown, countdownHms)

                // Vakit Saatleri
                setTextViewText(R.id.notif_time_fajr, prayerDay.fajr)
                setTextViewText(R.id.notif_time_sunrise, prayerDay.sunrise)
                setTextViewText(R.id.notif_time_dhuhr, prayerDay.dhuhr)
                setTextViewText(R.id.notif_time_asr, prayerDay.asr)
                setTextViewText(R.id.notif_time_maghrib, prayerDay.maghrib)
                setTextViewText(R.id.notif_time_isha, prayerDay.isha)

                // Aktif vakit turuncu vurgusu & diğer 5 vakit hafif saydam (soluk gri/beyaz)
                highlightExpandedPrayer(this, nextName)
            }

            builder.setCustomContentView(collapsedView)
                .setCustomBigContentView(expandedView)
        } catch (e: Exception) {
            Log.w("PrayerForegroundService", "RemoteViews fallback for prayer notification", e)
        }

        return builder.build()
    }

    private fun highlightExpandedPrayer(views: RemoteViews, nextName: String) {
        val activeBg = R.drawable.widget_glass_slot_active
        val normalBg = R.drawable.widget_glass_slot_normal
        val activeColor = 0xFFE8B24A.toInt()           // Tema Altın/Amber
        val inactiveLabelColor = 0xB3AEB8C8.toInt()     // Soluk nötr etiket
        val inactiveValColor = 0xCCF1F5F9.toInt()       // Soluk yüksek kontrast saat

        // 1. İmsak
        val isFajr = nextName == "İmsak"
        views.setInt(R.id.notif_slot_fajr, "setBackgroundResource", if (isFajr) activeBg else normalBg)
        views.setTextColor(R.id.notif_label_fajr, if (isFajr) activeColor else inactiveLabelColor)
        views.setTextColor(R.id.notif_time_fajr, if (isFajr) activeColor else inactiveValColor)

        // 2. Güneş
        val isSunrise = nextName == "Güneş"
        views.setInt(R.id.notif_slot_sunrise, "setBackgroundResource", if (isSunrise) activeBg else normalBg)
        views.setTextColor(R.id.notif_label_sunrise, if (isSunrise) activeColor else inactiveLabelColor)
        views.setTextColor(R.id.notif_time_sunrise, if (isSunrise) activeColor else inactiveValColor)

        // 3. Öğle
        val isDhuhr = nextName == "Öğle"
        views.setInt(R.id.notif_slot_dhuhr, "setBackgroundResource", if (isDhuhr) activeBg else normalBg)
        views.setTextColor(R.id.notif_label_dhuhr, if (isDhuhr) activeColor else inactiveLabelColor)
        views.setTextColor(R.id.notif_time_dhuhr, if (isDhuhr) activeColor else inactiveValColor)

        // 4. İkindi
        val isAsr = nextName == "İkindi"
        views.setInt(R.id.notif_slot_asr, "setBackgroundResource", if (isAsr) activeBg else normalBg)
        views.setTextColor(R.id.notif_label_asr, if (isAsr) activeColor else inactiveLabelColor)
        views.setTextColor(R.id.notif_time_asr, if (isAsr) activeColor else inactiveValColor)

        // 5. Akşam
        val isMaghrib = nextName == "Akşam"
        views.setInt(R.id.notif_slot_maghrib, "setBackgroundResource", if (isMaghrib) activeBg else normalBg)
        views.setTextColor(R.id.notif_label_maghrib, if (isMaghrib) activeColor else inactiveLabelColor)
        views.setTextColor(R.id.notif_time_maghrib, if (isMaghrib) activeColor else inactiveValColor)

        // 6. Yatsı
        val isIsha = nextName == "Yatsı"
        views.setInt(R.id.notif_slot_isha, "setBackgroundResource", if (isIsha) activeBg else normalBg)
        views.setTextColor(R.id.notif_label_isha, if (isIsha) activeColor else inactiveLabelColor)
        views.setTextColor(R.id.notif_time_isha, if (isIsha) activeColor else inactiveValColor)
    }

    private data class NextPrayerResult(
        val name: String,
        val hmsCountdown: String
    )

    private fun calculateNextPrayerWithSeconds(day: PrayerDayEntity): NextPrayerResult {
        val now = Calendar.getInstance()
        val currentSecondsToday = now.get(Calendar.HOUR_OF_DAY) * 3600 +
                now.get(Calendar.MINUTE) * 60 +
                now.get(Calendar.SECOND)

        val prayers = listOf(
            "İmsak" to toSeconds(day.fajr),
            "Güneş" to toSeconds(day.sunrise),
            "Öğle" to toSeconds(day.dhuhr),
            "İkindi" to toSeconds(day.asr),
            "Akşam" to toSeconds(day.maghrib),
            "Yatsı" to toSeconds(day.isha)
        )

        for ((name, targetSec) in prayers) {
            if (targetSec > currentSecondsToday) {
                val diffSec = targetSec - currentSecondsToday
                return NextPrayerResult(name, formatHms(diffSec))
            }
        }

        // After Isha, next is tomorrow's Fajr
        val diffSec = (86400 - currentSecondsToday) + toSeconds(day.fajr)
        return NextPrayerResult("İmsak", formatHms(diffSec))
    }

    private fun formatHms(totalSeconds: Int): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, s)
    }

    private fun toSeconds(timeStr: String): Int {
        return try {
            val parts = timeStr.trim().split(":")
            parts[0].toInt() * 3600 + parts[1].toInt() * 60
        } catch (e: Exception) {
            0
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Sabit Namaz Vakti Bildirimi",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Üst çubukta sabit kalan namaz vakti ve saniyeli geri sayım bildirimi"
                    setShowBadge(false)
                    setSound(null, null)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    /**
     * Android'de kanal sesi sonradan değiştirilemediği için kanalı silip yeni ses URI'si ile baştan oluşturur.
     */
    fun updateNotificationChannelSound(soundUri: Uri?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            try {
                // Mevcut bildirim kanalını sil
                manager.deleteNotificationChannel(CHANNEL_ID)
            } catch (e: Exception) {
                // Ignore channel deletion errors
            }

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Sabit Namaz Vakti Bildirimi",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Üst çubukta sabit kalan namaz vakti ve saniyeli geri sayım bildirimi"
                setShowBadge(false)
                if (soundUri != null) {
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                    setSound(soundUri, audioAttributes)
                } else {
                    setSound(null, null)
                }
            }
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        isRunning = false
        serviceJob.cancel()
        super.onDestroy()
    }
}
