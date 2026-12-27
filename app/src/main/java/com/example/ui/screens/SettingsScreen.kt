package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.runtime.rememberCoroutineScope
import com.example.alarm.AlarmFullScreenHelper
import com.example.alarm.SpecialReminderScheduler
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.QuranReadingTracker
import com.example.data.local.SpecialReminderPreferences
import com.example.data.local.SpecialReminderSettings
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.update.UpdateManifestInfo
import com.example.ui.components.FullScreenIntentWarningCard
import com.example.ui.components.OemAlarmGuidanceCard
import com.example.ui.components.OverlayPermissionWarningCard
import com.example.ui.components.SettingsUpdatesGroup
import com.example.ui.components.coachMarkTarget
import com.example.ui.components.formatSunriseOffsetDisplay
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.MosqueBackgroundPreferences
import com.example.data.local.MosqueImageLoader
import com.example.data.local.ResolvedMosqueBackground
import com.example.data.worker.MosqueBackgroundPrefetchScheduler
import com.example.widget.WidgetUpdateHelper
import com.example.ui.components.AppLogo
import com.example.ui.components.MosqueAttributionBottomSheet
import com.example.ui.components.rememberIsNetworkMetered
import com.example.ui.components.rememberResolvedMosqueBackground
import com.example.ui.theme.AppColorTheme
import com.example.ui.theme.AppDimens
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.performExpressiveTick
import com.example.ui.theme.staggeredAppear
import com.example.ui.theme.themePreviewSwatches

@Composable
fun SettingsScreen(
    alarmSettings: AlarmSettingsEntity,
    isIgnoringBattery: Boolean,
    onOpenDistrictPicker: () -> Unit,
    onOpenNotificationPanel: () -> Unit,
    onOpenSoundPicker: () -> Unit,
    onOpenSunriseAlarmPicker: () -> Unit,
    onOpenMosqueMode: () -> Unit,
    onOpenReligiousDays: () -> Unit,
    onOpenKuran: () -> Unit,
    onToggleAggressiveFajrAlarm: () -> Unit,
    onToggleForeground: () -> Unit,
    onRequestBattery: () -> Unit,
    onTestAlarm: () -> Unit,
    onTestNotification: () -> Unit,
    religiousDayRemindersEnabled: Boolean = false,
    onToggleReligiousDayReminders: (Boolean) -> Unit = {},
    onUpdateFound: (UpdateManifestInfo) -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    onOpenImsakiye: () -> Unit = {},
    onOpenKaza: () -> Unit = {},
    onOpenPrayerStats: () -> Unit = {},
    onOpenEsmaulHusna: () -> Unit = {},
    activeCoachMarkTargetKey: String? = null,
    onNavigateBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    ThemePreferences.ensureInitialized(context)
    MosqueBackgroundPreferences.ensureInitialized(context)
    val appearance by ThemePreferences.settings.collectAsStateWithLifecycle()
    val mosqueBgSettings by MosqueBackgroundPreferences.settings.collectAsStateWithLifecycle()
    val previewMosque = rememberResolvedMosqueBackground(
        today = null,
        cityName = alarmSettings.selectedCity.ifBlank { "İstanbul" }
    )
    var showMosqueAttributionSheet by remember { mutableStateOf(false) }
    val specialPrefs = remember(context) { SpecialReminderPreferences.getInstance(context) }
    val specialSettings by specialPrefs.settingsFlow.collectAsStateWithLifecycle(
        initialValue = SpecialReminderSettings()
    )
    var showDailyGoalDialog by remember { mutableStateOf(false) }
    var canUseFullScreenIntent by remember {
        mutableStateOf(AlarmFullScreenHelper.canUseFullScreenIntent(context))
    }
    var canDrawOverlays by remember {
        mutableStateOf(AlarmFullScreenHelper.canDrawOverlays(context))
    }
    var showFullScreenPermissionDialog by remember { mutableStateOf(false) }
    val showOemGuide = remember { AlarmFullScreenHelper.needsOemAlarmGuide() }
    val listState = rememberLazyListState()

    LifecycleResumeEffect(Unit) {
        QuranReadingTracker.refresh(context)
        canUseFullScreenIntent = AlarmFullScreenHelper.canUseFullScreenIntent(context)
        canDrawOverlays = AlarmFullScreenHelper.canDrawOverlays(context)
        onPauseOrDispose { }
    }
    val quranDailyProgress by QuranReadingTracker.progress.collectAsStateWithLifecycle()

    LaunchedEffect(activeCoachMarkTargetKey) {
        when (activeCoachMarkTargetKey) {
            FeatureTourCatalog.ANCHOR_TEST_ALARM_BUTTON -> {
                val targetIndex = (listState.layoutInfo.totalItemsCount - 3).coerceAtLeast(0)
                listState.animateScrollToItem(targetIndex)
            }
            FeatureTourCatalog.ANCHOR_FRIDAY_REMINDER -> {
                listState.animateScrollToItem(4)
            }
        }
    }

    val cityLabel = alarmSettings.selectedCity.ifBlank { "İstanbul" }
    val districtLabel = alarmSettings.selectedDistrict.ifBlank { "İstanbul" }
    val locationSubtitle = if (cityLabel.equals(districtLabel, ignoreCase = true)) {
        cityLabel
    } else {
        "$cityLabel, $districtLabel"
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .then(if (onNavigateBack != null) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)
                .testTag("settings_screen_root"),
        contentPadding = PaddingValues(
            start = AppDimens.ScreenHorizontal,
            end = AppDimens.ScreenHorizontal,
            top = AppDimens.SpaceMD,
            bottom = if (onNavigateBack != null) AppDimens.SpaceLG else AppDimens.FloatingBottomBarSpace
        ),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredAppear(0),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onNavigateBack != null) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri dön",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXXS),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Ayarlar",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Görünüm, konum, bildirimler ve sistem tercihleri",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 0. Görünüm & Tema (M3 Expressive + Material You + Yüksek Kontrast)
        item {
            SettingsGroup(
                title = "Görünüm",
                modifier = Modifier.staggeredAppear(1)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                ) {
                    Text(
                        text = "Tema Modu",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_theme_mode_selector")
                    ) {
                        val modes = ThemeMode.entries
                        modes.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = appearance.themeMode == mode,
                                onClick = {
                                    view.performExpressiveTick()
                                    ThemePreferences.setThemeMode(context, mode)
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = modes.size
                                ),
                                modifier = Modifier
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("settings_theme_mode_${mode.name.lowercase(java.util.Locale.ROOT)}")
                            ) {
                                Text(
                                    text = mode.label,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                SettingsDivider()
                val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                val systemDark = isSystemInDarkTheme()
                val previewDarkTheme = when (appearance.themeMode) {
                    ThemeMode.SYSTEM -> systemDark
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .coachMarkTarget("settings_theme_colors_section")
                        .padding(vertical = AppDimens.SpaceSM),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = AppDimens.SpaceMD),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Renk Teması",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (supportsDynamicColor && appearance.dynamicColorEnabled) {
                                "Telefonun renkleri (duvar kağıdına uyumlu)"
                            } else {
                                "${appearance.colorTheme.label} · ${appearance.colorTheme.descriptionTr}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = AppDimens.SpaceMD),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                        modifier = Modifier.testTag("settings_color_theme_selector")
                    ) {
                        items(AppColorTheme.entries, key = { it.name }) { theme ->
                            val isSelected = !appearance.dynamicColorEnabled && appearance.colorTheme == theme
                            val swatches = remember(theme, previewDarkTheme) {
                                themePreviewSwatches(theme, previewDarkTheme)
                            }
                            ColorThemeSwatchCard(
                                label = theme.label,
                                primaryColor = swatches.primary,
                                backgroundColor = swatches.background,
                                accentContainerColor = swatches.accentContainer,
                                selected = isSelected,
                                onClick = {
                                    view.performExpressiveTick()
                                    ThemePreferences.selectColorTheme(context, theme)
                                },
                                modifier = Modifier.testTag(
                                    "settings_color_theme_${theme.name.lowercase(java.util.Locale.ROOT)}"
                                )
                            )
                        }
                        if (supportsDynamicColor) {
                            item(key = "DYNAMIC_PHONE_COLORS") {
                                val isSelected = appearance.dynamicColorEnabled
                                ColorThemeSwatchCard(
                                    label = "Telefonun renkleri",
                                    primaryColor = MaterialTheme.colorScheme.primary,
                                    backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
                                    accentContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selected = isSelected,
                                    useDynamicIcon = true,
                                    onClick = {
                                        view.performExpressiveTick()
                                        ThemePreferences.setDynamicColorEnabled(context, true)
                                    },
                                    modifier = Modifier.testTag("settings_color_theme_dynamic")
                                )
                            }
                        }
                    }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    icon = Icons.Outlined.DarkMode,
                    title = "Tam siyah (AMOLED)",
                    subtitle = if (appearance.themeMode == ThemeMode.LIGHT) {
                        "Açık temada pasif · koyu modda arka planı tam siyah yapar"
                    } else {
                        "Koyu temada arka planı saf siyah (#000000) yapar"
                    },
                    checked = appearance.amoledBlackEnabled,
                    enabled = appearance.themeMode != ThemeMode.LIGHT,
                    onCheckedChange = { enabled ->
                        view.performExpressiveTick()
                        ThemePreferences.setAmoledBlackEnabled(context, enabled)
                    },
                    modifier = Modifier.testTag("settings_amoled_black_switch")
                )
                SettingsDivider()
                SettingsSwitchRow(
                    icon = Icons.Outlined.Contrast,
                    title = "Yüksek Kontrast Modu",
                    subtitle = "WCAG AA kontrast oranları ve minimum 14sp metin boyutu",
                    checked = appearance.highContrastEnabled,
                    onCheckedChange = { enabled ->
                        view.performExpressiveTick()
                        ThemePreferences.setHighContrastEnabled(context, enabled)
                    },
                    modifier = Modifier.testTag("settings_high_contrast_switch")
                )
                SettingsDivider()
                SettingsSwitchRow(
                    icon = Icons.Outlined.PhotoCamera,
                    title = "Cami fotoğrafı arka planı",
                    subtitle = "Geri sayım kartında vakte göre değişen şehir camileri",
                    checked = mosqueBgSettings.enabled,
                    onCheckedChange = { enabled ->
                        view.performExpressiveTick()
                        MosqueBackgroundPreferences.setEnabled(context, enabled)
                        MosqueBackgroundPrefetchScheduler.syncDailyPrefetch(context, replaceExisting = true)
                        WidgetUpdateHelper.updateAll(context)
                    },
                    modifier = Modifier.testTag("settings_mosque_bg_switch")
                )
                SettingsDivider()
                SettingsSwitchRow(
                    icon = Icons.Outlined.Widgets,
                    title = "Ana ekran kartlarında da göster",
                    subtitle = "Ana ekran widget'larının arka planında da şehir camilerini kullan",
                    checked = mosqueBgSettings.showOnWidgets,
                    enabled = mosqueBgSettings.enabled,
                    onCheckedChange = { showOnWidgets ->
                        view.performExpressiveTick()
                        MosqueBackgroundPreferences.setShowOnWidgets(context, showOnWidgets)
                        WidgetUpdateHelper.updateAll(context)
                    },
                    modifier = Modifier.testTag("settings_mosque_bg_widgets_switch")
                )
                SettingsDivider()
                SettingsSwitchRow(
                    icon = Icons.Outlined.Wifi,
                    title = "Fotoğrafları sadece Wi-Fi ile indir",
                    subtitle = "Gece önceden indirme işlemi yalnızca Wi-Fi bağlantısında yapılır",
                    checked = mosqueBgSettings.wifiOnly,
                    enabled = mosqueBgSettings.enabled,
                    onCheckedChange = { wifiOnly ->
                        view.performExpressiveTick()
                        MosqueBackgroundPreferences.setWifiOnly(context, wifiOnly)
                        MosqueBackgroundPrefetchScheduler.syncDailyPrefetch(context, replaceExisting = true)
                        WidgetUpdateHelper.updateAll(context)
                    },
                    modifier = Modifier.testTag("settings_mosque_bg_wifi_switch")
                )
                if (mosqueBgSettings.enabled && previewMosque != null) {
                    SettingsDivider()
                    MosqueBackgroundPreviewRow(
                        background = previewMosque,
                        wifiOnly = mosqueBgSettings.wifiOnly,
                        onClick = { showMosqueAttributionSheet = true }
                    )
                }
            }
        }

        // 1. Konum & İçerik
        item {
            SettingsGroup(
                title = "Konum",
                modifier = Modifier.staggeredAppear(2)
            ) {
                SettingsListRow(
                    icon = Icons.Outlined.LocationOn,
                    title = "Konum ve İlçe Seçimi",
                    subtitle = "$locationSubtitle · Diyanet API",
                    onClick = onOpenDistrictPicker,
                    modifier = Modifier.testTag("settings_location_row")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.Outlined.CalendarMonth,
                    title = "Dini Günler ve Hicri Takvim",
                    subtitle = "Kandiller, Ramazan ve bayram tarihleri",
                    onClick = onOpenReligiousDays,
                    modifier = Modifier.testTag("settings_open_religious_days_card")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    title = "Kur'an-ı Kerim",
                    subtitle = "Okuma, fihrist ve yer imleri",
                    onClick = onOpenKuran,
                    modifier = Modifier.testTag("settings_open_kuran_card")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.Outlined.Flag,
                    title = "Günlük Kur'an Hedefi",
                    subtitle = "Günde ${quranDailyProgress.dailyGoal} sayfa · Bugün ${quranDailyProgress.pagesReadToday} sayfa okundu",
                    onClick = { showDailyGoalDialog = true },
                    modifier = Modifier.testTag("settings_quran_daily_goal_row")
                )
            }
        }

        // 1a. İbadet ve Takip (Paket 2)
        item {
            SettingsGroup(title = "İbadet ve Takip") {
                SettingsListRow(
                    icon = Icons.Outlined.History,
                    title = "Kaza Namazlarım",
                    subtitle = "6 vakit borç takibi, hesaplama sihirbazı ve tahmini bitiş",
                    onClick = onOpenKaza,
                    modifier = Modifier.testTag("settings_open_kaza_row")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.Outlined.BarChart,
                    title = "Namaz İstatistikleri",
                    subtitle = "Haftalık/aylık grafikler, seriler ve 3 aylık ısı haritası",
                    onClick = onOpenPrayerStats,
                    modifier = Modifier.testTag("settings_open_prayer_stats_row")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Esmaül Hüsna (99 İsim)",
                    subtitle = "Arapça metin, okunuş, anlamlar ve isimle zikir başlatma",
                    onClick = onOpenEsmaulHusna,
                    modifier = Modifier.testTag("settings_open_esmaul_husna_row")
                )
            }
        }

        // 1b. Ramazan ve İmsakiye
        item {
            SettingsGroup(title = "Ramazan ve İmsakiye") {
                SettingsSwitchRow(
                    icon = Icons.Outlined.NightsStay,
                    title = "Ramazan Modu",
                    subtitle = "Ramazan ayında ana ekranda iftar/sahur geri sayım kartını göster",
                    checked = specialSettings.ramadanModeEnabled,
                    onCheckedChange = { enabled ->
                        view.performExpressiveTick()
                        scope.launch {
                            specialPrefs.setRamadanModeEnabled(enabled)
                            SpecialReminderScheduler.scheduleAll(context)
                        }
                    },
                    modifier = Modifier.testTag("settings_ramadan_mode_switch")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.Outlined.TableChart,
                    title = "İmsakiye Tablosu",
                    subtitle = "Ramazan imsak ve iftar saatlerini görüntüle veya paylaş",
                    onClick = onOpenImsakiye,
                    modifier = Modifier.testTag("settings_open_imsakiye_row")
                )
                SettingsDivider()
                SettingsSwitchRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "Sahur Hatırlatıcısı",
                    subtitle = "İmsaktan ${specialSettings.sahurMinutesBefore} dk önce hatırlat",
                    checked = specialSettings.sahurReminderEnabled,
                    onCheckedChange = { enabled ->
                        view.performExpressiveTick()
                        scope.launch {
                            specialPrefs.setSahurReminderEnabled(enabled)
                            SpecialReminderScheduler.scheduleAll(context)
                        }
                    },
                    modifier = Modifier.testTag("settings_sahur_reminder_switch")
                )
                if (specialSettings.sahurReminderEnabled) {
                    MinuteChipsRow(
                        options = listOf(30, 45, 60, 90),
                        selected = specialSettings.sahurMinutesBefore,
                        testTagPrefix = "sahur_offset_chip",
                        onSelect = { minutes ->
                            view.performExpressiveTick()
                            scope.launch {
                                specialPrefs.setSahurMinutesBefore(minutes)
                                SpecialReminderScheduler.scheduleAll(context)
                            }
                        }
                    )
                }
                SettingsDivider()
                SettingsSwitchRow(
                    icon = Icons.Outlined.AlarmOn,
                    title = "İftar Bildirimi",
                    subtitle = "Akşam vaktinde iftar duasıyla bildirim gönder",
                    checked = specialSettings.iftarReminderEnabled,
                    onCheckedChange = { enabled ->
                        view.performExpressiveTick()
                        scope.launch {
                            specialPrefs.setIftarReminderEnabled(enabled)
                            SpecialReminderScheduler.scheduleAll(context)
                        }
                    },
                    modifier = Modifier.testTag("settings_iftar_reminder_switch")
                )
            }
        }

        // 1c. Cuma Hatırlatması
        item {
            SettingsGroup(
                title = "Cuma Hatırlatması",
                modifier = Modifier.coachMarkTarget(FeatureTourCatalog.ANCHOR_FRIDAY_REMINDER)
            ) {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Mosque,
                    title = "Cuma Namazı Hatırlatması",
                    subtitle = "Cuma günü öğleden ${specialSettings.fridayMinutesBefore} dk önce hatırlat",
                    checked = specialSettings.fridayReminderEnabled,
                    onCheckedChange = { enabled ->
                        view.performExpressiveTick()
                        scope.launch {
                            specialPrefs.setFridayReminderEnabled(enabled)
                            SpecialReminderScheduler.scheduleAll(context)
                        }
                    },
                    modifier = Modifier.testTag("settings_friday_reminder_switch")
                )
                if (specialSettings.fridayReminderEnabled) {
                    MinuteChipsRow(
                        options = listOf(15, 30, 45, 60),
                        selected = specialSettings.fridayMinutesBefore,
                        testTagPrefix = "friday_offset_chip",
                        onSelect = { minutes ->
                            view.performExpressiveTick()
                            scope.launch {
                                specialPrefs.setFridayMinutesBefore(minutes)
                                SpecialReminderScheduler.scheduleAll(context)
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        title = "Perşembe Akşamı Kehf Suresi",
                        subtitle = "Akşam namazı sonrası Kehf suresini hatırlat",
                        checked = specialSettings.thursdayKehfEnabled,
                        onCheckedChange = { enabled ->
                            view.performExpressiveTick()
                            scope.launch {
                                specialPrefs.setThursdayKehfEnabled(enabled)
                                SpecialReminderScheduler.scheduleAll(context)
                            }
                        },
                        modifier = Modifier.testTag("settings_thursday_kehf_switch")
                    )
                }
            }
        }

        // 2. Bildirimler & Ezan
        item {
            SettingsGroup(title = "Bildirimler ve Ezan") {
                if (!canUseFullScreenIntent) {
                    FullScreenIntentWarningCard(
                        onGrantClick = { AlarmFullScreenHelper.openFullScreenIntentSettings(context) },
                        modifier = Modifier.padding(AppDimens.SpaceMD)
                    )
                    SettingsDivider()
                }
                if (!canDrawOverlays) {
                    OverlayPermissionWarningCard(
                        onGrantClick = { AlarmFullScreenHelper.openOverlayPermissionSettings(context) },
                        modifier = Modifier.padding(AppDimens.SpaceMD)
                    )
                    SettingsDivider()
                }
                SettingsListRow(
                    icon = Icons.Outlined.Tune,
                    title = "Tüm Vakitleri Özelleştir",
                    subtitle = "Her vakit için sesli, titreşim, sessiz ve makam seçimi",
                    onClick = onOpenNotificationPanel,
                    modifier = Modifier.testTag("open_notification_panel_button")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.Outlined.MusicNote,
                    title = "Varsayılan Ezan / Alarm Sesi",
                    subtitle = alarmSettings.selectedSoundTitle,
                    onClick = onOpenSoundPicker,
                    modifier = Modifier.testTag("change_sound_button")
                )
                SettingsDivider()
                SettingsSwitchRow(
                    icon = if (alarmSettings.aggressiveFajrAlarmEnabled) {
                        Icons.Outlined.AlarmOn
                    } else {
                        Icons.Outlined.AlarmOff
                    },
                    title = "Sabah Namazı (Güneş) Alarmı",
                    subtitle = if (alarmSettings.aggressiveFajrAlarmEnabled) {
                        "Güneşten ${formatSunriseOffsetDisplay(alarmSettings.aggressiveFajrMinutesBeforeSunrise)} önce çalar"
                    } else {
                        "Kapalı"
                    },
                    checked = alarmSettings.aggressiveFajrAlarmEnabled,
                    onCheckedChange = {
                        val turningOn = !alarmSettings.aggressiveFajrAlarmEnabled
                        onToggleAggressiveFajrAlarm()
                        if (turningOn && !AlarmFullScreenHelper.canUseFullScreenIntent(context)) {
                            canUseFullScreenIntent = false
                            showFullScreenPermissionDialog = true
                        }
                    },
                    modifier = Modifier.testTag("settings_aggressive_fajr_switch")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.Outlined.Schedule,
                    title = "Alarm Süresini Değiştir",
                    subtitle = if (alarmSettings.aggressiveFajrAlarmEnabled) {
                        formatSunriseOffsetDisplay(alarmSettings.aggressiveFajrMinutesBeforeSunrise)
                    } else {
                        "Alarmı açarak süreyi ayarlayın"
                    },
                    enabled = alarmSettings.aggressiveFajrAlarmEnabled,
                    onClick = if (alarmSettings.aggressiveFajrAlarmEnabled) onOpenSunriseAlarmPicker else null,
                    modifier = Modifier.testTag("settings_fajr_wheel_picker_button")
                )
                SettingsDivider()
                SettingsSwitchRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "Dini Gün Hatırlatıcısı",
                    subtitle = if (religiousDayRemindersEnabled) {
                        "1 gün önce (09:00) ve o akşam bildirim gönderilir"
                    } else {
                        "Kapalı · kandil ve bayram öncesi isteğe bağlı bildirim"
                    },
                    checked = religiousDayRemindersEnabled,
                    onCheckedChange = onToggleReligiousDayReminders,
                    modifier = Modifier.testTag("settings_religious_day_reminder_switch")
                )
            }
        }

        // 2b. Üreticiye Özel Tam Ekran Alarm Rehberi
        if (showOemGuide) {
            item {
                OemAlarmGuidanceCard(
                    isIgnoringBattery = isIgnoringBattery,
                    onOpenOemSettings = { AlarmFullScreenHelper.openOemSettingsOrAppDetails(context) },
                    onRequestBattery = onRequestBattery
                )
            }
        }

        // 3. Sessize Alma
        item {
            SettingsGroup(title = "Sessize Alma") {
                SettingsListRow(
                    icon = Icons.Outlined.Mosque,
                    title = "Cami Modu ve Zamanlı Sessizlik",
                    subtitle = "Otomatik cami algılama ve vakte bağlı sessize alma",
                    onClick = onOpenMosqueMode,
                    modifier = Modifier.testTag("settings_mosque_mode_row")
                )
            }
        }

        // 4. Pil & Arka Plan
        item {
            SettingsGroup(title = "Pil ve Arka Plan") {
                SettingsSwitchRow(
                    icon = Icons.Outlined.PushPin,
                    title = "Sabit Üst Bildirim",
                    subtitle = "Üst çubukta canlı geri sayım için ön plan servisi",
                    checked = alarmSettings.foregroundServiceEnabled,
                    onCheckedChange = { onToggleForeground() },
                    modifier = Modifier.testTag("settings_foreground_switch")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = if (isIgnoringBattery) {
                        Icons.Outlined.BatteryChargingFull
                    } else {
                        Icons.Outlined.BatteryAlert
                    },
                    title = "Pil Optimizasyonu",
                    subtitle = if (isIgnoringBattery) {
                        "Kısıtlama yok · alarmlar güvenle çalışır"
                    } else {
                        "Kısıtlı · alarmlar gecikebilir"
                    },
                    showChevron = !isIgnoringBattery,
                    onClick = if (!isIgnoringBattery) onRequestBattery else null,
                    modifier = Modifier.testTag("settings_battery_row")
                )
                if (!isIgnoringBattery) {
                    Button(
                        onClick = onRequestBattery,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM)
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("request_battery_button")
                    ) {
                        Text(
                            text = "Pil Kısıtlamasını Kaldır",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // 5. Canlı Test
        item {
            SettingsGroup(title = "Canlı Test") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppDimens.SpaceMD),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                ) {
                    Text(
                        text = "Bildirim sesini veya 10 saniye sonra çalan test alarmını deneyin; alarmı kurduktan sonra ekranı kilitleyip otomatik açıldığını görebilirsiniz.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                    ) {
                        OutlinedButton(
                            onClick = onTestNotification,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("test_notification_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Bildirim",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = onTestAlarm,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .coachMarkTarget(FeatureTourCatalog.ANCHOR_TEST_ALARM_BUTTON)
                                .testTag("test_alarm_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Alarm,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Alarmı test et",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 5b. Uyandırma Görevi ve Erteleme
        item {
            com.example.ui.components.WakeTaskSettingsCard()
        }

        // 5c. Yedekleme
        item {
            com.example.ui.components.BackupSettingsCard()
        }

        // 6. Güncellemeler
        item {
            SettingsUpdatesGroup(
                onUpdateFound = onUpdateFound
            )
        }

        // 7. Hakkında
        item {
            SettingsGroup(title = "Hakkında") {
                SettingsListRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Yenilikler",
                    subtitle = "Son güncellemeler ve özellik rehberi",
                    onClick = onOpenWhatsNew,
                    modifier = Modifier.testTag("settings_whats_new_row")
                )
                SettingsDivider()
                SettingsListRow(
                    icon = Icons.Outlined.Replay,
                    title = "Tanıtımı tekrar göster",
                    subtitle = "İlk kullanım rehberini ve ana ekran ipuçlarını yeniden başlat",
                    onClick = onReplayOnboarding,
                    modifier = Modifier.testTag("settings_replay_onboarding_row")
                )
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                ) {
                    AppLogo(
                        size = 40.dp,
                        shape = RoundedCornerShape(AppDimens.SmallRadius)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Namaz Vakti",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Sürüm ${BuildConfig.VERSION_NAME} · Resmi Diyanet API vakitleri",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(AppDimens.SpaceXS))
        }
    }
    }

    if (showFullScreenPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showFullScreenPermissionDialog = false },
            containerColor = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(AppDimens.CardRadius),
            title = {
                Text(
                    text = "Alarm çaldığında ekranın açılması için izin gerekli",
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            },
            text = {
                Text(
                    text = "Android 14 ve üzerinde tam ekran alarm izni verilmezse alarm kilit ekranında açılmak yerine yalnızca bildirim olarak görünebilir.",
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFullScreenPermissionDialog = false
                        AlarmFullScreenHelper.openFullScreenIntentSettings(context)
                    },
                    modifier = Modifier.testTag("dialog_fullscreen_intent_grant_button")
                ) {
                    Text("İzin ver")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFullScreenPermissionDialog = false }) {
                    Text("Sonra")
                }
            }
        )
    }

    if (showMosqueAttributionSheet && previewMosque != null) {
        MosqueAttributionBottomSheet(
            background = previewMosque,
            onDismiss = { showMosqueAttributionSheet = false }
        )
    }

    if (showDailyGoalDialog) {
        QuranDailyGoalDialog(
            currentGoal = quranDailyProgress.dailyGoal,
            onConfirm = { newGoal ->
                QuranReadingTracker.setDailyGoal(context, newGoal)
                showDailyGoalDialog = false
            },
            onDismiss = { showDailyGoalDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuranDailyGoalDialog(
    currentGoal: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var goalText by remember(currentGoal) { mutableStateOf(currentGoal.toString()) }
    val presets = listOf(1, 3, 5, 10, 20)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(AppDimens.CardRadius),
        title = { Text("Günlük Kur'an Hedefi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)) {
                Text(
                    text = "Ana ekrandaki Kur'an kartında takip edilecek günlük sayfa hedefini seçin (1–100).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                ) {
                    presets.forEach { preset ->
                        val selected = goalText.toIntOrNull() == preset
                        FilterChip(
                            selected = selected,
                            onClick = { goalText = preset.toString() },
                            label = { Text("$preset sayfa") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("quran_goal_chip_$preset")
                        )
                    }
                }
                OutlinedTextField(
                    value = goalText,
                    onValueChange = { goalText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("Günlük sayfa sayısı") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quran_goal_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = goalText.toIntOrNull() ?: currentGoal
                    onConfirm(parsed.coerceIn(QuranReadingTracker.MIN_DAILY_GOAL, QuranReadingTracker.MAX_DAILY_GOAL))
                },
                modifier = Modifier.testTag("confirm_quran_goal_button")
            ) {
                Text("Kaydet")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal")
            }
        }
    )
}

@Composable
private fun SettingsGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = AppDimens.SpaceXXS)
        )
        Surface(
            shape = RoundedCornerShape(AppDimens.CardRadius),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        modifier = Modifier.padding(start = 56.dp, end = AppDimens.SpaceMD)
    )
}

@Composable
private fun SettingsListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showChevron: Boolean = onClick != null
) {
    val contentAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .then(if (enabled && onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha),
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val contentAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .then(if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier)
            .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = (if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                .copy(alpha = contentAlpha),
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinuteChipsRow(
    options: List<Int>,
    selected: Int,
    testTagPrefix: String,
    onSelect: (Int) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 52.dp, end = AppDimens.SpaceMD, bottom = AppDimens.SpaceXS)
    ) {
        options.forEach { minutes ->
            val isSelected = selected == minutes
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(minutes) },
                label = {
                    Text(
                        text = "$minutes dk",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .heightIn(min = AppDimens.MinTouchTarget)
                    .testTag("${testTagPrefix}_$minutes")
            )
        }
    }
}

@Composable
private fun MosqueBackgroundPreviewRow(
    background: ResolvedMosqueBackground,
    wifiOnly: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { MosqueImageLoader.get(context) }
    val isMetered = rememberIsNetworkMetered()
    val networkPolicy = MosqueImageLoader.networkCachePolicyFor(
        wifiOnly = wifiOnly,
        isNetworkMetered = isMetered
    )
    val mosqueTitle = if (background.showCityInLabel) {
        "${background.mosqueName} · ${background.cityName}"
    } else {
        background.mosqueName
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouchTarget)
            .clickable(onClick = onClick)
            .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM)
            .testTag("settings_mosque_bg_preview_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
    ) {
        Surface(
            modifier = Modifier
                .size(width = 64.dp, height = 48.dp)
                .clip(RoundedCornerShape(AppDimens.SmallRadius)),
            shape = RoundedCornerShape(AppDimens.SmallRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.PhotoCamera,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp)
                )
                AsyncImage(
                    model = remember(background.imageUrl, context, networkPolicy) {
                        ImageRequest.Builder(context)
                            .data(background.imageUrl)
                            .networkCachePolicy(networkPolicy)
                            .crossfade(true)
                            .build()
                    },
                    imageLoader = imageLoader,
                    contentDescription = "$mosqueTitle önizleme fotoğrafı",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Bugünün camisi: $mosqueTitle",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${background.actualPeriod.label} · ${background.displayAuthor} · ${background.license}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Fotoğraf bilgilerini görüntüle",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ColorThemeSwatchCard(
    label: String,
    primaryColor: androidx.compose.ui.graphics.Color,
    backgroundColor: androidx.compose.ui.graphics.Color,
    accentContainerColor: androidx.compose.ui.graphics.Color,
    selected: Boolean,
    useDynamicIcon: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(AppDimens.ChipRadius),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .width(126.dp)
            .heightIn(min = 84.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (useDynamicIcon) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(primaryColor)
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(backgroundColor)
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(accentContainerColor)
                        )
                    }
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Seçili",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}



