package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.PredictiveBackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppDatabase
import com.example.data.local.ImsakiyeRow
import com.example.data.local.RamadanHelper
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.remote.DiyanetApiService
import com.example.data.remote.DiyanetVakit
import com.example.ui.theme.AppDimens
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveTick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.CancellationException

@Composable
fun ImsakiyeScreen(
    cityLabel: String,
    districtLabel: String,
    diyanetId: String,
    onNavigateBack: () -> Unit
) {
    PredictiveBackHandler { progress ->
        try {
            progress.collect { }
            onNavigateBack()
        } catch (_: CancellationException) {
        }
    }

    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val trLocale = remember { Locale.forLanguageTag("tr-TR") }
    val dateFormatter = remember(trLocale) { DateTimeFormatter.ofPattern("d MMM EEE", trLocale) }
    val fullFormatter = remember(trLocale) { DateTimeFormatter.ofPattern("d MMMM yyyy", trLocale) }

    val today = remember { LocalDate.now() }
    val period = remember(today) { RamadanHelper.getDisplayPeriod(today) }
    val ramadanStatus = remember(today) { RamadanHelper.resolveStatus(today) }

    var daysByIso by remember { mutableStateOf<Map<String, PrayerDayEntity>>(emptyMap()) }
    var isFetching by remember { mutableStateOf(false) }
    var fetchAttempted by remember { mutableStateOf(false) }

    suspend fun loadFromRoom(): Map<String, PrayerDayEntity> = withContext(Dispatchers.IO) {
        AppDatabase.getInstance(context).prayerDao().getAllDays().associateBy { it.date }
    }

    suspend fun tryFetchRamadanFromDiyanet(existing: Map<String, PrayerDayEntity>): Map<String, PrayerDayEntity> {
        val targetPeriod = period ?: return existing
        if (diyanetId.isBlank()) return existing
        val hasMissing = targetPeriod.allDates().any { !existing.containsKey(it.toString()) }
        if (!hasMissing) return existing

        return withContext(Dispatchers.IO) {
            try {
                val remoteItems = DiyanetApiService.create().getPrayerTimesByDistrictId(diyanetId)
                val converted = remoteItems.mapNotNull { item ->
                    val iso = parseDiyanetIsoDate(item) ?: return@mapNotNull null
                    val imsak = item.imsak?.trim()?.take(5).orEmpty()
                    val gunes = item.gunes?.trim()?.take(5).orEmpty()
                    val ogle = item.ogle?.trim()?.take(5).orEmpty()
                    val ikindi = item.ikindi?.trim()?.take(5).orEmpty()
                    val aksam = item.aksam?.trim()?.take(5).orEmpty()
                    val yatsi = item.yatsi?.trim()?.take(5).orEmpty()
                    if (imsak.isBlank() || aksam.isBlank()) return@mapNotNull null
                    PrayerDayEntity(
                        date = iso,
                        fajr = imsak,
                        sunrise = gunes,
                        dhuhr = ogle,
                        asr = ikindi,
                        maghrib = aksam,
                        isha = yatsi,
                        city = cityLabel,
                        district = districtLabel,
                        hijriDate = item.hicriTarihUzun ?: item.hicriTarihKisa ?: "",
                        diyanetId = diyanetId,
                        calculationMethod = "Diyanet İşleri Başkanlığı",
                        timestamp = System.currentTimeMillis()
                    )
                }
                if (converted.isNotEmpty()) {
                    // OnConflictStrategy.REPLACE ile mevcut günleri silmeden birleştirir.
                    AppDatabase.getInstance(context).prayerDao().insertDays(converted)
                    val merged = existing.toMutableMap()
                    converted.forEach { merged[it.date] = it }
                    merged
                } else {
                    existing
                }
            } catch (_: Exception) {
                existing
            }
        }
    }

    LaunchedEffect(diyanetId, period?.startDate) {
        val local = loadFromRoom()
        daysByIso = local
        if (period != null && !fetchAttempted) {
            fetchAttempted = true
            val missing = period.allDates().any { !local.containsKey(it.toString()) }
            if (missing) {
                isFetching = true
                daysByIso = tryFetchRamadanFromDiyanet(local)
                isFetching = false
            }
        }
    }

    val rows: List<ImsakiyeRow> = remember(period, daysByIso, today) {
        period?.let { RamadanHelper.buildImsakiyeRows(it, daysByIso, today) }.orEmpty()
    }
    val hasAnyMissingRows = remember(rows) { rows.any { it.isDataMissing } }

    fun shareImsakiye() {
        val targetPeriod = period ?: return
        val locationName = if (cityLabel.equals(districtLabel, ignoreCase = true)) {
            cityLabel
        } else {
            "$cityLabel / $districtLabel"
        }
        val text = buildString {
            appendLine("Ramazan İmsakiyesi (${targetPeriod.hijriYear} H.) - $locationName")
            appendLine("${targetPeriod.startDate.format(fullFormatter)} – ${targetPeriod.endDate.format(fullFormatter)}")
            appendLine()
            appendLine("Gün | Tarih | İmsak | İftar")
            rows.forEach { row ->
                val datePart = row.date.format(dateFormatter)
                if (row.isDataMissing) {
                    appendLine("${row.dayOfRamadan}. gün | $datePart | Veri yüklenmedi")
                } else {
                    appendLine("${row.dayOfRamadan}. gün | $datePart | ${row.imsak} | ${row.iftar}")
                }
            }
        }.trim()

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Ramazan İmsakiyesi - $locationName")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(sendIntent, "İmsakiyeyi paylaş"))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("imsakiye_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppDimens.SpaceXS, vertical = AppDimens.SpaceXS),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    view.performExpressiveTick()
                                    onNavigateBack()
                                },
                                modifier = Modifier.testTag("imsakiye_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Geri dön"
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "İmsakiye",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = if (cityLabel.equals(districtLabel, ignoreCase = true)) {
                                    cityLabel
                                } else {
                                    "$cityLabel, $districtLabel"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    view.performExpressiveTick()
                                    shareImsakiye()
                                },
                                enabled = rows.isNotEmpty(),
                                modifier = Modifier.testTag("imsakiye_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "İmsakiyeyi paylaş"
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        ) { paddingValues ->
            LazyColumn(
                contentPadding = PaddingValues(
                    start = AppDimens.ScreenHorizontal,
                    end = AppDimens.ScreenHorizontal,
                    top = AppDimens.SpaceSM,
                    bottom = AppDimens.SpaceXL
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                if (period != null) {
                    item(key = "imsakiye_summary_card") {
                        Surface(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppDimens.SpaceLG),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.NightsStay,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (ramadanStatus.isRamadanActive) {
                                            "Ramazan ${ramadanStatus.dayOfRamadan} / ${period.totalDays}. gün"
                                        } else {
                                            val left = ramadanStatus.daysUntilNextRamadan
                                            if (left != null) "Sonraki Ramazan'a $left gün" else "Ramazan ${period.hijriYear} H."
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "${period.startDate.format(fullFormatter)} – ${period.endDate.format(fullFormatter)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (hasAnyMissingRows) {
                    item(key = "imsakiye_missing_banner") {
                        Surface(
                            shape = RoundedCornerShape(AppDimens.ChipRadius),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("imsakiye_missing_notice")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceXS),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isFetching) {
                                        "Diyanet vakitleri kontrol ediliyor..."
                                    } else {
                                        "Bazı günlerin verisi henüz yüklenmedi."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isFetching) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                isFetching = true
                                                daysByIso = tryFetchRamadanFromDiyanet(daysByIso)
                                                isFetching = false
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudDownload,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Yenile")
                                    }
                                }
                            }
                        }
                    }
                }

                // Table header
                item(key = "imsakiye_table_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hicri",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(0.9f)
                        )
                        Text(
                            text = "Tarih",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.4f)
                        )
                        Text(
                            text = "İmsak",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.9f)
                        )
                        Text(
                            text = "İftar",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }

                items(items = rows, key = { it.dateIso }) { row ->
                    ImsakiyeRowCard(
                        row = row,
                        dateText = row.date.format(dateFormatter)
                    )
                }

                if (rows.isNotEmpty()) {
                    item(key = "imsakiye_bottom_spacer") {
                        Spacer(modifier = Modifier.height(AppDimens.SpaceMD))
                    }
                }
            }
        }
    }
}

@Composable
private fun ImsakiyeRowCard(
    row: ImsakiyeRow,
    dateText: String
) {
    val bgColor = if (row.isToday) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (row.isToday) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }
    val contentColor = if (row.isToday) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = RoundedCornerShape(AppDimens.ChipRadius),
        color = bgColor,
        border = BorderStroke(if (row.isToday) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(if (row.isToday) "imsakiye_row_today" else "imsakiye_row_${row.dayOfRamadan}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(0.9f)) {
                Text(
                    text = "${row.dayOfRamadan}. gün",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (row.isToday) FontWeight.ExtraBold else FontWeight.SemiBold
                    ),
                    color = contentColor,
                    maxLines = 1
                )
                if (row.isToday) {
                    Text(
                        text = "Bugün",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Text(
                text = dateText,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor.copy(alpha = if (row.isToday) 1f else 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.4f)
            )

            if (row.isDataMissing) {
                Text(
                    text = "Veri yüklenmedi",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1.8f)
                )
            } else {
                Text(
                    text = row.imsak.orEmpty(),
                    style = TabularNumberSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    ),
                    color = contentColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.9f)
                )
                Text(
                    text = row.iftar.orEmpty(),
                    style = TabularNumberSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    ),
                    color = if (row.isToday) MaterialTheme.colorScheme.primary else contentColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.9f)
                )
            }
        }
    }
}

private fun parseDiyanetIsoDate(item: DiyanetVakit): String? {
    val iso = item.miladiTarihKisaIso8601?.trim()
    if (!iso.isNullOrBlank()) {
        val datePart = iso.substringBefore("T").take(10)
        if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(datePart)) return datePart
    }
    val kisa = item.miladiTarihKisa?.trim()
    if (!kisa.isNullOrBlank()) {
        val parts = kisa.split(".")
        if (parts.size == 3) {
            val d = parts[0].padStart(2, '0')
            val m = parts[1].padStart(2, '0')
            val y = parts[2]
            if (y.length == 4) return "$y-$m-$d"
        }
    }
    return null
}
