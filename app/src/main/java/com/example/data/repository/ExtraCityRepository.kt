package com.example.data.repository

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.DiyanetLocationCatalog
import com.example.data.local.entity.ExtraCityTimesEntity
import com.example.data.remote.DiyanetApiService
import com.example.data.remote.DiyanetVakit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

data class ExtraCitySummary(
    val diyanetId: String,
    val city: String,
    val district: String,
    val timezoneId: String?,
    val today: ExtraCityTimesEntity?,
    val daysCount: Int,
    val nextPrayerName: String?,
    val nextPrayerTime: String?,
    val remainingText: String? // null when timezone is unknown!
)

/**
 * Ek takip edilen şehirler deposu (en fazla 5 şehir, 30 günlük çevrimdışı önbellek).
 * Ana şehrin (`prayer_times`) verilerini, alarmlarını, widget'larını ve cami modunu ASLA değiştirmez.
 */
class ExtraCityRepository(
    private val context: Context,
    private val database: AppDatabase = AppDatabase.getInstance(context.applicationContext),
    private val apiService: DiyanetApiService = DiyanetApiService.create()
) {
    private val dao = database.extraCityTimesDao()

    companion object {
        const val MAX_EXTRA_CITIES = 5

        /**
         * Sadece güvenilir biçimde bilinen şehir/iller için saat dilimi döndürür.
         * Bilinmeyen uluslararası şehirlerde yanlış geri sayım göstermemek için null döner.
         */
        fun resolveKnownTimezoneId(cityName: String, districtName: String): String? {
            val normalizedCity = normalizeCity(cityName)
            val normalizedDistrict = normalizeCity(districtName)

            // 81 Türkiye ili doğrudan Europe/Istanbul
            if (TURKISH_PROVINCES_NORMALIZED.contains(normalizedCity)) {
                return "Europe/Istanbul"
            }

            // Bilinen uluslararası merkezler
            val matchKey = listOf(normalizedCity, normalizedDistrict)
            for (key in matchKey) {
                KNOWN_FOREIGN_TIMEZONES[key]?.let { return it }
            }
            return null
        }

        private fun normalizeCity(input: String): String {
            return input.trim()
                .lowercase()
                .replace('ı', 'i')
                .replace('İ', 'i')
                .replace('ğ', 'g')
                .replace('ü', 'u')
                .replace('ş', 's')
                .replace('ö', 'o')
                .replace('ç', 'c')
        }

        private val KNOWN_FOREIGN_TIMEZONES = mapOf(
            "berlin" to "Europe/Berlin",
            "munih" to "Europe/Berlin",
            "munich" to "Europe/Berlin",
            "frankfurt" to "Europe/Berlin",
            "koln" to "Europe/Berlin",
            "cologne" to "Europe/Berlin",
            "hamburg" to "Europe/Berlin",
            "stuttgart" to "Europe/Berlin",
            "dusseldorf" to "Europe/Berlin",
            "paris" to "Europe/Paris",
            "lyon" to "Europe/Paris",
            "marsilya" to "Europe/Paris",
            "londra" to "Europe/London",
            "london" to "Europe/London",
            "amsterdam" to "Europe/Amsterdam",
            "rotterdam" to "Europe/Amsterdam",
            "bruksel" to "Europe/Brussels",
            "brussels" to "Europe/Brussels",
            "viyana" to "Europe/Vienna",
            "vienna" to "Europe/Vienna",
            "zurih" to "Europe/Zurich",
            "zurich" to "Europe/Zurich",
            "roma" to "Europe/Rome",
            "madrid" to "Europe/Madrid",
            "stokholm" to "Europe/Stockholm",
            "oslo" to "Europe/Oslo",
            "kopenhag" to "Europe/Copenhagen",
            "new york" to "America/New_York",
            "washington" to "America/New_York",
            "chicago" to "America/Chicago",
            "los angeles" to "America/Los_Angeles",
            "toronto" to "America/Toronto",
            "mekke" to "Asia/Riyadh",
            "medine" to "Asia/Riyadh",
            "riyad" to "Asia/Riyadh",
            "cidde" to "Asia/Riyadh",
            "dubai" to "Asia/Dubai",
            "doha" to "Asia/Qatar",
            "baku" to "Asia/Baku",
            "lefkosa" to "Asia/Nicosia",
            "girne" to "Asia/Nicosia",
            "gazimagusa" to "Asia/Nicosia",
            "saraybosna" to "Europe/Sarajevo",
            "uskup" to "Europe/Skopje",
            "sofya" to "Europe/Sofia",
            "atina" to "Europe/Athens",
            "kahire" to "Africa/Cairo",
            "tokyo" to "Asia/Tokyo",
            "sidney" to "Australia/Sydney",
            "sydney" to "Australia/Sydney"
        )

        private val TURKISH_PROVINCES_NORMALIZED: Set<String> = DiyanetLocationCatalog.CITIES
            .map { normalizeCity(it.name) }
            .toSet()

        fun buildSummaries(
            allRows: List<ExtraCityTimesEntity>,
            nowMillis: Long = System.currentTimeMillis()
        ): List<ExtraCitySummary> {
            return allRows.groupBy { it.diyanetId }
                .values
                .mapNotNull { buildSummaryForCity(it, nowMillis) }
                .sortedBy { "${it.city} ${it.district}" }
        }

        fun buildSummaryForCity(
            rows: List<ExtraCityTimesEntity>,
            nowMillis: Long = System.currentTimeMillis()
        ): ExtraCitySummary? {
            if (rows.isEmpty()) return null
            val first = rows.first()
            val zone = first.timezoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            val todayDate = if (zone != null) {
                ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone).toLocalDate()
            } else {
                LocalDate.now()
            }
            val todayIso = todayDate.toString()
            val todayRow = rows.firstOrNull { it.date == todayIso }
            val tomorrowRow = rows.firstOrNull { it.date == todayDate.plusDays(1).toString() }

            if (todayRow == null) {
                return ExtraCitySummary(
                    diyanetId = first.diyanetId,
                    city = first.city,
                    district = first.district,
                    timezoneId = zone?.id,
                    today = null,
                    daysCount = rows.size,
                    nextPrayerName = null,
                    nextPrayerTime = null,
                    remainingText = null
                )
            }

            if (zone == null) {
                // Saat dilimi bilinmiyorsa yanlış yerel geri sayım GÖSTERME
                return ExtraCitySummary(
                    diyanetId = first.diyanetId,
                    city = first.city,
                    district = first.district,
                    timezoneId = null,
                    today = todayRow,
                    daysCount = rows.size,
                    nextPrayerName = null,
                    nextPrayerTime = null,
                    remainingText = null
                )
            }

            val candidates = listOf(
                "İmsak" to todayRow.fajr,
                "Güneş" to todayRow.sunrise,
                "Öğle" to todayRow.dhuhr,
                "İkindi" to todayRow.asr,
                "Akşam" to todayRow.maghrib,
                "Yatsı" to todayRow.isha
            )

            var nextName: String? = null
            var nextTime: String? = null
            var nextEpochMs: Long? = null

            for ((name, rawTime) in candidates) {
                val parsed = parseLocalTime(rawTime) ?: continue
                val ms = ZonedDateTime.of(todayDate, parsed, zone).toInstant().toEpochMilli()
                if (ms > nowMillis) {
                    nextName = name
                    nextTime = rawTime.take(5)
                    nextEpochMs = ms
                    break
                }
            }

            if (nextEpochMs == null && tomorrowRow != null) {
                val parsed = parseLocalTime(tomorrowRow.fajr)
                if (parsed != null) {
                    nextName = "İmsak"
                    nextTime = tomorrowRow.fajr.take(5)
                    nextEpochMs = ZonedDateTime.of(todayDate.plusDays(1), parsed, zone).toInstant().toEpochMilli()
                }
            }

            val remainingText = nextEpochMs?.let { target ->
                val diffMin = ((target - nowMillis).coerceAtLeast(0L) + 59_999L) / 60_000L
                val h = diffMin / 60L
                val m = diffMin % 60L
                if (h > 0) "${h} sa ${m} dk" else "${m} dk"
            }

            return ExtraCitySummary(
                diyanetId = first.diyanetId,
                city = first.city,
                district = first.district,
                timezoneId = zone.id,
                today = todayRow,
                daysCount = rows.size,
                nextPrayerName = nextName,
                nextPrayerTime = nextTime,
                remainingText = remainingText
            )
        }

        private fun parseLocalTime(raw: String?): LocalTime? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.trim().take(5).split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return LocalTime.of(h, m)
        }

        private fun parseIsoDate(item: DiyanetVakit): String? {
            val iso = item.miladiTarihKisaIso8601?.trim()
            if (!iso.isNullOrBlank() && iso.length >= 10) {
                val parts = iso.take(10).split(".")
                if (parts.size == 3) {
                    return "${parts[2]}-${parts[1].padStart(2, '0')}-${parts[0].padStart(2, '0')}"
                }
                if (iso.contains("-")) return iso.take(10)
            }
            val kisa = item.miladiTarihKisa?.trim()
            if (!kisa.isNullOrBlank()) {
                val parts = kisa.split(".")
                if (parts.size == 3) {
                    return "${parts[2]}-${parts[1].padStart(2, '0')}-${parts[0].padStart(2, '0')}"
                }
            }
            return null
        }

        internal fun cleanTimeOrNull(raw: String?): String? {
            val parsed = parseLocalTime(raw) ?: return null
            return "%02d:%02d".format(Locale.US, parsed.hour, parsed.minute)
        }
    }

    fun observeAllRows(): Flow<List<ExtraCityTimesEntity>> = dao.observeAll()

    fun observeSummaries(): Flow<List<ExtraCitySummary>> {
        return dao.observeAll().map { allRows ->
            buildSummaries(allRows, System.currentTimeMillis())
        }
    }

    suspend fun getDistinctCount(): Int = withContext(Dispatchers.IO) {
        dao.getDistinctCityCount()
    }

    suspend fun addOrRefreshExtraCity(
        diyanetId: String,
        city: String,
        district: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        val existing = dao.getDaysForCity(diyanetId)
        val currentCount = dao.getDistinctCityCount()
        if (existing.isEmpty() && currentCount >= MAX_EXTRA_CITIES) {
            return@withContext Result.failure(IllegalStateException("En fazla $MAX_EXTRA_CITIES şehir eklenebilir."))
        }

        return@withContext runCatching {
            val remote = apiService.getPrayerTimesByDistrictId(diyanetId)
            val tz = resolveKnownTimezoneId(city, district)
            val now = System.currentTimeMillis()
            val entities = remote.mapNotNull { item ->
                val dateIso = parseIsoDate(item) ?: return@mapNotNull null
                val fajr = cleanTimeOrNull(item.imsak) ?: return@mapNotNull null
                val sunrise = cleanTimeOrNull(item.gunes) ?: return@mapNotNull null
                val dhuhr = cleanTimeOrNull(item.ogle) ?: return@mapNotNull null
                val asr = cleanTimeOrNull(item.ikindi) ?: return@mapNotNull null
                val maghrib = cleanTimeOrNull(item.aksam) ?: return@mapNotNull null
                val isha = cleanTimeOrNull(item.yatsi) ?: return@mapNotNull null
                ExtraCityTimesEntity(
                    diyanetId = diyanetId,
                    date = dateIso,
                    city = city,
                    district = district,
                    fajr = fajr,
                    sunrise = sunrise,
                    dhuhr = dhuhr,
                    asr = asr,
                    maghrib = maghrib,
                    isha = isha,
                    hijriDate = item.hicriTarihUzun ?: item.hicriTarihKisa ?: "",
                    timezoneId = tz,
                    updatedAt = now
                )
            }
            if (entities.isEmpty()) {
                throw IllegalStateException("Bu şehir için vakit verisi alınamadı.")
            }
            dao.replaceCityRows(diyanetId, entities)
            entities.size
        }
    }

    suspend fun removeExtraCity(diyanetId: String) = withContext(Dispatchers.IO) {
        dao.deleteByCity(diyanetId)
    }

    suspend fun refreshAllExtraCities() = withContext(Dispatchers.IO) {
        val grouped = dao.getAllDirect().groupBy { it.diyanetId }
        grouped.forEach { (id, rows) ->
            val sample = rows.firstOrNull() ?: return@forEach
            val ageMs = System.currentTimeMillis() - (rows.maxOfOrNull { it.updatedAt } ?: 0L)
            if (ageMs > Duration.ofHours(12).toMillis() || rows.size < 5) {
                addOrRefreshExtraCity(id, sample.city, sample.district)
            }
        }
    }
}
