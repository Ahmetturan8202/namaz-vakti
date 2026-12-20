package com.example.data.local

import com.example.data.local.entity.PrayerTrackingEntity
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

enum class StatsPeriod(val label: String, val days: Int) {
    WEEKLY("Haftalık", 7),
    MONTHLY("Aylık", 30)
}

data class PrayerBreakdownStat(
    val prayerKey: String,
    val label: String,
    val completedDays: Int,
    val totalDays: Int,
    val percentage: Int
)

data class HeatmapDayCell(
    val date: LocalDate,
    val completedCount: Int,
    val isToday: Boolean,
    val isFuture: Boolean
)

data class PrayerStatsSnapshot(
    val period: StatsPeriod,
    val barPoints: List<DailyTrackingBarPoint>,
    val prayerBreakdowns: List<PrayerBreakdownStat>,
    val mostMissedPrayer: PrayerBreakdownStat?,
    val currentStreak: Int,
    val longestStreak: Int,
    val totalCompletedInPeriod: Int,
    val totalPossibleInPeriod: Int,
    val overallPercentage: Int,
    val heatmapWeeks: List<List<HeatmapDayCell>>
)

object PrayerStatsLogic {

    private val TR_LOCALE = Locale.forLanguageTag("tr-TR")

    private val orderedPrayers: List<Pair<String, String>> = listOf(
        PrayerTrackingEntity.KEY_FAJR to "Sabah",
        PrayerTrackingEntity.KEY_DHUHR to "Öğle",
        PrayerTrackingEntity.KEY_ASR to "İkindi",
        PrayerTrackingEntity.KEY_MAGHRIB to "Akşam",
        PrayerTrackingEntity.KEY_ISHA to "Yatsı"
    )

    fun buildSnapshot(
        records: List<PrayerTrackingEntity>,
        period: StatsPeriod,
        referenceDate: LocalDate = LocalDate.now(),
        heatmapWeeksCount: Int = 13
    ): PrayerStatsSnapshot {
        val barPoints = buildPeriodBars(records, period, referenceDate)
        val breakdowns = calculatePrayerPercentages(records, period.days, referenceDate)
        val mostMissed = breakdowns
            .minWithOrNull(compareBy<PrayerBreakdownStat> { it.percentage }.thenBy { it.completedDays })
            ?.takeIf { it.completedDays < it.totalDays }

        val currentStreak = PrayerTrackingLogic.calculateStreak(records, referenceDate)
        val longestStreak = calculateLongestStreak(records)
        val totalCompleted = barPoints.sumOf { it.completedCount }
        val totalPossible = period.days * orderedPrayers.size
        val overallPct = if (totalPossible > 0) {
            ((totalCompleted * 100f) / totalPossible).roundToInt().coerceIn(0, 100)
        } else {
            0
        }

        return PrayerStatsSnapshot(
            period = period,
            barPoints = barPoints,
            prayerBreakdowns = breakdowns,
            mostMissedPrayer = mostMissed,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            totalCompletedInPeriod = totalCompleted,
            totalPossibleInPeriod = totalPossible,
            overallPercentage = overallPct,
            heatmapWeeks = buildHeatmapWeeks(records, referenceDate, heatmapWeeksCount)
        )
    }

    fun calculateLongestStreak(records: List<PrayerTrackingEntity>): Int {
        val completedDates = records
            .filter { it.isAllCompleted() }
            .mapNotNull { runCatching { LocalDate.parse(it.dateIso) }.getOrNull() }
            .distinct()
            .sorted()

        if (completedDates.isEmpty()) return 0

        var best = 1
        var run = 1
        for (i in 1 until completedDates.size) {
            if (completedDates[i] == completedDates[i - 1].plusDays(1)) {
                run++
                if (run > best) best = run
            } else {
                run = 1
            }
        }
        return best
    }

    fun buildPeriodBars(
        records: List<PrayerTrackingEntity>,
        period: StatsPeriod,
        referenceDate: LocalDate = LocalDate.now()
    ): List<DailyTrackingBarPoint> {
        val byDate = records.associateBy { it.dateIso }
        val dayCount = period.days
        return ((dayCount - 1) downTo 0).map { offset ->
            val date = referenceDate.minusDays(offset.toLong())
            val rec = byDate[date.toString()]
            val shortLabel = if (period == StatsPeriod.WEEKLY) {
                date.dayOfWeek.getDisplayName(TextStyle.SHORT, TR_LOCALE)
                    .replace(".", "")
                    .take(3)
            } else {
                date.dayOfMonth.toString()
            }
            DailyTrackingBarPoint(
                date = date,
                dayShortLabel = shortLabel,
                completedCount = rec?.completedCount() ?: 0,
                isToday = offset == 0
            )
        }
    }

    fun calculatePrayerPercentages(
        records: List<PrayerTrackingEntity>,
        daysWindow: Int,
        referenceDate: LocalDate = LocalDate.now()
    ): List<PrayerBreakdownStat> {
        val safeWindow = daysWindow.coerceAtLeast(1)
        val byDate = records.associateBy { it.dateIso }
        val dates = (0 until safeWindow).map { referenceDate.minusDays(it.toLong()).toString() }

        return orderedPrayers.map { (key, label) ->
            val doneDays = dates.count { dateIso -> byDate[dateIso]?.isPrayerDone(key) == true }
            val pct = ((doneDays * 100f) / safeWindow).roundToInt().coerceIn(0, 100)
            PrayerBreakdownStat(
                prayerKey = key,
                label = label,
                completedDays = doneDays,
                totalDays = safeWindow,
                percentage = pct
            )
        }
    }

    /**
     * Son [weeksCount] hafta (~3 ay) için Pazartesi-Pazar sütunlarına göre ısı haritası üretir.
     */
    fun buildHeatmapWeeks(
        records: List<PrayerTrackingEntity>,
        referenceDate: LocalDate = LocalDate.now(),
        weeksCount: Int = 13
    ): List<List<HeatmapDayCell>> {
        val safeWeeks = weeksCount.coerceAtLeast(1)
        val byDate = records.associateBy { it.dateIso }
        val dayOfWeekIndex = referenceDate.dayOfWeek.value - 1 // Monday=0 .. Sunday=6
        val endOfCurrentWeek = referenceDate.plusDays((6 - dayOfWeekIndex).toLong())
        val startDate = endOfCurrentWeek.minusDays((safeWeeks * 7L) - 1L)

        return (0 until safeWeeks).map { weekIdx ->
            (0 until 7).map { dowIdx ->
                val date = startDate.plusDays((weekIdx * 7L) + dowIdx)
                val isFuture = date.isAfter(referenceDate)
                val rec = if (isFuture) null else byDate[date.toString()]
                HeatmapDayCell(
                    date = date,
                    completedCount = rec?.completedCount() ?: 0,
                    isToday = date == referenceDate,
                    isFuture = isFuture
                )
            }
        }
    }
}
