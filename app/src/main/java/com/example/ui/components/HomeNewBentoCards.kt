package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.data.local.AppDatabase
import com.example.data.local.DailyTrackingBarPoint
import com.example.data.local.DailyVerseContent
import com.example.data.local.DailyVerseRepository
import com.example.data.local.EsmaulHusnaCatalog
import com.example.data.local.KazaPrayerLogic
import com.example.data.local.KazaPrayerRepository
import com.example.data.local.KazaPromptPreferences
import com.example.data.local.PrayerTrackingLogic
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.local.entity.PrayerTrackingEntity
import com.example.ui.theme.AppDimens
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LiquidGlassSheetHeader
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/**
 * YENİ KART 1: Namaz Takibi (Sabah, Öğle, İkindi, Akşam, Yatsı)
 * - Vakti girmemiş olanlar soluk ve pasif
 * - Dokununca 'kıldım' işareti (Room'da gün bazlı kayıt, gece yarısı sıfırlanır)
 * - Günlük seri (streak): 'X gün üst üste'
 * - Uzun basınca son 7 günün mini grafiği
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerTrackingBentoTile(
    today: PrayerDayEntity?,
    isLoadingTimes: Boolean,
    onOpenKaza: () -> Unit = {},
    onOpenPrayerStats: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val db = remember(context) { AppDatabase.getInstance(context) }
    val dao = remember(db) { db.prayerTrackingDao() }
    val kazaRepo = remember(db) { KazaPrayerRepository(db.kazaPrayerDao()) }

    var isResumed by remember { mutableStateOf(false) }
    var isInViewport by remember { mutableStateOf(true) }
    var nowDate by remember { mutableStateOf(LocalDate.now()) }
    var nowTime by remember { mutableStateOf(LocalTime.now()) }
    var showSevenDayChart by remember { mutableStateOf(false) }
    var showCardMenu by remember { mutableStateOf(false) }
    var kazaPromptHandled by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        isResumed = true
        nowDate = LocalDate.now()
        nowTime = LocalTime.now()
        onPauseOrDispose { isResumed = false }
    }

    // Pil dostu zamanlayıcı: yalnızca kart ekranda görünürken ve lifecycle resumed iken çalışır
    LaunchedEffect(isResumed, isInViewport) {
        if (!isResumed || !isInViewport) return@LaunchedEffect
        while (isActive) {
            nowDate = LocalDate.now()
            nowTime = LocalTime.now()
            delay(30_000L)
        }
    }

    val recentRecords by remember(dao) {
        dao.observeRecentDays(120)
    }.collectAsState(initial = emptyList())

    val todayIso = nowDate.toString()
    val todayRecord = remember(recentRecords, todayIso) {
        recentRecords.firstOrNull { it.dateIso == todayIso }
    }
    val slots = remember(today, todayRecord, nowTime) {
        PrayerTrackingLogic.buildSlotsForDay(today, todayRecord, nowTime)
    }
    val streakDays = remember(recentRecords, nowDate) {
        PrayerTrackingLogic.calculateStreak(recentRecords, nowDate)
    }
    val completedToday = todayRecord?.completedCount() ?: 0
    val isBeforeTodayFajr = remember(today, nowTime) {
        KazaPrayerLogic.isBeforeFajr(today, nowTime)
    }
    val missedSuggestion = remember(recentRecords, nowDate, kazaPromptHandled, isBeforeTodayFajr) {
        val handled = com.example.data.local.KazaAddedGuardPreferences.getHandledKeys(context)
        KazaPrayerLogic.findYesterdayMissedPrayers(recentRecords, handled, nowDate, isBeforeTodayFajr)
    }
    val canPromptToday = remember(todayIso, kazaPromptHandled) {
        !kazaPromptHandled && KazaPromptPreferences.shouldPromptToday(context, todayIso)
    }

    BentoCardShell(
        onLongClick = onOpenPrayerStats,
        contentDescriptionText = "Namaz takibi. Bugün $completedToday / 5 vakit işaretlendi. Seri $streakDays gün. İstatistikler için basılı tutun.",
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                isInViewport = coords.isAttached &&
                    !bounds.isEmpty &&
                    bounds.bottom > 0f &&
                    (view.height == 0 || bounds.top < view.height.toFloat())
            }
            .testTag("home_bento_prayer_tracking")
    ) {
        BentoCardHeaderRow(
            icon = Icons.Outlined.CheckCircle,
            title = "Namaz Takibi",
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (streakDays > 0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = if (streakDays > 0) {
                                "$streakDays gün üst üste"
                            } else {
                                "$completedToday / 5 vakit"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (streakDays > 0) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            view.performExpressiveTick()
                            onOpenPrayerStats()
                        },
                        modifier = Modifier.testTag("prayer_tracking_chart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BarChart,
                            contentDescription = "Namaz istatistiklerini aç",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = {
                                view.performExpressiveTick()
                                showCardMenu = true
                            },
                            modifier = Modifier.testTag("prayer_tracking_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Namaz takibi menüsü",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showCardMenu,
                            onDismissRequest = { showCardMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Kaza Namazlarım") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    showCardMenu = false
                                    onOpenKaza()
                                },
                                modifier = Modifier.testTag("prayer_tracking_menu_kaza")
                            )
                            DropdownMenuItem(
                                text = { Text("İstatistikler") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.BarChart,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    showCardMenu = false
                                    onOpenPrayerStats()
                                },
                                modifier = Modifier.testTag("prayer_tracking_menu_stats")
                            )
                        }
                    }
                }
            }
        )

        if (today == null && isLoadingTimes) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(5) {
                    BentoShimmerBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp),
                        cornerRadius = 16.dp
                    )
                }
            }
        } else if (today == null) {
            Text(
                text = "Vakit verisi bekleniyor",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                slots.forEach { slot ->
                    PrayerTrackingCircleItem(
                        slot = slot,
                        onToggle = {
                            scope.launch {
                                val updated = dao.togglePrayer(todayIso, slot.key)
                                val doneNow = updated?.isPrayerDone(slot.key) == true
                                if (doneNow) {
                                    view.performExpressiveConfirm()
                                    if (slot.key == PrayerTrackingEntity.KEY_FAJR) {
                                        com.example.service.AlarmService.cancelPendingSnooze(context)
                                    }
                                } else {
                                    view.performExpressiveTick()
                                }
                                com.example.alarm.DayTimelineReminderScheduler.rescheduleAll(context)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("prayer_track_item_${slot.key}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (completedToday == 5) {
                        "Maşallah, bugünün tüm vakitleri tamamlandı"
                    } else {
                        "Vakti giren namazı işaretleyin · İstatistikler için basılı tut"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (missedSuggestion != null && canPromptToday) {
                Surface(
                    shape = RoundedCornerShape(AppDimens.ChipRadius),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kaza_suggestion_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Dün işaretlenmeyen ${missedSuggestion.totalCount} vakit",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    view.performExpressiveConfirm()
                                    com.example.data.local.KazaAddedGuardPreferences.markHandled(
                                        context,
                                        missedSuggestion.dateIso,
                                        missedSuggestion.prayerKeys
                                    )
                                    KazaPromptPreferences.markHandledToday(context, todayIso)
                                    kazaPromptHandled = true
                                    scope.launch {
                                        val prev = dao.getDayDirect(missedSuggestion.dateIso)
                                            ?: PrayerTrackingEntity(dateIso = missedSuggestion.dateIso)
                                        val keys = missedSuggestion.prayerKeys.toSet()
                                        dao.upsertDay(
                                            prev.copy(
                                                fajrDone = prev.fajrDone || PrayerTrackingEntity.KEY_FAJR in keys,
                                                dhuhrDone = prev.dhuhrDone || PrayerTrackingEntity.KEY_DHUHR in keys,
                                                asrDone = prev.asrDone || PrayerTrackingEntity.KEY_ASR in keys,
                                                maghribDone = prev.maghribDone || PrayerTrackingEntity.KEY_MAGHRIB in keys,
                                                ishaDone = prev.ishaDone || PrayerTrackingEntity.KEY_ISHA in keys,
                                                updatedAt = System.currentTimeMillis()
                                            )
                                        )
                                        com.example.alarm.DayTimelineReminderScheduler.rescheduleAll(context)
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("kaza_suggestion_done_button")
                            ) {
                                Text("Kıldım")
                            }
                            TextButton(
                                onClick = {
                                    view.performExpressiveConfirm()
                                    val unadded = com.example.data.local.KazaAddedGuardPreferences.claimUnaddedKeys(
                                        context,
                                        missedSuggestion.dateIso,
                                        missedSuggestion.prayerKeys
                                    )
                                    KazaPromptPreferences.markHandledToday(context, todayIso)
                                    kazaPromptHandled = true
                                    if (unadded.isNotEmpty()) {
                                        val deltas = unadded.associateWith { 1 }
                                        scope.launch {
                                            kazaRepo.addCounts(deltas)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("kaza_suggestion_confirm_button")
                            ) {
                                Text("Kazaya ekle", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSevenDayChart) {
        val chartPoints = remember(recentRecords, nowDate) {
            PrayerTrackingLogic.buildLast7DaysChart(recentRecords, nowDate)
        }
        PrayerTracking7DaySheet(
            points = chartPoints,
            streakDays = streakDays,
            onDismiss = { showSevenDayChart = false }
        )
    }
}

@Composable
private fun PrayerTrackingCircleItem(
    slot: com.example.data.local.TrackedPrayerSlot,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val circleColor by animateColorAsState(
        targetValue = when {
            slot.isDone -> MaterialTheme.colorScheme.primary
            slot.isEntered -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "prayer_circle_bg_${slot.key}"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (slot.isDone) 1f else 0.72f,
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "prayer_check_scale_${slot.key}"
    )

    val stateDesc = when {
        slot.isDone -> "${slot.label} kılındı, geri almak için dokunun"
        slot.isEntered -> "${slot.label} vakti (${slot.timeText}) kılındı olarak işaretle"
        else -> "${slot.label} vakti henüz girmedi (${slot.timeText})"
    }

    Column(
        modifier = modifier
            .heightIn(min = AppDimens.MinTouchTarget)
            .clip(RoundedCornerShape(AppDimens.ChipRadius))
            .then(
                if (slot.isEntered) {
                    Modifier.clickable(
                        role = Role.Checkbox,
                        onClick = onToggle
                    )
                } else {
                    Modifier
                }
            )
            .alpha(if (slot.isEntered) 1f else 0.42f)
            .padding(vertical = 4.dp)
            .semantics { contentDescription = stateDesc },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(circleColor)
                .border(
                    width = if (slot.isDone) 0.dp else 1.5.dp,
                    color = when {
                        slot.isDone -> MaterialTheme.colorScheme.primary
                        slot.isEntered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (slot.isDone) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(18.dp)
                        .scale(checkScale)
                )
            } else {
                Text(
                    text = slot.timeText.ifBlank { "--" },
                    style = TabularNumberSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Text(
            text = slot.shortLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (slot.isDone) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (slot.isDone) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrayerTracking7DaySheet(
    points: List<DailyTrackingBarPoint>,
    streakDays: Int,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            LiquidGlassSheetHeader {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Son 7 Gün Namaz Takibi",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (streakDays > 0) {
                                "Aktif seri: $streakDays gün üst üste"
                            } else {
                                "Günlük 5 vakit tamamlama grafiği"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        modifier = Modifier.testTag("prayer_tracking_7day_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenHorizontal)
                .padding(top = AppDimens.SpaceSM, bottom = AppDimens.SpaceXL),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
        ) {
            Surface(
                shape = RoundedCornerShape(AppDimens.CardRadius),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceLG),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    points.forEach { pt ->
                        val ratio = (pt.completedCount / 5f).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${pt.completedCount}/5",
                                style = TabularNumberSmall.copy(fontSize = 11.sp),
                                color = if (pt.completedCount == 5) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .height(92.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                if (ratio > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(ratio)
                                            .clip(CircleShape)
                                            .background(
                                                if (pt.completedCount == 5) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                                }
                                            )
                                    )
                                }
                            }
                            Text(
                                text = if (pt.isToday) "Bugün" else pt.dayShortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (pt.isToday) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (pt.isToday) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * YENİ KART 2: Günün Ayeti
 * - Tarihe göre deterministik seçim
 * - Arapça metin (QuranTextRepository önbelleğinden) + Türkçe meal (tr.diyanet Room önbellekli)
 * - İnternet yoksa sadece Arapça
 * - Dokununca Kur'an'da o sayfa açılır; Paylaş ikonu ACTION_SEND ile paylaşır
 */
@Composable
fun DailyVerseBentoTile(
    onOpenKuranAtPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val repository = remember(context) {
        val db = AppDatabase.getInstance(context)
        DailyVerseRepository(
            quranDao = db.quranDao(),
            dailyVerseDao = db.dailyVerseDao()
        )
    }

    var todayDate by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        val current = LocalDate.now()
        if (current != todayDate) {
            todayDate = current
        }
        onPauseOrDispose { }
    }

    var verseContent by remember { mutableStateOf<DailyVerseContent?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(todayDate) {
        isLoading = true
        verseContent = runCatching { repository.getVerseForDate(todayDate) }.getOrNull()
        isLoading = false
    }

    val currentVerse = verseContent
    val referenceTag = currentVerse?.let {
        "${it.surahNameTr} ${it.spec.surahNumber}:${it.spec.ayahNumber}"
    }.orEmpty()

    BentoCardShell(
        onClick = currentVerse?.let { verse -> { onOpenKuranAtPage(verse.mushafPage) } },
        contentDescriptionText = if (currentVerse != null) {
            "Günün ayeti, $referenceTag. ${currentVerse.turkishMeal ?: ""} Kur'an'da ilgili sayfayı açmak için dokunun."
        } else {
            "Günün ayeti yükleniyor"
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_bento_daily_verse")
    ) {
        BentoCardHeaderRow(
            icon = Icons.Outlined.AutoAwesome,
            title = "Günün Ayeti",
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (referenceTag.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = referenceTag,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (currentVerse != null) {
                        IconButton(
                            onClick = {
                                view.performExpressiveTick()
                                val shareBody = buildString {
                                    append(currentVerse.arabicText)
                                    if (!currentVerse.turkishMeal.isNullOrBlank()) {
                                        append("\n\n\"")
                                        append(currentVerse.turkishMeal)
                                        append("\"")
                                    }
                                    append("\n— ")
                                    append(referenceTag)
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Günün Ayeti · $referenceTag")
                                    putExtra(Intent.EXTRA_TEXT, shareBody)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Ayeti Paylaş"))
                            },
                            modifier = Modifier.testTag("daily_verse_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Günün ayetini paylaş",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        )

        when {
            isLoading -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BentoShimmerBox(modifier = Modifier.fillMaxWidth().height(24.dp), cornerRadius = 10.dp)
                    BentoShimmerBox(modifier = Modifier.fillMaxWidth(0.82f).height(18.dp), cornerRadius = 10.dp)
                }
            }
            currentVerse == null -> {
                Text(
                    text = "Günün ayeti şu anda hazırlanamadı.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = currentVerse.arabicText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 21.sp,
                            lineHeight = 35.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!currentVerse.turkishMeal.isNullOrBlank()) {
                    Text(
                        text = currentVerse.turkishMeal,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "Sayfa ${currentVerse.mushafPage} · Mushaf'ta aç",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * İSTEĞE BAĞLI KART: Günün Esması (Esmaül Hüsna)
 * Varsayılan olarak gizlidir; 'Kartları düzenle' menüsünden açılabilir.
 */
@Composable
fun EsmaulHusnaBentoTile(
    onOpenEsmaulHusna: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayDate = remember { LocalDate.now() }
    val item = remember(todayDate) { EsmaulHusnaCatalog.esmaForDate(todayDate) }

    BentoCardShell(
        onClick = { onOpenEsmaulHusna(item.number) },
        contentDescriptionText = "Günün esması: ${item.turkish}. ${item.meaning}. Tüm 99 ismi açmak için dokunun.",
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_bento_esmaul_husna")
    ) {
        BentoCardHeaderRow(
            icon = Icons.Outlined.AutoAwesome,
            title = "Günün Esması",
            trailing = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "#${item.number} / 99",
                        style = TabularNumberSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.turkish,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.meaning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "99 ismi gör ve zikret",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = item.arabic,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }
}

