package com.example.data.local

import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.PrayerTrackingEntity
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class TimelinePeriodType(
    val id: String,
    val title: String,
    val shortLabel: String,
    val isKerahat: Boolean,
    val explanation: String
) {
    KERAHAT_SUNRISE(
        id = "kerahat_sunrise",
        title = "Kerahat Vakti (Sabah)",
        shortLabel = "Kerahat",
        isKerahat = true,
        explanation = "Güneşin doğuşundan itibaren yaklaşık 45 dakika süren vakittir. Bu süre içinde nafile namaz kılmak mekruh kabul edilir. Süreler yaklaşıktır."
    ),
    ISRAK_KUSLUK(
        id = "israk_kusluk",
        title = "İşrak / Kuşluk Vakti",
        shortLabel = "İşrak/Kuşluk",
        isKerahat = false,
        explanation = "Güneşin doğuşundan yaklaşık 45 dakika sonra başlayıp öğleden yaklaşık 45 dakika öncesine kadar süren müstehap namaz vaktidir. Süreler yaklaşıktır."
    ),
    KERAHAT_ISTIVA(
        id = "kerahat_istiva",
        title = "Kerahat Vakti (İstiva)",
        shortLabel = "Kerahat",
        isKerahat = true,
        explanation = "Öğle vaktinden yaklaşık 45 dakika önceki güneşin tepe noktasına ulaştığı süredir. Bu aralıkta nafile namaz kılmak mekruh kabul edilir. Süreler yaklaşıktır."
    ),
    EVVABIN(
        id = "evvabin",
        title = "Evvabin Vakti",
        shortLabel = "Evvabin",
        isKerahat = false,
        explanation = "Akşam namazı ile yatsı namazı arasındaki zaman dilimidir. Bu aralıkta evvabin namazı kılmak müstehaptır. Süreler yaklaşıktır."
    ),
    KERAHAT_SUNSET(
        id = "kerahat_sunset",
        title = "Kerahat Vakti (Akşam)",
        shortLabel = "Kerahat",
        isKerahat = true,
        explanation = "Akşam ezanından yaklaşık 45 dakika önceki güneşin batmaya yaklaştığı vakittir. Bu sürede (o günün ikindisinin farzı hariç) namaz kılınmaz. Süreler yaklaşıktır."
    ),
    GECE_YARISI(
        id = "gece_yarisi",
        title = "Gece Yarısı",
        shortLabel = "Gece Yarısı",
        isKerahat = false,
        explanation = "Akşam ezanı ile ertesi günün imsak vakti arasının tam ortasıdır. Yatsı namazını geciktirmeden bu vakitten önce kılmak daha faziletlidir. Süreler yaklaşıktır."
    ),
    TEHECCUD(
        id = "teheccud",
        title = "Teheccüd Vakti",
        shortLabel = "Teheccüd",
        isKerahat = false,
        explanation = "Akşam ile ertesi imsak arasındaki gecenin son üçte birlik dilimidir. Dua ve teheccüd namazı için en bereketli vakitlerdendir. Süreler yaklaşıktır."
    )
}

data class TimelineInterval(
    val type: TimelinePeriodType,
    val startMillis: Long,
    val endMillis: Long,
    val startText: String,
    val endText: String
) {
    fun contains(nowMillis: Long): Boolean = nowMillis in startMillis until endMillis
    fun remainingMinutes(nowMillis: Long): Long =
        ((endMillis - nowMillis).coerceAtLeast(0L) + 59_999L) / 60_000L
}

data class TimelinePrayerMarker(
    val key: String,
    val label: String,
    val timeText: String,
    val epochMillis: Long,
    val solarProgress: Float // 0..1 between sunrise and sunset when daytime
)

data class DayTimelineSnapshot(
    val dateIso: String,
    val usedTomorrowFallback: Boolean,
    val sunriseMillis: Long,
    val maghribMillis: Long,
    val nextFajrMillis: Long,
    val nightMidpointMillis: Long,
    val lastThirdStartMillis: Long,
    val solarArcProgress: Float, // 0f at sunrise, 1f at maghrib; clamped 0..1
    val isDaytime: Boolean,
    val activeKerahat: TimelineInterval?,
    val activeKerahatMinutesLeft: Long,
    val prayers: List<TimelinePrayerMarker>,
    val intervals: List<TimelineInterval>,
    val activePeriods: List<TimelineInterval>
)

enum class TeheccudReminderMode(val label: String) {
    LAST_THIRD_START("Gecenin son üçte biri"),
    BEFORE_IMSAK("İmsaktan önce")
}

data class TimelineReminderCandidate(
    val requestCode: Int,
    val title: String,
    val message: String,
    val triggerAtMillis: Long,
    val tag: String,
    val targetDateIso: String = "",
    val trackingKey: String? = null,
    val targetExitMillis: Long = 0L,
    val label: String = ""
)

object DayTimelineLogic {

    const val KERAHAT_MINUTES = 45L
    const val APPROX_NOTE_TR = "Süreler yaklaşıktır."

    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun parseTime(raw: String?): LocalTime? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().take(5)
        val parts = cleaned.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return LocalTime.of(h, m)
    }

    /**
     * DST geçişlerinde (ilkbahar/sonbahar) güvenli epoch milisaniyesi üretir.
     */
    fun toEpochMillis(date: LocalDate, time: LocalTime, zoneId: ZoneId): Long {
        return ZonedDateTime.of(date, time, zoneId).toInstant().toEpochMilli()
    }

    private fun formatTime(epochMillis: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime().format(TIME_FMT)

    /**
     * Saat 00:00 ile bugünün imsak vakti arasındaysa, gece dönemlerinin (gece yarısı / teheccüd)
     * dünün akşamından başlayıp bugünün imsağına uzanan gerçek geceye göre hesaplanmasını sağlar.
     */
    fun computeTimelineForClock(
        yesterday: PrayerDayEntity?,
        today: PrayerDayEntity,
        tomorrow: PrayerDayEntity?,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DayTimelineSnapshot? {
        val todayDate = runCatching { LocalDate.parse(today.date) }.getOrNull()
        val todayFajr = parseTime(today.fajr)
        if (yesterday != null && todayDate != null && todayFajr != null) {
            val todayFajrMs = toEpochMillis(todayDate, todayFajr, zoneId)
            if (nowMillis < todayFajrMs) {
                computeTimeline(yesterday, today, nowMillis, zoneId)?.let { return it }
            }
        }
        return computeTimeline(today, tomorrow, nowMillis, zoneId)
    }

    /**
     * Verilen gün ve isteğe bağlı ertesi gün Diyanet verisinden zaman çizelgesini hesaplar.
     * Gece yarısı geçişi sonrası ertesi gün verisi eksikse bugünün imsak saatine düşer.
     */
    fun computeTimeline(
        today: PrayerDayEntity,
        tomorrow: PrayerDayEntity?,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DayTimelineSnapshot? {
        val date = runCatching { LocalDate.parse(today.date) }.getOrNull() ?: return null
        val fajrTime = parseTime(today.fajr) ?: return null
        val sunriseTime = parseTime(today.sunrise) ?: return null
        val dhuhrTime = parseTime(today.dhuhr) ?: return null
        val asrTime = parseTime(today.asr) ?: return null
        val maghribTime = parseTime(today.maghrib) ?: return null
        val ishaTime = parseTime(today.isha) ?: return null

        val fajrMs = toEpochMillis(date, fajrTime, zoneId)
        val sunriseMs = toEpochMillis(date, sunriseTime, zoneId)
        val dhuhrMs = toEpochMillis(date, dhuhrTime, zoneId)
        val asrMs = toEpochMillis(date, asrTime, zoneId)
        val maghribMs = toEpochMillis(date, maghribTime, zoneId)
        val ishaMs = toEpochMillis(date, ishaTime, zoneId)

        val nextDate = date.plusDays(1)
        val tomorrowFajrTime = tomorrow?.let { parseTime(it.fajr) }
        val usedTomorrowFallback = tomorrowFajrTime == null
        val nextFajrMs = toEpochMillis(nextDate, tomorrowFajrTime ?: fajrTime, zoneId)

        val kerahatDeltaMs = Duration.ofMinutes(KERAHAT_MINUTES).toMillis()

        // DST-safe gece süresi: akşam -> ertesi imsak arasındaki gerçek epoch farkı
        val nightDurationMs = (nextFajrMs - maghribMs).coerceAtLeast(Duration.ofMinutes(60).toMillis())
        val nightMidpointMs = maghribMs + (nightDurationMs / 2L)
        val lastThirdStartMs = nextFajrMs - (nightDurationMs / 3L)

        val kerahatSunrise = TimelineInterval(
            type = TimelinePeriodType.KERAHAT_SUNRISE,
            startMillis = sunriseMs,
            endMillis = sunriseMs + kerahatDeltaMs,
            startText = formatTime(sunriseMs, zoneId),
            endText = formatTime(sunriseMs + kerahatDeltaMs, zoneId)
        )
        val israkKuslukStart = sunriseMs + kerahatDeltaMs
        val israkKuslukEnd = (dhuhrMs - kerahatDeltaMs).coerceAtLeast(israkKuslukStart)
        val israkKusluk = TimelineInterval(
            type = TimelinePeriodType.ISRAK_KUSLUK,
            startMillis = israkKuslukStart,
            endMillis = israkKuslukEnd,
            startText = formatTime(israkKuslukStart, zoneId),
            endText = formatTime(israkKuslukEnd, zoneId)
        )
        val kerahatIstiva = TimelineInterval(
            type = TimelinePeriodType.KERAHAT_ISTIVA,
            startMillis = dhuhrMs - kerahatDeltaMs,
            endMillis = dhuhrMs,
            startText = formatTime(dhuhrMs - kerahatDeltaMs, zoneId),
            endText = formatTime(dhuhrMs, zoneId)
        )
        val kerahatSunset = TimelineInterval(
            type = TimelinePeriodType.KERAHAT_SUNSET,
            startMillis = maghribMs - kerahatDeltaMs,
            endMillis = maghribMs,
            startText = formatTime(maghribMs - kerahatDeltaMs, zoneId),
            endText = formatTime(maghribMs, zoneId)
        )
        val evvabin = TimelineInterval(
            type = TimelinePeriodType.EVVABIN,
            startMillis = maghribMs,
            endMillis = ishaMs.coerceAtLeast(maghribMs),
            startText = formatTime(maghribMs, zoneId),
            endText = formatTime(ishaMs.coerceAtLeast(maghribMs), zoneId)
        )
        val geceYarisi = TimelineInterval(
            type = TimelinePeriodType.GECE_YARISI,
            startMillis = nightMidpointMs,
            endMillis = lastThirdStartMs.coerceAtLeast(nightMidpointMs),
            startText = formatTime(nightMidpointMs, zoneId),
            endText = formatTime(lastThirdStartMs.coerceAtLeast(nightMidpointMs), zoneId)
        )
        val teheccud = TimelineInterval(
            type = TimelinePeriodType.TEHECCUD,
            startMillis = lastThirdStartMs,
            endMillis = nextFajrMs,
            startText = formatTime(lastThirdStartMs, zoneId),
            endText = formatTime(nextFajrMs, zoneId)
        )

        val intervals = listOf(
            kerahatSunrise,
            israkKusluk,
            kerahatIstiva,
            kerahatSunset,
            evvabin,
            geceYarisi,
            teheccud
        )

        val activePeriods = intervals.filter { it.contains(nowMillis) }
        val activeKerahat = activePeriods.firstOrNull { it.type.isKerahat }
        val activeKerahatMinutesLeft = activeKerahat?.remainingMinutes(nowMillis) ?: 0L

        val dayLength = (maghribMs - sunriseMs).coerceAtLeast(1L).toFloat()
        val isDaytime = nowMillis in sunriseMs..maghribMs
        val rawProgress = ((nowMillis - sunriseMs).toFloat() / dayLength).coerceIn(0f, 1f)

        fun markerProgress(ms: Long): Float = ((ms - sunriseMs).toFloat() / dayLength).coerceIn(0f, 1f)

        val prayers = listOf(
            TimelinePrayerMarker("fajr", "İmsak", today.fajr.take(5), fajrMs, 0f),
            TimelinePrayerMarker("sunrise", "Güneş", today.sunrise.take(5), sunriseMs, 0f),
            TimelinePrayerMarker("dhuhr", "Öğle", today.dhuhr.take(5), dhuhrMs, markerProgress(dhuhrMs)),
            TimelinePrayerMarker("asr", "İkindi", today.asr.take(5), asrMs, markerProgress(asrMs)),
            TimelinePrayerMarker("maghrib", "Akşam", today.maghrib.take(5), maghribMs, 1f),
            TimelinePrayerMarker("isha", "Yatsı", today.isha.take(5), ishaMs, 1f)
        )

        return DayTimelineSnapshot(
            dateIso = today.date,
            usedTomorrowFallback = usedTomorrowFallback,
            sunriseMillis = sunriseMs,
            maghribMillis = maghribMs,
            nextFajrMillis = nextFajrMs,
            nightMidpointMillis = nightMidpointMs,
            lastThirdStartMillis = lastThirdStartMs,
            solarArcProgress = rawProgress,
            isDaytime = isDaytime,
            activeKerahat = activeKerahat,
            activeKerahatMinutesLeft = activeKerahatMinutesLeft,
            prayers = prayers,
            intervals = intervals,
            activePeriods = activePeriods
        )
    }

    /**
     * Kullanıcı hatırlatıcı tercihlerine göre planlanacak zamanları döndürür.
     * Geçmiş/kaçırılan hatırlatıcılar ve kılındı olarak işaretlenen vakitlerin çıkış uyarıları atlanır.
     */
    fun buildReminderCandidates(
        today: PrayerDayEntity,
        tomorrow: PrayerDayEntity?,
        tracking: PrayerTrackingEntity?,
        config: DayTimelineReminderConfig,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TimelineReminderCandidate> {
        val timeline = computeTimeline(today, tomorrow, nowMillis, zoneId) ?: return emptyList()
        val result = mutableListOf<TimelineReminderCandidate>()

        if (config.teheccudEnabled) {
            val trigger = when (config.teheccudMode) {
                TeheccudReminderMode.LAST_THIRD_START -> timeline.lastThirdStartMillis
                TeheccudReminderMode.BEFORE_IMSAK -> {
                    timeline.nextFajrMillis - Duration.ofMinutes(config.teheccudMinutesBeforeImsak.toLong()).toMillis()
                }
            }
            if (trigger > nowMillis) {
                val msg = when (config.teheccudMode) {
                    TeheccudReminderMode.LAST_THIRD_START -> "Gecenin son üçte biri başladı. Teheccüd vakti."
                    TeheccudReminderMode.BEFORE_IMSAK -> "İmsak vaktine ${config.teheccudMinutesBeforeImsak} dakika kaldı."
                }
                result.add(
                    TimelineReminderCandidate(
                        requestCode = REQ_TEHECCUD,
                        title = "Teheccüd Hatırlatıcısı",
                        message = msg,
                        triggerAtMillis = trigger,
                        tag = "teheccud"
                    )
                )
            }
        }

        if (config.kuslukEnabled) {
            val kusluk = timeline.intervals.firstOrNull { it.type == TimelinePeriodType.ISRAK_KUSLUK }
            if (kusluk != null && kusluk.startMillis > nowMillis) {
                result.add(
                    TimelineReminderCandidate(
                        requestCode = REQ_KUSLUK,
                        title = "Kuşluk Vakti",
                        message = "İşrak ve kuşluk vakti girdi (${kusluk.startText}).",
                        triggerAtMillis = kusluk.startMillis,
                        tag = "kusluk"
                    )
                )
            }
        }

        if (config.prayerExitEnabled) {
            val offsetMs = Duration.ofMinutes(config.prayerExitMinutes.toLong()).toMillis()
            val exitTargets = listOf(
                Triple(PrayerTrackingEntity.KEY_FAJR, "Sabah", timeline.sunriseMillis to REQ_EXIT_FAJR),
                Triple(PrayerTrackingEntity.KEY_ASR, "İkindi", timeline.maghribMillis to REQ_EXIT_ASR),
                Triple(PrayerTrackingEntity.KEY_ISHA, "Yatsı", timeline.nextFajrMillis to REQ_EXIT_ISHA)
            )
            exitTargets.forEach { (key, label, pair) ->
                val isDone = tracking?.isPrayerDone(key) == true
                val (exitMs, reqCode) = pair
                val trigger = exitMs - offsetMs
                if (!isDone && trigger > nowMillis) {
                    result.add(
                        TimelineReminderCandidate(
                            requestCode = reqCode,
                            title = "$label Vakti Çıkıyor",
                            message = "$label namazının çıkmasına ${config.prayerExitMinutes} dakika kaldı.",
                            triggerAtMillis = trigger,
                            tag = "exit_$key",
                            targetDateIso = today.date,
                            trackingKey = key,
                            targetExitMillis = exitMs,
                            label = label
                        )
                    )
                }
            }
        }

        return result.sortedBy { it.triggerAtMillis }
    }

    /**
     * Dün ve bugünü birlikte değerlendirerek her istek kodu için geleceğe ait en yakın
     * tetiklemeyi seçer. Böylece 00:00 sonrasında dünün akşamına ait teheccüd ve yatsı çıkış
     * hatırlatmaları kaybolmaz ve Yatsı takibi dünün (yatsının ait olduğu günün) kaydından okunur.
     */
    fun buildReminderCandidatesForDays(
        yesterday: PrayerDayEntity?,
        yesterdayTracking: PrayerTrackingEntity?,
        today: PrayerDayEntity?,
        tomorrow: PrayerDayEntity?,
        todayTracking: PrayerTrackingEntity?,
        config: DayTimelineReminderConfig,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TimelineReminderCandidate> {
        val combined = mutableListOf<TimelineReminderCandidate>()
        if (yesterday != null) {
            combined += buildReminderCandidates(
                today = yesterday,
                tomorrow = today,
                tracking = yesterdayTracking,
                config = config,
                nowMillis = nowMillis,
                zoneId = zoneId
            )
        }
        if (today != null) {
            combined += buildReminderCandidates(
                today = today,
                tomorrow = tomorrow,
                tracking = todayTracking,
                config = config,
                nowMillis = nowMillis,
                zoneId = zoneId
            )
        }
        return combined
            .filter { it.triggerAtMillis > nowMillis }
            .groupBy { it.requestCode }
            .values
            .mapNotNull { list -> list.minByOrNull { it.triggerAtMillis } }
            .sortedBy { it.triggerAtMillis }
    }

    const val REQ_TEHECCUD = 8201
    const val REQ_KUSLUK = 8202
    const val REQ_EXIT_FAJR = 8203
    const val REQ_EXIT_ASR = 8204
    const val REQ_EXIT_ISHA = 8205
    val ALL_REQUEST_CODES = listOf(
        REQ_TEHECCUD,
        REQ_KUSLUK,
        REQ_EXIT_FAJR,
        REQ_EXIT_ASR,
        REQ_EXIT_ISHA
    )
}
