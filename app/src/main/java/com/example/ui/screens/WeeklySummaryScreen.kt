package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.alarm.WeeklySummaryScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.QuranReadingTracker
import com.example.data.local.WeeklySummaryLogic
import com.example.data.local.WeeklySummaryPreferences
import com.example.data.local.WeeklySummaryReport
import com.example.data.local.ZikirDailyTracker
import com.example.ui.theme.AppDimens
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LiquidGlassSurface
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveTick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.CancellationException

@Composable
fun WeeklySummaryScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    var report by remember {
        mutableStateOf<WeeklySummaryReport?>(null)
    }
    var sundayNotifEnabled by remember {
        mutableStateOf(WeeklySummaryPreferences.isNotificationEnabled(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            sundayNotifEnabled = true
            WeeklySummaryPreferences.setNotificationEnabled(context, true)
            WeeklySummaryScheduler.syncSchedule(context)
        }
    }

    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(context)
            val records = runCatching { db.prayerTrackingDao().getRecentDaysDirect(30) }
                .getOrDefault(emptyList())
            val quranMap = QuranReadingTracker.readDailyMap(context)
            val zikirMap = ZikirDailyTracker.readDailyCounts(context)
            WeeklySummaryLogic.buildSummary(
                records = records,
                quranDailyMap = quranMap,
                zikirDailyMap = zikirMap
            )
        }
        report = loaded
    }

    PredictiveBackHandler { progress ->
        try {
            progress.collect { }
            onNavigateBack()
        } catch (_: CancellationException) {
        }
    }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("tr-TR")) }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("weekly_summary_screen")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AppDimens.ScreenHorizontal,
                    end = AppDimens.ScreenHorizontal,
                    top = AppDimens.SpaceXS,
                    bottom = AppDimens.SpaceXL
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
            ) {
                item(key = "top_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                    ) {
                        IconButton(
                            onClick = {
                                view.performExpressiveTick()
                                onNavigateBack()
                            },
                            modifier = Modifier.testTag("weekly_summary_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Geri",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Haftalık Özet",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = report?.let {
                                    "${it.startDate.format(dateFormatter)} - ${it.endDate.format(dateFormatter)} (önceki 7 günle kıyas)"
                                } ?: "Son 7 günün değerlendirmesi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                report?.let { summary ->
                    item(key = "hero_card") {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("weekly_summary_hero")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppDimens.SpaceMD),
                                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                            ) {
                                Text(
                                    text = summary.headlineText,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = summary.encouragementText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item(key = "prayer_metric") {
                        WeeklyComparisonMetricCard(
                            icon = Icons.Outlined.CheckCircle,
                            title = "Namaz Takibi Oranı",
                            currentValueLabel = "%${summary.prayerRateCurrent}",
                            currentDetailLabel = "${summary.prayerCompletedCurrent} / ${summary.prayerPossibleCurrent} vakit",
                            previousValueLabel = "Önceki 7 gün: %${summary.prayerRatePrevious} (${summary.prayerCompletedPrevious}/35)",
                            deltaValue = summary.prayerRateDelta,
                            deltaSuffix = " puan",
                            modifier = Modifier.testTag("weekly_metric_prayer")
                        )
                    }

                    item(key = "daily_bars") {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("weekly_daily_bars_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppDimens.SpaceMD),
                                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                            ) {
                                Text(
                                    text = "Son 7 Günün Namazları",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    summary.dailyPrayerBars.forEach { bar ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "${bar.completedCount}/5",
                                                style = TabularNumberSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 18.dp, height = 56.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                                contentAlignment = Alignment.BottomCenter
                                            ) {
                                                val fillFraction = (bar.completedCount / 5f).coerceIn(0f, 1f)
                                                if (fillFraction > 0f) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height((56f * fillFraction).dp.coerceAtLeast(8.dp))
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (bar.isToday) {
                                                                    MaterialTheme.colorScheme.primary
                                                                } else {
                                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                                                                }
                                                            )
                                                    )
                                                }
                                            }
                                            Text(
                                                text = bar.dayShortLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (bar.isToday) FontWeight.Bold else FontWeight.Normal
                                                ),
                                                color = if (bar.isToday) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "quran_metric") {
                        WeeklyComparisonMetricCard(
                            icon = Icons.AutoMirrored.Outlined.MenuBook,
                            title = "Kur'an Okuma",
                            currentValueLabel = "${summary.quranPagesCurrent} sayfa",
                            currentDetailLabel = "Son 7 günde okunan",
                            previousValueLabel = "Önceki 7 gün: ${summary.quranPagesPrevious} sayfa",
                            deltaValue = summary.quranPagesDelta,
                            deltaSuffix = " sayfa",
                            modifier = Modifier.testTag("weekly_metric_quran")
                        )
                    }

                    item(key = "zikir_metric") {
                        WeeklyComparisonMetricCard(
                            icon = Icons.Outlined.TouchApp,
                            title = "Zikir Sayısı",
                            currentValueLabel = "${summary.zikirCountCurrent}",
                            currentDetailLabel = "Son 7 günde çekilen",
                            previousValueLabel = "Önceki 7 gün: ${summary.zikirCountPrevious}",
                            deltaValue = summary.zikirCountDelta,
                            deltaSuffix = "",
                            modifier = Modifier.testTag("weekly_metric_zikir")
                        )
                    }
                }

                item(key = "sunday_notification_toggle") {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("weekly_summary_notification_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .padding(AppDimens.SpaceMD),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pazar Akşamı Özeti",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Her Pazar saat 20:00'de haftalık özet bildirimi gönder (varsayılan kapalı)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = sundayNotifEnabled,
                                onCheckedChange = { enabled ->
                                    view.performExpressiveTick()
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        sundayNotifEnabled = enabled
                                        WeeklySummaryPreferences.setNotificationEnabled(context, enabled)
                                        WeeklySummaryScheduler.syncSchedule(context)
                                    }
                                },
                                modifier = Modifier.testTag("weekly_summary_notification_switch")
                            )
                        }
                    }
                }

                item(key = "bottom_space") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun WeeklyComparisonMetricCard(
    icon: ImageVector,
    title: String,
    currentValueLabel: String,
    currentDetailLabel: String,
    previousValueLabel: String,
    deltaValue: Int,
    deltaSuffix: String,
    modifier: Modifier = Modifier
) {
    val deltaIcon = when {
        deltaValue > 0 -> Icons.AutoMirrored.Outlined.TrendingUp
        deltaValue < 0 -> Icons.AutoMirrored.Outlined.TrendingDown
        else -> Icons.Outlined.HorizontalRule
    }
    val deltaContainer = when {
        deltaValue > 0 -> MaterialTheme.colorScheme.primaryContainer
        deltaValue < 0 -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val deltaContent = when {
        deltaValue > 0 -> MaterialTheme.colorScheme.onPrimaryContainer
        deltaValue < 0 -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val deltaLabel = when {
        deltaValue > 0 -> "+$deltaValue$deltaSuffix"
        deltaValue < 0 -> "$deltaValue$deltaSuffix"
        else -> "Aynı"
    }

    LiquidGlassSurface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentDetailLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = deltaContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = deltaIcon,
                            contentDescription = null,
                            tint = deltaContent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = deltaLabel,
                            style = TabularNumberSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = deltaContent
                        )
                    }
                }
            }

            Text(
                text = currentValueLabel,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = previousValueLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
