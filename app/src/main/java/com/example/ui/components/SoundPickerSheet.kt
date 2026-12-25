package com.example.ui.components

import android.content.Intent
import android.database.Cursor
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.SoundPreviewPlayer
import com.example.data.local.AdhanAudioCatalog
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSheetHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPickerSheet(
    prayerName: String? = null,
    currentSelectedUri: String?,
    currentSelectedTitle: String,
    currentMode: String = "SOUND",
    onModeSelected: ((String) -> Unit)? = null,
    onSoundSelected: (uri: String, title: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val previewPlayer = remember(context) { SoundPreviewPlayer(context) }

    var playingKey by remember { mutableStateOf<String?>(null) }
    var previewErrorMessage by remember { mutableStateOf<String?>(null) }

    val defaultNotificationUri = remember(context) {
        AdhanAudioCatalog.getDefaultNotificationUri(context)?.toString()
    }
    var pendingMode by remember { mutableStateOf(currentMode) }
    var pendingSelectedUri by remember {
        mutableStateOf(
            if (currentSelectedUri.isNullOrBlank() || AdhanAudioCatalog.isLegacyRawSoundUri(currentSelectedUri)) {
                defaultNotificationUri
            } else {
                currentSelectedUri
            }
        )
    }
    var pendingSelectedTitle by remember {
        mutableStateOf(
            if (AdhanAudioCatalog.isLegacyFakeAdhanTitle(currentSelectedTitle) || currentSelectedTitle.isBlank()) {
                AdhanAudioCatalog.DEFAULT_SYSTEM_NOTIFICATION_TITLE
            } else {
                currentSelectedTitle
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            previewPlayer.release()
            playingKey = null
        }
    }

    fun stopPreview() {
        previewPlayer.stop()
        playingKey = null
    }

    fun playPreview(uri: Uri, key: String) {
        previewErrorMessage = null
        playingKey = key
        previewPlayer.play(
            uri = uri,
            key = key,
            onError = {
                playingKey = null
                previewErrorMessage = "Bu ses dosyası çalınamadı (dosya izni kaldırılmış veya desteklenmiyor)."
            },
            onStopped = {
                if (playingKey == key) {
                    playingKey = null
                }
            }
        )
    }

    // ACTION_OPEN_DOCUMENT ile audio/* seçici (kalıcı okuma izni alır)
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            } catch (e: Exception) {
                Log.w("SoundPicker", "Persistable URI permission not granted for $uri", e)
            }

            var displayName = "Seçilen ses dosyası"
            try {
                val cursor: Cursor? = context.contentResolver.query(uri, null, null, null, null)
                cursor?.use {
                    if (it.moveToFirst()) {
                        val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex != -1) {
                            displayName = it.getString(nameIndex)?.takeIf { n -> n.isNotBlank() } ?: displayName
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("SoundPicker", "Could not resolve display name for $uri", e)
            }

            pendingMode = "SOUND"
            pendingSelectedUri = uri.toString()
            pendingSelectedTitle = displayName
            playPreview(uri, key = "custom_$uri")
        }
    }

    val notificationSounds = remember(context) {
        AdhanAudioCatalog.querySystemSounds(context, RingtoneManager.TYPE_NOTIFICATION)
    }
    val alarmSounds = remember(context) {
        AdhanAudioCatalog.querySystemSounds(context, RingtoneManager.TYPE_ALARM)
    }
    val builtInOptions = remember(context) {
        AdhanAudioCatalog.getBuiltInOptions(context)
    }

    ModalBottomSheet(
        onDismissRequest = {
            stopPreview()
            onDismiss()
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            LiquidGlassSheetHeader {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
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
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column {
                            Text(
                                text = if (prayerName != null) "$prayerName Sesi" else "Bildirim ve Alarm Sesi",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Önizleme en fazla 10 saniye çalar",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (playingKey != null) {
                        IconButton(
                            onClick = { stopPreview() },
                            modifier = Modifier.testTag("sound_picker_stop_preview_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Önizlemeyi durdur",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        modifier = Modifier.testTag("sound_picker_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenHorizontal, vertical = AppDimens.SpaceXS)
                .padding(bottom = AppDimens.SpaceMD)
        ) {

            if (previewErrorMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewErrorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // (a) Telefonumdan ezan sesi seç
            Card(
                onClick = {
                    stopPreview()
                    openDocumentLauncher.launch(arrayOf("audio/*"))
                },
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("choose_external_audio_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Telefonumdan ezan sesi seç",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val customSelected = pendingMode == "SOUND" &&
                            pendingSelectedUri?.startsWith("content://") == true &&
                            notificationSounds.none { it.uri.toString() == pendingSelectedUri } &&
                            alarmSounds.none { it.uri.toString() == pendingSelectedUri }
                        Text(
                            text = if (customSelected) {
                                "Seçili dosya: $pendingSelectedTitle"
                            } else {
                                "Cihazınızdaki MP3 / WAV / M4A dosyasını kalıcı izinle atayın"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // (c) Sessiz / Sadece titreşim (vakit özel seçici veya global)
                if (onModeSelected != null) {
                    item { SectionLabel("BİLDİRİM MODU") }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ModeOptionCard(
                                label = "Sadece titreşim",
                                icon = Icons.Default.Vibration,
                                isSelected = pendingMode == "VIBRATE",
                                onClick = {
                                    stopPreview()
                                    pendingMode = "VIBRATE"
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sound_picker_mode_vibrate")
                            )
                            ModeOptionCard(
                                label = "Sessiz",
                                icon = Icons.Default.NotificationsOff,
                                isSelected = pendingMode == "SILENT",
                                onClick = {
                                    stopPreview()
                                    pendingMode = "SILENT"
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sound_picker_mode_silent")
                            )
                        }
                    }
                }

                // (b-1) Sistem bildirim sesleri
                if (notificationSounds.isNotEmpty()) {
                    item { SectionLabel("SİSTEM BİLDİRİM SESLERİ") }
                    items(notificationSounds, key = { "notif_${it.uri}" }) { sound ->
                        val uriStr = sound.uri.toString()
                        val key = "notif_$uriStr"
                        SoundRowItem(
                            title = sound.title,
                            subtitle = if (sound.isDefault) "Varsayılan bildirim sesi" else "Sistem bildirimi",
                            isSelected = pendingMode == "SOUND" && pendingSelectedUri == uriStr,
                            isPlaying = playingKey == key,
                            onSelect = {
                                pendingMode = "SOUND"
                                pendingSelectedUri = uriStr
                                pendingSelectedTitle = sound.title
                                playPreview(sound.uri, key)
                            },
                            onTogglePlay = {
                                if (playingKey == key) stopPreview() else playPreview(sound.uri, key)
                            }
                        )
                    }
                }

                // (b-2) Sistem alarm sesleri
                if (alarmSounds.isNotEmpty()) {
                    item { SectionLabel("SİSTEM ALARM SESLERİ") }
                    items(alarmSounds, key = { "alarm_${it.uri}" }) { sound ->
                        val uriStr = sound.uri.toString()
                        val key = "alarm_$uriStr"
                        SoundRowItem(
                            title = sound.title,
                            subtitle = if (sound.isDefault) "Varsayılan alarm sesi" else "Sistem alarmı",
                            isSelected = pendingMode == "SOUND" && pendingSelectedUri == uriStr,
                            isPlaying = playingKey == key,
                            onSelect = {
                                pendingMode = "SOUND"
                                pendingSelectedUri = uriStr
                                pendingSelectedTitle = sound.title
                                playPreview(sound.uri, key)
                            },
                            onTogglePlay = {
                                if (playingKey == key) stopPreview() else playPreview(sound.uri, key)
                            }
                        )
                    }
                }

                // Uygulama içi tek kısa uyarı tonu (ezan değildir)
                if (builtInOptions.isNotEmpty()) {
                    item { SectionLabel("UYGULAMA İÇİ KISA TON") }
                    items(builtInOptions, key = { it.id }) { preset ->
                        val uriStr = preset.uriString ?: return@items
                        val key = "builtin_${preset.id}"
                        SoundRowItem(
                            title = preset.title,
                            subtitle = preset.subtitle,
                            isSelected = pendingMode == "SOUND" && pendingSelectedUri == uriStr,
                            isPlaying = playingKey == key,
                            onSelect = {
                                pendingMode = "SOUND"
                                pendingSelectedUri = uriStr
                                pendingSelectedTitle = preset.title
                                playPreview(Uri.parse(uriStr), key)
                            },
                            onTogglePlay = {
                                if (playingKey == key) stopPreview() else playPreview(Uri.parse(uriStr), key)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    stopPreview()
                    if (pendingMode != "SOUND" && onModeSelected != null) {
                        onModeSelected(pendingMode)
                    } else {
                        val finalUri = pendingSelectedUri ?: defaultNotificationUri.orEmpty()
                        val finalTitle = pendingSelectedTitle.ifBlank {
                            AdhanAudioCatalog.DEFAULT_SYSTEM_NOTIFICATION_TITLE
                        }
                        if (onModeSelected != null && currentMode != "SOUND") {
                            onModeSelected("SOUND")
                        }
                        onSoundSelected(finalUri, finalTitle)
                    }
                    onDismiss()
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppDimens.MinTouchTarget)
                    .testTag("confirm_sound_selection_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Seçimi Kaydet",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun ModeOptionCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(AppDimens.ChipRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.heightIn(min = AppDimens.MinTouchTarget)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SoundRowItem(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onTogglePlay: () -> Unit
) {
    Card(
        onClick = onSelect,
        shape = RoundedCornerShape(AppDimens.ChipRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppDimens.MinTouchTarget)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(48.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPlaying) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Durdur" else "Dinle",
                        tint = if (isPlaying) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Seçildi",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp)
                )
            }
        }
    }
}
