package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun PrayerTimeCard(
    name: String,
    arabicName: String,
    time: String,
    isActive: Boolean,
    isNext: Boolean,
    isPassed: Boolean,
    notificationEnabled: Boolean,
    onToggleNotification: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (name) {
        "İmsak" -> Icons.Default.NightsStay
        "Güneş" -> Icons.Default.WbTwilight
        "Öğle" -> Icons.Default.WbSunny
        "İkindi" -> Icons.Default.Brightness5
        "Akşam" -> Icons.Default.Brightness4
        "Yatsı" -> Icons.Default.Bedtime
        else -> Icons.Default.AccessTime
    }

    val cardBg = when {
        isActive -> MaterialTheme.colorScheme.outlineVariant
        isNext -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    val borderColor = when {
        isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        isNext -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        shape = RoundedCornerShape(AppDimens.ControlRadius),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(if (isActive) 1.2.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("prayer_card_${name.lowercase(java.util.Locale.ROOT)}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (isActive || isNext) 0.dp else 16.dp, end = 16.dp, top = 13.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left Accent Glow Bar for Active / Next
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (isActive || isNext) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(44.dp)
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }

                // Circular Icon Container
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            1.dp,
                            if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = name,
                        tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Prayer Name & Subtitle
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = name,
                            fontSize = 17.sp,
                            fontWeight = if (isActive || isNext) FontWeight.Bold else FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isActive) {
                            Text(
                                text = "VAKTİN İÇİNDESİNİZ",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(AppDimens.PillRadius))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(AppDimens.PillRadius))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        } else if (isNext) {
                            Surface(
                                shape = RoundedCornerShape(AppDimens.PillRadius),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "SIRADAKİ",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = arabicName,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Time & Notification Bell
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = time,
                    style = PrayerTimeTextStyle.copy(fontSize = 21.sp),
                    color = if (isActive) MaterialTheme.colorScheme.primary else if (isPassed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )

                // Circular Button for Notification Toggle (48dp touch target, 38dp visual)
                IconButton(
                    onClick = onToggleNotification,
                    modifier = Modifier.testTag("notification_toggle_${name.lowercase(java.util.Locale.ROOT)}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (notificationEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            .border(
                                1.dp,
                                if (notificationEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant,
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (notificationEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                            contentDescription = "Bildirim",
                            tint = if (notificationEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Ultra-slim, elegant prayer card designed for a compact, non-scrollable 2-column grid.
 */
@Composable
fun CompactPrayerGridCell(
    name: String,
    time: String,
    isActive: Boolean,
    notificationEnabled: Boolean,
    onToggleNotification: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (name) {
        "İmsak" -> Icons.Default.NightsStay
        "Güneş" -> Icons.Default.WbTwilight
        "Öğle" -> Icons.Default.WbSunny
        "İkindi" -> Icons.Default.Brightness5
        "Akşam" -> Icons.Default.Brightness4
        "Yatsı" -> Icons.Default.Bedtime
        else -> Icons.Default.AccessTime
    }

    val cardBg = when {
        isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    val borderColor = when {
        isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.70f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(AppDimens.ChipRadius),
        color = cardBg,
        border = BorderStroke(if (isActive) 1.2.dp else 1.dp, borderColor),
        modifier = modifier
            .testTag("prayer_compact_${name.lowercase(java.util.Locale.ROOT)}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Icon & Name
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = name,
                        tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Text(
                    text = name,
                    fontSize = 12.5.sp,
                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Time & Notification Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = time,
                    style = PrayerTimeTextStyle.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )

                IconButton(
                    onClick = onToggleNotification,
                    modifier = Modifier.testTag("toggle_bell_${name.lowercase(java.util.Locale.ROOT)}")
                ) {
                    Icon(
                        imageVector = if (notificationEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                        contentDescription = "$name Bildirimi",
                        tint = if (notificationEnabled) {
                            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.40f)
                        },
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

