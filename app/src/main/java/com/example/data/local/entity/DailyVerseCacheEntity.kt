package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_verse_cache")
data class DailyVerseCacheEntity(
    @PrimaryKey
    val verseKey: String, // "surah:ayah", e.g. "2:286"
    val surahNumber: Int,
    val ayahNumber: Int,
    val mushafPage: Int,
    val arabicText: String,
    val turkishMeal: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)
