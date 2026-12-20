package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.test.core.app.ApplicationProvider
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.QuickSilenceBroadcastReceiver
import com.example.geofence.SilenceController
import com.example.widget.ComboPrayerWidgetProvider
import com.example.widget.KuranWidgetProvider
import com.example.widget.MiniSilenceWidgetProvider
import com.example.widget.PrayerTimesWidgetProvider
import com.example.widget.PrayerWidgetProvider
import com.example.widget.QuickSilenceWidgetProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SilenceControllerAndWidgetTest {

    private lateinit var context: Context
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        MosqueGeofenceManager.getPrefs(context).edit().clear().commit()
        notificationManager.cancelAll()
    }

    @Test
    fun silenceWithoutDndPermission_appliesVibrateAndPostsPermissionNotification() = runBlocking {
        val shadowNm = Shadows.shadowOf(notificationManager)
        shadowNm.setNotificationPolicyAccessGranted(false)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL

        val result = SilenceController.silence(context)

        assertTrue(result.silenced)
        assertTrue(result.usedVibrateFallbackDueToMissingDnd)
        assertTrue(result.missingBackgroundLocationPermission)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
        assertTrue(SilenceController.isSilencedOrLocked(context))
        assertFalse(SilenceController.isLocationPending(context))
        assertFalse(SilenceController.hasActiveExitGeofence(context))

        val dndPrompt = shadowNm.getNotification(SilenceController.NOTIFICATION_ID_DND_PERMISSION)
        assertNotNull("Expected DND permission prompt notification", dndPrompt)
        val shadowPi = Shadows.shadowOf(dndPrompt.contentIntent)
        assertEquals(
            Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,
            shadowPi.savedIntent.action
        )

        val bgPrompt = shadowNm.getNotification(SilenceController.NOTIFICATION_ID_BG_LOCATION_PERMISSION)
        assertNotNull("Expected background location prompt notification", bgPrompt)

        val statusNotification = shadowNm.getNotification(SilenceController.NOTIFICATION_ID_STATUS)
        assertNotNull("Expected status notification on Sessiz mod channel", statusNotification)
        assertEquals(SilenceController.CHANNEL_ID_SILENT_MODE, statusNotification.channelId)
    }

    @Test
    fun silenceWithFineOnlyWithoutBackgroundPermission_doesNotClaimAutoUnmuteAndClearsPending() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val shadowNm = Shadows.shadowOf(notificationManager)
        shadowNm.setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL

        val result = SilenceController.silence(context)

        assertTrue(result.silenced)
        assertTrue(result.missingBackgroundLocationPermission)
        assertFalse(result.locationLocked)
        assertFalse(result.locationPending)
        assertFalse(SilenceController.isLocationPending(context))
        assertFalse(SilenceController.hasActiveExitGeofence(context))
        assertFalse(
            "Message must not claim auto-unmute on exit when background location is missing",
            result.message.contains("uzaklaşınca ses açılacak", ignoreCase = true)
        )
        assertNotNull(shadowNm.getNotification(SilenceController.NOTIFICATION_ID_BG_LOCATION_PERMISSION))
    }

    @Test
    fun silenceWithFineAndBackgroundPermissions_marksLocationPendingUntilGeofenceCompletes() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION
        )
        val shadowNm = Shadows.shadowOf(notificationManager)
        shadowNm.setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL

        val result = SilenceController.silence(context)

        assertTrue(result.silenced)
        assertFalse(result.missingBackgroundLocationPermission)
        assertTrue(result.locationPending)
        assertTrue(SilenceController.isLocationPending(context))
    }

    @Test
    fun silenceWithDndPermission_appliesSilentModeUnlessVibratePreferred() = runBlocking {
        val shadowNm = Shadows.shadowOf(notificationManager)
        shadowNm.setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL

        val result = SilenceController.silence(context)

        assertTrue(result.silenced)
        assertFalse(result.usedVibrateFallbackDueToMissingDnd)
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)
        assertEquals(AudioManager.RINGER_MODE_SILENT, result.appliedMode)
    }

    @Test
    fun silenceWithVibratePreference_appliesVibrateEvenWhenDndGranted() = runBlocking {
        val shadowNm = Shadows.shadowOf(notificationManager)
        shadowNm.setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        SilenceController.setVibrateOnlyPreference(context, true)

        val result = SilenceController.silence(context)

        assertTrue(result.silenced)
        assertFalse(result.usedVibrateFallbackDueToMissingDnd)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
    }

    @Test
    fun unmute_restoresPreviousRingerModeAndClearsFlags() = runBlocking {
        val shadowNm = Shadows.shadowOf(notificationManager)
        shadowNm.setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL

        SilenceController.silence(context)
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)

        // Calling silence a second time must not overwrite saved NORMAL mode
        SilenceController.silence(context)

        val unmuteResult = SilenceController.unmute(context)

        assertTrue(unmuteResult.restored)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audioManager.ringerMode)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, unmuteResult.restoredMode)
        assertFalse(SilenceController.isSilencedOrLocked(context))
        assertFalse(SilenceController.isLocationPending(context))
    }

    @Test
    fun allGlanceWidgetReceivers_doNotOverrideOnReceive() {
        val receiverClasses = listOf(
            QuickSilenceWidgetProvider::class.java,
            MiniSilenceWidgetProvider::class.java,
            KuranWidgetProvider::class.java,
            ComboPrayerWidgetProvider::class.java,
            PrayerTimesWidgetProvider::class.java,
            PrayerWidgetProvider::class.java
        )

        for (clazz in receiverClasses) {
            assertTrue(
                "${clazz.simpleName} must extend GlanceAppWidgetReceiver",
                GlanceAppWidgetReceiver::class.java.isAssignableFrom(clazz)
            )
            val declaredOnReceive = clazz.declaredMethods.any { it.name == "onReceive" }
            assertFalse(
                "${clazz.simpleName} must NOT override onReceive to avoid double goAsync() crash",
                declaredOnReceive
            )
        }
    }

    @Test
    fun quickSilenceBroadcastReceiver_isNotExportedInManifest() {
        val component = ComponentName(context, QuickSilenceBroadcastReceiver::class.java)
        val info = context.packageManager.getReceiverInfo(component, 0)
        assertFalse("QuickSilenceBroadcastReceiver must have android:exported=false", info.exported)
    }
}
