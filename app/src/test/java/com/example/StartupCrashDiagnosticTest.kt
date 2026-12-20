package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DiyanetLocationCache
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.remote.DiyanetApiService
import com.example.data.remote.DiyanetIlce
import com.example.data.remote.DiyanetSehir
import com.example.data.remote.DiyanetVakit
import com.example.data.repository.PrayerRepository
import com.example.service.AlarmService
import com.example.service.PrayerForegroundService
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

import android.Manifest
import android.app.Application
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupCrashDiagnosticTest {

    @Test
    fun diyanetLocationCache_roundTripAndMigrationWorks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cache = DiyanetLocationCache(context)

        val cities = listOf(DiyanetSehir("İSTANBUL", "ISTANBUL", "539"))
        cache.saveCities(cities)
        val loadedCities = cache.getCachedCities()
        assertEquals(1, loadedCities.size)
        assertEquals("539", loadedCities[0].sehirID)

        val districts = listOf(DiyanetIlce("İSTANBUL", "ISTANBUL", "9541"))
        cache.saveDistricts("539", districts)
        val loadedDistricts = cache.getCachedDistricts("539")
        assertEquals(1, loadedDistricts.size)
        assertEquals("9541", loadedDistricts[0].ilceID)

        assertTrue(cache.needsIdRevalidation("9540"))
        assertTrue(cache.needsIdRevalidation("9541"))
        cache.markIdVerified("9541", "İSTANBUL", "İSTANBUL")
        assertFalse(cache.needsIdRevalidation("9541"))
        assertTrue(cache.needsIdRevalidation("9540"))
    }

    @Test
    fun mainActivity_launchesWithoutCrashing() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    fun mainActivity_launchesWithGrantedPermissionsWithoutCrashing() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS
        )
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    fun prayerForegroundService_handlesActionsSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val stopController = Robolectric.buildService(
            PrayerForegroundService::class.java,
            Intent(context, PrayerForegroundService::class.java).apply {
                action = PrayerForegroundService.ACTION_STOP
            }
        ).create()
        stopController.startCommand(0, 1)

        val updateSoundController = Robolectric.buildService(
            PrayerForegroundService::class.java,
            Intent(context, PrayerForegroundService::class.java).apply {
                action = PrayerForegroundService.ACTION_UPDATE_SOUND
            }
        ).create()
        updateSoundController.startCommand(0, 2)

        val normalController = Robolectric.buildService(
            PrayerForegroundService::class.java,
            Intent(context, PrayerForegroundService::class.java)
        ).create()
        normalController.startCommand(0, 3)
    }

    @Test
    fun alarmService_handlesNullAndStopSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nullController = Robolectric.buildService(
            AlarmService::class.java,
            null
        ).create()
        nullController.startCommand(0, 1)

        val stopController = Robolectric.buildService(
            AlarmService::class.java,
            Intent(context, AlarmService::class.java).apply {
                action = AlarmService.ACTION_STOP_ALARM
            }
        ).create()
        stopController.startCommand(0, 2)
    }

    @Test
    fun prayerRepository_roomMigrationAndFreshnessQueryWork() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.alarmSettingsDao().insertOrUpdate(
            AlarmSettingsEntity(selectedCity = "İstanbul", selectedDistrict = "Bağcılar", selectedDiyanetId = "9540")
        )
        val fakeApi = object : DiyanetApiService {
            override suspend fun getCities(): List<DiyanetSehir> =
                listOf(DiyanetSehir("İSTANBUL", "ISTANBUL", "539"))
            override suspend fun getDistricts(sehirId: String): List<DiyanetIlce> =
                listOf(DiyanetIlce("İSTANBUL", "ISTANBUL", "9541"))
            override suspend fun getPrayerTimesByDistrictId(ilceId: String): List<DiyanetVakit> =
                emptyList()
        }
        val repo = PrayerRepository(context, db, fakeApi, DiyanetLocationCache(context))
        val res = repo.refreshLocationAndTimes(hasLocationPermission = false)
        assertEquals("9541", res.diyanetId)
    }
}
