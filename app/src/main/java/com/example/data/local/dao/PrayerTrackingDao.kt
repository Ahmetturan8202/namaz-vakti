package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.PrayerTrackingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PrayerTrackingDao {

    @Query("SELECT * FROM prayer_tracking WHERE dateIso = :dateIso LIMIT 1")
    fun observeDay(dateIso: String): Flow<PrayerTrackingEntity?>

    @Query("SELECT * FROM prayer_tracking WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getDayDirect(dateIso: String): PrayerTrackingEntity?

    @Query("SELECT * FROM prayer_tracking WHERE dateIso >= :fromDateIso ORDER BY dateIso ASC")
    fun observeFromDate(fromDateIso: String): Flow<List<PrayerTrackingEntity>>

    @Query("SELECT * FROM prayer_tracking ORDER BY dateIso DESC LIMIT :limit")
    fun observeRecentDays(limit: Int = 90): Flow<List<PrayerTrackingEntity>>

    @Query("SELECT * FROM prayer_tracking ORDER BY dateIso DESC LIMIT :limit")
    suspend fun getRecentDaysDirect(limit: Int = 90): List<PrayerTrackingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDay(entity: PrayerTrackingEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: PrayerTrackingEntity): Long

    @Query("UPDATE prayer_tracking SET fajrDone = CASE WHEN fajrDone = 1 THEN 0 ELSE 1 END, updatedAt = :updatedAt WHERE dateIso = :dateIso")
    suspend fun toggleFajr(dateIso: String, updatedAt: Long)

    @Query("UPDATE prayer_tracking SET dhuhrDone = CASE WHEN dhuhrDone = 1 THEN 0 ELSE 1 END, updatedAt = :updatedAt WHERE dateIso = :dateIso")
    suspend fun toggleDhuhr(dateIso: String, updatedAt: Long)

    @Query("UPDATE prayer_tracking SET asrDone = CASE WHEN asrDone = 1 THEN 0 ELSE 1 END, updatedAt = :updatedAt WHERE dateIso = :dateIso")
    suspend fun toggleAsr(dateIso: String, updatedAt: Long)

    @Query("UPDATE prayer_tracking SET maghribDone = CASE WHEN maghribDone = 1 THEN 0 ELSE 1 END, updatedAt = :updatedAt WHERE dateIso = :dateIso")
    suspend fun toggleMaghrib(dateIso: String, updatedAt: Long)

    @Query("UPDATE prayer_tracking SET ishaDone = CASE WHEN ishaDone = 1 THEN 0 ELSE 1 END, updatedAt = :updatedAt WHERE dateIso = :dateIso")
    suspend fun toggleIsha(dateIso: String, updatedAt: Long)

    @Transaction
    suspend fun togglePrayer(
        dateIso: String,
        prayerKey: String,
        updatedAt: Long = System.currentTimeMillis()
    ): PrayerTrackingEntity? {
        insertIfAbsent(PrayerTrackingEntity(dateIso = dateIso, updatedAt = updatedAt))
        when (prayerKey) {
            PrayerTrackingEntity.KEY_FAJR -> toggleFajr(dateIso, updatedAt)
            PrayerTrackingEntity.KEY_DHUHR -> toggleDhuhr(dateIso, updatedAt)
            PrayerTrackingEntity.KEY_ASR -> toggleAsr(dateIso, updatedAt)
            PrayerTrackingEntity.KEY_MAGHRIB -> toggleMaghrib(dateIso, updatedAt)
            PrayerTrackingEntity.KEY_ISHA -> toggleIsha(dateIso, updatedAt)
            else -> return getDayDirect(dateIso)
        }
        return getDayDirect(dateIso)
    }
}
