package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.data.local.DiyanetLocationCatalog
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranDailyProgress
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.ReligiousDaysCatalog
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.model.ReligiousCategory
import com.example.data.model.ReligiousDay
import com.example.qibla.QiblaCompassManager
import com.example.qibla.QiblaMath
import com.example.ui.theme.AppDimens
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressivePolygons
import com.example.ui.theme.LiquidGlassSheetHeader
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorphPolygonShape
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.expressivePressScale
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import com.example.ui.theme.rememberMorph
import com.example.viewmodel.ZikirmatikViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 1) KIBLE KARTI:
 * - Canlı mini pusula: cihaz yönüne göre dönen kadran + Kabe yönünü gösteren ibre
 * - QiblaCompassManager yeniden kullanılır; yalnızca kart ekranda görünürken & lifecycle resumed iken dinler
 * - ±5° içindeyken ibre yeşile döner, kart hafif parlar ve bir kez haptik tetiklenir
 * - Sensör yoksa mevcut açı + 'Pusula yok' metni
 */
@Composable
fun QiblaBentoTile(
    today: PrayerDayEntity?,
    onOpenQiblaTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val compassManager = remember(context) { QiblaCompassManager(context) }
    val state by compassManager.state.collectAsState()

    val districtCoords = remember(today?.city, today?.district) {
        DiyanetLocationCatalog.findDistrictByName(today?.city.orEmpty(), today?.district.orEmpty())
    }
    val cityCoords = remember(today?.city) {
        DiyanetLocationCatalog.findCityByName(today?.city.orEmpty())
    }
    val lat = districtCoords?.latitude ?: cityCoords?.latitude ?: 41.0082
    val lon = districtCoords?.longitude ?: cityCoords?.longitude ?: 28.9784
    val locName = today?.district?.ifBlank { null } ?: today?.city?.ifBlank { null } ?: "İstanbul"

    LaunchedEffect(lat, lon, locName) {
        compassManager.setCustomLocation(lat, lon, locName)
    }

    val displayRotation = view.display?.rotation ?: android.view.Surface.ROTATION_0
    LaunchedEffect(displayRotation) {
        compassManager.updateDisplayRotation(displayRotation)
    }

    var isResumed by remember { mutableStateOf(false) }
    var isInViewport by remember { mutableStateOf(true) }

    LifecycleResumeEffect(Unit) {
        isResumed = true
        onPauseOrDispose {
            isResumed = false
            compassManager.stopListening()
        }
    }

    DisposableEffect(isResumed, isInViewport, displayRotation) {
        if (isResumed && isInViewport) {
            compassManager.startListening(requestLocationUpdates = false, displayRotation = displayRotation)
        } else {
            compassManager.stopListening()
        }
        onDispose {
            compassManager.stopListening()
        }
    }

    var hasLiveReading by remember { mutableStateOf(false) }
    LaunchedEffect(state.rawAzimuth, state.pitch, state.roll) {
        if (state.rawAzimuth != 0f || state.pitch != 0f || state.roll != 0f) {
            hasLiveReading = true
        }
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
        targetValue = if (reducedMotion) state.trueNorthAzimuth else continuousHeading,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "mini_compass_heading"
    )

    val isAligned5Deg = state.isSensorAvailable && hasLiveReading && !state.isLowAccuracy &&
        QiblaMath.isAlignedWithQibla(
            state.relativeAngle,
            tolerance = 5.0f
        )

    var wasAligned by remember { mutableStateOf(false) }
    LaunchedEffect(isAligned5Deg) {
        if (isAligned5Deg && !wasAligned) {
            view.performExpressiveConfirm()
        }
        wasAligned = isAligned5Deg
    }

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val alignedGreen = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val needleColor by animateColorAsState(
        targetValue = if (isAligned5Deg) alignedGreen else MaterialTheme.colorScheme.primary,
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "qibla_needle_color"
    )
    val cardBg by animateColorAsState(
        targetValue = if (isAligned5Deg) {
            alignedGreen.copy(alpha = if (isDark) 0.16f else 0.11f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "qibla_card_glow_bg"
    )
    val cardBorder by animateColorAsState(
        targetValue = if (isAligned5Deg) alignedGreen else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "qibla_card_glow_border"
    )

    val ringColor = MaterialTheme.colorScheme.outlineVariant
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant
    val northColor = MaterialTheme.colorScheme.error
    val centerCutoutColor = MaterialTheme.colorScheme.surfaceContainerHigh

    val bearingRounded = state.qiblaBearing.roundToInt()
    val distanceFormatted = remember(state.distanceKm) {
        String.format(Locale.US, "%,.0f km", state.distanceKm)
    }

    BentoCardShell(
        onClick = onOpenQiblaTab,
        containerColor = cardBg,
        borderColor = cardBorder,
        borderWidth = if (isAligned5Deg) 1.75.dp else 1.dp,
        contentDescriptionText = if (state.isSensorAvailable) {
            "Kıble pusulası, $bearingRounded derece, $distanceFormatted. ${if (isAligned5Deg) "Kıble yönündesiniz." else "Tam ekran pusulayı açmak için dokunun."}"
        } else {
            "Kıble açısı $bearingRounded derece. Pusula sensörü yok."
        },
        modifier = modifier
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                isInViewport = coords.isAttached &&
                    !bounds.isEmpty &&
                    bounds.bottom > 0f &&
                    (view.height == 0 || bounds.top < view.height.toFloat())
            }
            .testTag("home_bento_qibla")
    ) {
        BentoCardHeaderRow(
            icon = Icons.Outlined.Explore,
            title = "Kıble",
            iconTint = if (isAligned5Deg) alignedGreen else MaterialTheme.colorScheme.onPrimaryContainer,
            iconContainerColor = if (isAligned5Deg) alignedGreen.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = if (isAligned5Deg) alignedGreen else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            Canvas(
                modifier = Modifier
                    .size(56.dp)
                    .testTag("home_qibla_mini_dial")
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f - 2.dp.toPx()

                drawCircle(
                    color = ringColor,
                    radius = radius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )

                val dialRotation = if (state.isSensorAvailable && hasLiveReading) -animatedHeading else 0f
                rotate(degrees = dialRotation, pivot = center) {
                    for (deg in 0 until 360 step 45) {
                        val rad = Math.toRadians(deg.toDouble() - 90.0)
                        val isCardinal = deg % 90 == 0
                        val tickLen = if (isCardinal) 5.dp.toPx() else 2.5.dp.toPx()
                        val start = Offset(
                            center.x + (radius - tickLen) * cos(rad).toFloat(),
                            center.y + (radius - tickLen) * sin(rad).toFloat()
                        )
                        val end = Offset(
                            center.x + radius * cos(rad).toFloat(),
                            center.y + radius * sin(rad).toFloat()
                        )
                        drawLine(
                            color = if (deg == 0) northColor else tickColor.copy(alpha = 0.5f),
                            start = start,
                            end = end,
                            strokeWidth = if (deg == 0) 2.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Kabe yönü noktası kadran üzerinde
                    val kaabaRad = Math.toRadians(state.qiblaBearing.toDouble() - 90.0)
                    val kx = center.x + (radius - 2.dp.toPx()) * cos(kaabaRad).toFloat()
                    val ky = center.y + (radius - 2.dp.toPx()) * sin(kaabaRad).toFloat()
                    drawCircle(
                        color = needleColor,
                        radius = 3.2.dp.toPx(),
                        center = Offset(kx, ky)
                    )
                }

                // İbre (cihaz yönüne göre Kabe açısı)
                val needleRotation = if (state.isSensorAvailable && hasLiveReading) {
                    state.qiblaBearing - animatedHeading
                } else {
                    state.qiblaBearing
                }
                rotate(degrees = needleRotation, pivot = center) {
                    val tipY = center.y - radius + 6.dp.toPx()
                    val needlePath = Path().apply {
                        moveTo(center.x, tipY)
                        lineTo(center.x + 4.dp.toPx(), center.y + 2.dp.toPx())
                        lineTo(center.x, center.y - 2.dp.toPx())
                        lineTo(center.x - 4.dp.toPx(), center.y + 2.dp.toPx())
                        close()
                    }
                    drawPath(path = needlePath, color = needleColor)
                }

                drawCircle(color = needleColor, radius = 3.5.dp.toPx(), center = center)
                drawCircle(color = centerCutoutColor, radius = 1.4.dp.toPx(), center = center)
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "$bearingRounded°",
                    style = TabularNumberSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    color = if (isAligned5Deg) alignedGreen else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = when {
                        !state.isSensorAvailable -> "Pusula yok"
                        isAligned5Deg -> "Kıble hizalı"
                        else -> distanceFormatted
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isAligned5Deg) alignedGreen else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 2) ZİKİR KARTI:
 * - Karta dokununca doğrudan +1 sayar (paylaşılan ZikirmatikViewModel ile)
 * - İlerleme halkası + sayı animasyonu
 * - Hedefe ulaşınca (33/99 vb.) haptik + kısa kutlama animasyonu ve sıfırlama
 * - Uzun basınca menü: Sıfırla / Zikri değiştir / Zikirmatik'i aç
 * - Sağ üst ok ikonu tam ekrana geçirir
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZikirBentoTile(
    zikirmatikViewModel: ZikirmatikViewModel,
    onOpenZikirTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val dhikrState by zikirmatikViewModel.dhikrState.collectAsState()
    val customDhikrs by zikirmatikViewModel.customDhikrs.collectAsState()

    var showContextMenu by remember { mutableStateOf(false) }
    var showDhikrPickerSheet by remember { mutableStateOf(false) }
    var tapSignal by remember { mutableIntStateOf(0) }
    var isCelebrating by remember { mutableStateOf(false) }

    LaunchedEffect(tapSignal) {
        if (tapSignal > 0 && dhikrState.target > 0 && dhikrState.count >= dhikrState.target) {
            isCelebrating = true
            view.performExpressiveConfirm()
            delay(750L)
            zikirmatikViewModel.resetCount()
            isCelebrating = false
        }
    }

    val celebrationScale by animateFloatAsState(
        targetValue = if (isCelebrating && !reducedMotion) 1.03f else 1f,
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "zikir_celebrate_scale"
    )
    val dialMorph = rememberMorph(ExpressivePolygons.Circle, ExpressivePolygons.Scallop)
    val morphProgress by animateFloatAsState(
        targetValue = if (isCelebrating) 1f else 0f,
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "zikir_tile_morph"
    )
    val badgeShape = remember(dialMorph, morphProgress) {
        MorphPolygonShape(dialMorph, morphProgress)
    }

    val progress = if (dhikrState.target > 0) {
        (dhikrState.count.toFloat() / dhikrState.target.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "zikir_ring_progress"
    )

    val containerBg by animateColorAsState(
        targetValue = if (isCelebrating) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "zikir_bg"
    )
    val borderCol by animateColorAsState(
        targetValue = if (isCelebrating) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "zikir_border"
    )

    Box(modifier = modifier.scale(celebrationScale)) {
        BentoCardShell(
            onClick = {
                if (!isCelebrating) {
                    val willHitTarget = dhikrState.target > 0 && (dhikrState.count + 1) >= dhikrState.target
                    if (willHitTarget) {
                        view.performExpressiveConfirm()
                    } else {
                        view.performExpressiveTick()
                    }
                    zikirmatikViewModel.incrementCount()
                    tapSignal++
                }
            },
            onLongClick = { showContextMenu = true },
            containerColor = containerBg,
            borderColor = borderCol,
            borderWidth = if (isCelebrating) 1.75.dp else 1.dp,
            contentDescriptionText = "Zikirmatik, ${dhikrState.title}, ${dhikrState.count} / ${dhikrState.target}. Saymak için dokunun, seçenekler için basılı tutun.",
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_bento_zikir")
        ) {
            BentoCardHeaderRow(
                icon = Icons.Outlined.TouchApp,
                title = "Zikirmatik",
                trailing = {
                    IconButton(
                        onClick = {
                            view.performExpressiveTick()
                            onOpenZikirTab()
                        },
                        modifier = Modifier.testTag("zikir_card_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Tam ekran Zikirmatik'i aç",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(badgeShape)
                        .background(
                            if (isCelebrating) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.size(44.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeWidth = 4.dp,
                        strokeCap = StrokeCap.Round
                    )
                    AnimatedContent(
                        targetState = dhikrState.count,
                        transitionSpec = {
                            (slideInVertically { -it / 2 } + fadeIn()) togetherWith
                                (slideOutVertically { it / 2 } + fadeOut())
                        },
                        label = "zikir_count_anim"
                    ) { countVal ->
                        Text(
                            text = "$countVal",
                            style = TabularNumberSmall.copy(
                                fontSize = if (countVal >= 100) 13.sp else 16.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = dhikrState.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isCelebrating) {
                            "Hedef tamamlandı!"
                        } else {
                            "${dhikrState.count} / ${dhikrState.target}"
                        },
                        style = TabularNumberSmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
        }

        DropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("Sıfırla") },
                leadingIcon = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                onClick = {
                    showContextMenu = false
                    zikirmatikViewModel.resetCount()
                },
                modifier = Modifier.testTag("zikir_menu_reset")
            )
            DropdownMenuItem(
                text = { Text("Zikri değiştir") },
                leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                onClick = {
                    showContextMenu = false
                    showDhikrPickerSheet = true
                },
                modifier = Modifier.testTag("zikir_menu_change")
            )
            DropdownMenuItem(
                text = { Text("Zikirmatik'i aç") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                onClick = {
                    showContextMenu = false
                    onOpenZikirTab()
                },
                modifier = Modifier.testTag("zikir_menu_open_full")
            )
        }
    }

    if (showDhikrPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDhikrPickerSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = {
                LiquidGlassSheetHeader {
                    Text(
                        text = "Zikir Seçimi",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.ScreenHorizontal)
                    .padding(top = AppDimens.SpaceXS, bottom = AppDimens.SpaceXL),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                if (customDhikrs.isNotEmpty()) {
                    items(customDhikrs) { custom ->
                        val selected = dhikrState.title == custom.title
                        Surface(
                            onClick = {
                                zikirmatikViewModel.selectCustomDhikr(custom)
                                showDhikrPickerSheet = false
                            },
                            shape = RoundedCornerShape(AppDimens.ControlRadius),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(AppDimens.SpaceMD),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(custom.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text("Hedef ${custom.target}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                items(zikirmatikViewModel.availablePresets) { preset ->
                    val selected = dhikrState.title == preset.title
                    Surface(
                        onClick = {
                            zikirmatikViewModel.selectPreset(preset)
                            showDhikrPickerSheet = false
                        },
                        shape = RoundedCornerShape(AppDimens.ControlRadius),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(AppDimens.SpaceMD),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.title, style = MaterialTheme.typography.titleMedium)
                                Text(preset.meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("Hedef ${preset.defaultTarget}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 3) KUR'AN KARTI:
 * - Son okunan sure adı + 'Sayfa X / 604 - Y. Cüz'
 * - Hatim ilerleme çubuğu (%)
 * - Bugün okunan sayfa sayısı ve günlük hedef
 * - Dokununca kaldığı sayfada açılır
 */
@Composable
fun QuranBentoTile(
    lastReadPage: Int,
    dailyProgress: QuranDailyProgress,
    onOpenKuranAtPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val surah = remember(lastReadPage) { QuranCatalog.getSurahForPage(lastReadPage) }
    val juz = remember(lastReadPage) { QuranCatalog.getJuzForPage(lastReadPage) }
    val hatimFraction = (lastReadPage.toFloat() / QuranCatalog.TOTAL_PAGES.toFloat()).coerceIn(0f, 1f)
    val hatimPercent = (hatimFraction * 100f).roundToInt()

    val animatedHatim by animateFloatAsState(
        targetValue = hatimFraction,
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "quran_hatim_progress"
    )

    val pageBadge = remember(lastReadPage) { QuranPdfPageMapper.pageBadgeLabel(lastReadPage) }
    val pageAndJuzLabel = "$pageBadge - $juz. Cüz"
    val dailyLabel = "Bugün ${dailyProgress.pagesReadToday} / ${dailyProgress.dailyGoal} sayfa"

    BentoCardShell(
        onClick = { onOpenKuranAtPage(lastReadPage) },
        contentDescriptionText = "Kur'an, ${surah.nameTr}, $pageAndJuzLabel, hatim %$hatimPercent, $dailyLabel. Kaldığınız sayfada açmak için dokunun.",
        modifier = modifier.testTag("home_bento_kuran")
    ) {
        BentoCardHeaderRow(
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            title = "Kur'an"
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = surah.nameTr,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = pageAndJuzLabel,
                style = TabularNumberSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedHatim)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }

                Text(
                    text = "%$hatimPercent",
                    style = TabularNumberSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Text(
                text = dailyLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 4) DİNİ GÜNLER KARTI:
 * - Sıradaki gün için büyük geri sayım ('16 gün 4 saat', kandilse akşam vaktine göre, aynı gün ise 'Bu akşam')
 * - Altında küçük satır olarak ondan sonraki 1 gün
 * - Kandil gecesi / bayram gününde kart özel renk ve 'Kandiliniz mübarek olsun' / 'Bayramınız mübarek olsun' mesajı
 */
@Composable
fun ReligiousDaysBentoTile(
    today: PrayerDayEntity?,
    onOpenReligiousDays: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var isResumed by remember { mutableStateOf(false) }
    var isInViewport by remember { mutableStateOf(true) }
    var nowDateTime by remember { mutableStateOf(LocalDateTime.now()) }

    LifecycleResumeEffect(Unit) {
        isResumed = true
        nowDateTime = LocalDateTime.now()
        onPauseOrDispose { isResumed = false }
    }

    LaunchedEffect(isResumed, isInViewport) {
        if (!isResumed || !isInViewport) return@LaunchedEffect
        while (isActive) {
            nowDateTime = LocalDateTime.now()
            delay(60_000L)
        }
    }

    val todayDate = nowDateTime.toLocalDate()
    val upcoming = remember(todayDate) {
        ReligiousDaysCatalog.getUpcomingDays(todayDate, limit = 4)
    }
    val nextDay = upcoming.firstOrNull()
    val followingDay = upcoming.drop(1).firstOrNull { it.id != nextDay?.id }

    val todayEvents = remember(upcoming, todayDate) {
        upcoming.filter { it.isToday(todayDate) }
    }
    val todayKandil = todayEvents.firstOrNull { it.isEveningStart || it.category == ReligiousCategory.KANDIL }
    val todayBayram = todayEvents.firstOrNull {
        it.category == ReligiousCategory.BAYRAM && !it.name.contains("Arife", ignoreCase = true)
    }
    val isSpecialToday = todayKandil != null || todayBayram != null

    val specialGreeting = when {
        todayKandil != null -> "Kandiliniz mübarek olsun"
        todayBayram != null -> "Bayramınız mübarek olsun"
        else -> null
    }

    val maghribTime = today?.maghrib
    val countdownLabel = remember(nextDay, nowDateTime, maghribTime) {
        if (nextDay == null) "" else formatReligiousCountdownBig(nextDay, nowDateTime, maghribTime)
    }

    val palette = remember(nextDay?.category) {
        categoryPaletteFor(nextDay?.category ?: ReligiousCategory.MUBARAK_MONTH)
    }
    val cardShape = RoundedCornerShape(AppDimens.CardRadius)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                isInViewport = coords.isAttached &&
                    !bounds.isEmpty &&
                    bounds.bottom > 0f &&
                    (view.height == 0 || bounds.top < view.height.toFloat())
            }
            .expressivePressScale(interactionSource, pressedScale = 0.96f)
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.gradientStart, palette.gradientEnd)
                )
            )
            .border(
                width = if (isSpecialToday) 1.5.dp else 1.dp,
                color = palette.accentColor.copy(alpha = if (isSpecialToday) 0.72f else 0.34f),
                shape = cardShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    view.performExpressiveTick()
                    onOpenReligiousDays()
                }
            )
            .semantics {
                contentDescription = if (nextDay != null) {
                    "Dini günler: ${nextDay.name}, $countdownLabel. ${specialGreeting ?: ""}"
                } else {
                    "Dini günler ve Hicri takvim"
                }
            }
            .testTag("home_bento_religious")
    ) {
        ReligiousHeroArtwork(
            tintColor = palette.accentColor,
            alpha = 0.13f,
            modifier = Modifier.matchParentSize()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            BentoCardHeaderRow(
                icon = palette.icon,
                title = "Dini Günler",
                iconTint = palette.accentColor,
                iconContainerColor = palette.heroPillContainer,
                titleColor = palette.onHeroSecondary,
                trailing = {
                    if (nextDay != null) {
                        Surface(
                            shape = CircleShape,
                            color = palette.heroPillContainer,
                            border = BorderStroke(1.dp, palette.accentColor.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = if (isSpecialToday) "Mübarek" else palette.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = palette.accentColor,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            )

            if (nextDay == null) {
                Text(
                    text = "Yaklaşan dini gün bulunamadı",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onHeroSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = countdownLabel,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.onHeroPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = specialGreeting ?: nextDay.name,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (followingDay != null) {
                        Text(
                            text = "Sonraki: ${followingDay.name}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = palette.onHeroSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

internal fun formatReligiousCountdownBig(
    day: ReligiousDay,
    nowDateTime: LocalDateTime,
    maghribTime: String?
): String {
    val today = nowDateTime.toLocalDate()
    val diffDays = day.getDaysDifference(today)
    if (diffDays <= 0L) {
        if (!day.isEveningStart) return "Bugün"
        val maghrib = ReligiousDay.parseTimeOrDefault(maghribTime)
        val eveningStart = LocalDateTime.of(day.localDate, maghrib)
        return if (nowDateTime.isBefore(eveningStart)) "Bu akşam" else "Bu gece"
    }

    val targetDateTime = if (day.isEveningStart) {
        LocalDateTime.of(day.localDate, ReligiousDay.parseTimeOrDefault(maghribTime))
    } else {
        LocalDateTime.of(day.localDate, LocalTime.MIDNIGHT)
    }

    val totalMinutes = Duration.between(nowDateTime, targetDateTime).toMinutes().coerceAtLeast(0L)
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val mins = totalMinutes % 60L

    return when {
        days > 0L -> "$days gün $hours saat"
        hours > 0L -> "$hours saat $mins dk"
        else -> "$mins dakika"
    }
}
