package com.example.data.local

import android.content.Context
import com.example.data.local.entity.PrayerTrackingEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

data class WeeklySummaryReport(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val previousStartDate: LocalDate,
    val previousEndDate: LocalDate,
    val prayerCompletedCurrent: Int,
    val prayerPossibleCurrent: Int,
    val prayerRateCurrent: Int,
    val prayerCompletedPrevious: Int,
    val prayerRatePrevious: Int,
    val prayerRateDelta: Int,
    val quranPagesCurrent: Int,
    val quranPagesPrevious: Int,
    val quranPagesDelta: Int,
    val zikirCountCurrent: Int,
    val zikirCountPrevious: Int,
    val zikirCountDelta: Int,
    val dailyPrayerBars: List<DailyTrackingBarPoint>,
    val headlineText: String,
    val encouragementText: String,
    val notificationSummaryText: String
)

object WeeklySummaryLogic {

    private val TR_LOCALE = Locale.forLanguageTag("tr-TR")
    private const val PRAYER_POSSIBLE_WEEK = 35 // 7 gün x 5 vakit

    fun buildSummary(
        records: List<PrayerTrackingEntity>,
        quranDailyMap: Map<String, Int>,
        zikirDailyMap: Map<String, Int>,
        today: LocalDate = LocalDate.now()
    ): WeeklySummaryReport {
        val currentStart = today.minusDays(6)
        val previousEnd = today.minusDays(7)
        val previousStart = today.minusDays(13)

        val recordsByDate = records.associateBy { it.dateIso }

        var prayerCurrent = 0
        var prayerPrevious = 0
        var quranCurrent = 0
        var quranPrevious = 0
        var zikirCurrent = 0
        var zikirPrevious = 0

        val bars = (0..6).map { offset ->
            val date = currentStart.plusDays(offset.toLong())
            val iso = date.toString()
            val completed = recordsByDate[iso]?.completedCount() ?: 0
            prayerCurrent += completed
            quranCurrent += quranDailyMap[iso] ?: 0
            zikirCurrent += zikirDailyMap[iso] ?: 0

            val shortLabel = date.dayOfWeek.getDisplayName(TextStyle.SHORT, TR_LOCALE)
                .replace(".", "")
                .take(3)
            DailyTrackingBarPoint(
                date = date,
                dayShortLabel = shortLabel,
                completedCount = completed,
                isToday = date == today
            )
        }

        for (offset in 0..6) {
            val iso = previousStart.plusDays(offset.toLong()).toString()
            prayerPrevious += recordsByDate[iso]?.completedCount() ?: 0
            quranPrevious += quranDailyMap[iso] ?: 0
            zikirPrevious += zikirDailyMap[iso] ?: 0
        }

        val rateCurrent = ((prayerCurrent * 100f) / PRAYER_POSSIBLE_WEEK).roundToInt().coerceIn(0, 100)
        val ratePrevious = ((prayerPrevious * 100f) / PRAYER_POSSIBLE_WEEK).roundToInt().coerceIn(0, 100)
        val rateDelta = rateCurrent - ratePrevious
        val quranDelta = quranCurrent - quranPrevious
        val zikirDelta = zikirCurrent - zikirPrevious

        val headline = when {
            rateCurrent >= 85 && (rateDelta >= 0 || quranDelta >= 0) ->
                "Düzenli bir hafta geride kaldı"
            rateDelta > 0 || quranDelta > 0 || zikirDelta > 0 ->
                "Önceki haftaya göre ilerleme kaydedildi"
            prayerCurrent == 0 && quranCurrent == 0 && zikirCurrent == 0 ->
                "Yeni hafta için sade bir başlangıç"
            else ->
                "Son yedi günlük ibadet görünümü"
        }

        val encouragement = when {
            prayerCurrent == 0 && quranCurrent == 0 && zikirCurrent == 0 ->
                "Hazır olduğunuzda ana ekrandan veya keşfet araçlarından küçük adımlarla takip başlatabilirsiniz."
            rateDelta > 0 ->
                "Namaz takibiniz geçen haftaya göre %$rateDelta arttı. Güzel bir ivme yakaladınız."
            quranDelta > 0 ->
                "Kur'an okumalarınız geçen haftanın $quranDelta sayfa önüne geçti."
            zikirDelta > 0 ->
                "Bu hafta zikir sayınız geçen haftaya göre artış gösterdi."
            else ->
                "Her düzenli adım değerlidir; yeni haftada da kaldığınız yerden sakinlikle devam edebilirsiniz."
        }

        val notifText = buildString {
            append("Namaz takibi: %$rateCurrent ($prayerCurrent/35)")
            if (quranCurrent > 0) {
                append(", Kur'an: $quranCurrent sayfa")
            }
            if (zikirCurrent > 0) {
                append(", Zikir: $zikirCurrent")
            }
            append(".")
        }

        return WeeklySummaryReport(
            startDate = currentStart,
            endDate = today,
            previousStartDate = previousStart,
            previousEndDate = previousEnd,
            prayerCompletedCurrent = prayerCurrent,
            prayerPossibleCurrent = PRAYER_POSSIBLE_WEEK,
            prayerRateCurrent = rateCurrent,
            prayerCompletedPrevious = prayerPrevious,
            prayerRatePrevious = ratePrevious,
            prayerRateDelta = rateDelta,
            quranPagesCurrent = quranCurrent,
            quranPagesPrevious = quranPrevious,
            quranPagesDelta = quranDelta,
            zikirCountCurrent = zikirCurrent,
            zikirCountPrevious = zikirPrevious,
            zikirCountDelta = zikirDelta,
            dailyPrayerBars = bars,
            headlineText = headline,
            encouragementText = encouragement,
            notificationSummaryText = notifText
        )
    }

    /**
     * Bir sonraki Pazar saat 20:00 tetikleme zamanını (epoch ms) hesaplar.
     */
    fun computeNextSundayEveningTriggerMillis(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val nowDt = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zoneId)
        val targetTime = LocalTime.of(20, 0)
        val targetDate = if (nowDt.dayOfWeek == DayOfWeek.SUNDAY && nowDt.toLocalTime().isBefore(targetTime)) {
            nowDt.toLocalDate()
        } else {
            nowDt.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.SUNDAY))
        }
        return targetDate.atTime(targetTime).atZone(zoneId).toInstant().toEpochMilli()
    }
}

object WeeklySummaryPreferences {
    const val PREFS_NAME = "weekly_summary_prefs"
    private const val KEY_NOTIFICATION_ENABLED = "weekly_summary_notif_enabled"

    fun isNotificationEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_NOTIFICATION_ENABLED, false)

    fun setNotificationEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_NOTIFICATION_ENABLED, enabled)
            .apply()
    }
}
