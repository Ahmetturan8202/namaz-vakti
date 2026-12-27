package com.example.data.local.entity

import androidx.room.Entity

@Entity(
    tableName = "quran_meal",
    primaryKeys = ["surahNumber", "ayahNumber"]
)
data class QuranMealEntity(
    val surahNumber: Int,
    val ayahNumber: Int,
    val text: String,
    val searchText: String
)
