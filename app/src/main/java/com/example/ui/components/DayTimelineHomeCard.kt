package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DayTimelineLogic
import com.example.data.local.TimelinePeriodType
import com.example.data.local.entity.PrayerDayEntity
import com.example.ui.screens.SolarArcCanvas
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun DayTimelineHomeCard(
    today: PrayerDayEntity?,
    upcomingDays: List<PrayerDayEntity>,
    onOpenTimeline: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            nowMs = System.currentTimeMillis()
            delay(60_000L)
        }
    }
    val yesterday = remember(today, upcomingDays) {
        val dateStr = today?.date ?: return@remember null
        val prev = runCatching { java.time.LocalDate.parse(dateStr).minusDays(1).toString() }.getOrNull()
        upcomingDays.firstOrNull { it.date == prev }
    }
    val tomorrow = remember(today, upcomingDays) {
        val dateStr = today?.date ?: return@remember null
        val next = runCatching { java.time.LocalDate.parse(dateStr).plusDays(1).toString() }.getOrNull()
        upcomingDays.firstOrNull { it.date == next }
    }
    val snapshot = remember(yesterday, today, tomorrow, nowMs) {
        today?.let { DayTimelineLogic.computeTimelineForClock(yesterday, it, tomorrow, nowMs) }
    } ?: return

    val kusluk = snapshot.intervals.firstOrNull { it.type == TimelinePeriodType.ISRAK_KUSLUK }
    val teheccud = snapshot.intervals.firstOrNull { it.type == TimelinePeriodType.TEHECCUD }

    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimens.CardRadius))
            .clickable(onClick = onOpenTimeline)
            .testTag("home_card_day_timeline"),
        shape = RoundedCornerShape(AppDimens.CardRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                Icon(
                    imageVector = Icons.Outlined.WbTwilight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Günün Zaman Çizelgesi",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (snapshot.activeKerahat != null) {
                    Text(
                        text = "Kerahat (${snapshot.activeKerahatMinutesLeft} dk)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            SolarArcCanvas(
                snapshot = snapshot,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                kusluk?.let {
                    Text(
                        text = "Kuşluk: ${it.startText}–${it.endText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                teheccud?.let {
                    Text(
                        text = "Teheccüd: ${it.startText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
