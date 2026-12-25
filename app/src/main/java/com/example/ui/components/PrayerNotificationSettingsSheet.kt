package com.example.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.launch

/**
 * Vakit İçi ve Vakit Öncesi Bildirim Ayarları Ekranı (ModalBottomSheet)
 *
 * Bölüm A: Vakit Girdiğinde Bildirim
 *   1) 3-Way Mod Seçimi: 'Sesli', 'Titreşim', 'Sessiz'
 *   2) Her vakit için özel Ezan / Alarm Sesi (Dinleme / Önizleme + Sesi Değiştirme)
 *   3) Switch + Gün Chip'leri (Pzt, Sal, Çar vb.)
 * Bölüm B: Vakit Çıkmadan / Girmeden Önce Bildirim (Switch + Çarklı Zaman Seçici)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerNotificationSettingsSheet(
    prayerName: String,
    prayerTime: String,
    exactEnabled: Boolean,
    days: String,
    earlyEnabled: Boolean,
    offsetMinutes: Int,
    soundMode: String = "SOUND",
    soundUri: String? = null,
    soundTitle: String = "Sistem varsayılan bildirim sesi",
    onUpdateSettings: (exact: Boolean, days: String, early: Boolean, offset: Int) -> Unit,
    onUpdateMode: (mode: String) -> Unit = {},
    onOpenSoundPicker: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    var isExactEnabled by remember(exactEnabled) { mutableStateOf(exactEnabled) }
    var currentDaysStr by remember(days) { mutableStateOf(days) }
    var isEarlyEnabled by remember(earlyEnabled) { mutableStateOf(earlyEnabled) }
    var currentOffset by remember(offsetMinutes) { mutableIntStateOf(if (offsetMinutes <= 0) 15 else offsetMinutes) }
    var currentMode by remember(soundMode) { mutableStateOf(soundMode) }

    val previewPlayer = remember(context) { com.example.audio.SoundPreviewPlayer(context) }
    var isPlaying by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            previewPlayer.release()
            isPlaying = false
        }
    }

    fun stopAudioPreview() {
        previewPlayer.stop()
        isPlaying = false
    }

    fun playAudioPreview() {
        val uri = if (!soundUri.isNullOrBlank()) {
            runCatching { Uri.parse(soundUri) }.getOrNull()
        } else {
            com.example.data.local.AdhanAudioCatalog.getDefaultNotificationUri(context)
        } ?: return

        isPlaying = true
        previewPlayer.play(
            uri = uri,
            key = prayerName,
            onError = { isPlaying = false },
            onStopped = { isPlaying = false }
        )
    }

    fun commitChanges(
        exact: Boolean = isExactEnabled,
        newDays: String = currentDaysStr,
        early: Boolean = isEarlyEnabled,
        offset: Int = currentOffset
    ) {
        onUpdateSettings(exact, newDays, early, offset)
    }

    ModalBottomSheet(
        onDismissRequest = {
            stopAudioPreview()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            LiquidGlassSheetHeader {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column {
                            Text(
                                text = "$prayerName Vakti Bildirimleri",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Vakit Saati: $prayerTime",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            stopAudioPreview()
                            coroutineScope.launch { sheetState.hide() }
                            onDismiss()
                        },
                        modifier = Modifier.testTag("sheet_close_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Kapat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        modifier = Modifier.testTag("prayer_notification_settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            // ================= BÖLÜM A: VAKİT GİRDİĞİNDE BİLDİRİM =================
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.2.dp, if (isExactEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("section_exact_time_notification")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "A) Vakit Girdiğinde Bildirim",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isExactEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Ezan vaktinde tam saatinde sesli veya titreşimli uyarı",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = isExactEnabled,
                            onCheckedChange = { checked ->
                                isExactEnabled = checked
                                commitChanges(exact = checked)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                            modifier = Modifier.testTag("switch_exact_time")
                        )
                    }

                    // 1) 3-WAY MOD SEÇİCİ: 'Sesli', 'Titreşim', 'Sessiz'
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isExactEnabled) 1f else 0.45f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Bildirim Modu:",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val modes = listOf(
                                Triple("SOUND", "Sesli", Icons.Default.VolumeUp),
                                Triple("VIBRATE", "Titreşim", Icons.Default.Vibration),
                                Triple("SILENT", "Sessiz", Icons.Default.NotificationsOff)
                            )

                            modes.forEach { (modeKey, modeLabel, modeIcon) ->
                                val isSelected = currentMode == modeKey
                                val activeBorder = if (modeKey == "SILENT") MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary

                                Surface(
                                    shape = RoundedCornerShape(AppDimens.SmallRadius),
                                    color = if (isSelected) {
                                        if (modeKey == "SILENT") MaterialTheme.colorScheme.surfaceContainerHighest
                                        else MaterialTheme.colorScheme.primaryContainer
                                    } else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) activeBorder else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = AppDimens.MinTouchTarget)
                                        .clip(RoundedCornerShape(AppDimens.SmallRadius))
                                        .clickable(enabled = isExactEnabled) {
                                            currentMode = modeKey
                                            onUpdateMode(modeKey)
                                        }
                                        .testTag("mode_button_${prayerName}_$modeKey")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp)
                                    ) {
                                        val fg = if (isSelected) {
                                            if (modeKey == "SILENT") MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onPrimaryContainer
                                        } else MaterialTheme.colorScheme.onSurfaceVariant
                                        Icon(
                                            imageVector = modeIcon,
                                            contentDescription = null,
                                            tint = fg,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = modeLabel,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = fg,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2) EZAN VE ALARM SESİ SEÇİMİ (Yalnızca "SOUND" modunda aktif)
                    if (currentMode == "SOUND" && isExactEnabled) {
                        Surface(
                            shape = RoundedCornerShape(AppDimens.ChipRadius),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (isPlaying) stopAudioPreview() else playAudioPreview()
                                        },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isPlaying) MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
                                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                            )
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) "Durdur" else "Dinle",
                                            tint = if (isPlaying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = soundTitle,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isPlaying) "Ezan sesi çalıyor..." else "Seçili ezan melodisi",
                                            fontSize = 11.sp,
                                            color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                FilledTonalButton(
                                    onClick = {
                                        stopAudioPreview()
                                        onOpenSoundPicker()
                                    },
                                    shape = RoundedCornerShape(AppDimens.SmallRadius),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                        contentColor = MaterialTheme.colorScheme.primary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("change_sound_button_$prayerName")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MusicNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text("Sesi Değiştir", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // 3) GÜN SEÇİMİ (Pzt, Sal, Çar, Per, Cum, Cmt, Paz)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isExactEnabled) 1f else 0.45f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Aktif Günler:",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        val dayNames = listOf(
                            1 to "Pzt",
                            2 to "Sal",
                            3 to "Çar",
                            4 to "Per",
                            5 to "Cum",
                            6 to "Cmt",
                            7 to "Paz"
                        )

                        val activeDayNumbers = currentDaysStr.split(",")
                            .mapNotNull { it.trim().toIntOrNull() }
                            .toSet()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            dayNames.forEach { (dayNum, dayLabel) ->
                                val isSelected = activeDayNumbers.contains(dayNum)

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = isExactEnabled) {
                                            val newSet = activeDayNumbers.toMutableSet()
                                            if (isSelected) {
                                                if (newSet.size > 1) {
                                                    newSet.remove(dayNum)
                                                }
                                            } else {
                                                newSet.add(dayNum)
                                            }
                                            val newDaysStr = newSet.sorted().joinToString(",")
                                            currentDaysStr = newDaysStr
                                            commitChanges(newDays = newDaysStr)
                                        }
                                        .testTag("day_chip_$dayLabel")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Text(
                                            text = dayLabel,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ================= BÖLÜM B: VAKİT ÇIKMADAN / GİRMEDEN ÖNCE BİLDİRİM =================
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.2.dp, if (isEarlyEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("section_early_notification")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "B) Vakit Öncesi Bildirim",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isEarlyEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Vaktin girmesine veya çıkmasına önceden hazırlık hatırlatıcısı",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = isEarlyEnabled,
                            onCheckedChange = { checked ->
                                isEarlyEnabled = checked
                                commitChanges(early = checked)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                            modifier = Modifier.testTag("switch_early_reminder")
                        )
                    }

                    // Erken Bildirim Süresi ve Çarklı Seçici (Scrollable Wheel Picker)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isEarlyEnabled) 1f else 0.45f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(AppDimens.ChipRadius),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccessTime,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Vakitten $currentOffset dakika önce uyar",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Text(
                            text = "Dakika Seçici (1 - 120 dk arasında kaydırın):",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        MinuteWheelPicker(
                            currentMinute = currentOffset,
                            isEnabled = isEarlyEnabled,
                            onMinuteSelected = { selectedMins ->
                                if (currentOffset != selectedMins) {
                                    currentOffset = selectedMins
                                    commitChanges(offset = selectedMins)
                                }
                            }
                        )
                    }
                }
            }

            // Kapat & Kaydet Butonu
            Button(
                onClick = {
                    stopAudioPreview()
                    coroutineScope.launch { sheetState.hide() }
                    onDismiss()
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("sheet_confirm_button")
            ) {
                Text(
                    text = "Tamam",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MinuteWheelPicker(
    currentMinute: Int,
    isEnabled: Boolean,
    onMinuteSelected: (Int) -> Unit
) {
    val minuteList = remember { (1..120).toList() }
    val itemHeight = 50.dp
    val density = LocalDensity.current
    val itemHeightPx = with(density) { itemHeight.roundToPx() }

    val initialIndex = remember { (currentMinute - 1).coerceIn(0, minuteList.lastIndex) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val coroutineScope = rememberCoroutineScope()

    val selectedIndex by remember {
        derivedStateOf {
            val first = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset
            val target = if (offset > itemHeightPx / 2) first + 1 else first
            target.coerceIn(0, minuteList.lastIndex)
        }
    }

    LaunchedEffect(selectedIndex) {
        if (selectedIndex in minuteList.indices) {
            onMinuteSelected(minuteList[selectedIndex])
        }
    }

    LaunchedEffect(currentMinute) {
        val targetIdx = (currentMinute - 1).coerceIn(0, minuteList.lastIndex)
        if (targetIdx != selectedIndex && !listState.isScrollInProgress) {
            listState.animateScrollToItem(targetIdx)
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .testTag("minute_wheel_picker_card")
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
            )

            LazyColumn(
                state = listState,
                flingBehavior = flingBehavior,
                userScrollEnabled = isEnabled,
                contentPadding = PaddingValues(vertical = 50.dp),
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(minuteList.size) { index ->
                    val minVal = minuteList[index]
                    val isSelected = index == selectedIndex

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = isEnabled
                            ) {
                                coroutineScope.launch {
                                    listState.animateScrollToItem(index)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$minVal dakika",
                            fontSize = if (isSelected) 18.sp else 14.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.alpha(if (isSelected) 1f else 0.5f)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(35.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(MaterialTheme.colorScheme.surfaceContainerLow, Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(35.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainerLow)
                        )
                    )
            )
        }
    }
}
