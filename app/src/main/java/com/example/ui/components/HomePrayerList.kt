package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness2
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.NotificationsPaused
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.ui.theme.AppDimens
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressivePolygons
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorphPolygonShape
import com.example.ui.theme.PrayerTimeTextStyle
import com.example.ui.theme.expressivePressScale
import com.example.ui.theme.performExpressiveTick
import com.example.ui.theme.rememberMorph
import com.example.ui.theme.staggeredAppear
import java.util.Locale

data class HomePrayerRowData(
    val name: String,
    val time: String,
    val icon: ImageVector,
    val exactEnabled: Boolean,
    val earlyEnabled: Boolean,
    val offsetMinutes: Int,
    val mode: String,
    val isNext: Boolean,
    val isPassed: Boolean
)

fun buildHomePrayerRows(
    today: PrayerDayEntity?,
    alarmSettings: AlarmSettingsEntity,
    cleanNextName: String,
    nowSeconds: Int,
    nextPrayerName: String
): List<HomePrayerRowData> {
    val isTomorrowFajr = nextPrayerName.contains("Yarın", ignoreCase = true)
    return listOf(
        buildRow(
            "İmsak", today?.fajr ?: "--:--", Icons.Filled.NightsStay,
            alarmSettings.fajrEnabled, alarmSettings.fajrEarlyEnabled,
            alarmSettings.fajrOffsetMinutes, alarmSettings.fajrMode,
            cleanNextName, nowSeconds, isTomorrowFajr
        ),
        buildRow(
            "Güneş", today?.sunrise ?: "--:--", Icons.Filled.WbTwilight,
            alarmSettings.sunriseEnabled, alarmSettings.sunriseEarlyEnabled,
            alarmSettings.sunriseOffsetMinutes, alarmSettings.sunriseMode,
            cleanNextName, nowSeconds, isTomorrowFajr
        ),
        buildRow(
            "Öğle", today?.dhuhr ?: "--:--", Icons.Filled.WbSunny,
            alarmSettings.dhuhrEnabled, alarmSettings.dhuhrEarlyEnabled,
            alarmSettings.dhuhrOffsetMinutes, alarmSettings.dhuhrMode,
            cleanNextName, nowSeconds, isTomorrowFajr
        ),
        buildRow(
            "İkindi", today?.asr ?: "--:--", Icons.Filled.LightMode,
            alarmSettings.asrEnabled, alarmSettings.asrEarlyEnabled,
            alarmSettings.asrOffsetMinutes, alarmSettings.asrMode,
            cleanNextName, nowSeconds, isTomorrowFajr
        ),
        buildRow(
            "Akşam", today?.maghrib ?: "--:--", Icons.Filled.Brightness2,
            alarmSettings.maghribEnabled, alarmSettings.maghribEarlyEnabled,
            alarmSettings.maghribOffsetMinutes, alarmSettings.maghribMode,
            cleanNextName, nowSeconds, isTomorrowFajr
        ),
        buildRow(
            "Yatsı", today?.isha ?: "--:--", Icons.Filled.NightsStay,
            alarmSettings.ishaEnabled, alarmSettings.ishaEarlyEnabled,
            alarmSettings.ishaOffsetMinutes, alarmSettings.ishaMode,
            cleanNextName, nowSeconds, isTomorrowFajr
        )
    )
}

private fun buildRow(
    name: String,
    time: String,
    icon: ImageVector,
    exactEnabled: Boolean,
    earlyEnabled: Boolean,
    offsetMinutes: Int,
    mode: String,
    cleanNextName: String,
    nowSeconds: Int,
    isTomorrowFajr: Boolean
): HomePrayerRowData {
    val isNext = cleanNextName.equals(name, ignoreCase = true)
    val timeSec = parsePrayerSeconds(time)
    val isPassed = when {
        isTomorrowFajr -> true
        isNext -> false
        timeSec != null -> timeSec < nowSeconds
        else -> false
    }
    return HomePrayerRowData(
        name = name,
        time = time,
        icon = icon,
        exactEnabled = exactEnabled,
        earlyEnabled = earlyEnabled,
        offsetMinutes = offsetMinutes,
        mode = mode,
        isNext = isNext,
        isPassed = isPassed
    )
}

private fun parsePrayerSeconds(timeStr: String): Int? = try {
    val parts = timeStr.trim().split(":")
    if (parts.size >= 2) parts[0].toInt() * 3600 + parts[1].toInt() * 60 else null
} catch (_: Exception) {
    null
}

@Composable
fun HomePrayerTimesList(
    prayerRows: List<HomePrayerRowData>,
    onRowClick: (HomePrayerRowData) -> Unit,
    onBellClick: (HomePrayerRowData) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("prayer_times_list")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            prayerRows.forEachIndexed { index, item ->
                PrayerListRow(
                    item = item,
                    index = index,
                    onRowClick = { onRowClick(item) },
                    onBellClick = { onBellClick(item) }
                )
                if (index < prayerRows.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        modifier = Modifier.padding(horizontal = AppDimens.SpaceMD)
                    )
                }
            }
        }
    }
}

@Composable
private fun PrayerListRow(
    item: HomePrayerRowData,
    index: Int,
    onRowClick: () -> Unit,
    onBellClick: () -> Unit
) {
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }

    val bgColor by animateColorAsState(
        targetValue = if (item.isNext) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "prayer_row_bg"
    )

    val nameColor = when {
        item.isNext -> MaterialTheme.colorScheme.primary
        item.isPassed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val timeColor = when {
        item.isNext -> MaterialTheme.colorScheme.onPrimaryContainer
        item.isPassed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val iconColor = when {
        item.isNext -> MaterialTheme.colorScheme.primary
        item.isPassed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.60f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val isNotifActive = item.exactEnabled || item.earlyEnabled
    val isMorphToScallop = isNotifActive && item.mode != "SILENT"
    val bellMorph = rememberMorph(ExpressivePolygons.Circle, ExpressivePolygons.Scallop)
    val morphProgress by animateFloatAsState(
        targetValue = if (isMorphToScallop) 1f else 0f,
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "bell_morph_${item.name}"
    )
    val bellBadgeShape = remember(bellMorph, morphProgress) {
        MorphPolygonShape(bellMorph, morphProgress)
    }

    val (bellIcon, bellDescription, bellTint) = when {
        !isNotifActive -> Triple(
            Icons.Outlined.NotificationsOff,
            "${item.name} bildirimi kapalı, açmak için dokunun",
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
        )
        item.mode == "VIBRATE" -> Triple(
            Icons.Filled.Vibration,
            "${item.name} titreşim modunda, değiştirmek için dokunun",
            MaterialTheme.colorScheme.primary
        )
        item.mode == "SILENT" -> Triple(
            Icons.Outlined.NotificationsPaused,
            "${item.name} sessiz bildirim modunda, değiştirmek için dokunun",
            MaterialTheme.colorScheme.secondary
        )
        else -> Triple(
            Icons.Outlined.NotificationsActive,
            "${item.name} sesli bildirim modunda, değiştirmek için dokunun",
            MaterialTheme.colorScheme.primary
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .staggeredAppear(index)
            .expressivePressScale(interactionSource, pressedScale = 0.985f)
            .heightIn(min = 64.dp)
            .background(bgColor)
            .clickable(interactionSource = interactionSource, indication = null) {
                view.performExpressiveTick()
                onRowClick()
            }
            .padding(
                start = AppDimens.SpaceMD,
                end = AppDimens.SpaceXXS,
                top = AppDimens.SpaceXXS,
                bottom = AppDimens.SpaceXXS
            )
            .testTag("prayer_box_${item.name.lowercase(Locale.forLanguageTag("tr-TR"))}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.isNext) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.width(AppDimens.SpaceSM))
        }

        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp)
        )

        Spacer(modifier = Modifier.width(AppDimens.SpaceSM))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (item.isNext) FontWeight.Bold else FontWeight.Medium
                ),
                color = nameColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.isNext) {
                Text(
                    text = "Sıradaki vakit",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            } else if (item.earlyEnabled && item.offsetMinutes > 0) {
                Text(
                    text = "${item.offsetMinutes} dk önce hatırlat",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        Text(
            text = item.time,
            style = PrayerTimeTextStyle,
            color = timeColor,
            maxLines = 1,
            softWrap = false
        )

        Spacer(modifier = Modifier.width(AppDimens.SpaceXXS))

        IconButton(
            onClick = {
                view.performExpressiveTick()
                onBellClick()
            },
            modifier = Modifier.testTag("prayer_bell_${item.name.lowercase(Locale.forLanguageTag("tr-TR"))}")
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(bellBadgeShape)
                    .background(
                        if (isNotifActive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = bellIcon,
                    contentDescription = bellDescription,
                    tint = bellTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
