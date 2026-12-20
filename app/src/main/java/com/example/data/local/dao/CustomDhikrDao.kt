package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.CustomDhikrEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomDhikrDao {

    @Query("SELECT * FROM custom_dhikrs ORDER BY createdAt DESC")
    fun getAllCustomDhikrsFlow(): Flow<List<CustomDhikrEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomDhikr(dhikr: CustomDhikrEntity): Long

    @Delete
    suspend fun deleteCustomDhikr(dhikr: CustomDhikrEntity)

    @Query("UPDATE custom_dhikrs SET count = :count WHERE id = :id")
    suspend fun updateCount(id: Long, count: Int)
}
