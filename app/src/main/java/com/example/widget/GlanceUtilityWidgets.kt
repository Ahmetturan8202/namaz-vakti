package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.example.R
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.geofence.MosqueGeofenceManager
import com.example.geofence.SilenceController
import com.example.ui.kuran.KuranActivity

class QuickSilenceGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialLocked = runCatching { MosqueGeofenceManager.isTempLocationLocked(context) }.getOrDefault(false)
        val initialMissingBg = initialLocked &&
            !SilenceController.hasActiveExitGeofence(context) &&
            !MosqueGeofenceManager.hasBackgroundLocationPermission(context)
        val candidateSizes = WidgetMosqueBackground.resolveCandidateWidgetDpSizes(
            context = context,
            glanceId = id,
            defaultSize = DpSize(320.dp, 76.dp)
        )
        val bgBitmaps = WidgetMosqueBackground.loadWidgetMosqueBitmaps(
            context = context,
            candidateSizes = candidateSizes
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val isLocked = prefs[WidgetStateKeys.IS_LOCATION_LOCKED] ?: initialLocked
            val missingBgLocation = prefs[WidgetStateKeys.MISSING_BG_LOCATION] ?: initialMissingBg
            val bgBitmap: Bitmap? = WidgetMosqueBackground.selectWidgetBitmapForSize(bgBitmaps, LocalSize.current)
            ExpressiveGlanceTheme(context) {
                QuickSilenceCard(isLocked, missingBgLocation, bgBitmap)
            }
        }
    }
}

class MiniSilenceGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialLocked = runCatching { MosqueGeofenceManager.isTempLocationLocked(context) }.getOrDefault(false)
        val candidateSizes = WidgetMosqueBackground.resolveCandidateWidgetDpSizes(
            context = context,
            glanceId = id,
            defaultSize = DpSize(76.dp, 76.dp)
        )
        val bgBitmaps = WidgetMosqueBackground.loadWidgetMosqueBitmaps(
            context = context,
            candidateSizes = candidateSizes
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val isLocked = prefs[WidgetStateKeys.IS_LOCATION_LOCKED] ?: initialLocked
            val bgBitmap: Bitmap? = WidgetMosqueBackground.selectWidgetBitmapForSize(bgBitmaps, LocalSize.current)
            ExpressiveGlanceTheme(context) {
                SquareCard(
                    icon = if (isLocked) R.drawable.ic_widget_bell_off else R.drawable.ic_widget_bell,
                    description = if (isLocked) "Sessizden çıkar" else "Sessize al",
                    title = if (isLocked) "Sesi Aç" else "Sessize Al",
                    subtitle = null,
                    shortTitle = if (isLocked) "Sesi Aç" else "Sessize Al",
                    highlighted = isLocked,
                    action = actionRunCallback<SilenceToggleAction>(),
                    bgBitmap = bgBitmap
                )
            }
        }
    }
}

class KuranGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefsReader = context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
        val initialLastPage = prefsReader.getInt("last_read_page", 0)
            .coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, QuranCatalog.TOTAL_PAGES)
        val candidateSizes = WidgetMosqueBackground.resolveCandidateWidgetDpSizes(
            context = context,
            glanceId = id,
            defaultSize = DpSize(76.dp, 76.dp)
        )
        val bgBitmaps = WidgetMosqueBackground.loadWidgetMosqueBitmaps(
            context = context,
            candidateSizes = candidateSizes
        )

        provideContent {
            val glancePrefs = currentState<Preferences>()
            val lastPage = (glancePrefs[WidgetStateKeys.LAST_QURAN_PAGE] ?: initialLastPage)
                .coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, QuranCatalog.TOTAL_PAGES)
            val badge = if (lastPage == 0) "Fâtiha" else "s. $lastPage"
            val openKuranIntent = Intent(context, KuranActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("EXTRA_START_PAGE", lastPage)
            }
            val bgBitmap: Bitmap? = WidgetMosqueBackground.selectWidgetBitmapForSize(bgBitmaps, LocalSize.current)
            ExpressiveGlanceTheme(context) {
                SquareCard(
                    icon = R.drawable.ic_widget_kuran,
                    description = "Kur'an-ı Kerim",
                    title = "Kur'an",
                    subtitle = badge,
                    shortTitle = badge,
                    highlighted = false,
                    action = actionStartActivity(openKuranIntent),
                    bgBitmap = bgBitmap
                )
            }
        }
    }
}
