package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "prayer_tracking")
data class PrayerTrackingEntity(
    @PrimaryKey
    val dateIso: String, // YYYY-MM-DD
    val fajrDone: Boolean = false,
    val dhuhrDone: Boolean = false,
    val asrDone: Boolean = false,
    val maghribDone: Boolean = false,
    val ishaDone: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun completedCount(): Int {
        var count = 0
        if (fajrDone) count++
        if (dhuhrDone) count++
        if (asrDone) count++
        if (maghribDone) count++
        if (ishaDone) count++
        return count
    }

    fun isAllCompleted(): Boolean =
        fajrDone && dhuhrDone && asrDone && maghribDone && ishaDone

    fun isPrayerDone(prayerKey: String): Boolean = when (prayerKey) {
        KEY_FAJR -> fajrDone
        KEY_DHUHR -> dhuhrDone
        KEY_ASR -> asrDone
        KEY_MAGHRIB -> maghribDone
        KEY_ISHA -> ishaDone
        else -> false
    }

    fun withPrayerToggled(prayerKey: String): PrayerTrackingEntity {
        val now = System.currentTimeMillis()
        return when (prayerKey) {
            KEY_FAJR -> copy(fajrDone = !fajrDone, updatedAt = now)
            KEY_DHUHR -> copy(dhuhrDone = !dhuhrDone, updatedAt = now)
            KEY_ASR -> copy(asrDone = !asrDone, updatedAt = now)
            KEY_MAGHRIB -> copy(maghribDone = !maghribDone, updatedAt = now)
            KEY_ISHA -> copy(ishaDone = !ishaDone, updatedAt = now)
            else -> this
        }
    }

    companion object {
        const val KEY_FAJR = "fajr"
        const val KEY_DHUHR = "dhuhr"
        const val KEY_ASR = "asr"
        const val KEY_MAGHRIB = "maghrib"
        const val KEY_ISHA = "isha"
    }
}
