package com.example.ui.components

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.alarm.AlarmFullScreenHelper
import com.example.geofence.MosqueGeofenceManager
import com.example.ui.theme.AppDimens
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressivePolygons
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.RoundedPolygonShape
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import kotlinx.coroutines.launch

private const val ONBOARDING_PAGE_COUNT = 5

@Composable
fun OnboardingOverlay(
    onFinished: (locationGranted: Boolean) -> Unit,
    onOpenDistrictPicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGE_COUNT })

    var locationGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    var notificationGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var exactAlarmGranted by remember { mutableStateOf(hasExactAlarmPermission(context)) }
    var fullScreenIntentGranted by remember { mutableStateOf(AlarmFullScreenHelper.canUseFullScreenIntent(context)) }
    var overlayPermissionGranted by remember { mutableStateOf(AlarmFullScreenHelper.canDrawOverlays(context)) }
    var dndGranted by remember { mutableStateOf(MosqueGeofenceManager.hasNotificationPolicyAccess(context)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        locationGranted = hasLocationPermission(context)
        notificationGranted = hasNotificationPermission(context)
        exactAlarmGranted = hasExactAlarmPermission(context)
        fullScreenIntentGranted = AlarmFullScreenHelper.canUseFullScreenIntent(context)
        overlayPermissionGranted = AlarmFullScreenHelper.canDrawOverlays(context)
        dndGranted = MosqueGeofenceManager.hasNotificationPolicyAccess(context)
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        locationGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasLocationPermission(context)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationGranted = granted || hasNotificationPermission(context)
    }

    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch {
            if (reducedMotion) {
                pagerState.scrollToPage(pagerState.currentPage - 1)
            } else {
                pagerState.animateScrollToPage(pagerState.currentPage - 1)
            }
        }
    }

    // Son sayfadayken sistem geri tuşuna basılırsa çıkmasın, tanıtımı atlamasın — sessizce tüket
    BackHandler(enabled = pagerState.currentPage == 0) {
        onFinished(locationGranted)
    }

    fun goToPage(target: Int) {
        scope.launch {
            if (reducedMotion) {
                pagerState.scrollToPage(target)
            } else {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    IslamicPatternBackground(
        modifier = modifier
            .fillMaxSize()
            .testTag("onboarding_overlay_root")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Üst satır: sayfa sayacı + Atla
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / $ONBOARDING_PAGE_COUNT",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    TextButton(
                        onClick = {
                            view.performExpressiveTick()
                            onFinished(locationGranted)
                        },
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("onboarding_skip_button")
                    ) {
                        Text(
                            text = "Atla",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }

                // 5 sayfalık kaydırmalı tanıtım
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("onboarding_pager")
                ) { page ->
                    val isCurrentPage = pagerState.currentPage == page
                    val contentScale by animateFloatAsState(
                        targetValue = if (isCurrentPage || reducedMotion) 1f else 0.94f,
                        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
                        label = "onboarding_page_scale_$page"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = contentScale
                                scaleY = contentScale
                            }
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = AppDimens.SpaceXS, vertical = AppDimens.SpaceSM),
                        contentAlignment = Alignment.Center
                    ) {
                        when (page) {
                            0 -> OnboardingPageContent(
                                polygon = ExpressivePolygons.Sunny,
                                accentColor = MaterialTheme.colorScheme.primaryContainer,
                                iconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                icon = Icons.Outlined.LocationOn,
                                title = "Hoş Geldiniz",
                                description = "Diyanet uyumlu namaz vakitleri için konum izni verin veya il ve ilçenizi manuel seçin.",
                                testTag = "onboarding_page_0",
                                customBadge = {
                                    AppLogo(
                                        size = 96.dp,
                                        shape = RoundedCornerShape(AppDimens.CardRadius)
                                    )
                                }
                            ) {
                                PermissionActionCard(
                                    granted = locationGranted,
                                    grantedText = "Konum izni verildi",
                                    buttonLabel = "Konum İzni Ver",
                                    icon = Icons.Outlined.LocationOn,
                                    helperText = "Bulunduğunuz ilçenin vakitleri otomatik alınır.",
                                    onClick = {
                                        view.performExpressiveTick()
                                        locationLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                    testTag = "onboarding_location_permission_button"
                                )
                                OutlinedButton(
                                    onClick = {
                                        view.performExpressiveTick()
                                        onOpenDistrictPicker()
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = AppDimens.MinTouchTarget)
                                        .testTag("onboarding_pick_district_button")
                                ) {
                                    Text("İl / İlçe Seç")
                                }
                            }

                            1 -> OnboardingPageContent(
                                polygon = ExpressivePolygons.Scallop,
                                accentColor = MaterialTheme.colorScheme.secondaryContainer,
                                iconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                icon = Icons.Outlined.NotificationsActive,
                                title = "Bildirim ve Ezan Sesleri",
                                description = "Her vakit için ayrı sesli, titreşimli veya sessiz bildirim ayarlayabilir, makam seçebilirsiniz.",
                                testTag = "onboarding_page_1"
                            ) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    PermissionActionCard(
                                        granted = notificationGranted,
                                        grantedText = "Bildirim izni açık",
                                        buttonLabel = "Bildirim İzni Ver",
                                        icon = Icons.Outlined.NotificationsActive,
                                        helperText = "Vakit hatırlatıcılarını zamanında alabilmek için gereklidir.",
                                        onClick = {
                                            view.performExpressiveTick()
                                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        },
                                        testTag = "onboarding_notification_permission_button"
                                    )
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    PermissionActionCard(
                                        granted = exactAlarmGranted,
                                        grantedText = "Tam zamanlı alarm açık",
                                        buttonLabel = "Tam Zamanlı Alarm İzni",
                                        icon = Icons.Outlined.Alarm,
                                        helperText = "Ezan ve sabah alarmının saniyesinde çalmasını sağlar.",
                                        onClick = {
                                            view.performExpressiveTick()
                                            openExactAlarmSettings(context)
                                        },
                                        testTag = "onboarding_exact_alarm_permission_button"
                                    )
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    PermissionActionCard(
                                        granted = fullScreenIntentGranted,
                                        grantedText = "Tam ekran alarm izni açık",
                                        buttonLabel = "İzin ver",
                                        icon = Icons.Outlined.Alarm,
                                        helperText = "Alarm çaldığında ekranın kilit ekranı üzerinde otomatik açılması için gereklidir.",
                                        onClick = {
                                            view.performExpressiveTick()
                                            AlarmFullScreenHelper.openFullScreenIntentSettings(context)
                                        },
                                        testTag = "onboarding_fullscreen_intent_permission_button"
                                    )
                                }
                                PermissionActionCard(
                                    granted = overlayPermissionGranted,
                                    grantedText = "Diğer uygulamaların üzerinde gösterme açık",
                                    buttonLabel = "Üzerinde Gösterme İzni",
                                    icon = Icons.Outlined.Alarm,
                                    helperText = "Alarm çaldığında arka plandan alarm ekranının doğrudan açılmasını sağlar.",
                                    onClick = {
                                        view.performExpressiveTick()
                                        AlarmFullScreenHelper.openOverlayPermissionSettings(context)
                                    },
                                    testTag = "onboarding_overlay_permission_button"
                                )
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                    FeatureHighlightPill(
                                        icon = Icons.Outlined.Alarm,
                                        text = "Her vakit için ayrı bildirim ve ses ayarı hazır"
                                    )
                                }
                            }

                            2 -> OnboardingPageContent(
                                polygon = ExpressivePolygons.Clover,
                                accentColor = MaterialTheme.colorScheme.tertiaryContainer,
                                iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                icon = Icons.Outlined.DashboardCustomize,
                                title = "Yaşayan Ana Ekran Kartları",
                                description = "Namaz takibi yapın, zikir kartına dokunarak sayın, günün ayetini okuyun ve kartların sırasını düzenleyin.",
                                testTag = "onboarding_page_2"
                            ) {
                                FeatureHighlightPill(
                                    icon = Icons.Outlined.CheckCircle,
                                    text = "Namaz takibi ile günlük serinizi izleyin"
                                )
                                FeatureHighlightPill(
                                    icon = Icons.Outlined.TouchApp,
                                    text = "Zikir kartına dokunarak doğrudan +1 sayın"
                                )
                                FeatureHighlightPill(
                                    icon = Icons.Outlined.AutoAwesome,
                                    text = "Günün ayeti ve '...' menüsünden kart düzenleme"
                                )
                            }

                            3 -> OnboardingPageContent(
                                polygon = ExpressivePolygons.Squircle,
                                accentColor = MaterialTheme.colorScheme.primaryContainer,
                                iconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                icon = Icons.Outlined.Mosque,
                                title = "Cami Modu ve Widget'lar",
                                description = "Camide telefonunuzu otomatik veya ana ekran widget'ıyla tek dokunuşta sessize alın.",
                                testTag = "onboarding_page_3"
                            ) {
                                PermissionActionCard(
                                    granted = dndGranted,
                                    grantedText = "Rahatsız Etmeyin erişimi açık",
                                    buttonLabel = "Rahatsız Etmeyin İzni Ver",
                                    icon = Icons.Outlined.DoNotDisturbOn,
                                    helperText = "Tam sessiz moda geçebilmek için önerilir. İsteğe bağlıdır, daha sonra Ayarlar'dan da açabilirsiniz.",
                                    onClick = {
                                        view.performExpressiveTick()
                                        openDndSettings(context)
                                    },
                                    testTag = "onboarding_dnd_permission_button"
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FeatureHighlightPill(
                                        icon = Icons.Outlined.Widgets,
                                        text = "Widget'tan tek dokunuşla sessize alma",
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!dndGranted) {
                                        TextButton(
                                            onClick = {
                                                view.performExpressiveTick()
                                                goToPage(4)
                                            },
                                            modifier = Modifier
                                                .heightIn(min = AppDimens.MinTouchTarget)
                                                .testTag("onboarding_dnd_later_button")
                                        ) {
                                            Text("Sonra")
                                        }
                                    }
                                }
                            }

                            else -> OnboardingPageContent(
                                polygon = ExpressivePolygons.Circle,
                                accentColor = MaterialTheme.colorScheme.secondaryContainer,
                                iconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                icon = Icons.AutoMirrored.Outlined.MenuBook,
                                title = "Kur'an ve Dini Günler",
                                description = "Mushaf ve metin modunda rahatça okuyun, sayfa çevirin ve dini günler için canlı geri sayımı takip edin.",
                                testTag = "onboarding_page_4"
                            ) {
                                FeatureHighlightPill(
                                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                                    text = "Mushaf ve metin görünümü, yer imi ve günlük hedef"
                                )
                                FeatureHighlightPill(
                                    icon = Icons.Outlined.CalendarMonth,
                                    text = "Kandil ve bayram geri sayımı, takvim ve hatırlatıcı"
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppDimens.SpaceSM))

                // Sayfa noktaları
                Row(
                    modifier = Modifier
                        .semantics {
                            contentDescription = "Sayfa ${pagerState.currentPage + 1} / $ONBOARDING_PAGE_COUNT"
                        }
                        .testTag("onboarding_page_dots"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(ONBOARDING_PAGE_COUNT) { index ->
                        val isActive = pagerState.currentPage == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (isActive) 28.dp else 8.dp,
                            animationSpec = ExpressiveMotion.snappySpring(reducedMotion),
                            label = "dot_w_$index"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            label = "dot_c_$index"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppDimens.SpaceMD))

                // Alt navigasyon butonları
                val isFirstPage = pagerState.currentPage == 0
                val isLastPage = pagerState.currentPage == ONBOARDING_PAGE_COUNT - 1

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isFirstPage) {
                        OutlinedButton(
                            onClick = {
                                view.performExpressiveTick()
                                goToPage(pagerState.currentPage - 1)
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            modifier = Modifier
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("onboarding_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Önceki sayfa",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Geri")
                        }
                    }

                    Button(
                        onClick = {
                            if (isLastPage) {
                                view.performExpressiveConfirm()
                                onFinished(locationGranted)
                            } else {
                                view.performExpressiveTick()
                                goToPage(pagerState.currentPage + 1)
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag(if (isLastPage) "onboarding_start_button" else "onboarding_next_button")
                    ) {
                        Text(
                            text = if (isLastPage) "Başla" else "İleri",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (!isLastPage) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPageContent(
    polygon: RoundedPolygon,
    accentColor: Color,
    iconColor: Color,
    icon: ImageVector,
    title: String,
    description: String,
    testTag: String,
    customBadge: (@Composable () -> Unit)? = null,
    extras: @Composable () -> Unit
) {
    val badgeShape = remember(polygon) { RoundedPolygonShape(polygon) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppDimens.SpaceSM)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
    ) {
        if (customBadge != null) {
            customBadge()
        } else {
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .clip(badgeShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(62.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = AppDimens.SpaceXS)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppDimens.SpaceXS),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            extras()
        }
    }
}

@Composable
private fun PermissionActionCard(
    granted: Boolean,
    grantedText: String,
    buttonLabel: String,
    icon: ImageVector,
    helperText: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = if (granted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                Icon(
                    imageVector = if (granted) Icons.Outlined.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (granted) grantedText else helperText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (granted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!granted) {
                Button(
                    onClick = onClick,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag(testTag)
                ) {
                    Text(buttonLabel)
                }
            }
        }
    }
}

@Composable
private fun FeatureHighlightPill(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.ControlRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

internal fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

internal fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

internal fun hasExactAlarmPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        alarmManager?.canScheduleExactAlarms() ?: true
    } else {
        true
    }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        .apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                )
            }
        }
    }
}

private fun openDndSettings(context: Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}
