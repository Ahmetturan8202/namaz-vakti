package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.DhikrEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DhikrDao {

    @Query("SELECT * FROM dhikr_records WHERE id = :id")
    fun getDhikrFlow(id: Int = 1): Flow<DhikrEntity?>

    @Query("SELECT * FROM dhikr_records WHERE id = :id")
    suspend fun getDhikr(id: Int = 1): DhikrEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(dhikr: DhikrEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(dhikr: DhikrEntity): Long

    @Query("UPDATE dhikr_records SET count = :count, totalCount = :totalCount, lastUpdated = :timestamp WHERE id = :id")
    suspend fun updateCount(id: Int = 1, count: Int, totalCount: Long, timestamp: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE dhikr_records
        SET count = CASE WHEN target > 0 AND count >= target THEN 1 ELSE count + 1 END,
            totalCount = totalCount + 1,
            lastUpdated = :timestamp
        WHERE id = :id
        """
    )
    suspend fun incrementAtomically(id: Int = 1, timestamp: Long = System.currentTimeMillis())

    @Transaction
    suspend fun incrementAndGet(
        id: Int = 1,
        timestamp: Long = System.currentTimeMillis()
    ): DhikrEntity? {
        insertIfAbsent(
            DhikrEntity(
                id = id,
                title = "Sübhanallah",
                arabicText = "سُبْحَانَ اللَّهِ",
                count = 0,
                target = 99,
                totalCount = 0L,
                lastUpdated = timestamp
            )
        )
        incrementAtomically(id = id, timestamp = timestamp)
        return getDhikr(id)
    }

    @Query("UPDATE dhikr_records SET count = 0, lastUpdated = :timestamp WHERE id = :id")
    suspend fun resetCount(id: Int = 1, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE dhikr_records SET title = :title, arabicText = :arabicText, target = :target, lastUpdated = :timestamp WHERE id = :id")
    suspend fun updatePreset(id: Int = 1, title: String, arabicText: String, target: Int, timestamp: Long = System.currentTimeMillis())
}
