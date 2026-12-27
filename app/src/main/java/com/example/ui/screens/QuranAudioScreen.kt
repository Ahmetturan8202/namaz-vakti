package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppDatabase
import com.example.data.local.ArabicSurahTextState
import com.example.data.local.QuranAudioCache
import com.example.data.local.QuranAudioCatalog
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranMealRepository
import com.example.data.local.QuranMealTextUtils
import com.example.data.local.QuranRepeatMode
import com.example.data.local.QuranSleepTimerOption
import com.example.data.local.QuranSurah
import com.example.data.local.QuranSurahTextLoader
import com.example.service.QuranAudioController
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.launch

@Composable
fun QuranAudioScreen(
    onNavigateBack: () -> Unit,
    initialSurah: Int? = null,
    initialAyah: Int? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioState by QuranAudioController.state.collectAsStateWithLifecycle()
    val downloadProgress by QuranAudioCache.downloadProgress.collectAsStateWithLifecycle()
    val queuedKeys by QuranAudioCache.queuedKeys.collectAsStateWithLifecycle()
    val downloadedKeys by QuranAudioCache.downloadedKeys.collectAsStateWithLifecycle()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showReciterDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var pendingMeteredAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showSurahList by rememberSaveable { mutableStateOf(initialSurah == null && !audioState.hasActiveSession) }
    var currentArabicText by remember { mutableStateOf<String?>(null) }
    var currentMealText by remember { mutableStateOf<String?>(null) }
    var arabicState by remember { mutableStateOf(ArabicSurahTextState()) }
    var arabicRetryNonce by remember { mutableIntStateOf(0) }
    var initialHandled by rememberSaveable { mutableStateOf(false) }

    val mealRepo = remember(context) { QuranMealRepository.getInstance(context) }
    val surahTextLoader = remember(context) {
        QuranSurahTextLoader(AppDatabase.getInstance(context).quranDao())
    }

    fun executeWithMeteredCheck(action: () -> Unit) {
        if (QuranAudioCache.shouldShowMeteredWarning(context)) {
            pendingMeteredAction = action
        } else {
            action()
        }
    }

    LaunchedEffect(context) {
        QuranAudioController.restoreLastPositionIfIdle(context)
        QuranAudioCache.refreshDownloadedSet(context, audioState.reciter.id)
    }

    LaunchedEffect(audioState.reciter.id) {
        QuranAudioCache.refreshDownloadedSet(context, audioState.reciter.id)
    }

    LaunchedEffect(initialSurah, initialAyah) {
        if (!initialHandled && initialSurah != null) {
            initialHandled = true
            val targetAyah = initialAyah ?: 1
            showSurahList = false
            executeWithMeteredCheck {
                QuranAudioController.playSurahAyah(context, initialSurah, targetAyah, audioState.reciter.id)
            }
        }
    }

    // Aktif sure Arapça metnini yükle (sure doğrulamalı ve hata/tekrar dene destekli)
    LaunchedEffect(audioState.surahNumber, arabicRetryNonce) {
        val targetSurah = audioState.surahNumber
        arabicState = ArabicSurahTextState.loadingFor(targetSurah)
        val result = surahTextLoader.getSurahAyahs(targetSurah)
        arabicState = result.fold(
            onSuccess = { loaded -> ArabicSurahTextState.loadedFor(targetSurah, loaded) },
            onFailure = { ArabicSurahTextState.errorFor(targetSurah) }
        )
    }

    // Aktif ayet metni ve Diyanet mealini güncelle
    LaunchedEffect(audioState.surahNumber, audioState.ayahNumber, audioState.isBasmala, arabicState) {
        if (audioState.isBasmala) {
            currentArabicText = null
            currentMealText = "Besmele"
        } else {
            currentArabicText = arabicState.textFor(audioState.surahNumber, audioState.ayahNumber)
            val meal = mealRepo.getMealDirect(audioState.surahNumber, audioState.ayahNumber)
            currentMealText = if (meal != null) {
                QuranMealTextUtils.displayTextOrFallback(meal.text)
            } else {
                null
            }
        }
    }

    val filteredSurahs = remember(searchQuery) {
        val norm = QuranMealTextUtils.normalizeForSearch(searchQuery)
        if (norm.isBlank()) {
            QuranCatalog.surahs
        } else {
            QuranCatalog.surahs.filter {
                QuranMealTextUtils.normalizeForSearch(it.nameTr).contains(norm) ||
                    it.number.toString() == norm
            }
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
            .testTag("quran_audio_screen_root")
    ) {
        // Üst çubuk
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceXS, vertical = AppDimens.SpaceXXS),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier.testTag("quran_audio_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Geri dön"
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kur'an Dinle",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = audioState.reciter.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = { showReciterDialog = true },
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
            ) {
                Text("Hafız")
            }
        }

        // Görünüm seçici
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            FilterChip(
                selected = !showSurahList,
                onClick = { showSurahList = false },
                label = { Text("Oynatıcı") },
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
            )
            FilterChip(
                selected = showSurahList,
                onClick = { showSurahList = true },
                label = { Text("Sure Listesi") },
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
            )
        }

        Spacer(modifier = Modifier.height(AppDimens.SpaceXS))

        downloadProgress?.errorMessage?.let { dlErr ->
            LiquidGlassSurface(
                shape = RoundedCornerShape(AppDimens.CardRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.ScreenHorizontal)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceXS),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = dlErr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { QuranAudioCache.clearDownloadError() },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                    ) {
                        Text("Kapat")
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppDimens.SpaceXS))
        }

        if (showSurahList) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = { Text("Sure ara...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Ara") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Temizle")
                        }
                    }
                },
                shape = RoundedCornerShape(AppDimens.CardRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.ScreenHorizontal)
            )
            Spacer(modifier = Modifier.height(AppDimens.SpaceXS))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = AppDimens.ScreenHorizontal,
                    vertical = AppDimens.SpaceXS
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                items(filteredSurahs, key = { it.number }) { surah ->
                    val key = QuranAudioCache.surahKey(audioState.reciter.id, surah.number)
                    val isDownloaded = key in downloadedKeys
                    val activeDownload = downloadProgress?.takeIf {
                        it.isDownloading &&
                            it.reciterId == audioState.reciter.id &&
                            it.surahNumber == surah.number
                    }
                    val isQueued = key in queuedKeys
                    SurahAudioRow(
                        surah = surah,
                        isCurrent = audioState.hasActiveSession && audioState.surahNumber == surah.number,
                        isDownloaded = isDownloaded,
                        downloadRatio = activeDownload?.let {
                            if (it.total > 0) it.completed.toFloat() / it.total.toFloat() else 0f
                        },
                        isDownloading = activeDownload != null,
                        isQueued = isQueued,
                        onPlay = {
                            val startPlaying = {
                                showSurahList = false
                                QuranAudioController.playSurahAyah(
                                    context,
                                    surah.number,
                                    1,
                                    audioState.reciter.id
                                )
                            }
                            if (isDownloaded) {
                                startPlaying()
                            } else {
                                executeWithMeteredCheck(startPlaying)
                            }
                        },
                        onDownloadToggle = {
                            when {
                                activeDownload != null || isQueued -> {
                                    QuranAudioCache.cancelSurahDownload(audioState.reciter.id, surah.number)
                                }
                                isDownloaded -> {
                                    scope.launch {
                                        QuranAudioCache.deleteDownloadedSurah(context, audioState.reciter.id, surah.number)
                                    }
                                }
                                else -> {
                                    executeWithMeteredCheck {
                                        QuranAudioCache.enqueueSurahDownload(
                                            context,
                                            audioState.reciter,
                                            surah.number
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            }
        } else {
            // Tam Oynatıcı Görünümü
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = AppDimens.ScreenHorizontal,
                    vertical = AppDimens.SpaceSM
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
            ) {
                item {
                    val key = QuranAudioCache.surahKey(audioState.reciter.id, audioState.surahNumber)
                    val isDownloaded = key in downloadedKeys
                    val progressRatio = if (audioState.durationMs > 0L) {
                        (audioState.positionMs.toFloat() / audioState.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppDimens.SpaceMD),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Headphones,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = audioState.surahNameTr,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (audioState.isBasmala) {
                                    "Besmele"
                                } else {
                                    "${audioState.ayahNumber} / ${audioState.totalAyahsInSurah}. Ayet"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            LinearProgressIndicator(
                                progress = { progressRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )

                            // Hata durumu
                            audioState.errorMessage?.let { err ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                                ) {
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                    TextButton(
                                        onClick = { QuranAudioController.retry(context) },
                                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Tekrar dene")
                                    }
                                }
                            }

                            // Oynatma tuşları
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        val nextMode = when (audioState.repeatMode) {
                                            QuranRepeatMode.OFF -> QuranRepeatMode.AYAH
                                            QuranRepeatMode.AYAH -> QuranRepeatMode.SURAH
                                            QuranRepeatMode.SURAH -> QuranRepeatMode.OFF
                                        }
                                        QuranAudioController.setRepeatMode(context, nextMode)
                                    },
                                    modifier = Modifier.testTag("audio_repeat_button")
                                ) {
                                    Icon(
                                        imageVector = if (audioState.repeatMode == QuranRepeatMode.AYAH) {
                                            Icons.Filled.RepeatOne
                                        } else {
                                            Icons.Filled.Repeat
                                        },
                                        contentDescription = "Tekrar: ${audioState.repeatMode.label}",
                                        tint = if (audioState.repeatMode == QuranRepeatMode.OFF) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }

                                IconButton(
                                    onClick = { QuranAudioController.previousAyah(context) },
                                    modifier = Modifier.testTag("audio_prev_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipPrevious,
                                        contentDescription = "Önceki ayet",
                                        modifier = Modifier.size(32.dp)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                        .clickable(role = Role.Button) {
                                            if (audioState.isPlaying || isDownloaded) {
                                                QuranAudioController.togglePlayPause(context)
                                            } else {
                                                executeWithMeteredCheck {
                                                    QuranAudioController.togglePlayPause(context)
                                                }
                                            }
                                        }
                                        .testTag("audio_play_pause_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (audioState.isBuffering && audioState.isPlaying) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(28.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (audioState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (audioState.isPlaying) "Duraklat" else "Oynat",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { QuranAudioController.nextAyah(context) },
                                    modifier = Modifier.testTag("audio_next_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipNext,
                                        contentDescription = "Sonraki ayet",
                                        modifier = Modifier.size(32.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { showSleepDialog = true },
                                    modifier = Modifier.testTag("audio_sleep_timer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Timer,
                                        contentDescription = "Uyku zamanlayıcısı: ${audioState.sleepTimerOption.label}",
                                        tint = if (audioState.sleepTimerOption == QuranSleepTimerOption.OFF) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                            }

                            // Hız, tekrar ve zamanlayıcı etiketleri
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                            ) {
                                QuranAudioCatalog.SPEED_OPTIONS.forEach { spd ->
                                    FilterChip(
                                        selected = audioState.playbackSpeed == spd,
                                        onClick = { QuranAudioController.setPlaybackSpeed(context, spd) },
                                        label = { Text(QuranAudioCatalog.formatSpeedLabel(spd)) },
                                        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                                    )
                                }
                                val currentSurahActiveDownload = downloadProgress?.takeIf {
                                    it.isDownloading &&
                                        it.reciterId == audioState.reciter.id &&
                                        it.surahNumber == audioState.surahNumber
                                }
                                val isCurrentSurahQueued = key in queuedKeys
                                FilterChip(
                                    selected = isDownloaded || currentSurahActiveDownload != null || isCurrentSurahQueued,
                                    onClick = {
                                        when {
                                            currentSurahActiveDownload != null || isCurrentSurahQueued -> {
                                                QuranAudioCache.cancelSurahDownload(
                                                    audioState.reciter.id,
                                                    audioState.surahNumber
                                                )
                                            }
                                            isDownloaded -> {
                                                scope.launch {
                                                    QuranAudioCache.deleteDownloadedSurah(
                                                        context,
                                                        audioState.reciter.id,
                                                        audioState.surahNumber
                                                    )
                                                }
                                            }
                                            else -> {
                                                executeWithMeteredCheck {
                                                    QuranAudioCache.enqueueSurahDownload(
                                                        context,
                                                        audioState.reciter,
                                                        audioState.surahNumber
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = when {
                                                currentSurahActiveDownload != null || isCurrentSurahQueued -> Icons.Filled.Close
                                                isDownloaded -> Icons.Filled.DeleteOutline
                                                else -> Icons.Filled.Download
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            when {
                                                currentSurahActiveDownload != null -> "İptal (%${if (currentSurahActiveDownload.total > 0) (currentSurahActiveDownload.completed * 100 / currentSurahActiveDownload.total) else 0})"
                                                isCurrentSurahQueued -> "İptal (Sırada)"
                                                isDownloaded -> "İndirilenleri sil"
                                                else -> "Sureyi indir"
                                            }
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = AppDimens.MinTouchTarget)
                                        .testTag("audio_player_download_chip")
                                )
                            }

                            if (audioState.sleepTimerOption != QuranSleepTimerOption.OFF ||
                                audioState.repeatMode != QuranRepeatMode.OFF
                            ) {
                                Text(
                                    text = buildString {
                                        append("Tekrar: ${audioState.repeatMode.label}")
                                        if (audioState.sleepTimerOption != QuranSleepTimerOption.OFF) {
                                            append(" • Uyku: ${audioState.sleepTimerOption.label}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Aktif ayet metni ve meali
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
                                text = "Ayet Metni ve Meali",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (!audioState.isBasmala &&
                                arabicState.surahNumber == audioState.surahNumber &&
                                arabicState.errorMessage != null
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = arabicState.errorMessage ?: ArabicSurahTextState.ERROR_MESSAGE_TR,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { arabicRetryNonce++ },
                                        modifier = Modifier
                                            .heightIn(min = AppDimens.MinTouchTarget)
                                            .testTag("audio_arabic_retry_button")
                                    ) {
                                        Text("Tekrar dene")
                                    }
                                }
                            } else if (!currentArabicText.isNullOrBlank()) {
                                Text(
                                    text = currentArabicText.orEmpty(),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        textDirection = TextDirection.Rtl
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                text = currentMealText
                                    ?: "Türkçe meal görmek için Keşfet > Meal ekranından Diyanet mealini indirebilirsiniz.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
    }

    if (showReciterDialog) {
        AlertDialog(
            onDismissRequest = { showReciterDialog = false },
            title = { Text("Hafız Seçin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXXS)) {
                    QuranAudioCatalog.reciters.forEach { reciter ->
                        val selected = reciter.id == audioState.reciter.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                )
                                .clickable(role = Role.RadioButton) {
                                    QuranAudioController.setReciter(context, reciter)
                                    showReciterDialog = false
                                }
                                .padding(horizontal = AppDimens.SpaceSM, vertical = AppDimens.SpaceXS),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = reciter.displayName,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                )
                                Text(
                                    text = reciter.qualityLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReciterDialog = false }) {
                    Text("Kapat")
                }
            }
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Uyku Zamanlayıcısı") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXXS)) {
                    QuranSleepTimerOption.entries.forEach { option ->
                        val selected = option == audioState.sleepTimerOption
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                )
                                .clickable(role = Role.RadioButton) {
                                    QuranAudioController.setSleepTimer(context, option)
                                    showSleepDialog = false
                                }
                                .padding(horizontal = AppDimens.SpaceSM, vertical = AppDimens.SpaceXS),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) {
                    Text("Kapat")
                }
            }
        )
    }

    pendingMeteredAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingMeteredAction = null },
            title = { Text("Mobil Veri Uyarısı") },
            text = {
                Text("Şu anda mobil veri bağlantısı kullanıyorsunuz. Sesli tilavet indirmek veya dinlemek internet kotanızdan kullanabilir. Devam etmek istiyor musunuz?")
            },
            confirmButton = {
                Button(onClick = {
                    QuranAudioCache.acknowledgeMeteredWarning(context)
                    pendingMeteredAction = null
                    action()
                }) {
                    Text("Devam et")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMeteredAction = null }) {
                    Text("Vazgeç")
                }
            }
        )
    }
}

@Composable
private fun SurahAudioRow(
    surah: QuranSurah,
    isCurrent: Boolean,
    isDownloaded: Boolean,
    downloadRatio: Float?,
    isDownloading: Boolean,
    isQueued: Boolean,
    onPlay: () -> Unit,
    onDownloadToggle: () -> Unit
) {
    LiquidGlassSurface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppDimens.MinTouchTarget)
                    .clickable(role = Role.Button, onClick = onPlay)
                    .padding(start = AppDimens.SpaceSM, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCurrent) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = surah.number.toString(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = surah.nameTr,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${surah.versesCount} ayet • ${surah.place}")
                            when {
                                isDownloading -> append(" • İndiriliyor")
                                isQueued -> append(" • Sırada")
                                isDownloaded -> append(" • Çevrimdışı hazır")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            isDownloading || isQueued -> MaterialTheme.colorScheme.primary
                            isDownloaded -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDownloadToggle,
                    modifier = Modifier.testTag("surah_download_action_${surah.number}")
                ) {
                    when {
                        isDownloading || isQueued -> {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "İndirmeyi iptal et",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                        isDownloaded -> {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "İndirilen sureyi sil",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Sureyi indir",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            if (isDownloading && downloadRatio != null) {
                LinearProgressIndicator(
                    progress = { downloadRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }
        }
    }
}
