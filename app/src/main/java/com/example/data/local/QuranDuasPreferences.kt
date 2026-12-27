package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object QuranDuasPreferences {

    private const val PREFS_NAME = "quran_duas_prefs"
    private const val KEY_FAVORITES = "favorite_dua_ids"

    private val _favorites = MutableStateFlow<Set<String>>(emptySet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    fun refresh(context: Context): Set<String> {
        val loaded = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_FAVORITES, emptySet())
            ?.toSet()
            .orEmpty()
        _favorites.value = loaded
        return loaded
    }

    fun toggleFavorite(context: Context, duaId: String): Boolean {
        val current = refresh(context).toMutableSet()
        val added = if (current.contains(duaId)) {
            current.remove(duaId)
            false
        } else {
            current.add(duaId)
            true
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_FAVORITES, current)
            .apply()
        _favorites.value = current
        return added
    }
}
