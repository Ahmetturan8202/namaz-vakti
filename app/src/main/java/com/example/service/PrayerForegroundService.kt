package com.example.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.entity.PrayerDayEntity
import com.example.notification.NotificationHelper
import com.example.widget.WidgetUpdateHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class PrayerForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = NotificationHelper.CHANNEL_ID_FOREGROUND
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.example.ACTION_START_FOREGROUND"
        const val ACTION_STOP = "com.example.ACTION_STOP_FOREGROUND"
        const val ACTION_UPDATE_SOUND = "com.example.ACTION_UPDATE_NOTIFICATION_SOUND"
        const val WIDGET_STALE_THRESHOLD_MILLIS = 15 * 60 * 1000L

        internal data class RefreshDecision(
            val refreshNotification: Boolean,
            val refreshWidgets: Boolean
        )

        internal fun evaluateSystemTickRefresh(
            nowMillis: Long,
            currentDateStr: String,
            notifTargetEpochMillis: Long,
            notifDateStr: String,
            widgetTargetEpochMillis: Long,
            widgetLastUpdatedAtMillis: Long,
            forceRefresh: Boolean = false
        ): RefreshDecision {
            val notifExpired = notifTargetEpochMillis > 0L && nowMillis >= notifTargetEpochMillis
            val dayChanged = notifDateStr.isNotEmpty() && currentDateStr != notifDateStr
            val refreshNotification = forceRefresh || notifTargetEpochMillis == 0L || notifExpired || dayChanged

            val widgetExpired = widgetTargetEpochMillis > 0L && nowMillis >= widgetTargetEpochMillis
            val widgetStale = widgetLastUpdatedAtMillis <= 0L ||
                (nowMillis - widgetLastUpdatedAtMillis) >= WIDGET_STALE_THRESHOLD_MILLIS
            val refreshWidgets = forceRefresh || widgetExpired || widgetStale

            return RefreshDecision(
                refreshNotification = refreshNotification,
                refreshWidgets = refreshWidgets
            )
        }

        internal fun formatNotificationLocation(city: String, district: String): String {
            return when {
                city.isNotBlank() && district.isNotBlank() -> "$city, $district"
                city.isNotBlank() -> city
                district.isNotBlank() -> district
                else -> ""
            }
        }

        internal fun highlightExpandedPrayer(views: RemoteViews, nextName: String) {
            val activeBg = R.drawable.bg_notif_slot_active
            val normalBg = R.drawable.bg_notif_slot_normal

            views.setInt(R.id.notif_slot_fajr, "setBackgroundResource", if (nextName == "İmsak") activeBg else normalBg)
            views.setInt(R.id.notif_slot_sunrise, "setBackgroundResource", if (nextName == "Güneş") activeBg else normalBg)
            views.setInt(R.id.notif_slot_dhuhr, "setBackgroundResource", if (nextName == "Öğle") activeBg else normalBg)
            views.setInt(R.id.notif_slot_asr, "setBackgroundResource", if (nextName == "İkindi") activeBg else normalBg)
            views.setInt(R.id.notif_slot_maghrib, "setBackgroundResource", if (nextName == "Akşam") activeBg else normalBg)
            views.setInt(R.id.notif_slot_isha, "setBackgroundResource", if (nextName == "Yatsı") activeBg else normalBg)
        }
    }

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private var updateJob: Job? = null
    private var isRunning = false
    private var isSystemReceiverRegistered = false
    private var systemEventReceiver: BroadcastReceiver? = null
    @Volatile
    private var latestPrayerDay: PrayerDayEntity? = null
    @Volatile
    private var latestTomorrowDay: PrayerDayEntity? = null
    @Volatile
    private var lastNotifTargetEpochMillis: Long = 0L
    @Volatile
    private var lastNotifDateStr: String = ""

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
            unregisterSystemEventReceiver()
            updateJob?.cancel()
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
            } else {
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                val currentDay = latestPrayerDay
                val updated = if (currentDay != null) {
                    buildNotification(currentDay, calculateNextPrayerTarget(currentDay, latestTomorrowDay))
                } else {
                    buildInitialNotification()
                }
                manager?.notify(NOTIFICATION_ID, updated)
            }
            return START_STICKY
        }

        if (!isRunning) {
            val promoted = promoteToForegroundSafely(buildInitialNotification())
                || promoteToForegroundSafely(buildSafeFallbackNotification())
            if (promoted) {
                isRunning = true
                registerSystemEventReceiver()
                startReactiveUpdates()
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

        return NotificationCompat.Builder(this, NotificationHelper.getForegroundChannelId(this))
            .setSmallIcon(R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(this, R.color.brand_primary))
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

    private fun startReactiveUpdates() {
        updateJob?.cancel()
        updateJob = serviceScope.launch {
            val db = AppDatabase.getInstance(applicationContext)
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return@launch
            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

            while (isActive) {
                try {
                    val nowCal = Calendar.getInstance()
                    val todayStr = dateFmt.format(nowCal.time)
                    val tomorrowCal = (nowCal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                    val tomorrowStr = dateFmt.format(tomorrowCal.time)

                    val midnightCal = (tomorrowCal.clone() as Calendar).apply {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 250)
                    }
                    val msUntilMidnight = (midnightCal.timeInMillis - System.currentTimeMillis())
                        .coerceAtLeast(1_000L)

                    withTimeoutOrNull(msUntilMidnight) {
                        combine(
                            db.prayerDao().getDayFlow(todayStr),
                            db.prayerDao().getDayFlow(tomorrowStr)
                        ) { todayDay, tomorrowDay -> todayDay to tomorrowDay }
                            .collectLatest { (todayDay, tomorrowDay) ->
                                val effectiveDay = todayDay ?: db.prayerDao().getLatestDay() ?: return@collectLatest
                                latestPrayerDay = effectiveDay
                                latestTomorrowDay = tomorrowDay
                                while (isActive) {
                                    val target = calculateNextPrayerTarget(effectiveDay, tomorrowDay)
                                    lastNotifTargetEpochMillis = target.targetEpochMillis
                                    lastNotifDateStr = dateFmt.format(Date())
                                    val notification = buildNotification(effectiveDay, target)
                                    manager.notify(NOTIFICATION_ID, notification)
                                    val waitMs = (target.targetEpochMillis - System.currentTimeMillis() + 250L)
                                        .coerceAtLeast(1_000L)
                                    delay(waitMs)
                                }
                            }
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.w("PrayerForegroundService", "Transient notification update failure", e)
                    delay(5_000L)
                }
            }
        }
    }

    private fun registerSystemEventReceiver() {
        if (isSystemReceiverRegistered) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val action = intent.action ?: return
                val forceRefresh = action == Intent.ACTION_TIME_CHANGED ||
                    action == Intent.ACTION_TIMEZONE_CHANGED ||
                    action == Intent.ACTION_DATE_CHANGED
                handleSystemEvent(forceRefresh)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(
                this,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            systemEventReceiver = receiver
            isSystemReceiverRegistered = true
        } catch (e: Exception) {
            Log.w("PrayerForegroundService", "Unable to register system event receiver", e)
        }
    }

    private fun unregisterSystemEventReceiver() {
        if (!isSystemReceiverRegistered) return
        val receiver = systemEventReceiver
        systemEventReceiver = null
        isSystemReceiverRegistered = false
        if (receiver != null) {
            runCatching { unregisterReceiver(receiver) }
        }
    }

    private fun handleSystemEvent(forceRefresh: Boolean) {
        val nowMillis = System.currentTimeMillis()
        val currentDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        val decision = evaluateSystemTickRefresh(
            nowMillis = nowMillis,
            currentDateStr = currentDateStr,
            notifTargetEpochMillis = lastNotifTargetEpochMillis,
            notifDateStr = lastNotifDateStr,
            widgetTargetEpochMillis = WidgetUpdateHelper.getLastTargetEpochMillis(applicationContext),
            widgetLastUpdatedAtMillis = WidgetUpdateHelper.getLastUpdatedAtMillis(applicationContext),
            forceRefresh = forceRefresh
        )

        if (!decision.refreshNotification && !decision.refreshWidgets) return

        serviceScope.launch {
            if (decision.refreshNotification) {
                runCatching {
                    val dayChanged = lastNotifDateStr.isNotEmpty() && currentDateStr != lastNotifDateStr
                    if (dayChanged || forceRefresh || latestPrayerDay == null) {
                        val db = AppDatabase.getInstance(applicationContext)
                        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                        val todayStr = dateFmt.format(Date())
                        val tomorrowCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
                        val tomorrowStr = dateFmt.format(tomorrowCal.time)
                        val todayDay = db.prayerDao().getDay(todayStr) ?: db.prayerDao().getLatestDay()
                        val tomorrowDay = db.prayerDao().getDay(tomorrowStr)
                        if (todayDay != null) {
                            latestPrayerDay = todayDay
                            latestTomorrowDay = tomorrowDay
                        }
                        if (isRunning) {
                            startReactiveUpdates()
                        }
                    } else {
                        val currentDay = latestPrayerDay ?: return@runCatching
                        val target = calculateNextPrayerTarget(currentDay, latestTomorrowDay)
                        lastNotifTargetEpochMillis = target.targetEpochMillis
                        lastNotifDateStr = currentDateStr
                        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        manager?.notify(NOTIFICATION_ID, buildNotification(currentDay, target))
                    }
                }.onFailure {
                    Log.w("PrayerForegroundService", "Failed refreshing notification on system event", it)
                }
            }
            if (decision.refreshWidgets) {
                runCatching {
                    WidgetUpdateHelper.updateAllSuspend(applicationContext)
                }.onFailure {
                    Log.w("PrayerForegroundService", "Failed refreshing widgets on system event", it)
                }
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

        val builder = NotificationCompat.Builder(this, NotificationHelper.getForegroundChannelId(this))
            .setSmallIcon(R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(this, R.color.brand_primary))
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
                setChronometer(R.id.notif_collapsed_countdown, SystemClock.elapsedRealtime(), null, false)
                setTextViewText(R.id.notif_collapsed_countdown, "--:--")
            }
            builder.setCustomContentView(collapsedViews)
        } catch (e: Exception) {
            Log.w("PrayerForegroundService", "RemoteViews fallback for initial notification", e)
        }

        return builder.build()
    }

    private fun buildNotification(prayerDay: PrayerDayEntity, nextTarget: NextPrayerTarget): Notification {
        val nextName = nextTarget.name
        val trLocale = java.util.Locale.forLanguageTag("tr")
        val nextNameUpper = nextName.uppercase(trLocale)
        val headerText = "Sıradaki: $nextNameUpper • ${nextTarget.timeText}"

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val locationText = formatNotificationLocation(prayerDay.city, prayerDay.district)

        val plainSummary = "$headerText | İmsak ${prayerDay.fajr} • Güneş ${prayerDay.sunrise} • Öğle ${prayerDay.dhuhr} • İkindi ${prayerDay.asr} • Akşam ${prayerDay.maghrib} • Yatsı ${prayerDay.isha}"

        val remainingMs = (nextTarget.targetEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val chronometerBase = SystemClock.elapsedRealtime() + remainingMs

        val builder = NotificationCompat.Builder(this, NotificationHelper.getForegroundChannelId(this))
            .setSmallIcon(R.drawable.ic_stat_crescent)
            .setColor(androidx.core.content.ContextCompat.getColor(this, R.color.brand_primary))
            .setContentTitle(headerText)
            .setContentText(plainSummary)
            .setShowWhen(true)
            .setWhen(nextTarget.targetEpochMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)

        try {
            val collapsedView = RemoteViews(packageName, R.layout.notification_prayer_collapsed).apply {
                setTextViewText(R.id.notif_collapsed_next_name, nextNameUpper)
                setChronometer(R.id.notif_collapsed_countdown, chronometerBase, null, true)
                setChronometerCountDown(R.id.notif_collapsed_countdown, true)
            }

            val expandedView = RemoteViews(packageName, R.layout.notification_prayer_expanded).apply {
                setTextViewText(R.id.notif_expanded_next_name, nextNameUpper)
                setTextViewText(R.id.notif_expanded_location, locationText)
                setViewVisibility(
                    R.id.notif_expanded_location,
                    if (locationText.isNotBlank()) View.VISIBLE else View.GONE
                )
                setChronometer(R.id.notif_expanded_countdown, chronometerBase, null, true)
                setChronometerCountDown(R.id.notif_expanded_countdown, true)

                setTextViewText(R.id.notif_time_fajr, prayerDay.fajr)
                setTextViewText(R.id.notif_time_sunrise, prayerDay.sunrise)
                setTextViewText(R.id.notif_time_dhuhr, prayerDay.dhuhr)
                setTextViewText(R.id.notif_time_asr, prayerDay.asr)
                setTextViewText(R.id.notif_time_maghrib, prayerDay.maghrib)
                setTextViewText(R.id.notif_time_isha, prayerDay.isha)

                highlightExpandedPrayer(this, nextName)
            }

            builder.setCustomContentView(collapsedView)
                .setCustomBigContentView(expandedView)
        } catch (e: Exception) {
            Log.w("PrayerForegroundService", "RemoteViews fallback for prayer notification", e)
        }

        return builder.build()
    }

    private data class NextPrayerTarget(
        val name: String,
        val timeText: String,
        val targetEpochMillis: Long
    )

    private fun calculateNextPrayerTarget(
        day: PrayerDayEntity,
        tomorrowDay: PrayerDayEntity?,
        nowMillis: Long = System.currentTimeMillis()
    ): NextPrayerTarget {
        val prayers = listOf(
            "İmsak" to day.fajr,
            "Güneş" to day.sunrise,
            "Öğle" to day.dhuhr,
            "İkindi" to day.asr,
            "Akşam" to day.maghrib,
            "Yatsı" to day.isha
        )

        for ((name, timeStr) in prayers) {
            val targetMillis = resolveTodayEpochMillis(nowMillis, timeStr, dayOffset = 0)
            if (targetMillis > nowMillis) {
                return NextPrayerTarget(name, timeStr, targetMillis)
            }
        }

        val tomorrowFajr = tomorrowDay?.fajr ?: day.fajr
        val tomorrowMillis = resolveTodayEpochMillis(nowMillis, tomorrowFajr, dayOffset = 1)
        return NextPrayerTarget("İmsak", tomorrowFajr, tomorrowMillis)
    }

    private fun resolveTodayEpochMillis(nowMillis: Long, timeStr: String, dayOffset: Int): Long {
        val (hour, minute) = parseHourMinute(timeStr)
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis
            if (dayOffset != 0) add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun parseHourMinute(timeStr: String): Pair<Int, Int> {
        return try {
            val parts = timeStr.trim().split(":")
            parts[0].toInt() to parts[1].toInt()
        } catch (_: Exception) {
            0 to 0
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val activeId = NotificationHelper.getForegroundChannelId(this)
            if (manager.getNotificationChannel(activeId) == null) {
                NotificationHelper.recreateForegroundNotificationChannel(this, null)
            }
        }
    }

    /**
     * Aktif foreground kanalını silmeden yeni sürümlü kanala geçiş yapar.
     */
    fun updateNotificationChannelSound(soundUri: Uri?) {
        NotificationHelper.recreateForegroundNotificationChannel(this, soundUri)
    }

    override fun onDestroy() {
        isRunning = false
        unregisterSystemEventReceiver()
        updateJob?.cancel()
        serviceJob.cancel()
        super.onDestroy()
    }
}
