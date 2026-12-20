package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Amme cüzü sayfalarının (pdfIndex 582..605) tam ayet aralığını filtreleyebilmek için
 * api.alquran.cloud/v1/surah/{n}/quran-uthmani cevabının Room önbelleği.
 */
@Entity(tableName = "quran_text_surahs")
data class QuranTextSurahEntity(
    @PrimaryKey
    val surahNumber: Int,
    val ayahsJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)
