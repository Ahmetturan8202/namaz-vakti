package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppDatabase
import com.example.data.local.QuranDailyProgress
import com.example.data.local.ZikirDailyTracker
import com.example.ui.theme.AppDimens
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveTick
import com.example.viewmodel.ZikirmatikViewModel
import java.time.LocalDate

/**
 * Ana ekran isteğe bağlı "Bugün" özet kartı:
 * - Namaz X/5, Kur'an günlük sayfa hedefi, Bugünkü zikir sayısı için 3 dairesel ilerleme halkası
 * - Her halkaya dokununca ilgili ekrana gider
 * - ReducedMotion'a uyar ve pil tüketen sürekli döngü animasyonu içermez
 */
@Composable
fun TodaySummaryBentoCard(
    quranDailyProgress: QuranDailyProgress,
    lastReadPage: Int,
    zikirmatikViewModel: ZikirmatikViewModel,
    onOpenPrayerStats: () -> Unit,
    onOpenKuranAtPage: (Int) -> Unit,
    onOpenZikirTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val db = remember(context) { AppDatabase.getInstance(context) }
    val todayIso = remember { LocalDate.now().toString() }
    val recentRecords by remember(db) {
        db.prayerTrackingDao().observeRecentDays(7)
    }.collectAsState(initial = emptyList())
    val todayPrayerCompleted = remember(recentRecords, todayIso) {
        recentRecords.firstOrNull { it.dateIso == todayIso }?.completedCount() ?: 0
    }

    val dhikrState by zikirmatikViewModel.dhikrState.collectAsStateWithLifecycle()
    val todayZikirCount by ZikirDailyTracker.todayCount.collectAsStateWithLifecycle()
    val zikirGoal = dhikrState.target.coerceAtLeast(1)

    val prayerProgress = (todayPrayerCompleted / 5f).coerceIn(0f, 1f)
    val quranGoal = quranDailyProgress.dailyGoal.coerceAtLeast(1)
    val quranProgress = (quranDailyProgress.pagesReadToday.toFloat() / quranGoal).coerceIn(0f, 1f)
    val zikirProgress = (todayZikirCount.toFloat() / zikirGoal).coerceIn(0f, 1f)

    BentoCardShell(
        contentDescriptionText = "Bugün özeti. Namaz $todayPrayerCompleted bölü 5, Kur'an ${quranDailyProgress.pagesReadToday} bölü $quranGoal sayfa, Zikir $todayZikirCount.",
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_bento_today_summary")
    ) {
        BentoCardHeaderRow(
            icon = Icons.Outlined.DonutLarge,
            title = "Bugün"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            TodaySummaryRingItem(
                title = "Namaz",
                valueLabel = "$todayPrayerCompleted/5",
                subtitle = "Vakit",
                progress = prayerProgress,
                ringColor = MaterialTheme.colorScheme.primary,
                onClick = onOpenPrayerStats,
                contentDesc = "Bugün $todayPrayerCompleted bölü 5 vakit kılındı. İstatistikleri aç.",
                modifier = Modifier
                    .weight(1f)
                    .testTag("today_summary_ring_prayer")
            )
            TodaySummaryRingItem(
                title = "Kur'an",
                valueLabel = "${quranDailyProgress.pagesReadToday}/$quranGoal",
                subtitle = "Sayfa",
                progress = quranProgress,
                ringColor = MaterialTheme.colorScheme.tertiary,
                onClick = { onOpenKuranAtPage(lastReadPage) },
                contentDesc = "Bugün ${quranDailyProgress.pagesReadToday} bölü $quranGoal sayfa okundu. Kur'an'ı aç.",
                modifier = Modifier
                    .weight(1f)
                    .testTag("today_summary_ring_quran")
            )
            TodaySummaryRingItem(
                title = "Zikir",
                valueLabel = "$todayZikirCount",
                subtitle = "Hedef $zikirGoal",
                progress = zikirProgress,
                ringColor = MaterialTheme.colorScheme.secondary,
                onClick = onOpenZikirTab,
                contentDesc = "Bugün $todayZikirCount zikir çekildi. Zikirmatik'i aç.",
                modifier = Modifier
                    .weight(1f)
                    .testTag("today_summary_ring_zikir")
            )
        }
    }
}

@Composable
private fun TodaySummaryRingItem(
    title: String,
    valueLabel: String,
    subtitle: String,
    progress: Float,
    ringColor: Color,
    onClick: () -> Unit,
    contentDesc: String,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "summary_ring_$title"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        shape = RoundedCornerShape(AppDimens.ChipRadius),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .heightIn(min = AppDimens.MinTouchTarget)
            .clip(RoundedCornerShape(AppDimens.ChipRadius))
            .clickable(
                role = Role.Button,
                onClick = {
                    view.performExpressiveTick()
                    onClick()
                }
            )
            .semantics { contentDescription = contentDesc }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier.size(60.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 6.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    if (animatedProgress > 0f) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }
                Text(
                    text = valueLabel,
                    style = TabularNumberSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
