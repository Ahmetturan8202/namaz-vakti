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
 * Kur'an günlük okuma sayacı (SharedPreferences tabanlı):
 * - Gün değiştikçe sayacı otomatik sıfırlar.
 * - KuranViewModel.onPageChanged üzerinden sayfa değiştikçe bugün okunan sayfa sayısını artırır.
 * - Günlük hedef varsayılan olarak 5 sayfadır ve Ayarlar'dan değiştirilebilir.
 */
object QuranReadingTracker {

    const val PREFS_NAME = "quran_prefs"
    const val KEY_DAILY_GOAL = "quran_daily_goal"
    const val KEY_TRACKED_DATE = "quran_daily_tracked_date"
    const val KEY_TRACKED_PAGES_CSV = "quran_daily_tracked_pages"
    const val DEFAULT_DAILY_GOAL = 5
    const val MIN_DAILY_GOAL = 1
    const val MAX_DAILY_GOAL = 100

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
        updatedPages.add(safePage)

        prefs.edit()
            .putString(KEY_TRACKED_DATE, todayIso)
            .putString(KEY_TRACKED_PAGES_CSV, updatedPages.sorted().joinToString(","))
            .apply()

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
