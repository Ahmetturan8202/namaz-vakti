package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.DayTimelineReminderScheduler
import com.example.data.local.DayTimelineLogic
import com.example.data.local.DayTimelinePreferences
import com.example.data.local.DayTimelineSnapshot
import com.example.data.local.TeheccudReminderMode
import com.example.data.local.TimelineInterval
import com.example.data.local.entity.PrayerDayEntity
import com.example.ui.components.IslamicPatternBackground
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DayTimelineScreen(
    today: PrayerDayEntity?,
    upcomingDays: List<PrayerDayEntity>,
    onNavigateBack: () -> Unit
) {
    BackHandler(onBack = onNavigateBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(context) {
        DayTimelinePreferences.ensureInitialized(context)
    }
    val reminderConfig by DayTimelinePreferences.config.collectAsStateWithLifecycle()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            nowMs = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    val yesterday = remember(today, upcomingDays) {
        val todayDate = today?.date ?: return@remember null
        val target = runCatching { java.time.LocalDate.parse(todayDate).minusDays(1).toString() }.getOrNull()
        upcomingDays.firstOrNull { it.date == target }
    }

    val tomorrow = remember(today, upcomingDays) {
        val todayDate = today?.date ?: return@remember null
        val target = runCatching { java.time.LocalDate.parse(todayDate).plusDays(1).toString() }.getOrNull()
        upcomingDays.firstOrNull { it.date == target }
    }

    val snapshot = remember(yesterday, today, tomorrow, nowMs) {
        today?.let { DayTimelineLogic.computeTimelineForClock(yesterday, it, tomorrow, nowMs) }
    }

    var selectedInterval by remember { mutableStateOf<TimelineInterval?>(null) }

    fun updateReminders(transform: (com.example.data.local.DayTimelineReminderConfig) -> com.example.data.local.DayTimelineReminderConfig) {
        val updated = transform(reminderConfig)
        DayTimelinePreferences.save(context, updated)
        scope.launch {
            DayTimelineReminderScheduler.rescheduleAll(context)
        }
    }

    IslamicPatternBackground(
        modifier = Modifier
            .fillMaxSize()
            .testTag("day_timeline_screen")
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpaceXS, vertical = AppDimens.SpaceXXS),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("day_timeline_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Geri dön",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "Günün Zaman Çizelgesi",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (snapshot == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Bugünün vakit verisi bekleniyor.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppDimens.ScreenHorizontal,
                        end = AppDimens.ScreenHorizontal,
                        top = AppDimens.SpaceSM,
                        bottom = AppDimens.SpaceXL
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
                ) {
                    // Kerahat üst bilgilendirme bandı
                    if (snapshot.activeKerahat != null) {
                        item(key = "kerahat_banner") {
                            Surface(
                                shape = RoundedCornerShape(AppDimens.CardRadius),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("timeline_kerahat_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(AppDimens.SpaceMD),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = "Kerahat bilgisi",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = "${snapshot.activeKerahat.type.title} içindesiniz. Bitmesine yaklaşık ${snapshot.activeKerahatMinutesLeft} dakika kaldı.",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }

                    // Güneş yayı kartı
                    item(key = "solar_arc") {
                        LiquidGlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AppDimens.CardRadius)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppDimens.SpaceMD),
                                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WbTwilight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = if (snapshot.isDaytime) "Güneşin Gün İçi Yayı" else "Gece Vakti",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                SolarArcCanvas(
                                    snapshot = snapshot,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    snapshot.prayers.forEach { marker ->
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = marker.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = marker.timeText,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = if (snapshot.usedTomorrowFallback) {
                                        "${DayTimelineLogic.APPROX_NOTE_TR} Yarının verisi bulunamadığından bugünün imsak saati esas alındı."
                                    } else {
                                        DayTimelineLogic.APPROX_NOTE_TR
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item(key = "periods_header") {
                        Text(
                            text = "Özel Zaman Dilimleri",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    items(snapshot.intervals, key = { it.type.id }) { interval ->
                        val isActiveNow = interval.contains(nowMs)
                        Surface(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            color = when {
                                isActiveNow && interval.type.isKerahat -> MaterialTheme.colorScheme.tertiaryContainer
                                isActiveNow -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isActiveNow) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .clickable { selectedInterval = interval }
                                .testTag("timeline_interval_${interval.type.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppDimens.SpaceMD, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = interval.type.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isActiveNow) "Şu an içinde · Açıklama için dokunun"
                                        else "Açıklama için dokunun",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${interval.startText} – ${interval.endText}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (interval.type.isKerahat) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Hatırlatıcılar (varsayılan tümü KAPALI)
                    item(key = "reminders_card") {
                        LiquidGlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AppDimens.CardRadius)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppDimens.SpaceMD),
                                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "İsteğe Bağlı Hatırlatıcılar",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                ReminderToggleRow(
                                    title = "Teheccüd hatırlatıcısı",
                                    subtitle = if (reminderConfig.teheccudMode == TeheccudReminderMode.LAST_THIRD_START)
                                        "Gecenin son üçte biri başladığında"
                                    else "İmsaktan ${reminderConfig.teheccudMinutesBeforeImsak} dk önce",
                                    checked = reminderConfig.teheccudEnabled,
                                    onCheckedChange = { checked -> updateReminders { it.copy(teheccudEnabled = checked) } },
                                    testTag = "timeline_teheccud_switch"
                                )
                                if (reminderConfig.teheccudEnabled) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TeheccudReminderMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = reminderConfig.teheccudMode == mode,
                                                onClick = { updateReminders { it.copy(teheccudMode = mode) } },
                                                label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                                            )
                                        }
                                    }
                                    if (reminderConfig.teheccudMode == TeheccudReminderMode.BEFORE_IMSAK) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(15, 30, 45, 60).forEach { mins ->
                                                FilterChip(
                                                    selected = reminderConfig.teheccudMinutesBeforeImsak == mins,
                                                    onClick = { updateReminders { it.copy(teheccudMinutesBeforeImsak = mins) } },
                                                    label = { Text("$mins dk") },
                                                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                                                )
                                            }
                                        }
                                    }
                                }

                                ReminderToggleRow(
                                    title = "Kuşluk hatırlatıcısı",
                                    subtitle = "İşrak / kuşluk vakti girdiğinde",
                                    checked = reminderConfig.kuslukEnabled,
                                    onCheckedChange = { checked -> updateReminders { it.copy(kuslukEnabled = checked) } },
                                    testTag = "timeline_kusluk_switch"
                                )

                                ReminderToggleRow(
                                    title = "Vaktin çıkmasına yakın uyar",
                                    subtitle = "Kılındı işaretlenmediyse ${reminderConfig.prayerExitMinutes} dk önce (Sabah, İkindi, Yatsı)",
                                    checked = reminderConfig.prayerExitEnabled,
                                    onCheckedChange = { checked -> updateReminders { it.copy(prayerExitEnabled = checked) } },
                                    testTag = "timeline_exit_switch"
                                )
                                if (reminderConfig.prayerExitEnabled) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(15, 30, 45, 60).forEach { mins ->
                                            FilterChip(
                                                selected = reminderConfig.prayerExitMinutes == mins,
                                                onClick = { updateReminders { it.copy(prayerExitMinutes = mins) } },
                                                label = { Text("$mins dk") },
                                                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    selectedInterval?.let { interval ->
        AlertDialog(
            onDismissRequest = { selectedInterval = null },
            title = { Text(interval.type.title) },
            text = {
                Text("${interval.startText} – ${interval.endText}\n\n${interval.type.explanation}")
            },
            confirmButton = {
                TextButton(
                    onClick = { selectedInterval = null },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                ) {
                    Text("Tamam")
                }
            }
        )
    }
}

@Composable
fun SolarArcCanvas(
    snapshot: DayTimelineSnapshot,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val activeColor = MaterialTheme.colorScheme.primary
    val kerahatColor = MaterialTheme.colorScheme.tertiary
    val sunFill = MaterialTheme.colorScheme.primary

    Canvas(modifier = modifier) {
        val horizontalPad = 24.dp.toPx()
        val bottomPad = 18.dp.toPx()
        val topPad = 18.dp.toPx()
        val arcWidth = (size.width - horizontalPad * 2f).coerceAtLeast(10f)
        val arcRadius = (arcWidth / 2f).coerceAtMost((size.height - topPad - bottomPad).coerceAtLeast(10f))
        val centerX = size.width / 2f
        val baselineY = size.height - bottomPad
        val topLeft = Offset(centerX - arcRadius, baselineY - arcRadius)
        val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

        // Ufuk çizgisi
        drawLine(
            color = trackColor,
            start = Offset(horizontalPad, baselineY),
            end = Offset(size.width - horizontalPad, baselineY),
            strokeWidth = 2.dp.toPx()
        )

        // Arka yay
        drawArc(
            color = trackColor.copy(alpha = 0.55f),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
        )

        // Kerahat dilimlerini yay üzerinde ince vurguyla çiz
        val daySpan = (snapshot.maghribMillis - snapshot.sunriseMillis).coerceAtLeast(1L).toFloat()
        snapshot.intervals.filter { it.type.isKerahat }.forEach { k ->
            val s = ((k.startMillis - snapshot.sunriseMillis).toFloat() / daySpan).coerceIn(0f, 1f)
            val e = ((k.endMillis - snapshot.sunriseMillis).toFloat() / daySpan).coerceIn(0f, 1f)
            if (e > s) {
                drawArc(
                    color = kerahatColor.copy(alpha = 0.65f),
                    startAngle = 180f + s * 180f,
                    sweepAngle = (e - s) * 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Butt)
                )
            }
        }

        // Gündüz ilerlemesi
        if (snapshot.isDaytime) {
            drawArc(
                color = activeColor,
                startAngle = 180f,
                sweepAngle = snapshot.solarArcProgress * 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
            )
            val angleRad = (180.0 + snapshot.solarArcProgress * 180.0) * PI / 180.0
            val dotX = centerX + (arcRadius * cos(angleRad)).toFloat()
            val dotY = baselineY + (arcRadius * sin(angleRad)).toFloat()
            drawCircle(
                color = sunFill.copy(alpha = 0.22f),
                radius = 14.dp.toPx(),
                center = Offset(dotX, dotY)
            )
            drawCircle(
                color = sunFill,
                radius = 7.dp.toPx(),
                center = Offset(dotX, dotY)
            )
        }
    }
}

@Composable
private fun ReminderToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
