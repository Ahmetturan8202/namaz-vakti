package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entity storing user's Dhikr (Zikirmatik) session and persistent counters.
 */
@Entity(tableName = "dhikr_records")
data class DhikrEntity(
    @PrimaryKey val id: Int = 1,
    val title: String = "Sübhanallah",
    val arabicText: String = "سُبْحَانَ اللَّهِ",
    val count: Int = 0,
    val target: Int = 99,
    val totalCount: Long = 0L,
    val lastUpdated: Long = System.currentTimeMillis()
)
