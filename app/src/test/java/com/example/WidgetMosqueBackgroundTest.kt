package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.FeatureTourTargetScreen
import com.example.data.local.MosqueBackgroundPreferences
import com.example.data.local.MosquePhotoPeriod
import com.example.data.local.entity.PrayerDayEntity
import com.example.widget.WidgetMosqueBackground
import com.example.widget.resolveNextMosquePeriodBoundaryMillis
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WidgetMosqueBackgroundTest {

    @After
    fun restorePreferences() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MosqueBackgroundPreferences.setEnabled(context, true)
        MosqueBackgroundPreferences.setShowOnWidgets(context, true)
        MosqueBackgroundPreferences.setWifiOnly(context, false)
    }

    @Test
    fun cacheKeyAndFileName_dependOnUrlSizePeriodFallbackAndRadius() {
        val baseKey = WidgetMosqueBackground.buildProcessedBitmapCacheKey(
            imageUrl = "https://example.org/mosque_a.jpg",
            targetWidthPx = 480,
            targetHeightPx = 320,
            requestedPeriod = MosquePhotoPeriod.DAY,
            usedFallbackPeriod = false,
            cornerRadiusPx = 56
        )
        val sameKey = WidgetMosqueBackground.buildProcessedBitmapCacheKey(
            imageUrl = "https://example.org/mosque_a.jpg",
            targetWidthPx = 480,
            targetHeightPx = 320,
            requestedPeriod = MosquePhotoPeriod.DAY,
            usedFallbackPeriod = false,
            cornerRadiusPx = 56
        )
        assertEquals(baseKey, sameKey)
        assertEquals(
            WidgetMosqueBackground.cacheFileNameForKey(baseKey),
            WidgetMosqueBackground.cacheFileNameForKey(sameKey)
        )

        val diffUrl = WidgetMosqueBackground.buildProcessedBitmapCacheKey(
            imageUrl = "https://example.org/mosque_b.jpg",
            targetWidthPx = 480,
            targetHeightPx = 320,
            requestedPeriod = MosquePhotoPeriod.DAY,
            usedFallbackPeriod = false,
            cornerRadiusPx = 56
        )
        val diffSize = WidgetMosqueBackground.buildProcessedBitmapCacheKey(
            imageUrl = "https://example.org/mosque_a.jpg",
            targetWidthPx = 640,
            targetHeightPx = 320,
            requestedPeriod = MosquePhotoPeriod.DAY,
            usedFallbackPeriod = false,
            cornerRadiusPx = 56
        )
        val diffPeriod = WidgetMosqueBackground.buildProcessedBitmapCacheKey(
            imageUrl = "https://example.org/mosque_a.jpg",
            targetWidthPx = 480,
            targetHeightPx = 320,
            requestedPeriod = MosquePhotoPeriod.SUNSET,
            usedFallbackPeriod = false,
            cornerRadiusPx = 56
        )
        val diffFallback = WidgetMosqueBackground.buildProcessedBitmapCacheKey(
            imageUrl = "https://example.org/mosque_a.jpg",
            targetWidthPx = 480,
            targetHeightPx = 320,
            requestedPeriod = MosquePhotoPeriod.DAY,
            usedFallbackPeriod = true,
            cornerRadiusPx = 56
        )
        val diffRadius = WidgetMosqueBackground.buildProcessedBitmapCacheKey(
            imageUrl = "https://example.org/mosque_a.jpg",
            targetWidthPx = 480,
            targetHeightPx = 320,
            requestedPeriod = MosquePhotoPeriod.DAY,
            usedFallbackPeriod = false,
            cornerRadiusPx = 42
        )

        assertNotEquals(baseKey, diffUrl)
        assertNotEquals(baseKey, diffSize)
        assertNotEquals(baseKey, diffPeriod)
        assertNotEquals(baseKey, diffFallback)
        assertNotEquals(baseKey, diffRadius)

        val fileName = WidgetMosqueBackground.cacheFileNameForKey(baseKey)
        assertTrue(fileName.endsWith(".png"))
        assertEquals(68, fileName.length) // 64 hex chars + ".png"
    }

    @Test
    fun targetDimensions_clampsWidthHeightAndPixelBudget() {
        val wideLowDensity = WidgetMosqueBackground.calculateTargetBitmapDimensions(
            widthDp = 1000f,
            heightDp = 500f,
            density = 1f
        )
        assertTrue(wideLowDensity.targetWidthPx <= WidgetMosqueBackground.MAX_WIDGET_BITMAP_WIDTH_PX)
        assertTrue(
            wideLowDensity.targetWidthPx * wideLowDensity.targetHeightPx <=
                WidgetMosqueBackground.MAX_WIDGET_BITMAP_PIXELS
        )
        assertEquals(2f, wideLowDensity.targetWidthPx.toFloat() / wideLowDensity.targetHeightPx.toFloat(), 0.05f)

        val highDensityLargeWidget = WidgetMosqueBackground.calculateTargetBitmapDimensions(
            widthDp = 320f,
            heightDp = 240f,
            density = 3f
        )
        assertTrue(highDensityLargeWidget.targetWidthPx <= WidgetMosqueBackground.MAX_WIDGET_BITMAP_WIDTH_PX)
        assertTrue(highDensityLargeWidget.targetHeightPx <= WidgetMosqueBackground.MAX_WIDGET_BITMAP_HEIGHT_PX)
        assertTrue(
            highDensityLargeWidget.targetWidthPx * highDensityLargeWidget.targetHeightPx <=
                WidgetMosqueBackground.MAX_WIDGET_BITMAP_PIXELS
        )

        val smallMiniWidget = WidgetMosqueBackground.calculateTargetBitmapDimensions(
            widthDp = 110f,
            heightDp = 110f,
            density = 3f
        )
        assertEquals(330, smallMiniWidget.targetWidthPx)
        assertEquals(330, smallMiniWidget.targetHeightPx)
        assertEquals(28f * 3f, smallMiniWidget.cornerRadiusPx, 0.5f)
    }

    @Test
    fun centerCropRect_handlesPortraitLandscapeSquareAndWideAspectRatios() {
        // Geniş kaynak (1280x720) -> Kare hedef (300x300): yatay orta kırpılmalı
        val landscapeToSquare = WidgetMosqueBackground.calculateCenterCropRect(
            srcWidth = 1280,
            srcHeight = 720,
            targetWidth = 300,
            targetHeight = 300
        )
        assertEquals(0f, landscapeToSquare.top, 0.01f)
        assertEquals(720f, landscapeToSquare.bottom, 0.01f)
        assertEquals(720f, landscapeToSquare.width, 0.5f)
        assertEquals(280f, landscapeToSquare.left, 0.5f)
        assertEquals(1000f, landscapeToSquare.right, 0.5f)

        // Dikey kaynak (720x1280) -> Yatay hedef (320x160): dikey orta kırpılmalı
        val portraitToWide = WidgetMosqueBackground.calculateCenterCropRect(
            srcWidth = 720,
            srcHeight = 1280,
            targetWidth = 320,
            targetHeight = 160
        )
        assertEquals(0f, portraitToWide.left, 0.01f)
        assertEquals(720f, portraitToWide.right, 0.01f)
        assertEquals(360f, portraitToWide.height, 0.5f)
        assertEquals(460f, portraitToWide.top, 0.5f)
        assertEquals(820f, portraitToWide.bottom, 0.5f)

        // Geniş kaynak (1200x800) -> Çok geniş banner (720x240): dikey orta kırpılmalı
        val landscapeToBanner = WidgetMosqueBackground.calculateCenterCropRect(
            srcWidth = 1200,
            srcHeight = 800,
            targetWidth = 720,
            targetHeight = 240
        )
        assertEquals(0f, landscapeToBanner.left, 0.01f)
        assertEquals(1200f, landscapeToBanner.right, 0.01f)
        assertEquals(400f, landscapeToBanner.height, 0.5f)
        assertEquals(200f, landscapeToBanner.top, 0.5f)

        // Eşit oran -> Tam kare
        val equalRatio = WidgetMosqueBackground.calculateCenterCropRect(
            srcWidth = 1000,
            srcHeight = 500,
            targetWidth = 400,
            targetHeight = 200
        )
        assertTrue(abs(equalRatio.width - 1000f) < 0.5f)
        assertTrue(abs(equalRatio.height - 500f) < 0.5f)
    }

    @Test
    fun renderProcessedBitmap_clipsRoundedCornersAndAppliesGradientScrim() {
        val source = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        val dims = WidgetMosqueBackground.calculateTargetBitmapDimensions(
            widthDp = 240f,
            heightDp = 160f,
            density = 2f
        )

        val output = WidgetMosqueBackground.renderProcessedBitmap(
            source = source,
            dimensions = dims,
            requestedPeriod = MosquePhotoPeriod.SUNSET,
            usedFallbackPeriod = true
        )

        assertEquals(dims.targetWidthPx, output.width)
        assertEquals(dims.targetHeightPx, output.height)
        assertTrue(output.width <= WidgetMosqueBackground.MAX_WIDGET_BITMAP_WIDTH_PX)
        // Sol üst köşe yuvarlatıldığı için tam şeffaf olmalı
        assertEquals(0, Color.alpha(output.getPixel(0, 0)))
        // Merkez tam opak ve koyulaştırılmış olmalı
        val centerPixel = output.getPixel(output.width / 2, output.height / 2)
        assertEquals(255, Color.alpha(centerPixel))
        assertTrue("Center pixel should be darkened by scrim", Color.red(centerPixel) < 255)

        output.recycle()
        source.recycle()
    }

    @Test
    fun loadWidgetMosqueBitmaps_returnsEmptyWhenDisabledOrHiddenOnWidgets() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleDay = PrayerDayEntity(
            date = "2026-06-15",
            fajr = "04:00",
            sunrise = "05:30",
            dhuhr = "13:10",
            asr = "17:00",
            maghrib = "20:35",
            isha = "22:15",
            city = "İstanbul",
            district = "Fatih"
        )
        val sizes = listOf(DpSize(250.dp, 220.dp))

        // Varsayılan ayar: showOnWidgets açık
        MosqueBackgroundPreferences.ensureInitialized(context)
        assertTrue(MosqueBackgroundPreferences.settings.value.showOnWidgets)

        // Cami arka planı kapalıyken boş dönmeli (network çağrısı yok)
        MosqueBackgroundPreferences.setEnabled(context, false)
        MosqueBackgroundPreferences.setShowOnWidgets(context, true)
        val whenMasterOff = WidgetMosqueBackground.loadWidgetMosqueBitmaps(context, sizes, sampleDay)
        assertTrue(whenMasterOff.isEmpty())

        // Ana ayar açık ama 'Ana ekran kartlarında da göster' kapalıyken boş dönmeli
        MosqueBackgroundPreferences.setEnabled(context, true)
        MosqueBackgroundPreferences.setShowOnWidgets(context, false)
        val whenWidgetToggleOff = WidgetMosqueBackground.loadWidgetMosqueBitmaps(context, sizes, sampleDay)
        assertTrue(whenWidgetToggleOff.isEmpty())
    }

    @Test
    fun featureTourCatalog_v110IncludesWidgetMosqueBackgroundEntry() {
        val entries = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 109,
            currentVersionCode = 110,
            isFreshInstall = false
        )
        val entry = entries.firstOrNull { it.id == "mosque_widget_background_v110" }
        assertNotNull(entry)
        assertEquals("Ana ekran kartlarında da şehrinizin camileri", entry?.title)
        assertEquals(FeatureTourTargetScreen.WIDGET_GUIDE, entry?.targetScreen)
    }

    @Test
    fun resolveNextMosquePeriodBoundaryMillis_hitsAllPeriodTransitionsAndMidnight() {
        val day = PrayerDayEntity(
            date = "2026-06-15",
            fajr = "05:30",
            sunrise = "07:00",
            dhuhr = "13:00",
            asr = "16:00",
            maghrib = "18:30",
            isha = "20:00",
            city = "İstanbul",
            district = "Fatih"
        )

        fun timeAt(hour: Int, minute: Int, dayOffset: Int = 0): Long = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
            if (dayOffset != 0) add(Calendar.DAY_OF_YEAR, dayOffset)
        }.timeInMillis

        assertEquals(timeAt(5, 30), resolveNextMosquePeriodBoundaryMillis(day, timeAt(4, 15)))
        assertEquals(timeAt(7, 0), resolveNextMosquePeriodBoundaryMillis(day, timeAt(5, 45)))
        assertEquals(timeAt(17, 45), resolveNextMosquePeriodBoundaryMillis(day, timeAt(12, 0))) // aksam - 45 dk
        assertEquals(timeAt(19, 10), resolveNextMosquePeriodBoundaryMillis(day, timeAt(18, 35))) // aksam + 40 dk
        assertEquals(timeAt(0, 0, dayOffset = 1), resolveNextMosquePeriodBoundaryMillis(day, timeAt(21, 0)))

        // Yatsı aksam+40dk'dan erkense boundary yatsı vaktine sabitlenmeli
        val shortEvening = day.copy(maghrib = "18:30", isha = "18:55")
        assertEquals(timeAt(18, 55), resolveNextMosquePeriodBoundaryMillis(shortEvening, timeAt(18, 35)))
    }
}
