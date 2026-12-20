package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
}
