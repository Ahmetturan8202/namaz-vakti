package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.AlarmSettingsDao
import com.example.data.local.dao.CustomDhikrDao
import com.example.data.local.dao.DailyVerseDao
import com.example.data.local.dao.DhikrDao
import com.example.data.local.dao.KazaPrayerDao
import com.example.data.local.dao.MosqueDao
import com.example.data.local.dao.PrayerDao
import com.example.data.local.dao.PrayerTrackingDao
import com.example.data.local.dao.QuranDao
import com.example.data.local.dao.ExtraCityTimesDao
import com.example.data.local.dao.QuranMealDao
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.CustomDhikrEntity
import com.example.data.local.entity.DailyVerseCacheEntity
import com.example.data.local.entity.DhikrEntity
import com.example.data.local.entity.ExtraCityTimesEntity
import com.example.data.local.entity.KazaPrayerEntity
import com.example.data.local.entity.MosqueEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.PrayerTrackingEntity
import com.example.data.local.entity.QuranBookmarkEntity
import com.example.data.local.entity.QuranLastReadEntity

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.entity.QuranMealEntity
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
        QuranTextSurahEntity::class,
        PrayerTrackingEntity::class,
        DailyVerseCacheEntity::class,
        KazaPrayerEntity::class,
        QuranMealEntity::class,
        ExtraCityTimesEntity::class
    ],
    version = 16,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun prayerDao(): PrayerDao
    abstract fun alarmSettingsDao(): AlarmSettingsDao
    abstract fun mosqueDao(): MosqueDao
    abstract fun dhikrDao(): DhikrDao
    abstract fun customDhikrDao(): CustomDhikrDao
    abstract fun quranDao(): QuranDao
    abstract fun prayerTrackingDao(): PrayerTrackingDao
    abstract fun dailyVerseDao(): DailyVerseDao
    abstract fun kazaPrayerDao(): KazaPrayerDao
    abstract fun quranMealDao(): QuranMealDao
    abstract fun extraCityTimesDao(): ExtraCityTimesDao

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

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `prayer_tracking` (
                        `dateIso` TEXT NOT NULL,
                        `fajrDone` INTEGER NOT NULL,
                        `dhuhrDone` INTEGER NOT NULL,
                        `asrDone` INTEGER NOT NULL,
                        `maghribDone` INTEGER NOT NULL,
                        `ishaDone` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`dateIso`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_verse_cache` (
                        `verseKey` TEXT NOT NULL,
                        `surahNumber` INTEGER NOT NULL,
                        `ayahNumber` INTEGER NOT NULL,
                        `mushafPage` INTEGER NOT NULL,
                        `arabicText` TEXT NOT NULL,
                        `turkishMeal` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`verseKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `kaza_prayers` (
                        `prayerKey` TEXT NOT NULL,
                        `remainingCount` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`prayerKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quran_meal` (
                        `surahNumber` INTEGER NOT NULL,
                        `ayahNumber` INTEGER NOT NULL,
                        `text` TEXT NOT NULL,
                        `searchText` TEXT NOT NULL,
                        PRIMARY KEY(`surahNumber`, `ayahNumber`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `extra_city_times` (
                        `diyanetId` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `city` TEXT NOT NULL,
                        `district` TEXT NOT NULL,
                        `fajr` TEXT NOT NULL,
                        `sunrise` TEXT NOT NULL,
                        `dhuhr` TEXT NOT NULL,
                        `asr` TEXT NOT NULL,
                        `maghrib` TEXT NOT NULL,
                        `isha` TEXT NOT NULL,
                        `hijriDate` TEXT NOT NULL,
                        `timezoneId` TEXT,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`diyanetId`, `date`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal fun configureBuilder(builder: Builder<AppDatabase>): Builder<AppDatabase> {
            return builder
                .addMigrations(
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16
                )
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3, 4, 5, 6, 7, 8, 9)
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = false)
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = configureBuilder(
                    Room.databaseBuilder(
                        context.applicationContext,
                        AppDatabase::class.java,
                        "prayer_times.db"
                    )
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
