package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.KazaPrayerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface KazaPrayerDao {

    @Query("SELECT * FROM kaza_prayers")
    fun observeAll(): Flow<List<KazaPrayerEntity>>

    @Query("SELECT * FROM kaza_prayers")
    suspend fun getAllDirect(): List<KazaPrayerEntity>

    @Query("SELECT * FROM kaza_prayers WHERE prayerKey = :prayerKey LIMIT 1")
    suspend fun getByKey(prayerKey: String): KazaPrayerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<KazaPrayerEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(item: KazaPrayerEntity): Long

    @Query("UPDATE kaza_prayers SET remainingCount = remainingCount + :delta, updatedAt = :updatedAt WHERE prayerKey = :prayerKey")
    suspend fun addRaw(prayerKey: String, delta: Int, updatedAt: Long)

    @Query(
        """
        UPDATE kaza_prayers
        SET remainingCount = CASE WHEN remainingCount > 0 THEN remainingCount - 1 ELSE 0 END,
            updatedAt = :updatedAt
        WHERE prayerKey = :prayerKey
        """
    )
    suspend fun decrementRaw(prayerKey: String, updatedAt: Long)

    @Query("UPDATE kaza_prayers SET remainingCount = CASE WHEN :count < 0 THEN 0 ELSE :count END, updatedAt = :updatedAt WHERE prayerKey = :prayerKey")
    suspend fun setCountRaw(prayerKey: String, count: Int, updatedAt: Long)

    @Transaction
    suspend fun ensureDefaults(now: Long = System.currentTimeMillis()) {
        KazaPrayerEntity.ORDERED_KEYS.forEach { key ->
            insertIfAbsent(KazaPrayerEntity(prayerKey = key, remainingCount = 0, updatedAt = now))
        }
    }

    @Transaction
    suspend fun incrementPrayer(
        prayerKey: String,
        delta: Int = 1,
        now: Long = System.currentTimeMillis()
    ): Int {
        insertIfAbsent(KazaPrayerEntity(prayerKey = prayerKey, remainingCount = 0, updatedAt = now))
        if (delta > 0) {
            addRaw(prayerKey, delta, now)
        } else if (delta < 0) {
            repeat(-delta) { decrementRaw(prayerKey, now) }
        }
        return getByKey(prayerKey)?.remainingCount ?: 0
    }

    @Transaction
    suspend fun decrementPrayer(
        prayerKey: String,
        now: Long = System.currentTimeMillis()
    ): Int {
        insertIfAbsent(KazaPrayerEntity(prayerKey = prayerKey, remainingCount = 0, updatedAt = now))
        decrementRaw(prayerKey, now)
        return getByKey(prayerKey)?.remainingCount ?: 0
    }

    @Transaction
    suspend fun setCounts(
        counts: Map<String, Int>,
        now: Long = System.currentTimeMillis()
    ) {
        ensureDefaults(now)
        counts.forEach { (key, count) ->
            setCountRaw(key, count.coerceAtLeast(0), now)
        }
    }

    @Transaction
    suspend fun addCounts(
        deltas: Map<String, Int>,
        now: Long = System.currentTimeMillis()
    ) {
        ensureDefaults(now)
        deltas.forEach { (key, delta) ->
            if (delta > 0) {
                addRaw(key, delta, now)
            }
        }
    }
}
