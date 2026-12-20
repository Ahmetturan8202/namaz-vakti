package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.DailyVerseCacheEntity

@Dao
interface DailyVerseDao {

    @Query("SELECT * FROM daily_verse_cache WHERE verseKey = :verseKey LIMIT 1")
    suspend fun getByKey(verseKey: String): DailyVerseCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DailyVerseCacheEntity)
}
