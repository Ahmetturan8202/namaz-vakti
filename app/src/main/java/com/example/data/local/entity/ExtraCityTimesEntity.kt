package com.example.data.local.entity

import androidx.room.Entity

/**
 * Ek olarak takip edilen şehir/ilçelerin 30 günlük Diyanet vakit önbelleği.
 * Ana şehrin (`prayer_times`) alarmlarını, widget'larını ve cami modunu ASLA etkilemez.
 */
@Entity(
    tableName = "extra_city_times",
    primaryKeys = ["diyanetId", "date"]
)
data class ExtraCityTimesEntity(
    val diyanetId: String,
    val date: String, // YYYY-MM-DD
    val city: String,
    val district: String,
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
    val hijriDate: String = "",
    val timezoneId: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)
