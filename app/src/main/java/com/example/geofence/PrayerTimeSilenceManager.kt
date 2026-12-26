package com.example.geofence

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.local.entity.PrayerDayEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class SilencePrayer(
    val key: String,
    val displayName: String,
    val shortName: String,
    val requestCodeOffset: Int
) {
    FAJR("fajr", "Sabah (İmsak)", "Sabah", 0),
    DHUHR("dhuhr", "Öğle", "Öğle", 1),
    ASR("asr", "İkindi", "İkindi", 2),
    MAGHRIB("maghrib", "Akşam", "Akşam", 3),
    ISHA("isha", "Yatsı", "Yatsı", 4);

    fun extractTime(day: PrayerDayEntity): String {
        return when (this) {
            FAJR -> day.fajr
            DHUHR -> day.dhuhr
            ASR -> day.asr
            MAGHRIB -> day.maghrib
            ISHA -> day.isha
        }
    }

    companion object {
        fun fromKey(key: String?): SilencePrayer? = entries.firstOrNull { it.key == key }
    }
}

data class PrayerSilenceSchedule(
    val prayer: SilencePrayer,
    val enabled: Boolean,
    val daysCsv: String,
    val durationMinutes: Int,
    val todayTime: String? = null
) {
    val selectedDays: Set<Int>
        get() = PrayerTimeSilenceManager.parseDaysCsv(daysCsv)

    fun summaryText(): String {
        if (!enabled) return "Kapalı"
        val daySummary = PrayerTimeSilenceManager.formatDaysSummary(daysCsv)
        return "$daySummary • $durationMinutes dk"
    }
}

data class NextSilenceOccurrence(
    val prayer: SilencePrayer,
    val triggerMillis: Long,
    val timeStr: String,
    val durationMinutes: Int,
    val isToday: Boolean
)

data class PrayerTimeSilenceConfig(
    val masterEnabled: Boolean = false,
    val vibrateOnly: Boolean = true,
    val schedules: List<PrayerSilenceSchedule> = SilencePrayer.entries.map {
        PrayerSilenceSchedule(
            prayer = it,
            enabled = true,
            daysCsv = PrayerTimeSilenceManager.ALL_DAYS_CSV,
            durationMinutes = PrayerTimeSilenceManager.DEFAULT_DURATION_MINUTES
        )
    },
    val isCurrentlySilenced: Boolean = false,
    val activePrayerName: String? = null,
    val activeEndMillis: Long = 0L,
    val nextOccurrence: NextSilenceOccurrence? = null
)

/**
 * Konumdan bağımsız, vakit bazlı otomatik sessize alma yöneticisi.
 * Her vakit için ayrı ayrı: aktiflik, günler (Pzt-Paz) ve sessizde kalma süresi (5-120 dk) saklar.
 * Room şemasına dokunmadığı için mevcut kullanıcı verileri (camiler, zikir, ayarlar) korunur.
 */
object PrayerTimeSilenceManager {

    private const val TAG = "PrayerTimeSilenceMgr"
    private const val PREFS_NAME = "prayer_time_silence_prefs"

    const val ALL_DAYS_CSV = "1,2,3,4,5,6,7"
    const val WEEKDAYS_CSV = "1,2,3,4,5"
    const val FRIDAY_ONLY_CSV = "5"
    const val DEFAULT_DURATION_MINUTES = 30
    const val MIN_DURATION_MINUTES = 5
    const val MAX_DURATION_MINUTES = 120

    private const val KEY_MASTER_ENABLED = "key_master_enabled"
    private const val KEY_VIBRATE_ONLY = "key_vibrate_only"

    private const val KEY_ACTIVE_SILENCE = "key_active_silence"
    private const val KEY_MUTED_BY_TIME_SILENCE = "key_muted_by_time_silence"
    private const val KEY_PREV_RINGER_MODE = "key_prev_ringer_mode"
    private const val KEY_ACTIVE_PRAYER_NAME = "key_active_prayer_name"
    private const val KEY_ACTIVE_END_MILLIS = "key_active_end_millis"

    const val CHANNEL_ID_TIME_SILENCE = "channel_prayer_time_silence"
    const val NOTIFICATION_ID_TIME_SILENCE = 7710

    const val REQUEST_CODE_SILENCE_START_BASE = 7100
    const val REQUEST_CODE_SILENCE_END = 7200

    private val DAY_LABELS = mapOf(
        1 to "Pzt",
        2 to "Sal",
        3 to "Çar",
        4 to "Per",
        5 to "Cum",
        6 to "Cmt",
        7 to "Paz"
    )

    fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun enabledKey(prayer: SilencePrayer) = "key_${prayer.key}_enabled"
    private fun daysKey(prayer: SilencePrayer) = "key_${prayer.key}_days"
    private fun durationKey(prayer: SilencePrayer) = "key_${prayer.key}_duration"

    fun isMasterEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_MASTER_ENABLED, false)
    }

    fun setMasterEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_MASTER_ENABLED, enabled).apply()
    }

    fun isVibrateOnly(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_VIBRATE_ONLY, true)
    }

    fun setVibrateOnly(context: Context, vibrateOnly: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_VIBRATE_ONLY, vibrateOnly).apply()
    }

    fun isPrayerEnabled(context: Context, prayer: SilencePrayer): Boolean {
        return getPrefs(context).getBoolean(enabledKey(prayer), true)
    }

    fun setPrayerEnabled(context: Context, prayer: SilencePrayer, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(enabledKey(prayer), enabled).apply()
    }

    fun getPrayerDays(context: Context, prayer: SilencePrayer): String {
        return getPrefs(context).getString(daysKey(prayer), ALL_DAYS_CSV) ?: ALL_DAYS_CSV
    }

    fun setPrayerDays(context: Context, prayer: SilencePrayer, daysCsv: String) {
        getPrefs(context).edit().putString(daysKey(prayer), normalizeDaysCsv(daysCsv)).apply()
    }

    fun getPrayerDurationMinutes(context: Context, prayer: SilencePrayer): Int {
        return getPrefs(context)
            .getInt(durationKey(prayer), DEFAULT_DURATION_MINUTES)
            .coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
    }

    fun setPrayerDurationMinutes(context: Context, prayer: SilencePrayer, minutes: Int) {
        val clamped = minutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
        getPrefs(context).edit().putInt(durationKey(prayer), clamped).apply()
    }

    fun applyDaysAndDurationToAll(context: Context, daysCsv: String, durationMinutes: Int) {
        val normalized = normalizeDaysCsv(daysCsv)
        val clamped = durationMinutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
        val editor = getPrefs(context).edit()
        SilencePrayer.entries.forEach { prayer ->
            editor.putString(daysKey(prayer), normalized)
            editor.putInt(durationKey(prayer), clamped)
        }
        editor.apply()
    }

    fun isSessionActiveRaw(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_ACTIVE_SILENCE, false)
    }

    fun getRawActiveEndMillis(context: Context): Long {
        return getPrefs(context).getLong(KEY_ACTIVE_END_MILLIS, 0L)
    }

    fun getRawActivePrayerName(context: Context): String? {
        return getPrefs(context).getString(KEY_ACTIVE_PRAYER_NAME, null)
    }

    fun getPreviousRingerMode(context: Context): Int {
        return getPrefs(context).getInt(KEY_PREV_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
    }

    fun isCurrentlySilenced(context: Context): Boolean {
        val prefs = getPrefs(context)
        val active = prefs.getBoolean(KEY_ACTIVE_SILENCE, false)
        val endMillis = prefs.getLong(KEY_ACTIVE_END_MILLIS, 0L)
        return active && (endMillis == 0L || endMillis > System.currentTimeMillis())
    }

    fun isHoldingMute(context: Context): Boolean {
        val prefs = getPrefs(context)
        return prefs.getBoolean(KEY_MUTED_BY_TIME_SILENCE, false) && isCurrentlySilenced(context)
    }

    fun getActivePrayerName(context: Context): String? {
        return if (isCurrentlySilenced(context)) {
            getPrefs(context).getString(KEY_ACTIVE_PRAYER_NAME, null)
        } else null
    }

    fun getActiveEndMillis(context: Context): Long {
        return if (isCurrentlySilenced(context)) {
            getPrefs(context).getLong(KEY_ACTIVE_END_MILLIS, 0L)
        } else 0L
    }

    fun loadConfig(
        context: Context,
        todayEntity: PrayerDayEntity?,
        daysMap: Map<String, PrayerDayEntity> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ): PrayerTimeSilenceConfig {
        val master = isMasterEnabled(context)
        val vibrateOnly = isVibrateOnly(context)
        val schedules = SilencePrayer.entries.map { prayer ->
            PrayerSilenceSchedule(
                prayer = prayer,
                enabled = isPrayerEnabled(context, prayer),
                daysCsv = getPrayerDays(context, prayer),
                durationMinutes = getPrayerDurationMinutes(context, prayer),
                todayTime = todayEntity?.let { prayer.extractTime(it) }
            )
        }
        val active = isCurrentlySilenced(context)
        val activeName = if (active) getActivePrayerName(context) else null
        val activeEnd = if (active) getActiveEndMillis(context) else 0L

        val next = if (master) {
            findNextOverallOccurrence(schedules, todayEntity, daysMap, nowMillis)
        } else null

        return PrayerTimeSilenceConfig(
            masterEnabled = master,
            vibrateOnly = vibrateOnly,
            schedules = schedules,
            isCurrentlySilenced = active,
            activePrayerName = activeName,
            activeEndMillis = activeEnd,
            nextOccurrence = next
        )
    }

    fun parseDaysCsv(csv: String): Set<Int> {
        return csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()
    }

    fun normalizeDaysCsv(csv: String): String {
        return parseDaysCsv(csv).sorted().joinToString(",")
    }

    fun toggleDayInCsv(csv: String, dayIndex: Int): String {
        if (dayIndex !in 1..7) return normalizeDaysCsv(csv)
        val set = parseDaysCsv(csv).toMutableSet()
        if (set.contains(dayIndex)) {
            set.remove(dayIndex)
        } else {
            set.add(dayIndex)
        }
        return set.sorted().joinToString(",")
    }

    fun formatDaysSummary(csv: String): String {
        val days = parseDaysCsv(csv).sorted()
        return when {
            days.isEmpty() -> "Gün seçilmedi"
            days.size == 7 -> "Her gün"
            days == listOf(1, 2, 3, 4, 5) -> "Hafta içi"
            days == listOf(6, 7) -> "Hafta sonu"
            days == listOf(5) -> "Sadece Cuma"
            else -> days.mapNotNull { DAY_LABELS[it] }.joinToString(", ")
        }
    }

    fun calendarDayToIndex(calendarDayOfWeek: Int): Int {
        return when (calendarDayOfWeek) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun isDayEnabled(calendarDayOfWeek: Int, daysCsv: String): Boolean {
        val index = calendarDayToIndex(calendarDayOfWeek)
        return parseDaysCsv(daysCsv).contains(index)
    }

    fun parseDateTime(dateStr: String, timeStr: String): Calendar? {
        return try {
            val cleaned = timeStr.trim().take(5)
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            val date = sdf.parse("$dateStr $cleaned") ?: return null
            Calendar.getInstance().apply {
                time = date
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (e: Exception) {
            null
        }
    }

    fun computeNextOccurrenceForPrayer(
        schedule: PrayerSilenceSchedule,
        nowMillis: Long,
        timeForDate: (dateStr: String) -> String?
    ): NextSilenceOccurrence? {
        if (!schedule.enabled || schedule.selectedDays.isEmpty()) return null

        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val todayStr = dateFmt.format(Date(nowMillis))
        val probe = Calendar.getInstance().apply { timeInMillis = nowMillis }

        for (dayOffset in 0..7) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = probe.timeInMillis
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
            if (!isDayEnabled(dayOfWeek, schedule.daysCsv)) continue

            val dateStr = dateFmt.format(cal.time)
            val timeStr = timeForDate(dateStr) ?: continue
            val candidate = parseDateTime(dateStr, timeStr) ?: continue

            if (candidate.timeInMillis > nowMillis + 15_000L) {
                return NextSilenceOccurrence(
                    prayer = schedule.prayer,
                    triggerMillis = candidate.timeInMillis,
                    timeStr = timeStr.trim().take(5),
                    durationMinutes = schedule.durationMinutes,
                    isToday = dateStr == todayStr
                )
            }
        }
        return null
    }

    fun findNextOverallOccurrence(
        schedules: List<PrayerSilenceSchedule>,
        todayEntity: PrayerDayEntity?,
        daysMap: Map<String, PrayerDayEntity>,
        nowMillis: Long
    ): NextSilenceOccurrence? {
        return schedules.mapNotNull { schedule ->
            computeNextOccurrenceForPrayer(schedule, nowMillis) { dateStr ->
                val day = daysMap[dateStr] ?: todayEntity
                day?.let { schedule.prayer.extractTime(it) }
            }
        }.minByOrNull { it.triggerMillis }
    }

    /**
     * Tüm vakitlerin sessize alma başlangıç alarmlarını Room DB'deki vakitlerle planlar.
     * Aktif bir sessizlik oturumunun bitiş alarmına DOKUNMAZ.
     */
    suspend fun scheduleAllAlarms(context: Context) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            if (!isMasterEnabled(context)) {
                cancelStartAlarms(context, alarmManager)
                return
            }

            val db = AppDatabase.getInstance(context)
            val allDays = db.prayerDao().getAllDays()
            val daysMap = allDays.associateBy { it.date }
            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val todayStr = dateFmt.format(Date())
            val todayEntity = daysMap[todayStr] ?: allDays.lastOrNull()
            if (todayEntity == null) {
                Log.w(TAG, "No prayer times available in DB to schedule time-based silence.")
                cancelStartAlarms(context, alarmManager)
                return
            }

            val nowMillis = System.currentTimeMillis()
            SilencePrayer.entries.forEach { prayer ->
                val schedule = PrayerSilenceSchedule(
                    prayer = prayer,
                    enabled = isPrayerEnabled(context, prayer),
                    daysCsv = getPrayerDays(context, prayer),
                    durationMinutes = getPrayerDurationMinutes(context, prayer)
                )
                val next = computeNextOccurrenceForPrayer(schedule, nowMillis) { dateStr ->
                    val entity = daysMap[dateStr] ?: todayEntity
                    prayer.extractTime(entity)
                }

                val requestCode = REQUEST_CODE_SILENCE_START_BASE + prayer.requestCodeOffset
                if (next != null) {
                    scheduleStartAlarm(context, alarmManager, requestCode, next)
                } else {
                    cancelPendingIntent(context, alarmManager, requestCode, PrayerTimeSilenceReceiver.ACTION_START_TIME_SILENCE)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error scheduling time-based silence alarms", e)
        }
    }

    private fun scheduleStartAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        occurrence: NextSilenceOccurrence
    ) {
        val intent = Intent(context, PrayerTimeSilenceReceiver::class.java).apply {
            action = PrayerTimeSilenceReceiver.ACTION_START_TIME_SILENCE
            putExtra(PrayerTimeSilenceReceiver.EXTRA_PRAYER_KEY, occurrence.prayer.key)
            putExtra(PrayerTimeSilenceReceiver.EXTRA_DURATION_MINUTES, occurrence.durationMinutes)
            putExtra(PrayerTimeSilenceReceiver.EXTRA_PRAYER_TIME_STR, occurrence.timeStr)
            putExtra(PrayerTimeSilenceReceiver.EXTRA_PLANNED_TRIGGER_MILLIS, occurrence.triggerMillis)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactSafely(context, occurrence.triggerMillis, pendingIntent)
        Log.d(
            TAG,
            "Scheduled time-based silence for ${occurrence.prayer.displayName} at ${Date(occurrence.triggerMillis)} (${occurrence.durationMinutes} min)"
        )
    }

    fun scheduleEndAlarm(context: Context, endMillis: Long, prayerName: String) {
        val intent = Intent(context, PrayerTimeSilenceReceiver::class.java).apply {
            action = PrayerTimeSilenceReceiver.ACTION_END_TIME_SILENCE
            putExtra(PrayerTimeSilenceReceiver.EXTRA_PRAYER_NAME, prayerName)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_SILENCE_END,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactSafely(context, endMillis, pendingIntent)
        Log.d(TAG, "Scheduled end of time-based silence for $prayerName at ${Date(endMillis)}")
    }

    private fun scheduleExactSafely(
        context: Context,
        triggerMillis: Long,
        pendingIntent: PendingIntent
    ) {
        com.example.alarm.ReliableAlarm.schedule(context, triggerMillis, pendingIntent)
    }

    fun cancelAllAlarms(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelStartAlarms(context, alarmManager)
        cancelPendingIntent(context, alarmManager, REQUEST_CODE_SILENCE_END, PrayerTimeSilenceReceiver.ACTION_END_TIME_SILENCE)
    }

    private fun cancelStartAlarms(context: Context, alarmManager: AlarmManager) {
        SilencePrayer.entries.forEach { prayer ->
            cancelPendingIntent(
                context,
                alarmManager,
                REQUEST_CODE_SILENCE_START_BASE + prayer.requestCodeOffset,
                PrayerTimeSilenceReceiver.ACTION_START_TIME_SILENCE
            )
        }
    }

    private fun cancelPendingIntent(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        action: String
    ) {
        val intent = Intent(context, PrayerTimeSilenceReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    /**
     * Vakit girdiğinde telefonu sessize alır ve belirlenen süre sonunda sesi otomatik açacak alarmı kurar.
     * Kullanıcının kendi sessiz/titreşim tercihini her zaman korur.
     */
    fun activateSilenceSession(
        context: Context,
        prayerName: String,
        durationMinutes: Int,
        vibrateOnly: Boolean = isVibrateOnly(context),
        forceSilenceForTest: Boolean = false
    ): Boolean {
        return try {
            if (!MosqueGeofenceManager.hasNotificationPolicyAccess(context)) {
                Log.w(TAG, "DND permission missing, cannot activate time-based silence.")
                return false
            }

            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            val prefs = getPrefs(context)
            val alreadyMutedByTime = prefs.getBoolean(KEY_MUTED_BY_TIME_SILENCE, false)
            val existingEnd = prefs.getLong(KEY_ACTIVE_END_MILLIS, 0L)
            val safeDuration = durationMinutes.coerceIn(1, MAX_DURATION_MINUTES)
            val computedEnd = System.currentTimeMillis() + (safeDuration * 60_000L)
            val finalEnd = if (alreadyMutedByTime && existingEnd > computedEnd) existingEnd else computedEnd

            if (alreadyMutedByTime) {
                // Önceki oturum zaten bu özellik tarafından açıldı: orijinal ringer modunu koru, süreyi güncelle.
                prefs.edit()
                    .putBoolean(KEY_ACTIVE_SILENCE, true)
                    .putString(KEY_ACTIVE_PRAYER_NAME, prayerName)
                    .putLong(KEY_ACTIVE_END_MILLIS, finalEnd)
                    .apply()
                scheduleEndAlarm(context, finalEnd, prayerName)
                showActiveNotification(context, prayerName, finalEnd, vibrateOnly)
                return true
            }

            val currentRingerMode = audioManager.ringerMode
            if (currentRingerMode != AudioManager.RINGER_MODE_NORMAL && !forceSilenceForTest) {
                // Kullanıcı zaten kendi isteğiyle (veya konum modu ile) sessize/titreşime almış.
                prefs.edit()
                    .putBoolean(KEY_ACTIVE_SILENCE, true)
                    .putBoolean(KEY_MUTED_BY_TIME_SILENCE, false)
                    .putInt(KEY_PREV_RINGER_MODE, currentRingerMode)
                    .putString(KEY_ACTIVE_PRAYER_NAME, prayerName)
                    .putLong(KEY_ACTIVE_END_MILLIS, finalEnd)
                    .apply()
                scheduleEndAlarm(context, finalEnd, prayerName)
                showActiveNotification(context, prayerName, finalEnd, currentRingerMode == AudioManager.RINGER_MODE_VIBRATE)
                Log.d(TAG, "Device already non-normal ($currentRingerMode), preserving user preference.")
                return true
            }

            // Normal sesli mod -> kaydet ve sessize/titreşime al
            val targetMode = if (vibrateOnly) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
            prefs.edit()
                .putBoolean(KEY_ACTIVE_SILENCE, true)
                .putBoolean(KEY_MUTED_BY_TIME_SILENCE, true)
                .putInt(KEY_PREV_RINGER_MODE, currentRingerMode)
                .putString(KEY_ACTIVE_PRAYER_NAME, prayerName)
                .putLong(KEY_ACTIVE_END_MILLIS, finalEnd)
                .apply()

            audioManager.ringerMode = targetMode
            triggerShortVibration(context)
            scheduleEndAlarm(context, finalEnd, prayerName)
            showActiveNotification(context, prayerName, finalEnd, vibrateOnly)
            Log.d(TAG, "Time-based silence activated for $prayerName until ${Date(finalEnd)} (vibrateOnly=$vibrateOnly)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error activating time-based silence", e)
            false
        }
    }

    /**
     * Sessizlik süresi dolduğunda veya kullanıcı elle bitirdiğinde sesi eski haline getirir.
     * Konum bazlı Cami Modu halen aktifse ses modunu erken açmaz.
     */
    fun endSilenceSession(context: Context, reason: String = "Süre doldu"): Boolean {
        return try {
            val prefs = getPrefs(context)
            val mutedByTime = prefs.getBoolean(KEY_MUTED_BY_TIME_SILENCE, false)
            val prevMode = prefs.getInt(KEY_PREV_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (alarmManager != null) {
                cancelPendingIntent(
                    context,
                    alarmManager,
                    REQUEST_CODE_SILENCE_END,
                    PrayerTimeSilenceReceiver.ACTION_END_TIME_SILENCE
                )
            }

            if (mutedByTime) {
                val mosquePrefs = MosqueGeofenceManager.getPrefs(context)
                val isTempLocked = MosqueGeofenceManager.isTempLocationLocked(context)
                val mutedByLocationMosque = mosquePrefs.getBoolean(
                    MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE,
                    false
                )
                if (isTempLocked) {
                    mosquePrefs.edit()
                        .putInt(MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, prevMode)
                        .putBoolean(MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, true)
                        .putBoolean(SilenceController.KEY_HAS_SAVED_PREVIOUS_MODE, true)
                        .apply()
                    Log.d(TAG, "Temp location lock is active; transferring previous ringer mode ($prevMode) to mosque prefs ($reason)")
                } else if (!mutedByLocationMosque) {
                    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    audioManager?.ringerMode = prevMode
                    Log.d(TAG, "Restored ringer mode to $prevMode ($reason)")
                } else {
                    Log.d(TAG, "Location Mosque Mode is still active, leaving ringer mode silent ($reason)")
                }
            } else {
                Log.d(TAG, "Session did not mute device (user preference preserved) ($reason)")
            }

            prefs.edit()
                .putBoolean(KEY_ACTIVE_SILENCE, false)
                .putBoolean(KEY_MUTED_BY_TIME_SILENCE, false)
                .remove(KEY_ACTIVE_PRAYER_NAME)
                .putLong(KEY_ACTIVE_END_MILLIS, 0L)
                .apply()

            dismissNotification(context)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error ending time-based silence", e)
            false
        }
    }

    fun simulateTimeSilence(context: Context, durationMinutes: Int = 1): Pair<Boolean, String> {
        if (!MosqueGeofenceManager.hasNotificationPolicyAccess(context)) {
            return Pair(false, "Rahatsız Etmeyin (DND) izni gerekli. Lütfen önce DND iznini verin.")
        }
        val ok = activateSilenceSession(
            context = context,
            prayerName = "Test Vakti",
            durationMinutes = durationMinutes,
            vibrateOnly = isVibrateOnly(context),
            forceSilenceForTest = true
        )
        return if (ok) {
            Pair(true, "Test Başarılı: Telefon $durationMinutes dk süreyle sessize alındı.")
        } else {
            Pair(false, "Sessize alma başlatılamadı, izinleri kontrol edin.")
        }
    }

    private fun triggerShortVibration(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(180)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Vibration failed", e)
        }
    }

    private fun showActiveNotification(
        context: Context,
        prayerName: String,
        endMillis: Long,
        vibrateOnly: Boolean
    ) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID_TIME_SILENCE,
                    "Vakit Gelince Sessize Alma",
                    NotificationManager.IMPORTANCE_LOW
                )
                manager.createNotificationChannel(channel)
            }

            val endTimeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(endMillis))
            val modeText = if (vibrateOnly) "Titreşim" else "Tam Sessiz"

            val unmuteIntent = Intent(context, PrayerTimeSilenceReceiver::class.java).apply {
                action = PrayerTimeSilenceReceiver.ACTION_MANUAL_END_TIME_SILENCE
            }
            val unmutePi = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_SILENCE_END + 1,
                unmuteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                REQUEST_CODE_SILENCE_END + 2,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID_TIME_SILENCE)
                .setSmallIcon(com.example.R.drawable.ic_stat_silent)
                .setColor(androidx.core.content.ContextCompat.getColor(context, com.example.R.color.brand_primary))
                .setContentTitle("Namaz Vakti Sessiz Modu ($modeText)")
                .setContentText("$prayerName vakti girdi • $endTimeText'e kadar sessizde.")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(openPi)
                .addAction(com.example.R.drawable.ic_stat_crescent, "Sesi Şimdi Aç", unmutePi)
                .build()

            manager.notify(NOTIFICATION_ID_TIME_SILENCE, notification)
        } catch (e: Exception) {
            Log.e(TAG, "Error showing time-based silence notification", e)
        }
    }

    fun dismissNotification(context: Context) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(NOTIFICATION_ID_TIME_SILENCE)
        } catch (e: Exception) {
            Log.e(TAG, "Error dismissing time-based silence notification", e)
        }
    }
}
