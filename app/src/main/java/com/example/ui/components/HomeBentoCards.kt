package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.data.local.AppDatabase
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.ReligiousDaysCatalog
import com.example.data.local.entity.PrayerDayEntity
import com.example.geofence.MosqueGeofenceManager
import com.example.qibla.QiblaMath
import com.example.ui.theme.AppDimens
import com.example.ui.theme.CountdownTextStyle
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressivePolygons
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.RoundedPolygonShape
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.expressivePressScale
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import com.example.widget.WidgetUpdateHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun OfflineStatusBanner(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(),
        exit = shrinkVertically()
    ) {
        Surface(
            shape = RoundedCornerShape(AppDimens.ChipRadius),
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("offline_data_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpaceSM, vertical = AppDimens.SpaceXS),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Çevrimdışı veri gösteriliyor. Bağlantı geldiğinde güncellenir.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun HomeTopHeader(
    cityText: String,
    districtText: String,
    dateLine: String,
    isLoading: Boolean,
    onOpenDistrictPicker: () -> Unit,
    onRefreshLocation: () -> Unit,
    onOpenKuran: () -> Unit,
    onOpenReligiousDays: () -> Unit,
    onOpenAllPrayersPanel: () -> Unit
) {
    var showOverflowMenu by remember { mutableStateOf(false) }
    val view = LocalView.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_header_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = AppDimens.MinTouchTarget)
                .clip(RoundedCornerShape(AppDimens.ChipRadius))
                .clickable(
                    role = Role.Button,
                    onClick = {
                        view.performExpressiveTick()
                        onOpenDistrictPicker()
                    }
                )
                .padding(vertical = AppDimens.SpaceXXS, horizontal = AppDimens.SpaceXXS)
                .testTag("location_picker_trigger"),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXXS)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (districtText.equals(cityText, ignoreCase = true)) {
                        cityText
                    } else {
                        "$cityText, $districtText"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Konum değiştir",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = dateLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 24.dp)
            )
        }

        IconButton(
            onClick = {
                view.performExpressiveTick()
                onRefreshLocation()
            },
            modifier = Modifier.testTag("refresh_location_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Vakitleri yenile",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Box {
            IconButton(
                onClick = {
                    view.performExpressiveTick()
                    showOverflowMenu = true
                },
                modifier = Modifier.testTag("home_more_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Daha fazla seçenek",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }

            DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Kur'an-ı Kerim", style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        onOpenKuran()
                    },
                    modifier = Modifier.testTag("menu_open_kuran")
                )
                DropdownMenuItem(
                    text = { Text("Dini Günler", style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        onOpenReligiousDays()
                    },
                    modifier = Modifier.testTag("menu_open_religious_days")
                )
                DropdownMenuItem(
                    text = { Text("Bildirim ve Ezan Ayarları", style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        onOpenAllPrayersPanel()
                    },
                    modifier = Modifier.testTag("menu_open_notification_panel")
                )
            }
        }
    }
}

@Composable
fun HeroNextPrayerCard(
    cleanNextName: String,
    nextPrayerTime: String,
    remainingSeconds: Long,
    countdownProgress: Float,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val safeRemaining = remainingSeconds.coerceAtLeast(0L)
    val hours = safeRemaining / 3600
    val minutes = (safeRemaining % 3600) / 60
    val seconds = safeRemaining % 60
    val formattedCountdown = remember(hours, minutes, seconds) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    // Gentle organic rotation for the Sunny polygon backdrop
    val infiniteTransition = rememberInfiniteTransition(label = "hero_backdrop")
    val backdropRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 48_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sunny_rotation"
    )

    // Subtle heartbeat pulse on every second tick
    var tickPulse by remember { mutableStateOf(false) }
    LaunchedEffect(seconds) {
        if (!reducedMotion) {
            tickPulse = true
            delay(140L)
            tickPulse = false
        }
    }
    val countdownScale by animateFloatAsState(
        targetValue = if (tickPulse && !reducedMotion) 1.018f else 1f,
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "countdown_pulse"
    )

    val animatedProgress by animateFloatAsState(
        targetValue = countdownProgress.coerceIn(0f, 1f),
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "hero_progress"
    )

    val sunnyShape = remember { RoundedPolygonShape(ExpressivePolygons.Sunny) }

    Surface(
        shape = RoundedCornerShape(AppDimens.HeroCardRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("countdown_card")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
        ) {
            val availableTextWidth = maxWidth - (AppDimens.SpaceLG * 2)
            val countdownSize = when {
                availableTextWidth < 310.dp -> 42.sp
                availableTextWidth < 340.dp -> 48.sp
                else -> 54.sp
            }
            val primaryColor = MaterialTheme.colorScheme.primary
            val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

            // Subtle decorative organic accent tucked in the bottom-right corner (never behind text)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 18.dp, y = 14.dp)
                    .size(92.dp)
                    .graphicsLayer {
                        if (!reducedMotion) {
                            rotationZ = backdropRotation
                        }
                        alpha = 0.09f
                    }
                    .clip(sunnyShape)
                    .background(primaryColor)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpaceLG, vertical = AppDimens.SpaceLG),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$cleanNextName vaktine kalan",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Text(
                    text = formattedCountdown,
                    style = CountdownTextStyle.copy(
                        fontSize = countdownSize,
                        lineHeight = countdownSize * 1.18f
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = countdownScale
                            scaleY = countdownScale
                        }
                        .semantics {
                            contentDescription =
                                "$cleanNextName vaktine $hours saat $minutes dakika $seconds saniye kaldı"
                        }
                )

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = "Vakit saati: $nextPrayerTime",
                        style = TabularNumberSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(
                            horizontal = AppDimens.SpaceMD,
                            vertical = 6.dp
                        )
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(trackColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(primaryColor)
                    )
                }
            }
        }
    }
}

@Composable
fun HomeBentoGrid(
    today: PrayerDayEntity?,
    onOpenKuran: () -> Unit,
    onOpenReligiousDays: () -> Unit,
    onOpenQiblaTab: () -> Unit,
    onOpenZikirTab: () -> Unit,
    onOpenMosqueTab: () -> Unit
) {
    val context = LocalContext.current

    // 1. Live Kur'an 'last_read_page' reading synced on lifecycle resume
    var lastReadPage by remember {
        mutableIntStateOf(
            context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
                .getInt("last_read_page", 0)
                .coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, QuranCatalog.TOTAL_PAGES)
        )
    }
    LifecycleResumeEffect(Unit) {
        lastReadPage = context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
            .getInt("last_read_page", 0)
            .coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, QuranCatalog.TOTAL_PAGES)
        onPauseOrDispose { }
    }

    // 2. Next Religious Day
    val todayLocalDate = remember { LocalDate.now() }
    val nextReligiousDay = remember(todayLocalDate) {
        ReligiousDaysCatalog.getNextReligiousDay(todayLocalDate)
    }

    // 3. Qibla quick summary based on active location or Istanbul fallback
    val districtCoords = remember(today?.city, today?.district) {
        com.example.data.local.DiyanetLocationCatalog.findDistrictByName(
            today?.city.orEmpty(),
            today?.district.orEmpty()
        )
    }
    val cityCoords = remember(today?.city) {
        com.example.data.local.DiyanetLocationCatalog.findCityByName(today?.city.orEmpty())
    }
    val lat = districtCoords?.latitude ?: cityCoords?.latitude ?: 41.0082
    val lon = districtCoords?.longitude ?: cityCoords?.longitude ?: 28.9784
    val qiblaBearing = remember(lat, lon) { QiblaMath.calculateQiblaBearing(lat, lon) }
    val qiblaDistanceKm = remember(lat, lon) { QiblaMath.calculateDistanceToKaabaKm(lat, lon) }

    // 4. Live Zikirmatik state from Room
    val dhikrFlow = remember(context) {
        AppDatabase.getInstance(context).dhikrDao().getDhikrFlow(1)
    }
    val dhikrState by dhikrFlow.collectAsState(initial = null)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppDimens.BentoGap)
    ) {
        // Row 1: Kur'an + Dini Günler
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.BentoGap)
        ) {
            val kuranPageLabel = if (lastReadPage <= 0) {
                "Fâtiha"
            } else {
                "Sayfa $lastReadPage / 604"
            }
            BentoHighlightTile(
                title = "Kur'an-ı Kerim",
                primaryText = kuranPageLabel,
                secondaryText = "Kaldığın yerden devam",
                badgeText = "Oku",
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                polygon = ExpressivePolygons.Clover,
                onClick = onOpenKuran,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("home_bento_kuran")
            )

            BentoHighlightTile(
                title = "Dini Günler",
                primaryText = nextReligiousDay?.name ?: "Hicri Takvim",
                secondaryText = nextReligiousDay?.hijriDate ?: "Tüm günler",
                badgeText = nextReligiousDay?.getRemainingDaysText(todayLocalDate) ?: "Takvim",
                icon = Icons.Outlined.CalendarMonth,
                polygon = ExpressivePolygons.Scallop,
                onClick = onOpenReligiousDays,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("home_bento_religious")
            )
        }

        // Row 2: Kıble Mini Compass + Zikirmatik Counter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.BentoGap)
        ) {
            QiblaBentoTile(
                bearingDegrees = qiblaBearing,
                distanceKm = qiblaDistanceKm,
                onClick = onOpenQiblaTab,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("home_bento_qibla")
            )

            val dhikrTitle = dhikrState?.title ?: "Sübhanallah"
            val dhikrCount = dhikrState?.count ?: 0
            val dhikrTarget = dhikrState?.target ?: 99
            ZikirBentoTile(
                title = dhikrTitle,
                count = dhikrCount,
                target = dhikrTarget,
                onClick = onOpenZikirTab,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("home_bento_zikir")
            )
        }

        // Row 3: Quick Silence / Cami Modu Card
        QuickSilenceShortcutCard(
            onOpenMosqueTab = onOpenMosqueTab,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BentoHighlightTile(
    title: String,
    primaryText: String,
    secondaryText: String,
    badgeText: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    polygon: androidx.graphics.shapes.RoundedPolygon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val medallionShape = remember(polygon) { RoundedPolygonShape(polygon) }

    Surface(
        onClick = {
            view.performExpressiveTick()
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .expressivePressScale(interactionSource)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(medallionShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppDimens.SpaceSM))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = primaryText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = secondaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QiblaBentoTile(
    bearingDegrees: Float,
    distanceKm: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val primaryColor = MaterialTheme.colorScheme.primary
    val ringColor = MaterialTheme.colorScheme.outlineVariant
    val needleDotColor = MaterialTheme.colorScheme.onPrimary

    Surface(
        onClick = {
            view.performExpressiveTick()
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.expressivePressScale(interactionSource)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(modifier = Modifier.size(40.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f - 2.dp.toPx()
                    drawCircle(
                        color = ringColor,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    rotate(degrees = bearingDegrees, pivot = center) {
                        val tip = Offset(center.x, center.y - radius + 4.dp.toPx())
                        drawLine(
                            color = primaryColor,
                            start = center,
                            end = tip,
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = primaryColor,
                            radius = 3.5.dp.toPx(),
                            center = tip
                        )
                    }
                    drawCircle(
                        color = primaryColor,
                        radius = 4.dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        color = needleDotColor,
                        radius = 1.5.dp.toPx(),
                        center = center
                    )
                }

                Icon(
                    imageVector = Icons.Outlined.Explore,
                    contentDescription = "Kıble pusulasını aç",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(AppDimens.SpaceSM))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Kıble Açısı",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = "${bearingDegrees.roundToInt()}°",
                    style = TabularNumberSmall.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = String.format(Locale.US, "%,.0f km", distanceKm),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ZikirBentoTile(
    title: String,
    count: Int,
    target: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val progress = if (target > 0) (count.toFloat() / target.toFloat()).coerceIn(0f, 1f) else 0f

    Surface(
        onClick = {
            view.performExpressiveTick()
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.expressivePressScale(interactionSource)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Text(
                    text = "$count / $target",
                    style = TabularNumberSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(AppDimens.SpaceSM))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Zikirmatik",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

@Composable
fun QuickSilenceShortcutCard(
    onOpenMosqueTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var isTempLocked by remember { mutableStateOf(MosqueGeofenceManager.isTempLocationLocked(context)) }
    var isProcessing by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    LaunchedEffect(Unit) {
        isTempLocked = MosqueGeofenceManager.isTempLocationLocked(context)
    }

    val containerColor by animateColorAsState(
        targetValue = if (isTempLocked) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        label = "mosque_card_bg"
    )

    Surface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = containerColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (isTempLocked) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
            .expressivePressScale(interactionSource)
            .clip(RoundedCornerShape(AppDimens.CardRadius))
            .clickable(interactionSource = interactionSource, indication = null) {
                view.performExpressiveTick()
                onOpenMosqueTab()
            }
            .testTag("location_silence_panel")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (isTempLocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mosque,
                    contentDescription = null,
                    tint = if (isTempLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isTempLocked) "Konum kilidi aktif" else "Cami modu",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isTempLocked) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isTempLocked) "Ayrılınca ses açılacak" else "Buradan ayrılana kadar sessiz",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isTempLocked) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isTempLocked) {
                OutlinedButton(
                    onClick = {
                        view.performExpressiveConfirm()
                        isProcessing = true
                        MosqueGeofenceManager.unlockCurrentLocationAndRestore(context) { _, msg ->
                            isProcessing = false
                            isTempLocked = false
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            WidgetUpdateHelper.updateAll(context)
                        }
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = AppDimens.SpaceMD, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("unmute_location_lock_button")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sesi Aç",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                Button(
                    onClick = {
                        if (!MosqueGeofenceManager.hasNotificationPolicyAccess(context)) {
                            Toast.makeText(
                                context,
                                "Sessize almak için 'Rahatsız Etmeyin' erişim izni gereklidir.",
                                Toast.LENGTH_LONG
                            ).show()
                            try {
                                val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                            return@Button
                        }

                        val hasFine = ActivityCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        val hasCoarse = ActivityCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED

                        if (!hasFine && !hasCoarse) {
                            Toast.makeText(
                                context,
                                "Konum kilidi için konum izni gereklidir.",
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }

                        view.performExpressiveConfirm()
                        isProcessing = true
                        scope.launch {
                            try {
                                MosqueGeofenceManager.lockCurrentLocationAndSilence(context) { _, msg ->
                                    isProcessing = false
                                    isTempLocked = true
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    WidgetUpdateHelper.updateAll(context)
                                }
                            } catch (e: Exception) {
                                isProcessing = false
                                Toast.makeText(context, "Hata: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = AppDimens.SpaceMD, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("silence_until_exit_button")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.VolumeOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sessize Al",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
