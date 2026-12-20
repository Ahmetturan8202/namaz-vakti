package com.example.data.local

import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.PrayerTrackingEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

data class TrackedPrayerSlot(
    val key: String,
    val label: String,
    val shortLabel: String,
    val timeText: String,
    val isEntered: Boolean,
    val isDone: Boolean
)

data class DailyTrackingBarPoint(
    val date: LocalDate,
    val dayShortLabel: String,
    val completedCount: Int,
    val isToday: Boolean
)

object PrayerTrackingLogic {

    private val TR_LOCALE = Locale.forLanguageTag("tr-TR")

    fun buildSlotsForDay(
        dayEntity: PrayerDayEntity?,
        tracking: PrayerTrackingEntity?,
        nowTime: LocalTime = LocalTime.now()
    ): List<TrackedPrayerSlot> {
        val currentMinutes = nowTime.hour * 60 + nowTime.minute
        val current = tracking ?: PrayerTrackingEntity(dateIso = dayEntity?.date ?: LocalDate.now().toString())

        fun slot(key: String, label: String, shortLabel: String, timeStr: String?): TrackedPrayerSlot {
            val mins = parseMinutes(timeStr)
            val entered = mins != null && currentMinutes >= mins
            return TrackedPrayerSlot(
                key = key,
                label = label,
                shortLabel = shortLabel,
                timeText = timeStr?.take(5).orEmpty(),
                isEntered = entered,
                isDone = current.isPrayerDone(key)
            )
        }

        return listOf(
            slot(PrayerTrackingEntity.KEY_FAJR, "Sabah", "Sab", dayEntity?.fajr),
            slot(PrayerTrackingEntity.KEY_DHUHR, "Öğle", "Öğl", dayEntity?.dhuhr),
            slot(PrayerTrackingEntity.KEY_ASR, "İkindi", "İkn", dayEntity?.asr),
            slot(PrayerTrackingEntity.KEY_MAGHRIB, "Akşam", "Akş", dayEntity?.maghrib),
            slot(PrayerTrackingEntity.KEY_ISHA, "Yatsı", "Yat", dayEntity?.isha)
        )
    }

    /**
     * Günlük seri hesaplar: tüm 5 vakit kılınmış günler arka arkaya sayılır.
     * Bugün henüz 5/5 tamamlanmamışsa seri dünden geriye doğru korunur;
     * bugün 5/5 tamamlanmışsa bugünü de seriye dahil eder.
     */
    fun calculateStreak(
        records: List<PrayerTrackingEntity>,
        referenceDate: LocalDate = LocalDate.now()
    ): Int {
        val byDate = records.associateBy { it.dateIso }
        val todayRecord = byDate[referenceDate.toString()]
        var streak = 0
        var cursor = if (todayRecord?.isAllCompleted() == true) {
            referenceDate
        } else {
            referenceDate.minusDays(1)
        }

        while (true) {
            val rec = byDate[cursor.toString()]
            if (rec != null && rec.isAllCompleted()) {
                streak++
                cursor = cursor.minusDays(1)
            } else {
                break
            }
        }
        return streak
    }

    /**
     * Son 7 günü (6 gün önce -> bugün) sıralı mini grafik verisi olarak döner.
     */
    fun buildLast7DaysChart(
        records: List<PrayerTrackingEntity>,
        referenceDate: LocalDate = LocalDate.now()
    ): List<DailyTrackingBarPoint> {
        val byDate = records.associateBy { it.dateIso }
        return (6L downTo 0L).map { offset ->
            val date = referenceDate.minusDays(offset)
            val rec = byDate[date.toString()]
            val shortName = date.dayOfWeek
                .getDisplayName(TextStyle.SHORT, TR_LOCALE)
                .replace(".", "")
                .take(3)
            DailyTrackingBarPoint(
                date = date,
                dayShortLabel = shortName,
                completedCount = rec?.completedCount() ?: 0,
                isToday = offset == 0L
            )
        }
    }

    internal fun parseMinutes(timeStr: String?): Int? {
        if (timeStr.isNullOrBlank()) return null
        val clean = timeStr.trim().take(5)
        val parts = clean.split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }
}
