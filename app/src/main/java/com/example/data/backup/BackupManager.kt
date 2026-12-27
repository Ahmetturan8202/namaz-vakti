package com.example.data.backup

import android.content.Context
import android.content.SharedPreferences
import androidx.room.withTransaction
import com.example.alarm.AlarmScheduler
import com.example.alarm.DayTimelineReminderScheduler
import com.example.alarm.WakeTaskPreferences
import com.example.data.local.AppDatabase
import com.example.data.local.DayTimelinePreferences
import com.example.data.local.HatimRepository
import com.example.data.local.HomeCardPreferences
import com.example.data.local.QuranDuasPreferences
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.CustomDhikrEntity
import com.example.data.local.entity.DhikrEntity
import com.example.data.local.entity.ExtraCityTimesEntity
import com.example.data.local.entity.KazaPrayerEntity
import com.example.data.local.entity.MosqueEntity
import com.example.data.local.entity.PrayerTrackingEntity
import com.example.data.local.entity.QuranBookmarkEntity
import com.example.data.local.entity.QuranLastReadEntity
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.PrayerTimeSilenceManager
import com.example.notification.HatimReminderScheduler
import com.example.ui.theme.ThemePreferences
import com.example.widget.WidgetUpdateHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RestoreMode {
    MERGE,
    OVERWRITE
}

data class BackupSummary(
    val formatVersion: Int,
    val exportedAtMillis: Long,
    val prayerTrackingCount: Int,
    val kazaCount: Int,
    val customDhikrCount: Int,
    val quranBookmarkCount: Int,
    val mosqueCount: Int,
    val extraCityCount: Int,
    val duaFavoriteCount: Int,
    val warningMessageTr: String? = null
)

sealed interface BackupParseResult {
    data class Valid(val root: JSONObject, val summary: BackupSummary) : BackupParseResult
    data class Invalid(val messageTr: String) : BackupParseResult
}

object BackupPreferences {
    private const val PREFS_NAME = "backup_meta_prefs"
    private const val KEY_LAST_BACKUP_AT = "last_backup_at_ms"
    private const val KEY_REMINDER_DISMISSED_AT = "reminder_dismissed_at_ms"
    private const val KEY_FIRST_SEEN_AT = "first_seen_at_ms"
    const val REMINDER_INTERVAL_MS = 30L * 24L * 60L * 60L * 1000L

    fun getLastBackupAt(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_BACKUP_AT, 0L)

    fun recordBackupCompleted(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_BACKUP_AT, nowMillis)
            .remove(KEY_REMINDER_DISMISSED_AT)
            .apply()
    }

    fun dismissReminder(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_REMINDER_DISMISSED_AT, nowMillis)
            .apply()
    }

    fun shouldShowReminder(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var firstSeen = prefs.getLong(KEY_FIRST_SEEN_AT, 0L)
        if (firstSeen == 0L) {
            firstSeen = nowMillis
            prefs.edit().putLong(KEY_FIRST_SEEN_AT, firstSeen).apply()
            return false
        }
        val lastBackup = prefs.getLong(KEY_LAST_BACKUP_AT, 0L)
        val dismissedAt = prefs.getLong(KEY_REMINDER_DISMISSED_AT, 0L)
        if (dismissedAt > 0L && nowMillis - dismissedAt < REMINDER_INTERVAL_MS) return false
        val referenceTime = if (lastBackup > 0L) lastBackup else firstSeen
        return nowMillis - referenceTime >= REMINDER_INTERVAL_MS
    }

    fun formatDateTr(epochMillis: Long): String {
        if (epochMillis <= 0L) return "Henüz yedek alınmadı"
        return SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.forLanguageTag("tr-TR"))
            .format(Date(epochMillis))
    }
}

/**
 * Tek `.json` dosyasına yedekleme ve geri yükleme yöneticisi.
 * Kur'an metin önbelleği (`quran_text_pages`, `quran_text_surahs`), meal metni (`quran_meal`)
 * ve ses dosyaları yedeklemeye DAHİL EDİLMEZ.
 */
object BackupManager {

    const val APP_MARKER = "namaz-vakti"
    const val CURRENT_FORMAT_VERSION = 1
    const val UNDO_DIR_NAME = "backup_undo"
    const val MAX_UNDO_BACKUPS = 2

    private const val PREF_HOME_CARDS = "home_cards_prefs"
    private const val PREF_APPEARANCE = "appearance_prefs"
    private const val PREF_QURAN_DUAS = "quran_duas_prefs"
    private const val PREF_KAZA_GUARD = "kaza_added_guard_prefs"
    private const val PREF_QURAN = "quran_prefs"
    private const val PREF_ZIKIRMATIK = "zikirmatik_prefs"
    private const val PREF_DELETED_AUTO_MOSQUES = "deleted_auto_mosques_prefs"
    private const val PREF_MOSQUE_BACKGROUND = "mosque_background_prefs"
    private const val PREF_RELIGIOUS_DAY_REMINDERS = "religious_day_reminder_prefs"
    private const val PREF_KAZA_STATS = "kaza_stats_prefs"
    private const val PREF_ESMA_VIEWED = "esma_viewed_prefs"
    private const val PREF_BADGES = "badges_prefs"
    private const val PREF_WEEKLY_SUMMARY = "weekly_summary_prefs"
    private const val PREF_PRAYER_TIME_SILENCE = "prayer_time_silence_prefs"
    private const val KEY_SPECIAL_REMINDER_PREFS = "special_reminder_prefs"

    private val EXPECTED_DATA_SECTIONS = listOf(
        "prayer_tracking",
        "kaza_prayers",
        "dhikr_main",
        "custom_dhikrs",
        "quran_bookmarks",
        "quran_last_read",
        "mosques",
        "alarm_settings",
        "extra_city_times",
        "preferences",
        KEY_SPECIAL_REMINDER_PREFS
    )

    internal val WAKE_TASK_SETTINGS_KEYS = setOf(
        "task_type",
        "difficulty",
        "math_count",
        "shake_target",
        "snooze_minutes",
        "max_snoozes",
        "gradual_volume_enabled"
    )

    internal val MOSQUE_BG_SETTINGS_KEYS = setOf(
        "mosque_bg_enabled",
        "mosque_bg_wifi_only",
        "mosque_bg_show_on_widgets"
    )

    internal val PRAYER_TIME_SILENCE_SETTINGS_KEYS: Set<String> = buildSet {
        add("key_master_enabled")
        add("key_vibrate_only")
        com.example.geofence.SilencePrayer.entries.forEach { p ->
            add("key_${p.key}_enabled")
            add("key_${p.key}_days")
            add("key_${p.key}_duration")
        }
    }

    private val _restoreRevision = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val restoreRevision: kotlinx.coroutines.flow.StateFlow<Long> = _restoreRevision

    private val UNDO_SEQ = java.util.concurrent.atomic.AtomicLong(0L)

    fun hasUndoBackup(context: Context): Boolean = getUndoFilesSorted(context).isNotEmpty()

    fun getUndoBackupCount(context: Context): Int = getUndoFilesSorted(context).size

    private fun getUndoFilesSorted(context: Context): List<java.io.File> {
        val dir = java.io.File(context.applicationContext.filesDir, UNDO_DIR_NAME)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?.sortedWith(compareBy<java.io.File> { it.lastModified() }.thenBy { it.name })
            .orEmpty()
    }

    private suspend fun saveSafetyBackupBeforeOverwrite(context: Context, db: AppDatabase) {
        val appContext = context.applicationContext
        val dir = java.io.File(appContext.filesDir, UNDO_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val json = exportToJson(appContext, db)
        val seq = UNDO_SEQ.incrementAndGet()
        val file = java.io.File(dir, "safety_${System.currentTimeMillis()}_$seq.json")
        file.writeText(json, Charsets.UTF_8)
        val allFiles = getUndoFilesSorted(appContext)
        if (allFiles.size > MAX_UNDO_BACKUPS) {
            allFiles.take(allFiles.size - MAX_UNDO_BACKUPS).forEach { old ->
                runCatching { old.delete() }
            }
        }
    }

    suspend fun undoLastRestore(
        context: Context,
        db: AppDatabase = AppDatabase.getInstance(context.applicationContext),
        rescheduleAfterRestore: Boolean = true,
        cityTimesFetcher: suspend (Context, AppDatabase, AlarmSettingsEntity) -> Boolean = ::defaultFetchCityTimes
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        val latestFile = getUndoFilesSorted(context).lastOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Geri alınacak önceki bir yedek bulunamadı."))
        val raw = runCatching { latestFile.readText(Charsets.UTF_8) }.getOrNull()
        if (raw.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Güvenlik yedeği okunamadı."))
        }
        val result = restoreInternal(
            context = context,
            rawJson = raw,
            mode = RestoreMode.OVERWRITE,
            db = db,
            rescheduleAfterRestore = rescheduleAfterRestore,
            saveUndoBeforeOverwrite = false,
            cityTimesFetcher = cityTimesFetcher
        )
        if (result.isSuccess) {
            runCatching { latestFile.delete() }
        }
        result
    }

    private suspend fun defaultFetchCityTimes(
        context: Context,
        db: AppDatabase,
        targetSettings: AlarmSettingsEntity
    ): Boolean {
        val diyanetId = targetSettings.selectedDiyanetId
        if (diyanetId.isBlank()) return false
        val repo = com.example.data.repository.PrayerRepository(context, db)
        val res = repo.loadPrayerTimesByDiyanetId(
            diyanetId = diyanetId,
            city = targetSettings.selectedCity,
            district = targetSettings.selectedDistrict,
            markVerified = true,
            persistSettingsOnFailure = false
        )
        if (res.isFailure) return false
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val todayRow = db.prayerDao().getDay(todayStr)
        val hasTargetCity = db.prayerDao().getAllDays().any { it.diyanetId == diyanetId }
        return hasTargetCity && (todayRow == null || todayRow.diyanetId == diyanetId) && !repo.lastRemoteFetchFailed.value
    }

    suspend fun exportToJson(
        context: Context,
        db: AppDatabase = AppDatabase.getInstance(context.applicationContext),
        nowMillis: Long = System.currentTimeMillis()
    ): String = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val root = JSONObject()
        root.put("app", APP_MARKER)
        root.put("formatVersion", CURRENT_FORMAT_VERSION)
        root.put("exportedAtMillis", nowMillis)

        // Room tabloları (meal metni, kuran metin önbelleği ve ses HARİÇ)
        val trackingArr = JSONArray()
        db.prayerTrackingDao().getRecentDaysDirect(3650).forEach { row ->
            trackingArr.put(
                JSONObject()
                    .put("dateIso", row.dateIso)
                    .put("fajrDone", row.fajrDone)
                    .put("dhuhrDone", row.dhuhrDone)
                    .put("asrDone", row.asrDone)
                    .put("maghribDone", row.maghribDone)
                    .put("ishaDone", row.ishaDone)
                    .put("updatedAt", row.updatedAt)
            )
        }
        root.put("prayer_tracking", trackingArr)

        val kazaArr = JSONArray()
        db.kazaPrayerDao().getAllDirect().forEach { row ->
            kazaArr.put(
                JSONObject()
                    .put("prayerKey", row.prayerKey)
                    .put("remainingCount", row.remainingCount)
                    .put("updatedAt", row.updatedAt)
            )
        }
        root.put("kaza_prayers", kazaArr)

        db.dhikrDao().getDhikr(1)?.let { d ->
            root.put(
                "dhikr_main",
                JSONObject()
                    .put("id", d.id)
                    .put("title", d.title)
                    .put("arabicText", d.arabicText)
                    .put("count", d.count)
                    .put("target", d.target)
                    .put("totalCount", d.totalCount)
                    .put("lastUpdated", d.lastUpdated)
            )
        }

        val customDhikrsArr = JSONArray()
        val customRows = queryAllCustomDhikrs(db)
        customRows.forEach { c ->
            customDhikrsArr.put(
                JSONObject()
                    .put("title", c.title)
                    .put("target", c.target)
                    .put("arabicText", c.arabicText)
                    .put("meaning", c.meaning)
                    .put("count", c.count)
                    .put("createdAt", c.createdAt)
            )
        }
        root.put("custom_dhikrs", customDhikrsArr)

        val bookmarksArr = JSONArray()
        queryAllBookmarks(db).forEach { b ->
            bookmarksArr.put(
                JSONObject()
                    .put("pageNumber", b.pageNumber)
                    .put("surahName", b.surahName)
                    .put("juzNumber", b.juzNumber)
                    .put("note", b.note)
                    .put("createdAt", b.createdAt)
            )
        }
        root.put("quran_bookmarks", bookmarksArr)

        db.quranDao().getLastReadDirect()?.let { lr ->
            root.put(
                "quran_last_read",
                JSONObject()
                    .put("id", lr.id)
                    .put("pageNumber", lr.pageNumber)
                    .put("surahName", lr.surahName)
                    .put("juzNumber", lr.juzNumber)
                    .put("updatedAt", lr.updatedAt)
            )
        }

        val mosquesArr = JSONArray()
        db.mosqueDao().getAllMosques().forEach { m ->
            mosquesArr.put(
                JSONObject()
                    .put("name", m.name)
                    .put("latitude", m.latitude)
                    .put("longitude", m.longitude)
                    .put("address", m.address)
                    .put("radiusMeters", m.radiusMeters.toDouble())
                    .put("isEnabled", m.isEnabled)
                    .put("createdAt", m.createdAt)
            )
        }
        root.put("mosques", mosquesArr)

        db.alarmSettingsDao().getSettings()?.let { s ->
            root.put("alarm_settings", encodeAlarmSettings(s))
        }

        val extraArr = JSONArray()
        db.extraCityTimesDao().getAllDirect().forEach { e ->
            extraArr.put(
                JSONObject()
                    .put("diyanetId", e.diyanetId)
                    .put("date", e.date)
                    .put("city", e.city)
                    .put("district", e.district)
                    .put("fajr", e.fajr)
                    .put("sunrise", e.sunrise)
                    .put("dhuhr", e.dhuhr)
                    .put("asr", e.asr)
                    .put("maghrib", e.maghrib)
                    .put("isha", e.isha)
                    .put("hijriDate", e.hijriDate)
                    .put("timezoneId", e.timezoneId ?: JSONObject.NULL)
                    .put("updatedAt", e.updatedAt)
            )
        }
        root.put("extra_city_times", extraArr)

        // SharedPreferences (çalışma zamanı geçici anahtarları HARİÇ)
        val prefsObj = JSONObject()
        prefsObj.put(HatimRepository.PREFS_NAME, exportPrefs(appContext.getSharedPreferences(HatimRepository.PREFS_NAME, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_QURAN_DUAS, exportPrefs(appContext.getSharedPreferences(PREF_QURAN_DUAS, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_HOME_CARDS, exportPrefs(appContext.getSharedPreferences(PREF_HOME_CARDS, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_APPEARANCE, exportPrefs(appContext.getSharedPreferences(PREF_APPEARANCE, Context.MODE_PRIVATE)))
        prefsObj.put(
            WakeTaskPreferences.PREFS_NAME,
            exportPrefs(appContext.getSharedPreferences(WakeTaskPreferences.PREFS_NAME, Context.MODE_PRIVATE), WAKE_TASK_SETTINGS_KEYS)
        )
        prefsObj.put(DayTimelinePreferences.PREFS_NAME, exportPrefs(appContext.getSharedPreferences(DayTimelinePreferences.PREFS_NAME, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_KAZA_GUARD, exportPrefs(appContext.getSharedPreferences(PREF_KAZA_GUARD, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_QURAN, exportPrefs(appContext.getSharedPreferences(PREF_QURAN, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_ZIKIRMATIK, exportPrefs(appContext.getSharedPreferences(PREF_ZIKIRMATIK, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_DELETED_AUTO_MOSQUES, exportPrefs(appContext.getSharedPreferences(PREF_DELETED_AUTO_MOSQUES, Context.MODE_PRIVATE)))
        prefsObj.put(
            PREF_MOSQUE_BACKGROUND,
            exportPrefs(appContext.getSharedPreferences(PREF_MOSQUE_BACKGROUND, Context.MODE_PRIVATE), MOSQUE_BG_SETTINGS_KEYS)
        )
        prefsObj.put(PREF_RELIGIOUS_DAY_REMINDERS, exportPrefs(appContext.getSharedPreferences(PREF_RELIGIOUS_DAY_REMINDERS, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_KAZA_STATS, exportPrefs(appContext.getSharedPreferences(PREF_KAZA_STATS, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_ESMA_VIEWED, exportPrefs(appContext.getSharedPreferences(PREF_ESMA_VIEWED, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_BADGES, exportPrefs(appContext.getSharedPreferences(PREF_BADGES, Context.MODE_PRIVATE)))
        prefsObj.put(PREF_WEEKLY_SUMMARY, exportPrefs(appContext.getSharedPreferences(PREF_WEEKLY_SUMMARY, Context.MODE_PRIVATE)))
        prefsObj.put(
            PREF_PRAYER_TIME_SILENCE,
            exportPrefs(appContext.getSharedPreferences(PREF_PRAYER_TIME_SILENCE, Context.MODE_PRIVATE), PRAYER_TIME_SILENCE_SETTINGS_KEYS)
        )
        root.put("preferences", prefsObj)

        // DataStore (SpecialReminderPreferences)
        runCatching {
            val sr = com.example.data.local.SpecialReminderPreferences.getInstance(appContext).getSettings()
            root.put(
                KEY_SPECIAL_REMINDER_PREFS,
                JSONObject()
                    .put("ramadanModeEnabled", sr.ramadanModeEnabled)
                    .put("sahurReminderEnabled", sr.sahurReminderEnabled)
                    .put("sahurMinutesBefore", sr.sahurMinutesBefore)
                    .put("iftarReminderEnabled", sr.iftarReminderEnabled)
                    .put("fridayReminderEnabled", sr.fridayReminderEnabled)
                    .put("fridayMinutesBefore", sr.fridayMinutesBefore)
                    .put("thursdayKehfEnabled", sr.thursdayKehfEnabled)
            )
        }

        root.toString(2)
    }

    fun parseAndValidate(rawJson: String): BackupParseResult {
        if (rawJson.isBlank()) {
            return BackupParseResult.Invalid("Yedek dosyası boş.")
        }
        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return BackupParseResult.Invalid("Yedek dosyası bozuk veya geçersiz JSON biçiminde.")
        }

        val appId = root.optString("app", "")
        if (appId != APP_MARKER) {
            return BackupParseResult.Invalid("Bu dosya Namaz Vakti uygulamasına ait geçerli bir yedek değil.")
        }

        if (!root.has("formatVersion")) {
            return BackupParseResult.Invalid("Yedek dosyasında sürüm bilgisi bulunamadı.")
        }
        val versionRaw = root.opt("formatVersion")
        if (versionRaw !is Number || versionRaw is Double || versionRaw is Float) {
            return BackupParseResult.Invalid("Yedek dosyası sürümü geçersiz.")
        }
        val version = versionRaw.toInt()
        if (version <= 0) {
            return BackupParseResult.Invalid("Yedek dosyası sürümü geçersiz.")
        }
        if (version > CURRENT_FORMAT_VERSION) {
            return BackupParseResult.Invalid(
                "Bu yedek dosyası daha yeni bir uygulama sürümüyle oluşturulmuş (sürüm $version). Lütfen uygulamayı güncelleyin."
            )
        }

        if (EXPECTED_DATA_SECTIONS.none { root.has(it) }) {
            return BackupParseResult.Invalid("Yedek dosyasında geri yüklenecek veri bölümü bulunamadı.")
        }

        // Bütün bölümlerin tip ve aralık doğrulamasını geri yükleme öncesinde yap
        validateSections(root)?.let { err ->
            return BackupParseResult.Invalid(err)
        }

        val exportedAt = root.optLong("exportedAtMillis", 0L)
        val extraArr = root.optJSONArray("extra_city_times")
        val distinctExtraCities = mutableSetOf<String>()
        if (extraArr != null) {
            for (i in 0 until extraArr.length()) {
                extraArr.optJSONObject(i)?.optString("diyanetId")?.takeIf { it.isNotBlank() }?.let {
                    distinctExtraCities.add(it)
                }
            }
        }
        val duaCount = root.optJSONObject("preferences")
            ?.optJSONObject(PREF_QURAN_DUAS)
            ?.optJSONObject("favorite_dua_ids")
            ?.optJSONArray("value")
            ?.length() ?: 0

        val summary = BackupSummary(
            formatVersion = version,
            exportedAtMillis = exportedAt,
            prayerTrackingCount = root.optJSONArray("prayer_tracking")?.length() ?: 0,
            kazaCount = root.optJSONArray("kaza_prayers")?.length() ?: 0,
            customDhikrCount = root.optJSONArray("custom_dhikrs")?.length() ?: 0,
            quranBookmarkCount = root.optJSONArray("quran_bookmarks")?.length() ?: 0,
            mosqueCount = root.optJSONArray("mosques")?.length() ?: 0,
            extraCityCount = distinctExtraCities.size,
            duaFavoriteCount = duaCount
        )
        return BackupParseResult.Valid(root, summary)
    }

    private fun validateSections(root: JSONObject): String? {
        fun requireJsonArray(key: String): Pair<JSONArray?, String?> {
            if (!root.has(key)) return null to null
            val v = root.opt(key)
            if (v !is JSONArray) return null to "Yedek bölüm formatı hatalı ($key dizi olmalı)."
            return v to null
        }

        fun requireJsonObject(key: String): Pair<JSONObject?, String?> {
            if (!root.has(key)) return null to null
            val v = root.opt(key)
            if (v !is JSONObject) return null to "Yedek bölüm formatı hatalı ($key nesne olmalı)."
            return v to null
        }

        // 1) prayer_tracking
        val (trackingArr, trackingErr) = requireJsonArray("prayer_tracking")
        if (trackingErr != null) return trackingErr
        if (trackingArr != null) {
            for (i in 0 until trackingArr.length()) {
                val obj = trackingArr.opt(i) as? JSONObject
                    ?: return "Namaz takibi kaydı bozuk (#$i)."
                val dateIso = obj.opt("dateIso") as? String
                    ?: return "Namaz takibinde tarih alanı geçersiz."
                if (runCatching { java.time.LocalDate.parse(dateIso) }.isFailure) {
                    return "Namaz takibinde geçersiz tarih: $dateIso"
                }
                for (flag in listOf("fajrDone", "dhuhrDone", "asrDone", "maghribDone", "ishaDone")) {
                    if (obj.has(flag) && obj.opt(flag) !is Boolean) {
                        return "Namaz takibinde geçersiz değer ($flag)."
                    }
                }
            }
        }

        // 2) kaza_prayers
        val (kazaArr, kazaErr) = requireJsonArray("kaza_prayers")
        if (kazaErr != null) return kazaErr
        if (kazaArr != null) {
            for (i in 0 until kazaArr.length()) {
                val obj = kazaArr.opt(i) as? JSONObject
                    ?: return "Kaza kaydı bozuk (#$i)."
                val key = obj.opt("prayerKey") as? String
                if (key.isNullOrBlank()) return "Kaza kaydında vakit anahtarı eksik."
                val countNum = obj.opt("remainingCount") as? Number
                    ?: return "Kaza sayacı geçersiz."
                if (countNum.toLong() < 0L) return "Kaza sayacı negatif olamaz."
            }
        }

        // 3) dhikr_main
        val (dhikrObj, dhikrErr) = requireJsonObject("dhikr_main")
        if (dhikrErr != null) return dhikrErr
        if (dhikrObj != null) {
            if (dhikrObj.has("count")) {
                val n = dhikrObj.opt("count") as? Number ?: return "Zikir sayacı geçersiz."
                if (n.toInt() < 0) return "Zikir sayacı negatif olamaz."
            }
            if (dhikrObj.has("target")) {
                val n = dhikrObj.opt("target") as? Number ?: return "Zikir hedefi geçersiz."
                if (n.toInt() < 1) return "Zikir hedefi en az 1 olmalıdır."
            }
            if (dhikrObj.has("totalCount")) {
                val n = dhikrObj.opt("totalCount") as? Number ?: return "Toplam zikir sayısı geçersiz."
                if (n.toLong() < 0L) return "Toplam zikir sayısı negatif olamaz."
            }
        }

        // 4) custom_dhikrs
        val (customArr, customErr) = requireJsonArray("custom_dhikrs")
        if (customErr != null) return customErr
        if (customArr != null) {
            for (i in 0 until customArr.length()) {
                val obj = customArr.opt(i) as? JSONObject ?: return "Özel zikir kaydı bozuk (#$i)."
                val title = obj.opt("title") as? String
                if (title.isNullOrBlank()) return "Özel zikir başlığı boş olamaz."
                if (obj.has("target")) {
                    val t = obj.opt("target") as? Number ?: return "Özel zikir hedefi geçersiz."
                    if (t.toInt() < 1) return "Özel zikir hedefi en az 1 olmalıdır."
                }
                if (obj.has("count")) {
                    val c = obj.opt("count") as? Number ?: return "Özel zikir sayacı geçersiz."
                    if (c.toInt() < 0) return "Özel zikir sayacı negatif olamaz."
                }
            }
        }

        // 5) quran_bookmarks
        val (bookmarksArr, bookmarksErr) = requireJsonArray("quran_bookmarks")
        if (bookmarksErr != null) return bookmarksErr
        if (bookmarksArr != null) {
            for (i in 0 until bookmarksArr.length()) {
                val obj = bookmarksArr.opt(i) as? JSONObject ?: return "Yer imi kaydı bozuk (#$i)."
                val page = obj.opt("pageNumber") as? Number ?: return "Yer imi sayfa numarası geçersiz."
                if (page.toInt() !in 0..604) return "Yer imi sayfa numarası aralık dışında: ${page.toInt()}"
                if (obj.has("juzNumber")) {
                    val juz = obj.opt("juzNumber") as? Number ?: return "Yer imi cüz numarası geçersiz."
                    if (juz.toInt() !in 1..30) return "Yer imi cüz numarası aralık dışında."
                }
            }
        }

        // 6) quran_last_read
        val (lastReadObj, lastReadErr) = requireJsonObject("quran_last_read")
        if (lastReadErr != null) return lastReadErr
        if (lastReadObj != null) {
            if (lastReadObj.has("pageNumber")) {
                val p = lastReadObj.opt("pageNumber") as? Number ?: return "Son okunan sayfa numarası geçersiz."
                if (p.toInt() !in 0..604) return "Son okunan sayfa numarası aralık dışında."
            }
            if (lastReadObj.has("juzNumber")) {
                val j = lastReadObj.opt("juzNumber") as? Number ?: return "Son okunan cüz numarası geçersiz."
                if (j.toInt() !in 1..30) return "Son okunan cüz numarası aralık dışında."
            }
        }

        // 7) mosques
        val (mosquesArr, mosquesErr) = requireJsonArray("mosques")
        if (mosquesErr != null) return mosquesErr
        if (mosquesArr != null) {
            for (i in 0 until mosquesArr.length()) {
                val obj = mosquesArr.opt(i) as? JSONObject ?: return "Cami kaydı bozuk (#$i)."
                val name = obj.opt("name") as? String
                if (name.isNullOrBlank()) return "Cami adı boş olamaz."
                val lat = (obj.opt("latitude") as? Number)?.toDouble()
                    ?: return "Cami enlemi geçersiz."
                val lng = (obj.opt("longitude") as? Number)?.toDouble()
                    ?: return "Cami boylamı geçersiz."
                if (lat.isNaN() || lat < -90.0 || lat > 90.0 || lng.isNaN() || lng < -180.0 || lng > 180.0) {
                    return "Cami koordinatları geçersiz."
                }
                if (obj.has("radiusMeters")) {
                    val r = (obj.opt("radiusMeters") as? Number)?.toDouble()
                        ?: return "Cami yarıçapı geçersiz."
                    if (r.isNaN() || r < 10.0 || r > 5000.0) return "Cami yarıçapı aralık dışında."
                }
            }
        }

        // 8) alarm_settings
        val (alarmObj, alarmErr) = requireJsonObject("alarm_settings")
        if (alarmErr != null) return alarmErr
        if (alarmObj != null) {
            if (alarmObj.has("mosqueModeRadiusMeters")) {
                val r = (alarmObj.opt("mosqueModeRadiusMeters") as? Number)?.toDouble()
                    ?: return "Cami modu yarıçapı geçersiz."
                if (r.isNaN() || r < 10.0 || r > 5000.0) return "Cami modu yarıçapı aralık dışında."
            }
            if (alarmObj.has("aggressiveFajrMinutesBeforeSunrise")) {
                val m = alarmObj.opt("aggressiveFajrMinutesBeforeSunrise") as? Number
                    ?: return "Sabah alarmı süresi geçersiz."
                if (m.toInt() < 0 || m.toInt() > 360) return "Sabah alarmı süresi aralık dışında."
            }
        }

        // 9) extra_city_times
        val (extraArr, extraErr) = requireJsonArray("extra_city_times")
        if (extraErr != null) return extraErr
        if (extraArr != null) {
            for (i in 0 until extraArr.length()) {
                val obj = extraArr.opt(i) as? JSONObject ?: return "Ek şehir kaydı bozuk (#$i)."
                val id = obj.opt("diyanetId") as? String
                val date = obj.opt("date") as? String
                if (id.isNullOrBlank() || date.isNullOrBlank()) return "Ek şehir kaydında zorunlu alan eksik."
                if (runCatching { java.time.LocalDate.parse(date) }.isFailure) {
                    return "Ek şehir kaydında geçersiz tarih: $date"
                }
            }
        }

        // 10) preferences
        val (prefsObj, prefsErr) = requireJsonObject("preferences")
        if (prefsErr != null) return prefsErr
        if (prefsObj != null) {
            val prefNames = prefsObj.keys()
            while (prefNames.hasNext()) {
                val prefName = prefNames.next()
                val section = prefsObj.opt(prefName) as? JSONObject
                    ?: return "Tercih bölümü bozuk ($prefName)."
                val keys = section.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val entry = section.opt(key) as? JSONObject
                        ?: return "Tercih kaydı bozuk ($prefName/$key)."
                    val type = entry.opt("type") as? String
                        ?: return "Tercih türü eksik ($prefName/$key)."
                    if (!entry.has("value")) return "Tercih değeri eksik ($prefName/$key)."
                    val value = entry.opt("value")
                    val typeOk = when (type) {
                        "bool" -> value is Boolean
                        "int", "long", "float" -> value is Number
                        "string" -> value is String
                        "string_set" -> value is JSONArray && (0 until value.length()).all { value.opt(it) is String }
                        else -> false
                    }
                    if (!typeOk) return "Tercih değer tipi uyuşmuyor ($prefName/$key)."
                }
            }
        }

        // 11) special_reminder_prefs
        val (specialObj, specialErr) = requireJsonObject(KEY_SPECIAL_REMINDER_PREFS)
        if (specialErr != null) return specialErr
        if (specialObj != null) {
            for (bKey in listOf("ramadanModeEnabled", "sahurReminderEnabled", "iftarReminderEnabled", "fridayReminderEnabled", "thursdayKehfEnabled")) {
                if (specialObj.has(bKey) && specialObj.opt(bKey) !is Boolean) {
                    return "Özel hatırlatma tercihi geçersiz ($bKey)."
                }
            }
            if (specialObj.has("sahurMinutesBefore")) {
                val m = specialObj.opt("sahurMinutesBefore") as? Number ?: return "Sahur süresi geçersiz."
                if (m.toInt() !in 5..180) return "Sahur süresi aralık dışında."
            }
            if (specialObj.has("fridayMinutesBefore")) {
                val m = specialObj.opt("fridayMinutesBefore") as? Number ?: return "Cuma süresi geçersiz."
                if (m.toInt() !in 5..180) return "Cuma süresi aralık dışında."
            }
        }

        return null
    }

    suspend fun restoreFromJson(
        context: Context,
        rawJson: String,
        mode: RestoreMode,
        db: AppDatabase = AppDatabase.getInstance(context.applicationContext),
        rescheduleAfterRestore: Boolean = true,
        cityTimesFetcher: suspend (Context, AppDatabase, AlarmSettingsEntity) -> Boolean = ::defaultFetchCityTimes
    ): Result<BackupSummary> = restoreInternal(
        context = context,
        rawJson = rawJson,
        mode = mode,
        db = db,
        rescheduleAfterRestore = rescheduleAfterRestore,
        saveUndoBeforeOverwrite = true,
        cityTimesFetcher = cityTimesFetcher
    )

    private suspend fun restoreInternal(
        context: Context,
        rawJson: String,
        mode: RestoreMode,
        db: AppDatabase,
        rescheduleAfterRestore: Boolean,
        saveUndoBeforeOverwrite: Boolean,
        cityTimesFetcher: suspend (Context, AppDatabase, AlarmSettingsEntity) -> Boolean
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        val parsed = parseAndValidate(rawJson)
        if (parsed is BackupParseResult.Invalid) {
            return@withContext Result.failure(IllegalArgumentException(parsed.messageTr))
        }
        val valid = parsed as BackupParseResult.Valid
        val root = valid.root
        val appContext = context.applicationContext

        runCatching {
            val priorSettings = db.alarmSettingsDao().getSettings()

            if (mode == RestoreMode.OVERWRITE && saveUndoBeforeOverwrite) {
                saveSafetyBackupBeforeOverwrite(appContext, db)
            }

            db.withTransaction {
                val sqlite = db.openHelper.writableDatabase

                // Seçici OVERWRITE: yalnızca JSON içinde gerçekten bulunan tabloları temizle
                if (mode == RestoreMode.OVERWRITE) {
                    if (root.has("prayer_tracking")) sqlite.execSQL("DELETE FROM prayer_tracking")
                    if (root.has("kaza_prayers")) sqlite.execSQL("DELETE FROM kaza_prayers")
                    if (root.has("custom_dhikrs")) sqlite.execSQL("DELETE FROM custom_dhikrs")
                    if (root.has("quran_bookmarks")) sqlite.execSQL("DELETE FROM quran_bookmarks")
                    if (root.has("mosques")) sqlite.execSQL("DELETE FROM mosques")
                    if (root.has("extra_city_times")) sqlite.execSQL("DELETE FROM extra_city_times")
                }

                // 1) prayer_tracking
                root.optJSONArray("prayer_tracking")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val dateIso = obj.optString("dateIso").takeIf { it.isNotBlank() } ?: continue
                        val incoming = PrayerTrackingEntity(
                            dateIso = dateIso,
                            fajrDone = obj.optBoolean("fajrDone", false),
                            dhuhrDone = obj.optBoolean("dhuhrDone", false),
                            asrDone = obj.optBoolean("asrDone", false),
                            maghribDone = obj.optBoolean("maghribDone", false),
                            ishaDone = obj.optBoolean("ishaDone", false),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                        if (mode == RestoreMode.MERGE) {
                            val existing = db.prayerTrackingDao().getDayDirect(dateIso)
                            if (existing != null) {
                                db.prayerTrackingDao().upsertDay(
                                    existing.copy(
                                        fajrDone = existing.fajrDone || incoming.fajrDone,
                                        dhuhrDone = existing.dhuhrDone || incoming.dhuhrDone,
                                        asrDone = existing.asrDone || incoming.asrDone,
                                        maghribDone = existing.maghribDone || incoming.maghribDone,
                                        ishaDone = existing.ishaDone || incoming.ishaDone,
                                        updatedAt = maxOf(existing.updatedAt, incoming.updatedAt)
                                    )
                                )
                            } else {
                                db.prayerTrackingDao().upsertDay(incoming)
                            }
                        } else {
                            db.prayerTrackingDao().upsertDay(incoming)
                        }
                    }
                }

                // 2) kaza_prayers
                root.optJSONArray("kaza_prayers")?.let { arr ->
                    val list = mutableListOf<KazaPrayerEntity>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val key = obj.optString("prayerKey").takeIf { it.isNotBlank() } ?: continue
                        val count = obj.optInt("remainingCount", 0).coerceAtLeast(0)
                        val updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        if (mode == RestoreMode.MERGE) {
                            val existing = db.kazaPrayerDao().getByKey(key)
                            val mergedCount = if (existing != null) maxOf(existing.remainingCount, count) else count
                            val mergedTs = if (existing != null) maxOf(existing.updatedAt, updatedAt) else updatedAt
                            list.add(KazaPrayerEntity(key, mergedCount, mergedTs))
                        } else {
                            list.add(KazaPrayerEntity(key, count, updatedAt))
                        }
                    }
                    if (list.isNotEmpty()) db.kazaPrayerDao().upsertAll(list)
                }

                // 3) dhikr_main
                root.optJSONObject("dhikr_main")?.let { obj ->
                    val incoming = DhikrEntity(
                        id = obj.optInt("id", 1),
                        title = obj.optString("title", "Sübhanallah"),
                        arabicText = obj.optString("arabicText", ""),
                        count = obj.optInt("count", 0).coerceAtLeast(0),
                        target = obj.optInt("target", 99).coerceAtLeast(1),
                        totalCount = obj.optLong("totalCount", 0L).coerceAtLeast(0L),
                        lastUpdated = obj.optLong("lastUpdated", System.currentTimeMillis())
                    )
                    if (mode == RestoreMode.OVERWRITE) {
                        db.dhikrDao().insertOrUpdate(incoming)
                    } else {
                        val existing = db.dhikrDao().getDhikr(incoming.id)
                        if (existing == null || incoming.lastUpdated > existing.lastUpdated) {
                            db.dhikrDao().insertOrUpdate(incoming)
                        }
                    }
                }

                // 4) custom_dhikrs (merge by title+arabicText)
                val existingCustomKeys = if (mode == RestoreMode.MERGE) {
                    queryAllCustomDhikrs(db).map { "${it.title}|${it.arabicText}" }.toMutableSet()
                } else {
                    mutableSetOf()
                }
                root.optJSONArray("custom_dhikrs")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val title = obj.optString("title").takeIf { it.isNotBlank() } ?: continue
                        val arabic = obj.optString("arabicText", "")
                        val sig = "$title|$arabic"
                        if (mode == RestoreMode.MERGE && existingCustomKeys.contains(sig)) continue
                        db.customDhikrDao().insertCustomDhikr(
                            CustomDhikrEntity(
                                title = title,
                                target = obj.optInt("target", 100).coerceAtLeast(1),
                                arabicText = arabic,
                                meaning = obj.optString("meaning", ""),
                                count = obj.optInt("count", 0).coerceAtLeast(0),
                                createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                        existingCustomKeys.add(sig)
                    }
                }

                // 5) quran_bookmarks (merge by pageNumber|surahName)
                val existingBookmarkSigs = if (mode == RestoreMode.MERGE) {
                    queryAllBookmarks(db).map { "${it.pageNumber}|${it.surahName}" }.toMutableSet()
                } else {
                    mutableSetOf()
                }
                root.optJSONArray("quran_bookmarks")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val page = obj.optInt("pageNumber", -1)
                        if (page !in 0..604) continue
                        val surahName = obj.optString("surahName", "")
                        val sig = "$page|$surahName"
                        if (mode == RestoreMode.MERGE && existingBookmarkSigs.contains(sig)) continue
                        db.quranDao().insertBookmark(
                            QuranBookmarkEntity(
                                pageNumber = page,
                                surahName = surahName,
                                juzNumber = obj.optInt("juzNumber", 1).coerceIn(1, 30),
                                note = obj.optString("note", ""),
                                createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                        existingBookmarkSigs.add(sig)
                    }
                }

                // 6) quran_last_read
                root.optJSONObject("quran_last_read")?.let { obj ->
                    val incoming = QuranLastReadEntity(
                        id = obj.optInt("id", 1),
                        pageNumber = obj.optInt("pageNumber", 0).coerceIn(0, 604),
                        surahName = obj.optString("surahName", "Fâtiha"),
                        juzNumber = obj.optInt("juzNumber", 1).coerceIn(1, 30),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                    val existing = db.quranDao().getLastReadDirect()
                    if (mode == RestoreMode.OVERWRITE || existing == null || incoming.updatedAt > existing.updatedAt) {
                        db.quranDao().saveLastRead(incoming)
                    }
                }

                // 7) mosques (merge by rounded coordinates + name)
                val existingMosqueSigs = if (mode == RestoreMode.MERGE) {
                    db.mosqueDao().getAllMosques()
                        .map { "${it.name.lowercase()}|${"%.4f".format(Locale.US, it.latitude)}|${"%.4f".format(Locale.US, it.longitude)}" }
                        .toMutableSet()
                } else {
                    mutableSetOf()
                }
                root.optJSONArray("mosques")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                        val lat = obj.optDouble("latitude", Double.NaN)
                        val lng = obj.optDouble("longitude", Double.NaN)
                        if (lat.isNaN() || lng.isNaN()) continue
                        val sig = "${name.lowercase()}|${"%.4f".format(Locale.US, lat)}|${"%.4f".format(Locale.US, lng)}"
                        if (mode == RestoreMode.MERGE && existingMosqueSigs.contains(sig)) continue
                        db.mosqueDao().insert(
                            MosqueEntity(
                                name = name,
                                latitude = lat,
                                longitude = lng,
                                address = obj.optString("address", ""),
                                radiusMeters = obj.optDouble("radiusMeters", 100.0).toFloat(),
                                isEnabled = obj.optBoolean("isEnabled", true),
                                createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                        existingMosqueSigs.add(sig)
                    }
                }

                // 8) alarm_settings
                root.optJSONObject("alarm_settings")?.let { obj ->
                    if (mode == RestoreMode.OVERWRITE || db.alarmSettingsDao().getSettings() == null) {
                        db.alarmSettingsDao().insertOrUpdate(decodeAlarmSettings(obj))
                    }
                }

                // 9) extra_city_times
                root.optJSONArray("extra_city_times")?.let { arr ->
                    val rows = mutableListOf<ExtraCityTimesEntity>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("diyanetId").takeIf { it.isNotBlank() } ?: continue
                        val date = obj.optString("date").takeIf { it.isNotBlank() } ?: continue
                        val tzRaw = if (obj.isNull("timezoneId")) null else obj.optString("timezoneId").takeIf { it.isNotBlank() }
                        rows.add(
                            ExtraCityTimesEntity(
                                diyanetId = id,
                                date = date,
                                city = obj.optString("city", ""),
                                district = obj.optString("district", ""),
                                fajr = obj.optString("fajr", "00:00"),
                                sunrise = obj.optString("sunrise", "00:00"),
                                dhuhr = obj.optString("dhuhr", "00:00"),
                                asr = obj.optString("asr", "00:00"),
                                maghrib = obj.optString("maghrib", "00:00"),
                                isha = obj.optString("isha", "00:00"),
                                hijriDate = obj.optString("hijriDate", ""),
                                timezoneId = tzRaw,
                                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                    }
                    if (rows.isNotEmpty()) db.extraCityTimesDao().upsertAll(rows)
                }
            }

            // SharedPreferences geri yükleme
            root.optJSONObject("preferences")?.let { prefsRoot ->
                // Hatim ayarları (MERGE modunda atomik seçim)
                prefsRoot.optJSONObject(HatimRepository.PREFS_NAME)?.let { hatimSection ->
                    val hatimPrefs = appContext.getSharedPreferences(HatimRepository.PREFS_NAME, Context.MODE_PRIVATE)
                    if (mode == RestoreMode.OVERWRITE || shouldPreferIncomingHatim(hatimPrefs, hatimSection)) {
                        importPrefs(
                            prefs = hatimPrefs,
                            obj = hatimSection,
                            overwrite = true
                        )
                    }
                }

                // Tamamen ayar içeren depolar
                val plainStores = listOf(
                    PREF_QURAN_DUAS,
                    PREF_HOME_CARDS,
                    PREF_APPEARANCE,
                    DayTimelinePreferences.PREFS_NAME,
                    PREF_KAZA_GUARD,
                    PREF_QURAN,
                    PREF_ZIKIRMATIK,
                    PREF_DELETED_AUTO_MOSQUES,
                    PREF_RELIGIOUS_DAY_REMINDERS,
                    PREF_KAZA_STATS,
                    PREF_ESMA_VIEWED,
                    PREF_BADGES,
                    PREF_WEEKLY_SUMMARY
                )
                plainStores.forEach { name ->
                    prefsRoot.optJSONObject(name)?.let { section ->
                        importPrefs(
                            prefs = appContext.getSharedPreferences(name, Context.MODE_PRIVATE),
                            obj = section,
                            overwrite = mode == RestoreMode.OVERWRITE
                        )
                    }
                }

                // Çalışma zamanı geçici anahtarlarını içeren depolar: sadece ayar anahtarlarına dokun
                val scopedStores: List<Pair<String, Set<String>>> = listOf(
                    WakeTaskPreferences.PREFS_NAME to WAKE_TASK_SETTINGS_KEYS,
                    PREF_MOSQUE_BACKGROUND to MOSQUE_BG_SETTINGS_KEYS,
                    PREF_PRAYER_TIME_SILENCE to PRAYER_TIME_SILENCE_SETTINGS_KEYS
                )
                scopedStores.forEach { (name, allowedKeys) ->
                    prefsRoot.optJSONObject(name)?.let { section ->
                        importPrefs(
                            prefs = appContext.getSharedPreferences(name, Context.MODE_PRIVATE),
                            obj = section,
                            overwrite = mode == RestoreMode.OVERWRITE,
                            allowedKeys = allowedKeys
                        )
                    }
                }
            }

            // DataStore (SpecialReminderPreferences)
            root.optJSONObject(KEY_SPECIAL_REMINDER_PREFS)?.let { specialObj ->
                val defaults = com.example.data.local.SpecialReminderSettings()
                val incomingSpecial = com.example.data.local.SpecialReminderSettings(
                    ramadanModeEnabled = specialObj.optBoolean("ramadanModeEnabled", defaults.ramadanModeEnabled),
                    sahurReminderEnabled = specialObj.optBoolean("sahurReminderEnabled", defaults.sahurReminderEnabled),
                    sahurMinutesBefore = specialObj.optInt("sahurMinutesBefore", defaults.sahurMinutesBefore).coerceIn(5, 180),
                    iftarReminderEnabled = specialObj.optBoolean("iftarReminderEnabled", defaults.iftarReminderEnabled),
                    fridayReminderEnabled = specialObj.optBoolean("fridayReminderEnabled", defaults.fridayReminderEnabled),
                    fridayMinutesBefore = specialObj.optInt("fridayMinutesBefore", defaults.fridayMinutesBefore).coerceIn(5, 180),
                    thursdayKehfEnabled = specialObj.optBoolean("thursdayKehfEnabled", defaults.thursdayKehfEnabled)
                )
                com.example.data.local.SpecialReminderPreferences.getInstance(appContext)
                    .restoreSettings(incomingSpecial, overwrite = mode == RestoreMode.OVERWRITE)
            }

            // Şehir değişikliği kontrolü: alarm planlamadan önce yeni şehrin vakitlerini indir
            var warningMsg: String? = null
            val currentAfterRestore = db.alarmSettingsDao().getSettings()
            if (currentAfterRestore != null && currentAfterRestore.selectedDiyanetId.isNotBlank()) {
                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val todayRow = db.prayerDao().getDay(todayStr)
                val cityDiffersFromPrior = priorSettings != null &&
                    priorSettings.selectedDiyanetId.isNotBlank() &&
                    priorSettings.selectedDiyanetId != currentAfterRestore.selectedDiyanetId
                val needsCityTimesDownload = cityDiffersFromPrior ||
                    (todayRow != null && todayRow.diyanetId != currentAfterRestore.selectedDiyanetId)

                if (needsCityTimesDownload) {
                    val fetchedOk = runCatching {
                        cityTimesFetcher(appContext, db, currentAfterRestore)
                    }.getOrDefault(false)

                    if (!fetchedOk) {
                        if (priorSettings != null && priorSettings.selectedDiyanetId.isNotBlank()) {
                            db.alarmSettingsDao().insertOrUpdate(
                                currentAfterRestore.copy(
                                    selectedCity = priorSettings.selectedCity,
                                    selectedDistrict = priorSettings.selectedDistrict,
                                    selectedDiyanetId = priorSettings.selectedDiyanetId,
                                    calculationMethod = priorSettings.calculationMethod
                                )
                            )
                            warningMsg = "Seçili şehrin (${currentAfterRestore.selectedCity} / ${currentAfterRestore.selectedDistrict}) vakitleri indirilemediği için önceki şehir (${priorSettings.selectedCity} / ${priorSettings.selectedDistrict}) korundu."
                        } else {
                            warningMsg = "Seçili şehrin (${currentAfterRestore.selectedCity} / ${currentAfterRestore.selectedDistrict}) vakitleri şu anda indirilemedi; internet bağlantısı olduğunda güncellenecektir."
                        }
                    }
                }
            }

            // Bellekteki tüm singleton/StateFlow durumlarını yenile ve ViewModel'lere bildir
            HomeCardPreferences.reload(appContext)
            ThemePreferences.reload(appContext)
            com.example.data.local.MosqueBackgroundPreferences.reload(appContext)
            HatimRepository.refresh(appContext)
            QuranDuasPreferences.refresh(appContext)
            com.example.data.local.QuranReadingTracker.refresh(appContext)
            com.example.data.local.ZikirDailyTracker.refresh(appContext)
            WakeTaskPreferences.reload(appContext)
            DayTimelinePreferences.reload(appContext)
            _restoreRevision.value = _restoreRevision.value + 1L

            if (rescheduleAfterRestore) {
                runCatching {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val settings = db.alarmSettingsDao().getSettings()
                    val allDays = db.prayerDao().getAllDays()
                    val daysMap = allDays.associateBy { it.date }
                    val anchorDay = db.prayerDao().getDay(todayStr) ?: db.prayerDao().getLatestDay()
                    if (anchorDay != null && settings != null) {
                        AlarmScheduler.scheduleAllAlarms(appContext, anchorDay, settings, daysMap)
                    }
                }
                runCatching { PrayerTimeSilenceManager.scheduleAllAlarms(appContext) }
                runCatching { MosqueGeofenceManager.syncMosqueGeofences(appContext) }
                runCatching { DayTimelineReminderScheduler.rescheduleAll(appContext) }
                runCatching { com.example.alarm.WeeklySummaryScheduler.syncSchedule(appContext) }
                runCatching { HatimReminderScheduler.syncSchedule(appContext) }
                runCatching { com.example.notification.ReligiousDayReminderManager.rescheduleReminders(appContext) }
                runCatching { com.example.alarm.SpecialReminderScheduler.scheduleAll(appContext) }
                runCatching { WidgetUpdateHelper.updateAllSuspend(appContext) }
            }

            valid.summary.copy(warningMessageTr = warningMsg)
        }
    }

    internal fun shouldPreferIncomingHatim(currentPrefs: SharedPreferences, incomingSection: JSONObject): Boolean {
        fun incomingBool(key: String, default: Boolean): Boolean =
            incomingSection.optJSONObject(key)?.optBoolean("value", default) ?: default

        fun incomingInt(key: String, default: Int): Int =
            incomingSection.optJSONObject(key)?.optInt("value", default) ?: default

        fun incomingStr(key: String, default: String): String =
            incomingSection.optJSONObject(key)?.optString("value", default) ?: default

        val curCompleted = currentPrefs.getInt("hatim_completed_count", 0)
        val incCompleted = incomingInt("hatim_completed_count", 0)
        if (incCompleted != curCompleted) return incCompleted > curCompleted

        val curTotal = currentPrefs.getInt("hatim_total_read_pages", 0)
        val incTotal = incomingInt("hatim_total_read_pages", 0)
        if (incTotal != curTotal) return incTotal > curTotal

        val curDate = currentPrefs.getString("hatim_today_date", "").orEmpty()
        val incDate = incomingStr("hatim_today_date", "")
        if (incDate != curDate) return incDate > curDate

        val curTodayCount = currentPrefs.getString("hatim_today_pages_csv", "").orEmpty()
            .split(",").count { it.trim().isNotEmpty() }
        val incTodayCount = incomingStr("hatim_today_pages_csv", "")
            .split(",").count { it.trim().isNotEmpty() }
        if (incTodayCount != curTodayCount) return incTodayCount > curTodayCount

        val curActive = currentPrefs.getBoolean("hatim_active", false)
        val incActive = incomingBool("hatim_active", false)
        if (incActive != curActive) return incActive

        val curStartDate = currentPrefs.getString("hatim_start_date", "").orEmpty()
        val incStartDate = incomingStr("hatim_start_date", "")
        if (incStartDate != curStartDate) return incStartDate > curStartDate

        return currentPrefs.all.isEmpty() && incomingSection.length() > 0
    }

    private fun queryAllCustomDhikrs(db: AppDatabase): List<CustomDhikrEntity> {
        val result = mutableListOf<CustomDhikrEntity>()
        val cursor = db.openHelper.readableDatabase.query(
            "SELECT id, title, target, arabicText, meaning, count, createdAt FROM custom_dhikrs ORDER BY createdAt DESC"
        )
        cursor.use {
            while (it.moveToNext()) {
                result.add(
                    CustomDhikrEntity(
                        id = it.getLong(0),
                        title = it.getString(1),
                        target = it.getInt(2),
                        arabicText = it.getString(3),
                        meaning = it.getString(4),
                        count = it.getInt(5),
                        createdAt = it.getLong(6)
                    )
                )
            }
        }
        return result
    }

    private fun queryAllBookmarks(db: AppDatabase): List<QuranBookmarkEntity> {
        val result = mutableListOf<QuranBookmarkEntity>()
        val cursor = db.openHelper.readableDatabase.query(
            "SELECT id, pageNumber, surahName, juzNumber, note, createdAt FROM quran_bookmarks ORDER BY createdAt DESC"
        )
        cursor.use {
            while (it.moveToNext()) {
                result.add(
                    QuranBookmarkEntity(
                        id = it.getLong(0),
                        pageNumber = it.getInt(1),
                        surahName = it.getString(2),
                        juzNumber = it.getInt(3),
                        note = it.getString(4),
                        createdAt = it.getLong(5)
                    )
                )
            }
        }
        return result
    }

    private fun exportPrefs(prefs: SharedPreferences, allowedKeys: Set<String>? = null): JSONObject {
        val out = JSONObject()
        prefs.all.forEach { (k, v) ->
            if (allowedKeys != null && k !in allowedKeys) return@forEach
            val entry = JSONObject()
            when (v) {
                is Boolean -> entry.put("type", "bool").put("value", v)
                is Int -> entry.put("type", "int").put("value", v)
                is Long -> entry.put("type", "long").put("value", v)
                is Float -> entry.put("type", "float").put("value", v.toDouble())
                is String -> entry.put("type", "string").put("value", v)
                is Set<*> -> {
                    val arr = JSONArray()
                    v.filterIsInstance<String>().forEach { arr.put(it) }
                    entry.put("type", "string_set").put("value", arr)
                }
            }
            if (entry.has("type")) {
                out.put(k, entry)
            }
        }
        return out
    }

    private fun importPrefs(
        prefs: SharedPreferences,
        obj: JSONObject,
        overwrite: Boolean,
        allowedKeys: Set<String>? = null
    ) {
        val editor = prefs.edit()
        if (overwrite) {
            if (allowedKeys == null) {
                editor.clear()
            } else {
                // Yalnızca ayar anahtarlarını sıfırla; çalışma zamanı anahtarlarına DOKUNMA
                allowedKeys.forEach { editor.remove(it) }
            }
        }
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (allowedKeys != null && key !in allowedKeys) continue
            if (!overwrite && prefs.contains(key)) continue
            val entry = obj.optJSONObject(key) ?: continue
            when (entry.optString("type")) {
                "bool" -> editor.putBoolean(key, entry.optBoolean("value"))
                "int" -> editor.putInt(key, entry.optInt("value"))
                "long" -> editor.putLong(key, entry.optLong("value"))
                "float" -> editor.putFloat(key, entry.optDouble("value").toFloat())
                "string" -> editor.putString(key, entry.optString("value"))
                "string_set" -> {
                    val arr = entry.optJSONArray("value")
                    val set = mutableSetOf<String>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            arr.optString(i)?.let { set.add(it) }
                        }
                    }
                    editor.putStringSet(key, set)
                }
            }
        }
        editor.commit()
    }

    private fun encodeAlarmSettings(s: AlarmSettingsEntity): JSONObject = JSONObject()
        .put("fajrEnabled", s.fajrEnabled)
        .put("fajrDays", s.fajrDays)
        .put("sunriseEnabled", s.sunriseEnabled)
        .put("sunriseDays", s.sunriseDays)
        .put("dhuhrEnabled", s.dhuhrEnabled)
        .put("dhuhrDays", s.dhuhrDays)
        .put("asrEnabled", s.asrEnabled)
        .put("asrDays", s.asrDays)
        .put("maghribEnabled", s.maghribEnabled)
        .put("maghribDays", s.maghribDays)
        .put("ishaEnabled", s.ishaEnabled)
        .put("ishaDays", s.ishaDays)
        .put("fajrEarlyEnabled", s.fajrEarlyEnabled)
        .put("fajrOffsetMinutes", s.fajrOffsetMinutes)
        .put("sunriseEarlyEnabled", s.sunriseEarlyEnabled)
        .put("sunriseOffsetMinutes", s.sunriseOffsetMinutes)
        .put("dhuhrEarlyEnabled", s.dhuhrEarlyEnabled)
        .put("dhuhrOffsetMinutes", s.dhuhrOffsetMinutes)
        .put("asrEarlyEnabled", s.asrEarlyEnabled)
        .put("asrOffsetMinutes", s.asrOffsetMinutes)
        .put("maghribEarlyEnabled", s.maghribEarlyEnabled)
        .put("maghribOffsetMinutes", s.maghribOffsetMinutes)
        .put("ishaEarlyEnabled", s.ishaEarlyEnabled)
        .put("ishaOffsetMinutes", s.ishaOffsetMinutes)
        .put("fajrMode", s.fajrMode)
        .put("sunriseMode", s.sunriseMode)
        .put("dhuhrMode", s.dhuhrMode)
        .put("asrMode", s.asrMode)
        .put("maghribMode", s.maghribMode)
        .put("ishaMode", s.ishaMode)
        .put("aggressiveFajrAlarmEnabled", s.aggressiveFajrAlarmEnabled)
        .put("aggressiveFajrMinutesBeforeSunrise", s.aggressiveFajrMinutesBeforeSunrise)
        .put("foregroundServiceEnabled", s.foregroundServiceEnabled)
        .put("vibrateEnabled", s.vibrateEnabled)
        .put("selectedCity", s.selectedCity)
        .put("selectedDistrict", s.selectedDistrict)
        .put("selectedDiyanetId", s.selectedDiyanetId)
        .put("calculationMethod", s.calculationMethod)
        .put("mosqueModeEnabled", s.mosqueModeEnabled)
        .put("mosqueModeVibrateOnly", s.mosqueModeVibrateOnly)
        .put("mosqueModeRadiusMeters", s.mosqueModeRadiusMeters.toDouble())
        .put("mosqueModePreparationMinutes", s.mosqueModePreparationMinutes)
        .put("mosqueModeSafetyTimeoutMinutes", s.mosqueModeSafetyTimeoutMinutes)

    private fun decodeAlarmSettings(o: JSONObject): AlarmSettingsEntity {
        val d = AlarmSettingsEntity()
        return d.copy(
            fajrEnabled = o.optBoolean("fajrEnabled", d.fajrEnabled),
            fajrDays = o.optString("fajrDays", d.fajrDays),
            sunriseEnabled = o.optBoolean("sunriseEnabled", d.sunriseEnabled),
            sunriseDays = o.optString("sunriseDays", d.sunriseDays),
            dhuhrEnabled = o.optBoolean("dhuhrEnabled", d.dhuhrEnabled),
            dhuhrDays = o.optString("dhuhrDays", d.dhuhrDays),
            asrEnabled = o.optBoolean("asrEnabled", d.asrEnabled),
            asrDays = o.optString("asrDays", d.asrDays),
            maghribEnabled = o.optBoolean("maghribEnabled", d.maghribEnabled),
            maghribDays = o.optString("maghribDays", d.maghribDays),
            ishaEnabled = o.optBoolean("ishaEnabled", d.ishaEnabled),
            ishaDays = o.optString("ishaDays", d.ishaDays),
            fajrEarlyEnabled = o.optBoolean("fajrEarlyEnabled", d.fajrEarlyEnabled),
            fajrOffsetMinutes = o.optInt("fajrOffsetMinutes", d.fajrOffsetMinutes),
            sunriseEarlyEnabled = o.optBoolean("sunriseEarlyEnabled", d.sunriseEarlyEnabled),
            sunriseOffsetMinutes = o.optInt("sunriseOffsetMinutes", d.sunriseOffsetMinutes),
            dhuhrEarlyEnabled = o.optBoolean("dhuhrEarlyEnabled", d.dhuhrEarlyEnabled),
            dhuhrOffsetMinutes = o.optInt("dhuhrOffsetMinutes", d.dhuhrOffsetMinutes),
            asrEarlyEnabled = o.optBoolean("asrEarlyEnabled", d.asrEarlyEnabled),
            asrOffsetMinutes = o.optInt("asrOffsetMinutes", d.asrOffsetMinutes),
            maghribEarlyEnabled = o.optBoolean("maghribEarlyEnabled", d.maghribEarlyEnabled),
            maghribOffsetMinutes = o.optInt("maghribOffsetMinutes", d.maghribOffsetMinutes),
            ishaEarlyEnabled = o.optBoolean("ishaEarlyEnabled", d.ishaEarlyEnabled),
            ishaOffsetMinutes = o.optInt("ishaOffsetMinutes", d.ishaOffsetMinutes),
            fajrMode = o.optString("fajrMode", d.fajrMode),
            sunriseMode = o.optString("sunriseMode", d.sunriseMode),
            dhuhrMode = o.optString("dhuhrMode", d.dhuhrMode),
            asrMode = o.optString("asrMode", d.asrMode),
            maghribMode = o.optString("maghribMode", d.maghribMode),
            ishaMode = o.optString("ishaMode", d.ishaMode),
            aggressiveFajrAlarmEnabled = o.optBoolean("aggressiveFajrAlarmEnabled", d.aggressiveFajrAlarmEnabled),
            aggressiveFajrMinutesBeforeSunrise = o.optInt("aggressiveFajrMinutesBeforeSunrise", d.aggressiveFajrMinutesBeforeSunrise),
            foregroundServiceEnabled = o.optBoolean("foregroundServiceEnabled", d.foregroundServiceEnabled),
            vibrateEnabled = o.optBoolean("vibrateEnabled", d.vibrateEnabled),
            selectedCity = o.optString("selectedCity", d.selectedCity),
            selectedDistrict = o.optString("selectedDistrict", d.selectedDistrict),
            selectedDiyanetId = o.optString("selectedDiyanetId", d.selectedDiyanetId),
            calculationMethod = o.optString("calculationMethod", d.calculationMethod),
            mosqueModeEnabled = o.optBoolean("mosqueModeEnabled", d.mosqueModeEnabled),
            mosqueModeVibrateOnly = o.optBoolean("mosqueModeVibrateOnly", d.mosqueModeVibrateOnly),
            mosqueModeRadiusMeters = o.optDouble("mosqueModeRadiusMeters", d.mosqueModeRadiusMeters.toDouble()).toFloat(),
            mosqueModePreparationMinutes = o.optInt("mosqueModePreparationMinutes", d.mosqueModePreparationMinutes),
            mosqueModeSafetyTimeoutMinutes = o.optInt("mosqueModeSafetyTimeoutMinutes", d.mosqueModeSafetyTimeoutMinutes)
        )
    }
}
