package com.example

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.text.TextUtils
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.service.PrayerForegroundService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationReadabilityTest {

    private fun themedContext(nightMode: Int): Context {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(base.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightMode
        }
        return base.createConfigurationContext(config)
    }

    @Test
    fun collapsedExpandedAndSingleLine_haveNullRootBackgroundInLightAndDark() {
        val nightModes = listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)
        val layouts = listOf(
            R.layout.notification_prayer_collapsed,
            R.layout.notification_prayer_expanded,
            R.layout.notification_prayer_single_line
        )

        for (nightMode in nightModes) {
            val ctx = themedContext(nightMode)
            val parent = FrameLayout(ctx)
            for (layoutRes in layouts) {
                val views = RemoteViews(ctx.packageName, layoutRes)
                val root = views.apply(ctx, parent)
                assertNull(
                    "Root background must be null for layout=$layoutRes nightMode=$nightMode",
                    root.background
                )
            }
        }
    }

    @Test
    fun highlightExpandedPrayer_preservesSystemTextColorsInLightAndDark() {
        val labelAndTimeIds = listOf(
            R.id.notif_label_fajr, R.id.notif_time_fajr,
            R.id.notif_label_sunrise, R.id.notif_time_sunrise,
            R.id.notif_label_dhuhr, R.id.notif_time_dhuhr,
            R.id.notif_label_asr, R.id.notif_time_asr,
            R.id.notif_label_maghrib, R.id.notif_time_maghrib,
            R.id.notif_label_isha, R.id.notif_time_isha
        )

        for (nightMode in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
            val ctx = themedContext(nightMode)
            val parent = FrameLayout(ctx)

            val baselineRoot = RemoteViews(ctx.packageName, R.layout.notification_prayer_expanded)
                .apply(ctx, parent)

            val highlightedViews = RemoteViews(ctx.packageName, R.layout.notification_prayer_expanded)
            PrayerForegroundService.highlightExpandedPrayer(highlightedViews, "İkindi")
            val highlightedRoot = highlightedViews.apply(ctx, parent)

            for (viewId in labelAndTimeIds) {
                val expectedColor = baselineRoot.findViewById<TextView>(viewId).currentTextColor
                val actualColor = highlightedRoot.findViewById<TextView>(viewId).currentTextColor
                assertEquals(
                    "highlightExpandedPrayer must not override text color for id=$viewId nightMode=$nightMode",
                    expectedColor,
                    actualColor
                )
            }
        }
    }

    @Test
    fun expandedLocationLine_formatsWithoutBulletTruncatesAndHidesWhenEmpty() {
        assertEquals("İstanbul, Bağcılar", PrayerForegroundService.formatNotificationLocation("İstanbul", "Bağcılar"))
        assertEquals("İstanbul", PrayerForegroundService.formatNotificationLocation("İstanbul", ""))
        assertEquals("Bağcılar", PrayerForegroundService.formatNotificationLocation("", "Bağcılar"))
        assertEquals("", PrayerForegroundService.formatNotificationLocation(" ", ""))

        val ctx = themedContext(Configuration.UI_MODE_NIGHT_NO)
        val parent = FrameLayout(ctx)

        val emptyViews = RemoteViews(ctx.packageName, R.layout.notification_prayer_expanded).apply {
            setTextViewText(R.id.notif_expanded_location, "")
            setViewVisibility(R.id.notif_expanded_location, View.GONE)
        }
        val emptyRoot = emptyViews.apply(ctx, parent)
        val emptyLocationView = emptyRoot.findViewById<TextView>(R.id.notif_expanded_location)
        assertEquals(View.GONE, emptyLocationView.visibility)

        val longLocationViews = RemoteViews(ctx.packageName, R.layout.notification_prayer_expanded).apply {
            setTextViewText(
                R.id.notif_expanded_location,
                PrayerForegroundService.formatNotificationLocation("İstanbul", "Çok Uzun İlçe Adı Örneği")
            )
            setViewVisibility(R.id.notif_expanded_location, View.VISIBLE)
        }
        val populatedRoot = longLocationViews.apply(ctx, parent)
        val locationView = populatedRoot.findViewById<TextView>(R.id.notif_expanded_location)
        assertEquals(View.VISIBLE, locationView.visibility)
        assertEquals(1, locationView.maxLines)
        assertEquals(TextUtils.TruncateAt.END, locationView.ellipsize)
        assertFalse(locationView.text.toString().startsWith("•"))
    }

    @Test
    fun notificationDrawables_useLowOpacityNeutralOrAmberFills() {
        val ctx = themedContext(Configuration.UI_MODE_NIGHT_NO)
        val pillBgAlpha = Color.alpha(ContextCompat.getColor(ctx, R.color.notif_neutral_pill_bg))
        val slotBgAlpha = Color.alpha(ContextCompat.getColor(ctx, R.color.notif_neutral_slot_bg))
        val activeBgAlpha = Color.alpha(ContextCompat.getColor(ctx, R.color.notif_neutral_slot_active_bg))

        assertTrue("Pill fill alpha should be <= ~20% (52), was $pillBgAlpha", pillBgAlpha <= 52)
        assertTrue("Slot fill alpha should be <= ~20% (52), was $slotBgAlpha", slotBgAlpha <= 52)
        assertTrue("Active slot fill alpha should be <= ~20% (52), was $activeBgAlpha", activeBgAlpha <= 52)
    }

    @Test
    fun prayerForegroundService_containsNoHardcodedNotificationTextColors() {
        val serviceFile = File("src/main/java/com/example/service/PrayerForegroundService.kt")
        assertTrue("Expected PrayerForegroundService.kt at ${serviceFile.absolutePath}", serviceFile.exists())
        val source = serviceFile.readText()
        assertFalse(source.contains("setTextColor("))
        assertFalse(source.contains("0xFFE8B24A", ignoreCase = true))
        assertFalse(source.contains("0xB3AEB8C8", ignoreCase = true))
        assertFalse(source.contains("0xCCF1F5F9", ignoreCase = true))
    }
}
