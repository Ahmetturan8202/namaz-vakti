package com.example.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.ui.theme.*
import kotlinx.coroutines.launch

/**
 * Kullanıcının her vakit için farklı ezan sesi seçebileceği ve
 * 'Sessiz', 'Titreşim' veya 'Sesli' modlarını özelleştirebileceği kapsamlı Bildirim Ayarları Paneli.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerNotificationPanelSheet(
    alarmSettings: AlarmSettingsEntity,
    todayPrayer: PrayerDayEntity?,
    onUpdatePrayerMode: (prayerName: String, mode: String) -> Unit,
    onOpenPrayerSoundPicker: (prayerName: String, currentUri: String?, currentTitle: String) -> Unit,
    onTogglePrayerEnabled: (prayerName: String, enabled: Boolean) -> Unit,
    onSetAllModes: (mode: String) -> Unit,
    onTestPrayer: (prayerName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val previewPlayer = remember(context) { com.example.audio.SoundPreviewPlayer(context) }
    var playingPrayerName by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            previewPlayer.release()
            playingPrayerName = null
        }
    }

    fun stopAudioPreview() {
        previewPlayer.stop()
        playingPrayerName = null
    }

    fun playSoundForPrayer(prayerName: String, soundUriString: String?) {
        val uri = if (!soundUriString.isNullOrBlank()) {
            runCatching { Uri.parse(soundUriString) }.getOrNull()
        } else {
            com.example.data.local.AdhanAudioCatalog.getDefaultNotificationUri(context)
        } ?: return

        playingPrayerName = prayerName
        previewPlayer.play(
            uri = uri,
            key = prayerName,
            onError = { playingPrayerName = null },
            onStopped = {
                if (playingPrayerName == prayerName) {
                    playingPrayerName = null
                }
            }
        )
    }

    data class PrayerPanelItem(
        val name: String,
        val time: String,
        val isEnabled: Boolean,
        val mode: String, // "SOUND", "VIBRATE", "SILENT"
        val soundUri: String?,
        val soundTitle: String
    )

    val prayerList = listOf(
        PrayerPanelItem(
            name = "İmsak",
            time = todayPrayer?.fajr ?: "05:12",
            isEnabled = alarmSettings.fajrEnabled,
            mode = alarmSettings.fajrMode,
            soundUri = alarmSettings.fajrSoundUri,
            soundTitle = alarmSettings.fajrSoundTitle
        ),
        PrayerPanelItem(
            name = "Güneş",
            time = todayPrayer?.sunrise ?: "06:40",
            isEnabled = alarmSettings.sunriseEnabled,
            mode = alarmSettings.sunriseMode,
            soundUri = alarmSettings.sunriseSoundUri,
            soundTitle = alarmSettings.sunriseSoundTitle
        ),
        PrayerPanelItem(
            name = "Öğle",
            time = todayPrayer?.dhuhr ?: "13:05",
            isEnabled = alarmSettings.dhuhrEnabled,
            mode = alarmSettings.dhuhrMode,
            soundUri = alarmSettings.dhuhrSoundUri,
            soundTitle = alarmSettings.dhuhrSoundTitle
        ),
        PrayerPanelItem(
            name = "İkindi",
            time = todayPrayer?.asr ?: "16:15",
            isEnabled = alarmSettings.asrEnabled,
            mode = alarmSettings.asrMode,
            soundUri = alarmSettings.asrSoundUri,
            soundTitle = alarmSettings.asrSoundTitle
        ),
        PrayerPanelItem(
            name = "Akşam",
            time = todayPrayer?.maghrib ?: "19:20",
            isEnabled = alarmSettings.maghribEnabled,
            mode = alarmSettings.maghribMode,
            soundUri = alarmSettings.maghribSoundUri,
            soundTitle = alarmSettings.maghribSoundTitle
        ),
        PrayerPanelItem(
            name = "Yatsı",
            time = todayPrayer?.isha ?: "20:45",
            isEnabled = alarmSettings.ishaEnabled,
            mode = alarmSettings.ishaMode,
            soundUri = alarmSettings.ishaSoundUri,
            soundTitle = alarmSettings.ishaSoundTitle
        )
    )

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
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape),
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
                                text = "Vakit Bildirim ve Ezan Ayarları",
                                fontSize = 17.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Her vakit için farklı ezan sesi ve mod tercihleri",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            stopAudioPreview()
                            coroutineScope.launch { sheetState.hide() }
                            onDismiss()
                        },
                        modifier = Modifier.testTag("panel_close_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Kapat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        },
        modifier = Modifier.testTag("prayer_notification_panel_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 24.dp)
        ) {

            Spacer(modifier = Modifier.height(14.dp))

            // ================= TOPLU HIZLI MOD AYARI (PRESET CHIPS) =================
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Tüm Vakitler:",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    // Tümünü Sesli Yap
                    FilledTonalButton(
                        onClick = { onSetAllModes("SOUND") },
                        shape = RoundedCornerShape(AppDimens.SmallRadius),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sesli", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                    }

                    // Tümünü Titreşime Al
                    FilledTonalButton(
                        onClick = { onSetAllModes("VIBRATE") },
                        shape = RoundedCornerShape(AppDimens.SmallRadius),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Vibration,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Titreşim", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                    }

                    // Tümünü Sessize Al
                    FilledTonalButton(
                        onClick = { onSetAllModes("SILENT") },
                        shape = RoundedCornerShape(AppDimens.SmallRadius),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsOff,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sessiz", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ================= 6 VAKİT KARTI LİSTESİ =================
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(prayerList) { item ->
                    val isPlaying = playingPrayerName == item.name

                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (item.isEnabled) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (item.isEnabled) {
                                when (item.mode) {
                                    "SOUND" -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    "VIBRATE" -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            } else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("prayer_panel_item_${item.name}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Satır 1: Vakit Adı, Saati, Aktif Switch
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(AppDimens.SmallRadius),
                                        color = when (item.mode) {
                                            "SOUND", "VIBRATE" -> MaterialTheme.colorScheme.primaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            val badgeColor = when (item.mode) {
                                                "SOUND", "VIBRATE" -> MaterialTheme.colorScheme.onPrimaryContainer
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            Icon(
                                                imageVector = when (item.mode) {
                                                    "SOUND" -> Icons.Default.VolumeUp
                                                    "VIBRATE" -> Icons.Default.Vibration
                                                    else -> Icons.Default.NotificationsOff
                                                },
                                                contentDescription = null,
                                                tint = badgeColor,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = when (item.mode) {
                                                    "SOUND" -> "Sesli"
                                                    "VIBRATE" -> "Titreşim"
                                                    else -> "Sessiz"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = badgeColor
                                            )
                                        }
                                    }

                                    Text(
                                        text = "${item.name} Vakti",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Text(
                                        text = "(${item.time})",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Switch(
                                    checked = item.isEnabled,
                                    onCheckedChange = { checked ->
                                        onTogglePrayerEnabled(item.name, checked)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ),
                                    modifier = Modifier.testTag("switch_prayer_${item.name}")
                                )
                            }

                            // Satır 2: 3-Way Segmented Mod Seçici (Sesli / Titreşim / Sessiz)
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
                                    val isCurrentMode = item.mode == modeKey
                                    val activeAccent = if (modeKey == "SILENT") MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary

                                    Surface(
                                        shape = RoundedCornerShape(AppDimens.SmallRadius),
                                        color = if (isCurrentMode) {
                                            if (modeKey == "SILENT") MaterialTheme.colorScheme.surfaceContainerHighest
                                            else MaterialTheme.colorScheme.primaryContainer
                                        } else MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isCurrentMode) activeAccent else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = AppDimens.MinTouchTarget)
                                            .clip(RoundedCornerShape(AppDimens.SmallRadius))
                                            .clickable(enabled = item.isEnabled) {
                                                onUpdatePrayerMode(item.name, modeKey)
                                            }
                                            .testTag("mode_btn_${item.name}_$modeKey")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp)
                                        ) {
                                            val fg = if (isCurrentMode) {
                                                if (modeKey == "SILENT") MaterialTheme.colorScheme.onSurface
                                                else MaterialTheme.colorScheme.onPrimaryContainer
                                            } else MaterialTheme.colorScheme.onSurfaceVariant
                                            Icon(
                                                imageVector = modeIcon,
                                                contentDescription = null,
                                                tint = fg,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = modeLabel,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (isCurrentMode) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = fg,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            // Satır 3: Ses Seçici Kartı (Yalnızca "SOUND" modunda etkin)
                            if (item.mode == "SOUND" && item.isEnabled) {
                                Surface(
                                    shape = RoundedCornerShape(AppDimens.ChipRadius),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        // Sol: Önizleme Oynatıcı Butonu & Ezan Adı
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    if (isPlaying) {
                                                        stopAudioPreview()
                                                    } else {
                                                        playSoundForPrayer(item.name, item.soundUri)
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isPlaying) MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
                                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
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
                                                    text = item.soundTitle,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (isPlaying) "Çalıyor..." else "Dokunarak farklı ezan seçin",
                                                    fontSize = 10.5.sp,
                                                    color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        // Sağ: Sesi Değiştir Butonu
                                        FilledTonalButton(
                                            onClick = {
                                                stopAudioPreview()
                                                onOpenPrayerSoundPicker(item.name, item.soundUri, item.soundTitle)
                                            },
                                            shape = RoundedCornerShape(AppDimens.SmallRadius),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                                contentColor = MaterialTheme.colorScheme.primary
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("change_sound_${item.name}")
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
                                                Text("Değiştir", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            } else if (item.mode == "VIBRATE" && item.isEnabled) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Vibration,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Bu vakit girdiğinde telefon yalnızca titrer, ezan sesi çalmaz.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else if (item.mode == "SILENT" && item.isEnabled) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Bu vakit girdiğinde sessiz bildirim gösterilir, ses ve titreşim kapalıdır.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ================= CANLI BİLDİRİM TESTİ & TAMAM BUTONU =================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Bildirim Test Butonu
                OutlinedButton(
                    onClick = {
                        stopAudioPreview()
                        onTestPrayer("İkindi")
                    },
                    shape = CircleShape,
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("test_prayer_notification_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Test Bildirimi",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Tamam Butonu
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
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("panel_confirm_button")
                ) {
                    Text(
                        text = "Kaydet & Kapat",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
