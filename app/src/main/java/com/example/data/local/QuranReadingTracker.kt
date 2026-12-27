package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

data class QuranDailyProgress(
    val dateIso: String = "",
    val pagesReadToday: Int = 0,
    val dailyGoal: Int = QuranReadingTracker.DEFAULT_DAILY_GOAL
)

/**
 * Kur'an günlük ve toplam okuma sayacı (SharedPreferences tabanlı):
 * - Gün değiştikçe bugünkü sayacı sıfırlar, geçmiş günlük sayıları ise saklar (Haftalık Özet ve Rozetler için).
 * - KuranViewModel.onPageChanged üzerinden yeni sayfa açıldıkça hem bugünkü hem toplam sayacı artırır.
 */
object QuranReadingTracker {

    const val PREFS_NAME = "quran_prefs"
    const val KEY_DAILY_GOAL = "quran_daily_goal"
    const val KEY_TRACKED_DATE = "quran_daily_tracked_date"
    const val KEY_TRACKED_PAGES_CSV = "quran_daily_tracked_pages"
    const val KEY_DAILY_COUNTS_MAP = "quran_daily_counts_map"
    const val KEY_TOTAL_PAGES_READ = "quran_total_pages_read"
    const val DEFAULT_DAILY_GOAL = 5
    const val MIN_DAILY_GOAL = 1
    const val MAX_DAILY_GOAL = 100
    private const val MAX_RETAINED_DAYS = 400

    private val _progress = MutableStateFlow(QuranDailyProgress())
    val progress: StateFlow<QuranDailyProgress> = _progress.asStateFlow()

    fun refresh(context: Context, today: LocalDate = LocalDate.now()): QuranDailyProgress {
        val state = readProgress(context, today)
        _progress.value = state
        return state
    }

    fun readProgress(context: Context, today: LocalDate = LocalDate.now()): QuranDailyProgress {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayIso = today.toString()
        val goal = prefs.getInt(KEY_DAILY_GOAL, DEFAULT_DAILY_GOAL)
            .coerceIn(MIN_DAILY_GOAL, MAX_DAILY_GOAL)
        val savedDate = prefs.getString(KEY_TRACKED_DATE, null)
        val pagesCount = if (savedDate == todayIso) {
            parsePagesCsv(prefs.getString(KEY_TRACKED_PAGES_CSV, "").orEmpty()).size
        } else {
            0
        }
        return QuranDailyProgress(
            dateIso = todayIso,
            pagesReadToday = pagesCount,
            dailyGoal = goal
        )
    }

    fun recordPageChanged(
        context: Context,
        newPage: Int,
        today: LocalDate = LocalDate.now()
    ): QuranDailyProgress {
        val safePage = QuranPdfPageMapper.normalizeSavedPage(newPage)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayIso = today.toString()
        val savedDate = prefs.getString(KEY_TRACKED_DATE, null)

        val updatedPages = if (savedDate == todayIso) {
            parsePagesCsv(prefs.getString(KEY_TRACKED_PAGES_CSV, "").orEmpty()).toMutableSet()
        } else {
            mutableSetOf()
        }
        val addedNewPage = updatedPages.add(safePage)

        val editor = prefs.edit()
            .putString(KEY_TRACKED_DATE, todayIso)
            .putString(KEY_TRACKED_PAGES_CSV, updatedPages.sorted().joinToString(","))

        val dailyMap = ZikirDailyTracker.parseDailyMap(prefs.getString(KEY_DAILY_COUNTS_MAP, null)).toMutableMap()
        val currentMapValue = dailyMap[todayIso] ?: 0
        if (updatedPages.size > currentMapValue || !dailyMap.containsKey(todayIso)) {
            dailyMap[todayIso] = updatedPages.size
        }
        val cutoff = today.minusDays(MAX_RETAINED_DAYS.toLong()).toString()
        val trimmedMap = if (dailyMap.size > MAX_RETAINED_DAYS) {
            dailyMap.filterKeys { it >= cutoff }
        } else {
            dailyMap
        }
        editor.putString(KEY_DAILY_COUNTS_MAP, ZikirDailyTracker.serializeDailyMap(trimmedMap))

        if (addedNewPage) {
            val prevTotal = prefs.getInt(KEY_TOTAL_PAGES_READ, 0).coerceAtLeast(0)
            editor.putInt(KEY_TOTAL_PAGES_READ, prevTotal + 1)
        }
        editor.apply()

        val goal = prefs.getInt(KEY_DAILY_GOAL, DEFAULT_DAILY_GOAL)
            .coerceIn(MIN_DAILY_GOAL, MAX_DAILY_GOAL)
        val result = QuranDailyProgress(
            dateIso = todayIso,
            pagesReadToday = updatedPages.size,
            dailyGoal = goal
        )
        _progress.value = result
        return result
    }

    fun getTotalPagesRead(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedTotal = prefs.getInt(KEY_TOTAL_PAGES_READ, 0).coerceAtLeast(0)
        val todayCount = parsePagesCsv(prefs.getString(KEY_TRACKED_PAGES_CSV, "").orEmpty()).size
        val mapSum = ZikirDailyTracker.parseDailyMap(prefs.getString(KEY_DAILY_COUNTS_MAP, null)).values.sum()
        return maxOf(storedTotal, mapSum, todayCount)
    }

    fun readDailyMap(
        context: Context,
        today: LocalDate = LocalDate.now()
    ): Map<String, Int> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val map = ZikirDailyTracker.parseDailyMap(prefs.getString(KEY_DAILY_COUNTS_MAP, null)).toMutableMap()
        val savedDate = prefs.getString(KEY_TRACKED_DATE, null)
        if (!savedDate.isNullOrBlank()) {
            val csvCount = parsePagesCsv(prefs.getString(KEY_TRACKED_PAGES_CSV, "").orEmpty()).size
            val existing = map[savedDate] ?: 0
            if (csvCount > existing) {
                map[savedDate] = csvCount
            }
        }
        return map
    }

    fun getPagesCountInRange(
        context: Context,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
        today: LocalDate = LocalDate.now()
    ): Int {
        val map = readDailyMap(context, today)
        var sum = 0
        var cursor = startInclusive
        while (!cursor.isAfter(endInclusive) && !cursor.isAfter(today.plusDays(1))) {
            sum += map[cursor.toString()] ?: 0
            cursor = cursor.plusDays(1)
        }
        return sum
    }

    fun setDailyGoal(
        context: Context,
        goal: Int,
        today: LocalDate = LocalDate.now()
    ): QuranDailyProgress {
        val clamped = goal.coerceIn(MIN_DAILY_GOAL, MAX_DAILY_GOAL)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_DAILY_GOAL, clamped).apply()
        val updated = readProgress(context, today)
        _progress.value = updated
        return updated
    }

    private fun parsePagesCsv(csv: String): Set<Int> {
        if (csv.isBlank()) return emptySet()
        return csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
    }
}
