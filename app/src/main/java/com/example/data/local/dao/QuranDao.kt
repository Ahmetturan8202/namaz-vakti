package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.QuranBookmarkEntity
import com.example.data.local.entity.QuranLastReadEntity
import com.example.data.local.entity.QuranTextPageEntity
import com.example.data.local.entity.QuranTextSurahEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuranDao {

    @Query("SELECT * FROM quran_last_read WHERE id = 1 LIMIT 1")
    fun getLastReadFlow(): Flow<QuranLastReadEntity?>

    @Query("SELECT * FROM quran_last_read WHERE id = 1 LIMIT 1")
    suspend fun getLastReadDirect(): QuranLastReadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLastRead(lastRead: QuranLastReadEntity)

    @Query("SELECT * FROM quran_bookmarks ORDER BY createdAt DESC")
    fun getAllBookmarksFlow(): Flow<List<QuranBookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM quran_bookmarks WHERE pageNumber = :pageNumber LIMIT 1)")
    fun isBookmarkedFlow(pageNumber: Int): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM quran_bookmarks WHERE pageNumber = :pageNumber LIMIT 1)")
    suspend fun isBookmarkedDirect(pageNumber: Int): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: QuranBookmarkEntity): Long

    @Query("DELETE FROM quran_bookmarks WHERE pageNumber = :pageNumber")
    suspend fun deleteBookmarkByPage(pageNumber: Int)

    @Delete
    suspend fun deleteBookmark(bookmark: QuranBookmarkEntity)

    // --- Okunaklı metin modu sayfa önbelleği (pdfIndex 1..581) ---

    @Query("SELECT * FROM quran_text_pages WHERE pageNumber = :pageNumber LIMIT 1")
    suspend fun getTextPageDirect(pageNumber: Int): QuranTextPageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTextPage(page: QuranTextPageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTextPages(pages: List<QuranTextPageEntity>)

    @Query("SELECT pageNumber FROM quran_text_pages")
    fun getCachedPageNumbersFlow(): Flow<List<Int>>

    @Query("SELECT pageNumber FROM quran_text_pages")
    suspend fun getCachedPageNumbersDirect(): List<Int>

    @Query("SELECT COUNT(*) FROM quran_text_pages")
    fun getCachedTextPagesCountFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM quran_text_pages")
    suspend fun getCachedTextPagesCountDirect(): Int

    @Query("DELETE FROM quran_text_pages")
    suspend fun clearTextPages()

    // --- Okunaklı metin modu sure önbelleği (Amme Cüzü pdfIndex 582..605 için 78..114. sureler) ---

    @Query("SELECT * FROM quran_text_surahs WHERE surahNumber = :surahNumber LIMIT 1")
    suspend fun getTextSurahDirect(surahNumber: Int): QuranTextSurahEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTextSurah(surah: QuranTextSurahEntity)

    @Query("SELECT surahNumber FROM quran_text_surahs")
    fun getCachedSurahNumbersFlow(): Flow<List<Int>>

    @Query("SELECT surahNumber FROM quran_text_surahs")
    suspend fun getCachedSurahNumbersDirect(): List<Int>
}
