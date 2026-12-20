package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.AlarmSettingsDao
import com.example.data.local.dao.CustomDhikrDao
import com.example.data.local.dao.DhikrDao
import com.example.data.local.dao.MosqueDao
import com.example.data.local.dao.PrayerDao
import com.example.data.local.dao.QuranDao
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.CustomDhikrEntity
import com.example.data.local.entity.DhikrEntity
import com.example.data.local.entity.MosqueEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.QuranBookmarkEntity
import com.example.data.local.entity.QuranLastReadEntity

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.entity.QuranTextPageEntity
import com.example.data.local.entity.QuranTextSurahEntity

@Database(
    entities = [
        PrayerDayEntity::class,
        AlarmSettingsEntity::class,
        MosqueEntity::class,
        DhikrEntity::class,
        CustomDhikrEntity::class,
        QuranBookmarkEntity::class,
        QuranLastReadEntity::class,
        QuranTextPageEntity::class,
        QuranTextSurahEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun prayerDao(): PrayerDao
    abstract fun alarmSettingsDao(): AlarmSettingsDao
    abstract fun mosqueDao(): MosqueDao
    abstract fun dhikrDao(): DhikrDao
    abstract fun customDhikrDao(): CustomDhikrDao
    abstract fun quranDao(): QuranDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quran_text_pages` (
                        `pageNumber` INTEGER NOT NULL,
                        `ayahsJson` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`pageNumber`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quran_text_surahs` (
                        `surahNumber` INTEGER NOT NULL,
                        `ayahsJson` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`surahNumber`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "prayer_times.db"
                )
                    .addMigrations(MIGRATION_10_11, MIGRATION_11_12)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = false)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
