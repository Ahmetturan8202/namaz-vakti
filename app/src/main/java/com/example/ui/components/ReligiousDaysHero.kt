package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.NotificationsNone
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ReligiousDay
import com.example.ui.theme.AppDimens
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalHighContrastMode
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.expressivePressScale
import com.example.ui.theme.performExpressiveConfirm
import java.time.LocalDateTime
import java.util.Locale

@Composable
fun ReligiousDayHeroCard(
    day: ReligiousDay,
    nowDateTime: LocalDateTime,
    maghribTime: String?,
    remindersEnabled: Boolean,
    onToggleReminder: () -> Unit,
    onShare: () -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false
) {
    val highContrast = LocalHighContrastMode.current
    val reducedMotion = LocalReducedMotion.current
    val view = LocalView.current
    val palette = remember(day.category) { categoryPaletteFor(day.category) }
    val today = nowDateTime.toLocalDate()
    val breakdown = remember(day, nowDateTime, maghribTime) {
        computeHeroCountdownBreakdown(day, nowDateTime, maghribTime)
    }

    val statusBadgeText = remember(day, today, breakdown) {
        when {
            day.isToday(today) && day.isEveningStart -> {
                if (breakdown.hasStarted) "Bu gece" else "Bu akşam"
            }
            day.isToday(today) -> "Bugün"
            day.getDaysDifference(today) == 1L -> {
                if (day.isEveningStart) "Yarın akşam" else "Yarın"
            }
            else -> palette.shortLabel
        }
    }

    val reminderBg by animateColorAsState(
        targetValue = if (remindersEnabled) palette.accentColor else palette.heroPillContainer,
        animationSpec = ExpressiveMotion.snappySpring(reducedMotion),
        label = "hero_reminder_bg"
    )
    val reminderFg by animateColorAsState(
        targetValue = if (remindersEnabled) palette.gradientStart else palette.onHeroPrimary,
        animationSpec = ExpressiveMotion.snappySpring(reducedMotion),
        label = "hero_reminder_fg"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(AppDimens.CardRadius)
    val eveningLabel = day.getEveningStartLabel()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.985f)
            .clip(cardShape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(palette.gradientStart, palette.gradientEnd)
                )
            )
            .border(
                width = if (highContrast) 1.5.dp else 1.dp,
                color = palette.accentColor.copy(alpha = if (highContrast) 0.72f else 0.34f),
                shape = cardShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onOpenDetail
            )
            .semantics(mergeDescendants = false) {
                contentDescription = "${day.name}, ${day.getFormattedDate()}, ${day.hijriDate}. Ayrıntılar için dokunun."
            }
            .testTag("next_religious_day_hero")
    ) {
        ReligiousHeroArtwork(
            tintColor = palette.accentColor,
            alpha = if (highContrast) 0.08f else 0.13f,
            modifier = Modifier.matchParentSize()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compactMode) AppDimens.SpaceMD else AppDimens.SpaceLG,
                    vertical = if (compactMode) AppDimens.SpaceMD else AppDimens.SpaceLG
                ),
            verticalArrangement = Arrangement.spacedBy(if (compactMode) 10.dp else 14.dp)
        ) {
            // Üst Satır: Kategori ikonu + etiket + durum/tahmini rozeti
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(palette.heroPillContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = palette.icon,
                            contentDescription = null,
                            tint = palette.accentColor,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = "SIRADAKİ DİNİ GÜN",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
                        ),
                        color = palette.heroPillContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (day.isEstimated) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, palette.accentColor.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "Tahmini",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                color = palette.onHeroPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = palette.heroPillContainer,
                        border = BorderStroke(1.dp, palette.accentColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = statusBadgeText,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.accentColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Büyük GÜN / SAAT / DAKİKA Geri Sayım Kutuları
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hero_countdown_boxes"),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroCountdownUnitBox(
                    value = breakdown.days,
                    unit = "GÜN",
                    accentColor = palette.accentColor,
                    textColor = palette.onHeroPrimary,
                    labelColor = palette.onHeroSecondary,
                    compact = compactMode,
                    modifier = Modifier.weight(1f)
                )
                HeroCountdownUnitBox(
                    value = breakdown.hours,
                    unit = "SAAT",
                    accentColor = palette.accentColor,
                    textColor = palette.onHeroPrimary,
                    labelColor = palette.onHeroSecondary,
                    compact = compactMode,
                    modifier = Modifier.weight(1f)
                )
                HeroCountdownUnitBox(
                    value = breakdown.minutes,
                    unit = "DAKİKA",
                    accentColor = palette.accentColor,
                    textColor = palette.onHeroPrimary,
                    labelColor = palette.onHeroSecondary,
                    compact = compactMode,
                    modifier = Modifier.weight(1f)
                )
            }

            // Başlık + Tarihler + Akşam Başlangıcı
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = day.name,
                    style = if (compactMode) {
                        MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        )
                    } else {
                        MaterialTheme.typography.displaySmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        )
                    },
                    color = palette.onHeroPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "${day.getFormattedDate()} ${day.dayOfWeek} · ${day.hijriDate}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = palette.onHeroSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (eveningLabel != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NightsStay,
                            contentDescription = null,
                            tint = palette.accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "$eveningLabel · Akşam ${breakdown.eveningTimeLabel}",
                            style = TabularNumberSmall.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.accentColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Alt Sağ: Hatırlat zili ve Paylaş düğmeleri
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = CircleShape,
                    color = reminderBg,
                    border = BorderStroke(
                        width = 1.dp,
                        color = palette.accentColor.copy(alpha = if (remindersEnabled) 1f else 0.5f)
                    ),
                    modifier = Modifier
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .clip(CircleShape)
                        .clickable {
                            view.performExpressiveConfirm()
                            onToggleReminder()
                        }
                        .testTag("hero_remind_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (remindersEnabled) {
                                Icons.Filled.NotificationsActive
                            } else {
                                Icons.Outlined.NotificationsNone
                            },
                            contentDescription = null,
                            tint = reminderFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (remindersEnabled) "Hatırlatıcı Açık" else "Hatırlat",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = reminderFg,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.size(AppDimens.MinTouchTarget)
                ) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .size(AppDimens.MinTouchTarget)
                            .testTag("hero_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "${day.name} paylaş",
                            tint = palette.onHeroPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCountdownUnitBox(
    value: Long,
    unit: String,
    accentColor: Color,
    textColor: Color,
    labelColor: Color,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val formatted = remember(value) {
        String.format(Locale.US, "%02d", value.coerceAtLeast(0L))
    }
    Surface(
        shape = RoundedCornerShape(AppDimens.ChipRadius),
        color = Color.Black.copy(alpha = 0.24f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (compact) 8.dp else 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = formatted,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = DisplayFontFamily,
                    fontSize = if (compact) 22.sp else 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum"
                ),
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                ),
                color = labelColor,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
