package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.update.UpdateFlowState
import com.example.data.update.UpdateInstaller
import com.example.data.update.UpdateManifestInfo
import com.example.data.update.UpdatePreferences
import com.example.data.update.UpdateRepository
import com.example.ui.theme.AppDimens
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun UpdateFlowHost() {
    val context = LocalContext.current
    val view = LocalView.current
    val flowState by UpdateInstaller.flowState.collectAsStateWithLifecycle()

    val pendingPermissionInfo = (flowState as? UpdateFlowState.NeedsUnknownSourcesPermission)?.info
    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val info = pendingPermissionInfo ?: return@rememberLauncherForActivityResult
        if (UpdateInstaller.canInstallPackages(context)) {
            UpdateInstaller.startDownloadAndInstall(context, info)
        }
    }

    when (val current = flowState) {
        UpdateFlowState.Idle -> Unit

        is UpdateFlowState.Available -> {
            val info = current.info
            AlertDialog(
                onDismissRequest = { UpdateInstaller.dismiss() },
                shape = RoundedCornerShape(AppDimens.HeroCardRadius),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = "Yeni sürüm ${info.versionName} hazır",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)) {
                        Text(
                            text = if (info.notes.isNotBlank()) {
                                info.notes
                            } else {
                                "Yeni iyileştirmeler ve hata düzeltmeleri içeren ${info.versionName} sürümü yayınlandı."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Sürüm kodu: ${info.versionCode}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            view.performExpressiveConfirm()
                            UpdateInstaller.startDownloadAndInstall(context, info)
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("update_dialog_confirm_button")
                    ) {
                        Text("Güncelle")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            view.performExpressiveTick()
                            UpdateInstaller.dismiss()
                        },
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("update_dialog_later_button")
                    ) {
                        Text("Sonra")
                    }
                }
            )
        }

        is UpdateFlowState.NeedsUnknownSourcesPermission -> {
            val info = current.info
            AlertDialog(
                onDismissRequest = { UpdateInstaller.dismiss() },
                shape = RoundedCornerShape(AppDimens.HeroCardRadius),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = "Kurulum izni gerekiyor",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Text(
                        text = "Yeni sürümü uygulama içinden doğrudan kurabilmek için \"Bilinmeyen uygulamaları yükle\" iznini açmanız gerekir. Dilerseniz tarayıcı üzerinden de indirebilirsiniz.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            view.performExpressiveConfirm()
                            unknownSourcesLauncher.launch(UpdateInstaller.buildUnknownSourcesIntent(context))
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("update_permission_settings_button")
                    ) {
                        Text("Ayarlara Git")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)) {
                        TextButton(
                            onClick = {
                                view.performExpressiveTick()
                                UpdateInstaller.openBrowserFallback(context, info)
                                UpdateInstaller.dismiss()
                            },
                            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                        ) {
                            Text("Tarayıcıdan İndir")
                        }
                        TextButton(
                            onClick = {
                                view.performExpressiveTick()
                                UpdateInstaller.dismiss()
                            },
                            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                        ) {
                            Text("İptal")
                        }
                    }
                }
            )
        }

        is UpdateFlowState.WifiRequired -> {
            val info = current.info
            AlertDialog(
                onDismissRequest = { UpdateInstaller.dismiss() },
                shape = RoundedCornerShape(AppDimens.HeroCardRadius),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = "Wi-Fi bağlantısı bekleniyor",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Text(
                        text = "\"Sadece Wi-Fi ile indir\" ayarı açık. Mobil veri kullanmamak için Wi-Fi'ye bağlanın veya tarayıcı üzerinden indirin.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            view.performExpressiveTick()
                            UpdateInstaller.openBrowserFallback(context, info)
                            UpdateInstaller.dismiss()
                        },
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Text("Tarayıcıdan İndir")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { UpdateInstaller.dismiss() },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Text("Tamam")
                    }
                }
            )
        }

        is UpdateFlowState.Downloading -> {
            val info = current.info
            val downloadedMb = current.downloadedBytes / (1024f * 1024f)
            val totalMb = current.totalBytes / (1024f * 1024f)
            AlertDialog(
                onDismissRequest = { /* Keep modal during download */ },
                shape = RoundedCornerShape(AppDimens.HeroCardRadius),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = "Sürüm ${info.versionName} indiriliyor",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)) {
                        if (current.progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { current.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_download_progress")
                            )
                            val pct = (current.progress * 100f).toInt().coerceIn(0, 100)
                            val detail = if (current.totalBytes > 0L) {
                                String.format(Locale.US, "%%%d · %.1f / %.1f MB", pct, downloadedMb, totalMb)
                            } else {
                                "%$pct"
                            }
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = String.format(Locale.US, "%.1f MB indirildi", downloadedMb),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(
                        onClick = {
                            view.performExpressiveTick()
                            UpdateInstaller.dismiss()
                        },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Text("İptal")
                    }
                }
            )
        }

        is UpdateFlowState.Verifying, is UpdateFlowState.Installing -> {
            val isVerifying = current is UpdateFlowState.Verifying
            AlertDialog(
                onDismissRequest = {},
                shape = RoundedCornerShape(AppDimens.HeroCardRadius),
                title = {
                    Text(
                        text = if (isVerifying) "Dosya doğrulanıyor" else "Kurulum hazırlanıyor",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = if (isVerifying) {
                                "SHA-256 güvenlik imzası kontrol ediliyor..."
                            } else {
                                "Güncelleme paketi yükleniyor..."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {}
            )
        }

        is UpdateFlowState.ErrorFallback -> {
            AlertDialog(
                onDismissRequest = { UpdateInstaller.dismiss() },
                shape = RoundedCornerShape(AppDimens.HeroCardRadius),
                title = {
                    Text(
                        text = "Tarayıcıya yönlendirildi",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { UpdateInstaller.dismiss() },
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Text("Tamam")
                    }
                }
            )
        }
    }
}

@Composable
fun SettingsUpdatesGroup(
    onUpdateFound: (UpdateManifestInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    UpdatePreferences.ensureInitialized(context)
    val updatePrefs by UpdatePreferences.settings.collectAsStateWithLifecycle()
    val isConfigured = remember { UpdateRepository.isUpdaterConfigured() }
    var isChecking by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
    ) {
        Text(
            text = "Güncellemeler",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = AppDimens.SpaceXXS)
        )
        Surface(
            shape = RoundedCornerShape(AppDimens.CardRadius),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_updates_group")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sürüm ${BuildConfig.VERSION_NAME} (Kod: ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isConfigured) {
                                "Son kontrol: ${UpdatePreferences.formatLastCheckTime(updatePrefs.lastCheckTimestamp)}"
                            } else {
                                "Bu derlemede güncelleme kapalı"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isConfigured) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        modifier = Modifier.padding(start = 56.dp, end = AppDimens.SpaceMD)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (isChecking) return@Button
                                view.performExpressiveTick()
                                isChecking = true
                                scope.launch {
                                    val found = UpdateRepository.checkForUpdate(
                                        context = context,
                                        respectWifiConstraint = false
                                    )
                                    isChecking = false
                                    if (found != null) {
                                        onUpdateFound(found)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Uygulama güncel",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            enabled = !isChecking,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("settings_check_updates_button")
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isChecking) "Kontrol ediliyor..." else "Şimdi kontrol et")
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        modifier = Modifier.padding(start = 56.dp, end = AppDimens.SpaceMD)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clickable {
                                view.performExpressiveTick()
                                UpdatePreferences.setAutoCheckEnabled(
                                    context,
                                    !updatePrefs.autoCheckEnabled
                                )
                            }
                            .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM)
                            .testTag("settings_auto_update_switch"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Otomatik kontrol",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Uygulama açılışında ve 6 saatte bir yeni sürümü kontrol eder",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = updatePrefs.autoCheckEnabled,
                            onCheckedChange = { enabled ->
                                view.performExpressiveTick()
                                UpdatePreferences.setAutoCheckEnabled(context, enabled)
                            }
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        modifier = Modifier.padding(start = 56.dp, end = AppDimens.SpaceMD)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clickable {
                                view.performExpressiveTick()
                                UpdatePreferences.setWifiOnlyEnabled(
                                    context,
                                    !updatePrefs.wifiOnlyEnabled
                                )
                            }
                            .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM)
                            .testTag("settings_wifi_only_update_switch"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Wifi,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sadece Wi-Fi ile indir",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "İndirme ve arka plan kontrollerini yalnızca kablosuz ağda yapar",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = updatePrefs.wifiOnlyEnabled,
                            onCheckedChange = { enabled ->
                                view.performExpressiveTick()
                                UpdatePreferences.setWifiOnlyEnabled(context, enabled)
                            }
                        )
                    }
                }
            }
        }
    }
}
