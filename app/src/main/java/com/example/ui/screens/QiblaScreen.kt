package com.example.ui.screens

import android.content.Context
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Surface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.qibla.CompassSensorMode
import com.example.qibla.QiblaCompassState
import com.example.ui.theme.AppDimens
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressivePolygons
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorphPolygonShape
import com.example.ui.theme.PrayerTimeTextStyle
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.rememberMorph
import com.example.viewmodel.QiblaViewModel
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

@Composable
fun QiblaScreen(
    onNavigateBack: (() -> Unit)? = null,
    bottomContentPadding: Dp = AppDimens.FloatingBottomBarSpace,
    viewModel: QiblaViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current

    val vibrator = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    val displayRotation = view.display?.rotation ?: Surface.ROTATION_0
    LaunchedEffect(displayRotation) {
        viewModel.updateDisplayRotation(displayRotation)
    }

    LifecycleResumeEffect(displayRotation) {
        viewModel.startCompass(displayRotation)
        onPauseOrDispose { viewModel.stopCompass() }
    }

    var continuousHeading by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.trueNorthAzimuth) {
        val wrapped = (continuousHeading % 360f + 360f) % 360f
        var diff = state.trueNorthAzimuth - wrapped
        while (diff < -180f) diff += 360f
        while (diff > 180f) diff -= 360f
        continuousHeading += diff
    }

    val animatedHeading by animateFloatAsState(
        targetValue = continuousHeading,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "continuousHeadingAnimation"
    )

    val canConfirmAlignment = state.isAligned && !state.isLowAccuracy
    var wasAligned by remember { mutableStateOf(false) }
    LaunchedEffect(canConfirmAlignment) {
        if (canConfirmAlignment && !wasAligned) {
            view.performExpressiveConfirm()
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(45)
                }
            } catch (_: Exception) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
        wasAligned = canConfirmAlignment
    }

    val infiniteTransition = rememberInfiniteTransition(label = "alignmentGlow")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )
    val effectiveGlowAlpha = if (reducedMotion) 0.95f else glowPulse

    val primaryColor = MaterialTheme.colorScheme.primary
    val accentColor by animateColorAsState(
        targetValue = if (canConfirmAlignment) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "qibla_accent"
    )
    val dialRingColor = MaterialTheme.colorScheme.outlineVariant
    val dialTickMajorColor = MaterialTheme.colorScheme.onSurface
    val dialTickMinorColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val northColor = MaterialTheme.colorScheme.error
    val dialCenterSurface = MaterialTheme.colorScheme.surfaceContainerHigh

    val isTilted = state.isUprightMode || abs(state.pitch) > 20f || abs(state.roll) > 20f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("qibla_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.ScreenHorizontal)
                .padding(top = AppDimens.SpaceXS, bottom = bottomContentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
        ) {
            QiblaTopHeader(
                onNavigateBack = onNavigateBack,
                locationDisplayText = state.locationDisplayText,
                accuracy = state.accuracy
            )

            QiblaAlignmentStatusPill(
                isAligned = canConfirmAlignment,
                isLowAccuracy = state.isLowAccuracy,
                relativeAngle = state.relativeAngle,
                glowAlpha = if (canConfirmAlignment) effectiveGlowAlpha else 1f
            )

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val dialSize = minOf(maxWidth - 24.dp, 300.dp).coerceAtLeast(220.dp)
                val textMeasurer = rememberTextMeasurer()

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        width = if (canConfirmAlignment) 2.dp else 1.dp,
                        color = if (canConfirmAlignment) primaryColor.copy(alpha = effectiveGlowAlpha) else dialRingColor
                    ),
                    modifier = Modifier.size(dialSize)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .testTag("compass_canvas")
                        ) {
                            drawCompassDial(
                                heading = animatedHeading,
                                qiblaBearing = state.qiblaBearing,
                                isAligned = canConfirmAlignment,
                                primaryColor = primaryColor,
                                ringColor = dialRingColor,
                                majorColor = dialTickMajorColor,
                                minorColor = dialTickMinorColor,
                                northColor = northColor,
                                centerCutoutColor = dialCenterSurface,
                                textMeasurer = textMeasurer
                            )
                        }

                        CenterNeedleCore(
                            isAligned = canConfirmAlignment,
                            accentColor = if (canConfirmAlignment) primaryColor else accentColor
                        )
                    }
                }
            }

            ParallelHoldHintPill(
                isEmphasized = isTilted,
                isUprightMode = state.isUprightMode
            )

            QiblaTelemetryCards(state = state)
        }

        if (state.showCalibrationWarning) {
            CalibrationWarningDialog(
                reducedMotion = reducedMotion,
                onDismiss = { viewModel.dismissCalibrationWarning() }
            )
        }
    }
}

@Composable
private fun QiblaTopHeader(
    onNavigateBack: (() -> Unit)?,
    locationDisplayText: String,
    accuracy: Int
) {
    val (accuracyLabel, accuracyBg, accuracyFg) = when (accuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> Triple(
            "Doğruluk: Yüksek",
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.primary
        )
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> Triple(
            "Doğruluk: Orta",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        else -> Triple(
            "Doğruluk: Düşük",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onNavigateBack != null) {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Geri",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Kıble Pusulası",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXXS)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = locationDisplayText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(AppDimens.ChipRadius),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "Gerçek Kuzey",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = AppDimens.SpaceSM, vertical = 5.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(AppDimens.ChipRadius),
                color = accuracyBg,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.testTag("qibla_accuracy_badge")
            ) {
                Text(
                    text = accuracyLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accuracyFg,
                    modifier = Modifier.padding(horizontal = AppDimens.SpaceSM, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun QiblaAlignmentStatusPill(
    isAligned: Boolean,
    isLowAccuracy: Boolean,
    relativeAngle: Float,
    glowAlpha: Float
) {
    val roundedAngle = round(abs(relativeAngle)).toInt()
    val statusText = when {
        isAligned -> "Kıble yönündesiniz"
        isLowAccuracy && abs(relativeAngle) <= 2f -> "Kalibrasyon gerekli ($roundedAngle°)"
        relativeAngle > 0 -> "Sağa $roundedAngle° dönün"
        else -> "Sola $roundedAngle° dönün"
    }

    Surface(
        shape = RoundedCornerShape(50.dp),
        color = if (isAligned) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (isAligned) 1.5.dp else 1.dp,
            color = if (isAligned) {
                MaterialTheme.colorScheme.primary.copy(alpha = glowAlpha)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppDimens.SpaceLG, vertical = AppDimens.SpaceSM),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Icon(
                imageVector = if (isAligned) Icons.Outlined.CheckCircle else Icons.Outlined.Navigation,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = if (isAligned) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun CenterNeedleCore(
    isAligned: Boolean,
    accentColor: Color
) {
    val reducedMotion = LocalReducedMotion.current
    val morph = rememberMorph(ExpressivePolygons.Circle, ExpressivePolygons.Scallop)
    val morphProgress by animateFloatAsState(
        targetValue = if (isAligned) 1f else 0f,
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "qibla_center_morph"
    )
    val centerShape = remember(morph, morphProgress) {
        MorphPolygonShape(morph, morphProgress)
    }

    Box(
        modifier = Modifier
            .size(if (isAligned) 64.dp else 56.dp)
            .clip(centerShape)
            .background(
                if (isAligned) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .border(BorderStroke(2.dp, accentColor), centerShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isAligned) Icons.Outlined.Mosque else Icons.Outlined.Navigation,
            contentDescription = "Kabe yönü göstergesi",
            tint = accentColor,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
private fun ParallelHoldHintPill(
    isEmphasized: Boolean,
    isUprightMode: Boolean
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.ControlRadius),
        color = if (isEmphasized) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceXS),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Icon(
                imageVector = Icons.Outlined.ScreenRotation,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = "En doğru sonuç için telefonu yere paralel tutun",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isEmphasized) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                if (isUprightMode) {
                    Text(
                        text = "Dik tutuş: Arka kamera yönü algılanıyor",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun QiblaTelemetryCards(state: QiblaCompassState) {
    val sensorSourceSubtitle = when (state.sensorMode) {
        CompassSensorMode.ROTATION_VECTOR -> "Dönme vektörü"
        CompassSensorMode.GEOMAGNETIC_ROTATION_VECTOR -> "Jeomanyetik füzyon"
        CompassSensorMode.ACCEL_MAG -> "İvme + Manyetik"
        CompassSensorMode.UNAVAILABLE -> "Sensör yok"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            TelemetryTile(
                title = "Kıble Açısı",
                value = String.format(Locale.US, "%.1f°", state.qiblaBearing),
                subtitle = "Kabe yönü",
                icon = Icons.Outlined.Explore,
                modifier = Modifier.weight(1f)
            )
            TelemetryTile(
                title = "Mesafe",
                value = String.format(Locale.US, "%,.0f km", state.distanceKm),
                subtitle = "En kısa hat",
                icon = Icons.Outlined.Place,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            TelemetryTile(
                title = "Sapma",
                value = String.format(Locale.US, "%+.1f°", state.magneticDeclination),
                subtitle = "Manyetik düzeltme",
                icon = Icons.Outlined.Language,
                modifier = Modifier.weight(1f)
            )
            TelemetryTile(
                title = "Sensör",
                value = if (state.isSensorAvailable) "Aktif" else "Yok",
                subtitle = sensorSourceSubtitle,
                icon = Icons.Outlined.Sensors,
                modifier = Modifier.weight(1f)
            )
        }

        Surface(
            shape = RoundedCornerShape(AppDimens.CardRadius),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppDimens.SpaceMD),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                Icon(
                    imageVector = Icons.Outlined.MyLocation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.locationDisplayText,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.4f° K, %.4f° D",
                            state.userLatitude,
                            state.userLongitude
                        ),
                        style = TabularNumberSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        state.qiblaTime?.let { qiblaTime ->
            Surface(
                shape = RoundedCornerShape(AppDimens.CardRadius),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("qibla_solar_time_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppDimens.SpaceMD),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WbSunny,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Kıble saati: ${qiblaTime.formattedTime} - bu saatte güneşe dönen kıbleye dönmüş olur",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(AppDimens.CardRadius),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXXS)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = value,
                style = PrayerTimeTextStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CalibrationWarningDialog(
    reducedMotion: Boolean,
    onDismiss: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "figure8Calibration")
    val figure8Tilt by transition.animateFloat(
        initialValue = -18f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "figure8Tilt"
    )
    val effectiveTilt = if (reducedMotion) 0f else figure8Tilt

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(AppDimens.CardRadius),
        icon = {
            Icon(
                imageVector = Icons.Outlined.AllInclusive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(40.dp)
                    .graphicsLayer { rotationZ = effectiveTilt }
            )
        },
        title = {
            Text(
                text = "Pusula Kalibrasyonu Gerekli",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = "Manyetik parazit nedeniyle sensör doğruluğu düştü. Telefonunuzu havada 8 (∞) şeklinde birkaç kez döndürün.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Anladım")
            }
        }
    )
}

private fun DrawScope.drawCompassDial(
    heading: Float,
    qiblaBearing: Float,
    isAligned: Boolean,
    primaryColor: Color,
    ringColor: Color,
    majorColor: Color,
    minorColor: Color,
    northColor: Color,
    centerCutoutColor: Color,
    textMeasurer: TextMeasurer
) {
    val center = size.center
    val radius = min(size.width, size.height) / 2f - 12f

    drawCircle(
        color = ringColor,
        radius = radius,
        center = center,
        style = Stroke(width = 1.5.dp.toPx())
    )

    drawCircle(
        color = ringColor.copy(alpha = 0.45f),
        radius = radius * 0.74f,
        center = center,
        style = Stroke(width = 1.dp.toPx())
    )

    rotate(degrees = -heading, pivot = center) {
        for (deg in 0 until 360 step 5) {
            val isMajor = deg % 30 == 0
            val isCardinal = deg % 90 == 0

            val tickLength = when {
                isCardinal -> 14.dp.toPx()
                isMajor -> 9.dp.toPx()
                else -> 4.dp.toPx()
            }
            val strokeWidth = when {
                isCardinal -> 2.5.dp.toPx()
                isMajor -> 1.5.dp.toPx()
                else -> 1.dp.toPx()
            }
            val tickColor = when {
                isCardinal && deg == 0 -> northColor
                isCardinal -> majorColor
                isMajor -> majorColor.copy(alpha = 0.7f)
                else -> minorColor
            }

            val angleRad = Math.toRadians(deg.toDouble() - 90.0)
            val outerX = center.x + radius * cos(angleRad).toFloat()
            val outerY = center.y + radius * sin(angleRad).toFloat()
            val innerX = center.x + (radius - tickLength) * cos(angleRad).toFloat()
            val innerY = center.y + (radius - tickLength) * sin(angleRad).toFloat()

            drawLine(
                color = tickColor,
                start = Offset(innerX, innerY),
                end = Offset(outerX, outerY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )

            if (isCardinal) {
                val label = when (deg) {
                    0 -> "K"
                    90 -> "D"
                    180 -> "G"
                    270 -> "B"
                    else -> ""
                }
                val labelColor = if (deg == 0) northColor else majorColor
                val labelRadius = radius - tickLength - 14.dp.toPx()
                val lx = center.x + labelRadius * cos(angleRad).toFloat()
                val ly = center.y + labelRadius * sin(angleRad).toFloat()

                val textLayout = textMeasurer.measure(
                    text = label,
                    style = TextStyle(
                        color = labelColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                drawText(
                    textLayoutResult = textLayout,
                    topLeft = Offset(lx - textLayout.size.width / 2f, ly - textLayout.size.height / 2f)
                )
            }
        }

        val qiblaRad = Math.toRadians(qiblaBearing.toDouble() - 90.0)
        val markerRadius = radius - 4.dp.toPx()
        val kx = center.x + markerRadius * cos(qiblaRad).toFloat()
        val ky = center.y + markerRadius * sin(qiblaRad).toFloat()

        drawCircle(
            color = primaryColor.copy(alpha = 0.25f),
            radius = 14.dp.toPx(),
            center = Offset(kx, ky)
        )
        drawCircle(
            color = primaryColor,
            radius = 7.dp.toPx(),
            center = Offset(kx, ky)
        )
        drawCircle(
            color = centerCutoutColor,
            radius = 3.dp.toPx(),
            center = Offset(kx, ky)
        )

        drawLine(
            color = primaryColor.copy(alpha = 0.35f),
            start = center,
            end = Offset(kx, ky),
            strokeWidth = 1.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
        )
    }

    val needleAngle = qiblaBearing - heading
    rotate(degrees = needleAngle, pivot = center) {
        val needleLength = radius * 0.68f
        val needleWidth = 9.dp.toPx()

        val topPath = Path().apply {
            moveTo(center.x, center.y - needleLength)
            lineTo(center.x + needleWidth, center.y)
            lineTo(center.x, center.y - 12.dp.toPx())
            lineTo(center.x - needleWidth, center.y)
            close()
        }
        drawPath(path = topPath, color = primaryColor)

        val tailLength = radius * 0.38f
        val tailPath = Path().apply {
            moveTo(center.x, center.y + tailLength)
            lineTo(center.x + needleWidth * 0.65f, center.y)
            lineTo(center.x, center.y + 8.dp.toPx())
            lineTo(center.x - needleWidth * 0.65f, center.y)
            close()
        }
        drawPath(path = tailPath, color = minorColor)
    }

    val notchPath = Path().apply {
        moveTo(center.x, center.y - radius - 8.dp.toPx())
        lineTo(center.x + 6.dp.toPx(), center.y - radius + 2.dp.toPx())
        lineTo(center.x - 6.dp.toPx(), center.y - radius + 2.dp.toPx())
        close()
    }
    drawPath(
        path = notchPath,
        color = if (isAligned) primaryColor else majorColor.copy(alpha = 0.7f)
    )
}
