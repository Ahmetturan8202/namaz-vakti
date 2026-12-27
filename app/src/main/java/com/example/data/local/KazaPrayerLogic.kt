package com.example.data.local

import android.content.Context
import com.example.data.local.dao.KazaPrayerDao
import com.example.data.local.entity.KazaPrayerEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.PrayerTrackingEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class KazaCalculationResult(
    val totalDaysInRange: Int,
    val practicedDaysSubtracted: Int,
    val debtDaysPerPrayer: Int,
    val countsByPrayer: Map<String, Int>
) {
    val totalMissedPrayers: Int get() = countsByPrayer.values.sum()
}

data class MissedPrayerSuggestion(
    val dateIso: String,
    val prayerKeys: List<String>
) {
    val totalCount: Int get() = prayerKeys.size
}

object KazaPrayerLogic {

    fun clampIncrement(current: Int, delta: Int = 1): Int =
        (current.toLong() + delta.toLong()).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    fun clampDecrement(current: Int): Int = (current - 1).coerceAtLeast(0)

    fun normalizeCountsMap(entities: List<KazaPrayerEntity>): Map<String, Int> {
        val raw = entities.associate { it.prayerKey to it.remainingCount.coerceAtLeast(0) }
        return KazaPrayerEntity.ORDERED_KEYS.associateWith { key -> raw[key] ?: 0 }
    }

    fun totalRemaining(counts: Map<String, Int>): Int =
        KazaPrayerEntity.ORDERED_KEYS.sumOf { (counts[it] ?: 0).coerceAtLeast(0) }

    /**
     * Günde 1 tam günlük kaza (Sabah, Öğle, İkindi, Akşam, Yatsı, Vitir) kılındığında
     * tüm borcun kaç günde biteceğini döner.
     */
    fun estimateDaysToComplete(counts: Map<String, Int>): Int =
        KazaPrayerEntity.ORDERED_KEYS.maxOfOrNull { (counts[it] ?: 0).coerceAtLeast(0) } ?: 0

    /**
     * Büluğ (başlangıç) ile bitiş tarihi arasındaki toplam gün sayısından,
     * varsa kılınan tarih aralığının kesişen gün sayısını düşer.
     * Her 6 vakit (Sabah, Öğle, İkindi, Akşam, Yatsı, Vitir) için aynı borç sayısı üretilir.
     */
    fun calculateDebtFromDateRange(
        startDate: LocalDate,
        endDate: LocalDate,
        practicedStartDate: LocalDate? = null,
        practicedEndDate: LocalDate? = null
    ): KazaCalculationResult {
        if (endDate.isBefore(startDate)) {
            return KazaCalculationResult(
                totalDaysInRange = 0,
                practicedDaysSubtracted = 0,
                debtDaysPerPrayer = 0,
                countsByPrayer = KazaPrayerEntity.ORDERED_KEYS.associateWith { 0 }
            )
        }

        val totalDays = (ChronoUnit.DAYS.between(startDate, endDate) + 1L)
            .coerceAtLeast(0L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()

        val practicedOverlap = if (practicedStartDate != null && practicedEndDate != null && !practicedEndDate.isBefore(practicedStartDate)) {
            val overlapStart = if (practicedStartDate.isAfter(startDate)) practicedStartDate else startDate
            val overlapEnd = if (practicedEndDate.isBefore(endDate)) practicedEndDate else endDate
            if (!overlapEnd.isBefore(overlapStart)) {
                (ChronoUnit.DAYS.between(overlapStart, overlapEnd) + 1L)
                    .coerceAtLeast(0L)
                    .coerceAtMost(totalDays.toLong())
                    .toInt()
            } else {
                0
            }
        } else {
            0
        }

        val debtDays = (totalDays - practicedOverlap).coerceAtLeast(0)
        return KazaCalculationResult(
            totalDaysInRange = totalDays,
            practicedDaysSubtracted = practicedOverlap,
            debtDaysPerPrayer = debtDays,
            countsByPrayer = KazaPrayerEntity.ORDERED_KEYS.associateWith { debtDays }
        )
    }

    /**
     * Namaz Takibi kayıtlarında geçmiş günlerde (bugünden önceki son [lookbackDays] gün)
     * işaretlenmemiş vakitleri öneri olarak toplar.
     */
    fun findMissedPrayersFromPastDays(
        records: List<PrayerTrackingEntity>,
        today: LocalDate = LocalDate.now(),
        lookbackDays: Long = 7L
    ): MissedPrayerSuggestion? {
        val byDate = records.associateBy { it.dateIso }
        val targetDate = today.minusDays(1)
        val startWindow = today.minusDays(lookbackDays.coerceAtLeast(1L))
        var cursor = targetDate
        while (!cursor.isBefore(startWindow)) {
            val rec = byDate[cursor.toString()]
            if (rec != null && !rec.isAllCompleted()) {
                val missedKeys = buildList {
                    if (!rec.fajrDone) add(KazaPrayerEntity.KEY_FAJR)
                    if (!rec.dhuhrDone) add(KazaPrayerEntity.KEY_DHUHR)
                    if (!rec.asrDone) add(KazaPrayerEntity.KEY_ASR)
                    if (!rec.maghribDone) add(KazaPrayerEntity.KEY_MAGHRIB)
                    if (!rec.ishaDone) add(KazaPrayerEntity.KEY_ISHA)
                }
                if (missedKeys.isNotEmpty()) {
                    return MissedPrayerSuggestion(
                        dateIso = cursor.toString(),
                        prayerKeys = missedKeys
                    )
                }
            }
            cursor = cursor.minusDays(1)
        }
        return null
    }

    fun isBeforeFajr(
        today: PrayerDayEntity?,
        nowTime: LocalTime = LocalTime.now()
    ): Boolean {
        val fajrMins = PrayerTrackingLogic.parseMinutes(today?.fajr) ?: return false
        val currentMins = nowTime.hour * 60 + nowTime.minute
        return currentMins < fajrMins
    }

    /**
     * Sadece DÜN (`today.minusDays(1)`) işaretlenmemiş ve daha önce kazaya eklenmemiş
     * veya kullanıcı tarafından işlenmemiş vakitleri döndürür.
     * Gece 00:00 ile bugünün imsak vakti arasında dünün yatsı vakti henüz bitmediğinden hariç tutulur.
     */
    fun findYesterdayMissedPrayers(
        records: List<PrayerTrackingEntity>,
        alreadyHandledKeys: Set<String>,
        today: LocalDate = LocalDate.now(),
        isBeforeTodayFajr: Boolean = false
    ): MissedPrayerSuggestion? {
        val yesterdayIso = today.minusDays(1).toString()
        val rec = records.firstOrNull { it.dateIso == yesterdayIso } ?: return null
        val missedKeys = buildList {
            if (!rec.fajrDone) add(KazaPrayerEntity.KEY_FAJR)
            if (!rec.dhuhrDone) add(KazaPrayerEntity.KEY_DHUHR)
            if (!rec.asrDone) add(KazaPrayerEntity.KEY_ASR)
            if (!rec.maghribDone) add(KazaPrayerEntity.KEY_MAGHRIB)
            if (!rec.ishaDone && !isBeforeTodayFajr) add(KazaPrayerEntity.KEY_ISHA)
        }.filterNot { key ->
            alreadyHandledKeys.contains(KazaAddedGuardPreferences.composeKey(yesterdayIso, key))
        }
        return if (missedKeys.isNotEmpty()) {
            MissedPrayerSuggestion(dateIso = yesterdayIso, prayerKeys = missedKeys)
        } else {
            null
        }
    }
}

class KazaPrayerRepository(private val dao: KazaPrayerDao) {
    val countsFlow: Flow<Map<String, Int>> = dao.observeAll().map { list ->
        KazaPrayerLogic.normalizeCountsMap(list)
    }

    suspend fun ensureDefaults() = dao.ensureDefaults()
    suspend fun increment(prayerKey: String, delta: Int = 1): Int = dao.incrementPrayer(prayerKey, delta)
    suspend fun decrement(prayerKey: String): Int = dao.decrementPrayer(prayerKey)
    suspend fun setCounts(counts: Map<String, Int>) = dao.setCounts(counts)
    suspend fun addCounts(deltas: Map<String, Int>) = dao.addCounts(deltas)
}

object KazaPromptPreferences {
    private const val PREFS_NAME = "kaza_prompt_prefs"
    private const val KEY_LAST_HANDLED_DATE = "last_handled_prompt_date"

    fun shouldPromptToday(context: Context, todayIso: String = LocalDate.now().toString()): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LAST_HANDLED_DATE, null) != todayIso
    }

    fun markHandledToday(context: Context, todayIso: String = LocalDate.now().toString()) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LAST_HANDLED_DATE, todayIso).apply()
    }
}

/**
 * Aynı tarih + vakit ikilisinin kazaya ikinci kez eklenmesini önleyen kalıcı kayıt deposu.
 */
object KazaAddedGuardPreferences {
    const val PREFS_NAME = "kaza_added_guard_prefs"
    private const val KEY_HANDLED_SET = "handled_date_prayer_keys"

    fun composeKey(dateIso: String, prayerKey: String): String = "$dateIso|$prayerKey"

    fun getHandledKeys(context: Context): Set<String> {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_HANDLED_SET, emptySet())
            ?.toSet()
            .orEmpty()
    }

    fun isAlreadyAdded(context: Context, dateIso: String, prayerKey: String): Boolean {
        return getHandledKeys(context).contains(composeKey(dateIso, prayerKey))
    }

    /**
     * Henüz eklenmemiş vakitleri işaretleyip yalnızca gerçekten yeni olanları döndürür.
     */
    fun claimUnaddedKeys(context: Context, dateIso: String, prayerKeys: List<String>): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_HANDLED_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        val newlyClaimed = mutableListOf<String>()
        prayerKeys.forEach { key ->
            val token = composeKey(dateIso, key)
            if (current.add(token)) {
                newlyClaimed.add(key)
            }
        }
        if (newlyClaimed.isNotEmpty()) {
            // Çok büyümesini önlemek için en son 300 kaydı tut
            val trimmed = if (current.size > 300) current.sorted().takeLast(300).toSet() else current
            prefs.edit().putStringSet(KEY_HANDLED_SET, trimmed).apply()
        }
        return newlyClaimed
    }

    fun markHandled(context: Context, dateIso: String, prayerKeys: List<String>) {
        claimUnaddedKeys(context, dateIso, prayerKeys)
    }
}
