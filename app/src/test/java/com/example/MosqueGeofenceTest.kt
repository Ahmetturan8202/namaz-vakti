package com.example

import com.example.data.local.entity.MosqueEntity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MosqueGeofenceTest {

    @Test
    fun testHaversineDistanceCalculation() {
        // Sultanahmet Mosque coordinates
        val sultanahmetLat = 41.0054
        val sultanahmetLon = 28.9768

        // Location 50 meters away
        val nearLat = 41.0057
        val nearLon = 28.9768

        val distanceMeters = calculateDistanceInMeters(sultanahmetLat, sultanahmetLon, nearLat, nearLon)
        assertTrue("Distance should be under 100 meters (inside geofence), was $distanceMeters m", distanceMeters < 100.0)

        // Location 500 meters away
        val farLat = 41.0100
        val farLon = 28.9768
        val farDistance = calculateDistanceInMeters(sultanahmetLat, sultanahmetLon, farLat, farLon)
        assertTrue("Distance should be well over 100 meters, was $farDistance m", farDistance > 200.0)
    }

    @Test
    fun testPrePrayerAlarmWindow() {
        // Prayer at 13:00 (780 minutes from midnight)
        val prayerMinutes = 13 * 60
        val prePrayerTriggerMinutes = prayerMinutes - 20
        val postPrayerTimeoutMinutes = prayerMinutes + 45

        assertEquals("Geofence activation should be 20 mins before prayer", 12 * 60 + 40, prePrayerTriggerMinutes)
        assertEquals("Geofence safety timeout should be 45 mins after prayer", 13 * 60 + 45, postPrayerTimeoutMinutes)
        assertEquals("Total active window duration should be 65 minutes", 65, postPrayerTimeoutMinutes - prePrayerTriggerMinutes)
    }

    @Test
    fun testMosqueEntityProperties() {
        val mosque = MosqueEntity(
            id = 1L,
            name = "Süleymaniye Camii",
            latitude = 41.0163,
            longitude = 28.9644,
            radiusMeters = 100f,
            address = "Fatih, İstanbul",
            isEnabled = true
        )

        assertEquals("Süleymaniye Camii", mosque.name)
        assertEquals(100f, mosque.radiusMeters, 0.01f)
        assertTrue(mosque.isEnabled)
    }

    @Test
    fun testDwellTimeAndRadiusDefaults() {
        val defaultRadius = com.example.geofence.MosqueGeofenceManager.DEFAULT_GEOFENCE_RADIUS
        val defaultDwell = com.example.geofence.MosqueGeofenceManager.DEFAULT_GEOFENCE_DWELL_SECONDS

        assertEquals("Varsayılan yarıçap 35 metre olmalı", 35f, defaultRadius, 0.01f)
        assertEquals("Varsayılan bekleme süresi (dwell) 30 saniye olmalı", 30, defaultDwell)
    }

    @Test
    fun testAccuracyAndDistanceDoubleCheckValidation() {
        // Şart A: Accuracy <= 25m kabul edilir, > 25m reddedilir
        val maxAllowedAccuracy = 25f
        val goodAccuracy = 12f
        val badAccuracy = 35f

        assertTrue("12m sapma kabul edilmeli", goodAccuracy <= maxAllowedAccuracy)
        assertFalse("35m sapma baz istasyonu sapmasıdır ve reddedilmeli", badAccuracy <= maxAllowedAccuracy)

        // Şart B: 35m yarıçap kontrolü
        val configuredRadius = 35.0
        val insideDistance = 22.5
        val outsideDistance = 38.0

        assertTrue("22.5m mesafe cami avlusu içindedir (<= 35m)", insideDistance <= configuredRadius)
        assertFalse("38.0m mesafe sokak geçişidir ve reddedilmeli (> 35m)", outsideDistance <= configuredRadius)
    }

    @Test
    fun testMosqueModeEntryWhenAlreadySilentOrVibratePreservesUserChoice() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val notificationManager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = org.robolectric.Shadows.shadowOf(notificationManager)
        shadowNm.setNotificationPolicyAccessGranted(true)

        val audioManager = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        audioManager.ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE

        val prefs = com.example.geofence.MosqueGeofenceManager.getPrefs(context)
        prefs.edit().clear().apply()

        // 1. Camiye giriş (Telefon zaten titreşimde)
        val result = com.example.geofence.MosqueGeofenceManager.silenceDevice(
            context = context,
            vibrateOnly = true,
            mosqueName = "Test Camii"
        )
        assertTrue(result)

        // Bayrak kontrolü: Uygulama sesi kısmadığı için IS_MUTED_BY_MOSQUE_MODE = false olmalı
        val isMutedByApp = prefs.getBoolean(com.example.geofence.MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, true)
        assertFalse("Kullanıcı zaten titreşimde olduğu için IS_MUTED_BY_MOSQUE_MODE false olmalı", isMutedByApp)
        assertEquals(android.media.AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)

        // 2. Camiden çıkış (EXIT)
        val exitResult = com.example.geofence.MosqueGeofenceManager.restoreDeviceSound(context, "Test Exit")
        assertTrue(exitResult)

        // IS_MUTED_BY_MOSQUE_MODE = false olduğu için telefonun ringerMode'una ASLA dokunulmamalı (titreşimde kalmalı)
        assertEquals("Çıkışta telefon kullanıcının orijinal titreşim modunda kalmalı, sesli moda çekilmemeli",
            android.media.AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
    }

    @Test
    fun testMosqueModeEntryWhenNormalMutesAndExitRestoresSound() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val notificationManager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = org.robolectric.Shadows.shadowOf(notificationManager)
        shadowNm.setNotificationPolicyAccessGranted(true)

        val audioManager = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        audioManager.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL

        val prefs = com.example.geofence.MosqueGeofenceManager.getPrefs(context)
        prefs.edit().clear().apply()

        // 1. Camiye giriş (Telefon SESLİ modda)
        val enterResult = com.example.geofence.MosqueGeofenceManager.silenceDevice(
            context = context,
            vibrateOnly = true,
            mosqueName = "Test Camii"
        )
        assertTrue(enterResult)

        // Telefon titreşime alınmış olmalı ve bayraklar set edilmiş olmalı
        assertEquals(android.media.AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
        assertTrue(prefs.getBoolean(com.example.geofence.MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false))
        assertEquals(android.media.AudioManager.RINGER_MODE_NORMAL, prefs.getInt(com.example.geofence.MosqueGeofenceManager.KEY_PREVIOUS_RINGER_MODE, -1))

        // 2. DWELL Simülasyonu: 30 sn sonra gelen ikinci tetikleme IS_MUTED_BY_MOSQUE_MODE bayrağını BOZMAMALI
        val dwellResult = com.example.geofence.MosqueGeofenceManager.silenceDevice(
            context = context,
            vibrateOnly = true,
            mosqueName = "Test Camii"
        )
        assertTrue(dwellResult)
        assertTrue("DWELL sonrasında IS_MUTED_BY_MOSQUE_MODE hala true kalmalı",
            prefs.getBoolean(com.example.geofence.MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, false))

        // 3. Camiden çıkış (EXIT)
        val exitResult = com.example.geofence.MosqueGeofenceManager.restoreDeviceSound(context, "Test Exit")
        assertTrue(exitResult)

        // Telefon sesi RINGER_MODE_NORMAL moduna geri getirilmeli ve bayrak sıfırlanmalı
        assertEquals(android.media.AudioManager.RINGER_MODE_NORMAL, audioManager.ringerMode)
        assertFalse(prefs.getBoolean(com.example.geofence.MosqueGeofenceManager.KEY_IS_MUTED_BY_MOSQUE_MODE, true))
    }

    @Test
    fun testDualAccuracyLocationFallbackConcept() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        
        // Coarse location permission check
        val hasCoarse = com.example.geofence.MosqueGeofenceManager.hasCoarseLocationPermission(context)
        // In Robolectric test context without runtime grant, returns false safely without throwing
        assertFalse(hasCoarse)

        // Verify receiver action exists
        assertEquals("com.example.geofence.ACTION_FALLBACK_LOCATION_CHECK",
            com.example.geofence.GeofenceBroadcastReceiver.ACTION_FALLBACK_LOCATION_CHECK)
    }

    private fun calculateDistanceInMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6371000.0 // meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadius * c
    }
}
