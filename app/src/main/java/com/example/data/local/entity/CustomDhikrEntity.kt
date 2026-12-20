package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Kullanıcının kendi eklediği özel zikirleri (başlık, hedef ve sayaç) Room DB'de saklayan tablo.
 */
@Entity(tableName = "custom_dhikrs")
data class CustomDhikrEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val target: Int = 100,
    val arabicText: String = "",
    val meaning: String = "",
    val count: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)
