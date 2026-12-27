package com.example.ui.screens

import android.app.TimePickerDialog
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.HatimLogic
import com.example.data.local.HatimRepository
import com.example.data.local.HatimScheduleStatus
import com.example.notification.HatimReminderScheduler
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HatimPlanScreen(
    onNavigateBack: () -> Unit,
    onOpenQuranAtLastPage: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        HatimRepository.refresh(context)
    }

    val snapshot by HatimRepository.snapshot.collectAsStateWithLifecycle()
    val config = snapshot.config
    val summary = snapshot.summary

    var showSetup by rememberSaveable { mutableStateOf(!config.isActive) }
    var useDailyPagesMode by rememberSaveable { mutableStateOf(false) }
    var selectedDays by rememberSaveable { mutableIntStateOf(30) }
    var customDaysInput by rememberSaveable { mutableStateOf("") }
    var dailyPagesInput by rememberSaveable { mutableStateOf("20") }
    var startPageInput by rememberSaveable { mutableStateOf(config.startPage.toString()) }

    val trDateFormatter = remember {
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr-TR"))
    }

    LaunchedEffect(config.isActive) {
        if (!config.isActive) {
            showSetup = true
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
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("hatim_plan_screen_root")
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceXS, vertical = AppDimens.SpaceXXS),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier.testTag("hatim_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri dön")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Hatim Planı",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tamamlanan hatim: ${summary.completedHatimCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (config.isActive) {
                TextButton(
                    onClick = { showSetup = !showSetup },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                ) {
                    Text(if (showSetup) "Takip" else "Düzenle")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = AppDimens.ScreenHorizontal,
                vertical = AppDimens.SpaceSM
            ),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
        ) {
            if (summary.status == HatimScheduleStatus.COMPLETED && !showSetup) {
                item {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppDimens.SpaceLG),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "Tebrikler, hatminiz tamamlandı",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Toplam tamamlanan hatim sayısı: ${summary.completedHatimCount}. Yeni bir hatim planı başlatabilirsiniz.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    HatimRepository.clearCompletionBanner()
                                    startPageInput = "1"
                                    showSetup = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("hatim_start_new_button")
                            ) {
                                Text("Yeni hatim başlat")
                            }
                        }
                    }
                }
            }

            if (showSetup || !config.isActive) {
                item {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppDimens.SpaceMD),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                        ) {
                            Text(
                                text = if (config.isActive) "Planı Güncelle" else "Yeni Hatim Planı",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)) {
                                FilterChip(
                                    selected = !useDailyPagesMode,
                                    onClick = { useDailyPagesMode = false },
                                    label = { Text("Hedef gün") },
                                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                                )
                                FilterChip(
                                    selected = useDailyPagesMode,
                                    onClick = { useDailyPagesMode = true },
                                    label = { Text("Günlük sayfa") },
                                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                                )
                            }

                            if (!useDailyPagesMode) {
                                Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)) {
                                    listOf(30, 60, 90).forEach { days ->
                                        FilterChip(
                                            selected = selectedDays == days && customDaysInput.isBlank(),
                                            onClick = {
                                                selectedDays = days
                                                customDaysInput = ""
                                            },
                                            label = { Text("$days gün") },
                                            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = customDaysInput,
                                    onValueChange = { customDaysInput = it.filter(Char::isDigit).take(4) },
                                    label = { Text("Özel gün sayısı (isteğe bağlı)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                OutlinedTextField(
                                    value = dailyPagesInput,
                                    onValueChange = { dailyPagesInput = it.filter(Char::isDigit).take(3) },
                                    label = { Text("Günlük okunacak sayfa") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            OutlinedTextField(
                                value = startPageInput,
                                onValueChange = { startPageInput = it.filter(Char::isDigit).take(3) },
                                label = { Text("Başlangıç sayfası (1 - 604)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            val previewStart = (startPageInput.toIntOrNull() ?: 1)
                                .coerceIn(1, HatimLogic.TOTAL_HATIM_PAGES)
                            val previewDaily = if (useDailyPagesMode) {
                                (dailyPagesInput.toIntOrNull() ?: 20).coerceIn(1, HatimLogic.TOTAL_HATIM_PAGES)
                            } else {
                                val days = (customDaysInput.toIntOrNull() ?: selectedDays).coerceIn(1, 3650)
                                HatimLogic.dailyTargetForDays(previewStart, days)
                            }
                            val previewDays = if (useDailyPagesMode) {
                                HatimLogic.targetDaysForDailyPages(previewStart, previewDaily)
                            } else {
                                (customDaysInput.toIntOrNull() ?: selectedDays).coerceIn(1, 3650)
                            }

                            Text(
                                text = "Günlük hedef: $previewDaily sayfa • Tahmini süre: $previewDays gün",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Button(
                                onClick = {
                                    if (useDailyPagesMode) {
                                        HatimRepository.startPlan(
                                            context = context,
                                            startPage = previewStart,
                                            dailyPages = previewDaily
                                        )
                                    } else {
                                        HatimRepository.startPlan(
                                            context = context,
                                            startPage = previewStart,
                                            targetDays = previewDays
                                        )
                                    }
                                    HatimReminderScheduler.syncSchedule(context)
                                    showSetup = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("hatim_save_plan_button")
                            ) {
                                Text(if (config.isActive) "Planı Kaydet" else "Hatim Planını Başlat")
                            }
                        }
                    }
                }
            } else {
                // Aktif takip kartı
                item {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppDimens.SpaceMD),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                        ) {
                            Text(
                                text = HatimLogic.formatStatusLabel(summary),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = when (summary.status) {
                                    HatimScheduleStatus.BEHIND -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                            Text(
                                text = "${summary.pagesReadTotal} / ${summary.totalPagesInHatim} sayfa tamamlandı",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            LinearProgressIndicator(
                                progress = { summary.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(CircleShape)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Bugün okunan",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${summary.pagesReadToday} / ${summary.dailyTargetPages} sayfa",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Tahmini bitiş",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = summary.estimatedFinishDate.format(trDateFormatter),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                            ) {
                                Button(
                                    onClick = { HatimRepository.addManualPage(context) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = AppDimens.MinTouchTarget)
                                        .testTag("hatim_add_page_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("+1 sayfa")
                                }
                                OutlinedButton(
                                    onClick = { HatimRepository.undoLastPage(context) },
                                    enabled = snapshot.canUndo,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = AppDimens.MinTouchTarget)
                                        .testTag("hatim_undo_page_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Geri al")
                                }
                            }

                            OutlinedButton(
                                onClick = onOpenQuranAtLastPage,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = AppDimens.MinTouchTarget)
                            ) {
                                Text("Kur'an Okumaya Devam Et")
                            }

                            Text(
                                text = "Kur'an okuyucuda bir sayfada en az 20 saniye kaldığınızda o sayfa otomatik olarak eklenir. Aynı sayfa aynı gün ikinci kez sayılmaz.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Günlük hatırlatıcı kartı
                item {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppDimens.SpaceMD),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.size(AppDimens.SpaceXS))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Günlük Hatırlatıcı",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "Saat %02d:%02d",
                                            config.reminderHour,
                                            config.reminderMinute
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = config.reminderEnabled,
                                    onCheckedChange = { enabled ->
                                        HatimRepository.updateReminder(
                                            context = context,
                                            enabled = enabled,
                                            hour = config.reminderHour,
                                            minute = config.reminderMinute
                                        )
                                        HatimReminderScheduler.syncSchedule(context)
                                    }
                                )
                            }
                            TextButton(
                                onClick = {
                                    TimePickerDialog(
                                        context,
                                        { _, hour, minute ->
                                            HatimRepository.updateReminder(
                                                context = context,
                                                enabled = config.reminderEnabled,
                                                hour = hour,
                                                minute = minute
                                            )
                                            HatimReminderScheduler.syncSchedule(context)
                                        },
                                        config.reminderHour,
                                        config.reminderMinute,
                                        true
                                    ).show()
                                },
                                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                            ) {
                                Text("Hatırlatma saatini değiştir")
                            }
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = {
                            startPageInput = "1"
                            showSetup = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Yeni hatim başlat")
                    }
                }
            }
        }
    }
    }
}
