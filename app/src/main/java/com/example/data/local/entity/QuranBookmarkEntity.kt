package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "quran_bookmarks")
data class QuranBookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val pageNumber: Int,
    val surahName: String,
    val juzNumber: Int,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
