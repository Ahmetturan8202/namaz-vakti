package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.data.local.AppDatabase
import com.example.data.local.RamadanHelper
import com.example.data.local.ReligiousDaysCatalog
import com.example.data.model.ReligiousCategory
import com.example.data.model.ReligiousDay
import com.example.notification.ReligiousDayReminderManager
import com.example.ui.theme.AppDimens
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveTick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

/** Dini günler listesi için üst kapsam filtresi. */
sealed interface ReligiousDaysScope {
    data object Upcoming : ReligiousDaysScope
    data object AllYears : ReligiousDaysScope
    data class Year(val year: Int) : ReligiousDaysScope
}

/**
 * Dini Günler ve Hicri Takvim için ortak zaman akışı ve Hero bileşeni.
 * Hem ReligiousDaysScreen hem ReligiousDaysBottomSheet aynı Hero, 12 aylık Hicri şerit,
 * tek satırlık filtreler, bayram gruplaması ve detay alt sayfasını kullanır.
 */
@Composable
fun ReligiousDaysCard(
    modifier: Modifier = Modifier,
    initialCategory: ReligiousCategory = ReligiousCategory.ALL,
    scope: ReligiousDaysScope = ReligiousDaysScope.AllYears,
    showHeader: Boolean = false,
    showNextHero: Boolean = true,
    searchQuery: String = "",
    maxHeight: Dp? = null,
    remindersEnabledOverride: Boolean? = null,
    onRemindersChanged: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()

    var selectedFilter by remember(initialCategory) {
        mutableStateOf(
            when (initialCategory) {
                ReligiousCategory.KANDIL -> TimelineFilter.KANDIL
                ReligiousCategory.BAYRAM -> TimelineFilter.BAYRAM
                ReligiousCategory.MUBARAK_MONTH -> TimelineFilter.MUBARAK_MONTH
                else -> TimelineFilter.ALL
            }
        )
    }
    var selectedHijriKey by remember { mutableStateOf<String?>(null) }
    var pendingScrollHijriKey by remember { mutableStateOf<String?>(null) }
    var detailEntry by remember { mutableStateOf<ReligiousTimelineEntry?>(null) }

    // Hatırlatıcı durumunu SharedPreferences ile senkron tut
    var localRemindersEnabled by remember {
        mutableStateOf(ReligiousDayReminderManager.isEnabled(context))
    }
    val remindersEnabled = remindersEnabledOverride ?: localRemindersEnabled

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val actual = ReligiousDayReminderManager.isEnabled(context)
        localRemindersEnabled = actual
        onRemindersChanged?.invoke(actual)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ReligiousDayReminderManager.setEnabled(context, true)
            localRemindersEnabled = true
            onRemindersChanged?.invoke(true)
        }
    }

    val toggleReminders: () -> Unit = {
        val target = !remindersEnabled
        if (target && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            ReligiousDayReminderManager.setEnabled(context, target)
            localRemindersEnabled = target
            onRemindersChanged?.invoke(target)
        }
    }

    // Ekran görünürken her dakika geri sayımı güncelle
    var isResumed by remember { mutableStateOf(false) }
    var nowDateTime by remember { mutableStateOf(LocalDateTime.now()) }
    LifecycleResumeEffect(Unit) {
        isResumed = true
        nowDateTime = LocalDateTime.now()
        onPauseOrDispose { isResumed = false }
    }
    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        while (isActive) {
            delay(60_000L)
            nowDateTime = LocalDateTime.now()
        }
    }
    val todayDate: LocalDate = nowDateTime.toLocalDate()

    // Room veritabanından mevcut akşam (maghrib) vakitlerini oku
    val maghribByDate by produceState(initialValue = emptyMap<String, String>(), context) {
        value = withContext(Dispatchers.IO) {
            try {
                AppDatabase.getInstance(context)
                    .prayerDao()
                    .getAllDays()
                    .associate { it.date to it.maghrib }
            } catch (_: Throwable) {
                emptyMap()
            }
        }
    }

    val allCatalogDays = remember(todayDate) {
        ReligiousDaysCatalog.getDaysThroughYear(todayDate.year + 3)
    }
    val hijriMonthTabs = remember(todayDate, allCatalogDays) {
        buildNext12HijriMonths(todayDate, allCatalogDays)
    }
    LaunchedEffect(hijriMonthTabs) {
        if (selectedHijriKey == null && hijriMonthTabs.isNotEmpty()) {
            selectedHijriKey = hijriMonthTabs.first().monthYear.key
        }
    }

    val nextDay = remember(todayDate) {
        ReligiousDaysCatalog.getNextReligiousDay(todayDate)
    }

    val yearFilter = (scope as? ReligiousDaysScope.Year)?.year
    val searchCategory = when (selectedFilter) {
        TimelineFilter.ALL, TimelineFilter.PAST -> ReligiousCategory.ALL
        TimelineFilter.KANDIL -> ReligiousCategory.KANDIL
        TimelineFilter.BAYRAM -> ReligiousCategory.BAYRAM
        TimelineFilter.MUBARAK_MONTH -> ReligiousCategory.MUBARAK_MONTH
    }

    val rawFilteredDays = remember(searchCategory, yearFilter, searchQuery, todayDate) {
        ReligiousDaysCatalog.searchAndFilter(
            query = searchQuery,
            category = searchCategory,
            year = yearFilter,
            onlyUpcoming = false,
            referenceDate = todayDate
        )
    }

    val groupedEntries = remember(rawFilteredDays, selectedFilter, todayDate) {
        val grouped = groupBayramEntries(rawFilteredDays)
        when (selectedFilter) {
            TimelineFilter.PAST -> grouped.filter { !it.endDate.isAfter(todayDate.minusDays(1)) }
            else -> grouped.filter { !it.endDate.isBefore(todayDate) }
        }
    }

    val sections = remember(groupedEntries, selectedFilter) {
        buildTimelineSections(
            entries = groupedEntries,
            descending = selectedFilter == TimelineFilter.PAST
        )
    }

    val listState = rememberLazyListState()
    val hijriRowState = rememberLazyListState()
    val filterRowState = rememberLazyListState()

    val showHeroInList = showNextHero &&
        nextDay != null &&
        searchQuery.isBlank() &&
        selectedFilter != TimelineFilter.PAST

    val ramadanStatus = remember(todayDate) { RamadanHelper.resolveStatus(todayDate) }
    val showRamadanCountdownPill = showNextHero &&
        !ramadanStatus.isRamadanActive &&
        ramadanStatus.daysUntilNextRamadan != null &&
        searchQuery.isBlank() &&
        selectedFilter != TimelineFilter.PAST

    // Liste içinde üst öğelerin indeks offsetini hesapla
    val topItemsCount = (if (showRamadanCountdownPill) 1 else 0) +
        (if (showHeroInList) 1 else 0) + 2 // RamazanPill? + Hero? + Hicri Şerit + Filtre Çipleri

    // Hicri ay hapına dokununca ilgili ay başlığına kaydır
    LaunchedEffect(pendingScrollHijriKey, sections, showHeroInList) {
        val key = pendingScrollHijriKey ?: return@LaunchedEffect
        var runningOffset = topItemsCount
        var foundIndex: Int? = null
        for (section in sections) {
            if (key in section.hijriMonthKeys) {
                foundIndex = runningOffset
                break
            }
            runningOffset += 1 + section.entries.size
        }
        if (foundIndex != null) {
            listState.animateScrollToItem(foundIndex)
        }
        pendingScrollHijriKey = null
    }

    val sectionFirstIndexByKey = remember(sections, topItemsCount) {
        buildMap {
            var idx = topItemsCount
            sections.forEach { section ->
                put(section.key, idx)
                idx += 1 + section.entries.size
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (maxHeight != null) Modifier.heightIn(max = maxHeight) else Modifier)
            .testTag("religious_days_card")
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("religious_days_list"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = AppDimens.SpaceXL)
        ) {
            if (showRamadanCountdownPill) {
                val daysLeft = ramadanStatus.daysUntilNextRamadan ?: 0L
                item(key = "ramadan_countdown_pill") {
                    Surface(
                        shape = RoundedCornerShape(AppDimens.ChipRadius),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("religious_days_ramadan_countdown")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppDimens.SpaceMD, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NightsStay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Ramazan'a $daysLeft gün kaldı",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (showHeroInList && nextDay != null) {
                item(key = "hero_next_day") {
                    ReligiousDayHeroCard(
                        day = nextDay,
                        nowDateTime = nowDateTime,
                        maghribTime = maghribByDate[nextDay.dateIso],
                        remindersEnabled = remindersEnabled,
                        onToggleReminder = toggleReminders,
                        onShare = {
                            shareReligiousEntry(context, ReligiousTimelineEntry.Single(nextDay))
                        },
                        onOpenDetail = {
                            detailEntry = ReligiousTimelineEntry.Single(nextDay)
                        }
                    )
                }
            }

            // 12 Aylık Hicri Takvim Şeridi
            item(key = "hijri_month_strip") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(
                        state = hijriRowState,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hijri_month_strip")
                    ) {
                        itemsIndexed(
                            items = hijriMonthTabs,
                            key = { _, item -> item.monthYear.key }
                        ) { index, tab ->
                            val isSelected = selectedHijriKey == tab.monthYear.key
                            HijriMonthPill(
                                tab = tab,
                                isSelected = isSelected,
                                onClick = {
                                    view.performExpressiveTick()
                                    selectedHijriKey = tab.monthYear.key
                                    if (selectedFilter == TimelineFilter.PAST) {
                                        selectedFilter = TimelineFilter.ALL
                                    } else {
                                        val alreadyVisible = sections.any {
                                            tab.monthYear.key in it.hijriMonthKeys
                                        }
                                        if (!alreadyVisible) {
                                            selectedFilter = TimelineFilter.ALL
                                        }
                                    }
                                    pendingScrollHijriKey = tab.monthYear.key
                                    coroutineScope.launch {
                                        hijriRowState.animateScrollToItem(index)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Tek Satırlık Kaydırılabilir Filtre Çipleri
            item(key = "filter_chips_row") {
                LazyRow(
                    state = filterRowState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("religious_days_category_row")
                ) {
                    itemsIndexed(
                        items = TimelineFilter.entries,
                        key = { _, filter -> filter.name }
                    ) { idx, filter ->
                        val isSelected = selectedFilter == filter
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                view.performExpressiveTick()
                                selectedFilter = if (isSelected && filter != TimelineFilter.ALL) {
                                    TimelineFilter.ALL
                                } else {
                                    filter
                                }
                                coroutineScope.launch {
                                    filterRowState.animateScrollToItem(idx)
                                }
                            },
                            label = {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("religious_filter_chip_${filter.name.lowercase(java.util.Locale.ROOT)}")
                        )
                    }
                }
            }

            if (sections.isEmpty()) {
                item(key = "empty_state") {
                    ReligiousDaysEmptyState(
                        hasSearchQuery = searchQuery.isNotBlank(),
                        isPastFilter = selectedFilter == TimelineFilter.PAST,
                        onResetFilters = { selectedFilter = TimelineFilter.ALL }
                    )
                }
            } else {
                sections.forEach { section ->
                    item(key = section.key) {
                        TimelineMonthHeader(
                            title = section.headerTitle,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        )
                    }

                    itemsIndexed(
                        items = section.entries,
                        key = { _, entry -> "${selectedFilter.name}_${entry.key}" }
                    ) { entryIdx, entry ->
                        val isPastSection = selectedFilter == TimelineFilter.PAST
                        val isLastInSection = entryIdx == section.entries.lastIndex
                        ReligiousTimelineRow(
                            entry = entry,
                            today = todayDate,
                            nowDateTime = nowDateTime,
                            maghribByDate = maghribByDate,
                            isPast = isPastSection,
                            showBottomConnector = !isLastInSection,
                            onClick = { detailEntry = entry }
                        )
                    }
                }
            }
        }
    }

    detailEntry?.let { selected ->
        ReligiousDayDetailSheet(
            entry = selected,
            nowDateTime = nowDateTime,
            maghribTime = maghribByDate[selected.primaryDay.dateIso],
            remindersEnabled = remindersEnabled,
            onToggleReminder = toggleReminders,
            onDismiss = { detailEntry = null }
        )
    }
}

@Composable
private fun HijriMonthPill(
    tab: HijriMonthTab,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val dotColor = tab.indicatorCategory?.let { cat ->
        val p = categoryPaletteFor(cat)
        if (isDark) p.timelineDotDark else p.timelineDotLight
    }
    val labelText = if (tab.showYearInPill) {
        "${tab.monthYear.monthName} ${tab.monthYear.year}"
    } else {
        tab.monthYear.monthName
    }

    Surface(
        shape = CircleShape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (isSelected) 1.4.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .heightIn(min = AppDimens.MinTouchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                contentDescription = buildString {
                    append("${tab.monthYear.monthName} ${tab.monthYear.year}")
                    if (tab.hasEvents) append(", dini gün içeriyor")
                }
            }
            .testTag("hijri_pill_${tab.monthYear.key}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun TimelineMonthHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun ReligiousTimelineRow(
    entry: ReligiousTimelineEntry,
    today: LocalDate,
    nowDateTime: LocalDateTime,
    maghribByDate: Map<String, String>,
    isPast: Boolean,
    showBottomConnector: Boolean,
    onClick: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val palette = remember(entry.category) { categoryPaletteFor(entry.category) }
    val dotColor = if (isDark) palette.timelineDotDark else palette.timelineDotLight
    val badgeBg = if (isDark) palette.timelineBadgeBgDark else palette.timelineBadgeBgLight
    val badgeFg = if (isDark) palette.timelineBadgeFgDark else palette.timelineBadgeFgLight

    val isToday = when (entry) {
        is ReligiousTimelineEntry.Single -> entry.day.isToday(today)
        is ReligiousTimelineEntry.BayramGroup -> entry.days.any { it.isToday(today) }
    }
    val badgeText = remember(entry, today, nowDateTime, maghribByDate) {
        formatEntryBadgeText(entry, today, nowDateTime, maghribByDate)
    }
    val eveningLabel = entry.primaryDay.getEveningStartLabel()

    val dayBadgeMain = when (entry) {
        is ReligiousTimelineEntry.Single -> entry.day.getDayNumber()
        is ReligiousTimelineEntry.BayramGroup -> {
            if (entry.startDate.month == entry.endDate.month) {
                "${entry.startDate.dayOfMonth}–${entry.endDate.dayOfMonth}"
            } else {
                "${entry.startDate.dayOfMonth}+"
            }
        }
    }
    val dayBadgeSub = entry.primaryDay.getShortMonthName()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .alpha(if (isPast) 0.68f else 1f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Sol dikey zaman çizelgesi hattı ve kategori rengi noktası
        Box(
            modifier = Modifier
                .width(20.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(
                        if (showBottomConnector) {
                            MaterialTheme.colorScheme.outlineVariant
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        }
                    )
            )
            Box(
                modifier = Modifier
                    .size(if (isToday) 13.dp else 10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Card(
            shape = RoundedCornerShape(AppDimens.ControlRadius),
            colors = CardDefaults.cardColors(
                containerColor = if (isToday) {
                    badgeBg.copy(alpha = if (isDark) 0.65f else 0.72f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ),
            border = BorderStroke(
                width = if (isToday) 1.4.dp else 0.9.dp,
                color = if (isToday) dotColor else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(AppDimens.ControlRadius))
                .clickable(role = Role.Button, onClick = onClick)
                .testTag("religious_day_item_${entry.key}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Sol büyük gün sayısı + kısa ay
                Surface(
                    shape = RoundedCornerShape(AppDimens.ChipRadius),
                    color = if (isPast) {
                        MaterialTheme.colorScheme.surfaceContainer
                    } else {
                        badgeBg
                    },
                    modifier = Modifier.size(width = 56.dp, height = 56.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    ) {
                        Text(
                            text = dayBadgeMain,
                            style = TabularNumberSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontSize = if (dayBadgeMain.length > 3) 14.sp else 19.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant else badgeFg,
                            maxLines = 1
                        )
                        Text(
                            text = dayBadgeSub,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (isPast) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                badgeFg.copy(alpha = 0.88f)
                            },
                            maxLines = 1
                        )
                    }
                }

                // Orta: Başlık (titleMedium bold) + Hicri + Gün + Akşam bilgisi
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (entry.isEstimated) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "Tahmini",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 13.sp),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    val secondaryLine = when (entry) {
                        is ReligiousTimelineEntry.Single -> "${entry.hijriDisplay} · ${entry.day.dayOfWeek}"
                        is ReligiousTimelineEntry.BayramGroup -> "${formatEntryDateRangeLabel(entry)} · ${entry.hijriDisplay}"
                    }
                    Text(
                        text = secondaryLine,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (eveningLabel != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NightsStay,
                                contentDescription = null,
                                tint = dotColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = eveningLabel,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = dotColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Sağ durum rozeti ("X gün" / "Bu akşam" / "Bugün")
                Surface(
                    shape = CircleShape,
                    color = when {
                        isToday -> dotColor
                        isPast -> MaterialTheme.colorScheme.surfaceContainer
                        else -> badgeBg
                    },
                    border = if (isPast) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    } else {
                        null
                    }
                ) {
                    Text(
                        text = badgeText,
                        style = TabularNumberSmall.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = when {
                            isToday -> if (isDark) Color(0xFF0A1424) else Color.White
                            isPast -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> badgeFg
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReligiousDaysEmptyState(
    hasSearchQuery: Boolean,
    isPastFilter: Boolean,
    onResetFilters: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppDimens.SpaceMD)
            .testTag("religious_days_empty_state")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceXL),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.EventBusy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = when {
                    hasSearchQuery -> "Aramanızla eşleşen dini gün bulunamadı."
                    isPastFilter -> "Bu dönemde geçmiş dini gün kaydı bulunmuyor."
                    else -> "Bu filtrede yaklaşan dini gün bulunmuyor."
                },
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            if (!hasSearchQuery && isPastFilter) {
                TextButton(
                    onClick = onResetFilters,
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                ) {
                    Text(
                        text = "Yaklaşanlara Dön",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp)
                    )
                }
            }
        }
    }
}
