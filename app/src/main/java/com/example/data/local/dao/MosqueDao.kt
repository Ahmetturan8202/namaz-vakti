package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.MosqueEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MosqueDao {
    @Query("SELECT * FROM mosques ORDER BY id DESC")
    fun getAllMosquesFlow(): Flow<List<MosqueEntity>>

    @Query("SELECT * FROM mosques ORDER BY id DESC")
    suspend fun getAllMosques(): List<MosqueEntity>

    @Query("SELECT * FROM mosques WHERE isEnabled = 1")
    suspend fun getActiveMosques(): List<MosqueEntity>

    @Query("SELECT * FROM mosques WHERE id = :id")
    suspend fun getMosqueById(id: Long): MosqueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(mosque: MosqueEntity): Long

    @Update
    suspend fun update(mosque: MosqueEntity)

    @Delete
    suspend fun delete(mosque: MosqueEntity)

    @Query("DELETE FROM mosques WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM mosques")
    suspend fun getCount(): Int
}
