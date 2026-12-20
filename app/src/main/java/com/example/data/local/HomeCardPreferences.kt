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
    PRAYER_TRACKING("prayer_tracking", "Namaz Takibi", true),
    QURAN("quran", "Kur'an-ı Kerim", false),
    RELIGIOUS_DAYS("religious_days", "Dini Günler", false),
    QIBLA("qibla", "Kıble Pusulası", false),
    ZIKIR("zikir", "Zikirmatik", false),
    DAILY_VERSE("daily_verse", "Günün Ayeti", true),
    ESMAUL_HUSNA("esmaul_husna", "Günün Esması", true),
    MOSQUE_MODE("mosque_mode", "Cami Modu", true);

    companion object {
        val DEFAULT_ORDER: List<HomeCardId> = listOf(
            NEXT_PRAYER,
            PRAYER_TRACKING,
            QURAN,
            RELIGIOUS_DAYS,
            QIBLA,
            ZIKIR,
            DAILY_VERSE,
            ESMAUL_HUSNA,
            MOSQUE_MODE
        )

        val DEFAULT_HIDDEN: Set<HomeCardId> = setOf(ESMAUL_HUSNA)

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
        return HomeCardsConfig(
            order = parseOrder(rawOrder),
            hiddenIds = parseHidden(rawHidden)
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

    private fun parseOrder(csv: String?): List<HomeCardId> {
        if (csv.isNullOrBlank()) return HomeCardId.DEFAULT_ORDER
        val parsed = csv.split(",").mapNotNull { HomeCardId.fromKey(it.trim()) }
        return normalizeOrder(parsed)
    }

    private fun normalizeOrder(list: List<HomeCardId>): List<HomeCardId> {
        val distinct = list.distinct().toMutableList()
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
