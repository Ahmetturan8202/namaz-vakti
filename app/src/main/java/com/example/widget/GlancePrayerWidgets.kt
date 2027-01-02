package com.example.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition

class ComboPrayerGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialData = loadWidgetPrayerUiData(context)
        val candidateSizes = WidgetMosqueBackground.resolveCandidateWidgetDpSizes(
            context = context,
            glanceId = id,
            defaultSize = DpSize(320.dp, 240.dp)
        )
        val bgBitmaps = WidgetMosqueBackground.loadWidgetMosqueBitmaps(
            context = context,
            candidateSizes = candidateSizes,
            today = initialData.prayerDay
        )
        provideContent {
            val prefs = currentState<Preferences>()
            val liveData = initialData.fromPreferences(prefs)
            val bgBitmap = WidgetMosqueBackground.selectWidgetBitmapForSize(bgBitmaps, LocalSize.current)
            ExpressiveGlanceTheme(context) {
                PrayerBoardCard(
                    data = liveData,
                    bgBitmap = bgBitmap,
                    showHijriBadge = false,
                    showSilenceBar = true
                )
            }
        }
    }
}

class PrayerTimesGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialData = loadWidgetPrayerUiData(context)
        val candidateSizes = WidgetMosqueBackground.resolveCandidateWidgetDpSizes(
            context = context,
            glanceId = id,
            defaultSize = DpSize(320.dp, 180.dp)
        )
        val bgBitmaps = WidgetMosqueBackground.loadWidgetMosqueBitmaps(
            context = context,
            candidateSizes = candidateSizes,
            today = initialData.prayerDay
        )
        provideContent {
            val prefs = currentState<Preferences>()
            val liveData = initialData.fromPreferences(prefs)
            val bgBitmap = WidgetMosqueBackground.selectWidgetBitmapForSize(bgBitmaps, LocalSize.current)
            ExpressiveGlanceTheme(context) {
                PrayerBoardCard(
                    data = liveData,
                    bgBitmap = bgBitmap,
                    showHijriBadge = true,
                    showSilenceBar = false
                )
            }
        }
    }
}

class PrayerLegacyGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialData = loadWidgetPrayerUiData(context)
        val candidateSizes = WidgetMosqueBackground.resolveCandidateWidgetDpSizes(
            context = context,
            glanceId = id,
            defaultSize = DpSize(320.dp, 180.dp)
        )
        val bgBitmaps = WidgetMosqueBackground.loadWidgetMosqueBitmaps(
            context = context,
            candidateSizes = candidateSizes,
            today = initialData.prayerDay
        )
        provideContent {
            val prefs = currentState<Preferences>()
            val liveData = initialData.fromPreferences(prefs)
            val bgBitmap = WidgetMosqueBackground.selectWidgetBitmapForSize(bgBitmaps, LocalSize.current)
            ExpressiveGlanceTheme(context) {
                PrayerBoardCard(
                    data = liveData,
                    bgBitmap = bgBitmap,
                    showHijriBadge = true,
                    showSilenceBar = false
                )
            }
        }
    }
}
