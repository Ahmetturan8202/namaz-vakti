package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

data class HatimSnapshot(
    val config: HatimPlanConfig = HatimPlanConfig(),
    val summary: HatimProgressSummary = HatimLogic.computeSummary(
        config = HatimPlanConfig(),
        totalReadPages = 0,
        pagesReadToday = 0,
        completedHatimCount = 0
    ),
    val canUndo: Boolean = false,
    val lastCompletedJustNow: Boolean = false
)

/**
 * Hatim planı kalıcı deposu (SharedPreferences tabanlı):
 * - Hedef gün (30/60/90/özel) veya günlük sayfa sayısı, başlangıç sayfası
 * - Bugün okunan sayfalar tekilleştirilir (aynı sayfa aynı gün ikinci kez sayılmaz)
 * - QuranReadingTracker üzerinden 20 sn okunan sayfalar otomatik eklenir
 * - Manuel +1 sayfa ve geri al (undo) desteği
 */
object HatimRepository {

    const val PREFS_NAME = "hatim_plan_prefs"
    private const val KEY_ACTIVE = "hatim_active"
    private const val KEY_START_DATE = "hatim_start_date"
    private const val KEY_START_PAGE = "hatim_start_page"
    private const val KEY_DAILY_TARGET = "hatim_daily_target"
    private const val KEY_TARGET_DAYS = "hatim_target_days"
    private const val KEY_REMINDER_ENABLED = "hatim_reminder_enabled"
    private const val KEY_REMINDER_HOUR = "hatim_reminder_hour"
    private const val KEY_REMINDER_MINUTE = "hatim_reminder_minute"
    private const val KEY_TOTAL_READ_PAGES = "hatim_total_read_pages"
    private const val KEY_TODAY_DATE = "hatim_today_date"
    private const val KEY_TODAY_PAGES_CSV = "hatim_today_pages_csv"
    private const val KEY_COMPLETED_COUNT = "hatim_completed_count"
    private const val KEY_UNDO_STACK_CSV = "hatim_undo_stack_csv"

    private const val MANUAL_PAGE_TOKEN_BASE = 10_000

    private val _snapshot = MutableStateFlow(HatimSnapshot())
    val snapshot: StateFlow<HatimSnapshot> = _snapshot.asStateFlow()

    fun refresh(context: Context, today: LocalDate = LocalDate.now()): HatimSnapshot {
        val snap = readSnapshot(context, today)
        _snapshot.value = snap
        return snap
    }

    fun readConfig(context: Context): HatimPlanConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return HatimPlanConfig(
            isActive = prefs.getBoolean(KEY_ACTIVE, false),
            startDateIso = prefs.getString(KEY_START_DATE, LocalDate.now().toString()).orEmpty(),
            startPage = prefs.getInt(KEY_START_PAGE, 1).coerceIn(1, HatimLogic.TOTAL_HATIM_PAGES),
            dailyTargetPages = prefs.getInt(KEY_DAILY_TARGET, 20).coerceIn(1, HatimLogic.TOTAL_HATIM_PAGES),
            targetDays = prefs.getInt(KEY_TARGET_DAYS, 30).coerceIn(1, 3650),
            reminderEnabled = prefs.getBoolean(KEY_REMINDER_ENABLED, false),
            reminderHour = prefs.getInt(KEY_REMINDER_HOUR, 21).coerceIn(0, 23),
            reminderMinute = prefs.getInt(KEY_REMINDER_MINUTE, 0).coerceIn(0, 59)
        )
    }

    fun readSnapshot(
        context: Context,
        today: LocalDate = LocalDate.now(),
        completedJustNow: Boolean = false
    ): HatimSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val config = readConfig(context)
        val todayIso = today.toString()
        val savedDate = prefs.getString(KEY_TODAY_DATE, null)
        val todaySet = if (savedDate == todayIso) {
            parseIntCsv(prefs.getString(KEY_TODAY_PAGES_CSV, "").orEmpty()).toSet()
        } else {
            emptySet()
        }
        val totalRead = prefs.getInt(KEY_TOTAL_READ_PAGES, 0)
            .coerceIn(0, HatimLogic.TOTAL_HATIM_PAGES)
        val completedCount = prefs.getInt(KEY_COMPLETED_COUNT, 0).coerceAtLeast(0)
        val undoStack = if (savedDate == todayIso) {
            parseIntCsv(prefs.getString(KEY_UNDO_STACK_CSV, "").orEmpty())
        } else {
            emptyList()
        }

        val summary = HatimLogic.computeSummary(
            config = config,
            totalReadPages = totalRead,
            pagesReadToday = todaySet.size,
            completedHatimCount = completedCount,
            today = today
        )
        return HatimSnapshot(
            config = config,
            summary = summary,
            canUndo = undoStack.isNotEmpty() && totalRead > 0,
            lastCompletedJustNow = completedJustNow
        )
    }

    fun startPlan(
        context: Context,
        startPage: Int,
        targetDays: Int? = null,
        dailyPages: Int? = null,
        today: LocalDate = LocalDate.now()
    ): HatimSnapshot {
        val safeStart = startPage.coerceIn(1, HatimLogic.TOTAL_HATIM_PAGES)
        val resolvedDaily: Int
        val resolvedDays: Int
        if (dailyPages != null && dailyPages > 0) {
            resolvedDaily = dailyPages.coerceIn(1, HatimLogic.TOTAL_HATIM_PAGES)
            resolvedDays = HatimLogic.targetDaysForDailyPages(safeStart, resolvedDaily)
        } else {
            resolvedDays = (targetDays ?: 30).coerceIn(1, 3650)
            resolvedDaily = HatimLogic.dailyTargetForDays(safeStart, resolvedDays)
        }

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putString(KEY_START_DATE, today.toString())
            .putInt(KEY_START_PAGE, safeStart)
            .putInt(KEY_DAILY_TARGET, resolvedDaily)
            .putInt(KEY_TARGET_DAYS, resolvedDays)
            .putInt(KEY_TOTAL_READ_PAGES, 0)
            .putString(KEY_TODAY_DATE, today.toString())
            .putString(KEY_TODAY_PAGES_CSV, "")
            .putString(KEY_UNDO_STACK_CSV, "")
            .apply()

        val snap = readSnapshot(context, today, completedJustNow = false)
        _snapshot.value = snap
        return snap
    }

    fun updateReminder(
        context: Context,
        enabled: Boolean,
        hour: Int,
        minute: Int
    ): HatimSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_REMINDER_ENABLED, enabled)
            .putInt(KEY_REMINDER_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_REMINDER_MINUTE, minute.coerceIn(0, 59))
            .apply()
        val snap = readSnapshot(context)
        _snapshot.value = snap
        return snap
    }

    /**
     * Kur'an okuyucuda bir sayfada >= 20 sn kalındığında çağrılır.
     * Aynı sayfa aynı gün ikinci kez sayılmaz.
     */
    fun recordPageRead(
        context: Context,
        pageNumber: Int,
        today: LocalDate = LocalDate.now()
    ): HatimSnapshot {
        val appContext = context.applicationContext
        QuranReadingTracker.recordPageChanged(appContext, pageNumber, today)

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val config = readConfig(appContext)
        if (!config.isActive) {
            return refresh(appContext, today)
        }

        val normalizedPage = pageNumber.coerceIn(1, HatimLogic.TOTAL_HATIM_PAGES)
        val todayIso = today.toString()
        val savedDate = prefs.getString(KEY_TODAY_DATE, null)
        val existingSet = if (savedDate == todayIso) {
            parseIntCsv(prefs.getString(KEY_TODAY_PAGES_CSV, "").orEmpty()).toSet()
        } else {
            emptySet()
        }
        val (newSet, added) = HatimLogic.addPageForDay(existingSet, normalizedPage)
        if (!added) {
            return refresh(appContext, today)
        }

        return commitIncrement(
            prefs = prefs,
            config = config,
            todayIso = todayIso,
            newTodaySet = newSet,
            tokenForUndo = normalizedPage,
            previousUndoStack = if (savedDate == todayIso) {
                parseIntCsv(prefs.getString(KEY_UNDO_STACK_CSV, "").orEmpty())
            } else {
                emptyList()
            },
            today = today
        )
    }

    fun addManualPage(context: Context, today: LocalDate = LocalDate.now()): HatimSnapshot {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val config = readConfig(appContext)
        if (!config.isActive) {
            return refresh(appContext, today)
        }

        val todayIso = today.toString()
        val savedDate = prefs.getString(KEY_TODAY_DATE, null)
        val existingSet = if (savedDate == todayIso) {
            parseIntCsv(prefs.getString(KEY_TODAY_PAGES_CSV, "").orEmpty()).toSet()
        } else {
            emptySet()
        }
        val existingUndo = if (savedDate == todayIso) {
            parseIntCsv(prefs.getString(KEY_UNDO_STACK_CSV, "").orEmpty())
        } else {
            emptyList()
        }

        val manualToken = MANUAL_PAGE_TOKEN_BASE + (existingUndo.count { it >= MANUAL_PAGE_TOKEN_BASE } + 1)
        val newSet = existingSet + manualToken
        return commitIncrement(
            prefs = prefs,
            config = config,
            todayIso = todayIso,
            newTodaySet = newSet,
            tokenForUndo = manualToken,
            previousUndoStack = existingUndo,
            today = today
        )
    }

    fun undoLastPage(context: Context, today: LocalDate = LocalDate.now()): HatimSnapshot {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayIso = today.toString()
        val savedDate = prefs.getString(KEY_TODAY_DATE, null)
        if (savedDate != todayIso) return refresh(appContext, today)

        val undoStack = parseIntCsv(prefs.getString(KEY_UNDO_STACK_CSV, "").orEmpty()).toMutableList()
        if (undoStack.isEmpty()) return refresh(appContext, today)

        val lastToken = undoStack.removeAt(undoStack.lastIndex)
        val todaySet = parseIntCsv(prefs.getString(KEY_TODAY_PAGES_CSV, "").orEmpty()).toMutableSet()
        todaySet.remove(lastToken)

        val currentTotal = prefs.getInt(KEY_TOTAL_READ_PAGES, 0)
        val newTotal = (currentTotal - 1).coerceAtLeast(0)

        prefs.edit()
            .putInt(KEY_TOTAL_READ_PAGES, newTotal)
            .putString(KEY_TODAY_PAGES_CSV, todaySet.sorted().joinToString(","))
            .putString(KEY_UNDO_STACK_CSV, undoStack.joinToString(","))
            .apply()

        val snap = readSnapshot(appContext, today, completedJustNow = false)
        _snapshot.value = snap
        return snap
    }

    fun clearCompletionBanner() {
        _snapshot.value = _snapshot.value.copy(lastCompletedJustNow = false)
    }

    private fun commitIncrement(
        prefs: android.content.SharedPreferences,
        config: HatimPlanConfig,
        todayIso: String,
        newTodaySet: Set<Int>,
        tokenForUndo: Int,
        previousUndoStack: List<Int>,
        today: LocalDate
    ): HatimSnapshot {
        val totalPagesInHatim = (HatimLogic.TOTAL_HATIM_PAGES - config.startPage.coerceIn(1, HatimLogic.TOTAL_HATIM_PAGES) + 1)
            .coerceAtLeast(1)
        val prevTotal = prefs.getInt(KEY_TOTAL_READ_PAGES, 0)
        val newTotal = (prevTotal + 1).coerceAtMost(totalPagesInHatim)
        val completedNow = prevTotal < totalPagesInHatim && newTotal >= totalPagesInHatim
        val newCompletedCount = prefs.getInt(KEY_COMPLETED_COUNT, 0) + if (completedNow) 1 else 0
        val newUndoStack = (previousUndoStack + tokenForUndo).takeLast(50)

        prefs.edit()
            .putInt(KEY_TOTAL_READ_PAGES, newTotal)
            .putString(KEY_TODAY_DATE, todayIso)
            .putString(KEY_TODAY_PAGES_CSV, newTodaySet.sorted().joinToString(","))
            .putString(KEY_UNDO_STACK_CSV, newUndoStack.joinToString(","))
            .putInt(KEY_COMPLETED_COUNT, newCompletedCount)
            .apply()

        val snap = HatimSnapshot(
            config = config,
            summary = HatimLogic.computeSummary(
                config = config,
                totalReadPages = newTotal,
                pagesReadToday = newTodaySet.size,
                completedHatimCount = newCompletedCount,
                today = today
            ),
            canUndo = newUndoStack.isNotEmpty(),
            lastCompletedJustNow = completedNow
        )
        _snapshot.value = snap
        return snap
    }

    private fun parseIntCsv(csv: String): List<Int> {
        if (csv.isBlank()) return emptyList()
        return csv.split(",").mapNotNull { it.trim().toIntOrNull() }
    }
}
