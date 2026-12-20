package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "prayer_days")
data class PrayerDayEntity(
    @PrimaryKey
    val date: String, // YYYY-MM-DD
    val fajr: String, // HH:mm (İmsak)
    val sunrise: String, // HH:mm (Güneş)
    val dhuhr: String, // HH:mm (Öğle)
    val asr: String, // HH:mm (İkindi)
    val maghrib: String, // HH:mm (Akşam)
    val isha: String, // HH:mm (Yatsı)
    val city: String,
    val district: String,
    val hijriDate: String = "",
    val diyanetId: String? = null,
    val calculationMethod: String = "Diyanet İşleri Başkanlığı",
    val timestamp: Long = System.currentTimeMillis()
)
