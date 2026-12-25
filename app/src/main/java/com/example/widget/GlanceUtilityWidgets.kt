package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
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
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val candidateSizes = WidgetMosqueBackground.resolveCandidateWidgetDpSizes(
            context = context,
            glanceId = id,
            defaultSize = DpSize(280.dp, 110.dp)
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
            val hasPhoto = bgBitmap != null
            val whiteText = ColorProvider(Color.White)
            val secondaryWhiteText = ColorProvider(Color.White.copy(alpha = 0.80f))

            ExpressiveGlanceTheme(context) {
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
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .clickable(actionStartActivity(openAppIntent))
                                    .padding(end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    provider = ImageProvider(
                                        if (isLocked) R.drawable.ic_widget_bell_off else R.drawable.ic_widget_bell
                                    ),
                                    contentDescription = "Uygulamayı aç",
                                    modifier = GlanceModifier.size(16.dp),
                                    colorFilter = ColorFilter.tint(
                                        when {
                                            hasPhoto -> whiteText
                                            isLocked -> GlanceTheme.colors.primary
                                            else -> GlanceTheme.colors.onSurfaceVariant
                                        }
                                    )
                                )
                                Spacer(modifier = GlanceModifier.width(6.dp))
                                Column(modifier = GlanceModifier.defaultWeight()) {
                                    Text(
                                        text = when {
                                            isLocked && missingBgLocation -> "Sessiz Mod Aktif"
                                            isLocked -> "Konum Kilidi Aktif"
                                            else -> "Konum Bazlı Sessize Alma"
                                        },
                                        style = TextStyle(
                                            color = when {
                                                hasPhoto -> whiteText
                                                isLocked -> GlanceTheme.colors.primary
                                                else -> GlanceTheme.colors.onSurface
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = when {
                                            isLocked && missingBgLocation -> "Manuel açın (arka plan konum izni yok)"
                                            isLocked -> "Ayrılınca ses otomatik açılacak"
                                            else -> "Bulunduğunuz konumda sessize alın"
                                        },
                                        style = TextStyle(
                                            color = if (hasPhoto) secondaryWhiteText else GlanceTheme.colors.onSurfaceVariant,
                                            fontSize = 10.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            Spacer(modifier = GlanceModifier.width(4.dp))

                            val badgeModifier = if (hasPhoto) {
                                GlanceModifier
                                    .background(ImageProvider(R.drawable.bg_widget_photo_pill))
                                    .cornerRadius(100.dp)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            } else {
                                GlanceModifier
                                    .background(
                                        if (isLocked) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant
                                    )
                                    .cornerRadius(100.dp)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            }
                            Box(
                                modifier = badgeModifier,
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isLocked) "SESSİZ" else "NORMAL",
                                    style = TextStyle(
                                        color = when {
                                            hasPhoto -> whiteText
                                            isLocked -> GlanceTheme.colors.onPrimaryContainer
                                            else -> GlanceTheme.colors.onSurfaceVariant
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = GlanceModifier.height(6.dp))

                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val primaryActionModifier = when {
                                isLocked -> GlanceModifier
                                    .defaultWeight()
                                    .height(48.dp)
                                    .clickable(actionRunCallback<SilenceUntilExitAction>())
                                    .background(GlanceTheme.colors.primary)
                                    .cornerRadius(100.dp)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                hasPhoto -> GlanceModifier
                                    .defaultWeight()
                                    .height(48.dp)
                                    .clickable(actionRunCallback<SilenceUntilExitAction>())
                                    .background(ImageProvider(R.drawable.bg_widget_photo_pill))
                                    .cornerRadius(100.dp)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                else -> GlanceModifier
                                    .defaultWeight()
                                    .height(48.dp)
                                    .clickable(actionRunCallback<SilenceUntilExitAction>())
                                    .background(GlanceTheme.colors.primaryContainer)
                                    .cornerRadius(100.dp)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            }
                            Box(
                                modifier = primaryActionModifier,
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when {
                                        isLocked && missingBgLocation -> "Sessize Alındı"
                                        isLocked -> "Konum Kilitli"
                                        else -> "Ayrılana Kadar Sessize Al"
                                    },
                                    style = TextStyle(
                                        color = when {
                                            isLocked -> GlanceTheme.colors.onPrimary
                                            hasPhoto -> whiteText
                                            else -> GlanceTheme.colors.onPrimaryContainer
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    maxLines = 1
                                )
                            }

                            Spacer(modifier = GlanceModifier.width(8.dp))

                            val unmuteModifier = if (hasPhoto) {
                                GlanceModifier
                                    .height(48.dp)
                                    .clickable(actionRunCallback<UnmuteAction>())
                                    .background(ImageProvider(R.drawable.bg_widget_photo_pill))
                                    .cornerRadius(100.dp)
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            } else {
                                GlanceModifier
                                    .height(48.dp)
                                    .clickable(actionRunCallback<UnmuteAction>())
                                    .background(GlanceTheme.colors.secondaryContainer)
                                    .cornerRadius(100.dp)
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            }
                            Box(
                                modifier = unmuteModifier,
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Sesi Aç",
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
                }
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
            defaultSize = DpSize(110.dp, 110.dp)
        )
        val bgBitmaps = WidgetMosqueBackground.loadWidgetMosqueBitmaps(
            context = context,
            candidateSizes = candidateSizes
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val isLocked = prefs[WidgetStateKeys.IS_LOCATION_LOCKED] ?: initialLocked
            val bgBitmap: Bitmap? = WidgetMosqueBackground.selectWidgetBitmapForSize(bgBitmaps, LocalSize.current)
            val hasPhoto = bgBitmap != null
            val whiteText = ColorProvider(Color.White)

            ExpressiveGlanceTheme(context) {
                val rootModifier = if (hasPhoto) {
                    GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(28.dp)
                } else {
                    GlanceModifier
                        .fillMaxSize()
                        .background(
                            if (isLocked) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surface
                        )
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
                            .clickable(actionRunCallback<SilenceToggleAction>())
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val iconCircleModifier = when {
                            isLocked -> GlanceModifier
                                .size(34.dp)
                                .background(GlanceTheme.colors.primary)
                                .cornerRadius(100.dp)
                            hasPhoto -> GlanceModifier
                                .size(34.dp)
                                .background(ImageProvider(R.drawable.bg_widget_photo_pill))
                                .cornerRadius(100.dp)
                            else -> GlanceModifier
                                .size(34.dp)
                                .background(GlanceTheme.colors.secondaryContainer)
                                .cornerRadius(100.dp)
                        }
                        Box(
                            modifier = iconCircleModifier,
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                provider = ImageProvider(
                                    if (isLocked) R.drawable.ic_widget_bell_off else R.drawable.ic_widget_bell
                                ),
                                contentDescription = if (isLocked) "Sessizden çıkar" else "Sessize al",
                                modifier = GlanceModifier.size(18.dp),
                                colorFilter = ColorFilter.tint(
                                    when {
                                        isLocked -> GlanceTheme.colors.onPrimary
                                        hasPhoto -> whiteText
                                        else -> GlanceTheme.colors.onSecondaryContainer
                                    }
                                )
                            )
                        }
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = if (isLocked) "Sesi Aç" else "Sessize Al",
                            style = TextStyle(
                                color = when {
                                    hasPhoto -> whiteText
                                    isLocked -> GlanceTheme.colors.onPrimaryContainer
                                    else -> GlanceTheme.colors.onSurface
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1
                        )
                    }
                }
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
            defaultSize = DpSize(110.dp, 110.dp)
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
            val hasPhoto = bgBitmap != null
            val whiteText = ColorProvider(Color.White)
            val secondaryWhiteText = ColorProvider(Color.White.copy(alpha = 0.80f))

            ExpressiveGlanceTheme(context) {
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
                            .padding(8.dp)
                            .clickable(actionStartActivity(openKuranIntent)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val iconCircleModifier = if (hasPhoto) {
                            GlanceModifier
                                .size(34.dp)
                                .background(ImageProvider(R.drawable.bg_widget_photo_pill))
                                .cornerRadius(100.dp)
                        } else {
                            GlanceModifier
                                .size(34.dp)
                                .background(GlanceTheme.colors.primaryContainer)
                                .cornerRadius(100.dp)
                        }
                        Box(
                            modifier = iconCircleModifier,
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_kuran),
                                contentDescription = "Kur'an-ı Kerim",
                                modifier = GlanceModifier.size(18.dp),
                                colorFilter = ColorFilter.tint(
                                    if (hasPhoto) whiteText else GlanceTheme.colors.onPrimaryContainer
                                )
                            )
                        }
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = "Kur'an",
                            style = TextStyle(
                                color = if (hasPhoto) whiteText else GlanceTheme.colors.onSurface,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = badge,
                            style = TextStyle(
                                color = if (hasPhoto) secondaryWhiteText else GlanceTheme.colors.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
