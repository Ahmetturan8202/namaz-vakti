package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.FeatureTourCatalog
import kotlin.math.abs
import com.example.data.local.HomeCardPreferences
import com.example.data.local.HomeGreetingLogic
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranReadingTracker
import com.example.data.local.RamadanHelper
import com.example.data.local.SpecialReminderPreferences
import com.example.data.local.SpecialReminderSettings
import com.example.data.local.ZikirDailyTracker
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.ui.components.HomeCardsEditorSheet
import com.example.ui.components.HomeCardsFeed
import com.example.ui.components.HomePrayerTimesList
import com.example.ui.components.HomeTopHeader
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.PrayerNotificationSettingsSheet
import com.example.ui.components.RamadanHomeCard
import com.example.ui.components.LocalCoachMarkAnchors
import com.example.ui.components.buildHomePrayerRows
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LocalReducedMotion
import java.time.LocalDate
import java.time.LocalDateTime
import com.example.viewmodel.ZikirmatikViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    today: PrayerDayEntity?,
    nextPrayerName: String,
    nextPrayerTime: String,
    remainingSeconds: Long,
    countdownProgress: Float,
    alarmSettings: AlarmSettingsEntity,
    isLoading: Boolean,
    isOfflineData: Boolean = false,
    bottomContentPadding: Dp = AppDimens.FloatingBottomBarSpace,
    zikirmatikViewModel: ZikirmatikViewModel = viewModel(),
    onRefreshLocation: () -> Unit,
    onOpenDistrictPicker: () -> Unit,
    onOpenReligiousDays: () -> Unit = {},
    onOpenKuran: () -> Unit = {},
    onOpenKuranAtPage: (Int) -> Unit = { _ -> onOpenKuran() },
    onOpenQiblaTab: () -> Unit = {},
    onOpenZikirTab: () -> Unit = {},
    onOpenMosqueTab: () -> Unit = {},
    onToggleNotification: (String) -> Unit = {},
    onUpdatePrayerAlarmSettings: (prayerName: String, exact: Boolean, days: String, early: Boolean, offset: Int) -> Unit = { _, _, _, _, _ -> },
    onUpdatePrayerMode: (prayerName: String, mode: String) -> Unit = { _, _ -> },
    onOpenSoundPickerForPrayer: (prayerName: String) -> Unit = {},
    onOpenAllPrayersPanel: () -> Unit = {},
    onOpenImsakiye: () -> Unit = {},
    onOpenKaza: () -> Unit = {},
    onOpenPrayerStats: () -> Unit = {},
    onOpenEsmaulHusna: (Int?) -> Unit = {},
    onOpenDayTimeline: () -> Unit = {},
    upcomingDays: List<PrayerDayEntity> = emptyList(),
    onOpenSettings: () -> Unit = {},
    activeCoachMarkTargetKey: String? = null
) {
    val context = LocalContext.current
    val trLocale = remember { Locale.forLanguageTag("tr-TR") }
    val currentDateStr = remember {
        SimpleDateFormat("d MMMM yyyy, EEEE", trLocale).format(Date())
    }
    val hijriStr = today?.hijriDate?.trim().orEmpty()
    val dateLine = if (hijriStr.isNotBlank()) "$currentDateStr · $hijriStr" else currentDateStr

    val cleanNextName = nextPrayerName.substringBefore(" (").trim()
    val nowSeconds = remember(remainingSeconds) {
        val cal = Calendar.getInstance()
        cal.get(Calendar.HOUR_OF_DAY) * 3600 + cal.get(Calendar.MINUTE) * 60 + cal.get(Calendar.SECOND)
    }

    val prayerRows = remember(today, alarmSettings, cleanNextName, nowSeconds, nextPrayerName) {
        buildHomePrayerRows(
            today = today,
            alarmSettings = alarmSettings,
            cleanNextName = cleanNextName,
            nowSeconds = nowSeconds,
            nextPrayerName = nextPrayerName
        )
    }

    val greetingText = remember(nowSeconds / 60) {
        HomeGreetingLogic.greetingForTime(java.time.LocalTime.now())
    }

    LaunchedEffect(context) {
        HomeCardPreferences.ensureInitialized(context)
        QuranReadingTracker.refresh(context)
        ZikirDailyTracker.refresh(context)
    }
    val cardsConfig by HomeCardPreferences.config.collectAsStateWithLifecycle()
    val quranDailyProgress by QuranReadingTracker.progress.collectAsStateWithLifecycle()
    val reminderPrefs = remember(context) { SpecialReminderPreferences.getInstance(context) }
    val reminderSettings by reminderPrefs.settingsFlow.collectAsStateWithLifecycle(
        initialValue = SpecialReminderSettings()
    )
    val ramadanStatus = remember(today?.date) {
        RamadanHelper.resolveStatus(LocalDate.now())
    }
    val ramadanCountdown = remember(remainingSeconds, today, ramadanStatus.isRamadanActive) {
        if (ramadanStatus.isRamadanActive && reminderSettings.ramadanModeEnabled) {
            RamadanHelper.computeCountdown(
                now = LocalDateTime.now(),
                todayEntity = today
            )
        } else {
            null
        }
    }

    var lastReadPage by remember {
        mutableIntStateOf(
            QuranPdfPageMapper.normalizeSavedPage(
                context.getSharedPreferences(QuranReadingTracker.PREFS_NAME, Context.MODE_PRIVATE)
                    .getInt("last_read_page", 0)
            )
        )
    }
    LifecycleResumeEffect(Unit) {
        lastReadPage = QuranPdfPageMapper.normalizeSavedPage(
            context.getSharedPreferences(QuranReadingTracker.PREFS_NAME, Context.MODE_PRIVATE)
                .getInt("last_read_page", 0)
        )
        QuranReadingTracker.refresh(context)
        onPauseOrDispose { }
    }

    var selectedPrayerForSettings by remember { mutableStateOf<String?>(null) }
    var showCardsEditor by remember { mutableStateOf(false) }

    val cityText = today?.city?.ifBlank { null } ?: alarmSettings.selectedCity.ifBlank { "İstanbul" }
    val districtText = today?.district?.ifBlank { null } ?: alarmSettings.selectedDistrict.ifBlank { "İstanbul" }

    val scrollState = rememberScrollState()
    val coachAnchors = LocalCoachMarkAnchors.current
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    var viewportHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(activeCoachMarkTargetKey) {
        val key = activeCoachMarkTargetKey
        if (key == null) {
            coachAnchors?.isScrollingTarget = false
            return@LaunchedEffect
        }
        val anchors = coachAnchors ?: return@LaunchedEffect

        // Bottom navigation bar targets don't live inside this scroll container.
        if (key == FeatureTourCatalog.ANCHOR_NAV_KIBLE) {
            anchors.isScrollingTarget = false
            withFrameNanos { }
            anchors.refresh(key)
            return@LaunchedEffect
        }

        anchors.isScrollingTarget = true
        try {
            // Let initial layout settle after tab switch or step change.
            withFrameNanos { }
            val currentScroll = scrollState.value
            val desiredScroll: Int = if (
                key == FeatureTourCatalog.ANCHOR_MORE_MENU ||
                key == FeatureTourCatalog.ANCHOR_HERO_COUNTDOWN_CARD
            ) {
                // Üst bardaki '...' menü düğmesi veya kahraman kart için listeyi en üste kaydır.
                0
            } else {
                val rect = anchors.refresh(key)
                if (rect == null) {
                    currentScroll
                } else {
                    val topSafePx = with(density) { 96.dp.toPx() }
                    val bottomSafePx = if (viewportHeightPx > 0) {
                        (viewportHeightPx - with(density) { bottomContentPadding.toPx() }).coerceAtLeast(topSafePx + 120f)
                    } else {
                        with(density) { 520.dp.toPx() }
                    }
                    when {
                        rect.top < topSafePx ->
                            (currentScroll + (rect.top - topSafePx)).toInt()
                        rect.bottom > bottomSafePx ->
                            (currentScroll + (rect.top - topSafePx)).toInt()
                        else -> currentScroll
                    }.coerceIn(0, scrollState.maxValue)
                }
            }

            if (abs(desiredScroll - scrollState.value) > 2) {
                if (reducedMotion) {
                    scrollState.scrollTo(desiredScroll)
                } else {
                    scrollState.animateScrollTo(desiredScroll)
                }
            }

            // Kaydırma tamamlandıktan sonra hedefin kök koordinatlarını yeniden ölç.
            withFrameNanos { }
            anchors.refresh(key)
            withFrameNanos { }
            anchors.refresh(key)
        } finally {
            anchors.isScrollingTarget = false
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .onSizeChanged { viewportHeightPx = it.height }
                .verticalScroll(scrollState)
            .padding(
                PaddingValues(
                    start = AppDimens.ScreenHorizontal,
                    end = AppDimens.ScreenHorizontal,
                    top = AppDimens.SpaceXS,
                    bottom = bottomContentPadding
                )
            )
            .testTag("home_screen_root"),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
    ) {
        OfflineStatusBanner(visible = isOfflineData)

        HomeTopHeader(
            cityText = cityText,
            districtText = districtText,
            dateLine = dateLine,
            greetingText = greetingText,
            isLoading = isLoading,
            onOpenDistrictPicker = onOpenDistrictPicker,
            onRefreshLocation = onRefreshLocation,
            onOpenKuran = onOpenKuran,
            onOpenReligiousDays = onOpenReligiousDays,
            onOpenAllPrayersPanel = onOpenAllPrayersPanel,
            onOpenCardsEditor = { showCardsEditor = true },
            onOpenSettings = onOpenSettings
        )

        if (ramadanStatus.isRamadanActive && reminderSettings.ramadanModeEnabled) {
            RamadanHomeCard(
                status = ramadanStatus,
                countdown = ramadanCountdown,
                onOpenImsakiye = onOpenImsakiye
            )
        }

        HomeCardsFeed(
            cardsConfig = cardsConfig,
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
            onOpenCardsEditor = { showCardsEditor = true },
            onOpenKaza = onOpenKaza,
            onOpenPrayerStats = onOpenPrayerStats,
            onOpenEsmaulHusna = onOpenEsmaulHusna,
            onOpenDayTimeline = onOpenDayTimeline,
            upcomingDays = upcomingDays,
            selectedCity = cityText
        )

        HomePrayerTimesList(
            prayerRows = prayerRows,
            onRowClick = { row -> selectedPrayerForSettings = row.name },
            onBellClick = { item ->
                val isActive = item.exactEnabled || item.earlyEnabled
                val days = getDaysForPrayer(alarmSettings, item.name)
                val (nextEnabled, nextMode, label) = when {
                    !isActive -> Triple(true, "SOUND", "${item.name}: Sesli")
                    item.mode == "SOUND" -> Triple(true, "VIBRATE", "${item.name}: Titreşim")
                    item.mode == "VIBRATE" -> Triple(true, "SILENT", "${item.name}: Sessiz")
                    else -> Triple(false, item.mode, "${item.name}: Kapalı")
                }
                if (nextEnabled) {
                    onUpdatePrayerAlarmSettings(item.name, true, days, item.earlyEnabled, item.offsetMinutes)
                    onUpdatePrayerMode(item.name, nextMode)
                } else {
                    onUpdatePrayerAlarmSettings(item.name, false, days, false, item.offsetMinutes)
                }
                Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
            }
        )
    }
    }

    if (showCardsEditor) {
        HomeCardsEditorSheet(
            config = cardsConfig,
            onUpdateOrder = { newOrder -> HomeCardPreferences.setOrder(context, newOrder) },
            onToggleVisibility = { cardId, visible -> HomeCardPreferences.setCardVisible(context, cardId, visible) },
            onResetDefault = { HomeCardPreferences.resetToDefault(context) },
            onDismiss = { showCardsEditor = false }
        )
    }

    selectedPrayerForSettings?.let { prayerName ->
        val prayerTime = when (prayerName) {
            "İmsak" -> today?.fajr ?: "--:--"
            "Güneş" -> today?.sunrise ?: "--:--"
            "Öğle" -> today?.dhuhr ?: "--:--"
            "İkindi" -> today?.asr ?: "--:--"
            "Akşam" -> today?.maghrib ?: "--:--"
            "Yatsı" -> today?.isha ?: "--:--"
            else -> "--:--"
        }

        val exactEnabled = when (prayerName) {
            "İmsak" -> alarmSettings.fajrEnabled
            "Güneş" -> alarmSettings.sunriseEnabled
            "Öğle" -> alarmSettings.dhuhrEnabled
            "İkindi" -> alarmSettings.asrEnabled
            "Akşam" -> alarmSettings.maghribEnabled
            "Yatsı" -> alarmSettings.ishaEnabled
            else -> true
        }

        val earlyEnabled = when (prayerName) {
            "İmsak" -> alarmSettings.fajrEarlyEnabled
            "Güneş" -> alarmSettings.sunriseEarlyEnabled
            "Öğle" -> alarmSettings.dhuhrEarlyEnabled
            "İkindi" -> alarmSettings.asrEarlyEnabled
            "Akşam" -> alarmSettings.maghribEarlyEnabled
            "Yatsı" -> alarmSettings.ishaEarlyEnabled
            else -> false
        }

        val daysStr = getDaysForPrayer(alarmSettings, prayerName)

        val offsetMinutes = when (prayerName) {
            "İmsak" -> alarmSettings.fajrOffsetMinutes
            "Güneş" -> alarmSettings.sunriseOffsetMinutes
            "Öğle" -> alarmSettings.dhuhrOffsetMinutes
            "İkindi" -> alarmSettings.asrOffsetMinutes
            "Akşam" -> alarmSettings.maghribOffsetMinutes
            "Yatsı" -> alarmSettings.ishaOffsetMinutes
            else -> 15
        }

        PrayerNotificationSettingsSheet(
            prayerName = prayerName,
            prayerTime = prayerTime,
            exactEnabled = exactEnabled,
            days = daysStr,
            earlyEnabled = earlyEnabled,
            offsetMinutes = offsetMinutes,
            soundMode = alarmSettings.getModeForPrayer(prayerName),
            soundUri = alarmSettings.getSoundUriForPrayer(prayerName),
            soundTitle = alarmSettings.getSoundTitleForPrayer(prayerName),
            onUpdateSettings = { newExact, newDays, newEarly, newOffset ->
                onUpdatePrayerAlarmSettings(prayerName, newExact, newDays, newEarly, newOffset)
            },
            onUpdateMode = { newMode ->
                onUpdatePrayerMode(prayerName, newMode)
            },
            onOpenSoundPicker = {
                onOpenSoundPickerForPrayer(prayerName)
            },
            onDismiss = { selectedPrayerForSettings = null }
        )
    }
}

private fun getDaysForPrayer(settings: AlarmSettingsEntity, prayerName: String): String = when (prayerName) {
    "İmsak" -> settings.fajrDays
    "Güneş" -> settings.sunriseDays
    "Öğle" -> settings.dhuhrDays
    "İkindi" -> settings.asrDays
    "Akşam" -> settings.maghribDays
    "Yatsı" -> settings.ishaDays
    else -> "1,2,3,4,5,6,7"
}
