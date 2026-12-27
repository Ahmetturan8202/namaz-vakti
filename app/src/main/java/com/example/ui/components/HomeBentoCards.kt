package com.example.ui.components

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.HomeCardId
import com.example.data.local.HomeCardsConfig
import com.example.data.local.MosqueBackgroundPreferences
import com.example.data.local.QuranDailyProgress
import com.example.data.local.entity.PrayerDayEntity
import com.example.geofence.SilenceController
import com.example.ui.theme.AppDimens
import com.example.ui.theme.CountdownTextStyle
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressivePolygons
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.RoundedPolygonShape
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import com.example.viewmodel.ZikirmatikViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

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
    greetingText: String = "",
    isLoading: Boolean,
    onOpenDistrictPicker: () -> Unit,
    onRefreshLocation: () -> Unit,
    onOpenKuran: () -> Unit,
    onOpenReligiousDays: () -> Unit,
    onOpenAllPrayersPanel: () -> Unit,
    onOpenCardsEditor: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    var showOverflowMenu by remember { mutableStateOf(false) }
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (greetingText.isNotBlank()) {
            AnimatedContent(
                targetState = greetingText,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        fadeIn(tween(260)) togetherWith fadeOut(tween(180))
                    }
                },
                label = "home_greeting"
            ) { greeting ->
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = AppDimens.SpaceXXS)
                        .testTag("home_greeting_text")
                )
            }
        }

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

        IconButton(
            onClick = {
                view.performExpressiveTick()
                onOpenSettings()
            },
            modifier = Modifier.testTag("home_settings_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "Ayarları aç",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }

        Box {
            IconButton(
                onClick = {
                    view.performExpressiveTick()
                    showOverflowMenu = true
                },
                modifier = Modifier
                    .coachMarkTarget(FeatureTourCatalog.ANCHOR_MORE_MENU)
                    .testTag("home_more_menu_button")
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
                    text = { Text("Kartları düzenle", style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.DashboardCustomize,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        onOpenCardsEditor()
                    },
                    modifier = Modifier.testTag("menu_edit_home_cards")
                )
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
}

@Composable
fun HeroNextPrayerCard(
    cleanNextName: String,
    nextPrayerTime: String,
    remainingSeconds: Long,
    countdownProgress: Float,
    isLoading: Boolean = false,
    today: PrayerDayEntity? = null,
    cityName: String = "",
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

    val mosqueBackground = rememberResolvedMosqueBackground(today = today, cityName = cityName)
    val mosqueBgPrefs by MosqueBackgroundPreferences.settings.collectAsStateWithLifecycle()
    var isPhotoLoaded by remember { mutableStateOf(false) }
    var showAttributionSheet by remember { mutableStateOf(false) }

    LaunchedEffect(mosqueBackground == null) {
        if (mosqueBackground == null) {
            isPhotoLoaded = false
            showAttributionSheet = false
        }
    }

    val usePhotoStyling = mosqueBackground != null && isPhotoLoaded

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
        border = BorderStroke(
            width = 1.dp,
            color = if (usePhotoStyling) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.outlineVariant
        ),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("countdown_card")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppDimens.HeroCardRadius))
                .clipToBounds()
        ) {
            val availableTextWidth = maxWidth - (AppDimens.SpaceLG * 2)
            val countdownSize = when {
                availableTextWidth < 310.dp -> 42.sp
                availableTextWidth < 340.dp -> 48.sp
                else -> 54.sp
            }
            val primaryColor = MaterialTheme.colorScheme.primary
            val trackColor = if (usePhotoStyling) {
                Color.White.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            }
            val progressFillColor = if (usePhotoStyling) Color.White else primaryColor

            if (!usePhotoStyling) {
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
            }

            if (mosqueBackground != null) {
                MosquePhotoBackdropLayer(
                    background = mosqueBackground,
                    isPhotoLoaded = isPhotoLoaded,
                    wifiOnly = mosqueBgPrefs.wifiOnly,
                    onPhotoLoadedChanged = { loaded -> isPhotoLoaded = loaded },
                    modifier = Modifier.matchParentSize()
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppDimens.SpaceMD,
                        end = AppDimens.SpaceMD,
                        top = AppDimens.SpaceLG,
                        bottom = if (usePhotoStyling) 42.dp else AppDimens.SpaceLG
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                if (isLoading && (cleanNextName.isBlank() || nextPrayerTime == "--:--")) {
                    BentoShimmerBox(modifier = Modifier.width(150.dp).height(26.dp), cornerRadius = 13.dp)
                    BentoShimmerBox(modifier = Modifier.width(220.dp).height(52.dp), cornerRadius = 16.dp)
                    BentoShimmerBox(modifier = Modifier.width(136.dp).height(26.dp), cornerRadius = 13.dp)
                    BentoShimmerBox(modifier = Modifier.fillMaxWidth().height(8.dp), cornerRadius = 4.dp)
                } else {
                    Surface(
                        shape = CircleShape,
                        color = if (usePhotoStyling) {
                            Color.Black.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        border = if (usePhotoStyling) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.30f)) else null
                    ) {
                        Text(
                            text = if (cleanNextName.isNotBlank()) "$cleanNextName vaktine kalan" else "Sıradaki vakit",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (usePhotoStyling) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }

                    Text(
                        text = formattedCountdown,
                        style = CountdownTextStyle.copy(
                            fontSize = countdownSize,
                            lineHeight = countdownSize * 1.18f,
                            shadow = if (usePhotoStyling) {
                                Shadow(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    offset = Offset(0f, 2f),
                                    blurRadius = 10f
                                )
                            } else {
                                null
                            }
                        ),
                        color = if (usePhotoStyling) Color.White else MaterialTheme.colorScheme.onSurface,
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
                        color = if (usePhotoStyling) {
                            Color.Black.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        border = BorderStroke(
                            width = if (usePhotoStyling) 0.5.dp else 1.dp,
                            color = if (usePhotoStyling) Color.White.copy(alpha = 0.30f) else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Text(
                            text = "Vakit saati: $nextPrayerTime",
                            style = TabularNumberSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (usePhotoStyling) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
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
                                .background(progressFillColor)
                        )
                    }
                }
            }

            if (usePhotoStyling && mosqueBackground != null) {
                MosqueAttributionChip(
                    background = mosqueBackground,
                    onClick = { showAttributionSheet = true },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, end = 10.dp, bottom = 2.dp)
                )
            }
        }
    }

    if (showAttributionSheet && mosqueBackground != null) {
        MosqueAttributionBottomSheet(
            background = mosqueBackground,
            onDismiss = { showAttributionSheet = false }
        )
    }
}

@Composable
fun HomeCardsFeed(
    cardsConfig: HomeCardsConfig,
    today: PrayerDayEntity?,
    cleanNextName: String,
    nextPrayerTime: String,
    remainingSeconds: Long,
    countdownProgress: Float,
    isLoading: Boolean,
    lastReadPage: Int,
    quranDailyProgress: QuranDailyProgress,
    zikirmatikViewModel: ZikirmatikViewModel,
    onOpenKuranAtPage: (Int) -> Unit,
    onOpenReligiousDays: () -> Unit,
    onOpenQiblaTab: () -> Unit,
    onOpenZikirTab: () -> Unit,
    onOpenMosqueTab: () -> Unit,
    onOpenCardsEditor: () -> Unit,
    onOpenKaza: () -> Unit = {},
    onOpenPrayerStats: () -> Unit = {},
    onOpenEsmaulHusna: (Int?) -> Unit = {},
    onOpenDayTimeline: () -> Unit = {},
    upcomingDays: List<PrayerDayEntity> = emptyList(),
    selectedCity: String = ""
) {
    val visibleCards = remember(cardsConfig) { cardsConfig.visibleOrderedCards() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_cards_feed"),
        verticalArrangement = Arrangement.spacedBy(AppDimens.BentoGap)
    ) {
        if (visibleCards.isEmpty()) {
            BentoCardShell(
                onClick = onOpenCardsEditor,
                contentDescriptionText = "Tüm kartlar gizli. Düzenlemek için dokunun.",
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_cards_empty_state")
            ) {
                BentoCardHeaderRow(
                    icon = Icons.Outlined.DashboardCustomize,
                    title = "Kartlar Gizli"
                )
                Text(
                    text = "Ana ekran kartlarını tekrar göstermek için dokunun veya sağ üst menüden 'Kartları düzenle'yi seçin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return
        }

        var index = 0
        while (index < visibleCards.size) {
            val current = visibleCards[index]
            val next = visibleCards.getOrNull(index + 1)

            if (!current.isFullWidth && next != null && !next.isFullWidth) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.BentoGap)
                ) {
                    RenderHomeCard(
                        cardId = current,
                        today = today,
                        cleanNextName = cleanNextName,
                        nextPrayerTime = nextPrayerTime,
                        remainingSeconds = remainingSeconds,
                        countdownProgress = countdownProgress,
                        isLoading = isLoading,
                        lastReadPage = lastReadPage,
                        quranDailyProgress = quranDailyProgress,
                        zikirmatikViewModel = zikirmatikViewModel,
                        onOpenKuranAtPage = onOpenKuranAtPage,
                        onOpenReligiousDays = onOpenReligiousDays,
                        onOpenQiblaTab = onOpenQiblaTab,
                        onOpenZikirTab = onOpenZikirTab,
                        onOpenMosqueTab = onOpenMosqueTab,
                        onOpenKaza = onOpenKaza,
                        onOpenPrayerStats = onOpenPrayerStats,
                        onOpenEsmaulHusna = onOpenEsmaulHusna,
                        onOpenDayTimeline = onOpenDayTimeline,
                        upcomingDays = upcomingDays,
                        selectedCity = selectedCity,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    RenderHomeCard(
                        cardId = next,
                        today = today,
                        cleanNextName = cleanNextName,
                        nextPrayerTime = nextPrayerTime,
                        remainingSeconds = remainingSeconds,
                        countdownProgress = countdownProgress,
                        isLoading = isLoading,
                        lastReadPage = lastReadPage,
                        quranDailyProgress = quranDailyProgress,
                        zikirmatikViewModel = zikirmatikViewModel,
                        onOpenKuranAtPage = onOpenKuranAtPage,
                        onOpenReligiousDays = onOpenReligiousDays,
                        onOpenQiblaTab = onOpenQiblaTab,
                        onOpenZikirTab = onOpenZikirTab,
                        onOpenMosqueTab = onOpenMosqueTab,
                        onOpenKaza = onOpenKaza,
                        onOpenPrayerStats = onOpenPrayerStats,
                        onOpenEsmaulHusna = onOpenEsmaulHusna,
                        onOpenDayTimeline = onOpenDayTimeline,
                        upcomingDays = upcomingDays,
                        selectedCity = selectedCity,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                index += 2
            } else {
                RenderHomeCard(
                    cardId = current,
                    today = today,
                    cleanNextName = cleanNextName,
                    nextPrayerTime = nextPrayerTime,
                    remainingSeconds = remainingSeconds,
                    countdownProgress = countdownProgress,
                    isLoading = isLoading,
                    lastReadPage = lastReadPage,
                    quranDailyProgress = quranDailyProgress,
                    zikirmatikViewModel = zikirmatikViewModel,
                    onOpenKuranAtPage = onOpenKuranAtPage,
                    onOpenReligiousDays = onOpenReligiousDays,
                    onOpenQiblaTab = onOpenQiblaTab,
                    onOpenZikirTab = onOpenZikirTab,
                    onOpenMosqueTab = onOpenMosqueTab,
                    onOpenKaza = onOpenKaza,
                    onOpenPrayerStats = onOpenPrayerStats,
                    onOpenEsmaulHusna = onOpenEsmaulHusna,
                    onOpenDayTimeline = onOpenDayTimeline,
                    upcomingDays = upcomingDays,
                    selectedCity = selectedCity,
                    modifier = Modifier.fillMaxWidth()
                )
                index += 1
            }
        }
    }
}

@Composable
private fun RenderHomeCard(
    cardId: HomeCardId,
    today: PrayerDayEntity?,
    cleanNextName: String,
    nextPrayerTime: String,
    remainingSeconds: Long,
    countdownProgress: Float,
    isLoading: Boolean,
    lastReadPage: Int,
    quranDailyProgress: QuranDailyProgress,
    zikirmatikViewModel: ZikirmatikViewModel,
    onOpenKuranAtPage: (Int) -> Unit,
    onOpenReligiousDays: () -> Unit,
    onOpenQiblaTab: () -> Unit,
    onOpenZikirTab: () -> Unit,
    onOpenMosqueTab: () -> Unit,
    onOpenKaza: () -> Unit,
    onOpenPrayerStats: () -> Unit,
    onOpenEsmaulHusna: (Int?) -> Unit,
    onOpenDayTimeline: () -> Unit,
    upcomingDays: List<PrayerDayEntity>,
    selectedCity: String,
    modifier: Modifier = Modifier
) {
    when (cardId) {
        HomeCardId.NEXT_PRAYER -> HeroNextPrayerCard(
            cleanNextName = cleanNextName,
            nextPrayerTime = nextPrayerTime,
            remainingSeconds = remainingSeconds,
            countdownProgress = countdownProgress,
            isLoading = isLoading,
            today = today,
            cityName = selectedCity,
            modifier = modifier.coachMarkTarget(FeatureTourCatalog.ANCHOR_HERO_COUNTDOWN_CARD)
        )

        HomeCardId.TODAY_SUMMARY -> TodaySummaryBentoCard(
            quranDailyProgress = quranDailyProgress,
            lastReadPage = lastReadPage,
            zikirmatikViewModel = zikirmatikViewModel,
            onOpenPrayerStats = onOpenPrayerStats,
            onOpenKuranAtPage = onOpenKuranAtPage,
            onOpenZikirTab = onOpenZikirTab,
            modifier = modifier
        )

        HomeCardId.PRAYER_TRACKING -> PrayerTrackingBentoTile(
            today = today,
            isLoadingTimes = isLoading,
            onOpenKaza = onOpenKaza,
            onOpenPrayerStats = onOpenPrayerStats,
            modifier = modifier.coachMarkTarget(FeatureTourCatalog.ANCHOR_PRAYER_TRACKING)
        )

        HomeCardId.QURAN -> QuranBentoTile(
            lastReadPage = lastReadPage,
            dailyProgress = quranDailyProgress,
            onOpenKuranAtPage = onOpenKuranAtPage,
            modifier = modifier
        )

        HomeCardId.RELIGIOUS_DAYS -> ReligiousDaysBentoTile(
            today = today,
            onOpenReligiousDays = onOpenReligiousDays,
            modifier = modifier.coachMarkTarget(FeatureTourCatalog.ANCHOR_RELIGIOUS_DAYS_CARD)
        )

        HomeCardId.QIBLA -> QiblaBentoTile(
            today = today,
            onOpenQiblaTab = onOpenQiblaTab,
            modifier = modifier.coachMarkTarget(FeatureTourCatalog.ANCHOR_QIBLA_CARD)
        )

        HomeCardId.ZIKIR -> ZikirBentoTile(
            zikirmatikViewModel = zikirmatikViewModel,
            onOpenZikirTab = onOpenZikirTab,
            modifier = modifier.coachMarkTarget(FeatureTourCatalog.ANCHOR_ZIKIR_CARD)
        )

        HomeCardId.DAILY_VERSE -> DailyVerseBentoTile(
            onOpenKuranAtPage = onOpenKuranAtPage,
            modifier = modifier.coachMarkTarget(FeatureTourCatalog.ANCHOR_DAILY_VERSE)
        )

        HomeCardId.ESMAUL_HUSNA -> EsmaulHusnaBentoTile(
            onOpenEsmaulHusna = onOpenEsmaulHusna,
            modifier = modifier
        )

        HomeCardId.DAY_TIMELINE -> DayTimelineHomeCard(
            today = today,
            upcomingDays = upcomingDays,
            onOpenTimeline = onOpenDayTimeline,
            modifier = modifier
        )

        HomeCardId.MOSQUE_MODE -> QuickSilenceShortcutCard(
            onOpenMosqueTab = onOpenMosqueTab,
            modifier = modifier.coachMarkTarget(FeatureTourCatalog.ANCHOR_MOSQUE_CARD)
        )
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
    var isTempLocked by remember { mutableStateOf(SilenceController.isSilencedOrLocked(context)) }
    var hasActiveExitGeofence by remember { mutableStateOf(SilenceController.hasActiveExitGeofence(context)) }
    var isProcessing by remember { mutableStateOf(false) }
    var showDndDialog by remember { mutableStateOf(false) }
    var showBgLocationDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isTempLocked = SilenceController.isSilencedOrLocked(context)
        hasActiveExitGeofence = SilenceController.hasActiveExitGeofence(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isTempLocked = SilenceController.isSilencedOrLocked(context)
        hasActiveExitGeofence = SilenceController.hasActiveExitGeofence(context)
    }

    if (showDndDialog) {
        AlertDialog(
            onDismissRequest = { showDndDialog = false },
            title = { Text("Tam Sessiz İçin İzin Gerekli") },
            text = {
                Text(
                    "Rahatsız Etmeyin (DND) erişim izni olmadığı için telefon şimdilik titreşim moduna alındı. Tam sessiz için ayarlardan izin verebilirsiniz."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDndDialog = false
                        runCatching {
                            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        }
                    }
                ) {
                    Text("Ayarlara Git")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDndDialog = false }) {
                    Text("Tamam")
                }
            }
        )
    }

    if (showBgLocationDialog) {
        AlertDialog(
            onDismissRequest = { showBgLocationDialog = false },
            title = { Text("Arka Plan Konum İzni Gerekli") },
            text = {
                Text(
                    "Telefon sessize alındı. Konumdan ayrıldığınızda sesin otomatik açılabilmesi için Konum iznini 'Her zaman izin ver' olarak ayarlayın."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBgLocationDialog = false
                        onOpenMosqueTab()
                    }
                ) {
                    Text("Cami Modunu Aç")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showBgLocationDialog = false
                        runCatching {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", context.packageName, null)
                            ).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        }
                    }
                ) {
                    Text("Ayarlar")
                }
            }
        )
    }

    val containerColor by animateColorAsState(
        targetValue = if (isTempLocked) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        label = "mosque_card_bg"
    )

    BentoCardShell(
        onClick = onOpenMosqueTab,
        containerColor = containerColor,
        borderColor = if (isTempLocked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        contentDescriptionText = if (isTempLocked) {
            "Cami modu aktif, ayrılınca ses açılacak."
        } else {
            "Cami modu, bulunduğunuz konumdan ayrılana kadar sessize alın."
        },
        modifier = modifier.testTag("location_silence_panel")
    ) {
        BentoCardHeaderRow(
            icon = Icons.Outlined.Mosque,
            title = "Cami Modu",
            iconTint = if (isTempLocked) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            iconContainerColor = if (isTempLocked) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            titleColor = if (isTempLocked) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            trailing = {
                Surface(
                    shape = CircleShape,
                    color = if (isTempLocked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = if (isTempLocked) "Aktif" else "Hazır",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isTempLocked) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isTempLocked && hasActiveExitGeofence -> "Konum kilidi aktif"
                        isTempLocked -> "Sessiz mod aktif"
                        else -> "Cami sessizlik modu"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isTempLocked) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        isTempLocked && hasActiveExitGeofence -> "Ayrılınca ses otomatik açılacak"
                        isTempLocked -> "Manuel açın (arka plan konum izni yok)"
                        else -> "Buradan ayrılana kadar sessiz kalır"
                    },
                    style = MaterialTheme.typography.bodySmall,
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
                        scope.launch {
                            try {
                                val res = SilenceController.unmute(
                                    context = context,
                                    showStatusNotification = true
                                )
                                isTempLocked = SilenceController.isSilencedOrLocked(context)
                                hasActiveExitGeofence = SilenceController.hasActiveExitGeofence(context)
                                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                            } finally {
                                isProcessing = false
                            }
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
                        view.performExpressiveConfirm()
                        isProcessing = true
                        scope.launch {
                            try {
                                val result = SilenceController.silence(
                                    context = context,
                                    showStatusNotification = true
                                )
                                isTempLocked = SilenceController.isSilencedOrLocked(context)
                                hasActiveExitGeofence = SilenceController.hasActiveExitGeofence(context)
                                when {
                                    result.usedVibrateFallbackDueToMissingDnd -> showDndDialog = true
                                    result.missingBackgroundLocationPermission -> showBgLocationDialog = true
                                    else -> Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Toast.makeText(context, "Hata: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isProcessing = false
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
