package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.RamadanCountdownInfo
import com.example.data.local.RamadanCountdownTarget
import com.example.data.local.RamadanStatus
import com.example.ui.theme.AppDimens
import com.example.ui.theme.CountdownTextStyle
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveTick

/**
 * Ramazan ayında ana ekranda sıradaki vakit kartının ÜSTÜNDE gösterilen büyük geri sayım kartı.
 * 'İftara kalan' veya 'Sahura (imsaka) kalan' süreyi, Ramazan'ın kaçıncı gününde olunduğunu
 * ve kalan gün sayısını vurgular; tek dokunuşla İmsakiye ekranını açar.
 */
@Composable
fun RamadanHomeCard(
    status: RamadanStatus,
    countdown: RamadanCountdownInfo?,
    onOpenImsakiye: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val dayNum = status.dayOfRamadan ?: 1
    val isIftarTarget = countdown?.target == RamadanCountdownTarget.IFTAR

    val primaryBg = MaterialTheme.colorScheme.primaryContainer
    val tertiaryBg = MaterialTheme.colorScheme.tertiaryContainer
    val onAccent = if (isIftarTarget) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    val gradientStart = if (isIftarTarget) primaryBg else tertiaryBg
    val gradientEnd = if (isIftarTarget) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        primaryBg
    }
    val accentColor = if (isIftarTarget) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.tertiary
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (countdown?.progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "ramadan_countdown_progress"
    )

    val countdownText = countdown?.let { formatRamadanCountdown(it.remainingSeconds) } ?: "--:--:--"
    val targetLabel = countdown?.label ?: "İftara kalan"
    val targetTime = countdown?.targetTimeText ?: "--:--"

    Surface(
        onClick = {
            view.performExpressiveTick()
            onOpenImsakiye()
        },
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = Color.Transparent,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ramadan_home_card")
            .semantics {
                contentDescription = "Ramazan $dayNum. gün. $targetLabel $countdownText. İmsakiyeyi açmak için dokunun."
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(colors = listOf(gradientStart, gradientEnd)))
        ) {
            // Subtle crescent & stars decorative artwork
            Canvas(
                modifier = Modifier
                    .matchParentSize()
            ) {
                val moonRadius = size.height * 0.42f
                val moonCenter = Offset(size.width * 0.90f, size.height * 0.26f)
                drawCircle(
                    color = accentColor.copy(alpha = 0.12f),
                    radius = moonRadius,
                    center = moonCenter
                )
                drawCircle(
                    color = gradientEnd.copy(alpha = 0.85f),
                    radius = moonRadius * 0.82f,
                    center = Offset(moonCenter.x - moonRadius * 0.28f, moonCenter.y - moonRadius * 0.14f)
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.20f),
                    radius = 4.dp.toPx(),
                    center = Offset(size.width * 0.72f, size.height * 0.22f)
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.16f),
                    radius = 3.dp.toPx(),
                    center = Offset(size.width * 0.78f, size.height * 0.40f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppDimens.SpaceLG),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NightsStay,
                                contentDescription = null,
                                tint = onAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Ramazan-ı Şerif · $dayNum / ${status.totalDays}. gün",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = onAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Kalan ${status.daysRemaining} gün",
                                style = MaterialTheme.typography.bodySmall,
                                color = onAccent.copy(alpha = 0.8f),
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = accentColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = targetTime,
                            style = TabularNumberSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            ),
                            color = onAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = onAccent.copy(alpha = 0.85f)
                    )
                    Text(
                        text = countdownText,
                        style = CountdownTextStyle.copy(
                            fontFamily = DisplayFontFamily,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = onAccent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("ramadan_countdown_text")
                    )
                }

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = accentColor,
                    trackColor = onAccent.copy(alpha = 0.16f),
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isIftarTarget) "Hayırlı oruçlar" else "Bereketli sahurlar",
                        style = MaterialTheme.typography.bodySmall,
                        color = onAccent.copy(alpha = 0.82f)
                    )

                    FilledTonalButton(
                        onClick = {
                            view.performExpressiveTick()
                            onOpenImsakiye()
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("ramadan_open_imsakiye_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TableChart,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "İmsakiye",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatRamadanCountdown(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return "%02d:%02d:%02d".format(h, m, s)
}
