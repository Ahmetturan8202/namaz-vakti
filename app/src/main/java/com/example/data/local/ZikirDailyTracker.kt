package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * Günlük zikir sayısını `zikirmatik_prefs` içinde tarih bazlı (YYYY-MM-DD:sayı) tutar.
 * Room şema sürümünü değiştirmeden hem Ana Ekran "Bugün" kartı hem Haftalık Özet için veri sağlar.
 */
object ZikirDailyTracker {

    const val PREFS_NAME = "zikirmatik_prefs"
    private const val KEY_DAILY_COUNTS_MAP = "zikir_daily_counts_map"
    private const val MAX_RETAINED_DAYS = 400

    private val _todayCount = MutableStateFlow(0)
    val todayCount: StateFlow<Int> = _todayCount.asStateFlow()

    fun refresh(context: Context, today: LocalDate = LocalDate.now()): Int {
        val count = getCountForDate(context, today)
        _todayCount.value = count
        return count
    }

    fun getCountForDate(context: Context, date: LocalDate = LocalDate.now()): Int {
        return readDailyCounts(context)[date.toString()] ?: 0
    }

    fun recordIncrement(
        context: Context,
        delta: Int = 1,
        today: LocalDate = LocalDate.now()
    ): Int {
        if (delta <= 0) return getCountForDate(context, today)
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayIso = today.toString()
        val updated = parseDailyMap(prefs.getString(KEY_DAILY_COUNTS_MAP, null)).toMutableMap()
        val newValue = (updated[todayIso] ?: 0) + delta
        updated[todayIso] = newValue
        val trimmed = trimToRecentDays(updated, today)
        prefs.edit().putString(KEY_DAILY_COUNTS_MAP, serializeDailyMap(trimmed)).apply()
        _todayCount.value = newValue
        return newValue
    }

    fun getCountInRange(
        context: Context,
        startInclusive: LocalDate,
        endInclusive: LocalDate
    ): Int {
        val map = readDailyCounts(context)
        var sum = 0
        var cursor = startInclusive
        while (!cursor.isAfter(endInclusive)) {
            sum += map[cursor.toString()] ?: 0
            cursor = cursor.plusDays(1)
        }
        return sum
    }

    fun readDailyCounts(context: Context): Map<String, Int> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return parseDailyMap(prefs.getString(KEY_DAILY_COUNTS_MAP, null))
    }

    internal fun parseDailyMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, Int>()
        raw.split(",").forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                val dateKey = parts[0].trim()
                val count = parts[1].trim().toIntOrNull()
                if (dateKey.length == 10 && count != null && count >= 0) {
                    out[dateKey] = count
                }
            }
        }
        return out
    }

    internal fun serializeDailyMap(map: Map<String, Int>): String {
        return map.entries
            .sortedBy { it.key }
            .joinToString(",") { "${it.key}:${it.value}" }
    }

    private fun trimToRecentDays(map: Map<String, Int>, referenceDate: LocalDate): Map<String, Int> {
        if (map.size <= MAX_RETAINED_DAYS) return map
        val cutoff = referenceDate.minusDays(MAX_RETAINED_DAYS.toLong()).toString()
        return map.filterKeys { it >= cutoff }
    }
}
