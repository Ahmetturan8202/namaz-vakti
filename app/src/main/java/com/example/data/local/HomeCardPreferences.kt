package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HomeCardId(
    val key: String,
    val title: String,
    val isFullWidth: Boolean
) {
    NEXT_PRAYER("next_prayer", "Sıradaki Vakit", true),
    TODAY_SUMMARY("today_summary", "Bugün", true),
    PRAYER_TRACKING("prayer_tracking", "Namaz Takibi", true),
    QURAN("quran", "Kur'an-ı Kerim", false),
    RELIGIOUS_DAYS("religious_days", "Dini Günler", false),
    QIBLA("qibla", "Kıble Pusulası", false),
    ZIKIR("zikir", "Zikirmatik", false),
    DAILY_VERSE("daily_verse", "Günün Ayeti", true),
    ESMAUL_HUSNA("esmaul_husna", "Günün Esması", true),
    DAY_TIMELINE("day_timeline", "Günün Zaman Çizelgesi", true),
    MOSQUE_MODE("mosque_mode", "Cami Modu", true);

    companion object {
        val DEFAULT_ORDER: List<HomeCardId> = listOf(
            NEXT_PRAYER,
            TODAY_SUMMARY,
            PRAYER_TRACKING,
            QURAN,
            RELIGIOUS_DAYS,
            QIBLA,
            ZIKIR,
            DAILY_VERSE,
            ESMAUL_HUSNA,
            DAY_TIMELINE,
            MOSQUE_MODE
        )

        val DEFAULT_HIDDEN: Set<HomeCardId> = setOf(ESMAUL_HUSNA, DAY_TIMELINE)

        fun fromKey(key: String): HomeCardId? = entries.firstOrNull { it.key == key }
    }
}

data class HomeCardsConfig(
    val order: List<HomeCardId> = HomeCardId.DEFAULT_ORDER,
    val hiddenIds: Set<HomeCardId> = HomeCardId.DEFAULT_HIDDEN
) {
    fun visibleOrderedCards(): List<HomeCardId> = order.filter { it !in hiddenIds }
    fun isVisible(id: HomeCardId): Boolean = id !in hiddenIds
}

object HomeCardPreferences {

    private const val PREFS_NAME = "home_cards_prefs"
    private const val KEY_ORDER = "card_order_csv"
    private const val KEY_HIDDEN = "card_hidden_csv"
    private const val KEY_TIMELINE_SEEDED = "timeline_card_opt_in_seeded"

    private val _config = MutableStateFlow(HomeCardsConfig())
    val config: StateFlow<HomeCardsConfig> = _config.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                _config.value = readConfig(context)
                initialized = true
            }
        }
    }

    fun readConfig(context: Context): HomeCardsConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawOrder = prefs.getString(KEY_ORDER, null)
        val rawHidden = prefs.getString(KEY_HIDDEN, null)
        val parsedHidden = parseHidden(rawHidden).toMutableSet()
        // Mevcut kullanıcılarda kayıtlı gizli listesini bozmadan yeni isteğe bağlı kartları bir kez varsayılan gizli yap
        val editor = prefs.edit()
        var dirty = false
        if (!prefs.getBoolean(KEY_TIMELINE_SEEDED, false)) {
            if (rawHidden != null) {
                parsedHidden.add(HomeCardId.DAY_TIMELINE)
                dirty = true
            }
            editor.putBoolean(KEY_TIMELINE_SEEDED, true)
            dirty = true
        }
        if (dirty) {
            if (rawHidden != null) {
                editor.putString(KEY_HIDDEN, parsedHidden.joinToString(",") { it.key })
            }
            editor.apply()
        }
        return HomeCardsConfig(
            order = parseOrder(rawOrder),
            hiddenIds = parsedHidden
        )
    }

    fun setOrder(context: Context, newOrder: List<HomeCardId>) {
        val normalized = normalizeOrder(newOrder)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_ORDER, normalized.joinToString(",") { it.key })
            .apply()
        _config.value = _config.value.copy(order = normalized)
        initialized = true
    }

    fun setCardVisible(context: Context, id: HomeCardId, visible: Boolean) {
        ensureInitialized(context)
        val currentHidden = _config.value.hiddenIds.toMutableSet()
        if (visible) currentHidden.remove(id) else currentHidden.add(id)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_HIDDEN, currentHidden.joinToString(",") { it.key })
            .apply()
        _config.value = _config.value.copy(hiddenIds = currentHidden)
    }

    fun resetToDefault(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_ORDER)
            .remove(KEY_HIDDEN)
            .apply()
        _config.value = HomeCardsConfig()
        initialized = true
    }

    fun reload(context: Context) {
        _config.value = readConfig(context)
        initialized = true
    }

    private fun parseOrder(csv: String?): List<HomeCardId> {
        if (csv.isNullOrBlank()) return HomeCardId.DEFAULT_ORDER
        val parsed = csv.split(",").mapNotNull { HomeCardId.fromKey(it.trim()) }
        return normalizeOrder(parsed)
    }

    private fun normalizeOrder(list: List<HomeCardId>): List<HomeCardId> {
        val distinct = list.distinct().toMutableList()
        // Yeni "Bugün" kartı, kayıtlı sırası olan kullanıcılarda da Sıradaki Vakit kartının hemen altına gelir
        val nextPrayerIndex = distinct.indexOf(HomeCardId.NEXT_PRAYER)
        if (HomeCardId.TODAY_SUMMARY !in distinct && nextPrayerIndex >= 0) {
            distinct.add(nextPrayerIndex + 1, HomeCardId.TODAY_SUMMARY)
        }
        for (defaultCard in HomeCardId.DEFAULT_ORDER) {
            if (defaultCard !in distinct) {
                distinct.add(defaultCard)
            }
        }
        return distinct
    }

    internal fun parseHidden(csv: String?): Set<HomeCardId> {
        if (csv == null) return HomeCardId.DEFAULT_HIDDEN
        if (csv.isBlank()) return emptySet()
        return csv.split(",")
            .mapNotNull { HomeCardId.fromKey(it.trim()) }
            .toSet()
    }
}
