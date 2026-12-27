package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.QuranMealEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuranMealDao {

    @Query("SELECT COUNT(*) FROM quran_meal")
    fun countFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM quran_meal")
    suspend fun countDirect(): Int

    @Query("SELECT * FROM quran_meal WHERE surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    fun getSurahFlow(surahNumber: Int): Flow<List<QuranMealEntity>>

    @Query("SELECT * FROM quran_meal WHERE surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    suspend fun getSurahDirect(surahNumber: Int): List<QuranMealEntity>

    @Query("SELECT * FROM quran_meal WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber LIMIT 1")
    suspend fun getMealDirect(surahNumber: Int, ayahNumber: Int): QuranMealEntity?

    @Query(
        "SELECT * FROM quran_meal WHERE surahNumber = :surahNumber " +
            "AND ayahNumber BETWEEN :startAyah AND :endAyah ORDER BY ayahNumber ASC"
    )
    suspend fun getRangeDirect(surahNumber: Int, startAyah: Int, endAyah: Int): List<QuranMealEntity>

    @Query(
        "SELECT * FROM quran_meal WHERE searchText LIKE '%' || :escapedQuery || '%' ESCAPE '\\' " +
            "ORDER BY surahNumber ASC, ayahNumber ASC LIMIT :limit"
    )
    suspend fun searchMeals(escapedQuery: String, limit: Int = 200): List<QuranMealEntity>

    @Query("DELETE FROM quran_meal")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<QuranMealEntity>)

    @Transaction
    suspend fun replaceAll(items: List<QuranMealEntity>) {
        deleteAll()
        insertAll(items)
    }
}
