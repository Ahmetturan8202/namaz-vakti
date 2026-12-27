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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTimeFilled
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.data.local.DiscoverTarget
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranReadingTracker
import com.example.service.QuranAudioController
import com.example.ui.components.QuranMiniPlayerBar
import com.example.ui.navigation.MainOverlayStack
import com.example.ui.navigation.OverlayRoute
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
    openTesbihatNonce: Int = 0,
    openQuranAudioNonce: Int = 0,
    openWeeklySummaryNonce: Int = 0
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val zikirmatikViewModel: ZikirmatikViewModel = viewModel()

    val todayPrayer by viewModel.todayPrayer.collectAsState()
    val upcomingDays by viewModel.upcomingDays.collectAsState()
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

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var zikirMode by remember { mutableStateOf(ZikirMode.ZIKIRMATIK) }
    var showSoundPicker by remember { mutableStateOf(false) }
    var soundPickerPrayerName by remember { mutableStateOf<String?>(null) }
    var showAllPrayersPanel by remember { mutableStateOf(false) }
    var wheelPickerTarget by remember { mutableStateOf<WheelPickerTarget?>(null) }
    var overlayStack by rememberSaveable(stateSaver = MainOverlayStack.Saver) {
        mutableStateOf(MainOverlayStack())
    }
    var esmaInitialSelectedNumber by remember { mutableStateOf<Int?>(null) }
    var audioInitialSurah by remember { mutableStateOf<Int?>(null) }
    var audioInitialAyah by remember { mutableStateOf<Int?>(null) }
    var showReligiousDaysSheet by remember { mutableStateOf(false) }
    var religiousDayRemindersEnabled by remember {
        mutableStateOf(ReligiousDayReminderManager.isEnabled(context))
    }
    val restoreRevision by com.example.data.backup.BackupManager.restoreRevision.collectAsState()
    LaunchedEffect(restoreRevision) {
        religiousDayRemindersEnabled = ReligiousDayReminderManager.isEnabled(context)
    }

    val audioState by QuranAudioController.state.collectAsState()

    fun pushOverlay(route: OverlayRoute) {
        overlayStack = overlayStack.push(route)
    }

    fun popOverlay() {
        val leaving = overlayStack.current
        if (leaving == OverlayRoute.ESMAUL_HUSNA) {
            esmaInitialSelectedNumber = null
        } else if (leaving == OverlayRoute.QURAN_AUDIO) {
            audioInitialSurah = null
            audioInitialAyah = null
        }
        overlayStack = overlayStack.pop()
    }

    fun closeAllOverlays() {
        esmaInitialSelectedNumber = null
        audioInitialSurah = null
        audioInitialAyah = null
        overlayStack = overlayStack.clear()
    }

    val hasAnyOverlayOpen = overlayStack.isNotEmpty

    LaunchedEffect(openTesbihatNonce) {
        if (openTesbihatNonce > 0) {
            closeAllOverlays()
            selectedTab = 2
            zikirMode = ZikirMode.TESBIHAT
        }
    }

    LaunchedEffect(openQuranAudioNonce) {
        if (openQuranAudioNonce > 0) {
            pushOverlay(OverlayRoute.QURAN_AUDIO)
        }
    }

    LaunchedEffect(openWeeklySummaryNonce) {
        if (openWeeklySummaryNonce > 0) {
            pushOverlay(OverlayRoute.WEEKLY_SUMMARY)
        }
    }

    LaunchedEffect(context, restoreRevision) {
        com.example.data.local.BadgeManager.syncAndEvaluate(context)
    }
    val badgeSnapshot by com.example.data.local.BadgeManager.snapshot.collectAsState()

    var isBottomBarVisible by remember { mutableStateOf(true) }
    val discoverListState = rememberLazyListState()
    LaunchedEffect(selectedTab, overlayStack.isEmpty) {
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
                pushOverlay(OverlayRoute.RELIGIOUS_DAYS)
                activeCoachMarkQueue = listOf(entry.toCoachMarkStep())
                activeCoachMarkIndex = 0
            }
            FeatureTourTargetScreen.IMSAKIYE -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.IMSAKIYE)
            }
            FeatureTourTargetScreen.KAZA_NAMAZI -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.KAZA)
            }
            FeatureTourTargetScreen.ESMAUL_HUSNA -> {
                closeAllOverlays()
                esmaInitialSelectedNumber = null
                pushOverlay(OverlayRoute.ESMAUL_HUSNA)
            }
            FeatureTourTargetScreen.PRAYER_STATS -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.PRAYER_STATS)
            }
            FeatureTourTargetScreen.WIDGET_GUIDE -> {
                showWidgetGuideDialog = true
            }
            FeatureTourTargetScreen.SETTINGS -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.SETTINGS)
                activeCoachMarkQueue = listOf(entry.toCoachMarkStep())
                activeCoachMarkIndex = 0
            }
            FeatureTourTargetScreen.DISCOVER -> {
                closeAllOverlays()
                selectedTab = 4
                isBottomBarVisible = true
                activeCoachMarkQueue = listOf(entry.toCoachMarkStep())
                activeCoachMarkIndex = 0
            }
            FeatureTourTargetScreen.QURAN_AUDIO -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.QURAN_AUDIO)
            }
            FeatureTourTargetScreen.QURAN_MEAL -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.QURAN_MEAL)
            }
            FeatureTourTargetScreen.HATIM_PLAN -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.HATIM_PLAN)
            }
            FeatureTourTargetScreen.QURAN_DUAS -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.QURAN_DUAS)
            }
            FeatureTourTargetScreen.DAY_TIMELINE -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.DAY_TIMELINE)
            }
            FeatureTourTargetScreen.EXTRA_CITIES -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.EXTRA_CITIES)
            }
            FeatureTourTargetScreen.BADGES -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.BADGES)
            }
            FeatureTourTargetScreen.QURAN_HIFZ -> {
                closeAllOverlays()
                context.startActivity(Intent(context, KuranActivity::class.java))
            }
            FeatureTourTargetScreen.WEEKLY_SUMMARY -> {
                closeAllOverlays()
                pushOverlay(OverlayRoute.WEEKLY_SUMMARY)
            }
        }
    }

    // Predictive Back for overlay stack / non-home tabs
    var backSwipeProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = hasAnyOverlayOpen) { progress ->
        try {
            progress.collect { backEvent ->
                backSwipeProgress = backEvent.progress
            }
            backSwipeProgress = 0f
            popOverlay()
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
            NavTabItem("Keşfet", "Keşfet sekmesi", Icons.Filled.GridView, Icons.Outlined.GridView, "nav_tab_kesfet")
        )
    }

    CompositionLocalProvider(LocalCoachMarkAnchors provides coachMarkAnchors) {
    IslamicPatternBackground {
        SharedTransitionLayout {
            AnimatedContent(
                targetState = overlayStack.current,
                transitionSpec = {
                    if (targetState != null) {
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
                label = "main_overlay_stack_transition"
            ) { currentOverlay ->
                if (currentOverlay != null) {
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
                        when (currentOverlay) {
                            OverlayRoute.KAZA -> KazaNamaziScreen(
                                onNavigateBack = { popOverlay() }
                            )

                            OverlayRoute.ESMAUL_HUSNA -> EsmaulHusnaScreen(
                                initialSelectedNumber = esmaInitialSelectedNumber,
                                onNavigateBack = { popOverlay() },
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

                            OverlayRoute.PRAYER_STATS -> PrayerStatsScreen(
                                onNavigateBack = { popOverlay() }
                            )

                            OverlayRoute.IMSAKIYE -> ImsakiyeScreen(
                                cityLabel = todayPrayer?.city?.ifBlank { null } ?: alarmSettings.selectedCity.ifBlank { "İstanbul" },
                                districtLabel = todayPrayer?.district?.ifBlank { null } ?: alarmSettings.selectedDistrict.ifBlank { "İstanbul" },
                                diyanetId = alarmSettings.selectedDiyanetId,
                                onNavigateBack = { popOverlay() }
                            )

                            OverlayRoute.RELIGIOUS_DAYS -> ReligiousDaysScreen(
                                onNavigateBack = { popOverlay() },
                                remindersEnabledOverride = religiousDayRemindersEnabled,
                                onRemindersChanged = { religiousDayRemindersEnabled = it }
                            )

                            OverlayRoute.QURAN_AUDIO -> QuranAudioScreen(
                                onNavigateBack = { popOverlay() },
                                initialSurah = audioInitialSurah,
                                initialAyah = audioInitialAyah
                            )

                            OverlayRoute.QURAN_MEAL -> QuranMealScreen(
                                onNavigateBack = { popOverlay() },
                                onListenFromAyah = { surah, ayah ->
                                    audioInitialSurah = surah
                                    audioInitialAyah = ayah
                                    pushOverlay(OverlayRoute.QURAN_AUDIO)
                                }
                            )

                            OverlayRoute.HATIM_PLAN -> HatimPlanScreen(
                                onNavigateBack = { popOverlay() },
                                onOpenQuranAtLastPage = {
                                    val lastPage = QuranPdfPageMapper.normalizeSavedPage(
                                        context.getSharedPreferences(QuranReadingTracker.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                                            .getInt("last_read_page", 0)
                                    )
                                    context.startActivity(
                                        Intent(context, KuranActivity::class.java)
                                            .putExtra("EXTRA_START_PAGE", lastPage)
                                    )
                                }
                            )

                            OverlayRoute.QURAN_DUAS -> QuranDuasScreen(
                                onNavigateBack = { popOverlay() },
                                onOpenMealScreen = { pushOverlay(OverlayRoute.QURAN_MEAL) },
                                onListenDua = { surah, ayah ->
                                    audioInitialSurah = surah
                                    audioInitialAyah = ayah
                                    pushOverlay(OverlayRoute.QURAN_AUDIO)
                                }
                            )

                            OverlayRoute.DAY_TIMELINE -> DayTimelineScreen(
                                today = todayPrayer,
                                upcomingDays = upcomingDays,
                                onNavigateBack = { popOverlay() }
                            )

                            OverlayRoute.EXTRA_CITIES -> ExtraCitiesScreen(
                                onNavigateBack = { popOverlay() },
                                onPromoteToMainCity = { cityName, districtName, diyanetId ->
                                    viewModel.selectDiyanetDistrict(
                                        com.example.data.remote.DiyanetSehir(sehirAdi = cityName, sehirID = ""),
                                        com.example.data.remote.DiyanetIlce(ilceAdi = districtName, ilceID = diyanetId)
                                    )
                                }
                            )

                            OverlayRoute.BADGES -> BadgesScreen(
                                onNavigateBack = { popOverlay() }
                            )

                            OverlayRoute.WEEKLY_SUMMARY -> WeeklySummaryScreen(
                                onNavigateBack = { popOverlay() }
                            )

                            OverlayRoute.SETTINGS -> SettingsScreen(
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
                                onOpenMosqueMode = {
                                    closeAllOverlays()
                                    selectedTab = 3
                                },
                                onOpenReligiousDays = { pushOverlay(OverlayRoute.RELIGIOUS_DAYS) },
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
                                onOpenImsakiye = { pushOverlay(OverlayRoute.IMSAKIYE) },
                                onOpenKaza = { pushOverlay(OverlayRoute.KAZA) },
                                onOpenPrayerStats = { pushOverlay(OverlayRoute.PRAYER_STATS) },
                                onOpenEsmaulHusna = {
                                    esmaInitialSelectedNumber = null
                                    pushOverlay(OverlayRoute.ESMAUL_HUSNA)
                                },
                                activeCoachMarkTargetKey = currentCoachMarkStep?.targetKey,
                                onNavigateBack = { popOverlay() }
                            )
                        }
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
                                        pushOverlay(OverlayRoute.IMSAKIYE)
                                    },
                                    onOpenKaza = {
                                        pushOverlay(OverlayRoute.KAZA)
                                    },
                                    onOpenPrayerStats = {
                                        pushOverlay(OverlayRoute.PRAYER_STATS)
                                    },
                                    onOpenEsmaulHusna = { initialNumber ->
                                        esmaInitialSelectedNumber = initialNumber
                                        pushOverlay(OverlayRoute.ESMAUL_HUSNA)
                                    },
                                    onOpenDayTimeline = {
                                        pushOverlay(OverlayRoute.DAY_TIMELINE)
                                    },
                                    upcomingDays = upcomingDays,
                                    onOpenSettings = {
                                        pushOverlay(OverlayRoute.SETTINGS)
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

                                4 -> DiscoverScreen(
                                    listState = discoverListState,
                                    bottomContentPadding = if (audioState.hasActiveSession) {
                                        AppDimens.FloatingBottomBarSpace + 72.dp
                                    } else {
                                        AppDimens.FloatingBottomBarSpace
                                    },
                                    onOpenSettings = { pushOverlay(OverlayRoute.SETTINGS) },
                                    onContinueQuran = { page ->
                                        context.startActivity(
                                            Intent(context, KuranActivity::class.java)
                                                .putExtra("EXTRA_START_PAGE", page)
                                        )
                                    },
                                    onContinueHatim = { pushOverlay(OverlayRoute.HATIM_PLAN) },
                                    onItemClick = { target ->
                                        when (target) {
                                            DiscoverTarget.QURAN_READER -> context.startActivity(
                                                Intent(context, KuranActivity::class.java)
                                            )
                                            DiscoverTarget.QURAN_AUDIO -> pushOverlay(OverlayRoute.QURAN_AUDIO)
                                            DiscoverTarget.QURAN_MEAL -> pushOverlay(OverlayRoute.QURAN_MEAL)
                                            DiscoverTarget.HATIM_PLAN -> pushOverlay(OverlayRoute.HATIM_PLAN)
                                            DiscoverTarget.QURAN_DUAS -> pushOverlay(OverlayRoute.QURAN_DUAS)
                                            DiscoverTarget.DAY_TIMELINE -> pushOverlay(OverlayRoute.DAY_TIMELINE)
                                            DiscoverTarget.EXTRA_CITIES -> pushOverlay(OverlayRoute.EXTRA_CITIES)
                                            DiscoverTarget.PRAYER_STATS -> pushOverlay(OverlayRoute.PRAYER_STATS)
                                            DiscoverTarget.KAZA_NAMAZI -> pushOverlay(OverlayRoute.KAZA)
                                            DiscoverTarget.TESBIHAT -> {
                                                selectedTab = 2
                                                zikirMode = ZikirMode.TESBIHAT
                                            }
                                            DiscoverTarget.QIBLA -> selectedTab = 1
                                            DiscoverTarget.RELIGIOUS_DAYS -> pushOverlay(OverlayRoute.RELIGIOUS_DAYS)
                                            DiscoverTarget.IMSAKIYE -> pushOverlay(OverlayRoute.IMSAKIYE)
                                            DiscoverTarget.ESMAUL_HUSNA -> {
                                                esmaInitialSelectedNumber = null
                                                pushOverlay(OverlayRoute.ESMAUL_HUSNA)
                                            }
                                            DiscoverTarget.ZIKIRMATIK -> {
                                                selectedTab = 2
                                                zikirMode = ZikirMode.ZIKIRMATIK
                                            }
                                            DiscoverTarget.WIDGET_GUIDE -> showWidgetGuideDialog = true
                                            DiscoverTarget.BADGES -> pushOverlay(OverlayRoute.BADGES)
                                            DiscoverTarget.WEEKLY_SUMMARY -> pushOverlay(OverlayRoute.WEEKLY_SUMMARY)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Bottom Mini Player + Floating Detached Liquid Glass Bottom Navigation Bar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .widthIn(max = 540.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedVisibility(
                            visible = audioState.hasActiveSession,
                            enter = slideInVertically(ExpressiveMotion.defaultSpring(reducedMotion)) { it } +
                                fadeIn(ExpressiveMotion.defaultSpring(reducedMotion)),
                            exit = slideOutVertically(ExpressiveMotion.snappySpring(reducedMotion)) { it } +
                                fadeOut(ExpressiveMotion.snappySpring(reducedMotion))
                        ) {
                            QuranMiniPlayerBar(
                                state = audioState,
                                onOpenFullPlayer = { pushOverlay(OverlayRoute.QURAN_AUDIO) },
                                onTogglePlayPause = { QuranAudioController.togglePlayPause(context) },
                                onClose = { QuranAudioController.stopSession(context) }
                            )
                        }

                        AnimatedVisibility(
                            visible = isBottomBarVisible,
                            enter = slideInVertically(ExpressiveMotion.defaultSpring(reducedMotion)) { it } +
                                fadeIn(ExpressiveMotion.defaultSpring(reducedMotion)),
                            exit = slideOutVertically(ExpressiveMotion.snappySpring(reducedMotion)) { it } +
                                fadeOut(ExpressiveMotion.snappySpring(reducedMotion))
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
                pushOverlay(OverlayRoute.RELIGIOUS_DAYS)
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

    if (badgeSnapshot.pendingCelebrations.isNotEmpty() &&
        !showOnboardingOverlay &&
        !showWhatsNewSheet &&
        currentCoachMarkStep == null &&
        !showWidgetGuideDialog &&
        overlayStack.isEmpty
    ) {
        val pendingBadges = badgeSnapshot.pendingCelebrations
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                com.example.data.local.BadgeManager.markCelebrationSeen(context)
            },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.EmojiEvents,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(com.example.data.local.BadgeLogic.formatBatchCelebrationTitle(pendingBadges))
            },
            text = {
                Text(com.example.data.local.BadgeLogic.formatBatchCelebrationMessage(pendingBadges))
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        com.example.data.local.BadgeManager.markCelebrationSeen(context)
                        pushOverlay(OverlayRoute.BADGES)
                    },
                    modifier = Modifier.testTag("badge_celebration_open_button")
                ) {
                    Text("Rozetleri gör")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        com.example.data.local.BadgeManager.markCelebrationSeen(context)
                    },
                    modifier = Modifier.testTag("badge_celebration_dismiss_button")
                ) {
                    Text("Tamam")
                }
            }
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
