package com.example

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlarmFullScreenHelper
import com.example.alarm.OemFamily
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.FeatureTourTargetScreen
import com.example.notification.NotificationHelper
import com.example.service.AlarmService
import com.example.ui.components.FullScreenIntentWarningCard
import com.example.ui.components.OemAlarmGuidanceCard
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlarmFullScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aggressiveAlarmChannel_usesVersionedV2Id_importanceHigh_andDeletesLegacyChannel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Simulate legacy channel created previously with lower importance
        nm.createNotificationChannel(
            NotificationChannel(
                NotificationHelper.CHANNEL_ID_AGGRESSIVE_LEGACY,
                "Eski Alarm",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        assertNotNull(nm.getNotificationChannel(NotificationHelper.CHANNEL_ID_AGGRESSIVE_LEGACY))

        val createdId = NotificationHelper.ensureAggressiveAlarmChannelCreated(context)

        assertEquals("alarm_fullscreen_v2", createdId)
        assertEquals("alarm_fullscreen_v2", AlarmService.CHANNEL_ID)
        assertNull(nm.getNotificationChannel(NotificationHelper.CHANNEL_ID_AGGRESSIVE_LEGACY))

        val channel = nm.getNotificationChannel("alarm_fullscreen_v2")
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertEquals(Notification.VISIBILITY_PUBLIC, channel.lockscreenVisibility)
    }

    @Test
    fun prayerNotificationChannels_useV2Ids_importanceHigh_andDeleteLegacy() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        nm.createNotificationChannel(
            NotificationChannel(
                NotificationHelper.CHANNEL_ID_PRAYER_REMINDER_LEGACY,
                "Eski Vakit",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )

        NotificationHelper.recreateStandardNotificationChannel(context)
        assertNull(nm.getNotificationChannel(NotificationHelper.CHANNEL_ID_PRAYER_REMINDER_LEGACY))
        val stdChannel = nm.getNotificationChannel(NotificationHelper.CHANNEL_ID_PRAYER_REMINDER)
        assertNotNull(stdChannel)
        assertTrue(stdChannel.id.endsWith("_v2"))
        assertEquals(NotificationManager.IMPORTANCE_HIGH, stdChannel.importance)
        assertEquals(Notification.VISIBILITY_PUBLIC, stdChannel.lockscreenVisibility)

        val fajrSoundId = NotificationHelper.ensurePrayerChannelCreated(context, "İmsak", "SOUND", null)
        assertTrue(fajrSoundId.endsWith("_v2"))
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(fajrSoundId).importance)

        val fajrVibrateId = NotificationHelper.ensurePrayerChannelCreated(context, "İmsak", "VIBRATE", null)
        assertTrue(fajrVibrateId.endsWith("_v2"))
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(fajrVibrateId).importance)
    }

    @Test
    @Config(shadows = [DeniedFullScreenIntentNotificationManagerShadow::class])
    fun canUseFullScreenIntentFalse_showsWarningState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(AlarmFullScreenHelper.canUseFullScreenIntent(context))
        assertTrue(AlarmFullScreenHelper.shouldShowFullScreenIntentWarning(context))

        var grantClicked = false
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                FullScreenIntentWarningCard(onGrantClick = { grantClicked = true })
            }
        }
        composeTestRule.onNodeWithTag("full_screen_intent_warning_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alarm çaldığında ekranın açılması için izin gerekli").assertIsDisplayed()
        composeTestRule.onNodeWithTag("full_screen_intent_grant_button").performClick()
        assertTrue(grantClicked)
    }

    @Test
    fun scheduleTestAggressiveAlarm_setsAlarmClockTenSecondsAhead() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)

        val beforeMs = System.currentTimeMillis()
        NotificationHelper.scheduleTestAggressiveAlarm(context)
        val afterMs = System.currentTimeMillis()

        val alarmClock = alarmManager.nextAlarmClock
        assertNotNull("Expected AlarmClockInfo from setAlarmClock", alarmClock)
        val deltaFromBefore = alarmClock!!.triggerTime - beforeMs
        val deltaFromAfter = alarmClock.triggerTime - afterMs
        assertTrue(
            "Expected ~10s delay, got beforeDelta=$deltaFromBefore afterDelta=$deltaFromAfter",
            deltaFromBefore >= 9_000L && deltaFromAfter <= 12_000L
        )
        assertNotNull("Expected scheduled test alarm in ShadowAlarmManager", shadowAlarmManager.peekNextScheduledAlarm())
    }

    @Test
    fun oemGuidance_detectsMajorManufacturersAndRendersCard() {
        assertEquals(OemFamily.HUAWEI_HONOR, AlarmFullScreenHelper.detectOemFamily("HUAWEI"))
        assertEquals(OemFamily.HUAWEI_HONOR, AlarmFullScreenHelper.detectOemFamily("HONOR"))
        assertEquals(OemFamily.XIAOMI, AlarmFullScreenHelper.detectOemFamily("Xiaomi"))
        assertEquals(OemFamily.XIAOMI, AlarmFullScreenHelper.detectOemFamily("Redmi"))
        assertEquals(OemFamily.XIAOMI, AlarmFullScreenHelper.detectOemFamily("POCO"))
        assertEquals(OemFamily.OPPO_REALME, AlarmFullScreenHelper.detectOemFamily("OPPO"))
        assertEquals(OemFamily.OPPO_REALME, AlarmFullScreenHelper.detectOemFamily("realme"))
        assertEquals(OemFamily.VIVO, AlarmFullScreenHelper.detectOemFamily("vivo"))
        assertEquals(OemFamily.ONEPLUS, AlarmFullScreenHelper.detectOemFamily("OnePlus"))
        assertEquals(OemFamily.SAMSUNG, AlarmFullScreenHelper.detectOemFamily("samsung"))
        assertFalse(AlarmFullScreenHelper.needsOemAlarmGuide("Google"))

        var settingsClicked = false
        var batteryClicked = false
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                OemAlarmGuidanceCard(
                    isIgnoringBattery = false,
                    manufacturer = "Xiaomi",
                    onOpenOemSettings = { settingsClicked = true },
                    onRequestBattery = { batteryClicked = true }
                )
            }
        }
        composeTestRule.onNodeWithTag("oem_alarm_guidance_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alarm ekranı açılmıyorsa (Xiaomi / Redmi / Poco)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("oem_alarm_settings_button").performClick()
        composeTestRule.onNodeWithTag("oem_battery_button").performClick()
        assertTrue(settingsClicked)
        assertTrue(batteryClicked)
    }

    @Test
    fun featureTour_includesVersion106EntryTargetingSettingsTestAlarm() {
        val upgrade = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 105,
            currentVersionCode = 106,
            isFreshInstall = false
        )
        assertEquals(1, upgrade.size)
        val entry = upgrade.first()
        assertEquals(106, entry.versionCode)
        assertEquals(FeatureTourTargetScreen.SETTINGS, entry.targetScreen)
        assertEquals(FeatureTourCatalog.ANCHOR_TEST_ALARM_BUTTON, entry.targetKey)
    }

    @Implements(NotificationManager::class)
    class DeniedFullScreenIntentNotificationManagerShadow {
        @Implementation
        fun canUseFullScreenIntent(): Boolean = false
    }
}
