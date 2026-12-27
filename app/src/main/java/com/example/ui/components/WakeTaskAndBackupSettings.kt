package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.WakeTaskDifficulty
import com.example.alarm.WakeTaskLogic
import com.example.alarm.WakeTaskPreferences
import com.example.alarm.WakeTaskType
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupParseResult
import com.example.data.backup.BackupPreferences
import com.example.data.backup.BackupSummary
import com.example.data.backup.RestoreMode
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WakeTaskSettingsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        WakeTaskPreferences.ensureInitialized(context)
    }
    val config by WakeTaskPreferences.config.collectAsStateWithLifecycle()

    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_wake_task_section"),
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
                    imageVector = Icons.Outlined.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Uyandırma Görevi ve Erteleme",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Yalnızca sabah/güneş öncesi agresif alarm için geçerlidir. Diğer vakitler tek dokunuşla kapanır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Alarmı kapatmak için görev",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                WakeTaskType.entries.forEach { type ->
                    FilterChip(
                        selected = config.taskType == type,
                        onClick = { WakeTaskPreferences.saveConfig(context, config.copy(taskType = type)) },
                        label = { Text(type.label) },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    )
                }
            }

            if (config.taskType == WakeTaskType.MATH || config.taskType == WakeTaskType.SEQUENCE) {
                Text(
                    text = "Zorluk",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WakeTaskDifficulty.entries.forEach { diff ->
                        FilterChip(
                            selected = config.difficulty == diff,
                            onClick = { WakeTaskPreferences.saveConfig(context, config.copy(difficulty = diff)) },
                            label = { Text(diff.label) },
                            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                        )
                    }
                }
            }

            if (config.taskType == WakeTaskType.MATH) {
                Text(
                    text = "Soru sayısı",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { count ->
                        FilterChip(
                            selected = config.mathQuestionCount == count,
                            onClick = { WakeTaskPreferences.saveConfig(context, config.copy(mathQuestionCount = count)) },
                            label = { Text("$count soru") },
                            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                        )
                    }
                }
            }

            if (config.taskType == WakeTaskType.SHAKE) {
                Text(
                    text = "Sallama sayısı",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(20, 25, 30, 40).forEach { count ->
                        FilterChip(
                            selected = config.shakeTargetCount == count,
                            onClick = { WakeTaskPreferences.saveConfig(context, config.copy(shakeTargetCount = count)) },
                            label = { Text("$count") },
                            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                        )
                    }
                }
            }

            Text(
                text = "Erteleme süresi",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WakeTaskLogic.VALID_SNOOZE_MINUTES.forEach { mins ->
                    FilterChip(
                        selected = config.snoozeMinutes == mins,
                        onClick = { WakeTaskPreferences.saveConfig(context, config.copy(snoozeMinutes = mins)) },
                        label = { Text("$mins dk") },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    )
                }
            }

            Text(
                text = "Maksimum erteleme hakkı",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 2, 3).forEach { max ->
                    FilterChip(
                        selected = config.maxSnoozes == max,
                        onClick = { WakeTaskPreferences.saveConfig(context, config.copy(maxSnoozes = max)) },
                        label = { Text(if (max == 0) "Kapalı" else "$max kez") },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppDimens.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Kademeli ses artışı (30 sn)",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                    )
                    Text(
                        text = "Alarm kısık başlayıp 30 saniyede en yüksek seviyeye ulaşır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.gradualVolumeEnabled,
                    onCheckedChange = { WakeTaskPreferences.saveConfig(context, config.copy(gradualVolumeEnabled = it)) },
                    modifier = Modifier.testTag("wake_task_gradual_volume_switch")
                )
            }
        }
    }
}

@Composable
fun BackupSettingsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var lastBackupMs by remember { mutableLongStateOf(BackupPreferences.getLastBackupAt(context)) }
    var showReminder by remember { mutableStateOf(BackupPreferences.shouldShowReminder(context)) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    val restoreRevision by BackupManager.restoreRevision.collectAsStateWithLifecycle()
    var undoAvailable by remember(context, restoreRevision) {
        mutableStateOf(BackupManager.hasUndoBackup(context))
    }

    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var pendingRestoreSummary by remember { mutableStateOf<BackupSummary?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = BackupManager.exportToJson(context)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Dosya yazılamadı.")
                }
                val now = System.currentTimeMillis()
                BackupPreferences.recordBackupCompleted(context, now)
                lastBackupMs = now
                showReminder = false
                isError = false
                statusMessage = "Yedek dosyası başarıyla kaydedildi."
            }.onFailure { err ->
                isError = true
                statusMessage = err.message ?: "Yedek oluşturulamadı."
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }
            if (raw.isNullOrBlank()) {
                isError = true
                statusMessage = "Seçilen dosya okunamadı."
                return@launch
            }
            when (val parsed = BackupManager.parseAndValidate(raw)) {
                is BackupParseResult.Invalid -> {
                    isError = true
                    statusMessage = parsed.messageTr
                }
                is BackupParseResult.Valid -> {
                    pendingRestoreJson = raw
                    pendingRestoreSummary = parsed.summary
                }
            }
        }
    }

    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_backup_section"),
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
                    imageVector = Icons.Outlined.Save,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Yedekleme",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = "Son yedek: ${BackupPreferences.formatDateTr(lastBackupMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Namaz takibi, kaza, zikirler, yer imleri, hatim planı, camiler, ayarlar ve ek şehirler tek bir JSON dosyasına yedeklenir. Kur'an metin/meal önbelleği ve ses dosyaları dahil edilmez.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (showReminder) {
                Surface(
                    shape = RoundedCornerShape(AppDimens.ChipRadius),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Verilerinizi korumak için düzenli yedek almanız önerilir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                BackupPreferences.dismissReminder(context)
                                showReminder = false
                            },
                            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                        ) {
                            Text("Gizle")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                Button(
                    onClick = {
                        exportLauncher.launch("namaz_vakti_yedek.json")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("backup_export_button")
                ) {
                    Icon(Icons.Outlined.CloudUpload, contentDescription = null)
                    Text(" Yedekle")
                }
                OutlinedButton(
                    onClick = {
                        importLauncher.launch(arrayOf("application/json", "*/*"))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("backup_import_button")
                ) {
                    Icon(Icons.Outlined.CloudDownload, contentDescription = null)
                    Text(" Geri Yükle")
                }
            }

            if (undoAvailable) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val res = BackupManager.undoLastRestore(context)
                            undoAvailable = BackupManager.hasUndoBackup(context)
                            res.fold(
                                onSuccess = { restored ->
                                    isError = false
                                    statusMessage = if (restored.warningMessageTr != null) {
                                        "Son geri yükleme geri alındı. ${restored.warningMessageTr}"
                                    } else {
                                        "Son geri yükleme geri alındı."
                                    }
                                },
                                onFailure = { err ->
                                    isError = true
                                    statusMessage = err.message ?: "Geri alma başarısız oldu."
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("backup_undo_button")
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null)
                    Text(" Son geri yüklemeyi geri al")
                }
            }

            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    val summary = pendingRestoreSummary
    val rawJson = pendingRestoreJson
    if (summary != null && rawJson != null) {
        AlertDialog(
            onDismissRequest = {
                pendingRestoreJson = null
                pendingRestoreSummary = null
            },
            title = { Text("Yedek Özeti") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Tarih: ${BackupPreferences.formatDateTr(summary.exportedAtMillis)}")
                    Text("Namaz takibi: ${summary.prayerTrackingCount} gün")
                    Text("Kaza kayıtları: ${summary.kazaCount}")
                    Text("Özel zikirler: ${summary.customDhikrCount}")
                    Text("Yer imleri: ${summary.quranBookmarkCount}")
                    Text("Camiler: ${summary.mosqueCount}")
                    Text("Ek şehirler: ${summary.extraCityCount}")
                    Text("Favori dualar: ${summary.duaFavoriteCount}")
                    Text(
                        text = "\nMevcut verilerinizle birleştirmek mi yoksa üzerine yazmak mı istersiniz? Birleştirirseniz kayıtlar eklenir; alarm ve şehir ayarlarınız değişmez.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRestoreJson = null
                        pendingRestoreSummary = null
                        scope.launch {
                            val res = BackupManager.restoreFromJson(context, rawJson, RestoreMode.MERGE)
                            undoAvailable = BackupManager.hasUndoBackup(context)
                            res.fold(
                                onSuccess = { restored ->
                                    isError = false
                                    statusMessage = if (restored.warningMessageTr != null) {
                                        "Yedek mevcut verilerle birleştirildi. ${restored.warningMessageTr}"
                                    } else {
                                        "Yedek mevcut verilerle birleştirildi."
                                    }
                                },
                                onFailure = { err ->
                                    isError = true
                                    statusMessage = err.message ?: "Geri yükleme başarısız oldu."
                                }
                            )
                        }
                    },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                ) {
                    Text("Birleştir")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            pendingRestoreJson = null
                            pendingRestoreSummary = null
                        },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Text("Vazgeç")
                    }
                    TextButton(
                        onClick = {
                            pendingRestoreJson = null
                            pendingRestoreSummary = null
                            scope.launch {
                                val res = BackupManager.restoreFromJson(context, rawJson, RestoreMode.OVERWRITE)
                                undoAvailable = BackupManager.hasUndoBackup(context)
                                res.fold(
                                    onSuccess = { restored ->
                                        isError = false
                                        statusMessage = if (restored.warningMessageTr != null) {
                                            "Yedek mevcut verilerin üzerine yazıldı. ${restored.warningMessageTr}"
                                        } else {
                                            "Yedek mevcut verilerin üzerine yazıldı."
                                        }
                                    },
                                    onFailure = { err ->
                                        isError = true
                                        statusMessage = err.message ?: "Geri yükleme başarısız oldu."
                                    }
                                )
                            }
                        },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Text("Üzerine yaz", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        )
    }
}
