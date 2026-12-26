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

        assertEquals("Varsayılan yarıçap 100 metre olmalı", 100f, defaultRadius, 0.01f)
        assertEquals("Varsayılan bekleme süresi (dwell) 30 saniye olmalı", 30, defaultDwell)
    }

    @Test
    fun testAccuracyAndDistanceDoubleCheckValidation() {
        val now = 1_700_000_000_000L
        val mosque = MosqueEntity(
            id = 1L,
            name = "Test Camii",
            latitude = 41.0054,
            longitude = 28.9768,
            radiusMeters = 100f,
            isEnabled = true
        )

        // Accuracy > 150m rejected
        val badAccLoc = android.location.Location("test").apply {
            latitude = 41.0054
            longitude = 28.9768
            accuracy = 151f
            time = now
        }
        assertNull(
            "151m sapma reddedilmeli",
            com.example.geofence.MosqueGeofenceManager.findMatchingMosque(badAccLoc, listOf(mosque), 100f, now)
        )

        // Location older than 3 minutes rejected
        val staleLoc = android.location.Location("test").apply {
            latitude = 41.0054
            longitude = 28.9768
            accuracy = 15f
            time = now - (3 * 60 * 1000L + 1000L)
        }
        assertNull(
            "3 dakikadan eski konum reddedilmeli",
            com.example.geofence.MosqueGeofenceManager.findMatchingMosque(staleLoc, listOf(mosque), 100f, now)
        )

        // Effective radius = configuredRadius(100) + min(accuracy=80, 50) = 150m
        // ~130m north (~0.00117 deg) should match
        val insideEffective = android.location.Location("test").apply {
            latitude = 41.0054 + 0.00117
            longitude = 28.9768
            accuracy = 80f
            time = now
        }
        assertEquals(
            mosque.id,
            com.example.geofence.MosqueGeofenceManager.findMatchingMosque(insideEffective, listOf(mosque), 100f, now)?.id
        )

        // ~180m north (~0.00162 deg) exceeds capped effectiveRadius (150m) and should be rejected
        val outsideEffective = android.location.Location("test").apply {
            latitude = 41.0054 + 0.00162
            longitude = 28.9768
            accuracy = 120f
            time = now
        }
        assertNull(
            "Efektif yarıçapı (100+50=150m) aşan konum reddedilmeli",
            com.example.geofence.MosqueGeofenceManager.findMatchingMosque(outsideEffective, listOf(mosque), 100f, now)
        )
    }

    @Test
    fun testFindMatchingMosqueSelectsClosestMosque() {
        val now = 1_700_000_000_000L
        val closer = MosqueEntity(id = 10L, name = "Yakın Cami", latitude = 41.0055, longitude = 28.9768)
        val farther = MosqueEntity(id = 20L, name = "Uzak Cami", latitude = 41.0061, longitude = 28.9768)
        val loc = android.location.Location("test").apply {
            latitude = 41.0054
            longitude = 28.9768
            accuracy = 10f
            time = now
        }

        val matched = com.example.geofence.MosqueGeofenceManager.findMatchingMosque(
            location = loc,
            mosques = listOf(farther, closer),
            configuredRadius = 100f,
            nowMillis = now
        )
        assertEquals(10L, matched?.id)
    }

    @Test
    fun testGeofenceRadiusOneTimeUpgradeV2() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = com.example.geofence.MosqueGeofenceManager.getPrefs(context)

        // Case 1: legacy radius < 100f upgrades to 100f once, then user change to 60f sticks
        prefs.edit().clear()
            .putFloat(com.example.geofence.MosqueGeofenceManager.KEY_GEOFENCE_RADIUS, 35f)
            .commit()
        assertEquals(100f, com.example.geofence.MosqueGeofenceManager.getGeofenceRadius(context), 0.01f)
        assertTrue(prefs.getBoolean(com.example.geofence.MosqueGeofenceManager.KEY_UPGRADED_DEFAULT_RADIUS_V2, false))

        com.example.geofence.MosqueGeofenceManager.setGeofenceRadius(context, 60f)
        assertEquals(60f, com.example.geofence.MosqueGeofenceManager.getGeofenceRadius(context), 0.01f)

        // Case 2: legacy radius >= 100f is preserved
        prefs.edit().clear()
            .putFloat(com.example.geofence.MosqueGeofenceManager.KEY_GEOFENCE_RADIUS, 150f)
            .commit()
        assertEquals(150f, com.example.geofence.MosqueGeofenceManager.getGeofenceRadius(context), 0.01f)
    }

    @Test
    fun testEvaluateMuteDecisionAllBranches() {
        val mgr = com.example.geofence.MosqueGeofenceManager
        val t0 = 1_700_000_000_000L

        // Normal mute
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MuteDecision.MUTE,
            mgr.evaluateMuteDecision(false, android.media.AudioManager.RINGER_MODE_NORMAL, -1L, 1L, 0L, t0)
        )
        // Already muted by app while silent/vibrate
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MuteDecision.ALREADY_MUTED,
            mgr.evaluateMuteDecision(true, android.media.AudioManager.RINGER_MODE_VIBRATE, 1L, 1L, t0, t0 + 10_000L)
        )
        // User already silent/vibrate (not muted by app)
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MuteDecision.MUTE,
            mgr.evaluateMuteDecision(false, android.media.AudioManager.RINGER_MODE_SILENT, -1L, 1L, 0L, t0)
        )
        // Same mosque unmuted by user within 90 min -> skip
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MuteDecision.SKIP_USER_UNMUTED,
            mgr.evaluateMuteDecision(true, android.media.AudioManager.RINGER_MODE_NORMAL, 5L, 5L, t0, t0 + 45 * 60_000L)
        )
        // Same mosque after 90 min -> re-mute
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MuteDecision.MUTE,
            mgr.evaluateMuteDecision(true, android.media.AudioManager.RINGER_MODE_NORMAL, 5L, 5L, t0, t0 + 91 * 60_000L)
        )
        // Different mosque within 90 min -> re-mute
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MuteDecision.MUTE,
            mgr.evaluateMuteDecision(true, android.media.AudioManager.RINGER_MODE_NORMAL, 5L, 6L, t0, t0 + 10 * 60_000L)
        )
        // Force silence bypasses skip
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MuteDecision.MUTE,
            mgr.evaluateMuteDecision(true, android.media.AudioManager.RINGER_MODE_NORMAL, 5L, 5L, t0, t0 + 10 * 60_000L, forceSilence = true)
        )
    }

    @Test
    fun testManualUnmutePreventsImmediateResilenceWithin90Minutes() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        am.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        val prefs = com.example.geofence.MosqueGeofenceManager.getPrefs(context)
        prefs.edit().clear().commit()

        assertTrue(com.example.geofence.MosqueGeofenceManager.silenceDevice(context, true, "Merkez Camii", mosqueId = 42L))
        assertEquals(android.media.AudioManager.RINGER_MODE_VIBRATE, am.ringerMode)

        com.example.geofence.MosqueGeofenceManager.recordManualUnmute(context)
        assertTrue(com.example.geofence.MosqueGeofenceManager.restoreDeviceSound(context, "Manuel"))
        assertEquals(android.media.AudioManager.RINGER_MODE_NORMAL, am.ringerMode)

        // Fallback check for same mosque within 90m must NOT re-mute
        assertFalse(com.example.geofence.MosqueGeofenceManager.silenceDevice(context, true, "Merkez Camii", mosqueId = 42L))
        assertEquals(android.media.AudioManager.RINGER_MODE_NORMAL, am.ringerMode)

        // Different mosque should still mute
        assertTrue(com.example.geofence.MosqueGeofenceManager.silenceDevice(context, true, "Diğer Camii", mosqueId = 99L))
        assertEquals(android.media.AudioManager.RINGER_MODE_VIBRATE, am.ringerMode)
    }

    @Test
    fun testInsideMosqueIdsAndTempLockRestore() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val mgr = com.example.geofence.MosqueGeofenceManager
        mgr.getPrefs(context).edit().clear().commit()

        mgr.addInsideMosqueId(context, "mosque_1")
        mgr.addInsideMosqueId(context, "mosque_2")
        assertEquals(setOf("mosque_1", "mosque_2"), mgr.getInsideMosqueIds(context))

        mgr.removeInsideMosqueId(context, "mosque_1")
        assertEquals(setOf("mosque_2"), mgr.getInsideMosqueIds(context))

        mgr.clearInsideMosqueIds(context)
        assertTrue(mgr.getInsideMosqueIds(context).isEmpty())

        // Temp location lock blocks restoreDeviceSound
        val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        am.ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE
        mgr.getPrefs(context).edit()
            .putBoolean(mgr.KEY_IS_MUTED_BY_MOSQUE_MODE, true)
            .putInt(mgr.KEY_PREVIOUS_RINGER_MODE, android.media.AudioManager.RINGER_MODE_NORMAL)
            .putBoolean(mgr.KEY_IS_TEMP_LOCATION_LOCKED, true)
            .commit()

        assertFalse(mgr.restoreDeviceSound(context, "Geofence EXIT"))
        assertEquals(android.media.AudioManager.RINGER_MODE_VIBRATE, am.ringerMode)
    }

    @Test
    fun testDiagnosticStatusAndDailyPermissionWarning() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val mgr = com.example.geofence.MosqueGeofenceManager
        mgr.getPrefs(context).edit().clear().commit()

        assertNull(mgr.getLastDiagnosticStatus(context))
        mgr.recordDiagnosticStatus(context, "Fatih Camii", "Sessize alındı")
        val status = mgr.getLastDiagnosticStatus(context)
        assertNotNull(status)
        assertEquals("Fatih Camii", status!!.mosqueName)
        assertEquals("Sessize alındı", status.result)
        assertTrue(status.timestamp > 0L)

        // Daily permission warning fires once per day
        val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = org.robolectric.Shadows.shadowOf(nm)
        shadowNm.setNotificationPolicyAccessGranted(false)
        nm.cancelAll()

        mgr.checkAndNotifyMissingPermissionsDaily(context)
        assertNotNull(shadowNm.getNotification(mgr.NOTIFICATION_ID_PERMISSION_WARN))

        nm.cancelAll()
        mgr.checkAndNotifyMissingPermissionsDaily(context)
        assertNull("Aynı gün ikinci kez izin uyarı bildirimi atılmamalı", shadowNm.getNotification(mgr.NOTIFICATION_ID_PERMISSION_WARN))
    }

    @Test
    fun testAlarmSchedulerFallbackAlarmsScheduleAndCancel() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val am = context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager
        val shadowAm = org.robolectric.Shadows.shadowOf(am)
        shadowAm.scheduledAlarms.clear()

        val prefs = com.example.geofence.MosqueGeofenceManager.getPrefs(context)
        prefs.edit().clear().commit()

        val today = com.example.data.local.entity.PrayerDayEntity(
            date = "2026-06-15",
            fajr = "04:10",
            sunrise = "05:45",
            dhuhr = "13:10",
            asr = "17:05",
            maghrib = "20:35",
            isha = "22:05",
            city = "İstanbul",
            district = "Fatih"
        )
        val settings = com.example.data.local.entity.AlarmSettingsEntity(mosqueModeEnabled = true)
        val nowMillis = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.JUNE, 15, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // No registered geofences -> no fallback alarms scheduled
        com.example.alarm.AlarmScheduler.scheduleMosqueModeAlarms(
            context, am, today, settings, mapOf(today.date to today), nowMillis = nowMillis
        )
        assertFalse(shadowAm.scheduledAlarms.any {
            org.robolectric.Shadows.shadowOf(it.operation).requestCode >= com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_FALLBACK_BASE
        })

        // With override true -> fallback alarms (6100..6114) scheduled
        shadowAm.scheduledAlarms.clear()
        com.example.alarm.AlarmScheduler.scheduleMosqueModeAlarms(
            context, am, today, settings, mapOf(today.date to today), nowMillis = nowMillis, hasActiveMosquesOverride = true
        )
        val fallbackAlarms = shadowAm.scheduledAlarms.filter {
            val rc = org.robolectric.Shadows.shadowOf(it.operation).requestCode
            rc in com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_FALLBACK_BASE..(com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_FALLBACK_BASE + 15)
        }
        assertEquals(15, fallbackAlarms.size)

        // Cancelling removes all preparation and fallback alarms
        com.example.alarm.AlarmScheduler.cancelAllMosqueModeAlarms(context, am)
        val remaining = shadowAm.scheduledAlarms.filter {
            val rc = org.robolectric.Shadows.shadowOf(it.operation).requestCode
            rc in com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_BASE..(com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_FALLBACK_BASE + 15)
        }
        assertTrue(remaining.isEmpty())
    }

    @Test
    fun testTimeoutAndManualRestoreKeepRegisteredGeofences() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        am.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        val prefs = com.example.geofence.MosqueGeofenceManager.getPrefs(context)
        prefs.edit().clear()
            .putStringSet(com.example.geofence.MosqueGeofenceManager.KEY_REGISTERED_GEOFENCE_IDS, setOf("mosque_7"))
            .commit()

        com.example.geofence.MosqueGeofenceManager.silenceDevice(context, true, "Test Camii", mosqueId = 7L)
        com.example.geofence.MosqueGeofenceManager.addInsideMosqueId(context, "mosque_7")

        // 1. Timeout restores sound, clears inside IDs, keeps registered geofences
        com.example.geofence.MosqueModeAlarmReceiver().onReceive(
            context,
            android.content.Intent(com.example.geofence.MosqueModeAlarmReceiver.ACTION_MOSQUE_MODE_TIMEOUT)
        )
        kotlinx.coroutines.delay(250L)
        assertEquals(android.media.AudioManager.RINGER_MODE_NORMAL, am.ringerMode)
        assertTrue(com.example.geofence.MosqueGeofenceManager.getInsideMosqueIds(context).isEmpty())
        assertEquals(
            setOf("mosque_7"),
            prefs.getStringSet(com.example.geofence.MosqueGeofenceManager.KEY_REGISTERED_GEOFENCE_IDS, emptySet())
        )

        // 2. Manual restore keeps registered geofences and records manual unmute for mosque_7
        com.example.geofence.MosqueGeofenceManager.silenceDevice(context, true, "Test Camii", mosqueId = 7L)
        com.example.geofence.MosqueModeAlarmReceiver().onReceive(
            context,
            android.content.Intent(com.example.geofence.MosqueModeAlarmReceiver.ACTION_MANUAL_RESTORE_SOUND)
        )
        kotlinx.coroutines.delay(250L)
        assertEquals(android.media.AudioManager.RINGER_MODE_NORMAL, am.ringerMode)
        assertEquals(
            setOf("mosque_7"),
            prefs.getStringSet(com.example.geofence.MosqueGeofenceManager.KEY_REGISTERED_GEOFENCE_IDS, emptySet())
        )
        assertEquals(7L, prefs.getLong(com.example.geofence.MosqueGeofenceManager.KEY_MANUAL_UNMUTE_MOSQUE_ID, -1L))
        assertTrue(prefs.getLong(com.example.geofence.MosqueGeofenceManager.KEY_MANUAL_UNMUTE_TIME_MILLIS, 0L) > 0L)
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
    fun testEvaluateMosqueLocationThreeStates() {
        val mgr = com.example.geofence.MosqueGeofenceManager
        val now = 1_700_000_000_000L
        val mosque = MosqueEntity(id = 1L, name = "Merkez Camii", latitude = 41.0054, longitude = 28.9768, radiusMeters = 100f)

        // Accuracy > 150m -> Unusable (must NOT be Outside)
        val highAccLoc = android.location.Location("test").apply {
            latitude = 41.0054
            longitude = 28.9768
            accuracy = 151f
            time = now
        }
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MosqueLocationMatch.Unusable,
            mgr.evaluateMosqueLocation(highAccLoc, listOf(mosque), 100f, now)
        )

        // Age > 3 min -> Unusable
        val staleLoc = android.location.Location("test").apply {
            latitude = 41.0500
            longitude = 28.9768
            accuracy = 10f
            time = now - (3 * 60 * 1000L + 1000L)
        }
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MosqueLocationMatch.Unusable,
            mgr.evaluateMosqueLocation(staleLoc, listOf(mosque), 100f, now)
        )

        // Inside: distance <= 100 + min(80, 50) = 150m (~120m north)
        val insideLoc = android.location.Location("test").apply {
            latitude = 41.0054 + 0.00108
            longitude = 28.9768
            accuracy = 80f
            time = now
        }
        val insideRes = mgr.evaluateMosqueLocation(insideLoc, listOf(mosque), 100f, now)
        assertTrue(insideRes is com.example.geofence.MosqueGeofenceManager.MosqueLocationMatch.Inside && insideRes.mosque.id == 1L)

        // Uncertain band: acc = 120m -> inside <= 150m, outside > 100 + 120 + 50 = 270m
        // ~220m north (~0.00198 deg) must be Unusable (not Outside!)
        val uncertainLoc = android.location.Location("test").apply {
            latitude = 41.0054 + 0.00198
            longitude = 28.9768
            accuracy = 120f
            time = now
        }
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MosqueLocationMatch.Unusable,
            mgr.evaluateMosqueLocation(uncertainLoc, listOf(mosque), 100f, now)
        )

        // Clearly outside: ~320m north (~0.00288 deg) > 270m
        val outsideLoc = android.location.Location("test").apply {
            latitude = 41.0054 + 0.00288
            longitude = 28.9768
            accuracy = 120f
            time = now
        }
        assertEquals(
            com.example.geofence.MosqueGeofenceManager.MosqueLocationMatch.Outside,
            mgr.evaluateMosqueLocation(outsideLoc, listOf(mosque), 100f, now)
        )
    }

    @Test
    fun testResolveNextFallbackTriggerMillisAndIndependentSchedule() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val am = context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager
        val shadowAm = org.robolectric.Shadows.shadowOf(am)

        val today = com.example.data.local.entity.PrayerDayEntity(
            date = "2026-06-15",
            fajr = "04:10",
            sunrise = "05:45",
            dhuhr = "13:00",
            asr = "17:05",
            maghrib = "20:35",
            isha = "22:05",
            city = "İstanbul",
            district = "Fatih"
        )
        val tomorrow = today.copy(date = "2026-06-16", dhuhr = "13:00")
        val daysMap = mapOf(today.date to today, tomorrow.date to tomorrow)
        val settings = com.example.data.local.entity.AlarmSettingsEntity(mosqueModeEnabled = true)

        fun ts(day: Int, hour: Int, minute: Int, second: Int = 0): Long = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.JUNE, day, hour, minute, second)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Case 1: Dhuhr 13:00, called at 12:40:05 -> all 3 today (12:55, 13:05, 13:15)
        val at124005 = ts(15, 12, 40, 5)
        assertEquals(ts(15, 12, 55), com.example.alarm.AlarmScheduler.resolveNextFallbackTriggerMillis(today, daysMap, { it.dhuhr }, -5, at124005))
        assertEquals(ts(15, 13, 5), com.example.alarm.AlarmScheduler.resolveNextFallbackTriggerMillis(today, daysMap, { it.dhuhr }, 5, at124005))
        assertEquals(ts(15, 13, 15), com.example.alarm.AlarmScheduler.resolveNextFallbackTriggerMillis(today, daysMap, { it.dhuhr }, 15, at124005))

        shadowAm.scheduledAlarms.clear()
        // Simulate prep alarm just fired for Öğle (index 1) at 12:40:05
        com.example.alarm.AlarmScheduler.scheduleMosqueModeAlarms(
            context, am, today, settings, daysMap, justTriggeredPrayerName = "Öğle", nowMillis = at124005, hasActiveMosquesOverride = true
        )
        val dhuhrBase = com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_FALLBACK_BASE + (1 * 3)
        assertEquals(ts(15, 12, 55), shadowAm.scheduledAlarms.first { org.robolectric.Shadows.shadowOf(it.operation).requestCode == dhuhrBase + 0 }.triggerAtMs)
        assertEquals(ts(15, 13, 5), shadowAm.scheduledAlarms.first { org.robolectric.Shadows.shadowOf(it.operation).requestCode == dhuhrBase + 1 }.triggerAtMs)
        assertEquals(ts(15, 13, 15), shadowAm.scheduledAlarms.first { org.robolectric.Shadows.shadowOf(it.operation).requestCode == dhuhrBase + 2 }.triggerAtMs)

        // Case 2: Dhuhr 13:00, called at 13:06:00 -> +15 today (13:15), -5 and +5 tomorrow (12:55, 13:05)
        val at130600 = ts(15, 13, 6, 0)
        assertEquals(ts(16, 12, 55), com.example.alarm.AlarmScheduler.resolveNextFallbackTriggerMillis(today, daysMap, { it.dhuhr }, -5, at130600))
        assertEquals(ts(16, 13, 5), com.example.alarm.AlarmScheduler.resolveNextFallbackTriggerMillis(today, daysMap, { it.dhuhr }, 5, at130600))
        assertEquals(ts(15, 13, 15), com.example.alarm.AlarmScheduler.resolveNextFallbackTriggerMillis(today, daysMap, { it.dhuhr }, 15, at130600))

        shadowAm.scheduledAlarms.clear()
        com.example.alarm.AlarmScheduler.scheduleMosqueModeAlarms(
            context, am, today, settings, daysMap, nowMillis = at130600, hasActiveMosquesOverride = true
        )
        assertEquals(ts(16, 12, 55), shadowAm.scheduledAlarms.first { org.robolectric.Shadows.shadowOf(it.operation).requestCode == dhuhrBase + 0 }.triggerAtMs)
        assertEquals(ts(16, 13, 5), shadowAm.scheduledAlarms.first { org.robolectric.Shadows.shadowOf(it.operation).requestCode == dhuhrBase + 1 }.triggerAtMs)
        assertEquals(ts(15, 13, 15), shadowAm.scheduledAlarms.first { org.robolectric.Shadows.shadowOf(it.operation).requestCode == dhuhrBase + 2 }.triggerAtMs)
    }

    @Test
    fun testDisabledMosqueModeSkipsFallbackAndToggleCancelsAlarms() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val app = context as android.app.Application
        val db = com.example.data.local.AppDatabase.getInstance(context)
        val prefs = com.example.geofence.MosqueGeofenceManager.getPrefs(context)
        prefs.edit().clear().commit()

        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val todayStr = sdf.format(java.util.Date())
        db.prayerDao().insertDays(
            listOf(
                com.example.data.local.entity.PrayerDayEntity(todayStr, "04:10", "05:45", "13:00", "17:05", "20:35", "22:05", "İstanbul", "Fatih")
            )
        )
        db.mosqueDao().getAllMosques().forEach { db.mosqueDao().delete(it) }
        db.mosqueDao().insert(MosqueEntity(name = "Test Cami", latitude = 41.0054, longitude = 28.9768, isEnabled = true))
        db.alarmSettingsDao().insertOrUpdate(com.example.data.local.entity.AlarmSettingsEntity(mosqueModeEnabled = false))

        com.example.geofence.GeofenceBroadcastReceiver().handleFallbackLocationVerification(context)
        assertNull("Mod kapalıyken fallback yeni teşhis yazmamalı", com.example.geofence.MosqueGeofenceManager.getLastDiagnosticStatus(context))
        assertTrue(com.example.geofence.MosqueGeofenceManager.getInsideMosqueIds(context).isEmpty())

        // Toggle on -> alarms scheduled; toggle off -> all mosque mode alarms cancelled
        val am = context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager
        val shadowAm = org.robolectric.Shadows.shadowOf(am)
        shadowAm.scheduledAlarms.clear()

        val vm = com.example.viewmodel.MosqueModeViewModel(app)
        vm.toggleMosqueMode(true)
        repeat(10) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(50L)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(
            "Mod açıldığında cami alarmları kurulmalı",
            shadowAm.scheduledAlarms.any {
                val rc = org.robolectric.Shadows.shadowOf(it.operation).requestCode
                rc in com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_BASE..(com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_FALLBACK_BASE + 15)
            }
        )

        vm.toggleMosqueMode(false)
        repeat(10) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(50L)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val remaining = shadowAm.scheduledAlarms.filter {
            val rc = org.robolectric.Shadows.shadowOf(it.operation).requestCode
            rc in com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_BASE..(com.example.alarm.AlarmScheduler.REQUEST_CODE_MOSQUE_FALLBACK_BASE + 15)
        }
        assertTrue("Mod kapatıldığında tüm cami alarmları iptal edilmeli", remaining.isEmpty())
    }

    @Test
    fun testDailyPermissionWarningSkippedWhenNoActiveMosquesOrModeDisabled() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = com.example.data.local.AppDatabase.getInstance(context)
        val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = org.robolectric.Shadows.shadowOf(nm)
        shadowNm.setNotificationPolicyAccessGranted(false)
        nm.cancelAll()
        com.example.geofence.MosqueGeofenceManager.getPrefs(context).edit().clear().commit()

        // 1. Mode enabled, NO active mosques -> no warning notification
        db.alarmSettingsDao().insertOrUpdate(com.example.data.local.entity.AlarmSettingsEntity(mosqueModeEnabled = true))
        db.mosqueDao().getAllMosques().forEach { db.mosqueDao().delete(it) }
        com.example.geofence.MosqueModeAlarmReceiver().onReceive(
            context,
            android.content.Intent(com.example.geofence.MosqueModeAlarmReceiver.ACTION_PREPARE_MOSQUE_MODE).apply {
                putExtra(com.example.geofence.MosqueModeAlarmReceiver.EXTRA_PRAYER_NAME, "Öğle")
            }
        )
        kotlinx.coroutines.delay(300L)
        assertNull(shadowNm.getNotification(com.example.geofence.MosqueGeofenceManager.NOTIFICATION_ID_PERMISSION_WARN))

        // 2. Active mosque exists, mode DISABLED -> no warning notification
        db.mosqueDao().insert(MosqueEntity(name = "Aktif Cami", latitude = 41.0054, longitude = 28.9768, isEnabled = true))
        db.alarmSettingsDao().insertOrUpdate(com.example.data.local.entity.AlarmSettingsEntity(mosqueModeEnabled = false))
        com.example.geofence.MosqueModeAlarmReceiver().onReceive(
            context,
            android.content.Intent(com.example.geofence.MosqueModeAlarmReceiver.ACTION_PREPARE_MOSQUE_MODE).apply {
                putExtra(com.example.geofence.MosqueModeAlarmReceiver.EXTRA_PRAYER_NAME, "Öğle")
            }
        )
        kotlinx.coroutines.delay(300L)
        assertNull(shadowNm.getNotification(com.example.geofence.MosqueGeofenceManager.NOTIFICATION_ID_PERMISSION_WARN))
    }

    @Test
    fun testSystemStatusSeparateFromDiagnosticAndSpecificMissingPermissionLabels() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val mgr = com.example.geofence.MosqueGeofenceManager
        val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = org.robolectric.Shadows.shadowOf(nm)
        mgr.getPrefs(context).edit().clear().commit()

        mgr.recordDiagnosticStatus(context, "Fatih Camii", "Sessize alındı")
        mgr.recordSystemStatus(context, "2 cami çiti aktif")
        assertEquals("Sessize alındı", mgr.getLastDiagnosticStatus(context)?.result)
        assertEquals("2 cami çiti aktif", mgr.getSystemStatus(context)?.text)

        // Daily permission warning writes to systemStatus, not lastDiagnostic
        shadowNm.setNotificationPolicyAccessGranted(false)
        mgr.checkAndNotifyMissingPermissionsDaily(context)
        assertEquals("Sessize alındı", mgr.getLastDiagnosticStatus(context)?.result)
        assertTrue(mgr.getSystemStatus(context)?.text?.contains("yok") == true || mgr.getSystemStatus(context)?.text?.contains("kapalı") == true)

        // silenceDevice without DND writes exact missing permission text
        assertFalse(mgr.silenceDevice(context, true, "Fatih Camii", mosqueId = 1L))
        assertEquals("Rahatsız Etmeyin izni yok", mgr.getLastDiagnosticStatus(context)?.result)
    }

    @Test
    fun testAddMosqueGeofencesChecksPermissionsAndLocationEnabled() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val app = context as android.app.Application
        val shadowApp = org.robolectric.Shadows.shadowOf(app)
        val mgr = com.example.geofence.MosqueGeofenceManager
        val mosques = listOf(MosqueEntity(id = 1L, name = "Test Cami", latitude = 41.0054, longitude = 28.9768))

        // 1. Missing fine location
        mgr.getPrefs(context).edit().clear().putBoolean(mgr.KEY_IS_GEOFENCE_ACTIVE, true).commit()
        shadowApp.denyPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        mgr.addMosqueGeofences(context, mosques)
        assertFalse(mgr.isGeofenceActive(context))
        assertEquals("Konum izni yok", mgr.getSystemStatus(context)?.text)

        // 2. Fine granted, background denied
        mgr.getPrefs(context).edit().clear().putBoolean(mgr.KEY_IS_GEOFENCE_ACTIVE, true).commit()
        shadowApp.grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        shadowApp.denyPermissions(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        mgr.addMosqueGeofences(context, mosques)
        assertFalse(mgr.isGeofenceActive(context))
        assertEquals("Arka plan konum izni yok", mgr.getSystemStatus(context)?.text)

        // 3. Fine + background granted, location service disabled
        val lm = context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        org.robolectric.Shadows.shadowOf(lm).setLocationEnabled(false)
        mgr.getPrefs(context).edit().clear().putBoolean(mgr.KEY_IS_GEOFENCE_ACTIVE, true).commit()
        shadowApp.grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        mgr.addMosqueGeofences(context, mosques)
        assertFalse(mgr.isGeofenceActive(context))
        assertEquals("Konum servisi kapalı", mgr.getSystemStatus(context)?.text)
    }

    @Test
    fun testForceSilencePreservesPreviousRingerModeWhenAlreadyMutedByApp() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val mgr = com.example.geofence.MosqueGeofenceManager
        val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        am.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        mgr.getPrefs(context).edit().clear().commit()

        // 1. Real entry mutes NORMAL -> VIBRATE
        assertTrue(mgr.silenceDevice(context, vibrateOnly = true, mosqueName = "Test Camii", mosqueId = 5L))
        assertEquals(android.media.AudioManager.RINGER_MODE_VIBRATE, am.ringerMode)
        assertEquals(android.media.AudioManager.RINGER_MODE_NORMAL, mgr.getPrefs(context).getInt(mgr.KEY_PREVIOUS_RINGER_MODE, -1))

        // 2. Test button calls forceSilence=true while already muted in VIBRATE
        assertTrue(mgr.silenceDevice(context, vibrateOnly = true, mosqueName = "Sultanahmet Camii (Test)", forceSilence = true))
        assertEquals(
            "forceSilence mevcut PREVIOUS_RINGER_MODE değerini titreşim ile ezmemeli",
            android.media.AudioManager.RINGER_MODE_NORMAL,
            mgr.getPrefs(context).getInt(mgr.KEY_PREVIOUS_RINGER_MODE, -1)
        )

        // 3. Exit restores NORMAL
        assertTrue(mgr.restoreDeviceSound(context, "Exit"))
        assertEquals(android.media.AudioManager.RINGER_MODE_NORMAL, am.ringerMode)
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
