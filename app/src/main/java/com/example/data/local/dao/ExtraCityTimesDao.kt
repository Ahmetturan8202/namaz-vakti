package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.ExtraCityTimesEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExtraCityTimesDao {

    @Query("SELECT * FROM extra_city_times ORDER BY city ASC, district ASC, date ASC")
    fun observeAll(): Flow<List<ExtraCityTimesEntity>>

    @Query("SELECT * FROM extra_city_times ORDER BY city ASC, district ASC, date ASC")
    suspend fun getAllDirect(): List<ExtraCityTimesEntity>

    @Query("SELECT * FROM extra_city_times WHERE diyanetId = :diyanetId ORDER BY date ASC")
    suspend fun getDaysForCity(diyanetId: String): List<ExtraCityTimesEntity>

    @Query("SELECT COUNT(DISTINCT diyanetId) FROM extra_city_times")
    suspend fun getDistinctCityCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<ExtraCityTimesEntity>)

    @Query("DELETE FROM extra_city_times WHERE diyanetId = :diyanetId")
    suspend fun deleteByCity(diyanetId: String)

    @Query("DELETE FROM extra_city_times")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceCityRows(diyanetId: String, rows: List<ExtraCityTimesEntity>) {
        deleteByCity(diyanetId)
        if (rows.isNotEmpty()) {
            upsertAll(rows)
        }
    }
}
