package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TesbihatProgressState
import com.example.ui.theme.AppDimens
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressivePolygons
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorphPolygonShape
import com.example.ui.theme.PrayerTimeTextStyle
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import com.example.ui.theme.rememberMorph
import kotlinx.coroutines.delay

/**
 * Namaz sonrası tesbihat rehberi görünümü. Zikirmatik ekranındaki üst segmentten açılır.
 * Her adımda Arapça metin, okunuş ve kısa anlam gösterir; sayımlı adımlarda büyük dokunma
 * sayacı hedefe ulaşınca otomatik olarak bir sonraki adıma geçer.
 */
@Composable
fun TesbihatContent(
    onTriggerVibrate: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    var state by remember { mutableStateOf(TesbihatProgressState()) }
    var tapBurst by remember { mutableStateOf(false) }

    LaunchedEffect(state.currentCount, state.currentStepIndex) {
        if (!reducedMotion && state.currentCount > 0) {
            tapBurst = true
            delay(140L)
            tapBurst = false
        }
    }

    val overallProgress by animateFloatAsState(
        targetValue = state.overallFraction,
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "tesbihat_overall_progress"
    )

    val dialScale by animateFloatAsState(
        targetValue = if (tapBurst && !reducedMotion) 0.95f else 1f,
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "tesbihat_dial_scale"
    )
    val dialMorph = rememberMorph(ExpressivePolygons.Circle, ExpressivePolygons.Scallop)
    val dialMorphProgress by animateFloatAsState(
        targetValue = if (tapBurst && !reducedMotion) 0.5f else 0f,
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "tesbihat_dial_morph"
    )
    val dialShape = remember(dialMorph, dialMorphProgress) {
        MorphPolygonShape(dialMorph, dialMorphProgress)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("tesbihat_content"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
    ) {
        // Progress header
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.isCompleted) {
                        "Tamamlandı"
                    } else {
                        "Adım ${state.currentStepIndex + 1} / ${state.totalSteps}"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${(state.overallFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LinearProgressIndicator(
                progress = { overallProgress },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
            )
        }

        AnimatedContent(
            targetState = state.isCompleted,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "tesbihat_completion_switch",
            modifier = Modifier.fillMaxWidth()
        ) { completed ->
            if (completed) {
                Surface(
                    shape = RoundedCornerShape(AppDimens.CardRadius),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppDimens.SpaceMD)
                        .testTag("tesbihat_completed_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppDimens.SpaceLG),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Tesbihat tamamlandı",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp)
                        )
                        Text(
                            text = "Bitti",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Allah kabul etsin. Namaz sonrası tesbihat adımlarını tamamladınız.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                view.performExpressiveTick()
                                state = state.reset()
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("tesbihat_restart_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Baştan başla")
                        }
                    }
                }
            } else {
                val step = state.currentStep ?: return@AnimatedContent
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
                ) {
                    Surface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppDimens.SpaceLG),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = if (step.isCountedStep) "${step.targetCount} kez" else "1 kez",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = step.arabic,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontSize = if (step.arabic.length > 140) 21.sp else 26.sp,
                                        lineHeight = if (step.arabic.length > 140) 36.sp else 42.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Right,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Okunuşu",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = step.transliteration,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Anlamı",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = step.meaning,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (step.isCountedStep) {
                        val stepProgress = (state.currentCount.toFloat() / step.targetCount.toFloat()).coerceIn(0f, 1f)
                        val animatedStepProgress by animateFloatAsState(
                            targetValue = stepProgress,
                            animationSpec = ExpressiveMotion.snappySpring(reducedMotion),
                            label = "tesbihat_step_ring"
                        )
                        val interactionSource = remember { MutableInteractionSource() }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(196.dp)
                                .scale(dialScale)
                                .clip(dialShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(color = MaterialTheme.colorScheme.primary),
                                    role = Role.Button
                                ) {
                                    val willAdvance = state.currentCount + 1 >= step.targetCount
                                    if (willAdvance) {
                                        view.performExpressiveConfirm()
                                        onTriggerVibrate(true)
                                    } else {
                                        view.performExpressiveTick()
                                        onTriggerVibrate(false)
                                    }
                                    state = state.incrementCount()
                                }
                                .semantics {
                                    contentDescription = "${step.title}. Sayım ${state.currentCount} bölü ${step.targetCount}. Arttırmak için dokunun."
                                }
                                .testTag("tesbihat_counter_button")
                        ) {
                            CircularProgressIndicator(
                                progress = { animatedStepProgress },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                strokeWidth = 10.dp,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.size(176.dp)
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${state.currentCount}",
                                    style = PrayerTimeTextStyle.copy(
                                        fontSize = 54.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "/ ${step.targetCount}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                )
                            }
                        }
                        Text(
                            text = "Saymak için dokunun — hedefe ulaşınca sonraki adıma geçer",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Button(
                            onClick = {
                                view.performExpressiveConfirm()
                                onTriggerVibrate(false)
                                state = state.advanceToNextStep()
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("tesbihat_next_button")
                        ) {
                            Text(
                                text = if (state.currentStepIndex >= state.totalSteps - 1) "Bitir" else "Okudum, Sonraki",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Bottom step controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                view.performExpressiveTick()
                                state = state.previousStep()
                            },
                            enabled = state.currentStepIndex > 0,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("tesbihat_prev_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Önceki")
                        }

                        FilledTonalButton(
                            onClick = {
                                view.performExpressiveTick()
                                state = state.reset()
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("tesbihat_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Tesbihatı sıfırla",
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (step.isCountedStep) {
                            FilledTonalButton(
                                onClick = {
                                    view.performExpressiveTick()
                                    state = state.advanceToNextStep()
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("tesbihat_skip_button")
                            ) {
                                Text("Atla")
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppDimens.SpaceSM))
                }
            }
        }
    }
}
