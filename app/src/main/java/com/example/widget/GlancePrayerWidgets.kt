package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.R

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
                PrayerBoardGlanceContent(
                    context = context,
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
                PrayerBoardGlanceContent(
                    context = context,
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
                PrayerBoardGlanceContent(
                    context = context,
                    data = liveData,
                    bgBitmap = bgBitmap,
                    showHijriBadge = true,
                    showSilenceBar = false
                )
            }
        }
    }
}

@Composable
private fun PrayerBoardGlanceContent(
    context: Context,
    data: WidgetPrayerUiData,
    bgBitmap: Bitmap?,
    showHijriBadge: Boolean,
    showSilenceBar: Boolean
) {
    val openAppIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val hasPhoto = bgBitmap != null
    val whiteText = ColorProvider(Color.White)
    val secondaryWhiteText = ColorProvider(Color.White.copy(alpha = 0.80f))

    val rootModifier = if (hasPhoto) {
        GlanceModifier
            .fillMaxSize()
            .cornerRadius(28.dp)
    } else {
        GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(28.dp)
    }

    Box(modifier = rootModifier) {
        if (bgBitmap != null) {
            Image(
                provider = ImageProvider(bgBitmap),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(28.dp)
            )
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Üst satır: Konum, Tarih ve Yenile Pill
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity(openAppIntent))
                ) {
                    Text(
                        text = data.locationText,
                        style = TextStyle(
                            color = if (hasPhoto) whiteText else GlanceTheme.colors.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    val subtitle = if (showHijriBadge && data.hijriDate.isNotBlank()) {
                        "${data.dateText} • ${data.hijriDate}"
                    } else {
                        data.dateText
                    }
                    Text(
                        text = subtitle,
                        style = TextStyle(
                            color = if (hasPhoto) secondaryWhiteText else GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }

                Spacer(modifier = GlanceModifier.width(8.dp))

                val refreshPillModifier = if (hasPhoto) {
                    GlanceModifier
                        .clickable(actionRunCallback<PrayerRefreshActionCallback>())
                        .background(ImageProvider(R.drawable.bg_widget_photo_pill))
                        .cornerRadius(100.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                } else {
                    GlanceModifier
                        .clickable(actionRunCallback<PrayerRefreshActionCallback>())
                        .background(GlanceTheme.colors.secondaryContainer)
                        .cornerRadius(100.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                }
                Box(
                    modifier = refreshPillModifier,
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_refresh),
                            contentDescription = "Vakitleri yenile",
                            modifier = GlanceModifier.size(14.dp),
                            colorFilter = ColorFilter.tint(
                                if (hasPhoto) whiteText else GlanceTheme.colors.onSecondaryContainer
                            )
                        )
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Text(
                            text = "Yenile",
                            style = TextStyle(
                                color = if (hasPhoto) whiteText else GlanceTheme.colors.onSecondaryContainer,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // 2. Hero şeridi: Sıradaki vakit + saat + geri sayım kapsülü
            val heroStripModifier = if (hasPhoto) {
                GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity(openAppIntent))
                    .background(ImageProvider(R.drawable.bg_widget_photo_card_20))
                    .cornerRadius(20.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            } else {
                GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity(openAppIntent))
                    .background(GlanceTheme.colors.primaryContainer)
                    .cornerRadius(20.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            }
            Row(
                modifier = heroStripModifier,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "SIRADAKİ VAKİT",
                        style = TextStyle(
                            color = if (hasPhoto) secondaryWhiteText else GlanceTheme.colors.onPrimaryContainer,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = data.nextName,
                            style = TextStyle(
                                color = if (hasPhoto) whiteText else GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Text(
                            text = data.nextTime,
                            style = TextStyle(
                                color = if (hasPhoto) whiteText else GlanceTheme.colors.primary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }

                Box(
                    modifier = GlanceModifier
                        .background(GlanceTheme.colors.primary)
                        .cornerRadius(100.dp)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val now = System.currentTimeMillis()
                    if (data.nextTriggerAtMillis > now) {
                        val remainingMs = data.nextTriggerAtMillis - now
                        val baseElapsed = SystemClock.elapsedRealtime() + remainingMs
                        val onPrimaryColor = GlanceTheme.colors.onPrimary.getColor(context).toArgb()
                        AndroidRemoteViews(
                            remoteViews = RemoteViews(context.packageName, R.layout.widget_countdown_chronometer).apply {
                                setChronometer(R.id.widget_chronometer, baseElapsed, "%s kaldı", true)
                                setChronometerCountDown(R.id.widget_chronometer, true)
                                setTextColor(R.id.widget_chronometer, onPrimaryColor)
                            }
                        )
                    } else {
                        Text(
                            text = data.countdown,
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // 3. 6 Vakit Slotları
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity(openAppIntent)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                data.slots.forEachIndexed { index, slot ->
                    val slotModifier = if (hasPhoto) {
                        GlanceModifier
                            .defaultWeight()
                            .background(
                                ImageProvider(
                                    if (slot.isNext) R.drawable.bg_widget_photo_slot_next_14
                                    else R.drawable.bg_widget_photo_slot_14
                                )
                            )
                            .cornerRadius(14.dp)
                            .padding(vertical = 6.dp, horizontal = 2.dp)
                    } else {
                        val slotBg = if (slot.isNext) {
                            GlanceTheme.colors.primaryContainer
                        } else {
                            GlanceTheme.colors.surfaceVariant
                        }
                        GlanceModifier
                            .defaultWeight()
                            .background(slotBg)
                            .cornerRadius(14.dp)
                            .padding(vertical = 6.dp, horizontal = 2.dp)
                    }
                    val labelColor = if (hasPhoto) {
                        if (slot.isNext) whiteText else secondaryWhiteText
                    } else {
                        if (slot.isNext) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant
                    }
                    val timeColor = if (hasPhoto) {
                        whiteText
                    } else {
                        if (slot.isNext) GlanceTheme.colors.primary else GlanceTheme.colors.onSurface
                    }

                    Column(
                        modifier = slotModifier,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = slot.label,
                            style = TextStyle(
                                color = labelColor,
                                fontSize = 10.sp,
                                fontWeight = if (slot.isNext) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Text(
                            text = slot.time,
                            style = TextStyle(
                                color = timeColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1
                        )
                    }

                    if (index < data.slots.lastIndex) {
                        Spacer(modifier = GlanceModifier.width(4.dp))
                    }
                }
            }

            // 4. Kombo Widget için Konum Kilidi & Hızlı Sessize Alma Çubuğu
            if (showSilenceBar) {
                Spacer(modifier = GlanceModifier.height(6.dp))

                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val silenceBtnModifier = when {
                        data.isLocationLocked -> GlanceModifier
                            .defaultWeight()
                            .height(48.dp)
                            .clickable(actionRunCallback<SilenceUntilExitAction>())
                            .background(GlanceTheme.colors.primary)
                            .cornerRadius(100.dp)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                        hasPhoto -> GlanceModifier
                            .defaultWeight()
                            .height(48.dp)
                            .clickable(actionRunCallback<SilenceUntilExitAction>())
                            .background(ImageProvider(R.drawable.bg_widget_photo_pill))
                            .cornerRadius(100.dp)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                        else -> GlanceModifier
                            .defaultWeight()
                            .height(48.dp)
                            .clickable(actionRunCallback<SilenceUntilExitAction>())
                            .background(GlanceTheme.colors.secondaryContainer)
                            .cornerRadius(100.dp)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    }
                    val silenceBtnTint = when {
                        data.isLocationLocked -> GlanceTheme.colors.onPrimary
                        hasPhoto -> whiteText
                        else -> GlanceTheme.colors.onSecondaryContainer
                    }

                    Box(
                        modifier = silenceBtnModifier,
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_bell_off),
                                contentDescription = "Buradan ayrılana kadar sessize al",
                                modifier = GlanceModifier.size(14.dp),
                                colorFilter = ColorFilter.tint(silenceBtnTint)
                            )
                            Spacer(modifier = GlanceModifier.width(5.dp))
                            Text(
                                text = when {
                                    data.isLocationLocked && data.missingBackgroundLocation -> "Sessizde (Manuel Aç)"
                                    data.isLocationLocked -> "Sessizde (Konum Kilitli)"
                                    else -> "Sessize Al"
                                },
                                style = TextStyle(
                                    color = silenceBtnTint,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.width(6.dp))

                    val unmuteBtnModifier = if (hasPhoto) {
                        GlanceModifier
                            .height(48.dp)
                            .clickable(actionRunCallback<UnmuteAction>())
                            .background(ImageProvider(R.drawable.bg_widget_photo_pill))
                            .cornerRadius(100.dp)
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    } else {
                        GlanceModifier
                            .height(48.dp)
                            .clickable(actionRunCallback<UnmuteAction>())
                            .background(GlanceTheme.colors.surfaceVariant)
                            .cornerRadius(100.dp)
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    }
                    Box(
                        modifier = unmuteBtnModifier,
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_bell),
                                contentDescription = "Sesi aç",
                                modifier = GlanceModifier.size(14.dp),
                                colorFilter = ColorFilter.tint(
                                    if (hasPhoto) whiteText else GlanceTheme.colors.onSurfaceVariant
                                )
                            )
                            Spacer(modifier = GlanceModifier.width(4.dp))
                            Text(
                                text = "Sesi Aç",
                                style = TextStyle(
                                    color = if (hasPhoto) whiteText else GlanceTheme.colors.onSurface,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
