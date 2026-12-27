package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.entity.MosqueEntity
import com.example.data.remote.MosqueSearchResult
import com.example.ui.components.TimeBasedSilenceCard
import com.example.ui.theme.*
import com.example.viewmodel.MosqueModeViewModel

/**
 * Modern, Professional Mosque Mode Screen.
 * 1. Finds nearby real mosques via Overpass API (OpenStreetMap).
 * 2. Search real mosques by name via Geocoder & Nominatim.
 * 3. Never shows or asks coordinates to user.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MosqueModeScreen(
    onNavigateBack: () -> Unit,
    viewModel: MosqueModeViewModel = viewModel()
) {
    val context = LocalContext.current
    val mosques by viewModel.allMosques.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val hasFineLocation by viewModel.hasFineLocation.collectAsState()
    val hasBackgroundLocation by viewModel.hasBackgroundLocation.collectAsState()
    val hasDndAccess by viewModel.hasDndAccess.collectAsState()
    val isLocationEnabled by viewModel.isLocationEnabled.collectAsState()
    val lastDiagnostic by viewModel.lastDiagnostic.collectAsState()
    val systemStatus by viewModel.systemStatus.collectAsState()
    val isGeofenceActive by viewModel.isGeofenceActive.collectAsState()
    val isSilenced by viewModel.isSilenced.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val geofenceRadius by viewModel.geofenceRadius.collectAsState()
    val geofenceDwellSeconds by viewModel.geofenceDwellSeconds.collectAsState()
    val timeSilenceConfig by viewModel.timeSilenceConfig.collectAsState()

    val noSilenceZoneCount by viewModel.noSilenceZoneCount.collectAsState()
    val isSavingNoSilenceZone by viewModel.isSavingNoSilenceZone.collectAsState()

    val nearbyMosques by viewModel.nearbyMosques.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val isLoadingNearby by viewModel.isLoadingNearby.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var showAddMosqueSheet by remember { mutableStateOf(false) }
    var showSavedMosquesSheet by remember { mutableStateOf(false) }

    // Check permissions safely when resuming screen
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionStates()
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    // Fine Location Launcher
    val fineLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionStates()
    }

    fun openAppSettings() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (e2: Exception) {
                Toast.makeText(context, "Ayarlar açılamadı", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openDndSettings() {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            context.startActivity(intent)
        } catch (e: Exception) {
            openAppSettings()
        }
    }

    fun openLocationSettings() {
        try {
            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            context.startActivity(intent)
        } catch (e: Exception) {
            openAppSettings()
        }
    }

    val isAllPermissionsGranted = hasFineLocation && hasBackgroundLocation && hasDndAccess && isLocationEnabled

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Akıllı Cami Modu",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                isSilenced -> "Cihaz Sessizde (Konum / Cami)"
                                timeSilenceConfig.isCurrentlySilenced -> "Cihaz Sessizde (${timeSilenceConfig.activePrayerName ?: "Vakit"})"
                                !isAllPermissionsGranted -> "İzin gerekiyor"
                                isGeofenceActive && timeSilenceConfig.masterEnabled -> "Konum + Vakit Modu Aktif"
                                isGeofenceActive -> "Sanal Çit Aktif (${geofenceRadius.toInt()}m)"
                                timeSilenceConfig.masterEnabled -> "Vakit Modu Aktif"
                                else -> "Beklemede"
                            },
                            fontSize = 12.sp,
                            color = if (isSilenced || timeSilenceConfig.isCurrentlySilenced) MaterialTheme.colorScheme.primary
                                    else if (!isAllPermissionsGranted) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("mosque_mode_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    // Kayıtlı Camiler İkonu (Rozetli - Tıklanınca açılır)
                    IconButton(
                        onClick = { showSavedMosquesSheet = true },
                        modifier = Modifier.testTag("saved_mosques_top_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (mosques.isNotEmpty()) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = Color.Black
                                    ) {
                                        Text("${mosques.size}")
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmarks,
                                contentDescription = "Kayıtlı Camiler",
                                tint = if (mosques.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isAllPermissionsGranted) {
                        IconButton(
                            onClick = { showAddMosqueSheet = true },
                            modifier = Modifier.testTag("add_mosque_top_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddLocationAlt,
                                contentDescription = "Cami Ekle",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        containerColor = Color.Transparent
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)
                    )
                )
                .padding(paddingValues)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = AppDimens.FloatingBottomBarSpace),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Status banner
                item {
                    MosqueStatusCard(
                        isAllGranted = isAllPermissionsGranted,
                        isSilenced = isSilenced || timeSilenceConfig.isCurrentlySilenced,
                        isGeofenceActive = isGeofenceActive,
                        isTimeSilenceActive = timeSilenceConfig.masterEnabled,
                        silencedByTimeOnly = !isSilenced && timeSilenceConfig.isCurrentlySilenced
                    )
                }

                // Critical Permission Warning Card (shown only when Mosque Mode is enabled)
                if ((settings?.mosqueModeEnabled ?: true) && (!hasBackgroundLocation || !isLocationEnabled || !hasDndAccess)) {
                    item {
                        Card(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                            ),
                            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth().testTag("mosque_permission_warning_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = "Cami Modu İçin Eksik İzinler Var",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                Text(
                                    text = "Camiye girdiğinizde telefonun otomatik sessize alınabilmesi için aşağıdaki ayarların açık olması gerekir:",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!hasBackgroundLocation) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "• Arka plan konum: 'Her zaman'",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedButton(
                                            onClick = { openAppSettings() },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Ayarla", fontSize = 11.5.sp)
                                        }
                                    }
                                }
                                if (!isLocationEnabled) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "• Cihaz konum servisi (GPS) kapalı",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedButton(
                                            onClick = { openLocationSettings() },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Aç", fontSize = 11.5.sp)
                                        }
                                    }
                                }
                                if (!hasDndAccess) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "• Rahatsız Etmeyin (DND) izni",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedButton(
                                            onClick = { openDndSettings() },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("İzin Ver", fontSize = 11.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 1) Ayrı Özellik: Vakit Gelince Sessize Al (Konumdan Bağımsız)
                item {
                    TimeBasedSilenceCard(
                        config = timeSilenceConfig,
                        hasDndAccess = hasDndAccess,
                        onRequestDndAccess = { openDndSettings() },
                        onToggleMaster = { viewModel.toggleTimeBasedSilence(it) },
                        onSetVibrateOnly = { viewModel.setTimeBasedSilenceVibrateOnly(it) },
                        onTogglePrayer = { prayer, enabled -> viewModel.toggleTimeSilencePrayer(prayer, enabled) },
                        onToggleDay = { prayer, dayIndex -> viewModel.toggleTimeSilenceDay(prayer, dayIndex) },
                        onSetDays = { prayer, csv -> viewModel.setTimeSilenceDays(prayer, csv) },
                        onSetDuration = { prayer, mins -> viewModel.setTimeSilenceDuration(prayer, mins) },
                        onApplyToAll = { csv, mins -> viewModel.applyTimeSilenceToAll(csv, mins) },
                        onEndSilenceNow = { viewModel.endTimeBasedSilenceNow() }
                    )
                }

                // 2) Bölüm Başlığı: Konum ile Sessize Al (Cami Sanal Çiti)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Konum ile Sessize Al (Cami Modu)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // If permissions not yet fully granted, display Step-by-Step Permission Panel
                if (!isAllPermissionsGranted) {
                    item {
                        StepByStepPermissionPanel(
                            hasFineLocation = hasFineLocation,
                            hasBackgroundLocation = hasBackgroundLocation,
                            hasDndAccess = hasDndAccess,
                            onRequestFineLocation = {
                                fineLocationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            onOpenBackgroundLocationSettings = { openAppSettings() },
                            onOpenDndSettings = { openDndSettings() }
                        )
                    }
                } else {
                    // Settings Toggle Row
                    item {
                        Card(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Cami Modunu Etkinleştir",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Camiye girildiğinde vakit yakınsa sessize alır",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = settings?.mosqueModeEnabled ?: true,
                                        onCheckedChange = { viewModel.toggleMosqueMode(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary, checkedTrackColor = MaterialTheme.colorScheme.primary)
                                    )
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Sadece Titreşime Al",
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (settings?.mosqueModeVibrateOnly != false) "Titreşim modu" else "Tam sessiz mod",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = settings?.mosqueModeVibrateOnly ?: true,
                                        onCheckedChange = { viewModel.setVibrateOnly(it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary, checkedTrackColor = MaterialTheme.colorScheme.primary)
                                    )
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )

                                // ================= HARİÇ TUTULAN YERLER (EV, İŞ YERİ) =================
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Camiye Yakın Ev veya İş Yeri",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (noSilenceZoneCount == 0) {
                                            "Oradayken bir kez dokunun, Cami Modu orada telefonu sessize almasın."
                                        } else {
                                            "$noSilenceZoneCount yerde telefon sessize alınmıyor."
                                        },
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.addNoSilenceZoneHere() },
                                        enabled = !isSavingNoSilenceZone,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("btn_no_silence_here")
                                    ) {
                                        Text(
                                            text = if (isSavingNoSilenceZone) "Konum alınıyor…" else "Bulunduğum Yerde Sessize Alma",
                                            fontSize = 13.sp
                                        )
                                    }
                                    if (noSilenceZoneCount > 0) {
                                        TextButton(
                                            onClick = { viewModel.clearNoSilenceZones() },
                                            modifier = Modifier.testTag("btn_clear_no_silence")
                                        ) {
                                            Text(text = "Kayıtlı yerleri kaldır", fontSize = 12.5.sp)
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )

                                // ================= KURAL 3: HASSAS ALGILAMA MESAFESİ (YARIÇAP) SLIDER =================
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Algılama Mesafesi (Yarıçap)",
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Sadece cami binasını ve avlusunu kapsar (50m - 200m)",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(AppDimens.SmallRadius),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                                        ) {
                                            Text(
                                                text = "${geofenceRadius.toInt()} Metre",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    Slider(
                                        value = geofenceRadius,
                                        onValueChange = { viewModel.setGeofenceRadiusPreview(it) },
                                        onValueChangeFinished = { viewModel.commitGeofenceRadius() },
                                        valueRange = 50f..200f,
                                        steps = 14,
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("slider_geofence_radius")
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "50m (Dar)",
                                            fontSize = 10.5.sp,
                                            color = if (geofenceRadius.toInt() == 50) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (geofenceRadius.toInt() == 50) FontWeight.Bold else FontWeight.Normal
                                        )
                                        Text(
                                            text = "100m (Önerilen)",
                                            fontSize = 10.5.sp,
                                            color = if (geofenceRadius.toInt() == 100) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (geofenceRadius.toInt() == 100) FontWeight.Bold else FontWeight.Normal
                                        )
                                        Text(
                                            text = "200m (Geniş)",
                                            fontSize = 10.5.sp,
                                            color = if (geofenceRadius.toInt() == 200) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (geofenceRadius.toInt() == 200) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )

                                // ================= KURAL 3: ALGILAMA SÜRESİ (BEKLEME / DWELL TIME) SLIDER =================
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Algılama Süresi (Bekleme)",
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Cami alanında kalınca sessize alınır (15sn - 90sn)",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(AppDimens.SmallRadius),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                                        ) {
                                            Text(
                                                text = "${geofenceDwellSeconds} Saniye",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    Slider(
                                        value = geofenceDwellSeconds.toFloat(),
                                        onValueChange = { viewModel.updateGeofenceDwellSeconds(it.toInt()) },
                                        valueRange = 15f..90f,
                                        steps = 14,
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("slider_geofence_dwell")
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "15 sn (Hızlı)",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "30 sn (Önerilen)",
                                            fontSize = 10.5.sp,
                                            color = if (geofenceDwellSeconds == 30) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (geofenceDwellSeconds == 30) FontWeight.Bold else FontWeight.Normal
                                        )
                                        Text(
                                            text = "90 sn (Kararlı)",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Kayıtlı Camiler Kartı (Tıklanınca Kayıtlı Camiler Sheet'i Açılır)
                    item {
                        Card(
                            onClick = { showSavedMosquesSheet = true },
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("saved_mosques_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Bookmarks,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "Kayıtlı Camiler",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (mosques.isNotEmpty()) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(AppDimens.SmallRadius),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                                ) {
                                                    Text(
                                                        text = "${mosques.size}",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (mosques.isEmpty())
                                                "Henüz kayıtlı cami yok • Eklemek için tıklayın"
                                            else
                                                "${mosques.size} cami kayıtlı (${mosques.count { it.isEnabled }} aktif) • Görmek için tıkla",
                                            fontSize = 12.sp,
                                            color = if (mosques.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Görüntüle",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Yeni Cami Bul & Ekle Butonu
                    item {
                        Button(
                            onClick = { showAddMosqueSheet = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("add_mosque_button"),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Default.AddLocationAlt, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Yeni Cami Bul & Ekle",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    // "Şu An Bulunduğum Yeri Cami Olarak Kaydet" Hızlı Seçenek
                    item {
                        OutlinedButton(
                            onClick = {
                                viewModel.addMosqueFromCurrentLocation(customName = "") { success, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    if (success) {
                                        showSavedMosquesSheet = true
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                Icons.Default.MyLocation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Şu An Bulunduğum Yeri Cami Olarak Kaydet",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Akıllı Cami Modu Nasıl Çalışır Bilgilendirme Kartı
                    item {
                        Card(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Akıllı Cami Modu Nasıl Çalışır?",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                MosqueFeatureRow(
                                    icon = Icons.AutoMirrored.Filled.VolumeOff,
                                    title = "Vakit Girişinde Otomatik Sessiz",
                                    description = "Namaz vaktine 15 dakika kala ve vakit esnasında camiye girdiğinizde telefon kendiliğinden sessize alınır."
                                )
                                MosqueFeatureRow(
                                    icon = Icons.Default.FmdGood,
                                    title = "100 Metre Akıllı Sanal Çit",
                                    description = "Camiden uzaklaştığınız anda telefon eski zil sesi ve ses seviyesine anında otomatik geri döner."
                                )
                                MosqueFeatureRow(
                                    icon = Icons.Default.BatteryChargingFull,
                                    title = "Sıfır Pil Tüketimi",
                                    description = "Sürekli GPS çalıştırmaz, Android Geofence donanım çipi ile pilinizi tüketmeden çalışır."
                                )
                            }
                        }
                    }
                }

                // Geliştirici Test Paneli (Canlı Test Simülatörü)
                item {
                    DeveloperSimulationTestPanel(
                        onSimulateEnter = {
                            viewModel.simulateGeofenceEnter { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onSimulateExit = {
                            viewModel.simulateGeofenceExit { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onTestWakeup = {
                            viewModel.testWakeupAlarm { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                        onTestTimeSilence = {
                            viewModel.simulateTimeBasedSilence { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }

                // Son Algılama Teşhis Satırı
                item {
                    Card(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().testTag("mosque_last_diagnostic_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                val diagText = if (lastDiagnostic != null) {
                                    val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastDiagnostic!!.timestamp))
                                    "Son algılama: $timeFmt - ${lastDiagnostic!!.mosqueName} (${lastDiagnostic!!.result})"
                                } else {
                                    "Son algılama: Henüz bir işlem kaydedilmedi"
                                }
                                Text(
                                    text = diagText,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (systemStatus != null && systemStatus!!.text.isNotBlank()) {
                                val sysTimeFmt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(systemStatus!!.timestamp))
                                Text(
                                    text = "Çit durumu: $sysTimeFmt - ${systemStatus!!.text}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    modifier = Modifier.testTag("mosque_system_status_text")
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSavedMosquesSheet) {
        SavedMosquesBottomSheet(
            mosques = mosques,
            radiusMeters = geofenceRadius.toInt(),
            onDismiss = { showSavedMosquesSheet = false },
            onToggleMosque = { id, isChecked ->
                viewModel.toggleMosque(id, isChecked)
            },
            onDeleteMosque = { mosque ->
                viewModel.deleteMosque(mosque)
            },
            onOpenAddMosque = {
                showAddMosqueSheet = true
            }
        )
    }

    if (showAddMosqueSheet) {
        RealMosqueDiscoveryBottomSheet(
            onDismiss = { showAddMosqueSheet = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { viewModel.onSearchQueryChanged(it) },
            onFindNearby = { viewModel.findNearbyMosques() },
            isLoadingNearby = isLoadingNearby,
            isSearching = isSearching,
            nearbyMosques = nearbyMosques,
            searchResults = searchResults,
            addedMosques = mosques,
            onAddMosque = { result ->
                viewModel.addMosqueFromSearchResult(result)
            }
        )
    }
}

/**
 * 3 Aşamalı Gerçek Cami Seçim & Arama Paneli (BottomSheet)
 * 1. Tek tuşla yakındaki camileri listeleme (Overpass API - OpenStreetMap).
 * 2. İsimle cami arama (Android Geocoder + Nominatim API).
 * 3. Asla koordinat göstermez/sormaz. Tek tıkla arka planda Room DB ve Geofence'e kaydeder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealMosqueDiscoveryBottomSheet(
    onDismiss: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onFindNearby: () -> Unit,
    isLoadingNearby: Boolean,
    isSearching: Boolean,
    nearbyMosques: List<MosqueSearchResult>,
    searchResults: List<MosqueSearchResult>,
    addedMosques: List<MosqueEntity>,
    onAddMosque: (MosqueSearchResult) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Sayfa açıldığında yakındaki camiler henüz çekilmediyse otomatik tetikle
    LaunchedEffect(Unit) {
        if (nearbyMosques.isEmpty()) {
            onFindNearby()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gerçek Cami Bul & Ekle",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Yakınınızdaki camileri seçin veya isimle arayın",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Kapat", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

            // 2. İsimle Cami Arama Çubuğu
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "Cami Ara (Örn: Bağcılar Merkez Camii)",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Ara",
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Temizle",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (isSearching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(AppDimens.ChipRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mosque_search_input")
            )

            // 1. Yakınımdaki Camileri Bul Butonu (Tek Tuşla)
            Button(
                onClick = onFindNearby,
                enabled = !isLoadingNearby,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("find_nearby_mosques_button")
            ) {
                if (isLoadingNearby) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Yakındaki camiler taranıyor...", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Yakınımdaki Camileri Bul (GPS)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Results Section Title
            val isSearchActive = searchQuery.trim().length >= 2
            val displayList = if (isSearchActive) searchResults else nearbyMosques

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSearchActive) {
                        "Arama Sonuçları (${searchResults.size})"
                    } else {
                        "Yakındaki Camiler (2 km Çapında - ${nearbyMosques.size})"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (!isSearchActive && nearbyMosques.isNotEmpty()) {
                    Text(
                        text = "OpenStreetMap",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Results List
            if (isSearching || isLoadingNearby) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (isSearching) "Camiler aranıyor..." else "Yakındaki gerçek camiler taranıyor...",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (displayList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = if (isSearchActive) {
                                "'$searchQuery' ile eşleşen cami bulunamadı."
                            } else {
                                "Yakınınızda cami bulunamadı veya konum alınamadı.\nYukarıdaki arama çubuğundan cami adıyla arayabilirsiniz."
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(displayList) { result ->
                        val isAlreadyAdded = addedMosques.any {
                            it.name.equals(result.name, ignoreCase = true) ||
                                (Math.abs(it.latitude - result.latitude) < 0.0005 &&
                                 Math.abs(it.longitude - result.longitude) < 0.0005)
                        }

                        RealMosqueSearchResultCard(
                            result = result,
                            isAlreadyAdded = isAlreadyAdded,
                            onAdd = { onAddMosque(result) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RealMosqueSearchResultCard(
    result: MosqueSearchResult,
    isAlreadyAdded: Boolean,
    onAdd: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(AppDimens.ControlRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, if (isAlreadyAdded) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isAlreadyAdded) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mosque,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = result.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = result.displaySubtitle.ifEmpty { "100m sanal çit" },
                    fontSize = 12.sp,
                    color = if (result.distanceMeters != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isAlreadyAdded) {
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Eklendi",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                Button(
                    onClick = onAdd,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Ekle",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Ekle",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun MosqueItemCard(
    mosque: MosqueEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    // Zero coordinate rule: Ensure raw coordinate strings are never shown to user
    val displaySubtitle = when {
        mosque.address.isBlank() ||
            mosque.address.startsWith("Koordinat:") ||
            mosque.address.startsWith("Enlem:") -> "100 metre sanal çit aktif"
        else -> mosque.address
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mosque.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = displaySubtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = mosque.isEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary, checkedTrackColor = MaterialTheme.colorScheme.primary)
            )

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Sil",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun PermissionStepRow(
    stepNumber: Int,
    title: String,
    description: String,
    isGranted: Boolean,
    isClickable: Boolean,
    buttonText: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isGranted) MaterialTheme.colorScheme.primary else if (isClickable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )

            if (isGranted) {
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Text(text = "Verildi", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        Text(
            text = description,
            fontSize = 11.sp,
            color = if (isClickable || isGranted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )

        if (!isGranted) {
            Button(
                onClick = onClick,
                enabled = isClickable,
                shape = RoundedCornerShape(AppDimens.SmallRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .testTag("permission_step_${stepNumber}_button")
            ) {
                Text(
                    text = buttonText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isClickable) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
fun MosqueStatusCard(
    isAllGranted: Boolean,
    isSilenced: Boolean,
    isGeofenceActive: Boolean,
    isTimeSilenceActive: Boolean = false,
    silencedByTimeOnly: Boolean = false
) {
    val isReady = isAllGranted || isTimeSilenceActive
    val hasPermissionIssue = !isAllGranted && !isSilenced

    Card(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (isSilenced) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
            else if (hasPermissionIssue) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
            else if (isReady) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
            else MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            1.dp,
            if (isSilenced) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else if (hasPermissionIssue) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            else if (isReady) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSilenced) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        else if (hasPermissionIssue) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                        else if (isReady) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSilenced) Icons.AutoMirrored.Filled.VolumeOff
                    else if (hasPermissionIssue) Icons.Default.Warning
                    else if (isAllGranted) Icons.Default.Mosque
                    else if (isTimeSilenceActive) Icons.Default.Schedule
                    else Icons.Default.Shield,
                    contentDescription = null,
                    tint = if (isSilenced) MaterialTheme.colorScheme.primary
                           else if (hasPermissionIssue) MaterialTheme.colorScheme.error
                           else if (isReady) MaterialTheme.colorScheme.primary
                           else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column {
                Text(
                    text = if (isSilenced) "Cihaz Şu An Sessizde"
                    else if (hasPermissionIssue) "İzin gerekiyor"
                    else if (isAllGranted && isTimeSilenceActive) "Konum + Vakit Modu Hazır"
                    else if (isAllGranted) "Akıllı Cami Modu Hazır"
                    else if (isTimeSilenceActive) "Vakit Bazlı Sessize Alma Aktif"
                    else "İzinlerin Tamamlanması Gerekiyor",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (hasPermissionIssue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isSilenced && silencedByTimeOnly) "Vakit bazlı sessizlik aktif. Süre bitince ses açılacaktır."
                    else if (isSilenced) "Cami alanındasınız. Çıkıldığında ses açılacaktır."
                    else if (hasPermissionIssue) "Camiye girdiğinizde algılanabilmesi için gerekli izinleri tamamlayın."
                    else if (isAllGranted && isTimeSilenceActive) "Hem camiye girdiğinizde hem de seçili vakitlerde sessize alınır."
                    else if (isAllGranted) "Kayıtlı camilere yaklaşıldığında otomatik devreye girer."
                    else if (isTimeSilenceActive) "Konum modu için aşağıdaki adımları da tamamlayabilirsiniz."
                    else "Konum modu için 3 adımı tamamlayın veya yukarıdan vakit modunu açın.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun StepByStepPermissionPanel(
    hasFineLocation: Boolean,
    hasBackgroundLocation: Boolean,
    hasDndAccess: Boolean,
    onRequestFineLocation: () -> Unit,
    onOpenBackgroundLocationSettings: () -> Unit,
    onOpenDndSettings: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Gerekli İzinler (Kademeli Kurulum)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = "Cami modunun arka planda batarya tüketmeden ve kesintisiz çalışabilmesi için sırayla izinleri veriniz.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Step 1: Normal Location Permission
            PermissionStepRow(
                stepNumber = 1,
                title = "1. Adım: Normal Konum İzni",
                description = "Camiye yaklaşıldığını tespit etmek için hassas konum izni.",
                isGranted = hasFineLocation,
                isClickable = !hasFineLocation,
                buttonText = "İzin İste",
                onClick = onRequestFineLocation
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Step 2: Background Location Permission
            PermissionStepRow(
                stepNumber = 2,
                title = "2. Adım: Arka Plan Konum İzni",
                description = "Uygulama kapalıyken Geofence tetiklenmesi için 'Her zaman izin ver' seçeneği gereklidir.",
                isGranted = hasBackgroundLocation,
                isClickable = hasFineLocation && !hasBackgroundLocation,
                buttonText = "Ayarlardan 'Her Zaman' Seç",
                onClick = onOpenBackgroundLocationSettings
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Step 3: Do Not Disturb Permission
            PermissionStepRow(
                stepNumber = 3,
                title = "3. Adım: Rahatsız Etmeyin (DND) İzni",
                description = "Camiye girildiğinde telefonun otomatik sessize alınabilmesi için gereklidir.",
                isGranted = hasDndAccess,
                isClickable = hasFineLocation && hasBackgroundLocation && !hasDndAccess,
                buttonText = "DND İzni Ver",
                onClick = onOpenDndSettings
            )
        }
    }
}

/**
 * Geliştirici Test Paneli (Canlı Simülatör)
 * Camiye gitmeden evde veya ofiste Cami Modunu canlı test etmeyi sağlar.
 */
@Composable
fun DeveloperSimulationTestPanel(
    onSimulateEnter: () -> Unit,
    onSimulateExit: () -> Unit,
    onTestWakeup: () -> Unit,
    onTestTimeSilence: () -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("developer_simulation_panel")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Geliştirici Test Paneli (Canlı Simülatör)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Camiye gitmeden evde veya ofiste bu özelliği test edin.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Buton 1: Camiye Girişi Simüle Et (Test)
            Button(
                onClick = onSimulateEnter,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("simulate_mosque_enter_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f))
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Camiye Girişi Simüle Et (Test)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Buton 2: Camiden Çıkışı Simüle Et (Test)
            Button(
                onClick = onSimulateExit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("simulate_mosque_exit_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f))
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Camiden Çıkışı Simüle Et (Test)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Buton 3: 20 Dk Kala Uyanmayı Test Et
            Button(
                onClick = onTestWakeup,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("test_wakeup_alarm_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f))
            ) {
                Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "20 Dk Kala Uyanmayı Test Et",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Buton 4: Vakit Gelince Sessize Almayı Test Et (1 dk)
            Button(
                onClick = onTestTimeSilence,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("test_time_silence_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.50f))
            ) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Vakit Sessizliğini Test Et (1 dk)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun MosqueFeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )
        }
    }
}

/**
 * Kayıtlı Camiler Paneli (BottomSheet)
 * Sayfa üzerinde kalabalık yapmaması için ayrı ikon ve panel olarak gösterilir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedMosquesBottomSheet(
    mosques: List<MosqueEntity>,
    radiusMeters: Int = 100,
    onDismiss: () -> Unit,
    onToggleMosque: (Long, Boolean) -> Unit,
    onDeleteMosque: (MosqueEntity) -> Unit,
    onOpenAddMosque: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filterQuery by remember { mutableStateOf("") }

    val filteredList = remember(mosques, filterQuery) {
        if (filterQuery.isBlank()) {
            mosques
        } else {
            val q = filterQuery.trim().lowercase(java.util.Locale.forLanguageTag("tr-TR"))
            mosques.filter {
                it.name.lowercase(java.util.Locale.forLanguageTag("tr-TR")).contains(q) ||
                    it.address.lowercase(java.util.Locale.forLanguageTag("tr-TR")).contains(q)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            LiquidGlassSheetHeader {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmarks,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Kayıtlı Camiler",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (mosques.isNotEmpty()) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    ) {
                                        Text(
                                            text = "${mosques.size}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${mosques.count { it.isEnabled }} aktif çit takip ediliyor (${radiusMeters}m)",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Kapat",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 32.dp)
        ) {

            // Arama Kutusu (Kayıtlı cami sayısı 3'ten fazlaysa göster)
            if (mosques.size > 3) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = {
                        Text(
                            "Kayıtlı camilerde ara...",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (filterQuery.isNotEmpty()) {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Temizle",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Liste veya Boş Durum
            if (filteredList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mosque,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = if (filterQuery.isBlank()) "Henüz Kayıtlı Cami Yok" else "Aramaya uygun cami bulunamadı",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (filterQuery.isBlank())
                                "Yeni camiler eklemek için aşağıdaki butona basın veya konumunuzu yenileyin."
                            else
                                "Farklı bir cami adı aramayı deneyebilirsiniz.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredList, key = { it.id }) { mosque ->
                        MosqueItemCard(
                            mosque = mosque,
                            onToggle = { isChecked -> onToggleMosque(mosque.id, isChecked) },
                            onDelete = { onDeleteMosque(mosque) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Yeni Cami Bul & Ekle Butonu
            Button(
                onClick = {
                    onDismiss()
                    onOpenAddMosque()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = Icons.Default.AddLocationAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Yeni Cami Bul & Ekle",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}
