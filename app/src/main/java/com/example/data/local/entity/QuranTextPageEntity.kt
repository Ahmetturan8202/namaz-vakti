package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Okunaklı metin modu için api.alquran.cloud/v1/page/{n}/quran-uthmani
 * cevabının Room önbelleği (çevrimdışı okuma).
 */
@Entity(tableName = "quran_text_pages")
data class QuranTextPageEntity(
    @PrimaryKey
    val pageNumber: Int,
    val ayahsJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)
