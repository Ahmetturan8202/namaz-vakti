package com.example.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.R
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.geofence.MosqueGeofenceManager
import com.example.ui.kuran.KuranActivity

class QuickSilenceGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val isLocked = runCatching { MosqueGeofenceManager.isTempLocationLocked(context) }.getOrDefault(false)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        provideContent {
            ExpressiveGlanceTheme(context) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.surface)
                        .cornerRadius(28.dp)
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
                                    if (isLocked) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant
                                )
                            )
                            Spacer(modifier = GlanceModifier.width(6.dp))
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                Text(
                                    text = if (isLocked) "Konum Kilidi Aktif" else "Konum Bazlı Sessize Alma",
                                    style = TextStyle(
                                        color = if (isLocked) GlanceTheme.colors.primary else GlanceTheme.colors.onSurface,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                                Text(
                                    text = if (isLocked) "Ayrılınca ses otomatik açılacak" else "Bulunduğunuz konumda sessize alın",
                                    style = TextStyle(
                                        color = GlanceTheme.colors.onSurfaceVariant,
                                        fontSize = 10.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = GlanceModifier.width(4.dp))

                        Box(
                            modifier = GlanceModifier
                                .background(
                                    if (isLocked) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant
                                )
                                .cornerRadius(100.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isLocked) "SESSİZ" else "NORMAL",
                                style = TextStyle(
                                    color = if (isLocked) {
                                        GlanceTheme.colors.onPrimaryContainer
                                    } else {
                                        GlanceTheme.colors.onSurfaceVariant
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
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(48.dp)
                                .clickable(actionRunCallback<SilenceUntilExitAction>())
                                .background(
                                    if (isLocked) GlanceTheme.colors.primary else GlanceTheme.colors.primaryContainer
                                )
                                .cornerRadius(100.dp)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isLocked) "Konum Kilitli" else "Ayrılana Kadar Sessize Al",
                                style = TextStyle(
                                    color = if (isLocked) {
                                        GlanceTheme.colors.onPrimary
                                    } else {
                                        GlanceTheme.colors.onPrimaryContainer
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                ),
                                maxLines = 1
                            )
                        }

                        Spacer(modifier = GlanceModifier.width(8.dp))

                        Box(
                            modifier = GlanceModifier
                                .height(48.dp)
                                .clickable(actionRunCallback<UnmuteAction>())
                                .background(GlanceTheme.colors.secondaryContainer)
                                .cornerRadius(100.dp)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Sesi Aç",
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
            }
        }
    }
}

class MiniSilenceGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val isLocked = runCatching { MosqueGeofenceManager.isTempLocationLocked(context) }.getOrDefault(false)

        provideContent {
            ExpressiveGlanceTheme(context) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(actionRunCallback<SilenceToggleAction>())
                        .background(
                            if (isLocked) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surface
                        )
                        .cornerRadius(28.dp)
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(34.dp)
                            .background(
                                if (isLocked) GlanceTheme.colors.primary else GlanceTheme.colors.secondaryContainer
                            )
                            .cornerRadius(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(
                                if (isLocked) R.drawable.ic_widget_bell_off else R.drawable.ic_widget_bell
                            ),
                            contentDescription = if (isLocked) "Sessizden çıkar" else "Sessize al",
                            modifier = GlanceModifier.size(18.dp),
                            colorFilter = ColorFilter.tint(
                                if (isLocked) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onSecondaryContainer
                            )
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = if (isLocked) "Sesi Aç" else "Sessize Al",
                        style = TextStyle(
                            color = if (isLocked) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface,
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

class KuranGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
        val lastPage = prefs.getInt("last_read_page", 0)
            .coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, QuranCatalog.TOTAL_PAGES)
        val badge = if (lastPage == 0) "Fâtiha" else "s. $lastPage"
        val openKuranIntent = Intent(context, KuranActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("EXTRA_START_PAGE", lastPage)
        }

        provideContent {
            ExpressiveGlanceTheme(context) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.surface)
                        .cornerRadius(28.dp)
                        .padding(8.dp)
                        .clickable(actionStartActivity(openKuranIntent)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(34.dp)
                            .background(GlanceTheme.colors.primaryContainer)
                            .cornerRadius(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_kuran),
                            contentDescription = "Kur'an-ı Kerim",
                            modifier = GlanceModifier.size(18.dp),
                            colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer)
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "Kur'an",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = badge,
                        style = TextStyle(
                            color = GlanceTheme.colors.primary,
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
