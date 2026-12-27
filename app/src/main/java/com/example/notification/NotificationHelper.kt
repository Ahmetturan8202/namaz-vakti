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

    const val CHANNEL_ID_PRAYER_REMINDER_LEGACY = "channel_prayer_reminder"
    const val CHANNEL_ID_PRAYER_REMINDER = "channel_prayer_reminder_v2"
    const val CHANNEL_ID_FOREGROUND = "prayer_times_foreground_channel"
    const val CHANNEL_ID_AGGRESSIVE_LEGACY = "channel_aggressive_alarm"
    const val CHANNEL_ID_AGGRESSIVE = "alarm_fullscreen_v2"
    const val CHANNEL_ID_WEEKLY_SUMMARY = "weekly_summary_v1"
    const val TEST_NOTIFICATION_ID = 99999
    const val TEST_ALARM_REQUEST_CODE = 88888
    private const val FG_CHANNEL_PREFS = "foreground_channel_prefs"
    private const val KEY_ACTIVE_FG_CHANNEL_ID = "active_fg_channel_id"
    private const val KEY_FG_CHANNEL_VERSION = "fg_channel_version"
    private const val STD_CHANNEL_PREFS = "standard_channel_prefs"
    private const val KEY_ACTIVE_STD_CHANNEL_ID = "active_std_channel_id"
    private val stdChannelLock = Any()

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
     * Agresif sabah alarmı kanalını sürümlü yeni ID (`alarm_fullscreen_v2`) ile oluşturur,
     * varsa eski `channel_aggressive_alarm` kanalını siler.
     */
    fun ensureAggressiveAlarmChannelCreated(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return CHANNEL_ID_AGGRESSIVE

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return CHANNEL_ID_AGGRESSIVE

        try {
            if (manager.getNotificationChannel(CHANNEL_ID_AGGRESSIVE_LEGACY) != null) {
                manager.deleteNotificationChannel(CHANNEL_ID_AGGRESSIVE_LEGACY)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete legacy aggressive alarm channel", e)
        }

        val channel = NotificationChannel(
            CHANNEL_ID_AGGRESSIVE,
            "Sabah Namazı Alarmı",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Güneş doğuşundan önce çalan yüksek öncelikli tam ekran alarm"
            setSound(null, null) // Çift ses olmasın: ses yalnızca AlarmService MediaPlayer (USAGE_ALARM) ile çalar.
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            runCatching { setBypassDnd(true) }
        }
        manager.createNotificationChannel(channel)
        return CHANNEL_ID_AGGRESSIVE
    }

    fun getStandardChannelIdForSound(soundUriString: String?): String {
        val hash = soundUriString.orEmpty().trim().hashCode().toUInt().toString(16).padStart(8, '0')
        return "channel_prayer_reminder_sound_${hash}_v2"
    }

    fun getActiveStandardChannelId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(STD_CHANNEL_PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ACTIVE_STD_CHANNEL_ID, null).orEmpty()
            .ifBlank { CHANNEL_ID_PRAYER_REMINDER }
    }

    /**
     * Standart vakit bildirimleri için NotificationChannel oluşturur.
     * Android'de aynı ID ile silip oluşturmak eski ses/önem ayarını geri getirebildiği için
     * ses URI hash'li yeni bir kanal ID'si kullanır ve eski/önceki kanalları temizler.
     */
    fun recreateStandardNotificationChannel(context: Context, soundUri: Uri? = null): String = synchronized(stdChannelLock) {
        val finalSoundUri = soundUri ?: getDefaultSoundUri()
        val targetId = getStandardChannelIdForSound(finalSoundUri.toString())
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return targetId

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return targetId
        val prefs = context.applicationContext.getSharedPreferences(STD_CHANNEL_PREFS, Context.MODE_PRIVATE)
        val previousActiveId = prefs.getString(KEY_ACTIVE_STD_CHANNEL_ID, null)

        try {
            if (CHANNEL_ID_PRAYER_REMINDER_LEGACY != targetId) {
                manager.deleteNotificationChannel(CHANNEL_ID_PRAYER_REMINDER_LEGACY)
            }
            if (CHANNEL_ID_PRAYER_REMINDER != targetId) {
                manager.deleteNotificationChannel(CHANNEL_ID_PRAYER_REMINDER)
            }
            if (!previousActiveId.isNullOrBlank() && previousActiveId != targetId) {
                manager.deleteNotificationChannel(previousActiveId)
            }
            Log.d(TAG, "Old standard prayer notification channels deleted.")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete old notification channel", e)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .build()

        val channel = NotificationChannel(
            targetId,
            "Vakit Bildirimleri",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Namaz vakti girdiğinde veya yaklaştığında çalan özel sesli bildirimler"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 250, 500)
            setSound(finalSoundUri, audioAttributes)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            runCatching { setBypassDnd(true) }
        }

        manager.createNotificationChannel(channel)
        prefs.edit().putString(KEY_ACTIVE_STD_CHANNEL_ID, targetId).commit()
        Log.d(TAG, "Standard notification channel created: $targetId with sound URI: $finalSoundUri")
        targetId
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
            "channel_prayer_${prayerKey}_sound_${hash}_v2"
        } else {
            "channel_prayer_${prayerKey}_${normalizedMode.lowercase(Locale.US)}_v2"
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
                    runCatching { setBypassDnd(true) }
                }
                else -> { // SOUND -> Bildirim kanalı USAGE_NOTIFICATION kullanır
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 250, 500)
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                    setSound(finalSound, audioAttributes)
                    runCatching { setBypassDnd(true) }
                }
            }
        }

        manager.createNotificationChannel(channel)
        return channelId
    }

    fun getForegroundChannelId(context: Context): String {
        val prefs = context.getSharedPreferences(FG_CHANNEL_PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ACTIVE_FG_CHANNEL_ID, CHANNEL_ID_FOREGROUND) ?: CHANNEL_ID_FOREGROUND
    }

    fun getForegroundChannelVersion(context: Context): Int {
        val prefs = context.getSharedPreferences(FG_CHANNEL_PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_FG_CHANNEL_VERSION, 1)
    }

    /**
     * Foreground Service (Sabit bildirim) için kanalı oluşturur veya ses değişiminde aktif kanalı silmeden
     * yeni sürümlü kanal ID'sine geçiş yapar.
     */
    fun recreateForegroundNotificationChannel(context: Context, soundUri: Uri? = null): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return CHANNEL_ID_FOREGROUND

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return getForegroundChannelId(context)

        val prefs = context.getSharedPreferences(FG_CHANNEL_PREFS, Context.MODE_PRIVATE)
        val currentId = getForegroundChannelId(context)
        val currentVersion = getForegroundChannelVersion(context)
        val existingCurrent = manager.getNotificationChannel(currentId)

        val targetId: String
        val targetVersion: Int
        if (existingCurrent == null && soundUri == null) {
            targetId = currentId
            targetVersion = currentVersion
        } else {
            targetVersion = currentVersion + 1
            targetId = "${CHANNEL_ID_FOREGROUND}_v$targetVersion"
        }

        val channel = NotificationChannel(
            targetId,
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
        prefs.edit()
            .putString(KEY_ACTIVE_FG_CHANNEL_ID, targetId)
            .putInt(KEY_FG_CHANNEL_VERSION, targetVersion)
            .apply()
        Log.d(TAG, "Foreground notification channel ready: $targetId (v$targetVersion)")
        return targetId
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
        val activeStandardId = getActiveStandardChannelId(context)
        val existingChannel = manager.getNotificationChannel(activeStandardId)

        // Eğer kanal henüz yoksa Room'dan mevcut sesi çekip oluştur (askı sonrası yarış durumunu önle)
        if (existingChannel == null) {
            val soundUri = getSelectedSoundUriFromDb(context)
            synchronized(stdChannelLock) {
                val latestActiveId = getActiveStandardChannelId(context)
                if (manager.getNotificationChannel(latestActiveId) == null) {
                    recreateStandardNotificationChannel(context, soundUri)
                }
            }
        }

        ensureAggressiveAlarmChannelCreated(context)

        val activeFgId = getForegroundChannelId(context)
        val existingFgChannel = manager.getNotificationChannel(activeFgId)
        if (existingFgChannel == null) {
            recreateForegroundNotificationChannel(context)
        }
        ensureWeeklySummaryChannelCreated(context)
    }

    fun ensureWeeklySummaryChannelCreated(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return CHANNEL_ID_WEEKLY_SUMMARY
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return CHANNEL_ID_WEEKLY_SUMMARY
        val channel = NotificationChannel(
            CHANNEL_ID_WEEKLY_SUMMARY,
            "Haftalık Özet",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Pazar akşamları isteğe bağlı haftalık ibadet özeti bildirimi"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
        return CHANNEL_ID_WEEKLY_SUMMARY
    }

    /**
     * Kullanıcının Room DB'ye kaydettiği özel ses URI'sini veya vakte özel kanal ID'sini kullanarak
     * test bildirimini gönderir.
     */
    suspend fun triggerTestNotificationWithDelay(
        context: Context,
        delayMillis: Long = 3000L,
        prayerName: String = "İkindi",
        mode: String? = null,
        soundUri: Uri? = null,
        channelId: String? = null
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val effectiveChannelId: String
        val effectiveSoundUri: Uri?
        if (channelId == null) {
            val dbSoundUri = soundUri ?: getSelectedSoundUriFromDb(context)
            effectiveChannelId = recreateStandardNotificationChannel(context, dbSoundUri)
            effectiveSoundUri = dbSoundUri
        } else {
            effectiveChannelId = channelId
            effectiveSoundUri = if (mode.equals("SOUND", ignoreCase = true) || mode == null) {
                soundUri ?: getSelectedSoundUriFromDb(context)
            } else {
                null
            }
        }

        if (delayMillis > 0) {
            delay(delayMillis)
        }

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
            putExtra(AlarmScheduler.EXTRA_PRAYER_NAME, prayerName)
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

        val normalizedMode = mode?.trim()?.uppercase(Locale.US)
        val builder = NotificationCompat.Builder(context, effectiveChannelId)
            .setSmallIcon(com.example.R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
            .setContentTitle("$prayerName Vakti Yaklaşıyor")
            .setContentText("$prayerName namazına 15 dakika kaldı (Test).")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("$prayerName namazına 15 dakika kaldı (Test). Vakit bildirim kanalı başarıyla test edildi."))
            .setPriority(
                when (normalizedMode) {
                    "SILENT" -> NotificationCompat.PRIORITY_LOW
                    "VIBRATE" -> NotificationCompat.PRIORITY_DEFAULT
                    else -> NotificationCompat.PRIORITY_MAX
                }
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPendingIntent, normalizedMode != "SILENT")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Tamam", dismissPendingIntent)

        when (normalizedMode) {
            "SILENT" -> builder.setSilent(true)
            "VIBRATE" -> builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            else -> {
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE)
                if (effectiveSoundUri != null) {
                    builder.setSound(effectiveSoundUri)
                }
            }
        }

        manager.notify(TEST_NOTIFICATION_ID, builder.build())

        Log.d(TAG, "Test notification dispatched on channel=$effectiveChannelId sound=$effectiveSoundUri")
    }

    /**
     * Sabah namazı agresif alarmını canlı test etmek için 10 saniye sonrasına
     * AlarmManager.setAlarmClock (veya setExact) kurar.
     * Kullanıcı ekranı kilitlediğinde wake lock + direct startActivity + Full-Screen Intent
     * ekranı uyandırır ve döngüsel ses çalar.
     */
    fun scheduleTestAggressiveAlarm(context: Context, delaySeconds: Int = 10) {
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
