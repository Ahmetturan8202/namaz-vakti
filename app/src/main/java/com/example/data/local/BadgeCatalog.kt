package com.example.data.local

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Ödenen kaza namazı sayacını Room şeması değiştirmeden kalıcı tutar.
 */
object KazaStatsPreferences {
    const val PREFS_NAME = "kaza_stats_prefs"
    private const val KEY_TOTAL_PAID = "kaza_paid_total"

    fun incrementPaid(context: Context, delta: Int = 1): Int {
        if (delta <= 0) return getTotalPaid(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = (prefs.getInt(KEY_TOTAL_PAID, 0) + delta).coerceAtLeast(0)
        prefs.edit().putInt(KEY_TOTAL_PAID, updated).apply()
        return updated
    }

    fun getTotalPaid(context: Context): Int =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_TOTAL_PAID, 0)
            .coerceAtLeast(0)
}

/**
 * İncelenen Esmaül Hüsna numaralarını (1..99) kalıcı tutar.
 */
object EsmaulHusnaPreferences {
    const val PREFS_NAME = "esma_viewed_prefs"
    private const val KEY_VIEWED_NUMBERS_CSV = "viewed_esma_numbers_csv"

    fun recordViewed(context: Context, number: Int): Set<Int> {
        if (number !in 1..99) return getViewedNumbers(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = getViewedNumbers(context).toMutableSet()
        if (updated.add(number)) {
            prefs.edit()
                .putString(KEY_VIEWED_NUMBERS_CSV, updated.sorted().joinToString(","))
                .apply()
        }
        return updated
    }

    fun getViewedNumbers(context: Context): Set<Int> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_VIEWED_NUMBERS_CSV, "")
            .orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..99 }
            .toSet()
    }

    fun getViewedCount(context: Context): Int = getViewedNumbers(context).size
}

enum class BadgeCategory(val label: String) {
    PRAYER("Namaz"),
    QURAN("Kur'an"),
    ZIKIR("Zikir ve Esma"),
    KAZA("Kaza")
}

data class BadgeDefinition(
    val id: String,
    val title: String,
    val description: String,
    val category: BadgeCategory,
    val targetValue: Int,
    val icon: ImageVector,
    val unitLabel: String
)

data class BadgeMetrics(
    val longestPrayerStreak: Int = 0,
    val perfectPrayerDaysCount: Int = 0,
    val completedHatimCount: Int = 0,
    val quranPagesReadTotal: Int = 0,
    val totalZikirCount: Int = 0,
    val kazaPaidTotal: Int = 0,
    val esmaViewedCount: Int = 0
)

data class BadgeProgressItem(
    val definition: BadgeDefinition,
    val isUnlocked: Boolean,
    val currentValue: Int,
    val targetValue: Int,
    val progressFraction: Float,
    val statusText: String
)

data class BadgeEvaluationResult(
    val items: List<BadgeProgressItem>,
    val qualifiedIds: Set<String>,
    val newlyUnlockedIds: List<String>
)

data class BadgeSnapshot(
    val items: List<BadgeProgressItem> = emptyList(),
    val unlockedCount: Int = 0,
    val totalCount: Int = BadgeCatalog.allBadges.size,
    val pendingCelebrations: List<BadgeProgressItem> = emptyList()
)

object BadgeCatalog {
    const val ID_FIRST_PERFECT_DAY = "first_perfect_day"
    const val ID_STREAK_7 = "streak_7"
    const val ID_STREAK_30 = "streak_30"
    const val ID_STREAK_100 = "streak_100"
    const val ID_FIRST_HATIM = "first_hatim"
    const val ID_QURAN_100 = "quran_100"
    const val ID_QURAN_500 = "quran_500"
    const val ID_ZIKIR_1000 = "zikir_1000"
    const val ID_ZIKIR_10000 = "zikir_10000"
    const val ID_KAZA_50 = "kaza_50"
    const val ID_ESMA_99 = "esma_99"

    val allBadges: List<BadgeDefinition> = listOf(
        BadgeDefinition(
            id = ID_FIRST_PERFECT_DAY,
            title = "İlk Tam Gün",
            description = "Aynı gün içinde beş vakit namazın tamamını işaretleme",
            category = BadgeCategory.PRAYER,
            targetValue = 1,
            icon = Icons.Outlined.CheckCircle,
            unitLabel = "gün"
        ),
        BadgeDefinition(
            id = ID_STREAK_7,
            title = "7 Günlük Seri",
            description = "Üst üste 7 gün beş vakti düzenli takip etme",
            category = BadgeCategory.PRAYER,
            targetValue = 7,
            icon = Icons.Outlined.LocalFireDepartment,
            unitLabel = "gün"
        ),
        BadgeDefinition(
            id = ID_STREAK_30,
            title = "30 Günlük Seri",
            description = "Bir ay boyunca kesintisiz beş vakit takibi",
            category = BadgeCategory.PRAYER,
            targetValue = 30,
            icon = Icons.Outlined.Verified,
            unitLabel = "gün"
        ),
        BadgeDefinition(
            id = ID_STREAK_100,
            title = "100 Günlük Seri",
            description = "Yüz günlük uzun soluklu namaz takip istikrarı",
            category = BadgeCategory.PRAYER,
            targetValue = 100,
            icon = Icons.Outlined.EmojiEvents,
            unitLabel = "gün"
        ),
        BadgeDefinition(
            id = ID_FIRST_HATIM,
            title = "İlk Hatim",
            description = "Hatim planında tüm sayfaları tamamlayarak bir hatmi bitirme",
            category = BadgeCategory.QURAN,
            targetValue = 1,
            icon = Icons.Outlined.WorkspacePremium,
            unitLabel = "hatim"
        ),
        BadgeDefinition(
            id = ID_QURAN_100,
            title = "100 Sayfa Okuma",
            description = "Kur'an okuyucuda toplam 100 sayfaya ulaşma",
            category = BadgeCategory.QURAN,
            targetValue = 100,
            icon = Icons.Outlined.MenuBook,
            unitLabel = "sayfa"
        ),
        BadgeDefinition(
            id = ID_QURAN_500,
            title = "500 Sayfa Okuma",
            description = "Kur'an okuyucuda toplam 500 sayfaya ulaşma",
            category = BadgeCategory.QURAN,
            targetValue = 500,
            icon = Icons.Outlined.AutoStories,
            unitLabel = "sayfa"
        ),
        BadgeDefinition(
            id = ID_ZIKIR_1000,
            title = "1.000 Zikir",
            description = "Zikirmatik ile toplam 1.000 zikre ulaşma",
            category = BadgeCategory.ZIKIR,
            targetValue = 1000,
            icon = Icons.Outlined.TouchApp,
            unitLabel = "zikir"
        ),
        BadgeDefinition(
            id = ID_ZIKIR_10000,
            title = "10.000 Zikir",
            description = "Zikirmatik ile toplam 10.000 zikre ulaşma",
            category = BadgeCategory.ZIKIR,
            targetValue = 10000,
            icon = Icons.Outlined.AutoAwesome,
            unitLabel = "zikir"
        ),
        BadgeDefinition(
            id = ID_KAZA_50,
            title = "50 Kaza Ödendi",
            description = "Kaza namazları defterinden 50 vakit eksiltme",
            category = BadgeCategory.KAZA,
            targetValue = 50,
            icon = Icons.Outlined.History,
            unitLabel = "vakit"
        ),
        BadgeDefinition(
            id = ID_ESMA_99,
            title = "99 Esma Keşfedildi",
            description = "Esmaül Hüsna bölümünde Allah'ın 99 güzel ismini inceleme",
            category = BadgeCategory.ZIKIR,
            targetValue = 99,
            icon = Icons.Outlined.Explore,
            unitLabel = "isim"
        )
    )
}

object BadgeLogic {

    fun currentMetricValue(id: String, metrics: BadgeMetrics): Int = when (id) {
        BadgeCatalog.ID_FIRST_PERFECT_DAY -> metrics.perfectPrayerDaysCount
        BadgeCatalog.ID_STREAK_7 -> metrics.longestPrayerStreak
        BadgeCatalog.ID_STREAK_30 -> metrics.longestPrayerStreak
        BadgeCatalog.ID_STREAK_100 -> metrics.longestPrayerStreak
        BadgeCatalog.ID_FIRST_HATIM -> metrics.completedHatimCount
        BadgeCatalog.ID_QURAN_100 -> metrics.quranPagesReadTotal
        BadgeCatalog.ID_QURAN_500 -> metrics.quranPagesReadTotal
        BadgeCatalog.ID_ZIKIR_1000 -> metrics.totalZikirCount
        BadgeCatalog.ID_ZIKIR_10000 -> metrics.totalZikirCount
        BadgeCatalog.ID_KAZA_50 -> metrics.kazaPaidTotal
        BadgeCatalog.ID_ESMA_99 -> metrics.esmaViewedCount
        else -> 0
    }.coerceAtLeast(0)

    fun evaluate(
        metrics: BadgeMetrics,
        previouslyUnlockedIds: Set<String> = emptySet()
    ): BadgeEvaluationResult {
        val qualified = LinkedHashSet<String>()
        val items = BadgeCatalog.allBadges.map { def ->
            val current = currentMetricValue(def.id, metrics)
            val meetsNow = current >= def.targetValue
            val unlocked = meetsNow || (def.id in previouslyUnlockedIds)
            if (unlocked) {
                qualified.add(def.id)
            }
            val displayValue = if (unlocked) maxOf(current, def.targetValue) else current
            val fraction = (displayValue.toFloat() / def.targetValue.coerceAtLeast(1)).coerceIn(0f, 1f)
            val statusText = when {
                unlocked -> "Kazanıldı"
                current == 0 -> "Henüz başlanmadı"
                else -> "$current / ${def.targetValue} ${def.unitLabel}"
            }
            BadgeProgressItem(
                definition = def,
                isUnlocked = unlocked,
                currentValue = displayValue,
                targetValue = def.targetValue,
                progressFraction = fraction,
                statusText = statusText
            )
        }
        val newlyUnlocked = qualified.filter { it !in previouslyUnlockedIds }
        return BadgeEvaluationResult(
            items = items,
            qualifiedIds = qualified,
            newlyUnlockedIds = newlyUnlocked
        )
    }

    fun formatBatchCelebrationTitle(newlyUnlocked: List<BadgeProgressItem>): String {
        return when (newlyUnlocked.size) {
            0 -> ""
            1 -> "Yeni rozet kazanıldı"
            else -> "${newlyUnlocked.size} rozet birden kazanıldı"
        }
    }

    fun formatBatchCelebrationMessage(newlyUnlocked: List<BadgeProgressItem>): String {
        return when {
            newlyUnlocked.isEmpty() -> ""
            newlyUnlocked.size == 1 ->
                "${newlyUnlocked.first().definition.title} rozetine ulaştınız. İstikrarlı adımlarınız hayırlara vesile olsun."
            else -> {
                val names = newlyUnlocked.joinToString(", ") { it.definition.title }
                "Kayıtlı verilerinizle şu rozetler açıldı: $names."
            }
        }
    }
}

object BadgeManager {
    const val PREFS_NAME = "badges_prefs"
    private const val KEY_UNLOCKED_IDS_CSV = "unlocked_badge_ids_csv"
    private const val KEY_PENDING_CELEBRATION_CSV = "pending_celebration_ids_csv"

    private val _snapshot = MutableStateFlow(BadgeSnapshot())
    val snapshot: StateFlow<BadgeSnapshot> = _snapshot.asStateFlow()

    suspend fun syncAndEvaluate(context: Context): BadgeSnapshot = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstance(appContext)
        val records = runCatching { db.prayerTrackingDao().getRecentDaysDirect(3650) }
            .getOrDefault(emptyList())
        val dhikr = runCatching { db.dhikrDao().getDhikr(1) }.getOrNull()
        val hatimSnap = runCatching { HatimRepository.readSnapshot(appContext) }.getOrNull()
        val trackerQuranTotal = QuranReadingTracker.getTotalPagesRead(appContext)
        val hatimFloorPages = ((hatimSnap?.summary?.completedHatimCount ?: 0) * HatimLogic.TOTAL_HATIM_PAGES) +
            (hatimSnap?.summary?.pagesReadTotal ?: 0)
        val zikirDailySum = ZikirDailyTracker.readDailyCounts(appContext).values.sum()

        val metrics = BadgeMetrics(
            longestPrayerStreak = PrayerStatsLogic.calculateLongestStreak(records),
            perfectPrayerDaysCount = records.count { it.isAllCompleted() },
            completedHatimCount = hatimSnap?.summary?.completedHatimCount ?: 0,
            quranPagesReadTotal = maxOf(trackerQuranTotal, hatimFloorPages),
            totalZikirCount = maxOf((dhikr?.totalCount ?: 0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), zikirDailySum),
            kazaPaidTotal = KazaStatsPreferences.getTotalPaid(appContext),
            esmaViewedCount = EsmaulHusnaPreferences.getViewedCount(appContext)
        )
        evaluateAndPersist(appContext, metrics)
    }

    fun evaluateAndPersist(context: Context, metrics: BadgeMetrics): BadgeSnapshot {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousUnlocked = parseCsv(prefs.getString(KEY_UNLOCKED_IDS_CSV, "").orEmpty()).toSet()
        val existingPending = parseCsv(prefs.getString(KEY_PENDING_CELEBRATION_CSV, "").orEmpty())

        val result = BadgeLogic.evaluate(metrics, previousUnlocked)
        val mergedPending = (existingPending + result.newlyUnlockedIds).distinct()

        if (result.newlyUnlockedIds.isNotEmpty()) {
            prefs.edit()
                .putString(KEY_UNLOCKED_IDS_CSV, result.qualifiedIds.joinToString(","))
                .putString(KEY_PENDING_CELEBRATION_CSV, mergedPending.joinToString(","))
                .apply()
        }

        val itemById = result.items.associateBy { it.definition.id }
        val pendingItems = mergedPending.mapNotNull { itemById[it] }
        val snap = BadgeSnapshot(
            items = result.items,
            unlockedCount = result.items.count { it.isUnlocked },
            totalCount = result.items.size,
            pendingCelebrations = pendingItems
        )
        _snapshot.value = snap
        return snap
    }

    fun markCelebrationSeen(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_PENDING_CELEBRATION_CSV).apply()
        _snapshot.value = _snapshot.value.copy(pendingCelebrations = emptyList())
    }

    fun getUnlockedIds(context: Context): Set<String> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_UNLOCKED_IDS_CSV, "")
            .orEmpty()
        return parseCsv(raw).toSet()
    }

    private fun parseCsv(csv: String): List<String> {
        if (csv.isBlank()) return emptyList()
        return csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }
}
