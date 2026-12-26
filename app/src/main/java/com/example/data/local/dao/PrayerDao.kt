package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.PrayerDayEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PrayerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDays(days: List<PrayerDayEntity>)

    @Query("SELECT * FROM prayer_days WHERE date = :date LIMIT 1")
    fun getDayFlow(date: String): Flow<PrayerDayEntity?>

    @Query("SELECT * FROM prayer_days WHERE date = :date LIMIT 1")
    suspend fun getDay(date: String): PrayerDayEntity?

    @Query("SELECT * FROM prayer_days ORDER BY date DESC LIMIT 1")
    suspend fun getLatestDay(): PrayerDayEntity?

    @Query("SELECT * FROM prayer_days ORDER BY date ASC")
    fun getAllDaysFlow(): Flow<List<PrayerDayEntity>>

    @Query("SELECT * FROM prayer_days ORDER BY date ASC")
    suspend fun getAllDays(): List<PrayerDayEntity>

    @Query("SELECT * FROM prayer_days WHERE date >= :fromDate ORDER BY date ASC LIMIT :limit")
    fun getUpcomingDays(fromDate: String, limit: Int = 30): Flow<List<PrayerDayEntity>>

    @Query("SELECT COUNT(*) FROM prayer_days")
    suspend fun getCount(): Int

    @Query("SELECT COUNT(*) FROM prayer_days WHERE date >= :fromDate")
    suspend fun getUpcomingCount(fromDate: String): Int

    @Query("DELETE FROM prayer_days")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(days: List<PrayerDayEntity>) {
        clearAll()
        insertDays(days)
    }
}
