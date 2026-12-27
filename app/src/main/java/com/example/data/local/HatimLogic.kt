package com.example.data.local

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

enum class HatimScheduleStatus {
    AHEAD,
    ON_TRACK,
    BEHIND,
    COMPLETED
}

data class HatimPlanConfig(
    val isActive: Boolean = false,
    val startDateIso: String = "",
    val startPage: Int = 1,
    val dailyTargetPages: Int = 20,
    val targetDays: Int = 30,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 21,
    val reminderMinute: Int = 0
)

data class HatimProgressSummary(
    val isActive: Boolean,
    val totalPagesInHatim: Int,
    val pagesReadTotal: Int,
    val remainingPages: Int,
    val pagesReadToday: Int,
    val dailyTargetPages: Int,
    val progressFraction: Float,
    val expectedPagesByToday: Int,
    val deltaPages: Int,
    val status: HatimScheduleStatus,
    val estimatedFinishDate: LocalDate,
    val completedHatimCount: Int
)

object HatimLogic {

    const val TOTAL_HATIM_PAGES = 604
    const val READ_PAGE_STAY_MILLIS = 20_000L

    /**
     * Sayfa okuma sayacını yalnızca ekran/uygulama aktifken (Lifecycle.State.RESUMED) çalıştırır.
     * Arka plana alınırsa veya ekran kapanırsa sayaç iptal edilip sıfırlanır.
     */
    suspend fun awaitActiveResumedRead(
        lifecycle: Lifecycle,
        requiredMillis: Long = READ_PAGE_STAY_MILLIS,
        onCompleted: suspend () -> Unit
    ) {
        var recorded = false
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!recorded) {
                delay(requiredMillis)
                recorded = true
                onCompleted()
            }
        }
    }

    fun dailyTargetForDays(startPage: Int, targetDays: Int): Int {
        val safeStart = startPage.coerceIn(1, TOTAL_HATIM_PAGES)
        val safeDays = targetDays.coerceIn(1, 3650)
        val remaining = (TOTAL_HATIM_PAGES - safeStart + 1).coerceAtLeast(1)
        return ceil(remaining.toDouble() / safeDays.toDouble()).toInt().coerceAtLeast(1)
    }

    fun targetDaysForDailyPages(startPage: Int, dailyPages: Int): Int {
        val safeStart = startPage.coerceIn(1, TOTAL_HATIM_PAGES)
        val safeDaily = dailyPages.coerceIn(1, TOTAL_HATIM_PAGES)
        val remaining = (TOTAL_HATIM_PAGES - safeStart + 1).coerceAtLeast(1)
        return ceil(remaining.toDouble() / safeDaily.toDouble()).toInt().coerceAtLeast(1)
    }

    fun computeSummary(
        config: HatimPlanConfig,
        totalReadPages: Int,
        pagesReadToday: Int,
        completedHatimCount: Int,
        today: LocalDate = LocalDate.now()
    ): HatimProgressSummary {
        val safeStart = config.startPage.coerceIn(1, TOTAL_HATIM_PAGES)
        val totalPagesInHatim = (TOTAL_HATIM_PAGES - safeStart + 1).coerceAtLeast(1)
        val clampedRead = totalReadPages.coerceIn(0, totalPagesInHatim)
        val remaining = (totalPagesInHatim - clampedRead).coerceAtLeast(0)
        val dailyTarget = config.dailyTargetPages.coerceIn(1, TOTAL_HATIM_PAGES)

        val startDate = runCatching { LocalDate.parse(config.startDateIso) }.getOrElse { today }
        val daysElapsed = (ChronoUnit.DAYS.between(startDate, today).toInt() + 1).coerceAtLeast(1)
        val expectedByToday = (daysElapsed * dailyTarget).coerceAtMost(totalPagesInHatim)
        val delta = clampedRead - expectedByToday

        val status = when {
            remaining == 0 -> HatimScheduleStatus.COMPLETED
            delta > 0 -> HatimScheduleStatus.AHEAD
            delta < 0 -> HatimScheduleStatus.BEHIND
            else -> HatimScheduleStatus.ON_TRACK
        }

        val estimatedFinishDate = if (remaining == 0) {
            today
        } else {
            val remainingDaysIncludingToday = if (pagesReadToday >= dailyTarget) {
                ceil(remaining.toDouble() / dailyTarget.toDouble()).toLong()
            } else {
                val neededToday = (dailyTarget - pagesReadToday).coerceAtLeast(0)
                if (remaining <= neededToday) {
                    0L
                } else {
                    ceil((remaining - neededToday).toDouble() / dailyTarget.toDouble()).toLong()
                }
            }
            today.plusDays(remainingDaysIncludingToday.coerceAtLeast(0L))
        }

        val progressFraction = (clampedRead.toFloat() / totalPagesInHatim.toFloat()).coerceIn(0f, 1f)

        return HatimProgressSummary(
            isActive = config.isActive,
            totalPagesInHatim = totalPagesInHatim,
            pagesReadTotal = clampedRead,
            remainingPages = remaining,
            pagesReadToday = pagesReadToday.coerceAtLeast(0),
            dailyTargetPages = dailyTarget,
            progressFraction = progressFraction,
            expectedPagesByToday = expectedByToday,
            deltaPages = delta,
            status = status,
            estimatedFinishDate = estimatedFinishDate,
            completedHatimCount = completedHatimCount.coerceAtLeast(0)
        )
    }

    /**
     * Aynı sayfanın aynı gün ikinci kez sayılmasını engelleyen ekleme işlemi.
     * Döndürülen Pair: (yeni toplam okunan set, eklendi mi?)
     */
    fun addPageForDay(
        existingPagesForToday: Set<Int>,
        pageNumber: Int
    ): Pair<Set<Int>, Boolean> {
        val safePage = pageNumber.coerceIn(1, TOTAL_HATIM_PAGES)
        if (safePage in existingPagesForToday) {
            return existingPagesForToday to false
        }
        return (existingPagesForToday + safePage) to true
    }

    fun formatStatusLabel(summary: HatimProgressSummary): String {
        return when (summary.status) {
            HatimScheduleStatus.COMPLETED -> "Hatim tamamlandı"
            HatimScheduleStatus.AHEAD -> "${summary.deltaPages} sayfa ileridesiniz"
            HatimScheduleStatus.BEHIND -> "${-summary.deltaPages} sayfa geridesiniz"
            HatimScheduleStatus.ON_TRACK -> "Planla uyumlu gidiyorsunuz"
        }
    }
}
