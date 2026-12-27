package com.example.ui.screens

import android.app.DatePickerDialog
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppDatabase
import com.example.data.local.KazaPrayerLogic
import com.example.data.local.KazaPrayerRepository
import com.example.data.local.entity.KazaPrayerEntity
import com.example.ui.theme.AppDimens
import com.example.ui.theme.DisplayFontFamily
import androidx.compose.ui.unit.sp
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.CancellationException

@Composable
fun KazaNamaziScreen(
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
    val repository = remember(context) {
        KazaPrayerRepository(AppDatabase.getInstance(context).kazaPrayerDao())
    }

    LaunchedEffect(repository) {
        repository.ensureDefaults()
    }

    val counts by repository.countsFlow.collectAsStateWithLifecycle(
        initialValue = KazaPrayerEntity.ORDERED_KEYS.associateWith { 0 }
    )
    val totalRemaining = remember(counts) { KazaPrayerLogic.totalRemaining(counts) }
    val estimatedDays = remember(counts) { KazaPrayerLogic.estimateDaysToComplete(counts) }
    var showCalculatorDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        view.performExpressiveTick()
                        onNavigateBack()
                    },
                    modifier = Modifier.testTag("kaza_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Geri",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kaza Namazlarım",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Borç takibi ve günlük hedef",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        view.performExpressiveTick()
                        showCalculatorDialog = true
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("kaza_open_calculator_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Calculate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Hesapla")
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .testTag("kaza_screen_root"),
                contentPadding = PaddingValues(
                    start = AppDimens.ScreenHorizontal,
                    end = AppDimens.ScreenHorizontal,
                    top = AppDimens.SpaceXS,
                    bottom = AppDimens.SpaceXL
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                item(key = "summary_hero") {
                    KazaSummaryHeroCard(
                        totalRemaining = totalRemaining,
                        estimatedDays = estimatedDays,
                        onOpenCalculator = { showCalculatorDialog = true }
                    )
                }

                items(KazaPrayerEntity.ORDERED_KEYS, key = { it }) { key ->
                    val count = counts[key] ?: 0
                    KazaPrayerRowCard(
                        prayerKey = key,
                        label = KazaPrayerEntity.labelForKey(key),
                        remainingCount = count,
                        onDecrement = {
                            if (count > 0) {
                                view.performExpressiveConfirm()
                                scope.launch(Dispatchers.IO) {
                                    repository.decrement(key)
                                    com.example.data.local.KazaStatsPreferences.incrementPaid(context)
                                }
                            }
                        },
                        onIncrement = {
                            view.performExpressiveTick()
                            scope.launch(Dispatchers.IO) {
                                repository.increment(key, 1)
                            }
                        }
                    )
                }

                item(key = "bottom_space") {
                    Spacer(
                        modifier = Modifier
                            .height(12.dp)
                            .navigationBarsPadding()
                    )
                }
            }
        }
    }

    if (showCalculatorDialog) {
        KazaCalculatorDialog(
            onApplyReplace = { newCounts ->
                scope.launch(Dispatchers.IO) {
                    repository.setCounts(newCounts)
                }
                showCalculatorDialog = false
            },
            onApplyAdd = { deltas ->
                scope.launch(Dispatchers.IO) {
                    repository.addCounts(deltas)
                }
                showCalculatorDialog = false
            },
            onDismiss = { showCalculatorDialog = false }
        )
    }
}

@Composable
private fun KazaSummaryHeroCard(
    totalRemaining: Int,
    estimatedDays: Int,
    onOpenCalculator: () -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.secondaryContainer
        )
    )

    Surface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kaza_summary_card")
    ) {
        Column(
            modifier = Modifier
                .background(gradient)
                .padding(AppDimens.SpaceLG),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (totalRemaining == 0) Icons.Outlined.CheckCircle else Icons.Outlined.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Toplam Kalan Kaza",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Text(
                text = "$totalRemaining vakit",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            Text(
                text = if (totalRemaining == 0) {
                    "Kayıtlı kaza borcunuz bulunmuyor. İsterseniz 'Hesapla' ile geçmiş tarih aralığından hesaplayabilirsiniz."
                } else {
                    "Günde 1 tam gün kılarsanız $estimatedDays günde biter."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )

            OutlinedButton(
                onClick = onOpenCalculator,
                shape = CircleShape,
                modifier = Modifier
                    .heightIn(min = AppDimens.MinTouchTarget)
                    .testTag("kaza_hero_calculate_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Calculate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tarih Aralığından Hesapla")
            }
        }
    }
}

@Composable
private fun KazaPrayerRowCard(
    prayerKey: String,
    label: String,
    remainingCount: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.ControlRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kaza_row_$prayerKey")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (remainingCount == 0) "Borç yok" else "Kalan borç",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(AppDimens.ChipRadius),
                    color = if (remainingCount > 0) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = "$remainingCount",
                        style = TabularNumberSmall.copy(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
                        color = if (remainingCount > 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                Button(
                    onClick = onDecrement,
                    enabled = remainingCount > 0,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("kaza_decrement_$prayerKey")
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kıldım (-1)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                FilledTonalButton(
                    onClick = onIncrement,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("kaza_increment_$prayerKey")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ekle (+1)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun KazaCalculatorDialog(
    onApplyReplace: (Map<String, Int>) -> Unit,
    onApplyAdd: (Map<String, Int>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val trLocale = remember { Locale.forLanguageTag("tr-TR") }
    val formatter = remember(trLocale) { DateTimeFormatter.ofPattern("d MMMM yyyy", trLocale) }
    val today = remember { LocalDate.now() }

    var bulugDate by remember { mutableStateOf(today.minusYears(1)) }
    var endDate by remember { mutableStateOf(today) }
    var hasPracticedRange by remember { mutableStateOf(false) }
    var practicedStart by remember { mutableStateOf(today.minusMonths(2)) }
    var practicedEnd by remember { mutableStateOf(today) }
    var addMode by remember { mutableStateOf(false) }

    val result = remember(bulugDate, endDate, hasPracticedRange, practicedStart, practicedEnd) {
        KazaPrayerLogic.calculateDebtFromDateRange(
            startDate = bulugDate,
            endDate = endDate,
            practicedStartDate = if (hasPracticedRange) practicedStart else null,
            practicedEndDate = if (hasPracticedRange) practicedEnd else null
        )
    }

    fun pickDate(initial: LocalDate, onPicked: (LocalDate) -> Unit) {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                onPicked(LocalDate.of(year, month + 1, dayOfMonth))
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth
        ).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(AppDimens.CardRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
                .testTag("kaza_calculator_dialog")
        ) {
            Column(
                modifier = Modifier.padding(AppDimens.SpaceLG),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                Text(
                    text = "Kaza Borcu Hesapla",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Büluğ (başlangıç) ile bugün arasındaki günlerden kıldığınız aralığı çıkararak her 6 vakit (Sabah–Vitir) için otomatik borç hesaplayın.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                DateSelectorRow(
                    label = "Başlangıç (Büluğ)",
                    value = bulugDate.format(formatter),
                    testTag = "kaza_calc_bulug_date",
                    onClick = { pickDate(bulugDate) { bulugDate = it } }
                )

                DateSelectorRow(
                    label = "Bitiş Tarihi",
                    value = endDate.format(formatter),
                    testTag = "kaza_calc_end_date",
                    onClick = { pickDate(endDate) { endDate = it } }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Düzenli kıldığım aralık var",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = hasPracticedRange,
                        onCheckedChange = { hasPracticedRange = it },
                        modifier = Modifier.testTag("kaza_calc_practiced_switch")
                    )
                }

                if (hasPracticedRange) {
                    DateSelectorRow(
                        label = "Kılınan Başlangıç",
                        value = practicedStart.format(formatter),
                        testTag = "kaza_calc_practiced_start",
                        onClick = { pickDate(practicedStart) { practicedStart = it } }
                    )
                    DateSelectorRow(
                        label = "Kılınan Bitiş",
                        value = practicedEnd.format(formatter),
                        testTag = "kaza_calc_practiced_end",
                        onClick = { pickDate(practicedEnd) { practicedEnd = it } }
                    )
                }

                Surface(
                    shape = RoundedCornerShape(AppDimens.ChipRadius),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppDimens.SpaceMD),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Her vakit + Vitir için: ${result.debtDaysPerPrayer} gün",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Toplam ${result.totalDaysInRange} gün − ${result.practicedDaysSubtracted} kılınan gün = ${result.totalMissedPrayers} vakit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !addMode,
                        onClick = { addMode = false },
                        label = { Text("Üzerine yaz") },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    )
                    FilterChip(
                        selected = addMode,
                        onClick = { addMode = true },
                        label = { Text("Mevcuta ekle") },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Text("İptal")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (addMode) {
                                onApplyAdd(result.countsByPrayer)
                            } else {
                                onApplyReplace(result.countsByPrayer)
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("kaza_calc_apply_button")
                    ) {
                        Text("Kaydet")
                    }
                }
            }
        }
    }
}

@Composable
private fun DateSelectorRow(
    label: String,
    value: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouchTarget)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
