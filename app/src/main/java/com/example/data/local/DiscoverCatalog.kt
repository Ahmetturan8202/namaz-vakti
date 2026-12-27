package com.example.data.local

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.ui.graphics.vector.ImageVector

enum class DiscoverCategory(val title: String) {
    QURAN("Kur'an"),
    PRAYER("Namaz"),
    TIME("Zaman"),
    OTHER("Diğer")
}

enum class DiscoverTarget {
    QURAN_READER,
    QURAN_AUDIO,
    QURAN_MEAL,
    HATIM_PLAN,
    QURAN_DUAS,
    PRAYER_STATS,
    KAZA_NAMAZI,
    TESBIHAT,
    QIBLA,
    RELIGIOUS_DAYS,
    IMSAKIYE,
    ESMAUL_HUSNA,
    ZIKIRMATIK,
    WIDGET_GUIDE,
    DAY_TIMELINE,
    EXTRA_CITIES,
    BADGES,
    WEEKLY_SUMMARY
}

data class DiscoverItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: DiscoverCategory,
    val target: DiscoverTarget,
    val icon: ImageVector
)

data class DiscoverGroup(
    val category: DiscoverCategory,
    val items: List<DiscoverItem>
)

object DiscoverCatalog {

    val items: List<DiscoverItem> = listOf(
        // Kur'an
        DiscoverItem(
            id = "quran_reader",
            title = "Kur'an-ı Kerim",
            subtitle = "Mushaf ve metin okuyucu",
            category = DiscoverCategory.QURAN,
            target = DiscoverTarget.QURAN_READER,
            icon = Icons.Outlined.MenuBook
        ),
        DiscoverItem(
            id = "quran_audio",
            title = "Kur'an Dinle",
            subtitle = "Ayet ayet sesli tilavet",
            category = DiscoverCategory.QURAN,
            target = DiscoverTarget.QURAN_AUDIO,
            icon = Icons.Outlined.Headphones
        ),
        DiscoverItem(
            id = "quran_meal",
            title = "Meal",
            subtitle = "Diyanet meali ve arama",
            category = DiscoverCategory.QURAN,
            target = DiscoverTarget.QURAN_MEAL,
            icon = Icons.Outlined.AutoStories
        ),
        DiscoverItem(
            id = "hatim_plan",
            title = "Hatim Planı",
            subtitle = "Günlük hedef ve takip",
            category = DiscoverCategory.QURAN,
            target = DiscoverTarget.HATIM_PLAN,
            icon = Icons.Outlined.Checklist
        ),
        DiscoverItem(
            id = "quran_duas",
            title = "Kur'an'dan Dualar",
            subtitle = "Konularına göre ayet duaları",
            category = DiscoverCategory.QURAN,
            target = DiscoverTarget.QURAN_DUAS,
            icon = Icons.Outlined.VolunteerActivism
        ),

        // Namaz
        DiscoverItem(
            id = "prayer_stats",
            title = "Namaz Takibi",
            subtitle = "Günlük kayıt ve istatistik",
            category = DiscoverCategory.PRAYER,
            target = DiscoverTarget.PRAYER_STATS,
            icon = Icons.Outlined.Schedule
        ),
        DiscoverItem(
            id = "kaza_namazi",
            title = "Kaza Namazları",
            subtitle = "Borç takibi ve sayacı",
            category = DiscoverCategory.PRAYER,
            target = DiscoverTarget.KAZA_NAMAZI,
            icon = Icons.Outlined.History
        ),
        DiscoverItem(
            id = "tesbihat",
            title = "Tesbihat",
            subtitle = "Namaz sonrası tesbihat",
            category = DiscoverCategory.PRAYER,
            target = DiscoverTarget.TESBIHAT,
            icon = Icons.Outlined.Spa
        ),
        DiscoverItem(
            id = "qibla",
            title = "Kıble",
            subtitle = "Canlı kıble pusulası",
            category = DiscoverCategory.PRAYER,
            target = DiscoverTarget.QIBLA,
            icon = Icons.Outlined.Explore
        ),

        // Zaman
        DiscoverItem(
            id = "religious_days",
            title = "Dini Günler",
            subtitle = "Kandil ve bayram takvimi",
            category = DiscoverCategory.TIME,
            target = DiscoverTarget.RELIGIOUS_DAYS,
            icon = Icons.Outlined.CalendarMonth
        ),
        DiscoverItem(
            id = "imsakiye",
            title = "İmsakiye",
            subtitle = "Aylık vakit çizelgesi",
            category = DiscoverCategory.TIME,
            target = DiscoverTarget.IMSAKIYE,
            icon = Icons.Outlined.FormatQuote
        ),
        DiscoverItem(
            id = "day_timeline",
            title = "Günün Zaman Çizelgesi",
            subtitle = "İşrak, kerahat ve teheccüd yayı",
            category = DiscoverCategory.TIME,
            target = DiscoverTarget.DAY_TIMELINE,
            icon = Icons.Outlined.WbTwilight
        ),
        DiscoverItem(
            id = "extra_cities",
            title = "Başka Şehirler",
            subtitle = "En fazla 5 ek şehir vakti",
            category = DiscoverCategory.TIME,
            target = DiscoverTarget.EXTRA_CITIES,
            icon = Icons.Outlined.Public
        ),

        // Diğer
        DiscoverItem(
            id = "esmaul_husna",
            title = "Esmaül Hüsna",
            subtitle = "99 isim ve anlamları",
            category = DiscoverCategory.OTHER,
            target = DiscoverTarget.ESMAUL_HUSNA,
            icon = Icons.Outlined.WorkspacePremium
        ),
        DiscoverItem(
            id = "zikirmatik",
            title = "Zikirmatik",
            subtitle = "Akıllı zikir sayacı",
            category = DiscoverCategory.OTHER,
            target = DiscoverTarget.ZIKIRMATIK,
            icon = Icons.Outlined.TouchApp
        ),
        DiscoverItem(
            id = "weekly_summary",
            title = "Haftalık Özet",
            subtitle = "7 günlük ve önceki hafta kıyası",
            category = DiscoverCategory.OTHER,
            target = DiscoverTarget.WEEKLY_SUMMARY,
            icon = Icons.Outlined.Assessment
        ),
        DiscoverItem(
            id = "badges",
            title = "Rozetler",
            subtitle = "İbadet ve okuma kilometre taşları",
            category = DiscoverCategory.OTHER,
            target = DiscoverTarget.BADGES,
            icon = Icons.Outlined.EmojiEvents
        ),
        DiscoverItem(
            id = "widget_guide",
            title = "Widget Rehberi",
            subtitle = "Ana ekran kartları kurulumu",
            category = DiscoverCategory.OTHER,
            target = DiscoverTarget.WIDGET_GUIDE,
            icon = Icons.Outlined.Widgets
        )
    )

    fun groupedItems(query: String = ""): List<DiscoverGroup> {
        val normalizedQuery = QuranMealTextUtils.normalizeForSearch(query)
        val filtered = if (normalizedQuery.isBlank()) {
            items
        } else {
            items.filter { item ->
                QuranMealTextUtils.normalizeForSearch(item.title).contains(normalizedQuery)
            }
        }
        return DiscoverCategory.entries.mapNotNull { category ->
            val groupItems = filtered.filter { it.category == category }
            if (groupItems.isEmpty()) null else DiscoverGroup(category, groupItems)
        }
    }
}
