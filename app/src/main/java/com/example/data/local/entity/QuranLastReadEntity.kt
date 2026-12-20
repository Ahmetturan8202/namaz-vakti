package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "quran_last_read")
data class QuranLastReadEntity(
    @PrimaryKey
    val id: Int = 1,
    val pageNumber: Int = 1,
    val surahName: String = "Fâtiha",
    val juzNumber: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)
