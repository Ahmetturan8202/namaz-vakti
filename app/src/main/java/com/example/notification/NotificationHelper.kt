package com.example.notification

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.alarm.AlarmScheduler
import com.example.data.local.AppDatabase
import com.example.receiver.AlarmReceiver
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NotificationHelper {

    private const val TAG = "NotificationHelper"

    const val CHANNEL_ID_PRAYER_REMINDER = "channel_prayer_reminder"
    const val CHANNEL_ID_FOREGROUND = "prayer_times_foreground_channel"
    const val CHANNEL_ID_AGGRESSIVE = "channel_aggressive_alarm"
    const val TEST_NOTIFICATION_ID = 99999
    const val TEST_ALARM_REQUEST_CODE = 88888

    /**
     * Uygulama içine gömülü res/raw/ozel_bildirim_sesi.mp3 ses URI'sini döner.
     * Bulunamazsa try-catch ile güvenli şekilde sistem bildirim/alarm sesine döner.
     */
    fun getCustomRawSoundUri(context: Context): Uri {
        return try {
            Uri.parse("android.resource://" + context.packageName + "/" + com.example.R.raw.ozel_bildirim_sesi)
        } catch (e: Throwable) {
            Log.w(TAG, "res/raw/ozel_bildirim_sesi not found, using default system sound", e)
            getDefaultSoundUri()
        }
    }

    /**
     * Güvenli varsayılan bildirim ses URI'si döner
     */
    fun getDefaultSoundUri(): Uri {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    }

    /**
     * String URI'yi parse eder, geçersiz veya boşsa sistem varsayılan bildirim sesini döner.
     */
    fun parseSoundUri(@Suppress("UNUSED_PARAMETER") context: Context, uriString: String?): Uri {
        if (uriString.isNullOrBlank()) {
            return getDefaultSoundUri()
        }
        return try {
            Uri.parse(uriString)
        } catch (e: Exception) {
            Log.e(TAG, "URI parse failed for: $uriString, using default system sound", e)
            getDefaultSoundUri()
        }
    }

    /**
     * Tek parametreli uyumluluk metodu
     */
    fun parseSoundUri(uriString: String?): Uri {
        if (uriString.isNullOrBlank()) {
            return getDefaultSoundUri()
        }
        return try {
            Uri.parse(uriString)
        } catch (e: Exception) {
            getDefaultSoundUri()
        }
    }

    /**
     * Room Database'den kullanıcının seçtiği ses URI'sini çeker, yoksa sistem varsayılan bildirim sesini döner.
     */
    suspend fun getSelectedSoundUriFromDb(context: Context): Uri {
        return try {
            val db = AppDatabase.getInstance(context)
            val settings = db.alarmSettingsDao().getSettings()
            val raw = settings?.selectedSoundUri
            if (com.example.data.local.AdhanAudioCatalog.isLegacyRawSoundUri(raw)) {
                getDefaultSoundUri()
            } else {
                parseSoundUri(context, raw)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load selectedSoundUri from DB, using default system sound", e)
            getDefaultSoundUri()
        }
    }

    /**
     * Standart vakit bildirimleri için NotificationChannel oluşturur veya
     * ses değiştiğinde mevcut kanalı silip yeni ses URI'si ile baştan oluşturur.
     */
    fun recreateStandardNotificationChannel(context: Context, soundUri: Uri? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        try {
            // Android'de kanal bir kez oluştuktan sonra sesi değiştirilemez.
            // Bu nedenle mevcut kanalı silip baştan oluşturuyoruz:
            manager.deleteNotificationChannel(CHANNEL_ID_PRAYER_REMINDER)
            Log.d(TAG, "Old standard prayer notification channel deleted.")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete old notification channel", e)
        }

        val finalSoundUri = soundUri ?: getDefaultSoundUri()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .build()

        val channel = NotificationChannel(
            CHANNEL_ID_PRAYER_REMINDER,
            "Vakit Bildirimleri",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Namaz vakti girdiğinde veya yaklaştığında çalan özel sesli bildirimler"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 250, 500)
            setSound(finalSoundUri, audioAttributes)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannel(channel)
        Log.d(TAG, "Standard notification channel created with sound URI: $finalSoundUri")
    }

    private fun getPrayerChannelKey(prayerName: String): String = when (prayerName.trim()) {
        "İmsak", "Fajr", "Sabah" -> "fajr"
        "Güneş", "Sunrise" -> "sunrise"
        "Öğle", "Dhuhr" -> "dhuhr"
        "İkindi", "Asr" -> "asr"
        "Akşam", "Maghrib" -> "maghrib"
        "Yatsı", "Isha" -> "isha"
        else -> "general"
    }

    /**
     * Vakit, bildirim modu ve ses URI'sinin hash değerini içeren kararlı kanal ID'si döner.
     * Android'de oluşturulan kanalın sesi değiştirilemediği için ses değiştiğinde yeni kanal ID'si oluşur.
     */
    fun getChannelIdForPrayer(
        prayerName: String,
        mode: String,
        soundUriString: String? = null
    ): String {
        val prayerKey = getPrayerChannelKey(prayerName)
        val normalizedMode = mode.trim().uppercase(Locale.US)
        return if (normalizedMode == "SOUND") {
            val hash = soundUriString.orEmpty().trim().hashCode().toUInt().toString(16).padStart(8, '0')
            "channel_prayer_${prayerKey}_sound_$hash"
        } else {
            "channel_prayer_${prayerKey}_${normalizedMode.lowercase(Locale.US)}"
        }
    }

    /**
     * Belirli bir vakit, mod ve ses URI'si için NotificationChannel oluşturur.
     * Aynı vakte ait eski (farklı sesli/modlu) kanalları siler.
     */
    fun ensurePrayerChannelCreated(
        context: Context,
        prayerName: String,
        mode: String,
        soundUri: Uri?
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return CHANNEL_ID_PRAYER_REMINDER

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return CHANNEL_ID_PRAYER_REMINDER

        val prayerKey = getPrayerChannelKey(prayerName)
        val finalSound = if (mode.equals("SOUND", ignoreCase = true)) {
            soundUri ?: getDefaultSoundUri()
        } else {
            null
        }
        val channelId = getChannelIdForPrayer(prayerName, mode, finalSound?.toString())
        val prefix = "channel_prayer_${prayerKey}_"

        // Aynı vakit için önceden oluşturulmuş eski kanalları sil (ses değişikliğinin geçerli olması için)
        try {
            manager.notificationChannels
                .filter { it.id.startsWith(prefix) && it.id != channelId }
                .forEach { stale ->
                    manager.deleteNotificationChannel(stale.id)
                }
        } catch (e: Exception) {
            Log.w(TAG, "Failed cleaning stale channels for $prayerName", e)
        }

        val modeLabel = when (mode.uppercase(Locale.US)) {
            "SOUND" -> "Sesli"
            "VIBRATE" -> "Titreşim"
            else -> "Sessiz"
        }
        val channelName = "$prayerName Vakti ($modeLabel)"

        val importance = when (mode.uppercase(Locale.US)) {
            "SILENT" -> NotificationManager.IMPORTANCE_LOW
            "VIBRATE" -> NotificationManager.IMPORTANCE_DEFAULT
            else -> NotificationManager.IMPORTANCE_HIGH
        }

        val channel = NotificationChannel(channelId, channelName, importance).apply {
            description = "$prayerName namaz vakti bildirimi ($modeLabel mod)"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC

            when (mode.uppercase(Locale.US)) {
                "SILENT" -> {
                    enableVibration(false)
                    setSound(null, null)
                }
                "VIBRATE" -> {
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 250, 500)
                    setSound(null, null)
                }
                else -> { // SOUND -> Bildirim kanalı USAGE_NOTIFICATION kullanır
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 250, 500)
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                    setSound(finalSound, audioAttributes)
                }
            }
        }

        manager.createNotificationChannel(channel)
        return channelId
    }

    /**
     * Foreground Service (Sabit bildirim) için kanalı günceller veya yeniden oluşturur.
     */
    fun recreateForegroundNotificationChannel(context: Context, soundUri: Uri? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        try {
            manager.deleteNotificationChannel(CHANNEL_ID_FOREGROUND)
            Log.d(TAG, "Old foreground service channel deleted.")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete old foreground channel", e)
        }

        val channel = NotificationChannel(
            CHANNEL_ID_FOREGROUND,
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
        Log.d(TAG, "Foreground notification channel created successfully.")
    }

    /**
     * Kullanıcı yeni bir ses seçtiğinde veya güncellediğinde tüm kanalları yeni ses ile baştan oluşturan ana fonksiyon.
     */
    fun updateNotificationChannelsForNewSound(context: Context, newSoundUriString: String?) {
        val soundUri = parseSoundUri(context, newSoundUriString)
        recreateStandardNotificationChannel(context, soundUri)
        recreateForegroundNotificationChannel(context)
    }

    /**
     * Uygulama açılışında veya servisler başlarken kanalların varlığını garantiye alır.
     */
    suspend fun ensureChannelsInitialized(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existingChannel = manager.getNotificationChannel(CHANNEL_ID_PRAYER_REMINDER)

        // Eğer kanal henüz yoksa Room'dan mevcut sesi çekip oluştur
        if (existingChannel == null) {
            val soundUri = getSelectedSoundUriFromDb(context)
            recreateStandardNotificationChannel(context, soundUri)
        }

        val existingFgChannel = manager.getNotificationChannel(CHANNEL_ID_FOREGROUND)
        if (existingFgChannel == null) {
            recreateForegroundNotificationChannel(context)
        }
    }

    /**
     * Kullanıcının Room DB'ye kaydettiği özel ses URI'sini çeker,
     * belirtilen gecikme (varsayılan 3 saniye) kadar bekler ve ardından
     * kullanıcı ana ekrana geçip bildirimin yukarıdan düşüşünü (Heads-up notification)
     * izleyebilsin diye standart vakit bildirimini tetikler.
     */
    suspend fun triggerTestNotificationWithDelay(
        context: Context,
        delayMillis: Long = 3000L
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        // 1. Room Database'den kullanıcının seçtiği özel ses dosyasının URI adresini çek
        val soundUri = getSelectedSoundUriFromDb(context)

        // 2. Bildirim kanalını bu özel sesle güncelle / sıfırdan oluştur
        recreateStandardNotificationChannel(context, soundUri)

        // 3. Kullanıcının ana ekrana dönüp bildirimin gelişini izleyebilmesi için 3 saniyelik gecikme
        if (delayMillis > 0) {
            delay(delayMillis)
        }

        // 4. Standart vakit bildirimini (Push Notification) ve Tam Ekran Pop-up (Full-Screen Intent) hazırla
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val popupIntent = Intent(context, com.example.alarm.PrayerPopupActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_PRAYER_NAME, "İkindi")
            putExtra(AlarmScheduler.EXTRA_PRAYER_TIME, "16:45")
            putExtra(AlarmScheduler.EXTRA_OFFSET_MINUTES, 15)
            putExtra("extra_sound_handled_by_channel", true)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID + 10,
            popupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_DISMISS_NOTIFICATION
            putExtra("notification_id", TEST_NOTIFICATION_ID)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            TEST_NOTIFICATION_ID + 20,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_PRAYER_REMINDER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("İkindi Vakti Yaklaşıyor")
            .setContentText("İkindi namazına 15 dakika kaldı (16:45).")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("İkindi namazına 15 dakika kaldı (16:45). Seçtiğiniz özel ses, titreşim ve tam ekran pop-up başarıyla test edildi."))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            .setSound(soundUri)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Tamam", dismissPendingIntent)
            .build()

        manager.notify(TEST_NOTIFICATION_ID, notification)

        Log.d(TAG, "Test notification dispatched with sound URI: $soundUri")
    }

    /**
     * Sabah namazı agresif alarmını canlı test etmek için 5 saniye sonrasına
     * AlarmManager.setAlarmClock (veya setExact) kurar.
     * Kullanıcı ekranı kilitlediğinde Full-Screen Intent (showWhenLocked, turnScreenOn)
     * ekranı uyandırır ve döngüsel ses çalar.
     */
    fun scheduleTestAggressiveAlarm(context: Context, delaySeconds: Int = 5) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerTime = System.currentTimeMillis() + (delaySeconds * 1000L)
        val formattedTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(triggerTime))

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(AlarmScheduler.EXTRA_PRAYER_NAME, "Sabah Namazı Vakti Çıkıyor (Test)")
            putExtra(AlarmScheduler.EXTRA_PRAYER_TIME, formattedTime)
            putExtra(AlarmScheduler.EXTRA_IS_AGGRESSIVE, true)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            TEST_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context, MainActivity::class.java)
        val showPendingIntent = PendingIntent.getActivity(
            context,
            TEST_ALARM_REQUEST_CODE,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerTime, showPendingIntent)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
            Log.d(TAG, "Aggressive test alarm scheduled for $delaySeconds seconds later at $formattedTime")
        } catch (e: SecurityException) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                }
            } catch (ex: Exception) {
                Log.e(TAG, "Failed to schedule exact test alarm", ex)
            }
        }
    }
}
