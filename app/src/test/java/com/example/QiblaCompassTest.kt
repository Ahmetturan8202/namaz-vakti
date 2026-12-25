package com.example

import android.content.Context
import android.hardware.SensorManager
import android.location.Location
import android.view.Surface
import androidx.test.core.app.ApplicationProvider
import com.example.qibla.QiblaCompassManager
import com.example.qibla.QiblaMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QiblaCompassTest {

    @Test
    fun flatRemapAxes_coverAllFourDisplayRotations() {
        assertEquals(
            SensorManager.AXIS_X to SensorManager.AXIS_Y,
            QiblaCompassManager.resolveFlatRemapAxes(Surface.ROTATION_0)
        )
        assertEquals(
            SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X,
            QiblaCompassManager.resolveFlatRemapAxes(Surface.ROTATION_90)
        )
        assertEquals(
            SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y,
            QiblaCompassManager.resolveFlatRemapAxes(Surface.ROTATION_180)
        )
        assertEquals(
            SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X,
            QiblaCompassManager.resolveFlatRemapAxes(Surface.ROTATION_270)
        )
    }

    @Test
    fun uprightModeHysteresis_preventsJitterBetween40And60Degrees() {
        // Başlangıçta yatay mod: 60° eşiğine kadar yatay kalır
        assertFalse(QiblaCompassManager.nextUprightMode(currentlyUpright = false, absPitchDeg = 0f))
        assertFalse(QiblaCompassManager.nextUprightMode(currentlyUpright = false, absPitchDeg = 45f))
        assertFalse(QiblaCompassManager.nextUprightMode(currentlyUpright = false, absPitchDeg = 59.9f))
        assertTrue(QiblaCompassManager.nextUprightMode(currentlyUpright = false, absPitchDeg = 60f))

        // Dik modda: 40° altına inene kadar dik modda kalır
        assertTrue(QiblaCompassManager.nextUprightMode(currentlyUpright = true, absPitchDeg = 85f))
        assertTrue(QiblaCompassManager.nextUprightMode(currentlyUpright = true, absPitchDeg = 55f))
        assertTrue(QiblaCompassManager.nextUprightMode(currentlyUpright = true, absPitchDeg = 40.5f))
        assertFalse(QiblaCompassManager.nextUprightMode(currentlyUpright = true, absPitchDeg = 40f))
        assertFalse(QiblaCompassManager.nextUprightMode(currentlyUpright = true, absPitchDeg = 20f))
    }

    @Test
    fun uprightRearCameraRemap_readsEastWhenHeldVerticallyFacingEast() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = QiblaCompassManager(context)

        // Telefon dik tutuluyor, kullanıcı doğuya bakıyor:
        // +X_dev (ekran sağı) = Güney (0, -1, 0)
        // +Y_dev (ekran üstü) = Yukarı (0, 0, 1)
        // +Z_dev (ekran yüzü, kullanıcıya doğru) = Batı (-1, 0, 0) -> Arka kamera (-Z_dev) = Doğu (+1, 0, 0)
        // Android SensorManager R satırları = Dünya taban vektörlerinin cihaz koordinatları:
        // Doğu = (0, 0, -1)? Hayır: +X_dev=Güney -> Ex=0, +Y_dev=Yukarı -> Ey=0, +Z_dev=Batı -> Ez=-1
        // Kuzey: +X_dev=Güney -> Nx=-1, +Y_dev=Yukarı -> Ny=0, +Z_dev=Batı -> Nz=0
        // Yukarı: +X_dev=Güney -> Ux=0, +Y_dev=Yukarı -> Uy=1, +Z_dev=Batı -> Uz=0
        val uprightEastMatrix = floatArrayOf(
            0f, 0f, -1f,
            -1f, 0f, 0f,
            0f, 1f, 0f
        )

        manager.processRotationMatrix(uprightEastMatrix, Surface.ROTATION_0)
        val state = manager.state.value
        assertTrue("Expected upright mode for |pitch| = 90°", state.isUprightMode)
        assertEquals(90f, state.rawAzimuth, 1.5f)

        // Ekran ROTATION_90 konumunda telefon dik tutulup arka kamera Doğuya bakıyorsa yine ~90° vermeli
        // ROTATION_90'da telefon 90° sola çevrilmiştir: +X_dev=Yukarı(0,0,1), +Y_dev=Kuzey(0,1,0), +Z_dev=Batı(-1,0,0)
        // Row0(Doğu)=[0,0,-1], Row1(Kuzey)=[0,1,0], Row2(Yukarı)=[1,0,0]
        val uprightRotated90EastMatrix = floatArrayOf(
            0f, 0f, -1f,
            0f, 1f, 0f,
            1f, 0f, 0f
        )
        manager.processRotationMatrix(uprightRotated90EastMatrix, Surface.ROTATION_90)
        assertTrue("Expected upright mode in landscape upright", manager.state.value.isUprightMode)
        assertEquals(90f, manager.state.value.rawAzimuth, 1.5f)
    }

    @Test
    fun processRotationMatrix_respectsDisplayRotationRemapping() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = QiblaCompassManager(context)

        // Fiziksel +X_dev = Doğu, +Y_dev = Kuzey, +Z_dev = Yukarı
        val northMatrix = floatArrayOf(
            1f, 0f, 0f,
            0f, 1f, 0f,
            0f, 0f, 1f
        )
        // ROTATION_0: ekran üstü +Y_dev = Kuzey (0°)
        manager.processRotationMatrix(northMatrix, Surface.ROTATION_0)
        assertFalse(manager.state.value.isUprightMode)
        assertEquals(0f, manager.state.value.rawAzimuth, 0.5f)

        // ROTATION_90: ekran üstü +X_dev = Doğu (90°)
        manager.processRotationMatrix(northMatrix, Surface.ROTATION_90)
        assertEquals(90f, manager.state.value.rawAzimuth, 0.5f)

        // ROTATION_180: ekran üstü -Y_dev = Güney (180°)
        manager.processRotationMatrix(northMatrix, Surface.ROTATION_180)
        assertEquals(180f, manager.state.value.rawAzimuth, 0.5f)

        // ROTATION_270: ekran üstü -X_dev = Batı (270°)
        manager.processRotationMatrix(northMatrix, Surface.ROTATION_270)
        assertEquals(270f, manager.state.value.rawAzimuth, 0.5f)
    }

    @Test
    fun calculateQiblaTime_istanbulKnownDateMatchesNoaaWithin3Minutes() {
        val istanbulLat = 41.0082
        val istanbulLon = 28.9784
        val istanbulZone = ZoneId.of("Europe/Istanbul")

        // 21 Haziran 2026: İstanbul için güneş öğle öncesi ~12:28 arasında ~151.6° kıble azimutundan geçer
        val juneSolstice = LocalDate.of(2026, 6, 21)
        val juneResult = QiblaMath.calculateQiblaTime(istanbulLat, istanbulLon, juneSolstice, istanbulZone)
        assertNotNull(juneResult)
        val juneMinutes = juneResult!!.time.hour * 60 + juneResult.time.minute
        val expectedJuneMinutes = 12 * 60 + 28
        assertTrue(
            "June 21 Istanbul Qibla time should be within +-3 min of 12:28, was ${juneResult.formattedTime}",
            abs(juneMinutes - expectedJuneMinutes) <= 3
        )
        assertTrue(juneResult.sunElevationDeg > 0f)
        val qiblaBearing = QiblaMath.calculateQiblaBearing(istanbulLat, istanbulLon)
        assertTrue(abs(QiblaMath.normalize180(juneResult.sunAzimuthDeg - qiblaBearing)) < 0.8f)

        // 21 Aralık 2026: Kış gün dönümü ~11:06 civarı (±3 dk)
        val decSolstice = LocalDate.of(2026, 12, 21)
        val decResult = QiblaMath.calculateQiblaTime(istanbulLat, istanbulLon, decSolstice, istanbulZone)
        assertNotNull(decResult)
        assertTrue(decResult!!.sunElevationDeg > 0f)
        val decMinutes = decResult.time.hour * 60 + decResult.time.minute
        val expectedDecMinutes = 11 * 60 + 6
        assertTrue(
            "Dec 21 Istanbul Qibla time should be within +-3 min of 11:06, was ${decResult.formattedTime}",
            abs(decMinutes - expectedDecMinutes) <= 3
        )
        assertTrue(abs(QiblaMath.normalize180(decResult.sunAzimuthDeg - qiblaBearing)) < 0.8f)

        // Kutup gecesinde (80°K, 21 Aralık) güneş ufkun üstüne çıkmaz -> null dönmeli
        val polarNight = QiblaMath.calculateQiblaTime(80.0, 20.0, decSolstice, ZoneId.of("UTC"))
        assertNull(polarNight)
    }

    @Test
    fun relativeQiblaAngle_signIsPositiveWhenQiblaIsToTheRightAndNegativeLeft() {
        // Cihaz 100°'ye, Kıble 151.4°'ye bakıyorsa -> Kıble sağda -> pozitif (+51.4°)
        val qiblaRight = QiblaMath.calculateRelativeQiblaAngle(deviceTrueHeading = 100f, qiblaBearing = 151.4f)
        assertTrue("Qibla to right must be positive, was $qiblaRight", qiblaRight > 0f)
        assertEquals(51.4f, qiblaRight, 0.01f)

        // 0°/360° geçişinde Kıble sağdaysa -> pozitif
        val wrapRight = QiblaMath.calculateRelativeQiblaAngle(deviceTrueHeading = 350f, qiblaBearing = 10f)
        assertTrue("Qibla across North to right must be positive, was $wrapRight", wrapRight > 0f)
        assertEquals(20f, wrapRight, 0.01f)

        // Cihaz 200°'ye, Kıble 151.4°'ye bakıyorsa -> Kıble solda -> negatif (-48.6°)
        val qiblaLeft = QiblaMath.calculateRelativeQiblaAngle(deviceTrueHeading = 200f, qiblaBearing = 151.4f)
        assertTrue("Qibla to left must be negative, was $qiblaLeft", qiblaLeft < 0f)
        assertEquals(-48.6f, qiblaLeft, 0.01f)
    }

    @Test
    fun calibrationWarning_reappearsOnNextLowAccuracyAndBlocksAlignment() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = QiblaCompassManager(context)

        // Düşük doğruluk uyarısı açılır
        manager.onAccuracyChanged(null, SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        assertTrue(manager.state.value.isLowAccuracy)
        assertTrue(manager.state.value.showCalibrationWarning)
        assertFalse(manager.state.value.isAligned)

        // Kullanıcı kapattığında diyalog gizlenir ama doğruluk düşük kalmaya devam eder
        manager.dismissCalibrationWarning()
        assertFalse(manager.state.value.showCalibrationWarning)
        assertTrue(manager.state.value.isLowAccuracy)
        assertFalse(manager.state.value.isAligned)

        // Doğruluk yükseldikten sonra tekrar düşerse uyarı yeniden açılmalı
        manager.onAccuracyChanged(null, SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
        assertFalse(manager.state.value.isLowAccuracy)
        assertFalse(manager.state.value.showCalibrationWarning)

        manager.onAccuracyChanged(null, SensorManager.SENSOR_STATUS_UNRELIABLE)
        assertTrue(manager.state.value.isLowAccuracy)
        assertTrue(manager.state.value.showCalibrationWarning)
    }

    @Test
    fun locationSourceLabel_distinguishesDistrictFallbackAndLiveGps() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = QiblaCompassManager(context)

        manager.setCustomLocation(41.0392, 28.8569, "İstanbul, Bağcılar")
        assertFalse(manager.state.value.isGpsLocation)
        assertEquals("Konum: İstanbul, Bağcılar (ilçe merkezi)", manager.state.value.locationDisplayText)

        val gpsLoc = Location("gps").apply {
            latitude = 41.0500
            longitude = 28.9000
            altitude = 85.0
        }
        manager.onLocationUpdated(gpsLoc)
        assertTrue(manager.state.value.isGpsLocation)
        assertEquals("Konum: İstanbul, Bağcılar (GPS)", manager.state.value.locationDisplayText)
        assertEquals(41.0500, manager.state.value.userLatitude, 0.0001)

        // GPS geldikten sonra asenkron ilçe güncellemesi canlı GPS koordinatlarını ezmemeli
        manager.setCustomLocation(41.0392, 28.8569, "İstanbul, Bağcılar")
        assertEquals(41.0500, manager.state.value.userLatitude, 0.0001)
        assertEquals("Konum: İstanbul, Bağcılar (GPS)", manager.state.value.locationDisplayText)
    }
}
