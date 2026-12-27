package com.example

import android.app.NotificationManager
import android.content.Context
import android.location.Location
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.entity.MosqueEntity
import com.example.geofence.GeofenceBroadcastReceiver
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.MosqueGeofenceManager.MosqueLocationMatch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Camiye 115 m uzaktaki evde telefonun kendi kendine sessize alınması hatası (27.12.2026). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MosqueHomeSilenceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val mgr = MosqueGeofenceManager
    private val now = System.currentTimeMillis()
    private val metersPerDegree = 111_195.0
    private val audio get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun mosque(id: Long, northMeters: Double = 0.0) = MosqueEntity(
        id = id, name = "Cami $id", latitude = 41.0 + northMeters / metersPerDegree, longitude = 29.0
    )

    private fun at(northMeters: Double, acc: Float) = Location("test").apply {
        latitude = 41.0 + northMeters / metersPerDegree
        longitude = 29.0
        accuracy = acc
        time = now
    }

    @Before
    fun setUp() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        mgr.getPrefs(context).edit().clear().commit()
        runBlocking {
            val dao = AppDatabase.getInstance(context).mosqueDao()
            dao.getAllMosques().forEach { dao.delete(it) }
            listOf(mosque(1L), mosque(2L, 240.0), mosque(3L, 5000.0)).forEach { dao.insert(it) }
        }
    }

    @Test
    fun home115MetersAwayIsNeverInside() {
        for (acc in listOf(5f, 13.5f, 35f, 50f, 80f, 150f)) {
            val match = mgr.evaluateMosqueLocation(at(115.0, acc), listOf(mosque(1L)), 80f, now)
            assertFalse("sapma $acc", match is MosqueLocationMatch.Inside)
        }
        assertEquals(
            "Net konumda ev cami dışı sayılmalı ki ses geri açılsın",
            MosqueLocationMatch.Outside,
            mgr.evaluateMosqueLocation(at(115.0, 13.5f), listOf(mosque(1L)), 80f, now)
        )
    }

    @Test
    fun insideTheMosqueStillMatches() {
        for (acc in listOf(5f, 20f, 50f)) {
            val match = mgr.evaluateMosqueLocation(at(30.0, acc), listOf(mosque(1L)), 80f, now)
            assertTrue("sapma $acc", match is MosqueLocationMatch.Inside)
        }
    }

    @Test
    fun geofenceEventIsCheckedAgainstLocation() {
        val m = mosque(1L)
        fun target(loc: Location?, dwell: Boolean) =
            GeofenceBroadcastReceiver.resolveGeofenceTarget(loc, m, listOf(m), 80f, dwell, now)
        assertNull(target(at(115.0, 13.5f), true))
        assertNull(target(at(90.0, 30f), true))
        assertNull("Yalnız giriş olayı belirsiz konumla yetmez", target(null, false))
        assertEquals(1L, target(null, true)?.id)
        assertEquals(1L, target(at(20.0, 100f), true)?.id)
        assertEquals(1L, target(at(20.0, 20f), false)?.id)
    }

    @Test
    fun soundOpenedFromPhoneKeysHoldsForNearbyMosquesToo() = runBlocking {
        assertTrue(mgr.silenceDevice(context, true, "Cami 1", mosqueId = 1L))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL

        assertFalse("aynı cami", mgr.mayAutoSilence(context, mosque(1L), at(10.0, 10f), now))
        assertFalse("240 m ötedeki cami", mgr.mayAutoSilence(context, mosque(2L, 240.0), at(240.0, 10f), now))
        assertTrue("5 km ötedeki cami", mgr.mayAutoSilence(context, mosque(3L, 5000.0), at(5000.0, 10f), now))
        assertTrue("91 dk sonra", mgr.mayAutoSilence(context, mosque(1L), at(10.0, 10f), now + 91 * 60_000L))
        assertFalse(mgr.isDeviceSilenced(context))
    }

    @Test
    fun appMuteIsNotMistakenForUserUnmute() {
        assertTrue(mgr.silenceDevice(context, true, "Cami 1", mosqueId = 1L))
        assertFalse(mgr.noteUnmuteOutsideApp(context, now))
        assertTrue(mgr.isDeviceSilenced(context))
    }

    @Test
    fun savedHomeIsExcludedButMosqueIsNot() = runBlocking {
        val m = mosque(1L)
        mgr.addNoSilenceZone(context, at(60.0, 5f).latitude, 29.0)
        assertFalse("evde", mgr.mayAutoSilence(context, m, at(60.0, 10f), now))
        assertTrue("camide", mgr.mayAutoSilence(context, m, at(5.0, 10f), now))
        assertFalse("konum bilinmiyor", mgr.mayAutoSilence(context, m, null, now))
        mgr.addNoSilenceZone(context, at(62.0, 5f).latitude, 29.0)
        assertEquals("Aynı yer iki kez kaydedilmez", 1, mgr.getNoSilenceZones(context).size)
        mgr.clearNoSilenceZones(context)
        assertTrue(mgr.mayAutoSilence(context, m, at(60.0, 10f), now))
    }

    @Test
    fun activeNotificationOffersBothButtons() {
        assertTrue(mgr.silenceDevice(context, true, "Cami 1", mosqueId = 1L))
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = shadowOf(nm).getNotification(MosqueGeofenceManager.NOTIFICATION_ID_MOSQUE_ACTIVE)
        assertEquals(listOf("Sesi aç", "Burada sessize alma"), n.actions.map { it.title.toString() })
    }

    @Test
    fun whatsNew_announcesFix() {
        val entries = FeatureTourCatalog.entriesForUpgrade(117, 118, isFreshInstall = false)
        assertEquals(listOf("mosque_no_silence_v118"), entries.map { it.id })
    }
}
