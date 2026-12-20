package com.example.data.local

import com.example.data.local.entity.PrayerDayEntity
import com.example.data.model.ReligiousDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Tek bir Ramazan ayının Miladi başlangıç/bitiş (dahil) aralığı.
 */
data class RamadanPeriod(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val hijriYear: Int
) {
    val totalDays: Int
        get() = (ChronoUnit.DAYS.between(startDate, endDate) + 1L).toInt().coerceAtLeast(29)

    fun contains(date: LocalDate): Boolean = !date.isBefore(startDate) && !date.isAfter(endDate)

    fun dayNumberFor(date: LocalDate): Int? {
        if (!contains(date)) return null
        return (ChronoUnit.DAYS.between(startDate, date) + 1L).toInt()
    }

    fun allDates(): List<LocalDate> =
        (0 until totalDays).map { startDate.plusDays(it.toLong()) }
}

/**
 * Uygulama genelinde kullanılan Ramazan durumu özeti.
 */
data class RamadanStatus(
    val isRamadanActive: Boolean,
    val currentPeriod: RamadanPeriod?,
    val dayOfRamadan: Int?,
    val totalDays: Int,
    val daysRemaining: Int,
    val nextPeriod: RamadanPeriod?,
    val daysUntilNextRamadan: Long?
)

enum class RamadanCountdownTarget {
    IFTAR,
    SAHUR
}

data class RamadanCountdownInfo(
    val target: RamadanCountdownTarget,
    val label: String,
    val targetTimeText: String,
    val remainingSeconds: Long,
    val progress: Float
)

data class ImsakiyeRow(
    val dayOfRamadan: Int,
    val date: LocalDate,
    val dateIso: String,
    val hijriLabel: String,
    val imsak: String?,
    val iftar: String?,
    val isToday: Boolean,
    val isDataMissing: Boolean
)

/**
 * ReligiousDaysCatalog verisini kullanarak Ramazan dönemlerini, imsakiye satırlarını,
 * iftar/sahur geri sayımını ve özel hatırlatma alarm zamanlarını hesaplayan saf yardımcı.
 */
object RamadanHelper {

    const val IFTAR_NOTIFICATION_TITLE = "İftar vakti, hayırlı iftarlar"
    const val IFTAR_DUA_AR = "اللَّهُمَّ لَكَ صُمْتُ وَعَلَى رِزْقِكَ أَفْطَرْتُ"
    const val IFTAR_DUA_TR = "Allahümme leke sumtü ve alâ rızkıke eftartü."
    const val IFTAR_DUA_MEANING = "Allah'ım! Senin rızan için oruç tuttum ve Senin verdiğin rızıkla orucumu açtım."

    const val DEFAULT_SAHUR_MINUTES_BEFORE = 45
    const val DEFAULT_FRIDAY_MINUTES_BEFORE = 30
    const val DEFAULT_THURSDAY_KEHF_DELAY_MINUTES = 15

    /**
     * Catalog'dan bilinen tüm Ramazan aralıklarını çıkarır.
     * Bitiş tarihi, Ramazan Bayramı 1. gününden bir önceki gündür (dahil).
     */
    fun getAllRamadanPeriods(referenceDate: LocalDate = LocalDate.now()): List<RamadanPeriod> {
        val allDays = ReligiousDaysCatalog.getAllDays(referenceDate)
        val starts = allDays
            .filter { it.id.endsWith("_ramazan_baslangic") }
            .sortedBy { it.localDate }
        val bayramFirstDays = allDays
            .filter { it.id.endsWith("_ramazan_bayrami_1") }
            .map { it.localDate }
            .sorted()

        return starts.mapNotNull { startDay ->
            val start = startDay.localDate
            val nextBayram = bayramFirstDays.firstOrNull { bayram ->
                val diff = ChronoUnit.DAYS.between(start, bayram)
                diff in 28L..31L
            }
            val end = nextBayram?.minusDays(1) ?: start.plusDays(28)
            val hijriYear = extractHijriYear(startDay)
            RamadanPeriod(
                startDate = start,
                endDate = end,
                hijriYear = hijriYear
            )
        }.distinctBy { it.startDate }
    }

    private fun extractHijriYear(day: ReligiousDay): Int {
        return Regex("""\b(14\d{2}|15\d{2})\b""").find(day.hijriDate)?.value?.toIntOrNull() ?: 1448
    }

    /**
     * Verilen tarih için Ramazan'ın aktif olup olmadığını, kaçıncı gün olduğunu ve
     * Ramazan dışındaysa bir sonraki Ramazan'a kaç gün kaldığını döner.
     */
    fun resolveStatus(today: LocalDate = LocalDate.now()): RamadanStatus {
        val periods = getAllRamadanPeriods(today)
        val active = periods.firstOrNull { it.contains(today) }
        val next = periods.firstOrNull { it.startDate.isAfter(today) }

        return if (active != null) {
            val dayNum = active.dayNumberFor(today) ?: 1
            val remaining = (ChronoUnit.DAYS.between(today, active.endDate) + 1L).toInt().coerceAtLeast(1)
            RamadanStatus(
                isRamadanActive = true,
                currentPeriod = active,
                dayOfRamadan = dayNum,
                totalDays = active.totalDays,
                daysRemaining = remaining,
                nextPeriod = next,
                daysUntilNextRamadan = next?.let { ChronoUnit.DAYS.between(today, it.startDate) }
            )
        } else {
            val daysUntil = next?.let { ChronoUnit.DAYS.between(today, it.startDate).coerceAtLeast(0L) }
            RamadanStatus(
                isRamadanActive = false,
                currentPeriod = null,
                dayOfRamadan = null,
                totalDays = next?.totalDays ?: 29,
                daysRemaining = 0,
                nextPeriod = next,
                daysUntilNextRamadan = daysUntil
            )
        }
    }

    /**
     * İmsakiye ekranında gösterilecek Ramazan dönemini döner (aktifse mevcut, değilse sonraki).
     */
    fun getDisplayPeriod(today: LocalDate = LocalDate.now()): RamadanPeriod? {
        val status = resolveStatus(today)
        return status.currentPeriod ?: status.nextPeriod
    }

    /**
     * Ana ekrandaki Ramazan geri sayım kartı için sıradaki hedefi (İftar veya Sahur/İmsak) hesaplar.
     */
    fun computeCountdown(
        now: LocalDateTime,
        todayEntity: PrayerDayEntity?,
        tomorrowEntity: PrayerDayEntity? = null
    ): RamadanCountdownInfo? {
        if (todayEntity == null) return null
        val imsak = parseTime(todayEntity.fajr) ?: return null
        val iftar = parseTime(todayEntity.maghrib) ?: return null
        val currentSec = now.toLocalTime().toSecondOfDay().toLong()
        val imsakSec = imsak.toSecondOfDay().toLong()
        val iftarSec = iftar.toSecondOfDay().toLong()

        return when {
            currentSec < imsakSec -> {
                val remaining = (imsakSec - currentSec).coerceAtLeast(0L)
                val totalSpan = (imsakSec + (86400L - iftarSec)).coerceAtLeast(1L)
                RamadanCountdownInfo(
                    target = RamadanCountdownTarget.SAHUR,
                    label = "Sahura (imsaka) kalan",
                    targetTimeText = formatShortTime(imsak),
                    remainingSeconds = remaining,
                    progress = (1f - remaining.toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)
                )
            }
            currentSec < iftarSec -> {
                val remaining = (iftarSec - currentSec).coerceAtLeast(0L)
                val totalSpan = (iftarSec - imsakSec).coerceAtLeast(1L)
                RamadanCountdownInfo(
                    target = RamadanCountdownTarget.IFTAR,
                    label = "İftara kalan",
                    targetTimeText = formatShortTime(iftar),
                    remainingSeconds = remaining,
                    progress = (1f - remaining.toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)
                )
            }
            else -> {
                val nextImsak = tomorrowEntity?.let { parseTime(it.fajr) } ?: imsak
                val remaining = (86400L - currentSec + nextImsak.toSecondOfDay().toLong()).coerceAtLeast(0L)
                val totalSpan = (86400L - iftarSec + nextImsak.toSecondOfDay().toLong()).coerceAtLeast(1L)
                RamadanCountdownInfo(
                    target = RamadanCountdownTarget.SAHUR,
                    label = "Sahura (imsaka) kalan",
                    targetTimeText = formatShortTime(nextImsak),
                    remainingSeconds = remaining,
                    progress = (1f - remaining.toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)
                )
            }
        }
    }

    /**
     * İmsakiye tablo satırlarını oluşturur. Room/Diyanet verisi eksikse `isDataMissing = true` işaretler.
     */
    fun buildImsakiyeRows(
        period: RamadanPeriod,
        daysByIso: Map<String, PrayerDayEntity>,
        today: LocalDate = LocalDate.now()
    ): List<ImsakiyeRow> {
        return period.allDates().mapIndexed { index, date ->
            val iso = date.toString()
            val entity = daysByIso[iso]
            val imsak = entity?.fajr?.take(5)?.takeIf { parseTime(it) != null }
            val iftar = entity?.maghrib?.take(5)?.takeIf { parseTime(it) != null }
            val missing = imsak == null || iftar == null
            ImsakiyeRow(
                dayOfRamadan = index + 1,
                date = date,
                dateIso = iso,
                hijriLabel = "${index + 1} Ramazan ${period.hijriYear}",
                imsak = imsak,
                iftar = iftar,
                isToday = date == today,
                isDataMissing = missing
            )
        }
    }

    /**
     * Bir sonraki Sahur hatırlatıcı tetikleme zamanını (epoch ms) hesaplar.
     * Sadece aktif veya yaklaşan Ramazan günleri içinde olan ve Room verisi bulunan günü seçer.
     */
    fun computeNextSahurTriggerMillis(
        nowMillis: Long,
        daysByIso: Map<String, PrayerDayEntity>,
        minutesBefore: Int = DEFAULT_SAHUR_MINUTES_BEFORE,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDateTime()
        val safeMinutes = minutesBefore.coerceIn(5, 180)
        val today = now.toLocalDate()
        val status = resolveStatus(today)
        val activeOrNextPeriod = status.currentPeriod ?: status.nextPeriod ?: return null

        for (offset in 0L..35L) {
            val candidateDate = today.plusDays(offset)
            if (!activeOrNextPeriod.contains(candidateDate)) {
                if (candidateDate.isAfter(activeOrNextPeriod.endDate)) break
                continue
            }
            val entity = daysByIso[candidateDate.toString()] ?: continue
            val imsakTime = parseTime(entity.fajr) ?: continue
            val trigger = LocalDateTime.of(candidateDate, imsakTime).minusMinutes(safeMinutes.toLong())
            if (trigger.isAfter(now)) {
                return trigger.atZone(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }

    /**
     * Bir sonraki İftar bildirimi tetikleme zamanını (epoch ms) hesaplar.
     */
    fun computeNextIftarTriggerMillis(
        nowMillis: Long,
        daysByIso: Map<String, PrayerDayEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDateTime()
        val today = now.toLocalDate()
        val status = resolveStatus(today)
        val activeOrNextPeriod = status.currentPeriod ?: status.nextPeriod ?: return null

        for (offset in 0L..35L) {
            val candidateDate = today.plusDays(offset)
            if (!activeOrNextPeriod.contains(candidateDate)) {
                if (candidateDate.isAfter(activeOrNextPeriod.endDate)) break
                continue
            }
            val entity = daysByIso[candidateDate.toString()] ?: continue
            val iftarTime = parseTime(entity.maghrib) ?: continue
            val trigger = LocalDateTime.of(candidateDate, iftarTime)
            if (trigger.isAfter(now)) {
                return trigger.atZone(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }

    /**
     * Bir sonraki Cuma namazı hatırlatıcısını (Cuma öğle - X dk) hesaplar.
     */
    fun computeNextFridayJumuahTriggerMillis(
        nowMillis: Long,
        daysByIso: Map<String, PrayerDayEntity>,
        fallbackDhuhr: String? = null,
        minutesBefore: Int = DEFAULT_FRIDAY_MINUTES_BEFORE,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDateTime()
        val safeMinutes = minutesBefore.coerceIn(5, 180)
        val today = now.toLocalDate()

        for (offset in 0L..14L) {
            val date = today.plusDays(offset)
            if (date.dayOfWeek != DayOfWeek.FRIDAY) continue
            val timeStr = daysByIso[date.toString()]?.dhuhr ?: fallbackDhuhr ?: continue
            val dhuhrTime = parseTime(timeStr) ?: continue
            val trigger = LocalDateTime.of(date, dhuhrTime).minusMinutes(safeMinutes.toLong())
            if (trigger.isAfter(now)) {
                return trigger.atZone(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }

    /**
     * Bir sonraki Perşembe akşamı (akşam + delayMinutes) Kehf suresi hatırlatıcısını hesaplar.
     */
    fun computeNextThursdayKehfTriggerMillis(
        nowMillis: Long,
        daysByIso: Map<String, PrayerDayEntity>,
        fallbackMaghrib: String? = null,
        delayMinutes: Int = DEFAULT_THURSDAY_KEHF_DELAY_MINUTES,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDateTime()
        val safeDelay = delayMinutes.coerceIn(0, 120)
        val today = now.toLocalDate()

        for (offset in 0L..14L) {
            val date = today.plusDays(offset)
            if (date.dayOfWeek != DayOfWeek.THURSDAY) continue
            val timeStr = daysByIso[date.toString()]?.maghrib ?: fallbackMaghrib ?: continue
            val maghribTime = parseTime(timeStr) ?: continue
            val trigger = LocalDateTime.of(date, maghribTime).plusMinutes(safeDelay.toLong())
            if (trigger.isAfter(now)) {
                return trigger.atZone(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }

    /**
     * Kehf suresinin (18. sure) başlangıç mushaf sayfasını QuranCatalog üzerinden dinamik olarak çözer.
     * Sabit sayfa numarası içermez: Medine sayfa numarası (QuranCatalog.startPage) PDF indeksi ile aynıdır,
     * KuranActivity'nin kullandığı 0-tabanlı mushafPage indeksine QuranPdfPageMapper ile çevrilir.
     */
    fun resolveKehfStartMushafPage(): Int {
        val kehfSurah = QuranCatalog.surahs.firstOrNull { it.number == 18 } ?: return 0
        return QuranPdfPageMapper.pdfIndexToMushafPage(kehfSurah.startPage)
    }

    fun parseTime(raw: String?): LocalTime? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().take(5)
        val parts = cleaned.split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return LocalTime.of(hour, minute)
    }

    private fun formatShortTime(time: LocalTime): String =
        "%02d:%02d".format(time.hour, time.minute)
}
