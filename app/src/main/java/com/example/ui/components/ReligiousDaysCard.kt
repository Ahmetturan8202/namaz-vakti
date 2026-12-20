package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppDatabase
import com.example.data.local.ReligiousDaysCatalog
import com.example.data.model.ReligiousCategory
import com.example.data.model.ReligiousDay
import com.example.ui.theme.AppDimens
import com.example.ui.theme.TabularNumberSmall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
 * Dini Günler ve Hicri Takvim için ortak liste bileşeni.
 * Hem ReligiousDaysScreen hem ReligiousDaysBottomSheet aynı veri kaynağını,
 * aynı "Sıradaki" hesabını ve aynı akşam (maghrib) geri sayımını kullanır.
 */
@Composable
fun ReligiousDaysCard(
    modifier: Modifier = Modifier,
    initialCategory: ReligiousCategory = ReligiousCategory.ALL,
    scope: ReligiousDaysScope = ReligiousDaysScope.Upcoming,
    showHeader: Boolean = true,
    showNextHero: Boolean = true,
    searchQuery: String = "",
    maxHeight: Dp? = null
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(initialCategory) }
    var expandedDayId by remember { mutableStateOf<String?>(null) }
    var isPastExpanded by remember { mutableStateOf(false) }

    // Dakika başına güncellenen yerel tarih-saat (UTC kayması yok)
    val nowDateTime by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(30_000L)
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

    val nextDay = remember(todayDate) {
        ReligiousDaysCatalog.getNextReligiousDay(todayDate)
    }

    val yearFilter = (scope as? ReligiousDaysScope.Year)?.year
    val filteredAll = remember(selectedCategory, yearFilter, searchQuery, todayDate) {
        ReligiousDaysCatalog.searchAndFilter(
            query = searchQuery,
            category = selectedCategory,
            year = yearFilter,
            onlyUpcoming = false,
            referenceDate = todayDate
        )
    }

    val upcomingList = remember(filteredAll, todayDate) {
        filteredAll.filter { it.isUpcoming(todayDate) }
    }
    val pastList = remember(filteredAll, todayDate) {
        filteredAll.filter { !it.isUpcoming(todayDate) }
            .sortedByDescending { it.dateIso }
    }

    val categoryOptions = remember {
        listOf(
            ReligiousCategory.ALL to "Tümü",
            ReligiousCategory.KANDIL to "Kandiller",
            ReligiousCategory.BAYRAM to "Bayramlar",
            ReligiousCategory.MUBARAK_MONTH to "Üç Aylar",
            ReligiousCategory.SPECIAL_DAY to "Özel Günler"
        )
    }
    val categoryRowState = rememberLazyListState()
    LaunchedEffect(selectedCategory) {
        val idx = categoryOptions.indexOfFirst { it.first == selectedCategory }
        if (idx >= 0) {
            categoryRowState.animateScrollToItem(idx)
        }
    }

    // Seçilen yıl/kapsama göre geçmiş bölümünün görünürlüğü
    val showPastSection = pastList.isNotEmpty() && when (scope) {
        ReligiousDaysScope.Upcoming -> true
        ReligiousDaysScope.AllYears -> true
        is ReligiousDaysScope.Year -> true
    }
    val effectiveHeaderSubtitle = when (scope) {
        ReligiousDaysScope.Upcoming -> "Yaklaşan dini günler (tüm yıllar)"
        ReligiousDaysScope.AllYears -> "Tüm yıllar · Diyanet & Tahmini"
        is ReligiousDaysScope.Year -> "${scope.year} Yılı Takvimi"
    }
    val totalCount = upcomingList.size + pastList.size

    Card(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .then(if (maxHeight != null) Modifier.heightIn(max = maxHeight) else Modifier)
            .testTag("religious_days_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceSM)
        ) {
            if (showHeader) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = "Dini Günler Takvimi",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(AppDimens.SpaceSM))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dini Günler & Hicri Takvim",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = effectiveHeaderSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "$totalCount Tarih",
                            style = TabularNumberSmall,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppDimens.SpaceSM))
            }

            if (showNextHero && nextDay != null) {
                NextReligiousDayHero(
                    day = nextDay,
                    nowDateTime = nowDateTime,
                    maghribTime = maghribByDate[nextDay.dateIso],
                    onClick = {
                        expandedDayId = if (expandedDayId == nextDay.id) null else nextDay.id
                    }
                )
                Spacer(modifier = Modifier.height(AppDimens.SpaceSM))
            }

            // Kaydırılabilir Kategori Filtre Çipleri (seçili olan otomatik görünür alana kayar)
            LazyRow(
                state = categoryRowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("religious_days_category_row"),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                itemsIndexed(categoryOptions, key = { _, item -> item.first.name }) { _, (cat, label) ->
                    val isSelected = selectedCategory == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedCategory = if (isSelected && cat != ReligiousCategory.ALL) {
                                ReligiousCategory.ALL
                            } else {
                                cat
                            }
                        },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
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
                            .testTag("religious_category_chip_${cat.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppDimens.SpaceXS))

            if (upcomingList.isEmpty() && pastList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppDimens.SpaceXL),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Seçilen kritere uygun dini gün bulunamadı.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = true)
                        .testTag("religious_days_list"),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                    contentPadding = PaddingValues(bottom = AppDimens.SpaceXS)
                ) {
                    if (upcomingList.isEmpty() && scope == ReligiousDaysScope.Upcoming) {
                        item(key = "empty_upcoming") {
                            Text(
                                text = "Bu filtrede yaklaşan dini gün bulunmuyor.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = AppDimens.SpaceMD)
                            )
                        }
                    }

                    items(upcomingList, key = { it.id }) { day ->
                        val isExpanded = expandedDayId == day.id
                        ReligiousDayListItem(
                            day = day,
                            isExpanded = isExpanded,
                            isPast = false,
                            nowDateTime = nowDateTime,
                            maghribTime = maghribByDate[day.dateIso],
                            onClick = {
                                expandedDayId = if (isExpanded) null else day.id
                            },
                            onShare = { shareReligiousDay(context, day) }
                        )
                    }

                    if (showPastSection) {
                        item(key = "past_group_header") {
                            Spacer(modifier = Modifier.height(AppDimens.SpaceXS))
                            PastGroupHeader(
                                count = pastList.size,
                                isExpanded = isPastExpanded,
                                onClick = { isPastExpanded = !isPastExpanded }
                            )
                        }

                        if (isPastExpanded) {
                            items(pastList, key = { "past_${it.id}" }) { day ->
                                val isExpanded = expandedDayId == day.id
                                ReligiousDayListItem(
                                    day = day,
                                    isExpanded = isExpanded,
                                    isPast = true,
                                    nowDateTime = nowDateTime,
                                    maghribTime = maghribByDate[day.dateIso],
                                    onClick = {
                                        expandedDayId = if (isExpanded) null else day.id
                                    },
                                    onShare = { shareReligiousDay(context, day) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PastGroupHeader(
    count: Int,
    isExpanded: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouchTarget)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("religious_days_past_header")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceSM, vertical = AppDimens.SpaceXS),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(AppDimens.SpaceXS))
            Text(
                text = "Geçmiş ($count)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (isExpanded) "Gizle" else "Göster",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (isExpanded) "Geçmiş günleri gizle" else "Geçmiş günleri göster",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NextReligiousDayHero(
    day: ReligiousDay,
    nowDateTime: LocalDateTime,
    maghribTime: String?,
    onClick: () -> Unit
) {
    val today = nowDateTime.toLocalDate()
    val isToday = day.isToday(today)
    val eveningLabel = day.getEveningStartLabel()
    val eveningCountdown = day.getEveningCountdownText(nowDateTime, maghribTime)
    val badgeText = if (day.isEveningStart && isToday && eveningCountdown != null) {
        if (eveningCountdown.startsWith("Bu gece")) "Bu gece" else "Bu akşam"
    } else {
        day.getRemainingDaysText(today)
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable { onClick() }
            .testTag("next_religious_day_hero")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceSM),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "SIRADAKİ DİNİ GÜN",
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.6.sp
                    )
                    if (day.isEstimated) {
                        EstimatedBadge()
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = badgeText,
                        style = TabularNumberSmall,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = day.name,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "${day.getFormattedDate()} ${day.dayOfWeek} · ${day.hijriDate}",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (eveningLabel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NightsStay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = buildString {
                            append(eveningLabel)
                            if (!eveningCountdown.isNullOrBlank()) {
                                append(" · ")
                                append(eveningCountdown)
                            }
                        },
                        style = TabularNumberSmall,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ReligiousDayListItem(
    day: ReligiousDay,
    isExpanded: Boolean,
    isPast: Boolean,
    nowDateTime: LocalDateTime,
    maghribTime: String?,
    onClick: () -> Unit,
    onShare: () -> Unit
) {
    val today = nowDateTime.toLocalDate()
    val diff = day.getDaysDifference(today)
    val isToday = diff == 0L
    val eveningLabel = day.getEveningStartLabel()
    val eveningCountdown = if (!isPast) day.getEveningCountdownText(nowDateTime, maghribTime) else null

    val containerColor = when {
        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        isPast -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = when {
        isToday || isExpanded -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (isToday || isExpanded) 1.2.dp else 0.8.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isPast) 0.72f else 1f)
            .clip(RoundedCornerShape(24.dp))
            .clickable { onClick() }
            .animateContentSize(animationSpec = spring())
            .testTag("religious_day_item_${day.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceSM, vertical = AppDimens.SpaceSM)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Sol Tarih Bloğu
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isPast) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier.size(width = 50.dp, height = 52.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = day.getDayNumber(),
                            style = TabularNumberSmall,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isPast) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                        Text(
                            text = day.getShortMonthName(),
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 11.sp,
                            color = if (isPast) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.width(AppDimens.SpaceSM))

                // Orta Başlık, Hicri tarih ve Kandil akşam açıklaması
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = day.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPast) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (day.isEstimated) {
                            EstimatedBadge()
                        }
                    }

                    Text(
                        text = "${day.hijriDate} · ${day.dayOfWeek}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (eveningLabel != null) {
                        Text(
                            text = if (isToday && !eveningCountdown.isNullOrBlank()) {
                                "$eveningLabel · $eveningCountdown"
                            } else {
                                eveningLabel
                            },
                            style = TabularNumberSmall,
                            fontSize = 13.sp,
                            color = if (isPast) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(AppDimens.SpaceXS))

                // Sağ Rozet & Genişletme İkonu
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            isToday -> MaterialTheme.colorScheme.primary
                            isPast -> MaterialTheme.colorScheme.surfaceContainerHigh
                            diff <= 7 -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            0.8.dp,
                            when {
                                isToday || (!isPast && diff <= 7) -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Text(
                            text = day.getRemainingDaysText(today),
                            style = TabularNumberSmall,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                isToday -> MaterialTheme.colorScheme.onPrimary
                                !isPast && diff <= 7 -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Daralt" else "Genişlet",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Genişletilebilir Detay Bölümü
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppDimens.SpaceSM),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (!isPast && eveningCountdown != null) {
                        Text(
                            text = "Akşam Başlangıcı: $eveningCountdown",
                            style = TabularNumberSmall,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = "Anlam ve Önemi",
                        style = MaterialTheme.typography.titleSmall,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = day.spiritualSignificance,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Tavsiye Edilen İbadetler",
                        style = MaterialTheme.typography.titleSmall,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = day.recommendedWorship,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = onShare,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Paylaş",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EstimatedBadge() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = "Tahmini",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private fun shareReligiousDay(context: Context, day: ReligiousDay) {
    val shareText = buildString {
        appendLine("${day.name} (${day.hijriDate}${if (day.isEstimated) " · Tahmini" else ""})")
        appendLine("Miladi Tarih: ${day.getFormattedDate()} ${day.dayOfWeek}")
        day.getEveningStartLabel()?.let { appendLine("Başlangıç: $it") }
        appendLine()
        appendLine("Anlamı:")
        appendLine(day.spiritualSignificance)
        appendLine()
        appendLine("Tavsiye Edilen İbadetler:")
        appendLine(day.recommendedWorship)
        appendLine()
        appendLine("Namaz Vakti & Diyanet Takvimi ile paylaşıldı.")
    }

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, day.name)
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    context.startActivity(Intent.createChooser(intent, "${day.name} Paylaş"))
}
