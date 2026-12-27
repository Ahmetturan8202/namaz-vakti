package com.example

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Bundle
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.alarm.AlarmScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.update.UpdateFlowState
import com.example.data.update.UpdateInstallResultReceiver
import com.example.data.update.UpdateInstaller
import com.example.data.update.UpdateManifestInfo
import com.example.data.update.UpdateNotifier
import com.example.data.worker.PrayerTimesRefreshScheduler
import com.example.geofence.GeofenceBroadcastReceiver
import com.example.geofence.MosqueModeAlarmReceiver
import com.example.notification.NotificationHelper
import com.example.receiver.AlarmReceiver
import com.example.receiver.BootReceiver
import com.example.widget.ComboPrayerWidgetProvider
import com.example.widget.WidgetPrayerSlot
import com.example.widget.WidgetPrayerUiData
import com.example.widget.WidgetTickReceiver
import com.example.widget.fromPreferences
import com.example.widget.writeToPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BugFixesVerificationTest {

    private lateinit var context: Context
    private lateinit var alarmManager: AlarmManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        Shadows.shadowOf(alarmManager).scheduledAlarms.clear()
        notificationManager.cancelAll()
        UpdateInstaller.dismiss()
    }

    @Test
    fun fix1_glanceWidgetPreferencesStateSyncAndTickReceiverReschedules() = runBlocking {
        val initial = WidgetPrayerUiData(
            prayerDay = null,
            locationText = "İstanbul, Fatih",
            dateText = "10 Haz",
            hijriDate = "24 Zilhicce",
            nextName = "İkindi",
            nextTime = "16:30",
            countdown = "01:15",
            slots = List(6) { WidgetPrayerSlot("V$it", "0$it:00", it == 3) },
            isLocationLocked = false,
            missingBackgroundLocation = false,
            lastQuranPage = 12
        )

        val prefs = mutablePreferencesOf()
        initial.writeToPreferences(prefs)
        val restoredFalse = initial.copy(isLocationLocked = true).fromPreferences(prefs)
        assertFalse(restoredFalse.isLocationLocked)

        val locked = initial.copy(isLocationLocked = true, missingBackgroundLocation = true)
        locked.writeToPreferences(prefs)
        val restoredTrue = initial.fromPreferences(prefs)
        assertTrue(restoredTrue.isLocationLocked)
        assertTrue(restoredTrue.missingBackgroundLocation)
        assertEquals(12, restoredTrue.lastQuranPage)

        val db = AppDatabase.getInstance(context)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        db.prayerDao().insertDays(
            listOf(
                PrayerDayEntity(
                    date = todayStr,
                    fajr = "04:00",
                    sunrise = "05:30",
                    dhuhr = "13:10",
                    asr = "17:00",
                    maghrib = "20:30",
                    isha = "22:10",
                    city = "İstanbul",
                    district = "Fatih"
                )
            )
        )

        WidgetTickReceiver().onReceive(context, Intent(ComboPrayerWidgetProvider.ACTION_WIDGET_TICK))

        val shadowAm = Shadows.shadowOf(alarmManager)
        // Yavaş makinelerde arka plan işi uzayabilir: alarm kurulana kadar en fazla 5 sn bekle
        var waitedMs = 0L
        while (waitedMs < 5_000L && shadowAm.scheduledAlarms.none {
                Shadows.shadowOf(it.operation).savedIntent.action == ComboPrayerWidgetProvider.ACTION_WIDGET_TICK
            }
        ) {
            delay(100L)
            waitedMs += 100L
        }
        assertTrue(
            "WidgetTickReceiver must keep widget tick alarms scheduled",
            shadowAm.scheduledAlarms.any { alarm ->
                val pi = Shadows.shadowOf(alarm.operation)
                pi.savedIntent.action == ComboPrayerWidgetProvider.ACTION_WIDGET_TICK
            }
        )
    }

    @Test
    fun fix2_bootReceiverManifestFiltersAndQuickbootReschedulesFromLatestDay() = runBlocking {
        val actions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
        for (action in actions) {
            val resolved = context.packageManager.queryBroadcastReceivers(Intent(action), 0)
            assertTrue(
                "BootReceiver must handle $action",
                resolved.any { it.activityInfo.name == BootReceiver::class.java.name }
            )
        }

        val db = AppDatabase.getInstance(context)
        db.alarmSettingsDao().insertOrUpdate(AlarmSettingsEntity(asrEnabled = true, mosqueModeEnabled = false))
        db.prayerDao().clearAll()
        val futureCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val futureStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(futureCal.time)
        db.prayerDao().insertDays(
            listOf(
                PrayerDayEntity(
                    date = futureStr,
                    fajr = "04:05",
                    sunrise = "05:35",
                    dhuhr = "13:10",
                    asr = "16:50",
                    maghrib = "20:20",
                    isha = "22:00",
                    city = "Ankara",
                    district = "Çankaya"
                )
            )
        )

        BootReceiver().onReceive(context, Intent("android.intent.action.QUICKBOOT_POWERON"))
        delay(350L)

        val shadowAm = Shadows.shadowOf(alarmManager)
        assertTrue(
            "BootReceiver must reschedule alarms even when falling back to latestDay",
            shadowAm.scheduledAlarms.isNotEmpty()
        )
    }

    @Test
    fun fix3_imminentAlarmWithin2MinutesStaysTodayAndEarlyReschedulePreservesExactPrayerAlarm() {
        val todayStr = "2026-06-10"
        val todayEntity = PrayerDayEntity(
            date = todayStr,
            fajr = "03:45",
            sunrise = "05:25",
            dhuhr = "13:09",
            asr = "16:00",
            maghrib = "20:35",
            isha = "22:15",
            city = "İstanbul",
            district = "Fatih"
        )
        val tomorrowEntity = todayEntity.copy(date = "2026-06-11", asr = "16:02")
        val daysMap = mapOf(todayStr to todayEntity, tomorrowEntity.date to tomorrowEntity)
        val settings = AlarmSettingsEntity(
            fajrEnabled = false,
            sunriseEnabled = false,
            dhuhrEnabled = false,
            asrEnabled = true,
            asrEarlyEnabled = true,
            asrOffsetMinutes = 2,
            maghribEnabled = false,
            ishaEnabled = false,
            aggressiveFajrAlarmEnabled = false,
            mosqueModeEnabled = false
        )

        // 15:58:30 — 90 seconds before Asr (16:00)
        val nowMillis = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 10, 15, 58, 30)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        AlarmScheduler.scheduleAllAlarms(context, todayEntity, settings, daysMap, nowMillis)

        val expectedTodayAsrMillis = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 10, 16, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val shadowAm = Shadows.shadowOf(alarmManager)
        val exactAsrBefore = shadowAm.scheduledAlarms.firstOrNull {
            Shadows.shadowOf(it.operation).requestCode == AlarmScheduler.REQUEST_CODE_BASE + 3
        }
        assertNotNull(exactAsrBefore)
        assertEquals(
            "Exact prayer alarm 90s away must stay scheduled for today",
            expectedTodayAsrMillis,
            exactAsrBefore!!.triggerAtMs
        )

        // Simulate early reminder firing at 15:58:05 and AlarmReceiver calling rescheduleTriggeredAlarm
        val earlyFireMillis = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 10, 15, 58, 5)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val earlyCode = AlarmScheduler.REQUEST_CODE_EARLY_BASE + 3
        AlarmScheduler.rescheduleTriggeredAlarm(
            context = context,
            requestCode = earlyCode,
            todayEntity = todayEntity,
            settings = settings,
            daysMap = daysMap,
            nowMillis = earlyFireMillis
        )

        val exactAsrAfter = shadowAm.scheduledAlarms.firstOrNull {
            Shadows.shadowOf(it.operation).requestCode == AlarmScheduler.REQUEST_CODE_BASE + 3
        }
        val earlyAsrAfter = shadowAm.scheduledAlarms.firstOrNull {
            Shadows.shadowOf(it.operation).requestCode == earlyCode
        }
        assertNotNull(exactAsrAfter)
        assertNotNull(earlyAsrAfter)
        assertEquals(
            "Rescheduling early reminder must NOT touch or shift today's imminent exact alarm",
            expectedTodayAsrMillis,
            exactAsrAfter!!.triggerAtMs
        )

        val expectedTomorrowEarlyMillis = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 11, 16, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(
            "Triggered early reminder should advance to tomorrow's Asr - 2 min (16:00)",
            expectedTomorrowEarlyMillis,
            earlyAsrAfter!!.triggerAtMs
        )
    }

    @Test
    fun fix4_tomorrowTimesComeFromDaysMapAndWorkManagerSyncsPeriodicRefresh() {
        val todayEntity = PrayerDayEntity(
            date = "2026-06-10",
            fajr = "04:00",
            sunrise = "05:30",
            dhuhr = "13:09",
            asr = "16:50",
            maghrib = "20:35",
            isha = "22:15",
            city = "İstanbul",
            district = "Fatih"
        )
        val tomorrowEntity = todayEntity.copy(date = "2026-06-11", fajr = "03:58")
        val daysMap = mapOf(todayEntity.date to todayEntity, tomorrowEntity.date to tomorrowEntity)
        val settings = AlarmSettingsEntity(
            fajrEnabled = true,
            sunriseEnabled = false,
            dhuhrEnabled = false,
            asrEnabled = false,
            maghribEnabled = false,
            ishaEnabled = false,
            aggressiveFajrAlarmEnabled = false,
            mosqueModeEnabled = false
        )

        // 22:30 after Isha on June 10 -> Fajr must use June 11's 03:58, not June 10's 04:00
        val afterIshaMillis = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 10, 22, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        AlarmScheduler.scheduleAllAlarms(context, todayEntity, settings, daysMap, afterIshaMillis)

        val expectedTomorrowFajrMillis = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 11, 3, 58, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val fajrAlarm = Shadows.shadowOf(alarmManager).scheduledAlarms.firstOrNull {
            Shadows.shadowOf(it.operation).requestCode == AlarmScheduler.REQUEST_CODE_BASE
        }
        assertNotNull(fajrAlarm)
        assertEquals(expectedTomorrowFajrMillis, fajrAlarm!!.triggerAtMs)

        runCatching {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
        PrayerTimesRefreshScheduler.syncPeriodicRefresh(context)
        val infos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(PrayerTimesRefreshScheduler.PERIODIC_WORK_NAME)
            .get()
        assertTrue(infos.isNotEmpty())
        assertEquals(WorkInfo.State.ENQUEUED, infos.first().state)
    }

    @Test
    fun fix5_mosqueModeAlarmReceiverAlwaysReschedulesUpcomingAlarms() = runBlocking {
        val db = AppDatabase.getInstance(context)
        db.alarmSettingsDao().insertOrUpdate(AlarmSettingsEntity(mosqueModeEnabled = true))
        db.mosqueDao().getAllMosques().forEach { db.mosqueDao().delete(it) }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = Calendar.getInstance()
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        db.prayerDao().insertDays(
            listOf(
                PrayerDayEntity(sdf.format(today.time), "04:00", "05:30", "13:10", "17:00", "20:30", "22:10", "İstanbul", "Fatih"),
                PrayerDayEntity(sdf.format(tomorrow.time), "03:59", "05:29", "13:10", "17:01", "20:31", "22:11", "İstanbul", "Fatih")
            )
        )

        Shadows.shadowOf(alarmManager).scheduledAlarms.clear()

        MosqueModeAlarmReceiver().onReceive(
            context,
            Intent(MosqueModeAlarmReceiver.ACTION_PREPARE_MOSQUE_MODE).apply {
                putExtra(MosqueModeAlarmReceiver.EXTRA_PRAYER_NAME, "Öğle")
            }
        )
        delay(300L)

        val scheduledMosqueAlarms = Shadows.shadowOf(alarmManager).scheduledAlarms.filter { alarm ->
            val rc = Shadows.shadowOf(alarm.operation).requestCode
            rc in AlarmScheduler.REQUEST_CODE_MOSQUE_BASE..(AlarmScheduler.REQUEST_CODE_MOSQUE_BASE + 4)
        }
        assertTrue(
            "MosqueModeAlarmReceiver must reschedule preparation alarms even when activeMosques is empty",
            scheduledMosqueAlarms.isNotEmpty()
        )
    }

    @Test
    fun fix7_geofenceBroadcastReceiverIsNotExportedAndBlocksDebugSimulationsInRelease() {
        val component = ComponentName(context, GeofenceBroadcastReceiver::class.java)
        val info = context.packageManager.getReceiverInfo(component, 0)
        assertFalse("GeofenceBroadcastReceiver must have android:exported=false", info.exported)

        assertFalse(
            GeofenceBroadcastReceiver.isDebugSimulationAllowed(
                GeofenceBroadcastReceiver.ACTION_TEST_WAKEUP,
                isDebugBuild = false
            )
        )
        assertFalse(
            GeofenceBroadcastReceiver.isDebugSimulationAllowed(
                GeofenceBroadcastReceiver.ACTION_SIMULATE_ENTER,
                isDebugBuild = false
            )
        )
        assertFalse(
            GeofenceBroadcastReceiver.isDebugSimulationAllowed(
                GeofenceBroadcastReceiver.ACTION_SIMULATE_EXIT,
                isDebugBuild = false
            )
        )
        assertTrue(
            GeofenceBroadcastReceiver.isDebugSimulationAllowed(
                GeofenceBroadcastReceiver.ACTION_SIMULATE_ENTER,
                isDebugBuild = true
            )
        )
    }

    @Test
    fun fix8_updateIntentConsumedOnceAndNotRetriggeredOnRecreate() {
        val updateIntent = Intent(context, MainActivity::class.java).apply {
            action = UpdateNotifier.ACTION_START_IN_APP_UPDATE
            putExtra(UpdateInstaller.EXTRA_VERSION_CODE, 999)
            putExtra(UpdateInstaller.EXTRA_VERSION_NAME, "9.9.9")
            putExtra(UpdateInstaller.EXTRA_APK_URL, "https://example.com/app.apk")
            putExtra(UpdateInstaller.EXTRA_SHA256, "a".repeat(64))
            putExtra(UpdateInstaller.EXTRA_NOTES, "Test note")
        }

        val firstController = Robolectric.buildActivity(MainActivity::class.java, updateIntent)
            .create(null)

        // Initial launch consumes intent and clears action/extras so it cannot re-trigger
        assertNull(firstController.get().intent.action)
        assertNull(UpdateNotifier.extractUpdateFromIntent(firstController.get().intent))
        assertFalse(firstController.get().intent.hasExtra(UpdateInstaller.EXTRA_VERSION_CODE))
        assertFalse(firstController.get().intent.hasExtra(UpdateInstaller.EXTRA_APK_URL))
        assertNotEquals(UpdateFlowState.Idle, UpdateInstaller.flowState.value)

        val savedState = Bundle()
        firstController.destroy()

        // Reset flow state, then simulate Activity recreation (savedInstanceState != null) with a fresh update intent
        UpdateInstaller.dismiss()
        assertEquals(UpdateFlowState.Idle, UpdateInstaller.flowState.value)

        val recreatedIntent = Intent(context, MainActivity::class.java).apply {
            action = UpdateNotifier.ACTION_START_IN_APP_UPDATE
            putExtra(UpdateInstaller.EXTRA_VERSION_CODE, 1000)
            putExtra(UpdateInstaller.EXTRA_VERSION_NAME, "10.0.0")
            putExtra(UpdateInstaller.EXTRA_APK_URL, "https://example.com/app2.apk")
            putExtra(UpdateInstaller.EXTRA_SHA256, "c".repeat(64))
            putExtra(UpdateInstaller.EXTRA_NOTES, "Recreated")
        }
        val recreatedController = Robolectric.buildActivity(MainActivity::class.java, recreatedIntent)
            .create(savedState)

        // With non-null savedInstanceState, onCreate must NOT trigger UpdateInstaller
        assertEquals(UpdateFlowState.Idle, UpdateInstaller.flowState.value)
        assertNotNull(UpdateNotifier.extractUpdateFromIntent(recreatedController.get().intent))
        recreatedController.destroy()
    }

    @Test
    fun fix9_updateInstallResultReceiverHandlesBackgroundConfirmationAndSuccessCleanup() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        Shadows.shadowOf(am).setProcesses(
            listOf(
                ActivityManager.RunningAppProcessInfo().apply {
                    processName = context.packageName
                    importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED
                }
            )
        )

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val dummyApk = File(updatesDir, "namaz-vakti-99.apk").apply { writeText("dummy") }
        val info = UpdateManifestInfo(99, "1.0.99", "https://example.com/a.apk", "b".repeat(64), "")
        UpdateInstaller.setFlowStateForTest(UpdateFlowState.Installing(info))

        // 1. STATUS_PENDING_USER_ACTION when app is not foreground -> posts confirmation notification
        val confirmIntent = Intent("android.content.pm.action.CONFIRM_INSTALL")
        val pendingActionBroadcast = Intent(UpdateInstaller.ACTION_INSTALL_RESULT).apply {
            putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
            putExtra(Intent.EXTRA_INTENT, confirmIntent)
        }
        UpdateInstallResultReceiver().onReceive(context, pendingActionBroadcast)

        val confirmNotif = Shadows.shadowOf(notificationManager)
            .getNotification(UpdateNotifier.INSTALL_CONFIRM_NOTIFICATION_ID)
        assertNotNull("Background pending confirmation must post notification", confirmNotif)
        assertNotNull("Confirmation notification must have a contentIntent", confirmNotif.contentIntent)
        assertTrue(UpdateInstaller.flowState.value is UpdateFlowState.Installing)

        // 2. STATUS_SUCCESS -> cleans up APK files and resets flowState to Idle
        val successBroadcast = Intent(UpdateInstaller.ACTION_INSTALL_RESULT).apply {
            putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_SUCCESS)
        }
        UpdateInstallResultReceiver().onReceive(context, successBroadcast)

        assertFalse("Cached APK should be cleaned up only after install success", dummyApk.exists())
        assertEquals(UpdateFlowState.Idle, UpdateInstaller.flowState.value)
    }

    @Test
    fun fix11And13_foregroundChannelNotDeletedAndPerPrayerTestUsesOwnChannel() = runBlocking {
        val initialFgId = NotificationHelper.recreateForegroundNotificationChannel(context, null)
        assertNotNull(notificationManager.getNotificationChannel(initialFgId))

        val nextFgId = NotificationHelper.recreateForegroundNotificationChannel(
            context,
            Uri.parse("content://settings/system/notification_sound")
        )
        assertNotEquals("Changing foreground channel sound must create a versioned channel ID", initialFgId, nextFgId)
        assertNotNull("Active foreground channel must NOT be deleted", notificationManager.getNotificationChannel(initialFgId))
        assertNotNull("New versioned foreground channel must exist", notificationManager.getNotificationChannel(nextFgId))

        val prayerChannelId = NotificationHelper.ensurePrayerChannelCreated(context, "İkindi", "VIBRATE", null)
        NotificationHelper.triggerTestNotificationWithDelay(
            context = context,
            delayMillis = 0L,
            prayerName = "İkindi",
            mode = "VIBRATE",
            soundUri = null,
            channelId = prayerChannelId
        )

        val dispatched = Shadows.shadowOf(notificationManager).getNotification(NotificationHelper.TEST_NOTIFICATION_ID)
        assertNotNull(dispatched)
        assertEquals(
            "Prayer test notification must use the prayer's own channel rather than CHANNEL_ID_PRAYER_REMINDER",
            prayerChannelId,
            dispatched.channelId
        )
        assertNotEquals(NotificationHelper.CHANNEL_ID_PRAYER_REMINDER, dispatched.channelId)
    }

    @Test
    fun fix12_appDatabaseHandlesPre10DestructiveFallbackAndV10ToV13Migrations() {
        val v9File = context.getDatabasePath("test_legacy_v9.db")
        v9File.parentFile?.mkdirs()
        v9File.delete()
        SQLiteDatabase.openOrCreateDatabase(v9File, null).use { sqlite ->
            sqlite.execSQL("CREATE TABLE legacy_table (id INTEGER PRIMARY KEY)")
            sqlite.version = 9
        }

        val migratedFromV9 = AppDatabase.configureBuilder(
            Room.databaseBuilder(context, AppDatabase::class.java, v9File.name)
                .allowMainThreadQueries()
        ).build()
        try {
            assertEquals(0, migratedFromV9.prayerDao().let { runBlocking { it.getCount() } })
        } finally {
            migratedFromV9.close()
            v9File.delete()
        }

        val v10File = context.getDatabasePath("test_migrate_v10.db")
        v10File.delete()
        // Bootstrap a real v13 DB first, then downgrade to v10 by dropping v11-13 tables & resetting user_version=10
        val seedV13 = AppDatabase.configureBuilder(
            Room.databaseBuilder(context, AppDatabase::class.java, v10File.name)
                .allowMainThreadQueries()
        ).build()
        runBlocking {
            seedV13.prayerDao().insertDays(
                listOf(
                    PrayerDayEntity("2026-06-10", "04:00", "05:30", "13:10", "17:00", "20:30", "22:10", "İstanbul", "Fatih")
                )
            )
        }
        seedV13.close()

        SQLiteDatabase.openOrCreateDatabase(v10File, null).use { sqlite ->
            sqlite.execSQL("DROP TABLE IF EXISTS `quran_text_pages`")
            sqlite.execSQL("DROP TABLE IF EXISTS `quran_text_surahs`")
            sqlite.execSQL("DROP TABLE IF EXISTS `prayer_tracking`")
            sqlite.execSQL("DROP TABLE IF EXISTS `daily_verse_cache`")
            sqlite.version = 10
        }

        val migratedFromV10 = AppDatabase.configureBuilder(
            Room.databaseBuilder(context, AppDatabase::class.java, v10File.name)
                .allowMainThreadQueries()
        ).build()
        try {
            val count = runBlocking { migratedFromV10.prayerDao().getCount() }
            assertEquals("Migration 10->13 must preserve existing prayer_days rows", 1, count)
        } finally {
            migratedFromV10.close()
            v10File.delete()
        }
    }
}
