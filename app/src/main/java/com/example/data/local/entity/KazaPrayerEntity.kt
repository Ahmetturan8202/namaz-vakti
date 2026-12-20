package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "kaza_prayers")
data class KazaPrayerEntity(
    @PrimaryKey
    val prayerKey: String,
    val remainingCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val KEY_FAJR = "fajr"
        const val KEY_DHUHR = "dhuhr"
        const val KEY_ASR = "asr"
        const val KEY_MAGHRIB = "maghrib"
        const val KEY_ISHA = "isha"
        const val KEY_WITR = "witr"

        val ORDERED_KEYS: List<String> = listOf(
            KEY_FAJR,
            KEY_DHUHR,
            KEY_ASR,
            KEY_MAGHRIB,
            KEY_ISHA,
            KEY_WITR
        )

        fun labelForKey(key: String): String = when (key) {
            KEY_FAJR -> "Sabah"
            KEY_DHUHR -> "Öğle"
            KEY_ASR -> "İkindi"
            KEY_MAGHRIB -> "Akşam"
            KEY_ISHA -> "Yatsı"
            KEY_WITR -> "Vitir"
            else -> key
        }
    }
}
