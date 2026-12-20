package com.example.data.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

enum class ReligiousCategory(val displayName: String) {
    ALL("Tümü"),
    BAYRAM("Bayramlar"),
    KANDIL("Kandiller"),
    MUBARAK_MONTH("Üç Aylar & Oruç"),
    SPECIAL_DAY("Özel Günler")
}

data class ReligiousDay(
    val id: String,
    val name: String,
    val dateIso: String, // "YYYY-MM-DD"
    val hijriDate: String, // e.g. "1 Ramazan 1447" or "Rebiülevvel 1448 - 12. gece"
    val category: ReligiousCategory,
    val description: String,
    val spiritualSignificance: String,
    val recommendedWorship: String,
    val isEstimated: Boolean = false,
    val isEveningStart: Boolean = category == ReligiousCategory.KANDIL
) {
    val localDate: LocalDate
        get() = LocalDate.parse(dateIso)

    val year: Int
        get() = localDate.year

    /** Haftanın günü daima tarih bilgisinden kodla hesaplanır (elle yazılmaz). */
    val dayOfWeek: String
        get() = turkishDayName(localDate.dayOfWeek)

    /** Kandiller akşam ezanıyla başlar: örn. "Perşembe akşamı (Cuma gecesi)". */
    fun getEveningStartLabel(): String? {
        if (!isEveningStart) return null
        val eveningDay = turkishDayName(localDate.dayOfWeek)
        val nightDay = turkishDayName(localDate.plusDays(1).dayOfWeek)
        return "$eveningDay akşamı ($nightDay gecesi)"
    }

    /** Yerel saat diliminde java.time.LocalDate + ChronoUnit.DAYS ile gün farkı (UTC kayması yok). */
    fun getDaysDifference(referenceDate: LocalDate = LocalDate.now()): Long {
        return ChronoUnit.DAYS.between(referenceDate, localDate)
    }

    fun getDaysDifference(referenceDate: Date): Long {
        return getDaysDifference(referenceDate.toLocalDate())
    }

    fun getRemainingDaysText(referenceDate: LocalDate = LocalDate.now()): String {
        val diff = getDaysDifference(referenceDate)
        return when {
            diff == 0L -> if (isEveningStart) "Bu akşam" else "Bugün"
            diff == 1L -> if (isEveningStart) "Yarın akşam" else "Yarın"
            diff > 1L -> "$diff gün kaldı"
            diff == -1L -> "Dün geçti"
            else -> "${-diff} gün önceydi"
        }
    }

    fun getRemainingDaysText(referenceDate: Date): String {
        return getRemainingDaysText(referenceDate.toLocalDate())
    }

    /**
     * Kandiller için o günün akşam (maghrib) namaz vaktine göre canlı geri sayım metni döner.
     * Eğer o günün maghrib vakti Room'da yoksa 18:30 varsayılanı kullanılır.
     */
    fun getEveningCountdownText(
        referenceDateTime: LocalDateTime = LocalDateTime.now(),
        maghribTime: String? = null
    ): String? {
        if (!isEveningStart) return null
        val maghrib = parseTimeOrDefault(maghribTime, DEFAULT_MAGHRIB_TIME)
        val eventStart = LocalDateTime.of(localDate, maghrib)
        val diffMinutes = Duration.between(referenceDateTime, eventStart).toMinutes()
        val timeLabel = maghrib.format(TIME_FORMATTER)

        return when {
            localDate == referenceDateTime.toLocalDate() && diffMinutes <= 0 -> {
                "Bu gece başladı ($timeLabel)"
            }
            localDate == referenceDateTime.toLocalDate() && diffMinutes > 0 -> {
                val hours = diffMinutes / 60
                val minutes = diffMinutes % 60
                val remaining = when {
                    hours > 0 && minutes > 0 -> "$hours sa $minutes dk"
                    hours > 0 -> "$hours sa"
                    else -> "$minutes dk"
                }
                "Akşama ($timeLabel) $remaining kaldı"
            }
            diffMinutes > 0 -> {
                val days = ChronoUnit.DAYS.between(referenceDateTime.toLocalDate(), localDate)
                if (days == 1L) {
                    val hours = diffMinutes / 60
                    val minutes = diffMinutes % 60
                    if (hours < 24) {
                        "Yarın akşam ($timeLabel) · $hours sa $minutes dk"
                    } else {
                        "Yarın akşam ($timeLabel)"
                    }
                } else {
                    "$days gün kaldı · Akşam $timeLabel"
                }
            }
            else -> null
        }
    }

    fun isUpcoming(referenceDate: LocalDate = LocalDate.now()): Boolean {
        return getDaysDifference(referenceDate) >= 0L
    }

    fun isUpcoming(referenceDate: Date): Boolean {
        return isUpcoming(referenceDate.toLocalDate())
    }

    fun isToday(referenceDate: LocalDate = LocalDate.now()): Boolean {
        return getDaysDifference(referenceDate) == 0L
    }

    fun isToday(referenceDate: Date): Boolean {
        return isToday(referenceDate.toLocalDate())
    }

    fun getFormattedDate(): String {
        return localDate.format(DATE_FORMATTER_TR)
    }

    fun getDayNumber(): String {
        return localDate.dayOfMonth.toString()
    }

    fun getMonthName(): String {
        return localDate.format(MONTH_FORMATTER_TR)
    }

    fun getShortMonthName(): String {
        return localDate.format(SHORT_MONTH_FORMATTER_TR)
    }

    companion object {
        val DEFAULT_MAGHRIB_TIME: LocalTime = LocalTime.of(18, 30)
        private val TR_LOCALE: Locale = Locale.forLanguageTag("tr-TR")
        private val DATE_FORMATTER_TR: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", TR_LOCALE)
        private val MONTH_FORMATTER_TR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", TR_LOCALE)
        private val SHORT_MONTH_FORMATTER_TR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", TR_LOCALE)
        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

        fun turkishDayName(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
            DayOfWeek.MONDAY -> "Pazartesi"
            DayOfWeek.TUESDAY -> "Salı"
            DayOfWeek.WEDNESDAY -> "Çarşamba"
            DayOfWeek.THURSDAY -> "Perşembe"
            DayOfWeek.FRIDAY -> "Cuma"
            DayOfWeek.SATURDAY -> "Cumartesi"
            DayOfWeek.SUNDAY -> "Pazar"
        }

        fun parseTimeOrDefault(timeStr: String?, defaultTime: LocalTime = DEFAULT_MAGHRIB_TIME): LocalTime {
            if (timeStr.isNullOrBlank()) return defaultTime
            val clean = timeStr.trim().take(5)
            return runCatching { LocalTime.parse(clean, TIME_FORMATTER) }.getOrDefault(defaultTime)
        }

        fun Date.toLocalDate(): LocalDate =
            this.toInstant().atZone(ZoneId.systemDefault()).toLocalDate()
    }
}
