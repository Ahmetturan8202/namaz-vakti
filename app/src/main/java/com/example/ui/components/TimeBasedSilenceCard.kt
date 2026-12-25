package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.geofence.NextSilenceOccurrence
import com.example.geofence.PrayerSilenceSchedule
import com.example.geofence.PrayerTimeSilenceConfig
import com.example.geofence.PrayerTimeSilenceManager
import com.example.geofence.SilencePrayer
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class DayChipOption(val index: Int, val label: String, val fullName: String)

private val WEEK_DAYS = listOf(
    DayChipOption(1, "Pzt", "Pazartesi"),
    DayChipOption(2, "Sal", "Salı"),
    DayChipOption(3, "Çar", "Çarşamba"),
    DayChipOption(4, "Per", "Perşembe"),
    DayChipOption(5, "Cum", "Cuma"),
    DayChipOption(6, "Cmt", "Cumartesi"),
    DayChipOption(7, "Paz", "Pazar")
)

private val DURATION_PRESETS = listOf(15, 20, 30, 45, 60)

/**
 * Konumdan bağımsız, vakit geldiğinde otomatik sessize alma ayar kartı.
 * Her vakit için gün seçimi (Pzt-Paz) ve sessizde kalma süresi (5-120 dk) sunar.
 */
@Composable
fun TimeBasedSilenceCard(
    config: PrayerTimeSilenceConfig,
    hasDndAccess: Boolean,
    onRequestDndAccess: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onSetVibrateOnly: (Boolean) -> Unit,
    onTogglePrayer: (SilencePrayer, Boolean) -> Unit,
    onToggleDay: (SilencePrayer, Int) -> Unit,
    onSetDays: (SilencePrayer, String) -> Unit,
    onSetDuration: (SilencePrayer, Int) -> Unit,
    onApplyToAll: (String, Int) -> Unit,
    onEndSilenceNow: () -> Unit
) {
    var expandedPrayer by remember { mutableStateOf<SilencePrayer?>(null) }
    val enabledCount = remember(config.schedules) { config.schedules.count { it.enabled } }

    Card(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            width = if (config.masterEnabled || config.isCurrentlySilenced) 1.2.dp else 1.dp,
            color = when {
                config.isCurrentlySilenced -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                config.masterEnabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("time_based_silence_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Vakit Gelince Sessize Al",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(AppDimens.SmallRadius),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "Konumdan Bağımsız",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = if (config.masterEnabled) "$enabledCount vakit aktif" else "Kapalı",
                                fontSize = 11.5.sp,
                                color = if (config.masterEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Switch(
                    checked = config.masterEnabled,
                    onCheckedChange = onToggleMaster,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.testTag("switch_time_silence_master")
                )
            }

            // Description
            Text(
                text = "Seçtiğiniz gün ve namaz vakitlerinde telefon otomatik sessize alınır, belirlenen dakika sonunda eski ses moduna döner.",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Active session banner
            if (config.isCurrentlySilenced) {
                val endText = remember(config.activeEndMillis) {
                    if (config.activeEndMillis > 0L) {
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(config.activeEndMillis))
                    } else ""
                }
                Surface(
                    shape = RoundedCornerShape(AppDimens.ChipRadius),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Şu An Sessizde (${config.activePrayerName ?: "Vakit"})",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (endText.isNotEmpty()) {
                                    Text(
                                        text = "$endText'e kadar sessizde kalacak",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        TextButton(
                            onClick = onEndSilenceNow,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("time_silence_unmute_now_button")
                        ) {
                            Text(
                                text = "Sesi Aç",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // DND Permission warning when needed (does NOT require location permission!)
            if (!hasDndAccess) {
                Surface(
                    shape = RoundedCornerShape(AppDimens.ChipRadius),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoNotDisturbOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Rahatsız Etmeyin (DND) izni gerekli. Bu özellik için konum izni gerekmez.",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 16.sp
                            )
                        }
                        Button(
                            onClick = onRequestDndAccess,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("time_silence_dnd_button")
                        ) {
                            Text(
                                text = "DND İznini Ver",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Expandable Settings when master toggle is ON
            AnimatedVisibility(
                visible = config.masterEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Next scheduled silence indicator
                    config.nextOccurrence?.let { next ->
                        NextSilenceBanner(next = next)
                    } ?: run {
                        if (enabledCount == 0 || config.schedules.none { it.enabled && it.selectedDays.isNotEmpty() }) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "En az bir vakit ve gün seçerek otomatik sessize almayı planlayın.",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Mode selector: Titreşim vs Tam Sessiz
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Sessizlik Modu",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SilenceModeOptionPill(
                                label = "Titreşim",
                                icon = Icons.Default.Vibration,
                                selected = config.vibrateOnly,
                                onClick = { onSetVibrateOnly(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("time_silence_mode_vibrate")
                            )
                            SilenceModeOptionPill(
                                label = "Tam Sessiz",
                                icon = Icons.Default.NotificationsOff,
                                selected = !config.vibrateOnly,
                                onClick = { onSetVibrateOnly(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("time_silence_mode_silent")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Per-prayer schedule list
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Vakit Bazlı Gün ve Süre Ayarları",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Dokun & Ayarla",
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        config.schedules.forEach { schedule ->
                            PrayerSilenceRow(
                                schedule = schedule,
                                isExpanded = expandedPrayer == schedule.prayer,
                                onExpandToggle = {
                                    expandedPrayer = if (expandedPrayer == schedule.prayer) null else schedule.prayer
                                },
                                onEnabledChange = { onTogglePrayer(schedule.prayer, it) },
                                onToggleDay = { dayIndex -> onToggleDay(schedule.prayer, dayIndex) },
                                onSetDays = { csv -> onSetDays(schedule.prayer, csv) },
                                onSetDuration = { minutes -> onSetDuration(schedule.prayer, minutes) },
                                onApplyToAll = { onApplyToAll(schedule.daysCsv, schedule.durationMinutes) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NextSilenceBanner(next: NextSilenceOccurrence) {
    val dayLabel = remember(next.triggerMillis, next.isToday) {
        if (next.isToday) {
            "Bugün"
        } else {
            val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
            val target = Calendar.getInstance().apply { timeInMillis = next.triggerMillis }
            if (tomorrow.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                tomorrow.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
            ) {
                "Yarın"
            } else {
                SimpleDateFormat("EEE", Locale.forLanguageTag("tr-TR")).format(Date(next.triggerMillis))
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("time_silence_next_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.EventAvailable,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Sıradaki: ${next.prayer.shortName} • $dayLabel ${next.timeStr} (${next.durationMinutes} dk sessiz)",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SilenceModeOptionPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PrayerSilenceRow(
    schedule: PrayerSilenceSchedule,
    isExpanded: Boolean,
    onExpandToggle: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onToggleDay: (Int) -> Unit,
    onSetDays: (String) -> Unit,
    onSetDuration: (Int) -> Unit,
    onApplyToAll: () -> Unit
) {
    val icon = remember(schedule.prayer) {
        when (schedule.prayer) {
            SilencePrayer.FAJR -> Icons.Default.WbTwilight
            SilencePrayer.DHUHR -> Icons.Default.WbSunny
            SilencePrayer.ASR -> Icons.Default.LightMode
            SilencePrayer.MAGHRIB -> Icons.Default.NightsStay
            SilencePrayer.ISHA -> Icons.Default.Bedtime
        }
    }

    Surface(
        shape = RoundedCornerShape(AppDimens.ChipRadius),
        color = if (isExpanded) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("time_silence_prayer_row_${schedule.prayer.key}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (clickable to expand)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpandToggle)
                    .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                    .heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (schedule.enabled) 1f else 0.55f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (schedule.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (schedule.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = schedule.prayer.displayName,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!schedule.todayTime.isNullOrBlank()) {
                                Text(
                                    text = schedule.todayTime.take(5),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Text(
                            text = schedule.summaryText(),
                            fontSize = 11.sp,
                            color = if (schedule.enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Daralt" else "Genişlet",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )

                Spacer(modifier = Modifier.width(4.dp))

                Switch(
                    checked = schedule.enabled,
                    onCheckedChange = onEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.testTag("switch_time_silence_${schedule.prayer.key}")
                )
            }

            // Expanded controls: Days & Duration
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Day selection
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Hangi Günlerde Sessize Alınsın?",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // Quick day presets
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QuickPresetChip(
                                label = "Her Gün",
                                selected = schedule.daysCsv == PrayerTimeSilenceManager.ALL_DAYS_CSV,
                                onClick = { onSetDays(PrayerTimeSilenceManager.ALL_DAYS_CSV) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickPresetChip(
                                label = "Hafta İçi",
                                selected = schedule.daysCsv == PrayerTimeSilenceManager.WEEKDAYS_CSV,
                                onClick = { onSetDays(PrayerTimeSilenceManager.WEEKDAYS_CSV) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickPresetChip(
                                label = "Sadece Cuma",
                                selected = schedule.daysCsv == PrayerTimeSilenceManager.FRIDAY_ONLY_CSV,
                                onClick = { onSetDays(PrayerTimeSilenceManager.FRIDAY_ONLY_CSV) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Individual day chips (48dp accessible touch target per chip)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            WEEK_DAYS.forEach { day ->
                                val isSelected = schedule.selectedDays.contains(day.index)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(AppDimens.SmallRadius))
                                        .clickable { onToggleDay(day.index) }
                                        .semantics {
                                            contentDescription = "${day.fullName} ${if (isSelected) "seçili" else "seçili değil"}"
                                        }
                                        .testTag("day_chip_${schedule.prayer.key}_${day.index}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(AppDimens.SmallRadius),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(
                                            width = 0.8.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 2.dp)
                                            .height(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = day.label,
                                                fontSize = 10.5.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Duration selection
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Kaç Dakika Sessizde Kalsın?",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(AppDimens.SmallRadius),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "${schedule.durationMinutes} dk",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Slider(
                            value = schedule.durationMinutes.toFloat(),
                            onValueChange = { raw ->
                                val snapped = ((raw / 5f).roundToInt() * 5)
                                    .coerceIn(
                                        PrayerTimeSilenceManager.MIN_DURATION_MINUTES,
                                        PrayerTimeSilenceManager.MAX_DURATION_MINUTES
                                    )
                                onSetDuration(snapped)
                            },
                            valueRange = PrayerTimeSilenceManager.MIN_DURATION_MINUTES.toFloat()..PrayerTimeSilenceManager.MAX_DURATION_MINUTES.toFloat(),
                            steps = ((PrayerTimeSilenceManager.MAX_DURATION_MINUTES - PrayerTimeSilenceManager.MIN_DURATION_MINUTES) / 5) - 1,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("slider_duration_${schedule.prayer.key}")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DURATION_PRESETS.forEach { preset ->
                                QuickPresetChip(
                                    label = "$preset dk",
                                    selected = schedule.durationMinutes == preset,
                                    onClick = { onSetDuration(preset) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Apply to all button
                    FilledTonalButton(
                        onClick = onApplyToAll,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("apply_all_time_silence_${schedule.prayer.key}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Bu Gün ve Süreyi Tüm Vakitlere Uygula",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(AppDimens.SmallRadius))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(AppDimens.SmallRadius),
            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                width = 0.8.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}
