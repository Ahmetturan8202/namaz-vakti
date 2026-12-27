package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppDatabase
import com.example.data.local.DailyTrackingBarPoint
import com.example.data.local.HeatmapDayCell
import com.example.data.local.PrayerBreakdownStat
import com.example.data.local.PrayerStatsLogic
import com.example.data.local.StatsPeriod
import com.example.ui.theme.AppDimens
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveTick
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.CancellationException

@Composable
fun PrayerStatsScreen(
    onNavigateBack: () -> Unit
) {
    PredictiveBackHandler { progress ->
        try {
            progress.collect { }
            onNavigateBack()
        } catch (_: CancellationException) {
        }
    }

    val context = LocalContext.current
    val view = LocalView.current
    val dao = remember(context) { AppDatabase.getInstance(context).prayerTrackingDao() }
    val records by remember(dao) { dao.observeRecentDays(180) }.collectAsState(initial = emptyList())
    var selectedPeriod by remember { mutableStateOf(StatsPeriod.WEEKLY) }
    val today = remember { LocalDate.now() }
    val snapshot = remember(records, selectedPeriod, today) {
        PrayerStatsLogic.buildSnapshot(
            records = records,
            period = selectedPeriod,
            referenceDate = today,
            heatmapWeeksCount = 13
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("prayer_stats_screen")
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
            item {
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
                        modifier = Modifier.testTag("stats_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Namaz İstatistikleri",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Düzenlilik, seriler ve vakit bazlı analiz",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Period toggle
            item {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stats_period_toggle")
                ) {
                    val periods = StatsPeriod.entries
                    periods.forEachIndexed { index, period ->
                        SegmentedButton(
                            selected = selectedPeriod == period,
                            onClick = {
                                view.performExpressiveTick()
                                selectedPeriod = period
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = periods.size
                            ),
                            modifier = Modifier
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("stats_period_${period.name.lowercase(Locale.ROOT)}")
                        ) {
                            Text(
                                text = period.label,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Streaks & overall summary
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                ) {
                    StreakMetricCard(
                        icon = Icons.Outlined.LocalFireDepartment,
                        label = "Mevcut Seri",
                        value = "${snapshot.currentStreak} gün",
                        highlight = snapshot.currentStreak > 0,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stats_current_streak_card")
                    )
                    StreakMetricCard(
                        icon = Icons.Outlined.EmojiEvents,
                        label = "En Uzun Seri",
                        value = "${snapshot.longestStreak} gün",
                        highlight = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stats_longest_streak_card")
                    )
                }
            }

            // Bar chart (Canvas)
            item {
                Surface(
                    shape = RoundedCornerShape(AppDimens.CardRadius),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stats_bar_chart_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppDimens.SpaceMD),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.BarChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "${selectedPeriod.label} Kılınan Vakitler",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "%${snapshot.overallPercentage}",
                                    style = TabularNumberSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "${snapshot.totalCompletedInPeriod} / ${snapshot.totalPossibleInPeriod} vakit tamamlandı",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        PrayerBarChartCanvas(
                            points = snapshot.barPoints,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(148.dp)
                        )

                        BarChartAxisLabels(points = snapshot.barPoints)
                    }
                }
            }

            // Per-prayer breakdown & most missed highlight
            item {
                Surface(
                    shape = RoundedCornerShape(AppDimens.CardRadius),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stats_breakdown_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppDimens.SpaceMD),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                    ) {
                        Text(
                            text = "Vakit Bazlı Yüzdeler",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        snapshot.mostMissedPrayer?.let { missed ->
                            Surface(
                                shape = RoundedCornerShape(AppDimens.ChipRadius),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("stats_most_missed_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = AppDimens.SpaceSM, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "En çok kaçan vakit: ${missed.label} (%${missed.percentage})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        snapshot.prayerBreakdowns.forEach { stat ->
                            val isMostMissed = snapshot.mostMissedPrayer?.prayerKey == stat.prayerKey
                            PrayerBreakdownRow(
                                stat = stat,
                                highlightMissed = isMostMissed
                            )
                        }
                    }
                }
            }

            // 3-month calendar heatmap (13 weeks x 7 days)
            item {
                val trLocale = remember { Locale.forLanguageTag("tr-TR") }
                val formatter = remember(trLocale) { DateTimeFormatter.ofPattern("d MMM", trLocale) }
                val rangeLabel = remember(snapshot.heatmapWeeks, formatter) {
                    val start = snapshot.heatmapWeeks.firstOrNull()?.firstOrNull()?.date
                    val end = today
                    if (start != null) "${start.format(formatter)} – ${end.format(formatter)}" else "Son 3 ay"
                }

                Surface(
                    shape = RoundedCornerShape(AppDimens.CardRadius),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stats_heatmap_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppDimens.SpaceMD),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Son 3 Ay Takvimi",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = rangeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(
                                verticalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.height(122.dp)
                            ) {
                                listOf("P", "S", "Ç", "P", "C", "C", "P").forEach { d ->
                                    Text(
                                        text = d,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(14.dp)
                                    )
                                }
                            }
                            PrayerHeatmapCanvas(
                                weeks = snapshot.heatmapWeeks,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(122.dp)
                            )
                        }

                        // Intensity legend
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Az",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val primary = MaterialTheme.colorScheme.primary
                            val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            listOf(
                                emptyColor,
                                primary.copy(alpha = 0.25f),
                                primary.copy(alpha = 0.45f),
                                primary.copy(alpha = 0.65f),
                                primary.copy(alpha = 0.85f),
                                primary
                            ).forEach { swatch ->
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(swatch)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "5/5",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun StreakMetricCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = if (highlight) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlight) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = value,
                style = TabularNumberSmall.copy(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
                color = if (highlight) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlight) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun PrayerBarChartCanvas(
    points: List<DailyTrackingBarPoint>,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val partial = MaterialTheme.colorScheme.primary.copy(alpha = 0.58f)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)

    Canvas(modifier = modifier) {
        if (points.isEmpty()) return@Canvas
        val count = points.size
        val spacing = if (count <= 7) 12.dp.toPx() else 2.5.dp.toPx()
        val totalSpacing = spacing * (count - 1).coerceAtLeast(0)
        val barWidth = ((size.width - totalSpacing) / count).coerceAtLeast(2f)
        val corner = (barWidth / 2f).coerceAtMost(10.dp.toPx())

        // Reference line for 5/5 (top) and mid
        drawLine(
            color = gridLineColor,
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = gridLineColor,
            start = Offset(0f, size.height * 0.5f),
            end = Offset(size.width, size.height * 0.5f),
            strokeWidth = 1.dp.toPx()
        )

        points.forEachIndexed { idx, pt ->
            val x = idx * (barWidth + spacing)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(x, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = CornerRadius(corner, corner)
            )
            val ratio = (pt.completedCount / 5f).coerceIn(0f, 1f)
            if (ratio > 0f) {
                val barHeight = (size.height * ratio).coerceAtLeast(barWidth.coerceAtMost(size.height))
                drawRoundRect(
                    color = if (pt.completedCount == 5) primary else partial,
                    topLeft = Offset(x, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(corner, corner)
                )
            }
        }
    }
}

@Composable
private fun BarChartAxisLabels(points: List<DailyTrackingBarPoint>) {
    if (points.isEmpty()) return
    if (points.size <= 7) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${pt.completedCount}/5",
                        style = TabularNumberSmall.copy(fontSize = 10.sp),
                        color = if (pt.isToday) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = if (pt.isToday) "Bugün" else pt.dayShortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (pt.isToday) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (pt.isToday) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = points.first().dayShortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = points[points.size / 2].dayShortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Bugün",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun PrayerBreakdownRow(
    stat: PrayerBreakdownStat,
    highlightMissed: Boolean
) {
    val barColor = if (highlightMissed) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stat.label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (highlightMissed) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (highlightMissed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = "${stat.completedDays}/${stat.totalDays} gün · %${stat.percentage}",
                style = TabularNumberSmall,
                color = if (highlightMissed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(trackColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((stat.percentage / 100f).coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun PrayerHeatmapCanvas(
    weeks: List<List<HeatmapDayCell>>,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val futureColor = MaterialTheme.colorScheme.surfaceContainerLow
    val todayStrokeColor = MaterialTheme.colorScheme.onSurface

    Canvas(modifier = modifier) {
        if (weeks.isEmpty()) return@Canvas
        val numWeeks = weeks.size
        val numDays = 7
        val gap = 4.dp.toPx()
        val cellWidth = ((size.width - gap * (numWeeks - 1)) / numWeeks).coerceAtLeast(2f)
        val cellHeight = ((size.height - gap * (numDays - 1)) / numDays).coerceAtLeast(2f)
        val cellSize = minOf(cellWidth, cellHeight)
        val totalGridWidth = cellSize * numWeeks + gap * (numWeeks - 1)
        val offsetX = ((size.width - totalGridWidth) / 2f).coerceAtLeast(0f)
        val totalGridHeight = cellSize * numDays + gap * (numDays - 1)
        val offsetY = ((size.height - totalGridHeight) / 2f).coerceAtLeast(0f)
        val radius = 3.dp.toPx().coerceAtMost(cellSize / 3f)

        weeks.forEachIndexed { wIdx, days ->
            days.forEachIndexed { dIdx, cell ->
                val left = offsetX + wIdx * (cellSize + gap)
                val top = offsetY + dIdx * (cellSize + gap)
                val fill = when {
                    cell.isFuture -> futureColor
                    cell.completedCount <= 0 -> emptyColor
                    cell.completedCount == 1 -> primary.copy(alpha = 0.25f)
                    cell.completedCount == 2 -> primary.copy(alpha = 0.45f)
                    cell.completedCount == 3 -> primary.copy(alpha = 0.65f)
                    cell.completedCount == 4 -> primary.copy(alpha = 0.85f)
                    else -> primary
                }
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(left, top),
                    size = Size(cellSize, cellSize),
                    cornerRadius = CornerRadius(radius, radius)
                )
                if (cell.isToday) {
                    drawRoundRect(
                        color = todayStrokeColor,
                        topLeft = Offset(left, top),
                        size = Size(cellSize, cellSize),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }
    }
}
