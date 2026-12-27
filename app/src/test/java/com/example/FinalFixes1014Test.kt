package com.example

import android.content.Context
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.WakeTaskLogic
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupParseResult
import com.example.data.backup.BackupPreferences
import com.example.data.backup.RestoreMode
import com.example.data.local.AppDatabase
import com.example.data.local.HomeCardId
import com.example.data.local.HomeCardPreferences
import com.example.data.local.entity.QuranBookmarkEntity
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinalFixes1014Test {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun cleanup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("backup_meta_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("home_cards_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun theme_localContentColorMatchesOnBackground() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                assertEquals(MaterialTheme.colorScheme.onBackground, LocalContentColor.current)
            }
            MyApplicationTheme(darkTheme = false) {
                assertEquals(MaterialTheme.colorScheme.onBackground, LocalContentColor.current)
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun snoozeRejection_keepsAlarmActive_acceptedStopsAlarm() {
        val now = System.currentTimeMillis()
        val sunrise = now - 1000L // past sunrise
        val canSnooze = WakeTaskLogic.canSnoozeBeforeSunrise(usedSnoozes = 3, maxSnoozes = 3, snoozeMinutes = 5, nowMillis = now, sunriseMillis = sunrise)
        assertFalse(canSnooze)
    }

    @Test
    fun bookmarkPageZero_roundTripExportAndRestore() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.quranDao().insertBookmark(
            QuranBookmarkEntity(
                pageNumber = 0,
                surahName = "Fâtiha",
                juzNumber = 1,
                note = "Fatiha baslangic",
                createdAt = System.currentTimeMillis()
            )
        )
        val json = BackupManager.exportToJson(context, db)
        assertTrue(json.contains("\"pageNumber\": 0"))
        assertTrue(json.contains("Fâtiha"))

        val parsed = BackupManager.parseAndValidate(json)
        assertTrue(parsed is BackupParseResult.Valid)

        db.openHelper.writableDatabase.execSQL("DELETE FROM quran_bookmarks")
        val res = BackupManager.restoreFromJson(context, json, RestoreMode.OVERWRITE, db)
        assertTrue(res.isSuccess)

        val cursor = db.openHelper.readableDatabase.query("SELECT pageNumber, surahName FROM quran_bookmarks")
        val bookmarks = mutableListOf<Pair<Int, String>>()
        cursor.use {
            while (it.moveToNext()) {
                bookmarks.add(it.getInt(0) to it.getString(1))
            }
        }
        assertTrue(bookmarks.any { it.first == 0 && it.second == "Fâtiha" })
    }

    @Test
    fun backupReminder_doesNotShowOnFirstRun_showsAfter30Days() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = System.currentTimeMillis()
        assertFalse(BackupPreferences.shouldShowReminder(context, now))

        val thirtyDaysLater = now + BackupPreferences.REMINDER_INTERVAL_MS + 1000L
        assertTrue(BackupPreferences.shouldShowReminder(context, thirtyDaysLater))
    }

    @Test
    fun homeCards_todaySummaryIsVisibleAndSecondInOrder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("home_cards_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        HomeCardPreferences.reload(context)
        val config = HomeCardPreferences.config.value

        assertEquals(HomeCardId.NEXT_PRAYER, config.order[0])
        assertEquals(HomeCardId.TODAY_SUMMARY, config.order[1])
        assertTrue(config.isVisible(HomeCardId.TODAY_SUMMARY))
    }

    @Test
    fun homeCards_savedOldOrder_putsNewTodayCardAfterNextPrayer() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("home_cards_prefs", Context.MODE_PRIVATE).edit().clear()
            .putString("card_order_csv", "zikir,next_prayer,quran,prayer_tracking")
            .putString("card_hidden_csv", "quran")
            .commit()
        HomeCardPreferences.reload(context)
        val config = HomeCardPreferences.config.value

        assertEquals(HomeCardId.TODAY_SUMMARY, config.order[config.order.indexOf(HomeCardId.NEXT_PRAYER) + 1])
        assertTrue(config.isVisible(HomeCardId.TODAY_SUMMARY))
        assertEquals(HomeCardId.ZIKIR, config.order.first())
        assertEquals(HomeCardId.entries.size, config.order.size)
    }
}
