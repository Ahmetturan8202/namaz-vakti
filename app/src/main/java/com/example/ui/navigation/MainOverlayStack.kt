package com.example.ui.navigation

import androidx.compose.runtime.saveable.Saver

/**
 * MainScreen üzerinde açılan tam ekran alt sayfaların tekil yığın temsili.
 * `rememberSaveable` ile süreç/yapılandırma değişikliklerinde korunur.
 */
enum class OverlayRoute {
    SETTINGS,
    RELIGIOUS_DAYS,
    IMSAKIYE,
    KAZA,
    ESMAUL_HUSNA,
    PRAYER_STATS,
    QURAN_AUDIO,
    QURAN_MEAL,
    HATIM_PLAN,
    QURAN_DUAS,
    DAY_TIMELINE,
    EXTRA_CITIES,
    BADGES,
    WEEKLY_SUMMARY
}

data class MainOverlayStack(
    val routes: List<OverlayRoute> = emptyList()
) {
    val current: OverlayRoute? get() = routes.lastOrNull()
    val isEmpty: Boolean get() = routes.isEmpty()
    val isNotEmpty: Boolean get() = routes.isNotEmpty()

    fun push(route: OverlayRoute): MainOverlayStack {
        if (routes.lastOrNull() == route) return this
        val withoutDuplicate = routes.filterNot { it == route }
        return MainOverlayStack(withoutDuplicate + route)
    }

    fun pop(): MainOverlayStack {
        if (routes.isEmpty()) return this
        return MainOverlayStack(routes.dropLast(1))
    }

    fun remove(route: OverlayRoute): MainOverlayStack {
        if (route !in routes) return this
        return MainOverlayStack(routes.filterNot { it == route })
    }

    fun clear(): MainOverlayStack = MainOverlayStack(emptyList())

    companion object {
        val Saver: Saver<MainOverlayStack, String> = Saver(
            save = { stack -> stack.routes.joinToString(",") { it.name } },
            restore = { raw ->
                val list = if (raw.isBlank()) {
                    emptyList()
                } else {
                    raw.split(",").mapNotNull { token ->
                        OverlayRoute.entries.firstOrNull { it.name == token.trim() }
                    }
                }
                MainOverlayStack(list)
            }
        )
    }
}
