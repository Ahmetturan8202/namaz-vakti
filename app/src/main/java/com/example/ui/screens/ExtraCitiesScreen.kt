package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.DiyanetIlce
import com.example.data.remote.DiyanetSehir
import com.example.data.repository.ExtraCityRepository
import com.example.data.repository.ExtraCitySummary
import com.example.data.repository.PrayerRepository
import com.example.ui.components.DiyanetDistrictPickerSheet
import com.example.ui.components.IslamicPatternBackground
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun ExtraCitiesScreen(
    onNavigateBack: () -> Unit,
    onPromoteToMainCity: (city: String, district: String, diyanetId: String) -> Unit
) {
    BackHandler(onBack = onNavigateBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val extraRepo = remember(context) { ExtraCityRepository(context) }
    val prayerRepo = remember(context) { PrayerRepository(context) }
    val rawRows by remember(extraRepo) { extraRepo.observeAllRows() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            nowMillis = System.currentTimeMillis()
            delay(60_000L)
        }
    }
    val summaries = remember(rawRows, nowMillis) {
        ExtraCityRepository.buildSummaries(rawRows, nowMillis)
    }

    var showPicker by remember { mutableStateOf(false) }
    var cities by remember { mutableStateOf<List<DiyanetSehir>>(emptyList()) }
    var districts by remember { mutableStateOf<List<DiyanetIlce>>(emptyList()) }
    var selectedCity by remember { mutableStateOf<DiyanetSehir?>(null) }
    var isLoadingPicker by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var confirmPromoteTarget by remember { mutableStateOf<ExtraCitySummary?>(null) }

    LaunchedEffect(Unit) {
        runCatching { extraRepo.refreshAllExtraCities() }
    }

    fun openCityPicker() {
        showPicker = true
        if (cities.isEmpty()) {
            scope.launch {
                isLoadingPicker = true
                cities = prayerRepo.fetchDiyanetCities()
                isLoadingPicker = false
            }
        }
    }

    IslamicPatternBackground(
        modifier = Modifier
            .fillMaxSize()
            .testTag("extra_cities_screen")
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            floatingActionButton = {
                if (summaries.size < ExtraCityRepository.MAX_EXTRA_CITIES) {
                    FloatingActionButton(
                        onClick = { openCityPicker() },
                        modifier = Modifier.testTag("extra_city_add_fab")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Şehir ekle")
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding()),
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
                        modifier = Modifier.testTag("extra_cities_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri dön",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Başka Şehirler",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${summaries.size} / ${ExtraCityRepository.MAX_EXTRA_CITIES} şehir · Ana şehriniz değişmez",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = AppDimens.ScreenHorizontal, vertical = 4.dp)
                    )
                }

                if (summaries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(AppDimens.SpaceXL),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Henüz ek şehir eklemediniz.",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "En fazla 5 şehrin 30 günlük Diyanet vakitlerini çevrimdışı takip edebilirsiniz.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { openCityPicker() },
                                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                            ) {
                                Text("Şehir Ekle")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = AppDimens.ScreenHorizontal,
                            end = AppDimens.ScreenHorizontal,
                            top = AppDimens.SpaceSM,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
                    ) {
                        items(summaries, key = { it.diyanetId }) { item ->
                            ExtraCityCard(
                                summary = item,
                                onDelete = {
                                    scope.launch {
                                        extraRepo.removeExtraCity(item.diyanetId)
                                        statusMessage = "${item.district} kaldırıldı."
                                    }
                                },
                                onRefresh = {
                                    scope.launch {
                                        val res = extraRepo.addOrRefreshExtraCity(
                                            diyanetId = item.diyanetId,
                                            city = item.city,
                                            district = item.district
                                        )
                                        statusMessage = res.fold(
                                            onSuccess = { count -> "${item.district} güncellendi ($count günlük vakit kaydedildi)." },
                                            onFailure = { err -> err.message ?: "Vakitler güncellenemedi." }
                                        )
                                    }
                                },
                                onRequestPromote = {
                                    confirmPromoteTarget = item
                                }
                            )
                        }
                    }
                }
            }
            }
        }
    }

    if (showPicker) {
        DiyanetDistrictPickerSheet(
            cities = cities,
            districts = districts,
            selectedCity = selectedCity,
            selectedDistrict = null,
            isLoading = isLoadingPicker,
            onCitySelected = { city ->
                selectedCity = city
                districts = emptyList()
                scope.launch {
                    isLoadingPicker = true
                    districts = prayerRepo.fetchDiyanetDistricts(city.sehirID, city.sehirAdi)
                    isLoadingPicker = false
                }
            },
            onDistrictSelected = { city, district ->
                showPicker = false
                scope.launch {
                    val result = extraRepo.addOrRefreshExtraCity(
                        diyanetId = district.ilceID,
                        city = city.sehirAdi,
                        district = district.ilceAdi
                    )
                    statusMessage = result.fold(
                        onSuccess = { count -> "${district.ilceAdi} eklendi ($count günlük vakit kaydedildi)." },
                        onFailure = { err -> err.message ?: "Şehir eklenemedi." }
                    )
                }
            },
            onDismiss = { showPicker = false }
        )
    }

    confirmPromoteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmPromoteTarget = null },
            title = { Text("Ana şehrim yap") },
            text = {
                Text(
                    "${target.city} / ${target.district} ana şehriniz olarak ayarlansın mı? Alarmlar, widget'lar ve ana vakitler bu şehre göre güncellenecektir."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmPromoteTarget = null
                        onPromoteToMainCity(target.city, target.district, target.diyanetId)
                        statusMessage = "${target.district} ana şehriniz olarak ayarlanıyor."
                    },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                ) {
                    Text("Evet, ana şehrim yap")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmPromoteTarget = null },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                ) {
                    Text("Vazgeç")
                }
            }
        )
    }
}

@Composable
private fun ExtraCityCard(
    summary: ExtraCitySummary,
    onDelete: () -> Unit,
    onRefresh: () -> Unit,
    onRequestPromote: () -> Unit
) {
    val today = summary.today
    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extra_city_card_${summary.diyanetId}"),
        shape = RoundedCornerShape(AppDimens.CardRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${summary.city} / ${summary.district}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            today == null -> "Vakitler güncellenmeli · Bugünün verisi yok"
                            summary.nextPrayerName != null && summary.remainingText != null ->
                                "Sıradaki: ${summary.nextPrayerName} (${summary.nextPrayerTime}) · ${summary.remainingText}"
                            else ->
                                "Saat dilimi bilinmediği için geri sayım gizlendi · ${summary.daysCount} gün çevrimdışı"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (today == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("extra_city_delete_${summary.diyanetId}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "${summary.district} şehrini kaldır",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (today != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PrayerMiniColumn("İmsak", today.fajr)
                    PrayerMiniColumn("Güneş", today.sunrise)
                    PrayerMiniColumn("Öğle", today.dhuhr)
                    PrayerMiniColumn("İkindi", today.asr)
                    PrayerMiniColumn("Akşam", today.maghrib)
                    PrayerMiniColumn("Yatsı", today.isha)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onRequestPromote,
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("extra_city_promote_${summary.diyanetId}")
                    ) {
                        Text("Ana şehrim yap")
                    }
                }
            } else {
                Text(
                    text = "Bugünün vakit verisi eksik. İnternet bağlantısıyla yenileyebilirsiniz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM, Alignment.End)
                ) {
                    OutlinedButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("extra_city_refresh_${summary.diyanetId}")
                    ) {
                        Text("Yenile")
                    }
                    OutlinedButton(
                        onClick = onRequestPromote,
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("extra_city_promote_${summary.diyanetId}")
                    ) {
                        Text("Ana şehrim yap")
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerMiniColumn(label: String, time: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = time.take(5),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
