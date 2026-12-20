package com.example.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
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
import com.example.MainActivity
import com.example.R

class ComboPrayerGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialData = loadWidgetPrayerUiData(context)
        provideContent {
            val prefs = currentState<Preferences>()
            val liveData = initialData.fromPreferences(prefs)
            ExpressiveGlanceTheme(context) {
                PrayerBoardGlanceContent(
                    context = context,
                    data = liveData,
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
        provideContent {
            val prefs = currentState<Preferences>()
            val liveData = initialData.fromPreferences(prefs)
            ExpressiveGlanceTheme(context) {
                PrayerBoardGlanceContent(
                    context = context,
                    data = liveData,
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
        provideContent {
            val prefs = currentState<Preferences>()
            val liveData = initialData.fromPreferences(prefs)
            ExpressiveGlanceTheme(context) {
                PrayerBoardGlanceContent(
                    context = context,
                    data = liveData,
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
    showHijriBadge: Boolean,
    showSilenceBar: Boolean
) {
    val openAppIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(28.dp)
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
                        color = GlanceTheme.colors.onSurface,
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
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.width(8.dp))

            Box(
                modifier = GlanceModifier
                    .clickable(actionRunCallback<PrayerRefreshActionCallback>())
                    .background(GlanceTheme.colors.secondaryContainer)
                    .cornerRadius(100.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = "Vakitleri yenile",
                        modifier = GlanceModifier.size(14.dp),
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer)
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Text(
                        text = "Yenile",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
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
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(openAppIntent))
                .background(GlanceTheme.colors.primaryContainer)
                .cornerRadius(20.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "SIRADAKİ VAKİT",
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = data.nextName,
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = data.nextTime,
                        style = TextStyle(
                            color = GlanceTheme.colors.primary,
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

        Spacer(modifier = GlanceModifier.height(8.dp))

        // 3. 6 Vakit Slotları
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(openAppIntent)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            data.slots.forEachIndexed { index, slot ->
                val slotBg = if (slot.isNext) {
                    GlanceTheme.colors.primaryContainer
                } else {
                    GlanceTheme.colors.surfaceVariant
                }
                val labelColor = if (slot.isNext) {
                    GlanceTheme.colors.onPrimaryContainer
                } else {
                    GlanceTheme.colors.onSurfaceVariant
                }
                val timeColor = if (slot.isNext) {
                    GlanceTheme.colors.primary
                } else {
                    GlanceTheme.colors.onSurface
                }

                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .background(slotBg)
                        .cornerRadius(14.dp)
                        .padding(vertical = 6.dp, horizontal = 2.dp),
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
                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .height(48.dp)
                        .clickable(actionRunCallback<SilenceUntilExitAction>())
                        .background(
                            if (data.isLocationLocked) {
                                GlanceTheme.colors.primary
                            } else {
                                GlanceTheme.colors.secondaryContainer
                            }
                        )
                        .cornerRadius(100.dp)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_bell_off),
                            contentDescription = "Buradan ayrılana kadar sessize al",
                            modifier = GlanceModifier.size(14.dp),
                            colorFilter = ColorFilter.tint(
                                if (data.isLocationLocked) {
                                    GlanceTheme.colors.onPrimary
                                } else {
                                    GlanceTheme.colors.onSecondaryContainer
                                }
                            )
                        )
                        Spacer(modifier = GlanceModifier.width(5.dp))
                        Text(
                            text = when {
                                data.isLocationLocked && data.missingBackgroundLocation -> "Sessizde (Manuel Aç)"
                                data.isLocationLocked -> "Sessizde (Konum Kilitli)"
                                else -> "Sessize Al"
                            },
                            style = TextStyle(
                                color = if (data.isLocationLocked) {
                                    GlanceTheme.colors.onPrimary
                                } else {
                                    GlanceTheme.colors.onSecondaryContainer
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.width(6.dp))

                Box(
                    modifier = GlanceModifier
                        .height(48.dp)
                        .clickable(actionRunCallback<UnmuteAction>())
                        .background(GlanceTheme.colors.surfaceVariant)
                        .cornerRadius(100.dp)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_bell),
                            contentDescription = "Sesi aç",
                            modifier = GlanceModifier.size(14.dp),
                            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant)
                        )
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Text(
                            text = "Sesi Aç",
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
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
