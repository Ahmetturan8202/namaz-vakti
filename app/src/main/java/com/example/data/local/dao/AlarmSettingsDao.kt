package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.AlarmSettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmSettingsDao {
    @Query("SELECT * FROM alarm_settings WHERE id = 1 LIMIT 1")
    fun getSettingsFlow(): Flow<AlarmSettingsEntity?>

    @Query("SELECT * FROM alarm_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): AlarmSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(settings: AlarmSettingsEntity)
}
