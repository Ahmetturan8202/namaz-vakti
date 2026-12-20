package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTimeFilled
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.local.CoachMarkStep
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.FeatureTourEntry
import com.example.data.local.FeatureTourTargetScreen
import com.example.data.local.OnboardingPreferences
import com.example.data.local.OnboardingState
import com.example.data.update.UpdateInstaller
import com.example.data.update.UpdatePreferences
import com.example.data.update.UpdateRepository
import com.example.notification.ReligiousDayReminderManager
import com.example.ui.components.CoachMarkAnchorState
import com.example.ui.components.CoachMarkSpotlightOverlay
import com.example.ui.components.DiyanetDistrictPickerSheet
import com.example.ui.components.IslamicPatternBackground
import com.example.ui.components.LocalCoachMarkAnchors
import com.example.ui.components.OnboardingOverlay
import com.example.ui.components.PrayerNotificationPanelSheet
import com.example.ui.components.ReligiousDaysBottomSheet
import com.example.ui.components.SoundPickerSheet
import com.example.ui.components.TimeWheelPickerSheet
import com.example.ui.components.UpdateFlowHost
import com.example.ui.components.WhatsNewBottomSheet
import com.example.ui.components.WidgetQuickSilenceGuideDialog
import com.example.ui.components.coachMarkTarget
import com.example.ui.components.toCoachMarkStep
import com.example.ui.kuran.KuranActivity
import com.example.ui.theme.AppDimens
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressivePolygons
import com.example.ui.theme.LiquidGlassSurface
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorphPolygonShape
import com.example.ui.theme.expressivePressScale
import com.example.ui.theme.performExpressiveTick
import com.example.ui.theme.rememberMorph
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.viewmodel.PrayerViewModel
import com.example.viewmodel.ZikirmatikViewModel
import kotlinx.coroutines.launch
import java.util.concurrent.CancellationException

sealed interface WheelPickerTarget {
    data class PrayerOffset(val prayerName: String, val currentOffset: Int) : WheelPickerTarget
    data class SunriseAlarm(val currentMinutes: Int) : WheelPickerTarget
}

private data class NavTabItem(
    val label: String,
    val contentDescription: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MainScreen(
    viewModel: PrayerViewModel,
    openTesbihatNonce: Int = 0
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val zikirmatikViewModel: ZikirmatikViewModel = viewModel()

    val todayPrayer by viewModel.todayPrayer.collectAsState()
    val alarmSettings by viewModel.alarmSettings.collectAsState()
    val nextPrayerName by viewModel.nextPrayerName.collectAsState()
    val nextPrayerTime by viewModel.nextPrayerTime.collectAsState()
    val remainingSeconds by viewModel.remainingSeconds.collectAsState()
    val countdownProgress by viewModel.countdownProgress.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isIgnoringBattery by viewModel.isIgnoringBattery.collectAsState()

    val showDistrictPicker by viewModel.showDistrictPicker.collectAsState()
    val diyanetCities by viewModel.diyanetCities.collectAsState()
    val diyanetDistricts by viewModel.diyanetDistricts.collectAsState()
    val selectedDiyanetCity by viewModel.selectedDiyanetCity.collectAsState()
    val selectedDiyanetDistrict by viewModel.selectedDiyanetDistrict.collectAsState()
    val isDiyanetDataLoading by viewModel.isDiyanetDataLoading.collectAsState()
    val isOfflineData by viewModel.isOfflineData.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var zikirMode by remember { mutableStateOf(ZikirMode.ZIKIRMATIK) }
    var showSoundPicker by remember { mutableStateOf(false) }
    var soundPickerPrayerName by remember { mutableStateOf<String?>(null) }
    var showAllPrayersPanel by remember { mutableStateOf(false) }
    var wheelPickerTarget by remember { mutableStateOf<WheelPickerTarget?>(null) }
    var showReligiousDaysScreen by remember { mutableStateOf(false) }
    var showImsakiyeScreen by remember { mutableStateOf(false) }
    var showKazaScreen by remember { mutableStateOf(false) }
    var showEsmaulHusnaScreen by remember { mutableStateOf(false) }
    var esmaInitialSelectedNumber by remember { mutableStateOf<Int?>(null) }
    var showPrayerStatsScreen by remember { mutableStateOf(false) }
    var showReligiousDaysSheet by remember { mutableStateOf(false) }
    var religiousDayRemindersEnabled by remember {
        mutableStateOf(ReligiousDayReminderManager.isEnabled(context))
    }

    fun closeAllOverlays() {
        showReligiousDaysScreen = false
        showImsakiyeScreen = false
        showKazaScreen = false
        showEsmaulHusnaScreen = false
        esmaInitialSelectedNumber = null
        showPrayerStatsScreen = false
    }

    val hasAnyOverlayOpen = showReligiousDaysScreen ||
        showImsakiyeScreen ||
        showKazaScreen ||
        showEsmaulHusnaScreen ||
        showPrayerStatsScreen

    LaunchedEffect(openTesbihatNonce) {
        if (openTesbihatNonce > 0) {
            closeAllOverlays()
            selectedTab = 2
            zikirMode = ZikirMode.TESBIHAT
        }
    }

    var isBottomBarVisible by remember { mutableStateOf(true) }
    LaunchedEffect(selectedTab) {
        isBottomBarVisible = true
    }

    val floatingBarNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -12f) {
                    isBottomBarVisible = false
                } else if (available.y > 10f) {
                    isBottomBarVisible = true
                }
                return Offset.Zero
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            religiousDayRemindersEnabled = true
            ReligiousDayReminderManager.setEnabled(context, true)
        }
    }

    val startupPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val hasFineNow = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarseNow = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        viewModel.refreshLocation(hasFineNow || hasCoarseNow)
    }

    val scope = rememberCoroutineScope()
    val onboardingStore = remember(context) { OnboardingPreferences.get(context) }
    val onboardingState by onboardingStore.stateFlow.collectAsState(initial = OnboardingState())
    val coachMarkAnchors = remember { CoachMarkAnchorState() }

    var forceShowOnboarding by remember { mutableStateOf(false) }
    var justCompletedOnboarding by remember { mutableStateOf(false) }
    var startupPermissionsChecked by remember { mutableStateOf(false) }
    var whatsNewChecked by remember { mutableStateOf(false) }
    var whatsNewEntries by remember { mutableStateOf<List<FeatureTourEntry>>(emptyList()) }
    var whatsNewSubtitle by remember { mutableStateOf("Yeni eklenen özellikleri keşfedin") }
    var whatsNewFromUpgrade by remember { mutableStateOf(false) }
    var activeCoachMarkQueue by remember { mutableStateOf<List<CoachMarkStep>>(emptyList()) }
    var activeCoachMarkIndex by remember { mutableIntStateOf(0) }
    var homeTipsScheduled by remember { mutableStateOf(false) }
    var showWidgetGuideDialog by remember { mutableStateOf(false) }

    val showOnboardingOverlay = onboardingState.loaded && (!onboardingState.onboardingCompleted || forceShowOnboarding)
    val showWhatsNewSheet = whatsNewEntries.isNotEmpty() && !showOnboardingOverlay
    val currentCoachMarkStep = if (!showOnboardingOverlay && !showWhatsNewSheet && !showWidgetGuideDialog) {
        activeCoachMarkQueue.getOrNull(activeCoachMarkIndex)
    } else {
        null
    }

    LaunchedEffect(currentCoachMarkStep?.targetKey) {
        if (currentCoachMarkStep?.targetKey == FeatureTourCatalog.ANCHOR_NAV_KIBLE) {
            isBottomBarVisible = true
        }
    }

    // Açılış izin kontrolü: onboarding tamamlanmadan izin pencerelerini üst üste açma!
    LaunchedEffect(onboardingState.loaded, onboardingState.onboardingCompleted) {
        if (!onboardingState.loaded || !onboardingState.onboardingCompleted || startupPermissionsChecked) {
            return@LaunchedEffect
        }
        startupPermissionsChecked = true

        val permissionsToRequest = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            permissionsToRequest.add(Manifest.permission.ACCESS_FINE_LOCATION)
            permissionsToRequest.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        if (permissionsToRequest.isNotEmpty()) {
            startupPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            viewModel.refreshLocation(true)
        }
    }

    // Güncelleme kontrolü (ilk kurulum/onboarding'den bağımsız çalışabilir)
    LaunchedEffect(Unit) {
        if (UpdateRepository.isUpdaterConfigured() &&
            UpdatePreferences.isAutoCheckEnabled(context) &&
            UpdatePreferences.shouldRunDailyAutoCheck(context)
        ) {
            UpdatePreferences.markDailyAutoCheckRan(context)
            val respectWifi = UpdatePreferences.isWifiOnlyEnabled(context)
            val found = UpdateRepository.checkForUpdate(
                context = context,
                respectWifiConstraint = respectWifi
            )
            if (found != null) {
                UpdateInstaller.showAvailableDialog(found)
            }
        }
    }

    // Sürüm yükseltmesinde "Yenilikler" rehberini aç (ilk kurulumda gösterilmez)
    LaunchedEffect(onboardingState.loaded, onboardingState.onboardingCompleted, onboardingState.lastSeenVersionCode, justCompletedOnboarding) {
        if (!onboardingState.loaded || !onboardingState.onboardingCompleted || whatsNewChecked || justCompletedOnboarding) {
            return@LaunchedEffect
        }
        whatsNewChecked = true

        val currentVersion = BuildConfig.VERSION_CODE
        val lastSeen = onboardingState.lastSeenVersionCode
        if (lastSeen <= 0) {
            onboardingStore.setLastSeenVersionCode(currentVersion)
            return@LaunchedEffect
        }
        val upgradeEntries = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = lastSeen,
            currentVersionCode = currentVersion,
            isFreshInstall = false
        )
        if (upgradeEntries.isNotEmpty()) {
            whatsNewSubtitle = "Son güncelleme ile gelen yenilikler"
            whatsNewFromUpgrade = true
            whatsNewEntries = upgradeEntries
        } else if (lastSeen < currentVersion) {
            onboardingStore.setLastSeenVersionCode(currentVersion)
        }
    }

    // İlk açılış (veya tekrar tanıtım) sonrasında ana ekranda tek seferlik sıralı ipuçları
    LaunchedEffect(onboardingState.loaded, onboardingState.onboardingCompleted, showOnboardingOverlay, showWhatsNewSheet, selectedTab, hasAnyOverlayOpen) {
        if (!onboardingState.loaded || !onboardingState.onboardingCompleted || showOnboardingOverlay || showWhatsNewSheet) {
            return@LaunchedEffect
        }
        if (homeTipsScheduled || selectedTab != 0 || hasAnyOverlayOpen || activeCoachMarkQueue.isNotEmpty()) {
            return@LaunchedEffect
        }
        val unseen = FeatureTourCatalog.unseenHomeCoachMarks(onboardingState.seenCoachMarkIds)
        if (unseen.isNotEmpty()) {
            homeTipsScheduled = true
            activeCoachMarkQueue = unseen
            activeCoachMarkIndex = 0
        }
    }

    fun dismissAllCoachMarks() {
        val idsToMark = activeCoachMarkQueue
            .map { it.id }
            .filter { !it.startsWith("feature_try_") }
        activeCoachMarkQueue = emptyList()
        activeCoachMarkIndex = 0
        if (idsToMark.isNotEmpty()) {
            scope.launch {
                onboardingStore.markCoachMarksSeen(idsToMark)
            }
        }
    }

    fun advanceCoachMark() {
        val current = activeCoachMarkQueue.getOrNull(activeCoachMarkIndex)
        if (current != null && !current.id.startsWith("feature_try_")) {
            scope.launch {
                onboardingStore.markCoachMarkSeen(current.id)
            }
        }
        if (activeCoachMarkIndex + 1 < activeCoachMarkQueue.size) {
            activeCoachMarkIndex += 1
        } else {
            activeCoachMarkQueue = emptyList()
            activeCoachMarkIndex = 0
        }
    }

    fun launchFeatureGuide(entry: FeatureTourEntry) {
        val wasUpgrade = whatsNewFromUpgrade
        whatsNewEntries = emptyList()
        whatsNewFromUpgrade = false
        if (wasUpgrade) {
            scope.launch {
                onboardingStore.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
            }
        }

        when (entry.targetScreen) {
            FeatureTourTargetScreen.HOME -> {
                closeAllOverlays()
                selectedTab = 0
                isBottomBarVisible = true
                activeCoachMarkQueue = listOf(entry.toCoachMarkStep())
                activeCoachMarkIndex = 0
            }
            FeatureTourTargetScreen.QIBLA -> {
                closeAllOverlays()
                selectedTab = 1
                isBottomBarVisible = true
                activeCoachMarkQueue = listOf(entry.toCoachMarkStep())
                activeCoachMarkIndex = 0
            }
            FeatureTourTargetScreen.ZIKIR -> {
                closeAllOverlays()
                selectedTab = 2
                zikirMode = ZikirMode.ZIKIRMATIK
                isBottomBarVisible = true
                activeCoachMarkQueue = listOf(entry.toCoachMarkStep())
                activeCoachMarkIndex = 0
            }
            FeatureTourTargetScreen.TESBIHAT -> {
                closeAllOverlays()
                selectedTab = 2
                zikirMode = ZikirMode.TESBIHAT
                isBottomBarVisible = true
            }
            FeatureTourTargetScreen.MOSQUE -> {
                closeAllOverlays()
                selectedTab = 3
                isBottomBarVisible = true
                activeCoachMarkQueue = listOf(entry.toCoachMarkStep())
                activeCoachMarkIndex = 0
            }
            FeatureTourTargetScreen.RELIGIOUS_DAYS -> {
                closeAllOverlays()
                showReligiousDaysScreen = true
                activeCoachMarkQueue = listOf(entry.toCoachMarkStep())
                activeCoachMarkIndex = 0
            }
            FeatureTourTargetScreen.IMSAKIYE -> {
                closeAllOverlays()
                showImsakiyeScreen = true
            }
            FeatureTourTargetScreen.KAZA_NAMAZI -> {
                closeAllOverlays()
                showKazaScreen = true
            }
            FeatureTourTargetScreen.ESMAUL_HUSNA -> {
                closeAllOverlays()
                esmaInitialSelectedNumber = null
                showEsmaulHusnaScreen = true
            }
            FeatureTourTargetScreen.PRAYER_STATS -> {
                closeAllOverlays()
                showPrayerStatsScreen = true
            }
            FeatureTourTargetScreen.WIDGET_GUIDE -> {
                showWidgetGuideDialog = true
            }
            FeatureTourTargetScreen.SETTINGS -> {
                closeAllOverlays()
                selectedTab = 4
                isBottomBarVisible = true
                activeCoachMarkQueue = listOf(entry.toCoachMarkStep())
                activeCoachMarkIndex = 0
            }
        }
    }

    // Predictive Back for secondary screens / non-home tabs
    var backSwipeProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = showKazaScreen) { progress ->
        try {
            progress.collect { backEvent ->
                backSwipeProgress = backEvent.progress
            }
            backSwipeProgress = 0f
            showKazaScreen = false
        } catch (_: CancellationException) {
            backSwipeProgress = 0f
        }
    }

    PredictiveBackHandler(enabled = showEsmaulHusnaScreen && !showKazaScreen) { progress ->
        try {
            progress.collect { backEvent ->
                backSwipeProgress = backEvent.progress
            }
            backSwipeProgress = 0f
            showEsmaulHusnaScreen = false
            esmaInitialSelectedNumber = null
        } catch (_: CancellationException) {
            backSwipeProgress = 0f
        }
    }

    PredictiveBackHandler(enabled = showPrayerStatsScreen && !showKazaScreen && !showEsmaulHusnaScreen) { progress ->
        try {
            progress.collect { backEvent ->
                backSwipeProgress = backEvent.progress
            }
            backSwipeProgress = 0f
            showPrayerStatsScreen = false
        } catch (_: CancellationException) {
            backSwipeProgress = 0f
        }
    }

    PredictiveBackHandler(enabled = showImsakiyeScreen && !showKazaScreen && !showEsmaulHusnaScreen && !showPrayerStatsScreen) { progress ->
        try {
            progress.collect { backEvent ->
                backSwipeProgress = backEvent.progress
            }
            backSwipeProgress = 0f
            showImsakiyeScreen = false
        } catch (_: CancellationException) {
            backSwipeProgress = 0f
        }
    }

    PredictiveBackHandler(enabled = showReligiousDaysScreen && !showImsakiyeScreen && !showKazaScreen && !showEsmaulHusnaScreen && !showPrayerStatsScreen) { progress ->
        try {
            progress.collect { backEvent ->
                backSwipeProgress = backEvent.progress
            }
            backSwipeProgress = 0f
            showReligiousDaysScreen = false
        } catch (_: CancellationException) {
            backSwipeProgress = 0f
        }
    }

    PredictiveBackHandler(enabled = selectedTab != 0 && !hasAnyOverlayOpen) { progress ->
        try {
            progress.collect { backEvent ->
                backSwipeProgress = backEvent.progress
            }
            backSwipeProgress = 0f
            selectedTab = 0
        } catch (_: CancellationException) {
            backSwipeProgress = 0f
        }
    }

    val navItems = remember {
        listOf(
            NavTabItem("Vakitler", "Namaz vakitleri sekmesi", Icons.Filled.AccessTimeFilled, Icons.Outlined.AccessTime, "nav_tab_vakitler"),
            NavTabItem("Kıble", "Kıble pusulası sekmesi", Icons.Filled.Explore, Icons.Outlined.Explore, "nav_tab_kible"),
            NavTabItem("Zikir", "Zikirmatik sekmesi", Icons.Filled.TouchApp, Icons.Outlined.TouchApp, "nav_tab_zikir"),
            NavTabItem("Cami", "Cami modu sekmesi", Icons.Filled.Mosque, Icons.Outlined.Mosque, "nav_tab_cami"),
            NavTabItem("Ayarlar", "Ayarlar sekmesi", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_tab_ayarlar")
        )
    }

    CompositionLocalProvider(LocalCoachMarkAnchors provides coachMarkAnchors) {
    IslamicPatternBackground {
        SharedTransitionLayout {
            AnimatedContent(
                targetState = when {
                    showKazaScreen -> "KAZA"
                    showEsmaulHusnaScreen -> "ESMAUL_HUSNA"
                    showPrayerStatsScreen -> "PRAYER_STATS"
                    showImsakiyeScreen -> "IMSAKIYE"
                    showReligiousDaysScreen -> "RELIGIOUS_DAYS"
                    else -> "MAIN"
                },
                transitionSpec = {
                    if (targetState != "MAIN") {
                        (scaleIn(
                            initialScale = if (reducedMotion) 1f else 0.92f,
                            animationSpec = ExpressiveMotion.defaultSpring(reducedMotion)
                        ) + fadeIn(ExpressiveMotion.defaultSpring(reducedMotion))) togetherWith
                            fadeOut(ExpressiveMotion.snappySpring(reducedMotion))
                    } else {
                        fadeIn(ExpressiveMotion.defaultSpring(reducedMotion)) togetherWith
                            (scaleOut(
                                targetScale = if (reducedMotion) 1f else 0.94f,
                                animationSpec = ExpressiveMotion.snappySpring(reducedMotion)
                            ) + fadeOut(ExpressiveMotion.snappySpring(reducedMotion)))
                    }
                },
                label = "religious_days_screen_transition"
            ) { screenKey ->
                if (screenKey == "KAZA") {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1f - (backSwipeProgress * 0.08f)
                                scaleX = scale
                                scaleY = scale
                                translationX = backSwipeProgress * 64f
                            }
                    ) {
                        KazaNamaziScreen(
                            onNavigateBack = { showKazaScreen = false }
                        )
                    }
                } else if (screenKey == "ESMAUL_HUSNA") {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1f - (backSwipeProgress * 0.08f)
                                scaleX = scale
                                scaleY = scale
                                translationX = backSwipeProgress * 64f
                            }
                    ) {
                        EsmaulHusnaScreen(
                            initialSelectedNumber = esmaInitialSelectedNumber,
                            onNavigateBack = {
                                showEsmaulHusnaScreen = false
                                esmaInitialSelectedNumber = null
                            },
                            onStartDhikr = { item, target ->
                                zikirmatikViewModel.addCustomDhikr(
                                    title = item.turkish,
                                    target = target,
                                    arabicText = item.arabic,
                                    meaning = item.meaning
                                )
                                closeAllOverlays()
                                selectedTab = 2
                                zikirMode = ZikirMode.ZIKIRMATIK
                                isBottomBarVisible = true
                            }
                        )
                    }
                } else if (screenKey == "PRAYER_STATS") {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1f - (backSwipeProgress * 0.08f)
                                scaleX = scale
                                scaleY = scale
                                translationX = backSwipeProgress * 64f
                            }
                    ) {
                        PrayerStatsScreen(
                            onNavigateBack = { showPrayerStatsScreen = false }
                        )
                    }
                } else if (screenKey == "IMSAKIYE") {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1f - (backSwipeProgress * 0.08f)
                                scaleX = scale
                                scaleY = scale
                                translationX = backSwipeProgress * 64f
                            }
                    ) {
                        ImsakiyeScreen(
                            cityLabel = todayPrayer?.city?.ifBlank { null } ?: alarmSettings.selectedCity.ifBlank { "İstanbul" },
                            districtLabel = todayPrayer?.district?.ifBlank { null } ?: alarmSettings.selectedDistrict.ifBlank { "İstanbul" },
                            diyanetId = alarmSettings.selectedDiyanetId,
                            onNavigateBack = { showImsakiyeScreen = false }
                        )
                    }
                } else if (screenKey == "RELIGIOUS_DAYS") {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1f - (backSwipeProgress * 0.08f)
                                scaleX = scale
                                scaleY = scale
                                translationX = backSwipeProgress * 64f
                            }
                    ) {
                        ReligiousDaysScreen(
                            onNavigateBack = { showReligiousDaysScreen = false },
                            remindersEnabledOverride = religiousDayRemindersEnabled,
                            onRemindersChanged = { religiousDayRemindersEnabled = it }
                        )
                    }
                } else {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0)
                    ) { _ ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .nestedScroll(floatingBarNestedScroll)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (backSwipeProgress > 0f) {
                                    val s = 1f - (backSwipeProgress * 0.04f)
                                    scaleX = s
                                    scaleY = s
                                }
                            },
                        contentAlignment = Alignment.TopCenter
                    ) {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                fadeIn(ExpressiveMotion.defaultSpring(reducedMotion)) togetherWith
                                    fadeOut(ExpressiveMotion.snappySpring(reducedMotion))
                            },
                            label = "main_tab_transition"
                        ) { tab ->
                            when (tab) {
                                0 -> HomeScreen(
                                    today = todayPrayer,
                                    nextPrayerName = nextPrayerName,
                                    nextPrayerTime = nextPrayerTime,
                                    remainingSeconds = remainingSeconds,
                                    countdownProgress = countdownProgress,
                                    alarmSettings = alarmSettings,
                                    isLoading = isLoading,
                                    isOfflineData = isOfflineData,
                                    bottomContentPadding = AppDimens.FloatingBottomBarSpace,
                                    zikirmatikViewModel = zikirmatikViewModel,
                                    onRefreshLocation = {
                                        val hasFine = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.ACCESS_FINE_LOCATION
                                        ) == PackageManager.PERMISSION_GRANTED
                                        val hasCoarse = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.ACCESS_COARSE_LOCATION
                                        ) == PackageManager.PERMISSION_GRANTED
                                        viewModel.refreshLocation(hasFine || hasCoarse, forceRefresh = true)
                                    },
                                    onOpenDistrictPicker = { viewModel.openDistrictPicker() },
                                    onOpenReligiousDays = { showReligiousDaysSheet = true },
                                    onOpenKuran = {
                                        context.startActivity(Intent(context, KuranActivity::class.java))
                                    },
                                    onOpenKuranAtPage = { page ->
                                        context.startActivity(
                                            Intent(context, KuranActivity::class.java)
                                                .putExtra("EXTRA_START_PAGE", page)
                                        )
                                    },
                                    onOpenQiblaTab = { selectedTab = 1 },
                                    onOpenZikirTab = { selectedTab = 2 },
                                    onOpenMosqueTab = { selectedTab = 3 },
                                    onToggleNotification = { prayerName -> viewModel.togglePrayerNotification(prayerName) },
                                    onUpdatePrayerAlarmSettings = { prayerName, exact, days, early, offset ->
                                        viewModel.updatePrayerAlarmSettings(prayerName, exact, days, early, offset)
                                    },
                                    onUpdatePrayerMode = { prayerName, mode ->
                                        viewModel.setPrayerSoundMode(prayerName, mode)
                                    },
                                    onOpenSoundPickerForPrayer = { prayerName ->
                                        soundPickerPrayerName = prayerName
                                        showSoundPicker = true
                                    },
                                    onOpenAllPrayersPanel = {
                                        showAllPrayersPanel = true
                                    },
                                    onOpenImsakiye = {
                                        showImsakiyeScreen = true
                                    },
                                    onOpenKaza = {
                                        showKazaScreen = true
                                    },
                                    onOpenPrayerStats = {
                                        showPrayerStatsScreen = true
                                    },
                                    onOpenEsmaulHusna = { initialNumber ->
                                        esmaInitialSelectedNumber = initialNumber
                                        showEsmaulHusnaScreen = true
                                    },
                                    activeCoachMarkTargetKey = currentCoachMarkStep?.targetKey
                                )

                                1 -> QiblaScreen(
                                    onNavigateBack = { selectedTab = 0 }
                                )

                                2 -> ZikirmatikScreen(
                                    onNavigateBack = { selectedTab = 0 },
                                    viewModel = zikirmatikViewModel,
                                    activeMode = zikirMode,
                                    onModeChange = { zikirMode = it }
                                )

                                3 -> MosqueModeScreen(
                                    onNavigateBack = { selectedTab = 0 }
                                )

                                4 -> SettingsScreen(
                                    alarmSettings = alarmSettings,
                                    isIgnoringBattery = isIgnoringBattery,
                                    onOpenDistrictPicker = { viewModel.openDistrictPicker() },
                                    onOpenNotificationPanel = { showAllPrayersPanel = true },
                                    onOpenSoundPicker = {
                                        soundPickerPrayerName = null
                                        showSoundPicker = true
                                    },
                                    onOpenSunriseAlarmPicker = {
                                        wheelPickerTarget = WheelPickerTarget.SunriseAlarm(alarmSettings.aggressiveFajrMinutesBeforeSunrise)
                                    },
                                    onOpenMosqueMode = { selectedTab = 3 },
                                    onOpenReligiousDays = { showReligiousDaysScreen = true },
                                    onOpenKuran = {
                                        context.startActivity(Intent(context, KuranActivity::class.java))
                                    },
                                    onToggleAggressiveFajrAlarm = { viewModel.toggleAggressiveFajrAlarm() },
                                    onToggleForeground = { viewModel.toggleForegroundService() },
                                    onRequestBattery = { viewModel.requestIgnoreBatteryOptimization(context) },
                                    onTestAlarm = { viewModel.testAggressiveAlarm(context) },
                                    onTestNotification = { viewModel.testStandardNotification(context) },
                                    religiousDayRemindersEnabled = religiousDayRemindersEnabled,
                                    onToggleReligiousDayReminders = { enabled ->
                                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS
                                            ) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            religiousDayRemindersEnabled = enabled
                                            ReligiousDayReminderManager.setEnabled(context, enabled)
                                        }
                                    },
                                    onUpdateFound = { info -> UpdateInstaller.showAvailableDialog(info) },
                                    onReplayOnboarding = {
                                        activeCoachMarkQueue = emptyList()
                                        activeCoachMarkIndex = 0
                                        homeTipsScheduled = false
                                        forceShowOnboarding = true
                                        selectedTab = 0
                                        closeAllOverlays()
                                        scope.launch {
                                            onboardingStore.resetCoachMarks()
                                        }
                                    },
                                    onOpenWhatsNew = {
                                        whatsNewSubtitle = "Tüm özellikler ve güncellemeler"
                                        whatsNewFromUpgrade = false
                                        whatsNewEntries = FeatureTourCatalog.allEntriesNewestFirst()
                                    },
                                    onOpenImsakiye = {
                                        showImsakiyeScreen = true
                                    },
                                    onOpenKaza = {
                                        showKazaScreen = true
                                    },
                                    onOpenPrayerStats = {
                                        showPrayerStatsScreen = true
                                    },
                                    onOpenEsmaulHusna = {
                                        esmaInitialSelectedNumber = null
                                        showEsmaulHusnaScreen = true
                                    },
                                    activeCoachMarkTargetKey = currentCoachMarkStep?.targetKey
                                )
                            }
                        }
                    }

                    // Floating Detached Liquid Glass Bottom Navigation Bar
                    AnimatedVisibility(
                        visible = isBottomBarVisible,
                        enter = slideInVertically(ExpressiveMotion.defaultSpring(reducedMotion)) { it } +
                            fadeIn(ExpressiveMotion.defaultSpring(reducedMotion)),
                        exit = slideOutVertically(ExpressiveMotion.snappySpring(reducedMotion)) { it } +
                            fadeOut(ExpressiveMotion.snappySpring(reducedMotion)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .widthIn(max = 540.dp)
                    ) {
                        FloatingGlassNavBar(
                            items = navItems,
                            selectedIndex = selectedTab,
                            onSelectTab = { index -> selectedTab = index }
                        )
                    }
                }
                    }
                }
            }
        }
    }

    if (showOnboardingOverlay) {
        OnboardingOverlay(
            onFinished = { locationGranted ->
                val wasReplay = forceShowOnboarding
                justCompletedOnboarding = true
                forceShowOnboarding = false
                startupPermissionsChecked = true
                homeTipsScheduled = false
                selectedTab = 0
                closeAllOverlays()
                scope.launch {
                    if (wasReplay) {
                        onboardingStore.resetCoachMarks()
                    }
                    onboardingStore.completeOnboarding(BuildConfig.VERSION_CODE)
                }
                viewModel.refreshLocation(locationGranted)
            },
            onOpenDistrictPicker = {
                viewModel.openDistrictPicker()
            }
        )
    }

    currentCoachMarkStep?.let { step ->
        CoachMarkSpotlightOverlay(
            step = step,
            stepIndex = activeCoachMarkIndex,
            totalSteps = activeCoachMarkQueue.size,
            targetBounds = coachMarkAnchors.get(step.targetKey),
            onNext = { advanceCoachMark() },
            onDismissAll = { dismissAllCoachMarks() }
        )
    }
    }

    if (showReligiousDaysSheet) {
        ReligiousDaysBottomSheet(
            onDismiss = { showReligiousDaysSheet = false },
            onOpenFullScreen = {
                showReligiousDaysSheet = false
                showReligiousDaysScreen = true
            },
            remindersEnabledOverride = religiousDayRemindersEnabled,
            onRemindersChanged = { religiousDayRemindersEnabled = it }
        )
    }

    if (showAllPrayersPanel) {
        PrayerNotificationPanelSheet(
            alarmSettings = alarmSettings,
            todayPrayer = todayPrayer,
            onUpdatePrayerMode = { prayerName, mode ->
                viewModel.setPrayerSoundMode(prayerName, mode)
            },
            onOpenPrayerSoundPicker = { prayerName, _, _ ->
                soundPickerPrayerName = prayerName
                showSoundPicker = true
            },
            onTogglePrayerEnabled = { prayerName, enabled ->
                viewModel.togglePrayerEnabled(prayerName, enabled)
            },
            onSetAllModes = { mode ->
                viewModel.setAllPrayersMode(mode)
            },
            onTestPrayer = { prayerName ->
                viewModel.testPrayerNotification(context, prayerName)
            },
            onDismiss = { showAllPrayersPanel = false }
        )
    }

    if (showSoundPicker) {
        val targetPrayer = soundPickerPrayerName
        val currentUri = if (targetPrayer != null) alarmSettings.getSoundUriForPrayer(targetPrayer) else alarmSettings.selectedSoundUri
        val currentTitle = if (targetPrayer != null) alarmSettings.getSoundTitleForPrayer(targetPrayer) else alarmSettings.selectedSoundTitle
        val currentSoundMode = if (targetPrayer != null) alarmSettings.getModeForPrayer(targetPrayer) else "SOUND"
        SoundPickerSheet(
            prayerName = targetPrayer,
            currentSelectedUri = currentUri,
            currentSelectedTitle = currentTitle,
            currentMode = currentSoundMode,
            onModeSelected = if (targetPrayer != null) {
                { mode -> viewModel.setPrayerSoundMode(targetPrayer, mode) }
            } else {
                { mode -> viewModel.setAllPrayersMode(mode) }
            },
            onSoundSelected = { uri, title ->
                if (targetPrayer != null) {
                    viewModel.setPrayerSound(targetPrayer, uri, title)
                } else {
                    viewModel.setSelectedSound(uri, title)
                }
                showSoundPicker = false
                soundPickerPrayerName = null
            },
            onDismiss = {
                showSoundPicker = false
                soundPickerPrayerName = null
            }
        )
    }

    if (showDistrictPicker) {
        DiyanetDistrictPickerSheet(
            cities = diyanetCities,
            districts = diyanetDistricts,
            selectedCity = selectedDiyanetCity,
            selectedDistrict = selectedDiyanetDistrict,
            isLoading = isDiyanetDataLoading,
            onCitySelected = { city -> viewModel.selectDiyanetCity(city) },
            onDistrictSelected = { city, district -> viewModel.selectDiyanetDistrict(city, district) },
            onDismiss = { viewModel.closeDistrictPicker() }
        )
    }

    wheelPickerTarget?.let { target ->
        when (target) {
            is WheelPickerTarget.PrayerOffset -> {
                TimeWheelPickerSheet(
                    title = "${target.prayerName} Bildirim Zamanı",
                    subtitle = "Vakitten kaç saat ve dakika önce bildirim gelsin?",
                    initialTotalMinutes = target.currentOffset,
                    isSunriseAlarm = false,
                    onConfirm = { minutes ->
                        viewModel.setPrayerOffsetMinutes(target.prayerName, minutes)
                        wheelPickerTarget = null
                    },
                    onDismiss = { wheelPickerTarget = null }
                )
            }

            is WheelPickerTarget.SunriseAlarm -> {
                TimeWheelPickerSheet(
                    title = "Sabah Namazı (Güneş) Alarmı",
                    subtitle = "Güneşin doğuşundan kaç saat ve dakika önce çalsın?",
                    initialTotalMinutes = target.currentMinutes,
                    isSunriseAlarm = true,
                    onConfirm = { minutes ->
                        viewModel.setAggressiveFajrMinutes(minutes)
                        wheelPickerTarget = null
                    },
                    onDismiss = { wheelPickerTarget = null }
                )
            }
        }
    }

    if (showWhatsNewSheet) {
        WhatsNewBottomSheet(
            entries = whatsNewEntries,
            subtitle = whatsNewSubtitle,
            onTryFeature = { entry -> launchFeatureGuide(entry) },
            onDismiss = {
                val wasUpgrade = whatsNewFromUpgrade
                whatsNewEntries = emptyList()
                whatsNewFromUpgrade = false
                if (wasUpgrade) {
                    scope.launch {
                        onboardingStore.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    }
                }
            }
        )
    }

    if (showWidgetGuideDialog) {
        WidgetQuickSilenceGuideDialog(
            onShowMosqueCard = {
                showWidgetGuideDialog = false
                closeAllOverlays()
                selectedTab = 0
                isBottomBarVisible = true
                activeCoachMarkQueue = listOf(
                    CoachMarkStep(
                        id = "feature_try_widget_mosque_card",
                        targetKey = FeatureTourCatalog.ANCHOR_MOSQUE_CARD,
                        title = "Hızlı Sessize Alma",
                        message = "Cami Modu kartından tek dokunuşla sessize alabilir; aynı işlemi ana ekran widget'ıyla da yapabilirsiniz."
                    )
                )
                activeCoachMarkIndex = 0
            },
            onDismiss = { showWidgetGuideDialog = false }
        )
    }

    UpdateFlowHost()
}

@Composable
private fun FloatingGlassNavBar(
    items: List<NavTabItem>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit
) {
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val morph = rememberMorph(ExpressivePolygons.Circle, ExpressivePolygons.Scallop)

    LiquidGlassSurface(
        shape = CircleShape,
        shadowElevation = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bottom_nav_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = selectedIndex == index
                val interactionSource = remember { MutableInteractionSource() }
                val morphProgress by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
                    label = "nav_morph_$index"
                )
                val iconBadgeShape = remember(morph, morphProgress) {
                    MorphPolygonShape(morph, morphProgress)
                }

                Row(
                    modifier = Modifier
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .expressivePressScale(interactionSource, pressedScale = 0.94f)
                        .animateContentSize(ExpressiveMotion.defaultSpring(reducedMotion))
                        .clip(CircleShape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                view.performExpressiveTick()
                                onSelectTab(index)
                            }
                        )
                        .padding(
                            horizontal = if (isSelected) 14.dp else 12.dp,
                            vertical = 8.dp
                        )
                        .coachMarkTarget(item.testTag)
                        .testTag(item.testTag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) 28.dp else 24.dp)
                            .clip(iconBadgeShape)
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    Color.Transparent
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.contentDescription,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    if (isSelected) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
